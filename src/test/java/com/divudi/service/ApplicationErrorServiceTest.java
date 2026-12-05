package com.divudi.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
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

    @Test
    void supportEmailHoldsOnlyTheReferenceNumber() {
        String body = ApplicationErrorService.supportEmailBody("ERR-2026-000007");
        assertTrue(body.contains("ERR-2026-000007"));
        assertTrue(body.contains("Administration"));
        assertEquals("HMIS error report ERR-2026-000007", ApplicationErrorService.supportEmailSubject("ERR-2026-000007"));
        assertFalse(ApplicationErrorService.supportEmailBody("a<b").contains("a<b"));
    }

    @Test
    void supportAddressMustBeOneSimpleAddress() {
        assertTrue(ApplicationErrorService.isUsableAddress(" support@example.org "));
        assertFalse(ApplicationErrorService.isUsableAddress(null));
        assertFalse(ApplicationErrorService.isUsableAddress("  "));
        assertFalse(ApplicationErrorService.isUsableAddress("a@b.org,c@d.org"));
        assertFalse(ApplicationErrorService.isUsableAddress("a@b.org\nBcc: x@y.org"));
        assertFalse(ApplicationErrorService.isUsableAddress("not-an-address"));
    }

    @Test
    void supportEmailLimitIsOnePerMinute() {
        AtomicLong last = new AtomicLong(Long.MIN_VALUE);
        assertTrue(ApplicationErrorService.tryClaimEmailSlot(last, 1_000_000L));
        assertFalse(ApplicationErrorService.tryClaimEmailSlot(last, 1_000_000L + 59_999L));
        assertTrue(ApplicationErrorService.tryClaimEmailSlot(last, 1_000_000L + 60_000L));
        assertTrue(ApplicationErrorService.isEmailAllowed(5L, 1_000_000L));
    }

    @Test
    void supportEmailLimitHoldsAcrossThreads() throws Exception {
        AtomicLong last = new AtomicLong(Long.MIN_VALUE);
        AtomicInteger wins = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<?>> fs = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            fs.add(pool.submit(() -> {
                if (ApplicationErrorService.tryClaimEmailSlot(last, 2_000_000L)) {
                    wins.incrementAndGet();
                }
            }));
        }
        for (Future<?> f : fs) {
            f.get();
        }
        pool.shutdown();
        assertEquals(1, wins.get());
    }

    @Test
    void releaseRestoresPreviousValueOnlyForSameClaim() {
        AtomicLong last = new AtomicLong(Long.MIN_VALUE);
        assertTrue(ApplicationErrorService.tryClaimEmailSlot(last, 5_000L));
        ApplicationErrorService.releaseEmailSlot(last, 5_000L, Long.MIN_VALUE);
        assertEquals(Long.MIN_VALUE, last.get());
        assertTrue(ApplicationErrorService.tryClaimEmailSlot(last, 6_000L));
        ApplicationErrorService.releaseEmailSlot(last, 5_000L, Long.MIN_VALUE);
        assertEquals(6_000L, last.get());
    }
}
