package com.divudi.service.pharmacy;

import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.core.entity.pharmacy.Stock;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.WebUserFacade;
import com.divudi.core.facade.BillItemFinanceDetailsFacade;
import com.divudi.core.facade.PharmaceuticalBillItemFacade;
import com.divudi.core.facade.StockFacade;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.PharmacyBean;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.Asynchronous;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import java.util.logging.Level;
import java.util.logging.Logger;

@Stateless
public class StockTakeApprovalService {

    private static final Logger LOGGER = Logger.getLogger(StockTakeApprovalService.class.getName());
    @EJB
    private BillFacade billFacade;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    private BillItemFinanceDetailsFacade billItemFinanceDetailsFacade;
    @EJB
    private PharmaceuticalBillItemFacade pharmaceuticalBillItemFacade;
    @EJB
    private StockFacade stockFacade;
    @EJB
    private WebUserFacade webUserFacade;
    @EJB
    private BillNumberGenerator billNumberBean;
    @EJB
    private PharmacyBean pharmacyBean;
    @EJB
    private com.divudi.service.BillService billService;
    @EJB
    private ApprovalProgressTracker progressTracker;

    /**
     * Finds the count lines whose stock moved after the count was taken.
     * The count variance is physical minus the stock at count time, so the stock
     * at count time is (counted qty - variance). The current stock is read fresh
     * from the database. Reads only; changes nothing.
     *
     * @return null when no line moved; otherwise an error message that lists the moved lines
     */
    public String describeMovedLines(List<BillItem> items) {
        return describeMovedLines(items, false);
    }

    /**
     * Same as {@link #describeMovedLines(List)}. When countAlreadySaved is true the
     * message says the count bill was saved but not approved.
     */
    public String describeMovedLines(List<BillItem> items, boolean countAlreadySaved) {
        return describeMovedLines(items, countAlreadySaved, null);
    }

    /**
     * Same as {@link #describeMovedLines(List, boolean)}. extraMoved lists more moved
     * lines found by the caller (ticked rows not in the snapshot, not yet bill lines);
     * they are added to the message (#26990).
     */
    public String describeMovedLines(List<BillItem> items, boolean countAlreadySaved, List<String> extraMoved) {
        List<String> moved = new ArrayList<>();
        if (extraMoved != null) {
            moved.addAll(extraMoved);
        }
        collectMovedLines(items, moved);
        if (moved.isEmpty()) {
            return null;
        }
        if (countAlreadySaved) {
            return "Cannot approve. Stock moved after the count for " + moved.size()
                    + " line(s). The count was saved but not approved. Recount these lines, then approve again: "
                    + String.join("; ", moved);
        }
        return "Cannot approve. Stock moved after the count for " + moved.size()
                + " line(s). Nothing was changed. Recount these lines, then approve again: "
                + String.join("; ", moved);
    }

    /**
     * A stock row counted on more than one line is refused when any of its lines
     * has a variance; several lines that all have zero variance post nothing (#26990).
     */
    static boolean isDuplicateCountedStock(int totalLines, int varianceLines) {
        return totalLines > 1 && varianceLines > 0;
    }

    /**
     * Adds the moved count lines to the list.
     */
    private void collectMovedLines(List<BillItem> items, List<String> moved) {
        if (items == null || items.isEmpty()) {
            return;
        }
        Map<Long, List<BillItem>> linesByStockId = new java.util.LinkedHashMap<>();
        Map<Long, Integer> countedLinesByStockId = new java.util.LinkedHashMap<>();
        Map<Long, Integer> varianceLinesByStockId = new java.util.HashMap<>();
        for (BillItem bi : items) {
            if (bi == null || bi.getQty() == null) {
                continue;
            }
            Long stockId = stockIdOf(bi);
            if (stockId == null) {
                continue;
            }
            countedLinesByStockId.merge(stockId, 1, Integer::sum);
            if (round4(bi.getAdjustedValue()) == 0) {
                continue;
            }
            varianceLinesByStockId.merge(stockId, 1, Integer::sum);
            linesByStockId.computeIfAbsent(stockId, k -> new ArrayList<>()).add(bi);
        }
        List<Long> duplicateIds = new ArrayList<>();
        for (Map.Entry<Long, Integer> e : countedLinesByStockId.entrySet()) {
            if (isDuplicateCountedStock(e.getValue(), varianceLinesByStockId.getOrDefault(e.getKey(), 0))) {
                duplicateIds.add(e.getKey());
            }
        }
        if (linesByStockId.isEmpty() && duplicateIds.isEmpty()) {
            return;
        }
        java.util.Set<Long> idSet = new java.util.LinkedHashSet<>(linesByStockId.keySet());
        idSet.addAll(duplicateIds);
        List<Long> ids = new ArrayList<>(idSet);
        Map<Long, Double> currentByStockId = new HashMap<>();
        Map<Long, String> labelByStockId = new HashMap<>();
        java.util.Set<Long> presentIds = new java.util.HashSet<>();
        for (int from = 0; from < ids.size(); from += 500) {
            List<Long> chunk = ids.subList(from, Math.min(ids.size(), from + 500));
            Map<String, Object> params = new HashMap<>();
            params.put("ids", chunk);
            List<Object[]> rows = stockFacade.findObjectsArrayByJpql(
                    "select s.id, s.stock, s.itemBatch.batchNo, s.itemBatch.item.name from Stock s where s.id in :ids", params, null);
            for (Object[] row : rows) {
                Long id = (Long) row[0];
                currentByStockId.put(id,
                        row[1] == null ? null : round4(((Number) row[1]).doubleValue()));
                presentIds.add(id);
                String name = row[3] != null ? row[3].toString() : "Unknown item";
                String batch = row[2] != null ? " (batch " + row[2] + ")" : "";
                labelByStockId.put(id, name + batch);
            }
        }
        for (Long id : duplicateIds) {
            String label = labelByStockId.getOrDefault(id, "stock id " + id);
            moved.add(label + ": counted on more than one line");
        }
        for (Map.Entry<Long, List<BillItem>> e : linesByStockId.entrySet()) {
            Long id = e.getKey();
            String label = labelByStockId.getOrDefault(id, "stock id " + id);
            for (BillItem bi : e.getValue()) {
                if (!presentIds.contains(id)) {
                    moved.add(label + ": stock no longer exists");
                    continue;
                }
                Double currentValue = currentByStockId.get(id);
                // A null stock quantity is read as the snapshot did: COALESCE(s.stock, referenced item qty).
                double current = currentValue != null ? currentValue
                        : (bi.getReferanceBillItem() != null && bi.getReferanceBillItem().getQty() != null
                        ? round4(bi.getReferanceBillItem().getQty()) : 0.0);
                double snapshot = round4(bi.getQty() - bi.getAdjustedValue());
                if (Math.abs(current - snapshot) > 0.0005) {
                    moved.add(label + ": stock at upload " + snapshot + ", stock now " + current);
                }
            }
        }
    }

    /**
     * Reads the stock id of a count line without creating a new PharmaceuticalBillItem.
     * The referenced snapshot line is used first, then the line's own stock.
     */
    private static Long stockIdOf(BillItem bi) {
        Stock stock = null;
        BillItem ref = bi.getReferanceBillItem();
        if (ref != null) {
            PharmaceuticalBillItem refPbi = ref.getPharmaceuticalBillItemIfPresent();
            if (refPbi != null) {
                stock = refPbi.getStock();
            }
        }
        if (stock == null) {
            PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItemIfPresent();
            if (pbi != null) {
                stock = pbi.getStock();
            }
        }
        return stock == null ? null : stock.getId();
    }

    private static double round4(double v) {
        return com.divudi.core.util.CommonFunctions.round(v, 4);
    }

    /**
     * Claims a saved physical count for approval (#26990). Reads the bill with a
     * row lock (SELECT ... FOR UPDATE), so a second approver waits until this
     * claim commits and then sees the count as approved. Stamps the approver
     * and the approval time in the same transaction.
     *
     * @return the claimed bill, read fresh from the database; null when the
     * count is not pending any more (approved, cancelled or retired)
     */
    public Bill claimPendingCountForApproval(Long physicalCountBillId, WebUser approver, Date approvedAt) {
        if (physicalCountBillId == null) {
            return null;
        }
        Bill locked = billFacade.findWithLock(physicalCountBillId);
        if (locked == null || locked.getApproveAt() != null || locked.isCancelled() || locked.isRetired()) {
            return null;
        }
        String superseded = describeSupersededLines(locked);
        if (superseded != null) {
            throw new StockTakeApprovalRefusedException(superseded);
        }
        locked.setApproveUser(approver);
        locked.setApproveAt(approvedAt);
        return locked;
    }

    /**
     * Finds the lines of a saved count whose stock row was adjusted by a stock-take
     * approval after the count was saved (#26990). Such a count is superseded. It
     * stays ineligible even if the stock quantity matches the count again. Reads only.
     *
     * @return null when no line was superseded; otherwise the refusal message
     */
    String describeSupersededLines(Bill count) {
        if (count == null || count.getCreatedAt() == null || count.getBillItems() == null) {
            return null;
        }
        java.util.Set<Long> idSet = new java.util.LinkedHashSet<>();
        for (BillItem bi : count.getBillItems()) {
            if (bi == null || round4(bi.getAdjustedValue()) == 0) {
                continue;
            }
            Long stockId = stockIdOf(bi);
            if (stockId != null) {
                idSet.add(stockId);
            }
        }
        if (idSet.isEmpty()) {
            return null;
        }
        List<Long> ids = new ArrayList<>(idSet);
        long superseded = 0;
        for (int from = 0; from < ids.size(); from += 500) {
            Map<String, Object> params = new HashMap<>();
            params.put("bt", BillType.PharmacyStockAdjustmentBill);
            params.put("since", count.getCreatedAt());
            params.put("ids", ids.subList(from, Math.min(ids.size(), from + 500)));
            // Order by when the stock was posted (the stock history row), not by when
            // the adjustment header was created: a header can predate its stock posting.
            Long n = billFacade.countByJpql("select count(sh) from StockHistory sh"
                    + " where sh.retired=false and sh.createdAt>:since"
                    + " and sh.pbItem.billItem.bill.billType=:bt and sh.pbItem.billItem.bill.retired=false"
                    + " and sh.pbItem.billItem.bill.cancelled=false"
                    + " and sh.pbItem.stock.id in :ids", params, javax.persistence.TemporalType.TIMESTAMP);
            superseded += n == null ? 0 : n;
        }
        if (superseded == 0) {
            return null;
        }
        return "Cannot approve. A stock adjustment was posted for this stock after this count was saved."
                + " The count is out of date. Recount and upload again.";
    }

    @Asynchronous
    public void approvePhysicalCountAsync(Long physicalCountBillId, Long approverUserId, String jobId) {
        LOGGER.log(Level.INFO, "[StockTake-Async] approvePhysicalCountAsync() called. pcBillId={0}, approverId={1}, jobId={2}",
                new Object[]{physicalCountBillId, approverUserId, jobId});
        Bill physicalCountBill = billFacade.find(physicalCountBillId);
        if (physicalCountBill == null) {
            LOGGER.log(Level.WARNING, "[StockTake-Async] PhysicalCount bill not found. id={0}", physicalCountBillId);
            return;
        }
        String movedMessage = describeMovedLines(physicalCountBill.getBillItems());
        if (movedMessage != null) {
            LOGGER.log(Level.WARNING, "[StockTake-Async] Approval refused, stock moved after the count. pcBillId={0}", physicalCountBillId);
            progressTracker.fail(jobId, movedMessage);
            return;
        }
        Department dept = physicalCountBill.getDepartment();
        WebUser approver = approverUserId != null ? webUserFacade.find(approverUserId) : null;

        List<BillItem> items = physicalCountBill.getBillItems();
        int total = items == null ? 0 : items.size();
        progressTracker.start(jobId, total, "Preparing adjustment bill");

        Bill adjustmentBill = new Bill();
        adjustmentBill.setBillType(BillType.PharmacyStockAdjustmentBill);
        adjustmentBill.setBillClassType(BillClassType.BilledBill);
        adjustmentBill.setDepartment(dept);
        adjustmentBill.setInstitution(dept != null ? dept.getInstitution() : null);
        Date now = new Date();
        adjustmentBill.setBillDate(now);
        adjustmentBill.setBillTime(now);
        adjustmentBill.setCreatedAt(now);
        adjustmentBill.setCreater(approver);
        String deptId = billNumberBean.departmentBillNumberGeneratorYearlyInNewTransaction(dept, BillTypeAtomic.PHARMACY_STOCK_ADJUSTMENT_BILL);
        adjustmentBill.setDeptId(deptId);
        adjustmentBill.setInsId(deptId);
        adjustmentBill.setBillTypeAtomic(BillTypeAtomic.PHARMACY_STOCK_ADJUSTMENT_BILL);
        adjustmentBill.setFromDepartment(dept);
        adjustmentBill.setFromInstitution(dept != null ? dept.getInstitution() : null);
        adjustmentBill.setBackwardReferenceBill(physicalCountBill);
        physicalCountBill.setForwardReferenceBill(adjustmentBill);
        billFacade.create(adjustmentBill);
        LOGGER.log(Level.INFO, "[StockTake-Async] Created Adjustment bill. id={0}, deptId={1}", new Object[]{adjustmentBill.getId(), adjustmentBill.getDeptId()});

        int processed = 0;
        if (items != null) {
            for (BillItem bi : items) {
                processed++;
                progressTracker.step(jobId, processed, "Posting adjustment " + processed + "/" + total);
                if (bi == null) continue;
                double variance = bi.getAdjustedValue();
                if (variance == 0) {
                    continue;
                }
                BillItem abi = new BillItem();
                abi.setBill(adjustmentBill);
                abi.setItem(bi.getItem());
                abi.setQty(variance);
                abi.setCreatedAt(now);
                abi.setCreater(approver);
                abi.setInwardChargeType(InwardChargeType.Medicine);

                PharmaceuticalBillItem apbi = new PharmaceuticalBillItem();
                apbi.setBillItem(abi);
                apbi.setItemBatch(bi.getPharmaceuticalBillItem() != null ? bi.getPharmaceuticalBillItem().getItemBatch() : null);
                Stock stock = null;
                if (bi.getReferanceBillItem() != null && bi.getReferanceBillItem().getPharmaceuticalBillItem() != null) {
                    stock = bi.getReferanceBillItem().getPharmaceuticalBillItem().getStock();
                }
                apbi.setStock(stock);
                apbi.setQty(variance);
                if (stock != null) {
                    double before = stock.getStock();
                    double target = bi.getQty() == null ? before : bi.getQty();
                    apbi.setBeforeAdjustmentValue(before);
                    apbi.setAfterAdjustmentValue(target);
                }
                abi.setPharmaceuticalBillItem(apbi);
                billItemFacade.create(abi);
                adjustmentBill.getBillItems().add(abi);
                // Update stock at approval time and write StockHistory
                if (stock != null && dept != null) {
                    double targetQty = apbi.getAfterAdjustmentValue();
                    boolean ok = pharmacyBean.resetStock(apbi, stock, targetQty, dept);
                    if (ok) {
                        // Signed like the stock movement (#26965); saved only after the stock moved,
                        // so a line whose reset failed has no finance details for the F15 reports.
                        java.math.BigDecimal[] lineValues = billService.populateSignedStockLineFinanceDetails(abi, variance);
                        abi.getBillItemFinanceDetails().setLineGrossTotal(lineValues[2].abs());
                        abi.getBillItemFinanceDetails().setLineNetTotal(lineValues[2]);
                        billItemFinanceDetailsFacade.create(abi.getBillItemFinanceDetails());
                        billItemFacade.edit(abi);
                    }
                    LOGGER.log(Level.INFO, "[StockTake-Async] Posted adjustment line. adjItemId={0}, refItemId={1}, stockId={2}, before={3}, after={4}, variance={5}, resetOk={6}",
                            new Object[]{abi.getId(), bi.getId(), stock.getId(), apbi.getBeforeAdjustmentValue(), apbi.getAfterAdjustmentValue(), variance, ok});
                } else {
                    LOGGER.log(Level.WARNING, "[StockTake-Async] No stock/department. refItemId={0}, deptNull={1}", new Object[]{bi.getReferanceBillItem() != null ? bi.getReferanceBillItem().getId() : null, dept == null});
                }
            }
        }

        // Signed stock values and quantity for the F15 reports (#26965)
        List<BillItem> movedItems = new ArrayList<>();
        for (BillItem movedItem : adjustmentBill.getBillItems()) {
            if (movedItem.hasBillItemFinanceDetails()) {
                movedItems.add(movedItem);
            }
        }
        billService.applyStockTakeAdjustmentFinanceDetails(adjustmentBill, movedItems);

        physicalCountBill.setApproveUser(approver);
        physicalCountBill.setApproveAt(new Date());
        // Save the adjustment header with its finance totals before marking the count approved, so a stop between the two saves leaves the count unapproved (#26965).
        billFacade.edit(adjustmentBill);
        billFacade.edit(physicalCountBill);
        progressTracker.complete(jobId);
        LOGGER.log(Level.INFO, "[StockTake-Async] Approval completed. pcBillId={0}, adjBillId={1}", new Object[]{physicalCountBill.getId(), adjustmentBill.getId()});
    }
}
