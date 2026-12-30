package com.divudi.bean.common;

import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientDeposit;
import com.divudi.core.entity.PatientDepositHistory;
import com.divudi.core.entity.Person;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The deposit record of the deposit pages. */
class PatientDepositRecordTest {

    private static final String SEARCH_AGAIN = "Search for the patient again.";

    private PatientControllerRetiredPatientTest.TestFacesContext faces;
    private PatientControllerRetiredPatientTest.FakePatientFacade facade;

    @BeforeEach
    void setUp() {
        faces = new PatientControllerRetiredPatientTest.TestFacesContext();
        facade = new PatientControllerRetiredPatientTest.FakePatientFacade();
    }

    @AfterEach
    void tearDown() {
        faces.release();
    }

    private static Patient patient(Long id) {
        Patient p = new Patient();
        p.setId(id);
        Person person = new Person();
        person.setName("Patient A");
        p.setPerson(person);
        return p;
    }

    /** The other facades and services are not set, so a settle that reaches one of them fails the test. */
    private PatientDepositController controller(Patient shown, Patient ofRecord) {
        PatientController pc = new PatientController();
        pc.setEjbFacade(facade);
        PatientDepositController c = new PatientDepositController();
        c.patientController = pc;
        c.setPatient(shown);
        PatientDeposit record = new PatientDeposit();
        record.setPatient(ofRecord);
        c.setCurrent(record);
        return c;
    }

    private List<String> messages() {
        return faces.messages.stream().map(m -> m.getSummary()).collect(Collectors.toList());
    }

    private void assertRefused(PatientDepositController c) {
        assertEquals(Collections.singletonList(SEARCH_AGAIN), messages());
        assertEquals(0, facade.writes);
        assertFalse(c.isPrintPreview());
    }

    @Test
    void sameSavedPatient() {
        assertTrue(PatientDepositController.isSameSavedPatient(patient(5L), patient(5L)));
        assertFalse(PatientDepositController.isSameSavedPatient(patient(5L), patient(6L)));
        assertFalse(PatientDepositController.isSameSavedPatient(patient(5L), null));
        assertFalse(PatientDepositController.isSameSavedPatient(null, patient(5L)));
        Patient unsaved = patient(null);
        assertFalse(PatientDepositController.isSameSavedPatient(unsaved, unsaved));
    }

    @Test
    void settleGoesOnForThePatientOfTheRecord() {
        controller(patient(5L), patient(5L)).settlePatientDeposit();
        assertTrue(messages().contains("Please Enter a value to deposit"));
        assertFalse(messages().contains(SEARCH_AGAIN));
    }

    @Test
    void returnGoesOnForThePatientOfTheRecord() {
        controller(patient(5L), patient(5L)).settlePatientDepositReturn();
        assertFalse(messages().contains(SEARCH_AGAIN));
    }

    @Test
    void settleChecksTheRecordPatient() {
        PatientDepositController c = controller(patient(5L), patient(6L));
        c.settlePatientDeposit();
        assertRefused(c);
    }

    @Test
    void returnChecksTheRecordPatient() {
        PatientDepositController c = controller(patient(5L), patient(6L));
        c.settlePatientDepositReturn();
        assertRefused(c);
    }

    @Test
    void settleChecksAnUnsavedPatient() {
        Patient unsaved = patient(null);
        PatientDepositController c = controller(unsaved, unsaved);
        c.settlePatientDeposit();
        assertRefused(c);
    }

    @Test
    void addNewPatientClearsTheRecord() {
        Patient first = patient(5L);
        PatientDepositController c = controller(first, first);
        c.setLatestPatientDeposits(new ArrayList<>(Collections.singletonList(new PatientDepositHistory())));
        c.setLatestPatientDepositHistory(new ArrayList<>(Collections.singletonList(new PatientDepositHistory())));
        c.addNewPatient();
        assertNull(c.getCurrent());
        assertNull(c.getPatient().getId());
        assertTrue(c.getLatestPatientDeposits().isEmpty());
        assertTrue(c.getLatestPatientDepositHistory().isEmpty());
        assertTrue(c.getLatestPatientDepositsDto().isEmpty());
        assertTrue(c.getLatestPatientDepositHistoryDto().isEmpty());
    }

    @Test
    void addNewPatientButtonsCallTheDepositController() throws Exception {
        for (String page : new String[]{"receive", "pay", "receive_old"}) {
            String text = new String(Files.readAllBytes(Paths.get("src/main/webapp/patient_deposit", page + ".xhtml")),
                    StandardCharsets.UTF_8);
            assertTrue(text.contains("action=\"#{patientDepositController.addNewPatient()}\""), page);
            assertFalse(text.contains("quickSearchNewPatient"), page);
        }
    }
}
