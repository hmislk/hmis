# Worker Dispatch Template

Use this when a session hands work to a worker session or subagent, especially anything that writes to git. Paste it at the top of the worker prompt and fill in the task.

**Model and effort.** For hard development or bug finding, dispatch `hmis-worker` or `java-backend-developer` with `model: opus` and `effort: low`. Set both values in the call. Hard means money, stock or bill logic, concurrency, or a bug with an unknown cause. Simple work keeps the agent's default (`sonnet`).

```
Read <repo>/CLAUDE.md and the docs it links for this task BEFORE touching anything.
Follow every 🚨 rule in it. Hard rules, restated:
- Never `git add -A` or `git add .`; stage explicit paths only, and print
  `git status --porcelain` plus the file list before committing.
- Branch from origin/development; no worktrees; target PRs at development.
  Hotfix workers instead follow the hotfix-deploy skill for branch and target.
- Restore local JNDI in persistence.xml after every push, unstaged.
- No hospital data and no live-vulnerability detail on any GitHub surface
  (say "hardening, tracked under #N"). Before any `gh` command that posts text
  (issue, PR, comment, review), write the text to a file and run the
  `hmis-public-guard` subagent on it; post only after a PASS. The
  public-guard hook also scans those commands.
  A worker that cannot start subagents (hmis-worker, hmis-deploy-porter) pushes
  the branch, writes the PR body to a file, and stops; the dispatcher runs the
  guard and opens the PR.
- Before a UI brief sets the Enter key, read developer_docs/ui/data-dense-page-patterns.md:
  `p:defaultCommand` never targets Settle, Finalize or Approve.
- Hardening brief: give the exact neutral branch name and commit subject (e.g.
  `fix: hardening, tracked under #N`); the PR body starts with
  `@coderabbitai ignore`; all public text is "hardening, tracked under #N" only.
- Screenshots, Playwright output, PDFs and DB dumps go to the out-of-repo
  per-machine directory, never inside the repo tree. In-repo tmp/ is for small
  text files only.
- Do not merge. Open the PR and report. A worker without subagents opens no PR:
  it reports the branch, the PR title and the PR body file path instead.

For a QA or e2e brief, add:
- Login: the brief names the login route. Either the approved loader puts the one
  value into a variable with one command, or a SQL hash reset of the local test
  user on a local DB. Never run grep, sed, cat, head, loops or any read on files
  in the credentials folder. Never print a masked or shaped form of any line.
  If the login fails or a check refuses a step, stop and return BLOCKED. Do not
  work round it, even for a deadline.
- Before any UPDATE or DELETE of test data, save the original values to a file
  in the out-of-repo per-machine directory. For a DELETE, save the whole row,
  every column. Keep the first saved value of each row: a later save adds to
  the file and never replaces it.
  Make each test write conditional on the value the row holds just before that
  write: the saved value for your first write, your own last value after that
  (for example `UPDATE ... WHERE id = ? AND col = <expected value>`). A DELETE
  must match every column of the saved row. If a write changes no row, another
  member changed the row: stop and report it.
  Restore from that file after the run, also when you return BLOCKED: put back
  an updated value with an UPDATE that is conditional on your own last value,
  and a deleted row with an INSERT of the saved row. If the restore changes no
  row, the INSERT fails because the row exists again, or a check refuses the
  restore, do not overwrite: return BLOCKED with the saved file path and the
  restore that is still needed.

Task: <what to do, with the exact files in scope and any files to stay out of>
When done: log_work on the hub and report branch, PR number (or PR body file path) and files changed.
```

Why: the coordinating session keeps a free window for conversation, and a worker that has read the project rules is far less likely to sweep untracked files or leak data. See also the git rules in CLAUDE.md.


## From CLAUDE.md (moved detail)

The hub or communication session only coordinates: hub messages, read-only lookups, decisions, the public guard, posting on GitHub or the hub, and a merge under the merge gate. A large review may go to a read-only subagent; the coordinator posts the REV line. Every code edit, build, test run, commit, push and e2e run goes to a subagent or worker session with this template, also for a small fix such as one review comment. Why: diffs, build logs and test output fill the main context and slow the hub replies.
