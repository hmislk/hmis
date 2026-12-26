"""The reading rules for the Sysmex XS series, written again in Python. For tests only.

Source: repository Sysmex_XS_Series (the program that the profile follows).
This is not an example for a new middleware: use the test peer for that.
"""

from ansim.link import LinkClosed, LinkTimeout
from restated_indiko import java_split

ENQ, ACK, EOT, STX, ETX = 0x05, 0x06, 0x04, 0x02, 0x03


class SysmexMiddleware:

    def __init__(self):
        self.pushed = []   # for each L record: the result rows. A row that the program could not read is None.
        self.ignored = []  # types of the records that the program does not read
        self.sample = None  # the program keeps the sample number of the last O record, for all connections

    def run(self, link):
        """One connection. The program ends it at the first EOT."""
        bundle, text = [], ""
        try:
            while True:
                data = link.read_byte(10)
                if data == ENQ:
                    link.write(b"\x06")
                elif data == EOT:
                    break
                elif data == STX:
                    text = ""
                elif data == ETX:
                    for line in text.strip().split("\n"):
                        self.line(line, bundle)
                    text = ""
                    link.write(b"\x06")
                elif data != ACK:
                    text += chr(data)  # the checksum and CR LF of a frame arrive here, and STX clears them
        except (LinkClosed, LinkTimeout):
            pass
        link.close()

    def line(self, line, bundle):
        if "|" not in line:
            return
        head, remainder = line.split("|", 1)
        if not head:
            return
        kind = head[-1]
        if kind == "O":
            self.order(remainder)
        elif kind == "R":
            bundle.append(self.result(remainder))
        elif kind == "L":
            self.pushed.append(list(bundle))
        elif kind not in "HP":
            self.ignored.append(kind)

    def order(self, remainder):
        fields = java_split(remainder, "|")
        self.sample = "UnknownSample"
        if len(fields) > 2 and fields[2]:
            parts = java_split(fields[2], "^")
            if len(parts) >= 3:
                self.sample = parts[2].strip()

    def result(self, remainder):
        fields = java_split(remainder, "|")
        if len(fields) < 6:
            return None
        parts = java_split(fields[1], "^") if fields[1] else []
        return {"testCode": parts[4] if len(parts) >= 5 else "UnknownTest", "resultValueString": fields[2],
                "resultUnits": fields[3], "resultDateTime": fields[11] if len(fields) > 11 else "",
                "sampleId": self.sample}
