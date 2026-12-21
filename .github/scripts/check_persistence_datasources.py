#!/usr/bin/env python3
"""
persistence.xml datasource check.

A committed persistence.xml must read its datasources from the environment:
hmisPU uses ${JDBC_DATASOURCE} and hmisAuditPU uses ${JDBC_AUDIT_DATASOURCE}.
Local JNDI names stay in the working tree only.
See developer_docs/deployment/persistence-verification.md.

Usage:
  check_persistence_datasources.py <persistence.xml>
      Check a file. Exit 1 on any problem (CI).
  check_persistence_datasources.py --pushed <rev> [--repo DIR] -- <rev-list excludes>
      Check the file as committed at <rev>. Exit 3 means the push must stop.
      Used by scripts/hooks/pre-push.

Used by .github/workflows/persistence_datasource_guard.yml,
scripts/hooks/pre-push and .claude/hooks/workflow-check.py.
Tests: .claude/hooks/test_workflow_check.py.
"""
import argparse
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

PATH = "src/main/resources/META-INF/persistence.xml"
REQUIRED = {"hmisPU": "${JDBC_DATASOURCE}", "hmisAuditPU": "${JDBC_AUDIT_DATASOURCE}"}
PLACEHOLDER = re.compile(r"^\$\{[A-Za-z0-9_.]+\}$")
SOURCE_TAGS = ("jta-data-source", "non-jta-data-source")
FOUND = 3


def local_name(tag):
    return tag.rsplit("}", 1)[-1]


def units(xml_text):
    """{unit name: [datasource values]}. Raises ET.ParseError."""
    root = ET.fromstring(xml_text.encode("utf-8"))
    out = {}
    for unit in root.iter():
        if local_name(unit.tag) == "persistence-unit":
            out[unit.get("name", "")] = [(c.text or "").strip() for c in unit
                                         if local_name(c.tag) in SOURCE_TAGS]
    return out


def literal_units(xml_text):
    """Names of the units whose datasource is a literal name, not a ${...} placeholder."""
    return sorted(name for name, values in units(xml_text).items()
                  if any(not PLACEHOLDER.match(v) for v in values))


def problems(xml_text):
    """All problems, as text. The literal values are not repeated."""
    try:
        found = units(xml_text)
    except ET.ParseError as e:
        return ["the file is not valid XML (%s)" % e]
    out = ["unit %s has a literal datasource name; use a ${...} placeholder" % n
           for n in literal_units(xml_text)]
    for name, wanted in sorted(REQUIRED.items()):
        if found.get(name) != [wanted]:
            out.append("unit %s must have exactly one datasource: %s" % (name, wanted))
    return out


def git(repo, *args):
    p = subprocess.run(["git"] + list(args), cwd=repo, capture_output=True, timeout=10)
    return p.stdout.decode("utf-8", "replace") if p.returncode == 0 else None


def committed(repo, rev):
    """persistence.xml at <rev> ('' means the index), or None."""
    return git(repo, "show", "%s:%s" % (rev, PATH))


def pushed_literals(repo, rev, excludes):
    """(literal unit names at <rev>, changed flag for the outgoing commits)."""
    text = committed(repo, rev)
    if text is None:
        return [], False
    bad = literal_units(text)
    if not bad:
        return [], False
    log = git(repo, "rev-list", "-n", "1", rev, "--not", *excludes, "--", PATH)
    return bad, bool(log and log.strip())


def main(argv=None):
    argv = list(sys.argv[1:] if argv is None else argv)
    excludes = []
    if "--" in argv:
        cut = argv.index("--")
        argv, excludes = argv[:cut], argv[cut + 1:]
    ap = argparse.ArgumentParser()
    ap.add_argument("file", nargs="?")
    ap.add_argument("--pushed")
    ap.add_argument("--repo", default=".")
    args = ap.parse_args(argv)
    if args.pushed:
        bad, changed = pushed_literals(args.repo, args.pushed, excludes or ["--remotes"])
        if bad and changed:
            print("persistence.xml: literal datasource name in unit(s): %s" % ", ".join(bad))
            return FOUND
        if bad:
            print("persistence.xml: WARNING: literal datasource name already on this branch: %s" % ", ".join(bad))
        return 0
    if not args.file:
        ap.error("give a file or --pushed <rev>")
    with open(args.file, encoding="utf-8") as f:
        found = problems(f.read())
    for p in found:
        print("::error file=%s::persistence.xml: %s. See "
              "developer_docs/deployment/persistence-verification.md." % (PATH, p))
    if not found:
        print("persistence.xml datasources use the environment placeholders.")
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())
