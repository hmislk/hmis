package com.divudi.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SmsSendSummaryTest {

    @Test
    void countsSentAndFailed() {
        SmsSendSummary s = new SmsSendSummary();
        s.add(true);
        s.add(false);
        s.add(null);
        s.add(true);
        assertEquals(2, s.getSent());
        assertEquals(2, s.getFailed());
        assertEquals("SMS to all Patients: 2 sent, 2 failed.", s.getMessage("SMS to all Patients"));
    }

    @Test
    void allSent() {
        SmsSendSummary s = new SmsSendSummary();
        s.add(true);
        assertEquals("X: 1 sent.", s.getMessage("X"));
    }

    @Test
    void nothingToSendSaysNoPhoneNumber() {
        assertEquals("X: no SMS was sent. No booking needed an SMS, or no phone number was found.", new SmsSendSummary().getMessage("X"));
    }
}
