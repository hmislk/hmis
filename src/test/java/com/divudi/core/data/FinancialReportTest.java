package com.divudi.core.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The cash, card and other non-credit totals count each bill type one time and
 * add the signed stored values.
 */
class FinancialReportTest {

    private static final BillTypeAtomic[] TYPES_ONCE_IN_BOTH_LISTS = {
        BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_CHANNELING_SERVICE_FOR_AGENCIES,
        BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_INWARD_SERVICE};

    private final AtomicBillTypeTotals totals = new AtomicBillTypeTotals();
    private final FinancialReport report = new FinancialReport(totals);

    private void cash(BillTypeAtomic type, double value) {
        totals.addOrUpdateAtomicRecord(type, PaymentMethod.Cash, value);
    }

    @Test
    void aStaffPayoutCountsOneTime() {
        for (BillTypeAtomic type : TYPES_ONCE_IN_BOTH_LISTS) {
            AtomicBillTypeTotals one = new AtomicBillTypeTotals();
            one.addOrUpdateAtomicRecord(type, PaymentMethod.Cash, -500);
            FinancialReport r = new FinancialReport(one);

            assertEquals(0, r.getCollectedCash(), type.name());
            assertEquals(-500, r.getRefundedCash(), type.name());
            assertEquals(-500, r.getNetCashTotal(), type.name());
        }
    }

    @Test
    void anInwardPayoutAndItsCancellationGiveNoChange() {
        cash(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_INWARD_SERVICE, -500);
        cash(BillTypeAtomic.INWARD_SERVICE_BILL_CANCELLATION, 500);

        assertEquals(0, report.getNetCashTotal());
    }

    @Test
    void aChannelPayoutAndItsCancellationGiveNoChange() {
        cash(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_CHANNELING_SERVICE, -500);
        cash(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_CHANNELING_SERVICE_RETURN, 500);

        assertEquals(0, report.getNetCashTotal());
    }

    @Test
    void anOpdPayoutAndItsCancellationGiveNoChange() {
        cash(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_OPD_SERVICES, -500);
        cash(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_OPD_SERVICES_RETURN, 500);

        assertEquals(0, report.getNetCashTotal());
    }

    @Test
    void aCancellationAloneAddsTheCash() {
        cash(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_CHANNELING_SERVICE_RETURN, 500);

        assertEquals(500, report.getNetCashTotal());
    }

    @Test
    void aPayDoctorPayoutCountsAsBefore() {
        cash(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_CHANNELING_SERVICE, -500);

        assertEquals(-500, report.getNetCashTotal());
    }

    @Test
    void aSaleAndARefund() {
        cash(BillTypeAtomic.OPD_BATCH_BILL_WITH_PAYMENT, 1000);
        cash(BillTypeAtomic.OPD_BILL_REFUND, -200);

        assertEquals(1000, report.getCollectedCash());
        assertEquals(-200, report.getRefundedCash());
        assertEquals(800, report.getNetCashTotal());
    }

    @Test
    void aPettyCashIssueIsMoneyOutForBothStoredSigns() {
        for (double stored : new double[]{500, -500}) {
            AtomicBillTypeTotals one = new AtomicBillTypeTotals();
            one.addOrUpdateAtomicRecord(BillTypeAtomic.PETTY_CASH_ISSUE, PaymentMethod.Cash, stored);

            assertEquals(-500, new FinancialReport(one).getNetCashTotal(), "stored " + stored);
        }
    }

    @Test
    void aPettyCashIssueAndItsCancellationGiveNoChange() {
        for (double issue : new double[]{500, -500}) {
            for (double cancellation : new double[]{500, -500}) {
                AtomicBillTypeTotals one = new AtomicBillTypeTotals();
                one.addOrUpdateAtomicRecord(BillTypeAtomic.PETTY_CASH_ISSUE, PaymentMethod.Cash, issue);
                one.addOrUpdateAtomicRecord(BillTypeAtomic.PETTY_CASH_BILL_CANCELLATION, PaymentMethod.Cash, cancellation);

                assertEquals(0, new FinancialReport(one).getNetCashTotal(), issue + " and " + cancellation);
            }
        }
    }

    @Test
    void cardAndOtherNonCreditCountOneTime() {
        BillTypeAtomic reversal = BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_CHANNELING_SERVICE_RETURN;
        totals.addOrUpdateAtomicRecord(reversal, PaymentMethod.Card, 500);
        totals.addOrUpdateAtomicRecord(reversal, PaymentMethod.Cheque, 300);
        totals.addOrUpdateAtomicRecord(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_INWARD_SERVICE,
                PaymentMethod.Slip, -100);

        assertEquals(500, report.getNetCreditCardTotal());
        assertEquals(200, report.getNetOtherNonCreditTotal());
    }

    private static final BillTypeAtomic[][] PAIRS_NOT_IN_NET_TOTAL = {
        {BillTypeAtomic.PHARMACY_GRN, BillTypeAtomic.PHARMACY_GRN_CANCELLED},
        {BillTypeAtomic.PHARMACY_GRN, BillTypeAtomic.PHARMACY_GRN_REFUND},
        {BillTypeAtomic.PHARMACY_GRN, BillTypeAtomic.PHARMACY_GRN_RETURN},
        {BillTypeAtomic.PHARMACY_GRN_RETURN, BillTypeAtomic.PHARMACY_GRN_RETURN_CANCELLATION},
        {BillTypeAtomic.PHARMACY_DIRECT_PURCHASE, BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_CANCELLED},
        {BillTypeAtomic.PHARMACY_DIRECT_PURCHASE, BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND},
        {BillTypeAtomic.CC_AGENT_PAYMENT, BillTypeAtomic.CC_AGENT_PAYMENT_CANCELLATION},
        {BillTypeAtomic.CC_PAYMENT_MADE_BILL, BillTypeAtomic.CC_PAYMENT_MADE_CANCELLATION_BILL},
        {BillTypeAtomic.INWARD_SERVICE_PROFESSIONAL_PAYMENT_BILL, null}};

    private static final PaymentMethod[] CASH_CARD_AND_OTHER = {
        PaymentMethod.Cash, PaymentMethod.Card, PaymentMethod.Cheque};

    private static double net(PaymentMethod method, BillTypeAtomic type, double value,
            BillTypeAtomic secondType, double secondValue) {
        AtomicBillTypeTotals one = new AtomicBillTypeTotals();
        one.addOrUpdateAtomicRecord(type, method, value);
        if (secondType != null) {
            one.addOrUpdateAtomicRecord(secondType, method, secondValue);
        }
        FinancialReport r = new FinancialReport(one);
        return r.getNetCashTotal() + r.getNetCreditCardTotal() + r.getNetOtherNonCreditTotal();
    }

    @Test
    void anUncountedPaymentAndItsReversalGiveNoChange() {
        for (PaymentMethod method : CASH_CARD_AND_OTHER) {
            for (BillTypeAtomic[] pair : PAIRS_NOT_IN_NET_TOTAL) {
                String label = method + " " + pair[0] + " " + pair[1];
                assertEquals(0, net(method, pair[0], -500, pair[1], 500), label);
                if (pair[1] != null) {
                    assertEquals(0, net(method, pair[1], 500, null, 0), label);
                }
            }
        }
    }

    private static final BillTypeAtomic[][] PAIRS_PAID_OUT = {
        {BillTypeAtomic.SUPPLIER_PAYMENT, BillTypeAtomic.SUPPLIER_PAYMENT_CANCELLED},
        {BillTypeAtomic.SUPPLIER_PAYMENT, BillTypeAtomic.SUPPLIER_PAYMENT_RETURNED},
        {BillTypeAtomic.OPERATIONAL_EXPENSES, BillTypeAtomic.OPERATIONAL_EXPENSES_CANCELLED}};

    @Test
    void aCashSupplierPaymentOrExpenseIsTakenOffOneTimeForBothStoredSigns() {
        for (BillTypeAtomic[] pair : PAIRS_PAID_OUT) {
            for (double stored : new double[]{1000, -1000}) {
                assertEquals(-1000, net(PaymentMethod.Cash, pair[0], stored, null, 0), pair[0] + " " + stored);
            }
        }
    }

    @Test
    void aCashSupplierPaymentOrExpenseAndItsReversalGiveNoChange() {
        for (BillTypeAtomic[] pair : PAIRS_PAID_OUT) {
            for (double payment : new double[]{1000, -1000}) {
                for (double reversal : new double[]{1000, -1000}) {
                    String label = pair[1] + " " + payment + " " + reversal;
                    assertEquals(0, net(PaymentMethod.Cash, pair[0], payment, pair[1], reversal), label);
                    assertEquals(1000, net(PaymentMethod.Cash, pair[1], reversal, null, 0), label);
                }
            }
        }
    }

    @Test
    void byCardChequeOrSlipTheyChangeNoTotal() {
        BillTypeAtomic[] types = {
            BillTypeAtomic.SUPPLIER_PAYMENT,
            BillTypeAtomic.SUPPLIER_PAYMENT_CANCELLED,
            BillTypeAtomic.SUPPLIER_PAYMENT_RETURNED,
            BillTypeAtomic.OPERATIONAL_EXPENSES,
            BillTypeAtomic.OPERATIONAL_EXPENSES_CANCELLED};

        for (PaymentMethod method : new PaymentMethod[]{PaymentMethod.Card, PaymentMethod.Cheque, PaymentMethod.Slip}) {
            for (BillTypeAtomic type : types) {
                for (double stored : new double[]{1000, -1000}) {
                    AtomicBillTypeTotals one = new AtomicBillTypeTotals();
                    one.addOrUpdateAtomicRecord(type, method, stored);
                    FinancialReport r = new FinancialReport(one);
                    String label = method + " " + type + " " + stored;

                    assertEquals(0, r.getCollectedCreditCard(), label);
                    assertEquals(0, r.getRefundedCreditCard(), label);
                    assertEquals(0, r.getNetCreditCardTotal(), label);
                    assertEquals(0, r.getCollectedOtherNonCredit(), label);
                    assertEquals(0, r.getRefundedOtherNonCredit(), label);
                    assertEquals(0, r.getNetOtherNonCreditTotal(), label);
                    assertEquals(0, r.getNetCashTotal(), label);
                    assertEquals(0, r.getTotal(), label);
                }
            }
        }
    }

    @Test
    void aSupplierPaymentIsUnderRefunded() {
        cash(BillTypeAtomic.OPD_BATCH_BILL_WITH_PAYMENT, 5000);
        cash(BillTypeAtomic.SUPPLIER_PAYMENT, -1000);

        assertEquals(5000, report.getCollectedCash());
        assertEquals(-1000, report.getRefundedCash());
        assertEquals(4000, report.getNetCashTotal());
        assertEquals(4000, report.getTotal());
    }

    @Test
    void aCardPayoutCountsOneTimeAndItsReturnGivesNoChange() {
        BillTypeAtomic payout = BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_OPD_SERVICES;
        BillTypeAtomic reversal = BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_OPD_SERVICES_RETURN;

        assertEquals(-500, net(PaymentMethod.Card, payout, -500, null, 0));
        assertEquals(0, net(PaymentMethod.Card, payout, -500, reversal, 500));
    }

    @Test
    void aCardPettyCashIssueIsMoneyOut() {
        assertEquals(-500, net(PaymentMethod.Card, BillTypeAtomic.PETTY_CASH_ISSUE, 500, null, 0));
    }

    @Test
    void aPaymentAndItsReversalAreBothCountedOrBothNot() {
        List<List<BillTypeAtomic>> listsByMethod = Arrays.asList(
                report.getBillTypesForNetCashTotal(),
                report.getBillTypesForNetCreditCardTotal(),
                report.getBillTypesForNetDebitCardTotal());
        String[] suffixes = {"_CANCELLED", "_CANCELLATION", "_REFUND", "_RETURN", "_RETURNED", "_CANCELLATION_BILL"};

        for (BillTypeAtomic reversal : BillTypeAtomic.values()) {
            for (String suffix : suffixes) {
                if (!reversal.name().endsWith(suffix)) {
                    continue;
                }
                String stem = reversal.name().substring(0, reversal.name().length() - suffix.length());
                for (BillTypeAtomic original : BillTypeAtomic.values()) {
                    boolean same = original.name().equals(stem) || original.name().equals(stem + "_BILL");
                    boolean money = original.getBillFinanceType() == BillFinanceType.CASH_IN
                            || original.getBillFinanceType() == BillFinanceType.CASH_OUT;
                    if (!same || !money) {
                        continue;
                    }
                    for (List<BillTypeAtomic> counted : listsByMethod) {
                        assertEquals(counted.contains(original), counted.contains(reversal),
                                original + " and " + reversal);
                    }
                }
            }
        }
    }

    @Test
    void aFloatOrBankReversalIsNotInTheNetTotals() {
        for (PaymentMethod method : CASH_CARD_AND_OTHER) {
            for (BillTypeAtomic type : BillTypeAtomic.values()) {
                BillFinanceType finance = type.getBillFinanceType();
                boolean floatOrBank = finance != null
                        && (finance.name().startsWith("FLOAT_") || finance.name().startsWith("BANK_"));
                if (!floatOrBank || type.getBillCategory() != BillCategory.CANCELLATION) {
                    continue;
                }
                for (double stored : new double[]{500, -500}) {
                    AtomicBillTypeTotals one = new AtomicBillTypeTotals();
                    one.addOrUpdateAtomicRecord(type, method, stored);
                    FinancialReport r = new FinancialReport(one);
                    String label = method + " " + type + " " + stored;

                    assertEquals(0, r.getNetCashTotal(), label);
                    assertEquals(0, r.getNetCreditCardTotal(), label);
                    assertEquals(0, r.getNetOtherNonCreditTotal(), label);
                    assertEquals(r.getShiftStartFunds() + r.getFloatReceived() + r.getFloatHandover(),
                            r.getTotal(), label);
                }
            }
        }
    }

    @Test
    void aCancelledFundTransferIsInTheTotalOneTime() {
        for (PaymentMethod method : CASH_CARD_AND_OTHER) {
            for (BillTypeAtomic type : new BillTypeAtomic[]{
                BillTypeAtomic.FUND_TRANSFER_BILL_CANCELLED, BillTypeAtomic.FUND_TRANSFER_BILL_DECLINED}) {
                AtomicBillTypeTotals one = new AtomicBillTypeTotals();
                one.addOrUpdateAtomicRecord(type, method, 500);

                assertEquals(500, new FinancialReport(one).getTotal(), method + " " + type);
            }
        }
    }

    @Test
    void noTypeIsInMoreThanOneRowOfTheTotal() {
        for (PaymentMethod method : CASH_CARD_AND_OTHER) {
            for (BillTypeAtomic type : BillTypeAtomic.values()) {
                AtomicBillTypeTotals one = new AtomicBillTypeTotals();
                one.addOrUpdateAtomicRecord(type, method, 1);
                FinancialReport r = new FinancialReport(one);
                double[] rows = {
                    r.getNetCashTotal(), r.getNetCreditTotal(), r.getNetCreditCardTotal(),
                    r.getNetOtherNonCreditTotal(), r.getNetVoucherTotal(), r.getShiftStartFunds(),
                    r.getFloatReceived(), r.getFloatHandover(), r.getShiftEndFunds(),
                    r.getBankWithdrawals(), r.getBankDeposits()};
                long counting = Arrays.stream(rows).filter(value -> value != 0).count();

                assertTrue(counting <= 1, method + " " + type);
            }
        }
    }

    private static double total(PaymentMethod method, Object... typesAndValues) {
        AtomicBillTypeTotals one = new AtomicBillTypeTotals();
        for (int i = 0; i < typesAndValues.length; i += 2) {
            one.addOrUpdateAtomicRecord((BillTypeAtomic) typesAndValues[i], method, (Integer) typesAndValues[i + 1]);
        }
        return new FinancialReport(one).getTotal();
    }

    @Test
    void totalAddsTheSignedFloatAndBankRows() {
        Object[][] typesWithStoredSign = {
            {BillTypeAtomic.FUND_SHIFT_START_BILL, 500},
            {BillTypeAtomic.FUND_TRANSFER_BILL, -500},
            {BillTypeAtomic.FUND_TRANSFER_BILL_CANCELLED, 500},
            {BillTypeAtomic.FUND_TRANSFER_BILL_DECLINED, 500},
            {BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL, 500},
            {BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL, -500},
            {BillTypeAtomic.FUND_SHIFT_SHORTAGE_BILL, -500},
            {BillTypeAtomic.FUND_SHIFT_SHORTAGE_BILL_CANCELLED, 500},
            {BillTypeAtomic.FUND_SHIFT_SHORTAGE_SETTLEMENT_BILL, 500},
            {BillTypeAtomic.FUND_DEPOSIT_BILL, -500},
            {BillTypeAtomic.FUND_WITHDRAWAL_BILL, 500}};

        for (PaymentMethod method : CASH_CARD_AND_OTHER) {
            for (Object[] row : typesWithStoredSign) {
                assertEquals((double) (Integer) row[1], total(method, row), method + " " + row[0] + " " + row[1]);
            }
        }
    }

    @Test
    void theShiftEndRowIsTakenOff() {
        for (PaymentMethod method : CASH_CARD_AND_OTHER) {
            assertEquals(-500, total(method, BillTypeAtomic.FUND_SHIFT_END_BILL, 500), method.name());
        }
    }

    @Test
    void aFloatEntryAndItsReversalLeaveTotalUnchanged() {
        for (PaymentMethod method : CASH_CARD_AND_OTHER) {
            assertEquals(0, total(method, BillTypeAtomic.FUND_TRANSFER_BILL, -500,
                    BillTypeAtomic.FUND_TRANSFER_BILL_CANCELLED, 500), method.name());
            assertEquals(0, total(method, BillTypeAtomic.FUND_TRANSFER_BILL, -500,
                    BillTypeAtomic.FUND_TRANSFER_BILL_DECLINED, 500), method.name());
            assertEquals(0, total(method, BillTypeAtomic.FUND_SHIFT_SHORTAGE_BILL, -500,
                    BillTypeAtomic.FUND_SHIFT_SHORTAGE_BILL_CANCELLED, 500), method.name());
            assertEquals(0, total(method, BillTypeAtomic.FUND_SHIFT_SHORTAGE_BILL, -500,
                    BillTypeAtomic.FUND_SHIFT_SHORTAGE_SETTLEMENT_BILL, 500), method.name());
        }
    }

    @Test
    void aSaleAndATransferOut() {
        for (PaymentMethod method : CASH_CARD_AND_OTHER) {
            assertEquals(700, total(method, BillTypeAtomic.OPD_BATCH_BILL_WITH_PAYMENT, 1000,
                    BillTypeAtomic.FUND_TRANSFER_BILL, -300), method.name());
        }
    }

    @Test
    void theCollectedAndRefundedListsHaveNoCommonType() {
        assertNoCommonType(report.getBillTypesForCollectedCash(), report.getBillTypesForRefundedCash());
        assertNoCommonType(report.getBillTypesForCollectedCreditCard(), report.getBillTypesForRefundedCreditCard());
        assertNoCommonType(report.getBillTypesForCollectedDebitCard(), report.getBillTypesForRefundedDebitCard());
    }

    private static void assertNoCommonType(List<BillTypeAtomic> collected, List<BillTypeAtomic> refunded) {
        assertTrue(Collections.disjoint(collected, refunded));
    }
}
