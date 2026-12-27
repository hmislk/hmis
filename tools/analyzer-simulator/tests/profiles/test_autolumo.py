"""Profile autolumo: the messages must be readable with the rules of the middleware ccmw-autolumo."""

import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.dirname(os.path.dirname(HERE))]

from ansim import profile  # noqa: E402
from ansim.runner import PASSED  # noqa: E402
from fake_middleware import command  # noqa: E402
from middleware_test import SAMPLE, UNKNOWN, MiddlewareTest  # noqa: E402
from restated_autolumo import AutoLumoMiddleware  # noqa: E402


class AutoLumo(MiddlewareTest):
    profile_name = "autolumo"

    def setUp(self):
        self.middleware = AutoLumoMiddleware({SAMPLE: ["TSH", "FT4"]})
        super().setUp()

    def values(self):
        return [[(row["sampleId"], row["testCode"], row["resultValueString"]) for row in rows]
                for rows in self.middleware.pushed]

    def test_normal(self):
        self.run_case("normal")
        self.assertEqual(self.values(), [[(SAMPLE, "TSH", "2.35"), (SAMPLE, "FT4", "14.2")]])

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
        self.assertEqual(self.values(), [[(SAMPLE, "TSH", "<0.01")]])

    def test_result_by_test(self):
        self.run_case("result-by-test")
        self.assertEqual(self.values(), [[(SAMPLE, "TSH", "2.35")], [(SAMPLE, "FT4", "14.2")]])

    def test_order_request(self):
        output = self.run_case("order-request")
        self.assertEqual(self.middleware.asked, [SAMPLE])
        self.assertIn("orders: TSH for sample %s, FT4 for sample %s" % (SAMPLE, SAMPLE), output)

    def test_order_request_with_an_unknown_sample(self):
        self.run_case("order-request-unknown-sample")
        self.assertEqual(self.middleware.asked, [UNKNOWN])

    def test_quick_order_request(self):
        output = self.run_case("quick-order-request")
        self.assertEqual(self.middleware.asked, [SAMPLE])
        self.assertIn("orders: TSH for sample %s" % SAMPLE, output)

    def test_version(self):
        self.run_case("version")
        self.assertEqual([fields[0] for fields in self.middleware.heard], ["11"])

    def test_sample_information_gets_no_answer(self):
        self.run_case("sample-info")
        self.assertEqual([fields[0] for fields in self.middleware.heard], ["19"])
        self.assertEqual(self.middleware.pushed, [])

    def test_error(self):
        self.run_case("error")
        self.assertEqual(self.middleware.pushed, [])

    def test_all_cases_in_one_run(self):
        for case_id in [case_id for case_id in self.profile.cases if self.profile.possible(case_id)]:
            self.assertEqual(self.runner.run(case_id), PASSED, "\n".join(self.lines))
        self.finish()
        # normal 1, resend 2, repeat 2, unknown-sample 1, control 1, text-result 1, result-by-test 2
        self.assertEqual(len(self.middleware.pushed), 10)

    def test_the_commands_have_the_fields_that_the_parser_reads(self):
        run = profile.Values()
        by_sample = self.profile.build("normal", run)[0].records[0].strip("{}").split(",")
        self.assertEqual(by_sample[:5], ["7", "1", "1", "[S]" + SAMPLE, "2"])  # 3: sample number, 4: count
        self.assertEqual(len(by_sample), 5 + 3 * 2)
        self.assertEqual(by_sample[5:8], ["[S]TSH", "123456L", "2.35F"])
        by_test = self.profile.build("result-by-test", run)[0].records[0].strip("{}").split(",")
        self.assertEqual(by_test[2:7], ["[S]" + SAMPLE, "[S]TSH", "1", "123456L", "2.35F"])
        self.assertRegex(by_test[7], r"^\[S\]\d{14}$")
        self.assertTrue(all(len(record.strip("{}").split(",")) >= 7
                            for record in self.profile.build("result-by-test", run)[0].records))
        self.assertEqual(self.profile.build("order-request", run)[0].records[0].strip("{}").split(",")[2],
                         "[S]" + SAMPLE)

    def test_a_comma_in_a_value_cannot_break_the_command(self):
        record = self.profile.build("normal", profile.Values(sample="A,1"))[0].records[0]
        self.assertIn("[S]A;1", record)
        self.assertEqual(len(record.strip("{}").split(",")), 11)

    def test_faults_of_the_test_peer(self):
        for fault, code, text in (("refuse", 1, "refused"), ("silent", 1, "no-answer")):
            result = command("try", "autolumo", "normal", "--fault", fault, "--wait", "0.6")
            self.assertEqual(result[0], code, result)
            self.assertIn(text, result[1])
        result = command("try", "autolumo", "normal", "--fault", "nak")
        self.assertEqual(result[0], 2)
        self.assertIn("ASTM", result[2])


if __name__ == "__main__":
    import unittest
    unittest.main()
