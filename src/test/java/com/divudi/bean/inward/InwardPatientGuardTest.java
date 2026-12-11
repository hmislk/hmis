package com.divudi.bean.inward;

import com.divudi.core.entity.Patient;
import com.divudi.core.facade.PatientFacade;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Issue #26631: inward saves refuse a patient merged after selection. */
class InwardPatientGuardTest {

    private static class FakeFacade extends PatientFacade {

        long answer;
        boolean fail;

        @Override
        public long findLongByJpqlStrict(String jpql, Map<String, Object> parameters) {
            if (fail) {
                throw new IllegalStateException("query failed");
            }
            return answer;
        }
    }

    private static Patient patientWithId(Long id) {
        Patient p = new Patient();
        p.setId(id);
        return p;
    }

    @Test
    void retiredPatient_isRefused() {
        FakeFacade f = new FakeFacade();
        f.answer = 1;
        assertEquals(PatientFacade.RETIRED_PATIENT_MESSAGE, InwardPatientGuard.refusalMessage(f, patientWithId(7L)));
    }

    @Test
    void activePatient_isAllowed() {
        assertNull(InwardPatientGuard.refusalMessage(new FakeFacade(), patientWithId(7L)));
    }

    @Test
    void newPatient_isAllowed() {
        FakeFacade f = new FakeFacade();
        f.answer = 1;
        assertNull(InwardPatientGuard.refusalMessage(f, patientWithId(null)));
        assertNull(InwardPatientGuard.refusalMessage(f, null));
    }

    @Test
    void checkFailure_isRefused() {
        FakeFacade f = new FakeFacade();
        f.fail = true;
        assertEquals(PatientFacade.PATIENT_CHECK_FAILED_MESSAGE, InwardPatientGuard.refusalMessage(f, patientWithId(7L)));
    }
}
