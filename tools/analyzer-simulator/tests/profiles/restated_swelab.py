"""The reading rules for the Swelab Lumi, written again in Python. For tests only.

Source: repository SwelabLumi (the program that the profile follows). The analyzer is the TCP client here.
This is not an example for a new middleware: use the test peer for that.
"""

from ansim.link import LinkClosed, LinkTimeout
from restated_indiko import java_split

ENQ, ACK, EOT, CR = 0x05, 0x06, 0x04, 0x0D


class SwelabMiddleware:

    def __init__(self):
        self.pushed = []  # one row for each OBX segment

    def run(self, link):
        """One connection. It reads byte by byte. A CR ends a segment, and the segment gets one ACK byte."""
        buffer = ""
        try:
            while True:
                data = link.read_byte(10)
                if data == ENQ:
                    link.write(bytes([ACK]))
                elif data == EOT:
                    break  # the session ends
                elif data == CR:
                    if buffer:
                        self.process(buffer)
                        buffer = ""
                        link.write(bytes([ACK]))
                elif data != ACK:
                    buffer += chr(data)
        except (LinkClosed, LinkTimeout):
            pass
        link.close()

    sample = ""

    def process(self, line):
        parts = java_split(line, "|")
        if line.startswith("OBR|") and len(parts) > 3:
            self.sample = parts[3]
        elif line.startswith("OBX|") and len(parts) > 6:
            details = java_split(parts[3], "^")
            self.pushed.append({"testCode": details[1], "resultValueString": parts[5], "resultUnits": parts[6],
                                "sampleId": self.sample})
