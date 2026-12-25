package com.divudi.bean.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.data.MessageType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.Sms;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.channel.SessionInstance;
import org.junit.jupiter.api.Test;

class SmsResendNumbersTest {

    private static Person person(String mobile) {
        Person p = new Person();
        p.setMobile(mobile);
        return p;
    }

    private static Sms patientSms(String saved, String presentMobile) {
        Patient pt = new Patient();
        pt.setPerson(person(presentMobile));
        Bill b = new Bill();
        b.setPatient(pt);
        Sms s = new Sms();
        s.setBill(b);
        s.setSmsType(MessageType.OpdBillSettle);
        s.setReceipientNumber(saved);
        return s;
    }

    @Test
    void changedPatientNumberIsFoundAndDiffers() {
        Sms s = patientSms("0710000001", "0710000002");
        String present = SmsResendNumbers.presentNumber(s);
        assertEquals("0710000002", present);
        assertTrue(SmsResendNumbers.numbersDiffer(s.getReceipientNumber(), present));
    }

    @Test
    void unchangedPatientNumberDoesNotDiffer() {
        Sms s = patientSms("710000001", " 0710000001 ");
        String present = SmsResendNumbers.presentNumber(s);
        assertFalse(SmsResendNumbers.numbersDiffer(s.getReceipientNumber(), present));
    }

    @Test
    void changedDoctorNumberIsFoundFromSession() {
        Staff staff = new Staff();
        staff.setPerson(person("0720000002"));
        SessionInstance si = new SessionInstance();
        si.setStaff(staff);
        Sms s = new Sms();
        s.setSessionInstance(si);
        s.setSmsType(MessageType.ChannelDoctorReminder);
        s.setReceipientNumber("0720000001");
        String present = SmsResendNumbers.presentNumber(s);
        assertEquals("0720000002", present);
        assertTrue(SmsResendNumbers.numbersDiffer(s.getReceipientNumber(), present));
    }

    @Test
    void smsWithNoLinkOrNoPresentNumberDoesNotDiffer() {
        Sms s = new Sms();
        s.setReceipientNumber("0710000001");
        assertNull(SmsResendNumbers.presentNumber(s));
        assertFalse(SmsResendNumbers.numbersDiffer("0710000001", null));
        assertFalse(SmsResendNumbers.numbersDiffer("0710000001", "  "));
        assertNull(SmsResendNumbers.presentNumber(patientSms("0710000001", null)));
    }

    @Test
    void collectingCentreLabSmsHasNoPresentNumber() {
        Sms s = patientSms("0770000009", "0710000002");
        s.setSmsType(MessageType.LabReport);
        Institution cc = new Institution();
        cc.setPhone("077 000 0009");
        s.getBill().setCollectingCentre(cc);
        assertNull(SmsResendNumbers.presentNumber(s));
    }

    @Test
    void labSmsToThePatientOnABillWithCentreStillComparesNumbers() {
        Sms s = patientSms("0710000001", "0710000002");
        s.setSmsType(MessageType.LabReport);
        Institution cc = new Institution();
        cc.setPhone("0770000009");
        s.getBill().setCollectingCentre(cc);
        assertEquals("0710000002", SmsResendNumbers.presentNumber(s));
        assertTrue(SmsResendNumbers.numbersDiffer(s.getReceipientNumber(), SmsResendNumbers.presentNumber(s)));
    }

    @Test
    void labSmsSavedWithCentreMobileHasNoPresentNumber() {
        Sms s = patientSms("0770000008", "0710000002");
        s.setSmsType(MessageType.LabReport);
        Institution cc = new Institution();
        cc.setPhone("0770000009");
        cc.setMobile("077 000 0008");
        s.getBill().setCollectingCentre(cc);
        assertNull(SmsResendNumbers.presentNumber(s));
    }

    @Test
    void doctorReminderIsMobileFirstAndOtherChannelTypesArePhoneFirst() {
        // both numbers set, saved number matches neither
        assertEquals("0771111111", SmsResendNumbers.pick(MessageType.ChannelDoctorReminder, "0719999999", "0771111111", "0112222222"));
        assertEquals("0112222222", SmsResendNumbers.pick(MessageType.ChannelBooking, "0719999999", "0771111111", "0112222222"));
        assertEquals("0112222222", SmsResendNumbers.pick(MessageType.ChannelDoctorArrival, "0719999999", "0771111111", "0112222222"));
        Staff staff = new Staff();
        Person p = new Person();
        p.setMobile("0771111111");
        p.setPhone("0112222222");
        staff.setPerson(p);
        SessionInstance si = new SessionInstance();
        si.setStaff(staff);
        Sms s = new Sms();
        s.setSessionInstance(si);
        s.setSmsType(MessageType.ChannelDoctorReminder);
        s.setReceipientNumber("0719999999");
        assertEquals("0771111111", SmsResendNumbers.presentNumber(s));
    }

    @Test
    void doctorPaymentSmsUsesTheStaffOfTheBill() {
        Staff staff = new Staff();
        Person p = new Person();
        p.setMobile("0771111111");
        p.setPhone("0112222222");
        staff.setPerson(p);
        Bill b = new Bill();
        b.setStaff(staff);
        Sms s = new Sms();
        s.setBill(b);
        s.setSmsType(MessageType.DoctorPayment);
        s.setReceipientNumber("0112222222");
        assertFalse(SmsResendNumbers.numbersDiffer(s.getReceipientNumber(), SmsResendNumbers.presentNumber(s)));
        s.setReceipientNumber("0719999999");
        assertTrue(SmsResendNumbers.numbersDiffer(s.getReceipientNumber(), SmsResendNumbers.presentNumber(s)));
        // neither saved: the producer's field (phone) is offered first
        assertEquals("0112222222", SmsResendNumbers.presentNumber(s));
        // saved mobile (session payment SMS) with the same mobile: same person, no dialog
        s.setReceipientNumber("771111111");
        assertFalse(SmsResendNumbers.numbersDiffer(s.getReceipientNumber(), SmsResendNumbers.presentNumber(s)));
    }

    @Test
    void noteRoundTripsAndShownNumberMustMatch() {
        String note = SmsResendNumbers.newNote("077. 123 4567");
        assertEquals(note, SmsResendNumbers.previousNumberNote(SmsResendNumbers.withNote(note, "Refused")));
        assertTrue(SmsResendNumbers.sameShownNumber("0771234567", "0771234567"));
        assertFalse(SmsResendNumbers.sameShownNumber("0771234567", "0771234568"));
        assertFalse(SmsResendNumbers.sameShownNumber("0771234567", null));
        assertFalse(SmsResendNumbers.sameShownNumber(null, null));
    }

    @Test
    void previousNumberNoteStaysOnTheReplyText() {
        String note = SmsResendNumbers.newNote("0710000001");
        assertEquals("Previous number: 0710000001. ", note);
        String first = SmsResendNumbers.withNote(note, "Gateway refused");
        assertEquals("Previous number: 0710000001. Gateway refused", first);
        // later retry: the gateway text replaces the reply, the note is read first and put back
        assertEquals(note, SmsResendNumbers.previousNumberNote(first));
        assertEquals("Previous number: 0710000001. Timeout", SmsResendNumbers.withNote(SmsResendNumbers.previousNumberNote(first), "Timeout"));
        // never twice
        assertEquals(first, SmsResendNumbers.withNote(note, first));
        assertNull(SmsResendNumbers.previousNumberNote("Gateway refused"));
        assertNull(SmsResendNumbers.previousNumberNote(null));
        assertEquals("Timeout", SmsResendNumbers.withNote(null, "Timeout"));
    }

    @Test
    void opdSmsWithCentreOnBillStillCompares() {
        Sms s = patientSms("0710000001", "0710000002");
        Institution cc = new Institution();
        cc.setPhone("0770000009");
        s.getBill().setCollectingCentre(cc);
        assertEquals("0710000002", SmsResendNumbers.presentNumber(s));
    }

    @Test
    void onlineBookingHasNoPresentNumber() {
        Sms s = patientSms("0710000001", "0710000002");
        s.setSmsType(MessageType.ChannelBooking);
        s.getBill().setOnlineBooking(new com.divudi.core.entity.OnlineBooking());
        assertNull(SmsResendNumbers.presentNumber(s));
    }

    @Test
    void numbersAreComparedByDigitsOnLastNineDigits() {
        assertFalse(SmsResendNumbers.numbersDiffer("771234567", "0771234567"));
        assertFalse(SmsResendNumbers.numbersDiffer("0771234567", "+94 77 123 4567"));
        assertFalse(SmsResendNumbers.numbersDiffer("+94 77 123 4567", "0771234567"));
        assertFalse(SmsResendNumbers.numbersDiffer("077-123-4567", "077 123 4567"));
        assertTrue(SmsResendNumbers.numbersDiffer("771234567", "0771234568"));
        assertTrue(SmsResendNumbers.numbersDiffer("0771234567", "+94 71 123 4567"));
        assertTrue(SmsResendNumbers.numbersDiffer(null, "0771234567"));
        assertTrue(SmsResendNumbers.numbersDiffer("", "0771234567"));
        assertTrue(SmsResendNumbers.numbersDiffer("abc", "0771234567"));
        assertFalse(SmsResendNumbers.numbersDiffer("0771234567", null));
        assertFalse(SmsResendNumbers.numbersDiffer("0771234567", "abc"));
    }

    @Test
    void shortNumbersCompareAllDigits() {
        assertFalse(SmsResendNumbers.numbersDiffer("1234", "12 34"));
        assertTrue(SmsResendNumbers.numbersDiffer("1234", "0771234"));
    }

    @Test
    void channelSmsUsesPhoneFirstAndNeverAsksForTheSamePerson() {
        Person p = new Person();
        p.setMobile("0771111111");
        p.setPhone("0112222222");
        // creator saved the phone: same person, no dialog
        assertEquals("0112222222", SmsResendNumbers.pick(MessageType.ChannelBooking, "0112222222", p.getMobile(), p.getPhone()));
        // creator saved the mobile (smsNumber): same person, no dialog
        assertEquals("0771111111", SmsResendNumbers.pick(MessageType.ChannelBooking, "771111111", p.getMobile(), p.getPhone()));
        // neither matches: channel order is phone first, other types mobile first
        assertEquals("0112222222", SmsResendNumbers.pick(MessageType.ChannelBooking, "0719999999", p.getMobile(), p.getPhone()));
        assertEquals("0771111111", SmsResendNumbers.pick(MessageType.OpdBillSettle, "0719999999", p.getMobile(), p.getPhone()));
        assertNull(SmsResendNumbers.pick(MessageType.OpdBillSettle, "0719999999", null, " "));
    }

    @Test
    void unknownOrMissingTypeHasNoPresentNumber() {
        Sms s = patientSms("0710000001", "0710000002");
        s.setSmsType(MessageType.CustomSMS);
        assertNull(SmsResendNumbers.presentNumber(s));
        s.setSmsType(null);
        assertNull(SmsResendNumbers.presentNumber(s));
    }

    @Test
    void doctorReminderDoesNotUseThePatient() {
        Sms s = patientSms("0710000001", "0710000002");
        s.setSmsType(MessageType.ChannelDoctorReminder);
        assertNull(SmsResendNumbers.presentNumber(s));
    }

    @Test
    void pendingChoiceMustMatchThePostedId() {
        assertTrue(SmsResendNumbers.samePending(5L, SmsResendNumbers.parseId(" 5 ")));
        assertFalse(SmsResendNumbers.samePending(5L, 6L));
        assertFalse(SmsResendNumbers.samePending(null, 5L));
        assertFalse(SmsResendNumbers.samePending(5L, null));
        assertFalse(SmsResendNumbers.samePending(null, null));
        assertNull(SmsResendNumbers.parseId("abc"));
        assertNull(SmsResendNumbers.parseId(null));
        assertNull(SmsResendNumbers.parseId(""));
    }
}
