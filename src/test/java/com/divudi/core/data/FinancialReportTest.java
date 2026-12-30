package com.divudi.core.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
        totals.addOrUpdateAtomicRecord(BillTypeAtomic.SUPPLIER_PAYMENT_CANCELLED, PaymentMethod.Card, 500);
        totals.addOrUpdateAtomicRecord(BillTypeAtomic.SUPPLIER_PAYMENT_CANCELLED, PaymentMethod.Cheque, 300);
        totals.addOrUpdateAtomicRecord(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_INWARD_SERVICE,
                PaymentMethod.Slip, -100);

        assertEquals(500, report.getNetCreditCardTotal());
        assertEquals(200, report.getNetOtherNonCreditTotal());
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
