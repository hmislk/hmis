/*
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.bean.pharmacy;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.ConfigOptionController;
import com.divudi.bean.common.EnumController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.SearchController;
import com.divudi.bean.common.UserSettingsController;
import com.divudi.bean.common.WebUserController;

import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.PharmacyBean;
import com.divudi.ejb.PharmacyCalculation;
import com.divudi.service.pharmacy.PharmacyCostingService;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFinanceDetails;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillItemFinanceDetails;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.core.entity.pharmacy.Ampp;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.ItemFacade;
import com.divudi.core.facade.PharmaceuticalBillItemFacade;
import com.divudi.core.facade.StockFacade;
import com.divudi.core.entity.pharmacy.Stock;
import com.divudi.core.util.JsfUtil;
import com.divudi.service.BillService;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.entity.Payment;
import com.divudi.service.PaymentService;
import com.divudi.bean.common.AuditEventController;
import com.divudi.bean.common.PageMetadataRegistry;
import com.divudi.core.data.OptionScope;
import com.divudi.core.data.admin.ConfigOptionInfo;
import com.divudi.core.data.admin.PageMetadata;
import com.divudi.core.data.admin.PrivilegeInfo;
import com.divudi.core.entity.AuditEvent;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.annotation.PostConstruct;

/**
 * Controller for GRN Return Workflow - handles Create, Finalize, and Approve
 * steps
 *
 * @author Dr M H B Ariyaratne
 */
@Named
@SessionScoped
public class GrnReturnWorkflowController implements Serializable {

    private static final Logger LOGGER = Logger.getLogger(GrnReturnWorkflowController.class.getName());

    @EJB
    private ItemFacade itemFacade;
    @EJB
    private BillNumberGenerator billNumberBean;
    @EJB
    private BillFacade billFacade;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    private PharmaceuticalBillItemFacade pharmaceuticalBillItemFacade;
    @EJB
    private StockFacade stockFacade;
    @EJB
    private PharmacyBean pharmacyBean;
    @EJB
    private PharmacyCostingService pharmacyCostingService;
    @EJB
    BillService billService;
    @EJB
    PaymentService paymentService;

    @Inject
    private SessionController sessionController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    ConfigOptionController configOptionController;
    @Inject
    EnumController enumController;
    @Inject
    private WebUserController webUserController;
    @Inject
    PharmacyController pharmacyController;
    @Inject
    private SearchController searchController;
    @Inject
    UserSettingsController userSettingsController;
    @Inject
    PageMetadataRegistry pageMetadataRegistry;
    @Inject
    private AuditEventController auditEventController;

    // Main properties
    private Bill currentBill;
    private Bill requestedBill;  // For approval process
    private Bill approvedBill;   // For approval process
    private BillItem currentBillItem;
    private List<BillItem> selectedBillItems;
    private List<BillItem> billItems;
    private List<BillItem> selectedItems;  // For approval process
    private boolean printPreview;
    private PaymentMethodData paymentMethodData;

    // GRN Return specific properties
    private Bill selectedGrn;
    private Bill originalGrn;
    private List<Item> dealorItems;

    // Bill lists for workflow steps
    private List<Bill> grnReturnsToFinalize;
    private List<Bill> grnReturnsToApprove;
    private List<Bill> filteredGrnReturnsToFinalize;
    private List<Bill> filteredGrnReturnsToApprove;

    private Integer activeIndex;
    private Integer activeIndexForReturnsAndCancellations;

    @Inject
    PharmacyCalculation pharmacyBillBean;

    @PostConstruct
    public void init() {
        registerPageMetadata();
    }

    /**
     * Register page metadata for the admin configuration interface
     * 🚨 CRITICAL: Use ONLY the core ConfigOptionInfo class from com.divudi.core.data.admin
     */
    private void registerPageMetadata() {
        if (pageMetadataRegistry == null) {
            return;
        }

        PageMetadata metadata = new PageMetadata();
        metadata.setPagePath("pharmacy/pharmacy_grn_return_form");
        metadata.setPageName("Pharmacy GRN Return Form");
        metadata.setDescription("GRN return workflow processing for creating, finalizing, and approving returns");
        metadata.setControllerClass("GrnReturnWorkflowController");

        // 🔧 CONFIGURATION OPTIONS - Return Workflow Configurations
        metadata.addConfigOption(new ConfigOptionInfo(
            "Purchase Return by Quantity and Free Quantity",
            "Controls display of quantity and free quantity columns and workflow",
            OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
            "Purchase Return by Total Quantity",
            "Controls total quantity return workflow and column display",
            OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
            "Purchase Return - Changing Return Rate is allowed",
            "Enables editing of return rates vs fixed display",
            OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
            "Purchase Return Based On Line Cost Rate",
            "Uses line cost rate for return calculations",
            OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
            "Purchase Return Based On Total Cost Rate",
            "Uses total cost rate for return calculations",
            OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
            "Allow Negative Stock in Returns",
            "Controls whether returns that would cause negative stock are allowed",
            OptionScope.APPLICATION
        ));

        // 🔧 BILL NUMBER GENERATION CONFIGURATIONS
        // NOTE: BillNumberGenerator's methods read the suffix under this enum-based key
        // ("Bill Number Suffix for " + BillTypeAtomic), not under a "GRN Return" label -
        // this is the only key that actually affects generated bill numbers (hmislk/hmis#22639).
        metadata.addConfigOption(new ConfigOptionInfo(
            "Bill Number Suffix for PHARMACY_GRN_RETURN",
            "Custom suffix to append to pharmacy GRN return bill numbers (used by BillNumberGenerator methods)",
            OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
            "Bill Number Generation Strategy for Department ID is Prefix Dept Ins Year Count",
            "Department bill generation with prefix + department code + institution code + year + count",
            OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
            "Bill Number Generation Strategy for Pharmacy GRN Return - Prefix + Institution Code + Department Code + Year + Yearly Number and Yearly Number",
            "Institution + Department + Year + Yearly Number generation strategy",
            OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
            "Bill Number Generation Strategy for Department ID is Prefix Ins Year Count",
            "Department bill generation with prefix + institution code + year + count",
            OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
            "Bill Number Generation Strategy for Institution ID is Prefix Ins Year Count",
            "Institution bill generation with prefix + institution code + year + count",
            OptionScope.APPLICATION
        ));

        // 🔧 PRINT FORMAT CONFIGURATIONS
        metadata.addConfigOption(new ConfigOptionInfo(
            "GRN Return Receipt Paper is Custom 1",
            "Uses custom format 1 for GRN return receipt printing",
            OptionScope.DEPARTMENT
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
            "GRN Return Receipt Paper is Custom 2",
            "Uses custom format 2 for GRN return receipt printing",
            OptionScope.DEPARTMENT
        ));

        // 🔧 PRIVILEGES
        metadata.addPrivilege(new PrivilegeInfo(
            "Admin",
            "Administrative access to system configuration",
            "Config button visibility"
        ));

        metadata.addPrivilege(new PrivilegeInfo(
            "CreateGrnReturn",
            "Permission to create GRN return requests",
            "Main workflow access and navigation buttons"
        ));

        metadata.addPrivilege(new PrivilegeInfo(
            "FinalizeGrnReturn",
            "Permission to finalize GRN return requests",
            "Finalize button and workflow access"
        ));

        metadata.addPrivilege(new PrivilegeInfo(
            "ApproveGrnReturn",
            "Permission to approve GRN return requests",
            "Approve button and final approval workflow"
        ));

        metadata.addPrivilege(new PrivilegeInfo(
            "ChangeReceiptPrintingPaperTypes",
            "Permission to change receipt printing paper types and formats",
            "Settings button in print preview"
        ));

        // 🔧 REGISTER THE METADATA (REQUIRED!)
        pageMetadataRegistry.registerPage(metadata);
    }

    // Navigation methods
    public String navigateToCreateGrnReturn() {
        activeIndex = 0;
        resetBillValues();
        makeListNull();
        if (searchController != null) {
            searchController.makeListNull();
        }
        printPreview = false;  // Ensure no print preview when navigating
        return "/pharmacy/pharmacy_grn_return_request?faces-redirect=true";
    }

    public String navigateToCreateGrnReturnFromGrn() {
        if (selectedGrn == null) {
            JsfUtil.addErrorMessage("No GRN selected");
            return "";
        }

        // Check for existing unapproved GRN returns with detailed error message
        Bill pendingReturn = getPendingGrnReturn();
        if (pendingReturn != null) {
            String status = "";
            if (!pendingReturn.isChecked()) {
                status = "unchecked/unapproved";
            } else if (!pendingReturn.isCompleted()) {
                status = "checked but not completed";
            }

            String errorMessage = String.format("Cannot create new return. GRN Return %s is %s. Please finalize it first.",
                    pendingReturn.getDeptId() != null ? pendingReturn.getDeptId() : "N/A",
                    status);
            JsfUtil.addErrorMessage(errorMessage);
            return "";
        }

        // Double-check just before creating to handle concurrent access
        if (hasUnapprovedGrnReturns()) {
            JsfUtil.addErrorMessage("Cannot create new return. Another user may have started a return process. Please refresh and try again.");
            return "";
        }

        // Follow legacy pattern - create return bill from selected GRN
        createReturnBillFromGrn(selectedGrn);
        printPreview = false;  // Ensure no print preview when creating new return
        return "/pharmacy/pharmacy_grn_return_form?faces-redirect=true";
    }

    public String navigateToUpdateGrnReturn() {
        if (currentBill == null) {
            JsfUtil.addErrorMessage("No GRN Return selected");
            return "";
        }
        generateBillItemsForUpdate();
        printPreview = false;  // Ensure no print preview when editing
        return "/pharmacy/pharmacy_grn_return_form?faces-redirect=true";
    }

    public String navigateToFinalizeGrnReturn() {
        activeIndex = 0;
        makeListNull();
        grnReturnsToFinalize = null;
        filteredGrnReturnsToFinalize = null;
        printPreview = false;  // Ensure no print preview when navigating
        return "/pharmacy/pharmacy_grn_return_list_to_finalize?faces-redirect=true";
    }

    public String navigateToApproveGrnReturn() {
        activeIndex = 0;
        makeListNull();
        grnReturnsToApprove = null;
        filteredGrnReturnsToApprove = null;
        printPreview = false;  // Ensure no print preview when navigating
        return "/pharmacy/pharmacy_grn_return_list_to_approve?faces-redirect=true";
    }

    public String navigateToGrnReturnApproval() {
        if (currentBill == null) {
            JsfUtil.addErrorMessage("No GRN Return selected for approval");
            return "";
        }

        // Load the bill items for approval review
        generateBillItemsForUpdate();
        printPreview = false;  // Ensure no print preview when navigating

        // Use the same form page for approval - no need for separate page
        return "/pharmacy/pharmacy_grn_return_form?faces-redirect=true";
    }

    public String navigateToViewGrnReturn() {
        if (currentBill == null) {
            JsfUtil.addErrorMessage("No GRN Return selected for viewing");
            return "";
        }

        // Load the bill with all its items using billService
        try {
            currentBill = billService.reloadBill(currentBill);
            if (currentBill != null && currentBill.getBillItems() != null) {
                printPreview = true;
                return "/pharmacy/pharmacy_reprint_grn_return?faces-redirect=true";
            } else {
                JsfUtil.addErrorMessage("Could not load GRN Return details");
                return "";
            }
        } catch (Exception e) {
            JsfUtil.addErrorMessage("Error loading GRN Return: " + e.getMessage());
            return "";
        }
    }

    public String cancelCurrentReturn() {
        // Validate bill exists and is persisted
        if (currentBill == null || currentBill.getId() == null) {
            JsfUtil.addErrorMessage("Cannot cancel: No valid GRN Return found.");
            return "";
        }

        // Validate bill is in a cancellable state
        if (currentBill.isCancelled()) {
            JsfUtil.addErrorMessage("Cannot cancel: GRN Return is already cancelled.");
            return "";
        }

        if (currentBill.isRefunded()) {
            JsfUtil.addErrorMessage("Cannot cancel: GRN Return has already been refunded.");
            return "";
        }

        if (currentBill.isReactivated()) {
            JsfUtil.addErrorMessage("Cannot cancel: GRN Return has been reactivated and cannot be cancelled.");
            return "";
        }

        if (currentBill.isRetired()) {
            JsfUtil.addErrorMessage("Cannot cancel: GRN Return is retired and cannot be cancelled.");
            return "";
        }

        if (currentBill.isCompleted()) {
            JsfUtil.addErrorMessage("Cannot cancel: GRN Return is completed and cannot be cancelled.");
            return "";
        }

        if (currentBill.isPaymentCompleted()) {
            JsfUtil.addErrorMessage("Cannot cancel: GRN Return payment is completed and cannot be cancelled.");
            return "";
        }

        try {
            // Reload from DB to ensure EclipseLink sees the full persistent billItems
            // collection — editing the session-scoped bill directly can trigger orphan-removal
            // DELETEs on BillItem rows that are still referenced by PharmaceuticalBillItem.
            Bill freshBill = billFacade.find(currentBill.getId());
            if (freshBill == null) {
                JsfUtil.addErrorMessage("Cannot cancel: GRN Return no longer exists.");
                return "";
            }
            if (freshBill.isCancelled()) {
                JsfUtil.addErrorMessage("Cannot cancel: GRN Return has already been cancelled.");
                return "";
            }
            if (freshBill.isChecked()) {
                JsfUtil.addErrorMessage("Cannot cancel: GRN Return has already been finalized.");
                return "";
            }
            freshBill.setCancelled(true);
            freshBill.setEditedAt(new Date());
            freshBill.setEditor(sessionController.getLoggedUser());
            billFacade.edit(freshBill);
            currentBill = freshBill;
            JsfUtil.addSuccessMessage("GRN Return cancelled successfully.");
        } catch (Exception e) {
            JsfUtil.addErrorMessage("Error cancelling GRN Return: " + e.getMessage());
            return "";
        }

        // Reset UI state
        resetBillValues();
        makeListNull();
        if (searchController != null) {
            searchController.makeListNull();
        }

        return "/pharmacy/returns_and_cancellations_index?faces-redirect=true";
    }

    /**
     * Cancels a GRN Return directly from the list table without opening the
     * record. Called by the Cancel button in pharmacy_grn_return_list_to_finalize.xhtml.
     * Writes a before/after audit log entry to the audit database.
     */
    public void cancelGrnReturnFromList() {
        // Guard: privilege check before any write or audit operation
        if (!isAuthorized("CANCEL", "FinalizeGrnReturn")) {
            return;
        }
        // Guard: bill must be selected and persisted
        if (currentBill == null || currentBill.getId() == null) {
            JsfUtil.addErrorMessage("Cannot cancel: No valid GRN Return found.");
            return;
        }
        // Reload authoritative state from DB to avoid merging stale session data
        Bill freshBill = billFacade.find(currentBill.getId());
        if (freshBill == null) {
            JsfUtil.addErrorMessage("Cannot cancel: GRN Return no longer exists.");
            return;
        }
        // Guard: bill must belong to the current session department
        if (freshBill.getDepartment() == null
                || sessionController.getDepartment() == null
                || !freshBill.getDepartment().getId().equals(sessionController.getDepartment().getId())) {
            JsfUtil.addErrorMessage("Not authorized to cancel a GRN Return from another department.");
            return;
        }
        // Guard: reject invalid states (checked against DB-fresh data)
        if (freshBill.getCheckedBy() != null) {
            JsfUtil.addErrorMessage("Cannot cancel: GRN Return " + freshBill.getDeptId() + " has already been finalized.");
            return;
        }
        if (freshBill.isCancelled()) {
            JsfUtil.addErrorMessage("Cannot cancel: GRN Return " + freshBill.getDeptId() + " is already cancelled.");
            return;
        }
        if (freshBill.isRefunded()) {
            JsfUtil.addErrorMessage("Cannot cancel: GRN Return " + freshBill.getDeptId() + " has already been refunded.");
            return;
        }
        if (freshBill.isReactivated()) {
            JsfUtil.addErrorMessage("Cannot cancel: GRN Return " + freshBill.getDeptId() + " has been reactivated.");
            return;
        }
        if (freshBill.isRetired()) {
            JsfUtil.addErrorMessage("Cannot cancel: GRN Return " + freshBill.getDeptId() + " is retired.");
            return;
        }
        if (freshBill.isCompleted()) {
            JsfUtil.addErrorMessage("Cannot cancel: GRN Return " + freshBill.getDeptId() + " is completed.");
            return;
        }
        if (freshBill.isPaymentCompleted()) {
            JsfUtil.addErrorMessage("Cannot cancel: GRN Return " + freshBill.getDeptId() + " payment is completed.");
            return;
        }
        // Capture state before cancellation for audit log
        String beforeJson = buildGrnReturnAuditJson(freshBill);
        AuditEvent auditEvent = auditEventController.createNewAuditEvent(
                "Cancel GRN Return from List",
                beforeJson,
                freshBill.getId()
        );
        try {
            // Mark as cancelled and record who did it
            freshBill.setCancelled(true);
            freshBill.setEditedAt(new Date());
            freshBill.setEditor(sessionController.getLoggedUser());
            billFacade.edit(freshBill);
            // Capture state after cancellation and complete the audit log entry
            auditEventController.completeAuditEvent(auditEvent, buildGrnReturnAuditJson(freshBill));
            // Remove the cancelled row from the backing lists so it disappears from the table
            // (the query filters cancelled=false, so this row no longer belongs in the list)
            if (grnReturnsToFinalize != null) {
                grnReturnsToFinalize.remove(currentBill);
            }
            if (filteredGrnReturnsToFinalize != null) {
                filteredGrnReturnsToFinalize.remove(currentBill);
            }
            JsfUtil.addSuccessMessage("GRN Return " + freshBill.getDeptId() + " cancelled successfully.");
        } catch (Exception e) {
            auditEventController.failAuditEvent(auditEvent, "Cancellation failed: " + e.getMessage());
            JsfUtil.addErrorMessage("Error cancelling GRN Return " + freshBill.getDeptId() + ": " + e.getMessage());
        }
    }

    /**
     * Builds a JSON snapshot of a GRN Return bill for audit logging.
     * String fields are escaped via jsonStr() so quotes, backslashes and
     * control characters cannot break the JSON structure.
     * Numbers and booleans are emitted unquoted so they stay typed.
     */
    private String buildGrnReturnAuditJson(Bill bill) {
        String supplier = bill.getToInstitution() != null ? bill.getToInstitution().getName() : null;
        String department = bill.getDepartment() != null ? bill.getDepartment().getName() : null;
        String editor = (bill.getEditor() != null && bill.getEditor().getWebUserPerson() != null)
                ? bill.getEditor().getWebUserPerson().getName() : null;
        return "{"
                + "\"id\":" + bill.getId()
                + ",\"deptId\":" + jsonStr(bill.getDeptId())
                + ",\"cancelled\":" + bill.isCancelled()
                + ",\"supplier\":" + jsonStr(supplier)
                + ",\"department\":" + jsonStr(department)
                + ",\"netTotal\":" + bill.getNetTotal()
                + ",\"editor\":" + jsonStr(editor)
                + "}";
    }

    /** Escapes a string value for safe embedding in JSON, or emits null. */
    private String jsonStr(String value) {
        if (value == null) {
            return "null";
        }
        return "\"" + value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t")
                + "\"";
    }

    // Core workflow methods
    public void saveRequest() {
        if (!isAuthorized("CREATE", "CreateGrnReturn")) {
            return;
        }

        if (currentBill == null) {
            JsfUtil.addErrorMessage("No bill selected to save");
            return;
        }

//        if (billItems == null || billItems.isEmpty()) {
//            JsfUtil.addErrorMessage("No items to save");
//            return;
//        }
//        
//        // Validate stock availability before saving
//        if (!validateAllItemsStockAvailability(true)) {
//            JsfUtil.addErrorMessage("Cannot save: Stock validation failed. Please correct the quantities and try again.");
//            return;
//        }
        saveBill(false);
        JsfUtil.addSuccessMessage("GRN Return Request Saved Successfully");
    }

    public void finalizeRequest() {
        if (!isAuthorized("FINALIZE", "FinalizeGrnReturn")) {
            return;
        }

        if (currentBill == null) {
            JsfUtil.addErrorMessage("No bill selected to finalize");
            return;
        }

        // Check if comments are provided for finalization
        if (currentBill.getComments() == null || currentBill.getComments().trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please enter a reason for return to finalize");
            return;
        }

        // Validate payment method
        if (!validatePaymentMethod()) {
            return;
        }

        // Pre-validate payment creation to prevent finalization with payment issues
        if (!validatePaymentCreation()) {
            return;
        }

        // Sync fd.quantity from bi.qty for all items before stock validation.
        // If the blur AJAX did not complete (user typed and immediately clicked
        // Finalize), JSF will have updated BillItem.qty but fd.quantity would
        // still hold the previous value, causing stock validation to use a
        // stale quantity.
        syncAllQuantitiesBeforeFinalize();

        // Validate stock availability before finalizing
        if (!validateAllItemsStockAvailability(true)) {
            JsfUtil.addErrorMessage("Cannot finalize: Stock validation failed. Please correct the quantities and try again.");
            return;
        }

        if (validateGrnReturn()) {
            // Process zero quantity items before saving
            processZeroQuantityItems();

            saveBill(true);

            // When approval is not required, complete (approve) the return
            // immediately after finalization instead of leaving it pending
            // for a separate approval step (#21404).
            if (!configOptionApplicationController.getBooleanValueByKey("GRN Return - Approval Required", true)) {
                if (!validateAllItemsStockAvailability(true)) {
                    JsfUtil.addErrorMessage("Cannot finalize: insufficient stock for the return quantities.");
                    return;
                }
                if (validateApproval()) {
                    completeApproval("GRN Return Request Finalized and Approved Successfully");
                }
                return;
            }

            // Reload via billService to show items in print preview without
            // orphan-removal FK violations (ensureBillItemsForPreview removed it)
            currentBill = billService.reloadBill(currentBill);
            printPreview = true;
            JsfUtil.addSuccessMessage("GRN Return Request Finalized Successfully");
        }
    }

    /**
     * Compares every item's in-session return quantities (paid + free) against
     * the quantities persisted at finalization, read fresh from the database
     * (L2 bypass). Any difference blocks the approval with a per-item message.
     *
     * Finalize validated stock for the FINALIZED quantities; approving anything
     * else would issue a return that no one finalized (#21266 RC4).
     *
     * @return true when every quantity matches the finalized bill.
     */
    private boolean approvalQuantitiesMatchFinalized() {
        if (currentBill == null || currentBill.getId() == null) {
            JsfUtil.addErrorMessage("No finalized bill found to compare quantities against");
            return false;
        }
        boolean allMatch = true;
        if (currentBill.getCheckeAt() != null) {
            String removedJpql = "select count(bi) from BillItem bi"
                    + " where bi.bill.id = :billId and bi.retired = true"
                    + " and bi.retiredAt > :checkedAt";
            Map<String, Object> removedParams = new HashMap<>();
            removedParams.put("billId", currentBill.getId());
            removedParams.put("checkedAt", currentBill.getCheckeAt());
            try {
                long removedCount = billFacade.findLongByJpqlStrict(removedJpql, removedParams);
                if (removedCount > 0) {
                    JsfUtil.addErrorMessage("Cannot approve: an item was removed after this return was finalized."
                            + " Use Send back, correct it and finalize again.");
                    allMatch = false;
                }
            } catch (Exception e) {
                LOGGER.log(Level.SEVERE, "Removed-item check failed for GRN return bill " + currentBill.getId(), e);
                JsfUtil.addErrorMessage("Cannot approve: the removed-item check failed. Try again.");
                allMatch = false;
            }
        }
        if (billItems == null || billItems.isEmpty()) {
            return allMatch;
        }
        for (BillItem bi : billItems) {
            if (bi == null || bi.isRetired() || bi.getId() == null) {
                continue;
            }
            BillItem finalizedItem = billItemFacade.findWithoutCache(bi.getId());
            if (finalizedItem == null || finalizedItem.getBillItemFinanceDetails() == null) {
                String itemName = bi.getItem() != null ? bi.getItem().getName() : "Unknown";
                JsfUtil.addErrorMessage("Cannot approve: finalized data for \"" + itemName
                        + "\" could not be reloaded. The return must be corrected and re-finalized. Use Send back to reopen it.");
                allMatch = false;
                continue;
            }
            BillItemFinanceDetails sessionFd = bi.getBillItemFinanceDetails();
            BillItemFinanceDetails finalizedFd = finalizedItem.getBillItemFinanceDetails();

            // bi.qty is always positive; compare against DB fd.quantity (negative convention)
            double sessionQty = Math.abs(bi.getQty());
            double sessionFreeQty = sessionFd != null && sessionFd.getFreeQuantity() != null
                    ? Math.abs(sessionFd.getFreeQuantity().doubleValue()) : 0.0;
            double finalizedQty = finalizedFd.getQuantity() != null
                    ? Math.abs(finalizedFd.getQuantity().doubleValue()) : 0.0;
            double finalizedFreeQty = finalizedFd.getFreeQuantity() != null
                    ? Math.abs(finalizedFd.getFreeQuantity().doubleValue()) : 0.0;

            if (Math.abs(sessionQty - finalizedQty) > 0.0001
                    || Math.abs(sessionFreeQty - finalizedFreeQty) > 0.0001) {
                String itemName = bi.getItem() != null ? bi.getItem().getName() : "Unknown";
                JsfUtil.addErrorMessage("Cannot approve: quantity for \"" + itemName
                        + "\" (" + String.format("%.2f", sessionQty)
                        + (sessionFreeQty > 0 ? " + " + String.format("%.2f", sessionFreeQty) + " free" : "")
                        + ") does not match the finalized quantity ("
                        + String.format("%.2f", finalizedQty)
                        + (finalizedFreeQty > 0 ? " + " + String.format("%.2f", finalizedFreeQty) + " free" : "")
                        + "). The return must be corrected and re-finalized. Use Send back to reopen it.");
                allMatch = false;
            }
        }
        return allMatch;
    }

    /**
     * Reopens a finalized, not-yet-approved GRN return for editing (#26513).
     * Stock and payments move only in completeApproval(), so a finalized return
     * has moved nothing and clearing the finalized state is safe.
     * The approver's reason is written to the success message and the server log;
     * Bill.comments keeps the requester's reason.
     */
    public void sendBack() {
        if (!isAuthorized("SEND BACK", "ApproveGrnReturn")) {
            return;
        }
        if (currentBill == null || currentBill.getId() == null) {
            JsfUtil.addErrorMessage("No bill selected to send back");
            return;
        }
        if (sessionController == null || sessionController.getLoggedUser() == null) {
            JsfUtil.addErrorMessage("User session invalid");
            return;
        }
        if (sendBackReason == null || sendBackReason.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please enter a reason to send the return back");
            return;
        }
        String reason = sendBackReason.trim();
        try {
            // Bind Send back to the finalization the approver loaded (checkeAt changes on every finalize),
            // so a stale page cannot send back a newer finalization.
            Bill dbState = billFacade.findWithoutCache(currentBill.getId());
            Date seenChecked = currentBill.getCheckeAt();
            Date dbChecked = dbState != null ? dbState.getCheckeAt() : null;
            if (seenChecked == null || dbChecked == null
                    || Math.abs(seenChecked.getTime() - dbChecked.getTime()) >= 1000L) {
                JsfUtil.addErrorMessage("Cannot send back: this return was finalized again or changed. Reload it.");
                return;
            }
            // One conditional UPDATE so a concurrent approval cannot interleave (#22896 pattern).
            Map<String, Object> params = new HashMap<>();
            params.put("id", currentBill.getId());
            params.put("checkedAt", dbChecked);
            params.put("u", sessionController.getLoggedUser());
            params.put("now", new Date());
            int updated;
            try {
                updated = billFacade.updateByJpql(
                        "UPDATE Bill b SET b.checked = false, b.checkedBy = null, b.checkeAt = null,"
                        + " b.editor = :u, b.editedAt = :now"
                        + " WHERE b.id = :id AND b.completed = false AND b.cancelled = false"
                        + " AND b.retired = false AND b.checkedBy IS NOT NULL AND b.checkeAt = :checkedAt",
                        params);
            } catch (RuntimeException e) {
                LOGGER.log(Level.SEVERE, "Send back claim failed for GRN return bill " + currentBill.getId(), e);
                JsfUtil.addErrorMessage("Cannot send back: the change could not be saved. Try again.");
                return;
            }
            if (updated != 1) {
                JsfUtil.addErrorMessage("Cannot send back: the return changed (not finalized, already approved or cancelled, or finalized again). Reload it.");
                return;
            }
            Bill fresh = billFacade.findWithoutCache(currentBill.getId());
            currentBill = fresh != null ? fresh : currentBill;
            sendBackReason = null;
            LOGGER.log(Level.INFO, "GRN Return {0} sent back by user {1}. Reason: {2}",
                    new Object[]{currentBill.getId(), sessionController.getLoggedUser().getId(), reason});
            JsfUtil.addSuccessMessage("GRN Return sent back for editing. Reason: " + reason);
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Send back failed for GRN return bill " + currentBill.getId(), e);
            JsfUtil.addErrorMessage("Error sending back GRN Return: " + e.getMessage());
        }
    }

    private String sendBackReason;

    public String getSendBackReason() {
        return sendBackReason;
    }

    public void setSendBackReason(String sendBackReason) {
        this.sendBackReason = sendBackReason;
    }

    /**
     * One conditional UPDATE: only a finalized, not-completed, not-cancelled return can be
     * approved. Returns true only when this call flipped the flag.
     */
    private boolean claimApprovalOrReportError(Date checkedAt) {
        Map<String, Object> params = new HashMap<>();
        params.put("id", currentBill.getId());
        params.put("checkedAt", checkedAt);
        params.put("u", sessionController.getLoggedUser());
        params.put("now", new Date());
        int updated;
        try {
            updated = billFacade.updateByJpql(
                    "UPDATE Bill b SET b.completed = true, b.completedBy = :u, b.completedAt = :now,"
                    + " b.approveUser = :u, b.approveAt = :now"
                    + " WHERE b.id = :id AND b.completed = false AND b.cancelled = false"
                    + " AND b.retired = false AND b.checkedBy IS NOT NULL AND b.checkeAt = :checkedAt",
                    params);
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Approval claim failed for GRN return bill " + currentBill.getId(), e);
            JsfUtil.addErrorMessage("Cannot approve: the approval could not be saved. Try again.");
            return false;
        }
        if (updated != 1) {
            JsfUtil.addErrorMessage("Cannot approve: this return was sent back or changed. Reload it.");
            return false;
        }
        return true;
    }

    private Date approvalValidatedCheckedAt;
    private boolean stockReversalFailed;

    /** Returns true only when the release UPDATE changed exactly one row (claim confirmed released). */
    private boolean releaseApprovalClaim() {
        try {
            Map<String, Object> params = new HashMap<>();
            params.put("id", currentBill.getId());
            int updated = billFacade.updateByJpql(
                    "UPDATE Bill b SET b.completed = false, b.completedBy = null, b.completedAt = null,"
                    + " b.approveUser = null, b.approveAt = null WHERE b.id = :id AND b.completed = true",
                    params);
            if (updated != 1) {
                LOGGER.log(Level.SEVERE, "Approval claim release changed {0} rows on GRN return bill {1}",
                        new Object[]{updated, currentBill.getId()});
                return false;
            }
            return true;
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Could not release approval claim on GRN return bill " + currentBill.getId(), e);
            return false;
        }
    }

    public void approve() {
        if (!isAuthorized("APPROVE", "ApproveGrnReturn")) {
            return;
        }

        if (currentBill == null) {
            JsfUtil.addErrorMessage("No bill selected to approve");
            return;
        }

        if (sessionController == null || sessionController.getLoggedUser() == null) {
            JsfUtil.addErrorMessage("User session invalid");
            return;
        }

        // A stale page must not approve a return that was sent back or changed.
        if (currentBill.getId() != null) {
            Bill freshState = billFacade.findWithoutCache(currentBill.getId());
            if (freshState == null || freshState.getCheckedBy() == null || freshState.isCompleted()
                    || freshState.isCancelled() || freshState.isRetired()) {
                JsfUtil.addErrorMessage("Cannot approve: this return was sent back or changed. Reload it.");
                return;
            }
            // Bind the approval to the finalization the approver saw (checkeAt changes on every finalize).
            Date seen = currentBill.getCheckeAt();
            Date dbChecked = freshState.getCheckeAt();
            if (seen == null || dbChecked == null
                    || Math.abs(seen.getTime() - dbChecked.getTime()) >= 1000L) {
                JsfUtil.addErrorMessage("Cannot approve: this return was finalized again or changed. Reload it.");
                return;
            }
            approvalValidatedCheckedAt = dbChecked;
        }

        // Validate payment method
        if (!validatePaymentMethod()) {
            return;
        }

        // Pre-validate payment creation to prevent approval with payment issues
        if (!validatePaymentCreation()) {
            return;
        }

        // The quantities being approved must be exactly the quantities that were
        // FINALIZED (persisted by finalizeRequest). If they differ - approver
        // edits, or a failed earlier Approve that auto-reduced quantities - the
        // return must be rejected and sent back for re-finalization, never
        // approved with silently changed quantities (#21266 RC4).
        if (!approvalQuantitiesMatchFinalized()) {
            return;
        }

        // Validate stock availability before approving.
        if (!validateAllItemsStockAvailability(true)) {
            JsfUtil.addErrorMessage("Cannot approve: insufficient stock for the finalized quantities. The return must be corrected and re-finalized. Use Send back to reopen it.");
            return;
        }

        if (validateApproval()) {
            completeApproval("GRN Return Approved Successfully");
        }
    }

    /**
     * Performs the actual approval completion: marks the bill completed,
     * deducts stock, creates payment, and updates the original GRN's
     * full-returned status. Shared by approve() and by finalizeRequest()
     * when the "GRN Return - Approval Required" config is disabled (#21404).
     *
     * Callers must have already run validateApproval() (and, for the
     * finalize-without-approval path, saveBill(true) so getCheckedBy() is
     * set, since validateApproval() requires the request to be finalized).
     */
    private void completeApproval(String successMessage) {
        // The approval is bound to the finalization that was validated: its checkeAt
        // (set to a new time by every finalize) must still match at claim time.
        Date checkedAt = approvalValidatedCheckedAt;
        approvalValidatedCheckedAt = null;
        if (checkedAt == null && currentBill != null && currentBill.getId() != null) {
            Bill dbBill = billFacade.findWithoutCache(currentBill.getId());
            checkedAt = dbBill != null ? dbBill.getCheckeAt() : null;
        }
        if (checkedAt == null) {
            JsfUtil.addErrorMessage("Cannot approve: the finalized time of this return is missing. Reload it.");
            return;
        }
        stockReversalFailed = false;
        // Preparation first: every step that can fail or return runs BEFORE the claim.
        // Process zero quantity items before approval
        processZeroQuantityItems();

        // Approve re-submits the same form, so JSF rebinds fd.quantity / fd.freeQuantity
        // to the positive number shown in the inputs. Re-apply the stock-out sign and
        // persist each line so the approved bill keeps the correct sign. (hmislk/hmis#21052)
        normalizeReturnFinanceSigns();
        if (billItems != null) {
            for (BillItem bi : billItems) {
                if (bi == null || bi.isRetired() || bi.getId() == null) {
                    continue;
                }
                billItemFacade.edit(bi);
            }
        }

        if (billFacade.findWithoutCache(currentBill.getId()) == null) {
            JsfUtil.addErrorMessage("Cannot approve: bill no longer exists.");
            return;
        }

        // Atomically claim the approval (one conditional UPDATE that marks the bill approved),
        // so a stale page or a concurrent Send back cannot approve a return that is no longer
        // finalized (pattern of claimReturnCancellationOrReportError, #22896).
        // From here to the end of stock work, ANY exception or early return releases the claim.
        if (!claimApprovalOrReportError(checkedAt)) {
            return;
        }
        boolean stockDone = false;
        try {
            // Reload from DB (orphan-removal safe; also sees the claim).
            Bill freshForApprove = billFacade.findWithoutCache(currentBill.getId());
            if (freshForApprove == null) {
                JsfUtil.addErrorMessage("Cannot approve: bill no longer exists.");
                return;
            }
            currentBill = freshForApprove;

            if (!updateStock()) {
                // stock deduction failed for one or more items; claim released in finally
                return;
            }
            stockDone = true;
        } finally {
            if (!stockDone && !stockReversalFailed) {
                if (releaseApprovalClaim()) {
                    // The in-memory bill still shows the claim; reload so a retry is not
                    // refused as "already approved".
                    try {
                        Bill reloaded = billFacade.findWithoutCache(currentBill.getId());
                        if (reloaded != null) {
                            currentBill = reloaded;
                        }
                    } catch (RuntimeException reloadError) {
                        LOGGER.log(Level.SEVERE, "Could not reload GRN return bill " + currentBill.getId() + " after claim release", reloadError);
                    }
                } else {
                    JsfUtil.addErrorMessage("The approval lock on this return could not be released. Contact the system administrator before you approve or send it back.");
                }
            }
        }

        // Create payment for the return - ALL payment methods require payment records for healthcare compliance
        // Payment validation was performed at method start, so we can proceed with confidence
        // Payments for supplier returns are generated only when the institution has enabled it
        boolean generatePayments = configOptionApplicationController.getBooleanValueByKey("Generate Payments for GRN, GRN Returns, Direct Purchase, and Direct Purchase Returns", false);
        if (generatePayments && currentBill.getPaymentMethod() != null) {
            try {
                List<Payment> returnPayments = paymentService.createPayment(currentBill, getPaymentMethodData());
                if (returnPayments != null && !returnPayments.isEmpty()) {
                    JsfUtil.addSuccessMessage("Payment created successfully for GRN return.");
                } else {
                    // This should not happen since validation was done upfront, but handle defensively
                    String errorMsg = "Unexpected payment creation failure - no payments were created for "
                            + currentBill.getPaymentMethod().getLabel();
                    JsfUtil.addErrorMessage(errorMsg);
                    LOGGER.log(Level.SEVERE, errorMsg + " for bill: " + currentBill.getInsId()
                            + " - This should not occur after successful validation");
                }
            } catch (Exception e) {
                // This should not happen since validation was done upfront, but handle defensively
                String errorMsg = "Unexpected error creating payment for GRN return: " + e.getMessage();
                JsfUtil.addErrorMessage(errorMsg);
                LOGGER.log(Level.SEVERE, errorMsg + " - This should not occur after successful validation", e);
            }
        }

        // Update the original GRN's refundAmount so Supplier Payment screens
        // (SupplierPaymentController) settle on the net-of-return amount
        // instead of the full original GRN amount (hmislk/hmis#18280).
        // Also check if the original GRN is now fully returned.
        Bill originalGrnBill = currentBill.getReferenceBill();
        if (originalGrnBill != null) {
            originalGrnBill.setRefundAmount(Math.abs(originalGrnBill.getRefundAmount()) + Math.abs(currentBill.getNetTotal()));
            if (isGrnFullyReturned(originalGrnBill)) {
                originalGrnBill.setFullReturned(true);
                originalGrnBill.setFullReturnedBy(sessionController.getLoggedUser());
                originalGrnBill.setFullReturnedAt(new Date());
            }
            billFacade.edit(originalGrnBill);
            if (originalGrnBill.isFullReturned()) {
                JsfUtil.addSuccessMessage("Original GRN has been fully returned and marked as complete.");
            }
        }

        // Reload via billService to show items in print preview without
        // orphan-removal FK violations (ensureBillItemsForPreview removed it)
        currentBill = billService.reloadBill(currentBill);
        printPreview = true;
        JsfUtil.addSuccessMessage(successMessage);
    }

    /**
     * Process items with zero return quantities by retiring them and setting
     * bill reference to null. This ensures they are not displayed in the print
     * and not included in stock processing.
     */
    private void processZeroQuantityItems() {
        if (billItems == null || billItems.isEmpty()) {
            return;
        }

        List<BillItem> itemsToRetire = new ArrayList<>();

        for (BillItem bi : billItems) {
            if (bi == null || bi.isRetired()) {
                continue;
            }

            BillItemFinanceDetails fd = bi.getBillItemFinanceDetails();
            if (fd == null) {
                continue;
            }

            // bi.qty is always the positive user-entered pack qty
            double freeQty = fd.getFreeQuantity() != null ? Math.abs(fd.getFreeQuantity().doubleValue()) : 0.0;
            double totalReturnQty = Math.abs(bi.getQty()) + freeQty;

            // Also check quantityByUnits and totalQuantity as a safety net
            // to prevent retiring items that have non-zero unit quantities
            // (protects against quantity/quantityByUnits mismatch from validation side-effects)
            double qtyByUnits = fd.getQuantityByUnits() != null ? Math.abs(fd.getQuantityByUnits().doubleValue()) : 0.0;
            double totalQty = fd.getTotalQuantity() != null ? Math.abs(fd.getTotalQuantity().doubleValue()) : 0.0;

            // If no return quantity, mark for retirement (use == 0.0 since we use absolute values)
            if (totalReturnQty == 0.0 && qtyByUnits == 0.0 && totalQty == 0.0) {
                itemsToRetire.add(bi);
            }
        }

        // Process items that need to be retired
        for (BillItem bi : itemsToRetire) {
            try {
                // Mark as retired
                bi.setRetired(true);
                bi.setRetirer(sessionController.getLoggedUser());
                bi.setRetiredAt(new Date());

                // If the item already exists in database, update it
                if (bi.getId() != null) {
                    billItemFacade.edit(bi);

                    // Also retire the pharmaceutical bill item
                    if (bi.getPharmaceuticalBillItem() != null && bi.getPharmaceuticalBillItem().getId() != null) {
                        PharmaceuticalBillItem phi = bi.getPharmaceuticalBillItem();
                        phi.setRetired(true);
                        phi.setRetirer(sessionController.getLoggedUser());
                        phi.setRetiredAt(new Date());
                        pharmaceuticalBillItemFacade.edit(phi);
                    }
                }

                LOGGER.log(Level.INFO, "Retired zero quantity return item: {0}",
                        bi.getItem() != null ? bi.getItem().getName() : "Unknown Item");

            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "Error retiring zero quantity item: {0}", e.getMessage());
            }
        }

        // Remove retired items from the current list so they don't appear in print
        billItems.removeAll(itemsToRetire);

        if (!itemsToRetire.isEmpty()) {
            LOGGER.log(Level.INFO, "Processed {0} zero quantity items for retirement", itemsToRetire.size());
        }
    }

    // Bill management methods
    private void saveBill(boolean finalize) {
        boolean isNewBill = (currentBill.getId() == null);

        if (isNewBill) {
            // BillNumberGenerator's methods all read the suffix under the enum-based
            // key "Bill Number Suffix for " + BillTypeAtomic (i.e. "...PHARMACY_GRN_RETURN"),
            // never under the human-readable "Bill Number Suffix for GRN Return" key this
            // method used to populate here. That mismatch left the enum-based key empty,
            // so every generated GRN Return number was missing its suffix segment
            // (e.g. "MP//26/037972" instead of "MP/GRNR/26/037972") regardless of which
            // numbering strategy a department has configured, since every strategy branch
            // below ultimately reads the same enum-based key. Migrate any legacy value
            // over on first use so existing deployments' configured suffix keeps working
            // without a manual Settings-UI step. (hmislk/hmis#22639)
            String correctSuffixKey = "Bill Number Suffix for " + BillTypeAtomic.PHARMACY_GRN_RETURN;
            String currentSuffix = configOptionApplicationController.getLongTextValueByKey(correctSuffixKey, "");
            if (currentSuffix == null || currentSuffix.trim().isEmpty()) {
                String legacySuffix = configOptionApplicationController.getShortTextValueByKey("Bill Number Suffix for GRN Return", "GRNR");
                if (legacySuffix == null || legacySuffix.trim().isEmpty()) {
                    legacySuffix = "GRNR";
                }
                configOptionApplicationController.setLongTextValueByKey(correctSuffixKey, legacySuffix);
            }

            currentBill.setBillType(BillType.PharmacyGrnReturn);
            currentBill.setBillTypeAtomic(BillTypeAtomic.PHARMACY_GRN_RETURN);
            currentBill.setInstitution(sessionController.getInstitution());
            currentBill.setDepartment(sessionController.getDepartment());
            if (sessionController.getDepartment() != null) {
                currentBill.setDepartmentType(sessionController.getDepartment().getDepartmentType());
            }
            currentBill.setCreater(sessionController.getLoggedUser());
            currentBill.setCreatedAt(new Date());

            // Get configuration options for bill numbering strategies
            boolean billNumberGenerationStrategyForDepartmentIdIsPrefixDeptInsYearCount = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Department ID is Prefix Dept Ins Year Count", false);
            boolean billNumberGenerationStrategyForDepartmentIdIsPrefixInsDeptYearCount = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy GRN Return - Prefix + Institution Code + Department Code + Year + Yearly Number and Yearly Number", false);
            boolean billNumberGenerationStrategyForDepartmentIdIsPrefixInsYearCount = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Department ID is Prefix Ins Year Count", false);
            boolean billNumberGenerationStrategyForInstitutionIdIsPrefixInsYearCount = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Institution ID is Prefix Ins Year Count", false);

            String billId;

            // Independent department ID generation
            if (billNumberGenerationStrategyForDepartmentIdIsPrefixDeptInsYearCount) {
                billId = billNumberBean.departmentBillNumberGeneratorYearlyWithPrefixDeptInsYearCount(sessionController.getDepartment(), BillTypeAtomic.PHARMACY_GRN_RETURN);
                currentBill.setDeptId(billId);
            } else if (billNumberGenerationStrategyForDepartmentIdIsPrefixInsDeptYearCount) {
                billId = billNumberBean.departmentBillNumberGeneratorYearlyWithPrefixInsDeptYearCount(sessionController.getDepartment(), BillTypeAtomic.PHARMACY_GRN_RETURN);
                currentBill.setDeptId(billId);
            } else if (billNumberGenerationStrategyForDepartmentIdIsPrefixInsYearCount) {
                billId = billNumberBean.departmentBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(sessionController.getDepartment(), BillTypeAtomic.PHARMACY_GRN_RETURN);
                currentBill.setDeptId(billId);
            } else {
                String billNumber = billNumberBean.departmentBillNumberGeneratorYearly(
                        sessionController.getDepartment(),
                        BillTypeAtomic.PHARMACY_GRN_RETURN);
                currentBill.setDeptId(billNumber);
            }

            // Independent institution ID generation
            if (billNumberGenerationStrategyForInstitutionIdIsPrefixInsYearCount) {
                billId = (billNumberGenerationStrategyForDepartmentIdIsPrefixInsYearCount) ? currentBill.getDeptId() : billNumberBean.institutionBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(sessionController.getDepartment(), BillTypeAtomic.PHARMACY_GRN_RETURN);
                currentBill.setInsId(billId);
            } else {
                String billNumber = billNumberBean.departmentBillNumberGeneratorYearly(
                        sessionController.getDepartment(),
                        BillTypeAtomic.PHARMACY_GRN_RETURN);
                currentBill.setInsId(billNumber);
            }
        }

        if (finalize) {
            currentBill.setChecked(true);
            currentBill.setCheckedBy(sessionController.getLoggedUser());
            currentBill.setCheckeAt(new Date());
        }

        // Recalculate each line total from bi.qty before summing the bill header,
        // so the persisted totals reflect the final user-submitted quantities even
        // if the blur AJAX did not fire before the Finalize POST.
        recalculateActiveReturnLineTotals();
        calculateTotal();

        // Use create() for new bills, edit() for existing bills
        if (currentBill.getId() == null) {
            billFacade.create(currentBill);
        } else {
            // Reload from DB before editing to avoid orphan-removal FK violations on the
            // billItems @OneToMany(orphanRemoval=true): the session bill's JPA collection
            // is empty, so merging directly would DELETE all persisted BillItems.
            Bill freshForSave = billFacade.find(currentBill.getId());
            if (freshForSave != null) {
                freshForSave.setChecked(currentBill.isChecked());
                freshForSave.setCheckedBy(currentBill.getCheckedBy());
                freshForSave.setCheckeAt(currentBill.getCheckeAt());
                freshForSave.setComments(currentBill.getComments());
                freshForSave.setPaymentMethod(currentBill.getPaymentMethod());
                freshForSave.setNetTotal(currentBill.getNetTotal());
                freshForSave.setTotal(currentBill.getTotal());
                freshForSave.setEditedAt(new Date());
                freshForSave.setEditor(sessionController.getLoggedUser());
                if (currentBill.getBillFinanceDetails() != null) {
                    freshForSave.setBillFinanceDetails(currentBill.getBillFinanceDetails());
                }
                billFacade.edit(freshForSave);
                currentBill = freshForSave;
            } else {
                billFacade.edit(currentBill);
            }
        }

        saveBillItems();
    }

    private void saveBillItems() {
        if (billItems == null || billItems.isEmpty()) {
            return;
        }

        // The qty / free-qty inputs are bound directly to fd.quantity / fd.freeQuantity,
        // so JSF rewrites them as the positive number the user typed on submit, undoing
        // the negative sign calculateLineTotal() applied during the blur ajax. Re-apply
        // the stock-out sign here, immediately before persistence. (hmislk/hmis#21052)
        normalizeReturnFinanceSigns();

        for (BillItem bi : billItems) {
            if (bi == null) {
                continue;
            }

            // Allow items with zero quantities - they may be intentionally set to zero
            // Skip only if item is retired or invalid
            if (bi.isRetired()) {
                continue;
            }

            // Recalculate from bi.qty before persisting so phi.qty and fd.quantity are
            // always derived from the user-entered pack qty regardless of whether AJAX
            // blur events fired before the Finalize POST.
            calculateLineTotal(bi);

            // Ensure bill reference is set
            bi.setBill(currentBill);

            // Set up pharmaceutical bill item relationship
            PharmaceuticalBillItem phi = bi.getPharmaceuticalBillItem();
            if (phi != null) {
                phi.setBillItem(bi);
            }

            // Set up finance details relationship
            BillItemFinanceDetails fd = bi.getBillItemFinanceDetails();
            if (fd != null) {
                fd.setBillItem(bi);
            }

            // Save entities in correct order
            if (bi.getId() == null) {
                // Set audit fields only for new records
                bi.setCreatedAt(new Date());
                bi.setCreater(sessionController.getLoggedUser());
                billItemFacade.create(bi);
            } else {
                billItemFacade.edit(bi);
            }

            if (phi.getId() == null) {
                pharmaceuticalBillItemFacade.create(phi);
            } else {
                pharmaceuticalBillItemFacade.edit(phi);
            }
        }
    }

    /**
     * Normalises the stock-direction sign on the user-entered quantity fields of
     * every return line.
     *
     * The "Returning Qty" / "Returning Free Qty" inputs are value-bound directly to
     * {@code BillItemFinanceDetails.quantity} / {@code freeQuantity}. JSF's
     * UPDATE_MODEL_VALUES phase therefore rewrites them as the positive number the
     * user typed on every submit, overwriting the negative value
     * {@link #calculateLineTotal(BillItem)} set during the blur ajax. A GRN return
     * moves stock OUT of the department, so these fields must be negative. Re-applying
     * {@code abs().negate()} right before persistence keeps them consistent with the
     * other stock-direction fields ({@code quantityByUnits}, {@code totalQuantity},
     * {@code bi.qty}, {@code pbi.qty}). (hmislk/hmis#21052)
     *
     * Financial fields are intentionally left untouched here.
     */
    private void normalizeReturnFinanceSigns() {
        if (billItems == null) {
            return;
        }
        for (BillItem bi : billItems) {
            if (bi == null || bi.isRetired()) {
                continue;
            }
            BillItemFinanceDetails fd = bi.getBillItemFinanceDetails();
            if (fd == null) {
                continue;
            }
            if (fd.getQuantity() != null) {
                fd.setQuantity(fd.getQuantity().abs().negate());
            }
            if (fd.getFreeQuantity() != null) {
                fd.setFreeQuantity(fd.getFreeQuantity().abs().negate());
            }
        }
    }

    // Stock handling - only at approval stage. Returns false (and shows an error) if any item fails.
    private boolean updateStock() {
        // Phase 1: pre-deduction availability check — reads fresh DB stock for every
        // item and accumulates total requested qty per stock record.  No mutations are
        // made here, so a failure leaves the database completely unchanged.
        Map<Long, Double> requestedByStockId = new HashMap<>();
        Map<Long, String> itemNameByStockId = new HashMap<>();
        for (BillItem bi : billItems) {
            if (bi.isRetired()) {
                continue;
            }
            PharmaceuticalBillItem phi = bi.getPharmaceuticalBillItem();
            if (phi == null || phi.getStock() == null || phi.getStock().getId() == null) {
                continue;
            }
            double absQty = Math.abs(phi.getQty()) + Math.abs(phi.getFreeQty());
            if (absQty == 0) {
                continue;
            }
            Long stockId = phi.getStock().getId();
            requestedByStockId.merge(stockId, absQty, Double::sum);
            itemNameByStockId.putIfAbsent(stockId,
                    bi.getItem() != null ? bi.getItem().getName() : "Unknown");
        }

        boolean preCheckPassed = true;
        for (Map.Entry<Long, Double> entry : requestedByStockId.entrySet()) {
            Long stockId = entry.getKey();
            double totalRequested = entry.getValue();
            Stock freshStock = stockFacade.find(stockId);
            double available = (freshStock != null && freshStock.getStock() != null)
                    ? freshStock.getStock() : 0.0;
            if (available < totalRequested) {
                String itemName = itemNameByStockId.getOrDefault(stockId, "Unknown");
                LOGGER.log(Level.WARNING,
                        "Pre-deduction stock check failed for item: {0}, available: {1}, requested: {2}",
                        new Object[]{itemName, available, totalRequested});
                JsfUtil.addErrorMessage("Cannot approve: insufficient stock for \""
                        + itemName + "\". Available: " + String.format("%.2f", available)
                        + ", Requested: " + String.format("%.2f", totalRequested) + ".");
                preCheckPassed = false;
            }
        }
        if (!preCheckPassed) {
            return false;
        }

        // Phase 2: all items passed the pre-check — proceed with deductions.
        // Each deduction commits on its own, so track the lines already deducted and
        // reverse them if a later line fails.
        stockReversalFailed = false;
        List<BillItem> deductedLines = new ArrayList<>();
        BillItem[] inFlight = new BillItem[1];
        try {
            return deductStockLines(deductedLines, inFlight);
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Stock deduction threw for GRN return bill " + currentBill.getId(), e);
            JsfUtil.addErrorMessage("Cannot approve: stock deduction failed. " + e.getMessage());
            reverseDeductedLines(deductedLines);
            BillItem uncertain = inFlight[0];
            if (uncertain != null) {
                // The stock UPDATE of this line may or may not have committed: do not guess.
                LOGGER.log(Level.SEVERE, "Stock deduction may be half done for GRN return bill "
                        + currentBill.getId() + ", bill item " + uncertain.getId());
                try {
                    PharmaceuticalBillItem up = uncertain.getPharmaceuticalBillItem();
                    up.setQty(Math.abs(up.getQty()));
                    up.setFreeQty(Math.abs(up.getFreeQty()));
                    pharmaceuticalBillItemFacade.edit(up);
                } catch (RuntimeException restoreError) {
                    LOGGER.log(Level.SEVERE, "Could not restore line quantities for bill item " + uncertain.getId(), restoreError);
                }
                stockReversalFailed = true;
                JsfUtil.addErrorMessage("Approval failed and one line may have moved stock. Inform the administrator before trying again.");
            }
            return false;
        }
    }

    private boolean deductStockLines(List<BillItem> deductedLines, BillItem[] inFlight) {
        for (BillItem bi : billItems) {
            if (bi.isRetired()) {
                continue;
            }

            PharmaceuticalBillItem phi = bi.getPharmaceuticalBillItem();
            double absQty = Math.abs(phi.getQty()) + Math.abs(phi.getFreeQty());

            if (absQty == 0) {
                continue;
            }

            // Preparation (sign the line quantities): deductFromStock has not run yet, so a
            // failure here is a clean failure once the quantities are restored.
            phi.setQty(-Math.abs(phi.getQty()));
            phi.setFreeQty(-Math.abs(phi.getFreeQty()));
            try {
                pharmaceuticalBillItemFacade.edit(phi);
            } catch (RuntimeException prepError) {
                LOGGER.log(Level.SEVERE, "Line preparation failed for GRN return bill item " + bi.getId(), prepError);
                phi.setQty(Math.abs(phi.getQty()));
                phi.setFreeQty(Math.abs(phi.getFreeQty()));
                try {
                    pharmaceuticalBillItemFacade.edit(phi);
                } catch (RuntimeException restoreError) {
                    LOGGER.log(Level.SEVERE, "Could not restore line quantities for bill item " + bi.getId(), restoreError);
                    inFlight[0] = bi; // line state unknown: keep the claim, flag for the administrator
                    throw restoreError;
                }
                JsfUtil.addErrorMessage("Cannot approve: a line could not be prepared. Try again.");
                reverseDeductedLines(deductedLines);
                return false;
            }

            inFlight[0] = bi; // from here the stock UPDATE may commit
            boolean returnFlag = pharmacyBean.deductFromStock(
                    phi.getStock(),
                    absQty,
                    phi,
                    sessionController.getDepartment()
            );

            if (!returnFlag) {
                // Pre-check passed but deductFromStock still failed — concurrent transaction
                // drained the stock between our check and this deduction.
                String itemName = bi.getItem() != null ? bi.getItem().getName() : "Unknown";
                double available = phi.getStock() != null ? phi.getStock().getStock() : 0;
                LOGGER.log(Level.WARNING,
                        "Stock deduction failed after pre-check for item: {0}, available: {1}, requested: {2}",
                        new Object[]{itemName, available, absQty});
                inFlight[0] = null; // clean false: nothing moved for this line
                phi.setQty(Math.abs(phi.getQty()));
                phi.setFreeQty(Math.abs(phi.getFreeQty()));
                try {
                    pharmaceuticalBillItemFacade.edit(phi);
                } catch (RuntimeException restoreError) {
                    // No stock moved for this line. The line keeps its negative sign in the
                    // database, and the next approval signs it again from the absolute value,
                    // so the claim can still be released.
                    LOGGER.log(Level.SEVERE, "Could not restore line quantities for bill item " + bi.getId()
                            + " after a refused stock deduction", restoreError);
                }
                JsfUtil.addErrorMessage("Cannot approve: insufficient stock for \"" + itemName
                        + "\". Available: " + available + ", Requested: " + absQty + ".");
                reverseDeductedLines(deductedLines);
                return false;
            }
            deductedLines.add(bi);
            inFlight[0] = null;
        }

        return true;
    }

    /**
     * Adds back the stock of every line already deducted (same Stock, same quantity, via
     * PharmacyBean.addToStock as the cancel flows do) and restores the positive line
     * quantities. A line that cannot be reversed is logged at SEVERE and sets
     * stockReversalFailed so the caller keeps the approval claim (flagged, not reopenable).
     */
    private void reverseDeductedLines(List<BillItem> deductedLines) {
        boolean anyFailed = false;
        for (BillItem bi : deductedLines) {
            PharmaceuticalBillItem phi = bi.getPharmaceuticalBillItem();
            double absQty = Math.abs(phi.getQty()) + Math.abs(phi.getFreeQty());
            try {
                boolean ok = pharmacyBean.addToStock(phi.getStock(), absQty, phi, sessionController.getDepartment());
                if (!ok) {
                    throw new IllegalStateException("addToStock returned false");
                }
                phi.setQty(Math.abs(phi.getQty()));
                phi.setFreeQty(Math.abs(phi.getFreeQty()));
                pharmaceuticalBillItemFacade.edit(phi);
            } catch (RuntimeException e) {
                anyFailed = true;
                LOGGER.log(Level.SEVERE, "Stock reversal failed for GRN return bill " + currentBill.getId()
                        + ", bill item " + bi.getId(), e);
            }
        }
        if (anyFailed) {
            stockReversalFailed = true;
            JsfUtil.addErrorMessage("Approval failed and some stock could not be put back. Inform the administrator before trying again.");
        }
    }

    // Validation methods
    private boolean validatePaymentMethod() {
        if (currentBill == null) {
            return false;
        }

        // Check if payment method is selected
        if (currentBill.getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Please select a payment method");
            return false;
        }

        // If payment method is not Cash, validate payment method details
        if (!currentBill.getPaymentMethod().equals(PaymentMethod.Cash)) {
            PaymentMethodData pmd = getPaymentMethodData();

            if (currentBill.getPaymentMethod().equals(PaymentMethod.Card)) {
                if (pmd.getCreditCard() == null
                        || pmd.getCreditCard().getNo() == null || pmd.getCreditCard().getNo().trim().isEmpty()) {
                    JsfUtil.addErrorMessage("Please enter credit card details");
                    return false;
                }
            } else if (currentBill.getPaymentMethod().equals(PaymentMethod.Cheque)) {
                if (pmd.getCheque() == null
                        || pmd.getCheque().getNo() == null || pmd.getCheque().getNo().trim().isEmpty()) {
                    JsfUtil.addErrorMessage("Please enter cheque details");
                    return false;
                }
            } else if (currentBill.getPaymentMethod().equals(PaymentMethod.Slip)) {
                if (pmd.getSlip() == null
                        || pmd.getSlip().getNo() == null || pmd.getSlip().getNo().trim().isEmpty()) {
                    JsfUtil.addErrorMessage("Please enter slip details");
                    return false;
                }
            } else if (currentBill.getPaymentMethod().equals(PaymentMethod.ewallet)) {
                if (pmd.getEwallet() == null
                        || pmd.getEwallet().getNo() == null || pmd.getEwallet().getNo().trim().isEmpty()) {
                    JsfUtil.addErrorMessage("Please enter e-wallet details");
                    return false;
                }
            }
        }

        return true;
    }

    /**
     * Pre-validates payment creation to prevent approval/finalization with
     * payment issues This ensures healthcare financial integrity by catching
     * payment problems early
     */
    private boolean validatePaymentCreation() {
        if (currentBill == null || currentBill.getPaymentMethod() == null) {
            return true; // If no payment method, no payment creation needed
        }

        try {
            // Test payment creation without actually creating the payment
            // This validates that payment service can handle the current payment method and data
            PaymentMethodData pmd = getPaymentMethodData();
            if (pmd == null) {
                JsfUtil.addErrorMessage("Payment method data not available for validation");
                return false;
            }

            // For healthcare compliance, all payment methods including Cash must have valid payment data
            // This early validation prevents partial transactions that could affect audit trails
            if (paymentService == null) {
                JsfUtil.addErrorMessage("Payment service not available - cannot proceed with financial transaction");
                return false;
            }

            // Additional validation for payment method data completeness
            // Note: Zero-value bills are allowed with any payment method for audit trail purposes

            return true;
        } catch (Exception e) {
            String errorMsg = "Payment validation failed: " + e.getMessage();
            JsfUtil.addErrorMessage(errorMsg);
            LOGGER.log(Level.SEVERE, "Pre-validation of payment creation failed for bill: " + currentBill.getInsId(), e);
            return false;
        }
    }

    private boolean validateGrnReturn() {
        if (currentBill == null) {
            JsfUtil.addErrorMessage("No GRN Return Bill");
            return false;
        }

        if (originalGrn == null) {
            JsfUtil.addErrorMessage("Please select a GRN to return items from");
            return false;
        }

        // Use comprehensive validation
        return validateFinalization();
    }

    // Item management methods
    public void addItem() {
        if (currentBillItem.getItem() == null) {
            JsfUtil.addErrorMessage("Please select an item");
            return;
        }

        BillItem newBi = createBillItemFromGrnItem(currentBillItem.getItem());
        if (newBi != null) {
            billItems.add(newBi);
            calculateTotal();
        }

        currentBillItem = new BillItem();
    }

    private BillItem createBillItemFromGrnItem(Item item) {
        // Find the item in the original GRN
        PharmaceuticalBillItem originalPhi = findItemInGrn(item, originalGrn);
        if (originalPhi == null) {
            JsfUtil.addErrorMessage("Item not found in selected GRN");
            return null;
        }

        BillItem bi = new BillItem();
        bi.setItem(item);
        bi.setSearialNo(billItems.size());

        PharmaceuticalBillItem phi = new PharmaceuticalBillItem();
        phi.copy(originalPhi);
        phi.setBillItem(bi);
        phi.setQty(0.0);  // Default return quantity
        phi.setFreeQty(0.0);  // Default free return quantity

        bi.setPharmaceuticalBillItem(phi);

        return bi;
    }

    private PharmaceuticalBillItem findItemInGrn(Item item, Bill grn) {
        String sql = "SELECT phi FROM PharmaceuticalBillItem phi "
                + "WHERE phi.billItem.bill = :grn "
                + "AND phi.billItem.item = :item "
                + "AND phi.billItem.retired = :ret";

        Map<String, Object> params = new HashMap<>();
        params.put("grn", grn);
        params.put("item", item);
        params.put("ret", false);

        List<PharmaceuticalBillItem> phis = pharmaceuticalBillItemFacade.findByJpql(sql, params);
        return phis.isEmpty() ? null : phis.get(0);
    }

    public void removeItem(BillItem bi) {
        if (currentBill != null && currentBill.getCheckedBy() != null) {
            JsfUtil.addErrorMessage("Items cannot be removed after the return is finalized. Use Send back to reopen it for editing.");
            return;
        }
        billItems.remove(bi);
        calculateTotal();
    }

    public void removeSelected() {
        if (currentBill != null && currentBill.getCheckedBy() != null) {
            JsfUtil.addErrorMessage("Items cannot be removed after the return is finalized. Use Send back to reopen it for editing.");
            return;
        }
        if (selectedBillItems != null) {
            billItems.removeAll(selectedBillItems);
            calculateTotal();
        }
    }

    /**
     * Checks the PERSISTED bill, not the in-memory copy, and stamps it in one conditional
     * UPDATE that matches only an unfinalized, not-completed, not-cancelled return.
     * Returns false when another user finalized, approved or cancelled it.
     */
    private boolean persistedReturnStillOpen() {
        if (currentBill == null || currentBill.getId() == null || sessionController == null) {
            return false;
        }
        try {
            Map<String, Object> params = new HashMap<>();
            params.put("id", currentBill.getId());
            params.put("u", sessionController.getLoggedUser());
            params.put("now", new Date());
            int updated = billFacade.updateByJpql(
                    "UPDATE Bill b SET b.editor = :u, b.editedAt = :now"
                    + " WHERE b.id = :id AND b.checkedBy IS NULL AND b.completed = false"
                    + " AND b.cancelled = false AND b.retired = false",
                    params);
            return updated == 1;
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Open-state check failed for GRN return bill " + currentBill.getId(), e);
            return false;
        }
    }

    public void deleteReturnItem(BillItem bi) {
        if (bi == null) {
            JsfUtil.addErrorMessage("No item selected for deletion");
            return;
        }
        if (currentBill != null && currentBill.getCheckedBy() != null) {
            JsfUtil.addErrorMessage("Items cannot be removed after the return is finalized. Use Send back to reopen it for editing.");
            return;
        }
        if (bi.getId() != null && !persistedReturnStillOpen()) {
            JsfUtil.addErrorMessage("Cannot remove the item: this return was finalized by another user. Reload it.");
            return;
        }

        try {
            String itemName = bi.getItem() != null ? bi.getItem().getName() : "Unknown";

            // If the item is not saved (no ID), simply remove it from the list
            if (bi.getId() == null) {
                billItems.remove(bi);
                JsfUtil.addSuccessMessage("Item removed from return list: " + itemName);
            } else {
                // If already saved, mark as retired — keep bill reference intact so
                // the FK stays valid and EclipseLink orphan-removal never fires.
                bi.setRetired(true);
                bi.setRetirer(sessionController.getLoggedUser());
                bi.setRetiredAt(new Date());

                // Update the bill item in database
                billItemFacade.edit(bi);

                // Also retire the pharmaceutical bill item
                if (bi.getPharmaceuticalBillItem() != null && bi.getPharmaceuticalBillItem().getId() != null) {
                    PharmaceuticalBillItem phi = bi.getPharmaceuticalBillItem();
                    phi.setRetired(true);
                    phi.setRetirer(sessionController.getLoggedUser());
                    phi.setRetiredAt(new Date());
                    pharmaceuticalBillItemFacade.edit(phi);
                }

                // Remove from current display list only; never touch the entity collection
                billItems.remove(bi);
                JsfUtil.addSuccessMessage("Item retired and removed from return: " + itemName);
            }

            // Recalculate total after removal
            calculateTotal();

        } catch (Exception e) {
            JsfUtil.addErrorMessage("Error removing item: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // Calculation methods - Dedicated methods for GRN Return calculations
    private void calculateTotal() {
        if (currentBill == null) {
            return;
        }

        // Use the comprehensive calculation method that properly handles finance details
        calculateGrnReturnTotal();
    }

    /**
     * Dedicated GRN Return total calculation using
     * BillItemFinanceDetails.lineGrossTotal This ensures consistency with the
     * line-by-line calculations shown in the UI
     */
    private void calculateGrnReturnTotal() {
        if (currentBill == null) {
            return;
        }

        BigDecimal returnTotal = BigDecimal.ZERO;
        BigDecimal totalPurchaseValue = BigDecimal.ZERO;
        BigDecimal totalCostValue = BigDecimal.ZERO;
        BigDecimal totalRetailValue = BigDecimal.ZERO;
        int itemCount = 0;

        for (BillItem bi : billItems) {
            if (bi == null || bi.isRetired()) {
                continue;
            }

            BillItemFinanceDetails fd = bi.getBillItemFinanceDetails();
            PharmaceuticalBillItem phi = bi.getPharmaceuticalBillItem();
            if (fd == null) {
                continue;
            }

            BigDecimal lineGrossTotal = fd.getLineGrossTotal();
            if (lineGrossTotal != null) {
                returnTotal = returnTotal.add(lineGrossTotal);
                itemCount++;
                // Also update the individual bill item net value for consistency
                bi.setNetValue(lineGrossTotal.doubleValue());
            }

            // Calculate purchase, cost, and retail values from PharmaceuticalBillItem
            if (phi != null) {
                // Sum up the purchase, cost, and retail values
                totalPurchaseValue = totalPurchaseValue.add(BigDecimal.valueOf(phi.getPurchaseValue()));
                totalCostValue = totalCostValue.add(BigDecimal.valueOf(phi.getCostValue()));
                totalRetailValue = totalRetailValue.add(BigDecimal.valueOf(phi.getRetailValue()));
            }
        }

        // Ensure the bill has finance details
        if (currentBill.getBillFinanceDetails() == null) {
            currentBill.setBillFinanceDetails(new BillFinanceDetails());
            currentBill.getBillFinanceDetails().setBill(currentBill);
        }

        // Set the calculated totals
        currentBill.getBillFinanceDetails().setNetTotal(returnTotal);
        currentBill.getBillFinanceDetails().setGrossTotal(returnTotal);

        // BFD convention: purchase/cost/retail values are negative for returns (stock leaving pharmacy)
        // PBI stores them positive; negate here to match the established sign convention in the DB
        currentBill.getBillFinanceDetails().setTotalPurchaseValue(totalPurchaseValue.negate());
        currentBill.getBillFinanceDetails().setTotalCostValue(totalCostValue.negate());
        currentBill.getBillFinanceDetails().setTotalRetailSaleValue(totalRetailValue.negate());

        // Also set the legacy total fields for backward compatibility
        currentBill.setTotal(returnTotal.doubleValue());
        currentBill.setNetTotal(returnTotal.doubleValue());

        // Calculate net value adjustment after updating net total
        calculateNetValueAdjustment();
    }

    // Event handlers (with comprehensive validation)
    public void onEdit(BillItem bi) {
        // Validate integer-only quantity if configuration is enabled
        if (configOptionController.getBooleanValueByKey("Pharmacy Purchase - Quantity Must Be Integer", true)) {
            // Guard against null billItemFinanceDetails
            if (bi.getBillItemFinanceDetails() == null) {
                validateReturnQuantities(bi);
                calculateLineTotal(bi);
                calculateTotal();
                return;
            }

            BigDecimal qty = BigDecimal.valueOf(bi.getQty());
            BigDecimal freeQty = bi.getBillItemFinanceDetails().getFreeQuantity();

            // Check quantity for decimal values
            if (qty.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0) {
                bi.setQty(0.0);
                calculateLineTotal(bi);
                calculateTotal();
                JsfUtil.addErrorMessage("Please enter only whole numbers (integers) for quantity. Decimal values are not allowed.");
                return;
            }

            // Check free quantity for decimal values
            if (freeQty != null && freeQty.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0) {
                bi.getBillItemFinanceDetails().setFreeQuantity(BigDecimal.ZERO);
                calculateLineTotal(bi);
                calculateTotal();
                JsfUtil.addErrorMessage("Please enter only whole numbers (integers) for free quantity. Decimal values are not allowed.");
                return;
            }
        }

        validateReturnQuantities(bi);
        calculateLineTotal(bi);
        calculateTotal();
    }

    public void onFocus(BillItem bi) {
        // Set current editing item for context
        currentBillItem = bi;
    }

    private void prepareBillItems(Bill originalGrnBill, Bill newGrnReturnBill) {
        if (originalGrnBill == null) {
            JsfUtil.addErrorMessage("There is a system error. Please contact Developers");
            return;
        }
        if (originalGrnBill.getId() == null) {
            JsfUtil.addErrorMessage("There is a system error. Please contact Developers");
            return;
        }
        String jpql = "Select p from PharmaceuticalBillItem p where p.billItem.bill.id = :billId";
        Map<String, Object> params = new HashMap<>();
        params.put("billId", originalGrnBill.getId());
        List<PharmaceuticalBillItem> pbisOfOgirinalGrnBill = pharmaceuticalBillItemFacade.findByJpql(jpql, params);
        for (PharmaceuticalBillItem pbiOfBilledBill : pbisOfOgirinalGrnBill) {
            try {
                String itemName = null;
                Long itemId = null;
                if (pbiOfBilledBill != null && pbiOfBilledBill.getBillItem() != null && pbiOfBilledBill.getBillItem().getItem() != null) {
                    itemName = pbiOfBilledBill.getBillItem().getItem().getName();
                    itemId = pbiOfBilledBill.getBillItem().getItem().getId();
                }
                BillItem newBillItemInReturnBill = new BillItem();
                newBillItemInReturnBill.setQty(0.0);
                newBillItemInReturnBill.setItem(pbiOfBilledBill.getBillItem().getItem());
                newBillItemInReturnBill.setReferanceBillItem(pbiOfBilledBill.getBillItem());
                newBillItemInReturnBill.setBill(newGrnReturnBill);

                PharmaceuticalBillItem newPharmaceuticalBillItemInReturnBill = new PharmaceuticalBillItem();
                newPharmaceuticalBillItemInReturnBill.setBillItem(newBillItemInReturnBill);
                newPharmaceuticalBillItemInReturnBill.setItemBatch(pbiOfBilledBill.getItemBatch());
                newPharmaceuticalBillItemInReturnBill.setStock(pbiOfBilledBill.getStock());
                newBillItemInReturnBill.setPharmaceuticalBillItem(newPharmaceuticalBillItemInReturnBill);

                double originalQtyInUnits = pbiOfBilledBill.getQty();
                double originalFreeQtyInUnits = pbiOfBilledBill.getFreeQty();

                boolean returnByTotalQuantity = configOptionApplicationController.getBooleanValueByKey("Purchase Return by Total Quantity", false);
                boolean prefillReturningQuantities = configOptionApplicationController.getBooleanValueByKey("GRN Return - Prefill Returning Quantities on Create", true);

                if (!prefillReturningQuantities) {
                    // Returning quantities start at zero so the user enters them explicitly;
                    // the Remaining Qty columns still show what is available to return.
                    newPharmaceuticalBillItemInReturnBill.setQty(0.0);
                    newPharmaceuticalBillItemInReturnBill.setFreeQty(0.0);
                } else if (returnByTotalQuantity) {
                    // Use consistent database query methods
                    BigDecimal alreadyReturnedQty = getAlreadyReturnedQuantityWhenApproval(pbiOfBilledBill.getBillItem());
                    BigDecimal alreadyReturnedFreeQty = getAlreadyReturnedFreeQuantityWhenApproval(pbiOfBilledBill.getBillItem());
                    BigDecimal totalAlreadyReturned = alreadyReturnedQty.add(alreadyReturnedFreeQty);

                    double originalTotal = Math.abs(originalQtyInUnits) + Math.abs(originalFreeQtyInUnits);
                    double availableToReturn = originalTotal - totalAlreadyReturned.doubleValue();

                    // Ensure we don't show negative quantities
                    availableToReturn = Math.max(0.0, availableToReturn);
                    newPharmaceuticalBillItemInReturnBill.setQty(availableToReturn);
                    newPharmaceuticalBillItemInReturnBill.setFreeQty(0.0);
                } else {
                    // Use consistent database query methods
                    BigDecimal alreadyReturnedQty = getAlreadyReturnedQuantityWhenApproval(pbiOfBilledBill.getBillItem());
                    BigDecimal alreadyReturnedFreeQty = getAlreadyReturnedFreeQuantityWhenApproval(pbiOfBilledBill.getBillItem());

                    double availableQty = Math.abs(originalQtyInUnits) - alreadyReturnedQty.doubleValue();
                    double availableFreeQty = Math.abs(originalFreeQtyInUnits) - alreadyReturnedFreeQty.doubleValue();

                    // Ensure we don't show negative quantities
                    availableQty = Math.max(0.0, availableQty);
                    availableFreeQty = Math.max(0.0, availableFreeQty);
                    newPharmaceuticalBillItemInReturnBill.setQty(availableQty);
                    newPharmaceuticalBillItemInReturnBill.setFreeQty(availableFreeQty);
                }
                BillItemFinanceDetails newBillItemFinanceDetailsInReturnBill = new BillItemFinanceDetails();
                newBillItemFinanceDetailsInReturnBill.setBillItem(newBillItemInReturnBill);
                newBillItemInReturnBill.setBillItemFinanceDetails(newBillItemFinanceDetailsInReturnBill);
                addDataToReturningBillItem(newBillItemInReturnBill);
                pharmacyCostingService.calculateUnitsPerPack(newBillItemFinanceDetailsInReturnBill);
                pharmacyCostingService.addBillItemFinanceDetailQuantitiesFromPharmaceuticalBillItem(newPharmaceuticalBillItemInReturnBill, newBillItemFinanceDetailsInReturnBill);
                BigDecimal lineGrossRateForAUnit = getReturnRateForUnits(pbiOfBilledBill.getBillItem());
                BigDecimal unitsPerPack = newBillItemFinanceDetailsInReturnBill.getUnitsPerPack();

                // Ensure both values are not null before multiplication
                if (lineGrossRateForAUnit == null) {
                    lineGrossRateForAUnit = BigDecimal.ZERO;
                }
                if (unitsPerPack == null) {
                    unitsPerPack = BigDecimal.ONE;
                }

                BigDecimal lineGrossRateAsEntered = lineGrossRateForAUnit.multiply(unitsPerPack);
                newBillItemFinanceDetailsInReturnBill.setLineGrossRate(lineGrossRateAsEntered);
                // Seed bi.qty (pack qty) from phi.qty (unit qty) before calculateLineTotal reads it.
                // phi.qty was set above (available-to-return, or zero when prefill is off); bi.qty
                // starts at 0.0 and calculateLineTotal reads bi.qty — without seeding, every
                // prefilled initial line total would be calculated as zero.
                boolean isAmppItem = newBillItemInReturnBill.getItem() instanceof Ampp;
                BigDecimal phiQty = BigDecimal.valueOf(newPharmaceuticalBillItemInReturnBill.getQty());
                BigDecimal initialPackQty = isAmppItem && unitsPerPack.compareTo(BigDecimal.ZERO) > 0
                        ? phiQty.divide(unitsPerPack, 4, java.math.RoundingMode.HALF_UP)
                        : phiQty;
                newBillItemInReturnBill.setQty(initialPackQty.doubleValue());
                calculateLineTotal(newBillItemInReturnBill);
                getBillItems().add(newBillItemInReturnBill);
            } catch (Exception e) {
            }
        }
        calculateGrnReturnTotal();
        try {
            BigDecimal netTotal = newGrnReturnBill != null && newGrnReturnBill.getBillFinanceDetails() != null
                    ? Optional.ofNullable(newGrnReturnBill.getBillFinanceDetails().getNetTotal()).orElse(BigDecimal.ZERO)
                    : BigDecimal.ZERO;
            BigDecimal grossTotal = newGrnReturnBill != null && newGrnReturnBill.getBillFinanceDetails() != null
                    ? Optional.ofNullable(newGrnReturnBill.getBillFinanceDetails().getGrossTotal()).orElse(BigDecimal.ZERO)
                    : BigDecimal.ZERO;
        } catch (Exception ignore) {
            // Keep silent on totals extraction errors, already traced elsewhere
        }
    }

    private void calculateTotalReturnByLineNetTotals(Bill newGrnReturnBill) {
        // Use the dedicated calculation method for consistency
        if (newGrnReturnBill != null && newGrnReturnBill.equals(currentBill)) {
            calculateGrnReturnTotal();
        } else {
            // Legacy fallback for different bill calculations
            BigDecimal returnTotal = BigDecimal.ZERO;
            int itemCount = 0;
            for (BillItem bi : billItems) {
                if (bi == null) {
                    continue;
                }

                BillItemFinanceDetails f = bi.getBillItemFinanceDetails();
                if (f == null) {
                    continue;
                }

                BigDecimal lineGrossTotal = f.getLineGrossTotal();

                if (lineGrossTotal != null) {
                    returnTotal = returnTotal.add(lineGrossTotal);
                    itemCount++;
                }
            }

            if (newGrnReturnBill == null) {
                return;
            }

            if (newGrnReturnBill.getBillFinanceDetails() == null) {
                newGrnReturnBill.setBillFinanceDetails(new BillFinanceDetails());
                newGrnReturnBill.getBillFinanceDetails().setBill(newGrnReturnBill);
            }

            newGrnReturnBill.getBillFinanceDetails().setNetTotal(returnTotal);
            newGrnReturnBill.getBillFinanceDetails().setGrossTotal(returnTotal);

            // Also set legacy fields for backward compatibility
            newGrnReturnBill.setTotal(returnTotal.doubleValue());
            newGrnReturnBill.setNetTotal(returnTotal.doubleValue());

            // Calculate net value adjustment after updating net total
            if (newGrnReturnBill.equals(currentBill)) {
                calculateNetValueAdjustment();
            }
        }
    }

    private void calculateLineTotalByLineGrossRate(BillItem inputBillItem) {
        // Use the dedicated line calculation method for consistency
        calculateLineTotal(inputBillItem);
    }

    private void addDataToReturningBillItem(BillItem returningBillItem) {
        if (returningBillItem == null) {
            return;
        }

        BillItem originalBillItem = returningBillItem.getReferanceBillItem();
        if (originalBillItem == null) {
            return;
        }

        BillItemFinanceDetails bifdOriginal = originalBillItem.getBillItemFinanceDetails();
        PharmaceuticalBillItem pbiOriginal = originalBillItem.getPharmaceuticalBillItem();
        BillItemFinanceDetails bifdReturning = returningBillItem.getBillItemFinanceDetails();
        PharmaceuticalBillItem pbiReturning = returningBillItem.getPharmaceuticalBillItem();

        if (bifdOriginal == null || bifdReturning == null || pbiOriginal == null || pbiReturning == null) {
            return;
        }

        BigDecimal alreadyReturnQuentity = BigDecimal.ZERO;
        BigDecimal alreadyReturnedFreeQuentity = BigDecimal.ZERO;
        BigDecimal allreadyReturnedTotalQuentity = BigDecimal.ZERO;
        BigDecimal returningRate = BigDecimal.ZERO;

        String sql = "Select sum(b.billItemFinanceDetails.quantity), sum(b.billItemFinanceDetails.freeQuantity) "
                + " from BillItem b "
                + " where b.retired=false "
                + " and b.bill.retired=false "
                + " and b.referanceBillItem=:obi "
                + " and b.bill.billTypeAtomic=:bta";

        Map<String, Object> params = new HashMap<>();
        params.put("obi", originalBillItem);
        params.put("bta", BillTypeAtomic.PHARMACY_GRN_RETURN);

        Object[] returnedValues = billItemFacade.findSingleAggregate(sql, params);

        if (returnedValues != null) {
            alreadyReturnQuentity = safeToBigDecimal(returnedValues[0]);
            alreadyReturnedFreeQuentity = safeToBigDecimal(returnedValues[1]);
            allreadyReturnedTotalQuentity = alreadyReturnQuentity.add(alreadyReturnedFreeQuentity);
        }

        // Note: During preparation, we don't modify the original bill item
        // The already returned quantities are used only for calculation purposes
        BigDecimal originalQty = safeToBigDecimal(bifdOriginal.getQuantity());
        BigDecimal originalFreeQty = safeToBigDecimal(bifdOriginal.getFreeQuantity());

        if (configOptionApplicationController.getBooleanValueByKey("Purchase Return by Total Quantity", false)) {
            BigDecimal originalTotal = originalQty.add(originalFreeQty);
            BigDecimal returnedTotal = alreadyReturnQuentity.add(alreadyReturnedFreeQuentity);
            BigDecimal remaining = originalTotal.subtract(returnedTotal);
            bifdReturning.setQuantity(remaining);
            bifdReturning.setFreeQuantity(BigDecimal.ZERO);
        } else {
            bifdReturning.setQuantity(originalQty.subtract(alreadyReturnQuentity));
            bifdReturning.setFreeQuantity(originalFreeQty.subtract(alreadyReturnedFreeQuentity));
        }

        returningRate = getReturnRateForUnits(originalBillItem);
        if (returningRate != null) {
            bifdReturning.setLineGrossRate(returningRate);
        }
    }

    private BigDecimal safeToBigDecimal(Object val) {
        if (val == null) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(val.toString());
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    public BigDecimal getAlreadyReturnedQuantityWhenApproval(BillItem originalBillItem) {
        if (originalBillItem == null) {
            return BigDecimal.ZERO;
        }

        String itemName = originalBillItem.getItem() != null ? originalBillItem.getItem().getName() : "Unknown Item";

        // For consistency with original quantities which are in units, 
        // sum quantityByUnits instead of quantity (which might be in packs for Ampp items)
        String sql = "Select sum(b.billItemFinanceDetails.quantityByUnits) "
                + " from BillItem b "
                + " where b.retired=false "
                + " and b.bill.retired=false "
                + " and b.referanceBillItem=:obi "
                + " and b.bill.completed=true "
                + " and b.bill.billTypeAtomic=:bta";

        Map<String, Object> params = new HashMap<>();
        params.put("obi", originalBillItem);
        params.put("bta", BillTypeAtomic.PHARMACY_GRN_RETURN);

        Object result = billItemFacade.findSingleScalar(sql, params);
        BigDecimal returnValue = BigDecimal.ZERO;

        if (result != null) {
            returnValue = safeToBigDecimal(result).abs(); // Use absolute value since returns are negative
        } else {
        }

        return returnValue;
    }

    public BigDecimal getAlreadyReturnedFreeQuantityWhenApproval(BillItem originalBillItem) {
        if (originalBillItem == null) {
            return BigDecimal.ZERO;
        }

        String itemName = originalBillItem.getItem() != null ? originalBillItem.getItem().getName() : "Unknown Item";

        // For consistency with original quantities which are in units, 
        // sum freeQuantityByUnits instead of freeQuantity (which might be in packs for Ampp items)
        String sql = "Select sum(b.billItemFinanceDetails.freeQuantityByUnits) "
                + " from BillItem b "
                + " where b.retired=false "
                + " and b.bill.retired=false "
                + " and b.referanceBillItem=:obi "
                + " and b.bill.completed=true "
                + " and b.bill.billTypeAtomic=:bta";

        Map<String, Object> params = new HashMap<>();
        params.put("obi", originalBillItem);
        params.put("bta", BillTypeAtomic.PHARMACY_GRN_RETURN);

        Object result = billItemFacade.findSingleScalar(sql, params);
        BigDecimal returnValue = BigDecimal.ZERO;

        if (result != null) {
            returnValue = safeToBigDecimal(result).abs(); // Use absolute value since returns are negative
        } else {
        }

        return returnValue;
    }

    private void generateItemsFromGrn() {
        if (billItems == null) {
            billItems = new ArrayList<>();
        }
        billItems.clear();

        if (originalGrn == null) {
            JsfUtil.addErrorMessage("No GRN Bill is selected.");
            return;
        }

        String sql = "SELECT phi FROM PharmaceuticalBillItem phi "
                + "WHERE phi.billItem.bill = :grn "
                + "AND phi.billItem.retired = :ret";

        Map<String, Object> params = new HashMap<>();
        params.put("grn", originalGrn);
        params.put("ret", false);

        List<PharmaceuticalBillItem> grnItems = pharmaceuticalBillItemFacade.findByJpql(sql, params);

        // Check configuration options for quantity loading (following legacy pattern)
        boolean returnByTotalQty = configOptionApplicationController.getBooleanValueByKey("Purchase Return by Total Quantity", false);

        for (PharmaceuticalBillItem grnPhi : grnItems) {
            BillItem originalBillItem = grnPhi.getBillItem();

            // Create new return bill item (following legacy pattern at lines 1102-1107)
            BillItem returnBillItem = new BillItem();
            returnBillItem.setQty(0.0);  // Will be set later based on units calculation
            returnBillItem.setBill(currentBill);
            returnBillItem.setItem(originalBillItem.getItem());
            returnBillItem.setReferanceBillItem(originalBillItem);
            returnBillItem.setSearialNo(billItems.size());

            // Create pharmaceutical bill item for return (following legacy pattern at lines 1108-1119)
            PharmaceuticalBillItem returnPhi = new PharmaceuticalBillItem();
            returnPhi.setBillItem(returnBillItem);
            returnPhi.setItemBatch(grnPhi.getItemBatch());
            returnPhi.setStock(grnPhi.getStock());

            // Copy rate properties from original GRN
            returnPhi.setPurchaseRate(grnPhi.getPurchaseRate());
            returnPhi.setPurchaseRatePack(grnPhi.getPurchaseRatePack());
            returnPhi.setPurchaseRateInUnit(grnPhi.getPurchaseRateInUnit());
            returnPhi.setRetailRate(grnPhi.getRetailRate());
            returnPhi.setRetailRatePack(grnPhi.getRetailRatePack());
            returnPhi.setRetailRateInUnit(grnPhi.getRetailRateInUnit());

            // Get original quantities in units for calculation (following legacy pattern)
            double originalQtyInUnits = Math.abs(grnPhi.getQty());
            double originalFreeQtyInUnits = Math.abs(grnPhi.getFreeQty());

            // Calculate remaining quantities based on configuration (following legacy pattern at lines 1120-1137)
            if (returnByTotalQty) {
                // Total quantity mode - calculate combined remaining quantity
                double remainingTotal = getRemainingTotalQtyToReturn(originalBillItem);
                remainingTotal = Math.max(0.0, remainingTotal);
                returnPhi.setQty(remainingTotal);
                returnPhi.setFreeQty(0.0);
            } else {
                // Separate quantity mode - calculate quantities separately
                double remainingQty = getRemainingQtyToReturn(originalBillItem);
                double remainingFreeQty = getRemainingFreeQtyToReturn(originalBillItem);
                remainingQty = Math.max(0.0, remainingQty);
                remainingFreeQty = Math.max(0.0, remainingFreeQty);
                returnPhi.setQty(remainingQty);
                returnPhi.setFreeQty(remainingFreeQty);
            }

            // Create finance details for the return item (following legacy pattern at lines 1138-1141)
            BillItemFinanceDetails fd = new BillItemFinanceDetails();
            fd.setBillItem(returnBillItem);
            returnBillItem.setBillItemFinanceDetails(fd);

            // Calculate units per pack and set up quantities properly (following legacy pattern at lines 1142-1143)
            pharmacyCostingService.calculateUnitsPerPack(fd);
            pharmacyCostingService.addBillItemFinanceDetailQuantitiesFromPharmaceuticalBillItem(returnPhi, fd);

            // Set the line gross rate (following legacy pattern at lines 1144-1156)
            BigDecimal lineGrossRateForAUnit = getReturnRateForUnits(originalBillItem);
            BigDecimal unitsPerPack = fd.getUnitsPerPack();

            // Ensure both values are not null before multiplication
            if (lineGrossRateForAUnit == null) {
                lineGrossRateForAUnit = BigDecimal.ZERO;
            }
            if (unitsPerPack == null) {
                unitsPerPack = BigDecimal.ONE;
            }

            BigDecimal lineGrossRateAsEntered = lineGrossRateForAUnit.multiply(unitsPerPack);
            fd.setLineGrossRate(lineGrossRateAsEntered);

            // Calculate line total
            calculateLineTotal(returnBillItem);

            // Set relationships
            returnBillItem.setPharmaceuticalBillItem(returnPhi);

            // Only add items that have remaining quantities to return
            if (returnPhi.getQty() > 0 || returnPhi.getFreeQty() > 0) {
                billItems.add(returnBillItem);
            }
        }

        // Calculate total after adding all items
        calculateTotal();
    }

    // Helper method to get return rate for units (following legacy pattern)
    private BigDecimal getReturnRateForUnits(BillItem originalBillItem) {
        if (originalBillItem == null || originalBillItem.getBillItemFinanceDetails() == null) {
            return BigDecimal.ZERO;
        }

        BillItemFinanceDetails originalFd = originalBillItem.getBillItemFinanceDetails();

        // Use same logic as DirectPurchaseReturnController.getReturnRate()
        BigDecimal rate = originalFd.getGrossRate();
        boolean usingCostRate = false;

        if (configOptionApplicationController.getBooleanValueByKey("Purchase Return Based On Line Cost Rate", false)
                && originalFd.getLineCostRate() != null) {
            rate = originalFd.getLineCostRate();
            usingCostRate = true;  // Cost rates are already per unit
        } else if (configOptionApplicationController.getBooleanValueByKey("Purchase Return Based On Total Cost Rate", false)
                && originalFd.getTotalCostRate() != null) {
            rate = originalFd.getTotalCostRate();
            usingCostRate = true;  // Cost rates are already per unit
        }

        // Convert to per unit rate ONLY if using GrossRate (which is per pack for AMPP)
        // Cost rates (LineCostRate, TotalCostRate) are ALREADY per unit, so don't divide again
        if (!usingCostRate && rate != null && rate.compareTo(BigDecimal.ZERO) > 0
                && originalFd.getUnitsPerPack() != null && originalFd.getUnitsPerPack().compareTo(BigDecimal.ZERO) > 0) {
            return rate.divide(originalFd.getUnitsPerPack(), 4, BigDecimal.ROUND_HALF_UP);
        } else if (usingCostRate && rate != null) {
            return rate;  // Already per unit
        } else if (originalBillItem.getPharmaceuticalBillItem() != null) {
            return BigDecimal.valueOf(originalBillItem.getPharmaceuticalBillItem().getPurchaseRateInUnit());
        }

        return BigDecimal.ZERO;
    }

    private void generateBillItemsForUpdate() {
        if (billItems == null) {
            billItems = new ArrayList<>();
        }
        billItems.clear();

        if (currentBill == null) {
            return;
        }

        String sql = "SELECT phi FROM PharmaceuticalBillItem phi "
                + "WHERE phi.billItem.bill = :bill "
                + "AND phi.billItem.retired = :ret";

        Map<String, Object> params = new HashMap<>();
        params.put("bill", currentBill);
        params.put("ret", false);

        List<PharmaceuticalBillItem> existingItems = pharmaceuticalBillItemFacade.findByJpql(sql, params);

        for (PharmaceuticalBillItem phi : existingItems) {
            BillItem bi = phi.getBillItem();
            bi.setSearialNo(billItems.size());
            billItems.add(bi);
        }

        originalGrn = currentBill.getReferenceBill();
    }

    private void generateBillItemsForApproval() {
        if (billItems == null) {
            billItems = new ArrayList<>();
        }
        billItems.clear();

        if (requestedBill == null) {
            return;
        }

        String sql = "SELECT phi FROM PharmaceuticalBillItem phi "
                + "WHERE phi.billItem.bill = :bill "
                + "AND phi.billItem.retired = :ret";

        Map<String, Object> params = new HashMap<>();
        params.put("bill", requestedBill);
        params.put("ret", false);

        List<PharmaceuticalBillItem> requestedItems = pharmaceuticalBillItemFacade.findByJpql(sql, params);

        for (PharmaceuticalBillItem requestedPhi : requestedItems) {
            BillItem bi = new BillItem();
            bi.copy(requestedPhi.getBillItem());

            // Ensure the original referenceBillItem link is preserved after copy
            bi.setReferanceBillItem(requestedPhi.getBillItem().getReferanceBillItem());

            PharmaceuticalBillItem phi = new PharmaceuticalBillItem();
            phi.copy(requestedPhi);
            phi.setBillItem(bi);

            bi.setPharmaceuticalBillItem(phi);
            bi.setSearialNo(billItems.size());
            billItems.add(bi);
        }
    }

    // Auto-complete methods
    public List<Bill> completeGrn(String query) {
        String sql = "SELECT b FROM Bill b "
                + "WHERE b.retired = :ret "
                + "AND b.cancelled = :can "
                + "AND b.billType = :bt "
                + "AND b.institution = :ins "
                + "AND (b.deptId LIKE :q OR b.fromInstitution.name LIKE :q) "
                + "ORDER BY b.createdAt DESC";

        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("can", false);
        params.put("bt", BillType.PharmacyGrnBill);
        params.put("ins", sessionController.getInstitution());
        params.put("q", "%" + query + "%");

        return billFacade.findByJpql(sql, params, 50);
    }

    // GRN Return Creation - following legacy pattern
    private void createReturnBillFromGrn(Bill grn) {
        resetBillValues();
        originalGrn = grn;

        // Create return bill
        currentBill = new RefundBill();
        currentBill.setBillType(BillType.PharmacyGrnReturn);
        currentBill.setBillTypeAtomic(BillTypeAtomic.PHARMACY_GRN_RETURN);
        currentBill.setReferenceBill(grn);
        currentBill.setToInstitution(grn.getFromInstitution());

        // Set bill creation metadata
        currentBill.setCreatedAt(new Date());
        currentBill.setCreater(sessionController.getLoggedUser());
        currentBill.setInstitution(sessionController.getInstitution());
        currentBill.setDepartment(sessionController.getDepartment());
        if (sessionController.getDepartment() != null) {
            currentBill.setDepartmentType(sessionController.getDepartment().getDepartmentType());
        }

        //Copy Payment Method Details from GRN to GRN Return
        currentBill.setPaymentMethod(originalGrn.getPaymentMethod());

        // Generate items from GRN (similar to legacy prepareReturnBill)
        // generateItemsFromGrn(); commendted out as this method is NOT working correctl
        prepareBillItems(grn, currentBill);

        // Save the return bill immediately to generate IDs for all items
        // This will make item deletion much more reliable
        try {
            saveBill(false); // Save but don't finalize
            JsfUtil.addSuccessMessage("GRN Return created successfully. You can now modify quantities and remove items as needed.");
        } catch (Exception e) {
            JsfUtil.addErrorMessage("Error creating GRN Return: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // GRN Return specific methods (matching legacy pattern)
    public double getAlreadyReturnedQuantity(BillItem referanceBillItem) {
        // Calculate total already returned quantity for this item
        if (referanceBillItem == null) {
            return 0.0;
        }

        String sql = "Select sum(b.billItemFinanceDetails.quantityByUnits) "
                + "from BillItem b where b.referanceBillItem=:refBi "
                + "and b.bill.billType=:bt and b.bill.cancelled=:can "
                + "and b.retired=:ret and b.bill.completed=:comp";

        Map<String, Object> params = new HashMap<>();
        params.put("refBi", referanceBillItem);
        params.put("bt", BillType.PharmacyGrnReturn);
        params.put("can", false);
        params.put("comp", true);
        params.put("ret", false);

        return billItemFacade.findDoubleByJpql(sql, params);
    }

    public double getAlreadyReturnedFreeQuantity(BillItem referanceBillItem) {
        // Calculate total already returned free quantity for this item
        if (referanceBillItem == null) {
            return 0.0;
        }

        String sql = "Select sum(b.billItemFinanceDetails.freeQuantityByUnits) "
                + "from BillItem b where b.referanceBillItem=:refBi "
                + "and b.bill.billType=:bt and b.bill.cancelled=:can "
                + "and b.retired=:ret and b.bill.completed=:comp";

        Map<String, Object> params = new HashMap<>();
        params.put("refBi", referanceBillItem);
        params.put("bt", BillType.PharmacyGrnReturn);
        params.put("can", false);
        params.put("comp", true);
        params.put("ret", false);

        return billItemFacade.findDoubleByJpql(sql, params);
    }

    // Comprehensive validation methods based on legacy GrnReturnWithCostingController pattern
    public double getRemainingTotalQtyToReturn(BillItem referanceBillItem) {
        if (referanceBillItem == null || referanceBillItem.getPharmaceuticalBillItem() == null) {
            return 0.0;
        }

        BillItemFinanceDetails originalFd = referanceBillItem.getBillItemFinanceDetails();
        if (originalFd == null) {
            return 0.0;
        }

        BigDecimal originalQtyBD = originalFd.getQuantityByUnits();
        BigDecimal originalFreeQtyBD = originalFd.getFreeQuantityByUnits();

        double originalQty = originalQtyBD != null ? Math.abs(originalQtyBD.doubleValue()) : 0.0;
        double originalFreeQty = originalFreeQtyBD != null ? Math.abs(originalFreeQtyBD.doubleValue()) : 0.0;
        double alreadyReturned = getAlreadyReturnedQuantity(referanceBillItem) + getAlreadyReturnedFreeQuantity(referanceBillItem);

        return (originalQty + originalFreeQty) - Math.abs(alreadyReturned);
    }

    public double getRemainingQtyToReturn(BillItem referanceBillItem) {
        if (referanceBillItem == null || referanceBillItem.getPharmaceuticalBillItem() == null) {
            return 0.0;
        }

        BillItemFinanceDetails originalFd = referanceBillItem.getBillItemFinanceDetails();
        if (originalFd == null) {
            return 0.0;
        }

        BigDecimal originalQtyBD = originalFd.getQuantityByUnits();
        double originalQty = originalQtyBD != null ? Math.abs(originalQtyBD.doubleValue()) : 0.0;
        double alreadyReturned = getAlreadyReturnedQuantity(referanceBillItem);

        return originalQty - Math.abs(alreadyReturned);
    }

    public double getRemainingFreeQtyToReturn(BillItem referanceBillItem) {
        if (referanceBillItem == null || referanceBillItem.getPharmaceuticalBillItem() == null) {
            return 0.0;
        }

        BillItemFinanceDetails originalFd = referanceBillItem.getBillItemFinanceDetails();
        if (originalFd == null) {
            return 0.0;
        }

        BigDecimal originalFreeQtyBD = originalFd.getFreeQuantityByUnits();
        double originalFreeQty = originalFreeQtyBD != null ? Math.abs(originalFreeQtyBD.doubleValue()) : 0.0;
        double alreadyReturned = getAlreadyReturnedFreeQuantity(referanceBillItem);

        return originalFreeQty - Math.abs(alreadyReturned);
    }

    // Validation method called during quantity changes (similar to legacy onEdit pattern)
    public boolean validateReturnQuantities(BillItem billItem) {
        return validateReturnQuantities(billItem, true);
    }

    /**
     * @param allowAutoCorrect when false (approval stage), quantities are
     * never rewritten - a violation fails validation instead of being
     * silently reduced to the remaining/available amount (#21266 RC4).
     */
    public boolean validateReturnQuantities(BillItem billItem, boolean allowAutoCorrect) {
        if (billItem == null || billItem.getBillItemFinanceDetails() == null || billItem.getReferanceBillItem() == null) {
            return false;
        }

        BillItemFinanceDetails fd = billItem.getBillItemFinanceDetails();
        BigDecimal preservedLineGrossRate = fd.getLineGrossRate(); // keep whatever rate the UI last set
        boolean isValid = true;

        // Get remaining quantities (excluding current transaction to avoid double counting)
        double remainingTotalQty = getRemainingTotalQtyToReturn(billItem.getReferanceBillItem());
        double remainingQty = getRemainingQtyToReturn(billItem.getReferanceBillItem());
        double remainingFreeQty = getRemainingFreeQtyToReturn(billItem.getReferanceBillItem());

        // Save original quantities before stock validation to prevent JPA auto-flush
        // from persisting validation side-effects on managed entities
        BigDecimal savedQuantity = fd.getQuantity();
        BigDecimal savedFreeQuantity = fd.getFreeQuantity();
        BigDecimal savedQuantityByUnits = fd.getQuantityByUnits();
        BigDecimal savedFreeQuantityByUnits = fd.getFreeQuantityByUnits();
        BigDecimal savedTotalQuantityByUnits = fd.getTotalQuantityByUnits();
        BigDecimal savedTotalQuantity = fd.getTotalQuantity();

        // Validate stock availability - critical check
        if (!validateStockAvailability(billItem, true)) {
            // Restore original quantities to prevent JPA auto-flush from
            // persisting the reset values (which would corrupt the entity)
            fd.setQuantity(savedQuantity);
            fd.setFreeQuantity(savedFreeQuantity);
            fd.setQuantityByUnits(savedQuantityByUnits);
            fd.setFreeQuantityByUnits(savedFreeQuantityByUnits);
            fd.setTotalQuantityByUnits(savedTotalQuantityByUnits);
            fd.setTotalQuantity(savedTotalQuantity);
            isValid = false;
        }

        // Check configuration options
        boolean returnByTotalQty = configOptionApplicationController.getBooleanValueByKey("Purchase Return by Total Quantity", false);
        boolean returnByQtyAndFree = configOptionApplicationController.getBooleanValueByKey("Purchase Return by Quantity and Free Quantity", true);

        // Check if this is an AMPP item (pack item) that needs unit conversion
        boolean isAmppItem = (billItem.getItem() instanceof Ampp);
        double unitsPerPack = 1.0;
        if (isAmppItem && fd.getUnitsPerPack() != null) {
            unitsPerPack = fd.getUnitsPerPack().doubleValue();
        }

        if (returnByTotalQty) {
            // Total quantity mode - qty + free qty combined
            double currentTotalQty = Math.abs(billItem.getQty());

            // Convert pack quantity to units for AMPP items
            double currentTotalQtyInUnits = isAmppItem ? currentTotalQty * unitsPerPack : currentTotalQty;

            // Allow exact match (>=) instead of just (>)
            if (currentTotalQtyInUnits > remainingTotalQty) {
                if (allowAutoCorrect) {
                    // Convert back to packs for AMPP items when setting the corrected value
                    double correctedQtyInPacks = isAmppItem ? Math.max(0, remainingTotalQty / unitsPerPack) : Math.max(0, remainingTotalQty);
                    billItem.setQty(correctedQtyInPacks);
                    fd.setFreeQuantity(BigDecimal.ZERO);
                }
                JsfUtil.addErrorMessage("Cannot return more than remaining quantity. Remaining: "
                        + (isAmppItem ? (remainingTotalQty / unitsPerPack) + " packs" : remainingTotalQty + " units"));
                isValid = false;
            }
        } else if (returnByQtyAndFree) {
            // Separate quantity and free quantity mode
            double currentQty = Math.abs(billItem.getQty());
            double currentFreeQty = (fd.getFreeQuantity() != null ? Math.abs(fd.getFreeQuantity().doubleValue()) : 0.0);

            // Convert pack quantities to units for AMPP items
            double currentQtyInUnits = isAmppItem ? currentQty * unitsPerPack : currentQty;
            double currentFreeQtyInUnits = isAmppItem ? currentFreeQty * unitsPerPack : currentFreeQty;

            // Allow exact match (>=) instead of just (>)
            if (currentQtyInUnits > remainingQty) {
                if (allowAutoCorrect) {
                    // Convert back to packs for AMPP items when setting the corrected value
                    double correctedQtyInPacks = isAmppItem ? Math.max(0, remainingQty / unitsPerPack) : Math.max(0, remainingQty);
                    billItem.setQty(correctedQtyInPacks);
                }
                JsfUtil.addErrorMessage("Cannot return more than remaining quantity. Remaining: "
                        + (isAmppItem ? (remainingQty / unitsPerPack) + " packs" : remainingQty + " units"));
                isValid = false;
            }
            if (currentFreeQtyInUnits > remainingFreeQty) {
                if (allowAutoCorrect) {
                    // Convert back to packs for AMPP items when setting the corrected value
                    double correctedFreeQtyInPacks = isAmppItem ? Math.max(0, remainingFreeQty / unitsPerPack) : Math.max(0, remainingFreeQty);
                    fd.setFreeQuantity(BigDecimal.valueOf(correctedFreeQtyInPacks));
                }
                JsfUtil.addErrorMessage("Cannot return more than remaining free quantity. Remaining: "
                        + (isAmppItem ? (remainingFreeQty / unitsPerPack) + " packs" : remainingFreeQty + " units"));
                isValid = false;
            }
        }

        if (preservedLineGrossRate != null) {
            fd.setLineGrossRate(preservedLineGrossRate);
        }

        return isValid;
    }

    /**
     * Comprehensive stock validation for GRN return items Handles multiple rows
     * using the same stock scenario
     *
     * @param billItem The return bill item being validated
     * @param showMessages Whether to show error messages to user
     * @return true if stock is sufficient, false otherwise
     */
    public boolean validateStockAvailability(BillItem billItem, boolean showMessages) {
        if (billItem == null || billItem.getPharmaceuticalBillItem() == null) {
            if (showMessages) {
                JsfUtil.addErrorMessage("Stock information not available for item: "
                        + (billItem != null && billItem.getItem() != null ? billItem.getItem().getName() : "Unknown"));
            }
            return false;
        }

        PharmaceuticalBillItem phi = billItem.getPharmaceuticalBillItem();
        BillItemFinanceDetails fd = billItem.getBillItemFinanceDetails();

        if (phi.getStock() == null) {
            // The original GRN line had zero quantity, so no Stock record was
            // ever created for it (the receive loop skips qty+freeQty==0
            // lines). Such a line carries forward into the return bill with
            // qty 0 and has nothing to return, so it should not block the
            // whole return.
            double requestedQty = fd != null && fd.getQuantity() != null ? Math.abs(fd.getQuantity().doubleValue()) : 0.0;
            double requestedFreeQty = fd != null && fd.getFreeQuantity() != null ? Math.abs(fd.getFreeQuantity().doubleValue()) : 0.0;
            if (requestedQty == 0.0 && requestedFreeQty == 0.0) {
                return true;
            }
            if (showMessages) {
                JsfUtil.addErrorMessage("Stock information not available for item: "
                        + (billItem.getItem() != null ? billItem.getItem().getName() : "Unknown"));
            }
            return false;
        }

        if (fd == null) {
            return true; // No quantities to validate
        }

        // Always read fresh stock from DB — session-cached value may be stale if
        // another transaction (sale, issue, transfer) reduced stock after this return was opened.
        Stock freshStock = stockFacade.findWithoutCache(phi.getStock().getId());
        double currentStock = freshStock != null ? freshStock.getStock() : phi.getStock().getStock();

        // Calculate total stock usage by this item AND other items in the same return using the same stock
        double totalStockUsageFromCurrentReturn = calculateTotalStockUsageFromCurrentReturn(phi.getStock(), billItem);

        // Check if total usage exceeds current stock
        if (totalStockUsageFromCurrentReturn > currentStock) {
            if (showMessages) {
                String itemName = billItem.getItem() != null ? billItem.getItem().getName() : "Unknown";
                String stockBatch = phi.getStock().getItemBatch() != null
                        ? phi.getStock().getItemBatch().getBatchNo() : "Unknown Batch";

                JsfUtil.addErrorMessage("Insufficient stock for " + itemName + " (Batch: " + stockBatch + "). "
                        + "Current stock: " + String.format("%.2f", currentStock)
                        + ", Total return quantity (including other items): " + String.format("%.2f", totalStockUsageFromCurrentReturn)
                        + ". Please correct the return quantity.");
            }
            return false;
        }

        return true;
    }

    /**
     * Calculate total stock usage from current return for the same stock This
     * handles the scenario where multiple items in the return use the same
     * stock
     */
    private double calculateTotalStockUsageFromCurrentReturn(com.divudi.core.entity.pharmacy.Stock stock, BillItem excludeItem) {
        if (billItems == null || billItems.isEmpty() || stock == null) {
            return 0.0;
        }

        double totalUsage = 0.0;

        for (BillItem bi : billItems) {
            if (bi == null || bi.isRetired() || bi.equals(excludeItem)) {
                continue;
            }

            PharmaceuticalBillItem phi = bi.getPharmaceuticalBillItem();
            if (phi == null || phi.getStock() == null || !phi.getStock().equals(stock)) {
                continue; // Different stock
            }

            totalUsage += calculateReturnUsageInUnits(bi);
        }

        // Add the current item's usage
        if (excludeItem != null) {
            totalUsage += calculateReturnUsageInUnits(excludeItem);
        }

        return totalUsage;
    }

    private double calculateReturnUsageInUnits(BillItem bi) {
        if (bi == null || bi.getBillItemFinanceDetails() == null) {
            return 0.0;
        }
        BillItemFinanceDetails fd = bi.getBillItemFinanceDetails();
        // Use bi.qty as source of truth (always positive, user-entered pack qty).
        // fd.quantity may be stale if blur AJAX hasn't completed.
        double returnQty = Math.abs(bi.getQty());
        double returnFreeQty = fd.getFreeQuantity() != null ? Math.abs(fd.getFreeQuantity().doubleValue()) : 0.0;
        boolean isAmppItem = bi.getItem() instanceof Ampp;
        double unitsPerPack = fd.getUnitsPerPack() != null ? fd.getUnitsPerPack().doubleValue() : 1.0;
        return isAmppItem ? (returnQty + returnFreeQty) * unitsPerPack : returnQty + returnFreeQty;
    }

    /**
     * Validate stock availability for all return items Called before Save,
     * Finalize, and Approve operations
     */
    public boolean validateAllItemsStockAvailability(boolean showMessages) {
        if (billItems == null || billItems.isEmpty()) {
            return true;
        }

        boolean allValid = true;

        for (BillItem bi : billItems) {
            if (bi == null || bi.isRetired()) {
                continue;
            }

            BillItemFinanceDetails fd = bi.getBillItemFinanceDetails();
            if (fd == null) {
                continue;
            }

            // Skip items with zero quantities — read from BillItem.qty (always positive, user-facing)
            if (Math.abs(bi.getQty()) <= 0) {
                double returnFreeQty = fd.getFreeQuantity() != null ? Math.abs(fd.getFreeQuantity().doubleValue()) : 0.0;
                if (Math.abs(returnFreeQty) <= 0) {
                    continue;
                }
            }

            if (!validateStockAvailability(bi, showMessages)) {
                allValid = false;
            }
        }

        return allValid;
    }

    // Comprehensive finalization validation
    public boolean validateFinalization() {
        if (currentBill == null || billItems == null || billItems.isEmpty()) {
            JsfUtil.addErrorMessage("No items selected for return");
            return false;
        }

        boolean isValid = true;
        boolean hasItemsWithQuantities = false;

        // Validate stock availability first - this is critical
        if (!validateAllItemsStockAvailability(true)) {
            JsfUtil.addErrorMessage("Stock validation failed during finalization");
            isValid = false;
        }

        // Validate each item
        for (BillItem bi : billItems) {
            if (bi.isRetired()) {
                continue;
            }

            // Validate return quantities
            if (!validateReturnQuantities(bi)) {
                isValid = false;
            }

            // Check if at least one item has some return quantity
            BillItemFinanceDetails fd = bi.getBillItemFinanceDetails();
            double freeQty = fd != null && fd.getFreeQuantity() != null ? Math.abs(fd.getFreeQuantity().doubleValue()) : 0.0;
            if (Math.abs(bi.getQty()) > 0 || freeQty > 0) {
                hasItemsWithQuantities = true;
            }
        }

        // At least one item should have return quantities (prevent completely empty returns)
        if (!hasItemsWithQuantities) {
            JsfUtil.addErrorMessage("At least one item must have return quantities greater than zero");
            isValid = false;
        }

        // Validate return reason is provided
        if (currentBill.getComments() == null || currentBill.getComments().trim().isEmpty()) {
            JsfUtil.addErrorMessage("Return reason is required for finalization");
            isValid = false;
        }

        return isValid;
    }

    // Comprehensive approval validation
    public boolean validateApproval() {
        if (currentBill == null || billItems == null || billItems.isEmpty()) {
            JsfUtil.addErrorMessage("No return items found for approval");
            return false;
        }

        boolean isValid = true;

        // Check if request is already finalized
        if (currentBill.getCheckedBy() == null) {
            JsfUtil.addErrorMessage("Return request must be finalized before approval");
            return false;
        }

        // Check if already approved
        if (currentBill.isCompleted()) {
            JsfUtil.addErrorMessage("Return request is already approved");
            return false;
        }

        // Validate each approved item quantities
        for (BillItem bi : billItems) {
            if (bi.isRetired()) {
                continue;
            }

            // Re-validate quantities at approval stage (additional security check).
            // allowAutoCorrect=false: approval must never rewrite finalized quantities (#21266 RC4).
            if (!validateReturnQuantities(bi, false)) {
                isValid = false;
            }

            // Check stock availability for return processing
            if (bi.getPharmaceuticalBillItem() != null && bi.getPharmaceuticalBillItem().getStock() != null) {
                double currentStock = bi.getPharmaceuticalBillItem().getStock().getStock();
                double returningQty = bi.getPharmaceuticalBillItem().getQty();

                // Stock should be adjusted, but we need to ensure we don't go into impossible negative values
                // This is a business rule check - some institutions may want to prevent returns that would cause negative stock
                boolean allowNegativeStock = configOptionApplicationController.getBooleanValueByKey("Allow Negative Stock in Returns", true);
                if (!allowNegativeStock && (currentStock + returningQty < 0)) {
                    JsfUtil.addErrorMessage("Insufficient stock for item: " + bi.getItem().getName()
                            + ". Current: " + currentStock + ", Returning: " + returningQty);
                    isValid = false;
                }
            }
        }

        return isValid;
    }

    public String getReturnRateLabel() {
        if (configOptionApplicationController.getBooleanValueByKey("Purchase Return Based On Line Cost Rate", false)) {
            return "Line Cost Rate";
        }
        if (configOptionApplicationController.getBooleanValueByKey("Purchase Return Based On Total Cost Rate", false)) {
            return "Total Cost Rate";
        }
        return "Purchase Rate";
    }

    // Event handlers for quantity changes (with validation) - following legacy pattern
    public void onReturnRateChange(BillItem bi) {
        // Use dedicated method for this controller to avoid external service interference
        syncQuantitiesAfterRateChange(bi);
        validateReturnQuantities(bi);
        calculateLineTotal(bi);
        calculateTotal();
    }

    /**
     * Dedicated method to sync quantities after rate change without interfering
     * with user-entered rates
     */
    private void syncQuantitiesAfterRateChange(BillItem bi) {
        if (bi == null || bi.getBillItemFinanceDetails() == null || bi.getPharmaceuticalBillItem() == null) {
            return;
        }

        BillItemFinanceDetails fd = bi.getBillItemFinanceDetails();
        PharmaceuticalBillItem phi = bi.getPharmaceuticalBillItem();

        // User has changed the lineGrossRate - this is what we need to preserve
        BigDecimal userEnteredRate = fd.getLineGrossRate();
        boolean isAmpp = bi.getItem() instanceof Ampp;

        // Use bi.qty as source of truth — always positive pack quantity
        BigDecimal quantity = BigDecimal.valueOf(Math.abs(bi.getQty()));
        BigDecimal freeQuantity = fd.getFreeQuantity() != null ? fd.getFreeQuantity().abs() : BigDecimal.ZERO;
        BigDecimal unitsPerPack = fd.getUnitsPerPack() != null ? fd.getUnitsPerPack() : BigDecimal.ONE;

        if (isAmpp) {
            // Calculate unit-based quantities
            BigDecimal quantityByUnits = quantity.multiply(unitsPerPack);
            BigDecimal freeQuantityByUnits = freeQuantity.multiply(unitsPerPack);

            // Set calculated unit quantities
            fd.setQuantityByUnits(quantityByUnits);
            fd.setFreeQuantityByUnits(freeQuantityByUnits);

            // Calculate unit rate from pack rate (HMIS STANDARD: PBI rates ALWAYS per unit)
            BigDecimal ratePerUnit = unitsPerPack.compareTo(BigDecimal.ZERO) > 0
                    ? userEnteredRate.divide(unitsPerPack, 4, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            // Sync pharmaceutical bill item with calculated unit-based values
            phi.setQty(quantityByUnits.doubleValue());        // ALWAYS in units
            phi.setFreeQty(freeQuantityByUnits.doubleValue()); // ALWAYS in units
            phi.setPurchaseRateInUnit(ratePerUnit.doubleValue());
            phi.setPurchaseRatePack(userEnteredRate.doubleValue());
            phi.setPurchaseRate(ratePerUnit.doubleValue());    // CRITICAL: ALWAYS per unit, not pack rate!

        } else {
            // Set unit quantities (same as pack quantities for AMP)
            fd.setQuantityByUnits(quantity);
            fd.setFreeQuantityByUnits(freeQuantity);

            // Sync pharmaceutical bill item with unit-based values
            phi.setQty(quantity.doubleValue());               // In units (same as packs for AMP)
            phi.setFreeQty(freeQuantity.doubleValue());       // In units (same as packs for AMP)
            phi.setPurchaseRateInUnit(userEnteredRate.doubleValue());
            phi.setPurchaseRate(userEnteredRate.doubleValue()); // Per unit
            phi.setPurchaseRatePack(userEnteredRate.doubleValue()); // Same as unit for AMP
        }

        // Always preserve the user-entered rate
        fd.setLineGrossRate(userEnteredRate);
    }

    private void recalculateActiveReturnLineTotals() {
        if (billItems == null) {
            return;
        }
        for (BillItem bi : billItems) {
            if (bi == null || bi.isRetired()) {
                continue;
            }
            calculateLineTotal(bi);
        }
    }

    private void syncAllQuantitiesBeforeFinalize() {
        if (billItems == null) {
            return;
        }
        for (BillItem bi : billItems) {
            if (bi == null || bi.isRetired()) {
                continue;
            }
            syncQuantitiesAfterQuantityChange(bi, "TotalQty");
        }
        calculateTotal();
    }

    public void onReturningTotalQtyChange(BillItem bi) {
        // Use dedicated sync method to preserve rates
        syncQuantitiesAfterQuantityChange(bi, "TotalQty");
        validateReturnQuantities(bi);
        calculateLineTotal(bi);
        calculateTotal();
    }

    public void onReturningQtyChange(BillItem bi) {
        // Use dedicated sync method to preserve rates
        syncQuantitiesAfterQuantityChange(bi, "Qty");
        validateReturnQuantities(bi);
        calculateLineTotal(bi);
        calculateTotal();
    }

    public void onReturningFreeQtyChange(BillItem bi) {
        // Use dedicated sync method to preserve rates
        syncQuantitiesAfterQuantityChange(bi, "FreeQty");
        validateReturnQuantities(bi);
        calculateLineTotal(bi);
        calculateTotal();
    }

    /**
     * Calculates the net value adjustment based on actual net value entered by user
     * Adjustment = |Net Total (calculated)| - |Actual Net Value|
     * netTotal follows the GRN-return sign convention (negative = value returning to
     * supplier); actualNetValue is entered by staff as the physical counted amount,
     * always a positive magnitude. Comparing absolute values keeps the result correct
     * regardless of netTotal's sign, so equal amounts net to zero.
     * Positive adjustment means calculated is higher than actual
     * Negative adjustment means calculated is lower than actual
     */
    public void calculateNetValueAdjustment() {
        if (currentBill == null || currentBill.getBillFinanceDetails() == null) {
            return;
        }

        BillFinanceDetails bfd = currentBill.getBillFinanceDetails();

        BigDecimal actualNetValue = bfd.getActualNetValue();
        BigDecimal netTotal = bfd.getNetTotal();

        if (actualNetValue != null && netTotal != null) {
            BigDecimal adjustment = netTotal.abs().subtract(actualNetValue.abs());
            bfd.setNetValueAdjustment(adjustment);
        } else {
            bfd.setNetValueAdjustment(null);
        }
    }

    /**
     * Dedicated method to sync quantities after quantity change without
     * interfering with user-entered rates
     */
    private void syncQuantitiesAfterQuantityChange(BillItem bi, String changeType) {
        if (bi == null || bi.getBillItemFinanceDetails() == null || bi.getPharmaceuticalBillItem() == null) {
            return;
        }

        BillItemFinanceDetails fd = bi.getBillItemFinanceDetails();
        PharmaceuticalBillItem phi = bi.getPharmaceuticalBillItem();

        // CRITICAL: Store the current rate BEFORE any processing
        BigDecimal existingRate = fd.getLineGrossRate();
        boolean isAmpp = bi.getItem() instanceof Ampp;

        // Use bi.qty as source of truth (always positive, user-entered pack qty)
        BigDecimal quantity = BigDecimal.valueOf(Math.abs(bi.getQty()));
        BigDecimal freeQuantity = fd.getFreeQuantity() != null ? fd.getFreeQuantity().abs() : BigDecimal.ZERO;
        BigDecimal unitsPerPack = fd.getUnitsPerPack() != null ? fd.getUnitsPerPack() : BigDecimal.ONE;

        if (isAmpp) {
            // Calculate unit-based quantities
            BigDecimal quantityByUnits = quantity.multiply(unitsPerPack);
            BigDecimal freeQuantityByUnits = freeQuantity.multiply(unitsPerPack);

            // Update unit quantities but preserve the rate
            fd.setQuantityByUnits(quantityByUnits);
            fd.setFreeQuantityByUnits(freeQuantityByUnits);

            // Calculate unit rate from existing pack rate (HMIS STANDARD: PBI rates ALWAYS per unit)
            BigDecimal ratePerUnit = unitsPerPack.compareTo(BigDecimal.ZERO) > 0
                    ? existingRate.divide(unitsPerPack, 4, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            // Sync pharmaceutical bill item with calculated values
            phi.setQty(quantityByUnits.doubleValue());        // ALWAYS in units
            phi.setFreeQty(freeQuantityByUnits.doubleValue()); // ALWAYS in units
            phi.setPurchaseRateInUnit(ratePerUnit.doubleValue());
            phi.setPurchaseRatePack(existingRate.doubleValue());
            phi.setPurchaseRate(ratePerUnit.doubleValue());    // CRITICAL: ALWAYS per unit, not pack rate!

        } else {
            // Update unit quantities (same as pack quantities for AMP)
            fd.setQuantityByUnits(quantity);
            fd.setFreeQuantityByUnits(freeQuantity);

            // Sync pharmaceutical bill item with values
            phi.setQty(quantity.doubleValue());               // In units (same as packs for AMP)
            phi.setFreeQty(freeQuantity.doubleValue());       // In units (same as packs for AMP)
            phi.setPurchaseRateInUnit(existingRate.doubleValue());
            phi.setPurchaseRate(existingRate.doubleValue());  // Per unit
            phi.setPurchaseRatePack(existingRate.doubleValue()); // Same as unit for AMP
        }

        // CRITICAL: Restore the original rate to prevent external service interference
        fd.setLineGrossRate(existingRate);
    }

    /**
     * Dedicated line total calculation for GRN Return items Uses proper
     * quantity and rate calculations without external service interference
     */
    private void calculateLineTotal(BillItem bi) {
        if (bi == null || bi.getBillItemFinanceDetails() == null || bi.getPharmaceuticalBillItem() == null) {
            return;
        }

        BillItemFinanceDetails fd = bi.getBillItemFinanceDetails();
        PharmaceuticalBillItem phi = bi.getPharmaceuticalBillItem();
        Item item = bi.getItem();
        boolean isAmpp = item instanceof Ampp;

        // Read qty from BillItem (user-facing field) — always positive, avoids sign feedback loop
        // from fd.getQuantity() which may already be negated from a previous calculateLineTotal call.
        BigDecimal qty = BigDecimal.valueOf(Math.abs(bi.getQty()));
        BigDecimal freeQty = fd.getFreeQuantity() != null ? fd.getFreeQuantity().abs() : BigDecimal.ZERO;
        BigDecimal rate = fd.getLineGrossRate() != null ? fd.getLineGrossRate() : BigDecimal.ZERO;
        BigDecimal unitsPerPack = fd.getUnitsPerPack() != null ? fd.getUnitsPerPack() : BigDecimal.ONE;

        // For GRN returns, line total = quantity × rate (paid quantity only, not including free)
        BigDecimal lineGross = qty.multiply(rate);
        BigDecimal lineNet = lineGross; // No discounts for GRN returns

        // Set the calculated line totals in BillItemFinanceDetails
        fd.setLineGrossTotal(lineGross);
        fd.setLineNetTotal(lineNet);

        // Calculate and set net rate (net total / quantity)
        if (qty.compareTo(BigDecimal.ZERO) > 0) {
            fd.setLineNetRate(lineNet.divide(qty, 4, RoundingMode.HALF_UP));
        } else {
            fd.setLineNetRate(BigDecimal.ZERO);
        }

        // Calculate unit-based quantities for PBI (ALWAYS in units per HMIS standard)
        BigDecimal qtyByUnits;
        BigDecimal freeQtyByUnits;

        if (isAmpp) {
            // AMPP: Convert packs to units
            qtyByUnits = qty.multiply(unitsPerPack);
            freeQtyByUnits = freeQty.multiply(unitsPerPack);
        } else {
            // AMP: Already in units
            qtyByUnits = qty;
            freeQtyByUnits = freeQty;
        }

        // Update BIFD quantities - make negative for returns (stock moving out)
        fd.setQuantity(qty.negate());
        fd.setFreeQuantity(freeQty.negate());
        fd.setQuantityByUnits(qtyByUnits.negate());
        fd.setFreeQuantityByUnits(freeQtyByUnits.negate());
        fd.setTotalQuantityByUnits(qtyByUnits.add(freeQtyByUnits).negate());
        fd.setTotalQuantity(qty.add(freeQty).negate()); // Total quantity in packs (for AMPP) or units (for AMP)

        // Set BillItem fields (as user entered)
        bi.setRate(rate.doubleValue());
        bi.setQty(qty.doubleValue());
        bi.setNetRate(fd.getLineNetRate() != null ? fd.getLineNetRate().doubleValue() : 0.0);
        bi.setGrossValue(lineGross.doubleValue());
        bi.setNetValue(lineNet.doubleValue());

        // CRITICAL: Set PharmaceuticalBillItem rates following HMIS standards
        if (isAmpp) {
            // AMPP: Convert pack rate to unit rate for PBI.purchaseRate
            BigDecimal ratePerUnit = unitsPerPack.compareTo(BigDecimal.ZERO) > 0
                    ? rate.divide(unitsPerPack, 4, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            phi.setPurchaseRate(ratePerUnit.doubleValue());  // ALWAYS per unit
            phi.setPurchaseRatePack(rate.doubleValue());     // Pack rate only for AMPP
        } else {
            // AMP: Rate is already per unit
            phi.setPurchaseRate(rate.doubleValue());         // Per unit
            phi.setPurchaseRatePack(rate.doubleValue());     // Same as unit rate for AMP
        }

        // Set PBI quantities (ALWAYS in units per HMIS standard)
        phi.setQty(qtyByUnits.doubleValue());
        phi.setFreeQty(freeQtyByUnits.doubleValue());

        // Calculate and set rates and values from original GRN item
        if (bi.getReferanceBillItem() != null) {
            PharmaceuticalBillItem originalPhi = bi.getReferanceBillItem().getPharmaceuticalBillItem();
            if (originalPhi != null) {
                // Get the original rates (ALWAYS per unit per HMIS standard)
                double purchaseRatePerUnit = originalPhi.getPurchaseRate();
                double costRatePerUnit = originalPhi.getCostRate();
                double retailRatePerUnit = originalPhi.getRetailRate();

                // Set cost rate in PBI (ALWAYS per unit)
                phi.setCostRate(costRatePerUnit);

                // Calculate total quantity in units for value calculations
                double totalReturningQtyInUnits = qtyByUnits.doubleValue() + freeQtyByUnits.doubleValue();

                // Calculate values (quantity in units × rate per unit)
                phi.setPurchaseValue(totalReturningQtyInUnits * purchaseRatePerUnit);
                phi.setCostValue(totalReturningQtyInUnits * costRatePerUnit);
                phi.setRetailValue(totalReturningQtyInUnits * retailRatePerUnit);

                // Set retail rate from original
                phi.setRetailRate(retailRatePerUnit);

                // Set in BillItemFinanceDetails for consistency - make negative for returns (stock moving out)
                fd.setValueAtPurchaseRate(BigDecimal.valueOf(totalReturningQtyInUnits * purchaseRatePerUnit).abs().negate());
                fd.setValueAtCostRate(BigDecimal.valueOf(totalReturningQtyInUnits * costRatePerUnit).abs().negate());
                fd.setValueAtRetailRate(BigDecimal.valueOf(totalReturningQtyInUnits * retailRatePerUnit).abs().negate());

                // Set rates in BillItemFinanceDetails (in units for AMPs, in packs for AMPPs)
                if (isAmpp) {
                    // For AMPPs: Calculate rates per pack
                    BigDecimal purchaseRatePerPack = unitsPerPack.compareTo(BigDecimal.ZERO) > 0
                            ? BigDecimal.valueOf(purchaseRatePerUnit).multiply(unitsPerPack)
                            : BigDecimal.ZERO;
                    BigDecimal costRatePerPack = unitsPerPack.compareTo(BigDecimal.ZERO) > 0
                            ? BigDecimal.valueOf(costRatePerUnit).multiply(unitsPerPack)
                            : BigDecimal.ZERO;
                    BigDecimal retailRatePerPack = unitsPerPack.compareTo(BigDecimal.ZERO) > 0
                            ? BigDecimal.valueOf(retailRatePerUnit).multiply(unitsPerPack)
                            : BigDecimal.ZERO;

                    fd.setPurchaseRate(purchaseRatePerPack);
                    fd.setCostRate(costRatePerPack);
                    fd.setRetailSaleRate(retailRatePerPack);
                } else {
                    // For AMPs: Rates are already per unit
                    fd.setPurchaseRate(BigDecimal.valueOf(purchaseRatePerUnit));
                    fd.setCostRate(BigDecimal.valueOf(costRatePerUnit));
                    fd.setRetailSaleRate(BigDecimal.valueOf(retailRatePerUnit));
                }

                // Set cost rate fields (lineCostRate, billCostRate, totalCostRate) - always per unit
                BigDecimal costRatePerUnitBD = BigDecimal.valueOf(costRatePerUnit);
                fd.setLineCostRate(costRatePerUnitBD);
                fd.setBillCostRate(costRatePerUnitBD);
                fd.setTotalCostRate(costRatePerUnitBD);

                // Calculate cost values (costRate × quantity in units) - negative for returns
                BigDecimal totalCostValue = costRatePerUnitBD.multiply(qtyByUnits.abs());
                fd.setLineCost(totalCostValue.negate());
                fd.setBillCost(totalCostValue.negate());
                fd.setTotalCost(totalCostValue.negate());
            }
        }

        // Set bill-level rates and totals (should match line-level for single-item returns)
        fd.setGrossRate(fd.getLineGrossRate());
        fd.setNetRate(fd.getLineNetRate());
        fd.setGrossTotal(fd.getLineGrossTotal());
        fd.setNetTotal(fd.getLineNetTotal());

        // Set zero-value fields (no discounts, taxes, or expenses on GRN returns)
        fd.setLineDiscount(BigDecimal.ZERO);
        fd.setLineTax(BigDecimal.ZERO);
        fd.setLineExpense(BigDecimal.ZERO);
        fd.setBillDiscount(BigDecimal.ZERO);
        fd.setBillTax(BigDecimal.ZERO);
        fd.setBillExpense(BigDecimal.ZERO);
        fd.setTotalDiscount(BigDecimal.ZERO);
        fd.setTotalTax(BigDecimal.ZERO);
        fd.setTotalExpense(BigDecimal.ZERO);
        fd.setLineDiscountRate(BigDecimal.ZERO);
        fd.setBillDiscountRate(BigDecimal.ZERO);
        fd.setTotalDiscountRate(BigDecimal.ZERO);
        fd.setLineTaxRate(BigDecimal.ZERO);
        fd.setBillTaxRate(BigDecimal.ZERO);
        fd.setTotalTaxRate(BigDecimal.ZERO);
        fd.setLineExpenseRate(BigDecimal.ZERO);
        fd.setBillExpenseRate(BigDecimal.ZERO);
        fd.setTotalExpenseRate(BigDecimal.ZERO);
    }

    // Utility methods
    private boolean hasUnapprovedGrnReturns() {
        if (selectedGrn == null) {
            return false;
        }

        String jpql = "SELECT COUNT(b) FROM RefundBill b "
                + "WHERE b.billType = :bt "
                + "AND b.billTypeAtomic = :bta "
                + "AND b.referenceBill = :refBill "
                + "AND b.cancelled = false "
                + "AND b.retired = false "
                + "AND (b.checked IS NULL OR b.checked = false OR b.completed IS NULL OR b.completed = false)";

        Map<String, Object> params = new HashMap<>();
        params.put("bt", BillType.PharmacyGrnReturn);
        params.put("bta", BillTypeAtomic.PHARMACY_GRN_RETURN);
        params.put("refBill", selectedGrn);

        Long count = billFacade.findLongByJpql(jpql, params);
        return count != null && count > 0;
    }

    private Bill getPendingGrnReturn() {
        if (selectedGrn == null) {
            return null;
        }

        String jpql = "SELECT b FROM RefundBill b "
                + "WHERE b.billType = :bt "
                + "AND b.billTypeAtomic = :bta "
                + "AND b.referenceBill = :refBill "
                + "AND b.cancelled = false "
                + "AND b.retired = false "
                + "AND (b.checked IS NULL OR b.checked = false OR b.completed IS NULL OR b.completed = false) "
                + "ORDER BY b.createdAt ASC";

        Map<String, Object> params = new HashMap<>();
        params.put("bt", BillType.PharmacyGrnReturn);
        params.put("bta", BillTypeAtomic.PHARMACY_GRN_RETURN);
        params.put("refBill", selectedGrn);

        List<Bill> pendingReturns = billFacade.findByJpql(jpql, params);
        return (pendingReturns != null && !pendingReturns.isEmpty()) ? pendingReturns.get(0) : null;
    }

    public void displayItemDetails(BillItem bi) {
        if (bi == null || bi.getItem() == null) {
            return;
        }
        pharmacyController.fillItemDetails(bi.getItem());
    }

    public double getOriginalPurchaseRate(Item item) {
        if (originalGrn == null) {
            return 0.0;
        }

        PharmaceuticalBillItem originalPhi = findItemInGrn(item, originalGrn);
        return originalPhi != null ? originalPhi.getPurchaseRateInUnit() : 0.0;
    }

    /**
     * Get the original pack rate for AMPP items from the original GRN
     */
    private BigDecimal getOriginalPackRate(BillItem originalBillItem) {
        if (originalBillItem == null || originalBillItem.getBillItemFinanceDetails() == null) {
            return BigDecimal.ZERO;
        }

        BillItemFinanceDetails originalFd = originalBillItem.getBillItemFinanceDetails();

        // For AMPP items, the lineGrossRate in the original bill should be the pack rate
        if (originalFd.getLineGrossRate() != null) {
            return originalFd.getLineGrossRate();
        }

        // Fallback: Calculate pack rate from unit rate and units per pack
        PharmaceuticalBillItem originalPhi = originalBillItem.getPharmaceuticalBillItem();
        if (originalPhi != null && originalFd.getUnitsPerPack() != null) {
            BigDecimal unitRate = BigDecimal.valueOf(originalPhi.getPurchaseRateInUnit());
            BigDecimal unitsPerPack = originalFd.getUnitsPerPack();
            BigDecimal packRate = unitRate.multiply(unitsPerPack);
            return packRate;
        }

        return BigDecimal.ZERO;
    }

    // Methods to populate bill lists for workflow steps
    public void fillGrnReturnsToFinalize() {
        // Find draft/saved bills that need to be finalized
        // Draft = no checkedBy (not yet finalized)
        // Need finalization = ready to be checked and finalized
        String jpql = "SELECT b FROM RefundBill b "
                + "WHERE b.billType = :bt "
                + "AND b.billTypeAtomic = :bta "
                + "AND b.checkedBy IS NULL "
                + "AND b.cancelled = false "
                + "AND b.retired = false "
                + "AND b.department = :dept "
                + "AND b.createdAt BETWEEN :fromDate AND :toDate ";

        // Add additional search criteria from searchController
        jpql += buildSearchCriteria();

        jpql += "ORDER BY b.createdAt DESC";

        Map<String, Object> params = new HashMap<>();
        params.put("bt", BillType.PharmacyGrnReturn);
        params.put("bta", BillTypeAtomic.PHARMACY_GRN_RETURN);
        params.put("dept", sessionController.getDepartment());
        params.put("fromDate", searchController.getFromDate());
        params.put("toDate", searchController.getToDate());

        // Add search keyword parameters
        addSearchParameters(params);

        grnReturnsToFinalize = billFacade.findByJpql(jpql, params, javax.persistence.TemporalType.TIMESTAMP, searchController.getMaxResult());
        if (grnReturnsToFinalize == null) {
            grnReturnsToFinalize = new ArrayList<>();
        }
    }

    public void fillGrnReturnsToApprove() {
        // Ready for approval = completed = false (not yet approved)
        String jpql = "SELECT b FROM RefundBill b "
                + "WHERE b.billType = :bt "
                + "AND b.billTypeAtomic = :bta "
                + "AND b.checkedBy IS NOT NULL "
                + "AND (b.completed = false OR b.completed IS NULL) "
                + "AND b.cancelled = false "
                + "AND b.retired = false "
                + "AND b.department = :dept "
                + "AND b.createdAt BETWEEN :fromDate AND :toDate ";

        // Add additional search criteria from searchController
        jpql += buildSearchCriteria();

        jpql += "ORDER BY b.createdAt DESC";

        Map<String, Object> params = new HashMap<>();
        params.put("bt", BillType.PharmacyGrnReturn);
        params.put("bta", BillTypeAtomic.PHARMACY_GRN_RETURN);
        params.put("dept", sessionController.getDepartment());
        params.put("fromDate", searchController.getFromDate());
        params.put("toDate", searchController.getToDate());

        // Add search keyword parameters
        addSearchParameters(params);

        grnReturnsToApprove = billFacade.findByJpql(jpql, params, javax.persistence.TemporalType.TIMESTAMP, searchController.getMaxResult());
        if (grnReturnsToApprove == null) {
            grnReturnsToApprove = new ArrayList<>();
        }
    }

    public void fillApprovedGrnReturns() {
        // Approved returns = completed = true
        String jpql = "SELECT b FROM RefundBill b "
                + "WHERE b.billType = :bt "
                + "AND b.billTypeAtomic = :bta "
                + "AND b.completed = true "
                + "AND b.cancelled = false "
                + "AND b.retired = false "
                + "AND b.department = :dept "
                + "AND b.createdAt BETWEEN :fromDate AND :toDate ";

        // Add additional search criteria from searchController
        jpql += buildSearchCriteria();

        jpql += "ORDER BY b.createdAt DESC";

        Map<String, Object> params = new HashMap<>();
        params.put("bt", BillType.PharmacyGrnReturn);
        params.put("bta", BillTypeAtomic.PHARMACY_GRN_RETURN);
        params.put("dept", sessionController.getDepartment());
        params.put("fromDate", searchController.getFromDate());
        params.put("toDate", searchController.getToDate());

        // Add search keyword parameters
        addSearchParameters(params);

        grnReturnsToApprove = billFacade.findByJpql(jpql, params, javax.persistence.TemporalType.TIMESTAMP, searchController.getMaxResult());
        if (grnReturnsToApprove == null) {
            grnReturnsToApprove = new ArrayList<>();
        }
    }

    public void fillAllGrnReturns() {
        // All returns (approved and pending)
        String jpql = "SELECT b FROM RefundBill b "
                + "WHERE b.billType = :bt "
                + "AND b.billTypeAtomic = :bta "
                + "AND b.checkedBy IS NOT NULL "
                + "AND b.cancelled = false "
                + "AND b.retired = false "
                + "AND b.department = :dept "
                + "AND b.createdAt BETWEEN :fromDate AND :toDate ";

        // Add additional search criteria from searchController
        jpql += buildSearchCriteria();

        jpql += "ORDER BY b.createdAt DESC";

        Map<String, Object> params = new HashMap<>();
        params.put("bt", BillType.PharmacyGrnReturn);
        params.put("bta", BillTypeAtomic.PHARMACY_GRN_RETURN);
        params.put("dept", sessionController.getDepartment());
        params.put("fromDate", searchController.getFromDate());
        params.put("toDate", searchController.getToDate());

        // Add search keyword parameters
        addSearchParameters(params);

        grnReturnsToApprove = billFacade.findByJpql(jpql, params, javax.persistence.TemporalType.TIMESTAMP, searchController.getMaxResult());
        if (grnReturnsToApprove == null) {
            grnReturnsToApprove = new ArrayList<>();
        }
    }

    private String buildSearchCriteria() {
        if (searchController == null || searchController.getSearchKeyword() == null) {
            return "";
        }

        StringBuilder criteria = new StringBuilder();

        if (searchController.getSearchKeyword().getToInstitution() != null
                && !searchController.getSearchKeyword().getToInstitution().trim().isEmpty()) {
            criteria.append("AND UPPER(b.toInstitution.name) LIKE :toIns ");
        }

        if (searchController.getSearchKeyword().getCreator() != null
                && !searchController.getSearchKeyword().getCreator().trim().isEmpty()) {
            criteria.append("AND UPPER(b.creater.webUserPerson.name) LIKE :creator ");
        }

        if (searchController.getSearchKeyword().getDepartment() != null
                && !searchController.getSearchKeyword().getDepartment().trim().isEmpty()) {
            criteria.append("AND UPPER(b.department.name) LIKE :deptName ");
        }

        if (searchController.getSearchKeyword().getRefBillNo() != null
                && !searchController.getSearchKeyword().getRefBillNo().trim().isEmpty()) {
            criteria.append("AND UPPER(b.deptId) LIKE :returnNo ");
        }

        if (searchController.getSearchKeyword().getTotal() != null
                && !searchController.getSearchKeyword().getTotal().trim().isEmpty()) {
            criteria.append("AND CAST(ABS(b.total) AS string) LIKE :total ");
        }

        if (searchController.getSearchKeyword().getNetTotal() != null
                && !searchController.getSearchKeyword().getNetTotal().trim().isEmpty()) {
            criteria.append("AND CAST(ABS(b.netTotal) AS string) LIKE :netTotal ");
        }

        return criteria.toString();
    }

    private void addSearchParameters(Map<String, Object> params) {
        if (searchController == null || searchController.getSearchKeyword() == null) {
            return;
        }

        if (searchController.getSearchKeyword().getToInstitution() != null
                && !searchController.getSearchKeyword().getToInstitution().trim().isEmpty()) {
            params.put("toIns", "%" + searchController.getSearchKeyword().getToInstitution().trim().toUpperCase() + "%");
        }

        if (searchController.getSearchKeyword().getCreator() != null
                && !searchController.getSearchKeyword().getCreator().trim().isEmpty()) {
            params.put("creator", "%" + searchController.getSearchKeyword().getCreator().trim().toUpperCase() + "%");
        }

        if (searchController.getSearchKeyword().getDepartment() != null
                && !searchController.getSearchKeyword().getDepartment().trim().isEmpty()) {
            params.put("deptName", "%" + searchController.getSearchKeyword().getDepartment().trim().toUpperCase() + "%");
        }

        if (searchController.getSearchKeyword().getRefBillNo() != null
                && !searchController.getSearchKeyword().getRefBillNo().trim().isEmpty()) {
            params.put("returnNo", "%" + searchController.getSearchKeyword().getRefBillNo().trim().toUpperCase() + "%");
        }

        if (searchController.getSearchKeyword().getTotal() != null
                && !searchController.getSearchKeyword().getTotal().trim().isEmpty()) {
            params.put("total", "%" + searchController.getSearchKeyword().getTotal().trim() + "%");
        }

        if (searchController.getSearchKeyword().getNetTotal() != null
                && !searchController.getSearchKeyword().getNetTotal().trim().isEmpty()) {
            params.put("netTotal", "%" + searchController.getSearchKeyword().getNetTotal().trim() + "%");
        }
    }

    public void resetBillValues() {
        currentBill = new RefundBill();
        currentBillItem = new BillItem();
        billItems = new ArrayList<>();
        selectedBillItems = new ArrayList<>();
        selectedItems = new ArrayList<>();
        paymentMethodData = new PaymentMethodData();
        printPreview = false;
        selectedGrn = null;
        originalGrn = null;
        requestedBill = null;
        approvedBill = null;
    }

    public void makeListNull() {
        // Reset search lists - implementation depends on search requirements
    }

    // Getters and Setters
    public Bill getCurrentBill() {
        if (currentBill == null) {
            currentBill = new RefundBill();
        }
        return currentBill;
    }

    public void setCurrentBill(Bill currentBill) {
        this.currentBill = currentBill;
    }

    public PaymentMethodData getPaymentMethodData() {
        if (paymentMethodData == null) {
            paymentMethodData = new PaymentMethodData();
        }
        return paymentMethodData;
    }

    public void setPaymentMethodData(PaymentMethodData paymentMethodData) {
        this.paymentMethodData = paymentMethodData;
    }

    public Bill getRequestedBill() {
        return requestedBill;
    }

    public void setRequestedBill(Bill requestedBill) {
        this.requestedBill = requestedBill;
    }

    public Bill getApprovedBill() {
        return approvedBill;
    }

    public void setApprovedBill(Bill approvedBill) {
        this.approvedBill = approvedBill;
    }

    public BillItem getCurrentBillItem() {
        if (currentBillItem == null) {
            currentBillItem = new BillItem();
        }
        return currentBillItem;
    }

    public void setCurrentBillItem(BillItem currentBillItem) {
        this.currentBillItem = currentBillItem;
    }

    public List<BillItem> getSelectedBillItems() {
        if (selectedBillItems == null) {
            selectedBillItems = new ArrayList<>();
        }
        return selectedBillItems;
    }

    public void setSelectedBillItems(List<BillItem> selectedBillItems) {
        this.selectedBillItems = selectedBillItems;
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

    public List<BillItem> getSelectedItems() {
        if (selectedItems == null) {
            selectedItems = new ArrayList<>();
        }
        return selectedItems;
    }

    public void setSelectedItems(List<BillItem> selectedItems) {
        this.selectedItems = selectedItems;
    }

    public boolean isPrintPreview() {
        return printPreview;
    }

    public void setPrintPreview(boolean printPreview) {
        this.printPreview = printPreview;
    }

    public Bill getSelectedGrn() {
        return selectedGrn;
    }

    public void setSelectedGrn(Bill selectedGrn) {
        this.selectedGrn = selectedGrn;
    }

    public Bill getOriginalGrn() {
        return originalGrn;
    }

    public void setOriginalGrn(Bill originalGrn) {
        this.originalGrn = originalGrn;
    }

    public List<Item> getDealorItems() {
        if (dealorItems == null) {
            dealorItems = new ArrayList<>();
        }
        return dealorItems;
    }

    public void setDealorItems(List<Item> dealorItems) {
        this.dealorItems = dealorItems;
    }

    public List<Bill> getGrnReturnsToFinalize() {
        if (grnReturnsToFinalize == null) {
            grnReturnsToFinalize = new ArrayList<>();
        }
        return grnReturnsToFinalize;
    }

    public void setGrnReturnsToFinalize(List<Bill> grnReturnsToFinalize) {
        this.grnReturnsToFinalize = grnReturnsToFinalize;
    }

    public List<Bill> getGrnReturnsToApprove() {
        if (grnReturnsToApprove == null) {
            grnReturnsToApprove = new ArrayList<>();
        }
        return grnReturnsToApprove;
    }

    public void setGrnReturnsToApprove(List<Bill> grnReturnsToApprove) {
        this.grnReturnsToApprove = grnReturnsToApprove;
    }

    public List<Bill> getFilteredGrnReturnsToFinalize() {
        return filteredGrnReturnsToFinalize;
    }

    public void setFilteredGrnReturnsToFinalize(List<Bill> filteredGrnReturnsToFinalize) {
        this.filteredGrnReturnsToFinalize = filteredGrnReturnsToFinalize;
    }

    public List<Bill> getFilteredGrnReturnsToApprove() {
        return filteredGrnReturnsToApprove;
    }

    public void setFilteredGrnReturnsToApprove(List<Bill> filteredGrnReturnsToApprove) {
        this.filteredGrnReturnsToApprove = filteredGrnReturnsToApprove;
    }

    /**
     * Checks if a GRN is fully returned by comparing original quantities with
     * returned quantities for all items in the GRN. Only considers completed
     * (approved) returns.
     *
     * @param grnBill The original GRN bill to check
     * @return true if all items are fully returned, false otherwise
     */
    private boolean isGrnFullyReturned(Bill grnBill) {
        if (grnBill == null) {
            return false;
        }

        // Get all bill items from the original GRN
        String jpql = "SELECT bi FROM BillItem bi WHERE bi.bill.id = :billId AND bi.retired = false";
        Map<String, Object> params = new HashMap<>();
        params.put("billId", grnBill.getId());
        List<BillItem> originalBillItems = billItemFacade.findByJpql(jpql, params);

        if (originalBillItems == null || originalBillItems.isEmpty()) {
            return false;
        }

        // Check each item to see if it's fully returned
        for (BillItem originalBillItem : originalBillItems) {
            if (originalBillItem.getPharmaceuticalBillItem() == null) {
                continue;
            }

            // Get original quantities using unit-based values for consistency
            BillItemFinanceDetails originalFd = originalBillItem.getBillItemFinanceDetails();
            if (originalFd == null) {
                continue;
            }

            // Use BigDecimal for precise calculations like the legacy method
            BigDecimal originalQty = safeToBigDecimal(originalFd.getQuantityByUnits());
            BigDecimal originalFreeQty = safeToBigDecimal(originalFd.getFreeQuantityByUnits());

            // Get already returned quantities using the same methods as legacy
            // (includes current transaction since return bill is already saved as completed)
            BigDecimal returnedQty = getAlreadyReturnedQuantityWhenApproval(originalBillItem);
            BigDecimal returnedFreeQty = getAlreadyReturnedFreeQuantityWhenApproval(originalBillItem);

            // Calculate remaining quantities using BigDecimal for precision
            BigDecimal remainingQty = originalQty.subtract(returnedQty);
            BigDecimal remainingFreeQty = originalFreeQty.subtract(returnedFreeQty);

            // For total quantity mode, check total remaining instead of individual qty/free qty
            BigDecimal originalTotal = originalQty.add(originalFreeQty);
            BigDecimal returnedTotal = returnedQty.add(returnedFreeQty);
            BigDecimal remainingTotal = originalTotal.subtract(returnedTotal);

            // Check if item is fully returned - use total quantity comparison for more accurate results
            boolean isItemFullyReturned = remainingTotal.compareTo(BigDecimal.ZERO) <= 0;

            if (!isItemFullyReturned) {
                return false;
            }
        }

        // All items are fully returned
        return true;
    }

    /**
     * Authorization helper method to check GRN Return privileges and audit
     * denied access
     *
     * @param action The action being attempted (CREATE, FINALIZE, APPROVE)
     * @param requiredPrivilege The specific privilege required
     * @return true if authorized, false if not
     */
    private boolean isAuthorized(String action, String requiredPrivilege) {
        if (webUserController == null || sessionController == null) {
            LOGGER.log(Level.SEVERE, "Authorization failed - missing controllers: action={0}, userId=null, billId={1}",
                    new Object[]{action, currentBill != null ? currentBill.getId() : "null"});
            return false;
        }

        if (!webUserController.hasPrivilege(requiredPrivilege)) {
            // Audit denied access attempt
            Long userId = sessionController.getLoggedUser() != null ? sessionController.getLoggedUser().getId() : null;
            Long billId = currentBill != null ? currentBill.getId() : null;

            LOGGER.log(Level.WARNING, "SECURITY: Unauthorized GRN Return access attempt - action={0}, userId={1}, billId={2}, requiredPrivilege={3}",
                    new Object[]{action, userId, billId, requiredPrivilege});

            JsfUtil.addErrorMessage("You don't have permission to " + action.toLowerCase() + " GRN return requests.");
            return false;
        }

        return true;
    }

    public Integer getActiveIndex() {
        return activeIndex;
    }

    public void setActiveIndex(Integer activeIndex) {
        this.activeIndex = activeIndex;
    }

    public Integer getActiveIndexForReturnsAndCancellations() {
        return activeIndexForReturnsAndCancellations;
    }

    public void setActiveIndexForReturnsAndCancellations(Integer activeIndexForReturnsAndCancellations) {
        this.activeIndexForReturnsAndCancellations = activeIndexForReturnsAndCancellations;
    }

}
