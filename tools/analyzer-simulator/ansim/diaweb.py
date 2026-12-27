"""Web interface of the Bio-Rad D-10 (analyzer type BioRadD10): a result page and a PDF report for each sample.

The analyzer is the web server. The middleware is the client: it asks for the result page of a day, reads the
table, and asks for the PDF report of each sample that it did not send before. This engine plays the web server.
It serves what the steps of a case have published, and it judges the requests of the middleware.

  GET <path>?page=result&test=HBA1C&StartDate=MM/DD/YYYY&EndDate=MM/DD/YYYY   the result page
  GET <path>?page=pdf&test=HBA1C&nbfile=1&f0=<value of the check box>        the PDF report of one row

The result page has one table. A row has the check box in its first cell, and six cells of text more.
The sample is in cell 4 (counting from 1). The report is a PDF with a text layer and one image.
HTTP is plain HTTP/1.1 with a connection that stays open. The reading rules follow the newest middleware.
"""

import html
import re
import time
from datetime import datetime, timedelta
from html.parser import HTMLParser
from urllib.parse import parse_qs, urlsplit

from . import SimError, http_link, makers, pdf, runner
from .link import Clock, LimitReached, LinkClosed, LinkTimeout
from .profile import Values
from .runner import Result

KINDS = ("key", "cell", "line", "time", "report")
STATUS = {200: "OK", 400: "Bad Request", 404: "Not Found", 405: "Method Not Allowed", 500: "Internal Server Error"}
CELLS = 6  # the cells of a row after the cell with the check box
STALL = 10  # seconds that the rest of a head, or a body, can take in total


def read_head(link, seconds):
    """The bytes up to the empty line that ends the head of a request or a response."""
    head = bytearray([link.read_byte(seconds)])
    clock = Clock(STALL)
    while not head.endswith(b"\r\n\r\n"):
        try:
            head.append(link.read_byte(clock.left()))
        except LinkTimeout:
            raise LinkTimeout("The head of the message was not complete after %d seconds." % STALL)
        if len(head) > 16384:
            raise SimError("The head of an HTTP message is longer than 16 KB.")
    lines = head.decode("latin-1").split("\r\n")
    headers = {}
    for line in lines[1:]:
        name, _, value = line.partition(":")
        if name:
            headers[name.strip().lower()] = value.strip()
    return lines[0], headers


def read_body(link, headers):
    """The body. SimError: the length is not a number, or is more than http_link.MAX_BODY."""
    return http_link.read_exact(link, http_link.length_of(headers) or 0, Clock(STALL))


def read_request(link, seconds):
    """(method, target, headers). The body of the request is read and dropped. LinkTimeout: no request."""
    line, headers = read_head(link, seconds)
    parts = line.split(" ")
    if len(parts) != 3 or not parts[2].startswith("HTTP/"):
        raise SimError("This is not an HTTP request: %r" % line[:60])
    read_body(link, headers)
    return parts[0], parts[1], headers


def respond(status, body, kind="text/html; charset=utf-8"):
    head = "HTTP/1.1 %d %s\r\nContent-Type: %s\r\nContent-Length: %d\r\nConnection: keep-alive\r\n\r\n" % (
        status, STATUS[status], kind, len(body))
    return head.encode("ascii") + body


def fetch(link, target, seconds=10):
    """The client side: (status, body) of one GET request."""
    link.write(("GET %s HTTP/1.1\r\nHost: 127.0.0.1\r\nConnection: keep-alive\r\n\r\n" % target).encode("ascii"))
    line, headers = read_head(link, seconds)
    parts = line.split(" ", 2)
    if len(parts) < 2 or not parts[1].isdigit():
        raise SimError("This is not an HTTP response: %r" % line[:60])
    return int(parts[1]), read_body(link, headers)


def sample_of(raw):
    """The sample number in the text of a cell: the text before the first separator. The rest is a name."""
    raw = raw.strip()
    found = re.search(r"[_\-\s]", raw)
    if found and found.start() > 0:
        return raw[:found.start()]
    digits = re.match(r"^(\d+)[A-Za-z]+$", raw)
    return digits.group(1) if digits else raw


class Row:
    """One sample on the result page, with its report. It is made from the records of one message."""

    def __init__(self, records, sample):
        found = {kind: [] for kind in KINDS}
        for record in records:
            kind, _, text = record.partition(": ")
            if kind not in found:
                raise SimError("A message of a diaweb profile has lines that start with: %s. Not with %r."
                               % (", ".join(KINDS), kind))
            found[kind].append(text)
        if len(found["key"]) != 1 or len(found["time"]) != 1 or len(found["cell"]) != CELLS or \
                len(found["report"]) > 1:
            raise SimError("A message needs one key, one time, %d cells and no more than one report." % CELLS)
        try:
            self.when = datetime.strptime(found["time"][0], "%Y%m%d%H%M%S")
            self.status = int(found["report"][0]) if found["report"] else 200
        except ValueError as problem:
            raise SimError("A message has a time or a report status that is not correct: %s" % problem)
        if self.status not in (200, 500):
            raise SimError("The status of a report is 200 or 500, not %d." % self.status)
        self.key, self.cells, self.lines, self.sample = found["key"][0], found["cell"], found["line"], sample
        self.pdf = None

    def html(self):
        cells = "".join("<td>%s</td>" % html.escape(cell) for cell in self.cells)
        return '<tr><td><input type="checkbox" name="f0" value="%s"></td>%s</tr>' % (html.escape(self.key, True), cells)

    def report(self):
        if self.pdf is None:
            self.pdf = pdf.report(self.lines, pdf.chart())
        return self.pdf


def page(rows):
    head = ('<tr><th><input type="checkbox" name="_allbox"></th><th>No</th><th>Date</th><th>Sample ID</th>'
            '<th>Rack</th><th>HbA1c %</th><th>Remark</th></tr>')
    return ('<html><head><title>D-10 results</title></head><body><form method="get"><table border="1">%s%s'
            '</table></form></body></html>' % (head, "".join(row.html() for row in rows))).encode("utf-8")


class Profile(makers.MakerProfile):
    PROTOCOL = "diaweb"
    OPTIONS = ({"path", "pollSeconds", "reportSeconds", "graceSeconds", "skipSamples"}, set())
    PEER_KINDS = set()

    def common(self, run, sample, minutes=0):
        values = super().common(run, sample, minutes)
        when = datetime.strptime(values["now"], "%Y%m%d%H%M%S")
        values["injectionDate"] = when.strftime("%m/%d/%Y %H:%M")
        return values

    def build(self, case_id, run):
        messages = super().build(case_id, run)
        for message in messages:
            Row(message.records, message.sample)
        return messages

    def check_options(self, where):
        options = self.options
        if not options["path"].startswith("/") or not isinstance(options["skipSamples"], list):
            raise SimError("%s: path starts with / and skipSamples is a list." % where)
        for name in ("pollSeconds", "reportSeconds", "graceSeconds"):
            if not isinstance(options[name], (int, float)) or isinstance(options[name], bool) or options[name] < 0:
                raise SimError("%s: %s is a number of seconds, 0 or more." % (where, name))


class Runner(runner.Runner):
    """Publishes the row of a message on the result page. It ends when the middleware has read the page of the
    day and has taken the report of each new sample, or when a time limit is over."""

    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        self.rows = {}      # key -> Row: the result page of the run. It only grows.
        self.taken = set()  # samples whose report the middleware took
        self.earlier = set()  # the samples that were taken before the case started

    def run(self, case_id):
        self.earlier = set(self.taken)
        return super().run(case_id)

    def send_diaweb(self, message):
        options, row = self.profile.options, Row(message.records, message.sample)
        new = row.key not in self.rows
        self.rows.setdefault(row.key, row)
        poll = options["pollSeconds"] if self.wait is None else self.wait
        report = options["reportSeconds"] if self.wait is None else self.wait
        grace = options["graceSeconds"] if self.wait is None else min(options["graceSeconds"], self.wait)
        need = {row.key} if new and row.sample not in self.taken and row.sample not in options["skipSamples"] else set()
        notes, started, seen = [], time.monotonic(), None  # seen: when the middleware read the page
        if row.sample in self.earlier:
            notes.append("The report of sample %s was taken in an earlier case. A middleware that sends each sample "
                         "one time does not take it again. Use another --sample for each case." % row.sample)
        got, deadline = set(), self.link.deadline
        while True:
            now = time.monotonic()
            if seen is None:
                left = started + poll - now
                missing = Result("no-answer", notes + ["The middleware did not read the result page in %g seconds."
                                                       % poll], close=True)
            elif need - got:
                left = seen + report - now
                missing = Result("incomplete", notes + ["The middleware did not take the report of %s in %g seconds."
                                                        % (", ".join(sorted(need - got)), report)], close=True)
            else:
                left = seen + grace - now
                missing = None
            if left <= 0:
                return missing or Result("accepted", notes)
            try:
                request = read_request(self.link, min(left, 0.5))
                answer, event = self.answer(request[1], row, notes, request[0])
                self.link.write(answer)
            except LinkTimeout:
                continue
            except LinkClosed:
                if seen is not None and not need - got:
                    return Result("accepted", notes)
                self.close()
                wait = max(left, 0.001) if deadline is None else min(max(left, 0.001), deadline - time.monotonic())
                if wait <= 0:
                    raise LimitReached()  # the time of the case is over: it ends as time-limit
                try:
                    self.link = self.open_link(wait)
                except SimError as problem:
                    if deadline is not None and isinstance(problem, LinkTimeout) and deadline - time.monotonic() < 0.05:
                        raise LimitReached()
                    if missing is None:
                        return Result("accepted", notes)
                    return Result(missing.outcome, missing.notes + [str(problem)], close=True)
                self.opened += 1
                self.link.deadline = deadline
                continue
            if event == "page" and seen is None:
                seen = time.monotonic()
            elif event and event.startswith("report "):
                got.add(event[7:])
                if self.rows[event[7:]].status == 200:
                    self.taken.add(self.rows[event[7:]].sample)  # taken only when the report was sent

    def answer(self, target, row, notes, method="GET"):
        """(the bytes to send, what happened). What happened: page, report KEY, or None."""
        parts, query = urlsplit(target), parse_qs(urlsplit(target).query, keep_blank_values=True)
        if method != "GET":
            self.say("    request: %s %s is not accepted" % (method, parts.path))
            return respond(405, b"Only GET is accepted."), None
        if parts.path != self.profile.options["path"]:
            self.say("    request: path %s is not the path of the profile" % parts.path)
            notes.append("The middleware asked for the path %r. The path of the profile is %r." % (
                parts.path, self.profile.options["path"]))
            return respond(404, b"No such page."), None
        kind = query.get("page", [""])[0]
        if kind == "result":
            try:
                start, end = (datetime.strptime(query[name][0], "%m/%d/%Y").date() for name in ("StartDate", "EndDate"))
            except (KeyError, ValueError):
                return respond(400, b"The date is not correct."), None
            rows = [other for other in self.rows.values() if start <= other.when.date() <= end]
            shown = "%d row(s)" % len(rows)
            self.say("    request: result page %s to %s, %s" % (start, end, shown))
            return respond(200, page(rows)), "page" if start <= row.when.date() <= end else None
        if kind == "pdf":
            key = query.get("f0", [""])[0]
            found = self.rows.get(key)
            if found is None:
                self.say("    request: report %r, no such row" % key)
                notes.append("The middleware asked for a report that is not on the page: %r." % key)
                return respond(404, b"No such report."), None
            self.say("    request: report of sample %s (HTTP %d)" % (found.sample, found.status))
            if found.status != 200:
                return respond(found.status, b"The analyzer cannot make this report."), "report " + key
            return respond(200, found.report(), "application/pdf"), "report " + key
        self.say("    request: %s" % parts.path)
        return respond(404, b"No such page."), None


class Page(HTMLParser):
    """The table of the result page, as the middleware reads it: the text of each cell and the check boxes."""

    def __init__(self):
        super().__init__()
        self.rows, self.keys, self.cells, self.text = [], [], None, None

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == "tr":
            self.cells = []
        elif tag == "td" and self.cells is not None:
            self.text = []
        elif tag == "input" and attrs.get("type") == "checkbox" and attrs.get("name") != "_allbox":
            if (attrs.get("value") or "").strip():
                self.keys.append(attrs["value"].strip())

    def handle_data(self, data):
        if self.text is not None:
            self.text.append(data)

    def handle_endtag(self, tag):
        if tag == "td" and self.text is not None:
            self.cells.append(" ".join("".join(self.text).split()))
            self.text = None
        elif tag == "tr" and self.cells is not None:
            self.rows.append(self.cells)
            self.cells = None


class Peer(makers.MakerPeer):
    """The middleware side: it reads the page of today and of yesterday, and the report of each new sample.

    It is a client: it sends the requests as soon as the connection is open. One connection is one poll.
    """

    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        self.sent = set()  # the samples that were read before: they are not read again

    def talk(self, link):
        now = self.values.now or datetime.now()
        path = self.profile.options["path"]
        for day in (now.date(), now.date() - timedelta(days=1)):
            text = day.strftime("%m/%d/%Y").replace("/", "%2F")
            status, body = fetch(link, "%s?page=result&test=HBA1C&StartDate=%s&EndDate=%s" % (path, text, text))
            if status != 200:
                self.say("  peer: the result page gave HTTP %d." % status)
                continue
            table = Page()
            table.feed(body.decode("utf-8", "replace"))
            rows = [cells for cells in table.rows if len(cells) > CELLS]
            keys = {sample_of(key): key for key in table.keys}
            if day == now.date():
                self.received.append(rows)
            for cells in rows:
                self.read_row(link, path, cells, keys)
        link.close()

    def read_row(self, link, path, cells, keys):
        sample = sample_of(cells[3])
        if sample in self.sent or self.fault == "refuse":
            return
        if sample in self.profile.options["skipSamples"]:
            self.say("  peer: sample %s is not a patient sample. It is skipped." % sample)
            return
        key = keys.get(sample)
        if key is None:
            self.say("  peer: no check box for sample %s." % sample)
            return
        status, body = fetch(link, "%s?page=pdf&test=HBA1C&nbfile=1&f0=%s" % (path, key.replace(" ", "+")))
        if status != 200:
            self.say("  peer: the report of sample %s gave HTTP %d. It is read again at the next poll." % (sample, status))
            return
        try:
            document = pdf.read(body)
        except SimError as problem:
            self.say("  peer: the report of sample %s is not readable: %s" % (sample, problem))
            return
        found = re.search(r"Concentration[^:]*:\s*(\S+)", document.text())
        peaks = [line for line in document.lines if re.match(r"^\S+ \d+\.\d+ [\d,]+ [\d,]+ \d+\.\d+$", line)]
        self.sent.add(sample)
        self.say_read(sample, [("A1c", found.group(1) + " %" if found else "none"), ("peaks", len(peaks)),
                               ("pictures", len(document.pictures))])
