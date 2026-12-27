"""The tests that the profiles smartlyte-plus and humalyte share: both follow the same reading rules."""

import threading
import time
from urllib.parse import unquote

from ansim import form, http_link, link, profile, wire
from ansim.runner import FAILED, PASSED
from middleware_test import SAMPLE, UNKNOWN
from restated_smartlyte import LyteMiddleware

NA = (SAMPLE, "Na", "140.20", "mmol/L")
K = (SAMPLE, "K", "4.10", "mmol/L")
CL = (SAMPLE, "Cl", "102.30", "mmol/L")
CA = (SAMPLE, "Ca", "1.18", "mmol/L")


class LyteCases:
    """Mixed into a MiddlewareTest with a profile_name."""

    def setUp(self):
        self.middleware = LyteMiddleware()
        super().setUp()

    def rows(self):
        return [(row["sampleId"], row["testCode"], row["resultValueString"], unquote(row["resultUnits"]))
                for row in self.middleware.pushed]

    def test_normal(self):
        output = self.run_case("normal")
        self.assertEqual(self.rows(), [NA, K, CL, CA])
        self.assertEqual(self.middleware.requests, ["POST"])
        self.assertIn("accepted", output)

    def test_resend(self):
        self.run_case("resend")
        self.assertEqual(self.rows(), [NA, K, CL, CA] * 2)

    def test_repeat(self):
        self.run_case("repeat")
        self.assertEqual([row[2] for row in self.rows()], ["140.20", "138.90"])

    def test_unknown_sample(self):
        self.run_case("unknown-sample")
        self.assertEqual({row[0] for row in self.rows()}, {UNKNOWN})

    def test_control(self):
        self.run_case("control")
        self.assertEqual({row[0] for row in self.rows()}, {"MWSIM-CONTROL"})

    def test_text_result(self):
        self.run_case("text-result")
        self.assertEqual(self.rows(), [(SAMPLE, "Na", "---", "mmol/L")])
        self.assertEqual(self.middleware.pushed[0]["flag"], "low")

    def test_error(self):
        self.run_case("error")
        self.assertEqual(self.rows(), [])
        self.assertEqual(self.middleware.requests, ["POST"])

    def test_wrong_method_is_refused(self):
        output = self.run_case("error-method")
        self.assertEqual((self.rows(), self.middleware.requests), ([], ["GET"]))
        self.assertIn("405", output)

    def test_order_request_and_calibrator_are_not_possible(self):
        self.assertFalse(self.profile.possible("order-request"))
        self.assertFalse(self.profile.possible("calibrator"))

    def test_all_cases_in_one_run(self):
        for case_id in [case_id for case_id in self.profile.cases if self.profile.possible(case_id)]:
            self.assertEqual(self.runner.run(case_id), PASSED, "\n".join(self.lines))
        self.assertEqual(self.runner.opened, 10)  # one connection for each message: the session is "message"
        self.finish()
        self.assertEqual(len(self.middleware.pushed), 23)

    def test_a_middleware_that_does_not_answer_fails(self):
        def silent(connection):
            time.sleep(1.5)
        self.middleware.run = silent
        self.assertEqual(self.runner.run("normal"), FAILED)
        self.assertIn("no-answer", "\n".join(self.lines))
        self.finish()

    def test_request_that_arrives_in_two_parts(self):
        near, far = link.pair()
        thread = threading.Thread(target=self.middleware.run, args=(far,), daemon=True)
        thread.start()
        message = self.profile.build("normal", profile.Values())[0]
        request = wire.form_request(self.profile, near, message.records)
        near.write(request[:200])
        time.sleep(0.3)
        near.write(request[200:])
        thread.join(5)
        near.close()
        self.assertEqual(len(self.middleware.pushed), 4)

    def test_names_and_values_are_at_the_places_that_the_parser_reads(self):
        message = self.profile.build("normal", profile.Values())[0]
        self.assertEqual(message.records[0], "POST /")
        body = form.parse("&".join(message.records[1:]))
        self.assertEqual(body.get("pId"), SAMPLE)
        for ion in ("Na", "K", "Cl", "Ca"):
            self.assertTrue(body.get("ionData[%s][ion]" % ion), ion)
            for part in ("conc", "strUnits", "min", "max", "flag", "sampleType"):
                self.assertIn("ionData[%s][%s]" % (ion, part), [name for name, _ in body.pairs])
        self.assertEqual(body.get("ionData[Na][strUnits]"), "mmol/L")

    def test_the_request_has_a_length_and_a_form_type(self):
        message = self.profile.build("normal", profile.Values())[0]
        near, far = link.pair()
        request = wire.form_request(self.profile, near, message.records)
        near.write(request)
        seen = http_link.read_request(far, 2)
        self.assertEqual((seen.method, seen.target, seen.problems), ("POST", "/", []))
        self.assertEqual(seen.headers["content-type"], "application/x-www-form-urlencoded")
        self.assertEqual(len(seen.body), int(seen.headers["content-length"]))
        near.close()
        far.close()
