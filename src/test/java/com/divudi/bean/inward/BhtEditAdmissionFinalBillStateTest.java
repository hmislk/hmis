package com.divudi.bean.inward;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Saving the edit pages must not revert the final bill or discharge state (#26407).
 */
public class BhtEditAdmissionFinalBillStateTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final Bill dbBill = new Bill();

    @BeforeEach
    void install() {
        dbBill.setId(77L);
        faces.install();
    }

    @AfterEach
    void uninstall() {
        faces.uninstall();
    }

    // 0 finalized, 1 bill id, 2 discharged, 3 date, 4 time, 5 printing, 6 grant, 7 discount, 8 net,
    // 9 credit used, 10 method, 11 claimable, 12 company id, 13 scheme id, 14 bill time, 15 person, 16 user
    private static Object[] row(boolean finalized) {
        return new Object[]{finalized, finalized ? 77L : null, finalized, finalized ? new Date(1000) : null,
            finalized ? new Date(2000) : null, finalized ? new Date(1000) : null, 100.0, 10.0, 90.0, 0.0,
            PaymentMethod.Cash, false, null, null, new Date(0), "mia", "usr"};
    }

    private BhtEditController controller(Object[] row, boolean fail) {
        BhtEditController c = new BhtEditController();
        c.patientEncounterFacade = new PatientEncounterFacade() {
            @Override
            public List<?> findLightsByJpqlStrict(String jpql, Map<String, Object> parameters) {
                if (fail) {
                    throw new IllegalStateException("db down");
                }
                List<Object[]> l = new ArrayList<>();
                l.add(row);
                return l;
            }
        };
        c.setBillFacade(new BillFacade() {
            @Override
            public Bill find(Object id) {
                return dbBill;
            }
        });
        return c;
    }

    private static Admission oldCopy() {
        Admission a = new Admission();
        a.setId(5L);
        a.setPaymentMethod(PaymentMethod.Cash);
        a.setPaymentFinalized(false);
        a.setDischarged(false);
        return a;
    }

    @Test
    void paymentMethodChangeAfterFinalBillIsRefused() {
        Admission a = oldCopy();
        a.setPaymentMethod(PaymentMethod.Credit);
        assertFalse(controller(row(true), false).applyLatestAdmissionState(a, null));
        assertTrue(faces.messages.get(0).startsWith("The final bill for this patient was saved by mia at "));
        assertTrue(faces.messages.get(0).endsWith("You cannot change the payment details."));
        assertFalse(a.isPaymentFinalized());
    }

    @Test
    void claimableChangeAfterFinalBillIsRefused() {
        Admission a = oldCopy();
        a.setClaimable(true);
        assertFalse(controller(row(true), false).applyLatestAdmissionState(a, null));
    }

    @Test
    void nameOnlyChangeKeepsDatabaseState() {
        Admission a = oldCopy();
        assertTrue(controller(row(true), false).applyLatestAdmissionState(a, null));
        assertTrue(a.isPaymentFinalized());
        assertSame(dbBill, a.getFinalBill());
        assertTrue(a.getDischarged());
        assertEquals(new Date(1000), a.getDateOfDischarge());
        assertEquals(new Date(2000), a.getTimeOfDischarge());
        assertEquals(90.0, a.getNetTotal());
        assertTrue(faces.messages.isEmpty());
    }

    @Test
    void autoFilledMembershipSchemeIsNotAPaymentChange() {
        com.divudi.core.entity.PaymentScheme ms = new com.divudi.core.entity.PaymentScheme();
        ms.setId(9L);
        com.divudi.core.entity.membership.MembershipScheme m = new com.divudi.core.entity.membership.MembershipScheme();
        m.setPaymentScheme(ms);
        com.divudi.core.entity.Person person = new com.divudi.core.entity.Person();
        person.setMembershipScheme(m);
        com.divudi.core.entity.Patient patient = new com.divudi.core.entity.Patient();
        patient.setPerson(person);
        Admission a = oldCopy();
        a.setPatient(patient);
        BhtEditController c = controller(row(true), false);
        c.setCurrent(a); // stored scheme empty, so the membership scheme is filled
        assertTrue(c.applyLatestAdmissionState(a, ms));
        assertNull(c.getPaymentScheme());
        assertTrue(faces.messages.isEmpty());
    }

    @Test
    void userChosenSchemeAfterFinalBillIsRefused() {
        com.divudi.core.entity.PaymentScheme other = new com.divudi.core.entity.PaymentScheme();
        other.setId(10L);
        assertFalse(controller(row(true), false).applyLatestAdmissionState(oldCopy(), other));
    }

    @Test
    void nullColumnsInAnOldRowDoNotFail() {
        Object[] r = row(true);
        r[2] = null;
        r[6] = null;
        r[7] = null;
        r[8] = null;
        r[9] = null;
        r[11] = null;
        Admission a = oldCopy();
        assertTrue(controller(r, false).applyLatestAdmissionState(a, null));
        assertFalse(a.getDischarged());
        assertEquals(0.0, a.getNetTotal());
        assertTrue(faces.messages.isEmpty());
    }

    @Test
    void readFailureRefuses() {
        assertFalse(controller(null, true).applyLatestAdmissionState(oldCopy(), null));
        assertEquals(1, faces.messages.size());
    }

    @Test
    void noFinalBillAllowsPaymentChangeAndKeepsState() {
        Admission a = oldCopy();
        a.setPaymentMethod(PaymentMethod.Credit);
        assertTrue(controller(row(false), false).applyLatestAdmissionState(a, null));
        assertEquals(PaymentMethod.Credit, a.getPaymentMethod());
        assertFalse(a.isPaymentFinalized());
        assertNull(a.getFinalBill());
        assertTrue(faces.messages.isEmpty());
    }

    @Test
    void creditCompanyChangeAfterFinalBillIsRefused() {
        Admission a = oldCopy();
        BhtEditController c = controller(row(true), false);
        c.setCurrent(a);
        assertFalse(c.creditCompanyChangeAllowed());
        assertTrue(faces.messages.get(faces.messages.size() - 1).endsWith("You cannot change the credit companies."));
    }

    @Test
    void creditCompanyChangeWithoutFinalBillIsAllowedAndKeepsState() {
        Admission a = oldCopy();
        BhtEditController c = controller(row(false), false);
        c.setCurrent(a);
        assertTrue(c.creditCompanyChangeAllowed());
        assertFalse(a.isPaymentFinalized());
        assertNull(a.getFinalBill());
    }

    @Test
    void creditCompanyChangeRefusedWhenTheReadFails() {
        Admission a = oldCopy();
        BhtEditController c = controller(null, true);
        c.setCurrent(a);
        assertFalse(c.creditCompanyChangeAllowed());
    }
}
