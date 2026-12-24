"""The reading rules for the BA400, written again in Python. For tests only.

Sources: the program limsmw (private repository), and in this repository
src/main/java/com/divudi/ws/lims/LimsMiddlewareController.java (messages OUL^R22 and QBP^Q11).
This is not an example for a new middleware: use the test peer for that.
"""

import re

from ansim.link import Clock, LinkClosed, LinkTimeout

WOS = "WOS^Work Order Step^IHE_LABTF"


class Ba400Middleware:

    def __init__(self):
        self.results, self.queries, self.largest = [], [], 0

    def run(self, link):
        """One connection: one message and its answer."""
        link.write(b"\n")
        try:
            clock, data = Clock(5), b""
            while b"\x1c" not in data:  # TCP can cut a message into parts
                data += bytes([link.read_byte(clock.left())])
        except (LinkClosed, LinkTimeout):
            link.close()
            return
        self.largest = max(self.largest, len(data))
        link.write(self.process(re.sub(r"^[^\x20-\x7E]+", "", data[:1024].decode("utf-8"))).encode("utf-8"))
        link.close()

    def process(self, text):
        for segment in text.split("\r"):
            if segment.startswith("MSH|"):
                fields = segment.split("|")
                kind, control = fields[8], fields[9]
                break
        else:
            return ""
        if kind in ("OUL^R22^OUL_R22", "OUL^R22"):
            self.read_results(text)
            return "MSH|^~\\&|Host|Host provider|BA400|Biosystems|20260102101500||ACK^R22^ACK|1|P|2.5.1\r" \
                   "MSA|AA|%s\r" % control
        if kind == "QBP^Q11^QBP_Q11":
            parts = text.split("|")
            tag = parts[parts.index(WOS) + 1] + ":20260102101500"
            self.queries.append(tag)
            return ("MSH|^~\\&|oHIMS|d|i|sample id||RSP^K11^RSP_K11|%s|P|2.5.1|||ER|NE||UNICODE UTF-8|||LAB27^IHE\n"
                    "MSA|AA|%s\nQAK|%s|OK|%s\nQPD|%s|%s|SPM01" % (tag, control, tag, WOS, WOS, tag))
        return "Plain text"

    def read_results(self, text):
        sample = None
        for segment in text.split("\r"):
            fields = segment.split("|")
            if segment.startswith("SPM"):
                sample = fields[2]
            elif segment.startswith("OBX") and len(fields) > 14:
                self.results.append((sample, fields[3].split("^")[0], fields[5], fields[6]))
