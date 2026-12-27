#!/usr/bin/env python3
"""Tests for workflow-check.py, check_persistence_datasources.py, the persistence part
of scripts/hooks/pre-push and the retired-branch rule in branch_merge_validation.yml.
Run: python3 .claude/hooks/test_workflow_check.py
gh is replaced by a Python stub; git uses throwaway repositories. No network is used.
"""
import importlib.util
import json
import os
import shutil
import subprocess
import sys
import tempfile
import textwrap
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
HOOK = os.path.join(HERE, "workflow-check.py")
CHECK = os.path.join(ROOT, ".github", "scripts", "check_persistence_datasources.py")
TMP = tempfile.mkdtemp(prefix="workflow-check-test-")
PU = "src/main/resources/META-INF/persistence.xml"
MAIN = "${JDBC_DATASOURCE}"
AUDIT = "${JDBC_AUDIT_DATASOURCE}"
LOCAL = "jdbc/exampleLocal"
sys.dont_write_bytecode = True


def is_git_checkout():
    p = subprocess.run(["git", "rev-parse", "--show-toplevel"], cwd=ROOT, capture_output=True, text=True)
    return p.returncode == 0 and os.path.normcase(os.path.realpath(p.stdout.strip())) == \
        os.path.normcase(os.path.realpath(ROOT))


needs_checkout = unittest.skipUnless(is_git_checkout(), "needs a git checkout of the project, not an export")


def load_hook():
    spec = importlib.util.spec_from_file_location("workflow_check", HOOK)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module

FAKE = os.path.join(TMP, "fake_gh.py")
with open(FAKE, "w") as f:
    f.write("""import json, os, sys
args = sys.argv[1:]
with open(os.environ["GH_LOG"], "a") as log:
    log.write(" ".join(args) + "\\n")
key = "GH_HEAD" if "--head" in args else "GH_SEARCH" if "--search" in args else "GH_BASE"
print(os.environ.get(key, "[]"))
""")


def xml(main=MAIN, audit=AUDIT, comment=""):
    unit = ('<persistence-unit name="%s" transaction-type="JTA">'
            "<jta-data-source>%s</jta-data-source></persistence-unit>")
    return ('<?xml version="1.0" encoding="UTF-8"?>\n'
            '<persistence version="2.2" xmlns="http://xmlns.jcp.org/xml/ns/persistence">\n'
            "%s%s\n%s\n</persistence>\n") % (comment, unit % ("hmisPU", main), unit % ("hmisAuditPU", audit))


def git(repo, *args):
    p = subprocess.run(["git"] + list(args), cwd=repo, capture_output=True, text=True)
    assert p.returncode == 0, "git %s: %s" % (args, p.stderr)
    return p.stdout.strip()


def write(repo, text, name=PU):
    path = os.path.join(repo, name)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", newline="\n") as f:
        f.write(text)


def make_repo(branch="12345-feature"):
    """A clone-like repo: development is on the 'remote', <branch> is checked out."""
    base = tempfile.mkdtemp(dir=TMP)
    remote, repo = os.path.join(base, "remote.git"), os.path.join(base, "work")
    os.makedirs(remote)
    os.makedirs(repo)
    git(remote, "init", "-q", "--bare")
    git(repo, "init", "-q")
    for k, v in (("user.name", "t"), ("user.email", "t@example.invalid"), ("core.autocrlf", "false"),
                 ("commit.gpgsign", "false")):
        git(repo, "config", k, v)
    git(repo, "checkout", "-q", "-b", "development")
    write(repo, xml())
    git(repo, "add", PU)
    git(repo, "commit", "-q", "-m", "base")
    git(repo, "remote", "add", "origin", remote)
    git(repo, "push", "-q", "origin", "development")
    git(repo, "checkout", "-q", "-b", branch)
    return repo


def commit_literal(repo):
    write(repo, xml(main=LOCAL))
    git(repo, "add", PU)
    git(repo, "commit", "-q", "-m", "local names")


def run(cmd, repo, tool="Bash", event="PreToolUse", **env_extra):
    env = dict(os.environ)
    for k in ("GH_HEAD", "GH_SEARCH", "GH_BASE"):
        env.pop(k, None)
    env.update({"HMIS_WORKFLOW_CHECK_GH": '"%s" "%s"' % (sys.executable, FAKE),
                "GH_LOG": os.path.join(TMP, "gh.log")})
    env.update(env_extra)
    p = subprocess.run([sys.executable, HOOK], capture_output=True, text=True, env=env, timeout=40,
                       input=json.dumps({"tool_name": tool, "hook_event_name": event,
                                         "tool_input": {"command": cmd}, "cwd": repo}))
    return p.returncode, p.stdout, p.stderr


def prs(*items):
    return json.dumps([dict({"headRefName": "x", "baseRefName": "development", "title": "", "body": ""}, **i)
                       for i in items])


class Base(unittest.TestCase):
    def refused(self, cmd, repo, **kw):
        rc, out, err = run(cmd, repo, **kw)
        self.assertEqual(rc, 2, "should refuse: %s (%s %s)" % (cmd, out, err))
        self.assertNotIn(LOCAL, err)
        return err

    def warned(self, cmd, repo, word, **kw):
        rc, out, err = run(cmd, repo, **kw)
        self.assertEqual(rc, 0, "should not refuse: %s (%s)" % (cmd, err))
        self.assertTrue(out.strip(), "should warn: %s" % cmd)
        data = json.loads(out)
        text = data["hookSpecificOutput"]["additionalContext"]
        self.assertIn(word, text)
        self.assertNotIn("permissionDecision", data["hookSpecificOutput"])
        self.assertNotIn(LOCAL, text)
        return text

    def quiet(self, cmd, repo, **kw):
        rc, out, err = run(cmd, repo, **kw)
        self.assertEqual((rc, out.strip()), (0, ""), "should be quiet: %s (%s %s)" % (cmd, out, err))


class CheckerTests(unittest.TestCase):
    def check(self, text):
        path = os.path.join(TMP, "p.xml")
        with open(path, "w", encoding="utf-8") as f:
            f.write(text)
        return subprocess.run([sys.executable, CHECK, path], capture_output=True, text=True)

    def test_placeholders_pass(self):
        self.assertEqual(self.check(xml()).returncode, 0)

    def test_literal_fails_without_repeating_the_value(self):
        for text in (xml(main=LOCAL), xml(audit=LOCAL)):
            p = self.check(text)
            self.assertEqual(p.returncode, 1)
            self.assertNotIn(LOCAL, p.stdout)

    def test_placeholder_in_a_comment_does_not_count(self):
        comment = "<!-- <jta-data-source>%s</jta-data-source> -->" % MAIN
        self.assertEqual(self.check(xml(main=LOCAL, comment=comment)).returncode, 1)

    def test_swapped_or_missing_units_fail(self):
        self.assertEqual(self.check(xml(main=AUDIT, audit=MAIN)).returncode, 1)
        self.assertEqual(self.check("<persistence/>").returncode, 1)
        self.assertEqual(self.check("<persistence").returncode, 1)

    @needs_checkout
    def test_committed_repository_file_passes(self):
        p = subprocess.run(["git", "show", "HEAD:" + PU], cwd=ROOT, capture_output=True, text=True,
                           encoding="utf-8")
        self.assertEqual(self.check(p.stdout).returncode, 0, "committed persistence.xml")


class PushTests(Base):
    def test_new_literal_in_outgoing_commits_is_refused(self):
        repo = make_repo()
        commit_literal(repo)
        for c in ("git push", "git push -u origin 12345-feature", "git push origin HEAD:other",
                  "git status && git push 2>&1 | tail -5", "git add x.txt; git push"):
            self.refused(c, repo)

    def test_powershell_and_other_directory(self):
        repo = make_repo()
        commit_literal(repo)
        self.refused("git push origin 12345-feature", repo, tool="PowerShell")
        self.refused('git -C "%s" push' % repo.replace("\\", "/"), TMP)
        self.refused('cd "%s" && git push' % repo.replace("\\", "/"), TMP)

    def test_clean_branch_is_quiet(self):
        repo = make_repo()
        write(repo, xml(main=LOCAL))  # local names in the working tree only
        write(repo, "x", "a.txt")
        git(repo, "add", "a.txt")
        git(repo, "commit", "-q", "-m", "a")
        self.quiet("git push origin 12345-feature", repo)

    def test_branch_removal_is_quiet(self):
        self.quiet("git push origin --delete old-branch", make_repo())

    def test_push_check_messages(self):
        hook = load_hook()
        repo = make_repo()
        commit_literal(repo)
        state = hook.Run(repo)
        state.changed = True
        hook.check_push(state, ["origin", "HEAD:development"], repo)
        self.assertIn("literal datasource", state.warnings[0])
        git(repo, "push", "-q", "origin", "12345-feature")
        state = hook.Run(repo)
        hook.check_push(state, ["origin", "HEAD:development"], repo)
        self.assertIn("literal datasource", state.warnings[0])

    @needs_checkout
    def test_project_checkout_is_in_scope(self):
        self.assertTrue(load_hook().is_hmis(ROOT))

    def test_repository_without_the_file_is_quiet(self):
        repo = tempfile.mkdtemp(dir=TMP)
        git(repo, "init", "-q")
        self.quiet("git push", repo)

    def test_merged_pr_branch_warns(self):
        repo = make_repo()
        self.warned("git push origin 12345-feature", repo, "already MERGED",
                    GH_HEAD=prs({"number": 7, "state": "MERGED"}))
        self.quiet("git push origin 12345-feature", repo,
                   GH_HEAD=prs({"number": 7, "state": "MERGED"}, {"number": 9, "state": "OPEN"}))
        self.quiet("git push origin 12345-feature", repo, GH_HEAD=prs({"number": 7, "state": "CLOSED"}))
        self.quiet("git push origin development", repo, GH_HEAD=prs({"number": 7, "state": "MERGED"}))


class CommitTests(Base):
    def test_staged_literal_warns(self):
        repo = make_repo()
        write(repo, xml(main=LOCAL))
        self.quiet("git commit -m x", repo)
        self.warned("git commit -am x", repo, "literal datasource")
        self.warned("git add %s && git commit -m x" % PU, repo, "literal datasource")
        git(repo, "add", PU)
        self.warned("git commit -m x", repo, "literal datasource")

    def test_add_of_a_changed_file_warns(self):
        repo = make_repo()
        self.quiet("git add -u", repo)
        write(repo, xml(main=LOCAL))
        for c in ("git add -u", "git add --update", "git add -A", "git add ."):
            self.warned(c, repo, "literal datasource")


class AfterPushTests(Base):
    def test_reminder_when_placeholders_remain(self):
        repo = make_repo()
        self.warned("git push origin 12345-feature", repo, "restore the local JNDI", event="PostToolUse")
        write(repo, xml(main=LOCAL, audit=LOCAL))
        self.quiet("git push origin 12345-feature", repo, event="PostToolUse")

    def test_other_commands_have_no_reminder(self):
        self.quiet("git status", make_repo(), event="PostToolUse")


class CreateTests(Base):
    def test_retired_targets_are_refused(self):
        repo = make_repo()
        for base in ("x-prod", "x-stg", "x-prod-migrated"):
            for c in ("gh pr create --base %s --title t" % base, "gh pr create -B %s" % base,
                      "gh pr create --base=%s" % base, "gh pr new --base %s" % base,
                      "gh pr create -B%s" % base, "gh pr create -B=%s" % base):
                self.refused(c, repo)
        self.refused("gh pr create -R hmislk/hmis --base x-prod", TMP)

    def test_names_that_only_look_similar_pass(self):
        repo = make_repo()
        for c in ("gh pr create --base development --title t", "gh pr list --base x-prod"):
            self.quiet(c, repo)

    def test_duplicate_by_branch_number(self):
        repo = make_repo()
        found = prs({"number": 7, "state": "MERGED", "headRefName": "12345-first"})
        self.warned("gh pr create --base development --title t", repo, "#7 (MERGED)", GH_SEARCH=found)

    def test_duplicate_by_closing_keyword_in_body_file_and_heredoc(self):
        repo = make_repo("feature")
        found = prs({"number": 8, "state": "OPEN", "body": "Closes #555"})
        write(repo, "Closes #555\n", "body.md")
        self.warned("gh pr create --base development --title t --body-file body.md", repo, "#8 (OPEN)",
                    GH_SEARCH=found)
        self.warned("gh pr create --base development --title t --body \"$(cat <<'EOF'\nCloses #555\nEOF\n)\"",
                    repo, "#8 (OPEN)", GH_SEARCH=found)

    def test_unrelated_results_are_quiet(self):
        repo = make_repo()
        for item in ({"number": 7, "state": "CLOSED", "headRefName": "12345-first"},
                     {"number": 7, "state": "OPEN", "body": "mentions #12345 only"},
                     {"number": 7, "state": "OPEN", "headRefName": "123456-other"},
                     {"number": 7, "state": "OPEN", "headRefName": "12345-x", "baseRefName": "x-production"}):
            self.quiet("gh pr create --base development --title t", repo, GH_SEARCH=prs(item))

    def test_deploy_target_head_name_and_open_pr(self):
        repo = make_repo()
        self.warned("gh pr create --base x-production --head fix", repo, "-hotfix")
        self.quiet("gh pr create --base x-production --head fix-hotfix", repo)
        self.quiet("gh pr create --base x-staging --head home-qa1", repo)
        self.quiet("gh pr create --base rh-local-staging --head development", repo)
        self.warned("gh pr create --base rh-local-staging --head a-hotfix", repo, "only development")
        self.warned("gh pr create --base x-production --head fix-hotfix", repo, "already has an open PR",
                    GH_BASE=json.dumps([{"number": 3, "headRefName": "other-hotfix"}]))


class SettingsTests(unittest.TestCase):
    def test_settings_wiring(self):
        with open(os.path.join(HERE, "..", "settings.json")) as f:
            hooks = json.load(f)["hooks"]
        for event in ("PreToolUse", "PostToolUse"):
            found = [h["command"] for e in hooks[event] if e["matcher"] == "Bash|PowerShell"
                     for h in e["hooks"] if "workflow-check.py" in h["command"]]
            self.assertEqual(len(found), 1, event)
            self.assertIn("[ -f ", found[0])


def find_bash():
    if os.name != "nt":
        return shutil.which("bash")
    exe = subprocess.run(["git", "--exec-path"], capture_output=True, text=True).stdout.strip()
    path = os.path.join(exe, "..", "..", "..", "bin", "bash.exe")
    return os.path.normpath(path) if os.path.exists(path) else None


BASH = find_bash()


@unittest.skipUnless(BASH, "bash not found")
class PrePushTests(unittest.TestCase):
    def pre_push(self, repo):
        for name in ("scripts/changeset-guard.sh", ".github/changeset-guard-patterns.txt",
                     ".github/scripts/check_persistence_datasources.py", "scripts/hooks/pre-push"):
            os.makedirs(os.path.dirname(os.path.join(repo, name)), exist_ok=True)
            shutil.copyfile(os.path.join(ROOT, name), os.path.join(repo, name))
        line = "refs/heads/f %s refs/heads/f %s\n" % (git(repo, "rev-parse", "HEAD"), "0" * 40)
        env = dict(os.environ, HMIS_GUARD_FETCHED="1")
        env.pop("HMIS_ALLOW_RISKY_PUSH", None)
        return subprocess.run([BASH, "scripts/hooks/pre-push", "origin"], cwd=repo, input=line.encode(),
                              capture_output=True, env=env, timeout=60)

    def test_literal_is_stopped(self):
        repo = make_repo()
        commit_literal(repo)
        p = self.pre_push(repo)
        self.assertEqual(p.returncode, 1, p.stdout + p.stderr)
        self.assertIn(b"literal datasource", p.stdout)

    def test_clean_push_passes(self):
        repo = make_repo()
        write(repo, "x", "a.txt")
        git(repo, "add", "a.txt")
        git(repo, "commit", "-q", "-m", "a")
        p = self.pre_push(repo)
        self.assertEqual(p.returncode, 0, p.stdout + p.stderr)
        self.assertNotIn(b"WARNING", p.stderr)


@unittest.skipUnless(BASH, "bash not found")
class BranchRuleTests(unittest.TestCase):
    def outcome(self, head, base):
        path = os.path.join(ROOT, ".github", "workflows", "branch_merge_validation.yml")
        with open(path, encoding="utf-8") as f:
            block = f.read().split("        run: |\n", 1)[1]
        env = dict(os.environ, HEAD_BRANCH=head, BASE_BRANCH=base)
        return subprocess.run([BASH, "-s"], input=textwrap.dedent(block).encode("utf-8"), env=env,
                              capture_output=True, timeout=60).returncode

    def test_trigger_filters(self):
        path = os.path.join(ROOT, ".github", "workflows", "branch_merge_validation.yml")
        with open(path, encoding="utf-8") as f:
            head = f.read().split("jobs:", 1)[0]
        for pattern in ("*-production", "*-staging", "**-prod", "**-stg", "**-migrated"):
            self.assertIn("- '%s'" % pattern, head)

    def test_rules(self):
        for base in ("x-prod", "x-stg", "x-prod-migrated", "team/x-prod"):
            self.assertEqual(self.outcome("a-hotfix", base), 1, base)
        self.assertEqual(self.outcome("a-hotfix", "x-production"), 0)
        self.assertEqual(self.outcome("home-qa1", "x-staging"), 0)
        self.assertEqual(self.outcome("fix", "x-production"), 1)
        self.assertEqual(self.outcome("development", "rh-local-staging"), 0)
        self.assertEqual(self.outcome("a-hotfix", "rh-local-staging"), 1)


if __name__ == "__main__":
    unittest.main(verbosity=1)
