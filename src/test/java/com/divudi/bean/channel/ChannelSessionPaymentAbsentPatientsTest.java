package com.divudi.bean.channel;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.ServiceSession;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.facade.BillSessionFacade;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pay Session blocks the selected absent patients, and only those (#27075).
 */
class ChannelSessionPaymentAbsentPatientsTest {

    private boolean absentInDatabase;
    private final BillFee absent = fee("Absent Patient", 8, true);
    private final BillFee present = fee("Present Patient", 9, false);

    @Test
    void selectedAbsentPatientIsBlockedAndNamed() {
        ChannelStaffPaymentBillController c = controller(false, false);
        c.setPayingBillFees(Arrays.asList(absent, present));

        String error = c.getSessionAbsentPatientsError();
        assertTrue(error.contains("Absent Patient (Appointment No 8)"), error);
        assertFalse(error.contains("Present Patient"), error);
    }

    @Test
    void unselectedAbsentPatientIsNotAnError() {
        ChannelStaffPaymentBillController c = controller(false, false);
        c.setPayingBillFees(Collections.singletonList(present));

        assertEquals("", c.getSessionAbsentPatientsError());
        assertEquals("", c.getAbsentPatientsWarning());
    }

    @Test
    void optionAllowsThePaymentWithAWarning() {
        assertAllowedWithWarning(controller(false, true));
    }

    @Test
    void paidAppointmentOnlySessionAllowsThePaymentWithAWarning() {
        assertAllowedWithWarning(controller(true, false));
    }

    @Test
    void payDoctorSavesNothingWhenAnAbsentPatientIsSelected() {
        ChannelStaffPaymentBillController c = controller(false, false);
        c.setPayingBillFees(Arrays.asList(absent, present));
        absentInDatabase = true;

        assertTrue(pay(c).contains("Absent patients are selected"));
    }

    @Test
    void patientMarkedAbsentAfterTheListLoadedIsBlocked() {
        ChannelStaffPaymentBillController c = controller(false, false);
        c.setPayingBillFees(Collections.singletonList(present));
        absentInDatabase = true;

        assertTrue(pay(c).contains("Present Patient (Appointment No 9)"));
    }

    @Test
    void newlyAbsentPatientStopsOnceWhenThePaymentIsAllowed() {
        ChannelStaffPaymentBillController c = controller(true, false);
        c.setPayingBillFees(Collections.singletonList(present));
        absentInDatabase = true;

        assertTrue(pay(c).contains("Check the warning and click Pay Doctor again"));
        // The page shows the warning now and sends it back, so the later checks run
        c.setWarnedAbsentBookings(c.getWarnedAbsentBookings());
        assertTrue(pay(c).contains("Total Paying Amount is zero"));
    }

    @Test
    void clickBeforeTheWarningShowsIsStoppedWhenThePaymentIsAllowed() {
        ChannelStaffPaymentBillController c = controller(false, true);
        c.setPayingBillFees(Collections.singletonList(absent));
        absentInDatabase = true;
        // The hidden field is still empty: the selection update did not return yet
        c.setWarnedAbsentBookings("");

        assertTrue(pay(c).contains("Check the warning and click Pay Doctor again"));
    }

    @Test
    void unselectingAnAbsentPatientIsNotStoppedByTheOldWarning() {
        ChannelStaffPaymentBillController c = controller(false, false);
        c.setPayingBillFees(Collections.singletonList(present));
        c.setWarnedAbsentBookings("8");

        assertTrue(pay(c).contains("Total Paying Amount is zero"));
    }

    @Test
    void zeroTotalIsStoppedWhenAnAbsentPatientIsOnlyListed() {
        ChannelStaffPaymentBillController c = controller(false, false);
        c.setDueBillFees(Collections.singletonList(absent));
        c.setPayingBillFees(Collections.emptyList());

        assertTrue(pay(c).contains("Total Paying Amount is zero"));
    }

    private String pay(ChannelStaffPaymentBillController c) {
        RecordingFacesContext context = new RecordingFacesContext();
        context.install();
        try {
            c.settleSessionPaymentBill();
        } finally {
            context.uninstall();
        }
        // No facade is set, so a payment that is not stopped fails the test
        assertEquals(1, context.messages.size(), context.messages.toString());
        assertFalse(c.getPrintPreview());
        return context.messages.get(0);
    }

    private void assertAllowedWithWarning(ChannelStaffPaymentBillController c) {
        c.setPayingBillFees(Arrays.asList(absent, present));
        assertTrue(c.isAbsentPatientsAllowedInSessionPayment());
        assertEquals("", c.getSessionAbsentPatientsError());
        assertTrue(c.getAbsentPatientsWarning().contains("Absent Patient (Appointment No 8)"));
    }

    private ChannelStaffPaymentBillController controller(boolean paidAppointmentsOnly, boolean optionOn) {
        ServiceSession setup = new ServiceSession();
        setup.setPaidAppointmentsOnly(paidAppointmentsOnly);
        SessionInstance session = new SessionInstance();
        session.setOriginatingSession(setup);

        ChannelStaffPaymentBillController c = new ChannelStaffPaymentBillController();
        c.configOptionApplicationController = new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return ChannelStaffPaymentBillController.CONFIG_ALLOW_ABSENT_PATIENTS_IN_PAY_SESSION.equals(key)
                        ? optionOn : defaultValue;
            }
        };
        c.billSessionFacade = new BillSessionFacade() {
            @Override
            public List<?> findLightsByJpqlStrict(String jpql, Map<String, Object> parameters) {
                return ((List<?>) parameters.get("ids")).stream()
                        .map(id -> new Object[]{id, absentInDatabase})
                        .collect(Collectors.toList());
            }
        };
        c.setSessionInstance(session);
        return c;
    }

    private static BillFee fee(String name, int serialNo, boolean isAbsent) {
        Person person = new Person();
        person.setName(name);
        Patient patient = new Patient();
        patient.setPerson(person);
        BillSession booking = new BillSession();
        booking.setId((long) serialNo);
        booking.setSerialNo(serialNo);
        booking.setAbsent(isAbsent);
        Bill bill = new BilledBill();
        bill.setPatient(patient);
        bill.setSingleBillSession(booking);
        BillFee fee = new BillFee();
        fee.setBill(bill);
        // Nothing is due, so an allowed payment stops at the zero total check
        fee.setFeeValue(1000);
        fee.setPaidValue(1000);
        return fee;
    }
}
