# Middleware simulator

This tool sends the same requests that the installed lab analyzer middleware sends to HMIS.
It compares each answer and each saved report value with a baseline.
The baseline shows how HMIS worked before the changes of issue #27234 (analyzer runs).

Run it before you merge a change to the result receiving code. The tool is not part of the application package.

## What you need

- Python 3.8 or later. No other package is necessary.
- The `mysql` command line client.
- HMIS on this computer, or on a test server, with a test database.
- One HMIS user for the middleware login. The user needs a department and an institution.

**Use a test database only.** The tool writes patients, bills, samples and reports. The names start with "MWSIM". The rows stay in the database.

## Set up

1. Copy `config.example.env` to a folder outside the repository.
2. Fill in the copy.
3. Mark the test database. Type its schema name to confirm:

   ```
   python3 tools/middleware-simulator/simulate.py --config FILE init --test-schema NAME
   ```

   The tool shows the name of the database server, the port, the schema, and the number of patients and bills. Read them. Then type the schema name again.

Do step 3 again after you restore the database.

**The mark is the statement of a person. It is not a proof that the database is a test database.** `init` refuses a database that has bills or patients of the last 30 days that this tool did not make. For a test database that people used in the last days, add `--allow-recent-data`. In a script, add `--no-question`.

The tool stops before the first case when one of these checks fails:

- The server and the database are on this computer, or the settings file has `SIM_ALLOW_REMOTE=yes`. An environment variable cannot give this permission.
- The database server has the port, the schema and the computer name of the settings. A tunnel to another computer fails here.
- The database has the mark for this database server and this schema.
- The server shows a patient that the tool wrote to the database a moment before.

## Run

```
python3 tools/middleware-simulator/simulate.py --config FILE compare
```

- The result `PASSED` (exit code 0) means: no difference, or approved differences only.
- The result `FAILED` (exit code 1) shows the case, the field, the baseline value and the new value.
- Exit code 2 means that the tool stopped. The message gives the reason.
- Exit code 3 means that the tool has an error.

Do not send other requests to the same test database during the run.

| Command | Use |
|---|---|
| `list` | Shows all cases, and checks that no analyzer type, address, format or special case is missing |
| `compare CASE ...` | Compares only these cases |
| `send CASE` | Runs one case and shows each request, each answer and the record |
| `record` | Writes the baseline |

Tests of the tool itself. They need no server:

```
python3 -m unittest discover -s tools/middleware-simulator/tests
```

## Approve a change

A difference passes only when `approved-changes.json` has it. One entry approves one field of one case.

```json
{
 "changes": [
  {
   "case": "results-ba400",
   "field": "steps[0].response.status",
   "new": 202,
   "reason": "Why the installed middleware still works with this answer",
   "issue": 27235
  }
 ]
}
```

1. Copy `case` and `field` from the output of `compare`.
2. Write the new value in `new`. For a text that changes in each run, use `newPattern` with an exact regular expression. Leave open only the part that changes, for example `[0-9]{8}`. The tool does not use a pattern that also accepts the baseline value, another word or more text. Never leave a result value open.
3. Write the reason and the issue number.
4. Run `compare` again.

The tool shows a warning for an entry that is not used.

## Record a baseline

```
python3 tools/middleware-simulator/simulate.py --config FILE record --code-commit SHA
```

- `SHA` is the full commit of the code that runs on the server. The tool cannot check it.
- Do not record again to hide a difference. Use `approved-changes.json`.
- When you add a case, first run the server with the code of the commit in `baseline/_baseline.json`. Then use `record --replace`. Check in git that the other files did not change.

## Add a case

- **One new request:** put the body in `cases/samples/`. Use placeholders such as `{{sampleId}}` and `{{password}}`. Add the entry to `cases/index.json`.
- **More than one step, or a small change of a request:** add an entry to `cases/scenarios.json`. `replace` changes one text in the file. `minutesLater` moves the analyzer time.
- `samples` names the investigations of the sample. They are in `mwsim/fixtures.py`.
- `origin` is `real` when a middleware program builds this request, and `derived` when no program was found that sends it.
- Add the case to `cases/coverage.json` when it is for a new analyzer type, address or format.

Use synthetic data only. This repository is public.
A control sample number must never be the number of a real patient sample. Use only the sample numbers of the case.

## What the baseline keeps

Each file in `baseline/` is one case. For each request it has the status, the content type and the full answer. It also has the state of the sample, the bill, the investigations, the reports and all report values. An image is kept as length and hash.

`rowsOfOthers` shows if a request wrote to a bill, sample, investigation, report or report value that is not part of the case. It must be `none`. The tool compares a hash of each row before and after each request. If one of these tables has more than 50,000 rows, the tool reads that table only from the first row that it made itself, and it shows a note.

The tool replaces only these texts:

- the sample numbers of the run, at the places where the server writes a sample number
- times of the server that are at most 5 minutes from now; the token shows the format, and a time with an offset shows if this is the zone of the server
- the login name, and the department and the institution of the login user
- the message numbers in an HL7 answer, and the checksum in a Dimension answer (the token shows the number of digits)
- the version of the server in an error page of Payara

Two answers are made shorter. The status and all other answers are kept in full.

- `mwapi.xhtml` gives a web page. The middleware program reads only the text from the first `#{` to the last `}`, so only that text is kept.
- When the server gives status 500 and the HMIS error page, only the name of the page is kept. That page has the login form, which changes with the user interface.

A number in a result value is never replaced.
The baseline shows the behaviour as it is, with its known defects.

## Limits

- **Approval.** The step `approveReports` sets the columns that the approval page sets. The server keeps the rows that it has read in memory, so it does not see a change that this tool makes in the database. So the tool puts an approved copy of the investigation and its reports, with new numbers, on the same sample. The history, email and SMS of the approval page are not made.
- **Java 14 or later.** Some answers end with `: null`, the text of a null pointer error. Java 14 and later give a longer text there. Approve that difference, or record again, when the server gets a new Java version.
