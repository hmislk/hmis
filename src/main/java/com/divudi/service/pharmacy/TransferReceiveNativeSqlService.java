/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.service.pharmacy;

import com.divudi.core.data.dto.StockAggregateResult;
import com.divudi.core.data.dto.TransferReceiveItemPrintDto;
import com.divudi.core.data.dto.TransferReceiveItemRowDto;
import com.divudi.core.data.dto.TransferReceivePrintDto;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFinanceDetails;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillItemFinanceDetails;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.pharmacy.Stock;
import com.divudi.core.entity.pharmacy.StockHistory;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Persists pharmacy transfer receive bills using native SQL for hot-path
 * operations (stock deduction from staff stock, addition to dept stock,
 * aggregates, StockHistory INSERT).
 *
 * Avoids the dominant N+1 cost in the original TransferReceiveController:
 *  - generateBillComponent() calls calculateRemainingQtyWithFreshData() per item
 *    which in turn loads all receive bills and their BillItem collections (N+1)
 *  - fillData() iterates entity graphs with lazy-loaded associations
 *  - PharmacyBean.addToStockHistory() runs 9 separate JPQL aggregate queries per item
 *
 * Two-query design:
 *  1. Load all issued items with their data in a single join query
 *  2. Load total received qty grouped by issuedBillItemId in a single aggregate query
 *  Merge in Java to determine remaining qty per item.
 */
@Stateless
public class TransferReceiveNativeSqlService {

    public static final String ISSUE_CANCELLED_MESSAGE = "This issue is cancelled. It cannot be received.";
    public static final String REQUEST_USED_MESSAGE = "This receive request was already used. Please go back to the list.";
    public static final String REQUEST_NOT_FINALIZED_MESSAGE = "This receive request is not finalized. Please go back to the list.";
    public static final String OVER_RECEIVE_MESSAGE = "More units than the issue has left. Please open the receive again.";

    private static final Logger LOGGER = Logger.getLogger(TransferReceiveNativeSqlService.class.getName());

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    // Cached resolved table names (cross-deployment case safety via INFORMATION_SCHEMA).
    // Static: the pre-checks, which run outside a transaction, then fill them for
    // every pooled instance, so no lookup read comes before the locks in settle().
    private static volatile String tStockHistory = null;
    private static volatile String tStock = null;
    private static volatile String tItemBatch = null;
    private static volatile String tDepartment = null;
    private static volatile String tBill = null;
    private static volatile String tBillItem = null;
    private static volatile String tPharmBillItem = null;
    private static volatile String tItem = null;

    // -----------------------------------------------------------------------
    // Public API
    // -----------------------------------------------------------------------

    /**
     * Loads issued items for the native receive UI.
     * Returns only items with remaining qty greater than zero (tolerance 0.001).
     *
     * Uses a two-query approach to avoid N+1:
     *   Query 1 - Load all issued items with their batch/item data via a single JOIN
     *   Query 2 - Load total received units grouped by issuedBillItemId (all non-cancelled receives)
     * Then merges in Java to compute remaining quantities.
     *
     * @param issuedBillId   the ID of the PharmacyTransferIssue bill
     * @param byPurchaseRate if true, use purchase rate as transfer rate
     * @param byCostRate     if true, use cost rate as transfer rate (ignored if byPurchaseRate)
     * @return list of item rows with remaining qty greater than zero, in bill item order
     */
    @TransactionAttribute(TransactionAttributeType.SUPPORTS)
    public List<TransferReceiveItemRowDto> loadIssuedItemsForReceive(
            long issuedBillId, boolean byPurchaseRate, boolean byCostRate) {

        // Query 1: Load all issued items with their batch and item data
        // pbi.staffStock_ID is the transit stock incremented during issue (what receive deducts from).
        // pbi.stock_ID is the Stores dept stock that was already deducted during issue (now empty).
        // COALESCE(ib.dateOfExpire, pbi.doe): item-batch expiry is authoritative; pbi.doe is the
        // fallback for when the batch column is null.
        String sql1 = "SELECT"
                + " bi.ID, bi.qty, bi.netValue, bi.rate, bi.netRate, bi.searialNo,"
                + " pbi.staffStock_ID, pbi.itemBatch_ID, pbi.qty AS pbiQty,"
                + " ib.batchNo, COALESCE(ib.dateOfExpire, pbi.doe) AS dateOfExpire, ib.purcahseRate, ib.retailsaleRate,"
                + " ib.wholesaleRate, COALESCE(ib.costRate, 0) AS costRate,"
                + " i.ID AS itemId, i.name AS itemName, COALESCE(i.code, '') AS itemCode,"
                + " i.DTYPE AS itemDtype, COALESCE(i.dblValue, 1) AS dblValue,"
                + " i.departmentType AS departmentType"
                + " FROM " + billItemTable() + " bi"
                + " JOIN " + pharmBillItemTable() + " pbi ON pbi.billItem_ID = bi.ID"
                + " JOIN " + itemBatchTable() + " ib ON ib.ID = pbi.itemBatch_ID"
                + " JOIN " + itemTable() + " i ON i.ID = ib.item_ID"
                + " WHERE bi.bill_ID = ?"
                + " AND (bi.retired IS NULL OR bi.retired = 0)"
                + " ORDER BY bi.ID";

        // Query 2: Total received units per issued bill item ID (all non-cancelled receive bills)
        String sql2 = "SELECT rbi.referanceBillItem_ID, SUM(ABS(rpbi.qty))"
                + " FROM " + billTable() + " rb"
                + " JOIN " + billItemTable() + " rbi ON rbi.bill_ID = rb.ID"
                + " JOIN " + pharmBillItemTable() + " rpbi ON rpbi.billItem_ID = rbi.ID"
                + " WHERE rb.backwardReferenceBill_ID = ?"
                + " AND rb.billType = 'PharmacyTransferReceive'"
                + " AND rb.DTYPE != 'CancelledBill'"
                + " AND (rb.cancelled IS NULL OR rb.cancelled = 0)"
                + " AND (rbi.retired IS NULL OR rbi.retired = 0)"
                + " GROUP BY rbi.referanceBillItem_ID";

        @SuppressWarnings("unchecked")
        List<Object[]> issuedRows = em.createNativeQuery(sql1)
                .setParameter(1, issuedBillId)
                .getResultList();

        @SuppressWarnings("unchecked")
        List<Object[]> receivedRows = em.createNativeQuery(sql2)
                .setParameter(1, issuedBillId)
                .getResultList();

        // Build received map: issuedBillItemId -> totalReceivedUnits
        Map<Long, Double> receivedMap = new HashMap<>();
        for (Object[] r : receivedRows) {
            if (r[0] != null && r[1] != null) {
                receivedMap.put(((Number) r[0]).longValue(), ((Number) r[1]).doubleValue());
            }
        }

        // Build DTO list
        List<TransferReceiveItemRowDto> result = new ArrayList<>();
        int serial = 1;

        for (Object[] row : issuedRows) {
            // row[0]=bi.ID, row[1]=bi.qty(packs), row[2]=bi.netValue, row[3]=bi.rate,
            // row[4]=bi.netRate, row[5]=bi.searialNo,
            // row[6]=pbi.staffStock_ID, row[7]=pbi.itemBatch_ID, row[8]=pbi.qty(units in stock),
            // row[9]=ib.batchNo, row[10]=COALESCE(ib.dateOfExpire,pbi.doe), row[11]=ib.purcahseRate,
            // row[12]=ib.retailsaleRate, row[13]=ib.wholesaleRate, row[14]=ib.costRate,
            // row[15]=i.ID, row[16]=i.name, row[17]=i.code, row[18]=i.DTYPE, row[19]=i.dblValue,
            // row[20]=i.departmentType

            long biId = ((Number) row[0]).longValue();

            // pbi.qty holds units as a negative value (issue direction); take abs
            double issuedUnits = Math.abs(toDouble(row[8]));
            double alreadyReceived = receivedMap.getOrDefault(biId, 0.0);
            double remaining = issuedUnits - alreadyReceived;

            if (remaining <= 0.001) {
                continue; // fully received — skip
            }

            String dtype = row[18] != null ? row[18].toString() : "";
            double dblValue = toDouble(row[19]);
            // Ampp and Vmpp items have units per pack stored in dblValue
            double unitsPerPack = (("Ampp".equals(dtype) || "Vmpp".equals(dtype)) && dblValue > 0)
                    ? dblValue : 1.0;

            double purchaseRate = toDouble(row[11]);
            double retailRate = toDouble(row[12]);
            double wholesaleRate = toDouble(row[13]);
            double costRate = toDouble(row[14]);

            BigDecimal grossRate;
            if (byPurchaseRate) {
                grossRate = BigDecimal.valueOf(purchaseRate);
            } else if (byCostRate) {
                grossRate = BigDecimal.valueOf(costRate);
            } else {
                grossRate = BigDecimal.valueOf(retailRate); // default: retail
            }
            // grossRate is per unit; scale to per pack for UI display and totals
            grossRate = grossRate.multiply(BigDecimal.valueOf(unitsPerPack));

            double remainingPacks = remaining / (unitsPerPack > 0 ? unitsPerPack : 1.0);
            // rate/netRate displayed per pack
            double ratePerPack = grossRate.doubleValue();

            TransferReceiveItemRowDto dto = new TransferReceiveItemRowDto();
            dto.setSerialNo(serial++);
            dto.setIssuedBillItemId(biId);
            dto.setStaffStockId(row[6] != null ? ((Number) row[6]).longValue() : null);
            dto.setItemBatchId(((Number) row[7]).longValue());
            dto.setItemId(((Number) row[15]).longValue());
            dto.setAmpItemId(((Number) row[15]).longValue()); // may be refined by controller for Ampp items
            dto.setItemName(row[16] != null ? row[16].toString() : "");
            dto.setItemCode(row[17] != null ? row[17].toString() : "");
            dto.setDepartmentType(row[20] != null ? row[20].toString() : null);
            dto.setBatchNo(row[9] != null ? row[9].toString() : "");
            dto.setDateOfExpire(toDate(row[10]));
            dto.setUnitsPerPack(unitsPerPack);
            dto.setPurchaseRate(purchaseRate);
            dto.setRetailRate(retailRate);
            dto.setWholesaleRate(wholesaleRate);
            dto.setCostRate(costRate);
            dto.setBatchRetailRate(retailRate);
            dto.setBatchPurchaseRate(purchaseRate);
            dto.setBatchWholesaleRate(wholesaleRate);
            dto.setBatchCostRate(costRate > 0 ? costRate : null);
            dto.setGrossRate(grossRate);
            dto.setRate(ratePerPack);
            dto.setNetRate(ratePerPack);
            dto.setIssuedQty(issuedUnits);
            dto.setRemainingUnits(remaining);
            dto.setReceivingQty(BigDecimal.valueOf(remainingPacks));
            // value = abs(grossRate × remainingPacks) — positive display value
            dto.setValue(grossRate.multiply(BigDecimal.valueOf(remainingPacks)).abs().doubleValue());
            result.add(dto);
        }
        return result;
    }

    /**
     * True when the issue bill is cancelled, retired or missing. Reads the row
     * from the database, not the cache. This is for early checks only: it takes
     * no lock, so it cannot replace the check inside settle().
     */
    @TransactionAttribute(TransactionAttributeType.SUPPORTS)
    public boolean isIssueCancelled(long issuedBillId) {
        return isIssueRowCancelled(issuedBillId, "");
    }

    /**
     * Locks the issue bill row until the caller's transaction ends, so that a
     * receive settle and a cancel of the same issue run one after the other.
     * A cancel must call this before any other read or write of its
     * transaction; then the receive count below sees every committed receive.
     *
     * @return the reason why the issue cannot be cancelled, or null
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public String lockIssueForCancel(long issuedBillId) {
        if (isIssueRowCancelled(issuedBillId, " FOR UPDATE")) {
            return "This transfer issue is already cancelled.";
        }
        // A plain read on purpose: locking the receive rows here could deadlock with a receive cancel.
        List<?> receives = em.createNativeQuery(
                "SELECT ID FROM " + billTable()
                + " WHERE backwardReferenceBill_ID = ? AND billTypeAtomic = 'PHARMACY_RECEIVE'"
                + " AND (cancelled IS NULL OR cancelled = 0)"
                + " AND (retired IS NULL OR retired = 0)")
                .setParameter(1, issuedBillId)
                .getResultList();
        if (!receives.isEmpty()) {
            return "This transfer issue has been received at the destination and cannot be cancelled.";
        }
        return null;
    }

    private boolean isIssueRowCancelled(long issuedBillId, String lockClause) {
        List<?> flags = em.createNativeQuery(
                "SELECT CASE WHEN (cancelled = 1 OR retired = 1) THEN 1 ELSE 0 END"
                + " FROM " + billTable() + " WHERE ID = ?" + lockClause)
                .setParameter(1, issuedBillId)
                .getResultList();
        return flags.isEmpty() || TransferIssueNativeSqlService.isSqlFlagTrue(flags.get(0));
    }

    /**
     * Checks that each item's source stock (staffStockId) holds at least the
     * units being requested before settlement begins, and flags any line
     * whose staffStockId is missing entirely.
     *
     * A null staffStockId on a positive-qty line means the issue-side line
     * never actually moved stock to a porter (see #22938) - previously this
     * was silently skipped here, which let settle() credit the receiving
     * department with stock while deducting nothing from anywhere, since
     * settle() only guards the deduction step, not the dept-stock credit
     * (see #22951). Flag it instead so the user gets a clear error before
     * any phantom stock is created.
     *
     * Returns a list of human-readable error strings — one per stock row that
     * would go negative, plus one per line with a missing staffStockId. An
     * empty list means all stocks are sufficient and correctly linked.
     *
     * Call this before settle() so the user gets a clear message rather than
     * a mid-transaction RuntimeException.
     */
    @TransactionAttribute(TransactionAttributeType.SUPPORTS)
    public List<String> checkSourceStockSufficiency(List<TransferReceiveItemRowDto> items) {
        List<String> errors = new ArrayList<>();
        if (items == null || items.isEmpty()) {
            return errors;
        }

        // Aggregate required units by source stock ID
        // (same stock row could appear in multiple items if batches share a stock entry)
        Map<Long, Double> requiredByStock = new HashMap<>();
        Map<Long, String> labelByStock = new HashMap<>();
        for (TransferReceiveItemRowDto item : items) {
            if (item.getReceivingQty() == null
                    || item.getReceivingQty().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            if (item.getStaffStockId() == null) {
                errors.add(item.getItemName() + " (batch " + item.getBatchNo() + "): "
                        + "was never actually transferred out by the issuing department "
                        + "(no stock movement found for it), even though the transfer note "
                        + "lists it. Please check the original Transfer Issue before retrying "
                        + "this receive.");
                continue;
            }
            double units = item.getReceivingQty().doubleValue() * item.getUnitsPerPack();
            long sid = item.getStaffStockId();
            requiredByStock.merge(sid, units, Double::sum);
            labelByStock.putIfAbsent(sid, item.getItemName() + " (batch " + item.getBatchNo() + ")");
        }

        for (Map.Entry<Long, Double> entry : requiredByStock.entrySet()) {
            long stockId = entry.getKey();
            double required = entry.getValue();
            double available = fetchStockQty(stockId);
            if (available < required - 0.001) {
                errors.add("Insufficient source stock — " + labelByStock.get(stockId)
                        + ": needs " + required
                        + " units, only " + available + " available in source stock");
            }
        }
        return errors;
    }

    /**
     * Settles the transfer receive using native SQL for stock operations and BillItem inserts.
     * Replicates the logic from TransferReceiveController.settle() and fillData().
     *
     * Steps:
     *  1. Persist bill header via JPA (correct DTYPE + IDENTITY PK)
     *  2. Native INSERT BillItem + PharmaceuticalBillItem per item
     *  3. Deduct from staff stock, find/create dept stock, add to dept stock
     *  4. Compute aggregates + INSERT StockHistory
     *  5. Evict L2 cache
     *  6. Finance details via JPA (BillItemFinanceDetails + BillFinanceDetails)
     *  7. Update bill totals
     *  8. Link backwardReferenceBill; try to insert forwardReferenceBills join row
     *  9. Update fullyIssued on the issued bill if all items received
     * 10. Build and return TransferReceivePrintDto (caller enriches dept/institution fields)
     *
     * @param bill              pre-populated BilledBill with type, dates, parties set by controller
     * @param items             row DTOs from the UI; items with zero or null receivingQty, or a
     *                          missing staffStockId, are skipped (the controller should already
     *                          have blocked a missing staffStockId via
     *                          {@link #checkSourceStockSufficiency} — this filter is
     *                          defense-in-depth so a bypassed pre-check can never result in
     *                          phantom stock at the destination, see #22951)
     * @param receivingDeptId   ID of the receiving department (for stock creation)
     * @param receivingInstId   ID of the receiving institution (for stock history aggregates)
     * @return partial print DTO populated with financial totals and line items
     * @throws TransferIssueConflictException if the issue is cancelled, or a line
     *                          asks for more than the issue line has left; nothing
     *                          is written
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public TransferReceivePrintDto settle(
            Bill bill,
            List<TransferReceiveItemRowDto> items,
            long receivingDeptId,
            long receivingInstId) {
        return settle(bill, items, receivingDeptId, receivingInstId, null);
    }

    /**
     * Same as {@link #settle(Bill, List, long, long)}, for the approval of a
     * saved receive request. The request (PHARMACY_RECEIVE_PRE bill) is checked
     * and retired in this transaction, so that the receive and the retirement
     * both happen or neither does.
     *
     * Lock order: issue row, request row, count of earlier receives, then the
     * first write. The two locking reads do not open a read snapshot, so the
     * count that follows sees every receive committed before the issue lock was
     * given. The count itself takes no lock on the receive rows, because a
     * receive cancel holds those while it updates the issue row.
     *
     * @param preBillId ID of the saved request, or null when there is none
     * @throws TransferIssueConflictException also if the request is missing,
     *                  already used, of another issue or not finalized
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public TransferReceivePrintDto settle(
            Bill bill,
            List<TransferReceiveItemRowDto> items,
            long receivingDeptId,
            long receivingInstId,
            Long preBillId) {

        long t0 = System.currentTimeMillis();

        // Filter to items with positive receivingQty and a real staffStockId before
        // persisting anything. A null staffStockId here means the deduction step
        // below would be silently skipped while the dept-stock credit step still ran
        // unconditionally, fabricating stock at the destination (see #22951).
        List<TransferReceiveItemRowDto> itemsToProcess = new ArrayList<>();
        for (TransferReceiveItemRowDto item : items) {
            BigDecimal rqty = item.getReceivingQty();
            if (rqty != null && rqty.compareTo(BigDecimal.ZERO) > 0 && item.getStaffStockId() != null) {
                itemsToProcess.add(item);
            }
        }

        if (itemsToProcess.isEmpty()) {
            LOGGER.log(Level.WARNING, "[TRNativeSettle] No items with positive qty — rejecting before persist");
            throw new RuntimeException("Nothing to receive — all quantities are zero.");
        }

        // Locked before the first write, and held until commit: an issue cancel
        // takes the same lock, so it cannot run beside this receive.
        Bill issue = bill.getBackwardReferenceBill();
        if (issue == null || issue.getId() == null || isIssueRowCancelled(issue.getId(), " FOR UPDATE")) {
            throw new TransferIssueConflictException(ISSUE_CANCELLED_MESSAGE);
        }
        if (preBillId != null) {
            lockReceiveRequest(preBillId, issue.getId());
        }
        refuseOverReceiving(issue.getId(), itemsToProcess);
        if (preBillId != null) {
            retireReceiveRequest(preBillId, bill.getCreater().getId());
        }

        // Step 1: Persist bill header via JPA
        bill.setBillItems(null);
        em.persist(bill);
        em.flush();
        long billId = bill.getId();

        LOGGER.log(Level.INFO, "[TRNativeSettle] Bill header persisted id={0} ms={1}",
                new Object[]{billId, System.currentTimeMillis() - t0});

        Date now = new Date();
        long createrId = (bill.getCreater() != null && bill.getCreater().getId() != null)
                ? bill.getCreater().getId() : 0L;

        // Step 2: Native INSERT BillItem + PharmaceuticalBillItem
        long[] processedBiIds = new long[itemsToProcess.size()];
        long[] processedPbIds = new long[itemsToProcess.size()];

        for (int i = 0; i < itemsToProcess.size(); i++) {
            TransferReceiveItemRowDto item = itemsToProcess.get(i);
            double packs = item.getReceivingQty().doubleValue();
            double units = packs * item.getUnitsPerPack();
            BigDecimal grossRate = item.getGrossRate() != null ? item.getGrossRate() : BigDecimal.ZERO;
            // netValue = -(grossRate * packs) — negative for receive bill (money going out)
            double netValue = grossRate.multiply(BigDecimal.valueOf(packs)).negate().doubleValue();

            em.createNativeQuery(
                "INSERT INTO " + billItemTable()
                + " (bill_ID, item_ID, qty, descreption, netValue, grossValue, rate, netRate,"
                + " createdAt, creater_ID, retired, refunded, billItemRefunded,"
                + " consideredForCosting, inwardChargeType,"
                + " referanceBillItem_ID)"
                + " VALUES (?,?,?,?,?,?,?,?,?,?,0,0,0,1,'Medicine',?)")
                .setParameter(1, billId)
                .setParameter(2, item.getItemId())
                .setParameter(3, packs)
                .setParameter(4, item.getItemName())
                .setParameter(5, netValue)
                .setParameter(6, netValue)
                .setParameter(7, grossRate.doubleValue())
                .setParameter(8, grossRate.doubleValue())
                .setParameter(9, new Timestamp(now.getTime()))
                .setParameter(10, createrId)
                .setParameter(11, item.getIssuedBillItemId())
                .executeUpdate();
            processedBiIds[i] = ((Number) em.createNativeQuery("SELECT LAST_INSERT_ID()").getSingleResult()).longValue();

            em.createNativeQuery(
                "INSERT INTO " + pharmBillItemTable()
                + " (billItem_ID, itemBatch_ID, stock_ID, qty, stringValue,"
                + " costRate, purchaseRate, retailRate, wholesaleRate, doe, staffStock_ID)"
                + " VALUES (?,?,?,?,?,?,?,?,?,?,?)")
                .setParameter(1, processedBiIds[i])
                .setParameter(2, item.getItemBatchId())
                .setParameter(3, item.getStaffStockId()) // initially staff stock; updated after add-to-dept
                .setParameter(4, units)
                .setParameter(5, item.getItemName())
                .setParameter(6, item.getCostRate())
                .setParameter(7, item.getPurchaseRate())
                .setParameter(8, item.getRetailRate())
                .setParameter(9, item.getWholesaleRate())
                .setParameter(10, item.getDateOfExpire() != null
                        ? new Timestamp(item.getDateOfExpire().getTime()) : null)
                .setParameter(11, item.getStaffStockId()) // porter stock taken from; a receive cancel gives it back there
                .executeUpdate();
            processedPbIds[i] = ((Number) em.createNativeQuery("SELECT LAST_INSERT_ID()").getSingleResult()).longValue();
        }

        LOGGER.log(Level.INFO, "[TRNativeSettle] BillItem+PBI inserted ms={0}", System.currentTimeMillis() - t0);

        // Step 3 + 4: Stock operations and StockHistory per item
        for (int i = 0; i < itemsToProcess.size(); i++) {
            TransferReceiveItemRowDto item = itemsToProcess.get(i);
            double packs = item.getReceivingQty().doubleValue();
            double units = packs * item.getUnitsPerPack();

            // 3a. Deduct from staff stock (atomic — throws if insufficient).
            // itemsToProcess is already filtered to staffStockId != null above; the null
            // check here is just defense-in-depth against a future caller of this method
            // that skips that filter.
            if (item.getStaffStockId() != null) {
                deductStock(item.getStaffStockId(), units);
            }

            // 3b. Find or create dept stock and add qty
            long deptStockId = findOrCreateDeptStock(receivingDeptId, item.getItemBatchId(), units);

            // 3c. Update PharmaceuticalBillItem.stock_ID to point to the dept stock
            em.createNativeQuery("UPDATE " + pharmBillItemTable() + " SET stock_ID=? WHERE ID=?")
                .setParameter(1, deptStockId)
                .setParameter(2, processedPbIds[i])
                .executeUpdate();

            // 3d. Compute post-addition stock qty and aggregates
            double postAddQty = fetchStockQty(deptStockId);
            long ampItemId = (item.getAmpItemId() != null) ? item.getAmpItemId() : item.getItemId();

            StockAggregateResult agg = computeAggregates(
                    item.getItemId(), ampItemId, item.getItemBatchId(), receivingDeptId, receivingInstId,
                    postAddQty,
                    item.getBatchRetailRate(), item.getBatchPurchaseRate(),
                    item.getBatchCostRate() != null ? item.getBatchCostRate() : item.getBatchPurchaseRate());

            insertStockHistory(processedPbIds[i], item, agg, ampItemId,
                    item.getItemBatchId(), receivingDeptId, receivingInstId);
        }

        // Step 5: Evict L2 cache for natively written tables
        javax.persistence.Cache cache = em.getEntityManagerFactory().getCache();
        cache.evict(StockHistory.class);
        cache.evict(Stock.class);
        cache.evict(BillItem.class);
        cache.evict(Bill.class);

        LOGGER.log(Level.INFO, "[TRNativeSettle] Stock ops + history done ms={0}", System.currentTimeMillis() - t0);

        // Step 6: Finance details via JPA
        double[] totals = insertFinanceDetails(billId, processedBiIds, processedPbIds, itemsToProcess);
        // totals: [absNetTotal, totalCostValue, totalPurchaseValue, totalRetailSaleValue, totalWholesaleValue]

        // Step 7: Update bill-level totals (negative for transfer receive)
        double netTotal = -totals[0]; // negative
        em.createNativeQuery("UPDATE " + billTable() + " SET total=?, netTotal=? WHERE ID=?")
                .setParameter(1, netTotal)
                .setParameter(2, netTotal)
                .setParameter(3, billId)
                .executeUpdate();

        // Step 8: Link backwardReferenceBill, referenceBill (both directions), and forwardReferenceBills
        if (bill.getBackwardReferenceBill() != null && bill.getBackwardReferenceBill().getId() != null) {
            long issuedBillId = bill.getBackwardReferenceBill().getId();

            // The Received column on pharmacy_transfer_issued_list joins on the receive
            // bill's referenceBill_ID (see SearchController.fetchReceivedBillsForIssuedIds).
            // The regular TransferReceiveController.settle path sets both sides — mirror
            // that here so fast-receive bills also appear in the Received column.
            em.createNativeQuery("UPDATE " + billTable()
                    + " SET backwardReferenceBill_ID=?, referenceBill_ID=? WHERE ID=?")
                    .setParameter(1, issuedBillId)
                    .setParameter(2, issuedBillId)
                    .setParameter(3, billId)
                    .executeUpdate();

            em.createNativeQuery("UPDATE " + billTable() + " SET referenceBill_ID=? WHERE ID=?")
                    .setParameter(1, billId)
                    .setParameter(2, issuedBillId)
                    .executeUpdate();

            // Bill.forwardReferenceBills is mappedBy backwardReferenceBill, so the
            // backwardReferenceBill_ID set above is the link; there is no join table (#24807).

            // Step 9: Update fullyIssued if all items are now received
            updateFullyIssuedIfComplete(issuedBillId,
                    (bill.getCreater() != null && bill.getCreater().getId() != null)
                            ? bill.getCreater().getId() : null);
        }

        // The bill was persisted with billItems nulled because the items are inserted
        // natively, so the in-memory entity claims it has none — and Bill.getBillItems()
        // hands out an empty list rather than a lazy one. Anything that later merges this
        // instance writes that empty collection into the shared cache, so every subsequent
        // read of the bill shows a bill with no items. Issue #22511, same cause as #22506.
        // Refreshing rebuilds the lazy collection from the rows just written, and also picks
        // up the totals and reference links updated above.
        em.refresh(bill);

        LOGGER.log(Level.INFO, "[TRNativeSettle] DONE items={0} ms={1}",
                new Object[]{itemsToProcess.size(), System.currentTimeMillis() - t0});

        // Step 10: Build and return print DTO (caller fills dept/institution/issue fields)
        TransferReceivePrintDto printDto = new TransferReceivePrintDto();
        printDto.setReceiveNo(bill.getDeptId());
        printDto.setReceivedAt(bill.getCreatedAt());
        printDto.setNetTotal(Math.abs(netTotal));
        printDto.setTotalCostValue(totals[1]);
        printDto.setTotalPurchaseValue(totals[2]);
        printDto.setTotalRetailSaleValue(totals[3]);
        printDto.setTotalWholesaleValue(totals[4]);
        printDto.setComments(bill.getComments());

        printDto.setItems(buildPrintItems(itemsToProcess));
        return printDto;
    }

    /**
     * Converts receive rows into print rows (receiving qty, rate and value per
     * line). Rows with no receiving qty are printed with zero, so callers that
     * only want received lines must filter first.
     */
    public List<TransferReceiveItemPrintDto> buildPrintItems(List<TransferReceiveItemRowDto> itemsToProcess) {
        List<TransferReceiveItemPrintDto> printItems = new ArrayList<>();
        for (int i = 0; i < itemsToProcess.size(); i++) {
            TransferReceiveItemRowDto src = itemsToProcess.get(i);
            TransferReceiveItemPrintDto pi = new TransferReceiveItemPrintDto();
            pi.setSerialNo(src.getSerialNo());
            pi.setItemName(src.getItemName());
            pi.setItemCode(src.getItemCode());
            pi.setBatchNo(src.getBatchNo());
            pi.setDateOfExpire(src.getDateOfExpire());
            double packs = src.getReceivingQty() != null ? src.getReceivingQty().doubleValue() : 0;
            double units = packs * src.getUnitsPerPack();
            pi.setQty(packs);
            pi.setQtyInUnits(units);
            pi.setIssuedQty(src.getIssuedQty());
            BigDecimal grossRate = src.getGrossRate() != null ? src.getGrossRate() : BigDecimal.ZERO;
            double ratePerPack = grossRate.doubleValue();
            pi.setRate(ratePerPack);
            pi.setNetRate(ratePerPack);
            double lineNetValue = grossRate.multiply(BigDecimal.valueOf(packs)).doubleValue();
            pi.setNetValue(lineNetValue);
            pi.setPurchaseRate(src.getPurchaseRate());
            pi.setRetailRate(src.getRetailRate());
            pi.setCostRate(src.getCostRate());
            BigDecimal qtyByUnits = BigDecimal.valueOf(units);
            pi.setValueAtPurchaseRate(BigDecimal.valueOf(src.getPurchaseRate()).multiply(qtyByUnits));
            pi.setValueAtRetailRate(BigDecimal.valueOf(src.getRetailRate()).multiply(qtyByUnits));
            pi.setLineGrossTotal(grossRate.multiply(BigDecimal.valueOf(packs)));
            printItems.add(pi);
        }
        return printItems;
    }

    /**
     * Loads a TransferReceivePrintDto from an existing settled receive bill.
     * Used by BillSearch to display the print view without triggering the
     * full entity-graph load (loadBillDetails) path.
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public TransferReceivePrintDto loadPrintDtoByBillId(long billId) {
        Bill bill = em.find(Bill.class, billId);
        if (bill == null) {
            return null;
        }

        TransferReceivePrintDto dto = new TransferReceivePrintDto();
        dto.setReceiveNo(safeStr(bill.getDeptId()));
        dto.setReceivedAt(bill.getCreatedAt());
        dto.setComments(safeStr(bill.getComments()));
        dto.setNetTotal(Math.abs(bill.getNetTotal()));

        Department dept = bill.getDepartment() != null ? bill.getDepartment() : bill.getToDepartment();
        if (dept != null) {
            dto.setToDepartmentName(safeStr(dept.getName()));
            dto.setDepartmentPrintingName(dept.getPrintingName() != null
                    ? dept.getPrintingName() : safeStr(dept.getName()));
            dto.setDepartmentAddress(safeStr(dept.getAddress()));
            dto.setDepartmentPhone1(safeStr(dept.getTelephone1()));
            dto.setDepartmentPhone2(safeStr(dept.getTelephone2()));
            dto.setDepartmentFax(safeStr(dept.getFax()));
            dto.setDepartmentEmail(safeStr(dept.getEmail()));
            String phones = safeStr(dept.getTelephone1());
            String p2 = safeStr(dept.getTelephone2());
            if (!p2.isEmpty()) phones += " / " + p2;
            dto.setInstitutionPhone(phones);
            Institution inst = dept.getInstitution();
            if (inst != null) {
                dto.setInstitutionName(safeStr(inst.getName()));
                dto.setInstitutionAddress(safeStr(inst.getAddress()));
                dto.setInstitutionFax(safeStr(inst.getFax()));
                dto.setInstitutionEmail(safeStr(inst.getEmail()));
            }
        }

        if (bill.getCreater() != null) {
            dto.setReceivedByName(bill.getCreater().getWebUserPerson() != null
                    ? safeStr(bill.getCreater().getWebUserPerson().getName()) : "");
            dto.setReceivedByStaffCode(bill.getCreater().getStaff() != null
                    ? safeStr(bill.getCreater().getStaff().getCode()) : "");
        }

        if (bill.getApproveUser() != null) {
            dto.setApprovedByName(bill.getApproveUser().getWebUserPerson() != null
                    ? safeStr(bill.getApproveUser().getWebUserPerson().getName()) : "");
            dto.setApprovedAt(bill.getApproveAt());
        }

        Bill issueBill = bill.getBackwardReferenceBill();
        if (issueBill != null) {
            dto.setIssueNo(safeStr(issueBill.getDeptId()));
            dto.setIssuedAt(issueBill.getCreatedAt());
            dto.setIssuedNetTotal(Math.abs(issueBill.getNetTotal()));
            Department fromDept = issueBill.getFromDepartment() != null
                    ? issueBill.getFromDepartment() : issueBill.getDepartment();
            if (fromDept != null) {
                dto.setFromDepartmentName(safeStr(fromDept.getName()));
            }
            if (issueBill.getCreater() != null) {
                dto.setIssuedByName(issueBill.getCreater().getWebUserPerson() != null
                        ? safeStr(issueBill.getCreater().getWebUserPerson().getName()) : "");
            }
            if (issueBill.getToStaff() != null && issueBill.getToStaff().getPerson() != null) {
                dto.setTransporterName(safeStr(issueBill.getToStaff().getPerson().getNameWithTitle()));
            }
        }

        String sql = "SELECT COALESCE(bi.searialNo, 0), i.name, COALESCE(i.code, ''),"
                + " ib.batchNo, COALESCE(ib.dateOfExpire, pbi.doe) AS dateOfExpire,"
                + " ABS(bi.qty) AS qty, ABS(pbi.qty) AS qtyInUnits,"
                + " ABS(bi.rate) AS rate, ABS(bi.netValue) AS netValue,"
                + " COALESCE(ib.purcahseRate, 0), COALESCE(ib.retailsaleRate, 0),"
                + " COALESCE(ib.costRate, 0)"
                + " FROM " + billItemTable() + " bi"
                + " JOIN " + pharmBillItemTable() + " pbi ON pbi.billItem_ID = bi.ID"
                + " JOIN " + itemBatchTable() + " ib ON ib.ID = pbi.itemBatch_ID"
                + " JOIN " + itemTable() + " i ON i.ID = bi.item_ID"
                + " WHERE bi.bill_ID = ? AND (bi.retired IS NULL OR bi.retired = 0)"
                + " ORDER BY COALESCE(bi.searialNo, 0), bi.ID";

        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery(sql)
                .setParameter(1, billId)
                .getResultList();

        List<TransferReceiveItemPrintDto> items = new ArrayList<>();
        int serial = 1;
        for (Object[] row : rows) {
            TransferReceiveItemPrintDto item = new TransferReceiveItemPrintDto();
            item.setSerialNo(serial++);
            item.setItemName(row[1] != null ? row[1].toString() : "");
            item.setItemCode(row[2] != null ? row[2].toString() : "");
            item.setBatchNo(row[3] != null ? row[3].toString() : "");
            item.setDateOfExpire(toDate(row[4]));
            double qty    = toDouble(row[5]);
            double units  = toDouble(row[6]);
            double rate   = toDouble(row[7]);
            double net    = toDouble(row[8]);
            double prRate = toDouble(row[9]);
            double rrRate = toDouble(row[10]);
            double crRate = toDouble(row[11]);
            item.setQty(qty);
            item.setQtyInUnits(units);
            item.setRate(rate);
            item.setNetRate(rate);
            item.setNetValue(net);
            item.setPurchaseRate(prRate);
            item.setRetailRate(rrRate);
            item.setCostRate(crRate);
            BigDecimal unitsBd = BigDecimal.valueOf(units);
            item.setValueAtPurchaseRate(BigDecimal.valueOf(prRate).multiply(unitsBd));
            item.setValueAtRetailRate(BigDecimal.valueOf(rrRate).multiply(unitsBd));
            item.setLineGrossTotal(BigDecimal.valueOf(rate).multiply(BigDecimal.valueOf(qty)));
            items.add(item);
        }
        dto.setItems(items);
        return dto;
    }

    private static String safeStr(String s) {
        return s != null ? s : "";
    }

    // -----------------------------------------------------------------------
    // fullyIssued update
    // -----------------------------------------------------------------------

    // -----------------------------------------------------------------------
    // Public check methods
    // -----------------------------------------------------------------------

    /**
     * Returns true if all items of the given issued bill have been fully received
     * (no remaining qty greater than 0.001 tolerance).
     * Single native SQL query — avoids N+1 entity graph loading.
     */
    @TransactionAttribute(TransactionAttributeType.SUPPORTS)
    public boolean isAlreadyReceived(long issuedBillId) {
        String sql = "SELECT"
                + " COALESCE(SUM(ABS(pbi.qty)), 0) AS totalIssued,"
                + " COALESCE((SELECT SUM(ABS(rpbi.qty))"
                + "   FROM " + billTable() + " rb"
                + "   JOIN " + billItemTable() + " rbi ON rbi.bill_ID = rb.ID"
                + "   JOIN " + pharmBillItemTable() + " rpbi ON rpbi.billItem_ID = rbi.ID"
                + "   WHERE rb.backwardReferenceBill_ID = ?"
                + "   AND rb.billType = 'PharmacyTransferReceive'"
                + "   AND rb.DTYPE != 'CancelledBill'"
                + "   AND (rb.cancelled IS NULL OR rb.cancelled = 0)"
                + "   AND (rbi.retired IS NULL OR rbi.retired = 0)), 0) AS totalReceived"
                + " FROM " + billItemTable() + " bi"
                + " JOIN " + pharmBillItemTable() + " pbi ON pbi.billItem_ID = bi.ID"
                + " WHERE bi.bill_ID = ? AND (bi.retired IS NULL OR bi.retired = 0)";

        Object[] row = (Object[]) em.createNativeQuery(sql)
                .setParameter(1, issuedBillId)
                .setParameter(2, issuedBillId)
                .getSingleResult();

        double totalIssued = toDouble(row[0]);
        double totalReceived = toDouble(row[1]);

        if (totalIssued <= 0) {
            return false;
        }
        return totalReceived >= totalIssued - 0.001;
    }

    /**
     * Checks whether all issued items are now fully received and, if so,
     * sets fullyIssued=1 on the issued bill via a single UPDATE.
     */
    private void updateFullyIssuedIfComplete(long issuedBillId, Long updaterId) {
        String sql = "SELECT"
                + " SUM(ABS(pbi.qty)) AS totalIssued,"
                + " COALESCE((SELECT SUM(ABS(rpbi.qty))"
                + "   FROM " + billTable() + " rb"
                + "   JOIN " + billItemTable() + " rbi ON rbi.bill_ID = rb.ID"
                + "   JOIN " + pharmBillItemTable() + " rpbi ON rpbi.billItem_ID = rbi.ID"
                + "   WHERE rb.backwardReferenceBill_ID = ?"
                + "   AND rb.billType = 'PharmacyTransferReceive'"
                + "   AND rb.DTYPE != 'CancelledBill'"
                + "   AND (rb.cancelled IS NULL OR rb.cancelled = 0)"
                + "   AND (rbi.retired IS NULL OR rbi.retired = 0)), 0) AS totalReceived"
                + " FROM " + billItemTable() + " bi"
                + " JOIN " + pharmBillItemTable() + " pbi ON pbi.billItem_ID = bi.ID"
                + " WHERE bi.bill_ID = ?"
                + " AND (bi.retired IS NULL OR bi.retired = 0)";

        Object[] row = (Object[]) em.createNativeQuery(sql)
                .setParameter(1, issuedBillId)
                .setParameter(2, issuedBillId)
                .getSingleResult();

        double totalIssued = toDouble(row[0]);
        double totalReceived = toDouble(row[1]);

        if (totalIssued > 0 && totalReceived >= totalIssued - 0.001) {
            String updateSql = "UPDATE " + billTable()
                    + " SET fullyIssued=1, fullyIssuedAt=NOW()"
                    + (updaterId != null ? ", fullyIssuedBy_ID=" + updaterId : "")
                    + " WHERE ID=? AND (fullyIssued IS NULL OR fullyIssued=0)";
            em.createNativeQuery(updateSql)
                    .setParameter(1, issuedBillId)
                    .executeUpdate();
        }
    }

    // -----------------------------------------------------------------------
    // Stock deduction and addition
    // -----------------------------------------------------------------------

    // -----------------------------------------------------------------------
    // Checks under the issue lock
    // -----------------------------------------------------------------------

    /**
     * Locks the saved receive request and refuses it unless it is a live,
     * finalized request of this issue. "Finalized" means checkedBy is set, as on
     * the issued list.
     */
    private void lockReceiveRequest(long preBillId, long issuedBillId) {
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery(
                "SELECT billTypeAtomic, retired, cancelled, backwardReferenceBill_ID, checkedBy_ID"
                + " FROM " + billTable() + " WHERE ID = ? FOR UPDATE")
                .setParameter(1, preBillId)
                .getResultList();
        Object[] r = rows.isEmpty() ? null : rows.get(0);
        if (r == null
                || r[0] == null || !"PHARMACY_RECEIVE_PRE".equals(r[0].toString())
                || TransferIssueNativeSqlService.isSqlFlagTrue(r[1])
                || TransferIssueNativeSqlService.isSqlFlagTrue(r[2])
                || r[3] == null || ((Number) r[3]).longValue() != issuedBillId) {
            throw new TransferIssueConflictException(REQUEST_USED_MESSAGE);
        }
        if (r[4] == null) {
            throw new TransferIssueConflictException(REQUEST_NOT_FINALIZED_MESSAGE);
        }
    }

    private void retireReceiveRequest(long preBillId, long retirerId) {
        int updated = em.createNativeQuery("UPDATE " + billTable()
                + " SET retired=1, retiredAt=NOW(), retirer_ID=? WHERE ID=? AND retired=0")
                .setParameter(1, retirerId)
                .setParameter(2, preBillId)
                .executeUpdate();
        if (updated != 1) {
            throw new TransferIssueConflictException(REQUEST_USED_MESSAGE);
        }
    }

    /**
     * Refuses the whole receive when any issue line would get more units than it
     * was issued with. Counted per issue line, so two lines of the same item and
     * separate batches stay independent. Call only while the issue row is locked.
     */
    private void refuseOverReceiving(long issuedBillId, List<TransferReceiveItemRowDto> items) {
        String issuedSql = "SELECT bi.ID, ABS(pbi.qty)"
                + " FROM " + billItemTable() + " bi"
                + " JOIN " + pharmBillItemTable() + " pbi ON pbi.billItem_ID = bi.ID"
                + " WHERE bi.bill_ID = ? AND (bi.retired IS NULL OR bi.retired = 0)";
        String receivedSql = "SELECT rbi.referanceBillItem_ID, SUM(ABS(rpbi.qty))"
                + " FROM " + billTable() + " rb"
                + " JOIN " + billItemTable() + " rbi ON rbi.bill_ID = rb.ID"
                + " JOIN " + pharmBillItemTable() + " rpbi ON rpbi.billItem_ID = rbi.ID"
                + " WHERE rb.backwardReferenceBill_ID = ?"
                + " AND rb.billTypeAtomic = 'PHARMACY_RECEIVE'"
                + " AND (rb.cancelled IS NULL OR rb.cancelled = 0)"
                + " AND (rb.retired IS NULL OR rb.retired = 0)"
                + " AND (rbi.retired IS NULL OR rbi.retired = 0)"
                + " GROUP BY rbi.referanceBillItem_ID";

        Map<Long, Double> issued = unitsByIssueLine(issuedSql, issuedBillId);
        Map<Long, Double> received = unitsByIssueLine(receivedSql, issuedBillId);

        Map<Long, Double> requested = new HashMap<>();
        for (TransferReceiveItemRowDto item : items) {
            requested.merge(item.getIssuedBillItemId(),
                    item.getReceivingQty().doubleValue() * item.getUnitsPerPack(), Double::sum);
        }
        for (Map.Entry<Long, Double> line : requested.entrySet()) {
            double total = received.getOrDefault(line.getKey(), 0.0) + line.getValue();
            if (total > issued.getOrDefault(line.getKey(), 0.0) + 0.001) {
                throw new TransferIssueConflictException(OVER_RECEIVE_MESSAGE);
            }
        }
    }

    private Map<Long, Double> unitsByIssueLine(String sql, long issuedBillId) {
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery(sql)
                .setParameter(1, issuedBillId)
                .getResultList();
        Map<Long, Double> units = new HashMap<>();
        for (Object[] r : rows) {
            if (r[0] != null) {
                units.merge(((Number) r[0]).longValue(), toDouble(r[1]), Double::sum);
            }
        }
        return units;
    }

    /**
     * Atomically deducts qty from the given stock row.
     * Throws RuntimeException if the stock is insufficient.
     */
    private void deductStock(long stockId, double qty) {
        int updated = em.createNativeQuery(
                "UPDATE " + stockTable() + " SET stock=stock-? WHERE ID=? AND stock>=?")
                .setParameter(1, qty)
                .setParameter(2, stockId)
                .setParameter(3, qty)
                .executeUpdate();
        if (updated == 0) {
            throw new RuntimeException(
                    "Insufficient stock for stock ID " + stockId + " (requested qty=" + qty + ")");
        }
    }

    /**
     * Finds an existing (non-retired) stock record for the given department + itemBatch,
     * adds qty to it, and returns its ID.
     * If no record exists, creates one with the given qty and returns the new ID.
     *
     * Note: in a concurrent environment two threads could both reach the INSERT branch.
     * The SELECT is done first (optimistic) and MySQL's IDENTITY guarantees the caller
     * always gets a valid ID.  A UNIQUE KEY on (department_ID, itemBatch_ID) is the
     * proper long-term fix but is out of scope for this service.
     */
    private long findOrCreateDeptStock(long deptId, long itemBatchId, double addQty) {
        @SuppressWarnings("unchecked")
        List<Object> found = em.createNativeQuery(
                "SELECT ID FROM " + stockTable()
                + " WHERE department_ID=? AND itemBatch_ID=?"
                + " AND (retired IS NULL OR retired=0) LIMIT 1")
                .setParameter(1, deptId)
                .setParameter(2, itemBatchId)
                .getResultList();

        if (!found.isEmpty()) {
            long stockId = ((Number) found.get(0)).longValue();
            em.createNativeQuery("UPDATE " + stockTable() + " SET stock=stock+? WHERE ID=?")
                    .setParameter(1, addQty)
                    .setParameter(2, stockId)
                    .executeUpdate();
            return stockId;
        } else {
            em.createNativeQuery(
                "INSERT INTO " + stockTable()
                + " (department_ID, itemBatch_ID, stock, retired)"
                + " VALUES (?,?,?,0)")
                .setParameter(1, deptId)
                .setParameter(2, itemBatchId)
                .setParameter(3, addQty)
                .executeUpdate();
            return ((Number) em.createNativeQuery("SELECT LAST_INSERT_ID()").getSingleResult()).longValue();
        }
    }

    private double fetchStockQty(long stockId) {
        Object result = em.createNativeQuery(
                "SELECT stock FROM " + stockTable() + " WHERE ID=?")
                .setParameter(1, stockId)
                .getSingleResult();
        return result == null ? 0.0 : ((Number) result).doubleValue();
    }

    // -----------------------------------------------------------------------
    // Aggregate computation (2 queries per item, replacing 9 JPQL calls)
    // -----------------------------------------------------------------------

    private StockAggregateResult computeAggregates(
            long itemId, long ampItemId, long itemBatchId,
            long departmentId, long institutionId,
            double postAddStockQty,
            double retailRate, double purchaseRate, double costRate) {

        StockAggregateResult r = new StockAggregateResult();
        r.setStockQty(postAddStockQty);

        String batchSql =
            "SELECT"
            + "  SUM(CASE WHEN d.institution_ID = ? THEN s.stock ELSE 0 END) AS instBatchQty,"
            + "  SUM(s.stock) AS totalBatchQty"
            + " FROM " + stockTable() + " s"
            + " JOIN " + departmentTable() + " d ON s.department_ID = d.ID"
            + " WHERE s.itemBatch_ID = ?";

        Object[] batchRow = (Object[]) em.createNativeQuery(batchSql)
                .setParameter(1, institutionId)
                .setParameter(2, itemBatchId)
                .getSingleResult();

        double instBatchQty  = batchRow[0] == null ? 0.0 : ((Number) batchRow[0]).doubleValue();
        double totalBatchQty = batchRow[1] == null ? 0.0 : ((Number) batchRow[1]).doubleValue();

        r.setInstitutionBatchQty(instBatchQty);
        r.setTotalBatchQty(totalBatchQty);
        r.setInstitutionBatchStockValueAtPurchaseRate(instBatchQty * purchaseRate);
        r.setTotalBatchStockValueAtPurchaseRate(totalBatchQty * purchaseRate);
        r.setInstitutionBatchStockValueAtSaleRate(instBatchQty * retailRate);
        r.setTotalBatchStockValueAtSaleRate(totalBatchQty * retailRate);
        r.setInstitutionBatchStockValueAtCostRate(instBatchQty * costRate);
        r.setTotalBatchStockValueAtCostRate(totalBatchQty * costRate);

        String itemSql =
            "SELECT"
            + "  SUM(CASE WHEN s.department_ID = ? THEN s.stock ELSE 0 END) AS deptItemQty,"
            + "  SUM(CASE WHEN d.institution_ID = ? THEN s.stock ELSE 0 END) AS instItemQty,"
            + "  SUM(s.stock) AS totalItemQty,"
            + "  SUM(CASE WHEN s.department_ID = ? THEN COALESCE(ib.purcahseRate,0)*s.stock ELSE 0 END) AS deptItemPurchVal,"
            + "  SUM(CASE WHEN d.institution_ID = ? THEN COALESCE(ib.purcahseRate,0)*s.stock ELSE 0 END) AS instItemPurchVal,"
            + "  SUM(COALESCE(ib.purcahseRate,0)*s.stock) AS totalItemPurchVal,"
            + "  SUM(CASE WHEN s.department_ID = ? THEN COALESCE(ib.costRate,0)*s.stock ELSE 0 END) AS deptItemCostVal,"
            + "  SUM(CASE WHEN d.institution_ID = ? THEN COALESCE(ib.costRate,0)*s.stock ELSE 0 END) AS instItemCostVal,"
            + "  SUM(COALESCE(ib.costRate,0)*s.stock) AS totalItemCostVal,"
            + "  SUM(CASE WHEN s.department_ID = ? THEN COALESCE(ib.retailsaleRate,0)*s.stock ELSE 0 END) AS deptItemRetailVal,"
            + "  SUM(CASE WHEN d.institution_ID = ? THEN COALESCE(ib.retailsaleRate,0)*s.stock ELSE 0 END) AS instItemRetailVal,"
            + "  SUM(COALESCE(ib.retailsaleRate,0)*s.stock) AS totalItemRetailVal"
            + " FROM " + stockTable() + " s"
            + " JOIN " + itemBatchTable() + " ib ON s.itemBatch_ID = ib.ID"
            + " JOIN " + departmentTable() + " d ON s.department_ID = d.ID"
            + " WHERE ib.item_ID = ?";

        Object[] itemRow = (Object[]) em.createNativeQuery(itemSql)
                .setParameter(1, departmentId)
                .setParameter(2, institutionId)
                .setParameter(3, departmentId)
                .setParameter(4, institutionId)
                .setParameter(5, departmentId)
                .setParameter(6, institutionId)
                .setParameter(7, departmentId)
                .setParameter(8, institutionId)
                .setParameter(9, itemId)
                .getSingleResult();

        r.setDepartmentItemStock(toDouble(itemRow[0]));
        r.setInstitutionItemStock(toDouble(itemRow[1]));
        r.setTotalItemStock(toDouble(itemRow[2]));
        r.setItemStockValueAtPurchaseRate(toDouble(itemRow[3]));
        r.setInstitutionItemStockValueAtPurchaseRate(toDouble(itemRow[4]));
        r.setTotalItemStockValueAtPurchaseRate(toDouble(itemRow[5]));
        r.setItemStockValueAtCostRate(toDouble(itemRow[6]));
        r.setInstitutionItemStockValueAtCostRate(toDouble(itemRow[7]));
        r.setTotalItemStockValueAtCostRate(toDouble(itemRow[8]));
        r.setItemStockValueAtSaleRate(toDouble(itemRow[9]));
        r.setInstitutionItemStockValueAtSaleRate(toDouble(itemRow[10]));
        r.setTotalItemStockValueAtSaleRate(toDouble(itemRow[11]));

        return r;
    }

    private static double toDouble(Object o) {
        return o == null ? 0.0 : ((Number) o).doubleValue();
    }

    /**
     * Converts a raw JDBC date/time object to java.util.Date.
     * Handles java.sql.Timestamp, java.sql.Date, java.util.Date, and the
     * Java 8 time types (LocalDateTime, LocalDate) returned by MySQL Connector/J 8.x
     * when useLegacyDatetimeCode=false.
     */
    private static Date toDate(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof java.sql.Timestamp) {
            return new Date(((java.sql.Timestamp) o).getTime());
        }
        if (o instanceof java.sql.Date) {
            return new Date(((java.sql.Date) o).getTime());
        }
        if (o instanceof Date) {
            return (Date) o;
        }
        if (o instanceof java.time.LocalDateTime) {
            return Date.from(((java.time.LocalDateTime) o)
                    .atZone(java.time.ZoneId.systemDefault()).toInstant());
        }
        if (o instanceof java.time.LocalDate) {
            return Date.from(((java.time.LocalDate) o)
                    .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant());
        }
        return new Date();
    }

    // -----------------------------------------------------------------------
    // StockHistory native INSERT
    // -----------------------------------------------------------------------

    private void insertStockHistory(long pbId, TransferReceiveItemRowDto item, StockAggregateResult agg,
                                    long ampItemId, long itemBatchId, long departmentId, long institutionId) {
        Date now = new Date();
        Calendar cal = Calendar.getInstance();

        em.createNativeQuery(
            "INSERT INTO " + stockHistoryTable()
            + " (pbItem_ID, itemBatch_ID, institution_ID, department_ID, item_ID,"
            + " retailRate, wholesaleRate, purchaseRate, costRate,"
            + " stockAt, fromDate, createdAt,"
            + " stockQty, instituionBatchQty, totalBatchQty,"
            + " itemStock, institutionItemStock, totalItemStock,"
            + " stockSaleValue, stockPurchaseValue, stockCostValue,"
            + " institutionBatchStockValueAtSaleRate, totalBatchStockValueAtSaleRate,"
            + " institutionBatchStockValueAtPurchaseRate, totalBatchStockValueAtPurchaseRate,"
            + " institutionBatchStockValueAtCostRate, totalBatchStockValueAtCostRate,"
            + " itemStockValueAtSaleRate, institutionItemStockValueAtSaleRate, totalItemStockValueAtSaleRate,"
            + " itemStockValueAtPurchaseRate, institutionItemStockValueAtPurchaseRate, totalItemStockValueAtPurchaseRate,"
            + " itemStockValueAtCostRate, institutionItemStockValueAtCostRate, totalItemStockValueAtCostRate,"
            + " hxYear, hxMonth, hxDate, hxWeek,"
            + " retired)"
            + " VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,0)")
            .setParameter(1, pbId)
            .setParameter(2, itemBatchId)
            .setParameter(3, institutionId)
            .setParameter(4, departmentId)
            .setParameter(5, ampItemId)
            .setParameter(6, item.getBatchRetailRate())
            .setParameter(7, item.getBatchWholesaleRate())
            .setParameter(8, item.getBatchPurchaseRate())
            .setParameter(9, item.getBatchCostRate() != null ? item.getBatchCostRate() : item.getBatchPurchaseRate())
            .setParameter(10, new java.sql.Date(now.getTime()))
            .setParameter(11, new Timestamp(now.getTime()))
            .setParameter(12, new Timestamp(now.getTime()))
            .setParameter(13, agg.getStockQty())
            .setParameter(14, agg.getInstitutionBatchQty())
            .setParameter(15, agg.getTotalBatchQty())
            .setParameter(16, agg.getDepartmentItemStock())
            .setParameter(17, agg.getInstitutionItemStock())
            .setParameter(18, agg.getTotalItemStock())
            .setParameter(19, agg.getStockQty() * item.getBatchRetailRate())
            .setParameter(20, agg.getStockQty() * item.getBatchPurchaseRate())
            .setParameter(21, agg.getStockQty() * (item.getBatchCostRate() != null
                    ? item.getBatchCostRate() : item.getBatchPurchaseRate()))
            .setParameter(22, agg.getInstitutionBatchStockValueAtSaleRate())
            .setParameter(23, agg.getTotalBatchStockValueAtSaleRate())
            .setParameter(24, agg.getInstitutionBatchStockValueAtPurchaseRate())
            .setParameter(25, agg.getTotalBatchStockValueAtPurchaseRate())
            .setParameter(26, agg.getInstitutionBatchStockValueAtCostRate())
            .setParameter(27, agg.getTotalBatchStockValueAtCostRate())
            .setParameter(28, agg.getItemStockValueAtSaleRate())
            .setParameter(29, agg.getInstitutionItemStockValueAtSaleRate())
            .setParameter(30, agg.getTotalItemStockValueAtSaleRate())
            .setParameter(31, agg.getItemStockValueAtPurchaseRate())
            .setParameter(32, agg.getInstitutionItemStockValueAtPurchaseRate())
            .setParameter(33, agg.getTotalItemStockValueAtPurchaseRate())
            .setParameter(34, agg.getItemStockValueAtCostRate())
            .setParameter(35, agg.getInstitutionItemStockValueAtCostRate())
            .setParameter(36, agg.getTotalItemStockValueAtCostRate())
            .setParameter(37, cal.get(Calendar.YEAR))
            .setParameter(38, cal.get(Calendar.MONTH))
            .setParameter(39, cal.get(Calendar.DATE))
            .setParameter(40, cal.get(Calendar.WEEK_OF_YEAR))
            .executeUpdate();
    }

    // -----------------------------------------------------------------------
    // Finance details (JPA IDENTITY — adapts InpatientDirectIssue version for receive)
    // -----------------------------------------------------------------------

    /**
     * Creates BillItemFinanceDetails and BillFinanceDetails rows via JPA.
     * Values are stored as negative for the receive bill (money going out),
     * except cost/purchase/retail totals which are absolute.
     *
     * @return double[] {absNetTotal, totalCostValue, totalPurchaseValue, totalRetailSaleValue, totalWholesaleValue}
     */
    private double[] insertFinanceDetails(long billId, long[] biIds, long[] pbIds,
                                          List<TransferReceiveItemRowDto> items) {
        BigDecimal totalCostValue      = BigDecimal.ZERO;
        BigDecimal totalPurchaseValue  = BigDecimal.ZERO;
        BigDecimal totalRetailSaleValue = BigDecimal.ZERO;
        BigDecimal totalWholesaleValue = BigDecimal.ZERO;
        BigDecimal totalQuantity       = BigDecimal.ZERO;
        BigDecimal billNetTotal        = BigDecimal.ZERO;

        for (int i = 0; i < items.size(); i++) {
            TransferReceiveItemRowDto item = items.get(i);

            BigDecimal packs = item.getReceivingQty();
            BigDecimal unitsPerPack = BigDecimal.valueOf(item.getUnitsPerPack() > 0 ? item.getUnitsPerPack() : 1.0);
            BigDecimal qty = packs; // qty in packs stored in BillItem
            BigDecimal qtyByUnits = packs.multiply(unitsPerPack);

            BigDecimal grossRate = item.getGrossRate() != null ? item.getGrossRate() : BigDecimal.ZERO;
            BigDecimal lineGrossTotal = grossRate.multiply(packs).negate(); // negative

            BigDecimal batchRetail    = BigDecimal.valueOf(item.getBatchRetailRate());
            BigDecimal batchPurchase  = BigDecimal.valueOf(item.getBatchPurchaseRate());
            BigDecimal batchWholesale = BigDecimal.valueOf(item.getBatchWholesaleRate());
            BigDecimal costRate       = (item.getBatchCostRate() != null && item.getBatchCostRate() > 0)
                    ? BigDecimal.valueOf(item.getBatchCostRate())
                    : batchPurchase;

            BigDecimal itemCostValue      = costRate.multiply(qtyByUnits);
            BigDecimal itemRetailValue    = batchRetail.multiply(qtyByUnits);
            BigDecimal itemPurchaseValue  = batchPurchase.multiply(qtyByUnits);
            BigDecimal itemWholesaleValue = batchWholesale.multiply(qtyByUnits);

            BillItemFinanceDetails bifd = new BillItemFinanceDetails();
            bifd.setBillItem(em.getReference(BillItem.class, biIds[i]));
            bifd.setCreatedAt(new Date());

            bifd.setLineNetRate(grossRate);
            bifd.setGrossRate(grossRate);
            bifd.setLineGrossRate(grossRate);
            bifd.setBillCostRate(BigDecimal.ZERO);
            bifd.setTotalCostRate(costRate);
            bifd.setLineCostRate(costRate);
            bifd.setCostRate(costRate);
            bifd.setPurchaseRate(BigDecimal.valueOf(item.getPurchaseRate()));
            bifd.setRetailSaleRate(BigDecimal.valueOf(item.getRetailRate()));
            bifd.setWholesaleRate(BigDecimal.valueOf(item.getWholesaleRate()));

            bifd.setLineGrossTotal(lineGrossTotal);
            bifd.setGrossTotal(lineGrossTotal);
            bifd.setLineNetTotal(lineGrossTotal);
            bifd.setNetTotal(lineGrossTotal);

            bifd.setLineCost(itemCostValue);
            bifd.setBillCost(BigDecimal.ZERO);
            bifd.setTotalCost(itemCostValue);

            bifd.setValueAtCostRate(costRate.multiply(qtyByUnits));
            bifd.setValueAtPurchaseRate(batchPurchase.multiply(qtyByUnits));
            bifd.setValueAtRetailRate(batchRetail.multiply(qtyByUnits));
            bifd.setValueAtWholesaleRate(batchWholesale.multiply(qtyByUnits));

            bifd.setQuantity(qty);
            bifd.setQuantityByUnits(qtyByUnits);
            bifd.setTotalQuantity(qty);
            bifd.setFreeQuantity(BigDecimal.ZERO);
            bifd.setFreeQuantityByUnits(BigDecimal.ZERO);
            bifd.setUnitsPerPack(unitsPerPack);

            bifd.setLineDiscount(BigDecimal.ZERO);
            bifd.setLineExpense(BigDecimal.ZERO);
            bifd.setLineTax(BigDecimal.ZERO);
            bifd.setTotalDiscount(BigDecimal.ZERO);
            bifd.setTotalExpense(BigDecimal.ZERO);
            bifd.setTotalTax(BigDecimal.ZERO);
            bifd.setProfitMargin(BigDecimal.ZERO);

            em.persist(bifd);
            em.flush();

            // Link BillItemFinanceDetails into BillItem
            em.createNativeQuery("UPDATE " + billItemTable()
                    + " SET BILLITEMFINANCEDETAILS_ID=? WHERE ID=?")
                    .setParameter(1, bifd.getId())
                    .setParameter(2, biIds[i])
                    .executeUpdate();

            // Update PharmaceuticalBillItem with computed rate values
            em.createNativeQuery("UPDATE " + pharmBillItemTable()
                    + " SET costRate=?, costValue=?, retailValue=?, purchaseValue=? WHERE ID=?")
                    .setParameter(1, costRate.doubleValue())
                    .setParameter(2, itemCostValue.doubleValue())
                    .setParameter(3, itemRetailValue.doubleValue())
                    .setParameter(4, itemPurchaseValue.doubleValue())
                    .setParameter(5, pbIds[i])
                    .executeUpdate();

            totalCostValue       = totalCostValue.add(itemCostValue);
            totalPurchaseValue   = totalPurchaseValue.add(itemPurchaseValue);
            totalRetailSaleValue = totalRetailSaleValue.add(itemRetailValue);
            totalWholesaleValue  = totalWholesaleValue.add(itemWholesaleValue);
            totalQuantity        = totalQuantity.add(qty);
            // billNetTotal accumulates the abs net value (grossRate * packs)
            billNetTotal         = billNetTotal.add(grossRate.multiply(packs));
        }

        // BillFinanceDetails — one row per bill; netTotal stored as negative
        Bill billRef = em.getReference(Bill.class, billId);
        BillFinanceDetails bfd = new BillFinanceDetails();
        bfd.setBill(billRef);
        bfd.setCreatedAt(new Date());
        bfd.setNetTotal(billNetTotal.negate());
        bfd.setGrossTotal(billNetTotal.negate());
        // Bill-level line totals, same sign as the item lines (#25387): the
        // Transfer Receive Summary reads BillFinanceDetails.lineNetTotal.
        bfd.setLineNetTotal(billNetTotal.negate());
        bfd.setLineGrossTotal(billNetTotal.negate());
        bfd.setTotalCostValue(totalCostValue);
        bfd.setTotalPurchaseValue(totalPurchaseValue);
        bfd.setTotalRetailSaleValue(totalRetailSaleValue);
        bfd.setTotalWholesaleValue(totalWholesaleValue);
        bfd.setTotalQuantity(totalQuantity);
        bfd.setTotalFreeQuantity(BigDecimal.ZERO);
        em.persist(bfd);
        em.flush();

        em.createNativeQuery("UPDATE " + billTable() + " SET BILLFINANCEDETAILS_ID=? WHERE ID=?")
                .setParameter(1, bfd.getId())
                .setParameter(2, billId)
                .executeUpdate();

        return new double[]{
            billNetTotal.doubleValue(),        // [0] absNetTotal
            totalCostValue.doubleValue(),      // [1] totalCostValue
            totalPurchaseValue.doubleValue(),  // [2] totalPurchaseValue
            totalRetailSaleValue.doubleValue(),// [3] totalRetailSaleValue
            totalWholesaleValue.doubleValue()  // [4] totalWholesaleValue
        };
    }

    // -----------------------------------------------------------------------
    // Table name resolution (INFORMATION_SCHEMA, cached after first call)
    // -----------------------------------------------------------------------

    private String resolveTable(String upperName) {
        Object name = em.createNativeQuery(
                "SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES"
                + " WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = ? LIMIT 1")
                .setParameter(1, upperName)
                .getSingleResult();
        return name.toString();
    }

    private String stockHistoryTable() {
        if (tStockHistory == null) tStockHistory = resolveTable("STOCKHISTORY");
        return tStockHistory;
    }

    private String stockTable() {
        if (tStock == null) tStock = resolveTable("STOCK");
        return tStock;
    }

    private String itemBatchTable() {
        if (tItemBatch == null) tItemBatch = resolveTable("ITEMBATCH");
        return tItemBatch;
    }

    private String departmentTable() {
        if (tDepartment == null) tDepartment = resolveTable("DEPARTMENT");
        return tDepartment;
    }

    private String billTable() {
        if (tBill == null) tBill = resolveTable("BILL");
        return tBill;
    }

    private String billItemTable() {
        if (tBillItem == null) tBillItem = resolveTable("BILLITEM");
        return tBillItem;
    }

    private String pharmBillItemTable() {
        if (tPharmBillItem == null) tPharmBillItem = resolveTable("PHARMACEUTICALBILLITEM");
        return tPharmBillItem;
    }

    private String itemTable() {
        if (tItem == null) tItem = resolveTable("ITEM");
        return tItem;
    }
}
