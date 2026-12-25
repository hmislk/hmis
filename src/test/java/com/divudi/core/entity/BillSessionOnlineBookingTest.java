package com.divudi.core.entity;

import com.divudi.core.data.BillTypeAtomic;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class BillSessionOnlineBookingTest {

    private final OnlineBooking booking = new OnlineBooking();

    /** The first bill of an online booking: its reference bill owns the OnlineBooking. */
    private BillSession onlineSession() {
        Bill online = new Bill();
        online.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT);
        Bill reference = new Bill();
        reference.setOnlineBooking(booking);
        online.setReferenceBill(reference);
        BillSession bs = new BillSession();
        bs.setBill(online);
        online.setSingleBillSession(bs);
        return bs;
    }

    /** A staff reschedule: new bill with no patient and no reference bill. */
    private BillSession rescheduledFrom(BillSession from) {
        Bill moved = new Bill();
        moved.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
        BillSession bs = new BillSession();
        bs.setBill(moved);
        moved.setSingleBillSession(bs);
        bs.setRescheduledFromBillSession(from);
        from.setRescheduledToBillSession(bs);
        return bs;
    }

    @Test
    void onlineBookingIsFoundOnTheOnlineBill() {
        BillSession bs = onlineSession();
        assertSame(booking, bs.getOnlineBookingOfBillSession());
    }

    @Test
    void rescheduledBookingKeepsTheOnlineBooking() {
        BillSession moved = rescheduledFrom(onlineSession());
        assertSame(booking, moved.getOnlineBookingOfBillSession());
        assertSame(booking, BillSession.onlineBookingOfBill(moved.getBill()));
    }

    @Test
    void bookingMovedTwiceKeepsTheOnlineBooking() {
        BillSession moved = rescheduledFrom(rescheduledFrom(onlineSession()));
        assertSame(booking, moved.getOnlineBookingOfBillSession());
    }

    @Test
    void staffBookingHasNoOnlineBooking() {
        Bill staff = new Bill();
        staff.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
        BillSession bs = new BillSession();
        bs.setBill(staff);
        assertNull(bs.getOnlineBookingOfBillSession());
        BillSession moved = rescheduledFrom(bs);
        assertNull(moved.getOnlineBookingOfBillSession());
    }

    @Test
    void cancelBillOfRescheduledOnlineBookingPrintsTheOnlineBooking() {
        BillSession moved = rescheduledFrom(onlineSession());
        Bill cancel = new Bill();
        cancel.setBilledBill(moved.getBill());
        assertSame(booking, cancel.getOnlineBookingForPrint());
        assertNull(new Bill().getOnlineBookingForPrint());
    }

    @Test
    void movedBookingWithAReplacedPatientShowsThePatientNotTheOnlineBooking() {
        BillSession moved = rescheduledFrom(onlineSession());
        assertSame(booking, moved.getOnlineBookingOfBillSession());
        moved.getBill().setPatient(new Patient());
        assertNull(moved.getOnlineBookingOfBillSession());
    }

    @Test
    void unmovedBookingWithAPatientKeepsTheOnlineBooking() {
        BillSession bs = onlineSession();
        bs.getBill().setPatient(new Patient());
        assertSame(booking, bs.getOnlineBookingOfBillSession());
    }
}
