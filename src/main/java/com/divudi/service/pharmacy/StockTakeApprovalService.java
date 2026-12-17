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
import java.util.List;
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

    @Asynchronous
    public void approvePhysicalCountAsync(Long physicalCountBillId, Long approverUserId, String jobId) {
        LOGGER.log(Level.INFO, "[StockTake-Async] approvePhysicalCountAsync() called. pcBillId={0}, approverId={1}, jobId={2}",
                new Object[]{physicalCountBillId, approverUserId, jobId});
        Bill physicalCountBill = billFacade.find(physicalCountBillId);
        if (physicalCountBill == null) {
            LOGGER.log(Level.WARNING, "[StockTake-Async] PhysicalCount bill not found. id={0}", physicalCountBillId);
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
