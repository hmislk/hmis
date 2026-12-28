package com.divudi.service;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.entity.Payment;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the split of Multiple Payment Methods bills by payment rows (#26211).
 */
class MultiplePaymentSplitServiceTest {

    private static final double EPS = 0.0001;

    private static Map<PaymentMethod, Double> paid(double cash, double card) {
        Map<PaymentMethod, Double> m = new EnumMap<>(PaymentMethod.class);
        m.put(PaymentMethod.Cash, cash);
        m.put(PaymentMethod.Card, card);
        return m;
    }

    @Test
    void splitValueUsesShareOfEachPayment() {
        Map<PaymentMethod, Double> r = MultiplePaymentSplitService.splitValue(1000, paid(400, 600));
        assertEquals(400, r.get(PaymentMethod.Cash), EPS);
        assertEquals(600, r.get(PaymentMethod.Card), EPS);
    }

    @Test
    void splitValuePartsAddUpToTheValue() {
        Map<PaymentMethod, Double> r = MultiplePaymentSplitService.splitValue(333.33, paid(1, 2));
        assertEquals(333.33, r.get(PaymentMethod.Cash) + r.get(PaymentMethod.Card), EPS);
    }

    @Test
    void splitValueKeepsNegativeSign() {
        Map<PaymentMethod, Double> r = MultiplePaymentSplitService.splitValue(-1000, paid(400, 600));
        assertEquals(-400, r.get(PaymentMethod.Cash), EPS);
        assertEquals(-600, r.get(PaymentMethod.Card), EPS);
    }

    @Test
    void negativePaymentsOfCancellationGiveSamePositiveShare() {
        Map<PaymentMethod, Double> r = MultiplePaymentSplitService.splitValue(-2900, paid(-1500, -1400));
        assertEquals(-1500, r.get(PaymentMethod.Cash), EPS);
        assertEquals(-1400, r.get(PaymentMethod.Card), EPS);
    }

    @Test
    void splitValueWithNoPaymentsIsEmpty() {
        assertTrue(MultiplePaymentSplitService.splitValue(100, null).isEmpty());
        assertTrue(MultiplePaymentSplitService.splitValue(100, new EnumMap<>(PaymentMethod.class)).isEmpty());
        assertTrue(MultiplePaymentSplitService.splitValue(100, paid(0, 0)).isEmpty());
    }

    @Test
    void billsOfOneBatchShareTheSameRatio() {
        Map<Long, Map<PaymentMethod, Double>> byBatch = new HashMap<>();
        byBatch.put(10L, paid(1500, 1400));
        Map<Long, Map<PaymentMethod, Double>> r = MultiplePaymentSplitService.splitBills(Arrays.asList(
                new MultiplePaymentSplitService.BillValue(1L, 1000, 10L, null),
                new MultiplePaymentSplitService.BillValue(2L, 1900, 10L, null)), byBatch);
        double ratio1 = r.get(1L).get(PaymentMethod.Cash) / 1000;
        double ratio2 = r.get(2L).get(PaymentMethod.Cash) / 1900;
        assertEquals(ratio1, ratio2, EPS);
        Map<PaymentMethod, Double> totals = MultiplePaymentSplitService.totalByMethod(r);
        assertEquals(1500, totals.get(PaymentMethod.Cash), EPS);
        assertEquals(1400, totals.get(PaymentMethod.Card), EPS);
    }

    @Test
    void cancelledBillUsesForwardBatchFirst() {
        Map<Long, Map<PaymentMethod, Double>> byBatch = new HashMap<>();
        byBatch.put(10L, paid(1500, 1400));
        byBatch.put(20L, paid(-2900, 0));
        Map<Long, Map<PaymentMethod, Double>> r = MultiplePaymentSplitService.splitBills(Arrays.asList(
                new MultiplePaymentSplitService.BillValue(5L, -2900, 10L, 20L)), byBatch);
        assertEquals(-2900, r.get(5L).get(PaymentMethod.Cash), EPS);
        assertEquals(0, r.get(5L).get(PaymentMethod.Card), EPS);
    }

    @Test
    void cancelledBillFallsBackToBackwardBatch() {
        Map<Long, Map<PaymentMethod, Double>> byBatch = new HashMap<>();
        byBatch.put(10L, paid(1500, 1400));
        Map<Long, Map<PaymentMethod, Double>> r = MultiplePaymentSplitService.splitBills(Arrays.asList(
                new MultiplePaymentSplitService.BillValue(5L, -2900, 10L, 20L)), byBatch);
        assertEquals(-1500, r.get(5L).get(PaymentMethod.Cash), EPS);
        assertEquals(-1400, r.get(5L).get(PaymentMethod.Card), EPS);
    }

    @Test
    void billWithoutBatchPaymentsIsLeftOut() {
        Map<Long, Map<PaymentMethod, Double>> r = MultiplePaymentSplitService.splitBills(Arrays.asList(
                new MultiplePaymentSplitService.BillValue(7L, 500, null, null),
                new MultiplePaymentSplitService.BillValue(8L, 500, 99L, null)), new HashMap<>());
        assertFalse(r.containsKey(7L));
        assertNull(r.get(8L));
        assertTrue(MultiplePaymentSplitService.totalByMethod(r).isEmpty());
    }

    @Test
    void nonCashNonCardPartIsSplitOut() {
        Map<PaymentMethod, Double> p = new EnumMap<>(PaymentMethod.class);
        p.put(PaymentMethod.Cash, 400.0);
        p.put(PaymentMethod.PatientDeposit, 600.0);
        Map<PaymentMethod, Double> r = MultiplePaymentSplitService.splitValue(1000, p);
        assertEquals(400, r.get(PaymentMethod.Cash), EPS);
        assertEquals(600, r.get(PaymentMethod.PatientDeposit), EPS);
    }

    @Test
    void includedShareCountsOnlyIncludedMethods() {
        Map<PaymentMethod, Double> p = new EnumMap<>(PaymentMethod.class);
        p.put(PaymentMethod.Cash, 400.0);
        p.put(PaymentMethod.PatientDeposit, 600.0);
        Map<PaymentMethod, Double> oneUnit = MultiplePaymentSplitService.splitValue(1, p);
        Set<PaymentMethod> included = EnumSet.of(PaymentMethod.Cash, PaymentMethod.Card, PaymentMethod.Cheque, PaymentMethod.Slip);
        assertEquals(0.4, MultiplePaymentSplitService.includedShare(oneUnit, included), EPS);
        assertEquals(0.0, MultiplePaymentSplitService.includedShare(oneUnit, EnumSet.of(PaymentMethod.Card)), EPS);
    }

    @Test
    void scaledSumUsesShareOfEachBill() {
        Map<Long, Double> values = new HashMap<>();
        values.put(1L, 1000.0);
        values.put(2L, 500.0);
        values.put(3L, 700.0);
        Map<Long, Double> shares = new HashMap<>();
        shares.put(1L, 0.4);
        shares.put(2L, 1.0);
        // bill 3 has no share: nothing was paid by an included method
        assertEquals(900.0, MultiplePaymentSplitService.scaledSum(values, shares), EPS);
    }

    @Test
    void cancelRefundedByDifferentMethodsUsesCancellationBatch() {
        Map<Long, Map<PaymentMethod, Double>> byBatch = new HashMap<>();
        byBatch.put(10L, paid(1500, 1400));
        Map<PaymentMethod, Double> refund = new EnumMap<>(PaymentMethod.class);
        refund.put(PaymentMethod.Cash, -1000.0);
        refund.put(PaymentMethod.PatientDeposit, -1900.0);
        byBatch.put(20L, refund);
        Map<Long, Map<PaymentMethod, Double>> r = MultiplePaymentSplitService.splitBills(Arrays.asList(
                new MultiplePaymentSplitService.BillValue(5L, -2900, 10L, 20L)), byBatch);
        assertEquals(-1000, r.get(5L).get(PaymentMethod.Cash), EPS);
        assertEquals(-1900, r.get(5L).get(PaymentMethod.PatientDeposit), EPS);
        assertNull(r.get(5L).get(PaymentMethod.Card));
        Set<PaymentMethod> included = EnumSet.of(PaymentMethod.Cash, PaymentMethod.Card, PaymentMethod.Cheque, PaymentMethod.Slip);
        // the share is the size of the included part, whatever the sign
        Map<PaymentMethod, Double> oneUnit = MultiplePaymentSplitService.splitValue(-1, refund);
        assertEquals(1000.0 / 2900.0, Math.abs(MultiplePaymentSplitService.includedShare(oneUnit, included)), EPS);
    }

    @Test
    void singleBillCancelNetsToZeroPerMethod() {
        // Original bill 1750 paid Cash 700 + Card 1050 (rows on the batch bill 10).
        // Its cancel bill 5 has its own rows, refunded by the same methods.
        Map<Long, Map<PaymentMethod, Double>> byBill = new HashMap<>();
        byBill.put(10L, paid(700, 1050));
        byBill.put(5L, paid(-700, -1050));
        Map<Long, Map<PaymentMethod, Double>> r = MultiplePaymentSplitService.splitBills(Arrays.asList(
                new MultiplePaymentSplitService.BillValue(1L, 1750, 10L, null),
                new MultiplePaymentSplitService.BillValue(5L, -1750, 10L, null)), byBill);
        Map<PaymentMethod, Double> totals = MultiplePaymentSplitService.totalByMethod(r);
        assertEquals(0, totals.get(PaymentMethod.Cash), EPS);
        assertEquals(0, totals.get(PaymentMethod.Card), EPS);
        assertEquals(-700, r.get(5L).get(PaymentMethod.Cash), EPS);
        assertEquals(-1050, r.get(5L).get(PaymentMethod.Card), EPS);
    }

    @Test
    void amountsByShareGiveEachRowItsShare() {
        List<Double> a = MultiplePaymentSplitService.amountsByShare(1750, Arrays.asList(700.0, 1050.0));
        assertEquals(700, a.get(0), EPS);
        assertEquals(1050, a.get(1), EPS);
    }

    @Test
    void amountsByShareSplitOneBillOfABatch() {
        // Batch paid Cash 1500 + Card 1400 for two bills; the bill of 1000 gets its part of each row.
        List<Double> a = MultiplePaymentSplitService.amountsByShare(1000, Arrays.asList(1500.0, 1400.0));
        assertEquals(1000, a.get(0) + a.get(1), EPS);
        assertEquals(517.24, a.get(0), EPS);
    }

    @Test
    void amountsByShareAddUpAfterRounding() {
        List<Double> a = MultiplePaymentSplitService.amountsByShare(100, Arrays.asList(1.0, 1.0, 1.0));
        assertEquals(100, a.get(0) + a.get(1) + a.get(2), EPS);
    }

    @Test
    void amountsByShareNeverGoNegativeAndAddUpForATinyAmount() {
        // 0.04 over six equal rows: four rows get 0.01, two get 0.00; none is negative and the sum is exact
        List<Double> a = MultiplePaymentSplitService.amountsByShare(0.04, Arrays.asList(1.0, 1.0, 1.0, 1.0, 1.0, 1.0));
        long sumCents = 0;
        for (Double d : a) {
            assertTrue(d >= 0, "no negative line");
            sumCents += Math.round(d * 100);
        }
        assertEquals(4, sumCents);
    }

    @Test
    void amountsByShareKeepExactSplitsUnchanged() {
        List<Double> a = MultiplePaymentSplitService.amountsByShare(6, Arrays.asList(1.0, 1.0, 1.0, 1.0, 1.0, 1.0));
        for (Double d : a) {
            assertEquals(1.0, d, EPS);
        }
    }

    @Test
    void amountsByShareGiveTheLeftCentToTheLaterRowOnATie() {
        List<Double> a = MultiplePaymentSplitService.amountsByShare(100, Arrays.asList(1.0, 1.0, 1.0));
        assertEquals(33.33, a.get(0), EPS);
        assertEquals(33.33, a.get(1), EPS);
        assertEquals(33.34, a.get(2), EPS);
    }

    @Test
    void amountsByShareWithNoPaidValueGiveTheWholeToTheLastRow() {
        List<Double> a = MultiplePaymentSplitService.amountsByShare(50, Arrays.asList(0.0, 0.0));
        assertEquals(0, a.get(0), EPS);
        assertEquals(50, a.get(1), EPS);
    }

    @Test
    void amountsByShareUseAbsoluteValues() {
        List<Double> a = MultiplePaymentSplitService.amountsByShare(-1000, Arrays.asList(-400.0, -600.0));
        assertEquals(400, a.get(0), EPS);
        assertEquals(600, a.get(1), EPS);
    }

    private static ComponentDetail line(PaymentMethod pm, double amount) {
        ComponentDetail cd = new ComponentDetail();
        cd.setPaymentMethod(pm);
        if (pm == PaymentMethod.Cash) {
            cd.getPaymentMethodData().getCash().setTotalValue(amount);
        } else if (pm == PaymentMethod.Card) {
            cd.getPaymentMethodData().getCreditCard().setTotalValue(amount);
        } else if (pm == PaymentMethod.Staff) {
            cd.getPaymentMethodData().getStaffCredit().setTotalValue(amount);
        } else if (pm == PaymentMethod.Staff_Welfare) {
            cd.getPaymentMethodData().getStaffWelfare().setTotalValue(amount);
        } else if (pm == PaymentMethod.Slip) {
            cd.getPaymentMethodData().getSlip().setTotalValue(amount);
        } else if (pm == PaymentMethod.PatientDeposit) {
            cd.getPaymentMethodData().getPatient_deposit().setTotalValue(amount);
        }
        return cd;
    }

    @Test
    void refundLinesThatAddUpAreValid() {
        List<ComponentDetail> lines = Arrays.asList(line(PaymentMethod.Cash, 700), line(PaymentMethod.Card, 1050));
        assertNull(MultiplePaymentSplitService.refundComponentsError(lines, 1750));
    }

    @Test
    void refundLinesChangedByTheCashierAreValidWhenTheyAddUp() {
        List<ComponentDetail> lines = Arrays.asList(line(PaymentMethod.Cash, 1750), line(PaymentMethod.Staff_Welfare, 0));
        assertNull(MultiplePaymentSplitService.refundComponentsError(lines, 1750));
    }

    @Test
    void refundLinesThatDoNotAddUpAreRejected() {
        List<ComponentDetail> lines = Arrays.asList(line(PaymentMethod.Cash, 700), line(PaymentMethod.Card, 1000));
        assertNotNull(MultiplePaymentSplitService.refundComponentsError(lines, 1750));
    }

    @Test
    void refundLinesWithACreditMethodAreRejected() {
        List<ComponentDetail> lines = Arrays.asList(line(PaymentMethod.Cash, 700), line(PaymentMethod.Staff, 1050));
        assertEquals("Credit payments are not allowed inside Multiple Payment Methods.",
                MultiplePaymentSplitService.refundComponentsError(lines, 1750));
    }

    @Test
    void refundLinesOneUnitOverAreAccepted() {
        List<ComponentDetail> lines = Arrays.asList(line(PaymentMethod.Cash, 700), line(PaymentMethod.Card, 1051));
        assertNull(MultiplePaymentSplitService.refundComponentsError(lines, 1750));
    }

    @Test
    void refundLinesMoreThanOneUnitOverAreRejected() {
        List<ComponentDetail> lines = Arrays.asList(line(PaymentMethod.Cash, 700), line(PaymentMethod.Card, 1051.01));
        assertNotNull(MultiplePaymentSplitService.refundComponentsError(lines, 1750));
    }

    @Test
    void refundLineOfMultiplePaymentMethodsInsideIsRejected() {
        List<ComponentDetail> lines = Arrays.asList(line(PaymentMethod.Cash, 1750), line(PaymentMethod.MultiplePaymentMethods, 0));
        assertEquals("Credit payments are not allowed inside Multiple Payment Methods.",
                MultiplePaymentSplitService.refundComponentsError(lines, 1750));
    }

    @Test
    void refundLineWithNoMethodIsRejected() {
        List<ComponentDetail> lines = Arrays.asList(line(PaymentMethod.Cash, 1750), line(null, 0));
        assertEquals("Select a payment method for every refund line.",
                MultiplePaymentSplitService.refundComponentsError(lines, 1750));
    }

    @Test
    void negativeRefundLinesCountByTheirAbsoluteValue() {
        List<ComponentDetail> lines = Arrays.asList(line(PaymentMethod.Cash, -700), line(PaymentMethod.Card, -1050));
        assertNull(MultiplePaymentSplitService.refundComponentsError(lines, -1750));
    }

    @Test
    void noPartsIsRefusedWhateverTheNet() {
        assertEquals("Add at least one payment part.", MultiplePaymentSplitService.noPartsError(new java.util.ArrayList<>()));
        assertEquals("Add at least one payment part.", MultiplePaymentSplitService.noPartsError(null));
    }

    @Test
    void oneValidPartPassesTheNoPartsCheck() {
        assertNull(MultiplePaymentSplitService.noPartsError(Arrays.asList(line(PaymentMethod.Cash, 700))));
    }

    @Test
    void lineAmountReadsTheFieldOfTheLineMethod() {
        assertEquals(700, MultiplePaymentSplitService.lineAmount(line(PaymentMethod.Cash, 700)), EPS);
        assertEquals(0, MultiplePaymentSplitService.lineAmount(line(null, 5)), EPS);
    }

    @Test
    void emptyRefundLinesAreRejected() {
        assertNotNull(MultiplePaymentSplitService.refundComponentsError(Arrays.asList(), 1750));
    }

    private static Payment paidRow(PaymentMethod method, double value) {
        Payment p = new Payment();
        p.setPaymentMethod(method);
        p.setPaidValue(value);
        return p;
    }

    @Test
    void defaultMethodIsTheOnlyPaidMethod() {
        assertEquals(PaymentMethod.Card,
                MultiplePaymentSplitService.defaultMethodOfPayments(Arrays.asList(paidRow(PaymentMethod.Card, 2000))));
    }

    @Test
    void defaultMethodOfTwoPaidRowsIsMultiplePaymentMethods() {
        assertEquals(PaymentMethod.MultiplePaymentMethods,
                MultiplePaymentSplitService.defaultMethodOfPayments(
                        Arrays.asList(paidRow(PaymentMethod.Cash, 1200), paidRow(PaymentMethod.Card, 800))));
    }

    @Test
    void defaultMethodWithNoPaidRowsIsNull() {
        assertNull(MultiplePaymentSplitService.defaultMethodOfPayments(Arrays.asList()));
        assertNull(MultiplePaymentSplitService.defaultMethodOfPayments(null));
    }

    @Test
    void defaultRefundLinesFollowThePaidShares() {
        // Booking 2000: Cash 1200 + Card 800. A part refund of 1500 gives Cash 900 + Card 600.
        List<ComponentDetail> lines = MultiplePaymentSplitService.refundLinesFromPayments(
                Arrays.asList(paidRow(PaymentMethod.Cash, 1200), paidRow(PaymentMethod.Card, 800)), 1500, null);
        assertEquals(2, lines.size());
        assertEquals(PaymentMethod.Cash, lines.get(0).getPaymentMethod());
        assertEquals(900, MultiplePaymentSplitService.lineAmount(lines.get(0)), EPS);
        assertEquals(PaymentMethod.Card, lines.get(1).getPaymentMethod());
        assertEquals(600, MultiplePaymentSplitService.lineAmount(lines.get(1)), EPS);
        assertNull(MultiplePaymentSplitService.refundComponentsError(lines, 1500));
    }

    @Test
    void defaultCancelLinesAreTheFullPaidAmounts() {
        List<ComponentDetail> lines = MultiplePaymentSplitService.refundLinesFromPayments(
                Arrays.asList(paidRow(PaymentMethod.Cash, 1200), paidRow(PaymentMethod.Card, 800)), 2000, null);
        assertEquals(1200, MultiplePaymentSplitService.lineAmount(lines.get(0)), EPS);
        assertEquals(800, MultiplePaymentSplitService.lineAmount(lines.get(1)), EPS);
    }

    @Test
    void defaultRefundLinesCopyTheCardDetails() {
        Payment card = paidRow(PaymentMethod.Card, 800);
        card.setCreditCardRefNo("1234");
        List<ComponentDetail> lines = MultiplePaymentSplitService.refundLinesFromPayments(
                Arrays.asList(paidRow(PaymentMethod.Cash, 1200), card), 2000, null);
        assertEquals("1234", lines.get(1).getPaymentMethodData().getCreditCard().getNo());
    }

    private static final List<PaymentMethod> CHANNEL_ALLOWED = Arrays.asList(
            PaymentMethod.Cash, PaymentMethod.Card, PaymentMethod.Cheque, PaymentMethod.Slip, PaymentMethod.ewallet);

    @Test
    void lineOfAMethodThatIsNotAllowedIsNotCopied() {
        // Paid Cash 1200 + Patient Deposit 800: the deposit line has no method and no amount
        List<ComponentDetail> lines = MultiplePaymentSplitService.refundLinesFromPayments(
                Arrays.asList(paidRow(PaymentMethod.Cash, 1200), paidRow(PaymentMethod.PatientDeposit, 800)),
                2000, null, CHANNEL_ALLOWED);
        assertEquals(2, lines.size());
        assertEquals(PaymentMethod.Cash, lines.get(0).getPaymentMethod());
        assertEquals(1200, MultiplePaymentSplitService.lineAmount(lines.get(0)), EPS);
        assertNull(lines.get(1).getPaymentMethod());
        assertEquals(0, MultiplePaymentSplitService.lineAmount(lines.get(1)), EPS);
        assertNotNull(MultiplePaymentSplitService.refundComponentsError(lines, 2000, CHANNEL_ALLOWED));
    }

    @Test
    void refundLineOfAMethodThatIsNotAllowedIsRejected() {
        List<ComponentDetail> lines = Arrays.asList(line(PaymentMethod.Cash, 1200), line(PaymentMethod.PatientDeposit, 800));
        assertNull(MultiplePaymentSplitService.refundComponentsError(lines, 2000));
        assertEquals("The payment method Patient Deposit cannot be used for a refund line. Select another method.",
                MultiplePaymentSplitService.refundComponentsError(lines, 2000, CHANNEL_ALLOWED));
    }

    @Test
    void refundLineOfStaffWelfareAndOnCallAreRejectedWhenNotAllowed() {
        assertNotNull(MultiplePaymentSplitService.refundComponentsError(
                Arrays.asList(line(PaymentMethod.Staff_Welfare, 100)), 100, CHANNEL_ALLOWED));
        // The method check runs before the total check, so this is the method error and not a total mismatch
        String onCallError = MultiplePaymentSplitService.refundComponentsError(
                Arrays.asList(line(PaymentMethod.OnCall, 100)), 100, CHANNEL_ALLOWED);
        assertEquals("The payment method " + PaymentMethod.OnCall.getLabel() + " cannot be used for a refund line. Select another method.", onCallError);
    }

    @Test
    void refundLinesOfAllowedMethodsPassTheFilter() {
        List<ComponentDetail> lines = Arrays.asList(line(PaymentMethod.Cash, 1200), line(PaymentMethod.Slip, 800));
        assertNull(MultiplePaymentSplitService.refundComponentsError(lines, 2000, CHANNEL_ALLOWED));
    }

    @Test
    void creditLineIsRefusedWithTheCreditMessageWhenFiltered() {
        assertEquals("Credit payments are not allowed inside Multiple Payment Methods.",
                MultiplePaymentSplitService.refundComponentsError(
                        Arrays.asList(line(PaymentMethod.Staff, 100)), 100, CHANNEL_ALLOWED));
    }

    @Test
    void paidMethodsOfACashBookingHaveNoAgentAndNoStaffCredit() {
        List<PaymentMethod> list = MultiplePaymentSplitService.channelPaidMethods(CHANNEL_ALLOWED, PaymentMethod.Cash);
        assertFalse(list.contains(PaymentMethod.Agent));
        assertFalse(list.contains(PaymentMethod.Staff));
        assertTrue(list.contains(PaymentMethod.MultiplePaymentMethods));
        assertTrue(list.containsAll(CHANNEL_ALLOWED));
    }

    @Test
    void paidMethodsOfAnAgentBookingHaveAgent() {
        List<PaymentMethod> list = MultiplePaymentSplitService.channelPaidMethods(CHANNEL_ALLOWED, PaymentMethod.Agent);
        assertTrue(list.contains(PaymentMethod.Agent));
        assertFalse(list.contains(PaymentMethod.Staff));
    }

    @Test
    void paidMethodsOfAStaffCreditBookingHaveNoStaffCredit() {
        List<PaymentMethod> list = MultiplePaymentSplitService.channelPaidMethods(CHANNEL_ALLOWED, PaymentMethod.Staff);
        assertFalse(list.contains(PaymentMethod.Staff));
        assertFalse(list.contains(PaymentMethod.Agent));
    }

    @Test
    void paidMethodsNeverKeepStaffCreditFromTheInputList() {
        List<PaymentMethod> input = Arrays.asList(PaymentMethod.Cash, PaymentMethod.Staff);
        assertFalse(MultiplePaymentSplitService.channelPaidMethods(input, PaymentMethod.Cash).contains(PaymentMethod.Staff));
    }

    @Test
    void staffCreditBookingIsCreditFlowEvenWithAPaidBill() {
        // A Staff Credit booking made on the booking page has itself as paid bill
        assertTrue(MultiplePaymentSplitService.isCreditFlowBooking(PaymentMethod.Staff, true));
        assertTrue(MultiplePaymentSplitService.isCreditFlowBooking(PaymentMethod.Staff, false));
        assertTrue(MultiplePaymentSplitService.isCreditFlowBooking(PaymentMethod.Credit, true));
    }

    @Test
    void onCallBookingIsCreditFlowOnlyUntilItIsPaid() {
        assertTrue(MultiplePaymentSplitService.isCreditFlowBooking(PaymentMethod.OnCall, false));
        assertFalse(MultiplePaymentSplitService.isCreditFlowBooking(PaymentMethod.OnCall, true));
    }

    @Test
    void onCallBookingSettledLaterByANonMoneyMethodIsCreditFlow() {
        // The booking's own method is On Call, the paid bill was settled by a method that is not money in
        assertTrue(MultiplePaymentSplitService.isCreditFlowBooking(PaymentMethod.OnCall, true, PaymentMethod.Staff));
        assertTrue(MultiplePaymentSplitService.isCreditFlowBooking(PaymentMethod.OnCall, true, PaymentMethod.Credit));
        assertTrue(MultiplePaymentSplitService.isCreditFlowBooking(PaymentMethod.OnCall, true, PaymentMethod.Staff_Welfare));
        assertTrue(MultiplePaymentSplitService.isCreditFlowBooking(PaymentMethod.OnCall, true, PaymentMethod.PatientDeposit));
    }

    @Test
    void onCallBookingSettledLaterByMoneyIsNotCreditFlow() {
        assertFalse(MultiplePaymentSplitService.isCreditFlowBooking(PaymentMethod.OnCall, true, PaymentMethod.Cash));
        assertFalse(MultiplePaymentSplitService.isCreditFlowBooking(PaymentMethod.OnCall, true, PaymentMethod.Card));
        assertFalse(MultiplePaymentSplitService.isCreditFlowBooking(PaymentMethod.OnCall, true, PaymentMethod.MultiplePaymentMethods));
    }

    @Test
    void cashCardAndAgentBookingsAreNotCreditFlow() {
        assertFalse(MultiplePaymentSplitService.isCreditFlowBooking(PaymentMethod.Cash, true));
        assertFalse(MultiplePaymentSplitService.isCreditFlowBooking(PaymentMethod.Card, true));
        assertFalse(MultiplePaymentSplitService.isCreditFlowBooking(PaymentMethod.Agent, true));
        assertFalse(MultiplePaymentSplitService.isCreditFlowBooking(PaymentMethod.MultiplePaymentMethods, true));
        assertFalse(MultiplePaymentSplitService.isCreditFlowBooking(null, false));
    }

    @Test
    void defaultRefundLinesOfNoPaymentsAreEmpty() {
        assertTrue(MultiplePaymentSplitService.refundLinesFromPayments(null, 1000, null).isEmpty());
        assertTrue(MultiplePaymentSplitService.refundLinesFromPayments(Arrays.asList(), 1000, null).isEmpty());
    }

    @Test
    void negativeDrawerDoesNotCoverPayout() {
        assertFalse(MultiplePaymentSplitService.drawerCovers(-1000.0, 500.0));
        assertEquals(-100000L, MultiplePaymentSplitService.drawerCents(-1000.0));
    }

    @Test
    void nullDrawerCountsAsZero() {
        assertEquals(0L, MultiplePaymentSplitService.drawerCents(null));
        assertFalse(MultiplePaymentSplitService.drawerCovers(null, 0.01));
        assertTrue(MultiplePaymentSplitService.drawerCovers(null, 0.0));
    }

    @Test
    void drawerCoversUsesWholeCents() {
        assertTrue(MultiplePaymentSplitService.drawerCovers(0.30, 0.10 + 0.20));
        assertTrue(MultiplePaymentSplitService.drawerCovers(500.0, -500.0));
        assertFalse(MultiplePaymentSplitService.drawerCovers(499.99, 500.0));
    }

    @Test
    void amountsByShareDoesNotOverflowOnLargeAmounts() {
        List<Double> amounts = MultiplePaymentSplitService.amountsByShare(
                40000000.0, java.util.Arrays.asList(40000000.0, 40000000.0));
        assertEquals(2, amounts.size());
        assertEquals(20000000.0, amounts.get(0), 0.001);
        assertEquals(20000000.0, amounts.get(1), 0.001);
    }

    private static ComponentDetail part(PaymentMethod pm, double amount) {
        ComponentDetail cd = new ComponentDetail();
        cd.setPaymentMethod(pm);
        if (pm == PaymentMethod.Cash) {
            cd.getPaymentMethodData().getCash().setTotalValue(amount);
        } else if (pm == PaymentMethod.Cheque) {
            cd.getPaymentMethodData().getCheque().setTotalValue(amount);
        } else if (pm == PaymentMethod.ewallet) {
            cd.getPaymentMethodData().getEwallet().setTotalValue(amount);
        }
        return cd;
    }

    @Test
    void negativePartIsRefusedEvenWhenSumMatches() {
        List<ComponentDetail> parts = Arrays.asList(part(PaymentMethod.Cash, 1200), part(PaymentMethod.Cheque, -200));
        assertNotNull(MultiplePaymentSplitService.partAmountError(parts));
    }

    @Test
    void zeroPartIsRefused() {
        List<ComponentDetail> parts = Arrays.asList(part(PaymentMethod.Cash, 1000), part(PaymentMethod.Cheque, 0));
        assertNotNull(MultiplePaymentSplitService.partAmountError(parts));
    }

    @Test
    void positivePartsAreAccepted() {
        List<ComponentDetail> parts = Arrays.asList(part(PaymentMethod.Cash, 600), part(PaymentMethod.Cheque, 400));
        assertNull(MultiplePaymentSplitService.partAmountError(parts));
    }

    @Test
    void splitIsCheckedAgainstNetNotGross() {
        double gross = 1000;
        double net = 900;
        assertTrue(MultiplePaymentSplitService.splitMatchesNet(net, 900));
        assertFalse(MultiplePaymentSplitService.splitMatchesNet(net, gross));
        assertTrue(MultiplePaymentSplitService.splitMatchesNet(net, 900.5));
    }

    @Test
    void netBelowOneCentIsRefusedForMultiplePaymentMethods() {
        assertNotNull(MultiplePaymentSplitService.netTooSmallError(-0.05));
        assertNotNull(MultiplePaymentSplitService.netTooSmallError(0));
        assertNull(MultiplePaymentSplitService.netTooSmallError(0.01));
        assertNull(MultiplePaymentSplitService.netTooSmallError(900));
    }

    @Test
    void chequePartKeepsBank() {
        ComponentDetail cd = part(PaymentMethod.Cheque, 500);
        com.divudi.core.entity.Institution bank = new com.divudi.core.entity.Institution();
        cd.getPaymentMethodData().getCheque().setInstitution(bank);
        Payment p = new Payment();
        MultiplePaymentSplitService.copyPartDetails(p, cd);
        assertEquals(bank, p.getBank());
    }

    @Test
    void ewalletPartKeepsProviderAndReference() {
        ComponentDetail cd = part(PaymentMethod.ewallet, 500);
        com.divudi.core.entity.Institution provider = new com.divudi.core.entity.Institution();
        cd.getPaymentMethodData().getEwallet().setInstitution(provider);
        cd.getPaymentMethodData().getEwallet().setReferenceNo("REF-1");
        Payment p = new Payment();
        MultiplePaymentSplitService.copyPartDetails(p, cd);
        assertEquals(provider, p.getBank());
        assertEquals("REF-1", p.getReferenceNo());
    }

    @Test
    void slipPartKeepsBankDateReferenceAndComment() {
        ComponentDetail cd = part(PaymentMethod.Slip, 500);
        com.divudi.core.entity.Institution bank = new com.divudi.core.entity.Institution();
        java.util.Date date = new java.util.Date();
        cd.getPaymentMethodData().getSlip().setInstitution(bank);
        cd.getPaymentMethodData().getSlip().setDate(date);
        cd.getPaymentMethodData().getSlip().setReferenceNo("SLIP-1");
        cd.getPaymentMethodData().getSlip().setComment("note");
        Payment p = new Payment();
        MultiplePaymentSplitService.copyPartDetails(p, cd);
        assertEquals(bank, p.getBank());
        assertEquals(date, p.getRealizedAt());
        assertEquals("SLIP-1", p.getReferenceNo());
        assertEquals("note", p.getComments());
    }

    @Test
    void netOfOneCentMadeByDiscountIsAccepted() {
        assertNull(MultiplePaymentSplitService.netTooSmallError(500.01 - 500.00));
    }

    @Test
    void netOfHalfACentRoundsUpToOneCentAndIsAccepted() {
        assertNull(MultiplePaymentSplitService.netTooSmallError(0.005));
    }

    @Test
    void netBelowHalfACentIsRefused() {
        assertNotNull(MultiplePaymentSplitService.netTooSmallError(0.004));
    }

    @Test
    void negativeNetIsStillRefused() {
        assertNotNull(MultiplePaymentSplitService.netTooSmallError(-5.00));
    }

    @Test
    void differenceOfExactlyOneMadeBySubtractionIsAccepted() {
        assertTrue(MultiplePaymentSplitService.splitMatchesNet(1000.10, 999.10));
        assertTrue(MultiplePaymentSplitService.splitMatchesNet(999.10, 1000.10));
    }

    @Test
    void differenceOfOnePointZeroOneIsRefused() {
        assertFalse(MultiplePaymentSplitService.splitMatchesNet(1000.11, 999.10));
        assertFalse(MultiplePaymentSplitService.splitMatchesNet(999.10, 1000.11));
    }

    @Test
    void refundLinesOffByExactlyOneAreAccepted() {
        List<ComponentDetail> lines = Arrays.asList(line(PaymentMethod.Cash, 700), line(PaymentMethod.Card, 349.10));
        assertNull(MultiplePaymentSplitService.refundComponentsError(lines, 1050.10));
    }

    @Test
    void refundLinesOffByOnePointZeroOneAreRefused() {
        List<ComponentDetail> lines = Arrays.asList(line(PaymentMethod.Cash, 700), line(PaymentMethod.Card, 349.10));
        assertNotNull(MultiplePaymentSplitService.refundComponentsError(lines, 1050.11));
    }

    @Test
    void partOfFourThousandthsIsRefused() {
        assertNotNull(MultiplePaymentSplitService.partAmountError(Arrays.asList(part(PaymentMethod.Cash, 0.004))));
    }

    @Test
    void partOfFiveThousandthsIsAccepted() {
        assertNull(MultiplePaymentSplitService.partAmountError(Arrays.asList(part(PaymentMethod.Cash, 0.005))));
    }
}
