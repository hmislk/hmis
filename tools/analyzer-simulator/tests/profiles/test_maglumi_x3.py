"""Profile maglumi-x3: the messages must be readable with the rules of the middleware ccmw-maglumi."""

import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.dirname(os.path.dirname(HERE))]

from ansim import astm, frames, profile, wire  # noqa: E402
from ansim.runner import PASSED  # noqa: E402
from middleware_test import SAMPLE, UNKNOWN, MiddlewareTest  # noqa: E402
from restated_maglumi import MaglumiMiddleware  # noqa: E402

NOT_RESTATED = ("order-request-unknown-sample", "error-checksum")


class MaglumiX3(MiddlewareTest):
    profile_name = "maglumi-x3"

    def setUp(self):
        self.middleware = MaglumiMiddleware({SAMPLE: ["TSH", "FT4"]})
        super().setUp()

    def values(self):
        return [[(row["sampleId"], row["testCode"], row["resultValueString"]) for row in rows]
                for rows in self.middleware.pushed]

    def test_normal(self):
        self.run_case("normal")
        self.assertEqual(self.values(), [[(SAMPLE, "TSH", "2.35"), (SAMPLE, "FT4", "14.2")]])
        row = self.middleware.pushed[0][0]
        self.assertEqual((row["resultUnits"], row["resultDateTime"], row["instrumentName"].strip()),
                         ("uIU/mL", "20260102101500", "Maglumi"))

    def test_resend_has_the_same_content(self):
        self.run_case("resend")
        self.assertEqual(len(self.middleware.pushed), 2)
        self.assertEqual(self.middleware.pushed[0], self.middleware.pushed[1])

    def test_repeat_has_a_new_value_and_a_later_time(self):
        self.run_case("repeat")
        self.assertEqual(self.values(), [[(SAMPLE, "TSH", "2.35")], [(SAMPLE, "TSH", "2.61")]])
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
        self.assertEqual(self.values(), [[(SAMPLE, "TSH", "<0.05")]])

    def test_order_request(self):
        output = self.run_case("order-request")
        self.assertEqual(self.middleware.asked, [SAMPLE])
        self.assertIn("orders: TSH for sample %s, FT4 for sample %s" % (SAMPLE, SAMPLE), output)

    def test_error(self):
        self.run_case("error")
        self.assertEqual(self.middleware.pushed, [[None, None]])

    def test_all_restated_cases_in_one_run(self):
        # NOT_RESTATED: the tests of these cases need the real program.
        for case_id in [case_id for case_id in self.profile.cases if self.profile.possible(case_id)]:
            if case_id not in NOT_RESTATED:
                self.assertEqual(self.runner.run(case_id), PASSED, "\n".join(self.lines))
        self.assertEqual(self.runner.opened, 1)  # the session is "keep"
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
                    if record.startswith("R") and case_id != "error":
                        self.assertGreaterEqual(len(record.split("|")), 14)

    def test_sample_and_code_are_at_the_places_that_the_parser_reads(self):
        records = self.profile.build("normal", profile.Values())[0].records
        order = next(record for record in records if record.startswith("O")).split("|")
        result = next(record for record in records if record.startswith("R")).split("|")
        query = self.profile.build("order-request", profile.Values())[0].records[1].split("|")
        self.assertEqual(order[2].split("^")[0], SAMPLE)   # O-3
        self.assertEqual(result[2].split("^")[3], "TSH")   # R-3, component 4
        self.assertEqual(query[2].split("^")[1], SAMPLE)   # Q-3, component 2


if __name__ == "__main__":
    import unittest
    unittest.main()
