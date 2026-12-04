# Changing Production Settings

## The rule

The dev-hub team may change **production settings** (configuration options) without asking the user first. The team reports each change after it is done.

This rule covers settings only. It covers any setting. If a change makes a new decision about money, clinical meaning or a business flow that no issue or earlier user answer covers, ask the user first. It was decided by the user on 4 December 2026.

## Steps for each change

1. **Check the code is deployed.** Make sure the deployed branch has the code that reads the setting. A setting with no code behind it does nothing.
2. **Read and save the old value.** Write it down before any change.
3. **Apply the new value.** Use the application's admin page or the configuration API. Never use raw SQL on the configuration table. The application caches values, so a SQL change is not seen.
4. **Read the value back.** Use the same route. Check that it matches what you set.
5. **Verify the output.** Check that a page or print shows the effect. A correct configuration row is not proof. See [Applying config to a live hospital](../../.claude/skills/app-configuration/SKILL.md).
6. **Report on the team hub.** Post the old value, the new value, the system and the time.

## Keys and secrets

Configuration API keys stay in the credentials folder. Never print them, paste them or write them in a commit, issue, PR or comment.

## What still needs the user

- Data writes (any change to records)
- Database migrations
- Merges
- Deploys
- User accounts and privileges

If a change is not only a setting, stop and ask the user.

## How to undo

Restore the saved old value. Use the same route as step 3 (admin page or configuration API). Read it back and verify the output again. Then report the undo on the team hub.
