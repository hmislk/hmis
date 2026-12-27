package com.divudi.service.pharmacy;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFinanceDetails;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.pharmacy.Stock;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.PharmaceuticalBillItemFacade;
import com.divudi.ejb.PharmacyBean;
import java.math.BigDecimal;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.ejb.Stateless;

/**
 * Approves a draft pharmacy transfer issue (PHARMACY_ISSUE_PRE) in ONE
 * transaction (#26389): the checked flag, the stock moves, the request line
 * updates, the finance totals, the request reference and the fully-issued flag.
 * Any failure throws {@link TransferIssueDraftApproveException} or a runtime
 * error and rolls everything back, so the draft stays unapproved.
 * <p>
 * Call it through {@code PharmacyBean.runStockSave} so the stock lock is held
 * for the whole save (#26021). The bill numbers are drawn by the caller before
 * this call: the number generators use a counter that must commit on its own.
 */
@Stateless
public class TransferIssueDraftApproveService {

    @EJB
    private BillFacade billFacade;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    private PharmaceuticalBillItemFacade pharmaceuticalBillItemFacade;
    @EJB
    private PharmacyBean pharmacyBean;

    /** What the controller needs to show after a successful approve. */
    public static class Result {

        private final Bill bill;
        private final List<BillItem> billItems;
        private final boolean requestFullyIssued;

        public Result(Bill bill, List<BillItem> billItems, boolean requestFullyIssued) {
            this.bill = bill;
            this.billItems = billItems;
            this.requestFullyIssued = requestFullyIssued;
        }

        public Bill getBill() {
            return bill;
        }

        public List<BillItem> getBillItems() {
            return billItems;
        }

        public boolean isRequestFullyIssued() {
            return requestFullyIssued;
        }
    }

    /**
     * @param draftId the draft bill id
     * @param lockedRequestId the request the caller holds the lock for; null when none
     * @param requestId the request bill to update; null when none
     * @param user the approving user
     * @param department the issuing department
     * @param deptId the bill number already drawn for the department
     * @param insId the bill number already drawn for the institution
     */
    public Result approve(Long draftId, Long lockedRequestId, Long requestId, WebUser user,
            Department department, String deptId, String insId) {
        Bill fresh = draftId == null ? null : billFacade.findWithoutCache(draftId);
        if (fresh == null || fresh.isRetired()) {
            throw new TransferIssueDraftApproveException("Draft bill not found.");
        }
        if (lockedRequestId != null && (fresh.getReferenceBill() == null
                || !lockedRequestId.equals(fresh.getReferenceBill().getId()))) {
            throw new TransferIssueDraftApproveException("The request changed while waiting. Open the request again.");
        }
        if (!fresh.isCompleted()) {
            throw new TransferIssueDraftApproveException("This draft must be finalized before it can be approved.");
        }
        if (fresh.isChecked()) {
            throw new TransferIssueDraftApproveException("This draft has already been approved.");
        }

        // Still the guard against a second approve; it rolls back with everything else.
        fresh.setChecked(true);
        fresh.setCheckeAt(new Date());
        fresh.setCheckedBy(user);
        billFacade.edit(fresh);

        Map<String, Object> params = new HashMap<>();
        params.put("bill", fresh);
        // This findByJpql overload lets a query failure reach the transaction boundary
        // (the two-argument one returns an empty list), so the approve rolls back.
        List<BillItem> freshItems = billItemFacade.findByJpql(
                "SELECT bi FROM BillItem bi WHERE bi.bill=:bill AND bi.retired=false ORDER BY bi.searialNo",
                params, new HashMap<>());
        if (freshItems == null || freshItems.isEmpty()) {
            throw new TransferIssueDraftApproveException("This draft has no items to issue. Nothing was saved.");
        }

        for (BillItem bi : freshItems) {
            if (bi.getPharmaceuticalBillItem() == null
                    || bi.getPharmaceuticalBillItem().getItemBatch() == null) {
                continue;
            }
            if (bi.getPharmaceuticalBillItem().getQty() == 0.0) {
                continue;
            }
            BillItem originalOrderItem = bi.getReferanceBillItem();
            // Qty is stored negative (stock out); deductFromStock expects positive magnitude
            double qtyToDeduct = Math.abs(bi.getPharmaceuticalBillItem().getQty());

            boolean deducted = pharmacyBean.deductFromStock(
                    bi.getPharmaceuticalBillItem().getStock(),
                    qtyToDeduct,
                    bi.getPharmaceuticalBillItem(),
                    department);
            if (!deducted) {
                String name = bi.getItem() != null ? bi.getItem().getName() : "one of the items";
                throw new TransferIssueDraftApproveException(
                        name + ": not enough stock to issue. Nothing was saved. Check the stock and try again.");
            }

            Stock staffStock = pharmacyBean.addToStock(
                    bi.getPharmaceuticalBillItem(),
                    qtyToDeduct,
                    fresh.getToStaff());
            bi.getPharmaceuticalBillItem().setStaffStock(staffStock);

            if (originalOrderItem != null) {
                BillItem freshOrderItem = billItemFacade.findWithoutCache(originalOrderItem.getId());
                Double currentIssued = freshOrderItem.getIssuedPhamaceuticalItemQty();
                double currentIssuedValue = (currentIssued != null) ? currentIssued : 0.0;
                double issuedQtyThisTime = issuedQtyThisTime(bi, qtyToDeduct);
                freshOrderItem.setIssuedPhamaceuticalItemQty(currentIssuedValue + issuedQtyThisTime);
                freshOrderItem.setRemainingQty(freshOrderItem.getRemainingQty() - issuedQtyThisTime);
                // edit, not editAndCommit: stay inside this transaction
                billItemFacade.edit(freshOrderItem);
            }
            pharmaceuticalBillItemFacade.edit(bi.getPharmaceuticalBillItem());
        }

        fresh.setDeptId(deptId);
        fresh.setInsId(insId);
        fresh.setBillTypeAtomic(BillTypeAtomic.PHARMACY_ISSUE);

        // Totals from freshItems (avoid lazy-loading the full bill collection
        // which includes CascadeType.ALL + orphanRemoval and could cause unintended deletions)
        if (fresh.getBillFinanceDetails() == null) {
            fresh.setBillFinanceDetails(new BillFinanceDetails());
        }
        double retailTotal = 0.0, purchaseTotal = 0.0, costTotal = 0.0;
        for (BillItem bi : freshItems) {
            if (bi.getPharmaceuticalBillItem() == null || bi.getPharmaceuticalBillItem().getItemBatch() == null) {
                continue;
            }
            double qty = bi.getPharmaceuticalBillItem().getQty();
            retailTotal += bi.getPharmaceuticalBillItem().getItemBatch().getRetailsaleRate() * qty;
            purchaseTotal += bi.getPharmaceuticalBillItem().getItemBatch().getPurcahseRate() * qty;
            costTotal += bi.getPharmaceuticalBillItem().getItemBatch().getCostRate() * qty;
        }
        fresh.getBillFinanceDetails().setTotalRetailSaleValue(BigDecimal.valueOf(retailTotal));
        fresh.getBillFinanceDetails().setTotalPurchaseValue(BigDecimal.valueOf(purchaseTotal));
        fresh.getBillFinanceDetails().setTotalCostValue(BigDecimal.valueOf(costTotal));
        billFacade.edit(fresh);

        boolean requestFullyIssued = false;
        // The draft's own request wins over the caller's: another tab can change the
        // session's requested bill while this draft stays tied to its request.
        Long draftRequestId = draftRequestId(draftId);
        Long targetRequestId = draftRequestId != null ? draftRequestId : requestId;
        if (targetRequestId != null) {
            Bill request = billFacade.findWithoutCache(targetRequestId);
            if (request != null) {
                request.getForwardReferenceBills().add(fresh);
                billFacade.edit(request);
                if (!request.isFullyIssued() && isAllIssued(requestItems(request))) {
                    request.setFullyIssued(true);
                    request.setFullyIssuedAt(new Date());
                    request.setFullyIssuedBy(user);
                    billFacade.edit(request);
                    requestFullyIssued = true;
                }
            }
        }
        return new Result(fresh, freshItems, requestFullyIssued);
    }

    private Long draftRequestId(Long draftId) {
        Bill draft = billFacade.find(draftId);
        if (draft == null || draft.getReferenceBill() == null) {
            return null;
        }
        return draft.getReferenceBill().getId();
    }

    private List<BillItem> requestItems(Bill request) {
        Map<String, Object> m = new HashMap<>();
        m.put("b", request);
        m.put("ret", false);
        // Throwing overload: a failed read must roll the approve back, not look like "no items".
        return billItemFacade.findByJpql(
                "select bi from BillItem bi where bi.retired=:ret and bi.bill=:b", m, new HashMap<>());
    }

    /** User-entered qty if present, otherwise the stock qty. Always positive. */
    static double issuedQtyThisTime(BillItem line, double qtyToDeduct) {
        BigDecimal entered = line.getBillItemFinanceDetails() != null
                ? line.getBillItemFinanceDetails().getQuantity() : null;
        return entered != null ? Math.abs(entered.doubleValue()) : qtyToDeduct;
    }

    /**
     * True when the request has lines and none has remaining qty above 0.001.
     * Same rule as
     * TransferIssueForRequestsController.isFullyIssued.
     */
    static boolean isAllIssued(List<BillItem> requestItems) {
        if (requestItems == null || requestItems.isEmpty()) {
            return false;
        }
        for (BillItem item : requestItems) {
            if (item.getRemainingQty() > 0.001) {
                return false;
            }
        }
        return true;
    }
}
