"""HL7 on TCP: MLLP frames (VT, message, FS, CR), and one answer for each message."""

import time

from . import SimError, hl7
from .link import Clock, LinkClosed, LinkTimeout

VT, FS, CR = 0x0B, 0x1C, 0x0D
ACK, NAK = 0x06, 0x15
# How the middleware answers: an MLLP message, a message with no frame, nothing, or one ACK byte for each CR.
MODES = ("mllp", "text", "none", "ack-bytes")


class Report:

    def __init__(self, outcome, notes=(), answer=None):
        self.outcome = outcome  # accepted, refused, no-answer, not-readable, other-message, sent
        self.notes, self.answer = list(notes), answer


class NoFrame(LinkTimeout):
    """The time is over, and what arrived is not a complete frame."""

    def __init__(self, data):
        super().__init__("No complete MLLP frame arrived.")
        self.data = data


def wrap(payload):
    return bytes([VT]) + payload + bytes([FS, CR])


def read_frame(link, seconds):
    """The next message without its frame, and a list of problems."""
    clock, seen, inside = Clock(seconds), bytearray(), False
    problems = []
    try:
        while True:
            byte = link.read_byte(clock.left())
            if byte == VT:
                if seen:
                    problems.append("%d bytes arrived before the start byte of the frame: %r."
                                    % (len(seen), bytes(seen[:40])))
                seen, inside = bytearray(), True
            elif byte == FS and inside:
                break
            else:
                seen.append(byte)
    except (LinkTimeout, LinkClosed) as problem:
        if seen:
            raise NoFrame(bytes(seen))
        raise problem
    return bytes(seen), problems + read_end(link, clock)


def read_end(link, clock):
    """The CR after the end byte. It must arrive in one second, and in the time that is left."""
    try:
        after = link.read_byte(min(1, clock.end - time.monotonic()))
        if after == CR:
            return []
        link.unread(after)
    except (LinkTimeout, LinkClosed):
        pass
    return ["The frame has no CR after the end byte."]


def read_text(link, seconds):
    """An answer that can have no frame. Then it ends when the other side closes, or when the time is over."""
    data, clock = bytearray(), Clock(seconds)
    try:
        while True:
            data.append(link.read_byte(clock.left()))
            if data[-1] == FS and VT in data:
                return bytes(data[data.index(VT) + 1:-1]), read_end(link, clock)
    except (LinkTimeout, LinkClosed):
        pass
    text = bytes(data).strip(b"\r\n")
    return text, ["The answer has no MLLP frame."] if text else []


def ack_count(frame):
    """The ACK bytes that a middleware of mode ack-bytes sends: one for each CR that it reads."""
    return frame.count(bytes([CR]))


def read_ack_bytes(link, count, seconds):
    """Reads count answer bytes. Gives the outcome and the notes."""
    clock, got = Clock(seconds), []
    try:
        while len(got) < count:
            got.append(link.read_byte(clock.left()))
    except (LinkTimeout, LinkClosed) as problem:
        return "no-answer", ["Only %d of %d ACK bytes arrived. %s" % (len(got), count, problem)]
    other = [byte for byte in got if byte not in (ACK, NAK)]
    if other:
        return "not-readable", ["An answer byte is not ACK or NAK: %r." % bytes(other[:20])]
    if NAK in got:
        return "refused", ["The middleware answered NAK."]
    return "accepted", []


def exchange(link, payload, control_id, mode="mllp", seconds=30, encoding="utf-8"):
    """Sends one message and reads its answer. mode: how the middleware answers."""
    notes = []
    try:
        link.write(wrap(payload))
        if mode == "none":
            return Report("sent", ["This middleware sends no answer."])
        if mode == "ack-bytes":
            return Report(*read_ack_bytes(link, ack_count(wrap(payload)), seconds))
        data, notes = read_text(link, seconds) if mode == "text" else read_frame(link, seconds)
    except NoFrame as problem:
        return Report("not-readable", ["%s This arrived: %r" % (problem, problem.data[:200])])
    except (LinkTimeout, LinkClosed) as problem:
        return Report("no-answer", [str(problem)])
    if not data:
        return Report("no-answer", ["The connection gave no answer."])
    try:
        answer = hl7.parse(data.decode(encoding, "replace"))
    except SimError as problem:
        return Report("not-readable", notes + ["%s This arrived: %r" % (problem, data[:200])])
    outcome, more = hl7.judge(answer, control_id)
    return Report(outcome, notes + answer.problems + more, answer)
