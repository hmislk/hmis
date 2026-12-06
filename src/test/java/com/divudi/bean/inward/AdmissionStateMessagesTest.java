package com.divudi.bean.inward;

import java.util.Date;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

public class AdmissionStateMessagesTest {

    @Test
    void finalBillMessageNamesUserAndTime() {
        String m = AdmissionStateMessages.finalBillSaved("alice", new Date(0));
        assertTrue(m.startsWith("The final bill for this patient was saved by alice at "));
        assertTrue(m.endsWith(". You cannot add charges."));
    }

    @Test
    void finalBillMessageDropsMissingParts() {
        assertEquals("The final bill for this patient was saved. You cannot add charges.",
                AdmissionStateMessages.finalBillSaved(" ", null));
    }

    @Test
    void checkFailedMessageTellsTheUserToTryAgain() {
        assertTrue(AdmissionStateMessages.checkFailed().endsWith("Try again."));
    }

    @Test
    void dischargedMessage() {
        assertEquals("This patient was already discharged. You cannot add charges."
                + " To add anything, first cancel all final bills, then cancel the discharge on the Interim Bill page.",
                AdmissionStateMessages.discharged(null));
        assertTrue(AdmissionStateMessages.discharged(new Date(0)).contains(" at "));
    }

    @Test
    void finalBillMessageForChangeAction() {
        assertEquals("The final bill for this patient was saved by bob. You cannot change charges.",
                AdmissionStateMessages.finalBillSaved("bob", null, "change charges"));
    }

    @Test
    void blankPersonNameFallsBackToUserName() {
        assertEquals("alice", AdmissionStateMessages.preferName(" ", "alice"));
        assertEquals("alice", AdmissionStateMessages.preferName(null, "alice"));
        assertEquals("Alice B", AdmissionStateMessages.preferName("Alice B", "alice"));
        assertTrue(AdmissionStateMessages.finalBillSaved(
                AdmissionStateMessages.preferName(" ", "alice"), null).contains(" by alice"));
    }
}
