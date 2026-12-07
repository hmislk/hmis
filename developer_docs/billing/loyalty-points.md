# Loyalty points

Business rules for loyalty points (issue #25848). Config key: `Loyalty Points - Enabled` (default off).

## Earning
- The patient needs a membership scheme. The membership is the card; there is no other card.
- Set the rate for each membership scheme and bill type: Membership Administration, Loyalty Point Rates (privilege `LoyaltyRatesManage`).
- The rates can also be read and set through the API: [API_LOYALTY_RATES.md](../api/using-apis/API_LOYALTY_RATES.md). The same privilege applies to a write.
- Rate is a percent of the bill value. 0.1 percent means 1 point for each 1000.
- Points earned = whole number of (bill value x rate / 100), rounded down.
- The earn base is the full bill value, also when points pay for the bill.
- Only bills paid with a non-credit method earn. Credit and Staff Credit bills never earn.
- Today OPD bills earn (bill type OPD Bill with Payment). Inpatient bills never earn. Pharmacy retail is not built yet.

## Spending
- Payment method Patient Points. 1 point pays 1 unit of money. Points that pay a bill are rounded up to a whole number.
- Today Patient Points is a single payment method on OPD billing. It is not a part of Multiple Payment Methods yet.
- Multiple Payment Methods never includes a credit method. Patient Points is non-credit, so the rule is not touched.
- The patient needs enough points. There is no minimum, maximum or share limit.
- Points never expire and are not transferred.
- SMS code (key `Loyalty Points - SMS code before redeem`, default off): the cashier sends a code to the mobile number of the patient and enters it before settle. No mobile number: no redeem. The code works for 5 minutes and once. A wrong code counts as a try. Too many wrong tries close the code, and several closed codes lock the patient for a time. Numbers are config keys, see application-options.md.

## Ledger
- Every movement is a row: earn, earn cancel, earn return, redeem, redeem cancel, redeem return, adjustment (manual correction).
- The balance is the sum of the rows of the patient. It is never stored.

## Cancel, return and refund
- Cancel (whole bill only) takes back the points the bill earned. If the balance is too low, the cancel is refused with a message.
- A return or refund takes back earned points in proportion to the value returned, rounded down. If the balance is too low, it is refused.
- A bill paid with points: when the cancel or refund method is Patient Points, the points go back to the patient. Another method returns no points.

## Manual correction
- Screen: Membership Administration, Loyalty Point Correction. Privilege `LoyaltyPointsCorrect`. Without it the menu item is hidden and the save is refused.
- The user selects a patient, chooses add or remove, enters the points and a reason. The screen shows the current balance.
- The reason is required. There is no upper limit and no second approver.
- A removal larger than the balance is refused. The balance never goes below zero.
- A correction is one new ledger row of type adjustment (Manual correction), with the reason as comment. Existing rows never change.
- A correction is refused when the patient was merged into another patient after it was selected. Select the patient again.
- Two corrections of one patient run one after the other, so they cannot take the balance below zero.

## Ledger and balance report
- Report: Membership Analytics, Loyalty Points Ledger (also in the Favorites tab). Privilege `LoyaltyPointsReport`.
- Filters: date-time range, optional patient, optional entry type.
- The report shows the ledger rows newest first, up to 5000 rows. The total at the bottom is the sum of the points of the rows shown.

## Patient merge
- A merge moves the points rows of the merged-away patient to the kept patient. The rows are recorded as affected records of the merge.
- An unmerge moves the same rows back. Rows that the kept patient earned after the merge stay with the kept patient.
- An unmerge is refused when the kept patient would be left with less than zero points (the kept patient used some moved points). Nothing changes. Add the points back with a manual correction, then unmerge again.
- An unmerge is refused when it would leave either patient with less than zero points, for example when a bill of the merged-away patient was cancelled or returned after the merge. The patients then stay merged.
- An unmerge is also refused when a later merge moved some of the recorded points rows. Unmerge the later merge first.
- An unmerge locks both patients first (lower id first), then reads the balances.
- When a merge commits while a bill earns points, the earn row goes to the kept patient of the merge, not to the merged-away patient. The kept patient's membership scheme sets the rate when it has one.
- A cancel or a return takes back earned points from the patient that holds the earn row of the bill. After a merge and an unmerge this can be another patient than the bill patient.
- Each cancel, return and give-back row points to the row it reverses (column `reversedEntry`): an earn cancel or earn return to the earn row of the bill, a redeem cancel or return to the redeem row, a give-back after a failed save to the debit row.
- An unmerge moves each recorded row together with the rows on the kept patient that reverse it. The balance check counts these rows too. So a bill earned by the merged-away patient and cancelled after the merge goes back with its cancel row, and the kept patient is not changed by that bill.
- When the database stops an earn, a take-back or a give-back because of a deadlock or lock wait, the step runs once more in a new transaction, after the bill save has returned (also the give-back after a failed save). A second failure shows "the points need a check". The next bills of a batch still earn.
- A cancel or a return gives back spent points to the patient that holds the redeem row of the paid bill.
- Patient deposit: a merge adds the deposit balance of the merged-away patient to the kept patient. With the setting "Patient Deposits are Department Specific" on, it goes to the kept patient's row of the same department; the row is created when none exists. With the setting off, it goes to the kept patient's first deposit row. A row with no balance does not move.
- Each deposit move writes a history row on both deposit rows (type Patient Deposit Transfer, no bill) and one affected record of the merge.
- An unmerge moves each recorded amount back, with a history row on both rows. It is refused, with no change, when a kept patient's row holds less than the moved amount. Add the deposit back, then unmerge again.
- An unmerge is also refused, with no change, when the kept patient was merged away later (unmerge the later merge first) or a recorded history row is missing.

## Privileges
- `LoyaltyRatesManage`: set earning rates.
- `LoyaltyPointsCorrect`: manual correction.
- `LoyaltyPointsReport`: ledger and balance report.
- Assign them in the privilege screen (Membership group).
