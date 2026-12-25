package com.divudi.core.util;

import com.divudi.core.data.ClientAccountApprovalStatus;
import com.divudi.core.entity.ClientAccount;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class ClientPortalRegistrationRulesTest {

    private static Date date(int y, int m, int d, int hour) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m, d, hour, 0, 0);
        return c.getTime();
    }

    private static Patient patient(String name, Date dob) {
        Person person = new Person();
        person.setName(name);
        person.setDob(dob);
        Patient p = new Patient();
        p.setPerson(person);
        return p;
    }

    @Test
    public void duplicateMatchesNameAndDobIgnoringCaseSpacesAndTime() {
        Patient existing = patient("Nimal  Perera", date(1980, Calendar.MARCH, 5, 0));
        Patient found = ClientPortalRegistrationRules.findDuplicate(
                Arrays.asList(patient("Other", date(1980, Calendar.MARCH, 5, 0)), existing),
                " nimal perera ", date(1980, Calendar.MARCH, 5, 13));
        assertSame(existing, found);
    }

    @Test
    public void differentDobIsNotDuplicate() {
        Patient existing = patient("Nimal Perera", date(1980, Calendar.MARCH, 5, 0));
        assertNull(ClientPortalRegistrationRules.findDuplicate(
                Arrays.asList(existing), "Nimal Perera", date(1980, Calendar.MARCH, 6, 0)));
    }

    @Test
    public void differentNameIsNotDuplicate() {
        Patient existing = patient("Nimal Perera", date(1980, Calendar.MARCH, 5, 0));
        assertNull(ClientPortalRegistrationRules.findDuplicate(
                Arrays.asList(existing), "Kamal Perera", date(1980, Calendar.MARCH, 5, 0)));
    }

    @Test
    public void emptyInputsAreNotDuplicate() {
        assertNull(ClientPortalRegistrationRules.findDuplicate(null, "A", new Date()));
        assertNull(ClientPortalRegistrationRules.findDuplicate(Arrays.asList(patient("A", new Date())), "", new Date()));
        assertNull(ClientPortalRegistrationRules.findDuplicate(Arrays.asList(patient("A", new Date())), "A", null));
    }

    @Test
    public void approvalRequiredGivesPending() {
        ClientAccount account = new ClientAccount();
        ClientPortalRegistrationRules.applyInitialApproval(account, true, new Date());
        assertEquals(ClientAccountApprovalStatus.PENDING, account.getApprovalStatus());
        assertNull(account.getApprovedAt());
        assertFalse(account.isApproved());
    }

    @Test
    public void approvalNotRequiredGivesApprovedAtOnce() {
        ClientAccount account = new ClientAccount();
        Date now = new Date();
        ClientPortalRegistrationRules.applyInitialApproval(account, false, now);
        assertEquals(ClientAccountApprovalStatus.APPROVED, account.getApprovalStatus());
        assertEquals(now, account.getApprovedAt());
        assertNull(account.getApprovedBy());
        assertTrue(account.isApproved());
    }

    @Test
    public void accountWithoutStatusCountsAsApproved() {
        assertTrue(new ClientAccount().isApproved());
    }

    @Test
    void newbornBornTodayIsAccepted() {
        Date now = new Date();
        assertTrue(ClientPortalRegistrationRules.checkAgeSexAllowingNewborn(now,
                com.divudi.core.data.Sex.Male, com.divudi.core.data.Title.Baby));
    }

    @Test
    void futureDateOfBirthIsRefused() {
        Date tomorrow = new Date(System.currentTimeMillis() + 36L * 60 * 60 * 1000);
        Date nextYear = new Date(System.currentTimeMillis() + 400L * 24 * 60 * 60 * 1000);
        assertFalse(ClientPortalRegistrationRules.checkAgeSexAllowingNewborn(tomorrow,
                com.divudi.core.data.Sex.Male, com.divudi.core.data.Title.Baby));
        assertFalse(ClientPortalRegistrationRules.checkAgeSexAllowingNewborn(nextYear,
                com.divudi.core.data.Sex.Male, com.divudi.core.data.Title.Baby));
    }

    @Test
    void titleAndSexChecksStayForNewborn() {
        assertFalse(ClientPortalRegistrationRules.checkAgeSexAllowingNewborn(new Date(),
                com.divudi.core.data.Sex.Male, com.divudi.core.data.Title.Mrs));
    }
}
