package com.divudi.service.patient;

import com.divudi.core.data.PatientMergeStatus;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientMergeAffectedRecord;
import com.divudi.core.entity.membership.LoyaltyPointEntry;
import javax.persistence.LockModeType;
import com.divudi.core.entity.PatientMergeRecord;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.LoyaltyPointEntryFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PatientInvestigationFacade;
import com.divudi.core.facade.PatientMergeRecordFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PersonFacade;
import com.divudi.core.entity.Person;
import com.divudi.core.facade.PatientMergeAffectedRecordFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import javax.ejb.ApplicationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class PatientMergeServiceTest {

    @Test
    public void patientMergeExceptionHasApplicationExceptionAnnotation() {
        ApplicationException ann = PatientMergeException.class.getAnnotation(ApplicationException.class);
        assertNotNull(ann, "PatientMergeException must be annotated with @ApplicationException");
        assertTrue(ann.rollback(), "@ApplicationException rollback must be true");
    }

    @Test
    public void unmergeAlreadyReversedThrowsPatientMergeException() {
        PatientMergeService service = new PatientMergeService();
        PatientMergeRecord record = new PatientMergeRecord();
        record.setId(42L);
        record.setStatus(PatientMergeStatus.REVERSED);

        WebUser user = new WebUser();
        user.setId(1L);

        PatientMergeException ex = assertThrows(PatientMergeException.class, () -> service.unmerge(record, user));
        assertTrue(ex.getMessage().contains("already reversed"));
    }

    /** Fake facade: records the JPQL it runs and returns the given ids. */
    private static class FakeLoyaltyFacade extends LoyaltyPointEntryFacade {

        final List<Long> idsToReturn;
        final List<String> updates = new ArrayList<>();
        final List<String> selects = new ArrayList<>();
        final List<Map<String, Object>> updateParams = new ArrayList<>();

        FakeLoyaltyFacade(List<Long> idsToReturn) {
            this.idsToReturn = idsToReturn;
        }

        @Override
        public List<LoyaltyPointEntry> findByJpqlWithLock(String jpql, Map<String, Object> parameters, LockModeType mode) {
            List<LoyaltyPointEntry> rows = new ArrayList<>();
            if (jpql.contains(":ids")) {
                if (events != null) {
                    events.add("sum");
                }
                rows.add(row(null, 1L, movedPoints));
                for (long i = 0; i < awayCount; i++) {
                    rows.add(row(null, 99L, 0L));
                }
            } else if (jpql.contains(":pri")) {
                if (events != null) {
                    events.add("sum");
                }
                rows.add(row(null, 1L, keptBalance));
            } else {
                if (events != null) {
                    events.add("load");
                }
                selects.add(jpql);
                for (Long id : idsToReturn) {
                    rows.add(row(id, 2L, 0L));
                }
            }
            return rows;
        }

        private static LoyaltyPointEntry row(Long id, long patientId, long points) {
            LoyaltyPointEntry e = new LoyaltyPointEntry();
            e.setId(id);
            Patient p = new Patient();
            p.setId(patientId);
            e.setPatient(p);
            e.setPoints(points);
            return e;
        }

        long movedPoints;
        long keptBalance;
        long awayCount;
        List<String> events;

        @Override
        public int updateByJpql(String jpql, Map<String, Object> parameters) {
            if (events != null) {
                events.add("update");
            }
            updates.add(jpql);
            updateParams.add(parameters);
            return idsToReturn.size();
        }
    }

    /** Fake patient facade: no lock, finds a patient by id. */
    private static class FakePatientFacade extends PatientFacade {

        final List<Patient> known;
        List<String> events;

        FakePatientFacade(Patient... known) {
            this.known = Arrays.asList(known);
        }

        @Override
        public Patient findWithLock(Object id) {
            if (events != null) {
                events.add("lock");
            }
            return find(id);
        }

        @Override
        public void edit(Patient p) {
        }

        @Override
        public void refresh(Patient p) {
        }

        @Override
        public Patient find(Object id) {
            for (Patient p : known) {
                if (p.getId().equals(id)) {
                    return p;
                }
            }
            return null;
        }
    }

    private static void inject(PatientMergeService service, String field, Object value) throws Exception {
        Field f = PatientMergeService.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(service, value);
    }

    private static Patient patient(long id) {
        Patient p = new Patient();
        p.setId(id);
        return p;
    }

    @Test
    public void mergeMovesLoyaltyRowsWithoutRetiredFilterAndRecordsThem() throws Exception {
        Patient primary = patient(1L);
        Patient secondary = patient(2L);
        FakeLoyaltyFacade loyalty = new FakeLoyaltyFacade(Arrays.asList(11L, 12L));
        PatientMergeService service = new PatientMergeService();
        inject(service, "loyaltyPointEntryFacade", loyalty);
        inject(service, "patientFacade", new FakePatientFacade(primary, secondary));

        List<PatientMergeAffectedRecord> rows = service.collectAndRepointLoyaltyEntries(primary, secondary);

        assertEquals(2, rows.size());
        assertEquals("LoyaltyPointEntry", rows.get(0).getEntityClass());
        assertEquals(Long.valueOf(11L), rows.get(0).getEntityId());
        assertEquals(Long.valueOf(2L), rows.get(0).getOldPatientId());
        assertEquals(Long.valueOf(1L), rows.get(0).getNewPatientId());
        assertEquals(1, loyalty.updates.size());
        assertFalse(loyalty.updates.get(0).contains("retired"), "LoyaltyPointEntry has no retired field");
        assertFalse(loyalty.selects.get(0).contains("retired"), "LoyaltyPointEntry has no retired field");
        assertSame(primary, loyalty.updateParams.get(0).get("pri"));
        assertSame(secondary, loyalty.updateParams.get(0).get("sec"));
    }

    @Test
    public void mergeWithNoLoyaltyRowsRunsNoUpdate() throws Exception {
        Patient primary = patient(1L);
        Patient secondary = patient(2L);
        FakeLoyaltyFacade loyalty = new FakeLoyaltyFacade(new ArrayList<>());
        PatientMergeService service = new PatientMergeService();
        inject(service, "loyaltyPointEntryFacade", loyalty);
        inject(service, "patientFacade", new FakePatientFacade(primary, secondary));

        List<PatientMergeAffectedRecord> rows = service.collectAndRepointLoyaltyEntries(primary, secondary);

        assertTrue(rows.isEmpty());
        assertTrue(loyalty.updates.isEmpty());
    }

    @Test
    public void unmergeMovesLoyaltyRowBackGuardedByCurrentPatient() throws Exception {
        Patient primary = patient(1L);
        Patient secondary = patient(2L);
        FakeLoyaltyFacade loyalty = new FakeLoyaltyFacade(new ArrayList<>());
        PatientMergeService service = new PatientMergeService();
        inject(service, "loyaltyPointEntryFacade", loyalty);
        inject(service, "patientFacade", new FakePatientFacade(primary, secondary));

        PatientMergeAffectedRecord ar = new PatientMergeAffectedRecord();
        ar.setEntityClass("LoyaltyPointEntry");
        ar.setEntityId(11L);
        ar.setOldPatientId(2L);
        ar.setNewPatientId(1L);

        service.restorePatientReference(ar);

        assertEquals(1, loyalty.updates.size());
        assertTrue(loyalty.updates.get(0).contains("e.patient = :old"));
        assertTrue(loyalty.updates.get(0).contains("e.patient = :current"));
        assertFalse(loyalty.updates.get(0).contains("retired"));
        assertSame(secondary, loyalty.updateParams.get(0).get("old"));
        assertSame(primary, loyalty.updateParams.get(0).get("current"));
        assertEquals(Long.valueOf(11L), loyalty.updateParams.get(0).get("id"));
    }

    @Test
    public void unmergeRuleRefusesWhenKeptBalanceWouldGoBelowZero() {
        assertNull(PatientMergeService.unmergeLoyaltyRefusal(100L, 100L));
        assertNull(PatientMergeService.unmergeLoyaltyRefusal(150L, 100L));
        assertNotNull(PatientMergeService.unmergeLoyaltyRefusal(99L, 100L));
        assertNotNull(PatientMergeService.unmergeLoyaltyRefusal(0L, 1L));
        assertNull(PatientMergeService.unmergeLoyaltyRefusal(0L, 0L));
    }

    private static PatientMergeAffectedRecord loyaltyRecord(long entryId) {
        PatientMergeAffectedRecord ar = new PatientMergeAffectedRecord();
        ar.setEntityClass("LoyaltyPointEntry");
        ar.setEntityId(entryId);
        ar.setOldPatientId(2L);
        ar.setNewPatientId(1L);
        return ar;
    }

    @Test
    public void unmergeCheckThrowsAndMovesNothingWhenKeptPatientUsedThePoints() throws Exception {
        Patient primary = patient(1L);
        Patient secondary = patient(2L);
        FakeLoyaltyFacade loyalty = new FakeLoyaltyFacade(new ArrayList<>());
        loyalty.movedPoints = 100L;
        loyalty.keptBalance = 40L;
        PatientMergeService service = new PatientMergeService();
        inject(service, "loyaltyPointEntryFacade", loyalty);
        inject(service, "patientFacade", new FakePatientFacade(primary, secondary));

        PatientMergeException ex = assertThrows(PatientMergeException.class,
                () -> service.checkLoyaltyUnmerge(primary, secondary, Arrays.asList(loyaltyRecord(11L))));
        assertTrue(ex.getMessage().contains("manual correction"));
        assertTrue(loyalty.updates.isEmpty());
    }

    @Test
    public void unmergeCheckPassesWhenKeptBalanceCoversTheMovedPoints() throws Exception {
        Patient primary = patient(1L);
        Patient secondary = patient(2L);
        FakeLoyaltyFacade loyalty = new FakeLoyaltyFacade(new ArrayList<>());
        loyalty.movedPoints = 100L;
        loyalty.keptBalance = 100L;
        PatientMergeService service = new PatientMergeService();
        inject(service, "loyaltyPointEntryFacade", loyalty);
        inject(service, "patientFacade", new FakePatientFacade(primary, secondary));

        service.checkLoyaltyUnmerge(primary, secondary, Arrays.asList(loyaltyRecord(11L)));
        assertTrue(loyalty.updates.isEmpty());
    }

    @Test
    public void unmergeCheckThrowsWhenALaterMergeMovedARecordedRow() throws Exception {
        Patient primary = patient(1L);
        Patient secondary = patient(2L);
        FakeLoyaltyFacade loyalty = new FakeLoyaltyFacade(new ArrayList<>());
        loyalty.awayCount = 1L;
        loyalty.movedPoints = 10L;
        loyalty.keptBalance = 500L;
        PatientMergeService service = new PatientMergeService();
        inject(service, "loyaltyPointEntryFacade", loyalty);
        inject(service, "patientFacade", new FakePatientFacade(primary, secondary));

        PatientMergeException ex = assertThrows(PatientMergeException.class,
                () -> service.checkLoyaltyUnmerge(primary, secondary, Arrays.asList(loyaltyRecord(11L))));
        assertTrue(ex.getMessage().contains("later merge"));
        assertTrue(loyalty.updates.isEmpty());
    }

    @Test
    public void unmergeLocksBothPatientsBeforeAnyReadAndRefusesBeforeAnyUpdate() throws Exception {
        Patient primary = patient(1L);
        Patient secondary = patient(2L);
        List<String> events = new ArrayList<>();
        FakeLoyaltyFacade loyalty = new FakeLoyaltyFacade(new ArrayList<>());
        loyalty.movedPoints = 100L;
        loyalty.keptBalance = 40L;
        loyalty.events = events;
        FakePatientFacade patients = new FakePatientFacade(primary, secondary);
        patients.events = events;
        PatientMergeRecord[] recordHolder = new PatientMergeRecord[1];
        PatientMergeAffectedRecordFacade affectedFacade = new PatientMergeAffectedRecordFacade() {
            @Override
            public List<PatientMergeAffectedRecord> findByJpql(String jpql, Map<String, Object> parameters) {
                events.add("load");
                return Arrays.asList(loyaltyRecord(11L));
            }
        };
        PatientMergeService service = new PatientMergeService();
        inject(service, "loyaltyPointEntryFacade", loyalty);
        inject(service, "patientFacade", patients);
        inject(service, "patientMergeAffectedRecordFacade", affectedFacade);
        inject(service, "patientMergeRecordFacade", new PatientMergeRecordFacade() {
            @Override
            public PatientMergeRecord findWithLock(Object id) {
                return recordHolder[0];
            }

            @Override
            public void refresh(PatientMergeRecord r) {
            }
        });

        PatientMergeRecord record = new PatientMergeRecord();
        record.setId(5L);
        record.setStatus(PatientMergeStatus.ACTIVE);
        record.setPrimaryPatient(primary);
        record.setSecondaryPatient(secondary);

        recordHolder[0] = record;
        assertThrows(PatientMergeException.class, () -> service.unmerge(record, new WebUser()));
        assertEquals(Arrays.asList("lock", "lock", "load", "sum", "sum"), events);
        assertTrue(loyalty.updates.isEmpty());
    }

    @Test
    public void mergeLocksBothPatientsBeforeAnyRead() throws Exception {
        Patient primary = patient(1L);
        Patient secondary = patient(2L);
        List<String> events = new ArrayList<>();
        FakeLoyaltyFacade loyalty = new FakeLoyaltyFacade(new ArrayList<>());
        loyalty.events = events;
        FakePatientFacade patients = new FakePatientFacade(primary, secondary);
        patients.events = events;
        BillFacade bills = new BillFacade() {
            @Override
            public List<Long> findLongValuesByJpql(String jpql, Map<String, Object> parameters) {
                events.add("load");
                return new ArrayList<>();
            }
        };
        PatientEncounterFacade encounters = new PatientEncounterFacade() {
            @Override
            public List<Long> findLongValuesByJpql(String jpql, Map<String, Object> parameters) {
                events.add("load");
                return new ArrayList<>();
            }
        };
        PatientInvestigationFacade investigations = new PatientInvestigationFacade() {
            @Override
            public List<Long> findLongValuesByJpql(String jpql, Map<String, Object> parameters) {
                events.add("load");
                return new ArrayList<>();
            }
        };
        PatientMergeRecordFacade records = new PatientMergeRecordFacade() {
            @Override
            public void create(PatientMergeRecord r) {
            }
        };
        PatientMergeService service = new PatientMergeService();
        inject(service, "loyaltyPointEntryFacade", loyalty);
        inject(service, "patientFacade", patients);
        inject(service, "billFacade", bills);
        inject(service, "patientEncounterFacade", encounters);
        inject(service, "patientInvestigationFacade", investigations);
        inject(service, "patientMergeRecordFacade", records);
        inject(service, "personFacade", new PersonFacade() {
            @Override
            public void edit(Person p) {
            }
        });

        service.merge(primary, secondary, null, "Duplicate", new WebUser());

        assertEquals(Arrays.asList("lock", "lock", "load", "load", "load", "load"), events);
    }

    @Test
    public void unmergeRefusesWhenTheLockedRecordIsNoLongerActive() throws Exception {
        Patient primary = patient(1L);
        Patient secondary = patient(2L);
        PatientMergeRecord record = new PatientMergeRecord();
        record.setId(5L);
        record.setStatus(PatientMergeStatus.ACTIVE);
        record.setPrimaryPatient(primary);
        record.setSecondaryPatient(secondary);
        PatientMergeRecord reversed = new PatientMergeRecord();
        reversed.setId(5L);
        reversed.setStatus(PatientMergeStatus.REVERSED);
        PatientMergeService service = new PatientMergeService();
        inject(service, "patientFacade", new FakePatientFacade(primary, secondary));
        inject(service, "patientMergeRecordFacade", new PatientMergeRecordFacade() {
            @Override
            public PatientMergeRecord findWithLock(Object id) {
                return reversed;
            }

            @Override
            public void refresh(PatientMergeRecord r) {
            }
        });
        PatientMergeException ex = assertThrows(PatientMergeException.class, () -> service.unmerge(record, new WebUser()));
        assertTrue(ex.getMessage().contains("already reversed"));
    }

    @Test
    public void mergeRefusesWhenAPatientIsRetiredAfterTheLock() throws Exception {
        Patient primary = patient(1L);
        Patient secondary = patient(2L);
        secondary.setRetired(true);
        PatientMergeService service = new PatientMergeService();
        inject(service, "patientFacade", new FakePatientFacade(primary, secondary));
        assertThrows(PatientMergeException.class,
                () -> service.merge(primary, secondary, null, "Duplicate", new WebUser()));
    }

    @Test
    public void mergeAbortsWhenTheLoyaltyLookupFails() throws Exception {
        Patient primary = patient(1L);
        Patient secondary = patient(2L);
        LoyaltyPointEntryFacade failing = new LoyaltyPointEntryFacade() {
            @Override
            public List<LoyaltyPointEntry> findByJpqlWithLock(String jpql, Map<String, Object> parameters, LockModeType mode) {
                throw new IllegalStateException("query failed");
            }
        };
        PatientMergeService service = new PatientMergeService();
        inject(service, "loyaltyPointEntryFacade", failing);
        inject(service, "patientFacade", new FakePatientFacade(primary, secondary));
        assertThrows(PatientMergeException.class, () -> service.collectAndRepointLoyaltyEntries(primary, secondary));
    }
}
