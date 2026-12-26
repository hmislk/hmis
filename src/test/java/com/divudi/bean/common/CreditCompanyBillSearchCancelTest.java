package com.divudi.bean.common;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.CountedServiceType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BilledBillFacade;
import com.divudi.core.facade.CancelledBillFacade;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.CashTransactionBean;
import com.divudi.ejb.CreditBean;
import com.divudi.service.CreditCompanyClaimService;
import com.divudi.service.PaymentService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import javax.persistence.TemporalType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Verifies that cancelling an OPD patient credit receipt via
 * {@link CreditCompanyBillSearch#cancelBill()} marks the receipt cancelled before
 * recounting the OPD bill's paidAmount and balance, and keeps historical
 * reprint balances accurate (#26762).
 */
class CreditCompanyBillSearchCancelTest {

    private RecordingFacesContext faces;

    @BeforeEach
    void setUp() {
        faces = new RecordingFacesContext();
        faces.install();
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    static class SharedStore {

        final List<Bill> bills = new ArrayList<>();
        final List<BillItem> items = new ArrayList<>();
        final List<Payment> payments = new ArrayList<>();
        long nextId = 100L;
        int recountCalls;
    }

    static class InMemoryBillFacade extends BillFacade {

        final SharedStore store;

        InMemoryBillFacade(SharedStore store) {
            this.store = store;
        }

        @Override
        public Bill findWithoutCache(Object id) {
            return findWithLock(id);
        }

        @Override
        public Bill findWithLock(Object id) {
            for (Bill b : store.bills) {
                if (b.getId() != null && b.getId().equals(id)) {
                    return b;
                }
            }
            return null;
        }

        @Override
        public void edit(Bill b) {
            // Bills are held by reference inside store.bills.
        }

        @Override
        @SuppressWarnings("unchecked")
        public Double findSingleResultByJpql(String jpql, Map<String, Object> parameters) {
            if (jpql.contains("select sum(r.netTotal) from Bill r")) {
                Long bid = (Long) parameters.get("bid");
                BillTypeAtomic bta = (BillTypeAtomic) parameters.get("bta");
                BillType legacyBt = (BillType) parameters.get("legacyBt");
                List<BillClassType> excludedClassTypes = (List<BillClassType>) parameters.get("excludedClassTypes");
                double sum = 0.0;
                boolean any = false;
                for (Bill r : store.bills) {
                    if (r.isRetired() || r.isCancelled() || r.getReferenceBill() == null
                            || !bid.equals(r.getReferenceBill().getId())) {
                        continue;
                    }
                    boolean modernMatch = bta != null && r.getBillTypeAtomic() == bta
                            && store.payments.stream().anyMatch(p -> !p.isRetired()
                            && p.getBill() != null && r.getId() != null && r.getId().equals(p.getBill().getId()));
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
            if (BillController.LATER_PATIENT_RECEIPTS_JPQL.equals(jpql)) {
                BillClassType cancelClass = (BillClassType) parameters.get("cancelClass");
                BillType bt = (BillType) parameters.get("bt");
                Long rid = (Long) parameters.get("rid");
                Long afterId = (Long) parameters.get("id");
                double sum = 0.0;
                boolean any = false;
                for (Bill b : store.bills) {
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
            if (BillController.LATER_PATIENT_CANCELS_JPQL.equals(jpql)) {
                BillType bt = (BillType) parameters.get("bt");
                Long rid = (Long) parameters.get("rid");
                Long afterId = (Long) parameters.get("id");
                double sum = 0.0;
                boolean any = false;
                for (Bill r : store.bills) {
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
            throw new IllegalArgumentException("Unexpected JPQL: " + jpql);
        }

        @Override
        public Double findSingleResultByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
            if (BillController.LATER_WRITE_OFFS_JPQL.equals(jpql)) {
                return null;
            }
            throw new IllegalArgumentException("Unexpected temporal JPQL: " + jpql);
        }

        @Override
        public List<Long> findLongList(String jpql, Map<String, Object> parameters) {
            Long bid = (Long) parameters.get("bid");
            Long afterId = (Long) parameters.get("afterId");
            @SuppressWarnings("unchecked")
            List<BillType> excludedTypes = (List<BillType>) parameters.get("receiptBillTypes");
            List<Long> ids = new ArrayList<>();
            for (Bill rb : store.bills) {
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
                }
                if (matches) {
                    ids.add(rb.getId());
                }
            }
            return ids;
        }
    }

    static class InMemoryBillItemFacade extends BillItemFacade {

        final SharedStore store;

        InMemoryBillItemFacade(SharedStore store) {
            this.store = store;
        }

        @Override
        public List<BillItem> findByJpql(String jpql) {
            List<BillItem> result = new ArrayList<>();
            String marker = "b.bill.id=";
            int idx = jpql.indexOf(marker);
            if (idx >= 0) {
                Long billId = Long.valueOf(jpql.substring(idx + marker.length()).trim());
                for (BillItem bi : store.items) {
                    if (!bi.isRetired() && bi.getBill() != null && billId.equals(bi.getBill().getId())) {
                        result.add(bi);
                    }
                }
            }
            return result;
        }

        @Override
        public void create(BillItem entity) {
            store.items.add(entity);
        }

        @Override
        public Double findSingleResultByJpql(String jpql, Map<String, Object> parameters) {
            if (parameters.containsKey("itemRefundIds")) {
                return null;
            }
            if (parameters.containsKey("ids")) {
                @SuppressWarnings("unchecked")
                List<Long> ids = (List<Long>) parameters.get("ids");
                double sum = 0.0;
                boolean any = false;
                for (Bill b : store.bills) {
                    if (b.getId() != null && ids.contains(b.getId())) {
                        sum += b.getNetTotal() + b.getVat();
                        any = true;
                    }
                }
                return any ? sum : null;
            }
            return sumItems(parameters, null);
        }

        @Override
        public Double findSingleResultByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
            return sumItems(parameters, (Date) parameters.get("at"));
        }

        private Double sumItems(Map<String, Object> parameters, Date afterAt) {
            Bill ref = (Bill) parameters.get("rB");
            @SuppressWarnings("unchecked")
            List<BillTypeAtomic> btas = (List<BillTypeAtomic>) parameters.get("btas");
            double sum = 0.0;
            boolean any = false;
            for (BillItem bi : store.items) {
                Date itemAt = bi.getCreatedAt() != null ? bi.getCreatedAt()
                        : (bi.getBill() == null ? null : bi.getBill().getCreatedAt());
                if (!bi.isRetired()
                        && bi.getReferenceBill() != null
                        && ref.getId().equals(bi.getReferenceBill().getId())
                        && bi.getBill() != null
                        && btas.contains(bi.getBill().getBillTypeAtomic())
                        && (afterAt == null || (itemAt != null && itemAt.after(afterAt)))) {
                    sum += bi.getNetValue();
                    any = true;
                }
            }
            return any ? sum : null;
        }
    }

    static class StubBilledBillFacade extends BilledBillFacade {

        final List<Boolean> cancelledStateAtEdit = new ArrayList<>();

        @Override
        public void edit(BilledBill entity) {
            cancelledStateAtEdit.add(entity.isCancelled());
        }
    }

    static class StubCancelledBillFacade extends CancelledBillFacade {

        final SharedStore store;

        StubCancelledBillFacade(SharedStore store) {
            this.store = store;
        }

        @Override
        public void create(CancelledBill entity) {
            if (entity.getId() == null) {
                entity.setId(store.nextId++);
            }
            store.bills.add(entity);
        }
    }

    static class StubBillFeeFacade extends BillFeeFacade {

        @Override
        public List<BillFee> findByJpql(String jpql) {
            return Collections.emptyList();
        }
    }

    static class StubBillNumberGenerator extends BillNumberGenerator {

        @Override
        public String departmentBillNumberGenerator(Department dep, BillType billType,
                BillClassType billClassType, BillNumberSuffix billNumberSuffix) {
            return "DEPT-CAN-1";
        }

        @Override
        public String institutionBillNumberGenerator(Institution ins, BillType billType,
                BillClassType billClassType, BillNumberSuffix billNumberSuffix) {
            return "INS-CAN-1";
        }
    }

    static class StubCashTransactionBean extends CashTransactionBean {

        @Override
        public WebUser saveBillCashOutTransaction(Bill bill, WebUser webUser) {
            return webUser;
        }
    }

    static class StubPaymentService extends PaymentService {

        @Override
        public List<Payment> createPaymentsForCancelling(Bill cancellationBill) {
            return Collections.emptyList();
        }
    }

    static class StubClaimService extends CreditCompanyClaimService {

        @Override
        public void reverseSettlement(Bill settlementBill, WebUser user) {
        }
    }

    private CreditCompanyBillSearch createSearchBean(SharedStore store, StubBilledBillFacade billedFacade,
            CreditBean creditBean, InMemoryBillFacade bf, InMemoryBillItemFacade bif) {
        CreditCompanyBillSearch search = new CreditCompanyBillSearch();
        Institution ins = new Institution();
        ins.setId(1L);
        Department dept = new Department();
        dept.setId(1L);
        dept.setInstitution(ins);
        WebUser user = new WebUser();
        user.setId(1L);

        SessionController sc = new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                return user;
            }

            @Override
            public Department getDepartment() {
                return dept;
            }

            @Override
            public Institution getInstitution() {
                return ins;
            }
        };

        search.setSessionController(sc);
        search.setCancelledBillFacade(new StubCancelledBillFacade(store));
        search.setBilledBillFacade(billedFacade);
        search.setBillItemFacede(bif);
        search.setBillFeeFacade(new StubBillFeeFacade());
        search.setBillFacade(bf);
        search.setBillNumberBean(new StubBillNumberGenerator());
        search.setCashTransactionBean(new StubCashTransactionBean());
        search.paymentService = new StubPaymentService();
        try {
            java.lang.reflect.Field claimField = CreditCompanyBillSearch.class.getDeclaredField("creditCompanyClaimService");
            claimField.setAccessible(true);
            claimField.set(search, new StubClaimService());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        search.setCreditBean(creditBean);
        return search;
    }

    private static void registerPatientReceiptPayment(SharedStore store, BilledBill receipt) {
        Payment p = new Payment();
        p.setBill(receipt);
        store.payments.add(p);
    }

    private static BilledBill patientReceipt(long id, Bill opd, double amount, Date at) {
        BilledBill r = new BilledBill();
        r.setId(id);
        r.setBillType(BillType.CashRecieveBill);
        r.setBillTypeAtomic(BillTypeAtomic.CREDIT_SETTLE_FOR_OPD_SERVICES_BY_PATIENT);
        r.setPaymentMethod(PaymentMethod.Cash);
        r.setReferenceBill(opd);
        r.setTotal(amount);
        r.setNetTotal(amount);
        r.setPaidAmount(amount);
        r.setCreatedAt(at);
        return r;
    }

    @Test
    void cancellingPatientReceiptRecountsOpdBalanceAndKeepsLaterReceiptReprintConstant() {
        SharedStore store = new SharedStore();
        InMemoryBillFacade bf = new InMemoryBillFacade(store);
        InMemoryBillItemFacade bif = new InMemoryBillItemFacade(store);
        StubBilledBillFacade billedFacade = new StubBilledBillFacade();

        java.util.concurrent.atomic.AtomicBoolean requireCancelledOnRecount = new java.util.concurrent.atomic.AtomicBoolean(false);
        CreditBean creditBean = new CreditBean() {
            @Override
            public Bill recountCreditSettlementsOfBill(Long billId, Double cashPaid) {
                if (requireCancelledOnRecount.get()) {
                    assertTrue(billedFacade.cancelledStateAtEdit.contains(Boolean.TRUE),
                            "Receipt must be marked cancelled before recounting");
                }
                store.recountCalls++;
                return super.recountCreditSettlementsOfBill(billId, cashPaid);
            }
        };
        creditBean.setBillFacade(bf);
        creditBean.setBillItemFacade(bif);

        BillController bc = new BillController();
        bc.setBillFacade(bf);
        bc.setBillItemFacade(bif);
        bc.setCreditBean(creditBean);

        Bill opd = new BilledBill();
        opd.setId(1L);
        opd.setTotal(1000.0);
        opd.setNetTotal(1000.0);
        BilledBill r1 = patientReceipt(10L, opd, 100.0, new Date(1000L));
        BilledBill r2 = patientReceipt(20L, opd, 200.0, new Date(2000L));
        store.bills.add(opd);
        store.bills.add(r1);
        store.bills.add(r2);
        registerPatientReceiptPayment(store, r1);
        registerPatientReceiptPayment(store, r2);

        // Step 1: initial recount after R1 (100) + R2 (200) -> paid=300, balance=700, R2 reprint=700.
        creditBean.recountCreditSettlementsOfBill(opd.getId(), null);
        assertEquals(300.0, opd.getPaidAmount(), 0.0001);
        assertEquals(700.0, opd.getBalance(), 0.0001);
        assertEquals(700.0, bc.receiptBalanceAsAt(r2), 0.0001);

        // Step 2: cancel R1 via CreditCompanyBillSearch.cancelBill().
        CreditCompanyBillSearch search = createSearchBean(store, billedFacade, creditBean, bf, bif);
        search.setBill(r1);
        search.setComment("wrong receipt");
        requireCancelledOnRecount.set(true);
        search.cancelBill();
        requireCancelledOnRecount.set(false);

        assertTrue(r1.isCancelled());
        assertEquals(200.0, opd.getPaidAmount(), 0.0001);
        assertEquals(200.0, opd.getSettledAmountByPatient(), 0.0001);
        assertEquals(800.0, opd.getBalance(), 0.0001);
        assertEquals(700.0, bc.receiptBalanceAsAt(r2), 0.0001);

        // Step 3: company overpays (800) later -> live balance clamped at 0, R1/R2 still accurate.
        Bill companySettle = new BilledBill();
        companySettle.setId(300L);
        companySettle.setBillTypeAtomic(BillTypeAtomic.OPD_CREDIT_COMPANY_PAYMENT_RECEIVED);
        companySettle.setCreatedAt(new Date(3000L));
        BillItem companyItem = new BillItem();
        companyItem.setBill(companySettle);
        companyItem.setReferenceBill(opd);
        companyItem.setNetValue(800.0);
        companyItem.setCreatedAt(new Date(3000L));
        store.items.add(companyItem);
        creditBean.recountCreditSettlementsOfBill(opd.getId(), null);

        assertEquals(1000.0, opd.getPaidAmount(), 0.0001);
        assertEquals(0.0, opd.getBalance(), 0.0001);
        assertEquals(700.0, bc.receiptBalanceAsAt(r2), 0.0001);

        // Step 4 & 5: service refund (-50) after R2 -> live=bill - paid - refunds, R2 reprint stays 700.
        RefundBill serviceRefund = new RefundBill();
        serviceRefund.setId(400L);
        serviceRefund.setBillType(BillType.OpdBill);
        serviceRefund.setBilledBill(opd);
        serviceRefund.setNetTotal(-50.0);
        serviceRefund.setCreatedAt(new Date(4000L));
        store.bills.add(serviceRefund);
        creditBean.recountCreditSettlementsOfBill(opd.getId(), null);

        assertEquals(0.0, opd.getBalance(), 0.0001);
        assertEquals(-50.0, creditBean.calculateUnclampedOutstandingBalance(opd), 0.0001);
        assertEquals(700.0, bc.receiptBalanceAsAt(r2), 0.0001);
    }

    @Test
    void doesNotRecountHeaderReferenceTwiceWhenBillItemAlreadyReferencesSameBill() {
        SharedStore store = new SharedStore();
        InMemoryBillFacade bf = new InMemoryBillFacade(store);
        InMemoryBillItemFacade bif = new InMemoryBillItemFacade(store);
        StubBilledBillFacade billedFacade = new StubBilledBillFacade();

        CreditBean creditBean = new CreditBean() {
            @Override
            public Bill recountCreditSettlementsOfBill(Long billId, Double cashPaid) {
                store.recountCalls++;
                return null;
            }
        };
        creditBean.setBillFacade(bf);
        creditBean.setBillItemFacade(bif);

        CreditCompanyBillSearch search = createSearchBean(store, billedFacade, creditBean, bf, bif);
        Bill opd = new BilledBill();
        opd.setId(1L);
        BilledBill receipt = patientReceipt(10L, opd, 100.0, new Date(1000L));
        BillItem item = new BillItem();
        item.setReferenceBill(opd);

        search.recountDirectReferenceBillIfUnvisited(receipt, Collections.singletonList(item));
        assertEquals(0, store.recountCalls);
    }

    @Test
    void recountFailureShowsErrorMessageWithoutPropagating() {
        SharedStore store = new SharedStore();
        InMemoryBillFacade bf = new InMemoryBillFacade(store);
        InMemoryBillItemFacade bif = new InMemoryBillItemFacade(store);
        StubBilledBillFacade billedFacade = new StubBilledBillFacade();

        CreditBean failingCreditBean = new CreditBean() {
            @Override
            public Bill recountCreditSettlementsOfBill(Long billId, Double cashPaid) {
                throw new IllegalStateException("lock failed");
            }
        };

        CreditCompanyBillSearch search = createSearchBean(store, billedFacade, failingCreditBean, bf, bif);
        Bill opd = new BilledBill();
        opd.setId(1L);
        BilledBill receipt = patientReceipt(10L, opd, 100.0, new Date(1000L));

        search.recountDirectReferenceBillIfUnvisited(receipt, Collections.emptyList());
        assertTrue(faces.messages.stream().anyMatch(m -> m.contains("settled bill balance could not be updated")));
    }

    @Test
    void skipsDirectReferenceRecountForNonPatientSettlementReceipt() {
        SharedStore store = new SharedStore();
        InMemoryBillFacade bf = new InMemoryBillFacade(store);
        InMemoryBillItemFacade bif = new InMemoryBillItemFacade(store);
        StubBilledBillFacade billedFacade = new StubBilledBillFacade();

        CreditBean creditBean = new CreditBean() {
            @Override
            public Bill recountCreditSettlementsOfBill(Long billId, Double cashPaid) {
                store.recountCalls++;
                return null;
            }
        };
        CreditCompanyBillSearch search = createSearchBean(store, billedFacade, creditBean, bf, bif);
        Bill pharmacyBill = new BilledBill();
        pharmacyBill.setId(1L);
        pharmacyBill.setBillType(BillType.PharmacySale);
        BilledBill pharmacyCreditReceipt = new BilledBill();
        pharmacyCreditReceipt.setId(20L);
        pharmacyCreditReceipt.setBillType(BillType.CashRecieveBill);
        pharmacyCreditReceipt.setReferenceBill(pharmacyBill);

        search.recountDirectReferenceBillIfUnvisited(pharmacyCreditReceipt, Collections.emptyList());
        assertEquals(0, store.recountCalls);
    }

    @Test
    void cancellingLegacyOpdCashRecieveBillWithNullBillTypeAtomicTriggersRecount() {
        SharedStore store = new SharedStore();
        InMemoryBillFacade bf = new InMemoryBillFacade(store);
        InMemoryBillItemFacade bif = new InMemoryBillItemFacade(store);
        StubBilledBillFacade billedFacade = new StubBilledBillFacade();

        CreditBean creditBean = new CreditBean() {
            @Override
            public Bill recountCreditSettlementsOfBill(Long billId, Double cashPaid) {
                store.recountCalls++;
                return super.recountCreditSettlementsOfBill(billId, cashPaid);
            }
        };
        creditBean.setBillFacade(bf);
        creditBean.setBillItemFacade(bif);

        Bill opd = new BilledBill();
        opd.setId(1L);
        opd.setBillType(BillType.OpdBathcBill);
        opd.setTotal(1000.0);
        opd.setNetTotal(1000.0);

        // Pre-#26340 legacy OPD patient receipt: CashRecieveBill with null billTypeAtomic and no Payment row.
        BilledBill legacyReceipt = new BilledBill();
        legacyReceipt.setId(30L);
        legacyReceipt.setBillType(BillType.CashRecieveBill);
        legacyReceipt.setPaymentMethod(PaymentMethod.Cash);
        legacyReceipt.setReferenceBill(opd);
        legacyReceipt.setTotal(250.0);
        legacyReceipt.setNetTotal(250.0);
        legacyReceipt.setPaidAmount(250.0);
        legacyReceipt.setCreatedAt(new Date(1000L));

        store.bills.add(opd);
        store.bills.add(legacyReceipt);

        creditBean.recountCreditSettlementsOfBill(opd.getId(), null);
        assertEquals(250.0, opd.getPaidAmount(), 0.0001);
        assertEquals(750.0, opd.getBalance(), 0.0001);
        int recountsBeforeCancel = store.recountCalls;

        CreditCompanyBillSearch search = createSearchBean(store, billedFacade, creditBean, bf, bif);
        search.setBill(legacyReceipt);
        search.setComment("cancel legacy opd receipt");
        search.cancelBill();

        assertEquals(recountsBeforeCancel + 1, store.recountCalls);
        assertTrue(legacyReceipt.isCancelled());
        assertEquals(0.0, opd.getPaidAmount(), 0.0001);
        assertEquals(0.0, opd.getSettledAmountByPatient(), 0.0001);
        assertEquals(1000.0, opd.getBalance(), 0.0001);
    }
}
