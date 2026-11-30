package com.divudi.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class ApplicationErrorServiceTest {

    @Test
    void referenceNumberIsYearAndPaddedId() {
        assertEquals("ERR-2026-001234", ApplicationErrorService.formatReferenceNo(2026, 1234L));
        assertEquals("ERR-2026-000007", ApplicationErrorService.formatReferenceNo(2026, 7L));
        assertEquals("ERR-2027-1234567", ApplicationErrorService.formatReferenceNo(2027, 1234567L));
    }

    @Test
    void truncateKeepsShortAndCutsLong() {
        assertNull(ApplicationErrorService.truncate(null, 5));
        assertEquals("abc", ApplicationErrorService.truncate("abc", 5));
        assertEquals("abcde", ApplicationErrorService.truncate("abcdefg", 5));
    }

    @Test
    void repeatWindowIsSixtySeconds() {
        assertEquals(60_000L, ApplicationErrorService.REPEAT_WINDOW_MILLIS);
    }
}
