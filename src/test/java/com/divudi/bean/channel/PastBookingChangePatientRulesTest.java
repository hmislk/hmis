package com.divudi.bean.channel;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Patient;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class PastBookingChangePatientRulesTest {

    private Bill saved(Patient p, BillTypeAtomic type) {
        Bill b = new BilledBill();
        b.setId(10L);
        b.setPatient(p);
        b.setBillTypeAtomic(type);
        return b;
    }

    @Test
    void missingOrUnsavedBookingIsRefused() {
        assertNotNull(PastBookingController.changePatientBlockedReason(null));
        Bill unsaved = new BilledBill();
        unsaved.setPatient(new Patient());
        assertNotNull(PastBookingController.changePatientBlockedReason(unsaved));
    }

    @Test
    void bookingWithNoPatientIsRefused() {
        assertNotNull(PastBookingController.changePatientBlockedReason(
                saved(null, BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT)));
        assertNotNull(PastBookingController.changePatientBlockedReason(
                saved(null, BillTypeAtomic.CHANNEL_BOOKING_WITHOUT_PAYMENT)));
    }

    @Test
    void completedOnlinePaymentBookingIsRefused() {
        assertNotNull(PastBookingController.changePatientBlockedReason(
                saved(new Patient(), BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT)));
    }

    @Test
    void normalBookingWithPatientIsAllowed() {
        assertNull(PastBookingController.changePatientBlockedReason(
                saved(new Patient(), BillTypeAtomic.CHANNEL_BOOKING_WITHOUT_PAYMENT)));
    }
}
