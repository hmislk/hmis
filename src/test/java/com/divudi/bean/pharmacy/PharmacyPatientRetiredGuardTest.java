package com.divudi.bean.pharmacy;

import com.divudi.core.entity.Patient;
import com.divudi.core.facade.PatientFacade;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PharmacyPatientRetiredGuardTest {

    private static class FakePatientFacade extends PatientFacade {
        long answer;
        int calls;
        boolean fail;

        @Override
        public long findLongByJpqlStrict(String jpql, Map<String, Object> parameters) {
            calls++;
            if (fail) {
                throw new IllegalStateException("query failed");
            }
            return answer;
        }
    }

    private static Patient patientWithId(Long id) {
        Patient p = new Patient();
        p.setId(id);
        p.setRetired(false); // stale session copy
        return p;
    }

    @Test
    void isRetiredInDatabase_isFalseWithoutQuery_forNullId() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        assertFalse(f.isRetiredInDatabase(null));
        assertEquals(0, f.calls);
    }

    @Test
    void isRetiredInDatabase_isTrue_whenDatabaseHoldsRetiredPatient() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        assertTrue(f.isRetiredInDatabase(5L));
    }

    @Test
    void isRetiredInDatabase_isFalse_whenDatabasePatientIsActive() {
        assertFalse(new FakePatientFacade().isRetiredInDatabase(5L));
    }

    @Test
    void isRetiredInDatabase_propagatesQueryFailure() {
        FakePatientFacade f = new FakePatientFacade();
        f.fail = true;
        assertThrows(IllegalStateException.class, () -> f.isRetiredInDatabase(5L));
    }

    @Test
    void refusalMessage_isNull_forNewPatientOrNull_withoutQuery() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        assertNull(PharmacyPatientRetiredGuard.refusalMessage(f, null));
        assertNull(PharmacyPatientRetiredGuard.refusalMessage(f, new Patient()));
        assertEquals(0, f.calls);
    }

    @Test
    void refusalMessage_refuses_whenDatabaseSaysRetired_evenIfSessionCopyIsActive() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        assertEquals(PatientFacade.RETIRED_PATIENT_MESSAGE,
                PharmacyPatientRetiredGuard.refusalMessage(f, patientWithId(5L)));
    }

    @Test
    void refusalMessage_isNull_whenDatabasePatientIsActive() {
        assertNull(PharmacyPatientRetiredGuard.refusalMessage(new FakePatientFacade(), patientWithId(5L)));
    }

    @Test
    void refusalMessage_failsClosed_whenTheQueryFails() {
        FakePatientFacade f = new FakePatientFacade();
        f.fail = true;
        assertEquals(PatientFacade.PATIENT_CHECK_FAILED_MESSAGE,
                PharmacyPatientRetiredGuard.refusalMessage(f, patientWithId(5L)));
    }
}
