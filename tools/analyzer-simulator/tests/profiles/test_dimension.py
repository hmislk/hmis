"""Profile dimension: the messages must be readable with the rules of the middleware and of its server side."""

import os
import sys
import threading
import time

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.dirname(os.path.dirname(HERE))]

from ansim import SimError, dimension, link, profile  # noqa: E402
from ansim.runner import PASSED  # noqa: E402
from fake_middleware import command  # noqa: E402
from middleware_test import SAMPLE, UNKNOWN, MiddlewareTest  # noqa: E402
from restated_dimension import DimensionMiddleware  # noqa: E402


class Dimension(MiddlewareTest):
    profile_name = "dimension"

    def setUp(self):
        self.middleware = DimensionMiddleware({SAMPLE: ["GLUC", "CREA"]})
        super().setUp()

    @property
    def server(self):
        return self.middleware.server

    def test_normal(self):
        self.run_case("normal")
        self.assertEqual(self.server.saved, [(SAMPLE, "GLUC", "5.1", "mmol/L", ""), (SAMPLE, "CREA", "82", "umol/L", "")])
        self.assertEqual(self.server.unsaved, [])

    def test_resend_has_the_same_content(self):
        self.run_case("resend")
        self.assertEqual(len(self.server.saved), 4)
        self.assertEqual(self.server.saved[:2], self.server.saved[2:])

    def test_repeat_has_a_new_value(self):
        self.run_case("repeat")
        self.assertEqual([row[2] for row in self.server.saved], ["5.1", "5.6"])

    def test_unknown_sample(self):
        self.run_case("unknown-sample")
        self.assertEqual({row[0] for row in self.server.unsaved}, {UNKNOWN})

    def test_control(self):
        self.run_case("control")
        self.assertEqual({row[0] for row in self.server.unsaved}, {"MWSIM-CONTROL"})

    def test_calibrator(self):
        self.run_case("calibrator")
        self.assertEqual(len(self.middleware.server_calls), 1)
        self.assertEqual(self.server.saved + self.server.unsaved, [])

    def test_text_result(self):
        self.run_case("text-result")
        self.assertEqual(self.server.saved, [(SAMPLE, "GLUC", "<0.60", "mmol/L", "")])

    def test_order_request(self):
        output = self.run_case("order-request")
        self.assertEqual(self.server.asked, [SAMPLE])
        self.assertIn("orders: CREA for sample %s, GLUC for sample %s" % (SAMPLE, SAMPLE), output)

    def test_order_request_with_an_unknown_sample(self):
        self.run_case("order-request-unknown-sample")
        self.assertEqual(self.server.asked, [UNKNOWN])

    def test_a_frame_after_an_ack_in_the_same_chunk_is_not_lost(self):
        near, far = link.pair()
        thread = threading.Thread(target=self.middleware.run, args=(far,), daemon=True)
        thread.start()
        near.write(b"\x06\x02abc\x03")
        time.sleep(0.5)
        near.close()
        thread.join(5)
        self.assertEqual(self.middleware.server_calls[0], "2 97 98 99 3 ")

    def test_polls_with_no_work(self):
        self.run_case("poll")
        self.assertEqual(len(self.middleware.server_calls), 4)
        self.assertEqual(self.server.saved + self.server.unsaved, [])

    def test_poll_of_a_busy_analyzer(self):
        self.run_case("poll-busy")
        self.assertEqual(len(self.middleware.server_calls), 1)

    def test_poll_that_asks_for_work_gets_the_sample_that_waits(self):
        self.server.pending = [SAMPLE]
        data = dimension.build(["P", "DIM2", "0", "1", "0"])
        self.assertEqual(self.server.answer("".join("%d " % byte for byte in data))[:30], "#{success=true|toAnalyzer=2+68")

    def test_request_acceptance_and_error_get_no_message(self):
        self.run_case("request-acceptance")
        self.assertEqual(len(self.middleware.server_calls), 1)

    def test_error(self):
        self.run_case("error")
        self.assertEqual(len(self.middleware.server_calls), 1)

    def test_all_cases_in_one_run(self):
        for case_id in [case_id for case_id in self.profile.cases if self.profile.possible(case_id)]:
            self.assertEqual(self.runner.run(case_id), PASSED, "\n".join(self.lines))
        self.finish()

    def test_fields_are_at_the_places_that_the_server_reads(self):
        found = self.middleware.server.fields("".join(
            "%d " % byte for byte in dimension.build(self.profile.build("normal", profile.Values())[0].records)))
        self.assertEqual((found[0], found[2], found[3], found[10]), ("R", "MWSIM-1", "990000001", "2"))
        self.assertEqual([found[index] for index in (11, 12, 13, 14, 15, 16)], ["GLUC", "5.1", "mmol/L", "", "CREA", "82"])
        query = self.middleware.server.fields("".join(
            "%d " % byte for byte in dimension.build(self.profile.build("order-request", profile.Values())[0].records)))
        self.assertEqual(len(query), 2)  # exactly two fields: the type and the sample number

    def test_a_value_with_a_control_character_cannot_break_the_message(self):
        records = self.profile.build("normal", profile.Values(sample="A\x1cB"))[0].records
        self.assertEqual(records[3], "A?B")

    def test_enq_option_must_be_first_or_each(self):
        data = dict(self.profile.data, dimension=dict(self.profile.data["dimension"], enq="never"))
        with self.assertRaises(SimError):
            dimension.Profile("test", data)

    def test_faults_of_the_test_peer(self):
        for fault, code, text in (("refuse", 1, "refused"), ("silent", 1, "no-answer")):
            result = command("try", "dimension", "normal", "--fault", fault, "--wait", "0.6")
            self.assertEqual(result[0], code, result)
            self.assertIn(text, result[1])


if __name__ == "__main__":
    import unittest
    unittest.main()
