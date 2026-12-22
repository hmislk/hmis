package com.divudi.bean.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.entity.Bill;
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
        Sms s = patientSms("0710000001", " 0710000001 ");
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
}
