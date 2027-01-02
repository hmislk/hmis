package com.divudi.core.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Regression test for #27463: Demographics phone/mobile bindings must keep
 * Patient.patientPhoneNumber and Patient.patientMobileNumber in sync with
 * Person.phone and Person.mobile, including clearing them when removed.
 */
public class PatientPhoneTransientSyncTest {

    @Test
    public void settingAndClearingTransientPhoneAndMobileUpdatesSearchColumns() {
        Patient patient = new Patient();
        Person person = new Person();
        patient.setPerson(person);

        patient.setPhoneNumberStringTransient("011-234 5678");
        assertEquals("011-234 5678", person.getPhone());
        assertEquals(112345678L, patient.getPatientPhoneNumber());

        patient.setMobileNumberStringTransient("077-123 4567");
        assertEquals("077-123 4567", person.getMobile());
        assertEquals(771234567L, patient.getPatientMobileNumber());

        patient.setPhoneNumberStringTransient("");
        assertEquals("", person.getPhone());
        assertNull(patient.getPatientPhoneNumber());

        patient.setMobileNumberStringTransient(null);
        assertNull(person.getMobile());
        assertNull(patient.getPatientMobileNumber());
    }
}
