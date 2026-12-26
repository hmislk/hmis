"""Sends one request and gives the answer. One request at a time, and the body as the bytes that it gets."""

import http.client
from urllib.parse import urlsplit

from . import SimError

TIMEOUT_SECONDS = 90


class Client:
    """Keeps cookies between the calls of one case, as the mwapi program does."""

    def __init__(self, base_url):
        self.url = urlsplit(base_url)
        self.cookies = {}

    def send(self, method, path, headers, body):
        kind = http.client.HTTPSConnection if self.url.scheme == "https" else http.client.HTTPConnection
        connection = kind(self.url.hostname, self.url.port, timeout=TIMEOUT_SECONDS)
        try:
            connection.putrequest(method, self.url.path + path, skip_accept_encoding=True)
            for name, text in headers.items():
                connection.putheader(name, text)
            if self.cookies:
                connection.putheader("Cookie", "; ".join("%s=%s" % pair for pair in self.cookies.items()))
            if body is not None:
                connection.putheader("Content-Length", str(len(body)))
            connection.endheaders(body)
            response = connection.getresponse()
            data = response.read()
        except (OSError, http.client.HTTPException) as problem:
            raise SimError("No answer from the server: %s" % type(problem).__name__)
        finally:
            connection.close()
        for cookie in response.headers.get_all("Set-Cookie") or ():
            name, _, text = cookie.split(";", 1)[0].partition("=")
            self.cookies[name.strip()] = text.strip()
        content_type = response.headers.get("Content-Type")
        charset = response.headers.get_content_charset() or "utf-8"
        try:
            text = data.decode(charset, "backslashreplace")
        except LookupError:
            text = data.decode("utf-8", "backslashreplace")
        return {"status": response.status, "contentType": content_type, "body": text}
