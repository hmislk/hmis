# Changing Production Settings

## The rule

The dev-hub team may change **production settings** (configuration options) without asking the user first. The team reports each change after it is done.

This rule covers settings only. It covers any setting. If a change makes a new decision about money, clinical meaning or a business flow that no issue or earlier user answer covers, ask the user first. It was decided by the user on 4 December 2026.

Each team member changes at most 5 production settings a day (Colombo calendar day). For the 6th and more, the member asks the user first.

## Steps for each change

1. **Check the code is deployed.** Make sure the deployed branch has the code that reads the setting. A setting with no code behind it does nothing.
2. **Read and save the old state.** Write down the old value before any change. Also write down the scope: whether an application-level value, a department-level value, or both existed before the change. For a secret setting, do not save the value (see "Secret settings").
3. **Apply the new value at the scope the code reads.** Check which scope the code reads first. Use the application's admin page or the configuration API. Never use raw SQL on the configuration table. The application caches values, so a SQL change is not seen.
4. **Read the value back.** Use the same route. Check that it matches what you set.
5. **Verify the output.** Check that a page or print shows the effect. A correct configuration row is not proof. See [Applying config to a live hospital](../../.claude/skills/app-configuration/SKILL.md).
6. **Report on the team hub.** Post the old value, the new value, the scope, the system and the time. For a secret setting, post only the key, the system, the time and the fact that it changed. Never post the value.

## Secret settings

This covers every secret setting: passwords, tokens, API keys, and any option the application masks as secret. Configuration API keys also stay in the credentials folder.

- Never print, paste or save the value. Never write it in a commit, issue, PR, comment or hub post.
- Do not save the old value in a note. Get it from the person who owns the secret, or from the credentials folder, if you need it for an undo.
- Post only that the setting changed, with the key, the system and the time.

## Department-level values

The application can hold a value for the whole application and a separate value for one department. The code reads the department value first and uses the application value if no department value exists.

- Change the setting at the same scope that the code reads.
- If a department-level value did not exist before, the change creates a new one. The undo must remove it, so that the setting returns to the same state.
- If no admin page or API route can remove a department-level value, stop. The change needs the user's decision before you make it.

## What still needs the user

- Data writes (any change to records)
- Database migrations
- Merges
- Deploys
- User accounts and privileges

If a change is not only a setting, stop and ask the user.

A setting that switches OFF a money, stock, clinical or security check also needs the user's order, a named watcher, a review date agreed with the user (no switch-back without the user) and a daily count of affected records while it is off. See [autonomy tiers](../process/autonomy-tiers.md).

## How to undo

Return the setting to the same state as before. Restore the saved old value at the same scope, and remove any department-level value that you created. Use the same route as step 3 (admin page or configuration API). For a secret setting, the owner of the secret supplies the old value. Read it back and verify the output again. Then report the undo on the team hub.
