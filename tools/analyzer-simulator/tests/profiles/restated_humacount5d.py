"""The reading rules for the HumaCount 5D, written again in Python. For tests only.

Source: repository HumaCount5D (the program that the profile follows). The analyzer is the TCP client here.
This is not an example for a new middleware: use the test peer for that.
"""

import re

from ansim.link import LinkClosed, LinkTimeout
from restated_indiko import java_split

VT, FS = 0x0B, 0x1C
JAVA_TRIM = "".join(chr(code) for code in range(33))  # String.trim removes every character up to the space


def lines(text):
    """BufferedReader.readLine: the line ends are LF, CR and CR LF."""
    parts = re.split(r"\r\n|\r|\n", text)
    return parts[:-1] if parts and not parts[-1] else parts


class HumaCount5DMiddleware:

    def __init__(self):
        self.pushed = []  # one row for each OBX segment

    def run(self, link):
        """One connection: messages until the analyzer closes it. The program sends no answer."""
        try:
            while True:
                message, reading = "", False
                while True:
                    data = link.read_byte(10)
                    reading = reading or data == VT
                    if reading:
                        message += chr(data)
                    if data == FS:
                        break
                self.process(message)
        except (LinkClosed, LinkTimeout):
            link.close()

    def process(self, message):
        sample = ""
        for line in lines(message):
            line = line.strip(JAVA_TRIM)
            parts = java_split(line, "|")
            if line.startswith("OBR|") and len(parts) > 3:
                sample = parts[3].strip(JAVA_TRIM)
            elif line.startswith("OBX|") and len(parts) > 6:
                details = java_split(parts[3], "^")
                code = details[1] if len(details) > 1 else details[0]
                self.pushed.append({"testCode": code.strip(JAVA_TRIM), "resultValueString": parts[5].strip(JAVA_TRIM),
                                    "resultUnits": parts[6].strip(JAVA_TRIM), "sampleId": sample})
