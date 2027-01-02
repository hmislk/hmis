"""Siemens Dimension host protocol (analyzer type Dimension_Clinical_Chemistry_System): messages with fields.

The real analyzer uses a serial port. This engine sends the same bytes on TCP. A serial port is not part of it.

A message is STX, the fields (each one followed by FS, byte 28), a checksum of two hexadecimal digits, and ETX.
The checksum is the sum of all bytes after STX up to and with the last FS, modulo 256. The first field is the
type of the message:

  P poll (the analyzer asks for work, again and again)   N no request       D sample request, with tests
  I inquiry for one sample                               M acceptance of a result or a request
  R results of a sample                                  C results of a calibration

Before a message the analyzer can send ENQ, and the middleware answers ACK. The middleware answers a message with
ACK at once. Then it sends its own message, or NAK when it could not take the message. The analyzer answers a
message of the middleware with ACK, and then it waits a short time (gapSeconds) before its next message.
Bytes outside of a message, such as byte 0, are ignored.

This file is not a copy of a program. The layout follows the reading rules of the middleware and of the server.
"""

import time
from datetime import datetime

from . import SimError, makers, runner
from .link import LinkClosed, LinkTimeout
from .runner import Result

STX, ETX, EOT, ENQ, ACK, NAK, FS = 2, 3, 4, 5, 6, 21, 28
ANSWERED = ("P", "I", "R", "C")  # the types that get a message in answer


def checksum(body):
    """The two hexadecimal digits of the sum of the bytes of body."""
    return b"%02X" % (sum(body) % 256)


def hide(text):
    """A value in a field: no control character (it would end or change the message), and ASCII only."""
    return "".join(char if 32 <= ord(char) < 127 else "?" for char in text)


def build(fields, damage=False):
    """The bytes of one message. damage: a wrong checksum."""
    body = b"".join(hide(field).encode("ascii") + bytes([FS]) for field in fields)
    check = checksum(body)
    if damage:
        check = b"%02X" % ((int(check, 16) + 1) % 256)
    return bytes([STX]) + body + check + bytes([ETX])


def parse(inner):
    """(fields, checksum is correct) from the bytes between STX and ETX."""
    last = inner.rfind(bytes([FS]))
    if last < 0:
        return [], False
    fields = inner[:last].decode("ascii", "replace").split(chr(FS))
    return fields, inner[last + 1:] == checksum(inner[:last + 1])


def read_event(link, seconds):
    """What arrives next: ("ack", None), ("nak", None), ("enq", None), ("eot", None) or ("message", the bytes
    between STX and ETX). Bytes 0 and other bytes outside of a message are skipped."""
    end = time.monotonic() + seconds
    inside, body = False, bytearray()
    while True:
        left = end - time.monotonic()
        if left <= 0:
            raise LinkTimeout("Nothing arrived in %.3g seconds." % seconds)
        byte = link.read_byte(left)
        if inside:
            if byte == ETX:
                return "message", bytes(body)
            body.append(byte)
        elif byte == STX:
            inside = True
        elif byte in (ACK, NAK, ENQ, EOT):
            return {ACK: "ack", NAK: "nak", ENQ: "enq", EOT: "eot"}[byte], None


class Profile(makers.MakerProfile):
    PROTOCOL = "dimension"
    OPTIONS = ({"replySeconds", "answerSeconds", "enq"}, {"gapSeconds"})
    PEER_KINDS = {"none", "orders", "accept", "reject"}
    PEER_MARKS = {"patientId": "MWSIM-1"}

    def common(self, run, sample, minutes=0):
        values = super().common(run, sample, minutes)
        values["dimTime"] = datetime.strptime(values["now"], "%Y%m%d%H%M%S").strftime("%H%M%S%d%m%y")
        return values

    def check_options(self, where):
        if self.options["enq"] not in ("first", "each"):
            raise SimError("%s: enq must be first or each." % where)
        for name in ("replySeconds", "answerSeconds"):
            if not isinstance(self.options[name], (int, float)) or isinstance(self.options[name], bool) or \
                    self.options[name] <= 0:
                raise SimError("%s: %s is a number of seconds, more than 0." % (where, name))

    def escape(self, text):
        return hide(text)


class Runner(runner.Runner):

    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        self.enquired = None  # the connection where ENQ was sent already

    def send_dimension(self, message):
        options, fields = self.profile.options, message.records
        seconds = options["replySeconds"] if self.wait is None else self.wait
        notes, heard = [], []  # heard: the middleware sent something on this connection
        try:
            if options["enq"] == "each" or self.enquired is not self.link:
                self.link.write(bytes([ENQ]))
                self.enquired = self.link
                refused = self.reply(seconds, "ENQ", notes, heard)
                if refused:
                    return refused
            self.link.write(build(fields, bool(message.damage)))
            refused = self.reply(seconds, "the message", notes, heard)
            if refused:
                return refused
            if message.damage:
                return Result("damage-missed", notes + ["The receiver accepted a message with a wrong checksum."])
            if fields[0] not in ANSWERED:
                return Result("sent", notes)
            return self.take_answer(fields, notes)
        except LinkTimeout as problem:
            return Result("no-answer", notes + [str(problem)], close=True)
        except LinkClosed as problem:
            return Result("no-answer", notes + [str(problem)], close=True, retry=not heard)

    def reply(self, seconds, what, notes, heard):
        """None when the middleware answered ACK. Else the result."""
        kind, _ = read_event(self.link, seconds)
        heard.append(kind)
        if kind == "ack":
            return None
        if kind == "nak":
            return Result("refused", notes + ["The middleware answered NAK to %s." % what])
        return Result("other-message", notes + ["The middleware sent %s in place of ACK to %s." % (kind.upper(), what)],
                      close=True)

    def take_answer(self, sent, notes):
        options = self.profile.options
        kind, body = read_event(self.link, options["answerSeconds"] if self.wait is None else self.wait)
        if kind == "nak":
            return Result("refused", notes + ["The middleware took the message, and then it sent NAK."], close=True)
        if kind != "message":
            return Result("other-message", notes + ["The middleware sent %s in place of its message." % kind.upper()],
                          close=True)
        fields, correct = parse(body)
        if not correct:
            self.link.write(bytes([NAK]))
            return Result("wrong-answer", notes + ["The message of the middleware has a wrong checksum."], close=True)
        self.link.write(bytes([ACK]))
        # A real analyzer has time between its ACK and its next message, so this one waits.
        self.link.pause(options.get("gapSeconds", 0.2))
        return self.judge(sent, fields, notes)

    def judge(self, sent, answer, notes):
        kind = answer[0] if answer else ""
        if sent[0] == "P":
            ok = kind in ("N", "D")
        elif sent[0] == "I":
            if kind == "N":
                self.say("    orders: none")
                return Result("no-orders", notes)
            ok = kind == "D"
        else:
            if kind == "M" and len(answer) > 1 and answer[1] == "R":
                return Result("refused", notes + ["The middleware rejected the results."])
            ok = kind == "M" and len(answer) > 1 and answer[1] == "A"
        if not ok:
            return Result("wrong-answer", notes + ["The answer has the type %r. This does not fit a %s message."
                                                  % (kind, sent[0])])
        if kind == "D":
            return self.judge_orders(sent, answer, notes)
        return Result("accepted", notes)

    def judge_orders(self, sent, answer, notes):
        try:
            count = int(answer[12])
            codes = answer[13:13 + count]
            if len(codes) != count or len(answer) < 13:
                raise ValueError
        except (ValueError, IndexError):
            return Result("wrong-answer", notes + ["The sample request has no correct list of tests."])
        self.say("    orders: %s" % (", ".join("%s for sample %s" % (code, answer[5]) for code in codes) or "none"))
        if sent[0] == "I" and answer[5] != sent[1]:
            return Result("wrong-sample", notes + ["Orders arrived for another sample: %r." % answer[5]])
        return Result("accepted" if codes else "no-orders", notes)


class Peer(makers.MakerPeer):
    """The middleware side with its server: ACK for ENQ and for each message, and then the answer.

    It has no work for the analyzer, so each poll gets N.
    """

    def talk(self, link):
        while True:
            try:
                kind, body = read_event(link, 30)
            except LinkTimeout:
                continue
            if kind == "enq":
                link.write(bytes([ACK]))
            elif kind == "message":
                self.take(link, body)

    def send(self, link, kind, **marks):
        fields = self.profile.build_peer(kind, marks.pop("sample", "1"), "", self.values,
                                         **dict(self.profile.PEER_MARKS, **marks))
        link.write(build(fields) + bytes([0]))  # a filler byte: the analyzer side must skip it

    def take(self, link, body):
        fields, correct = parse(body)
        if not correct:
            self.say("  peer: the message has a wrong checksum. It gets NAK.")
            link.write(bytes([NAK]))
            return
        link.write(bytes([ACK]))
        kind = fields[0] if fields else ""
        if kind == "P":
            self.received.append(fields)
            self.send(link, "none")
        elif kind == "I" and len(fields) == 2:
            self.received.append(fields)
            self.say("  peer read: request for the orders of sample %s" % fields[1])
            if fields[1] == self.values.unknown:
                self.send(link, "none")
            else:
                self.send(link, "orders", sample=fields[1])
        elif kind in ("R", "C"):
            self.results(link, kind, fields)

    def results(self, link, kind, fields):
        if kind == "R":
            try:
                count = int(fields[10])
            except (IndexError, ValueError):
                self.say("  peer: the number of tests is not correct. The message gets NAK.")
                link.write(bytes([NAK]))
                return
            count = min(max(count, 0), max(0, (len(fields) - 9) // 4))  # no more tests than the message has
            tests = [(fields[11 + 4 * index], fields[12 + 4 * index]) for index in range(count)
                     if 12 + 4 * index < len(fields)]
            self.say_read(fields[3] if len(fields) > 3 else "", tests)
        self.received.append(fields)
        if self.fault == "refuse":
            link.write(bytes([NAK]))
        else:
            self.send(link, "accept")
