# Git rules (detail)

Moved from the root CLAUDE.md; each rule there links here. The rules are unchanged.

- `git add`: never `git add -A` or `git add .`. Stage explicit paths only. This repo can carry many untracked local artifacts, so a sweep is a data-leak risk, not just noise. A scripted commit must print `git status --porcelain` and the exact file list, and refuse any path outside the intended set.
- Session guard: `.claude/hooks/session-guard.py` refuses merges and pushes to deploy branches. The one exception is `gh pr merge` with an explicit `-R buddhika75/dev-hub` or a full dev-hub PR URL, and no env assignment on the command line. Pushes are unchanged.
- Session guard, wiki: a plain push to master is allowed when the remote push URL is exactly `hmislk/hmis.wiki` (https or ssh). Force, delete, `--all`/`--mirror`, wildcard refspecs, `-c` overrides, env assignments, chained commands and any other or unproven remote stay refused. Merges are not allowed for the wiki.
- Branching: branch from `origin/development` and target PRs at `development`, never `master` (hotfixes: use the `/hotfix-deploy` skill). Check for existing code against `origin/development`.
- One PR per issue: before opening a PR for issue #N, run `gh pr list --state all --search N`. If one is open, add to it; if one is merged, the fix is already in `development`. Never open a second PR for the same issue.
- Hotfix branch names: branches targeting a production/staging branch end in `-hotfix` (CI `check-branch` warns otherwise; QA-tested `home-qa*` heads are also accepted). Use the `/hotfix-deploy` skill. Exception: `rh-local-staging` accepts only `development` as the PR head (CI `branch_merge_validation.yml`).
- One open PR per deploy branch: check `gh pr list --state open --base <branch>`; if one exists, add to its branch (even another developer's) and update its title/body. CI `single-deploy-pr` fails the newer PR.
- Merged PR branch: before pushing to an existing PR's branch, run `gh pr view <N> --json state`. If it is MERGED, put the commit on a new branch from `origin/development` and open a new PR; a push to a merged branch never reaches `development`.
- Retired branch names: never target `*-prod`, `*-stg` or `*-migrated`. CI `check-branch` fails such a PR.
- Claude Code hook `.claude/hooks/workflow-check.py` helps with these rules. It stops `gh pr create` to a retired branch name. It warns about: a possible second PR for an issue, a push to a branch whose PR is merged, a deploy-branch PR whose head name is not accepted, and a second open PR to a deploy branch. The hook is a helper. Run the checks above yourself. Tests: `python .claude/hooks/test_workflow_check.py`.
