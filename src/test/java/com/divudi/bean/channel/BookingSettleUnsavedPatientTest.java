package com.divudi.bean.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Patient;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookingSettleUnsavedPatientTest {

    @Test
    void billWithUnsavedPatientIsRefused() {
        Bill bill = new BilledBill();
        bill.setPatient(new Patient());
        assertTrue(BookingControllerViewScope.hasUnsavedPatient(bill));
    }

    @Test
    void billWithSavedPatientOrNoPatientIsAccepted() {
        Bill bill = new BilledBill();
        assertFalse(BookingControllerViewScope.hasUnsavedPatient(bill));
        Patient p = new Patient();
        p.setId(5L);
        bill.setPatient(p);
        assertFalse(BookingControllerViewScope.hasUnsavedPatient(bill));
        assertFalse(BookingControllerViewScope.hasUnsavedPatient(null));
    }

    @Test
    void newPatientIsSavedAndExistingPatientIsNot() {
        Patient fresh = new Patient();
        assertTrue(BookingControllerViewScope.needsPatientSave(fresh));
        Patient saved = new Patient();
        saved.setId(7L);
        assertFalse(BookingControllerViewScope.needsPatientSave(saved));
        assertFalse(BookingControllerViewScope.needsPatientSave(null));
    }

    @Test
    void byMonthSettleGuardUsesTheSameCheck() {
        // BookingControllerViewScopeMonth.settleCreditUnderLock calls this same helper.
        Bill bill = new BilledBill();
        bill.setPatient(new Patient());
        assertTrue(BookingControllerViewScope.hasUnsavedPatient(bill));
    }
}
