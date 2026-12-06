package com.divudi.bean.collectingCentre;

import com.divudi.core.entity.Patient;
import com.divudi.core.facade.PatientFacade;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Issue #26640: the page does not write a patient that was merged after it was selected. */
class CollectingCentreBillControllerRetiredPatientTest {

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

    private static CollectingCentreBillController controllerWith(FakePatientFacade f) {
        CollectingCentreBillController c = new CollectingCentreBillController();
        c.setPatientFacade(f);
        return c;
    }

    private static Patient patientWithId(Long id) {
        Patient p = new Patient();
        p.setId(id);
        return p;
    }

    @Test
    void refusal_isRetiredMessage_whenDatabaseSaysRetired() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        assertEquals(PatientFacade.RETIRED_PATIENT_MESSAGE, controllerWith(f).retiredPatientRefusal(patientWithId(5L)));
    }

    @Test
    void refusal_isCheckFailedMessage_whenTheCheckQueryFails() {
        FakePatientFacade f = new FakePatientFacade();
        f.fail = true;
        assertEquals(PatientFacade.PATIENT_CHECK_FAILED_MESSAGE, controllerWith(f).retiredPatientRefusal(patientWithId(5L)));
    }

    @Test
    void refusal_isNull_whenPatientIsActive() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 0;
        assertNull(controllerWith(f).retiredPatientRefusal(patientWithId(5L)));
        assertEquals(1, f.calls);
    }

    @Test
    void refusal_isNull_forNewPatientWithoutQuery() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        assertNull(controllerWith(f).retiredPatientRefusal(patientWithId(null)));
        assertNull(controllerWith(f).retiredPatientRefusal(null));
        assertEquals(0, f.calls);
    }
}
