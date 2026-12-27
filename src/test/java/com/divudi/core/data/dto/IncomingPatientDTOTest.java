package com.divudi.core.data.dto;

import java.util.Date;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

/**
 * Rows of the Incoming tab on the Nursing Work Bench (#26799).
 */
public class IncomingPatientDTOTest {

    @Test
    void transferShowsTheSendingWard() {
        IncomingPatientDTO dto = new IncomingPatientDTO(1L, 2L, "BHT-1", "Room B1",
                3L, "Room A1", "Ward A", new Date(0));
        assertFalse(dto.isAdmissionHandover());
        assertEquals("Transfer", dto.getTypeLabel());
        assertEquals("Ward A", dto.getSendingWard());
    }

    @Test
    void admissionHandoverShowsAdmissionDesk() {
        IncomingPatientDTO dto = new IncomingPatientDTO(1L, 2L, "BHT-1", "Room B1",
                null, null, null, new Date(0));
        assertTrue(dto.isAdmissionHandover());
        assertEquals("Admission", dto.getTypeLabel());
        assertEquals("Admission Desk", dto.getSendingWard());
    }

    @Test
    void transferWithNoWardFallsBackToTheRoom() {
        IncomingPatientDTO dto = new IncomingPatientDTO(1L, 2L, "BHT-1", "Room B1",
                3L, "Room A1", " ", new Date(0));
        assertEquals("Room A1", dto.getSendingWard());
    }
}
