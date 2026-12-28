package com.divudi.bean.common;

import com.divudi.bean.inward.AdmissionController;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.entity.membership.MembershipScheme;
import java.lang.reflect.Field;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The details form is closed for a saved patient and open for a new patient,
 * also when the target page was used for a new patient before.
 */
class PatientControllerDetailsFormTest {

    private PatientController controller;
    private AdmissionController admission;
    private OpdPreBillController cashier;

    @BeforeEach
    void setUp() {
        admission = new AdmissionController() {
            private final Admission admission = new Admission();

            @Override
            public void prepereToAdmitNewPatient() {
                // Not needed here.
            }

            @Override
            public Admission getCurrent() {
                return admission;
            }
        };
        cashier = new OpdPreBillController() {
            @Override
            public void prepareNewBill() {
                // Not needed here.
            }
        };
        controller = new PatientController();
        controller.admissionController = admission;
        controller.opdPreBillController = cashier;
    }

    private Patient open(Long id, boolean formWasOpen) throws Exception {
        Patient p = new Patient();
        p.setId(id);
        Field current = PatientController.class.getDeclaredField("current");
        current.setAccessible(true);
        current.set(controller, p);
        admission.setPatientDetailsEditable(formWasOpen);
        cashier.setPatientDetailsEditable(formWasOpen);
        controller.setQuickSearchPatientList(Arrays.asList(new Patient(), new Patient()));
        return p;
    }

    private void setInCashier(String name, Object value) throws Exception {
        Field f = OpdPreBillController.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(cashier, value);
    }

    @Test
    void admission_closesTheFormOfASavedPatient() throws Exception {
        Patient p = open(6L, true);
        controller.navigateToAdmitFromPatientProfile();
        assertSame(p, admission.getCurrent().getPatient());
        assertFalse(admission.isPatientDetailsEditable());
        assertNull(controller.getQuickSearchPatientList());

        open(7L, true);
        controller.navigateToAddToQueueFromPatientProfile();
        assertFalse(admission.isPatientDetailsEditable());
        assertNull(controller.getQuickSearchPatientList());
    }

    @Test
    void admission_opensTheFormOfANewPatient() throws Exception {
        open(null, false);
        controller.navigateToAdmitFromPatientProfile();
        assertTrue(admission.isPatientDetailsEditable());
    }

    @Test
    void billingForCashier_closesTheFormOfASavedPatient() throws Exception {
        Patient p = open(6L, true);
        controller.navigateToBillingForCashierFromPatientProfile();
        assertSame(p, cashier.getPatient());
        assertFalse(cashier.isPatientDetailsEditable());
        assertNull(controller.getQuickSearchPatientList());
    }

    @Test
    void billingForCashier_closesTheFormOfASavedMember() throws Exception {
        Patient p = open(6L, true);
        MembershipScheme scheme = new MembershipScheme();
        scheme.setPaymentScheme(new PaymentScheme());
        p.getPerson().setMembershipScheme(scheme);
        controller.navigateToBillingForCashierFromFamilyMembership();
        assertSame(p, cashier.getPatient());
        assertFalse(cashier.isPatientDetailsEditable());
        assertNull(controller.getQuickSearchPatientList());
    }

    @Test
    void billingForCashier_opensTheFormOfANewPatient() throws Exception {
        open(null, false);
        controller.navigateToBillingForCashierFromPatientProfile();
        assertTrue(cashier.isPatientDetailsEditable());
    }

    @Test
    void billingForCashierFromMembership_closesTheFormOfASavedPatient() throws Exception {
        Patient p = open(6L, true);
        cashier.setPatient(new Patient());
        setInCashier("opdPreBillController", cashier);
        setInCashier("patientController", controller);
        cashier.navigateToBillingForCashierFromMembership(p, new PaymentScheme());
        assertSame(p, cashier.getPatient());
        assertFalse(cashier.isPatientDetailsEditable());
        assertNull(controller.getQuickSearchPatientList());
    }
}
