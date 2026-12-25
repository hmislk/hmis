package com.divudi.bean.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Patient;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ChannelSettleFreshBookingRulesTest {

    private static Patient patient(Long id) {
        Patient p = new Patient();
        p.setId(id);
        return p;
    }

    private static Bill booking(Long patientId) {
        Bill b = new BilledBill();
        b.setPatient(patient(patientId));
        return b;
    }

    @Test
    void openBookingWithSamePatientMaySettle() {
        assertNull(BookingControllerViewScope.freshBookingSettleError(booking(5L), booking(5L)));
        assertNull(BookingControllerViewScope.freshBookingSettleError(null, booking(5L)));
    }

    @Test
    void paidBookingIsRefused() {
        Bill fresh = booking(5L);
        fresh.setPaidAmount(100.0);
        assertEquals("Payment Already Settled.", BookingControllerViewScope.freshBookingSettleError(fresh, booking(5L)));
        Bill fresh2 = booking(5L);
        fresh2.setPaidBill(new BilledBill());
        assertEquals("Payment Already Settled.", BookingControllerViewScope.freshBookingSettleError(fresh2, booking(5L)));
    }

    @Test
    void cancelledBookingIsRefused() {
        Bill fresh = booking(5L);
        fresh.setCancelled(true);
        assertEquals("Booking was cancelled. Reload.", BookingControllerViewScope.freshBookingSettleError(fresh, booking(5L)));
    }

    @Test
    void refundedBookingIsRefused() {
        Bill fresh = booking(5L);
        fresh.setRefunded(true);
        assertEquals("Booking was refunded. Reload.", BookingControllerViewScope.freshBookingSettleError(fresh, booking(5L)));
    }

    @Test
    void changedPatientIsRefused() {
        assertEquals("Patient was changed. Reload.", BookingControllerViewScope.freshBookingSettleError(booking(6L), booking(5L)));
        Bill noPatient = new BilledBill();
        assertEquals("Patient was changed. Reload.", BookingControllerViewScope.freshBookingSettleError(noPatient, booking(5L)));
    }
}
