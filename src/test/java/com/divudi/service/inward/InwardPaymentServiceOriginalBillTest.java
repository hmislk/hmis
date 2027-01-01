package com.divudi.service.inward;

import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.service.PaymentService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A refund or a cancellation marks the stored original bill. The copy that the
 * page hands over is never saved.
 */
class InwardPaymentServiceOriginalBillTest {

    private static class FakeBillFacade extends BillFacade {

        final Map<Object, Bill> stored = new HashMap<>();
        final List<Bill> edited = new ArrayList<>();
        final List<Bill> created = new ArrayList<>();
        double refundedSoFar = 0;

        @Override
        public Bill findWithLock(Object id) {
            return stored.get(id);
        }

        @Override
        public Bill find(Object id) {
            return stored.get(id);
        }

        @Override
        public void edit(Bill bill) {
            edited.add(bill);
        }

        @Override
        public void createAndFlush(Bill bill) {
            created.add(bill);
        }

        @Override
        public double findDoubleByJpql(String jpql, Map<String, Object> parameters, boolean noCache) {
            return refundedSoFar;
        }
    }

    private static class FakeBillItemFacade extends BillItemFacade {

        @Override
        public void create(BillItem item) {
        }
    }

    private static class FakeBillFeeFacade extends BillFeeFacade {

        @Override
        public void create(BillFee fee) {
        }
    }

    private static class FakePaymentService extends PaymentService {

        boolean noPayment;

        @Override
        public List<Payment> createPayment(Bill bill, PaymentMethodData data) {
            List<Payment> payments = new ArrayList<>();
            if (!noPayment) {
                payments.add(new Payment());
            }
            return payments;
        }

        @Override
        public void updateBalances(List<Payment> payments) {
        }
    }

    private final InwardPaymentService service = new InwardPaymentService();
    private final FakeBillFacade billFacade = new FakeBillFacade();
    private final FakePaymentService paymentService = new FakePaymentService();

    private Bill callersCopy;
    private Bill stored;

    @BeforeEach
    void setUp() throws Exception {
        set("billFacade", billFacade);
        set("billItemFacade", new FakeBillItemFacade());
        set("billFeeFacade", new FakeBillFeeFacade());
        set("paymentService", paymentService);
        callersCopy = original();
        stored = original();
        billFacade.stored.put(7L, stored);
    }

    private void set(String name, Object value) throws Exception {
        Field f = InwardPaymentService.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(service, value);
    }

    private static Bill original() {
        Bill b = new BilledBill();
        b.setId(7L);
        b.setNetTotal(1000);
        return b;
    }

    private static Bill refund(double amount) {
        Bill b = new RefundBill();
        b.setTotal(0 - amount);
        b.setNetTotal(0 - amount);
        return b;
    }

    @Test
    void refundSavesTheStoredBillNeverTheCallersCopy() {
        Bill refund = refund(400);

        service.saveRefundBillWithPayments(refund, callersCopy, null, null);

        assertOnlyStoredBillSaved();
        assertTrue(stored.isRefunded());
        assertSame(refund, stored.getRefundedBill());
        assertTrue(callersCopy.isRefunded());
        assertSame(refund, callersCopy.getRefundedBill());
    }

    @Test
    void refundWithoutPaymentLeavesTheCallersCopyUnmarked() {
        paymentService.noPayment = true;

        assertThrows(InwardPaymentException.class,
                () -> service.saveRefundBillWithPayments(refund(400), callersCopy, null, null));

        assertFalse(callersCopy.isRefunded());
        assertNull(callersCopy.getRefundedBill());
    }

    @Test
    void refundOfACancelledStoredBillIsRefused() {
        stored.setCancelled(true);

        assertThrows(InwardPaymentException.class,
                () -> service.saveRefundBillWithPayments(refund(400), callersCopy, null, null));

        assertNothingSaved();
    }

    @Test
    void refundAboveTheRemainingAmountIsRefused() {
        billFacade.refundedSoFar = -700;

        assertThrows(InwardPaymentException.class,
                () -> service.saveRefundBillWithPayments(refund(400), callersCopy, null, null));

        assertNothingSaved();
    }

    @Test
    void refundOfTheWholeRemainingAmountIsAccepted() {
        billFacade.refundedSoFar = -600;

        service.saveRefundBillWithPayments(refund(400), callersCopy, null, null);

        assertOnlyStoredBillSaved();
    }

    @Test
    void cancelMarkSavesTheStoredBillNeverTheCallersCopy() {
        Bill cancel = withId(new CancelledBill());
        Bill storedCancel = withId(new CancelledBill());
        billFacade.stored.put(8L, storedCancel);

        service.markBillCancelled(callersCopy, cancel);

        assertOnlyStoredBillSaved();
        assertTrue(stored.isCancelled());
        assertSame(storedCancel, stored.getCancelledBill());
        assertTrue(callersCopy.isCancelled());
        assertSame(cancel, callersCopy.getCancelledBill());
    }

    @Test
    void refundedMarkSavesTheStoredBillNeverTheCallersCopy() {
        Bill refund = withId(new RefundBill());
        Bill storedRefund = withId(new RefundBill());
        billFacade.stored.put(8L, storedRefund);

        service.markBillRefunded(callersCopy, refund);

        assertOnlyStoredBillSaved();
        assertTrue(stored.isRefunded());
        assertSame(storedRefund, stored.getRefundedBill());
        assertSame(refund, callersCopy.getRefundedBill());
    }

    @Test
    void markingAMissingBillFailsAndMarksNothing() {
        billFacade.stored.clear();

        assertThrows(InwardPaymentException.class,
                () -> service.markBillCancelled(callersCopy, withId(new CancelledBill())));

        assertTrue(billFacade.edited.isEmpty());
        assertFalse(callersCopy.isCancelled());
    }

    private static Bill withId(Bill bill) {
        bill.setId(8L);
        return bill;
    }

    private void assertOnlyStoredBillSaved() {
        assertEquals(1, billFacade.edited.size());
        assertSame(stored, billFacade.edited.get(0));
    }

    private void assertNothingSaved() {
        assertTrue(billFacade.created.isEmpty());
        assertTrue(billFacade.edited.isEmpty());
        assertFalse(callersCopy.isRefunded());
        assertFalse(stored.isRefunded());
    }
}
