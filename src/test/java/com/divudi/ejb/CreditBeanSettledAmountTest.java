package com.divudi.ejb;

import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.CountedServiceType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import java.util.ArrayList;
import java.util.Arrays;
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
        assertEquals(BillType.CashRecieveBill, rp.get("legacyBt"));
        assertTrue(bf.jpqls.get(0).contains("exists"));
        assertTrue(bf.jpqls.get(0).contains("Payment"));
        assertTrue(bf.jpqls.get(0).contains("r.billTypeAtomic is null"));
        assertTrue(bf.jpqls.get(0).contains("r.billType=:legacyBt"));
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
            if (CreditBean.REFUND_NET_JPQL.equals(jpql)) {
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

    @Test
    void recountCountsLegacyCashRecieveBillWithoutPaymentAndTaggedReceiptWhileExcludingCancels() {
        List<Bill> bills = new ArrayList<>();
        List<Payment> payments = new ArrayList<>();

        Bill opd = new BilledBill();
        opd.setId(50L);
        opd.setNetTotal(1000.0);

        // Pre-#26340 legacy OPD patient receipt: null billTypeAtomic, CashRecieveBill, no Payment row.
        BilledBill legacyReceipt = new BilledBill();
        legacyReceipt.setId(51L);
        legacyReceipt.setBillType(BillType.CashRecieveBill);
        legacyReceipt.setReferenceBill(opd);
        legacyReceipt.setNetTotal(100.0);

        // Post-#26340 tagged receipt with active Payment row.
        BilledBill taggedReceipt = new BilledBill();
        taggedReceipt.setId(52L);
        taggedReceipt.setBillType(BillType.CashRecieveBill);
        taggedReceipt.setBillTypeAtomic(BillTypeAtomic.CREDIT_SETTLE_FOR_OPD_SERVICES_BY_PATIENT);
        taggedReceipt.setReferenceBill(opd);
        taggedReceipt.setNetTotal(200.0);
        Payment taggedPayment = new Payment();
        taggedPayment.setBill(taggedReceipt);

        // Legacy CancelledBill / RefundBill with null billTypeAtomic and cancelled=false must be excluded.
        CancelledBill legacyCancelRecord = new CancelledBill();
        legacyCancelRecord.setId(53L);
        legacyCancelRecord.setBillType(BillType.CashRecieveBill);
        legacyCancelRecord.setBillClassType(BillClassType.CancelledBill);
        legacyCancelRecord.setReferenceBill(opd);
        legacyCancelRecord.setNetTotal(-100.0);

        RefundBill legacyRefundRecord = new RefundBill();
        legacyRefundRecord.setId(54L);
        legacyRefundRecord.setBillType(BillType.CashRecieveBill);
        legacyRefundRecord.setBillClassType(BillClassType.RefundBill);
        legacyRefundRecord.setReferenceBill(opd);
        legacyRefundRecord.setNetTotal(-50.0);

        // Cancelled legacy receipt must also be excluded.
        BilledBill cancelledLegacy = new BilledBill();
        cancelledLegacy.setId(55L);
        cancelledLegacy.setBillType(BillType.CashRecieveBill);
        cancelledLegacy.setReferenceBill(opd);
        cancelledLegacy.setNetTotal(400.0);
        cancelledLegacy.setCancelled(true);

        bills.add(opd);
        bills.add(legacyReceipt);
        bills.add(taggedReceipt);
        bills.add(legacyCancelRecord);
        bills.add(legacyRefundRecord);
        bills.add(cancelledLegacy);
        payments.add(taggedPayment);

        BillFacade bf = new BillFacade() {
            @Override
            public Bill findWithLock(Object id) {
                for (Bill b : bills) {
                    if (id.equals(b.getId())) {
                        return b;
                    }
                }
                return null;
            }

            @Override
            public Bill findWithoutCache(Object id) {
                return findWithLock(id);
            }

            @Override
            public void edit(Bill entity) {
                // Updated in place.
            }

            @Override
            @SuppressWarnings("unchecked")
            public Double findSingleResultByJpql(String jpql, Map<String, Object> parameters) {
                Long bid = (Long) parameters.get("bid");
                BillTypeAtomic bta = (BillTypeAtomic) parameters.get("bta");
                BillType legacyBt = (BillType) parameters.get("legacyBt");
                List<BillClassType> excludedClassTypes = (List<BillClassType>) parameters.get("excludedClassTypes");
                double sum = 0.0;
                boolean any = false;
                for (Bill r : bills) {
                    if (r.isRetired() || r.isCancelled() || r.getReferenceBill() == null
                            || !bid.equals(r.getReferenceBill().getId())) {
                        continue;
                    }
                    boolean modernMatch = bta != null && r.getBillTypeAtomic() == bta
                            && payments.stream().anyMatch(p -> !p.isRetired() && p.getBill() != null && r.getId().equals(p.getBill().getId()));
                    boolean legacyMatch = r.getBillTypeAtomic() == null
                            && r.getBillType() == legacyBt
                            && !(r instanceof CancelledBill)
                            && !(r instanceof RefundBill)
                            && (r.getBillClassType() == null
                            || (excludedClassTypes != null && !excludedClassTypes.contains(r.getBillClassType())));
                    if (modernMatch || legacyMatch) {
                        sum += r.getNetTotal();
                        any = true;
                    }
                }
                return any ? sum : null;
            }

            @Override
            public List<Long> findLongList(String jpql, Map<String, Object> parameters) {
                return new ArrayList<>();
            }
        };

        BillItemFacade bif = new BillItemFacade() {
            @Override
            public Double findSingleResultByJpql(String jpql, Map<String, Object> parameters) {
                return null;
            }
        };

        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        cb.setBillItemFacade(bif);

        cb.recountCreditSettlementsOfBill(opd.getId(), null);
        assertEquals(300.0, opd.getSettledAmountByPatient(), 0.001);
        assertEquals(300.0, opd.getPaidAmount(), 0.001);
        assertEquals(700.0, opd.getBalance(), 0.001);

        // Cancel the 200 tagged receipt -> legacy 100 still counted, balance rises to 900.
        taggedReceipt.setCancelled(true);
        cb.recountCreditSettlementsOfBill(opd.getId(), null);
        assertEquals(100.0, opd.getSettledAmountByPatient(), 0.001);
        assertEquals(100.0, opd.getPaidAmount(), 0.001);
        assertEquals(900.0, opd.getBalance(), 0.001);
    }

    @Test
    void reprintUnclampedBalanceRecoversSettledAmountWhenStoredPaidAmountWasReducedByReturn() {
        List<Bill> bills = new ArrayList<>();
        Bill opd = new BilledBill();
        opd.setId(60L);
        opd.setNetTotal(1000.0);
        opd.setPaidAmount(600.0); // Reduced from 900 by pre-fix individual return
        opd.setBalance(0.0);

        BilledBill r1 = new BilledBill();
        r1.setId(61L);
        r1.setBillType(BillType.CashRecieveBill);
        r1.setReferenceBill(opd);
        r1.setNetTotal(400.0);

        BilledBill r2 = new BilledBill();
        r2.setId(62L);
        r2.setBillType(BillType.CashRecieveBill);
        r2.setReferenceBill(opd);
        r2.setNetTotal(500.0);

        RefundBill ret = new RefundBill();
        ret.setId(63L);
        ret.setBilledBill(opd);
        ret.setNetTotal(-300.0);

        bills.add(opd);
        bills.add(r1);
        bills.add(r2);
        bills.add(ret);

        BillFacade bf = new BillFacade() {
            @Override
            public Double findSingleResultByJpql(String jpql, Map<String, Object> parameters) {
                Long bid = (Long) parameters.get("bid");
                double sum = 0.0;
                boolean any = false;
                for (Bill r : bills) {
                    if (!r.isRetired() && !r.isCancelled() && r.getBillTypeAtomic() == null
                            && r.getBillType() == BillType.CashRecieveBill
                            && !(r instanceof CancelledBill) && !(r instanceof RefundBill)
                            && r.getReferenceBill() != null && bid.equals(r.getReferenceBill().getId())) {
                        sum += r.getNetTotal();
                        any = true;
                    }
                }
                return any ? sum : null;
            }

            @Override
            public List<Long> findLongList(String jpql, Map<String, Object> parameters) {
                if (!jpql.contains("rb.billedBill.id=:bid")) {
                    return new ArrayList<>();
                }
                return Arrays.asList(63L);
            }
        };

        KeyedBillItemFacade bif = new KeyedBillItemFacade() {
            @Override
            public Double findSingleResultByJpql(String jpql, Map<String, Object> parameters) {
                if (parameters.containsKey("ids")) {
                    return -300.0;
                }
                return null;
            }
        };

        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        cb.setBillItemFacade(bif);

        // 1000 - (max(600, 900) + 300) = -200 (not 1000 - (600 + 300) = +100).
        assertEquals(-200.0, cb.calculateUnclampedOutstandingBalanceForReprint(opd), 0.001);
    }
}
