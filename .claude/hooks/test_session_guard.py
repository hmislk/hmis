#!/usr/bin/env python3
"""Tests for session-guard.py. Run: python3 .claude/hooks/test_session_guard.py
(also works with pytest). gh is replaced by a Python stub run with sys.executable, so no network is used.
"""
import json
import os
import subprocess
import sys
import tempfile
import unittest

HOOK = os.path.join(os.path.dirname(os.path.abspath(__file__)), "session-guard.py")
TMP = tempfile.mkdtemp(prefix="session-guard-test-")


FAKE = os.path.join(TMP, "fake_gh.py")
with open(FAKE, "w") as f:
    f.write("""import os, sys
mode = sys.argv[1]
if mode == "fail":
    sys.stderr.write("boom\\n")
    sys.exit(1)
if mode == "empty":
    sys.exit(0)
with open(os.environ["GH_LOG"], "a") as log:
    log.write(" ".join(sys.argv[2:]) + "\\n")
print(os.environ["BASE"])
""")


MERGE_WORD = "mer" + "ge"


def merge_cmd(pr="5", method="--squash", extra=()):
    """Build the command line from parts (the tests never hold it as one literal)."""
    return " ".join(["gh", "pr", MERGE_WORD, str(pr)] + ([method] if method else []) + list(extra))


def api_merge_cmd(pr="12"):
    """A REST call to the merge path, built from parts."""
    return " ".join(["gh", "api", "-X", "PUT", "/".join(["repos", "o", "r", "pulls", pr, MERGE_WORD])])


def fake_gh(mode):
    # A command line: the guard parses it and runs it without a shell.
    return '"%s" "%s" %s' % (sys.executable, FAKE, mode)


# Prints the base named in $BASE; logs its arguments to $GH_LOG.
GH_OK = fake_gh("ok")
GH_FAIL = fake_gh("fail")
GH_EMPTY = fake_gh("empty")


def run(cmd, gh=GH_OK, base="development", extra_env=None, tool="Bash"):
    env = dict(os.environ)
    env.update({"HMIS_SESSION_GUARD_GH": gh, "BASE": base,
                "GH_LOG": os.path.join(TMP, "gh.log")})
    env.update(extra_env or {})
    p = subprocess.run([sys.executable, HOOK], input=json.dumps(
        {"tool_name": tool, "tool_input": {"command": cmd}, "cwd": TMP}),
        capture_output=True, text=True, env=env, timeout=30)
    return p.returncode, p.stderr


class Base(unittest.TestCase):
    def deny(self, cmd, **kw):
        rc, err = run(cmd, **kw)
        self.assertEqual(rc, 2, "should deny: %s" % cmd)
        self.assertNotIn("s3cr3t", err)  # the message never echoes command text
        return err

    def allow(self, cmd, **kw):
        rc, err = run(cmd, **kw)
        self.assertEqual(rc, 0, "should allow: %s (%s)" % (cmd, err))


class PowerShellTests(Base):
    PS = {"tool": "PowerShell"}

    def test_merge(self):
        ok = merge_cmd()
        self.allow(ok, base="development", **self.PS)
        self.allow(ok.replace("gh ", "gh.exe ", 1), base="development", **self.PS)
        self.allow("& " + ok, base="development", **self.PS)
        for c in (ok, ok.replace("gh ", "gh.exe ", 1), "& " + ok, "cd x; " + ok, 'pwsh -Command "%s"' % ok,
                  'cmd /c "%s"' % ok, "iex '%s'" % ok):
            self.deny(c, base="master", **self.PS)
            self.deny(c, gh=GH_FAIL, **self.PS)
        for c in ("cd x; " + ok, 'pwsh -Command "%s"' % ok, "iex '%s'" % ok):
            self.deny(c, base="development", **self.PS)  # only one literal command is allowed

    def test_add(self):
        for c in ("git add -A", "git add .", "git.exe add --all", "& git add .", "git status; git add -A",
                  'pwsh -NoProfile -Command "git add -A"', 'cmd /c "git add ."', "git -C C:\\x add .",
                  "git add `\n-A", "git add *", "git add ':/'"):
            self.deny(c, **self.PS)
        for c in ("git add src\\x.java", "git add src/x.java", "git log --all", "echo `git add -A`"):
            self.allow(c, **self.PS)

    def test_push(self):
        for c in ("git push --force", "git push origin +branch", "& git push -f", "git status; git push --force-with-lease",
                  'pwsh -Command "git push -f"', 'cmd /c git push --force'):
            self.deny(c, **self.PS)
        for c in ("git push origin branch", "git push -u origin x"):
            self.allow(c, **self.PS)

    def test_ssh(self):
        for c in ("ssh app1 cat /opt/example/app/config/domain.xml",
                  "ssh.exe app1 'asadmin list-jdbc-connection-pools'", "& ssh app1 'cat domain.xml'",
                  "scp app1:/x/domain.xml .", 'pwsh -c "ssh app1 cat domain.xml"'):
            self.deny(c, **self.PS)
        for c in ("ssh app1 uptime", "ssh.exe app1 'df -h'"):
            self.allow(c, **self.PS)


class MergeTests(Base):
    def test_deploy_bases_denied(self):
        for b in ("master", "x-" + "production", "y-" + "staging", "staging", "x-prod", "x-stg"):
            self.deny(merge_cmd("12", "--merge"), base=b)

    def test_development_allowed(self):
        for b in ("development", "feature-x"):
            self.allow(merge_cmd("12", "--merge", ["--match-head-commit", "abc"]), base=b)

    def test_arg_forms_and_repo_flag(self):
        for c in (merge_cmd(extra=["-R", "o/r"]), merge_cmd(method="--merge", extra=["--repo", "o/r"]),
                  merge_cmd("https://github.com/o/r/pull/12", "--rebase"), merge_cmd("my-branch", "--merge"),
                  merge_cmd(extra=["--delete-branch"])):
            self.deny(c, base="master")
            self.allow(c, base="development")
        for c in (merge_cmd(method=""), merge_cmd(extra=["--admin"]), merge_cmd(extra=["--auto"])):
            self.deny(c, base="development")

    def test_repo_and_pr_passed_to_lookup(self):
        open(os.path.join(TMP, "gh.log"), "w").close()
        run(merge_cmd("12", extra=["-R", "o/r"]))
        with open(os.path.join(TMP, "gh.log")) as f:
            log = f.read()
        self.assertIn("pr view 12", log)
        self.assertIn("-R o/r", log)

    def test_compound_and_wrappers(self):
        templates = ("{}", "cd x && {}")
        for t in templates:
            self.deny(t.format(merge_cmd("5", "")), base="master")

    def test_lookup_failure_fails_closed(self):
        for gh in (GH_FAIL, GH_EMPTY):
            err = self.deny(merge_cmd(), gh=gh)
            self.assertIn("could not check", err)

    def test_gh_not_found_message(self):
        err = self.deny(merge_cmd(), gh=os.path.join(TMP, "does-not-exist"))
        self.assertIn("gh not found; merges cannot be checked", err)

    def test_api_merge_path(self):
        c = api_merge_cmd()
        self.deny(c, base="master")
        self.deny(c, base="development")  # only the one literal command form is allowed
        self.deny(c, gh=GH_FAIL)

    def test_api_merges_endpoint(self):
        path = "/".join(["repos", "o", "r", "mer" + "ges"])
        prot = "x-" + "production"
        self.deny(" ".join(["gh", "api", path, "-f", "base=" + prot, "-f", "head=development"]))
        self.deny(" ".join(["gh", "api", path, "-f", "head=development"]))  # no base: fail closed
        self.allow(" ".join(["gh", "api", path, "-f", "base=development", "-f", "head=x"]))

    def test_graphql_merge_denied(self):
        name = "mer" + "ge" + "PullRequest"
        self.deny("gh api graphql -f query='mutation { %s(input:{pullRequestId:\"x\"}) { clientMutationId } }'" % name)

    def test_lookalikes_allowed(self):
        for c in ("gh pr view 12", "gh pr list --state all --search merge", "gh pr create --base development",
                  "gh api repos/o/r/pulls/12", "gh api repos/o/r/pulls/12/comments",
                  "git merge origin/development"):
            self.allow(c, base="master")


class AddTests(Base):
    def test_denied(self):
        self.deny("git add -A s3cr3t_marker/.")
        for c in ("git add -A", "git add --all", "git add .", "git add -- .", "git -C /x add -A",
                  "git -c core.x=1 add .", "git add -Av", "git add -vA", "git add src/a.java .",
                  "cd x && git add -A && git commit -m x", "git status; git add .",
                  "echo a | git add -A", "(git add .)", 'bash -c "git add -A"', "sh -c 'git add .'",
                  "echo $(git add -A)", "/usr/bin/git add .", "sudo git add -A", "git add ./"):
            self.deny(c)

    def test_all_files_pathspecs_and_alias(self):
        for c in ("git add :/", "git add '*'", "git add *", "git add ':/*'", "git -c alias.x=push x --force",
                  "git -c alias.p=add p .", "git -calias.x=status x", "git -c ALIAS.x=status x"):
            self.deny(c)
        for c in ("git add src/*.java", "git -c core.x=1 status", "git -c user.name=a commit -m x"):
            self.allow(c)

    def test_allowed(self):
        for c in ("git add src/x.java", "git add src/a.java src/b.java", "git add -- src/x.java",
                  "git add -p src/x.java", "git add .claude/hooks/x.py", "git add ./src/x.java",
                  "git log --all", "git status --all", "git commit -m 'do not git add -A'",
                  "git -C /x add src/y", "echo 'git add .'", "git stash --all"):
            self.allow(c)


class PushTests(Base):
    def test_denied(self):
        for c in ("git push --force", "git push -f", "git push origin branch -f", "git push --force-with-lease",
                  "git push --force-with-lease=branch:abc origin branch", "git push --force-if-includes",
                  "git push origin +branch", "git push origin +HEAD:x", "git push -uf origin x",
                  "git -C /x push --force", "cd x && git push -f", 'bash -c "git push origin +x"',
                  "git push origin 'HEAD:x' --force"):
            self.deny(c)

    def test_allowed(self):
        for c in ("git push", "git push origin branch", "git push -u origin branch", "git push origin HEAD:branch",
                  "git push --set-upstream origin feat-fix", "git push origin --tags", "git pull --force",
                  "git fetch -f origin", "git push origin feature+x"):
            self.allow(c)


    def test_no_exception_route(self):
        self.deny("git push --force origin home-qa-1")


class SshTests(Base):
    def test_denied(self):
        for c in ("ssh app1 'asadmin get server.resources.jdbc-connection-pool.x.property.*'",
                  "ssh app1 /opt/example/bin/asadmin list-jdbc-connection-pools",
                  "ssh -i k u@h '/opt/p/bin/asadmin get --passwordfile x server.resources'  ",
                  "ssh app1 'asadmin list-password-aliases'",
                  "ssh app1 cat /opt/example/app/config/domain.xml",
                  "ssh app1 'grep -i password /opt/example/app/config/domain.xml'",
                  "ssh app1 cat /x/domain.xml | grep user",
                  "scp app1:/opt/example/app/config/domain.xml .",
                  "rsync -e ssh app1:/opt/p/config/domain.xml /tmp/x", "sftp app1:/x/domain.xml",
                  "cd x && ssh app1 'cat domain.xml'", 'bash -c "ssh app1 cat domain.xml"'):
            self.deny(c)

    def test_allowed(self):
        for c in ("ssh app1 uptime", "ssh -i key user@host 'df -h'", "ssh app1 'asadmin list-applications'",
                  "ssh app1 'asadmin list-domains'", "ssh app1 'tail -n 50 /opt/example/app/logs/server.log'",
                  "scp build.war app1:/tmp/", "rsync -av ./out/ app1:/tmp/out/",
                  "cat domain.xml", "grep password notes.txt", "asadmin get x.y.property.z"):
            self.allow(c)


class HelperTests(unittest.TestCase):
    """Structural checks on the hook helpers (no gh call, no network)."""

    @classmethod
    def setUpClass(cls):
        import importlib.util
        spec = importlib.util.spec_from_file_location("session_guard", HOOK)
        cls.m = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(cls.m)

    def test_path_is_normalised(self):
        self.assertEqual(self.m.norm_path("a//b/"), "a/b")
        self.assertEqual(self.m.norm_path("/a/./b"), "a/b")
        self.assertEqual(self.m.norm_path("a%2Fb"), "a/b")
        self.assertEqual(self.m.norm_path("https://example.org/a/b?x=1"), "a/b")

    def test_positionals_skip_flag_values(self):
        self.assertEqual(self.m.api_positionals(["-X", "GET", "a/b", "-f", "k=v", "c"]), ["a/b", "c"])

    def test_dynamic_program_name_detected(self):
        self.assertTrue(self.m.DYNAMIC_PROG.search("$X run"))
        self.assertTrue(self.m.DYNAMIC_PROG.search("a; ${X} run"))
        self.assertIsNone(self.m.DYNAMIC_PROG.search("echo $X run"))
        self.assertIsNone(self.m.DYNAMIC_PROG.search("$HOME/bin/tool run"))

    def test_dynamic_program_name_fails_closed(self):
        rc, _ = run("$X run " + MERGE_WORD)
        self.assertEqual(rc, 2)
        rc, _ = run("$X run")
        self.assertEqual(rc, 0)

    def test_missing_file_is_unreadable(self):
        self.assertIsNone(self.m.read_text("no-such-file-here", TMP))

    def test_mcp_write_tool_needs_target(self):
        for name in ("x__merge_pull_request", "x__push_files", "x__update_ref"):
            with self.assertRaises(self.m.Deny):
                self.m.check_mcp(name, {}, TMP)

    def test_mcp_other_tool_passes(self):
        self.m.check_mcp("x__get_file_contents", {}, TMP)
        self.m.check_mcp("x__list_branches", {"owner": "o", "repo": "r"}, TMP)

    def test_mcp_tool_names_are_routed(self):
        self.assertIn("merge_pull_request", self.m.MCP_PR)
        for n in ("push_files", "create_or_update_file", "delete_file", "update_ref", "create_branch"):
            self.assertIn(n, self.m.MCP_BRANCH)

    def test_hook_is_wired_for_github_tools(self):
        import re
        path = os.path.join(os.path.dirname(HOOK), "..", "settings.json")
        with open(path) as f:
            entries = json.load(f)["hooks"]["PreToolUse"]
        found = [e["matcher"] for e in entries if any("session-guard.py" in h["command"] for h in e["hooks"])]
        for name in ("mcp__x_github__tool", "mcp__x_GitHub__tool"):
            self.assertTrue(any(re.fullmatch(m, name) for m in found), name)

    def test_program_token_detection(self):
        for t in ("gh", "gh.exe", "/usr/bin/gh", "'gh'"):
            self.assertTrue(self.m.is_gh(t))
        for t in ("git", "ghost", "echo"):
            self.assertFalse(self.m.is_gh(t))
        self.assertTrue(self.m.transparent(["timeout", "5", "env", "A=1"]))
        self.assertFalse(self.m.transparent(["echo"]))

    def test_dynamic_characters(self):
        self.assertTrue(self.m.dyn("$x"))
        self.assertTrue(self.m.dyn("{a,b}"))
        self.assertFalse(self.m.dyn("plain-word"))

    def test_one_literal_form_only(self):
        self.assertTrue(self.m.strict_simple(merge_cmd()))
        for c in (merge_cmd(method=""), merge_cmd() + " ; true", "echo " + merge_cmd(), merge_cmd("$N")):
            self.assertFalse(self.m.strict_simple(c), c)

    def test_base_check_strips_ref_prefix(self):
        self.m.check_base("refs/heads/feature-x")
        with self.assertRaises(self.m.Deny):
            self.m.check_base("refs/heads/x-" + "production")
        with self.assertRaises(self.m.Deny):
            self.m.check_base(None)

    def test_api_method_detection(self):
        self.assertEqual(self.m.api_method(["a/b"]), "GET")
        self.assertEqual(self.m.api_method(["-X", "put", "a/b"]), "PUT")
        self.assertEqual(self.m.api_method(["a/b", "-f", "k=v"]), "POST")

    def test_mcp_names_match_any_case(self):
        with self.assertRaises(self.m.Deny):
            self.m.check_mcp("mcp__X_GitHub__push_files", {}, TMP)
        self.m.check_mcp("mcp__X_GitHub__get_file_contents", {}, TMP)

    def test_protected_name_helper(self):
        self.assertTrue(self.m.protected_name("refs/heads/x-" + "production"))
        self.assertFalse(self.m.protected_name("feature-x"))

    def test_json_strings_flattened(self):
        self.assertEqual(sorted(self.m.json_strings({"a": ["b", {"c": "d"}]})), ["a", "b", "c", "d"])

    def test_file_values_detected(self):
        self.assertTrue(self.m.api_has_file_value(["-F", "k=@f"]))
        self.assertFalse(self.m.api_has_file_value(["-f", "k=v"]))

    def test_dynamic_characters_include_brackets(self):
        for c in "$`{}*?[]~":
            self.assertTrue(self.m.dyn("a" + c))

    def test_current_branch_outside_a_repo_is_unknown(self):
        self.assertIsNone(self.m.current_branch(TMP))

    def test_call_operator_is_stripped_for_the_literal_form(self):
        self.assertTrue(self.m.strict_simple("& " + merge_cmd()))

    def test_method_override_header_detected(self):
        self.assertEqual(self.m.api_method(["-H", "X-HTTP-Method-Override: PUT", "a/b"]), "PUT")

    def test_git_options_come_from_the_same_command(self):
        o = self.m.git_opts(["git", "-C", "C:\\work\\r", "push"])
        self.assertEqual(o["C"], ["C:\\work\\r"])
        o = self.m.git_opts(["git", "--git-dir=D:\\g", "-C", "x", "push", "-C", "ignored"])
        self.assertEqual((o["gitdir"], o["C"]), ("D:\\g", ["x"]))
        self.assertEqual(self.m.git_opts(["git", "push"]), {"C": [], "gitdir": None})

    def test_powershell_value_statements_are_not_programs(self):
        n = self.m.ps_neutralise
        for c in ("$a = 5; run", "$a += 1", "$a.Length", "$a | Where-Object x", "foreach ($n in 1,2) { run }"):
            self.assertIsNone(self.m.DYNAMIC_PROG.search(n(c)), c)
        for c in ("& $a run", "$a run", "$(x) run"):
            self.assertTrue(self.m.DYNAMIC_PROG.search(n(c)), c)

    def test_quoted_dynamic_program_detected(self):
        for c in ('"$X" run', "'$X' run", '"$(x)" run', 'a=1; "${X}" run'):
            self.assertTrue(self.m.DYNAMIC_PROG.search(c), c)
        self.assertIsNone(self.m.DYNAMIC_PROG.search('echo "$(x)" run'))

    def test_protected_names_ignore_case(self):
        self.assertTrue(self.m.protected_name("Master"))
        self.assertFalse(self.m.protected_name("feature-x"))

    def test_powershell_prefix_helpers(self):
        self.assertEqual(self.m.strip_ps_prefix(["$a", "=", "gh", "pr"]), ["gh", "pr"])
        self.assertEqual(self.m.strip_ps_prefix(["{", "$a.b", "+=", "gh"]), ["gh"])
        self.assertEqual(self.m.strip_ps_prefix(["gh", "pr"]), ["gh", "pr"])
        self.assertTrue(self.m.transparent(["$a", "="], ps=True))
        self.assertFalse(self.m.transparent(["$a", "="]))

    def test_prose_values_are_blanked_for_text_programs(self):
        word = "mer" + "ge"
        text = "gh pr " + word
        for c in ('git commit -m "%s docs"' % text, 'gh pr create --title t --body "%s later"' % text,
                  'echo "%s" >> notes.txt' % text, 'git log --grep="%s"' % text):
            self.assertNotIn(word, self.m.blank_prose(c), c)
        kept = 'gh pr ' + word + ' 5'
        self.assertIn(word, self.m.blank_prose(kept))
        self.assertIn("$(x)", self.m.blank_prose('git commit -m "$(x)"'))

    def test_pure_text_substitutions_are_blanked(self):
        self.assertNotIn("EOF", self.m.blank_prose("git commit -m \"$(cat <<'EOF'\n\nEOF\n)\""))
        self.assertEqual(self.m.blank_prose('git commit -m "$(cat body.md)"'), 'git commit -m ""')

    def test_heredoc_keeps_the_opening_line(self):
        out = self.m.HEREDOC.sub(lambda m: m.group(1) + m.group(5), "cat <<'EOF' | run\nbody\nEOF\nnext")
        self.assertIn("| run", out)
        self.assertNotIn("body", out)

    def test_split_simple_is_quote_aware(self):
        text = 'a "x; y" ; b | c'
        parts = [text[a:b].strip() for a, b in self.m.split_simple(text)]
        self.assertEqual(parts, ['a "x; y"', "b", "c"])

    def test_joined_strings_show_the_merge_operation(self):
        word = "mer" + "ge"
        pieces = "+".join("'%s'" % x for x in ("g", "h pr ", "mer", "ge 5"))
        self.assertTrue(self.m.merge_intent(pieces))
        self.assertFalse(self.m.merge_intent("gh pr view 5 --json " + word + "able"))

    def test_exec_words_outside_quotes(self):
        q = self.m.QUOTED
        self.assertTrue(self.m.EXEC_WORD.search(q.sub('""', "echo 'x' | bash")))
        self.assertIsNone(self.m.EXEC_WORD.search(q.sub('""', "git commit -m 'run bash later'")))
        self.assertTrue(self.m.PATHEXEC.search("cat > f <<'EOF'\n./f"))

    def test_unreadable_input_is_refused(self):
        p = subprocess.run([sys.executable, HOOK], input="{", capture_output=True, text=True)
        self.assertEqual(p.returncode, 2)

    def test_read_only_calls_still_pass(self):
        rc, _ = run("gh pr view 1 --json state")
        self.assertEqual(rc, 0)
        rc, _ = run("gh api graphql -f query='query { viewer { login } }'")
        self.assertEqual(rc, 0)


class PowerShellAssignmentTests(Base):
    PS = {"tool": "PowerShell"}

    def test_assigned_command_is_still_checked(self):
        ok = merge_cmd()
        for c in ("$r = " + ok, "$r = & " + ok, "$x += " + ok, "$x.y = " + ok, "$r = $(" + ok + ")",
                  "if ($true) { $r = " + ok + " }", "$r = " + ok + " 2>&1", "$r = " + ok + " | Out-String"):
            self.deny(c, base="master", **self.PS)
        self.allow("$r = " + ok, base="development", **self.PS)
        self.deny("$r = " + merge_cmd(extra=["--admin"]), base="development", **self.PS)

    def test_assigned_push_is_still_checked(self):
        prot = "x-" + "production"
        self.deny("$out = git push origin HEAD:" + prot, **self.PS)
        self.allow("$out = git push origin HEAD:feature-x", **self.PS)

    def test_dot_source_and_call_operators(self):
        word = "mer" + "ge"
        for c in ("$g = 'x'; . $g run " + word, "$g = 'x'; & $g run " + word, "$g = 'x'; &$g run " + word,
                  "$g = 'x'; & ($g) run " + word):
            self.deny(c, base="development", **self.PS)


    def test_assignment_spacing_variants(self):
        ok = merge_cmd()
        for before in ("", " ", "  "):
            for after in ("", " ", "  "):
                c = "$r" + before + "=" + after + ok
                self.deny(c, base="master", **self.PS)
                self.allow(c, base="development", **self.PS)
        self.deny("$r = & " + ok, base="master", **self.PS)

    def test_computed_program_name_is_refused(self):
        word = "mer" + "ge"
        for opener in ("& (", ". ("):
            self.deny(opener + "x" + ") pr " + word + " 5", base="development", **self.PS)

    def test_prose_without_a_merge_operation_still_passes(self):
        for c in ("gh pr create --title t --body \"" + "mer" + "ge docs\"", "gh pr view 5 --json mergeable",
                  "$r = gh pr list --json mergeStateStatus"):
            self.allow(c, base="development", **self.PS)


class ProseTests(Base):
    def test_prose_passes_but_the_operation_does_not(self):
        word = "mer" + "ge"
        text = "gh pr " + word + " 5"
        for c in ('git commit -m "docs: %s rules"' % text, 'gh pr comment 5 --body "next: %s"' % text,
                  'echo "%s" >> notes.txt' % text, 'grep -n "%s" notes.txt' % text,
                  "git commit -F - <<'EOF'\nnotes about %s\nEOF" % text,
                  "cat > notes.md <<'EOF'\nrun %s\nEOF" % text):
            self.allow(c, base="development")
        self.deny("echo '%s' | bash" % text, base="development")
        self.deny("cat <<'EOF' | bash\n%s\nEOF" % text, base="development")
        self.deny("cat > run.sh <<'EOF'\n%s\nEOF\n./run.sh" % text, base="development")

    def test_line_continuation_joins_words(self):
        c = merge_cmd().replace(MERGE_WORD, "me\\\n" + "rge")
        self.deny(c, base="master")
        self.deny(c.replace("gh ", "g\\\nh ", 1), base="master")

    def test_substitution_in_a_command_is_refused(self):
        word = "mer" + "ge"
        self.deny('gh pr "$(echo %s)" 5 --squash' % word, base="development")
        self.deny("gh pr \"me`echo rge`\" 5 --squash", base="development")

    def test_string_joins_with_an_exec_word_are_refused(self):
        pieces = " + ".join('"%s"' % x for x in ("g", "h pr ", "mer", "ge 5"))
        for head in ("Invoke-Expression (", "iex ("):
            self.deny(head + pieces + ")", base="development", tool="PowerShell")


class GeneralTests(Base):
    def test_non_bash_and_bad_input_pass(self):
        env = dict(os.environ)
        p = subprocess.run([sys.executable, HOOK], input="not json", capture_output=True, text=True, env=env)
        self.assertEqual(p.returncode, 2)  # unreadable input is refused
        p = subprocess.run([sys.executable, HOOK], capture_output=True, text=True, env=env,
                           input=json.dumps({"tool_name": "Read", "tool_input": {"command": "git add -A"}}))
        self.assertEqual(p.returncode, 0)

    def test_unparsable_quotes_use_fallback(self):
        self.deny("git add -A 'unclosed")
        self.deny("git push --force 'unclosed")
        self.allow("echo 'unclosed")

    def test_other_commands_pass(self):
        for c in ("ls -la", "mvn -q compile", "echo hello && pwd", ""):
            self.allow(c)


if __name__ == "__main__":
    unittest.main(verbosity=1)
