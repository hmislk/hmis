package com.divudi.bean.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ChannelCancelRulesTest {

    private static Bill bill(long id) {
        Bill b = new BilledBill();
        b.setId(id);
        return b;
    }

    @Test
    public void settledBooking_paidBillIsCancelledWithIt() {
        Bill booking = bill(1);
        Bill paid = bill(2);
        booking.setPaidBill(paid);
        assertTrue(ChannelCancelRules.paidBillCancelledWithBooking(booking, paid));
    }

    @Test
    public void settledThenMovedBooking_keepsThePaidBill() {
        Bill paid = bill(2);
        Bill oldBooking = bill(1);
        oldBooking.setPaidBill(paid);
        Bill movedBooking = bill(3);
        movedBooking.setPaidBill(oldBooking.getPaidBill());
        assertTrue(ChannelCancelRules.paidBillCancelledWithBooking(movedBooking, paid));
    }

    @Test
    public void cashBookingMovedOnByMonth_oldBillIsNotCancelledWithIt() {
        Bill oldBill = bill(1);
        oldBill.setPaidBill(oldBill);
        Bill movedBooking = bill(3);
        movedBooking.setPaidBill(movedBooking);
        assertFalse(ChannelCancelRules.paidBillCancelledWithBooking(movedBooking, oldBill));
    }

    @Test
    public void bookingThatPaysItself_isNotASeparatePaidBill() {
        Bill booking = bill(1);
        booking.setPaidBill(booking);
        assertFalse(ChannelCancelRules.paidBillCancelledWithBooking(booking, booking));
    }

    @Test
    public void missingBills_areFalse() {
        Bill booking = bill(1);
        assertFalse(ChannelCancelRules.paidBillCancelledWithBooking(booking, bill(2)));
        assertFalse(ChannelCancelRules.paidBillCancelledWithBooking(booking, null));
        assertFalse(ChannelCancelRules.paidBillCancelledWithBooking(null, bill(2)));
    }

    @Test
    public void sameIdOnDifferentObjects_isTheSameBill() {
        Bill booking = bill(1);
        booking.setPaidBill(bill(2));
        assertTrue(ChannelCancelRules.paidBillCancelledWithBooking(booking, bill(2)));
    }
}
