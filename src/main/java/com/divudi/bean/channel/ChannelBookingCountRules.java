package com.divudi.bean.channel;

import com.divudi.core.data.BillTypeAtomic;

/**
 * Counting rules for the session list counts (P, B, C). Pure logic, no container needed.
 */
public final class ChannelBookingCountRules {

    private ChannelBookingCountRules() {
    }

    /**
     * A booking is paid when it is a completed online payment, or when its bill
     * session has a paid bill session. A staff cancel can set both, so the
     * checks are joined with "or" to count one booking one time at most.
     */
    public static boolean isPaid(boolean hasPaidBillSession, BillTypeAtomic billTypeAtomic) {
        return hasPaidBillSession
                || billTypeAtomic == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT;
    }

    /**
     * Paid count of one session. A booking that staff moved to another session is not paid
     * in the old session (its money moved with it). In the new session it is paid when the
     * first bill of its reschedule chain is a completed online payment: the moved booking
     * has a reschedule bill with no paid bill session of its own.
     * The booked count, appointment numbers and capacity do not use this rule.
     */
    public static boolean isPaid(boolean hasPaidBillSession, BillTypeAtomic billTypeAtomic,
            boolean onlineOrigin, boolean rescheduledAway) {
        if (rescheduledAway) {
            return false;
        }
        return isPaid(hasPaidBillSession, billTypeAtomic) || onlineOrigin;
    }

    /**
     * On call: not paid, not cancelled. A booking that came from a completed online payment
     * is never on call, also after a reschedule.
     */
    public static boolean isOnCall(boolean hasPaidBillSession, boolean cancelled,
            BillTypeAtomic billTypeAtomic, boolean onlineOrigin) {
        return !hasPaidBillSession && !cancelled && !onlineOrigin
                && billTypeAtomic != BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT;
    }
}
