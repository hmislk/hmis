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
}
