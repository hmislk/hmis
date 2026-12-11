package com.divudi.ejb;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.CountedServiceType;
import com.divudi.core.entity.Bill;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

class CreditBeanSettledAmountTest {

    static class RecordingBillFacade extends BillFacade {

        final List<String> jpqls = new ArrayList<>();
        final List<Map<String, Object>> params = new ArrayList<>();
        double result;

        @Override
        public double findDoubleByJpql(String jpql, Map<String, Object> parameters) {
            jpqls.add(jpql);
            params.add(parameters);
            return result;
        }
    }

    static class RecordingBillItemFacade extends BillItemFacade {

        final List<String> jpqls = new ArrayList<>();
        final List<Map<String, Object>> params = new ArrayList<>();
        double result;

        @Override
        public double findDoubleByJpql(String jpql, Map<String, Object> parameters) {
            jpqls.add(jpql);
            params.add(parameters);
            return result;
        }
    }

    @Test
    void combinesItemAndReceiptSums() {
        assertEquals(150.0, CreditBean.combineSettledAmounts(100.0, 50.0), 0.001);
    }

    @Test
    void receiptOnlyAndItemOnly() {
        assertEquals(50.0, CreditBean.combineSettledAmounts(0.0, 50.0), 0.001);
        assertEquals(100.0, CreditBean.combineSettledAmounts(100.0, 0.0), 0.001);
    }

    @Test
    void settledAmountAddsItemAndReceiptQueries() {
        RecordingBillFacade bf = new RecordingBillFacade();
        RecordingBillItemFacade bif = new RecordingBillItemFacade();
        bf.result = 40.0;
        bif.result = 110.0;
        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        cb.setBillItemFacade(bif);
        Bill b = new Bill();
        b.setId(77L);

        assertEquals(150.0, cb.getSettledAmountByPatient(b), 0.001);

        assertEquals(1, bif.jpqls.size());
        assertSame(b, bif.params.get(0).get("rB"));
        assertEquals(1, bf.jpqls.size());
        Map<String, Object> rp = bf.params.get(0);
        assertEquals(77L, rp.get("bid"));
        assertEquals(BillTypeAtomic.CREDIT_SETTLE_FOR_OPD_SERVICES_BY_PATIENT, rp.get("bta"));
        assertTrue(bf.jpqls.get(0).contains("exists"));
        assertTrue(bf.jpqls.get(0).contains("Payment"));
    }

    @Test
    void nullBillOrNullIdReturnsZeroWithoutQueries() {
        RecordingBillFacade bf = new RecordingBillFacade();
        RecordingBillItemFacade bif = new RecordingBillItemFacade();
        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        cb.setBillItemFacade(bif);

        assertEquals(0.0, cb.getSettledAmountByPatient(null), 0.0);
        assertEquals(0.0, cb.getSettledAmountByPatient(new Bill()), 0.0);
        assertTrue(bf.jpqls.isEmpty());
        assertTrue(bif.jpqls.isEmpty());
    }

    static class LockingBillFacade extends BillFacade {

        Bill locked;
        Long lockedId;
        int lockCalls;
        int editCalls;
        int cacheFinds;
        double receiptSum;
        boolean refundLookupFails;
        List<Long> refundIds = new ArrayList<>();

        @Override
        public Bill findWithLock(Object id) {
            lockCalls++;
            lockedId = (Long) id;
            return locked;
        }

        @Override
        public Bill findWithoutCache(Object id) {
            cacheFinds++;
            return null;
        }

        @Override
        public void edit(Bill b) {
            editCalls++;
        }

        Double strictReceiptSum;
        RuntimeException strictFailure;

        @Override
        public double findDoubleByJpql(String jpql, Map<String, Object> parameters) {
            return receiptSum;
        }

        @Override
        public Double findSingleResultByJpql(String jpql, Map<String, Object> parameters) {
            if (strictFailure != null) {
                throw strictFailure;
            }
            return strictReceiptSum;
        }

        @Override
        public List<Long> findLongList(String jpql, Map<String, Object> parameters) {
            if (refundLookupFails) {
                return null;
            }
            return jpql.contains("rb.billedBill.id=:bid") ? new ArrayList<>(refundIds) : new ArrayList<>();
        }
    }

    static class KeyedBillItemFacade extends BillItemFacade {

        Double refundSum;

        @Override
        public double findDoubleByJpql(String jpql, Map<String, Object> parameters) {
            throw new AssertionError("recount must use the strict query");
        }

        @Override
        public Double findSingleResultByJpql(String jpql, Map<String, Object> parameters) {
            Object btas = parameters.get("btas");
            if (BillTypeAtomic.findByCountedServiceType(CountedServiceType.CREDIT_SETTLE_BY_COMPANY).equals(btas)) {
                return 100.0;
            }
            if (parameters.containsKey("ids")) {
                return refundSum;
            }
            return null;
        }
    }

    @Test
    void recountStopsWithoutSavingWhenRefundLookupFails() {
        LockingBillFacade bf = new LockingBillFacade();
        Bill b = new Bill();
        b.setId(5L);
        b.setNetTotal(500.0);
        bf.locked = b;
        bf.refundLookupFails = true;
        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        cb.setBillItemFacade(new KeyedBillItemFacade());

        assertThrows(IllegalStateException.class, () -> cb.recountCreditSettlementsOfBill(5L, null));
        assertEquals(0, bf.editCalls);
    }

    @Test
    void recountWithNoRefundsKeepsBalance() {
        LockingBillFacade bf = new LockingBillFacade();
        Bill b = new Bill();
        b.setId(5L);
        b.setNetTotal(500.0);
        bf.locked = b;
        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        cb.setBillItemFacade(new KeyedBillItemFacade());

        cb.recountCreditSettlementsOfBill(5L, null);

        assertEquals(400.0, b.getBalance(), 0.001);
        assertEquals(1, bf.editCalls);
    }

    @Test
    void recountReducesBalanceByRefunds() {
        LockingBillFacade bf = new LockingBillFacade();
        Bill b = new Bill();
        b.setId(5L);
        b.setNetTotal(500.0);
        bf.locked = b;
        bf.refundIds = new ArrayList<>(java.util.Arrays.asList(77L));
        KeyedBillItemFacade bif = new KeyedBillItemFacade();
        bif.refundSum = -150.0;
        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        cb.setBillItemFacade(bif);

        cb.recountCreditSettlementsOfBill(5L, null);

        assertEquals(250.0, b.getBalance(), 0.001);
        assertEquals(1, bf.editCalls);
    }

    @Test
    void recountUsesLockedBillAndSavesOnce() {
        LockingBillFacade bf = new LockingBillFacade();
        bf.strictReceiptSum = 200.0;
        Bill b = new Bill();
        b.setId(5L);
        b.setNetTotal(850.0);
        b.setVat(0.0);
        bf.locked = b;
        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        cb.setBillItemFacade(new KeyedBillItemFacade());

        Bill r = cb.recountCreditSettlementsOfBill(5L, 12.5);

        assertSame(b, r);
        assertEquals(300.0, b.getPaidAmount(), 0.001);
        assertEquals(200.0, b.getSettledAmountByPatient(), 0.001);
        assertEquals(100.0, b.getSettledAmountBySponsor(), 0.001);
        assertEquals(550.0, b.getBalance(), 0.001);
        assertEquals(12.5, b.getCashPaid(), 0.001);
        assertEquals(1, bf.editCalls);
        assertEquals(1, bf.lockCalls);
        assertEquals(5L, bf.lockedId);
        assertEquals(0, bf.cacheFinds);
    }

    @Test
    void recountWithNullCashPaidKeepsCashPaid() {
        LockingBillFacade bf = new LockingBillFacade();
        Bill b = new Bill();
        b.setId(5L);
        b.setCashPaid(7.0);
        bf.locked = b;
        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        cb.setBillItemFacade(new KeyedBillItemFacade());

        cb.recountCreditSettlementsOfBill(5L, null);

        assertEquals(7.0, b.getCashPaid(), 0.001);
    }

    @Test
    void recountWithNullIdOrMissingBillReturnsNull() {
        LockingBillFacade bf = new LockingBillFacade();
        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        cb.setBillItemFacade(new KeyedBillItemFacade());

        assertNull(cb.recountCreditSettlementsOfBill(null, 1.0));
        assertEquals(0, bf.lockCalls);
        assertNull(cb.recountCreditSettlementsOfBill(9L, 1.0));
        assertEquals(1, bf.lockCalls);
        assertEquals(0, bf.editCalls);
    }

    @Test
    void recountStopsWithoutSavingWhenAQueryFails() {
        LockingBillFacade bf = new LockingBillFacade();
        Bill b = new Bill();
        b.setId(5L);
        bf.locked = b;
        bf.strictFailure = new IllegalStateException("query failed");
        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        cb.setBillItemFacade(new KeyedBillItemFacade());

        assertThrows(IllegalStateException.class, () -> cb.recountCreditSettlementsOfBill(5L, 1.0));
        assertEquals(0, bf.editCalls);
    }

    @Test
    void recountCountsNullSumAsZero() {
        LockingBillFacade bf = new LockingBillFacade();
        Bill b = new Bill();
        b.setId(5L);
        b.setNetTotal(500.0);
        b.setVat(0.0);
        bf.locked = b;
        bf.strictReceiptSum = null;
        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        cb.setBillItemFacade(new KeyedBillItemFacade());

        cb.recountCreditSettlementsOfBill(5L, null);

        assertEquals(0.0, b.getSettledAmountByPatient(), 0.001);
        assertEquals(100.0, b.getPaidAmount(), 0.001);
        assertEquals(1, bf.editCalls);
    }

    @Test
    void publicPatientSumStaysNonStrict() {
        LockingBillFacade bf = new LockingBillFacade();
        bf.receiptSum = 30.0;
        bf.strictFailure = new IllegalStateException("must not be called");
        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        RecordingBillItemFacade bif = new RecordingBillItemFacade();
        bif.result = 20.0;
        cb.setBillItemFacade(bif);
        Bill b = new Bill();
        b.setId(5L);

        assertEquals(50.0, cb.getSettledAmountByPatient(b), 0.001);
    }

    @Test
    void overpaidBillClampsOutstandingBalanceToZeroButKeepsUnclampedNegative() {
        LockingBillFacade bf = new LockingBillFacade();
        Bill b = new Bill();
        b.setId(5L);
        b.setNetTotal(850.0);
        b.setVat(0.0);
        b.setPaidAmount(900.0);
        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        cb.setBillItemFacade(new KeyedBillItemFacade());

        assertEquals(0.0, cb.calculateOutstandingBalance(b), 0.001);
        assertEquals(-50.0, cb.calculateUnclampedOutstandingBalance(b), 0.001);
    }

    @Test
    void refundAmountAfterFiltersByAfterBillIdAndFailsStrictlyWhenQueryReturnsNull() {
        List<Long> seenAfterIds = new ArrayList<>();
        List<String> seenJpqls = new ArrayList<>();
        LockingBillFacade bf = new LockingBillFacade() {
            @Override
            public List<Long> findLongList(String jpql, Map<String, Object> parameters) {
                seenAfterIds.add((Long) parameters.get("afterId"));
                seenJpqls.add(jpql);
                return super.findLongList(jpql, parameters);
            }
        };
        bf.refundIds = new ArrayList<>(java.util.Arrays.asList(77L));
        KeyedBillItemFacade bif = new KeyedBillItemFacade();
        bif.refundSum = -100.0;
        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        cb.setBillItemFacade(bif);

        Bill b = new Bill();
        b.setId(5L);

        assertEquals(0.0, cb.getRefundAmountAfter(b, null), 0.001);
        assertEquals(-100.0, cb.getRefundAmountAfter(b, 10L), 0.001);
        assertEquals(4, seenAfterIds.size());
        assertTrue(seenAfterIds.stream().allMatch(id -> Long.valueOf(10L).equals(id)));
        assertTrue(seenJpqls.stream().allMatch(q -> q.contains("rb.id > :afterId") && q.contains("not in :receiptBillTypes")));

        bf.refundLookupFails = true;
        assertThrows(IllegalStateException.class, () -> cb.getRefundAmountAfter(b, 10L));
    }
}
