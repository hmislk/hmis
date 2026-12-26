# Analyzer runs, repeats, result history and reagent usage: master design

- Date: 2026-12-24
- Status: direction approved by the product owner. Open decisions are in section 12.
- Decided on 2026-12-24: a result that arrives after approval makes a new report, as now.
- Master issue: #27234
- Earlier work that this builds on: #26982 (reagent rules, analyzer events, Consumption Analysis report)
- Code state: `development` at the date above. Paths are below `src/main/java/com/divudi/` unless stated.

In this document, **[V]** means verified in code and **[P]** means a proposal.

## 1. Intent

Record every result that an analyzer sends, and every repeat. Keep all past values of a report item. Count reagent and consumable usage from the real runs.

Why:

- A new analyzer result overwrites the value on the report. The old value, its time and its analyzer are lost.
- The raw analyzer message is not saved. There is no evidence for an audit.
- A result for an unknown sample number is dropped without a record.
- Reagent usage is set at investigation level only. Repeat, quality control and calibration counts are typed by hand.
- When one report has values from two analyzers and one analyzer repeats, the system cannot count only that repeat.

## 2. Goals, non-goals, anti-goals

**Goals**

1. Store every analyzer message.
2. Record each run (analyzer or manual) and each result of the run.
3. Show the latest value on the report, and all past values in a history view.
4. Count reagent usage from runs, at the level of analyzer and test code.
5. Use the general audit trail for the actions of people.

**Non-goals**

- External quality assessment (proficiency testing) and comparison between laboratories.
- Sigma-metric tools that select the control rules for a test.
- Automatic stock deduction.
- A change to the rules that match a result to a report item.
- A change to the printed report.

**Anti-goals**

- A manual repeat that the system infers from two edits. A user must mark a repeat.
- A resend that counts as a repeat.
- A lost message when processing fails.
- A change to existing fields or constructors. Report values stay as "the current value".

## 3. Current state

### 3.1 Endpoints that receive results [V]

| # | Endpoint | Code | Behaviour |
|---|---|---|---|
| 1 | `POST /api/middleware/test_results` (JSON `DataBundle`) | `ws/lims/MiddlewareController.java` | Main path. Each `ResultsRecord` goes to `LimsMiddlewareController.addResultToReport`. |
| 2 | `POST /api/limsmw/limsProcessAnalyzerMessage` (HL7 `OUL^R22`, ASTM) | `ws/lims/LimsMiddlewareController.java` | R22 results go to the same `addResultToReport`. ASTM goes to an old Sysmex parser. |
| 3 | `POST /api/limsmw/observation` | `LimsMiddlewareController.java` | One value for each call. Matches by value code. |
| 4 | `POST /api/limsmw/sysmex` | `LimsMiddlewareController.java` | Fixed list of haematology codes. |
| 5 | `requests/mwapi.xhtml` | `bean/lab/PatientInvestigationController.java` (`msgFromMiddleware`) | Legacy path through a JSF page. |

### 3.2 What happens to a value [V]

Paths 1 and 2 (`addResultToReport`):

1. Find the sample. If it is not found, return false. The result is dropped.
2. For each patient investigation of the sample, skip it if no report item has this test code.
3. `getUnapprovedPatientReport`: the newest report that is not retired and not approved.
4. If there is none, `createNewPatientReport`. The new report gets default (blank) values from `PatientReportBean.addPatientReportItemValuesForReport`. It does not copy the values of an older report.
5. The matching `PatientReportItemValue` is overwritten in place (`setStrValue`, `setDoubleValue`, `edit`).

History is lost at step 5.

Path 3 does the same overwrite. Path 4 calls `createNewPatientReport` on every message.

### 3.3 Manual entry [V]

- `PatientReportController.savePatientReport` calls `saveItemValuesOfCurrentReport`, which edits every value in place.
- At most one `LabTestHistory` row ("data entered") is added, when the option "Lab Test History Enabled" is on. It holds no value, no item and no reason.
- No audit event is written for result values.
- The controller keeps a signature of each value as loaded (`rememberLoadedValues`, `valueSignature`), to stop overwrites from a second session. The same data shows which values the user changed.

### 3.4 What is recorded today [V]

| Item | State |
|---|---|
| `AnalyzerMessage` entity | Not used. No facade, no caller. |
| `LabTestHistory` type `RESULT_RECEIVED_FROM_ANALYZER` | Exists in `LabTestHistoryService`. No endpoint calls it. |
| `AnalyzerEvent` | In use. A hand-entered log of Startup, Maintenance, Blank, Wash and Shutdown for each department analyzer. No link to samples or messages. |
| `AnalyzerConsumption` | In use. Reagent rules for the analyzer tasks. |
| `InvestigationConsumption` | In use. Usage types: PATIENT_TEST, QC, REPEAT, DILUTION, CALIBRATION, BLANK. |
| Consumption Analysis report (`ConsumptionAnalysisController`) | Patient test count = distinct patient investigations, whatever the number of repeats. QC, repeat, dilution, calibration and blank counts are typed by the user. |
| `PatientReport.automatedAnalyzer` | Set on path 3 only. One field for each report cannot describe two analyzers. |
| `ReportItem` mapping | Has `machine`, `test`, `resultCode`, `sampleComponent`, `valueCode`. A good base for rules at analyzer level. |
| Data that the middleware sends and we discard | `ResultsRecord.resultDateTime`, `frameNumber`, `flag`, `instrumentName`, `comments`; `AnalyzerDetails.analyzerId`, `departmentAnalyzerId`, `serialNumber`. |

### 3.5 Defects [V]

1. For four analyzer types, `test_results` answers "processed successfully" and saves nothing (stub methods in `MiddlewareController`).
2. Reports from path 1 have no creator, department or institution. The user fields of `LimsMiddlewareController` are set only by its own login check.
3. A text result gets the numeric value 0.
4. Path 4: a resend makes a second report.
5. No transaction and no lock. Two messages for one test at the same time can make two reports. A failure leaves half-written values.
6. The status of the patient investigation and the bill changes to "report created" when no value was saved.
7. `JsfUtil.addErrorMessage` is called in a REST path, where there is no faces context.

These are in sub-issue #27235.

## 4. Approaches

**1. General audit trail only.** Write before and after values to `AuditEvent` on each change.
It needs no new tables. But `AuditEvent` is in a second persistence unit, is written asynchronously, and write errors are not returned. It has no domain keys. It cannot be joined to samples or analyzers, so it cannot count reagent.

**2. Raw message log only.** Save each message, and derive repeats and usage at report time.
It is a small change and gives full evidence. But each report must parse each analyzer format again, a report value has no link to its past values, and manual repeats do not fit.

**3. Message, run and run result (selected).**
The raw message is the evidence. One run is one aspiration or one manual test. One run result is one value of a run, linked to the report value. Consumption is counted from runs. Analyzer and manual sources share one history. The cost is one new receiving service, two new tables and one revived table.

The product owner selected approach 3. Approach 1 is used for the actions of people only (section 9).

## 5. Data model [P]

### 5.1 `AnalyzerMessage` (revived; add fields, keep the existing fields)

New fields: `receivedAt`, `endpoint`, `departmentMachine`, `machine`, `ipAddress`, `contentHash` (SHA-256 of the body after login data is removed), `status` (RECEIVED, PROCESSED, PARTIAL, FAILED, DUPLICATE), `errorText`, `resultCount`.

Indexes: `(contentHash)`, `(departmentMachine, receivedAt)`, `(receivedAt)`.

Login data that is in a message is never stored. For images, store the hash and the size, not the body.

### 5.2 `LabTestRun` (new): one aspiration, or one manual test

`source` (ANALYZER, MANUAL), `runType` (PATIENT_TEST, REPEAT, QC, CALIBRATION, DILUTION, BLANK, UNCLASSIFIED), `patientSample` (null for a control or an unknown sample), `sampleIdText` (as received), `machine`, `departmentMachine` (both null for manual), `analyzerMessage` (null for manual), `runAt` (analyzer time if sent, else received time), `user`, `department`, `institution`, `reason`, `controlLevel`, `lotText`, `createdAt`, and the standard retire fields.

Indexes: `(patientSample)`, `(departmentMachine, runAt)`, `(runType, runAt)`.

### 5.3 `LabTestRunResult` (new): one value of a run

`run`, `testCode` (as received), `strValue`, `doubleValue` (null if not numeric), `unit`, `flag`, `analyzerResultAt`, `patientInvestigation`, `patientReport`, `patientReportItemValue`, `investigationItem` (all null when unmatched), `repeatNo` (0 = the first run of this item for this patient investigation), `status` (APPLIED, SUPERSEDED, UNMATCHED, HELD, IGNORED), `createdAt`.

Indexes: `(patientReportItemValue)`, `(patientInvestigation, investigationItem)`, `(run)`.

Image and memo values: store a hash and a pointer, not the body.

### 5.4 `AnalyzerTestConsumption` (new): reagent rule at analyzer level

`machine`, `testCode` (nullable), `reagent`, `usageType`, `quantity`, `unit`, and the standard retire fields. See section 8.

### 5.5 Rules for the model

- No existing field or constructor is changed.
- `PatientReportItemValue` has no required change. A nullable link `currentRunResult` is an option for a fast "has history" icon.
- New tables follow the migration style of the earlier analyzer work: no foreign keys, safe to run two times.

## 6. Receiving service [P]

One new stateless service. All endpoints call it.

1. **Save the raw message in its own transaction**, status RECEIVED. It stays when later steps fail.
2. **Duplicate check.** The same `contentHash` from the same department analyzer, where the earlier message has the status PROCESSED: status DUPLICATE, give the usual success answer, stop. If the earlier message has the status RECEIVED, FAILED or PARTIAL, process the new message in full. The resend check of step 5 skips the results that were saved before, so only the remaining results are added.
   - **Trusted time.** The hash check alone is final only when the message has an analyzer result time that we trust. With no trusted time, the earlier message must also be inside the time window of section 6.1. If not, a real repeat that gives the same value has the same body and would be lost.
   - A duplicate gets the same answer body as the first message, with the `details` of each result, because some middleware programs read them.
3. Parse with the existing parsers into a neutral list: sample id, specimen role, test code, value, unit, flag, analyzer time.
   - **Prerequisite:** the existing parsers do not keep the specimen role. The HL7 `OUL` parser reads only the sample id from `SPM`. Extend the parsers and their result type to carry the specimen role (`SPM-11`), and the material and lot where sent, before the classify rule is used.
   - **Classify before matching.** A group with a control or calibrator specimen role, or with a sample number that is the registered number of an active control lot, is a non-patient run. It gets its run type here. It skips the patient matching of step 5 and never writes a report value, also when its sample number is the same as a patient sample number.
4. Group by sample, department analyzer and analyzer time. One group is one `LabTestRun`. Some middleware programs send one call for each value, on path 1 and on path 3. So the join rule is the same for all endpoints: join the newest run of the same sample and analyzer that has the same analyzer time, or that was received in the last N seconds (a setting, default 120). Do the repeat check first: if that run already has a result for the same test code, do not join it. Start a new run. Take a lock for the join, because calls can arrive together. The join is internal: the address, the request and the answer of each call stay the same, and the report value is written at once.
5. For each result, in one transaction with a pessimistic lock on the patient investigation row (the pattern of `AnalyzerEventService`):
   1. Resend check (section 6.1). Skip a resend.
   2. Insert the `LabTestRunResult`.
   3. Match to the report item with the existing rules.
   4. Find or create the report that is not approved, as now. Mark the earlier APPLIED result of that value SUPERSEDED. Write the value. Set `repeatNo`.
6. For a patient run only, set `runType`: PATIENT_TEST if all results have `repeatNo = 0`, else REPEAT. A run that step 3 classified as non-patient keeps its type.
7. Update the message status. Add one `LabTestHistory` row of type `RESULT_RECEIVED_FROM_ANALYZER`.

### 6.1 Resend, real repeat

| Case | How to know | Action |
|---|---|---|
| The same message again | Same `contentHash` | DUPLICATE, no run |
| The same result in a new message | Same sample, analyzer, test code and analyzer result time | Skip |
| As above, but the analyzer sends no time | Same value received inside N minutes (a setting, default 10) | Skip |
| Real repeat | New analyzer time, or outside the window, or a different value | New run, next `repeatNo`, counts reagent |
| The server refused the call before (4xx), and the middleware sends it again | Same sample, analyzer, test code and value on the same day, also after the window | Skip |

**Which time is trusted.** The time in `ResultsRecord.resultDateTime`, when it is not empty. The `issuedDate` of `/observation` is not trusted, because a middleware can fill it with the time of sending. It is stored, but it is not used for the resend check.

Limits:

- With no trusted time, a real repeat that gives the same value inside the window is not counted, and a resend after the window counts as a repeat. Several installed middleware programs send no result time. A new middleware version can fill `ResultsRecord.resultDateTime`, but no step of this design needs a middleware change.
- A middleware that never sends a sample number again after a success answer does not send a real repeat. Use "Record repeat" (section 7) for that analyzer.

### 6.2 Special cases

- **Approved report (decided by the product owner):** keep the present behaviour. A new report that is not approved gets the value. The run is always recorded. The status HELD is kept in the model for a possible later use, but the first release does not use it.
- **Two analyzers on one report:** each run has its own analyzer. Each result points to its own report value. A repeat on analyzer B adds one run for B only.
- **Unknown sample or test code:** the run and its results are saved with the status UNMATCHED and the run type UNCLASSIFIED.
- **Calculated values and flags:** not runs. They are not recorded as run results.

## 7. Manual results [P, with the product owner decision]

**Decision:** a manual repeat exists only when the user marks it. A plain edit is a correction: no run and no reagent. The system never infers a manual repeat from two edits.

A manual test is a `LabTestRun` with `source = MANUAL`, with the user, time and reason, and one `LabTestRunResult` for each item.

| User action | Recorded as | Reagent |
|---|---|---|
| First entry of a value, with any number of Save clicks | One baseline MANUAL run for the patient investigation, type PATIENT_TEST, `repeatNo = 0`. Later first entries of other items join the same run. The user gets no question. | Yes, one time |
| Plain edit of an existing value | No run. The value is overwritten. The old and new values go to the general audit trail. The current result row of the run is updated, so the history shows the corrected value. | No |
| **"Record repeat"** | New MANUAL run, type REPEAT, next `repeatNo`, with the user, time and reason. The earlier result becomes SUPERSEDED and stays visible. | Yes |

**"Record repeat" action** (a button on `lab/patient_report.xhtml`, for reports that are not approved, with its own privilege; the cancel of a repeat has a second, separate privilege):

1. A dialog lists the value items of the report with their values and a tick box. "Select all" is available for a full repeat.
2. The user ticks the repeated items, types the new values and gives a reason. The reason is necessary. The same value is permitted.
3. Confirm makes one run with one result for each ticked item, and updates the report values, in one transaction. A `LabTestHistory` row is added.
4. A repeat that was recorded by mistake can be retired, with a reason and an audit event. If the retired repeat holds the current value, the latest result that is not retired becomes current again. If the retired repeat is superseded already, the current value does not change.

A plain edit is found from the loaded-value signatures that `PatientReportController` keeps.

A manual edit over an analyzer value with a plain Save is also a correction. The analyzer result stays in the history with the status SUPERSEDED, and the current value shows as edited by the user.

Note for the builder: the general audit trail is written asynchronously to a second database. For corrections of result values, decide in the build phase between a synchronous audit write and a small CORRECTED result row.

## 8. Quality control, calibration and reagent rules

### 8.1 How laboratories do quality control and calibration

Both are done for **one test component (analyte) on one analyzer**. They are not done for an investigation.

- **Calibration** sets the analyzer for one analyte with one reagent lot. It is done for a new reagent lot, after major maintenance, after a quality control failure, or at the interval that the maker gives. It uses a calibrator material, often at several levels and in duplicate. One calibrator can serve many analytes, but each analyte uses its own reagent.
- **Quality control** checks that the calibration is still correct. It is run for each analyte on each analyzer, usually at two or three levels, each day or each shift. One control sample gives results for many analytes. Each result uses the reagent of that analyte.
- **Haematology analyzers:** one aspiration gives the full blood count. Control is for each analyzer and each level.
- **Blank, wash, startup and shutdown** are for the machine, not for a test.
- **Calculated values** (for example LDL) have no control and use no reagent.

An investigation such as a lipid profile has several analytes, and each has its own control and calibration. So the correct level for rules and counts is analyzer and analyzer test code, with the lot and the level as data of the run.

### 8.2 Control and calibration runs [P]

- A control, calibration, blank or dilution run is a `LabTestRun` with its run type and no patient. It never makes a patient value.
- Identification, in this order: (1) the specimen role that the analyzer sends in the message; (2) the sample number, when it is the registered number of a control lot and level (section 8.6); (3) by hand on the unclassified runs page. The system does not guess from a sample number prefix.
- The installed middleware programs do not send the specimen role. So the registered sample number is the main method until a site gets a new middleware version. With no control lot registered, nothing changes for a site.
- **The answer to a control does not change.** The control run is saved, but the call gets the same status and body as now. Some middleware programs mark a sample number as sent after a success answer and never send it again, so a new success answer would lose the next daily control.
- The control lot page tells the user to register the number as it arrives, because a middleware can cut the sample number. The page refuses a number that a patient sample has already. It shows a warning for a number that has digits only, because a later patient sample can get the same number.
- The control level and the lot are kept as text when the analyzer sends them.

### 8.3 Rule levels, most specific first [P]

1. **Analyzer and test code** (`AnalyzerTestConsumption` with a test code). Counted for each run result with that code. For chemistry and immunoassay.
2. **Analyzer, no test code** (`AnalyzerTestConsumption` with a null test code). Counted one time for each run. For haematology: one aspiration that gives 20 values counts one time.
3. **Investigation** (the existing `InvestigationConsumption`). The rule for manual methods, for an analyzer with no rule, and for the tests that have no rule when the analyzer has rules for some test codes only. Counted one time for each run for each patient investigation. An analyzer with a level 2 rule does not use level 3.
4. **Analyzer tasks** (the existing `AnalyzerConsumption` and `AnalyzerEvent` counts). No change.

### 8.4 Usage calculation [P]

Usage = the sum, over the runs in the period, of rule quantity multiplied by the count. The usage type comes from the run type. For level 1 it comes from the `repeatNo` of each result also (0 = patient test, more = repeat).

Duplicate messages, IGNORED results, retired runs and plain edits never count.

A repeat uses all PATIENT_TEST rules in full, and adds all REPEAT rules. The REPEAT quantity is only what a repeat uses in addition. If there is no REPEAT rule, a repeat uses the PATIENT_TEST rules only. This is the same at levels 1, 2 and 3 and for manual methods. Example: PATIENT_TEST is 1 mL and REPEAT is 0.5 mL. One test and one repeat use 1 + (1 + 0.5) = 2.5 mL.

An analyzer with rules for some test codes only:

- A test code has its own rule for a usage type when level 1 has a rule of that type for it. A PATIENT_TEST rule is also the rule for a repeat. A REPEAT rule does not replace the PATIENT_TEST quantity.
- The investigation rule counts when one or more tests of the investigation in the run have no rule of their own. It counts one time, not one time for each test.
- A reagent that level 1 counted for a test of the investigation does not count again at level 3 for that investigation in that run.
- Example: GLU has a rule of 0.2 mL of reagent A. The investigation has a rule of 1 mL of A and 5 mL of B. A run with GLU and UREA uses 0.2 mL of A and 5 mL of B.

Manual methods: a baseline manual run counts as a patient test. A "Record repeat" run counts as a repeat. A partial manual repeat counts as one repeat of the investigation.

Example: a report has values from analyzer A (10 tests) and analyzer B (3 tests). B repeats. The result is one more run for B, with three results that have `repeatNo = 1`. Only the rules of B apply again.

Limit of the fallback: with investigation rules only, a partial repeat counts as a full repeat of the investigation. Rules at analyzer level remove this limit.

### 8.5 Report and stock [P]

- The Consumption Analysis report fills the patient test, repeat, QC, dilution and calibration counts from runs. The hand-typed counts stay for sites with no analyzer interface.
- **Cutover:** each department analyzer has a start date for run recording (the date of its first recorded run, or a setting). For dates before the start date, and for tests with no runs, the report uses the present count of patient investigations. For dates from the start date, it uses runs. A period that includes the start date is divided at that date, so that no test is counted two times.
- Stock is not deducted automatically. A later report compares the expected usage with the reagent issued to the laboratory department.

### 8.6 Quality control and calibration management [P]

Control and calibration samples are not managed in the system now. The product owner decided to build this to best practice. The sources are in section 14.

**Best practice, in short**

- The analyzer tells the laboratory system that a specimen is a control or a calibrator. In HL7 (IHE laboratory profiles, message `OUL^R22`), the specimen role field `SPM-11` has the value `Q` for a control specimen. Vendors use a second value for a calibrator. The `INV` segment carries the material identifier and the lot. The older ASTM/LIS2-A2 messages have an equivalent mark for a control specimen; confirm it in the interface manual of each analyzer.
- Each control material has lots, and each lot has levels. Each analyte on each analyzer has its own target mean and SD for each lot and level. Limits are not shared between analyzers.
- The package insert values are the start only. The laboratory sets its own mean from its own results (CLSI C24 permits a mean from 10 results for a new lot) and moves to its own SD.
- Each control result goes on a Levey-Jennings chart and is judged by multirules (Westgard: 1-2s warning; 1-3s, 2-2s, R-4s, 4-1s and 10x reject). Some rules apply inside one run and some across runs.
- A rejected control needs a recorded corrective action. Patient results that depend on that control are not released until the control is acceptable.
- Calibration is recorded for each analyte, analyzer and reagent lot. A change of reagent lot or calibrator lot is checked for a shift.
- ISO 15189:2022 (clause 7.3.7.2) asks for a control plan that is based on the risk of a wrong patient result.

**Model**

- `LabControlMaterial`: name, manufacturer, type (CONTROL or CALIBRATOR).
- `LabControlLot`: material, lot number, expiry date, level, registered sample number (the barcode that the analyzer reads), open date, active.
- `LabControlTarget`: control lot, department analyzer, test code, unit, target mean, target SD, source (INSERT or LABORATORY), from date. A change makes a new row, so past results keep their limits.
- `LabTestRun` gets a nullable link `controlLot`. `LabTestRunResult` of a QC run gets `zScore`, `qcStatus` (ACCEPTED, WARNING, REJECTED, NOT_EVALUATED), `qcRuleText`, and the target that was used.
- `LabQcAction`: the review of a warning or a reject. User, time, decision, corrective action, comment. It goes to the general audit trail also.
- `LabCalibration`: department analyzer, test code, reagent lot text, calibrator lot, run, time, status (PASSED, FAILED), user, comment. It is made from a calibration run, or by hand when the analyzer does not send calibration data.
- Reagent lot: kept as text on the run result when the analyzer sends it. A change of lot is shown on the chart.

**Behaviour**

1. A control run arrives. The service finds the control lot and level, then the target for each result. It calculates the z-score of each result. A **control event** is the set of control results for one analyzer and one test, at different levels, received inside a set time (a setting, default 30 minutes). A control event has one result at most for each level. A second result for a level that is in the event already starts a new control event, so two control sets inside the time window stay separate. The rules that apply inside a run (1-3s, R-4s, and 2-2s across levels) use the results of all levels in the control event. For example, +2.5 SD at one level and -2.5 SD at a second level is a reject by R-4s. The rules that use results in sequence (2-2s, 4-1s, 10x) use the history of each level also, and the history across levels.
2. A result with no target is NOT_EVALUATED and is shown for setup.
3. A Levey-Jennings chart shows each analyzer, analyte, lot and level, with marks for a calibration, a reagent lot change and a control lot change.
4. A warning or a reject must be reviewed by a user with the privilege, with a corrective action.
5. Patient results: at approval, the system checks each required control level of each analyte on its analyzer. The required levels are the levels of the active control lots that have a target for that analyzer and test. Each required level must have a latest result that is accepted and that is inside the set period. One level that is rejected, in a warning that is not reviewed, or too old, fails the check, also when a different level is accepted. An analyzer result for a test with no target, or with no required level, fails the check also, with the reason "no control target is set". Results of manual methods are not checked. A setting for each department selects the action: none, a warning (the default), or a block.
6. Each patient run result can show the control run and the calibration that were in force, by analyzer, test code and time.
7. Control and calibration runs count for reagent usage under their usage types (section 8.4).

**Rollout of this part:** record and identify the runs first; then the master data and targets; then the evaluation and the chart; then the check at approval; then the calibration and lot records.

## 9. What users see, and the audit split [P]

- **History icon** next to a report value that has more than one run result, or that has one or more corrections. It opens a list: time, source (analyzer name or Manual), value, unit, flag, first or repeat, user, reason, status. Corrections are listed below it, from the audit trail by value id.
- **"Runs" tab** for each patient investigation, next to the lab test history.
- **Analyzer messages page** (admin privilege): the raw message, status, error and a link to its runs.
- **Unmatched results and unclassified runs pages.**
- The printed report shows the current value only.

| Domain tables | General audit trail |
|---|---|
| Every analyzer message, run and result. The volume is high, and they must be joined and counted. | Actions of people only: a plain edit of a value (old and new), classifying or ignoring a run, retiring a run, changes to consumption rules. |
| Manual runs: the baseline first entry and each "Record repeat". | |

## 10. Phases and sub-issues

Each phase can ship alone. The control materials and lots (#27249) come before the control runs (#27243), because a control is found by its registered sample number. The analyzer simulators (#27255) can be built in parallel. Only the baseline (#27254) must come before the other work.

| Phase | Work | Issues |
|---|---|---|
| Before 0 | Middleware simulator and baseline tests; analyzer simulators (section 15) | #27254, #27255 |
| 0 | Fix the defects in result receiving | #27235 |
| 1 | Raw message log, duplicate check | #27236 |
| 2 | Runs and run results, common receiving service, history view | #27237, #27238, #27239 |
| 3 | Manual baseline run, "Record repeat", audit of plain edits | #27240 |
| 4 | Rules at analyzer level, counts from runs | #27241, #27242 |
| 5 | Control and calibration runs, admin pages, stock comparison | #27243, #27244, #27245 |
| 6 | Quality control and calibration management (section 8.6) | #27249, #27250, #27251, #27252 |

## 11. Volume [assumption]

A busy laboratory with 2,000 samples a day and 12 results for each sample gives about 24,000 result rows a day, 9 million a year, about 2 GB a year with indexes. Runs are about 2,500 a day. Raw messages are 2,000 to 25,000 a day, at 1 to 2 KB each without images, up to about 15 GB a year in the worst case. A retention setting for each site (default 12 months, decided by the product owner) empties the raw body after that period and keeps the header and the hash. All reads use indexed keys. Receiving adds two inserts for each result.

## 12. Open decisions

1. (Closed.) Control and calibration samples are not managed in the system now. Section 8.6 gives the model.
2. (Closed for retention.) Retention of raw messages is a setting for each site, with 12 months as the default. After that period the message body is emptied, and the header and the hash stay. Still open: who can read raw messages.
3. (Closed.) The installed middleware programs cannot always send the analyzer result time or a message id, and no step can need a middleware change. Sections 6 and 6.1 give the rules for messages with no trusted time.
4. (Closed.) Two separate privileges: one to record a manual repeat and one to cancel a manual repeat. Neither is higher than the other. A site gives each privilege to the users it selects.
5. (Closed.) We do not know which analyzer types are in use, so we develop for all 18.
6. Stock: a report only, or will expected usage make stock entries at a later date?

## 13. Left to the builder

- Names of the new privileges and settings.
- The migration version numbers.
- The layout of the history list and the dialogs, in line with the UI guidelines.
- The choice in section 7 between a synchronous audit write and a CORRECTED result row.

## 15. Simulators and backward compatibility [P]

Many middleware programs, in different versions, are installed at several sites. A change that is not backward compatible is difficult to correct at each site. So the simulators and a baseline come before the development.

There are two interfaces, and each needs its own simulator:

| Simulator | Acts as | Tests | Use |
|---|---|---|---|
| Middleware simulator (#27254) | The middleware: it sends the HTTP requests to the result endpoints | The system | Baseline before the development, and a comparison after each phase |
| Analyzer simulator (#27255) | The analyzer: it sends ASTM, HL7 or maker protocol messages on TCP or a serial port | A middleware | End-to-end tests, and tests by other open source developers |

**State now [V]:** the analyzer list has 18 analyzer types. The core repository has no simulator and one test for the middleware login. Three analyzer simulators exist in separate repositories of the organization (HumaCount, BA 400, and an older general simulator). They do not work, and the earlier attempt was stopped. They are reference material only. The middleware programs and the middleware library are in separate repositories.

**Rules**

- The address, the request fields and the response of each endpoint that exists do not change.
- New data from the middleware (result time, specimen role, lot) is optional. An old middleware version that does not send it continues to work; the time window rule of section 6.1 covers it.
- The baseline records, for each case, the HTTP status, the response body and the report values that result.
- A deliberate change of behaviour needs an entry in a list of approved changes. Example: defect 1 of section 3.5. The product owner decided to develop for all analyzer types, so the four types save their results through the common path. The answer stays a success answer. An error answer in its place could make an installed middleware send the message again without end.
- **All 18 analyzer types** get a simulator profile and baseline cases. We do not know for certain which types are in use at each site.
- **One common engine, many profiles.** The ASTM engine (low-level frames and records) and the HL7 engine (MLLP) are written one time, each with its own tests. An analyzer type is a profile of data: connection, protocol, field layout, test codes and sample messages. The specification of a profile is the parser of the matching middleware; the interface manual of the maker is the second source. TCP comes first, and a serial port is a later addition.
- Sample data is synthetic. No real patient data and no hospital names go into the repository.
- The simulators live in a tools folder and are not part of the application package.

## 14. Sources for section 8.6

- IHE Pathology and Laboratory Medicine Technical Framework, volume 2b (specimen role `Q`, message `OUL^R22`): https://www.ihe.net/uploadedFiles/Documents/PaLM/IHE_PaLM_TF_Rev9-0_Vol2b_FT_2018-08-07.pdf
- HL7 version 2.5, chapter 7 (`OUL^R22`, `INV` segment for control material and lot): https://www.hl7.eu/HL7v2x/v25/std25/ch07.html
- HL7 version 2.5, `SPM` segment: https://www.hl7.eu/HL7v2x/v25/hl7v25segmSPM.htm
- Westgard, Advanced QC Strategies (risk-based design, limits for each instrument): https://www.westgard.com/downloads/free-book-preview-chapters-downloads/92-advanced-qc-strategies-2022/file.html
- Mean and SD for a new control lot, CLSI C24: https://www.ncbi.nlm.nih.gov/pmc/articles/PMC11788727/
- Control strategy and risk, ISO 15189:2022 clause 7.3.7.2: https://www.ncbi.nlm.nih.gov/pmc/articles/PMC12523598/
- Internal quality control and traceability under ISO 15189:2022: https://www.ncbi.nlm.nih.gov/pmc/articles/PMC11318874/
- Reagent lot shift that internal control did not find: https://www.ncbi.nlm.nih.gov/pmc/articles/PMC6868421/
- Bio-Rad, Basic Statistics in Laboratory Quality Control: https://www.bio-rad.com/sites/default/files/2025-02/Basic-Statistics-Lab-QC-Workbook-Q-1240.pdf

The standards themselves (ISO 15189, CLSI C24, CLSI LIS2-A2) were not read directly. Confirm the exact clauses before a claim of compliance.
