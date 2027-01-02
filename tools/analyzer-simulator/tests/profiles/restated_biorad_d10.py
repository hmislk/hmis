"""The reading rules of the newest D-10 middleware, written again in Python. For tests only.

Source: repository ccmw-biorad-d10-v2. The middleware is the HTTP client here: one connection is one poll.
The library that reads the PDF is replaced by the PDF reader of this tool, and the system by a list.
This is not an example for a new middleware: use the test peer for that.
"""

import re
from datetime import timedelta

from ansim import diaweb, pdf
from ansim.link import LinkClosed, LinkTimeout

PEAKS = ["LA1c/CHb-1", "A1a", "A1b", "A1c", "A0", "P1", "P2", "P3", "P4", "P5", "F", "E", "D", "S", "C", "Variant",
         "Unknown"]
I = re.IGNORECASE  # noqa: E741
TOTAL_AREA = re.compile(r"Total\s*Area\s*:?\s*([0-9][0-9,]*)", I)
CONCENTRATION = re.compile(r"Concentration.{0,40}?([0-9]+\.[0-9]+)", I | re.S)
HEADER = {
    "INJECTION_DATE": re.compile(r"Injection\s*date\s*:?\s*([0-9]{1,2}[/\-][0-9]{1,2}[/\-][0-9]{2,4}"
                                 r"(?:[ ,]+[0-9]{1,2}:[0-9]{2}(?::[0-9]{2})?)?)", I),
    "INJECTION_NUMBER": re.compile(r"Injection\s*#\s*:?\s*([0-9]+)", I),
    "RACK_NUMBER": re.compile(r"Rack\s*#\s*:?\s*([0-9A-Za-z\-]+)", I),
    "RACK_POSITION": re.compile(r"Rack\s*position\s*:?\s*([0-9A-Za-z\-]+)", I),
    "METHOD": re.compile(r"Method\s*:?\s*([A-Za-z0-9 _\-/.]+?)\s*(?:\r?\n|$)", I),
    "SERIAL_NUMBER": re.compile(r"S\s*/\s*N\s*:?\s*([A-Za-z0-9\-]+)", I),
    "SOFTWARE_VERSION": re.compile(r"Software\s+[Vv]ersion\s*:?\s*([0-9]+(?:\.[0-9]+)*)", I),
}


def sample_id(raw):
    """The number before the name. A control has no name and stays as it is."""
    raw = raw.strip()
    found = re.search(r"[_\-\s]", raw)
    if found and found.start() > 0:
        return raw[:found.start()]
    digits = re.match(r"^(\d+)[A-Za-z]+$", raw)
    return digits.group(1) if digits else raw


def number(text):
    return int(text.replace(",", ""))


def peaks(text):
    found = []
    for name in PEAKS:
        row = re.compile(r"\b" + re.escape(name) + r"\b\s+([0-9]+\.[0-9]+)\s+([0-9][0-9,]*)\s+([0-9][0-9,]*)\s+"
                         r"([0-9]+\.[0-9]+)")
        found += [(name, float(m.group(1)), number(m.group(2)), number(m.group(3)), float(m.group(4)))
                  for m in row.finditer(text)]
    return found


class D10Middleware:

    def __init__(self, today, base="/Dia/DiaWeb.cgi/"):
        self.today, self.base = today, base
        self.sent = set()  # the registry of the samples that went to the system
        self.pushed = []   # (sample, coding system, code, value, unit)
        self.requests = []

    def run(self, link):
        """One poll: the page of today and of yesterday. Then the connection is closed."""
        try:
            for day in (self.today, self.today - timedelta(days=1)):
                self.date(link, day)
        except (LinkClosed, LinkTimeout):
            pass
        link.close()

    def get(self, link, target):
        self.requests.append(target)
        status, body = diaweb.fetch(link, target)
        return body if status == 200 else None

    def date(self, link, day):
        text = day.strftime("%m/%d/%Y").replace("/", "%2F")
        body = self.get(link, "%s?page=result&test=HBA1C&StartDate=%s&EndDate=%s" % (self.base, text, text))
        if body is None:
            return
        table = diaweb.Page()
        table.feed(body.decode("utf-8", "replace"))
        samples = [sample_id(cells[3]) for cells in table.rows if len(cells) > 5]
        keys = {sample_id(key): key for key in table.keys}
        seen = set()
        for sample in samples:
            if sample in seen or sample.upper() == "RACK" or sample in self.sent:
                seen.add(sample)
                continue
            seen.add(sample)
            self.sample(link, sample, keys)

    def sample(self, link, sample, keys):
        if sample not in keys:
            return
        data = self.get(link, "%s?page=pdf&test=HBA1C&nbfile=1&f0=%s" % (self.base, keys[sample].replace(" ", "+")))
        if data is None:
            return
        try:
            document = pdf.read(data)
        except Exception:
            document = pdf.Document([], [])
        text = document.text() if document.lines else ""
        found, rows = CONCENTRATION.search(text), peaks(text)
        a1c = float(found.group(1)) if found else next((row[4] for row in rows if row[0].lower() == "a1c"), None)
        if a1c is not None:
            self.pushed.append((sample, "http://loinc.org", "4548-4", repr(a1c), "%"))
        for name, rtime, height, area, percent in rows:
            for part, value, unit in (("TIME", rtime, "min"), ("HEIGHT", height, "counts"), ("AREA", area, "counts"),
                                      ("AREAPCT", percent, "%")):
                self.pushed.append((sample, "D10-PEAK", "%s^%s" % (name, part), str(value), unit))
        total = TOTAL_AREA.search(text)
        if total:
            self.pushed.append((sample, "D10-PEAK", "TOTAL^AREA", str(number(total.group(1))), "counts"))
        for code, pattern in HEADER.items():
            found = pattern.search(text)
            if found and found.group(1).strip():
                self.pushed.append((sample, "D10-META", code, found.group(1).strip(), ""))
        if document.pictures:
            self.pushed.append((sample, "D10-IMG", "D10-CHROMATOGRAM", "^Image^PNG^Base64^...", ""))
        if a1c is not None:
            self.sent.add(sample)


def older_rows(html):
    """The two older programs: the sample is the text of cell 4 and the result is the text of cell 6."""
    table = diaweb.Page()
    table.feed(html)
    return [(cells[3], cells[5]) for cells in table.rows if len(cells) > 5]
