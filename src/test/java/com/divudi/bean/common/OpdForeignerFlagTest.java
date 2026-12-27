package com.divudi.bean.common;

import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.facade.PersonFacade;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Local/Foreigner choice follows the patient record on the OPD billing
 * pages: the page reads it from the patient, and a change is saved on the
 * Person.
 */
class OpdForeignerFlagTest {

    private static Patient patient(boolean foreigner, Long personId) {
        Person person = new Person();
        person.setId(personId);
        person.setForeigner(foreigner);
        Patient p = new Patient();
        p.setPerson(person);
        return p;
    }

    @Test
    void preBillReadsForeignerFromSelectedPatient() {
        OpdPreBillController c = new OpdPreBillController();
        c.setPatient(patient(true, 1L));
        assertTrue(c.isForeigner());
        c.setPatient(patient(false, 2L));
        assertFalse(c.isForeigner());
    }

    @Test
    void preBillMarkSavesExistingPerson() {
        AtomicInteger edits = new AtomicInteger();
        OpdPreBillController c = new OpdPreBillController();
        c.setPersonFacade(new PersonFacade() {
            @Override
            public void edit(Person p) {
                edits.incrementAndGet();
            }
        });
        Patient p = patient(false, 5L);
        c.setPatient(p);
        c.markAsForeigner();
        assertTrue(p.getPerson().isForeigner());
        assertTrue(c.isForeigner());
        assertEquals(1, edits.get());
        c.markAsLocal();
        assertFalse(p.getPerson().isForeigner());
        assertEquals(2, edits.get());
    }

    @Test
    void preBillMarkOnNewPatientIsNotSavedAlone() {
        OpdPreBillController c = new OpdPreBillController();
        c.setPatient(patient(false, null));
        c.markAsForeigner();
        assertTrue(c.getPatient().getPerson().isForeigner());
    }

    @Test
    void tabPreBillMarkSavesExistingPerson() {
        AtomicInteger edits = new AtomicInteger();
        OpdTabPreBillController c = new OpdTabPreBillController();
        c.setPersonFacade(new PersonFacade() {
            @Override
            public void edit(Person p) {
                edits.incrementAndGet();
            }
        });
        c.setPatient(patient(false, 7L));
        c.markAsForeigner();
        assertTrue(c.isForeigner());
        assertEquals(1, edits.get());
    }

    @Test
    void settleUsesPatientOfPreBill() {
        OpdPreSettleController c = new OpdPreSettleController();
        c.getPreBill().setPatient(patient(true, 3L));
        assertTrue(c.isForeigner());
        c.getPreBill().setPatient(patient(false, 3L));
        assertFalse(c.isForeigner());
    }

    @Test
    void preBillWithNewEmptyPatientIsLocalAndDoesNotThrow() {
        OpdPreBillController c = new OpdPreBillController();
        assertFalse(c.isForeigner());
        c.getPatient();
        assertFalse(c.isForeigner());
    }

    @Test
    void tabPreBillWithNewEmptyPatientIsLocalAndDoesNotThrow() {
        OpdTabPreBillController c = new OpdTabPreBillController();
        assertFalse(c.isForeigner());
        c.getPatient();
        assertFalse(c.isForeigner());
    }
}
