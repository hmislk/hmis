"""Profile humacount-5d: the messages must be readable with the rules of the middleware HumaCount5D."""

import os
import sys
import threading
import time

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.dirname(os.path.dirname(HERE))]

from ansim import hl7, hl7_link, link, profile, wire  # noqa: E402
from ansim.runner import PASSED  # noqa: E402
from middleware_test import SAMPLE, UNKNOWN, MiddlewareTest  # noqa: E402
from restated_humacount5d import HumaCount5DMiddleware  # noqa: E402

WBC = (SAMPLE, "WBC", "6.15", "10*9/L")
HGB = (SAMPLE, "HGB", "13.2", "g/dL")


class HumaCount5D(MiddlewareTest):
    profile_name = "humacount-5d"

    def setUp(self):
        self.middleware = HumaCount5DMiddleware()
        super().setUp()

    def rows(self):
        return [(row["sampleId"], row["testCode"], row["resultValueString"], row["resultUnits"])
                for row in self.middleware.pushed]

    def test_normal(self):
        output = self.run_case("normal")
        self.assertEqual(self.rows(), [WBC, HGB])
        self.assertIn("sent", output)

    def test_resend(self):
        self.run_case("resend")
        self.assertEqual(self.rows(), [WBC, HGB, WBC, HGB])

    def test_repeat(self):
        self.run_case("repeat")
        self.assertEqual([row[2] for row in self.rows()], ["6.15", "6.48"])

    def test_unknown_sample(self):
        self.run_case("unknown-sample")
        self.assertEqual({row[0] for row in self.rows()}, {UNKNOWN})

    def test_control(self):
        self.run_case("control")
        self.assertEqual({row[0] for row in self.rows()}, {"MWSIM-CONTROL"})

    def test_text_result(self):
        self.run_case("text-result")
        self.assertEqual(self.rows(), [(SAMPLE, "WBC", "<0.10", "10*9/L")])

    def test_error(self):
        self.run_case("error")
        self.assertEqual(self.rows(), [])

    def test_order_request_and_calibrator_are_not_possible(self):
        self.assertFalse(self.profile.possible("order-request"))
        self.assertFalse(self.profile.possible("calibrator"))

    def test_all_cases_in_one_run(self):
        for case_id in [case_id for case_id in self.profile.cases if self.profile.possible(case_id)]:
            self.assertEqual(self.runner.run(case_id), PASSED, "\n".join(self.lines))
        self.assertEqual(self.runner.opened, 1)  # the session is "keep"
        self.finish()
        self.assertEqual(len(self.middleware.pushed), 13)

    def test_message_that_arrives_in_two_parts(self):
        near, far = link.pair()
        thread = threading.Thread(target=self.middleware.run, args=(far,), daemon=True)
        thread.start()
        message = self.profile.build("normal", profile.Values())[0]
        frame = hl7_link.wrap(wire.hl7_payload(self.profile, message.records))
        near.write(frame[:120])
        time.sleep(0.3)
        near.write(frame[120:])
        near.close()
        thread.join(5)
        self.assertEqual(len(self.middleware.pushed), 2)

    def test_sample_and_code_are_at_the_places_that_the_parser_reads(self):
        records = self.profile.build("normal", profile.Values())[0].records
        obr = next(record for record in records if record.startswith("OBR")).split("|")
        obx = next(record for record in records if record.startswith("OBX")).split("|")
        self.assertEqual(obr[3], SAMPLE)                     # OBR-3
        self.assertEqual(obx[3].split("^")[1], "WBC")        # OBX-3, component 2
        self.assertEqual((obx[5], obx[6]), ("6.15", "10*9/L"))  # OBX-5, OBX-6
        self.assertGreater(len(obx), 6)
        self.assertEqual(hl7.parse("\r".join(records)).problems, [])


if __name__ == "__main__":
    import unittest
    unittest.main()
