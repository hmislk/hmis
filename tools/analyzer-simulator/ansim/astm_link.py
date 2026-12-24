"""ASTM link rules (CLSI LIS01): who sends, ACK and NAK, retransmission, time limits and contention.

The same class is the analyzer side and the host side (the middleware). They differ in one rule only:
when both send ENQ at the same time, the host gives way.
"""

from . import frames
from .frames import ACK, CR, ENQ, EOT, ETB, ETX, LF, NAK, STX
from .link import Clock, LinkClosed, LinkTimeout


class Timing:
    """Seconds, and the number of tries in total. The defaults are those of the standard."""

    def __init__(self, reply=15, frame=30, contention=1, busy=10, tries=6):
        self.reply, self.frame, self.contention, self.busy, self.tries = reply, frame, contention, busy, tries


class SendReport:

    def __init__(self):
        self.outcome = None       # accepted, refused, no-answer, contention
        self.started = False      # the receiver accepted ENQ
        self.sent_again = 0       # frames that were sent again
        self.damage_found = None  # for a damaged frame: did the receiver refuse it?
        self.notes = []


class Received:

    def __init__(self):
        self.texts, self.problems, self.complete = [], [], False

    def problem(self, text):
        if len(self.problems) < 10:  # a middleware can send junk for a long time
            self.problems.append(text)


class AstmLink:

    def __init__(self, link, timing=None, size=240, role="analyzer"):
        self.link, self.timing, self.size, self.role = link, timing or Timing(), size, role
        # For the test peer: how many ENQ and how many correct frames it refuses.
        self.refuse_enq = self.refuse_frames = 0

    # ---- send ----

    def send(self, texts, damage=None):
        """Sends one message. damage: {"frame": 2, "times": 1} sends frame 2 one time with a wrong checksum."""
        report = SendReport()
        parts = frames.split(texts, self.size)
        # A late ACK from before must not count as the answer to this ENQ.
        old = self.link.drain()
        if old:
            report.notes.append("%d byte(s) arrived before the message started: %r." % (len(old), old[:20]))
        if old.endswith(ENQ):
            self.link.unread(ENQ[0])  # the other side wants to send: this is contention
        try:
            report.outcome = self._establish(report)
            if report.outcome is None:
                report.started = True
                report.outcome = self._transfer(parts, damage or {}, report)
            if report.outcome != "contention":
                self.link.write(EOT)
        except LinkClosed as problem:
            report.outcome = "no-answer"
            report.notes.append(str(problem))
        return report

    def _reply(self, wanted, seconds, report):
        """The next of the wanted bytes, or None after the time limit. Other bytes are no answer."""
        clock, other = Clock(seconds), 0
        try:
            while True:
                byte = bytes([self.link.read_byte(clock.left())])
                if byte in wanted:
                    return byte
                other += 1
                if other == 1:
                    report.notes.append("Byte 0x%02X arrived in place of an answer." % byte[0])
        except LinkTimeout:
            return None

    def _establish(self, report):
        for attempt in range(1, self.timing.tries + 1):
            self.link.write(ENQ)
            reply = self._reply((ACK, NAK, ENQ), self.timing.reply, report)
            if reply == ENQ:
                report.notes.append("Both sides sent ENQ at the same time.")
                if self.role == "host":
                    return "contention"
                # The host must give way without a word. A host can also confirm the ENQ of the analyzer.
                reply = self._reply((ACK,), self.timing.contention, report)
                if reply is None:
                    continue
            if reply == ACK:
                return None
            if reply is None:
                report.notes.append("No answer to ENQ in %g seconds." % self.timing.reply)
                return "no-answer"
            report.notes.append("The receiver is busy: it answered ENQ with NAK.")
            if attempt < self.timing.tries:
                self.link.pause(self.timing.busy)
        report.notes.append("The receiver did not accept ENQ.")
        return "refused"

    def _transfer(self, parts, damage, report):
        for index, (number, text, last) in enumerate(parts, 1):
            damaged = damage.get("times", 1) if damage.get("frame") == index else 0
            for attempt in range(self.timing.tries):
                report.sent_again += attempt > 0
                self.link.write(frames.build(number, text, last, damage=attempt < damaged))
                reply = self._reply((ACK, NAK, EOT), self.timing.reply, report)
                if reply is None:
                    report.notes.append("No answer to frame %d in %g seconds." % (index, self.timing.reply))
                    return "no-answer"
                if attempt < damaged:
                    report.damage_found = reply == NAK
                if reply == EOT:
                    report.notes.append("The receiver asked the sender to stop (EOT after frame %d)." % index)
                if reply != NAK:
                    break
            else:
                report.notes.append("The receiver refused frame %d %d times." % (index, self.timing.tries))
                return "refused"
        return "accepted"

    # ---- receive ----

    def receive(self, seconds):
        """Waits for ENQ, then reads one message until EOT. LinkTimeout: no message started."""
        received, clock = Received(), Clock(seconds)
        while True:
            byte = bytes([self.link.read_byte(clock.left())])
            if byte == ENQ:
                if not self.refuse_enq:
                    break
                self.refuse_enq -= 1
                self.link.write(NAK)
            elif byte != EOT:
                received.problem("Byte 0x%02X arrived before ENQ." % byte[0])
        self.link.write(ACK)
        last, text, open_text = None, b"", False
        refused = set()  # numbers of refused frames that did not arrive correctly after that
        clock = Clock(self.timing.frame)  # starts again after a frame, but not after other bytes
        while True:
            try:
                byte = bytes([self.link.read_byte(clock.left())])
                if byte == EOT:
                    if open_text:
                        received.problem("EOT arrived before the last frame (ETX) of a text.")
                    if refused:
                        received.problem("EOT arrived, but a refused frame never arrived correctly.")
                    received.complete = not open_text and not refused
                    return received
                if byte == ENQ:
                    received.problem("ENQ arrived in place of a frame. The message starts again.")
                    received.texts, last, text, open_text, refused = [], None, b"", False, set()
                    self.link.write(ACK)
                    continue
                if byte != STX:
                    received.problem("Byte 0x%02X arrived between two frames." % byte[0])
                    continue
                number, part, end, problem = self._read_frame()
            except (LinkTimeout, LinkClosed) as error:
                received.problem("The message is not complete. %s" % error)
                return received
            clock = Clock(self.timing.frame)
            expected = 1 if last is None else (last + 1) % 8
            if not problem and number not in (expected, last):
                problem = "Frame number %d arrived, but %d was expected." % (number, expected)
            if not problem and self.refuse_frames:
                self.refuse_frames -= 1
                problem = "The test peer refused a correct frame."
            if problem:
                refused.add(number)
                received.problem(problem)
                self.link.write(NAK)
                continue
            if number == last:  # a frame whose ACK was lost; it does not replace another refused frame
                refused.discard(number)
            else:
                refused.clear()
                last, text, open_text = number, text + part, end == ETB
                if not open_text:
                    received.texts.append(text)
                    text = b""
            self.link.write(ACK)

    def _read_frame(self):
        """The rest of a frame after STX: number, text, end byte, problem."""
        clock, body = Clock(self.timing.frame), b""
        while not body.endswith((ETX, ETB)):
            byte = bytes([self.link.read_byte(clock.left())])
            body = b"" if byte == STX else body + byte
        tail = bytes(self.link.read_byte(clock.left()) for _ in range(4))
        number = int(body[:1]) if body[:1] in [b"%d" % digit for digit in range(8)] else None
        problem = None
        if tail[:2].upper() != frames.checksum(body):
            problem = "Wrong checksum %s, expected %s." % (
                tail[:2].decode("ascii", "backslashreplace"), frames.checksum(body).decode())
        elif tail[2:] != CR + LF:
            problem = "The frame does not end with CR LF."
        elif number is None:
            problem = "The frame has no frame number (0 to 7). It starts with %r." % body[:3]
        return number, body[1:-1], body[-1:], problem
