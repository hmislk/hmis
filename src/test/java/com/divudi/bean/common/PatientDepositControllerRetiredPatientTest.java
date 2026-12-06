package com.divudi.bean.common;

import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientDeposit;
import com.divudi.core.facade.PatientFacade;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Issue #26642: the deposit settles write nothing for a patient that was merged after it was selected. */
class PatientDepositControllerRetiredPatientTest {

    private PatientControllerRetiredPatientTest.TestFacesContext faces;

    @BeforeEach
    void setUpFaces() {
        faces = new PatientControllerRetiredPatientTest.TestFacesContext();
    }

    @AfterEach
    void releaseFaces() {
        faces.release();
    }

    private static Patient retiredCopy() {
        Patient p = new Patient();
        p.setId(5L);
        return p;
    }

    private static PatientDepositController depositController(PatientControllerRetiredPatientTest.FakePatientFacade f) {
        PatientController pc = new PatientController();
        pc.setEjbFacade(f);
        PatientDepositController c = new PatientDepositController();
        c.patientController = pc;
        c.setPatient(retiredCopy());
        c.setCurrent(new PatientDeposit());
        return c;
    }

    /** setCurrent() needs a full bean graph; set the field directly. */
    private static void setCurrentField(PatientController pc, Patient p) {
        try {
            java.lang.reflect.Field fld = PatientController.class.getDeclaredField("current");
            fld.setAccessible(true);
            fld.set(pc, p);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void settlePatientDeposit_writesNothing_whenPatientRetired() {
        PatientControllerRetiredPatientTest.FakePatientFacade f = new PatientControllerRetiredPatientTest.FakePatientFacade();
        f.answer = 1;
        PatientDepositController c = depositController(f);
        c.settlePatientDeposit();
        assertEquals(0, f.writes);
        assertFalse(c.isPrintPreview());
        assertEquals(1, faces.messages.size());
        assertEquals(PatientFacade.RETIRED_PATIENT_MESSAGE, faces.messages.get(0).getSummary());
    }

    @Test
    void settlePatientDeposit_stopsAtOnce_whenTheCheckFails() {
        PatientControllerRetiredPatientTest.FakePatientFacade f = new PatientControllerRetiredPatientTest.FakePatientFacade();
        f.fail = true;
        PatientDepositController c = depositController(f);
        c.settlePatientDeposit();
        assertEquals(0, f.writes);
        assertEquals(PatientFacade.PATIENT_CHECK_FAILED_MESSAGE, faces.messages.get(0).getSummary());
    }

    @Test
    void settlePatientDepositReturn_writesNothing_whenPatientRetired() {
        PatientControllerRetiredPatientTest.FakePatientFacade f = new PatientControllerRetiredPatientTest.FakePatientFacade();
        f.answer = 1;
        PatientDepositController c = depositController(f);
        c.settlePatientDepositReturn();
        assertEquals(0, f.writes);
        assertEquals(PatientFacade.RETIRED_PATIENT_MESSAGE, faces.messages.get(0).getSummary());
    }

    @Test
    void patientControllerDepositReceive_writesNothing_whenPatientRetired() {
        PatientControllerRetiredPatientTest.FakePatientFacade f = new PatientControllerRetiredPatientTest.FakePatientFacade();
        f.answer = 1;
        PatientController pc = new PatientController();
        pc.setEjbFacade(f);
        setCurrentField(pc, retiredCopy());
        pc.settlePatientDepositReceive();
        assertEquals(0, f.writes);
        assertEquals(PatientFacade.RETIRED_PATIENT_MESSAGE, faces.messages.get(0).getSummary());
    }

    @Test
    void patientControllerDepositReturn_writesNothing_whenPatientRetired() {
        PatientControllerRetiredPatientTest.FakePatientFacade f = new PatientControllerRetiredPatientTest.FakePatientFacade();
        f.answer = 1;
        PatientController pc = new PatientController();
        pc.setEjbFacade(f);
        setCurrentField(pc, retiredCopy());
        pc.settlePatientDepositReturn();
        assertEquals(0, f.writes);
        assertEquals(PatientFacade.RETIRED_PATIENT_MESSAGE, faces.messages.get(0).getSummary());
    }

    @Test
    void depositCancel_writesTheDatabaseCopy_soTheRetiredFlagStays() {
        class FindFacade extends PatientControllerRetiredPatientTest.FakePatientFacade {

            Patient dbCopy;
            Patient edited;

            @Override
            public Patient findWithoutCache(Object id) {
                return dbCopy;
            }

            @Override
            public void edit(Patient entity) {
                edited = entity;
                writes++;
            }
        }
        FindFacade f = new FindFacade();
        f.dbCopy = retiredCopy();
        f.dbCopy.setRetired(true);
        f.dbCopy.setRunningBalance(10.0);
        Patient stale = retiredCopy();
        stale.setRetired(false);
        stale.setRunningBalance(10.0);
        PatientController pc = new PatientController();
        pc.setEjbFacade(f);
        pc.addToRunningBalanceOnFreshCopy(stale, -4.0);
        assertEquals(1, f.writes);
        assertSame(f.dbCopy, f.edited);
        assertTrue(f.edited.isRetired());
        assertEquals(6.0, f.edited.getRunningBalance());
        assertEquals(6.0, stale.getRunningBalance());
        assertEquals(0, faces.messages.size());
    }
}
