---
name: public-repo-leak-runbook
description: >
  Runbook for when junk, binary artifacts or data (screenshots, dumps, patient-identifiable
  renders, credentials) were pushed to the PUBLIC hmislk/hmis repo, for example by a scripted
  `git add -A`. Use immediately when such a push is noticed. Deleting a branch or a force-push
  does NOT purge it; only a GitHub Sensitive Data Removal request filed by the repo owner clears
  dangling commits, cached PR views and forks.
allowed-tools: Bash, Read
---

# Public repo leak runbook

The first member who sees the leak leads the incident until the user takes over. Speed matters: the content is public from the moment of the push.

1. **Record first, on the hub only.** Write down the PR URL, the first bad commit SHA and all comment ids. Do this before any delete.
2. **Stop the source.** If a batch, loop or worker session is still running and committing, `TaskStop` it.
3. **Credentials:** treat any exposed credential as compromised. Only the user rotates it. Tell the user at once: hub `ask_user` plus Telegram. Until the team has a night-contact rule, reach the user through the hub (ask_user) and Telegram, and keep doing the steps a member may do alone.
4. **Close the PR, then delete the feature branch.** Do not describe the leaked content in the close reason. Do not force-push or force-reset.
   ```bash
   gh pr close <N>
   git push origin --delete <branch>
   ```
   If the PR head is in a fork, close the PR and do not contact the fork owner. Deleting our branch does not remove a fork copy. Go to step 7 and the removal request.
   Never delete `development`, `master`, `*-production` or `*-staging`. If the leak is already merged into `development`, do not try to rewrite it. Tell the user at once. The user decides. A member may prepare a revert PR to `development` under the normal merge gate. A revert removes the files from the tip only. Never touch `*-production` or `*-staging` without the user.
5. **A deleted branch does NOT purge the data.** The commits stay reachable by SHA, in cached PR views, in clones and in forks. For patient data or credentials, the GitHub Sensitive Data Removal request (repo owner or user) stays required. Plain junk with nothing sensitive needs no request.
6. **Delete comments that quote the leak.** Delete bot comments (for example the CodeRabbit summary) and other issue or inline comments that quote a leaked file name or content. List each one for the removal request.
   ```bash
   gh api -X DELETE repos/hmislk/hmis/pulls/comments/<id>
   gh api -X DELETE repos/hmislk/hmis/issues/comments/<id>
   ```
   A submitted review body (for example a CodeRabbit review) cannot be deleted with the REST API. If it quotes the leak, minimize it with the GraphQL `minimizeComment` mutation (classifier `OUTDATED` or `ABUSE`). List it in the removal request.
7. **List ALL forks:** `gh api repos/hmislk/hmis/forks --paginate`. Forks share the object store, so any fork can reach the SHA, whenever it was made. Add them to the removal request. Members never contact fork owners themselves.
8. **Clear a stuck index (local):** if a killed git process left `.git/index.lock`, confirm no git process is running (`pgrep -a git`), then `rm .git/index.lock`. Do not use `git add -A` to "recover".
9. **Keep the good work.** If the branch had good commits, make a new branch from `origin/development` and cherry-pick only those. Delete the old local branch. Never push it again.
10. **Removal request.** The user or owner files it. Pick the form category that fits (individual PII, or credentials). Give the user:
   - the PR URL(s) and their count (cached views persist),
   - the first changed / dangling commit SHA(s) by name,
   - the deleted and minimized comment list and the fork list.
11. **Log a hub incident** with `log_work` (title, folder, branch, status) on the private dev-hub. Put the detail there, not on GitHub.
12. **Prevent a repeat:** check that `.gitignore` covers the artifact type, and that the worker was told the rules (see `developer_docs/process/worker-dispatch-template.md`).

**Who does what.** A member alone: steps 1, 2, 4 (not a merged leak), 6, 7, 8, 9, 11, and the removal-request text on the hub. The user: rotating a credential, filing the removal request, and any leak merged into `development`. The user may be asleep. The member keeps working on the alone steps.

Public-surface rule: do not describe the leaked content, counts, or any patient detail in issues, PR comments or commit messages. Say only that an accidental commit was removed, tracked under the relevant issue number.


## From CLAUDE.md (moved detail)

a force-push or branch delete does not purge pushed junk or data.
