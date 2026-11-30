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

    @Test
    void noteIsTrimmedAndCapped() {
        assertNull(ApplicationErrorService.cleanNote(null));
        assertNull(ApplicationErrorService.cleanNote("   "));
        assertEquals("abc", ApplicationErrorService.cleanNote("  abc \n"));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ApplicationErrorService.MAX_NOTE_LENGTH + 50; i++) {
            sb.append('x');
        }
        assertEquals(ApplicationErrorService.MAX_NOTE_LENGTH, ApplicationErrorService.cleanNote(sb.toString()).length());
    }

    @Test
    void retentionIsTwelveMonths() {
        assertEquals(12, ApplicationErrorService.RETENTION_MONTHS);
    }

    private static com.divudi.core.entity.WebUser user(Long id) {
        com.divudi.core.entity.WebUser u = new com.divudi.core.entity.WebUser();
        u.setId(id);
        return u;
    }

    @Test
    void ownedRecordIsReportableOnlyByItsOwner() {
        org.junit.jupiter.api.Assertions.assertTrue(ApplicationErrorService.mayReport(user(1L), user(1L)));
        org.junit.jupiter.api.Assertions.assertFalse(ApplicationErrorService.mayReport(user(1L), user(2L)));
        org.junit.jupiter.api.Assertions.assertFalse(ApplicationErrorService.mayReport(user(1L), null));
    }

    @Test
    void ownerlessRecordIsReportableByAnyone() {
        org.junit.jupiter.api.Assertions.assertTrue(ApplicationErrorService.mayReport(null, null));
        org.junit.jupiter.api.Assertions.assertTrue(ApplicationErrorService.mayReport(null, user(2L)));
    }

    @Test
    void sessionRefSetBindsReferenceToSession() {
        java.util.Map<String, Object> session = new java.util.HashMap<>();
        org.junit.jupiter.api.Assertions.assertFalse(ApplicationErrorService.sessionHasRef(session, "ERR-2026-000001"));
        ApplicationErrorService.addSessionRef(session, "ERR-2026-000001");
        ApplicationErrorService.addSessionRef(session, null);
        org.junit.jupiter.api.Assertions.assertTrue(ApplicationErrorService.sessionHasRef(session, "ERR-2026-000001"));
        org.junit.jupiter.api.Assertions.assertFalse(ApplicationErrorService.sessionHasRef(session, "ERR-2026-000002"));
        org.junit.jupiter.api.Assertions.assertFalse(ApplicationErrorService.sessionHasRef(null, "ERR-2026-000001"));
    }
}
