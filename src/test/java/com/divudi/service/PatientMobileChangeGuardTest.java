package com.divudi.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.entity.AuditEvent;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.WebUser;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class PatientMobileChangeGuardTest {

    /** Guard with the database, session and config replaced by fields. */
    static class TestGuard extends PatientMobileChangeGuard {

        boolean enabled = true;
        long balance = 0L;
        boolean privilege = false;
        boolean actingUserHasPrivilege = false;
        String saved = "0771234567";
        Patient patientOfPerson;
        final List<AuditEvent> audits = new ArrayList<>();
        final List<String> messages = new ArrayList<>();

        @Override
        boolean isEnabled() {
            return enabled;
        }

        final List<String> events = new ArrayList<>();
        final java.util.Set<String> txKeys = new java.util.HashSet<>();

        @Override
        boolean firstInTransaction(String key) {
            return txKeys.add(key);
        }

        @Override
        long balanceOf(Patient patient) {
            events.add("balance");
            return balance;
        }

        @Override
        boolean userHasPrivilege(WebUser user) {
            return actingUserHasPrivilege;
        }

        @Override
        boolean sessionHasPrivilege() {
            return privilege;
        }

        @Override
        WebUser sessionUser() {
            return sessionUser;
        }

        WebUser sessionUser;

        @Override
        String savedMobileOfPatient(Long patientId) {
            events.add("saved");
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
        void saveAudit(AuditEvent audit) {
            audits.add(audit);
        }

        @Override
        void tellUser(String message) {
            messages.add(message);
        }
    }

    @AfterEach
    void clearActing() {
        PatientMobileChangeGuard.clearActingUser();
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
        Patient p = patientWithMobile("0779999999");
        assertNull(g.beforeSave(p));
        assertEquals("0779999999", p.getPerson().getMobile());
        assertTrue(g.messages.isEmpty());
        assertNull(g.restoreIfRefused(p));
    }

    @Test
    void refusedChangeKeepsTheSavedNumberAndDoesNotThrow() {
        TestGuard g = new TestGuard();
        g.balance = 120L;
        Patient p = patientWithMobile("0779999999");
        p.getPerson().setName("other edit");
        assertNull(g.beforeSave(p));
        assertEquals("0771234567", p.getPerson().getMobile());
        assertEquals(Long.valueOf(771234567L), p.getPatientMobileNumber());
        assertEquals("other edit", p.getPerson().getName());
        assertEquals(1, g.messages.size());
        assertEquals(1, g.audits.size());
        assertEquals("Patient mobile change refused", g.audits.get(0).getEventTrigger());
        assertEquals("*******999", g.audits.get(0).getAfterJson());
        assertEquals(PatientMobileChangeGuard.REFUSAL, g.restoreIfRefused(patientWithMobile("0779999999")));
    }

    @Test
    void allowedChangeWritesTheAuditRowAfterTheSave() {
        TestGuard g = new TestGuard();
        g.balance = 120L;
        g.privilege = true;
        Patient p = patientWithMobile("0779999999");
        PatientMobileChangeGuard.Pending pending = g.beforeSave(p);
        assertNotNull(pending);
        assertEquals("0779999999", p.getPerson().getMobile());
        assertTrue(g.audits.isEmpty());
        g.afterSave(pending);
        assertEquals(1, g.audits.size());
        AuditEvent a = g.audits.get(0);
        assertEquals(Long.valueOf(9L), a.getObjectId());
        assertEquals("*******567", a.getBeforeJson());
        assertEquals("*******999", a.getAfterJson());
        assertNull(g.restoreIfRefused(patientWithMobile("0779999999")));
    }

    @Test
    void sameNumberIsNotAChangeAndNotAudited() {
        TestGuard g = new TestGuard();
        g.balance = 120L;
        assertNull(g.beforeSave(patientWithMobile("0771234567")));
        assertNull(g.beforeSave(patientWithMobile("077 123 4567")));
        assertNull(g.beforeSave(patientWithMobile("077-123-4567")));
        assertTrue(g.messages.isEmpty());
        g.afterSave(null);
        assertTrue(g.audits.isEmpty());
    }

    @Test
    void sriLankanFormsAreOneNumber() {
        assertTrue(PatientMobileChangeGuard.sameNumber("0771234567", "+94771234567"));
        assertTrue(PatientMobileChangeGuard.sameNumber("0771234567", "0094771234567"));
        assertTrue(PatientMobileChangeGuard.sameNumber("0771234567", "94771234567"));
        assertTrue(PatientMobileChangeGuard.sameNumber("0771234567", "771234567"));
        assertTrue(PatientMobileChangeGuard.sameNumber("0771234567", "+94 77 123 4567"));
        assertTrue(PatientMobileChangeGuard.sameNumber(null, " "));
    }

    @Test
    void otherNumbersAreNotTheSameAsASriLankanNumber() {
        assertFalse(PatientMobileChangeGuard.sameNumber("0771234567", "+44 771234567"));
        assertFalse(PatientMobileChangeGuard.sameNumber("0771234567", "9771234567"));
        assertFalse(PatientMobileChangeGuard.sameNumber("0771234567", "0771234568"));
        assertFalse(PatientMobileChangeGuard.sameNumber("0771234567", null));
    }

    @Test
    void staleDerivedNumberIsResetAfterAPersonRefusal() {
        TestGuard g = new TestGuard();
        g.balance = 50L;
        Patient p = patientWithMobile("0771234567"); // person already restored by the Person save
        p.setPatientMobileNumber(779999999L);        // the patient still holds the new derived number
        assertNull(g.beforeSave(p));
        assertEquals(Long.valueOf(771234567L), p.getPatientMobileNumber());
    }

    @Test
    void derivedNumberIsKeptWhenThePatientHasNoPoints() {
        TestGuard g = new TestGuard();
        g.balance = 0L;
        Patient p = patientWithMobile("0771234567");
        p.setPatientMobileNumber(779999999L);
        assertNull(g.beforeSave(p));
        assertEquals(Long.valueOf(779999999L), p.getPatientMobileNumber());
    }

    @Test
    void apiCallIsRefusedAsAWholeWhenTheApiUserHasNoPrivilege() {
        TestGuard g = new TestGuard();
        g.balance = 50L;
        WebUser apiUser = new WebUser();
        apiUser.setId(3L);
        PatientMobileChangeGuard.setActingUser(apiUser);
        Patient p = patientWithMobile("0779999999");
        assertEquals(PatientMobileChangeGuard.REFUSAL, g.restoreIfRefused(p));
        assertEquals("0771234567", p.getPerson().getMobile());
        assertEquals(Long.valueOf(3L), g.audits.get(0).getWebUserId());
        g.actingUserHasPrivilege = true;
        assertNull(g.restoreIfRefused(patientWithMobile("0779999999")));
    }

    @Test
    void featureOffMeansNoCheck() {
        TestGuard g = new TestGuard();
        g.enabled = false;
        g.balance = 120L;
        Patient p = patientWithMobile("0779999999");
        assertNull(g.beforeSave(p));
        assertEquals("0779999999", p.getPerson().getMobile());
    }

    @Test
    void newPatientIsNotChecked() {
        TestGuard g = new TestGuard();
        g.balance = 120L;
        Patient p = patientWithMobile("0779999999");
        p.setId(null);
        assertNull(g.beforeSave(p));
        assertEquals("0779999999", p.getPerson().getMobile());
    }

    @Test
    void personSavePathRestoresOrAudits() {
        TestGuard g = new TestGuard();
        g.balance = 50L;
        Patient p = patientWithMobile("0779999999");
        g.patientOfPerson = p;
        assertNull(g.beforeSave(p.getPerson()));
        assertEquals("0771234567", p.getPerson().getMobile());
        p.getPerson().setMobile("0779999999");
        g.privilege = true;
        assertNotNull(g.beforeSave(p.getPerson()));
        assertEquals("0779999999", p.getPerson().getMobile());
    }

    @Test
    void personWithoutPatientIsIgnored() {
        TestGuard g = new TestGuard();
        g.balance = 50L;
        Person person = new Person();
        person.setId(7L);
        person.setMobile("0779999999");
        assertNull(g.beforeSave(person));
        assertEquals("0779999999", person.getMobile());
    }

    @Test
    void namedApiUserDecidesInsteadOfTheSession() {
        TestGuard g = new TestGuard();
        g.balance = 50L;
        g.privilege = true; // the session user has it, but the named API user decides
        WebUser apiUser = new WebUser();
        apiUser.setId(3L);
        PatientMobileChangeGuard.setActingUser(apiUser);
        g.actingUserHasPrivilege = false;
        Patient p = patientWithMobile("0779999999");
        assertNull(g.beforeSave(p));
        assertEquals("0771234567", p.getPerson().getMobile());
        g.actingUserHasPrivilege = true;
        Patient q = patientWithMobile("0779999999");
        PatientMobileChangeGuard.Pending pending = g.beforeSave(q);
        assertNotNull(pending);
        g.afterSave(pending);
        assertEquals(Long.valueOf(3L), g.audits.get(0).getWebUserId());
    }

    @Test
    void savedNumberIsReadBeforeTheBalance() {
        TestGuard g = new TestGuard();
        g.balance = 50L;
        g.privilege = true;
        g.beforeSave(patientWithMobile("0779999999"));
        assertTrue(g.events.indexOf("saved") >= 0);
        assertTrue(g.events.indexOf("saved") < g.events.indexOf("balance"));
    }

    @Test
    void apiPreCheckThenPersonSaveStillWritesTheAuditRow() {
        // The FHIR update first runs restoreIfRefused, then saves the person.
        TestGuard g = new TestGuard();
        g.balance = 50L;
        WebUser apiUser = new WebUser();
        apiUser.setId(3L);
        PatientMobileChangeGuard.setActingUser(apiUser);
        g.actingUserHasPrivilege = true;
        Patient p = patientWithMobile("0779999999");
        g.patientOfPerson = p;
        assertNull(g.restoreIfRefused(p));
        PatientMobileChangeGuard.Pending pending = g.beforeSave(p.getPerson());
        assertNotNull(pending);
        g.afterSave(pending);
        assertEquals("Mobile number changed, patient has loyalty points", g.audits.get(0).getEventTrigger());
    }

    @Test
    void personSaveThenPatientSaveOfTheSameChangeWritesOneAuditRow() {
        TestGuard g = new TestGuard();
        g.balance = 50L;
        g.privilege = true;
        Patient p = patientWithMobile("0779999999");
        g.patientOfPerson = p;
        g.afterSave(g.beforeSave(p.getPerson()));   // personFacade.edit
        g.afterSave(g.beforeSave(p));               // patientFacade.editAndFlush, database still shows the old number
        assertEquals(1, g.audits.size());
    }

    @Test
    void aSecondDifferentChangeInTheSameTransactionIsAuditedAgain() {
        TestGuard g = new TestGuard();
        g.balance = 50L;
        g.privilege = true;
        g.afterSave(g.beforeSave(patientWithMobile("0779999999")));
        g.afterSave(g.beforeSave(patientWithMobile("0778888888")));
        assertEquals(2, g.audits.size());
    }

    @Test
    void maskKeepsTheLastThreeDigits() {
        assertEquals("*******567", PatientMobileChangeGuard.maskMobile("0771234567"));
        assertEquals("", PatientMobileChangeGuard.maskMobile(null));
        assertEquals("**", PatientMobileChangeGuard.maskMobile("12"));
    }
}
