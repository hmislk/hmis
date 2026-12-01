package com.divudi.bean.store;

import com.divudi.bean.common.BillBeanController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.PharmaceuticalBillItemFacade;
import com.divudi.core.util.CancellationBillCheck;
import com.divudi.ejb.BillNumberGenerator;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hardening tests for Store BHT return cancellation in {@link StoreBillSearch} (#26305).
 */
public class StoreBillSearchReturnBhtCancelTest {

    private static class TestStoreBillSearch extends StoreBillSearch {

        final List<String> errors = new ArrayList<>();
        final List<String> successes = new ArrayList<>();

        @Override
        void addErrorMessage(String message) {
            errors.add(message);
        }

        @Override
        void addSuccessMessage(String message) {
            successes.add(message);
        }
    }

    private static class RecordingBillFacade extends BillFacade {

        int claimResult = 1;
        int releaseResult = 1;
        boolean failOnCreate = false;
        boolean failOnEditCancelBill = false;
        final List<String> updateQueries = new ArrayList<>();
        final List<Bill> createdBills = new ArrayList<>();
        final List<Bill> editedBills = new ArrayList<>();

        @Override
        public int updateByJpql(String jpql, Map<String, Object> parameters) {
            updateQueries.add(jpql);
            if (jpql.contains("b.cancelled = true WHERE")) {
                return claimResult;
            }
            if (jpql.contains("b.cancelled = false WHERE")) {
                return releaseResult;
            }
            return 0;
        }

        @Override
        public void create(Bill entity) {
            if (failOnCreate) {
                throw new RuntimeException("simulated create failure");
            }
            entity.setId(900L);
            createdBills.add(entity);
        }

        @Override
        public void edit(Bill entity) {
            if (failOnEditCancelBill && entity instanceof RefundBill) {
                throw new RuntimeException("simulated reversal edit failure");
            }
            editedBills.add(entity);
        }

        @Override
        public Bill find(Object id) {
            return null;
        }
    }

    private static Department dept(long id) {
        Department d = new Department();
        d.setId(id);
        return d;
    }

    private static Institution inst(long id) {
        Institution i = new Institution();
        i.setId(id);
        return i;
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field f = StoreBillSearch.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static TestStoreBillSearch newHarness(RecordingBillFacade billFacade, Bill targetBill) throws Exception {
        TestStoreBillSearch search = new TestStoreBillSearch();
        Department loggedDept = dept(10L);
        Institution loggedInst = inst(20L);
        WebUser user = new WebUser();
        user.setId(1L);
        user.setDepartment(loggedDept);

        SessionController session = new SessionController() {
            @Override
            public Department getDepartment() {
                return loggedDept;
            }

            @Override
            public Institution getInstitution() {
                return loggedInst;
            }

            @Override
            public WebUser getLoggedUser() {
                return user;
            }
        };

        BillNumberGenerator numberGen = new BillNumberGenerator() {
            @Override
            public String institutionBillNumberGenerator(Department dep, BillType billType, BillClassType billClassType, BillNumberSuffix billNumberSuffix) {
                return "RETCAN-DEPT-1";
            }

            @Override
            public String institutionBillNumberGenerator(Institution ins, BillType billType, BillClassType billClassType, BillNumberSuffix billNumberSuffix) {
                return "RETCAN-INS-1";
            }
        };

        PharmaceuticalBillItemFacade phFacade = new PharmaceuticalBillItemFacade() {
            @Override
            public List<PharmaceuticalBillItem> findByJpql(String jpql) {
                return Collections.emptyList();
            }
        };

        BillBeanController billBean = new BillBeanController() {
            @Override
            public void refreshSurgeryHeaderAfterChildChange(Bill header) {
                // No-op in unit tests.
            }
        };

        setField(search, "billFacade", billFacade);
        setField(search, "sessionController", session);
        setField(search, "billNumberBean", numberGen);
        setField(search, "pharmaceuticalBillItemFacade", phFacade);
        setField(search, "billBean", billBean);
        setField(search, "bill", targetBill);
        return search;
    }

    private static Bill activeStoreReturnBill() {
        RefundBill bill = new RefundBill();
        bill.setId(100L);
        bill.setDepartment(dept(10L));
        bill.setBillType(BillType.StoreBhtPre);
        bill.setBillTypeAtomic(BillTypeAtomic.DIRECT_ISSUE_STORE_INWARD_RETURN);
        PatientEncounter encounter = new PatientEncounter();
        encounter.setPaymentFinalized(false);
        bill.setPatientEncounter(encounter);
        return bill;
    }

    @Test
    public void refusesCancellationBillInstanceOrAtomicCategory() throws Exception {
        RecordingBillFacade facade = new RecordingBillFacade();
        CancelledBill cancellation = new CancelledBill();
        cancellation.setId(55L);
        cancellation.setDepartment(dept(10L));

        TestStoreBillSearch search = newHarness(facade, cancellation);
        search.pharmacyReturnBhtCancel();

        assertEquals(Collections.singletonList(CancellationBillCheck.MESSAGE), search.errors);
        assertTrue(facade.updateQueries.isEmpty());
        assertTrue(facade.createdBills.isEmpty());

        Bill atomicCancel = new BilledBill();
        atomicCancel.setId(56L);
        atomicCancel.setDepartment(dept(10L));
        atomicCancel.setBillTypeAtomic(BillTypeAtomic.DIRECT_ISSUE_STORE_INWARD_CANCELLATION);
        TestStoreBillSearch search2 = newHarness(facade, atomicCancel);
        assertNull(search2.navigateToCancelStoreReturnDirectIssueToInpatients());
        assertEquals(Collections.singletonList(CancellationBillCheck.MESSAGE), search2.errors);
    }

    @Test
    public void atomicClaimBlocksRepeatedOrConcurrentCancel() throws Exception {
        RecordingBillFacade facade = new RecordingBillFacade();
        facade.claimResult = 0;
        Bill bill = activeStoreReturnBill();

        TestStoreBillSearch search = newHarness(facade, bill);
        search.pharmacyReturnBhtCancel();

        assertEquals(Collections.singletonList("Already Cancelled. Can not cancel again"), search.errors);
        assertTrue(facade.createdBills.isEmpty());
        assertFalse(search.isPrintPreview());
    }

    @Test
    public void refusesCheckedFinalizedAndRetiredReturnBills() throws Exception {
        RecordingBillFacade facade = new RecordingBillFacade();

        Bill checked = activeStoreReturnBill();
        checked.setCheckedBy(new WebUser());
        TestStoreBillSearch s1 = newHarness(facade, checked);
        s1.pharmacyReturnBhtCancel();
        assertTrue(s1.errors.get(0).contains("Checked Bill"));

        Bill finalized = activeStoreReturnBill();
        finalized.getPatientEncounter().setPaymentFinalized(true);
        TestStoreBillSearch s2 = newHarness(facade, finalized);
        s2.pharmacyReturnBhtCancel();
        assertTrue(s2.errors.get(0).contains("Already Discharge"));

        Bill retired = activeStoreReturnBill();
        retired.setRetired(true);
        TestStoreBillSearch s3 = newHarness(facade, retired);
        s3.pharmacyReturnBhtCancel();
        assertTrue(s3.errors.get(0).contains("Retired"));

        assertTrue(facade.updateQueries.isEmpty());
    }

    @Test
    public void happyPathClaimsCreatesCancelBillAndMarksPreview() throws Exception {
        RecordingBillFacade facade = new RecordingBillFacade();
        Bill bill = activeStoreReturnBill();

        TestStoreBillSearch search = newHarness(facade, bill);
        search.pharmacyReturnBhtCancel();

        assertTrue(search.errors.isEmpty());
        assertEquals(Collections.singletonList("Cancelled"), search.successes);
        assertTrue(bill.isCancelled());
        assertNotNull(bill.getCancelledBill());
        assertTrue(search.isPrintPreview());
        assertEquals(1, facade.updateQueries.size());
        assertEquals(1, facade.createdBills.size());
    }

    @Test
    public void earlyFailureReleasesClaimBeforeReversalStarts() throws Exception {
        RecordingBillFacade facade = new RecordingBillFacade();
        facade.failOnCreate = true;
        Bill bill = activeStoreReturnBill();

        TestStoreBillSearch search = newHarness(facade, bill);
        search.pharmacyReturnBhtCancel();

        assertFalse(bill.isCancelled());
        assertFalse(search.isPrintPreview());
        assertEquals(2, facade.updateQueries.size());
        assertTrue(facade.updateQueries.get(1).contains("b.cancelled = false"));
        assertTrue(search.errors.get(0).contains("Nothing was changed"));
    }

    @Test
    public void partWayFailureKeepsClaimLockedAfterReversalStarts() throws Exception {
        RecordingBillFacade facade = new RecordingBillFacade();
        facade.failOnEditCancelBill = true;
        Bill bill = activeStoreReturnBill();

        TestStoreBillSearch search = newHarness(facade, bill);
        search.pharmacyReturnBhtCancel();

        assertTrue(bill.isCancelled());
        assertFalse(search.isPrintPreview());
        assertEquals(1, facade.updateQueries.size());
        assertTrue(search.errors.get(0).contains("failed part-way"));
    }

    @Test
    public void reportsErrorWhenDepartmentContextMissingOrMismatched() throws Exception {
        RecordingBillFacade facade = new RecordingBillFacade();

        Bill missingBillDept = activeStoreReturnBill();
        missingBillDept.setDepartment(null);
        TestStoreBillSearch s1 = newHarness(facade, missingBillDept);
        s1.pharmacyReturnBhtCancel();
        assertEquals(
                Collections.singletonList("Billed or logged department is not available. Can not cancel"),
                s1.errors);

        Bill missingSessionDept = activeStoreReturnBill();
        TestStoreBillSearch s2 = newHarness(facade, missingSessionDept);
        setField(s2, "sessionController", new SessionController() {
            @Override
            public Department getDepartment() {
                return null;
            }
        });
        s2.pharmacyReturnBhtCancel();
        assertEquals(
                Collections.singletonList("Billed or logged department is not available. Can not cancel"),
                s2.errors);

        Bill mismatchedDept = activeStoreReturnBill();
        mismatchedDept.setDepartment(dept(99L));
        TestStoreBillSearch s3 = newHarness(facade, mismatchedDept);
        s3.pharmacyReturnBhtCancel();
        assertEquals(
                Collections.singletonList("Billed Department Is Defferent than Logged Department"),
                s3.errors);

        assertTrue(facade.updateQueries.isEmpty());
        assertTrue(facade.createdBills.isEmpty());
    }
}
