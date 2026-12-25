package com.divudi.bean.channel;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.channel.SessionInstance;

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

    /**
     * True when the booking came from a completed online payment, also after staff moved it.
     * Only a session with a rescheduledFrom walks the chain.
     */
    private static boolean onlineOrigin(BillSession bs) {
        return bs.getRescheduledFromBillSession() != null && BillSession.onlineOriginBill(bs) != null;
    }

    /**
     * The one paid rule for a loaded bill session. Every loop that counts P calls this.
     * Null safe: a session without a bill is not paid.
     */
    public static boolean isPaid(BillSession bs) {
        if (bs == null || bs.getBill() == null) {
            return false;
        }
        return isPaid(bs.getPaidBillSession() != null, bs.getBill().getBillTypeAtomic(),
                onlineOrigin(bs), bs.getRescheduledToBillSession() != null);
    }

    /**
     * The one on-call rule for a loaded bill session. Null safe.
     */
    public static boolean isOnCall(BillSession bs) {
        if (bs == null || bs.getBill() == null) {
            return false;
        }
        return isOnCall(bs.getPaidBillSession() != null, bs.getBill().isCancelled(),
                bs.getBill().getBillTypeAtomic(), onlineOrigin(bs));
    }

    /**
     * Copies the stored counts of a freshly recounted session instance to a copy that a page
     * holds, so the page copy is not stale and a later save of it does not write old counts.
     */
    public static void copyCounts(SessionInstance from, SessionInstance to) {
        if (from == null || to == null || from == to) {
            return;
        }
        to.setBookedPatientCount(from.getBookedPatientCount());
        to.setPaidPatientCount(from.getPaidPatientCount());
        to.setCompletedPatientCount(from.getCompletedPatientCount());
        to.setCancelPatientCount(from.getCancelPatientCount());
        to.setRefundedPatientCount(from.getRefundedPatientCount());
        to.setOnCallPatientCount(from.getOnCallPatientCount());
        to.setReservedBookingCount(from.getReservedBookingCount());
        to.setNextAvailableAppointmentNumber(from.getNextAvailableAppointmentNumber());
        to.setRemainingPatientCount(from.getRemainingPatientCount());
    }

    /**
     * The distinct sessions to recount after a move: the old and the new one, each once.
     */
    public static java.util.List<SessionInstance> sessionsToRecount(SessionInstance oldSession, SessionInstance newSession) {
        java.util.List<SessionInstance> list = new java.util.ArrayList<>();
        if (oldSession != null) {
            list.add(oldSession);
        }
        boolean same = newSession == oldSession
                || (oldSession != null && newSession != null && oldSession.getId() != null
                && oldSession.getId().equals(newSession.getId()));
        if (newSession != null && !same) {
            list.add(newSession);
        }
        return list;
    }
}
