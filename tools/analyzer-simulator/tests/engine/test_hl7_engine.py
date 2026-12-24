"""HL7 engine: MLLP frames, messages and answers. No profile is used here."""

import os
import socket
import sys
import threading
import time
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

from ansim import SimError, hl7, hl7_link, link  # noqa: E402

ORU = "MSH|^~\\&|SIM|LAB|LIS|H|20260102101500||ORU^R01|77|P|2.3.1\rOBR|1||4711\rOBX|1|NM|GLU^Glucose||5.4|mmol/L\r"


def answer(code="AA", control="77", end="\r"):
    return end.join(["MSH|^~\\&|LIS|H|SIM|LAB|20260102101501||ACK^R01|9|P|2.3.1", "MSA|%s|%s" % (code, control)]) + end


class Mllp(unittest.TestCase):

    def setUp(self):
        left, right = socket.socketpair()
        self.near, self.far = link.Link(left), link.Link(right)

    def tearDown(self):
        self.near.close()
        self.far.close()

    def test_frame_layout(self):
        self.assertEqual(hl7_link.wrap(b"MSH\r"), b"\x0bMSH\r\x1c\x0d")

    def test_frame_and_back(self):
        self.near.write(hl7_link.wrap(b"MSH\r"))
        self.assertEqual(hl7_link.read_frame(self.far, 2), (b"MSH\r", []))

    def test_two_frames_in_one_packet(self):
        self.near.write(hl7_link.wrap(b"one") + hl7_link.wrap(b"two"))
        self.assertEqual([hl7_link.read_frame(self.far, 2)[0] for _ in range(2)], [b"one", b"two"])

    def test_bytes_before_the_frame_are_reported(self):
        self.near.write(b"\n" + hl7_link.wrap(b"one"))
        payload, problems = hl7_link.read_frame(self.far, 2)
        self.assertEqual(payload, b"one")
        self.assertIn("before", problems[0])

    def test_missing_last_byte_is_reported(self):
        self.near.write(b"\x0bone\x1c" + hl7_link.wrap(b"two"))
        payload, problems = hl7_link.read_frame(self.far, 2)
        self.assertEqual(payload, b"one")
        self.assertEqual(len(problems), 1)
        self.assertEqual(hl7_link.read_frame(self.far, 2), (b"two", []))

    def test_wait_for_the_last_byte_is_inside_the_time_limit(self):
        for read in (hl7_link.read_frame, hl7_link.read_text):
            self.near.write(b"\x0bone\x1c")
            started = time.monotonic()
            payload, problems = read(self.far, 0.2)
            self.assertLess(time.monotonic() - started, 0.7)
            self.assertEqual((payload, len(problems)), (b"one", 1))
            self.assertIn("no CR", problems[0])

    def test_no_complete_frame(self):
        self.near.write(b"\x0bone")
        with self.assertRaises(link.LinkTimeout):
            hl7_link.read_frame(self.far, 0.2)


class Messages(unittest.TestCase):

    def test_field_numbers_are_those_of_the_standard(self):
        message = hl7.parse(ORU)
        self.assertEqual(message.get("MSH-1"), "|")
        self.assertEqual(message.get("MSH-2"), "^~\\&")
        self.assertEqual(message.get("MSH-9"), "ORU^R01")
        self.assertEqual(message.get("MSH-9.2"), "R01")
        self.assertEqual(message.get("MSH-10"), "77")
        self.assertEqual(message.get("OBR-3"), "4711")
        self.assertEqual(message.get("OBX-3.1"), "GLU")
        self.assertEqual(message.get("OBX-5"), "5.4")

    def test_repetitions(self):
        text = "MSH|^~\\&|A\rPID|||1^^^X~2^^^Y\r"
        self.assertEqual(hl7.parse(text).get_all("PID-3.1"), ["1", "2"])

    def test_escape_and_back(self):
        text = "a|b^c~d\\e&f"
        escaped = hl7.escape(text, hl7.STANDARD)
        self.assertEqual(escaped, "a\\F\\b\\S\\c\\R\\d\\E\\e\\T\\f")
        self.assertEqual(hl7.parse("MSH|^~\\&|A\rNTE|1||%s\r" % escaped).get("NTE-3"), text)

    def test_line_feed_between_segments_is_reported(self):
        message = hl7.parse(answer(end="\n"))
        self.assertEqual(message.get("MSA-1"), "AA")
        self.assertIn("LF", message.problems[0])
        self.assertEqual(hl7.parse(answer()).problems, [])

    def test_text_that_is_no_message(self):
        for text in ("", "Plain text", "MSA|AA|1\r", "MSH|\r"):
            with self.assertRaises(SimError):
                hl7.parse(text)


class Answers(unittest.TestCase):

    def test_codes(self):
        for code, outcome in (("AA", "accepted"), ("CA", "accepted"), ("AE", "refused"), ("AR", "refused"),
                              ("CE", "refused"), ("CR", "refused"), ("", "not-readable"), ("XX", "not-readable")):
            self.assertEqual(hl7.judge(hl7.parse(answer(code)), "77")[0], outcome, code)

    def test_answer_for_another_message(self):
        outcome, notes = hl7.judge(hl7.parse(answer(control="78")), "77")
        self.assertEqual(outcome, "other-message")
        self.assertIn("78", notes[0])

    def test_answer_without_msa(self):
        self.assertEqual(hl7.judge(hl7.parse("MSH|^~\\&|A\r"), "77")[0], "not-readable")


class Exchange(unittest.TestCase):

    def run_with(self, mode, reply, close=False, seconds=1.0):
        left, right = socket.socketpair()
        near, far = link.Link(left), link.Link(right)
        seen = []

        def other():
            seen.append(hl7_link.read_frame(far, 5)[0])
            if reply:
                far.write(reply)
            if close:
                far.close()

        thread = threading.Thread(target=other, daemon=True)
        thread.start()
        report = hl7_link.exchange(near, ORU.encode(), "77", mode, seconds)
        thread.join(5)
        near.close()
        far.close()
        self.assertEqual(seen, [ORU.encode()])
        return report

    def test_answer_in_a_frame(self):
        report = self.run_with("mllp", hl7_link.wrap(answer().encode()))
        self.assertEqual((report.outcome, report.answer.get("MSA-2")), ("accepted", "77"))

    def test_refused(self):
        self.assertEqual(self.run_with("mllp", hl7_link.wrap(answer("AE").encode())).outcome, "refused")

    def test_text_answer_without_a_frame(self):
        report = self.run_with("text", b"\n" + answer().encode(), close=True)
        self.assertEqual(report.outcome, "accepted")
        self.assertIn("MLLP", " ".join(report.notes))

    def test_text_answer_can_have_a_frame(self):
        report = self.run_with("text", hl7_link.wrap(answer().encode()), close=True)
        self.assertEqual((report.outcome, report.notes), ("accepted", []))

    def test_text_answer_when_the_other_side_stays_connected(self):
        self.assertEqual(self.run_with("text", answer().encode(), seconds=0.4).outcome, "accepted")

    def test_answer_without_a_frame_is_an_error_in_mllp_mode(self):
        report = self.run_with("mllp", answer().encode(), seconds=0.4)
        self.assertEqual(report.outcome, "not-readable")
        self.assertIn("MSH", " ".join(report.notes))

    def test_no_answer(self):
        self.assertEqual(self.run_with("mllp", b"", seconds=0.2).outcome, "no-answer")
        self.assertEqual(self.run_with("text", b"\n", close=True).outcome, "no-answer")

    def test_complete_frame_ends_the_wait_in_text_mode(self):
        started = time.monotonic()
        report = self.run_with("text", b"\n" + hl7_link.wrap(answer().encode()), seconds=5)
        self.assertEqual(report.outcome, "accepted")
        self.assertLess(time.monotonic() - started, 2)

    def test_answer_that_is_no_message(self):
        report = self.run_with("text", b"Plain text", close=True)
        self.assertEqual(report.outcome, "not-readable")

    def test_no_answer_is_expected(self):
        self.assertEqual(self.run_with("none", b"").outcome, "sent")


if __name__ == "__main__":
    unittest.main()
