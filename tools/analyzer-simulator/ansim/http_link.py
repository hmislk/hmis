"""HTTP 1.1 on TCP, for the analyzers that send a web form. The analyzer is the client; the test peer is the server.

Only what is needed here: a request with a body that has a length, and an answer with a status and a body.
"""

import re

from . import SimError
from .link import Clock, LinkClosed, LinkTimeout

FORM_TYPE = "application/x-www-form-urlencoded"
MAX_HEAD, MAX_BODY = 16384, 1 << 20
END = b"\r\n\r\n"
STATUS = re.compile(r"^HTTP/1\.[01] (\d{3})(?: (.*))?$")
REQUEST = re.compile(r"^([A-Z]+) (\S+) HTTP/1\.[01]$")
QUIET = 0.5  # an answer with no length ends when nothing arrives for this time


class NotHttp(SimError):
    """The bytes are not an HTTP message."""


class Report:

    def __init__(self, outcome, notes=(), status=None):
        self.outcome = outcome  # accepted, refused, no-answer, not-readable
        self.notes, self.status, self.answer = list(notes), status, None


class Request:

    def __init__(self, method, target, headers, body, problems):
        self.method, self.target, self.headers, self.body, self.problems = method, target, headers, body, problems


def build_request(line, host, body, content_type=FORM_TYPE):
    """line: "POST /", the method and the target. The connection closes after the answer."""
    head = [line + " HTTP/1.1", "Host: " + host]
    if body:
        head += ["Content-Type: " + content_type, "Content-Length: %d" % len(body)]
    return ("\r\n".join(head + ["Connection: close", "", ""])).encode("ascii") + body


def read_head(link, clock):
    """The bytes up to the empty line, as lines of text."""
    data = bytearray()
    while not data.endswith(END):
        data.append(link.read_byte(clock.left()))
        if len(data) > MAX_HEAD:
            raise NotHttp("The head of the message has more than %d bytes." % MAX_HEAD)
    return data[:-4].decode("latin-1").split("\r\n")


def read_headers(lines):
    headers = {}
    for line in lines:
        name, mark, value = line.partition(":")
        if not mark or not name or name != name.strip():
            raise NotHttp("A header line is not correct: %r." % line[:80])
        headers[name.lower()] = value.strip()
    return headers


def length_of(headers):
    value = headers.get("content-length")
    if value is None:
        return None
    if not (value.isascii() and value.isdigit()) or len(value) > 12 or int(value) > MAX_BODY:
        raise NotHttp("Content-Length is not correct: %r." % value[:20])
    return int(value)


def read_exact(link, count, clock):
    data = bytearray()
    try:
        while len(data) < count:
            data.append(link.read_byte(clock.left()))
    except (LinkTimeout, LinkClosed):
        raise LinkTimeout("Only %d of %d bytes of the body arrived." % (len(data), count))
    return bytes(data)


def read_line(link, clock):
    data = bytearray()
    while not data.endswith(b"\r\n"):
        data.append(link.read_byte(clock.left()))
        if len(data) > 100:
            raise NotHttp("A chunk line is too long.")
    return data[:-2].decode("latin-1")


def read_chunks(link, clock):
    body = bytearray()
    while True:
        size = read_line(link, clock).split(";")[0].strip()
        if not re.match(r"^[0-9A-Fa-f]{1,8}$", size) or int(size, 16) > MAX_BODY:
            raise NotHttp("A chunk size is not correct: %r." % size[:20])
        if int(size, 16) == 0:
            while read_line(link, clock):  # the trailer, up to the empty line
                pass
            return bytes(body)
        if len(body) + int(size, 16) > MAX_BODY:
            raise NotHttp("The body has more than %d bytes." % MAX_BODY)
        body += read_exact(link, int(size, 16), clock)
        if read_line(link, clock):
            raise NotHttp("A chunk is not followed by CR LF.")


def read_to_the_end(link, clock):
    """A body with no length: it ends when the connection closes, or when nothing arrives for a short time."""
    data = bytearray()
    try:
        while len(data) <= MAX_BODY:
            data.append(link.read_byte(min(QUIET, clock.left())))
    except (LinkTimeout, LinkClosed):
        pass
    return bytes(data)


def read_response(link, seconds):
    """(status, reason, body, notes). NotHttp: not an answer. LinkTimeout, LinkClosed: no complete answer."""
    clock, notes = Clock(seconds), []
    lines = read_head(link, clock)
    found = STATUS.match(lines[0])
    if not found:
        raise NotHttp("The first line is not an HTTP status line: %r." % lines[0][:80])
    headers, status = read_headers(lines[1:]), int(found.group(1))
    if "chunked" in headers.get("transfer-encoding", "").lower():
        body = read_chunks(link, clock)
    elif length_of(headers) is not None:
        body = read_exact(link, length_of(headers), clock)
    elif status in (204, 304) or status < 200:
        body = b""
    else:
        body = read_to_the_end(link, clock)
        notes.append("The answer has no Content-Length.")
    return status, found.group(2) or "", body, notes


def read_request(link, seconds):
    """The server side. NotHttp: not a request. LinkTimeout, LinkClosed: nothing, or not complete."""
    clock = Clock(seconds)
    lines = read_head(link, clock)
    found = REQUEST.match(lines[0])
    if not found:
        raise NotHttp("The first line is not an HTTP request line: %r." % lines[0][:80])
    headers, problems = read_headers(lines[1:]), []
    size = length_of(headers)
    if size is None:
        size = 0
        if found.group(1) == "POST":
            problems.append("The POST request has no Content-Length.")
    return Request(found.group(1), found.group(2), headers, read_exact(link, size, clock), problems)


def write_response(link, status, reason, body=b""):
    head = ["HTTP/1.1 %d %s" % (status, reason)] + (["Content-Type: text/plain"] if body else []) + [
        "Content-Length: %d" % len(body), "Connection: close", "", ""]
    link.write("\r\n".join(head).encode("ascii") + body)


def exchange(link, request, seconds=30):
    """Sends one request and reads the answer. 2xx is accepted, any other status is refused."""
    try:
        link.write(request)
        status, reason, body, notes = read_response(link, seconds)
    except NotHttp as problem:
        return Report("not-readable", [str(problem)])
    except (LinkTimeout, LinkClosed) as problem:
        return Report("no-answer", [str(problem)])
    if 200 <= status < 300:
        return Report("accepted", notes, status)
    return Report("refused", notes + ["The answer is HTTP %d%s." % (status, " " + reason if reason else "")], status)
