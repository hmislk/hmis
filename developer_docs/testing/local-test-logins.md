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

Related: [security rules](../rules/security.md), [Playwright workflow, section 1](playwright-e2e-workflow.md#1-login-and-department-selection).
