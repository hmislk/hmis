package com.divudi.service.channel;

import com.divudi.core.entity.Bill;

/**
 * Rules that a channel booking must pass before it is settled.
 */
public final class ChannelSettleRules {

    private ChannelSettleRules() {
    }

    /**
     * Checks the booking as read again from the database against the patient on the page.
     *
     * @return the error message, or null when the settle may go on
     */
    public static String freshBookingError(Bill freshBookingBill, Long pagePatientId) {
        if (freshBookingBill == null) {
            return null;
        }
        if (freshBookingBill.getPaidAmount() != 0 || freshBookingBill.getPaidBill() != null) {
            return "Payment Already Settled.";
        }
        if (freshBookingBill.isCancelled()) {
            return "Booking was cancelled. Reload.";
        }
        if (freshBookingBill.isRefunded()) {
            return "Booking was refunded. Reload.";
        }
        Long freshPatientId = freshBookingBill.getPatient() == null ? null : freshBookingBill.getPatient().getId();
        if (pagePatientId != null && !pagePatientId.equals(freshPatientId)) {
            return "Patient was changed. Reload.";
        }
        return null;
    }
}
