package com.divudi.bean.opd;

import com.divudi.core.entity.BillEntry;
import com.divudi.bean.collectingCentre.CollectingCentreBillController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.PatientController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.ViewScopeDataTransferController;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.Family;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.Token;
import com.divudi.core.entity.UserPreference;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.facade.FamilyFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.service.FlatRateDiscountService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
        be.setLstBillFees(new ArrayList<>());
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

    private static class ProfileController extends OpdBillController {
        final List<String> warnings = new ArrayList<>();
        final CollectingCentreBillController centre = new CollectingCentreBillController();
        final PatientController patients = new PatientController();

        @Override
        public PaymentMethod getPaymentMethod() {
            return PaymentMethod.Cash;
        }

        @Override
        void showWarningAfterRedirect(String message) {
            warnings.add(message);
        }
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field f = OpdBillController.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static ProfileController openBill(Patient p, BillEntry... e) throws Exception {
        ProfileController c = new ProfileController();
        set(c, "flatRateDiscountService", new FlatRateDiscountService());
        c.centre.setCollectingCentre(new Institution());
        set(c, "collectingCentreBillController", c.centre);
        set(c, "patientController", c.patients);
        set(c, "configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return defaultValue;
            }
        });
        c.setPatient(p);
        c.setLstBillEntries(entries(e));
        c.setComment("old comment");
        return c;
    }

    private static void assertCleared(ProfileController c, Long patientId) {
        assertTrue(c.getLstBillEntries().isEmpty());
        assertNull(c.getComment());
        assertNull(c.getPatientEncounter());
        assertNull(c.centre.getCollectingCentre());
        assertEquals(patientId, c.getPatient().getId());
        assertFalse(c.isPatientDetailsEditable());
    }

    @Test
    void prepareOpdBillForPatient_keepsAnUnfinishedBillOfTheSamePatient() throws Exception {
        ProfileController c = openBill(patient(5L), newEntry());
        set(c, "patientDetailsEditable", true);
        c.prepareOpdBillForPatient(patient(5L));
        assertEquals(1, c.getLstBillEntries().size());
        assertEquals("old comment", c.getComment());
        assertTrue(c.isPatientDetailsEditable());
        assertTrue(c.warnings.isEmpty());
    }

    @Test
    void prepareOpdBillForPatient_clearsASettledBillWithoutAMessage() throws Exception {
        for (Long next : Arrays.asList(5L, 6L)) {
            ProfileController c = openBill(patient(5L), savedEntry(1L, batchBill(10L, patient(5L))));
            c.prepareOpdBillForPatient(patient(next));
            assertCleared(c, next);
            assertTrue(c.warnings.isEmpty());
        }
    }

    @Test
    void prepareOpdBillForPatient_tellsThatAnUnfinishedBillOfAnotherPatientWasCleared() throws Exception {
        for (Patient previous : Arrays.asList(patient(5L), new Patient())) {
            ProfileController c = openBill(previous, newEntry());
            c.prepareOpdBillForPatient(patient(6L));
            assertCleared(c, 6L);
            assertEquals(Arrays.asList("The unfinished OPD bill was cleared."), c.warnings);
        }
    }

    @Test
    void prepareOpdBillForPatient_clearsAnInwardServiceBillOfTheSamePatient() throws Exception {
        ProfileController c = openBill(patient(5L), newEntry());
        c.setPatientEncounter(new PatientEncounter());
        c.prepareOpdBillForPatient(patient(5L));
        assertCleared(c, 5L);
        assertEquals(Arrays.asList("The unfinished inward service bill was cleared."), c.warnings);
    }

    @Test
    void prepareOpdBillForPatient_givesNoMessage_whenThereWasNoItem() throws Exception {
        ProfileController c = openBill(patient(5L));
        c.prepareOpdBillForPatient(patient(6L));
        assertCleared(c, 6L);
        assertTrue(c.warnings.isEmpty());
    }

    // A bill page that was used for another patient, with the details form open.
    private static ProfileController openedForAnotherPatient() throws Exception {
        ProfileController c = openBill(patient(5L));
        SessionController session = new SessionController();
        session.setOpdBillingAfterShiftStart(false);
        session.setOpdBillItemSearchByAutocomplete(false);
        session.setApplicationPreference(new UserPreference());
        set(c, "sessionController", session);
        set(c, "patientDetailsEditable", true);
        return c;
    }

    // An old search result, empty or with patients, hides the patient on the bill page.
    @Test
    void aSavedPatientIsShownAfterAnOldQuickSearch() throws Exception {
        for (List<Patient> oldResult : Arrays.<List<Patient>>asList(new ArrayList<Patient>(), Arrays.asList(patient(7L), patient(8L)))) {
            ProfileController c = openedForAnotherPatient();
            c.patients.setQuickSearchPatientList(oldResult);
            c.navigateToNewOpdBill(patient(6L));
            assertNull(c.patients.getQuickSearchPatientList());

            c.patients.setQuickSearchPatientList(oldResult);
            c.prepareOpdBillForPatient(patient(9L));
            assertNull(c.patients.getQuickSearchPatientList());

            c.setLstBillEntries(entries(newEntry()));
            c.patients.setQuickSearchPatientList(oldResult);
            c.prepareOpdBillForPatient(patient(9L));
            assertEquals(1, c.getLstBillEntries().size());
            assertNull(c.patients.getQuickSearchPatientList());
        }
    }

    @Test
    void navigateToNewOpdBill_closesTheDetailsOfASavedPatient() throws Exception {
        ProfileController c = openedForAnotherPatient();
        c.navigateToNewOpdBill(patient(6L));
        assertEquals(6L, c.getPatient().getId());
        assertFalse(c.isPatientDetailsEditable());
    }

    @Test
    void navigateToNewOpdBill_opensTheDetailsOfANewPatient() throws Exception {
        ProfileController c = openedForAnotherPatient();
        c.navigateToNewOpdBill(new Patient());
        assertNull(c.getPatient().getId());
        assertTrue(c.isPatientDetailsEditable());

        set(c, "patientDetailsEditable", false);
        c.navigateToNewOpdBill();
        assertNull(c.getPatient().getId());
        assertTrue(c.isPatientDetailsEditable());
    }

    @Test
    void navigateToNewOpdBillWithPaymentScheme_closesTheDetailsOfASavedPatient() throws Exception {
        ProfileController c = openedForAnotherPatient();
        c.navigateToNewOpdBillWithPaymentScheme(patient(6L), null);
        assertEquals(6L, c.getPatient().getId());
        assertFalse(c.isPatientDetailsEditable());
    }

    @Test
    void navigateToNewOpdBillWithPaymentScheme_closesTheDetailsOfAFamilyMember() throws Exception {
        ProfileController c = openedForAnotherPatient();
        set(c, "patientFacade", new PatientFacade() {
            @Override
            public Patient findWithoutCache(Object id) {
                return patient((Long) id);
            }
        });
        set(c, "familyFacade", new FamilyFacade() {
            @Override
            public Family findWithoutCache(Object id) {
                return new Family();
            }
        });
        c.navigateToNewOpdBillWithPaymentScheme(patient(6L), null, new Family());
        assertEquals(6L, c.getPatient().getId());
        assertFalse(c.isPatientDetailsEditable());
    }

    @Test
    void navigateToNewOpdBillFromToken_closesTheDetailsOfASavedPatient() throws Exception {
        ProfileController c = openedForAnotherPatient();
        Token token = new Token();
        token.setPatient(patient(6L));
        c.setToken(token);
        c.navigateToNewOpdBillFromToken();
        assertEquals(6L, c.getPatient().getId());
        assertFalse(c.isPatientDetailsEditable());
    }

    @Test
    void navigateToNewOpdBillFromChannelling_closesTheDetailsOfASavedPatient() throws Exception {
        ProfileController c = openedForAnotherPatient();
        Bill booking = new Bill();
        booking.setPatient(patient(6L));
        BillSession session = new BillSession();
        session.setBill(booking);
        session.setSessionInstance(new SessionInstance());
        ViewScopeDataTransferController transfer = new ViewScopeDataTransferController();
        transfer.setSelectedBillSession(session);
        set(c, "viewScopeDataTransferController", transfer);
        c.navigateToNewOpdBillFromChannelling();
        assertEquals(6L, c.getPatient().getId());
        assertFalse(c.isPatientDetailsEditable());
    }
}
