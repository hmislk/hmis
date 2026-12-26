"""The reading rules for the Mindray BC-5150, written again in Python. For tests only.

Source: repository ccmw-mindray-bc5150 (the program that the profile follows). The middleware is the TCP client here.
This is not an example for a new middleware: use the test peer for that.
"""

from ansim.link import LinkClosed, LinkTimeout
from restated_indiko import java_split


class BC5150Middleware:

    def __init__(self):
        self.pushed = []  # one row for each OBX segment
        self.sample = ""  # the program keeps it for the whole connection

    def run(self, link):
        """Reads lines from the analyzer until it closes the connection. The program sends nothing.

        A line ends with LF, CR or CR LF, as in BufferedReader.readLine.
        """
        line, after_cr = "", False
        try:
            while True:
                char = chr(link.read_byte(10))
                if after_cr and char == "\n":
                    after_cr = False
                    continue
                after_cr = char == "\r"
                if char in "\r\n":
                    self.line(line)
                    line = ""
                else:
                    line += char
        except (LinkClosed, LinkTimeout):
            if line:
                self.line(line)
            link.close()

    def line(self, line):
        parts = java_split(line, "|")
        if line.startswith("OBR|"):
            if len(parts) > 3:
                self.sample = parts[3]
        elif line.startswith("OBX|") and len(parts) > 6:
            self.pushed.append({"testCode": java_split(parts[3], "^")[1], "resultValueString": parts[5],
                                "resultUnits": parts[6], "sampleId": self.sample})
