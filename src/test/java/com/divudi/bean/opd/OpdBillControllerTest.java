package com.divudi.bean.opd;

import com.divudi.core.entity.BillEntry;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Patient;
import com.divudi.core.facade.PatientFacade;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpdBillControllerTest {

    @Test
    void isPersistedBillItem_returnsFalse_whenNull() {
        assertFalse(OpdBillController.isPersistedBillItem(null));
    }

    @Test
    void isPersistedBillItem_returnsFalse_whenIdIsNull() {
        assertFalse(OpdBillController.isPersistedBillItem(new BillItem()));
    }

    @Test
    void isPersistedBillItem_returnsTrue_whenIdIsSet() {
        BillItem bi = new BillItem();
        bi.setId(1L);
        assertTrue(OpdBillController.isPersistedBillItem(bi));
    }

    private static class FakePatientFacade extends PatientFacade {
        long answer;
        int calls;
        boolean fail;

        @Override
        public long findLongByJpqlStrict(String jpql, Map<String, Object> parameters) {
            calls++;
            if (fail) {
                throw new IllegalStateException("query failed");
            }
            return answer;
        }
    }

    @Test
    void isPatientRetiredInDb_returnsFalse_withoutQuery_whenPatientIsNullOrNew() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        assertFalse(OpdBillController.isPatientRetiredInDb(f, null));
        assertFalse(OpdBillController.isPatientRetiredInDb(f, new Patient()));
        org.junit.jupiter.api.Assertions.assertEquals(0, f.calls);
    }

    @Test
    void isPatientRetiredInDb_returnsTrue_whenDatabaseHoldsRetiredPatient() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        Patient p = new Patient();
        p.setId(5L);
        p.setRetired(false); // stale session copy
        assertTrue(OpdBillController.isPatientRetiredInDb(f, p));
    }

    @Test
    void isPatientRetiredInDb_returnsFalse_whenDatabasePatientIsActive() {
        FakePatientFacade f = new FakePatientFacade();
        Patient p = new Patient();
        p.setId(5L);
        assertFalse(OpdBillController.isPatientRetiredInDb(f, p));
    }

    @Test
    void isPatientRetiredInDb_propagatesQueryFailure() {
        FakePatientFacade f = new FakePatientFacade();
        f.fail = true;
        Patient p = new Patient();
        p.setId(5L);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> OpdBillController.isPatientRetiredInDb(f, p));
    }

    private static OpdBillController controllerWith(FakePatientFacade f) {
        OpdBillController c = new OpdBillController();
        c.setPatientFacade(f);
        Patient p = new Patient();
        p.setId(5L);
        c.setPatient(p);
        return c;
    }

    @Test
    void savePatient_returnsFalse_andWritesNothing_whenDatabaseSaysRetired() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        assertFalse(controllerWith(f).savePatient());
        org.junit.jupiter.api.Assertions.assertEquals(1, f.calls);
    }

    @Test
    void savePatient_returnsFalse_whenTheCheckQueryFails() {
        FakePatientFacade f = new FakePatientFacade();
        f.fail = true;
        assertFalse(controllerWith(f).savePatient());
    }

    private static Patient patient(Long id) {
        Patient p = new Patient();
        p.setId(id);
        return p;
    }

    private static Bill batchBill(long id, Patient p) {
        Bill b = new Bill();
        b.setId(id);
        b.setPatient(p);
        return b;
    }

    private static BillEntry newEntry() {
        BillEntry be = new BillEntry();
        be.setBillItem(new BillItem());
        return be;
    }

    private static BillEntry savedEntry(long id, Bill batch) {
        Bill itemBill = new Bill();
        itemBill.setBackwardReferenceBill(batch);
        BillEntry be = newEntry();
        be.getBillItem().setId(id);
        be.getBillItem().setBill(itemBill);
        return be;
    }

    private static List<BillEntry> entries(BillEntry... e) {
        return new ArrayList<>(Arrays.asList(e));
    }

    @Test
    void isRepeatedSettle_returnsTrue_forTheSameBill() {
        Bill batch = batchBill(10L, patient(5L));
        assertTrue(OpdBillController.isRepeatedSettle(batch, patient(5L), entries(savedEntry(1L, batch), savedEntry(2L, batch))));
    }

    @Test
    void isRepeatedSettle_returnsTrue_whenTheBillHasNoPatient() {
        Bill batch = batchBill(10L, null);
        assertTrue(OpdBillController.isRepeatedSettle(batch, null, entries(savedEntry(1L, batch))));
        assertTrue(OpdBillController.isRepeatedSettle(batch, new Patient(), entries(savedEntry(1L, batch))));
    }

    @Test
    void isRepeatedSettle_returnsFalse_forAnotherPatient() {
        Bill batch = batchBill(10L, patient(5L));
        assertFalse(OpdBillController.isRepeatedSettle(batch, patient(6L), entries(savedEntry(1L, batch))));
        assertFalse(OpdBillController.isRepeatedSettle(batch, new Patient(), entries(savedEntry(1L, batch))));
    }

    @Test
    void isRepeatedSettle_returnsFalse_withANewItem() {
        Bill batch = batchBill(10L, patient(5L));
        assertFalse(OpdBillController.isRepeatedSettle(batch, patient(5L), entries(savedEntry(1L, batch), newEntry())));
        assertFalse(OpdBillController.isRepeatedSettle(batch, patient(5L), entries(newEntry(), savedEntry(1L, batch))));
    }

    @Test
    void isRepeatedSettle_returnsFalse_forItemsOfAnotherBatchBill() {
        Bill batch = batchBill(10L, patient(5L));
        assertFalse(OpdBillController.isRepeatedSettle(batch, patient(5L), entries(savedEntry(1L, batchBill(11L, patient(5L))))));
        assertFalse(OpdBillController.isRepeatedSettle(null, patient(5L), entries(savedEntry(1L, batch))));
    }

    @Test
    void hasSettledEntry_ignoresNewAndRetiredItems() {
        Bill batch = batchBill(10L, patient(5L));
        BillEntry retired = savedEntry(1L, batch);
        retired.getBillItem().setRetired(true);
        assertFalse(OpdBillController.hasSettledEntry(null));
        assertFalse(OpdBillController.hasSettledEntry(entries(newEntry(), retired)));
        assertTrue(OpdBillController.hasSettledEntry(entries(newEntry(), savedEntry(2L, batch))));
    }

    private static class ClearCounter extends OpdBillController {
        int clears;

        @Override
        void clearForNewOpdBill() {
            clears++;
            setLstBillEntries(new ArrayList<>());
        }
    }

    private static ClearCounter openBill(Patient p, BillEntry... e) {
        ClearCounter c = new ClearCounter();
        c.setPatient(p);
        c.setLstBillEntries(entries(e));
        return c;
    }

    @Test
    void prepareOpdBillForPatient_keepsAnUnfinishedBillOfTheSamePatient() {
        ClearCounter c = openBill(patient(5L), newEntry());
        c.prepareOpdBillForPatient(patient(5L));
        org.junit.jupiter.api.Assertions.assertEquals(0, c.clears);
        org.junit.jupiter.api.Assertions.assertEquals(1, c.getLstBillEntries().size());
    }

    @Test
    void prepareOpdBillForPatient_clearsInAllOtherCases() {
        Bill batch = batchBill(10L, patient(5L));
        ClearCounter settled = openBill(patient(5L), savedEntry(1L, batch));
        ClearCounter otherPatient = openBill(patient(5L), newEntry());
        ClearCounter unsavedPatient = openBill(new Patient(), newEntry());
        ClearCounter inward = openBill(patient(5L), newEntry());
        inward.setPatientEncounter(new com.divudi.core.entity.PatientEncounter());

        settled.prepareOpdBillForPatient(patient(5L));
        for (ClearCounter c : Arrays.asList(otherPatient, unsavedPatient)) {
            c.prepareOpdBillForPatient(patient(6L));
        }
        inward.prepareOpdBillForPatient(patient(5L));

        for (ClearCounter c : Arrays.asList(settled, otherPatient, unsavedPatient, inward)) {
            org.junit.jupiter.api.Assertions.assertEquals(1, c.clears);
            assertTrue(c.getLstBillEntries().isEmpty());
        }
        org.junit.jupiter.api.Assertions.assertEquals(Long.valueOf(6L), otherPatient.getPatient().getId());
    }
}
