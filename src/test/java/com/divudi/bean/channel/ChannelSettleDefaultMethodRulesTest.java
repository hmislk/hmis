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
}
