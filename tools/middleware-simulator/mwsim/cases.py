"""The cases: single samples (cases/index.json) and scenarios with more than one step (cases/scenarios.json)."""

import base64
import json
import os
import re
import uuid
from datetime import datetime, timedelta, timezone
from urllib.parse import quote_plus

from . import REPO_DIR, TOOL_DIR, SimError, fixtures

CASES_DIR = os.path.join(TOOL_DIR, "cases")
PLACEHOLDER = re.compile(r"\{\{(\w+)\}\}")
WRONG_PASSWORD = "wrong-password-of-the-simulator"
ANALYZER_ENUM = os.path.join(REPO_DIR, "src/main/java/com/divudi/core/data/lab/Analyzer.java")


def read_json(name):
    with open(os.path.join(CASES_DIR, name), encoding="utf-8") as handle:
        return json.load(handle)


def read_body(folder, name):
    # newline="" keeps each line end as it is in the file
    with open(os.path.join(CASES_DIR, folder, name), encoding="utf-8", newline="") as handle:
        return handle.read()


def load():
    """All cases, in a fixed order. A single sample is a scenario with one step."""
    samples = {entry["id"]: entry for entry in read_json("index.json")["cases"]}
    cases = []
    for entry in samples.values():
        cases.append({"id": entry["id"], "origin": entry["origin"], "program": entry["program"],
                      "expected": entry["expected"], "samples": entry["samples"], "steps": [{"send": entry["id"]}]})
    for entry in read_json("scenarios.json")["cases"]:
        origins = {samples[step["send"]]["origin"] for step in entry["steps"] if "send" in step}
        case = dict(entry)
        case.setdefault("origin", "real" if origins == {"real"} else "derived")
        case.setdefault("program", ", ".join(sorted({samples[s["send"]]["program"] for s in entry["steps"]
                                                     if "send" in s})))
        cases.append(case)
    ids = [case["id"] for case in cases]
    if len(ids) != len(set(ids)):
        raise SimError("Two cases have the same id.")
    for case in cases:
        for keys in case["samples"].values():
            for key in keys:
                if key.partition("/")[0] not in fixtures.CATALOGUE:
                    raise SimError("Case %s: no fixture %s." % (case["id"], key))
    return samples, cases


# --- one request ----------------------------------------------------------------------------

def _replace(text, changes, case_hint):
    for old, new in changes:
        if text.count(old) != 1:
            raise SimError("%s: the text to replace must occur one time: %s" % (case_hint, old))
        text = text.replace(old, new)
    return text


def fill(text, values):
    def one(match):
        if match.group(1) not in values:
            raise SimError("No value for the placeholder %s." % match.group(1))
        return str(values[match.group(1)])
    return PLACEHOLDER.sub(one, text)


def step_values(config, numbers, now, minutes_later=0):
    """The placeholder values of one step. numbers: sampleId, sampleId2, unknownSampleId, analyzerId, ..."""
    later = now + timedelta(minutes=minutes_later)
    colombo = timezone(timedelta(hours=5, minutes=30))
    basic = lambda password: base64.b64encode((config.username + ":" + password).encode()).decode()
    values = dict(numbers)
    values.update({
        "baseUrl": config.base_url, "username": config.username, "password": config.password,
        "wrongPassword": WRONG_PASSWORD, "basicAuth": basic(config.password), "wrongBasicAuth": basic(WRONG_PASSWORD),
        "usernameUrlEncoded": quote_plus(config.username), "passwordUrlEncoded": quote_plus(config.password),
        "analyzerIP": "192.0.2.1",  # an address for documentation, RFC 5737
        "resultDateTime": later.strftime("%Y%m%d%H%M%S"), "nowyyyyMMddHHmmss": later.strftime("%Y%m%d%H%M%S"),
        "issuedDate": later.astimezone(colombo).strftime("%Y-%m-%dT%H:%M:%S%z"),
        "dimensionDateTime12": later.strftime("%H%M%S%d%m%y"),
        "messageControlId": str(uuid.uuid4()), "queryTag": uuid.uuid4().hex})
    for name in ("sampleId", "unknownSampleId"):
        if name in numbers:
            values[name + "Padded15"] = str(numbers[name]).rjust(15)
    return values


def dimension_checksum(message):
    """Sum of all bytes after STX up to the last FS, last 2 hexadecimal digits."""
    return "%02X" % (sum(message[1:message.rindex(b"\x1c") + 1]) % 256)


def raw_message(entry, changes, values):
    text = _replace(read_body("raw", entry["raw"]), changes, entry["id"])
    if "{{dimensionChecksum}}" in text:
        unsigned = fill(text.replace("{{dimensionChecksum}}", "  "), values).encode("utf-8")
        values = dict(values, dimensionChecksum=dimension_checksum(unsigned))
    return fill(text, values).encode("utf-8")


def build_request(entry, step, values):
    """Gives method, path with query, headers and body bytes. The body is never written again as JSON."""
    values = dict(values)
    changes = [tuple(change) for change in step.get("replace", ())]
    if "raw" in entry:
        message = raw_message(entry, changes, values)
        changes = []
        values["base64OfRawMessage"] = base64.b64encode(message).decode()
        values["bytesOfRawMessage"] = "".join("%d+" % byte for byte in message)
        values["rawMessage"] = message
    path = entry["path"]
    if "query" in entry:
        path += "?" + fill(entry["query"], values)
    body = None
    if "body" in entry:
        body = fill(_replace(read_body("samples", entry["body"]), changes, entry["id"]), values).encode("utf-8")
    headers = {name: fill(text, values) for name, text in entry["headers"].items()}
    if entry["method"] == "POST":
        headers["User-Agent"] = "Java/11.0.2"
    return entry["method"], path, headers, body


# --- coverage --------------------------------------------------------------------------------

def server_analyzer_types():
    """The names of the enum in the source code, or None when the source is not there."""
    if not os.path.isfile(ANALYZER_ENUM):
        return None
    with open(ANALYZER_ENUM, encoding="utf-8") as handle:
        text = handle.read()
    text = re.sub(r"//[^\n]*|/\*.*?\*/", "", text[text.index("enum Analyzer"):], flags=re.S)
    return re.findall(r"(\w+)\s*\(\"", text.split(";", 1)[0])


def coverage_problems(samples, cases):
    """Compares the lists in cases/coverage.json with the cases. An empty list means: all is covered."""
    coverage = read_json("coverage.json")
    by_id = {case["id"]: case for case in cases}
    problems = []
    for group in ("analyzerTypes", "addresses", "requestFormats", "specialCases"):
        for name, entry in coverage[group].items():
            if not entry.get("cases") and not entry.get("note"):
                problems.append("%s: %s has no case and no note" % (group, name))
            for case_id in entry.get("cases", ()):
                if case_id not in by_id:
                    problems.append("%s: %s names a case that does not exist: %s" % (group, name, case_id))
                elif group == "addresses" and not any(
                        samples[step["send"]]["path"] == name for step in by_id[case_id]["steps"] if "send" in step):
                    problems.append("addresses: %s does not go to %s" % (case_id, name))
    # Each type must really be sent as analyzerName by one of its cases, or reach the server on another address.
    for name, entry in coverage["analyzerTypes"].items():
        sent = {analyzer_name(samples[case_id]) for case_id in entry.get("cases", ()) if case_id in samples}
        if entry.get("cases") and name not in sent:
            problems.append("analyzerTypes: no case of %s sends this analyzer name" % name)
    types = server_analyzer_types()
    if types is not None and set(types) != set(coverage["analyzerTypes"]):
        problems.append("analyzerTypes: the list is not the same as Analyzer.java: %s"
                        % ", ".join(sorted(set(types) ^ set(coverage["analyzerTypes"]))))
    listed = {case_id for entry in coverage["requestFormats"].values() for case_id in entry.get("cases", ())}
    real = {entry["id"] for entry in samples.values() if entry["origin"] == "real"
            and not entry["id"].startswith("special-")}
    for case_id in sorted(real - listed):
        problems.append("requestFormats: the real sample %s is in no format" % case_id)
    return problems


def analyzer_name(entry):
    if "body" not in entry or not entry["path"].startswith("/api/middleware/"):
        return None
    match = re.search(r'"analyzerName":"([^"]*)"', read_body("samples", entry["body"]))
    return match.group(1) if match else None
