"""Autobio engine: braces, field types, answers and their outcomes. No profile file is used here."""

import os
import socket
import sys
import threading
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

from ansim import autobio, link, profile  # noqa: E402
from ansim.profile import Outgoing  # noqa: E402


class Frames(unittest.TestCase):

    def setUp(self):
        left, right = socket.socketpair()
        self.near, self.far = link.Link(left), link.Link(right)

    def tearDown(self):
        self.near.close()
        self.far.close()

    def test_text_between_the_braces(self):
        self.near.write(b"{6, 0, 1}")
        self.assertEqual(autobio.read_frame(self.far, 2), "6, 0, 1")

    def test_bytes_outside_the_braces_are_not_part_of_a_message(self):
        self.near.write(b"\r\nxx{1,2}yy{3,4}")
        self.assertEqual([autobio.read_frame(self.far, 2) for _ in range(2)], ["1,2", "3,4"])

    def test_a_new_open_brace_starts_the_message_again(self):
        self.near.write(b"{1,{2,3}")
        self.assertEqual(autobio.read_frame(self.far, 2), "2,3")

    def test_a_message_that_is_not_complete_is_a_timeout(self):
        self.near.write(b"{1,2")
        with self.assertRaises(link.LinkTimeout):
            autobio.read_frame(self.far, 0.2)

    def test_message_in_pieces(self):
        for piece in (b"{1", b",2", b"}"):
            self.near.write(piece)
        self.assertEqual(autobio.read_frame(self.far, 2), "1,2")

    def test_closed_connection(self):
        self.near.close()
        with self.assertRaises(link.LinkClosed):
            autobio.read_frame(self.far, 2)


class Fields(unittest.TestCase):

    def test_field_types(self):
        self.assertEqual(autobio.text_of("[S]A1"), "A1")
        self.assertEqual(autobio.text_of("12"), "12")
        self.assertEqual(autobio.value_of("2.350F"), "2.350")
        self.assertEqual(autobio.value_of("[S]F"), "F")  # a text keeps its last letter
        self.assertEqual(autobio.value_of("123L"), "123")

    def test_split_removes_the_spaces_around_fields(self):
        self.assertEqual(autobio.split("2, 0, [S]A1"), ["2", "0", "[S]A1"])

    def test_commas_and_braces_in_a_value_are_hidden(self):
        self.assertEqual(autobio.clean("A,B{C}"), "A;B(C)")

    def test_command_number(self):
        self.assertEqual(autobio.command_of(["12", "0"]), 12)
        self.assertIsNone(autobio.command_of(["x"]))


class Profile:
    """The parts of a profile that the runner needs."""
    name, protocol = "test", "autobio"
    connection = {"encoding": "utf-8", "session": "keep", "role": "client"}
    options = {"answerSeconds": 1}


def message(text, sample="S1"):
    return Outgoing([text], "1", sample, False)


class Exchange(unittest.TestCase):
    """The runner sends one command, and a thread plays the middleware."""

    def run_against(self, text, answers, sample="S1"):
        near, far = link.pair()
        lines = []
        one = autobio.Runner(Profile(), None, None, say=lines.append)
        one.link = near
        got = []

        def middleware():
            try:
                for answer in answers:
                    got.append(autobio.read_frame(far, 2))
                    if answer:
                        far.write(answer.encode())
            except link.SimError:
                pass
        thread = threading.Thread(target=middleware, daemon=True)
        thread.start()
        result = one.send_autobio(message(text, sample))
        thread.join(5)
        near.close()
        far.close()
        return result, got, lines

    def test_result_by_test_and_its_confirmation(self):
        result, got, _ = self.run_against("{5,1,[S]S1,[S]TSH,3,100L,2.5F}", ["{6, 0, 3, [S]S1, [S], [S]TSH}"])
        self.assertEqual(result.outcome, "accepted")
        self.assertEqual(got, ["5,1,[S]S1,[S]TSH,3,100L,2.5F"])

    def test_error_code_is_a_refusal(self):
        result, _, _ = self.run_against("{5,1,[S]S1,[S]TSH,3,100L,2.5F}", ["{6, 1, 3, [S]S1, [S], [S]TSH}"])
        self.assertEqual(result.outcome, "refused")

    def test_confirmation_of_another_message(self):
        for answer in ("{6, 0, 4, [S]S1, [S], [S]TSH}", "{6, 0, 3, [S]S2, [S], [S]TSH}",
                       "{6, 0, 3, [S]S1, [S], [S]FT4}", "{6, 0}"):
            result, _, _ = self.run_against("{5,1,[S]S1,[S]TSH,3,100L,2.5F}", [answer])
            self.assertEqual(result.outcome, "other-message", answer)

    def test_result_by_sample_and_its_confirmation(self):
        result, _, _ = self.run_against("{7,1,9,[S]S1,1,[S]TSH,100L,2.5F}", ["{8, 0, 9, [S]S1, [S]}"])
        self.assertEqual(result.outcome, "accepted")
        result, _, _ = self.run_against("{7,1,9,[S]S1,1,[S]TSH,100L,2.5F}", ["{8, 0, 8, [S]S1, [S]}"])
        self.assertEqual(result.outcome, "other-message")

    def test_wrong_command_in_the_answer(self):
        result, _, _ = self.run_against("{7,1,9,[S]S1,1,[S]TSH,100L,2.5F}", ["{6, 0, 9, [S]S1, [S]}"])
        self.assertEqual(result.outcome, "wrong-answer")
        result, _, _ = self.run_against("{7,1,9,[S]S1,1,[S]TSH,100L,2.5F}", ["{x, 0}"])
        self.assertEqual(result.outcome, "not-readable")

    def test_no_answer(self):
        result, _, _ = self.run_against("{7,1,9,[S]S1,1,[S]TSH,100L,2.5F}", [None])
        self.assertEqual(result.outcome, "no-answer")

    def test_command_with_no_answer_is_sent(self):
        result, got, _ = self.run_against("{19,1,[S]S1}", [None])
        self.assertEqual(result.outcome, "sent")

    def test_orders_of_the_query_and_of_the_quick_query(self):
        patient = "1, 0, [S]P, [S]N, [S], 0, 0, [S], [S], [S], [S], [S], [S], [S], "
        for text, answer in (
                ("{1,1,[S]S1}", "{2, 0, [S]S1, " + patient + "2, [S]TSH, 1, [S]FT4, 1}"),
                ("{9,1,[S]S1,[S]S1,4}", "{10, 0, [S]S1, 1, 0, [S]0, [S]P, 2, [S]TSH, 1, [S]FT4, 1}")):
            result, _, lines = self.run_against(text, [answer])
            self.assertEqual(result.outcome, "accepted", text)
            self.assertIn("TSH for sample S1, FT4 for sample S1", lines[0])

    def test_no_orders_and_a_list_with_no_test(self):
        result, _, _ = self.run_against("{1,1,[S]S1}", ["{2, 1, [S]S1}"])
        self.assertEqual(result.outcome, "no-orders")
        patient = "1, 0, [S]P, [S]N, [S], 0, 0, [S], [S], [S], [S], [S], [S], [S], "
        result, _, _ = self.run_against("{1,1,[S]S1}", ["{2, 0, [S]S1, " + patient + "0}"])
        self.assertEqual(result.outcome, "no-orders")

    def test_orders_of_another_sample(self):
        result, _, _ = self.run_against("{1,1,[S]S1}", ["{2, 1, [S]S2}"])
        self.assertEqual(result.outcome, "wrong-sample")

    def test_answer_to_a_query_that_cannot_be_read(self):
        for answer in ("{2}", "{2, 5, [S]S1}", "{2, 0, [S]S1, 1, 0}", "{2, 0, [S]S1, 1, 0, [S]P, [S]N, [S], 0, 0, "
                       "[S], [S], [S], [S], [S], [S], [S], 2, [S]TSH, 1}"):
            result, _, _ = self.run_against("{1,1,[S]S1}", [answer])
            self.assertEqual(result.outcome, "wrong-answer", answer)

    def test_answer_with_no_error_code(self):
        for text, answer in (("{5,1,[S]S1,[S]TSH,3,100L,2.5F}", "{6}"), ("{7,1,9,[S]S1,1,[S]TSH,100L,2.5F}", "{8}"),
                             ("{11,1}", "{12}")):
            result, _, _ = self.run_against(text, [answer])
            self.assertEqual(result.outcome, "wrong-answer", answer)

    def test_list_of_tests_must_be_complete(self):
        head = "{10, 0, [S]S1, 1, 0, [S]0, [S]P, "
        for tail in ("1, [S]TSH}", "-1}", "-1, [S]TSH, 1}", "2, [S]TSH, 1, [S]FT4}"):
            result, _, _ = self.run_against("{9,1,[S]S1,[S]S1,4}", [head + tail])
            self.assertEqual(result.outcome, "wrong-answer", tail)
        result, _, _ = self.run_against("{9,1,[S]S1,[S]S1,4}", [head + "0}"])
        self.assertEqual(result.outcome, "no-orders")

    def test_peer_does_not_loop_over_a_huge_test_count(self):
        helper = autobio.Peer(profile.load("autolumo"), profile.Values(), say=lambda text: None)
        near, far = link.pair()
        errors = []

        def take():
            try:
                helper.take(near, ["7", "1", "1", "[S]S1", "1" + "0" * 20, "[S]TSH"])
            except Exception as error:  # an error in a thread does not fail a test
                errors.append(error)
        thread = threading.Thread(target=take, daemon=True)
        thread.start()
        thread.join(3)
        self.assertFalse(thread.is_alive())
        self.assertEqual(errors, [])
        near.close()
        far.close()

    def test_version(self):
        result, _, _ = self.run_against("{11,1}", ["{12, 0, [S]1.0}"])
        self.assertEqual(result.outcome, "accepted")

    def test_closed_connection_before_the_first_answer_is_a_retry(self):
        near, far = link.pair()
        far.close()
        one = autobio.Runner(Profile(), None, None, say=lambda text: None)
        one.link = near
        result = one.send_autobio(message("{11,1}"))
        self.assertEqual((result.outcome, result.retry), ("no-answer", True))
        near.close()

    def test_unknown_command_is_a_mistake_of_the_profile(self):
        near, far = link.pair()
        one = autobio.Runner(Profile(), None, None, say=lambda text: None)
        one.link = near
        with self.assertRaises(link.SimError):
            one.send_autobio(message("{3,1}"))
        near.close()
        far.close()


if __name__ == "__main__":
    unittest.main()
