package com.divudi.service.archival;

import com.divudi.core.data.dto.ArchiveResult;
import com.divudi.service.archival.ItemBatchArchivalBatchTx.ArchivalSchema;
import com.divudi.service.archival.ItemBatchArchivalBatchTx.BatchArchiveOutcome;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import javax.ejb.EJBException;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceException;
import javax.persistence.Query;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * #27323: the archived stock history blocks a batch, blocked batches do not use
 * up the batch limit, and a lock timeout wrapped by the container is retried.
 */
class ItemBatchArchivalCandidateTest {

    private static final List<String> REFERENCE_TABLES = Arrays.asList(
            "STOCKHISTORY", "STOCKHISTORYARCHIVE", "PRICE", "MEDICATIONADMINISTRATIONRECORD");

    /**
     * In-memory stand-in for the database. A query only leaves out the blocked
     * ids of a reference table when its SQL reads that table.
     */
    private static final class FakeDb {

        final Set<Long> batches = new TreeSet<>();
        final Map<String, Set<Long>> references = new LinkedHashMap<>();
        final List<String> sql = new ArrayList<>();
        final List<List<Object>> inserted = new ArrayList<>();
        boolean hasArchivedHistory = true;
        /** True: references appear only after the candidate query has run. */
        boolean referencedLate = false;

        FakeDb(Long... ids) {
            batches.addAll(Arrays.asList(ids));
        }

        FakeDb reference(String table, Long... ids) {
            references.put(table, new TreeSet<>(Arrays.asList(ids)));
            return this;
        }

        private boolean blocked(String statement, Object id) {
            return REFERENCE_TABLES.stream().anyMatch(t
                    -> statement.contains("FROM " + t + " ")
                    && references.getOrDefault(t, Collections.emptySet()).contains(id));
        }

        private List<Long> allowed(String statement) {
            return batches.stream()
                    .filter(id -> referencedLate || !blocked(statement, id))
                    .collect(Collectors.toList());
        }

        List<?> select(String statement, List<Object> params, Map<String, Object> named, int max) {
            if (statement.contains("INFORMATION_SCHEMA.TABLES t")) {
                String table = (String) params.get(0);
                if (table.equals("STOCKHISTORYARCHIVE") && !hasArchivedHistory) {
                    return Collections.emptyList();
                }
                return Collections.singletonList(table);
            }
            if (statement.contains("INFORMATION_SCHEMA.TABLES")) {
                return Collections.singletonList(params.get(0));
            }
            if (statement.contains("INFORMATION_SCHEMA.COLUMNS")) {
                return Collections.singletonList("ID");
            }
            if (statement.startsWith("SELECT COUNT(e)")) {
                return Collections.singletonList((long) batches.size());
            }
            if (statement.startsWith("SELECT (SELECT COUNT(*) FROM ITEMBATCH ")) {
                return Collections.singletonList(
                        new Object[]{(long) allowed(statement).size(), (long) batches.size()});
            }
            if (statement.startsWith("SELECT COUNT(*) FROM ITEMBATCH ")) {
                return Collections.singletonList((long) allowed(statement).size());
            }
            if (statement.startsWith("SELECT ID FROM ITEMBATCH WHERE DATEOFEXPIRE")
                    || statement.startsWith("SELECT e.id FROM ItemBatch e")) {
                long afterId = ((Number) (named.containsKey("afterId")
                        ? named.get("afterId") : params.get(1))).longValue();
                return allowed(statement).stream()
                        .filter(id -> id > afterId)
                        .limit(max)
                        .collect(Collectors.toList());
            }
            for (String table : REFERENCE_TABLES) {
                if (statement.startsWith("SELECT DISTINCT ITEMBATCH_ID FROM " + table + " ")) {
                    return params.stream()
                            .filter(id -> references.getOrDefault(table, Collections.emptySet()).contains(id))
                            .collect(Collectors.toList());
                }
            }
            return Collections.emptyList();
        }

        int update(String statement, List<Object> params) {
            if (statement.startsWith("INSERT INTO ITEMBATCHARCHIVE")) {
                inserted.add(new ArrayList<>(params));
            }
            if (statement.startsWith("DELETE FROM ITEMBATCH ")) {
                batches.removeAll(params);
            }
            return params.size();
        }

        List<Object> allInserted() {
            return inserted.stream().flatMap(List::stream).collect(Collectors.toList());
        }

        EntityManager entityManager() {
            return (EntityManager) Proxy.newProxyInstance(
                    EntityManager.class.getClassLoader(),
                    new Class<?>[]{EntityManager.class},
                    (proxy, method, args) -> {
                        if (!method.getName().startsWith("create")) {
                            return null;
                        }
                        String statement = (String) args[0];
                        sql.add(statement);
                        List<Object> params = new ArrayList<>();
                        Map<String, Object> named = new LinkedHashMap<>();
                        int[] max = {Integer.MAX_VALUE};
                        return Proxy.newProxyInstance(
                                Query.class.getClassLoader(),
                                new Class<?>[]{Query.class},
                                (qProxy, qMethod, qArgs) -> {
                                    switch (qMethod.getName()) {
                                        case "setParameter":
                                            if (qArgs[0] instanceof Integer) {
                                                int index = (Integer) qArgs[0];
                                                while (params.size() < index) {
                                                    params.add(null);
                                                }
                                                params.set(index - 1, qArgs[1]);
                                            } else {
                                                named.put((String) qArgs[0], qArgs[1]);
                                            }
                                            return qProxy;
                                        case "setMaxResults":
                                            max[0] = (Integer) qArgs[0];
                                            return qProxy;
                                        case "getResultList":
                                            return select(statement, params, named, max[0]);
                                        case "getSingleResult":
                                            return select(statement, params, named, max[0]).get(0);
                                        case "executeUpdate":
                                            return update(statement, params);
                                        default:
                                            return null;
                                    }
                                });
                    });
        }
    }

    private static void inject(Class<?> owner, Object target, String field, Object value) throws Exception {
        Field f = owner.getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static ItemBatchArchivalService service(FakeDb db, ItemBatchArchivalBatchTx tx) throws Exception {
        ItemBatchArchivalService service = new ItemBatchArchivalService();
        inject(ItemBatchArchivalService.class, service, "em", db.entityManager());
        inject(ItemBatchArchivalService.class, service, "itemBatchBatchTx", tx);
        return service;
    }

    private static ItemBatchArchivalService service(FakeDb db) throws Exception {
        ItemBatchArchivalBatchTx tx = new ItemBatchArchivalBatchTx();
        inject(ItemBatchArchivalBatchTx.class, tx, "em", db.entityManager());
        return service(db, tx);
    }

    private static void assertContains(String text, String part) {
        assertTrue(text.contains(part), "Expected '" + part + "' in: " + text);
    }

    @Test
    @DisplayName("A batch in the archived stock history is not archived and is counted (#27323)")
    void batchInArchivedHistoryIsSkippedAndCounted() throws Exception {
        FakeDb db = new FakeDb(1L, 2L).reference("STOCKHISTORYARCHIVE", 2L);

        ArchiveResult result = service(db).archive(new Date(), 10, 5, false);

        assertEquals(Collections.singletonList(1L), db.allInserted());
        assertEquals(1L, result.getArchivedCount());
        assertEquals(1L, result.getCandidateCount());
        assertContains(result.getMessage(), "skipped 1 batch(es)");
        assertContains(result.getMessage(), "archived stock history");
    }

    @Test
    @DisplayName("A batch that gets an archived history row after the candidate query is skipped by the batch step")
    void batchReferencedAfterCandidateQueryIsSkipped() throws Exception {
        FakeDb db = new FakeDb(1L, 2L).reference("STOCKHISTORYARCHIVE", 2L);
        db.referencedLate = true;

        ArchiveResult result = service(db).archive(new Date(), 10, 5, false);

        assertEquals(Collections.singletonList(1L), db.allInserted());
        assertContains(result.getMessage(), "1 still referenced by stock history (live or archived)");
        String insert = db.sql.stream()
                .filter(s -> s.startsWith("INSERT INTO ITEMBATCHARCHIVE")).findFirst().get();
        assertContains(insert, "NOT EXISTS (SELECT 1 FROM STOCKHISTORYARCHIVE r WHERE r.ITEMBATCH_ID = ITEMBATCH.ID)");
    }

    @Test
    @DisplayName("Without the archived history table nothing reads it and the other checks stay")
    void missingArchivedHistoryTableIsNotRead() throws Exception {
        FakeDb db = new FakeDb(1L, 2L);
        db.hasArchivedHistory = false;

        ArchiveResult result = service(db).archive(new Date(), 10, 5, false);

        assertEquals(2L, result.getArchivedCount());
        assertFalse(db.sql.stream().anyMatch(s -> s.contains("STOCKHISTORYARCHIVE ")));
        assertTrue(db.sql.stream().anyMatch(s -> s.startsWith("SELECT ID FROM ITEMBATCH ")
                && s.contains("FROM STOCKHISTORY r ")));
    }

    @Test
    @DisplayName("The candidate query and the count query carry every reference check")
    void candidateAndCountQueriesHaveTheReferenceChecks() throws Exception {
        FakeDb db = new FakeDb(1L);

        ItemBatchArchivalService service = service(db);
        service.archive(new Date(), 10, 5, false);
        service.countOlderThan(new Date());

        for (String start : Arrays.asList("SELECT ID FROM ITEMBATCH ",
                "SELECT (SELECT COUNT(*) FROM ITEMBATCH ", "SELECT COUNT(*) FROM ITEMBATCH ")) {
            String query = db.sql.stream().filter(s -> s.startsWith(start)).findFirst()
                    .orElseThrow(() -> new AssertionError("No query starting with " + start));
            for (String part : Arrays.asList("FROM ITEMBATCHARCHIVE ", "AND STOCK > 0",
                    "pbi.STOCK_ID = st.ID", "pbi.STAFFSTOCK_ID = st.ID", "us.STOCK_ID = st.ID",
                    "child.PARENTSTOCK_ID = parent.ID", "FROM STOCKHISTORY r ",
                    "FROM STOCKHISTORYARCHIVE r ", "FROM PRICE r ", "FROM MEDICATIONADMINISTRATIONRECORD r ")) {
                assertContains(query, part);
            }
        }
    }

    @Test
    @DisplayName("Blocked first ids do not use up the batch limit; the next run goes further")
    void runsReachBatchesAfterBlockedOnes() throws Exception {
        FakeDb db = new FakeDb(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L)
                .reference("STOCKHISTORYARCHIVE", 1L, 2L, 3L, 4L);
        ItemBatchArchivalService service = service(db);

        ArchiveResult first = service.archive(new Date(), 2, 1, false);
        assertEquals(Arrays.asList(5L, 6L), db.allInserted());
        assertTrue(first.isReachedBatchLimit());

        ArchiveResult second = service.archive(new Date(), 2, 1, false);
        assertEquals(Arrays.asList(5L, 6L, 7L, 8L), db.allInserted());
        assertFalse(second.isReachedBatchLimit());
    }

    @Test
    @DisplayName("The dry run and the preview count leave out blocked batches and write nothing")
    void dryRunCountsOnlyEligibleBatches() throws Exception {
        FakeDb db = new FakeDb(1L, 2L, 3L).reference("STOCKHISTORYARCHIVE", 2L);
        ItemBatchArchivalService service = service(db);

        ArchiveResult result = service.archive(new Date(), 10, 5, true);

        assertEquals(2L, result.getCandidateCount());
        assertEquals(2L, service.countOlderThan(new Date()));
        assertContains(result.getMessage(), "Dry run: 2 ItemBatch row(s) would be archived; skipped 1 batch(es)");
        assertContains(result.getMessage(), "archived stock history");
        assertTrue(db.allInserted().isEmpty());
    }

    private static String dryRunMessage(int batchSize, int maxBatches) throws Exception {
        return service(new FakeDb(1L, 2L, 3L, 4L)).archive(new Date(), batchSize, maxBatches, true)
                .getMessage();
    }

    @Test
    @DisplayName("Over the run limit the dry run gives the eligible number and the most one run moves")
    void dryRunOverTheRunLimitSaysWhatOneRunMoves() throws Exception {
        ArchiveResult result = service(new FakeDb(1L, 2L, 3L, 4L)).archive(new Date(), 1, 3, true);

        assertEquals("Dry run: 4 ItemBatch row(s) are eligible; one live run moves up to 3",
                result.getMessage());
        assertEquals(4L, result.getCandidateCount());
    }

    @Test
    @DisplayName("At and under the run limit the dry run says all rows would be archived")
    void dryRunWithinTheRunLimit() throws Exception {
        String all = "Dry run: 4 ItemBatch row(s) would be archived";

        assertEquals(all, dryRunMessage(2, 2));
        assertEquals(all, dryRunMessage(10, 5));
    }

    @Test
    @DisplayName("The eligible and the skipped numbers come from one statement")
    void dryRunCountsWithOneStatement() throws Exception {
        FakeDb db = new FakeDb(1L, 2L).reference("PRICE", 2L);

        service(db).archive(new Date(), 10, 5, true);

        assertEquals(1L, db.sql.stream().filter(s -> s.contains("COUNT(")).count());
    }

    /** Fails {@code failures} times the way the container reports a REQUIRES_NEW failure. */
    private static final class FailingTx extends ItemBatchArchivalBatchTx {

        private final int errorCode;
        private final int failures;
        int calls;

        FailingTx(int errorCode, int failures) {
            this.errorCode = errorCode;
            this.failures = failures;
        }

        @Override
        public BatchArchiveOutcome archiveBatchDetailed(ArchivalSchema schema, List<Long> ids) {
            if (++calls <= failures) {
                throw new EJBException(new PersistenceException(
                        new SQLException("database error", "HY000", errorCode)));
            }
            return new BatchArchiveOutcome(ids.size(), 0, 0, 0, 0);
        }
    }

    @Test
    @DisplayName("A lock timeout inside EJBException is tried again")
    void wrappedLockTimeoutIsRetried() throws Exception {
        FailingTx tx = new FailingTx(1205, 1);

        ArchiveResult result = service(new FakeDb(1L), tx).archive(new Date(), 10, 5, false);

        assertEquals(2, tx.calls);
        assertEquals(1L, result.getArchivedCount());
    }

    @Test
    @DisplayName("A lock timeout that stays stops the run after three tries")
    void lastingLockTimeoutStopsAfterThreeTries() throws Exception {
        FailingTx tx = new FailingTx(1205, 10);
        ItemBatchArchivalService service = service(new FakeDb(1L), tx);

        assertThrows(EJBException.class, () -> service.archive(new Date(), 10, 5, false));
        assertEquals(3, tx.calls);
    }

    @Test
    @DisplayName("Another database error, a deadlock included, stops the run at once")
    void otherErrorsAreNotRetried() throws Exception {
        for (int errorCode : new int[]{1451, 1213}) {
            FailingTx tx = new FailingTx(errorCode, 10);
            ItemBatchArchivalService service = service(new FakeDb(1L), tx);

            assertThrows(EJBException.class, () -> service.archive(new Date(), 10, 5, false));
            assertEquals(1, tx.calls);
        }
    }
}
