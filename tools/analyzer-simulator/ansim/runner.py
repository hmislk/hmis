"""Runs the cases of a profile on a connection, as the analyzer."""

import time

from . import SimError, astm, hl7_link, http_link, wire
from .link import LimitReached, LinkClosed, LinkTimeout

PASSED, KNOWN, FAILED = "passed", "known defect", "failed"
RECONNECT_SECONDS = 5  # a middleware can need some time before it listens again


class Result:
    """What the analyzer saw for one message."""

    def __init__(self, outcome, notes=(), answer=None, close=False, retry=False):
        self.outcome, self.notes, self.answer = outcome, list(notes), answer
        self.close = close  # an answer can still come, so the connection is not safe for the next message
        self.retry = retry  # the connection was closed before the message started


class Runner:

    def __init__(self, profile, open_link, values, say=print, wait=None, limit=120, middleware=None):
        """open_link(seconds): gives a new connection (it connects, or it waits for the middleware).

        wait: one limit for each answer. limit: the total time of a case.
        middleware: the program under test. Only then its known defects are not failures.
        """
        self.profile, self.open_link, self.values, self.say = profile, open_link, values, say
        self.wait, self.limit, self.middleware = wait, limit, middleware
        self.link, self.opened = None, 0

    def close(self):
        if self.link:
            self.link.close()
        self.link = None

    def run(self, case_id):
        """PASSED, KNOWN or FAILED."""
        case, expected = self.profile.cases[case_id], self.profile.expected(case_id)
        messages = self.profile.build(case_id, self.values)
        self.say("\n%s: %s" % (case_id, case["title"]))
        end, verdict = time.monotonic() + self.limit, PASSED
        for number, message in enumerate(messages, 1):
            result = self.deliver(message, end)
            self.say("  message %d of %d, sample %s: %s" % (number, len(messages), message.sample, result.outcome))
            for note in result.notes:
                self.say("    note: %s" % note)
            if result.outcome in expected:
                continue
            defect = self.profile.known_defect(case_id, result.outcome, result.answer)
            if defect:
                self.say("    Known defect of %s." % defect["middleware"])
            if defect and defect["middleware"] == self.middleware:
                verdict = KNOWN if verdict == PASSED else verdict
            else:
                if defect:
                    self.say("    Do you test this program? Add --middleware %s." % defect["middleware"])
                verdict = FAILED
            if result.outcome == "time-limit":
                break
        if case.get("note"):
            self.say("  %s" % case["note"])
        self.say("  %s (expected: %s)" % (verdict.upper(), " or ".join(expected)))
        return verdict

    def deliver(self, message, end):
        """Sends one message on an open connection. All work stops at the time end."""
        send = getattr(self, "send_" + self.profile.protocol)
        try:
            if self.link:
                self.link.deadline = end
                if not self.link.is_open():
                    self.close()  # the middleware closed the connection after the message before
            used = self.link is not None
            self.connect(end)
            result = send(message)
            if result.retry and used:
                self.close()
                self.connect(end)
                result = send(message)
        except LimitReached as problem:
            result = Result("time-limit", ["%s It is %g seconds." % (problem, self.limit)], close=True)
        except NoConnection as problem:
            result = Result("no-answer", [str(problem)])
        if result.close or self.profile.connection["session"] == "message" or self.link and self.link.closed:
            self.close()
        return result

    def connect(self, end):
        if self.link:
            return
        again = time.monotonic() + RECONNECT_SECONDS
        while True:
            left = end - time.monotonic()
            if left <= 0:
                raise LimitReached()
            try:
                self.link = self.open_link(left)
                break
            except SimError as problem:
                if isinstance(problem, LinkTimeout) and end - time.monotonic() < 0.05:
                    raise LimitReached()
                if not self.opened:
                    raise  # there is no middleware at all
                if time.monotonic() > again:
                    raise NoConnection(str(problem))
                time.sleep(0.2)
        self.opened += 1
        self.link.deadline = end

    def judge_orders(self, message, answer, notes):
        """The outcome for a request for orders. The content must be correct, not only the transport."""
        orders = self.profile.read("orders", answer)
        self.say("    orders: %s" % (", ".join("%(code)s for sample %(sampleId)s" % row for row in orders) or "none"))
        outcome, problem = self.profile.judge_orders(answer, orders, message.sample)
        return Result(outcome, notes + ([problem] if problem else []), answer)

    def send_astm(self, message):
        side = wire.astm_side(self.profile, self.link, "analyzer", self.wait)
        report = side.send(wire.astm_texts(self.profile, message.records), message.damage)
        notes = report.notes
        if report.sent_again:
            notes.append("%d frame(s) sent again after NAK." % report.sent_again)
        if report.damage_found:
            notes.append("The receiver found the wrong checksum.")
        if report.outcome != "accepted":
            return Result(report.outcome, notes, close=report.outcome == "no-answer",
                          retry=self.link.closed and not report.started)
        if report.damage_found is False:
            return Result("damage-missed", notes + ["The receiver accepted a frame with a wrong checksum."])
        if not message.query:
            return Result("accepted", notes)
        try:
            seconds = self.profile.options.get("orderAnswerSeconds", 30) if self.wait is None else self.wait
            received = side.receive(seconds)
        except (LinkTimeout, LinkClosed) as problem:
            return Result("no-answer", notes + ["No order message arrived. %s" % problem], close=True)
        notes += received.problems
        if not received.complete:
            return Result("incomplete", notes, close=True)
        try:
            text = b"".join(received.texts).decode(self.profile.connection["encoding"], "replace")
            return self.judge_orders(message, astm.parse(text), notes)
        except SimError as problem:
            return Result("not-readable", notes + [str(problem)])

    def send_form(self, message):
        seconds = self.profile.options.get("answerSeconds", 30) if self.wait is None else self.wait
        try:
            request = wire.form_request(self.profile, self.link, message.records)
        except OSError as problem:  # the middleware closed the connection before the address was read
            return Result("no-answer", ["The connection failed: %s" % problem], close=True)
        report = http_link.exchange(self.link, request, seconds)
        return Result(report.outcome, report.notes, close=True)  # each request says Connection: close

    def send_hl7(self, message):
        options, payload = self.profile.options, wire.hl7_payload(self.profile, message.records)
        notes, limit = [], options.get("maxMessageBytes")
        if limit and len(payload) + 3 > limit:
            notes.append("The message has %d bytes. The limit of this profile is %d." % (len(payload) + 3, limit))
        report = hl7_link.exchange(self.link, payload, message.control_id, options["answer"],
                                   options.get("answerSeconds", 30) if self.wait is None else self.wait,
                                   self.profile.connection["encoding"])
        notes += report.notes
        if message.query and report.outcome == "accepted":
            return self.judge_orders(message, report.answer, notes)
        return Result(report.outcome, notes, report.answer,
                      close=report.outcome in ("no-answer", "not-readable", "other-message"))


class NoConnection(SimError):
    """The middleware does not listen any more."""
