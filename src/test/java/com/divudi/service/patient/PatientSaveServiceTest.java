package com.divudi.service.patient;

import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PersonFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Issue #26631: the shared patient save locks the row, checks it and writes in one step. */
class PatientSaveServiceTest {

    private static class FakePatients extends PatientFacade {

        Patient lockedRow;
        final List<String> calls = new ArrayList<>();

        @Override
        public Patient findWithLock(Object id) {
            calls.add("lock");
            return lockedRow;
        }

        @Override
        public void refresh(Patient entity) {
            calls.add("refresh");
        }

        @Override
        public void edit(Patient entity) {
            calls.add("edit");
        }

        @Override
        public void editAndFlush(Patient entity) {
            calls.add("editAndFlush");
        }

        @Override
        public void create(Patient entity) {
            calls.add("create");
        }

        @Override
        public void createAndFlush(Patient entity) {
            calls.add("createAndFlush");
        }
    }

    private static class FakePersons extends PersonFacade {

        final List<String> calls = new ArrayList<>();

        @Override
        public void edit(Person entity) {
            calls.add("edit");
        }

        @Override
        public void create(Person entity) {
            calls.add("create");
        }
    }

    private static PatientSaveService service(FakePatients p, FakePersons q) throws Exception {
        PatientSaveService s = new PatientSaveService();
        inject(s, "patientFacade", p);
        inject(s, "personFacade", q);
        return s;
    }

    private static void inject(PatientSaveService service, String field, Object value) throws Exception {
        Field f = PatientSaveService.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(service, value);
    }

    private static Patient patient(Long id, boolean retired) {
        Patient p = new Patient();
        p.setId(id);
        p.setRetired(retired);
        Person person = new Person();
        person.setId(id == null ? null : 100L);
        p.setPerson(person);
        return p;
    }

    @Test
    void lockedRowRetired_throwsAndWritesNothing() throws Exception {
        FakePatients patients = new FakePatients();
        FakePersons persons = new FakePersons();
        patients.lockedRow = patient(7L, true);
        // the page copy still says active
        PatientSaveService s = service(patients, persons);
        RetiredPatientException e = assertThrows(RetiredPatientException.class, () -> s.saveChecked(patient(7L, false), true));
        assertEquals(PatientFacade.RETIRED_PATIENT_MESSAGE, e.getMessage());
        assertEquals(List.of("lock", "refresh"), patients.calls);
        assertTrue(persons.calls.isEmpty());
    }

    @Test
    void lockedRowMissing_throwsAndWritesNothing() throws Exception {
        FakePatients patients = new FakePatients();
        FakePersons persons = new FakePersons();
        PatientSaveService s = service(patients, persons);
        assertThrows(RetiredPatientException.class, () -> s.saveChecked(patient(7L, false), false));
        assertEquals(List.of("lock"), patients.calls);
        assertTrue(persons.calls.isEmpty());
    }

    @Test
    void lockedRowActive_editsOnce() throws Exception {
        FakePatients patients = new FakePatients();
        FakePersons persons = new FakePersons();
        patients.lockedRow = patient(7L, false);
        PatientSaveService s = service(patients, persons);
        s.saveChecked(patient(7L, false), false);
        assertEquals(List.of("lock", "refresh", "edit"), patients.calls);
        assertEquals(List.of("edit"), persons.calls);
    }

    @Test
    void lockedRowActive_flushVariant() throws Exception {
        FakePatients patients = new FakePatients();
        patients.lockedRow = patient(7L, false);
        service(patients, new FakePersons()).saveChecked(patient(7L, false), true);
        assertEquals(List.of("lock", "refresh", "editAndFlush"), patients.calls);
    }

    @Test
    void existingPatientNewPerson_personCreatedAfterLock() throws Exception {
        FakePatients patients = new FakePatients();
        FakePersons persons = new FakePersons();
        patients.lockedRow = patient(7L, false);
        Patient page = patient(7L, false);
        page.getPerson().setId(null);
        service(patients, persons).saveChecked(page, false);
        assertEquals(List.of("create"), persons.calls);
    }

    @Test
    void afterASave_anEmptiedAgeBoxKeepsTheSavedBirthDate() throws Exception {
        FakePatients patients = new FakePatients();
        patients.lockedRow = patient(7L, false);
        Patient page = patient(7L, false);
        page.getPerson().setAgeYearsComponent(30);
        java.util.Date savedDob = page.getPerson().getDob();
        service(patients, new FakePersons()).saveChecked(page, false);
        page.getPerson().setAgeYearsComponent(null);
        assertEquals(savedDob, page.getPerson().getDob());
    }

    @Test
    void newPatient_isCreatedWithoutLock() throws Exception {
        FakePatients patients = new FakePatients();
        FakePersons persons = new FakePersons();
        Patient p = patient(null, false);
        service(patients, persons).saveChecked(p, true);
        assertEquals(List.of("createAndFlush"), patients.calls);
        assertTrue(persons.calls.isEmpty());
        service(patients, persons).saveChecked(patient(null, false), false);
        assertEquals(List.of("createAndFlush", "create"), patients.calls);
    }
}
