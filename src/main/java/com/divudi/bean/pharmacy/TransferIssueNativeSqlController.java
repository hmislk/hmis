/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.bean.pharmacy;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.PageMetadataRegistry;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.OptionScope;
import com.divudi.core.data.admin.ConfigOptionInfo;
import com.divudi.core.data.admin.PageMetadata;
import com.divudi.core.data.admin.PrivilegeInfo;
import com.divudi.core.data.dto.TransferIssueItemRowDto;
import com.divudi.core.data.dto.TransferIssuePrintDto;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.pharmacy.PharmacyTransferIssueDraftItem;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.PharmacyTransferIssueDraftItemFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.service.pharmacy.TransferIssueNativeSqlService;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;

/**
 * SessionScoped controller for the native-SQL transfer issue workflow.
 *
 * Mirrors TransferIssueForRequestsController in its responsibility but:
 *  - Uses List&lt;TransferIssueItemRowDto&gt; instead of entity BillItem lists
 *  - Uses TransferIssuePrintDto for print display instead of entity Bill
 *  - Uses TransferIssueNativeSqlService for data loading and settlement
 *  - Does NOT involve UserStockController (stock checked directly before settle)
 *
 * Bean name: transferIssueNativeSqlController (matches @Named and XHTML EL)
 * Related issue: #20583
 */
@Named
@SessionScoped
public class TransferIssueNativeSqlController implements Serializable {

    private static final long serialVersionUID = 1L;

    private static final Logger LOGGER = Logger.getLogger(TransferIssueNativeSqlController.class.getName());

    // ---- State ----
    private Bill requestedBill;
    private Long requestedBillId;
    private Bill issuedBill;
    private List<TransferIssueItemRowDto> issueItems;
    private TransferIssuePrintDto printDto;
    private boolean printPreview;
    private boolean draftMode;

    /**
     * Set when {@link #finalizeDraftNativeIssue()} has already shown a stock-shortage
     * warning for the current {@link #issueItems} and stopped short of finalizing, so
     * the user could go back and adjust quantities. A second Finalize click with this
     * still true (i.e. nothing was edited in between — see
     * {@link #onQuantityChangeForTransferIssue} / {@link #remove}, which clear it)
     * is treated as "finalize anyway" and proceeds despite the shortage.
     */
    private boolean stockWarningAcknowledged;

    /**
     * Non-retired, unapproved PHARMACY_ISSUE_PRE drafts for the session department that are
     * currently blocking a new Fast Issue. Populated by {@link #navigateToIssueRequestNative()}
     * when the block fires, so pharmacy_transfer_request_list.xhtml can list them with a
     * one-click cancel instead of leaving the user stuck (#23608).
     */
    private List<Bill> blockingPendingDrafts;

    // ---- Injected ----
    @Inject
    private SessionController sessionController;

    @Inject
    private WebUserController webUserController;

    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;

    @Inject
    private PageMetadataRegistry pageMetadataRegistry;

    /**
     * Legacy entity-based controller. Injected so a draft saved before the native-SQL
     * workflow existed (real persisted BillItem rows) can be dispatched to its own
     * load/cancel logic instead of being mishandled by the native path (#23608 review).
     */
    @Inject
    private TransferIssueForRequestsController transferIssueForRequestsController;

    @EJB
    private BillFacade billFacade;

    @EJB
    private BillItemFacade billItemFacade;

    @EJB
    private BillNumberGenerator billNumberBean;

    @EJB
    private TransferIssueNativeSqlService transferIssueNativeSqlService;

    @EJB
    private PharmacyTransferIssueDraftItemFacade pharmacyTransferIssueDraftItemFacade;

    // -----------------------------------------------------------------------
    // Lifecycle
    // -----------------------------------------------------------------------

    @PostConstruct
    public void init() {
        registerPageMetadata();
        // No heavy initialization — list is loaded on navigation
    }

    /**
     * Register page metadata for the admin configuration interface
     */
    private void registerPageMetadata() {
        if (pageMetadataRegistry == null) {
            return;
        }

        PageMetadata metadata = new PageMetadata(
                "pharmacy/pharmacy_transfer_issue_native",
                "Pharmacy Transfer Issue (Native)",
                "Issue stock transfers to another department using the native SQL workflow",
                "TransferIssueNativeSqlController"
        );

        metadata.addConfigOption(new ConfigOptionInfo(
                "Pharmacy Transfer Issue A4 Paper",
                "Controls whether transfer issue receipts print on A4 paper",
                OptionScope.APPLICATION
        ));
        metadata.addConfigOption(new ConfigOptionInfo(
                "Use Save Finalize Approve Workflow for Issue for Requests",
                "Enables the multi-step save, finalize, and approve workflow for issuing against transfer requests",
                OptionScope.APPLICATION
        ));

        metadata.addPrivilege(new PrivilegeInfo(
                "Admin",
                "Administrative access to configuration interface",
                "Controls visibility of the Config button"
        ));
        metadata.addPrivilege(new PrivilegeInfo(
                "PharmacyIssueForRequestApprove",
                "Permission to approve stock transfer issues raised against requests"
        ));
        metadata.addPrivilege(new PrivilegeInfo(
                "PharmacyIssueForRequestFinalize",
                "Permission to finalize stock transfer issues raised against requests"
        ));
        metadata.addPrivilege(new PrivilegeInfo(
                "PharmacyIssueForRequestSave",
                "Permission to save stock transfer issues raised against requests"
        ));
        metadata.addPrivilege(new PrivilegeInfo(
                "PharmacyTransferViewRates",
                "Permission to view purchase/transfer rates on the transfer issue screen"
        ));

        pageMetadataRegistry.registerPage(metadata);
    }

    // -----------------------------------------------------------------------
    // Navigation
    // -----------------------------------------------------------------------

    /**
     * Loads requested items via native service and navigates to the native issue page.
     * Mirrors TransferIssueForRequestsController.navigateToPharmacyIssueForRequestsById().
     */
    public String navigateToIssueRequestNative() {
        if (requestedBillId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }

        requestedBill = billFacade.findWithoutCache(requestedBillId);
        if (requestedBill == null) {
            JsfUtil.addErrorMessage("Request bill not found.");
            return null;
        }
        if (refuseIfRequestCancelled(requestedBill)) {
            return null;
        }

        if (configOptionApplicationController.getBooleanValueByKey(
                "Use Save Finalize Approve Workflow for Issue for Requests", false)) {
            blockingPendingDrafts = loadPendingNativeIssueDraftsForDepartment();
            if (blockingPendingDrafts != null && !blockingPendingDrafts.isEmpty()) {
                JsfUtil.addErrorMessage("There is already a pending fast issue for this department. "
                        + "Finalize or approve it from Disbursement → Issues → Finalize/Approve Issues, "
                        + "or cancel it in the list shown below if it was started by mistake.");
                return null;
            }
        }
        blockingPendingDrafts = null;

        printPreview = false;
        printDto = null;
        draftMode = false;
        issuedBill = new BilledBill();
        stockWarningAcknowledged = false;

        boolean byPurchaseRate = configOptionApplicationController.getBooleanValueByKey(
                "Pharmacy Transfer is by Purchase Rate", false);
        boolean byCostRate = configOptionApplicationController.getBooleanValueByKey(
                "Pharmacy Transfer is by Cost Rate", false);

        issueItems = transferIssueNativeSqlService.loadRequestedItemsForIssue(
                requestedBillId,
                sessionController.getDepartment().getId(),
                byPurchaseRate,
                byCostRate);

        if (issueItems == null || issueItems.isEmpty()) {
            JsfUtil.addErrorMessage("No items available to issue for this request.");
            return null;
        }

        return "/pharmacy/pharmacy_transfer_issue_native?faces-redirect=true";
    }

    public String navigateBackToRequestList() {
        return "/pharmacy/pharmacy_transfer_request_list?faces-redirect=true";
    }

    // -----------------------------------------------------------------------
    // Save → Finalize → Approve draft workflow (native / fast issue)
    // -----------------------------------------------------------------------

    /**
     * Loads the non-retired, unapproved PHARMACY_ISSUE_PRE drafts for the session department.
     * A non-empty result blocks a new Fast Issue; the caller surfaces the list to the user so
     * they can finalize/approve or cancel it rather than being stuck (#23608).
     */
    private List<Bill> loadPendingNativeIssueDraftsForDepartment() {
        String jpql = "select b from Bill b "
                + " where b.retired = false "
                + " and b.billTypeAtomic = :bTp "
                + " and b.checked = :checked "
                + " and b.department = :dept "
                + " order by b.createdAt";
        Map<String, Object> params = new HashMap<>();
        params.put("bTp", BillTypeAtomic.PHARMACY_ISSUE_PRE);
        params.put("checked", false);
        params.put("dept", sessionController.getDepartment());
        return billFacade.findByJpql(jpql, params);
    }

    /**
     * True if {@code draft} already has real, non-retired {@link com.divudi.core.entity.BillItem}
     * rows — i.e. it was saved through the legacy entity-based workflow
     * ({@code TransferIssueForRequestsController.saveDraftIssue()}) rather than the native-SQL
     * Save Draft step, which persists only the bill header. Callers must dispatch such drafts to
     * the legacy controller instead of the native load/settle path, which would otherwise discard
     * those rows and, on Approve, insert a second set into the same bill (#23608 review, Codex).
     */
    private boolean hasEntityBackedItems(Bill draft) {
        String jpql = "select count(bi) from BillItem bi where bi.bill = :bill and bi.retired = false";
        Map<String, Object> params = new HashMap<>();
        params.put("bill", draft);
        return billItemFacade.findLongByJpql(jpql, params) > 0;
    }

    /**
     * Cancels (soft-retires) a single pending PHARMACY_ISSUE_PRE draft identified by row.
     * Serves both the blocking-draft panel on pharmacy_transfer_request_list.xhtml and the
     * Cancel button on the Finalize Issues recovery list. An already-approved (checked) draft
     * cannot be cancelled here.
     */
    public void cancelPendingNativeIssueDraft(Bill draft) {
        if (!isAuthorized("CANCEL_PENDING_NATIVE_ISSUE", "PharmacyTransferIssueCancel")) {
            return;
        }
        if (draft == null || draft.getId() == null) {
            JsfUtil.addErrorMessage("No pending fast issue selected to cancel.");
            return;
        }
        if (hasEntityBackedItems(draft)) {
            // Entity-backed legacy draft — its cancel also retires the persisted BillItem
            // rows, which the native path below does not touch (#23608 review, Codex).
            transferIssueForRequestsController.setIssuedBill(draft);
            transferIssueForRequestsController.cancelPendingIssue();
            blockingPendingDrafts = loadPendingNativeIssueDraftsForDepartment();
            if (blockingPendingDrafts.isEmpty()) {
                blockingPendingDrafts = null;
            }
            return;
        }
        Bill fresh = billFacade.find(draft.getId());
        if (fresh == null || fresh.isRetired()) {
            JsfUtil.addErrorMessage("This pending fast issue was not found or is already cancelled.");
        } else if (fresh.getBillTypeAtomic() != BillTypeAtomic.PHARMACY_ISSUE_PRE
                || fresh.getDepartment() == null
                || !fresh.getDepartment().equals(sessionController.getDepartment())) {
            // Defense-in-depth: the recovery lists this is wired to are already
            // department/type-scoped, but never soft-retire a bill of the wrong type or
            // department on the strength of that alone (#23608 review, CodeRabbit IDOR).
            JsfUtil.addErrorMessage("This bill is not a pending fast issue for your department.");
        } else if (fresh.isChecked()) {
            JsfUtil.addErrorMessage("This fast issue is already approved and cannot be cancelled here.");
        } else {
            fresh.setRetired(true);
            fresh.setRetiredAt(new Date());
            fresh.setRetirer(sessionController.getLoggedUser());
            fresh.setRetireComments("Pending fast issue draft cancelled to unblock the department (#23608)");
            billFacade.edit(fresh);
            JsfUtil.addSuccessMessage("Pending fast issue "
                    + (fresh.getDeptId() != null ? fresh.getDeptId() : ("#" + fresh.getId()))
                    + " cancelled. You can start a new issue now.");
        }
        blockingPendingDrafts = loadPendingNativeIssueDraftsForDepartment();
        if (blockingPendingDrafts.isEmpty()) {
            blockingPendingDrafts = null;
        }
    }

    public void saveDraftNativeIssue() {
        if (!isAuthorized("SAVE_DRAFT_NATIVE_ISSUE", "PharmacyIssueForRequestSave")) {
            return;
        }
        if (issueItems == null || issueItems.isEmpty()) {
            JsfUtil.addErrorMessage("No items to save. Please check the request.");
            return;
        }
        if (requestedBill == null) {
            JsfUtil.addErrorMessage("No request bill selected.");
            return;
        }
        if (refuseIfRequestCancelled(requestedBill)) {
            return;
        }
        BilledBill draft = new BilledBill();
        draft.setBillType(BillType.PharmacyTransferIssue);
        draft.setBillTypeAtomic(BillTypeAtomic.PHARMACY_ISSUE_PRE);
        draft.setBackwardReferenceBill(requestedBill);
        draft.setReferenceBill(requestedBill);
        draft.setFromInstitution(sessionController.getInstitution());
        draft.setFromDepartment(sessionController.getDepartment());
        draft.setToInstitution(requestedBill.getFromInstitution() != null
                ? requestedBill.getFromInstitution() : requestedBill.getInstitution());
        draft.setToDepartment(requestedBill.getFromDepartment() != null
                ? requestedBill.getFromDepartment() : requestedBill.getDepartment());
        draft.setInstitution(sessionController.getInstitution());
        draft.setDepartment(sessionController.getDepartment());
        draft.setCreater(sessionController.getLoggedUser());
        draft.setCreatedAt(new Date());
        draft.setCompleted(false);
        draft.setChecked(false);
        if (issuedBill != null) {
            draft.setToStaff(issuedBill.getToStaff());
        }
        issuedBill = draft;
        stampDepartmentTypeIfMissing();
        persistDraftWithItemSnapshot(draft, issueItems);
        draftMode = true;
        JsfUtil.addSuccessMessage("Draft fast issue saved. Please proceed to Finalize.");
    }

    /**
     * Freezes the exact rows/quantities/rates the user selected at Save time. Without this,
     * reopening the draft later (a different session Finalizing or Approving it) would have to
     * recompute item rows and quantities from the request's *current* remaining quantities,
     * silently issuing something other than what was saved (#23608 review, CodeRabbit).
     *
     * The draft bill header and every snapshot row are persisted via a single call to
     * {@code pharmacyTransferIssueDraftItemFacade.createDraftWithItems(...)} — one
     * container-managed EJB transaction — rather than a separate {@code billFacade.create(draft)}
     * plus one {@code create(...)} call per row: this controller is a plain CDI bean, not itself
     * transactional, so N+1 separate facade calls would each commit independently, and a failure
     * partway through could leave the draft bill committed with an incomplete item selection
     * (#23608 review, CodeRabbit).
     */
    private void persistDraftWithItemSnapshot(Bill draft, List<TransferIssueItemRowDto> items) {
        List<PharmacyTransferIssueDraftItem> snapshots = new ArrayList<>();
        if (items != null) {
            Date now = new Date();
            for (TransferIssueItemRowDto dto : items) {
                PharmacyTransferIssueDraftItem snapshot = toDraftItemEntity(dto, draft);
                snapshot.setCreatedAt(now);
                snapshots.add(snapshot);
            }
        }
        pharmacyTransferIssueDraftItemFacade.createDraftWithItems(draft, snapshots);
    }

    private PharmacyTransferIssueDraftItem toDraftItemEntity(TransferIssueItemRowDto dto, Bill draft) {
        PharmacyTransferIssueDraftItem e = new PharmacyTransferIssueDraftItem();
        e.setDraftBill(draft);
        e.setSerialNo(dto.getSerialNo());
        e.setItemName(dto.getItemName());
        e.setItemCode(dto.getItemCode());
        e.setBatchNo(dto.getBatchNo());
        e.setDateOfExpire(dto.getDateOfExpire());
        e.setRequestedBillItemId(dto.getRequestedBillItemId());
        e.setItemId(dto.getItemId());
        e.setAmpItemId(dto.getAmpItemId());
        e.setItemDtype(dto.getItemDtype());
        e.setDepartmentType(dto.getDepartmentType());
        e.setUnitsPerPack(dto.getUnitsPerPack());
        e.setDeptStockId(dto.getDeptStockId());
        e.setItemBatchId(dto.getItemBatchId());
        e.setAvailableStock(dto.getAvailableStock());
        e.setRequestedQty(dto.getRequestedQty());
        e.setAlreadyIssuedQty(dto.getAlreadyIssuedQty());
        e.setRemainingQty(dto.getRemainingQty());
        e.setIssuingQty(dto.getIssuingQty());
        e.setGrossRate(dto.getGrossRate());
        // Recompute rather than trust dto.getLineTotal(): it is refreshed only by the
        // "Issue QTY" field's keyup AJAX listener, so a qty typed and immediately followed by
        // Save Draft (no intervening keyup) would otherwise freeze a stale total into the
        // snapshot the Finalizer/Approver later reviews on screen.
        e.setLineTotal(computeLineTotal(dto.getGrossRate(), dto.getIssuingQty()));
        e.setPurchaseRate(dto.getPurchaseRate());
        e.setRetailRate(dto.getRetailRate());
        e.setWholesaleRate(dto.getWholesaleRate());
        e.setCostRate(dto.getCostRate());
        e.setBatchRetailRate(dto.getBatchRetailRate());
        e.setBatchPurchaseRate(dto.getBatchPurchaseRate());
        e.setBatchWholesaleRate(dto.getBatchWholesaleRate());
        e.setBatchCostRate(dto.getBatchCostRate());
        return e;
    }

    private TransferIssueItemRowDto toItemRowDto(PharmacyTransferIssueDraftItem e) {
        TransferIssueItemRowDto dto = new TransferIssueItemRowDto();
        dto.setSerialNo(e.getSerialNo());
        dto.setItemName(e.getItemName());
        dto.setItemCode(e.getItemCode());
        dto.setBatchNo(e.getBatchNo());
        dto.setDateOfExpire(e.getDateOfExpire());
        dto.setRequestedBillItemId(e.getRequestedBillItemId());
        dto.setItemId(e.getItemId());
        dto.setAmpItemId(e.getAmpItemId());
        dto.setItemDtype(e.getItemDtype());
        dto.setDepartmentType(e.getDepartmentType());
        dto.setUnitsPerPack(e.getUnitsPerPack());
        dto.setDeptStockId(e.getDeptStockId());
        dto.setItemBatchId(e.getItemBatchId());
        dto.setAvailableStock(e.getAvailableStock());
        dto.setRequestedQty(e.getRequestedQty());
        dto.setAlreadyIssuedQty(e.getAlreadyIssuedQty());
        dto.setRemainingQty(e.getRemainingQty());
        dto.setIssuingQty(e.getIssuingQty());
        dto.setGrossRate(e.getGrossRate());
        dto.setLineTotal(computeLineTotal(e.getGrossRate(), e.getIssuingQty()));
        dto.setPurchaseRate(e.getPurchaseRate());
        dto.setRetailRate(e.getRetailRate());
        dto.setWholesaleRate(e.getWholesaleRate());
        dto.setCostRate(e.getCostRate());
        dto.setBatchRetailRate(e.getBatchRetailRate());
        dto.setBatchPurchaseRate(e.getBatchPurchaseRate());
        dto.setBatchWholesaleRate(e.getBatchWholesaleRate());
        dto.setBatchCostRate(e.getBatchCostRate());
        return dto;
    }

    private static double computeLineTotal(BigDecimal grossRate, BigDecimal issuingQty) {
        if (grossRate == null || issuingQty == null) {
            return 0.0;
        }
        return grossRate.multiply(issuingQty).doubleValue();
    }

    /**
     * Reopens a saved PHARMACY_ISSUE_PRE draft for Finalize or Approve, dispatching by how it
     * was actually saved: an entity-backed legacy draft goes to
     * {@code TransferIssueForRequestsController}, which knows how to load its real BillItem
     * rows; a native-SQL draft is restored from its frozen item snapshot rather than
     * recomputed from the request's current remaining quantities (#23608).
     */
    public String loadDraftNativeIssueForEditing(Bill draft) {
        makeNull();
        if (draft == null || draft.getId() == null) {
            JsfUtil.addErrorMessage("Invalid draft bill.");
            return null;
        }
        if (hasEntityBackedItems(draft)) {
            return transferIssueForRequestsController.loadDraftIssueForEditing(draft);
        }
        issuedBill = billFacade.find(draft.getId());
        if (issuedBill == null || issuedBill.isRetired()) {
            JsfUtil.addErrorMessage("Draft bill not found or already retired.");
            return null;
        }
        requestedBill = issuedBill.getReferenceBill();
        if (requestedBill == null) {
            JsfUtil.addErrorMessage("Request bill reference missing from draft.");
            return null;
        }
        List<PharmacyTransferIssueDraftItem> snapshot = pharmacyTransferIssueDraftItemFacade.findByDraftBill(issuedBill);
        if (snapshot == null || snapshot.isEmpty()) {
            JsfUtil.addErrorMessage("No saved item selection found for this draft "
                    + "(it may have been saved before item snapshots were tracked). "
                    + "Cancel it and start a new Fast Issue.");
            return null;
        }
        issueItems = new ArrayList<>();
        for (PharmacyTransferIssueDraftItem row : snapshot) {
            issueItems.add(toItemRowDto(row));
        }
        draftMode = true;
        printPreview = false;
        return "/pharmacy/pharmacy_transfer_issue_native?faces-redirect=true";
    }

    public synchronized void finalizeDraftNativeIssue() {
        if (!isAuthorized("FINALIZE_DRAFT_NATIVE_ISSUE", "PharmacyIssueForRequestFinalize")) {
            return;
        }
        if (issueItems == null || issueItems.isEmpty()) {
            JsfUtil.addErrorMessage("No items to finalize. The draft has no items left — cancel it and start over.");
            return;
        }
        if (issuedBill == null || issuedBill.getId() == null) {
            JsfUtil.addErrorMessage("No draft to finalize.");
            return;
        }
        Bill fresh = billFacade.find(issuedBill.getId());
        if (fresh == null || fresh.isRetired()) {
            JsfUtil.addErrorMessage("Draft not found.");
            return;
        }
        if (fresh.isCompleted()) {
            JsfUtil.addErrorMessage("Draft already finalized.");
            return;
        }
        if (refuseIfRequestCancelled(resolveTargetRequest(fresh))) {
            return;
        }
        if (!validateNoOverIssue(issueItems)) {
            return;
        }
        // Not a hard block — Finalize doesn't move stock, and the actual available
        // quantity can legitimately shift before this draft reaches Approve (other
        // drafts/issues competing for the same batch). Approve re-checks this for real
        // (checkStockSufficiency, called with the state-mutating steps still ahead of
        // it) right before moving stock, and that atomic check is what actually
        // prevents stock going negative — this is purely to warn the finalizer early.
        //
        // First time a shortage is seen for the current issueItems: stop here without
        // finalizing, so quantities stay editable and the user can go fix them. A
        // second Finalize click with nothing edited since (stockWarningAcknowledged
        // still true — see onQuantityChangeForTransferIssue/remove, which clear it on
        // any edit) is treated as "finalize anyway" and proceeds.
        List<String> stockWarnings = transferIssueNativeSqlService.checkStockSufficiency(issueItems);
        if (!stockWarnings.isEmpty() && !stockWarningAcknowledged) {
            for (String msg : stockWarnings) {
                JsfUtil.addWarningMessage("Stock may be insufficient by approval time — " + msg);
            }
            JsfUtil.addWarningMessage("Adjust quantities, or click Finalize again to proceed anyway.");
            stockWarningAcknowledged = true;
            return;
        }
        stockWarningAcknowledged = false;
        fresh.setCompleted(true);
        fresh.setCompletedAt(new Date());
        fresh.setCompletedBy(sessionController.getLoggedUser());
        billFacade.edit(fresh);
        issuedBill = fresh;
        JsfUtil.addSuccessMessage("Fast issue finalized. It is now pending approval.");
    }

    public synchronized String approveDraftNativeIssue() {
        if (!isAuthorized("APPROVE_DRAFT_NATIVE_ISSUE", "PharmacyIssueForRequestApprove")) {
            return null;
        }
        if (issueItems == null || issueItems.isEmpty()) {
            JsfUtil.addErrorMessage("No items to issue. Reload the draft and check quantities.");
            return null;
        }
        if (issuedBill == null || issuedBill.getId() == null) {
            JsfUtil.addErrorMessage("No draft bill to approve.");
            return null;
        }
        Bill fresh = billFacade.findWithoutCache(issuedBill.getId());
        if (fresh == null || fresh.isRetired()) {
            JsfUtil.addErrorMessage("Draft bill not found or retired.");
            return null;
        }
        if (!fresh.isCompleted()) {
            JsfUtil.addErrorMessage("This fast issue must be finalized before it can be approved.");
            return null;
        }
        if (fresh.isChecked()) {
            JsfUtil.addErrorMessage("This fast issue has already been approved.");
            makeNull();
            return null;
        }
        if (!validateNoOverIssue(issueItems)) {
            return null;
        }
        // Re-check stock right before approval starts: the draft may have sat waiting
        // for approval for a while, during which another session could have consumed
        // the same batch stock (e.g. via a different issue or a direct sale). The
        // atomic deductStock() UPDATE inside the settle service already guarantees
        // stock can never go negative, but without this upfront check that guard is
        // only discovered after checked=true and a bill number have already been
        // committed and then have to be rolled back — this mirrors the same
        // checkStockSufficiency() call settle() already does before touching state.
        List<String> stockErrors = transferIssueNativeSqlService.checkStockSufficiency(issueItems);
        if (!stockErrors.isEmpty()) {
            for (String msg : stockErrors) {
                JsfUtil.addErrorMessage("Insufficient stock — " + msg);
            }
            return null;
        }
        // Live re-check (not page-load values) before a bill number is drawn, so a stale
        // draft stops here without using a number. The service keeps the real guards.
        if (!liveChecksPass(issueItems)) {
            return null;
        }
        fresh.setChecked(true);
        fresh.setCheckeAt(new Date());
        fresh.setApproveUser(sessionController.getLoggedUser());
        billFacade.edit(fresh);

        applyBillNumbers(fresh);

        Long staffId = null;
        if (fresh.getToStaff() != null) {
            staffId = fresh.getToStaff().getId();
        }
        try {
            printDto = transferIssueNativeSqlService.settle(
                    fresh,
                    issueItems,
                    sessionController.getDepartment().getId(),
                    sessionController.getInstitution().getId(),
                    staffId);
        } catch (com.divudi.service.pharmacy.TransferIssueConflictException ex) {
            fresh.setChecked(false);
            fresh.setCheckeAt(null);
            fresh.setApproveUser(null);
            // Keep no unused bill number on the draft after a failed approve, and keep it a draft:
            // the service set PHARMACY_ISSUE on this object before it failed.
            fresh.setBillTypeAtomic(BillTypeAtomic.PHARMACY_ISSUE_PRE);
            fresh.setDeptId(null);
            fresh.setInsId(null);
            billFacade.edit(fresh);
            JsfUtil.addErrorMessage("Approval failed: " + ex.getMessage() + " The draft has been reset. Please try again.");
            return null;
        } catch (RuntimeException ex) {
            fresh.setChecked(false);
            fresh.setCheckeAt(null);
            fresh.setApproveUser(null);
            // Keep no unused bill number on the draft after a failed approve, and keep it a draft:
            // the service set PHARMACY_ISSUE on this object before it failed.
            fresh.setBillTypeAtomic(BillTypeAtomic.PHARMACY_ISSUE_PRE);
            fresh.setDeptId(null);
            fresh.setInsId(null);
            billFacade.edit(fresh);
            JsfUtil.addErrorMessage("Approval failed: " + ex.getMessage() + ". The draft has been reset — please try again.");
            return null;
        }
        enrichPrintDto(printDto, fresh);
        printPreview = true;
        draftMode = false;
        JsfUtil.addSuccessMessage("Transfer Issue Approved Successfully");
        return null;
    }

    public String cancelPendingNativeIssue() {
        if (!isAuthorized("CANCEL_PENDING_NATIVE_ISSUE", "PharmacyTransferIssueCancel")) {
            return "";
        }
        if (issuedBill == null || issuedBill.getId() == null) {
            JsfUtil.addErrorMessage("No draft to cancel.");
            return null;
        }
        Bill fresh = billFacade.find(issuedBill.getId());
        if (fresh != null && !fresh.isRetired()) {
            fresh.setRetired(true);
            fresh.setRetiredAt(new Date());
            fresh.setRetirer(sessionController.getLoggedUser());
            billFacade.edit(fresh);
        }
        makeNull();
        JsfUtil.addSuccessMessage("Draft fast issue cancelled.");
        return "/pharmacy/pharmacy_transfer_request_list?faces-redirect=true";
    }

    public String viewByBillId(Long billId) {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        makeNull();
        printDto = transferIssueNativeSqlService.loadPrintDtoByBillId(billId);
        if (printDto == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        printDto.setFooterCss(configOptionApplicationController
                .getLongTextValueByKey("Pharmacy Transfer Issue Bill Footer CSS"));
        printDto.setFooterText(configOptionApplicationController
                .getLongTextValueByKey("Pharmacy Transfer Issue Bill Footer Text"));
        printPreview = true;
        return "/pharmacy/pharmacy_transfer_issue_native?faces-redirect=true";
    }

    // -----------------------------------------------------------------------
    // Core settlement
    // -----------------------------------------------------------------------

    /**
     * Validates quantities, checks stock, builds the bill header, and delegates to
     * the native service to settle.
     * Mirrors TransferIssueForRequestsController.settle().
     */
    public void settle() {
        if (!isAuthorized("SETTLE_NATIVE_ISSUE", "PharmacyIssueForRequestFinalize")) {
            return;
        }
        if (issueItems == null || issueItems.isEmpty()) {
            JsfUtil.addErrorMessage("Nothing to issue. Please check quantities.");
            return;
        }

        if (requestedBill == null) {
            JsfUtil.addErrorMessage("No request bill selected.");
            return;
        }
        if (refuseIfRequestCancelled(requestedBill)) {
            return;
        }

        if (!validateNoOverIssue(issueItems)) {
            return;
        }

        List<String> stockErrors = transferIssueNativeSqlService.checkStockSufficiency(issueItems);
        if (!stockErrors.isEmpty()) {
            for (String msg : stockErrors) {
                JsfUtil.addErrorMessage("Insufficient stock — " + msg);
            }
            return;
        }

        buildIssueBillHeader();
        // Live re-check before a bill number is drawn (see liveChecksPass).
        if (!liveChecksPass(issueItems)) {
            return;
        }
        applyBillNumbers(issuedBill);

        // Staff is intentionally optional. Departments may issue to a ward or location
        // rather than a named individual. When staffId is null the service still deducts
        // dept stock and records StockHistory but skips the staff-stock credit step.
        // If staff enforcement is required in future, add a guard here:
        //   if (issuedBill.getToStaff() == null) { JsfUtil.addErrorMessage("..."); return; }
        Long staffId = null;
        if (issuedBill.getToStaff() != null) {
            staffId = issuedBill.getToStaff().getId();
        }

        try {
            printDto = transferIssueNativeSqlService.settle(
                    issuedBill,
                    issueItems,
                    sessionController.getDepartment().getId(),
                    sessionController.getInstitution().getId(),
                    staffId);
        } catch (com.divudi.service.pharmacy.TransferIssueConflictException ex) {
            com.divudi.core.entity.Staff prevStaffC = issuedBill.getToStaff();
            issuedBill = new com.divudi.core.entity.BilledBill();
            issuedBill.setToStaff(prevStaffC);
            JsfUtil.addErrorMessage("Settlement failed: " + ex.getMessage());
            return;
        } catch (RuntimeException ex) {
            // Reinitialise the bill so a retry gets a fresh entity rather than a
            // detached one with a stale JPA-generated ID from the failed flush.
            com.divudi.core.entity.Staff prevStaff = issuedBill.getToStaff();
            issuedBill = new com.divudi.core.entity.BilledBill();
            issuedBill.setToStaff(prevStaff);
            JsfUtil.addErrorMessage("Settlement failed: " + ex.getMessage());
            return;
        }

        enrichPrintDto(printDto, issuedBill);
        printPreview = true;
    }

    /**
     * Last read-only check against live database values, run just before a bill number
     * is drawn. Checks the remaining requested qty per request line and the department
     * stock per batch. Shows the same kind of messages as the service and returns false
     * on failure, so no number is drawn and nothing is saved. No locks are held, so a
     * race between this check and the save can still fail in the service.
     */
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

    private boolean refuseIfRequestCancelled(Bill req) {
        if (PharmacyBillSearch.isTransferRequestCancelledFresh(billFacade, req)) {
            JsfUtil.addErrorMessage("This transfer request has been cancelled and cannot be issued.");
            return true;
        }
        return false;
    }

    private boolean liveChecksPass(List<TransferIssueItemRowDto> items) {
        boolean ok = true;
        if (refuseIfRequestCancelled(resolveTargetRequest(issuedBill))) {
            ok = false;
        }
        for (String msg : transferIssueNativeSqlService.checkRemainingQtyLive(items)) {
            JsfUtil.addErrorMessage(msg);
            ok = false;
        }
        for (String msg : transferIssueNativeSqlService.checkStockSufficiency(items)) {
            JsfUtil.addErrorMessage("Insufficient dept stock — " + msg);
            ok = false;
        }
        return ok;
    }

    /**
     * Validates that the total issuing qty per request bill item does not exceed
     * the remaining requested qty (requestedQty - alreadyIssuedQty), summed across
     * every batch-split row for that request item — a single requested item can be
     * listed as several rows (one per batch) when availability forces a split, and
     * each row repeats the same requestedQty, so capping a row in isolation would
     * miss a user entering the full requested qty on two sibling batch rows.
     * Negative quantities are explicitly excluded from the sum. If they were included,
     * a user could enter qty=+100 on one batch row and qty=-60 on another row of the
     * same item, keeping the sum at 40 (under the limit) while settlement still issues
     * 100 units from the first row. Skipping negatives prevents that bypass.
     * The service's itemsToProcess filter (issuingQty > 0) is a second safety layer.
     * Shared by {@link #settle()} (single-step Issue), {@link #finalizeDraftNativeIssue()}
     * and {@link #approveDraftNativeIssue()} (Save/Finalize/Approve workflow).
     * Deliberately NOT called from {@link #saveDraftNativeIssue()} — a draft is a
     * work-in-progress the user should be free to save with incomplete/over/under
     * quantities and correct later; the gate belongs at Finalize (locking the draft
     * for approval) and Approve (moving stock), not at the save step.
     */
    private boolean validateNoOverIssue(List<TransferIssueItemRowDto> items) {
        Map<Long, Double> issuingByReqItem = new LinkedHashMap<>();
        Map<Long, String> nameByReqItem    = new LinkedHashMap<>();
        Map<Long, Double> maxByReqItem     = new LinkedHashMap<>();
        for (TransferIssueItemRowDto item : items) {
            long reqId   = item.getRequestedBillItemId();
            double qty   = item.getIssuingQty() != null ? item.getIssuingQty().doubleValue() : 0.0;
            if (qty <= 0) continue; // negative/zero qty excluded — see comment above
            double max   = item.getRequestedQty() - item.getAlreadyIssuedQty();
            issuingByReqItem.merge(reqId, qty, Double::sum);
            nameByReqItem.putIfAbsent(reqId, item.getItemName());
            maxByReqItem.putIfAbsent(reqId, max);
        }
        boolean overIssue = false;
        for (Map.Entry<Long, Double> e : issuingByReqItem.entrySet()) {
            double total = e.getValue();
            double max   = maxByReqItem.getOrDefault(e.getKey(), 0.0);
            if (total > max + 0.001) {
                JsfUtil.addErrorMessage(nameByReqItem.get(e.getKey())
                        + ": issue qty " + String.format("%.2f", total)
                        + " exceeds remaining requested qty " + String.format("%.2f", max));
                overIssue = true;
            }
        }
        return !overIssue;
    }

    // -----------------------------------------------------------------------
    // UI helpers
    // -----------------------------------------------------------------------

    /**
     * Recalculates item.lineTotal when the user changes issuingQty in the DataTable.
     * Mirrors TransferIssueForRequestsController.onQuantityChangeForTransferIssue().
     */
    public void onQuantityChangeForTransferIssue(TransferIssueItemRowDto item) {
        stockWarningAcknowledged = false;
        if (item == null || item.getIssuingQty() == null || item.getGrossRate() == null) {
            return;
        }
        double lineTotal = item.getGrossRate()
                .multiply(item.getIssuingQty())
                .doubleValue();
        item.setLineTotal(lineTotal);
    }

    /**
     * Removes an item from the issue list (user opt-out before settle).
     * Mirrors TransferIssueForRequestsController.remove().
     */
    public void remove(TransferIssueItemRowDto item) {
        stockWarningAcknowledged = false;
        if (issueItems != null) {
            issueItems.remove(item);
        }
    }

    /**
     * Returns the sum of line totals for all items currently queued for issue.
     * Displayed as "Issuing Value" in the panel.
     */
    public double getDisplayIssuedNetTotal() {
        if (issueItems == null) {
            return 0.0;
        }
        double tot = 0.0;
        for (TransferIssueItemRowDto item : issueItems) {
            tot += item.getLineTotal();
        }
        return tot;
    }

    /**
     * Resets all session state.
     * Mirrors TransferIssueForRequestsController.makeNull().
     */
    public void makeNull() {
        requestedBill = null;
        requestedBillId = null;
        issuedBill = null;
        issueItems = null;
        printDto = null;
        printPreview = false;
        draftMode = false;
        blockingPendingDrafts = null;
        stockWarningAcknowledged = false;
    }

    /**
     * Returns config option list for the page admin configuration interface.
     * Mirrors TransferIssueForRequestsController.getConfigOptionsForDevelopers().
     */
    public List<com.divudi.core.data.admin.ConfigOptionInfo> getConfigOptionsForDevelopers() {
        List<com.divudi.core.data.admin.ConfigOptionInfo> list = new ArrayList<>();
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Pharmacy Transfer is by Purchase Rate", "Use purchase rate as transfer rate (default false)", OptionScope.APPLICATION));
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Pharmacy Transfer is by Cost Rate", "Use cost rate as transfer rate (default false)", OptionScope.APPLICATION));
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Pharmacy Transfer is by Retail Rate", "Use retail rate as transfer rate (default true)", OptionScope.APPLICATION));
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Department Code + Institution Code + Year + Yearly Number",
                "Yearly dept+inst number strategy (default false)", OptionScope.APPLICATION));
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Institution Code + Department Code + Year + Yearly Number",
                "Yearly inst+dept number strategy (default false)", OptionScope.APPLICATION));
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Institution Code + Year + Yearly Number",
                "Institution-wide yearly number strategy (default false)", OptionScope.APPLICATION));
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Pharmacy Transfer Issue A4 Paper", "Enable A4 print format for transfer issue (default false)", OptionScope.APPLICATION));
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Pharmacy Transfer Issue Bill Footer CSS", "CSS for the footer area", OptionScope.APPLICATION));
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Pharmacy Transfer Issue Bill Footer Text", "Footer text (HTML supported)", OptionScope.APPLICATION));
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Report Font Size of Item List in Pharmacy Disbursement Reports", "Font size for item list (default 10pt)", OptionScope.APPLICATION));
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Pharmacy Disbursement Reports - Display Serial Number", "Show serial number column (default true)", OptionScope.APPLICATION));
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Pharmacy Disbursement Reports - Display Date of Expiary", "Show date of expiry column (default true)", OptionScope.APPLICATION));
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Pharmacy Disbursement Reports - Display Code", "Show item code column (default true)", OptionScope.APPLICATION));
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Pharmacy Disbursement Reports - Display Purchase Rate", "Show purchase rate column (default false)", OptionScope.APPLICATION));
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Pharmacy Disbursement Reports - Display Purchase Value", "Show purchase value column (default false)", OptionScope.APPLICATION));
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Pharmacy Disbursement Reports - Display Retail Sale Rate", "Show retail rate column (default false)", OptionScope.APPLICATION));
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Pharmacy Disbursement Reports - Display Retail Sale Value", "Show retail value column (default false)", OptionScope.APPLICATION));
        list.add(new com.divudi.core.data.admin.ConfigOptionInfo(
                "Pharmacy Disbursement Reports - Display Cost Value", "Show cost value column (default false)", OptionScope.APPLICATION));
        return list;
    }

    // -----------------------------------------------------------------------
    // Internal helpers
    // -----------------------------------------------------------------------

    private void buildIssueBillHeader() {
        issuedBill.setBillType(BillType.PharmacyTransferIssue);
        issuedBill.setBillTypeAtomic(BillTypeAtomic.PHARMACY_ISSUE);
        issuedBill.setBackwardReferenceBill(requestedBill);
        issuedBill.setReferenceBill(requestedBill);
        issuedBill.setFromInstitution(sessionController.getInstitution());
        issuedBill.setFromDepartment(sessionController.getDepartment());
        issuedBill.setToInstitution(requestedBill.getFromInstitution() != null
                ? requestedBill.getFromInstitution() : requestedBill.getInstitution());
        issuedBill.setToDepartment(requestedBill.getFromDepartment() != null
                ? requestedBill.getFromDepartment() : requestedBill.getDepartment());
        issuedBill.setInstitution(sessionController.getInstitution());
        issuedBill.setDepartment(sessionController.getDepartment());
        issuedBill.setCreater(sessionController.getLoggedUser());
        issuedBill.setCreatedAt(new Date());
        stampDepartmentTypeIfMissing();
    }

    /**
     * Department-type-filtered reports drop bills left NULL (#22056). The request bill
     * normally already carries a departmentType (TransferRequestController stamps it on
     * first item add); this is the fallback for legacy requests that predate that stamp —
     * take the first issued item's type, defaulting to Pharmacy (#22146).
     */
    private void stampDepartmentTypeIfMissing() {
        if (issuedBill.getDepartmentType() != null) {
            return;
        }
        if (requestedBill != null && requestedBill.getDepartmentType() != null) {
            issuedBill.setDepartmentType(requestedBill.getDepartmentType());
            return;
        }
        if (issueItems != null && !issueItems.isEmpty()) {
            String dt = issueItems.get(0).getDepartmentType();
            issuedBill.setDepartmentType(dt != null ? DepartmentType.valueOf(dt) : DepartmentType.Pharmacy);
        }
    }

    private void applyBillNumbers(Bill bill) {
        String deptId;
        if (configOptionApplicationController.getBooleanValueByKey(
                "Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Department Code + Institution Code + Year + Yearly Number", false)) {
            deptId = billNumberBean.departmentBillNumberGeneratorYearlyWithPrefixDeptInsYearCount(
                    sessionController.getDepartment(), BillTypeAtomic.PHARMACY_ISSUE);
        } else if (configOptionApplicationController.getBooleanValueByKey(
                "Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Institution Code + Department Code + Year + Yearly Number", false)) {
            deptId = billNumberBean.departmentBillNumberGeneratorYearlyWithPrefixInsDeptYearCount(
                    sessionController.getDepartment(), BillTypeAtomic.PHARMACY_ISSUE);
        } else if (configOptionApplicationController.getBooleanValueByKey(
                "Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Institution Code + Year + Yearly Number", false)) {
            deptId = billNumberBean.departmentBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(
                    sessionController.getDepartment(), BillTypeAtomic.PHARMACY_ISSUE);
        } else {
            if (sessionController.getApplicationPreference().isDepNumGenFromToDepartment()) {
                deptId = billNumberBean.departmentBillNumberGenerator(
                        sessionController.getDepartment(), bill.getToDepartment(),
                        BillType.PharmacyTransferIssue, BillClassType.BilledBill, BillNumberSuffix.PHTI);
            } else {
                deptId = billNumberBean.institutionBillNumberGenerator(
                        sessionController.getDepartment(), BillType.PharmacyTransferIssue,
                        BillClassType.BilledBill, BillNumberSuffix.PHTI);
            }
        }

        String insId;
        if (configOptionApplicationController.getBooleanValueByKey(
                "Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Institution Code + Year + Yearly Number", false)) {
            insId = deptId; // Same number as deptId: do not consume the yearly counter twice
        } else if (configOptionApplicationController.getBooleanValueByKey(
                "Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Department Code + Institution Code + Year + Yearly Number", false)) {
            insId = deptId;
        } else {
            insId = billNumberBean.institutionBillNumberGenerator(
                    sessionController.getInstitution(), BillType.PharmacyTransferIssue,
                    BillClassType.BilledBill, BillNumberSuffix.PHTI);
        }

        bill.setDeptId(deptId);
        bill.setInsId(insId);
    }

    /**
     * Populates print DTO with session/config data after settlement.
     */
    private void enrichPrintDto(TransferIssuePrintDto dto, Bill bill) {
        if (dto == null) {
            return;
        }

        // From department (issuing dept = logged-in dept)
        Department fromDept = sessionController.getDepartment();
        if (fromDept != null) {
            dto.setFromDepartmentName(safeStr(fromDept.getName()));
            dto.setDepartmentPrintingName(fromDept.getPrintingName() != null
                    ? fromDept.getPrintingName() : safeStr(fromDept.getName()));
            dto.setDepartmentAddress(safeStr(fromDept.getAddress()));
            dto.setDepartmentPhone1(safeStr(fromDept.getTelephone1()));
            dto.setDepartmentPhone2(safeStr(fromDept.getTelephone2()));
            dto.setDepartmentFax(safeStr(fromDept.getFax()));
            dto.setDepartmentEmail(safeStr(fromDept.getEmail()));
        }

        // Institution
        Institution inst = sessionController.getInstitution();
        if (inst != null) {
            dto.setInstitutionName(safeStr(inst.getName()));
            dto.setInstitutionAddress(safeStr(inst.getAddress()));
            dto.setInstitutionFax(safeStr(inst.getFax()));
            dto.setInstitutionEmail(safeStr(inst.getEmail()));
            dto.setInstitutionPhone(safeStr(inst.getPhone()));
        }

        // Issued-by details
        WebUser loggedUser = sessionController.getLoggedUser();
        if (loggedUser != null) {
            dto.setIssuedByName(loggedUser.getWebUserPerson() != null
                    ? safeStr(loggedUser.getWebUserPerson().getName()) : "");
            dto.setIssuedByStaffCode(loggedUser.getStaff() != null
                    ? safeStr(loggedUser.getStaff().getCode()) : "");
        }

        // To-department (receiving dept = request bill's from-department)
        if (requestedBill != null) {
            Department toDept = requestedBill.getFromDepartment() != null
                    ? requestedBill.getFromDepartment() : requestedBill.getDepartment();
            if (toDept != null) {
                dto.setToDepartmentName(safeStr(toDept.getName()));
            }
            dto.setRequestedAt(requestedBill.getCreatedAt());
            dto.setRequestNo(safeStr(requestedBill.getDeptId()));
        }

        // To-staff details
        if (bill.getToStaff() != null && bill.getToStaff().getPerson() != null) {
            dto.setToStaffName(safeStr(bill.getToStaff().getPerson().getNameWithTitle()));
            dto.setToStaffCode(bill.getToStaff().getCode() != null ? bill.getToStaff().getCode() : "");
        }

        // Issue bill details
        dto.setIssueNo(safeStr(bill.getDeptId()));
        dto.setIssuedAt(bill.getCreatedAt());

        // Footer / template config
        dto.setFooterCss(configOptionApplicationController
                .getLongTextValueByKey("Pharmacy Transfer Issue Bill Footer CSS"));
        dto.setFooterText(configOptionApplicationController
                .getLongTextValueByKey("Pharmacy Transfer Issue Bill Footer Text"));
    }

    /** Safe getter for the to-department name: falls back to bill.department if fromDepartment is null. */
    public String getRequestedBillToDepartmentName() {
        if (requestedBill == null) return "";
        com.divudi.core.entity.Department dept = requestedBill.getFromDepartment() != null
                ? requestedBill.getFromDepartment()
                : requestedBill.getDepartment();
        return dept != null ? safeStr(dept.getName()) : "";
    }

    private static String safeStr(String s) {
        return s != null ? s : "";
    }

    // -----------------------------------------------------------------------
    // Getters / Setters
    // -----------------------------------------------------------------------

    public Bill getRequestedBill() {
        if (requestedBill == null) {
            requestedBill = new BilledBill();
        }
        return requestedBill;
    }

    public void setRequestedBill(Bill requestedBill) {
        this.requestedBill = requestedBill;
    }

    public Long getRequestedBillId() {
        return requestedBillId;
    }

    public void setRequestedBillId(Long requestedBillId) {
        this.requestedBillId = requestedBillId;
    }

    public Bill getIssuedBill() {
        if (issuedBill == null) {
            issuedBill = new BilledBill();
        }
        return issuedBill;
    }

    public void setIssuedBill(Bill issuedBill) {
        this.issuedBill = issuedBill;
    }

    public List<TransferIssueItemRowDto> getIssueItems() {
        if (issueItems == null) {
            issueItems = new ArrayList<>();
        }
        return issueItems;
    }

    public void setIssueItems(List<TransferIssueItemRowDto> issueItems) {
        this.issueItems = issueItems;
    }

    public TransferIssuePrintDto getPrintDto() {
        return printDto;
    }

    public void setPrintDto(TransferIssuePrintDto printDto) {
        this.printDto = printDto;
    }

    public boolean isPrintPreview() {
        return printPreview;
    }

    public void setPrintPreview(boolean printPreview) {
        this.printPreview = printPreview;
    }

    public boolean isDraftMode() {
        return draftMode;
    }

    public void setDraftMode(boolean draftMode) {
        this.draftMode = draftMode;
    }

    /**
     * True once a draft fast issue has been finalized and is awaiting approval.
     * At this stage approval must be a pure boolean decision (Approve / Cancel Draft) —
     * quantities, staff and item selection are locked in the UI so the approver cannot
     * silently change what gets issued (#23802).
     */
    public boolean isAwaitingApprovalReadOnly() {
        return draftMode && getIssuedBill().isCompleted();
    }

    public List<Bill> getBlockingPendingDrafts() {
        return blockingPendingDrafts;
    }

    /**
     * Authorization helper method to check Pharmacy Transfer Issue (native
     * SQL / fast issue) privileges and audit denied access
     *
     * @param action The action being attempted (e.g. SAVE_DRAFT_NATIVE_ISSUE, FINALIZE_DRAFT_NATIVE_ISSUE)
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

            LOGGER.log(Level.WARNING, "SECURITY: Unauthorized Pharmacy Transfer Issue (native) access attempt - action={0}, userId={1}, billId={2}, requiredPrivilege={3}",
                    new Object[]{action, userId, billId, requiredPrivilege});

            JsfUtil.addErrorMessage("You don't have permission to " + action.toLowerCase() + " fast transfer issues.");
            return false;
        }

        return true;
    }
}
