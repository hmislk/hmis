# Application Options

This document lists the configuration options used in the application and their purpose.

## Changing existing options

Every hospital already has a stored value for each existing key (the row is created with the code default the first time the key is read). So:

- **Never change what an existing key means.** Do not add or remove a `!` / `not` around its read, change its default, or move it into the opposite branch. The same stored value would then do the opposite at every hospital. If behaviour must change, create a **new key** and stop reading the old one.
- **Name a key after what `true` does**, including the condition, so the safe value is obvious, e.g. "Block cancellation and refund of OPD, package and collecting centre bills once the laboratory has accepted a sample". Avoid vague names like "Enable the Special Privilege of ...".
- **Use one default everywhere** a key is read.

The CI workflow `config-semantics-guard` (`.github/scripts/check_config_semantics.py`) fails a pull request that flips the negation or default of an existing key, or reads a key with conflicting defaults. If a change of meaning is truly intended, add the PR label `config-meaning-change` and explain in the PR description how each hospital is affected.

## Reading and writing keys from a settings dialog

`ConfigOptionController` and `ConfigOptionApplicationController` store a key differently:

- `ConfigOptionApplicationController` reads and writes the plain key, for the whole application.
- `ConfigOptionController` reads and writes `"<current department name> - <key>"` first and falls back to the plain key when no department row exists.

A print or settings dialog must use the **same** controller as the page or template that reads the key. If a dialog saves through `ConfigOptionController` but the template reads through `ConfigOptionApplicationController`, the saved department-prefixed row is never read and the checkbox appears to do nothing. Check how the template reads the key before binding a dialog checkbox to it. Keys that other pages also read with a different default (for example the `Pharmacy Disbursement Reports - Display ...` keys, which transfer issue reports treat as true when unset) should be written only when the user changes them.

## Inpatient Service Bills

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Inward Charge Type for Service Items Without One` | Text (an `InwardChargeType` name) | `OperationTheatreCharges` | An inpatient service or investigation line whose item has no inward charge type (for example an OPD service billed from the theatre item list) counts in the interim and final bill under the bill item's own charge type if it has one, else under the charge type named here. Items that have a charge type are not moved. A blank or unknown name gives the default. New service bill items without a type store this type when settled. If you change the default later, old lines that have no stored type move to the new type, because they are resolved when read; lines stored at settle keep their stored type. See issue #26272. |

## Inward Final and Interim Bill Charge Type Order

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Inward Final and Interim Bill - Use Configured Charge Type Order and Labels` | Boolean (application scope) | `false` | When `true`, these screens and prints list the charge type rows in the configured `Inward Charge Type Final Bill Order - <type>` order and show the configured label: the ungrouped final bill prints (Final Bill, Custom 4, Custom Bill 4, Green Sheet; the Organized layout is unchanged), the Custom 2 and Custom 3 totals (ungrouped only), the interim bill screen (Charges table) and the interim bill print and reprint. Label on every surface listed above (final prints, interim print and reprint, interim screen, totals panels, Custom 2 and Custom 3 totals): `Inward Charge Type Label - <type>`, then `Inward Charge Type - Name For <label>`, then the label that surface shows with the option off (final prints and interim print: the type name, which is the `Name For` value or the default label; interim screen, totals panels and Custom 2 and Custom 3 totals: the default label). A type with no saved order value sorts after the others, in enum order; equal values keep the saved row order. Display only: stored rows, values and totals do not change, and a reprint follows the order. When `false`, nothing changes. The grouped print (`Inward Final Bill - Bundle Grouped Charge Types`) already uses the order and is unchanged. Not changed by this key: the table above the print in `inward_bill_intrim_print.xhtml`, the table in `inward_reprint_bill_intrim.xhtml`, the Charges table in `inward_bill_final.xhtml`, and the raw text final bill print; they keep the old name and order. The grouped print and its totals use the old `Name For` value first, then the new label; this key does not change that, so a hospital that turns on both options should keep the `Name For` and label values the same to see one name on every print. See issue #25696. |

## Pharmacy Sale for Cashier Token Board Without Login

Issue number is in the pull request. Security note: the board then shows token numbers and status to anyone who can reach the server address. Set it only for a hospital that accepts this.

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Pharmacy Sale for Cashier Token Display - Open Without Login` | Boolean (application scope) | `false` | When `true`, the Sale for Cashier token board page shows today's tokens of one department to a visitor who is not logged in. The board shows token number and status only. Patient name, bill number and bill value are never shown without login. When `false`, nothing changes. A logged-in user always sees the board of the department chosen at login. |
| `Pharmacy Sale for Cashier Token Display - Department Id Shown Without Login` | Number (application scope) | `0` | The id of the department whose tokens the board shows without login when the address has no `dep` parameter. `0`, an unknown id or a retired department shows an empty board. |
| `Pharmacy Sale for Cashier Token Display - Additional Department Ids Allowed Without Login` | Text (comma-separated, application scope) | empty | Ids of other departments that a screen without login can select with `?dep=<id>` at the end of the board address, for example one TV for each pharmacy. A `dep` value that is not the default department or in this list, or that names a retired department, shows an empty board. A logged-in user's board ignores `dep`. Anyone who can reach the server can open the board of every department listed here. |

## Client Portal Registration

See [business rules](../feature/client-portal-registration-business-rule.md). Issue #25849.

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Client Portal - Require Staff Approval of New Registrations` | Boolean | `false` | When `true`, a patient who registers on the portal (phone, email or kiosk) gets a Pending account. The patient can log in and sees the status and PHN only. Staff with the privilege `ClientPortalApproveRegistrations` approve or reject it from OPD, Approve Online Registrations. When `false`, the account is approved at once. Accounts made by staff are always approved. |
| `Client Portal - Registration Form Extra Fields` | Text (comma-separated) | empty | Optional fields added to the new-patient form after Title, Name, Gender and Date of Birth. Allowed values: `nic`, `address`, `email`. |

## Browser Tab Lock

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `One Active Browser Tab Lock is Enabled` | Boolean (application scope) | `false` | When `true`, a logged-in user can work in one browser tab only. All tabs of one browser share one login session, and most controllers are session scoped, so work in two tabs can save data into the wrong record. When a page opens in a new tab, every other HMIS tab of that browser shows a cover with a **Use here** button. A covered tab sends no clicks, keys or AJAX requests (`p:poll` included). **Use here** makes that tab the active tab and covers the others. While another HMIS tab is still open, the active tab is blocked too, like the monthly password change page: a red cover tells the user to close the other tabs, shows how many are open, and the tab sends no clicks, keys or AJAX requests. The user cannot close the cover; it goes away when the other tabs close or leave HMIS, and the page then works again with its data kept. **Check again** asks the open tabs again, so a tab that closed without notice stops blocking. A reload of the same tab causes no warning. Pages on `template.xhtml`, `template_without_menu.xhtml` and `template_channeling_tab_view.xhtml` load the lock (`resources/js/hmis-tab-lock.js`); print preview, patient portal and pages without login do not. Tabs in a different browser or a private window have their own session and are not covered. This is a guard against mistakes, not a security control; keep the server-side page guards. When `false`, nothing changes. |
| `One Active Browser Tab Lock - System Name` | Short Text (application scope) | `HMIS` | The system name in the texts of the One Active Browser Tab Lock covers, for example "Close the other HMIS tabs" and "HMIS is open in another tab". A blank value uses `HMIS`. Used only when `One Active Browser Tab Lock is Enabled` is `true`. |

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

## Pharmacy GRN Return

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `GRN Return - Prefill Returning Quantities on Create`            | Boolean   | `true`  | When `true`, a GRN Return created from a GRN opens with Returning Qty / Returning Free Qty / Returning Total Qty filled with the remaining-to-return quantity of each item. When `false`, those columns start at 0 and the user enters the quantities to return. Lines left at 0 are dropped on finalize. The Remaining Qty columns are shown either way. See issue #24402. |

## Pharmacy Retail Sale

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `Show alternative medicines available during retail sale`        | Boolean   | `true`  | Gates the on-demand "Alternatives" (substitute medicines) UI on the Retail Sale, Fast Sale and Sale for Cashier pages. When `true`, each bill-item row shows a Substitute button that opens a dialog listing in-stock, non-expired substitute stocks in the current department (FEFO order) and lets the cashier swap one in. When `false`, no Substitute control appears and no alternatives query runs. See issue #21697. |

## Top Menu

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `Show Tooltips on Top Menu Icons`                                | Boolean   | `false` | When `true`, hovering a top-level icon in the menu bar (OPD, Pharmacy, Reports, ...) shows its name as a tooltip. Default off because tooltip popups delay mouse movement. The accessible name (`aria-label`) is always set. Read in `resources/ezcomp/menu.xhtml`. See issue #25846. |

## OPD Billing

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `OPD Billing - Clear Referring Doctor on New Bill`              | Boolean   | `true`  | When true, clears the referring doctor and referring institution when starting a new OPD bill. When false, the values are preserved across consecutive bills. |
| `Save the Patient with Patient Status`                           | Boolean   | `false` | Shows the "Patient is Local / Patient is Foreigner" toggle in the patient details of OPD billing. It does not decide where the Local/Foreigner state is read or saved: on the OPD billing pages (pre-bill, tab pre-bill, OPD bill, OPD order, cashier settle) the state always comes from the patient record, and a change is saved on the patient (#26493). |
| `Show Mark Foreigner and Mark Local Buttons in Billing`         | Boolean   | `true`  | Controls visibility of the Mark Foreigner / Mark Local buttons across OPD Billing, Channel Booking, Clinic Sessions, and Inward Service Bill screens. Independent of `Save the Patient with Patient Status`. See issue #22311. |
| `OPD Bill Display Fee Breakdown - Five Five Custom 4`           | Boolean   | `false` | When `true`, the OPD 5x5 Custom 4 bill (`ezcomp/prints/five_five_opd_bill_custom_4.xhtml`) prints each item's fees as sub-rows under the item (fee name and amount; a staff fee shows the staff name; fees collected by the doctor show the collected-by-the-doctor note). When `false`, the item row only. Independent of `OPD Bill Display Fee Breakdown`, which is read by the 5x5 with-headings bill. |
| `OPD Bill Print - Show Doctor Name on Fee Lines`                | Boolean   | `true`  | Applies only to bills whose `billTypeAtomic.serviceType` is `OPD` (OPD, batch, package, cancel and refund bills). Inward, collecting centre, agency, channelling and any bill with no `billTypeAtomic` always show the name, even when the same print component is used. The only exception is the hide option `OPD Bill Print - Hide Doctor Name on Fee Lines Collected by Doctor`: on 5x5 Custom 4 it applies to every bill and wins over this key, so the "Collected by the Doctor" line shows the fee name on non-OPD bills too. When `true`, the fee breakdown line of a doctor fee and the "Collected by the Doctor" line show the doctor name. When `false`, both lines show the fee name instead ("Fee" or "Doctor fee" if the fee has no name): `<fee name> — Collected by the Doctor` and `<fee name>: collected by the doctor`. Amounts, totals and the Ref. Doctor line do not change. The OPD test is in each of `five_five_opd_bill_custom_4`, `five_five_paper_with_headings` (staff fee sub-row) and the shared `opd_fee_collected_by_doctor_note`. |
| `OPD Bill Print - Hide Doctor Name on Fee Lines Collected by Doctor` | Boolean   | `false` | Applies to every bill printed with the 5x5 Custom 4 template (`five_five_opd_bill_custom_4`), whatever its service type (OPD, inward and others). When `true`, a fee line marked "Collected by Doctor" does not show the doctor name; it shows the fee name instead ("Doctor fee" if the fee has no name). The show-name option keeps its own scope (OPD bills only). Other fee lines keep the doctor name as the show-name option says. Other paper types do not read this key. |

## Channelling Cancel and Refund

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Channel - Default Cash as Cancellation and Refund Payment Method` | Boolean | `false` | Manage Booking (by date). When `true`, the Cancel tab and the Refund tab open with Cash selected, also for a booking paid with Multiple Payment Methods. The cashier can select another method. If Cash is not available for channelling, the paid method stays the default. When `false`, they open with the method the booking was paid with. Agent, online and credit bookings keep their own default. See issue #26833. |

## Channel Doctor Payment Voucher

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Channel Doctor Payment - Print Summary Voucher and Show Detailed Voucher` | Boolean | `false` | When `true`, the channel doctor payment pages print the A4 summary voucher (one row for each service, with the number of patients and the amount) and show a Detailed Voucher section below it (one row for each patient, grouped by service, with Print Detailed and Download PDF). Read on Pay Doctor (`channel/channel_payment_staff_bill.xhtml`), Pay Session (`channel/channel_payment_session_by_dates.xhtml`, `channel/channel_payment_session.xhtml`; the Paper Type selector is hidden) and the payment reprint page (`channel/channel_payment_bill_reprint.xhtml`, which also has Print Original and Print Original Detailed). The service is the category of the booked session item. Composites `resources/bill/channel_doctor_payment_summary_voucher.xhtml`, `channel_doctor_payment_detailed_voucher.xhtml` and `channel_doctor_payment_detailed_section.xhtml`; bean `ChannelDoctorVoucherController`. When `false`, the pages show the current vouchers. See issue #26793. |

## OPD Doctor Payment Voucher

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `OPD Doctor payment bill is five five printed paper` | Boolean | `false` | When `true`, the OPD Doctor Payment voucher (Professional Payments > payment staff bill, all four tabs: Detailed, Summarised, Summary, Individual) also shows a 5x5 format for pre-printed paper. It prints no letterhead (no institution, department, address or phone). Margins and fonts follow the 5x5 OPD bill. Read in `opd/professional_payments/payment_staff_bill.xhtml`; composite `resources/bill/staff_payment_five_five_printed_paper.xhtml`. Separate from `OPD Doctor payment bill is five five paper.` (the 5x5 format with headings). Turn the other format keys off, or each format that is on shows. Set in the page Settings dialog (#26622). |

## Discount Schemes

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `Discount Schemes - Flat Rate Enabled`                           | Boolean   | `false` | When `true`, a discount scheme ticked Flat Rate (`PAYMENTSCHEME.FLATRATE`) gives every discountable item one rate that depends on the gross total of the bill and the payment method. The item, category, parent category, department, site and credit company rates of that scheme are not used. A payment method without ranges, or a total outside every range, gets no discount. The rate is worked out again when the bill changes and at Settle. When a line fails on stock while a retail sale with payment is being settled, the remaining lines keep the rate quoted before Settle, so the net total can only go down. The Minimum Bill Value to Qualify still applies. When `false`, or the scheme is not ticked, the scheme works as without this option. Read by OPD Billing, OPD Billing for Cashier and its cashier settle, and the pharmacy retail sale screens and their cashier settle. The gross total of the whole bill, with non-discountable items, picks the range, unless `Discount Schemes - Flat Rate Range by Discountable Items Total` is on. One range gives one percentage to all discountable items (not progressive). Each range is a `PaymentSchemeDiscount` row with only the scheme, the payment method, `fromPrice`, `toPrice` and the percentage (no bill type, department or other target). A range covers a total above `fromPrice`, up to and including `toPrice`, so the next range starts at the previous `toPrice` (1000-3000, 3000-5000). `toPrice` = 0 (the column default; null is read the same way) means no upper limit. The Discount Scheme page shows the Flat Rate tick and the ranges section only while the option is on (privilege `MembershipSchemes`). The Discount Scheme page uses `FlatRateDiscountService`: `fetchFlatRateRanges` / `fetchAllFlatRateRanges` list ranges, `saveFlatRateRange` checks and saves one range (it calls `isValidRange` and `findOverlappingRange`), `retireFlatRateRange` removes one and `updateScheme` retires all of them when the tick is removed. Channelling does not read the range rows of a scheme ticked Flat Rate, also while the option is off. The tick protects them: retire the ranges of a scheme before its tick is removed. See issue #26591. |
| `Discount Schemes - Flat Rate Range by Discountable Items Total` | Boolean | `false` | Used only by a flat rate discount scheme. When `true`, only the gross of items with Discount Allowed picks the range, at OPD billing, pharmacy retail sale and both cashier settles. All fees of such an item count, also doctor fees, which get no discount. When `false`, the gross of the whole bill picks the range. The Minimum Bill Value to Qualify uses the gross of the whole bill in both cases. See issue #27138. |

## Inward Discharge

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `Inward Administrative Discharge - Require Nursing Discharge`   | Boolean   | `true`  | Controls whether `BhtSummeryController.checkDischargeTime()` requires `PatientEncounter.isNursingDischarged()` before allowing administrative discharge (the "Discharge" action on the Interim Bill) for room-charged admissions. Some hospitals do not use the nursing discharge workflow; setting this to `false` for those institutions lets administrative discharge proceed without it. See issue #22607. |

## Inpatient Payment Warning

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Inpatient Payment - Warn When Payment Is Less Than Patient Due` | Boolean | `false` | When `true`, a warning (never a stop) shows when the payment is less than the patient's due amount by 1.00 or more. It shows on Make a Payment only: under the Cash paying amount as it is changed, and after any payment is saved. The due is the final bill due that Make a Payment uses (the credit company share is never counted); it is read from the database. The warning clears when the BHT or the payment method changes. The action always completes. Shared check: `PatientDueWarning`. See issue #26403. |

## Inward Payment Refund Receipt

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Inward Payment Refund Bill Five Five Custom 3 Paper` | Boolean | `false` | When `true`, the inward refund receipt (print after the refund is saved in `inward_bill_refund.xhtml`, and the reprint in `inward_reprint_bill_refund.xhtml`) shows the Five Five Custom 3 layout (composite `five_five_custom_3_inward_refund`, title "INWARD PAYMENT REFUND RECEIPT", "Refund Amount" as a positive number) in Original and Duplicate panels, and the old refund receipt is hidden. When `false`, the old refund receipt shows. Separate from `Inward Payment Bill Five Five Custom 3 Paper`, which only controls the payment receipt. The option is read by department first: a department row ("<Department name> - Inward Payment Refund Bill Five Five Custom 3 Paper") is made on first use. Set that row to `true` too for each department that needs the layout; setting only the application row may not take effect. Set it from the application options page. See issue #26764. |
| `VAT Reg. No.` | Long text | empty | The VAT registration number. Prints as "VAT Reg. No. : <value>" on the Custom Bill 4 inward final bill (under the hospital header) and on the inward payment and refund receipts in the Five Five Custom 3 layout (Original and Duplicate). On the Custom 3 receipts it prints in the bill details, under Bill No., whether or not `Enable Inward Payment Custom 3 Bill Header` is on. On the Five Five Custom 3 receipts the line is hidden when the value is empty. The Custom Bill 4 final bill shows the label even when the value is empty. See issue #26772. |

## Inward Combined Payment Receipt

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Inward - Show Combined Payment Receipt Button` | Boolean (application scope) | `false` | When `true`, the Inpatient Dashboard shows a "Combined Payment Receipt" button beside Make a Payment, for users with the `InwardDoctorPaymentAccess` privilege (the one that guards Make a Payment). It opens a printable A4 statement of the patient payments of that admission: deposits, payments and post-final-bill payments, with their refunds as minus, and the total paid. It is a report: no bill, no bill number, no payment row and no cash flow is written. Cancelled bills and cancellation bills are both left out, and credit company payments are never included. Bill types: `INWARD_DEPOSIT`, `INWARD_PAYMENT`, `POST_FINAL_BILL_INWARD_PAYMENT` and the `_REFUND` type of each. A bill is left out when its `cancelled` flag is set or a cancellation bill points at it. When `false` nobody sees the button. |
| `Inward Combined Payment Receipt - Paper Type` | Short text (application scope) | `A4` | Paper of the combined payment receipt print. `A4` is the original layout. `FiveFivePrePrinted` prints on 5x5 inch paper that already has the hospital header: no header, sans-serif black 12px text, starts below the top offset, ends with "Powered by CareCode (Pvt) Ltd." (class `combinedReceiptLq50`, `inward_combined_receipt_lq50.css`). `FiveFiveBlank` prints the header on 5x5 paper. Any other value is treated as `A4`. |
| `Inward Combined Payment Receipt - Five Five Pre-Printed Top Offset` | Short text (application scope) | `1.0in` | Distance from the top of the page where printing starts on `FiveFivePrePrinted` paper. A number with 1 or 2 whole digits and up to 2 decimals, then `in`, `mm` or `cm` (for example `1.0in`, `0.75in`, `25mm`, `2.5cm`). Spaces around the value and letter case are ignored. Any other value, such as `100mm` or `1 in`, falls back to `1.0in`. |

## Inward Professional Fees

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Inward Professional Fee - Allow Fee Collected By Doctor` | Boolean | `false` | Controls whether the inward professional fee add page offers a "Collected by Doctor" switch beside FOC, that is, whether NEW fees can be marked. A fee added with it on is saved with `BillFee.collectedByDoctorAtBilling` and is not payable by the hospital: it is left out of the patient bill total, due and claimable amount (final and interim) and out of the payment due lists, makes no Payment/drawer/cashbook entry, and patient bills print only the note "Fees Collected by the Doctor" outside the net total. `paidValue` and `settleValue` stay 0 (the fee is not recorded as paid), so the bill can still be cancelled. Turning the option off only stops new fees being marked; fees already marked keep the saved flag, stay excluded and still print the note. Fees flagged on the surgery payment page (`feeCollectedByDoctor`) behave as before, with the key on or off. See issue #17490. |

## Inward Professional Payment Vouchers

Pages: Professional Payment - Inward (`inward/inward_bill_professional_payment.xhtml`) and its reprint (`inward/inward_reprint_staff_payment.xhtml`). See issue #25999.

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Inward Doctor Payment - Show Bill Format Tabs and Paper Settings` | Boolean (application scope) | `false` | When `true`, both pages show the voucher in tabs (Detailed, Summarised, Summary, Individual), like Professional Payment - OPD, and a Settings button (privilege `ChangeReceiptPrintingPaperTypes`) to choose the paper. When `false`, the pages print as before, from the `Inward Doctor payment bill is a ...` keys. |
| `Inward Doctor Payment Tabs - Paper is A4` | Boolean (application scope) | `true` | With the tabs on, prints each tab on A4. The Detailed tab uses the inward A4 voucher (BHT number and surgery). |
| `Inward Doctor Payment Tabs - Paper is Five Five` | Boolean (application scope) | `false` | With the tabs on, prints each tab on 5x5 paper. |
| `Inward Doctor Payment Tabs - Paper is POS` | Boolean (application scope) | `false` | With the tabs on, prints each tab on POS paper. |
| `Inward Doctor Payment Tabs - Paper is Five Five Pre-Printed` | Boolean (application scope) | `false` | With the tabs on, prints on 5x5 paper that already has the header: no header is printed and the text starts at `Inward Doctor Payment - Five Five Pre-Printed Top Offset`. Detailed and Individual tabs use the new inward components. See issue #26545. |
| `Inward Doctor Payment Tabs - Paper is Five Five Blank` | Boolean (application scope) | `false` | With the tabs on, prints on blank 5x5 paper: the header is printed. See issue #26545. |
| `Inward Doctor payment bill is a five five pre-printed paper.` | Boolean (application scope) | `false` | The same pre-printed paper with the tabs off (Print and Print Individual on the settle page, Print on the reprint page). |
| `Inward Doctor payment bill is a five five blank paper.` | Boolean (application scope) | `false` | The same blank paper with the tabs off. |
| `Inward Doctor Payment - Five Five Pre-Printed Top Offset` | Text (application scope) | `1.5in` | Space at the top of the pre-printed paper. Only a length in `in`, `mm` or `cm` is used (for example `2.5cm`, `63mm`, `1.5in`); any other value gives `1.5in`. The Settings dialog refuses a bad value. |
| `Inward Doctor Payment - Five Five Signature Space` | Text (application scope) | `2cm` | Space above the signature lines on the pre-printed and blank 5x5 papers. Same allowed values as the top offset; any other value gives `2cm`. The existing A4, 5x5 and POS papers do not use it. |
| `Hide the details on the Inward Doctor Payment Bill` | Boolean (application scope) | `false` | With the tabs on, hides the fee list on the A4 Detailed voucher. Inward copy of the OPD key `Hide the details on the OPD Doctor Payment Bill`. |
| `Hide the Header Details on the Inward Doctor Payment 5x5 Bill` | Boolean (application scope) | `false` | With the tabs on, replaces the hospital header with a blank space on the 5x5 Detailed, Summarised and Summary vouchers. Inward copy of the OPD key `Hide the Header Details on the OPD Doctor Payment 5x5 Bill`. |

**New 5x5 papers (#26545).** The paper keys are independent switches, like the existing ones, so a paper prints only when its key is on. `Paper is A4` is on by default, so **turn `Paper is A4` off** (Settings dialog, or the key) to print only the pre-printed or blank paper; if A4 stays on, the A4 voucher prints as well. The Settings dialog (tabs on) has a tick for each new paper and the two text values. Print Individual on the new papers prints one voucher per BHT with the columns BHT, patient, surgery and amount (a bill without a surgery prints an empty cell). The amounts are the same stored values as on the other papers. The new papers use new inward components in `resources/inward/bill` for all four tabs: `inward_staff_payment_five_five_voucher` (Detailed), `inward_staff_payment_five_five_summarised`, `inward_staff_payment_five_five_summary` and `inward_staff_payment_individual_five_five`. Each has the attribute `prePrinted`, prints the header only on the blank paper, and uses the top offset and signature space keys on every tab. The shared 5x5 components and the OPD components are not changed. The new components use tighter spacing between the lines (rules, title and totals) to save vertical space on the 5in page (the `.fiveinchbill` box is a fixed 13.5 cm high, so a long top offset can push the content past the page); the font size is not changed.

The two inward Hide keys are in the Settings dialog of the settle page. The OPD keys no longer affect the inward tabs; OPD pages and the inward view with the tabs off print as before. The shared 5x5 Summarised and Summary vouchers take the key to read as the attribute `hideHeaderConfigKey` (default: the OPD key); the inward A4 and 5x5 vouchers take `hideDetailsConfigKey` / `hideHeaderConfigKey` (default: none, never hidden).

## OPD Billing Fees

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `OPD Billing - Allow Fee Collected By Doctor` | Boolean | `false` | When true, the OPD billing page (Fees tab) shows a "Collected by Doctor" tick on each doctor fee, so NEW fees can be marked. A marked fee (`BillFee.collectedByDoctorAtBilling`) is left out of the bill net total and the amount paid at the cashier, is left out of the OPD doctor payment due lists, and the printed bill shows the note "Fees Collected by the Doctor". Turning it off later does not change fees already marked (the flag is read from the saved fee). Same flag as the inward key above (#25731). |

## Inward Appointment

| Key | Type | Default | Description |
| --- | ---- | ------- | ----------- |
| `Inward Appointment - Allow Saving Without Payment` | Boolean | `false` | Inpatient > Appointment > Add Appointment. When on, any appointment type (room, procedure, consultant, department and their combinations) saves with no payment method and no amount: the appointment bill carries no value, and no payment, cashier drawer, cashbook or patient balance entry is written. If a payment method is chosen, the normal payment flow runs unchanged. Manage Appointment shows a Paid / Not paid column; an unpaid appointment has no deposit, so the appointment-to-admission deposit conversion skips it. Off keeps payment compulsory (#17371). See issues #25706, #17487. |
| `Inward Appointment - Allow Appointment Without Referring Doctor` | Boolean | `false` | When on, the Referring Doctor is not required to save an inward appointment. See issue #17487. |

## Inward Final Bill

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Inward Final Bill - Discount Comment Required` | Boolean (application scope) | `false` | When `true`, a discounted inpatient bill cannot be saved without a Discount Comment. On the Inward Final Bill page, **Save Final Bill** stops when the bill has any discount (item, charge type or bill level). On the Edit Provisional Bill page, **Save Bill** and **Settle Bill** stop when the Discount box is above zero. When `false` the comment is optional. The comment prints under the discount on the final bill. See issue #25699. |
| `Inward Final Bill - Line Discount Comment Required` | Boolean (application scope) | `false` | When `true`, **Save Final Bill** on the Inward Final Bill page stops when a line of the Charge Types table has a **Type Discount** and an empty **Comment**. The message names the lines. This includes the doctor, assistant and technician lines. When `false` the comment is optional. The line comment does not print on the final bill. |
| `Inward Final Bill - Print Line Prices After Type Discount` | Boolean (application scope) | `false` | When `true`, the final bill prints each charge line after its **Type Discount**. That discount is left out of the printed Discount row, Total and Claimable Total. Item Discounts and the Bill Level Discount still print in the Discount row. Doctor, assistant and technician lines keep the full price, because they list each person's fee; their Type Discount stays in the Discount row. If a Type Discount is more than the line's Adjusted Total, the line prints 0.00 and the rest stays in the Discount row. If the bill discount was later changed to less than the Type Discounts of its lines, that bill prints the full line prices. The Net Total and all saved amounts do not change. It applies to all final bill layouts, the raw text print and the PDF saved at approval. Bills approved before the change keep their saved PDF. |
| `Inward Interim Bill - Allow Discount` | Boolean (application scope) | `false` | When `true`, the Interim Bill page (Inpatient > Interim Bill) shows a **Discount (amount)** box, a **Discount Comment** box and **Save Discount**, until the admission has a final bill. The amount and comment are saved on the admission (columns `INTERIMBILLDISCOUNT`, `INTERIMDISCOUNTCOMMENT`). Recalculating the Interim Bill and opening **Create Final Bill** read them back, so the Final Bill keeps the discount as its bill level discount and the same comment. The amount is kept to 2 decimals and may not be more than the charges that allow discount. If the charges later fall below the saved discount, the discount is not applied, the user sees a message, and the user enters it again. The discount is an amount only; VAT is computed as before. When `false` the Interim Bill has no discount entry and nothing is read back. See issue #26526. |
| `Inward Final Bill - Number Without Department Code and Shared Serial` | Boolean (application scope) | `false` | When `true`, a new inward final bill number prints as `INWFINAL/<serial>/<version>`, with no department code. One counter serves all admitting departments. On first use it starts at the highest per-department INWFINAL counter, so no printed number repeats. The Institution Bill No keeps its own counter. When `false`, the number is `<department code>/INWFINAL/<serial>/<version>` from a per-department counter. Old bills keep the number they printed. See issue #25696. |

## Inpatient Reports

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `Inpatient Reports - Show Gross Value, Discount and Service Charge` | Boolean | `true` | Shows the Gross Value, Discount and Service Charge columns on the Inpatient Pharmacy Issue Summary and Inpatient Pharmacy Net Summary. Does not affect the Inpatient Invoice Journal. See issue #22689. |
| `Inpatient Invoice Journal - Show Gross Total, Discount and Service Charge Columns` | Boolean | `true` | Shows the Discount, Charge Type Discount, Bill Level Discount, Service Charge and Gross Total columns on the Inpatient Invoice Journal (screen and export). Net Total always includes them; with this off, the charge columns don't add up to Net Total. The two final-bill discount columns appear only when a row has a non-zero value. See issues #24935 and #24937. |

## Theatre

The theatre surgery service bill (`theater/inward_bill_surgery_service.xhtml`) chooses its item
list from three booleans rather than one setting, matching the multi-boolean mode idiom used
elsewhere (e.g. `Pharmacy Transfer is by Cost Rate` / `by Purchase Rate` / `by Retail Rate`).

They are read in a **fixed precedence, most restrictive first**, by
`ItemController.completeTheatreItems`, so a hospital that ticks more than one still gets a defined
result:

1. `Theatre Surgery Bill - List Services Mapped to the Logged Department`
2. `Theatre Surgery Bill - List All Services and Investigations`
3. `Theatre Surgery Bill - List All Services`
4. `Theatre Surgery Bill - List Theatre Services Only` — the default mode

`List Theatre Services Only` is a **declarative marker for the default mode, not a live switch**.
It names what the final branch does, but since that branch is the default, unticking it does not
change the item list — the bill still falls back to theatre services only. It is read alongside the
others, with an all-disabled guard, so the key is not silently ignored.
`TransferIssueController`'s three transfer-rate booleans have the same shape.

All four resolve **department-scoped key first, then application-wide**, via
`ConfigOptionController.getBooleanValueByKeyReadOnly`. To override for one department only, set
`<Department Name> - <key>`, e.g. `Operation Theatre - Theatre Surgery Bill - List All Services`.
The read-only accessor is deliberate: this runs on every autocomplete keystroke and must not
persist a ConfigOption row just because someone typed.

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `Theatre Surgery Bill - List Services Mapped to the Logged Department` | Boolean | `false` | Lists only items mapped to the logged department via `ItemMapping`. Highest precedence. Use when the theatre needs a curated subset. Create the mappings under Administration → Manage Items → Item Mapping, or in bulk with `POST /api/item-mappings/bulk` (see `developer_docs/api/using-apis/API_ITEM_MAPPINGS.md`). Items created later must be mapped too, or they will not appear. |
| `Theatre Surgery Bill - List All Services and Investigations`    | Boolean   | `false` | Lists every `Service`, `InwardService`, `TheatreService` and `Investigation`. Use when theatre staff bill both services and investigations; unlike the mapped mode, it needs no per-item mappings and picks up newly created items automatically. |
| `Theatre Surgery Bill - List All Services`                       | Boolean   | `false` | Lists `Service`, `InwardService` and `TheatreService` (one polymorphic query — the latter two extend `Service`). Use when the hospital bills theatre consumables from its ordinary service master rather than a dedicated Theatre Service master. |
| `Theatre Surgery Bill - List Theatre Services Only`              | Boolean   | `true`  | The default mode: only items whose DTYPE is `TheatreService`. This was the hardcoded behaviour before the setting existed, so a hospital that changes nothing sees no change. Note that most deployments have an **empty** Theatre Service master, in which case this mode lists nothing — see issue #23743. |

Inactive items are excluded in all four modes.

## Pharmacy Procurement

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `Pharmacy - Allow Cross-Department PO Receiving`                | Boolean   | `false` | Institution-wide toggle. When `true`, the Purchase Orders for Receiving list (and its wholesale/with-approval/DTO variants) drops the same-department restriction, so a PO created in one department (e.g. Pharmacy) can be received/GRN'd from any other department in the same institution (e.g. Store). Institution isolation is unaffected — POs from a different institution never appear. Added for RMH Hambantota, which creates POs in Pharmacy but receives into Store. See issue #21848. |
| `Pharmacy - PO Item Search for GRN Shows Only POs with the Item Not Fully Received` | Boolean | `false` | Affects the *Item Name* filter on *Approved POs to Create GRN (Optimized)* (`pharmacy_purchase_order_list_for_recieve_dto.xhtml`). When `false`, every PO containing the item is listed. When `true`, a PO is listed only while approved, non-cancelled GRNs (normal or wholesale) have not yet received the item's full ordered qty or free qty. Saved or finalized but unapproved GRNs (`PHARMACY_GRN_PRE`) do not count. Implemented in `SearchController.createPoTablePharmacyDto()`. |
| `Pharmacy - List Packs (AMPPs) in Item Selection`               | Boolean   | `true`  | When `false`, Packs (AMPPs) are excluded from every pharmacy item autocomplete that offers them — Purchase Order Request (JPA and native), Direct Purchase, Purchase, Donation, Batch Create and Transfer Request — so only AMPs (plus VMPs/VMPPs on Transfer Request) can be chosen. On the Purchase Order page the supplier-item dropdown and the *Add All Supplier Items* / *Below ROL* buttons also drop AMPPs from the supplier's item list (`ItemController.removeAmppsIfNotListed()`). GRN, Issue and Transfer Issue have no AMPP picker of their own (they take items from the PO, the request or stock), so they follow automatically. Bills that already contain AMPPs are unaffected. Implemented in `ItemController.isAmppListedInItemSelection()`. See issue #24164. |
| `Print Profit % in GRN Bill`                                    | Boolean   | `true`  | Prints the profit column on GRN prints: Profit % on *A4 Paper Format Two* (`grn_with_costing_new`, shown after Finalize/Approve and on the costing reprint) and GP Profit% on `grn.xhtml` (no-costing layout, used by GRN reprint) and `grn_wholesale.xhtml`. Set `false` to leave the column out (e.g. when the GRN print goes to the supplier). Independent of `Show Profit Percentage in GRN`, which controls the column on the GRN entry screen. See issue #24357. |
| `Allow Entering Total Purchase Value to Calculate the Purchase Rate in Direct Purchase and GRN Costing` | Boolean | `false` | When `true`, the Purchase Value box on Direct Purchase becomes editable, and the native GRN costing page (`pharmacy_grn_costing_native.xhtml`) gets an editable Purchase Value column. The user enters quantity and total purchase value (paid quantity only, before line discount) and the purchase rate is derived as value / quantity at full precision (per pack for a pack item), shown with 2 decimals; the value stays exactly as typed and the line discount still applies after. Changing the quantity afterwards recomputes the rate from the typed value; typing a different rate makes the rate win again. Quantity 0 shows a message and derives nothing; clearing the value box goes back to rate entry. Switching the option from `true` to `false` reloads saved unfinalised lines from their stored rate, so a value-derived line can move by a fraction of a cent. When `false` nothing changes. See issue #22864. |

### GRN Item Table Columns (native GRN page)

Columns of the added-items table on `pharmacy/pharmacy_grn_costing_native.xhtml` (Pharmacy → Procurement → Create GRN from PO). Every option defaults to `true`, so hospitals that set nothing see every column. Hiding a column only stops it rendering; the line keeps the value it was created with (see each row) and nothing else about saving changes. Item Name, Receiving Qty, Purchase Rate, Retail Rate, Date Of Expiry, Batch No and Actions are always shown because a GRN cannot be completed correctly without them. See issue #24171.

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `Medicine Identification Codes Used`                            | Boolean   | `true`  | Shows the Code column (shared with other pharmacy pages). |
| `GRN - Show Ordered Qty Column`                                 | Boolean   | `true`  | Shows the Ordered Qty column. |
| `GRN - Show Ordered Free Qty Column`                            | Boolean   | `true`  | Shows the Ordered Free Qty column. |
| `GRN - Show Received Free Qty Column`                           | Boolean   | `true`  | Shows the Received Free Qty input. When hidden, the line receives the free quantity still outstanding on the PO. |
| `GRN - Show Discount Rate Column`                               | Boolean   | `true`  | Shows the Discount Rate input. When hidden, no line discount is applied (a GRN line starts at 0). |
| `GRN - Show Wholesale Rate Column`                              | Boolean   | `true`  | Shows the Wholesale Rate input. When hidden, the wholesale rate stays 0 (a GRN line starts at 0). |
| `GRN - Show Line Net Total Column`                              | Boolean   | `true`  | Shows the Line Net Total column. |
| `GRN - Show Comments Column`                                    | Boolean   | `true`  | Shows the Comments input. |
| `Show Profit Percentage in GRN`                                 | Boolean   | `true`  | Shows the Profit % column. |

## Inventory Reports

| Key                                                              | Type      | Default | Description                                                                                             |
| ---------------------------------------------------------------- | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `Cost of Goods Sold Report - Display Stock Correction Section`  | Boolean   | `true`  | Controls whether the Stock Correction section is displayed and calculated in the Cost of Goods Sold report. |

## Collecting Centre

| Key                                                              | Type      | Default | Description                                                                                             |
| ----------------------------------------------------------------  | --------- | ------- | ------------------------------------------------------------------------------------------------------- |
| `Collecting Centre Agent Payment - Skip Payment Record`         | Boolean   | `true`  | When true, `CollectingCentrePaymentController.createPayment()` does not create a `Payment` record for Collecting Centre Agent Payment / Cancellation bills (`CC_AGENT_PAYMENT`, `CC_AGENT_PAYMENT_CANCELLATION`). These are agent/collecting-centre commission payouts, not cashier cash collections, and should not appear in cashier reports (All Cashier Summary, Cashier Summary, Cashier Details). The `Bill` itself is still created for agent-balance history and printing. See issue #21840. |


## Laboratory Sample Lock

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Block cancellation and refund of OPD, package and collecting centre bills once the laboratory has accepted a sample` | Boolean (application scope) | `true` | When true, `LabSampleLockService` blocks cancel, refund and return of OPD (individual, batch, package) and Collecting Centre bills once the laboratory has accepted a sample of any investigation on the bill (received at the lab or processed further; a sample that is only collected or sent does not lock; rejected samples do not count). No privilege overrides it; the lab must first revert the sample collection. The older keys `Enable the Special Privilege of Canceling OPD Bills` and `Enable the Special Privilege of Canceling CC Bills` are no longer read by these paths. |

## Laboratory Quality Control

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Lab Quality Control - Days Before Expiry To Warn About A Control Lot` | Long (application scope) | `30` | The Control Lots and Targets page shows a warning for an active control lot when its expiry date is this number of days away or less. With 0, the warning starts on the expiry date. A lot past its expiry date always shows a warning. |

## Inward Admission: Guardian and NIC Checks

All rules live in `AdmissionGuardianRules` (`com.divudi.service.inward`) and return the list of missing-field messages. Callers decide whether to apply them and show the messages: `AdmissionController.errorCheck()` (admit; Provisional Emergency exempt), `AdmissionController.markRapidTempAdmissionComplete()` ("Mark as Verified"), and `BhtEditController.saveCurrent()` (Edit Admission Details; Provisional Emergency exempt). Per-field keys (`Guardian ... is Required in Patient Admission`) are only read when `Guardian Details Required in Patient Admission` is on. `PatientEncounter.getGuardian()` never returns null (it creates a `Person`). See issue #25032.

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Inward Admission - Require Patient NIC or Guardian NIC` | Boolean | `false` | Blocks when both the patient NIC and the guardian NIC are blank (always trimmed). Independent of the guardian master switch. Applies to baby admissions; skipped for Provisional Emergency at admit time. With `Guardian NIC is Required in Patient Admission` on, the guardian NIC is still always demanded, so hospitals wanting "either one" turn that key off. |
| `Inward Admission - Enforce Guardian Checks When Marking Provisional Emergency Complete` | Boolean | `false` | Runs the guardian checks and the NIC rule in `markRapidTempAdmissionComplete()` before the flag is cleared. |
| `Inward Admission - Enforce Guardian Checks in Edit Admission Details` | Boolean | `false` | Runs the guardian checks and the NIC rule in `BhtEditController.saveCurrent()` before anything is saved. Skipped when the admission is still Provisional Emergency. A new key rather than the existing guardian keys, because those hospitals hold old admissions with blank guardians. |
| `Inward Admission - Guardian Checks Treat Whitespace-Only Values as Missing` | Boolean | `false` | Uses `trim()` for guardian name, NIC, address, mobile and home phone in every place the guardian checks run. Off keeps the original `isEmpty()` behaviour (a single space passes). |

**Shared database, two servers:** each server caches config in memory, so a key changed through one server reaches the other only after **Reload Config** (Application Options page) or its next cache reload. A key with no stored row is created with the default of whichever server reads it first; `Guardian Home Phone Number is Required in Patient Admission` defaulted to `true` in older deployed code and is `false` in current `development`. Before enabling the guardian check at a hospital, save every per-field row explicitly.

## Inward Admission: BHT Number Series

BHT counters are `AdmissionNumber` rows, drawn by `BillNumberGenerator` (`fetchNextAdmissionNumber`, `peekNextAdmissionNumber`, `resetAdmissionNumber`, `returnAdmissionNumber`). The text of the number is built in `InwardBeanController.formatBhtText`. See issue #22142.

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Generate Separate BHT Number Series for Each Institution` | Boolean | `false` | Existing key, unchanged. One counter per institution, with the institution code as a prefix. |
| `BHT Number Series Is Shared Across Admission Types` | Boolean | `false` | When true, every admission type draws from one counter (per institution when the key above is on). The shared counter is the `AdmissionNumber` row with no admission type and no enum. When it does not exist yet it starts from the highest existing counter in the same scope (so numbers never go lower), or the admission count if there is none. The per-type rows are left in place and unused while the key is on. Turning it off returns to the per-type rows, which stay at their old values. |
| `Reset BHT Number Series Every Year` | Boolean | `false` | When true, the counter key includes the current calendar year (`AdmissionNumber.counterYear`, nullable; null is the single never-resetting series). **Applies only when the year is in the BHT text**: the existing Bht Number With Year preference (`bhtNumberWithYear`) is on, or `BHT Number Shows Only Year And Number` is on. Otherwise the key is ignored and a warning is logged, because the series would restart in January and repeat printed numbers. A year with no counter row starts from the higher of the admissions already created that year (0 in a new year) and, when the text keeps its old prefix (type code or BHT, then year), the lifetime counter of the same scope, so a key switched on mid-year does not climb back into numbers already printed this year. Turning the key off and on again within one year can reissue numbers already printed that year (the counters are not reconciled); avoid doing so. The first yearly counter can continue from the lifetime counter (e.g. start at 501 after 500); a later year with no admissions starts at 1. The lifetime counter is used only for the first yearly row of the scope; once a yearly row exists, a new year starts from its admission count. In the year-and-number format only the admission count is used (the text prefix is new). The admission type's addition to count is not applied. Cancelling an admission returns its number to that admission's own year. |
| `BHT Number Shows Only Year And Number` | Boolean | `false` | When true, the text is `YYYY/NNNN` (e.g. `2026/0001`): no admission type code and no `BHT`. The institution code is still added in front when `Generate Separate BHT Number Series for Each Institution` is on, because each institution then has its own series. Because the text cannot tell admission types apart, the series is always shared across admission types while this key is on, whatever the shared key says. Ignores `Bht Number With Year` and `Bht Number Without Admission Type`. For a series that restarts each year, also turn on `Reset BHT Number Series Every Year`; without it the number carries on across years under a new year prefix. |
| `BHT Number Minimum Digits` | Integer | `0` | Pads the running number with leading zeros to at least this many digits (4 gives `0001`). 0 means no padding, the old behaviour. Applies to every text format; it changes only how the number is printed, not the counter. Numbers wider than the setting print in full. The setting is clamped to 0..12 in code, so a bad value cannot overflow the BHT column. |

The shared and yearly keys combine: shared plus yearly gives one series per year for all admission types. Both are read on every draw, so a change takes effect after the config cache reloads. The `counterYear` column is a nullable schema addition, added by Add Missing Fields; no data migration script is needed.

**Warning: switching the shared series back off.** With `Bht Number Without Admission Type` on (text `BHT/<year>/<n>`, no type code), the per-type counters resume at their old values, which are below numbers the shared series has already issued, so numbers repeat. While the text omits the admission type, keep the shared key on; do not switch it off, because even per-type counters reset above the shared maximum can issue the same number to two types. To switch it off, first restore distinct type prefixes in the text and reconcile the counters (BHT Number Management page). The same applies to `BHT Number Shows Only Year And Number`, which keeps the series shared while it is on.

**Deploy order.** `AdmissionNumber.counterYear` is mapped on the entity, so every BHT number read fails until the column exists, even with all keys off. Add it **before** the WAR containing it is deployed: a nullable integer column `counterYear` on the admission number table (check that table's name case on the target database; the build being replaced cannot add it). Add Missing Fields in the new build also adds it, but only after the deploy, when BHT reads already fail.

## Inward Final Bill - Custom Bill 3 Claimable / Not Claimable copies

Issue #17566. Both keys are application-wide Booleans, default `false` (existing "Custom Bill 3" and "Custom Bill 3 (Duplicate)" buttons are unchanged when both are off). Set either or both.

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Inward Final Bill - Custom Bill 3 - Show Claimable Copies` | Boolean | `false` | Adds Claimable Patient, Hospital and Duplicate copy buttons (Custom Bill 3 layout, professional fees included) to the inward Final Bill page. |
| `Inward Final Bill - Custom Bill 3 - Show Not Claimable Copies` | Boolean | `false` | Adds Not Claimable Patient, Hospital and Duplicate copy buttons (Custom Bill 3 layout, without professional fees) and a Professional Fees copy button. |

## Inward Final Bill - Custom Bill 3 payments on copies without professional fees

Issue #26027. Read in `resources/inward/bill/finalBillCustom4.xhtml`, so it applies wherever Custom Bill 3 prints (Final Bill page and its reprint).

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Inward Final Bill - Custom Bill 3 - Show Payments On Copies Without Professional Fees` | Boolean (application scope) | `false` | On copies printed without professional fees (Not Claimable copies, Hospital Copy without professional fees), shows Paid By Patient, Paid By Company and Total Paid. The Due lines (Due from company, Due Amount) stay hidden. When `false` these copies show no payments, as before. Copies with professional fees are not affected. |

## Inward Final Bill Reprint - Custom Bill 3 Claimable / Not Claimable copies

Issue #26002. The same copies on the final bill reprint page (`inward/inward_reprint_bill_final.xhtml`, tab Custom Bills), inside the Custom Bill 3 section, so that section must also be shown (`Inward Final Bill - Show Custom Bill 4 Format`). Application-wide Booleans, default `false`; with both off the page is unchanged. The settle-page keys above are not read here.

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Inward Final Bill Reprint - Custom Bill 3 - Show Claimable Copies` | Boolean | `false` | Adds a "Custom Bill 3 - Claimable Copies" panel with Patient, Hospital and Duplicate copy buttons (professional fees included). |
| `Inward Final Bill Reprint - Custom Bill 3 - Show Not Claimable Copies` | Boolean | `false` | Adds a "Custom Bill 3 - Not Claimable Copies" panel with Patient, Hospital and Duplicate copy buttons (without professional fees) and a Professional Fees copy button. |

## Inward Final Bill - Custom Bill 4 Claimable / Not Claimable copies

Issue #26061. "Custom Bill 4" is its own component, `finalBillCustomBill4`, with its own stylesheet and wrapper class. The Custom Bill 3 keys above do not affect it, and these keys do not affect Custom Bill 3. On the Final Bill page the Custom Bill 4 buttons sit beside the Custom Bill 3 buttons.

**Print and reprint use the same settings.** Both the Inward Final Bill page (`inward_bill_final.xhtml`) and the Final Bill Reprint page (`inward_reprint_bill_final.xhtml`, tab Custom Bills) read the same two keys. There is no separate reprint key, and the reprint copies do not need a `Show ... Format` setting.

Both keys are application-wide Booleans, default `false`. With both off, neither page shows any Custom Bill 4 button. Set either or both.

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Inward Final Bill - Custom Bill 4 - Show Guardian` | Boolean | `true` | Shows the Guardian row on the Custom Bill 4 final bill print ("N/A" when no guardian). Set `false` to hide the row. |
| `Inward Final Bill - Custom Bill 4 - Show Professional Speciality` | Boolean | `true` | Shows the professional's speciality in brackets after the doctor's name on the Custom Bill 4 final bill print. Set `false` to show only the doctor's name and amount. |
| `Inward Final Bill - Custom Bill 4 - Prepared By Signature On Left` | Boolean | `false` | Swaps the signature lines on the Custom Bill 4 final bill print: Prepared by on the left, Patient/Guardian on the right. `false` keeps Patient/Guardian on the left. |
| `Inward Final Bill - Custom Bill 4 - Show User Code At Prepared By` | Boolean | `false` | Shows the code of the user who created the bill (`WebUser` code) under "Prepared by" on the Custom 4 and Custom Bill 4 final bill prints, in place of the name. A user without a code shows the name as before. A bill without a creator shows an empty value. `false` prints the name. Print and reprint use the same components, so both follow the key. See issue #26546. |
| `Inward Final Bill - Custom Bill 4 - Show Claimable Copies` | Boolean | `false` | Adds Claimable Patient, Hospital and Duplicate copy buttons (Custom Bill 4 layout, professional fees included) to the Final Bill and Final Bill Reprint pages. |
| `Inward Final Bill - Custom Bill 4 - Show Not Claimable Copies` | Boolean | `false` | Adds Not Claimable Patient, Hospital and Duplicate copy buttons (Custom Bill 4 layout, without professional fees) and a Professional Fees copy button to the Final Bill and Final Bill Reprint pages. |

Do not confuse these with `Inward Final Bill - Show Custom Bill 4 Format`, an older key that switches on the "Custom Bill 3 (Letterhead)" section on the reprint page (see `printer-configuration-system.md`).

## Inward Final Bill - Custom Bill 4 payments on copies without professional fees

Read in `resources/inward/bill/finalBillCustomBill4.xhtml`, so it applies wherever Custom Bill 4 prints (Final Bill page and its reprint). The Custom Bill 3 key of the same name does not affect Custom Bill 4, and this key does not affect Custom Bill 3.

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Inward Final Bill - Custom Bill 4 - Show Payments On Copies Without Professional Fees` | Boolean (application scope) | `false` | On Custom Bill 4 copies printed without professional fees (Not Claimable copies), shows Paid By Patient, Paid By Company and Total Paid. The Due lines (Due from company, Due Amount) stay hidden. When `false` these copies show no payments. Copies with professional fees are not affected. |
| `Inward Final Bill - Custom Bill 4 - Show Payments And Due Amounts On Copies Without Professional Fees` | Boolean (application scope) | `false` | On Custom Bill 4 copies printed without professional fees (Not Claimable copies), shows the paid lines and the Due lines (Due from company, Due Amount). The amounts are for the whole bill, as on copies with professional fees, so they do not match the totals on these copies. Switch it on only for a hospital that asks for this. It works with or without the option above. Copies with professional fees are not affected. |
| `Inward Final Bill - Custom Bill 4 - Calculate Totals And Due From Hospital Charges On Copies Without Professional Fees` | Boolean (application scope) | `false` | On Custom Bill 4 copies printed without professional fees: Total is the sum of the saved charge lines other than professional charges, Net Total is that Total less the bill discount, and Due Amount is that Net Total less Total Paid (it can be negative). The Due Amount line shows only with the option above on. When off, Due Amount is for the whole bill. A "Due from Patient" line on its own (the whole-bill due) is replaced by the Due Amount line on these copies. Copies with professional fees, and bills with a company due line, do not change. |
| `Inward - Show Balance Below This Amount As Zero` | Double (application scope) | `1.0` | An inward balance (due or refund due) whose absolute value is below this amount is shown as 0.00. Used on the Interim Bill and Final Bill pages, the Inward Payment page Due Amount box, Custom Bill 3 and the raw-text final bill print. Display only: saved totals, bills and payment limits keep the exact value. Set `0` to show every balance as it is. |

## Inward VAT per charge type

Issue #17491. One application-wide Double key per inward charge type, default `0` (VAT off). With every rate at 0 an inward bill is exactly as before.

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Inward VAT Percentage - <InwardChargeType name()>` (e.g. `Inward VAT Percentage - RoomCharges`) | Double | `0` | VAT rate in percent for that charge type. The interim bill and the final bill get one extra "VAT" row (charge type `ComputedVAT`) equal to the sum, over charge types with a rate above 0, of the type's net after item and charge-type discounts × rate ÷ 100, each rounded to 2 decimals. The row counts in the total, net total and due, splits between credit company and patient like any charge, and on the final bill becomes a bill item with `BillItem.vat` set. The VAT row is already part of the bill totals; the bill-header fields `Bill.vat` and `Bill.vatPlusNetTotal` are left unchanged and are not an additional VAT amount. Charge types covered by an inpatient package's fixed price are not taxed. The key uses the enum name, not the label, so renaming a label never loses the rate. A blank, negative, malformed, non-finite or above-100 stored value counts as 0. The settings page rejects a rate above 100 with an error and keeps the stored rate. |
| `Inward Charge Type Discountable - <InwardChargeType name()>` (e.g. `Inward Charge Type Discountable - RoomCharges`) | Boolean | `true` | Whether the bill-level discount of the Final Bill may fall on that charge type (issue #26527). Set it with the Discountable tick box on the Inward Charge Type Labels page; it applies to the whole instance, not to one admission. A type with no key is discountable, so nothing changes until a type is unticked. The bill-level discount is typed as an amount or as a percentage; a percentage is turned into an amount: percentage × the net of the discountable charge types (after item and charge-type discounts, before VAT), rounded to 2 decimals. The amount may not be more than that net; the Final Bill refuses a larger amount with a message. The discount is spread over the discountable rows in proportion to each row's net (the rule the VAT already used); a row that is not discountable gets no share, so its VAT base is not reduced. The computed VAT row is never discounted. The interim bill discount must follow the same rule. |

Set the rate at: Administration → Manage Inpatient Services → tab Charge Type Labels → Manage Charge Type Labels → column "VAT %" (Save or Save All). The `ComputedVAT` row has no rate of its own. The existing `VAT` and `RoomChargesVAT` charge types keep their old meaning (manual services) and are not touched.


## From CLAUDE.md (moved detail)

never change the meaning of an existing config key (no added/removed `!`, no new default). Hospitals store a value per key; create a new key whose name says what `true` does. CI `config-semantics-guard` fails PRs that do this.

## Error page

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Error Report - Support Email Address` | Short text (application scope) | blank | One email address. When a user clicks Report Error on the error page, the system queues one email to this address. The email holds only the reference number (for example `ERR-2026-000123`) and tells support to open Administration > Error Log. It never holds the error message, stack trace, the user's note or patient data. Blank, or a value that is not one plain address, sends no email. A failed email never affects the error page or the report. The row is not created until an administrator adds it on the application options page. |

## Two-factor login

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Refuse API logins of accounts not ticked as Service account while two-factor login is required for all users` | Boolean | `false` | When `true`, and both `Enable authenticator app two-factor login` and `Require authenticator app two-factor login for all users` are on, name-and-password logins (lab analysers, middleware, channelling API) are accepted only for accounts ticked as Service account on Manage User. When `false`, the "all users" switch does not affect those logins. See `developer_docs/deployment/two-factor-login-server-setup.md`. |

## Loyalty Points

| Key | Type | Default | Description |
| --- | --- | --- | --- |
| `Loyalty Points - Enabled` | Boolean | `false` | When `true`, OPD bills settled with a non-credit payment earn loyalty points for a patient who has a membership scheme with a rate set (Membership Administration, Loyalty Point Rates). The payment method Patient Points then spends points on OPD billing, and OPD cancel and return take back or return points. When `false`, nothing changes. See `developer_docs/billing/loyalty-points.md` and issue #25848. |
| `Loyalty Points - SMS code before redeem` | Boolean | `false` | When `true` (and `Loyalty Points - Enabled` is on), the cashier must enter an SMS code before a Patient Points payment on OPD billing. The code goes to the mobile number of the patient. It goes only to the saved mobile number, and shows the points to pay. The code is bound to the patient and to the points: if the points to pay change after the code was sent, the code is wrong and counts as a wrong entry. A larger value than the largest shown for a key below is read as the largest. It works for 5 minutes (fixed) and once. When `false`, redeeming works as before. Decided on #25848. |
| `Loyalty Points - SMS code resend wait seconds` | Integer | `60` | Least time between two codes for one patient. A value under 30 is read as 30. |
| `Loyalty Points - SMS code max SMS per patient per hour` | Integer | `5` (largest 20) | Codes sent to one patient in one hour. |
| `Loyalty Points - SMS code tries per code` | Integer | `5` (largest 10) | Wrong entries allowed on one code. The code then closes. |
| `Loyalty Points - SMS code bad codes before patient lock` | Integer | `3` (largest 10) | Locks the patient when this many codes were closed by too many wrong entries, or when the wrong entries on all codes reach tries per code times this number (default 15). The closed-code rule counts from the time each code closed. The wrong-entry rule counts the wrong entries of each code from the time the code was sent (used codes count too), also when no code closed. The longer remaining lock applies. A new code does not reset the count. |
| `Loyalty Points - SMS code patient lock minutes` | Integer | `30` (largest 1440) | How long the patient is locked, counted from the closing of the codes. No code is sent or accepted while locked. |
| `Loyalty Points - SMS code max SMS per hour` | Integer | `100` (largest 1000) | Codes sent to all patients in one hour. This counter is separate from the staff two-factor SMS limit. |
