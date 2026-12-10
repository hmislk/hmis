package com.divudi.service;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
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
import com.divudi.core.data.PatientMergeStatus;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.PatientMergeRecord;
import com.divudi.core.entity.Person;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.LoyaltyRateFacade;
import com.divudi.core.entity.membership.LoyaltyRate;
import com.divudi.core.facade.PatientMergeRecordFacade;
import com.divudi.core.data.PaymentMethod;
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
    void pointsRefundIsRefusedWhenNoPointsAreStillSpent() {
        assertNotNull(LoyaltyPointService.pointsRefundRefusal(true, true, 0L));
        assertNull(LoyaltyPointService.pointsRefundRefusal(true, true, 500L));
    }

    @Test
    void pointsRefundRuleDoesNothingWhenOffOrNotRefundedInPoints() {
        assertNull(LoyaltyPointService.pointsRefundRefusal(false, true, 0L));
        assertNull(LoyaltyPointService.pointsRefundRefusal(true, false, 0L));
    }

    @Test
    void detectsPatientPointsAlone() {
        assertTrue(LoyaltyPointService.usesPatientPoints(PaymentMethod.PatientPoints, null));
        assertFalse(LoyaltyPointService.usesPatientPoints(PaymentMethod.Cash, null));
        assertFalse(LoyaltyPointService.usesPatientPoints(null, null));
    }

    @Test
    void detectsPatientPointsInMultiplePaymentMethods() {
        ComponentDetail cash = new ComponentDetail();
        cash.setPaymentMethod(PaymentMethod.Cash);
        ComponentDetail points = new ComponentDetail();
        points.setPaymentMethod(PaymentMethod.PatientPoints);
        ComponentDetail multiple = new ComponentDetail();
        multiple.getMultiplePaymentMethodComponentDetails().add(cash);
        PaymentMethodData data = new PaymentMethodData();
        data.setPaymentMethodMultiple(multiple);
        assertFalse(LoyaltyPointService.usesPatientPoints(PaymentMethod.MultiplePaymentMethods, data));
        multiple.getMultiplePaymentMethodComponentDetails().add(points);
        assertTrue(LoyaltyPointService.usesPatientPoints(PaymentMethod.MultiplePaymentMethods, data));
        assertFalse(LoyaltyPointService.usesPatientPoints(PaymentMethod.Cash, data));
    }

    @Test
    void balanceIsFormatted() {
        assertEquals("0 points", LoyaltyPointService.formatBalance(0L));
        assertEquals("1 point", LoyaltyPointService.formatBalance(1L));
        assertEquals("120 points", LoyaltyPointService.formatBalance(120L));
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
        final Map<Long, Long> balanceByPatient = new java.util.HashMap<>();
        final Map<LoyaltyEntryType, LoyaltyPointEntry> rowByType = new java.util.HashMap<>();
        List<String> events;
        int lockedBalanceReads;
        Patient holderAfterRefresh;

        @Override
        public void refresh(LoyaltyPointEntry e) {
            if (holderAfterRefresh != null) {
                e.setPatient(holderAfterRefresh);
            }
        }

        @Override
        public List<LoyaltyPointEntry> findByJpqlWithLock(String jpql, Map<String, Object> parameters,
                javax.persistence.LockModeType mode) {
            lockedBalanceReads++;
            LoyaltyPointEntry e = new LoyaltyPointEntry();
            e.setPoints(balanceByPatient.getOrDefault(parameters.get("pid"), 0L));
            return new ArrayList<>(Arrays.asList(e));
        }

        @Override
        public LoyaltyPointEntry findFirstByJpql(String jpql, Map<String, Object> parameters) {
            if (events != null) {
                events.add("rowOf");
            }
            return rowByType.get((LoyaltyEntryType) parameters.get("type"));
        }

        @Override
        public LoyaltyPointEntry findWithLock(Object id) {
            return current;
        }

        @Override
        public long findLongByJpqlStrict(String jpql, Map<String, Object> parameters) {
            if (jpql.contains("select e.patient.id")) {
                return holderReads.size() > 1 ? holderReads.remove(0) : holderReads.get(0);
            }
            Object pid = parameters == null ? null : parameters.get("pid");
            if (pid != null && balanceByPatient.containsKey(pid)) {
                return balanceByPatient.get(pid);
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
        List<String> events;

        @Override
        public void refresh(Patient p) {
        }

        @Override
        public Patient findWithLock(Object id) {
            if (events != null) {
                events.add("patientLock");
            }
            lockOrder.add((Long) id);
            return byId.get(id);
        }
    }

    private static class FakeMerges extends PatientMergeRecordFacade {

        final Map<Long, Long> keptBySecondary = new java.util.HashMap<>();
        final java.util.Set<Long> reversedSecondaries = new java.util.HashSet<>();
        final java.util.Set<Long> staleSecondaries = new java.util.HashSet<>();
        List<String> events;

        @Override
        public void refresh(PatientMergeRecord r) {
            if (reversedSecondaries.contains(r.getId() - 1000L)) {
                r.setStatus(PatientMergeStatus.REVERSED);
            }
        }

        private PatientMergeRecord record(Long secondaryId) {
            PatientMergeRecord r = new PatientMergeRecord();
            r.setId(1000L + secondaryId);
            r.setPrimaryPatient(patientWithId(keptBySecondary.get(secondaryId)));
            r.setStatus(reversedSecondaries.contains(secondaryId) && !staleSecondaries.contains(secondaryId)
                    ? PatientMergeStatus.REVERSED : PatientMergeStatus.ACTIVE);
            return r;
        }

        @Override
        public List<PatientMergeRecord> findByJpql(String jpql, Map<String, Object> parameters) {
            if (events != null) {
                events.add("chain");
            }
            Long sid = (Long) parameters.get("sid");
            List<PatientMergeRecord> out = new ArrayList<>();
            if (keptBySecondary.containsKey(sid)) {
                PatientMergeRecord r = record(sid);
                r.setStatus(PatientMergeStatus.ACTIVE);
                out.add(r);
            }
            return out;
        }

        @Override
        public PatientMergeRecord findWithLock(Object id) {
            if (events != null) {
                events.add("recordLock");
            }
            return record(((Long) id) - 1000L);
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

    @Test
    void reversedMergeOfTheChainSendsTheEarnToTheOriginal() throws Exception {
        Patient held = patientWithId(2L);
        Patient secondary = patientWithId(2L);
        secondary.setRetired(true);
        MapPatients patients = new MapPatients();
        patients.byId.put(2L, secondary);
        patients.byId.put(1L, patientWithId(1L));
        FakeMerges merges = new FakeMerges();
        merges.keptBySecondary.put(2L, 1L);
        merges.reversedSecondaries.add(2L);
        // findByJpql returns the record as ACTIVE (plain read); the locked read sees REVERSED
        assertSame(held, earnService(patients, merges).resolveEarnTarget(held));
    }

    private static Bill earnBill() {
        Bill b = new Bill();
        b.setId(50L);
        b.setNetTotal(1000.0);
        b.setBillTypeAtomic(com.divudi.core.data.BillTypeAtomic.OPD_BILL_WITH_PAYMENT);
        return b;
    }

    private static Patient memberPatient(long id) {
        Patient p = patientWithId(id);
        MembershipScheme ms = new MembershipScheme();
        ms.setId(9L);
        p.getPerson().setMembershipScheme(ms);
        return p;
    }

    private static LoyaltyPointService earnServiceWithBill(FakeEntries entries, List<String> events) throws Exception {
        return earnServiceWithBill(entries, events, false);
    }

    private static LoyaltyPointService earnServiceWithBill(FakeEntries entries, List<String> events,
            boolean merged) throws Exception {
        MapPatients patients = new MapPatients();
        patients.events = events;
        Patient two = memberPatient(2L);
        patients.byId.put(2L, two);
        FakeMerges merges = new FakeMerges();
        merges.events = events;
        if (merged) {
            two.setRetired(true);
            patients.byId.put(1L, patientWithId(1L));
            merges.keptBySecondary.put(2L, 1L);
        }
        LoyaltyPointService s = serviceWith(patients, entries);
        Field f = LoyaltyPointService.class.getDeclaredField("patientMergeRecordFacade");
        f.setAccessible(true);
        f.set(s, merges);
        Field g = LoyaltyPointService.class.getDeclaredField("billFacade");
        g.setAccessible(true);
        g.set(s, new BillFacade() {
            @Override
            public Bill findWithLock(Object id) {
                assertEquals(earnBill().getId(), id);
                events.add("billLock");
                return earnBill();
            }
        });
        Field h = LoyaltyPointService.class.getDeclaredField("rateFacade");
        h.setAccessible(true);
        h.set(s, new LoyaltyRateFacade() {
            @Override
            public LoyaltyRate findFirstByJpql(String jpql, Map<String, Object> parameters) {
                LoyaltyRate r = new LoyaltyRate();
                r.setRatePercent(1.0);
                return r;
            }
        });
        Field c = LoyaltyPointService.class.getDeclaredField("configOptionApplicationController");
        c.setAccessible(true);
        c.set(s, new com.divudi.bean.common.ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return true;
            }
        });
        return s;
    }

    @Test
    void earnLocksTheBillRowFirstAndUsesNoLockingReadOnTheEarnRange() throws Exception {
        List<String> events = new ArrayList<>();
        FakeEntries entries = new FakeEntries() {
            @Override
            public List<LoyaltyPointEntry> findByJpqlWithLock(String jpql, Map<String, Object> parameters,
                    javax.persistence.LockModeType mode) {
                throw new AssertionError("no locking read on the empty EARN range");
            }
        };
        LoyaltyPointService s = earnServiceWithBill(entries, events);
        long points = s.earnForBill(earnBill(), memberPatient(2L), PaymentMethod.Cash, null, null, null);
        assertEquals(10L, points);
        assertEquals(1, entries.created.size());
        assertEquals("billLock", events.get(0));
    }

    @Test
    void secondEarnOfTheSameBillWritesNothing() throws Exception {
        List<String> events = new ArrayList<>();
        FakeEntries entries = new FakeEntries();
        entries.balance = 10L; // the plain sum of EARN rows of the bill is already 10
        LoyaltyPointService s = earnServiceWithBill(entries, events);
        assertEquals(0L, s.earnAfterBillLock(earnBill(), memberPatient(2L), null, null, null));
        assertTrue(entries.created.isEmpty());
    }

    private static boolean isPatientLock(String e) {
        return "patientLock".equals(e);
    }

    @Test
    void oneHopEarnLocksEveryPatientBeforeTheMergeRecord() throws Exception {
        List<String> events = new ArrayList<>();
        FakeEntries entries = new FakeEntries();
        LoyaltyPointService s = earnServiceWithBill(entries, events, true);
        assertEquals(10L, s.earnForBill(earnBill(), memberPatient(2L), PaymentMethod.Cash, null, null, null));
        int recordLock = events.indexOf("recordLock");
        assertTrue(recordLock > 0, "the merge record is locked");
        assertEquals(1, java.util.Collections.frequency(events, "recordLock"));
        for (int i = 0; i < events.size(); i++) {
            if (isPatientLock(events.get(i))) {
                assertTrue(i < recordLock, "patient lock after the merge record lock");
            }
        }
        assertEquals(Long.valueOf(1L), entries.created.get(0).getPatient().getId());
    }

    @Test
    void earnWithoutAMergeTakesNoMergeRecordLock() throws Exception {
        List<String> events = new ArrayList<>();
        FakeEntries entries = new FakeEntries();
        LoyaltyPointService s = earnServiceWithBill(entries, events, false);
        assertEquals(10L, s.earnForBill(earnBill(), memberPatient(2L), PaymentMethod.Cash, null, null, null));
        assertFalse(events.contains("recordLock"));
    }

    @Test
    void staleMergeRecordIsRefreshedAfterTheLock() throws Exception {
        Patient held = patientWithId(2L);
        Patient secondary = patientWithId(2L);
        secondary.setRetired(true);
        MapPatients patients = new MapPatients();
        patients.byId.put(2L, secondary);
        patients.byId.put(1L, patientWithId(1L));
        FakeMerges merges = new FakeMerges();
        merges.keptBySecondary.put(2L, 1L);
        merges.reversedSecondaries.add(2L);
        merges.staleSecondaries.add(2L); // the managed copy says ACTIVE until it is refreshed
        assertSame(held, earnService(patients, merges).resolveEarnTarget(held));
    }

    /** Bill of patient 2 (A) whose points rows sit on patient 1 (B) after a merge and an unmerge. */
    private static LoyaltyPointService ownerService(FakeEntries entries, Bill bill, MapPatients patients) throws Exception {
        patients.byId.put(1L, patientWithId(1L));
        patients.byId.put(2L, patientWithId(2L));
        LoyaltyPointService s = serviceWith(patients, entries);
        Field c = LoyaltyPointService.class.getDeclaredField("configOptionApplicationController");
        c.setAccessible(true);
        c.set(s, new com.divudi.bean.common.ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return true;
            }
        });
        return s;
    }

    private static LoyaltyPointEntry rowOn(long id, long patientId, LoyaltyEntryType type) {
        LoyaltyPointEntry e = new LoyaltyPointEntry();
        e.setId(id);
        e.setPatient(patientWithId(patientId));
        e.setEntryType(type);
        return e;
    }

    @Test
    void takeBackRefusalUsesTheBalanceOfTheHolderOfTheEarnRow() throws Exception {
        Bill bill = earnBill();
        bill.setPatient(patientWithId(2L));
        FakeEntries entries = new FakeEntries();
        entries.balance = 10L; // earned and still held by the bill
        entries.rowByType.put(LoyaltyEntryType.EARN, rowOn(5L, 1L, LoyaltyEntryType.EARN));
        entries.balanceByPatient.put(2L, 100L);
        entries.balanceByPatient.put(1L, 4L);
        LoyaltyPointService s = ownerService(entries, bill, new MapPatients());
        String refusal = s.takeBackRefusal(bill, 1.0);
        assertNotNull(refusal);
        assertTrue(refusal.contains("balance is 4"));
        entries.balanceByPatient.put(1L, 20L);
        assertNull(s.takeBackRefusal(bill, 1.0));
        assertNull(s.takeBackRefusalForBills(Arrays.asList(bill)));
        entries.balanceByPatient.put(1L, 4L);
        assertNotNull(s.takeBackRefusalForBills(Arrays.asList(bill)));
    }

    @Test
    void takeBackWritesTheNegativeRowToTheHolderOfTheEarnRow() throws Exception {
        Bill bill = earnBill();
        bill.setPatient(patientWithId(2L));
        FakeEntries entries = new FakeEntries();
        entries.balance = 10L;
        LoyaltyPointEntry earnRow = rowOn(5L, 1L, LoyaltyEntryType.EARN);
        entries.rowByType.put(LoyaltyEntryType.EARN, earnRow);
        entries.current = earnRow;
        entries.balanceByPatient.put(1L, 20L);
        MapPatients patients = new MapPatients();
        LoyaltyPointService s = ownerService(entries, bill, patients);
        Bill cancel = new Bill();
        assertEquals(10L, s.takeBackOnCancel(bill, cancel, null, null, null));
        assertEquals(1, entries.created.size());
        assertEquals(Long.valueOf(1L), entries.created.get(0).getPatient().getId());
        assertEquals(-10L, entries.created.get(0).getPoints());
        assertEquals(LoyaltyEntryType.EARN_CANCEL, entries.created.get(0).getEntryType());
        assertEquals(Arrays.asList(2L, 1L), patients.lockOrder.subList(0, 2));
        assertEquals(1, entries.lockedBalanceReads);
    }

    @Test
    void takeBackLocksTheBillPatientBeforeAnyRead() throws Exception {
        Bill bill = earnBill();
        bill.setPatient(patientWithId(2L));
        List<String> events = new ArrayList<>();
        FakeEntries entries = new FakeEntries();
        entries.events = events;
        entries.balance = 10L;
        entries.rowByType.put(LoyaltyEntryType.EARN, rowOn(5L, 2L, LoyaltyEntryType.EARN));
        MapPatients patients = new MapPatients();
        patients.events = events;
        LoyaltyPointService s = ownerService(entries, bill, patients);
        assertEquals(10L, s.takeBackOnCancel(bill, new Bill(), null, null, null));
        assertEquals("patientLock", events.get(0));
        assertTrue(events.indexOf("rowOf") > 0);
        assertEquals(Arrays.asList(2L), patients.lockOrder);
        assertEquals(0, entries.lockedBalanceReads);
        assertEquals(Long.valueOf(2L), entries.created.get(0).getPatient().getId());
    }

    @Test
    void takeBackRefusesWhenTheEarnRowMovedUnderTheLock() throws Exception {
        Bill bill = earnBill();
        bill.setPatient(patientWithId(2L));
        FakeEntries entries = new FakeEntries();
        entries.balance = 10L;
        entries.rowByType.put(LoyaltyEntryType.EARN, rowOn(5L, 1L, LoyaltyEntryType.EARN));
        entries.current = rowOn(5L, 2L, LoyaltyEntryType.EARN);
        LoyaltyPointService s = ownerService(entries, bill, new MapPatients());
        assertThrows(LoyaltyPointException.class, () -> s.takeBackOnCancel(bill, new Bill(), null, null, null));
        assertTrue(entries.created.isEmpty());
    }

    @Test
    void takeBackUsesTheRefreshedHolderOfTheLockedRow() throws Exception {
        Bill bill = earnBill();
        bill.setPatient(patientWithId(2L));
        FakeEntries entries = new FakeEntries();
        entries.balance = 10L;
        LoyaltyPointEntry row = rowOn(5L, 1L, LoyaltyEntryType.EARN);
        entries.rowByType.put(LoyaltyEntryType.EARN, row);
        entries.current = row; // the locked find returns the same managed instance
        entries.holderAfterRefresh = patientWithId(3L);
        LoyaltyPointService s = ownerService(entries, bill, new MapPatients());
        assertThrows(LoyaltyPointException.class, () -> s.takeBackOnCancel(bill, new Bill(), null, null, null));
        assertTrue(entries.created.isEmpty());
    }

    @Test
    void returnRedeemedGivesPointsBackToTheHolderOfTheRedeemRow() throws Exception {
        Bill bill = earnBill();
        bill.setNetTotal(30.0);
        bill.setPatient(patientWithId(2L));
        FakeEntries entries = new FakeEntries();
        entries.balance = -30L; // the plain sum of the REDEEM rows of the bill
        LoyaltyPointEntry redeemRow = rowOn(6L, 1L, LoyaltyEntryType.REDEEM);
        entries.rowByType.put(LoyaltyEntryType.REDEEM, redeemRow);
        entries.current = redeemRow;
        MapPatients patients = new MapPatients();
        LoyaltyPointService s = ownerService(entries, bill, patients);
        assertEquals(30L, s.returnRedeemed(bill, new Bill(), 30.0, true, null, null, null));
        assertEquals(1, entries.created.size());
        assertEquals(Long.valueOf(1L), entries.created.get(0).getPatient().getId());
        assertEquals(LoyaltyEntryType.REDEEM_CANCEL, entries.created.get(0).getEntryType());
        assertEquals(Arrays.asList(2L, 1L), patients.lockOrder.subList(0, 2));
    }

    // ---- Issue #26626: links to the reversed row, retry after a deadlock ----

    private static RuntimeException deadlock() {
        return new javax.ejb.EJBException(new javax.persistence.PersistenceException(
                new java.sql.SQLException("Deadlock found", "40001", 1213)));
    }

    @Test
    void takeBackOnCancelLinksTheRowToTheEarnRow() throws Exception {
        Bill bill = earnBill();
        bill.setPatient(patientWithId(2L));
        FakeEntries entries = new FakeEntries();
        entries.balance = 10L;
        LoyaltyPointEntry earnRow = rowOn(5L, 2L, LoyaltyEntryType.EARN);
        entries.rowByType.put(LoyaltyEntryType.EARN, earnRow);
        LoyaltyPointService s = ownerService(entries, bill, new MapPatients());
        s.takeBackOnCancel(bill, new Bill(), null, null, null);
        assertSame(earnRow, entries.created.get(0).getReversedEntry());
    }

    @Test
    void takeBackOnReturnLinksTheRowToTheEarnRow() throws Exception {
        Bill bill = earnBill();
        bill.setPatient(patientWithId(2L));
        FakeEntries entries = new FakeEntries();
        entries.balance = 10L;
        LoyaltyPointEntry earnRow = rowOn(5L, 2L, LoyaltyEntryType.EARN);
        entries.rowByType.put(LoyaltyEntryType.EARN, earnRow);
        LoyaltyPointService s = ownerService(entries, bill, new MapPatients());
        s.takeBackOnReturn(bill, new Bill(), 1000.0, null, null, null);
        assertEquals(LoyaltyEntryType.EARN_RETURN, entries.created.get(0).getEntryType());
        assertSame(earnRow, entries.created.get(0).getReversedEntry());
    }

    @Test
    void giveBackLinksTheRowToTheRedeemRow() throws Exception {
        Bill bill = earnBill();
        bill.setNetTotal(30.0);
        bill.setPatient(patientWithId(2L));
        FakeEntries entries = new FakeEntries();
        entries.balance = -30L;
        LoyaltyPointEntry redeemRow = rowOn(6L, 2L, LoyaltyEntryType.REDEEM);
        entries.rowByType.put(LoyaltyEntryType.REDEEM, redeemRow);
        LoyaltyPointService s = ownerService(entries, bill, new MapPatients());
        s.returnRedeemed(bill, new Bill(), 30.0, true, null, null, null);
        assertSame(redeemRow, entries.created.get(0).getReversedEntry());
    }

    @Test
    void failedSaveRefundIsLinkedToItsDebitRow() throws Exception {
        Patient primary = patientWithId(1L);
        LoyaltyPointEntry held = new LoyaltyPointEntry();
        held.setId(7L);
        held.setPatient(primary);
        held.setPoints(-30L);
        FakeEntries entries = new FakeEntries();
        entries.current = held;
        entries.holderReads.add(1L);
        LoyaltyPointService s = serviceWith(new FakePatients(primary), entries);
        s.undoRedeem(held);
        assertSame(held, entries.created.get(0).getReversedEntry());
        assertEquals(LoyaltyEntryType.REDEEM_CANCEL, entries.created.get(0).getEntryType());
    }

    @Test
    void earnRowHasNoReversedEntry() throws Exception {
        FakeEntries entries = new FakeEntries();
        LoyaltyPointService s = earnServiceWithBill(entries, new ArrayList<>());
        s.earnForBill(earnBill(), memberPatient(2L), PaymentMethod.Cash, null, null, null);
        assertNull(entries.created.get(0).getReversedEntry());
    }

    /** Entries that fail the first create calls with a deadlock. */
    private static class DeadlockEntries extends FakeEntries {

        int failures;
        int createCalls;
        RuntimeException error = deadlock();

        @Override
        public void create(LoyaltyPointEntry e) {
            createCalls++;
            if (createCalls <= failures) {
                throw error;
            }
            super.create(e);
        }
    }

    @Test
    void earnRunsAgainOnceAfterADeadlock() throws Exception {
        DeadlockEntries entries = new DeadlockEntries();
        entries.failures = 1;
        LoyaltyPointService s = earnServiceWithBill(entries, new ArrayList<>());
        LoyaltyPointService.EarnResult r = s.earnForBills(Arrays.asList(earnBill()), memberPatient(2L),
                PaymentMethod.Cash, null, null, null);
        assertEquals(10L, r.getPoints());
        assertNull(r.getMessage());
        assertEquals(2, entries.createCalls);
        assertEquals(1, entries.created.size());
    }

    @Test
    void secondDeadlockGivesAMessageAndTheNextBillStillEarns() throws Exception {
        DeadlockEntries entries = new DeadlockEntries();
        entries.failures = 2; // both tries of the first bill
        LoyaltyPointService s = earnServiceWithBill(entries, new ArrayList<>());
        LoyaltyPointService.EarnResult r = s.earnForBills(Arrays.asList(earnBill(), earnBill()), memberPatient(2L),
                PaymentMethod.Cash, null, null, null);
        assertNotNull(r.getMessage());
        assertTrue(r.getMessage().contains("need a check"));
        assertEquals(10L, r.getPoints());
        assertEquals(3, entries.createCalls);
        assertEquals(1, entries.created.size());
    }

    @Test
    void earnIsNotRetriedForAnOtherError() throws Exception {
        DeadlockEntries entries = new DeadlockEntries();
        entries.failures = 5;
        entries.error = new IllegalStateException("broken");
        LoyaltyPointService s = earnServiceWithBill(entries, new ArrayList<>());
        LoyaltyPointService.EarnResult r = s.earnForBills(Arrays.asList(earnBill()), memberPatient(2L),
                PaymentMethod.Cash, null, null, null);
        assertNotNull(r.getMessage());
        assertEquals(1, entries.createCalls);
    }

    @Test
    void takeBackOnCancelRunsAgainOnceAfterADeadlock() throws Exception {
        Bill bill = earnBill();
        bill.setPatient(patientWithId(2L));
        DeadlockEntries entries = new DeadlockEntries();
        entries.failures = 1;
        entries.balance = 10L;
        entries.rowByType.put(LoyaltyEntryType.EARN, rowOn(5L, 2L, LoyaltyEntryType.EARN));
        LoyaltyPointService s = ownerService(entries, bill, new MapPatients());
        assertNull(s.reverseEarnedOnCancel(bill, new Bill(), null, null, null));
        assertEquals(2, entries.createCalls);
        assertEquals(1, entries.created.size());
    }

    @Test
    void takeBackOnCancelGivesAMessageAfterASecondDeadlock() throws Exception {
        Bill bill = earnBill();
        bill.setPatient(patientWithId(2L));
        DeadlockEntries entries = new DeadlockEntries();
        entries.failures = 2;
        entries.balance = 10L;
        entries.rowByType.put(LoyaltyEntryType.EARN, rowOn(5L, 2L, LoyaltyEntryType.EARN));
        LoyaltyPointService s = ownerService(entries, bill, new MapPatients());
        String message = s.reverseEarnedOnCancel(bill, new Bill(), null, null, null);
        assertNotNull(message);
        assertTrue(message.contains("need a check"));
        assertEquals(2, entries.createCalls);
        assertTrue(entries.created.isEmpty());
    }

    @Test
    void takeBackOnReturnRunsAgainOnceAfterADeadlock() throws Exception {
        Bill bill = earnBill();
        bill.setPatient(patientWithId(2L));
        DeadlockEntries entries = new DeadlockEntries();
        entries.failures = 1;
        entries.balance = 10L;
        entries.rowByType.put(LoyaltyEntryType.EARN, rowOn(5L, 2L, LoyaltyEntryType.EARN));
        LoyaltyPointService s = ownerService(entries, bill, new MapPatients());
        Bill refund = new Bill();
        refund.setPaymentMethod(PaymentMethod.Cash);
        assertNull(s.reverseOnReturn(bill, refund, 1000.0, null, null, null));
        assertEquals(2, entries.createCalls);
        assertEquals(1, entries.created.size());
    }

    @Test
    void aLoyaltyExceptionIsNotRetried() {
        assertFalse(LoyaltyPointService.isRetryable(new LoyaltyPointException("Not enough points")));
        assertFalse(LoyaltyPointService.isRetryable(null));
    }

    @Test
    void deadlockAndLockWaitAreFoundInTheCauseChain() {
        assertTrue(LoyaltyPointService.isRetryable(deadlock()));
        assertTrue(LoyaltyPointService.isRetryable(new RuntimeException(
                new java.sql.SQLException("Lock wait timeout exceeded", "HY000", 1205))));
        assertTrue(LoyaltyPointService.isRetryable(new javax.persistence.PessimisticLockException()));
        assertTrue(LoyaltyPointService.isRetryable(new javax.persistence.LockTimeoutException()));
        assertFalse(LoyaltyPointService.isRetryable(new RuntimeException(
                new java.sql.SQLException("Duplicate", "23000", 1062))));
    }

    @Test
    void theRetryRunsOutsideAnyTransactionAndEachTryStartsItsOwn() {
        // The retrying methods suspend a caller transaction (NOT_SUPPORTED) and call the bean through
        // its business proxy, so every try is a new transaction after the bill save has committed.
        for (String name : new String[]{"earnForBills", "reverseOnCancel", "reverseEarnedOnCancel",
            "reverseRedeemedOnCancel", "reverseOnReturn", "undoRedeemWithRetry"}) {
            boolean found = false;
            for (java.lang.reflect.Method c : LoyaltyPointService.class.getDeclaredMethods()) {
                if (c.getName().equals(name)) {
                    found = true;
                    javax.ejb.TransactionAttribute ta = c.getAnnotation(javax.ejb.TransactionAttribute.class);
                    assertNotNull(ta, name);
                    assertEquals(javax.ejb.TransactionAttributeType.NOT_SUPPORTED, ta.value(), name);
                }
            }
            assertTrue(found, name);
        }
        for (String name : new String[]{"earnForBill", "takeBackOnCancel", "takeBackOnReturn", "returnRedeemed"}) {
            for (java.lang.reflect.Method c : LoyaltyPointService.class.getDeclaredMethods()) {
                if (c.getName().equals(name)) {
                    assertNull(c.getAnnotation(javax.ejb.TransactionAttribute.class), name);
                }
            }
        }
    }

    @Test
    void undoRedeemWithRetryWritesTheRefundOnceAfterADeadlock() throws Exception {
        Patient primary = patientWithId(1L);
        LoyaltyPointEntry held = new LoyaltyPointEntry();
        held.setId(7L);
        held.setPatient(primary);
        held.setPoints(-30L);
        DeadlockEntries entries = new DeadlockEntries();
        entries.failures = 1;
        entries.current = held;
        entries.holderReads.add(1L);
        LoyaltyPointService s = serviceWith(new FakePatients(primary), entries);
        s.undoRedeemWithRetry(held);
        assertEquals(2, entries.createCalls);
        assertEquals(1, entries.created.size());
        assertEquals(30L, entries.created.get(0).getPoints());
        assertSame(held, entries.created.get(0).getReversedEntry());
    }
}
