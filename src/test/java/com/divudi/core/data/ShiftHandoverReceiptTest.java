package com.divudi.core.data;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.cashTransaction.Denomination;
import com.divudi.core.entity.cashTransaction.DenominationTransaction;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import org.junit.jupiter.api.Test;

class ShiftHandoverReceiptTest {

    private static final Date SHIFT_START = new Date(1_000_000L);
    private static final Date IN_SHIFT = new Date(2_000_000L);
    private static final Date BEFORE_SHIFT = new Date(500_000L);

    private ReportTemplateRow cashRow(BillTypeAtomic billType, double value, Date billedAt) {
        Bill bill = new Bill();
        bill.setBillTypeAtomic(billType);
        bill.setCreatedAt(billedAt);
        Payment payment = new Payment();
        payment.setBill(bill);
        payment.setPaymentMethod(PaymentMethod.Cash);
        payment.setPaidValue(value);
        ReportTemplateRow row = new ReportTemplateRow();
        row.setPayment(payment);
        return row;
    }

    private ShiftHandoverReceipt sampleReceipt() {
        ReportTemplateRowBundle child = new ReportTemplateRowBundle();
        child.setReportTemplateRows(new ArrayList<>(Arrays.asList(
                cashRow(BillTypeAtomic.OPD_BATCH_BILL_WITH_PAYMENT, 300, BEFORE_SHIFT),
                cashRow(BillTypeAtomic.OPD_BATCH_BILL_WITH_PAYMENT, 1000, IN_SHIFT),
                cashRow(BillTypeAtomic.OPD_BILL_REFUND, -100, IN_SHIFT),
                cashRow(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_OPD_SERVICES, -250, IN_SHIFT)
        )));
        ReportTemplateRowBundle bundle = new ReportTemplateRowBundle();
        bundle.setBundles(new ArrayList<>(Collections.singletonList(child)));
        bundle.setCashHandoverValue(950);
        Bill startBill = new Bill();
        startBill.setCreatedAt(SHIFT_START);
        return ShiftHandoverReceipt.fromBundle(bundle, startBill);
    }

    @Test
    void splitsCashIntoReceiptLinesThatAddUpToTheSystemBalance() {
        ShiftHandoverReceipt receipt = sampleReceipt();

        assertEquals(300, receipt.getBroughtForward(), 0.001);
        assertEquals(1000, receipt.getCashReceipts(), 0.001);
        assertEquals(100, receipt.getRefunds(), 0.001);
        assertEquals(250, receipt.getDoctorPayments(), 0.001);
        assertEquals(receipt.getSystemCashBalance(),
                receipt.getTotalCashReceived() - receipt.getTotalCashPayments(), 0.001);
    }

    @Test
    void reportsShortExcessAndBalanced() {
        ShiftHandoverReceipt receipt = sampleReceipt();
        assertEquals("Not Entered", receipt.getDifferenceStatus());

        receipt.setActualCash(900.0);
        assertEquals("Short", receipt.getDifferenceStatus());
        assertEquals(50, receipt.getDifferenceAmount(), 0.001);

        receipt.setActualCash(975.0);
        assertEquals("Excess", receipt.getDifferenceStatus());
        assertEquals(25, receipt.getDifferenceAmount(), 0.001);

        receipt.setActualCash(950.001);
        assertEquals("Balanced", receipt.getDifferenceStatus());
    }

    @Test
    void showsCashFromOtherCashiersAndReturnedDoctorPaymentsOnTheirOwnLines() {
        WebUser cashier = new WebUser();
        cashier.setId(1L);
        WebUser otherCashier = new WebUser();
        otherCashier.setId(2L);
        ReportTemplateRow handedOver = cashRow(BillTypeAtomic.OPD_BATCH_BILL_WITH_PAYMENT, 400, IN_SHIFT);
        handedOver.getPayment().setCreater(otherCashier);
        ReportTemplateRowBundle child = new ReportTemplateRowBundle();
        child.setReportTemplateRows(new ArrayList<>(Arrays.asList(
                handedOver,
                cashRow(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_OPD_SERVICES, -250, IN_SHIFT),
                cashRow(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_OPD_SERVICES_RETURN, 50, IN_SHIFT)
        )));
        ReportTemplateRowBundle bundle = new ReportTemplateRowBundle();
        bundle.setBundles(new ArrayList<>(Collections.singletonList(child)));
        bundle.setCashHandoverValue(200);
        Bill startBill = new Bill();
        startBill.setCreatedAt(SHIFT_START);
        startBill.setCreater(cashier);

        ShiftHandoverReceipt receipt = ShiftHandoverReceipt.fromBundle(bundle, startBill);

        assertEquals(0, receipt.getBroughtForward(), 0.001);
        assertEquals(400, receipt.getReceivedFromOthers(), 0.001);
        assertEquals(250, receipt.getDoctorPayments(), 0.001);
        assertEquals(50, receipt.getDoctorPaymentReturns(), 0.001);
        assertEquals(receipt.getSystemCashBalance(),
                receipt.getTotalCashReceived() - receipt.getTotalCashPayments(), 0.001);
    }

    @Test
    void rejectsLeavingMoreCashThanIsInHand() {
        ShiftHandoverReceipt receipt = sampleReceipt();
        receipt.setActualCash(900.0);
        assertFalse(receipt.isCarriedForwardMoreThanCashInHand());
        receipt.setCashCarriedForward(900.0);
        assertFalse(receipt.isCarriedForwardMoreThanCashInHand());
        receipt.setCashCarriedForward(901.0);
        assertTrue(receipt.isCarriedForwardMoreThanCashInHand());
    }

    @Test
    void recalculatingReplacesStaleDenominationValuesAndKeepsABlankCountAsNotEntered() {
        Denomination note = new Denomination();
        note.setDenominationValue(100.0);
        DenominationTransaction count = new DenominationTransaction();
        count.setDenomination(note);
        count.setPaymentMethod(PaymentMethod.Cash);
        count.setDenominationQty(5L);
        count.setDenominationValue(1000.0);
        ReportTemplateRowBundle bundle = new ReportTemplateRowBundle();
        bundle.setDenominationTransactions(new ArrayList<>(Collections.singletonList(count)));
        bundle.setShiftHandoverReceipt(sampleReceipt());

        bundle.calculateTotalHandoverByDenominationQuantities();
        assertEquals(500.0, bundle.getShiftHandoverReceipt().getActualCash(), 0.001);

        count.setDenominationQty(null);
        bundle.calculateTotalHandoverByDenominationQuantities();
        assertNull(bundle.getShiftHandoverReceipt().getActualCash());
        assertEquals("Not Entered", bundle.getShiftHandoverReceipt().getDifferenceStatus());
    }

    @Test
    void sumsOnlyTheCashTheCashierTyped() {
        DenominationTransaction cash = new DenominationTransaction();
        cash.setPaymentMethod(PaymentMethod.Cash);
        cash.setDenominationValue(500.0);
        DenominationTransaction card = new DenominationTransaction();
        card.setPaymentMethod(PaymentMethod.Card);
        card.setDenominationValue(200.0);

        assertEquals(500.0, ShiftHandoverReceipt.sumEnteredCash(Arrays.asList(cash, card)), 0.001);
        assertNull(ShiftHandoverReceipt.sumEnteredCash(Collections.singletonList(new DenominationTransaction())));
    }

    @Test
    void keepsTheSameFiguresWhenSavedAndReadBack() {
        ShiftHandoverReceipt receipt = sampleReceipt();
        receipt.setActualCash(900.0);
        receipt.setCashCarriedForward(300.0);

        ShiftHandoverReceipt reread = ShiftHandoverReceipt.fromJson(receipt.toJson());

        assertEquals("Short", reread.getDifferenceStatus());
        assertEquals(950, reread.getSystemCashBalance(), 0.001);
        assertEquals(600, reread.getNetCashInHand(), 0.001);
        assertNull(ShiftHandoverReceipt.fromJson(null));
        assertNull(ShiftHandoverReceipt.fromJson("[{\"label\":\"Cash\"}]"));
    }
}
