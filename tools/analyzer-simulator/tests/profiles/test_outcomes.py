"""PASSED must be true: a middleware with a fault must not pass. Each test runs the command line on TCP."""

import os
import socket
import sys
import threading
import time
import unittest
from unittest import mock

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.dirname(os.path.dirname(HERE))]

from ansim import SimError, astm_link, frames, hl7_link, link, peer, profile, runner, wire  # noqa: E402
from fake_middleware import (END, HEADER, PATIENT, command, confirm_all, hl7_answer, host, order,  # noqa: E402
                             orders_answer, run_against)

SAMPLE = "990000001"
MSH = "MSH|^~\\&|LIS|MWSIM|BA400|Biosystems|20260102101500||%s|1|P|2.5.1"


class Outcomes(unittest.TestCase):

    def check(self, code, text, result):
        self.assertEqual(result[0], code, result)
        self.assertIn(text, result[1])
        self.assertIn({0: "PASSED", 1: "FAILED", 3: "KNOWN DEFECTS"}[code], result[1].splitlines()[-1])


class AstmOrders(Outcomes):

    def ask(self, texts, damage=None, case="order-request"):
        return run_against(orders_answer(texts, damage), "indiko-plus", case, "--wait", "2")

    def test_correct_answer(self):
        self.check(0, "orders: GLU", self.ask([HEADER, PATIENT, order(SAMPLE), END]))

    def test_refused_order_frame(self):
        self.check(1, "incomplete", self.ask([HEADER, PATIENT, order(SAMPLE), END], {"frame": 3, "times": 6}))

    def test_no_end_record(self):
        self.check(1, "wrong-answer", self.ask([HEADER]))
        self.check(1, "wrong-answer", self.ask([HEADER, PATIENT, order(SAMPLE)]))

    def test_end_record_with_an_error_code(self):
        self.check(1, "wrong-answer", self.ask([HEADER, PATIENT, order(SAMPLE), b"L|1|Q\r"]))

    def test_other_sample(self):
        self.check(1, "wrong-sample", self.ask([HEADER, PATIENT, order("990000002"), END]))
        self.check(1, "wrong-sample", self.ask([HEADER, PATIENT, order(SAMPLE), order("990000002"), END]))

    def test_no_orders(self):
        self.check(1, "no-orders", self.ask([HEADER, END]))
        self.check(0, "no-orders", self.ask([HEADER, END], case="order-request-unknown-sample"))


class Hl7Orders(Outcomes):

    def ask(self, *segments, kind="RSP^K11^RSP_K11", answered=None, words=()):
        def build(message):
            return [MSH % kind, "MSA|AA|" + (answered or message.get("MSH-10"))] + list(segments)
        return run_against(hl7_answer(build), "ba400", "order-request", "--wait", "2", *words)

    GOOD = ("QAK|1|OK", "SPM|1|%s||SER" % SAMPLE, "OBR|1|||CREATININE^CREATININE^A400")

    def test_correct_answer(self):
        self.check(0, "orders: CREATININE", self.ask(*self.GOOD))

    def test_plain_ack(self):
        self.check(1, "wrong-answer", self.ask(kind="ACK"))

    def test_error_in_the_query_status(self):
        self.check(1, "wrong-answer", self.ask("QAK|1|AE", *self.GOOD[1:]))

    def test_other_sample(self):
        self.check(1, "wrong-sample", self.ask("QAK|1|OK", "SPM|1|990000002||SER", self.GOOD[2]))

    def test_known_defect_counts_for_the_named_program_and_the_exact_answer_only(self):
        self.check(1, "no-orders", self.ask("QAK|1|OK"))
        known = ("--middleware", "limsmw")
        early = "|".join(["RSP^K11^RSP_K11", "tag"])
        message = "MSH|^~\\&|LIS|MWSIM|BA400|Biosystems||" + early + "|P|2.5.1"

        def ask(status, answered=None, words=known):
            return run_against(hl7_answer(lambda sent: [message, "MSA|AA|" + (answered or sent.get("MSH-10")),
                                                        "QAK|1|" + status]),
                               "ba400", "order-request", "--wait", "2", *words)
        self.check(3, "KNOWN DEFECT", ask("OK"))
        self.check(1, "--middleware limsmw", ask("OK", words=()))
        self.check(1, "wrong-answer", ask("AE"))
        self.check(1, "other-message", ask("OK", answered="other"))
        self.check(1, "no-orders", self.ask("QAK|1|OK", words=known))
        self.check(1, "wrong-answer", self.ask(kind="ACK", words=known))

    def test_message_without_a_type(self):
        def build(message):
            return [MSH % "ACK", "MSA|AA|other"]
        self.check(1, "other-message", run_against(hl7_answer(build), "ba400", "error", "--wait", "2",
                                                    "--middleware", "limsmw"))

        def refuse(message):
            return [MSH % "ACK", "MSA|AR|" + message.get("MSH-10")]
        self.check(0, "refused", run_against(hl7_answer(refuse), "ba400", "error", "--wait", "2"))


class Damage(Outcomes):

    def test_missed_checksum(self):
        words = ("indiko-plus", "error-checksum", "--wait", "2")
        self.check(1, "damage-missed", run_against(confirm_all, *words))
        self.check(3, "KNOWN DEFECT", run_against(confirm_all, *words, "--middleware", "ccmw-indikoplus"))

    def test_only_a_middleware_of_the_profile(self):
        code, _, err = command("send", "ba400", "normal", "--middleware", "ccmw-indikoplus")
        self.assertEqual(code, 2)
        self.assertIn("limsmw", err)


class Limits(Outcomes):

    def limited(self, handle, case="order-request"):
        result = run_against(handle, "indiko-plus", case, "--limit", "1.5")
        self.assertLess(result[4], 5)
        self.check(1, "time-limit", result)

    def test_bad_frame_for_ever(self):
        def handle(connection):
            host(connection).receive(5)
            connection.write(frames.ENQ)
            while True:
                connection.read_byte(5)
                connection.write(frames.build(1, HEADER, True, damage=True))
        self.limited(handle)

    def test_junk_for_ever(self):
        def handle(connection):
            host(connection).receive(5)
            connection.write(frames.ENQ)
            while True:
                connection.write(b"x")
                time.sleep(0.02)
        self.limited(handle)

    def test_junk_in_place_of_ack(self):
        def handle(connection):
            while True:
                connection.write(b"x" * 50)
                time.sleep(0.02)
        self.limited(handle, "normal")

    def test_slow_name_lookup(self):
        def slow(*args, **kwargs):
            time.sleep(1.5)
            raise OSError("no such name")
        with mock.patch.object(socket, "getaddrinfo", slow):
            code, out, _ = command("send", "indiko-plus", "normal", "--host", "mwsim.invalid", "--allow-remote",
                                   "--limit", "0.4")
        self.check(1, "time-limit", (code, out))

    def test_no_connection_before_the_limit_is_an_error(self):
        def open_link(left):
            raise link.LinkTimeout("No connection in 10 seconds.")
        one = runner.Runner(profile.load("indiko-plus"), open_link, profile.Values(), say=lambda text: None, limit=60)
        with self.assertRaisesRegex(SimError, "in 10 seconds"):
            one.run("normal")

    def test_limit_of_the_case_before_does_not_count(self):
        near, far = link.pair()
        one = runner.Runner(profile.load("indiko-plus"), None, profile.Values(), say=lambda text: None)
        one.link, near.deadline = near, time.monotonic() - 1
        far.write(frames.ACK)
        thread = threading.Thread(target=lambda: host(far).receive(5), daemon=True)
        thread.start()
        self.assertEqual(one.run("normal"), runner.PASSED)
        thread.join(5)
        one.close()
        far.close()

    def test_nobody_connects_to_serve(self):
        started = time.monotonic()
        code, out, _ = command("serve", "indiko-plus", "normal", "--port", "0", "--limit", "0.6")
        self.assertLess(time.monotonic() - started, 4)
        self.check(1, "time-limit", (code, out))


class Connections(Outcomes):

    def test_middleware_closes_after_each_case(self):
        for pause in (0, 0.05):
            def handle(connection):
                host(connection).receive(5)
                time.sleep(pause)
            result = run_against(handle, "indiko-plus", "normal", "text-result", "control", "--wait", "2")
            self.check(0, "3 passed", result)
            self.assertEqual(result[3], 3)

    def test_late_ack_does_not_count_for_the_next_message(self):
        """The first ENQ gets its ACK too late. The next case must not use it."""
        first = []

        def handle(connection):
            if not first:
                first.append(connection)
                connection.read_byte(5)
                time.sleep(1.3)
                connection.write(frames.ACK)
            else:
                host(connection).receive(5)
        code, out, _, connections, _ = run_against(handle, "indiko-plus", "normal", "control", "--wait", "1")
        self.assertEqual((code, connections), (1, 2), out)
        self.assertIn("1 passed", out)


    def test_unfinished_order_answer_ends_the_connection(self):
        """A late rest of the first answer must not count for the second request."""
        for outcome, start in (("no-answer", b""), ("incomplete", frames.ENQ)):
            first = []

            def handle(connection):
                if first:
                    return orders_answer([HEADER, PATIENT, order(SAMPLE), END])(connection)
                first.append(connection)
                host(connection).receive(5)
                connection.write(start)
                while True:
                    connection.read_byte(5)
            result = run_against(handle, "indiko-plus", "order-request", "order-request", "--wait", "0.5")
            self.check(1, "990000001: " + outcome, result)
            self.assertIn("1 passed", result[1])
            self.assertEqual(result[3], 2)


class TestPeer(unittest.TestCase):

    def test_hl7_frame_that_arrives_in_two_parts(self):
        near, far = link.pair()
        one = profile.load("ba400")
        helper = peer.Peer(one, profile.Values(), say=lambda text: None, wait=5)
        thread = threading.Thread(target=helper.serve, args=(far,), daemon=True)
        thread.start()
        frame = hl7_link.wrap(wire.hl7_payload(one, one.build("normal", profile.Values())[0].records))
        near.write(frame[:40])
        time.sleep(1.2)
        near.write(frame[40:])
        self.assertIn("|AA|", hl7_link.read_text(near, 3)[0].decode())
        near.close()
        thread.join(5)
        self.assertEqual(len(helper.received), 1)

    def test_silence_after_contention(self):
        near, far = link.pair()
        helper = peer.Peer(profile.load("indiko-plus"), profile.Values(), say=lambda text: None, wait=0.3)
        side = astm_link.AstmLink(near, astm_link.Timing(reply=2))
        errors = []

        def serve():
            try:
                helper.serve(far)
            except Exception as error:  # the test looks at it
                errors.append(error)
        thread = threading.Thread(target=serve, daemon=True)
        thread.start()
        side.send([HEADER, b"Q|1|^%s||ALL\r" % SAMPLE.encode(), END])
        self.assertEqual(near.read_byte(5), frames.ENQ[0])
        near.write(frames.ENQ)  # contention; then the analyzer is silent
        time.sleep(1.5)
        near.close()
        thread.join(5)
        self.assertFalse(thread.is_alive())
        self.assertEqual(errors, [])


if __name__ == "__main__":
    unittest.main()
