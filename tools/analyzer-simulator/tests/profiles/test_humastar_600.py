"""Profile humastar-600: the messages must be readable with the rules of the middleware HumaStar600."""

import os
import sys
import threading
import time

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.dirname(os.path.dirname(HERE))]

from ansim import frames, link, profile, wire  # noqa: E402
from ansim.runner import PASSED  # noqa: E402
from middleware_test import SAMPLE, UNKNOWN, MiddlewareTest  # noqa: E402
from restated_humastar import HumaStarMiddleware  # noqa: E402

GLU = (SAMPLE, "GLU", "98.4", "mg/dL")
CREA = (SAMPLE, "CREA", "1.02", "mg/dL")


class HumaStar600(MiddlewareTest):
    profile_name = "humastar-600"

    def setUp(self):
        self.middleware = HumaStarMiddleware()
        super().setUp()

    def rows(self):
        return [(row["sampleId"], row["testCode"], row["resultValueString"], row["resultUnits"])
                for row in self.middleware.pushed]

    def test_normal(self):
        output = self.run_case("normal")
        self.assertEqual(self.rows(), [GLU, CREA])
        self.assertIn("sent", output)

    def test_resend(self):
        self.run_case("resend")
        self.assertEqual(self.rows(), [GLU, CREA, GLU, CREA])

    def test_repeat(self):
        self.run_case("repeat")
        self.assertEqual([row[2] for row in self.rows()], ["98.4", "101.2"])

    def test_unknown_sample(self):
        self.run_case("unknown-sample")
        self.assertEqual({row[0] for row in self.rows()}, {UNKNOWN})

    def test_control(self):
        self.run_case("control")
        self.assertEqual({row[0] for row in self.rows()}, {"MWSIM-CONTROL"})

    def test_text_result(self):
        self.run_case("text-result")
        self.assertEqual(self.rows(), [(SAMPLE, "GLU", ">600", "mg/dL")])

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
        data = b"\x05" + b"".join(frames.STX + text + frames.ETX + frames.checksum(text + frames.ETX) + b"\r\n"
                                  for text in wire.astm_texts(self.profile, message.records)) + b"\x04"
        near.write(data[:90])
        time.sleep(0.3)
        near.write(data[90:])
        time.sleep(0.3)
        near.close()
        thread.join(5)
        self.assertEqual(len(self.middleware.pushed), 2)

    def test_frames_have_no_number_and_start_with_the_record_type(self):
        records = self.profile.build("normal", profile.Values())[0].records
        self.assertEqual([record[0] for record in records], ["H", "P", "O", "R", "R", "L"])
        self.assertEqual(records[2].split("|")[2], SAMPLE)       # O-3
        self.assertEqual(records[3].split("|")[2], "^^^GLU")     # R-3
        self.assertEqual(records[3].split("|")[3:5], ["98.4", "mg/dL"])  # R-4, R-5
        self.assertGreater(len(records[3].split("|")), 4)
        near, far = link.pair()
        report = wire.astm_side(self.profile, near, "analyzer").send(wire.astm_texts(self.profile, records))
        time.sleep(0.1)
        data = far.drain()
        self.assertEqual(report.outcome, "sent")
        self.assertTrue(data.startswith(b"\x05\x02H|"), data[:10])
        self.assertTrue(data.endswith(b"\x04"))
        self.assertNotIn(b"\x021H", data)
        near.close()
        far.close()


if __name__ == "__main__":
    import unittest
    unittest.main()
