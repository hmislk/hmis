package com.divudi.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.data.LoyaltyEntryType;
import com.divudi.core.data.dto.LoyaltyLedgerRowDTO;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.membership.MembershipScheme;
import com.divudi.core.entity.membership.LoyaltyPointEntry;
import com.divudi.core.facade.LoyaltyPointEntryFacade;
import com.divudi.core.facade.PatientFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import com.divudi.core.facade.PatientMergeRecordFacade;
import java.util.Arrays;
import java.util.Date;

import org.junit.jupiter.api.Test;

class LoyaltyPointServiceTest {

    @Test
    void earnedPointsAreRoundedDown() {
        assertEquals(1L, LoyaltyPointService.pointsEarned(1000.0, 0.1));
        assertEquals(0L, LoyaltyPointService.pointsEarned(999.0, 0.1));
        assertEquals(5L, LoyaltyPointService.pointsEarned(1000.0, 0.5));
        assertEquals(10L, LoyaltyPointService.pointsEarned(250.0, 4.0));
    }

    @Test
    void noPointsForZeroRateOrValue() {
        assertEquals(0L, LoyaltyPointService.pointsEarned(1000.0, 0.0));
        assertEquals(0L, LoyaltyPointService.pointsEarned(0.0, 5.0));
        assertEquals(0L, LoyaltyPointService.pointsEarned(-100.0, 5.0));
    }

    @Test
    void pointsThatPayAnAmountAreRoundedUp() {
        assertEquals(1000L, LoyaltyPointService.pointsForAmount(1000.0));
        assertEquals(1001L, LoyaltyPointService.pointsForAmount(1000.01));
        assertEquals(0L, LoyaltyPointService.pointsForAmount(0.0));
    }

    @Test
    void proportionalTakeBackIsExact() {
        assertEquals(850L, LoyaltyPointService.pointsTakenBackForReturn(2179L, 2179.0, 850.0));
        assertEquals(2179L, LoyaltyPointService.pointsTakenBackForReturn(2179L, 2179.0, 2179.0));
        assertEquals(8L, LoyaltyPointService.pointsTakenBackForReturn(25L, 1000.0, 333.0));
    }

    @Test
    void takeBackEdgeCases() {
        assertEquals(0L, LoyaltyPointService.pointsTakenBackForReturn(25L, 0.0, 10.0));
        assertEquals(0L, LoyaltyPointService.pointsTakenBackForReturn(25L, -100.0, 10.0));
        assertEquals(25L, LoyaltyPointService.pointsTakenBackForReturn(25L, 1000.0, 1500.0));
    }

    @Test
    void giveBackIsAllPointsForTheFullBillValue() {
        assertEquals(1100L, LoyaltyPointService.pointsGivenBackForReturn(1100L, 1000.0, 1000.0));
    }

    @Test
    void giveBackForHalfAVatBillIsHalfTheGrossRoundedUp() {
        assertEquals(550L, LoyaltyPointService.pointsGivenBackForReturn(1100L, 1000.0, 500.0));
        assertEquals(4L, LoyaltyPointService.pointsGivenBackForReturn(11L, 20.0, 7.0));
    }

    @Test
    void giveBackIsZeroForZeroOrNegativeInputs() {
        assertEquals(0L, LoyaltyPointService.pointsGivenBackForReturn(0L, 1000.0, 500.0));
        assertEquals(0L, LoyaltyPointService.pointsGivenBackForReturn(1100L, 0.0, 500.0));
        assertEquals(0L, LoyaltyPointService.pointsGivenBackForReturn(1100L, 1000.0, 0.0));
        assertEquals(0L, LoyaltyPointService.pointsGivenBackForReturn(1100L, 1000.0, -5.0));
    }

    @Test
    void giveBackForAnAmountAboveTheBillIsAllPoints() {
        assertEquals(1100L, LoyaltyPointService.pointsGivenBackForReturn(1100L, 1000.0, 1500.0));
    }

    @Test
    void correctionNeedsAReason() {
        assertNotNull(LoyaltyPointService.correctionRefusal(10L, null, 0L));
        assertNotNull(LoyaltyPointService.correctionRefusal(10L, "", 0L));
        assertNotNull(LoyaltyPointService.correctionRefusal(10L, "   ", 0L));
    }

    @Test
    void correctionNeedsNonZeroPoints() {
        assertNotNull(LoyaltyPointService.correctionRefusal(0L, "Entry error", 50L));
    }

    @Test
    void correctionCanAddAnyAmount() {
        assertNull(LoyaltyPointService.correctionRefusal(1L, "Entry error", 0L));
        assertNull(LoyaltyPointService.correctionRefusal(1000000000L, "Entry error", 0L));
    }

    @Test
    void removalMayTakeBalanceToZeroButNotBelow() {
        assertNull(LoyaltyPointService.correctionRefusal(-50L, "Entry error", 50L));
        assertNull(LoyaltyPointService.correctionRefusal(-10L, "Entry error", 50L));
        assertNotNull(LoyaltyPointService.correctionRefusal(-51L, "Entry error", 50L));
        assertNotNull(LoyaltyPointService.correctionRefusal(-1L, "Entry error", 0L));
    }

    @Test
    void adjustmentIsAnEntryType() {
        assertEquals("Manual correction", LoyaltyEntryType.ADJUSTMENT.getLabel());
    }

    @Test
    void ledgerTotalIsTheSumOfTheRowsShown() {
        LoyaltyLedgerRowDTO a = new LoyaltyLedgerRowDTO(1L, new Date(), 1L, "P1", "A", LoyaltyEntryType.EARN, 25L, null, null, null);
        LoyaltyLedgerRowDTO b = new LoyaltyLedgerRowDTO(2L, new Date(), 1L, "P1", "A", LoyaltyEntryType.REDEEM, -10L, null, null, null);
        LoyaltyLedgerRowDTO c = new LoyaltyLedgerRowDTO(3L, new Date(), 2L, "P2", "B", LoyaltyEntryType.ADJUSTMENT, 5L, null, "x", null);
        assertEquals(20L, LoyaltyPointService.sumPoints(Arrays.asList(a, b, c)));
        assertEquals(0L, LoyaltyPointService.sumPoints(null));
        assertEquals(0L, LoyaltyPointService.sumPoints(Arrays.<LoyaltyLedgerRowDTO>asList()));
    }

    @Test
    void ledgerQueryAddsFiltersOnlyWhenSet() {
        String none = LoyaltyPointService.ledgerJpql(false, false);
        assertTrue(none.contains("e.createdAt between :fd and :td"));
        assertFalse(none.contains(":pid"));
        assertFalse(none.contains(":et"));
        String both = LoyaltyPointService.ledgerJpql(true, true);
        assertTrue(both.contains("p.id=:pid"));
        assertTrue(both.contains("e.entryType=:et"));
    }

    private static class FakePatients extends PatientFacade {

        final Patient locked;

        FakePatients(Patient locked) {
            this.locked = locked;
        }

        @Override
        public void refresh(Patient p) {
        }

        @Override
        public Patient findWithLock(Object id) {
            return locked;
        }
    }

    private static class FakeEntries extends LoyaltyPointEntryFacade {

        final List<LoyaltyPointEntry> created = new ArrayList<>();
        LoyaltyPointEntry current;
        long balance;
        final List<Long> holderReads = new ArrayList<>();

        @Override
        public LoyaltyPointEntry findWithLock(Object id) {
            return current;
        }

        @Override
        public long findLongByJpqlStrict(String jpql, Map<String, Object> parameters) {
            if (jpql.contains("select e.patient.id")) {
                return holderReads.size() > 1 ? holderReads.remove(0) : holderReads.get(0);
            }
            return balance;
        }

        @Override
        public void create(LoyaltyPointEntry e) {
            created.add(e);
        }
    }

    private static LoyaltyPointService serviceWith(PatientFacade patients, LoyaltyPointEntryFacade entries) throws Exception {
        LoyaltyPointService s = new LoyaltyPointService();
        Field f = LoyaltyPointService.class.getDeclaredField("patientFacade");
        f.setAccessible(true);
        f.set(s, patients);
        Field g = LoyaltyPointService.class.getDeclaredField("entryFacade");
        g.setAccessible(true);
        g.set(s, entries);
        return s;
    }

    private static Patient patientWithId(long id) {
        Patient p = new Patient();
        p.setId(id);
        return p;
    }

    @Test
    void correctionRefusedWhenThePatientWasMerged() throws Exception {
        Patient held = patientWithId(2L);
        Patient reloaded = patientWithId(2L);
        reloaded.setRetired(true);
        FakeEntries entries = new FakeEntries();
        LoyaltyPointService s = serviceWith(new FakePatients(reloaded), entries);
        LoyaltyPointException ex = assertThrows(LoyaltyPointException.class,
                () -> s.correct(held, 10L, "Entry error", null, null, null));
        assertTrue(ex.getMessage().contains("merged"));
        assertTrue(entries.created.isEmpty());
    }

    @Test
    void correctionWritesOneAdjustmentRowForTheReloadedPatient() throws Exception {
        Patient held = patientWithId(2L);
        Patient reloaded = patientWithId(2L);
        FakeEntries entries = new FakeEntries();
        LoyaltyPointService s = serviceWith(new FakePatients(reloaded), entries);
        s.correct(held, 10L, " Entry error ", null, null, null);
        assertEquals(1, entries.created.size());
        assertEquals(LoyaltyEntryType.ADJUSTMENT, entries.created.get(0).getEntryType());
        assertEquals("Entry error", entries.created.get(0).getComments());
        assertSame(reloaded, entries.created.get(0).getPatient());
    }

    @Test
    void undoRedeemRefundsThePatientThatHoldsTheDebitNow() throws Exception {
        Patient secondary = patientWithId(2L);
        Patient primary = patientWithId(1L);
        LoyaltyPointEntry held = new LoyaltyPointEntry();
        held.setId(7L);
        held.setPatient(secondary);
        held.setPoints(-30L);
        LoyaltyPointEntry fresh = new LoyaltyPointEntry();
        fresh.setId(7L);
        fresh.setPatient(primary);
        fresh.setPoints(-30L);
        FakeEntries entries = new FakeEntries();
        entries.current = fresh;
        entries.holderReads.add(1L);
        LoyaltyPointService s = serviceWith(new FakePatients(primary), entries);
        s.undoRedeem(held);
        assertEquals(1, entries.created.size());
        assertSame(primary, entries.created.get(0).getPatient());
        assertEquals(30L, entries.created.get(0).getPoints());
        assertEquals(LoyaltyEntryType.REDEEM_CANCEL, entries.created.get(0).getEntryType());
    }

    @Test
    void undoRedeemRefusesWhenTheHolderChangesBetweenTheReads() throws Exception {
        Patient secondary = patientWithId(2L);
        LoyaltyPointEntry held = new LoyaltyPointEntry();
        held.setId(7L);
        held.setPatient(secondary);
        held.setPoints(-30L);
        FakeEntries entries = new FakeEntries();
        LoyaltyPointEntry movedNow = new LoyaltyPointEntry();
        movedNow.setId(7L);
        movedNow.setPatient(patientWithId(1L));
        movedNow.setPoints(-30L);
        entries.current = movedNow;
        entries.holderReads.add(2L);
        LoyaltyPointService s = serviceWith(new FakePatients(secondary), entries);
        assertThrows(LoyaltyPointException.class, () -> s.undoRedeem(held));
        assertTrue(entries.created.isEmpty());
    }

    private static class MapPatients extends PatientFacade {

        final Map<Long, Patient> byId = new java.util.HashMap<>();
        final List<Long> lockOrder = new ArrayList<>();

        @Override
        public void refresh(Patient p) {
        }

        @Override
        public Patient findWithLock(Object id) {
            lockOrder.add((Long) id);
            return byId.get(id);
        }
    }

    private static class FakeMerges extends PatientMergeRecordFacade {

        final Map<Long, Long> keptBySecondary = new java.util.HashMap<>();

        @Override
        public List<Long> findLongValuesByJpql(String jpql, Map<String, Object> parameters) {
            Long kept = keptBySecondary.get((Long) parameters.get("sid"));
            return kept == null ? new ArrayList<>() : new ArrayList<>(Arrays.asList(kept));
        }
    }

    private static LoyaltyPointService earnService(MapPatients patients, FakeMerges merges) throws Exception {
        LoyaltyPointService s = serviceWith(patients, new FakeEntries());
        Field f = LoyaltyPointService.class.getDeclaredField("patientMergeRecordFacade");
        f.setAccessible(true);
        f.set(s, merges);
        return s;
    }

    @Test
    void earnGoesToTheKeptPatientWhenTheHeldPatientWasMerged() throws Exception {
        Patient held = patientWithId(2L);
        Patient secondary = patientWithId(2L);
        secondary.setRetired(true);
        Patient kept = patientWithId(1L);
        MapPatients patients = new MapPatients();
        patients.byId.put(2L, secondary);
        patients.byId.put(1L, kept);
        FakeMerges merges = new FakeMerges();
        merges.keptBySecondary.put(2L, 1L);
        assertSame(kept, earnService(patients, merges).resolveEarnTarget(held));
    }

    @Test
    void earnFollowsAChainOfMerges() throws Exception {
        Patient held = patientWithId(3L);
        Patient p3 = patientWithId(3L);
        p3.setRetired(true);
        Patient p2 = patientWithId(2L);
        p2.setRetired(true);
        Patient p1 = patientWithId(1L);
        MapPatients patients = new MapPatients();
        patients.byId.put(3L, p3);
        patients.byId.put(2L, p2);
        patients.byId.put(1L, p1);
        FakeMerges merges = new FakeMerges();
        merges.keptBySecondary.put(3L, 2L);
        merges.keptBySecondary.put(2L, 1L);
        assertSame(p1, earnService(patients, merges).resolveEarnTarget(held));
    }

    @Test
    void earnKeepsTheHeldPatientWhenNoActiveMergeIsFound() throws Exception {
        Patient held = patientWithId(2L);
        Patient retired = patientWithId(2L);
        retired.setRetired(true);
        MapPatients patients = new MapPatients();
        patients.byId.put(2L, retired);
        assertSame(held, earnService(patients, new FakeMerges()).resolveEarnTarget(held));
    }

    @Test
    void earnKeepsTheHeldPatientWhenItIsNotRetired() throws Exception {
        Patient held = patientWithId(2L);
        MapPatients patients = new MapPatients();
        patients.byId.put(2L, patientWithId(2L));
        assertSame(held, earnService(patients, new FakeMerges()).resolveEarnTarget(held));
    }

    @Test
    void earnLocksTheChainInAscendingIdOrder() throws Exception {
        Patient held = patientWithId(5L);
        Patient secondary = patientWithId(5L);
        secondary.setRetired(true);
        MapPatients patients = new MapPatients();
        patients.byId.put(5L, secondary);
        patients.byId.put(1L, patientWithId(1L));
        FakeMerges merges = new FakeMerges();
        merges.keptBySecondary.put(5L, 1L);
        earnService(patients, merges).resolveEarnTarget(held);
        assertEquals(Arrays.asList(1L, 5L), patients.lockOrder.subList(0, 2));
    }

    @Test
    void earnRateUsesTheSchemeOfTheKeptPatientWhenItHasOne() {
        Patient original = patientWithId(2L);
        MembershipScheme originalScheme = new MembershipScheme();
        original.getPerson().setMembershipScheme(originalScheme);
        Patient kept = patientWithId(1L);
        assertSame(originalScheme, LoyaltyPointService.schemeFor(original, kept));
        MembershipScheme keptScheme = new MembershipScheme();
        kept.getPerson().setMembershipScheme(keptScheme);
        assertSame(keptScheme, LoyaltyPointService.schemeFor(original, kept));
        assertSame(originalScheme, LoyaltyPointService.schemeFor(original, original));
    }

    @Test
    void earnWritesToTheOriginalWhenItIsRetiredWithoutAnActiveMerge() throws Exception {
        Patient held = patientWithId(2L);
        Patient retired = patientWithId(2L);
        retired.setRetired(true);
        MapPatients patients = new MapPatients();
        patients.byId.put(2L, retired);
        assertSame(held, earnService(patients, new FakeMerges()).resolveEarnTarget(held));
    }

    @Test
    void earnWritesToTheOriginalWhenTheKeptPatientWasMergedAwayAfterTheRead() throws Exception {
        Patient held = patientWithId(2L);
        Patient secondary = patientWithId(2L);
        secondary.setRetired(true);
        Patient keptNowRetired = patientWithId(5L);
        keptNowRetired.setRetired(true);
        MapPatients patients = new MapPatients();
        patients.byId.put(2L, secondary);
        patients.byId.put(5L, keptNowRetired);
        FakeMerges merges = new FakeMerges();
        merges.keptBySecondary.put(2L, 5L);
        assertSame(held, earnService(patients, merges).resolveEarnTarget(held));
    }

    @Test
    void earnWritesToTheOriginalWhenItWasMergedAfterTheChainRead() throws Exception {
        Patient held = patientWithId(2L);
        Patient retiredNow = patientWithId(2L);
        retiredNow.setRetired(true);
        MapPatients patients = new MapPatients();
        patients.byId.put(2L, retiredNow);
        assertSame(held, earnService(patients, new FakeMerges()).resolveEarnTarget(held));
    }

    @Test
    void earnTakesNoMergeRecordLock() {
        for (java.lang.reflect.Method m : PatientMergeRecordFacade.class.getDeclaredMethods()) {
            assertFalse(m.getName().contains("Lock"), "earn must not lock merge records");
        }
    }

    @Test
    void earnFollowsALongChainOfMerges() throws Exception {
        MapPatients patients = new MapPatients();
        FakeMerges merges = new FakeMerges();
        for (long id = 1L; id <= 7L; id++) {
            Patient p = patientWithId(id);
            p.setRetired(id > 1L);
            patients.byId.put(id, p);
            if (id > 1L) {
                merges.keptBySecondary.put(id, id - 1L);
            }
        }
        assertSame(patients.byId.get(1L), earnService(patients, merges).resolveEarnTarget(patientWithId(7L)));
    }
}
