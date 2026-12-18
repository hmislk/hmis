package com.divudi.bean.channel;

import com.divudi.core.data.BillTypeAtomic;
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
}
