package com.divudi.ws.institution;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Tests for the blank bill-number code check in the API layer (#26747).
 */
public class UpdateEndpointHelperCodeTest {

    @Test
    public void blankCodeGivesErrorText() {
        assertEquals("institutionCode cannot be empty",
                UpdateEndpointHelper.validateOptionalCode("  ", "institutionCode"));
        assertEquals("departmentCode cannot be empty",
                UpdateEndpointHelper.validateOptionalCode("", "departmentCode"));
    }

    @Test
    public void absentOrFilledCodeGivesNoError() {
        assertNull(UpdateEndpointHelper.validateOptionalCode(null, "institutionCode"));
        assertNull(UpdateEndpointHelper.validateOptionalCode(" CMC ", "institutionCode"));
    }
}
