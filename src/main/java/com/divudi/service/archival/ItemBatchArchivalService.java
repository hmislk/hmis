/*
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.service.archival;

import com.divudi.core.data.dto.ArchiveResult;
import com.divudi.service.archival.ItemBatchArchivalBatchTx.ArchivalSchema;
import com.divudi.service.archival.ItemBatchArchivalBatchTx.BatchArchiveOutcome;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.Asynchronous;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.inject.Inject;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.Query;
import javax.persistence.TemporalType;

/**
 * Archives expired zero-stock {@code ItemBatch} rows (and their linked
 * {@code Stock} rows) to {@code ITEMBATCHARCHIVE} / {@code STOCKARCHIVE}.
 *
 * Eligibility (all must be true):
 * <ul>
 *   <li>ItemBatch.dateOfExpire is strictly before the configured cutoff
 *       (default: 1 year ago)</li>
 *   <li>No linked Stock row has stock &gt; 0 across any department</li>
 * </ul>
 *
 * Before each ItemBatch row is deleted, all PharmaceuticalBillItem rows that
 * reference it have their {@code ARCHIVEDITEMBATCH_ID} set and
 * {@code ITEMBATCH_ID} nullified — so bill viewing can fall back to the
 * archive via {@code pbi.getArchivedItemBatch()}.
 *
 * Top-level methods run with NOT_SUPPORTED so this bean does not open a
 * long-running transaction; each batch runs in its own REQUIRES_NEW
 * transaction inside {@link ItemBatchArchivalBatchTx}.
 *
 * Issue #20724.
 */
@Stateless
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class ItemBatchArchivalService extends ArchivalServiceBase {

    private static final int MAX_RETRIES = 3;
    private static final long RETRY_SLEEP_MS = 2000;

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    private static final Logger LOGGER = Logger.getLogger(ItemBatchArchivalService.class.getName());

    @EJB
    private ArchivalBatchTx batchTx;

    @EJB
    private ItemBatchArchivalBatchTx itemBatchBatchTx;

    @Inject
    private ItemBatchArchivalTracker tracker;

    @Override
    protected EntityManager em() {
        return em;
    }

    @Override
    protected ArchivalBatchTx batchTx() {
        return batchTx;
    }

    @Override
    protected String archiveTable() {
        return "ITEMBATCHARCHIVE";
    }

    @Override
    protected String sourceTable() {
        return "ITEMBATCH";
    }

    @Override
    protected String sourceEntityName() {
        return "ItemBatch";
    }

    /**
     * Eligibility predicate: expired AND no live stock in any department.
     * Uses :cutoff as the expiry cutoff date.
     */
    @Override
    protected String cutoffWhereJpql() {
        return "e.dateOfExpire < :cutoff "
                + "AND NOT EXISTS ("
                + "  SELECT s FROM Stock s WHERE s.itemBatch = e AND s.stock > 0"
                + ")";
    }

    /**
     * Rows a live run can move: {@link #cutoffWhereJpql()} without the rows
     * that are still referenced or already archived.
     */
    @Override
    public long countOlderThan(Date cutoff) {
        return countEligible(resolveSchema(), cutoff);
    }

    /**
     * Fetch the next batch of eligible ItemBatch IDs starting from id 0.
     */
    @Override
    protected List<Long> fetchNextBatchIds(Date cutoff, int batchSize) {
        return fetchNextBatchIdsAfter(resolveSchema(), cutoff, batchSize, 0L);
    }

    /**
     * Keyset-paginated scan of eligible ItemBatch IDs after {@code afterId}.
     * The reference checks are part of the query, so blocked rows do not use up
     * the batch limit of a run.
     */
    private List<Long> fetchNextBatchIdsAfter(ArchivalSchema schema, Date cutoff,
            int batchSize, long afterId) {
        Query q = em.createNativeQuery("SELECT ID" + eligibleFromWhere(schema)
                + " AND ID > ? ORDER BY ID");
        q.setParameter(1, cutoff, TemporalType.TIMESTAMP);
        q.setParameter(2, afterId);
        q.setMaxResults(batchSize);
        List<?> raw = q.getResultList();
        List<Long> ids = new ArrayList<>(raw.size());
        for (Object o : raw) {
            ids.add(((Number) o).longValue());
        }
        return ids;
    }

    private long countEligible(ArchivalSchema schema, Date cutoff) {
        Query q = em.createNativeQuery("SELECT COUNT(*)" + eligibleFromWhere(schema));
        q.setParameter(1, cutoff, TemporalType.TIMESTAMP);
        Object result = q.getSingleResult();
        return result == null ? 0L : ((Number) result).longValue();
    }

    /**
     * {eligible, all expired zero-stock} from one statement, so both numbers see
     * the same data while another run moves rows.
     */
    private long[] countEligibleAndExpired(ArchivalSchema schema, Date cutoff) {
        Query q = em.createNativeQuery("SELECT (SELECT COUNT(*)" + eligibleFromWhere(schema) + "), "
                + "(SELECT COUNT(*) FROM " + schema.itemBatchTable + " WHERE DATEOFEXPIRE < ?"
                + " AND NOT EXISTS (SELECT 1 FROM " + schema.stockTable
                + " WHERE ITEMBATCH_ID = " + schema.itemBatchTable + ".ID AND STOCK > 0))");
        q.setParameter(1, cutoff, TemporalType.TIMESTAMP);
        q.setParameter(2, cutoff, TemporalType.TIMESTAMP);
        Object[] row = (Object[]) q.getSingleResult();
        return new long[]{((Number) row[0]).longValue(), ((Number) row[1]).longValue()};
    }

    private static String eligibleFromWhere(ArchivalSchema schema) {
        return " FROM " + schema.itemBatchTable + " WHERE DATEOFEXPIRE < ?"
                + ItemBatchArchivalBatchTx.buildStep1Guards(schema);
    }

    /**
     * Resolve the column list for Stock rows (common to STOCK and STOCKARCHIVE,
     * excluding ARCHIVEDAT). Delegates to INFORMATION_SCHEMA intersection logic
     * identical to the base class {@link ArchivalServiceBase#resolveCommonColumns()}.
     */
    @SuppressWarnings("unchecked")
    private List<String> resolveStockCommonColumns() {
        String sql =
                "SELECT a.COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS a "
              + "JOIN INFORMATION_SCHEMA.COLUMNS s "
              + "  ON s.TABLE_SCHEMA = a.TABLE_SCHEMA "
              + " AND UPPER(s.TABLE_NAME) = UPPER(?) "
              + " AND UPPER(s.COLUMN_NAME) = UPPER(a.COLUMN_NAME) "
              + "WHERE a.TABLE_SCHEMA = DATABASE() "
              + "  AND UPPER(a.TABLE_NAME) = UPPER(?) "
              + "  AND UPPER(a.COLUMN_NAME) <> 'ARCHIVEDAT' "
              + "ORDER BY a.ORDINAL_POSITION";
        Query q = em.createNativeQuery(sql);
        q.setParameter(1, "STOCK");
        q.setParameter(2, "STOCKARCHIVE");
        List<?> raw = q.getResultList();
        List<String> cols = new ArrayList<>(raw.size());
        for (Object o : raw) {
            cols.add(o.toString());
        }
        return cols;
    }

    /**
     * Detect the physical table names for ITEMBATCH, ITEMBATCHARCHIVE, STOCK,
     * STOCKARCHIVE, and PHARMACEUTICALBILLITEM via INFORMATION_SCHEMA so this
     * works on both case-sensitive (Linux) and case-insensitive (Windows/Azure)
     * MySQL deployments.
     */
    @SuppressWarnings("unchecked")
    private String resolveOptionalTableName(String upperName) {
        List<?> result = em.createNativeQuery(
                "SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES "
                + "WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = ?")
                .setParameter(1, upperName)
                .getResultList();
        return result.isEmpty() ? null : result.get(0).toString();
    }

    @SuppressWarnings("unchecked")
    private String resolveOptionalTableWithColumn(String upperTable, String upperColumn) {
        List<?> result = em.createNativeQuery(
                "SELECT t.TABLE_NAME FROM INFORMATION_SCHEMA.TABLES t "
                + "INNER JOIN INFORMATION_SCHEMA.COLUMNS c "
                + "  ON c.TABLE_SCHEMA = t.TABLE_SCHEMA AND c.TABLE_NAME = t.TABLE_NAME "
                + "WHERE t.TABLE_SCHEMA = DATABASE() "
                + "  AND UPPER(t.TABLE_NAME) = ? "
                + "  AND UPPER(c.COLUMN_NAME) = ?")
                .setParameter(1, upperTable)
                .setParameter(2, upperColumn)
                .getResultList();
        return result.isEmpty() ? null : result.get(0).toString();
    }

    private String resolveTableName(String upperName) {
        String resolved = resolveOptionalTableName(upperName);
        return resolved != null ? resolved : upperName;
    }

    /** Table and column metadata of this database for one archival run. */
    private ArchivalSchema resolveSchema() {
        String ibTable           = resolveTableName("ITEMBATCH");
        String ibArchive         = resolveTableName("ITEMBATCHARCHIVE");
        String stTable           = resolveTableName("STOCK");
        String stArchive         = resolveTableName("STOCKARCHIVE");
        String pbiTable          = resolveTableName("PHARMACEUTICALBILLITEM");
        boolean hasStaffStockCol = resolveOptionalTableWithColumn("PHARMACEUTICALBILLITEM", "STAFFSTOCK_ID") != null;
        boolean hasParentStock   = resolveOptionalTableWithColumn("STOCK", "PARENTSTOCK_ID") != null;
        String userStockTable    = resolveOptionalTableWithColumn("USERSTOCK", "STOCK_ID");
        String stockHistoryTable = resolveOptionalTableWithColumn("STOCKHISTORY", "ITEMBATCH_ID");
        String historyArchive    = resolveOptionalTableWithColumn("STOCKHISTORYARCHIVE", "ITEMBATCH_ID");
        String priceTable        = resolveOptionalTableWithColumn("PRICE", "ITEMBATCH_ID");
        String medAdminTable     = resolveOptionalTableWithColumn("MEDICATIONADMINISTRATIONRECORD", "ITEMBATCH_ID");

        String ibCols = String.join(", ", resolveCommonColumns());
        String stCols = String.join(", ", resolveStockCommonColumns());

        return new ArchivalSchema(
                ibTable, ibArchive, stTable, stArchive, pbiTable,
                hasStaffStockCol, hasParentStock,
                userStockTable, stockHistoryTable, priceTable, medAdminTable,
                ibCols, stCols, historyArchive);
    }

    @Override
    public ArchiveResult archive(Date cutoff, int batchSize, int maxBatches, boolean dryRun) {
        return archive(cutoff, batchSize, maxBatches, dryRun, null);
    }

    /**
     * ItemBatch-specific archival loop that uses {@link ItemBatchArchivalBatchTx}
     * (handles ItemBatch + Stock tables atomically per batch).
     * Invokes {@code onBatchMoved} after each committed batch for progress tracking.
     */
    @Override
    public ArchiveResult archive(Date cutoff, int batchSize, int maxBatches, boolean dryRun,
                                  java.util.function.IntConsumer onBatchMoved) {
        Date startedAt = new Date();
        ArchivalSchema schema = resolveSchema();
        long[] counts = countEligibleAndExpired(schema, cutoff);
        long candidates = counts[0];
        // Expired zero-stock rows that the reference checks keep out of the candidates.
        long excluded = Math.max(0L, counts[1] - candidates);

        if (dryRun || candidates == 0) {
            String msg = dryRun
                    ? dryRunMessage(candidates, (long) batchSize * maxBatches)
                    : "No eligible ItemBatch rows found";
            if (excluded > 0) {
                msg += "; skipped " + excluded + " batch(es) (" + excludedReason(excluded) + ")";
            }
            return new ArchiveResult(dryRun, candidates, 0L, 0, false,
                    startedAt, new Date(), msg);
        }

        if (schema.itemBatchCols.isEmpty()) {
            return new ArchiveResult(false, candidates, 0L, 0, false,
                    startedAt, new Date(),
                    "Aborted: could not resolve column list from " + schema.itemBatchArchive);
        }
        if (schema.stockCols.isEmpty()) {
            return new ArchiveResult(false, candidates, 0L, 0, false,
                    startedAt, new Date(),
                    "Aborted: could not resolve column list from " + schema.stockArchive);
        }

        long totalArchived = 0;
        long skippedPositiveStock = 0;
        long skippedStockRef = 0;
        long skippedBatchRef = 0;
        long skippedAlreadyArchived = 0;
        int batchesRun = 0;
        boolean reachedLimit = false;
        long afterId = 0L;

        for (int b = 0; b < maxBatches; b++) {
            List<Long> ids = fetchNextBatchIdsAfter(schema, cutoff, batchSize, afterId);
            if (ids.isEmpty()) {
                break;
            }
            afterId = ids.get(ids.size() - 1);
            BatchArchiveOutcome outcome = archiveBatchWithRetry(schema, ids);
            int moved = outcome.getArchivedCount();
            totalArchived += moved;
            skippedPositiveStock += outcome.getSkippedPositiveStock();
            skippedStockRef += outcome.getSkippedReferencedByStock();
            skippedBatchRef += outcome.getSkippedReferencedByBatch();
            skippedAlreadyArchived += outcome.getSkippedAlreadyArchived();
            batchesRun++;
            if (onBatchMoved != null) {
                onBatchMoved.accept(moved);
            }
            if (ids.size() < batchSize) {
                break;
            }
        }
        if (batchesRun == maxBatches) {
            reachedLimit = !fetchNextBatchIdsAfter(schema, cutoff, 1, afterId).isEmpty();
        }

        String msg = buildArchiveMessage(
                totalArchived, batchesRun,
                skippedPositiveStock, skippedStockRef, skippedBatchRef, skippedAlreadyArchived,
                excluded, reachedLimit);
        return new ArchiveResult(false, candidates, totalArchived, batchesRun,
                reachedLimit, startedAt, new Date(), msg);
    }

    private static String buildArchiveMessage(
            long totalArchived, int batchesRun,
            long skippedPositiveStock, long skippedStockRef,
            long skippedBatchRef, long skippedAlreadyArchived,
            long excluded, boolean reachedLimit) {
        long totalSkipped = skippedPositiveStock + skippedStockRef + skippedBatchRef + skippedAlreadyArchived
                + excluded;
        StringBuilder msg = new StringBuilder("Archived ")
                .append(totalArchived)
                .append(" ItemBatch row(s) across ")
                .append(batchesRun)
                .append(" batch(es)");
        if (totalSkipped > 0) {
            List<String> reasons = new ArrayList<>();
            if (excluded > 0) {
                reasons.add(excludedReason(excluded));
            }
            if (skippedStockRef > 0) {
                reasons.add(skippedStockRef + " with Stock still referenced by bill items, user holds, or child stock");
            }
            if (skippedBatchRef > 0) {
                reasons.add(skippedBatchRef + " still referenced by stock history (live or archived), prices, or medication records");
            }
            if (skippedPositiveStock > 0) {
                reasons.add(skippedPositiveStock + " that regained positive stock");
            }
            if (skippedAlreadyArchived > 0) {
                reasons.add(skippedAlreadyArchived + " already present in ITEMBATCHARCHIVE");
            }
            msg.append("; skipped ")
                    .append(totalSkipped)
                    .append(" batch(es) (")
                    .append(String.join("; ", reasons))
                    .append(")");
        }
        if (reachedLimit) {
            msg.append(" (batch limit reached; more rows remain)");
        }
        return msg.toString();
    }

    private static String dryRunMessage(long candidates, long runLimit) {
        if (candidates > runLimit) {
            return "Dry run: " + candidates + " ItemBatch row(s) are eligible; one live run moves up to "
                    + runLimit;
        }
        return "Dry run: " + candidates + " ItemBatch row(s) would be archived";
    }

    private static String excludedReason(long excluded) {
        return excluded + " still referenced by bill items, user holds, child stock, stock history, "
                + "archived stock history, prices, or medication records, or already in ITEMBATCHARCHIVE";
    }

    /**
     * Calls {@link ItemBatchArchivalBatchTx#archiveBatchDetailed} and retries up to
     * {@value #MAX_RETRIES} times on MySQL lock wait timeout (error 1205).
     * Since {@code ItemBatchArchivalService} runs NOT_SUPPORTED, each retry
     * goes through the EJB proxy so {@code REQUIRES_NEW} is honoured afresh.
     */
    private BatchArchiveOutcome archiveBatchWithRetry(ArchivalSchema schema, List<Long> ids) {
        RuntimeException lastEx = null;
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                return itemBatchBatchTx.archiveBatchDetailed(schema, ids);
            } catch (RuntimeException ex) {
                // The container wraps a failure of the REQUIRES_NEW bean in EJBException,
                // so look through the causes instead of catching one exception type.
                if (!isLockTimeout(ex)) {
                    throw ex;
                }
                lastEx = ex;
                if (attempt < MAX_RETRIES) {
                    LOGGER.log(Level.WARNING,
                            "ItemBatch archival batch lock timeout (attempt {0}/{1}), retrying in {2}ms",
                            new Object[]{attempt, MAX_RETRIES, RETRY_SLEEP_MS});
                    try {
                        Thread.sleep(RETRY_SLEEP_MS);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw ex;
                    }
                }
            }
        }
        throw lastEx;
    }

    /**
     * Fire-and-forget async wrapper for live archive runs.
     */
    @Asynchronous
    public void archiveAsync(Date cutoff, int batchSize, int maxBatches) {
        Date requestedAt = new Date();
        long candidates;
        try {
            candidates = countOlderThan(cutoff);
        } catch (Exception ex) {
            // Publish a live error result so the page shows it and the Run guard clears at once.
            LOGGER.log(Level.SEVERE, "Async ItemBatch archival count failed", ex);
            tracker.finish(new ArchiveResult(false, 0, 0, 0, false,
                    requestedAt, new Date(), "Error: " + ex.getMessage()));
            return;
        }
        tracker.start(candidates, maxBatches);
        try {
            ArchiveResult result = archive(cutoff, batchSize, maxBatches, false,
                    moved -> tracker.recordBatch(moved));
            tracker.finish(result);
        } catch (Exception ex) {
            LOGGER.log(Level.SEVERE, "Async ItemBatch archival failed", ex);
            ArchiveResult err = new ArchiveResult(false, tracker.getCandidates(),
                    tracker.getArchivedSoFar(), tracker.getBatchesDone(), false,
                    tracker.getStartedAt(), new Date(), "Error: " + ex.getMessage());
            tracker.finish(err);
        }
    }
}
