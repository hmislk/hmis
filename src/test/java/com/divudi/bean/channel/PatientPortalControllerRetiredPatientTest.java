package com.divudi.bean.channel;

import com.divudi.bean.common.PatientControllerRetiredPatientTest;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.facade.PatientFacade;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Issue #26640: the portal never starts a payment for a merged-away patient, and an unbooked payment is not reported as a success. */
class PatientPortalControllerRetiredPatientTest {

    private PatientControllerRetiredPatientTest.TestFacesContext faces;

    @BeforeEach
    void setUpFaces() {
        faces = new PatientControllerRetiredPatientTest.TestFacesContext();
    }

    @AfterEach
    void releaseFaces() {
        faces.release();
    }

    private static PatientPortalController portal(PatientControllerRetiredPatientTest.FakePatientFacade f) {
        PatientPortalController c = new PatientPortalController();
        c.patientFacade = f;
        Patient p = new Patient();
        p.setId(5L);
        c.setPatient(p);
        c.setSelectedSessionInstance(new SessionInstance());
        return c;
    }

    @Test
    void navigateToPayBooking_stopsBeforeCheckout_whenPatientRetired() {
        PatientControllerRetiredPatientTest.FakePatientFacade f = new PatientControllerRetiredPatientTest.FakePatientFacade();
        f.answer = 1;
        // bookingController and paymentGatewayController are not set: reaching the checkout would fail with a NullPointerException.
        assertNull(portal(f).navigateToPayBooking());
        assertEquals(1, faces.messages.size());
        assertEquals(PatientFacade.RETIRED_PATIENT_MESSAGE, faces.messages.get(0).getSummary());
    }

    @Test
    void navigateToPayBooking_stopsBeforeCheckout_whenTheCheckFails() {
        PatientControllerRetiredPatientTest.FakePatientFacade f = new PatientControllerRetiredPatientTest.FakePatientFacade();
        f.fail = true;
        assertNull(portal(f).navigateToPayBooking());
        assertEquals(PatientFacade.PATIENT_CHECK_FAILED_MESSAGE, faces.messages.get(0).getSummary());
    }

    @Test
    void booking_andCompleteBookingChecked_returnFalse_whenNothingWasBooked() {
        PatientPortalController c = new PatientPortalController();
        // No session instance: no booking is made, and a stale booking is dropped.
        assertFalse(c.booking());
        assertFalse(c.completeBookingChecked());
    }

    private static class FakeBookingController extends BookingController {

        Patient bookedFor;

        @Override
        public com.divudi.core.entity.BillSession addChannelBookingForOnlinePayment() {
            bookedFor = getPatient();
            return new com.divudi.core.entity.BillSession();
        }
    }

    private static class FakeMergeService extends com.divudi.service.patient.PatientMergeService {

        Patient kept;

        @Override
        public Patient resolveKeptPatient(Patient p) {
            return kept;
        }
    }

    @Test
    void booking_booksOnTheKeptPatient_whenThePatientWasMergedAway() {
        PatientPortalController c = portal(new PatientControllerRetiredPatientTest.FakePatientFacade());
        FakeBookingController booking = new FakeBookingController();
        FakeMergeService merge = new FakeMergeService();
        merge.kept = new Patient();
        merge.kept.setId(7L);
        c.bookingController = booking;
        c.patientMergeService = merge;
        assertTrue(c.booking());
        assertEquals(7L, booking.bookedFor.getId());
        assertEquals(7L, c.getPatient().getId());
    }

    @Test
    void booking_keepsThePatient_whenNoKeptPatientIsFound() {
        PatientPortalController c = portal(new PatientControllerRetiredPatientTest.FakePatientFacade());
        FakeBookingController booking = new FakeBookingController() {
            @Override
            public com.divudi.core.entity.BillSession addChannelBookingForOnlinePayment() {
                return null; // the booking refuses a retired patient that is not merged
            }
        };
        c.bookingController = booking;
        c.patientMergeService = new FakeMergeService();
        assertFalse(c.booking());
        assertEquals(5L, c.getPatient().getId());
    }
}
