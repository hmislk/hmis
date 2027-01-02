/*
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.bean.pharmacy;

import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.bean.common.ConfigOptionController;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.SearchKeyword;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.PharmacyBean;
import com.divudi.core.entity.BillFinanceDetails;
import com.divudi.core.entity.BillItemFinanceDetails;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillFeePayment;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.pharmacy.ItemBatch;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.core.entity.pharmacy.Stock;
import com.divudi.core.facade.AmpFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillFeePaymentFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.CategoryFacade;
import com.divudi.core.facade.ItemBatchFacade;
import com.divudi.core.facade.ItemFacade;
import com.divudi.core.facade.ItemsDistributorsFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.facade.PharmaceuticalBillItemFacade;
import java.io.Serializable;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.entity.pharmacy.Ampp;
import com.divudi.core.util.BigDecimalUtil;
import com.divudi.core.util.CommonFunctions;
import com.divudi.service.BillService;
import com.divudi.bean.common.SearchController;
import com.divudi.core.entity.Request;
import com.divudi.core.util.GrnApprovalProgress;
import com.divudi.core.util.GrnStateCheck;
import com.divudi.service.pharmacy.GrnApprovalException;
import com.divudi.service.pharmacy.GrnReviewService;
import java.util.Collections;
import javax.ejb.EJBException;
import javax.faces.context.FacesContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import org.primefaces.event.RowEditEvent;

/**
 *
 * @author safrin
 */
@Named
@SessionScoped
public class GrnCostingController implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final int PRICE_SCALE = 6;

    private static final Logger LOGGER = Logger.getLogger(GrnCostingController.class.getName());

    @Inject
    private SessionController sessionController;
    @Inject
    private WebUserController webUserController;
    private BilledBill bill;
    @EJB
    private BillNumberGenerator billNumberBean;
    @EJB
    private BillFacade billFacade;
    @EJB
    private PharmaceuticalBillItemFacade pharmaceuticalBillItemFacade;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    private ItemFacade itemFacade;
    @EJB
    private CategoryFacade categoryFacade;
    @EJB
    private ItemBatchFacade itemBatchFacade;
    @EJB
    private PharmacyBean pharmacyBean;
    @EJB
    private AmpFacade ampFacade;
    @EJB
    private ItemsDistributorsFacade itemsDistributorsFacade;
    @EJB
    BillService billService;

    @EJB
    @Deprecated
    BillFeePaymentFacade billFeePaymentFacade;
    @EJB
    BillFeeFacade billFeeFacade;
    @EJB
    PaymentFacade paymentFacade;
//    @EJB
//    PharmacyCostingService pharmacyCostingService;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    ConfigOptionController configOptionController;

    public boolean isShowProfitInGrnBill() {
        return configOptionApplicationController.getBooleanValueByKey("Show Profit Percentage in GRN", true);
    }

    /**
     * Wrapper for PharmacyCostingService.calculateProfitMarginForPurchases to
     * be used in JSF.
     *
     * @param bi
     * @return
     */
    public double calculateProfitMargin(BillItem bi) {
        return calculateProfitMarginForPurchases(bi);
    }

//    public double calculateProfitMargin(BillItem bi) {
//        return pharmacyCostingService.calculateProfitMarginForPurchases(bi);
//    }
    /////////////////
    private Bill approveBill;
    private Request sendBackRecord;
    private String reviewReason;
    @Inject
    private SearchController searchController;
    @EJB
    private GrnReviewService grnReviewService;
    // private Bill grnBill; // Removed in favor of single accessor getGrnBill()
    private Bill currentGrnBillPre;
    private boolean printPreview;
    //////////////
    // Removed billItems field - using bill's collection directly
    private List<BillItem> selectedBillItems;
    private SearchKeyword searchKeyword;
    private double insTotal;
    private double difference;
    private Institution fromInstitution;
    private Institution referenceInstitution;
    BillItem currentExpense;
    private Item freeItemToAdd;

    public double calDifference() {
        double netTotal = getGrnBill().getNetTotal();
        difference = Math.abs(insTotal) - Math.abs(netTotal);
        return difference;
    }

    public String navigateToResiveCosting() {
        // Guard against orphan PRE bills. The @Transient getListOfBill() is empty
        // whenever the session was cleared or the user navigated directly, so a
        // direct DB count is the only reliable check. (Issue #21579)
        if (getApproveBill() != null && getApproveBill().getId() != null) {
            Map<String, Object> params = new HashMap<>();
            params.put("po", getApproveBill());
            params.put("type", BillTypeAtomic.PHARMACY_GRN_PRE);
            long orphanCount = getBillFacade().findLongByJpql(
                    "SELECT COUNT(b) FROM Bill b WHERE b.referenceBill = :po "
                    + "AND b.billTypeAtomic = :type AND b.retired = false AND b.cancelled = false",
                    params, TemporalType.TIMESTAMP);
            if (orphanCount > 0) {
                JsfUtil.addErrorMessage("There is already an unapproved GRN for this purchase order. Please approve or cancel the existing GRN before creating a new one.");
                return "";
            }
        }

        clear();
        createGrn(); // This now includes discount copying and distribution
        getGrnBill().setPaymentMethod(getApproveBill().getPaymentMethod());
        getGrnBill().setCreditDuration(getApproveBill().getCreditDuration());
        return "/pharmacy/pharmacy_grn_costing?faces-redirect=true";
    }

    /**
     * Changes each time this bean opens or drops a GRN, so that a page rendered
     * before that is refused. See ShownGrnPhaseListener (#23810). A reload of
     * the same GRN inside an action keeps it.
     */
    private String pageToken = UUID.randomUUID().toString();

    public String getPageToken() {
        return pageToken;
    }

    private void newPageToken() {
        pageToken = UUID.randomUUID().toString();
    }

    private boolean leftStalePage() {
        if (!ShownGrnPhaseListener.leftStalePage("shownGrnTokenLegacy", pageToken)) {
            return false;
        }
        clear();
        return true;
    }

    public void clear() {
        newPageToken();
        // grnBill = null; // Field removed
        currentGrnBillPre = null; // Clear both bills since they should be the same object
        printPreview = false;
        // billItems removed - using bill's collection directly
        currentExpense = null; // Clear current expense to prevent duplication
        difference = 0;
        insTotal = 0;
        sendBackRecord = null;
        reviewReason = null;
    }

    public synchronized void removeItem(BillItem bi) {
        if (leftStalePage() || bi == null || refuseRemoval()) {
            return;
        }

        boolean removed = false;
        List<BillItem> items = getBillItems();
        int position = -1;
        if (items != null) {
            // First try removing by instance (uses equals/hashCode)
            position = items.indexOf(bi);
            removed = items.remove(bi);

            // If not removed, find a matching instance and remove it
            if (!removed) {
                BillItem toRemove = null;
                if (bi.getId() != null) {
                    for (BillItem it : items) {
                        if (it != null && bi.getId().equals(it.getId())) {
                            toRemove = it;
                            break;
                        }
                    }
                } else {
                    int serial = bi.getSearialNo();
                    for (BillItem it : items) {
                        if (it != null && (it.getId() == null || it.getId() == 0) && it.getSearialNo() == serial) {
                            toRemove = it;
                            break;
                        }
                    }
                }
                if (toRemove != null) {
                    removed = items.remove(toRemove);
                    bi = toRemove; // use the actual removed instance for persistence updates if needed
                }
            }
        }

        if (removed) {
            if (bi.getId() != null) {
                if (!retireSavedLines(Collections.singletonList(bi.getId()))) {
                    items.add(position < 0 ? items.size() : position, bi);
                    return;
                }
                if (currentGrnBillPre != null && currentGrnBillPre.getId() != null) {
                    currentGrnBillPre = reloadWithoutRemovedLines(currentGrnBillPre);
                }
            }
            // Use comprehensive calculation methods to update totals and differences
            ensureBillDiscountSynchronization();
            calculateBillTotalsFromItems();
            distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
            recalculateProfitMarginsForAllItems();
            calDifference();
        }
    }

    public List<BillItem> findAllBillItemsRefernceToOriginalItem(BillItem referenceBillItem) {
        List<BillItem> tmpBillItems = new ArrayList<>();
        for (BillItem i : getBillItems()) {
            if (i.getReferanceBillItem() == referenceBillItem) {
                tmpBillItems.add(i);
            }
        }
        return tmpBillItems;
    }

    public void duplicateItem(BillItem originalBillItemToDuplicate) {
        if (originalBillItemToDuplicate == null) {
            return;
        }
        if (originalBillItemToDuplicate.getReferanceBillItem() == null) {
            JsfUtil.addInfoMessage("Cannot duplicate an ad-hoc free item line");
            return;
        }
        BigDecimal totalQuantityOfBillItemsRefernceToOriginalItem = BigDecimal.ZERO;
        BigDecimal totalFreeQuantityOfBillItemsRefernceToOriginalItem = BigDecimal.ZERO;

        BigDecimal remainFreeQty = BigDecimal.ZERO;
        BigDecimal remainQty = BigDecimal.ZERO;

        BillItem newBillItemCreatedByDuplication = new BillItem();
        newBillItemCreatedByDuplication.copy(originalBillItemToDuplicate);
        newBillItemCreatedByDuplication.setId(null);

        BillItemFinanceDetails newBifd = originalBillItemToDuplicate.getBillItemFinanceDetails().clone();
        newBifd.setId(null);
        newBifd.setBillItem(newBillItemCreatedByDuplication);

        PharmaceuticalBillItem newPharmaceuticalBillItemCreatedByDuplication = new PharmaceuticalBillItem();
        newPharmaceuticalBillItemCreatedByDuplication.copy(originalBillItemToDuplicate.getPharmaceuticalBillItem());
        newPharmaceuticalBillItemCreatedByDuplication.setId(null);
        newPharmaceuticalBillItemCreatedByDuplication.setBillItem(newBillItemCreatedByDuplication);

        newBillItemCreatedByDuplication.setItem(originalBillItemToDuplicate.getItem());
        newBillItemCreatedByDuplication.setReferanceBillItem(originalBillItemToDuplicate.getReferanceBillItem());
        newBillItemCreatedByDuplication.setPharmaceuticalBillItem(newPharmaceuticalBillItemCreatedByDuplication);
        newBillItemCreatedByDuplication.setBillItemFinanceDetails(newBifd);

        List<BillItem> tmpBillItems = findAllBillItemsRefernceToOriginalItem(originalBillItemToDuplicate.getReferanceBillItem());

        for (BillItem bi : tmpBillItems) {
            totalQuantityOfBillItemsRefernceToOriginalItem = totalQuantityOfBillItemsRefernceToOriginalItem.add(bi.getBillItemFinanceDetails().getQuantity());
            totalFreeQuantityOfBillItemsRefernceToOriginalItem = totalFreeQuantityOfBillItemsRefernceToOriginalItem.add(bi.getBillItemFinanceDetails().getFreeQuantity());
        }
        remainQty = BigDecimal.valueOf(originalBillItemToDuplicate.getPreviousRecieveQtyInUnit()).subtract(totalQuantityOfBillItemsRefernceToOriginalItem);
        remainFreeQty = BigDecimal.valueOf(originalBillItemToDuplicate.getPreviousRecieveFreeQtyInUnit()).subtract(totalFreeQuantityOfBillItemsRefernceToOriginalItem);

        newBillItemCreatedByDuplication.getPharmaceuticalBillItem().setQty(remainQty.doubleValue());
        newBifd.setQuantity(remainQty);
        newBillItemCreatedByDuplication.getPharmaceuticalBillItem().setQtyInUnit(remainQty.doubleValue());
        newBifd.setFreeQuantity(remainFreeQty);

        newBillItemCreatedByDuplication.getPharmaceuticalBillItem().setFreeQty(remainFreeQty.doubleValue());
        newBillItemCreatedByDuplication.getPharmaceuticalBillItem().setFreeQtyInUnit(remainFreeQty.doubleValue());

        newBillItemCreatedByDuplication.setTmpQty(remainQty.doubleValue());
        newBillItemCreatedByDuplication.setTmpFreeQty(remainFreeQty.doubleValue());

        newBillItemCreatedByDuplication.setPreviousRecieveQtyInUnit(originalBillItemToDuplicate.getPreviousRecieveQtyInUnit());
        newBillItemCreatedByDuplication.setPreviousRecieveFreeQtyInUnit(originalBillItemToDuplicate.getPreviousRecieveFreeQtyInUnit());
        getBillItems().add(newBillItemCreatedByDuplication);
        recalculateFinancialsBeforeAddingBillItem(newBillItemCreatedByDuplication.getBillItemFinanceDetails());
        calculateBillTotalsFromItems();
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
        recalculateProfitMarginsForAllItems();
        calDifference();
    }

    public void addFreeItemNotInPo() {
        if (!configOptionApplicationController.getBooleanValueByKey("GRN - Allow Free Items Not in Purchase Order", false)) {
            JsfUtil.addErrorMessage("Adding free items not in the purchase order is not enabled.");
            return;
        }
        if (freeItemToAdd == null) {
            JsfUtil.addErrorMessage("Please select an item");
            return;
        }

        List<Item> singleItemList = new ArrayList<>();
        singleItemList.add(freeItemToAdd);
        Map<Long, double[]> lastRatesMap = buildLastRatesMap(singleItemList);
        double[] rates = lastRatesMap.get(freeItemToAdd.getId());
        double lastPr = rates != null ? rates[0] : 0.0;
        double lastRr = rates != null ? rates[1] : 0.0;

        BillItem freeBillItem = new BillItem();
        freeBillItem.setSearialNo(getBillItems().size());
        freeBillItem.setItem(freeItemToAdd);
        freeBillItem.setReferanceBillItem(null);
        freeBillItem.setQty(0.0);
        freeBillItem.setTmpQty(0.0);
        freeBillItem.setTmpFreeQty(0.0);

        PharmaceuticalBillItem freePbi = new PharmaceuticalBillItem();
        freePbi.setBillItem(freeBillItem);
        freePbi.setQty(0.0);
        freePbi.setQtyInUnit(0.0);
        freePbi.setFreeQty(0.0);
        freePbi.setFreeQtyInUnit(0.0);
        freePbi.setPurchaseRate(0.0);
        freePbi.setRetailRate(lastRr);

        freeBillItem.setPharmaceuticalBillItem(freePbi);

        BillItemFinanceDetails fd = new BillItemFinanceDetails(freeBillItem);
        fd.setQuantity(BigDecimal.ZERO);
        fd.setFreeQuantity(BigDecimal.ZERO);
        fd.setLineGrossRate(BigDecimal.ZERO);
        fd.setLineDiscountRate(BigDecimal.ZERO);
        fd.setLineNetRate(BigDecimal.ZERO);
        fd.setRetailSaleRate(BigDecimal.valueOf(lastRr));

        freeBillItem.setBillItemFinanceDetails(fd);
        recalculateFinancialsBeforeAddingBillItem(fd);

        freePbi.setLastPurchaseRate(lastPr);
        freePbi.setLastPurchaseRateInUnit(lastPr);
        freePbi.setLastPurchaseRatePack(lastPr * fd.getUnitsPerPack().doubleValue());

        getBillItems().add(freeBillItem);

        ensureBillDiscountSynchronization();
        calculateBillTotalsFromItems();
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
        calDifference();
        recalculateProfitMarginsForAllItems();

        freeItemToAdd = null;
        JsfUtil.addSuccessMessage("Free item added. Enter the received free quantity.");
    }

    public synchronized void removeSelected() {
        if (leftStalePage() || selectedBillItems == null || refuseRemoval()) {
            return;
        }
        List<Long> savedIds = new ArrayList<>();
        for (BillItem b : selectedBillItems) {
            if (b.getId() != null) {
                savedIds.add(b.getId());
            }
        }
        if (!savedIds.isEmpty() && !retireSavedLines(savedIds)) {
            return;
        }
        for (BillItem b : selectedBillItems) {
            // Remove by instance to avoid index-based removal issues
            getBillItems().remove(b);
        }
        if (currentGrnBillPre.getId() != null) {
            currentGrnBillPre = reloadWithoutRemovedLines(currentGrnBillPre);
        }
        // Use comprehensive calculation methods to update totals and differences
        ensureBillDiscountSynchronization();
        calculateBillTotalsFromItems();
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
        recalculateProfitMarginsForAllItems();
        calDifference();
        selectedBillItems = null;
    }

    public void clearList() {
        //   pharmacyItems = null;
        //  billItems = null;
    }

    public void setBatch(BillItem pid) {
        if (pid.getPharmaceuticalBillItem().getDoe() == null) {
            return;
        }

        if (pid.getPharmaceuticalBillItem().getDoe() != null) {
            if (pid.getPharmaceuticalBillItem().getDoe().getTime() < Calendar.getInstance().getTimeInMillis()) {
                pid.getPharmaceuticalBillItem().setStringValue(null);
                return;
                //    return;
            }
        }

        if (pid.getPharmaceuticalBillItem().getStringValue().trim().isEmpty()) {
            Date date = pid.getPharmaceuticalBillItem().getDoe();
            DateFormat df = new SimpleDateFormat("ddMMyyyy");
            String reportDate = df.format(date);
// Print what date is today!
            //       //System.err.println("Report Date: " + reportDate);
            pid.getPharmaceuticalBillItem().setStringValue(reportDate);
        }
    }

    public void request() {
//        if (Math.abs(difference) > 1) {
//            JsfUtil.addErrorMessage("The invoice does not match..! Check again");
//            return;
//        }
        if (getCurrentGrnBillPre().getFromInstitution() == null) {
            getCurrentGrnBillPre().setFromInstitution(getFromInstitution());
        }
        if (getCurrentGrnBillPre().getReferenceInstitution() == null) {
            getCurrentGrnBillPre().setReferenceInstitution(getReferenceInstitution());
        }
        // Invoice details are already bound on currentGrnBillPre via UI
        getCurrentGrnBillPre().setPaymentMethod(getApproveBill().getPaymentMethod());

        if (getCurrentGrnBillPre().getInvoiceDate() == null) {
            getCurrentGrnBillPre().setInvoiceDate(getApproveBill().getCreatedAt());
        }

        String msg = errorCheck(getCurrentGrnBillPre(), getBillItems());
        if (!msg.isEmpty()) {
            JsfUtil.addErrorMessage(msg);
            return;
        }

        saveGrnPreBill();
        if (!getCurrentGrnBillPre().getBillItems().isEmpty()) {
            getCurrentGrnBillPre().setBillItems(null);
        }

        for (BillItem i : getBillItems()) {
            if (i.getTmpQty() == 0.0 && i.getTmpFreeQty() == 0.0) {
                continue;
            }

            applyFinanceDetailsToPharmaceutical(i);

            i.setCreatedAt(new Date());
            i.setCreater(getSessionController().getLoggedUser());
            i.setBill(getCurrentGrnBillPre());
            if (i.getId() == null) {
                getBillItemFacade().create(i);
            } else {
                getBillItemFacade().edit(i);
            }

            ItemBatch itemBatch = saveItemBatch(i);
            // getPharmacyBillBean().preCalForAddToStock(i, itemBatch, getSessionController().getDepartment());

            double addingQty = i.getPharmaceuticalBillItem().getQty() + i.getPharmaceuticalBillItem().getFreeQty();

            i.getPharmaceuticalBillItem().setItemBatch(itemBatch);
//
//            Stock stock = getPharmacyBean().addToStock(
//                    i.getPharmaceuticalBillItem(),
//                    Math.abs(addingQty),
//                    getSessionController().getDepartment());
//
//            i.getPharmaceuticalBillItem().setStock(stock);
            getBillItemFacade().edit(i);
            editBillItem(i.getPharmaceuticalBillItem(), getSessionController().getLoggedUser());
//            saveBillFee(i, p);
            getCurrentGrnBillPre().getBillItems().add(i);
        }
        for (BillItem bi : getCurrentGrnBillPre().getBillItems()) {
        }

        calGrossTotal();

        calculateRetailSaleValueAndFreeValueAtPurchaseRate(getCurrentGrnBillPre());
//        updateBalanceForGrn(getCurrentGrnBillPre());

        getBillFacade().edit(getCurrentGrnBillPre());

        //  getPharmacyBillBean().editBill(, , getSessionController());
//        printPreview = true;
        JsfUtil.addSuccessMessage("Request Saved");

    }

    public void calculateRetailSaleValueAndFreeValueAtPurchaseRate(Bill b) {
        double sale = 0.0;
        double free = 0.0;

        for (BillItem i : b.getBillItems()) {
            PharmaceuticalBillItem ph = i.getPharmaceuticalBillItem();
            if (ph == null) {
                continue;
            }
            sale += (ph.getQty() + ph.getFreeQty()) * ph.getRetailRate();
            free += ph.getFreeQty() * ph.getPurchaseRate();
        }
        if (b.getBillType() == BillType.PharmacyGrnReturn || b.getBillType() == BillType.PurchaseReturn || b.getClass().equals(CancelledBill.class) || b.getClass().equals(RefundBill.class)) {
            b.setSaleValue(0.0 - Math.abs(sale));
            b.setFreeValue(0.0 - Math.abs(free));
        } else {
            b.setSaleValue(Math.abs(sale));
            b.setFreeValue(Math.abs(free));
        }
    }

    public void requestFinalize() {
        if (!isAuthorized("REQUEST_FINALIZE", "PharmacyGrnFinalize")) {
            return;
        }
        if (Math.abs(difference) > 1) {
            JsfUtil.addErrorMessage("The invoice does not match..! Check again");
            return;
        }
        if (getCurrentGrnBillPre().getFromInstitution() == null) {
            getCurrentGrnBillPre().setFromInstitution(getFromInstitution());
        }
        if (getCurrentGrnBillPre().getReferenceInstitution() == null) {
            getCurrentGrnBillPre().setReferenceInstitution(getReferenceInstitution());
        }
        // Invoice details are already bound on currentGrnBillPre via UI
        getCurrentGrnBillPre().setPaymentMethod(getApproveBill().getPaymentMethod());

        String msg = errorCheck(getCurrentGrnBillPre(), getBillItems());
        if (!msg.isEmpty()) {
            JsfUtil.addErrorMessage(msg);
            return;
        }
        if (!getCurrentGrnBillPre().getBillItems().isEmpty()) {
            getCurrentGrnBillPre().setBillItems(null);
        }
        finalizeBill();
        if (!getCurrentGrnBillPre().getBillItems().isEmpty()) {
            getCurrentGrnBillPre().setBillItems(null);
        }

//        Payment p = createPayment(getGrnBill(), getGrnBill().getPaymentMethod());
        for (BillItem i : getBillItems()) {
            if (i.getTmpQty() == 0.0 && i.getTmpFreeQty() == 0.0) {
                continue;
            }

            applyFinanceDetailsToPharmaceutical(i);

            i.setCreatedAt(new Date());
            i.setCreater(getSessionController().getLoggedUser());
            i.setBill(getCurrentGrnBillPre());
            if (i.getId() == null) {
                getBillItemFacade().create(i);
            } else {
                getBillItemFacade().edit(i);
            }
            editBillItem(i.getPharmaceuticalBillItem(), getSessionController().getLoggedUser());
            getCurrentGrnBillPre().getBillItems().add(i);
        }
        getCurrentGrnBillPre().setDeptId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), BillType.PharmacyGrnBill, BillClassType.BilledBill, BillNumberSuffix.GRN));
        getCurrentGrnBillPre().setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), BillType.PharmacyGrnBill, BillClassType.BilledBill, BillNumberSuffix.GRN));

        getCurrentGrnBillPre().setToInstitution(getApproveBill().getFromInstitution());
        getCurrentGrnBillPre().setToDepartment(getApproveBill().getFromDepartment());

        getCurrentGrnBillPre().setInstitution(getSessionController().getInstitution());
        getCurrentGrnBillPre().setDepartment(getSessionController().getDepartment());

        getCurrentGrnBillPre().setCreater(getSessionController().getLoggedUser());
        getCurrentGrnBillPre().setCreatedAt(Calendar.getInstance().getTime());

        calGrossTotal();

//        pharmacyCalculation.calculateRetailSaleValueAndFreeValueAtPurchaseRate(getCurrentGrnBillPre());
//        updateBalanceForGrn(getCurrentGrnBillPre());
        getBillFacade().edit(getCurrentGrnBillPre());

        //  getPharmacyBillBean().editBill(, , getSessionController());
//        printPreview = true;
        JsfUtil.addSuccessMessage("Request Finalized");

    }

    public void settle() {
        if (!isAuthorized("SETTLE", "PharmacyGrnFinalize")) {
            return;
        }
        // Never receive a GRN that was rejected or changed meanwhile (#23810).
        if (refuseIfGrnChanged()) {
            return;
        }
        if (!validateInputs()) {
            return;
        }
        saveGrnBill();
        distributeValuesToItems();
        fillData(getGrnBill());
        processBillItems();
        finalizeSettle();
        createAndPersistPayment();
    }

    private void fillData(Bill inputBill) {
        // Read config once before the loop for consistency
        boolean includeFreeItemsInPurchaseValue = configOptionApplicationController.getBooleanValueByKey("Purchase Value Includes Free Items", true);

        double billTotalAtCostRate = 0.0;

        double purchaseFree = 0.0;
        double purchaseNonFree = 0.0;

        double retailFree = 0.0;
        double retailNonFree = 0.0;

        double wholesaleFree = 0.0;
        double wholesaleNonFree = 0.0;

        double costFree = 0.0;
        double costNonFree = 0.0;

        for (BillItem bi : getBillItems()) {

            BillItemFinanceDetails bifd = bi.getBillItemFinanceDetails();
            PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItem();

            if (bifd == null) {
                continue;
            }

            double purchaseRate = bifd.getLineNetRate() != null ? bifd.getLineNetRate().doubleValue() : 0.0;
            double retailRate = bifd.getRetailSaleRate() != null ? bifd.getRetailSaleRate().doubleValue() : 0.0;
            double wholesaleRate = bifd.getWholesaleRate() != null ? bifd.getWholesaleRate().doubleValue() : 0.0;
            double costRate = bifd.getTotalCostRate() != null ? bifd.getTotalCostRate().doubleValue() : 0.0;

            double totalCostValue = bifd.getTotalCost() != null ? bifd.getTotalCost().doubleValue() : 0.0;
            billTotalAtCostRate += totalCostValue;

            double freeQty = bifd.getFreeQuantityByUnits() != null ? bifd.getFreeQuantityByUnits().doubleValue() : 0.0;
            double paidQty = bifd.getQuantityByUnits() != null ? bifd.getQuantityByUnits().doubleValue() : 0.0;
            BigDecimal qty = bifd.getQuantity();

            double tmp;

            // Calculate purchase values based on config
            if (includeFreeItemsInPurchaseValue) {
                // OLD Method: Use purchase rate for both free and non-free
                tmp = freeQty * purchaseRate;
                purchaseFree += tmp;

                tmp = paidQty * purchaseRate;
                purchaseNonFree += tmp;
            } else {
                // NEW Method: Use actual paid value (valueAtPurchaseRate) for non-free, zero for free
                purchaseFree += 0.0;
                purchaseNonFree += BigDecimalUtil.valueOrZero(bifd.getLineNetRate()).doubleValue() * BigDecimalUtil.valueOrZero(qty).doubleValue();
            }

            tmp = freeQty * retailRate;
            retailFree += tmp;

            tmp = paidQty * retailRate;
            retailNonFree += tmp;

            tmp = freeQty * wholesaleRate;
            wholesaleFree += tmp;

            tmp = paidQty * wholesaleRate;
            wholesaleNonFree += tmp;

            tmp = freeQty * costRate;
            costFree += tmp;

            tmp = paidQty * costRate;
            costNonFree += tmp;

            BigDecimal grossTotal = bifd.getGrossTotal();
            if (grossTotal != null) {
                bifd.setGrossRate(grossTotal.abs().negate());
            } else {
                bifd.setGrossRate(BigDecimal.ZERO);
            }

            BigDecimal netTotal = bifd.getNetTotal();
            if (netTotal != null) {
                bifd.setNetRate(netTotal.abs().negate());
            } else {
                bifd.setNetRate(BigDecimal.ZERO);
            }

            // IMPORTANT: Do NOT recalculate valueAt* fields here
            // These are already calculated correctly in recalculateFinancialsBeforeAddingBillItem()
            // Previous code here was using INCORRECT formulas that overwrote correct values:
            // - Used GROSS rate instead of NET rate for valueAtPurchaseRate
            // - Used incorrect quantity multiplication for valueAtCostRate
            // These lines were removed to prevent data corruption
        }

        inputBill.getBillFinanceDetails().setTotalCostValue(BigDecimal.valueOf(costFree + costNonFree));
        inputBill.getBillFinanceDetails().setTotalCostValueFree(BigDecimal.valueOf(costFree));
        inputBill.getBillFinanceDetails().setTotalCostValueNonFree(BigDecimal.valueOf(costNonFree));

        inputBill.getBillFinanceDetails().setTotalPurchaseValue(BigDecimal.valueOf(purchaseFree + purchaseNonFree));
        inputBill.getBillFinanceDetails().setTotalPurchaseValueFree(BigDecimal.valueOf(purchaseFree));
        inputBill.getBillFinanceDetails().setTotalPurchaseValueNonFree(BigDecimal.valueOf(purchaseNonFree));

        inputBill.getBillFinanceDetails().setTotalRetailSaleValue(BigDecimal.valueOf(retailFree + retailNonFree));
        inputBill.getBillFinanceDetails().setTotalRetailSaleValueFree(BigDecimal.valueOf(retailFree));
        inputBill.getBillFinanceDetails().setTotalRetailSaleValueNonFree(BigDecimal.valueOf(retailNonFree));

        inputBill.getBillFinanceDetails().setTotalWholesaleValue(BigDecimal.valueOf(wholesaleFree + wholesaleNonFree));
        inputBill.getBillFinanceDetails().setTotalWholesaleValueFree(BigDecimal.valueOf(wholesaleFree));
        inputBill.getBillFinanceDetails().setTotalWholesaleValueNonFree(BigDecimal.valueOf(wholesaleNonFree));

        inputBill.setSaleValue(retailFree + retailNonFree);
        inputBill.setFreeValue(retailFree);

    }

    private boolean validateInputs() {
        if (Math.abs(difference) > 1) {
            JsfUtil.addErrorMessage("The invoice does not match..! Check again");
            return false;
        }
        if (getGrnBill().getFromInstitution() == null) {
            getGrnBill().setFromInstitution(getFromInstitution());
        }
        if (getGrnBill().getReferenceInstitution() == null) {
            getGrnBill().setReferenceInstitution(getReferenceInstitution());
        }
        if (getGrnBill().getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Please select a payment method");
            return false;
        }

        // Invoice details are already bound on grnBill/currentGrnBillPre via UI
        String msg = errorCheck(getGrnBill(), getBillItems());
        if (!msg.isEmpty()) {
            JsfUtil.addErrorMessage(msg);
            return false;
        }
        calculateRetailSaleValueAndFreeValueAtPurchaseRate(getGrnBill());
        if (getGrnBill().getInvoiceDate() == null) {
            getGrnBill().setInvoiceDate(getApproveBill().getCreatedAt());
        }

        if (getBillItems() == null || getBillItems().isEmpty()) {
            JsfUtil.addErrorMessage("No items found in the GRN.");
            return false;
        }

        for (BillItem bi : getBillItems()) {
            if (bi == null || bi.getBillItemFinanceDetails() == null || bi.getPharmaceuticalBillItem() == null) {
                JsfUtil.addErrorMessage("Invalid item data found.");
                return false;
            }

            BigDecimal qty = bi.getBillItemFinanceDetails().getQuantity();
            BigDecimal freeQty = bi.getBillItemFinanceDetails().getFreeQuantity();
            BigDecimal grossRate = bi.getBillItemFinanceDetails().getLineGrossRate();
            BigDecimal retailRate = bi.getBillItemFinanceDetails().getRetailSaleRate();
            Date doe = bi.getPharmaceuticalBillItem().getDoe();
            String batch = bi.getPharmaceuticalBillItem().getStringValue();

            if ((qty == null ? BigDecimal.ZERO : qty)
                    .add(freeQty == null ? BigDecimal.ZERO : freeQty)
                    .compareTo(BigDecimal.ZERO) <= 0) {
                JsfUtil.addErrorMessage("Item " + bi.getItem().getName() + " has zero or negative quantity.");
                return false;
            }

            if (grossRate == null || grossRate.compareTo(BigDecimal.ZERO) <= 0) {
                JsfUtil.addErrorMessage("Item " + bi.getItem().getName() + " has zero or missing purchase rate.");
                return false;
            }

            if (retailRate == null || retailRate.compareTo(BigDecimal.ZERO) <= 0) {
                JsfUtil.addErrorMessage("Item " + bi.getItem().getName() + " has zero or missing retail rate.");
                return false;
            }

            if (doe == null) {
                JsfUtil.addErrorMessage("Item " + bi.getItem().getName() + " is missing expiry date.");
                return false;
            }

            if (batch == null || batch.trim().isEmpty()) {
                JsfUtil.addErrorMessage("Item " + bi.getItem().getName() + " is missing batch number.");
                return false;
            }
        }

        return true;
    }

    private void saveGrnBill() {
        doSaveBill();
    }

    private void distributeValuesToItems() {
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
    }

    private void processBillItems() {
        for (BillItem i : getBillItems()) {
            applyFinanceDetailsToPharmaceutical(i);
            i.setCreatedAt(new Date());
            i.setCreater(getSessionController().getLoggedUser());
            i.setBill(getGrnBill());
            if (i.getId() == null) {
                getBillItemFacade().create(i);
            } else {
                getBillItemFacade().edit(i);
            }
            updateStockAndBatches(i);
            editBillItem(i.getPharmaceuticalBillItem(), getSessionController().getLoggedUser());
            saveBillFee(i);
            getGrnBill().getBillItems().add(i);
        }
    }

    private void updateStockAndBatches(BillItem i) {
        ItemBatch itemBatch;
        if (configOptionApplicationController.getBooleanValueByKey("Manage Costing", true)) {
            itemBatch = saveItemBatchWithCosting(i);
        } else {
            itemBatch = saveItemBatch(i);
        }
        double addingQty = i.getPharmaceuticalBillItem().getQtyInUnit()
                + i.getPharmaceuticalBillItem().getFreeQtyInUnit();
        i.getPharmaceuticalBillItem().setItemBatch(itemBatch);
        Stock stock = getPharmacyBean().addToStock(
                i.getPharmaceuticalBillItem(),
                Math.abs(addingQty),
                getSessionController().getDepartment());
        i.getPharmaceuticalBillItem().setStock(stock);
        if (i.getId() == null) {
            getBillItemFacade().create(i);
        } else {
            getBillItemFacade().edit(i);
        }
    }

    private void createAndPersistPayment() {
        boolean generatePayments = configOptionApplicationController.getBooleanValueByKey(
            "Generate Payments for GRN, GRN Returns, Direct Purchase, and Direct Purchase Returns", false);
        if (generatePayments) {
            createPayment(getGrnBill(), getGrnBill().getPaymentMethod());
        }
    }

    private void finalizeSettle() {
        String deptId = billNumberBean.departmentBillNumberGeneratorYearly(
                getSessionController().getDepartment(), BillTypeAtomic.PHARMACY_GRN);
        getGrnBill().setDeptId(deptId);
        getGrnBill().setInsId(deptId);
        getGrnBill().setToInstitution(getApproveBill().getFromInstitution());
        getGrnBill().setToDepartment(getApproveBill().getFromDepartment());
        getGrnBill().setInstitution(getSessionController().getInstitution());
        getGrnBill().setDepartment(getSessionController().getDepartment());
        getGrnBill().setCreater(getSessionController().getLoggedUser());
        getGrnBill().setCreatedAt(Calendar.getInstance().getTime());

        // Recalculate expense totals using the new categorization method
        recalculateExpenseTotals();

        // Note: NetTotal is already correctly calculated by the service and includes expenses
        // Removed expense doubling line: getGrnBill().setNetTotal(getGrnBill().getNetTotal() - calExpenses());
        calculateRetailSaleValueAndFreeValueAtPurchaseRate(getGrnBill());
        updateBalanceForGrn(getGrnBill());
        getBillFacade().edit(getGrnBill());

        // Check if Purchase Order is fully received and update fullyIssued status
        if (getApproveBill() != null && !getApproveBill().isFullyIssued()) {
            if (isPurchaseOrderFullyReceived(getApproveBill())) {
                getApproveBill().setFullyIssued(true);
                getApproveBill().setFullyIssuedAt(new Date());
                getApproveBill().setFullyIssuedBy(getSessionController().getLoggedUser());
                getBillFacade().edit(getApproveBill());
            }
        }

        printPreview = true;
    }

    private boolean isPurchaseOrderFullyReceived(Bill purchaseOrderBill) {
        if (purchaseOrderBill == null) {
            return false;
        }

        List<PharmaceuticalBillItem> orderItems = getPharmaceuticalBillItemFacade().getPharmaceuticalBillItems(purchaseOrderBill);

        if (orderItems == null || orderItems.isEmpty()) {
            return true;
        }

        for (PharmaceuticalBillItem orderItem : orderItems) {
            double calculatedReturns = calculateRemainigQtyFromOrder(orderItem);
            double remainingQty = Math.abs(orderItem.getQtyInUnit()) - Math.abs(calculatedReturns);
            double remainingFreeQty = orderItem.getFreeQty() - calculateRemainingFreeQtyFromOrder(orderItem);

            if (remainingQty > 0 || remainingFreeQty > 0) {
                return false;
            }
        }

        return true;
    }

    //TODO: FIX then when wholesale is handled
    public void settleWholesale() {
        if (insTotal == 0 && difference != 0) {
            JsfUtil.addErrorMessage("Fill the invoice Total");
            return;
        }
        if (difference != 0) {
            JsfUtil.addErrorMessage("The invoice does not match..! Check again");
            return;
        }

        String msg = errorCheck(getGrnBill(), getBillItems());
        if (!msg.isEmpty()) {
            JsfUtil.addErrorMessage(msg);
            return;
        }
        calculateRetailSaleValueAndFreeValueAtPurchaseRate(getGrnBill());
        if (getGrnBill().getInvoiceDate() == null) {
            getGrnBill().setInvoiceDate(getApproveBill().getCreatedAt());
        }

        saveWholesaleBill();
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());

        boolean generatePayments = configOptionApplicationController.getBooleanValueByKey(
            "Generate Payments for GRN, GRN Returns, Direct Purchase, and Direct Purchase Returns", false);
        Payment p = null;
        if (generatePayments) {
            p = createPayment(getGrnBill(), getGrnBill().getPaymentMethod());
        }

        for (BillItem i : getBillItems()) {
            if (i.getTmpQty() == 0.0 && i.getTmpFreeQty() == 0.0) {
                continue;
            }

            applyFinanceDetailsToPharmaceutical(i);
            i.setCreatedAt(new Date());
            i.setCreater(getSessionController().getLoggedUser());
            i.setBill(getGrnBill());
            if (i.getId() == null) {
                getBillItemFacade().create(i);
            } else {
                getBillItemFacade().edit(i);
            }

            //     updatePoItemQty(i);
            //System.err.println("1 " + i);
            ItemBatch itemBatch;
            if (configOptionApplicationController.getBooleanValueByKey("Manage Costing", true)) {
                itemBatch = saveItemBatchWithCosting(i);
            } else {
                itemBatch = saveItemBatch(i);
            }
            // getPharmacyBillBean().preCalForAddToStock(i, itemBatch, getSessionController().getDepartment());

            double addingQty = i.getPharmaceuticalBillItem().getQtyInUnit() + i.getPharmaceuticalBillItem().getFreeQtyInUnit();

            i.getPharmaceuticalBillItem().setItemBatch(itemBatch);

            Stock stock = getPharmacyBean().addToStock(
                    i.getPharmaceuticalBillItem(),
                    Math.abs(addingQty),
                    getSessionController().getDepartment());

            i.getPharmaceuticalBillItem().setStock(stock);

            if(i.getId()==null){
                billItemFacade.create(i);
            }else{
                billItemFacade.edit(i);
            }
            editBillItem(i.getPharmaceuticalBillItem(), getSessionController().getLoggedUser());
            saveBillFee(i, p);
            getGrnBill().getBillItems().add(i);
        }

        getGrnBill().setDeptId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), BillType.PharmacyGrnBill, BillClassType.BilledBill, BillNumberSuffix.GRN));
        getGrnBill().setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), BillType.PharmacyGrnBill, BillClassType.BilledBill, BillNumberSuffix.GRN));

        getGrnBill().setToInstitution(getApproveBill().getFromInstitution());
        getGrnBill().setToDepartment(getApproveBill().getFromDepartment());

        getGrnBill().setInstitution(getSessionController().getInstitution());
        getGrnBill().setDepartment(getSessionController().getDepartment());

        getGrnBill().setCreater(getSessionController().getLoggedUser());
        getGrnBill().setCreatedAt(Calendar.getInstance().getTime());

        calGrossTotal();

        calculateRetailSaleValueAndFreeValueAtPurchaseRate(getGrnBill());
        updateBalanceForGrn(getGrnBill());

        getBillFacade().edit(getGrnBill());
        //  getPharmacyBillBean().editBill(, , getSessionController());

        // Check if Purchase Order is fully received and update fullyIssued status
        if (getApproveBill() != null && !getApproveBill().isFullyIssued()) {
            if (isPurchaseOrderFullyReceived(getApproveBill())) {
                getApproveBill().setFullyIssued(true);
                getApproveBill().setFullyIssuedAt(new Date());
                getApproveBill().setFullyIssuedBy(getSessionController().getLoggedUser());
                getBillFacade().edit(getApproveBill());
            }
        }

        printPreview = true;

    }

    public double calFreeQuantityPurchaseValue(Bill b) {
        double freeTotal = 0.0;
        for (BillItem bi : b.getBillItems()) {
            freeTotal = freeTotal + (bi.getPharmaceuticalBillItem().getFreeQty() * bi.getPharmaceuticalBillItem().getPurchaseRate());
        }
        return freeTotal;
    }

    public double calFreeQuantitySaleValue(Bill b) {
        double freeTotal = 0.0;
        for (BillItem bi : b.getBillItems()) {
            freeTotal = freeTotal + (bi.getPharmaceuticalBillItem().getFreeQty() * bi.getPharmaceuticalBillItem().getRetailRate());
        }
        return freeTotal;
    }

    private void updateBalanceForGrn(Bill grn) {
        if (grn == null) {
            return;
        }
        switch (grn.getPaymentMethod()) {
            case Agent:
            case Card:
            case Cash:
            case Cheque:
            case MultiplePaymentMethods:
            case OnCall:
            case OnlineSettlement:
            case PatientDeposit:
            case Slip:
            case Staff:
            case YouOweMe:
            case ewallet:
                grn.setBalance(0.0);
                break;
            case Credit:
                grn.setBalance(Math.abs(grn.getNetTotal()));
            default:
        }
    }

    public void viewPoList() {
        clearList();

    }

    public GrnCostingController() {
    }

    private String txtSearch;

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public Bill getApproveBill() {
        if (approveBill == null) {
            approveBill = new BilledBill();
        }
        return approveBill;
    }

    public void finalizeBill() {
        if (!isAuthorized("FINALIZE_BILL", "PharmacyGrnFinalize")) {
            return;
        }
        if (currentGrnBillPre == null) {
            JsfUtil.addErrorMessage("No Bill");
            return;
        }
        if (currentGrnBillPre.getId() == null) {
            request();
        }
        getCurrentGrnBillPre().setEditedAt(new Date());
        getCurrentGrnBillPre().setEditor(sessionController.getLoggedUser());
        getCurrentGrnBillPre().setCheckeAt(new Date());
        getCurrentGrnBillPre().setCheckedBy(sessionController.getLoggedUser());
        getCurrentGrnBillPre().setBillTypeAtomic(BillTypeAtomic.PHARMACY_ORDER);
        getBillFacade().edit(getCurrentGrnBillPre());

    }

    public void saveGrnPreBill() {
        if (!isAuthorized("SAVE_GRN_PRE_BILL", "PharmacyGrnSave")) {
            return;
        }
        getCurrentGrnBillPre().setBillDate(new Date());
        getCurrentGrnBillPre().setBillTime(new Date());
        getCurrentGrnBillPre().setPaymentMethod(getApproveBill().getPaymentMethod());
        getCurrentGrnBillPre().setReferenceBill(getApproveBill());
        if (getCurrentGrnBillPre().getFromInstitution() == null) {
            getCurrentGrnBillPre().setFromInstitution(getFromInstitution());
        }
        getCurrentGrnBillPre().setReferenceInstitution(getReferenceInstitution());
        getCurrentGrnBillPre().setDepartment(getSessionController().getDepartment());
        getCurrentGrnBillPre().setInstitution(getSessionController().getInstitution());

        getCurrentGrnBillPre().setDeptId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), BillType.PharmacyGrnBill, BillClassType.BilledBill, BillNumberSuffix.GRN));
        getCurrentGrnBillPre().setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), BillType.PharmacyGrnBill, BillClassType.BilledBill, BillNumberSuffix.GRN));

        getCurrentGrnBillPre().setToInstitution(getApproveBill().getFromInstitution());
        getCurrentGrnBillPre().setToDepartment(getApproveBill().getFromDepartment());

        getCurrentGrnBillPre().setInstitution(getSessionController().getInstitution());
        getCurrentGrnBillPre().setDepartment(getSessionController().getDepartment());

        getCurrentGrnBillPre().setCreater(getSessionController().getLoggedUser());
        getCurrentGrnBillPre().setCreatedAt(Calendar.getInstance().getTime());
        //   getGrnBill().setDeptId(getBillNumberBean().departmentBillNumberGenerator(getSessionController().getDepartment(), BillType.PharmacyGrnBill, BillNumberSuffix.GRN));
        //   getGrnBill().setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), getGrnBill(), BillType.PharmacyGrnBill, BillNumberSuffix.GRN));
//        getGrnBill().setBillTypeAtomic(BillTypeAtomic.PHARMACY_GRN);
        if (getCurrentGrnBillPre().getId() == null) {
            getBillFacade().create(getCurrentGrnBillPre());
        } else {
            getBillFacade().edit(getCurrentGrnBillPre());
        }

        getApproveBill().setReferenceBill(getCurrentGrnBillPre());
        getBillFacade().edit(getApproveBill());
    }

    public void saveBill() {
        if (!isAuthorized("SAVE_BILL", "PharmacyGrnSave")) {
            return;
        }
        doSaveBill();
    }

    /**
     * Unguarded core of {@link #saveBill()}. Called directly (bypassing the
     * PharmacyGrnSave check) by {@link #saveGrnBill()}, which is invoked from
     * {@link #settle()} — a single-step create+finalize action already
     * authorized under PharmacyGrnFinalize. A user with only the Finalize
     * privilege must still be able to settle a brand new GRN in one step.
     */
    private void doSaveBill() {
        getGrnBill().setBillDate(new Date());
        getGrnBill().setBillTime(new Date());
//        getGrnBill().setPaymentMethod(getApproveBill().getPaymentMethod());
        getGrnBill().setReferenceBill(getApproveBill());
        getGrnBill().setReferenceInstitution(getReferenceInstitution());
        getGrnBill().setDepartment(getSessionController().getDepartment());
        getGrnBill().setInstitution(getSessionController().getInstitution());
        getGrnBill().setBillTypeAtomic(BillTypeAtomic.PHARMACY_GRN);
        getGrnBill().setBillType(BillType.PharmacyGrnBill);

        if (getGrnBill().getId() == null) {
            getBillFacade().create(getGrnBill());
        } else {
            getBillFacade().edit(getGrnBill());
        }

        if (getCurrentGrnBillPre() != null) {

            if (getCurrentGrnBillPre().getId() == null) {
                billFacade.create(getCurrentGrnBillPre());
            } else {
                billFacade.edit(getCurrentGrnBillPre());
            }
            getCurrentGrnBillPre().setForwardReferenceBill(getGrnBill());
            getBillFacade().edit(getCurrentGrnBillPre());
        }

    }

    public void saveWholesaleBill() {
        if (!isAuthorized("SAVE_WHOLESALE_BILL", "PharmacyGrnSave")) {
            return;
        }
        getGrnBill().setBillDate(new Date());
        getGrnBill().setBillTime(new Date());
        getGrnBill().setPaymentMethod(getApproveBill().getPaymentMethod());
        getGrnBill().setReferenceBill(getApproveBill());
        if (getGrnBill().getFromInstitution() == null) {
            getGrnBill().setFromInstitution(getApproveBill().getToInstitution());
        }
        getGrnBill().setDepartment(getSessionController().getDepartment());
        getGrnBill().setInstitution(getSessionController().getInstitution());
        //   getGrnBill().setDeptId(getBillNumberBean().departmentBillNumberGenerator(getSessionController().getDepartment(), BillType.PharmacyGrnBill, BillNumberSuffix.GRN));
        //   getGrnBill().setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), getGrnBill(), BillType.PharmacyGrnBill, BillNumberSuffix.GRN));
        if (getGrnBill().getId() == null) {
            getBillFacade().create(getGrnBill());
        }
    }

    /**
     * Bulk-loads received-quantity totals for every BillItem in the given PO
     * with a single aggregate query, returning a map of BillItem.id →
     * total qty (in pharmaceutical units).
     */
    private Map<Long, Double> buildReceivedQtyMap(Bill poBill, BillTypeAtomic billTypeAtomic) {
        String jpql = "SELECT bi.referanceBillItem.id,"
                + " COALESCE(SUM(COALESCE(bi.pharmaceuticalBillItem.qty, 0)), 0)"
                + " FROM BillItem bi"
                + " WHERE bi.referanceBillItem.bill = :poBill"
                + " AND (bi.retired = false OR bi.retired IS NULL)"
                + " AND (bi.bill.retired = false OR bi.bill.retired IS NULL)"
                + " AND bi.bill.billTypeAtomic = :bta"
                + " GROUP BY bi.referanceBillItem.id";
        Map<String, Object> params = new HashMap<>();
        params.put("poBill", poBill);
        params.put("bta", billTypeAtomic);
        Map<Long, Double> result = new HashMap<>();
        List<Object> rows = getBillItemFacade().findObjects(jpql, params);
        if (rows != null) {
            for (Object row : rows) {
                Object[] cols = (Object[]) row;
                Long billItemId = ((Number) cols[0]).longValue();
                double qty = cols[1] instanceof Number ? ((Number) cols[1]).doubleValue() : 0.0;
                result.put(billItemId, qty);
            }
        }
        return result;
    }

    /**
     * Bulk-loads received free-quantity totals for every BillItem in the given
     * PO with a single aggregate query.
     */
    private Map<Long, Double> buildReceivedFreeQtyMap(Bill poBill, BillTypeAtomic billTypeAtomic) {
        String jpql = "SELECT bi.referanceBillItem.id,"
                + " COALESCE(SUM(COALESCE(bi.pharmaceuticalBillItem.freeQty, 0)), 0)"
                + " FROM BillItem bi"
                + " WHERE bi.referanceBillItem.bill = :poBill"
                + " AND (bi.retired = false OR bi.retired IS NULL)"
                + " AND (bi.bill.retired = false OR bi.bill.retired IS NULL)"
                + " AND bi.bill.billTypeAtomic = :bta"
                + " GROUP BY bi.referanceBillItem.id";
        Map<String, Object> params = new HashMap<>();
        params.put("poBill", poBill);
        params.put("bta", billTypeAtomic);
        Map<Long, Double> result = new HashMap<>();
        List<Object> rows = getBillItemFacade().findObjects(jpql, params);
        if (rows != null) {
            for (Object row : rows) {
                Object[] cols = (Object[]) row;
                Long billItemId = ((Number) cols[0]).longValue();
                double qty = cols[1] instanceof Number ? ((Number) cols[1]).doubleValue() : 0.0;
                result.put(billItemId, qty);
            }
        }
        return result;
    }

    /**
     * Bulk-loads the last recorded purchase rate and retail rate for each item
     * in the given list using a single query ordered by BillItem id descending.
     * Only the most-recent BillItem row per item is kept (first occurrence in
     * DESC order = latest).
     *
     * @return map of itemId → double[]{purchaseRate, retailRate}
     */
    private Map<Long, double[]> buildLastRatesMap(List<Item> items) {
        if (items == null || items.isEmpty()) {
            return new HashMap<>();
        }
        String jpql = "SELECT bi.item.id,"
                + " bi.billItemFinanceDetails.lineGrossRate,"
                + " bi.billItemFinanceDetails.retailSaleRate"
                + " FROM BillItem bi"
                + " WHERE bi.retired = false"
                + " AND bi.bill.cancelled = false"
                + " AND bi.item IN :items"
                + " AND (bi.bill.billType = :t OR bi.bill.billType = :t1)"
                + " ORDER BY bi.id DESC";
        Map<String, Object> params = new HashMap<>();
        params.put("items", items);
        params.put("t", BillType.PharmacyGrnBill);
        params.put("t1", BillType.PharmacyPurchaseBill);
        Map<Long, double[]> result = new HashMap<>();
        List<Object> rows = getBillItemFacade().findObjects(jpql, params);
        if (rows != null) {
            for (Object row : rows) {
                Object[] cols = (Object[]) row;
                Long itemId = ((Number) cols[0]).longValue();
                if (!result.containsKey(itemId)) {
                    double pr = cols[1] instanceof Number ? ((Number) cols[1]).doubleValue() : 0.0;
                    double rr = cols[2] instanceof Number ? ((Number) cols[2]).doubleValue() : 0.0;
                    result.put(itemId, new double[]{pr, rr});
                }
            }
        }
        return result;
    }

    public void generateBillComponent() {
        // Pre-load all received/cancelled quantities for the entire PO in 4 bulk
        // queries instead of 4 individual queries per line item (N×4 → 4 total).
        Bill poBill = getApproveBill();
        Map<Long, Double> grnQtyMap = buildReceivedQtyMap(poBill, BillTypeAtomic.PHARMACY_GRN);
        Map<Long, Double> grnCancelledQtyMap = buildReceivedQtyMap(poBill, BillTypeAtomic.PHARMACY_GRN_CANCELLED);
        Map<Long, Double> grnFreeQtyMap = buildReceivedFreeQtyMap(poBill, BillTypeAtomic.PHARMACY_GRN);
        Map<Long, Double> grnCancelledFreeQtyMap = buildReceivedFreeQtyMap(poBill, BillTypeAtomic.PHARMACY_GRN_CANCELLED);

        // Eager-fetch billItem + item + category in one query to avoid N×3 lazy loads.
        List<PharmaceuticalBillItem> poBillItems = getPharmaceuticalBillItemFacade().getPharmaceuticalBillItemsWithItemAndCategory(poBill);

        // Pre-collect all items so we can bulk-fetch last rates in one query
        // instead of one query per item inside the loop (N×2 → 1 total).
        List<Item> allPoItems = new ArrayList<>();
        for (PharmaceuticalBillItem pbi : poBillItems) {
            if (pbi.getBillItem() != null && pbi.getBillItem().getItem() != null) {
                allPoItems.add(pbi.getBillItem().getItem());
            }
        }
        Map<Long, double[]> lastRatesMap = buildLastRatesMap(allPoItems);

        for (PharmaceuticalBillItem pbiInApprovedOrder : poBillItems) {

            if (pbiInApprovedOrder.getBillItem() == null) {
                continue;
            }

            Long poItemId = pbiInApprovedOrder.getBillItem().getId();
            double receivedQty = Math.abs(grnQtyMap.getOrDefault(poItemId, 0.0))
                    - Math.abs(grnCancelledQtyMap.getOrDefault(poItemId, 0.0));
            double receivedFreeQty = Math.abs(grnFreeQtyMap.getOrDefault(poItemId, 0.0))
                    - Math.abs(grnCancelledFreeQtyMap.getOrDefault(poItemId, 0.0));

            double remains = Math.max(0.0, Math.abs(pbiInApprovedOrder.getQty()) - Math.abs(receivedQty));
            double remainFreeQty = Math.max(0.0, pbiInApprovedOrder.getFreeQty() - Math.abs(receivedFreeQty));

            if (remains > 0 || remainFreeQty > 0) {
                BillItem newlyCreatedBillItemForGrn = new BillItem();
                newlyCreatedBillItemForGrn.setSearialNo(getBillItems().size());
                newlyCreatedBillItemForGrn.setItem(pbiInApprovedOrder.getBillItem().getItem());
                newlyCreatedBillItemForGrn.setReferanceBillItem(pbiInApprovedOrder.getBillItem());

                // Since pbis are always in units, we need to convert appropriately for BillItem
                if (pbiInApprovedOrder.getBillItem().getItem() instanceof com.divudi.core.entity.pharmacy.Ampp) {
                    // For Ampp items, BillItem quantity should be in packs, so convert units to packs
                    double unitsPerPack = pbiInApprovedOrder.getBillItem().getItem().getDblValue();
                    unitsPerPack = unitsPerPack > 0 ? unitsPerPack : 1.0;
                    newlyCreatedBillItemForGrn.setQty(remains / unitsPerPack); // Convert units to packs
                    newlyCreatedBillItemForGrn.setTmpQty(remains / unitsPerPack);
                    newlyCreatedBillItemForGrn.setTmpFreeQty(remainFreeQty / unitsPerPack);
                } else {
                    // For Amp items, BillItem quantity should also be in units
                    newlyCreatedBillItemForGrn.setQty(remains);
                    newlyCreatedBillItemForGrn.setTmpFreeQty(remainFreeQty);
                }

                PharmaceuticalBillItem newlyCreatedPbiForGrn = new PharmaceuticalBillItem();
                newlyCreatedPbiForGrn.setBillItem(newlyCreatedBillItemForGrn);
                double tmpQty = newlyCreatedBillItemForGrn.getQty();
                double tmpFreeQty = newlyCreatedBillItemForGrn.getTmpFreeQty();

                // Previous received quantities should always be stored in units (for tracking)
                newlyCreatedBillItemForGrn.setPreviousRecieveQtyInUnit(remains);
                newlyCreatedBillItemForGrn.setPreviousRecieveFreeQtyInUnit(remainFreeQty);

                // PharmaceuticalBillItem quantities are always in units
                newlyCreatedPbiForGrn.setQty(remains);
                newlyCreatedPbiForGrn.setFreeQty(remainFreeQty);

                double pr = pbiInApprovedOrder.getPurchaseRate(); // This is per unit rate
                double rr = pbiInApprovedOrder.getRetailRate(); // This is per unit rate

                if (pr == 0.0) {
                    double[] rates = lastRatesMap.get(newlyCreatedBillItemForGrn.getItem().getId());
                    if (rates != null && rates[0] > 0.0) {
                        pr = rates[0];
                    }
                }

                if (rr == 0.0) {
                    double[] rates = lastRatesMap.get(newlyCreatedBillItemForGrn.getItem().getId());
                    if (rates != null && rates[1] > 0.0) {
                        rr = rates[1];
                    }
                }

                // Set rates - for pbi they are always per unit rates
                newlyCreatedPbiForGrn.setPurchaseRate(pr);
                newlyCreatedPbiForGrn.setRetailRate(rr);

                // For BillItemFinanceDetails, we need the rate per BillItem unit
                double lineGrossRateForBillItem = pr;
                double retailRateForBillItem = rr;

                if (pbiInApprovedOrder.getBillItem().getItem() instanceof com.divudi.core.entity.pharmacy.Ampp) {
                    // For Ampp, BillItem is in packs, so we need pack rates
                    double unitsPerPack = pbiInApprovedOrder.getBillItem().getItem().getDblValue();
                    unitsPerPack = unitsPerPack > 0 ? unitsPerPack : 1.0;
                    lineGrossRateForBillItem = pr * unitsPerPack; // Convert unit rate to pack rate

                    // For retail rate, check if we have a pack rate from PO
                    double retailRatePack = pbiInApprovedOrder.getRetailRatePack();
                    if (retailRatePack > 0) {
                        // Use the pack rate directly from PO
                        retailRateForBillItem = retailRatePack;
                    } else if (pbiInApprovedOrder.getRetailRate() > 0) {
                        // PO has unit rate, convert to pack rate
                        retailRateForBillItem = pbiInApprovedOrder.getRetailRate() * unitsPerPack;
                    } else {
                        // Use fallback rate directly (getLastRetailRateByBillItemFinanceDetails likely returns pack rate for AMPP)
                        retailRateForBillItem = rr;
                    }
                } else {
                }

                newlyCreatedBillItemForGrn.setPharmaceuticalBillItem(newlyCreatedPbiForGrn);

                BillItemFinanceDetails fd = new BillItemFinanceDetails(newlyCreatedBillItemForGrn);

                // Set quantities in BillItemFinanceDetails to match the BillItem quantities
                fd.setQuantity(java.math.BigDecimal.valueOf(newlyCreatedBillItemForGrn.getQty()));
                fd.setFreeQuantity(java.math.BigDecimal.valueOf(newlyCreatedBillItemForGrn.getTmpFreeQty()));
                fd.setLineGrossRate(java.math.BigDecimal.valueOf(lineGrossRateForBillItem));
                fd.setLineDiscountRate(java.math.BigDecimal.ZERO);
                fd.setRetailSaleRate(java.math.BigDecimal.valueOf(retailRateForBillItem));
                fd.setLineNetRate(BigDecimal.valueOf(lineGrossRateForBillItem));

                newlyCreatedBillItemForGrn.setBillItemFinanceDetails(fd);
                recalculateFinancialsBeforeAddingBillItem(fd);

                newlyCreatedBillItemForGrn.getPharmaceuticalBillItem().setLastPurchaseRate(pr);
                newlyCreatedBillItemForGrn.getPharmaceuticalBillItem().setLastPurchaseRateInUnit(pr);
                newlyCreatedBillItemForGrn.getPharmaceuticalBillItem().setLastPurchaseRatePack(pr * fd.getUnitsPerPack().doubleValue());

                getBillItems().add(newlyCreatedBillItemForGrn);
            }

        }

    }

    public void generateBillComponent(Bill importGrnBill) {

        for (BillItem importBi : importGrnBill.getBillItems()) {
            PharmaceuticalBillItem i = importBi.getPharmaceuticalBillItem();
            double remains = Math.max(0.0, i.getQty() - calculateRemainigQtyFromOrder(i));
            double remainFreeQty = Math.max(0.0, i.getFreeQty() - calculateRemainingFreeQtyFromOrder(i));

            if (remains > 0 || remainFreeQty > 0) {
                BillItem bi = new BillItem();
                bi.setSearialNo(getBillItems().size());
                bi.setItem(i.getBillItem().getItem());
                bi.setReferanceBillItem(i.getBillItem());

                // Since PBI quantities are always in units, convert appropriately for BillItem
                if (i.getBillItem().getItem() instanceof com.divudi.core.entity.pharmacy.Ampp) {
                    // For Ampp items, BillItem quantity should be in packs
                    double unitsPerPack = i.getBillItem().getItem().getDblValue();
                    unitsPerPack = unitsPerPack > 0 ? unitsPerPack : 1.0;
                    bi.setQty(remains / unitsPerPack);
                    bi.setTmpQty(remains / unitsPerPack);
                    bi.setTmpFreeQty(remainFreeQty / unitsPerPack);
                } else {
                    // For Amp items, quantities are already in units
                    bi.setQty(remains);
                    bi.setTmpQty(remains);
                    bi.setTmpFreeQty(remainFreeQty);
                }
                //Set Suggession
//                bi.setTmpSuggession(getPharmacyCalculation().getSuggessionOnly(bi.getItem()));

                PharmaceuticalBillItem ph = new PharmaceuticalBillItem();
                ph.setBillItem(bi);
                double tmpQty = bi.getQty();
                double tmpFreeQty = bi.getTmpFreeQty();

                // Previous received quantities are always stored in units
                bi.setPreviousRecieveQtyInUnit(remains);
                bi.setPreviousRecieveFreeQtyInUnit(remainFreeQty);

                // PharmaceuticalBillItem quantities are always in units
                ph.setQty(remains);
                ph.setQtyInUnit(remains);

                ph.setFreeQtyInUnit(remainFreeQty);
                ph.setFreeQty(remainFreeQty);

                ph.setPurchaseRate(i.getPurchaseRate());
                ph.setRetailRate(i.getRetailRate());

                ph.setDoe(i.getDoe());
                ph.setStringValue(i.getStringValue());

                double wr = getWholesaleRate(
                        ph.getPurchaseRate(), ph.getQtyInUnit(), ph.getFreeQtyInUnit());
                ph.setWholesaleRate(wr);

                ph.setLastPurchaseRate(getPharmacyBean().getLastPurchaseRate(bi.getItem(), getSessionController().getDepartment()));

                bi.setPharmaceuticalBillItem(ph);

                BillItemFinanceDetails fd = new BillItemFinanceDetails(bi);
                // Set quantities to match BillItem quantities (not PBI quantities)
                fd.setQuantity(java.math.BigDecimal.valueOf(tmpQty));
                fd.setFreeQuantity(java.math.BigDecimal.valueOf(tmpFreeQty));

                // Set rates appropriate for BillItem unit type
                if (bi.getItem() instanceof com.divudi.core.entity.pharmacy.Ampp) {
                    // For Ampp, BillItem is in packs, so use pack rates
                    double unitsPerPack = bi.getItem().getDblValue();
                    unitsPerPack = unitsPerPack > 0 ? unitsPerPack : 1.0;
                    fd.setLineGrossRate(java.math.BigDecimal.valueOf(ph.getPurchaseRate() * unitsPerPack));
                    fd.setRetailSaleRate(java.math.BigDecimal.valueOf(ph.getRetailRate() * unitsPerPack));
                } else {
                    // For Amp, BillItem is in units, so use unit rates
                    fd.setLineGrossRate(java.math.BigDecimal.valueOf(ph.getPurchaseRate()));
                    fd.setRetailSaleRate(java.math.BigDecimal.valueOf(ph.getRetailRate()));
                }
                fd.setWholesaleRate(BigDecimal.valueOf(wr));
                bi.setBillItemFinanceDetails(fd);
                recalculateFinancialsBeforeAddingBillItem(fd);

                getBillItems().add(bi);
                //  getBillItems().r
            }

        }
    }

    public void generateBillComponentAll() {

        for (PharmaceuticalBillItem i : getPharmaceuticalBillItemFacade().getPharmaceuticalBillItems(getApproveBill())) {
            double remains = i.getQtyInUnit() - calculateRemainigQtyFromOrder(i);

            BillItem bi = new BillItem();
            bi.setSearialNo(getBillItems().size());
            bi.setItem(i.getBillItem().getItem());
            bi.setReferanceBillItem(i.getBillItem());

            // Since PBI quantities are always in units, convert appropriately for BillItem
            if (i.getBillItem().getItem() instanceof com.divudi.core.entity.pharmacy.Ampp) {
                // For Ampp items, BillItem quantity should be in packs
                double unitsPerPack = i.getBillItem().getItem().getDblValue();
                unitsPerPack = unitsPerPack > 0 ? unitsPerPack : 1.0;
                bi.setQty(remains / unitsPerPack);
                bi.setTmpQty(remains / unitsPerPack);
            } else {
                // For Amp items, quantities are already in units
                bi.setQty(remains);
                bi.setTmpQty(remains);
            }
            //Set Suggession
//                bi.setTmpSuggession(getPharmacyCalculation().getSuggessionOnly(bi.getItem()));

            PharmaceuticalBillItem ph = new PharmaceuticalBillItem();
            ph.setBillItem(bi);
            double tmpQty = bi.getQty();

            // PharmaceuticalBillItem quantities are always in units
            ph.setQty(remains);
            ph.setQtyInUnit(remains);

            ph.setFreeQty(i.getFreeQty());
            ph.setFreeQtyInUnit(i.getFreeQty());

            ph.setPurchaseRate(i.getPurchaseRate());
            ph.setRetailRate(i.getRetailRate());

            double wr = getWholesaleRate(
                    ph.getPurchaseRate(), ph.getQtyInUnit(), ph.getFreeQtyInUnit());
            ph.setWholesaleRate(wr);

            ph.setLastPurchaseRate(getPharmacyBean().getLastPurchaseRate(bi.getItem(), getSessionController().getDepartment()));
            ph.setFreeQty(i.getFreeQty());

            bi.setPharmaceuticalBillItem(ph);

            BillItemFinanceDetails fd = new BillItemFinanceDetails(bi);
            // Set quantities to match BillItem quantities (not PBI quantities)
            fd.setQuantity(java.math.BigDecimal.valueOf(tmpQty));
            fd.setFreeQuantity(java.math.BigDecimal.valueOf(i.getFreeQty()));

            // Set rates appropriate for BillItem unit type
            if (bi.getItem() instanceof com.divudi.core.entity.pharmacy.Ampp) {
                // For Ampp, BillItem is in packs, so use pack rates
                double unitsPerPack = bi.getItem().getDblValue();
                unitsPerPack = unitsPerPack > 0 ? unitsPerPack : 1.0;
                fd.setLineGrossRate(java.math.BigDecimal.valueOf(ph.getPurchaseRate() * unitsPerPack));
                fd.setRetailSaleRate(java.math.BigDecimal.valueOf(ph.getRetailRate() * unitsPerPack));
            } else {
                // For Amp, BillItem is in units, so use unit rates
                fd.setLineGrossRate(java.math.BigDecimal.valueOf(ph.getPurchaseRate()));
                fd.setRetailSaleRate(java.math.BigDecimal.valueOf(ph.getRetailRate()));
            }
            fd.setWholesaleRate(BigDecimal.valueOf(wr));
            bi.setBillItemFinanceDetails(fd);
            recalculateFinancialsBeforeAddingBillItem(fd);

            getBillItems().add(bi);
            //  getBillItems().r

        }
    }

    public void createGrn() {
        setFromInstitution(getApproveBill().getToInstitution());
        setReferenceInstitution(getSessionController().getLoggedUser().getInstitution());
        generateBillComponent();

        // Copy discount from the approved purchase order to GRN
        if (getApproveBill() != null) {
            getGrnBill().setDiscount(getApproveBill().getDiscount());
        }

        // Ensure bill discount synchronization before distribution
        ensureBillDiscountSynchronization();
        calculateBillTotalsFromItems();
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
        recalculateProfitMarginsForAllItems();

    }

    public void calculateBillTotalsFromItems() {
        calculateBillTotalsFromItemsForPurchases(getGrnBill(), getBillItems());
    }

    // Keep the old method for backward compatibility if needed
    @Deprecated
    public void calculateBillTotalsFromItemsOld() {
        int serialNo = 0;

        // Bill-level inputs: do not calculate here
        BigDecimal billDiscount = BigDecimal.valueOf(getGrnBill().getDiscount());
        BigDecimal billExpense = BigDecimal.ZERO;
        BigDecimal billTax = BigDecimal.ZERO;
        BigDecimal billCost = BigDecimal.ZERO;

        // Totals from bill items
        BigDecimal totalLineDiscounts = BigDecimal.ZERO;
        BigDecimal totalDiscount = BigDecimal.ZERO;
        BigDecimal totalLineExpenses = BigDecimal.ZERO;
        BigDecimal totalExpense = BigDecimal.ZERO;
        BigDecimal totalCost = BigDecimal.ZERO;
        BigDecimal totalCostLines = BigDecimal.ZERO;

        BigDecimal totalTax = BigDecimal.ZERO;
        BigDecimal totalTaxLines = BigDecimal.ZERO;

        BigDecimal totalFreeItemValue = BigDecimal.ZERO;
        BigDecimal totalPurchase = BigDecimal.ZERO;
        BigDecimal totalRetail = BigDecimal.ZERO;
        BigDecimal totalWholesale = BigDecimal.ZERO;
        BigDecimal totalQty = BigDecimal.ZERO;
        BigDecimal totalFreeQty = BigDecimal.ZERO;
        BigDecimal totalQtyAtomic = BigDecimal.ZERO;
        BigDecimal totalFreeQtyAtomic = BigDecimal.ZERO;

        BigDecimal grossTotal = BigDecimal.ZERO;
        BigDecimal lineGrossTotal = BigDecimal.ZERO;
        BigDecimal netTotal = BigDecimal.ZERO;
        BigDecimal lineNetTotal = BigDecimal.ZERO;

        for (BillItem bi : getBillItems()) {
            PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItem();
            BillItemFinanceDetails f = bi.getBillItemFinanceDetails();

            if (bi.getItem() instanceof Ampp) {
                bi.setQty(pbi.getQtyPacks());
                bi.setRate(pbi.getPurchaseRatePack());
            } else if (bi.getItem() instanceof Amp) {
                bi.setQty(pbi.getQty());
                bi.setRate(pbi.getPurchaseRate());
            }

            bi.setSearialNo(serialNo++);
            // Use net rate, not gross rate for netValue
            double netValue = bi.getQty() * bi.getNetRate();
            bi.setNetValue(0 - netValue);

            if (f != null) {
                BigDecimal qty = Optional.ofNullable(f.getQuantity()).orElse(BigDecimal.ZERO);
                BigDecimal freeQty = Optional.ofNullable(f.getFreeQuantity()).orElse(BigDecimal.ZERO);
                BigDecimal costRate = Optional.ofNullable(f.getLineCostRate()).orElse(BigDecimal.ZERO);
                BigDecimal retailRate = Optional.ofNullable(f.getRetailSaleRate()).orElse(BigDecimal.ZERO);
                BigDecimal wholesaleRate = Optional.ofNullable(f.getWholesaleRate()).orElse(BigDecimal.ZERO);

                BigDecimal qtyTotal = qty.add(freeQty);
                BigDecimal retailValue = retailRate.multiply(qtyTotal);
                BigDecimal wholesaleValue = wholesaleRate.multiply(qtyTotal);
                BigDecimal freeItemValue = costRate.multiply(freeQty);

                totalLineDiscounts = totalLineDiscounts.add(Optional.ofNullable(f.getLineDiscount()).orElse(BigDecimal.ZERO));
                totalLineExpenses = totalLineExpenses.add(Optional.ofNullable(f.getLineExpense()).orElse(BigDecimal.ZERO));
                totalTaxLines = totalTaxLines.add(Optional.ofNullable(f.getLineTax()).orElse(BigDecimal.ZERO));
                totalCostLines = totalCostLines.add(Optional.ofNullable(f.getLineCost()).orElse(BigDecimal.ZERO));

                totalDiscount = totalDiscount.add(Optional.ofNullable(f.getTotalDiscount()).orElse(BigDecimal.ZERO));
                totalExpense = totalExpense.add(Optional.ofNullable(f.getTotalExpense()).orElse(BigDecimal.ZERO));
                totalCost = totalCost.add(Optional.ofNullable(f.getTotalCost()).orElse(BigDecimal.ZERO));
                totalTax = totalTax.add(Optional.ofNullable(f.getTotalTax()).orElse(BigDecimal.ZERO));

                totalFreeItemValue = totalFreeItemValue.add(freeItemValue);
                totalPurchase = totalPurchase.add(Optional.ofNullable(f.getValueAtPurchaseRate()).orElse(BigDecimal.ZERO));
                totalRetail = totalRetail.add(retailValue);
                totalWholesale = totalWholesale.add(wholesaleValue);

                totalQty = totalQty.add(qty);
                totalFreeQty = totalFreeQty.add(freeQty);
                totalQtyAtomic = totalQtyAtomic.add(Optional.ofNullable(f.getQuantityByUnits()).orElse(BigDecimal.ZERO));
                totalFreeQtyAtomic = totalFreeQtyAtomic.add(Optional.ofNullable(f.getFreeQuantityByUnits()).orElse(BigDecimal.ZERO));

                grossTotal = grossTotal.add(Optional.ofNullable(f.getLineNetTotal()).orElse(BigDecimal.ZERO));
                lineGrossTotal = lineGrossTotal.add(Optional.ofNullable(f.getLineGrossTotal()).orElse(BigDecimal.ZERO));

                netTotal = netTotal.add(Optional.ofNullable(f.getNetTotal()).orElse(BigDecimal.ZERO));
                BigDecimal itemLineNetTotal = Optional.ofNullable(f.getLineNetTotal()).orElse(BigDecimal.ZERO);
                lineNetTotal = lineNetTotal.add(itemLineNetTotal);
            }

        }

        // Assign legacy totals
        getGrnBill().setTotal(grossTotal.doubleValue());
        getGrnBill().setNetTotal(netTotal.doubleValue());
        getGrnBill().setSaleValue(totalRetail.doubleValue());

        // Assign to BillFinanceDetails
        BillFinanceDetails bfd = getGrnBill().getBillFinanceDetails();
        if (bfd == null) {
            bfd = new BillFinanceDetails(getGrnBill());
            getGrnBill().setBillFinanceDetails(bfd);
        }

        // Inputs from user or UI – left unchanged if already set
        bfd.setBillDiscount(bfd.getBillDiscount() != null ? bfd.getBillDiscount() : billDiscount);
        bfd.setBillExpense(bfd.getBillExpense() != null ? bfd.getBillExpense() : billExpense);
        bfd.setBillTaxValue(bfd.getBillTaxValue() != null ? bfd.getBillTaxValue() : billTax);
        bfd.setBillCostValue(bfd.getBillCostValue() != null ? bfd.getBillCostValue() : billCost);

        // Assign calculated from items
        bfd.setLineDiscount(totalLineDiscounts);
        bfd.setLineExpense(totalLineExpenses);
        bfd.setItemTaxValue(totalTaxLines);
        bfd.setLineCostValue(totalCostLines);

        bfd.setTotalDiscount(totalDiscount);
        bfd.setTotalExpense(totalExpense);
        bfd.setTotalCostValue(totalCost);
        bfd.setTotalTaxValue(totalTax);

        bfd.setTotalOfFreeItemValues(totalFreeItemValue);
        bfd.setTotalPurchaseValue(totalPurchase);
        bfd.setTotalRetailSaleValue(totalRetail);
        bfd.setTotalWholesaleValue(totalWholesale);

        bfd.setTotalQuantity(totalQty);
        bfd.setTotalFreeQuantity(totalFreeQty);
        bfd.setTotalQuantityInAtomicUnitOfMeasurement(totalQtyAtomic);
        bfd.setTotalFreeQuantityInAtomicUnitOfMeasurement(totalFreeQtyAtomic);

        bfd.setGrossTotal(grossTotal);
        bfd.setLineGrossTotal(lineGrossTotal);
        bfd.setNetTotal(netTotal);
        bfd.setLineNetTotal(lineNetTotal);
    }

    public void createGrn(Bill importGrn) {
        setFromInstitution(importGrn.getToInstitution());
        setReferenceInstitution(importGrn.getDepartment().getInstitution());
        generateBillComponent(importGrn);
        calGrossTotal();
    }

    public void createGrnAll() {
        getGrnBill().setPaymentMethod(getApproveBill().getPaymentMethod());
        getGrnBill().setFromInstitution(getApproveBill().getToInstitution());
        getGrnBill().setReferenceInstitution(getSessionController().getLoggedUser().getInstitution());
        generateBillComponentAll();
        calGrossTotal();
    }

    public void createGrnWholesale() {
        getGrnBill().setBillTypeAtomic(BillTypeAtomic.PHARMACY_GRN_WHOLESALE);
        getGrnBill().setPaymentMethod(getApproveBill().getPaymentMethod());
        getGrnBill().setFromInstitution(getApproveBill().getToInstitution());
        getGrnBill().setReferenceInstitution(getSessionController().getLoggedUser().getInstitution());
        generateBillComponent();
        calGrossTotal();
    }

    private double getRetailPrice(BillItem billItem) {
        if (billItem == null || billItem.getReferanceBillItem() == null) {
            return 0;
        }
        String sql = "select (p.retailRate) from PharmaceuticalBillItem p where p.billItem=:b";
        HashMap hm = new HashMap();
        hm.put("b", billItem.getReferanceBillItem());
        return getPharmaceuticalBillItemFacade().findDoubleByJpql(sql, hm);
    }

    private double getWholesaleRate(double purchaseRate, double qtyInUnit, double freeQtyInUnit) {
        double wholesaleFactor
                = configOptionApplicationController.getDoubleValueByKey("Wholesale Rate Factor", 1.08);
        return (purchaseRate * wholesaleFactor) * qtyInUnit / (freeQtyInUnit + qtyInUnit);
    }

    private void applyFinanceDetailsToPharmaceutical(BillItem bi) {
        applyFinanceDetailsToPharmaceutical(bi, false);
    }

    /**
     * Apply finance details to pharmaceutical bill item
     * @param bi BillItem to process
     * @param preserveDistributedCosts If true, preserve costRate/valueAtCostRate that include bill-level costs
     */
    private void applyFinanceDetailsToPharmaceutical(BillItem bi, boolean preserveDistributedCosts) {
        if (bi == null) {
            return;
        }

        BillItemFinanceDetails f = bi.getBillItemFinanceDetails();
        PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItem();

        if (f == null || pbi == null) {
            return;
        }

        if (preserveDistributedCosts) {
            recalculateFinancialsBeforeAddingBillItemPreservingDistributedCosts(f);
        } else {
            recalculateFinancialsBeforeAddingBillItem(f);
        }

        if (bi.getItem() instanceof com.divudi.core.entity.pharmacy.Ampp) {
            BigDecimal unitsPerPack = Optional.ofNullable(f.getUnitsPerPack())
                    .orElse(BigDecimal.ONE);
            BigDecimal qtyPacks = Optional.ofNullable(f.getQuantity())
                    .orElse(BigDecimal.ZERO);
            BigDecimal qtyUnits = qtyPacks.multiply(unitsPerPack);
            BigDecimal freeQtyPacks = Optional.ofNullable(f.getFreeQuantity())
                    .orElse(BigDecimal.ZERO);
            BigDecimal freeQtyUnits = freeQtyPacks.multiply(unitsPerPack);

            pbi.setQty(qtyUnits.doubleValue());
            pbi.setQtyInUnit(pbi.getQty());
            pbi.setQtyPacks(qtyPacks.doubleValue());

            pbi.setFreeQty(freeQtyUnits.doubleValue());
            pbi.setFreeQtyInUnit(pbi.getFreeQty());
            pbi.setFreeQtyPacks(freeQtyPacks.doubleValue());

            // CRITICAL FIX: Use grossRate (not netRate) and convert pack rate to unit rate for AMPP
            // recalculateFinancialsBeforeAddingBillItem already set correct values, don't overwrite
            // pbi.purchaseRate and purchaseRatePack already set correctly by recalculate method
            // Set cost rate (ALWAYS per unit per HMIS standard)
            // Use totalCostRate which includes distributed bill-level expenses
            BigDecimal totalCostRate = Optional.ofNullable(f.getTotalCostRate()).orElse(BigDecimal.ZERO);
            pbi.setCostRate(totalCostRate.doubleValue());

            pbi.setRetailRate(Optional.ofNullable(f.getRetailSaleRatePerUnit()).orElse(BigDecimal.ZERO).doubleValue());
            pbi.setRetailRatePack(Optional.ofNullable(f.getRetailSaleRate()).orElse(BigDecimal.ZERO).doubleValue());
            pbi.setRetailRateInUnit(Optional.ofNullable(f.getRetailSaleRatePerUnit()).orElse(BigDecimal.ZERO).doubleValue());

            pbi.setWholesaleRate(Optional.ofNullable(f.getWholesaleRatePerUnit()).orElse(BigDecimal.ZERO).doubleValue());
            pbi.setWholesaleRatePack(Optional.ofNullable(f.getWholesaleRate()).orElse(BigDecimal.ZERO).doubleValue());

            // Update BillItem quantity and rate in packs
            bi.setQty(qtyPacks.doubleValue());
            bi.setRate(pbi.getPurchaseRatePack());
        } else {
            BigDecimal qty = Optional.ofNullable(f.getQuantityByUnits()).orElse(BigDecimal.ZERO);
            BigDecimal freeQty = Optional.ofNullable(f.getFreeQuantityByUnits()).orElse(BigDecimal.ZERO);

            pbi.setQty(qty.doubleValue());
            pbi.setQtyInUnit(pbi.getQty());
            pbi.setQtyPacks(pbi.getQty());

            pbi.setFreeQty(freeQty.doubleValue());
            pbi.setFreeQtyInUnit(pbi.getFreeQty());
            pbi.setFreeQtyPacks(pbi.getFreeQty());

            // CRITICAL FIX: recalculateFinancialsBeforeAddingBillItem already set correct values, don't overwrite
            // pbi.purchaseRate and purchaseRatePack already set correctly by recalculate method
            // Set cost rate (ALWAYS per unit per HMIS standard)
            // Use totalCostRate which includes distributed bill-level expenses
            BigDecimal totalCostRate = Optional.ofNullable(f.getTotalCostRate()).orElse(BigDecimal.ZERO);
            pbi.setCostRate(totalCostRate.doubleValue());

            double r = Optional.ofNullable(f.getRetailSaleRatePerUnit()).orElse(BigDecimal.ZERO).doubleValue();
            pbi.setRetailRate(r);
            pbi.setRetailRatePack(r);
            pbi.setRetailRateInUnit(r);

            double wr = Optional.ofNullable(f.getWholesaleRatePerUnit()).orElse(BigDecimal.ZERO).doubleValue();
            pbi.setWholesaleRate(wr);
            pbi.setWholesaleRatePack(wr);

            // Update BillItem quantity and rate in units
            bi.setQty(qty.doubleValue());
            bi.setRate(pbi.getPurchaseRate());
        }
    }

    public void onEdit(RowEditEvent event) {
        BillItem editingBillItem = (BillItem) event.getObject();
        setBatch(editingBillItem);
        onEdit(editingBillItem);
    }

    public void checkQty(BillItem bi) {

        if (bi.getTmpQty() < 0.0) {
            bi.setTmpQty(0.0);
        }

        if (bi.getTmpFreeQty() < 0.0) {
            bi.setTmpFreeQty(0.0);
        }

        onEdit(bi);
    }

    /**
     * Clamps a bill item's quantity down to the PO's remaining orderable
     * qty and surfaces an error message when it's over. Shared by both
     * onEdit() (Purchase Rate blur) and qtyChangedListner() (Qty field's
     * own blur) so the rule is enforced - and visible - no matter which
     * field the user edits. See issue #22681: previously only onEdit() had
     * this check, and its f:ajax render list didn't include the Qty field
     * or the messages panel, so the clamp silently corrected the saved qty
     * while the screen kept showing the rejected value.
     */
    private void clampQuantityToRemaining(BillItem tmp, BillItemFinanceDetails f) {
        if (tmp.getReferanceBillItem() != null) {
            // getRemainingQty() returns a unit-based quantity, but f.getQuantity()
            // is in packs for Ampp lines (BillItem quantities for Ampp are always
            // packs - see generateBillComponent()). Convert the remaining units to
            // the line's own unit, so the comparison is apples-to-apples for both
            // Amp (units-per-pack 1) and Ampp items (CodeRabbit #24005).
            double remainsInUnits = getRemainingQty(tmp.getPharmaceuticalBillItem());
            double unitsPerPack = 1.0;
            if (tmp.getItem() instanceof Ampp) {
                double dblVal = tmp.getItem().getDblValue();
                unitsPerPack = dblVal > 0.0 ? dblVal : 1.0;
            }
            // A PO that is already overcommitted (prior GRNs + sibling rows already
            // exceed the ordered qty) can make the units-based remainder negative;
            // floor at zero instead of writing a negative quantity onto this line
            // (CodeRabbit #24005).
            double remains = Math.max(remainsInUnits / unitsPerPack, 0.0);
            if (remains < f.getQuantity().doubleValue()) {
                f.setQuantity(java.math.BigDecimal.valueOf(remains));
                tmp.setTmpQty(remains);
                JsfUtil.addErrorMessage("You cant Change Qty than Remaining qty");
            }
        }
    }

    public void onEdit(BillItem tmp) {
        setBatch(tmp);
        BillItemFinanceDetails f = tmp.getBillItemFinanceDetails();
        if (f == null) {
            return;
        }
        clampQuantityToRemaining(tmp, f);

        if (f.getLineGrossRate().compareTo(f.getRetailSaleRatePerUnit()) > 0) {
            f.setRetailSaleRatePerUnit(f.getLineGrossRate());
            JsfUtil.addErrorMessage("You cant set retail price below purchase rate");
        }
        recalculateFinancialsBeforeAddingBillItem(f);
        calculateBillTotalsFromItems();
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());

        calDifference();
        recalculateProfitMarginsForAllItems();
    }

    public void lineDiscountRateChangedListner(BillItem tmp) {
        BillItemFinanceDetails f = tmp.getBillItemFinanceDetails();
        if (f == null) {
            return;
        }
        recalculateFinancialsBeforeAddingBillItem(f);
        ensureBillDiscountSynchronization();
        calculateBillTotalsFromItems();
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
        calDifference();
        // Recompute margins as free quantity changes affect potential income
        recalculateProfitMarginsForAllItems();
    }

    public void retailRateChangedListner(BillItem tmp) {
        BillItemFinanceDetails f = tmp.getBillItemFinanceDetails();
        if (f == null) {
            return;
        }
        recalculateFinancialsBeforeAddingBillItem(f);

        // Same message as the save check; warning only, the rate is not changed.
        String purchaseAboveRetailWarning = purchaseAboveRetailMessage(java.util.Collections.singletonList(tmp));
        if (!purchaseAboveRetailWarning.isEmpty()) {
            JsfUtil.addErrorMessage(purchaseAboveRetailWarning);
        }

        // Redistribute bill discount after retail rate changes (even if discount is 0 to clear previous distributions)
        ensureBillDiscountSynchronization();
        calculateBillTotalsFromItems();
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
        recalculateProfitMarginsForAllItems();
        calDifference();
    }

    public void wholesaleRateChangedListner(BillItem tmp) {
        BillItemFinanceDetails f = tmp.getBillItemFinanceDetails();
        if (f == null) {
            return;
        }
        recalculateFinancialsBeforeAddingBillItem(f);

        // Redistribute bill discount after wholesale rate changes (even if discount is 0 to clear previous distributions)
        ensureBillDiscountSynchronization();
        calculateBillTotalsFromItems();
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
        recalculateProfitMarginsForAllItems();
        calDifference();
    }

    public void freeQtyChangedListner(BillItem tmp) {
        BillItemFinanceDetails f = tmp.getBillItemFinanceDetails();
        if (f == null) {
            return;
        }

        // Validate integer-only free quantity if configuration is enabled
        if (configOptionController.getBooleanValueByKey("Pharmacy Purchase - Quantity Must Be Integer", true)) {
            BigDecimal freeQty = f.getFreeQuantity();
            if (freeQty != null && freeQty.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0) {
                f.setFreeQuantity(BigDecimal.ZERO);
                recalculateFinancialsBeforeAddingBillItem(f);
                ensureBillDiscountSynchronization();
                calculateBillTotalsFromItems();
                distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
                calDifference();
                recalculateProfitMarginsForAllItems();
                JsfUtil.addErrorMessage("Please enter only whole numbers (integers) for free quantity. Decimal values are not allowed.");
                return;
            }
        }

        recalculateFinancialsBeforeAddingBillItem(f);

        // Ensure discount synchronization after free quantity changes
        ensureBillDiscountSynchronization();
        calculateBillTotalsFromItems();
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
        calDifference();
        // Recompute margins as free quantity changes affect potential income
        recalculateProfitMarginsForAllItems();
    }

    public void qtyChangedListner(BillItem tmp) {
        BillItemFinanceDetails f = tmp.getBillItemFinanceDetails();
        if (f == null) {
            return;
        }

        // Validate integer-only quantity if configuration is enabled
        if (configOptionController.getBooleanValueByKey("Pharmacy Purchase - Quantity Must Be Integer", true)) {
            BigDecimal qty = f.getQuantity();
            if (qty != null && qty.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0) {
                f.setQuantity(BigDecimal.ZERO);
                recalculateFinancialsBeforeAddingBillItem(f);
                ensureBillDiscountSynchronization();
                calculateBillTotalsFromItems();
                distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
                calDifference();
                JsfUtil.addErrorMessage("Please enter only whole numbers (integers) for quantity. Decimal values are not allowed.");
                return;
            }
        }

        clampQuantityToRemaining(tmp, f);

        recalculateFinancialsBeforeAddingBillItem(f);

        // Redistribute bill discount after quantity changes (even if discount is 0 to clear previous distributions)
        ensureBillDiscountSynchronization();
        calculateBillTotalsFromItems();
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
        calDifference();
    }

    public void onEditPurchaseRate(BillItem tmp) {
        double retail = tmp.getPharmaceuticalBillItem().getPurchaseRate() + (tmp.getPharmaceuticalBillItem().getPurchaseRate() * (getPharmacyBean().getMaximumRetailPriceChange() / 100));
        tmp.getPharmaceuticalBillItem().setRetailRate(retail);
    }

    @Deprecated
    public void calGrossTotal() {
        double tmp = 0.0;
        int serialNo = 0;
        for (BillItem p : getBillItems()) {
            BillItemFinanceDetails f = p.getBillItemFinanceDetails();
            if (f != null) {
                java.math.BigDecimal rate = java.util.Optional.ofNullable(f.getLineGrossRate()).orElse(java.math.BigDecimal.ZERO);
                java.math.BigDecimal qty = java.util.Optional.ofNullable(f.getQuantity()).orElse(java.math.BigDecimal.ZERO);
                tmp += rate.multiply(qty).doubleValue();
            }
            p.setSearialNo(serialNo++);
        }
        discountChangedLitener();
    }

    public void calGrossTotalForGrnPreBill() {
        double tmp = 0.0;
        int serialNo = 0;
        for (BillItem p : getBillItems()) {
            BillItemFinanceDetails f = p.getBillItemFinanceDetails();
            if (f != null) {
                java.math.BigDecimal rate = java.util.Optional.ofNullable(f.getLineGrossRate()).orElse(java.math.BigDecimal.ZERO);
                java.math.BigDecimal qty = java.util.Optional.ofNullable(f.getQuantity()).orElse(java.math.BigDecimal.ZERO);
                tmp += rate.multiply(qty).doubleValue();
            }
            p.setSearialNo(serialNo++);
        }

        getGrnBill().setTotal(0 - tmp);
        discountChangedLitener();
    }

    public void discountChangedLitener() {
        ensureBillDiscountSynchronization();
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
        // Recalculate profit margins for all items after discount distribution
        recalculateProfitMarginsForAllItems();
        // The distribution method handles final bill totals via aggregateBillTotalsFromDistributedItems
        calDifference();
    }

    /**
     * Recalculates profit margins for all bill items after discount
     * distribution
     */
    private void recalculateProfitMarginsForAllItems() {
        if (getBillItems() == null || getBillItems().isEmpty()) {
            return;
        }

        for (BillItem item : getBillItems()) {
            if (item != null && item.getBillItemFinanceDetails() != null) {
                // Recalculate profit margin using the updated total cost (which includes distributed discount)
                BigDecimal profitMargin = calculateProfitMarginForPurchasesBigDecimal(item);
                item.getBillItemFinanceDetails().setProfitMargin(profitMargin);
            }
        }
    }

    /**
     * Ensures that both bill.discount and bill.billFinanceDetails.billDiscount
     * are synchronized The service method reads from
     * billFinanceDetails.billDiscount, but UI may store in bill.discount
     */
    private void ensureBillDiscountSynchronization() {
        if (getGrnBill() == null) {
            return;
        }

        // Ensure BillFinanceDetails exists
        if (getGrnBill().getBillFinanceDetails() == null) {
            getGrnBill().setBillFinanceDetails(new BillFinanceDetails(getGrnBill()));
        }

        // Synchronize discount and tax from bill to billFinanceDetails
        getGrnBill().getBillFinanceDetails().setBillDiscount(BigDecimal.valueOf(getGrnBill().getDiscount()));
        getGrnBill().getBillFinanceDetails().setBillTaxValue(BigDecimal.valueOf(getGrnBill().getTax()));

    }

    public void saveBillFee(BillItem bi) {
        saveBillFee(bi, null);
    }

    public void saveBillFee(BillItem bi, Payment p) {
        BillFee bf = new BillFee();
        bf.setCreatedAt(Calendar.getInstance().getTime());
        bf.setCreater(getSessionController().getLoggedUser());
        bf.setBillItem(bi);
        bf.setPatienEncounter(bi.getBill().getPatientEncounter());
        bf.setPatient(bi.getBill().getPatient());
        bf.setFeeValue(bi.getNetValue());
        bf.setFeeGrossValue(bi.getGrossValue());
        bf.setSettleValue(bi.getNetValue());
        bf.setCreatedAt(new Date());
        bf.setDepartment(getSessionController().getDepartment());
        bf.setInstitution(getSessionController().getInstitution());
        bf.setBill(bi.getBill());

        if (bf.getId() == null) {
            getBillFeeFacade().create(bf);
        }
        // Bill Fee Payment Concept is no loger used. 
        // createBillFeePaymentAndPayment(bf, p);
    }

    public Payment createPayment(Bill bill, PaymentMethod pm) {
        Payment p = new Payment();
        p.setBill(bill);
        setPaymentMethodData(p, pm);
        return p;
    }

    public void setPaymentMethodData(Payment p, PaymentMethod pm) {

        p.setInstitution(getSessionController().getInstitution());
        p.setDepartment(getSessionController().getDepartment());
        p.setCreatedAt(new Date());
        p.setCreater(getSessionController().getLoggedUser());
        p.setPaymentMethod(pm);

        p.setPaidValue(p.getBill().getNetTotal());

        if (p.getId() == null) {
            getPaymentFacade().create(p);
        }

    }

    @Deprecated // THis is NO longer Needed
    public void createBillFeePaymentAndPayment(BillFee bf, Payment p) {
        // BillFeePayment is deprecated and no longer used
    }

    public BillItem getCurrentExpense() {
        if (currentExpense == null) {
            currentExpense = new BillItem();
            currentExpense.setQty(1.0);
            // Explicitly set default value for consideredForCosting
            currentExpense.setConsideredForCosting(true);
        }
        return currentExpense;
    }

    public void setCurrentExpense(BillItem currentExpense) {
        this.currentExpense = currentExpense;
    }

    /**
     * Clear the current expense form completely
     */
    public void clearCurrentExpense() {
        this.currentExpense = null;
    }

    // Method called when expense item is selected from autocomplete
    public void onExpenseItemSelect() {
        // This method is called when an expense item is selected from the autocomplete
    }

    public BilledBill getBill() {
        if (bill == null) {
            bill = new BilledBill();
            bill.setBillType(BillType.StorePurchase);
            bill.setReferenceInstitution(getSessionController().getInstitution());
        }
        return bill;
    }

    public synchronized void addExpense() {
        if (leftStalePage()) {
            return;
        }
        // This saves the bill, which would undo a rejection made meanwhile (#23810).
        if (refuseIfGrnChanged()) {
            return;
        }
        if (getGrnBill().getId() == null) {
            getBillFacade().create(getGrnBill());
            if (getGrnBill().getBillFinanceDetails() == null) {
                getGrnBill().setBillFinanceDetails(new BillFinanceDetails(getGrnBill()));
            }
        }
        if (getCurrentExpense().getItem() == null) {
            JsfUtil.addErrorMessage("Expense ?");
            return;
        }
        if (currentExpense.getQty() == null || currentExpense.getQty().equals(0.0)) {
            currentExpense.setQty(1.0);
        }
        if (currentExpense.getNetRate() == 0.0) {
            currentExpense.setNetRate(currentExpense.getRate());
        }

        currentExpense.setNetValue(currentExpense.getNetRate() * currentExpense.getQty());
        currentExpense.setGrossValue(currentExpense.getRate() * currentExpense.getQty());

        getCurrentExpense().setSearialNo(getGrnBill().getBillExpenses().size());

        // CRITICAL: Set the expenseBill reference for JPA relationship
        getCurrentExpense().setExpenseBill(getGrnBill());

        getGrnBill().getBillExpenses().add(currentExpense);

        // Recalculate expense totals after adding new expense
        recalculateExpenseTotals();

        // Recalculate entire bill totals with updated expense categorization
        calculateBillTotalsFromItems();

        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
        calDifference();
        recalculateProfitMarginsForAllItems();

        try {
            writeGrnOrLeave(() -> {
                if (currentExpense.getId() != null) {
                    getBillItemFacade().edit(currentExpense);
                }
                saveNewRowsAndMerge();
            });
        } catch (GrnApprovalException ex) {
            JsfUtil.addErrorMessage(ex.getMessage());
            return;
        }

        currentExpense = null;
    }

    // Method to recalculate expense totals based on costing categorization
    public void recalculateExpenseTotals() {
        double totalExpenses = 0.0;
        double expensesForCosting = 0.0;
        double expensesNotForCosting = 0.0;

        if (getGrnBill().getBillExpenses() != null) {
            for (BillItem expense : getGrnBill().getBillExpenses()) {
                // Skip retired expenses
                if (expense.isRetired()) {
                    continue;
                }
                double expenseValue = expense.getNetValue();
                totalExpenses += expenseValue;

                if (expense.isConsideredForCosting()) {
                    expensesForCosting += expenseValue;
                } else {
                    expensesNotForCosting += expenseValue;
                }
            }
        }

        getGrnBill().setExpenseTotal(totalExpenses);
        getGrnBill().setExpensesTotalConsideredForCosting(expensesForCosting);
        getGrnBill().setExpensesTotalNotConsideredForCosting(expensesNotForCosting);
    }

    // Method to handle expense costing checkbox changes
    public synchronized void updateExpenseCosting(BillItem expense) {
        if (leftStalePage()) {
            return;
        }
        recalculateExpenseTotals();
        calculateBillTotalsFromItems();
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
        calDifference();
        if (getGrnBill().getId() != null) {
            try {
                writeGrnOrLeave(() -> saveNewRowsAndMerge());
            } catch (GrnApprovalException ex) {
                JsfUtil.addErrorMessage(ex.getMessage());
            }
        }
    }

    // Method to get expenses considered for costing total
    public double getExpensesTotalConsideredForCosting() {
        if (getGrnBill() == null || getGrnBill().getBillExpenses() == null || getGrnBill().getBillExpenses().isEmpty()) {
            return 0.0;
        }

        double total = 0.0;
        for (BillItem expense : getGrnBill().getBillExpenses()) {
            // Skip retired expenses
            if (!expense.isRetired() && expense.isConsideredForCosting()) {
                total += expense.getNetValue();
            }
        }
        return total;
    }

    // Method to get expenses not considered for costing total
    public double getExpensesTotalNotConsideredForCosting() {
        if (getGrnBill() == null || getGrnBill().getBillExpenses() == null || getGrnBill().getBillExpenses().isEmpty()) {
            return 0.0;
        }

        double total = 0.0;
        for (BillItem expense : getGrnBill().getBillExpenses()) {
            // Skip retired expenses
            if (!expense.isRetired() && !expense.isConsideredForCosting()) {
                total += expense.getNetValue();
            }
        }
        return total;
    }

    public synchronized void removeExpense(BillItem expense) {
        if (leftStalePage() || expense == null || refuseIfGrnChanged()) {
            return;
        }
        try {
            writeGrnOrLeave(() -> retireExpense(expense));
        } catch (GrnApprovalException ex) {
            JsfUtil.addErrorMessage(ex.getMessage());
        }
    }

    private void retireExpense(BillItem expense) {
        // Mark expense as retired instead of deleting
        expense.setRetired(true);
        expense.setRetiredAt(new Date());
        expense.setRetirer(getSessionController().getLoggedUser());

        // Before the reload below, which would drop unsaved expenses
        if (getGrnBill().getId() != null) {
            persistNewExpenses();
        }

        // If expense was already persisted, update it in database
        if (expense.getId() != null) {
            getBillItemFacade().edit(expense);
            getBillItemFacade().flush();
        }

        // Reload bill expenses to exclude retired ones
        if (getGrnBill().getId() != null) {
            reloadBillExpenses();
        }

        recalculateExpenseTotals();
        calculateBillTotalsFromItems();
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());

        calDifference();
        if (getGrnBill().getId() != null) {
            saveNewRowsAndMerge();
        }
    }

    /**
     * Reload bill expenses from database excluding retired ones
     */
    private void reloadBillExpenses() {
        if (getGrnBill().getId() != null) {
            String jpql = "SELECT be FROM BillItem be WHERE be.expenseBill.id = :billId AND be.retired = false ORDER BY be.searialNo";
            Map<String, Object> params = new HashMap<>();
            params.put("billId", getGrnBill().getId());
            List<BillItem> activeExpenses = getBillItemFacade().findByJpql(jpql, params);
            getGrnBill().setBillExpenses(activeExpenses);

            // Reindex serial numbers for remaining expenses
            int index = 0;
            for (BillItem be : activeExpenses) {
                be.setSearialNo(index++);
            }
        }
    }

    public double calExpenses() {
        double tot = 0.0;
        if (getGrnBill().getBillExpenses() != null) {
            for (BillItem be : getGrnBill().getBillExpenses()) {
                // Skip retired expenses
                if (!be.isRetired()) {
                    tot = tot + be.getNetValue();
                }
            }
        }
        return tot;
    }

    public void calTotal() {
        double tot = 0.0;
        double exp = 0.0;
        int serialNo = 0;
        for (BillItem p : getBillItems()) {
            p.setQty(p.getPharmaceuticalBillItem().getQtyInUnit());
            p.setRate(p.getPharmaceuticalBillItem().getPurchaseRateInUnit());
            serialNo++;
            p.setSearialNo(serialNo);
            if (p.getParentBillItem() == null) {
                double netValue = p.getQty() * p.getRate();
                p.setNetValue(0 - netValue);
                tot += p.getNetValue();
            }
        }

        for (BillItem e : getGrnBill().getBillExpenses()) {
            // Skip retired expenses
            if (!e.isRetired()) {
                double nv = e.getNetRate() * e.getQty();
                e.setNetValue(0 - nv);
                exp += e.getNetValue();
            }
        }

        getBill().setExpenseTotal(exp);
        getBill().setTotal(tot);
        getBill().setNetTotal(tot + exp);

    }

//    public double getNetTotal() {
//
//        double tmp = getGrnBill().getTotal() + getGrnBill().getTax() - getGrnBill().getDiscount();
//        getGrnBill().setNetTotal(tmp);
//
//        return tmp;
//    }
    public void setApproveBill(Bill approveBill) {
        newPageToken();
        this.approveBill = approveBill;
//        grnBill = null;
//        dealor = null;
//        pos = null;
//        printPreview = false;
//        billItems = null;
//        createGrn();
    }

    public Bill getGrnBill() {
        // Use the same object as currentGrnBillPre for one-bill approach
        Bill bill = getCurrentGrnBillPre();

        // Ensure it has BillFinanceDetails for calculations
        if (bill.getBillFinanceDetails() == null) {
            bill.setBillFinanceDetails(new BillFinanceDetails(bill));
        }

        return bill;
    }

    @Deprecated // Use getCurrentGrnBillPre() directly if needed for setting
    public void setGrnBill(Bill grnBill) {
        newPageToken();
        // this.grnBill = grnBill; // Field removed
        this.currentGrnBillPre = grnBill;
    }

    public SessionController getSessionController() {
        if (sessionController == null) {
            throw new IllegalStateException("SessionController is not properly injected");
        }
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public BillNumberGenerator getBillNumberBean() {
        return billNumberBean;
    }

    public void setBillNumberBean(BillNumberGenerator billNumberBean) {
        this.billNumberBean = billNumberBean;
    }

    private PharmaceuticalBillItemFacade getPharmaceuticalBillItemFacade() {
        return pharmaceuticalBillItemFacade;
    }

    public BillItemFacade getBillItemFacade() {
        return billItemFacade;
    }

    public void setBillItemFacade(BillItemFacade billItemFacade) {
        this.billItemFacade = billItemFacade;
    }

    public ItemFacade getItemFacade() {
        return itemFacade;
    }

    public void setItemFacade(ItemFacade itemFacade) {
        this.itemFacade = itemFacade;
    }

    public CategoryFacade getCategoryFacade() {
        return categoryFacade;
    }

    public void setCategoryFacade(CategoryFacade categoryFacade) {
        this.categoryFacade = categoryFacade;
    }

    public ItemBatchFacade getItemBatchFacade() {
        return itemBatchFacade;
    }

    public void setItemBatchFacade(ItemBatchFacade itemBatchFacade) {
        this.itemBatchFacade = itemBatchFacade;
    }

    public PharmacyBean getPharmacyBean() {
        return pharmacyBean;
    }

    public void setPharmacyBean(PharmacyBean pharmacyBean) {
        this.pharmacyBean = pharmacyBean;
    }

    public AmpFacade getAmpFacade() {
        return ampFacade;
    }

    public void setAmpFacade(AmpFacade ampFacade) {
        this.ampFacade = ampFacade;
    }

    public ItemsDistributorsFacade getItemsDistributorsFacade() {
        return itemsDistributorsFacade;
    }

    public void setItemsDistributorsFacade(ItemsDistributorsFacade itemsDistributorsFacade) {
        this.itemsDistributorsFacade = itemsDistributorsFacade;
    }

    public boolean isPrintPreview() {
        return printPreview;
    }

    public void setPrintPreview(boolean printPreview) {
        this.printPreview = printPreview;
    }

//    public List<BillItem> getBillItems() {
//        if (billItems == null) {
//            billItems = new ArrayList<>();
//        }
//        return billItems;
//    }
//
//    public void setBillItems(List<BillItem> billItems) {
//        this.billItems = billItems;
//    }
    public String getTxtSearch() {
        return txtSearch;
    }

    public void setTxtSearch(String txtSearch) {
        this.txtSearch = txtSearch;
    }

    public List<BillItem> getBillItems() {
        // Always return the bill's collection directly - single source of truth
        if (getCurrentGrnBillPre().getBillItems() == null) {
            getCurrentGrnBillPre().setBillItems(new ArrayList<>());
        }
        return getCurrentGrnBillPre().getBillItems();
    }

    public List<BillItem> getSelectedBillItems() {
        return selectedBillItems;
    }

    public void setSelectedBillItems(List<BillItem> selectedBillItems) {
        this.selectedBillItems = selectedBillItems;
    }

    public Item getFreeItemToAdd() {
        return freeItemToAdd;
    }

    public void setFreeItemToAdd(Item freeItemToAdd) {
        this.freeItemToAdd = freeItemToAdd;
    }

    public SearchKeyword getSearchKeyword() {
        if (searchKeyword == null) {
            searchKeyword = new SearchKeyword();
        }
        return searchKeyword;
    }

    public void setSearchKeyword(SearchKeyword searchKeyword) {
        this.searchKeyword = searchKeyword;
    }

    public BillFeePaymentFacade getBillFeePaymentFacade() {
        return billFeePaymentFacade;
    }

    public void setBillFeePaymentFacade(BillFeePaymentFacade billFeePaymentFacade) {
        this.billFeePaymentFacade = billFeePaymentFacade;
    }

    public BillFeeFacade getBillFeeFacade() {
        return billFeeFacade;
    }

    public void setBillFeeFacade(BillFeeFacade billFeeFacade) {
        this.billFeeFacade = billFeeFacade;
    }

    public PaymentFacade getPaymentFacade() {
        return paymentFacade;
    }

    public void setPaymentFacade(PaymentFacade paymentFacade) {
        this.paymentFacade = paymentFacade;
    }

    public double getInsTotal() {
        return insTotal;
    }

    public void setInsTotal(double insTotal) {
        this.insTotal = insTotal;
    }

    public double getDifference() {
        return difference;
    }

    public void setDifference(double difference) {
        this.difference = difference;
    }

    public Bill getCurrentGrnBillPre() {
        if (currentGrnBillPre == null) {
            currentGrnBillPre = new BilledBill();
            currentGrnBillPre.setBillType(BillType.PharmacyGrnBill);
            currentGrnBillPre.setBillTypeAtomic(BillTypeAtomic.PHARMACY_GRN_PRE);
            if (getApproveBill() != null) {
                currentGrnBillPre.setConsignment(getApproveBill().isConsignment());
            }
        }
        return currentGrnBillPre;
    }

    public void setCurrentGrnBillPre(Bill currentGrnBillPre) {
        newPageToken();
        this.currentGrnBillPre = currentGrnBillPre;
    }

    public Institution getFromInstitution() {
        return fromInstitution;
    }

    public void setFromInstitution(Institution fromInstitution) {
        this.fromInstitution = fromInstitution;
    }

    public Institution getReferenceInstitution() {
        return referenceInstitution;
    }

    public void setReferenceInstitution(Institution referenceInstitution) {
        this.referenceInstitution = referenceInstitution;
    }

    // Removed controller-level invoiceDate/invoiceNumber; use currentGrnBillPre's fields directly
    private void saveImportBill(Bill importGrn) {
        importGrn.setBillType(BillType.PharmacyGrnBillImport);
        importGrn.setBillTypeAtomic(BillTypeAtomic.PHARMACY_GRN_PRE);
        if (importGrn.getId() == null) {
            billFacade.create(importGrn);
        } else {
            billFacade.edit(importGrn);
        }
        for (BillItem bi : importGrn.getBillItems()) {
            if (bi.getId() == null) {
                billItemFacade.create(bi);
            } else {
                billItemFacade.edit(bi);
            }
        }
    }

    // synchronized: a double-click/double-submit on the "Receive" button (ajax="false",
    // no confirm() dialog) can race two calls through this session-scoped bean before
    // either finishes rebuilding currentGrnBillPre, interleaving generateBillComponent()'s
    // appends to getBillItems() across both calls and leaving some PO lines duplicated
    // in the in-memory draft while others are untouched (same bug class as
    // PurchaseOrderController.approve() / finalizeGrnWithSaveApprove() / issue #22194,
    // but this entry point was never covered).
    public synchronized String navigateToResiveCostingWithSaveApprove() {
        // Check for billId parameter (from DTO-based page)
        String billIdParam = JsfUtil.getRequestParameter("billId");
        if (billIdParam != null && !billIdParam.isEmpty()) {
            try {
                Long billId = Long.parseLong(billIdParam);
                Bill bill = getBillFacade().find(billId);
                if (bill != null) {
                    setApproveBill(bill);
                } else {
                    JsfUtil.addErrorMessage("Purchase Order not found");
                    return "";
                }
            } catch (NumberFormatException e) {
                JsfUtil.addErrorMessage("Invalid Bill ID");
                return "";
            }
        }

        // Guard against orphan PRE bills. The @Transient getListOfBill() is empty
        // whenever the session was cleared or the user navigated directly, so a
        // direct DB count is the only reliable check. (Issue #21579)
        if (getApproveBill() != null && getApproveBill().getId() != null) {
            Map<String, Object> params = new HashMap<>();
            params.put("po", getApproveBill());
            params.put("type", BillTypeAtomic.PHARMACY_GRN_PRE);
            long orphanCount = getBillFacade().findLongByJpql(
                    "SELECT COUNT(b) FROM Bill b WHERE b.referenceBill = :po "
                    + "AND b.billTypeAtomic = :type AND b.retired = false AND b.cancelled = false",
                    params, TemporalType.TIMESTAMP);
            if (orphanCount > 0) {
                JsfUtil.addErrorMessage("There is already an unapproved GRN for this purchase order. Please approve or cancel the existing GRN before creating a new one.");
                return "";
            }
        }

        clear();

        // Ensure current expense is cleared for fresh start
        setCurrentExpense(null);

        // Prepare bill and items without saving - like createGrn() but without persistence
        setFromInstitution(getApproveBill().getToInstitution());
        setReferenceInstitution(getSessionController().getLoggedUser().getInstitution());

        // Set the institution fields directly on the bill so they show up in the UI immediately
        getCurrentGrnBillPre().setFromInstitution(getFromInstitution());
        getCurrentGrnBillPre().setReferenceInstitution(getReferenceInstitution());

        generateBillComponent(); // This creates bill items but doesn't save

        getCurrentGrnBillPre().setPaymentMethod(getApproveBill().getPaymentMethod());
        getCurrentGrnBillPre().setCreditDuration(getApproveBill().getCreditDuration());

        // Copy discount and departmentType from the approved purchase order to GRN
        if (getApproveBill() != null) {
            getCurrentGrnBillPre().setDiscount(getApproveBill().getDiscount());
            getCurrentGrnBillPre().setDepartmentType(getApproveBill().getDepartmentType());
        }

        // Ensure calculations are done after setup
        if (getBillItems() != null && !getBillItems().isEmpty()) {
            // Ensure bill discount synchronization before distribution
            ensureBillDiscountSynchronization();
            calculateBillTotalsFromItems();
            distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
            recalculateProfitMarginsForAllItems();

            calDifference();
        }

        return "/pharmacy/pharmacy_grn_costing_with_save_approve?faces-redirect=true";
    }

    /**
     * Opens a saved GRN. It waits for a running action on the GRN that is open
     * now, and reads the GRN after that wait (#27626).
     *
     * @return the page, or null if the GRN cannot be opened; the open GRN then
     * stays as it is
     */
    public synchronized String openSavedGrn(Long billId) {
        // Read first: a Send back between the two reads makes a later save refused.
        Request sendBack = grnReviewService.findLatestSendBack(billId);
        Bill saved = billFacade.findWithoutCache(billId);
        String problem = GrnStateCheck.openProblem(saved);
        if (problem != null) {
            JsfUtil.addErrorMessage(problem);
            return null;
        }
        setCurrentGrnBillPre(saved);
        return navigateToEditGrnCosting(sendBack);
    }

    /**
     * For the Legacy View button of the native page. It also shows a GRN that is
     * approved.
     */
    public synchronized String openSavedGrnForView(Long billId) {
        Request sendBack = grnReviewService.findLatestSendBack(billId);
        Bill saved = billFacade.findWithoutCache(billId);
        if (saved == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return "";
        }
        setCurrentGrnBillPre(saved);
        return navigateToEditGrnCosting(sendBack);
    }

    /**
     * @param openedSendBack the newest Send back record, read before the bill
     * that the caller set was loaded, or null
     */
    private String navigateToEditGrnCosting(Request openedSendBack) {
        // Load the saved GRN for editing
        // Save the bill reference before clearing
        Bill savedBill = getCurrentGrnBillPre();
        clear();
        // Restore the bill reference after clearing
        setCurrentGrnBillPre(savedBill);
        sendBackRecord = openedSendBack;

        // Ensure current expense is cleared when loading existing bill
        setCurrentExpense(null);

        // Explicitly fetch bill items from database to avoid lazy loading issues
        if (getCurrentGrnBillPre().getId() != null) {
            // retired = false: removed lines must not come back (#23810).
            String jpql = "SELECT bi FROM BillItem bi WHERE bi.bill.id = :billId AND bi.retired = false ORDER BY bi.searialNo";
            Map<String, Object> params = new HashMap<>();
            params.put("billId", getCurrentGrnBillPre().getId());
            List<BillItem> loadedItems = getBillItemFacade().findByJpql(jpql, params);

            // Set the loaded items to the bill's collection directly
            getCurrentGrnBillPre().setBillItems(loadedItems);

            // Also load bill expenses to preserve them when editing (exclude retired ones)
            String expenseJpql = "SELECT be FROM BillItem be WHERE be.expenseBill.id = :billId AND be.retired = false ORDER BY be.searialNo";
            List<BillItem> loadedExpenses = getBillItemFacade().findByJpql(expenseJpql, params);
            getCurrentGrnBillPre().setBillExpenses(loadedExpenses);
        }

        // Invoice details already on currentGrnBillPre
        setFromInstitution(getCurrentGrnBillPre().getFromInstitution());

        // Recalculate totals when loading saved bill
        if (getBillItems() != null && !getBillItems().isEmpty()) {
            // Defensive: de-duplicate any repeated expense rows after loading
            if (GrnStateCheck.hasRepeatedExpense(getCurrentGrnBillPre().getBillExpenses())) {
                try {
                    writeGrn(this::deduplicateBillExpensesInMemory);
                } catch (GrnApprovalException ex) {
                    // This method ends with a redirect to the page.
                    FacesContext.getCurrentInstance().getExternalContext().getFlash().setKeepMessages(true);
                    JsfUtil.addErrorMessage(ex.getMessage());
                }
            }

            // Ensure each bill item's finance details are properly calculated
            for (BillItem bi : getBillItems()) {
                if (bi.getBillItemFinanceDetails() != null) {
                    recalculateFinancialsBeforeAddingBillItem(bi.getBillItemFinanceDetails());
                }
            }

            recalculateExpenseTotals();
            calculateBillTotalsFromItems();
            ensureBillDiscountSynchronization();
            distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
            calDifference();
        }

        return "/pharmacy/pharmacy_grn_costing_with_save_approve?faces-redirect=true";
    }

    /**
     * Remove duplicate expense entries from the in-memory list before persist.
     * Two expenses are considered duplicates if they share the same: - Item id
     * (or both null), - Net rate, - Considered-for-costing flag, - Description
     * (trimmed, case-insensitive), and - Quantity. Keeps the first occurrence
     * and retires subsequent ones if already persisted; otherwise removes from
     * the list.
     */
    private void deduplicateBillExpensesInMemory() {
        if (getCurrentGrnBillPre() == null) {
            return;
        }
        List<BillItem> expenses = getCurrentGrnBillPre().getBillExpenses();
        if (expenses == null || expenses.isEmpty()) {
            return;
        }

        Map<String, BillItem> seen = new HashMap<>();
        List<BillItem> toRemove = new ArrayList<>();

        for (BillItem e : expenses) {
            if (e == null || e.isRetired()) {
                continue;
            }
            Long itemId = e.getItem() != null ? e.getItem().getId() : null;
            String desc = e.getDescreption() != null ? e.getDescreption().trim().toLowerCase() : "";
            String key = (itemId == null ? "_null" : itemId.toString())
                    + "|" + String.format(java.util.Locale.ROOT, "%.6f", e.getNetRate())
                    + "|" + (e.isConsideredForCosting() ? "1" : "0")
                    + "|" + desc
                    + "|" + String.format(java.util.Locale.ROOT, "%.6f", e.getQty() == null ? 0.0 : e.getQty());

            if (!seen.containsKey(key)) {
                seen.put(key, e);
            } else {
                // duplicate
                if (e.getId() != null) {
                    // Persisted duplicate: retire it so it won't load next time
                    e.setRetired(true);
                    e.setBill(null);
                    e.setExpenseBill(null);
                    e.setRetiredAt(new Date());
                    e.setRetirer(getSessionController().getLoggedUser());
                    getBillItemFacade().edit(e);
                } else {
                    // Not persisted yet: just drop it from the list
                    toRemove.add(e);
                }
            }
        }

        if (!toRemove.isEmpty()) {
            expenses.removeAll(toRemove);
        }
    }

    // synchronized: the Save button (ajax="false", no confirm() dialog) has no
    // double-click guard - see navigateToResiveCostingWithSaveApprove() above for the
    // same bug class this closes.
    public synchronized void requestWithSaveApprove() {
        if (leftStalePage()) {
            return;
        }
        if (!isAuthorized("REQUEST_WITH_SAVE_APPROVE", "PharmacyGrnSave")) {
            return;
        }
        if (refuseIfGrnChanged()) {
            return;
        }
        syncLinesWithSubmittedRates();
        String purchaseAboveRetailMsg = purchaseAboveRetailMessage(getBillItems());
        if (!purchaseAboveRetailMsg.isEmpty()) {
            JsfUtil.addErrorMessage(purchaseAboveRetailMsg);
            return;
        }
        try {
            writeGrnOrLeave(this::doRequestWithSaveApprove);
            JsfUtil.addSuccessMessage("GRN Saved");
        } catch (GrnApprovalException ex) {
            JsfUtil.addErrorMessage(ex.getMessage());
        }
    }

    /**
     * Unguarded core of {@link #requestWithSaveApprove()}. Called directly
     * (bypassing the PharmacyGrnSave check) by
     * {@link #finalizeGrnWithSaveApprove()} and
     * {@link #approveGrnWithSaveApprove()}, which auto-save a not-yet-
     * persisted draft as part of a Finalize/Approve action that has already
     * been authorized under its own privilege.
     */
    /**
     * Saves lines added to an existing GRN before the bill is merged. A merge
     * would save a copy of a new line and leave this one without an id, so the
     * next merge orphans the copy and its delete fails (#25285).
     */
    private void persistNewBillItems() {
        for (BillItem i : getCurrentGrnBillPre().getBillItems()) {
            if (i.getId() == null) {
                i.setBill(getCurrentGrnBillPre());
                i.setCreatedAt(new Date());
                i.setCreater(getSessionController().getLoggedUser());
                getBillItemFacade().create(i);
            }
        }
    }

    /**
     * The only way this page merges its GRN. New lines and expenses are saved
     * first: a merge would save a copy and leave the page's row without an id.
     */
    private void saveNewRowsAndMerge() {
        persistNewBillItems();
        persistNewExpenses();
        grnReviewService.mergeGrn(getCurrentGrnBillPre());
    }

    /** A merge would save a copy and leave the page's row without an id. */
    private void persistNewExpenses() {
        for (BillItem expense : getCurrentGrnBillPre().getBillExpenses()) {
            if (expense != null && expense.getId() == null) {
                expense.setExpenseBill(getCurrentGrnBillPre());
                if (expense.getCreatedAt() == null) {
                    expense.setCreatedAt(new Date());
                }
                if (expense.getCreater() == null) {
                    expense.setCreater(getSessionController().getLoggedUser());
                }
                getBillItemFacade().create(expense);
            }
        }
    }

    private void doRequestWithSaveApprove() {
        // Simple save method for costing save/approve workflow
        // Allow saving with incomplete data - no validation required

        // Set basic bill information
        getCurrentGrnBillPre().setBillDate(new Date());
        getCurrentGrnBillPre().setBillTime(new Date());

        // Only set reference bill if not already set (for new GRNs, not edited ones)
        if (getCurrentGrnBillPre().getReferenceBill() == null) {
            getCurrentGrnBillPre().setReferenceBill(getApproveBill());
        }

        // Invoice details already on currentGrnBillPre via UI binding
        if (getCurrentGrnBillPre().getFromInstitution() == null) {
            getCurrentGrnBillPre().setFromInstitution(getFromInstitution());
        }
        if (getCurrentGrnBillPre().getReferenceInstitution() == null) {
            getCurrentGrnBillPre().setReferenceInstitution(getReferenceInstitution());
        }

        getCurrentGrnBillPre().setDepartment(getSessionController().getDepartment());
        getCurrentGrnBillPre().setInstitution(getSessionController().getInstitution());
        if (getCurrentGrnBillPre().getCreater() == null) {
            getCurrentGrnBillPre().setCreater(getSessionController().getLoggedUser());
        }
        if (getCurrentGrnBillPre().getCreatedAt() == null) {
            getCurrentGrnBillPre().setCreatedAt(Calendar.getInstance().getTime());
        }

        // Initialize bill items collection if null (getBillItems() handles this automatically)
        getBillItems(); // This will initialize if null

        // Defensive: de-duplicate any repeated expense rows before persisting
        // This prevents automatic duplication across save/edit cycles
        deduplicateBillExpensesInMemory();

        // Create the main bill, or save the lines and expenses that are new. The
        // one merge at the end writes the bill (#23810).
        if (getCurrentGrnBillPre().getId() == null) {
            getBillFacade().create(getCurrentGrnBillPre());
        } else {
            persistNewBillItems();
            persistNewExpenses();
        }

        // Save bill items - work directly with bill's collection
        for (BillItem i : getCurrentGrnBillPre().getBillItems()) {
            BillItemFinanceDetails f = i.getBillItemFinanceDetails();
            if (f == null || ((f.getQuantity() == null || f.getQuantity().compareTo(BigDecimal.ZERO) == 0)
                    && (f.getFreeQuantity() == null || f.getFreeQuantity().compareTo(BigDecimal.ZERO) == 0))) {
                continue;
            }

            i.setBill(getCurrentGrnBillPre());
            i.setCreatedAt(new Date());
            i.setCreater(getSessionController().getLoggedUser());

            // Create or update BillItem along with the BIFD and PBI through cascade all in the relationships
            if (i.getId() == null) {
                getBillItemFacade().create(i);
            } else {
                getBillItemFacade().edit(i);
            }

        }

        // Do not manually create/edit expense items here to avoid double-persisting.
        // They will be persisted via cascade when editing the bill at the end.
        // Ensure the relationship is set for all current expenses.
        if (getCurrentGrnBillPre().getBillExpenses() != null) {
            for (BillItem expense : getCurrentGrnBillPre().getBillExpenses()) {
                if (expense == null) {
                    continue;
                }
                expense.setExpenseBill(getCurrentGrnBillPre());
                if (expense.getCreatedAt() == null) {
                    expense.setCreatedAt(new Date());
                }
                if (expense.getCreater() == null) {
                    expense.setCreater(getSessionController().getLoggedUser());
                }
            }
        }

        // Ensure bill discount distribution before saving (even if 0 to clear previous distributions)
        ensureBillDiscountSynchronization();
        calculateBillTotalsFromItems();
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
        calDifference();

        saveNewRowsAndMerge();

    }

    // synchronized: the Finalize button on pharmacy_grn_costing_with_save_approve.xhtml
    // has only a confirm() dialog and a rendered="#{!completed}" button-hide that depends
    // on a full-page re-render to take effect - it does not stop a fast double-click before
    // the re-render lands. A double-click raced two calls through this session-scoped bean
    // before either had persisted the completed flag, duplicating the GRN save/finalize
    // (same bug class as PurchaseOrderController.approve() / TransferRequestController
    // .approveTransferRequestBill(), issue #22194).
    public synchronized void finalizeGrnWithSaveApprove() {
        if (leftStalePage()) {
            return;
        }
        if (!isAuthorized("FINALIZE_GRN_WITH_SAVE_APPROVE", "PharmacyGrnFinalize")) {
            return;
        }
        // Check if this GRN is already finalized to prevent a queued double-submit
        // (blocked on the synchronized lock above) from finalizing it a second time.
        if (getCurrentGrnBillPre().isCompleted()) {
            JsfUtil.addErrorMessage("This GRN is already finalized");
            return;
        }
        if (refuseIfGrnChanged()) {
            return;
        }
        // Apply same validations as authorize button
        if (getCurrentGrnBillPre().getInvoiceNumber() == null || getCurrentGrnBillPre().getInvoiceNumber().trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please fill invoice number");
            return;
        }

        // Validate required fields for finalization
        // Bring the lines up to date with the submitted values first, so the invoice
        // difference below is checked against the recalculated total.
        syncLinesWithSubmittedRates();
        if (Math.abs(difference) > 1) {
            JsfUtil.addErrorMessage("The invoice does not match..! Check again");
            return;
        }

        if (getCurrentGrnBillPre().getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Please select a payment method");
            return;
        }

        // Validate department type consistency across all bill items
        if (!getBillItems().isEmpty()) {
            DepartmentType billDeptType = getCurrentGrnBillPre().getDepartmentType();
            if (billDeptType == null && getBillItems().get(0).getItem() != null) {
                billDeptType = getBillItems().get(0).getItem().getDepartmentType();
                getCurrentGrnBillPre().setDepartmentType(billDeptType);
            }
            for (BillItem bi : getBillItems()) {
                if (bi.getItem() != null && bi.getItem().getDepartmentType() != null) {
                    if (!bi.getItem().getDepartmentType().equals(billDeptType)) {
                        JsfUtil.addErrorMessage("Items belong to more than one department type. GRN cannot be finalized.");
                        return;
                    }
                }
            }
        }

        // Validate batch details and sale prices for finalization
        String msg = errorCheck(getCurrentGrnBillPre(), getBillItems());
        if (!msg.isEmpty()) {
            JsfUtil.addErrorMessage(msg);
            return;
        }

        // Save and mark as finalized in one transaction.
        try {
            writeGrnOrLeave(() -> {
                // Set first, so that the one bill write of the save includes it.
                getCurrentGrnBillPre().setCompleted(true);
                getCurrentGrnBillPre().setCompletedBy(getSessionController().getLoggedUser());
                getCurrentGrnBillPre().setCompletedAt(new Date());
                doRequestWithSaveApprove();
            });
        } catch (GrnApprovalException ex) {
            JsfUtil.addErrorMessage(ex.getMessage());
            return;
        }

        printPreview = true;

        JsfUtil.addSuccessMessage("GRN Finalized");
        warnFreeOnlyLinesWithoutPurchaseRate();
    }

    /**
     * Reminds the user about free-only lines with no purchase rate. Their free
     * value is zero. This is a prompt only: a rate cannot be enforced (#24932).
     */
    private void warnFreeOnlyLinesWithoutPurchaseRate() {
        List<String> itemNames = new ArrayList<>();
        for (BillItem bi : getBillItems()) {
            BillItemFinanceDetails f = bi.getBillItemFinanceDetails();
            if (f != null && bi.getItem() != null
                    && !BigDecimalUtil.isPositive(f.getQuantity())
                    && BigDecimalUtil.isPositive(f.getFreeQuantity())
                    && !BigDecimalUtil.isPositive(f.getLineGrossRate())) {
                itemNames.add(bi.getItem().getName());
            }
        }
        if (!itemNames.isEmpty()) {
            JsfUtil.addWarningMessage("No purchase rate on free-only items: " + String.join(", ", itemNames)
                    + ". Their free value will be zero. Enter a purchase rate if you know it.");
        }
    }

    public String errorCheck(Bill b, List<BillItem> billItems) {
        String msg = "";

        if (b.getInvoiceNumber() == null || b.getInvoiceNumber().trim().isEmpty()) {
            msg = "Please Fill invoice number";
        }

        if (b.getPaymentMethod() != null && b.getPaymentMethod() == PaymentMethod.Cheque) {
            if (b.getBank() == null || b.getBank().getId() == null || b.getChequeRefNo() == null) {
                msg = "Please select Cheque Number and Bank";
            }
        }

        if (b.getPaymentMethod() != null && b.getPaymentMethod() == PaymentMethod.Slip) {
            if (b.getBank() == null || b.getBank().getId() == null || b.getComments() == null) {
                msg = "Please Fill Memo and Bank";
            }
        }

        if (billItems.isEmpty()) {
            msg = "There is no Item to receive";
        }

        if (checkItemBatch(billItems)) {
            msg = "Please Fill Batch detail and Sale Price to All Item";
        }

        String purchaseAboveRetailMsg = purchaseAboveRetailMessage(billItems);
        if (!purchaseAboveRetailMsg.isEmpty()) {
            msg = purchaseAboveRetailMsg;
        }

        if (b.getReferenceInstitution() == null) {
            msg = "Please Fill Reference Institution";
        }

        // Validate that GRN quantities do not exceed ordered quantities
        if (!billItems.isEmpty() && !GrnStateCheck.hasReceivedQuantity(billItems)) {
            msg = "Enter a quantity or a free quantity for at least one item";
        }

        String quantityValidationMsg = validateGrnQuantities(billItems);
        if (!quantityValidationMsg.isEmpty()) {
            msg = quantityValidationMsg;
        }

        // Discount Rate is a per-unit discount amount, not a percentage. Nothing
        // upstream clamps it against the Purchase Rate, so a discount larger than
        // the purchase rate silently drives the line's net rate (and therefore the
        // whole GRN) negative - i.e. the pharmacy would be "receiving" stock at a
        // negative cost. Block finalization instead of persisting that nonsensical
        // value (found during legacy-vs-DTO GRN QA, issue #22595).
        String discountValidationMsg = validateLineDiscountRates(billItems);
        if (!discountValidationMsg.isEmpty()) {
            msg = discountValidationMsg;
        }

        return msg;
    }

    private String validateLineDiscountRates(List<BillItem> billItems) {
        for (BillItem bi : billItems) {
            BillItemFinanceDetails f = bi.getBillItemFinanceDetails();
            if (f == null) {
                continue;
            }
            // Compare the raw discount/gross rates directly rather than the derived
            // lineNetRate, which recalculateFinancialsBeforeAddingBillItem() rounds to
            // 4 decimal places - a discount only fractionally above the gross rate
            // could otherwise round down to 0.0000 and slip past a >= 0 check.
            BigDecimal grossRate = f.getLineGrossRate();
            BigDecimal discountRate = f.getLineDiscountRate();
            if (grossRate == null || discountRate == null) {
                continue;
            }
            if (discountRate.compareTo(grossRate) > 0) {
                String itemName = bi.getItem() != null ? bi.getItem().getName() : "Unknown Item";
                return "Item " + itemName + ": Discount Rate cannot exceed Purchase Rate (results in a negative net rate)";
            }
        }
        return "";
    }

    private String validateGrnQuantities(List<BillItem> billItems) {
        if (getApproveBill() == null) {
            return "";
        }

        boolean enableFreeQtyValidation = configOptionApplicationController.getBooleanValueByKey("Enable Free Quantity Validation in GRN", false);

        // Root cause of the recurring "GRN amount exceeds PO amount" defect
        // (RH General Stores, PO/RH/GSK/26/01621 vs GRN/RH/GSK/26/01634): this
        // used to check each GRN line individually against the PO's ordered
        // qty, so two lines referencing the same PO item (e.g. one added via
        // the "Duplicate" button) could each pass on their own even though
        // their combined total exceeded the PO. Group by the referenced PO
        // line first and validate the combined total for that PO item.
        java.util.Map<BillItem, java.util.List<BillItem>> linesByPoItem = new java.util.LinkedHashMap<>();
        for (BillItem grnItem : billItems) {
            if (grnItem.getReferanceBillItem() == null || grnItem.getPharmaceuticalBillItem() == null) {
                continue;
            }
            linesByPoItem.computeIfAbsent(grnItem.getReferanceBillItem(), k -> new java.util.ArrayList<>()).add(grnItem);
        }

        for (java.util.Map.Entry<BillItem, java.util.List<BillItem>> entry : linesByPoItem.entrySet()) {
            BillItem purchaseOrderItem = entry.getKey();
            List<BillItem> grnLinesForThisPoItem = entry.getValue();

            PharmaceuticalBillItem poItem = purchaseOrderItem.getPharmaceuticalBillItem();
            if (poItem == null) {
                continue;
            }

            double orderedQty = poItem.getQty();
            double orderedFreeQty = poItem.getFreeQty();

            double currentGrnQty = 0.0;
            double currentGrnFreeQty = 0.0;
            String itemName = grnLinesForThisPoItem.get(0).getItem().getName();
            String negativeLineWarning = null;
            for (BillItem grnItem : grnLinesForThisPoItem) {
                double lineQty = grnItem.getPharmaceuticalBillItem().getQty();
                double lineFreeQty = grnItem.getPharmaceuticalBillItem().getFreeQty();
                // A negative line quantity could otherwise offset a positive
                // over-limit line in the sum below (e.g. +20 and -10 summing to
                // 10 for a 10-unit PO), passing this check while GRN approval
                // still credits Math.abs() of each line to stock independently
                // (CodeRabbit #24005). Flag the specific offending line/value
                // rather than a blanket rejection, then keep summing the rest
                // of the (valid, positive) lines so the real over/under total
                // for this PO item is still visible in the error message.
                if (lineQty < 0 || lineFreeQty < 0) {
                    negativeLineWarning = "Item " + grnItem.getItem().getName()
                            + ": a line has a negative Receiving Qty (" + lineQty
                            + ") or Free Qty (" + lineFreeQty + "). Remove or correct that line - "
                            + "GRN receiving quantities cannot be negative; use a Return if stock needs to go back.";
                    continue;
                }
                currentGrnQty += lineQty;
                currentGrnFreeQty += lineFreeQty;
            }
            if (negativeLineWarning != null) {
                return negativeLineWarning;
            }

            double previouslyReceivedQty = calculateRemainigQtyFromOrder(poItem);
            double previouslyReceivedFreeQty = calculateRemainingFreeQtyFromOrder(poItem);
            // Remaining is floored at 0 (#25284): once an earlier GRN has
            // over-received, a line clamped to 0 is valid and must pass, while
            // any positive quantity is still refused.
            double remainingQty = Math.max(0.0, orderedQty - previouslyReceivedQty);
            double remainingFreeQty = Math.max(0.0, orderedFreeQty - previouslyReceivedFreeQty);

            if (currentGrnQty > remainingQty) {
                return "Item " + itemName + " cannot receive " + currentGrnQty
                        + " as it exceeds ordered quantity. Ordered: " + orderedQty + ", Already received: " + previouslyReceivedQty
                        + ", Remaining: " + remainingQty;
            }

            if (enableFreeQtyValidation && currentGrnFreeQty > remainingFreeQty) {
                return "Item " + itemName + " cannot receive " + currentGrnFreeQty
                        + " free quantity as it exceeds ordered free quantity. Ordered free: " + orderedFreeQty
                        + ", Already received free: " + previouslyReceivedFreeQty
                        + ", Remaining free: " + remainingFreeQty;
            }
        }

        return "";
    }

    /**
     * Brings every line up to date with the values submitted by the page (a Save, Finalize or
     * Approve post can arrive before the Retail box blur ajax has run), the same steps the
     * retail and purchase rate listeners run. Called before the rate check at those actions.
     */
    private void syncLinesWithSubmittedRates() {
        boolean any = false;
        for (BillItem bi : getBillItems()) {
            if (bi == null || bi.isRetired() || bi.getBillItemFinanceDetails() == null) {
                continue;
            }
            recalculateFinancialsBeforeAddingBillItem(bi.getBillItemFinanceDetails());
            any = true;
        }
        if (!any) {
            return;
        }
        ensureBillDiscountSynchronization();
        calculateBillTotalsFromItems();
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());
        recalculateProfitMarginsForAllItems();
        calDifference();
    }

    /**
     * Message for the first received line whose net purchase rate per unit is higher than its
     * retail rate per unit, or an empty string when every line is fine. This is a hard block at
     * save, finalize and approve; it does not read the Direct Purchase option "Allow Retail Rate
     * Below Purchase Rate in Pharmacy Purchasing".
     */
    private String purchaseAboveRetailMessage(List<BillItem> list) {
        if (list == null) {
            return "";
        }
        for (BillItem i : list) {
            if (i == null || i.isRetired()) {
                continue;
            }
            PharmaceuticalBillItem ph = i.getPharmaceuticalBillItem();
            if (ph == null) {
                continue;
            }
            if (ph.getQty() != 0.0 && ph.getPurchaseRate() > ph.getRetailRate()) {
                String name = i.getItem() == null ? "an item" : i.getItem().getName();
                return "Purchase rate is higher than the retail rate for " + name + ".";
            }
        }
        return "";
    }

    public boolean checkItemBatch(List<BillItem> list) {

        for (BillItem i : list) {
            PharmaceuticalBillItem ph = i.getPharmaceuticalBillItem();
            if (ph == null) {
                continue;
            }
            if (ph.getQty() != 0.0 || ph.getFreeQty() != 0.0) {
                if (ph.getDoe() == null || ph.getStringValue() == null || ph.getStringValue().trim().isEmpty()) {
                    return true;
                }
            }

        }
        return false;
    }

    // synchronized: the Approve button on pharmacy_grn_costing_with_save_approve.xhtml
    // has only a confirm() dialog, no double-click guard. A double-click raced two calls
    // through this session-scoped bean before either had persisted billTypeAtomic as
    // PHARMACY_GRN, duplicating the GRN item batch/stock creation (same bug class as
    // PurchaseOrderController.approve() / TransferRequestController
    // .approveTransferRequestBill(), issue #22194).
    public synchronized void approveGrnWithSaveApprove() {
        if (leftStalePage()) {
            return;
        }
        if (!isAuthorized("APPROVE_GRN_WITH_SAVE_APPROVE", "PharmacyGrnApprove")) {
            return;
        }
        // Check if this GRN is already approved to prevent a queued double-submit
        // (blocked on the synchronized lock above) from approving it a second time.
        if (getCurrentGrnBillPre().getBillTypeAtomic() == BillTypeAtomic.PHARMACY_GRN) {
            JsfUtil.addErrorMessage("This GRN is already approved");
            return;
        }
        // Refuses a GRN that was rejected, sent back or approved since it was
        // opened (#23810).
        if (refuseIfGrnChanged()) {
            return;
        }
        if (!getCurrentGrnBillPre().isCompleted()) {
            JsfUtil.addErrorMessage("Finalize the GRN before you approve it");
            return;
        }
        // Always use bill's invoice number, ignore controller reference
        if (getCurrentGrnBillPre().getInvoiceNumber() == null || getCurrentGrnBillPre().getInvoiceNumber().trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please fill invoice number");
            return;
        }

        // Validate required fields for finalization
        // Bring the lines up to date with the submitted values first, so the invoice
        // difference below is checked against the recalculated total.
        syncLinesWithSubmittedRates();
        if (Math.abs(difference) > 1) {
            JsfUtil.addErrorMessage("The invoice does not match..! Check again");
            return;
        }

        if (getCurrentGrnBillPre().getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Please select a payment method");
            return;
        }

        // Validate batch details and sale prices for finalization
        String msg = errorCheck(getCurrentGrnBillPre(), getBillItems());
        if (!msg.isEmpty()) {
            JsfUtil.addErrorMessage(msg);
            return;
        }

        // The approval below is not one transaction, so claim the bill before the
        // first write. Reject, Send back and a second approval are then refused.
        Long billId = getCurrentGrnBillPre().getId();
        try {
            grnReviewService.claimForApproval(billId, getCurrentGrnBillPre().getCompletedAt(), openedSendBackId());
        } catch (GrnApprovalException ex) {
            JsfUtil.addErrorMessage(ex.getMessage());
            return;
        }
        getCurrentGrnBillPre().setChecked(true);
        GrnApprovalProgress progress = new GrnApprovalProgress();
        boolean approved = false;
        try {
            approveClaimedGrn(progress);
            approved = true;
        } catch (RuntimeException ex) {
            if (progress.mayReleaseClaim()) {
                throw ex;
            }
            // Stock may be partly added. The claim stays, so that Approve, Reject
            // and Send back are all refused.
            LOGGER.log(Level.SEVERE, "GRN approval stopped part way. Bill id " + billId
                    + ", lines done " + progress.getLinesDone(), ex);
            Bill saved = billFacade.findWithoutCache(billId);
            if (saved != null) {
                // The session copy may already say PHARMACY_GRN.
                getCurrentGrnBillPre().setBillTypeAtomic(saved.getBillTypeAtomic());
            }
            JsfUtil.addErrorMessage("The approval stopped part way. Do not make a new GRN for this purchase order. Contact support.");
        } finally {
            if (!approved && progress.mayReleaseClaim()) {
                getCurrentGrnBillPre().setChecked(false);
                grnReviewService.releaseApprovalClaim(billId);
            }
        }
    }

    private void approveClaimedGrn(GrnApprovalProgress progress) {
        // Ensure bill discount distribution and calculate totals BEFORE processing items
        // This ensures totalCostRate includes bill-level expenses when ItemBatch is created
        ensureBillDiscountSynchronization();
        calculateBillTotalsFromItems();
        distributeProportionalBillValuesToItems(getBillItems(), getGrnBill());

        // Generate the bill number BEFORE the stock-mutating item loop below. This method
        // has no surrounding transaction of its own (GrnCostingController is a plain CDI
        // bean, not an EJB), so each Facade edit/create call below commits independently.
        // Bill number generation depends on config lookups and can fail for reasons
        // unrelated to the GRN itself (e.g. a missing DB column from an out-of-sync
        // schema, as happened live during QA - issue #22595). If that failure happened
        // AFTER the stock/batch loop had already run, the stock addition would remain
        // committed even though the GRN never became PHARMACY_GRN, and a retry would
        // silently double the stock. Doing this first keeps the risky, config-driven
        // work outside the item loop's blast radius.
        // Check if bill number suffix is configured, if not set default "GRN" for Pharmacy GRN
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + BillTypeAtomic.PHARMACY_GRN, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            // Set default suffix for Pharmacy GRN if not configured
            configOptionApplicationController.setLongTextValueByKey("Bill Number Suffix for " + BillTypeAtomic.PHARMACY_GRN, "GRN");
        }

        boolean billNumberGenerationStrategyForDepartmentIdIsPrefixInsDeptYearCount = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy GRN - Prefix + Institution Code + Department Code + Year + Yearly Number and Yearly Number", false);
        boolean billNumberGenerationStrategyForDepartmentIdIsPrefixInsYearCount = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy GRN - Prefix + Institution Code + Year + Yearly Number and Yearly Number", false);
        boolean billNumberGenerationStrategyForInstitutionIdIsPrefixInsYearCount = configOptionApplicationController.getBooleanValueByKey("Institution Number Generation Strategy for Pharmacy GRN - Prefix + Institution Code + Year + Yearly Number and Yearly Number", false);

        // Handle Department ID generation
        String deptId;
        if (billNumberGenerationStrategyForDepartmentIdIsPrefixInsDeptYearCount) {
            deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixInsDeptYearCount(
                    sessionController.getDepartment(),
                    BillTypeAtomic.PHARMACY_GRN
            );
        } else if (billNumberGenerationStrategyForDepartmentIdIsPrefixInsYearCount) {
            deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(
                    sessionController.getDepartment(),
                    BillTypeAtomic.PHARMACY_GRN
            );
        } else {
            // Default behavior - use the original method
            deptId = getBillNumberBean().departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.PHARMACY_GRN);
        }

        // Handle Institution ID generation separately
        String insId;
        if (billNumberGenerationStrategyForInstitutionIdIsPrefixInsYearCount) {
            insId = (billNumberGenerationStrategyForDepartmentIdIsPrefixInsYearCount) ? deptId : getBillNumberBean().institutionBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(
                    sessionController.getDepartment(),
                    BillTypeAtomic.PHARMACY_GRN
            );
        } else {
            // Default behavior - use the department ID for institution ID or original method
            if (billNumberGenerationStrategyForDepartmentIdIsPrefixInsDeptYearCount || billNumberGenerationStrategyForDepartmentIdIsPrefixInsYearCount) {
                insId = deptId;
            } else {
                insId = getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), BillType.PharmacyGrnBill, BillClassType.BilledBill, BillNumberSuffix.GRN);
            }
        }

        getCurrentGrnBillPre().setDeptId(deptId);
        getCurrentGrnBillPre().setInsId(insId);

        // Process bill items for finalization with full stock management
        for (BillItem grnBillItem : getBillItems()) {
            BillItemFinanceDetails f = grnBillItem.getBillItemFinanceDetails();
            if (grnBillItem.isRetired() || f == null || ((f.getQuantity() == null || f.getQuantity().compareTo(BigDecimal.ZERO) == 0)
                    && (f.getFreeQuantity() == null || f.getFreeQuantity().compareTo(BigDecimal.ZERO) == 0))) {
                continue;
            }

            // Apply standardized finance details conversion
            // Items already have correct totalCostRate from distribution above
            // Use preserveDistributedCosts=true to keep costRate/valueAtCostRate that include bill-level costs
            applyFinanceDetailsToPharmaceutical(grnBillItem, true);

            // From here on a failure can leave stock partly added (#23810).
            progress.stockWriteStarting();

            // Create/update item batch for stock management with costing respect
            ItemBatch itemBatch;
            if (configOptionApplicationController.getBooleanValueByKey("Manage Costing", true)) {
                itemBatch = saveItemBatchWithCosting(grnBillItem);
            } else {
                itemBatch = saveItemBatch(grnBillItem);
            }
            grnBillItem.getPharmaceuticalBillItem().setItemBatch(itemBatch);

            // Create stock record
            double addingQty = grnBillItem.getPharmaceuticalBillItem().getQty() + grnBillItem.getPharmaceuticalBillItem().getFreeQty();
            Stock stock = getPharmacyBean().addToStock(
                    grnBillItem.getPharmaceuticalBillItem(),
                    Math.abs(addingQty),
                    getSessionController().getDepartment());

            grnBillItem.getPharmaceuticalBillItem().setStock(stock);
            editBillItem(grnBillItem.getPharmaceuticalBillItem(), getSessionController().getLoggedUser());

            BillItem poBillItem = grnBillItem.getReferanceBillItem();
            if (poBillItem != null) {
                if (poBillItem.getId() != null) {
                    poBillItem = billItemFacade.findWithoutCache(poBillItem.getId());
                    if (poBillItem != null) {
                        PharmaceuticalBillItem poPbi = poBillItem.getPharmaceuticalBillItem();
                        if (poPbi != null) {
                            //getRemainingQty() is double, can NOT be null
                            //At this point grnBillItem.getPharmaceuticalBillItem() is NOT null as it is used above. its getQty is double, so can not be null
                            double currentRemaining = Math.max(0.0, poPbi.getRemainingQty());
                            double currentRemainingFree = Math.max(0.0, poPbi.getRemainingFreeQty());
                            poPbi.setRemainingQty(Math.max(0.0, currentRemaining - Math.abs(grnBillItem.getPharmaceuticalBillItem().getQty())));
                            poPbi.setRemainingFreeQty(Math.max(0.0, currentRemainingFree - Math.abs(grnBillItem.getPharmaceuticalBillItem().getFreeQty())));
                            poPbi.setCompletedQty(Math.abs(poPbi.getCompletedQty()) + Math.abs(grnBillItem.getPharmaceuticalBillItem().getQty()));
                            poPbi.setCompletedFreeQty(Math.abs(poPbi.getCompletedFreeQty()) + Math.abs(grnBillItem.getPharmaceuticalBillItem().getFreeQty()));
                            billItemFacade.editAndCommit(poBillItem);
                        }
                    }
                }
            }
            progress.lineDone();

        }

        // Set finalization timestamps and user
        getCurrentGrnBillPre().setEditedAt(new Date());
        getCurrentGrnBillPre().setEditor(sessionController.getLoggedUser());
        getCurrentGrnBillPre().setChecked(true);
        getCurrentGrnBillPre().setCheckeAt(new Date());
        getCurrentGrnBillPre().setCheckedBy(sessionController.getLoggedUser());
        getCurrentGrnBillPre().setApproveUser(sessionController.getLoggedUser());
        getCurrentGrnBillPre().setApproveAt(new Date());
        // Change bill type from PRE to final GRN
        getCurrentGrnBillPre().setBillTypeAtomic(BillTypeAtomic.PHARMACY_GRN);

        // Note: Bill discount distribution and totals already calculated before item loop above
        // Recompute totals/margins before first render
        calDifference();
        calculateRetailSaleValueAndFreeValueAtPurchaseRate(getCurrentGrnBillPre());

        // Update financial balances
        updateBalanceForGrn(getCurrentGrnBillPre());

        saveNewRowsAndMerge();

        // Create payment record
        boolean generatePayments = configOptionApplicationController.getBooleanValueByKey(
            "Generate Payments for GRN, GRN Returns, Direct Purchase, and Direct Purchase Returns", false);
        Payment p = null;
        if (generatePayments) {
            p = createPayment(getCurrentGrnBillPre(), getCurrentGrnBillPre().getPaymentMethod());
        }

        // Check if Purchase Order is fully received and update fullyIssued status
        if (getApproveBill() != null && !getApproveBill().isFullyIssued()) {
            if (isPurchaseOrderFullyReceived(getApproveBill())) {
                getApproveBill().setFullyIssued(true);
                getApproveBill().setFullyIssuedAt(new Date());
                getApproveBill().setFullyIssuedBy(getSessionController().getLoggedUser());
                getBillFacade().edit(getApproveBill());
            }
        }

        // Negate gross total and net total for approved GRN - take absolute value and negate
        getCurrentGrnBillPre().setTotal(-Math.abs(getCurrentGrnBillPre().getTotal()));
        getCurrentGrnBillPre().setNetTotal(-Math.abs(getCurrentGrnBillPre().getNetTotal()));
        saveNewRowsAndMerge();

        // Retire any surviving orphan PREs for the same PO that were left behind
        // by previous interrupted sessions. The current bill is already PHARMACY_GRN
        // so the type filter excludes it, but the id guard adds extra safety. (#21579)
        if (getCurrentGrnBillPre().getReferenceBill() != null
                && getCurrentGrnBillPre().getId() != null) {
            Map<String, Object> orphanParams = new HashMap<>();
            orphanParams.put("po", getCurrentGrnBillPre().getReferenceBill());
            orphanParams.put("type", BillTypeAtomic.PHARMACY_GRN_PRE);
            orphanParams.put("currentId", getCurrentGrnBillPre().getId());
            List<Bill> orphanPres = getBillFacade().findByJpql(
                    "SELECT b FROM Bill b WHERE b.referenceBill = :po "
                    + "AND b.billTypeAtomic = :type AND b.retired = false "
                    + "AND b.id != :currentId",
                    orphanParams, TemporalType.TIMESTAMP);
            for (Bill orphan : orphanPres) {
                orphan.setRetired(true);
                orphan.setRetiredAt(new Date());
                getBillFacade().edit(orphan);
            }
        }

        JsfUtil.addSuccessMessage("GRN Finalized");
        printPreview = true;
    }

    /**
     * Distribute bill-level values (discounts, expenses, taxes) proportionally
     * to items.
     *
     * @param billItems
     * @param bill
     */
    public void distributeProportionalBillValuesToItems(List<BillItem> billItems, Bill bill) {
        if (bill == null) {
            return;
        }

        if (bill.getBillFinanceDetails() == null) {
            bill.setBillFinanceDetails(new BillFinanceDetails(bill));
        }

        // Reset and recalculate expense totals from actual bill expense items
        double expenseTotal = 0.0;
        double expensesTotalConsideredForCosting = 0.0;
        double expensesTotalNotConsideredForCosting = 0.0;

        if (bill.getBillExpenses() != null && !bill.getBillExpenses().isEmpty()) {
            for (com.divudi.core.entity.BillItem expense : bill.getBillExpenses()) {
                // Skip retired expenses for consistency with other methods
                if (expense.isRetired()) {
                    continue;
                }

                double expenseValue = expense.getNetValue();
                boolean isConsidered = expense.isConsideredForCosting();

                expenseTotal += expenseValue;
                if (isConsidered) {
                    expensesTotalConsideredForCosting += expenseValue;
                } else {
                    expensesTotalNotConsideredForCosting += expenseValue;
                }
            }
        }

        // Set the recalculated expense totals
        bill.setExpenseTotal(expenseTotal);
        bill.setExpensesTotalConsideredForCosting(expensesTotalConsideredForCosting);
        bill.setExpensesTotalNotConsideredForCosting(expensesTotalNotConsideredForCosting);

        bill.getBillFinanceDetails().setBillDiscount(BigDecimal.valueOf(bill.getDiscount()));
        bill.getBillFinanceDetails().setBillTaxValue(BigDecimal.valueOf(bill.getTax()));
        bill.getBillFinanceDetails().setBillExpense(BigDecimal.valueOf(expensesTotalConsideredForCosting));

        if (billItems == null || billItems.isEmpty()) {
            return;
        }

        // Note: Reset logic moved to calculateBillTotalsFromItemsForPurchases() method
        BigDecimal totalBasis = BigDecimal.ZERO;
        Map<BillItem, BigDecimal> itemBases = new HashMap<>();
        for (BillItem bi : billItems) {
            BillItemFinanceDetails f = bi.getBillItemFinanceDetails();
            if (f == null) {
                continue;
            }
            BigDecimal qty = BigDecimalUtil.valueOrZero(f.getQuantity());
            BigDecimal freeQty = BigDecimalUtil.valueOrZero(f.getFreeQuantity());
            BigDecimal lineNetTotal = BigDecimalUtil.valueOrZero(f.getLineNetTotal());
            // Use line net total (after discounts) for proportional distribution basis
            BigDecimal basis = lineNetTotal;

            itemBases.put(bi, basis);
            totalBasis = totalBasis.add(basis);
        }

        if (BigDecimalUtil.isNullOrZero(totalBasis)) {
            // Nothing to distribute on a bill of free-only lines. Clear any cost left from
            // when a line still had a paid quantity, or it would reach the batch (#24932).
            for (BillItem bi : billItems) {
                if (bi.getBillItemFinanceDetails() != null) {
                    bi.getBillItemFinanceDetails().setTotalCostRate(BigDecimal.ZERO);
                }
            }
            return;
        }

        BigDecimal billDiscountTotal = BigDecimalUtil.valueOrZero(bill.getBillFinanceDetails().getBillDiscount());
        BigDecimal billExpenseTotal = BigDecimalUtil.valueOrZero(bill.getBillFinanceDetails().getBillExpense());
        BigDecimal billTaxTotal = BigDecimalUtil.valueOrZero(bill.getBillFinanceDetails().getBillTaxValue());

        for (BillItem bi : billItems) {
            BillItemFinanceDetails f = bi.getBillItemFinanceDetails();
            if (f == null) {
                continue;
            }
            BigDecimal basis = itemBases.get(bi);
            BigDecimal ratio = basis.divide(totalBasis, 12, RoundingMode.HALF_UP);

            BigDecimal lineDiscount = BigDecimalUtil.valueOrZero(f.getLineDiscount());
            BigDecimal lineExpense = BigDecimalUtil.valueOrZero(f.getLineExpense());
            BigDecimal lineTax = BigDecimalUtil.valueOrZero(f.getLineTax());
            BigDecimal lineNetTotal = BigDecimalUtil.valueOrZero(f.getLineNetTotal());
            BigDecimal lineGrossTotal = BigDecimalUtil.valueOrZero(f.getLineGrossTotal());
            BigDecimal lineGrossRate = BigDecimalUtil.valueOrZero(f.getLineGrossRate());

            BigDecimal billDiscount = billDiscountTotal.multiply(ratio).setScale(2, RoundingMode.HALF_UP);
            BigDecimal billExpense = billExpenseTotal.multiply(ratio).setScale(2, RoundingMode.HALF_UP);
            BigDecimal billTax = billTaxTotal.multiply(ratio).setScale(2, RoundingMode.HALF_UP);

            f.setBillDiscount(billDiscount);
            f.setBillExpense(billExpense);
            f.setBillTax(billTax);

            BigDecimal totalDiscount = lineDiscount.add(billDiscount);
            BigDecimal totalExpense = lineExpense.add(billExpense);
            BigDecimal totalTax = lineTax.add(billTax);

            f.setTotalDiscount(totalDiscount);
            f.setTotalExpense(totalExpense);
            f.setTotalTax(totalTax);

            BigDecimal quantity = Optional.ofNullable(f.getQuantity()).orElse(BigDecimal.ZERO);
            BigDecimal freeQty = Optional.ofNullable(f.getFreeQuantity()).orElse(BigDecimal.ZERO);
            BigDecimal totalQty = quantity.add(freeQty);
            f.setTotalQuantity(totalQty);

            BigDecimal billDiscountRate = quantity.compareTo(BigDecimal.ZERO) > 0
                    ? billDiscount.divide(quantity, 4, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            f.setBillDiscountRate(billDiscountRate);

            BigDecimal totalDiscountRate = quantity.compareTo(BigDecimal.ZERO) > 0
                    ? totalDiscount.divide(quantity, 4, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            f.setTotalDiscountRate(totalDiscountRate);

            BigDecimal netTotal = lineGrossTotal.subtract(totalDiscount).add(totalTax).add(totalExpense);
            f.setNetTotal(netTotal);
            f.setTotalCost(netTotal);

            BigDecimal billCost = netTotal.subtract(lineNetTotal);
            f.setBillCost(billCost);

            BigDecimal qtyUnits = Optional.ofNullable(f.getTotalQuantityByUnits())
                    .orElse(totalQty);

            BigDecimal lineCostRate = qtyUnits.compareTo(BigDecimal.ZERO) > 0
                    ? lineNetTotal.divide(qtyUnits, 6, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            BigDecimal billCostRate = qtyUnits.compareTo(BigDecimal.ZERO) > 0
                    ? billCost.divide(qtyUnits, 6, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            BigDecimal totalCostRate = qtyUnits.compareTo(BigDecimal.ZERO) > 0
                    ? netTotal.divide(qtyUnits, 6, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            f.setLineCostRate(lineCostRate.setScale(4, RoundingMode.HALF_UP));
            f.setBillCostRate(billCostRate.setScale(4, RoundingMode.HALF_UP));
            f.setTotalCostRate(totalCostRate.setScale(4, RoundingMode.HALF_UP));

            // Update costRate (per pack for AMPP, per unit for AMP)
            BigDecimal unitsPerPack = BigDecimalUtil.valueOrZero(f.getUnitsPerPack());
            if (unitsPerPack.compareTo(BigDecimal.ZERO) == 0) {
                unitsPerPack = BigDecimal.ONE;
            }
            BigDecimal costRate = BigDecimalUtil.multiply(totalCostRate, unitsPerPack);
            f.setCostRate(costRate);

            // Update valueAtCostRate (totalQtyByUnits × totalCostRate)
            BigDecimal valueAtCostRate = BigDecimalUtil.multiply(qtyUnits, totalCostRate);
            f.setValueAtCostRate(valueAtCostRate);

            // Update PharmaceuticalBillItem with the correct costRate and costValue
            if (bi.getPharmaceuticalBillItem() != null) {
                bi.getPharmaceuticalBillItem().setCostRate(totalCostRate.doubleValue());

                // Update costValue (qty × costRate)
                BigDecimal qtyByUnits = BigDecimalUtil.valueOrZero(f.getQuantityByUnits());
                BigDecimal costValue = BigDecimalUtil.multiply(qtyByUnits, totalCostRate);
                bi.getPharmaceuticalBillItem().setCostValue(costValue.doubleValue());
            }

            f.setLineGrossRate(lineGrossRate);
            f.setBillGrossRate(BigDecimal.ZERO);
            f.setGrossRate(lineGrossRate);

            f.setLineGrossTotal(lineGrossTotal);
            f.setBillGrossTotal(BigDecimal.ZERO);
            f.setGrossTotal(lineGrossTotal);

            if (f.getLineNetRate() == null || f.getLineNetRate().compareTo(BigDecimal.ZERO) == 0) {
                BigDecimal lineNetRate = quantity.compareTo(BigDecimal.ZERO) > 0
                        ? lineNetTotal.divide(quantity, 4, RoundingMode.HALF_UP)
                        : lineGrossRate.subtract(BigDecimalUtil.valueOrZero(f.getLineDiscountRate()));
                f.setLineNetRate(lineNetRate);
            }

            BigDecimal billNetRate = quantity.compareTo(BigDecimal.ZERO) > 0
                    ? billCost.divide(quantity, 4, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            f.setBillNetRate(billNetRate);

            BigDecimal netRate = quantity.compareTo(BigDecimal.ZERO) > 0
                    ? netTotal.divide(quantity, 4, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            f.setNetRate(netRate);

            // CRITICAL FIX: Recalculate valueAtPurchaseRate using lineNetRate (purchase rate after line discounts)
            // NOT netRate (which includes bill-level expenses - that's the cost rate, not purchase rate)
            Item item = bi.getItem();
            BigDecimal freeQuantity = BigDecimalUtil.valueOrZero(f.getFreeQuantity());
            BigDecimal totalQuantity = quantity.add(freeQuantity);
            BigDecimal lineNetRateForCalc = BigDecimalUtil.valueOrZero(f.getLineNetRate());

            if (item instanceof Ampp) {
                // For AMPP (packs), convert to units
                unitsPerPack = BigDecimalUtil.valueOrZero(f.getUnitsPerPack());
                if (unitsPerPack.compareTo(BigDecimal.ZERO) == 0) {
                    unitsPerPack = BigDecimal.ONE;
                }
                BigDecimal totalQuantityInUnits = totalQuantity.multiply(unitsPerPack);
                BigDecimal lineNetRatePerUnit = lineNetRateForCalc.divide(unitsPerPack, 4, RoundingMode.HALF_UP);

                // Recalculate based on configuration
                if (configOptionApplicationController.getBooleanValueByKey("Purchase Value Includes Free Items", true)) {
                    // Line Net Rate Per Unit × Total Quantity in Units (includes free items)
                    f.setValueAtPurchaseRate(totalQuantityInUnits.multiply(lineNetRatePerUnit));
                } else {
                    // Line Net Rate × Paid Quantity (excludes free items)
                    f.setValueAtPurchaseRate(lineNetRateForCalc.multiply(quantity));
                }
            } else {
                // For AMP (units), use directly
                BigDecimal totalQuantityInUnits = totalQuantity;

                // Recalculate based on configuration
                if (configOptionApplicationController.getBooleanValueByKey("Purchase Value Includes Free Items", true)) {
                    // Line Net Rate × Total Quantity (includes free items)
                    f.setValueAtPurchaseRate(totalQuantityInUnits.multiply(lineNetRateForCalc));
                } else {
                    // Line Net Rate × Paid Quantity (excludes free items)
                    f.setValueAtPurchaseRate(lineNetRateForCalc.multiply(quantity));
                }
            }
        }

        // After distribution, update bill-level totals by aggregating from distributed line items
        aggregateBillTotalsFromDistributedItems(bill, billItems);
    }

    /**
     * Recalculate line-level financial values before adding a BillItem to a
     * bill.
     *
     * @param billItemFinanceDetails
     */
    public void recalculateFinancialsBeforeAddingBillItem(BillItemFinanceDetails billItemFinanceDetails) {
        if (billItemFinanceDetails == null || billItemFinanceDetails.getBillItem() == null) {
            return;
        }
        BillItem billItem = billItemFinanceDetails.getBillItem();
        if (billItem.getPharmaceuticalBillItem() == null) {
            return;
        }
        PharmaceuticalBillItem pbi = billItem.getPharmaceuticalBillItem();

        Double prPerUnit;
        Double rrPerUnit;
        BigDecimal qty = BigDecimalUtil.valueOrZero(billItemFinanceDetails.getQuantity());
        BigDecimal freeQty = BigDecimalUtil.valueOrZero(billItemFinanceDetails.getFreeQuantity());
        BigDecimal lineGrossRate = BigDecimalUtil.valueOrZero(billItemFinanceDetails.getLineGrossRate());
        BigDecimal lineDiscountRate = BigDecimalUtil.valueOrZero(billItemFinanceDetails.getLineDiscountRate());
        BigDecimal retailRate = BigDecimalUtil.valueOrZero(billItemFinanceDetails.getRetailSaleRate());

        // Calculate line net rate for purchase rate calculations
        BigDecimal lineGrossTotal = lineGrossRate.multiply(qty);
        BigDecimal lineDiscountValue = lineDiscountRate.multiply(qty);
        BigDecimal lineNetTotal = lineGrossTotal.subtract(lineDiscountValue);
        // A free-only line (qty 0) keeps its entered rate, as Direct Purchase does. Its line
        // totals stay 0, so bill totals and cost are unaffected (#24932).
        BigDecimal lineNetRate = BigDecimalUtil.isPositive(qty)
                ? lineNetTotal.divide(qty, 4, RoundingMode.HALF_UP)
                : lineGrossRate.subtract(lineDiscountRate);

        Item item = billItemFinanceDetails.getBillItem().getItem();
        BigDecimal totalQty = qty.add(freeQty);

        BigDecimal unitsPerPack;
        BigDecimal qtyInUnits;
        BigDecimal freeQtyInUnits;
        BigDecimal totalQtyInUnits;
        if (item instanceof Ampp) {
            double dblVal = item.getDblValue();
            unitsPerPack = dblVal > 0.0 ? BigDecimal.valueOf(dblVal) : BigDecimal.ONE;
            qtyInUnits = qty.multiply(unitsPerPack);
            freeQtyInUnits = freeQty.multiply(unitsPerPack);
            totalQtyInUnits = totalQty.multiply(unitsPerPack);
            prPerUnit = lineNetRate.divide(unitsPerPack, 4, RoundingMode.HALF_UP).doubleValue();
            rrPerUnit = retailRate.divide(unitsPerPack, 4, RoundingMode.HALF_UP).doubleValue();
        } else {
            unitsPerPack = BigDecimal.ONE;
            qtyInUnits = qty;
            freeQtyInUnits = freeQty;
            totalQtyInUnits = totalQty;
            prPerUnit = lineNetRate.doubleValue();
            rrPerUnit = retailRate.doubleValue();
        }

        billItemFinanceDetails.setUnitsPerPack(unitsPerPack);
        billItemFinanceDetails.setQuantityByUnits(qtyInUnits);
        billItemFinanceDetails.setFreeQuantityByUnits(freeQtyInUnits);
        billItemFinanceDetails.setTotalQuantityByUnits(totalQtyInUnits);

        // lineGrossTotal, lineDiscountValue, lineNetTotal, and lineNetRate already calculated above
        BigDecimal lineCostRate = BigDecimalUtil.isPositive(totalQtyInUnits)
                ? lineNetTotal.divide(totalQtyInUnits, 4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        // CRITICAL FIX: Calculate values including BOTH paid and free quantities
        // retailValue = retailRatePerUnit × totalQtyInUnits (includes free qty)
        BigDecimal retailValue = BigDecimal.valueOf(rrPerUnit).multiply(totalQtyInUnits);

        // purchaseValue = purchaseRatePerUnit × totalQtyInUnits (includes free qty) - using net rate
        BigDecimal purchaseValue = BigDecimal.valueOf(prPerUnit).multiply(totalQtyInUnits);

        billItemFinanceDetails.setLineGrossRate(lineGrossRate);
        billItemFinanceDetails.setLineNetRate(lineNetRate);

        billItemFinanceDetails.setRetailSaleRatePerUnit(
                BigDecimalUtil.isPositive(unitsPerPack)
                ? retailRate.divide(unitsPerPack, 4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO
        );

        // Re-derive wholesaleRatePerUnit from a user-edited wholesaleRate, mirroring retail above
        BigDecimal wholesaleRate = BigDecimalUtil.valueOrZero(billItemFinanceDetails.getWholesaleRate());
        billItemFinanceDetails.setWholesaleRatePerUnit(
                BigDecimalUtil.isPositive(unitsPerPack)
                ? wholesaleRate.divide(unitsPerPack, 4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO
        );

        billItemFinanceDetails.setLineDiscount(lineDiscountValue);
        billItemFinanceDetails.setLineGrossTotal(lineGrossTotal);
        billItemFinanceDetails.setLineNetTotal(lineNetTotal);
        billItemFinanceDetails.setLineCost(lineNetTotal);
        billItemFinanceDetails.setLineCostRate(lineCostRate);
        billItemFinanceDetails.setTotalQuantity(totalQty);

        // Set costRate (as user enters - pack rate for AMPP, unit rate for AMP)
        billItemFinanceDetails.setCostRate(lineCostRate.multiply(unitsPerPack));

        // Set purchaseRate (line net rate - purchase rate after discount, as user enters)
        billItemFinanceDetails.setPurchaseRate(lineNetRate);

        // Calculate valueAtCostRate = lineCostRate × totalQtyInUnits (cost rate is in units)
        billItemFinanceDetails.setValueAtCostRate(
                lineCostRate.multiply(totalQtyInUnits)
        );

        // Calculate valueAtPurchaseRate based on configuration
        if (configOptionApplicationController.getBooleanValueByKey("Purchase Value Includes Free Items", true)) {
            // Net Rate × Total Quantity (includes free items)
            BigDecimal purchaseRatePerUnit = BigDecimal.valueOf(prPerUnit);
            billItemFinanceDetails.setValueAtPurchaseRate(
                    totalQtyInUnits.multiply(purchaseRatePerUnit)
            );
        } else {
            // Net Rate × Paid Quantity (excludes free items)
            billItemFinanceDetails.setValueAtPurchaseRate(
                    billItemFinanceDetails.getLineNetRate().multiply(qty)
            );
        }

        // CRITICAL FIX: Calculate value fields for all rate types using total quantity by units
        // Following Direct Purchase pattern (lines 1202-1227)
        if (BigDecimalUtil.isPositive(totalQtyInUnits)) {
            // Value at retail rate (total units × retail rate per unit)
            BigDecimal retailRatePerUnit = BigDecimal.valueOf(rrPerUnit);
            billItemFinanceDetails.setValueAtRetailRate(
                    totalQtyInUnits.multiply(retailRatePerUnit)
            );

            // Value at wholesale rate (if wholesale rate is set)
            BigDecimal wholesaleRatePerUnit = billItemFinanceDetails.getWholesaleRatePerUnit();
            if (wholesaleRatePerUnit != null && wholesaleRatePerUnit.compareTo(BigDecimal.ZERO) > 0) {
                billItemFinanceDetails.setValueAtWholesaleRate(
                        totalQtyInUnits.multiply(wholesaleRatePerUnit)
                );
            }
        } else {
            // Set zero values if no quantity
            billItemFinanceDetails.setValueAtRetailRate(BigDecimal.ZERO);
            billItemFinanceDetails.setValueAtWholesaleRate(BigDecimal.ZERO);
        }

        billItemFinanceDetails.setProfitMargin(calculateProfitMarginForPurchasesBigDecimal(billItemFinanceDetails.getBillItem()));

        // CRITICAL FIX: Set BillItem fields (BI table)
        BillItem bi = billItemFinanceDetails.getBillItem();
        if (bi != null) {
            // Set rate (gross rate as user entered - pack rate for AMPP, unit rate for AMP)
            bi.setRate(lineGrossRate.doubleValue());

            // Set quantity (as user entered - packs for AMPP, units for AMP)
            bi.setQty(qty.doubleValue());

            // Set net rate (from BIFD.lineNetRate - already calculated above)
            bi.setNetRate(lineNetRate.doubleValue());

            // Set gross value (line gross total)
            bi.setGrossValue(lineGrossTotal.doubleValue());

            // Set net value (lineNetRate × qty) - negative for purchases
            BigDecimal biNetValue = lineNetRate.multiply(qty);
            bi.setNetValue(0 - biNetValue.doubleValue());
        }

        pbi.setRetailRate(rrPerUnit);
        pbi.setRetailRateInUnit(rrPerUnit);
        pbi.setRetailRatePack(retailRate.doubleValue());

        // CRITICAL FIX: Use calculated retail value (includes free qty)
        pbi.setRetailPackValue(retailValue.doubleValue());
        pbi.setRetailValue(retailValue.doubleValue());

        pbi.setPurchaseRate(prPerUnit);
        pbi.setPurchaseRatePack(lineNetRate.doubleValue());

        // CRITICAL FIX: Use calculated purchase value (includes free qty) - using net rate
        pbi.setPurchaseRatePackValue(purchaseValue.doubleValue());
        pbi.setPurchaseValue(purchaseValue.doubleValue());

        // CRITICAL FIX: Set cost rate (ALWAYS per unit per HMIS standard)
        pbi.setCostRate(lineCostRate.doubleValue());

        pbi.setQty(qtyInUnits.doubleValue());
        pbi.setFreeQty(freeQtyInUnits.doubleValue());
    }

    /**
     * Recalculate line-level financial values while preserving distributed bill-level costs.
     * This method is used during settlement/finalization after distributeProportionalBillValuesToItems
     * has already been called. It preserves the costRate and valueAtCostRate that include bill-level costs.
     *
     * @param billItemFinanceDetails
     */
    public void recalculateFinancialsBeforeAddingBillItemPreservingDistributedCosts(BillItemFinanceDetails billItemFinanceDetails) {
        // CRITICAL FIX: Do NOT call recalculateFinancialsBeforeAddingBillItem() here!
        // That method recalculates using lineNetRate (before bill-level discounts),
        // but at this point we need to use the final netRate (after bill-level discounts)
        // that was calculated by distributeProportionalBillValuesToItems().

        // Instead, update PBI values using the FINAL distributed rates
        BillItem billItem = billItemFinanceDetails.getBillItem();
        if (billItem == null || billItem.getPharmaceuticalBillItem() == null) {
            return;
        }
        PharmaceuticalBillItem pbi = billItem.getPharmaceuticalBillItem();
        Item item = billItem.getItem();

        // Use lineNetRate (purchase rate after line discounts, BEFORE bill-level expenses)
        // Note: netRate includes expenses, but purchase rate should NOT include expenses
        BigDecimal lineNetRate = BigDecimalUtil.valueOrZero(billItemFinanceDetails.getLineNetRate());
        BigDecimal quantity = BigDecimalUtil.valueOrZero(billItemFinanceDetails.getQuantity());
        BigDecimal freeQuantity = BigDecimalUtil.valueOrZero(billItemFinanceDetails.getFreeQuantity());
        BigDecimal totalQuantity = quantity.add(freeQuantity);
        BigDecimal unitsPerPack = BigDecimalUtil.valueOrZero(billItemFinanceDetails.getUnitsPerPack());
        if (unitsPerPack.compareTo(BigDecimal.ZERO) == 0) {
            unitsPerPack = BigDecimal.ONE;
        }

        BigDecimal totalQtyByUnits = BigDecimalUtil.valueOrZero(billItemFinanceDetails.getTotalQuantityByUnits());
        BigDecimal totalCostRate = billItemFinanceDetails.getTotalCostRate();

        // Calculate purchase rate per unit from lineNetRate
        Double prPerUnit;
        if (item instanceof Ampp) {
            prPerUnit = lineNetRate.divide(unitsPerPack, 4, RoundingMode.HALF_UP).doubleValue();
        } else {
            prPerUnit = lineNetRate.doubleValue();
        }

        // Set PBI purchase rates using lineNetRate (NOT netRate which includes expenses)
        pbi.setPurchaseRate(prPerUnit);
        pbi.setPurchaseRatePack(lineNetRate.doubleValue());

        // Set PBI purchase values - respect configuration for free items
        BigDecimal purchaseValue;
        if (configOptionApplicationController.getBooleanValueByKey("Purchase Value Includes Free Items", true)) {
            // Include free items: prPerUnit × totalQtyByUnits
            purchaseValue = BigDecimal.valueOf(prPerUnit).multiply(totalQtyByUnits);
        } else {
            // Exclude free items: prPerUnit × paid quantity in units
            BigDecimal paidQtyInUnits = quantity.multiply(unitsPerPack);
            purchaseValue = BigDecimal.valueOf(prPerUnit).multiply(paidQtyInUnits);
        }
        pbi.setPurchaseRatePackValue(purchaseValue.doubleValue());
        pbi.setPurchaseValue(purchaseValue.doubleValue());

        // Restore costRate from totalCostRate (which includes bill-level costs)
        if (totalCostRate != null && totalCostRate.compareTo(BigDecimal.ZERO) > 0) {
            // Restore costRate (per pack for AMPP, per unit for AMP)
            BigDecimal costRate = BigDecimalUtil.multiply(totalCostRate, unitsPerPack);
            billItemFinanceDetails.setCostRate(costRate);

            // Restore valueAtCostRate (totalQtyByUnits × totalCostRate)
            BigDecimal valueAtCostRate = BigDecimalUtil.multiply(totalQtyByUnits, totalCostRate);
            billItemFinanceDetails.setValueAtCostRate(valueAtCostRate);

            // Set PBI cost rate
            pbi.setCostRate(totalCostRate.doubleValue());
        }

        // Update BIFD.valueAtPurchaseRate (already calculated above with config respected)
        billItemFinanceDetails.setValueAtPurchaseRate(purchaseValue);
    }

    public double calculateProfitMarginForPurchases(BillItem bi) {
        return calculateProfitMarginForPurchasesBigDecimal(bi).doubleValue();
    }

    public BigDecimal calculateProfitMarginForPurchasesBigDecimal(BillItem bi) {
        if (bi == null) {
            return BigDecimal.ZERO;
        }

        BillItemFinanceDetails f = bi.getBillItemFinanceDetails();
        if (f == null) {
            return BigDecimal.ZERO;
        }

        // Prefer distributed total cost; fall back to item net totals if not yet distributed
        BigDecimal effectiveCost = BigDecimalUtil.valueOrZero(f.getTotalCost());
        if (effectiveCost.compareTo(BigDecimal.ZERO) == 0) {
            effectiveCost = BigDecimalUtil.valueOrZero(
                    f.getNetTotal() != null ? f.getNetTotal() : f.getLineNetTotal()
            );
        }
        if (effectiveCost.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }

        // Use unit-based revenue for consistency across AMP/AMPP
        BigDecimal totalUnits = BigDecimalUtil.valueOrZero(f.getTotalQuantityByUnits());
        BigDecimal retailPerUnit = BigDecimalUtil.valueOrZero(f.getRetailSaleRatePerUnit());
        BigDecimal totalPotentialIncome = totalUnits.multiply(retailPerUnit);

        return totalPotentialIncome.subtract(effectiveCost)
                .divide(effectiveCost, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100));
    }

    /**
     * Aggregate bill totals from items after bill-level distribution has
     * occurred. This preserves line-level values while updating bill totals
     * from distributed values.
     *
     * Fixed: Now ensures that expenses "considered for costing" are properly
     * reflected in bill totals. - Line items already contain distributed
     * portions of expenses "considered for costing" in their netTotal - Bill
     * total should include both: line items (with distributed expenses) +
     * expenses "not considered for costing"
     */
    private void aggregateBillTotalsFromDistributedItems(Bill bill, List<BillItem> billItems) {
        BigDecimal totalNetTotal = BigDecimal.ZERO;
        BigDecimal totalLineNetTotal = BigDecimal.ZERO; // Sum of line net totals for "Gross Total" display

        // Recalculate cost aggregates from updated line items
        BigDecimal totalCostValue = BigDecimal.ZERO;
        BigDecimal totalCostValueFree = BigDecimal.ZERO;
        BigDecimal totalCostValueNonFree = BigDecimal.ZERO;

        // Sum up all line item totals (these already include distributed expenses "considered for costing")
        for (BillItem bi : billItems) {
            BillItemFinanceDetails f = bi.getBillItemFinanceDetails();
            if (f != null) {
                totalNetTotal = totalNetTotal.add(Optional.ofNullable(f.getNetTotal()).orElse(BigDecimal.ZERO));
                totalLineNetTotal = totalLineNetTotal.add(Optional.ofNullable(f.getLineNetTotal()).orElse(BigDecimal.ZERO));

                // Sum up the updated valueAtCostRate (which now includes distributed expenses)
                BigDecimal itemCostValue = BigDecimalUtil.valueOrZero(f.getValueAtCostRate());
                totalCostValue = totalCostValue.add(itemCostValue);

                // Calculate free/non-free breakdown
                BigDecimal qtyByUnits = BigDecimalUtil.valueOrZero(f.getQuantityByUnits());
                BigDecimal freeQtyByUnits = BigDecimalUtil.valueOrZero(f.getFreeQuantityByUnits());
                BigDecimal costRatePerUnit = BigDecimalUtil.valueOrZero(f.getTotalCostRate());

                BigDecimal costValueNonFree = BigDecimalUtil.multiply(qtyByUnits, costRatePerUnit);
                BigDecimal costValueFree = BigDecimalUtil.multiply(freeQtyByUnits, costRatePerUnit);

                totalCostValueNonFree = totalCostValueNonFree.add(costValueNonFree);
                totalCostValueFree = totalCostValueFree.add(costValueFree);
            }
        }

        // Note: Expenses "considered for costing" are already included in line item netTotals
        // from the distribution process, so they don't need to be added again here.
        // Expenses "NOT considered for costing" should NOT be included in net total.
        bill.setNetTotal(totalNetTotal.doubleValue());
        bill.setTotal(totalLineNetTotal.doubleValue()); // Total should be sum of line net totals for "Gross Total" display

        // Update BillFinanceDetails with recalculated cost values
        if (bill.getBillFinanceDetails() != null) {
            BillFinanceDetails bfd = bill.getBillFinanceDetails();
            bfd.setTotalCostValue(totalCostValue);
            bfd.setTotalCostValueFree(totalCostValueFree);
            bfd.setTotalCostValueNonFree(totalCostValueNonFree);
        }
    }

    public void calculateBillTotalsFromItemsForPurchases(Bill bill, List<BillItem> billItems) {

        // Read config once before the loop for consistency
        boolean includeFreeItemsInPurchaseValue = configOptionApplicationController.getBooleanValueByKey("Purchase Value Includes Free Items", true);

        // First, ensure expenses are properly calculated
        recalculateExpenseTotals();

        // Reset distributed bill-level values in all line items before calculating totals
        // Note: We only reset the DISTRIBUTED portions, not user-entered line-level values
        if (billItems != null && !billItems.isEmpty()) {
            for (BillItem bi : billItems) {
                BillItemFinanceDetails f = bi.getBillItemFinanceDetails();
                if (f != null) {
                    // Reset only the distributed bill-level values (not user input)
                    f.setBillExpense(BigDecimal.ZERO);
                    f.setBillDiscount(BigDecimal.ZERO);  // This will be recalculated from bill.getDiscount()
                    f.setBillTax(BigDecimal.ZERO);       // This will be recalculated from bill.getTax()

                    // Reset totals to only line-level values (preserving user inputs)
                    f.setTotalExpense(BigDecimalUtil.valueOrZero(f.getLineExpense()));
                    f.setTotalDiscount(BigDecimalUtil.valueOrZero(f.getLineDiscount()));
                    f.setTotalTax(BigDecimalUtil.valueOrZero(f.getLineTax()));

                    // Reset NetTotal to LineNetTotal (no bill-level distributions)
                    f.setNetTotal(BigDecimalUtil.valueOrZero(f.getLineNetTotal()));
                    f.setTotalCost(BigDecimalUtil.valueOrZero(f.getLineNetTotal()));
                }
            }
        }

        int serialNo = 0;

        // Only bill-level values provided by user
        BigDecimal billDiscount = BigDecimal.valueOf(bill.getDiscount());
        BigDecimal billExpense = BigDecimal.valueOf(bill.getExpensesTotalConsideredForCosting());
        BigDecimal billTax = BigDecimal.valueOf(bill.getTax());
        BigDecimal billCost = billDiscount.subtract(billExpense.add(billTax));

        // Initialize totals
        BigDecimal totalLineDiscounts = BigDecimal.ZERO;
        BigDecimal totalLineExpenses = BigDecimal.ZERO;
        BigDecimal totalLineCosts = BigDecimal.ZERO;
        BigDecimal totalTaxLines = BigDecimal.ZERO;

        BigDecimal totalFreeItemValue = BigDecimal.ZERO;
        BigDecimal totalPurchase = BigDecimal.ZERO;
        BigDecimal totalRetail = BigDecimal.ZERO;
        BigDecimal totalWholesale = BigDecimal.ZERO;

        // Initialize free item value totals
        BigDecimal totalPurchaseValueFree = BigDecimal.ZERO;
        BigDecimal totalPurchaseValueNonFree = BigDecimal.ZERO;
        BigDecimal totalCostValueFree = BigDecimal.ZERO;
        BigDecimal totalRetailSaleValueFree = BigDecimal.ZERO;

        BigDecimal totalQty = BigDecimal.ZERO;
        BigDecimal totalFreeQty = BigDecimal.ZERO;
        BigDecimal totalQtyAtomic = BigDecimal.ZERO;
        BigDecimal totalFreeQtyAtomic = BigDecimal.ZERO;

        BigDecimal grossTotal = BigDecimal.ZERO;
        BigDecimal lineGrossTotal = BigDecimal.ZERO;
        BigDecimal netTotal = BigDecimal.ZERO;
        BigDecimal lineNetTotal = BigDecimal.ZERO;

        BigDecimal totalDiscount = BigDecimal.ZERO;
        BigDecimal totalExpense = BigDecimal.ZERO;
        BigDecimal totalCost = BigDecimal.ZERO;
        BigDecimal totalTax = BigDecimal.ZERO;

        for (BillItem bi : billItems) {
            PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItem();
            BillItemFinanceDetails f = bi.getBillItemFinanceDetails();

            // Don't override user-entered quantities during GRN costing
            // Only set quantities from PharmaceuticalBillItem if BillItem qty is not already set by user
            if (bi.getQty() == null || bi.getQty() == 0.0) {
                if (bi.getItem() instanceof Ampp) {
                    bi.setQty(pbi.getQtyPacks());
                    bi.setRate(pbi.getPurchaseRatePack());
                } else if (bi.getItem() instanceof Amp) {
                    bi.setQty(pbi.getQty());
                    bi.setRate(pbi.getPurchaseRate());
                }
            } else {
                // Preserve user-entered quantity but update rate if needed
                if (bi.getItem() instanceof Ampp) {
                    bi.setRate(pbi.getPurchaseRatePack());
                } else if (bi.getItem() instanceof Amp) {
                    bi.setRate(pbi.getPurchaseRate());
                }
            }

            bi.setSearialNo(serialNo++);
            // Use net rate, not gross rate for netValue
            double netValue = bi.getQty() * bi.getNetRate();
            bi.setNetValue(-netValue);

            if (f != null) {
                BigDecimal qty = Optional.ofNullable(f.getQuantity()).orElse(BigDecimal.ZERO);
                BigDecimal freeQty = Optional.ofNullable(f.getFreeQuantity()).orElse(BigDecimal.ZERO);
                BigDecimal qtyTotal = qty.add(freeQty);

                BigDecimal costRate = Optional.ofNullable(f.getLineCostRate()).orElse(BigDecimal.ZERO);
                // CRITICAL FIX: Use lineNetRate (after discount) instead of lineGrossRate (before discount)
                // This ensures purchase value calculations use the actual net purchase rate
                BigDecimal purchaseRate = Optional.ofNullable(f.getLineNetRate()).orElse(BigDecimal.ZERO);
                BigDecimal retailRate = Optional.ofNullable(f.getRetailSaleRate()).orElse(BigDecimal.ZERO);
                BigDecimal wholesaleRate = Optional.ofNullable(f.getWholesaleRate()).orElse(BigDecimal.ZERO);

                BigDecimal retailValue = retailRate.multiply(qtyTotal);
                BigDecimal wholesaleValue = wholesaleRate.multiply(qtyTotal);
                BigDecimal freeItemValue = costRate.multiply(freeQty);

                // Calculate free item values
                BigDecimal freeItemCostValue = costRate.multiply(freeQty);
                BigDecimal freeItemRetailValue = retailRate.multiply(freeQty);

                totalLineDiscounts = totalLineDiscounts.add(Optional.ofNullable(f.getLineDiscount()).orElse(BigDecimal.ZERO));
                totalLineExpenses = totalLineExpenses.add(Optional.ofNullable(f.getLineExpense()).orElse(BigDecimal.ZERO));
                totalTaxLines = totalTaxLines.add(Optional.ofNullable(f.getLineTax()).orElse(BigDecimal.ZERO));
                totalLineCosts = totalLineCosts.add(Optional.ofNullable(f.getLineCost()).orElse(BigDecimal.ZERO));

                totalFreeItemValue = totalFreeItemValue.add(freeItemValue);
                totalPurchase = totalPurchase.add(Optional.ofNullable(f.getValueAtPurchaseRate()).orElse(BigDecimal.ZERO));
                totalRetail = totalRetail.add(retailValue);
                totalWholesale = totalWholesale.add(wholesaleValue);

                // Accumulate free/non-free purchase values based on config
                if (includeFreeItemsInPurchaseValue) {
                    // OLD Method: Use gross rate for both free and non-free
                    BigDecimal freeItemPurchaseValue = purchaseRate.multiply(freeQty);
                    BigDecimal paidItemPurchaseValue = purchaseRate.multiply(qty);
                    totalPurchaseValueFree = totalPurchaseValueFree.add(freeItemPurchaseValue);
                    totalPurchaseValueNonFree = totalPurchaseValueNonFree.add(paidItemPurchaseValue);
                } else {
                    // NEW Method: Use actual paid value (valueAtPurchaseRate) for non-free, zero for free
                    totalPurchaseValueFree = totalPurchaseValueFree.add(BigDecimal.ZERO);
                    totalPurchaseValueNonFree = totalPurchaseValueNonFree.add(Optional.ofNullable(f.getValueAtPurchaseRate()).orElse(BigDecimal.ZERO));
                }

                totalCostValueFree = totalCostValueFree.add(freeItemCostValue);
                totalRetailSaleValueFree = totalRetailSaleValueFree.add(freeItemRetailValue);

                totalQty = totalQty.add(qty);
                totalFreeQty = totalFreeQty.add(freeQty);
                totalQtyAtomic = totalQtyAtomic.add(Optional.ofNullable(f.getQuantityByUnits()).orElse(BigDecimal.ZERO));
                totalFreeQtyAtomic = totalFreeQtyAtomic.add(Optional.ofNullable(f.getFreeQuantityByUnits()).orElse(BigDecimal.ZERO));

                grossTotal = grossTotal.add(Optional.ofNullable(f.getLineNetTotal()).orElse(BigDecimal.ZERO));
                lineGrossTotal = lineGrossTotal.add(Optional.ofNullable(f.getLineGrossTotal()).orElse(BigDecimal.ZERO));
                netTotal = netTotal.add(Optional.ofNullable(f.getNetTotal()).orElse(BigDecimal.ZERO));
                lineNetTotal = lineNetTotal.add(Optional.ofNullable(f.getLineNetTotal()).orElse(BigDecimal.ZERO));

                totalDiscount = totalDiscount.add(Optional.ofNullable(f.getTotalDiscount()).orElse(BigDecimal.ZERO));
                totalExpense = totalExpense.add(Optional.ofNullable(f.getTotalExpense()).orElse(BigDecimal.ZERO));
                totalCost = totalCost.add(Optional.ofNullable(f.getTotalCost()).orElse(BigDecimal.ZERO));
                totalTax = totalTax.add(Optional.ofNullable(f.getTotalTax()).orElse(BigDecimal.ZERO));
            }
        }

        // Calculate bill expenses total ONLY for expenses considered for costing
        double currentBillExpensesConsideredForCosting = 0.0;
        if (bill.getBillExpenses() != null && !bill.getBillExpenses().isEmpty()) {
            for (com.divudi.core.entity.BillItem expense : bill.getBillExpenses()) {
                // Skip retired expenses for consistency
                if (expense.isRetired()) {
                    continue;
                }
                // Only include expenses that are considered for costing in net total
                if (expense.isConsideredForCosting()) {
                    currentBillExpensesConsideredForCosting += expense.getNetValue();
                } else {
                }
            }
        }

        netTotal = lineNetTotal.abs().add(billTax.abs()).add(BigDecimal.valueOf(currentBillExpensesConsideredForCosting).abs()).subtract(billDiscount.abs());

        BigDecimal expensesNotForCosting = BigDecimal.valueOf(bill.getExpensesTotalNotConsideredForCosting());
        BigDecimal totalBillValue = netTotal.add(expensesNotForCosting);

        bill.setTotal(lineNetTotal.doubleValue());
        bill.setNetTotal(netTotal.doubleValue());
        bill.setSaleValue(totalRetail.doubleValue());

        // Ensure BillFinanceDetails is present
        BillFinanceDetails bfd = bill.getBillFinanceDetails();
        if (bfd == null) {
            bfd = new BillFinanceDetails(bill);
            bill.setBillFinanceDetails(bfd);
        }

        // Set calculated values
        bfd.setBillDiscount(billDiscount);
        bfd.setBillExpense(billExpense);
        bfd.setBillTaxValue(billTax);
        bfd.setBillCostValue(billCost);

        bfd.setLineDiscount(totalLineDiscounts);
        bfd.setLineExpense(totalLineExpenses);
        bfd.setItemTaxValue(totalTaxLines);
        bfd.setLineCostValue(totalLineCosts);

        bfd.setTotalDiscount(totalLineDiscounts.add(billDiscount));
        bfd.setTotalExpense(totalLineExpenses.add(billExpense));
        bfd.setTotalTaxValue(totalTaxLines.add(billTax));
        bfd.setTotalCostValue(totalLineCosts);

        bfd.setTotalOfFreeItemValues(totalFreeItemValue);
        bfd.setTotalPurchaseValue(totalPurchase);
        bfd.setTotalRetailSaleValue(totalRetail);
        bfd.setTotalWholesaleValue(totalWholesale);

        // Set free item values
        bfd.setTotalPurchaseValueFree(totalPurchaseValueFree);
        bfd.setTotalPurchaseValueNonFree(totalPurchaseValueNonFree);
        bfd.setTotalCostValueFree(totalCostValueFree);
        bfd.setTotalRetailSaleValueFree(totalRetailSaleValueFree);

        bfd.setTotalQuantity(totalQty);
        bfd.setTotalFreeQuantity(totalFreeQty);
        bfd.setTotalQuantityInAtomicUnitOfMeasurement(totalQtyAtomic);
        bfd.setTotalFreeQuantityInAtomicUnitOfMeasurement(totalFreeQtyAtomic);

        bfd.setGrossTotal(lineGrossTotal);
        bfd.setLineGrossTotal(lineGrossTotal);
        bfd.setNetTotal(netTotal);
        bfd.setLineNetTotal(lineNetTotal);

        bfd.setBillExpensesConsideredForCosting(BigDecimal.valueOf(bill.getExpensesTotalConsideredForCosting()));
        bfd.setBillExpensesNotConsideredForCosting(expensesNotForCosting);
        bfd.setTotalBillValue(totalBillValue);

    }

    // ================= Methods copied from PharmacyCalculation =================
    public List<Item> getSuggessionOnly(Item item) {
        List<Item> suggessions = new ArrayList<>();

        if (item instanceof Amp) {
            suggessions = findPack((Amp) item);
            suggessions.add(item);
        } else if (item instanceof Ampp) {
            Amp amp = ((Ampp) item).getAmp();
            suggessions = findPack(amp);
            suggessions.add(amp);
        }

        return suggessions;
    }

    public List<Item> findPack(Amp amp) {
        String sql;
        HashMap hm = new HashMap();
        sql = "SELECT i from Ampp i where i.retired=false and "
                + " i.amp=:am";

        hm.put("am", amp);

        return getItemFacade().findByJpql(sql, hm);
    }

    /**
     * Calculates the remaining quantity of items from a purchase order. Initial
     * quantity is equal to the ordered quantity. GRNs (Goods Received Notes)
     * reduce the remaining quantity. Cancelled GRNs increase the remaining
     * quantity. GRN Returns and GRN Return Cancellations are not considered.
     *
     * @param po The pharmaceutical bill item linked to the purchase order.
     * @return Remaining quantity from the original order.
     */
    public double calculateRemainigQtyFromOrder(PharmaceuticalBillItem po) {
        double billed = getTotalQty(po.getBillItem(), BillTypeAtomic.PHARMACY_GRN);
        double cancelled = getTotalQty(po.getBillItem(), BillTypeAtomic.PHARMACY_GRN_CANCELLED);
        double recieveNet = Math.abs(billed) - Math.abs(cancelled);
        return Math.abs(recieveNet);
    }

    /**
     * Calculates the remaining free quantity of items from a purchase order.
     * Initial quantity is equal to the free quantity in the order. GRNs reduce
     * the remaining free quantity. Cancelled GRNs increase the remaining free
     * quantity. GRN Returns and GRN Return Cancellations are not considered.
     *
     * @param po The pharmaceutical bill item linked to the purchase order.
     * @return Remaining free quantity from the original order.
     */
    public double calculateRemainingFreeQtyFromOrder(PharmaceuticalBillItem po) {
        double billed = getTotalFreeQty(po.getBillItem(), BillTypeAtomic.PHARMACY_GRN);
        double cancelled = getTotalFreeQty(po.getBillItem(), BillTypeAtomic.PHARMACY_GRN_CANCELLED);
        double recieveNet = Math.abs(billed) - Math.abs(cancelled);
        return (Math.abs(recieveNet));
    }

    public double getTotalQty(BillItem b, BillType billType, Bill bill) {
        String sql = "Select sum(p.pharmaceuticalBillItem.qty) from BillItem p where"
                + "  type(p.bill)=:class and p.creater is not null and"
                + " p.referanceBillItem=:bt and p.bill.billType=:btp";

        HashMap hm = new HashMap();
        hm.put("bt", b);
        hm.put("btp", billType);
        hm.put("class", bill.getClass());

        return getPharmaceuticalBillItemFacade().findDoubleByJpql(sql, hm);
    }

    // ChatGPT contribution (2025-09-10): Treat null retired as active; make SUM null-safe.
    public double getTotalQty(BillItem pobi, BillTypeAtomic billTypeAtomic) {
        String sql = "Select COALESCE(SUM(COALESCE(bi.pharmaceuticalBillItem.qty,0)),0) "
                + " from BillItem bi "
                + " where (bi.retired=false or bi.retired is null) "
                + " and (bi.bill.retired=false or bi.bill.retired is null) "
                + " and bi.referanceBillItem=:pobi "
                + " and bi.bill.billTypeAtomic=:bta";
        Map<String, Object> hm = new HashMap<>();
        hm.put("pobi", pobi);
        hm.put("bta", billTypeAtomic);
        return getPharmaceuticalBillItemFacade().findDoubleByJpql(sql, hm);
    }

    public double getTotalFreeQty(BillItem pobi, BillTypeAtomic billTypeAtomic) {
        String sql = "Select COALESCE(SUM(COALESCE(bi.pharmaceuticalBillItem.freeQty,0)),0) "
                + " from BillItem bi "
                + " where (bi.retired=false or bi.retired is null) "
                + " and (bi.bill.retired=false or bi.bill.retired is null) "
                + " and bi.referanceBillItem=:pobi "
                + " and bi.bill.billTypeAtomic=:bta";
        Map<String, Object> hm = new HashMap<>();
        hm.put("pobi", pobi);
        hm.put("bta", billTypeAtomic);
        return getPharmaceuticalBillItemFacade().findDoubleByJpql(sql, hm);
    }

    public double getTotalFreeQty(BillItem b, BillType billType, Bill bill) {
        String sql = "Select sum(p.pharmaceuticalBillItem.freeQty) from BillItem p where"
                + "  type(p.bill)=:class and p.creater is not null and"
                + " p.referanceBillItem=:bt and p.bill.billType=:btp";

        HashMap hm = new HashMap();
        hm.put("bt", b);
        hm.put("btp", billType);
        hm.put("class", bill.getClass());

        return getPharmaceuticalBillItemFacade().findDoubleByJpql(sql, hm);
    }

    // Root cause of the recurring "GRN amount exceeds PO amount" defect
    // (RH General Stores, PO/RH/GSK/26/01621 vs GRN/RH/GSK/26/01634): this
    // used calculateRemainingFreeQtyFromOrder() - the FREE-quantity-received
    // function - to cap the ORDINARY quantity field, so it always returned
    // the full ordered qty regardless of what had already been received.
    // It also never accounted for sibling rows already added to the GRN
    // currently being edited (e.g. via the "Duplicate" button), so two rows
    // referencing the same PO item could each independently be set to the
    // full ordered qty. Fixed to subtract both the qty already received in
    // other, previously-saved GRNs (calculateRemainigQtyFromOrder) and the
    // qty already committed to sibling in-memory rows of this GRN.
    public double getRemainingQty(PharmaceuticalBillItem ph) {
        BillItem poBillItem = ph.getBillItem().getReferanceBillItem();
        String sql = "Select p from PharmaceuticalBillItem p where p.billItem.id = " + poBillItem.getId();
        PharmaceuticalBillItem po = getPharmaceuticalBillItemFacade().findFirstByJpql(sql);

        double poQty = po.getQtyInUnit();
        double alreadyReceivedInOtherGrns = calculateRemainigQtyFromOrder(po);

        double committedInSiblingRowsOfThisGrn = 0.0;
        for (BillItem sibling : findAllBillItemsRefernceToOriginalItem(poBillItem)) {
            if (sibling.getPharmaceuticalBillItem() == ph) {
                continue;
            }
            committedInSiblingRowsOfThisGrn += sibling.getPharmaceuticalBillItem().getQty();
        }

        return poQty - alreadyReceivedInOtherGrns - committedInSiblingRowsOfThisGrn;
    }

    public ItemBatch saveItemBatch(BillItem tmp) {
        ItemBatch itemBatch = new ItemBatch();
        Item itm = tmp.getItem();

        if (itm instanceof Ampp) {
            itm = ((Ampp) itm).getAmp();
        }

        double purchase = tmp.getPharmaceuticalBillItem().getPurchaseRateInUnit();
        double retail = tmp.getPharmaceuticalBillItem().getRetailRateInUnit();
        double wholesale = tmp.getPharmaceuticalBillItem().getWholesaleRate();

        itemBatch.setDateOfExpire(tmp.getPharmaceuticalBillItem().getDoe());
        itemBatch.setBatchNo(tmp.getPharmaceuticalBillItem().getStringValue());
        itemBatch.setPurcahseRate(purchase);
        itemBatch.setRetailsaleRate(retail);
        itemBatch.setWholesaleRate(wholesale);
        itemBatch.setLastPurchaseBillItem(tmp);
        HashMap hash = new HashMap();
        String sql;

        itemBatch.setItem(itm);
        sql = "Select p from ItemBatch p where  p.item=:itm "
                + " and p.dateOfExpire= :doe and p.retailsaleRate=:ret "
                + " and p.purcahseRate=:pur";

        hash.put("doe", itemBatch.getDateOfExpire());
        hash.put("itm", itemBatch.getItem());
        hash.put("ret", itemBatch.getRetailsaleRate());
        hash.put("pur", itemBatch.getPurcahseRate());
        List<ItemBatch> i = getItemBatchFacade().findByJpql(sql, hash, TemporalType.TIMESTAMP);

        if (!i.isEmpty()) {
            itemBatch.setMake(tmp.getPharmaceuticalBillItem().getMake());
            itemBatch.setModal(tmp.getPharmaceuticalBillItem().getModel());
            ItemBatch ib = i.get(0);
            ib.setWholesaleRate(wholesale);
            getItemBatchFacade().edit(ib);
            return ib;
        } else {
            itemBatch.setMake(tmp.getPharmaceuticalBillItem().getMake());
            itemBatch.setModal(tmp.getPharmaceuticalBillItem().getModel());
            getItemBatchFacade().create(itemBatch);
        }

        return itemBatch;
    }

    private ItemBatch fetchItemBatchWithCosting(Item item, double purchaseRate, double retailRate, double costRate, Date dateOfExpiry) {
        String jpql = "SELECT p FROM ItemBatch p "
                + "WHERE p.retired = false "
                + "AND p.item = :itm "
                + "AND p.dateOfExpire = :doe "
                + "AND p.retailsaleRate = :ret "
                + "AND p.costRate = :cr "
                + "AND p.purcahseRate = :pur";

        Map<String, Object> params = new HashMap<>();
        params.put("itm", item);
        params.put("doe", dateOfExpiry);
        params.put("ret", retailRate);
        params.put("cr", costRate);
        params.put("pur", purchaseRate);

        return getItemBatchFacade().findFirstByJpql(jpql, params, TemporalType.DATE);
    }

    private ItemBatch fetchItemBatchWithoutCosting(Item item, double purchaseRate, double retailRate, Date dateOfExpiry) {
        String jpql = "SELECT p FROM ItemBatch p "
                + "WHERE p.retired = false "
                + "AND p.item = :itm "
                + "AND p.dateOfExpire = :doe "
                + "AND p.retailsaleRate = :ret "
                + "AND p.purcahseRate = :pur";

        Map<String, Object> params = new HashMap<>();
        params.put("itm", item);
        params.put("doe", dateOfExpiry);
        params.put("ret", retailRate);
        params.put("pur", purchaseRate);

        return getItemBatchFacade().findFirstByJpql(jpql, params, TemporalType.DATE);
    }

    /**
     * Creates or fetches an existing ItemBatch based on costing and expiry
     * logic.Ensures uniqueness based on AMP, purchaseRate, retailRate,
     * costRate, and expiry.Additional fields like wholesaleRate, make, etc.,
     * are set but not used for uniqueness.
     *
     * @param inputBillItem
     * @return
     */
    public ItemBatch saveItemBatchWithCosting(BillItem inputBillItem) {
        if (inputBillItem == null || inputBillItem.getItem() == null || inputBillItem.getPharmaceuticalBillItem() == null) {
            return null;
        }

        Item originalItem = inputBillItem.getItem();
        Item amp = originalItem;
        if (amp instanceof Ampp) {
            amp = ((Ampp) amp).getAmp();
        } else {
        }

        Date expiryDate = inputBillItem.getPharmaceuticalBillItem().getDoe();
        if (expiryDate == null || amp == null) {
            return null;
        }

        ItemBatch itemBatch = null;

        double purchaseRatePerUnit;
        double retailRatePerUnit;
        double wholesaleRate = 0.0;
        double costRatePerUnit = 0.0;

        boolean manageCosting = configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);

        if (manageCosting) {
            if (inputBillItem.getBillItemFinanceDetails() == null) {
                return null;
            }

            BigDecimal prGiven = BigDecimalUtil.valueOrZero(
                    inputBillItem.getBillItemFinanceDetails().getLineNetRate());

            BigDecimal unitsPerPack = BigDecimalUtil.valueOrZero(
                    inputBillItem.getBillItemFinanceDetails().getUnitsPerPack());
            if (unitsPerPack.compareTo(BigDecimal.ZERO) <= 0) {
                unitsPerPack = BigDecimal.ONE;
            }

            BigDecimal prPerUnit = prGiven.divide(
                    unitsPerPack,
                    PRICE_SCALE,
                    RoundingMode.HALF_EVEN
            );

            purchaseRatePerUnit = prPerUnit.doubleValue();
            BigDecimal rawRetailPerUnit = inputBillItem.getBillItemFinanceDetails().getRetailSaleRatePerUnit();
            if (rawRetailPerUnit == null || rawRetailPerUnit.compareTo(BigDecimal.ZERO) == 0) {
                BigDecimal packRetail = BigDecimalUtil.valueOrZero(
                        inputBillItem.getBillItemFinanceDetails().getRetailSaleRate());
                rawRetailPerUnit = packRetail.divide(unitsPerPack, PRICE_SCALE, RoundingMode.HALF_EVEN);
            }
            retailRatePerUnit = rawRetailPerUnit.doubleValue();
            wholesaleRate = Optional.ofNullable(inputBillItem.getBillItemFinanceDetails().getWholesaleRatePerUnit())
                    .orElse(BigDecimal.ZERO).doubleValue();
            costRatePerUnit = BigDecimalUtil.valueOrZero(
                    inputBillItem.getBillItemFinanceDetails().getTotalCostRate()).doubleValue();

            itemBatch = fetchItemBatchWithCosting(amp, purchaseRatePerUnit, retailRatePerUnit, costRatePerUnit, expiryDate);
        } else {
            purchaseRatePerUnit = inputBillItem.getPharmaceuticalBillItem().getPurchaseRate();
            retailRatePerUnit = inputBillItem.getPharmaceuticalBillItem().getRetailRateInUnit();
            wholesaleRate = inputBillItem.getPharmaceuticalBillItem().getWholesaleRate();

            itemBatch = fetchItemBatchWithoutCosting(amp, purchaseRatePerUnit, retailRatePerUnit, expiryDate);
        }

        if (itemBatch == null) {
            itemBatch = new ItemBatch();
            itemBatch.setItem(amp);
            itemBatch.setDateOfExpire(expiryDate);
            itemBatch.setBatchNo(inputBillItem.getPharmaceuticalBillItem().getStringValue());
            itemBatch.setPurcahseRate(purchaseRatePerUnit);
            itemBatch.setRetailsaleRate(retailRatePerUnit);
            itemBatch.setWholesaleRate(wholesaleRate);
            itemBatch.setCostRate(costRatePerUnit);
            itemBatch.setLastPurchaseBillItem(inputBillItem);
            itemBatch.setMake(inputBillItem.getPharmaceuticalBillItem().getMake());
            itemBatch.setModal(inputBillItem.getPharmaceuticalBillItem().getModel());

            getItemBatchFacade().create(itemBatch);
        } else {
            itemBatch.setWholesaleRate(wholesaleRate);
            getItemBatchFacade().edit(itemBatch);
        }

        return itemBatch;
    }

    public void editBillItem(PharmaceuticalBillItem i, WebUser w) {
        i.getBillItem().setNetValue(0 - (i.getQty() * i.getPurchaseRate()));

        i.getBillItem().setCreatedAt(Calendar.getInstance().getTime());
        i.getBillItem().setCreater(w);
        i.getBillItem().setPharmaceuticalBillItem(i);

        getBillItemFacade().edit(i.getBillItem());
    }
    
    public String convertToWord(Double d) {
        return d == null ? "" : CommonFunctions.convertToWord(d);
    }

    // ==================================================================
    // Reject / Send back / state checks (#23810)
    // ==================================================================
    private boolean refuseIfGrnChanged() {
        Bill opened = getCurrentGrnBillPre();
        if (opened.getId() == null) {
            return false;
        }
        String problem = GrnStateCheck.changedSinceOpened(billFacade.findWithoutCache(opened.getId()),
                opened.isCompleted(), opened.getCompletedAt(),
                openedSendBackId(), grnReviewService.latestSendBackId(opened.getId()));
        if (problem != null) {
            JsfUtil.addErrorMessage(problem);
            return true;
        }
        return false;
    }

    /** The newest Send back record when this page opened the GRN, or 0. */
    private long openedSendBackId() {
        return sendBackRecord == null ? 0L : sendBackRecord.getId();
    }

    /**
     * Writes of one action on the GRN, in one transaction on the locked row
     * (#23810). A GRN that is not saved yet has no row to lock.
     */
    private void writeGrn(Runnable writes) {
        Bill opened = getCurrentGrnBillPre();
        if (opened.getId() == null) {
            grnReviewService.writeNewGrn(writes);
            return;
        }
        grnReviewService.writeOpenGrn(opened.getId(), opened.isCompleted(), opened.getCompletedAt(),
                openedSendBackId(), false, writes);
    }

    /**
     * writeGrn() for a page action. After a failed write the page may hold ids of
     * rows that were rolled back, so the page is left and its GRN dropped.
     */
    private void writeGrnOrLeave(Runnable writes) {
        try {
            writeGrn(writes);
        } catch (RuntimeException ex) {
            clear();
            GrnApprovalException refusal;
            if (ex instanceof GrnApprovalException) {
                refusal = (GrnApprovalException) ex;
            } else {
                Logger.getLogger(getClass().getName()).log(Level.SEVERE, "GRN write failed", ex);
                refusal = new GrnApprovalException("The GRN was not saved. Open it again.");
            }
            // The redirect is sent here: a message that the caller adds is lost.
            ShownGrnPhaseListener.leaveToPoList(FacesContext.getCurrentInstance(), refusal.getMessage());
            throw refusal;
        }
    }

    private Bill reloadWithoutRemovedLines(Bill bill) {
        Bill reloaded = billService.reloadBill(bill);
        reloaded.getBillItems().removeIf(BillItem::isRetired);
        return reloaded;
    }

    private boolean refuseRemoval() {
        if (refuseIfGrnChanged()) {
            return true;
        }
        if (getCurrentGrnBillPre().isCompleted()) {
            JsfUtil.addErrorMessage("Items cannot be removed after the GRN is finalized");
            return true;
        }
        return false;
    }

    private boolean retireSavedLines(List<Long> billItemIds) {
        try {
            grnReviewService.removeAndDetachLines(getCurrentGrnBillPre().getId(), billItemIds,
                    sessionController.getLoggedUser().getId(), openedSendBackId());
            return true;
        } catch (GrnApprovalException ex) {
            JsfUtil.addErrorMessage(ex.getMessage());
            return false;
        }
    }

    public synchronized String rejectGrn() {
        if (leftStalePage()) {
            return null;
        }
        boolean finalized = getCurrentGrnBillPre().isCompleted();
        if (refuseReview("REJECT_GRN", finalized ? "PharmacyGrnApprove" : "PharmacyGrnFinalize")) {
            return "";
        }
        try {
            grnReviewService.reject(getCurrentGrnBillPre().getId(), sessionController.getLoggedUser().getId(),
                    reviewReason.trim(), finalized, getCurrentGrnBillPre().getCompletedAt(),
                    openedSendBackId());
        } catch (GrnApprovalException ex) {
            JsfUtil.addErrorMessage(ex.getMessage());
            return "";
        } catch (EJBException ex) {
            LOGGER.log(Level.SEVERE, "GRN reject failed for bill " + getCurrentGrnBillPre().getId(), ex);
            JsfUtil.addErrorMessage("The GRN was not rejected. Try again.");
            return "";
        }
        return leaveAfterReview("GRN rejected", finalized);
    }

    public synchronized String sendBackGrn() {
        if (leftStalePage()) {
            return null;
        }
        if (refuseReview("SEND_BACK_GRN", "PharmacyGrnApprove")) {
            return "";
        }
        if (!getCurrentGrnBillPre().isCompleted()) {
            JsfUtil.addErrorMessage("Only a finalized GRN can be sent back");
            return "";
        }
        try {
            grnReviewService.sendBack(getCurrentGrnBillPre().getId(), sessionController.getLoggedUser().getId(),
                    reviewReason.trim(), sessionController.getInstitution().getId(),
                    sessionController.getDepartment().getId(), getCurrentGrnBillPre().getCompletedAt(),
                    openedSendBackId());
        } catch (GrnApprovalException ex) {
            JsfUtil.addErrorMessage(ex.getMessage());
            return "";
        } catch (EJBException ex) {
            LOGGER.log(Level.SEVERE, "GRN send back failed for bill " + getCurrentGrnBillPre().getId(), ex);
            JsfUtil.addErrorMessage("The GRN was not sent back. Try again.");
            return "";
        }
        return leaveAfterReview("GRN sent back for correction", true);
    }

    private boolean refuseReview(String action, String privilege) {
        if (!isAuthorized(action, privilege)) {
            return true;
        }
        if (getCurrentGrnBillPre().getId() == null) {
            JsfUtil.addErrorMessage("This GRN is not saved yet");
            return true;
        }
        String reasonError = GrnStateCheck.reasonError(reviewReason);
        if (reasonError != null) {
            FacesContext.getCurrentInstance().validationFailed();
            JsfUtil.addErrorMessage(reasonError);
            return true;
        }
        return refuseIfGrnChanged();
    }

    /**
     * The session keeps the bill as it was, so that another tab which still
     * shows it is refused by {@link #refuseIfGrnChanged()}.
     */
    private String leaveAfterReview(String message, boolean toApproveList) {
        reviewReason = null;
        searchController.makeListNull();
        FacesContext.getCurrentInstance().getExternalContext().getFlash().setKeepMessages(true);
        JsfUtil.addSuccessMessage(message);
        return toApproveList
                ? "/pharmacy/pharmacy_grn_list_to_approve?faces-redirect=true"
                : "/pharmacy/pharmacy_grn_list_to_finalize?faces-redirect=true";
    }

    public Request getSendBackRecord() {
        return sendBackRecord;
    }

    public String getReviewReason() {
        return reviewReason;
    }

    public void setReviewReason(String reviewReason) {
        this.reviewReason = reviewReason;
    }

    /**
     * Authorization helper method to check GRN Costing privileges and audit
     * denied access
     *
     * @param action The action being attempted (SAVE, FINALIZE, APPROVE)
     * @param requiredPrivilege The specific privilege required
     * @return true if authorized, false if not
     */
    private boolean isAuthorized(String action, String requiredPrivilege) {
        if (webUserController == null || sessionController == null) {
            LOGGER.log(Level.SEVERE, "Authorization failed - missing controllers: action={0}, userId=null",
                    action);
            return false;
        }

        if (!webUserController.hasPrivilege(requiredPrivilege)) {
            // Audit denied access attempt
            Long userId = sessionController.getLoggedUser() != null ? sessionController.getLoggedUser().getId() : null;
            Long billId = null;
            if (currentGrnBillPre != null) {
                billId = currentGrnBillPre.getId();
            } else if (approveBill != null) {
                billId = approveBill.getId();
            }

            LOGGER.log(Level.WARNING, "SECURITY: Unauthorized GRN Costing access attempt - action={0}, userId={1}, billId={2}, requiredPrivilege={3}",
                    new Object[]{action, userId, billId, requiredPrivilege});

            JsfUtil.addErrorMessage("You don't have permission to " + action.toLowerCase() + " GRN.");
            return false;
        }

        return true;
    }

}
