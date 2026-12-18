package com.divudi.bean.channel;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillSession;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelBookingCountRulesTest {

    @Test
    void onlineBookingWithPaidLinkIsCountedAsOnePaidBooking() {
        int paid = 0;
        if (ChannelBookingCountRules.isPaid(true, BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT)) {
            paid++;
        }
        assertTrue(paid == 1);
    }

    @Test
    void onlineBookingWithoutPaidLinkIsPaid() {
        assertTrue(ChannelBookingCountRules.isPaid(false, BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT));
    }

    @Test
    void staffBookingWithPaidLinkIsPaid() {
        assertTrue(ChannelBookingCountRules.isPaid(true, BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT));
    }

    @Test
    void bookingWithoutPaymentIsNotPaid() {
        assertFalse(ChannelBookingCountRules.isPaid(false, BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT));
        assertFalse(ChannelBookingCountRules.isPaid(false, null));
    }

    @Test
    void movedBookingIsNotPaidInTheOldSession() {
        assertFalse(ChannelBookingCountRules.isPaid(true, BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT, true, true));
        assertFalse(ChannelBookingCountRules.isPaid(true, BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT, false, true));
    }

    @Test
    void movedOnlineBookingIsPaidOnceInTheNewSession() {
        // the reschedule bill has no paid bill session of its own and is not a completed online payment
        assertTrue(ChannelBookingCountRules.isPaid(false, BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT, true, false));
    }

    @Test
    void unpaidStaffBookingStaysUnpaid() {
        assertFalse(ChannelBookingCountRules.isPaid(false, BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT, false, false));
        assertTrue(ChannelBookingCountRules.isPaid(true, BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT, false, false));
    }

    @Test
    void onlineOriginBookingIsNeverOnCall() {
        assertFalse(ChannelBookingCountRules.isOnCall(false, false, BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT, true));
        assertFalse(ChannelBookingCountRules.isOnCall(false, false, BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT, false));
        assertTrue(ChannelBookingCountRules.isOnCall(false, false, BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT, false));
        assertFalse(ChannelBookingCountRules.isOnCall(false, true, BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT, false));
        assertFalse(ChannelBookingCountRules.isOnCall(true, false, BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT, false));
    }

    private static BillSession session(BillTypeAtomic type) {
        Bill b = new Bill();
        b.setBillTypeAtomic(type);
        BillSession bs = new BillSession();
        bs.setBill(b);
        return bs;
    }

    @Test
    void loadedSessionRuleIsNullSafe() {
        assertFalse(ChannelBookingCountRules.isPaid((BillSession) null));
        assertFalse(ChannelBookingCountRules.isOnCall((BillSession) null));
        assertFalse(ChannelBookingCountRules.isPaid(new BillSession()));
        assertFalse(ChannelBookingCountRules.isOnCall(new BillSession()));
    }

    @Test
    void loadedSessionRuleOfStaffAndOnlineBookings() {
        assertTrue(ChannelBookingCountRules.isOnCall(session(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT)));
        assertFalse(ChannelBookingCountRules.isPaid(session(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT)));
        BillSession paid = session(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
        paid.setPaidBillSession(new BillSession());
        assertTrue(ChannelBookingCountRules.isPaid(paid));
        assertFalse(ChannelBookingCountRules.isOnCall(paid));
        BillSession online = session(BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT);
        assertTrue(ChannelBookingCountRules.isPaid(online));
        assertFalse(ChannelBookingCountRules.isOnCall(online));
    }

    @Test
    void loadedSessionRuleOfAMovedOnlineBooking() {
        BillSession old = session(BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT);
        BillSession moved = session(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
        moved.setRescheduledFromBillSession(old);
        old.setRescheduledToBillSession(moved);
        assertFalse(ChannelBookingCountRules.isPaid(old));
        assertTrue(ChannelBookingCountRules.isPaid(moved));
        assertFalse(ChannelBookingCountRules.isOnCall(moved));
        // a second move keeps the online origin
        BillSession moved2 = session(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
        moved2.setRescheduledFromBillSession(moved);
        moved.setRescheduledToBillSession(moved2);
        assertFalse(ChannelBookingCountRules.isPaid(moved));
        assertTrue(ChannelBookingCountRules.isPaid(moved2));
    }

    @Test
    void movedStaffBookingIsNotPaidInTheOldSession() {
        BillSession old = session(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
        old.setPaidBillSession(new BillSession());
        BillSession moved = session(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
        moved.setPaidBillSession(old.getPaidBillSession());
        moved.setRescheduledFromBillSession(old);
        old.setRescheduledToBillSession(moved);
        assertFalse(ChannelBookingCountRules.isPaid(old));
        assertTrue(ChannelBookingCountRules.isPaid(moved));
    }
}
