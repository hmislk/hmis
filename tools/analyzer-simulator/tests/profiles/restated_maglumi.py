"""The reading rules for the Maglumi X3, written again in Python. For tests only.

Source: repository ccmw-maglumi (the program that the profile follows). The other program for this analyzer,
MaglumiX3, is not restated.
This is not an example for a new middleware: use the test peer for that.
"""

from ansim import frames
from ansim.link import LinkClosed, LinkTimeout
from restated_indiko import java_split

ENQ, ACK, EOT, STX, ETX = 0x05, 0x06, 0x04, 0x02, 0x03


class MaglumiMiddleware:

    def __init__(self, orders=None):
        self.orders = orders or {}  # sample number -> test codes that the server has
        self.pushed, self.asked = [], []
        self.sample = None  # the program keeps the sample number of the last O or Q record
        self.reset()

    def reset(self):
        self.results, self.queries = [], []
        self.responding_results = self.responding_query = False
        self.steps = []  # what the next ACKs send
        self.answer = None

    def run(self, link):
        """One connection. The program keeps it open until the analyzer closes it."""
        try:
            while True:
                data = link.read_byte(10)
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
        except (LinkClosed, LinkTimeout):
            link.close()

    def record(self, data):
        if not (len(data) >= 3 and data[0].isdigit() and data[2] == "|"):
            return
        kind = data[1]
        if kind == "H":
            self.reset()
        elif kind == "R":
            self.responding_results, self.responding_query = True, False
            self.results.append(self.result(data))
        elif kind == "Q":
            self.responding_query, self.steps = True, ["H", "P", "O", "L"]
            self.sample = self.query_sample(data)
            self.queries.append(self.sample)
        elif kind == "O":
            fields = java_split(data, "|")
            self.sample = java_split(fields[2], "^")[0] if len(fields) > 2 else None
            self.queries.append(self.sample)

    @staticmethod
    def query_sample(data):
        fields = java_split(data[data.index("Q|"):], "|")
        if len(fields) < 3:
            return None
        parts = java_split(fields[2], "^")
        return parts[1] if len(parts) >= 2 else fields[2].strip() or None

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
            if not self.answer:
                link.write(b"\x04")
                self.responding_query = False
                return
            link.write(b"\x05")
        elif self.responding_results:
            self.pushed.append(list(self.results))

    def on_ack(self, link):
        if not self.steps:
            link.write(b"\x04")
            return
        step = self.steps.pop(0)
        if step == "H":
            text = "1H|\\^&|||1^LIS host^1.0|||||||P"
        elif step == "P":
            text = "2P|1|77|||MWSIM Patient||U||||||||||||MWSIM Doctor|"
        elif step == "O":
            text = "3O|1|%s||%s|" % (self.queries[0], "\\".join("^^^" + code for code in self.answer))
        else:
            text = "4L|1|N"
        link.write(frames.build(int(text[0]), text[1:].encode("latin-1") + b"\r", True))
