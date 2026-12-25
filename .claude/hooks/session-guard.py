#!/usr/bin/env python3
"""PreToolUse hook (Bash): refuse a few dangerous commands in Claude sessions.

Refused:
  1. gh pr merge, or gh api .../pulls/N/merge and .../merges, when the PR base is
     master, staging, production, or ends in -production / -staging (-prod, -stg).
     The base comes from `gh pr view --json baseRefName` (gh api for the API path).
     If the base cannot be read (network, auth, parse), the merge is refused too
     (fail closed). A graphql mergePullRequest / auto-merge mutation is refused.
     A `gh pr merge` into development also needs the merge gate on the PR: a comment or
     review line `REV OK <10+ hex of the head sha> — <member>`, and no `REV CHG` line newer
     than the last such REV OK. If the head sha, comments or reviews cannot be read, the
     merge is refused (fail closed).
  2. git add -A, --all, . (also with git -C, inside && ; | $( ) and bash -c).
  3. git push --force / -f / --force-with-lease / --force-if-includes / +refspec.
     Always refused.
  4. ssh / scp / sftp / rsync commands that read the Payara DB pool settings:
     asadmin get/list-jdbc* on property/password/jdbc-connection-pool, or any
     use of domain.xml. Ordinary ssh is not touched.

Merges use an allow-list: one literal `gh pr merge` command is checked against the PR base;
any other command that mentions gh and merge is refused. Unreadable input is refused.

Deny = exit 2 with the reason on stderr (same as public-guard.py). The message
never echoes the command. A failed merge-base lookup is refused (fail closed).

  5. Team pause: while the hub says the team pause is on (or its state cannot be read), a command that
     pushes, merges, creates a PR or runs a workflow is refused. Only when DEVHUB_URL and DEVHUB_TOKEN are
     set (environment, else the env block of ~/.claude/settings.json). One GET /api/pause, 3 s timeout,
     result cached 60 s in the user temp dir. Without those variables nothing changes.
     The pause is advisory: GitHub MCP merge tools are not checked. A hub answer of HTTP 404 (no /api/pause
     yet) or any other error blocks too, and the message shows the HTTP code. Merge this only after the hub
     serves /api/pause (dev-hub PR 194).

Applies to Claude Code Bash and PowerShell calls.
Env for tests: HMIS_SESSION_GUARD_GH = gh binary or command line (default gh);
HMIS_SESSION_GUARD_SETTINGS = settings file for the hub variables; HMIS_SESSION_GUARD_PAUSE_CACHE = cache file.
Tests: .claude/hooks/test_session_guard.py. Policy: developer_docs/rules/git.md
"""
import hashlib
import json
import os
import posixpath
import re
import shlex
import shutil
import subprocess
import sys
import tempfile
import threading
import time
import urllib.error
import urllib.parse
import urllib.request

DEPLOY_BASE = re.compile(r"^(?:master|staging|production|.+-(?:production|staging|prod|stg))$", re.I)
# The private team tool repo is the only repo where a merge to master is allowed (explicit -R or URL only).
DEVHUB_REPO = re.compile(r"^(?:(?:https://)?github\.com/)?buddhika75/dev-hub$", re.I)
# The public wiki repo (no PRs): push only, never a merge. The remote URL must match exactly.
WIKI_REMOTE = re.compile(r"^(?:https://github\.com/|ssh://git@github\.com/|git@github\.com:)hmislk/hmis\.wiki(?:\.git)?$", re.I)
PR_URL = re.compile(r"^https://github\.com/([\w.-]+/[\w.-]+)/pull/\d+$", re.I)
WRAPPERS = {"sudo", "env", "command", "exec", "time", "nice", "nohup", "builtin", "xargs"}
WRAPPER_ARG_OPTS = {"sudo": {"-u", "-g", "-C", "-h", "-p", "-r", "-t", "-U"}, "env": {"-u", "-C"},
                    "nice": {"-n"}, "xargs": {"-I", "-n", "-P", "-L", "-d", "-s"}}
SHELLS = {"bash", "sh", "zsh", "dash", "ksh"}
PS_SHELLS = {"pwsh", "powershell"}
EVALS = {"eval", "iex", "invoke-expression"}
REMOTE = {"ssh", "scp", "sftp", "rsync"}
GIT_OPT_ARG = {"-C", "-c", "--git-dir", "--work-tree", "--namespace", "--exec-path", "--super-prefix"}
PUNCT = set(";&|()<>")
ASSIGN = re.compile(r"^[A-Za-z_][A-Za-z0-9_]*=")

MSG_MERGE = ("Merges to deploy branches (master, *-production, *-staging) are the user's decision. "
             "Do not merge them from a session; ask the user, or use the scheduled-merge skill. "
             "Merges into development follow the merge gate.")
MSG_BASE = ("session-guard hook: could not check the base branch of this merge (lookup failed), "
            "so it is refused. Retry the command. If it keeps failing, check gh auth and network.")
MSG_NO_GH = "session-guard hook: gh not found; merges cannot be checked, so this merge is refused. Install gh or fix PATH."
MSG_ADD = ("session-guard hook: `git add -A`, `--all` and `.` are refused. "
           "Stage explicit paths: `git add path/one path/two`. See developer_docs/rules/git.md.")
MSG_ALIAS = "session-guard hook: git -c alias.* is refused. Use the git command itself."
MSG_PUSH = ("session-guard hook: pushing to a deploy branch (master, *-production, *-staging) is the user's decision. "
            "Push a feature branch and open a PR, or ask the user.")
MSG_FORCE = ("session-guard hook: force push is refused. Push normally, or ask the user.")
MSG_SSH = ("session-guard hook: reading app-server DB pool settings over ssh is refused. "
           "Do not read domain.xml or asadmin pool/property/password values. Ask the user.")


MSG_DYNAMIC = ("session-guard hook: this command takes a program name, a gh subcommand, an API path or a "
               "destination from a variable or substitution, so it cannot be checked and is refused. "
               "Write the literal command, or run the gh command alone with literal values.")
MSG_GQL = ("session-guard hook: this GraphQL call could change a protected branch or merge a pull request, "
           "and it cannot be checked, so it is refused. Write the literal query with fixed values, or ask the user.")
MSG_MCP = ("session-guard hook: this GitHub tool call targets a protected branch, or its target could not be "
           "checked, so it is refused. Ask the user.")

MSG_FORM = ("session-guard hook: a merge must be one literal command: `gh pr merge <number|url|branch>` "
            "with one of --merge, --squash or --rebase, and optionally --match-head-commit, -R, --delete-branch. "
            "No shell syntax, no wrapper, no --admin, no --auto. Use a literal sha, not a variable. "
            "For prose, use --body-file or a quoted heredoc (<<'EOF'). Write one literal gh pr merge command.")
MSG_HARDENING = ("session-guard hook: a PR that says \"hardening, tracked under\" must start its body with "
                 "`@coderabbitai ignore` (developer_docs/rules/security.md), so CodeRabbit posts nothing in public. "
                 "The body could not be read or does not start with that line. Put the line first, in a literal "
                 "--body or in a --body-file that exists.")
MSG_ALONE_GQL = ("session-guard hook: this GraphQL call reads a file that could change before gh reads it, "
                 "so it must be the only command on the line. Run it on its own.")
MSG_ALONE_REST = ("session-guard hook: this API call reads a body file that could change before gh reads it, "
                  "so it must be the only command on the line. Run it on its own.")
MSG_PAUSE_UNKNOWN = ("Team pause state unknown (%s); push/merge/deploy blocked. "
                     "Retry when the hub answers.")
MSG_UNKNOWN = "session-guard hook: unknown gh command, so it cannot be checked and is refused. Use a built-in gh command."
MSG_ALIAS_GH = "session-guard hook: gh alias set/import with merge or api in the expansion is refused."

GH_TOP = {"alias", "api", "attestation", "auth", "browse", "cache", "codespace", "completion", "config",
          "extension", "gist", "gpg-key", "issue", "label", "org", "pr", "project", "release", "repo",
          "ruleset", "run", "search", "secret", "ssh-key", "status", "variable", "workflow", "help",
          "version", "licenses", "agent-task", "copilot", "preview", "skill"}
TRANSPARENT = {"sudo", "env", "command", "exec", "time", "nice", "nohup", "builtin", "xargs", "timeout",
               "if", "then", "do", "else", "elif", "while", "until", "!", "{", "setsid", "stdbuf", "ionice",
               "doas", "watch", "flock", "&", "foreach-object", "foreach", "invoke-command", "start-job", "%"}
EXEC_TOKENS = SHELLS | {"pwsh", "powershell", "cmd", "eval", "iex", "invoke-expression", "source",
                        "start-process", "saps", "start", "python", "python3", "node", "perl", "ruby", "php"}
DYN_CHARS = set("$`{}*?[]~")
STRICT_OK = False

GH_GLOBAL_VAL = {"-R", "--repo", "--hostname"}
API_FLAG_VAL = {"-X", "--method", "-H", "--header", "-f", "-F", "--field", "--raw-field", "--input",
                "--jq", "-q", "-t", "--template", "--hostname", "--cache", "-p", "--preview"}
GQL_BLOCKED = re.compile(r"createRef|deleteRef|updateBranchProtectionRule|deleteBranchProtectionRule|mergePullRequest|enablePullRequestAutoMerge|mergeBranch|updateRefs?|"
                         r"createCommitOnBranch|updatePullRequestBranch", re.I)
DYNAMIC_PROG = re.compile(
    r"(?:^|[;&|(\n])\s*(?:[A-Za-z_]\w*=\S*\s+)*(?:\.\s+)?[\"']?(?:\$\{?\w+\}?|\$\([^)]*\)|`[^`]*`|\(\s*\$\{?\w+\}?\s*\))+[\"']?(?=\s|$|[;&|)])")


class Deny(Exception):
    pass


RISKY = [False]  # set when the command pushes, merges, creates a PR or runs a workflow
PAUSE_TTL = 60.0  # seconds a hub answer is reused


def hub_settings():
    """(url, token) of the hub from the environment, else the env block of the user settings file; or None."""
    url, token = os.environ.get("DEVHUB_URL"), os.environ.get("DEVHUB_TOKEN")
    if not (url and token):
        path = os.environ.get("HMIS_SESSION_GUARD_SETTINGS") or \
            os.path.join(os.path.expanduser("~"), ".claude", "settings.json")
        try:
            with open(path, encoding="utf-8-sig") as f:
                env = json.load(f).get("env") or {}
            url, token = url or env.get("DEVHUB_URL"), token or env.get("DEVHUB_TOKEN")
        except Exception:
            pass
    if isinstance(url, str) and isinstance(token, str) and url.strip() and token.strip():
        return url.strip().rstrip("/"), token.strip()
    return None


def pause_cache_file(url, token):
    path = os.environ.get("HMIS_SESSION_GUARD_PAUSE_CACHE")
    if path:
        return path
    key = hashlib.sha256((url + "\0" + token).encode("utf-8")).hexdigest()[:16]
    return os.path.join(tempfile.gettempdir(), "hmis-session-guard-pause-%s.json" % key)


PAUSE_TIMEOUT = 3.0  # seconds for the whole hub request
LAST_PAUSE_ERR = ["hub not reachable"]


def fetch_pause(url, token):
    """The pause state dict from the hub, or None when it cannot be read (network, HTTP error, bad JSON).
    LAST_PAUSE_ERR[0] says why: the HTTP code, or "hub not reachable"."""
    LAST_PAUSE_ERR[0] = "hub not reachable"
    req = urllib.request.Request(url + "/api/pause", headers={"Authorization": "Bearer " + token,
                                                              "Accept": "application/json"})
    out = {}

    def work():
        try:
            with urllib.request.urlopen(req, timeout=PAUSE_TIMEOUT) as r:
                out["st"] = json.loads(r.read(65536).decode("utf-8", errors="replace"))
        except urllib.error.HTTPError as e:
            out["err"] = "hub answered HTTP %d" % e.code
        except Exception:
            pass

    # One total deadline for connect, headers and body: a slow-drip answer is "unknown", not a long wait.
    t = threading.Thread(target=work, daemon=True)
    t.start()
    t.join(PAUSE_TIMEOUT)
    if t.is_alive():
        return None
    if "err" in out:
        LAST_PAUSE_ERR[0] = out["err"]
        return None
    st = out.get("st")
    return st if isinstance(st, dict) else None


def pause_state(url, token):
    """Cached (60 s) pause state. Only a definite true/false answer is cached."""
    path = pause_cache_file(url, token)
    try:
        with open(path, encoding="utf-8") as f:
            c = json.load(f)
        if isinstance(c, dict) and isinstance(c.get("state"), dict) and 0 <= time.time() - float(c["t"]) < PAUSE_TTL \
                and isinstance(c["state"].get("paused"), bool):
            return c["state"]
    except Exception:
        pass
    st = fetch_pause(url, token)
    if isinstance(st, dict) and isinstance(st.get("paused"), bool):
        try:
            with open(path, "w", encoding="utf-8") as f:
                json.dump({"t": time.time(), "state": st}, f)
        except Exception:
            pass
    return st


def pause_text(v):
    return re.sub(r"\s+", " ", str(v if v is not None else "-"))[:200]


def check_pause():
    """Refuse a risky command while the team pause is on, or its state is unknown. No hub variables: no check."""
    hub = hub_settings()
    if hub is None:
        return
    st = pause_state(*hub)
    paused = st.get("paused") if isinstance(st, dict) else None
    if paused is False:
        return
    if paused is True:
        raise Deny("Team PAUSE is on (%s, by %s: %s). Push, merge, deploy and production work are blocked "
                   "until the user clears it on the dashboard."
                   % (pause_text(st.get("scope")), pause_text(st.get("set_by")), pause_text(st.get("reason"))))
    raise Deny(MSG_PAUSE_UNKNOWN % (LAST_PAUSE_ERR[0] if st is None else "hub answer not usable"))


def tokenize(cmd, ps=False, posix=True):
    """Return a list of segments, each a list of tokens. Raises ValueError if unparsable.
    ps=True reads PowerShell syntax: the backtick is an escape, not command substitution."""
    cmd = cmd.replace("\\\n", "")
    if ps:
        cmd = re.sub(r"`(.)", r"\1", cmd, flags=re.S)
        cmd = cmd.replace("$(", " ; ( ")
    else:
        cmd = cmd.replace("$(", " ; ( ").replace("`", " ; ").replace("<(", " ; ( ")
    lex = shlex.shlex(cmd, posix=posix, punctuation_chars=True)
    lex.whitespace_split = True
    lex.commenters = ""
    segs, cur = [], []
    for tok in lex:
        if tok and set(tok) <= PUNCT:
            if cur:
                segs.append(cur)
            cur = []
        else:
            cur.append(tok)
    if cur:
        segs.append(cur)
    return segs


def split_prefix(seg):
    """Strip env assignments and wrappers. Return (env dict, tokens)."""
    env, i = {}, 0
    while i < len(seg):
        t = seg[i]
        if ASSIGN.match(t):
            k, _, v = t.partition("=")
            env[k] = v
            i += 1
        elif os.path.basename(t) in WRAPPERS:
            w = os.path.basename(t)
            i += 1
            while i < len(seg) and seg[i].startswith("-"):
                i += 2 if seg[i] in WRAPPER_ARG_OPTS.get(w, ()) else 1
            while w == "env" and i < len(seg) and ASSIGN.match(seg[i]):
                k, _, v = seg[i].partition("=")
                env[k] = v
                i += 1
        else:
            break
    return env, seg[i:]


def git_parts(args):
    """args after `git`. Return (subcommand, rest)."""
    i = 0
    while i < len(args) and args[i].startswith("-"):
        if args[i] == "-c" and i + 1 < len(args) and args[i + 1].lower().startswith("alias."):
            raise Deny(MSG_ALIAS)
        if args[i].lower().startswith("-calias."):
            raise Deny(MSG_ALIAS)
        i += 2 if args[i] in GIT_OPT_ARG else 1
    if i >= len(args):
        return None, []
    return args[i], args[i + 1:]


def check_add(rest):
    for a in rest:
        if a in ("--all", ".", "./", "-A", "*", "./*", ":/", ":/*", ":/."):
            raise Deny(MSG_ADD)
        if a.startswith("-") and not a.startswith("--") and "A" in a:
            raise Deny(MSG_ADD)


LOOKUP_BUDGET = 14.0  # seconds in total from hook entry; the hook limit is 20
_T0 = [time.monotonic()]
COMPOUND = [False]


def time_left():
    return LOOKUP_BUDGET - (time.monotonic() - _T0[0])


def current_branch(cwd, gitdir=None):
    cmd = ["git"] + (["--git-dir=" + gitdir] if gitdir else []) + ["rev-parse", "--abbrev-ref", "HEAD"]
    left = time_left()
    if left <= 0.5:
        raise Deny(MSG_PUSH)
    try:
        out = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=min(5.0, left), cwd=cwd)
    except subprocess.TimeoutExpired:
        raise Deny(MSG_PUSH)
    except Exception:
        return None
    b = out.stdout.strip() if out.returncode == 0 else ""
    return b if b and b != "HEAD" else None


def protected_name(n):
    return bool(DEPLOY_BASE.match(re.sub(r"^refs/heads/", "", n.strip())))


def git_opts(tokens):
    """Global options (-C, --git-dir) between `git` and its subcommand, from one command's tokens."""
    out = {"C": [], "gitdir": None}
    i = 0
    while i < len(tokens) and os.path.basename(tokens[i].strip("\"'").replace("\\", "/")).lower() not in ("git", "git.exe"):
        i += 1
    i += 1
    while i < len(tokens) and tokens[i].startswith("-"):
        a = tokens[i].strip("\"'")
        val = tokens[i + 1].strip("\"'") if i + 1 < len(tokens) else None
        if a == "-C" and val is not None:
            out["C"].append(val)
            i += 2
        elif a.startswith("--git-dir="):
            out["gitdir"] = a.split("=", 1)[1]
            i += 1
        elif a == "--git-dir" and val is not None:
            out["gitdir"] = val
            i += 2
        else:
            i += 2 if a in GIT_OPT_ARG else 1
    return out


ENV_TAINT = re.compile(r"(?<![\w-])[A-Za-z_]\w*=|(?<![\w-])(?:env|export)(?![\w-])|GH_REPO|GH_HOST|GH_CONFIG_DIR|HOME=|XDG_CONFIG_HOME", re.I)
RAW_CMD = [""]


def devhub_merge_target(repo, pr):
    """True only for an explicit -R/--repo buddhika75/dev-hub, or a full dev-hub PR URL, and only when the
    command line has no env assignment, env wrapper, export or gh/home config variable."""
    if ENV_TAINT.search(RAW_CMD[0]):
        return False
    m = PR_URL.match(pr or "")
    url_repo = m.group(1) if m else None
    if pr and "/" in pr and not url_repo:
        return False
    if repo and url_repo:
        return bool(DEVHUB_REPO.match(repo)) and bool(DEVHUB_REPO.match(url_repo))
    if repo or url_repo:
        return bool(DEVHUB_REPO.match(repo or url_repo))
    return False


WIKI_CFG_BAD = r"^(push\.|remote\..*\.(mirror|push|vcs)$|url\..*\.(insteadof|pushinsteadof)$)"
# Stored keys under push.* that only pick the default refspec or upstream; they never change the target.
WIKI_CFG_HARMLESS = {"push.default", "push.autosetupremote"}
# A path with shell expansion (~, $, globs, braces) is not checked literally; the shell may pick another repo.
SHELL_EXPANSION = re.compile(r"[~$`*?\[\]{}]")
WIKI_OK_OPTS = ("-u", "--set-upstream", "-q", "--quiet", "-v", "--verbose")


def _wiki_git(args, where, gitdir):
    left = time_left()
    if left <= 0.5:
        return None
    cmd = ["git"] + (["--git-dir=" + gitdir] if gitdir else []) + args
    try:
        return subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=min(5.0, left), cwd=where)
    except Exception:
        return None


def wiki_push_ok(rest, positional, repo_flag, where, gitdir, prefix):
    """True only for a plain push of master whose every push URL is provably hmislk/hmis.wiki on github.com:
    no env assignment, no chained command, no -c/--config-env, only a short list of harmless options,
    an explicit remote, destination master only, no wildcard, no stored push/url rewrite config,
    and every push URL git resolves (or the literal URL) matches exactly."""
    if repo_flag or not positional or not where or ENV_TAINT.search(RAW_CMD[0]) or COMPOUND[0]:
        return False
    if SHELL_EXPANSION.search(where) or (gitdir and SHELL_EXPANSION.search(gitdir)):
        return False
    if any(a == "-c" or a.startswith("-c") or a.startswith("--config-env") for a in prefix):
        return False
    if any(a.startswith("-") and a not in WIKI_OK_OPTS for a in rest):
        return False
    for r in positional[1:]:
        if r.startswith(("+", ":")) or "*" in r or (r.split(":", 1)[1] if ":" in r else r) != "master":
            return False
    if len(positional) == 1:
        cur = _wiki_git(["symbolic-ref", "--short", "-q", "HEAD"], where, gitdir)
        if cur is None or cur.returncode != 0 or cur.stdout.strip() != "master":
            return False
    cfg = _wiki_git(["config", "--get-regexp", WIKI_CFG_BAD], where, gitdir)
    if cfg is None or cfg.returncode not in (0, 1):
        return False
    if cfg.returncode == 0 and any(line.split(None, 1)[0].lower() not in WIKI_CFG_HARMLESS
                                   for line in cfg.stdout.splitlines() if line.strip()):
        return False
    remote = positional[0]
    if WIKI_REMOTE.match(remote):
        return True
    if not re.match(r"^[\w][\w.-]*$", remote):
        return False
    out = _wiki_git(["remote", "get-url", "--push", "--all", remote], where, gitdir)
    if out is None or out.returncode != 0:
        return False
    urls = [u.strip() for u in out.stdout.splitlines() if u.strip()]
    return bool(urls) and all(WIKI_REMOTE.match(u) for u in urls)


SIZE_BUDGET = 2.0  # seconds in total for the push size check
SIZE_MAX_BYTES = 10 * 1024 * 1024
SIZE_MAX_IMAGES = 50
IMAGE_EXT = (".png", ".jpg", ".jpeg", ".gif", ".bmp", ".webp", ".tif", ".tiff", ".pdf")
MSG_SIZE_RUN = ("session-guard hook: push size check could not run (%s), so the push is refused. "
                "Check the repository and run the push again.")
MSG_SIZE_BAD = ("Push refused: it adds %s, which is not allowed in a normal push. Remove the file(s). "
                "For a large push that is really needed, ask the user.")


def _size_git(args, where, gitdir, deadline, stdin=None):
    left = min(deadline - time.monotonic(), time_left())
    if left <= 0.05:
        raise Deny(MSG_SIZE_RUN % "time budget used")
    cmd = ["git"] + (["--git-dir=" + gitdir] if gitdir else []) + args
    try:
        return subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace",
                              timeout=left, cwd=where, input=stdin)
    except subprocess.TimeoutExpired:
        raise Deny(MSG_SIZE_RUN % "timeout")
    except Exception:
        raise Deny(MSG_SIZE_RUN % "git error")


def size_refs(positional, repo_flag, deleting=False):
    """(remote, [(source ref, destination branch)]) for the push."""
    # shell redirections (2>&1, >out, &>x) are not git arguments
    positional = [p for p in positional if not re.match(r"^(?:\d*[<>]|&>)", p)]
    remote = "origin" if (repo_flag or not positional) else positional[0]
    specs = positional if repo_flag else positional[1:]
    out = []
    for r in (specs if (specs or deleting) else ["HEAD"]):
        src, _, dst = r.partition(":")
        if (":" in r and not src) or (deleting and ":" not in r):
            continue
        src = src or "HEAD"
        dst = re.sub(r"^refs/heads/", "", dst) if dst else (src if src not in ("HEAD", "@") else "")
        out.append((src, dst))
    return remote, out


def check_push_size(positional, repo_flag, where, gitdir, env, deleting=False):
    """Refuse a push that adds an env file, more than 10 MB, or more than 50 images/PDFs. Fails closed."""
    budget = SIZE_BUDGET
    try:  # the test hook can only shorten the budget
        budget = min(budget, float(os.environ.get("HMIS_SESSION_GUARD_SIZE_BUDGET", budget)))
    except ValueError:
        pass
    deadline = time.monotonic() + budget
    probe = _size_git(["rev-parse", "--git-dir"], where, gitdir, deadline)
    if probe.returncode != 0 and "not a git repository" in probe.stderr.lower():
        return  # no repository here: the push itself cannot run
    remote, refs = size_refs(positional, repo_flag, deleting)
    for src, dst in refs:
        if not re.match(r"^[\w][\w./@{}^~-]*$", src) or src.startswith("-"):
            raise Deny(MSG_SIZE_RUN % "unusual ref")
        head = _size_git(["rev-parse", "--verify", "-q", src + "^{commit}"], where, gitdir, deadline)
        if head.returncode != 0 or not head.stdout.strip():
            if src.isdigit() and dst == src:
                continue  # shell redirection leftover, not a ref
            raise Deny(MSG_SIZE_RUN % "git error")
        head = head.stdout.strip().lower()
        if not dst:
            cur = current_branch(where, gitdir)
            dst = cur or ""
        base = None
        if dst and re.match(r"^[\w][\w./-]*$", dst) and re.match(r"^[\w][\w.-]*$", remote):
            b = _size_git(["rev-parse", "--verify", "-q", "refs/remotes/%s/%s" % (remote, dst)], where, gitdir, deadline)
            if b.returncode == 0 and b.stdout.strip():
                base = b.stdout.strip()
        if base is None:
            rem = remote if re.match(r"^[\w][\w.-]*$", remote) else "origin"
            for r in ((rem,) if rem == "origin" else (rem, "origin")):  # a stray word may be taken for the remote
                for name in ("HEAD", "development", "master", "main"):
                    if base is None:
                        b = _size_git(["rev-parse", "--verify", "-q", "refs/remotes/%s/%s" % (r, name)], where, gitdir, deadline)
                        if b.returncode == 0 and b.stdout.strip():
                            base = b.stdout.strip()
            if base is None:
                raise Deny(MSG_SIZE_RUN % "no base branch")
        d = _size_git(["diff", "--raw", "-z", "--no-renames", "--abbrev=40", "--diff-filter=A", base + "..." + head],
                      where, gitdir, deadline)
        if d.returncode != 0:
            raise Deny(MSG_SIZE_RUN % "git error")
        parts = d.stdout.split("\0")
        files = []  # (path, blob sha)
        for k in range(0, len(parts) - 1, 2):
            meta = parts[k].split()
            if len(meta) >= 4 and k + 1 < len(parts):
                files.append((parts[k + 1], meta[3]))
        why = []
        if any(re.match(r"^\.env(\..*)?$", f[0].replace("\\", "/").rsplit("/", 1)[-1], re.I) for f in files):
            why.append("an env file")
        images = [f for f in files if f[0].lower().endswith(IMAGE_EXT)]
        if len(images) > SIZE_MAX_IMAGES:
            why.append("%d images or PDFs" % len(images))
        if files:
            sz = _size_git(["cat-file", "--batch-check=%(objectsize)"], where, gitdir, deadline,
                           stdin="".join(f[1] + "\n" for f in files))
            if sz.returncode != 0:
                raise Deny(MSG_SIZE_RUN % "git error")
            total = sum(int(x) for x in sz.stdout.split() if x.isdigit())
            if total > SIZE_MAX_BYTES:
                why.append("%d MB" % (total // (1024 * 1024)))
        if why:
            raise Deny(MSG_SIZE_BAD % " and ".join(why))


def check_push(rest, cwd=None, opts=None, prefix=(), env=None):
    for k, a in enumerate(prefix):
        val = prefix[k + 1] if a == "-c" and k + 1 < len(prefix) else (a[2:] if a.startswith("-c") else "")
        if re.match(r"(?i)^(?:remote\.[^=]*\.(?:push|mirror)|push\.)", val or ""):
            raise Deny(MSG_PUSH)
    positional, repo_flag, i = [], False, 0
    deleting = False
    while i < len(rest):
        a = rest[i]
        if a in ("-d", "--delete"):
            deleting = True
        if a in ("-f", "--force", "--force-if-includes") or a.startswith("--force-with-lease"):
            raise Deny(MSG_FORCE)
        if a.startswith("-") and not a.startswith("--") and re.match(r"^-[A-Za-z]+$", a) and "f" in a[1:]:
            raise Deny(MSG_FORCE)
        if a in ("--all", "--mirror") or a.startswith(("--all=", "--mirror=")):
            raise Deny(MSG_PUSH)
        if a.startswith("--repo="):
            repo_flag = True
        if a in ("-o", "--push-option", "--repo", "--receive-pack", "--exec"):
            repo_flag = repo_flag or a == "--repo"
            i += 2
            continue
        if not a.startswith("-"):
            positional.append(a)
        i += 1
    if any(r.startswith("+") for r in positional):
        raise Deny(MSG_FORCE)
    if any("*" in r for r in positional):
        raise Deny(MSG_PUSH)
    opts = opts or {"C": [], "gitdir": None}
    gitdir = opts["gitdir"]
    where = os.path.join(cwd, *opts["C"]) if (cwd and opts["C"]) else cwd
    pinned = bool(gitdir or opts["C"])
    if wiki_push_ok(rest, positional, repo_flag, where, gitdir, prefix):
        return
    specs = positional if repo_flag else positional[1:]
    for r in specs:
        if ":" in r:
            if any(protected_name(x) for x in r.split(":")[1:]):
                raise Deny(MSG_PUSH)
        elif protected_name(r):
            raise Deny(MSG_PUSH)
    need_current = not specs or any((r.split(":", 1)[1] if ":" in r else r) in ("HEAD", "@", "") for r in specs)
    if need_current:
        cur = current_branch(where, gitdir) if where else None
        if cur is None and pinned:
            raise Deny(MSG_PUSH)
        if cur and protected_name(cur):
            raise Deny(MSG_PUSH)
    if where or gitdir:  # Build the refspec list for the size check.
        check_push_size(positional, repo_flag, where, gitdir, env, deleting)


def gh_command():
    """argv prefix for gh. The env value may be a command line (tests use it).
    shutil.which honours PATHEXT on Windows, so gh.exe / gh.cmd are found."""
    raw = os.environ.get("HMIS_SESSION_GUARD_GH", "gh")
    try:
        parts = shlex.split(raw, posix=(os.name != "nt"))
    except ValueError:
        parts = []
    parts = [p[1:-1] if len(p) > 1 and p[0] == p[-1] and p[0] in "\"'" else p for p in parts]
    if not parts:
        return None
    exe = shutil.which(parts[0])
    if exe is None:
        return None
    return [exe] + parts[1:]


_LOOKUP_CACHE = {}


def run_gh(args, env, cwd):
    cmd = gh_command()
    if cmd is None:
        raise Deny(MSG_NO_GH)
    key = (tuple(args), tuple(sorted(env.items())), cwd)
    if key in _LOOKUP_CACHE:
        return _LOOKUP_CACHE[key]
    left = time_left()
    if left <= 0.5:
        return None
    full = dict(os.environ)
    full.update(env)
    try:
        out = subprocess.run(cmd + args, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=min(8.0, left), env=full, cwd=cwd)
    except Exception:
        return None
    val = out.stdout.strip() if out.returncode == 0 else None
    _LOOKUP_CACHE[key] = val or None
    return val or None


def check_base(base):
    if base is None:
        raise Deny(MSG_BASE)
    if DEPLOY_BASE.match(re.sub(r"^refs/heads/", "", base.strip())):
        raise Deny(MSG_MERGE)


def check_pr_merge(rest, env, cwd, repo=None):
    with_val = {"-R", "--repo", "-b", "--body", "-t", "--subject", "-F", "--body-file", "-A",
                "--author-email", "--match-head-commit"}
    pr, i, match = None, 0, None
    if any(a in ("--admin", "--auto") or a.startswith(("--admin=", "--auto=")) for a in rest):
        raise Deny(MSG_FORM)
    while i < len(rest):
        a = rest[i]
        if a in ("-R", "--repo") and i + 1 < len(rest):
            repo = rest[i + 1]
            i += 2
        elif a.startswith("--repo="):
            repo = a.split("=", 1)[1]
            i += 1
        elif a.startswith("-R") and len(a) > 2:
            repo = a[2:]
            i += 1
        elif a == "--match-head-commit" and i + 1 < len(rest):
            match = rest[i + 1]
            i += 2
        elif a.startswith("--match-head-commit="):
            match = a.split("=", 1)[1]
            i += 1
        elif a in with_val:
            i += 2
        elif a.startswith("-"):
            i += 1
        else:
            pr = pr or a
            i += 1
    if devhub_merge_target(repo, pr):
        return
    # One lookup gives the base and, for a development merge, the review record.
    args = ["pr", "view"] + ([pr] if pr else []) + ["--json", "baseRefName,headRefOid,comments,reviews"]
    if repo:
        args += ["-R", repo]
    raw = run_gh(args, env, cwd)
    try:
        data = json.loads(raw) if raw else None
    except ValueError:
        data = None
    if not isinstance(data, dict) or not isinstance(data.get("baseRefName"), str):
        raise Deny(MSG_BASE)
    base = data["baseRefName"]
    check_base(base)
    if re.sub(r"^refs/heads/", "", base.strip()).lower() == "development":
        check_match(data, match)
        check_rev(data)
        check_cr(data, repo, env, cwd)


# A signed review line: "REV OK <10-40 hex of the head sha> — <member>" (any dash), at the start
# of a line of a PR comment or review body. Leading quote or emphasis marks are allowed.
# Only spaces and tabs between the fields: the member name must be on the same line, and it
# must start with a letter, so markdown marks such as "**" are not a name. The leading marks are
# one flat character class (no nested repeat), so a long run of marks cannot make the match slow.
REV_OK = re.compile(r"^[ \t>*_`]*REV OK[ \t]+([0-9a-fA-F]{10,40})\b[ \t]*[—–-]+[ \t]*[A-Za-z]", re.M)
REV_CHG = re.compile(r"^[ \t>*_`]*REV CHG\b", re.M)
MSG_REV_READ = ("session-guard hook: could not read the head sha, comments or reviews of this pull request, "
                "so the development merge is refused (merge gate). Retry; if it keeps failing, check gh auth and network.")


TRUSTED_ASSOC = ("OWNER", "MEMBER", "COLLABORATOR")


def trusted(item):
    """True when the comment or review author is an owner, member or collaborator.
    The repo is public, so anyone can comment; a missing authorAssociation is untrusted."""
    return isinstance(item, dict) and item.get("authorAssociation") in TRUSTED_ASSOC


def rev_events(data):
    """(time, kind, sha) for each REV OK / REV CHG line in the PR comments and reviews."""
    out = []
    for key, tkey in (("comments", "createdAt"), ("reviews", "submittedAt")):
        items = data.get(key)
        # A missing or null list is unreadable, not empty: a REV CHG in it could be missed.
        if not isinstance(items, list):
            raise Deny(MSG_REV_READ)
        for it in items:
            if not isinstance(it, dict):
                raise Deny(MSG_REV_READ)
            body, when = it.get("body") or "", it.get(tkey) or ""
            if not isinstance(body, str) or not isinstance(when, str):
                raise Deny(MSG_REV_READ)
            # REV OK counts only from a trusted author; REV CHG counts from anyone (fail-safe).
            oks = [m.group(1).lower() for m in REV_OK.finditer(body)] if trusted(it) else []
            chg = bool(REV_CHG.search(body))
            # A REV line without a time cannot be ordered, so it cannot be trusted.
            if (oks or chg) and not when:
                raise Deny(MSG_REV_READ)
            for sha in oks:
                out.append((when, "ok", sha))
            if chg:
                out.append((when, "chg", None))
    return out


def check_rev(data):
    """Merge gate for development: a signed REV OK on the head sha, and no REV CHG after it."""
    head = data.get("headRefOid")
    if not isinstance(head, str) or not re.fullmatch(r"[0-9a-fA-F]{40}", head):
        raise Deny(MSG_REV_READ)
    head = head.lower()
    events = rev_events(data)
    ok_times = [t for t, k, s in events if k == "ok" and head.startswith(s)]
    short = head[:10]
    if not ok_times:
        raise Deny("session-guard hook: merge gate: this pull request has no signed line "
                   "`REV OK %s — <member>` (10+ characters of the head sha) in a comment or review, "
                   "so the development merge is refused. A REV OK on an older commit does not count. "
                   "Get a non-author review of the head first." % short)
    last_ok = max(ok_times)
    if any(k == "chg" and t > last_ok for t, k, s in events):
        raise Deny("session-guard hook: merge gate: a `REV CHG` line is newer than the last "
                   "`REV OK %s` on the head, so the development merge is refused. "
                   "Get a new REV OK on the head after the changes." % short)


CR_SKIPPED = re.compile(r"^[ \t>*_`]*CR skipped:", re.M)
MSG_CR = ("session-guard hook: merge gate: CodeRabbit has not completed a review of the head commit "
          "(or record 'CR skipped: <reason>'), so the development merge is refused.")


MSG_MATCH = ("session-guard hook: merge gate: pass --match-head-commit with the PR head sha, "
             "so the development merge is refused.")


def check_match(data, match):
    """--match-head-commit must be the head sha: the full sha, or 7+ hex characters it starts with."""
    head = data.get("headRefOid")
    if not isinstance(head, str) or not re.fullmatch(r"[0-9a-fA-F]{40}", head):
        raise Deny(MSG_REV_READ)
    if not match or not re.fullmatch(r"[0-9a-fA-F]{7,40}", match) or not head.lower().startswith(match.lower()):
        raise Deny(MSG_MATCH)


def check_cr(data, repo, env, cwd):
    """Merge gate for development: CodeRabbit status 'Review completed' on the head, or a 'CR skipped:' line."""
    for key in ("comments", "reviews"):
        for it in data.get(key) or []:
            body = it.get("body") if isinstance(it, dict) else None
            if trusted(it) and isinstance(body, str) and CR_SKIPPED.search(body):
                return
    head = data["headRefOid"].lower()
    raw = run_gh(["api", "repos/%s/commits/%s/status" % (repo or "{owner}/{repo}", head)], env, cwd)
    try:
        st = json.loads(raw) if raw else None
    except ValueError:
        st = None
    items = st.get("statuses") if isinstance(st, dict) else None
    if not isinstance(items, list):
        raise Deny(MSG_CR)
    cr = [x for x in items if isinstance(x, dict) and isinstance(x.get("context"), str)
          and "coderabbit" in x["context"].lower()]
    if not cr or not all(x.get("state") == "success" and x.get("description") == "Review completed" for x in cr):
        raise Deny(MSG_CR)


def api_field(rest, name):
    for i, a in enumerate(rest):
        for pre in ("-f", "-F", "--field", "--raw-field"):
            val = None
            if a == pre and i + 1 < len(rest):
                val = rest[i + 1]
            elif a.startswith(pre + "="):
                val = a.split("=", 1)[1]
            elif pre in ("-f", "-F") and a.startswith(pre) and len(a) > 2 and a[2] != "-":
                val = a[2:]
            if val and val.startswith(name + "="):
                return val.split("=", 1)[1]
    return None


def norm_path(p):
    """Decode, collapse repeated or trailing slashes, drop scheme, host and query."""
    for _ in range(3):
        d = urllib.parse.unquote(p)
        if d == p:
            break
        p = d
    p = re.sub(r"^https?://[^/]+/(?:api/v3/)?", "", p).split("?")[0].split("#")[0]
    p = posixpath.normpath("/" + p.strip()).lstrip("/")
    return p


def read_text(path, cwd):
    try:
        with open(os.path.join(cwd, path)) as f:
            return f.read()
    except Exception:
        return None


def api_positionals(rest):
    out, i = [], 0
    while i < len(rest):
        a = rest[i]
        if a in API_FLAG_VAL:
            i += 2
        elif a.startswith("-"):
            i += 1
        else:
            out.append(a)
            i += 1
    return out


RAW_WORD = r"""(?:"([^"]*)"|'([^']*)'|([^\s"']+))"""


def _pick(m):
    return next(g for g in m.groups() if g is not None)


def raw_paths(raw):
    """File names read from the original (non-posix) text, backslashes and spaces kept."""
    return [_pick(m) for m in re.finditer(r"(?:-[fF]|--field|--raw-field)[ =]?\s*[\"']?query=@" + RAW_WORD, raw)]


def raw_inputs(raw):
    return [_pick(m) for m in re.finditer(r"--input(?:[ \t]+|=)" + RAW_WORD, raw) if _pick(m) != "-"]


def input_args(rest):
    """Every --input value (separate or attached form), in order; gh sends the last one."""
    out = []
    for i, a in enumerate(rest):
        if a == "--input" and i + 1 < len(rest):
            out.append(rest[i + 1])
        elif a.startswith("--input="):
            out.append(a.split("=", 1)[1])
    return out


def input_groups(rest, raw):
    """For each --input file (stdin excluded), the parsed value plus the raw-text value as a second choice:
    the raw text keeps Windows separators, which the parse drops. Raw values with no parsed partner follow."""
    files = [f for f in input_args(rest) if f != "-"]
    ri = raw_inputs(raw)
    return [[f] + ([ri[k]] if k < len(ri) else []) for k, f in enumerate(files)] + [[f] for f in ri[len(files):]]


def input_arg(rest):
    """The last --input value, or None."""
    vals = input_args(rest)
    return vals[-1] if vals else None


def is_graphql_call(rest):
    """True when an endpoint argument is the GraphQL endpoint (also /graphql and the full URL)."""
    return any(norm_path(a).lower() == "graphql" for a in api_positionals(rest))


def read_all(cands, cwd):
    """The distinct texts of every candidate path that can be read (each also with / for \\).
    The shell decides which path the program gets, so every readable one is checked."""
    out = []
    for c in cands:
        for cand in (c, c.replace("\\", "/")):
            t = read_text(cand, cwd)
            if t is not None and t not in out:
                out.append(t)
    return out


def json_strings(obj):
    if isinstance(obj, str):
        return [obj]
    if isinstance(obj, dict):
        return [x for k, v in obj.items() for x in json_strings(k) + json_strings(v)]
    if isinstance(obj, list):
        return [x for v in obj for x in json_strings(v)]
    return []


def check_graphql(rest, raw, cwd):
    """Scan the query text, files it reads, and the command text for ref and merge mutations."""
    text, qtext, qfiles = raw + "\n" + " ".join(rest), "", []
    is_gql = is_graphql_call(rest)
    if is_gql and ("$(" in raw or "`" in raw):
        raise Deny(MSG_GQL)
    for i, a in enumerate(rest):
        val = None
        if a in ("-f", "-F", "--field", "--raw-field") and i + 1 < len(rest):
            val = rest[i + 1]
        elif re.match(r"^-[fF]\S", a):
            val = a[2:]
        elif a.startswith(("--field=", "--raw-field=")):
            val = a.split("=", 1)[1]
        if val and val.startswith("query="):
            q = val[len("query="):]
            if q.startswith("@"):
                qfiles.append(q[1:])
            else:
                qtext += "\n" + q
                if q.lstrip().startswith("$") or "${" in q:
                    raise Deny(MSG_GQL)
    inputs = input_args(rest)
    if "-" in inputs and is_gql:
        raise Deny(MSG_GQL)  # the body arrives on stdin and cannot be read here
    # Read paths from the raw text as a second choice: it keeps Windows separators.
    rq = raw_paths(raw) if is_gql else []
    qgroups = [[f] + ([rq[k]] if k < len(rq) else []) for k, f in enumerate(qfiles)] + \
        [[f] for f in rq[len(qfiles):]]
    igroups = input_groups(rest, raw)
    if is_gql and (qgroups or igroups) and COMPOUND[0]:
        raise Deny(MSG_ALONE_GQL)  # the file could change before gh reads it
    for g in qgroups:
        ts = read_all(g, cwd)
        if not ts:
            raise Deny(MSG_GQL)
        for t in ts:
            text += "\n" + t
            qtext += "\n" + t
    for t in [t for g in igroups for t in (read_all(g, cwd) or [None])]:
        if t is None:
            raise Deny(MSG_GQL)
        text += "\n" + t
        try:
            obj = json.loads(t)
            text += "\n" + "\n".join(json_strings(obj))
        except (ValueError, RecursionError):
            if is_gql:
                raise Deny(MSG_GQL)
    names = {m.lower().rstrip("s") if m.lower().startswith("updateref") else m.lower()
             for m in GQL_BLOCKED.findall(text)}
    if names & {"mergepullrequest", "enablepullrequestautomerge"}:
        raise Deny(MSG_MERGE)
    if names & {"mergebranch", "createref", "updateref", "deleteref", "createcommitonbranch"} and \
            re.search(r"[\"']?\b(?:base|branchName|name|ref|qualifiedName)[\"']?\s*:\s*\$", text):
        raise Deny(MSG_GQL)
    if "mergebranch" in names:
        bases = re.findall(r"[\"']?base[\"']?\s*:\s*[\"']([^\"']+)[\"']", text)
        if not bases:
            raise Deny(MSG_GQL)
        for b in bases:
            check_base(b)
    if "createcommitonbranch" in names:
        brs = re.findall(r"[\"']?branchName[\"']?\s*:\s*[\"']([^\"']+)[\"']", text)
        if not brs:
            raise Deny(MSG_GQL)
        for b in brs:
            check_base(b)
    if "createref" in names:
        refs = re.findall(r"[\"']?name[\"']?\s*:\s*[\"']([^\"']+)[\"']", text)
        if not refs:
            raise Deny(MSG_GQL)
        for r in refs:
            check_base(r)
        names.discard("createref")
    if names & {"updateref", "updatepullrequestbranch", "createref", "deleteref", "updatebranchprotectionrule",
                "deletebranchprotectionrule"}:
        raise Deny(MSG_GQL)


def read_bodies(rest, cwd, raw=""):
    """Every JSON body given with --input (both forms); stdin or an unreadable body is refused."""
    out = []
    if "-" in input_args(rest):
        raise Deny(MSG_BASE)
    for t in [t for g in input_groups(rest, raw) for t in (read_all(g, cwd) or [None])]:
        if t is None:
            raise Deny(MSG_BASE)
        try:
            obj = json.loads(t)
        except (ValueError, RecursionError):
            raise Deny(MSG_BASE)
        if not isinstance(obj, dict):
            raise Deny(MSG_BASE)
        out.append(obj)
    return out


def body_values(bodies, key):
    """The values of one key across all bodies; a value that is not a string is refused."""
    vals = []
    for b in bodies:
        if key in b:
            if not isinstance(b[key], str):
                raise Deny(MSG_BASE)
            vals.append(b[key])
    return vals


def check_any(field, body_vals):
    """Check every destination given (field flag and body); one must exist."""
    vals = ([field] if field is not None else []) + list(body_vals)
    if not vals:
        raise Deny(MSG_BASE)
    for v in vals:
        if "$" in v:
            raise Deny(MSG_DYNAMIC)
        check_base(v)


def api_has_file_value(rest):
    for i, a in enumerate(rest):
        val = None
        if a in ("-f", "-F", "--field", "--raw-field") and i + 1 < len(rest):
            val = rest[i + 1]
        elif re.match(r"^-[fF]\S", a):
            val = a[2:]
        elif a.startswith(("--field=", "--raw-field=")):
            val = a.split("=", 1)[1]
        if val and "=" in val and val.split("=", 1)[1].startswith("@"):
            return True
    return False


def api_method(rest):
    method, fields = None, False
    for i, a in enumerate(rest):
        if a in ("-H", "--header") and i + 1 < len(rest):
            mo = re.match(r"(?i)^\s*x-http-method-override\s*:\s*(\w+)", rest[i + 1])
            if mo:
                method = mo.group(1).upper()
        if a in ("-X", "--method") and i + 1 < len(rest):
            method = rest[i + 1].upper()
        elif a.startswith("--method="):
            method = a.split("=", 1)[1].upper()
        elif a.startswith("-X") and len(a) > 2:
            method = a[2:].upper()
        elif a in ("-f", "-F", "--field", "--raw-field", "--input") or re.match(r"^-[fF]\S", a) or \
                a.startswith(("--field=", "--raw-field=", "--input=")):
            fields = True
    return method or ("POST" if fields else "GET")


SENSITIVE = re.compile(r"^(repos/[^/]+/[^/]+|repositories/[^/]+)/"
                       r"(?:(pulls/([^/]+)/merge)|(merges)|(git/refs(?:/(.*))?)|(contents(?:/.*)?)|"
                       r"(branches/[^/]+/protection(?:/.*)?)|(merge-upstream)|(dispatches)|"
                       r"(actions/workflows/[^/]+/dispatches)|(pulls(?:/[^/]+)?))$", re.I)


def check_api(rest, env, cwd, raw=""):
    check_graphql(rest, raw, cwd)
    pos = api_positionals(rest)
    if is_graphql_call(rest):
        return
    if api_method(rest) == "GET":
        return
    if not pos:
        raise Deny(MSG_DYNAMIC)
    for p in pos:
        if dyn(p):
            raise Deny(MSG_DYNAMIC)
        n = norm_path(p)
        m = SENSITIVE.match(n)
        if not m:
            continue
        prefix = m.group(1)
        RISKY[0] = True  # every sensitive write is push-equivalent: the pause check applies
        if api_has_file_value(rest) and not m.group(12):
            raise Deny(MSG_DYNAMIC)
        bodies = read_bodies(rest, cwd, raw)
        if bodies and COMPOUND[0]:
            raise Deny(MSG_ALONE_REST)  # the file could change before gh reads it
        for key in ("ref", "branch"):
            for v in body_values(bodies, key):
                check_base(v)
        if m.group(2):
            if not re.match(r"^\d+$", m.group(3)):
                raise Deny(MSG_DYNAMIC)
            args = ["api", "%s/pulls/%s" % (prefix, m.group(3)), "--jq", ".base.ref"]
            check_base(run_gh(args, env, cwd))
        elif m.group(4):
            bases = [b for b in [api_field(rest, "base")] + body_values(bodies, "base") if b is not None]
            if not bases:
                raise Deny(MSG_BASE)
            for b in bases:
                check_base(b)
        elif m.group(8) or m.group(10):
            raise Deny(MSG_MERGE)
        elif m.group(9):
            check_any(api_field(rest, "branch"), body_values(bodies, "branch"))
        elif m.group(11):
            check_any(api_field(rest, "ref"), body_values(bodies, "ref"))
        elif m.group(12):
            for nb in [api_field(rest, "base")] + body_values(bodies, "base"):
                if nb is not None:
                    if nb.startswith("@"):
                        raise Deny(MSG_DYNAMIC)
                    check_base(nb)
            continue
        elif m.group(5):
            ref = m.group(6) or ""
            if ref:
                check_base(re.sub(r"^(?:refs/)?heads/", "", ref))
            else:
                check_any(api_field(rest, "ref"), body_values(bodies, "ref"))
        else:
            check_any(api_field(rest, "branch"), body_values(bodies, "branch"))
        return


MCP_PR = {"merge_pull_request", "update_pull_request_branch"}
MCP_BRANCH = {"push_files": "branch", "create_or_update_file": "branch", "delete_file": "branch",
              "create_branch": "branch", "update_ref": "ref"}


def check_mcp(tool, ti, cwd):
    name = tool.split("__")[-1].lower()
    if name in MCP_PR:
        owner, repo = ti.get("owner"), ti.get("repo")
        num = ti.get("pullNumber", ti.get("pull_number"))
        if not (isinstance(owner, str) and isinstance(repo, str) and re.match(r"^\d+$", str(num or ""))):
            raise Deny(MSG_MCP)
        if not re.match(r"^[\w.-]+$", owner) or not re.match(r"^[\w.-]+$", repo):
            raise Deny(MSG_MCP)
        field = ".head.ref" if name == "update_pull_request_branch" else ".base.ref"
        base = run_gh(["api", "repos/%s/%s/pulls/%s" % (owner, repo, num), "--jq", field], {}, cwd)
        if base is None or DEPLOY_BASE.match(base.strip()):
            raise Deny(MSG_MCP)
    elif name in MCP_BRANCH:
        br = ti.get(MCP_BRANCH[name])
        if name == "update_ref" and not br:
            br = ti.get("branch")
        if not isinstance(br, str) or not br.strip():
            raise Deny(MSG_MCP)
        br = re.sub(r"^refs/heads/", "", br.strip())
        if DEPLOY_BASE.match(br):
            raise Deny(MSG_MCP)


def is_gh(t):
    t = t.strip("'\"")
    t = re.sub(r"^.*[/\\]", "", t).lstrip(".")
    return t.lower() in ("gh", "gh.exe", "gh.cmd")


PS_VAR = re.compile(r"^\$[\w:.\[\]]+$")


def strip_ps_prefix(seg):
    """PowerShell: drop a leading `$name =`, `+=`, `-=` (or `{`) so the right-hand side is checked as a command."""
    i = 0
    while i < len(seg):
        if seg[i] == "{":
            i += 1
        elif i + 1 < len(seg) and PS_VAR.match(seg[i]) and seg[i + 1] in ("=", "+=", "-=", "*=", "/="):
            i += 2
        else:
            break
    return seg[i:]


def transparent(prefix, ps=False):
    for t in prefix:
        if ps and (PS_VAR.match(t) or t in ("=", "+=", "-=", "*=", "/=")):
            continue
        t = t.strip("'\"")
        b = os.path.basename(t.replace("\\", "/")).lower()
        if b in TRANSPARENT or t.startswith("-") or ASSIGN.match(t) or re.match(r"^\d+[smhd]?$", t) or t == "{}":
            continue
        return False
    return True


def dyn(t):
    return any(c in DYN_CHARS for c in t)


def unquoted_view(s):
    """The text with quoted values removed, so punctuation inside them is not read as shell syntax.
    A single-quoted value is always literal. A double-quoted value is removed only when it holds no
    `$`, backtick or backslash; otherwise it stays, and the caller refuses it. An unclosed quote stays."""
    out, i, n = [], 0, len(s)
    while i < n:
        c = s[i]
        if c == "'":
            e = s.find("'", i + 1)
            if e < 0:
                out.append(s[i:])
                break
            i = e + 1
        elif c == '"':
            e = s.find('"', i + 1)
            if e < 0 or re.search(r"[$`\\]", s[i + 1:e]):
                out.append(s[i:] if e < 0 else s[i:e + 1])
                i = n if e < 0 else e + 1
            else:
                i = e + 1
        else:
            out.append(c)
            i += 1
    return "".join(out)


def parse_strict(command):
    """The pieces of a command that is one literal `gh pr merge` in the allowed form, else None."""
    m = re.match(r"""^\s*(?:\$\w+\s*=\s*)?(?:&\s+)?("[^"\n]*"|'[^'\n]*'|[^\s"']+)\s+(.*)$""", command, re.S)
    if not m or re.search(r"[$`;|&<>\n\r]", m.group(1)) or re.search(r"[\n\r]", m.group(2)) or \
            re.search(r"[$`{}~*?;|&<>()\n\r]", unquoted_view(m.group(2))):
        return None
    if not is_gh(m.group(1)):
        return None
    try:
        toks = shlex.split(m.group(2))
    except ValueError:
        return None
    i, repo = 0, None
    while i < len(toks) and toks[i].startswith("-"):
        if toks[i] in ("-R", "--repo") and i + 1 < len(toks):
            repo = toks[i + 1]
            i += 2
        elif toks[i].startswith("--repo=") or (toks[i].startswith("-R") and len(toks[i]) > 2):
            repo = toks[i].split("=", 1)[1] if "=" in toks[i] else toks[i][2:]
            i += 1
        else:
            return None
    if toks[i:i + 2] != ["pr", "merge"]:
        return None
    rest, methods, targets, j = toks[i + 2:], 0, 0, 0
    while j < len(rest):
        a = rest[j]
        if a in ("--merge", "--squash", "--rebase", "-m", "-s", "-r"):
            methods += 1
            j += 1
        elif a in ("--delete-branch", "-d"):
            j += 1
        elif a in ("--match-head-commit", "-R", "--repo", "--subject", "-t", "--body", "-b", "--body-file",
                   "-F", "--author-email", "-A") and j + 1 < len(rest):
            j += 2
        elif a.startswith(("--match-head-commit=", "--repo=", "--subject=", "--body=", "--body-file=",
                           "--author-email=")) or (a.startswith("-R") and len(a) > 2):
            j += 1
        elif not a.startswith("-") and re.match(r"^(?:\d+|https://github\.com/[\w.-]+/[\w.-]+/pull/\d+|[\w./-]+)$", a):
            targets += 1
            j += 1
        else:
            return None
    if methods != 1 or targets != 1:
        return None
    return {"rest": rest, "repo": repo}


def strict_simple(command):
    """True when the whole command is one literal `gh pr merge` in the allowed form."""
    return parse_strict(command) is not None




HARDENING_PHRASE = "hardening, tracked under"
CODERABBIT_LINE = "@coderabbitai ignore"
PR_TEXT_FLAGS = {"--title": "title", "-t": "title", "--body": "body", "-b": "body",
                 "--body-file": "file", "-F": "file"}


def read_utf8(path, cwd):
    try:
        with open(os.path.join(cwd, path), encoding="utf-8", errors="replace") as f:
            return f.read()
    except Exception:
        return None


def pr_text_args(args):
    """(kind, value) pairs for the title and body flags of a `gh pr create` / `gh pr edit` command."""
    out, k = [], 0
    while k < len(args):
        a = args[k]
        kind, val = None, None
        if a in PR_TEXT_FLAGS and k + 1 < len(args):
            kind, val = PR_TEXT_FLAGS[a], args[k + 1]
            k += 1
        elif a.startswith("--") and "=" in a and a.split("=", 1)[0] in PR_TEXT_FLAGS:
            kind, val = PR_TEXT_FLAGS[a.split("=", 1)[0]], a.split("=", 1)[1]
        elif re.match(r"-[tbF].", a) and not a.startswith("--"):
            kind, val = PR_TEXT_FLAGS[a[:2]], a[2:]
        if kind:
            out.append((kind, val))
        k += 1
    return out


def check_hardening_body(args, cwd):
    """A PR that says "hardening, tracked under" must start its body with `@coderabbitai ignore`.
    A body that cannot be read (dynamic value, missing file, stdin) is refused when the title says it."""
    titles, bodies = [], []   # bodies: text, or None when it cannot be read
    for kind, val in pr_text_args(args):
        if kind == "title":
            titles.append(val)
        elif kind == "body":
            bodies.append(val)
        else:
            bodies.append(None if val == "-" or dyn(val) else read_utf8(val, cwd))
    hard = any(HARDENING_PHRASE in t.lower() for t in titles) or \
        any(b is not None and HARDENING_PHRASE in b.lower() for b in bodies)
    if not hard:
        return
    # A literal body that starts with the line is fine whatever follows: the start cannot change.
    if not bodies or not all(b is not None and b.lstrip().lower().startswith(CODERABBIT_LINE) for b in bodies):
        raise Deny(MSG_HARDENING)


def check_gh(args, env, cwd, raw):
    repo, i = None, 0
    while i < len(args) and args[i].startswith("-"):
        a = args[i]
        if a in GH_GLOBAL_VAL and i + 1 < len(args):
            repo = args[i + 1] if a != "--hostname" else repo
            i += 2
        elif a.startswith("--repo="):
            repo = a.split("=", 1)[1]
            i += 1
        elif a.startswith("-R") and len(a) > 2 and not a.startswith("--"):
            repo = a[2:]
            i += 1
        else:
            i += 1
    if i >= len(args):
        return
    top = args[i]
    if dyn(top):
        raise Deny(MSG_DYNAMIC)
    if top not in GH_TOP:
        raise Deny(MSG_UNKNOWN)
    rest = args[i + 1:]
    if top == "pr":
        j = 0
        while j < len(rest) and rest[j].startswith("-"):
            if rest[j] in ("-R", "--repo") and j + 1 < len(rest):
                repo = rest[j + 1]
                j += 2
            else:
                j += 1
        if j >= len(rest):
            if re.search(r"(?<![\w-])pr\s+(?:-\S+\s+)*(?:\$\(|`)", raw):
                raise Deny(MSG_DYNAMIC)
            return
        sub = rest[j]
        if dyn(sub):
            raise Deny(MSG_DYNAMIC)
        if sub in ("merge", "create"):
            RISKY[0] = True
        if sub == "edit":
            for k, a in enumerate(rest[j + 1:]):
                base = None
                if a in ("-B", "--base") and j + 2 + k < len(rest):
                    base = rest[j + 2 + k]
                elif a.startswith("--base="):
                    base = a.split("=", 1)[1]
                if base is not None:
                    if dyn(base):
                        raise Deny(MSG_DYNAMIC)
                    check_base(base)
        if sub == "merge":
            if not STRICT_OK:
                raise Deny(MSG_FORM)
            check_pr_merge(rest[j + 1:], env, cwd, repo)
    elif top == "api":
        check_api(rest, env, cwd, raw)
    elif top == "repo" and rest[:1] == ["sync"]:
        raise Deny(MSG_MERGE)
    elif top == "extension" and rest[:1] == ["exec"]:
        raise Deny(MSG_UNKNOWN)
    elif top == "workflow" and rest[:1] == ["run"]:
        RISKY[0] = True
        for k, a in enumerate(rest):
            ref = None
            if a in ("--ref", "-r") and k + 1 < len(rest):
                ref = rest[k + 1]
            elif a.startswith("--ref="):
                ref = a.split("=", 1)[1]
            if ref is not None:
                if dyn(ref):
                    raise Deny(MSG_DYNAMIC)
                check_base(ref)
    elif top == "alias":
        if rest[:1] and rest[0] in ("set", "import"):
            text = " ".join(rest[1:])
            for f in [a for a in rest[1:] if not a.startswith("-")][:1] if rest[0] == "import" else []:
                ts = [] if f == "-" else read_all([f], cwd)
                if not ts:
                    raise Deny(MSG_ALIAS_GH)
                text += " " + " ".join(ts)
            if rest[0] == "import" and not [a for a in rest[1:] if not a.startswith("-")]:
                raise Deny(MSG_ALIAS_GH)
            exp = [a for a in rest[1:] if not a.startswith("-")][1:]
            if rest[0] == "set" and any(e.lstrip().startswith("!") for e in exp):
                raise Deny(MSG_ALIAS_GH)
            if re.search(r"merge|api", text, re.I) or dyn(text):
                raise Deny(MSG_ALIAS_GH)


GH_THEN_SUBST = re.compile(r"(?<![\w-])gh(?:\.exe)?\s+(?:-\S+\s+)*(?:\$\(|`)", re.I)


def scan_gh(seg, env, cwd, raw, ps=False):
    for j, t in enumerate(seg):
        if is_gh(t) and transparent(seg[:j], ps):
            if j + 1 >= len(seg) and GH_THEN_SUBST.search(raw):
                raise Deny(MSG_DYNAMIC)
            check_gh([x.strip("'\"") for x in seg[j + 1:]], env, cwd, raw)
            return


def check_remote(raw):
    low = raw
    if re.search(r"domain\.xml", low, re.I):
        raise Deny(MSG_SSH)
    if re.search(r"\basadmin\b", low) and \
            re.search(r"(?<![\w-])(?:get|list-jdbc[\w-]*|list-password[\w-]*|get-[\w-]*)(?![\w-])", low) and \
            re.search(r"propert|password|jdbc-connection-pool|jdbc-resource", low, re.I):
        raise Deny(MSG_SSH)


def check_segment(seg, raw, cwd, depth, ps=False, rseg=None):
    if ps:
        seg = strip_ps_prefix(seg)
        rseg = strip_ps_prefix(rseg) if rseg else rseg
    env, toks = split_prefix(seg)
    scan_gh(seg, env, cwd, raw, ps)
    if not toks:
        return
    prog = re.sub(r"\.(?:exe|cmd|bat)$", "", os.path.basename(toks[0].replace("\\", "/")).lower())
    rest = toks[1:]
    if prog in SHELLS:
        for i, a in enumerate(rest):
            if re.match(r"^-[a-z]*c[a-z]*$", a) and i + 1 < len(rest):
                analyse(rest[i + 1], cwd, depth + 1)
                break
    elif prog in PS_SHELLS:
        for i, a in enumerate(rest):
            if re.match(r"^-(?:c|co|com|comm|comma|comman|command)$", a, re.I) and i + 1 < len(rest):
                analyse(" ".join(rest[i + 1:]), cwd, depth + 1, ps=True)
                break
    elif prog == "cmd":
        for i, a in enumerate(rest):
            if a.lower() in ("/c", "/k", "/r") and i + 1 < len(rest):
                analyse(" ".join(rest[i + 1:]), cwd, depth + 1)
                break
    elif prog in EVALS:
        analyse(" ".join(rest), cwd, depth + 1, ps=ps)
    elif prog == "git":
        sub, args = git_parts(rest)
        if sub == "add":
            check_add(args)
        elif sub == "push":
            RISKY[0] = True
            check_push(args, cwd, git_opts(rseg if (ps and rseg) else seg), rest[:len(rest) - len(args) - 1], env)
    elif prog in REMOTE:
        check_remote(raw)


def check_hardening_cmd(command, cwd, ps=False):
    """Run check_hardening_body on every `gh pr create` / `gh pr edit` in the raw command. check_gh sees text
    that blank_prose has already emptied, so the title and body are read here from the unblanked command."""
    try:
        segs = tokenize(command, ps)
    except ValueError:
        if HARDENING_PHRASE in command.lower() and re.search(r"(?<![\w-])pr\s+(?:-\S+\s+)*(?:create|edit)\b", command):
            raise Deny(MSG_HARDENING)
        return
    for seg in segs:
        if ps:
            seg = strip_ps_prefix(seg)
        for j, t in enumerate(seg):
            if is_gh(t) and transparent(seg[:j], ps):
                args = [x.strip("'\"") for x in seg[j + 1:]]
                k = 0
                while k < len(args) and args[k].startswith("-"):
                    k += 2 if args[k] in GH_GLOBAL_VAL else 1
                if k + 1 < len(args) and args[k] == "pr" and args[k + 1] in ("create", "edit"):
                    check_hardening_body(args[k + 2:], cwd)
                break


def raw_fallback(cmd):
    """Used only when shlex cannot parse the command."""
    if re.search(r"\bgit\b[^\n;&|]*\bpush\b|\bgh\b[^\n]*\b(?:pr\s+(?:merge|create)|workflow\s+run)\b", cmd):
        RISKY[0] = True
    if re.search(r"\bgit\b[^\n;&|]*\badd\s+(?:[^\n;&|]*\s)?(?:-[A-Za-z]*A[A-Za-z]*|--all|\./?)(?=\s|$|[;&|)\"'])", cmd):
        raise Deny(MSG_ADD)
    if re.search(r"\bgit\b[^\n;&|]*\bpush\b[^\n;&|]*(?:\s-[A-Za-z]*f|\s--force|\s\+\S)", cmd):
        raise Deny(MSG_FORCE)
    if any(GH_WORD.search(v) for v in variants(cmd)) and any("merge" in v for v in variants(cmd)):
        raise Deny(MSG_FORM)
    if GQL_BLOCKED.search(cmd):
        raise Deny(MSG_GQL)
    if re.search(r"\b(?:ssh|scp|sftp|rsync)\b", cmd):
        check_remote(cmd)


def analyse(cmd, cwd, depth=0, ps=False):
    if depth > 4:
        return
    try:
        segs = tokenize(cmd, ps)
    except ValueError:
        raw_fallback(cmd)
        return
    try:
        segs2 = tokenize(cmd, ps, posix=False)
    except ValueError:
        segs2 = []
    for i, seg in enumerate(segs):
        check_segment(seg, cmd, cwd, depth, ps, segs2[i] if len(segs2) == len(segs) else None)
    if not ps:
        # A substitution inside a double-quoted word is one token above; check its command on its own.
        for body in subst_bodies(cmd):
            analyse(body, cwd, depth + 1)
    if depth == 0:
        for seg in segs2:
            env, _ = split_prefix(seg)
            scan_gh(seg, env, cwd, cmd, ps)


HARMLESS_MERGE = re.compile(r"merge(?:statestatus|able|commit\w*|dat|dby|d)(?![a-z0-9_])")
CTRL = r"(?:(?:do|then|else|elif|if|while|until|!|\{)[ \t]+)*(?:[A-Za-z_]\w*=[^\s$`\"'()]*[ \t]+)*"
SCRIPT_RUN = re.compile(
    r"(?P<head>^[ \t]*" + CTRL + r")(?P<prog>node|python3?|ruby|perl|php)(?P<sp>[ \t]+)"
    r"(?P<script>[~./\w][^\s\"'$`;&|<>()]*\.(?:js|mjs|cjs|py|rb|pl|php))(?=\s|$)")
DATA_HEAD = re.compile(
    r"^(?P<head>[ \t]*" + CTRL + r")(?P<prog>jq|echo|printf|grep|egrep|rg|cat|sleep|date|wc|head|tail|sort|uniq|"
    r"test|\[\[?|ls|stat|tr|cut|basename|dirname|seq|true|false|pwd|realpath)(?=\s|$)(?P<rest>.*)$", re.S)


def subst_bodies(text):
    """Bodies of the `$( )` and backtick substitutions in text that are not inside single quotes."""
    out, i, n, q = [], 0, len(text), None
    while i < n:
        c = text[i]
        if q == "'":
            if c == "'":
                q = None
        elif q == "$'":
            # ANSI-C quote $'..': a backslash escapes the next character, so \' does not end it.
            if c == "\\":
                i += 1
            elif c == "'":
                q = None
        elif c == "\\":
            i += 1
        elif q is None and text.startswith("$'", i):
            q = "$'"
            i += 2
            continue
        elif c == "'" and q is None:
            q = "'"
        elif c == '"':
            q = None if q == '"' else '"'
        elif text.startswith("$(", i):
            depth, j, iq = 1, i + 2, None
            while j < n and depth:
                d = text[j]
                if iq == "'":
                    iq = None if d == "'" else iq
                elif d == "\\":
                    j += 1
                elif d in "'\"":
                    iq = d if iq is None else (None if iq == d else iq)
                elif iq is None and d == "(":
                    depth += 1
                elif iq is None and d == ")":
                    depth -= 1
                j += 1
            out.append(text[i + 2:j - 1] if depth == 0 else text[i + 2:])
            i = j
            continue
        elif c == "`":
            e = text.find("`", i + 1)
            out.append(text[i + 1:] if e < 0 else text[i + 1:e])
            i = n if e < 0 else e + 1
            continue
        i += 1
    return out


def data_view(text, depth=0):
    """Text for the merge-word checks only. The arguments of a program that only handles data (jq, echo,
    test, or node/python running a script file) are dropped, but the commands inside their `$( )` stay,
    so a merge word inside a quoted message or JSON text is not read as a command. Other text is unchanged."""
    if depth > 4:
        return text
    parts, last = [], 0
    for a, b in split_simple(text):
        seg = text[a:b]
        m = SCRIPT_RUN.match(seg)
        if m:
            head, rest = m.group("head") + "scriptrun " + m.group("script"), seg[m.end():]
        else:
            m = DATA_HEAD.match(seg)
            if not m:
                continue
            head, rest = m.group("head") + m.group("prog"), m.group("rest")
        subs = subst_bodies(rest)
        parts.append(text[last:a] + head + ' ""' + "".join(" ; " + data_view(x, depth + 1) for x in subs))
        last = b
    parts.append(text[last:])
    return "".join(parts)


def script_neutral(text):
    """Replace the interpreter word of a script-file run (`node file.js`) so it is not read as inline code."""
    parts, last = [], 0
    for a, b in split_simple(text):
        m = SCRIPT_RUN.match(text[a:b])
        if m:
            parts.append(text[last:a] + m.group("head") + "scriptrun" + m.group("sp") + text[a + m.start("script"):b])
            last = b
    parts.append(text[last:])
    return "".join(parts)


def subst_after_gh(text):
    """True when a substitution sits in the arguments of a `gh pr` / `gh api` command (up to the end of that
    command, or the `)` that closes an enclosing substitution), so its output could choose the subcommand or path."""
    for m in re.finditer(r"(?<![\w-])['\"]?gh(?:\.exe)?['\"]?\s+(?:-\S+\s+)*['\"]?(?:pr|api)['\"]?(?![\w-])", text, re.I):
        i, depth, q, n = m.end(), 0, None, len(text)
        while i < n:
            c = text[i]
            if q == "'":
                if c == "'":
                    q = None
            elif c == "\\":
                i += 1
            elif c == "'":
                q = "'"
            elif c == '"':
                q = None if q == '"' else '"'
            elif c == "`" or text.startswith("$(", i):
                return True
            elif q is None and c in ";&|\n":
                break
            elif q is None and c == "(":
                depth += 1
            elif q is None and c == ")":
                depth -= 1
                if depth < 0:
                    break
            i += 1
    return False


GH_WORD = re.compile(r"(?<![\w-])gh(?:\.exe|\.cmd)?(?![\w-])")
EXEC_WORD = re.compile(r"(?<![\w-])(?:bash|sh|zsh|dash|ksh|pwsh|powershell|cmd|eval|iex|invoke-expression|"
                       r"source|start-process|saps|python3?|node|perl|ruby|php)"
                       # Not a file name such as cmd.txt or node.json; .exe and a version (python3.11) still count.
                       r"(?![\w-]|\.(?!exe(?![\w-])|\d)\w)|<<<")
HEREDOC = re.compile(r"(<<-?[ \t]*(['\"]?)(\w+)\2[^\n]*\n)(.*?)(\n[ \t]*\3[ \t]*)(?=\n|$)", re.S)
MSG_BAD_INPUT = "session-guard hook: could not read the tool call, so it is refused."


PS_VALUE_STMT = re.compile(r"(?:^|(?<=[;{(\n]))([ \t]*)\$\w+(?:[.\[][^\s=|;]*)?[ \t]*(?=[-+*/]?=|\|)")
PS_FOREACH = re.compile(r"(?i)\bforeach[ \t]*\([ \t]*\$\w+")


def ps_neutralise(text):
    """PowerShell: a statement that starts with a variable assignment, member access or pipe is a value, not a program."""
    text = PS_FOREACH.sub("foreach ( x", text)
    return PS_VALUE_STMT.sub(lambda m: m.group(1) + "x", text)


MERGE_INTENT = re.compile(r"pr[\s(]+merge\b|pulls/[^\s'\"]*merge\b|merge(?:PullRequest|Branch)|enablePullRequestAutoMerge", re.I)


def merge_intent(text):
    """True when the text names a merge operation (not the bare word in prose)."""
    text = re.sub(r"['\"]\s*\+\s*['\"]", "", text)
    plain = re.sub(r"['\",`+]", " ", text)
    joined = re.sub(r"['\"`\\]", "", text)
    return any(MERGE_INTENT.search(t) for t in (text, plain, joined, urllib.parse.unquote(text),
                                                urllib.parse.unquote(plain), urllib.parse.unquote(joined)))


QUOTED = re.compile(r"""@"[\s\S]*?"@|@'[\s\S]*?'@|"(?:[^"\\]|\\.)*"|'[^']*'""")
PATHEXEC = re.compile(r"(?:^|[;&|\n(][ \t]*)(?:\./|\.\\|~/)\S")
PURE_HEREDOC = re.compile(r"""^"\$\(\s*cat\s*(?:<<-?\s*['"]?\w+['"]?[ \t]*\n\s*\w+\s*|[\w./~-]+\s*)\)"$""")
VALUE = r"""(?P<val>@"[\s\S]*?"@|@'[\s\S]*?'@|"(?:[^"\\]|\\.)*"|'[^']*'|[^\s"']+)"""
TEXT_OPT = re.compile(r"""(?P<opt>(?:^|(?<=\s))(?:-[A-Za-z]*m|--message|-b|--body|--title|-t|--search|--grep)(?:=|[ \t]+))""" + VALUE)
FIELD_OPT = re.compile(r"""(?P<opt>(?:-f|-F|--field|--raw-field)[ \t]+(?:body|title)=)""" + VALUE)
ECHO_LIKE = {"echo", "grep", "egrep", "rg", "select-string", "write-host", "write-output"}
PROSE_HEAD = re.compile(
    r"""^\s*(?:[A-Za-z_]\w*=\S*\s+)*(?:&\s+)?(?:\S*[/\\])?"""
    r"""(?P<prog>git|gh|echo|grep|egrep|rg|Select-String|Write-Host|Write-Output)(?:\.exe)?(?![\w-])(?P<rest>.*)$""",
    re.I | re.S)
GIT_PROSE_SUB = re.compile(r"^(?:\s+(?:-C|-c)\s+\S+|\s+--\S+)*\s+(?:commit|log|tag)\b")
GH_PROSE_SUB = re.compile(r"^(?:\s+-\S+(?:\s+\S+)?)*?\s+(?:pr\s+(?:create|comment|edit|list|view|review|checks|status)|issue\s+\w+)\b")


def split_simple(text):
    """(start, end) of each simple command; quote aware, splits on ; newline & |."""
    out, start, i, n, q = [], 0, 0, len(text), None
    while i < n:
        c = text[i]
        if q is None and (text.startswith('@"', i) or text.startswith("@'", i)):
            end = text.find(("\n" + text[i + 1] + "@"), i)
            i = (end + 3) if end >= 0 else n
            continue
        if q == "'":
            if c == "'":
                q = None
        elif q == '"':
            if c == "\\":
                i += 1
            elif c == '"':
                q = None
        elif c == "\\":
            i += 1
        elif c in "'\"":
            q = c
        elif c in ";\n&|":
            out.append((start, i))
            start = i + 1
        i += 1
    out.append((start, n))
    return out


def _blank(m):
    val = m.group("val")
    if ("$(" in val or "`" in val) and not PURE_HEREDOC.match(val):
        return m.group(0)
    return m.group("opt") + '""'


def blank_prose(text):
    """Blank the text values of options (and the quoted words of echo/grep) of non-exec programs."""
    parts, last = [], 0
    for a, b in split_simple(text):
        seg = text[a:b]
        m = PROSE_HEAD.match(seg)
        new = seg
        if m:
            prog, rest = m.group("prog").lower(), m.group("rest")
            if prog in ECHO_LIKE:
                new = QUOTED.sub(lambda q: q.group(0) if ("$(" in q.group(0) or "`" in q.group(0))
                                 and not PURE_HEREDOC.match(q.group(0)) else '""', seg)
            elif (prog == "git" and GIT_PROSE_SUB.match(rest)) or (prog == "gh" and GH_PROSE_SUB.match(rest)):
                new = FIELD_OPT.sub(_blank, TEXT_OPT.sub(_blank, seg))
            elif prog == "gh" and re.match(r"^(?:\s+-\S+(?:\s+\S+)?)*?\s+api\b", rest):
                new = FIELD_OPT.sub(_blank, seg)
        parts.append(text[last:a] + new)
        last = b
    parts.append(text[last:])
    return "".join(parts)


def variants(text):
    low = text.lower()
    return low, re.sub(r"['\"\\{}`]", "", low)


def main():
    try:
        return _main()
    except Exception:
        sys.stderr.write("session-guard hook: unexpected error while checking this call, so it is refused.\n")
        return 2


def _main():
    global STRICT_OK
    _T0[0] = time.monotonic()
    try:
        data = json.load(sys.stdin)
    except ValueError:
        data = None
    if not isinstance(data, dict):
        sys.stderr.write(MSG_BAD_INPUT + "\n")
        return 2
    tool = str(data.get("tool_name") or "")
    cwd = data.get("cwd") or os.getcwd()
    if tool.lower().startswith("mcp__"):
        ti = data.get("tool_input")
        try:
            check_mcp(tool, ti if isinstance(ti, dict) else {}, cwd)
        except Deny as d:
            sys.stderr.write(str(d) + "\n")
            return 2
        return 0
    if tool not in ("Bash", "PowerShell"):
        return 0
    ti = data.get("tool_input")
    if ti is not None and not isinstance(ti, dict):
        sys.stderr.write(MSG_BAD_INPUT + "\n")
        return 2
    command = (ti or {}).get("command") or ""
    if not isinstance(command, str):
        sys.stderr.write(MSG_BAD_INPUT + "\n")
        return 2
    command = re.sub(r"\\\r?\n", "", command)
    RAW_CMD[0] = command
    if tool == "PowerShell":
        command = re.sub(r"`\r?\n", "", command)
    bodies = [m.group(4) for m in HEREDOC.finditer(command)]
    stripped = HEREDOC.sub(lambda m: (m.group(1) + m.group(5)) if m.group(2) else m.group(0), command)
    unq = QUOTED.sub('""', stripped).lower()
    exec_present = bool(EXEC_WORD.search(unq) or PATHEXEC.search(QUOTED.sub('""', stripped)))
    ps_tool = tool == "PowerShell"
    an = command if exec_present else blank_prose(stripped)
    COMPOUND[0] = len([1 for a, b in split_simple(an) if an[a:b].strip()]) > 1
    vs = variants(an)
    gh_present = any(GH_WORD.search(v) for v in vs)
    # The merge word counts where it can be a command, a subcommand or an API path; not in the data
    # arguments of jq / echo / script runs, and not in field names such as mergeStateStatus.
    # Inline code (node -e, python -c, bash -c, eval ...) keeps the old rule: the word anywhere counts.
    inline_exec = bool(EXEC_WORD.search(QUOTED.sub('""', script_neutral(stripped)).lower())
                       or PATHEXEC.search(QUOTED.sub('""', stripped)))
    hv = vs if (ps_tool or inline_exec) else variants(data_view(an))
    merge_present = any("merge" in HARMLESS_MERGE.sub("", v) for v in hv)
    STRICT_OK = strict_simple(command)
    try:
        if exec_present and any(merge_intent(b) for b in bodies) and not STRICT_OK:
            raise Deny(MSG_FORM)
        intent = merge_intent(an)
        if intent and re.search(r"(?:^|[;&|{(\s])[&.]\s*\(", QUOTED.sub('""', an)):
            raise Deny(MSG_FORM)
        if intent and (gh_present or exec_present):
            RISKY[0] = True
            info = parse_strict(command)
            if info is None:
                raise Deny(MSG_FORM)
            check_pr_merge(info["rest"], {}, cwd, info["repo"])
        if gh_present and subst_after_gh(an):
            raise Deny(MSG_DYNAMIC)
        # A program taken from a variable can get its words from anywhere (an assignment, a file,
        # printf -v), so here the raw word counts, also in data arguments and field names.
        if any("merge" in v for v in vs) and DYNAMIC_PROG.search(ps_neutralise(an) if tool == "PowerShell" else an):
            raise Deny(MSG_DYNAMIC)
        if exec_present and merge_present and not STRICT_OK and ("$" in an or "`" in an):
            raise Deny(MSG_DYNAMIC)
        if gh_present and exec_present and not STRICT_OK:
            if merge_present:
                raise Deny(MSG_FORM)
            if "$" in an or "`" in an or re.search(r"[\"']\s*\+\s*[\"']", an):
                raise Deny(MSG_DYNAMIC)
        if not any(re.search(r"\b(?:git|gh|ssh|scp|sftp|rsync|eval|iex|Invoke-Expression)\b", v) for v in vs) \
                and not gh_present:
            return 0
        if gh_present:
            check_hardening_cmd(command, cwd, ps=(tool == "PowerShell"))
        analyse(an, cwd, ps=(tool == "PowerShell"))
        if RISKY[0]:
            check_pause()
    except Deny as d:
        sys.stderr.write(str(d) + "\n")
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main())
