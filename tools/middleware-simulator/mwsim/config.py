"""Settings: from a file outside the repository, or from environment variables."""

import os
import re
from urllib.parse import urlsplit

from . import REPO_DIR, SimError

LOOPBACK = ("127.0.0.1", "localhost", "::1")
REQUIRED = ("SIM_BASE_URL", "SIM_USERNAME", "SIM_PASSWORD", "SIM_DB_OPTION_FILE", "SIM_DB_SCHEMA")


def _inside_repository(path):
    path = os.path.realpath(path)
    repo = os.path.realpath(REPO_DIR)
    return path == repo or path.startswith(repo + os.sep)


def _read_file(path):
    if not os.path.isfile(path):
        raise SimError("The configuration file does not exist: %s" % path)
    if _inside_repository(path):
        raise SimError("The configuration file holds a login. Keep it outside the repository.")
    values = {}
    with open(path, encoding="utf-8-sig") as handle:
        for line in handle:
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                key, value = line.split("=", 1)
                values[key.strip()] = value.strip().strip("\"'")
    return values


class Config:
    def __init__(self, values):
        missing = [key for key in REQUIRED if not values.get(key)]
        if missing:
            raise SimError("Settings are missing: %s. See config.example.env." % ", ".join(missing))
        self.base_url = values["SIM_BASE_URL"].rstrip("/")
        self.username = values["SIM_USERNAME"]
        self.password = values["SIM_PASSWORD"]
        self.db_option_file = values["SIM_DB_OPTION_FILE"]
        self.db_schema = values["SIM_DB_SCHEMA"]
        self.db_host = values.get("SIM_DB_HOST") or "127.0.0.1"
        self.db_server_name = values.get("SIM_DB_SERVER_NAME") or ""
        self.mysql = values.get("SIM_MYSQL") or "mysql"
        self.allow_remote = (values.get("SIM_ALLOW_REMOTE") or "").lower() == "yes"
        try:
            self.db_port = int(values.get("SIM_DB_PORT") or 3306)
        except ValueError:
            raise SimError("SIM_DB_PORT is not a number.")
        if self.db_server_name and not self.allow_remote:
            raise SimError("SIM_DB_SERVER_NAME names another database server. It needs SIM_ALLOW_REMOTE=yes "
                           "in the settings file. Never use production.")
        self._check()

    def _check(self):
        # These characters need no escape in JSON, in a URL and in Basic authentication,
        # so the bodies stay exactly as the middleware sends them.
        for name, value in (("SIM_USERNAME", self.username), ("SIM_PASSWORD", self.password)):
            if not re.match(r"^[A-Za-z0-9._-]+$", value):
                raise SimError("%s has a character that this tool does not support." % name)
        url = urlsplit(self.base_url)
        if url.scheme not in ("http", "https") or not url.hostname:
            raise SimError("SIM_BASE_URL is not a http or https address.")
        if not os.path.isfile(self.db_option_file):
            raise SimError("SIM_DB_OPTION_FILE does not exist.")
        if _inside_repository(self.db_option_file):
            raise SimError("SIM_DB_OPTION_FILE holds a login. Keep it outside the repository.")
        if not self.allow_remote:
            for name, host in (("SIM_BASE_URL", url.hostname), ("SIM_DB_HOST", self.db_host)):
                if host.lower() not in LOOPBACK:
                    raise SimError("%s is not on this computer. For a remote TEST server, set "
                                   "SIM_ALLOW_REMOTE=yes in the settings file. Never use production." % name)

    def secrets(self):
        """Texts that must never reach a baseline file."""
        url = urlsplit(self.base_url)
        return [self.base_url, url.netloc, self.username, self.password, self.db_schema]


def load(path):
    path = path or os.environ.get("SIM_CONFIG")
    values = _read_file(path) if path else {}
    for key, value in os.environ.items():
        # The permission for another computer must be written in the file. A forgotten variable must not give it.
        if key.startswith("SIM_") and key != "SIM_ALLOW_REMOTE":
            values[key] = value
    return Config(values)
