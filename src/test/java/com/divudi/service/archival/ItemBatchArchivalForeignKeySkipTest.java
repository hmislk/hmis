package com.divudi.service.archival;

import com.divudi.core.data.dto.ArchiveResult;
import com.divudi.service.archival.ItemBatchArchivalBatchTx.ArchivalSchema;
import com.divudi.service.archival.ItemBatchArchivalBatchTx.BatchArchiveOutcome;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.persistence.EntityManager;
import javax.persistence.Query;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression test for #26888: ItemBatch archival must skip batches whose Stock
 * or ItemBatch rows remain FK-referenced instead of failing on DELETE FROM STOCK,
 * advance keyset pagination past skipped slices, and report skip counts & reasons.
 */
class ItemBatchArchivalForeignKeySkipTest {

    private static final class RecordedQuery {
        final String sqlOrJpql;
        final List<Object> positionalParams = new ArrayList<>();
        final Map<String, Object> namedParams = new HashMap<>();

        RecordedQuery(String sqlOrJpql) {
            this.sqlOrJpql = sqlOrJpql;
        }
    }

    @FunctionalInterface
    interface QueryHandler {
        List<?> select(String sqlOrJpql, RecordedQuery rq);
    }

    private static EntityManager proxyEntityManager(
            List<RecordedQuery> writeQueries,
            List<RecordedQuery> readQueries,
            QueryHandler selectHandler,
            java.util.function.Function<String, Integer> writeCountHandler) {
        return (EntityManager) Proxy.newProxyInstance(
                EntityManager.class.getClassLoader(),
                new Class<?>[]{EntityManager.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("createNativeQuery".equals(name) || "createQuery".equals(name)) {
                        String sql = (String) args[0];
                        RecordedQuery rq = new RecordedQuery(sql);
                        return Proxy.newProxyInstance(
                                Query.class.getClassLoader(),
                                new Class<?>[]{Query.class},
                                (qProxy, qMethod, qArgs) -> {
                                    String qm = qMethod.getName();
                                    if ("setParameter".equals(qm)) {
                                        if (qArgs[0] instanceof Integer) {
                                            int idx = (Integer) qArgs[0];
                                            while (rq.positionalParams.size() < idx) {
                                                rq.positionalParams.add(null);
                                            }
                                            rq.positionalParams.set(idx - 1, qArgs[1]);
                                        } else if (qArgs[0] instanceof String) {
                                            rq.namedParams.put((String) qArgs[0], qArgs[1]);
                                        }
                                        return qProxy;
                                    }
                                    if ("setMaxResults".equals(qm)) {
                                        return qProxy;
                                    }
                                    if ("getResultList".equals(qm)) {
                                        readQueries.add(rq);
                                        return selectHandler.select(sql, rq);
                                    }
                                    if ("getSingleResult".equals(qm)) {
                                        readQueries.add(rq);
                                        List<?> list = selectHandler.select(sql, rq);
                                        return list.isEmpty() ? 0L : list.get(0);
                                    }
                                    if ("executeUpdate".equals(qm)) {
                                        writeQueries.add(rq);
                                        return writeCountHandler.apply(sql);
                                    }
                                    return null;
                                });
                    }
                    return null;
                });
    }

    private static void injectField(Object target, String fieldName, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static ArchivalSchema testSchema(boolean hasParentStockColumn) {
        return new ArchivalSchema(
                "ITEMBATCH", "ITEMBATCHARCHIVE",
                "STOCK", "STOCKARCHIVE",
                "PHARMACEUTICALBILLITEM",
                true, hasParentStockColumn,
                "USERSTOCK", "STOCKHISTORY", "PRICE", "MEDICATIONADMINISTRATIONRECORD",
                "ID, ITEM_ID", "ID, ITEMBATCH_ID");
    }

    @Test
    @DisplayName("Mixed batch archives only unblocked ItemBatch IDs and skips FK/positive-stock blockers (#26888)")
    void archiveBatchDetailed_mixedBatch_skipsBlockedIdsAndArchivesRemaining() throws Exception {
        List<RecordedQuery> writeQueries = new ArrayList<>();
        List<RecordedQuery> readQueries = new ArrayList<>();

        EntityManager em = proxyEntityManager(
                writeQueries,
                readQueries,
                (sql, rq) -> {
                    if (sql.contains("AND STOCK > 0")) {
                        return Collections.singletonList(20L);
                    }
                    if (sql.contains("FROM ITEMBATCHARCHIVE")) {
                        return Collections.emptyList();
                    }
                    if (sql.contains("INNER JOIN PHARMACEUTICALBILLITEM")) {
                        return Collections.singletonList(10L);
                    }
                    if (sql.contains("FROM STOCKHISTORY")) {
                        return Collections.singletonList(30L);
                    }
                    return Collections.emptyList();
                },
                sql -> 2);

        ItemBatchArchivalBatchTx batchTx = new ItemBatchArchivalBatchTx();
        injectField(batchTx, "em", em);

        BatchArchiveOutcome outcome = batchTx.archiveBatchDetailed(
                testSchema(false),
                Arrays.asList(10L, 20L, 30L, 40L, 50L));

        assertEquals(2, outcome.getArchivedCount());
        assertEquals(1, outcome.getSkippedReferencedByStock());
        assertEquals(1, outcome.getSkippedPositiveStock());
        assertEquals(1, outcome.getSkippedReferencedByBatch());
        assertEquals(0, outcome.getSkippedAlreadyArchived());
        assertEquals(3, outcome.getTotalSkipped());

        // Step 1, Step 2, Step 3, Step 4, Step 5b, Step 6 (6 write statements when hasParentStockColumn=false)
        assertEquals(6, writeQueries.size());
        for (RecordedQuery wq : writeQueries) {
            assertEquals(Arrays.asList(40L, 50L), wq.positionalParams,
                    "Write SQL should only touch eligible unblocked batch IDs: " + wq.sqlOrJpql);
            assertFalse(wq.sqlOrJpql.contains("PARENTSTOCK_ID"),
                    "Schema without PARENTSTOCK_ID must not emit PARENTSTOCK_ID SQL");
        }
        assertTrue(writeQueries.get(0).sqlOrJpql.contains("INNER JOIN PHARMACEUTICALBILLITEM"),
                "Step 1 INSERT must include atomic PBI FK guard");
    }

    @Test
    @DisplayName("Fully FK-referenced batch skips cleanly with zero writes and no DELETE FROM STOCK (#26888)")
    void archiveBatchDetailed_allStockReferenced_skipsEntireSliceWithoutDeletes() throws Exception {
        List<RecordedQuery> writeQueries = new ArrayList<>();
        List<RecordedQuery> readQueries = new ArrayList<>();

        EntityManager em = proxyEntityManager(
                writeQueries,
                readQueries,
                (sql, rq) -> {
                    if (sql.contains("INNER JOIN PHARMACEUTICALBILLITEM")) {
                        return Arrays.asList(101L, 102L);
                    }
                    return Collections.emptyList();
                },
                sql -> 0);

        ItemBatchArchivalBatchTx batchTx = new ItemBatchArchivalBatchTx();
        injectField(batchTx, "em", em);

        BatchArchiveOutcome outcome = batchTx.archiveBatchDetailed(
                testSchema(true),
                Arrays.asList(101L, 102L));

        assertEquals(0, outcome.getArchivedCount());
        assertEquals(2, outcome.getSkippedReferencedByStock());
        assertEquals(0, writeQueries.size(),
                "No INSERT/UPDATE/DELETE statements may run when all batches in slice are FK-referenced");
    }

    @Test
    @DisplayName("Service advances keyset cursor past skipped batch and includes skip count and reasons in message (#26888)")
    void archiveService_skippedSlice_advancesCursorAndReportsSkippedDetails() throws Exception {
        List<Long> observedAfterIds = new ArrayList<>();
        List<RecordedQuery> writeQueries = new ArrayList<>();
        List<RecordedQuery> readQueries = new ArrayList<>();

        EntityManager em = proxyEntityManager(
                writeQueries,
                readQueries,
                (sql, rq) -> {
                    if (sql.startsWith("SELECT (SELECT COUNT(")) {
                        return Collections.singletonList(new Object[]{3L, 3L});
                    }
                    if (sql.contains("INFORMATION_SCHEMA.TABLES")
                            && !sql.contains("COLUMNS")) {
                        return Collections.singletonList(sql.contains("USERSTOCK") ? "USERSTOCK" : "T");
                    }
                    if (sql.contains("INFORMATION_SCHEMA.COLUMNS")
                            && !sql.contains("TABLES")) {
                        return Arrays.asList("ID", "ITEM_ID");
                    }
                    if (sql.contains("INFORMATION_SCHEMA.TABLES t")) {
                        // Return null/absent for PARENTSTOCK_ID and optional tables, present for STAFFSTOCK_ID
                        if ("STAFFSTOCK_ID".equals(rq.positionalParams.get(1))) {
                            return Collections.singletonList("PHARMACEUTICALBILLITEM");
                        }
                        return Collections.emptyList();
                    }
                    if (sql.startsWith("SELECT ID FROM T WHERE DATEOFEXPIRE")) {
                        long afterId = ((Number) rq.positionalParams.get(1)).longValue();
                        observedAfterIds.add(afterId);
                        if (afterId == 0L) {
                            return Arrays.asList(1L, 2L);
                        }
                        if (afterId == 2L) {
                            return Collections.singletonList(3L);
                        }
                        return Collections.emptyList();
                    }
                    return Collections.emptyList();
                },
                sql -> 0);

        ItemBatchArchivalBatchTx stubTx = new ItemBatchArchivalBatchTx() {
            @Override
            public BatchArchiveOutcome archiveBatchDetailed(ArchivalSchema schema, List<Long> ids) {
                if (ids.equals(Arrays.asList(1L, 2L))) {
                    return new BatchArchiveOutcome(0, 0, 2, 0, 0);
                }
                if (ids.equals(Collections.singletonList(3L))) {
                    return new BatchArchiveOutcome(1, 0, 0, 0, 0);
                }
                return new BatchArchiveOutcome(0, 0, 0, 0, 0);
            }
        };

        ItemBatchArchivalService service = new ItemBatchArchivalService();
        injectField(service, "em", em);
        injectField(service, "itemBatchBatchTx", stubTx);

        ArchiveResult result = service.archive(new Date(), 2, 10, false);

        assertEquals(Arrays.asList(0L, 2L), observedAfterIds);
        assertEquals(1L, result.getArchivedCount());
        assertEquals(2, result.getBatchesRun());
        assertFalse(result.isReachedBatchLimit());
        assertTrue(result.getMessage().contains("Archived 1 ItemBatch row(s) across 2 batch(es)"),
                "Actual message: " + result.getMessage());
        assertTrue(result.getMessage().contains("skipped 2 batch(es) (2 with Stock still referenced by bill items, user holds, or child stock)"),
                "Actual message: " + result.getMessage());
    }

    @Test
    @DisplayName("Step 1 SQL uses separate NOT EXISTS guards for STOCK_ID and STAFFSTOCK_ID with no OR and counts partial inserts as skipped (#26888)")
    void archiveBatchDetailed_usesSeparatePbiGuardsWithoutOr_andCountsPartialInsertSkips() throws Exception {
        List<RecordedQuery> writeQueries = new ArrayList<>();
        List<RecordedQuery> readQueries = new ArrayList<>();

        EntityManager em = proxyEntityManager(
                writeQueries,
                readQueries,
                (sql, rq) -> Collections.emptyList(),
                sql -> sql.startsWith("INSERT INTO ITEMBATCHARCHIVE") ? 1 : 1);

        ItemBatchArchivalBatchTx batchTx = new ItemBatchArchivalBatchTx();
        injectField(batchTx, "em", em);

        BatchArchiveOutcome outcome = batchTx.archiveBatchDetailed(
                testSchema(true),
                Arrays.asList(10L, 20L, 30L));

        assertEquals(1, outcome.getArchivedCount());
        assertEquals(2, outcome.getSkippedReferencedByStock(),
                "Rows not inserted in Step 1 must be counted as skipped");

        long pbiSelectCount = readQueries.stream()
                .filter(q -> q.sqlOrJpql.contains("INNER JOIN PHARMACEUTICALBILLITEM"))
                .count();
        assertEquals(2L, pbiSelectCount, "Screening must run separate queries for STOCK_ID and STAFFSTOCK_ID");
        for (RecordedQuery rq : readQueries) {
            if (rq.sqlOrJpql.contains("INNER JOIN PHARMACEUTICALBILLITEM")) {
                assertFalse(rq.sqlOrJpql.contains(" OR "), "PBI screening query must not use OR: " + rq.sqlOrJpql);
            }
        }

        String step1Sql = writeQueries.get(0).sqlOrJpql;
        assertTrue(step1Sql.contains("ON pbi.STOCK_ID = st.ID"), "Step 1 must guard pbi.STOCK_ID");
        assertTrue(step1Sql.contains("ON pbi.STAFFSTOCK_ID = st.ID"), "Step 1 must guard pbi.STAFFSTOCK_ID");
        assertFalse(step1Sql.contains("pbi.STOCK_ID = st.ID OR pbi.STAFFSTOCK_ID = st.ID"),
                "Step 1 must not combine STOCK_ID and STAFFSTOCK_ID with OR");
    }
}
