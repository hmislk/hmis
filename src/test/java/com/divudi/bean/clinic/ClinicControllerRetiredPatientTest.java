package com.divudi.bean.clinic;

import com.divudi.core.entity.Patient;
import com.divudi.core.facade.PatientFacade;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Issue #26640: the page does not write a patient that was merged after it was selected. */
class ClinicControllerRetiredPatientTest {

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

    private static ClinicController controllerWith(FakePatientFacade f) {
        ClinicController c = new ClinicController();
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

    private static class FakeConfig extends com.divudi.bean.common.ConfigOptionApplicationController {

        @Override
        public Boolean getBooleanValueByKey(String key) {
            return "Allow bill settlement without patient age".equals(key);
        }

        @Override
        public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
            return getBooleanValueByKey(key);
        }
    }

    @Test
    void addChannelBooking_refusesTheRetiredPatient_beforeThePaymentCheck() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        ClinicController c = controllerWith(f);
        c.configOptionApplicationController = new FakeConfig();
        Patient p = patientWithId(5L);
        com.divudi.core.entity.Person person = new com.divudi.core.entity.Person();
        person.setName("Patient A");
        person.setPhone("0112345678");
        person.setMobile("0712345678");
        p.setPerson(person);
        c.setPatient(p);
        com.divudi.bean.common.PatientControllerRetiredPatientTest.TestFacesContext faces = new com.divudi.bean.common.PatientControllerRetiredPatientTest.TestFacesContext();
        try {
            c.addChannelBooking(false, true);
            // The payment check (which can change a staff balance) did not run: only the retired message is shown.
            assertEquals(1, faces.messages.size());
            assertEquals(PatientFacade.RETIRED_PATIENT_MESSAGE, faces.messages.get(0).getSummary());
        } finally {
            faces.release();
        }
    }
}
