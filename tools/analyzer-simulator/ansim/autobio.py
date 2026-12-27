"""Autobio LIS protocol (analyzer AutoLumo) on TCP: text commands in braces.

A message is {COMMAND,field,field,...}. A text field starts with [S]. A long integer ends with L, and a float
ends with F. A comma in a text is written as a semicolon. The analyzer sends a command, and the middleware
answers with the command that belongs to it:

  1 query by sample number     -> 2 orders          5 result of one test      -> 6 confirmation
  9 quick query                -> 10 orders         7 all results of a sample -> 8 confirmation
  11 version                   -> 12 version        19 sample information     -> no answer

The first field of an answer after the command is the error code. 0 means no error.
This file is not a copy of a program. The layout of the answers follows the reading rules of the middleware.
"""

import time

from . import SimError, makers, runner, wire
from .link import LimitReached, LinkClosed, LinkTimeout
from .runner import Result

ANSWER = {1: 2, 5: 6, 7: 8, 9: 10, 11: 12, 19: None}
# Where the answer with orders has its count of tests. The tests follow: code, dilution, code, dilution, ...
ORDER_COUNT = {2: 17, 10: 7}


def clean(text):
    """A value in a message: no comma (it separates fields), no brace (it ends the message)."""
    return text.replace(",", ";").replace("{", "(").replace("}", ")")


def split(body):
    return [part.strip() for part in body.split(",")]


def text_of(field):
    """The value of a field. A text field starts with [S]."""
    return field[3:] if field.startswith("[S]") else field


def value_of(field):
    """The value of a field with its type mark removed: [S] in front, or F or L at the end."""
    if field.startswith("[S]"):
        return field[3:]
    return field[:-1] if field[-1:] in ("F", "L") else field


def command_of(fields):
    try:
        return int(fields[0])
    except ValueError:
        return None


def read_frame(link, seconds):
    """The text between { and }, with no braces. Bytes outside of braces are not part of a message."""
    end, inside, body = time.monotonic() + seconds, False, bytearray()
    while True:
        left = end - time.monotonic()
        if left <= 0:
            raise LinkTimeout("No message arrived in %.3g seconds." % seconds)
        byte = link.read_byte(left)
        if byte == 0x7B:
            inside, body = True, bytearray()
        elif byte == 0x7D and inside:
            return body.decode("utf-8", "replace")
        elif inside:
            body.append(byte)


class Profile(makers.MakerProfile):
    PROTOCOL = "autobio"
    OPTIONS = ({"answerSeconds"}, set())
    PEER_KINDS = {"resultAck", "sampleAck", "orders", "noOrders", "quickOrders", "quickNoOrders", "version"}
    PEER_MARKS = {"errorCode": "0", "requestId": "1", "item": "X", "sequence": "1", "patientNo": ""}

    def escape(self, text):
        return clean(text)


class Runner(runner.Runner):

    def send_autobio(self, message):
        notes, answered = [], False
        for number, record in enumerate(message.records):
            sent = split(record[1:-1])
            command = command_of(sent)
            if command not in ANSWER:
                raise SimError("The profile %s sends the command %r. The commands are: %s."
                               % (self.profile.name, sent[0], ", ".join(map(str, sorted(ANSWER)))))
            try:
                self.link.write(wire.encode(self.profile, record))
                if ANSWER[command] is None:
                    continue
                body = read_frame(self.link, self.profile.options["answerSeconds"] if self.wait is None
                                  else self.wait)
            except LinkTimeout as problem:
                return Result("no-answer", notes + [str(problem)], close=True)
            except LinkClosed as problem:
                return Result("no-answer", notes + [str(problem)], close=True, retry=number == 0 and not answered)
            answered = True
            result = self.judge(command, sent, split(body), message, notes)
            if result.outcome != "accepted":
                return result
        return Result("accepted" if answered else "sent", notes)

    def judge(self, command, sent, answer, message, notes):
        """The outcome for one answer. sent and answer: the fields of the two messages."""
        got = command_of(answer)
        if got is None:
            return Result("not-readable", notes + ["The answer has no command number: %s" % ",".join(answer)[:80]],
                          close=True)
        if got != ANSWER[command]:
            return Result("wrong-answer", notes + ["The answer is %r. The answer to %d is %d." % (
                answer[0], command, ANSWER[command])], close=True)
        if command in (1, 9):
            return self.judge_orders(got, sent, answer, notes)
        if len(answer) < 2:
            return Result("wrong-answer", notes + ["The answer has no error code."], close=True)
        if answer[1] != "0":
            return Result("refused", notes + ["The error code of the answer is %s." % answer[1]])
        echo = {5: [(2, 4), (3, 2), (5, 3)], 7: [(2, 2), (3, 3)], 11: []}[command]
        for place, original in echo:
            if len(answer) <= place or text_of(answer[place]) != text_of(sent[original]):
                return Result("other-message", notes + ["The answer is not for this message."], close=True)
        return Result("accepted", notes)

    def judge_orders(self, got, sent, answer, notes):
        sample = text_of(sent[2])
        if len(answer) < 3 or answer[1] not in ("0", "1"):
            return Result("wrong-answer", notes + ["The answer to a query needs a sample number and an error code."])
        if text_of(answer[2]) != sample:
            self.say("    orders: for sample %s" % text_of(answer[2]))
            return Result("wrong-sample", notes + ["Orders arrived for another sample: %r." % text_of(answer[2])])
        if answer[1] == "1":
            self.say("    orders: none")
            return Result("no-orders", notes)
        place = ORDER_COUNT[got]
        try:
            count = int(answer[place])
            if count < 0 or len(answer) < place + 1 + 2 * count:  # each test has a code and a dilution
                raise ValueError(count)
            codes = [text_of(answer[place + 1 + 2 * index]) for index in range(count)]
        except (ValueError, IndexError):
            return Result("wrong-answer", notes + ["The answer has no correct list of tests."])
        self.say("    orders: %s" % (", ".join("%s for sample %s" % (code, sample) for code in codes) or "none"))
        return Result("accepted" if codes else "no-orders", notes)


class Peer(makers.MakerPeer):
    """The middleware side: it reads each command and sends the answer that belongs to it."""

    def talk(self, link):
        while True:
            try:
                body = read_frame(link, 30)
            except LinkTimeout:
                continue
            self.take(link, split(body))

    def take(self, link, fields):
        command = command_of(fields)
        sample = text_of(fields[2]) if len(fields) > 2 else ""
        needed = {1: 3, 5: 7, 7: 5, 9: 3, 11: 1, 19: 1}.get(command)
        if needed is None or len(fields) < needed:
            self.say("  peer: this message is not correct, and it gets no answer: %s" % ",".join(fields)[:80])
            return
        self.received.append(fields)
        if command == 5:
            self.say_read(sample, [(text_of(fields[3]), value_of(fields[6]))])
        elif command == 7:
            count = int(fields[4]) if fields[4].isdigit() else 0
            count = min(count, max(0, (len(fields) - 5) // 3))  # no more tests than the message has
            self.say_read(text_of(fields[3]), [(text_of(fields[5 + 3 * index]), value_of(fields[7 + 3 * index]))
                                               for index in range(count) if 7 + 3 * index < len(fields)])
        elif command in (1, 9):
            self.say("  peer read: request for the orders of sample %s" % sample)
        answer = self.answer(command, fields, sample, "1" if self.fault == "refuse" and command in (5, 7) else "0")
        if answer:
            link.write(wire.encode(self.profile, answer))

    def answer(self, command, fields, sample, error="0"):
        profile, kind = self.profile, None
        marks = {"errorCode": error}
        if command == 5:
            kind, marks = "resultAck", dict(marks, requestId=fields[4], item=text_of(fields[3]), patientNo="")
        elif command == 7:
            sample = text_of(fields[3])
            kind, marks = "sampleAck", dict(marks, sequence=fields[2])
        elif command in (1, 9):
            kind = ("orders" if command == 1 else "quickOrders") if sample != self.values.unknown else (
                "noOrders" if command == 1 else "quickNoOrders")
        elif command == 11:
            kind = "version"
        if kind is None:
            return None
        return profile.build_peer(kind, sample, "", self.values, **dict(profile.PEER_MARKS, **marks))[0]
