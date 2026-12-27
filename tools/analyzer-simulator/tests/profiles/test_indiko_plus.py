"""Profile indiko-plus: the messages must be readable with the rules of the installed middleware."""

import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.dirname(os.path.dirname(HERE))]

from ansim import astm, frames, profile, wire  # noqa: E402
from ansim.runner import KNOWN, PASSED  # noqa: E402
from middleware_test import SAMPLE, UNKNOWN, MiddlewareTest  # noqa: E402
from restated_indiko import IndikoMiddleware  # noqa: E402


class IndikoPlus(MiddlewareTest):
    profile_name = "indiko-plus"

    def setUp(self):
        self.middleware = IndikoMiddleware({SAMPLE: ["GLU", "CREA"]})
        super().setUp()

    def values(self):
        return [[(row["sampleId"], row["testCode"], row["resultValueString"]) for row in rows]
                for rows in self.middleware.pushed]

    def test_normal(self):
        self.run_case("normal")
        self.assertEqual(self.values(), [[(SAMPLE, "GLU", "98.4"), (SAMPLE, "CREA", "1.02")]])
        row = self.middleware.pushed[0][0]
        self.assertEqual((row["resultUnits"], row["resultDateTime"], row["instrumentName"].strip()),
                         ("mg/dL", "20260102101500", "Indiko"))

    def test_resend_has_the_same_content(self):
        self.run_case("resend")
        self.assertEqual(len(self.middleware.pushed), 2)
        self.assertEqual(self.middleware.pushed[0], self.middleware.pushed[1])

    def test_repeat_has_a_new_value_and_a_later_time(self):
        self.run_case("repeat")
        self.assertEqual(self.values(), [[(SAMPLE, "GLU", "98.4")], [(SAMPLE, "GLU", "101.7")]])
        self.assertEqual([rows[0]["resultDateTime"] for rows in self.middleware.pushed],
                         ["20260102101500", "20260102102501"])

    def test_unknown_sample(self):
        self.run_case("unknown-sample")
        self.assertEqual({row[0] for row in self.values()[0]}, {UNKNOWN})

    def test_control(self):
        self.run_case("control")
        self.assertEqual({row[0] for row in self.values()[0]}, {"MWSIM-CONTROL"})

    def test_text_result(self):
        self.run_case("text-result")
        self.assertEqual(self.values(), [[(SAMPLE, "GLU", "<2.0")]])

    def test_order_request(self):
        output = self.run_case("order-request")
        self.assertEqual(self.middleware.asked, [SAMPLE])
        self.assertIn("orders: GLU for sample %s, CREA for sample %s" % (SAMPLE, SAMPLE), output)

    def test_order_request_for_an_unknown_sample(self):
        output = self.run_case("order-request-unknown-sample", KNOWN)
        self.assertIn("incomplete", output)
        self.assertNotIn("orders:", output)

    def test_error(self):
        self.run_case("error")
        self.assertEqual(self.middleware.pushed, [])

    def test_error_checksum(self):
        output = self.run_case("error-checksum", KNOWN)
        self.assertIn("accepted a frame with a wrong checksum", output)
        self.assertEqual(len(self.values()[0]), 2)

    def test_all_cases_in_one_run(self):
        cases = [case_id for case_id in self.profile.cases if self.profile.possible(case_id)]
        for case_id in cases:
            self.assertIn(self.runner.run(case_id), (PASSED, KNOWN), "\n".join(self.lines))
        # The session is "keep". Only the unfinished order answer ends the connection.
        self.assertEqual(self.runner.opened, 2)
        self.finish()
        self.assertEqual(len(self.middleware.pushed), 9)

    def test_layout_fits_the_limits_of_the_profile(self):
        for case_id in self.profile.cases:
            if not self.profile.possible(case_id):
                continue
            for message in self.profile.build(case_id, profile.Values()):
                parts = frames.split(wire.astm_texts(self.profile, message.records), 240)
                self.assertEqual(len(parts), len(message.records), "a record needs two frames")
                self.assertEqual(astm.parse("\r".join(message.records)).problems, [])
                for record in message.records:
                    if record.startswith("P"):
                        self.assertGreaterEqual(len(record.split("|")), 16)


if __name__ == "__main__":
    import unittest
    unittest.main()
