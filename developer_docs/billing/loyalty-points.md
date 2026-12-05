# Loyalty points

Business rules for loyalty points (issue #25848). Config key: `Loyalty Points - Enabled` (default off).

## Earning
- The patient needs a membership scheme. The membership is the card; there is no other card.
- Set the rate for each membership scheme and bill type: Membership Administration, Loyalty Point Rates (privilege `LoyaltyRatesManage`).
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
- Every movement is a row: earn, earn cancel, earn return, redeem, redeem cancel, redeem return.
- The balance is the sum of the rows of the patient. It is never stored.

## Cancel, return and refund
- Cancel (whole bill only) takes back the points the bill earned. If the balance is too low, the cancel is refused with a message.
- A return or refund takes back earned points in proportion to the value returned, rounded down. If the balance is too low, it is refused.
- A bill paid with points: when the cancel or refund method is Patient Points, the points go back to the patient. Another method returns no points.
