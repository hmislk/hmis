package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.ejb.BillNumberGenerator;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The cancel page reads the disposal issue again from the database before it changes anything. */
class DisposalIssueCancelTest {

    private final RecordingFacesContext facesContext = new RecordingFacesContext();
    private final Department department = new Department();
    private final WebUser user = new WebUser();
    /** The row in the database. */
    private Bill stored;
    private List<Bill> returnsInDatabase = Collections.emptyList();
    private final List<Bill> created = new ArrayList<>();

    @BeforeEach
    void setUp() {
        facesContext.install();
        department.setId(10L);
        user.setDepartment(department);
        stored = issue();
    }

    @AfterEach
    void tearDown() {
        facesContext.uninstall();
    }

    private Bill issue() {
        Bill b = new PreBill();
        b.setId(1L);
        b.setBillType(BillType.PharmacyIssue);
        b.setBillTypeAtomic(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE);
        b.setDepartment(department);
        return b;
    }

    /** A cancel page. */
    private PharmacyBillSearch openCancelPage() throws Exception {
        PharmacyBillSearch page = new PharmacyBillSearch();
        set(page, "bill", issue());
        set(page, "comment", "reason");
        set(page, "sessionController", new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                return user;
            }

            @Override
            public Department getDepartment() {
                return department;
            }
        });
        set(page, "configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return defaultValue;
            }
        });
        set(page, "billNumberBean", new BillNumberGenerator() {
            @Override
            public String institutionBillNumberGenerator(Department dep, BillType billType, BillClassType billClassType, BillNumberSuffix suffix) {
                return "C1";
            }
        });
        set(page, "billFacade", new BillFacade() {
            @Override
            public void create(Bill b) {
                b.setId(100L + created.size());
                created.add(b);
            }

            @Override
            public void edit(Bill b) {
                if (Long.valueOf(1L).equals(b.getId())) {
                    stored = b;
                }
            }

            @Override
            public Bill find(Object id) {
                return new CancelledBill();
            }

            @Override
            public Bill findWithoutCache(Object id) {
                return Long.valueOf(1L).equals(id) ? stored : null;
            }

            @Override
            public List<Bill> findByJpql(String jpql, Map<String, Object> parameters) {
                return returnsInDatabase;
            }
        });
        return page;
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field f = PharmacyBillSearch.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    @Test
    void stateOfTheStoredBillIsChecked() throws Exception {
        PharmacyBillSearch first = openCancelPage();
        PharmacyBillSearch second = openCancelPage();

        first.cancelBill();
        assertTrue(first.isPrintPreview());
        assertEquals(1, created.size());
        Bill cancellation = stored.getCancelledBill();

        second.cancelBill();
        assertFalse(second.isPrintPreview());
        assertTrue(second.getBill().isCancelled());
        assertEquals(1, created.size());
        assertEquals(cancellation, stored.getCancelledBill());
    }

    @Test
    void storedReturnIsChecked() throws Exception {
        PharmacyBillSearch page = openCancelPage();
        returnsInDatabase = Collections.singletonList(new RefundBill());

        page.cancelBill();

        assertFalse(page.isPrintPreview());
        assertTrue(created.isEmpty());
        assertNull(stored.getCancelledBill());
    }
}
