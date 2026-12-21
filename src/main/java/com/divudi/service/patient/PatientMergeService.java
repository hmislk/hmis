package com.divudi.service.patient;

import com.divudi.core.data.PatientMergeStatus;
import com.divudi.core.data.PatientMergeType;
import com.divudi.core.data.Sex;
import com.divudi.core.data.Title;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientDeposit;
import com.divudi.core.entity.PatientDepositHistory;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.PatientMergeAffectedRecord;
import com.divudi.core.entity.PatientMergeRecord;
import com.divudi.core.entity.membership.LoyaltyPointEntry;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.LoyaltyPointEntryFacade;
import com.divudi.core.facade.PatientDepositFacade;
import com.divudi.core.facade.PatientDepositHistoryFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PatientInvestigationFacade;
import com.divudi.core.facade.PatientMergeAffectedRecordFacade;
import com.divudi.core.facade.PatientMergeRecordFacade;
import com.divudi.core.facade.PersonFacade;
import com.divudi.service.PatientDepositService;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.persistence.LockModeType;

@Stateless
public class PatientMergeService {

    @EJB
    private PatientFacade patientFacade;
    @EJB
    private PersonFacade personFacade;
    @EJB
    private BillFacade billFacade;
    @EJB
    private PatientEncounterFacade patientEncounterFacade;
    @EJB
    private PatientInvestigationFacade patientInvestigationFacade;
    @EJB
    private LoyaltyPointEntryFacade loyaltyPointEntryFacade;
    @EJB
    private PatientDepositFacade patientDepositFacade;
    @EJB
    private PatientDepositHistoryFacade patientDepositHistoryFacade;
    @EJB
    private PatientDepositService patientDepositService;
    @EJB
    private PatientMergeRecordFacade patientMergeRecordFacade;
    @EJB
    private PatientMergeAffectedRecordFacade patientMergeAffectedRecordFacade;

    /** Most merge links resolveKeptPatient follows; also stops a cycle of records. */
    static final int MAX_MERGE_CHAIN = 10;

    /**
     * Returns the patient to use for a patient that may have been merged away (#26640).
     * An active patient is returned as it is (a fresh database copy). A retired patient is
     * followed through the newest ACTIVE merge record that has it as the secondary patient,
     * to the primary patient, and on while that one is retired and merged too. Follows at
     * most MAX_MERGE_CHAIN links. Reversed records are ignored. Returns null when the patient
     * is retired without an ACTIVE merge record, when the chain ends on a retired patient, or
     * when the chain is longer than the cap.
     */
    public Patient resolveKeptPatient(Patient p) {
        Patient current = freshCopy(p);
        for (int i = 0; i < MAX_MERGE_CHAIN && current != null; i++) {
            if (!current.isRetired()) {
                return current;
            }
            Map<String, Object> m = new HashMap<>();
            m.put("st", PatientMergeStatus.ACTIVE);
            m.put("id", current.getId());
            PatientMergeRecord record = patientMergeRecordFacade.findFirstByJpql(
                    "select r from PatientMergeRecord r where r.status=:st and r.secondaryPatient.id=:id order by r.mergeDate desc", m);
            if (record == null) {
                return null;
            }
            current = freshCopy(record.getPrimaryPatient());
        }
        // The patient loaded by the last link has not been checked yet.
        if (current != null && !current.isRetired()) {
            return current;
        }
        return null;
    }

    private Patient freshCopy(Patient p) {
        if (p == null || p.getId() == null) {
            return null;
        }
        return patientFacade.findWithoutCache(p.getId());
    }

    /**
     * Merges secondary into primary. Steps:
     * 1. Snapshot both patients to JSON
     * 2. Fill null primary demographics from secondary
     * 3. Collect affected IDs, bulk-re-point all 4 entity types and the loyalty point rows,
     *    and move the patient deposit balances
     * 4. Retire secondary
     * 5. Persist PatientMergeRecord with all affected rows
     */
    public PatientMergeRecord merge(Patient primary, Patient secondary,
            PatientMergeType mergeType, String reason, WebUser mergedBy) {

        Date now = new Date();

        // 0. Lock both patients (lower id first) before any read, so no row written
        // meanwhile is missed
        Patient[] lockedNow = lockBothPatients(primary, secondary);
        if (lockedNow[0] == null || lockedNow[1] == null || lockedNow[0].isRetired() || lockedNow[1].isRetired()) {
            throw new PatientMergeException("Merge cannot finish. One of the patients is already merged or retired.");
        }

        // 1. Snapshot
        PatientMergeRecord mergeRecord = new PatientMergeRecord();
        mergeRecord.setPrimaryPatient(primary);
        mergeRecord.setSecondaryPatient(secondary);
        mergeRecord.setMergeDate(now);
        mergeRecord.setMergedBy(mergedBy);
        mergeRecord.setMergeType(mergeType);
        mergeRecord.setMergeReason(reason);
        mergeRecord.setStatus(PatientMergeStatus.ACTIVE);
        mergeRecord.setPrimarySnapshotJson(snapshotPatient(primary));
        mergeRecord.setSecondarySnapshotJson(snapshotPatient(secondary));

        // 2. Fill null primary fields from secondary
        fillNullDemographics(primary, secondary);
        patientFacade.edit(primary);
        if (primary.getPerson() != null) {
            personFacade.edit(primary.getPerson());
        }

        // 3. Collect IDs then bulk-update each entity type
        List<PatientMergeAffectedRecord> affected = new ArrayList<>();
        affected.addAll(collectAndRepoint("Bill", primary, secondary));
        affected.addAll(collectAndRepointEncounters(primary, secondary));
        affected.addAll(collectAndRepointInvestigations(primary, secondary));
        affected.addAll(collectAndRepointLoyaltyEntries(primary, secondary));
        affected.addAll(moveDeposits(primary, secondary, mergedBy));

        // 4. Retire secondary
        secondary.setRetired(true);
        secondary.setRetireComments("Merged into patient #" + primary.getId() + " on " + now);
        patientFacade.edit(secondary);

        // 5. Persist
        patientMergeRecordFacade.create(mergeRecord);
        for (PatientMergeAffectedRecord ar : affected) {
            ar.setMergeRecord(mergeRecord);
            patientMergeAffectedRecordFacade.create(ar);
        }
        mergeRecord.setAffectedRecords(affected);

        return mergeRecord;
    }

    /**
     * Reverses a previously completed merge.
     */
    public void unmerge(PatientMergeRecord mergeRecord, WebUser reversedBy) {
        if (mergeRecord.getStatus() != PatientMergeStatus.ACTIVE) {
            throw new PatientMergeException("Merge #" + mergeRecord.getId() + " is already reversed.");
        }

        Patient primary = mergeRecord.getPrimaryPatient();
        Patient secondary = mergeRecord.getSecondaryPatient();

        // Lock both patients (lower id first) before any read, so the sums below are current
        Patient[] lockedPatients = lockBothPatients(primary, secondary);
        PatientMergeRecord lockedRecord = patientMergeRecordFacade.findWithLock(mergeRecord.getId());
        if (lockedRecord != null) {
            // The copy may be managed already: read the status from the database.
            patientMergeRecordFacade.refresh(lockedRecord);
        }
        if (lockedRecord == null || lockedRecord.getStatus() != PatientMergeStatus.ACTIVE) {
            throw new PatientMergeException("Merge #" + mergeRecord.getId() + " is already reversed.");
        }
        List<PatientMergeAffectedRecord> affected = loadAffectedRecords(mergeRecord);
        // Refuse before any row moves when the kept patient would go below zero points
        List<Long> linkedLoyaltyIds = checkLoyaltyUnmerge(primary, secondary, affected);
        List<DepositMove> depositMoves = checkDepositUnmerge(lockedPatients[0] != null ? lockedPatients[0] : primary, affected);
        for (PatientMergeAffectedRecord ar : affected) {
            restorePatientReference(ar);
        }
        moveLinkedLoyaltyRowsBack(primary, secondary, linkedLoyaltyIds);
        moveDepositsBack(depositMoves, primary, secondary, reversedBy);

        // Restore primary demographics from snapshot (undo any null-fill that was applied)
        restorePatientFromSnapshot(primary, mergeRecord.getPrimarySnapshotJson());
        patientFacade.edit(primary);
        if (primary.getPerson() != null) {
            personFacade.edit(primary.getPerson());
        }

        // Restore secondary demographics from snapshot
        restorePatientFromSnapshot(secondary, mergeRecord.getSecondarySnapshotJson());

        // Un-retire secondary
        secondary.setRetired(false);
        secondary.setRetireComments(null);
        patientFacade.edit(secondary);
        if (secondary.getPerson() != null) {
            personFacade.edit(secondary.getPerson());
        }

        // Mark merge reversed
        mergeRecord.setStatus(PatientMergeStatus.REVERSED);
        mergeRecord.setReversedBy(reversedBy);
        mergeRecord.setReversedAt(new Date());
        patientMergeRecordFacade.edit(mergeRecord);
    }

    // ------------------------------------------------------------------
    // Private helpers
    // ------------------------------------------------------------------

    private List<PatientMergeAffectedRecord> collectAndRepoint(
            String entityName, Patient primary, Patient secondary) {

        List<Long> ids = collectIds(entityName, secondary);
        if (!ids.isEmpty()) {
            bulkUpdate(entityName, primary, secondary);
        }
        return buildAffectedRows(entityName, ids, secondary.getId(), primary.getId());
    }

    private List<PatientMergeAffectedRecord> collectAndRepointEncounters(
            Patient primary, Patient secondary) {

        String jpql = "select pe.id from PatientEncounter pe where pe.patient = :sec and pe.retired = false";
        Map<String, Object> p = new HashMap<>();
        p.put("sec", secondary);
        List<Long> ids = patientEncounterFacade.findLongValuesByJpql(jpql, p);
        if (!ids.isEmpty()) {
            Map<String, Object> params = new HashMap<>();
            params.put("pri", primary);
            params.put("sec", secondary);
            patientEncounterFacade.updateByJpql(
                    "update PatientEncounter pe set pe.patient = :pri where pe.patient = :sec and pe.retired = false", params);
        }
        return buildAffectedRows("PatientEncounter", ids, secondary.getId(), primary.getId());
    }

    private List<PatientMergeAffectedRecord> collectAndRepointInvestigations(
            Patient primary, Patient secondary) {

        String jpql = "select pi.id from PatientInvestigation pi where pi.patient = :sec and pi.retired = false";
        Map<String, Object> p = new HashMap<>();
        p.put("sec", secondary);
        List<Long> ids = patientInvestigationFacade.findLongValuesByJpql(jpql, p);
        if (!ids.isEmpty()) {
            Map<String, Object> params = new HashMap<>();
            params.put("pri", primary);
            params.put("sec", secondary);
            patientInvestigationFacade.updateByJpql(
                    "update PatientInvestigation pi set pi.patient = :pri where pi.patient = :sec and pi.retired = false", params);
        }
        return buildAffectedRows("PatientInvestigation", ids, secondary.getId(), primary.getId());
    }

    /**
     * Moves the loyalty point rows of the merged-away patient to the kept
     * patient. LoyaltyPointEntry has no retired field, so the generic path
     * (which filters on retired = false) is not used. Both patient rows are
     * locked, lower id first, so a redeem cannot run between the read and
     * the update.
     */
    List<PatientMergeAffectedRecord> collectAndRepointLoyaltyEntries(
            Patient primary, Patient secondary) {

        Map<String, Object> p = new HashMap<>();
        p.put("sec", secondary);
        List<Long> ids = new ArrayList<>();
        try {
            for (LoyaltyPointEntry e : loyaltyPointEntryFacade.findByJpqlWithLock(
                    "select e from LoyaltyPointEntry e where e.patient = :sec", p, LockModeType.PESSIMISTIC_WRITE)) {
                ids.add(e.getId());
            }
        } catch (RuntimeException ex) {
            // A failed lookup must not read as "no points to move": abort and roll back the merge.
            throw new PatientMergeException("Merge cannot finish. The Patient Points could not be read. Try again.");
        }
        if (!ids.isEmpty()) {
            Map<String, Object> params = new HashMap<>();
            params.put("pri", primary);
            params.put("sec", secondary);
            loyaltyPointEntryFacade.updateByJpql(
                    "update LoyaltyPointEntry e set e.patient = :pri where e.patient = :sec", params);
        }
        return buildAffectedRows("LoyaltyPointEntry", ids, secondary.getId(), primary.getId());
    }

    // ------------------------------------------------------------------
    // Patient deposit (#26643)
    // ------------------------------------------------------------------

    /** One recorded move of deposit balance: back from the kept patient's row to the merged-away patient's row. */
    static class DepositMove {

        PatientDeposit keptRow;
        PatientDeposit awayRow;
        PatientDepositHistory outRow;
        PatientDepositHistory inRow;
        double amount;
    }

    private static boolean sameKey(boolean departmentSpecific, PatientDeposit a, PatientDeposit b) {
        if (!departmentSpecific) {
            return true;
        }
        Long da = a.getDepartment() == null ? null : a.getDepartment().getId();
        Long db = b.getDepartment() == null ? null : b.getDepartment().getId();
        return da == null ? db == null : da.equals(db);
    }

    private List<PatientDeposit> lockDepositRows(Long patientId) {
        Map<String, Object> p = new HashMap<>();
        p.put("pid", patientId);
        try {
            List<PatientDeposit> rows = patientDepositFacade.findByJpqlWithLock(
                    "select pd from PatientDeposit pd where pd.patient.id = :pid and pd.retired = false order by pd.id",
                    p, LockModeType.PESSIMISTIC_WRITE);
            return rows == null ? new ArrayList<>() : new ArrayList<>(rows);
        } catch (RuntimeException ex) {
            // A failed lookup must not read as "no deposit to move": abort and roll back.
            throw new PatientMergeException("Merge cannot finish. The patient deposit could not be read. Try again.");
        }
    }

    /**
     * Adds the deposit balance of the merged-away patient to the kept patient, row by row.
     * A row matches by department when "Patient Deposits are Department Specific" is on,
     * else the kept patient's first deposit row takes the balance (the row that
     * PatientDepositService.getDepositOfThePatient finds). A row with no balance is left alone.
     * Both patients are locked already. Deposit rows are locked, lower patient id first.
     * Each move is recorded as one affected record: the history row on the merged-away row.
     */
    List<PatientMergeAffectedRecord> moveDeposits(Patient primary, Patient secondary, WebUser by) {
        List<PatientDeposit> awayRows;
        List<PatientDeposit> keptRows;
        if (primary.getId() < secondary.getId()) {
            keptRows = lockDepositRows(primary.getId());
            awayRows = lockDepositRows(secondary.getId());
        } else {
            awayRows = lockDepositRows(secondary.getId());
            keptRows = lockDepositRows(primary.getId());
        }
        boolean departmentSpecific = patientDepositService.isDepartmentSpecificDeposits();
        List<PatientMergeAffectedRecord> rows = new ArrayList<>();
        for (PatientDeposit away : awayRows) {
            double amount = away.getBalance();
            if (amount == 0.0) {
                continue;
            }
            PatientDeposit kept = null;
            for (PatientDeposit k : keptRows) {
                if (sameKey(departmentSpecific, k, away)) {
                    kept = k;
                    break;
                }
            }
            if (kept == null) {
                kept = new PatientDeposit();
                kept.setPatient(primary);
                kept.setDepartment(away.getDepartment());
                kept.setInstitution(away.getInstitution());
                kept.setSite(away.getSite());
                kept.setBalance(0.0);
                kept.setCreater(by);
                kept.setCreatedAt(new Date());
                patientDepositFacade.create(kept);
                keptRows.add(kept);
            }
            String note = "Patient merge: moved from patient #" + secondary.getId() + " to patient #" + primary.getId();
            // Change both balances first, so the totals in the history rows count the money once.
            double keptBefore = kept.getBalance();
            kept.setBalance(keptBefore + amount);
            patientDepositFacade.edit(kept);
            away.setBalance(0.0);
            patientDepositFacade.edit(away);
            PatientDepositHistory in = patientDepositService.writeTransferHistory(kept, by, keptBefore, keptBefore + amount, amount);
            in.setComment(note);
            requireId(in);
            PatientDepositHistory out = patientDepositService.writeTransferHistory(away, by, amount, 0.0, 0.0 - amount);
            out.setComment(note);
            requireId(out);
            // The out row names the in row, so an unmerge finds both rows.
            out.setReferenceNumber(String.valueOf(in.getId()));
            patientDepositHistoryFacade.edit(in);
            patientDepositHistoryFacade.edit(out);
            rows.addAll(buildAffectedRows("PatientDepositHistory", java.util.Collections.singletonList(out.getId()),
                    secondary.getId(), primary.getId()));
        }
        return rows;
    }

    private static void requireId(PatientDepositHistory row) {
        if (row == null || row.getId() == null) {
            throw new PatientMergeException("Merge cannot finish. A patient deposit history row was not saved. Try again.");
        }
    }

    /**
     * The caller has locked both patients. Reads the recorded deposit moves, locks the deposit
     * rows, and checks that each row of the kept patient still holds the moved amounts.
     * Nothing is changed here.
     *
     * @throws PatientMergeException when the kept patient used some of the moved deposit
     */
    List<DepositMove> checkDepositUnmerge(Patient primary, List<PatientMergeAffectedRecord> affected) {
        List<Long> outIds = new ArrayList<>();
        for (PatientMergeAffectedRecord ar : affected) {
            if ("PatientDepositHistory".equals(ar.getEntityClass())) {
                if (ar.getEntityId() == null) {
                    throw new PatientMergeException(DEPOSIT_UNREADABLE);
                }
                outIds.add(ar.getEntityId());
            }
        }
        List<DepositMove> moves = new ArrayList<>();
        if (outIds.isEmpty()) {
            return moves;
        }
        if (primary.isRetired()) {
            throw new PatientMergeException("Unmerge cannot finish. Some patient deposit of this merge was moved by a later merge."
                    + " Unmerge the later merge first.");
        }
        List<PatientDepositHistory> outRows = readHistoryRows(outIds);
        List<Long> inIds = new ArrayList<>();
        for (PatientDepositHistory out : outRows) {
            try {
                inIds.add(Long.valueOf(out.getReferenceNumber()));
            } catch (NumberFormatException ex) {
                throw new PatientMergeException(DEPOSIT_UNREADABLE);
            }
        }
        Map<Long, PatientDepositHistory> inById = new HashMap<>();
        for (PatientDepositHistory in : readHistoryRows(inIds)) {
            inById.put(in.getId(), in);
        }
        List<Long> depositIds = new ArrayList<>();
        for (PatientDepositHistory out : outRows) {
            PatientDepositHistory in = inById.get(Long.valueOf(out.getReferenceNumber()));
            if (in == null || in.getPatientDeposit() == null || out.getPatientDeposit() == null) {
                throw new PatientMergeException(DEPOSIT_UNREADABLE);
            }
            DepositMove m = new DepositMove();
            m.outRow = out;
            m.inRow = in;
            m.amount = 0.0 - out.getTransactionValue();
            moves.add(m);
            depositIds.add(in.getPatientDeposit().getId());
            depositIds.add(out.getPatientDeposit().getId());
        }
        // Lock the deposit rows (lowest id first), then read the balances from the locked rows.
        java.util.Collections.sort(depositIds);
        Map<String, Object> pd = new HashMap<>();
        pd.put("ids", depositIds);
        Map<Long, PatientDeposit> locked = new HashMap<>();
        for (PatientDeposit d : patientDepositFacade.findByJpqlWithLock(
                "select pd from PatientDeposit pd where pd.id in :ids order by pd.id", pd, LockModeType.PESSIMISTIC_WRITE)) {
            locked.put(d.getId(), d);
        }
        Map<Long, Double> owed = new HashMap<>();
        for (DepositMove m : moves) {
            m.keptRow = locked.get(m.inRow.getPatientDeposit().getId());
            m.awayRow = locked.get(m.outRow.getPatientDeposit().getId());
            if (m.keptRow == null || m.awayRow == null) {
                throw new PatientMergeException(DEPOSIT_UNREADABLE);
            }
            owed.merge(m.keptRow.getId(), m.amount, Double::sum);
        }
        for (DepositMove m : moves) {
            if (m.keptRow.getBalance() - owed.get(m.keptRow.getId()) < 0.0 - DEPOSIT_TOLERANCE) {
                throw new PatientMergeException(DEPOSIT_UNMERGE_REFUSAL);
            }
        }
        return moves;
    }

    private static final double DEPOSIT_TOLERANCE = 0.01;

    static final String DEPOSIT_UNREADABLE = "Unmerge cannot finish. A recorded patient deposit move cannot be read.";

    /** Reads history rows by id, locked. Refuses when any row is missing or the read fails. */
    private List<PatientDepositHistory> readHistoryRows(List<Long> ids) {
        Map<String, Object> p = new HashMap<>();
        p.put("ids", ids);
        List<PatientDepositHistory> rows;
        try {
            rows = patientDepositHistoryFacade.findByJpqlWithLock(
                    "select h from PatientDepositHistory h where h.id in :ids order by h.id", p, LockModeType.PESSIMISTIC_READ);
        } catch (RuntimeException ex) {
            throw new PatientMergeException(DEPOSIT_UNREADABLE);
        }
        if (rows == null || rows.size() != new HashSet<>(ids).size()) {
            throw new PatientMergeException(DEPOSIT_UNREADABLE);
        }
        return rows;
    }

    static final String DEPOSIT_UNMERGE_REFUSAL = "Unmerge cannot finish. The kept patient has already used some of the moved patient deposit."
            + " Add the deposit back, then unmerge again.";

    /** Moves the recorded amounts back to the merged-away patient's rows. Call after checkDepositUnmerge. */
    void moveDepositsBack(List<DepositMove> moves, Patient primary, Patient secondary, WebUser by) {
        String note = "Patient unmerge: moved from patient #" + primary.getId() + " back to patient #" + secondary.getId();
        // Change every balance first, so the totals in the history rows count the money once.
        double[] keptBefore = new double[moves.size()];
        double[] awayBefore = new double[moves.size()];
        for (int i = 0; i < moves.size(); i++) {
            DepositMove m = moves.get(i);
            keptBefore[i] = m.keptRow.getBalance();
            awayBefore[i] = m.awayRow.getBalance();
            m.keptRow.setBalance(keptBefore[i] - m.amount);
            patientDepositFacade.edit(m.keptRow);
            m.awayRow.setBalance(awayBefore[i] + m.amount);
            patientDepositFacade.edit(m.awayRow);
        }
        for (int i = 0; i < moves.size(); i++) {
            DepositMove m = moves.get(i);
            PatientDepositHistory out = patientDepositService.writeTransferHistory(m.keptRow, by, keptBefore[i], keptBefore[i] - m.amount, 0.0 - m.amount);
            PatientDepositHistory in = patientDepositService.writeTransferHistory(m.awayRow, by, awayBefore[i], awayBefore[i] + m.amount, m.amount);
            out.setComment(note);
            in.setComment(note);
            patientDepositHistoryFacade.edit(out);
            patientDepositHistoryFacade.edit(in);
        }
    }

    /** Locks both patients, lower id first; returns them in the order (a, b) as read under the lock. */
    Patient[] lockBothPatients(Patient a, Patient b) {
        if (a.getId() == null || b.getId() == null) {
            return new Patient[]{a, b};
        }
        Patient low = patientFacade.findWithLock(Math.min(a.getId(), b.getId()));
        Patient high = patientFacade.findWithLock(Math.max(a.getId(), b.getId()));
        // Read the state (retired flag) from the database, not from a managed copy
        if (low != null) {
            patientFacade.refresh(low);
        }
        if (high != null) {
            patientFacade.refresh(high);
        }
        return a.getId() <= b.getId() ? new Patient[]{low, high} : new Patient[]{high, low};
    }

    /**
     * Refusal message when moving the points back would leave the kept patient
     * with less than zero points; null when it is fine.
     */
    public static String unmergeLoyaltyRefusal(long keptBalance, long movedPoints) {
        if (keptBalance - movedPoints < 0) {
            return "Unmerge cannot finish. The kept patient has already used some of the moved Patient Points."
                    + " Add the points back with a manual correction, then unmerge again.";
        }
        return null;
    }

    /**
     * Refusal message when moving the points back would leave either patient with less than
     * zero points; null when it is fine.
     */
    public static String unmergeLoyaltyRefusal(long keptBalance, long secondaryBalance, long movedPoints) {
        String kept = unmergeLoyaltyRefusal(keptBalance, movedPoints);
        if (kept != null) {
            return kept;
        }
        if (secondaryBalance + movedPoints < 0) {
            return "Unmerge cannot finish. The merged-away patient would have less than zero Patient Points,"
                    + " because a bill of that patient was cancelled or returned after the merge."
                    + " The patients stay merged.";
        }
        return null;
    }

    /** Most rounds when the rows that reverse a row are followed (a reversal of a reversal). */
    private static final int MAX_LINK_HOPS = 5;

    /**
     * Ids of the rows on the kept patient that reverse a recorded row, directly or through
     * other such rows (bounded). Such a row was written after the merge, on the kept
     * patient, for a bill of the merged-away patient: an earn cancel, an earn return, or a
     * redeem cancel or return. They move back with the rows they reverse. Locking read.
     * The points of the rows are added to the first element of the sum array.
     */
    private List<Long> linkedRowsOnKept(Patient primary, List<Long> recordedIds, long[] sum) {
        List<Long> linked = new ArrayList<>();
        Set<Long> seen = new HashSet<>(recordedIds);
        List<Long> frontier = new ArrayList<>(recordedIds);
        for (int hop = 0; hop < MAX_LINK_HOPS && !frontier.isEmpty(); hop++) {
            Map<String, Object> p = new HashMap<>();
            p.put("kept", primary);
            p.put("lids", frontier);
            List<Long> next = new ArrayList<>();
            List<LoyaltyPointEntry> rows = loyaltyPointEntryFacade.findByJpqlWithLock(
                    "select e from LoyaltyPointEntry e where e.patient = :kept and e.reversedEntry.id in :lids",
                    p, LockModeType.PESSIMISTIC_READ);
            if (rows != null) {
                for (LoyaltyPointEntry e : rows) {
                    if (e.getId() != null && seen.add(e.getId())) {
                        linked.add(e.getId());
                        next.add(e.getId());
                        sum[0] += e.getPoints();
                    }
                }
            }
            frontier = next;
        }
        return linked;
    }

    /** Moves the rows that reverse a recorded row back with it; guarded by the current patient. */
    void moveLinkedLoyaltyRowsBack(Patient primary, Patient secondary, List<Long> linkedIds) {
        if (linkedIds == null || linkedIds.isEmpty()) {
            return;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("old", secondary);
        params.put("current", primary);
        params.put("ids", linkedIds);
        loyaltyPointEntryFacade.updateByJpql(
                "update LoyaltyPointEntry e set e.patient = :old where e.id in :ids and e.patient = :current", params);
    }

    /**
     * The caller has locked both patients (lockBothPatients). Checks that the kept patient
     * keeps a balance of zero or more after the recorded points rows, and the rows that
     * reverse them, move back. Nothing is changed here.
     *
     * @return ids of the rows on the kept patient that reverse a recorded row (they move back too)
     * @throws PatientMergeException when the check fails
     */
    List<Long> checkLoyaltyUnmerge(Patient primary, Patient secondary, List<PatientMergeAffectedRecord> affected) {
        List<Long> ids = new ArrayList<>();
        for (PatientMergeAffectedRecord ar : affected) {
            if ("LoyaltyPointEntry".equals(ar.getEntityClass()) && ar.getEntityId() != null) {
                ids.add(ar.getEntityId());
            }
        }
        if (ids.isEmpty()) {
            return new ArrayList<>();
        }
        // Locking reads: they see rows committed before the patient locks were taken.
        Map<String, Object> recorded = new HashMap<>();
        recorded.put("ids", ids);
        long[] moved = new long[1];
        long awayCount = 0L;
        for (LoyaltyPointEntry e : loyaltyPointEntryFacade.findByJpqlWithLock(
                "select e from LoyaltyPointEntry e where e.id in :ids", recorded, LockModeType.PESSIMISTIC_READ)) {
            if (e.getPatient() != null && primary.getId().equals(e.getPatient().getId())) {
                moved[0] += e.getPoints();
            } else {
                awayCount++;
            }
        }
        if (awayCount > 0) {
            throw new PatientMergeException("Unmerge cannot finish. Some Patient Points of this merge were moved by a later merge."
                    + " Unmerge the later merge first.");
        }
        List<Long> linked = linkedRowsOnKept(primary, ids, moved);
        Map<String, Object> bal = new HashMap<>();
        bal.put("pri", primary);
        long keptBalance = 0L;
        for (LoyaltyPointEntry e : loyaltyPointEntryFacade.findByJpqlWithLock(
                "select e from LoyaltyPointEntry e where e.patient = :pri", bal, LockModeType.PESSIMISTIC_READ)) {
            keptBalance += e.getPoints();
        }
        Map<String, Object> secBal = new HashMap<>();
        secBal.put("sec", secondary);
        long secondaryBalance = 0L;
        for (LoyaltyPointEntry e : loyaltyPointEntryFacade.findByJpqlWithLock(
                "select e from LoyaltyPointEntry e where e.patient = :sec", secBal, LockModeType.PESSIMISTIC_READ)) {
            secondaryBalance += e.getPoints();
        }
        String refusal = unmergeLoyaltyRefusal(keptBalance, secondaryBalance, moved[0]);
        if (refusal != null) {
            throw new PatientMergeException(refusal);
        }
        return linked;
    }

    private List<Long> collectIds(String entityName, Patient secondary) {
        String jpql = "select e.id from " + entityName + " e where e.patient = :sec and e.retired = false";
        Map<String, Object> p = new HashMap<>();
        p.put("sec", secondary);
        switch (entityName) {
            case "Bill":
                return billFacade.findLongValuesByJpql(jpql, p);
            default:
                return new ArrayList<>();
        }
    }

    private void bulkUpdate(String entityName, Patient primary, Patient secondary) {
        Map<String, Object> params = new HashMap<>();
        params.put("pri", primary);
        params.put("sec", secondary);
        String jpql = "update " + entityName + " e set e.patient = :pri where e.patient = :sec and e.retired = false";
        switch (entityName) {
            case "Bill":
                billFacade.updateByJpql(jpql, params);
                break;
        }
    }

    private List<PatientMergeAffectedRecord> buildAffectedRows(
            String entityClass, List<Long> ids, Long oldId, Long newId) {
        List<PatientMergeAffectedRecord> rows = new ArrayList<>();
        for (Long id : ids) {
            PatientMergeAffectedRecord ar = new PatientMergeAffectedRecord();
            ar.setEntityClass(entityClass);
            ar.setEntityId(id);
            ar.setOldPatientId(oldId);
            ar.setNewPatientId(newId);
            rows.add(ar);
        }
        return rows;
    }

    void restorePatientReference(PatientMergeAffectedRecord ar) {
        Patient old = patientFacade.find(ar.getOldPatientId());
        Patient current = patientFacade.find(ar.getNewPatientId());
        if (old == null || current == null) {
            return;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("old", old);
        params.put("current", current);
        params.put("id", ar.getEntityId());
        // Guard by current patient to avoid overwriting a later reassignment
        String jpql = "update " + ar.getEntityClass() + " e set e.patient = :old where e.id = :id and e.patient = :current";
        switch (ar.getEntityClass()) {
            case "Bill":
                billFacade.updateByJpql(jpql, params);
                break;
            case "PatientEncounter":
                patientEncounterFacade.updateByJpql(jpql, params);
                break;
            case "PatientInvestigation":
                patientInvestigationFacade.updateByJpql(jpql, params);
                break;
            case "LoyaltyPointEntry":
                loyaltyPointEntryFacade.updateByJpql(jpql, params);
                break;
        }
    }

    private List<PatientMergeAffectedRecord> loadAffectedRecords(PatientMergeRecord mergeRecord) {
        String jpql = "select ar from PatientMergeAffectedRecord ar where ar.mergeRecord = :mr";
        Map<String, Object> p = new HashMap<>();
        p.put("mr", mergeRecord);
        return patientMergeAffectedRecordFacade.findByJpql(jpql, p);
    }

    private void fillNullDemographics(Patient primary, Patient secondary) {
        if (primary.getPerson() == null || secondary.getPerson() == null) {
            return;
        }
        Person pri = primary.getPerson();
        Person sec = secondary.getPerson();

        if (pri.getName() == null) pri.setName(sec.getName());
        if (pri.getNic() == null || pri.getNic().isEmpty()) pri.setNic(sec.getNic());
        if (pri.getPhone() == null || pri.getPhone().isEmpty()) pri.setPhone(sec.getPhone());
        if (pri.getMobile() == null || pri.getMobile().isEmpty()) pri.setMobile(sec.getMobile());
        if (pri.getEmail() == null || pri.getEmail().isEmpty()) pri.setEmail(sec.getEmail());
        if (pri.getAddress() == null || pri.getAddress().isEmpty()) pri.setAddress(sec.getAddress());
        if (pri.getDob() == null) pri.setDob(sec.getDob());
        if (pri.getSex() == null) pri.setSex(sec.getSex());
        if (pri.getTitle() == null) pri.setTitle(sec.getTitle());
        if (primary.getPhn() == null || primary.getPhn().isEmpty()) primary.setPhn(secondary.getPhn());
        if (primary.getCode() == null || primary.getCode().isEmpty()) primary.setCode(secondary.getCode());
    }

    private String snapshotPatient(Patient patient) {
        try {
            java.util.LinkedHashMap<String, Object> snap = new java.util.LinkedHashMap<>();
            snap.put("id", patient.getId());
            snap.put("phn", patient.getPhn());
            snap.put("code", patient.getCode());
            snap.put("retired", patient.isRetired());
            snap.put("retireComments", patient.getRetireComments());
            if (patient.getPerson() != null) {
                Person p = patient.getPerson();
                java.util.LinkedHashMap<String, Object> personSnap = new java.util.LinkedHashMap<>();
                personSnap.put("id", p.getId());
                personSnap.put("name", p.getName());
                personSnap.put("nic", p.getNic());
                personSnap.put("phone", p.getPhone());
                personSnap.put("mobile", p.getMobile());
                personSnap.put("email", p.getEmail());
                personSnap.put("address", p.getAddress());
                personSnap.put("dob", p.getDob() != null ? p.getDob().getTime() : null);
                personSnap.put("sex", p.getSex() != null ? p.getSex().name() : null);
                personSnap.put("title", p.getTitle() != null ? p.getTitle().name() : null);
                snap.put("person", personSnap);
            }
            return new com.google.gson.Gson().toJson(snap);
        } catch (Exception e) {
            return "{}";
        }
    }

    private String snapString(com.google.gson.JsonObject obj, String key) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsString() : null;
    }

    private void restorePatientFromSnapshot(Patient patient, String json) {
        if (json == null || json.isEmpty()) {
            return;
        }
        try {
            com.google.gson.JsonObject root = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
            if (!root.has("id")) {
                return; // not a real snapshot (e.g. "{}" written after a snapshot failure)
            }
            patient.setPhn(snapString(root, "phn"));
            patient.setCode(snapString(root, "code"));
            if (root.has("person") && !root.get("person").isJsonNull()) {
                com.google.gson.JsonObject ps = root.getAsJsonObject("person");
                Person p = patient.getPerson();
                if (p != null) {
                    // The snapshot omits null values, so a missing key means the field was blank
                    // before the merge; set it back to blank so a merge-time fill is undone.
                    p.setName(snapString(ps, "name"));
                    p.setNic(snapString(ps, "nic"));
                    p.setPhone(snapString(ps, "phone"));
                    p.setMobile(snapString(ps, "mobile"));
                    p.setEmail(snapString(ps, "email"));
                    p.setAddress(snapString(ps, "address"));
                    p.setDob(ps.has("dob") && !ps.get("dob").isJsonNull() ? new Date(ps.get("dob").getAsLong()) : null);
                    String sex = snapString(ps, "sex");
                    p.setSex(sex == null ? null : Sex.valueOf(sex));
                    String title = snapString(ps, "title");
                    p.setTitle(title == null ? null : Title.valueOf(title));
                }
            }
        } catch (Exception e) {
            // snapshot parse failure — leave patient as-is
        }
    }
}
