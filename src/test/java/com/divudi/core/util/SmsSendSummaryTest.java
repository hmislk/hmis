package com.divudi.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SmsSendSummaryTest {

    private static final String L = "SMS to all Patients";

    @Test
    void blankNumbers() {
        assertTrue(SmsSendSummary.isBlank(null));
        assertTrue(SmsSendSummary.isBlank(""));
        assertTrue(SmsSendSummary.isBlank("   "));
        assertFalse(SmsSendSummary.isBlank(" 0710000000 "));
    }

    @Test
    void sentFailedAndNoPhone() {
        SmsSendSummary s = new SmsSendSummary();
        s.add(true);
        s.add(true);
        s.add(false);
        s.add(null);
        s.addNoPhone();
        assertEquals(2, s.getSent());
        assertEquals(2, s.getFailed());
        assertEquals(1, s.getNoPhone());
        assertEquals(L + ": 2 sent, 2 failed, 1 with no phone number.", s.getMessage(L));
        assertTrue(s.isError());
        assertFalse(s.isWarning());
    }

    @Test
    void sentAndFailedOnly() {
        SmsSendSummary s = new SmsSendSummary();
        s.add(true);
        s.add(false);
        assertEquals(L + ": 1 sent, 1 failed.", s.getMessage(L));
        assertTrue(s.isError());
    }

    @Test
    void allSentIsSuccess() {
        SmsSendSummary s = new SmsSendSummary();
        s.add(true);
        assertEquals(L + ": 1 sent.", s.getMessage(L));
        assertFalse(s.isError());
        assertFalse(s.isWarning());
    }

    @Test
    void sentWithSomeNoPhoneIsWarning() {
        SmsSendSummary s = new SmsSendSummary();
        s.add(true);
        s.addNoPhone();
        s.addNoPhone();
        assertEquals(L + ": 1 sent, 2 with no phone number.", s.getMessage(L));
        assertFalse(s.isError());
        assertTrue(s.isWarning());
    }

    @Test
    void failedOnlyKeepsSentZeroPart() {
        SmsSendSummary s = new SmsSendSummary();
        s.add(false);
        assertEquals(L + ": 0 sent, 1 failed.", s.getMessage(L));
        assertTrue(s.isError());
    }

    @Test
    void nothingAttemptedAndSomeWithNoPhone() {
        SmsSendSummary s = new SmsSendSummary();
        s.addNoPhone();
        s.addNoPhone();
        s.addNoPhone();
        assertEquals(L + ": no SMS was sent. 3 with no phone number.", s.getMessage(L));
        assertTrue(s.isError());
    }

    @Test
    void nothingAtAll() {
        SmsSendSummary s = new SmsSendSummary();
        assertEquals(L + ": no SMS was sent. No booking needed an SMS.", s.getMessage(L));
        assertTrue(s.isError());
    }
}
