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

1. **Stop the source.** If a batch, loop or worker session is still running and committing, `TaskStop` it first.
2. **Credentials:** treat any exposed credential as compromised. Only the user rotates it. Tell the user at once.
3. **Clear a stuck index:** if a killed git process left `.git/index.lock`, confirm no git process is running (`pgrep -a git`), then `rm .git/index.lock`. Do not use `git add -A` to "recover".
4. **Close the PR, then delete the feature branch.** Do not describe the leaked content in the close reason. Do not force-push or force-reset.
   ```bash
   gh pr close <N>
   git push origin --delete <branch>
   ```
   Never delete `development`, `master`, `*-production` or `*-staging`. If the leak is already merged into `development`, do not try to rewrite it: tell the user at once. A revert commit removes the files from the tip only.
5. **A deleted branch does NOT purge the data.** The commits stay reachable by SHA, in cached PR views, in clones and in forks. For patient data or credentials, the GitHub Sensitive Data Removal request (repo owner or user) stays required. Plain junk with nothing sensitive needs no request.
6. **Delete comments that quote the leak.** Bot review comments (for example CodeRabbit) and other comments that quote a leaked file name or content: delete each one, and list it for the removal request.
   ```bash
   gh api -X DELETE repos/hmislk/hmis/pulls/comments/<id>
   gh api -X DELETE repos/hmislk/hmis/issues/comments/<id>
   ```
7. **List forks** made after the push: `gh api repos/hmislk/hmis/forks --paginate`. Add them to the removal request. Members never contact fork owners themselves.
8. **Removal request.** The user or owner files it. Pick the form category that fits (individual PII, or credentials). Give the user:
   - the PR URL(s) and their count (cached views persist),
   - the first changed / dangling commit SHA(s) by name,
   - the deleted comment list and the fork list.
9. **Log a hub incident** with `log_work` (title, folder, branch, status) on the private dev-hub. Put the detail there, not on GitHub.
10. **Prevent a repeat:** check that `.gitignore` covers the artifact type, and that the worker was told the rules (see `developer_docs/process/worker-dispatch-template.md`).

Public-surface rule: do not describe the leaked content, counts, or any patient detail in issues, PR comments or commit messages. Say only that an accidental commit was removed, tracked under the relevant issue number.


## From CLAUDE.md (moved detail)

a force-push or branch delete does not purge pushed junk or data.
