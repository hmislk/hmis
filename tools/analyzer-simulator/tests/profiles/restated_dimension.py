"""The reading rules for the Dimension, written again in Python. For tests only.

Sources: the serial program hmis-analyzer-middleware (private repository), and the server side of this repository:
the web page requests/mwapi.xhtml, the class Dimension and the method msgFromDimension. The program is the TCP
server here, in place of a serial port. The samples and the orders come from a table in the test, in place of the
database of the system.
This is not an example for a new middleware: use the test peer for that.
"""

import re

from ansim.link import LinkClosed, LinkTimeout

STX, ETX, EOT, ENQ, ACK, NAK, FS = 2, 3, 4, 5, 6, 21, 28


def checksum(text):
    return "%X" % (sum(text.encode("ascii")) & 0xFFFFFFFF)


def response_bytes(fields):
    """The answer of the server: the fields, each with FS, the checksum, between STX and ETX. Bytes joined by +."""
    text = "".join(("null" if field is None else field) + chr(FS) for field in fields)
    digits = checksum(text)
    data = chr(STX) + text + digits[-2:] + chr(ETX)
    return "".join("%d+" % byte for byte in data.encode("ascii"))


class DimensionServer:
    """msgFromDimension: the message arrives as bytes in decimal, separated by spaces."""

    def __init__(self, known):
        self.known = known     # sample number -> test codes
        self.saved, self.unsaved, self.asked = [], [], []
        self.pending = []      # samples that wait to be sent to the analyzer

    def fields(self, text):
        numbers = []
        for part in re.split(r"\s+", text.strip(" ")) if text else []:
            try:
                number = int(part)
                numbers.append(number if -128 <= number <= 127 else None)
            except ValueError:
                numbers.append(None)
        found, current = {}, ""
        for number in [n for n in numbers if n not in (STX, ETX, ENQ)]:
            if number == FS:
                found[len(found)] = current
                current = ""
            else:
                current += chr(number)
        return found

    def answer(self, text):
        """The text of the page: #{success=true|...}. An exception is a failure of the page."""
        fields = self.fields(text)
        kind = (fields.get(0) or "").upper() if len(fields) >= 2 else ""
        response = None
        if kind == "P":
            first, ready = int(fields[2]), int(fields[3])
            sample = self.pending.pop(0) if self.pending else None
            if first != 1 and ready == 1 and sample is not None:
                response = ["D", "0", "0", "A", "MWSIM-1", None, "1", "", "1", "1", "**", "1",
                            str(len(self.known[sample]))] + sorted(self.known[sample])
            else:
                response = ["N"]
        elif kind == "I" and len(fields) == 2:
            sample = fields[1]
            self.asked.append(sample)
            if sample in self.known:
                response = ["D", "0", "0", "A", ("MWSIM Patient" + " " * 30)[:25], sample, "1", "", "1", "1", "**",
                            "1", str(len(self.known[sample]))] + sorted(self.known[sample])
            else:
                response = ["N"]
        elif kind == "R":
            sample, count = fields[3], int(fields[10])
            for index in range(count):
                base = 11 + index * 4
                row = (sample, fields.get(base), fields.get(base + 1), fields.get(base + 2), fields.get(base + 3))
                (self.saved if sample in self.known and row[1] in self.known[sample] else self.unsaved).append(row)
            response = ["M", "A", ""]
        elif kind == "C":
            response = ["M", "A", ""]
        if response is None:
            return "#{success=true|}"
        return "#{success=true|toAnalyzer=" + response_bytes(response) + "}"


class DimensionMiddleware:
    """The serial program, with a TCP connection in place of the serial port."""

    def __init__(self, known=None):
        self.server = DimensionServer(known or {})
        self.server_calls = []

    def run(self, link):
        message = []
        try:
            while True:
                chunk = [link.read_byte(10)] + list(link.drain())
                for byte in chunk:
                    message.append(byte)  # in order: a control byte clears only what came before it
                    if byte == ENQ:
                        link.write(bytes([ACK]))
                        message = []
                    elif byte in (ACK, NAK):
                        message = []
                    elif byte in (EOT, ETX):
                        link.write(bytes([ACK]))
                        self.forward(link, message)
                        message = []
        except (LinkClosed, LinkTimeout):
            link.close()

    def forward(self, link, message):
        text = "".join("%d " % byte for byte in message)
        self.server_calls.append(text)
        try:
            page = self.server.answer(text)
        except (ValueError, IndexError, KeyError):
            link.write(bytes([NAK]))
            return
        result = page[page.index("#{") + 2:page.rindex("}")]
        if "success=true" in result:
            parts = [part for part in result.split("|") if "toAnalyzer=" in part]
            if parts and len(parts[0]) > 11:
                data = []
                for number in parts[0][11:].split("+"):
                    try:
                        data.append(int(number) if 0 <= int(number) <= 255 else 0)
                    except ValueError:
                        data.append(0)
                link.write(bytes(data))
        else:
            link.write(bytes([NAK]))
