"""The reading rules of the AutoLumo middleware, written again in Python. For tests only.

Source: repository ccmw-autolumo. The middleware is the TCP server here. The orders and the patient come from a
table in the test, in place of the server of the system.
This is not an example for a new middleware: use the test peer for that.
"""

from ansim.link import LinkClosed, LinkTimeout


def java_split(text, mark):
    """String.split(mark, -1) of Java: all empty parts stay."""
    return text.split(mark)


def text_of(field):
    field = field.strip()
    return field[3:] if field.startswith("[S]") else field


def strip_suffix(field):
    field = field.strip()
    if field.startswith("[S]"):
        return field[3:]
    return field[:-1] if field[-1:] in ("F", "f", "L", "l") else field


def whole(field):
    try:
        return int(field.strip())
    except ValueError:
        return 0


def long_of(field):
    field = field.strip()
    if field[-1:] in ("L", "l"):
        field = field[:-1]
    try:
        return int(field)
    except ValueError:
        return 0


def safe(text):
    return text.replace(",", ";")


def name_safe(text):
    return " ".join(text.replace(",", ";").replace(".", "").split())


def items(codes):
    return "%d" % len(codes) + "".join(", [S]%s, 1" % safe(code) for code in codes)


class AutoLumoMiddleware:

    def __init__(self, orders=None):
        self.orders = orders or {}  # sample number -> test codes
        self.pushed = []            # one list of rows for each message that went to the system
        self.asked, self.heard = [], []

    def run(self, link):
        """Reads bytes until the analyzer closes the connection. A message is from { to }."""
        inside, text = False, ""
        try:
            while True:
                char = chr(link.read_byte(10))
                if char == "{":
                    inside, text = True, char
                elif char == "}" and inside:
                    answer = self.dispatch(text + char)
                    inside, text = False, ""
                    if answer is not None:
                        link.write(answer.encode("utf-8"))
                elif inside:
                    text += char
        except (LinkClosed, LinkTimeout):
            link.close()

    def dispatch(self, raw):
        fields = java_split(raw[1:-1], ",")
        self.heard.append(fields)
        try:
            command = int(fields[0].strip())
        except ValueError:
            return None
        handlers = {1: self.query, 5: self.result_by_test, 7: self.result_by_sample, 9: self.quick_query,
                    11: lambda fields: "{12, 0, [S]1.0}"}
        return handlers[command](fields) if command in handlers else None

    def patient(self, sample):
        return {"id": "MWSIM-1", "name": "MWSIM Patient", "second": ""}

    def query(self, fields):
        if len(fields) < 3:
            return None
        sample = text_of(fields[2])
        self.asked.append(sample)
        codes = self.orders.get(sample)
        if not codes:
            return "{2, 1, [S]%s}" % sample
        patient = self.patient(sample)
        return ("{2, 0, [S]%s, 1, 0, [S]%s, [S]%s, [S]%s, 0, 0, [S], [S], [S], [S], [S], [S], [S], %s}"
                % (safe(sample), safe(patient["id"]), name_safe(patient["name"]), name_safe(patient["second"]),
                   items(codes)))

    def quick_query(self, fields):
        if len(fields) < 3:
            return None
        sample = text_of(fields[2])
        self.asked.append(sample)
        codes = self.orders.get(sample)
        if not codes:
            return "{10, 1, [S]%s}" % sample
        return "{10, 0, [S]%s, 1, 0, [S]0, [S]%s, %s}" % (safe(sample), safe(self.patient(sample)["id"]),
                                                          items(codes))

    def result_by_test(self, fields):
        if len(fields) < 7:
            return None
        sample, item, request = text_of(fields[2]), text_of(fields[3]), whole(fields[4])
        optional = lambda place: text_of(fields[place]) if len(fields) > place else ""  # noqa: E731
        row = {"sampleId": sample, "testCode": item, "resultValueString": strip_suffix(fields[6]),
               "resultDateTime": optional(7), "flag": optional(9), "instrumentName": "AutoLumo"}
        self.pushed.append([row])
        patient = optional(8)
        return "{6, 0, %d, [S]%s, [S]%s, [S]%s}" % (request, safe(sample), safe(patient), safe(item))

    def result_by_sample(self, fields):
        if len(fields) < 5:
            return None
        sequence, sample, count = whole(fields[2]), text_of(fields[3]), whole(fields[4])
        rows = []
        for index in range(count):
            base = 5 + 3 * index
            if base + 2 >= len(fields):
                break
            rows.append({"sampleId": sample, "testCode": text_of(fields[base]),
                         "resultValueString": strip_suffix(fields[base + 2]), "instrumentName": "AutoLumo"})
        self.pushed.append(rows)
        return "{8, 0, %d, [S]%s, [S]}" % (sequence, safe(sample))
