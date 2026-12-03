# Multiple Payment Methods: credit and non-credit never combine

**Business rule (lead developer, 2026-11-09):** a bill paid with **Multiple Payment Methods** may only combine **non-credit** methods. Credit methods are never one of the parts.

| Allowed inside Multiple Payment Methods | Never inside Multiple Payment Methods |
|---|---|
| Cash, Card, Cheque, Slip, e-Wallet, Patient Deposit, Patient Points, Online Settlement, Agent, IOU, Voucher, **Staff Welfare** | **Staff Credit** (`PaymentMethod.Staff`), **Credit** (`PaymentMethod.Credit`) |

The split follows `PaymentMethod.getPaymentType()`: `PaymentType.CREDIT` methods are excluded, `PaymentType.NON_CREDIT` methods are allowed. Staff Welfare is non-credit, so it is allowed; Staff Credit is credit, so it is not.

## Refunds and cancellations (OPD)
- An OPD cancellation or refund defaults to the method or methods the bill was paid with. For a Multiple Payment Methods bill, each paid method is prefilled with its paid share. A bill in a batch gets its share of each method.
- The cashier may change the method, or the lines of a Multiple Payment Methods refund. Other combinations are allowed.
- The rules above still hold. The lines add up to the refund amount, and no line is a credit method.

## Refunds and cancellations (Channelling)
- A channelling cancel or refund (Channelling > Manage Booking by date) defaults to the method or methods the booking was paid with. For a booking paid by Multiple Payment Methods, each paid method is prefilled with its paid share. A cancel returns the full paid amounts. A refund splits the refund amount by the same shares.
- The cashier may change the method, or the lines. The lines add up to the cancel or refund amount (a difference of up to 1.00 is accepted, `MultiplePaymentSplitService.REFUND_TOLERANCE`), and no line is a credit method.
- Channelling uses a narrower list than the general policy: Cash, Card, Cheque, Slip and e-Wallet (each only when its "is available for Channeling" option is on), plus Agent on an Agent booking. Patient Deposit and Staff Welfare are not offered, because the channel cancel and refund code does not give those balances back.
- Online bookings keep their own rule. A cancel stays whole-booking only; a part amount is a refund.

## For developers
- Keep the existing validation in `PaymentService` ("Credit payments are not allowed inside Multiple Payment Methods."), which rejects any `CREDIT`-type component. Do not add a Staff Credit or Credit case to a multi-payment loop, and do not relax that validation for one module.
- A bill that is partly on credit is not a multi-payment bill. Settle it fully on the credit method, or fully with non-credit methods.
- A request to combine them ("allow Staff in multi-payment") is a policy change for the lead developer, not a bug fix.

Background: #25350 (#25339) proposed Staff Credit inside Multiple Payment Methods for package bills; the lead developer declined it. The part of that PR that shipped is the Staff Credit reversal on cancellation in `PaymentService`.


## From CLAUDE.md (moved detail)

Multiple Payment Methods never includes a credit method (Staff Credit, Credit); non-credit methods such as Staff Welfare are fine.
