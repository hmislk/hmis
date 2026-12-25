# Local test logins

Scope: databases on the developer's own machine only. Production rules do not change.

1. Never change, lock or log out the developer's own login. This is the hard limit.
2. Before you add a privilege or change a login on a local database, confirm that the target user is the shared QA user. Do not take the user id from old test notes or grant files. To confirm, read the login name of that user in the database and compare it with the QA user's login name in your local notes. If you cannot confirm it, make no change and ask on the hub.
3. Agents may create users, set privileges and change test data freely, and may delete or clean up test data without asking (see [database access](../rules/database-access.md)). Agents use one shared local QA user for logins, not the developer's login. Agents create it themselves. Its password is in a QA-only credentials file outside the repo. Use it only through the cred-run helper. Never print it.
   The cred-run helper is not in the repo. It is part of each developer's local Claude Code hooks setup. It loads one labelled credentials line into an environment variable for one command. It never prints the value.
4. If a login fails, first check the stored hash and clear the app cache: restart the domain with `stop-domain`, then `start-domain`. Never use `disable` + `enable` ([why](playwright-e2e/privileges-config.md#97-dont-disable--enable-the-app-to-clear-the-l2-cache--restart-the-domain)).
5. Never change the password of the developer's own account. Other local accounts may be changed.
6. Post every change to a local account (created user, privileges, QA password) on the team hub in one line, so the developer knows.
7. After a local database restore or refresh, check that the QA user and the developer's login both work before you say the work is done.
8. Never scan the credentials files, never loop over or mask their lines, and never print a password.
9. Set other variables before the cred-run helper. Put the program itself right after `--`, for example `HUSER=<QA login> cred-run.sh <file> <key> HPW -- node /abs/path/login.js`. The local credentials guard refuses `env`, `sh -c`, `export` and similar commands after `--`, because they can print the loaded value. The Playwright MCP tools cannot read an environment variable, so an e2e that logs in with the QA password uses a Node Playwright script.
10. Run the QA password helper as the developer's own OS login. It writes the file for every local account that runs tests. A different OS login cannot read the developer's home folder, so the helper writes no file. The helper worked when it prints two `done:` lines.
11. Every computer that runs tests has the shared QA user. To check it, do one real login through the app. Report only `QA login OK` or `QA login FAIL`, with the date, in one line on the team hub. A credentials file alone is not proof. If you write to the local database through `db-guard`, also check that the database has a `db-guard` target.
12. Put this line in every brief for an e2e or QA run: `login = shared QA user via cred-run; never ask the user for a login; never use the developer's login`.
13. Before you ask the user for a login or an access, run `git fetch` and read this page on `origin/development`. A checkout of a hotfix or deploy branch can hold an old copy or no copy: `git show origin/development:developer_docs/testing/local-test-logins.md`.

## Old deploy-branch wars: empty menu

An old deploy branch has an older `Privileges` enum. If the QA user has a privilege name that the old enum does not know, the old war cannot load the privileges. The menu is then empty.

Before an old-branch e2e, run `scripts/qa-branch-privs.sh <git-ref> <QA WEBUSER id> <QA login name>`. It writes an apply SQL file and a restore SQL file. Run the apply file with your db-guard wrapper, run the e2e, then run the restore file.

The files change only rows of the QA user, after a login name check. Never use the script on production or on the developer's own login. It also lists enum names that only the old branch has. Grant those in the old war if a test needs them.

## Privileges for admin-side tests

An admin-side e2e (payment schemes, discounts, cashier checks, pharmacy sales) fails one missing privilege at a time. Grant all of them before the test starts.

1. To set up payment schemes and discounts, the QA user needs `Admin`, `AdminPrices` (Manage Pricing) and `MembershipSchemes` (Discount Schemes button) in its login department.
2. A cashier check needs `AcceptPaymentForOpdBatchBills` for OPD, or `AcceptPaymentForPharmacyBills` for pharmacy.
3. A pharmacy sale needs a pharmacy department with stock. Add a `WEBUSERDEPARTMENT` row for the QA user and grant the privileges in that department.
4. Before the e2e, grep the menu XHTML for the `hasPrivilege` checks on the click path. Grant every privilege you find, all at once.
5. Grant and retire the privileges through `db-guard` on the local database only. Retire them when the test ends. Post one line on the team hub (rule 6).
6. Brief test agents to reuse the existing test patients and to do one sale per check. Long sale forms use many turns, and an agent can reach its turn limit.

Related: [security rules](../rules/security.md), [Playwright workflow, section 1](playwright-e2e-workflow.md#1-login-and-department-selection).
