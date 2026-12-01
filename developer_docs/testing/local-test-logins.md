# Local test logins

Scope: databases on the developer's own machine only. Production rules do not change.

1. Never change, lock or log out the developer's own login. This is the hard limit.
2. Before you add a privilege or change a login on a local database, confirm that the target user is the shared QA user. Do not take the user id from old test notes or grant files. To confirm, read the login name of that user in the database and compare it with the QA user's login name in your local notes. If you cannot confirm it, make no change and ask on the hub.
3. Agents may create users, set privileges and change test data freely, and may delete or clean up test data without asking (see [database access](../rules/database-access.md)). Agents use one shared local QA user for logins, not the developer's login. Agents create it themselves. Its password is in a QA-only credentials file outside the repo. Use it only through the cred-run helper. Never print it.
   The cred-run helper is not in the repo. It is part of each developer's local Claude Code hooks setup. It loads one labelled credentials line into an environment variable for one command. It never prints the value.
4. If a login fails, first check the stored hash and clear the app cache (disable and enable the app).
5. Never change the password of the developer's own account. Other local accounts may be changed.
6. Post every change to a local account (created user, privileges, QA password) on the team hub in one line, so the developer knows.
7. After a local database restore or refresh, check that the QA user and the developer's login both work before you say the work is done.
8. Never scan the credentials files, never loop over or mask their lines, and never print a password.

## Old deploy-branch wars: empty menu

An old deploy branch has an older `Privileges` enum. If the QA user has a privilege name that the old enum does not know, the old war cannot load the privileges. The menu is then empty.

Before an old-branch e2e, run `scripts/qa-branch-privs.sh <git-ref> <QA WEBUSER id> <QA login name>`. It writes an apply SQL file and a restore SQL file. Run the apply file with your db-guard wrapper, run the e2e, then run the restore file.

The files change only rows of the QA user, after a login name check. Never use the script on production or on the developer's own login. It also lists enum names that only the old branch has. Grant those in the old war if a test needs them.

Related: [security rules](../rules/security.md), [Playwright workflow, section 1](playwright-e2e-workflow.md#1-login-and-department-selection).
