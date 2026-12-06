package com.divudi.service.patient;

import com.divudi.core.data.PatientMergeStatus;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientMergeRecord;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PatientMergeRecordFacade;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Issue #26640: resolveKeptPatient follows the active merge records to the kept patient. */
class PatientMergeServiceKeptPatientTest {

    private static class FakePatients extends PatientFacade {

        final Map<Long, Patient> byId = new HashMap<>();

        Patient add(long id, boolean retired) {
            Patient p = new Patient();
            p.setId(id);
            p.setRetired(retired);
            byId.put(id, p);
            return p;
        }

        @Override
        public Patient findWithoutCache(Object id) {
            return byId.get(id);
        }
    }

    private static class FakeRecords extends PatientMergeRecordFacade {

        final Map<Long, PatientMergeRecord> bySecondary = new HashMap<>();

        void add(Patient primary, Patient secondary, PatientMergeStatus status) {
            PatientMergeRecord r = new PatientMergeRecord();
            r.setPrimaryPatient(primary);
            r.setSecondaryPatient(secondary);
            r.setStatus(status);
            bySecondary.put(secondary.getId(), r);
        }

        @Override
        public PatientMergeRecord findFirstByJpql(String jpql, Map<String, Object> parameters) {
            PatientMergeRecord r = bySecondary.get((Long) parameters.get("id"));
            return r != null && r.getStatus() == parameters.get("st") ? r : null;
        }
    }

    private static PatientMergeService service(FakePatients p, FakeRecords r) throws Exception {
        PatientMergeService s = new PatientMergeService();
        inject(s, "patientFacade", p);
        inject(s, "patientMergeRecordFacade", r);
        return s;
    }

    private static void inject(PatientMergeService service, String field, Object value) throws Exception {
        Field f = PatientMergeService.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(service, value);
    }

    @Test
    void activePatient_isReturnedAsIs() throws Exception {
        FakePatients p = new FakePatients();
        Patient a = p.add(1, false);
        assertEquals(a, service(p, new FakeRecords()).resolveKeptPatient(a));
    }

    @Test
    void mergedPatient_resolvesToThePrimary() throws Exception {
        FakePatients p = new FakePatients();
        FakeRecords r = new FakeRecords();
        Patient a = p.add(1, true);
        Patient b = p.add(2, false);
        r.add(b, a, PatientMergeStatus.ACTIVE);
        assertEquals(b, service(p, r).resolveKeptPatient(a));
    }

    @Test
    void chain_resolvesToTheLastKeptPatient() throws Exception {
        FakePatients p = new FakePatients();
        FakeRecords r = new FakeRecords();
        Patient a = p.add(1, true);
        Patient b = p.add(2, true);
        Patient c = p.add(3, false);
        r.add(b, a, PatientMergeStatus.ACTIVE);
        r.add(c, b, PatientMergeStatus.ACTIVE);
        assertEquals(c, service(p, r).resolveKeptPatient(a));
    }

    @Test
    void reversedRecord_isIgnored() throws Exception {
        FakePatients p = new FakePatients();
        FakeRecords r = new FakeRecords();
        Patient a = p.add(1, true);
        Patient b = p.add(2, false);
        r.add(b, a, PatientMergeStatus.REVERSED);
        assertNull(service(p, r).resolveKeptPatient(a));
    }

    @Test
    void retiredWithoutRecord_returnsNull() throws Exception {
        FakePatients p = new FakePatients();
        Patient a = p.add(1, true);
        assertNull(service(p, new FakeRecords()).resolveKeptPatient(a));
    }

    @Test
    void chainEndingOnRetiredPatientWithoutRecord_returnsNull() throws Exception {
        FakePatients p = new FakePatients();
        FakeRecords r = new FakeRecords();
        Patient a = p.add(1, true);
        Patient b = p.add(2, true);
        r.add(b, a, PatientMergeStatus.ACTIVE);
        assertNull(service(p, r).resolveKeptPatient(a));
    }

    @Test
    void cycle_stopsAtTheCap_andReturnsNull() throws Exception {
        FakePatients p = new FakePatients();
        FakeRecords r = new FakeRecords();
        Patient a = p.add(1, true);
        Patient b = p.add(2, true);
        r.add(b, a, PatientMergeStatus.ACTIVE);
        r.add(a, b, PatientMergeStatus.ACTIVE);
        assertNull(service(p, r).resolveKeptPatient(a));
    }

    @Test
    void unknownPatient_returnsNull() throws Exception {
        assertNull(service(new FakePatients(), new FakeRecords()).resolveKeptPatient(null));
        Patient ghost = new Patient();
        ghost.setId(9L);
        assertNull(service(new FakePatients(), new FakeRecords()).resolveKeptPatient(ghost));
    }

    /** Builds a chain of the given number of ACTIVE links: patient 1 (retired) -> ... -> an active patient. */
    private static Patient chainOf(int links, FakePatients p, FakeRecords r) {
        Patient first = p.add(1, true);
        Patient previous = first;
        for (int i = 1; i <= links; i++) {
            Patient next = p.add(1 + i, i < links);
            r.add(next, previous, PatientMergeStatus.ACTIVE);
            previous = next;
        }
        return first;
    }

    @Test
    void chainOfNineLinks_resolves() throws Exception {
        FakePatients p = new FakePatients();
        FakeRecords r = new FakeRecords();
        Patient first = chainOf(9, p, r);
        assertEquals(10L, service(p, r).resolveKeptPatient(first).getId());
    }

    @Test
    void chainOfTenLinks_resolves() throws Exception {
        FakePatients p = new FakePatients();
        FakeRecords r = new FakeRecords();
        Patient first = chainOf(10, p, r);
        assertEquals(11L, service(p, r).resolveKeptPatient(first).getId());
    }

    @Test
    void chainOfElevenLinks_returnsNull() throws Exception {
        FakePatients p = new FakePatients();
        FakeRecords r = new FakeRecords();
        Patient first = chainOf(11, p, r);
        assertNull(service(p, r).resolveKeptPatient(first));
    }
}
