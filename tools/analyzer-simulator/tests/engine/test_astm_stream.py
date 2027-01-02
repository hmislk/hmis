"""ASTM stream mode: ENQ, frames with no frame number, EOT, and no answer from the other side."""

import os
import socket
import sys
import threading
import time
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

from ansim import SimError, astm_stream, frames, link  # noqa: E402

H, L = b"H|\\^&|||SIM\r", b"L|1|N\r"


def frame(text, end=frames.ETX, damage=False):
    check = frames.checksum(text + end)
    if damage:
        check = b"00" if check != b"00" else b"01"
    return frames.STX + text + end + check + b"\r\n"


class Pair(unittest.TestCase):

    def setUp(self):
        left, right = socket.socketpair()
        self.near, self.far = link.Link(left), link.Link(right)

    def tearDown(self):
        self.near.close()
        self.far.close()

    def read_all(self):
        time.sleep(0.05)
        return self.far.drain()


class Send(Pair):

    def test_bytes_on_the_wire(self):
        report = astm_stream.StreamLink(self.near).send([H, L])
        self.assertEqual(report.outcome, "sent")
        self.assertEqual(self.read_all(), b"\x05" + frame(H) + frame(L) + b"\x04")

    def test_no_frame_number_and_checksum_as_in_the_standard(self):
        astm_stream.StreamLink(self.near).send([b"X\r"])
        data = self.read_all()
        self.assertEqual(data[1:3], b"\x02X")
        body = b"X\r\x03"
        self.assertEqual(data[1 + 1 + len(body):1 + 1 + len(body) + 2], b"%02X" % (sum(body) % 256))

    def test_no_wait_for_an_answer(self):
        started = time.monotonic()
        report = astm_stream.StreamLink(self.near).send([H, L])
        self.assertLess(time.monotonic() - started, 0.5)
        self.assertTrue(report.started)

    def test_long_text_continues_in_the_next_frame(self):
        astm_stream.StreamLink(self.near, size=4).send([b"abcdefgh\r"])
        self.assertEqual(self.read_all(), b"\x05" + frame(b"abcd", frames.ETB) + frame(b"efgh", frames.ETB)
                         + frame(b"\r") + b"\x04")

    def test_closed_connection_is_no_answer(self):
        self.far.close()
        time.sleep(0.05)
        report = astm_stream.StreamLink(self.near).send([H] * 2000)
        self.assertEqual(report.outcome, "no-answer")

    def test_control_character_in_the_text_is_refused(self):
        with self.assertRaises(SimError):
            astm_stream.StreamLink(self.near).send([b"a\x03b"])


class Receive(Pair):

    def take(self, data, seconds=1):
        self.near.write(data)
        return astm_stream.StreamLink(self.far).receive(seconds)

    def test_one_message(self):
        received = self.take(b"\x05" + frame(H) + frame(L) + b"\x04")
        self.assertEqual((received.texts, received.problems, received.complete), ([H, L], [], True))

    def test_nothing_is_sent_back(self):
        self.take(b"\x05" + frame(H) + b"\x04")
        self.assertEqual(self.near.drain(), b"")

    def test_message_without_enq(self):
        received = self.take(frame(H) + frame(L) + b"\x04")
        self.assertEqual((received.texts, received.complete), ([H, L], True))

    def test_text_in_several_frames(self):
        received = self.take(b"\x05" + frame(b"ab", frames.ETB) + frame(b"cd\r") + b"\x04")
        self.assertEqual((received.texts, received.complete), ([b"abcd\r"], True))

    def test_wrong_checksum_is_reported_and_the_frame_is_dropped(self):
        received = self.take(b"\x05" + frame(H) + frame(L, damage=True) + b"\x04")
        self.assertEqual(received.texts, [H])
        self.assertFalse(received.complete)
        self.assertIn("checksum", received.problems[0])

    def test_frame_with_no_crlf(self):
        received = self.take(b"\x05" + frame(H)[:-2] + b"XX" + b"\x04")
        self.assertFalse(received.complete)

    def test_no_eot(self):
        self.near.write(b"\x05" + frame(H))
        self.near.close()
        received = astm_stream.StreamLink(self.far).receive(1)
        self.assertEqual(received.texts, [H])
        self.assertFalse(received.complete)
        self.assertIn("not complete", " ".join(received.problems))

    def test_bytes_between_frames_give_no_new_time(self):
        def drip():
            try:
                for _ in range(40):
                    self.near.write(b"x")
                    time.sleep(0.05)
            except SimError:
                pass  # the test is over

        self.near.write(b"\x05" + frame(H))
        thread = threading.Thread(target=drip, daemon=True)
        thread.start()
        start = time.monotonic()
        received = astm_stream.StreamLink(self.far, frame_seconds=0.4).receive(1)
        self.assertLess(time.monotonic() - start, 1.5)
        self.assertEqual((received.texts, received.complete), ([H], False))
        self.near.close()
        thread.join(5)

    def test_eot_in_the_middle_of_a_text(self):
        received = self.take(b"\x05" + frame(b"ab", frames.ETB) + b"\x04")
        self.assertFalse(received.complete)

    def test_two_messages_one_after_the_other(self):
        self.near.write(b"\x05" + frame(H) + b"\x04" + b"\x05" + frame(L) + b"\x04")
        side = astm_stream.StreamLink(self.far)
        self.assertEqual(side.receive(1).texts, [H])
        self.assertEqual(side.receive(1).texts, [L])

    def test_nothing_arrives(self):
        with self.assertRaises(link.LinkTimeout):
            astm_stream.StreamLink(self.far).receive(0.2)


if __name__ == "__main__":
    unittest.main()
