/*
* Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.ejb;

import com.divudi.core.data.dto.ItemRatesDTO;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.HistoryType;
import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.ItemBatchQty;
import com.divudi.core.data.StockQty;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFinanceDetails;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillItemFinanceDetails;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.IssueRateMargins;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.pharmacy.Ampp;
import com.divudi.core.entity.pharmacy.ItemBatch;
import com.divudi.core.entity.pharmacy.MeasurementUnit;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.core.entity.pharmacy.PharmaceuticalItemCategory;
import com.divudi.core.entity.pharmacy.PharmaceuticalItemType;
import com.divudi.core.entity.pharmacy.Stock;
import com.divudi.core.entity.pharmacy.StockHistory;
import com.divudi.core.entity.pharmacy.StoreItemCategory;
import com.divudi.core.entity.pharmacy.Vmp;
import com.divudi.core.entity.pharmacy.Vmpp;
import com.divudi.core.entity.pharmacy.Vtm;
import com.divudi.core.entity.pharmacy.Atm;
import com.divudi.core.entity.pharmacy.VirtualProductIngredient;
import com.divudi.core.entity.clinical.Prescription;
import com.divudi.core.facade.AmpFacade;
import com.divudi.core.facade.AmppFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFinanceDetailsFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.CategoryFacade;
import com.divudi.core.facade.IssueRateMarginsFacade;
import com.divudi.core.facade.ItemBatchFacade;
import com.divudi.core.facade.ItemFacade;
import com.divudi.core.facade.ItemsDistributorsFacade;
import com.divudi.core.facade.MeasurementUnitFacade;
import com.divudi.core.facade.PharmaceuticalBillItemFacade;
import com.divudi.core.facade.PharmaceuticalItemCategoryFacade;
import com.divudi.core.facade.PharmaceuticalItemTypeFacade;
import com.divudi.core.facade.StockFacade;
import com.divudi.core.facade.StockHistoryFacade;
import com.divudi.core.facade.StoreItemCategoryFacade;
import com.divudi.core.facade.VmpFacade;
import com.divudi.core.facade.VmppFacade;
import com.divudi.core.facade.VtmFacade;
import com.divudi.core.facade.VirtualProductIngredientFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.JsfUtil;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.ejb.Singleton;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.inject.Inject;
import javax.persistence.TemporalType;
import com.divudi.bean.common.ConfigOptionApplicationController;
import java.math.BigDecimal;

/**
 * ⚠️⚠️⚠️ CRITICAL FINANCIAL & INVENTORY MANAGEMENT BEAN ⚠️⚠️⚠️
 *
 * 🚨 WARNING TO ALL DEVELOPERS AND AI AGENTS: 🚨 This EJB contains the CORE
 * stock management methods for the entire pharmacy system. These methods handle
 * REAL MONEY and REGULATORY compliance operations.
 *
 * 🛑 PROTECTED CRITICAL METHODS - DO NOT MODIFY UNDER ANY CIRCUMSTANCE: 🛑 -
 * addToStock() - Increases stock levels (GRNs, transfers) - deductFromStock() -
 * Decreases stock levels (sales, returns, issues) - addToStockHistory() -
 * Maintains audit trails for regulatory compliance - Stock validation and error
 * handling methods
 *
 * 💰 FINANCIAL IMPACT: Changes can cause: - Inventory discrepancies costing
 * thousands of dollars - Regulatory audit failures - Patient safety issues
 * (wrong stock levels) - Financial report corruption
 *
 * 🏥 REGULATORY COMPLIANCE: Required for: - Ministry of Health audits -
 * Financial audits - Drug regulatory compliance - Hospital accreditation
 *
 * ANY modifications require senior management approval and extensive testing.
 *
 * @author Buddhika
 */
@Singleton
public class PharmacyBean {

    /**
     * Runs a save that makes several stock changes in ONE transaction, holding
     * this bean's lock for the whole save (#26021).
     * <p>
     * The stock methods of this bean hold its write lock only for each call.
     * Inside one longer transaction a save would keep the stock row locks it
     * took between those calls, so a second save could wait on a row while
     * holding this lock, and the first wait on this lock: neither finishes
     * until the database lock timeout. Holding the lock for the whole save
     * avoids that; nested calls from the same thread re-enter the lock.
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public void runStockSave(Runnable work) {
        work.run();
    }

    /**
     * Same as {@link #runStockSave(Runnable)}, for a save that returns a
     * result (#26057).
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public <T> T runStockSave(java.util.function.Supplier<T> work) {
        return work.get();
    }

    @EJB
    PharmaceuticalItemCategoryFacade PharmaceuticalItemCategoryFacade;
    @EJB
    VmppFacade vmppFacade;
    @EJB
    StockFacade stockFacade;
    @EJB
    private ItemFacade itemFacade;
    @EJB
    private AmpFacade ampFacade;
    @EJB
    private ItemBatchFacade itemBatchFacade;
    @EJB
    private PharmaceuticalBillItemFacade pharmaceuticalBillItemFacade;
    @EJB
    private ItemsDistributorsFacade itemsDistributorsFacade;
    @EJB
    private CategoryFacade categoryFacade;
    @EJB
    private BillFacade billFacade;
    @EJB
    private BillFinanceDetailsFacade billFinanceDetailsFacade;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    StockHistoryFacade stockHistoryFacade;
    @EJB
    BillNumberGenerator billNumberBean;
    @EJB
    StoreItemCategoryFacade storeItemCategoryFacade;
    @EJB
    private VtmFacade VtmFacade;
    @EJB
    private MeasurementUnitFacade measurementUnitFacade;
    @EJB
    AmppFacade amppFacade;
    @EJB
    VmpFacade vmpFacade;
    @EJB
    VirtualProductIngredientFacade virtualProductIngredientFacade;
    @EJB
    PharmaceuticalItemTypeFacade pharmaceuticalItemTypeFacade;
    @EJB
    IssueRateMarginsFacade issueRateMarginsFacade;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;

    public BillNumberGenerator getBillNumberBean() {
        return billNumberBean;
    }

    public void setBillNumberBean(BillNumberGenerator billNumberBean) {
        this.billNumberBean = billNumberBean;
    }

    public IssueRateMargins fetchIssueRateMargins(Department fromDepartment, Department toDepartment) {
        String sql;
        HashMap hm = new HashMap();
        sql = "select m from IssueRateMargins m "
                + " where m.retired=false "
                + " and m.fromDepartment=:frm "
                + " and m.toDepartment=:to";
        hm.put("frm", fromDepartment);
        hm.put("to", toDepartment);
        IssueRateMargins m = issueRateMarginsFacade.findFirstByJpql(sql, hm);
        if (m == null) {
            m = new IssueRateMargins();
            m.setCreatedAt(new Date());
            m.setFromDepartment(fromDepartment);
            m.setToDepartment(toDepartment);
            m.setAtPurchaseRate(true);
            m.setShowRates(true);
            m.setRateForConsumables(0.0);
            m.setRateForInventory(0.0);
            m.setRateForPharmaceuticals(0.0);
            issueRateMarginsFacade.create(m);
        }
        return m;
    }

// ChatGPT Contribution
    public boolean isReturnQuantityExceedingAvailableStock(PharmaceuticalBillItem item, Department department) {
        double availableStock = PharmacyBean.this.getBatchStockQty(item.getItemBatch(), department);
        double returnQty = item.getQty() + item.getFreeQty();
        return returnQty > availableStock;
    }

// ChatGPT Contribution
    public boolean isInsufficientStockForReturn(List<BillItem> billItems) {
        for (BillItem bi : billItems) {
            PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItem();
            BillItemFinanceDetails fd = bi.getBillItemFinanceDetails();

            if (pbi == null || fd == null || bi.getBill() == null || bi.getBill().getDepartment() == null) {
                continue;
            }

            boolean exceeds = isReturnQuantityExceedingAvailableStock(pbi, bi.getBill().getDepartment());

            if (exceeds) {
                return true;
            } else {
            }
        }

        return false;
    }

    public boolean isReturingMoreThanPurchased(List<BillItem> billItems) {
        boolean checkTotalQuantity = configOptionApplicationController.getBooleanValueByKey("Purchase Return by Total Quantity", false);

        for (BillItem returningBillItem : billItems) {
            if (returningBillItem == null) {
                continue;
            }

            BillItem billedBillItem = returningBillItem.getReferanceBillItem();
            if (billedBillItem == null) {
                continue;
            }

            BillItemFinanceDetails billedFd = billedBillItem.getBillItemFinanceDetails();
            if (billedFd == null) {
                continue;
            }

            BigDecimal billedQty = safe(billedFd.getQuantity());
            BigDecimal billedFreeQty = safe(billedFd.getFreeQuantity());
            BigDecimal totalReturnedQty = safe(billedFd.getReturnQuantity());
            BigDecimal totalReturnedFreeQty = safe(billedFd.getReturnFreeQuantity());

            if (checkTotalQuantity) {
                BigDecimal totalReturning = totalReturnedQty.add(totalReturnedFreeQty);
                BigDecimal totalPurchased = billedQty.add(billedFreeQty);
                if (totalReturning.compareTo(totalPurchased) > 0) {
                    return true;
                }
            } else {
                if (totalReturnedQty.compareTo(billedQty) > 0 || totalReturnedFreeQty.compareTo(billedFreeQty) > 0) {
                    return true;
                }
            }
        }

        return false;
    }

    private BigDecimal safe(BigDecimal val) {
        return val == null ? BigDecimal.ZERO : val;
    }

    private Bill createPreBill(Bill bill, WebUser user, Department department, BillNumberSuffix billNumberSuffix) {
        Bill newPre = new PreBill();
        newPre.invertQty();
        newPre.copy(bill);
        // copy() clones the original BillFinanceDetails; the caller replaces it with new ones.
        // Clear the clone so it is not saved as a row that no bill points to (#26979).
        newPre.setBillFinanceDetails(null);
        newPre.setBilledBill(bill);
        newPre.setDeptId(getBillNumberBean().institutionBillNumberGenerator(department, bill.getBillType(), BillClassType.PreBill, billNumberSuffix));
        newPre.setInsId(getBillNumberBean().institutionBillNumberGenerator(department.getInstitution(), bill.getBillType(), BillClassType.PreBill, billNumberSuffix));
        newPre.setDepartment(department);
        newPre.setInstitution(department.getInstitution());
        newPre.invertAndAssignValuesFromOtherBill(bill);
        newPre.setCreatedAt(new Date());
        newPre.setCreater(user);
        newPre.setComments("Re Add To Stock");
        newPre.setBackwardReferenceBill(bill);

        if (newPre.getId() == null) {
            getBillFacade().create(newPre);
        }
        return newPre;
    }

    private Bill createPreBillForIssueCancel(Bill bill, WebUser user, Department department, BillNumberSuffix billNumberSuffix) {
        Bill newPre = new PreBill();
        newPre.invertQty();
        newPre.copy(bill);
        // copy() clones the original BillFinanceDetails; the caller replaces it with new ones.
        // Clear the clone so it is not saved as a row that no bill points to (#26979).
        newPre.setBillFinanceDetails(null);
        newPre.setBilledBill(bill);
        newPre.setDeptId(getBillNumberBean().institutionBillNumberGenerator(department, bill.getBillType(), BillClassType.PreBill, billNumberSuffix));
        newPre.setInsId(getBillNumberBean().institutionBillNumberGenerator(department.getInstitution(), bill.getBillType(), BillClassType.PreBill, billNumberSuffix));
        newPre.setDepartment(department);
        newPre.setInstitution(department.getInstitution());
        newPre.invertAndAssignValuesFromOtherBill(bill);
        newPre.setCreatedAt(new Date());
        newPre.setCreater(user);
        newPre.setComments("Readded To Stock For Issue Bills");
        newPre.setBackwardReferenceBill(bill);

        if (newPre.getId() == null) {
            getBillFacade().create(newPre);
        }
        return newPre;
    }

    private List<BillItem> savePreBillItems(Bill bill, Bill preBill, WebUser user, Department department) {

        List<BillItem> billItems = new ArrayList<>();

        if (bill == null) {
            return billItems;
        }

        if (bill.getBillItems() == null) {
            return billItems;
        }

        for (BillItem bItem : bill.getBillItems()) {
            BillItem newBillItem = new BillItem();
            newBillItem.copy(bItem);
            newBillItem.invertValue(bItem);
            newBillItem.setBill(preBill);
            newBillItem.setReferanceBillItem(bItem);
            newBillItem.setCreatedAt(new Date());
            newBillItem.setCreater(user);

            if (newBillItem.getId() == null) {
                getBillItemFacade().create(newBillItem);
            }

            PharmaceuticalBillItem ph = new PharmaceuticalBillItem();
            ph.copy(bItem.getPharmaceuticalBillItem());
            ph.invertValue(bItem.getPharmaceuticalBillItem());
            ph.setBillItem(newBillItem);

            if (ph.getId() == null) {
                getPharmaceuticalBillItemFacade().create(ph);
            }

            newBillItem.setPharmaceuticalBillItem(ph);
            getBillItemFacade().edit(newBillItem);

            // Create finance details for the cancellation bill item
            createFinanceDetailsForCancellationBillItem(newBillItem, bItem);

            double qty = 0;
            if (bItem.getQty() != null) {
                qty = Math.abs(bItem.getQty());
            }

            addToStock(ph.getStock(), qty, ph, department);
            billItems.add(newBillItem);

        }

        return billItems;

    }

    /**
     * Creates BillItemFinanceDetails for a bill item in a cancellation/return context.
     * This method copies financial details from the original bill item and inverts values
     * to reflect the return of stock.
     *
     * @param newBillItem The newly created bill item for the cancellation bill
     * @param originalBillItem The original bill item being cancelled/returned
     */
    private void createFinanceDetailsForCancellationBillItem(BillItem newBillItem, BillItem originalBillItem) {
        if (newBillItem == null || originalBillItem == null) {
            return;
        }

        // Get the original finance details if they exist
        BillItemFinanceDetails originalFinanceDetails = originalBillItem.getBillItemFinanceDetails();

        // Create new finance details for the cancellation bill item
        BillItemFinanceDetails newFinanceDetails = new BillItemFinanceDetails();
        newFinanceDetails.setBillItem(newBillItem);

        // If original has finance details, copy and invert the values
        if (originalFinanceDetails != null) {
            // Copy and invert quantity values
            if (originalFinanceDetails.getQuantity() != null) {
                newFinanceDetails.setQuantity(originalFinanceDetails.getQuantity().negate());
            }
            if (originalFinanceDetails.getFreeQuantity() != null) {
                newFinanceDetails.setFreeQuantity(originalFinanceDetails.getFreeQuantity().negate());
            }
            if (originalFinanceDetails.getTotalQuantity() != null) {
                newFinanceDetails.setTotalQuantity(originalFinanceDetails.getTotalQuantity().negate());
            }

            // Copy rates (rates don't invert - they're unit prices)
            newFinanceDetails.setLineGrossRate(originalFinanceDetails.getLineGrossRate());
            newFinanceDetails.setBillGrossRate(originalFinanceDetails.getBillGrossRate());
            newFinanceDetails.setGrossRate(originalFinanceDetails.getGrossRate());
            newFinanceDetails.setLineNetRate(originalFinanceDetails.getLineNetRate());
            newFinanceDetails.setBillNetRate(originalFinanceDetails.getBillNetRate());
            newFinanceDetails.setNetRate(originalFinanceDetails.getNetRate());
            newFinanceDetails.setCostRate(originalFinanceDetails.getCostRate());
            newFinanceDetails.setPurchaseRate(originalFinanceDetails.getPurchaseRate());
            newFinanceDetails.setRetailSaleRate(originalFinanceDetails.getRetailSaleRate());
            newFinanceDetails.setWholesaleRate(originalFinanceDetails.getWholesaleRate());

            // Copy and invert value amounts
            if (originalFinanceDetails.getLineGrossTotal() != null) {
                newFinanceDetails.setLineGrossTotal(originalFinanceDetails.getLineGrossTotal().negate());
            }
            if (originalFinanceDetails.getBillGrossTotal() != null) {
                newFinanceDetails.setBillGrossTotal(originalFinanceDetails.getBillGrossTotal().negate());
            }
            if (originalFinanceDetails.getGrossTotal() != null) {
                newFinanceDetails.setGrossTotal(originalFinanceDetails.getGrossTotal().negate());
            }
            if (originalFinanceDetails.getLineNetTotal() != null) {
                newFinanceDetails.setLineNetTotal(originalFinanceDetails.getLineNetTotal().negate());
            }
            if (originalFinanceDetails.getBillNetTotal() != null) {
                newFinanceDetails.setBillNetTotal(originalFinanceDetails.getBillNetTotal().negate());
            }
            if (originalFinanceDetails.getNetTotal() != null) {
                newFinanceDetails.setNetTotal(originalFinanceDetails.getNetTotal().negate());
            }

            // Copy and invert stock valuation values
            if (originalFinanceDetails.getValueAtCostRate() != null) {
                newFinanceDetails.setValueAtCostRate(originalFinanceDetails.getValueAtCostRate().negate());
            }
            if (originalFinanceDetails.getValueAtPurchaseRate() != null) {
                newFinanceDetails.setValueAtPurchaseRate(originalFinanceDetails.getValueAtPurchaseRate().negate());
            }
            if (originalFinanceDetails.getValueAtRetailRate() != null) {
                newFinanceDetails.setValueAtRetailRate(originalFinanceDetails.getValueAtRetailRate().negate());
            }
            if (originalFinanceDetails.getValueAtWholesaleRate() != null) {
                newFinanceDetails.setValueAtWholesaleRate(originalFinanceDetails.getValueAtWholesaleRate().negate());
            }

            // Copy units per pack (doesn't invert)
            newFinanceDetails.setUnitsPerPack(originalFinanceDetails.getUnitsPerPack());

            // Older originals can lack a purchase or retail valuation. Derive it from the rate and the
            // absolute cancellation quantity (stock return, so positive) so bill totals are not zero (#26965).
            PharmaceuticalBillItem origPh = newBillItem.getPharmaceuticalBillItem();
            if (origPh != null && newBillItem.getQty() != null) {
                BigDecimal cancelQty = BigDecimal.valueOf(Math.abs(newBillItem.getQty()) + Math.abs(origPh.getFreeQty()));
                if (originalFinanceDetails.getValueAtPurchaseRate() == null && origPh.getPurchaseRate() > 0) {
                    BigDecimal rate = BigDecimal.valueOf(origPh.getPurchaseRate());
                    newFinanceDetails.setPurchaseRate(rate);
                    newFinanceDetails.setValueAtPurchaseRate(cancelQty.multiply(rate));
                }
                if (originalFinanceDetails.getValueAtRetailRate() == null && origPh.getRetailRate() > 0) {
                    BigDecimal rate = BigDecimal.valueOf(origPh.getRetailRate());
                    newFinanceDetails.setRetailSaleRate(rate);
                    newFinanceDetails.setValueAtRetailRate(cancelQty.multiply(rate));
                }
            }
        } else {
            // Original doesn't have finance details - calculate from pharmaceutical bill item
            PharmaceuticalBillItem pharmaItem = newBillItem.getPharmaceuticalBillItem();
            if (pharmaItem != null) {
                BigDecimal quantity = newBillItem.getQty() != null
                    ? BigDecimal.valueOf(newBillItem.getQty())
                    : BigDecimal.ZERO;

                newFinanceDetails.setQuantity(quantity);
                newFinanceDetails.setTotalQuantity(quantity);

                // Calculate stock valuations based on pharmaceutical bill item rates
                if (pharmaItem.getItemBatch() != null && pharmaItem.getItemBatch().getCostRate() != null && pharmaItem.getItemBatch().getCostRate() > 0) {
                    BigDecimal costRate = BigDecimal.valueOf(pharmaItem.getItemBatch().getCostRate());
                    newFinanceDetails.setCostRate(costRate);
                    newFinanceDetails.setValueAtCostRate(quantity.multiply(costRate));
                } else if (pharmaItem.getPurchaseRate() > 0) {
                    BigDecimal purchaseRate = BigDecimal.valueOf(pharmaItem.getPurchaseRate());
                    newFinanceDetails.setCostRate(purchaseRate);
                    newFinanceDetails.setValueAtCostRate(quantity.multiply(purchaseRate));
                }

                if (pharmaItem.getPurchaseRate() > 0) {
                    BigDecimal purchaseRate = BigDecimal.valueOf(pharmaItem.getPurchaseRate());
                    newFinanceDetails.setPurchaseRate(purchaseRate);
                    newFinanceDetails.setValueAtPurchaseRate(quantity.multiply(purchaseRate));
                }

                if (pharmaItem.getRetailRate() > 0) {
                    BigDecimal retailRate = BigDecimal.valueOf(pharmaItem.getRetailRate());
                    newFinanceDetails.setRetailSaleRate(retailRate);
                    newFinanceDetails.setValueAtRetailRate(quantity.multiply(retailRate));
                }

                double wholesaleRate = pharmaItem.getWholesaleRate() > 0
                        ? pharmaItem.getWholesaleRate()
                        : (pharmaItem.getRetailRate() > 0 ? pharmaItem.getRetailRate() : 0.0);

                if (wholesaleRate > 0) {
                    BigDecimal wholesaleRateBd = BigDecimal.valueOf(wholesaleRate);
                    newFinanceDetails.setWholesaleRate(wholesaleRateBd);
                    newFinanceDetails.setValueAtWholesaleRate(quantity.multiply(wholesaleRateBd));
                }
            }
        }

        // Set the finance details on the bill item (will be cascaded on save)
        newBillItem.setBillItemFinanceDetails(newFinanceDetails);
    }

    /**
     * Creates and aggregates BillFinanceDetails for a cancellation pre-bill.
     * This method creates bill-level financial summary by aggregating values from bill items.
     *
     * @param cancellationBill The cancellation pre-bill
     */
    private void createFinanceDetailsForCancellationBill(Bill cancellationBill) {
        if (cancellationBill == null) {
            return;
        }
        createFinanceDetailsForCancellationBill(cancellationBill, cancellationBill.getBillItems());
    }

    /**
     * Same as above, aggregating from the given items. The caller passes the items it has in
     * memory, because a bill that was reloaded after the persistence context was cleared holds
     * only the rows already flushed.
     */
    private void createFinanceDetailsForCancellationBill(Bill cancellationBill, List<BillItem> items) {
        if (cancellationBill == null || items == null || items.isEmpty()) {
            return;
        }

        // Create bill finance details
        BillFinanceDetails billFinanceDetails = new BillFinanceDetails();

        // Initialize aggregated values
        BigDecimal totalCostValue = BigDecimal.ZERO;
        BigDecimal totalPurchaseValue = BigDecimal.ZERO;
        BigDecimal totalRetailSaleValue = BigDecimal.ZERO;
        BigDecimal totalWholesaleValue = BigDecimal.ZERO;

        // Aggregate values from bill items
        for (BillItem billItem : items) {
            if (billItem == null || billItem.getBillItemFinanceDetails() == null) {
                continue;
            }

            BillItemFinanceDetails itemFinance = billItem.getBillItemFinanceDetails();

            if (itemFinance.getValueAtCostRate() != null) {
                totalCostValue = totalCostValue.add(itemFinance.getValueAtCostRate());
            }
            if (itemFinance.getValueAtPurchaseRate() != null) {
                totalPurchaseValue = totalPurchaseValue.add(itemFinance.getValueAtPurchaseRate());
            }
            if (itemFinance.getValueAtRetailRate() != null) {
                totalRetailSaleValue = totalRetailSaleValue.add(itemFinance.getValueAtRetailRate());
            }
            if (itemFinance.getValueAtWholesaleRate() != null) {
                totalWholesaleValue = totalWholesaleValue.add(itemFinance.getValueAtWholesaleRate());
            }
        }

        // Set aggregated values
        billFinanceDetails.setTotalCostValue(totalCostValue);
        billFinanceDetails.setTotalPurchaseValue(totalPurchaseValue);
        billFinanceDetails.setTotalRetailSaleValue(totalRetailSaleValue);
        billFinanceDetails.setTotalWholesaleValue(totalWholesaleValue);

        // A new entity is saved with create(), before it is linked. A later edit() of the bill
        // then only updates the link; it does not save a second copy (#26979). The bill is
        // already managed in this transaction, so setBillFinanceDetails() also sets the back reference.
        getBillFinanceDetailsFacade().create(billFinanceDetails);
        cancellationBill.setBillFinanceDetails(billFinanceDetails);
    }

    private List<BillItem> createBillItemsForPharmacyRetailSaleCancellationPreBillWithStockReturn(Bill originalBill, Bill cancellationPreBill, WebUser user, Department department) {

        List<BillItem> billItems = new ArrayList<>();

        if (originalBill == null) {
            return billItems;
        }

        if (originalBill.getBillItems() == null) {
            return billItems;
        }

        for (BillItem existingBillItemFromOriginalBill : originalBill.getBillItems()) {
            BillItem newlyCreatedBillItemForCancellationPrebill = new BillItem();
            newlyCreatedBillItemForCancellationPrebill.copy(existingBillItemFromOriginalBill);
            newlyCreatedBillItemForCancellationPrebill.invertValue(existingBillItemFromOriginalBill);
            newlyCreatedBillItemForCancellationPrebill.setBill(cancellationPreBill);
            newlyCreatedBillItemForCancellationPrebill.setReferanceBillItem(existingBillItemFromOriginalBill);
            newlyCreatedBillItemForCancellationPrebill.setCreatedAt(new Date());
            newlyCreatedBillItemForCancellationPrebill.setCreater(user);

            PharmaceuticalBillItem newlyCreatedPharmaceuticalBillItem = new PharmaceuticalBillItem();
            newlyCreatedPharmaceuticalBillItem.copy(existingBillItemFromOriginalBill.getPharmaceuticalBillItem());
            newlyCreatedPharmaceuticalBillItem.invertValue(existingBillItemFromOriginalBill.getPharmaceuticalBillItem());
            newlyCreatedPharmaceuticalBillItem.setBillItem(newlyCreatedBillItemForCancellationPrebill);
            newlyCreatedBillItemForCancellationPrebill.setPharmaceuticalBillItem(newlyCreatedPharmaceuticalBillItem);

            getBillItemFacade().create(newlyCreatedBillItemForCancellationPrebill);

            // Create finance details for the cancellation bill item
            createFinanceDetailsForCancellationBillItem(newlyCreatedBillItemForCancellationPrebill, existingBillItemFromOriginalBill);

            double qty = 0;
            if (existingBillItemFromOriginalBill.getQty() != null) {
                qty = Math.abs(existingBillItemFromOriginalBill.getQty());
            }

            addToStock(newlyCreatedPharmaceuticalBillItem.getStock(), qty, newlyCreatedPharmaceuticalBillItem, department);
            billItems.add(newlyCreatedBillItemForCancellationPrebill);

        }

        return billItems;

    }

    /**
     * Gives back the managed instance of a bill that was saved earlier in this transaction.
     * Saving the item stock (addToStock -> editAndCommit) flushes and CLEARS the persistence
     * context, so the bill created before it is detached afterwards. Linking a new
     * BillFinanceDetails to that detached instance makes the back reference cascade to it, and
     * the instance returned to the caller is then not the one that is saved: the caller's later
     * edit (type, number, finance values) never reaches the row (#26979). A bill that is still
     * managed (not flushed, or not cleared) is returned unchanged.
     */
    private Bill managedInstanceOf(Bill savedBill) {
        if (savedBill == null || savedBill.getId() == null) {
            return savedBill;
        }
        Bill found = getBillFacade().find(savedBill.getId());
        return found != null ? found : savedBill;
    }

    public Bill reAddToStock(Bill bill, WebUser user, Department department, BillNumberSuffix billNumberSuffix) {
//        if (bill.isCancelled()) {
//            JsfUtil.addErrorMessage("Bill Already Cancelled");
//            return null;
//        }
        Bill preBill = createPreBill(bill, user, department, billNumberSuffix);
        List<BillItem> list = savePreBillItems(bill, preBill, user, department);
        // The stock save may have detached preBill; continue with the managed instance.
        Bill savedPreBill = managedInstanceOf(preBill);
        if (savedPreBill == preBill) {
            preBill.setBillItems(list);
        }
        preBill = savedPreBill;

        bill.setForwardReferenceBill(preBill);
        getBillFacade().edit(bill);

        // Create bill-level finance details by aggregating from bill items
        createFinanceDetailsForCancellationBill(preBill, list);

        getBillFacade().edit(preBill);

        return preBill;
    }

    public Bill createPreBillForRetailSaleCancellation(Bill originalBill, WebUser user, Department department) {
        Bill newCancellationPreBillCreated = new PreBill();
        // This is not needed as invertAndAssignValuesFromOtherBill do both the following actions
//        newPre.copy(originalBill);
//        newPre.invertQty();

        newCancellationPreBillCreated.invertAndAssignValuesFromOtherBill(originalBill);
        newCancellationPreBillCreated.setBilledBill(originalBill);
        newCancellationPreBillCreated.setBillTypeAtomic(BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED_PRE);
        String commonDeptAndInsId = getBillNumberBean().departmentBillNumberGeneratorYearly(department, BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED_PRE);
        newCancellationPreBillCreated.setDeptId(commonDeptAndInsId);
        newCancellationPreBillCreated.setInsId(commonDeptAndInsId);
        newCancellationPreBillCreated.setDepartment(department);
        newCancellationPreBillCreated.setInstitution(department.getInstitution());
        newCancellationPreBillCreated.setCreatedAt(new Date());
        newCancellationPreBillCreated.setCreater(user);
        newCancellationPreBillCreated.setBackwardReferenceBill(originalBill);

        getBillFacade().create(newCancellationPreBillCreated);

        List<BillItem> listOfNewlyCreatedBillItemsForPharmacyRetailSaleCancellationPreBill = createBillItemsForPharmacyRetailSaleCancellationPreBillWithStockReturn(originalBill, newCancellationPreBillCreated, user, department);

        // The stock save may have detached the pre-bill; continue with the managed instance.
        Bill savedCancellationPreBill = managedInstanceOf(newCancellationPreBillCreated);
        if (savedCancellationPreBill == newCancellationPreBillCreated) {
            newCancellationPreBillCreated.setBillItems(listOfNewlyCreatedBillItemsForPharmacyRetailSaleCancellationPreBill);
        }
        newCancellationPreBillCreated = savedCancellationPreBill;

        originalBill.setForwardReferenceBill(newCancellationPreBillCreated);
        getBillFacade().edit(originalBill);

        // Create bill-level finance details by aggregating from bill items
        createFinanceDetailsForCancellationBill(newCancellationPreBillCreated, listOfNewlyCreatedBillItemsForPharmacyRetailSaleCancellationPreBill);

        getBillFacade().edit(newCancellationPreBillCreated);

        return newCancellationPreBillCreated;
    }

    public Bill readdStockForIssueBills(PreBill bill, WebUser user, Department department, BillNumberSuffix billNumberSuffix) {
        if (bill.getBillItems().isEmpty() || bill.isCancelled()) {
            return null;
        }
        Bill preBill = createPreBillForIssueCancel(bill, user, department, billNumberSuffix);
        List<BillItem> list = savePreBillItems(bill, preBill, user, department);
        // The stock save may have detached preBill; continue with the managed instance.
        Bill savedPreBill = managedInstanceOf(preBill);
        if (savedPreBill == preBill) {
            preBill.setBillItems(list);
        }
        preBill = savedPreBill;

        bill.setForwardReferenceBill(preBill);
        getBillFacade().edit(bill);

        // Create bill-level finance details by aggregating from bill items
        createFinanceDetailsForCancellationBill(preBill, list);

        getBillFacade().edit(preBill);

        return preBill;
    }

    public PharmaceuticalItemCategoryFacade getPharmaceuticalItemCategoryFacade() {
        return PharmaceuticalItemCategoryFacade;
    }

    public List<Stock> availableStocks(Item item, Department dept) {
        List<Stock> items;
        String sql;
        Map m = new HashMap();
        m.put("d", dept);
        double d = 0.0;
        m.put("s", d);
        m.put("item", item);
        sql = "select i from Stock i where i.stock >:s and i.department=:d and i.itemBatch.item=:item order by i.itemBatch.dateOfExpire ";
        items = getStockFacade().findByJpql(sql, m);
        return items;
    }

    public List<Stock> getStocksFromIemBatch(Item item, Department dept) {
        List<Stock> items;
        String sql;
        Map m = new HashMap();
        m.put("d", dept);
        double d = 0.0;
        m.put("s", d);
        m.put("item", item);
        sql = "select i from Stock i where i.stock >:s and i.department=:d and i.itemBatch.item=:item order by i.itemBatch.dateOfExpire ";
        items = getStockFacade().findByJpql(sql, m);
        return items;
    }

    public void setPharmaceuticalItemCategoryFacade(PharmaceuticalItemCategoryFacade PharmaceuticalItemCategoryFacade) {
        this.PharmaceuticalItemCategoryFacade = PharmaceuticalItemCategoryFacade;
    }

    public StockFacade getStockFacade() {
        return stockFacade;
    }

    public void setStockFacade(StockFacade stockFacade) {
        this.stockFacade = stockFacade;
    }

    public double getBatchStockQty(ItemBatch batch, Department department) {
        String sql;
        HashMap hm = new HashMap();
        sql = "select sum(s.stock) from Stock s where s.itemBatch=:batch "
                + " and s.department=:dep";
        hm.put("batch", batch);
        hm.put("dep", department);
        return getStockFacade().findDoubleByJpql(sql, hm, true);
    }

    public double getBatchStockQty(ItemBatch batch, Staff staff) {
        String sql;
        HashMap hm = new HashMap();
        sql = "select sum(s.stock) from Stock s where s.itemBatch=:batch "
                + " and s.staff=:stf";
        hm.put("batch", batch);
        hm.put("stf", staff);
        return getStockFacade().findAggregateDbl(sql);
    }

    public double getBatchStockQty(ItemBatch batch, Institution institution) {
        String sql;
        Map<String, Object> params = new HashMap<>();
        sql = "select sum(s.stock) from Stock s where s.itemBatch.id = :batchId and s.department.institution.id = :institutionId";
        params.put("batchId", batch.getId());
        params.put("institutionId", institution.getId());
        return getStockFacade().findDoubleByJpql(sql, params);
    }

    public double getBatchStockQty(ItemBatch batch) {
        String sql;
        Map<String, Object> params = new HashMap<>();
        sql = "select sum(s.stock) from Stock s where s.itemBatch.id = :batchId";
        params.put("batchId", batch.getId());
        return getStockFacade().findDoubleByJpql(sql, params);
    }

    public double getItemStockQty(Item item, Department department) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        String sql;
        Map m = new HashMap();
        m.put("d", department);
        m.put("i", item);
        sql = "select sum(s.stock) from Stock s where s.department=:d and s.itemBatch.item=:i";
        return getStockFacade().findDoubleByJpql(sql, m, true);

    }

    public double getItemStockQty(Item item, Institution institution) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        String sql;
        Map m = new HashMap();
        m.put("d", institution);
        m.put("i", item);
        sql = "select sum(s.stock) from Stock s where s.department.institution=:d and s.itemBatch.item=:i";
        return getStockFacade().findAggregateDbl(sql, m, true);
    }

    public double getItemStockQty(Item item) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        String sql;
        Map m = new HashMap();
        m.put("i", item);
        sql = "select sum(s.stock) from Stock s where s.itemBatch.item=:i";
        return getStockFacade().findAggregateDbl(sql, m, true);
    }

    public double getStockByPurchaseValue(ItemBatch batch) {
        Map m = new HashMap<>();
        String sql;
        m.put("i", batch);
        sql = "Select sum(COALESCE(s.itemBatch.purcahseRate, 0) * s.stock) from Stock s where s.itemBatch=:i";
        return getItemBatchFacade().findDoubleByJpql(sql, m, true);
    }

    public double getStockByPurchaseValue(Item item) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        Map m = new HashMap<>();
        String sql;
        m.put("i", item);
        sql = "Select sum(COALESCE(s.itemBatch.purcahseRate, 0) * s.stock) from Stock s where s.itemBatch.item=:i";
        return getItemBatchFacade().findDoubleByJpql(sql, m, true);
    }

    public double getStockByPurchaseValue(Item item, Department dept) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        Map m = new HashMap<>();
        String sql;
        m.put("i", item);
        m.put("d", dept);
        sql = "Select sum(COALESCE(s.itemBatch.purcahseRate, 0) * s.stock) from Stock s where s.itemBatch.item=:i and s.department=:d";
        return getItemBatchFacade().findDoubleByJpql(sql, m, true);
    }

    public double getStockWithoutPurchaseValue(Item item, Department dept) {
        Map m = new HashMap<>();
        String sql;
        m.put("i", item);
        m.put("d", dept);
        sql = "Select sum(s.stock) from Stock s where s.itemBatch.item=:i and s.department=:d";
        return getItemBatchFacade().findDoubleByJpql(sql, m, true);
    }

    public double getStockWithoutPurchaseValue(Item item) {
        Map m = new HashMap<>();
        String sql;
        m.put("i", item);
        sql = "Select sum(s.stock) from Stock s where s.itemBatch.item=:i";
        return getItemBatchFacade().findDoubleByJpql(sql, m, true);
    }

    public double getStockByPurchaseValue(Item item, Institution ins) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        Map m = new HashMap<>();
        String sql;
        m.put("i", item);
        m.put("ins", ins);
        sql = "Select sum(COALESCE(s.itemBatch.purcahseRate, 0) * s.stock) from Stock s where s.itemBatch.item=:i and s.department.institution=:ins";
        return getItemBatchFacade().findDoubleByJpql(sql, m, true);
    }

    // Cost Rate Valuation Methods
    public double getStockByCostValue(Item item, Department dept) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        Map m = new HashMap<>();
        String sql;
        m.put("i", item);
        m.put("d", dept);
        sql = "Select sum(COALESCE(s.itemBatch.costRate, 0) * s.stock) from Stock s where s.itemBatch.item=:i and s.department=:d";
        return getItemBatchFacade().findDoubleByJpql(sql, m, true);
    }

    public double getStockByCostValue(Item item, Institution ins) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        Map m = new HashMap<>();
        String sql;
        m.put("i", item);
        m.put("ins", ins);
        sql = "Select sum(COALESCE(s.itemBatch.costRate, 0) * s.stock) from Stock s where s.itemBatch.item=:i and s.department.institution=:ins";
        return getItemBatchFacade().findDoubleByJpql(sql, m, true);
    }

    public double getStockByCostValue(Item item) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        Map m = new HashMap<>();
        String sql;
        m.put("i", item);
        sql = "Select sum(COALESCE(s.itemBatch.costRate, 0) * s.stock) from Stock s where s.itemBatch.item=:i";
        return getItemBatchFacade().findDoubleByJpql(sql, m, true);
    }

    // Retail Sale Rate Valuation Methods
    public double getStockByRetailSaleValue(Item item, Department dept) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        Map m = new HashMap<>();
        String sql;
        m.put("i", item);
        m.put("d", dept);
        sql = "Select sum(COALESCE(s.itemBatch.retailsaleRate, 0) * s.stock) from Stock s where s.itemBatch.item=:i and s.department=:d";
        return getItemBatchFacade().findDoubleByJpql(sql, m, true);
    }

    public double getStockByRetailSaleValue(Item item, Institution ins) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        Map m = new HashMap<>();
        String sql;
        m.put("i", item);
        m.put("ins", ins);
        sql = "Select sum(COALESCE(s.itemBatch.retailsaleRate, 0) * s.stock) from Stock s where s.itemBatch.item=:i and s.department.institution=:ins";
        return getItemBatchFacade().findDoubleByJpql(sql, m, true);
    }

    public double getStockByRetailSaleValue(Item item) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        Map m = new HashMap<>();
        String sql;
        m.put("i", item);
        sql = "Select sum(COALESCE(s.itemBatch.retailsaleRate, 0) * s.stock) from Stock s where s.itemBatch.item=:i";
        return getItemBatchFacade().findDoubleByJpql(sql, m, true);
    }

    public boolean resetStock(PharmaceuticalBillItem ph, Stock stock, double qty, Department department) {
        if (stock.getId() == null) {
            return false;
        }
        stock = getStockFacade().findWithoutCache(stock.getId());
        stock.setStock(qty);
        getStockFacade().editAndCommit(stock);
        addToStockHistory(ph, stock, department);
        return true;
    }

    /**
     * Sets a staff stock's quantity and records a staff history row. The history
     * is written for the staff member who owns the freshly reloaded row, never a
     * possibly stale caller-held owner (#24791).
     */
    public boolean resetStaffStock(PharmaceuticalBillItem ph, Stock stock, double qty) {
        if (stock == null || stock.getId() == null) {
            return false;
        }
        stock = getStockFacade().findWithoutCache(stock.getId());
        if (stock == null || stock.getStaff() == null) {
            return false;
        }
        stock.setStock(qty);
        getStockFacade().editAndCommit(stock);
        addToStockHistory(ph, stock, stock.getStaff());
        return true;
    }

    public Stock addToStock(PharmaceuticalBillItem pharmaceuticalBillItem, double qty, Staff staff) {
        String sql;
        HashMap hm = new HashMap();
        sql = "Select s from Stock s where s.itemBatch=:bc and s.staff=:stf";
        hm.put("bc", pharmaceuticalBillItem.getItemBatch());
        hm.put("stf", staff);
        Stock s = getStockFacade().findFirstByJpql(sql, hm, true);
        if (s == null) {
            s = new Stock();
            s.setStaff(staff);
            s.setItemBatch(pharmaceuticalBillItem.getItemBatch());
            s.setStock(qty);
            ItemBatch ib = pharmaceuticalBillItem.getItemBatch();
            // The ItemBatch may be a minimal DTO-constructed object (id set, but no item/dateOfExpire).
            // Load the full entity so metadata fields on the Staff Stock row are populated correctly.
            if (ib != null && ib.getItem() == null && ib.getId() != null) {
                ItemBatch full = itemBatchFacade.find(ib.getId());
                if (full != null) {
                    ib = full;
                }
            }
            Item i = null;
            if (ib != null) {
                i = ib.getItem();
            }
            if (i != null) {
                s.setItemName(i.getName() != null ? i.getName() : "UNKNOWN");
                s.setBarcode(i.getBarcode() != null ? i.getBarcode() : "");
                String code = i.getCode();
                Long longCode = CommonFunctions.stringToLong(code);
                s.setLongCode(longCode);
                s.setDateOfExpire(ib.getDateOfExpire());
                s.setRetailsaleRate(ib.getRetailsaleRate());
            } else {
                s.setItemName("UNKNOWN");
                s.setBarcode("");
                s.setLongCode(0L);
            }
            getStockFacade().createAndFlush(s);
        } else {
            getStockFacade().refresh(s);
            s.setStock(s.getStock() + qty);
            getStockFacade().editAndCommit(s);
        }
        addToStockHistory(pharmaceuticalBillItem, s, staff);
        return s;
    }

    public Stock addToStock(PharmaceuticalBillItem pharmaceuticalBillItem, double qty, Department department) {
        String sql;
        HashMap hm = new HashMap();
        sql = "Select s from Stock s where s.itemBatch=:bch and s.department=:dep";
        hm.put("bch", pharmaceuticalBillItem.getItemBatch());
        hm.put("dep", department);
        Stock s = getStockFacade().findFirstByJpql(sql, hm, true);
        if (s == null || pharmaceuticalBillItem.getBillItem().getItem().getDepartmentType() == DepartmentType.Inventry) {
            s = new Stock();
            s.setDepartment(department);
            s.setItemBatch(pharmaceuticalBillItem.getItemBatch());
            s.setStock(qty);
            s.setCode(pharmaceuticalBillItem.getCode());
            getStockFacade().createAndFlush(s);
        } else {
            s.setStock(s.getStock() + qty);
            getStockFacade().editAndCommit(s);
        }
        addToStockHistory(pharmaceuticalBillItem, s, department);
        return s;
    }

    public Stock addToStockForCosting(BillItem billItem, double qty, Department department) {
        if (billItem == null) {
            return null;
        }
        PharmaceuticalBillItem pharmaceuticalBillItem = billItem.getPharmaceuticalBillItem();
        if (pharmaceuticalBillItem == null) {
            return null;
        }
        BillItemFinanceDetails billItemFinanceDetails = billItem.getBillItemFinanceDetails();
        if (billItemFinanceDetails == null) {
            return null;
        }
        String jpql;
        HashMap<String, Object> params = new HashMap<>();
        jpql = "Select s from Stock s where s.itemBatch=:bch and s.department=:dep";
        params.put("bch", pharmaceuticalBillItem.getItemBatch());
        params.put("dep", department);
        Stock s = getStockFacade().findFirstByJpql(jpql, params, true);
        if (s == null || pharmaceuticalBillItem.getBillItem().getItem().getDepartmentType() == DepartmentType.Inventry) {
            s = new Stock();
            s.setDepartment(department);
            s.setItemBatch(pharmaceuticalBillItem.getItemBatch());
            s.setStock(qty);
            getStockFacade().createAndFlush(s);
        } else {
            s.setStock(s.getStock() + qty);
            getStockFacade().editAndCommit(s);
        }
        addToStockHistoryForCosting(billItem, s, department);
        return s;
    }

    public boolean deductFromStock(ItemBatch batch, double qty, Department department) {
        String sql;
        HashMap hm = new HashMap();
        sql = "Select s from Stock s where s.itemBatch=:bch and"
                + " s.department=:dep";
        hm.put("bch", batch);
        hm.put("dep", department);
        Stock s = getStockFacade().findFirstByJpql(sql, hm, true);
        if (s == null) {
            s = new Stock();
            s.setDepartment(department);
            s.setItemBatch(batch);
            ItemBatch ib = batch;
            Item i = null;
            if (ib != null) {
                i = ib.getItem();
            }
            if (i != null) {
                s.setItemName(i.getName() != null ? i.getName() : "UNKNOWN");
                s.setBarcode(i.getBarcode() != null ? i.getBarcode() : "");
                String code = i.getCode();
                Long longCode = CommonFunctions.stringToLong(code);
                s.setLongCode(longCode);
                s.setDateOfExpire(ib.getDateOfExpire());
                s.setRetailsaleRate(ib.getRetailsaleRate());
            } else {
                s.setItemName("UNKNOWN");
                s.setBarcode("");
                s.setLongCode(0L);
            }
        }
        if (s.getStock() < qty) {
            return false;
        }
        s.setStock(s.getStock() - qty);
        if (s.getId() == null || s.getId() == 0) {
            getStockFacade().createAndFlush(s);
        } else {
            getStockFacade().editAndCommit(s);
        }
        return true;
    }

    /**
     * Deducts department stock for a batch, resolving the persisted Stock row
     * by (batch, department) instead of requiring a caller-supplied Stock
     * reference. Unlike {@link #deductFromStock(ItemBatch, double, Department)},
     * this overload records StockHistory via {@link #deductFromStock(Stock, double, PharmaceuticalBillItem, Department)}
     * so the movement appears on the Bin Card (issue #19837).
     */
    public boolean deductFromStock(ItemBatch batch, double qty, PharmaceuticalBillItem pbi, Department department) {
        String sql = "Select s from Stock s where s.itemBatch=:bch and s.department=:dep";
        HashMap hm = new HashMap();
        hm.put("bch", batch);
        hm.put("dep", department);
        Stock s = getStockFacade().findFirstByJpql(sql, hm, true);
        if (s == null || s.getId() == null) {
            return false;
        }
        return deductFromStock(s, qty, pbi, department);
    }

    public boolean deductFromStock(PharmaceuticalBillItem pharmaceuticalBillItem, double qty, Staff staff) {
        String sql;
        HashMap hm = new HashMap();
        sql = "Select s from Stock s where s.itemBatch=:batch "
                + "and s.staff=:stf";
        hm.put("batch", pharmaceuticalBillItem.getItemBatch());
        hm.put("stf", staff);
        Stock s = getStockFacade().findFirstByJpql(sql, hm, true);
        if (s == null) {
            s = new Stock();
            s.setStaff(staff);
            s.setItemBatch(pharmaceuticalBillItem.getItemBatch());
            ItemBatch ib = pharmaceuticalBillItem.getItemBatch();
            if (ib != null && ib.getItem() == null && ib.getId() != null) {
                ItemBatch full = itemBatchFacade.find(ib.getId());
                if (full != null) {
                    ib = full;
                }
            }
            Item i = null;
            if (ib != null) {
                i = ib.getItem();
            }
            if (i != null) {
                s.setItemName(i.getName() != null ? i.getName() : "UNKNOWN");
                s.setBarcode(i.getBarcode() != null ? i.getBarcode() : "");
                String code = i.getCode();
                Long longCode = CommonFunctions.stringToLong(code);
                s.setLongCode(longCode);
                s.setDateOfExpire(ib.getDateOfExpire());
                s.setRetailsaleRate(ib.getRetailsaleRate());
            } else {
                s.setItemName("UNKNOWN");
                s.setBarcode("");
                s.setLongCode(0L);
            }
        }
        if (s.getStock() < qty) {
            return false;
        }

        if (s.getId() == null || s.getId() == 0) {
            s.setStock(s.getStock() - qty);
            getStockFacade().createAndFlush(s);
        } else {
            s.setStock(s.getStock() - qty);
            getStockFacade().editAndCommit(s);
        }
        addToStockHistory(pharmaceuticalBillItem, s, staff);
        return true;
    }

    /**
     * Checks that the porter named on an issue made against a ward request
     * still holds, in staff stock, everything that was handed to them at issue
     * (see PharmacySaleBhtController.transferIssuedStockToPorter). Cancelling
     * the issue before ward receipt has to take that stock back out.
     *
     * @return null when the porter holds enough (or the issue has no porter);
     * otherwise a message for the user naming the first short item and batch.
     */
    public String porterStockShortfallForIssueCancellation(Bill issueBill) {
        if (issueBill == null || issueBill.getToStaff() == null || issueBill.getBillItems() == null) {
            return null;
        }
        Staff porter = issueBill.getToStaff();
        Map<Long, Double> requiredByBatch = new HashMap<>();
        Map<Long, BillItem> sampleByBatch = new HashMap<>();
        for (BillItem bi : issueBill.getBillItems()) {
            PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItem();
            if (pbi == null || pbi.getItemBatch() == null || pbi.getItemBatch().getId() == null) {
                continue;
            }
            Long batchId = pbi.getItemBatch().getId();
            requiredByBatch.merge(batchId, Math.abs(pbi.getQty()), Double::sum);
            sampleByBatch.put(batchId, bi);
        }
        for (Map.Entry<Long, Double> e : requiredByBatch.entrySet()) {
            BillItem bi = sampleByBatch.get(e.getKey());
            PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItem();
            Map<String, Object> params = new HashMap<>();
            params.put("batch", pbi.getItemBatch());
            params.put("staff", porter);
            Stock porterStock = getStockFacade().findFirstByJpql(
                    "SELECT s FROM Stock s WHERE s.itemBatch = :batch AND s.staff = :staff", params, true);
            double available = porterStock == null ? 0.0 : porterStock.getStock();
            // Same rule as deductFromStock(PharmaceuticalBillItem, double, Staff), so a
            // quantity this check approves can always be deducted.
            if (available < e.getValue()) {
                return "Cannot cancel: porter no longer holds enough stock of " + bi.getItem().getName()
                        + " batch " + pbi.getItemBatch().getBatchNo()
                        + " (need " + e.getValue() + ", available " + available + ").";
            }
        }
        return null;
    }

    /**
     * Takes the issued quantities of an issue made against a ward request back
     * out of the porter's staff stock (with stock history). Call after
     * porterStockShortfallForIssueCancellation returned null and BEFORE the
     * department stock is restored, so a failure here leaves nothing changed.
     *
     * If any line cannot be deducted, the lines already deducted are added back
     * to the porter and false is returned; the caller must then stop the
     * cancellation.
     *
     * @return true when every line was deducted (or the issue has no porter)
     */
    public boolean deductPorterStockForIssueCancellation(Bill issueBill) {
        if (issueBill == null || issueBill.getToStaff() == null || issueBill.getBillItems() == null) {
            return true;
        }
        Staff porter = issueBill.getToStaff();
        List<PharmaceuticalBillItem> deducted = new ArrayList<>();
        for (BillItem bi : issueBill.getBillItems()) {
            PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItem();
            if (pbi == null || pbi.getItemBatch() == null) {
                continue;
            }
            if (deductFromStock(pbi, Math.abs(pbi.getQty()), porter)) {
                deducted.add(pbi);
            } else {
                for (PharmaceuticalBillItem done : deducted) {
                    addToStock(done, Math.abs(done.getQty()), porter);
                }
                return false;
            }
        }
        return true;
    }

    public boolean deductFromStock(ItemBatch batch, double qty, Department department, boolean minusAllowed) {
        if (!minusAllowed) {
            return deductFromStock(batch, qty, department);
        }
        String jpql;
        jpql = "Select s from Stock s where s.itemBatch.id = :batchId and s.department.id = :deptId ";
        Map<String, Object> params = new HashMap<>();
        params.put("batchId", batch.getId());
        params.put("deptId", department.getId());
        Stock s = getStockFacade().findFirstByJpql(jpql, params, true);
        if (s == null) {
            s = new Stock();
            s.setDepartment(department);
            s.setItemBatch(batch);
            ItemBatch ib = batch;
            Item i = null;
            if (ib != null) {
                i = ib.getItem();
            }
            if (i != null) {
                s.setItemName(i.getName() != null ? i.getName() : "UNKNOWN");
                s.setBarcode(i.getBarcode() != null ? i.getBarcode() : "");
                String code = i.getCode();
                Long longCode = CommonFunctions.stringToLong(code);
                s.setLongCode(longCode);
                s.setDateOfExpire(ib.getDateOfExpire());
                s.setRetailsaleRate(ib.getRetailsaleRate());
            } else {
                s.setItemName("UNKNOWN");
                s.setBarcode("");
                s.setLongCode(0L);
            }
        }
        s.setStock(s.getStock() - qty);
        if (s.getId() == null || s.getId() == 0) {
            getStockFacade().createAndFlush(s);
        } else {
            getStockFacade().editAndCommit(s);
        }
        return true;
    }

    public List<ItemBatchQty> deductFromStock(Item item, double qty, Department department) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }

        if (qty <= 0) {
            return new ArrayList<>();
        }
        String sql;
        Map m = new HashMap();
        m.put("i", item);
        m.put("d", department);
        sql = "select s from Stock s where s.itemBatch.item=:i "
                + " and s.department=:d order by s.itemBatch.dateOfExpire asc";
        List<Stock> stocks = getStockFacade().findByJpqlWithoutCache(sql, m);
        List<ItemBatchQty> dl = new ArrayList<>();
        double toAddQty = qty;
        for (Stock s : stocks) {
            if (s.getStock() >= toAddQty) {
                deductFromStock(s.getItemBatch(), toAddQty, department);
                //System.err.println("QTY 2 : " + s.getStock());
                dl.add(new ItemBatchQty(s.getItemBatch(), toAddQty));
                break;
            } else {
                toAddQty = toAddQty - s.getStock();
                dl.add(new ItemBatchQty(s.getItemBatch(), s.getStock()));
                deductFromStock(s.getItemBatch(), s.getStock(), department);
            }
        }
        return dl;
    }

    public List<StockQty> getStockByQty(Item item, double qty, Department department) {
        String jpql = "";
        Map<String, Object> params = new HashMap<>();

        params.put("d", department);
        params.put("q", 1.0);
        if (item instanceof Amp) {
            jpql = "select s "
                    + " from Stock s "
                    + " where s.itemBatch.item=:amp "
                    + " and s.department=:d and s.stock >=:q "
                    + " and s.itemBatch.dateOfExpire > :doe "
                    + " order by s.itemBatch.dateOfExpire ";
            params.put("amp", item);
            params.put("doe", new Date());
        } else if (item instanceof Vmp) {
            List<Amp> amps = findAmpsForVmp((Vmp) item);

            if (amps == null || amps.isEmpty()) {
                return new ArrayList<>();
            }

            jpql = "select s "
                    + " from Stock s "
                    + " where s.itemBatch.item in :amps "
                    + " and s.itemBatch.dateOfExpire > :doe"
                    + " and s.department=:d and s.stock >=:q order by s.itemBatch.dateOfExpire ";
            params.put("amps", amps);
            params.put("doe", new Date());
        } else {
            JsfUtil.addErrorMessage("Not supported yet");
            return new ArrayList<>();
        }
        List<Stock> stocks = getStockFacade().findByJpqlWithoutCache(jpql, params);
        List<StockQty> list = new ArrayList<>();
        double toAddQty = qty;
        for (Stock s : stocks) {
            if (s.getStock() >= toAddQty) {
                list.add(new StockQty(s, toAddQty));
                break;
            } else {
                toAddQty = toAddQty - s.getStock();
                list.add(new StockQty(s, s.getStock()));
            }
        }
        return list;
    }

    /**
     * Extracted verbatim from the {@code Amp} branch of
     * {@link #getStockByQty(Item, double, Department)} (same JPQL, same
     * hardcoded {@code q=1.0}, same {@code findByJpqlWithoutCache}, same
     * FEFO {@code order by}), so callers that evaluate multiple candidate
     * quantities for the same Amp/Department (e.g.
     * {@code PharmacySaleBhtController.generateIssueBillComponentsForBhtRequest})
     * can fetch the raw stock list once and reuse it via
     * {@link #depleteStockForQty(List, double)} instead of re-querying per
     * candidate. {@link #getStockByQty(Item, double, Department)} itself is
     * left untouched.
     */
    public List<Stock> getRawStockListForAmp(Amp amp, Department department) {
        String jpql = "select s "
                + " from Stock s "
                + " where s.itemBatch.item=:amp "
                + " and s.department=:d and s.stock >=:q "
                + " and s.itemBatch.dateOfExpire > :doe "
                + " order by s.itemBatch.dateOfExpire ";
        Map<String, Object> params = new HashMap<>();
        params.put("amp", amp);
        params.put("d", department);
        params.put("q", 1.0);
        params.put("doe", new Date());
        return getStockFacade().findByJpqlWithoutCache(jpql, params);
    }

    /**
     * Extracted verbatim from the greedy depletion loop at the end of
     * {@link #getStockByQty(Item, double, Department)}, so both that method
     * and the cached {@link #getRawStockListForAmp(Amp, Department)} path
     * share one implementation of the FEFO greedy-take logic.
     */
    public List<StockQty> depleteStockForQty(List<Stock> rawStocks, double qty) {
        List<StockQty> list = new ArrayList<>();
        if (rawStocks == null) {
            return list;
        }
        double toAddQty = qty;
        for (Stock s : rawStocks) {
            if (s.getStock() >= toAddQty) {
                list.add(new StockQty(s, toAddQty));
                break;
            } else {
                toAddQty = toAddQty - s.getStock();
                list.add(new StockQty(s, s.getStock()));
            }
        }
        return list;
    }

    public List<Stock> getStockByQty(Item item, Department department) {
        List<Amp> amps = resolveAmps(item);
        if (amps == null || amps.isEmpty()) {
            return new ArrayList<>();
        }

        String jpql = "select s "
                + " from Stock s "
                + " where s.itemBatch.item in :amps "
                + " and s.department=:d"
                + " and s.stock >=:q"
                + " and s.itemBatch.dateOfExpire > :doe"
                + " order by s.itemBatch.dateOfExpire";

        Map<String, Object> params = new HashMap<>();
        params.put("amps", amps);
        params.put("d", department);
        params.put("q", 1.0);
        params.put("doe", new Date());

        return getStockFacade().findByJpqlWithoutCache(jpql, params);
    }

    public List<StockQty> getStockByQty(Vmp item, double qty, Department department) {
        List<StockQty> stocks = new ArrayList<>();
        if (item == null) {
            return stocks;
        }
        List<Amp> amps = findAmpsForVmp(item);
        if (amps == null) {
            return stocks;
        }
        for (Amp a : amps) {
            List<StockQty> sq = getStockByQty(a, qty, department);
            if (sq != null) {
                stocks.addAll(sq);
            }
        }
        return stocks;
    }

    public List<Amp> findAmpsForVmp(Vmp vmp) {
        Map<String, Object> m = new HashMap<>();
        m.put("vmp", vmp);
        m.put("ret", false);
        String jpql = "select amp "
                + " from Amp amp "
                + " where amp.retired=:ret "
                + " and amp.vmp=:vmp";
        return ampFacade.findByJpql(jpql, m);
    }

    /**
     * Batched form of {@link #findAmpsForVmp(Vmp)} — resolves the AMPs for
     * many VMPs in a single query instead of one query per VMP, to fix the
     * N+1 pattern in
     * {@code PharmacySaleBhtController.generateIssueBillComponentsForBhtRequest}.
     * An explicit {@code order by amp.id} is added for determinism (the
     * single-VMP query above has no ordering guarantee either, so this is a
     * strict improvement, not a behavior change).
     *
     * @return map of Vmp.id -> list of Amp under that Vmp (missing/empty for
     * VMPs with no AMPs)
     */
    public Map<Long, List<Amp>> findAmpsForVmpsBatch(List<Vmp> vmps) {
        Map<Long, List<Amp>> result = new HashMap<>();
        if (vmps == null || vmps.isEmpty()) {
            return result;
        }
        for (Vmp vmp : vmps) {
            if (vmp != null && vmp.getId() != null) {
                result.putIfAbsent(vmp.getId(), new ArrayList<>());
            }
        }
        Map<String, Object> m = new HashMap<>();
        m.put("vmps", vmps);
        m.put("ret", false);
        String jpql = "select amp "
                + " from Amp amp "
                + " where amp.retired=:ret "
                + " and amp.vmp in :vmps "
                + " order by amp.id";
        List<Amp> amps = ampFacade.findByJpql(jpql, m);
        if (amps == null) {
            return result;
        }
        for (Amp amp : amps) {
            if (amp.getVmp() == null || amp.getVmp().getId() == null) {
                continue;
            }
            Long vmpId = amp.getVmp().getId();
            result.computeIfAbsent(vmpId, id -> new ArrayList<>()).add(amp);
        }
        return result;
    }

    /**
     * Resolve the underlying AMP records for any pharmacy Item subclass,
     * <b>exactly</b> — an AMP (or Ampp) resolves to itself only. This preserves
     * brand-faithful stock lookup for prescription / discharge-dispensing flows
     * (e.g. {@code PharmacySaleBhtController.findFefoStockDtosForItem},
     * {@code PatientEncounterController}), where the prescribed brand must not be
     * silently swapped for a sibling. VMP/VMPP/VTM/ATM still resolve to every AMP
     * under that node, as those are inherently generic.
     *
     * <p>For the on-demand "Alternatives" substitute panel, which deliberately
     * offers sibling brands of the same VMP for the cashier to choose, use
     * {@link #resolveSubstituteAmps(Item)} instead.
     *
     * @param item item to resolve
     * @return list of AMP objects, or an empty list if none found
     */
    public List<Amp> resolveAmps(Item item) {
        return resolveAmps(item, null);
    }

    /**
     * Cache-aware overload of {@link #resolveAmps(Item)} — behaves
     * identically, except the {@code Vmp} and {@code Vmpp}-derived-{@code Vmp}
     * branches consult {@code vmpAmpCache} (as produced by
     * {@link #findAmpsForVmpsBatch(List)}) before falling back to
     * {@link #findAmpsForVmp(Vmp)}. Pass {@code null} for the cache to get
     * the exact behavior of {@link #resolveAmps(Item)}. Added to fix the N+1
     * pattern in {@code PharmacySaleBhtController.generateIssueBillComponentsForBhtRequest}
     * — {@code Vtm}/{@code Atm} branches are out of scope (not part of the
     * confirmed hot path for ward BHT requests) and stay uncached.
     *
     * @param item item to resolve
     * @param vmpAmpCache pre-batched Vmp.id -> Amp list cache, or null to
     * always query
     * @return list of AMP objects, or an empty list if none found
     */
    public List<Amp> resolveAmps(Item item, Map<Long, List<Amp>> vmpAmpCache) {
        if (item == null) {
            return new ArrayList<>();
        }

        if (item instanceof Amp) {
            List<Amp> list = new ArrayList<>();
            list.add((Amp) item);
            return list;
        }

        if (item instanceof Ampp) {
            Amp amp = ((Ampp) item).getAmp();
            if (amp == null) {
                return new ArrayList<>();
            }
            List<Amp> list = new ArrayList<>();
            list.add(amp);
            return list;
        }

        if (item instanceof Vmp) {
            Vmp vmp = (Vmp) item;
            if (vmpAmpCache != null && vmp.getId() != null && vmpAmpCache.containsKey(vmp.getId())) {
                return vmpAmpCache.get(vmp.getId());
            }
            List<Amp> amps = findAmpsForVmp(vmp);
            return amps == null ? new ArrayList<>() : amps;
        }

        if (item instanceof Vmpp) {
            Vmpp vmpp = (Vmpp) item;
            Vmp vmp = vmpp.getVmp();
            if (vmp == null) {
                return new ArrayList<>();
            }
            if (vmpAmpCache != null && vmp.getId() != null && vmpAmpCache.containsKey(vmp.getId())) {
                return vmpAmpCache.get(vmp.getId());
            }
            List<Amp> amps = findAmpsForVmp(vmp);
            return amps == null ? new ArrayList<>() : amps;
        }

        if (item instanceof Vtm) {
            return findAmpsForVtm((Vtm) item);
        }

        if (item instanceof Atm) {
            return findAmpsForAtm((Atm) item);
        }

        return new ArrayList<>();
    }

    /**
     * Resolve the candidate AMPs for the on-demand "Alternatives" substitute
     * panel (issue #21697). Unlike {@link #resolveAmps(Item)} this expands an
     * AMP / Ampp to itself <b>plus its sibling AMPs sharing the same VMP</b>
     * (alternative brands of the same virtual product), so the cashier can pick
     * a different brand. For VMP/VMPP/VTM/ATM the result is identical to
     * {@code resolveAmps} (those are already generic and cover every brand).
     *
     * <p>This is intentionally separate from {@code resolveAmps} so that
     * brand-faithful prescription / dispensing flows are never affected — only
     * the explicit substitute path opts into sibling expansion.
     *
     * @param item item to resolve substitute candidates for
     * @return AMP list including sibling brands, or empty if none found
     */
    public List<Amp> resolveSubstituteAmps(Item item) {
        if (item == null) {
            return new ArrayList<>();
        }
        if (item instanceof Amp) {
            return resolveAmpWithVmpSiblings((Amp) item);
        }
        if (item instanceof Ampp) {
            return resolveAmpWithVmpSiblings(((Ampp) item).getAmp());
        }
        // VMP / VMPP / VTM / ATM are already generic — same as exact resolution.
        return resolveAmps(item);
    }

    /**
     * Resolve an AMP to itself plus its sibling AMPs that share the same VMP
     * (true alternative brands of the same virtual product). The original AMP
     * is always included even if its VMP is null or has no siblings.
     */
    private List<Amp> resolveAmpWithVmpSiblings(Amp amp) {
        List<Amp> list = new ArrayList<>();
        if (amp == null) {
            return list;
        }
        list.add(amp);
        Vmp vmp = amp.getVmp();
        if (vmp == null) {
            return list;
        }
        List<Amp> siblings = findAmpsForVmp(vmp);
        if (siblings != null) {
            for (Amp sibling : siblings) {
                if (sibling != null && sibling.getId() != null
                        && !sibling.getId().equals(amp.getId())) {
                    list.add(sibling);
                }
            }
        }
        return list;
    }

    public List<Amp> findAmpsForVtm(Vtm vtm) {
        if (vtm == null) {
            return new ArrayList<>();
        }
        Map<String, Object> m = new HashMap<>();
        m.put("vtm", vtm);
        m.put("ret", false);

        // Primary path: VirtualProductIngredient join table
        String vpiJpql = "select vpi from VirtualProductIngredient vpi "
                + " where vpi.retired=:ret and vpi.vtm=:vtm";
        List<VirtualProductIngredient> vpis = virtualProductIngredientFacade.findByJpql(vpiJpql, m);
        List<Amp> allAmps = new ArrayList<>();
        if (vpis != null) {
            for (VirtualProductIngredient vpi : vpis) {
                if (vpi.getVmp() != null) {
                    List<Amp> amps = findAmpsForVmp(vpi.getVmp());
                    if (amps != null) {
                        allAmps.addAll(amps);
                    }
                }
            }
        }
        if (!allAmps.isEmpty()) {
            return allAmps;
        }

        // Fallback: VirtualProductIngredient table is unpopulated on many deployments.
        // VMPs carry a direct vtm reference (VMP.VTM_ID) — use that instead.
        String vmpJpql = "select vmp from Vmp vmp where vmp.retired=:ret and vmp.vtm=:vtm";
        List<Vmp> vmps = vmpFacade.findByJpql(vmpJpql, m);
        if (vmps != null) {
            for (Vmp vmp : vmps) {
                List<Amp> amps = findAmpsForVmp(vmp);
                if (amps != null) {
                    allAmps.addAll(amps);
                }
            }
        }
        return allAmps;
    }

    public List<Amp> findAmpsForAtm(Atm atm) {
        if (atm == null) {
            return new ArrayList<>();
        }
        Map<String, Object> m = new HashMap<>();
        m.put("atm", atm);
        m.put("ret", false);
        String jpql = "select amp from Amp amp "
                + " where amp.retired=:ret and amp.atm=:atm";
        return ampFacade.findByJpql(jpql, m);
    }

    public double calculateIssueQuantity(Prescription prescription, Amp targetAmp) {
        if (prescription == null || targetAmp == null) {
            return 0.0;
        }
        Double dose = prescription.getDose();
        if (dose == null || dose <= 0) {
            return 0.0;
        }
        double durationInHours = 0.0;
        if (prescription.getDuration() != null && prescription.getDuration() > 0
                && prescription.getDurationUnit() != null
                && prescription.getDurationUnit().getDurationInHours() != null
                && prescription.getDurationUnit().getDurationInHours() > 0) {
            durationInHours = prescription.getDuration() * prescription.getDurationUnit().getDurationInHours();
        }
        double frequencyInHours = 0.0;
        if (prescription.getFrequencyUnit() != null
                && prescription.getFrequencyUnit().getFrequencyInHours() != null
                && prescription.getFrequencyUnit().getFrequencyInHours() > 0) {
            frequencyInHours = prescription.getFrequencyUnit().getFrequencyInHours();
        }
        if (durationInHours <= 0 || frequencyInHours <= 0) {
            return 0.0;
        }
        double totalDoses = durationInHours / frequencyInHours;
        double strengthRatio = 1.0;
        Double prescribedStrength = null;
        if (prescription.getItem() != null) {
            prescribedStrength = prescription.getItem().getStrengthOfAnIssueUnit();
        }
        Double ampStrength = targetAmp.getStrengthOfAnIssueUnit();
        if (prescribedStrength != null && prescribedStrength > 0
                && ampStrength != null && ampStrength > 0) {
            strengthRatio = prescribedStrength / ampStrength;
        }
        double issueQty = dose * totalDoses * strengthRatio;
        return Math.ceil(issueQty);
    }

    public List<StockQty> getStockByQty(Amp item, double qty, Department department) {
        if (qty <= 0) {
            return new ArrayList<>();
        }
        String sql;
        Map m = new HashMap();
        m.put("i", item);
        m.put("d", department);
        m.put("q", 1.0);
        sql = "select s from Stock s where s.itemBatch.item=:i "
                + " and s.department=:d and s.stock >=:q order by s.itemBatch.dateOfExpire ";
        List<Stock> stocks = getStockFacade().findByJpqlWithoutCache(sql, m);
        List<StockQty> list = new ArrayList<>();
        double toAddQty = qty;
        for (Stock s : stocks) {
            if (s.getStock() >= toAddQty) {
                list.add(new StockQty(s, toAddQty));
                break;
            } else {
                toAddQty = toAddQty - s.getStock();
                list.add(new StockQty(s, s.getStock()));
                // //     deductFromStock(s.getItemBatch(), s.getStock(), department);
            }
        }
        return list;
    }

    /**
     * ⚠️⚠️⚠️ CRITICAL INVENTORY MANAGEMENT METHOD - DO NOT MODIFY ⚠️⚠️⚠️
     *
     * 🚨 WARNING TO ALL DEVELOPERS AND AI AGENTS: 🚨 This method handles
     * CRITICAL stock deduction operations that directly affect: - Real money
     * and financial reports - Regulatory compliance and audit trails -
     * Inventory accuracy across the entire system - Patient safety (stock
     * availability)
     *
     * 🛑 NEVER MODIFY THIS METHOD WITHOUT: 1. Senior developer + Financial
     * controller approval 2. Full backup and rollback plan 3. Extensive testing
     * with audit verification 4. Regulatory compliance review
     *
     * 📋 This method correctly handles: - Stock level validation (prevents
     * negative stock) - Database consistency with editAndCommit - Audit trail
     * creation via addToStockHistory - Proper error handling with boolean
     * return
     *
     * 🚨 CRITICAL RULE FOR AMP/AMPP HANDLING: 🚨 ❌ DO NOT modify input
     * parameters (pbi.getBillItem().setItem()) in this method ❌ DO NOT add
     * AMP/AMPP conversion logic here ✅ Handle AMP/AMPP conversions in
     * CONTROLLERS before calling this method ✅ Ensure Stock objects passed to
     * this method are already associated with correct AMP items
     *
     * This method is FULLY TESTED and PRODUCTION STABLE. Any AMP/AMPP issues
     * should be resolved at the controller level, NOT here.
     */
    public boolean deductFromStock(Stock stock, double qty, PharmaceuticalBillItem pbi, Department d) {
        if (stock == null) {
            return false;
        }

        if (stock.getId() == null) {
            return false;
        }

        if (stock.getStock() < qty) {
            return false;
        }

        // This is wrong. We can not alter the item referance of the bill item. It is something entered by the user.
//        if (pbi != null && pbi.getBillItem() != null && pbi.getBillItem().getItem() != null) {
//            Item originalItem = pbi.getBillItem().getItem();
//            if (originalItem instanceof Ampp) {
//                Item amp = ((Ampp) originalItem).getAmp();
//                if (amp != null) {
//                    pbi.getBillItem().setItem(amp);
//                }
//            }
//        }
        // Atomic check-and-decrement via JPQL UPDATE to prevent TOCTOU races
        // where the in-memory Stock is stale vs the committed DB value (issue:
        // Cetapin XR 500mg batch 1528539 went to -144 on 2025-10-12).
        // Using a conditional UPDATE avoids loading the full EAGER cascade
        // (Stock → ItemBatch → Item → ...) that findWithoutCache triggered,
        // cutting per-item cold latency from ~800ms to ~50ms. Issue #20138.
        // The WHERE s.stock >= :qty clause is the atomicity guard — 0 rows
        // updated means insufficient stock at commit time.
        Map<String, Object> params = new HashMap<>();
        params.put("qty", qty);
        params.put("id", stock.getId());
        int updated = getStockFacade().updateByJpql(
                "UPDATE Stock s SET s.stock = s.stock - :qty WHERE s.id = :id AND s.stock >= :qty",
                params);
        if (updated == 0) {
            return false;
        }
        addToStockHistory(pbi, stock, d);
        return true;
    }

    public boolean deductFromStockWithoutHistory(Stock stock, double qty, PharmaceuticalBillItem pbi, Department d) {
        if (stock == null) {
            return false;
        }

        if (stock.getId() == null) {
            return false;
        }

        if (stock.getStock() < qty) {
            return false;
        }
        // Re-check with fresh DB state (see deductFromStock for rationale).
        stock = getStockFacade().findWithoutCache(stock.getId());
        if (stock == null || stock.getStock() < qty) {
            return false;
        }
        stock.setStock(stock.getStock() - qty);
        getStockFacade().editAndCommit(stock);
        return true;
    }

    /**
     * Returns all Stock records across every department for a given ItemBatch.
     * Used by rate-adjustment workflows to record stock history in every
     * department affected by the shared ItemBatch rate change.
     */
    public List<Stock> getStocksForItemBatch(ItemBatch itemBatch) {
        if (itemBatch == null || itemBatch.getId() == null) {
            return java.util.Collections.emptyList();
        }
        String jpql = "select s from Stock s where s.itemBatch.id = :batchId and s.stock > 0";
        java.util.Map<String, Object> params = new java.util.HashMap<>();
        params.put("batchId", itemBatch.getId());
        List<Stock> result = getStockFacade().findByJpql(jpql, params);
        return result != null ? result : java.util.Collections.emptyList();
    }

    /**
     * 🏥 CRITICAL AUDIT TRAIL METHOD - HANDLE WITH EXTREME CARE 🏥
     *
     * 🚨 WARNING TO ALL DEVELOPERS AND AI AGENTS: 🚨 This method creates
     * REGULATORY COMPLIANCE audit trails that are: - Required for government
     * health inspections - Used in financial audits and regulatory reporting -
     * Critical for pharmaceutical inventory compliance - Essential for bin card
     * accuracy and stock tracking
     *
     * ✅ THIS METHOD CORRECTLY HANDLES AMP/AMPP CONVERSION: - Converts AMPP
     * items to AMP for consistent audit trails - Maintains proper
     * pharmaceutical inventory standards - Ensures bin cards show unified
     * AMP-based tracking - Does NOT modify original billItem references
     *
     * 🛑 DO NOT MODIFY UNLESS: 1. You have senior developer + regulatory
     * compliance approval 2. You understand pharmaceutical AMP/AMPP inventory
     * standards 3. You have tested extensively with audit trail verification 4.
     * You can ensure continued regulatory compliance
     *
     * 📋 Current Implementation Status: ✅ FULLY TESTED & PRODUCTION STABLE This
     * AMP conversion logic was added June 1, 2025 to fix Issue #12641 and has
     * been thoroughly tested in production environments.
     */
    public void addToStockHistory(PharmaceuticalBillItem phItem, Stock stock, Department d) {
        if (phItem == null || phItem.getBillItem() == null || phItem.getBillItem().getItem() == null) {
            return;
        }

        // Resolve AMP if item is an AMPP
        Item originalItem = phItem.getBillItem().getItem();
        Item amp = originalItem instanceof Ampp ? ((Ampp) originalItem).getAmp() : originalItem;

        StockHistory sh = new StockHistory();
        Date now = new Date();
        Calendar cal = Calendar.getInstance();

        sh.setHistoryType(resolveStockHistoryType(phItem));
        sh.setFromDate(now);
        sh.setPbItem(phItem);
        sh.setHxDate(cal.get(Calendar.DATE));
        sh.setHxMonth(cal.get(Calendar.MONTH));
        sh.setHxWeek(cal.get(Calendar.WEEK_OF_YEAR));
        sh.setHxYear(cal.get(Calendar.YEAR));

        sh.setStockAt(now);
        sh.setCreatedAt(now);
        sh.setDepartment(d);
        sh.setInstitution(d.getInstitution());

        Stock fetchedStock = getStockFacade().findWithoutCache(stock.getId());
        sh.setStockQty(fetchedStock.getStock());

        // Ensure AMP is used for item tracking
        sh.setItem(amp);
        sh.setItemBatch(fetchedStock.getItemBatch());

        double departmentItemStock = PharmacyBean.this.getItemStockQty(amp, d);
        double institutionItemStock = PharmacyBean.this.getItemStockQty(amp, d.getInstitution());
        double totalItemStock = getItemStockQty(amp);

        double departmentBatchStock = PharmacyBean.this.getBatchStockQty(fetchedStock.getItemBatch(), d);
        double institutionBatchStock = PharmacyBean.this.getBatchStockQty(fetchedStock.getItemBatch(), d.getInstitution());
        double totalBatchStock = getBatchStockQty(fetchedStock.getItemBatch());

        sh.setItemStock(departmentItemStock);
        sh.setInstitutionItemStock(institutionItemStock);
        sh.setTotalItemStock(totalItemStock);

        sh.setInstituionBatchQty(institutionBatchStock);
        sh.setTotalBatchQty(totalBatchStock);

        // Record itemBatch rates
        if (fetchedStock.getItemBatch() != null) {
            Double costRateObj = fetchedStock.getItemBatch().getCostRate();
            double costRate = costRateObj != null ? costRateObj : 0.0;
            double purchaseRate = fetchedStock.getItemBatch().getPurcahseRate();
            double retailSaleRate = fetchedStock.getItemBatch().getRetailsaleRate();

            sh.setCostRate(costRate);
            sh.setPurchaseRate(fetchedStock.getItemBatch().getPurcahseRate());
            sh.setRetailRate(fetchedStock.getItemBatch().getRetailsaleRate());
            sh.setWholesaleRate(fetchedStock.getItemBatch().getWholesaleRate());

            // Batch Stock Values
            sh.setStockSaleValue(sh.getStockQty() * sh.getRetailRate());
            sh.setStockCostValue(sh.getStockQty() * sh.getCostRate());
            sh.setStockPurchaseValue(sh.getStockQty() * sh.getPurchaseRate());

            // This is the Item Batch Stock value at retail rate of the department
            sh.setInstitutionBatchStockValueAtPurchaseRate(institutionBatchStock * purchaseRate);
            sh.setTotalBatchStockValueAtPurchaseRate(totalBatchStock * purchaseRate);

            sh.setInstitutionBatchStockValueAtSaleRate(institutionBatchStock * retailSaleRate);
            sh.setTotalBatchStockValueAtSaleRate(totalBatchStock * retailSaleRate);

            sh.setInstitutionBatchStockValueAtCostRate(institutionBatchStock * costRate);
            sh.setTotalBatchStockValueAtCostRate(totalBatchStock * costRate);

            // Item Stock Values - CORRECTED: Use weighted calculations across all batches
            sh.setItemStockValueAtPurchaseRate(getStockByPurchaseValue(amp, d));
            sh.setInstitutionItemStockValueAtPurchaseRate(getStockByPurchaseValue(amp, d.getInstitution()));
            sh.setTotalItemStockValueAtPurchaseRate(getStockByPurchaseValue(amp));

            sh.setItemStockValueAtCostRate(getStockByCostValue(amp, d));
            sh.setInstitutionItemStockValueAtCostRate(getStockByCostValue(amp, d.getInstitution()));
            sh.setTotalItemStockValueAtCostRate(getStockByCostValue(amp));

            sh.setItemStockValueAtSaleRate(getStockByRetailSaleValue(amp, d));
            sh.setInstitutionItemStockValueAtSaleRate(getStockByRetailSaleValue(amp, d.getInstitution()));
            sh.setTotalItemStockValueAtSaleRate(getStockByRetailSaleValue(amp));
        }

        if (sh.getId() == null) {
            getStockHistoryFacade().createAndFlush(sh);
        } else {
            getStockHistoryFacade().editAndCommit(sh);
        }

        phItem.setStockHistory(sh);
        getPharmaceuticalBillItemFacade().editAndCommit(phItem);
    }

    private HistoryType resolveStockHistoryType(PharmaceuticalBillItem phItem) {
        if (phItem == null || phItem.getBillItem() == null || phItem.getBillItem().getBill() == null) {
            return null;
        }
        BillType bt = phItem.getBillItem().getBill().getBillType();
        if (bt == null) return null;
        switch (bt) {
            case PharmacySale:
            case PharmacySaleWithoutStock:
                return HistoryType.Sale;
            case PharmacyIssue:
            case PharmacyTransferIssue:
                return HistoryType.Issue;
            case PharmacyGrnBill:
            case PharmacyGrnBillImport:
            case PharmacyGrnReturn:
            case PharmacyTransferReceive:
                return HistoryType.GoodReceive;
            default:
                return HistoryType.Stock;
        }
    }

    public void addToStockHistoryForCosting(BillItem billItem, Stock stock, Department d) {
        if (billItem == null) {
            return;
        }
        PharmaceuticalBillItem phItem = billItem.getPharmaceuticalBillItem();
        if (phItem == null) {
            return;
        }
        Item item = billItem.getItem();
        if (item == null) {
            return;
        }

        Item amp = item instanceof Ampp ? ((Ampp) item).getAmp() : item;

        StockHistory sh = new StockHistory();
        Date now = new Date();
        Calendar cal = Calendar.getInstance();

        sh.setFromDate(now);
        sh.setPbItem(phItem);
        sh.setHxDate(cal.get(Calendar.DATE));
        sh.setHxMonth(cal.get(Calendar.MONTH));
        sh.setHxWeek(cal.get(Calendar.WEEK_OF_YEAR));
        sh.setHxYear(cal.get(Calendar.YEAR));

        sh.setStockAt(now);
        sh.setCreatedAt(now);
        sh.setDepartment(d);
        sh.setInstitution(d.getInstitution());

        Stock fetchedStock = getStockFacade().findWithoutCache(stock.getId());
        sh.setStockQty(fetchedStock.getStock());

        // Ensure AMP is used for item tracking
        sh.setItem(amp);
        sh.setItemBatch(fetchedStock.getItemBatch());

        double departmentItemStock = PharmacyBean.this.getItemStockQty(amp, d);
        double institutionItemStock = PharmacyBean.this.getItemStockQty(amp, d.getInstitution());
        double totalItemStock = getItemStockQty(amp);

        double departmentBatchStock = PharmacyBean.this.getBatchStockQty(fetchedStock.getItemBatch(), d);
        double institutionBatchStock = PharmacyBean.this.getBatchStockQty(fetchedStock.getItemBatch(), d.getInstitution());
        double totalBatchStock = getBatchStockQty(fetchedStock.getItemBatch());

        sh.setItemStock(departmentItemStock);
        sh.setInstitutionItemStock(institutionItemStock);
        sh.setTotalItemStock(totalItemStock);

        sh.setInstituionBatchQty(institutionBatchStock);
        sh.setTotalBatchQty(totalBatchStock);

        // Record itemBatch rates
        if (fetchedStock.getItemBatch() != null) {
            Double costRateObj = fetchedStock.getItemBatch().getCostRate();
            double costRate = costRateObj != null ? costRateObj : 0.0;
            double purchaseRate = fetchedStock.getItemBatch().getPurcahseRate();
            double retailSaleRate = fetchedStock.getItemBatch().getRetailsaleRate();

            sh.setCostRate(costRate);
            sh.setPurchaseRate(fetchedStock.getItemBatch().getPurcahseRate());
            sh.setRetailRate(fetchedStock.getItemBatch().getRetailsaleRate());
            sh.setWholesaleRate(fetchedStock.getItemBatch().getWholesaleRate());

            // Batch Stock Values
            sh.setStockSaleValue(sh.getStockQty() * sh.getRetailRate());
            sh.setStockCostValue(sh.getStockQty() * sh.getCostRate());
            sh.setStockPurchaseValue(sh.getStockQty() * sh.getPurchaseRate());

            // This is the Item Batch Stock value at retail rate of the department
            sh.setInstitutionBatchStockValueAtPurchaseRate(institutionBatchStock * purchaseRate);
            sh.setTotalBatchStockValueAtPurchaseRate(totalBatchStock * purchaseRate);

            sh.setInstitutionBatchStockValueAtSaleRate(institutionBatchStock * retailSaleRate);
            sh.setTotalBatchStockValueAtSaleRate(totalBatchStock * retailSaleRate);

            sh.setInstitutionBatchStockValueAtCostRate(institutionBatchStock * costRate);
            sh.setTotalBatchStockValueAtCostRate(totalBatchStock * costRate);

            // Item Stock Values - CORRECTED: Use weighted calculations across all batches
            sh.setItemStockValueAtPurchaseRate(getStockByPurchaseValue(amp, d));
            sh.setInstitutionItemStockValueAtPurchaseRate(getStockByPurchaseValue(amp, d.getInstitution()));
            sh.setTotalItemStockValueAtPurchaseRate(getStockByPurchaseValue(amp));

            sh.setItemStockValueAtCostRate(getStockByCostValue(amp, d));
            sh.setInstitutionItemStockValueAtCostRate(getStockByCostValue(amp, d.getInstitution()));
            sh.setTotalItemStockValueAtCostRate(getStockByCostValue(amp));

            sh.setItemStockValueAtSaleRate(getStockByRetailSaleValue(amp, d));
            sh.setInstitutionItemStockValueAtSaleRate(getStockByRetailSaleValue(amp, d.getInstitution()));
            sh.setTotalItemStockValueAtSaleRate(getStockByRetailSaleValue(amp));
        }

        if (sh.getId() == null) {
            getStockHistoryFacade().createAndFlush(sh);
        } else {
            getStockHistoryFacade().editAndCommit(sh);
        }

        phItem.setStockHistory(sh);
        getPharmaceuticalBillItemFacade().editAndCommit(phItem);
    }

    public void addToStockHistory(PharmaceuticalBillItem phItem, Stock stock, Staff staff) {
        if (phItem == null) {
            return;
        }

        if (phItem.getBillItem() == null) {
            return;
        }

        if (phItem.getBillItem().getItem() == null) {
            return;
        }

        // Extract AMP (Actual Medicinal Product) even if input is AMPP (Pack) for stock calculations
        Item originalItem = phItem.getBillItem().getItem();
        Item amp = originalItem;
        if (amp instanceof Ampp) {
            amp = ((Ampp) amp).getAmp();
        }

        StockHistory sh = new StockHistory();
        sh.setHistoryType(resolveStockHistoryType(phItem));
        sh.setFromDate(Calendar.getInstance().getTime());
        sh.setPbItem(phItem);
        sh.setHxDate(Calendar.getInstance().get(Calendar.DATE));
        sh.setHxMonth(Calendar.getInstance().get(Calendar.MONTH));
        sh.setHxWeek(Calendar.getInstance().get(Calendar.WEEK_OF_YEAR));
        sh.setHxYear(Calendar.getInstance().get(Calendar.YEAR));
        sh.setStockAt(Calendar.getInstance().getTime());
        sh.setStaff(staff);

        Stock fetchedStock = getStockFacade().findWithoutCache(stock.getId());

        sh.setStockQty(fetchedStock.getStock());

        // Use AMP for stock calculations since stocks are stored for AMPs only
        // Defensive null checks for Bill and related references
        Bill bill = phItem.getBillItem().getBill();
        Department billDepartment = null;
        Institution billInstitution = null;
        if (bill != null) {
            billDepartment = bill.getDepartment();
            Department fromDepartment = bill.getFromDepartment();
            if (fromDepartment != null) {
                billInstitution = fromDepartment.getInstitution();
            }
        }

        double departmentItemStock = 0.0;
        double institutionItemStock = 0.0;
        double totalItemStock = getItemStockQty(amp);

        if (billDepartment != null) {
            departmentItemStock = getItemStockQty(amp, billDepartment);
        }
        if (billInstitution != null) {
            institutionItemStock = getItemStockQty(amp, billInstitution);
        }

        sh.setItemStock(departmentItemStock);
        // Store AMP for consistency with department-based history methods
        sh.setItem(amp);
        sh.setItemBatch(fetchedStock.getItemBatch());
        sh.setCreatedAt(new Date());
        sh.setInstitutionItemStock(institutionItemStock);
        sh.setTotalItemStock(totalItemStock);

        // Calculate stock values at different rates
        if (fetchedStock.getItemBatch() != null) {
            double purchaseRate = fetchedStock.getItemBatch().getPurcahseRate();
            Double costRateObj = fetchedStock.getItemBatch().getCostRate();
            double costRate = costRateObj != null ? costRateObj : 0.0;
            double retailSaleRate = fetchedStock.getItemBatch().getRetailsaleRate();

            sh.setItemStockValueAtPurchaseRate(departmentItemStock * purchaseRate);
            sh.setInstitutionItemStockValueAtPurchaseRate(institutionItemStock * purchaseRate);
            sh.setTotalItemStockValueAtPurchaseRate(totalItemStock * purchaseRate);

            sh.setItemStockValueAtCostRate(departmentItemStock * costRate);
            sh.setInstitutionItemStockValueAtCostRate(institutionItemStock * costRate);
            sh.setTotalItemStockValueAtCostRate(totalItemStock * costRate);

            sh.setItemStockValueAtSaleRate(departmentItemStock * retailSaleRate);
            sh.setInstitutionItemStockValueAtSaleRate(institutionItemStock * retailSaleRate);
            sh.setTotalItemStockValueAtSaleRate(totalItemStock * retailSaleRate);
        }
        if (sh.getId() == null) {
            getStockHistoryFacade().createAndFlush(sh);
        } else {
            getStockHistoryFacade().editAndFlush(sh);
        }

        phItem.setStockHistory(sh);
        getPharmaceuticalBillItemFacade().editAndCommit(phItem);
    }

    //
    /**
     * ⚠️⚠️⚠️ CRITICAL INVENTORY MANAGEMENT METHOD - DO NOT MODIFY ⚠️⚠️⚠️
     *
     * 🚨 WARNING TO ALL DEVELOPERS AND AI AGENTS: 🚨 This method handles
     * CRITICAL stock addition operations that directly affect: - Real money and
     * financial reports - Regulatory compliance and audit trails - Inventory
     * accuracy across the entire system - Purchase order and GRN processing
     *
     * 🛑 NEVER MODIFY THIS METHOD WITHOUT: 1. Senior developer + Financial
     * controller approval 2. Full backup and rollback plan 3. Extensive testing
     * with audit verification 4. Regulatory compliance review
     *
     * 📋 This method correctly handles: - Stock level addition with proper
     * validation - Database consistency with editAndFlush - Audit trail
     * creation via addToStockHistory - Proper error handling with boolean
     * return
     *
     * 🚨 CRITICAL RULE FOR AMP/AMPP HANDLING: 🚨 ❌ DO NOT modify input
     * parameters (pbi.getBillItem().setItem()) in this method ❌ DO NOT add
     * AMP/AMPP conversion logic here ✅ Handle AMP/AMPP conversions in
     * CONTROLLERS before calling this method ✅ Ensure Stock objects passed to
     * this method are already associated with correct AMP items
     *
     * This method is FULLY TESTED and PRODUCTION STABLE. Any AMP/AMPP issues
     * should be resolved at the controller level, NOT here.
     */
    public boolean addToStock(Stock stock, double qty, PharmaceuticalBillItem pbi, Department d) {
        if (stock == null) {
            return false;
        }
        if (stock.getStock() == null) {
            return false;
        }
        if (stock.getId() == null) {
            return false;
        }
        stock = getStockFacade().findWithoutCache(stock.getId());
        stock.setStock(stock.getStock() + qty);
        getStockFacade().editAndFlush(stock);
        addToStockHistory(pbi, stock, d);
        return true;
    }

    @Deprecated
    public boolean addToStockWithoutHistory(Stock stock, double qty, PharmaceuticalBillItem pbi, Department d) {
        if (stock == null) {
            return false;
        }
        if (stock.getStock() == null) {
            return false;
        }

        if (stock.getId() == null) {
            return false;
        }
        stock = getStockFacade().findWithoutCache(stock.getId());
        stock.setStock(stock.getStock() + qty);
        getStockFacade().editAndCommit(stock);
        return true;
    }

    public double getWholesaleRate(Item item, Department department) {
        return 0.0;
    }

    public double getRetailRate(ItemBatch batch, Department department) {
        return 0.0;
    }

    public double getSaleRate(ItemBatch batch, Department department) {
        return 0.0;
    }

    public double getWholesaleRate(ItemBatch batch, Department department) {
        return 0.0;
    }

    public double getPurchaseRate(ItemBatch batch, Department department) {
        String sql;
        sql = "Select s from Stock s where s.itemBatch=:b and s.department=:d";
        Map m = new HashMap();
        m.put("b", batch);
        m.put("d", department);
        Stock s = getStockFacade().findFirstByJpql(sql, m);
        if (s == null) {
            return 10.0;
        } else {
            return s.getItemBatch().getPurcahseRate();
        }
    }

    public void reSetPurchaseRate(ItemBatch batch, Department department) {
    }

    public void reSetRetailRate(ItemBatch batch, Department department) {
    }

    public void setPurchaseRate(ItemBatch batch, Department department) {
    }

    public void setPurchaseRate(Item item, Department department) {
    }

    public void setRetailRate(Item item, Department department) {
    }

    public void setSaleRate(Item item, Department department) {
    }

    public void setWholesaleRate(Item item, Department department) {
    }

    public void setRetailRate(ItemBatch batch, Department department) {
    }

    public void setSaleRate(ItemBatch batch, Department department) {
    }

    public void setWholesaleRate(ItemBatch batch, Department department) {
    }

    public ItemBatch getItemBatch(Date doe, String batchNo, Item item) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        String jpql;
        Map<String, Object> params = new HashMap<>();
        jpql = "Select ib from ItemBatch ib where ib.item=:i and ib.dateOfExpire=:doe and ib.batchNo=:batchNo";
        params.put("i", item);
        params.put("batchNo", batchNo);
        params.put("doe", doe);
        ItemBatch ib = getItemBatchFacade().findFirstByJpql(jpql, params, true);
        if (ib == null) {
            ib = new ItemBatch();
            ib.setDateOfExpire(doe);
            ib.setBatchNo(batchNo);
            ib.setItem(item);
            getItemBatchFacade().createAndFlush(ib);
        }
        return ib;
    }

    public ItemBatch getItemBatch(Date doe, double salePrice, double purchasePrice, Item item) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        String jpql;
        Map<String, Object> params = new HashMap<>();
        jpql = "Select ib from ItemBatch ib where ib.item=:i and ib.dateOfExpire=:doe and ib.purcahseRate=:pr and ib.retailsaleRate=:rr";
        params.put("i", item);
        params.put("pr", purchasePrice);
        params.put("rr", salePrice);
        params.put("doe", doe);
        ItemBatch ib = getItemBatchFacade().findFirstByJpql(jpql, params, true);
        if (ib == null) {
            ib = new ItemBatch();
            ib.setDateOfExpire(doe);
            ib.setPurcahseRate(purchasePrice);
            ib.setRetailsaleRate(salePrice);
            ib.setItem(item);
            getItemBatchFacade().createAndFlush(ib);
        }
        return ib;
    }

    public VmppFacade getVmppFacade() {
        return vmppFacade;
    }

    public void setVmppFacade(VmppFacade vmppFacade) {
        this.vmppFacade = vmppFacade;
    }

    public Vmpp getVmpp(Ampp ampp, MeasurementUnit packUnit) {
        String jpql;
        Map<String, Object> params = new HashMap<>();
        params.put("vmp", ampp.getAmp().getVmp());
        params.put("s", packUnit);
        params.put("d", ampp.getDblValue());
        jpql = "select v from Vmpp v where v.retired=false and v.vmp =:vmp and v.dblValue =:d and v.packUnit=:s";
        Vmpp v = getVmppFacade().findFirstByJpql(jpql, params);
        if (v == null) {
            v = new Vmpp();
            v.setVmp(ampp.getAmp().getVmp());
            v.setDblValue(ampp.getDblValue());
            v.setPackUnit(packUnit);
            // Name it from the pack unit passed in, as the item API's find-or-create does. It used
            // ampp.getVmpp().getPackUnit(), which is null for a new AMPP, and the swallowed
            // exception left the VMPP without a name (#25205).
            Vmp vmp = ampp.getAmp().getVmp();
            String vmpName = vmp != null && vmp.getName() != null ? vmp.getName() : "";
            String unitName = packUnit != null && packUnit.getName() != null ? packUnit.getName() : "";
            v.setName(vmpName + " (" + ampp.getDblValue() + " " + unitName + ")");
            v.setCreatedAt(Calendar.getInstance().getTime());
            getVmppFacade().create(v);
        }
        return v;
    }

    public double getOrderingQty(Item item, Department department) {
//        double qty = 10;
//        if (item instanceof Ampp) {
//            qty /= item.getDblValue();
//        }
//        return (double) qty;
        return 0;
    }

    public double getMaximumPurchasePriceChange() {
        return 50.0;
    }

    public double getMaximumRetailPriceChange() {
        return configOptionApplicationController.getDoubleValueByKey("Maximum Retail Price Change Percentage", 15.0);
    }

    public void setMaximumGrnPriceChange() {
    }

    public void recordPrice() {
    }

    public ItemFacade getItemFacade() {
        return itemFacade;
    }

    public void setItemFacade(ItemFacade itemFacade) {
        this.itemFacade = itemFacade;
    }

    public AmpFacade getAmpFacade() {
        return ampFacade;
    }

    public void setAmpFacade(AmpFacade ampFacade) {
        this.ampFacade = ampFacade;
    }

    public ItemBatchFacade getItemBatchFacade() {
        return itemBatchFacade;
    }

    public void setItemBatchFacade(ItemBatchFacade itemBatchFacade) {
        this.itemBatchFacade = itemBatchFacade;
    }

    public PharmaceuticalBillItemFacade getPharmaceuticalBillItemFacade() {
        return pharmaceuticalBillItemFacade;
    }

    public void setPharmaceuticalBillItemFacade(PharmaceuticalBillItemFacade pharmaceuticalBillItemFacade) {
        this.pharmaceuticalBillItemFacade = pharmaceuticalBillItemFacade;
    }

    public ItemsDistributorsFacade getItemsDistributorsFacade() {
        return itemsDistributorsFacade;
    }

    public void setItemsDistributorsFacade(ItemsDistributorsFacade itemsDistributorsFacade) {
        this.itemsDistributorsFacade = itemsDistributorsFacade;
    }

    public CategoryFacade getCategoryFacade() {
        return categoryFacade;
    }

    public void setCategoryFacade(CategoryFacade categoryFacade) {
        this.categoryFacade = categoryFacade;
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public BillFinanceDetailsFacade getBillFinanceDetailsFacade() {
        return billFinanceDetailsFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public BillItemFacade getBillItemFacade() {
        return billItemFacade;
    }

    public void setBillItemFacade(BillItemFacade billItemFacade) {
        this.billItemFacade = billItemFacade;
    }

    public PharmaceuticalItemCategory getPharmaceuticalCategoryByName(String name, boolean createNew) {
        if (name == null || name.trim().isEmpty()) {
            return null;
        }
        name = name.trim();
        PharmaceuticalItemCategory cat;
        Map m = new HashMap();

        m.put("name", name.toUpperCase());
        name = name.replaceAll("\'", "");
        name = name.replaceAll("\"", "");
        String j = "SELECT c FROM PharmaceuticalItemCategory c Where (c.name)=:name ";

        try {
            cat = getPharmaceuticalItemCategoryFacade().findFirstByJpql(j, m);
        } catch (Exception e) {
            //System.out.println("error = " + e.getMessage());
            //System.out.println("name = " + name);
            return null;
        }

        if (cat == null && createNew) {
            cat = new PharmaceuticalItemCategory();
            cat.setRetired(false);
            cat.setName(name);
            try {
                getPharmaceuticalItemCategoryFacade().create(cat);
            } catch (Exception e) {
                return null;
            }
        } else if (cat != null) {
            cat.setRetired(false);
            cat.setName(name);
            getPharmaceuticalItemCategoryFacade().edit(cat);
        }
        return cat;
    }

    public PharmaceuticalItemType getPharmaceuticalItemTypeByName(String name, boolean createNew) {
        if (name == null || name.trim().isEmpty()) {
            return null;
        }
        name = name.trim();
        PharmaceuticalItemType cat = null;
        String j = "SELECT c FROM PharmaceuticalItemType c Where (c.name) = :n";
        Map m = new HashMap();
        m.put("n", name.trim().toUpperCase());
        try {
            cat = pharmaceuticalItemTypeFacade.findFirstByJpql(j, m);

        } catch (Exception e) {
            return null;
        }

        if (cat == null && createNew) {
            cat = new PharmaceuticalItemType();
            cat.setName(name);
            pharmaceuticalItemTypeFacade.create(cat);
        } else if (cat != null) {
            cat.setRetired(false);
            cat.setName(name);
            pharmaceuticalItemTypeFacade.edit(cat);
        }
        return cat;
    }

    public PharmaceuticalItemType getPharmaceuticalItemTypeByName(String name) {
        return getPharmaceuticalItemTypeByName(name, true);
    }

    public StoreItemCategory getStoreItemCategoryByName(String name, boolean createNew) {
        if (name == null || name.trim().isEmpty()) {
            return null;
        }
        name = name.trim();
        StoreItemCategory cat;
        Map<String, Object> params = new HashMap<>();
        params.put("name", name.toUpperCase());
        cat = getStoreItemCategoryFacade().findFirstByJpql("SELECT c FROM StoreItemCategory c Where (c.name) = :name", params);
        if (cat == null && createNew) {
            cat = new StoreItemCategory();
            cat.setName(name);
            getStoreItemCategoryFacade().create(cat);
        } else if (cat != null) {
            cat.setRetired(false);
            cat.setName(name);
            getStoreItemCategoryFacade().edit(cat);
        }
        return cat;
    }

    public PharmaceuticalItemCategory getPharmaceuticalCategoryByName(String name) {
        return getPharmaceuticalCategoryByName(name, true);
    }

    public StoreItemCategory getStoreItemCategoryByName(String name) {
        return getStoreItemCategoryByName(name, true);
    }

    public MeasurementUnit getUnitByName(String name, boolean createNew) {
        if (name == null || name.trim().isEmpty()) {
            return null;
        }
        MeasurementUnit m;
        name = name.trim();
        String sql;
        Map map = new HashMap();
        sql = "SELECT c FROM MeasurementUnit c Where (c.name) =:n ";
        map.put("n", name.toUpperCase());
        m = getMeasurementUnitFacade().findFirstByJpql(sql, map);
        if (m == null && createNew) {
            m = new MeasurementUnit();
            m.setName(name);
            getMeasurementUnitFacade().create(m);
        } else if (m != null) {
            m.setName(name);
            m.setRetired(false);
            getMeasurementUnitFacade().edit(m);
        }
        return m;
    }

    public MeasurementUnit getUnitByName(String name) {
        return getUnitByName(name, true);
    }

    public VirtualProductIngredientFacade getVirtualProductIngredientFacade() {
        return virtualProductIngredientFacade;
    }

    public void setVirtualProductIngredientFacade(VirtualProductIngredientFacade virtualProductIngredientFacade) {
        this.virtualProductIngredientFacade = virtualProductIngredientFacade;
    }

    public VmpFacade getVmpFacade() {
        return vmpFacade;
    }

    public void setVmpFacade(VmpFacade vmpFacade) {
        this.vmpFacade = vmpFacade;
    }

    public AmppFacade getAmppFacade() {
        return amppFacade;
    }

    public void setAmppFacade(AmppFacade amppFacade) {
        this.amppFacade = amppFacade;
    }

    public Vmpp getVmpp(Vmp vmp, double issueUnitsPerPack, MeasurementUnit packUnit) {
        if (vmp == null || packUnit == null || vmp.getCategory() == null) {
            //////System.out.println("vmp is " + vmp);
            //////System.out.println("pack unit is " + packUnit);
            //////System.out.println("vmp is " + vmp);
            if (vmp != null) {
                //////System.out.println("cat is " + vmp.getCategory());
            }
            return null;
        }
        String sql;
        Map m = new HashMap();
        m.put("v", vmp);
        m.put("u", packUnit);
        m.put("d", issueUnitsPerPack);
        sql = "select p from Vmpp p where p.vmp=:v and p.packUnit=:u and p.dblValue=:d";
        Vmpp vmpp = getVmppFacade().findFirstByJpql(sql, m);
        if (vmpp == null) {
            vmpp = new Vmpp();
            vmpp.setVmp(vmp);
            vmpp.setName(vmp.getName() + " " + vmp.getCategory().getName() + " (" + issueUnitsPerPack + " " + packUnit.getName() + ")");
            vmpp.setPackUnit(packUnit);
            vmpp.setCreatedAt(Calendar.getInstance().getTime());
            vmpp.setDblValue(issueUnitsPerPack);
            getVmppFacade().create(vmpp);
        } else {
            vmpp.setRetired(false);
            getVmppFacade().edit(vmpp);
        }
        return vmpp;
    }

    public Ampp getAmpp(Amp amp) {
        String sql = "select a from Ampp a where a.retired=false and a.amp.id=:ampId";
        Map<String, Object> params = new HashMap<>();
        params.put("ampId", amp.getId());
        return getAmppFacade().findFirstByJpql(sql, params);
    }

    public Ampp getAmpp(Amp amp, double issueUnitsPerPack, MeasurementUnit unit) {
        Vmpp vmpp = getVmpp(amp.getVmp(), issueUnitsPerPack, unit);
        Ampp ampp;
        String sql;
        Map m = new HashMap();
        m.put("v", vmpp);
        m.put("a", amp);
        sql = "select p from Ampp p where p.vmpp=:v and p.amp=:a";
        ampp = getAmppFacade().findFirstByJpql(sql, m);
        if (ampp == null) {
            ampp = new Ampp();
            ampp.setAmp(amp);
            ampp.setName(amp.getName() + " " + issueUnitsPerPack + amp.getMeasurementUnit() + unit.getName());
            ampp.setDblValue(issueUnitsPerPack);
            ampp.setMeasurementUnit(unit);
            ampp.setVmpp(vmpp);
            getAmppFacade().create(ampp);
        } else {
            ampp.setRetired(false);
            getAmppFacade().edit(ampp);
        }
        return ampp;
    }

    public Vmp getVmp(Vtm vtm, double strength, MeasurementUnit strengthUnit, PharmaceuticalItemCategory cat) {

        String sql;
        String vmpName = "";

        if (vtm != null && vtm.getName() != null) {
            vmpName += vtm.getName();
        }

        if (strength > 0.00000001) {
            vmpName += " " + strength;
        }

        if (strengthUnit != null && strengthUnit.getName() != null) {
            vmpName += (vmpName.isEmpty() ? "" : " ") + strengthUnit.getName();
        }

        if (cat != null && cat.getName() != null) {
            vmpName += (vmpName.isEmpty() ? "" : " ") + cat.getName();
        }

        vmpName = vmpName.trim();

        Map m = new HashMap();
        m.put("n", vmpName);
        m.put("v", vtm);
        sql = "select v "
                + "from Vmp v "
                + "where v.name=:n "
                + " and v.vtm=:v";
        Vmp vmp = vmpFacade.findFirstByJpql(sql, m);
        if (vmp == null) {
            vmp = new Vmp();
            vmp.setName(vmpName);
            vmp.setVtm(vtm);
            vmp.setCreatedAt(Calendar.getInstance().getTime());
            getVmpFacade().create(vmp);
        }
        return vmp;
    }

    public Vtm getVtmByName(String name, boolean createNew) {
        if (name == null || name.trim().isEmpty()) {
            return null;
        }
        name = name.trim();
        Vtm vtm = null;
        Map m = new HashMap();
        m.put("n", name.toUpperCase());
        vtm = getVtmFacade().findFirstByJpql("SELECT c FROM Vtm c Where (c.name) =:n ", m);
        if (vtm == null && createNew) {
            vtm = new Vtm();
            vtm.setName(name);
            getVtmFacade().create(vtm);
        } else if (vtm != null) {
            vtm.setName(name);
            vtm.setRetired(false);
            getVtmFacade().edit(vtm);
        }
        return vtm;
    }

    public Vtm getVtmByName(String name) {
        return getVtmByName(name, true);
    }

    public MeasurementUnitFacade getMeasurementUnitFacade() {
        return measurementUnitFacade;
    }

    public void setMeasurementUnitFacade(MeasurementUnitFacade measurementUnitFacade) {
        this.measurementUnitFacade = measurementUnitFacade;
    }

    public VtmFacade getVtmFacade() {
        return VtmFacade;
    }

    public void setVtmFacade(VtmFacade VtmFacade) {
        this.VtmFacade = VtmFacade;
    }

    public BillItem getLastPurchaseItem(Item item, Department dept) {
        if (item == null || dept == null) {
            return null;
        }

        Map<String, Object> params = new HashMap<>();
        String jpql = "SELECT bi "
                + "FROM BillItem bi "
                + "WHERE bi.retired = false "
                + "AND bi.bill.cancelled = false "
                + "AND bi.item = :i "
                + "AND bi.bill.department = :d "
                + "AND (bi.bill.billType = :t OR bi.bill.billType = :t1) "
                + "ORDER BY bi.id DESC";

        params.put("i", item);
        params.put("d", dept);
        params.put("t", BillType.PharmacyGrnBill);
        params.put("t1", BillType.PharmacyPurchaseBill);

        BillItem bi = getBillItemFacade().findFirstByJpql(jpql, params);

        // If not found, fallback to search without department
        if (bi == null) {
            bi = getLastPurchaseItem(item); // call overload
        }

        return bi;
    }

    public BillItem getLastPurchaseItem(Item item) {
        if (item == null) {
            return null;
        }

        Map<String, Object> params = new HashMap<>();
        String jpql = "SELECT bi "
                + "FROM BillItem bi "
                + "WHERE bi.retired = false "
                + "AND bi.bill.cancelled = false "
                + "AND bi.item = :i "
                + "AND (bi.bill.billType = :t OR bi.bill.billType = :t1) "
                + "ORDER BY bi.id DESC";

        params.put("i", item);
        params.put("t", BillType.PharmacyGrnBill);
        params.put("t1", BillType.PharmacyPurchaseBill);

        return getBillItemFacade().findFirstByJpql(jpql, params);
    }

    /**
     * Fetches purchase, retail and cost rates for {@code rateItem} in a single
     * database query (manageCosting=true path) instead of three separate
     * entity-loading calls. Falls back to two PharmaceuticalBillItem queries
     * when manageCosting is disabled.
     *
     * @param rateItem the Amp or Vmp item used for rate lookup (callers must
     *                 resolve Ampp→Amp and Vmpp→Vmp before calling)
     * @param dept     department for the non-costing fallback query
     */
    public ItemRatesDTO getLastRatesForItem(Item rateItem, Department dept) {
        if (rateItem == null) {
            return new ItemRatesDTO(0.0, 0.0, 0.0);
        }
        boolean manageCosting = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);
        if (manageCosting) {
            String jpql = "SELECT f.lineGrossRate, f.retailSaleRate, f.totalCostRate "
                    + "FROM BillItem bi JOIN bi.billItemFinanceDetails f "
                    + "WHERE bi.retired = false "
                    + "AND bi.bill.cancelled = false "
                    + "AND bi.item = :i "
                    + "AND (bi.bill.billType = :t OR bi.bill.billType = :t1) "
                    + "ORDER BY bi.id DESC";
            Map<String, Object> params = new HashMap<>();
            params.put("i", rateItem);
            params.put("t", BillType.PharmacyGrnBill);
            params.put("t1", BillType.PharmacyPurchaseBill);
            List<?> rows = getBillItemFacade().findLightsByJpql(jpql, params, TemporalType.TIMESTAMP, 1);
            if (!rows.isEmpty()) {
                Object[] row = (Object[]) rows.get(0);
                double purchase = row[0] instanceof java.math.BigDecimal ? ((java.math.BigDecimal) row[0]).doubleValue() : 0.0;
                double retail   = row[1] instanceof java.math.BigDecimal ? ((java.math.BigDecimal) row[1]).doubleValue() : 0.0;
                double cost     = row[2] instanceof java.math.BigDecimal ? ((java.math.BigDecimal) row[2]).doubleValue() : 0.0;
                return new ItemRatesDTO(purchase, retail, cost);
            }
            return new ItemRatesDTO(0.0, 0.0, 0.0);
        } else {
            double purchaseRate = getLastPurchaseRateByPharmaceuticalBillItem(rateItem, dept);
            double retailRate   = getLastRetailRateByPharmaceuticalBillItem(rateItem, dept);
            return new ItemRatesDTO(purchaseRate, retailRate, purchaseRate);
        }
    }

    /**
     * Per-unit purchase, retail and cost rates from the newest GRN / Direct
     * Purchase line of an item, counting single units and packs together: for
     * an Amp or any of its Ampps, the lines of the Amp and of all its Ampps.
     * Cancellation bills are ignored. Multiply by the units per pack to price a
     * pack. With "Manage Costing" off the rates come from the item batch, which
     * is already per unit and shared by units and packs.
     *
     * @param item Amp, Ampp, Vmp or Vmpp
     * @param dept used only when "Manage Costing" is off
     */
    public ItemRatesDTO getLastUnitRatesIncludingPacks(Item item, Department dept) {
        Item rateItem = item;
        if (item instanceof Ampp && ((Ampp) item).getAmp() != null) {
            rateItem = ((Ampp) item).getAmp();
        } else if (item instanceof Vmpp && ((Vmpp) item).getVmp() != null) {
            rateItem = ((Vmpp) item).getVmp();
        }
        if (rateItem == null) {
            return new ItemRatesDTO(0.0, 0.0, 0.0);
        }
        if (!configOptionApplicationController.getBooleanValueByKey("Manage Costing", true)) {
            return getLastRatesForItem(rateItem, dept);
        }
        // One query per item id: with several ids at once the database reads bill items
        // backwards by id instead of using the item index.
        Map<String, Object> packParams = new HashMap<>();
        packParams.put("id", rateItem.getId());
        List<Long> itemIds = new ArrayList<>();
        itemIds.add(rateItem.getId());
        itemIds.addAll(getItemFacade().findLongValuesByJpql(
                "SELECT p.id FROM Ampp p WHERE p.amp.id = :id", packParams));
        String jpql = "SELECT f.lineGrossRate, f.retailSaleRate, f.retailSaleRatePerUnit, f.totalCostRate, f.unitsPerPack, bi.id "
                + "FROM BillItem bi JOIN bi.billItemFinanceDetails f "
                + "WHERE bi.retired = false "
                + "AND bi.bill.retired = false "
                + "AND bi.bill.cancelled = false "
                + "AND TYPE(bi.bill) <> :cancellation "
                + "AND bi.item.id = :id "
                + "AND (bi.bill.billType = :t OR bi.bill.billType = :t1) "
                + "ORDER BY bi.id DESC";
        Map<String, Object> params = new HashMap<>();
        params.put("cancellation", CancelledBill.class);
        params.put("t", BillType.PharmacyGrnBill);
        params.put("t1", BillType.PharmacyPurchaseBill);
        Object[] row = null;
        for (Long itemId : itemIds) {
            params.put("id", itemId);
            List<?> rows = getBillItemFacade().findLightsByJpql(jpql, params, TemporalType.TIMESTAMP, 1);
            if (!rows.isEmpty()) {
                Object[] candidate = (Object[]) rows.get(0);
                // Column 5 is bi.id: the highest id is the newest purchase line.
                if (row == null || ((Number) candidate[5]).longValue() > ((Number) row[5]).longValue()) {
                    row = candidate;
                }
            }
        }
        if (row == null) {
            return new ItemRatesDTO(0.0, 0.0, 0.0);
        }
        return ItemRatesDTO.perUnit((BigDecimal) row[0], (BigDecimal) row[1], (BigDecimal) row[2],
                (BigDecimal) row[3], (BigDecimal) row[4]);
    }

    public double getLastPurchaseRate(Item item, Department dept) {
        boolean manageCosting = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);
        if (manageCosting) {
            return getLastPurchaseRateByBillItemFinanceDetails(item, dept);
        } else {
            return getLastPurchaseRateByPharmaceuticalBillItem(item, dept);
        }
    }

    public double getLastCostRate(Item item, Department dept) {
        boolean manageCosting = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);
        if (manageCosting) {
            return getLastCostRateByBillItemFinanceDetails(item, dept);
        } else {
            return getLastPurchaseRateByPharmaceuticalBillItem(item, dept);
        }
    }

    public double getLastPurchaseRateByPharmaceuticalBillItem(Item item, Department dept) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        Map m = new HashMap();
        String sql;
        sql = "Select bi.pharmaceuticalBillItem.itemBatch from BillItem bi where "
                + " bi.retired=false and bi.bill.cancelled=false "
                + " and bi.pharmaceuticalBillItem.itemBatch.item=:i "
                + " and (bi.bill.billType=:t or bi.bill.billType=:t1) "
                + " order by bi.id desc";
        m.put("i", item);
        m.put("t", BillType.PharmacyGrnBill);
        m.put("t1", BillType.PharmacyPurchaseBill);
        ItemBatch ii = getItemBatchFacade().findFirstByJpql(sql, m);
        if (ii != null) {
            return (double) ii.getPurcahseRate();
        } else {
            return 0.0f;
        }
    }
// ChatGPT contributed: Improved for type safety, null checks, and clarity

    public double getLastRetailRateByBillItemFinanceDetails(Item item, Department dept) {
        if (item == null) {
            return 0.0;
        }

        Map<String, Object> parameters = new HashMap<>();
        String sql = "SELECT bi FROM BillItem bi "
                + "WHERE bi.retired = false "
                + "AND bi.bill.cancelled = false "
                + "AND bi.item = :i "
                + "AND (bi.bill.billType = :t OR bi.bill.billType = :t1) "
                + "ORDER BY bi.id DESC";

        parameters.put("i", item);
        parameters.put("t", BillType.PharmacyGrnBill);
        parameters.put("t1", BillType.PharmacyPurchaseBill);

        BillItem bi = getBillItemFacade().findFirstByJpql(sql, parameters);
        if (bi == null) {
            return 0.0;
        }

        BillItemFinanceDetails f = bi.getBillItemFinanceDetails();
        if (f == null || f.getRetailSaleRate() == null) {
            return getLastRetailRateByPharmaceuticalBillItem(item, dept);
        }

        return f.getRetailSaleRate().doubleValue();
    }

    public double getLastPurchaseRateByBillItemFinanceDetails(Item item, Department dept) {
        if (item == null) {
            return 0.0;
        }

        Map<String, Object> parameters = new HashMap<>();
        String sql = "SELECT bi FROM BillItem bi "
                + "WHERE bi.retired = false "
                + "AND bi.bill.cancelled = false "
                + "AND bi.item = :i "
                + "AND (bi.bill.billType = :t OR bi.bill.billType = :t1) "
                + "ORDER BY bi.id DESC";

        parameters.put("i", item);
        parameters.put("t", BillType.PharmacyGrnBill);
        parameters.put("t1", BillType.PharmacyPurchaseBill);

        BillItem bi = getBillItemFacade().findFirstByJpql(sql, parameters);
        if (bi == null) {
            return 0.0;
        }

        BillItemFinanceDetails f = bi.getBillItemFinanceDetails();
        if (f == null || f.getLineGrossRate() == null) {
            return 0.0;
        }

        return f.getLineGrossRate().doubleValue();
    }

    public double getLastCostRateByBillItemFinanceDetails(Item item, Department dept) {
        if (item == null) {
            return 0.0;
        }

        Map<String, Object> parameters = new HashMap<>();
        String sql = "SELECT bi FROM BillItem bi "
                + "WHERE bi.retired = false "
                + "AND bi.bill.cancelled = false "
                + "AND bi.item = :i "
                + "AND (bi.bill.billType = :t OR bi.bill.billType = :t1) "
                + "ORDER BY bi.id DESC";

        parameters.put("i", item);
        parameters.put("t", BillType.PharmacyGrnBill);
        parameters.put("t1", BillType.PharmacyPurchaseBill);

        BillItem bi = getBillItemFacade().findFirstByJpql(sql, parameters);
        if (bi == null) {
            return 0.0;
        }

        BillItemFinanceDetails f = bi.getBillItemFinanceDetails();
        if (f == null || f.getTotalCostRate() == null) {
            return 0.0;
        }

        return f.getTotalCostRate().doubleValue();
    }

    public double getLastPurchaseRate(Item item, Institution ins) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }

        Map m = new HashMap();
        String sql;
        sql = "Select bi.pharmaceuticalBillItem.itemBatch from BillItem bi where "
                + " bi.retired=false and bi.bill.cancelled=false "
                + " and bi.bill.department.institution=:ins "
                + " and bi.pharmaceuticalBillItem.itemBatch.item=:i "
                + " and (bi.bill.billType=:t or bi.bill.billType=:t1) "
                + " order by bi.id desc";
        m.put("i", item);
        m.put("ins", ins);
        m.put("t", BillType.PharmacyGrnBill);
        m.put("t1", BillType.PharmacyPurchaseBill);
        ItemBatch ii = getItemBatchFacade().findFirstByJpql(sql, m);
        // //System.err.println("d = " + ii.getPurcahseRate());
        if (ii != null) {
            return ii.getPurcahseRate();
        } else {
            return 0.0;
        }

    }

    public double getLastPurchaseRate(Item item, Department dept, boolean anyValueFromHirachi) {
        double d = getLastPurchaseRate(item, dept);
        if (d == 0) {
            d = getLastPurchaseRate(item, dept.getInstitution());
        }
        if (d == 0) {
            d = getLastPurchaseRate(item);
        }
        return d;
    }

    public double getLastPurchaseRate(Item item) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }

        Map m = new HashMap();
        String sql;
        sql = "Select bi.pharmaceuticalBillItem.itemBatch from BillItem bi where "
                + " bi.retired=false and bi.bill.cancelled=false "
                + " and bi.pharmaceuticalBillItem.itemBatch.item=:i "
                + " and (bi.bill.billType=:t or bi.bill.billType=:t1) "
                + " order by bi.id desc";
        m.put("i", item);
        m.put("t", BillType.PharmacyGrnBill);
        m.put("t1", BillType.PharmacyPurchaseBill);
        ItemBatch ii = getItemBatchFacade().findFirstByJpql(sql, m);
        if (ii != null) {
            return ii.getPurcahseRate();
        } else {
            return 0.0;
        }

    }

    public double getLastRetailRate(Item item, Institution ins) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        Map m = new HashMap();
        String sql;
        sql = "Select bi.pharmaceuticalBillItem.itemBatch from BillItem bi where "
                + " bi.retired=false and bi.bill.cancelled=false and bi.bill.department.institution=:ins "
                + " and bi.pharmaceuticalBillItem.itemBatch.item=:i"
                + " and (bi.bill.billType=:t or bi.bill.billType=:t1) "
                + " order by bi.id desc";
        m.put("i", item);
        m.put("ins", ins);
        m.put("t", BillType.PharmacyGrnBill);
        m.put("t1", BillType.PharmacyPurchaseBill);
        ItemBatch ii = getItemBatchFacade().findFirstByJpql(sql, m);
        if (ii != null) {
            return ii.getRetailsaleRate();
        } else {
            return 0.0;
        }

    }

    public double getLastRetailRate(Item item) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        Map m = new HashMap();
        String sql;
        sql = "Select bi.pharmaceuticalBillItem.itemBatch from BillItem bi where "
                + " bi.retired=false and bi.bill.cancelled=false "
                + " and bi.pharmaceuticalBillItem.itemBatch.item=:i"
                + " and (bi.bill.billType=:t or bi.bill.billType=:t1) "
                + " order by bi.id desc";
        m.put("i", item);
        m.put("t", BillType.PharmacyGrnBill);
        m.put("t1", BillType.PharmacyPurchaseBill);
        ItemBatch ii = getItemBatchFacade().findFirstByJpql(sql, m);
        if (ii != null) {
            return ii.getRetailsaleRate();
        } else {
            return 0.0;
        }

    }

    public double getLastRetailRate(Item item, Department dept) {
        boolean manageCosting = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);
        if (manageCosting) {
            return getLastRetailRateByBillItemFinanceDetails(item, dept);
        } else {
            return getLastRetailRateByPharmaceuticalBillItem(item, dept);
        }
    }

    public double getLastRetailRateByPharmaceuticalBillItem(Item item, Department dept) {
        if (item instanceof Ampp) {
            item = ((Ampp) item).getAmp();
        }
        Map m = new HashMap();
        String sql;
        sql = "Select bi.pharmaceuticalBillItem.itemBatch from BillItem bi where "
                + " bi.retired=false and bi.bill.cancelled=false and bi.bill.department=:d "
                + " and bi.pharmaceuticalBillItem.itemBatch.item=:i"
                + " and (bi.bill.billType=:t or bi.bill.billType=:t1) "
                + " order by bi.id desc";
        m.put("i", item);
        m.put("d", dept);
        m.put("t", BillType.PharmacyGrnBill);
        m.put("t1", BillType.PharmacyPurchaseBill);
        ItemBatch ii = getItemBatchFacade().findFirstByJpql(sql, m);
        // //System.err.println("d = " + ii.getPurcahseRate());
        if (ii != null) {
            return (double) ii.getRetailsaleRate();
        } else {
            return 0.0f;
        }

    }

    public double getLastRetailRate(Item item, Department dept, boolean anyValueFromHighrachy) {
        double d = getLastRetailRate(item, dept);
        if (d == 0) {
            getLastRetailRate(item, dept.getInstitution());
        }
        if (d == 0) {
            getLastRetailRate(item);
        }
        return d;
    }

    public StockHistoryFacade getStockHistoryFacade() {
        return stockHistoryFacade;
    }

    public void setStockHistoryFacade(StockHistoryFacade stockHistoryFacade) {
        this.stockHistoryFacade = stockHistoryFacade;
    }

    public StoreItemCategoryFacade getStoreItemCategoryFacade() {
        return storeItemCategoryFacade;
    }

    public void setStoreItemCategoryFacade(StoreItemCategoryFacade storeItemCategoryFacade) {
        this.storeItemCategoryFacade = storeItemCategoryFacade;
    }

    /**
     * Bulk stock availability method to replace individual N+1 queries for
     * stock lookups. Retrieves available stocks for all items in a single
     * query.
     *
     * @param items List of items to get stock availability for
     * @param department The department to check stock availability in
     * @return Map with item ID as key and list of stock availability DTOs as
     * value
     */
    public java.util.Map<Long, java.util.List<com.divudi.core.data.dto.StockAvailabilityDTO>> getBulkStockAvailability(
            java.util.List<com.divudi.core.entity.Item> items, com.divudi.core.entity.Department department) {

        if (items == null || items.isEmpty() || department == null) {
            return new java.util.HashMap<>();
        }

        // Resolve items to AMPs and get unique IDs
        java.util.List<Long> itemIds = items.stream()
                .map(item -> {
                    if (item instanceof com.divudi.core.entity.pharmacy.Ampp) {
                        com.divudi.core.entity.pharmacy.Ampp ampp = (com.divudi.core.entity.pharmacy.Ampp) item;
                        return ampp.getAmp() != null ? ampp.getAmp().getId() : item.getId();
                    } else {
                        return item.getId();
                    }
                })
                .filter(id -> id != null)
                .distinct()
                .collect(java.util.stream.Collectors.toList());

        if (itemIds.isEmpty()) {
            return new java.util.HashMap<>();
        }

        String sql = "SELECT "
                + "  i.id as itemId, "
                + "  s.id as stockId, "
                + "  ib.id as itemBatchId, "
                + "  ib.batchNo, "
                + "  ib.dateOfExpire, "
                + "  s.stock as availableStock, "
                + "  ib.purcahseRate as purchaseRate, "
                + "  ib.retailsaleRate as retailRate, "
                + "  ib.costRate, "
                + "  i.name as itemName, "
                + "  i.code as itemCode "
                + "FROM Stock s "
                + "JOIN s.itemBatch ib "
                + "JOIN ib.item i "
                + "WHERE i.id IN :itemIds "
                + "  AND s.department = :department "
                + "  AND s.stock >= 1.0 "
                + "  AND s.retired = false "
                + "  AND ib.retired = false "
                + "  AND i.retired = false "
                + "ORDER BY i.id, ib.dateOfExpire";

        java.util.Map<String, Object> params = new java.util.HashMap<>();
        params.put("itemIds", itemIds);
        params.put("department", department);

        try {
            java.util.List<Object[]> results = getStockFacade().findObjectArrayByJpql(sql, params, TemporalType.TIMESTAMP);

            return results.stream()
                    .map(row -> new com.divudi.core.data.dto.StockAvailabilityDTO(
                    (Long) row[0], // itemId
                    (Long) row[1], // stockId
                    (Long) row[2], // itemBatchId
                    (String) row[3], // batchNo
                    (java.util.Date) row[4], // dateOfExpire
                    (Double) row[5], // availableStock
                    (Double) row[6], // purchaseRate
                    (Double) row[7], // retailRate
                    (Double) row[8], // costRate
                    (String) row[9], // itemName
                    (String) row[10] // itemCode
            ))
                    .collect(java.util.stream.Collectors.groupingBy(
                            com.divudi.core.data.dto.StockAvailabilityDTO::getItemId
                    ));
        } catch (Exception e) {
// Log error and return empty map as fallback
            e.printStackTrace();
            return new java.util.HashMap<>();
        }
    }

}
