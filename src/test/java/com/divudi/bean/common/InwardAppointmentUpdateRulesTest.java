package com.divudi.bean.common;

import java.sql.Timestamp;
import java.util.Date;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

class InwardAppointmentUpdateRulesTest {

    private static final long HOUR = 3600_000L;
    private final Date now = new Date();
    private final Date past = new Date(now.getTime() - HOUR);
    private final Date future = new Date(now.getTime() + HOUR);

    @Test
    void appointmentWithoutRoomSavesWithoutRoomChecks() {
        assertNull(InwardAppointmentUpdateRules.validate(false, false, null, null, false, now, true, true, false));
    }

    @Test
    void appointmentWithoutRoomStillNeedsDate() {
        assertEquals("Appointment Date is Missing.",
                InwardAppointmentUpdateRules.validate(false, false, null, null, false, now, false, true, false));
    }

    @Test
    void roomAppointmentNeedsRoom() {
        assertEquals("No Reserved Room Found",
                InwardAppointmentUpdateRules.validate(true, false, future, null, true, now, true, true, false));
    }

    @Test
    void changedPastStartIsRefused() {
        assertEquals("Reserved From Date not Valid",
                InwardAppointmentUpdateRules.validate(true, true, past, null, true, now, true, true, false));
    }

    @Test
    void unchangedPastStartSavesOtherEdits() {
        assertNull(InwardAppointmentUpdateRules.validate(true, true, past, null, false, now, true, true, false));
    }

    @Test
    void futureStartIsAccepted() {
        assertNull(InwardAppointmentUpdateRules.validate(true, true, future, null, true, now, true, true, false));
    }

    @Test
    void reserveToBeforeFromIsRefused() {
        assertEquals("Reserved To Date not Valid",
                InwardAppointmentUpdateRules.validate(true, true, future, now, true, now, true, true, false));
    }

    @Test
    void referringDoctorFollowsOption() {
        assertEquals("Referring Doctor is Missing.",
                InwardAppointmentUpdateRules.validate(false, false, null, null, false, now, true, false, false));
        assertNull(InwardAppointmentUpdateRules.validate(false, false, null, null, false, now, true, false, true));
        assertNull(InwardAppointmentUpdateRules.validate(true, true, future, null, true, now, true, false, true));
    }

    @Test
    void reservationChangedIgnoresTimestampTypeAndSeconds() {
        Date saved = new Timestamp(past.getTime());
        Date posted = new Date((past.getTime() / 60000L) * 60000L);
        assertFalse(InwardAppointmentUpdateRules.reservationChanged("r", "r", saved, posted, null, null));
    }

    @Test
    void reservationChangedDetectsRoomAndDateEdits() {
        assertTrue(InwardAppointmentUpdateRules.reservationChanged("r1", "r2", past, past, null, null));
        assertTrue(InwardAppointmentUpdateRules.reservationChanged("r", "r", past, future, null, null));
        assertTrue(InwardAppointmentUpdateRules.reservationChanged("r", "r", past, past, null, future));
    }

    @Test
    void samePageAppointmentAcceptsOnlyTheOpenAppointment() {
        assertTrue(InwardAppointmentUpdateRules.samePageAppointment("12", 12L));
        assertTrue(InwardAppointmentUpdateRules.samePageAppointment(" 12 ", 12L));
        assertFalse(InwardAppointmentUpdateRules.samePageAppointment("11", 12L));
    }

    @Test
    void samePageAppointmentRefusesMissingOrBadIds() {
        assertFalse(InwardAppointmentUpdateRules.samePageAppointment(null, 12L));
        assertFalse(InwardAppointmentUpdateRules.samePageAppointment("", 12L));
        assertFalse(InwardAppointmentUpdateRules.samePageAppointment("abc", 12L));
        assertFalse(InwardAppointmentUpdateRules.samePageAppointment("12", null));
    }
}
