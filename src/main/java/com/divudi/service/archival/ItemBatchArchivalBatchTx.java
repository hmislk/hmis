/*
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.service.archival;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.Query;

/**
 * Atomic archival batch for ItemBatch and its linked Stock rows.
 *
 * Each invocation runs in its own REQUIRES_NEW transaction. Before copying or
 * deleting, candidate batches are screened for live FK references that lack an
 * archive fallback column on the referencing table (such as
 * {@code PHARMACEUTICALBILLITEM.STOCK_ID}, {@code STAFFSTOCK_ID},
 * {@code USERSTOCK.STOCK_ID}, external {@code STOCK.PARENTSTOCK_ID},
 * {@code STOCKHISTORY.ITEMBATCH_ID}, {@code STOCKHISTORYARCHIVE.ITEMBATCH_ID},
 * {@code PRICE.ITEMBATCH_ID}, or
 * {@code MEDICATIONADMINISTRATIONRECORD.ITEMBATCH_ID}) so deletion never fails
 * with MySQL error 1451 and rolls back unblocked rows in the same slice:
 *
 *   1. INSERT INTO ITEMBATCHARCHIVE  — copy eligible ItemBatch rows to archive
 *   2. INSERT INTO STOCKARCHIVE      — copy linked Stock rows to archive
 *   3. UPDATE PHARMACEUTICALBILLITEM SET ARCHIVEDITEMBATCH_ID = ITEMBATCH_ID
 *   4. UPDATE PHARMACEUTICALBILLITEM SET ITEMBATCH_ID = NULL
 *   5. UPDATE STOCK SET PARENTSTOCK_ID = NULL (when present); DELETE FROM STOCK
 *   6. DELETE FROM ITEMBATCH
 *
 * Table and column names come from ItemBatchArchivalService (resolved from
 * fixed constants via INFORMATION_SCHEMA), never from user input.
 *
 * Issue #20724, #26888.
 */
@Stateless
public class ItemBatchArchivalBatchTx {

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    /** Resolved table and optional FK metadata for one archival run. */
    public static final class ArchivalSchema {

        final String itemBatchTable;
        final String itemBatchArchive;
        final String stockTable;
        final String stockArchive;
        final String pbiTable;
        final boolean hasStaffStockColumn;
        final boolean hasParentStockColumn;
        final String userStockTable;
        final String stockHistoryTable;
        final String priceTable;
        final String medAdminTable;
        final String itemBatchCols;
        final String stockCols;
        final String stockHistoryArchiveTable;

        public ArchivalSchema(
                String itemBatchTable, String itemBatchArchive,
                String stockTable, String stockArchive,
                String pbiTable,
                boolean hasStaffStockColumn, boolean hasParentStockColumn,
                String userStockTable, String stockHistoryTable,
                String priceTable, String medAdminTable,
                String itemBatchCols, String stockCols) {
            this(itemBatchTable, itemBatchArchive, stockTable, stockArchive, pbiTable,
                    hasStaffStockColumn, hasParentStockColumn,
                    userStockTable, stockHistoryTable, priceTable, medAdminTable,
                    itemBatchCols, stockCols, null);
        }

        public ArchivalSchema(
                String itemBatchTable, String itemBatchArchive,
                String stockTable, String stockArchive,
                String pbiTable,
                boolean hasStaffStockColumn, boolean hasParentStockColumn,
                String userStockTable, String stockHistoryTable,
                String priceTable, String medAdminTable,
                String itemBatchCols, String stockCols,
                String stockHistoryArchiveTable) {
            this.itemBatchTable = itemBatchTable;
            this.itemBatchArchive = itemBatchArchive;
            this.stockTable = stockTable;
            this.stockArchive = stockArchive;
            this.pbiTable = pbiTable;
            this.hasStaffStockColumn = hasStaffStockColumn;
            this.hasParentStockColumn = hasParentStockColumn;
            this.userStockTable = userStockTable;
            this.stockHistoryTable = stockHistoryTable;
            this.priceTable = priceTable;
            this.medAdminTable = medAdminTable;
            this.itemBatchCols = itemBatchCols;
            this.stockCols = stockCols;
            this.stockHistoryArchiveTable = stockHistoryArchiveTable;
        }
    }

    /** Summary of one batch transaction execution. */
    public static final class BatchArchiveOutcome {

        private final int archivedCount;
        private final int skippedPositiveStock;
        private final int skippedReferencedByStock;
        private final int skippedReferencedByBatch;
        private final int skippedAlreadyArchived;

        public BatchArchiveOutcome(int archivedCount, int skippedPositiveStock,
                int skippedReferencedByStock, int skippedReferencedByBatch,
                int skippedAlreadyArchived) {
            this.archivedCount = archivedCount;
            this.skippedPositiveStock = skippedPositiveStock;
            this.skippedReferencedByStock = skippedReferencedByStock;
            this.skippedReferencedByBatch = skippedReferencedByBatch;
            this.skippedAlreadyArchived = skippedAlreadyArchived;
        }

        public int getArchivedCount() {
            return archivedCount;
        }

        public int getSkippedPositiveStock() {
            return skippedPositiveStock;
        }

        public int getSkippedReferencedByStock() {
            return skippedReferencedByStock;
        }

        public int getSkippedReferencedByBatch() {
            return skippedReferencedByBatch;
        }

        public int getSkippedAlreadyArchived() {
            return skippedAlreadyArchived;
        }

        public int getTotalSkipped() {
            return skippedPositiveStock + skippedReferencedByStock
                    + skippedReferencedByBatch + skippedAlreadyArchived;
        }
    }

    /**
     * Backward-compatible batch entry point returning only archived count.
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public int archiveBatch(String itemBatchTable, String itemBatchArchive,
                            String stockTable, String stockArchive,
                            String pbiTable,
                            String itemBatchCols, String stockCols,
                            List<Long> ids) {
        ArchivalSchema schema = new ArchivalSchema(
                itemBatchTable, itemBatchArchive, stockTable, stockArchive, pbiTable,
                true, false, null, null, null, null, itemBatchCols, stockCols);
        return doArchiveBatch(schema, ids).getArchivedCount();
    }

    /**
     * Archive unblocked expired zero-stock ItemBatch rows in {@code ids} and
     * report per-reason skip counts for any rows that remain referenced.
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public BatchArchiveOutcome archiveBatchDetailed(ArchivalSchema schema, List<Long> ids) {
        return doArchiveBatch(schema, ids);
    }

    private BatchArchiveOutcome doArchiveBatch(ArchivalSchema schema, List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return new BatchArchiveOutcome(0, 0, 0, 0, 0);
        }

        List<Long> uniqueIds = new ArrayList<>(new LinkedHashSet<>(ids));
        String placeholders = placeholdersFor(uniqueIds);

        // Screen blockers per batch inside this REQUIRES_NEW tx so referenced rows
        // are skipped instead of triggering MySQL 1451 and rolling back the slice (#26888).
        Set<Long> positiveStockIds = queryIds(
                "SELECT DISTINCT ITEMBATCH_ID FROM " + schema.stockTable
                + " WHERE ITEMBATCH_ID IN (" + placeholders + ") AND STOCK > 0",
                uniqueIds);

        Set<Long> alreadyArchivedIds = queryIds(
                "SELECT ID FROM " + schema.itemBatchArchive + " WHERE ID IN (" + placeholders + ")",
                uniqueIds);

        Set<Long> stockReferencedIds = collectStockReferencedBatchIds(schema, placeholders, uniqueIds);
        Set<Long> batchReferencedIds = collectBatchReferencedIds(schema, placeholders, uniqueIds);

        List<Long> eligibleIds = new ArrayList<>();
        int skippedPositiveStock = 0;
        int skippedAlreadyArchived = 0;
        int skippedReferencedByStock = 0;
        int skippedReferencedByBatch = 0;

        for (Long id : uniqueIds) {
            if (positiveStockIds.contains(id)) {
                skippedPositiveStock++;
            } else if (alreadyArchivedIds.contains(id)) {
                skippedAlreadyArchived++;
            } else if (stockReferencedIds.contains(id)) {
                skippedReferencedByStock++;
            } else if (batchReferencedIds.contains(id)) {
                skippedReferencedByBatch++;
            } else {
                eligibleIds.add(id);
            }
        }

        if (eligibleIds.isEmpty()) {
            return new BatchArchiveOutcome(0, skippedPositiveStock,
                    skippedReferencedByStock, skippedReferencedByBatch, skippedAlreadyArchived);
        }

        String eligiblePlaceholders = placeholdersFor(eligibleIds);
        String archivedSubquery = "SELECT ID FROM " + schema.itemBatchArchive
                + " WHERE ID IN (" + eligiblePlaceholders + ")";

        // Step 1 — copy ItemBatch rows to archive, preserving atomic NOT EXISTS guards
        // against concurrent changes between screening and INSERT.
        String step1Guards = buildStep1Guards(schema);
        Query q1 = em.createNativeQuery(
                "INSERT INTO " + schema.itemBatchArchive + " (" + schema.itemBatchCols + ", ARCHIVEDAT) "
                + "SELECT " + schema.itemBatchCols + ", NOW() FROM " + schema.itemBatchTable
                + " WHERE ID IN (" + eligiblePlaceholders + ")"
                + step1Guards);
        bindIds(q1, eligibleIds);
        int inserted = q1.executeUpdate();
        int skippedAtInsert = Math.max(0, eligibleIds.size() - inserted);
        if (inserted == 0) {
            return new BatchArchiveOutcome(0, skippedPositiveStock,
                    skippedReferencedByStock + skippedAtInsert,
                    skippedReferencedByBatch, skippedAlreadyArchived);
        }

        // Step 2 — copy linked Stock rows to archive (skip if already present in archive).
        executeBoundUpdate(
                "INSERT INTO " + schema.stockArchive + " (" + schema.stockCols + ", ARCHIVEDAT) "
                + "SELECT " + schema.stockCols + ", NOW() FROM " + schema.stockTable
                + " WHERE ITEMBATCH_ID IN (" + archivedSubquery + ")"
                + " AND NOT EXISTS (SELECT 1 FROM " + schema.stockArchive
                + " sa WHERE sa.ID = " + schema.stockTable + ".ID)",
                eligibleIds);

        // Step 3 — record archive pointer on PBI before releasing the live FK.
        executeBoundUpdate(
                "UPDATE " + schema.pbiTable
                + " SET ARCHIVEDITEMBATCH_ID = ITEMBATCH_ID"
                + " WHERE ITEMBATCH_ID IN (" + archivedSubquery + ")",
                eligibleIds);

        // Step 4 — nullify the live ItemBatch FK on PBI so ItemBatch delete can proceed.
        executeBoundUpdate(
                "UPDATE " + schema.pbiTable
                + " SET ITEMBATCH_ID = NULL"
                + " WHERE ITEMBATCH_ID IN (" + archivedSubquery + ")",
                eligibleIds);

        // Step 5a — detach intra-batch PARENTSTOCK_ID before DELETE when that legacy column
        // exists, so parent/child deletion order never hits FK_STOCK_PARENTSTOCK_ID.
        if (schema.hasParentStockColumn) {
            executeBoundUpdate(
                    "UPDATE " + schema.stockTable
                    + " SET PARENTSTOCK_ID = NULL"
                    + " WHERE ITEMBATCH_ID IN (" + archivedSubquery + ")"
                    + " AND PARENTSTOCK_ID IS NOT NULL",
                    eligibleIds);
        }

        // Step 5b — delete live Stock rows.
        executeBoundUpdate(
                "DELETE FROM " + schema.stockTable
                + " WHERE ITEMBATCH_ID IN (" + archivedSubquery + ")",
                eligibleIds);

        // Step 6 — delete live ItemBatch rows.
        int deleted = executeBoundUpdate(
                "DELETE FROM " + schema.itemBatchTable
                + " WHERE ID IN (" + archivedSubquery + ")",
                eligibleIds);

        return new BatchArchiveOutcome(deleted, skippedPositiveStock,
                skippedReferencedByStock + skippedAtInsert,
                skippedReferencedByBatch, skippedAlreadyArchived);
    }

    private Set<Long> collectStockReferencedBatchIds(
            ArchivalSchema schema, String placeholders, List<Long> ids) {
        Set<Long> blocked = new LinkedHashSet<>();

        blocked.addAll(queryIds(
                "SELECT DISTINCT st.ITEMBATCH_ID FROM " + schema.stockTable + " st"
                + " INNER JOIN " + schema.pbiTable + " pbi"
                + "   ON pbi.STOCK_ID = st.ID"
                + " WHERE st.ITEMBATCH_ID IN (" + placeholders + ")",
                ids));

        if (schema.hasStaffStockColumn) {
            blocked.addAll(queryIds(
                    "SELECT DISTINCT st.ITEMBATCH_ID FROM " + schema.stockTable + " st"
                    + " INNER JOIN " + schema.pbiTable + " pbi"
                    + "   ON pbi.STAFFSTOCK_ID = st.ID"
                    + " WHERE st.ITEMBATCH_ID IN (" + placeholders + ")",
                    ids));
        }

        if (schema.userStockTable != null) {
            blocked.addAll(queryIds(
                    "SELECT DISTINCT st.ITEMBATCH_ID FROM " + schema.stockTable + " st"
                    + " INNER JOIN " + schema.userStockTable + " us ON us.STOCK_ID = st.ID"
                    + " WHERE st.ITEMBATCH_ID IN (" + placeholders + ")",
                    ids));
        }

        if (schema.hasParentStockColumn) {
            blocked.addAll(queryIds(
                    "SELECT DISTINCT parent.ITEMBATCH_ID FROM " + schema.stockTable + " parent"
                    + " INNER JOIN " + schema.stockTable + " child ON child.PARENTSTOCK_ID = parent.ID"
                    + " WHERE parent.ITEMBATCH_ID IN (" + placeholders + ")"
                    + "   AND (child.ITEMBATCH_ID IS NULL OR child.ITEMBATCH_ID <> parent.ITEMBATCH_ID)",
                    ids));
        }

        return blocked;
    }

    private Set<Long> collectBatchReferencedIds(
            ArchivalSchema schema, String placeholders, List<Long> ids) {
        Set<Long> blocked = new LinkedHashSet<>();
        addDirectBatchReferencers(blocked, schema.stockHistoryTable, placeholders, ids);
        addDirectBatchReferencers(blocked, schema.stockHistoryArchiveTable, placeholders, ids);
        addDirectBatchReferencers(blocked, schema.priceTable, placeholders, ids);
        addDirectBatchReferencers(blocked, schema.medAdminTable, placeholders, ids);
        return blocked;
    }

    private void addDirectBatchReferencers(
            Set<Long> target, String refTable, String placeholders, List<Long> ids) {
        if (refTable == null) {
            return;
        }
        target.addAll(queryIds(
                "SELECT DISTINCT ITEMBATCH_ID FROM " + refTable
                + " WHERE ITEMBATCH_ID IN (" + placeholders + ")",
                ids));
    }

    /**
     * The NOT EXISTS checks against the unaliased ITEMBATCH table. Shared by
     * Step 1 and by the service's candidate and count queries.
     */
    static String buildStep1Guards(ArchivalSchema schema) {
        StringBuilder sb = new StringBuilder();
        sb.append(" AND NOT EXISTS (SELECT 1 FROM ").append(schema.itemBatchArchive)
                .append(" iba WHERE iba.ID = ").append(schema.itemBatchTable).append(".ID)");
        sb.append(" AND NOT EXISTS (SELECT 1 FROM ").append(schema.stockTable)
                .append(" WHERE ITEMBATCH_ID = ").append(schema.itemBatchTable).append(".ID AND STOCK > 0)");
        sb.append(" AND NOT EXISTS (SELECT 1 FROM ").append(schema.stockTable).append(" st")
                .append(" INNER JOIN ").append(schema.pbiTable).append(" pbi")
                .append(" ON pbi.STOCK_ID = st.ID")
                .append(" WHERE st.ITEMBATCH_ID = ").append(schema.itemBatchTable).append(".ID)");
        if (schema.hasStaffStockColumn) {
            sb.append(" AND NOT EXISTS (SELECT 1 FROM ").append(schema.stockTable).append(" st")
                    .append(" INNER JOIN ").append(schema.pbiTable).append(" pbi")
                    .append(" ON pbi.STAFFSTOCK_ID = st.ID")
                    .append(" WHERE st.ITEMBATCH_ID = ").append(schema.itemBatchTable).append(".ID)");
        }
        if (schema.userStockTable != null) {
            sb.append(" AND NOT EXISTS (SELECT 1 FROM ").append(schema.stockTable).append(" st")
                    .append(" INNER JOIN ").append(schema.userStockTable).append(" us ON us.STOCK_ID = st.ID")
                    .append(" WHERE st.ITEMBATCH_ID = ").append(schema.itemBatchTable).append(".ID)");
        }
        if (schema.hasParentStockColumn) {
            sb.append(" AND NOT EXISTS (SELECT 1 FROM ").append(schema.stockTable).append(" parent")
                    .append(" INNER JOIN ").append(schema.stockTable).append(" child ON child.PARENTSTOCK_ID = parent.ID")
                    .append(" WHERE parent.ITEMBATCH_ID = ").append(schema.itemBatchTable).append(".ID")
                    .append(" AND (child.ITEMBATCH_ID IS NULL OR child.ITEMBATCH_ID <> parent.ITEMBATCH_ID))");
        }
        appendBatchTableGuard(sb, schema.itemBatchTable, schema.stockHistoryTable);
        appendBatchTableGuard(sb, schema.itemBatchTable, schema.stockHistoryArchiveTable);
        appendBatchTableGuard(sb, schema.itemBatchTable, schema.priceTable);
        appendBatchTableGuard(sb, schema.itemBatchTable, schema.medAdminTable);
        return sb.toString();
    }

    private static void appendBatchTableGuard(StringBuilder sb, String itemBatchTable, String refTable) {
        if (refTable != null) {
            sb.append(" AND NOT EXISTS (SELECT 1 FROM ").append(refTable)
                    .append(" r WHERE r.ITEMBATCH_ID = ").append(itemBatchTable).append(".ID)");
        }
    }

    private Set<Long> queryIds(String sql, List<Long> ids) {
        Query q = em.createNativeQuery(sql);
        bindIds(q, ids);
        Collection<?> raw = q.getResultList();
        Set<Long> result = new LinkedHashSet<>();
        for (Object row : raw) {
            if (row instanceof Number) {
                result.add(((Number) row).longValue());
            }
        }
        return result;
    }

    private int executeBoundUpdate(String sql, List<Long> ids) {
        Query q = em.createNativeQuery(sql);
        bindIds(q, ids);
        return q.executeUpdate();
    }

    private static String placeholdersFor(List<Long> ids) {
        return IntStream.range(0, ids.size())
                .mapToObj(i -> "?")
                .collect(Collectors.joining(","));
    }

    private static void bindIds(Query query, List<Long> ids) {
        for (int i = 0; i < ids.size(); i++) {
            query.setParameter(i + 1, ids.get(i));
        }
    }
}
