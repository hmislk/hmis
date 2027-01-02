"""Profiles: one JSON file for each analyzer. This module reads a profile, checks it and builds its messages.

README.md, section "Add a profile", explains the parts of the file.
"""

import glob
import itertools
import json
import os
import re
from datetime import datetime, timedelta

from . import SimError, TOOL_DIR, astm, form, hl7, hl7_link
from .records import PATH

FOLDER = os.path.join(TOOL_DIR, "profiles")

# Each profile has these cases. A case that the format cannot carry has "notPossible" with the reason.
NEEDED_CASES = ("normal", "resend", "repeat", "unknown-sample", "control", "calibrator", "text-result",
                "order-request", "error")
# "accepted" for a request for orders means: the orders of this sample arrived.
OUTCOMES = {"accepted", "refused", "no-answer", "not-readable", "sent", "other-message", "incomplete",
            "wrong-answer", "wrong-sample", "no-orders", "damage-missed"}
SAMPLE_CASES = ("control", "calibrator")  # these have a name in place of a sample number

KEYS = {
    "profile": ({"analyzerType", "title", "protocol", "specification", "connection", "fields", "tests", "messages",
                 "orderAnswer", "peer", "cases"}, {"astm", "hl7", "form", "defaults", "testList", "notes", "notVerified"}),
    "specification": ({"middleware", "source", "why"}, set()),
    "connection": ({"role", "port", "session", "encoding"}, set()),
    "astm": ({"recordsPerFrame"}, {"frameText", "replySeconds", "frameSeconds", "contentionSeconds", "busySeconds",
                                   "tries", "orderAnswerSeconds", "link"}),
    "hl7": ({"answer"}, {"answerSeconds", "maxMessageBytes"}),
    "form": (set(), {"answerSeconds"}),
    "case": ({"title", "steps"}, {"expect", "knownDefects", "note"}),
    "knownDefect": ({"outcome", "middleware"}, {"when"}),
    "step": (set(), {"message", "sample", "sampleText", "results", "values", "minutesLater", "damage", "again"}),
}
MARK = re.compile(r"\{\{(\w+)\}\}")


def check_keys(kind, part, where):
    needed, optional = KEYS[kind]
    if not isinstance(part, dict):
        raise SimError("%s must be an object." % where)
    missing, unknown = needed - set(part), set(part) - needed - optional
    if missing or unknown:
        raise SimError("%s: missing keys: %s. Unknown keys: %s." % (
            where, ", ".join(sorted(missing)) or "-", ", ".join(sorted(unknown)) or "-"))


def fill(template, values, escape):
    def value(found):
        if found.group(1) not in values:
            raise SimError("No value for {{%s}} in: %s" % (found.group(1), template))
        return escape(str(values[found.group(1)]))
    return MARK.sub(value, template)


class Outgoing:
    """One message, ready to send."""

    def __init__(self, records, control_id, sample, query, damage=None):
        self.records, self.control_id, self.sample, self.query, self.damage = (
            records, control_id, sample, query, damage)


class Values:
    """The sample numbers, the time and the message numbers of one run."""

    counter = itertools.count(1)

    def __init__(self, sample="990000001", unknown="999999999", now=None):
        """now: a fixed time for tests."""
        self.sample, self.unknown, self.now, self.last = sample, unknown, now, None

    def time(self):
        """The time of the next message. Each message has its own second."""
        now = (self.now or datetime.now()).replace(microsecond=0)
        self.last = max(now, self.last + timedelta(seconds=1)) if self.last else now
        return self.last

    def control_id(self, now):
        return "%s%04d" % (now.strftime("%Y%m%d%H%M%S"), next(self.counter) % 10000)


class Profile:

    def __init__(self, name, data):
        self.name, self.data = name, data
        check_keys("profile", data, "Profile %s" % name)
        self.protocol = data["protocol"]
        if self.protocol not in ("astm", "hl7", "form") or self.protocol not in data:
            raise SimError("Profile %s: the protocol must be astm, hl7 or form, with a part of the same name." % name)
        for part in ("specification", "connection", self.protocol):
            check_keys(part, data[part], "Profile %s, %s" % (name, part))
        self.connection, self.options = data["connection"], data[self.protocol]
        self.codec = {"astm": astm, "hl7": hl7, "form": form}[self.protocol]
        self.cases, self.tests = data["cases"], {test["code"]: test for test in data["tests"]}
        self.check()

    # ---- check ----

    def check(self):
        where = "Profile %s" % self.name
        choices = [(self.connection["role"], ("client", "server")), (self.connection["session"], ("keep", "message"))]
        if self.protocol == "astm":
            choices.append((self.options.get("link", "handshake"), ("handshake", "stream")))
        if self.protocol != "form":
            choices.append((self.options["recordsPerFrame"], ("one", "all")) if self.protocol == "astm"
                           else (self.options["answer"], hl7_link.MODES))
        for value, allowed in choices:
            if value not in allowed:
                raise SimError("%s: %r must be one of: %s." % (where, value, ", ".join(allowed)))
        size = self.options.get("frameText", 1)
        if type(size) is not int or size < 1:
            raise SimError("%s: frameText must be a whole number, 1 or more, not %r." % (where, size))
        needed = {"astm": {"orders", "noOrders"}, "hl7": {"orders", "noOrders", "answer", "refusal"},
                  "form": set()}[self.protocol]
        if self.options.get("answer") == "ack-bytes":
            needed = set()  # the peer answers with ACK bytes, not with messages
        if self.protocol == "form":  # a web form has no orders: only the places of the results
            if set(self.data["fields"]) != {"results"} or self.data["orderAnswer"] or self.data["peer"]:
                raise SimError("%s: a form profile needs \"fields\" with results only, and empty \"orderAnswer\" "
                               "and \"peer\"." % where)
            form.check_places(self.data["fields"]["results"])
            places = {}
        elif set(self.data["fields"]) != {"results", "orders", "query"} or set(self.data["peer"]) != needed:
            raise SimError("%s: \"fields\" needs results, orders and query. \"peer\" needs %s."
                           % (where, ", ".join(sorted(needed))))
        if self.protocol != "form":
            places = dict(self.data["fields"], orderAnswer=dict.fromkeys(self.data["orderAnswer"]))
        for kind, paths in places.items():
            for path in (paths if kind == "orderAnswer" else paths.values()):
                if not PATH.match(path):
                    raise SimError("%s, %s: %r is not a place such as O-3.1." % (where, kind, path))
        missing = [case for case in NEEDED_CASES if case not in self.cases]
        if missing:
            raise SimError("%s has no case: %s. When the format cannot carry it, write notPossible with the reason."
                           % (where, ", ".join(missing)))
        for case_id, case in self.cases.items():
            if "notPossible" in case:
                if not case["notPossible"] or set(case) != {"notPossible"}:
                    raise SimError("%s, case %s: write only the reason in notPossible." % (where, case_id))
                continue
            check_keys("case", case, "%s, case %s" % (where, case_id))
            if not set(self.expected(case_id)) <= OUTCOMES:
                raise SimError("%s, case %s: unknown outcome in expect." % (where, case_id))
            self.check_defects(case_id, "%s, case %s" % (where, case_id))
            if not isinstance(case["steps"], list) or not case["steps"]:
                raise SimError("%s, case %s: steps needs one step or more. When the format cannot carry the case, "
                               "write notPossible with the reason." % (where, case_id))
            for step in case["steps"]:
                check_keys("step", step, "%s, case %s, step" % (where, case_id))
                self.check_sample(case_id, step, "%s, case %s" % (where, case_id))
                if self.options.get("answer") == "ack-bytes" and step.get("message") == "query":
                    raise SimError("%s, case %s: a profile with the answer mode ack-bytes cannot ask for orders. "
                                   "Write notPossible with the reason." % (where, case_id))
            self.build(case_id, Values())
        for kind in self.data["peer"]:
            self.build_peer(kind, "1", "1", Values())

    def check_defects(self, case_id, where):
        for defect in self.cases[case_id].get("knownDefects", []):
            check_keys("knownDefect", defect, "%s, knownDefects" % where)
            self.check_middleware(defect["middleware"])
            if defect["outcome"] not in OUTCOMES - set(self.expected(case_id)):
                raise SimError("%s: a known defect needs an outcome that is not expected." % where)
            if not all(PATH.match(path) for path in defect.get("when", {})):
                raise SimError("%s: \"when\" needs places such as O-3.1." % where)

    def check_middleware(self, name):
        programs = self.data["specification"]["middleware"]
        if name not in programs:
            raise SimError("Profile %s is not made from the middleware %r. It is made from: %s."
                           % (self.name, name, ", ".join(programs)))

    def check_sample(self, case_id, step, where):
        """A control or calibrator name must never look like the number of a sample."""
        text = step.get("sampleText")
        if text is not None and (not text or re.search(r"\d", text)):
            raise SimError("%s: the name %r in sampleText must be a name with no digits." % (where, text))
        if "again" in step and step != {"again": True}:
            raise SimError("%s: \"again\" stands alone and must be true." % where)
        if case_id in SAMPLE_CASES and text is None and "again" not in step:
            raise SimError("%s: write the name of the specimen in sampleText." % where)
        for values in [step.get("values", {}), self.data.get("defaults", {})] + step.get("results", []) + \
                self.data["tests"]:
            if "sampleId" in values:
                raise SimError("%s: only sample or sampleText can set the sample number." % where)

    # ---- read ----

    def possible(self, case_id):
        if case_id not in self.cases:
            raise SimError("Profile %s has no case %s. It has: %s." % (self.name, case_id, ", ".join(self.cases)))
        return "notPossible" not in self.cases[case_id]

    def expected(self, case_id):
        return self.cases[case_id].get("expect", ["accepted"])

    def known_defect(self, case_id, outcome, answer):
        """The defect that fits exactly. "when" has the values that the answer must have at some places."""
        for defect in self.cases[case_id].get("knownDefects", []):
            when = defect.get("when", {})
            if defect["outcome"] == outcome and (not when or answer and all(
                    answer.get(path) == value for path, value in when.items())):
                return defect
        return None

    def judge_orders(self, answer, orders, sample):
        """The outcome for the answer to a request for orders, and the problem."""
        if self.protocol == "astm" and answer.records[-1].name != "L":
            return "wrong-answer", "The order message has no L record at its end."
        for path, allowed in self.data["orderAnswer"].items():
            if answer.get(path) not in allowed:
                return "wrong-answer", "%s is %r. It must be one of: %s." % (
                    path, answer.get(path), ", ".join(repr(value) for value in allowed))
        others = sorted({row["sampleId"] for row in orders} - {sample})
        if others:
            return "wrong-sample", "Orders arrived for another sample: %s." % ", ".join(map(repr, others))
        return ("accepted", None) if orders else ("no-orders", None)

    def read(self, kind, message):
        """The values of a message at the places of "fields". One row for each result, or for each ordered test."""
        if self.protocol == "form":
            return form.read_results(self.data["fields"]["results"], message)
        paths, rows, sample = self.data["fields"][kind], [], ""
        main = "value" if kind == "results" else "code"
        for record in message.records:
            found = message.read(record, paths["sampleId"])
            sample = found[0] if found else sample
            for index, value in enumerate(message.read(record, paths[main])):
                row = {name: (message.read(record, path) or [""])[0] for name, path in paths.items()}
                row.update({main: value, "sampleId": sample})
                if value or kind == "results":
                    rows.append(row)
        return rows

    # ---- build ----

    def render(self, layout, values, results):
        """layout: record texts, and {"each": [record texts]} for the records of each result.

        <<tests>> is the place for all test codes, for a format that has them in one field.
        """
        marks = self.codec.delimiters(layout[0])

        def escape(text):
            return self.codec.escape(text, marks)

        for result in results:
            if result.get("test") not in self.tests:
                raise SimError("Profile %s has no test %r." % (self.name, result.get("test")))
        rule = self.data.get("testList", {"item": "", "join": ""})
        tests = rule["join"].join(fill(rule["item"], {"code": result["test"]}, escape) for result in results)
        records = []
        for item in layout:
            if isinstance(item, str):
                records.append(fill(item, values, escape).replace("<<tests>>", tests))
                continue
            for number, result in enumerate(results, 1):
                mix = dict(values, **self.tests[result["test"]])
                mix.update(result, n=number)
                records += [fill(text, mix, escape) for text in item["each"]]
        return records

    def common(self, run, sample, minutes=0):
        now = run.time() + timedelta(minutes=minutes)
        return dict(self.data.get("defaults", {}), sampleId=sample, now=now.strftime("%Y%m%d%H%M%S"),
                    millis=int(now.timestamp() * 1000), controlId=run.control_id(now))

    def build(self, case_id, run):
        """The messages of a case, in the order of its steps."""
        if not self.possible(case_id):
            raise SimError("%s cannot send this case. %s" % (self.name, self.cases[case_id]["notPossible"]))
        messages = []
        for step in self.cases[case_id]["steps"]:
            if step.get("again"):
                if not messages or set(step) != {"again"}:
                    raise SimError("Case %s: \"again\" stands alone and needs a message before it." % case_id)
                messages.append(messages[-1])
                continue
            name = step.get("message")
            if name not in self.data["messages"]:
                raise SimError("Case %s: there is no message layout %r." % (case_id, name))
            sample = step.get("sampleText") or {"known": run.sample, "unknown": run.unknown}.get(
                step.get("sample", "known"))
            if sample is None:
                raise SimError("Case %s: sample must be known or unknown." % case_id)
            results = step.get("results") or [{"test": code} for code in self.tests]
            values = self.common(run, sample, step.get("minutesLater", 0))
            values.update(step.get("values", {}))
            messages.append(Outgoing(self.render(self.data["messages"][name], values, results), values["controlId"],
                                     sample, name == "query", step.get("damage")))
        return messages

    def build_peer(self, kind, sample, answered, run):
        """An answer of the test peer. answered: the control id of the message that it answers."""
        results = [{"test": code} for code in self.tests]
        values = dict(self.common(run, sample), answeredId=answered)
        return self.render(self.data["peer"][kind], values, results)


def names():
    return sorted(os.path.basename(path)[:-5] for path in glob.glob(os.path.join(FOLDER, "*.json")))


def load(name):
    if name not in names():
        raise SimError("There is no profile %r. The profiles are: %s." % (name, ", ".join(names())))
    try:
        from . import makers  # the maker protocols have their own profile classes
        with open(os.path.join(FOLDER, name + ".json"), encoding="utf-8") as handle:
            data = json.load(handle)
        return makers.profile_class(data)(name, data)
    except ValueError as problem:
        raise SimError("Profile %s is not correct JSON: %s" % (name, problem))
