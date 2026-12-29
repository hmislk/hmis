package com.divudi.bean.channel;

import com.divudi.core.entity.Bill;

/**
 * Pure rules for the cancel of a channel booking (#27158).
 */
public final class ChannelCancelRules {

    private ChannelCancelRules() {
    }

    /**
     * True when the cancel of the booking also cancels this paid bill, so the
     * page must not cancel the paid bill a second time. This is a settled
     * booking: its paid bill is a separate bill.
     * <p>
     * False for a cash booking moved to another session on By Month. That
     * booking pays itself, and the bill of its paid session is the old booking
     * bill. The page must cancel that old bill itself.
     */
    public static boolean paidBillCancelledWithBooking(Bill booking, Bill paid) {
        return booking != null
                && paid != null
                && !paid.equals(booking)
                && paid.equals(booking.getPaidBill());
    }
}
