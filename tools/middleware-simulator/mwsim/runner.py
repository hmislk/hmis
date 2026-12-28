"""Runs the cases one by one and builds the records that the baseline keeps."""

import secrets
from datetime import datetime, timezone

from . import SimError, cases as case_files, fixtures, state
from .client import Client
from .db import Database, quote
from .normalise import Clock, Normaliser
from .watch import Watch, changes

PROBE = "special-orders-no-test-for-analyzer"  # an order request that changes nothing


class Run:
    def __init__(self, config, report=print):
        self.config = config
        self.report = report
        self.samples, self.cases = case_files.load()
        self.database = Database(config)
        self.label = "MWSIM-%s-%s" % (datetime.now().strftime("%Y%m%d%H%M%S"), secrets.token_hex(3))

    def start(self):
        """All checks come before the first case. Rows are written only after the marker is found."""
        problems = case_files.coverage_problems(self.samples, self.cases)
        if problems:
            raise SimError("The case lists are not complete:\n  " + "\n  ".join(problems))
        self.database.check_marker()
        self.login = self._login()
        fixtures.check_reserved_numbers(self.database)
        self.unknown_sample = fixtures.absent_sample_number(self.database)
        self.setup = fixtures.create_setup(self.database, self.label)
        self.names = state.Names(self.setup, self.login)
        self._prove_same_database()
        self.watch = Watch(self.database)
        if self.watch.partly:
            self.report("NOTE: very large tables, so older rows are not checked for a wrong write: %s"
                        % ", ".join(self.watch.partly))
        self.rows = self.watch.read()

    def _login(self):
        rows = self.database.json_rows(
            "SELECT JSON_OBJECT('user', u.ID, 'department', u.DEPARTMENT_ID, 'institution', u.INSTITUTION_ID, "
            "'departmentName', d.NAME, 'institutionName', i.NAME) FROM %s u LEFT JOIN %s d ON d.ID = u.DEPARTMENT_ID "
            "LEFT JOIN %s i ON i.ID = u.INSTITUTION_ID WHERE u.RETIRED = 0 AND u.NAME = %s ORDER BY u.ID DESC LIMIT 1;"
            % (self.database.table("WEBUSER"), self.database.table("DEPARTMENT"), self.database.table("INSTITUTION"),
               quote(self.config.username.lower())))
        if not rows:
            raise SimError("The login user is not in the database.")
        if not rows[0]["departmentName"] or not rows[0]["institutionName"]:
            raise SimError("The login user needs a department and an institution.")
        return rows[0]

    def login_names(self):
        return {"loginDepartment": self.login["departmentName"], "loginInstitution": self.login["institutionName"]}

    def _prove_same_database(self):
        """Makes a patient with a random name, and looks for that name in an answer of the server."""
        name = "Probe " + secrets.token_hex(8)
        made = fixtures.create_bill(self.database, self.setup, self.label, {"sampleId": ["indiko"]}, name,
                                    first_sample_number=fixtures.first_sample_number(self.database))
        entry = self.samples[PROBE]
        values = case_files.step_values(self.config, self._numbers(made, ["indiko"]), datetime.now().astimezone())
        answer = Client(self.config.base_url).send(*case_files.build_request(entry, {}, values))
        if answer["status"] != 200 or name not in answer["body"]:
            raise SimError("The server at SIM_BASE_URL did not show a row that was just written to the database "
                           "(HTTP status %d). The server uses another database, or the login is wrong. Stopped."
                           % answer["status"])
        self.offset = Clock.learn(answer["body"], datetime.now(timezone.utc)).offset

    def _numbers(self, made, first_keys):
        machine = fixtures.machine_of(first_keys[0].partition("/")[0])
        numbers = {name: rows["sample"] for name, rows in made.items()}
        numbers.update({"unknownSampleId": self.unknown_sample,
                        "analyzerId": self.setup["machine:" + machine],
                        "departmentAnalyzerId": self.setup["departmentMachine:" + machine],
                        "departmentId": self.setup["department"]})
        return numbers

    def run_case(self, case, watch=None):
        """Gives the record of one case. watch gets each request and each raw answer (command send)."""
        polls = any("poll" in step.get("send", "") for step in case["steps"])
        if polls:
            fixtures.check_no_waiting_sample(self.database)
        if case["samples"].get("sampleId") is None:
            raise SimError("Case %s has no sampleId." % case["id"])
        waiting = bool(case.get("waitingForDimension"))
        if case.get("oneBill"):
            groups = [case["samples"]]
        else:
            groups = [{name: keys} for name, keys in case["samples"].items()]
        made = {}
        for group in groups:
            made.update(fixtures.create_bill(self.database, self.setup, self.label, group,
                                             waiting_for_dimension=waiting))
        numbers = self._numbers(made, case["samples"]["sampleId"])
        now = datetime.now().astimezone()
        client = Client(self.config.base_url)
        steps, last_state = [], None
        between = self._other_rows(made)  # something wrote after the last step of the case before
        try:
            for step in case["steps"]:
                if step.get("action") == "approveReports":
                    fixtures.approve_reports(self.database, made, self.login)
                    self.rows = self.watch.read()
                    record = {"action": "approveReports"}
                elif "send" in step:
                    values = case_files.step_values(self.config, numbers, now, step.get("minutesLater", 0))
                    entry = self.samples[step["send"]]
                    request = case_files.build_request(entry, step, values)
                    answer = client.send(*request)
                    if watch:
                        watch(request, answer)
                    clock = Clock(datetime.now(timezone.utc), self.offset)
                    normaliser = Normaliser(values, self.login_names(), clock)
                    record = {"send": step["send"], "address": "%s %s" % (entry["method"], entry["path"]),
                              "response": normaliser.response(answer, page=entry["path"].endswith(".xhtml"))}
                else:
                    raise SimError("Case %s has a step with no send and no known action." % case["id"])
                if between != "none":
                    record["rowsOfOthersBeforeTheStep"], between = between, "none"
                current = self._read_state(made, numbers)
                record["state"] = "same as after the step before" if current == last_state else current
                last_state = current
                if "send" in step:
                    record["rowsOfOthers"] = self._other_rows(made)
                steps.append(record)
        finally:
            if waiting:
                for rows in made.values():
                    fixtures.stop_waiting(self.database, rows)
                self.rows = self.watch.read()
        return {"case": case["id"], "origin": case["origin"], "steps": steps}

    def _other_rows(self, made):
        """The rows of others that were written since the last look."""
        before, self.rows = self.rows, self.watch.read()
        return changes(before, self.rows, {
            "bills": {rows["bill"] for rows in made.values()}, "samples": {rows["sample"] for rows in made.values()},
            "investigations": {i for rows in made.values() for i in rows["investigations"]}})

    def _read_state(self, made, numbers):
        normaliser = Normaliser(numbers)
        return {name: normaliser.state(state.read(self.database, self.names, rows)) for name, rows in made.items()}
