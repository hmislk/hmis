package com.divudi.service.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PersonFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Change Patient on a channel booking (#27120). */
class ChannelPatientChangeServiceTest {

    @Test
    void newPatientIsCreatedAndOnlyThePatientOfTheFreshBookingChanges() throws Exception {
        Bill db = booking(10L, 500.0);
        FakeBills bills = new FakeBills(db);
        FakePatients patients = new FakePatients();
        ChannelPatientChangeService s = service(bills, patients);

        Patient fresh = new Patient();
        fresh.setPerson(new Person());
        Patient result = s.changePatient(10L, fresh, null, null);

        assertEquals(1, patients.created.size());
        assertNotNull(result.getId());
        assertNotNull(result.getCreatedAt());
        assertEquals(1, bills.edited.size());
        assertSame(db, bills.edited.get(0));
        assertSame(result, db.getPatient());
        assertEquals(500.0, db.getPaidAmount(), 0.0001);
    }

    @Test
    void savedPatientIsAttachedWithoutASave() throws Exception {
        Bill db = booking(11L, 0.0);
        FakeBills bills = new FakeBills(db);
        FakePatients patients = new FakePatients();
        Patient stored = new Patient();
        stored.setId(7L);
        stored.setPerson(new Person());
        patients.store.put(7L, stored);
        ChannelPatientChangeService s = service(bills, patients);

        Patient pageCopy = new Patient();
        pageCopy.setId(7L);
        pageCopy.setPerson(new Person());
        Patient result = s.changePatient(11L, pageCopy, null, null);

        assertSame(stored, result);
        assertTrue(patients.created.isEmpty());
        assertTrue(patients.edited.isEmpty());
        assertSame(stored, db.getPatient());
    }

    /** An age that is emptied after the save gives back the saved birth date (#27434). */
    @Test
    void anAgeDeletedAfterTheSaveOfANewPatientKeepsTheSavedBirthDate() throws Exception {
        ChannelPatientChangeService s = service(new FakeBills(booking(13L, 0.0)), new FakePatients());
        Patient fresh = new Patient();
        fresh.setPerson(new Person());
        fresh.getPerson().setAgeYearsComponent(30);

        Date saved = s.changePatient(13L, fresh, null, null).getPerson().getDob();
        fresh.getPerson().setAgeYearsComponent(null);

        assertNotNull(saved);
        assertEquals(saved, fresh.getPerson().getDob());
    }

    @Test
    void missingBookingIsRefusedBeforeAnyWrite() throws Exception {
        FakeBills bills = new FakeBills(null);
        FakePatients patients = new FakePatients();
        ChannelPatientChangeService s = service(bills, patients);
        Patient fresh = new Patient();
        fresh.setPerson(new Person());

        assertThrows(ChannelPatientChangeException.class, () -> s.changePatient(12L, fresh, null, null));
        assertThrows(ChannelPatientChangeException.class, () -> s.changePatient(null, fresh, null, null));
        assertTrue(patients.created.isEmpty());
        assertTrue(bills.edited.isEmpty());
    }

    private static Bill booking(Long id, double paid) {
        Bill b = new BilledBill();
        b.setId(id);
        b.setPaidAmount(paid);
        return b;
    }

    private static ChannelPatientChangeService service(BillFacade bills, PatientFacade patients) throws Exception {
        ChannelPatientChangeService s = new ChannelPatientChangeService();
        set(s, "billFacade", bills);
        set(s, "patientFacade", patients);
        set(s, "personFacade", new PersonFacade() {
            @Override
            public void edit(Person entity) {
            }
        });
        return s;
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field f = ChannelPatientChangeService.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static class FakeBills extends BillFacade {
        private final Bill row;
        final List<Bill> edited = new ArrayList<>();

        FakeBills(Bill row) {
            this.row = row;
        }

        @Override
        public Bill findWithoutCache(Object id) {
            return row != null && row.getId().equals(id) ? row : null;
        }

        @Override
        public void edit(Bill entity) {
            edited.add(entity);
        }
    }

    private static class FakePatients extends PatientFacade {
        final Map<Long, Patient> store = new HashMap<>();
        final List<Patient> created = new ArrayList<>();
        final List<Patient> edited = new ArrayList<>();

        @Override
        public Patient find(Object id) {
            return store.get(id);
        }

        @Override
        public void create(Patient entity) {
            entity.setId(100L + created.size());
            created.add(entity);
        }

        @Override
        public void edit(Patient entity) {
            edited.add(entity);
        }
    }
}
