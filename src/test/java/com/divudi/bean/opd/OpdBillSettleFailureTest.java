package com.divudi.bean.opd;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.BillBeanController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.BillFeeBundleEntry;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillComponent;
import com.divudi.core.entity.BillEntry;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.Service;
import com.divudi.core.entity.UserPreference;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.facade.BillComponentFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.PatientInvestigationFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.service.DepartmentResolver;
import com.divudi.service.PatientDepositTake;
import com.divudi.service.StaffService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression test for #27473: after an unexpected error, an OPD bill without a saved payment is
 * retired and can be settled again, and a bill with a saved payment stays.
 */
public class OpdBillSettleFailureTest {

    private enum Step { NONE, ITEM_FEES, CALCULATION, BATCH_BILL, PAYMENT, AFTER_PAYMENT, SPLIT_PAYMENT }

    private static final String ONE_BILL = "One OPD Bill For All Departments and Categories";
    private static final String PER_DEPARTMENT = "One OPD Bill For Each Department";

    private Step failAt = Step.NONE;
    private String billMode = ONE_BILL;
    /** The retire of these rows fails: all rows of a type, or one row. */
    private String failingWrite = "";
    private long failingInvestigation = 0;
    private int payments = 0;
    private boolean investigationQueryFails = false;
    private final List<Payment> createdPayments = new ArrayList<>();
    private double staffCredit = 0;
    /** Payments in the database; -1 makes the query fail. */
    private long savedPayments = 0;
    private int calculations = 0;
    private int failingCalculation = 1;
    private long nextId = 100;
    /** Rows written with retired=true, at the time of the write. */
    private final Set<String> retiredRows = new TreeSet<>();
    private final List<Bill> createdBills = new ArrayList<>();
    private Controller c;

    private static void inject(Object target, String fieldName, Object value) throws Exception {
        Field f = OpdBillController.class.getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(target, value);
    }

    private void failOn(Step step) {
        if (failAt == step) {
            throw new IllegalStateException("test error at " + step);
        }
    }

    private void written(String type, Long id, boolean retired) {
        assertNotNull(id, type + " written without an id");
        if (retired && type.equals(failingWrite)) {
            throw new IllegalStateException("test error at the write of " + type);
        }
        if (retired) {
            retiredRows.add(type + id);
        }
    }

    private class Controller extends OpdBillController {

        @Override
        public boolean savePatient() {
            return true;
        }

        @Override
        Bill saveBill(Department bt, Bill newBill, boolean perDepartmentNumber) {
            newBill.setId(nextId++);
            createdBills.add(newBill);
            return newBill;
        }

        @Override
        void saveBatchBill() {
            Bill b = new BilledBill();
            b.setId(nextId++);
            setBatchBill(b);
            failOn(Step.BATCH_BILL);
        }

        @Override
        public void createPaymentsForBills(Bill b, List<BillEntry> billEntrys) {
            payments++;
            failOn(Step.PAYMENT);
            if (failAt == Step.SPLIT_PAYMENT) {
                super.createPayment(b, PaymentMethod.MultiplePaymentMethods);
            }
            savedPayments = 1;
            setPayments(new ArrayList<>(Collections.singletonList(new Payment())));
            failOn(Step.AFTER_PAYMENT);
        }
    }

    private static BillEntry entry(Department d) {
        Item item = new Service();
        item.setDepartment(d);
        BillItem bi = new BillItem();
        bi.setItem(item);
        BillEntry e = new BillEntry();
        e.setBillItem(bi);
        e.setLstBillFees(new ArrayList<>(Collections.singletonList(new BillFee())));
        e.setLstBillComponents(new ArrayList<>(Collections.singletonList(new BillComponent())));
        return e;
    }

    private static Department department(long id) {
        Department d = new Department();
        d.setId(id);
        return d;
    }

    @BeforeEach
    public void setUp() throws Exception {
        c = new Controller();
        c.setLstBillEntries(new ArrayList<>(Arrays.asList(entry(department(1)), entry(department(2)))));
        inject(c, "configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return billMode.equals(key);
            }
        });
        inject(c, "sessionController", new SessionController() {
            @Override
            public Department getDepartment() {
                return department(1);
            }

            @Override
            public WebUser getLoggedUser() {
                return new WebUser();
            }

            @Override
            public UserPreference getApplicationPreference() {
                return new UserPreference();
            }
        });
        inject(c, "departmentResolver", new DepartmentResolver() {
            @Override
            public Department resolvePerformingDepartment(Department billing, Item item) {
                return item.getDepartment();
            }
        });
        inject(c, "billBean", new BillBeanController() {
            @Override
            public BillItem saveBillItem(Bill b, BillEntry e, WebUser u) {
                BillItem bi = e.getBillItem();
                bi.setBill(b);
                if (bi.getId() == null) {
                    bi.setId(nextId++);
                }
                e.getLstBillComponents().get(0).setId(nextId++);
                e.getLstBillFees().get(0).setId(nextId++);
                failOn(Step.ITEM_FEES);
                return bi;
            }

            @Override
            public BillItem saveBillItemForOpdBill(Bill b, BillEntry e, WebUser u, List<BillFeeBundleEntry> l) {
                return saveBillItem(b, e, u);
            }

            @Override
            public void calculateBillItemsForOpdBill(Bill b, List<BillEntry> l, List<BillFeeBundleEntry> f) {
                calculations++;
                if (calculations == failingCalculation) {
                    failOn(Step.CALCULATION);
                }
            }

            @Override
            public void checkBillItemFeesInitiated(Bill b) {
            }
        });
        inject(c, "billFacade", new BillFacade() {
            @Override
            public void edit(Bill b) {
                written("bill", b.getId(), b.isRetired());
            }
        });
        inject(c, "billItemFacade", new BillItemFacade() {
            @Override
            public void edit(BillItem bi) {
                assertTrue(bi.getBillFees().isEmpty(), "the edit of the item must not cascade to old fee rows");
                written("item", bi.getId(), bi.isRetired());
            }
        });
        inject(c, "billFeeFacade", new BillFeeFacade() {
            @Override
            public void edit(BillFee bf) {
                written("fee", bf.getId(), bf.isRetired());
            }
        });
        inject(c, "billComponentFacade", new BillComponentFacade() {
            @Override
            public void edit(BillComponent bc) {
                written("component", bc.getId(), bc.isRetired());
            }
        });
        inject(c, "patientInvestigationFacade", new PatientInvestigationFacade() {
            @Override
            public Long countByJpql(String jpql, Map params) {
                if (investigationQueryFails) {
                    throw new IllegalStateException("test error in the investigation query");
                }
                return 2L;
            }

            @Override
            public List<PatientInvestigation> findByJpql(String jpql, Map<String, Object> params) {
                List<PatientInvestigation> l = new ArrayList<>();
                for (long n = 1; n <= 2; n++) {
                    PatientInvestigation pi = new PatientInvestigation();
                    pi.setId(((BillItem) params.get("bi")).getId() * 10 + n);
                    l.add(pi);
                }
                return l;
            }

            @Override
            public void edit(PatientInvestigation pi) {
                if (pi.getId() % 10 == failingInvestigation) {
                    throw new IllegalStateException("test error at the write of an investigation");
                }
                written("investigation", pi.getId(), pi.isRetired());
            }
        });
        inject(c, "paymentFacade", new PaymentFacade() {
            @Override
            public Long countByJpql(String jpql, Map params) {
                if (savedPayments < 0) {
                    throw new IllegalStateException("test error in the payment query");
                }
                assertTrue(jpql.contains("p.bill=:b"), jpql);
                assertTrue(jpql.contains("p.retired=false"), jpql);
                assertSame(c.getBatchBill(), params.get("b"));
                return savedPayments;
            }

            @Override
            public void create(Payment p) {
                if (failAt == Step.SPLIT_PAYMENT) {
                    throw new IllegalStateException("test error at the split payment");
                }
                createdPayments.add(p);
            }
        });
    }

    private String settleWithError(PatientDepositTake take) {
        RecordingFacesContext fc = new RecordingFacesContext() {
            {
                setCurrentInstance(this);
            }

            @Override
            public void release() {
                setCurrentInstance(null);
            }
        };
        try {
            assertFalse(c.settleBillAfterDeposit(take));
            assertEquals(1, fc.messages.size());
            return fc.messages.get(0);
        } finally {
            fc.release();
        }
    }

    private long retired(String type) {
        return retiredRows.stream().filter(r -> r.startsWith(type)).count();
    }

    private void assertAllRetiredAndEntriesNew(int bills, int items) {
        assertEquals(bills, retired("bill"));
        assertEquals(items, retired("item"));
        assertEquals(items, retired("fee"));
        assertEquals(items, retired("component"));
        assertEquals(2 * items, retired("investigation"));
        assertNull(c.getBatchBill());
        assertTrue(c.getBills().isEmpty());
        for (BillEntry e : c.getLstBillEntries()) {
            assertNull(e.getBillItem().getId());
            assertFalse(e.getBillItem().isRetired());
            assertNull(e.getLstBillFees().get(0).getId());
            assertFalse(e.getLstBillFees().get(0).isRetired());
            assertNull(e.getLstBillComponents().get(0).getId());
        }
    }

    @Test
    public void errorInCalculationRetiresTheBillAndTheSecondSettleSavesNewRows() {
        failAt = Step.CALCULATION;
        assertTrue(settleWithError(null).contains(OpdBillController.SETTLE_NOT_SAVED_MESSAGE));
        assertAllRetiredAndEntriesNew(1, 2);

        // The next settle gets past the saves with new ids, and its rows are not retired.
        Set<String> retiredBefore = new TreeSet<>(retiredRows);
        failAt = Step.AFTER_PAYMENT;
        settleWithError(null);
        assertEquals(retiredBefore, retiredRows);
        for (BillEntry e : c.getLstBillEntries()) {
            assertNotNull(e.getBillItem().getId());
            assertFalse(retiredRows.contains("item" + e.getBillItem().getId()));
            assertFalse(e.getBillItem().isRetired());
        }
    }

    @Test
    public void errorWhileTheFirstItemIsSavedRetiresThatItem() {
        failAt = Step.ITEM_FEES;
        settleWithError(null);
        assertAllRetiredAndEntriesNew(1, 1);
    }

    @Test
    public void errorInTheSecondDepartmentRetiresTheBillsOfBothDepartments() {
        billMode = PER_DEPARTMENT;
        failAt = Step.CALCULATION;
        failingCalculation = 2;
        settleWithError(null);
        assertEquals(2, createdBills.size());
        assertAllRetiredAndEntriesNew(2, 2);
    }

    @Test
    public void paidBatchBillOfThePatientBeforeIsNotTouched() {
        Bill before = new BilledBill();
        before.setId(1L);
        c.setBatchBill(before);
        c.setPayments(new ArrayList<>(Collections.singletonList(new Payment())));
        failAt = Step.CALCULATION;
        settleWithError(null);
        assertFalse(before.isRetired());
        assertFalse(retiredRows.contains("bill1"));
        assertAllRetiredAndEntriesNew(1, 2);
    }

    @Test
    public void errorBeforeThePaymentRetiresTheBatchBillAndLetsTheDepositBeGivenBack() {
        PatientDepositTake take = new PatientDepositTake(null, 100, 500, 400, 0);
        failAt = Step.PAYMENT;
        settleWithError(take);
        assertAllRetiredAndEntriesNew(2, 2);
        assertTrue(take.canGiveBack());
    }

    @Test
    public void errorWhileTheBatchBillIsSavedRetiresIt() {
        failAt = Step.BATCH_BILL;
        settleWithError(null);
        assertAllRetiredAndEntriesNew(2, 2);
    }

    private void assertBillKept(PatientDepositTake take) {
        assertTrue(settleWithError(take).contains(OpdBillController.SETTLE_CHECK_BILL_MESSAGE));
        assertTrue(retiredRows.isEmpty());
        assertNotNull(c.getBatchBill());
        assertFalse(c.getBatchBill().isRetired());
        assertNotNull(c.getLstBillEntries().get(0).getBillItem().getId());
        assertFalse(take.canGiveBack());
    }

    @Test
    public void errorAfterThePaymentKeepsTheBillAndTheDeposit() {
        failAt = Step.AFTER_PAYMENT;
        assertBillKept(new PatientDepositTake(null, 100, 500, 400, 0));
    }

    @Test
    public void onePaymentInTheDatabaseKeepsTheBillAlsoWhenTheListIsNotSet() {
        savedPayments = 1;
        failAt = Step.PAYMENT;
        assertBillKept(new PatientDepositTake(null, 100, 500, 400, 0));
        assertTrue(c.getPayments().isEmpty());
    }

    @Test
    public void errorInThePaymentQueryKeepsTheBill() {
        savedPayments = -1;
        failAt = Step.PAYMENT;
        assertBillKept(new PatientDepositTake(null, 100, 500, 400, 0));
    }

    @Test
    public void errorInOneRetireStillGivesTheDepositBackAndRetiresTheOtherRows() {
        for (String type : Arrays.asList("fee", "item", "bill")) {
            retiredRows.clear();
            failingWrite = type;
            PatientDepositTake take = new PatientDepositTake(null, 100, 500, 400, 0);
            failAt = Step.PAYMENT;
            assertTrue(settleWithError(take).contains(OpdBillController.SETTLE_CHECK_BILL_MESSAGE), type);
            assertTrue(take.canGiveBack(), type);
            assertNull(c.getBatchBill(), type);
            assertTrue(payments > 0, type);
            payments = 0;
            assertEquals(2, retired("component"), type);
            assertEquals(4, retired("investigation"), type);
            assertEquals("item".equals(type) ? 0 : 2, retired("item"), type);
            assertNull(c.getLstBillEntries().get(0).getBillItem().getId(), type);
        }
    }

    @Test
    public void errorInTheInvestigationQueryAsksTheUserToCheckTheBill() {
        investigationQueryFails = true;
        failAt = Step.PAYMENT;
        assertTrue(settleWithError(null).contains(OpdBillController.SETTLE_CHECK_BILL_MESSAGE));
        assertEquals(0, retired("investigation"));
        assertEquals(2, retired("item"));
        assertEquals(2, retired("bill"));
    }

    @Test
    public void errorInOneInvestigationStillRetiresTheOther() {
        failingInvestigation = 1;
        failAt = Step.PAYMENT;
        assertTrue(settleWithError(null).contains(OpdBillController.SETTLE_CHECK_BILL_MESSAGE));
        assertEquals(2, retired("investigation"));
        assertEquals(2, retired("item"));
    }

    private void splitPayment(PaymentMethod method, double value) throws Exception {
        inject(c, "staffBean", new StaffService() {
            @Override
            public void updateStaffCredit(Staff staff, double v) {
                staffCredit += v;
            }
        });
        Patient p = new Patient();
        p.setRunningBalance(500.0);
        inject(c, "patient", p);
        c.setPaymentMethod(PaymentMethod.MultiplePaymentMethods);
        ComponentDetail cd = new ComponentDetail();
        cd.setPaymentMethod(method);
        cd.setPaymentMethodData(new PaymentMethodData());
        cd.getPaymentMethodData().getPatient_deposit().setTotalValue(value);
        cd.getPaymentMethodData().getStaffCredit().setTotalValue(value);
        cd.getPaymentMethodData().getStaffCredit().setToStaff(new Staff());
        c.getPaymentMethodData().getPaymentMethodMultiple().setMultiplePaymentMethodComponentDetails(
                new ArrayList<>(Collections.singletonList(cd)));
    }

    @Test
    public void splitPaymentThatIsNotSavedChangesNoBalance() throws Exception {
        failAt = Step.SPLIT_PAYMENT;
        for (PaymentMethod m : Arrays.asList(PaymentMethod.PatientDeposit, PaymentMethod.OnCall)) {
            splitPayment(m, 100);
            assertTrue(settleWithError(null).contains(OpdBillController.SETTLE_NOT_SAVED_MESSAGE));
            assertEquals(500.0, c.getPatient().getRunningBalance());
            assertEquals(0, staffCredit);
        }
    }
}
