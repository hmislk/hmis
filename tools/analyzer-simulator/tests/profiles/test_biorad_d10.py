"""Profile biorad-d10: the page and the report must be readable with the rules of the middleware ccmw-biorad-d10-v2."""

import os
import sys
from datetime import date, datetime, timedelta

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.dirname(os.path.dirname(HERE))]

from ansim import diaweb, pdf, profile  # noqa: E402
from ansim.runner import PASSED  # noqa: E402
from fake_middleware import command  # noqa: E402
from middleware_test import SAMPLE, UNKNOWN, MiddlewareTest  # noqa: E402
from restated_biorad_d10 import D10Middleware, older_rows  # noqa: E402


class BioRadD10(MiddlewareTest):
    profile_name = "biorad-d10"

    def setUp(self):
        self.middleware = D10Middleware(date(2026, 1, 2))
        super().setUp()

    def codes(self, sample=SAMPLE):
        return {code: value for found, _, code, value, _ in self.middleware.pushed if found == sample}

    def reports(self):
        return [request for request in self.middleware.requests if "page=pdf" in request]

    def test_normal(self):
        output = self.run_case("normal")
        values = self.codes()
        self.assertEqual(values["4548-4"], "6.5")
        self.assertEqual(values["A1c^AREAPCT"], "5.8")
        self.assertEqual(values["LA1c/CHb-1^AREA"], "10120")
        self.assertEqual(values["TOTAL^AREA"], "627150")
        self.assertEqual(sum(1 for code in values if code.endswith("^TIME")), 7)
        self.assertEqual({code: values[code] for code in ("INJECTION_DATE", "INJECTION_NUMBER", "RACK_NUMBER",
                                                          "RACK_POSITION", "METHOD", "SERIAL_NUMBER",
                                                          "SOFTWARE_VERSION")},
                         {"INJECTION_DATE": "01/02/2026 10:15", "INJECTION_NUMBER": "1", "RACK_NUMBER": "1",
                          "RACK_POSITION": "1", "METHOD": "HbA1c", "SERIAL_NUMBER": "MWSIM0001",
                          "SOFTWARE_VERSION": "4.1"})
        self.assertIn("D10-CHROMATOGRAM", values)
        self.assertEqual(len(self.reports()), 1)
        self.assertIn("request: report of sample %s" % SAMPLE, output)

    def test_resend_is_one_page_that_the_middleware_reads_again(self):
        output = self.run_case("resend")
        self.assertEqual(len(self.reports()), 1)
        self.assertEqual(output.count("request: result page 2026-01-02"), 2)

    def test_repeat_is_a_second_row_on_the_page(self):
        output = self.run_case("repeat")
        self.assertIn("2 row(s)", output)
        self.assertIn(self.codes()["4548-4"], ("6.5", "6.8"))

    def test_repeat_has_no_row_in_the_future_just_before_midnight(self):
        now = datetime(2026, 1, 2, 23, 55)
        first, second = self.profile.build("repeat", profile.Values(now=now))
        times = [diaweb.Row(message.records, message.sample).when for message in (first, second)]
        self.assertTrue(timedelta(minutes=10) <= times[1] - times[0] <= timedelta(minutes=10, seconds=2))  # own second
        self.assertLessEqual(max(times).date(), now.date())

    def test_unknown_sample(self):
        self.run_case("unknown-sample")
        self.assertEqual({sample for sample, *_ in self.middleware.pushed}, {UNKNOWN})

    def test_control(self):
        self.run_case("control")
        self.assertEqual({sample for sample, *_ in self.middleware.pushed}, {"MWSIMCONTROL"})

    def test_rack_check_entry_is_not_taken(self):
        output = self.run_case("calibrator")
        self.assertEqual(self.reports(), [])
        self.assertEqual(self.middleware.pushed, [])
        self.assertIn("sample RACK", output)

    def test_text_result_has_its_report_taken(self):
        self.run_case("text-result")
        self.assertEqual(len(self.reports()), 1)

    def test_error_of_the_report(self):
        output = self.run_case("error")
        self.assertIn("HTTP 500", output)
        self.assertEqual(self.middleware.pushed, [])
        self.assertNotIn(SAMPLE, self.middleware.sent)  # so the middleware asks again at its next poll

    def test_name_after_the_number_is_not_part_of_the_sample(self):
        self.run_case("sample-with-name")
        self.assertEqual({sample for sample, *_ in self.middleware.pushed}, {SAMPLE})

    def test_all_cases_in_one_run(self):
        for case_id in [case_id for case_id in self.profile.cases if self.profile.possible(case_id)]:
            self.assertEqual(self.runner.run(case_id), PASSED, "\n".join(self.lines))
        self.finish()
        self.assertIn("earlier case", "\n".join(self.lines))

    def test_the_older_programs_read_the_sample_and_the_result_from_the_cells(self):
        row = profile.load("biorad-d10").build("normal", profile.Values(SAMPLE, UNKNOWN))[0]
        rows = diaweb.Row(row.records, row.sample)
        self.assertEqual(older_rows(diaweb.page([rows]).decode()), [(SAMPLE, "6.5")])
        text = profile.load("biorad-d10").build("sample-with-name", profile.Values(SAMPLE, UNKNOWN))[0]
        self.assertEqual(older_rows(diaweb.page([diaweb.Row(text.records, text.sample)]).decode()),
                         [(SAMPLE + "-MWSIMNAME", "6.5")])

    def test_report_is_a_pdf_with_text_and_one_picture(self):
        row = self.profile.build("normal", profile.Values(SAMPLE, UNKNOWN))[0]
        document = pdf.read(diaweb.Row(row.records, row.sample).report())
        self.assertEqual(len(document.pictures), 1)
        self.assertIn("A1c Concentration: 6.5 %", document.lines)
        self.assertLessEqual(len(document.lines), 40)

    def test_faults_of_the_test_peer(self):
        for fault, code, text in (("refuse", 1, "incomplete"), ("silent", 1, "no-answer")):
            result = command("try", "biorad-d10", "normal", "--fault", fault, "--wait", "0.6")
            self.assertEqual(result[0], code, result)
            self.assertIn(text, result[1])


if __name__ == "__main__":
    import unittest
    unittest.main()
