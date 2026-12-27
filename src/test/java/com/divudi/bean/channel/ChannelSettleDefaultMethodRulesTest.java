package com.divudi.bean.channel;

import com.divudi.core.data.BillType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelSettleDefaultMethodRulesTest {

    private static final List<PaymentMethod> WITH_CASH = Arrays.asList(PaymentMethod.Card, PaymentMethod.Cash);
    private static final List<PaymentMethod> WITHOUT_CASH = Arrays.asList(PaymentMethod.Card, PaymentMethod.Slip);

    private static Bill booking(BillType type) {
        Bill b = new BilledBill();
        b.setBillType(type);
        return b;
    }

    @Test
    void cashIsTheDefaultWhenListed() {
        assertEquals(PaymentMethod.Cash, BookingControllerViewScopeMonth.settleMethodOrDefault(null, WITH_CASH));
        assertEquals(PaymentMethod.Cash, BookingControllerViewScopeMonth.settleMethodOrDefault(PaymentMethod.OnCall, WITH_CASH));
    }

    @Test
    void firstListedMethodIsTheDefaultWithoutCash() {
        assertEquals(PaymentMethod.Card, BookingControllerViewScopeMonth.settleMethodOrDefault(null, WITHOUT_CASH));
        assertEquals(PaymentMethod.Card, BookingControllerViewScopeMonth.settleMethodOrDefault(PaymentMethod.OnCall, WITHOUT_CASH));
    }

    @Test
    void chosenMethodIsKept() {
        assertEquals(PaymentMethod.Slip, BookingControllerViewScopeMonth.settleMethodOrDefault(PaymentMethod.Slip, WITH_CASH));
    }

    @Test
    void noListedMethodGivesNoDefault() {
        assertNull(BookingControllerViewScopeMonth.settleMethodOrDefault(null, Collections.emptyList()));
        assertNull(BookingControllerViewScopeMonth.settleMethodOrDefault(null, null));
    }

    @Test
    void onlyUnpaidCreditBookingsNeedSettleTotals() {
        assertTrue(BookingControllerViewScopeMonth.isUnpaidCreditBooking(booking(BillType.ChannelOnCall)));
        assertFalse(BookingControllerViewScopeMonth.isUnpaidCreditBooking(booking(BillType.ChannelCash)));
        assertFalse(BookingControllerViewScopeMonth.isUnpaidCreditBooking(booking(null)));
        assertFalse(BookingControllerViewScopeMonth.isUnpaidCreditBooking(null));

        Bill paid = booking(BillType.ChannelOnCall);
        paid.setPaidAmount(100.0);
        assertFalse(BookingControllerViewScopeMonth.isUnpaidCreditBooking(paid));

        Bill cancelled = booking(BillType.ChannelOnCall);
        cancelled.setCancelled(true);
        assertFalse(BookingControllerViewScopeMonth.isUnpaidCreditBooking(cancelled));
    }

    private static final String MANAGE_BY_MONTH = "/channel/manage_booking_by_month.xhtml";

    @Test
    void settleTotalsAreForTheByMonthManagePageOnly() {
        Bill unpaid = booking(BillType.ChannelOnCall);
        assertTrue(BookingControllerViewScopeMonth.needsSettleTotals(MANAGE_BY_MONTH, unpaid));
        assertFalse(BookingControllerViewScopeMonth.needsSettleTotals("/channel/channel_booking_by_month.xhtml", unpaid));
        assertFalse(BookingControllerViewScopeMonth.needsSettleTotals("/channel/session_instance_by_month.xhtml", unpaid));
        assertFalse(BookingControllerViewScopeMonth.needsSettleTotals("/channel/manage_booking_by_date.xhtml", unpaid));
        assertFalse(BookingControllerViewScopeMonth.needsSettleTotals(null, unpaid));
    }

    @Test
    void settledCancelledOrNewBookingGetsNoSettleTotals() {
        Bill settled = booking(BillType.ChannelOnCall);
        settled.setPaidAmount(1500.0);
        Bill cancelled = booking(BillType.ChannelOnCall);
        cancelled.setCancelled(true);
        assertFalse(BookingControllerViewScopeMonth.needsSettleTotals(MANAGE_BY_MONTH, settled));
        assertFalse(BookingControllerViewScopeMonth.needsSettleTotals(MANAGE_BY_MONTH, cancelled));
        assertFalse(BookingControllerViewScopeMonth.needsSettleTotals(MANAGE_BY_MONTH, new BilledBill()));
        assertFalse(BookingControllerViewScopeMonth.needsSettleTotals(MANAGE_BY_MONTH, null));
    }

    @Test
    void balanceIsZeroWhileTheNetTotalIsNotKnown() {
        assertEquals(0.0, BookingControllerViewScopeMonth.cashBalanceOf(null, 2000.0));
        // The page shows the opposite sign: 500 change.
        assertEquals(-500.0, BookingControllerViewScopeMonth.cashBalanceOf(1500.0, 2000.0));
        assertEquals(1500.0, BookingControllerViewScopeMonth.cashBalanceOf(1500.0, 0.0));
        assertEquals(-2000.0, BookingControllerViewScopeMonth.cashBalanceOf(0.0, 2000.0));
    }
}
