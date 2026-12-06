package com.divudi.core.facade;

import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Issue #26631: the database check for a patient merged after it was selected. */
class PatientFacadeRetiredCheckTest {

    private static class FakePatientFacade extends PatientFacade {

        long answer;
        int calls;
        boolean fail;
        Object boundId;

        @Override
        public long findLongByJpqlStrict(String jpql, Map<String, Object> parameters) {
            calls++;
            boundId = parameters.get("id");
            if (fail) {
                throw new IllegalStateException("query failed");
            }
            return answer;
        }
    }

    @Test
    void nullId_isNotRetired_andRunsNoQuery() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        assertFalse(f.isRetiredInDatabase(null));
        assertEquals(0, f.calls);
    }

    @Test
    void retiredRowInDatabase_answersTrue() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        assertTrue(f.isRetiredInDatabase(5L));
        assertEquals(5L, f.boundId);
    }

    @Test
    void activeRowInDatabase_answersFalse() {
        assertFalse(new FakePatientFacade().isRetiredInDatabase(5L));
    }

    @Test
    void queryFailure_propagates() {
        FakePatientFacade f = new FakePatientFacade();
        f.fail = true;
        assertThrows(IllegalStateException.class, () -> f.isRetiredInDatabase(5L));
    }
}
