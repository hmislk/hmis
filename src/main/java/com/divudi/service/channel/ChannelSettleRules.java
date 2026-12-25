package com.divudi.service.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.Staff;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Rules that a channel booking must pass before it is settled.
 */
public final class ChannelSettleRules {

    public static final String STAFF_MISSING_MESSAGE = "Please select the staff member.";

    private ChannelSettleRules() {
    }

    /**
     * One entry for each saved fee.
     */
    public static List<BillFee> distinctFees(List<BillFee> fees) {
        Set<Long> ids = new HashSet<>();
        List<BillFee> distinct = new ArrayList<>();
        for (BillFee fee : fees) {
            if (fee.getId() == null || ids.add(fee.getId())) {
                distinct.add(fee);
            }
        }
        return distinct;
    }

    /**
     * The staff credit limit. Exactly at the limit is allowed.
     *
     * @return the error message, or null when the staff member can take the amount
     */
    public static String staffCreditLimitError(Staff staff, double amount) {
        return staff.getCreditLimitQualified() < staff.getCurrentCreditValue() + amount
                ? "Staff credit limit exceeded. The booking was not settled." : null;
    }

    /**
     * The welfare limit of the Settle checks of the channel pages.
     *
     * @return the error message, or null when the staff member can take the amount
     */
    public static String staffWelfareLimitError(Staff staff, double amount) {
        return Math.abs(staff.getAnnualWelfareUtilized()) + amount > staff.getAnnualWelfareQualified()
                ? "No enough credit." : null;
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
