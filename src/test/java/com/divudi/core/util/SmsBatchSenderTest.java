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
            SmsBatchSender.markUnsent(s);
            l.add(s);
        }
        return l;
    }

    @Test
    void newRowIsUnsentSoFailedReportListsIt() {
        Sms s = new Sms();
        SmsBatchSender.markUnsent(s);
        assertEquals(Boolean.FALSE, s.getSentSuccessfully());
    }

    @Test
    void allSucceed() {
        List<Sms> l = three();
        List<Sms> saved = new ArrayList<>();
        SmsSendSummary r = SmsBatchSender.sendAll(l, s -> true, saved::add, new SmsSendSummary());
        assertEquals(3, r.getSent());
        assertEquals(0, r.getFailed());
        assertEquals(3, saved.size());
        assertTrue(l.stream().allMatch(s -> Boolean.TRUE.equals(s.getSentSuccessfully())));
    }

    @Test
    void gatewayFailsAndNullCountAsFailed() {
        List<Sms> l = three();
        SmsSendSummary r = SmsBatchSender.sendAll(l, s -> l.indexOf(s) == 0 ? null : false, s -> { }, new SmsSendSummary());
        assertEquals(0, r.getSent());
        assertEquals(3, r.getFailed());
        assertTrue(l.stream().allMatch(s -> Boolean.FALSE.equals(s.getSentSuccessfully())));
    }

    @Test
    void errorOnOneRowDoesNotStopTheRest() {
        List<Sms> l = three();
        SmsSendSummary r = SmsBatchSender.sendAll(l, s -> {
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
        SmsSendSummary r = SmsBatchSender.sendAll(l, s -> true, s -> { throw new RuntimeException("db"); }, new SmsSendSummary());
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
