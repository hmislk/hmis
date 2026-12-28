"""Profile ba400: the messages must be readable with the rules of the installed middleware and of the server."""

import os
import sys
import threading
import time

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.dirname(os.path.dirname(HERE))]

from ansim import hl7_link, link, profile, wire  # noqa: E402
from ansim.runner import KNOWN, PASSED  # noqa: E402
from middleware_test import SAMPLE, UNKNOWN, MiddlewareTest  # noqa: E402
from restated_ba400 import Ba400Middleware  # noqa: E402

UNIT = "mg/dL^mg/dL^A400"


class Ba400(MiddlewareTest):
    profile_name = "ba400"

    def setUp(self):
        self.middleware = Ba400Middleware()
        super().setUp()

    def test_normal(self):
        output = self.run_case("normal")
        self.assertEqual(self.middleware.results,
                         [(SAMPLE, "CREATININE", "1.02", UNIT), (SAMPLE, "CHOLESTEROL", "177.5", UNIT)])
        self.assertIn("no MLLP frame", output)

    def test_message_that_arrives_in_two_parts(self):
        near, far = link.pair()
        thread = threading.Thread(target=self.middleware.run, args=(far,), daemon=True)
        thread.start()
        message = self.profile.build("normal", profile.Values())[0]
        frame = hl7_link.wrap(wire.hl7_payload(self.profile, message.records))
        near.write(frame[:200])
        time.sleep(0.3)
        near.write(frame[200:])
        self.assertIn("MSA|AA|" + message.control_id, hl7_link.read_text(near, 3)[0].decode())
        near.close()
        thread.join(5)
        self.assertEqual(len(self.middleware.results), 2)

    def test_resend(self):
        self.run_case("resend")
        self.assertEqual(self.middleware.results[:2], self.middleware.results[2:])
        self.assertEqual(len(self.middleware.results), 4)

    def test_repeat(self):
        self.run_case("repeat")
        self.assertEqual([row[2] for row in self.middleware.results], ["1.02", "1.31"])

    def test_unknown_sample(self):
        self.run_case("unknown-sample")
        self.assertEqual({row[0] for row in self.middleware.results}, {UNKNOWN})

    def test_control_and_calibrator_arrive_with_their_names(self):
        self.assertEqual(self.runner.run("control"), PASSED)
        self.run_case("calibrator")
        self.assertEqual({row[0] for row in self.middleware.results}, {"MWSIM-CONTROL", "MWSIM-CALIBRATOR"})

    def test_text_result(self):
        self.run_case("text-result")
        self.assertEqual(self.middleware.results, [(SAMPLE, "CREATININE", "<0.10", UNIT)])

    def test_order_request(self):
        output = self.run_case("order-request", KNOWN)
        self.assertEqual(len(self.middleware.queries), 1)
        self.assertIn("orders: none", output)
        self.assertIn("The segments end with LF", output)

    def test_message_without_a_type(self):
        self.assertIn("not-readable", self.run_case("error", KNOWN))
        self.assertEqual(self.middleware.results, [])

    def test_error_short_result(self):
        self.run_case("error-short-result")
        self.assertEqual(self.middleware.results, [])

    def test_messages_fit_the_limit_of_the_profile(self):
        for case_id in self.profile.cases:
            for message in self.profile.build(case_id, profile.Values()):
                size = len(wire.hl7_payload(self.profile, message.records)) + 3
                self.assertLessEqual(size, self.profile.options["maxMessageBytes"], case_id)

    def test_roles_of_the_specimen(self):
        roles = {case_id: self.profile.build(case_id, profile.Values())[0].records[1].split("|")[11]
                 for case_id in ("normal", "control", "calibrator")}
        self.assertEqual(roles, {"normal": "P", "control": "Q", "calibrator": "C"})


if __name__ == "__main__":
    import unittest
    unittest.main()
