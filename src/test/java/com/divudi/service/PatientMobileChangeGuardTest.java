package com.divudi.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.WebUser;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PatientMobileChangeGuardTest {

    /** Guard with the database, session and config replaced by fields. */
    static class TestGuard extends PatientMobileChangeGuard {

        boolean enabled = true;
        long balance = 0L;
        boolean privilege = false;
        String saved = "0771234567";
        Patient patientOfPerson;
        final List<String> audits = new ArrayList<>();

        @Override
        boolean isEnabled() {
            return enabled;
        }

        @Override
        long balanceOf(Patient patient) {
            return balance;
        }

        @Override
        boolean hasPrivilege() {
            return privilege;
        }

        @Override
        WebUser currentUser() {
            return null;
        }

        @Override
        String savedMobileOfPatient(Long patientId) {
            return saved;
        }

        @Override
        String savedMobileOfPerson(Long personId) {
            return saved;
        }

        @Override
        Patient patientOfPerson(Long personId) {
            return patientOfPerson;
        }

        @Override
        void auditChange(Long patientId, String oldMobile, String newMobile) {
            audits.add(patientId + ":" + maskMobile(oldMobile) + ">" + maskMobile(newMobile));
        }
    }

    private static Patient patientWithMobile(String mobile) {
        Person person = new Person();
        person.setId(5L);
        person.setMobile(mobile);
        Patient patient = new Patient();
        patient.setId(9L);
        patient.setPerson(person);
        return patient;
    }

    @Test
    void patientWithoutPointsMayChangeTheNumber() {
        TestGuard g = new TestGuard();
        g.balance = 0L;
        g.checkAndAudit(patientWithMobile("0779999999"));
        assertTrue(g.audits.isEmpty());
        assertNull(g.refusalFor(patientWithMobile("0779999999")));
    }

    @Test
    void patientWithPointsAndNoPrivilegeIsRefused() {
        TestGuard g = new TestGuard();
        g.balance = 120L;
        Patient p = patientWithMobile("0779999999");
        assertThrows(PatientMobileChangeException.class, () -> g.checkAndAudit(p));
        assertEquals(PatientMobileChangeGuard.REFUSAL, g.refusalFor(p));
        assertTrue(g.audits.isEmpty());
    }

    @Test
    void patientWithPointsAndPrivilegeIsAllowedAndAudited() {
        TestGuard g = new TestGuard();
        g.balance = 120L;
        g.privilege = true;
        Patient p = patientWithMobile("0779999999");
        g.checkAndAudit(p);
        assertEquals(1, g.audits.size());
        assertEquals("9:*******567>*******999", g.audits.get(0));
        assertNull(g.refusalFor(p));
    }

    @Test
    void sameNumberIsNotAChangeAndNotAudited() {
        TestGuard g = new TestGuard();
        g.balance = 120L;
        g.privilege = true;
        g.checkAndAudit(patientWithMobile("0771234567"));
        g.checkAndAudit(patientWithMobile("077 123 4567"));
        assertTrue(g.audits.isEmpty());
        g.privilege = false;
        g.checkAndAudit(patientWithMobile("077-123-4567"));
    }

    @Test
    void featureOffMeansNoCheck() {
        TestGuard g = new TestGuard();
        g.enabled = false;
        g.balance = 120L;
        g.checkAndAudit(patientWithMobile("0779999999"));
        assertTrue(g.audits.isEmpty());
    }

    @Test
    void newPatientIsNotChecked() {
        TestGuard g = new TestGuard();
        g.balance = 120L;
        Patient p = patientWithMobile("0779999999");
        p.setId(null);
        g.checkAndAudit(p);
        assertTrue(g.audits.isEmpty());
    }

    @Test
    void personSavePathIsGuardedToo() {
        TestGuard g = new TestGuard();
        g.balance = 50L;
        Patient p = patientWithMobile("0779999999");
        g.patientOfPerson = p;
        assertThrows(PatientMobileChangeException.class, () -> g.checkAndAudit(p.getPerson()));
        g.privilege = true;
        g.checkAndAudit(p.getPerson());
        assertEquals(1, g.audits.size());
    }

    @Test
    void personWithoutPatientIsIgnored() {
        TestGuard g = new TestGuard();
        g.balance = 50L;
        Person person = new Person();
        person.setId(7L);
        person.setMobile("0779999999");
        g.checkAndAudit(person);
        assertTrue(g.audits.isEmpty());
    }

    @Test
    void maskKeepsTheLastThreeDigits() {
        assertEquals("*******567", PatientMobileChangeGuard.maskMobile("0771234567"));
        assertEquals("", PatientMobileChangeGuard.maskMobile(null));
        assertEquals("**", PatientMobileChangeGuard.maskMobile("12"));
    }
}
