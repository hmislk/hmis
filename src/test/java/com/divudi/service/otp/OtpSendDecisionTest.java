package com.divudi.service.otp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Calendar;
import org.junit.jupiter.api.Test;

class OtpSendDecisionTest {

    @Test
    void acceptedSmsIsSent() {
        assertEquals(OtpSendDecision.Outcome.SENT, OtpSendDecision.decide(true, false));
        assertTrue(OtpSendDecision.codeStaysValid(OtpSendDecision.Outcome.SENT));
    }

    @Test
    void noAnswerIsNotConfirmedAndTheCodeStaysValid() {
        OtpSendDecision.Outcome o = OtpSendDecision.decide(false, true);
        assertEquals(OtpSendDecision.Outcome.NOT_CONFIRMED, o);
        assertTrue(OtpSendDecision.codeStaysValid(o));
    }

    @Test
    void refusedSmsIsNotSentAndTheCodeIsClosed() {
        OtpSendDecision.Outcome o = OtpSendDecision.decide(false, false);
        assertEquals(OtpSendDecision.Outcome.REFUSED, o);
        assertFalse(OtpSendDecision.codeStaysValid(o));
    }

    @Test
    void messageTellsTheSmsCanArriveLateAndShowsTheEndTime() {
        Calendar c = Calendar.getInstance();
        c.set(2026, Calendar.DECEMBER, 23, 14, 5, 0);
        String m = OtpSendDecision.notConfirmedMessage(c.getTime());
        assertTrue(m.contains("did not confirm"));
        assertTrue(m.contains("can arrive late"));
        assertTrue(m.endsWith("The code is valid until 14:05."));
        assertFalse(OtpSendDecision.notConfirmedMessage(null).contains("valid until"));
    }
}
