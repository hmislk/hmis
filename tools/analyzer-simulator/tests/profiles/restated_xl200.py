"""The reading rules for the Erba XL-200, written again in Python. For tests only.

Source: repository xl-200 (the program that the profile follows).
This is not an example for a new middleware: use the test peer for that.
"""

import re
import time

from ansim import frames
from ansim.link import LinkClosed, LinkTimeout
from restated_indiko import java_split

ENQ, ACK, NAK, EOT, STX, ETX = 0x05, 0x06, 0x15, 0x04, 0x02, 0x03


def first_part(field):
    """The first part of a field with carets that is not empty."""
    return next((part for part in java_split(field, "^") if part), "")


class XL200Middleware:

    def __init__(self, orders=None):
        self.orders = orders or {}  # sample number -> test codes that the server has
        self.pushed, self.asked, self.sent_frames = [], [], []
        self.pending = None

    def run(self, link):
        """One connection. The program keeps it open until the analyzer closes it."""
        text = ""
        try:
            while True:
                data = link.read_byte(10)
                if data == ENQ:
                    link.write(b"\x06")
                elif data == STX:
                    text = ""
                elif data == ETX:
                    self.frame(text)
                    link.write(b"\x06")
                    text = ""
                    for _ in range(4):  # checksum, CR, LF
                        link.read_byte(10)
                elif data == EOT:
                    text = ""
                    if self.pending is not None:
                        self.send_orders(link, self.pending)
                        self.pending = None
                elif data not in (ACK, NAK):
                    text += chr(data)
        except (LinkClosed, LinkTimeout):
            link.close()

    def frame(self, text):
        records = re.sub(r"\n+", "\n", text.replace("\r", "\n")).split("\n")
        bundle, sample = [], None
        for record in records:
            if record.startswith("Q|"):
                fields = java_split(record, "|")
                sample = first_part(fields[2]) if len(fields) > 2 else ""
                self.asked.append(sample)
                if sample in self.orders:
                    self.pending = (sample, self.orders[sample])
            elif record.startswith("O|"):
                fields = java_split(record, "|")
                sample = first_part(fields[2]) if len(fields) > 2 else ""
            elif record.startswith("R|"):
                bundle.append(self.result(record, sample))
        if bundle:
            self.pushed.append(bundle)

    @staticmethod
    def result(record, sample):
        fields = java_split(record, "|")
        parts = java_split(fields[2], "^") if len(fields) > 2 else []
        return {"testCode": parts[3] if len(parts) > 3 else fields[2] if len(fields) > 2 else "",
                "resultValueString": fields[3] if len(fields) > 3 else "",
                "resultUnits": fields[4] if len(fields) > 4 else "",
                "resultDateTime": fields[12] if len(fields) > 12 else "", "sampleId": sample}

    def send_orders(self, link, pending):
        """After EOT: a new transmission with one record in each frame, built as the program builds it."""
        sample, codes = pending
        time.sleep(0.1)
        link.write(b"\x05")
        if not self.wait_for(link, ACK):
            return
        records = ["H|`^&|||LIS host|||||||P|E 1394-97|20260102101500", "P|1|77||", "O|1|%s||%s|R" % (
            sample, "\\".join("^^^" + code for code in codes)), "L|1|N"]
        for number, record in enumerate(records, 1):
            self.sent_frames.append(record)
            link.write(frames.build(number, record.encode("latin-1"), True))
            if not self.wait_for(link, ACK):
                return
        link.write(b"\x04")

    @staticmethod
    def wait_for(link, wanted):
        try:
            while link.read_byte(5) != wanted:
                pass
            return True
        except (LinkClosed, LinkTimeout):
            return False
