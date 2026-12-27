"""HL7 engine, answer mode "ack-bytes": the middleware answers each segment with one ACK byte, not with a message."""

import os
import socket
import sys
import threading
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

from ansim import SimError, hl7_link, link, profile  # noqa: E402

ORU = "MSH|^~\\&|SIM|LAB|LIS|H|20260102101500||ORU^R01|77|P|2.3.1\rOBR|1||4711\rOBX|1|NM|GLU^Glucose||5.4|mmol/L\r"
ACK, NAK = b"\x06", b"\x15"


class AckBytes(unittest.TestCase):

    def run_with(self, reply, seconds=0.5, close=False):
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
        report = hl7_link.exchange(near, ORU.encode(), "77", "ack-bytes", seconds)
        thread.join(5)
        near.close()
        far.close()
        self.assertEqual(seen, [ORU.encode()])
        return report

    def test_the_mode_is_known(self):
        self.assertIn("ack-bytes", hl7_link.MODES)

    def test_count_is_one_for_each_cr_of_the_frame(self):
        self.assertEqual(hl7_link.ack_count(hl7_link.wrap(ORU.encode())), 4)  # 3 segments and the CR after FS

    def test_one_ack_for_each_cr_is_accepted(self):
        self.assertEqual(self.run_with(ACK * 4).outcome, "accepted")

    def test_acks_in_separate_packets(self):
        left, right = socket.socketpair()
        near, far = link.Link(left), link.Link(right)

        def other():
            hl7_link.read_frame(far, 5)
            for _ in range(4):
                far.write(ACK)
        threading.Thread(target=other, daemon=True).start()
        self.assertEqual(hl7_link.exchange(near, ORU.encode(), "77", "ack-bytes", 2).outcome, "accepted")
        near.close()
        far.close()

    def test_missing_acks_are_no_answer(self):
        report = self.run_with(ACK * 3, seconds=0.3)
        self.assertEqual(report.outcome, "no-answer")
        self.assertIn("3 of 4", " ".join(report.notes))

    def test_no_ack_at_all(self):
        self.assertEqual(self.run_with(b"", seconds=0.2).outcome, "no-answer")

    def test_closed_connection_is_no_answer(self):
        self.assertEqual(self.run_with(ACK, close=True).outcome, "no-answer")

    def test_nak_is_refused(self):
        self.assertEqual(self.run_with(ACK + NAK + ACK * 2).outcome, "refused")

    def test_other_byte_is_not_readable(self):
        report = self.run_with(ACK + b"X" + ACK * 2)
        self.assertEqual(report.outcome, "not-readable")
        self.assertIn("X", " ".join(report.notes))


class ProfileCheck(unittest.TestCase):

    def test_ack_bytes_profile_cannot_ask_for_orders(self):
        data = profile.load("ba400").data
        data = dict(data, hl7=dict(data["hl7"], answer="ack-bytes"), peer={})
        with self.assertRaises(SimError) as problem:
            profile.Profile("test", data)
        self.assertIn("ack-bytes", str(problem.exception))


if __name__ == "__main__":
    unittest.main()
