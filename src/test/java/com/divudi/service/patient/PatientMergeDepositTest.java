package com.divudi.service.patient;

import com.divudi.core.entity.Department;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientDeposit;
import com.divudi.core.entity.PatientDepositHistory;
import com.divudi.core.entity.PatientMergeAffectedRecord;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.PatientDepositFacade;
import com.divudi.core.facade.PatientDepositHistoryFacade;
import com.divudi.service.PatientDepositService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A merge adds the deposit balance of the merged-away patient to the kept patient;
 * an unmerge splits it back (#26643).
 */
public class PatientMergeDepositTest {

    private final List<PatientDeposit> deposits = new ArrayList<>();
    private final List<PatientDepositHistory> history = new ArrayList<>();
    private final List<String> writes = new ArrayList<>();
    private boolean departmentSpecific = true;
    private boolean noIdOnFlush;
    private boolean failHistoryRead;
    private long nextId = 100L;
    private Patient primary;
    private Patient secondary;
    private PatientMergeService service;
    private final WebUser user = new WebUser();

    @BeforeEach
    void setUp() throws Exception {
        primary = patient(1L);
        secondary = patient(2L);
        service = new PatientMergeService();
        inject("patientDepositFacade", new PatientDepositFacade() {
            @Override
            public List<PatientDeposit> findByJpqlWithLock(String jpql, Map<String, Object> m, LockModeType mode) {
                List<PatientDeposit> out = new ArrayList<>();
                for (PatientDeposit d : deposits) {
                    if (m.containsKey("pid")) {
                        if (!d.isRetired() && d.getPatient().getId().equals(m.get("pid"))) {
                            out.add(d);
                        }
                    } else if (((List<?>) m.get("ids")).contains(d.getId())) {
                        out.add(d);
                    }
                }
                return out;
            }

            @Override
            public void create(PatientDeposit d) {
                d.setId(nextId++);
                deposits.add(d);
                writes.add("create");
            }

            @Override
            public void edit(PatientDeposit d) {
                writes.add("edit");
            }
        });
        PatientDepositHistoryFacade historyFacade = new PatientDepositHistoryFacade() {
            @Override
            public List<PatientDepositHistory> findByJpqlWithLock(String jpql, Map<String, Object> m, LockModeType mode) {
                if (failHistoryRead) {
                    throw new IllegalStateException("query failed");
                }
                List<PatientDepositHistory> out = new ArrayList<>();
                for (PatientDepositHistory h : history) {
                    if (((List<?>) m.get("ids")).contains(h.getId())) {
                        out.add(h);
                    }
                }
                return out;
            }

            // A plain create() does not give an id (IDENTITY ids come at flush).
            @Override
            public void create(PatientDepositHistory h) {
                history.add(h);
                writes.add("history-unflushed");
            }

            @Override
            public void createAndFlush(PatientDepositHistory h) {
                if (!noIdOnFlush) {
                    h.setId(nextId++);
                }
                history.add(h);
                writes.add("history");
            }

            @Override
            public void edit(PatientDepositHistory h) {
            }
        };
        inject("patientDepositHistoryFacade", historyFacade);
        PatientDepositService depositService = new PatientDepositService() {
            @Override
            public boolean isDepartmentSpecificDeposits() {
                return departmentSpecific;
            }

            @Override
            public PatientDepositHistory buildTransferHistory(PatientDeposit pd, WebUser by,
                    double before, double after, double value) {
                PatientDepositHistory h = new PatientDepositHistory();
                h.setPatientDeposit(pd);
                h.setBalanceBeforeTransaction(before);
                h.setBalanceAfterTransaction(after);
                h.setTransactionValue(value);
                h.setBill(null);
                return h;
            }
        };
        Field hf = PatientDepositService.class.getDeclaredField("patientDepositHistoryFacade");
        hf.setAccessible(true);
        hf.set(depositService, historyFacade);
        inject("patientDepositService", depositService);
    }

    private void inject(String field, Object value) throws Exception {
        Field f = PatientMergeService.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(service, value);
    }

    private static Patient patient(long id) {
        Patient p = new Patient();
        p.setId(id);
        return p;
    }

    private static Department dept(long id) {
        Department d = new Department();
        d.setId(id);
        return d;
    }

    private PatientDeposit deposit(Patient p, long dep, double balance) {
        PatientDeposit d = new PatientDeposit();
        d.setId(nextId++);
        d.setPatient(p);
        d.setDepartment(dept(dep));
        d.setBalance(balance);
        deposits.add(d);
        return d;
    }

    @Test
    public void mergeAddsTheBalanceToTheKeptPatientRowOfTheSameDepartment() {
        PatientDeposit kept = deposit(primary, 10L, 300.0);
        PatientDeposit away = deposit(secondary, 10L, 500.0);

        List<PatientMergeAffectedRecord> rows = service.moveDeposits(primary, secondary, user);

        assertEquals(800.0, kept.getBalance(), 0.001);
        assertEquals(0.0, away.getBalance(), 0.001);
        assertEquals(2, history.size());
        PatientDepositHistory in = history.get(0);
        PatientDepositHistory out = history.get(1);
        assertSame(kept, in.getPatientDeposit());
        assertEquals(300.0, in.getBalanceBeforeTransaction(), 0.001);
        assertEquals(800.0, in.getBalanceAfterTransaction(), 0.001);
        assertEquals(500.0, in.getTransactionValue(), 0.001);
        assertNull(in.getBill());
        assertSame(away, out.getPatientDeposit());
        assertEquals(500.0, out.getBalanceBeforeTransaction(), 0.001);
        assertEquals(0.0, out.getBalanceAfterTransaction(), 0.001);
        assertEquals(-500.0, out.getTransactionValue(), 0.001);
        assertEquals(1, rows.size());
        assertEquals("PatientDepositHistory", rows.get(0).getEntityClass());
        assertEquals(out.getId(), rows.get(0).getEntityId());
        assertEquals(Long.valueOf(2L), rows.get(0).getOldPatientId());
        assertEquals(Long.valueOf(1L), rows.get(0).getNewPatientId());
        assertEquals(String.valueOf(in.getId()), out.getReferenceNumber());
    }

    @Test
    public void mergeCreatesAKeptPatientRowWhenThereIsNone() {
        PatientDeposit away = deposit(secondary, 10L, 250.0);

        service.moveDeposits(primary, secondary, user);

        assertEquals(2, deposits.size());
        PatientDeposit created = deposits.get(1);
        assertSame(primary, created.getPatient());
        assertEquals(Long.valueOf(10L), created.getDepartment().getId());
        assertEquals(250.0, created.getBalance(), 0.001);
        assertEquals(0.0, away.getBalance(), 0.001);
        assertTrue(writes.contains("create"));
    }

    @Test
    public void mergeKeepsDifferentDepartmentsApartWhenDepositsAreDepartmentSpecific() {
        PatientDeposit keptOther = deposit(primary, 11L, 40.0);
        deposit(secondary, 10L, 250.0);

        service.moveDeposits(primary, secondary, user);

        assertEquals(40.0, keptOther.getBalance(), 0.001);
        assertEquals(2, deposits.size() - 1);
        assertEquals(250.0, deposits.get(2).getBalance(), 0.001);
    }

    @Test
    public void mergeUsesTheFirstKeptRowWhenDepositsAreNotDepartmentSpecific() {
        departmentSpecific = false;
        PatientDeposit kept = deposit(primary, 11L, 40.0);
        deposit(secondary, 10L, 250.0);

        service.moveDeposits(primary, secondary, user);

        assertEquals(290.0, kept.getBalance(), 0.001);
        assertEquals(2, deposits.size());
    }

    @Test
    public void mergeLeavesAZeroBalanceRowAlone() {
        PatientDeposit kept = deposit(primary, 10L, 300.0);
        PatientDeposit away = deposit(secondary, 10L, 0.0);

        List<PatientMergeAffectedRecord> rows = service.moveDeposits(primary, secondary, user);

        assertEquals(300.0, kept.getBalance(), 0.001);
        assertEquals(0.0, away.getBalance(), 0.001);
        assertTrue(history.isEmpty());
        assertTrue(rows.isEmpty());
        assertTrue(writes.isEmpty());
    }

    @Test
    public void unmergeMovesTheRecordedAmountBack() {
        PatientDeposit kept = deposit(primary, 10L, 300.0);
        PatientDeposit away = deposit(secondary, 10L, 500.0);
        List<PatientMergeAffectedRecord> rows = service.moveDeposits(primary, secondary, user);
        int before = history.size();
        writes.clear();

        List<PatientMergeService.DepositMove> moves = service.checkDepositUnmerge(primary, rows);
        service.moveDepositsBack(moves, primary, secondary, user);

        assertEquals(300.0, kept.getBalance(), 0.001);
        assertEquals(500.0, away.getBalance(), 0.001);
        assertEquals(java.util.Arrays.asList("edit", "edit", "history", "history"), writes);
        assertEquals(before + 2, history.size());
        PatientDepositHistory keptRow = history.get(before);
        PatientDepositHistory awayRow = history.get(before + 1);
        assertSame(kept, keptRow.getPatientDeposit());
        assertEquals(800.0, keptRow.getBalanceBeforeTransaction(), 0.001);
        assertEquals(300.0, keptRow.getBalanceAfterTransaction(), 0.001);
        assertEquals(-500.0, keptRow.getTransactionValue(), 0.001);
        assertSame(away, awayRow.getPatientDeposit());
        assertEquals(0.0, awayRow.getBalanceBeforeTransaction(), 0.001);
        assertEquals(500.0, awayRow.getBalanceAfterTransaction(), 0.001);
    }

    @Test
    public void unmergeKeepsWhatTheKeptPatientAddedAfterTheMerge() {
        PatientDeposit kept = deposit(primary, 10L, 300.0);
        deposit(secondary, 10L, 500.0);
        List<PatientMergeAffectedRecord> rows = service.moveDeposits(primary, secondary, user);
        kept.setBalance(kept.getBalance() + 100.0);

        service.moveDepositsBack(service.checkDepositUnmerge(primary, rows), primary, secondary, user);

        assertEquals(400.0, kept.getBalance(), 0.001);
    }

    @Test
    public void unmergeIsRefusedWhenTheKeptBalanceIsLowerThanTheMovedAmountAndWritesNothing() {
        PatientDeposit kept = deposit(primary, 10L, 300.0);
        PatientDeposit away = deposit(secondary, 10L, 500.0);
        List<PatientMergeAffectedRecord> rows = service.moveDeposits(primary, secondary, user);
        kept.setBalance(200.0);
        int before = history.size();
        writes.clear();

        PatientMergeException ex = assertThrows(PatientMergeException.class,
                () -> service.checkDepositUnmerge(primary, rows));

        assertEquals("Unmerge cannot finish. The kept patient has already used some of the moved patient deposit."
                + " Add the deposit back, then unmerge again.", ex.getMessage());
        assertTrue(writes.isEmpty());
        assertEquals(before, history.size());
        assertEquals(200.0, kept.getBalance(), 0.001);
        assertEquals(0.0, away.getBalance(), 0.001);
    }

    @Test
    public void unmergeWithNoRecordedDepositMoveDoesNothing() {
        assertTrue(service.checkDepositUnmerge(primary, new ArrayList<>()).isEmpty());
        assertTrue(writes.isEmpty());
    }

    @Test
    public void mergeChangesBothBalancesBeforeItWritesTheHistoryRows() {
        deposit(primary, 10L, 300.0);
        deposit(secondary, 10L, 500.0);

        service.moveDeposits(primary, secondary, user);

        assertEquals(java.util.Arrays.asList("edit", "edit", "history", "history"), writes.subList(0, 4));
        assertFalse(writes.contains("history-unflushed"));
    }

    @Test
    public void mergeFailsWhenAHistoryRowHasNoIdAfterTheFlush() {
        deposit(primary, 10L, 300.0);
        deposit(secondary, 10L, 500.0);
        noIdOnFlush = true;

        assertThrows(PatientMergeException.class, () -> service.moveDeposits(primary, secondary, user));
    }

    @Test
    public void unmergeIsRefusedWhenARecordedRowIsMissing() {
        deposit(primary, 10L, 300.0);
        PatientDeposit away = deposit(secondary, 10L, 500.0);
        List<PatientMergeAffectedRecord> rows = service.moveDeposits(primary, secondary, user);
        history.removeIf(h -> h.getId().equals(rows.get(0).getEntityId()));

        PatientMergeException ex = assertThrows(PatientMergeException.class,
                () -> service.checkDepositUnmerge(primary, rows));
        assertTrue(ex.getMessage().startsWith("Unmerge cannot finish."));
        assertEquals(0.0, away.getBalance(), 0.001);
    }

    @Test
    public void unmergeIsRefusedWhenTheRecordedRowHasNoId() {
        PatientMergeAffectedRecord ar = new PatientMergeAffectedRecord();
        ar.setEntityClass("PatientDepositHistory");
        ar.setEntityId(null);
        List<PatientMergeAffectedRecord> rows = new ArrayList<>();
        rows.add(ar);
        assertThrows(PatientMergeException.class, () -> service.checkDepositUnmerge(primary, rows));
    }

    @Test
    public void unmergeIsRefusedWhenTheHistoryReadFails() {
        deposit(primary, 10L, 300.0);
        deposit(secondary, 10L, 500.0);
        List<PatientMergeAffectedRecord> rows = service.moveDeposits(primary, secondary, user);
        failHistoryRead = true;
        assertThrows(PatientMergeException.class, () -> service.checkDepositUnmerge(primary, rows));
    }

    @Test
    public void unmergeIsRefusedWhenALaterMergeMovedTheKeptPatientAway() {
        deposit(primary, 10L, 300.0);
        deposit(secondary, 10L, 500.0);
        List<PatientMergeAffectedRecord> rows = service.moveDeposits(primary, secondary, user);
        primary.setRetired(true);

        PatientMergeException ex = assertThrows(PatientMergeException.class,
                () -> service.checkDepositUnmerge(primary, rows));
        assertEquals("Unmerge cannot finish. Some patient deposit of this merge was moved by a later merge."
                + " Unmerge the later merge first.", ex.getMessage());
    }
}
