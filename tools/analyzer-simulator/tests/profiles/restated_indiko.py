"""The reading rules of the Indiko middleware, written again in Python. For tests only.

Source: repository ccmw-indikoplus. This is not an example for a new middleware: use the test peer for that.
"""

from ansim import frames
from ansim.link import LinkClosed, LinkTimeout

ACK, ENQ, EOT, STX, ETX = 0x06, 0x05, 0x04, 0x02, 0x03


def java_split(text, mark):
    """String.split of Java: empty parts at the end are removed."""
    parts = text.split(mark)
    while len(parts) > 1 and not parts[-1]:
        parts.pop()
    return parts


class IndikoMiddleware:

    def __init__(self, orders=None):
        self.orders = orders or {}  # sample number -> test codes
        self.pushed, self.asked = [], []
        self.sample = None
        self.header()

    def header(self):
        self.results, self.queries, self.patient = [], [], None
        self.responding_results = self.responding_query = False
        self.steps = []  # what on_ack sends next

    def run(self, link):
        try:
            while True:
                self.byte(link, link.read_byte(10))
        except (LinkClosed, LinkTimeout):
            link.close()

    def byte(self, link, data):
        if data == ENQ:
            link.write(b"\x06")
        elif data == ACK:
            self.on_ack(link)
        elif data == STX:
            text = ""
            while True:
                data = link.read_byte(10)
                if data == ETX:
                    break
                text += chr(data)
            self.record(text)
            link.write(b"\x06")
            for _ in range(4):  # checksum, CR, LF
                link.read_byte(10)
        elif data == EOT:
            self.on_eot(link)

    def record(self, data):
        if not (len(data) >= 3 and data[0].isdigit() and data[2] == "|"):
            return
        kind = data[1]
        if kind == "H":
            self.header()
        elif kind == "R":
            self.responding_results, self.responding_query = True, False
            self.results.append(self.result(data))
        elif kind == "Q":
            self.responding_query, self.steps = True, ["H", "P", "O", "L"]
            self.sample = java_split(java_split(data[data.index("Q|"):], "|")[2], "^")[1]
            self.queries.append(self.sample)
        elif kind == "P":
            fields = java_split(data, "|")
            self.patient = {"patientId": fields[1], "additionalId": fields[3], "phone": fields[14],
                            "doctor": fields[15]}
        elif kind == "O":
            self.sample = java_split(java_split(data, "|")[2], "^")[0]

    def result(self, data):
        fields = java_split(data, "|")
        if len(fields) < 6:
            return None
        return {"testCode": java_split(fields[2], "^")[3], "resultValueString": fields[3], "resultUnits": fields[4],
                "resultDateTime": fields[12], "instrumentName": fields[13], "sampleId": self.sample}

    def on_eot(self, link):
        if self.responding_query:
            self.asked.append(self.queries[0])
            self.answer = self.orders.get(self.queries[0])
            link.write(b"\x05")
        elif self.responding_results and None not in self.results:
            self.pushed.append(list(self.results))

    def on_ack(self, link):
        if not self.steps:
            link.write(b"\x04")
            return
        step = self.steps.pop(0)
        if step == "H":
            text = "1H|\\^&|||1^LIS host^1.0|||||||P"
        elif step == "P":
            if self.answer is None:
                return
            text = "2P|1|77|||MWSIM Patient||U||||||||||||MWSIM Doctor|"
        elif step == "O":
            text = "3O|1|%s||%s|" % (self.queries[0], "\\".join("^^^" + code for code in self.answer))
        else:
            text = "4L|1|N"
            self.responding_query = False
        link.write(frames.build(int(text[0]), text[1:].encode("latin-1") + b"\r", True))
