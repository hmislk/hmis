package com.divudi.bean.common;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Fee;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.Speciality;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFeeFacade;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Regression test for #26950: package batch cancelBillFee must link created
 * cancellation BillFee rows to cancellationBillItem rather than originalBillItem.
 */
class BillPackageBatchCancelFeeLinkTest {

    private BillPackageController controller;
    private List<BillFee> persistedFees;
    private WebUser loggedUser;

    @BeforeEach
    void setUp() {
        persistedFees = new ArrayList<>();
        loggedUser = new WebUser();
        loggedUser.setId(101L);

        controller = new BillPackageController();
        controller.setBillFeeFacade(new BillFeeFacade() {
            @Override
            public void create(BillFee entity) {
                persistedFees.add(entity);
            }
        });
        controller.sessionController = new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                return loggedUser;
            }
        };
    }

    @Test
    @DisplayName("cancelBillFee links created fee to cancellationBillItem and negates fee amounts (#26950)")
    void cancelBillFee_linksToCancellationBillItemAndNegatesAmounts() {
        Bill originalBill = new Bill();
        originalBill.setId(10L);
        Bill cancellationBill = new CancelledBill();
        cancellationBill.setId(20L);

        BillItem originalBillItem = new BillItem();
        originalBillItem.setId(100L);
        BillItem cancellationBillItem = new BillItem();
        cancellationBillItem.setId(200L);

        Fee fee = new Fee();
        fee.setId(1L);
        PatientEncounter encounter = new PatientEncounter();
        encounter.setId(2L);
        Patient patient = new Patient();
        patient.setId(3L);
        Department department = new Department();
        department.setId(4L);
        Institution institution = new Institution();
        institution.setId(5L);
        Speciality speciality = new Speciality();
        speciality.setId(6L);
        Staff staff = new Staff();
        staff.setId(7L);

        BillFee originalFee = new BillFee();
        originalFee.setId(500L);
        originalFee.setBill(originalBill);
        originalFee.setBillItem(originalBillItem);
        originalFee.setFee(fee);
        originalFee.setPatienEncounter(encounter);
        originalFee.setPatient(patient);
        originalFee.setDepartment(department);
        originalFee.setInstitution(institution);
        originalFee.setSpeciality(speciality);
        originalFee.setStaff(staff);
        originalFee.setFeeGrossValue(1000.0);
        originalFee.setFeeDiscount(100.0);
        originalFee.setFeeValue(900.0);
        originalFee.setSettleValue(900.0);
        originalFee.setFeeVat(45.0);
        originalFee.setFeeVatPlusValue(945.0);

        controller.cancelBillFee(
                originalBill,
                cancellationBill,
                originalBillItem,
                cancellationBillItem,
                Collections.singletonList(originalFee));

        assertEquals(1, persistedFees.size());
        BillFee cancelledFee = persistedFees.get(0);
        assertSame(cancellationBillItem, cancelledFee.getBillItem(),
                "Cancellation BillFee must point to cancellationBillItem");
        assertNotSame(originalBillItem, cancelledFee.getBillItem(),
                "Cancellation BillFee must not be attached to originalBillItem");
        assertSame(cancellationBill, cancelledFee.getBill());
        assertSame(originalFee, cancelledFee.getReferenceBillFee());
        assertSame(fee, cancelledFee.getFee());
        assertSame(encounter, cancelledFee.getPatienEncounter());
        assertSame(patient, cancelledFee.getPatient());
        assertSame(department, cancelledFee.getDepartment());
        assertSame(institution, cancelledFee.getInstitution());
        assertSame(speciality, cancelledFee.getSpeciality());
        assertSame(staff, cancelledFee.getStaff());
        assertSame(loggedUser, cancelledFee.getCreater());
        assertNotNull(cancelledFee.getCreatedAt());

        assertEquals(-900.0, cancelledFee.getFeeValue(), 0.001);
        assertEquals(-1000.0, cancelledFee.getFeeGrossValue(), 0.001);
        assertEquals(-100.0, cancelledFee.getFeeDiscount(), 0.001);
        assertEquals(-900.0, cancelledFee.getSettleValue(), 0.001);
        assertEquals(-45.0, cancelledFee.getFeeVat(), 0.001);
        assertEquals(-945.0, cancelledFee.getFeeVatPlusValue(), 0.001);
    }

    @Test
    @DisplayName("cancelBillFee links all cancellation fees in batch to cancellationBillItem (#26950)")
    void cancelBillFee_multipleFees_allLinkToCancellationBillItem() {
        Bill originalBill = new Bill();
        Bill cancellationBill = new CancelledBill();
        BillItem originalBillItem = new BillItem();
        BillItem cancellationBillItem = new BillItem();

        BillFee fee1 = new BillFee();
        fee1.setBillItem(originalBillItem);
        fee1.setFeeGrossValue(500.0);
        fee1.setFeeValue(500.0);

        BillFee fee2 = new BillFee();
        fee2.setBillItem(originalBillItem);
        fee2.setFeeGrossValue(250.0);
        fee2.setFeeValue(250.0);

        controller.cancelBillFee(
                originalBill,
                cancellationBill,
                originalBillItem,
                cancellationBillItem,
                Arrays.asList(fee1, fee2));

        assertEquals(2, persistedFees.size());
        assertSame(cancellationBillItem, persistedFees.get(0).getBillItem());
        assertSame(cancellationBillItem, persistedFees.get(1).getBillItem());
        assertEquals(-500.0, persistedFees.get(0).getFeeValue(), 0.001);
        assertEquals(-250.0, persistedFees.get(1).getFeeValue(), 0.001);
    }
}
