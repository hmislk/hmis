#!/usr/bin/env python3
"""PreToolUse and PostToolUse hook (Bash, PowerShell): checks around git push,
git commit and gh pr create in the HMIS repository.

Refuses:
  - git push that adds a literal datasource name to persistence.xml.
  - gh pr create to a *-prod, *-stg or *-migrated branch.

Warns about:
  - a literal datasource name in persistence.xml at commit or push.
  - local JNDI names to restore after git push.
  - a push to a branch whose PR is merged.
  - a possible duplicate PR for an issue.
  - deploy branch PR rules: head name and one open PR per branch.

This hook is a helper. CI is the enforcement point.
Tests: .claude/hooks/test_workflow_check.py.
Policy: developer_docs/rules/git.md.
"""
import importlib.util
import json
import os
import re
import shlex
import shutil
import subprocess
import sys
import time

sys.dont_write_bytecode = True

HERE = os.path.dirname(os.path.abspath(__file__))
RETIRED = re.compile(r".+-(?:prod|stg|migrated)$", re.I)
DEPLOY = re.compile(r".+-(?:production|staging)$", re.I)
LONG_LIVED = re.compile(r"^(?:master|development|staging|production|home-qa.*|.+-(?:production|staging|prod|stg))$", re.I)
STATE_CHANGING = {"commit", "checkout", "switch", "reset", "rebase", "merge", "cherry-pick", "revert",
                  "pull", "restore", "am", "stash", "branch"}
CD_WORDS = {"cd", "pushd", "set-location", "sl"}
DUPLICATE_FD = re.compile(r"\d?>&\d|&(?=>)")
CLOSES = re.compile(r"(?i)\b(?:close[sd]?|fix(?:es|ed)?|resolve[sd]?)\b:?[ \t]+(?:hmislk/hmis)?#(\d{1,6})\b")
HEAD_ISSUE = re.compile(r"(?:^|[-/])(\d{5,6})(?=[-/]|$)")
GH_BUDGET = 12.0  # seconds for all gh lookups; the hook limit is 20


def load(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


sg = load("session_guard", os.path.join(HERE, "session-guard.py"))
pc = load("persistence_check", os.path.join(HERE, "..", "..", ".github", "scripts",
                                            "check_persistence_datasources.py"))


class Refuse(Exception):
    pass


class Run:
    def __init__(self, cwd):
        self.cwd = cwd
        self.changed = False
        self.warnings = []
        self.started = time.monotonic()

    def warn(self, text):
        if text not in self.warnings:
            self.warnings.append(text)


def git(cwd, *args):
    try:
        out = pc.git(cwd, *args)
    except Exception:
        return None
    return out.strip() if out is not None else None


def same_folder(a, b):
    return os.path.normcase(os.path.realpath(a)) == os.path.normcase(os.path.realpath(b))


def is_hmis(cwd):
    """True for this project checkout and for other HMIS clones."""
    top = git(cwd, "rev-parse", "--show-toplevel")
    if not top:
        return False
    if same_folder(top, os.path.join(HERE, "..", "..")):
        return True
    try:
        with open(os.path.join(top, pc.PATH), encoding="utf-8") as f:
            return "hmisPU" in f.read()
    except OSError:
        return False


def current_branch(cwd):
    b = git(cwd, "rev-parse", "--abbrev-ref", "HEAD")
    return b if b and b != "HEAD" else None


def worktree_literals(cwd):
    """Literal datasource units in the working file."""
    top = git(cwd, "rev-parse", "--show-toplevel")
    if not top:
        return None
    try:
        with open(os.path.join(top, pc.PATH), encoding="utf-8") as f:
            return pc.literal_units(f.read())
    except Exception:
        return None


def gh_json(run, args):
    """Parsed JSON from a gh call."""
    left = GH_BUDGET - (time.monotonic() - run.started)
    if left <= 0.5 or run.cwd is None:
        return None
    raw = os.environ.get("HMIS_WORKFLOW_CHECK_GH", "gh")
    parts = shlex.split(raw, posix=(os.name != "nt"))
    parts = [p.strip("\"'") for p in parts]
    exe = shutil.which(parts[0]) if parts else None
    if exe is None:
        return None
    try:
        p = subprocess.run([exe] + parts[1:] + args, cwd=run.cwd, capture_output=True,
                           timeout=min(6.0, left))
        return json.loads(p.stdout.decode("utf-8", "replace")) if p.returncode == 0 else None
    except Exception:
        return None


# ---------------------------------------------------------------- reading the command

def commands(command, ps):
    """Token lists, one per simple command, in order."""
    command = re.sub(r"\\\r?\n", "", command)
    if ps:
        command = re.sub(r"`\r?\n", "", command)
    text = DUPLICATE_FD.sub("", sg.HEREDOC.sub(lambda m: m.group(1) + m.group(5), command))
    out = []
    for a, b in sg.split_simple(text):
        try:
            lex = shlex.shlex(text[a:b], posix=not ps, punctuation_chars=True)
            lex.whitespace_split = True
            lex.commenters = ""
            raw = list(lex)
        except ValueError:
            continue
        toks, skip = [], False
        for t in raw:
            if skip:
                skip = False
            elif t and set(t) <= set("<>"):
                skip = True  # a redirection and its target
                if toks and toks[-1].isdigit():
                    toks.pop()
            elif t and set(t) <= sg.PUNCT:
                continue
            elif ps and len(t) > 1 and t[0] == t[-1] and t[0] in "\"'":
                toks.append(t[1:-1])
            else:
                toks.append(t)
        while toks and toks[0] in ("{", "then", "do", "else"):
            toks = toks[1:]
        if toks:
            out.append(toks)
    return out


def follow_cd(run, toks):
    args = [t for t in toks[1:] if not t.startswith("-") and t.lower() != "/d"]
    if run.cwd is None:
        return
    if len(args) != 1 or sg.dyn(args[0].replace("~", "")):
        run.cwd = None
        return
    path = os.path.expanduser(args[0])
    drive = re.match(r"^/([A-Za-z])(/.*)?$", path)
    if os.name == "nt" and drive:
        path = drive.group(1) + ":" + (drive.group(2) or "/")
    path = os.path.normpath(os.path.join(run.cwd, path))
    run.cwd = path if os.path.isdir(path) else None


# ---------------------------------------------------------------- git

def push_targets(args, cwd):
    """[(source rev, destination branch)] for a push."""
    positional, i, tags_only = [], 0, False
    while i < len(args):
        a = args[i]
        if a in ("-n", "--dry-run", "-d", "--delete") or a.startswith("--repo"):
            return []
        if a in ("-o", "--push-option", "--receive-pack", "--exec"):
            i += 2
            continue
        if a == "--tags":
            tags_only = True
        if not a.startswith("-"):
            positional.append(a)
        i += 1
    specs = positional[1:]
    if not specs:
        if tags_only:
            return []
        specs = ["HEAD"]
    out = []
    for spec in specs:
        spec = spec.lstrip("+")
        if sg.dyn(spec) or spec == "tag" or "refs/tags/" in spec:
            continue
        src, sep, dst = spec.partition(":")
        if not src:
            continue
        dst = dst if sep else src
        if dst in ("HEAD", "@"):
            dst = current_branch(cwd)
        if dst:
            out.append((src, re.sub(r"^refs/heads/", "", dst)))
    return out


def check_push(run, args, cwd):
    if cwd is None or not is_hmis(cwd):
        return
    for src, dst in push_targets(args, cwd):
        bad, changed = pc.pushed_literals(cwd, src, ["--remotes"])
        if bad and changed and not run.changed:
            raise Refuse("workflow-check hook: this push puts a literal datasource name in persistence.xml. "
                         "Restore ${JDBC_DATASOURCE} and ${JDBC_AUDIT_DATASOURCE}, commit, then push. "
                         "See developer_docs/deployment/persistence-verification.md.")
        if bad:
            run.warn("persistence.xml at %s holds a literal datasource name. Check the file in the pushed "
                     "commits. See developer_docs/deployment/persistence-verification.md." % dst)
        if not LONG_LIVED.match(dst):
            check_merged_branch(run, dst)


def check_merged_branch(run, branch):
    prs = gh_json(run, ["pr", "list", "--head", branch, "--state", "all", "--limit", "20",
                        "--json", "number,state"])
    if not isinstance(prs, list):
        return
    merged = sorted(p["number"] for p in prs if p.get("state") == "MERGED")
    if merged and not any(p.get("state") == "OPEN" for p in prs):
        run.warn("PR #%d for branch %s is already MERGED. A push to this branch does not reach the base "
                 "branch. Put the new commits on a new branch from origin/development and open a new PR."
                 % (merged[-1], branch))


def check_commit(run, args, cwd):
    if cwd is None or not is_hmis(cwd):
        return
    everything = any(a == "--all" or re.match(r"^-[A-Za-z]*a", a) for a in args)
    if everything:
        names = git(cwd, "diff", "--name-only", "HEAD", "--", ":/" + pc.PATH)
        bad = worktree_literals(cwd)
    else:
        names = git(cwd, "diff", "--cached", "--name-only", "--", ":/" + pc.PATH)
        text = pc.committed(cwd, "") if names else None
        bad = pc.literal_units(text) if text else None
    if names and bad:
        run.warn("This commit includes persistence.xml with a literal datasource name. Do not commit the "
                 "local JNDI names. See developer_docs/deployment/persistence-verification.md.")


def check_add(run, args, cwd):
    if cwd is None or not is_hmis(cwd):
        return
    named = any(a.endswith("persistence.xml") for a in args)
    paths = [a for a in args if not a.startswith("-")]
    broad = "." in paths or (not paths and any(a in ("-u", "--update", "-A", "--all") for a in args))
    if broad and not git(cwd, "diff", "--name-only", "HEAD", "--", ":/" + pc.PATH):
        broad = False
    if (named or broad) and worktree_literals(cwd):
        run.warn("persistence.xml holds a literal datasource name. Do not stage the local JNDI names. "
                 "See developer_docs/deployment/persistence-verification.md.")


# ---------------------------------------------------------------- gh pr create

def pr_options(args):
    names = {"-B": "base", "--base": "base", "-H": "head", "--head": "head", "-t": "title",
             "--title": "title", "-b": "body", "--body": "body", "-F": "file", "--body-file": "file",
             "-R": "repo", "--repo": "repo"}
    out, i = {}, 0
    while i < len(args):
        a = args[i]
        if a in names and i + 1 < len(args):
            out[names[a]] = args[i + 1]
            i += 2
            continue
        if a.startswith("--") and "=" in a:
            key, value = a.split("=", 1)
            if key in names:
                out[names[key]] = value
        elif not a.startswith("--") and len(a) > 2 and a[:2] in names:
            out[names[a[:2]]] = a[3:] if a[2] == "=" else a[2:]
        i += 1
    return out


def issue_numbers(head, text):
    found = HEAD_ISSUE.findall(head or "")
    lead = re.match(r"^(\d{1,6})-", head or "")
    if lead:
        found.insert(0, lead.group(1))
    found += CLOSES.findall(text)
    return list(dict.fromkeys(found))[:3]


def mentions(pr, number):
    if re.search(r"(?:^|[-/])%s(?=[-/]|$)" % number, pr.get("headRefName") or ""):
        return True
    text = "%s\n%s" % (pr.get("title") or "", pr.get("body") or "")
    return number in CLOSES.findall(text)


def check_pr_create(run, args, raw):
    opts = pr_options(args)
    repo = opts.get("repo")
    if repo:
        if not repo.lower().endswith("hmislk/hmis"):
            return
    elif run.cwd is None or not is_hmis(run.cwd):
        return
    base = opts.get("base")
    base = None if base is None or sg.dyn(base) else base
    if base and RETIRED.match(base):
        raise Refuse("workflow-check hook: never target a *-prod, *-stg or *-migrated branch. Deploy "
                     "branches are <hospital>-production / <hospital>-staging. See developer_docs/rules/git.md.")
    head = opts.get("head")
    if head is None and run.cwd is not None:
        head = current_branch(run.cwd)
    head = None if head is None or sg.dyn(head) else head.split(":")[-1]
    repo_args = ["-R", repo] if repo else []
    if base and DEPLOY.match(base):
        if head and base.lower() == "rh-local-staging":
            if head != "development":
                run.warn("rh-local-staging accepts only development as the PR head (CI check-branch).")
        elif head and not (head.endswith("-hotfix") or head.startswith("home-qa")):
            run.warn("A branch that targets %s must end in -hotfix (CI check-branch)." % base)
        open_prs = gh_json(run, ["pr", "list", "--state", "open", "--base", base, "--json",
                                 "number,headRefName"] + repo_args)
        if isinstance(open_prs, list) and open_prs:
            run.warn("%s already has an open PR: #%d. Add the commits to its branch; keep one open PR per "
                     "deploy branch." % (base, open_prs[0]["number"]))
    text = "\n".join([opts.get("title") or "", opts.get("body") or "", raw])
    body_file = opts.get("file")
    if body_file and body_file != "-" and run.cwd is not None:
        try:
            with open(os.path.join(run.cwd, body_file), encoding="utf-8", errors="replace") as f:
                text += "\n" + f.read(200000)
        except OSError:
            pass
    for number in issue_numbers(head, text):
        prs = gh_json(run, ["pr", "list", "--search", number, "--state", "all", "--limit", "30", "--json",
                            "number,state,headRefName,baseRefName,title,body"] + repo_args)
        if not isinstance(prs, list):
            continue
        same = [p for p in prs if p.get("state") in ("OPEN", "MERGED") and mentions(p, number)
                and p.get("baseRefName") == (base or p.get("baseRefName"))]
        if same:
            listed = ", ".join("#%d (%s)" % (p["number"], p["state"]) for p in same[:5])
            run.warn("Issue #%s already has a PR to this base: %s. If one is open, add to its branch. If "
                     "one is merged, check that the work is still needed. Never open a second PR for the "
                     "same work." % (number, listed))


# ---------------------------------------------------------------- entry

def walk(run, command, ps, after):
    for toks in commands(command, ps):
        env, toks = sg.split_prefix(toks)
        if not toks:
            continue
        prog = re.sub(r"\.(?:exe|cmd|bat)$", "", os.path.basename(toks[0].replace("\\", "/")).lower())
        rest = toks[1:]
        if prog in CD_WORDS:
            follow_cd(run, toks)
            if re.search(r"\(\s*(?:cd|pushd)\b", command):
                run.cwd = None
        elif prog == "git":
            try:
                sub, args = sg.git_parts(rest)
            except sg.Deny:
                continue
            opts = sg.git_opts(toks)
            cwd = run.cwd
            if cwd is not None and opts["C"]:
                cwd = os.path.normpath(os.path.join(cwd, *opts["C"]))
                cwd = cwd if os.path.isdir(cwd) else None
            if opts["gitdir"]:
                cwd = None
            if after:
                if sub == "push" and cwd and is_hmis(cwd) and push_targets(args, cwd) \
                        and worktree_literals(cwd) == []:
                    run.warn("After a push, restore the local JNDI names in persistence.xml and leave the "
                             "file unstaged. See developer_docs/deployment/persistence-verification.md.")
            elif sub == "push":
                check_push(run, args, cwd)
            elif sub == "commit":
                check_commit(run, args, cwd)
            elif sub == "add":
                check_add(run, args, cwd)
            if sub in STATE_CHANGING:
                run.changed = True
        elif prog == "gh" and not after:
            for i in range(len(rest) - 1):
                if rest[i] == "pr" and rest[i + 1] in ("create", "new"):
                    check_pr_create(run, rest[:i] + rest[i + 2:], command)
                    break


def main():
    try:
        data = json.load(sys.stdin)
        tool = data.get("tool_name")
        command = (data.get("tool_input") or {}).get("command")
        if tool not in ("Bash", "PowerShell") or not isinstance(command, str):
            return 0
        if not re.search(r"\b(?:git|gh)(?:\.exe)?\b", command):
            return 0
        event = data.get("hook_event_name") or "PreToolUse"
        run = Run(data.get("cwd") or os.getcwd())
        walk(run, command, tool == "PowerShell", event == "PostToolUse")
    except Refuse as r:
        sys.stderr.write(str(r) + "\n")
        return 2
    except Exception:
        return 0
    if run.warnings:
        text = "workflow-check warning: " + " | ".join(run.warnings)
        print(json.dumps({"systemMessage": text,
                          "hookSpecificOutput": {"hookEventName": event, "additionalContext": text}}))
    return 0


if __name__ == "__main__":
    sys.exit(main())
