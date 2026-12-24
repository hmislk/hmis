package com.divudi.ws.channel;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ChannelApiForeignStatusTest {

    @Test
    void acceptsNumberAndWordForms() {
        assertTrue(ChannelApi.validateForeignStatus("1"));
        assertTrue(ChannelApi.validateForeignStatus("TRUE"));
        assertFalse(ChannelApi.validateForeignStatus("0"));
        assertFalse(ChannelApi.validateForeignStatus(" false "));
    }

    @Test
    void readsBooleanAndNumberValuesFromTheRequestMap() {
        java.util.Map<String, Object> patient = new java.util.HashMap<>();
        patient.put("foreign", Boolean.TRUE);
        assertTrue(ChannelApi.validateForeignStatus(ChannelApi.readPatientValue(patient, "foreign")));
        patient.put("foreign", 0);
        assertFalse(ChannelApi.validateForeignStatus(ChannelApi.readPatientValue(patient, "foreign")));
        org.junit.jupiter.api.Assertions.assertNull(ChannelApi.readPatientValue(patient, "absent"));
    }

    @Test
    void refusesOtherValuesWithAValidationError() {
        for (String value : new String[]{null, "", "2", "yes"}) {
            RuntimeException e = assertThrows(RuntimeException.class,
                    () -> ChannelApi.validateForeignStatus(value));
            org.junit.jupiter.api.Assertions.assertEquals("ValidationException", e.getClass().getSimpleName());
        }
    }
}
