/*
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.bean.pharmacy;

import com.divudi.bean.common.BillController;
import com.divudi.bean.common.PageMetadataRegistry;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.OptionScope;
import com.divudi.core.data.admin.ConfigOptionInfo;
import com.divudi.core.data.admin.PageMetadata;
import com.divudi.core.data.admin.PrivilegeInfo;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.util.TransferIssueRequestLock;
import com.divudi.service.pharmacy.TransferIssueDraftApproveException;
import com.divudi.service.pharmacy.TransferIssueDraftApproveService;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.PharmacyBean;
import com.divudi.ejb.PharmacyCalculation;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.core.entity.pharmacy.Stock;
import com.divudi.core.entity.pharmacy.UserStock;
import com.divudi.core.entity.pharmacy.UserStockContainer;
import com.divudi.core.entity.pharmacy.Vmp;
import com.divudi.core.entity.pharmacy.Vmpp;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.entity.pharmacy.Ampp;
import com.divudi.core.entity.Item;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.PharmaceuticalBillItemFacade;
import com.divudi.core.facade.StockFacade;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.entity.BillFinanceDetails;
import com.divudi.core.entity.BillItemFinanceDetails;
import com.divudi.core.entity.pharmacy.ItemBatch;
import com.divudi.service.pharmacy.PharmacyCostingService;
import java.math.BigDecimal;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;

/**
 * Controller for handling Transfer Issue for Requests workflow.
 * This controller manages the pharmacy_transfer_issue.xhtml page (issue for transfer requests).
 *
 * Separated from TransferIssueController to focus only on request-based issues.
 *
 */
@Named
@SessionScoped
public class TransferIssueForRequestsController implements Serializable {

    private static final Logger LOGGER = Logger.getLogger(TransferIssueForRequestsController.class.getName());

    @EJB
    private BillFacade billFacade;
    @EJB
    private PharmaceuticalBillItemFacade pharmaceuticalBillItemFacade;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    private StockFacade stockFacade;
    @EJB
    private PharmacyBean pharmacyBean;
    @EJB
    private TransferIssueDraftApproveService transferIssueDraftApproveService;
    @Inject
    private PharmacyCalculation pharmacyCalculation;
    @EJB
    private BillNumberGenerator billNumberBean;
    @EJB
    private PharmacyCostingService pharmacyCostingService;
    @Inject
    private PharmacyController pharmacyController;
    @Inject
    private UserStockController userStockController;
    @Inject
    private SessionController sessionController;
    @Inject
    private WebUserController webUserController;
    @Inject
    private BillController billController;
    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    private VmpController vmpController;
    @Inject
    private PageMetadataRegistry pageMetadataRegistry;

    private Bill requestedBill;
    // Bill id used when navigating from DTO tables
    private Long requestedBillId;
    private Bill issuedBill;
    private boolean printPreview;
    private boolean draftMode;

    private List<BillItem> billItems;
    private BillItem selectedBillItem;
    UserStockContainer userStockContainer;
    /** Id of the request the current userStockContainer was made for (#26852). */
    Long userStockContainerRequestId;
    private List<Stock> substituteStocks;
    private Stock selectedSubstituteStock;
    private BillItem itemForSubstitution;

    /**
     * @deprecated Use {@link #navigateToPharmacyIssueForRequestsById()} which
     * loads the requested bill using its id from DTO tables.
     */
    @Deprecated
    public synchronized String navigateToPharmacyIssueForRequests() {
        if (requestedBill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return "";
        }
        if (refuseIfRequestCancelled(requestedBill)) {
            return "";
        }
        createRequestIssueBillItems(requestedBill);
        if (isFullyIssued(requestedBill)) {
            JsfUtil.addErrorMessage("All items have already been issued.");
            return "";
        }
        return "/pharmacy/pharmacy_transfer_issue?faces-redirect=true";
    }

    /**
     * Navigation helper when only the request bill id is available.
     */
    public synchronized String navigateToPharmacyIssueForRequestsById() {
        if (requestedBillId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return "";
        }
        if (configOptionApplicationController.getBooleanValueByKey("Use Save Finalize Approve Workflow for Issue for Requests", false)
                && hasPendingIssueForDepartment()) {
            JsfUtil.addErrorMessage("There is already a pending issue for this department. Please Finalize or Approve it before starting a new one.");
            return "";
        }
        requestedBill = billFacade.findWithoutCache(requestedBillId);
        return navigateToPharmacyIssueForRequests();
    }

    public boolean isFullyIssued(Bill requestBill) {
        if (requestBill == null) {
            return false; // Null bills are not considered fully issued
        }

        // Fetch fresh bill items from database to ensure latest remainingQty values
        List<BillItem> freshBillItems = billController.billItemsOfBill(requestBill);
        if (freshBillItems == null || freshBillItems.isEmpty()) {
            return false; // Empty bills are not considered fully issued
        }


        for (BillItem requestItem : freshBillItems) {
            // Handle null remainingQty (legacy data) by using original quantity
            Double remainingQty = requestItem.getRemainingQty();
            if (remainingQty == null) {
                remainingQty = requestItem.getQty();
            }



            // Use remainingQty field from database - if > 0, still has items to issue
            if (remainingQty > 0.001) { // Add small tolerance for floating point precision

                return false; // Still has remaining quantity to issue
            } else {
            }
        }


        return true; // All items are fully issued
    }

    public UserStockContainer getUserStockContainer() {
        if (userStockContainer == null) {
            userStockContainer = new UserStockContainer();
        }

        return userStockContainer;
    }

    public void setUserStockContainer(UserStockContainer userStockContainer) {
        this.userStockContainer = userStockContainer;
    }

    public void remove(BillItem billItem) {
        if (billItem.getTransUserStock() != null) {
            if (billItem.getTransUserStock().isRetired()) {
                JsfUtil.addErrorMessage("This Item Already removed");
                return;
            }

            userStockController.removeUserStock(billItem.getTransUserStock(), getSessionController().getLoggedUser());
        }

        // Remove by object instance instead of index to avoid removing wrong item
        getBillItems().remove(billItem);
        // Reindex all items sequentially after successful removal
        int serialNo = 0;
        for (BillItem b : getBillItems()) {
            b.setSearialNo(serialNo++);
        }
    }

    public synchronized void makeNull() {
        userStockController.retiredAllUserStockContainer(getSessionController().getLoggedUser());
        requestedBill = null;
        issuedBill = null;
        printPreview = false;
        draftMode = false;
        billItems = null;
        userStockContainer = null;
        userStockContainerRequestId = null;
        selectedBillItem = null;
    }

    public TransferIssueForRequestsController() {
    }

    public Bill getRequestedBill() {
        if (requestedBill == null) {
            requestedBill = new BilledBill();

        }
        return requestedBill;
    }

    public Long getRequestedBillId() {
        return requestedBillId;
    }

    /**
     * Setter used by DTO based tables to pass only the bill id. The full
     * {@link Bill} entity is fetched here when required.
     */
    public synchronized void setRequestedBillId(Long requestedBillId) {
        this.requestedBillId = requestedBillId;
        if (requestedBillId != null) {
            this.requestedBill = billFacade.find(requestedBillId);
        } else {
            this.requestedBill = null;
        }
    }

    public synchronized void createRequestIssueBillItems(Bill requestedBill) {
        userStockController.retiredAllUserStockContainer(getSessionController().getLoggedUser());
        makeNull();
        this.requestedBill = requestedBill;
        userStockContainerRequestId = requestedBill != null ? requestedBill.getId() : null;
        issuedBill = null;
        generateBillComponent(requestedBill);
        calculateBillTotalsForTransferIssue(getIssuedBill());
    }

    /**
     * PERFORMANCE OPTIMIZED: Generates bill components using bulk DTO queries
     * instead of individual N+1 queries for each bill item.
     *
     * This method replaces individual calls to: -
     * getBilledIssuedByRequestedItem() for each item (N queries) -
     * getCancelledIssuedByRequestedItem() for each item (N queries) -
     * getStockByQty() for each item (N queries)
     *
     * With just 2 bulk queries total, regardless of item count.
     */
    public void generateBillComponent(Bill requestedBill) {
        // Save the user stock container if this is a new bill
        UserStockContainer usc = userStockController.saveUserStockContainer(getUserStockContainer(), getSessionController().getLoggedUser());
        userStockContainerRequestId = getRequestedBill().getId();

        List<BillItem> billItemsOfRequest = billController.billItemsOfBill(requestedBill);

        // Setup department details
        getIssuedBill().setFromDepartment(getSessionController().getDepartment());
        getIssuedBill().setToDepartment(requestedBill.getFromDepartment());

        // OPTIMIZATION 1: Bulk fetch all calculations for all bill items (replaces 2N individual queries)
        java.util.Map<Long, com.divudi.core.data.dto.BillItemCalculationDTO> calculationsMap
                = getPharmacyCalculation().getBulkCalculationsForBillItems(billItemsOfRequest, BillTypeAtomic.PHARMACY_ISSUE);

        // OPTIMIZATION 2: Extract unique items and bulk fetch stock availability (replaces N individual queries)
        java.util.List<Item> uniqueItems = billItemsOfRequest.stream()
                .map(BillItem::getItem)
                .map(item -> {
                    if (item instanceof Ampp) {
                        Ampp ampp = (Ampp) item;
                        return ampp.getAmp() != null ? ampp.getAmp() : item;
                    } else {
                        return item;
                    }
                })
                .distinct()
                .collect(java.util.stream.Collectors.toList());

        java.util.Map<Long, java.util.List<com.divudi.core.data.dto.StockAvailabilityDTO>> stockAvailabilityMap
                = pharmacyBean.getBulkStockAvailability(uniqueItems, getSessionController().getDepartment());

        // Process each bill item using pre-fetched data (no additional database queries)
        for (BillItem billItemInRequest : billItemsOfRequest) {
            boolean flagStockFound = false;

            // Get calculations from pre-fetched data instead of individual queries
            com.divudi.core.data.dto.BillItemCalculationDTO calculations = calculationsMap.get(billItemInRequest.getId());
            if (calculations == null) {
                // Create default calculation if not found - use remaining quantity from database if available
                Double remainingFromDb = billItemInRequest.getRemainingQty();
                Double issuedQtyFromDb = billItemInRequest.getIssuedPhamaceuticalItemQty();
                double alreadyIssuedFromDb = (issuedQtyFromDb != null) ? issuedQtyFromDb : 0.0;
                calculations = new com.divudi.core.data.dto.BillItemCalculationDTO(
                        billItemInRequest.getId(), billItemInRequest.getQty(), alreadyIssuedFromDb, 0.0);
            } else {
            }

            billItemInRequest.setIssuedPhamaceuticalItemQty(calculations.getNetIssuedQty());
            // Update remaining quantity for consistency
            billItemInRequest.setRemainingQty(calculations.getRemainingQty());
            double quantityToIssue = getRemainingQuantityForItem(billItemInRequest);

            if (quantityToIssue <= 0.001) { // Use small tolerance for floating point precision
                continue; // Skip if nothing left to issue
            }

            Item stockItem = billItemInRequest.getItem();
            double packSize = 1.0;

            if (stockItem instanceof Ampp) {
                Ampp ampp = (Ampp) stockItem;
                packSize = ampp.getDblValue();  // Get pack size from AMPP before changing stockItem
                stockItem = ampp.getAmp();
            }
            if (stockItem instanceof Vmpp) {
                Vmpp vmpp = (Vmpp) stockItem;
                packSize = vmpp.getDblValue();  // Get pack size from VMPP
                // For now, skip VMPP items as mentioned in TODO
                // Future enhancement: stockItem = vmpp.getVmp();
                continue;
            }

            Double quantityToIssueInUnits = quantityToIssue * packSize;

            // Get stock availability from pre-fetched data instead of individual query
            java.util.List<com.divudi.core.data.dto.StockAvailabilityDTO> availableStocks
                    = stockAvailabilityMap.get(stockItem.getId());

            if (availableStocks == null || availableStocks.isEmpty()) {
                // Create empty bill item if no stock available
                createEmptyBillItem(billItemInRequest);
                continue;
            }

            Double totalIssuedQtyInUnits = 0.0;

            for (com.divudi.core.data.dto.StockAvailabilityDTO stockDTO : availableStocks) {
                if (totalIssuedQtyInUnits >= quantityToIssueInUnits) {
                    break;
                }

                Double thisTimeIssuingQtyInUnits = stockDTO.getAvailableStock();

                if (totalIssuedQtyInUnits + thisTimeIssuingQtyInUnits > quantityToIssueInUnits) {
                    thisTimeIssuingQtyInUnits = quantityToIssueInUnits - totalIssuedQtyInUnits;
                }

                if (thisTimeIssuingQtyInUnits <= 0) {
                    break;
                }

                // For AMPP items, ensure we only issue complete packs
                if (packSize > 1.0) {
                    // Check if we have enough units for at least one complete pack
                    if (thisTimeIssuingQtyInUnits < packSize) {
                        // Skip this stock as it doesn't have enough for a complete pack
                        continue;
                    }
                    // Round down to the nearest complete pack
                    double completePacksOnly = Math.floor(thisTimeIssuingQtyInUnits / packSize) * packSize;
                    thisTimeIssuingQtyInUnits = completePacksOnly;

                    // Check if after rounding we still have something to issue
                    if (thisTimeIssuingQtyInUnits <= 0) {
                        continue;
                    }
                }

                // Create minimal Stock entity from DTO for user stock validation only
                Stock stock = createStockFromDTO(stockDTO);

                if (!userStockController.isStockAvailable(stock, thisTimeIssuingQtyInUnits, getSessionController().getLoggedUser())) {
                    continue;
                }

                totalIssuedQtyInUnits += thisTimeIssuingQtyInUnits;

                // Create bill item using DTO data instead of entity traversal
                BillItem newBillItem = createBillItemFromStockDTO(
                        stockDTO, billItemInRequest, thisTimeIssuingQtyInUnits, packSize, getBillItems().size()
                );

                // Link user stock
                UserStock us = userStockController.saveUserStock(newBillItem, getSessionController().getLoggedUser(), usc);
                newBillItem.setTransUserStock(us);

                getBillItems().add(newBillItem);
                flagStockFound = true;
            }

            if (!flagStockFound) {
                createEmptyBillItem(billItemInRequest);
            }
        }
    }

    // =========================================================================
    // Draft Workflow: Save → Finalize → Approve for Issue for Requests
    // =========================================================================

    public boolean isDraftMode() {
        return draftMode;
    }

    public void setDraftMode(boolean draftMode) {
        this.draftMode = draftMode;
    }

    public boolean hasPendingIssueForDepartment() {
        Map<String, Object> params = new HashMap<>();
        params.put("bta", BillTypeAtomic.PHARMACY_ISSUE_PRE);
        params.put("dept", sessionController.getDepartment());
        params.put("checked", false);
        long count = getBillFacade().findLongByJpql(
                "SELECT COUNT(b) FROM Bill b WHERE b.retired=false "
                + "AND b.billTypeAtomic=:bta AND b.department=:dept AND b.checked=:checked",
                params);
        return count > 0;
    }

    /**
     * Loads a saved PHARMACY_ISSUE_PRE bill for editing (Finalize or Approve).
     *
     * The Finalize/Approve Issues recovery lists route through
     * {@code TransferIssueNativeSqlController.loadDraftNativeIssueForEditing(Bill)}, which
     * dispatches here for a draft that already carries persisted BillItem rows (an
     * entity-backed draft saved through {@link #saveDraftIssue()} before the native-SQL
     * workflow existed) rather than mishandling it on the native path (#23608).
     */
    public synchronized String loadDraftIssueForEditing(Bill draft) {
        makeNull();
        issuedBill = draft;
        draftMode = true;
        requestedBill = draft.getReferenceBill();
        Map<String, Object> params = new HashMap<>();
        params.put("bill", draft);
        billItems = getBillItemFacade().findByJpql(
                "SELECT bi FROM BillItem bi WHERE bi.bill=:bill AND bi.retired=false ORDER BY bi.searialNo",
                params);
        return "/pharmacy/pharmacy_transfer_issue?faces-redirect=true";
    }

    /**
     * Saves the current items as a PHARMACY_ISSUE_PRE bill without moving stock.
     */
    public void saveDraftIssue() {
        if (!isAuthorized("SAVE_DRAFT_ISSUE", "PharmacyIssueForRequestSave")) {
            return;
        }
        if (getIssuedBill().getToDepartment() == null) {
            JsfUtil.addErrorMessage("Please select a department to issue to");
            return;
        }
        if (getIssuedBill().getToStaff() == null) {
            JsfUtil.addErrorMessage("Please select a staff to issue to");
            return;
        }
        if (getBillItems() == null || getBillItems().isEmpty()) {
            JsfUtil.addErrorMessage("No items to save");
            return;
        }
        if (refuseIfRequestCancelled(requestedBill)) {
            return;
        }

        // Retire removed items on re-save
        if (getIssuedBill().getId() != null) {
            Map<String, Object> retireParams = new HashMap<>();
            retireParams.put("billId", getIssuedBill().getId());
            List<BillItem> persistedItems = getBillItemFacade().findByJpql(
                    "SELECT bi FROM BillItem bi WHERE bi.bill.id = :billId AND bi.retired = false",
                    retireParams);
            java.util.Set<Long> sessionIds = new java.util.HashSet<>();
            for (BillItem bi : getBillItems()) {
                if (bi.getId() != null) {
                    sessionIds.add(bi.getId());
                }
            }
            for (BillItem persisted : persistedItems) {
                if (!sessionIds.contains(persisted.getId())) {
                    persisted.setRetired(true);
                    persisted.setRetireComments("Removed during draft edit");
                    getBillItemFacade().edit(persisted);
                }
            }
        }

        getIssuedBill().setBillTypeAtomic(BillTypeAtomic.PHARMACY_ISSUE_PRE);
        getIssuedBill().setBillType(BillType.PharmacyTransferIssue);
        getIssuedBill().setInstitution(sessionController.getInstitution());
        getIssuedBill().setDepartment(sessionController.getDepartment());
        getIssuedBill().setFromInstitution(sessionController.getInstitution());
        getIssuedBill().setFromDepartment(sessionController.getDepartment());
        if (requestedBill != null) {
            getIssuedBill().setToInstitution(requestedBill.getFromInstitution());
            getIssuedBill().setToDepartment(requestedBill.getFromDepartment());
            getIssuedBill().setDepartmentType(requestedBill.getDepartmentType());
        }
        getIssuedBill().setCreater(sessionController.getLoggedUser());
        getIssuedBill().setCreatedAt(Calendar.getInstance().getTime());
        getIssuedBill().setCompleted(false);
        getIssuedBill().setChecked(false);

        saveBill();

        // Remove zero-qty items before persisting
        List<BillItem> nonZeroItems = new ArrayList<>();
        for (BillItem bi : getBillItems()) {
            if (bi.getPharmaceuticalBillItem() != null && bi.getPharmaceuticalBillItem().getQty() != 0.0) {
                nonZeroItems.add(bi);
            }
        }
        setBillItems(nonZeroItems);

        // Stamp after zero-qty removal so dropped lines cannot decide the type;
        // persisted by the final bill edit below.
        stampDepartmentTypeFromItemsIfMissing();

        for (BillItem bi : getBillItems()) {
            updateBillItemRateAndValue(bi);
            bi.setBill(getIssuedBill());
            bi.setCreatedAt(Calendar.getInstance().getTime());
            bi.setCreater(sessionController.getLoggedUser());
            if (bi.getId() == null) {
                getBillItemFacade().create(bi);
                if (bi.getPharmaceuticalBillItem() != null && bi.getPharmaceuticalBillItem().getId() == null) {
                    getPharmaceuticalBillItemFacade().create(bi.getPharmaceuticalBillItem());
                }
            } else {
                getBillItemFacade().edit(bi);
                if (bi.getPharmaceuticalBillItem() != null) {
                    getPharmaceuticalBillItemFacade().edit(bi.getPharmaceuticalBillItem());
                }
            }
            getBillItemFacade().edit(bi);
        }

        getIssuedBill().setBillItems(getBillItems());
        calculateBillTotalsForTransferIssue(getIssuedBill());
        getIssuedBill().setNetTotal(calculateBillNetTotal());
        getBillFacade().edit(getIssuedBill());

        // Release UserStock locks — stock is not yet committed
        userStockController.retiredAllUserStockContainer(sessionController.getLoggedUser());
        userStockContainer = null;
        userStockContainerRequestId = null;

        draftMode = true;
        JsfUtil.addSuccessMessage("Issue draft saved successfully.");
    }

    /**
     * Finalizes the current PHARMACY_ISSUE_PRE draft (sets completed=true).
     */
    public void finalizeDraftIssue() {
        if (!isAuthorized("FINALIZE_DRAFT_ISSUE", "PharmacyIssueForRequestFinalize")) {
            return;
        }
        if (getIssuedBill() == null || getIssuedBill().getId() == null) {
            JsfUtil.addErrorMessage("No draft to finalize. Please save first.");
            return;
        }
        Bill fresh = getBillFacade().findWithoutCache(getIssuedBill().getId());
        if (fresh == null || fresh.isRetired()) {
            JsfUtil.addErrorMessage("Draft bill not found.");
            return;
        }
        if (fresh.isCompleted()) {
            JsfUtil.addErrorMessage("This draft has already been finalized.");
            return;
        }
        if (refuseIfRequestCancelled(resolveTargetRequest(fresh))) {
            return;
        }
        if (!validateNoOverIssueAgainstLiveRemaining(loadDraftIssueItems(fresh))) {
            return;
        }
        fresh.setCompleted(true);
        fresh.setCompletedAt(new Date());
        fresh.setCompletedBy(sessionController.getLoggedUser());
        getBillFacade().edit(fresh);
        issuedBill = fresh;
        JsfUtil.addSuccessMessage("Issue draft finalized successfully.");
    }

    /**
     * Approves the PHARMACY_ISSUE_PRE draft: moves stock and converts to PHARMACY_ISSUE.
     */
    public synchronized void approveDraftIssue() {
        if (!renderedRequestMatches(postedRenderedRequestId(), requestBillIdForLockOfDraft())) {
            JsfUtil.addErrorMessage("The request changed in another tab. Open the request again.");
            return;
        }
        // Serialise users on the same transfer request: the live over-issue check and
        // every save below must run as one step (#26369). Finalize moves no stock, so
        // it keeps the early check only and takes no lock.
        Long lockedRequestId = requestBillIdForLockOfDraft();
        try (TransferIssueRequestLock.Hold hold = TransferIssueRequestLock.getInstance()
                .tryAcquire(lockedRequestId)) {
            if (hold == null) {
                JsfUtil.addErrorMessage("Another user is issuing this request. Try again.");
                return;
            }
            approveDraftIssueLocked(lockedRequestId);
        }
    }

    private Bill resolveTargetRequest(Bill draftBill) {
        if (draftBill != null) {
            if (draftBill.getBackwardReferenceBill() != null) {
                return draftBill.getBackwardReferenceBill();
            }
            if (draftBill.getReferenceBill() != null) {
                return draftBill.getReferenceBill();
            }
        }
        return requestedBill;
    }

    /**
     * Adds the issued bill to the in-memory forward list of the request. The list is the
     * inverse side, so nothing is saved here. Hardening, tracked under #26852: the request
     * bill is not saved by settle.
     */
    void linkIssuedBillToRequest() {
        getRequestedBill().getForwardReferenceBills().add(getIssuedBill());
    }

    private boolean refuseIfRequestCancelled(Bill req) {
        if (PharmacyBillSearch.isTransferRequestCancelledFresh(getBillFacade(), req)) {
            JsfUtil.addErrorMessage("This transfer request has been cancelled and cannot be issued.");
            if (userStockController != null) {
                if (userStockController.releaseForRefusedRequest(userStockContainer, userStockContainerRequestId,
                        req != null ? req.getId() : null, getSessionController().getLoggedUser())) {
                    userStockContainer = null;
                    userStockContainerRequestId = null;
                }
            }
            return true;
        }
        return false;
    }

    /**
     * Lock key for settle: the request bill id. Reads the field, never getRequestedBill(),
     * because that getter creates a new unsaved bill when the field is null.
     */
    private Long requestBillIdForLock() {
        return requestedBill != null ? requestedBill.getId() : null;
    }

    /**
     * Lock key for approve: the id of the draft's own request (its referenceBill),
     * falling back to the requestedBill field. Null-safe; creates nothing.
     */
    private Long requestBillIdForLockOfDraft() {
        Bill draft = issuedBill;
        if (draft != null && draft.getId() != null) {
            Bill loaded = getBillFacade().find(draft.getId());
            if (loaded != null && loaded.getReferenceBill() != null
                    && loaded.getReferenceBill().getId() != null) {
                return loaded.getReferenceBill().getId();
            }
        }
        return requestBillIdForLock();
    }

    private void approveDraftIssueLocked(Long lockedRequestId) {
        if (!isAuthorized("APPROVE_DRAFT_ISSUE", "PharmacyIssueForRequestApprove")) {
            return;
        }
        if (getIssuedBill() == null || getIssuedBill().getId() == null) {
            JsfUtil.addErrorMessage("No finalized draft to approve.");
            return;
        }

        // Concurrency guard: reload and check checked flag before doing anything
        Bill fresh = getBillFacade().findWithoutCache(getIssuedBill().getId());
        if (fresh == null || fresh.isRetired()) {
            JsfUtil.addErrorMessage("Draft bill not found.");
            return;
        }
        if (lockedRequestId != null && (fresh.getReferenceBill() == null
                || !lockedRequestId.equals(fresh.getReferenceBill().getId()))) {
            JsfUtil.addErrorMessage("The request changed while waiting. Open the request again.");
            return;
        }
        if (!fresh.isCompleted()) {
            JsfUtil.addErrorMessage("This draft must be finalized before it can be approved.");
            return;
        }
        if (fresh.isChecked()) {
            JsfUtil.addErrorMessage("This draft has already been approved.");
            return;
        }
        if (refuseIfRequestCancelled(resolveTargetRequest(fresh))) {
            return;
        }

        // Over-issue guard before anything is persisted (checked flag, stock, remaining qty).
        // The lock held by approveDraftIssue() keeps the live remaining qty stable until the
        // approve transaction commits, so no second check is needed inside the service.
        if (!validateNoOverIssueAgainstLiveRemaining(loadDraftIssueItems(fresh))) {
            return;
        }

        // Live stock pre-check before any number is drawn (#26368). Read-only, no new lock:
        // the stripe lock above is already held. The service keeps its own deductFromStock
        // check as the real guard.
        if (!draftStockIsEnoughLive(loadDraftIssueItems(fresh))) {
            return;
        }

        // Draw the bill numbers first: the counters commit on their own, outside the approve
        // transaction, so a rolled-back approve may leave a gap but never repeats a number (#26389).
        String deptId;
        if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Department Code + Institution Code + Year + Yearly Number", false)) {
            deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixDeptInsYearCount(
                    sessionController.getDepartment(), BillTypeAtomic.PHARMACY_ISSUE);
        } else if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Institution Code + Department Code + Year + Yearly Number", false)) {
            deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixInsDeptYearCount(
                    sessionController.getDepartment(), BillTypeAtomic.PHARMACY_ISSUE);
        } else if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Institution Code + Year + Yearly Number", false)) {
            deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(
                    sessionController.getDepartment(), BillTypeAtomic.PHARMACY_ISSUE);
        } else if (sessionController.getApplicationPreference().isDepNumGenFromToDepartment()) {
            deptId = getBillNumberBean().departmentBillNumberGenerator(sessionController.getDepartment(),
                    fresh.getToDepartment(), BillType.PharmacyTransferIssue, BillClassType.BilledBill, BillNumberSuffix.PHTI);
        } else {
            deptId = getBillNumberBean().institutionBillNumberGenerator(sessionController.getDepartment(),
                    BillType.PharmacyTransferIssue, BillClassType.BilledBill, BillNumberSuffix.PHTI);
        }

        String insId;
        if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Institution Code + Year + Yearly Number", false)) {
            insId = deptId; // Same number as deptId: do not consume the yearly counter twice
        } else if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Department Code + Institution Code + Year + Yearly Number", false)) {
            insId = deptId;
        } else {
            insId = getBillNumberBean().institutionBillNumberGenerator(sessionController.getInstitution(),
                    BillType.PharmacyTransferIssue, BillClassType.BilledBill, BillNumberSuffix.PHTI);
        }

        final Long draftId = fresh.getId();
        // The draft's own request (the lock key), not the session field: another tab
        // can point requestedBill at a different request (#26389).
        final Long requestId = lockedRequestId;
        final com.divudi.core.entity.WebUser approver = sessionController.getLoggedUser();
        final com.divudi.core.entity.Department issuingDepartment = sessionController.getDepartment();
        final String finalDeptId = deptId;
        final String finalInsId = insId;
        TransferIssueDraftApproveService.Result result;
        try {
            // One transaction for every write: checked flag, stock, request lines,
            // totals, request reference. A failure rolls all of it back (#26389).
            result = pharmacyBean.runStockSave(() -> transferIssueDraftApproveService.approve(
                    draftId, lockedRequestId, requestId, approver, issuingDepartment, finalDeptId, finalInsId));
        } catch (TransferIssueDraftApproveException e) {
            JsfUtil.addErrorMessage(e.getMessage());
            return;
        } catch (RuntimeException e) {
            // Includes EJBException: the container rolled the approve back.
            LOGGER.log(Level.SEVERE, "Draft transfer issue approve failed and was rolled back", e);
            JsfUtil.addErrorMessage("Approve failed. Nothing was saved. Try again.");
            return;
        }
        fresh = result.getBill();
        List<BillItem> freshItems = result.getBillItems();

        Long approvedRequestId = fresh.getReferenceBill() != null ? fresh.getReferenceBill().getId() : requestId;
        if (requestedBill != null && requestedBill.getId() != null
                && requestedBill.getId().equals(approvedRequestId)) {
            if (requestedBill.getForwardReferenceBills() != null
                    && !requestedBill.getForwardReferenceBills().contains(fresh)) {
                requestedBill.getForwardReferenceBills().add(fresh);
            }
            if (result.isRequestFullyIssued()) {
                requestedBill.setFullyIssued(true);
            }
        }

        billItems = freshItems;
        issuedBill = fresh;
        printPreview = true;
        JsfUtil.addSuccessMessage("Issue approved successfully. Bill number: " + deptId);
    }

    /**
     * Cancels a saved/finalized PHARMACY_ISSUE_PRE draft (retires it before approval).
     *
     * The Finalize Issues recovery list's Cancel button routes through
     * {@code TransferIssueNativeSqlController.cancelPendingNativeIssueDraft(Bill)}, which
     * dispatches here (after {@code setIssuedBill(draft)}) for an entity-backed draft so its
     * persisted BillItem rows are retired too, not just the bill header (#23608).
     */
    public void cancelPendingIssue() {
        if (!isAuthorized("CANCEL_PENDING_ISSUE", "PharmacyTransferIssueCancel")) {
            return;
        }
        if (getIssuedBill() == null || getIssuedBill().getId() == null) {
            JsfUtil.addErrorMessage("No draft to cancel.");
            return;
        }
        Bill fresh = getBillFacade().findWithoutCache(getIssuedBill().getId());
        if (fresh == null) {
            JsfUtil.addErrorMessage("Draft bill not found.");
            return;
        }
        if (fresh.isChecked()) {
            JsfUtil.addErrorMessage("Approved issues cannot be cancelled.");
            return;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("bill", fresh);
        List<BillItem> items = getBillItemFacade().findByJpql(
                "SELECT bi FROM BillItem bi WHERE bi.bill=:bill AND bi.retired=false", params);
        for (BillItem bi : items) {
            bi.setRetired(true);
            bi.setRetireComments("Issue draft cancelled");
            getBillItemFacade().edit(bi);
        }
        fresh.setRetired(true);
        fresh.setRetireComments("Issue draft cancelled by " + sessionController.getLoggedUser().getWebUserPerson().getName());
        getBillFacade().edit(fresh);
        makeNull();
        JsfUtil.addSuccessMessage("Issue draft cancelled.");
    }

    /**
     * Aggregates requested qty per Stock row across ALL lines in this settle()
     * call and validates each Stock's live DB quantity can cover the combined
     * total - not just each line checked independently against the same
     * stale-relative-to-each-other snapshot. Closes the gap where two lines
     * drawing from the same batch each pass an individual check but together
     * exceed what is available (#22938: this is what let bill TI/COOP/26/000488
     * persist a 141-unit line against a batch that only had 140 in stock).
     *
     * Runs entirely before any Bill/BillItem/PharmaceuticalBillItem is
     * created, so on failure there is nothing to roll back - just an error
     * message. A concurrent transaction consuming stock in the tiny window
     * between this check and the per-item deductFromStock() calls further
     * down is still possible (true TOCTOU); that residual race is handled by
     * logging a reconciliation alert rather than attempting a multi-entity
     * rollback (Bill/BillItem/PharmaceuticalBillItem/Stock/StockHistory/
     * StaffStock/originalOrderItem) after the fact.
     *
     * @return null if all stock is sufficient, otherwise a user-facing error message
     */
    private String findInsufficientStockError() {
        Map<Long, Double> requestedByStockId = new HashMap<>();
        Map<Long, String> itemNameByStockId = new HashMap<>();
        for (BillItem bi : getBillItems()) {
            PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItem();
            if (pbi == null || pbi.getStock() == null || pbi.getStock().getId() == null) {
                continue;
            }
            Long stockId = pbi.getStock().getId();
            double qty = Math.abs(pbi.getQty());
            requestedByStockId.merge(stockId, qty, Double::sum);
            itemNameByStockId.putIfAbsent(stockId,
                    bi.getItem() != null ? bi.getItem().getName() : "one of the items");
        }
        for (Map.Entry<Long, Double> entry : requestedByStockId.entrySet()) {
            Stock liveStock = stockFacade.find(entry.getKey());
            if (liveStock == null || liveStock.getStock() < entry.getValue()) {
                double available = liveStock == null ? 0.0 : liveStock.getStock();
                return "Insufficient stock to issue " + itemNameByStockId.get(entry.getKey())
                        + " (requested " + entry.getValue() + ", available " + available + "). "
                        + "Stock levels may have changed since this page was loaded. "
                        + "Please refresh and try again.";
            }
        }
        return null;
    }

    /**
     * Last-resort handler for the residual TOCTOU race: findInsufficientStockError()
     * passed, but a concurrent transaction consumed the same stock before this
     * item's deductFromStock() ran. By this point the current item's Bill/
     * BillItem/PharmaceuticalBillItem (and possibly earlier items' full stock
     * movements) are already committed, so a clean rollback is not attempted -
     * log loudly for manual reconciliation via BillDataCorrectionApi/
     * PharmacyAdjustmentApi (the same tools used for #22938) instead of
     * silently continuing.
     */
    private void logResidualStockRace(BillItem failedItem) {
        Bill bill = getIssuedBill();
        String itemName = failedItem != null && failedItem.getItem() != null
                ? failedItem.getItem().getName() : "unknown item";
        LOGGER.log(Level.SEVERE,
                "Transfer Issue settle() stock race: bill {0} (billItem {1}) failed deductFromStock "
                + "after passing the pre-loop aggregate stock check - concurrent stock consumption "
                + "during settle(). Needs manual reconciliation (see #22938). Item: {2}",
                new Object[]{bill != null ? bill.getId() : null,
                    failedItem != null ? failedItem.getId() : null, itemName});
        JsfUtil.addErrorMessage("Insufficient stock to issue " + itemName + " - stock changed while this "
                + "transfer was being processed. This has been logged for review. Some earlier items in "
                + "this transfer may have already been issued; please check the transfer before retrying.");
    }

    public synchronized void settle() {
        if (!renderedRequestMatches(postedRenderedRequestId(), requestBillIdForLock())) {
            JsfUtil.addErrorMessage("The request changed in another tab. Open the request again.");
            return;
        }
        // Same lock as approveDraftIssue(): the live over-issue check, the stock moves
        // and the remaining-quantity updates must not interleave with another user on
        // the same request (#26369). The bill number is made inside, after the check.
        Long lockedRequestId = requestBillIdForLock();
        try (TransferIssueRequestLock.Hold hold = TransferIssueRequestLock.getInstance()
                .tryAcquire(lockedRequestId)) {
            if (hold == null) {
                JsfUtil.addErrorMessage("Another user is issuing this request. Try again.");
                return;
            }
            settleLocked(lockedRequestId);
        }
    }

    /**
     * Id of the request this bean holds now. The page posts it back as the request
     * parameter "renderedRequestId" on the Issue and Approve buttons. Creates nothing.
     */
    public Long getRenderedRequestId() {
        return requestBillIdForLock();
    }

    private String postedRenderedRequestId() {
        javax.faces.context.FacesContext fc = javax.faces.context.FacesContext.getCurrentInstance();
        if (fc == null) {
            return null;
        }
        return fc.getExternalContext().getRequestParameterMap().get("renderedRequestId");
    }

    /**
     * True when the request id the page was rendered for equals the id the bean holds now.
     * A missing, unparsable or different id fails. Pure, so it can be unit tested (#26369).
     */
    static boolean renderedRequestMatches(String posted, Long current) {
        if (posted == null || current == null) {
            return false;
        }
        try {
            return current.equals(Long.valueOf(posted.trim()));
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * True when the request in memory is the one the lock was taken for: the requested bill
     * id equals the locked id and every line that points at a request line belongs to that
     * request. Lines with no request line are skipped. Pure, so it can be unit tested (#26369).
     */
    static boolean requestMatchesLock(Long lockedRequestId, Bill requested, List<BillItem> lines) {
        if (lockedRequestId == null || requested == null
                || !lockedRequestId.equals(requested.getId())) {
            return false;
        }
        if (lines == null) {
            return true;
        }
        for (BillItem line : lines) {
            if (line == null || line.getReferanceBillItem() == null) {
                continue;
            }
            Bill owner = line.getReferanceBillItem().getBill();
            if (owner == null || !lockedRequestId.equals(owner.getId())) {
                return false;
            }
        }
        return true;
    }

    private void settleLocked(Long lockedRequestId) {
        if (!requestMatchesLock(lockedRequestId, requestedBill, billItems)) {
            JsfUtil.addErrorMessage("The request changed while waiting. Open the request again.");
            return;
        }
        if (!isAuthorized("SETTLE_ISSUE", "PharmacyIssueForRequestFinalize")) {
            return;
        }
        if (getIssuedBill() != null && getIssuedBill().getId() != null) {
            JsfUtil.addErrorMessage("This bill has already been saved.");
            return;
        }
        if (getIssuedBill().getToDepartment() == null) {
            JsfUtil.addErrorMessage("Please Select Department to Issue");
            return;
        }
        if (getIssuedBill().getToStaff() == null) {
            JsfUtil.addErrorMessage("Please Select Staff");
            return;
        }
        if (getBillItems() == null || getBillItems().isEmpty()) {
            JsfUtil.addErrorMessage("No Bill Items are added to Transfer");
            return;
        }
        if (refuseIfRequestCancelled(requestedBill)) {
            return;
        }
        // Live stock check: fetch current DB values for every item before committing anything.
        // The in-memory Stock object was captured at page-load time and may be stale — a retail
        // sale or concurrent issue after page load will not be reflected in it.
        for (BillItem bi : getBillItems()) {
            // Single source of truth for the issued quantity (#21266 RC6): the
            // user-entered qty lives in BillItemFinanceDetails.quantity, but the
            // stock movement below uses pbi.qty - which still holds the REQUESTED
            // qty from item generation if a UI edit did not sync it. Stock then
            // moved by the requested qty while updateBillItemRateAndValue()
            // rewrote the persisted line to the user-entered qty AFTER the stock
            // ops (pbi 4912145, 2026-05-20: stock moved 2, line said 1). Sync
            // pbi/billItem qty from the user-entered value BEFORE validating or
            // moving any stock, keeping the positive pre-settle sign convention.
            syncStockQtyFromUserEnteredQty(bi);
            PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItem();
            if (pbi == null) {
                // createEmptyBillItem() leaves pharmaceuticalBillItem unset when no stock
                // was available at generation time - nothing to validate or settle for it.
                continue;
            }
            if (pbi.getItemBatch() == null) {
                if (pbi.getQty() > 0) {
                    String name = bi.getItem() != null ? bi.getItem().getName() : "An item";
                    JsfUtil.addErrorMessage(name + " is not available in the stock.");
                    return;
                }
            }

            double remainingQty = getRemainingQuantityForItem(bi.getReferanceBillItem());
            double issuingQty = bi.getBillItemFinanceDetails().getQuantity() != null
                    ? bi.getBillItemFinanceDetails().getQuantity().doubleValue() : 0.0;
            if (issuingQty > remainingQty) {
                String name = bi.getItem() != null ? bi.getItem().getName() : "one of the items";
                JsfUtil.addErrorMessage("Issued quantity (" + issuingQty + ") is higher than remaining "
                        + "requested quantity (" + remainingQty + ") for " + name + ".");
                return;
            }
        }

        //Remove Zero Qty Item
        List<BillItem> billItemList = new ArrayList<>();
        for (BillItem bi : getBillItems()) {
            if (bi.getPharmaceuticalBillItem() != null && bi.getPharmaceuticalBillItem().getQty() != 0.0) {
                billItemList.add(bi);
            }
        }

        //Replase the billItem with out Zero Qty Item
        setBillItems(billItemList);

        if (getBillItems() == null || getBillItems().isEmpty()) {
            JsfUtil.addErrorMessage("No Bill Items are added to Transfer");
            return;
        }

        // Aggregate stock check across all lines in this settle() call, run last
        // (right before any persistence) so it reflects exactly what is about to
        // be issued. Catches two-or-more lines drawing from the same Stock row
        // that would each pass an individual per-line check but together exceed
        // what is available (#22938).
        String stockError = findInsufficientStockError();
        if (stockError != null) {
            JsfUtil.addErrorMessage(stockError);
            return;
        }

        // Over-issue guard: sum all lines per requested item and compare with the LIVE
        // remaining qty in the database. The per-line check above uses a value read at
        // page load, so it cannot see other lines of the same item or a later issue.
        if (!validateNoOverIssueAgainstLiveRemaining(getBillItems())) {
            return;
        }

        if (getIssuedBill().getDepartmentType() == null && getRequestedBill() != null) {
            getIssuedBill().setDepartmentType(getRequestedBill().getDepartmentType());
        }
        stampDepartmentTypeFromItemsIfMissing();

        saveBill();
        for (BillItem billItemsInIssue : getBillItems()) {
            BillItem originalOrderItem = billItemsInIssue.getReferanceBillItem();
            billItemsInIssue.getPharmaceuticalBillItem().setQty(0 - Math.abs(billItemsInIssue.getPharmaceuticalBillItem().getQty()));
            if (billItemsInIssue.getQty() == 0.0 || billItemsInIssue.getItem() instanceof Vmpp || billItemsInIssue.getItem() instanceof Vmp) {
                continue;
            }

            billItemsInIssue.setBill(getIssuedBill());
            billItemsInIssue.setCreatedAt(Calendar.getInstance().getTime());
            billItemsInIssue.setCreater(getSessionController().getLoggedUser());
            billItemsInIssue.setPharmaceuticalBillItem(billItemsInIssue.getPharmaceuticalBillItem());

            PharmaceuticalBillItem tmpPh = billItemsInIssue.getPharmaceuticalBillItem();
            billItemsInIssue.setPharmaceuticalBillItem(null);

            if (billItemsInIssue.getId() == null) {
                getBillItemFacade().create(billItemsInIssue);
            }

            if (tmpPh.getId() == null) {
                getPharmaceuticalBillItemFacade().create(tmpPh);
            }

            billItemsInIssue.setPharmaceuticalBillItem(tmpPh);
            getBillItemFacade().edit(billItemsInIssue);

            //Remove Department Stock
            boolean returnFlag = pharmacyBean.deductFromStock(billItemsInIssue.getPharmaceuticalBillItem().getStock(),
                    Math.abs(billItemsInIssue.getPharmaceuticalBillItem().getQty()),
                    billItemsInIssue.getPharmaceuticalBillItem(),
                    getSessionController().getDepartment());
            if (returnFlag) {

                //Addinng Staff
                Stock staffStock = pharmacyBean.addToStock(billItemsInIssue.getPharmaceuticalBillItem(),
                        Math.abs(billItemsInIssue.getPharmaceuticalBillItem().getQty()), getIssuedBill().getToStaff());

                billItemsInIssue.getPharmaceuticalBillItem().setStaffStock(staffStock);

                originalOrderItem = billItemFacade.findWithoutCache(originalOrderItem.getId());

                // Null-safe handling for issuedPhamaceuticalItemQty to prevent NPE
                Double currentIssued = originalOrderItem.getIssuedPhamaceuticalItemQty();
                double currentIssuedValue = (currentIssued != null) ? currentIssued : 0.0;

                // DEBUG: Check for sign issue in remaining quantity calculation
                BigDecimal userEnteredQtyBD = billItemsInIssue.getBillItemFinanceDetails().getQuantity();
                Double userEnteredQty = (userEnteredQtyBD != null) ? userEnteredQtyBD.doubleValue() : null;

                // FIX: Use user-entered quantity from BIFD instead of billItem.qty for accurate remaining calculation
                double issuedQtyThisTime = (userEnteredQty != null) ? Math.abs(userEnteredQty) : Math.abs(billItemsInIssue.getQty());

                originalOrderItem.setIssuedPhamaceuticalItemQty(currentIssuedValue + issuedQtyThisTime);
                // Update remaining quantity to track what's left to issue
                Double remainingQty = originalOrderItem.getRemainingQty();
                double currentRemaining = (remainingQty != null) ? remainingQty : originalOrderItem.getQty();
                double newRemaining = currentRemaining - issuedQtyThisTime;



                originalOrderItem.setRemainingQty(newRemaining);

                billItemFacade.editAndCommit(originalOrderItem);

                getBillItemFacade().edit(billItemsInIssue);
                getBillItemFacade().edit(originalOrderItem);
            } else {
                // findInsufficientStockError() already validated aggregate stock for
                // this whole settle() call before any persistence started - reaching
                // here means a concurrent transaction consumed the same stock in the
                // narrow window since that check. deductFromStock() did NOT move any
                // stock or write StockHistory for this item. This BillItem/
                // PharmaceuticalBillItem is already committed, and earlier items in
                // this loop may have already moved real stock, so a clean rollback
                // is not attempted here - log for manual reconciliation instead of
                // silently keeping a phantom line (#22938).
                logResidualStockRace(billItemsInIssue);
                return;
            }

            getPharmaceuticalBillItemFacade().edit(billItemsInIssue.getPharmaceuticalBillItem());

            getIssuedBill().getBillItems().add(billItemsInIssue);
        }

        // Calculate bill totals BEFORE persisting to ensure qty is negative
        calculateBillTotalsForTransferIssue(getIssuedBill());

        getIssuedBill().getBillItems().forEach(this::updateBillItemRateAndValueAndSave);

        // Handle Department ID generation
        String deptId;
        if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Department Code + Institution Code + Year + Yearly Number", false)) {
            deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixDeptInsYearCount(
                    sessionController.getDepartment(), BillTypeAtomic.PHARMACY_ISSUE);
        } else if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Institution Code + Department Code + Year + Yearly Number", false)) {
            deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixInsDeptYearCount(
                    sessionController.getDepartment(), BillTypeAtomic.PHARMACY_ISSUE);
        } else if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Institution Code + Year + Yearly Number", false)) {
            deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(
                    sessionController.getDepartment(), BillTypeAtomic.PHARMACY_ISSUE);
        } else {
            // Use existing method for backward compatibility
            if (getSessionController().getApplicationPreference().isDepNumGenFromToDepartment()) {
                deptId = getBillNumberBean().departmentBillNumberGenerator(getSessionController().getDepartment(), getIssuedBill().getToDepartment(), BillType.PharmacyTransferIssue, BillClassType.BilledBill, BillNumberSuffix.PHTI);
            } else {
                deptId = getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), BillType.PharmacyTransferIssue, BillClassType.BilledBill, BillNumberSuffix.PHTI);
            }
        }

        // Handle Institution ID generation
        String insId;
        if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Institution Code + Year + Yearly Number", false)) {
            insId = deptId; // Same number as deptId: do not consume the yearly counter twice
        } else {
            // Check if department strategy is enabled
            if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Department Code + Institution Code + Year + Yearly Number", false)) {
                insId = deptId; // Use same number as department to avoid consuming counter twice
            } else {
                // Use existing method for backward compatibility
                insId = getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), BillType.PharmacyTransferIssue, BillClassType.BilledBill, BillNumberSuffix.PHTI);
            }
        }
        getIssuedBill().setInsId(insId);
        getIssuedBill().setDeptId(deptId);

        getIssuedBill().setInstitution(getSessionController().getInstitution());
        getIssuedBill().setDepartment(getSessionController().getDepartment());

        getIssuedBill().setFromInstitution(getSessionController().getInstitution());
        getIssuedBill().setFromDepartment(getSessionController().getDepartment());

        getIssuedBill().setToInstitution(getRequestedBill().getFromInstitution());
        getIssuedBill().setToDepartment(getRequestedBill().getFromDepartment());

        getIssuedBill().setCreater(getSessionController().getLoggedUser());
        getIssuedBill().setCreatedAt(Calendar.getInstance().getTime());

        getIssuedBill().setNetTotal(calculateBillNetTotal());

        getIssuedBill().setBackwardReferenceBill(getRequestedBill());
        getIssuedBill().setBillTypeAtomic(BillTypeAtomic.PHARMACY_ISSUE);

        // Don't call edit() here - bill was already created in saveBill()
        // Calling edit/merge again can create a duplicate bill
        // getBillFacade().edit(getIssuedBill());
        createBillFinancialDetailsForPharmacyTransferIssueBill(getIssuedBill());
        // calculateBillTotalsForTransferIssue was already called before persistence at line 511

        //Update ReferenceBill
        //     getRequestedBill().setReferenceBill(getIssuedBill());
        linkIssuedBillToRequest();

        Bill b = getBillFacade().find(getIssuedBill().getId());
        userStockController.retiredAllUserStockContainer(getSessionController().getLoggedUser());

        issuedBill = b;

        // Check if Transfer Request is fully issued and update fullyIssued status
        if (getRequestedBill() != null && !getRequestedBill().isFullyIssued()) {
            // Refresh the requested bill with latest data from database to ensure accurate remainingQty values
            Bill freshRequestedBill = getBillFacade().findWithoutCache(getRequestedBill().getId());
            if (isFullyIssued(freshRequestedBill)) {
                freshRequestedBill.setFullyIssued(true);
                freshRequestedBill.setFullyIssuedAt(new Date());
                freshRequestedBill.setFullyIssuedBy(getSessionController().getLoggedUser());
                getBillFacade().edit(freshRequestedBill);
                // Update the local reference as well
                getRequestedBill().setFullyIssued(true);
                getRequestedBill().setFullyIssuedAt(freshRequestedBill.getFullyIssuedAt());
                getRequestedBill().setFullyIssuedBy(freshRequestedBill.getFullyIssuedBy());
            } else {
            }
        }

        printPreview = true;

    }

    /**
     * Copies the user-entered quantity (BillItemFinanceDetails.quantity, in
     * packs) onto the fields the settle stock operations read - pbi.qty (units),
     * pbi.qtyPacks and billItem.qty (packs) - so the quantity that moves stock
     * is always the quantity that gets persisted (#21266 RC6). Values are set
     * POSITIVE to match the pre-settle convention expected by the validation
     * and zero-removal checks; settle() negates them later. Lines without
     * finance details or a quantity are left untouched (conservative fallback).
     */
    private void syncStockQtyFromUserEnteredQty(BillItem bi) {
        if (bi == null || bi.getPharmaceuticalBillItem() == null) {
            return;
        }
        BillItemFinanceDetails f = bi.getBillItemFinanceDetails();
        if (f == null || f.getQuantity() == null) {
            return;
        }
        double packs = Math.abs(f.getQuantity().doubleValue());
        double unitsPerPack = (f.getUnitsPerPack() != null && f.getUnitsPerPack().compareTo(BigDecimal.ZERO) > 0)
                ? f.getUnitsPerPack().doubleValue() : 1.0;
        bi.getPharmaceuticalBillItem().setQty(packs * unitsPerPack);
        bi.getPharmaceuticalBillItem().setQtyPacks(packs);
        bi.setQty(packs);
    }

    private void updateBillItemRateAndValue(BillItem b) {
        BillItemFinanceDetails f = b.getBillItemFinanceDetails();
        double rate = b.getBillItemFinanceDetails().getLineGrossRate().doubleValue();

        // Use the user's input quantity from BillItemFinanceDetails instead of pre-calculated values
        BigDecimal userInputQtyInPacks = f.getQuantity() != null ? f.getQuantity().abs() : BigDecimal.ZERO;

        b.setRate(rate);
        b.setNetRate(rate);
        // Money movement (revenue) must be positive - use user input quantity
        b.setNetValue(rate * userInputQtyInPacks.doubleValue());
        b.setGrossValue(rate * userInputQtyInPacks.doubleValue());

        // Calculate units based on user input and pack size
        BigDecimal unitsPerPack = f.getUnitsPerPack() != null ? f.getUnitsPerPack() : BigDecimal.ONE;
        BigDecimal userInputQtyInUnits = userInputQtyInPacks.multiply(unitsPerPack);

        BigDecimal qtyInUnits = userInputQtyInUnits;
        BigDecimal qtyInPacks = userInputQtyInPacks;
        BigDecimal rateBig = BigDecimal.valueOf(rate);

        // Set unitsPerPack from the PharmaceuticalBillItem/DTO before computing pack rates
        if (f.getUnitsPerPack() == null || f.getUnitsPerPack().compareTo(BigDecimal.ZERO) == 0) {
            if (b.getItem() instanceof Ampp) {
                f.setUnitsPerPack(BigDecimal.valueOf(b.getItem().getDblValue()));
            } else {
                f.setUnitsPerPack(BigDecimal.ONE);
            }
        }

        // Don't override user input - preserve the quantity from BillItemFinanceDetails
        // The user input is already stored in qtyInPacks and qtyInUnits variables

        f.setLineGrossRate(rateBig);
        f.setLineNetRate(rateBig);
        // Money totals should be positive - use user input quantity
        f.setLineGrossTotal(rateBig.multiply(qtyInPacks));
        f.setLineNetTotal(rateBig.multiply(qtyInPacks));

        // Cost/purchase valuations should be negative for transfer out
        if (b.getPharmaceuticalBillItem() != null && b.getPharmaceuticalBillItem().getItemBatch() != null) {
            ItemBatch batch = b.getPharmaceuticalBillItem().getItemBatch();
            BigDecimal costRate = BigDecimal.valueOf(batch.getCostRate());
            f.setCostRate(costRate);
            f.setLineCostRate(costRate);
            f.setLineCost(BigDecimal.ZERO.subtract(costRate.multiply(qtyInUnits)));
            f.setTotalCostRate(costRate);
            f.setTotalCost(BigDecimal.ZERO.subtract(costRate.multiply(qtyInUnits)));
            // Ensure purchaseRate is present on finance details
            if (f.getPurchaseRate() == null) {
                f.setPurchaseRate(BigDecimal.valueOf(batch.getPurcahseRate()));
            }
            // Recompute valuation fields from the user-entered quantity. They are
            // set at item-generation time from the REQUESTED qty and were never
            // updated when the user changed the issuing qty (#21266 RC6:
            // valueAtPurchaseRate stayed 990 = 2 x 495 while the line qty became
            // 1). Negative sign for stock out (#23071), matching
            // TransferIssueController / TransferIssueDirectController.
            BigDecimal absQtyInUnits = qtyInUnits.abs();
            f.setValueAtPurchaseRate(BigDecimal.ZERO.subtract(BigDecimal.valueOf(batch.getPurcahseRate()).multiply(absQtyInUnits)));
            f.setValueAtRetailRate(BigDecimal.ZERO.subtract(BigDecimal.valueOf(batch.getRetailsaleRate()).multiply(absQtyInUnits)));
            f.setValueAtCostRate(BigDecimal.ZERO.subtract(costRate.multiply(absQtyInUnits)));
        } else {
            f.setLineCostRate(BigDecimal.ZERO);
            f.setLineCost(BigDecimal.ZERO);
            f.setTotalCostRate(BigDecimal.ZERO);
            f.setTotalCost(BigDecimal.ZERO);
        }

        // Ensure base fields exist
        f.setGrossRate(rateBig);

        // Quantity by units should be negative (stock out)
        f.setQuantityByUnits(BigDecimal.ZERO.subtract(qtyInUnits));
        f.setTotalQuantityByUnits(BigDecimal.ZERO.subtract(qtyInUnits));

        // Update PharmaceuticalBillItem quantities to match user input
        if (b.getPharmaceuticalBillItem() != null) {
            // Set negative quantities for issue (stock out)
            b.getPharmaceuticalBillItem().setQty(-qtyInUnits.doubleValue());
            b.getPharmaceuticalBillItem().setQtyPacks(-qtyInPacks.doubleValue());
        }

        // Update BillItem quantity to match user input (negative for issue)
        b.setQty(-qtyInPacks.doubleValue());

        // Update BillItemFinanceDetails quantity to be negative (stock out)
        f.setQuantity(BigDecimal.ZERO.subtract(qtyInPacks));
        f.setTotalQuantity(BigDecimal.ZERO.subtract(qtyInPacks)); // same sign as quantity (#27031)
    }

    private void updateBillItemRateAndValueAndSave(BillItem b) {
        updateBillItemRateAndValue(b);
        billItemFacade.edit(b);
    }

    private double calculateBillNetTotal() {
        double value = 0;
        int serialNo = 0;
        for (BillItem b : getIssuedBill().getBillItems()) {
            double rate = b.getBillItemFinanceDetails().getLineGrossRate().doubleValue();
            // Use user-entered quantity from BillItemFinanceDetails instead of BillItem.qty
            // This ensures we use the actual issued quantity (e.g., 5) not the requested quantity (e.g., 10)
            BigDecimal userEnteredQty = b.getBillItemFinanceDetails().getQuantity();
            double qtyToUse = (userEnteredQty != null) ? Math.abs(userEnteredQty.doubleValue()) : Math.abs(b.getQty());
            value += rate * qtyToUse;
            b.setSearialNo(serialNo++);
        }
        return value;
    }

    /**
     * Creates bill financial details for pharmacy transfer issue bills.
     * Follows the same pattern as Direct Issue to ensure correct negative values for stock out.
     *
     * @param bill The transfer issue bill
     */
    private void createBillFinancialDetailsForPharmacyTransferIssueBill(Bill bill) {
        if (bill == null) {
            return;
        }

        if (bill.getBillFinanceDetails() == null) {
            bill.setBillFinanceDetails(new BillFinanceDetails());
        }

        Double billValueAtRetailRate = 0.0;
        Double billValueAtPurchaseRate = 0.0;
        Double billValueAtCostRate = 0.0;

        for (BillItem bi : bill.getBillItems()) {
            if (bi == null || bi.getPharmaceuticalBillItem() == null) {
                continue;
            }

            PharmaceuticalBillItem pbi = bi.getPharmaceuticalBillItem();
            if (pbi.getItemBatch() == null) {
                continue;
            }

            Double quantityInUnits = pbi.getQty();
            Double retailRatePerUnit = pbi.getItemBatch().getRetailsaleRate();
            Double purchaseRatePerUnit = pbi.getItemBatch().getPurcahseRate();
            Double costRatePerUnit = pbi.getItemBatch().getCostRate();

            // Multiply by quantity (which is already negative for stock out)
            // This ensures values are negative
            double billItemRetailValue = retailRatePerUnit * quantityInUnits;
            double billItemPurchaseValue = purchaseRatePerUnit * quantityInUnits;
            double billItemCostValue = costRatePerUnit * quantityInUnits;

            billValueAtRetailRate += billItemRetailValue;
            billValueAtPurchaseRate += billItemPurchaseValue;
            billValueAtCostRate += billItemCostValue;
        }

        bill.getBillFinanceDetails().setTotalRetailSaleValue(BigDecimal.valueOf(billValueAtRetailRate));
        bill.getBillFinanceDetails().setTotalPurchaseValue(BigDecimal.valueOf(billValueAtPurchaseRate));
        bill.getBillFinanceDetails().setTotalCostValue(BigDecimal.valueOf(billValueAtCostRate));

        getBillFacade().edit(bill);
    }

    /**
     * Calculates bill totals for transfer issue.
     * For transfer issue (stock goes out):
     * - Bill revenue (netTotal, grossTotal) is POSITIVE (issuing dept receives money/value)
     * - BillItem qty is NEGATIVE (stock goes out)
     * - BillItem netValue is POSITIVE (revenue received)
     *
     * @param bill The transfer issue bill
     */
    private void calculateBillTotalsForTransferIssue(Bill bill) {
        if (bill == null || bill.getBillItems() == null) {
            return;
        }

        BigDecimal grossTotal = BigDecimal.ZERO;
        BigDecimal netTotal = BigDecimal.ZERO;
        BigDecimal lineGrossTotal = BigDecimal.ZERO;
        BigDecimal lineNetTotal = BigDecimal.ZERO;

        int serialNo = 1;

        for (BillItem bi : bill.getBillItems()) {
            if (bi.isRetired()) {
                continue;
            }

            bi.setSearialNo(serialNo++);

            // For transfer issue: stock goes out so qty is negative
            double absQty = Math.abs(bi.getQty());
            bi.setQty(-absQty);

            // Revenue is positive (we receive money/value for stock going out)
            double netValue = absQty * bi.getRate();
            bi.setNetValue(netValue);

            grossTotal = grossTotal.add(BigDecimal.valueOf(netValue));
            netTotal = netTotal.add(BigDecimal.valueOf(netValue));
            lineGrossTotal = lineGrossTotal.add(BigDecimal.valueOf(netValue));
            lineNetTotal = lineNetTotal.add(BigDecimal.valueOf(netValue));
        }

        // Set bill totals as positive (revenue)
        bill.setTotal(grossTotal.doubleValue());
        bill.setNetTotal(netTotal.doubleValue());

        // Set bill finance details totals as positive (revenue)
        if (bill.getBillFinanceDetails() != null) {
            bill.getBillFinanceDetails().setGrossTotal(grossTotal);
            bill.getBillFinanceDetails().setLineGrossTotal(lineGrossTotal);
            bill.getBillFinanceDetails().setNetTotal(netTotal);
            bill.getBillFinanceDetails().setLineNetTotal(lineNetTotal);
            bill.getBillFinanceDetails().setBillNetTotal(BigDecimal.ZERO);
            bill.getBillFinanceDetails().setBillGrossTotal(BigDecimal.ZERO);
        }

//        getBillFacade().edit(bill);
    }

    private BigDecimal determineTransferRate(ItemBatch itemBatch) {
        if (itemBatch == null) {
            return BigDecimal.ZERO;
        }

        boolean pharmacyTransferIsByPurchaseRate = configOptionApplicationController.getBooleanValueByKey("Pharmacy Transfer is by Purchase Rate", false);
        boolean pharmacyTransferIsByCostRate = configOptionApplicationController.getBooleanValueByKey("Pharmacy Transfer is by Cost Rate", false);
        boolean pharmacyTransferIsByRetailRate = configOptionApplicationController.getBooleanValueByKey("Pharmacy Transfer is by Retail Rate", true);

        if (pharmacyTransferIsByPurchaseRate) {
            return BigDecimal.valueOf(itemBatch.getPurcahseRate());
        } else if (pharmacyTransferIsByCostRate) {
            return BigDecimal.valueOf(itemBatch.getCostRate());
        } else {
            return BigDecimal.valueOf(itemBatch.getRetailsaleRate());
        }
    }

    private void updateFinancialsForTransferIssue(BillItemFinanceDetails fd) {
        if (fd == null || fd.getBillItem() == null) {
            return;
        }

        BillItem bi = fd.getBillItem();
        PharmaceuticalBillItem ph = bi.getPharmaceuticalBillItem();
        Item item = bi.getItem();

        BigDecimal qty = Optional.ofNullable(fd.getQuantity()).orElse(BigDecimal.ZERO);

        // Validate quantity doesn't exceed remaining requested quantity
        if (bi.getReferanceBillItem() != null) {
            double remainingQty = getRemainingQuantityForItem(bi.getReferanceBillItem());

            if (qty.doubleValue() > remainingQty) {
                // Cap the quantity to the maximum allowed
                qty = BigDecimal.valueOf(remainingQty);
                fd.setQuantity(qty);
            }
        }

        BigDecimal unitsPerPack = BigDecimal.ONE;
        if (item instanceof Ampp || item instanceof Vmpp) {
            unitsPerPack = item.getDblValue() > 0 ? BigDecimal.valueOf(item.getDblValue()) : BigDecimal.ONE;
        }

        fd.setUnitsPerPack(unitsPerPack);
        fd.setTotalQuantity(qty);
        fd.setQuantity(qty);

        BigDecimal grossRate = Optional.ofNullable(fd.getLineGrossRate()).orElse(determineTransferRate(ph.getItemBatch()).multiply(unitsPerPack));
        fd.setLineGrossRate(grossRate);

        BigDecimal lineGrossTotal = grossRate.multiply(qty);
        fd.setLineGrossTotal(lineGrossTotal);
        fd.setGrossTotal(lineGrossTotal);

        fd.setLineNetRate(grossRate);
        fd.setLineNetTotal(lineGrossTotal);
        fd.setNetTotal(lineGrossTotal);

        BigDecimal qtyByUnits = qty.multiply(unitsPerPack);
        fd.setQuantityByUnits(qtyByUnits);
        fd.setTotalQuantityByUnits(qtyByUnits);

        fd.setLineDiscount(BigDecimal.ZERO);
        fd.setLineExpense(BigDecimal.ZERO);
        fd.setLineTax(BigDecimal.ZERO);
        fd.setLineCost(BigDecimal.ZERO);
        fd.setTotalDiscount(BigDecimal.ZERO);
        fd.setTotalExpense(BigDecimal.ZERO);
        fd.setTotalTax(BigDecimal.ZERO);
        fd.setTotalCost(BigDecimal.ZERO);
        fd.setFreeQuantity(BigDecimal.ZERO);
        fd.setFreeQuantityByUnits(BigDecimal.ZERO);

        pharmacyCostingService.recalculateFinancialsBeforeAddingBillItem(fd);

        if (ph != null) {
            ph.setQty(qtyByUnits.doubleValue());
            ph.setQtyPacks(qty.doubleValue());
        }

        bi.setQty(qty.doubleValue());
        bi.setRate(grossRate.doubleValue());
        bi.setNetValue(lineGrossTotal.doubleValue());
    }

    public void onQuantityChangeForTransferIssue(BillItem bi) {
        if (bi == null) {
            return;
        }

        // Validate quantity doesn't exceed remaining requested quantity
        if (bi.getReferanceBillItem() != null) {
            double remainingQty = getRemainingQuantityForItem(bi.getReferanceBillItem());
            double currentIssuingQty = bi.getBillItemFinanceDetails().getQuantity() != null ? bi.getBillItemFinanceDetails().getQuantity().doubleValue() : 0.0;

            if (currentIssuingQty > remainingQty) {
                JsfUtil.addErrorMessage("Cannot issue " + currentIssuingQty + " units of " + bi.getItem().getName() + ". Only " + remainingQty + " units remaining to be issued.");
                // Reset to maximum allowed quantity
                bi.getBillItemFinanceDetails().setQuantity(BigDecimal.valueOf(remainingQty));
            }
        }

        updateFinancialsForTransferIssue(bi.getBillItemFinanceDetails());
        calculateBillTotalsForTransferIssue(getIssuedBill());
    }

    public void onLineGrossRateChangeForTransferIssue(BillItem bi) {
        if (bi == null) {
            return;
        }
        updateFinancialsForTransferIssue(bi.getBillItemFinanceDetails());
        calculateBillTotalsForTransferIssue(getIssuedBill());
    }

    public void onEditDepartmentTransfer(BillItem billItem) {
        double availableStock = pharmacyBean.getBatchStockQty(billItem.getPharmaceuticalBillItem().getItemBatch(), getSessionController().getDepartment());

        if (availableStock < billItem.getPharmaceuticalBillItem().getQtyInUnit()) {
            billItem.setTmpQty(0.0);
            JsfUtil.addErrorMessage("You cant issue over than Stock Qty setted Old Value");
        }

        //Check Is There Any Other User using same Stock
        if (!userStockController.isStockAvailable(billItem.getPharmaceuticalBillItem().getStock(), billItem.getPharmaceuticalBillItem().getQtyInUnit(), getSessionController().getLoggedUser())) {
            billItem.setTmpQty(0.0);
            JsfUtil.addErrorMessage("You cant issue over than Stock Qty setted Old Value");
        }

        userStockController.updateUserStock(billItem.getTransUserStock(), billItem.getPharmaceuticalBillItem().getQtyInUnit());

    }

    public void displayItemDetails(BillItem tmp) {
        getPharmacyController().fillItemDetails(tmp.getItem());
    }

    public void prepareBatchDetails(BillItem bi) {
        selectedBillItem = bi;
    }

    public void prepareSubstitute(BillItem bi) {
        itemForSubstitution = bi;
        selectedSubstituteStock = null;
        substituteStocks = new ArrayList<>();
        if (bi != null && bi.getItem() instanceof Amp) {
            Amp amp = (Amp) bi.getItem();
            if (amp.getVmp() != null) {
                List<Amp> amps = vmpController.ampsOfVmp(amp.getVmp());
                for (Amp substituteAmp : amps) {
                    List<Stock> stocks = pharmacyBean.getStockByQty(substituteAmp, sessionController.getDepartment());
                    if (stocks != null) {
                        for (Stock stock : stocks) {
                            if (stock.getStock() > 0 && stock.getItemBatch() != null && stock.getItemBatch().getDateOfExpire() != null) {
                                Date currentDate = new Date();
                                if (stock.getItemBatch().getDateOfExpire().after(currentDate)) {
                                    substituteStocks.add(stock);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    public void replaceSelectedSubstitute() {
        if (itemForSubstitution == null || selectedSubstituteStock == null) {
            JsfUtil.addErrorMessage("Please select a substitute stock.");
            return;
        }

        // Update the bill item with selected stock details
        itemForSubstitution.setItem(selectedSubstituteStock.getItemBatch().getItem());

        PharmaceuticalBillItem phItem = itemForSubstitution.getPharmaceuticalBillItem();
        if (phItem == null) {
            phItem = new PharmaceuticalBillItem();
            phItem.setBillItem(itemForSubstitution);
            itemForSubstitution.setPharmaceuticalBillItem(phItem);
        }

        // Set stock and batch details
        phItem.setStock(selectedSubstituteStock);
        phItem.setItemBatch(selectedSubstituteStock.getItemBatch());
        phItem.setDoe(selectedSubstituteStock.getItemBatch().getDateOfExpire());
        phItem.setPurchaseRate(selectedSubstituteStock.getItemBatch().getPurcahseRate());
        phItem.setRetailRateInUnit(selectedSubstituteStock.getItemBatch().getRetailsaleRate());

        // Update rates in pharmaceutical bill item
        phItem.setPurchaseRatePack(selectedSubstituteStock.getItemBatch().getPurcahseRate());
        phItem.setRetailRatePack(selectedSubstituteStock.getItemBatch().getRetailsaleRate());
        phItem.setCostRate(selectedSubstituteStock.getItemBatch().getCostRate());
        phItem.setCostRatePack(selectedSubstituteStock.getItemBatch().getCostRate());

        // Update financials
        BillItemFinanceDetails financeDetails = itemForSubstitution.getBillItemFinanceDetails();
        if (financeDetails != null) {
            BigDecimal transferRate = determineTransferRate(selectedSubstituteStock.getItemBatch());
            financeDetails.setLineGrossRate(transferRate);
            financeDetails.setLineNetRate(transferRate);

            // Update cost and retail rates
            financeDetails.setLineCostRate(BigDecimal.valueOf(selectedSubstituteStock.getItemBatch().getCostRate()));
            financeDetails.setRetailSaleRate(BigDecimal.valueOf(selectedSubstituteStock.getItemBatch().getRetailsaleRate()));

            // Update values at different rates
            // Stock out: values are negative (#23071)
            BigDecimal qty = financeDetails.getQuantity() != null ? financeDetails.getQuantity().abs() : BigDecimal.ONE;
            financeDetails.setValueAtCostRate(BigDecimal.ZERO.subtract(BigDecimal.valueOf(selectedSubstituteStock.getItemBatch().getCostRate()).multiply(qty)));
            financeDetails.setValueAtPurchaseRate(BigDecimal.ZERO.subtract(BigDecimal.valueOf(selectedSubstituteStock.getItemBatch().getPurcahseRate()).multiply(qty)));
            financeDetails.setValueAtRetailRate(BigDecimal.ZERO.subtract(BigDecimal.valueOf(selectedSubstituteStock.getItemBatch().getRetailsaleRate()).multiply(qty)));
        }

        updateFinancialsForTransferIssue(itemForSubstitution.getBillItemFinanceDetails());
        calculateBillTotalsForTransferIssue(getIssuedBill());

        JsfUtil.addSuccessMessage("Stock replaced successfully.");
    }

    private void saveBill() {
        getIssuedBill().setReferenceBill(getRequestedBill());
        if (getIssuedBill().getId() == null) {
            getBillFacade().create(getIssuedBill());
        } else {
            getBillFacade().edit(getIssuedBill());
        }
    }

    // Fallback when the request bill carries no departmentType (e.g. legacy
    // requests): department-type-filtered reports drop bills left NULL (#22056).
    // Stamps only when all non-null item types agree; mixed-type items are left
    // unset rather than misclassifying the whole bill. When no item carries a
    // type at all, default to Pharmacy (#19168) to match the fallback already
    // used by TransferIssueDirectController and TransferRequestController
    // .createNewApprovedTransferRequestBill() (#22146) — this is the last
    // standard-flow bill-save path that could otherwise still persist NULL.
    private void stampDepartmentTypeFromItemsIfMissing() {
        if (getIssuedBill().getDepartmentType() != null) {
            return;
        }
        DepartmentType found = null;
        for (BillItem bi : getBillItems()) {
            if (bi.getItem() == null || bi.getItem().getDepartmentType() == null) {
                continue;
            }
            if (found == null) {
                found = bi.getItem().getDepartmentType();
            } else if (!found.equals(bi.getItem().getDepartmentType())) {
                return;
            }
        }
        getIssuedBill().setDepartmentType(found != null ? found : DepartmentType.Pharmacy);
    }

    public Bill getIssuedBill() {
        if (issuedBill == null) {
            issuedBill = new BilledBill();
            issuedBill.setBillType(BillType.PharmacyTransferIssue);
            issuedBill.setBillTypeAtomic(BillTypeAtomic.PHARMACY_ISSUE);
        }
        return issuedBill;
    }

    public void setIssuedBill(Bill issuedBill) {
        this.issuedBill = issuedBill;
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public PharmaceuticalBillItemFacade getPharmaceuticalBillItemFacade() {
        return pharmaceuticalBillItemFacade;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public BillItemFacade getBillItemFacade() {
        return billItemFacade;
    }

    public boolean isPrintPreview() {
        return printPreview;
    }

    public void setPrintPreview(boolean printPreview) {
        this.printPreview = printPreview;
    }

    public BillNumberGenerator getBillNumberBean() {
        return billNumberBean;
    }

    public PharmacyController getPharmacyController() {
        return pharmacyController;
    }

    public List<BillItem> getBillItems() {
        if (billItems == null) {
            billItems = new ArrayList<>();
        }
        return billItems;
    }

    public void setBillItems(List<BillItem> billItems) {
        this.billItems = billItems;
    }

    public PharmacyCalculation getPharmacyCalculation() {
        return pharmacyCalculation;
    }

    public void setPharmacyCalculation(PharmacyCalculation pharmacyCalculation) {
        this.pharmacyCalculation = pharmacyCalculation;
    }

    public void setRequestedBill(Bill requestedBill) {
        this.requestedBill = requestedBill;
    }

    public BillItem getSelectedBillItem() {
        return selectedBillItem;
    }

    public void setSelectedBillItem(BillItem selectedBillItem) {
        this.selectedBillItem = selectedBillItem;
    }

    public List<Stock> getSubstituteStocks() {
        return substituteStocks;
    }

    public void setSubstituteStocks(List<Stock> substituteStocks) {
        this.substituteStocks = substituteStocks;
    }

    public Stock getSelectedSubstituteStock() {
        return selectedSubstituteStock;
    }

    public void setSelectedSubstituteStock(Stock selectedSubstituteStock) {
        this.selectedSubstituteStock = selectedSubstituteStock;
    }

    public BillItem getItemForSubstitution() {
        return itemForSubstitution;
    }

    public void setItemForSubstitution(BillItem itemForSubstitution) {
        this.itemForSubstitution = itemForSubstitution;
    }

    /**
     * Reads the department stock fresh (cache bypassed) and checks it covers the qty of the
     * draft lines, summed per stock row. Shows the same text the approve service uses.
     */
    private boolean draftStockIsEnoughLive(List<BillItem> lines) {
        Map<Long, Double> needed = new java.util.LinkedHashMap<>();
        Map<Long, String> names = new HashMap<>();
        if (lines != null) {
            for (BillItem bi : lines) {
                if (bi == null || bi.getPharmaceuticalBillItem() == null
                        || bi.getPharmaceuticalBillItem().getStock() == null
                        || bi.getPharmaceuticalBillItem().getStock().getId() == null
                        || bi.getPharmaceuticalBillItem().getQty() == 0.0) {
                    continue;
                }
                Long stockId = bi.getPharmaceuticalBillItem().getStock().getId();
                needed.merge(stockId, Math.abs(bi.getPharmaceuticalBillItem().getQty()), Double::sum);
                names.putIfAbsent(stockId, bi.getItem() != null ? bi.getItem().getName() : "one of the items");
            }
        }
        boolean ok = true;
        for (Map.Entry<Long, Double> e : needed.entrySet()) {
            Stock live = stockFacade.findWithoutCache(e.getKey());
            double available = (live == null || live.getStock() == null) ? 0.0 : live.getStock();
            if (available < e.getValue()) {
                JsfUtil.addErrorMessage(names.get(e.getKey())
                        + ": not enough stock to issue. Nothing was saved. Check the stock and try again.");
                ok = false;
            }
        }
        return ok;
    }

    private List<BillItem> loadDraftIssueItems(Bill draft) {
        Map<String, Object> params = new HashMap<>();
        params.put("bill", draft);
        return getBillItemFacade().findByJpql(
                "SELECT bi FROM BillItem bi WHERE bi.bill=:bill AND bi.retired=false ORDER BY bi.searialNo",
                params);
    }

    /**
     * Quantity a line will issue: the user-entered qty if present, otherwise the line qty.
     * Always positive. Pure, so it can be unit tested.
     */
    static double issuingQtyOfLine(BillItem bi) {
        if (bi == null) {
            return 0.0;
        }
        BillItemFinanceDetails f = bi.getBillItemFinanceDetails();
        if (f != null && f.getQuantity() != null) {
            return Math.abs(f.getQuantity().doubleValue());
        }
        return Math.abs(bi.getQty());
    }

    /**
     * Sums the issuing qty of all lines per requested bill item id (lines with qty > 0 only).
     * Lines without a reference item are ignored. Pure, so it can be unit tested.
     */
    static Map<Long, Double> sumIssuingQtyByRequestItem(List<BillItem> lines) {
        Map<Long, Double> sums = new java.util.LinkedHashMap<>();
        if (lines == null) {
            return sums;
        }
        for (BillItem line : lines) {
            if (line == null || line.getReferanceBillItem() == null
                    || line.getReferanceBillItem().getId() == null) {
                continue;
            }
            double qty = issuingQtyOfLine(line);
            if (qty <= 0) {
                continue;
            }
            sums.merge(line.getReferanceBillItem().getId(), qty, Double::sum);
        }
        return sums;
    }

    static boolean exceedsRemaining(double totalIssuing, double liveRemaining) {
        return totalIssuing > liveRemaining + 0.001;
    }

    /**
     * Compares the total issuing qty per requested item with the remaining qty computed
     * live from the database. Nothing is persisted yet when this runs.
     * Remaining = requested qty - net issued, using the same rule as the page load
     * (PharmacyCalculation.getBulkCalculationsForBillItems: PHARMACY_ISSUE bill items
     * less PHARMACY_ISSUE_CANCELLED, retired excluded). The persisted remainingQty column
     * is not used: it is maintained by a read-modify-write and may be stale.
     * A draft being finalized or approved is PHARMACY_ISSUE_PRE, so it does not count itself.
     * If the live read fails, the issue is blocked.
     */
    private boolean validateNoOverIssueAgainstLiveRemaining(List<BillItem> lines) {
        Map<Long, Double> sums = sumIssuingQtyByRequestItem(lines);
        if (sums.isEmpty()) {
            return true;
        }
        Map<Long, BillItem> requestItems = new java.util.LinkedHashMap<>();
        Map<Long, String> names = new HashMap<>();
        for (BillItem line : lines) {
            if (line != null && line.getReferanceBillItem() != null
                    && line.getReferanceBillItem().getId() != null) {
                Long id = line.getReferanceBillItem().getId();
                requestItems.putIfAbsent(id, line.getReferanceBillItem());
                if (line.getItem() != null) {
                    names.putIfAbsent(id, line.getItem().getName());
                }
            }
        }
        java.util.Map<Long, com.divudi.core.data.dto.BillItemCalculationDTO> live;
        try {
            live = getPharmacyCalculation().getBulkCalculationsForBillItems(
                    new ArrayList<>(requestItems.values()), BillTypeAtomic.PHARMACY_ISSUE);
        } catch (RuntimeException ex) {
            live = null;
        }
        boolean ok = true;
        for (Map.Entry<Long, Double> e : sums.entrySet()) {
            com.divudi.core.data.dto.BillItemCalculationDTO dto = live != null ? live.get(e.getKey()) : null;
            if (dto == null || dto.getRemainingQty() == null) {
                JsfUtil.addErrorMessage("Could not check remaining quantity; try again.");
                return false;
            }
            double liveRemaining = dto.getRemainingQty();
            if (exceedsRemaining(e.getValue(), liveRemaining)) {
                String name = names.get(e.getKey()) != null ? names.get(e.getKey()) : "one of the items";
                JsfUtil.addErrorMessage(name + ": issue qty " + String.format("%.2f", e.getValue())
                        + " exceeds remaining requested qty " + String.format("%.2f", liveRemaining));
                ok = false;
            }
        }
        return ok;
    }

    public double getRemainingQuantityForItem(BillItem referenceItem) {
        if (referenceItem == null) {
            return 0.0;
        }
        double requestedQty = referenceItem.getQty();
        double alreadyIssued = referenceItem.getIssuedPhamaceuticalItemQty();
        return Math.max(0.0, requestedQty - alreadyIssued);
    }

    // ------------------------------------------------------------------
    // Helper Methods for DTO-based Optimization
    // ------------------------------------------------------------------
    /**
     * Creates a minimal Stock entity from DTO data for user stock validation.
     * Only populates fields needed for isStockAvailable() check.
     */
    private Stock createStockFromDTO(com.divudi.core.data.dto.StockAvailabilityDTO dto) {
        Stock stock = new Stock();
        stock.setId(dto.getStockId());
        stock.setStock(dto.getAvailableStock());

        ItemBatch batch = new ItemBatch();
        batch.setId(dto.getItemBatchId());
        batch.setBatchNo(dto.getBatchNo());
        batch.setDateOfExpire(dto.getDateOfExpire());
        batch.setPurcahseRate(dto.getPurchaseRate());
        batch.setRetailsaleRate(dto.getRetailRate());
        batch.setCostRate(dto.getCostRate());

        stock.setItemBatch(batch);
        return stock;
    }

    /**
     * Creates a complete BillItem from stock DTO data, avoiding entity
     * traversals.
     */
    private BillItem createBillItemFromStockDTO(com.divudi.core.data.dto.StockAvailabilityDTO stockDTO,
            BillItem referenceItem, Double qtyInUnits,
            double packSize, int serialNo) {
        BillItem newBillItem = new BillItem();
        newBillItem.setSearialNo(serialNo);
        newBillItem.setItem(referenceItem.getItem());
        newBillItem.setReferanceBillItem(referenceItem);
        newBillItem.setQty(qtyInUnits / packSize);

        // Create pharmaceutical bill item using DTO data
        PharmaceuticalBillItem phItem = new PharmaceuticalBillItem();
        phItem.setBillItem(newBillItem);
        phItem.setQty(qtyInUnits);
        phItem.setPurchaseRate(stockDTO.getPurchaseRate());
        phItem.setRetailRateInUnit(stockDTO.getRetailRate());
        phItem.setDoe(stockDTO.getDateOfExpire());

        // Create minimal entities for required relationships using DTO data
        ItemBatch batch = new ItemBatch();
        batch.setId(stockDTO.getItemBatchId());
        batch.setBatchNo(stockDTO.getBatchNo());
        batch.setPurcahseRate(stockDTO.getPurchaseRate());
        batch.setRetailsaleRate(stockDTO.getRetailRate());
        batch.setCostRate(stockDTO.getCostRate());
        batch.setDateOfExpire(stockDTO.getDateOfExpire());
        phItem.setItemBatch(batch);

        Stock stock = new Stock();
        stock.setId(stockDTO.getStockId());
        stock.setStock(stockDTO.getAvailableStock());
        stock.setItemBatch(batch);
        phItem.setStock(stock);

        if (packSize != 1.0) {
            phItem.setQtyPacks(qtyInUnits / packSize);
        }

        newBillItem.setPharmaceuticalBillItem(phItem);

        // Set financial details using DTO data
        setFinancialDetailsFromDTO(newBillItem, stockDTO, packSize);

        return newBillItem;
    }

    /**
     * Sets financial details for a bill item using DTO data.
     */
    private void setFinancialDetailsFromDTO(BillItem billItem, com.divudi.core.data.dto.StockAvailabilityDTO stockDTO, double packSize) {
        BigDecimal qty = BigDecimal.valueOf(billItem.getPharmaceuticalBillItem().getQty() / packSize);
        BigDecimal transferRate = determineTransferRate(billItem.getPharmaceuticalBillItem().getItemBatch());
        BigDecimal purchaseRate = BigDecimal.valueOf(stockDTO.getPurchaseRate());
        BigDecimal retailRate = BigDecimal.valueOf(stockDTO.getRetailRate());
        BigDecimal costRate = BigDecimal.valueOf(stockDTO.getCostRate());
        BigDecimal packSizeBD = BigDecimal.valueOf(packSize);

        // Initialize finance details if null
        if (billItem.getBillItemFinanceDetails() == null) {
            billItem.setBillItemFinanceDetails(new BillItemFinanceDetails());
        }

        BillItemFinanceDetails financeDetails = billItem.getBillItemFinanceDetails();

        // Set unitsPerPack from the packSize parameter before computing pack rates
        financeDetails.setUnitsPerPack(packSizeBD);

        // Calculate unit quantities for consistency
        BigDecimal qtyInUnits = BigDecimal.valueOf(billItem.getPharmaceuticalBillItem().getQty());

        // Quantities
        financeDetails.setQuantity(qty);
        financeDetails.setTotalQuantity(qty);
        financeDetails.setQuantityByUnits(qtyInUnits);

        // Transfer rates and values (net values - what the transfer is priced at)
        BigDecimal packRate = transferRate.multiply(packSizeBD);
        financeDetails.setLineGrossRate(packRate);
        financeDetails.setLineNetRate(packRate);
        // Calculate totals using pack quantities and pack rates (not unit quantities)
        financeDetails.setLineGrossTotal(packRate.multiply(qty));
        financeDetails.setLineNetTotal(packRate.multiply(qty));
        financeDetails.setNetTotal(packRate.multiply(qty));

        // Purchase rate and value (for purchase value reporting) - use unit quantities
        // Stock out: valueAt* are negative (#23071)
        BigDecimal absQtyInUnits = qtyInUnits.abs();
        financeDetails.setValueAtPurchaseRate(BigDecimal.ZERO.subtract(purchaseRate.multiply(absQtyInUnits)));

        // Retail rate and value (for sale value reporting) - use unit quantities
        financeDetails.setRetailSaleRate(retailRate);
        financeDetails.setValueAtRetailRate(BigDecimal.ZERO.subtract(retailRate.multiply(absQtyInUnits)));

        // Cost rate and value - use unit quantities for per-unit cost rates
        financeDetails.setLineCostRate(costRate);
        financeDetails.setLineCost(costRate.multiply(qtyInUnits));
        financeDetails.setTotalCost(costRate.multiply(qtyInUnits));
        financeDetails.setTotalCostRate(costRate);
        financeDetails.setValueAtCostRate(BigDecimal.ZERO.subtract(costRate.multiply(absQtyInUnits)));
    }

    /**
     * Creates an empty bill item when no stock is available for an item.
     */
    private void createEmptyBillItem(BillItem referenceItem) {
        BillItem bItem = new BillItem();
        bItem.setSearialNo(getBillItems().size());
        bItem.setItem(referenceItem.getItem());
        bItem.setReferanceBillItem(referenceItem);
        getBillItems().add(bItem);
    }

    @PostConstruct
    public void init() {
        registerPageMetadata();
    }

    /**
     * Register page metadata for the admin configuration interface
     */
    private void registerPageMetadata() {
        if (pageMetadataRegistry == null) {
            return;
        }

        // Register pharmacy_transfer_issue.xhtml
        PageMetadata issueMetadata = new PageMetadata();
        issueMetadata.setPagePath("pharmacy/pharmacy_transfer_issue");
        issueMetadata.setPageName("Pharmacy Transfer Issue");
        issueMetadata.setDescription("Issue pharmacy items for approved transfer requests");
        issueMetadata.setControllerClass("TransferIssueForRequestsController");

        // Configuration Options
        issueMetadata.addConfigOption(new ConfigOptionInfo(
            "Stock Transaction - Show Rate and Value",
            "Controls visibility of rate and value information in stock transactions",
            "Lines 119, 133, 279, 288 (XHTML): Rate and value columns in tables",
            OptionScope.APPLICATION
        ));

        issueMetadata.addConfigOption(new ConfigOptionInfo(
            "Pharmacy Transfer Issue - Show Rate and Value",
            "Controls visibility of rate and value fields specific to transfer issues",
            "Lines 123, 178-179 (XHTML): Rate and value input fields",
            OptionScope.APPLICATION
        ));

        issueMetadata.addConfigOption(new ConfigOptionInfo(
            "Pharmaceutical Item Name Column width",
            "Sets the column width for item names in pharmaceutical tables",
            "Line 257 (XHTML): Item name column width",
            OptionScope.APPLICATION
        ));

        issueMetadata.addConfigOption(new ConfigOptionInfo(
            "Pharmaceutical Batch Column width",
            "Sets the column width for batch number in pharmaceutical tables",
            "Line 261 (XHTML): Batch column width",
            OptionScope.APPLICATION
        ));

        issueMetadata.addConfigOption(new ConfigOptionInfo(
            "Pharmaceutical Item Expiary Column width",
            "Sets the column width for expiry date in pharmaceutical tables",
            "Line 265 (XHTML): Expiry date column width",
            OptionScope.APPLICATION
        ));

        issueMetadata.addConfigOption(new ConfigOptionInfo(
            "Pharmaceutical Item Quentity Column width",
            "Sets the column width for quantity in pharmaceutical tables",
            "Lines 271, 278, 287 (XHTML): Quantity column width",
            OptionScope.APPLICATION
        ));

        issueMetadata.addConfigOption(new ConfigOptionInfo(
            "Pharmacy Transfer Issue A4 Paper",
            "Uses A4 paper format for transfer issue receipts",
            "Line 404 (XHTML): Receipt format selection",
            OptionScope.APPLICATION
        ));

        issueMetadata.addConfigOption(new ConfigOptionInfo(
            "Pharmacy Transfer Issue A4 Paper Detailed",
            "Uses detailed A4 paper format for transfer issue receipts",
            "Line 410 (XHTML): Receipt format selection",
            OptionScope.APPLICATION
        ));

        issueMetadata.addConfigOption(new ConfigOptionInfo(
            "Pharmacy Transfer Issue Bill is Letter Paper Custom 1",
            "Uses custom letter paper format for transfer issue receipts",
            "Line 416 (XHTML): Receipt format selection",
            OptionScope.APPLICATION
        ));

        issueMetadata.addConfigOption(new ConfigOptionInfo(
            "Pharmacy Transfer Issue POS Paper",
            "Uses POS paper format for transfer issue receipts",
            "Line 422 (XHTML): Receipt format selection",
            OptionScope.APPLICATION
        ));

        issueMetadata.addConfigOption(new ConfigOptionInfo(
            "Pharmacy Transfer Issue Bill is PosHeaderPaper",
            "Uses POS header paper format for transfer issue receipts",
            "Line 427 (XHTML): Receipt format selection",
            OptionScope.APPLICATION
        ));

        issueMetadata.addConfigOption(new ConfigOptionInfo(
            "Pharmacy Transfer Issue Bill is Template",
            "Uses template format for transfer issue receipts",
            "Line 433 (XHTML): Receipt format selection",
            OptionScope.APPLICATION
        ));

        issueMetadata.addConfigOption(new ConfigOptionInfo(
            "Pharmacy Transfer is by Purchase Rate",
            "Uses purchase rate for transfer pricing calculations",
            "Line 842 (Controller): Transfer rate determination",
            OptionScope.APPLICATION
        ));

        issueMetadata.addConfigOption(new ConfigOptionInfo(
            "Pharmacy Transfer is by Cost Rate",
            "Uses cost rate for transfer pricing calculations",
            "Line 843 (Controller): Transfer rate determination",
            OptionScope.APPLICATION
        ));

        issueMetadata.addConfigOption(new ConfigOptionInfo(
            "Pharmacy Transfer is by Retail Rate",
            "Uses retail rate for transfer pricing calculations",
            "Line 844 (Controller): Transfer rate determination",
            OptionScope.APPLICATION
        ));

        // Privileges
        issueMetadata.addPrivilege(new PrivilegeInfo(
            "Admin",
            "Administrative access to configuration interface",
            "Config button visibility"
        ));

        issueMetadata.addPrivilege(new PrivilegeInfo(
            "StockTransactionViewRates",
            "View rate and value information in stock transactions",
            "Lines 119, 133, 279, 288 (XHTML): Rate and value columns visibility"
        ));

        issueMetadata.addPrivilege(new PrivilegeInfo(
            "PharmacyTransferViewRates",
            "View rate and value information in pharmacy transfers",
            "Lines 123, 178-179 (XHTML): Transfer rate and value visibility"
        ));

        issueMetadata.addPrivilege(new PrivilegeInfo(
            "ChangeReceiptPrintingPaperTypes",
            "Access to receipt printing configuration settings",
            "Line 392 (XHTML): Settings button visibility"
        ));

        pageMetadataRegistry.registerPage(issueMetadata);

        // Register pharmacy_transfer_issued_list.xhtml
        PageMetadata issuedListMetadata = new PageMetadata();
        issuedListMetadata.setPagePath("pharmacy/pharmacy_transfer_issued_list");
        issuedListMetadata.setPageName("Pharmacy Transfer Issued List");
        issuedListMetadata.setDescription("List of issued pharmacy transfers awaiting receipt");
        issuedListMetadata.setControllerClass("SearchController");

        issuedListMetadata.addPrivilege(new PrivilegeInfo(
            "Admin",
            "Administrative access to configuration interface",
            "Config button visibility"
        ));

        issuedListMetadata.addPrivilege(new PrivilegeInfo(
            "PharmacyTransferViewRates",
            "View transfer values in the issued list",
            "Line 128 (XHTML): Transfer value column visibility"
        ));

        pageMetadataRegistry.registerPage(issuedListMetadata);
    }

    /**
     * Authorization helper method to check Pharmacy Transfer Issue For
     * Requests privileges and audit denied access
     *
     * @param action The action being attempted (e.g. SAVE_DRAFT_ISSUE, FINALIZE_DRAFT_ISSUE, APPROVE_DRAFT_ISSUE)
     * @param requiredPrivilege The specific privilege required
     * @return true if authorized, false if not
     */
    private boolean isAuthorized(String action, String requiredPrivilege) {
        if (webUserController == null || sessionController == null) {
            LOGGER.log(Level.SEVERE, "Authorization failed - missing controllers: action={0}, userId=null, billId={1}",
                    new Object[]{action, issuedBill != null ? issuedBill.getId() : "null"});
            return false;
        }

        if (!webUserController.hasPrivilege(requiredPrivilege)) {
            // Audit denied access attempt
            Long userId = sessionController.getLoggedUser() != null ? sessionController.getLoggedUser().getId() : null;
            Long billId = issuedBill != null ? issuedBill.getId() : null;

            LOGGER.log(Level.WARNING, "SECURITY: Unauthorized Pharmacy Transfer Issue For Requests access attempt - action={0}, userId={1}, billId={2}, requiredPrivilege={3}",
                    new Object[]{action, userId, billId, requiredPrivilege});

            JsfUtil.addErrorMessage("You don't have permission to " + action.toLowerCase() + " transfer issues.");
            return false;
        }

        return true;
    }

}
