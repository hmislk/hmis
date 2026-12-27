package com.divudi.bean.common;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.CreditCompanyWriteOffStatus;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.CreditCompanyWriteOff;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.ejb.CreditBean;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;
import javax.faces.application.FacesMessage;
import javax.persistence.TemporalType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

public class ReceiptBalanceAsAtTest {

    static class InMemoryBillFacade extends BillFacade {

        final List<Bill> bills = new ArrayList<>();
        final List<Payment> payments = new ArrayList<>();
        final List<CreditCompanyWriteOff> writeOffs = new ArrayList<>();
        boolean failQuery;

        @Override
        public Bill find(Object id) {
            return findWithoutCache(id);
        }

        @Override
        public void edit(Bill entity) {
            // Bills are held by reference inside bills.
        }

        @Override
        public Bill findWithoutCache(Object id) {
            if (failQuery) {
                throw new IllegalStateException("db down");
            }
            for (Bill b : bills) {
                if (b.getId() != null && b.getId().equals(id)) {
                    return b;
                }
            }
            return null;
        }

        @Override
        public Double findSingleResultByJpql(String jpql, Map<String, Object> parameters) {
            if (failQuery) {
                throw new IllegalStateException("query failed");
            }
            if (BillController.LATER_PATIENT_RECEIPTS_JPQL.equals(jpql)) {
                return sumLaterPatientReceipts(parameters);
            }
            if (BillController.LATER_PATIENT_CANCELS_JPQL.equals(jpql)) {
                return sumLaterPatientCancels(parameters);
            }
            if (jpql.contains("select sum(r.netTotal) from Bill r")) {
                return sumSettledPatientReceipts(parameters);
            }
            throw new IllegalArgumentException("Unexpected JPQL: " + jpql);
        }

        @Override
        public Double findSingleResultByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
            if (failQuery) {
                throw new IllegalStateException("query failed");
            }
            if (BillController.LATER_WRITE_OFFS_JPQL.equals(jpql)) {
                Long bid = (Long) parameters.get("bid");
                CreditCompanyWriteOffStatus approved = (CreditCompanyWriteOffStatus) parameters.get("approved");
                Date at = (Date) parameters.get("at");
                double sum = 0.0;
                boolean any = false;
                for (CreditCompanyWriteOff w : writeOffs) {
                    Date decidedAt = w.getDecidedAt() != null ? w.getDecidedAt() : w.getRequestedAt();
                    if (!w.isRetired()
                            && w.getBill() != null
                            && bid.equals(w.getBill().getId())
                            && w.getStatus() == approved
                            && decidedAt != null
                            && at != null
                            && decidedAt.after(at)) {
                        sum += w.getAmount();
                        any = true;
                    }
                }
                return any ? sum : null;
            }
            throw new IllegalArgumentException("Unexpected temporal JPQL: " + jpql);
        }

        @SuppressWarnings("unchecked")
        private Double sumSettledPatientReceipts(Map<String, Object> p) {
            Long bid = (Long) p.get("bid");
            BillTypeAtomic bta = (BillTypeAtomic) p.get("bta");
            BillType legacyBt = (BillType) p.get("legacyBt");
            List<BillClassType> excludedClassTypes = (List<BillClassType>) p.get("excludedClassTypes");
            double sum = 0.0;
            boolean any = false;
            for (Bill r : bills) {
                if (r.isRetired() || r.isCancelled() || r.getReferenceBill() == null
                        || !bid.equals(r.getReferenceBill().getId())) {
                    continue;
                }
                boolean modernMatch = bta != null && r.getBillTypeAtomic() == bta && hasActivePayment(r.getId());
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

        private boolean hasActivePayment(Long billId) {
            if (billId == null) {
                return false;
            }
            for (Payment pay : payments) {
                if (!pay.isRetired() && pay.getBill() != null && billId.equals(pay.getBill().getId())) {
                    return true;
                }
            }
            return false;
        }

        private Double sumLaterPatientReceipts(Map<String, Object> p) {
            BillClassType cancelClass = (BillClassType) p.get("cancelClass");
            BillType bt = (BillType) p.get("bt");
            Long rid = (Long) p.get("rid");
            Long afterId = (Long) p.get("id");
            double sum = 0.0;
            boolean any = false;
            for (Bill b : bills) {
                if (!b.isRetired()
                        && (b.getBillClassType() == null || b.getBillClassType() != cancelClass)
                        && b.getBillType() == bt
                        && b.getReferenceBill() != null
                        && rid.equals(b.getReferenceBill().getId())
                        && b.getId() != null
                        && b.getId() > afterId) {
                    sum += b.getNetTotal();
                    any = true;
                }
            }
            return any ? sum : null;
        }

        private Double sumLaterPatientCancels(Map<String, Object> p) {
            BillType bt = (BillType) p.get("bt");
            Long rid = (Long) p.get("rid");
            Long afterId = (Long) p.get("id");
            double sum = 0.0;
            boolean any = false;
            for (Bill r : bills) {
                Bill c = r.getCancelledBill();
                if (!r.isRetired()
                        && r.isCancelled()
                        && c != null
                        && !c.isRetired()
                        && r.getBillType() == bt
                        && r.getReferenceBill() != null
                        && rid.equals(r.getReferenceBill().getId())
                        && c.getId() != null
                        && c.getId() > afterId) {
                    sum += c.getNetTotal();
                    any = true;
                }
            }
            return any ? sum : null;
        }

        @Override
        public List<Long> findLongList(String jpql, Map<String, Object> parameters) {
            if (failQuery) {
                return null;
            }
            Long bid = (Long) parameters.get("bid");
            Long afterId = (Long) parameters.get("afterId");
            @SuppressWarnings("unchecked")
            List<BillType> excludedTypes = (List<BillType>) parameters.get("receiptBillTypes");
            List<Long> ids = new ArrayList<>();
            for (Bill rb : bills) {
                if (rb.isRetired() || rb.getId() == null) {
                    continue;
                }
                if (excludedTypes != null && rb.getBillType() != null && excludedTypes.contains(rb.getBillType())) {
                    continue;
                }
                if (afterId != null && rb.getId() <= afterId) {
                    continue;
                }
                boolean matches = false;
                if (jpql.contains("rb.billedBill.id=:bid")) {
                    matches = rb.getBilledBill() != null && bid.equals(rb.getBilledBill().getId());
                } else if (jpql.contains("rb.billedBill.referenceBill.id=:bid")) {
                    matches = rb.getBilledBill() != null && rb.getBilledBill().getReferenceBill() != null
                            && bid.equals(rb.getBilledBill().getReferenceBill().getId());
                } else if (jpql.contains("rb.referenceBill.backwardReferenceBill.id=:bid")) {
                    matches = rb.getReferenceBill() != null && rb.getReferenceBill().getBackwardReferenceBill() != null
                            && bid.equals(rb.getReferenceBill().getBackwardReferenceBill().getId());
                } else if (jpql.contains("rb.billedBill.backwardReferenceBill.id=:bid")) {
                    matches = rb.getBilledBill() != null && rb.getBilledBill().getBackwardReferenceBill() != null
                            && bid.equals(rb.getBilledBill().getBackwardReferenceBill().getId());
                } else {
                    throw new IllegalArgumentException("Unexpected refund JPQL: " + jpql);
                }
                if (matches) {
                    ids.add(rb.getId());
                }
            }
            return ids;
        }
    }

    static class InMemoryBillItemFacade extends BillItemFacade {

        final List<BillItem> items = new ArrayList<>();
        List<Bill> bills = new ArrayList<>();

        @Override
        @SuppressWarnings("unchecked")
        public Double findSingleResultByJpql(String jpql, Map<String, Object> parameters) {
            if (parameters.containsKey("rB") && parameters.containsKey("btas")) {
                Bill ref = (Bill) parameters.get("rB");
                List<BillTypeAtomic> btas = (List<BillTypeAtomic>) parameters.get("btas");
                if (ref == null || ref.getId() == null || btas == null) {
                    return null;
                }
                double sum = 0.0;
                boolean any = false;
                for (BillItem bi : items) {
                    if (!bi.isRetired()
                            && bi.getReferenceBill() != null
                            && ref.getId().equals(bi.getReferenceBill().getId())
                            && bi.getBill() != null
                            && btas.contains(bi.getBill().getBillTypeAtomic())) {
                        sum += bi.getNetValue();
                        any = true;
                    }
                }
                return any ? sum : null;
            }
            List<Long> ids = (List<Long>) parameters.get("ids");
            if (ids == null || ids.isEmpty()) {
                return null;
            }
            // The three queries of CreditBean.getRefundAmount, told apart by their text.
            boolean fromItems = jpql.contains("sum(abs(bi.vat))");
            boolean headerVat = jpql.contains("sum(abs(rb.vat))");
            if (!fromItems && !headerVat && !jpql.contains("sum(rb.netTotal)")) {
                throw new IllegalArgumentException("Unexpected refund JPQL: " + jpql);
            }
            double sum = 0.0;
            boolean any = false;
            for (Bill b : bills) {
                if (b.getId() == null || !ids.contains(b.getId())) {
                    continue;
                }
                boolean hasActiveItem = false;
                for (BillItem bi : items) {
                    if (!bi.isRetired() && bi.getBill() != null && b.getId().equals(bi.getBill().getId())) {
                        hasActiveItem = true;
                        if (fromItems) {
                            sum += Math.abs(bi.getVat());
                            any = true;
                        }
                    }
                }
                if (headerVat && !hasActiveItem) {
                    sum += Math.abs(b.getVat());
                    any = true;
                } else if (!headerVat && !fromItems) {
                    sum += b.getNetTotal();
                    any = true;
                }
            }
            return any ? sum : null;
        }

        @Override
        public Double findSingleResultByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
            if (!BillController.LATER_COMPANY_ITEMS_JPQL.equals(jpql)) {
                throw new IllegalArgumentException("Unexpected JPQL: " + jpql);
            }
            Bill ref = (Bill) parameters.get("rB");
            @SuppressWarnings("unchecked")
            List<BillTypeAtomic> btas = (List<BillTypeAtomic>) parameters.get("btas");
            Date at = (Date) parameters.get("at");
            double sum = 0.0;
            boolean any = false;
            for (BillItem bi : items) {
                Date itemAt = bi.getCreatedAt() != null ? bi.getCreatedAt()
                        : (bi.getBill() == null ? null : bi.getBill().getCreatedAt());
                if (!bi.isRetired()
                        && bi.getReferenceBill() != null
                        && ref.getId().equals(bi.getReferenceBill().getId())
                        && bi.getBill() != null
                        && btas.contains(bi.getBill().getBillTypeAtomic())
                        && itemAt != null
                        && at != null
                        && itemAt.after(at)) {
                    sum += bi.getNetValue();
                    any = true;
                }
            }
            return any ? sum : null;
        }
    }

    private static BillController controllerWith(InMemoryBillFacade bf, InMemoryBillItemFacade bif) {
        bif.bills = bf.bills;
        BillController bc = new BillController();
        bc.setBillFacade(bf);
        bc.setBillItemFacade(bif);
        CreditBean cb = new CreditBean();
        cb.setBillFacade(bf);
        cb.setBillItemFacade(bif);
        bc.setCreditBean(cb);
        return bc;
    }

    private static void addPaymentForReceipt(InMemoryBillFacade bf, Bill receipt) {
        Payment p = new Payment();
        p.setBill(receipt);
        bf.payments.add(p);
    }

    private static BilledBill patientReceipt(long id, Bill opd, double amount, Date at) {
        BilledBill r = new BilledBill();
        r.setId(id);
        r.setBillType(BillType.CashRecieveBill);
        r.setBillTypeAtomic(BillTypeAtomic.CREDIT_SETTLE_FOR_OPD_SERVICES_BY_PATIENT);
        r.setReferenceBill(opd);
        r.setTotal(amount);
        r.setNetTotal(amount);
        r.setCreatedAt(at);
        return r;
    }

    private static CancelledBill cancelReceipt(long cancelId, BilledBill original, Date at) {
        CancelledBill cb = new CancelledBill();
        cb.setId(cancelId);
        cb.copy(original);
        cb.invertAndAssignValuesFromOtherBill(original);
        cb.setBilledBill(original);
        cb.setCreatedAt(at);
        original.setCancelled(true);
        original.setCancelledBill(cb);
        return cb;
    }

    @Test
    public void addsLaterSettlementsToCurrentBalance() {
        assertEquals(800.0, BillController.balanceAsAt(500, 300), 0.0001);
    }

    @Test
    public void noLaterSettlementsKeepsCurrentBalance() {
        assertEquals(500.0, BillController.balanceAsAt(500, 0), 0.0001);
    }

    @Test
    public void laterCompanySettlementIsAddedBack() {
        assertEquals(1000.0, BillController.balanceAsAt(500, 300, 200), 0.0001);
    }

    @Test
    public void laterCompanyCancellationLowersTheBalanceAgain() {
        // a later company settlement of 200 and its cancellation of -200 net to 0
        assertEquals(800.0, BillController.balanceAsAt(500, 300, 200 + -200), 0.0001);
        // a later cancellation of an earlier company payment is negative
        assertEquals(700.0, BillController.balanceAsAt(500, 300, -100), 0.0001);
    }

    @Test
    public void noLaterCompanyRowsKeepsThePatientOnlyFigure() {
        assertEquals(BillController.balanceAsAt(500, 300), BillController.balanceAsAt(500, 300, 0), 0.0001);
    }

    @Test
    public void balanceAsAtClampsNegativeOverpaidResultToZero() {
        assertEquals(0.0, BillController.balanceAsAt(-50, 0, 0), 0.0001);
        assertEquals(750.0, BillController.balanceAsAt(-50, 0, 800), 0.0001);
    }

    @Test
    public void companyCutoffUsesTheItemSaveTimeNotTheBillId() {
        String q = BillController.LATER_COMPANY_ITEMS_JPQL;
        assertTrue(q.contains("b.createdAt > :at"));
        assertTrue(q.contains("b.bill.createdAt > :at"));
        assertFalse(q.contains("bill.id"));
    }

    @Test
    public void patientQueriesUseSignedReceiptsAndCancelsWithoutCancelledFalseFilter() {
        assertFalse(BillController.LATER_PATIENT_RECEIPTS_JPQL.contains("cancelled=false"));
        assertTrue(BillController.LATER_PATIENT_CANCELS_JPQL.contains("cancelledBill"));
        assertTrue(BillController.LATER_PATIENT_CANCELS_JPQL.contains("c.netTotal"));
    }

    @Test
    public void earlierPatientReceiptCancelledAfterThisReceiptLowersReprintBalance() {
        InMemoryBillFacade bf = new InMemoryBillFacade();
        Bill opd = new BilledBill();
        opd.setId(1L);
        opd.setPaymentMethod(PaymentMethod.Credit);
        opd.setTotal(1000.0);
        opd.setNetTotal(1000.0);
        // R1 (200) at id=10, R2 (300) at id=20 -> balance at R2 was 500.
        // Then R1 is cancelled at id=30 (-200) -> live balance rises to 700.
        BilledBill r1 = patientReceipt(10L, opd, 200.0, new Date(1000L));
        BilledBill r2 = patientReceipt(20L, opd, 300.0, new Date(2000L));
        CancelledBill cb1 = cancelReceipt(30L, r1, new Date(3000L));
        opd.setPaidAmount(300.0);
        opd.setBalance(700.0);
        bf.bills.add(opd);
        bf.bills.add(r1);
        bf.bills.add(r2);
        bf.bills.add(cb1);
        addPaymentForReceipt(bf, r1);
        addPaymentForReceipt(bf, r2);

        BillController bc = controllerWith(bf, new InMemoryBillItemFacade());

        assertEquals(500.0, bc.receiptBalanceAsAt(r2), 0.0001);
        assertEquals(200.0, bc.receiptPreviousPaymentsAsAt(r2), 0.0001);
    }

    @Test
    public void earlierPatientReceiptCancelledBeforeThisReceiptDoesNotSubtractTwice() {
        InMemoryBillFacade bf = new InMemoryBillFacade();
        Bill opd = new BilledBill();
        opd.setId(1L);
        opd.setPaymentMethod(PaymentMethod.Credit);
        opd.setTotal(1000.0);
        opd.setNetTotal(1000.0);
        // R1 (200) at id=10 cancelled at id=15 BEFORE R2 (300) at id=20 -> balance at R2 was 700.
        BilledBill r1 = patientReceipt(10L, opd, 200.0, new Date(1000L));
        CancelledBill cb1 = cancelReceipt(15L, r1, new Date(1500L));
        BilledBill r2 = patientReceipt(20L, opd, 300.0, new Date(2000L));
        opd.setPaidAmount(300.0);
        opd.setBalance(700.0);
        bf.bills.add(opd);
        bf.bills.add(r1);
        bf.bills.add(cb1);
        bf.bills.add(r2);
        addPaymentForReceipt(bf, r1);
        addPaymentForReceipt(bf, r2);

        BillController bc = controllerWith(bf, new InMemoryBillItemFacade());

        assertEquals(700.0, bc.receiptBalanceAsAt(r2), 0.0001);
        assertEquals(0.0, bc.receiptPreviousPaymentsAsAt(r2), 0.0001);
    }

    @Test
    public void laterPatientReceiptAndItsLaterCancelNetToZero() {
        InMemoryBillFacade bf = new InMemoryBillFacade();
        Bill opd = new BilledBill();
        opd.setId(1L);
        opd.setPaymentMethod(PaymentMethod.Credit);
        opd.setTotal(1000.0);
        opd.setNetTotal(1000.0);
        BilledBill r1 = patientReceipt(10L, opd, 200.0, new Date(1000L));
        BilledBill r2 = patientReceipt(20L, opd, 150.0, new Date(2000L));
        CancelledBill cb2 = cancelReceipt(30L, r2, new Date(3000L));
        opd.setPaidAmount(200.0);
        opd.setBalance(800.0);
        bf.bills.add(opd);
        bf.bills.add(r1);
        bf.bills.add(r2);
        bf.bills.add(cb2);
        addPaymentForReceipt(bf, r1);
        addPaymentForReceipt(bf, r2);

        BillController bc = controllerWith(bf, new InMemoryBillItemFacade());

        assertEquals(800.0, bc.receiptBalanceAsAt(r1), 0.0001);
    }

    @Test
    public void overpaidBillRestoresExactBalanceAsAtEarlierReceipt() {
        InMemoryBillFacade bf = new InMemoryBillFacade();
        InMemoryBillItemFacade bif = new InMemoryBillItemFacade();
        Bill opd = new BilledBill();
        opd.setId(1L);
        opd.setTotal(850.0);
        opd.setNetTotal(850.0);
        // R1 pays 100 -> balance was 750. Then company pays 800 -> total paid 900, live clamped to 0.
        BilledBill r1 = patientReceipt(10L, opd, 100.0, new Date(1000L));
        Bill companySettle = new BilledBill();
        companySettle.setId(20L);
        companySettle.setBillTypeAtomic(BillTypeAtomic.OPD_CREDIT_COMPANY_PAYMENT_RECEIVED);
        companySettle.setCreatedAt(new Date(2000L));
        BillItem companyItem = new BillItem();
        companyItem.setBill(companySettle);
        companyItem.setReferenceBill(opd);
        companyItem.setNetValue(800.0);
        companyItem.setCreatedAt(new Date(2000L));

        opd.setPaidAmount(900.0);
        opd.setBalance(0.0); // clamped at 0 by CreditBean.calculateOutstandingBalance
        bf.bills.add(opd);
        bf.bills.add(r1);
        addPaymentForReceipt(bf, r1);
        bif.items.add(companyItem);

        BillController bc = controllerWith(bf, bif);

        assertEquals(750.0, bc.receiptBalanceAsAt(r1), 0.0001);
        assertEquals(0.0, bc.receiptPreviousPaymentsAsAt(r1), 0.0001);
    }

    @Test
    public void overpaidAtTimeOfReceiptClampsAsAtBalanceToZero() {
        InMemoryBillFacade bf = new InMemoryBillFacade();
        InMemoryBillItemFacade bif = new InMemoryBillItemFacade();
        Bill opd = new BilledBill();
        opd.setId(1L);
        opd.setTotal(850.0);
        opd.setNetTotal(850.0);
        // Company settled 800 BEFORE R1, then R1 settled 100 -> balance right after R1 was 0 (clamped from -50).
        Bill companySettle = new BilledBill();
        companySettle.setId(5L);
        companySettle.setBillTypeAtomic(BillTypeAtomic.OPD_CREDIT_COMPANY_PAYMENT_RECEIVED);
        companySettle.setCreatedAt(new Date(500L));
        BillItem companyItem = new BillItem();
        companyItem.setBill(companySettle);
        companyItem.setReferenceBill(opd);
        companyItem.setNetValue(800.0);
        companyItem.setCreatedAt(new Date(500L));

        BilledBill r1 = patientReceipt(10L, opd, 100.0, new Date(1000L));
        opd.setPaidAmount(900.0);
        opd.setBalance(0.0);
        bf.bills.add(opd);
        bf.bills.add(r1);
        addPaymentForReceipt(bf, r1);
        bif.items.add(companyItem);

        BillController bc = controllerWith(bf, bif);

        assertEquals(0.0, bc.receiptBalanceAsAt(r1), 0.0001);
    }

    @Test
    public void missingOpdBillReturnsNullInsteadOfWrongBalance() {
        List<FacesMessage> recorded = new ArrayList<>();
        RecordingFacesContext faces = new RecordingFacesContext() {
            @Override
            public void addMessage(String clientId, FacesMessage message) {
                super.addMessage(clientId, message);
                recorded.add(message);
            }

            @Override
            public List<FacesMessage> getMessageList() {
                return recorded;
            }
        };
        faces.install();
        try {
            InMemoryBillFacade bf = new InMemoryBillFacade();
            Bill opd = new BilledBill();
            opd.setId(999L);
            BilledBill r1 = patientReceipt(10L, opd, 100.0, new Date(1000L));
            BillController bc = controllerWith(bf, new InMemoryBillItemFacade());

            assertNull(bc.receiptBalanceAsAt(r1));
            assertNull(bc.receiptPreviousPaymentsAsAt(r1));
            assertEquals(1, recorded.size());
        } finally {
            faces.uninstall();
        }
    }

    @Test
    public void overpaidBillWithLaterRefundRestoresExactBalanceAsAtEarlierReceipt() {
        InMemoryBillFacade bf = new InMemoryBillFacade();
        InMemoryBillItemFacade bif = new InMemoryBillItemFacade();
        Bill opd = new BilledBill();
        opd.setId(1L);
        opd.setTotal(850.0);
        opd.setNetTotal(850.0);

        // R1 pays 100 -> balance as at R1 was 750.
        BilledBill r1 = patientReceipt(10L, opd, 100.0, new Date(1000L));

        // Later refund of -100 against an individual bill pointing back to opd batch bill.
        Bill indiv = new BilledBill();
        indiv.setId(2L);
        indiv.setBackwardReferenceBill(opd);
        RefundBill laterRefund = new RefundBill();
        laterRefund.setId(20L);
        laterRefund.setBillType(BillType.OpdBill);
        laterRefund.setReferenceBill(indiv);
        laterRefund.setNetTotal(-100.0);
        laterRefund.setCreatedAt(new Date(2000L));

        // Later company payment of 800 makes total paid = 900 (+ 100 refund) -> live clamped to 0.
        Bill companySettle = new BilledBill();
        companySettle.setId(30L);
        companySettle.setBillTypeAtomic(BillTypeAtomic.OPD_CREDIT_COMPANY_PAYMENT_RECEIVED);
        companySettle.setCreatedAt(new Date(3000L));
        BillItem companyItem = new BillItem();
        companyItem.setBill(companySettle);
        companyItem.setReferenceBill(opd);
        companyItem.setNetValue(800.0);
        companyItem.setCreatedAt(new Date(3000L));

        opd.setPaidAmount(900.0);
        opd.setBalance(0.0);
        bf.bills.add(opd);
        bf.bills.add(r1);
        addPaymentForReceipt(bf, r1);
        bf.bills.add(laterRefund);
        bif.items.add(companyItem);

        BillController bc = controllerWith(bf, bif);

        assertEquals(750.0, bc.receiptBalanceAsAt(r1), 0.0001);
        assertEquals(0.0, bc.receiptPreviousPaymentsAsAt(r1), 0.0001);
    }

    @Test
    public void earlierAndLaterRefundsKeepEarlierSubtractedAndAddOnlyLaterBack() {
        InMemoryBillFacade bf = new InMemoryBillFacade();
        InMemoryBillItemFacade bif = new InMemoryBillItemFacade();
        Bill opd = new BilledBill();
        opd.setId(1L);
        opd.setTotal(850.0);
        opd.setNetTotal(850.0);

        // Refund of -50 saved BEFORE R1 -> balance as at R1 was 850 - 50 - 100 = 700.
        Bill indiv = new BilledBill();
        indiv.setId(2L);
        indiv.setBackwardReferenceBill(opd);
        RefundBill earlierRefund = new RefundBill();
        earlierRefund.setId(5L);
        earlierRefund.setBillType(BillType.OpdBill);
        earlierRefund.setBilledBill(indiv);
        earlierRefund.setNetTotal(-50.0);
        earlierRefund.setCreatedAt(new Date(500L));

        BilledBill r1 = patientReceipt(10L, opd, 100.0, new Date(1000L));

        RefundBill laterRefund = new RefundBill();
        laterRefund.setId(20L);
        laterRefund.setBillType(BillType.OpdBill);
        laterRefund.setBilledBill(opd);
        laterRefund.setNetTotal(-100.0);
        laterRefund.setCreatedAt(new Date(2000L));

        Bill companySettle = new BilledBill();
        companySettle.setId(30L);
        companySettle.setBillTypeAtomic(BillTypeAtomic.OPD_CREDIT_COMPANY_PAYMENT_RECEIVED);
        companySettle.setCreatedAt(new Date(3000L));
        BillItem companyItem = new BillItem();
        companyItem.setBill(companySettle);
        companyItem.setReferenceBill(opd);
        companyItem.setNetValue(800.0);
        companyItem.setCreatedAt(new Date(3000L));

        opd.setPaidAmount(900.0);
        opd.setBalance(0.0);
        bf.bills.add(opd);
        bf.bills.add(earlierRefund);
        bf.bills.add(r1);
        addPaymentForReceipt(bf, r1);
        bf.bills.add(laterRefund);
        bif.items.add(companyItem);

        BillController bc = controllerWith(bf, bif);

        assertEquals(700.0, bc.receiptBalanceAsAt(r1), 0.0001);
        assertEquals(50.0, bc.receiptPreviousPaymentsAsAt(r1), 0.0001);
    }

    @Test
    public void nonOverpaidBillWithLaterRefundRestoresBalanceAsAtEarlierReceipt() {
        InMemoryBillFacade bf = new InMemoryBillFacade();
        Bill opd = new BilledBill();
        opd.setId(1L);
        opd.setTotal(850.0);
        opd.setNetTotal(850.0);

        BilledBill r1 = patientReceipt(10L, opd, 100.0, new Date(1000L));
        RefundBill laterRefund = new RefundBill();
        laterRefund.setId(20L);
        laterRefund.setBillType(BillType.OpdBill);
        laterRefund.setBilledBill(opd);
        laterRefund.setNetTotal(-100.0);
        laterRefund.setCreatedAt(new Date(2000L));

        opd.setPaidAmount(100.0);
        opd.setBalance(650.0);
        bf.bills.add(opd);
        bf.bills.add(r1);
        bf.bills.add(laterRefund);
        addPaymentForReceipt(bf, r1);

        BillController bc = controllerWith(bf, new InMemoryBillItemFacade());

        assertEquals(750.0, bc.receiptBalanceAsAt(r1), 0.0001);
        assertEquals(0.0, bc.receiptPreviousPaymentsAsAt(r1), 0.0001);
    }

    @Test
    public void overpaidWithLaterReturnRecoversPaidAmountAndDoesNotDoubleCountReturn() {
        InMemoryBillFacade bf = new InMemoryBillFacade();
        Bill opd = new BilledBill();
        opd.setId(1L);
        opd.setPaymentMethod(PaymentMethod.Credit);
        opd.setTotal(1000.0);
        opd.setNetTotal(1000.0);

        BilledBill r1 = patientReceipt(10L, opd, 400.0, new Date(1000L));
        BilledBill r2 = patientReceipt(20L, opd, 600.0, new Date(2000L));

        Bill indiv = new BilledBill();
        indiv.setId(2L);
        indiv.setBackwardReferenceBill(opd);
        RefundBill laterReturn = new RefundBill();
        laterReturn.setId(30L);
        laterReturn.setBillType(BillType.OpdBill);
        laterReturn.setReferenceBill(indiv);
        laterReturn.setNetTotal(-100.0);
        laterReturn.setCreatedAt(new Date(3000L));

        // Pre-fix BillReturnController state: paidAmount reduced to 900, balance clamped at 0.
        opd.setPaidAmount(900.0);
        opd.setRefundAmount(100.0);
        opd.setBalance(0.0);
        bf.bills.add(opd);
        bf.bills.add(r1);
        bf.bills.add(r2);
        addPaymentForReceipt(bf, r1);
        addPaymentForReceipt(bf, r2);
        bf.bills.add(laterReturn);

        BillController bc = controllerWith(bf, new InMemoryBillItemFacade());

        assertEquals(600.0, bc.receiptBalanceAsAt(r1), 0.0001);
        assertEquals(0.0, bc.receiptBalanceAsAt(r2), 0.0001);
    }

    @Test
    public void partPaidWhereReturnExceedsOpenBalanceDoesNotDoubleCountReturn() {
        InMemoryBillFacade bf = new InMemoryBillFacade();
        Bill opd = new BilledBill();
        opd.setId(1L);
        opd.setPaymentMethod(PaymentMethod.Credit);
        opd.setTotal(1000.0);
        opd.setNetTotal(1000.0);

        BilledBill r1 = patientReceipt(10L, opd, 400.0, new Date(1000L));
        BilledBill r2 = patientReceipt(20L, opd, 500.0, new Date(2000L));

        Bill indiv = new BilledBill();
        indiv.setId(2L);
        indiv.setBackwardReferenceBill(opd);
        RefundBill laterReturn = new RefundBill();
        laterReturn.setId(30L);
        laterReturn.setBillType(BillType.OpdBill);
        laterReturn.setReferenceBill(indiv);
        laterReturn.setNetTotal(-300.0);
        laterReturn.setCreatedAt(new Date(3000L));

        // Pre-fix BillReturnController state: paidAmount dropped 900 -> 600, balance dropped 100 -> 0.
        opd.setPaidAmount(600.0);
        opd.setRefundAmount(300.0);
        opd.setBalance(0.0);
        bf.bills.add(opd);
        bf.bills.add(r1);
        bf.bills.add(r2);
        addPaymentForReceipt(bf, r1);
        addPaymentForReceipt(bf, r2);
        bf.bills.add(laterReturn);

        BillController bc = controllerWith(bf, new InMemoryBillItemFacade());

        assertEquals(600.0, bc.receiptBalanceAsAt(r1), 0.0001);
        assertEquals(100.0, bc.receiptBalanceAsAt(r2), 0.0001);
    }

    @Test
    public void individualReturnDoesNotDeductBatchBillPaidAmountAndKeepsReprintAccurate() {
        InMemoryBillFacade bf = new InMemoryBillFacade();
        Bill opd = new BilledBill();
        opd.setId(1L);
        opd.setPaymentMethod(PaymentMethod.Credit);
        opd.setTotal(1000.0);
        opd.setNetTotal(1000.0);
        opd.setPaidAmount(900.0);
        opd.setBalance(100.0);

        BilledBill r1 = patientReceipt(10L, opd, 400.0, new Date(1000L));
        BilledBill r2 = patientReceipt(20L, opd, 500.0, new Date(2000L));

        Bill indiv = new BilledBill();
        indiv.setId(2L);
        indiv.setBackwardReferenceBill(opd);
        RefundBill laterReturn = new RefundBill();
        laterReturn.setId(30L);
        laterReturn.setBillType(BillType.OpdBill);
        laterReturn.setReferenceBill(indiv);
        laterReturn.setNetTotal(-300.0);
        laterReturn.setCreatedAt(new Date(3000L));

        bf.bills.add(opd);
        bf.bills.add(r1);
        bf.bills.add(r2);
        addPaymentForReceipt(bf, r1);
        addPaymentForReceipt(bf, r2);
        bf.bills.add(laterReturn);

        BillReturnController brc = new BillReturnController();
        brc.billFacade = bf;
        brc.updateBatchBillFinancialFieldsForIndividualReturn(indiv, laterReturn);

        assertEquals(900.0, opd.getPaidAmount(), 0.0001);
        assertEquals(300.0, opd.getRefundAmount(), 0.0001);
        assertEquals(0.0, opd.getBalance(), 0.0001);

        BillController bc = controllerWith(bf, new InMemoryBillItemFacade());
        assertEquals(600.0, bc.receiptBalanceAsAt(r1), 0.0001);
        assertEquals(100.0, bc.receiptBalanceAsAt(r2), 0.0001);
    }

    @Test
    public void vatBearingReturnOnPositiveBalanceUsesConsistentRefundBasis() {
        InMemoryBillFacade bf = new InMemoryBillFacade();
        Bill opd = new BilledBill();
        opd.setId(1L);
        opd.setPaymentMethod(PaymentMethod.Credit);
        opd.setTotal(1150.0);
        opd.setNetTotal(1000.0);
        opd.setVat(150.0);

        BilledBill r1 = patientReceipt(10L, opd, 250.0, new Date(1000L));

        Bill indiv = new BilledBill();
        indiv.setId(2L);
        indiv.setBackwardReferenceBill(opd);
        RefundBill laterRefund = new RefundBill();
        laterRefund.setId(20L);
        laterRefund.setBillType(BillType.OpdBill);
        laterRefund.setReferenceBill(indiv);
        laterRefund.setNetTotal(-100.0);
        laterRefund.setVat(-15.0);
        laterRefund.setCreatedAt(new Date(2000L));

        // Stored balance only deducted netTotal (900 -> 800), leaving positive stale balance.
        opd.setPaidAmount(250.0);
        opd.setBalance(800.0);
        bf.bills.add(opd);
        bf.bills.add(r1);
        addPaymentForReceipt(bf, r1);
        bf.bills.add(laterRefund);

        BillController bc = controllerWith(bf, new InMemoryBillItemFacade());

        assertEquals(900.0, bc.receiptBalanceAsAt(r1), 0.0001);
    }

    @Test
    public void preUpgradeCancelledItemlessReceiptWithStalePositiveBalanceReconciles() {
        InMemoryBillFacade bf = new InMemoryBillFacade();
        Bill opd = new BilledBill();
        opd.setId(1L);
        opd.setPaymentMethod(PaymentMethod.Credit);
        opd.setTotal(1000.0);
        opd.setNetTotal(1000.0);

        BilledBill r1 = patientReceipt(10L, opd, 100.0, new Date(1000L));
        BilledBill r2 = patientReceipt(20L, opd, 200.0, new Date(2000L));
        CancelledBill cb1 = cancelReceipt(30L, r1, new Date(3000L));

        // Pre-upgrade itemless cancel left paidAmount=300 and balance=700 unrecounted.
        opd.setPaidAmount(300.0);
        opd.setBalance(700.0);
        bf.bills.add(opd);
        bf.bills.add(r1);
        bf.bills.add(r2);
        bf.bills.add(cb1);
        addPaymentForReceipt(bf, r1);
        addPaymentForReceipt(bf, r2);

        BillController bc = controllerWith(bf, new InMemoryBillItemFacade());

        assertEquals(700.0, bc.receiptBalanceAsAt(r2), 0.0001);
        assertEquals(100.0, bc.receiptPreviousPaymentsAsAt(r2), 0.0001);
    }

    @Test
    public void partialIndividualReturnWithStaleHeaderVatBeforeReceiptUsesReturnedItemVat() {
        InMemoryBillFacade bf = new InMemoryBillFacade();
        InMemoryBillItemFacade bif = new InMemoryBillItemFacade();

        Bill batch = new BilledBill();
        batch.setId(1L);
        batch.setPaymentMethod(PaymentMethod.Credit);
        batch.setNetTotal(1000.0);
        batch.setVat(150.0);

        Bill indiv = new BilledBill();
        indiv.setId(2L);
        indiv.setBackwardReferenceBill(batch);

        // Historical partial return stored full bill VAT (-150) on header while BillItem has -15 VAT.
        RefundBill ret = new RefundBill();
        ret.setId(5L);
        ret.setReferenceBill(indiv);
        ret.setNetTotal(-100.0);
        ret.setVat(-150.0);

        BillItem retItem = new BillItem();
        retItem.setBill(ret);
        retItem.setNetValue(-100.0);
        retItem.setVat(-15.0);
        bif.items.add(retItem);

        // Receipt saved AFTER the partial return: total 1150 - returned 115 - receipt 200 = 835.
        BilledBill r1 = patientReceipt(10L, batch, 200.0, new Date(2000L));

        bf.bills.add(batch);
        bf.bills.add(indiv);
        bf.bills.add(ret);
        bf.bills.add(r1);
        addPaymentForReceipt(bf, r1);

        BillController bc = controllerWith(bf, bif);

        assertEquals(835.0, bc.receiptBalanceAsAt(r1), 0.0001);
    }

    @Test
    public void packageCancelWithPositiveItemsAndReturnInOneBatchBothDecreaseTheDue() {
        // Batch 1000: bill A (300) is cancelled, then 100 of bill B (700) is returned.
        // Refund: 400 and the VAT of 45 and 15.
        // An older package cancellation has positive items, a newer one has negative items.
        for (double itemSign : new double[]{1.0, -1.0}) {
            InMemoryBillFacade bf = new InMemoryBillFacade();
            InMemoryBillItemFacade bif = new InMemoryBillItemFacade();
            Bill batch = new BilledBill();
            batch.setId(1L);
            batch.setPaymentMethod(PaymentMethod.Credit);
            batch.setNetTotal(1000.0);
            Bill billA = new BilledBill();
            billA.setId(2L);
            billA.setBackwardReferenceBill(batch);
            Bill billB = new BilledBill();
            billB.setId(3L);
            billB.setBackwardReferenceBill(batch);

            Bill cancelA = new CancelledBill();
            cancelA.setId(4L);
            cancelA.setBilledBill(billA);
            cancelA.setNetTotal(-300.0);
            BillItem cancelItem = new BillItem();
            cancelItem.setBill(cancelA);
            cancelItem.setNetValue(itemSign * 300.0);
            cancelItem.setVat(itemSign * 45.0);
            bif.items.add(cancelItem);

            RefundBill returnB = new RefundBill();
            returnB.setId(5L);
            returnB.setReferenceBill(billB);
            returnB.setNetTotal(-100.0);
            returnB.setVat(-15.0);
            BillItem returnItem = new BillItem();
            returnItem.setBill(returnB);
            returnItem.setNetValue(-100.0);
            returnItem.setVat(-15.0);
            bif.items.add(returnItem);

            bf.bills.addAll(Arrays.asList(batch, billA, billB, cancelA, returnB));
            bif.bills = bf.bills;
            CreditBean cb = new CreditBean();
            cb.setBillFacade(bf);
            cb.setBillItemFacade(bif);

            assertEquals(-460.0, cb.getRefundAmountAfter(batch, 0L), 0.0001);
        }
    }

    @Test
    public void laterApprovedWriteOffIsAddedBackToEarlierReceiptReprint() {
        InMemoryBillFacade bf = new InMemoryBillFacade();
        Bill opd = new BilledBill();
        opd.setId(1L);
        opd.setPaymentMethod(PaymentMethod.Credit);
        opd.setNetTotal(850.0);
        opd.setWrittenOffAmount(50.0);

        BilledBill r1 = patientReceipt(10L, opd, 100.0, new Date(1000L));

        CreditCompanyWriteOff wo = new CreditCompanyWriteOff();
        wo.setBill(opd);
        wo.setAmount(50.0);
        wo.setStatus(CreditCompanyWriteOffStatus.APPROVED);
        wo.setDecidedAt(new Date(2000L));

        bf.bills.add(opd);
        bf.writeOffs.add(wo);
        bf.bills.add(r1);
        addPaymentForReceipt(bf, r1);

        BillController bc = controllerWith(bf, new InMemoryBillItemFacade());

        assertEquals(750.0, bc.receiptBalanceAsAt(r1), 0.0001);
    }
}
