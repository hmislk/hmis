# Merge rules for dev-hub team sessions

Moved from the root CLAUDE.md; each rule there links here.

Dev-hub team sessions (the user's own Claude sessions) may open a PR without asking when the work was agreed on the hub or comes from an assigned issue. They may merge into `development` only when ALL hold:
1. A `REV OK <sha> — <member name>` on the head sha, from a member whose session did not write the PR. A bare unsigned one does not count. All members post from one shared GitHub account, so the GitHub author is the same on every comment. The REV OK counts only when the reviewing member's own session posted it and signed it with its own name. No session posts or signs a REV OK for another member. The merger checks the hub log for the reviewer's `For sessions: REV OK <sha>` line. If the hub log has no such line, the REV OK does not count. The session-guard hook checks the PR part: it refuses a `gh pr merge` into `development` when no PR comment or review has a line `REV OK <10+ characters of the head sha> — <member>`, or when a `REV CHG` line is newer than the last such REV OK.
   For a PR that changes money, stock or bill code, rule 1 also needs the 4 break-it answers in the review comment. A REV OK without them is not valid. See the Break-it questions step in `.claude/skills/merge-gate/SKILL.md` (Phase 1).
2. CI green.
3. CodeRabbit has reviewed the head sha: its commit status for that sha has state `success` and the description is exactly `Review completed`. Any other description counts as no review (for example "Review rate limited", "in progress"). A rate-limited CodeRabbit still shows green in `gh pr checks`, so read the description: `gh api repos/hmislk/hmis/commits/<sha>/statuses --jq '[.[]|select(.context|test("CodeRabbit";"i"))][0]|.state+" | "+.description'`. The other way to pass: the PR records `CR skipped: <reason>`. On a hardening PR, CodeRabbit is skipped by default: the body starts with `@coderabbitai ignore`, and the PR records `CR skipped: hardening` ([security.md](../rules/security.md)).
4. Review threads resolved.
5. Merged with `gh pr merge <N> -R hmislk/hmis --merge --match-head-commit <full sha>` (this repo uses merge commits, not `--squash`). Merge with one command, as the merge-gate skill describes. Read the gate facts first, in a separate command: CodeRabbit description, open-thread count, CI, head sha.
6. Then delete the head branch (`git push origin --delete <branch>`) unless an open PR targets it (`gh pr list --base <branch> --state open` is not empty; deleting it closes stacked PRs) or it is `development`, `master` or a deploy branch.
7. Never `--admin`.
8. The PR author merges. A reviewer merges only after the author posts "MERGE YOURS <PR>" on the hub. Before `gh pr merge`, the member who merges posts "#<PR> MERGING" on the hub, so two sessions do not merge the same PR at the same time.
   - Before the member posts "#<PR> MERGING", the member runs `check_inbox` once. After posting it, the member waits 2 minutes for a HOLD. The member merges only if no HOLD comes.
   - A member never merges while the hub listener of that session is down. Restart the listener first.
   - After "#<PR> MERGING", the member runs the merge promptly, or posts HOLD (withdrawn). If the member stays silent, another member may take over after the silence time the first member stated.
   - The author may not be a hub member (an outside developer). Then the member who posted the E2E PASS on the head merges. If no e2e is needed, the member who posted the REV OK merges.
   - Before the merge, that member posts "#<PR> MERGING in 10 min" on the hub and waits 10 minutes. The member merges only if no member objects.
   - The full gate still applies, rule 5 too (merge with `--match-head-commit`). The author is not a member, so any member whose session wrote no commit on the PR may give the REV OK. The REV OK, and the E2E PASS when an e2e is needed, must be on the head sha. CI is green, CodeRabbit shows `Review completed` on the head sha or the PR has `CR skipped`, and 0 threads are open.
   - A PR that changes money, clinical meaning, a flow or a design needs the user's OK first (see CLAUDE.md, "Discuss with the user only").
   - After the merge, the merger writes one short comment to the author on the PR and closes the hub task.
9. The PR body has a `Production steps` section. It gives each step production needs after the deploy (config option key and value, migration, restart, data step), or says `none`. A PR without the section is not ready to merge.
If the author is not sure the fix is right, two members must e2e-test it before merge (the author plus one other, on a different machine/app) and record both results on the PR. Minor changes need only the REV OK.
Also: never merge into `master` or any `*-production` / `*-staging` branch; merging deploys and stays the user's call. Opening hotfix PRs to them is fine.

A session never merges to a live branch (master, `*-production`, `*-staging`) without the user's OK, by any means.

## "Done" criteria

For work that needs an e2e test:
1. Before the code, the author and the tester agree the pass/fail "done" criteria.
2. Each criterion names its measure: a screen, a query or a counter. Example: "the settle sends no temporary-table statements, counted with the MySQL statement counter".
3. A reviewer may add a criterion during the REV.
4. One failed criterion fails the e2e.
5. Write the criteria and measures in the issue. The repo is public. Put hardening criteria, and criteria with hospital data, in the hub task notes.
