"""The test peer: a small middleware side, so that the simulator can be tried with no other program.

It follows the standards. It is not a copy of a real middleware, and it sends nothing to a server.
"""

import threading

from . import SimError, astm, form, hl7, hl7_link, http_link, wire
from .link import LinkClosed, LinkTimeout

FAULTS = {
    "busy": "refuses the first ENQ of each message (ASTM)",
    "nak": "refuses the first frame of each message one time (ASTM)",
    "refuse": "refuses each message",
    "silent": "reads, but never answers",
}


class Peer:

    def __init__(self, profile, values, say=print, fault=None, wait=None):
        if fault in ("busy", "nak") and profile.protocol != "astm":
            raise SimError("The fault %s is for ASTM profiles only." % fault)
        self.profile, self.values, self.say, self.fault, self.wait = profile, values, say, fault, wait
        self.received = []  # the parsed messages
        self.served = 0     # connections that are over
        self.side = None    # the ASTM side of this connection

    def serve(self, link):
        """Handles one connection until the other side closes it."""
        try:
            if self.profile.protocol == "astm":
                self.side = wire.astm_side(self.profile, link, "host", self.wait)
                self.set_fault()
            if self.fault == "silent":
                while True:
                    self.ignore(link)
            handle = {"astm": self.serve_astm, "hl7": self.serve_hl7, "form": self.serve_form}[self.profile.protocol]
            while handle(link):
                pass
        except LinkClosed:
            pass
        finally:
            link.close()
            self.served += 1

    def set_fault(self):
        """The faults of the next message."""
        self.side.refuse_enq = 1 if self.fault == "busy" else 0
        self.side.refuse_frames = {"nak": 1, "refuse": 10 ** 9}.get(self.fault, 0)

    @staticmethod
    def ignore(link):
        try:
            link.read_byte(0.5)
        except LinkTimeout:
            pass

    def note(self, message):
        self.received.append(message)
        for row in self.profile.read("results", message):
            self.say("  peer read: sample %s, %s" % (
                row["sampleId"], ", ".join("%s %s" % item for item in row.items() if item[0] != "sampleId")))
        if self.asked(message):
            self.say("  peer read: request for the orders of sample %s" % self.asked(message))

    def asked(self, message):
        if self.profile.protocol == "form":
            return ""  # a web form cannot ask for orders
        return message.get(self.profile.data["fields"]["query"]["sampleId"])

    def answer_kind(self, sample):
        return "noOrders" if sample == self.values.unknown else "orders"

    def serve_astm(self, link):
        try:
            sample = self.take(0.5)
        except LinkTimeout:
            return True
        asked = [sample] if sample else []
        while asked:
            sample = asked[0]
            records = self.profile.build_peer(self.answer_kind(sample), sample, "", self.values)
            report = self.side.send(wire.astm_texts(self.profile, records))
            if report.outcome == "contention":  # the analyzer goes first
                try:
                    other = self.take(self.wait or 30)
                except LinkTimeout:
                    self.say("  peer: the analyzer sent ENQ, and then no message.")
                    break
                asked += [other] if other else []
                continue
            if report.outcome != "accepted":
                self.say("  peer: the orders were not accepted: %s. %s" % (report.outcome, " ".join(report.notes)))
            asked.pop(0)
        return True

    def take(self, seconds):
        """Reads one message. Gives the sample number when the message asks for orders."""
        received = self.side.receive(seconds)
        self.set_fault()
        for problem in received.problems:
            self.say("  peer: %s" % problem)
        if not received.complete or not received.texts:
            return ""
        try:
            message = astm.parse(b"".join(received.texts).decode(self.profile.connection["encoding"], "replace"))
        except SimError as problem:
            self.say("  peer: %s" % problem)
            return ""
        self.note(message)
        return self.asked(message)

    def serve_form(self, link):
        """One HTTP request: a POST gets 200, other methods get 405, and a refused message gets 400."""
        try:
            link.unread(link.read_byte(0.5))  # a request starts; its rest can arrive later
            request = http_link.read_request(link, self.wait or 30)
        except http_link.NotHttp as problem:
            self.say("  peer: %s" % problem)
            http_link.write_response(link, 400, "Bad Request")
            return False
        except LinkTimeout:
            return True
        for problem in request.problems:
            self.say("  peer: %s" % problem)
        if request.method != "POST":
            self.say("  peer: %s is not accepted." % request.method)
            http_link.write_response(link, 405, "Method Not Allowed")
        elif self.fault == "refuse":
            http_link.write_response(link, 400, "Bad Request")
        else:
            self.note(form.parse(request.body.decode(self.profile.connection["encoding"], "replace")))
            http_link.write_response(link, 200, "OK", b"Response received and processed")
        return self.profile.connection["session"] == "keep"

    def serve_hl7(self, link):
        try:
            link.unread(link.read_byte(0.5))  # a message starts; its rest can arrive later
            payload, problems = hl7_link.read_frame(link, self.wait or 30)
        except hl7_link.NoFrame as problem:
            self.say("  peer: %s This arrived: %r" % (problem, problem.data[:80]))
            return True
        except LinkTimeout:
            return True
        for problem in problems:
            self.say("  peer: %s" % problem)
        sample, control_id, kind = "", "", "refusal"
        try:
            message = hl7.parse(payload.decode(self.profile.connection["encoding"], "replace"))
            control_id = message.get("MSH-10")
            if self.fault != "refuse" and message.get("MSH-9") and control_id:
                self.note(message)
                sample = self.asked(message)
                kind = self.answer_kind(sample) if sample else "answer"
        except SimError as problem:
            self.say("  peer: %s" % problem)
        mode = self.profile.options["answer"]
        if mode == "ack-bytes":
            byte = hl7_link.NAK if self.fault == "refuse" else hl7_link.ACK
            link.write(bytes([byte]) * hl7_link.ack_count(hl7_link.wrap(payload)))
        elif mode != "none":
            answer = wire.hl7_payload(self.profile, self.profile.build_peer(kind, sample, control_id, self.values))
            link.write(answer if mode == "text" else hl7_link.wrap(answer))
        return self.profile.connection["session"] == "keep"


def serve_all(peer, listener, once=False, trace=None):
    """Accepts connections one after the other until the port is closed."""
    while True:
        try:
            link = listener.accept(trace=trace)
        except LinkClosed:
            return
        peer.serve(link)
        if once:
            return


def start(peer, listener):
    thread = threading.Thread(target=serve_all, args=(peer, listener), daemon=True)
    thread.start()
    return thread
