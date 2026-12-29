package com.divudi.bean.opd;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.cashTransaction.DrawerController;
import com.divudi.bean.common.BillBeanController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.BillFeeBundleEntry;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillEntry;
import com.divudi.core.entity.UserPreference;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression test for #27473: an unexpected error during OPD bill settlement
 * must retire incomplete bills/items before payment creation, and must not
 * retire already-paid bills if a post-payment step fails.
 */
public class OpdBillSettleFailureTest {

    private static void inject(Object target, String fieldName, Object value) throws Exception {
        Field f = OpdBillController.class.getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static OpdBillController setupController(
            Bill singleBill,
            BillItem singleItem,
            Bill batchBill,
            boolean throwInCalculation,
            boolean throwAfterPayment) throws Exception {
        Department dept = new Department();
        dept.setId(1L);
        WebUser user = new WebUser();
        user.setId(2L);
        UserPreference pref = new UserPreference();
        pref.setPartialPaymentOfOpdBillsAllowed(false);

        OpdBillController c = new OpdBillController() {
            @Override
            public boolean savePatient() {
                return true;
            }

            @Override
            Bill saveBill(Department bt, Bill newBill) {
                return singleBill;
            }

            @Override
            void saveBatchBill() {
                setBatchBill(batchBill);
            }

            @Override
            public void createPaymentsForBills(Bill b, List<BillEntry> billEntrys) {
                Payment p = new Payment();
                p.setId(900L);
                setPayments(new ArrayList<>(Collections.singletonList(p)));
            }

            @Override
            void earnLoyaltyPointsForSettledBills() {
                if (throwAfterPayment) {
                    throw new IllegalStateException("post-payment failure");
                }
            }
        };

        BillEntry entry = new BillEntry();
        singleItem.setBill(singleBill);
        entry.setBillItem(singleItem);
        c.setLstBillEntries(new ArrayList<>(Collections.singletonList(entry)));

        inject(c, "configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return "One OPD Bill For All Departments and Categories".equals(key);
            }
        });
        inject(c, "sessionController", new SessionController() {
            @Override
            public Department getDepartment() {
                return dept;
            }

            @Override
            public WebUser getLoggedUser() {
                return user;
            }

            @Override
            public UserPreference getApplicationPreference() {
                return pref;
            }
        });
        inject(c, "billBean", new BillBeanController() {
            @Override
            public BillItem saveBillItem(Bill b, BillEntry e, WebUser u) {
                return singleItem;
            }

            @Override
            public void calculateBillItemsForOpdBill(
                    Bill bill, List<BillEntry> billEntries, List<BillFeeBundleEntry> billFeeBundleEntrys) {
                if (throwInCalculation) {
                    throw new NullPointerException("missing fee selection");
                }
            }

            @Override
            public void checkBillItemFeesInitiated(Bill b) {
            }
        });
        inject(c, "serviceSessionBean", new com.divudi.bean.common.ServiceSessionFunctions() {
            @Override
            public com.divudi.core.entity.BillSession createBillSession(BillItem billItem) {
                return null;
            }
        });
        inject(c, "billFacade", new BillFacade() {
            @Override
            public void edit(Bill entity) {
            }
        });
        inject(c, "billItemFacade", new BillItemFacade() {
            @Override
            public void edit(BillItem entity) {
            }
        });
        inject(c, "drawerController", new DrawerController() {
            @Override
            public void updateDrawerForIns(List<Payment> payments) {
            }
        });
        return c;
    }

    @Test
    public void errorInValueCalculationRetiresBillsAndItemsAndShowsError() throws Exception {
        Bill singleBill = new BilledBill();
        singleBill.setId(10L);
        BillItem singleItem = new BillItem();
        singleItem.setId(11L);
        Bill batchBill = new BilledBill();
        batchBill.setId(12L);

        OpdBillController c = setupController(singleBill, singleItem, batchBill, true, false);
        RecordingFacesContext fc = new RecordingFacesContext() {
            {
                setCurrentInstance(this);
            }

            @Override
            public void release() {
                setCurrentInstance(null);
            }
        };
        boolean settled;
        try {
            settled = c.settleBillAfterDeposit(null);
        } finally {
            fc.release();
        }

        assertFalse(settled);
        assertTrue(singleBill.isRetired());
        assertTrue(singleItem.isRetired());
        assertFalse(fc.messages.isEmpty());
    }

    @Test
    public void errorAfterPaymentsSavedDoesNotRetirePaidBillOrPayments() throws Exception {
        Bill singleBill = new BilledBill();
        singleBill.setId(20L);
        BillItem singleItem = new BillItem();
        singleItem.setId(21L);
        Bill batchBill = new BilledBill();
        batchBill.setId(22L);

        OpdBillController c = setupController(singleBill, singleItem, batchBill, false, true);
        RecordingFacesContext fc = new RecordingFacesContext() {
            {
                setCurrentInstance(this);
            }

            @Override
            public void release() {
                setCurrentInstance(null);
            }
        };
        boolean settled;
        try {
            settled = c.settleBillAfterDeposit(null);
        } finally {
            fc.release();
        }

        assertFalse(settled);
        assertFalse(singleBill.isRetired());
        assertFalse(singleItem.isRetired());
        assertFalse(batchBill.isRetired());
        assertFalse(c.getPayments().get(0).isRetired());
        assertFalse(fc.messages.isEmpty());
    }
}
