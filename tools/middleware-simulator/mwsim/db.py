"""The test database, through the mysql command line client, and the proof that it is a test database."""

import json
import socket
import subprocess

from . import SimError

MARKER_TABLE = "MIDDLEWARE_SIMULATOR_MARKER"
RECENT_DAYS = 30


def quote(value):
    """One SQL literal."""
    if value is None:
        return "NULL"
    if isinstance(value, bool):
        return "1" if value else "0"
    if isinstance(value, (int, float)):
        return repr(value)
    return "'" + str(value).replace("\\", "\\\\").replace("'", "''") + "'"


def rows_of(text):
    """The output of the mysql client. The client on Windows ends each line with CR LF."""
    lines = [line[:-1] if line.endswith("\r") else line for line in text.split("\n")]
    return [line.split("\t") for line in lines if line]


class Database:
    def __init__(self, config):
        self.config = config
        self._tables = None

    def run(self, sql):
        """Runs SQL text and gives the output rows, one list of texts for each row."""
        command = [self.config.mysql, "--defaults-file=" + self.config.db_option_file,
                   "--protocol=TCP", "--host=" + self.config.db_host, "--port=%d" % self.config.db_port,
                   "--default-character-set=utf8mb4", "--batch", "--raw", "--skip-column-names",
                   "--connect-timeout=10", self.config.db_schema]
        try:
            result = subprocess.run(command, input=sql.encode("utf-8"), stdout=subprocess.PIPE,
                                    stderr=subprocess.PIPE, timeout=120)
        except FileNotFoundError:
            raise SimError("The mysql client was not found. Set SIM_MYSQL.")
        except subprocess.TimeoutExpired:
            raise SimError("The database did not answer in 120 seconds.")
        if result.returncode != 0:
            raise SimError("Database error: %s" % result.stderr.decode("utf-8", "replace").strip())
        return rows_of(result.stdout.decode("utf-8"))

    def one(self, sql):
        rows = self.run(sql)
        return rows[0][0] if rows else None

    def json_rows(self, sql):
        """For a SELECT with one JSON_OBJECT column."""
        return [json.loads("\t".join(row)) for row in self.run(sql)]

    def table(self, name):
        """The table name as this database spells it. The letter case differs between installations."""
        if self._tables is None:
            names = [row[0] for row in self.run(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE();")]
            self._tables = {}
            for found in sorted(names, reverse=True):
                self._tables[found.upper()] = found  # sorted: the upper case name wins
        if name.upper() not in self._tables:
            raise SimError("The database has no table %s. Is it a HMIS database?" % name)
        return "`%s`" % self._tables[name.upper()]

    def forget_tables(self):
        self._tables = None

    # --- proof that this is a test database -------------------------------------------------

    def check_server(self):
        """Refuses a server that is not the one in the settings, for example behind a tunnel."""
        host, port, uuid, schema = self.run(
            "SELECT @@hostname, @@port, @@server_uuid, DATABASE();")[0]
        if int(port) != self.config.db_port:
            raise SimError("The database server says port %s, but the settings say %d. This can be a tunnel "
                           "to another computer. Stopped." % (port, self.config.db_port))
        if schema.lower() != self.config.db_schema.lower():
            raise SimError("The connected schema is not SIM_DB_SCHEMA. Stopped.")
        expected = self.config.db_server_name or socket.gethostname()
        if host.split(".")[0].lower() != expected.split(".")[0].lower():
            raise SimError("The database server is not this computer. If it is a test server or a container, "
                           "set SIM_DB_SERVER_NAME to its own name, and SIM_ALLOW_REMOTE=yes. Stopped.")
        return uuid, schema

    def check_marker(self):
        uuid, schema = self.check_server()
        found = self.one("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() "
                         "AND table_name = %s;" % quote(MARKER_TABLE))
        if found != "0":
            rows = self.run("SELECT SERVER_UUID, SCHEMA_NAME FROM %s;" % MARKER_TABLE)
            if [uuid, schema] in rows:
                return
        raise SimError("This database is not marked as a test database. If it is one, run: "
                       "simulate.py init --test-schema NAME")

    def facts(self):
        """What a person needs to see before the database gets the mark. Reads only."""
        host, port, schema = self.run("SELECT @@hostname, @@port, DATABASE();")[0]
        others = "COALESCE(COMMENTS, '') NOT LIKE 'MWSIM-%'"
        bills, recent, newest = self.run(
            "SELECT COUNT(*), COALESCE(SUM(%s AND CREATEDAT > NOW() - INTERVAL %d DAY), 0), "
            "COALESCE(MAX(IF(%s, CREATEDAT, NULL)), 'no bill') FROM %s;"
            % (others, RECENT_DAYS, others, self.table("BILL")))[0]
        patients, recent_patients = self.run(
            "SELECT COUNT(*), COALESCE(SUM(COALESCE(p.PHN, '') NOT LIKE 'MWSIM %%' "
            "AND p.CREATEDAT > NOW() - INTERVAL %d DAY), 0) FROM %s p;" % (RECENT_DAYS, self.table("PATIENT")))[0]
        return {"host": host, "port": port, "schema": schema, "patients": int(patients), "bills": int(bills),
                "recentBills": int(recent), "recentPatients": int(recent_patients), "newestBill": newest}

    def write_marker(self, *typed_schemas):
        uuid, schema = self.check_server()
        if any(typed != schema for typed in typed_schemas):
            raise SimError("The typed name is not the schema in the settings. No marker written.")
        self.run("CREATE TABLE IF NOT EXISTS %s (SERVER_UUID VARCHAR(64) NOT NULL, SCHEMA_NAME VARCHAR(64) NOT NULL, "
                 "CREATEDAT DATETIME NOT NULL, PRIMARY KEY (SERVER_UUID, SCHEMA_NAME));\n"
                 "INSERT IGNORE INTO %s VALUES (%s, %s, NOW());"
                 % (MARKER_TABLE, MARKER_TABLE, quote(uuid), quote(schema)))
