"""ASTM in stream mode, for an analyzer whose middleware never answers: ENQ, frames, EOT, and no wait for ACK.

The frames have no frame number: STX, text, ETX or ETB, checksum, CR, LF. The checksum covers the text and the end
byte. This is the form that the middleware HumaStar600 reads. The real analyzer is on a serial port, and the same
bytes go on TCP here.
"""

from . import frames
from .astm_link import Received, SendReport
from .frames import CR, ENQ, EOT, ETB, ETX, LF, STX
from .link import Clock, LinkClosed, LinkTimeout


def build(text, last, damage=False):
    body = text + (ETX if last else ETB)
    check = frames.checksum(body)
    if damage:
        check = b"%02X" % ((int(check, 16) + 1) % 256)
    return STX + body + check + CR + LF


class StreamLink:

    def __init__(self, link, size=240, frame_seconds=30):
        self.link, self.size, self.frame_seconds = link, size, frame_seconds
        self.refuse_enq = self.refuse_frames = 0  # the test peer sets these for the other mode; here they do nothing

    def send(self, texts, damage=None):
        """Sends one message and does not wait for an answer. The outcome is sent, or no-answer when the link fails."""
        report = SendReport()
        parts = frames.split(texts, self.size)
        damaged = (damage or {}).get("frame")
        try:
            self.link.write(ENQ)
            report.started = True
            for index, (_, text, last) in enumerate(parts, 1):
                self.link.write(build(text, last, damage=index == damaged))
            self.link.write(EOT)
            report.outcome = "sent"
            report.notes.append("This middleware sends no answer.")
        except LinkClosed as problem:
            report.outcome = "no-answer"
            report.notes.append(str(problem))
        return report

    def receive(self, seconds):
        """Waits for ENQ or a frame, then reads one message until EOT. LinkTimeout: no message started."""
        received, clock = Received(), Clock(seconds)
        while True:
            byte = bytes([self.link.read_byte(clock.left())])
            if byte == ENQ:
                break
            if byte == STX:
                self.link.unread(STX[0])
                break
            if byte != EOT:
                received.problem("Byte 0x%02X arrived before ENQ." % byte[0])
        text, open_text, bad = b"", False, False
        clock = Clock(self.frame_seconds)  # only a correct frame gives new time
        while True:
            try:
                byte = bytes([self.link.read_byte(clock.left())])
                if byte == EOT:
                    if open_text:
                        received.problem("EOT arrived before the last frame (ETX) of a text.")
                    received.complete = not open_text and not bad
                    return received
                if byte == ENQ:
                    received.problem("ENQ arrived in place of a frame. The message starts again.")
                    received.texts, text, open_text, bad = [], b"", False, False
                    continue
                if byte != STX:
                    received.problem("Byte 0x%02X arrived between two frames." % byte[0])
                    continue
                part, end, problem = self._read_frame()
            except (LinkTimeout, LinkClosed) as error:
                received.problem("The message is not complete. %s" % error)
                return received
            if problem:
                received.problem(problem)
                bad = True
                continue
            clock = Clock(self.frame_seconds)
            text, open_text = text + part, end == ETB
            if not open_text:
                received.texts.append(text)
                text = b""

    def _read_frame(self):
        """The rest of a frame after STX: text, end byte, problem."""
        clock, body = Clock(self.frame_seconds), b""
        while not body.endswith((ETX, ETB)):
            byte = bytes([self.link.read_byte(clock.left())])
            body = b"" if byte == STX else body + byte
        tail = bytes(self.link.read_byte(clock.left()) for _ in range(4))
        problem = None
        if tail[:2].upper() != frames.checksum(body):
            problem = "Wrong checksum %s, expected %s." % (
                tail[:2].decode("ascii", "backslashreplace"), frames.checksum(body).decode())
        elif tail[2:] != CR + LF:
            problem = "The frame does not end with CR LF."
        return body[:-1], body[-1:], problem
