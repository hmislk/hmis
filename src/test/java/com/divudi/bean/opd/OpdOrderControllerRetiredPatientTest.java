package com.divudi.bean.opd;

import com.divudi.core.entity.Patient;
import com.divudi.core.facade.PatientFacade;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Issue #26631: the order page does not write a patient that was merged after it was selected. */
class OpdOrderControllerRetiredPatientTest {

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

    private static OpdOrderController controllerWith(FakePatientFacade f) {
        OpdOrderController c = new OpdOrderController();
        c.setPatientFacade(f);
        Patient p = new Patient();
        p.setId(5L);
        c.setPatient(p);
        return c;
    }

    @Test
    void savePatient_returnsFalse_whenDatabaseSaysRetired() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        assertFalse(controllerWith(f).savePatient());
        assertEquals(1, f.calls);
    }

    @Test
    void savePatient_returnsFalse_whenTheCheckQueryFails() {
        FakePatientFacade f = new FakePatientFacade();
        f.fail = true;
        assertFalse(controllerWith(f).savePatient());
    }
}
