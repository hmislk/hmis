package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.BillBeanController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.PharmacyBean;
import com.divudi.service.BillService;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Regression test for #27310: cancelling an inpatient request issue must copy the
 * original issue's pre-cancel forwardReferenceBill (surgery header) onto the
 * cancellation bill rather than reading it after reAddToStock overwrites it.
 */
public class InpatientIssueCancelForwardRefTest {

    private static void inject(Object target, String fieldName, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static Bill runCancel(Bill surgeryHeader) throws Exception {
        Department dept = new Department();
        dept.setId(10L);
        WebUser user = new WebUser();
        user.setId(20L);

        PatientEncounter encounter = new PatientEncounter();
        encounter.setPaymentFinalized(false);

        Bill issue = new PreBill();
        issue.setId(100L);
        issue.setBillType(BillType.PharmacyBhtPre);
        issue.setBillTypeAtomic(BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE);
        issue.setDepartment(dept);
        issue.setPatientEncounter(encounter);
        issue.setForwardReferenceBill(surgeryHeader);

        CancelledBill cancelBill = new CancelledBill();
        cancelBill.setId(200L);

        List<Bill> refreshedHeaders = new ArrayList<>();

        PharmacyBillSearch controller = new PharmacyBillSearch();
        inject(controller, "sessionController", new SessionController() {
            @Override
            public Department getDepartment() {
                return dept;
            }

            @Override
            public WebUser getLoggedUser() {
                return user;
            }
        });
        inject(controller, "pharmacyBean", new PharmacyBean() {
            @Override
            public Bill reAddToStock(Bill b, WebUser u, Department d, BillNumberSuffix s) {
                // Mirror production PharmacyBean.reAddToStock: overwrites issue.forwardReferenceBill.
                b.setForwardReferenceBill(cancelBill);
                return cancelBill;
            }
        });
        inject(controller, "billNumberBean", new BillNumberGenerator() {
            @Override
            public String departmentBillNumberGeneratorYearly(Department d, BillTypeAtomic bta) {
                return "CAN-001";
            }
        });
        inject(controller, "billFacade", new BillFacade() {
            @Override
            public void edit(Bill entity) {
            }
        });
        inject(controller, "billService", new BillService() {
            @Override
            public void createBillFinancialDetailsForPharmacyBill(Bill bill) {
            }
        });
        inject(controller, "billBean", new BillBeanController() {
            @Override
            public void refreshSurgeryHeaderAfterChildChange(Bill headerBill) {
                refreshedHeaders.add(headerBill);
            }
        });

        Method m = PharmacyBillSearch.class.getDeclaredMethod(
                "cancelPharmacyRequestIssueToBhtUnderLock", Bill.class, String.class);
        m.setAccessible(true);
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
            m.invoke(controller, issue, "cancel reason");
        } finally {
            fc.release();
        }

        assertSame(surgeryHeader, refreshedHeaders.get(0));
        return cancelBill;
    }

    @Test
    public void cancellationBillCopiesSurgeryHeaderFromBeforeReAddToStock() throws Exception {
        Bill surgeryHeader = new BilledBill();
        surgeryHeader.setId(50L);

        Bill cancelBill = runCancel(surgeryHeader);

        assertSame(surgeryHeader, cancelBill.getForwardReferenceBill());
        assertNotSame(cancelBill, cancelBill.getForwardReferenceBill());
    }

    @Test
    public void cancellationBillKeepsNullForwardReferenceWhenIssueHadNoSurgeryHeader() throws Exception {
        Bill cancelBill = runCancel(null);

        assertNull(cancelBill.getForwardReferenceBill());
    }
}
