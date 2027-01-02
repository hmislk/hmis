"""The reading rules for the HumaStar 600, written again in Python. For tests only.

Source: repository HumaStar600 (the program that the profile follows). The real program reads a serial port; here
the bytes come on a TCP connection. This is not an example for a new middleware: use the test peer for that.
"""

import re

from ansim.link import LinkClosed, LinkTimeout
from restated_humacount5d import JAVA_TRIM
from restated_indiko import java_split

STX, ETX, EOT = "\x02", "\x03", "\x04"


class HumaStarMiddleware:

    def __init__(self):
        self.pushed = []  # one row for each result of a message that was used
        self.patient = self.sample = None
        self.results = []

    def run(self, link):
        """One connection. The program reads what has arrived (a chunk), and it uses the text when a chunk has EOT.
        It sends nothing."""
        buffer = ""
        try:
            while True:
                chunk = bytes([link.read_byte(10)]) + link.drain()
                text = chunk.decode("latin-1")
                buffer += text
                if EOT in text:
                    message, buffer = buffer, ""
                    self.handle(message)
        except (LinkClosed, LinkTimeout):
            link.close()

    def handle(self, message):
        for frame in message.split(STX):
            if not frame.strip(JAVA_TRIM):
                continue
            end = frame.find(ETX)
            if end != -1:
                frame = frame[:end]
            frame = re.sub(r"[\r\n]", "", frame).strip(JAVA_TRIM)
            if not frame:
                continue
            fields = java_split(frame, "|")
            kind = fields[0].strip(JAVA_TRIM)
            if kind == "H":
                self.patient = self.sample = None
                self.results = []
            elif kind == "P":
                self.patient = fields[2] if len(fields) > 2 else "Unknown"
            elif kind == "O":
                self.sample = java_split(fields[2], "^")[0] if len(fields) > 2 else "UnknownSample"
            elif kind == "R":
                self.result(fields)
            elif kind == "L":
                self.end()

    def result(self, fields):
        if len(fields) < 5:
            return
        parts = java_split(fields[2], "^^^") if "^^^" in fields[2] else []
        if len(parts) < 2:
            return
        self.results.append({"testCode": parts[1].strip(JAVA_TRIM), "resultValueString": fields[3],
                             "resultUnits": fields[4], "flag": fields[6] if len(fields) > 6 else ""})

    def end(self):
        if self.patient is None or self.sample is None or not self.results:
            return
        self.pushed += [dict(row, sampleId=self.sample) for row in self.results]
        self.patient = self.sample = None
        self.results = []
