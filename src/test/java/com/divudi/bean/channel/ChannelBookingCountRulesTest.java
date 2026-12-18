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
}
