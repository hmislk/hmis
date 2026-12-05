# Application Options

This document lists the configuration options used in the application and their purpose.

## Pharmacy Transfer Issue

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `Stock Transaction - Show Rate and Value`                          | Boolean   | `false` | Controls visibility of rate and value in stock transactions.                                            |
| `Pharmacy Transfer Issue Bill is PosHeaderPaper`                 | Boolean   | `true`  | Controls visibility of the main print button.                                                           |
| `Pharmacy Transfer Issue Bill is POS Paper without details`        | Boolean   | `false` | Renders the POS paper bill without details.                                                             |
| `Pharmacy Transfer Issue Bill is POS Paper with details`         | Boolean   | `false` | Renders the POS paper bill with details.                                                                |
| `Pharmacy Transfer Issue Bill is POS Paper with header`          | Boolean   | `false` | Renders the POS paper bill with a header.                                                               |
| `Pharmacy Transfer Issue Bill is Template`                       | Boolean   | `false` | Renders the bill using a template.                                                                      |
| `Pharmacy Transfer is by Purchase Rate`                          | Boolean   | `false` | Determines if the transfer rate is based on the purchase rate.                                            |
| `Pharmacy Transfer is by Cost Rate`                              | Boolean   | `false` | Determines if the transfer rate is based on the cost rate.                                                |
| `Pharmacy Transfer is by Retail Rate`                            | Boolean   | `true`  | Determines if the transfer rate is based on the retail rate.                                              |
| `DepNumGenFromToDepartment`                                      | Boolean   | `false` | Determines how the department bill number is generated.                                                   |
| `Display Colours for Stock Autocomplete Items`                   | Boolean   | `true`  | Controls whether to display colors for stock autocomplete items based on expiry dates.                    |
| `Report Font Size of Item List in Pharmacy Disbursement Reports` | String    | `10pt`  | Sets the font size for the item list in the report.                                                       |
| `Pharmacy Disbursement Reports - Display Serial Number`          | Boolean   | `true`  | Controls the visibility of the serial number column.                                                      |
| `Pharmacy Disbursement Reports - Display Code`                   | Boolean   | `true`  | Controls the visibility of the item code column.                                                          |
| `Pharmacy Disbursement Reports - Display Batch Number`           | Boolean   | `false` | Controls the visibility of the batch number column.                                                       |
| `Pharmacy Disbursement Reports - Display Date of Expiary`        | Boolean   | `true`  | Controls the visibility of the expiry date column.                                                        |
| `Pharmacy Disbursement Reports - Display Purchase Rate`          | Boolean   | `true`  | Controls the visibility of the purchase rate column.                                                      |
| `Pharmacy Disbursement Reports - Display Purchase Value`         | Boolean   | `false` | Controls the visibility of the purchase value column.                                                     |
| `Pharmacy Disbursement Reports - Display Retail Sale Rate`       | Boolean   | `false` | Controls the visibility of the retail sale rate column.                                                     |
| `Pharmacy Disbursement Reports - Display Retail Sale Value`      | Boolean   | `false` | Controls the visibility of the retail sale value column.                                                    |
| `Pharmacy Disbursement Reports - Display Transfer Rate`          | Boolean   | `false` | Controls the visibility of the transfer rate column.                                                      |
| `Pharmacy Disbursement Reports - Display Transfer Value`         | Boolean   | `false` | Controls the visibility of the transfer value column.                                                     |
| `Pharmacy Transfer Issue - Show Rate and Value`                  | Boolean   | `false` | Used in combination with `PharmacyTransferViewRates` to control visibility of rate and value columns. |
| `Pharmacy Transfer Issue Bill Footer CSS`                        | String    | `''`    | CSS for the footer of the transfer issue bill.                                                            |
| `Pharmacy Transfer Issue Bill Footer Text`                       | String    | `''`    | Text for the footer of the transfer issue bill.                                                             |

## Pharmacy Retail Sale

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `Show alternative medicines available during retail sale`        | Boolean   | `true`  | Gates the on-demand "Alternatives" (substitute medicines) UI on the Retail Sale, Fast Sale and Sale for Cashier pages. When `true`, each bill-item row shows a Substitute button that opens a dialog listing in-stock, non-expired substitute stocks in the current department (FEFO order) and lets the cashier swap one in. When `false`, no Substitute control appears and no alternatives query runs. See issue #21697. |

## OPD Billing

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `OPD Billing - Clear Referring Doctor on New Bill`              | Boolean   | `true`  | When true, clears the referring doctor and referring institution when starting a new OPD bill. When false, the values are preserved across consecutive bills. |
| `Show Mark Foreigner and Mark Local Buttons in Billing`         | Boolean   | `true`  | Controls visibility of the Mark Foreigner / Mark Local buttons across OPD Billing, Channel Booking, Clinic Sessions, and Inward Service Bill screens. Independent of `Save the Patient with Patient Status` (which only controls the read-only status badge/toggle shown during patient registration). See issue #22311. |

## Inward Discharge

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `Inward Administrative Discharge - Require Nursing Discharge`   | Boolean   | `true`  | Controls whether `BhtSummeryController.checkDischargeTime()` requires `PatientEncounter.isNursingDischarged()` before allowing administrative discharge (the "Discharge" action on the Interim Bill) for room-charged admissions. Some hospitals do not use the nursing discharge workflow; setting this to `false` for those institutions lets administrative discharge proceed without it. See issue #22607. |

## Inpatient Reports

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `Inpatient Reports - Show Gross Value, Discount and Service Charge` | Boolean | `true` | Shows the Gross Value, Discount and Service Charge columns on the Inpatient Pharmacy Issue Summary and Inpatient Pharmacy Net Summary. Does not affect the Inpatient Invoice Journal. See issue #22689. |
| `Inpatient Invoice Journal - Show Gross Total, Discount and Service Charge Columns` | Boolean | `true` | Shows the Discount, Charge Type Discount, Bill Level Discount, Service Charge and Gross Total columns on the Inpatient Invoice Journal (screen and export). Net Total always includes them; with this off, the charge columns don't add up to Net Total. The two final-bill discount columns appear only when a row has a non-zero value. See issues #24935 and #24937. |

## Pharmacy Procurement

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `Pharmacy - Allow Cross-Department PO Receiving`                | Boolean   | `false` | Institution-wide toggle. When `true`, the Purchase Orders for Receiving list (and its wholesale/with-approval/DTO variants) drops the same-department restriction, so a PO created in one department (e.g. Pharmacy) can be received/GRN'd from any other department in the same institution (e.g. Store). Institution isolation is unaffected — POs from a different institution never appear. Added for RMH Hambantota, which creates POs in Pharmacy but receives into Store. See issue #21848. |

## Inventory Reports

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `Cost of Goods Sold Report - Display Stock Correction Section`  | Boolean   | `true`  | Controls whether the Stock Correction section is displayed and calculated in the Cost of Goods Sold report. |

## Collecting Centre

| Key                                                              | Type      | Default | Description                                                                                             |
| ----------------------------------------------------------------  | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `Collecting Centre Agent Payment - Skip Payment Record`         | Boolean   | `true`  | When true, `CollectingCentrePaymentController.createPayment()` does not create a `Payment` record for Collecting Centre Agent Payment / Cancellation bills (`CC_AGENT_PAYMENT`, `CC_AGENT_PAYMENT_CANCELLATION`). These are agent/collecting-centre commission payouts, not cashier cash collections, and should not appear in cashier reports (All Cashier Summary, Cashier Summary, Cashier Details). The `Bill` itself is still created for agent-balance history and printing. See issue #21840. |


## Inward Admission: Guardian and NIC Checks

All rules live in `AdmissionGuardianRules` (`com.divudi.service.inward`) and return the list of missing-field messages. Callers decide whether to apply them and show the messages: `AdmissionController.errorCheck()` (admit; Provisional Emergency exempt), `AdmissionController.markRapidTempAdmissionComplete()` ("Mark as Verified"), and `BhtEditController.saveCurrent()` (Edit Admission Details; Provisional Emergency exempt). Per-field keys (`Guardian ... is Required in Patient Admission`) are only read when `Guardian Details Required in Patient Admission` is on. `PatientEncounter.getGuardian()` never returns null (it creates a `Person`). See issue #25032.

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Inward Admission - Require Patient NIC or Guardian NIC` | Boolean | `false` | Blocks when both the patient NIC and the guardian NIC are blank (always trimmed). Independent of the guardian master switch. Applies to baby admissions; skipped for Provisional Emergency at admit time. With `Guardian NIC is Required in Patient Admission` on, the guardian NIC is still always demanded, so hospitals wanting "either one" turn that key off. |
| `Inward Admission - Enforce Guardian Checks When Marking Provisional Emergency Complete` | Boolean | `false` | Runs the guardian checks and the NIC rule in `markRapidTempAdmissionComplete()` before the flag is cleared. |
| `Inward Admission - Enforce Guardian Checks in Edit Admission Details` | Boolean | `false` | Runs the guardian checks and the NIC rule in `BhtEditController.saveCurrent()` before anything is saved. Skipped when the admission is still Provisional Emergency. A new key rather than the existing guardian keys, because those hospitals hold old admissions with blank guardians. |
| `Inward Admission - Guardian Checks Treat Whitespace-Only Values as Missing` | Boolean | `false` | Uses `trim()` for guardian name, NIC, address, mobile and home phone in every place the guardian checks run. Off keeps the original `isEmpty()` behaviour (a single space passes). |

**Shared database, two servers:** each server caches config in memory, so a key changed through one server reaches the other only after **Reload Config** (Application Options page) or its next cache reload. A key with no stored row is created with the default of whichever server reads it first; `Guardian Home Phone Number is Required in Patient Admission` defaulted to `true` in older deployed code and is `false` in current `development`. Before enabling the guardian check at a hospital, save every per-field row explicitly.

## Inward balance display

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Inward - Show Balance Below This Amount As Zero` | Double (application scope) | `1.0` | An inward balance (due or refund due) whose absolute value is below this amount is shown as 0.00. Used on the Interim Bill and Final Bill pages, the Inward Payment page Due Amount box, Custom Bill 3 and the raw-text final bill print. Display only: saved totals, bills and payment limits keep the exact value. Set `0` to show every balance as it is. |
