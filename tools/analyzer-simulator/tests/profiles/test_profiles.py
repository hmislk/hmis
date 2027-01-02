"""Rules for all profiles, the test peer and the command line."""

import copy
import os
import re
import subprocess
import sys
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.dirname(os.path.dirname(HERE))]

from ansim import TOOL_DIR, SimError, link, makers, peer, profile  # noqa: E402
from fake_middleware import command  # noqa: E402

ENUM = os.path.join(os.path.dirname(os.path.dirname(TOOL_DIR)),
                    "src", "main", "java", "com", "divudi", "core", "data", "lab", "Analyzer.java")


def analyzer_types():
    with open(ENUM, encoding="utf-8") as handle:
        return re.findall(r'^ +(\w+)\("', handle.read(), re.M)


class ProfileFiles(unittest.TestCase):

    def test_each_profile_is_correct_and_belongs_to_an_analyzer_type(self):
        types = analyzer_types()
        self.assertEqual(len(types), 18)
        for name in profile.names():
            self.assertIn(profile.load(name).data["analyzerType"], types)

    def test_readme_shows_each_type_with_its_state(self):
        with open(os.path.join(TOOL_DIR, "README.md"), encoding="utf-8") as handle:
            rows = dict(re.findall(r"^\| `(\w+)` \| (Profile ready|To do) \|", handle.read(), re.M))
        self.assertEqual(sorted(rows), sorted(analyzer_types()))
        ready = {name for name, state in rows.items() if state == "Profile ready"}
        self.assertEqual(ready, {profile.load(name).data["analyzerType"] for name in profile.names()})

    def change(self, change):
        data = copy.deepcopy(profile.load("indiko-plus").data)
        change(data)
        with self.assertRaises(SimError) as problem:
            profile.Profile("test", data)
        return str(problem.exception)

    def test_mistakes_in_a_profile_are_reported(self):
        self.assertIn("control", self.change(lambda data: data["cases"].pop("control")))
        self.assertIn("frameSize", self.change(lambda data: data["astm"].update(frameSize=1)))
        self.assertIn("{{nothing}}", self.change(lambda data: data["messages"]["query"].append("C|{{nothing}}")))
        self.assertIn("middle", self.change(lambda data: data["connection"].update(role="middle")))
        self.assertIn("O3", self.change(lambda data: data["fields"]["results"].update(sampleId="O3")))
        self.assertIn("XYZ", self.change(
            lambda data: data["cases"]["normal"]["steps"][0].update(results=[{"test": "XYZ"}])))
        self.assertIn("reason", self.change(lambda data: data["cases"].update(control={"notPossible": ""})))

    def test_frame_text_must_be_a_positive_number(self):
        for size in (0, -1, 1.5, "240", True):
            self.assertIn("frameText", self.change(lambda data: data["astm"].update(frameText=size)))

    def test_case_must_have_steps(self):
        for steps in ([], {}):
            self.assertIn("steps", self.change(lambda data: data["cases"]["order-request"].update(steps=steps)))

    def test_places_start_at_1(self):
        for path in ("O-0", "O-3.0", "O-0.1"):
            self.assertIn(path, self.change(lambda data: data["fields"]["orders"].update(sampleId=path)))

    def test_control_and_calibrator_names_have_no_digits(self):
        for name in profile.names():
            for case_id in ("control", "calibrator"):
                for wrong in ({"sampleText": "QC1"}, {"sample": "known"},
                              {"again": False}, {"again": None},
                              {"sampleText": "QC", "values": {"sampleId": "1"}}):
                    data = copy.deepcopy(profile.load(name).data)
                    if "notPossible" in data["cases"][case_id]:
                        continue
                    step = data["cases"][case_id]["steps"][0]
                    step.pop("sampleText")
                    step.update(wrong)
                    with self.assertRaises(SimError, msg=(name, case_id, wrong)):
                        profile.Profile(name, data)
        self.assertIn("digits", self.change(
            lambda data: data["cases"]["normal"]["steps"][0].update(sampleText="QC1")))

    def test_each_message_of_a_run_has_its_own_time(self):
        one, run = profile.load("indiko-plus"), profile.Values()
        times = [message.records[-2].split("|")[12] for case_id in ("normal", "text-result", "control")
                 for message in one.build(case_id, run)]
        self.assertEqual(len(set(times)), 3)

    def test_delimiters_in_a_value_are_escaped(self):
        one = profile.load("ba400")
        message = one.build("normal", profile.Values(sample="A|1^2"))[0]
        self.assertIn("SPM|1|A\\F\\1\\S\\2|", message.records[1])

    def test_message_numbers_are_different_except_in_a_resend(self):
        one = profile.load("ba400")
        first, second = one.build("resend", profile.Values())
        self.assertIs(first, second)
        first, second = one.build("repeat", profile.Values())
        self.assertNotEqual(first.control_id, second.control_id)


class Commands(unittest.TestCase):

    def test_list_and_show(self):
        code, out, _ = command("list")
        self.assertEqual(code, 0)
        for name in profile.names():
            self.assertIn(name, out)
            code, text, _ = command("list", name)
            self.assertEqual(code, 0)
            self.assertIn("order-request", text)
        self.assertIn("|990000002|", command("show", "ba400", "normal", "--sample", "990000002")[1])

    def test_try_runs_all_cases_of_each_profile(self):
        for name in profile.names():
            code, out, _ = command("try", name)
            self.assertEqual(code, 0, out)
            self.assertIn("peer read: sample 990000001", out)

    def test_faults_of_the_peer(self):
        for name, fault, code, text in (
                ("indiko-plus", "nak", 0, "sent again after NAK"), ("indiko-plus", "busy", 0, "busy"),
                ("indiko-plus", "refuse", 1, "refused"), ("indiko-plus", "silent", 1, "no-answer"),
                ("ba400", "refuse", 1, "refused"), ("ba400", "silent", 1, "no-answer")):
            result = command("try", name, "normal", "--fault", fault, "--wait", "0.6")
            self.assertEqual(result[0], code, result)
            self.assertIn(text, result[1])

    def test_problems_give_exit_code_2(self):
        listener = link.Listener("127.0.0.1", 0)
        port = str(listener.port)
        for words, text in (
                (("show", "nothing", "normal"), "indiko-plus"), (("show", "ba400", "nothing"), "no case nothing"),
                (("show", "indiko-plus", "calibrator"), "calibrator"),
                (("try", "indiko-plus", "calibrator"), "no case to run"),
                (("try", "ba400", "normal", "--fault", "nak"), "ASTM"),
                (("serve", "ba400", "normal", "--port", port), "Cannot listen"),
                (("serve", "ba400", "normal", "--bind", "0.0.0.0"), "--allow-remote"),
                (("send", "ba400", "normal", "--host", "example.invalid"), "--allow-remote"),
                (("peer", "ba400", "--connect", "example.invalid:99"), "--allow-remote")):
            code, _, err = command(*words)
            self.assertEqual(code, 2, words)
            self.assertIn(text, err)
        listener.close()
        self.assertIn("No connection", command("send", "ba400", "normal", "--port", port)[2])

    def test_analyzer_as_client_and_as_server(self):
        for name in profile.names():
            one = profile.load(name)
            helper = makers.peer_class(one)(one, profile.Values(), say=lambda text: None)
            listener = link.Listener("127.0.0.1", 0)
            peer.start(helper, listener)
            code, out, _ = command("send", name, "normal", "order-request", "--port", str(listener.port))
            self.assertEqual(code, 0, out)
            listener.close()

            helper = makers.peer_class(one)(one, profile.Values(), say=lambda text: None)  # a new middleware
            before = len(helper.received)
            with subprocess.Popen([sys.executable, os.path.join(TOOL_DIR, "simulate.py"), "serve", name, "resend",
                                   "--port", "0"], stdout=subprocess.PIPE, universal_newlines=True) as server:
                port = int(re.search(r"port (\d+)", server.stdout.readline()).group(1))
                while len(helper.received) < before + 2:
                    helper.serve(link.connect("127.0.0.1", port))
                self.assertIn("PASSED", server.communicate(timeout=20)[0])
            self.assertEqual(server.returncode, 0)


if __name__ == "__main__":
    unittest.main()
