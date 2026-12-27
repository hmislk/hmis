package com.divudi.bean.common;

import java.util.Date;

/**
 * Validation rules for Manage Appointment (inward) Update. Kept free of
 * JSF and EJB types so the rules can be unit tested.
 *
 * A room appointment is one that has a reservation. Any other appointment
 * (procedure, consultant, department) has no room and needs no room checks.
 */
public final class InwardAppointmentUpdateRules {

    private InwardAppointmentUpdateRules() {
    }

    /**
     * True when the room or the reservation dates differ from the saved values.
     * Used so that a room appointment whose start time has passed can still
     * save other edits.
     */
    public static boolean reservationChanged(Object savedRoom, Object newRoom,
            Date savedFrom, Date newFrom, Date savedTo, Date newTo) {
        return !same(savedRoom, newRoom) || !same(savedFrom, newFrom) || !same(savedTo, newTo);
    }

    /**
     * @return an error message, or null when the update may go ahead.
     */
    public static String validate(boolean roomAppointment,
            boolean roomSelected,
            Date reservedFrom,
            Date reservedTo,
            boolean reservationChanged,
            Date now,
            boolean appointmentDatePresent,
            boolean referringDoctorPresent,
            boolean referringDoctorOptional) {
        if (roomAppointment) {
            if (!roomSelected) {
                return "No Reserved Room Found";
            }
            if (reservedFrom == null) {
                return "Reserved From Date not Valid";
            }
            if (reservationChanged && reservedFrom.before(now)) {
                return "Reserved From Date not Valid";
            }
            // reservedToDate is optional (#23618) - only validate it when set.
            if (reservedTo != null && reservedTo.before(reservedFrom)) {
                return "Reserved To Date not Valid";
            }
        }
        if (!appointmentDatePresent) {
            return "Appointment Date is Missing.";
        }
        if (!referringDoctorPresent && !referringDoctorOptional) {
            return "Referring Doctor is Missing.";
        }
        return null;
    }

    /**
     * True when the appointment id that the page sent is the appointment open
     * in the session. False when the id is missing, is not a number, or is a
     * different appointment, for example one opened later in another tab.
     */
    public static boolean samePageAppointment(String submittedId, Long currentId) {
        if (submittedId == null || currentId == null) {
            return false;
        }
        try {
            return Long.valueOf(submittedId.trim()).equals(currentId);
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static boolean same(Object a, Object b) {
        if (a instanceof Date && b instanceof Date) {
            // The date picker shows minutes only and a database value may be a
            // java.sql.Timestamp, so compare at minute precision by time value.
            return ((Date) a).getTime() / 60000L == ((Date) b).getTime() / 60000L;
        }
        return a == null ? b == null : a.equals(b);
    }
}
