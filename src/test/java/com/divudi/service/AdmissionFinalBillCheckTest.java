package com.divudi.service;

import java.util.Date;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

public class AdmissionFinalBillCheckTest {

    @Test
    void messageNamesUserTimeAndStep() {
        String m = AdmissionFinalBillCheck.message("alice", new Date(0), "change the room");
        assertTrue(m.startsWith("The final bill for this patient was saved by alice at "));
        assertTrue(m.endsWith(". You cannot change the room."));
    }

    @Test
    void checkFailedMessageNamesTheStep() {
        assertEquals("The system could not check the final bill for this patient, so you cannot remove a room now. Try again.",
                AdmissionFinalBillCheck.checkFailedMessage("remove a room"));
    }

    @Test
    void messageDropsMissingParts() {
        assertEquals("The final bill for this patient was saved. You cannot discharge the room.",
                AdmissionFinalBillCheck.message(" ", null, "discharge the room"));
    }
}
