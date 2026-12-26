"""Profile mindray-bc5150: the messages must be readable with the rules of the middleware ccmw-mindray-bc5150.

The analyzer is the TCP server here: the restated middleware connects to the simulator.
"""

import os
import sys
import threading
import unittest
from datetime import datetime

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.dirname(os.path.dirname(HERE))]

from ansim import SimError, hl7, link, profile  # noqa: E402
from ansim.runner import PASSED, Runner  # noqa: E402
from middleware_test import SAMPLE, UNKNOWN  # noqa: E402
from restated_bc5150 import BC5150Middleware  # noqa: E402

WBC = (SAMPLE, "WBC", "6.15", "10*9/L")
HGB = (SAMPLE, "HGB", "13.2", "g/dL")


class MindrayBC5150(unittest.TestCase):

    def setUp(self):
        self.profile = profile.load("mindray-bc5150")
        self.listener = link.Listener("127.0.0.1", 0)
        self.lines = []
        self.middleware = BC5150Middleware()
        self.runner = Runner(self.profile, lambda left: self.listener.accept(left), profile.Values(
            SAMPLE, UNKNOWN, datetime(2026, 1, 2, 10, 15)), say=self.lines.append, wait=1,
                             middleware=self.profile.data["specification"]["middleware"][0])
        self.thread = threading.Thread(target=self.connect, daemon=True)
        self.thread.start()

    def connect(self):
        try:
            connection = link.connect("127.0.0.1", self.listener.port)
        except SimError:  # a test that needs no connection can close the port first
            return
        self.middleware.run(connection)

    def tearDown(self):
        self.finish()

    def finish(self):
        self.runner.close()
        self.listener.close()
        self.thread.join(10)
        self.assertFalse(self.thread.is_alive())

    def run_case(self, case_id):
        self.assertEqual(self.runner.run(case_id), PASSED, "\n".join(self.lines))
        self.finish()

    def rows(self):
        return [(row["sampleId"], row["testCode"], row["resultValueString"], row["resultUnits"])
                for row in self.middleware.pushed]

    def test_the_analyzer_is_the_server(self):
        self.assertEqual(self.profile.connection["role"], "server")

    def test_normal(self):
        self.run_case("normal")
        self.assertEqual(self.rows(), [WBC, HGB])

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

    def test_sample_and_code_are_at_the_places_that_the_parser_reads(self):
        records = self.profile.build("normal", profile.Values())[0].records
        obr = next(record for record in records if record.startswith("OBR")).split("|")
        obx = next(record for record in records if record.startswith("OBX")).split("|")
        self.assertEqual(obr[3], SAMPLE)                     # OBR-3
        self.assertEqual(obx[3].split("^")[1], "WBC")        # OBX-3, component 2
        self.assertEqual((obx[5], obx[6]), ("6.15", "10*9/L"))  # OBX-5, OBX-6
        self.assertEqual(hl7.parse("\r".join(records)).problems, [])


if __name__ == "__main__":
    unittest.main()
