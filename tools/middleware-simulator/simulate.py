#!/usr/bin/env python3
"""Middleware simulator. See README.md in this folder.

  simulate.py init --test-schema NAME   mark the test database (one time for each database)
  simulate.py list                      show the cases and check that nothing is missing
  simulate.py compare [CASE ...]        run the cases and compare them with the baseline
  simulate.py record --code-commit SHA  run the cases and write the baseline
  simulate.py send CASE                 run one case and show each request and answer
"""

import argparse
import glob
import json
import os
import re
import sys
import traceback

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from mwsim import TOOL_DIR, SimError, cases, compare, config  # noqa: E402
from mwsim.db import RECENT_DAYS, Database  # noqa: E402
from mwsim.runner import Run  # noqa: E402

BASELINE_DIR = os.path.join(TOOL_DIR, "baseline")
HEADER = "_baseline.json"
APPROVED = os.path.join(TOOL_DIR, "approved-changes.json")


def choose(all_cases, wanted):
    by_id = {case["id"]: case for case in all_cases}
    unknown = [name for name in wanted if name not in by_id]
    if unknown:
        raise SimError("No such case: %s" % ", ".join(unknown))
    return [by_id[name] for name in wanted] if wanted else all_cases


def baseline_files():
    return {os.path.basename(path)[:-5]: path for path in glob.glob(os.path.join(BASELINE_DIR, "*.json"))
            if os.path.basename(path) != HEADER}


def read(path):
    with open(path, encoding="utf-8") as handle:
        return json.load(handle)


def mark(database, typed, ask=input, no_question=False, allow_recent=False):
    """Shows which database this is, asks again, and writes the mark."""
    database.check_server()
    facts = database.facts()
    print("Database server: %(host)s, port %(port)s\nSchema:          %(schema)s\n"
          "Patients:        %(patients)d\nBills:           %(bills)d (newest that this tool did not make: %(newestBill)s)"
          % facts)
    if (facts["recentBills"] or facts["recentPatients"]) and not allow_recent:
        raise SimError("This database looks as if people use it: %d bills and %d patients of the last %d days are not from "
                       "this tool. No mark written. If you are sure that it is a test database, add --allow-recent-data."
                       % (facts["recentBills"], facts["recentPatients"], RECENT_DAYS))
    again = typed
    if not no_question:
        print("This tool writes patients, bills and results to this database, and they stay there.")
        try:
            again = ask("Is it a test database? Type the schema name again: ").strip()
        except EOFError:
            raise SimError("There is no terminal for the question. In a script, add --no-question.")
    database.write_marker(typed, again)


def command_init(args):
    mark(Database(config.load(args.config)), args.test_schema, input, args.no_question, args.allow_recent_data)
    print("The database is marked as a test database.")
    return 0


def command_list(args):
    samples, all_cases = cases.load()
    for case in all_cases:
        print("%-52s %-8s %s" % (case["id"], case["origin"], case.get("title") or case["program"]))
    singles = list(samples.values())
    print("\n%d cases: %d single requests (%d real, %d derived) and %d scenarios." % (
        len(all_cases), len(singles), sum(e["origin"] == "real" for e in singles),
        sum(e["origin"] == "derived" for e in singles), len(all_cases) - len(singles)))
    problems = cases.coverage_problems(samples, all_cases)
    print("\n".join(problems) if problems else "All analyzer types, addresses, formats and special cases are covered.")
    return 1 if problems else 0


def execute(args, wanted):
    settings = config.load(args.config)
    run = Run(settings)
    chosen = choose(run.cases, wanted)
    run.start()
    print("The server and the test database belong together. %d cases." % len(chosen))
    records = {}
    for number, case in enumerate(chosen, 1):
        print("[%d/%d] %s" % (number, len(chosen), case["id"]), flush=True)
        records[case["id"]] = run.run_case(case)
    return run, records


def check_no_secrets(run, records):
    """The baseline goes to a public repository."""
    names = run.config.secrets() + list(run.login_names().values())
    for case_id, record in records.items():
        text = json.dumps(record, ensure_ascii=False)
        for secret in names:
            if re.search(r"(?<!\w)%s(?!\w)" % re.escape(secret), text):
                raise SimError("Case %s has a setting or a name of this installation in its answer. "
                               "Nothing was written. Correct normalise.py." % case_id)


def command_record(args):
    if not re.match(r"^[0-9a-f]{40}$", args.code_commit):
        raise SimError("--code-commit needs the full commit (40 characters) of the code on the server.")
    if baseline_files() and not args.replace:
        raise SimError("A baseline exists. It is the proof for the old middleware, so do not write it again to hide a "
                       "difference. To approve a difference, use approved-changes.json. To replace it, add --replace.")
    run, records = execute(args, [])
    check_no_secrets(run, records)
    for path in baseline_files().values():
        os.remove(path)
    for case_id, record in records.items():
        compare.write(os.path.join(BASELINE_DIR, case_id + ".json"), record)
    compare.write(os.path.join(BASELINE_DIR, HEADER), {
        "codeCommit": args.code_commit, "cases": len(records),
        "requests": sum("send" in step for record in records.values() for step in record["steps"])})
    print("Baseline written: %d cases." % len(records))
    return 0


def command_compare(args):
    files = baseline_files()
    if not files:
        raise SimError("There is no baseline.")
    header = read(os.path.join(BASELINE_DIR, HEADER))
    entries = compare.load_approved(APPROVED)
    all_cases = cases.load()[1]
    without = [case["id"] for case in choose(all_cases, args.cases) if case["id"] not in files]
    orphans = sorted(set(files) - {case["id"] for case in all_cases})
    if without or orphans or header["cases"] != len(files):
        raise SimError("The baseline does not fit the cases. No baseline: %s. No case: %s. Files: %d, header: %d."
                       % (", ".join(without) or "-", ", ".join(orphans) or "-", len(files), header["cases"]))
    run, records = execute(args, args.cases)
    used, bad, good = set(), 0, 0
    for case_id, record in records.items():
        # The record goes through JSON, so that both sides have the same types.
        failed, approved = compare.compare_case(
            case_id, read(files[case_id]), json.loads(json.dumps(record)), entries, used)
        bad += bool(failed)
        good += len(approved)
        for title, found in (("DIFFERENT", failed), ("approved", approved)):
            for field, old, new in found:
                print("\n%s  %s\n  field:    %s\n  baseline: %s\n  now:      %s" % (
                    title, case_id, field, compare.show(old, new), compare.show(new, old)))
                for problem in compare.refused_patterns(entries, case_id, field, old, new):
                    print("  newPattern not used: it %s" % problem)
    print("\nBaseline of commit %s." % header["codeCommit"])
    for number, entry in enumerate(entries):
        if number not in used and entry["case"] in records:
            print("WARNING: approved change %d (%s, %s) was not used. Remove it if it is not needed."
                  % (number + 1, entry["case"], entry["field"]))
    print("%s: %d cases compared, %d different, %d approved differences."
          % ("FAILED" if bad else "PASSED", len(records), bad, good))
    return 1 if bad else 0


def command_send(args):
    def watch(request, answer):
        method, path, headers, body = request
        hide = lambda text: text.replace(run.config.password, "********")
        print("\n>>> %s %s" % (method, hide(path)))
        for name, text in headers.items():
            print("    %s: %s" % (name, "********" if name == "Authorization" else text))
        print(hide((body or b"").decode("utf-8", "backslashreplace")))
        print("\n<<< %d  %s\n%s" % (answer["status"], answer["contentType"], answer["body"]))

    run = Run(config.load(args.config))
    case = choose(run.cases, [args.case])[0]
    run.start()
    print("Expected: %s" % case["expected"])
    record = run.run_case(case, watch)
    print("\nRecord for the baseline:\n" + compare.dumps(record))
    return 0


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--config", help="settings file outside the repository (or SIM_CONFIG)")
    commands = parser.add_subparsers(dest="command", metavar="COMMAND")
    commands.required = True
    part = commands.add_parser("init", help="mark the test database")
    part.add_argument("--test-schema", required=True, help="type the schema name to confirm that it is a test database")
    part.add_argument("--no-question", action="store_true", help="for scripts: do not ask for the name again")
    part.add_argument("--allow-recent-data", action="store_true",
                      help="mark a test database that has bills or patients of the last %d days" % RECENT_DAYS)
    part.set_defaults(call=command_init)
    commands.add_parser("list", help="show the cases").set_defaults(call=command_list)
    part = commands.add_parser("compare", help="run and compare with the baseline")
    part.add_argument("cases", nargs="*")
    part.set_defaults(call=command_compare)
    part = commands.add_parser("record", help="run and write the baseline")
    part.add_argument("--code-commit", required=True, help="full commit of the code that runs on the server")
    part.add_argument("--replace", action="store_true", help="replace the baseline that exists")
    part.set_defaults(call=command_record)
    part = commands.add_parser("send", help="run one case and show it")
    part.add_argument("case")
    part.set_defaults(call=command_send)
    args = parser.parse_args(argv)
    try:
        return args.call(args)
    except SimError as problem:
        print("ERROR: %s" % problem, file=sys.stderr)
        return 2
    except Exception:  # exit code 1 means a difference, so an error of the program needs its own code
        traceback.print_exc()
        print("ERROR: The program has an error. This is not a result of the comparison.", file=sys.stderr)
        return 3


if __name__ == "__main__":
    sys.exit(main())
