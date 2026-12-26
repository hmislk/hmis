"""Tests that need no server and no database: python3 -m unittest discover -s tools/middleware-simulator/tests"""

import contextlib
import copy
import io
import json
import os
import re
import sys
import tempfile
import threading
import unittest
from datetime import datetime, timedelta, timezone
from http.server import BaseHTTPRequestHandler, HTTPServer

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import simulate  # noqa: E402
from mwsim import REPO_DIR, TOOL_DIR, SimError, cases, compare, config, db, fixtures, state, watch  # noqa: E402
from mwsim.client import Client  # noqa: E402
from mwsim.normalise import Clock, Normaliser, time_token  # noqa: E402

KNOWN = {"sampleId": 4711, "sampleId2": 4712, "unknownSampleId": 700004711, "username": "labuser",
         "resultDateTime": "20260102101500", "messageControlId": "abc-1", "queryTag": "tag1"}
# The server is at +05:30, and its local time is 10:15:00.
CLOCK = Clock(datetime(2026, 1, 2, 4, 46, tzinfo=timezone.utc), timedelta(hours=5, minutes=30))


def settings(**changes):
    values = {"SIM_BASE_URL": "http://localhost:1/x", "SIM_USERNAME": "labuser", "SIM_PASSWORD": "unit-test-value",
              "SIM_DB_OPTION_FILE": os.path.abspath(sys.executable), "SIM_DB_SCHEMA": "testschema"}
    values.update(changes)
    return config.Config(values)


def result_answer(sample=4711, value="98.4", status="Success", code=200):
    return {"status": code, "contentType": "application/json", "body":
            '{"status":"Results Plus processed with details.", "details":[{"frameNumber":4,"testCode":"GLU",'
            '"resultValueString":"%s","resultDateTime":"20260102101500","sampleId":"%s","status":"%s"}]}'
            % (value, sample, status)}


def report_rows(sample=4711, text="98.4", number=98.4):
    names = state.Names({"department": 1, "institution": 2, "machine:IndikoPlus": 3},
                        {"user": 9, "department": 10, "institution": 11})
    report = dict.fromkeys(("type", "reportFormat", "dataEntryAt", "dataEntryUser", "dataEntryDepartment",
                            "dataEntryInstitution", "dataEntryComments", "automatedAt", "automatedUser",
                            "automatedAnalyzer", "automatedDepartment", "automatedInstitution", "status", "creater",
                            "patientAge", "patientGender", "automated", "approved", "retired", "createdAt",
                            "approvedAt", "approvedUser", "approvedDepartment", "approvedInstitution", "cancelled",
                            "automatedDepartmentAnalyzer"))
    report.update(id=50, pi=60, format="MWSIM indiko", dataEntered=1, sampleIds="%d " % sample, patientName="MWSIM")
    row = {"report": 50, "item": "GLU", "str": text, "double": number, "lobLength": None, "imageLength": None,
           "fileType": None, "fileName": None, "retired": 0}
    return state.shape(names, {}, {"status": 4, "ready": 0, "sent": 0, "received": 0, "bill": 17},
                       [{"id": 60, "name": "MWSIM indiko", "status": 17, "performed": 1, "performedAt": "set",
                         "performedUser": None, "dataEntered": None, "approved": 0, "approvedAt": None,
                         "approvedUser": None, "approvedDepartment": None, "retired": 0, "cancelled": 0}],
                       [report], [row], [{"investigation": "MWSIM indiko", "component": "MWSIM main", "retired": 0,
                                          "cancelled": 0, "separated": 0}])


def record(answer, rows, known=None):
    normaliser = Normaliser(dict(KNOWN, **(known or {})))
    return json.loads(json.dumps({"case": "c", "origin": "real", "steps": [
        {"send": "c", "response": normaliser.response(answer), "state": {"sampleId": normaliser.state(rows)}}]}))


class ComparisonTest(unittest.TestCase):
    """Criterion 9 and 10."""

    def setUp(self):
        self.baseline = record(result_answer(), report_rows())

    def failed(self, new, entries=(), used=None):
        return compare.compare_case("c", self.baseline, new, list(entries), set() if used is None else used)[0]

    def test_same_result_with_other_ids_passes(self):
        other = record(result_answer(sample=9900), report_rows(sample=9900), {"sampleId": 9900})
        self.assertEqual([], self.failed(other))

    def test_changed_status_fails(self):
        fields = [f for f, _, _ in self.failed(record(result_answer(code=202), report_rows()))]
        self.assertEqual(["steps[0].response.status"], fields)

    def test_changed_body_fails(self):
        fields = [f for f, _, _ in self.failed(record(result_answer(status="Failure"), report_rows()))]
        self.assertEqual(["steps[0].response.body"], fields)

    def test_changed_report_value_fails(self):
        fields = [f for f, _, _ in self.failed(record(result_answer(), report_rows(text="98.5")))]
        self.assertEqual(["steps[0].state.sampleId.investigations[0].reports[0].values[0].strValue"], fields)

    def test_empty_number_is_not_zero(self):
        self.baseline = record(result_answer(), report_rows(number=0.0))
        self.assertEqual(1, len(self.failed(record(result_answer(), report_rows(number=None)))))

    def test_more_reports_fail(self):
        new = copy.deepcopy(self.baseline)
        investigation = new["steps"][0]["state"]["sampleId"]["investigations"][0]
        investigation["reports"].append(investigation["reports"][0])
        fields = [f for f, _, _ in self.failed(new)]
        self.assertEqual(["steps[0].state.sampleId.investigations[0].reports[1]"], fields)

    def test_approved_change_accepts_only_that_difference(self):
        field = "steps[0].state.sampleId.investigations[0].reports[0].values[0].strValue"
        entry = {"case": "c", "field": field, "new": "98.5", "reason": "r", "issue": 1}
        used = set()
        self.assertEqual([], self.failed(record(result_answer(), report_rows(text="98.5")), [entry], used))
        self.assertEqual({0}, used)
        self.assertEqual(1, len(self.failed(record(result_answer(), report_rows(text="98.6")), [entry])))
        both = record(result_answer(code=202), report_rows(text="98.5"))
        self.assertEqual(["steps[0].response.status"], [f for f, _, _ in self.failed(both, [entry])])
        self.assertEqual(1, len(self.failed(record(result_answer(), report_rows(text="98.5")),
                                            [dict(entry, case="other")])))

    def test_true_is_not_one(self):
        self.assertEqual(1, len(compare.differences({"a": True}, {"a": 1})))

    def load(self, *entries):
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, "approved.json")
            with open(path, "w", encoding="utf-8") as handle:
                json.dump({"changes": entries}, handle)
            return compare.load_approved(path)

    def test_approved_change_needs_reason_and_exact_pattern(self):
        good = {"case": "c", "field": "f", "newPattern": r"Results Added \d+", "reason": "r", "issue": 1}
        self.assertEqual([good], self.load(good))
        for bad in (dict(good, reason=""), dict(good, issue=None), dict(good, newPattern=".*"),
                    dict(good, new="x"), dict(good, extra=1)):
            with self.assertRaises(SimError):
                self.load(bad)

    def test_wide_pattern_does_not_approve(self):
        """M1: a pattern may leave open only the part that changes in each run."""
        wrong = '{"status":"Results Plus processed with details.", "details":[{"status":"Failure"}]}'
        new = copy.deepcopy(self.baseline)
        new["steps"][0]["response"]["body"] = wrong
        entry = {"case": "c", "field": "steps[0].response.body", "reason": "r", "issue": 1}
        for pattern in (r".{17,}", r"[^?]+[^1]", r".*[}>]", r"\{.*", r'\{"status":"[\w .]+", "details":\[\{"status":"\w+"\}\]\}',
                        re.escape(wrong).replace("Failure", r"\w+"), re.escape(wrong) + ".*"):
            self.assertEqual(1, len(self.failed(new, [dict(entry, newPattern=pattern)])), pattern)
            self.assertTrue(compare.pattern_problem(pattern, result_answer()["body"], wrong), pattern)
        self.assertEqual([], self.failed(new, [dict(entry, newPattern=re.escape(wrong))]))

    def test_pattern_that_accepts_the_baseline_is_refused(self):
        self.assertIn("baseline", compare.pattern_problem(r"Results for \d+ added", "Results for 12 added", "Results for 13 added"))

    def test_exact_pattern_with_a_number_that_changes_is_accepted(self):
        old, new = "Results Added Successfully", "Message 5f3a9c1e saved for the sample, wait for the report"
        self.assertIsNone(compare.pattern_problem(r"Message [0-9a-f]{8} saved for the sample, wait for the report", old, new))

    def test_file_format_keeps_every_value(self):
        self.assertEqual(self.baseline, json.loads(compare.dumps(self.baseline)))


class NormaliserTest(unittest.TestCase):
    def body(self, text, **known):
        return Normaliser(dict(KNOWN, **known), {"loginDepartment": "Same Name", "loginInstitution": "Same Name"}, CLOCK).body(text)

    def test_value_equal_to_an_id_stays_visible(self):
        text = '{"testCode":"GLU","resultValueString":"4711","resultValue":4711.0,"sampleId":"4711"}'
        self.assertEqual('{"testCode":"GLU","resultValueString":"4711","resultValue":4711.0,"sampleId":"{{sampleId}}"}',
                         self.body(text))
        rows = Normaliser(KNOWN).state(report_rows(text="4711", number=4711.0))
        report = rows["investigations"][0]["reports"][0]
        self.assertEqual(("4711", 4711.0), (report["values"][0]["strValue"], report["values"][0]["doubleValue"]))
        self.assertEqual("{{sampleId}} ", report["sampleIds"])

    def test_number_of_another_sample_stays_visible(self):
        self.assertEqual("Results Added Successfully for Sample ID : 4799",
                         self.body("Results Added Successfully for Sample ID : 4799"))
        self.assertEqual("Results Added Successfully for Sample ID : 47110",
                         self.body("Results Added Successfully for Sample ID : 47110"))

    def test_sentences(self):
        for text, expected in (
                ("Results Added Successfully for Sample ID : 4711",
                 "Results Added Successfully for Sample ID : {{sampleId}}"),
                ("Patient sample not found for ID: 700004711", "Patient sample not found for ID: {{unknownSampleId}}"),
                ("#{success=false|msg=Wrong Sample ID. Please resent results 700004711}",
                 "#{success=false|msg=Wrong Sample ID. Please resent results {{unknownSampleId}}}"),
                ("Invalid sample ID: 4711-TEST", "Invalid sample ID: {{sampleId}}-TEST"),
                ("Invalid sample ID: MWSIM1CTRL", "Invalid sample ID: MWSIM1CTRL"),
                ("Department not found for ID: 0", "Department not found for ID: 0"),
                ("Invalid observation value: 4711", "Invalid observation value: 4711"),
                ("User is not found for ID: labuser", "User is not found for ID: {{username}}")):
            self.assertEqual(expected, self.body(text))

    def test_time_token_keeps_format_null_and_empty(self):
        self.assertEqual('"orderDateTime":"{{time MMM d, yyyy, h:mm:ss a}}"',
                         self.body('"orderDateTime":"Jan 2, 2026, 10:15:00 AM"'))
        self.assertEqual('"orderDateTime":"{{time MMM d, yyyy h:mm:ss a}}"',
                         self.body('"orderDateTime":"Jan 2, 2026 10:15:00 AM"'))
        self.assertEqual('"orderDateTimeStr":""', self.body('"orderDateTimeStr":""'))
        self.assertEqual('"orderDateTime":null', self.body('"orderDateTime":null'))
        self.assertEqual("02/01/2026", time_token("02/01/2026", CLOCK))
        self.assertEqual('"resultDateTime":"{{resultDateTime}}"', self.body('"resultDateTime":"20260102101500"'))
        self.assertEqual('"resultDateTime":"20260102101501"', self.body('"resultDateTime":"20260102101501"'))

    def test_hl7_answer(self):
        import base64
        text = ("MSH|^~\\&|oHIMS|Same Name|Same Name|sample id|20260102101500.123+0530||ACK^R22^ACK|12|P|2.5.1\r"
                "MSA|AA|abc-1\r")
        body = '{"result":"%s"}' % base64.b64encode(text.encode()).decode()
        self.assertEqual(
            '{"result":"base64 of [MSH|^~\\&|oHIMS|{{loginDepartment}}|{{loginInstitution}}|sample id|{{time yyyyMMddHHmmss[.SSS]Z, server zone}}||'
            'ACK^R22^ACK|{{serverControlId}}|P|2.5.1\rMSA|AA|{{messageControlId}}\r]"}', self.body(body))
        self.assertEqual('{"result":""}'.replace('""', '"base64 of []"'), self.body('{"result":""}'))
        self.assertEqual('{"result":"not base64"}', self.body('{"result":"not base64"}'))

    def test_hl7_time_with_fewer_digits_and_order_answer(self):
        import base64
        for time in ("20260102101500+0530", "20260102101500.1+0530", "20260102101500.12+0530"):
            self.assertEqual("{{time yyyyMMddHHmmss[.SSS]Z, server zone}}", time_token(time, CLOCK))
        self.assertEqual("20260102101500.1234+0530", time_token("20260102101500.1234+0530", CLOCK))
        text = "MSH|^~\\&|oHIMS|A|B|sample id||RSP^K11^RSP_K11|%s:20260102101500|P" % KNOWN["queryTag"]
        body = '{"result":"%s"}' % base64.b64encode(text.encode()).decode()
        self.assertEqual('{"result":"base64 of [MSH|^~\\&|oHIMS|A|B|sample id||RSP^K11^RSP_K11|'
                         '{{queryTag}}:{{time yyyyMMddHHmmss}}|P]"}', self.body(body))

    def test_wrong_time_stays_visible(self):
        """L1: the time must be near now, and the offset must be the one of the server."""
        for text in ("20260102100000", "19700101000000", "Jan 1, 1970, 12:00:00 AM", "20260102101500+0000", "20260102044500"):
            self.assertEqual(text, time_token(text, CLOCK))
        self.assertEqual("{{time yyyyMMddHHmmss[.SSS]Z, server zone -0530}}", time_token("20260102044500+0000", CLOCK))
        self.assertEqual("20260102101500", time_token("20260102101500", None))
        other = Clock(CLOCK.now, timedelta(0))
        self.assertEqual("{{time yyyyMMddHHmmss[.SSS]Z, server zone}}", time_token("20260102044500+0000", other))

    def test_offset_of_the_server(self):
        now = datetime(2026, 1, 2, 4, 46, tzinfo=timezone.utc)
        self.assertEqual(timedelta(hours=5, minutes=30), Clock.learn('"orderDateTimeStr":"20260102101500"', now).offset)
        self.assertEqual(timedelta(hours=-3), Clock.learn('"orderDateTimeStr":"20260102014700"', now).offset)
        with self.assertRaises(SimError):
            Clock.learn("{}", now)

    def test_error_page(self):
        page = '<html><form id="f" action="/x/faces/errorPages/generalError.xhtml;jsessionid=91a3"></form></html>'
        answer = {"status": 500, "contentType": "text/html", "body": page}
        self.assertEqual(dict(answer, body="web page of HMIS: errorPages/generalError.xhtml"),
                         Normaliser(KNOWN).response(answer))
        self.assertIn("<html>", Normaliser(KNOWN).response(dict(answer, status=200))["body"])

    def test_mwapi_page_keeps_only_the_answer_text(self):
        """H2: the program reads from the first "#{" to the last "}" of the page."""
        def body(page):
            return Normaliser(KNOWN).response({"status": 200, "contentType": "text/html", "body": page}, page=True)["body"]
        page = '<head><link href="/%s/t.css;jsessionid=9?v=%s"/><script>if(a){b}</script></head><body>\n  %s\n </body>'
        text = "#{success=true|msg=Data Added to LIMS \nPatient = {x}\n}"
        self.assertEqual(text, body(page % ("hims", "14.0.18", text)))
        self.assertEqual(text, body(page % ("other", "15", text)))
        self.assertNotEqual(text, body(page % ("hims", "14.0.18", text.replace("true", "false"))))
        self.assertEqual("web page with no answer text", body(page % ("hims", "14.0.18", "")))

    def dimension(self, *fields):
        text = "\x1c".join(fields) + "\x1c"
        message = b"\x02" + text.encode() + ("%02X" % (sum(text.encode()) % 256)).encode() + b"\x03"
        return "#{success=true|toAnalyzer=%s}" % "".join("%d+" % byte for byte in message)

    def test_dimension_answer(self):
        self.assertEqual("#{success=true|toAnalyzer=bytes of [<STX>D<FS>0<FS>0<FS>A<FS>4711<FS>{{sampleId}}<FS>GLU"
                         "<FS>{{checksum, 2 digits}}<ETX>]}", self.body(self.dimension("D", "0", "0", "A", "4711", "4711", "GLU")))
        wrong = self.dimension("M", "A", "").replace("+3+}", "+48+3+}")
        self.assertNotIn("{{checksum", self.body(wrong))

    def test_dimension_checksum_with_one_digit_is_different(self):
        """L2: 05 and 5 are different answers."""
        for number in range(60):
            two = self.dimension("M", "A", "x" * number).split("+")  # ..., two digits, ETX, "}"
            if two[-4] == "48" and two[-3] != "48":
                one = two[:-4] + two[-3:]
                self.assertIn("{{checksum, 2 digits}}", self.body("+".join(two)))
                self.assertIn("{{checksum, 1 digit}}", self.body("+".join(one)))
                return
        self.fail("no checksum that starts with 0 was found")


class RequestTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.samples, cls.cases = cases.load()
        numbers = {"sampleId": 4711, "sampleId2": 4712, "unknownSampleId": 700004711, "analyzerId": 5,
                   "departmentAnalyzerId": 6, "departmentId": 7}
        cls.values = cases.step_values(settings(), numbers, datetime(2026, 1, 2, 10, 15, tzinfo=timezone.utc))

    def request(self, case_id, **step):
        return cases.build_request(self.samples[case_id], step, self.values)

    def test_every_step_can_be_built(self):
        for case in self.cases:
            for step in case["steps"]:
                if "send" in step:
                    _, path, headers, body = cases.build_request(self.samples[step["send"]], step, self.values)
                    self.assertNotIn("{{", path + str(headers) + (body or b"").decode())

    def test_body_is_the_file_byte_for_byte(self):
        body = self.request("results-humastar600")[3]
        with open(os.path.join(TOOL_DIR, "cases/samples/results-humastar600.json"), "rb") as handle:
            original = handle.read()
        self.assertIn(b"\\u003c2.3", body)
        for name, text in self.values.items():
            original = original.replace(b"{{" + name.encode() + b"}}", str(text).encode())
        self.assertEqual(original, body)

    def test_raw_messages(self):
        path = self.request("mwapi-sysmex-255-bytes")[1]
        self.assertEqual(255, path.split("msg=")[1].count("+"))
        self.assertEqual(191, self.request("mwapi-sysmex-191-bytes")[1].split("msg=")[1].count("+"))
        numbers = [int(n) for n in self.request("mwapi-dimension-result")[1].split("msg=")[1].split("+")[:-1]]
        self.assertEqual((2, 3), (numbers[0], numbers[-1]))
        self.assertEqual(cases.dimension_checksum(bytes(numbers)).encode(), bytes(numbers[-3:-1]))

    def test_replace_must_match_one_time(self):
        with self.assertRaises(SimError):
            self.request("results-xl-200", replace=[["GLUCOSE", "X"]])

    def test_control_texts_use_only_the_sample_numbers_of_the_case(self):
        for case in self.cases:
            for step in case["steps"]:
                entry = self.samples.get(step.get("send"))
                if entry and entry.get("raw", "").endswith(".msg") and "limsmw" in entry["id"]:
                    text = cases.raw_message(entry, [tuple(c) for c in step.get("replace", ())], self.values).decode()
                    for segment in text.split("\r"):
                        if segment.startswith("SPM"):
                            digits = re.sub(r"\D", "", segment.split("|")[2])
                            self.assertIn(digits, ("", "4711", "700004711"), case["id"])
        # The ASTM text has no sample number at this place.
        text = cases.raw_message(self.samples["limsmw-astm-text"], (), self.values).decode()
        self.assertFalse(re.sub(r"\s", "", text[31:46]).isdigit())

    def test_sample_numbers_in_all_bodies(self):
        allowed = {"4711", "4712", "700004711", "MWSIM1CTRL", "QC1", "4711-TEST"}
        for entry in self.samples.values():
            body = (self.request(entry["id"])[3] or b"").decode()
            self.assertLessEqual(set(re.findall(r'"sampleId":"([^"]*)"', body)), allowed, entry["id"])

    def test_the_client_sends_the_bytes_and_keeps_cookies(self):
        seen = []

        class Handler(BaseHTTPRequestHandler):
            def do_POST(self):
                seen.append((dict(self.headers), self.rfile.read(int(self.headers["Content-Length"]))))
                self.send_response(417)
                self.send_header("Content-Type", "text/plain")
                self.send_header("Set-Cookie", "JSESSIONID=abc; Path=/x")
                self.end_headers()
                self.wfile.write(b"no")

            def log_message(self, *args):
                pass

        server = HTTPServer(("127.0.0.1", 0), Handler)
        threading.Thread(target=server.serve_forever, daemon=True).start()
        try:
            client = Client("http://127.0.0.1:%d/x" % server.server_port)
            answer = client.send("POST", "/y", {"Accept": "a, b"}, b"\x02\r\n\xc3\xa9")
            client.send("POST", "/y", {}, b"")
        finally:
            server.shutdown()
            server.server_close()
        self.assertEqual({"status": 417, "contentType": "text/plain", "body": "no"}, answer)
        self.assertEqual(b"\x02\r\n\xc3\xa9", seen[0][1])
        self.assertNotIn("Accept-Encoding", seen[0][0])
        self.assertEqual("JSESSIONID=abc", seen[1][0]["Cookie"])


class CoverageTest(unittest.TestCase):
    def setUp(self):
        self.samples, self.cases = cases.load()

    def test_complete(self):
        self.assertEqual([], cases.coverage_problems(self.samples, self.cases))
        self.assertEqual(18, len(cases.read_json("coverage.json")["analyzerTypes"]))

    def test_a_missing_case_is_found(self):
        fewer = [case for case in self.cases if case["id"] != "results-swelab-lumi"]
        self.assertTrue(cases.coverage_problems(self.samples, fewer))

    def test_real_and_derived_stay_visible(self):
        origins = [entry["origin"] for entry in self.samples.values()]
        self.assertEqual((71, 27), (origins.count("real"), origins.count("derived")))

    def test_every_fixture_code_exists_for_the_analyzer(self):
        for key, entry in fixtures.CATALOGUE.items():
            self.assertTrue(entry["items"] or entry.get("reportedAs") or entry.get("children"), key)


class PublicRepositoryTest(unittest.TestCase):
    """The files of this tool are public."""

    def files(self):
        for folder, folders, names in os.walk(TOOL_DIR):
            folders[:] = [name for name in folders if name != "__pycache__"]
            for name in names:
                with open(os.path.join(folder, name), encoding="utf-8", newline="") as handle:
                    yield os.path.join(folder, name), handle.read()

    def test_no_addresses_and_no_logins(self):
        for path, text in self.files():
            for address in re.findall(r"(?<![\d.])\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}(?![\d.])", text):
                self.assertIn(address, ("127.0.0.1", "192.0.2.1"), path)
            if os.sep + "cases" + os.sep in path or os.sep + "baseline" + os.sep in path:
                for login in re.findall(r'"(?:username|password)":"([^"]*)"', text):
                    self.assertRegex(login, r"^\{\{\w+\}\}$", path)
                self.assertNotRegex(text, r"Basic (?!\{\{)[A-Za-z0-9+/=]{8,}", path)


class SafetyTest(unittest.TestCase):
    def test_remote_server_needs_permission(self):
        with self.assertRaises(SimError):
            settings(SIM_BASE_URL="http://test.example/x")
        with self.assertRaises(SimError):
            settings(SIM_DB_HOST="db.example")
        settings(SIM_BASE_URL="http://test.example/x", SIM_ALLOW_REMOTE="yes")

    def test_settings_inside_the_repository_are_refused(self):
        with self.assertRaises(SimError):
            config.load(os.path.join(TOOL_DIR, "config.example.env"))
        with self.assertRaises(SimError):
            settings(SIM_DB_OPTION_FILE=os.path.join(REPO_DIR, "CLAUDE.md"))

    def database(self, host, port, schema="testschema", marker=None):
        database = db.Database(settings(SIM_DB_SERVER_NAME="test-host", SIM_ALLOW_REMOTE="yes"))

        def run(sql):
            if "@@port" in sql:
                return [[host, port, "uuid-1", schema]]
            if "information_schema" in sql:
                return [["1" if marker else "0"]]
            return marker or []
        database.run = run
        return database

    def test_tunnel_other_host_and_other_schema_are_refused(self):
        self.database("TEST-HOST.local", "3306").check_server()
        for host, port, schema in (("test-host", "3307", "testschema"), ("other", "3306", "testschema"),
                                   ("test-host", "3306", "live")):
            with self.assertRaises(SimError):
                self.database(host, port, schema).check_server()

    def test_marker(self):
        self.database("test-host", "3306", marker=[["uuid-1", "testschema"]]).check_marker()
        for marker in (None, [["uuid-2", "testschema"]], [["uuid-1", "other"]]):
            with self.assertRaises(SimError):
                self.database("test-host", "3306", marker=marker).check_marker()
        with self.assertRaises(SimError):
            self.database("test-host", "3306").write_marker("another", "testschema")

    def test_server_name_needs_permission(self):
        with self.assertRaises(SimError):
            settings(SIM_DB_SERVER_NAME="other")
        settings(SIM_DB_SERVER_NAME="other", SIM_ALLOW_REMOTE="yes")

    def test_permission_comes_from_the_file_only(self):
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, "sim.env")
            text = ("SIM_BASE_URL=http://localhost:1/x\nSIM_USERNAME=a\nSIM_PASSWORD=b\nSIM_DB_SCHEMA=s\n"
                    "SIM_DB_OPTION_FILE=%s\n" % os.path.abspath(sys.executable))
            with open(path, "w", encoding="utf-8") as handle:
                handle.write(text)
            old = dict(os.environ)
            os.environ.update({"SIM_ALLOW_REMOTE": "yes", "SIM_USERNAME": "c"})
            try:
                loaded = config.load(path)
                self.assertEqual((False, "c"), (loaded.allow_remote, loaded.username))
                with open(path, "a", encoding="utf-8") as handle:
                    handle.write("SIM_ALLOW_REMOTE=yes\n")
                self.assertTrue(config.load(path).allow_remote)
            finally:
                os.environ.clear()
                os.environ.update(old)

    def test_carriage_return_of_the_windows_client(self):
        """M4"""
        self.assertEqual([["1", "a"], ["2", "b\rc"]], db.rows_of("1\ta\r\n2\tb\rc\r\n"))
        self.assertEqual([["1", "a"]], db.rows_of("1\ta\n"))

    def init(self, recent=0, typed="testschema", **options):
        """init with a database that answers from here. Gives the SQL that writes."""
        facts = {"host": "test-host", "port": "3306", "schema": "testschema", "patients": 12, "bills": 34,
                 "recentBills": recent, "recentPatients": 0, "newestBill": "2020-01-01 00:00:00"}
        database = self.database("test-host", "3306")
        database.facts = lambda: facts
        written, run = [], database.run
        database.run = lambda sql: written.append(sql) if sql.startswith("CREATE") else run(sql)
        with contextlib.redirect_stdout(io.StringIO()) as shown:
            simulate.mark(database, "testschema", ask=lambda question: typed, **options)
        for text in ("test-host", "3306", "testschema", "12", "34"):
            self.assertIn(text, shown.getvalue())
        return written

    def test_init_asks_and_refuses_a_database_in_use(self):
        self.assertEqual(1, len(self.init()))
        with self.assertRaises(SimError):
            self.init(typed="yes")
        with self.assertRaises(SimError):
            self.init(recent=3)
        with self.assertRaises(SimError):
            self.init(recent=3, no_question=True)
        self.assertEqual(1, len(self.init(recent=3, allow_recent=True)))
        self.assertEqual(1, len(self.init(typed=None, no_question=True)))

    def test_program_error_is_not_a_difference(self):
        """L3: exit code 1 means a difference. An error of the program is 3."""
        original = cases.load
        cases.load = lambda: {}["missing"]
        try:
            with contextlib.redirect_stderr(io.StringIO()):
                self.assertEqual(3, simulate.main(["list"]))
        finally:
            cases.load = original


class OtherRowsTest(unittest.TestCase):
    """H1: a write to a row that the case does not own must be visible."""

    OWNED = {"bills": {1}, "samples": {10}, "investigations": {20}}

    def rows(self):
        return {"BILL": {1: (None, "a"), 2: (None, "a")}, "PATIENTSAMPLE": {10: (1, "a"), 11: (2, "a")},
                "PATIENTSAMPLECOMPONANT": {5: (10, "a"), 6: (11, "a")},
                "PATIENTINVESTIGATION": {20: (None, "a"), 21: (None, "a")},
                "PATIENTREPORT": {30: (20, "a"), 31: (21, "a")},
                "PATIENTREPORTITEMVALUE": {40: (30, "a"), 41: (31, "a")}}

    def change(self, table, row_id, content):
        after = self.rows()
        if content is None:
            del after[table][row_id]
        else:
            after[table][row_id] = content
        return watch.changes(self.rows(), after, self.OWNED)

    def test_own_rows_are_not_shown(self):
        self.assertEqual("none", watch.changes(self.rows(), self.rows(), self.OWNED))
        for table, row_id, content in (("BILL", 1, (None, "b")), ("PATIENTSAMPLE", 10, (1, "b")),
                                       ("PATIENTSAMPLECOMPONANT", 5, (10, "b")), ("PATIENTINVESTIGATION", 20, (None, "b")),
                                       ("PATIENTREPORT", 30, (20, "b")), ("PATIENTREPORT", 32, (20, "a")),
                                       ("PATIENTREPORTITEMVALUE", 40, (30, "b")), ("PATIENTREPORTITEMVALUE", 42, (30, "a"))):
            self.assertEqual("none", self.change(table, row_id, content), (table, row_id))

    def test_changed_new_and_deleted_rows_of_others(self):
        for table, row_id in (("BILL", 2), ("PATIENTSAMPLE", 11), ("PATIENTSAMPLECOMPONANT", 6),
                              ("PATIENTINVESTIGATION", 21), ("PATIENTREPORT", 31), ("PATIENTREPORTITEMVALUE", 41)):
            parent = self.rows()[table][row_id][0]
            self.assertEqual({table: {"changed": 1}}, self.change(table, row_id, (parent, "b")))
            self.assertEqual({table: {"deleted": 1}}, self.change(table, row_id, None))
            self.assertEqual({table: {"new": 1}}, self.change(table, 99, (parent, "a")))

    def test_report_with_no_investigation_and_row_that_moves(self):
        self.assertEqual({"PATIENTREPORT": {"new": 1}}, self.change("PATIENTREPORT", 99, (None, "a")))
        self.assertEqual({"PATIENTREPORT": {"changed": 1}}, self.change("PATIENTREPORT", 30, (21, "b")))


if __name__ == "__main__":
    unittest.main()
