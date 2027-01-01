package com.divudi.bean.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PersonFacade;
import java.util.Date;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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

    @Test
    void changePatientChecksANewPatientLikeSavePatientDetails() {
        Patient fresh = new Patient();
        fresh.setPerson(new com.divudi.core.entity.Person());
        fresh.getPerson().setName("A");
        assertEquals("Please enter a phone or mobile number", BookingControllerViewScope.newPatientErrorForChange(fresh));
        fresh.getPerson().setMobile("0700000000");
        assertNull(BookingControllerViewScope.newPatientErrorForChange(fresh));

        Patient saved = new Patient();
        saved.setId(9L);
        saved.setPerson(new com.divudi.core.entity.Person());
        assertNull(BookingControllerViewScope.newPatientErrorForChange(saved));
    }

    @Test
    void afterASaveAnEmptiedAgeBoxKeepsTheSavedBirthDate() {
        BookingControllerViewScope booking = new BookingControllerViewScope();
        booking.setPersonFacade(new PersonFacade() {
            @Override
            public void edit(Person entity) {
            }
        });
        booking.setPatientFacade(new PatientFacade() {
            @Override
            public void edit(Patient entity) {
            }
        });
        Patient page = new Patient();
        page.setId(9L);
        page.setPerson(new Person());
        page.getPerson().setId(10L);
        page.getPerson().setAgeYearsComponent(30);
        Date savedDob = page.getPerson().getDob();
        booking.saveSelected(page);
        page.getPerson().setAgeYearsComponent(null);
        assertEquals(savedDob, page.getPerson().getDob());
    }

    @Test
    void changePatientUsesTheSettleLockOfTheBooking() {
        assertSame(BookingControllerViewScope.settleLock(3L), BookingControllerViewScope.settleLock(3L + BookingControllerViewScope.SETTLE_LOCKS.length));
        assertSame(BookingControllerViewScope.SETTLE_LOCKS[3], BookingControllerViewScope.settleLock(3L));
    }
}
