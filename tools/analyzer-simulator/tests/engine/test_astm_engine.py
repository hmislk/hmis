"""ASTM engine: frames, link rules and records. No profile is used here."""

import os
import sys
import threading
import time
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

from ansim import SimError, astm, astm_link, frames, link  # noqa: E402
from ansim.frames import ACK, CR, ENQ, EOT, ETB, ETX, LF, NAK, STX  # noqa: E402

FAST = astm_link.Timing(reply=0.4, frame=0.4, contention=0.05, busy=0.05, tries=3)


def pair():
    return link.pair()


class Other(threading.Thread):
    """Runs the other side of a connection. join_result() gives its answer, or raises its error."""

    def __init__(self, work, *args):
        super().__init__(daemon=True)
        self.work, self.args, self.result, self.error = work, args, None, None
        self.start()

    def run(self):
        try:
            self.result = self.work(*self.args)
        except Exception as error:  # given to the test by join_result
            self.error = error

    def join_result(self):
        self.join(10)
        if self.is_alive():
            raise AssertionError("The other side did not end.")
        if self.error:
            raise self.error
        return self.result


def script(line, steps):
    """A side with fixed answers. Each step is (bytes to wait for, bytes to send)."""
    seen = []
    for wanted, answer in steps:
        got = b""
        while not got.endswith(wanted):
            got += bytes([line.read_byte(5)])
        seen.append(got)
        line.write(answer)
    return seen


class Frames(unittest.TestCase):

    def test_checksum_covers_number_text_and_end_byte(self):
        # By hand: '1' (0x31) + 'H' (0x48) + CR (0x0D) + ETX (0x03) = 0x89.
        self.assertEqual(frames.checksum(b"1H\r\x03"), b"89")

    def test_checksum_has_two_digits(self):
        self.assertEqual(frames.checksum(b"\x03"), b"03")
        self.assertEqual(frames.checksum(b"\xff\x02"), b"01")

    def test_frame_layout(self):
        self.assertEqual(frames.build(1, b"H\r", True), STX + b"1H\r" + ETX + b"89" + CR + LF)

    def test_damaged_frame_has_another_checksum(self):
        self.assertNotEqual(frames.build(1, b"H\r", True, damage=True), frames.build(1, b"H\r", True))

    def test_long_text_uses_etb_until_the_last_frame(self):
        parts = frames.split([b"x" * 500], 240)
        self.assertEqual([(number, len(text), last) for number, text, last in parts],
                         [(1, 240, False), (2, 240, False), (3, 20, True)])
        self.assertIn(ETB, frames.build(*parts[0]))
        self.assertNotIn(ETX, frames.build(*parts[0]))

    def test_frame_number_goes_from_7_to_0(self):
        self.assertEqual([number for number, _, _ in frames.split([b"x"] * 10, 240)], [1, 2, 3, 4, 5, 6, 7, 0, 1, 2])

    def test_control_characters_are_not_allowed_in_the_text(self):
        with self.assertRaises(SimError):
            frames.split([b"H|\x03|\r"], 240)

    def test_frame_size_must_be_positive(self):
        for size in (0, -1):
            with self.assertRaises(SimError):
                frames.split([b"H\r"], size)
        self.assertEqual(frames.split([b""], 1), [(1, b"", True)])


class LinkRules(unittest.TestCase):

    def setUp(self):
        self.near, self.far = pair()
        self.analyzer = astm_link.AstmLink(self.near, FAST)
        self.host = astm_link.AstmLink(self.far, FAST, role="host")

    def tearDown(self):
        self.near.close()
        self.far.close()

    def test_message_arrives_and_the_order_of_bytes_is_correct(self):
        steps = [(ENQ, ACK), (b"\r\n", ACK), (b"\r\n", ACK), (EOT, b"")]
        other = Other(script, self.far, steps)
        report = self.analyzer.send([b"H\r", b"L\r"])
        self.assertEqual(report.outcome, "accepted")
        self.assertEqual(other.join_result(), [ENQ, frames.build(1, b"H\r", True), frames.build(2, b"L\r", True), EOT])

    def test_both_sides_of_the_engine_understand_each_other(self):
        texts = [b"H\r", b"y" * 700 + b"\r"] + [b"R\r"] * 9
        other = Other(self.host.receive, 2)
        self.assertEqual(self.analyzer.send(texts).outcome, "accepted")
        received = other.join_result()
        self.assertTrue(received.complete)
        self.assertEqual(received.texts, texts)
        self.assertEqual(received.problems, [])

    def test_frame_is_sent_again_after_nak(self):
        steps = [(ENQ, ACK), (b"\r\n", NAK), (b"\r\n", ACK), (EOT, b"")]
        other = Other(script, self.far, steps)
        report = self.analyzer.send([b"H\r"])
        self.assertEqual((report.outcome, report.sent_again), ("accepted", 1))
        seen = other.join_result()
        self.assertEqual(seen[1], seen[2])

    def test_sender_stops_with_eot_after_too_many_nak(self):
        other = Other(script, self.far, [(ENQ, ACK)] + [(b"\r\n", NAK)] * 3 + [(EOT, b"")])
        self.assertEqual(self.analyzer.send([b"H\r"]).outcome, "refused")
        self.assertEqual(other.join_result()[-1], EOT)

    def test_no_answer_to_enq(self):
        report = self.analyzer.send([b"H\r"])
        self.assertEqual(report.outcome, "no-answer")
        self.assertEqual([self.far.read_byte(1), self.far.read_byte(1)], [ENQ[0], EOT[0]])

    def test_no_answer_to_a_frame(self):
        other = Other(script, self.far, [(ENQ, ACK), (b"\r\n", b""), (EOT, b"")])
        self.assertEqual(self.analyzer.send([b"H\r"]).outcome, "no-answer")
        other.join_result()

    def test_busy_receiver_gets_enq_again(self):
        other = Other(script, self.far, [(ENQ, NAK), (ENQ, ACK), (b"\r\n", ACK), (EOT, b"")])
        self.assertEqual(self.analyzer.send([b"H\r"]).outcome, "accepted")
        other.join_result()

    def test_eot_in_place_of_ack_counts_as_ack(self):
        other = Other(script, self.far, [(ENQ, ACK), (b"\r\n", EOT), (b"\r\n", ACK), (EOT, b"")])
        report = self.analyzer.send([b"H\r", b"L\r"])
        self.assertEqual(report.outcome, "accepted")
        self.assertIn("stop", " ".join(report.notes))
        other.join_result()

    def test_contention_analyzer_wins(self):
        def host():
            first = self.host.send([b"H\r"])
            return first.outcome, self.host.receive(2)

        other = Other(host)
        # The ENQ of the host is in the buffer before the analyzer starts.
        self.assertEqual(self.near.read_byte(2), ENQ[0])
        self.near.unread(ENQ[0])
        report = self.analyzer.send([b"H\r", b"L\r"])
        outcome, received = other.join_result()
        self.assertEqual((report.outcome, outcome), ("accepted", "contention"))
        self.assertEqual(received.texts, [b"H\r", b"L\r"])

    def test_receiver_refuses_a_wrong_checksum_and_takes_the_correct_frame(self):
        other = Other(self.host.receive, 2)
        report = self.analyzer.send([b"H\r", b"R\r"], damage={"frame": 2, "times": 1})
        received = other.join_result()
        self.assertEqual((report.outcome, report.sent_again, report.damage_found), ("accepted", 1, True))
        self.assertEqual(received.texts, [b"H\r", b"R\r"])
        self.assertIn("checksum", received.problems[0])

    def test_sender_sees_that_the_receiver_missed_the_damage(self):
        other = Other(script, self.far, [(ENQ, ACK), (b"\r\n", ACK), (EOT, b"")])
        self.assertIs(self.analyzer.send([b"H\r"], damage={"frame": 1, "times": 1}).damage_found, False)
        other.join_result()

    def test_receiver_drops_a_repeated_frame(self):
        other = Other(self.host.receive, 2)
        for data in (ENQ, frames.build(1, b"H\r", True), frames.build(1, b"H\r", True), frames.build(2, b"L\r", True)):
            self.near.write(data)
            self.assertEqual(self.near.read_byte(2), ACK[0])
        self.near.write(EOT)
        self.assertEqual(other.join_result().texts, [b"H\r", b"L\r"])

    def test_receiver_refuses_a_wrong_frame_number(self):
        other = Other(self.host.receive, 2)
        self.near.write(ENQ)
        self.assertEqual(self.near.read_byte(2), ACK[0])
        self.near.write(frames.build(3, b"H\r", True))
        self.assertEqual(self.near.read_byte(2), NAK[0])
        self.near.write(EOT)
        self.assertEqual(other.join_result().texts, [])

    def test_receiver_gives_up_when_the_sender_is_silent(self):
        other = Other(self.host.receive, 2)
        self.near.write(ENQ)
        self.assertEqual(self.near.read_byte(2), ACK[0])
        self.near.write(frames.build(1, b"H\r", True))
        received = other.join_result()
        self.assertFalse(received.complete)

    def test_text_that_ends_in_etb_is_not_complete(self):
        other = Other(self.host.receive, 2)
        for data in (ENQ, frames.build(1, b"H", False)):
            self.near.write(data)
            self.assertEqual(self.near.read_byte(2), ACK[0])
        self.near.write(EOT)
        self.assertFalse(other.join_result().complete)

    def test_no_message_at_all(self):
        with self.assertRaises(link.LinkTimeout):
            self.host.receive(0.1)

    def test_closed_connection(self):
        self.far.close()
        self.assertEqual(self.analyzer.send([b"H\r"]).outcome, "no-answer")

    def test_old_input_does_not_count_as_an_answer(self):
        self.far.write(ACK)
        time.sleep(0.05)
        report = self.analyzer.send([b"H\r"])
        self.assertEqual(report.outcome, "no-answer")
        self.assertIn("ENQ", report.notes[-1])

    def test_each_enq_gets_its_answer_read(self):
        other = Other(script, self.far, [(ENQ, NAK)] * 3 + [(EOT, b"")])
        self.assertEqual(self.analyzer.send([b"H\r"]).outcome, "refused")
        self.assertEqual(other.join_result(), [ENQ] * 3 + [EOT])

    def test_host_that_confirms_the_enq_of_the_analyzer_in_contention(self):
        other = Other(script, self.far, [(ENQ, ENQ + ACK), (b"\r\n", ACK), (EOT, b"")])
        self.assertEqual(self.analyzer.send([b"H\r"]).outcome, "accepted")
        self.assertEqual(other.join_result()[1:], [frames.build(1, b"H\r", True), EOT])

    def test_message_with_a_refused_last_frame_is_not_complete(self):
        other = Other(self.host.receive, 2)
        for data, answer in ((ENQ, ACK), (frames.build(1, b"H\r", True), ACK),
                             (frames.build(2, b"O\r", True, damage=True), NAK)):
            self.near.write(data)
            self.assertEqual(self.near.read_byte(2), answer[0])
        self.near.write(EOT)
        self.assertFalse(other.join_result().complete)

    def test_repeated_frame_does_not_replace_a_refused_frame(self):
        one, two = frames.build(1, b"H\r", True), frames.build(2, b"O\r", True)
        bad_one, bad_two = (frames.build(1, b"H\r", True, damage=True), frames.build(2, b"O\r", True, damage=True))
        for steps, complete in (
                (((one, ACK), (bad_two, NAK), (one, ACK)), False),
                (((one, ACK), (bad_two, NAK), (bad_one, NAK), (one, ACK)), False),
                (((one, ACK), (bad_two, NAK), (one, ACK), (two, ACK)), True),
                (((one, ACK), (bad_one, NAK), (one, ACK)), True)):
            other = Other(self.host.receive, 2)
            for data, answer in ((ENQ, ACK),) + steps:
                self.near.write(data)
                self.assertEqual(self.near.read_byte(2), answer[0])
            self.near.write(EOT)
            self.assertEqual(other.join_result().complete, complete, steps)

    def test_frame_without_a_number_is_refused(self):
        other = Other(self.host.receive, 2)
        self.near.write(ENQ)
        self.assertEqual(self.near.read_byte(2), ACK[0])
        body = b"H|x\r" + ETX
        self.near.write(STX + body + frames.checksum(body) + CR + LF)
        self.assertEqual(self.near.read_byte(2), NAK[0])
        self.near.write(EOT)
        received = other.join_result()
        self.assertFalse(received.complete)
        self.assertIn("no frame number", received.problems[0])

    def test_junk_does_not_start_the_time_limit_again(self):
        other = Other(self.host.receive, 2)
        self.near.write(ENQ)
        self.assertEqual(self.near.read_byte(2), ACK[0])
        for _ in range(12):
            time.sleep(0.1)
            try:
                self.near.write(b"x")
            except link.LinkClosed:
                break
        self.assertFalse(other.is_alive())
        self.assertFalse(other.join_result().complete)

    def test_refusals_of_the_test_peer(self):
        self.host.refuse_enq, self.host.refuse_frames = 1, 1
        other = Other(self.host.receive, 2)
        report = self.analyzer.send([b"H\r"])
        self.assertEqual((report.outcome, report.sent_again), ("accepted", 1))
        self.assertEqual(other.join_result().texts, [b"H\r"])


class Records(unittest.TestCase):
    TEXT = "H|\\^&|||SIM\rP|1||77\rO|1|4711^2||^^^GLU\\^^^CREA|R\rR|1|^^^GLU|5.4|mmol/L\rL|1|N\r"

    def test_field_numbers_are_those_of_the_standard(self):
        message = astm.parse(self.TEXT)
        self.assertEqual([record.name for record in message.records], list("HPORL"))
        self.assertEqual(message.get("O-3.1"), "4711")
        self.assertEqual(message.get("O-3"), "4711^2")
        self.assertEqual(message.get("R-3.4"), "GLU")
        self.assertEqual(message.get("L-3"), "N")
        self.assertEqual(message.get("H-2"), "\\^&")

    def test_all_repetitions(self):
        self.assertEqual(astm.parse(self.TEXT).get_all("O-5.4"), ["GLU", "CREA"])

    def test_missing_parts_are_empty(self):
        message = astm.parse(self.TEXT)
        for path in ("R-40", "R-3.9", "Q-3", "C-1"):
            self.assertEqual(message.get(path), "")

    def test_delimiters_come_from_the_header(self):
        message = astm.parse("H!~*+\rO!1!4711*2!!***GLU~***CREA\r")
        self.assertEqual(message.get("O-3.1"), "4711")
        self.assertEqual(message.get_all("O-5.4"), ["GLU", "CREA"])

    def test_escape_and_back(self):
        text = "a|b\\c^d&e"
        escaped = astm.escape(text, astm.STANDARD)
        self.assertEqual(escaped, "a&F&b&R&c&S&d&E&e")
        self.assertEqual(astm.parse("H|\\^&\rC|1|I|" + escaped + "\r").get("C-4"), text)

    def test_message_without_header_is_refused(self):
        for text in ("", "R|1|^^^GLU|5.4\r", "H|\r", "H||||\r"):
            with self.assertRaises(SimError):
                astm.parse(text)


if __name__ == "__main__":
    unittest.main()
