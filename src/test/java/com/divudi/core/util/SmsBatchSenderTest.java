package com.divudi.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.entity.Sms;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SmsBatchSenderTest {

    private static List<Sms> three() {
        List<Sms> l = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Sms s = new Sms();
            SmsBatchSender.markQueued(s);
            l.add(s);
        }
        return l;
    }

    @Test
    void newRowIsUnsentSoFailedReportListsIt() {
        Sms s = new Sms();
        SmsBatchSender.markQueued(s);
        assertEquals(Boolean.FALSE, s.getSentSuccessfully());
        assertTrue(s.isPending());
    }

    @Test
    void secondClaimerIsRefusedAndNothingIsSent() {
        List<Sms> l = three();
        Sms taken = l.get(1); // another sender already claimed row 1
        List<Sms> sentRows = new ArrayList<>();
        SmsSendSummary r = SmsBatchSender.sendAll(l, s -> s != taken, s -> { sentRows.add(s); return true; },
                s -> { }, new SmsSendSummary());
        assertEquals(2, r.getSent());
        assertEquals(0, r.getFailed());
        assertTrue(sentRows.stream().noneMatch(x -> x == taken));
        assertTrue(l.get(1).isPending());
    }

    @Test
    void sentRowIsRefusedForResend() {
        Sms s = new Sms();
        s.setSentSuccessfully(true);
        assertTrue(SmsBatchSender.resendBlockReason(s, new java.util.Date()).contains("already sent"));
    }

    @Test
    void recentQueuedAndInFlightTimeChangeRowsAreRefusedForResend() {
        java.util.Date now = new java.util.Date();
        Sms queued = new Sms();
        queued.setSmsType(com.divudi.core.data.MessageType.ChannelTimeDateChange);
        SmsBatchSender.markQueued(queued);
        queued.setCreatedAt(now);
        assertTrue(SmsBatchSender.resendBlockReason(queued, now).contains("still being sent"));
        Sms inFlight = new Sms();
        inFlight.setSmsType(com.divudi.core.data.MessageType.ChannelTimeDateChange);
        inFlight.setSentSuccessfully(false);
        inFlight.setCreatedAt(now);
        assertTrue(SmsBatchSender.resendBlockReason(inFlight, now) != null);
    }

    @Test
    void failedRowAndOldQueuedRowCanBeResent() {
        java.util.Date now = new java.util.Date();
        Sms failed = new Sms();
        failed.setSmsType(com.divudi.core.data.MessageType.ChannelTimeDateChange);
        failed.setSentSuccessfully(false);
        failed.setSendingFailed(true);
        failed.setCreatedAt(now);
        assertEquals(null, SmsBatchSender.resendBlockReason(failed, now));
        Sms old = new Sms();
        old.setSmsType(com.divudi.core.data.MessageType.ChannelTimeDateChange);
        SmsBatchSender.markQueued(old);
        old.setCreatedAt(new java.util.Date(now.getTime() - 11 * 60_000L));
        assertEquals(null, SmsBatchSender.resendBlockReason(old, now));
        Sms otherType = new Sms();
        otherType.setSentSuccessfully(false);
        otherType.setCreatedAt(now);
        assertEquals(null, SmsBatchSender.resendBlockReason(otherType, now));
    }

    @Test
    void sendClearsPendingAndMarksFailureSoResendIsAllowed() {
        List<Sms> l = three();
        SmsBatchSender.sendAll(l, s -> true, s -> false, s -> { }, new SmsSendSummary());
        Sms s0 = l.get(0);
        assertFalse(s0.isPending());
        assertEquals(Boolean.TRUE, s0.getSendingFailed());
    }

    @Test
    void acceptedSmsStaysSentWhenOnlyTheResultSaveFails() {
        List<Sms> l = three();
        SmsSendSummary r = SmsBatchSender.sendAll(l, s -> true, s -> true, s -> {
            throw new IllegalStateException("database down");
        }, new SmsSendSummary());
        assertEquals(3, r.getSent());
        assertEquals(0, r.getFailed());
        assertTrue(l.stream().allMatch(s -> Boolean.TRUE.equals(s.getSentSuccessfully())
                && !Boolean.TRUE.equals(s.getSendingFailed())));
    }

    @Test
    void longRunningSendIsCountedFromTheClaimNotFromCreation() {
        java.util.Date now = new java.util.Date();
        Sms inFlight = new Sms();
        inFlight.setSmsType(com.divudi.core.data.MessageType.ChannelTimeDateChange);
        inFlight.setSentSuccessfully(false);
        inFlight.setCreatedAt(new java.util.Date(now.getTime() - 30 * 60_000L));
        inFlight.setSendingStartedAt(new java.util.Date(now.getTime() - 2 * 60_000L));
        assertTrue(SmsBatchSender.resendBlockReason(inFlight, now).contains("still being sent"));
        inFlight.setSendingStartedAt(new java.util.Date(now.getTime() - 11 * 60_000L));
        assertEquals(null, SmsBatchSender.resendBlockReason(inFlight, now));
        // A completed failed row is resendable at once, even with a fresh claim time
        inFlight.setSendingStartedAt(now);
        inFlight.setSendingFailed(true);
        assertEquals(null, SmsBatchSender.resendBlockReason(inFlight, now));
    }

    @Test
    void allSucceed() {
        List<Sms> l = three();
        List<Sms> saved = new ArrayList<>();
        SmsSendSummary r = SmsBatchSender.sendAll(l, s -> true, s -> true, saved::add, new SmsSendSummary());
        assertEquals(3, r.getSent());
        assertEquals(0, r.getFailed());
        assertEquals(3, saved.size());
        assertTrue(l.stream().allMatch(s -> Boolean.TRUE.equals(s.getSentSuccessfully())));
    }

    @Test
    void gatewayFailsAndNullCountAsFailed() {
        List<Sms> l = three();
        SmsSendSummary r = SmsBatchSender.sendAll(l, s -> true, s -> l.indexOf(s) == 0 ? null : false, s -> { }, new SmsSendSummary());
        assertEquals(0, r.getSent());
        assertEquals(3, r.getFailed());
        assertTrue(l.stream().allMatch(s -> Boolean.FALSE.equals(s.getSentSuccessfully())));
    }

    @Test
    void errorOnOneRowDoesNotStopTheRest() {
        List<Sms> l = three();
        SmsSendSummary r = SmsBatchSender.sendAll(l, s -> true, s -> {
            if (s == l.get(1)) {
                throw new IllegalStateException("gateway down");
            }
            return true;
        }, s -> { }, new SmsSendSummary());
        assertEquals(2, r.getSent());
        assertEquals(1, r.getFailed());
        assertEquals(Boolean.FALSE, l.get(1).getSentSuccessfully());
        assertEquals(Boolean.TRUE, l.get(2).getSentSuccessfully());
    }

    @Test
    void saveErrorKeepsCounts() {
        List<Sms> l = three();
        SmsSendSummary r = SmsBatchSender.sendAll(l, s -> true, s -> true, s -> { throw new RuntimeException("db"); }, new SmsSendSummary());
        assertEquals(3, r.getSent());
    }

    @Test
    void resendHintOnlyWhenFailed() {
        SmsSendSummary ok = new SmsSendSummary();
        ok.add(true);
        assertFalse(ok.getMessageWithResendHint("X").contains("Failed SMS report"));
        SmsSendSummary bad = new SmsSendSummary();
        bad.add(true);
        bad.add(false);
        assertTrue(bad.getMessageWithResendHint("X").contains("1 sent, 1 failed"));
        assertTrue(bad.getMessageWithResendHint("X").contains("Failed SMS report"));
    }
}
