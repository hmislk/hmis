"""Dimension engine: messages with fields, checksum, handshake and answers. No profile file is used here."""

import os
import sys
import threading
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

from ansim import dimension, link, profile  # noqa: E402
from ansim.profile import Outgoing  # noqa: E402

ACK, NAK, ENQ = bytes([6]), bytes([21]), bytes([5])


class Frames(unittest.TestCase):

    def test_bytes_of_a_poll_and_of_an_answer(self):
        # the two polls and the answer N, as bytes
        self.assertEqual(list(dimension.build(["P", "DIM1", "1", "1", "0"])),
                         [2, 80, 28, 68, 73, 77, 49, 28, 49, 28, 49, 28, 48, 28, 55, 57, 3])
        self.assertEqual(list(dimension.build(["P", "DIM1", "0", "1", "0"]))[-3:], [55, 56, 3])
        self.assertEqual(list(dimension.build(["N"])), [2, 78, 28, 54, 65, 3])

    def test_checksum_is_the_sum_after_stx_modulo_256(self):
        self.assertEqual(dimension.checksum(b"\x1c"), b"1C")
        self.assertEqual(dimension.checksum(b"\xff\x06"), b"05")  # 261 is 0x105
        self.assertEqual(dimension.checksum(bytes([16] * 16)), b"00")

    def test_message_and_back(self):
        fields = ["R", "*", "", "A B", "1"]
        inner = dimension.build(fields)[1:-1]
        self.assertEqual(dimension.parse(inner), (fields, True))

    def test_wrong_checksum(self):
        self.assertEqual(dimension.parse(dimension.build(["N"], damage=True)[1:-1]), (["N"], False))
        self.assertFalse(dimension.parse(b"no field mark")[1])

    def test_empty_field_at_the_end_is_kept(self):
        self.assertEqual(dimension.parse(dimension.build(["M", "A", ""])[1:-1])[0], ["M", "A", ""])

    def test_characters_that_would_change_the_message_are_hidden(self):
        fields = dimension.parse(dimension.build(["A\x1cB\x03C", "\u00e9"])[1:-1])[0]
        self.assertEqual(fields, ["A?B?C", "?"])


class Events(unittest.TestCase):

    def setUp(self):
        self.near, self.far = link.pair()

    def tearDown(self):
        self.near.close()
        self.far.close()

    def test_control_bytes_and_messages(self):
        self.near.write(ACK + NAK + ENQ + bytes([4]) + dimension.build(["N"]))
        self.assertEqual([dimension.read_event(self.far, 2)[0] for _ in range(4)], ["ack", "nak", "enq", "eot"])
        self.assertEqual(dimension.read_event(self.far, 2), ("message", b"N\x1c6A"))

    def test_byte_0_and_other_bytes_between_messages_are_skipped(self):
        self.near.write(b"\x00xy" + dimension.build(["N"]) + b"\x00" + ACK)
        self.assertEqual(dimension.read_event(self.far, 2)[0], "message")
        self.assertEqual(dimension.read_event(self.far, 2)[0], "ack")

    def test_message_in_pieces(self):
        frame = dimension.build(["P", "X"])
        for index in range(0, len(frame), 3):
            self.near.write(frame[index:index + 3])
        self.assertEqual(dimension.parse(dimension.read_event(self.far, 2)[1])[0], ["P", "X"])

    def test_not_complete_message_is_a_timeout(self):
        self.near.write(dimension.build(["N"])[:-1])
        with self.assertRaises(link.LinkTimeout):
            dimension.read_event(self.far, 0.2)

    def test_closed_connection(self):
        self.near.close()
        with self.assertRaises(link.LinkClosed):
            dimension.read_event(self.far, 2)


class Profile:
    """The parts of a profile that the runner needs."""
    name, protocol = "test", "dimension"
    connection = {"encoding": "ascii", "session": "keep", "role": "client"}
    options = {"replySeconds": 1, "answerSeconds": 1, "enq": "first"}


def message(fields, sample="S1", damage=None):
    return Outgoing(fields, "1", sample, False, damage)


ORDERS = ["D", "0", "0", "A", "P", "S1", "1", "", "1", "1", "**", "1", "2", "GLUC", "CREA"]


class PeerLimits(unittest.TestCase):

    def test_peer_does_not_loop_over_a_huge_test_count(self):
        helper = dimension.Peer(profile.load("dimension"), profile.Values(), say=lambda text: None)
        near, far = link.pair()
        fields = ["R", "1", "1", "S1", "", "", "", "", "", "", "1" + "0" * 20, "GLU", "1"]
        errors = []

        def results():
            try:
                helper.results(near, "R", fields)
            except Exception as error:  # an error in a thread does not fail a test
                errors.append(error)
        thread = threading.Thread(target=results, daemon=True)
        thread.start()
        thread.join(3)
        self.assertFalse(thread.is_alive())
        self.assertEqual(errors, [])
        near.close()
        far.close()


class Exchange(unittest.TestCase):
    """The runner sends one message, and a thread plays the middleware. script gives what it writes for each event."""

    def run_against(self, fields, script, damage=None, options=None, enquired=False):
        near, far = link.pair()
        lines, got = [], []
        one = dimension.Runner(Profile(), None, None, say=lines.append)
        if options:
            one.profile = type("P", (Profile,), {"options": dict(Profile.options, **options)})()
        one.link = near
        one.enquired = near if enquired else None

        def middleware():
            try:
                for answer in script:
                    kind, body = dimension.read_event(far, 2)
                    got.append(kind if body is None else dimension.parse(body)[0])
                    if answer:
                        far.write(answer if isinstance(answer, bytes) else answer())
            except link.SimError:
                pass
        thread = threading.Thread(target=middleware, daemon=True)
        thread.start()
        result = one.send_dimension(message(fields, damage=damage))
        thread.join(5)
        near.close()
        far.close()
        return result, got, lines

    def test_result_and_acceptance(self):
        result, got, _ = self.run_against(["R", "x"], [ACK, ACK + dimension.build(["M", "A", ""]) + b"\x00", None])
        self.assertEqual(result.outcome, "accepted")
        self.assertEqual(got, ["enq", ["R", "x"], "ack"])  # the analyzer answers the message of the middleware with ACK

    def test_reject_and_nak_after_the_message(self):
        result, _, _ = self.run_against(["R", "x"], [ACK, ACK + dimension.build(["M", "R", "1"]), None])
        self.assertEqual(result.outcome, "refused")
        result, _, _ = self.run_against(["R", "x"], [ACK, ACK + NAK])
        self.assertEqual(result.outcome, "refused")

    def test_nak_in_place_of_ack(self):
        result, _, _ = self.run_against(["R", "x"], [NAK])
        self.assertEqual((result.outcome, result.notes[0]), ("refused", "The middleware answered NAK to ENQ."))
        result, _, _ = self.run_against(["R", "x"], [ACK, NAK])
        self.assertIn("the message", result.notes[0])

    def test_no_answer(self):
        result, _, _ = self.run_against(["R", "x"], [ACK, ACK])
        self.assertEqual(result.outcome, "no-answer")
        result, _, _ = self.run_against(["R", "x"], [None])
        self.assertEqual(result.outcome, "no-answer")

    def test_enq_once_for_a_connection(self):
        result, got, _ = self.run_against(["M", "A"], [ACK], enquired=True)
        self.assertEqual((result.outcome, got), ("sent", [["M", "A"]]))
        result, got, _ = self.run_against(["M", "A"], [ACK, ACK], options={"enq": "each"}, enquired=True)
        self.assertEqual(got, ["enq", ["M", "A"]])

    def test_message_with_no_answer_is_sent(self):
        result, _, _ = self.run_against(["M", "A"], [ACK, ACK])
        self.assertEqual(result.outcome, "sent")

    def test_polls(self):
        for answer in (["N"], ORDERS):
            result, _, _ = self.run_against(["P", "DIM1", "0", "1", "0"], [ACK, ACK + dimension.build(answer)])
            self.assertEqual(result.outcome, "accepted")
        result, _, _ = self.run_against(["P", "DIM1", "0", "1", "0"], [ACK, ACK + dimension.build(["M", "A"])])
        self.assertEqual(result.outcome, "wrong-answer")

    def test_orders_of_an_inquiry(self):
        result, _, lines = self.run_against(["I", "S1"], [ACK, ACK + dimension.build(ORDERS)])
        self.assertEqual(result.outcome, "accepted")
        self.assertIn("GLUC for sample S1, CREA for sample S1", lines[0])

    def test_no_orders_other_sample_and_a_list_that_is_not_correct(self):
        result, _, _ = self.run_against(["I", "S1"], [ACK, ACK + dimension.build(["N"])])
        self.assertEqual(result.outcome, "no-orders")
        result, _, _ = self.run_against(["I", "S1"], [ACK, ACK + dimension.build(ORDERS[:5] + ["S2"] + ORDERS[6:])])
        self.assertEqual(result.outcome, "wrong-sample")
        result, _, _ = self.run_against(["I", "S1"], [ACK, ACK + dimension.build(ORDERS[:-1])])
        self.assertEqual(result.outcome, "wrong-answer")
        result, _, _ = self.run_against(["I", "S1"], [ACK, ACK + dimension.build(ORDERS[:12] + ["x"])])
        self.assertEqual(result.outcome, "wrong-answer")
        result, _, _ = self.run_against(["I", "S1"], [ACK, ACK + dimension.build(ORDERS[:12] + ["0"])])
        self.assertEqual(result.outcome, "no-orders")

    def test_answer_with_a_wrong_checksum_gets_nak(self):
        result, got, _ = self.run_against(["P", "X"], [ACK, ACK + dimension.build(["N"], damage=True), None])
        self.assertEqual(result.outcome, "wrong-answer")
        self.assertEqual(got[-1], "nak")

    def test_wrong_checksum_found_and_missed(self):
        result, _, _ = self.run_against(["R", "x"], [ACK, ACK], damage=True)
        self.assertEqual(result.outcome, "damage-missed")
        result, _, _ = self.run_against(["R", "x"], [ACK, NAK], damage=True)
        self.assertEqual(result.outcome, "refused")

    def test_closed_connection_before_the_first_answer_is_a_retry(self):
        near, far = link.pair()
        far.close()
        one = dimension.Runner(Profile(), None, None, say=lambda text: None)
        one.link = near
        result = one.send_dimension(message(["P", "X"]))
        self.assertEqual((result.outcome, result.retry), ("no-answer", True))
        near.close()


if __name__ == "__main__":
    unittest.main()
