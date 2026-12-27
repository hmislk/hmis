"""The test peer for the web form profiles: its answers and its faults, on the command line."""

import copy
import os
import sys
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.dirname(os.path.dirname(HERE))]

from ansim import SimError, profile  # noqa: E402
from fake_middleware import command  # noqa: E402


class FormPeer(unittest.TestCase):

    def test_peer_accepts_a_post_and_refuses_another_method(self):
        for name in ("smartlyte-plus", "humalyte"):
            code, out, _ = command("try", name, "normal", "error-method", "--wait", "2")
            self.assertEqual(code, 0, out)
            self.assertIn("peer read: sample 990000001, code Na, value 140.20, unit mmol/L", out)
            self.assertIn("HTTP 405", out)

    def test_faults_of_the_peer(self):
        for fault, text in (("refuse", "refused"), ("silent", "no-answer")):
            code, out, _ = command("try", "humalyte", "normal", "--fault", fault, "--wait", "0.6")
            self.assertEqual(code, 1, out)
            self.assertIn(text, out)

    def test_faults_for_astm_only(self):
        code, _, err = command("try", "humalyte", "normal", "--fault", "nak")
        self.assertEqual(code, 2)
        self.assertIn("ASTM", err)

    def test_show_prints_the_request_line_and_the_pairs(self):
        code, out, _ = command("show", "humalyte", "error-method", "--sample", "990000002")
        self.assertEqual(code, 0)
        self.assertIn("  GET /\n  test=990000002\n  pId=990000002", out)

    def change(self, change):
        data = copy.deepcopy(profile.load("humalyte").data)
        change(data)
        with self.assertRaises(SimError) as problem:
            profile.Profile("test", data)
        return str(problem.exception)

    def test_mistakes_in_a_form_profile_are_reported(self):
        self.assertIn("form", self.change(lambda data: data.update(protocol="forms")))
        self.assertIn("one *", self.change(lambda data: data["fields"]["results"].update(code="name")))
        self.assertIn("results only", self.change(lambda data: data["fields"].update(orders={})))
        self.assertIn("empty", self.change(lambda data: data.update(orderAnswer={"MSH-9.1": ["ORR"]})))
        self.assertIn("{{nothing}}", self.change(lambda data: data["messages"]["results"].append("a={{nothing}}")))


if __name__ == "__main__":
    unittest.main()
