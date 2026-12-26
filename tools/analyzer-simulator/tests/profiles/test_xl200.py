"""Profile xl-200: the messages must be readable with the rules of the middleware xl-200."""

import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.dirname(os.path.dirname(HERE))]

from ansim import astm, frames, profile, wire  # noqa: E402
from ansim.runner import KNOWN, PASSED  # noqa: E402
from middleware_test import SAMPLE, UNKNOWN, MiddlewareTest  # noqa: E402
from restated_xl200 import XL200Middleware  # noqa: E402


class XL200(MiddlewareTest):
    profile_name = "xl-200"

    def setUp(self):
        self.middleware = XL200Middleware({SAMPLE: ["GLU", "CREA"]})
        super().setUp()

    def values(self):
        return [[(row["sampleId"], row["testCode"], row["resultValueString"]) for row in rows]
                for rows in self.middleware.pushed]

    def test_normal(self):
        self.run_case("normal")
        self.assertEqual(self.values(), [[(SAMPLE, "GLU", "98.4"), (SAMPLE, "CREA", "1.02")]])
        row = self.middleware.pushed[0][0]
        self.assertEqual((row["resultUnits"], row["resultDateTime"]), ("mg/dL", "20260102101500"))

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
        self.assertEqual(self.values(), [[(SAMPLE, "GLU", "<0.10")]])

    def test_order_request(self):
        output = self.run_case("order-request", KNOWN)
        self.assertEqual(self.middleware.asked, [SAMPLE])
        self.assertEqual(len(self.middleware.sent_frames), 4)
        self.assertIn("wrong-answer", output)

    def test_error(self):
        self.run_case("error")
        self.assertEqual(self.values(), [[(SAMPLE, "GLU", ""), (SAMPLE, "CREA", "")]])

    def test_error_checksum(self):
        output = self.run_case("error-checksum", KNOWN)
        self.assertIn("accepted a frame with a wrong checksum", output)
        self.assertEqual(len(self.values()[0]), 2)

    def test_all_cases_in_one_run(self):
        for case_id in [case_id for case_id in self.profile.cases if self.profile.possible(case_id)]:
            self.assertIn(self.runner.run(case_id), (PASSED, KNOWN), "\n".join(self.lines))
        self.assertEqual(self.runner.opened, 1)
        self.finish()
        self.assertEqual(len(self.middleware.pushed), 10)

    def test_all_records_are_in_one_frame_and_start_a_line(self):
        for case_id in self.profile.cases:
            if not self.profile.possible(case_id):
                continue
            for message in self.profile.build(case_id, profile.Values()):
                parts = frames.split(wire.astm_texts(self.profile, message.records), 1000)
                self.assertEqual(len(parts), 1, "the message needs two frames")
                self.assertEqual(astm.parse("\r".join(message.records)).problems, [])
                self.assertTrue(parts[0][2], "the frame must end with ETX")
        # The program looks for "P|", "Q|", "O|" and "R|" at the start of a record. Only the first record of the
        # frame has the frame number before it, and that is the H record.
        self.assertEqual(self.profile.build("normal", profile.Values())[0].records[0][:2], "H|")

    def test_sample_and_code_are_at_the_places_that_the_parser_reads(self):
        records = self.profile.build("normal", profile.Values())[0].records
        order = next(record for record in records if record.startswith("O")).split("|")
        result = next(record for record in records if record.startswith("R")).split("|")
        self.assertEqual(order[2].split("^")[0], SAMPLE)   # O-3
        self.assertEqual(result[2].split("^")[3], "GLU")   # R-3, component 4


if __name__ == "__main__":
    import unittest
    unittest.main()
