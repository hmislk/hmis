---
name: metadata-backup
description: Use when a test database is needed with hospital setup data (investigations, fees, medicines, stocks, departments) but without patients, bills, logins or audit data, or when asked for a metadata, master-data or clean test backup of a local HMIS database.
---

# Metadata backup for testing

`metadata_backup.py` (next to this file) makes a `.sql.gz` of one local schema: all tables, but data only for configuration and catalogue tables, plus one web user. The source schema is only read.

## Run

```bash
bash ~/.claude/hooks/cred-run.sh <credentials-file> <mysql-password-key> MYSQL_PWD -- \
  python -I .claude/skills/metadata-backup/metadata_backup.py --db <schema> --mysql-user <mysql-user> --user <hmis-web-user>
```

Option: `--out` (default `~/hmis-metadata-backups`; a path inside a git working tree is refused). Exit code 0 and `check: PASS` mean the file loaded again and the counts are correct. A failed check writes no file.

It refuses a server that is not on this machine. Never point it at staging or production.

## What the file holds

| Data | In the file |
|---|---|
| Items (investigations, services, medicines), categories, report formats, fees, price matrix | All |
| Item batches, department stocks, departments, institutions, settings | All (staff stocks removed) |
| The chosen web user, that person and staff record, privileges, departments, preferences | Only that user |
| Patients, other persons, doctors, other users, bills, payments, drawers, histories, logins, audit, SMS, email | Structure only |

References to removed rows are set to NULL. Passwords, API keys, tokens and gateway user names are cleared, and SMS sending is switched off. The chosen user's password hash stays, so that user can sign in. Two-factor login is switched off and that user's enrollment is removed, because it works only on the source server.

## Restore

```bash
mysql -h127.0.0.1 -u<user> -p -e "CREATE DATABASE testdb"
gzip -dc <file>.sql.gz | mysql -h127.0.0.1 -u<user> -p testdb
```

The file has no audit schema. Give the app an existing or empty audit database. On Linux, check `lower_case_table_names` on the target server.

## Change the content

Edit the `FULL` and `PARTIAL` lists in the script. A new table is structure only until you add it. Never add a table that holds patient, bill or user activity data.

## Known limits

- Institution records keep their contact names, phone numbers and agency balances.
- Consultant names are not kept, so channelling sessions and staff fees have no doctor.
- Ad hoc tables whose names start with `_` are left out completely.
