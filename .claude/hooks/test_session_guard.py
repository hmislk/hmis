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
if sys.argv[2] == "api":
    cr = os.environ.get("CRSTATUS", "ok")
    if cr == "error":
        sys.stderr.write("boom\\n")
        sys.exit(1)
    if cr == "ok":
        print('{"statuses": [{"context": "CodeRabbit", "state": "success", "description": "Review completed"}]}')
    else:
        print(cr)
    sys.exit(0)
if any("headRefOid" in a for a in sys.argv[2:]):
    import json
    if os.environ.get("PRJSON") == "garbage":
        print("not json")
        sys.exit(0)
    d = json.loads(os.environ.get("PRJSON") or "{}")
    d.setdefault("baseRefName", os.environ["BASE"])
    print(json.dumps(d))
    sys.exit(0)
print(os.environ["BASE"])
""")

HEAD = "0123456789abcdef0123456789abcdef01234567"
OLD = "fedcba9876543210fedcba9876543210fedcba98"


def pr_json(comments=(), reviews=(), head=HEAD):
    """PR view JSON for the fake gh: comments/reviews are (time, body) pairs,
    or (time, body, authorAssociation) triples; the default association is MEMBER."""
    def assoc(x):
        return x[2] if len(x) > 2 else "MEMBER"
    return json.dumps({"headRefOid": head,
                       "comments": [{"createdAt": x[0], "body": x[1], "authorAssociation": assoc(x)} for x in comments],
                       "reviews": [{"submittedAt": x[0], "body": x[1], "state": "COMMENTED",
                                    "authorAssociation": assoc(x)} for x in reviews]})


# Default: a signed REV OK on the head, so merges into development pass the gate.
PR_OK = pr_json(comments=[("2026-12-08T10:00:00Z", "REV OK %s — Reviewer" % HEAD[:10])])


MERGE_WORD = "mer" + "ge"


def merge_cmd(pr="5", method="--squash", extra=(), match=True):
    """Build the command line from parts (the tests never hold it as one literal).
    The head sha flag is added by default, as the development merge gate requires it."""
    flag = ["--match-head-commit", HEAD] if match and not any("match-head-commit" in e for e in extra) else []
    return " ".join(["gh", "pr", MERGE_WORD, str(pr)] + ([method] if method else []) + list(extra) + flag)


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


# Isolate git from the developer's own global/system config, so a personal push.* setting cannot change results.
EMPTY_GITCONFIG = os.path.join(TMP, "empty.gitconfig")
open(EMPTY_GITCONFIG, "a").close()
os.environ["GIT_CONFIG_GLOBAL"] = EMPTY_GITCONFIG
os.environ["GIT_CONFIG_NOSYSTEM"] = "1"


def run(cmd, gh=GH_OK, base="development", extra_env=None, tool="Bash", cwd=None):
    env = dict(os.environ)
    # No hub by default: a developer's own hub variables must not change the results.
    env.pop("DEVHUB_URL", None)
    env.pop("DEVHUB_TOKEN", None)
    env.update({"HMIS_SESSION_GUARD_GH": gh, "BASE": base, "PRJSON": PR_OK,
                "GH_LOG": os.path.join(TMP, "gh.log"),
                "HMIS_SESSION_GUARD_SETTINGS": os.path.join(TMP, "no-settings.json"),
                "HMIS_SESSION_GUARD_PAUSE_CACHE": os.path.join(TMP, "pause-cache-default.json")})
    env.update(extra_env or {})
    p = subprocess.run([sys.executable, HOOK], input=json.dumps(
        {"tool_name": tool, "tool_input": {"command": cmd}, "cwd": cwd or TMP}),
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
        self.allow("& " + ok, base="development", **self.PS)
        for c in (ok, "cd x; " + ok):
            self.deny(c, base="master", **self.PS)
            self.deny(c, gh=GH_FAIL, **self.PS)
        self.deny("cd x; " + ok, base="development", **self.PS)  # only one literal command is allowed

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
            self.allow(merge_cmd("12", "--merge", ["--match-head-commit", HEAD[:7]]), base=b)

    def test_arg_forms_and_repo_flag(self):
        for c in (merge_cmd(extra=["-R", "o/r"]), merge_cmd("my-branch", "--merge")):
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


DEVHUB = "buddhika75/dev-hub"


class DevHubTests(Base):
    """Merges and pushes to master are allowed only for the private dev-hub repo."""

    def test_explicit_repo_flag_allowed(self):
        for extra in (["-R", DEVHUB], ["--repo", DEVHUB], ["--repo=" + DEVHUB], ["-R", "https://github.com/" + DEVHUB]):
            self.allow(merge_cmd("145", "--merge", extra), base="master")

    def test_url_allowed(self):
        self.allow(merge_cmd("https://github.com/%s/pull/145" % DEVHUB, "--merge"), base="master")

    def test_hmis_master_still_refused(self):
        self.deny(merge_cmd("5", "--merge"), base="master")
        self.deny(merge_cmd("5", "--merge", ["-R", "hmislk/hmis"]), base="master")
        self.deny(merge_cmd("https://github.com/hmislk/hmis/pull/5", "--merge"), base="master")

    def test_look_alike_repos_refused(self):
        for r in ("buddhika75/dev-hub-evil", "someone/dev-hub", "buddhika75/dev-hub2", "xbuddhika75/dev-hub",
                  "evil.com/buddhika75/dev-hub", "buddhika75/dev-hub/x"):
            self.deny(merge_cmd("5", "--merge", ["-R", r]), base="master")
        self.deny(merge_cmd("https://github.com/someone/dev-hub/pull/5", "--merge"), base="master")
        self.deny(merge_cmd("https://github.com/buddhika75/dev-hub-evil/pull/5", "--merge"), base="master")

    def test_flag_and_url_must_agree(self):
        url = "https://github.com/hmislk/hmis/pull/5"
        self.deny(merge_cmd(url, "--merge", ["-R", DEVHUB]), base="master")
        self.deny(merge_cmd("https://github.com/%s/pull/5" % DEVHUB, "--merge", ["-R", "hmislk/hmis"]), base="master")

    def test_chained_command_refused(self):
        a = merge_cmd("1", "--merge", ["-R", DEVHUB])
        for sep in ("; ", " && ", " | "):
            self.deny(a + sep + merge_cmd("2", "--merge"), base="master")
        self.deny("cd /x && " + a, base="master")

    def test_admin_and_auto_still_refused(self):
        self.deny(merge_cmd("1", "--merge", ["-R", DEVHUB, "--admin"]), base="master")
        self.deny(merge_cmd("1", "--merge", ["-R", DEVHUB, "--auto"]), base="master")

    def test_cwd_only_merge_refused(self):
        self.deny(merge_cmd("1", "--merge"), base="master")

    def test_env_and_wrappers_refused(self):
        a = merge_cmd("1", "--merge", ["-R", DEVHUB])
        for pre in ("GH_REPO=hmislk/hmis ", "FOO=bar ", "env GH_HOST=x ", "env ", "HOME=/x ", "XDG_CONFIG_HOME=/x ",
                    "GH_CONFIG_DIR=/x ", "export GH_REPO=hmislk/hmis; "):
            self.deny(pre + a, base="master")

    def test_push_to_devhub_master_same_as_development(self):
        hmis = "https://github.com/hmislk/hmis.git"
        for url in ("https://github.com/%s.git" % DEVHUB, "git@github.com:%s.git" % DEVHUB, hmis):
            d = tempfile.mkdtemp(prefix="devhub-push-", dir=TMP)
            subprocess.run(["git", "init", "-q", "-b", "master", d], check=True)
            subprocess.run(["git", "-C", d, "remote", "add", "origin", url], check=True)
            for c in ("git push origin master", "git push origin HEAD:master", "git -C %s push origin master" % d,
                      "GIT_CONFIG_COUNT=1 GIT_CONFIG_KEY_0=remote.origin.pushurl GIT_CONFIG_VALUE_0=%s git push origin master" % hmis,
                      "GIT_CONFIG_PARAMETERS=\"'remote.origin.pushurl=%s'\" git push origin master" % hmis,
                      "GIT_DIR=%s/.git git push origin master" % d,
                      "HOME=%s git push origin master" % d,
                      "XDG_CONFIG_HOME=%s git push origin master" % d,
                      "GIT_CONFIG_GLOBAL=%s/cfg git push origin master" % d,
                      "export GIT_DIR=%s; git push origin master" % d):
                rc, _ = run(c, cwd=d)
                self.assertEqual(rc, 2, "%s -> %s" % (c, url))
        self.deny("git push https://github.com/%s.git master" % DEVHUB)


WIKI = "hmislk/hmis.wiki"


def make_repo(url, push_url=None):
    d = tempfile.mkdtemp(prefix="wiki-push-", dir=TMP)
    subprocess.run(["git", "init", "-q", d], check=True)
    subprocess.run(["git", "-C", d, "remote", "add", "origin", url], check=True)
    if push_url:
        subprocess.run(["git", "-C", d, "remote", "set-url", "--push", "origin", push_url], check=True)
    return d


class WikiPushTests(Base):
    """Push (never merge) to master is allowed only when the remote URL is exactly hmislk/hmis.wiki."""

    URLS = ("https://github.com/%s.git" % WIKI, "https://github.com/%s" % WIKI,
            "git@github.com:%s.git" % WIKI, "ssh://git@github.com/%s.git" % WIKI)

    def test_wiki_push_allowed(self):
        for url in self.URLS:
            d = make_repo(url)
            for c in ("git push origin master", "git -C %s push origin master" % d.replace("\\", "/"),
                      "git push origin HEAD:master", "git push -u origin master", "git push origin"):
                rc, err = run(c, cwd=d)
                self.assertEqual(rc, 0, "%s -> %s (%s)" % (c, url, err))
        self.allow("git push https://github.com/%s.git master" % WIKI, cwd=make_repo(self.URLS[0]))

    def test_wiki_force_and_variants_refused(self):
        d = make_repo(self.URLS[0])
        for c in ("git push --force origin master", "git push -f origin master", "git push origin +master",
                  "git push --force-with-lease origin master", "git push --all origin", "git push --mirror origin",
                  "git push origin 'refs/heads/*:refs/heads/*'", "git push --delete origin master",
                  "git push origin :master", "git push -d origin master", "git push origin master --prune",
                  "git -c remote.origin.pushurl=https://github.com/hmislk/hmis.git push origin master",
                  "git push --receive-pack=x origin master", "git push -o x origin master",
                  "git push --repo=origin master",
                  "GIT_CONFIG_COUNT=1 GIT_CONFIG_KEY_0=remote.origin.pushurl "
                  "GIT_CONFIG_VALUE_0=https://github.com/hmislk/hmis.git git push origin master",
                  "GIT_DIR=%s/.git git push origin master" % d, "HOME=%s git push origin master" % d,
                  "cd %s && git push origin master" % d, "git status; git push origin master"):
            rc, _ = run(c, cwd=d)
            self.assertEqual(rc, 2, "should deny: %s" % c)

    def test_other_repos_refused(self):
        for url in ("https://github.com/hmislk/hmis.git", "https://github.com/hmislk/hmis",
                    "git@github.com:hmislk/hmis.git", "https://github.com/hmislk/hmis.wiki-evil.git",
                    "https://github.com/hmislk/hmis.wiki-evil", "https://github.com/hmislk/hmis.wiki.git/x",
                    "https://github.com/someone/hmis.wiki.git", "https://evil.com/hmislk/hmis.wiki.git",
                    "https://github.com/hmislk/hmis.wikix.git"):
            d = make_repo(url)
            for c in ("git push origin master", "git -C %s push origin master" % d, "git push origin HEAD:master"):
                rc, _ = run(c, cwd=d)
                self.assertEqual(rc, 2, "%s -> %s" % (c, url))
        for u in ("https://github.com/hmislk/hmis.wiki-evil.git", "https://github.com/hmislk/hmis.git"):
            self.deny("git push %s master" % u)

    def test_push_url_must_be_wiki(self):
        d = make_repo(self.URLS[0], push_url="https://github.com/hmislk/hmis.git")
        self.deny("git push origin master", cwd=d)

    def test_unprovable_remote_refused(self):
        d = tempfile.mkdtemp(prefix="wiki-norepo-", dir=TMP)  # not a git repo
        self.deny("git push origin master", cwd=d)
        self.deny("git push missing master", cwd=make_repo(self.URLS[0]))

    def test_every_push_url_must_be_wiki(self):
        d = make_repo(self.URLS[0])
        subprocess.run(["git", "-C", d, "remote", "set-url", "--add", "--push", "origin", self.URLS[0]], check=True)
        self.allow("git push origin master", cwd=d)
        subprocess.run(["git", "-C", d, "remote", "set-url", "--add", "--push", "origin",
                        "https://github.com/hmislk/hmis.git"], check=True)
        self.deny("git push origin master", cwd=d)

    def test_wiki_stored_config_and_branch_refused(self):
        for key, val in (("remote.origin.mirror", "true"), ("remote.origin.push", "+master"),
                         ("remote.origin.push", ":master"), ("push.followTags", "true"),
                         ("url.https://github.com/other/.insteadOf", "https://github.com/hmislk/")):
            d = make_repo(self.URLS[0])
            subprocess.run(["git", "-C", d, "config", key, val], check=True)
            self.deny("git push origin master", cwd=d)
            self.deny("git push https://github.com/%s.git master" % WIKI, cwd=d)
        d = make_repo(self.URLS[0])
        for c in ("git push origin staging", "git push origin HEAD:staging", "git push origin master:staging",
                  "git push --force-with-leas origin master", "git push --dele origin master",
                  "git push --no-verify origin master"):
            self.deny(c, cwd=d)
        subprocess.run(["git", "-C", d, "-c", "user.name=t", "-c", "user.email=t@t", "commit", "-q", "--allow-empty", "-m", "x"], check=True)
        subprocess.run(["git", "-C", d, "checkout", "-q", "-b", "staging"], check=True)
        self.deny("git push origin", cwd=d)

    def test_wiki_harmless_config_and_expansion(self):
        d = make_repo(self.URLS[0])
        subprocess.run(["git", "-C", d, "config", "push.default", "simple"], check=True)
        self.allow("git push origin master", cwd=d)
        subprocess.run(["git", "-C", d, "config", "remote.origin.vcs", "x"], check=True)
        self.deny("git push origin master", cwd=d)
        d = make_repo(self.URLS[0])
        for c in ("git -C ~ push origin master", "git -C " + "$" + "HOME push origin master",
                  "git -C %s/* push origin master" % d.replace("\\", "/")):
            self.deny(c, cwd=d)

    def test_wiki_merge_still_refused(self):
        self.deny(merge_cmd("1", "--merge", ["-R", WIKI]), base="master")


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

    def test_run_gh_decodes_utf8_output(self):
        # On Windows the locale code page turned the em dash into mojibake and the REV_OK match failed.
        line = "REV OK %s \u2014 Tharu" % HEAD[:16]
        code = "import sys; sys.stdout.buffer.write(%r.encode('utf-8'))" % line
        old_cmd = self.m.gh_command
        self.m.gh_command = lambda: [sys.executable, "-c", code]
        self.m._LOOKUP_CACHE.clear()
        try:
            out = self.m.run_gh(["x"], {}, None)
        finally:
            self.m.gh_command = old_cmd
            self.m._LOOKUP_CACHE.clear()
        self.assertEqual(out, line)
        self.assertEqual(len(self.m.REV_OK.findall(out)), 1)

    def test_exec_word_is_not_a_file_name(self):
        e = self.m.EXEC_WORD
        for t in ("cat cmd.txt", "jq . node.json", "cat bash.log"):
            self.assertIsNone(e.search(t), t)
        for t in ("cmd.exe /c x", "node.exe x", "python3.11 -c x", "bash -c x", "cmd /c x", "sh x"):
            self.assertTrue(e.search(t), t)

    def test_subst_bodies_reads_ansi_c_quotes(self):
        self.assertEqual(self.m.subst_bodies("echo $'\\'' $(id) '"), ["id"])
        self.assertEqual(self.m.subst_bodies("echo $'a $(id) b'"), [])

    def test_path_is_normalised(self):
        self.assertEqual(self.m.norm_path("a//b/"), "a/b")
        self.assertEqual(self.m.norm_path("a%2Fb"), "a/b")

    def test_positionals_skip_flag_values(self):
        self.assertEqual(self.m.api_positionals(["-X", "GET", "a/b", "-f", "k=v", "c"]), ["a/b", "c"])

    def test_dynamic_program_name_detected(self):
        self.assertTrue(self.m.DYNAMIC_PROG.search("$X run"))
        self.assertIsNone(self.m.DYNAMIC_PROG.search("echo $X run"))

    def test_dynamic_program_name_fails_closed(self):
        rc, _ = run("$X run " + MERGE_WORD)
        self.assertEqual(rc, 2)
        rc, _ = run("$X run")
        self.assertEqual(rc, 0)

    def test_missing_file_is_unreadable(self):
        self.assertIsNone(self.m.read_text("no-such-file-here", TMP))

    def test_mcp_write_tool_needs_target(self):
        with self.assertRaises(self.m.Deny):
            self.m.check_mcp("x__push_files", {}, TMP)

    def test_mcp_other_tool_passes(self):
        self.m.check_mcp("x__get_file_contents", {}, TMP)
        self.m.check_mcp("x__list_branches", {"owner": "o", "repo": "r"}, TMP)

    def test_mcp_tool_names_are_routed(self):
        self.assertIn("merge_pull_request", self.m.MCP_PR)
        self.assertIn("push_files", self.m.MCP_BRANCH)

    def test_hook_is_wired_for_github_tools(self):
        import re
        path = os.path.join(os.path.dirname(HOOK), "..", "settings.json")
        with open(path) as f:
            entries = json.load(f)["hooks"]["PreToolUse"]
        found = [e["matcher"] for e in entries if any("session-guard.py" in h["command"] for h in e["hooks"])]
        for name in ("mcp__x_github__tool", "mcp__x_GitHub__tool"):
            self.assertTrue(any(re.fullmatch(m, name) for m in found), name)

    def test_program_token_detection(self):
        self.assertTrue(self.m.is_gh("/usr/bin/gh"))
        self.assertFalse(self.m.is_gh("ghost"))
        self.assertTrue(self.m.transparent(["timeout", "5"]))
        self.assertFalse(self.m.transparent(["echo"]))

    def test_dynamic_characters(self):
        self.assertTrue(self.m.dyn("$x"))
        self.assertFalse(self.m.dyn("plain-word"))

    def test_one_literal_form_only(self):
        self.assertTrue(self.m.strict_simple(merge_cmd()))
        self.assertFalse(self.m.strict_simple(merge_cmd() + " ; true"))

    def test_base_check_strips_ref_prefix(self):
        self.m.check_base("refs/heads/feature-x")
        with self.assertRaises(self.m.Deny):
            self.m.check_base("refs/heads/x-" + "production")
        with self.assertRaises(self.m.Deny):
            self.m.check_base(None)

    def test_api_method_detection(self):
        self.assertEqual(self.m.api_method(["a/b"]), "GET")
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
        self.assertTrue(self.m.dyn("a["))

    def test_current_branch_outside_a_repo_is_unknown(self):
        self.assertIsNone(self.m.current_branch(TMP))

    def test_call_operator_is_stripped_for_the_literal_form(self):
        self.assertTrue(self.m.strict_simple("& " + merge_cmd()))

    def test_method_override_header_detected(self):
        self.assertEqual(self.m.api_method(["-H", "X-HTTP-Method-Override: PUT", "a/b"]), "PUT")

    def test_git_options_come_from_the_same_command(self):
        o = self.m.git_opts(["git", "-C", "C:\\work\\r", "push", "-C", "ignored"])
        self.assertEqual(o["C"], ["C:\\work\\r"])
        self.assertEqual(self.m.git_opts(["git", "push"]), {"C": [], "gitdir": None})

    def test_powershell_value_statements_are_not_programs(self):
        n = self.m.ps_neutralise
        self.assertIsNone(self.m.DYNAMIC_PROG.search(n("$a = 5; run")))
        self.assertTrue(self.m.DYNAMIC_PROG.search(n("& $a run")))

    def test_quoted_dynamic_program_detected(self):
        self.assertTrue(self.m.DYNAMIC_PROG.search('"$X" run'))
        self.assertIsNone(self.m.DYNAMIC_PROG.search('echo "$(x)" run'))

    def test_protected_names_ignore_case(self):
        self.assertTrue(self.m.protected_name("Master"))
        self.assertFalse(self.m.protected_name("feature-x"))

    def test_powershell_prefix_helpers(self):
        self.assertEqual(self.m.strip_ps_prefix(["$a", "=", "gh", "pr"]), ["gh", "pr"])
        self.assertTrue(self.m.transparent(["$a", "="], ps=True))

    def test_prose_values_are_blanked_for_text_programs(self):
        word = "mer" + "ge"
        text = "gh pr " + word
        self.assertNotIn(word, self.m.blank_prose('git commit -m "%s docs"' % text))
        self.assertIn(word, self.m.blank_prose("gh pr " + word + " 5"))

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

    def test_lookup_runs_once_per_merge_command(self):
        open(os.path.join(TMP, "gh.log"), "w").close()
        run(merge_cmd("31"))
        with open(os.path.join(TMP, "gh.log")) as f:
            self.assertEqual(len([l for l in f if "pr view 31" in l]), 1)

    def test_tool_input_must_be_an_object(self):
        for bad in (["x"], "x"):
            p = subprocess.run([sys.executable, HOOK], capture_output=True, text=True,
                               input=json.dumps({"tool_name": "Bash", "tool_input": bad}))
            self.assertEqual(p.returncode, 2)

    def test_push_remote_name_is_not_read_as_a_branch(self):
        remote = "y-" + "staging"
        rc, _ = run("git push %s feature-x" % remote)
        self.assertEqual(rc, 0)

    def test_branch_update_tool_checks_the_head_branch(self):
        seen = []
        original = self.m.run_gh
        self.m.run_gh = lambda args, env, cwd: (seen.append(args) or "x-" + "production")
        try:
            with self.assertRaises(self.m.Deny):
                self.m.check_mcp("x__update_pull_request_branch", {"owner": "o", "repo": "r", "pullNumber": 5}, TMP)
        finally:
            self.m.run_gh = original
        self.assertIn(".head.ref", seen[0])

    def test_input_forms_and_quoted_names(self):
        self.assertEqual(self.m.input_args(["--input=a.json", "--input", "b.json"]), ["a.json", "b.json"])
        self.assertEqual(self.m.raw_inputs("x --input 'a b.json'"), ["a b.json"])
        with self.assertRaises(self.m.Deny):
            self.m.read_bodies(["--input", "-"], TMP)

    def test_endpoint_forms_and_body_types(self):
        self.assertTrue(self.m.is_graphql_call(["/graphql"]))
        self.assertTrue(self.m.is_graphql_call(["https://api.github.com/graphql"]))
        with self.assertRaises(self.m.Deny):
            self.m.body_values([{"base": 5}], "base")

    def test_one_deadline_from_hook_entry(self):
        self.assertLessEqual(self.m.time_left(), self.m.LOOKUP_BUDGET)
        original = self.m.subprocess.run

        def slow(*a, **k):
            raise self.m.subprocess.TimeoutExpired("git", 1)
        self.m.subprocess.run = slow
        try:
            with self.assertRaises(self.m.Deny):
                self.m.current_branch(TMP)
        finally:
            self.m.subprocess.run = original

    def test_unreadable_input_is_refused(self):
        p = subprocess.run([sys.executable, HOOK], input="{", capture_output=True, text=True)
        self.assertEqual(p.returncode, 2)

    def test_read_only_calls_still_pass(self):
        rc, _ = run("gh pr view 1 --json state")
        self.assertEqual(rc, 0)


class PowerShellAssignmentTests(Base):
    PS = {"tool": "PowerShell"}

    def test_assigned_command_is_still_checked(self):
        ok = merge_cmd()
        for c in ("$r = " + ok, "$r = $(" + ok + ")"):
            self.deny(c, base="master", **self.PS)
        self.allow("$r = " + ok, base="development", **self.PS)

    def test_assigned_push_is_still_checked(self):
        prot = "x-" + "production"
        self.deny("$out = git push origin HEAD:" + prot, **self.PS)
        self.allow("$out = git push origin HEAD:feature-x", **self.PS)

    def test_dot_source_and_call_operators(self):
        word = "mer" + "ge"
        self.deny("$g = 'x'; & $g run " + word, base="development", **self.PS)


    def test_assignment_spacing_variants(self):
        ok = merge_cmd()
        for before, after in (("", ""), ("  ", "  ")):
            c = "$r" + before + "=" + after + ok
            self.deny(c, base="master", **self.PS)
            self.allow(c, base="development", **self.PS)

    def test_computed_program_name_is_refused(self):
        word = "mer" + "ge"
        self.deny("& (" + "x" + ") pr " + word + " 5", base="development", **self.PS)

    def test_prose_without_a_merge_operation_still_passes(self):
        for c in ("gh pr view 5 --json mergeable", "$r = gh pr list --json mergeStateStatus"):
            self.allow(c, base="development", **self.PS)


class ProseTests(Base):
    def test_prose_passes_but_the_operation_does_not(self):
        text = "gh pr " + "mer" + "ge 5"
        self.allow('git commit -m "docs: %s rules"' % text, base="development")
        self.deny("echo '%s' | bash" % text, base="development")

    def test_line_continuation_joins_words(self):
        c = merge_cmd().replace(MERGE_WORD, "me\\\n" + "rge")
        self.deny(c, base="master")

    def test_substitution_in_a_gh_argument_is_refused(self):
        self.deny('gh pr "$(echo x)" 5 --squash', base="development")

    def test_string_joins_with_an_exec_word_are_refused(self):
        pieces = " + ".join('"%s"' % x for x in ("g", "h pr ", "mer", "ge 5"))
        self.deny("iex (" + pieces + ")", base="development", tool="PowerShell")


class RequestBodyTests(Base):
    def _body(self, name, text):
        path = os.path.join(TMP, name)
        with open(path, "w") as f:
            f.write(text)
        return path

    def _write_call(self, path):
        return " ".join(["gh", "api", "-X", "PUT", "repos/o/r/contents/f.txt", "--input", path])

    def test_destination_in_the_body_is_checked(self):
        ok = self._body("body_ok.json", json.dumps({"branch": "feature-x"}))
        bad = self._body("body_bad.json", json.dumps({"branch": "x-" + "production"}))
        self.allow(self._write_call(ok))
        self.deny(self._write_call(bad))

    def test_file_backed_call_must_be_alone(self):
        ok = self._body("body_alone.json", json.dumps({"branch": "feature-x"}))
        self.deny("cp a.json b.json; " + self._write_call(ok))
        gql = " ".join(["gh", "api", "graphql", "--input", ok])
        self.deny("cp a.json b.json; " + gql)

    def test_plain_rest_with_a_body_file_may_be_compound(self):
        body = self._body("body_plain.json", json.dumps({"body": "text"}))
        call = " ".join(["gh", "api", "-X", "POST", "repos/o/r/issues/5/comments", "--input", body])
        self.allow(call + " && echo ok")

    def test_windows_separators_in_a_rest_body_path(self):
        """An unquoted `dir\\file` path: the shell parse drops the backslash, the raw text keeps it."""
        d = os.path.join(TMP, "wbody")
        os.makedirs(d, exist_ok=True)
        with open(os.path.join(d, "ok.json"), "w") as f:
            f.write(json.dumps({"branch": "feature-x"}))
        with open(os.path.join(d, "bad.json"), "w") as f:
            f.write(json.dumps({"branch": "x-" + "production"}))
        with open(os.path.join(d, "plain.json"), "w") as f:
            f.write(json.dumps({"body": "text"}))
        self.allow(self._write_call("wbody\\ok.json"))
        self.deny(self._write_call("wbody\\bad.json"))
        call = " ".join(["gh", "api", "-X", "POST", "repos/o/r/issues/5/comments", "--input", "wbody\\plain.json"])
        self.allow(call + " && echo ok")

    def test_every_readable_body_path_is_checked(self):
        """A safe decoy at the parsed path does not hide a bad body at the raw path, and the reverse."""
        d = os.path.join(TMP, "dbody")
        os.makedirs(d, exist_ok=True)
        good, bad = json.dumps({"branch": "feature-x"}), json.dumps({"branch": "x-" + "production"})
        for parsed, raw in ((good, bad), (bad, good)):
            with open(os.path.join(TMP, "dbodyb.json"), "w") as f:  # what `dbody\b.json` parses to
                f.write(parsed)
            with open(os.path.join(d, "b.json"), "w") as f:  # what the raw text names
                f.write(raw)
            self.deny(self._write_call("dbody\\b.json"))
            gql = " ".join(["gh", "api", "graphql", "--input", "dbody\\b.json"])
            with open(os.path.join(d, "b.json"), "w") as f:
                f.write(json.dumps({"query": "mutation{" + MERGE_WORD + "PullRequest(input:{}){id}}"}))
            self.deny(gql)

    def test_unquoted_heredoc_body_is_scanned(self):
        self.deny("cat > n.md <<EOF\n$(" + merge_cmd() + ")\nEOF", base="master")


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


SHA40 = "a" * 40
SUBJECT = "'Hardening, tracked under #26462 (#26464)'"


class FalsePositiveTests(Base):
    """Safe commands that mention the merge word only as data, or quote punctuation, are allowed."""

    def full(self, method):
        return merge_cmd("26464", method, ["-R", "hmislk/hmis", "--match-head-commit", HEAD,
                                           "--subject", SUBJECT, "--body-file", "/home/x/body.txt"])

    def test_quoted_subject_squash_and_merge(self):
        for m in ("--squash", "--" + MERGE_WORD, "--rebase"):
            self.allow(self.full(m), base="development")
            self.deny(self.full(m), base="master")
            self.deny(self.full(m), gh=GH_FAIL)
            self.deny(self.full(m), gh=GH_EMPTY)

    def test_quoted_values_never_hide_syntax(self):
        c = merge_cmd("5", "--squash")
        for extra in ("--subject \"$(id)\"", "--subject \"`id`\"", "--subject x(y", "--subject 'a'; echo hi",
                      "--subject 'a' && echo hi", "--subject \"a\\\"b\" | cat", "--admin", "--auto",
                      "--subject 'x' --admin", "--subject=x --auto", "--body-file $F", "--subject 'unclosed"):
            self.deny(c + " " + extra, base="development")

    def test_merge_word_in_data_argument(self):
        w = MERGE_WORD
        for c in ("node ~/.claude/hooks/devhub-mcp-call.js claim_task '{\"notes\":\"the %s was slow\"}'" % w,
                  "for h in a b; do node ~/.claude/hooks/devhub-mcp-call.js send_message "
                  "\"$(jq -n --arg to $h '{to:$to,text:\"PR 5 %sd, %s done\"}')\"; done" % (w, w),
                  "echo \"the %s was slow\" $X" % w,
                  "X=$(date); echo \"%s $X\"" % w):
            self.allow(c)

    def test_field_names_with_merge_prefix(self):
        for c in ("gh pr view 26458 --json %sStateStatus" % MERGE_WORD,
                  "gh pr view 5 --json state,%sCommit" % MERGE_WORD,
                  "SHA=$(gh pr view 5 --json headRefOid -q .headRefOid); gh pr view 5 --json %sable" % MERGE_WORD):
            self.allow(c)

    def test_gh_api_read_in_loops(self):
        p = "repos/hmislk/hmis/commits/%s/check-runs" % SHA40
        self.allow("until [ \"$(gh api %s --jq '.check_runs|length')\" -gt 0 ]; do sleep 5; done" % p)
        self.allow("for s in 1 2; do gh api %s --jq '.check_runs[]|.name' ; X=$(date); echo $X; done" % p)

    def test_inline_code_with_variable_and_merge_word(self):
        w = MERGE_WORD
        for c in ("node -e \"$V\"; echo %s" % w, "python3 -c \"$C\" %s" % w, "ruby -e \"$C\" %s" % w,
                  "perl -e \"$C\"; echo %s" % w, "php -r \"$C\" %s" % w, "bash -c \"$C\" %s" % w,
                  "node --eval \"$V\" %s" % w, "node -p \"$V\" %s" % w):
            self.deny(c)
        self.allow("node x.js '{\"notes\":\"%s\"}'" % w)

    def test_still_refused(self):
        w = MERGE_WORD
        for c in ("gh pr $X 5 --squash", "X=%s; gh pr $X 5" % w, "gh api $P -X PUT", "$X pr %s 5 --squash" % w,
                  "C='gh pr %s 5 --squash'; bash -c \"$C\"" % w, "C='gh pr %s 5'; eval $C" % w,
                  "gh api $(echo repos/o/r/pulls/5/%s) -X PUT" % w, "gh pr $(echo %s) 5 --squash" % w,
                  "node x.js \"$(gh pr %s 5 --squash)\"" % w, "node x.js \"$(gh api $P -X PUT)\"",
                  "echo \"$(gh pr $X 5)\" %s" % w, "node x.js \"$($X pr %s 5)\"" % w,
                  "node x.js \"$(gh api -X PUT repos/o/r/pulls/5/%s)\"" % w,
                  "gh api graphql -f query='mutation{%sPullRequest(input:{pullRequestId:\"x\"}){id}}'" % w,
                  "git add -A", "git add .", "git push --force origin x", "ssh h 'grep x domain.xml'"):
            self.deny(c)
        self.deny("gh api -X PUT repos/o/r/pulls/5/%s" % MERGE_WORD, base="development")

    def test_file_named_like_a_shell_is_not_a_shell(self):
        self.allow("S=/x; cat $S/cmd.txt | head -2; gh pr comment 5 --body-file $S/r.md")
        self.deny("S=/x; cmd /c x; gh pr comment 5 --body-file $S/r.md")

    def test_program_from_variable_with_word_from_data(self):
        """The program comes from a variable; the word reaches it through an assignment, a file or printf -v."""
        w = MERGE_WORD
        api = "api -X PUT repos/o/r/pulls/5/"
        for c in ("G=gh; M=%sd; $G pr ${M%%d} 5 --admin" % w,
                  "M=%sd; $(which gh) pr ${M%%d} 5 --admin" % w,
                  "G=g;H=h; M=%sable; $G$H pr ${M%%able} 5 --admin" % w,
                  "G=g;H=h; M=%sable; $G$H %s${M%%able}" % (w, api),
                  "G=g; H=h; echo $'\\'' $($G$H pr %s 5 --admin) '" % w,
                  "G=g; H=h; echo $'\\'' $($G$H %s%s) '" % (api, w),
                  "G=g; H=h; echo %s > f; $G$H pr $(cat f) 5 --admin" % w,
                  "G=g; H=h; printf -v M %s; $G$H pr $M 5 --admin" % w,
                  "G=g; H=h; printf -v M %s; $G$H %s$M" % (w, api)):
            self.deny(c)


class MergeGateTests(Base):
    """#26695: a development merge needs a signed REV OK on the head sha."""

    def gate(self, prjson, **kw):
        return run(merge_cmd("40"), extra_env={"PRJSON": prjson}, **kw)

    def test_allow_rev_ok_on_head(self):
        for line in ("REV OK %s — Reviewer" % HEAD[:10], "REV OK %s - Reviewer (code)" % HEAD,
                     "**REV OK %s – Reviewer**" % HEAD[:12].upper()):
            rc, err = self.gate(pr_json(comments=[("2026-12-08T10:00:00Z", "Checked.\n" + line)]))
            self.assertEqual(rc, 0, "%s: %s" % (line, err))
        rc, err = self.gate(pr_json(reviews=[("2026-12-08T10:00:00Z", "REV OK %s — Reviewer" % HEAD[:10])]))
        self.assertEqual(rc, 0, err)

    def test_refuse_no_rev_ok(self):
        for body in ("Looks good", "REV OK — Reviewer", "REV OK %s" % HEAD[:10], "REV OK %s — " % HEAD[:10],
                     "REV OK %s — Reviewer" % HEAD[:9], "text REV OK %s — Reviewer" % HEAD[:10]):
            rc, err = self.gate(pr_json(comments=[("2026-12-08T10:00:00Z", body)]))
            self.assertEqual(rc, 2, body)
            self.assertIn("REV OK %s" % HEAD[:10], err)
        rc, err = self.gate(pr_json())
        self.assertEqual(rc, 2)
        # The member name must be on the same line, not taken from the next line.
        rc, err = self.gate(pr_json(comments=[("2026-12-08T10:00:00Z", "REV OK %s —\nPlease review" % HEAD[:10])]))
        self.assertEqual(rc, 2)
        # Markdown marks after the dash are not a member name.
        rc, err = self.gate(pr_json(comments=[("2026-12-08T10:00:00Z", "**REV OK %s — **" % HEAD[:10])]))
        self.assertEqual(rc, 2)

    def test_allow_bold_signed_rev_ok(self):
        rc, err = self.gate(pr_json(comments=[("2026-12-08T10:00:00Z", "**REV OK %s — Reviewer**" % HEAD[:10])]))
        self.assertEqual(rc, 0, err)

    def test_long_mark_prefix_is_fast(self):
        # A long run of quote/emphasis marks must not make the regex slow (no nested repeat).
        import time
        import importlib.util
        spec = importlib.util.spec_from_file_location("session_guard", HOOK)
        guard = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(guard)
        body = ("*" * 5000 + "\n") * 20 + "> " * 3000
        start = time.time()
        self.assertEqual(guard.REV_OK.findall(body), [])
        self.assertIsNone(guard.REV_CHG.search(body))
        self.assertLess(time.time() - start, 1.0)

    def test_refuse_rev_ok_on_older_head(self):
        rc, err = self.gate(pr_json(comments=[("2026-12-08T10:00:00Z", "REV OK %s — Reviewer" % OLD[:10])]))
        self.assertEqual(rc, 2)
        self.assertIn("older commit does not count", err)

    def test_refuse_rev_chg_after_last_rev_ok(self):
        ok = ("2026-12-08T10:00:00Z", "REV OK %s — Reviewer" % HEAD[:10])
        chg = ("2026-12-08T11:00:00Z", "REV CHG %s — Reviewer: fix the null check" % HEAD[:10])
        rc, err = self.gate(pr_json(comments=[ok, chg]))
        self.assertEqual(rc, 2)
        self.assertIn("REV CHG", err)
        rc, err = self.gate(pr_json(comments=[ok], reviews=[chg]))
        self.assertEqual(rc, 2)
        # A REV CHG before the last REV OK does not block.
        later_ok = ("2026-12-08T12:00:00Z", "REV OK %s — Reviewer" % HEAD[:10])
        rc, err = self.gate(pr_json(comments=[ok, chg, later_ok]))
        self.assertEqual(rc, 0, err)

    def test_rev_ok_only_from_trusted_authors(self):
        line = "REV OK %s — Reviewer" % HEAD[:10]
        for assoc in ("NONE", "CONTRIBUTOR", "FIRST_TIMER", "FIRST_TIME_CONTRIBUTOR", 5, None):
            rc, err = self.gate(pr_json(comments=[("2026-12-08T10:00:00Z", line, assoc)]))
            self.assertEqual(rc, 2, assoc)
            rc, err = self.gate(pr_json(reviews=[("2026-12-08T10:00:00Z", line, assoc)]))
            self.assertEqual(rc, 2, assoc)
        for assoc in ("OWNER", "MEMBER", "COLLABORATOR"):
            rc, err = self.gate(pr_json(comments=[("2026-12-08T10:00:00Z", line, assoc)]))
            self.assertEqual(rc, 0, err)
        # A missing authorAssociation is untrusted.
        raw = json.loads(pr_json(comments=[("2026-12-08T10:00:00Z", line)]))
        del raw["comments"][0]["authorAssociation"]
        rc, err = self.gate(json.dumps(raw))
        self.assertEqual(rc, 2)

    def test_rev_chg_from_untrusted_author_still_blocks(self):
        ok = ("2026-12-08T10:00:00Z", "REV OK %s — Reviewer" % HEAD[:10])
        chg = ("2026-12-08T11:00:00Z", "REV CHG %s — Someone: no" % HEAD[:10], "NONE")
        rc, err = self.gate(pr_json(comments=[ok, chg]))
        self.assertEqual(rc, 2)
        self.assertIn("REV CHG", err)

    def test_fail_closed_when_pr_cannot_be_read(self):
        for bad in ("garbage", json.dumps({"comments": []}),
                    json.dumps({"headRefOid": "xyz", "comments": []}),
                    json.dumps({"headRefOid": HEAD, "comments": "x"}),
                    json.dumps({"headRefOid": HEAD, "comments": [{"createdAt": 5, "body": "REV OK"}]})):
            rc, err = self.gate(bad)
            self.assertEqual(rc, 2, bad)
        # A missing or null comments/reviews list is unreadable, not empty.
        ok_line = [{"createdAt": "2026-12-08T10:00:00Z", "body": "REV OK %s — Reviewer" % HEAD[:10],
                    "authorAssociation": "MEMBER"}]
        for bad in (json.dumps({"headRefOid": HEAD, "comments": ok_line}),
                    json.dumps({"headRefOid": HEAD, "comments": ok_line, "reviews": None})):
            rc, err = self.gate(bad)
            self.assertEqual(rc, 2, bad)
        # A REV line without a time cannot be ordered.
        for body in ("REV OK %s — Reviewer" % HEAD[:10], "REV CHG — Reviewer"):
            no_time = json.dumps({"headRefOid": HEAD, "comments": ok_line,
                                  "reviews": [{"submittedAt": None, "body": body,
                                                     "authorAssociation": "MEMBER"}]})
            rc, err = self.gate(no_time)
            self.assertEqual(rc, 2, body)
        # A record without a REV line may have no time.
        rc, err = self.gate(json.dumps({"headRefOid": HEAD, "comments": ok_line,
                                        "reviews": [{"submittedAt": None, "body": "pending"}]}))
        self.assertEqual(rc, 0, err)
        rc, err = self.gate(PR_OK, gh=GH_FAIL)
        self.assertEqual(rc, 2)
        rc, err = self.gate(PR_OK, gh=GH_EMPTY)
        self.assertEqual(rc, 2)

    def cr(self, status, prjson=PR_OK):
        return run(merge_cmd("40"), extra_env={"PRJSON": prjson, "CRSTATUS": status})

    def test_match_head_commit_required(self):
        m = "--match-head-commit"
        for cmd in (merge_cmd("40", match=False), merge_cmd("40", extra=[m, OLD]),
                    merge_cmd("40", extra=[m, HEAD[:6]]), merge_cmd("40", extra=["%s=zzzzzzzz" % m])):
            rc, err = run(cmd, extra_env={"PRJSON": PR_OK})
            self.assertEqual(rc, 2, cmd)
            self.assertIn("--match-head-commit", err)
        for cmd in (merge_cmd("40"), merge_cmd("40", extra=[m, HEAD[:7]]), merge_cmd("40", extra=["%s=%s" % (m, HEAD)])):
            rc, err = run(cmd, extra_env={"PRJSON": PR_OK})
            self.assertEqual(rc, 0, err)

    def test_cr_completed_allowed(self):
        rc, err = self.cr("ok")
        self.assertEqual(rc, 0, err)
        # Context match is case-insensitive.
        rc, err = self.cr(json.dumps({"statuses": [{"context": "other", "state": "failure", "description": "x"},
                                                   {"context": "coderabbitai", "state": "success",
                                                    "description": "Review completed"}]}))
        self.assertEqual(rc, 0, err)

    def test_cr_not_completed_refused(self):
        for st in (json.dumps({"statuses": [{"context": "CodeRabbit", "state": "success",
                                             "description": "Review rate limited"}]}),
                   json.dumps({"statuses": [{"context": "CodeRabbit", "state": "pending",
                                             "description": "Review completed"}]}),
                   json.dumps({"statuses": [{"context": "ci", "state": "success", "description": "ok"}]}),
                   json.dumps({"statuses": []}), "{}", "garbage"):
            rc, err = self.cr(st)
            self.assertEqual(rc, 2, st)
            self.assertIn("CodeRabbit has not completed", err)

    def test_cr_skipped_comment_allowed(self):
        rev = ("2026-12-08T10:00:00Z", "REV OK %s — Reviewer" % HEAD[:10])
        rc, err = self.cr("{}", pr_json(comments=[rev, ("2026-12-08T10:01:00Z", "CR skipped: docs only")]))
        self.assertEqual(rc, 0, err)
        rc, err = self.cr("{}", pr_json(comments=[rev, ("2026-12-08T10:01:00Z", "not CR skipped: x")]))
        self.assertEqual(rc, 2)

    def test_cr_skipped_from_untrusted_author_refused(self):
        rev = ("2026-12-08T10:00:00Z", "REV OK %s — Reviewer" % HEAD[:10])
        rc, err = self.cr("{}", pr_json(comments=[rev, ("2026-12-08T10:01:00Z", "CR skipped: docs only", "NONE")]))
        self.assertEqual(rc, 2)
        self.assertIn("CodeRabbit has not completed", err)
        for assoc in ("CONTRIBUTOR", "FIRST_TIMER", None, 5):
            rc, err = self.cr("{}", pr_json(comments=[rev, ("2026-12-08T10:01:00Z", "CR skipped: x", assoc)]))
            self.assertEqual(rc, 2, assoc)
        for assoc in ("OWNER", "MEMBER", "COLLABORATOR"):
            rc, err = self.cr("{}", pr_json(comments=[rev, ("2026-12-08T10:01:00Z", "CR skipped: x", assoc)]))
            self.assertEqual(rc, 0, err)

    def test_cr_lookup_error_refused(self):
        rc, err = self.cr("error")
        self.assertEqual(rc, 2)
        self.assertIn("CodeRabbit has not completed", err)

    def test_other_bases_unchanged(self):
        # A feature-branch base needs no REV line; deploy bases stay refused.
        rc, err = self.gate(pr_json(), base="some-feature")
        self.assertEqual(rc, 0, err)
        rc, err = self.gate(PR_OK, base="rh-production")
        self.assertEqual(rc, 2)


class HardeningBodyTests(Base):
    """A PR that says "hardening, tracked under" must start its body with the CodeRabbit ignore line."""

    TITLE = "fix: hardening, tracked under #1"

    def body_file(self, name, text):
        path = os.path.join(TMP, name).replace("\\", "/")
        with open(path, "w", encoding="utf-8") as f:
            f.write(text)
        return path

    def test_refused_without_the_line(self):
        for sub in ("create", "edit 5"):
            err = self.deny('gh pr %s --title "%s" --body "Some text"' % (sub, self.TITLE))
            self.assertIn("coderabbitai ignore", err)
        self.deny('gh pr create --title "x" --body "hardening, tracked under #1"')
        self.deny('gh pr create -t "%s" -b "text @coderabbitai ignore"' % self.TITLE)
        path = self.body_file("no_line.md", "Some text\n")
        self.deny('gh pr create --title "%s" --body-file %s' % (self.TITLE, path))
        self.deny('gh pr create --title "%s" -F %s' % (self.TITLE, path))

    def test_allowed_with_the_line(self):
        self.allow('gh pr create --title "%s" --body "@coderabbitai ignore\nSome text"' % self.TITLE)
        self.allow('gh pr edit 5 -t "%s" -b "@coderabbitai ignore"' % self.TITLE)
        path = self.body_file("with_line.md", "@coderabbitai ignore\n\nSome text\n")
        self.allow('gh pr create --title "%s" --body-file %s' % (self.TITLE, path))
        self.allow('gh pr edit 5 --title "%s" -F %s' % (self.TITLE, path))

    def test_normal_pr_allowed(self):
        self.allow('gh pr create --title "fix: a normal change" --body "Closes #1"')
        self.allow('gh pr create --title "fix: a normal change" --body-file %s' % self.body_file("plain.md", "Text"))
        self.allow('gh pr edit 5 --title "fix: [WIP] a change?"')

    def test_unreadable_body_on_hardening_title_refused(self):
        self.deny('gh pr create --title "%s" --body-file %s' % (self.TITLE, os.path.join(TMP, "missing.md").replace("\\", "/")))
        self.deny('gh pr create --title "%s" --body-file -' % self.TITLE)
        self.deny('gh pr create --title "%s" --body-file "$BODY_FILE"' % self.TITLE)
        self.deny('gh pr create --title "%s" --body "$(cat x.md)"' % self.TITLE)
        self.deny('gh pr create --title "%s"' % self.TITLE)  # no body given: gh would prompt or fill


class PauseTests(Base):
    """Team pause: a local stub plays the hub (loopback only, no real network)."""
    TOKEN = "test-token-value"
    HOST = ".".join(["127", "0", "0", "1"])

    @classmethod
    def setUpClass(cls):
        import http.server
        import threading
        outer = cls
        cls.hits, cls.auth = [], []
        cls.reply = (200, b'{"paused": false}')
        cls.drip = False

        class H(http.server.BaseHTTPRequestHandler):
            def do_GET(self):
                outer.hits.append(self.path)
                outer.auth.append(self.headers.get("Authorization"))
                code, body = outer.reply
                self.send_response(code)
                self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                if outer.drip:
                    import time
                    try:
                        for i in range(len(body)):
                            self.wfile.write(body[i:i + 1])
                            self.wfile.flush()
                            time.sleep(1)
                    except Exception:
                        pass
                    return
                self.wfile.write(body)

            def log_message(self, *a):
                pass

        cls.srv = http.server.ThreadingHTTPServer((cls.HOST, 0), H)
        threading.Thread(target=cls.srv.serve_forever, daemon=True).start()
        cls.url = "http://%s:%d" % (cls.HOST, cls.srv.server_address[1])

    @classmethod
    def tearDownClass(cls):
        cls.srv.shutdown()
        cls.srv.server_close()

    def setUp(self):
        type(self).hits, type(self).auth = [], []
        self.cache = os.path.join(TMP, "pause-cache-%s.json" % self.id().split(".")[-1])
        if os.path.exists(self.cache):
            os.remove(self.cache)
        self.env = {"DEVHUB_URL": self.url, "DEVHUB_TOKEN": self.TOKEN, "HMIS_SESSION_GUARD_PAUSE_CACHE": self.cache}

    def set_reply(self, code, body):
        type(self).reply = (code, body if isinstance(body, bytes) else json.dumps(body).encode())

    def test_paused_true_denies_risky_commands(self):
        self.set_reply(200, {"paused": True, "scope": "all", "set_by": "Lead", "reason": "release freeze"})
        cmds = ["git push origin feat-x", "git -C . push -u origin feat-x", 'gh pr create --title "t" --body "b"',
                merge_cmd(), "gh workflow run build.yml --ref feat-x"]  # API paths are refused earlier
        for c in cmds:
            os.path.exists(self.cache) and os.remove(self.cache)
            err = self.deny(c, extra_env=self.env)
            self.assertIn("Team PAUSE is on (all, by Lead: release freeze)", err)
            self.assertIn("blocked until the user clears it on the dashboard", err)
        self.assertNotIn(self.TOKEN, err)

    def test_request_uses_bearer_token_and_pause_path(self):
        self.set_reply(200, {"paused": False})
        self.allow("git push origin feat-x", extra_env=self.env)
        self.assertEqual(self.hits, ["/api/pause"])
        self.assertEqual(self.auth, ["Bearer " + self.TOKEN])

    def test_paused_false_allows(self):
        self.set_reply(200, {"paused": False, "scope": None})
        self.allow("git push origin feat-x", extra_env=self.env)
        self.allow('gh pr create --title "t" --body "b"', extra_env=self.env)

    def test_paused_false_keeps_other_checks(self):
        self.set_reply(200, {"paused": False})
        self.deny("git push --force origin feat-x", extra_env=self.env)
        self.deny("git push origin master", extra_env=self.env)

    def test_http_503_is_unknown(self):
        self.set_reply(503, {"paused": None})
        err = self.deny("git push origin feat-x", extra_env=self.env)
        self.assertIn("Team pause state unknown (hub answered HTTP 503)", err)

    def test_http_404_shows_code(self):
        self.set_reply(404, {"error": "not found"})
        err = self.deny("git push origin feat-x", extra_env=self.env)
        self.assertIn("Team pause state unknown (hub answered HTTP 404)", err)

    def test_network_error_says_not_reachable(self):
        env = dict(self.env, DEVHUB_URL="http://%s:1" % self.HOST)
        self.assertIn("Team pause state unknown (hub not reachable)", self.deny("git push origin feat-x", extra_env=env))

    def test_paused_covers_every_sensitive_api_write(self):
        self.set_reply(200, {"paused": True, "scope": "all", "set_by": "Lead", "reason": "freeze"})
        cmds = [
            "gh api -X POST repos/O/R/pulls -f title=t -f head=feat-x -f base=development",
            "gh api -X POST repos/O/R/actions/workflows/build.yml/dispatches -f ref=feat-x",
            "gh api -X POST repos/O/R/dispatches -f event_type=x",
            "gh api -X POST repos/O/R/git/refs -f ref=refs/heads/feat-x -f sha=abc123",
            "gh api -X PATCH repos/O/R/git/refs/heads/feat-x -f sha=abc123",
            "gh api -X PUT repos/O/R/contents/a.txt -f message=m -f content=Zm9v -f branch=feat-x",
            "gh api -X POST repos/O/R/merge-upstream -f branch=feat-x",
        ]
        for c in cmds:
            os.path.exists(self.cache) and os.remove(self.cache)
            err = self.deny(c, extra_env=self.env)
            if not c.endswith("/dispatches -f event_type=x"):  # repository dispatch is refused outright
                self.assertIn("Team PAUSE is on", err, c)

    def test_unpaused_allows_sensitive_api_write(self):
        self.set_reply(200, {"paused": False})
        self.allow("gh api -X POST repos/O/R/pulls -f title=t -f head=feat-x -f base=development", extra_env=self.env)

    def test_paused_get_api_not_checked(self):
        self.set_reply(200, {"paused": True, "scope": "all", "set_by": "x", "reason": "y"})
        self.allow("gh api repos/O/R/pulls", extra_env=self.env)

    def test_paused_null_is_unknown(self):
        self.set_reply(200, {"paused": None})
        self.assertIn("state unknown", self.deny("git push origin feat-x", extra_env=self.env))

    def test_paused_not_boolean_is_unknown(self):
        for v in (0, 1, "false"):
            self.set_reply(200, {"paused": v})
            self.assertIn("state unknown", self.deny("git push origin feat-x", extra_env=self.env))
            self.assertFalse(os.path.exists(self.cache), "non-boolean answer must not be cached")

    def test_slow_drip_answer_is_unknown_within_deadline(self):
        import time
        type(self).drip = True
        try:
            self.set_reply(200, b'{"paused": false}' + b" " * 20)
            t0 = time.monotonic()
            self.assertIn("state unknown", self.deny("git push origin feat-x", extra_env=self.env))
            self.assertLess(time.monotonic() - t0, 8)
            self.assertFalse(os.path.exists(self.cache))
        finally:
            type(self).drip = False

    def test_bad_json_is_unknown(self):
        self.set_reply(200, b"not json")
        self.assertIn("state unknown", self.deny("git push origin feat-x", extra_env=self.env))

    def test_network_error_is_unknown(self):
        env = dict(self.env, DEVHUB_URL="http://%s:1" % self.HOST)  # nothing listens on port 1
        self.assertIn("state unknown", self.deny("git push origin feat-x", extra_env=env))

    def test_no_env_no_check(self):
        self.set_reply(200, {"paused": True, "scope": "all", "set_by": "x", "reason": "y"})
        self.allow("git push origin feat-x", extra_env={"HMIS_SESSION_GUARD_PAUSE_CACHE": self.cache})
        self.assertEqual(self.hits, [])

    def test_settings_file_is_a_source(self):
        settings = os.path.join(TMP, "pause-settings.json")
        with open(settings, "w") as f:
            json.dump({"env": {"DEVHUB_URL": self.url, "DEVHUB_TOKEN": self.TOKEN}}, f)
        self.set_reply(200, {"paused": True, "scope": "member", "set_by": "A", "reason": "r"})
        env = {"HMIS_SESSION_GUARD_SETTINGS": settings, "HMIS_SESSION_GUARD_PAUSE_CACHE": self.cache}
        self.assertIn("Team PAUSE is on (member", self.deny("git push origin feat-x", extra_env=env))

    def test_read_only_commands_not_checked(self):
        self.set_reply(200, {"paused": True, "scope": "all", "set_by": "x", "reason": "y"})
        for c in ("git status", "git log -3", "git fetch origin", "git pull", "gh pr view 5", "gh pr list",
                  "gh issue list", "gh api repos/o/r/pulls/5", "gh run list", "ls"):
            self.allow(c, extra_env=self.env)
        self.assertEqual(self.hits, [])

    def test_cache_hit(self):
        self.set_reply(200, {"paused": False})
        self.allow("git push origin a", extra_env=self.env)
        self.allow("git push origin b", extra_env=self.env)
        self.assertEqual(len(self.hits), 1)
        # A new pause is seen once the cache is gone (here: expired).
        with open(self.cache) as f:
            c = json.load(f)
        c["t"] -= 61
        with open(self.cache, "w") as f:
            json.dump(c, f)
        self.set_reply(200, {"paused": True, "scope": "all", "set_by": "x", "reason": "y"})
        self.deny("git push origin c", extra_env=self.env)
        self.assertEqual(len(self.hits), 2)

    def test_unknown_is_not_cached(self):
        self.set_reply(503, {"paused": None})
        self.deny("git push origin a", extra_env=self.env)
        self.set_reply(200, {"paused": False})
        self.allow("git push origin a", extra_env=self.env)


class PushSizeTests(Base):
    """Pre-push check: env files, more than 10 MB, more than 50 images. Each test uses a temp git repo."""

    def git(self, d, *a):
        subprocess.run(["git", "-C", d, "-c", "user.name=t", "-c", "user.email=t@example.invalid",
                        "-c", "commit.gpgsign=false"] + list(a), check=True, capture_output=True)

    def repo(self, files, base="development", head_ref=None):
        """A repo whose origin/development is the first commit; branch feat-x adds `files` (name -> bytes)."""
        d = tempfile.mkdtemp(prefix="push-size-", dir=TMP)
        subprocess.run(["git", "init", "-q", d], check=True)
        self.git(d, "checkout", "-q", "-b", base or "development")
        with open(os.path.join(d, "a.txt"), "w") as f:
            f.write("a")
        self.git(d, "add", "a.txt")
        self.git(d, "commit", "-q", "-m", "base")
        if base:
            self.git(d, "update-ref", "refs/remotes/origin/" + base, "HEAD")
        if head_ref:
            self.git(d, "symbolic-ref", "refs/remotes/origin/HEAD", "refs/remotes/origin/" + head_ref)
        self.git(d, "checkout", "-q", "-b", "feat-x")
        for name, data in files.items():
            path = os.path.join(d, *name.split("/"))
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "wb") as f:
                f.write(data)
            self.git(d, "add", name)
        self.git(d, "commit", "-q", "-m", "work")
        head = subprocess.run(["git", "-C", d, "rev-parse", "HEAD"], capture_output=True, text=True).stdout.strip()
        return d, head

    def test_new_branch_base_falls_back_to_master(self):
        d, _ = self.repo({"src/B.java": b"class B {}"}, base="master")
        self.allow("git push -u origin feat-x", cwd=d)
        self.allow("git push origin HEAD:new-branch", cwd=d)

    def test_new_branch_base_uses_origin_head(self):
        d, _ = self.repo({"src/B.java": b"class B {}"}, base="main", head_ref="main")
        self.allow("git push -u origin feat-x", cwd=d)

    def test_no_remote_refs_denied(self):
        d, _ = self.repo({"src/B.java": b"class B {}"}, base=None)
        err = self.deny("git push -u origin feat-x", cwd=d)
        self.assertIn("no base branch", err)

    def test_big_add_denied_in_master_only_repo(self):
        d, _ = self.repo({"big.bin": os.urandom(11 * 1024 * 1024)}, base="master")
        self.deny("git push -u origin feat-x", cwd=d)

    def test_small_push_ok(self):
        d, _ = self.repo({"src/B.java": b"class B {}"})
        self.allow("git push origin feat-x", cwd=d)

    def test_up_to_date_push_ok(self):
        d, head = self.repo({"src/B.java": b"class B {}"})
        self.git(d, "update-ref", "refs/remotes/origin/feat-x", head)
        self.allow("git push origin feat-x", cwd=d)
        self.allow("git push origin HEAD", cwd=d)
        self.allow("git push", cwd=d)
        self.git(d, "checkout", "-q", "development")
        self.allow("git push origin development", cwd=d)

    def test_refspec_forms(self):
        d, head = self.repo({"src/B.java": b"class B {}"})
        # new remote branch, src:dst
        self.allow("git push origin HEAD:new-branch", cwd=d)
        self.allow("git push origin feat-x:new-branch", cwd=d)
        self.allow("git push origin refs/heads/feat-x:refs/heads/new-branch", cwd=d)
        # redirections are not refspecs
        self.allow("git push origin HEAD:new-branch 2>&1 | tail -4", cwd=d)
        self.allow("git push 2>&1", cwd=d)
        # existing remote branch, up to date
        self.git(d, "update-ref", "refs/remotes/origin/feat-x", head)
        self.allow("git push origin HEAD:feat-x", cwd=d)
        self.allow("git push origin refs/heads/feat-x:refs/heads/feat-x", cwd=d)
        # bare push, upstream is origin/development, branch name differs
        self.git(d, "config", "branch.feat-x.remote", "origin")
        self.git(d, "config", "branch.feat-x.merge", "refs/heads/development")
        self.allow("git push", cwd=d)
        # rules still apply through src:dst
        self.deny("git push origin HEAD:master", cwd=d)
        self.deny("git push origin +HEAD:new-branch", cwd=d)

    def test_refspec_env_file_denied(self):
        d, _ = self.repo({".env": b"x=1"})
        self.deny("git push origin HEAD:new-branch 2>&1 | tail -4", cwd=d)
        self.deny("git push origin refs/heads/feat-x:refs/heads/new-branch", cwd=d)

    def test_delete_branch_with_env_allowed(self):
        d, _ = self.repo({".env": b"x=1", "big.bin": os.urandom(11 * 1024 * 1024)})
        self.allow("git push origin --delete feat-x", cwd=d)
        self.allow("git push -d origin feat-x", cwd=d)
        self.allow("git push origin :feat-x", cwd=d)
        self.deny("git push origin feat-x", cwd=d)

    def test_mixed_delete_and_push_checks_the_push(self):
        d, _ = self.repo({".env": b"x=1"})
        self.deny("git push origin --delete old-x HEAD:new-branch", cwd=d)
        self.deny("git push origin :old-x HEAD:new-branch", cwd=d)
        d, _ = self.repo({"a.txt": b"x"})
        self.allow("git push origin --delete old-x HEAD:new-branch", cwd=d)
        self.allow("git push origin :old-x HEAD:new-branch", cwd=d)

    def test_env_file_denied(self):
        d, _ = self.repo({".env": b"x=1"})
        self.assertIn("env file", self.deny("git push origin feat-x", cwd=d))

    def test_env_local_in_subfolder_denied(self):
        d, _ = self.repo({"conf/deep/.env.local": b"x=1"})
        self.deny("git push origin feat-x", cwd=d)

    def test_env_named_files_not_env(self):
        d, _ = self.repo({"conf/env.txt": b"x", "conf/.envrc": b"x"})
        self.allow("git push origin feat-x", cwd=d)

    def test_large_push_denied(self):
        d, _ = self.repo({"big.bin": os.urandom(11 * 1024 * 1024)})
        self.assertIn("MB", self.deny("git push origin feat-x", cwd=d))

    def test_51_images_denied(self):
        d, _ = self.repo({"img/p%d.png" % i: b"p%d" % i for i in range(51)})
        self.assertIn("51 images", self.deny("git push origin feat-x", cwd=d))

    def test_50_images_ok(self):
        d, _ = self.repo({"img/p%d.png" % i: b"p%d" % i for i in range(50)})
        self.allow("git push origin feat-x", cwd=d)

    def test_timeout_denies(self):
        d, _ = self.repo({"src/B.java": b"class B {}"})
        err = self.deny("git push origin feat-x", cwd=d, extra_env={"HMIS_SESSION_GUARD_SIZE_BUDGET": "0.01"})
        self.assertIn("push size check could not run", err)

    def test_inline_size_variable_changes_nothing(self):
        d, head = self.repo({".env": b"x=1"})
        self.deny("HMIS_PUSH_SIZE_OK=%s git push origin feat-x" % head, cwd=d)
        self.deny("git push origin feat-x", cwd=d, extra_env={"HMIS_PUSH_SIZE_OK": head})


if __name__ == "__main__":
    unittest.main(verbosity=1)
