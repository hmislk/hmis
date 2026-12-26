"""The reading rules for the Mindray CL-1000i, written again in Python. For tests only.

Source: repository MindrayCL1000i (the program that the profile follows). The other program for this analyzer,
ccmwMindrayCL1000i, uses HL7 and is not restated.
This is not an example for a new middleware: use the test peer for that.
"""

from ansim import frames
from ansim.link import LinkClosed, LinkTimeout
from restated_indiko import java_split

ENQ, ACK, EOT, STX, ETX, ETB = 0x05, 0x06, 0x04, 0x02, 0x03, 0x17


def field(fields, index):
    return fields[index] if index < len(fields) else ""


class CL1000iMiddleware:

    def __init__(self, orders=None):
        self.orders = orders or {}  # sample number -> test codes that the server has
        self.pushed, self.asked = [], []
        self.sample = None  # the program keeps the sample number of the last O or Q record
        self.reset()

    def reset(self):
        self.results, self.queries = [], []
        self.responding_results = self.responding_query = False
        self.steps = []  # what the next ACKs send
        self.final_eot = False
        self.answer = None

    def run(self, link):
        """One connection. The program sends ENQ first, and it ends the connection after the results of a message."""
        try:
            link.write(b"\x05")
            while True:
                data = link.read_byte(30)
                if data == ENQ:
                    link.write(b"\x06")
                elif data == ACK:
                    self.on_ack(link)
                elif data == STX:
                    text = ""
                    while True:
                        data = link.read_byte(10)
                        if data in (ETX, ETB):
                            break
                        text += chr(data)
                    for _ in range(4):  # checksum, CR, LF
                        link.read_byte(10)
                    for record in text.split("\r"):
                        if record.strip():
                            self.record(record.strip())
                    link.write(b"\x06")
                elif data == EOT:
                    self.on_eot(link)
                    if not self.responding_query:
                        break
        except (LinkClosed, LinkTimeout):
            pass
        link.close()

    def record(self, data):
        if len(data) < 2:
            return
        kind = data[1] if data[0].isdigit() else data[0]
        if kind == "H":
            self.reset()
        elif kind == "R":
            self.responding_results, self.responding_query = True, False
            result = self.result(data)
            if result:
                self.results.append(result)
        elif kind == "Q":
            self.responding_query, self.steps = True, ["H", "P", "O", "L"]
            self.sample = self.query_sample(data)
            self.queries.append(self.sample)
        elif kind == "O":
            fields = java_split(data, "|")
            self.sample = java_split(fields[2], "^")[0] if len(fields) > 2 else None

    @staticmethod
    def query_sample(data):
        fields = java_split(data[data.index("Q|"):], "|")
        parts = java_split(fields[2], "^") if len(fields) >= 3 else []
        return parts[1] if len(parts) >= 2 else None

    def result(self, data):
        fields = java_split(data, "|")
        if len(fields) < 5:
            return None
        return {"testCode": field(java_split(fields[2], "^"), 1),
                "resultValueString": java_split(field(fields, 3), "^")[0], "resultUnits": field(fields, 4),
                "resultDateTime": field(fields, 11), "instrumentName": java_split(field(fields, 13), "^")[0],
                "sampleId": self.sample}

    def on_eot(self, link):
        if self.responding_query:
            self.asked.append(self.queries[0])
            self.answer = self.orders.get(self.queries[0])
            link.write(b"\x05")
        elif self.responding_results:
            self.pushed.append(list(self.results))
            self.responding_results = False

    def on_ack(self, link):
        if self.steps:
            step = self.steps.pop(0)
            if step == "H":
                text = "1H|\\^&|||1^LIS host^1.0|||||||SA|1394-97|20260102101500"
            elif step == "P":
                text = "2P|1|77|||MWSIM Patient||U"
            elif step == "O":
                text = "3O|1|%s||%s|S" % (self.queries[0], "\\".join("^^^" + code for code in self.answer))
            else:
                text = "4L|1|N"
                self.responding_query = False
        elif self.final_eot:
            self.final_eot = False
            link.write(b"\x04")
            return
        else:
            # No order is waiting: the program sends a short message with a header and an end record.
            text = "1H|\\^&|||1^LIS host^1.0|||||||SA|1394-97|20260102101500\r1L|1|N"
            self.final_eot = True
        link.write(frames.build(int(text[0]), text[1:].encode("latin-1") + b"\r", True))
