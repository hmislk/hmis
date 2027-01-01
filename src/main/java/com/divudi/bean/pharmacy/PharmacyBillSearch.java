/*
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.bean.pharmacy;

import com.divudi.bean.cashTransaction.DrawerController;
import com.divudi.bean.common.BillBeanController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.PriceMatrixController;
import com.divudi.bean.common.SearchController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.bean.inward.InwardBeanController;
import com.divudi.bean.pharmacy.PharmacyReturnwithouttresing;
import com.divudi.bean.pharmacy.PreReturnController;
import com.divudi.bean.pharmacy.SaleReturnController;
import com.divudi.bean.store.StoreBillSearch;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.PaperType;
import com.divudi.core.data.Privileges;
import com.divudi.core.data.PaymentMethod;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.CashTransactionBean;

import com.divudi.ejb.EjbApplication;
import com.divudi.ejb.PharmacyBean;
import com.divudi.ejb.PharmacyCalculation;
import com.divudi.service.pharmacy.GrnReviewService;
import com.divudi.service.StaffService;
import com.divudi.core.entity.Request;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillComponent;
import com.divudi.core.entity.BillEntry;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.inward.RoomCategory;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.PriceMatrix;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.core.facade.BillComponentFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFinanceDetailsFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillFeePaymentFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.ItemBatchFacade;
import com.divudi.core.facade.PharmaceuticalBillItemFacade;
import com.divudi.core.facade.EmailFacade;
import com.divudi.ejb.EmailManagerEjb;
import com.divudi.core.entity.AppEmail;
import com.divudi.core.data.MessageType;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.util.PharmacyItemRefundFlags;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.BillFinanceDetails;
import com.divudi.core.entity.BillItemFinanceDetails;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.StockBill;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.data.dto.PharmacySaleSearchDTO;
import com.divudi.core.data.dto.PharmacyTransferIssueSearchDTO;
import com.divudi.service.BillService;
import com.divudi.service.pharmacy.PharmacyPoCancellationException;
import com.divudi.service.pharmacy.PharmacyPurchaseOrderApprovalCancellationService;
import com.divudi.service.pharmacy.TransferIssueNativeSqlService;
import com.divudi.service.pharmacy.BhtIssueReversalException;
import com.divudi.service.pharmacy.BhtIssueReversalService;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.Serializable;
import java.math.BigDecimal;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;
import org.primefaces.event.RowEditEvent;
import org.primefaces.model.DefaultStreamedContent;
import org.primefaces.model.LazyDataModel;
import org.primefaces.model.StreamedContent;
import org.primefaces.model.file.UploadedFile;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;

/**
 *
 * @author Buddhika
 */
@Named
@SessionScoped
public class PharmacyBillSearch implements Serializable {

    @javax.ejb.EJB
    private com.divudi.service.CreditCompanyClaimService creditCompanyClaimService;

    private static final Logger LOGGER = Logger.getLogger(PharmacyBillSearch.class.getName());

    private static final String DEFAULT_INWARD_PHARMACY_REQUEST_REPRINT_RETURN_PAGE =
            "/ward/ward_pharmacy_bht_issue_request_list_for_issue?faces-redirect=true";

    // <editor-fold defaultstate="collapsed" desc="EJBs">
    @EJB
    private StaffService staffBean;
    @EJB
    BillService billService;
    @EJB
    private GrnReviewService grnReviewService;
    @EJB
    private BillFeeFacade billFeeFacade;
    @EJB
    private BillItemFacade billItemFacede;
    @EJB
    private BillComponentFacade billCommponentFacade;
    @EJB
    private BillFacade billFacade;
    @EJB
    private BillFinanceDetailsFacade billFinanceDetailsFacade;
    @EJB
    private PharmaceuticalBillItemFacade pharmaceuticalBillItemFacade;

    @EJB
    private BillNumberGenerator billNumberBean;
    @EJB
    private PharmacyBean pharmacyBean;
    @EJB
    private EjbApplication ejbApplication;
    @EJB
    private BillFeePaymentFacade billFeePaymentFacade;
    @EJB
    private EmailFacade emailFacade;
    @EJB
    private EmailManagerEjb emailManagerEjb;
    @EJB
    private BhtIssueReversalService bhtIssueReversalService;
    @EJB
    private TransferIssueNativeSqlService transferIssueNativeSqlService;
    @EJB
    private PharmacyPurchaseOrderApprovalCancellationService pharmacyPurchaseOrderApprovalCancellationService;
    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="Controllers">
    @Inject
    SessionController sessionController;
    @Inject
    GrnController grnController;
    @Inject
    private WebUserController webUserController;
    @Inject
    InwardBeanController inwardBean;
    @Inject
    PharmacySaleController pharmacySaleController;
    @Inject
    DrawerController drawerController;
    @Inject
    PharmacyRequestForBhtController pharmacyRequestForBhtController;
    @Inject
    PharmacyCalculation pharmacyCalculation;
    @Inject
    GrnCostingController grnCostingController;
    @Inject
    GrnCostingNativeSqlController grnCostingNativeSqlController;
    @Inject
    SearchController searchController;
    @Inject
    PreReturnController preReturnController;
    @Inject
    SaleReturnController saleReturnController;
    @Inject
    PharmacyReturnwithouttresing pharmacyReturnwithouttresing;
    @Inject
    PharmacyDirectPurchaseController pharmacyDirectPurchaseController;
    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="Class Variables">
    private UploadedFile file;
    private boolean printPreview = false;
    @Deprecated
    private boolean showAllBillFormats = false;
    private double refundAmount;
    private String txtSearch;
    private String comment;
    private String emailRecipient;
    private Bill bill;
    /**
     * The page to navigate to when the Back button on the inward pharmacy
     * request reprint page is pressed. Callers set this via
     * f:setPropertyActionListener before navigating to that page; defaults
     * to the all-requests list if a caller does not set it.
     */
    private String returnPage;
    private PaymentMethod paymentMethod;
    private PaymentScheme paymentScheme;
    private RefundBill billForRefund;
    private Date fromDate;
    private Date toDate;
    private WebUser user;
    private StoreBillSearch storeBillSearch;
    private List<BillItem> refundingItems;
    private List<Bill> bills;
    private List<Bill> filteredBill;
    private List<Bill> selectedBills;
    private List<BillEntry> billEntrys;
    private List<BillItem> billItems;
    private List<BillComponent> billComponents;
    private List<BillFee> billFees;
    private List<BillItem> tempbillItems;
    private List<Bill> searchRetaiBills;
    // Bill id used when navigating directly from DTO tables
    private Long billId;
    private List<PharmacySaleSearchDTO> saleBillDtos;
    private List<com.divudi.core.data.dto.PharmacySaleBillItemSearchDTO> saleBillItemDtos;
    private List<com.divudi.core.data.dto.PharmacyTransferRequestListDTO> transferRequestSearchDtos;
    private List<PharmacyTransferIssueSearchDTO> transferIssueSearchDtos;
    private List<com.divudi.core.data.dto.PharmacyTransferReceivedListDTO> transferReceiveSearchDtos;
    private List<com.divudi.core.data.dto.PharmacyPreBillSearchDTO> preBillSearchDtos;
    private List<com.divudi.core.data.dto.PharmacyWholeSaleSearchDTO> wholeSaleSearchDtos;
    private List<com.divudi.core.data.dto.PharmacyPurchaseOrderDTO> poRequestSearchDtos;
    private List<com.divudi.core.data.dto.PharmacyPurchaseOrderDTO> poApproveSearchDtos;
    private List<com.divudi.core.data.dto.PharmacyGrnSearchDTO> grnSearchDtos;
    private List<com.divudi.core.data.dto.PharmacyDirectPurchaseSearchDTO> purchaseSearchDtos;
    private List<com.divudi.core.data.dto.PharmacyGrnReturnSearchDTO> grnReturnSearchDtos;
    private List<com.divudi.core.data.dto.PharmacyReturnWithoutTraisingSearchDTO> returnWithoutTraisingSearchDtos;
    private List<com.divudi.core.data.dto.PharmacyIssueSearchDTO> issueSearchDtos;
    private List<com.divudi.core.data.dto.PharmacyAdjustmentSearchDTO> adjustmentSearchDtos;
    private List<com.divudi.core.data.dto.PharmacyGrnPaymentSearchDTO> grnPaymentSearchDtos;
    private List<com.divudi.core.data.dto.PharmacyPurchaseReturnSearchDTO> purchaseReturnSearchDtos;

    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="Constructors">
    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="Navigation Methods">
    public String navigateToCancelPharmacyDirectIssueToInpatients() {
        if (!webUserController.hasPrivilege(Privileges.PharmacySaleCancel.toString())) {
            JsfUtil.addErrorMessage("You do not have the privilege to cancel a pharmacy BHT issue");
            return null;
        }
        if (com.divudi.core.util.CancellationBillCheck.refuse(bill)) {
            return null;
        }
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        if (bill.getCheckeAt() != null) {
            JsfUtil.addErrorMessage("This bill is already checked. A checked bill cannot be cancelled.");
            return null;
        }
        resetCancelPageState();
        return "/inward/pharmacy_cancel_bill_retail_bht?faces-redirect=true";
    }

    public String navigateToReversePharmacyDirectIssueToInpatients() {
        if (!webUserController.hasPrivilege(Privileges.ReversePharmacyBhtIssue.toString())) {
            JsfUtil.addErrorMessage("You do not have the privilege to reverse a pharmacy BHT issue");
            return null;
        }
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        if (!BhtIssueReversalService.isReversibleDirectIssue(bill)) {
            JsfUtil.addErrorMessage(BhtIssueReversalService.REQUEST_ISSUE_MESSAGE);
            return null;
        }
        if (BhtIssueReversalService.isReversal(bill)) {
            JsfUtil.addErrorMessage(BhtIssueReversalService.REVERSAL_OF_REVERSAL_MESSAGE);
            return null;
        }
        printPreview = false;
        return "/dataAdmin/pharmacy_bill_reverse_bht?faces-redirect=true";
    }

    public String navigateToReversePharmacyDirectIssueToInpatientsById(Long billId) {
        if (!webUserController.hasPrivilege(Privileges.ReversePharmacyBhtIssue.toString())) {
            JsfUtil.addErrorMessage("You do not have the privilege to reverse a pharmacy BHT issue");
            return null;
        }
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill ID Provided");
            return null;
        }

        Bill selectedBill = billService.fetchBillById(billId);
        if (selectedBill == null) {
            JsfUtil.addErrorMessage("Bill Not Found");
            return null;
        }

        if (selectedBill.getBillType() != BillType.PharmacyBhtPre) {
            JsfUtil.addErrorMessage("Invalid Bill Type for Reversal");
            return null;
        }

        if (!BhtIssueReversalService.isReversibleDirectIssue(selectedBill)) {
            JsfUtil.addErrorMessage(BhtIssueReversalService.REQUEST_ISSUE_MESSAGE);
            return null;
        }
        if (BhtIssueReversalService.isReversal(selectedBill)) {
            JsfUtil.addErrorMessage(BhtIssueReversalService.REVERSAL_OF_REVERSAL_MESSAGE);
            return null;
        }

        bill = selectedBill;
        printPreview = false;
        return "/dataAdmin/pharmacy_bill_reverse_bht?faces-redirect=true";
    }

    public String navigateToReprintPharmacyPurchaseOrder() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No purchase order is selected to view");
            return null;
        }
        return "/pharmacy/pharmacy_reprint_po?faces-redirect=true";
    }

    public String navigateToReprintPharmacyPurchaseOrderFromDto() {
        if (billId == null) {
            JsfUtil.addErrorMessage("No purchase order is selected to view");
            return null;
        }
        bill = billService.reloadBill(billId);
        if (bill == null) {
            JsfUtil.addErrorMessage("Purchase order not found");
            return null;
        }
        return "/pharmacy/pharmacy_reprint_po?faces-redirect=true";
    }

    public String navigateToReprintPharmacyOrderRequestById() {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        Bill tb = billBean.fetchBillWithItemsAndFees(billId);
        if (tb == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        bill = tb;
        return "/pharmacy/pharmacy_reprint_order_request?faces-redirect=true";
    }

    public String navigateToImportBillsFromJson() {
        return "/pharmacy/admin/import_bill?faces-redirect=true";
    }

    public String navigateToViewPharmacyDirectIssueForInpatientBill() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Found");
            return null;
        }
        // Reload the bill with its billItems, bypassing the JPA L2 cache. When
        // reached from the BHT Issue Return page, `bill` is a detached entity
        // whose billItems were never fetched, so the reprint page's Item/QTY
        // table renders empty (issue #22035) — a cache-aware reload alone isn't
        // enough for a bill just settled via a native-SQL settle path
        // (InpatientDirectIssueNativeSqlService): the shared cache can keep
        // returning an already-built Bill instance (0 items, 0 totals) from
        // before the native INSERTs/UPDATEs existed, even after the settle
        // path evicts the cache (issue #24030).
        Bill reloaded = billBean.fetchBillWithItemsAndFeesBypassingCache(bill.getId());
        if (reloaded != null) {
            bill = reloaded;
        }
        return "/inward/pharmacy_reprint_bill_sale_bht?faces-redirect=true";
    }

    public String navigateToCancelPharmacyRetailSale() {
        if (com.divudi.core.util.CancellationBillCheck.refuse(bill)) {
            return null;
        }
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        resetCancelPageState();
        paymentMethod = bill.getPaymentMethod();
        return "/pharmacy/pharmacy_cancel_bill_retail?faces-redirect=true";
    }

    public String navigatePharmacyReprintPo() {
        return "/pharmacy/pharmacy_reprint_po?faces-redirect=true";
    }

    private boolean isManageCostingEnabled() {
        return configOptionApplicationController.getBooleanValueByKey("Manage Costing", true);
    }

    public String navigateToPharmacyGrnReprint() {
        if (isManageCostingEnabled()) {
            return "/pharmacy/pharmacy_reprint_grn_with_costing?faces-redirect=true";
        }
        return "/pharmacy/pharmacy_reprint_grn?faces-redirect=true";
    }

    public String navigateToPharmacyGrnReprintById() {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        Bill tb = billBean.fetchBillWithItemsAndFees(billId);
        if (tb == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        bill = tb;
        if (isManageCostingEnabled()) {
            return "/pharmacy/pharmacy_reprint_grn_with_costing?faces-redirect=true";
        }
        return "/pharmacy/pharmacy_reprint_grn?faces-redirect=true";
    }

    public String navigateToPharmacyPurchaseReprintById() {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        Bill tb = billBean.fetchBillWithItemsAndFees(billId);
        if (tb == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        bill = tb;
        if (tb.getBillType() == com.divudi.core.data.BillType.PurchaseReturn) {
            return "/pharmacy/pharmacy_reprint_purchase_return?faces-redirect=true";
        }
        return "/pharmacy/pharmacy_reprint_purchase?faces-redirect=true";
    }

    /**
     * Id-based counterpart of the "Return Note No" column link on
     * purchase_return.xhtml (issue #20523). Fetches the PurchaseReturn bill
     * fresh by id and navigates to its reprint page, replacing the old
     * {@code f:setPropertyActionListener value="#{bill}"} entity binding now
     * that the search table is driven by PharmacyPurchaseReturnSearchDTO
     * rows.
     *
     * @param billId id of the PurchaseReturn bill (the return note itself)
     * @return the navigation outcome, or {@code null} if the bill could not be found
     */
    public String navigateToDirectPurchaseReturnById(Long billId) {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        Bill tb = billBean.fetchBillWithItemsAndFees(billId);
        if (tb == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        bill = tb;
        return "/pharmacy/pharmacy_reprint_direct_purchase_return?faces-redirect=true";
    }

    /**
     * Id-based counterpart of the "Purchase No" column link on
     * purchase_return.xhtml (issue #20523). Fetches the original purchase
     * bill fresh by id and navigates to its reprint page, replacing the old
     * {@code f:setPropertyActionListener value="#{bill.referenceBill}"}
     * entity binding now that the search table is driven by
     * PharmacyPurchaseReturnSearchDTO rows (which only carry the
     * referenced bill's id/deptId, not the entity).
     *
     * @param billId id of the original purchase bill (the PurchaseReturn's referenceBill)
     * @return the navigation outcome, or {@code null} if the bill could not be found
     */
    public String navigateToPurchaseById(Long billId) {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        Bill tb = billBean.fetchBillWithItemsAndFees(billId);
        if (tb == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        bill = tb;
        printPreview = false;
        return "/pharmacy/pharmacy_reprint_purchase?faces-redirect=true";
    }

    /**
     * Id-based counterpart of the "Actions" column button on
     * pharmacy_transfer_recieve.xhtml (issue #20523). Fetches the
     * PharmacyTransferReceive bill fresh by id and navigates to its reprint
     * page, replacing the old {@code f:setPropertyActionListener value="#{bill}"}
     * entity binding now that the search table is driven by
     * PharmacyTransferReceivedListDTO rows.
     *
     * @param billId id of the PharmacyTransferReceive bill
     * @return the navigation outcome, or {@code null} if the bill could not be found
     */
    public String navigateToTransferReceiveReprintById(Long billId) {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        Bill tb = billBean.fetchBillWithItemsAndFees(billId);
        if (tb == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        bill = tb;
        return "/pharmacy/pharmacy_reprint_transfer_receive?faces-redirect=true";
    }

    public String navigateToPharmacyGrnReturnReprintById() {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        Bill tb = billBean.fetchBillWithItemsAndFees(billId);
        if (tb == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        bill = tb;
        return "/pharmacy/pharmacy_reprint_grn_return?faces-redirect=true";
    }

    public String navigateToPharmacyReturnWithoutTraisingById() {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        Bill tb = billBean.fetchBillWithItemsAndFees(billId);
        if (tb == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        bill = tb;
        if (pharmacyReturnwithouttresing != null) {
            pharmacyReturnwithouttresing.setPrintBill(tb);
            pharmacyReturnwithouttresing.setBillPreview(true);
        }
        return "/pharmacy/pharmacy_return_withouttresing?faces-redirect=true";
    }

    /**
     * @deprecated Use {@link #navigateToViewPharmacyTransferRequestById()}
     * which works with DTO driven tables by accepting only the bill id.
     */
    @Deprecated
    public String navigateToViewPharmacyTransferReqest() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        return "/pharmacy/pharmacy_reprint_transfer_request?faces-redirect=true";
    }

    /**
     * Navigation helper when only the bill id is available (e.g. from DTO
     * tables).
     */
    public String navigateToViewPharmacyTransferRequestById() {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        return viewRequestByBillId(billId);
    }

    /**
     * View Request on the Approved Requests list. That list holds the original request
     * (PRE) bills, which keep the lines the approver removed, so open the approved bill
     * of the pair. A request with no approved bill opens as itself (#27356).
     */
    public String navigateToViewApprovedTransferRequestByBillId(Long originalBillId) {
        if (originalBillId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        Bill original = billFacade.findWithoutCache(originalBillId);
        if (original == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        Bill approved = findPairedTransferRequestBill(original);
        if (approved != null && approved.getId() != null) {
            approved = billFacade.findWithoutCache(approved.getId());
        }
        // An approval interrupted between its saves leaves the approved bill without
        // the link back, and a cancellation from it would miss the original.
        if (approved == null || approved.getId() == null || approved.isRetired()
                || approved.getReferenceBill() == null
                || !originalBillId.equals(approved.getReferenceBill().getId())) {
            return viewRequestByBillId(originalBillId);
        }
        return viewRequestByBillId(approved.getId());
    }

    public String viewRequestByBillId(Long billId) {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        bill = transferIssueNativeSqlService.loadRequestBillForView(billId);
        if (bill == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        return "/pharmacy/pharmacy_reprint_transfer_request?faces-redirect=true";
    }

    public String navigatePharmacyReprintRetailBill() {
        if (bill == null && billId != null) {
            bill = billService.reloadBill(billId);
        }
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        bill = billService.reloadBill(bill);
        resetCancelPageState();
        return "/pharmacy/pharmacy_reprint_bill_sale?faces-redirect=true";
    }
    
    /**
     * Opens one sale bill from a search row. It reads the bill once, fresh from the database,
     * because native SQL can change a bill behind the shared cache. It does not go through
     * {@link #setBillId(Long)}, which loads the bill as well.
     */
    public String navigatePharmacyReprintRetailBillById(Long id) {
        billId = id;
        bill = id == null ? null : billFacade.findWithoutCache(id);
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        resetCancelPageState();
        return "/pharmacy/pharmacy_reprint_bill_sale?faces-redirect=true";
    }

    public String navigatePharmacyReturnRetailBill() {
        searchController.createReturnSaleBills();
        
        return "/pharmacy/pharmacy_search_return_bill_pre.xhtml?faces-redirect=true";
    }

    public String navigateToViewPharmacyRetailCancellationBill() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        if (bill.getBillTypeAtomic() == null) {
            JsfUtil.addErrorMessage("No Bill Type");
            return null;
        }
        if (bill.getBillTypeAtomic() != BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED) {
            JsfUtil.addErrorMessage("Wrong Bill Type");
            return null;
        }

        return "/pharmacy/pharmacy_reprint_retail_cancelltion_bill?faces-redirect=true";
    }

    public String navigateToViewPharmacyRetailCancellationPreBill() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        if (bill.getBillTypeAtomic() == null) {
            JsfUtil.addErrorMessage("No Bill Type");
            return null;
        }
        if (bill.getBillTypeAtomic() != BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED_PRE) {
            JsfUtil.addErrorMessage("Wrong Bill Type");
            return null;
        }
        return "/pharmacy/pharmacy_reprint_retail_cancelltion_bill?faces-redirect=true";
    }

    public String navigateToReprintPharmacyTransferIssue() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        return "/pharmacy/pharmacy_reprint_transfer_isssue?faces-redirect=true";
    }

    /**
     * Used by DTO reports where only the bill id is available.
     */
    public String navigateToReprintPharmacyTransferIssueById() {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        Bill tb = billBean.fetchBillWithItemsAndFees(billId);
        if (tb == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        bill = tb;
        return "/pharmacy/pharmacy_reprint_transfer_isssue?faces-redirect=true";
    }

    public String navigateToReprintInpatientIssueForRequestsById() {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        Bill tb = billService.reloadBill(billId);
        if (tb == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        bill = tb;
        return "/pharmacy/pharmacy_reprint_transfer_issue_for_inpatient_requests?faces-redirect=true";
    }

    /**
     * Used by DTO reports where only the bill id is available.
     */
    public String navigateToReprintPharmacyTransferReceiveById() {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        Bill tb = billBean.fetchBillWithItemsAndFees(billId);
        if (tb == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        bill = tb;
        return "/pharmacy/pharmacy_reprint_transfer_receive?faces-redirect=true";
    }

    public String navigateToReprintPharmacyWholeSaleById() {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        Bill tb = billBean.fetchBillWithItemsAndFees(billId);
        if (tb == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        bill = tb;
        return "/pharmacy/pharmacy_reprint_bill?faces-redirect=true";
    }

    /**
     * Used by DTO reports where the bill id is passed as a parameter. This
     * avoids potential ViewExpiredException issues with
     * f:setPropertyActionListener.
     */
    public String navigateToReprintPharmacyTransferIssueByIdWithParam(Long paramBillId) {
        if (paramBillId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        Bill tb = billBean.fetchBillWithItemsAndFees(paramBillId);
        if (tb == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        bill = tb;
        return "/pharmacy/pharmacy_reprint_transfer_isssue?faces-redirect=true";
    }

    public String navigateToReprintPharmacyTransferReceive() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        return "/pharmacy/pharmacy_reprint_transfer_receive?faces-redirect=true";
    }

    public String navigateToReprintPharmacyTransferRequest() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        return "/pharmacy/pharmacy_reprint_transfer_request?faces-redirect=true";
    }

    /**
     * Used by DTO-based tables where only bill ID is available
     * Loads bill and navigates to return cash bill reprint page
     */
    public String navigateToBillByIdForReprint(Long paramBillId) {
        if (paramBillId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        Bill tb = billService.reloadBill(paramBillId);
        if (tb == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        bill = tb;
        return "/pharmacy/pharmacy_reprint_bill_return_cash?faces-redirect=true";
    }

    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="Functions">
    public StreamedContent exportAsJson() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No bill is selected");
            return null;
        }

        String json = billService.convertBillToJson(bill);
        InputStream stream = new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));

        return DefaultStreamedContent.builder()
                .name("bill_" + bill.getDeptId() + ".json")
                .contentType("application/json")
                .stream(() -> stream)
                .build();
    }

    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="Getters and Setters">
    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="Inner Classes">
    // </editor-fold>
    //////////////////
    ///////////////////
    /**
     * Navigates back from the inward pharmacy request reprint page to
     * wherever the user came from (all-requests list, search results, or a
     * single patient's request list), rather than always returning to the
     * all-requests list (#22106 follow-up).
     */
    public String navigateBackFromInwardPharmacyRequestReprint() {
        String dest = returnPage != null ? returnPage : DEFAULT_INWARD_PHARMACY_REQUEST_REPRINT_RETURN_PAGE;
        returnPage = null;
        return dest;
    }

    public String editInwardPharmacyRequestBill() {
        if (bill == null) {
            JsfUtil.addErrorMessage("Not Bill Found !");
            return "";
        }
        pharmacyRequestForBhtController.setBillPreview(false);
        pharmacyRequestForBhtController.setPatientEncounter(bill.getPatientEncounter());
        // `department` on PharmacyRequestForBhtController means the target pharmacy
        // (toDepartment), not the ward (fromDepartment) — see loadDraftForEditing().
        pharmacyRequestForBhtController.setDepartment(bill.getToDepartment());
        pharmacyRequestForBhtController.setPreBill((PreBill) bill);
        billFacade.edit(bill);
        return "/ward/ward_pharmacy_bht_issue_request_edit?faces-redirect=true";
    }

    public synchronized String cancelInwardPharmacyRequestBill() {
        if (bill == null) {
            JsfUtil.addErrorMessage("Not Bill Found !");
            return "";
        }
        if (!isAuthorized("CANCEL", "InwardPharmacyIssueRequestCancel")) {
            return "";
        }
        // Re-read by id: a stale tab or a double click on Yes must not cancel a bill twice (#22255).
        Bill freshBill = bill.getId() != null ? billFacade.findWithoutCache(bill.getId()) : null;
        if (freshBill == null) {
            JsfUtil.addErrorMessage("Not Bill Found !");
            return "";
        }
        if (freshBill.isCancelled() || freshBill.getCancelledBill() != null) {
            JsfUtil.addErrorMessage("This request has already been cancelled.");
            return "";
        }
        if (freshBill.isRefunded()) {
            JsfUtil.addErrorMessage("This request has been refunded and cannot be cancelled.");
            return "";
        }
        bill = freshBill;
        // A blank inputText submits "" (not null), so a null check alone let the
        // request be cancelled without a comment (#24517).
        if (comment == null || comment.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Provide Comment To Cancel !");
            return "";
        }
        if (hasNonCancelledIssuingAgainstRequest(bill)) {
            JsfUtil.addErrorMessage("This request has already been issued from pharmacy and can no longer be cancelled.");
            return "";
        }
        CancelledBill cb = pharmacyCreateCancelBill();
        cb.setBillItems(getBill().getBillItems());
        bill.setCancelled(true);
        bill.setCancelledBill(cb);
        billFacade.edit(bill);
        // Invalidate the cached print DTO so a subsequent "View Request" for this
        // same bill id (this bean is session-scoped) re-reads the now-cancelled
        // status instead of serving the stale pre-cancellation snapshot.
        bhtIssueRequestPrintDtoBillId = null;
        // Session-scoped: clear so this comment is not reused for the next cancellation.
        comment = null;
        return navigateBackFromInwardPharmacyRequestReprint();
    }

    public String markInwardPharmacyRequestComplete() {
        if (bill == null) {
            JsfUtil.addErrorMessage("Not Bill Found !");
            return "";
        }
        if (!webUserController.hasPrivilege(Privileges.PharmacyBhtRequestForceComplete.toString())) {
            JsfUtil.addErrorMessage("You do not have privilege to force-complete this request.");
            return "";
        }
        if (bill.isCompleted()) {
            JsfUtil.addErrorMessage("This request is already marked as Completed.");
            return "";
        }
        if (bill.isCancelled()) {
            JsfUtil.addErrorMessage("Cannot complete a cancelled request.");
            return "";
        }
        bill.setCompleted(true);
        bill.setCompletedAt(new Date());
        bill.setCompletedBy(sessionController.getLoggedUser());
        billFacade.edit(bill);
        // Invalidate the cached print DTO so a subsequent "View Request" for this
        // same bill id (this bean is session-scoped) re-reads the now-completed
        // status instead of serving the stale pre-completion snapshot.
        bhtIssueRequestPrintDtoBillId = null;
        JsfUtil.addSuccessMessage("Request marked as Completed.");
        return "";
    }

    /**
     * Checks whether any non-cancelled, non-refunded {@code PharmacyBhtPre} bill
     * still references this BHT issue request - i.e. issuing has started and is
     * still in effect (#21516).
     */
    private boolean hasNonCancelledIssuingAgainstRequest(Bill requestBill) {
        String jpql = "SELECT COUNT(b) FROM Bill b WHERE b.retired = false "
                + "AND b.billType = :btp "
                + "AND b.referenceBill = :ref "
                + "AND b.cancelled = false "
                + "AND b.refunded = false";
        Map<String, Object> params = new HashMap<>();
        params.put("btp", BillType.PharmacyBhtPre);
        params.put("ref", requestBill);
        Long count = getBillFacade().findLongByJpql(jpql, params);
        return count != null && count > 0;
    }

    public String navigateToDirectPurchaseBillFromId(Long id) {
        if (id == null) {
            return "";
        }

        Bill bill = billService.reloadBill(id);

        if (bill == null) {
            return "";
        }

        this.bill = bill;
        printPreview = false;

        if (bill.getBillType() == BillType.PurchaseReturn) {
            return "/pharmacy/pharmacy_reprint_purchase_return?faces-redirect=true";
        } else {
            return "/pharmacy/pharmacy_reprint_purchase?faces-redirect=true";
        }

    }

    /**
     * A Transfer Request may only be cancelled while it is still un-cancelled and no
     * active Transfer Issue has been created against it yet.
     *
     * The bill actually being viewed here can be either the PRE-bill (the page
     * pharmacy_transfer_request_list_approved.xhtml links to
     * PHARMACY_TRANSFER_REQUEST_PRE bills) or the approved PHARMACY_TRANSFER_REQUEST
     * bill itself. Transfer Issues set backwardReferenceBill on the *approved* bill
     * created at Approve time, not on the pre-bill, so when viewing a pre-bill this
     * follows its own forwardReferenceBill one hop first (issue #23112).
     *
     * Deliberately does NOT delegate to Bill.checkActiveForwardReference() (used by the
     * sibling PharmacyTransferIssue guard a few hundred lines below): that generic
     * helper treats any non-cancelled forward-referencing bill as active, but
     * PharmacyBillSearch.pharmacyTransferIssueCancel() - a live, config-gated
     * cancellation path (pharmacy_cancel_transfer_issue.xhtml /
     * store_cancel_transfer_issue.xhtml) - creates its PHARMACY_ISSUE_CANCELLED
     * cancellation-record bill with cb.setBackwardReferenceBill(getBill().getBackwardReferenceBill())
     * (i.e. pointing at the *request*, same as the original Issue) and never marks that
     * record itself cancelled. checkActiveForwardReference() would see that record as an
     * eternally-active forward reference and permanently block the request from ever
     * becoming cancellable again, even after its only real Issue was properly cancelled.
     * Restricting to billTypeAtomic == PHARMACY_ISSUE avoids counting that record.
     *
     * Used both to render the "Cancel Request" button disabled and, here, to actually
     * block the action server-side - the disabled attribute alone is not a real guard.
     */
    /**
     * Resolves the counterpart bill of an approved pharmacy transfer request pair:
     * for {@code PHARMACY_TRANSFER_REQUEST_PRE} returns its approved
     * {@code PHARMACY_TRANSFER_REQUEST} copy; for {@code PHARMACY_TRANSFER_REQUEST}
     * returns the original {@code PHARMACY_TRANSFER_REQUEST_PRE} copy (#26726).
     */
    static Bill findPairedTransferRequestBill(Bill bill) {
        if (bill == null) {
            return null;
        }
        Bill candidate = null;
        if (bill.getBillTypeAtomic() == BillTypeAtomic.PHARMACY_TRANSFER_REQUEST_PRE) {
            candidate = bill.getForwardReferenceBill() != null
                    ? bill.getForwardReferenceBill() : bill.getReferenceBill();
            if (candidate != null && candidate.getBillTypeAtomic() != null
                    && candidate.getBillTypeAtomic() != BillTypeAtomic.PHARMACY_TRANSFER_REQUEST) {
                candidate = null;
            }
        } else if (bill.getBillTypeAtomic() == BillTypeAtomic.PHARMACY_TRANSFER_REQUEST) {
            candidate = bill.getReferenceBill();
            if (candidate != null && candidate.getBillTypeAtomic() != null
                    && candidate.getBillTypeAtomic() != BillTypeAtomic.PHARMACY_TRANSFER_REQUEST_PRE) {
                candidate = null;
            }
        } else if (bill.getForwardReferenceBill() != null) {
            Bill fwd = bill.getForwardReferenceBill();
            if (!(fwd instanceof CancelledBill)) {
                candidate = fwd;
            }
        }
        if (candidate == null || candidate == bill) {
            return null;
        }
        if (bill.getId() != null && bill.getId().equals(candidate.getId())) {
            return null;
        }
        return candidate;
    }

    /**
     * True when the transfer request or its paired pre/approved copy is cancelled or retired (#26726).
     */
    static boolean isTransferRequestCancelled(Bill bill) {
        if (bill == null || bill.isCancelled() || bill.isRetired()) {
            return true;
        }
        Bill paired = findPairedTransferRequestBill(bill);
        return paired != null && (paired.isCancelled() || paired.isRetired());
    }

    /**
     * Cache-bypassed cancellation check shared by issue controllers (#26726). Reads fresh database
     * state for both the passed request bill and its paired copy before opening or completing an issue.
     */
    static boolean isTransferRequestCancelledFresh(BillFacade facade, Bill bill) {
        if (bill == null) {
            return true;
        }
        if (facade == null || bill.getId() == null) {
            return isTransferRequestCancelled(bill);
        }
        Bill fresh = facade.findWithoutCache(bill.getId());
        if (fresh == null || fresh.isCancelled() || fresh.isRetired()) {
            return true;
        }
        Bill paired = findPairedTransferRequestBill(fresh);
        if (paired == null) {
            return false;
        }
        if (paired.getId() != null) {
            Bill freshPaired = facade.findWithoutCache(paired.getId());
            return freshPaired == null || freshPaired.isCancelled() || freshPaired.isRetired();
        }
        return paired.isCancelled() || paired.isRetired();
    }

    public boolean isTransferRequestCancellable() {
        if (bill == null || isTransferRequestCancelled(bill)) {
            return false;
        }
        Bill paired = findPairedTransferRequestBill(bill);
        Bill approvedBill = (bill.getBillTypeAtomic() == BillTypeAtomic.PHARMACY_TRANSFER_REQUEST_PRE && paired != null)
                ? paired
                : (bill.getForwardReferenceBill() != null ? bill.getForwardReferenceBill() : bill);
        for (Bill downstream : approvedBill.getForwardReferenceBills()) {
            if (downstream != null
                    && downstream.getBillTypeAtomic() == BillTypeAtomic.PHARMACY_ISSUE
                    && downstream.getCreater() != null
                    && !downstream.isCancelled()
                    && !downstream.isRetired()) {
                return false;
            }
        }
        return true;
    }

    public String cancelPharmacyTransferRequestBill() {
        // The Cancel Request button is hidden without this privilege, but a hidden
        // button is not a guard: check it again here (issue #26574).
        if (!isAuthorized("CANCEL_TRANSFER_REQUEST", "PharmacyTransferRequestCancel")) {
            return "";
        }
        if (com.divudi.core.util.CancellationBillCheck.refuse(bill)) {
            return "";
        }
        if (comment == null || comment.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please Provide a comment to cancel the bill");
            return "";
        }
        if (bill == null) {
            JsfUtil.addErrorMessage("Not Bill Found !");
            return "";
        }
        // Re-read the request's CURRENT status immediately before cancelling. This is a
        // @SessionScoped bean, so `bill` was loaded when the page was opened and
        // isTransferRequestCancellable() would otherwise decide from that stale copy -
        // a request cancelled since (another tab, a colleague, or simply leaving this
        // page open) would still look cancellable and would get a second cancellation
        // bill, orphaning the first. findWithoutCache, not find: find() can be served
        // from the EclipseLink L2 cache and report the status as it was.
        Bill freshBill = billFacade.findWithoutCache(bill.getId());
        if (freshBill == null) {
            JsfUtil.addErrorMessage("This transfer request is no longer available");
            return "";
        }
        bill = freshBill;
        Bill paired = findPairedTransferRequestBill(bill);
        if (paired != null && paired.getId() != null) {
            Bill freshPaired = billFacade.findWithoutCache(paired.getId());
            if (freshPaired != null) {
                paired = freshPaired;
            }
        }
        if (bill.isCancelled() || (paired != null && paired.isCancelled())) {
            JsfUtil.addErrorMessage("This transfer request has already been cancelled.");
            return "";
        }
        if (!isTransferRequestCancellable()) {
            JsfUtil.addErrorMessage("This transfer request cannot be cancelled - it has already been issued.");
            return "";
        }
        // Cancelling from the approved bill: build the cancellation from the original
        // and save the original first, so that an interruption still shows the
        // cancellation in the requesting department's list (#27356). The page keeps
        // its own bill, also when a save fails.
        Bill billToCancel = bill;
        if (bill.getBillTypeAtomic() == BillTypeAtomic.PHARMACY_TRANSFER_REQUEST
                && paired != null
                && paired.getBillTypeAtomic() == BillTypeAtomic.PHARMACY_TRANSFER_REQUEST_PRE) {
            billToCancel = paired;
            paired = bill;
        }
        CancelledBill cb = pharmacyCreateCancelBill(billToCancel);
        cb.setBillTypeAtomic(BillTypeAtomic.PHARMACY_TRANSFER_REQUEST_CANCELLED);
        // pharmacyCreateCancelBill() builds the record with Bill.copy(), which does
        // not carry deptId/insId, and nothing here generated one - so every
        // cancellation bill for a transfer request used to be saved with a null bill
        // number (issue #23809).
        //
        // Seed a suffix first if none is configured, same as pharmacyPoRequestCancel()
        // does for PHARMACY_ORDER_CANCELLED: departmentBillNumberGeneratorYearly()
        // falls back to an empty suffix, which yields a doubled delimiter and a number
        // indistinguishable from other bill types on the same institution-wide counter.
        String billSuffix = configOptionApplicationController.getLongTextValueByKey(
                "Bill Number Suffix for " + BillTypeAtomic.PHARMACY_TRANSFER_REQUEST_CANCELLED, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            configOptionApplicationController.setLongTextValueByKey(
                    "Bill Number Suffix for " + BillTypeAtomic.PHARMACY_TRANSFER_REQUEST_CANCELLED, "C-TRQ");
        }
        String cancellationBillNumber = getBillNumberBean().departmentBillNumberGeneratorYearly(
                getSessionController().getDepartment(), BillTypeAtomic.PHARMACY_TRANSFER_REQUEST_CANCELLED);
        cb.setDeptId(cancellationBillNumber);
        cb.setInsId(cancellationBillNumber);
        // Deliberately does NOT carry over the original bill's BillItems.
        // Bill.billItems is @OneToMany(mappedBy = "bill", cascade = ALL,
        // orphanRemoval = true): the owning side is BillItem.bill, which still
        // points at the original bill, so assigning that same list here persisted
        // nothing. Once the cancellation bill is persisted explicitly (below), the
        // assignment stops being merely useless and becomes harmful - persist()
        // would cascade onto BillItems that already exist in the database, and
        // both bills would share one list under orphanRemoval.
        //
        // Persist explicitly: Bill.cancelledBill is a plain @ManyToOne with no
        // cascade, so relying on edit(bill) to save a transient CancelledBill is
        // provider-dependent - every other pharmacyCreateCancelBill() caller in
        // this class calls create() first.
        billFacade.create(cb);
        billToCancel.setCancelled(true);
        billToCancel.setCancelledBill(cb);
        billFacade.edit(billToCancel);
        // Mark the paired approved/pre bill cancelled too so the issuing department sees
        // Cancelled and cannot issue against it (#26726).
        if (paired != null && !paired.isCancelled()) {
            paired.setCancelled(true);
            paired.setCancelledBill(cb);
            billFacade.edit(paired);
        }
        // Session-scoped: clear so this comment is not reused for the next cancellation.
        comment = null;
        JsfUtil.addSuccessMessage("Transfer Request Cancelled Successfully");
        // Keep the message across the redirect below; without this it is discarded.
        javax.faces.context.FacesContext facesContext = javax.faces.context.FacesContext.getCurrentInstance();
        if (facesContext != null) {
            facesContext.getExternalContext().getFlash().setKeepMessages(true);
        }
        return "/pharmacy/pharmacy_transfer_request_list?faces-redirect=true";
    }

    public String navigateToCancelBhtRequest() {
        if (!webUserController.hasPrivilege(com.divudi.core.data.Privileges.PharmacySaleCancel.toString())) {
            JsfUtil.addErrorMessage("You do not have the privilege to cancel a pharmacy BHT issue");
            return "";
        }
        if (com.divudi.core.util.CancellationBillCheck.refuse(bill)) {
            return "";
        }
        if (bill == null) {
            JsfUtil.addErrorMessage("Nothing to cancel");
            return "";
        }
        resetCancelPageState();
        return "/inward/bht_bill_cancel?faces-redirect=true";
    }

    public void markAsChecked() {
        if (bill == null) {
            return;
        }

        if (bill.getPatientEncounter() == null) {
            return;
        }

        if (bill.getPatientEncounter().isPaymentFinalized()) {
            return;
        }

        bill.setCheckeAt(new Date());
        bill.setCheckedBy(getSessionController().getLoggedUser());

        getBillFacade().edit(bill);

        JsfUtil.addSuccessMessage("Mark as Checked");

    }

    public void markAsUnChecked() {
        if (bill == null) {
            return;
        }

        if (bill.getPatientEncounter() == null) {
            return;
        }

        if (bill.getPatientEncounter().isPaymentFinalized()) {
            return;
        }

        bill.setCheckeAt(null);
        bill.setCheckedBy(null);

        getBillFacade().edit(bill);

        JsfUtil.addSuccessMessage("Mark As Un Check");

    }

    // <editor-fold defaultstate="collapsed" desc="Reprint BHT Issue - Print Format Settings (Issue #21880)">
    public boolean isReprintBhtIssuePosPaper() {
        return PaperType.PosPaper == getSessionController().getDepartmentPreference().getPharmacyBillPaperType();
    }

    public void setReprintBhtIssuePosPaper(boolean value) {
        if (value) {
            getSessionController().getDepartmentPreference().setPharmacyBillPaperType(PaperType.PosPaper);
        } else if (isReprintBhtIssuePosPaper()) {
            getSessionController().getDepartmentPreference().setPharmacyBillPaperType(null);
        }
    }

    public boolean isReprintBhtIssueFiveFivePaper() {
        return PaperType.FiveFivePaper == getSessionController().getDepartmentPreference().getPharmacyBillPaperType();
    }

    public void setReprintBhtIssueFiveFivePaper(boolean value) {
        if (value) {
            getSessionController().getDepartmentPreference().setPharmacyBillPaperType(PaperType.FiveFivePaper);
        } else if (isReprintBhtIssueFiveFivePaper()) {
            getSessionController().getDepartmentPreference().setPharmacyBillPaperType(null);
        }
    }

    public void saveReprintBhtIssuePaperConfig() {
        JsfUtil.addSuccessMessage("Print format settings saved");
    }
    // </editor-fold>

    public void unitCancell() {

        if (bill == null) {
            JsfUtil.addErrorMessage("Please Select a Bill");
            return;
        }

        if (checkIssueReturn(getBill())) {
            JsfUtil.addErrorMessage("Issue Bill had been Returned You can't cancell bill ");
            return;
        }

        if (getBill().getComments() == null || getBill().getComments().trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please Enter Comments ");
            return;
        }

        if (checkDepartment(getBill())) {
            return;
        }

        Bill prebill = getPharmacyBean().reAddToStock(getBill(), getSessionController().getLoggedUser(),
                getSessionController().getDepartment(), BillNumberSuffix.ISSCAN);

        if (prebill != null) {
            getBill().setCancelled(true);
            getBill().setCancelledBill(prebill);
            getBill().setReferenceBill(prebill);
            getBillFacade().edit(getBill());
            JsfUtil.addSuccessMessage("Canceled");
            printPreview = true;
        }
    }

    public void cancelBill() {
        if (com.divudi.core.util.CancellationBillCheck.refuse(getBill())) {
            return;
        }
        if (getBill() == null) {
            JsfUtil.addErrorMessage("Please Select a Bill");
            return;
        }

        if (checkIssueReturn(getBill())) {
            JsfUtil.addErrorMessage("Issue Bill had been Returned. You can't cancel the bill.");
            return;
        }

        if (getComment() == null ||getComment().trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please Enter Comments");
            return;
        }

        if (checkDepartment(getBill())) {
            return;
        }

//        Bill prebill = getPharmacyBean().reAddToStock(getBill(), getSessionController().getLoggedUser(),
//                getSessionController().getDepartment(), BillNumberSuffix.ISSCAN);
        if (getBill().isCancelled()) {
            JsfUtil.addErrorMessage("Already Canceled");
            return;
        }

        // Hardening: lock, then read the stored bill, then check it.
        final Long billId = getBill().getId();
        ReentrantLock lock = ISSUE_CANCEL_LOCKS.computeIfAbsent(billId, k -> new ReentrantLock());
        lock.lock();
        try {
            Bill fresh = getBillFacade().findWithoutCache(billId);
            if (fresh == null) {
                JsfUtil.addErrorMessage("No Bill Found");
                return;
            }
            if (fresh.isCancelled() || fresh.getCancelledBill() != null) {
                // Show the page as cancelled; nothing is saved.
                getBill().setCancelled(true);
                JsfUtil.addErrorMessage(ISSUE_ALREADY_CANCELLED_MESSAGE);
                return;
            }
            if (checkIssueReturn(fresh)) {
                JsfUtil.addErrorMessage("Issue Bill had been Returned. You can't cancel the bill.");
                return;
            }
            // Cancel the stored bill read just now.
            bill = fresh;
            createCancellationBill();
            JsfUtil.addSuccessMessage("Canceled");
            printPreview = true;
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "The cancel of disposal issue bill " + billId + " failed", e);
            JsfUtil.addErrorMessage("Failed to cancel the bill: " + e.getMessage());
        } finally {
            lock.unlock();
        }
    }

    private void createCancellationBill() {
        CancelledBill c = createCancelledBillInstance(getBill());

        List<BillItem> billItems = savePreBillItems(c, sessionController.getLoggedUser(),
                sessionController.getLoggedUser().getDepartment());
        c.setBillItems(billItems);

        if (c.getStockBill() != null) {
            c.getStockBill().invertStockBillValues(getBill());
        } else {
            // Ensure getBill().getStockBill() is not null
            StockBill stockBill = getBill().getStockBill();
            if (stockBill != null) {
                c.setStockBill(stockBill);
                c.getStockBill().invertStockBillValues(getBill());
            } else {
                // Handle the case where there is no StockBill (either log or throw an exception)
            }
        }

        getBillFacade().edit(c);

        bill.setForwardReferenceBill(c);
        bill.setCancelled(true);
        bill.setCancelledBill(c);
        getBillFacade().edit(bill);

        // Last step: a cancellation that failed above must not look completed.
        // Here the stock is back and the bill is linked to its cancellation, so a failure
        // of this save must not tell the user that the cancellation failed. The reports
        // use the link, not this flag.
        // The saved bill is used: c still has its unsaved stock bill, and a second save of c
        // would add a second stock bill row.
        c.setCompleted(true);
        try {
            Bill saved = getBillFacade().find(c.getId());
            saved.setCompleted(true);
            getBillFacade().edit(saved);
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "The completed flag of cancellation bill " + c.getId() + " was not saved", e);
        }
    }

    private CancelledBill createCancelledBillInstance(Bill b) {
        CancelledBill c = new CancelledBill();
        c.copy(b);
        c.copyValue(b);
        c.invertQty();
        // copy()/copyValue() clone the original BillFinanceDetails without changing signs.
        // A cancellation moves the stock back, so its stock values and quantities must be
        // the inverse of the original (same as the retail sale cancellation) (#26965).
        if (c.hasBillFinanceDetails()) {
            invertStockTotalsForCancellation(c.getBillFinanceDetails());
        }
        c.setBilledBill(getBill());
        c.setDepartmentType(b.getDepartmentType()); // copy() does not copy it; the reports filter by it
        // Handle Department ID generation (independent)
        String deptId;
        if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Issue Cancelled - Prefix + Department Code + Institution Code + Year + Yearly Number", false)) {
            deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixDeptInsYearCount(
                    sessionController.getLoggedUser().getDepartment(), BillTypeAtomic.PHARMACY_ISSUE_CANCELLED);
        } else if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Issue Cancelled - Prefix + Institution Code + Department Code + Year + Yearly Number", false)) {
            deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixInsDeptYearCount(
                    sessionController.getLoggedUser().getDepartment(), BillTypeAtomic.PHARMACY_ISSUE_CANCELLED);
        } else if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Issue Cancelled - Prefix + Institution Code + Year + Yearly Number", false)) {
            deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(
                    sessionController.getLoggedUser().getDepartment(), BillTypeAtomic.PHARMACY_ISSUE_CANCELLED);
        } else {
            // Use existing method for backward compatibility
            deptId = getBillNumberBean().institutionBillNumberGenerator(
                    sessionController.getLoggedUser().getDepartment(), getBill().getBillType(), BillClassType.PreBill, BillNumberSuffix.ISSCAN);
        }

        // Handle Institution ID generation (completely separate)
        String insId;
        if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Issue Cancelled - Prefix + Institution Code + Year + Yearly Number", false)) {
            insId = deptId; // Same number as deptId: do not consume the yearly counter twice
        } else {
            // Smart fallback logic
            if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Issue Cancelled - Prefix + Department Code + Institution Code + Year + Yearly Number", false)
                    || configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Issue Cancelled - Prefix + Institution Code + Year + Yearly Number", false)) {
                insId = deptId; // Use same number as department
            } else {
                // Preserve old behavior: reuse deptId for insId to avoid consuming counter twice
                insId = deptId;
            }
        }

        c.setDeptId(deptId);
        c.setInsId(insId);
        c.setInstitution(sessionController.getLoggedUser().getInstitution());
        c.setDepartment(sessionController.getLoggedUser().getDepartment());
        c.setCreatedAt(new Date());
        c.setCreater(sessionController.getLoggedUser());
        c.setComments(comment);
        c.setBackwardReferenceBill(b);
        c.setReferenceBill(b);
        c.setBillClassType(BillClassType.CancelledBill);
        c.setBillType(BillType.PharmacyIssue);
        c.setBillTypeAtomic(cancellationAtomicFor(b));

        if (c.getId() == null) {
            getBillFacade().create(c);
        }
        return c;
    }

    /**
     * The cancellation type that matches the original bill. A disposal issue
     * cancel is PHARMACY_DISPOSAL_ISSUE_CANCELLED, so that reports put it in the
     * disposal rows. All other bills keep PHARMACY_ISSUE_CANCELLED (#26965).
     */
    private BillTypeAtomic cancellationAtomicFor(Bill original) {
        if (original != null && original.getBillTypeAtomic() == BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE) {
            return BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED;
        }
        return BillTypeAtomic.PHARMACY_ISSUE_CANCELLED;
    }

    /**
     * Inverts the stock valuation totals and quantities of a cancellation bill's
     * cloned finance details. Money totals are not changed here.
     */
    private void invertStockTotalsForCancellation(BillFinanceDetails bfd) {
        if (bfd == null) {
            return;
        }
        bfd.setTotalCostValue(negateOrNull(bfd.getTotalCostValue()));
        bfd.setTotalCostValueFree(negateOrNull(bfd.getTotalCostValueFree()));
        bfd.setTotalCostValueNonFree(negateOrNull(bfd.getTotalCostValueNonFree()));
        bfd.setTotalPurchaseValue(negateOrNull(bfd.getTotalPurchaseValue()));
        bfd.setTotalPurchaseValueFree(negateOrNull(bfd.getTotalPurchaseValueFree()));
        bfd.setTotalPurchaseValueNonFree(negateOrNull(bfd.getTotalPurchaseValueNonFree()));
        bfd.setTotalRetailSaleValue(negateOrNull(bfd.getTotalRetailSaleValue()));
        bfd.setTotalRetailSaleValueFree(negateOrNull(bfd.getTotalRetailSaleValueFree()));
        bfd.setTotalRetailSaleValueNonFree(negateOrNull(bfd.getTotalRetailSaleValueNonFree()));
        bfd.setTotalWholesaleValue(negateOrNull(bfd.getTotalWholesaleValue()));
        bfd.setTotalWholesaleValueFree(negateOrNull(bfd.getTotalWholesaleValueFree()));
        bfd.setTotalWholesaleValueNonFree(negateOrNull(bfd.getTotalWholesaleValueNonFree()));
        bfd.setTotalQuantity(negateOrNull(bfd.getTotalQuantity()));
        bfd.setTotalFreeQuantity(negateOrNull(bfd.getTotalFreeQuantity()));
        bfd.setTotalQuantityInAtomicUnitOfMeasurement(negateOrNull(bfd.getTotalQuantityInAtomicUnitOfMeasurement()));
        bfd.setTotalFreeQuantityInAtomicUnitOfMeasurement(negateOrNull(bfd.getTotalFreeQuantityInAtomicUnitOfMeasurement()));
    }

    private BigDecimal negateOrNull(BigDecimal value) {
        return value == null ? null : value.negate();
    }

    private List<BillItem> savePreBillItems(CancelledBill cancelBill, WebUser user, Department department) {
        List<BillItem> billItems = new ArrayList<>();

        if (getBill() == null) {
            return billItems;
        }

        if (getBill().getBillItems() == null) {
            return billItems;
        }

        for (BillItem bItem : getBill().getBillItems()) {
            try {
                if (bItem == null) {
                    continue;
                }

                BillItem newBillItem = new BillItem();
                newBillItem.copy(bItem);
                newBillItem.invertValue(bItem);
                // copy() clones the item finance details without changing signs; a cancellation
                // reverses the original, so its stock quantities and values are the inverse, like
                // the bill-level totals (#26965).
                if (bItem.hasBillItemFinanceDetails() && newBillItem.hasBillItemFinanceDetails()) {
                    newBillItem.getBillItemFinanceDetails().invertValue(bItem.getBillItemFinanceDetails());
                }
                newBillItem.setBill(cancelBill);
                newBillItem.setReferanceBillItem(bItem);
                newBillItem.setCreatedAt(new Date());
                newBillItem.setCreater(user);

                if (newBillItem.getId() == null) {
                    getBillItemFacade().create(newBillItem);
                }

                PharmaceuticalBillItem ph = new PharmaceuticalBillItem();
                if (bItem.getPharmaceuticalBillItem() != null) {
                    ph.copy(bItem.getPharmaceuticalBillItem());
                    ph.invertValue(bItem.getPharmaceuticalBillItem());
                    ph.setBillItem(newBillItem);

                    if (ph.getId() == null) {
                        getPharmaceuticalBillItemFacade().create(ph);
                    }

                    newBillItem.setPharmaceuticalBillItem(ph);
                    getBillItemFacade().edit(newBillItem);

                    double qty = (bItem.getQty() != null) ? Math.abs(bItem.getQty()) : 0.0;
                    if (ph.getStock() != null) {
                        getPharmacyBean().addToStock(ph.getStock(), qty, ph, department);
                    } else {
                    }
                } else {
                }

                billItems.add(newBillItem);
            } catch (Exception e) {
                e.printStackTrace();
                throw e; // Re-throw to trigger transaction rollback
            }
        }

        return billItems;
    }

    public void unitIssueCancel() {

        if (bill == null) {
            JsfUtil.addErrorMessage("Please Select a Bill");
            return;
        }
        CancelledBill c = new CancelledBill();

        c.setBillDate(new Date());
        c.setBillTime(new Date());

        getBillFacade().create(c);
        c.setBillType(BillType.PharmacyIssue);
        c.setBilledBill(bill);
        c.setReferenceBill(bill);
        c.setCreater(getSessionController().getLoggedUser());
        c.setCreatedAt(new Date());

        c.setTotal(0.0 - bill.getTotal());
        c.setCashPaid(0.0 - bill.getCashPaid());
        c.setClaimableTotal(0.0 - bill.getClaimableTotal());
        c.setDiscount(0.0 - bill.getDiscount());
        c.setGrantTotal(0.0 - bill.getGrantTotal());
        c.setPaidAmount(0.0 - bill.getPaidAmount());
        c.setNetTotal(0.0 - bill.getNetTotal());
        c.setCancelled(true);

        List<BillItem> cancelBillItems = new ArrayList<>();
        List<PharmaceuticalBillItem> cancelPharmaciuticalBillItems = new ArrayList<>();

        for (BillItem bi : bill.getBillItems()) {
            BillItem canbi = new BillItem();

            canbi.setItem(bi.getItem());
            canbi.setItemId(bi.getItemId());

            canbi.setDiscount(0.0 - bi.getDiscount());
            canbi.setDiscountRate(0.0 - bi.getDiscountRate());
            canbi.setGrossValue(0.0 - bi.getGrossValue());
            canbi.setNetRate(0.0 - bi.getNetRate());
            canbi.setNetValue(0.0 - bi.getNetValue());
            canbi.setQty(0.0 - bi.getQty());
            canbi.setRate(0.0 - bi.getRate());
            canbi.setRemainingQty(0.0 - bi.getRemainingQty());
            canbi.setTmpQty(0.0 - bi.getTmpQty());
            canbi.setTotalGrnQty(0.0 - bi.getTotalGrnQty());
            canbi.setReferanceBillItem(bi);
            canbi.setBill(c);

            PharmaceuticalBillItem canphbi = new PharmaceuticalBillItem();
            canphbi.copy(bi.getPharmaceuticalBillItem());
            canphbi.invertValue(bi.getPharmaceuticalBillItem());
            canphbi.setBillItem(bi);
            if (canphbi.getId() == null) {
                getPharmaceuticalBillItemFacade().create(canphbi);
            }

            bi.setPharmaceuticalBillItem(canphbi);

            //System.err.println("QTY " + bi.getQty());
            double qty = 0;
            if (bi.getQty() != null) {
                qty = Math.abs(bi.getQty());
            }
            //Add to Stock
            getPharmacyBean().addToStock(bi.getPharmaceuticalBillItem(), qty, bill.getDepartment());
            getPharmacyBean().addToStock(canphbi, canphbi.getQty(), bill.getDepartment());

            getBillItemFacede().create(canbi);
            getPharmaceuticalBillItemFacade().edit(canphbi);

            cancelBillItems.add(canbi);
            cancelPharmaciuticalBillItems.add(canphbi);

        }

        c.setBillItems(cancelBillItems);
        getBillFacade().edit(bill);

        JsfUtil.addSuccessMessage("Canceled");
        printPreview = true;

    }

    public InwardBeanController getInwardBean() {
        return inwardBean;
    }

    public void setInwardBean(InwardBeanController inwardBean) {
        this.inwardBean = inwardBean;
    }

    @EJB
    BillItemFacade billItemFacade;
    @Inject
    PriceMatrixController priceMatrixController;

    public BillItemFacade getBillItemFacade() {
        return billItemFacade;
    }

    public void setBillItemFacade(BillItemFacade billItemFacade) {
        this.billItemFacade = billItemFacade;
    }

    public PriceMatrixController getPriceMatrixController() {
        return priceMatrixController;
    }

    public void setPriceMatrixController(PriceMatrixController priceMatrixController) {
        this.priceMatrixController = priceMatrixController;
    }

    /**
     * The room category of the patient's current room, or null when the patient
     * is not in a room (or the room has no facility charge / category). Drives the
     * room-category dimension of the inward pharmacy-margin matrix (issue #21981);
     * null means "wildcard row only", preserving legacy behaviour.
     */
    private RoomCategory resolveCurrentRoomCategory(PatientEncounter encounter) {
        if (encounter == null
                || encounter.getCurrentPatientRoom() == null
                || encounter.getCurrentPatientRoom().getRoomFacilityCharge() == null) {
            return null;
        }
        return encounter.getCurrentPatientRoom().getRoomFacilityCharge().getRoomCategory();
    }

    public void updateMargin(List<BillItem> billItems, Bill bill, Department matrixDepartment, PaymentMethod paymentMethod) {
        double total = 0;
        double netTotal = 0;
        PatientEncounter encounter = bill != null ? bill.getPatientEncounter() : null;
        for (BillItem bi : billItems) {

            double rate = Math.abs(bi.getRate());
            double margin = 0;

            PriceMatrix priceMatrix = getPriceMatrixController().fetchInwardMargin(bi, rate, matrixDepartment, paymentMethod, null,
                    encounter != null ? encounter.getAdmissionType() : null, resolveCurrentRoomCategory(encounter));

            if (priceMatrix != null) {
                margin = ((bi.getGrossValue() * priceMatrix.getMargin()) / 100);
            }

            bi.setMarginValue(margin);

            bi.setNetValue(bi.getGrossValue() + bi.getMarginValue());
            bi.setAdjustedValue(bi.getNetValue());
            getBillItemFacade().edit(bi);

            total += bi.getGrossValue();
            netTotal += bi.getNetValue();
        }

        bill.setTotal(total);
        bill.setNetTotal(netTotal);
        getBillFacade().edit(bill);

    }

    public void updateFeeMargin() {

        updateMargin(getBill().getBillItems(), getBill(), getBill().getFromDepartment(), getBill().getPatientEncounter().getPaymentMethod());

    }

    public void editBill() {
        if (errorCheckForEdit()) {
            return;
        }
        getBillFacade().edit(getBill());
    }

    public void editBill(Bill bill) {

        getBillFacade().edit(bill);
    }

    private boolean errorCheckForEdit() {

        if (getBill().isCancelled()) {
            JsfUtil.addErrorMessage("Already Cancelled. Can not cancel again");
            return true;
        }

        if (getBill().isRefunded()) {
            JsfUtil.addErrorMessage("Already Returned. Can not cancel.");
            return true;
        }

        if (getBill().getPaidAmount() != 0.0) {
            JsfUtil.addErrorMessage("Already Credit Company Paid For This Bill. Can not cancel.");
            return true;
        }

        return false;
    }

    private boolean errorCheckForEdit(Bill bill) {

        if (bill.isCancelled()) {
            JsfUtil.addErrorMessage("Already Cancelled. Can not cancel again");
            return true;
        }

        if (bill.isRefunded()) {
            JsfUtil.addErrorMessage("Already Returned. Can not cancel.");
            return true;
        }

        if (bill.getPaidAmount() != 0.0) {
            JsfUtil.addErrorMessage("Already Credit Company Paid For This Bill. Can not cancel.");
            return true;
        }

        return false;
    }

    public void editBillItem(BillItem billItem) {

        if (errorCheckForEdit(billItem.getBill())) {
            return;
        }

        getBillItemFacede().edit(billItem);
        getPharmaceuticalBillItemFacade().edit(billItem.getPharmaceuticalBillItem());

        calTotalAndUpdate(billItem.getBill());
    }

    public void editBillItem2(BillItem billItem) {
        getBillItemFacede().edit(billItem);
        billItem.getPharmaceuticalBillItem().setQtyInUnit(0 - billItem.getQty());
        getPharmaceuticalBillItemFacade().edit(billItem.getPharmaceuticalBillItem());

        calTotalAndUpdate2(billItem.getBill());
    }

    private void calTotalAndUpdate2(Bill bill) {
        double tmp = 0;
        for (BillItem b : bill.getBillItems()) {
            double tmp2 = (b.getPharmaceuticalBillItem().getQtyInUnit() * b.getPharmaceuticalBillItem().getItemBatch().getPurcahseRate());
            tmp += tmp2;
        }

        bill.setTotal(tmp);
        bill.setNetTotal(tmp);
        getBillFacade().edit(bill);
    }

    private void calTotalAndUpdate(Bill bill) {
        double tmp = 0;
        for (BillItem b : bill.getBillItems()) {
            if (b.getPharmaceuticalBillItem() == null) {
                continue;
            }
            double tmp2 = (b.getPharmaceuticalBillItem().getQtyInUnit() * b.getPharmaceuticalBillItem().getPurchaseRateInUnit());
            tmp += tmp2;
        }

        bill.setTotal(0 - tmp);
        bill.setNetTotal(0 - tmp);
        getBillFacade().edit(bill);
    }

    public void calTotalSaleRate(Bill bill) {
        double tmp = 0;
        for (BillItem b : bill.getBillItems()) {
            if (b.getPharmaceuticalBillItem() == null) {
                continue;
            }
            double tmp2 = (b.getPharmaceuticalBillItem().getQty() * b.getPharmaceuticalBillItem().getRetailRate());
            tmp += tmp2;
        }

        bill.setTransTotalSaleValue(tmp);

    }

    private boolean errorsPresentOnPoBillCancellation() {
        if (getBill().isCancelled()) {
            JsfUtil.addErrorMessage("Already Cancelled. Can not cancel again");
            return true;
        }

        if (getBill().isRefunded()) {
            JsfUtil.addErrorMessage("Already Returned. Can not cancel.");
            return true;
        }

        return false;
    }

    /**
     * Authorization helper shared by the PO / transfer-issue / GRN
     * cancellation actions: checks the privilege and audits denied access.
     *
     * @param action The action being attempted (e.g. CANCEL, PHARMACY_GRN_CANCEL)
     * @param requiredPrivilege The specific privilege required
     * @return true if authorized, false if not
     */
    private boolean isAuthorized(String action, String requiredPrivilege) {
        if (webUserController == null || sessionController == null) {
            LOGGER.log(Level.SEVERE, "Authorization failed - missing controllers: action={0}, userId=null, billId={1}",
                    new Object[]{action, bill != null ? bill.getId() : "null"});
            return false;
        }

        if (!webUserController.hasPrivilege(requiredPrivilege)) {
            Long userId = sessionController.getLoggedUser() != null ? sessionController.getLoggedUser().getId() : null;
            Long billId = bill != null ? bill.getId() : null;

            LOGGER.log(Level.WARNING, "SECURITY: Unauthorized access attempt - action={0}, userId={1}, billId={2}, requiredPrivilege={3}",
                    new Object[]{action, userId, billId, requiredPrivilege});

            JsfUtil.addErrorMessage("You don't have permission to " + action.toLowerCase().replace('_', ' ') + ".");
            return false;
        }

        return true;
    }

    public String cancelPoBill() {
        if (!isAuthorized("CANCEL", "PharmacyOrderCancellation")) {
            return "";
        }
        if (getSelectedBills() == null || getSelectedBills().isEmpty()) {
            JsfUtil.addErrorMessage("Please select Bills");
            return "";
        }
        if (getComment() == null || getComment().trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please enter a comment");
            return "";
        }
        for (Bill selected : selectedBills) {
            setBill(selected);
            if (getBill() == null) {
                JsfUtil.addErrorMessage("No bill");
                continue;
            }
            if (getBill().getId() == null) {
                JsfUtil.addErrorMessage("No Saved bill");
                continue;
            }
            if (com.divudi.core.util.CancellationBillCheck.refuse(getBill())) {
                continue;
            }

            if (errorsPresentOnPoBillCancellation()) {
                continue;
            }

            CancelledBill cancellationBill = pharmacyCreateCancelBill();
            cancellationBill.setDeptId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), BillType.PharmacyPurchaseBill, BillClassType.CancelledBill, BillNumberSuffix.GRNCAN));
            cancellationBill.setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), BillType.PharmacyPurchaseBill, BillClassType.CancelledBill, BillNumberSuffix.GRNCAN));
            cancellationBill.setBillTypeAtomic(BillTypeAtomic.MULTIPLE_PHARMACY_ORDER_CANCELLED_BILL);

            if (cancellationBill.getId() == null) {
                getBillFacade().create(cancellationBill);
            }
            getBill().setCancelled(true);
            getBill().setCancelledBill(cancellationBill);
            getBillFacade().edit(getBill());
            JsfUtil.addSuccessMessage("Cancelled");

        }
        selectedBills = null;
        return "";
    }

    public String navigateToViewPharmacyGrn() {
        if (isManageCostingEnabled()) {
            return "/pharmacy/pharmacy_reprint_grn_with_costing?faces-redirect=true";
        }
        return "/pharmacy/pharmacy_reprint_grn?faces-redirect=true";
    }

    public String navigateToEditSavedGrn() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        if (bill.getBillTypeAtomic() != BillTypeAtomic.PHARMACY_GRN_PRE) {
            JsfUtil.addErrorMessage("Selected bill is not a saved GRN (PRE).");
            return null;
        }
        if (billFacade.findWithoutCache(bill.getId()).isRetired()) {
            JsfUtil.addErrorMessage("This GRN was rejected");
            return null;
        }
        grnController.setCurrentGrnBillPre(bill);
        return grnController.navigateToEditGrn();
    }

    /**
     * Id-based counterpart of navigateToEditSavedGrn(), for pages (e.g. the
     * DTO PO-receive list, issue #22612) that only carry a lightweight GRN
     * summary DTO rather than a preloaded Bill entity.
     */
    public String navigateToEditSavedGrnByBillId(Long billId) {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        bill = billService.reloadBill(billId);
        if (bill == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        return navigateToEditSavedGrn();
    }

    public String navigateToEditSavedDirectPurchase() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        if (bill.getBillTypeAtomic() != BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_PRE) {
            JsfUtil.addErrorMessage("Selected bill is not a saved Direct Purchase (PRE).");
            return null;
        }
        return pharmacyDirectPurchaseController.loadDraftForEditing(bill);
    }

    public String navigateToEditSavedGrnCosting() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        if (bill.getBillTypeAtomic() != BillTypeAtomic.PHARMACY_GRN_PRE) {
            JsfUtil.addErrorMessage("Selected bill is not a saved GRN (PRE).");
            return null;
        }
        if (billFacade.findWithoutCache(bill.getId()).isRetired()) {
            JsfUtil.addErrorMessage("This GRN was rejected");
            return null;
        }
        // Read first: a Send back between the two reads makes a later save refused.
        Request sendBack = grnReviewService.findLatestSendBack(bill.getId());
        bill = billService.reloadBill(bill);
        grnCostingController.setCurrentGrnBillPre(bill);
        return grnCostingController.navigateToEditGrnCosting(sendBack);
    }

    /**
     * Id-based counterpart of navigateToEditSavedGrnCosting(), for pages
     * (e.g. the DTO PO-receive list, issue #22612) that only carry a
     * lightweight GRN summary DTO rather than a preloaded Bill entity.
     */
    public String navigateToEditSavedGrnCostingByBillId(Long billId) {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        bill = billService.reloadBill(billId);
        if (bill == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        return navigateToEditSavedGrnCosting();
    }

    /**
     * Native-SQL sibling of navigateToEditSavedGrnCosting() -- routes into
     * GrnCostingNativeSqlController/pharmacy_grn_costing_native.xhtml instead
     * of the legacy GrnCostingController/pharmacy_grn_costing_with_save_approve.xhtml.
     * The legacy pair above is left untouched so the "Legacy View" fallback
     * keeps working (issue #22874, mirrors the #22872 lesson on preserving
     * legacy reachability during a native-SQL conversion).
     */
    public String navigateToEditSavedGrnCostingNative() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        if (bill.getBillTypeAtomic() != BillTypeAtomic.PHARMACY_GRN_PRE) {
            JsfUtil.addErrorMessage("Selected bill is not a saved GRN (PRE).");
            return null;
        }
        if (billFacade.findWithoutCache(bill.getId()).isRetired()) {
            JsfUtil.addErrorMessage("This GRN was rejected");
            return null;
        }
        // Read first: a Send back between the two reads makes a later save refused.
        Request sendBack = grnReviewService.findLatestSendBack(bill.getId());
        bill = billService.reloadBill(bill);
        grnCostingNativeSqlController.setCurrentGrnBillPre(bill);
        return grnCostingNativeSqlController.navigateToEditGrnCosting(sendBack);
    }

    /**
     * Id-based counterpart of navigateToEditSavedGrnCostingNative(), for
     * pages that only carry a lightweight GRN summary DTO rather than a
     * preloaded Bill entity (same rationale as navigateToEditSavedGrnCostingByBillId()).
     */
    public String navigateToEditSavedGrnCostingNativeByBillId(Long billId) {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        bill = billService.reloadBill(billId);
        if (bill == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        return navigateToEditSavedGrnCostingNative();
    }

//    public String navigateToApproveGrn() {
//        if (bill == null) {
//            JsfUtil.addErrorMessage("No Bill Selected");
//            return null;
//        }
//        if (bill.getBillTypeAtomic() != BillTypeAtomic.PHARMACY_GRN_PRE) {
//            JsfUtil.addErrorMessage("Invalid Bill Type");
//            return null;
//        }
//        grnController.setCurrentGrnBillPre(bill);
//        return grnController.navigateToApproveRecieveGrnPreBill();
//    }
//    public String navigateToViewCompletedGrn() {
//        if (bill == null) {
//            JsfUtil.addErrorMessage("No Bill Selected");
//            return null;
//        }
//        return navigateToViewPharmacyGrn();
//    }
    public String navigateToViewPurchaseOrder() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill");
            return "";
        }
        double tmp = 0;
        for (BillItem b : bill.getBillItems()) {
            if (b.getPharmaceuticalBillItem() == null) {
                continue;
            }
            double tmp2 = (b.getPharmaceuticalBillItem().getQty() * b.getPharmaceuticalBillItem().getRetailRate());
            tmp += tmp2;
        }
        bill.setTransTotalSaleValue(tmp);

        if (isManageCostingEnabled()) {
            return "/pharmacy/pharmacy_reprint_grn_with_costing?faces-redirect=true";
        }

        return "/pharmacy/pharmacy_reprint_grn?faces-redirect=true";
    }

    public String navigateToViewPharmacyBill() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill");
            return "";
        }
        double tmp = 0;
        for (BillItem b : bill.getBillItems()) {
            if (b.getPharmaceuticalBillItem() == null) {
                continue;
            }
            double tmp2 = (b.getPharmaceuticalBillItem().getQty() * b.getPharmaceuticalBillItem().getRetailRate());
            tmp += tmp2;
        }
        bill.setTransTotalSaleValue(tmp);
        return "/pharmacy/pharmacy_reprint_bill?faces-redirect=true";
    }

    public WebUser getUser() {
        return user;
    }

    public void onEdit(RowEditEvent event) {

        BillFee tmp = (BillFee) event.getObject();

        if (tmp.getPaidValue() != 0.0) {
            JsfUtil.addErrorMessage("Already Staff FeePaid");
            return;
        }

        getBillFeeFacade().edit(tmp);

    }

    public void setUser(WebUser user) {
        // recreateModel();
        this.user = user;
        recreateModel();
    }

    private LazyDataModel<Bill> lazyBills;

    public LazyDataModel<Bill> getSearchSaleBills() {
        return lazyBills;
    }

    public EjbApplication getEjbApplication() {
        return ejbApplication;
    }

    public void setEjbApplication(EjbApplication ejbApplication) {
        this.ejbApplication = ejbApplication;
    }

    public boolean calculateRefundTotal() {
        double d = 0.0;
        //billItems=null;
        tempbillItems = null;
        for (BillItem i : getRefundingItems()) {
            if (checkPaidIndividual(i)) {
                JsfUtil.addErrorMessage("Doctor Payment Already Paid So Cant Refund Bill");
                return false;
            }

            if (!i.isRefunded()) {
                d = d + i.getNetValue();
                getTempbillItems().add(i);
            }

        }
        refundAmount = d;
        return true;
    }

    public List<Bill> getUserBillsOwn() {
        List<Bill> userBills;
        if (getUser() == null) {
            userBills = new ArrayList<>();
        } else {
            userBills = getBillBean().billsFromSearchForUser(txtSearch, getFromDate(), getToDate(), getUser(), getSessionController().getInstitution(), BillType.OpdBill);
        }
        if (userBills == null) {
            userBills = new ArrayList<>();
        }
        return userBills;
    }

    public List<Bill> getBillsOwn() {
        if (bills == null) {
            if (txtSearch == null || txtSearch.trim().isEmpty()) {
                bills = getBillBean().billsForTheDay(getFromDate(), getToDate(), getSessionController().getInstitution(), BillType.OpdBill);
            } else {
                bills = getBillBean().billsFromSearch(txtSearch, getFromDate(), getToDate(), getSessionController().getInstitution(), BillType.OpdBill);
            }
            if (bills == null) {
                bills = new ArrayList<>();
            }
        }
        return bills;
    }

    public StoreBillSearch getStoreBillSearch() {
        return storeBillSearch;
    }

    public void setStoreBillSearch(StoreBillSearch storeBillSearch) {
        this.storeBillSearch = storeBillSearch;
    }

    public List<BillItem> getRefundingItems() {
        return refundingItems;
    }

    public void setRefundingItems(List<BillItem> refundingItems) {
        this.refundingItems = refundingItems;
    }

    public BillFeeFacade getBillFeeFacade() {
        return billFeeFacade;
    }

    public void setBillFeeFacade(BillFeeFacade billFeeFacade) {
        this.billFeeFacade = billFeeFacade;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setBillFees(List<BillFee> billFees) {
        this.billFees = billFees;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public PaymentScheme getPaymentScheme() {
        return paymentScheme;
    }

    public void setPaymentScheme(PaymentScheme paymentScheme) {
        this.paymentScheme = paymentScheme;
    }

    public PaymentMethod getPaymentMethod() {
        if (paymentMethod == null) {
            paymentMethod = getBill().getPaymentMethod();
        }
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    /**
     * Clears the per-page state that a cancel page reads, so a page opened
     * after an earlier cancel starts in edit mode and not as a print preview
     * (#27030). This bean is session scoped. Does not clear the selected bill
     * or the bill id: the page needs them, and the cancelled bill that the
     * print preview shows comes from the selected bill.
     */
    private void resetCancelPageState() {
        printPreview = false;
        comment = null;
    }

    public void recreateModel() {
        billForRefund = null;
        refundAmount = 0.0;
        billFees = null;
//        billFees
        lazyBills = null;
        billComponents = null;
        filteredBill = null;
        billItems = null;
        bills = null;
        printPreview = false;
        tempbillItems = null;
        //  comment = null;
        printBhtIssueBillWithRate = false;
    }

    private boolean checkPaid() {
        String sql = "SELECT bf FROM BillFee bf where bf.retired=false and bf.bill.id=" + getBill().getId();
        List<BillFee> tempFe = getBillFeeFacade().findByJpql(sql);

        for (BillFee f : tempFe) {
            if (f.getPaidValue() != 0.0) {
                return true;
            }

        }
        return false;
    }

    private boolean checkPaidIndividual(BillItem bi) {
        String sql = "SELECT bf FROM BillFee bf where bf.retired=false and bf.billItem.id=" + bi.getId();
        List<BillFee> tempFe = getBillFeeFacade().findByJpql(sql);

        for (BillFee f : tempFe) {
            if (f.getPaidValue() != 0.0) {
                return true;
            }

        }
        return false;
    }

    private boolean errorCheck() {
        if (getBill().isCancelled()) {
            JsfUtil.addErrorMessage("Already Cancelled. Can not cancel again");
            return true;
        }

        if (getBill().isRefunded()) {
            JsfUtil.addErrorMessage("Already Returned. Can not cancel.");
            return true;
        }

        if (getBill().getPaidAmount() != 0.0) {
            JsfUtil.addErrorMessage("Already Credit Company Paid For This Bill. Can not cancel.");
            return true;
        }

        if (checkPaid()) {
            JsfUtil.addErrorMessage("Doctor Payment Already Paid So Cant Cancel Bill");
            return true;
        }

        if (checkCollectedReported()) {
            JsfUtil.addErrorMessage("Sample Already collected can't cancel or report already issued");
            return true;
        }

        if (getBill().getBillType() != BillType.LabBill && getBill().getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Please select a payment scheme.");
            return true;
        }
        if (getBill().getComments() == null || getBill().getComments().trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please enter a comment");
            return true;
        }

        return false;
    }

    private boolean pharmacyErrorCheck() {
        if (getBill().isCancelled()) {
            JsfUtil.addErrorMessage("Already Cancelled. Can not cancel again");
            return true;
        }

        if (getBill().getBillType() == BillType.PharmacyOrderApprove) {
            if (checkGrn()) {
                JsfUtil.addErrorMessage("Grn already head been Come u can't bill ");
                return true;
            }
        }

        if (getBill().getBillType() == BillType.PharmacyGrnBill) {
            if (checkGrnReturn()) {
                JsfUtil.addErrorMessage("Grn had been Returned u can't cancell bill ");
                return true;
            }
        }
        if (getBill().getBillType() == BillType.PharmacyPre) {
            if (checkSaleReturn(getBill())) {
                JsfUtil.addErrorMessage("Sale had been Returned u can't cancell bill ");
                return true;
            }
        }

        if (getBill().getBillType() == BillType.PharmacySale) {
            if (checkSaleReturn(getBill())) {
                JsfUtil.addErrorMessage("Sale had been Returned u can't cancell bill ");
                return true;
            }
        }

        if (getBill().getBillType() == BillType.PharmacyTransferIssue) {
            if (getBill().checkActiveForwardReference()) {
                JsfUtil.addErrorMessage("Item for this bill already recieve");
                return true;
            }
            if (!getBill().getDepartment().equals(getSessionController().getLoggedUser().getDepartment())) {
                JsfUtil.addErrorMessage("You Can't Cancel This Transfer Using " + getSessionController().getLoggedUser().getDepartment().getName()
                        + " Department. Please Log " + getBill().getDepartment().getName() + " Deaprtment.");
                return true;
            }
        }

        if (getBill().getComments() == null || getBill().getComments().trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please enter a comment");
            return true;
        }
        return false;
    }

    private boolean checkGrn() {
        String sql = "Select b From BilledBill b where b.retired=false and b.creater is not null"
                + " and b.cancelled=false and b.billType=:btp and "
                + " b.referenceBill=:ref and b.referenceBill.cancelled=false ";
        HashMap hm = new HashMap();
        hm.put("ref", getBill());
        hm.put("btp", BillType.PharmacyOrder);
        List<Bill> tmp = getBillFacade().findByJpql(sql, hm);

        if (!tmp.isEmpty()) {
            return false;
        }

        return true;
    }

    private boolean checkGrnReturn() {
        String sql = "Select b From BilledBill b where b.retired=false and b.creater is not null"
                + " and b.cancelled=false and b.billType=:btp and "
                + " b.referenceBill=:ref and b.referenceBill.cancelled=false";
        HashMap hm = new HashMap();
        hm.put("ref", getBill());
        hm.put("btp", BillType.PharmacyGrnReturn);
        List<Bill> tmp = getBillFacade().findByJpql(sql, hm);

        if (!tmp.isEmpty()) {
            return true;
        }

        return false;
    }

    /**
     * Public method to check if the current bill has any GRN returns (completed or pending)
     * Used in XHTML to disable cancel button when return process exists
     * @return true if GRN has any returns or pending return processes
     */
    public boolean hasGrnReturnsOrPendingReturns() {
        if (getBill() == null || getBill().getBillType() != BillType.PharmacyGrnBill) {
            return false;
        }

        // Check for completed GRN returns
        if (checkGrnReturn()) {
            return true;
        }

        // Check for pending/unapproved GRN returns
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
        params.put("refBill", getBill());

        Long count = getBillFacade().findLongByJpql(jpql, params);
        return count != null && count > 0;
    }

    /**
     * Public method to check if the current Sale-for-Cashier bill already has
     * an active (non-cancelled) item return against it.
     * Used in XHTML to disable the Cancel button once a return has been processed.
     * @return true if this Sale bill has been returned
     */
    public boolean hasActiveSaleReturn() {
        if (getBill() == null || getBill().getBillType() != BillType.PharmacySale) {
            return false;
        }
        return checkSaleReturn(getBill());
    }

    /**
     * Public method to check if the current item-return bill already has an
     * active (non-cancelled) refund payment processed against it. Queries
     * fresh instead of navigating Bill.returnCashBills, whose lazy collection
     * can be stale in the shared L2 cache when the refund bill was created in
     * a separate request. Used both to gate the Cancel button in XHTML and to
     * guard the server-side cancel action.
     *
     * Queries the base {@code Bill} type, not {@code RefundBill}: the refund
     * payment bill created by PharmacyRefundForItemReturnsController is
     * persisted as a plain {@code Bill} (DTYPE='Bill'), so a "From RefundBill"
     * query would silently miss it.
     * @return true if a refund payment has been processed for this bill
     */
    public boolean hasActiveReturnCashBill() {
        if (getBill() == null) {
            return false;
        }
        String sql = "Select count(b) From Bill b where b.retired=false "
                + " and b.cancelled=false "
                + " and b.billType=:bt "
                + " and b.referenceBill=:ref "
                + " and b.billedBill is null"
                + " and (b.billTypeAtomic is null or b.billTypeAtomic <> :cancelAtomic)";
        HashMap hm = new HashMap();
        hm.put("ref", getBill());
        hm.put("bt", BillType.PharmacySale);
        // The cancellation bill of a refund also references the return bill; it is not an active refund.
        hm.put("cancelAtomic", BillTypeAtomic.PHARMACY_RETURN_ITEMS_AND_PAYMENTS_CANCELLATION);
        Long count = getBillFacade().findLongByJpql(sql, hm);
        return count != null && count > 0;
    }

    private boolean checkSaleReturn(Bill b) {
        String sql = "Select b From RefundBill b where b.retired=false "
                + " and b.creater is not null"
                + " and b.cancelled=false "
                + " and b.billType=:btp "
                + " and b.billedBill=:ref "
                + " and b.referenceBill.cancelled=false";
        HashMap hm = new HashMap();
        hm.put("ref", b);
        hm.put("btp", BillType.PharmacyPre);
        List<Bill> tmp = getBillFacade().findByJpql(sql, hm);

        if (!tmp.isEmpty()) {
            return true;
        }

        return false;
    }

    private boolean checkIssueReturn(Bill b) {
        String sql = "Select b From RefundBill b where b.retired=false "
                + " and b.creater is not null"
                + " and b.cancelled=false "
                + " and b.billType=:btp "
                + " and b.billedBill=:ref ";
        HashMap hm = new HashMap();
        hm.put("ref", b);
        hm.put("btp", BillType.PharmacyIssue);
        List<Bill> tmp = getBillFacade().findByJpql(sql, hm);

        if (!tmp.isEmpty()) {
            return true;
        }

        return false;
    }

    private CancelledBill pharmacyCreateCancelBill() {
        return pharmacyCreateCancelBill(getBill());
    }

    private CancelledBill pharmacyCreateCancelBill(Bill originalBill) {
        CancelledBill cb = new CancelledBill();

        cb.setBilledBill(originalBill);
        cb.copy(originalBill);
        cb.setReferenceBill(originalBill.getReferenceBill());
        cb.invertAndAssignValuesFromOtherBill(originalBill);

        cb.setPaymentScheme(originalBill.getPaymentScheme());
        //cb.setPaymentMethod(paymentMethod);
        cb.setBalance(0.0);
        cb.setCreatedAt(new Date());
        cb.setCreater(getSessionController().getLoggedUser());

        cb.setDepartment(getSessionController().getLoggedUser().getDepartment());
        cb.setInstitution(getSessionController().getInstitution());

        cb.setComments(getComment());
        cb.setBillTypeAtomic(BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED);
        cb.setCompleted(true);

        return cb;
    }

    private CancelledBill createPharmacyRetailSaleCancellationBill(Bill originalBill) {
        CancelledBill cb = new CancelledBill();

        cb.setBilledBill(originalBill);
        cb.copy(originalBill);
        // copy() clones the original BillFinanceDetails. When the original has a saved one,
        // calculateCancelledRetailSaleFinancials replaces the clone, so do not save the clone (#26979).
        if (originalBill.hasBillFinanceDetails() && originalBill.getBillFinanceDetails().getId() != null) {
            cb.setBillFinanceDetails(null);
        }
        cb.setReferenceBill(originalBill.getReferenceBill());
        cb.invertAndAssignValuesFromOtherBill(originalBill);

        cb.setPaymentScheme(originalBill.getPaymentScheme());
        cb.setBalance(0.0);
        cb.setCreatedAt(new Date());
        cb.setCreater(getSessionController().getLoggedUser());

        cb.setDepartment(getSessionController().getLoggedUser().getDepartment());
        cb.setInstitution(getSessionController().getInstitution());

        cb.setComments(getComment());
        cb.setBillTypeAtomic(BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED);

        return cb;
    }

    private void calculateCancelledDirectPurchaseFinancials(CancelledBill cancelledBill, Bill originalBill) {
        // Create BillFinanceDetails for cancellation (following DirectPurchaseReturnWorkflowController pattern)
        if (originalBill.getBillFinanceDetails() != null) {
            BillFinanceDetails cancelledBfd = new BillFinanceDetails();
            BillFinanceDetails originalBfd = originalBill.getBillFinanceDetails();

            // Clone and invert financial totals (money flows)
            if (originalBfd.getNetTotal() != null) {
                cancelledBfd.setNetTotal(originalBfd.getNetTotal().negate()); // Money refunded (positive)
            }
            if (originalBfd.getGrossTotal() != null) {
                cancelledBfd.setGrossTotal(originalBfd.getGrossTotal().negate());
            }

            // Invert stock valuations (following DirectPurchaseReturn pattern lines 1021-1023)
            if (originalBfd.getTotalPurchaseValue() != null) {
                cancelledBfd.setTotalPurchaseValue(originalBfd.getTotalPurchaseValue().abs().negate()); // Stock value removed (negative)
            }
            if (originalBfd.getTotalCostValue() != null) {
                cancelledBfd.setTotalCostValue(originalBfd.getTotalCostValue().abs().negate()); // Cost removed (negative)
            }
            if (originalBfd.getTotalRetailSaleValue() != null) {
                cancelledBfd.setTotalRetailSaleValue(originalBfd.getTotalRetailSaleValue().abs().negate()); // Retail value removed (negative)
            }

            // Set relationships
            cancelledBfd.setBill(cancelledBill);
            cancelledBfd.setCreatedAt(new Date());
            cancelledBfd.setCreatedBy(getSessionController().getLoggedUser());

            // Set finance details on bill (will be cascade saved when bill is saved)
            cancelledBill.setBillFinanceDetails(cancelledBfd);
        }
    }

    private void calculateCancelledBillItemFinancials(BillItem cancelledItem, BillItem originalItem) {
        // Create BillItemFinanceDetails for cancellation (following pharmacyCancelReceivedItems pattern)
        if (originalItem.getBillItemFinanceDetails() != null) {
            BillItemFinanceDetails cancelledBifd = new BillItemFinanceDetails();
            cancelledBifd.invertValue(originalItem.getBillItemFinanceDetails()); // Use existing invertValue method

            // Set relationships
            cancelledBifd.setBillItem(cancelledItem);
            cancelledBifd.setCreatedAt(new Date());

            // Set finance details on bill item (will be cascade saved when bill item is saved)
            cancelledItem.setBillItemFinanceDetails(cancelledBifd);
        }
    }

    /**
     * Saves a new BillFinanceDetails of an already saved bill with create(), then links it
     * again. edit() of a saved bill that holds an unsaved BillFinanceDetails saves a COPY of it
     * and leaves the original without an id, so every later edit() of the same bill saved one
     * more copy (#26979). Each facade call here is its own transaction, so the back reference is
     * set only after create(); set before, the persist would cascade to the bill and save a
     * second bill row.
     */
    private void saveNewFinanceDetailsFirst(Bill savedBill) {
        if (savedBill == null || savedBill.getId() == null || !savedBill.hasBillFinanceDetails()) {
            return;
        }
        BillFinanceDetails newBfd = savedBill.getBillFinanceDetails();
        if (newBfd.getId() != null) {
            return;
        }
        newBfd.setBill(null);
        getBillFinanceDetailsFacade().create(newBfd);
        savedBill.setBillFinanceDetails(newBfd);
    }

    private void calculateCancelledRetailSaleFinancials(CancelledBill cancelledBill, Bill originalBill) {
        // Use getId() to check for a persisted BillFinanceDetails.
        // Bill.getBillFinanceDetails() lazily creates a new instance, so a null
        // check on the getter would always be true and would mutate the original bill.
        if (originalBill.getBillFinanceDetails() != null && originalBill.getBillFinanceDetails().getId() != null) {
            BillFinanceDetails cancelledBfd = new BillFinanceDetails();
            cancelledBfd.invertValue(originalBill.getBillFinanceDetails());
            cancelledBfd.setBill(cancelledBill);
            cancelledBfd.setCreatedAt(new Date());
            cancelledBfd.setCreatedBy(getSessionController().getLoggedUser());
            cancelledBill.setBillFinanceDetails(cancelledBfd);
        }
    }

    private void calculateCancelledRetailSaleBillItemFinancials(BillItem cancelledItem, BillItem originalItem) {
        // Use getId() to check for a persisted BillItemFinanceDetails.
        // BillItem.getBillItemFinanceDetails() lazily creates a new instance, so a null
        // check on the getter would always be true and would mutate the original item.
        if (originalItem.getBillItemFinanceDetails() != null && originalItem.getBillItemFinanceDetails().getId() != null) {
            BillItemFinanceDetails cancelledBifd = new BillItemFinanceDetails();
            cancelledBifd.invertValue(originalItem.getBillItemFinanceDetails());
            cancelledBifd.setBillItem(cancelledItem);
            cancelledBifd.setCreatedAt(new Date());
            cancelledItem.setBillItemFinanceDetails(cancelledBifd);
        }
    }

    private RefundBill pharmacyCreateRefundCancelBill() {
        RefundBill cb = new RefundBill();
        cb.invertQty();
        cb.copy(getBill());
        cb.invertAndAssignValuesFromOtherBill(getBill());
        cb.setRefundedBill(getBill());
        cb.setReferenceBill(getBill().getReferenceBill());
        cb.setForwardReferenceBill(getBill().getForwardReferenceBill());

        cb.setPaymentMethod(paymentMethod);
        cb.setPaymentScheme(getBill().getPaymentScheme());
        cb.setBalance(0.0);
        cb.setCreatedAt(new Date());
        cb.setCreater(getSessionController().getLoggedUser());

        cb.setDepartment(getSessionController().getLoggedUser().getDepartment());
        cb.setInstitution(getSessionController().getInstitution());

        cb.setComments(getBill().getComments());
        cb.setPaymentMethod(getPaymentMethod());
        cb.setBillTypeAtomic(BillTypeAtomic.PHARMACY_RETURN_ITEMS_AND_PAYMENTS_CANCELLATION);

        return cb;
    }

    // Atomically claims the "cancel this return" slot with a single conditional UPDATE, so two
    // overlapping requests for the same bill (double-click, slow-AJAX retry, duplicate tab) can't
    // both pass an in-memory isCancelled() check and each create their own full stock reversal.
    // The old pattern set bill.cancelled=true only at the END of the method, after the reversal
    // was already created — a real request can take seconds (multiple bill-item + stock writes),
    // long enough for a second click to sail through the same stale check. Found via a July 2026
    // COGS variance investigation: a single return was cancelled 4 times in 15 seconds (bills
    // 5196838/5196837/5196867/5196866, all referencing bill 5196715), driving item batch 4609211
    // to a negative quantity. Returns true only if THIS call is the one that flips the flag.
    private boolean claimReturnCancellationOrReportError() {
        Map<String, Object> params = new HashMap<>();
        params.put("id", getBill().getId());
        int updated = getBillFacade().updateByJpql(
                "UPDATE Bill b SET b.cancelled = true WHERE b.id = :id AND b.cancelled = false",
                params);
        if (updated != 1) {
            JsfUtil.addErrorMessage("Already Cancelled. Can not cancel again");
            return false;
        }
        getBill().setCancelled(true);
        return true;
    }

    // Gives back the claim made by claimReturnCancellationOrReportError() when the cancellation
    // failed before anything that needs reversing was committed, so the user can retry instead of
    // getting "Already Cancelled" forever. Only called by a request whose claim succeeded. If the
    // stock/item/payment writes had started (reversalStarted), the return is left claimed: some
    // of those writes are committed, and releasing would let a retry reverse them a second time.
    private void releaseReturnCancellationClaimAfterFailure(RefundBill cancelBill, boolean reversalStarted, RuntimeException failure) {
        Long billId = getBill() == null ? null : getBill().getId();
        if (reversalStarted) {
            LOGGER.log(Level.SEVERE, "Pharmacy return cancellation failed part-way; return bill id " + billId + " stays marked cancelled and needs a manual check", failure);
            JsfUtil.addErrorMessage("The cancellation failed part-way. Please contact system support before trying again.");
            return;
        }
        LOGGER.log(Level.SEVERE, "Pharmacy return cancellation failed before any reversal; releasing the claim on return bill id " + billId, failure);
        try {
            try {
                if (cancelBill != null && cancelBill.getId() != null) {
                    // The empty cancel bill row was already committed; keep it out of reports.
                    cancelBill.setRetired(true);
                    getBillFacade().edit(cancelBill);
                }
            } catch (RuntimeException retireError) {
                // A failed retire must not stop the claim from being released.
                LOGGER.log(Level.SEVERE, "Pharmacy return cancellation could not retire the empty cancel bill for return bill id " + billId, retireError);
            }
            Map<String, Object> params = new HashMap<>();
            params.put("id", billId);
            int released = getBillFacade().updateByJpql(
                    "UPDATE Bill b SET b.cancelled = false WHERE b.id = :id AND b.cancelled = true AND b.cancelledBill IS NULL",
                    params);
            if (released == 1) {
                getBill().setCancelled(false);
                JsfUtil.addErrorMessage("The cancellation could not be completed. Nothing was changed. Please try again.");
            } else {
                LOGGER.log(Level.SEVERE, "Pharmacy return cancellation claim on return bill id {0} could not be released", billId);
                JsfUtil.addErrorMessage("The cancellation could not be completed, and the return could not be reopened. Please contact system support.");
            }
        } catch (RuntimeException releaseError) {
            LOGGER.log(Level.SEVERE, "Pharmacy return cancellation could not release the claim on return bill id " + billId, releaseError);
            JsfUtil.addErrorMessage("The cancellation could not be completed, and the return could not be reopened. Please contact system support.");
        }
    }

//    private void updateRemainingQty(PharmaceuticalBillItem nB) {
//        String sql = "Select p from PharmaceuticalBillItem p where p.billItem.id=" + nB.getBillItem().getReferanceBillItem().getId();
//        PharmaceuticalBillItem po = getPharmaceuticalBillItemFacade().findFirstByJpql(sql);
//        po.setRemainingQty(po.getRemainingQty() + nB.getQty());
//
//        //System.err.println("Added Remaini Qty " + nB.getQty());
//        //System.err.println("Final Remaini Qty " + po.getRemainingQty());
//        getPharmaceuticalBillItemFacade().edit(po);
//
//    }
    private void pharmacyCancelBillItemsAddStock(CancelledBill can) {
        for (BillItem nB : getBill().getBillItems()) {
            BillItem b = new BillItem();
            b.setBill(can);
            b.copy(nB);
            b.invertValue(nB);

            if (can.getBillType() == BillType.PharmacyGrnBill || can.getBillType() == BillType.PharmacyGrnReturn) {
                b.setReferanceBillItem(nB.getReferanceBillItem());
            } else {
                b.setReferanceBillItem(nB);
            }

            b.setCreatedAt(new Date());
            b.setCreater(getSessionController().getLoggedUser());

            PharmaceuticalBillItem ph = new PharmaceuticalBillItem();
            ph.copy(nB.getPharmaceuticalBillItem());
            ph.invertValue(nB.getPharmaceuticalBillItem());

            if (ph.getId() == null) {
                getPharmaceuticalBillItemFacade().create(ph);
            }

            b.setPharmaceuticalBillItem(ph);

            if (b.getId() == null) {
                getBillItemFacede().create(b);
            }

            ph.setBillItem(b);
            getPharmaceuticalBillItemFacade().edit(ph);

            //    updateRemainingQty(nB);
            //  b.setPharmaceuticalBillItem(b.getReferanceBillItem().getPharmaceuticalBillItem());
            double qty = ph.getFreeQtyInUnit() + ph.getQtyInUnit();
            //System.err.println("Updating QTY " + qty);
            getPharmacyBean().addToStock(ph.getStock(),
                    Math.abs(qty),
                    ph, getSessionController().getDepartment());

            getBillItemFacede().edit(b);

            can.getBillItems().add(b);
        }

        getBillFacade().edit(can);
    }

    private void pharmacyCancelBillItemsAddStock(CancelledBill can, Payment p) {
        for (BillItem nB : getBill().getBillItems()) {
            BillItem b = new BillItem();
            b.setBill(can);
            b.copy(nB);
            b.invertValue(nB);

            if (can.getBillType() == BillType.PharmacyGrnBill || can.getBillType() == BillType.PharmacyGrnReturn) {
                b.setReferanceBillItem(nB.getReferanceBillItem());
            } else {
                b.setReferanceBillItem(nB);
            }

            b.setCreatedAt(new Date());
            b.setCreater(getSessionController().getLoggedUser());

            PharmaceuticalBillItem ph = new PharmaceuticalBillItem();
            ph.copy(nB.getPharmaceuticalBillItem());
            ph.invertValue(nB.getPharmaceuticalBillItem());

            if (ph.getId() == null) {
                getPharmaceuticalBillItemFacade().create(ph);
            }

            b.setPharmaceuticalBillItem(ph);

            if (b.getId() == null) {
                getBillItemFacede().create(b);
            }

            ph.setBillItem(b);
            getPharmaceuticalBillItemFacade().edit(ph);

            //    updateRemainingQty(nB);
            //  b.setPharmaceuticalBillItem(b.getReferanceBillItem().getPharmaceuticalBillItem());
            double qty = ph.getFreeQtyInUnit() + ph.getQtyInUnit();
            //System.err.println("Updating QTY " + qty);
            getPharmacyBean().addToStock(ph.getStock(),
                    Math.abs(qty),
                    ph, getSessionController().getDepartment());

            getBillItemFacede().edit(b);
            //get billfees from using cancel billItem
            String sql = "Select bf From BillFee bf where bf.retired=false and bf.billItem.id=" + nB.getId();
            List<BillFee> tmp = getBillFeeFacade().findByJpql(sql);
            cancelBillFee(can, b, tmp);

            //create BillFeePayments For cancel
            sql = "Select bf From BillFee bf where bf.retired=false and bf.billItem.id=" + b.getId();
            List<BillFee> tmpC = getBillFeeFacade().findByJpql(sql);
//            calculateBillfeePaymentsForCancelRefundBill(tmpC, p);
            //

            can.getBillItems().add(b);
        }

        getBillFacade().edit(can);
    }

    private void pharmacyCancelBillItemsReduceStock(CancelledBill can) {
        for (BillItem nB : getBill().getBillItems()) {
            BillItem b = new BillItem();
            b.setBill(can);
            b.copy(nB);
            b.invertValue(nB);

            if (can.getBillType() == BillType.PharmacyGrnBill || can.getBillType() == BillType.PharmacyGrnReturn) {
                b.setReferanceBillItem(nB.getReferanceBillItem());
            } else {
                b.setReferanceBillItem(nB);
            }

            b.setCreatedAt(new Date());
            b.setCreater(getSessionController().getLoggedUser());

            PharmaceuticalBillItem ph = new PharmaceuticalBillItem();
            ph.copy(nB.getPharmaceuticalBillItem());
            ph.invertValue(nB.getPharmaceuticalBillItem());

            getPharmaceuticalBillItemFacade().create(ph);

            b.setPharmaceuticalBillItem(ph);

            if (b.getId() == null) {
                getBillItemFacede().create(b);
            }

            ph.setBillItem(b);
            getPharmaceuticalBillItemFacade().edit(ph);

            //    updateRemainingQty(nB);
            //  b.setPharmaceuticalBillItem(b.getReferanceBillItem().getPharmaceuticalBillItem());
            double qty = ph.getFreeQtyInUnit() + ph.getQtyInUnit();
            //System.err.println("Updating QTY " + qty);
            boolean returnFlag = getPharmacyBean().deductFromStock(ph.getStock(), Math.abs(qty), ph, getSessionController().getDepartment());

            if (!returnFlag) {
                b.setTmpQty(0);
                getPharmaceuticalBillItemFacade().edit(b.getPharmaceuticalBillItem());
            }

            getBillItemFacede().edit(b);

            can.getBillItems().add(b);
        }

        getBillFacade().edit(can);
    }

    private void pharmacyCancelBillItemsReduceStock(CancelledBill cancellationBill, Payment p) {
        for (BillItem originalBillItem : getBill().getBillItems()) {
            BillItem newlyCreatedBillItemForCancelBill = new BillItem();
            newlyCreatedBillItemForCancelBill.setBill(cancellationBill);
            newlyCreatedBillItemForCancelBill.copy(originalBillItem);
            newlyCreatedBillItemForCancelBill.invertValue(originalBillItem);
            calculateCancelledBillItemFinancials(newlyCreatedBillItemForCancelBill, originalBillItem);

            if (cancellationBill.getBillType() == BillType.PharmacyGrnBill || cancellationBill.getBillType() == BillType.PharmacyGrnReturn) {
                newlyCreatedBillItemForCancelBill.setReferanceBillItem(originalBillItem.getReferanceBillItem());
            } else {
                newlyCreatedBillItemForCancelBill.setReferanceBillItem(originalBillItem);
            }

            newlyCreatedBillItemForCancelBill.setCreatedAt(new Date());
            newlyCreatedBillItemForCancelBill.setCreater(getSessionController().getLoggedUser());

            PharmaceuticalBillItem ph = newlyCreatedBillItemForCancelBill.getPharmaceuticalBillItem();
            ph.copy(originalBillItem.getPharmaceuticalBillItem());
            ph.invertValue(originalBillItem.getPharmaceuticalBillItem());

            // ROBUSTNESS FIX for Issue #18041: Explicitly calculate stock values as NEGATIVE
            // Following the proven pattern from DirectPurchaseReturnWorkflowController (lines 2410-2412)
            double totalQtyInUnits = Math.abs(ph.getQty() + ph.getFreeQty());
            double purchaseRatePerUnit = ph.getPurchaseRate();
            double costRatePerUnit = ph.getCostRate();
            double retailRatePerUnit = ph.getRetailRate();

            ph.setPurchaseValue(-Math.abs(totalQtyInUnits * purchaseRatePerUnit));
            ph.setCostValue(-Math.abs(totalQtyInUnits * costRatePerUnit));
            ph.setRetailValue(-Math.abs(totalQtyInUnits * retailRatePerUnit));

//            getPharmaceuticalBillItemFacade().create(ph);
            newlyCreatedBillItemForCancelBill.setPharmaceuticalBillItem(ph);

            ph.setBillItem(newlyCreatedBillItemForCancelBill);
//            getPharmaceuticalBillItemFacade().edit(ph);

            if (newlyCreatedBillItemForCancelBill.getId() == null) {
                getBillItemFacade().create(newlyCreatedBillItemForCancelBill);
            } else {
                getBillItemFacade().edit(newlyCreatedBillItemForCancelBill);
            }

            //    updateRemainingQty(nB);
            //  b.setPharmaceuticalBillItem(b.getReferanceBillItem().getPharmaceuticalBillItem());
            double qty = ph.getFreeQtyInUnit() + ph.getQtyInUnit();
            //System.err.println("Updating QTY " + qty);
            boolean returnFlag = getPharmacyBean().deductFromStock(ph.getStock(), Math.abs(qty), ph, getSessionController().getDepartment());

            if (!returnFlag) {
                newlyCreatedBillItemForCancelBill.setTmpQty(0);
                getPharmaceuticalBillItemFacade().edit(newlyCreatedBillItemForCancelBill.getPharmaceuticalBillItem());
            }
            //get billfees from using cancel billItem
            String sql = "Select bf From BillFee bf where bf.retired=false and bf.billItem.id=" + originalBillItem.getId();
            List<BillFee> tmp = getBillFeeFacade().findByJpql(sql);
            cancelBillFee(cancellationBill, newlyCreatedBillItemForCancelBill, tmp);

            //create BillFeePayments For cancel
            sql = "Select bf From BillFee bf where bf.retired=false and bf.billItem.id=" + newlyCreatedBillItemForCancelBill.getId();
            List<BillFee> tmpC = getBillFeeFacade().findByJpql(sql);
//            calculateBillfeePaymentsForCancelRefundBill(tmpC, p);
            //
            getBillItemFacede().edit(newlyCreatedBillItemForCancelBill);

            cancellationBill.getBillItems().add(newlyCreatedBillItemForCancelBill);
        }

        getBillFacade().edit(cancellationBill);
    }

    private void pharmacyCancelIssuedItems(CancelledBill can) {
        for (BillItem nB : getBill().getBillItems()) {
            BillItem b = new BillItem();
            b.setBill(can);
            b.copy(nB);
            b.invertValue(nB);

            if (nB.getBillItemFinanceDetails() != null) {
                BillItemFinanceDetails invertedFinanceDetails = new BillItemFinanceDetails();
                invertedFinanceDetails.invertValue(nB.getBillItemFinanceDetails());
                invertedFinanceDetails.setBillItem(b);
                invertedFinanceDetails.setCreatedAt(new Date());
                b.setBillItemFinanceDetails(invertedFinanceDetails);
            }

            b.setReferanceBillItem(nB);

            b.setCreatedAt(new Date());
            b.setCreater(getSessionController().getLoggedUser());

            PharmaceuticalBillItem ph = new PharmaceuticalBillItem();
            ph.copy(nB.getPharmaceuticalBillItem());
            ph.invertValue(nB.getPharmaceuticalBillItem());

            b.setPharmaceuticalBillItem(ph);

            if (b.getId() == null) {
                getBillItemFacede().create(b);
            } else {
                getBillItemFacede().edit(b);
            }

            ph.setBillItem(b);
            getPharmaceuticalBillItemFacade().edit(ph);

            //    updateRemainingQty(nB);
            //  b.setPharmaceuticalBillItem(b.getReferanceBillItem().getPharmaceuticalBillItem());
            double qty = ph.getFreeQtyInUnit() + ph.getQtyInUnit();
            //System.err.println("Updating QTY " + qty);
            boolean returnFlag = getPharmacyBean().deductFromStockWithoutHistory(ph.getStaffStock(), Math.abs(qty), ph, getSessionController().getDepartment());

            if (returnFlag) {
                getPharmacyBean().addToStock(ph.getStock(), Math.abs(qty), ph, getSessionController().getDepartment());
            } else {
                b.setTmpQty(0);
                getPharmaceuticalBillItemFacade().edit(b.getPharmaceuticalBillItem());
            }

            getBillItemFacede().edit(b);

            can.getBillItems().add(b);
        }

        getBillFacade().edit(can);
    }

    private void pharmacyCancelReceivedItems(CancelledBill can) {
        for (BillItem nB : getBill().getBillItems()) {
            BillItem b = new BillItem();
            b.setBill(can);
            b.copy(nB);
            b.invertValue(nB);

            // Handle BillItemFinanceDetails inversion
            if (nB.getBillItemFinanceDetails() != null) {
                BillItemFinanceDetails invertedFinanceDetails = new BillItemFinanceDetails();
                invertedFinanceDetails.invertValue(nB.getBillItemFinanceDetails());
                invertedFinanceDetails.setBillItem(b);
                invertedFinanceDetails.setCreatedAt(new Date());
                b.setBillItemFinanceDetails(invertedFinanceDetails);
            }

            b.setReferanceBillItem(nB);

            b.setCreatedAt(new Date());
            b.setCreater(getSessionController().getLoggedUser());

            PharmaceuticalBillItem ph = new PharmaceuticalBillItem();
            ph.copy(nB.getPharmaceuticalBillItem());
            ph.invertValue(nB.getPharmaceuticalBillItem());

            b.setPharmaceuticalBillItem(ph);

            if (b.getId() == null) {
                getBillItemFacede().create(b);
            } else {
                getBillItemFacede().edit(b);
            }

            ph.setBillItem(b);
            getPharmaceuticalBillItemFacade().edit(ph);

            //    updateRemainingQty(nB);
            //  b.setPharmaceuticalBillItem(b.getReferanceBillItem().getPharmaceuticalBillItem());
            double qty = ph.getFreeQtyInUnit() + ph.getQtyInUnit();
            //System.err.println("Updating QTY " + qty);
            getPharmacyBean().addToStockWithoutHistory(ph.getStaffStock(), Math.abs(qty), ph, getSessionController().getDepartment());

            boolean returnFlag = getPharmacyBean().deductFromStock(ph.getStock(), Math.abs(qty), ph, getSessionController().getDepartment());

            if (!returnFlag) {
                b.setTmpQty(0);
                getPharmaceuticalBillItemFacade().edit(b.getPharmaceuticalBillItem());
            }

            getBillItemFacede().edit(b);

            can.getBillItems().add(b);
        }

        getBillFacade().edit(can);
    }

    private void pharmacyCancelBillItems(CancelledBill can) {
        for (BillItem nB : getBill().getBillItems()) {
            // A removed or zero-qty line stays on the bill as retired (#25621);
            // it was never ordered, so it gets no cancellation line
            if (nB.isRetired()) {
                continue;
            }
            BillItem b = new BillItem();
            b.setBill(can);
            b.copy(nB);
            b.invertValue(nB);

            if (can.getBillType() == BillType.PharmacyGrnBill || can.getBillType() == BillType.PharmacyGrnReturn) {
                b.setReferanceBillItem(nB.getReferanceBillItem());
            } else {
                b.setReferanceBillItem(nB);
            }

            b.setCreatedAt(new Date());
            b.setCreater(getSessionController().getLoggedUser());

            PharmaceuticalBillItem ph = new PharmaceuticalBillItem();
            ph.copy(nB.getPharmaceuticalBillItem());
            ph.invertValue(nB.getPharmaceuticalBillItem());

            // Link both sides and save once with create(); BillItem cascades to the
            // PharmaceuticalBillItem. edit() on a new entity merges a copy and leaves
            // this instance without an id, so every extra save inserted another row (#25625).
            b.setPharmaceuticalBillItem(ph);
            ph.setBillItem(b);

            getBillItemFacede().create(b);

            can.getBillItems().add(b);
        }

        getBillFacade().edit(can);
    }

    private void pharmacyCancelBillItems(CancelledBill can, Payment p) {
        List<Payment> payments = new ArrayList<>();
        payments.add(p);
        pharmacyCancelBillItems(can, payments);
    }

    private void pharmacyCancelBillItems(CancelledBill newlyCreatedCancellingBill, List<Payment> ps) {
        for (BillItem originalBillItem : getBill().getBillItems()) {
            BillItem newlyCreatedReturningItem = new BillItem();
            newlyCreatedReturningItem.copy(originalBillItem);
            newlyCreatedReturningItem.setBill(newlyCreatedCancellingBill);
            newlyCreatedReturningItem.invertValue(originalBillItem);

            // Invert BillItemFinanceDetails for retail sale cancellation
            calculateCancelledRetailSaleBillItemFinancials(newlyCreatedReturningItem, originalBillItem);

            if (newlyCreatedCancellingBill.getBillType() == BillType.PharmacyGrnBill || newlyCreatedCancellingBill.getBillType() == BillType.PharmacyGrnReturn) {
                newlyCreatedReturningItem.setReferanceBillItem(originalBillItem.getReferanceBillItem());
            } else {
                newlyCreatedReturningItem.setReferanceBillItem(originalBillItem);
            }

            newlyCreatedReturningItem.setCreatedAt(new Date());
            newlyCreatedReturningItem.setCreater(getSessionController().getLoggedUser());

            PharmaceuticalBillItem newlyCreatedReturningPharmaceuticalBillItem = new PharmaceuticalBillItem();
            newlyCreatedReturningPharmaceuticalBillItem.copy(originalBillItem.getPharmaceuticalBillItem());
            newlyCreatedReturningPharmaceuticalBillItem.invertValue(originalBillItem.getPharmaceuticalBillItem());

            // No need to create billItem and pharmaceuticalBillItem sepeately as there is a relationship with persistsAll
//            if (newlyCreatedReturningPharmaceuticalBillItem.getId() == null) {
//                getPharmaceuticalBillItemFacade().create(newlyCreatedReturningPharmaceuticalBillItem);
//            }
//
//            newlyCreatedReturningItem.setPharmaceuticalBillItem(newlyCreatedReturningPharmaceuticalBillItem);
//
//            if (newlyCreatedReturningItem.getId() == null) {
//                getBillItemFacede().create(newlyCreatedReturningItem);
//            }
            newlyCreatedReturningItem.setPharmaceuticalBillItem(newlyCreatedReturningPharmaceuticalBillItem);
            newlyCreatedReturningPharmaceuticalBillItem.setBillItem(newlyCreatedReturningItem);

            getBillItemFacede().create(newlyCreatedReturningItem);

            //get billfees from using cancel billItem  >> This feature of BillFee for Bill Items is NOT used in pharmacy related transactions
//            String sql = "Select bf From BillFee bf where bf.retired=false and bf.billItem.id=" + originalBillItem.getId();
//            List<BillFee> tmp = getBillFeeFacade().findByJpql(sql);
//            cancelBillFee(can, newlyCreatedReturningItem, tmp);
            //create BillFeePayments For cancel >> This feature of BillFee for Bill Items is NOT used in pharmacy related transactions
//            sql = "Select bf From BillFee bf where bf.retired=false and bf.billItem.id=" + newlyCreatedReturningItem.getId();
//            List<BillFee> tmpC = getBillFeeFacade().findByJpql(sql);
//            calculateBillfeePaymentsForCancelRefundBill(tmpC, p);
            //
            newlyCreatedCancellingBill.getBillItems().add(newlyCreatedReturningItem);

        }

        getBillFacade().edit(newlyCreatedCancellingBill);
    }

    private void cancelBillFee(Bill can, BillItem bt, List<BillFee> tmp) {
        for (BillFee nB : tmp) {
            BillFee bf = new BillFee();
            bf.setFee(nB.getFee());
            bf.setPatienEncounter(nB.getPatienEncounter());
            bf.setPatient(nB.getPatient());
            bf.setDepartment(nB.getDepartment());
            bf.setInstitution(nB.getInstitution());
            bf.setSpeciality(nB.getSpeciality());
            bf.setStaff(nB.getStaff());

            bf.setBill(can);
            bf.setBillItem(bt);
            bf.setFeeValue(0 - nB.getFeeValue());
            bf.setSettleValue(0 - nB.getSettleValue());

            bf.setCreatedAt(new Date());
            bf.setCreater(getSessionController().getLoggedUser());

            getBillFeeFacade().edit(bf);
        }
    }

//    public void calculateBillfeePaymentsForCancelRefundBill(List<BillFee> billFees, Payment p) {
//        for (BillFee bf : billFees) {
//            setBillFeePaymentAndPayment(bf, p);
//        }
//    }
//    public void setBillFeePaymentAndPayment(BillFee bf, Payment p) {
//        BillFeePayment bfp = new BillFeePayment();
//        bfp.setBillFee(bf);
//        bfp.setAmount(bf.getSettleValue());
//        bfp.setInstitution(p.getBill().getFromInstitution());
//        bfp.setDepartment(p.getBill().getFromDepartment());
//        if (bfp.getDepartment() == null) {
//            bfp.setDepartment(p.getDepartment());
//        }
//        bfp.setCreater(getSessionController().getLoggedUser());
//        bfp.setCreatedAt(new Date());
//        bfp.setPayment(p);
//        getBillFeePaymentFacade().create(bfp);
//    }
    private void pharmacyCancelReturnBillItems(Bill can) {
        for (PharmaceuticalBillItem nB : getPharmacyBillItems()) {
            BillItem b = new BillItem();
            b.setBill(can);
            b.copy(nB.getBillItem());
            b.invertValue(nB.getBillItem());

            b.setReferanceBillItem(nB.getBillItem().getReferanceBillItem());
            b.setCreatedAt(new Date());
            b.setCreater(getSessionController().getLoggedUser());

            PharmaceuticalBillItem ph = new PharmaceuticalBillItem();
            ph.copy(nB);
            ph.invertValue(nB);

            if (ph.getId() == null) {
                getPharmaceuticalBillItemFacade().create(ph);
            }

            b.setPharmaceuticalBillItem(ph);

            if (b.getId() == null) {
                getBillItemFacede().create(b);
            }

            ph.setBillItem(b);
            getPharmaceuticalBillItemFacade().edit(ph);

//            //System.err.println("Updating QTY " + ph.getQtyInUnit());
//            getPharmacyBean().deductFromStock(ph.getStock(), Math.abs(ph.getQtyInUnit()), ph, getSessionController().getDepartment());
//
//            //    updateRemainingQty(nB);
            // if (b.getReferanceBillItem() != null) {
            //    b.setPharmaceuticalBillItem(b.getReferanceBillItem().getPharmaceuticalBillItem());
            //  }
            getBillItemFacede().edit(b);

            can.getBillItems().add(b);
        }

        getBillFacade().edit(can);
    }

    private void pharmacyCancelReturnBillItems(Bill can, Payment p) {
        for (PharmaceuticalBillItem nB : getPharmacyBillItems()) {
            BillItem b = new BillItem();
            b.setBill(can);
            b.copy(nB.getBillItem());
            b.invertValue(nB.getBillItem());

            b.setReferanceBillItem(nB.getBillItem().getReferanceBillItem());
            b.setCreatedAt(new Date());
            b.setCreater(getSessionController().getLoggedUser());

            PharmaceuticalBillItem ph = new PharmaceuticalBillItem();
            ph.copy(nB);
            ph.invertValue(nB);

            if (ph.getId() == null) {
                getPharmaceuticalBillItemFacade().create(ph);
            }

            // create, not edit: edit() merges a copy and leaves b without an id, so each later
            // edit of b (or of ph/can, which point to it) inserted another BillItem row (#25200).
            // Saved before b points to ph, so the cascade does not try to insert ph a second time.
            if (b.getId() == null) {
                getBillItemFacede().create(b);
            }

            b.setPharmaceuticalBillItem(ph);
            ph.setBillItem(b);
            getPharmaceuticalBillItemFacade().edit(ph);

            //get billfees from using cancel billItem
            String sql = "Select bf From BillFee bf where bf.retired=false and bf.billItem.id=" + nB.getBillItem().getId();
            List<BillFee> tmp = getBillFeeFacade().findByJpql(sql);
            cancelBillFee(can, b, tmp);

            //create BillFeePayments For cancel
            sql = "Select bf From BillFee bf where bf.retired=false and bf.billItem.id=" + b.getId();
            List<BillFee> tmpC = getBillFeeFacade().findByJpql(sql);
//            calculateBillfeePaymentsForCancelRefundBill(tmpC, p);
            //

//            //System.err.println("Updating QTY " + ph.getQtyInUnit());
//            getPharmacyBean().deductFromStock(ph.getStock(), Math.abs(ph.getQtyInUnit()), ph, getSessionController().getDepartment());
//
//            //    updateRemainingQty(nB);
            // if (b.getReferanceBillItem() != null) {
            //    b.setPharmaceuticalBillItem(b.getReferanceBillItem().getPharmaceuticalBillItem());
            //  }
            getBillItemFacede().edit(b);

            can.getBillItems().add(b);
        }

        getBillFacade().edit(can);
    }

    private void pharmacyCancelReturnBillItemsWithReducingStock(Bill can) {
        for (PharmaceuticalBillItem nB : getPharmacyBillItems()) {
            BillItem b = new BillItem();
            b.setBill(can);
            b.copy(nB.getBillItem());
            b.invertValue(nB.getBillItem());
            b.setTransBillItem(nB.getBillItem());
            b.setReferanceBillItem(nB.getBillItem().getReferanceBillItem());
            b.setCreatedAt(new Date());
            b.setCreater(getSessionController().getLoggedUser());

            PharmaceuticalBillItem ph = new PharmaceuticalBillItem();
            ph.copy(nB);
            ph.invertValue(nB);

            if (ph.getId() == null) {
                getPharmaceuticalBillItemFacade().create(ph);
            }

            // create, not edit: edit() merges a copy and leaves b without an id, so each later
            // edit of b (or of ph/can, which point to it) inserted another BillItem row (#25200).
            // Saved before b points to ph, so the cascade does not try to insert ph a second time.
            if (b.getId() == null) {
                getBillItemFacede().create(b);
            }

            b.setPharmaceuticalBillItem(ph);
            ph.setBillItem(b);
            getPharmaceuticalBillItemFacade().edit(ph);

            //System.err.println("Updating QTY " + ph.getQtyInUnit());
            boolean returnFlag = getPharmacyBean().deductFromStock(ph.getStock(), Math.abs(ph.getQtyInUnit()), ph, getSessionController().getDepartment());

            if (!returnFlag) {
                b.setTmpQty(0);
                getPharmaceuticalBillItemFacade().edit(b.getPharmaceuticalBillItem());
            }

//
//            //    updateRemainingQty(nB);
            // if (b.getReferanceBillItem() != null) {
            //    b.setPharmaceuticalBillItem(b.getReferanceBillItem().getPharmaceuticalBillItem());
            //  }
            getBillItemFacede().edit(b);

            can.getBillItems().add(b);
        }

        getBillFacade().edit(can);
    }

//    private void pharmacyCancelReturnBillItems(Bill can) {
//        for (PharmaceuticalBillItem nB : getPharmacyBillItems()) {
//            BillItem b = new BillItem();
//            b.setBill(can);
//            b.copy(nB.getBillItem());
//            b.invertAndAssignValuesFromOtherBill(nB.getBillItem());
//
//            b.setReferanceBillItem(nB.getBillItem().getReferanceBillItem());
//            b.setCreatedAt(new Date());
//            b.setCreater(getSessionController().getLoggedUser());
//
//            PharmaceuticalBillItem ph = new PharmaceuticalBillItem();
//            ph.copy(nB);
//            ph.invertAndAssignValuesFromOtherBill(nB);
//
//            getPharmaceuticalBillItemFacade().create(ph);
//
//            b.setPharmaceuticalBillItem(ph);
//            getBillItemFacede().create(b);
//
//            ph.setBillItem(b);
//            getPharmaceuticalBillItemFacade().edit(ph);
//
//            getBillItemFacede().edit(b);
//
//            can.getBillItems().add(b);
//        }
//
//        getBillFacade().edit(can);
//    }
    @EJB
    private ItemBatchFacade itemBatchFacade;
    @EJB
    CashTransactionBean cashTransactionBean;

    public LazyDataModel<Bill> getLazyBills() {
        return lazyBills;
    }

    public void setLazyBills(LazyDataModel<Bill> lazyBills) {
        this.lazyBills = lazyBills;
    }

    public CashTransactionBean getCashTransactionBean() {
        return cashTransactionBean;
    }

    public void setCashTransactionBean(CashTransactionBean cashTransactionBean) {
        this.cashTransactionBean = cashTransactionBean;
    }

    public void pharmacyRetailCancelBill() {
        if (com.divudi.core.util.CancellationBillCheck.refuse(getBill())) {
            return;
        }
        String openClaimMessage = creditCompanyClaimService.openClaimRefusal(getBill());
        if (openClaimMessage != null) {
            JsfUtil.addErrorMessage(openClaimMessage);
            return;
        }
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {
            if (pharmacyErrorCheck()) {
                return;
            }

            CancelledBill cb = pharmacyCreateCancelBill();

            cb.setDeptId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), cb.getBillType(), BillClassType.CancelledBill, BillNumberSuffix.SALCAN));
            cb.setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), cb.getBillType(), BillClassType.CancelledBill, BillNumberSuffix.SALCAN));

            if (cb.getId() == null) {
                getBillFacade().create(cb);
            }

            //for Payment,billFee and BillFeepayment
            Payment p = pharmacySaleController.createPayment(cb, paymentMethod);
            drawerController.updateDrawerForOuts(p);
            pharmacyCancelBillItems(cb, p);

            getBill().setCancelled(true);
            getBill().setCancelledBill(cb);
            getBillFacade().edit(getBill());

            if (getBill().getReferenceBill() != null) {
                getBill().getReferenceBill().setCancelled(true);
                getBill().getReferenceBill().setReferenceBill(null);
                getBillFacade().edit(getBill().getReferenceBill());
            }

            WebUser wb = getCashTransactionBean().saveBillCashOutTransaction(cb, getSessionController().getLoggedUser());
            getSessionController().setLoggedUser(wb);
            JsfUtil.addSuccessMessage("Cancelled");

            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    private boolean checkDepartment(Bill bill) {
        if (bill == null) {
            JsfUtil.addErrorMessage("Bill Null");
            return true;

        }

        if (bill.getDepartment() == null) {
            JsfUtil.addErrorMessage("Bill Department Null");
            return true;
        }

        if (!Objects.equals(bill.getDepartment(), getSessionController().getDepartment())) {
            JsfUtil.addErrorMessage("Billed Department Is Defferent than Logged Department");
            return true;
        }

        return false;
    }

    @Inject
    ConfigOptionApplicationController configOptionApplicationController;

    private boolean cancellationStarted;

    /**
     * Reads the id of the bill that the submitting cancel page shows. The page
     * sends it as the request parameter "shownBillId". Returns null when the
     * parameter is missing or is not a number.
     */
    private Long shownBillIdFromRequest() {
        javax.faces.context.FacesContext facesContext = javax.faces.context.FacesContext.getCurrentInstance();
        if (facesContext == null) {
            return null;
        }
        return com.divudi.core.util.ShownBillCheck.parseShownBillId(
                facesContext.getExternalContext().getRequestParameterMap().get("shownBillId"));
    }

    /** Page that a refused retail sale cancel goes to (#27030). */
    static final String RETAIL_CANCEL_REFUSED_OUTCOME
            = "/pharmacy/pharmacy_search_sale_bill?faces-redirect=true";

    /** Page that a refused inpatient issue cancel goes to (#27030). */
    static final String BHT_ISSUE_CANCEL_REFUSED_OUTCOME
            = "/inward/pharmacy_search_sale_bill_bht?faces-redirect=true";

    /**
     * Refuses the action when the submitting cancel page shows a bill that is
     * not the session bill. On a refusal, puts back the stored comment into
     * the session bill (the old page wrote its own into it), keeps the same
     * bill object, and sends the old page to a search page: if it rendered
     * again, it would show the session bill and act on it (#27030).
     *
     * @return the outcome to return when the action must stop, else null
     */
    private String refuseIfPageShowsOtherBill(String refusedOutcome) {
        if (!com.divudi.core.util.ShownBillCheck.refuse(shownBillIdFromRequest(), getBill())) {
            return null;
        }
        if (bill != null && bill.getId() != null) {
            com.divudi.core.util.ShownBillCheck.restoreStoredValues(bill, getBillFacade().findWithoutCache(bill.getId()));
        }
        keepMessagesOverRedirect();
        return refusedOutcome;
    }

    private void keepMessagesOverRedirect() {
        javax.faces.context.FacesContext facesContext = javax.faces.context.FacesContext.getCurrentInstance();
        if (facesContext != null) {
            facesContext.getExternalContext().getFlash().setKeepMessages(true);
        }
    }

    public String pharmacyRetailCancelBillWithStock() throws ParseException {
        String refusedOutcome = refuseIfPageShowsOtherBill(RETAIL_CANCEL_REFUSED_OUTCOME);
        if (refusedOutcome != null) {
            paymentMethod = bill == null ? null : bill.getPaymentMethod();
            return refusedOutcome;
        }
        pharmacyRetailCancelBillWithStockChecked();
        return null;
    }

    private void pharmacyRetailCancelBillWithStockChecked() throws ParseException {
        if (com.divudi.core.util.CancellationBillCheck.refuse(getBill())) {
            return;
        }
        String openClaimMessage = creditCompanyClaimService.openClaimRefusal(getBill());
        if (openClaimMessage != null) {
            JsfUtil.addErrorMessage(openClaimMessage);
            return;
        }
        if (cancellationStarted) {
            JsfUtil.addErrorMessage("Cancellation already started");
            return;
        }
        cancellationStarted = true;

        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {
            if (pharmacyErrorCheck()) {
                cancellationStarted = false;
                return;
            }

            if (getBill().getReferenceBill() == null) {
                cancellationStarted = false;
                return;
            }
            if (!webUserController.hasPrivilege("Admin")) {
                if (configOptionApplicationController.getBooleanValueByKey("Settled pharmacy bills can be cancelled only within settled day.", false)) {
                    SimpleDateFormat formatter = new SimpleDateFormat("yyyy/MM/dd");
                    Date createdDate = formatter.parse(formatter.format(getBill().getCreatedAt()));
                    Date today = formatter.parse(formatter.format(new Date()));
                    if (!createdDate.equals(today)) {
                        JsfUtil.addErrorMessage("Settled bills cancelled can be done only within settled day.");
                        cancellationStarted = false;
                        return;
                    }

                }
            }

            if (getBill().getReferenceBill().getBillType() != BillType.PharmacyPre && getBill().getReferenceBill().getBillType() != BillType.PharmacyWholesalePre) {
                cancellationStarted = false;
                return;
            }

            if (checkDepartment(getBill())) {
                cancellationStarted = false;
                return;
            }

            Bill newlyCreatedRetailSaleCancellationBillPre = getPharmacyBean().createPreBillForRetailSaleCancellation(getBill().getReferenceBill(), getSessionController().getLoggedUser(), getSessionController().getDepartment());

            CancelledBill newlyCreatedRetailSaleCancellationBill = createPharmacyRetailSaleCancellationBill(getBill());

            // Handle Department ID generation
            String deptId;
            if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Cancel - Prefix + Department Code + Institution Code + Year + Yearly Number", false)) {
                deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixDeptInsYearCount(
                        getSessionController().getDepartment(), BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED);
            } else if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Cancel - Prefix + Institution Code + Department Code + Year + Yearly Number", false)) {
                deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixInsDeptYearCount(
                        getSessionController().getDepartment(), BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED);
            } else if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Cancel - Prefix + Institution Code + Year + Yearly Number", false)) {
                deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(
                        getSessionController().getDepartment(), BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED);
            } else {
                // Use existing method for backward compatibility
                deptId = getBillNumberBean().departmentBillNumberGeneratorYearly(getSessionController().getDepartment(), BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED);
            }

            // Handle Institution ID generation
            String insId;
            if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Cancel - Prefix + Institution Code + Year + Yearly Number", false)) {
                insId = deptId; // Same number as deptId: do not consume the yearly counter twice
            } else {
                // Use existing method for backward compatibility
                insId = deptId;
            }

            newlyCreatedRetailSaleCancellationBill.setDeptId(deptId);
            newlyCreatedRetailSaleCancellationBill.setInsId(insId);

            if (newlyCreatedRetailSaleCancellationBill.getId() == null) {
                getBillFacade().create(newlyCreatedRetailSaleCancellationBill);
            }

            //for Payment,billFee and BillFeepayment
            List<Payment> newlyCreatedCancellationPayments = pharmacySaleController.createPaymentForRetailSaleCancellation(newlyCreatedRetailSaleCancellationBill, paymentMethod);
            drawerController.updateDrawerForOuts(newlyCreatedCancellationPayments);
            pharmacyCancelBillItems(newlyCreatedRetailSaleCancellationBill, newlyCreatedCancellationPayments);

            // Calculate and set BillFinanceDetails for retail sale cancellation
            calculateCancelledRetailSaleFinancials(newlyCreatedRetailSaleCancellationBill, getBill());
            saveNewFinanceDetailsFirst(newlyCreatedRetailSaleCancellationBill);
            getBillFacade().edit(newlyCreatedRetailSaleCancellationBill);

            getBill().setCancelled(true);
            getBill().setCancelledBill(newlyCreatedRetailSaleCancellationBill);
            getBillFacade().edit(getBill());

            newlyCreatedRetailSaleCancellationBillPre.setReferenceBill(getBill());
            getBillFacade().edit(newlyCreatedRetailSaleCancellationBillPre);

            JsfUtil.addSuccessMessage("Cancelled");
            if (getBill().getPaymentMethod() == PaymentMethod.Credit
                    || (getBill().getPaymentMethod() == PaymentMethod.Staff
                    && paymentMethod == PaymentMethod.Staff)) {
                // Staff credit too (#25339), only when the cancellation itself
                // is by Staff; a Cash cancellation already refunds the cash.
                if (getBill().getToStaff() != null) {
                    getStaffBean().updateStaffCredit(getBill().getToStaff(), 0 - getBill().getNetTotal());
                    JsfUtil.addSuccessMessage("Staff Credit Updated");
                    newlyCreatedRetailSaleCancellationBill.setFromStaff(getBill().getToStaff());
                    getBillFacade().edit(newlyCreatedRetailSaleCancellationBill);
                }
            }
            if (getBill().getPaymentMethod() == PaymentMethod.Staff_Welfare) {
                if (getBill().getToStaff() != null) {
                    getStaffBean().updateStaffWelfare(getBill().getToStaff(), 0 - getBill().getNetTotal());
                    JsfUtil.addSuccessMessage("Staff Welfare Updated");
                    newlyCreatedRetailSaleCancellationBill.setFromStaff(getBill().getToStaff());
                    getBillFacade().edit(newlyCreatedRetailSaleCancellationBill);
                }
            }

            printPreview = true;
            cancellationStarted = false;

        } else {
            cancellationStarted = false;
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    public void pharmacyRetailCancelBillWithStock(Bill cbill) {
        setBill(cbill);
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {
            if (pharmacyErrorCheck()) {
                return;
            }

            if (getBill().getBillType() != BillType.PharmacyPre && getBill().getBillType() != BillType.PharmacyWholesalePre) {
                return;
            }

//            if (calculateNumberOfBillsPerOrder(getBill().getReferenceBill())) {
//                return;
//            } before
            if (checkDepartment(getBill())) {
                return;
            }
            getPharmacyBean().reAddToStock(getBill(), getSessionController().getLoggedUser(), getSessionController().getDepartment(), BillNumberSuffix.PRECAN);
            getBill().setCancelled(true);
            getBill().setCancelledBill(null);
            getBillFacade().edit(getBill());

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    public void savePreComponent(Bill cbill) {
        setBill(cbill);
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {
            if (pharmacyErrorCheck()) {
                return;
            }

            if (getBill().getBillType() != BillType.PharmacyPre && getBill().getBillType() != BillType.PharmacyWholesalePre) {
                return;
            }

            if (checkDepartment(getBill())) {
                return;
            }
            for (BillItem i : getBill().getBillItems()) {
                i.getPharmaceuticalBillItem().setQty(i.getQty());
                if (i.getPharmaceuticalBillItem().getQty() == 0.0) {
                    continue;
                }

                i.setCreatedAt(Calendar.getInstance().getTime());
                i.setCreater(getSessionController().getLoggedUser());
                //   i.getBillItem().setQty(i.getPharmaceuticalBillItem().getQty());
                double value = i.getNetRate() * i.getQty();
                i.setGrossValue(0 - value);
                i.setNetValue(0 - value);

                PharmaceuticalBillItem tmpPh = i.getPharmaceuticalBillItem();
                i.setPharmaceuticalBillItem(null);
                getBillItemFacade().create(i);

                tmpPh.setBillItem(i);
                getPharmaceuticalBillItemFacade().create(tmpPh);

                i.setPharmaceuticalBillItem(tmpPh);
                getBillItemFacade().edit(i);
                //   getPharmaceuticalBillItemFacade().edit(i.getPharmaceuticalBillItem());
                //   getPharmaceuticalBillItemFacade().edit(i.getPharmaceuticalBillItem());
                //   getPharmaceuticalBillItemFacade().edit(i.getPharmaceuticalBillItem());
                getPharmacyBean().addToStock(tmpPh.getStock(), Math.abs(tmpPh.getQtyInUnit()), tmpPh, getSessionController().getDepartment());

                //   i.getBillItem().getTmpReferenceBillItem().getPharmaceuticalBillItem().setRemainingQty(i.getRemainingQty() - i.getQty());
                //   getPharmaceuticalBillItemFacade().edit(i.getBillItem().getTmpReferenceBillItem().getPharmaceuticalBillItem());
                //      updateRemainingQty(i);
            }

        }

    }

    private static final String WARD_ALREADY_RECEIVED_MESSAGE = "The ward has already received this issue. Return it instead.";

    /**
     * True when the bill is an issue made against a ward request and the ward has
     * accepted it (a non-cancelled ACCEPT_ISSUED_MEDICINE_INWARD bill references it).
     * Such an issue can no longer be cancelled; it has to be returned (#25508).
     */
    public boolean isIssueAcceptedByWard(Bill issue) {
        if (issue == null || issue.getId() == null
                || issue.getBillTypeAtomic() != BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD) {
            return false;
        }
        String jpql = "SELECT count(r) FROM Bill r WHERE r.backwardReferenceBill.id = :issueId "
                + "AND r.billTypeAtomic = :acceptBta AND r.cancelled = false";
        Map<String, Object> params = new HashMap<>();
        params.put("issueId", issue.getId());
        params.put("acceptBta", BillTypeAtomic.ACCEPT_ISSUED_MEDICINE_INWARD);
        Long count = getBillFacade().findLongByJpql(jpql, params);
        return count != null && count > 0;
    }

    public boolean isCurrentBillIssueAcceptedByWard() {
        return isIssueAcceptedByWard(getBill());
    }

    /**
     * One lock per issue bill, shared by every session, so a double click or a
     * second user cannot cancel the same inward issue twice (#25530 follow-up).
     */
    private static final ConcurrentHashMap<Long, ReentrantLock> ISSUE_CANCEL_LOCKS = new ConcurrentHashMap<>();

    private static final String ISSUE_ALREADY_CANCELLED_MESSAGE
            = "This issue was already cancelled, possibly by another user. It was not cancelled again.";

    /**
     * Runs one inward issue cancel under that bill's lock, after re-reading the
     * bill from the database: a cancelled bill is refused before any stock is
     * moved. Facade calls inside still commit on their own.
     *
     * @param billId the id of the bill that the submitted page shows, read once
     * by the caller: the same login can open another bill at any time
     * @return true when the session holds a different bill, so nothing was done
     * and the submitting page must not render again
     */
    private boolean cancelIssueToBhtOnce(Long billId, Consumer<Bill> cancel) {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Found");
            return false;
        }
        ReentrantLock lock = ISSUE_CANCEL_LOCKS.computeIfAbsent(billId, k -> new ReentrantLock());
        lock.lock();
        try {
            final Bill pageBill = getBill();
            if (com.divudi.core.util.ShownBillCheck.refuse(billId, pageBill)) {
                return true;
            }
            Bill fresh = getBillFacade().findWithoutCache(billId);
            if (fresh == null) {
                JsfUtil.addErrorMessage("No Bill Found");
                return false;
            }
            if (fresh.isCancelled() || fresh.getCancelledBill() != null) {
                // Show the page as cancelled; nothing is saved.
                pageBill.setCancelled(true);
                JsfUtil.addErrorMessage(ISSUE_ALREADY_CANCELLED_MESSAGE);
                return false;
            }
            // Cancel the database copy, not the page's. The action gets this
            // reference and must not read getBill(): the same login can open
            // another bill while it runs. The page shows the result, so the
            // field is set too, directly; setBill() would run recreateModel().
            bill = fresh;
            cancel.accept(fresh);
            return false;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Once-only issue cancel that keeps the reason typed on the cancel page. The
     * reason sits on the page's bill, and the once-only claim swaps that bill
     * for the database copy, so it is read first (#27290). The page edits only
     * the part of the comments before any data correction record.
     *
     * @param shownBillId the id of the bill that the submitted page shows
     * @return true when the session holds a different bill, so nothing was done
     */
    boolean cancelIssueToBhtOnceWithTypedReason(Long shownBillId, BiConsumer<Bill, String> cancel) {
        // One reference for the check, the id and the text: all must be of the same bill.
        final Bill typedPage = getBill();
        if (com.divudi.core.util.ShownBillCheck.refuse(shownBillId, typedPage)) {
            return true;
        }
        final Long typedBillId = typedPage == null ? null : typedPage.getId();
        final String typedComments = typedPage == null ? null : typedPage.getDiscountCommentText();
        try {
            return cancelIssueToBhtOnce(typedBillId, issue -> cancel.accept(issue, typedComments));
        } finally {
            if (!printPreview && getBill() != null && typedBillId != null && typedBillId.equals(getBill().getId())) {
                // The cancel did not happen and the page bill may now be the database
                // copy: put the typed reason back so a resubmit does not use the stored comment.
                getBill().setDiscountCommentText(typedComments);
            }
        }
    }

    /**
     * Writes the typed cancel reason to the cancelled bill, the field that the
     * pharmacy retail sale cancel saves it in. A data correction record in that
     * field is kept. A blank reason keeps the stored comment.
     */
    static void applyTypedCancelReason(Bill cancelledBill, String typedComments) {
        if (typedComments != null && !typedComments.trim().isEmpty()) {
            cancelledBill.setDiscountCommentText(typedComments);
        }
    }

    public String cancelPharmacyDirectIssueToBht() {
        if (!webUserController.hasPrivilege(Privileges.PharmacySaleCancel.toString())) {
            JsfUtil.addErrorMessage("You do not have the privilege to cancel a pharmacy BHT issue");
            return null;
        }
        String refusedOutcome = refuseIfPageShowsOtherBill(BHT_ISSUE_CANCEL_REFUSED_OUTCOME);
        if (refusedOutcome != null) {
            return refusedOutcome;
        }
        if (com.divudi.core.util.CancellationBillCheck.refuse(getBill())) {
            return null;
        }
        if (cancelIssueToBhtOnceWithTypedReason(shownBillIdFromRequest(), this::cancelPharmacyDirectIssueToBhtUnderLock)) {
            keepMessagesOverRedirect();
            return BHT_ISSUE_CANCEL_REFUSED_OUTCOME;
        }
        return null;
    }

    private void cancelPharmacyDirectIssueToBhtUnderLock(Bill issue, String typedComments) {
        if (issue.getBillType() != BillType.PharmacyBhtPre) {
            return;
        }
        if (isIssueAcceptedByWard(issue)) {
            JsfUtil.addErrorMessage(WARD_ALREADY_RECEIVED_MESSAGE);
            return;
        }
        if (issue.getPatientEncounter().isPaymentFinalized()) {
            JsfUtil.addErrorMessage("This Bill Already Discharged");
            return;
        }
        if (issue.getCheckedBy() != null) {
            JsfUtil.addErrorMessage("Checked Bill. Can not cancel");
            return;
        }
        if (issue.checkActiveReturnBhtIssueBills()) {
            JsfUtil.addErrorMessage("There some return Bill for this please cancel that bills first");
            return;
        }
        if (checkDepartment(issue)) {
            return;
        }
        // Discharge medicine issues and issues against a ward request cancel to their own atomic;
        // all other inward direct issues to the regular one.
        BillTypeAtomic cancellationAtomic;
        if (issue.getBillTypeAtomic() == BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE) {
            cancellationAtomic = BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE_CANCELLATION;
        } else if (issue.getBillTypeAtomic() == BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD) {
            cancellationAtomic = BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_CANCELLATION;
        } else {
            cancellationAtomic = BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_CANCELLATION;
        }
        // Bills settled through InpatientDirectIssueNativeSqlService write their real netTotal
        // and BillItem rows via native SQL after this session-scoped bean's `bill` reference was
        // already populated from an earlier (now stale) query, so that reference can still show
        // netTotal=0 and an empty item list even though the database row is correct. Bypassing the
        // cache guarantees the reversal is built from the real billed amount (#22599).
        Bill billToCancel = getBillFacade().findWithoutCache(issue.getId());
        if (billToCancel.getBillTypeAtomic() == BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD) {
            // The issue moved the quantity to the porter's staff stock; take it back out
            // before the department stock is restored, and stop if that fails (#25525).
            String porterShortfall = getPharmacyBean().porterStockShortfallForIssueCancellation(billToCancel);
            if (porterShortfall != null) {
                JsfUtil.addErrorMessage(porterShortfall);
                return;
            }
            if (!getPharmacyBean().deductPorterStockForIssueCancellation(billToCancel)) {
                JsfUtil.addErrorMessage("Cannot cancel: the porter's stock changed while cancelling. Nothing was changed; please try again.");
                return;
            }
        }
        String deptId = billNumberBean.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), cancellationAtomic);
        Bill originalForwardReferenceBill = billToCancel.getForwardReferenceBill();
        Bill newlyCreatedCancellationBill = getPharmacyBean().reAddToStock(billToCancel, getSessionController().getLoggedUser(), getSessionController().getDepartment(), BillNumberSuffix.PHISSCAN);
        newlyCreatedCancellationBill.setForwardReferenceBill(originalForwardReferenceBill);
        newlyCreatedCancellationBill.setBillTypeAtomic(cancellationAtomic);
        newlyCreatedCancellationBill.setDeptId(deptId);
        newlyCreatedCancellationBill.setReferenceBill(billToCancel);
        getBillFacade().edit(newlyCreatedCancellationBill);
        // REMOVED: Finance details already correctly created by reAddToStock() method
        // Fixes #18144 - This redundant call was overwriting correct positive values with incorrect negative values
        // billService.createBillFinancialDetailsForPharmacyBill(newlyCreatedCancellationBill);

        // Merge through billToCancel (not a stale reference): its billItems collection is
        // empty on the stale reference, and Bill.billItems cascades ALL/orphanRemoval, so
        // merging the stale bill here would delete the original BillItem rows the reversal
        // above just linked to via referanceBillItem_ID.
        billToCancel.setCancelled(true);
        billToCancel.setCancelledBill(newlyCreatedCancellationBill);
        applyTypedCancelReason(billToCancel, typedComments);
        getBillFacade().edit(billToCancel);
        setBill(billToCancel);
        // The cancel moved the original off the surgery header: recompute it from the captured link.
        billBean.refreshSurgeryHeaderAfterChildChange(originalForwardReferenceBill);
        if (billToCancel.getBillTypeAtomic() == BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD
                && billToCancel.getReferenceBill() != null) {
            reopenPharmacyRequestAfterIssueCancellation(billToCancel.getReferenceBill());
        }
        JsfUtil.addSuccessMessage("Cancelled");

        printPreview = true;

    }

    public String reversePharmacyDirectIssueToBht() {
        if (!webUserController.hasPrivilege(Privileges.ReversePharmacyBhtIssue.toString())) {
            JsfUtil.addErrorMessage("You do not have the privilege to reverse a pharmacy BHT issue");
            return null;
        }
        String refusedOutcome = refuseIfPageShowsOtherBill(BHT_ISSUE_CANCEL_REFUSED_OUTCOME);
        if (refusedOutcome != null) {
            return refusedOutcome;
        }
        // Same once-only claim as the BHT issue cancel: a concurrent reverse or
        // cancel of this bill waits, then finds it cancelled.
        if (cancelIssueToBhtOnceWithTypedReason(shownBillIdFromRequest(), this::reversePharmacyDirectIssueToBhtUnderLock)) {
            // This page would now render the other bill's reversal form.
            keepMessagesOverRedirect();
            return BHT_ISSUE_CANCEL_REFUSED_OUTCOME;
        }
        return null;
    }

    private void reversePharmacyDirectIssueToBhtUnderLock(Bill issue, String typedComments) {
        if (issue.getBillType() != BillType.PharmacyBhtPre) {
            JsfUtil.addErrorMessage("Invalid Bill Type for Reversal");
            return;
        }
        if (!BhtIssueReversalService.isReversibleDirectIssue(issue)) {
            JsfUtil.addErrorMessage(BhtIssueReversalService.REQUEST_ISSUE_MESSAGE);
            return;
        }
        if (BhtIssueReversalService.isReversal(issue)) {
            JsfUtil.addErrorMessage(BhtIssueReversalService.REVERSAL_OF_REVERSAL_MESSAGE);
            return;
        }
        if (checkDepartment(issue)) {
            return;
        }

        // Generate new bill number for reversal
        String deptId = billNumberBean.departmentBillNumberGeneratorYearly(
                sessionController.getDepartment(),
                issue.getBillTypeAtomic() // Keep the same bill type atomic
        );

        // One transaction: save the reversal, put the stock back, mark the original
        // cancelled. A failure rolls everything back (#26109). The service checks
        // the bill again from the database inside the transaction.
        Bill reversalBill;
        try {
            final Long billId = issue.getId();
            reversalBill = pharmacyBean.runStockSave(() -> bhtIssueReversalService.reverse(
                    billId,
                    getSessionController().getLoggedUser(),
                    getSessionController().getInstitution(),
                    getSessionController().getDepartment(),
                    deptId,
                    typedComments));
        } catch (BhtIssueReversalException e) {
            JsfUtil.addErrorMessage(e.getMessage());
            return;
        } catch (RuntimeException e) {
            JsfUtil.addErrorMessage("The bill could not be reversed. Nothing was changed.");
            return;
        }
        // Show the page as reversed.
        issue.setCancelled(true);
        issue.setCancelledBill(reversalBill);
        billBean.refreshSurgeryHeaderAfterChildChange(issue.getForwardReferenceBill());

        // The result view shows the reversed bill, also when another bill was opened meanwhile.
        setBill(issue);
        JsfUtil.addSuccessMessage("Bill Reversed Successfully. Reversal Bill No: " + reversalBill.getDeptId());
        printPreview = true;
    }

    public String cancelPharmacyRequestIssueToBht() {
        if (!webUserController.hasPrivilege(com.divudi.core.data.Privileges.PharmacySaleCancel.toString())) {
            JsfUtil.addErrorMessage("You do not have the privilege to cancel a pharmacy BHT issue");
            return null;
        }
        String refusedOutcome = refuseIfPageShowsOtherBill(BHT_ISSUE_CANCEL_REFUSED_OUTCOME);
        if (refusedOutcome != null) {
            return refusedOutcome;
        }
        if (com.divudi.core.util.CancellationBillCheck.refuse(getBill())) {
            return null;
        }
        if (cancelIssueToBhtOnceWithTypedReason(shownBillIdFromRequest(), this::cancelPharmacyRequestIssueToBhtUnderLock)) {
            keepMessagesOverRedirect();
            return BHT_ISSUE_CANCEL_REFUSED_OUTCOME;
        }
        return null;
    }

    private void cancelPharmacyRequestIssueToBhtUnderLock(Bill issue, String typedComments) {
        if (issue.getBillType() != BillType.PharmacyBhtPre) {
            return;
        }
        if (isIssueAcceptedByWard(issue)) {
            JsfUtil.addErrorMessage(WARD_ALREADY_RECEIVED_MESSAGE);
            return;
        }
        if (issue.getPatientEncounter().isPaymentFinalized()) {
            JsfUtil.addErrorMessage("This Bill Already Discharged");
            return;
        }
        if (issue.getCheckedBy() != null) {
            JsfUtil.addErrorMessage("Checked Bill. Can not cancel");
            return;
        }
        if (issue.checkActiveReturnBhtIssueBills()) {
            JsfUtil.addErrorMessage("There some return Bill for this please cancel that bills first");
            return;
        }
        if (checkDepartment(issue)) {
            return;
        }
        boolean requestIssue = issue.getBillTypeAtomic() == BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD;
        if (requestIssue) {
            // The issue moved the quantity to the porter's staff stock; take it back out
            // before the department stock is restored, and stop if that fails (#25525).
            String porterShortfall = getPharmacyBean().porterStockShortfallForIssueCancellation(issue);
            if (porterShortfall != null) {
                JsfUtil.addErrorMessage(porterShortfall);
                return;
            }
            if (!getPharmacyBean().deductPorterStockForIssueCancellation(issue)) {
                JsfUtil.addErrorMessage("Cannot cancel: the porter's stock changed while cancelling. Nothing was changed; please try again.");
                return;
            }
        }
        String deptId = billNumberBean.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_CANCELLATION);
        // reAddToStock moves the original's link; keep the surgery header to recompute it after.
        final Bill headerBeforeCancel = issue.getForwardReferenceBill();
        Bill newlyCreatedCancellationBill = getPharmacyBean().reAddToStock(issue, getSessionController().getLoggedUser(), getSessionController().getDepartment(), BillNumberSuffix.PHISSCAN);
        newlyCreatedCancellationBill.setForwardReferenceBill(headerBeforeCancel);
        newlyCreatedCancellationBill.setBillTypeAtomic(BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_CANCELLATION);
        newlyCreatedCancellationBill.setDeptId(deptId);
        newlyCreatedCancellationBill.setReferenceBill(issue);
        getBillFacade().edit(newlyCreatedCancellationBill);
        // No createBillFinancialDetailsForPharmacyBill call here: reAddToStock() already wrote the
        // inverted (positive) finance details, and that call rewrote the purchase and retail values
        // negative on a CANCELLATION. The direct-issue cancel removed the same call for #18144 (#26965).

        issue.setCancelled(true);
        issue.setCancelledBill(newlyCreatedCancellationBill);
        applyTypedCancelReason(issue, typedComments);
        getBillFacade().edit(issue);
        billBean.refreshSurgeryHeaderAfterChildChange(headerBeforeCancel);
        if (issue.getBillTypeAtomic() == BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD
                && issue.getReferenceBill() != null) {
            reopenPharmacyRequestAfterIssueCancellation(issue.getReferenceBill());
        }
        // The result view shows the cancelled bill, also when another bill was opened meanwhile.
        setBill(issue);
        JsfUtil.addSuccessMessage("Cancelled");

        printPreview = true;

    }

    /**
     * After an issue made against a pharmacy request is cancelled, refresh the
     * request items' remainingQty (same semantics as
     * PharmacySaleBhtController.getRemainingQuantityForItem) and, if any item is
     * no longer fully issued, re-open the request so it is not left marked
     * fully issued / completed.
     */
    private void reopenPharmacyRequestAfterIssueCancellation(Bill requestBill) {
        if (requestBill == null || requestBill.getId() == null) {
            return;
        }
        Bill freshRequest = getBillFacade().findWithoutCache(requestBill.getId());
        if (freshRequest == null || freshRequest.getBillItems() == null) {
            return;
        }
        // Non-cancelled issued quantity per request item, in one query.
        Map<String, Object> issuedParams = new HashMap<>();
        issuedParams.put("req", freshRequest);
        issuedParams.put("issueBta", BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD);
        List<Object[]> issuedRows = getBillItemFacade().findObjectArrayByJpql(
                "SELECT bi.referanceBillItem.id, SUM(ABS(bi.qty)) FROM BillItem bi "
                + "WHERE bi.bill.billTypeAtomic = :issueBta "
                + "AND bi.bill.cancelled = false AND bi.bill.retired = false "
                + "AND bi.referanceBillItem.bill = :req "
                + "GROUP BY bi.referanceBillItem.id", issuedParams, TemporalType.TIMESTAMP);
        Map<Long, Double> issuedByItem = new HashMap<>();
        if (issuedRows != null) {
            for (Object[] row : issuedRows) {
                if (row[0] != null && row[1] != null) {
                    issuedByItem.put(((Number) row[0]).longValue(), ((Number) row[1]).doubleValue());
                }
            }
        }
        String remainingJpql = "SELECT SUM("
                + "CASE WHEN bi.bill.billTypeAtomic = :issueBta THEN ABS(bi.qty) "
                + "ELSE -ABS(bi.qty) END) FROM BillItem bi "
                + "WHERE ((bi.bill.billTypeAtomic = :issueBta AND bi.referanceBillItem.id = :refId) "
                + "OR (bi.bill.billTypeAtomic IN :reverseBtas AND bi.referanceBillItem.referanceBillItem.id = :refId)) "
                + "AND (bi.bill.retired = false OR bi.bill.retired IS NULL)";
        boolean anyShort = false;
        for (BillItem item : freshRequest.getBillItems()) {
            if (item == null || item.isRetired() || item.getId() == null) {
                continue;
            }
            Map<String, Object> params = new HashMap<>();
            params.put("refId", item.getId());
            params.put("issueBta", BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD);
            // DIRECT_ISSUE_INWARD_MEDICINE_CANCELLATION: request-issue cancellations made before #24679.
            params.put("reverseBtas", java.util.Arrays.asList(
                    BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_CANCELLATION,
                    BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_CANCELLATION,
                    BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_RETURN));
            double netIssued = getBillItemFacade().findDoubleByJpql(remainingJpql, params);
            double remaining = Math.max(0.0, item.getQty() - netIssued);
            if (Math.abs(item.getRemainingQty() - remaining) > 0.0001) {
                item.setRemainingQty(remaining);
                getBillItemFacade().edit(item);
            }
            Double issued = issuedByItem.get(item.getId());
            if ((issued == null ? 0.0 : issued) < item.getQty() - 0.001) {
                anyShort = true;
            }
        }
        // Only reopen requests auto-completed by full issue; a manual force-complete
        // (markInwardPharmacyRequestComplete sets completed only) stays completed.
        if (anyShort && freshRequest.isFullyIssued()) {
            freshRequest.setFullyIssued(false);
            freshRequest.setFullyIssuedAt(null);
            freshRequest.setFullyIssuedBy(null);
            freshRequest.setCompleted(false);
            freshRequest.setCompletedAt(null);
            freshRequest.setCompletedBy(null);
            getBillFacade().edit(freshRequest);
        }
    }

    public void storeRetailCancelBillWithStockBht() {
        if (getBill().getBillType() != BillType.StoreBhtPre) {
            return;
        }

        cancelDirectIssueToBht(BillNumberSuffix.STTISSUECAN);
    }

    public void cancelPreBillFees(List<BillItem> list) {
        for (BillItem b : list) {
            List<BillFee> bfs = getBillFees(b.getTransBillItem());
            for (BillFee bf : bfs) {
                BillFee nBillFee = new BillFee();
                nBillFee.copy(bf);
                nBillFee.invertValue(bf);
                nBillFee.setBill(b.getBill());
                nBillFee.setBillItem(b);
                nBillFee.setCreatedAt(new Date());
                nBillFee.setCreater(getSessionController().getLoggedUser());

                if (nBillFee.getId() == null) {
                    getBillFeeFacade().create(nBillFee);
                }
            }
        }
    }

    private void cancelDirectIssueToBht(BillNumberSuffix billNumberSuffix) {
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {
            if (pharmacyErrorCheck()) {
                return;
            }

            if (getBill().getPatientEncounter().isPaymentFinalized()) {
                return;
            }

            if (getBill().checkActiveReturnBhtIssueBills()) {
                JsfUtil.addErrorMessage("There some return Bill for this please cancel that bills first");
                return;
            }

            if (checkDepartment(getBill())) {
                return;
            }

            Bill cb = getPharmacyBean().reAddToStock(getBill(), getSessionController().getLoggedUser(), getSessionController().getDepartment(), billNumberSuffix);
            cb.setForwardReferenceBill(getBill().getForwardReferenceBill());
            cb.setBillTypeAtomic(resolveDirectIssueCancellationAtomic(getBill().getBillTypeAtomic()));
            getBillFacade().edit(cb);

            //   cancelPreBillFees(cb.getBillItems());
            getBill().setCancelled(true);
            getBill().setCancelledBill(cb);
            getBillFacade().edit(getBill());

//            if (getBill().getReferenceBill() != null) {
//                getBill().getReferenceBill().setReferenceBill(null);
//                getBillFacade().edit(getBill().getReferenceBill());
//            }
            JsfUtil.addSuccessMessage("Cancelled");

            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    /**
     * Resolves the cancellation atomic for a direct-issue-to-BHT cancellation
     * based on the source bill's atomic. cancelDirectIssueToBht() is shared by
     * pharmacy direct issues, discharge medicine issues and store direct issues,
     * so each must cancel to its own matching atomic rather than always to the
     * pharmacy medicine cancellation. Unknown sources fall back to the pharmacy
     * medicine cancellation to preserve prior behaviour.
     */
    private BillTypeAtomic resolveDirectIssueCancellationAtomic(BillTypeAtomic sourceAtomic) {
        if (sourceAtomic == null) {
            return BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_CANCELLATION;
        }
        switch (sourceAtomic) {
            case DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE:
                return BillTypeAtomic.DIRECT_ISSUE_INWARD_DISCHARGE_MEDICINE_CANCELLATION;
            case DIRECT_ISSUE_STORE_INWARD:
                return BillTypeAtomic.DIRECT_ISSUE_STORE_INWARD_CANCELLATION;
            default:
                return BillTypeAtomic.DIRECT_ISSUE_INWARD_MEDICINE_CANCELLATION;
        }
    }

    public void pharmacyReturnPreCancel() {
        if (com.divudi.core.util.CancellationBillCheck.refuse(getBill())) {
            return;
        }
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {
            if (pharmacyErrorCheck()) {
                return;
            }

            if (hasActiveReturnCashBill()) {
                JsfUtil.addErrorMessage("Payment for this bill Already Paid");
                return;
            }
            if (!claimReturnCancellationOrReportError()) {
                return;
            }

            RefundBill cb = null;
            boolean reversalStarted = false;
            try {
                cb = pharmacyCreateRefundCancelBill();
                cb.setDeptId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), cb.getBillType(), BillClassType.RefundBill, BillNumberSuffix.RETCAN));
                cb.setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), cb.getBillType(), BillClassType.RefundBill, BillNumberSuffix.RETCAN));

                if (cb.getId() == null) {
                    // create, not edit: edit() leaves cb without an id, and every later save of
                    // cb or its items then inserted another cancel bill row (#25200).
                    getBillFacade().create(cb);
                }

                reversalStarted = true;
                pharmacyCancelReturnBillItemsWithReducingStock(cb);

    //            List<PharmaceuticalBillItem> tmp = getPharmaceuticalBillItemFacade().findByJpql("Select p from PharmaceuticalBillItem p where p.billItem.bill.id=" + getBill().getId());
    //
    //            for (PharmaceuticalBillItem ph : tmp) {
    //                getPharmacyBean().deductFromStock(ph.getItemBatch(), ph.getQtyInUnit() + ph.getFreeQtyInUnit(), getBill().getDepartment());
    //
    //                getPharmacyBean().reSetPurchaseRate(ph.getItemBatch(), getBill().getDepartment());
    //                getPharmacyBean().reSetRetailRate(ph.getItemBatch(), getSessionController().getDepartment());
    //            }
                getBill().setCancelledBill(cb);
                getBillFacade().edit(getBill());
                // The return is cancelled: recompute its surgery header (acts only on a surgery header).
                billBean.refreshSurgeryHeaderAfterChildChange(getBill().getForwardReferenceBill());
                clearSaleBillRefundedFlagIfNoActiveReturns(getBill());
                JsfUtil.addSuccessMessage("Cancelled");

                printPreview = true;
            } catch (RuntimeException e) {
                releaseReturnCancellationClaimAfterFailure(cb, reversalStarted, e);
            }

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    /**
     * After an items-only return is cancelled, clears the sale bill's refunded
     * flag when no other active return remains, so the Sale Bill Search no
     * longer shows "Refunded" and the sale can be cancelled again (#24489).
     * Runs after the cancellation is committed; a failure here is logged and
     * never reported as a failed cancellation.
     *
     * @param cancelledReturnBill the return bill that was just cancelled
     */
    private void clearSaleBillRefundedFlagIfNoActiveReturns(Bill cancelledReturnBill) {
        try {
            Bill saleBillRef = cancelledReturnBill.getReferenceBill() != null
                    ? cancelledReturnBill.getReferenceBill()
                    : cancelledReturnBill.getBilledBill();
            if (saleBillRef == null || saleBillRef.getId() == null) {
                return;
            }
            Bill saleBill = getBillFacade().find(saleBillRef.getId());
            if (saleBill == null || !saleBill.isRefunded()) {
                return;
            }
            Map<String, Object> params = new HashMap<>();
            params.put("saleId", saleBill.getId());
            params.put("btas", Arrays.asList(
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_ONLY,
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS,
                    BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS_PREBILL));
            // countByJpql, not findLongByJpql: findLongByJpql swallows a failure and returns 0,
            // which would wrongly clear the flag while a return is still active.
            // The pre-bill match covers returns made from the cashier reprint page.
            Long activeReturns = getBillFacade().countByJpql(
                    "SELECT COUNT(r) FROM Bill r JOIN r.billedBill bb LEFT JOIN bb.referenceBill bbr "
                    + "WHERE (bb.id = :saleId OR bbr.id = :saleId) "
                    + "AND r.billTypeAtomic IN :btas "
                    + "AND r.cancelled = false "
                    + "AND r.retired = false",
                    params);
            if (activeReturns != null && activeReturns == 0L) {
                saleBill.setRefunded(false);
                getBillFacade().edit(saleBill);
            }
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Could not recalculate the refunded flag of the sale bill after cancelling return bill id "
                    + (cancelledReturnBill == null ? null : cancelledReturnBill.getId()), e);
        }
    }

    public void pharmacyReturnBhtCancel() {
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {

            if (checkDepartment(getBill())) {
                return;
            }

            if (getBill().getCheckedBy() != null) {
                JsfUtil.addErrorMessage("Checked Bill. Can not cancel");
                return;
            }

            if (getBill().getPatientEncounter().isPaymentFinalized()) {
                JsfUtil.addErrorMessage("This BHT Already Discharge..");
                return;
            }
            if (!claimReturnCancellationOrReportError()) {
                return;
            }

            RefundBill cb = null;
            boolean reversalStarted = false;
            try {
                cb = pharmacyCreateRefundCancelBill();
                cb.setDeptId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), cb.getBillType(), BillClassType.RefundBill, BillNumberSuffix.RETCAN));
                cb.setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), cb.getBillType(), BillClassType.RefundBill, BillNumberSuffix.RETCAN));

                if (cb.getId() == null) {
                    getBillFacade().create(cb);
                }

                reversalStarted = true;
                pharmacyCancelReturnBillItemsWithReducingStock(cb);

                // cancelPreBillFees(cb.getBillItems());
                getBill().setCancelledBill(cb);
                getBillFacade().edit(getBill());
                // The return is cancelled: recompute its surgery header (acts only on a surgery header).
                billBean.refreshSurgeryHeaderAfterChildChange(getBill().getForwardReferenceBill());
                JsfUtil.addSuccessMessage("Cancelled");

                printPreview = true;
            } catch (RuntimeException e) {
                releaseReturnCancellationClaimAfterFailure(cb, reversalStarted, e);
            }

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    public void pharmacyReturnCashCancel() {
        if (com.divudi.core.util.CancellationBillCheck.refuse(getBill())) {
            return;
        }
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {
            if (pharmacyErrorCheck()) {
                return;
            }
            if (!claimReturnCancellationOrReportError()) {
                return;
            }

            RefundBill cb = null;
            boolean reversalStarted = false;
            try {
                cb = pharmacyCreateRefundCancelBill();
                cb.setDeptId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), cb.getBillType(), BillClassType.RefundBill, BillNumberSuffix.RETCAN));
                cb.setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), cb.getBillType(), BillClassType.RefundBill, BillNumberSuffix.RETCAN));

                if (cb.getId() == null) {
                    getBillFacade().create(cb);
                }
                //for Payment,billFee and BillFeepayment
                reversalStarted = true;
                Payment p = pharmacySaleController.createPayment(cb, paymentMethod);
                pharmacyCancelReturnBillItems(cb, p);

                getBill().setCancelledBill(cb);
                getBillFacade().edit(getBill());
                // The return is cancelled: recompute its surgery header (acts only on a surgery header).
                billBean.refreshSurgeryHeaderAfterChildChange(getBill().getForwardReferenceBill());
                if (getBill().getBillTypeAtomic() == BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEM_PAYMENTS
                        || getBill().getBillTypeAtomic() == BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS) {
                    clearItemRefundFlagsIfNoActiveRefund(getBill());
                }

                getCashTransactionBean().saveBillCashInTransaction(cb, getSessionController().getLoggedUser());

                JsfUtil.addSuccessMessage("Cancelled");
                if (getBill().getPaymentMethod() == PaymentMethod.Credit) {
                    if (getBill().getToStaff() != null) {
                        getStaffBean().updateStaffCredit(getBill().getToStaff(), 0 - getBill().getNetTotal());
                        JsfUtil.addSuccessMessage("Staff Credit Updated");
                        cb.setFromStaff(getBill().getToStaff());
                        getBillFacade().edit(cb);
                    }
                }

                // The refund took its amount out of the drawer; a cancelled refund puts it back (#26196).
                drawerController.reverseDrawerEntriesOfBill(getBill(), cb, getSessionController().getLoggedUser());

                printPreview = true;
            } catch (RuntimeException e) {
                releaseReturnCancellationClaimAfterFailure(cb, reversalStarted, e);
            }

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    /**
     * After the payment of an items-only return is cancelled, clears the refund
     * flags this refund set on the original sale items, so Search Sale Bill
     * Items stops showing "Refunded". An item keeps its flags when another
     * refund payment that is not cancelled still covers it (#24485). A failure
     * here is logged and never reported as a failed cancellation.
     *
     * @param cancelledRefundBill the refund payment bill that was just cancelled
     */
    private void clearItemRefundFlagsIfNoActiveRefund(Bill cancelledRefundBill) {
        try {
            if (cancelledRefundBill == null || cancelledRefundBill.getId() == null) {
                return;
            }
            Map<String, Object> params = new HashMap<>();
            params.put("refundId", cancelledRefundBill.getId());
            // Fresh query, not the lazy bill item list: that list can be stale across requests.
            // An items-only refund payment reaches the original through its return item; a
            // "Return Items and Payments" bill keeps the pre return bill as its reference bill,
            // and that bill's items point at the original.
            List<BillItem> originals;
            if (cancelledRefundBill.getBillTypeAtomic() == BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS) {
                originals = getBillItemFacede().findByJpql(
                        "SELECT DISTINCT o FROM Bill f, BillItem ri JOIN ri.referanceBillItem o "
                        + "WHERE f.id = :refundId AND ri.bill.id = f.referenceBill.id AND ri.qty <> 0", params);
            } else {
                originals = getBillItemFacede().findByJpql(
                        "SELECT DISTINCT o FROM BillItem sbi JOIN sbi.referanceBillItem tbi JOIN tbi.referanceBillItem o "
                        + "WHERE sbi.bill.id = :refundId", params);
            }
            if (originals == null) {
                return;
            }
            for (BillItem original : originals) {
                // One parameter map per query: EclipseLink rejects a parameter the query does not use.
                Map<String, Object> pWithItems = new HashMap<>();
                pWithItems.put("refundId", cancelledRefundBill.getId());
                pWithItems.put("originalId", original.getId());
                pWithItems.put("btaWithItems", BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS);
                Map<String, Object> pItemOnly = new HashMap<>();
                pItemOnly.put("refundId", cancelledRefundBill.getId());
                pItemOnly.put("originalId", original.getId());
                pItemOnly.put("bta", BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEM_PAYMENTS);
                Long othersWithItems = getBillItemFacede().countByJpql(
                        "SELECT COUNT(ri) FROM Bill f, BillItem ri "
                        + "WHERE ri.bill.id = f.referenceBill.id "
                        + "AND ri.retired = false "
                        + "AND ri.qty <> 0 "
                        + "AND f.id <> :refundId "
                        + "AND f.cancelled = false "
                        + "AND f.retired = false "
                        + "AND f.billTypeAtomic = :btaWithItems "
                        + "AND ri.referanceBillItem.id = :originalId", pWithItems);
                Long others = getBillItemFacede().countByJpql(
                        "SELECT COUNT(sbi) FROM BillItem sbi "
                        + "WHERE sbi.retired = false "
                        + "AND sbi.bill.id <> :refundId "
                        + "AND sbi.bill.cancelled = false "
                        + "AND sbi.bill.retired = false "
                        + "AND sbi.bill.billTypeAtomic = :bta "
                        + "AND sbi.referanceBillItem.referanceBillItem.id = :originalId", pItemOnly);
                if (others == null || othersWithItems == null) {
                    continue;
                }
                if (PharmacyItemRefundFlags.clearAfterRefundCancelled(original, others + othersWithItems)) {
                    getBillItemFacede().edit(original);
                }
            }
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Could not clear the item refund flags after cancelling refund bill id "
                    + (cancelledRefundBill == null ? null : cancelledRefundBill.getId()), e);
        }
    }

    public void pharmacyPoCancel() {
        if (com.divudi.core.util.CancellationBillCheck.refuse(getBill())) {
            return;
        }
        if (!isAuthorized("CANCEL", "PharmacyOrderCancellation")) {
            return;
        }
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {
            try {
                pharmacyPurchaseOrderApprovalCancellationService.cancelApproval(
                        getBill().getId(), getComment(), getSessionController().getLoggedUser());
                // Refresh the in-memory bill so the reprint page reflects the cancellation.
                bill = getBillFacade().find(getBill().getId());
                JsfUtil.addSuccessMessage("Cancelled");
                printPreview = true;
            } catch (PharmacyPoCancellationException ex) {
                switch (ex.getReason()) {
                    case ALREADY_CANCELLED:
                        JsfUtil.addErrorMessage("Already Cancelled. Can not cancel again");
                        break;
                    case GRN_EXISTS:
                        JsfUtil.addErrorMessage("Grn already head been Come u can't bill ");
                        break;
                    case CONFIG_DISABLED:
                        JsfUtil.addErrorMessage("Cancelling Pharmacy Purchase Order Bills is disabled");
                        break;
                    case NOT_APPROVAL_TYPE:
                        JsfUtil.addErrorMessage("This bill is not a Pharmacy Purchase Order Approval bill");
                        break;
                    case CANCELLATION_BILL:
                        JsfUtil.addErrorMessage(com.divudi.core.util.CancellationBillCheck.MESSAGE);
                        break;
                    case NOT_FOUND:
                    default:
                        JsfUtil.addErrorMessage("No Bill to cancel");
                        break;
                }
            }
        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    public void pharmacyPoRequestCancel() {
        if (!isAuthorized("CANCEL", "PharmacyOrderCancellation")) {
            return;
        }
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {
            if (getBill().getReferenceBill() != null && !getBill().getReferenceBill().isCancelled()) {
                JsfUtil.addErrorMessage("Sorry You cant Cancell Approved Bill");
                return;
            }

            CancelledBill cb = pharmacyCreateCancelBill();
            cb.setBillTypeAtomic(BillTypeAtomic.PHARMACY_ORDER_CANCELLED);

            // Check if bill number suffix is configured, if not set default "C-POR" for Purchase Order Request Cancellations
            String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + BillTypeAtomic.PHARMACY_ORDER_CANCELLED, "");
            if (billSuffix == null || billSuffix.trim().isEmpty()) {
                // Set default suffix for Purchase Order Request Cancellations if not configured
                configOptionApplicationController.setLongTextValueByKey("Bill Number Suffix for " + BillTypeAtomic.PHARMACY_ORDER_CANCELLED, "C-POR");
            }

            boolean billNumberGenerationStrategyForDepartmentIdIsPrefixDeptInsYearCount = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Purchase Order Request Cancellations - Prefix + Institution Code + Department Code + Year + Yearly Number and Yearly Number", false);
            boolean billNumberGenerationStrategyForDepartmentIdIsPrefixInsYearCount = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Purchase Order Request Cancellations - Prefix + Institution Code + Year + Yearly Number and Yearly Number", false);
            boolean billNumberGenerationStrategyForInstitutionIdIsPrefixInsYearCount = configOptionApplicationController.getBooleanValueByKey("Institution Number Generation Strategy for Purchase Order Request Cancellations - Prefix + Institution Code + Year + Yearly Number and Yearly Number", false);

            // Handle Department ID generation
            String deptId;
            if (billNumberGenerationStrategyForDepartmentIdIsPrefixDeptInsYearCount) {
                deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixDeptInsYearCount(getSessionController().getDepartment(), BillTypeAtomic.PHARMACY_ORDER_CANCELLED);
            } else if (billNumberGenerationStrategyForDepartmentIdIsPrefixInsYearCount) {
                deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(
                        getSessionController().getDepartment(),
                        BillTypeAtomic.PHARMACY_ORDER_CANCELLED
                );
            } else {
                // Default behavior - use the original method
                deptId = getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), cb.getBillType(), BillClassType.CancelledBill, BillNumberSuffix.PORCAN);
            }

            // Handle Institution ID generation separately
            String insId;
            if (billNumberGenerationStrategyForInstitutionIdIsPrefixInsYearCount) {
                insId = (billNumberGenerationStrategyForDepartmentIdIsPrefixInsYearCount) ? deptId : getBillNumberBean().institutionBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(
                        getSessionController().getDepartment(),
                        BillTypeAtomic.PHARMACY_ORDER_CANCELLED
                );
            } else {
                // Default behavior - use the department ID for institution ID or original method
                if (billNumberGenerationStrategyForDepartmentIdIsPrefixDeptInsYearCount || billNumberGenerationStrategyForDepartmentIdIsPrefixInsYearCount) {
                    insId = deptId;
                } else {
                    // Preserve old behavior: reuse deptId for insId to avoid consuming counter twice
                    insId = deptId;
                }
            }

            cb.setDeptId(deptId);
            cb.setInsId(insId);

            if (cb.getId() == null) {
                getBillFacade().create(cb);
            }
            pharmacyCancelBillItems(cb);

            getBill().setCancelled(true);
            getBill().setCancelledBill(cb);
            getBillFacade().edit(getBill());
            JsfUtil.addSuccessMessage("Cancelled");

            //       //System.err.println("Bill : "+getBill().getBillType());
//            //System.err.println("Reference Bill : "+getBill().getReferenceBill().getBillType());
            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    private boolean checkStock(PharmaceuticalBillItem pharmaceuticalBillItem) {
        //System.err.println("Batch " + pharmaceuticalBillItem.getItemBatch());
        double stockQty = getPharmacyBean().getBatchStockQty(pharmaceuticalBillItem.getItemBatch(), getBill().getDepartment());
        if (Math.abs(pharmaceuticalBillItem.getQtyInUnit() + pharmaceuticalBillItem.getFreeQtyInUnit()) > stockQty) {
            return true;
        } else {
            return false;
        }
    }

    private boolean checkBillItemStock() {
        //System.err.println("Checking Item Stock");
        for (BillItem bi : getBill().getBillItems()) {
            if (checkStock(bi.getPharmaceuticalBillItem())) {
                return true;
            }
        }

        return false;
    }

    public void pharmacyGrnCancel() {
        if (com.divudi.core.util.CancellationBillCheck.refuse(getBill())) {
            return;
        }
        if (!isAuthorized("PHARMACY_GRN_CANCEL", "PharmacyGrnCancel")) {
            return;
        }
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {
            if (pharmacyErrorCheck()) {
                return;
            }

            if (checkDepartment(getBill())) {
                return;
            }

            if (checkBillItemStock()) {
                JsfUtil.addErrorMessage("Items for this GRN Already issued so you can't cancel ");
                return;
            }

            if (getBill().getPaidAmount() != 0) {
                JsfUtil.addErrorMessage("Payments for this GRN Already Given ");
                return;
            }

            // Set default suffix for cancelled GRN if not already set
            String billNumberSuffix = configOptionApplicationController.getShortTextValueByKey("Bill Number Suffix for Cancelled GRN", "C-GRN");
            if (billNumberSuffix == null || billNumberSuffix.trim().isEmpty()) {
                billNumberSuffix = "C-GRN";
            }

            CancelledBill cb = pharmacyCreateCancelBill();

            // Get configuration options for bill numbering strategies
            boolean billNumberGenerationStrategyForDepartmentIdIsPrefixDeptInsYearCount = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Department ID is Prefix Dept Ins Year Count", false);
            boolean billNumberGenerationStrategyForDepartmentIdIsPrefixInsYearCount = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Department ID is Prefix Ins Year Count", false);
            boolean billNumberGenerationStrategyForInstitutionIdIsPrefixInsYearCount = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Institution ID is Prefix Ins Year Count", false);

            String billId;

            // Independent department ID generation
            if (billNumberGenerationStrategyForDepartmentIdIsPrefixDeptInsYearCount) {
                billId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixDeptInsYearCount(getSessionController().getDepartment(), BillTypeAtomic.PHARMACY_GRN_CANCELLED);
                cb.setDeptId(billId);
            } else if (billNumberGenerationStrategyForDepartmentIdIsPrefixInsYearCount) {
                billId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(getSessionController().getDepartment(), BillTypeAtomic.PHARMACY_GRN_CANCELLED);
                cb.setDeptId(billId);
            } else {
                cb.setDeptId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), cb.getBillType(), BillClassType.CancelledBill, BillNumberSuffix.GRNCAN));
            }

            // Independent institution ID generation
            if (billNumberGenerationStrategyForInstitutionIdIsPrefixInsYearCount) {
                billId = (billNumberGenerationStrategyForDepartmentIdIsPrefixInsYearCount) ? cb.getDeptId() : getBillNumberBean().institutionBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(getSessionController().getDepartment(), BillTypeAtomic.PHARMACY_GRN_CANCELLED);
                cb.setInsId(billId);
            } else {
                cb.setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), cb.getBillType(), BillClassType.CancelledBill, BillNumberSuffix.GRNCAN));
            }

            cb.setBillTypeAtomic(BillTypeAtomic.PHARMACY_GRN_CANCELLED);
            cb.setReferenceBill(getBill().getBilledBill());

            if (cb.getId() == null) {
                getBillFacade().create(cb);
            } else {
                getBillFacade().edit(cb);
            }

            //to create payments for cancel bill
            Payment p = null;
            if (configOptionApplicationController.getBooleanValueByKey("Generate Payments for GRN, GRN Returns, Direct Purchase, and Direct Purchase Returns", false)) {
                p = pharmacySaleController.createPayment(cb, paymentMethod);
            }

//            pharmacyCancelBillItemsReduceStock(cb); //for create billfees ,billfee payments
            pharmacyCancelBillItemsReduceStock(cb, p);
            calculateCancelledDirectPurchaseFinancials(cb, getBill());
            getBillFacade().edit(cb);
//
//            List<PharmaceuticalBillItem> tmp = getPharmaceuticalBillItemFacade().findByJpql("Select p from PharmaceuticalBillItem p where p.billItem.bill.id=" + getBill().getId());
//
//            for (PharmaceuticalBillItem ph : tmp) {
//                double qty = ph.getQtyInUnit() + ph.getFreeQtyInUnit();
//                getPharmacyBean().deductFromStock(ph.getStock(), qty);
//
//                getPharmacyBean().reSetPurchaseRate(ph.getItemBatch(), getBill().getDepartment());
//                getPharmacyBean().reSetRetailRate(ph.getItemBatch(), getSessionController().getDepartment());
//            }

            getBill().setCancelled(true);
            getBill().setCompleted(true);
            getBill().setCancelledBill(cb);
            pharmacyCalculation.calculateRetailSaleValueAndFreeValueAtPurchaseRate(getBill());
            getBillFacade().edit(getBill());
            JsfUtil.addSuccessMessage("Cancelled");

            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    public void pharmacyTransferIssueCancel() {
        if (!isAuthorized("CANCEL", "PharmacyTransferIssueCancel")) {
            return;
        }
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {
            if (pharmacyErrorCheck()) {
                return;
            }

            if (checkDepartment(getBill())) {
                return;
            }

            CancelledBill cb = pharmacyCreateCancelBill();
            cb.setDeptId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), cb.getBillType(), BillClassType.CancelledBill, BillNumberSuffix.PHTICAN));
            cb.setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), cb.getBillType(), BillClassType.CancelledBill, BillNumberSuffix.PHTICAN));
            cb.setBackwardReferenceBill(getBill().getBackwardReferenceBill());
            cb.setReferenceBill(getBill());
            cb.setBillTypeAtomic(BillTypeAtomic.PHARMACY_ISSUE_CANCELLED);
            if (cb.getId() == null) {
                getBillFacade().create(cb);
            }

            pharmacyCancelIssuedItems(cb);

            getBill().setCancelled(true);
            getBill().setCancelledBill(cb);
            getBillFacade().edit(getBill());

            // The cancelled issue frees its quantity on the transfer request, so the
            // request is no longer fully issued and can be issued again (#26371).
            Bill requestBill = getBill().getBackwardReferenceBill();
            if (requestBill != null && requestBill.getId() != null) {
                pharmacyCalculation.restoreTransferRequestRemainingQty(requestBill);
                Bill freshRequest = getBillFacade().findWithoutCache(requestBill.getId());
                if (freshRequest != null && freshRequest.isFullyIssued()) {
                    freshRequest.setFullyIssued(false);
                    freshRequest.setFullyIssuedAt(null);
                    freshRequest.setFullyIssuedBy(null);
                    getBillFacade().edit(freshRequest);
                }
            }

//            getBill().getBackwardReferenceBill().setForwardReferenceBill(null);
//            getBillFacade().edit(getBill().getBackwardReferenceBill());
//
//            getBill().setBackwardReferenceBill(null);
//            getBill().setForwardReferenceBill(null);
//            getBillFacade().edit(getBill());
            JsfUtil.addSuccessMessage("Cancelled");

            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    public void pharmacyTransferIssueInpatientCancel() {
        if (!isAuthorized("CANCEL", "PharmacyTransferIssueCancel")) {
            return;
        }
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {
            if (pharmacyErrorCheck()) {
                return;
            }

            if (checkDepartment(getBill())) {
                return;
            }

            CancelledBill cb = pharmacyCreateCancelBill();
            cb.setDeptId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), cb.getBillType(), BillClassType.CancelledBill, BillNumberSuffix.PHTICAN));
            cb.setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), cb.getBillType(), BillClassType.CancelledBill, BillNumberSuffix.PHTICAN));
            cb.setBackwardReferenceBill(getBill().getBackwardReferenceBill());
            cb.setReferenceBill(getBill());
            cb.setBillTypeAtomic(BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_CANCELLATION);
            if (cb.getId() == null) {
                getBillFacade().create(cb);
            }

            pharmacyCancelIssuedItems(cb);

            getBill().setCancelled(true);
            getBill().setCancelledBill(cb);
            getBillFacade().edit(getBill());

            JsfUtil.addSuccessMessage("Cancelled");

            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    public void pharmacyTransferReceiveCancel() {
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {
            if (pharmacyErrorCheck()) {
                return;
            }

            if (checkDepartment(getBill())) {
                return;
            }

            if (checkBillItemStock()) {
                JsfUtil.addErrorMessage("Items for this Note Already issued so you can't cancel ");
                return;
            }

            CancelledBill cb = pharmacyCreateCancelBill();
            cb.setDeptId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), cb.getBillType(), BillClassType.CancelledBill, BillNumberSuffix.PHTRCAN));
            cb.setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), cb.getBillType(), BillClassType.CancelledBill, BillNumberSuffix.PHTRCAN));
            cb.setBackwardReferenceBill(getBill().getBackwardReferenceBill());
            cb.setBillTypeAtomic(BillTypeAtomic.PHARMACY_RECEIVE_CANCELLED);
            cb.setPaymentMethod(PaymentMethod.None);
            cb.setReferenceBill(getBill());
            if (cb.getId() == null) {
                getBillFacade().create(cb);
            }

            pharmacyCancelReceivedItems(cb);

            getBill().setCancelled(true);
            getBill().setCancelledBill(cb);
            getBillFacade().edit(getBill());

            JsfUtil.addSuccessMessage("Cancelled");

            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    public void pharmacyPurchaseCancel() {
        if (com.divudi.core.util.CancellationBillCheck.refuse(getBill())) {
            return;
        }
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {
            if (pharmacyErrorCheck()) {
                return;
            }

            if (checkDepartment(getBill())) {
                return;
            }

            if (checkBillItemStock()) {
                JsfUtil.addErrorMessage("ITems for this GRN Already issued so you can't cancel ");
                return;
            }

            if (getBill().getPaidAmount() != 0) {
                JsfUtil.addErrorMessage("Payments for this GRN Already Given ");
                return;
            }

            CancelledBill cb = pharmacyCreateCancelBill();
            cb.setBillTypeAtomic(BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_CANCELLED);
            
            cb.setInvoiceDate(getBill().getInvoiceDate());
            cb.setInvoiceNumber(getBill().getInvoiceNumber());
            cb.setFromInstitution(getBill().getFromInstitution());
            
            // Handle Department ID generation (independent)
            String deptId;
            if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Department Id is Prefix Dept Ins Year Count", false)) {
                deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixDeptInsYearCount(
                        getSessionController().getDepartment(), BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_CANCELLED);
            } else if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Department Id is Prefix Ins Year Count", false)) {
                deptId = getBillNumberBean().departmentBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(
                        getSessionController().getDepartment(), BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_CANCELLED);
            } else {
                deptId = getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), cb.getBillType(), BillClassType.CancelledBill, BillNumberSuffix.PURCAN);
            }

            // Handle Institution ID generation (completely separate)
            String insId;
            if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Institution Id is Prefix Ins Year Count", false)) {
                insId = (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Department Id is Prefix Ins Year Count", false)) ? deptId : getBillNumberBean().institutionBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(
                        getSessionController().getDepartment(), BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_CANCELLED);
            } else {
                if (configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Department Id is Prefix Dept Ins Year Count", false)
                        || configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy for Department Id is Prefix Ins Year Count", false)) {
                    insId = deptId;
                } else {
                    // Preserve old behavior: reuse deptId for insId to avoid consuming counter twice
                    insId = deptId;
                }
            }

            cb.setDeptId(deptId);
            cb.setInsId(insId);
            cb.setReferenceBill(getBill());

            if (cb.getId() == null) {
                getBillFacade().create(cb);
            }

            Payment p = null;
            if (configOptionApplicationController.getBooleanValueByKey("Generate Payments for GRN, GRN Returns, Direct Purchase, and Direct Purchase Returns", false)) {
                p = pharmacySaleController.createPayment(cb, getBill().getPaymentMethod());
            }

            pharmacyCancelBillItemsReduceStock(cb, p);
            calculateCancelledDirectPurchaseFinancials(cb, getBill());
            getBillFacade().edit(cb);  // CRITICAL FIX for Issue #18041: Save CancelledBill to persist BFD with negative stock valuations

//            //   List<PharmaceuticalBillItem> tmp = getPharmaceuticalBillItemFacade().findByJpql("Select p from PharmaceuticalBillItem p where p.billItem.bill.id=" + getBill().getId());
//            for (BillItem bi : getBill().getBillItems()) {
//                double qty = bi.getPharmaceuticalBillItem().getQtyInUnit() + bi.getPharmaceuticalBillItem().getFreeQtyInUnit();
//                getPharmacyBean().deductFromStock(bi.getPharmaceuticalBillItem().getStock(), qty);
//
//                getPharmacyBean().reSetPurchaseRate(bi.getPharmaceuticalBillItem().getItemBatch(), getBill().getDepartment());
//                getPharmacyBean().reSetRetailRate(bi.getPharmaceuticalBillItem().getItemBatch(), getSessionController().getDepartment());
//            }
            getBill().setCancelled(true);
            getBill().setCancelledBill(cb);

            pharmacyCalculation.calculateRetailSaleValueAndFreeValueAtPurchaseRate(getBill());
            getBillFacade().edit(getBill());
            JsfUtil.addSuccessMessage("Cancelled");

            WebUser wb = getCashTransactionBean().saveBillCashInTransaction(cb, getSessionController().getLoggedUser());
            getSessionController().setLoggedUser(wb);

            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    public void pharmacyGrnReturnCancel() {
        if (com.divudi.core.util.CancellationBillCheck.refuse(getBill())) {
            return;
        }
        if (!isAuthorized("PHARMACY_GRN_RETURN_CANCEL", "PharmacyGrnReturnCancel")) {
            return;
        }
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {
            if (pharmacyErrorCheck()) {
                return;
            }

            if (checkDepartment(getBill())) {
                return;
            }

            CancelledBill cb = pharmacyCreateCancelBill();
            cb.setDeptId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), cb.getBillType(), BillClassType.CancelledBill, BillNumberSuffix.GRNRETCAN));
            cb.setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), cb.getBillType(), BillClassType.CancelledBill, BillNumberSuffix.GRNRETCAN));

            if (cb.getId() == null) {
                getBillFacade().create(cb);
            }
            //create Billfee Payments
            Payment p = null;
            if (configOptionApplicationController.getBooleanValueByKey("Generate Payments for GRN, GRN Returns, Direct Purchase, and Direct Purchase Returns", false)) {
                p = pharmacySaleController.createPayment(cb, getBill().getPaymentMethod());
            }
            pharmacyCancelBillItemsAddStock(cb, p);

            //        List<PharmaceuticalBillItem> tmp = getPharmaceuticalBillItemFacade().findByJpql("Select p from PharmaceuticalBillItem p where p.billItem.bill.id=" + getBill().getId());
//            for (PharmaceuticalBillItem ph : tmp) {
//                getPharmacyBean().addToStock(ph.getStock(), ph.getQtyInUnit());
//
//                getPharmacyBean().reSetPurchaseRate(ph.getItemBatch(), getBill().getDepartment());
//                getPharmacyBean().reSetRetailRate(ph.getItemBatch(), getSessionController().getDepartment());
//            }
            getBill().setCancelled(true);
            getBill().setCancelledBill(cb);
            getBillFacade().edit(getBill());
            JsfUtil.addSuccessMessage("Cancelled");

            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    private void returnBillFee(Bill b, BillItem bt, List<BillFee> tmp) {
        for (BillFee nB : tmp) {
            BillFee bf = new BillFee();
            bf.setFee(nB.getFee());
            bf.setPatienEncounter(nB.getPatienEncounter());
            bf.setPatient(nB.getPatient());
            bf.setDepartment(nB.getDepartment());
            bf.setInstitution(nB.getInstitution());
            bf.setSpeciality(nB.getSpeciality());
            bf.setStaff(nB.getStaff());

            bf.setBill(b);
            bf.setBillItem(bt);
            bf.setFeeValue(0 - nB.getFeeValue());
            bf.setFeeGrossValue(0 - nB.getFeeGrossValue());
            bf.setCreatedAt(new Date());
            bf.setCreater(getSessionController().getLoggedUser());

            if (bf.getId() == null) {
                getBillFeeFacade().create(bf);
            }
        }
    }

    @Inject
    private BillBeanController billBean;

    boolean showAllBills;

    public boolean isShowAllBills() {
        return showAllBills;
    }

    public void setShowAllBills(boolean showAllBills) {
        this.showAllBills = showAllBills;
    }

    public void allBills() {
        showAllBills = true;
    }

    public List<Bill> getBills() {
        if (bills == null) {
            if (txtSearch == null || txtSearch.trim().isEmpty()) {
                bills = getBillBean().billsForTheDay(getFromDate(), getToDate(), BillType.OpdBill);
            } else {
                bills = getBillBean().billsFromSearch(txtSearch, getFromDate(), getToDate(), BillType.OpdBill);
            }
            if (bills == null) {
                bills = new ArrayList<>();
            }
        }
        showAllBills = false;
        return bills;
    }

    public List<Bill> getColBills() {
        if (bills == null) {
            if (txtSearch == null || txtSearch.trim().isEmpty()) {
                bills = getBillBean().billsForTheDay(getFromDate(), getToDate(), BillType.LabBill);
            } else {
                bills = getBillBean().billsFromSearch(txtSearch, getFromDate(), getToDate(), BillType.LabBill);
            }
            if (bills == null) {
                bills = new ArrayList<>();
            }
        }
        showAllBills = false;
        return bills;
    }

    public List<Bill> getPos() {
        if (bills == null) {
            if (txtSearch == null || txtSearch.trim().isEmpty()) {
                bills = getBillBean().billsForTheDay(getFromDate(), getToDate(), BillType.PharmacyOrder);
            } else {
                bills = getBillBean().billsFromSearch(txtSearch, getFromDate(), getToDate(), BillType.PharmacyOrder);
            }
            if (bills == null) {
                bills = new ArrayList<>();
            }
        }
        return bills;
    }

    public List<Bill> getSales() {
        if (bills == null) {
            if (txtSearch == null || txtSearch.trim().isEmpty()) {
                bills = getBillBean().billsForTheDay(getFromDate(), getToDate(), BillType.PharmacySale);
            } else {
                bills = getBillBean().billsFromSearch(txtSearch, getFromDate(), getToDate(), BillType.PharmacySale);
            }
            if (bills == null) {
                bills = new ArrayList<>();
            }
        }
        return bills;
    }

    public List<Bill> getPreBills() {
        if (bills == null) {
//            if (txtSearch == null || txtSearch.trim().equals("")) {
            bills = getBillBean().billsForTheDay2(getFromDate(), getToDate(), BillType.PharmacyPre);
//            } else {
//                bills = getBillBean().billsFromSearch2(txtSearch, getFromDate(), getToDate(), BillType.PharmacySale);
//            }
//            if (bills == null) {
//                bills = new ArrayList<>();
//            }
        }
        return bills;
    }

    public void makeNull() {
        refundAmount = 0;
        txtSearch = null;
        bill = null;
        paymentMethod = null;
        paymentScheme = null;
        billForRefund = null;
        fromDate = null;
        toDate = null;
        user = null;
        ////////////////
        refundingItems = null;
        bills = null;
        filteredBill = null;
        selectedBills = null;
        billEntrys = null;
        billItems = null;
        billComponents = null;
        billFees = null;
        tempbillItems = null;
        searchRetaiBills = null;
        lazyBills = null;

    }

    public List<Bill> getPreRefundBills() {
        if (bills == null) {
            //   List<Bill> lstBills;
            String sql;
            Map temMap = new HashMap();
            sql = "select b from RefundBill b where b.billType = :billType"
                    + " and b.createdAt between :fromDate and :toDate and b.retired=false order by b.id desc ";

            temMap.put("billType", BillType.PharmacyPre);
            // temMap.put("refBillType", BillType.PharmacySale);
            temMap.put("toDate", toDate);
            temMap.put("fromDate", fromDate);

            bills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);
            //   bills = getBillBean().billsRefundForTheDay(getFromDate(), getToDate(), BillType.PharmacyPre);

        }
        return bills;
    }

    public List<Bill> getRequests() {
        if (bills == null) {
            if (txtSearch == null || txtSearch.trim().isEmpty()) {
                bills = getBillBean().billsForTheDay(getFromDate(), getToDate(), BillType.PharmacyTransferRequest);
            } else {
                bills = getBillBean().billsFromSearch(txtSearch, getFromDate(), getToDate(), BillType.PharmacyTransferRequest);
            }
            if (bills == null) {
                bills = new ArrayList<>();
            }
        }
        return bills;
    }

    public List<Bill> getGrns() {
        if (bills == null) {
            if (txtSearch == null || txtSearch.trim().isEmpty()) {
                bills = getBillBean().billsForTheDay(getFromDate(), getToDate(), BillType.PharmacyGrnBill);
            } else {
                bills = getBillBean().billsFromSearch(txtSearch, getFromDate(), getToDate(), BillType.PharmacyGrnBill);
            }
            if (bills == null) {
                bills = new ArrayList<>();
            }
        }
        return bills;
    }

    public List<Bill> getInstitutionPaymentBills() {
        if (bills == null) {
            String sql;
            Map temMap = new HashMap();
            if (txtSearch == null || txtSearch.trim().isEmpty()) {
                sql = "SELECT b FROM BilledBill b WHERE b.retired=false and b.id in(Select bt.bill.id From BillItem bt Where bt.referenceBill.billType!=:btp and bt.referenceBill.billType!=:btp2) and b.billType=:type and b.createdAt between :fromDate and :toDate order by b.id";

            } else {
                sql = "select b from BilledBill b where b.retired=false and"
                        + " b.id in(Select bt.bill.id From BillItem bt Where bt.referenceBill.billType!=:btp and bt.referenceBill.billType!=:btp2) "
                        + "and b.billType=:type and b.createdAt between :fromDate and :toDate and ((b.staff.person.name) like :q  or (b.staff.person.phone) like :q  or (b.insId) like :q) order by b.id desc  ";
                temMap.put("q", "%" + txtSearch.toUpperCase() + "%");
            }

            temMap.put("toDate", getToDate());
            temMap.put("fromDate", getFromDate());
            temMap.put("type", BillType.PaymentBill);
            temMap.put("btp", BillType.ChannelPaid);
            temMap.put("btp2", BillType.ChannelCredit);
            bills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP, 100);

            if (bills == null) {
                bills = new ArrayList<>();
            }
        }
        return bills;

    }

    public List<Bill> getChannelPaymentBills() {
        if (bills == null) {
            String sql;
            Map temMap = new HashMap();
            sql = "SELECT b FROM BilledBill b WHERE b.retired=false and b.id in"
                    + "(Select bt.bill.id From BillItem bt Where bt.referenceBill.billType=:btp"
                    + " or bt.referenceBill.billType=:btp2) and b.billType=:type and b.createdAt "
                    + "between :fromDate and :toDate order by b.id";

            temMap.put("toDate", getToDate());
            temMap.put("fromDate", getFromDate());
            temMap.put("type", BillType.PaymentBill);
            temMap.put("btp", BillType.ChannelPaid);
            temMap.put("btp2", BillType.ChannelCredit);
            bills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP, 100);

            if (bills == null) {
                bills = new ArrayList<>();
            }
        }
        return bills;

    }

    public List<Bill> getUserBills() {
        List<Bill> userBills;
        if (getUser() == null) {
            userBills = new ArrayList<>();
        } else {
            userBills = getBillBean().billsFromSearchForUser(txtSearch, getFromDate(), getToDate(), getUser(), BillType.OpdBill);
        }
        if (userBills == null) {
            userBills = new ArrayList<>();
        }
        return userBills;
    }

    public List<Bill> getOpdBills() {
        if (txtSearch == null || txtSearch.trim().isEmpty()) {
            bills = getBillBean().billsForTheDay(fromDate, toDate, BillType.OpdBill);
        } else {
            bills = getBillBean().billsFromSearch(txtSearch, fromDate, toDate, BillType.OpdBill);
        }

        if (bills == null) {
            bills = new ArrayList<>();
        }
        return bills;
    }

    public void setBills(List<Bill> bills) {
        this.bills = bills;
    }

    public String getTxtSearch() {
        return txtSearch;
    }

    public void setTxtSearch(String txtSearch) {
        this.txtSearch = txtSearch;
        recreateModel();
    }

    public Bill getBill() {
        //recreateModel();
        return bill;
    }

    public void setBill(Bill bb) {
        recreateModel();
        if (bb == null) {
            bb = this.bill;
        }
        this.bill = bb;
//        if (bb.getPaymentMethod() != null) {
//            paymentMethod = bb.getPaymentMethod();
//        }

    }

    @EJB
    private com.divudi.service.pharmacy.BhtIssueRequestNativeSqlService bhtIssueRequestNativeSqlService;

    private com.divudi.core.data.dto.pharmacy.BhtIssueRequestPrintDto bhtIssueRequestPrintDto;
    private Long bhtIssueRequestPrintDtoBillId;

    public com.divudi.core.data.dto.pharmacy.BhtIssueRequestPrintDto getBhtIssueRequestPrintDto() {
        if (bill == null || bill.getId() == null) {
            return null;
        }
        if (!bill.getId().equals(bhtIssueRequestPrintDtoBillId)) {
            bhtIssueRequestPrintDto = bhtIssueRequestNativeSqlService.loadPrintDtoByBillId(bill.getId());
            bhtIssueRequestPrintDtoBillId = bill.getId();
            if (bhtIssueRequestPrintDto == null) {
                JsfUtil.addErrorMessage("BHT Issue Request not found");
            }
        }
        return bhtIssueRequestPrintDto;
    }

    // Per-print-job "With Rate" / "Without Rate" choice for the BHT Issue Bill
    // reprint (ward_pharmacy_reprint_bht_issue_bill_reprint.xhtml). Gated by
    // the IPRequestViewRates privilege in the XHTML; defaults to false (no
    // rate) so users never see rates unless they explicitly opt in.
    private boolean printBhtIssueBillWithRate;

    public boolean isPrintBhtIssueBillWithRate() {
        return printBhtIssueBillWithRate;
    }

    public void setPrintBhtIssueBillWithRate(boolean printBhtIssueBillWithRate) {
        this.printBhtIssueBillWithRate = printBhtIssueBillWithRate;
    }

    public String getReturnPage() {
        return returnPage;
    }

    public void setReturnPage(String returnPage) {
        this.returnPage = returnPage;
    }

    public List<BillEntry> getBillEntrys() {
        return billEntrys;
    }

    public void setBillEntrys(List<BillEntry> billEntrys) {
        this.billEntrys = billEntrys;
    }

    public List<BillItem> getBillItems() {
        String sql;
        if (getBill() != null) {
            if (getBill().getRefundedBill() == null) {
                sql = "SELECT b FROM BillItem b WHERE b.retired=false and b.bill.id=" + getBill().getId();
            } else {
                sql = "SELECT b FROM BillItem b WHERE b.retired=false and b.bill.id=" + getBill().getRefundedBill().getId();
            }
            billItems = getBillItemFacede().findByJpql(sql);
            if (billItems == null) {
                billItems = new ArrayList<>();
            }
        }

        return billItems;
    }

    public List<PharmaceuticalBillItem> getPharmacyBillItems() {
        List<PharmaceuticalBillItem> tmp = new ArrayList<>();
        if (getBill() != null) {
            String sql = "SELECT b FROM PharmaceuticalBillItem b WHERE b.billItem.retired=false and b.billItem.bill.id=" + getBill().getId();
            tmp = getPharmaceuticalBillItemFacade().findByJpql(sql);
        }

        return tmp;
    }

    public List<BillComponent> getBillComponents() {
        if (getBill() != null) {
            String sql = "SELECT b FROM BillComponent b WHERE b.retired=false and b.bill.id=" + getBill().getId();
            billComponents = getBillCommponentFacade().findByJpql(sql);
            if (billComponents == null) {
                billComponents = new ArrayList<>();
            }
        }
        return billComponents;
    }

    public List<BillFee> getBillFees() {
        if (getBill() != null) {
            if (billFees == null || billForRefund == null) {
                String sql = "SELECT b FROM BillFee b WHERE b.retired=false and b.bill.id=" + getBill().getId();
                billFees = getBillFeeFacade().findByJpql(sql);
            }
        }

        if (billFees == null) {
            billFees = new ArrayList<>();
        }

        return billFees;
    }

    public List<BillFee> getBillFees(BillItem bi) {

        String sql = "SELECT b FROM BillFee b WHERE b.retired=false and b.billItem=:b ";
        HashMap hm = new HashMap();
        hm.put("b", bi);
        List<BillFee> ls = getBillFeeFacade().findByJpql(sql, hm);

        if (ls == null) {
            ls = new ArrayList<>();
        }

        return ls;
    }

    public List<BillFee> getBillFees2() {
        if (getBill() != null) {
            if (billFees == null) {
                String sql = "SELECT b FROM BillFee b WHERE b.retired=false and b.bill.id=" + getBill().getId();
                billFees = getBillFeeFacade().findByJpql(sql);
            }
        }

        if (billFees == null) {
            billFees = new ArrayList<>();
        }

        return billFees;
    }

    public List<BillFee> getPayingBillFees() {
        if (getBill() != null) {
            String sql = "SELECT b FROM BillFee b WHERE b.retired=false and b.bill.id=" + getBill().getId();
            billFees = getBillFeeFacade().findByJpql(sql);
            if (billFees == null) {
                billFees = new ArrayList<>();
            }

        }

        return billFees;
    }

    public void setBillItems(List<BillItem> billItems) {
        this.billItems = billItems;
    }

    public void setBillComponents(List<BillComponent> billComponents) {
        this.billComponents = billComponents;
    }

    /**
     * Creates a new instance of BillSearch
     */
    public PharmacyBillSearch() {
    }

    public BillNumberGenerator getBillNumberBean() {
        return billNumberBean;
    }

    public void setBillNumberBean(BillNumberGenerator billNumberBean) {
        this.billNumberBean = billNumberBean;
    }

    public BillItemFacade getBillItemFacede() {
        return billItemFacede;
    }

    public void setBillItemFacede(BillItemFacade billItemFacede) {
        this.billItemFacede = billItemFacede;
    }

    public BillComponentFacade getBillCommponentFacade() {
        return billCommponentFacade;
    }

    public void setBillCommponentFacade(BillComponentFacade billCommponentFacade) {
        this.billCommponentFacade = billCommponentFacade;
    }

    private void setRefundAttribute() {
        billForRefund.setBalance(getBill().getBalance());

        billForRefund.setBillDate(Calendar.getInstance().getTime());
        billForRefund.setBillTime(Calendar.getInstance().getTime());
        billForRefund.setCreater(getSessionController().getLoggedUser());
        billForRefund.setCreatedAt(Calendar.getInstance().getTime());

        billForRefund.setBillType(getBill().getBillType());
        billForRefund.setBilledBill(getBill());

        billForRefund.setCatId(getBill().getCatId());
        billForRefund.setCollectingCentre(getBill().getCollectingCentre());
        billForRefund.setCreditCardRefNo(getBill().getCreditCardRefNo());
        billForRefund.setCreditCompany(getBill().getCreditCompany());

        billForRefund.setDepartment(getBill().getDepartment());
        billForRefund.setDeptId(getBill().getDeptId());
        billForRefund.setDiscount(getBill().getDiscount());

        billForRefund.setDiscountPercent(getBill().getDiscountPercent());
        billForRefund.setFromDepartment(getBill().getFromDepartment());
        billForRefund.setFromInstitution(getBill().getFromInstitution());
        billForRefund.setFromStaff(getBill().getFromStaff());

        billForRefund.setInsId(getBill().getInsId());
        billForRefund.setInstitution(getBill().getInstitution());

        billForRefund.setPatient(getBill().getPatient());
        billForRefund.setPatientEncounter(getBill().getPatientEncounter());
        billForRefund.setPaymentMethod(paymentMethod);
        billForRefund.setPaymentScheme(getBill().getPaymentScheme());
        billForRefund.setPaymentSchemeInstitution(getBill().getPaymentSchemeInstitution());

        billForRefund.setReferredBy(getBill().getReferredBy());
        billForRefund.setReferringDepartment(getBill().getReferringDepartment());

        billForRefund.setStaff(getBill().getStaff());

        billForRefund.setToDepartment(getBill().getToDepartment());
        billForRefund.setToInstitution(getBill().getToInstitution());
        billForRefund.setToStaff(getBill().getToStaff());
        billForRefund.setTotal(calTot());
        //Need To Add Net Total Logic
        billForRefund.setNetTotal(billForRefund.getTotal());
    }

    public double calTot() {
        if (getBillFees() == null) {
            return 0.0f;
        }
        double tot = 0.0f;
        for (BillFee f : getBillFees()) {
            tot += f.getFeeValue();
        }
        getBillForRefund().setTotal(tot);
        return tot;
    }

    public RefundBill getBillForRefund() {

        if (billForRefund == null) {
            billForRefund = new RefundBill();
            setRefundAttribute();
        }

        return billForRefund;
    }

    public String viewBill() {
        boolean manageCosting = isManageCostingEnabled();

        if (bill != null) {
            switch (bill.getBillType()) {
                case PharmacyPre:
                case PharmacyBhtPre:
                case PharmacyWholesalePre:
                    return "pharmacy_reprint_bill_sale?faces-redirect=true";
                case PharmacyIssue:
                    return "pharmacy_reprint_bill_unit_issue?faces-redirect=true";
                case PharmacyTransferIssue:
                    return "/pharmacy/pharmacy_reprint_transfer_isssue?faces-redirect=true";
                case PharmacyTransferReceive:
                    return "pharmacy_reprint_transfer_receive?faces-redirect=true";
                case PharmacyPurchaseBill:
                    return "pharmacy_reprint_purchase?faces-redirect=true";
                case PharmacyGrnBill:
                    if (manageCosting) {
                        return "/pharmacy/pharmacy_reprint_grn_with_costing?faces-redirect=true";
                    }
                    return "pharmacy_reprint_grn?faces-redirect=true";
                case PharmacyGrnReturn:
                    return "pharmacy_reprint_grn_return?faces-redirect=true";
                case PurchaseReturn:
                    return "pharmacy_reprint_purchase_return?faces-redirect=true";
                case PharmacyAdjustment:
                    return "pharmacy_reprint_adjustment?faces-redirect=true";
                case PharmacyDonationBill:
                    return "pharmacy_reprint_donation?faces-redirect=true";
                default:
                    return "pharmacy_reprint_bill_sale?faces-redirect=true";
            }
        } else {

            return "";
        }

    }

    public void setBillForRefund(RefundBill billForRefund) {
        this.billForRefund = billForRefund;
    }

    public double getRefundAmount() {
        return refundAmount;
    }

    public void setRefundAmount(double refundAmount) {
        this.refundAmount = refundAmount;
    }

    public WebUserController getWebUserController() {
        return webUserController;
    }

    public void setWebUserController(WebUserController webUserController) {
        this.webUserController = webUserController;
    }

    public boolean isPrintPreview() {
        return printPreview;
    }

    public void setPrintPreview(boolean printPreview) {
        this.printPreview = printPreview;
    }

    @Deprecated
    public boolean isShowAllBillFormats() {
        return showAllBillFormats;
    }

    @Deprecated
    public void setShowAllBillFormats(boolean showAllBillFormats) {
        this.showAllBillFormats = showAllBillFormats;
    }

    @Deprecated
    public String toggleShowAllBillFormats() {
        this.showAllBillFormats = !this.showAllBillFormats;
        return "";
    }

    public List<BillItem> getTempbillItems() {
        if (tempbillItems == null) {
            tempbillItems = new ArrayList<>();
        }
        return tempbillItems;
    }

    public void setTempbillItems(List<BillItem> tempbillItems) {
        this.tempbillItems = tempbillItems;
    }

    public void resetLists() {
        recreateModel();
    }

    public Date getToDate() {
        if (toDate == null) {
            toDate = CommonFunctions.getEndOfDay(new Date());
        }
        return toDate;
    }

    public void setToDate(Date toDate) {
        resetLists();
        this.toDate = toDate;

    }

    public Date getFromDate() {
        if (fromDate == null) {
            fromDate = CommonFunctions.getStartOfDay(new Date());
        }
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        resetLists();
        this.fromDate = fromDate;

    }

    public BillBeanController getBillBean() {
        return billBean;
    }

    public void setBillBean(BillBeanController billBean) {
        this.billBean = billBean;
    }

    public BillFinanceDetailsFacade getBillFinanceDetailsFacade() {
        return billFinanceDetailsFacade;
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public PharmaceuticalBillItemFacade getPharmaceuticalBillItemFacade() {
        return pharmaceuticalBillItemFacade;
    }

    public void setPharmaceuticalBillItemFacade(PharmaceuticalBillItemFacade pharmaceuticalBillItemFacade) {
        this.pharmaceuticalBillItemFacade = pharmaceuticalBillItemFacade;
    }

    public PharmacyBean getPharmacyBean() {
        return pharmacyBean;
    }

    public void setPharmacyBean(PharmacyBean pharmacyBean) {
        this.pharmacyBean = pharmacyBean;
    }

    public ItemBatchFacade getItemBatchFacade() {
        return itemBatchFacade;
    }

    public void setItemBatchFacade(ItemBatchFacade itemBatchFacade) {
        this.itemBatchFacade = itemBatchFacade;
    }

    public List<Bill> getFilteredBill() {
        return filteredBill;
    }

    public void setFilteredBill(List<Bill> filteredBill) {
        this.filteredBill = filteredBill;
    }

    private boolean checkCollectedReported() {
        return false;
    }

    public List<Bill> getSearchRetaiBills() {
        return searchRetaiBills;
    }

    public String importBill() {
        if (file == null || file.getSize() == 0) {
            JsfUtil.addErrorMessage("No JSON file selected.");
            return null;
        }

        String jsonString;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            jsonString = reader.lines().collect(Collectors.joining("\n"));
        } catch (Exception e) {
            JsfUtil.addErrorMessage("Error reading file: " + e.getMessage());
            return null;
        }

        bill = billService.convertJsonToBill(jsonString);
        if (bill == null || bill.getBillTypeAtomic() == null) {
            JsfUtil.addErrorMessage("Invalid JSON structure.");
            return null;
        }

        if (Objects.requireNonNull(bill.getBillTypeAtomic()) == BillTypeAtomic.PHARMACY_GRN) {
            return importGrnBill(bill);
        }
        JsfUtil.addErrorMessage("Bill Type does NOT support import.");
        return null;
    }

    public String importGrnBill(Bill importGrnBill) {
        return grnController.navigateToResiveFromImportGrn(importGrnBill);
    }

    public void setSearchRetaiBills(List<Bill> searchRetaiBills) {
        this.searchRetaiBills = searchRetaiBills;
    }

    public List<Bill> getSelectedBills() {
        if (selectedBills == null) {
            selectedBills = new ArrayList<>();
        }
        return selectedBills;
    }

    public void setSelectedBills(List<Bill> selectedBills) {
        this.selectedBills = selectedBills;
    }

    public StaffService getStaffBean() {
        return staffBean;
    }

    public void setStaffBean(StaffService staffBean) {
        this.staffBean = staffBean;
    }

    public BillFeePaymentFacade getBillFeePaymentFacade() {
        return billFeePaymentFacade;
    }

    public void setBillFeePaymentFacade(BillFeePaymentFacade billFeePaymentFacade) {
        this.billFeePaymentFacade = billFeePaymentFacade;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public UploadedFile getFile() {
        return file;
    }

    public void setFile(UploadedFile file) {
        this.file = file;
    }

    public void prepareEmailDialog() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill");
            return;
        }

        // Set default email if available
        if (bill.getToInstitution() != null && bill.getToInstitution().getEmail() != null) {
            emailRecipient = bill.getToInstitution().getEmail();
        } else {
            emailRecipient = "";
        }
    }

    public void sendPurchaseOrderEmail() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill");
            return;
        }

        if (emailRecipient == null || emailRecipient.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please enter recipient email");
            return;
        }

        String recipient = emailRecipient.trim();
        if (!CommonFunctions.isValidEmail(recipient)) {
            JsfUtil.addErrorMessage("Please enter a valid email address");
            return;
        }

        String body = generatePurchaseOrderHtml();
        if (body == null) {
            JsfUtil.addErrorMessage("Could not generate email body");
            return;
        }

        AppEmail email = new AppEmail();
        email.setCreatedAt(new Date());
        email.setCreater(sessionController.getLoggedUser());
        email.setReceipientEmail(recipient);
        email.setMessageSubject("Purchase Order");
        email.setMessageBody(body);
        email.setDepartment(sessionController.getLoggedUser().getDepartment());
        email.setInstitution(sessionController.getLoggedUser().getInstitution());
        email.setBill(bill);
        email.setMessageType(MessageType.Marketing);
        email.setSentSuccessfully(false);
        email.setPending(true);
        emailFacade.create(email);

        try {
            boolean success = emailManagerEjb.sendEmail(
                    java.util.Collections.singletonList(recipient),
                    body,
                    "Purchase Order",
                    true
            );
            email.setSentSuccessfully(success);
            email.setPending(!success);
            if (success) {
                email.setSentAt(new Date());
                JsfUtil.addSuccessMessage("Email Sent Successfully");
            } else {
                JsfUtil.addErrorMessage("Sending Email Failed");
            }
            emailFacade.edit(email);
        } catch (Exception ex) {
            JsfUtil.addErrorMessage("Sending Email Failed");
        }
    }

    private String generatePurchaseOrderHtml() {
        try {
            javax.faces.context.FacesContext fc = javax.faces.context.FacesContext.getCurrentInstance();
            javax.faces.component.UIComponent comp = fc.getViewRoot().findComponent("gpBillPreview");
            if (comp == null) {
                return null;
            }
            java.io.StringWriter sw = new java.io.StringWriter();
            javax.faces.context.ResponseWriter original = fc.getResponseWriter();
            javax.faces.context.ResponseWriter rw = fc.getRenderKit().createResponseWriter(sw, null, "UTF-8");
            fc.setResponseWriter(rw);
            comp.encodeAll(fc);
            fc.setResponseWriter(original);
            return sw.toString();
        } catch (Exception e) {
            return null;
        }
    }

    public EmailFacade getEmailFacade() {
        return emailFacade;
    }

    public void setEmailFacade(EmailFacade emailFacade) {
        this.emailFacade = emailFacade;
    }

    public EmailManagerEjb getEmailManagerEjb() {
        return emailManagerEjb;
    }

    public void setEmailManagerEjb(EmailManagerEjb emailManagerEjb) {
        this.emailManagerEjb = emailManagerEjb;
    }

    public String getEmailRecipient() {
        return emailRecipient;
    }

    public void setEmailRecipient(String emailRecipient) {
        this.emailRecipient = emailRecipient;
    }

    /**
     * Navigate to Return Items Only page (Payment will be released at the
     * cashier)
     */
    public String navigateToReturnItemsOnly() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        if (bill.isCancelled()) {
            JsfUtil.addErrorMessage("Cancelled bills cannot be returned");
            return null;
        }
        // Check if credit has been partially or fully settled
        if (bill.getPaymentMethod() == PaymentMethod.Credit){
            if (bill.getPaidAmount() > 0) {
                JsfUtil.addErrorMessage("Cannot return items for bills with partially or fully settled credit. Please contact the administrator.");
                return null;
            }
        }
        
        // Same path as the menu: checks department and return policy, and builds the item list
        preReturnController.setBill(bill);
        return preReturnController.navigateToReturnRetailSaleItemsOnly();
    }

    /**
     * Navigate to Return Goods and Payment page (Will take goods and return
     * payments)
     */
    public String navigateToReturnGoodsAndPayment() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        if (bill.isCancelled()) {
            JsfUtil.addErrorMessage("Cancelled bills cannot be returned");
            return null;
        }
        // Check if credit has been partially or fully settled
        if (bill.getPaymentMethod() == PaymentMethod.Credit){
            if (bill.getPaidAmount() > 0) {
                JsfUtil.addErrorMessage("Cannot return items for bills with partially or fully settled credit. Please contact the administrator.");
                return null;
            }
        }     
        // Set the bill in SaleReturnController and navigate directly to return process
        saleReturnController.setBill(bill);
        return saleReturnController.navigateToReturnItemsAndPaymentsForPharmacyRetailSale();
    }

    /**
     * Navigate back to the reprint bill page from return pages
     */
    public String navigateBackToReprintBill() {
        return "/pharmacy/pharmacy_reprint_bill_sale_cashier?faces-redirect=true";
    }

    /**
     * Navigate to search sale pre bill page
     */
    public String navigateToSearchSalePreBill() {
        return "/pharmacy/pharmacy_search_sale_pre_bill?faces-redirect=true";
    }

    public String navigateToViewPharmacyDisposalIssueBill() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected.");
            return null;
        }
        // Disposal issues share the generic unit-issue reprint view.
        return "/pharmacy/pharmacy_reprint_bill_unit_issue?faces-redirect=true";
    }

    public String navigateToViewPharmacyDisposalReturnBill() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected.");
            return null;
        }
        // Navigate to disposal return reprint page
        return "/pharmacy/pharmacy_disposal_return_reprint?faces-redirect=true";
    }

    public String navigateToViewPharmacyIssueBill() {
        System.out.println("navigateToViewPharmacyIssueBill");
        if (bill == null) {
            JsfUtil.addErrorMessage("No Bill Selected.");
            return null;
        }
        // Navigate to pharmacy issue view page with transfer issue print formats
        return "/pharmacy/pharmacy_issue_view?faces-redirect=true";
    }

    /**
     * Navigation helper for DTO-based transfer issue tables; loads the full
     * Bill from the id set via {@link #setBillId(Long)}.
     */
    public String navigateToViewPharmacyTransferIssueById() {
        if (billId == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return null;
        }
        Bill selectedBill = billService.reloadBill(billId);
        if (selectedBill == null) {
            JsfUtil.addErrorMessage("Bill not found");
            return null;
        }
        if (selectedBill.getBillType() != BillType.PharmacyTransferIssue) {
            JsfUtil.addErrorMessage("Invalid Bill Type");
            return null;
        }
        bill = selectedBill;
        return "/pharmacy/pharmacy_reprint_transfer_isssue?faces-redirect=true";
    }

    /**
     * Bill id used by DTO report tables to fetch a bill directly.
     */
    public Long getBillId() {
        return billId;
    }

    public void setBillId(Long billId) {
        this.billId = billId;
        // A list selects another bill through this setter: its pages start without the preview.
        printPreview = false;
        if (billId != null) {
            this.bill = billService.reloadBill(billId);
        } else {
            this.bill = null;
        }
    }

    public List<PharmacySaleSearchDTO> getSaleBillDtos() {
        return saleBillDtos;
    }

    public void setSaleBillDtos(List<PharmacySaleSearchDTO> saleBillDtos) {
        this.saleBillDtos = saleBillDtos;
    }

    // -----------------------------------------------------------------------
    // Pharmacy Bill Search criteria (issue #24250)
    // -----------------------------------------------------------------------

    /**
     * Optional criteria applied by {@link #applyCriteria(String, Map)} to the
     * fetch*SearchDtos queries. They are only set for the duration of a
     * {@link #searchPharmacyBills} call, so every other caller of those fetch
     * methods runs its query unchanged.
     */
    private com.divudi.core.data.BillTypeAtomic criteriaBillTypeAtomic;
    private com.divudi.core.data.BillType criteriaBillType;
    private com.divudi.core.entity.Item criteriaItem;
    private String criteriaItemName;
    private String criteriaItemCode;

    private static final java.util.regex.Pattern BILL_SUBCLASS_FROM
            = java.util.regex.Pattern.compile("FROM (BilledBill|PreBill|CancelledBill|RefundBill) b ");
    private static final java.util.regex.Pattern BILL_TYPE_CONDITION
            = java.util.regex.Pattern.compile("b\\.billType = :(\\w+)");
    private static final java.util.regex.Pattern BILL_TYPE_ATOMIC_IN_CONDITION
            = java.util.regex.Pattern.compile("b\\.billTypeAtomic IN :(\\w+)");

    /**
     * Narrows a bill search query to the current criteria.
     * <ul>
     * <li>Bill type atomic: replaces the query's bill type (or atomic list)
     * condition with {@code b.billTypeAtomic = :criteriaBta} and widens the
     * entity to {@code Bill}, because cancellation / refund atomics are saved
     * under several bill types and bill classes.</li>
     * <li>Item: keeps only bills that contain a non-retired bill item for that
     * item.</li>
     * </ul>
     * With no criteria set the query is returned unchanged.
     */
    private String applyCriteria(String sql, Map<String, Object> m) {
        String typeCondition = null;
        if (criteriaBillTypeAtomic != null) {
            typeCondition = "b.billTypeAtomic = :criteriaBta";
            m.put("criteriaBta", criteriaBillTypeAtomic);
        } else if (criteriaBillType != null) {
            typeCondition = "b.billType = :criteriaBt";
            m.put("criteriaBt", criteriaBillType);
        }
        if (typeCondition != null) {
            sql = BILL_SUBCLASS_FROM.matcher(sql).replaceFirst("FROM Bill b ");
            java.util.regex.Matcher bt = BILL_TYPE_CONDITION.matcher(sql);
            java.util.regex.Matcher bta = BILL_TYPE_ATOMIC_IN_CONDITION.matcher(sql);
            if (bt.find()) {
                m.remove(bt.group(1));
                sql = bt.replaceFirst(typeCondition);
            } else if (bta.find()) {
                m.remove(bta.group(1));
                sql = bta.replaceFirst(typeCondition);
            } else {
                sql = sql.replaceFirst("WHERE ", "WHERE " + typeCondition + " AND ");
            }
        }
        if (criteriaItem != null) {
            String itemCondition = " AND b.id IN (SELECT cbi.bill.id FROM BillItem cbi "
                    + "WHERE cbi.retired = false AND cbi.item = :criteriaItem) ";
            int orderBy = sql.lastIndexOf(" ORDER BY ");
            sql = orderBy >= 0
                    ? sql.substring(0, orderBy) + itemCondition + sql.substring(orderBy)
                    : sql + itemCondition;
            m.put("criteriaItem", criteriaItem);
        }
        // Free-text item name / code (issue #24366): partial, case-insensitive;
        // pack (AMPP) lines also match on their AMP's name / code.
        if (criteriaItemName != null) {
            sql = insertBeforeOrderBy(sql, " AND b.id IN (SELECT nbi.bill.id FROM BillItem nbi "
                    + "LEFT JOIN nbi.item nit LEFT JOIN nit.amp namp "
                    + "WHERE nbi.retired = false "
                    + "AND (UPPER(nit.name) LIKE :criteriaItemName OR UPPER(namp.name) LIKE :criteriaItemName)) ");
            m.put("criteriaItemName", "%" + criteriaItemName.toUpperCase() + "%");
        }
        if (criteriaItemCode != null) {
            sql = insertBeforeOrderBy(sql, " AND b.id IN (SELECT kbi.bill.id FROM BillItem kbi "
                    + "LEFT JOIN kbi.item kit LEFT JOIN kit.amp kamp "
                    + "WHERE kbi.retired = false "
                    + "AND (UPPER(kit.code) LIKE :criteriaItemCode OR UPPER(kamp.code) LIKE :criteriaItemCode)) ");
            m.put("criteriaItemCode", "%" + criteriaItemCode.toUpperCase() + "%");
        }
        return sql;
    }

    /**
     * Bill class condition for the GRN Return and Purchase Return queries
     * (issue #24366). Legacy returns are saved as BilledBill; the return
     * workflows (GrnReturnWorkflowController, DirectPurchaseReturnWorkflowController)
     * save RefundBill and mark it completed only on approval, so unapproved
     * workflow drafts are always excluded. With no bill type atomic selected the
     * query is also limited to BilledBill / RefundBill so cancellations
     * (CancelledBill) are not listed as returns; with an atomic selected,
     * {@link #applyCriteria} filters on it instead, so a cancellation atomic
     * still finds its CancelledBill rows.
     *
     * @return JPQL fragment ending with a space
     */
    private String returnBillClassCondition(Map<String, Object> m) {
        m.put("refundClass", com.divudi.core.entity.RefundBill.class);
        String condition = "AND NOT (TYPE(b) = :refundClass AND b.completed = false) ";
        if (criteriaBillTypeAtomic == null) {
            m.put("billedClass", com.divudi.core.entity.BilledBill.class);
            condition += "AND (TYPE(b) = :billedClass OR TYPE(b) = :refundClass) ";
        }
        return condition;
    }

    private String insertBeforeOrderBy(String sql, String condition) {
        int orderBy = sql.lastIndexOf(" ORDER BY ");
        return orderBy >= 0
                ? sql.substring(0, orderBy) + condition + sql.substring(orderBy)
                : sql + condition;
    }

    private static String trimToNull(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }

    /**
     * Which result table the Pharmacy Bill Search pages render for the last
     * {@link #searchPharmacyBills} call — matches the composites in
     * {@code resources/pharmacy/search/}.
     */
    private String resultView;

    private List<com.divudi.core.data.dto.PharmacyBillSearchGenericDTO> genericSearchDtos;

    /**
     * Single entry point for the Pharmacy Bill Search pages (by bill type, by
     * bill type atomic, and by item). Picks the result table for the selected
     * type and fills its DTO list.
     *
     * @param billType bill type (bill type page); ignored when an atomic is given
     * @param billTypeAtomic bill type atomic (atomic and item pages), may be null
     * @param item only bills containing this item, may be null
     * @param maxResult maximum rows; 0 or negative means unlimited
     */
    public void searchPharmacyBills(com.divudi.core.data.BillType billType,
            com.divudi.core.data.BillTypeAtomic billTypeAtomic,
            com.divudi.core.entity.Item item,
            int maxResult) {
        searchPharmacyBills(billType, billTypeAtomic, item, null, null, maxResult);
    }

    /**
     * As {@link #searchPharmacyBills(com.divudi.core.data.BillType, com.divudi.core.data.BillTypeAtomic, com.divudi.core.entity.Item, int)},
     * additionally keeping only bills with an item whose name / code contains
     * the given text (issue #24366).
     *
     * @param itemName partial item name, may be null or blank
     * @param itemCode partial item code, may be null or blank
     */
    public void searchPharmacyBills(com.divudi.core.data.BillType billType,
            com.divudi.core.data.BillTypeAtomic billTypeAtomic,
            com.divudi.core.entity.Item item,
            String itemName,
            String itemCode,
            int maxResult) {
        com.divudi.core.data.BillType bt = billTypeAtomic != null ? billTypeAtomic.getBillType() : billType;
        resultView = resolveResultView(bt, billTypeAtomic);
        if (resultView == null) {
            return;
        }
        criteriaBillTypeAtomic = billTypeAtomic;
        // A dedicated table's query may be fixed to a different bill type (e.g. the
        // GRN payment query uses GrnPaymentPre, the adjustment query an atomic list),
        // so force the selected bill type when searching by bill type.
        criteriaBillType = billTypeAtomic == null && !fetchFiltersOnBillType(resultView, bt) ? bt : null;
        criteriaItem = item;
        criteriaItemName = trimToNull(itemName);
        criteriaItemCode = trimToNull(itemCode);
        try {
            switch (resultView) {
                case "sale":
                    fetchSaleSearchDtosFromNativeBills(maxResult);
                    break;
                case "transferRequest":
                    fetchTransferRequestSearchDtos(maxResult);
                    break;
                case "transferIssue":
                    fetchTransferIssueSearchDtos(maxResult);
                    break;
                case "transferReceive":
                    fetchTransferReceiveSearchDtos(maxResult);
                    break;
                case "preBill":
                    fetchPreBillSearchDtos(maxResult);
                    break;
                case "wholeSale":
                    fetchWholeSaleSearchDtos(maxResult);
                    break;
                case "poRequest":
                    fetchPoRequestSearchDtos(maxResult);
                    break;
                case "poApprove":
                    fetchPoApproveSearchDtos(maxResult);
                    break;
                case "grn":
                    fetchGrnSearchDtos(maxResult);
                    break;
                case "purchase":
                    fetchPurchaseSearchDtos(maxResult);
                    break;
                case "grnReturn":
                    fetchGrnReturnSearchDtos(maxResult);
                    break;
                case "returnWithoutTraising":
                    fetchReturnWithoutTraisingSearchDtos(maxResult);
                    break;
                case "issue":
                    fetchIssueSearchDtos(maxResult);
                    break;
                case "adjustment":
                    fetchAdjustmentSearchDtos(maxResult);
                    break;
                case "grnPayment":
                    fetchGrnPaymentSearchDtos(maxResult);
                    break;
                case "purchaseReturn":
                    fetchPurchaseReturnSearchDtos(maxResult);
                    break;
                default:
                    fetchGenericSearchDtos(bt, maxResult);
            }
        } finally {
            criteriaBillTypeAtomic = null;
            criteriaBillType = null;
            criteriaItem = null;
            criteriaItemName = null;
            criteriaItemCode = null;
        }
    }

    /**
     * Whether the fetch behind a result view already filters on the given bill
     * type by itself. Where it does not (a query fixed to another bill type),
     * {@link #searchPharmacyBills} narrows it to the selected bill type.
     */
    private boolean fetchFiltersOnBillType(String view, com.divudi.core.data.BillType bt) {
        switch (view) {
            case "grnPayment":
                return bt == com.divudi.core.data.BillType.GrnPaymentPre;
            case "adjustment":
                return bt == com.divudi.core.data.BillType.PharmacyAdjustment;
            default:
                return true;
        }
    }

    private String resolveResultView(com.divudi.core.data.BillType bt, com.divudi.core.data.BillTypeAtomic bta) {
        if (bt == null) {
            return null;
        }
        // These inward request flows are declared PharmacyIssue but stored as PreBill/RefundBill/BilledBill
        // with billType PharmacyBhtPre, so the "issue" view (BilledBill + PharmacyIssue) never finds them.
        if (bta == com.divudi.core.data.BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD
                || bta == com.divudi.core.data.BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_CANCELLATION
                || bta == com.divudi.core.data.BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD_RETURN
                || bta == com.divudi.core.data.BillTypeAtomic.ACCEPT_ISSUED_MEDICINE_INWARD
                || bta == com.divudi.core.data.BillTypeAtomic.ACCEPT_RETURN_MEDICINE_INWARD
                || bta == com.divudi.core.data.BillTypeAtomic.RETURN_MEDICINE_INWARD_CANCELLATION) {
            return "generic";
        }
        if (bta == com.divudi.core.data.BillTypeAtomic.PHARMACY_ORDER_APPROVAL
                || bta == com.divudi.core.data.BillTypeAtomic.PHARMACY_ORDER_APPROVAL_CANCELLED) {
            return "poApprove";
        }
        switch (bt) {
            case PharmacySale:
                return "sale";
            case PharmacyTransferRequest:
                return "transferRequest";
            case PharmacyTransferIssue:
                return "transferIssue";
            case PharmacyTransferReceive:
                return "transferReceive";
            case PharmacyPre:
                return "preBill";
            case PharmacyWholeSale:
                return "wholeSale";
            case PharmacyOrder:
                return "poRequest";
            case PharmacyOrderApprove:
                return "poApprove";
            case PharmacyGrnBill:
                return "grn";
            case PharmacyPurchaseBill:
                return "purchase";
            case PharmacyGrnReturn:
                return "grnReturn";
            case PharmacyReturnWithoutTraising:
                return "returnWithoutTraising";
            case PharmacyIssue:
                return "issue";
            case PharmacyAdjustment:
            case PharmacyStockAdjustmentBill:
                return "adjustment";
            case GrnPaymentPre:
            case GrnPayment:
                return "grnPayment";
            case PurchaseReturn:
                return "purchaseReturn";
            default:
                return "generic";
        }
    }

    /**
     * Fetches bills of any type as {@link com.divudi.core.data.dto.PharmacyBillSearchGenericDTO}
     * for types that have no dedicated result table (issue #24250).
     */
    @SuppressWarnings("unchecked")
    public void fetchGenericSearchDtos(com.divudi.core.data.BillType billType, int maxResult) {
        Map<String, Object> m = new HashMap<>();
        m.put("bt", billType);
        m.put("fd", searchController.getFromDate());
        m.put("td", searchController.getToDate());
        m.put("dep", sessionController.getDepartment());
        String sql = "SELECT new com.divudi.core.data.dto.PharmacyBillSearchGenericDTO("
                + "b.id, COALESCE(b.deptId, ''), b.billType, b.billTypeAtomic, b.createdAt, "
                + "COALESCE(creatorPerson.name, ''), "
                + "COALESCE(fromDep.name, ''), COALESCE(toDep.name, ''), "
                + "COALESCE(fromIns.name, ''), COALESCE(toIns.name, ''), "
                + "COALESCE(patientPerson.name, ''), COALESCE(enc.bhtNo, ''), "
                + "b.netTotal, b.cancelled, b.refunded, COALESCE(b.comments, '')) "
                + "FROM Bill b "
                + "LEFT JOIN b.creater creater "
                + "LEFT JOIN creater.webUserPerson creatorPerson "
                + "LEFT JOIN b.fromDepartment fromDep "
                + "LEFT JOIN b.toDepartment toDep "
                + "LEFT JOIN b.fromInstitution fromIns "
                + "LEFT JOIN b.toInstitution toIns "
                + "LEFT JOIN b.patient patient "
                + "LEFT JOIN patient.person patientPerson "
                + "LEFT JOIN b.patientEncounter enc "
                + "WHERE b.billType = :bt "
                + "AND b.createdAt BETWEEN :fd AND :td "
                + "AND b.department = :dep "
                + "AND b.retired = false "
                + "ORDER BY b.createdAt DESC";
        sql = applyCriteria(sql, m);
        if (maxResult > 0) {
            genericSearchDtos = (List<com.divudi.core.data.dto.PharmacyBillSearchGenericDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            genericSearchDtos = (List<com.divudi.core.data.dto.PharmacyBillSearchGenericDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (genericSearchDtos == null) {
            genericSearchDtos = new ArrayList<>();
        }
    }

    public String getResultView() {
        return resultView;
    }

    public void setResultView(String resultView) {
        this.resultView = resultView;
    }

    /** Hides the previous result table when the search type changes. */
    public void clearResultView() {
        this.resultView = null;
    }

    public List<com.divudi.core.data.dto.PharmacyBillSearchGenericDTO> getGenericSearchDtos() {
        return genericSearchDtos;
    }

    public void setGenericSearchDtos(List<com.divudi.core.data.dto.PharmacyBillSearchGenericDTO> genericSearchDtos) {
        this.genericSearchDtos = genericSearchDtos;
    }

    /**
     * Fetches PHARMACY_RETAIL_SALE and PHARMACY_RETAIL_SALE_PREBILL_SETTLED_AT_CASHIER bills as DTOs.
     * <p>
     * Uses COALESCE on every nullable LEFT JOIN string field so that bills whose
     * creator, patient, referredBy or paymentScheme is null are still included in
     * the result set instead of being silently dropped by JPQL.
     *
     * @param maxResult the maximum number of rows to return; 0 or negative means unlimited
     */
    @SuppressWarnings("unchecked")
    public void fetchSaleSearchDtosFromNativeBills(int maxResult) {
        List<com.divudi.core.data.BillTypeAtomic> btas = new ArrayList<>();
        btas.add(com.divudi.core.data.BillTypeAtomic.PHARMACY_RETAIL_SALE);
        btas.add(com.divudi.core.data.BillTypeAtomic.PHARMACY_RETAIL_SALE_PREBILL_SETTLED_AT_CASHIER);
        Map<String, Object> m = new HashMap<>();
        m.put("btas", btas);
        m.put("fd", searchController.getFromDate());
        m.put("td", searchController.getToDate());
        m.put("ins", sessionController.getInstitution());
        m.put("ldep", sessionController.getLoggedUser().getDepartment());

        // COALESCE on every nullable LEFT JOIN string prevents rows from being
        // silently dropped when any joined relationship is null (JPQL behaviour).
        String sql = "SELECT new com.divudi.core.data.dto.PharmacySaleSearchDTO("
                + "b.id, b.deptId, b.department.name, b.createdAt, "
                + "COALESCE(creatorPerson.name, ''), "
                + "COALESCE(patientPerson.name, ''), "
                + "COALESCE(refDoctorPerson.name, ''), "
                + "b.paymentMethod, "
                + "COALESCE(ps.name, ''), "
                + "b.total, b.discount, b.netTotal, "
                + "b.refunded, b.cancelled, "
                + "COALESCE(b.comments, '')) "
                + "FROM Bill b "
                + "LEFT JOIN b.creater creater "
                + "LEFT JOIN creater.webUserPerson creatorPerson "
                + "LEFT JOIN b.patient patient "
                + "LEFT JOIN patient.person patientPerson "
                + "LEFT JOIN b.referredBy referredBy "
                + "LEFT JOIN referredBy.person refDoctorPerson "
                + "LEFT JOIN b.paymentScheme ps "
                + "WHERE b.billTypeAtomic IN :btas "
                + "AND b.createdAt BETWEEN :fd AND :td "
                + "AND b.institution = :ins "
                + "AND b.department = :ldep";

        if (searchController.getSearchKeyword().getPatientName() != null && !searchController.getSearchKeyword().getPatientName().trim().isEmpty()) {
            sql += " AND patientPerson.name LIKE :patientName";
            m.put("patientName", "%" + searchController.getSearchKeyword().getPatientName().trim() + "%");
        }
        if (searchController.getSearchKeyword().getBillNo() != null && !searchController.getSearchKeyword().getBillNo().trim().isEmpty()) {
            sql += " AND b.deptId LIKE :billNo";
            m.put("billNo", "%" + searchController.getSearchKeyword().getBillNo().trim() + "%");
        }
        if (searchController.getSearchKeyword().getDepartment() != null && !searchController.getSearchKeyword().getDepartment().trim().isEmpty()) {
            sql += " AND b.department.name LIKE :dep";
            m.put("dep", "%" + searchController.getSearchKeyword().getDepartment().trim() + "%");
        }
        if (searchController.getSearchKeyword().getPatientPhone() != null && !searchController.getSearchKeyword().getPatientPhone().trim().isEmpty()) {
            sql += " AND patientPerson.phone LIKE :phone";
            m.put("phone", "%" + searchController.getSearchKeyword().getPatientPhone().trim() + "%");
        }
        if (searchController.getPaymentMethod() != null) {
            sql += " AND b.paymentMethod = :pay";
            m.put("pay", searchController.getPaymentMethod());
        }
        if (searchController.getSearchKeyword().getNetTotal() != null && !searchController.getSearchKeyword().getNetTotal().trim().isEmpty()) {
            sql += JsfUtil.exactAmountFilter("b.netTotal", "netTotal", searchController.getSearchKeyword().getNetTotal(), "Net Total", m);
        }
        if (searchController.getSearchKeyword().getTotal() != null && !searchController.getSearchKeyword().getTotal().trim().isEmpty()) {
            sql += JsfUtil.exactAmountFilter("b.total", "total", searchController.getSearchKeyword().getTotal(), "Total", m);
        }

        sql += " ORDER BY b.createdAt DESC";

        sql = applyCriteria(sql, m);
        if (maxResult > 0) {
            saleBillDtos = (List<PharmacySaleSearchDTO>) billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            saleBillDtos = (List<PharmacySaleSearchDTO>) billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (saleBillDtos == null) {
            saleBillDtos = new ArrayList<>();
        }
    }

    /**
     * @deprecated Use {@link #fetchSaleSearchDtosFromNativeBills(int)} which
     * accepts an explicit row limit from {@code searchController.getMaxResult()}.
     * Kept for backward compatibility with existing callers
     * ({@code SearchController.createPharmacyRetailBills()} and
     * {@code createPharmacyRetailAllBills()}).
     */
    @Deprecated
    public void fetchSaleSearchDtosFromNativeBills(boolean maxNum) {
        fetchSaleSearchDtosFromNativeBills(maxNum ? 25 : 0);
    }

    public List<com.divudi.core.data.dto.PharmacySaleBillItemSearchDTO> getSaleBillItemDtos() {
        return saleBillItemDtos;
    }

    public void setSaleBillItemDtos(List<com.divudi.core.data.dto.PharmacySaleBillItemSearchDTO> saleBillItemDtos) {
        this.saleBillItemDtos = saleBillItemDtos;
    }

    /**
     * Fetches pharmacy retail sale bill items (via PreBill -> BilledBill) as DTOs.
     * Used by pharmacy_search_sale_bill_item.xhtml (issue #21792).
     *
     * @param maxResult the maximum number of rows to return; 0 or negative means unlimited
     */
    @SuppressWarnings("unchecked")
    public void fetchSaleBillItemSearchDtos(int maxResult) {
        Map<String, Object> m = new HashMap<>();
        m.put("class", com.divudi.core.entity.PreBill.class);
        m.put("rClass", com.divudi.core.entity.BilledBill.class);
        m.put("bType", com.divudi.core.data.BillType.PharmacyPre);
        m.put("rBType", com.divudi.core.data.BillType.PharmacySale);
        m.put("fromDate", searchController.getFromDate());
        m.put("toDate", searchController.getToDate());
        m.put("ins", sessionController.getInstitution());
        m.put("ldep", sessionController.getLoggedUser().getDepartment());

        String sql = "SELECT new com.divudi.core.data.dto.PharmacySaleBillItemSearchDTO("
                + "rb.id, rb.deptId, rb.createdAt, "
                + "it.id, COALESCE(it.name, ''), COALESCE(it.code, ''), "
                + "bi.qty, bi.netValue, "
                + "COALESCE(pp.name, ''), "
                + "rb.cancelled, bi.refunded, lbi.refunded) "
                + "FROM BillItem bi "
                + "JOIN bi.bill b "
                + "JOIN b.referenceBill rb "
                + "LEFT JOIN bi.referanceBillItem lbi "
                + "LEFT JOIN bi.item it "
                + "LEFT JOIN b.patient p "
                + "LEFT JOIN p.person pp "
                + "WHERE type(b) = :class "
                + "AND type(rb) = :rClass "
                + "AND b.institution = :ins "
                + "AND b.department = :ldep "
                + "AND b.billType = :bType "
                + "AND rb.billType = :rBType "
                + "AND rb.createdAt BETWEEN :fromDate AND :toDate";

        if (searchController.getSearchKeyword().getPatientName() != null && !searchController.getSearchKeyword().getPatientName().trim().isEmpty()) {
            sql += " AND pp.name LIKE :patientName";
            m.put("patientName", "%" + searchController.getSearchKeyword().getPatientName().trim().toUpperCase() + "%");
        }
        if (searchController.getSearchKeyword().getBillNo() != null && !searchController.getSearchKeyword().getBillNo().trim().isEmpty()) {
            sql += " AND rb.deptId LIKE :billNo";
            m.put("billNo", "%" + searchController.getSearchKeyword().getBillNo().trim().toUpperCase() + "%");
        }
        if (searchController.getSearchKeyword().getTotal() != null && !searchController.getSearchKeyword().getTotal().trim().isEmpty()) {
            try {
                double total = Double.parseDouble(searchController.getSearchKeyword().getTotal().trim());
                sql += " AND bi.netValue = :total";
                m.put("total", total);
            } catch (NumberFormatException e) {
                // ignore invalid numeric input, skip filter
            }
        }
        if (searchController.getSearchKeyword().getItemName() != null && !searchController.getSearchKeyword().getItemName().trim().isEmpty()) {
            sql += " AND it.name LIKE :itm";
            m.put("itm", "%" + searchController.getSearchKeyword().getItemName().trim().toUpperCase() + "%");
        }
        if (searchController.getSearchKeyword().getCode() != null && !searchController.getSearchKeyword().getCode().trim().isEmpty()) {
            sql += " AND it.code LIKE :cde";
            m.put("cde", "%" + searchController.getSearchKeyword().getCode().trim().toUpperCase() + "%");
        }

        sql += " ORDER BY bi.id DESC";

        if (maxResult > 0) {
            saleBillItemDtos = (List<com.divudi.core.data.dto.PharmacySaleBillItemSearchDTO>) getBillItemFacade()
                    .findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            saleBillItemDtos = (List<com.divudi.core.data.dto.PharmacySaleBillItemSearchDTO>) getBillItemFacade()
                    .findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (saleBillItemDtos == null) {
            saleBillItemDtos = new ArrayList<>();
        }
        markRowsWhoseBilledItemIsRefunded();
    }

    /**
     * The cashier settle flow copies a pre-bill item into the billed bill with no
     * item level link, and the refund flags the billed item. So the label also
     * shows when the billed bill holds a refunded item for the same item (#24485).
     */
    private void markRowsWhoseBilledItemIsRefunded() {
        if (saleBillItemDtos.isEmpty()) {
            return;
        }
        Map<String, Object> m = new HashMap<>();
        m.put("rClass", com.divudi.core.entity.BilledBill.class);
        m.put("rBType", com.divudi.core.data.BillType.PharmacySale);
        m.put("fromDate", searchController.getFromDate());
        m.put("toDate", searchController.getToDate());
        m.put("ins", sessionController.getInstitution());
        List<?> pairs = getBillItemFacade().findLightsByJpql(
                "SELECT x.bill.id, x.item.id FROM BillItem x "
                + "WHERE x.refunded = true AND x.retired = false "
                + "AND type(x.bill) = :rClass "
                + "AND x.bill.billType = :rBType "
                + "AND x.bill.institution = :ins "
                + "AND x.bill.createdAt BETWEEN :fromDate AND :toDate", m, TemporalType.TIMESTAMP);
        PharmacyItemRefundFlags.applyBilledItemFlags(saleBillItemDtos, PharmacyItemRefundFlags.lineKeys(pairs));
    }

    // -----------------------------------------------------------------------
    // Transfer Request search DTO (issue #21006 / #20299)
    // -----------------------------------------------------------------------

    public List<com.divudi.core.data.dto.PharmacyTransferRequestListDTO> getTransferRequestSearchDtos() {
        return transferRequestSearchDtos;
    }

    public void setTransferRequestSearchDtos(List<com.divudi.core.data.dto.PharmacyTransferRequestListDTO> transferRequestSearchDtos) {
        this.transferRequestSearchDtos = transferRequestSearchDtos;
    }

    /**
     * Fixed part of the transfer request search query, without the optional
     * filters and the ORDER BY clause.
     * <p>
     * The cancellation time and canceller come from the cancel bill through
     * LEFT JOINs. A literal NULL as a constructor argument makes EclipseLink
     * fail when it prepares the query, so none is used.
     */
    static String buildTransferRequestSearchJpql() {
        // 8-param constructor: (billId, deptId, createdAt, fromDepartmentName,
        // creatorName, cancelled, cancelledAt, cancellerName).
        return "SELECT new com.divudi.core.data.dto.PharmacyTransferRequestListDTO("
                + "b.id, b.deptId, b.createdAt, "
                + "COALESCE(b.toDepartment.name, ''), "
                + "COALESCE(creatorPerson.name, ''), "
                + "b.cancelled, "
                + "canBill.createdAt, COALESCE(canCreatorPerson.name, '')) "
                + "FROM Bill b "
                + "LEFT JOIN b.creater creater "
                + "LEFT JOIN creater.webUserPerson creatorPerson "
                + "LEFT JOIN b.cancelledBill canBill "
                + "LEFT JOIN canBill.creater canCreator "
                + "LEFT JOIN canCreator.webUserPerson canCreatorPerson "
                + "WHERE b.billType = :bt "
                + "AND b.createdAt BETWEEN :fd AND :td "
                + "AND b.department = :dep "
                + "AND b.retired = false";
    }

    /**
     * Fetches PharmacyTransferRequest bills as lightweight DTOs.
     * <p>
     * Uses COALESCE on the creator and canceller names (nullable LEFT JOINs) so
     * that bills without a linked Person record are still included.
     *
     * @param maxResult maximum rows to return; 0 or negative means unlimited
     */
    @SuppressWarnings("unchecked")
    public void fetchTransferRequestSearchDtos(int maxResult) {
        Map<String, Object> m = new HashMap<>();
        m.put("bt", com.divudi.core.data.BillType.PharmacyTransferRequest);
        m.put("fd", searchController.getFromDate());
        m.put("td", searchController.getToDate());
        m.put("dep", sessionController.getLoggedUser().getDepartment());

        String sql = buildTransferRequestSearchJpql();

        if (searchController.getSearchKeyword().getBillNo() != null
                && !searchController.getSearchKeyword().getBillNo().trim().isEmpty()) {
            sql += " AND b.deptId LIKE :billNo";
            m.put("billNo", "%" + searchController.getSearchKeyword().getBillNo().trim() + "%");
        }
        if (searchController.getSearchKeyword().getDepartment() != null
                && !searchController.getSearchKeyword().getDepartment().trim().isEmpty()) {
            sql += " AND b.toDepartment.name LIKE :toDep";
            m.put("toDep", "%" + searchController.getSearchKeyword().getDepartment().trim() + "%");
        }
        // The search panel does not show the Net Total filter when the option hides
        // request values, so a value left from another search is ignored.
        if (!configOptionApplicationController.getBooleanValueByKey("Pharmacy Transfer Request - Hide Rates and Values", false)
                && searchController.getSearchKeyword().getNetTotal() != null
                && !searchController.getSearchKeyword().getNetTotal().trim().isEmpty()) {
            sql += JsfUtil.exactAmountFilter("b.netTotal", "netTotal", searchController.getSearchKeyword().getNetTotal(), "Net Total", m);
        }

        sql += " ORDER BY b.createdAt DESC";

        sql = applyCriteria(sql, m);
        if (maxResult > 0) {
            transferRequestSearchDtos = (List<com.divudi.core.data.dto.PharmacyTransferRequestListDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            transferRequestSearchDtos = (List<com.divudi.core.data.dto.PharmacyTransferRequestListDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (transferRequestSearchDtos == null) {
            transferRequestSearchDtos = new ArrayList<>();
        }
    }

    // -----------------------------------------------------------------------
    // Transfer Issue search DTO (issue #21007 / #20299)
    // -----------------------------------------------------------------------

    public List<PharmacyTransferIssueSearchDTO> getTransferIssueSearchDtos() {
        return transferIssueSearchDtos;
    }

    public void setTransferIssueSearchDtos(List<PharmacyTransferIssueSearchDTO> transferIssueSearchDtos) {
        this.transferIssueSearchDtos = transferIssueSearchDtos;
    }

    /**
     * Fetches PharmacyTransferIssue bills as lightweight DTOs.
     * <p>
     * COALESCE is applied to every nullable LEFT JOIN string field so that
     * bills whose creator or staff record is null are still included rather
     * than being silently dropped by JPQL.
     *
     * @param maxResult maximum rows to return; 0 or negative means unlimited
     */
    @SuppressWarnings("unchecked")
    public void fetchTransferIssueSearchDtos(int maxResult) {
        Map<String, Object> m = new HashMap<>();
        m.put("bt", com.divudi.core.data.BillType.PharmacyTransferIssue);
        m.put("fd", searchController.getFromDate());
        m.put("td", searchController.getToDate());
        m.put("dep", sessionController.getLoggedUser().getDepartment());

        // Use BilledBill (not Bill) to exclude CancelledBill subtype rows that
        // share the same BillType. The original fetchPharmacyBillsNew also
        // queried FROM BilledBill and filtered b.cancelled=false.
        String sql = "SELECT new com.divudi.core.data.dto.PharmacyTransferIssueSearchDTO("
                + "b.id, b.deptId, b.createdAt, "
                + "COALESCE(b.toDepartment.name, ''), "
                + "COALESCE(creatorPerson.name, ''), "
                + "COALESCE(staffPerson.name, ''), "
                + "b.cancelled, b.netTotal, COALESCE(b.comments, '')) "
                + "FROM BilledBill b "
                + "LEFT JOIN b.creater creater "
                + "LEFT JOIN creater.webUserPerson creatorPerson "
                + "LEFT JOIN b.toStaff toStaff "
                + "LEFT JOIN toStaff.person staffPerson "
                + "WHERE b.billType = :bt "
                + "AND b.createdAt BETWEEN :fd AND :td "
                + "AND b.department = :dep "
                + "AND b.retired = false";

        if (searchController.getSearchKeyword().getBillNo() != null
                && !searchController.getSearchKeyword().getBillNo().trim().isEmpty()) {
            sql += " AND b.deptId LIKE :billNo";
            m.put("billNo", "%" + searchController.getSearchKeyword().getBillNo().trim() + "%");
        }
        if (searchController.getSearchKeyword().getDepartment() != null
                && !searchController.getSearchKeyword().getDepartment().trim().isEmpty()) {
            sql += " AND b.toDepartment.name LIKE :toDep";
            m.put("toDep", "%" + searchController.getSearchKeyword().getDepartment().trim() + "%");
        }
        if (searchController.getSearchKeyword().getNetTotal() != null
                && !searchController.getSearchKeyword().getNetTotal().trim().isEmpty()) {
            sql += JsfUtil.exactAmountFilter("b.netTotal", "netTotal", searchController.getSearchKeyword().getNetTotal(), "Net Total", m);
        }

        sql += " ORDER BY b.createdAt DESC";

        sql = applyCriteria(sql, m);
        if (maxResult > 0) {
            transferIssueSearchDtos = (List<PharmacyTransferIssueSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            transferIssueSearchDtos = (List<PharmacyTransferIssueSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (transferIssueSearchDtos == null) {
            transferIssueSearchDtos = new ArrayList<>();
        }
    }

    public List<com.divudi.core.data.dto.PharmacyTransferReceivedListDTO> getTransferReceiveSearchDtos() {
        return transferReceiveSearchDtos;
    }

    public void setTransferReceiveSearchDtos(List<com.divudi.core.data.dto.PharmacyTransferReceivedListDTO> transferReceiveSearchDtos) {
        this.transferReceiveSearchDtos = transferReceiveSearchDtos;
    }

    @SuppressWarnings("unchecked")
    public void fetchTransferReceiveSearchDtos(int maxResult) {
        Map<String, Object> m = new HashMap<>();
        m.put("bt", com.divudi.core.data.BillType.PharmacyTransferReceive);
        m.put("fd", searchController.getFromDate());
        m.put("td", searchController.getToDate());
        m.put("dep", sessionController.getLoggedUser().getDepartment());

        // Note: b.insId (institution-wide receive no.) and b.deptId (department-local
        // receive no.) genuinely differ for most PharmacyTransferReceive bills - the
        // pharmacy_transfer_recieve.xhtml "Receive No" column has always read insId, so
        // both are carried here (issue #20523) rather than assuming deptId is equivalent.
        // cancelledBill join + refundedBill join restore the "Cancelled By"/"Cancelled at"
        // and comments detail the composite renders, which the previous 9-arg-constructor
        // call here never populated.
        String sql = "SELECT new com.divudi.core.data.dto.PharmacyTransferReceivedListDTO("
                + "b.id, b.deptId, b.insId, b.createdAt, "
                + "b.cancelled, "
                + "COALESCE(creatorPerson.name, ''), "
                + "b.netTotal, "
                + "COALESCE(cancellerPerson.name, ''), cb.createdAt, "
                + "COALESCE(b.fromDepartment.name, ''), "
                + "COALESCE(staffPerson.name, ''), "
                + "COALESCE(rb.comments, cb.comments, '')) "
                + "FROM BilledBill b "
                + "LEFT JOIN b.creater creater "
                + "LEFT JOIN creater.webUserPerson creatorPerson "
                + "LEFT JOIN b.cancelledBill cb "
                + "LEFT JOIN cb.creater canceller "
                + "LEFT JOIN canceller.webUserPerson cancellerPerson "
                + "LEFT JOIN b.refundedBill rb "
                + "LEFT JOIN b.toStaff toStaff "
                + "LEFT JOIN toStaff.person staffPerson "
                + "WHERE b.billType = :bt "
                + "AND b.createdAt BETWEEN :fd AND :td "
                + "AND b.department = :dep "
                + "AND b.retired = false";

        if (searchController.getSearchKeyword().getBillNo() != null
                && !searchController.getSearchKeyword().getBillNo().trim().isEmpty()) {
            sql += " AND b.deptId LIKE :billNo";
            m.put("billNo", "%" + searchController.getSearchKeyword().getBillNo().trim() + "%");
        }
        if (searchController.getSearchKeyword().getDepartment() != null
                && !searchController.getSearchKeyword().getDepartment().trim().isEmpty()) {
            sql += " AND b.fromDepartment.name LIKE :fromDep";
            m.put("fromDep", "%" + searchController.getSearchKeyword().getDepartment().trim() + "%");
        }
        if (searchController.getSearchKeyword().getNetTotal() != null
                && !searchController.getSearchKeyword().getNetTotal().trim().isEmpty()) {
            sql += JsfUtil.exactAmountFilter("b.netTotal", "netTotal", searchController.getSearchKeyword().getNetTotal(), "Net Total", m);
        }

        sql += " ORDER BY b.createdAt DESC";

        sql = applyCriteria(sql, m);
        if (maxResult > 0) {
            transferReceiveSearchDtos = (List<com.divudi.core.data.dto.PharmacyTransferReceivedListDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            transferReceiveSearchDtos = (List<com.divudi.core.data.dto.PharmacyTransferReceivedListDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (transferReceiveSearchDtos == null) {
            transferReceiveSearchDtos = new ArrayList<>();
        }
    }

    public List<com.divudi.core.data.dto.PharmacyPreBillSearchDTO> getPreBillSearchDtos() {
        return preBillSearchDtos;
    }

    public void setPreBillSearchDtos(List<com.divudi.core.data.dto.PharmacyPreBillSearchDTO> preBillSearchDtos) {
        this.preBillSearchDtos = preBillSearchDtos;
    }

    @SuppressWarnings("unchecked")
    public void fetchPreBillSearchDtos(int maxResult) {
        Map<String, Object> m = new HashMap<>();
        m.put("fd", searchController.getFromDate());
        m.put("td", searchController.getToDate());
        m.put("dep", sessionController.getLoggedUser().getDepartment());

        // Use PreBill (the actual JPA subtype for pharmacy pre-bills) rather than
        // BilledBill; BilledBill has a different discriminator and returns zero rows
        // for pre-bills. LEFT JOIN referenceBill to avoid an implicit INNER JOIN that
        // would drop unsettled pre-bills (referenceBill is nullable).
        String sql = "SELECT new com.divudi.core.data.dto.PharmacyPreBillSearchDTO("
                + "b.id, refBill.id, b.deptId, b.createdAt, "
                + "b.cancelled, cb.createdAt, "
                + "COALESCE(creatorPerson.name, ''), COALESCE(cancellerPerson.name, ''), '', "
                + "b.billTypeAtomic, b.paymentMethod, b.netTotal) "
                + "FROM PreBill b "
                + "LEFT JOIN b.referenceBill refBill "
                + "LEFT JOIN b.creater creater "
                + "LEFT JOIN creater.webUserPerson creatorPerson "
                + "LEFT JOIN b.cancelledBill cb "
                + "LEFT JOIN cb.creater canceller "
                + "LEFT JOIN canceller.webUserPerson cancellerPerson "
                + "WHERE b.createdAt BETWEEN :fd AND :td "
                + "AND b.department = :dep "
                + "AND b.retired = false";

        if (searchController.getSearchKeyword().getBillNo() != null
                && !searchController.getSearchKeyword().getBillNo().trim().isEmpty()) {
            sql += " AND b.deptId LIKE :billNo";
            m.put("billNo", "%" + searchController.getSearchKeyword().getBillNo().trim() + "%");
        }
        if (searchController.getSearchKeyword().getNetTotal() != null
                && !searchController.getSearchKeyword().getNetTotal().trim().isEmpty()) {
            sql += JsfUtil.exactAmountFilter("b.netTotal", "netTotal", searchController.getSearchKeyword().getNetTotal(), "Net Total", m);
        }

        sql += " ORDER BY b.createdAt DESC";

        sql = applyCriteria(sql, m);
        if (maxResult > 0) {
            preBillSearchDtos = (List<com.divudi.core.data.dto.PharmacyPreBillSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            preBillSearchDtos = (List<com.divudi.core.data.dto.PharmacyPreBillSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (preBillSearchDtos == null) {
            preBillSearchDtos = new ArrayList<>();
        }
    }

    public List<com.divudi.core.data.dto.PharmacyWholeSaleSearchDTO> getWholeSaleSearchDtos() {
        return wholeSaleSearchDtos;
    }

    public void setWholeSaleSearchDtos(List<com.divudi.core.data.dto.PharmacyWholeSaleSearchDTO> wholeSaleSearchDtos) {
        this.wholeSaleSearchDtos = wholeSaleSearchDtos;
    }

    public void fetchWholeSaleSearchDtos(int maxResult) {
        Map<String, Object> m = new HashMap<>();
        m.put("bt", com.divudi.core.data.BillType.PharmacyWholeSale);
        m.put("dep", sessionController.getDepartment());
        m.put("fd", searchController.getFromDate());
        m.put("td", searchController.getToDate());
        String sql = "SELECT new com.divudi.core.data.dto.PharmacyWholeSaleSearchDTO("
                + "b.id, b.deptId, b.createdAt, "
                + "COALESCE(creatorPerson.name, ''), "
                + "COALESCE(b.comments, ''), "
                + "b.cancelled) "
                + "FROM BilledBill b "
                + "LEFT JOIN b.creater creater "
                + "LEFT JOIN creater.webUserPerson creatorPerson "
                + "WHERE b.billType = :bt "
                + "AND b.createdAt BETWEEN :fd AND :td "
                + "AND b.department = :dep "
                + "AND b.retired = false";
        sql = applyCriteria(sql, m);
        if (maxResult > 0) {
            wholeSaleSearchDtos =
                    (List<com.divudi.core.data.dto.PharmacyWholeSaleSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            wholeSaleSearchDtos =
                    (List<com.divudi.core.data.dto.PharmacyWholeSaleSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (wholeSaleSearchDtos == null) {
            wholeSaleSearchDtos = new ArrayList<>();
        }
    }

    public List<com.divudi.core.data.dto.PharmacyPurchaseOrderDTO> getPoRequestSearchDtos() {
        return poRequestSearchDtos;
    }

    public void setPoRequestSearchDtos(List<com.divudi.core.data.dto.PharmacyPurchaseOrderDTO> poRequestSearchDtos) {
        this.poRequestSearchDtos = poRequestSearchDtos;
    }

    public void fetchPoRequestSearchDtos(int maxResult) {
        Map<String, Object> m = new HashMap<>();
        m.put("bt", com.divudi.core.data.BillType.PharmacyOrder);
        m.put("dep", sessionController.getDepartment());
        m.put("fd", searchController.getFromDate());
        m.put("td", searchController.getToDate());
        String sql = "SELECT new com.divudi.core.data.dto.PharmacyPurchaseOrderDTO("
                + "b.id, "
                + "COALESCE(b.insId, ''), "
                + "COALESCE(b.deptId, ''), "
                + "b.createdAt, "
                + "COALESCE(b.department.name, ''), "
                + "COALESCE(b.toInstitution.name, ''), "
                + "b.paymentMethod, "
                + "b.cancelled, "
                + "COALESCE(creatorPerson.name, ''), "
                + "b.netTotal) "
                + "FROM BilledBill b "
                + "LEFT JOIN b.creater creater "
                + "LEFT JOIN creater.webUserPerson creatorPerson "
                + "WHERE b.billType = :bt "
                + "AND b.createdAt BETWEEN :fd AND :td "
                + "AND b.department = :dep "
                + "AND b.retired = false "
                + "ORDER BY b.createdAt DESC";
        sql = applyCriteria(sql, m);
        if (maxResult > 0) {
            poRequestSearchDtos =
                    (List<com.divudi.core.data.dto.PharmacyPurchaseOrderDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            poRequestSearchDtos =
                    (List<com.divudi.core.data.dto.PharmacyPurchaseOrderDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (poRequestSearchDtos == null) {
            poRequestSearchDtos = new ArrayList<>();
        }
    }

    public List<com.divudi.core.data.dto.PharmacyPurchaseOrderDTO> getPoApproveSearchDtos() {
        return poApproveSearchDtos;
    }

    public void setPoApproveSearchDtos(List<com.divudi.core.data.dto.PharmacyPurchaseOrderDTO> poApproveSearchDtos) {
        this.poApproveSearchDtos = poApproveSearchDtos;
    }

    public void fetchPoApproveSearchDtos(int maxResult) {
        Map<String, Object> m = new HashMap<>();
        m.put("bt", com.divudi.core.data.BillType.PharmacyOrderApprove);
        m.put("dep", sessionController.getDepartment());
        m.put("fd", searchController.getFromDate());
        m.put("td", searchController.getToDate());
        String sql = "SELECT new com.divudi.core.data.dto.PharmacyPurchaseOrderDTO("
                + "b.id, "
                + "COALESCE(b.deptId, ''), "
                + "refBill.id, "
                + "COALESCE(refBill.insId, ''), "
                + "b.createdAt, "
                + "COALESCE(b.department.name, ''), "
                + "COALESCE(creatorPerson.name, ''), "
                + "COALESCE(b.toInstitution.name, ''), "
                + "b.paymentMethod, "
                + "b.cancelled, "
                + "b.netTotal) "
                + "FROM BilledBill b "
                + "LEFT JOIN b.referenceBill refBill "
                + "LEFT JOIN b.creater creater "
                + "LEFT JOIN creater.webUserPerson creatorPerson "
                + "WHERE b.billType = :bt "
                + "AND b.createdAt BETWEEN :fd AND :td "
                + "AND b.department = :dep "
                + "AND b.retired = false "
                + "ORDER BY b.createdAt DESC";
        sql = applyCriteria(sql, m);
        if (maxResult > 0) {
            poApproveSearchDtos =
                    (List<com.divudi.core.data.dto.PharmacyPurchaseOrderDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            poApproveSearchDtos =
                    (List<com.divudi.core.data.dto.PharmacyPurchaseOrderDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (poApproveSearchDtos == null) {
            poApproveSearchDtos = new ArrayList<>();
        }
    }

    public List<com.divudi.core.data.dto.PharmacyGrnSearchDTO> getGrnSearchDtos() {
        return grnSearchDtos;
    }

    public void setGrnSearchDtos(List<com.divudi.core.data.dto.PharmacyGrnSearchDTO> grnSearchDtos) {
        this.grnSearchDtos = grnSearchDtos;
    }

    public void fetchGrnSearchDtos(int maxResult) {
        Map<String, Object> m = new HashMap<>();
        m.put("bt", com.divudi.core.data.BillType.PharmacyGrnBill);
        m.put("dep", sessionController.getDepartment());
        m.put("fd", searchController.getFromDate());
        m.put("td", searchController.getToDate());
        String sql = "SELECT new com.divudi.core.data.dto.PharmacyGrnSearchDTO("
                + "b.id, "
                + "COALESCE(b.deptId, ''), "
                + "COALESCE(refBill.deptId, ''), "
                + "COALESCE(b.invoiceNumber, ''), "
                + "b.invoiceDate, "
                + "COALESCE(b.fromInstitution.name, ''), "
                + "b.createdAt, "
                + "COALESCE(creatorPerson.name, ''), "
                + "b.paymentMethod, "
                + "b.netTotal, "
                + "b.saleValue, "
                + "b.cancelled) "
                + "FROM BilledBill b "
                + "LEFT JOIN b.referenceBill refBill "
                + "LEFT JOIN b.creater creater "
                + "LEFT JOIN creater.webUserPerson creatorPerson "
                + "WHERE b.billType = :bt "
                + "AND b.createdAt BETWEEN :fd AND :td "
                + "AND b.department = :dep "
                + "AND b.retired = false "
                + "ORDER BY b.createdAt DESC";
        sql = applyCriteria(sql, m);
        if (maxResult > 0) {
            grnSearchDtos =
                    (List<com.divudi.core.data.dto.PharmacyGrnSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            grnSearchDtos =
                    (List<com.divudi.core.data.dto.PharmacyGrnSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (grnSearchDtos == null) {
            grnSearchDtos = new ArrayList<>();
        }
    }

    public List<com.divudi.core.data.dto.PharmacyDirectPurchaseSearchDTO> getPurchaseSearchDtos() {
        return purchaseSearchDtos;
    }

    public void setPurchaseSearchDtos(List<com.divudi.core.data.dto.PharmacyDirectPurchaseSearchDTO> purchaseSearchDtos) {
        this.purchaseSearchDtos = purchaseSearchDtos;
    }

    /**
     * Fetches PharmacyPurchaseBill bills as lightweight DTOs (issue #21013 / #20299).
     * LEFT JOINs on cancelledBill and refundedBill capture cancel/refund metadata
     * without triggering N+1 lazy loads.
     *
     * @param maxResult maximum rows to return; 0 or negative means unlimited
     */
    @SuppressWarnings("unchecked")
    public void fetchPurchaseSearchDtos(int maxResult) {
        Map<String, Object> m = new HashMap<>();
        m.put("bt", com.divudi.core.data.BillType.PharmacyPurchaseBill);
        m.put("fd", searchController.getFromDate());
        m.put("td", searchController.getToDate());
        m.put("dep", sessionController.getLoggedUser().getDepartment());

        String sql = "SELECT new com.divudi.core.data.dto.PharmacyDirectPurchaseSearchDTO("
                + "b.id, "
                + "COALESCE(b.deptId, ''), "
                + "COALESCE(b.invoiceNumber, ''), "
                + "b.invoiceDate, "
                + "b.createdAt, "
                + "COALESCE(creatorPerson.name, ''), "
                + "COALESCE(b.fromInstitution.name, ''), "
                + "b.paymentMethod, "
                + "b.netTotal, "
                + "b.saleValue, "
                + "b.cancelled, "
                + "cb.createdAt, "
                + "COALESCE(cancellerPerson.name, ''), "
                + "COALESCE(cb.comments, ''), "
                + "b.refunded, "
                + "rb.createdAt, "
                + "COALESCE(refunderPerson.name, ''), "
                + "COALESCE(rb.comments, '')) "
                + "FROM BilledBill b "
                + "LEFT JOIN b.creater creater "
                + "LEFT JOIN creater.webUserPerson creatorPerson "
                + "LEFT JOIN b.cancelledBill cb "
                + "LEFT JOIN cb.creater canceller "
                + "LEFT JOIN canceller.webUserPerson cancellerPerson "
                + "LEFT JOIN b.refundedBill rb "
                + "LEFT JOIN rb.creater refunder "
                + "LEFT JOIN refunder.webUserPerson refunderPerson "
                + "WHERE b.billType = :bt "
                + "AND b.createdAt BETWEEN :fd AND :td "
                + "AND b.department = :dep "
                + "AND b.retired = false "
                + "ORDER BY b.createdAt DESC";

        sql = applyCriteria(sql, m);
        if (maxResult > 0) {
            purchaseSearchDtos =
                    (List<com.divudi.core.data.dto.PharmacyDirectPurchaseSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            purchaseSearchDtos =
                    (List<com.divudi.core.data.dto.PharmacyDirectPurchaseSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (purchaseSearchDtos == null) {
            purchaseSearchDtos = new ArrayList<>();
        }
        calculatePurchaseSearchTotals(maxResult);
    }

    /**
     * Totals of the listed direct purchase bills (issue #25787): the same rows the
     * table shows, so they follow the date range, bill type, department and the
     * search keywords. Cancelled bills stay in the list, so they are totalled
     * separately and left out of the "excluding cancelled" figures.
     */
    private void calculatePurchaseSearchTotals(int maxResult) {
        purchaseTotalNet = 0.0;
        purchaseTotalSale = 0.0;
        purchaseCancelledNet = 0.0;
        purchaseCancelledSale = 0.0;
        purchaseCancelledCount = 0;
        for (com.divudi.core.data.dto.PharmacyDirectPurchaseSearchDTO dto : purchaseSearchDtos) {
            double net = dto.getNetTotal() == null ? 0.0 : dto.getNetTotal();
            double sale = dto.getSaleValue() == null ? 0.0 : dto.getSaleValue();
            purchaseTotalNet += net;
            purchaseTotalSale += sale;
            if (dto.isCancelled()) {
                purchaseCancelledNet += net;
                purchaseCancelledSale += sale;
                purchaseCancelledCount++;
            }
        }
        purchaseListCapped = maxResult > 0 && purchaseSearchDtos.size() >= maxResult;
    }

    private double purchaseTotalNet;
    private double purchaseTotalSale;
    private double purchaseCancelledNet;
    private double purchaseCancelledSale;
    private int purchaseCancelledCount;
    private boolean purchaseListCapped;

    public double getPurchaseTotalNet() {
        return purchaseTotalNet;
    }

    public double getPurchaseTotalSale() {
        return purchaseTotalSale;
    }

    public double getPurchaseCancelledNet() {
        return purchaseCancelledNet;
    }

    public double getPurchaseCancelledSale() {
        return purchaseCancelledSale;
    }

    public int getPurchaseCancelledCount() {
        return purchaseCancelledCount;
    }

    public double getPurchaseActiveNet() {
        return purchaseTotalNet - purchaseCancelledNet;
    }

    public double getPurchaseActiveSale() {
        return purchaseTotalSale - purchaseCancelledSale;
    }

    public boolean isPurchaseListCapped() {
        return purchaseListCapped;
    }

    public List<com.divudi.core.data.dto.PharmacyGrnReturnSearchDTO> getGrnReturnSearchDtos() {
        return grnReturnSearchDtos;
    }

    public void setGrnReturnSearchDtos(List<com.divudi.core.data.dto.PharmacyGrnReturnSearchDTO> grnReturnSearchDtos) {
        this.grnReturnSearchDtos = grnReturnSearchDtos;
    }

    @SuppressWarnings("unchecked")
    public void fetchGrnReturnSearchDtos(int maxResult) {
        Map<String, Object> m = new HashMap<>();
        m.put("bt", com.divudi.core.data.BillType.PharmacyGrnReturn);
        m.put("fd", searchController.getFromDate());
        m.put("td", searchController.getToDate());
        m.put("dep", sessionController.getDepartment());
        String sql = "SELECT new com.divudi.core.data.dto.PharmacyGrnReturnSearchDTO("
                + "b.id, COALESCE(b.deptId, ''), COALESCE(refBill.deptId, ''), "
                + "COALESCE(toIns.name, ''), b.createdAt, COALESCE(creatorPerson.name, ''), "
                + "b.cancelled, cb.createdAt, COALESCE(cancellerPerson.name, ''), "
                + "b.refunded, rb.createdAt, COALESCE(refunderPerson.name, ''), "
                + "COALESCE(cb.comments, rb.comments, ''), b.paymentMethod, "
                + "b.netTotal, b.saleValue) "
                + "FROM Bill b "
                + "LEFT JOIN b.referenceBill refBill LEFT JOIN b.toInstitution toIns "
                + "LEFT JOIN b.creater creater LEFT JOIN creater.webUserPerson creatorPerson "
                + "LEFT JOIN b.cancelledBill cb LEFT JOIN cb.creater canceller "
                + "LEFT JOIN canceller.webUserPerson cancellerPerson "
                + "LEFT JOIN b.refundedBill rb LEFT JOIN rb.creater refunder "
                + "LEFT JOIN refunder.webUserPerson refunderPerson "
                + "WHERE b.billType = :bt AND b.createdAt BETWEEN :fd AND :td "
                + "AND b.department = :dep AND b.retired = false "
                + returnBillClassCondition(m)
                + "ORDER BY b.createdAt DESC";
        sql = applyCriteria(sql, m);
        if (maxResult > 0) {
            grnReturnSearchDtos = (List<com.divudi.core.data.dto.PharmacyGrnReturnSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            grnReturnSearchDtos = (List<com.divudi.core.data.dto.PharmacyGrnReturnSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (grnReturnSearchDtos == null) {
            grnReturnSearchDtos = new ArrayList<>();
        }
    }

    public List<com.divudi.core.data.dto.PharmacyReturnWithoutTraisingSearchDTO> getReturnWithoutTraisingSearchDtos() {
        return returnWithoutTraisingSearchDtos;
    }

    public void setReturnWithoutTraisingSearchDtos(List<com.divudi.core.data.dto.PharmacyReturnWithoutTraisingSearchDTO> returnWithoutTraisingSearchDtos) {
        this.returnWithoutTraisingSearchDtos = returnWithoutTraisingSearchDtos;
    }

    @SuppressWarnings("unchecked")
    public void fetchReturnWithoutTraisingSearchDtos(int maxResult) {
        Map<String, Object> m = new HashMap<>();
        m.put("bt", com.divudi.core.data.BillType.PharmacyReturnWithoutTraising);
        m.put("fd", searchController.getFromDate());
        m.put("td", searchController.getToDate());
        m.put("dep", sessionController.getDepartment());
        String sql = "SELECT new com.divudi.core.data.dto.PharmacyReturnWithoutTraisingSearchDTO("
                + "b.id, COALESCE(b.deptId, ''), COALESCE(b.toInstitution.name, ''), "
                + "b.createdAt, COALESCE(creatorPerson.name, ''), "
                + "b.cancelled, cb.createdAt, COALESCE(cancellerPerson.name, ''), "
                + "b.refunded, rb.createdAt, COALESCE(refunderPerson.name, ''), "
                + "COALESCE(cb.comments, rb.comments, ''), "
                + "b.netTotal, b.pharmacyBill.saleValue, COALESCE(b.comments, '')) "
                + "FROM PreBill b "
                + "LEFT JOIN b.creater creater LEFT JOIN creater.webUserPerson creatorPerson "
                + "LEFT JOIN b.cancelledBill cb LEFT JOIN cb.creater canceller "
                + "LEFT JOIN canceller.webUserPerson cancellerPerson "
                + "LEFT JOIN b.refundedBill rb LEFT JOIN rb.creater refunder "
                + "LEFT JOIN refunder.webUserPerson refunderPerson "
                + "WHERE b.billType = :bt AND b.createdAt BETWEEN :fd AND :td "
                + "AND b.department = :dep AND b.retired = false ORDER BY b.createdAt DESC";
        sql = applyCriteria(sql, m);
        if (maxResult > 0) {
            returnWithoutTraisingSearchDtos = (List<com.divudi.core.data.dto.PharmacyReturnWithoutTraisingSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            returnWithoutTraisingSearchDtos = (List<com.divudi.core.data.dto.PharmacyReturnWithoutTraisingSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (returnWithoutTraisingSearchDtos == null) {
            returnWithoutTraisingSearchDtos = new ArrayList<>();
        }
    }

    public List<com.divudi.core.data.dto.PharmacyIssueSearchDTO> getIssueSearchDtos() {
        return issueSearchDtos;
    }

    public void setIssueSearchDtos(List<com.divudi.core.data.dto.PharmacyIssueSearchDTO> issueSearchDtos) {
        this.issueSearchDtos = issueSearchDtos;
    }

    public List<com.divudi.core.data.dto.PharmacyAdjustmentSearchDTO> getAdjustmentSearchDtos() {
        return adjustmentSearchDtos;
    }

    public void setAdjustmentSearchDtos(List<com.divudi.core.data.dto.PharmacyAdjustmentSearchDTO> adjustmentSearchDtos) {
        this.adjustmentSearchDtos = adjustmentSearchDtos;
    }

    @SuppressWarnings("unchecked")
    public void fetchAdjustmentSearchDtos(int maxResult) {
        Map<String, Object> m = new HashMap<>();
        m.put("billTypeAtomics", java.util.Arrays.asList(
                com.divudi.core.data.BillTypeAtomic.PHARMACY_ADJUSTMENT,
                com.divudi.core.data.BillTypeAtomic.PHARMACY_ADJUSTMENT_CANCELLED,
                com.divudi.core.data.BillTypeAtomic.PHARMACY_STOCK_ADJUSTMENT,
                com.divudi.core.data.BillTypeAtomic.PHARMACY_STOCK_ADJUSTMENT_BILL,
                com.divudi.core.data.BillTypeAtomic.PHARMACY_STAFF_STOCK_ADJUSTMENT,
                com.divudi.core.data.BillTypeAtomic.PHARMACY_PURCHASE_RATE_ADJUSTMENT,
                com.divudi.core.data.BillTypeAtomic.PHARMACY_RETAIL_RATE_ADJUSTMENT,
                com.divudi.core.data.BillTypeAtomic.PHARMACY_WHOLESALE_RATE_ADJUSTMENT,
                com.divudi.core.data.BillTypeAtomic.PHARMACY_COST_RATE_ADJUSTMENT,
                com.divudi.core.data.BillTypeAtomic.PHARMACY_STOCK_EXPIRY_DATE_AJUSTMENT
        ));
        m.put("fd", searchController.getFromDate());
        m.put("td", searchController.getToDate());
        m.put("dep", sessionController.getDepartment());
        String sql = "SELECT new com.divudi.core.data.dto.PharmacyAdjustmentSearchDTO("
                + "b.id, COALESCE(b.deptId, ''), b.billTypeAtomic, "
                + "COALESCE(b.department.name, ''), b.createdAt, COALESCE(creatorPerson.name, ''), "
                + "COALESCE(b.comments, ''), b.netTotal, "
                + "b.cancelled, cb.createdAt, COALESCE(cancellerPerson.name, ''), "
                + "COALESCE(cb.comments, '')) "
                + "FROM BilledBill b "
                + "LEFT JOIN b.creater creater LEFT JOIN creater.webUserPerson creatorPerson "
                + "LEFT JOIN b.cancelledBill cb LEFT JOIN cb.creater canceller "
                + "LEFT JOIN canceller.webUserPerson cancellerPerson "
                + "WHERE b.billTypeAtomic IN :billTypeAtomics AND b.createdAt BETWEEN :fd AND :td "
                + "AND b.department = :dep AND b.retired = false ORDER BY b.createdAt DESC";
        sql = applyCriteria(sql, m);
        if (maxResult > 0) {
            adjustmentSearchDtos = (List<com.divudi.core.data.dto.PharmacyAdjustmentSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            adjustmentSearchDtos = (List<com.divudi.core.data.dto.PharmacyAdjustmentSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (adjustmentSearchDtos == null) {
            adjustmentSearchDtos = new ArrayList<>();
        }
    }

    @SuppressWarnings("unchecked")
    public void fetchIssueSearchDtos(int maxResult) {
        Map<String, Object> m = new HashMap<>();
        m.put("bt", com.divudi.core.data.BillType.PharmacyIssue);
        m.put("fd", searchController.getFromDate());
        m.put("td", searchController.getToDate());
        m.put("dep", sessionController.getDepartment());
        String sql = "SELECT new com.divudi.core.data.dto.PharmacyIssueSearchDTO("
                + "b.id, COALESCE(b.deptId, ''), COALESCE(b.insId, ''), "
                + "COALESCE(b.toDepartment.name, ''), b.createdAt, COALESCE(creatorPerson.name, ''), "
                + "b.cancelled, cb.createdAt, COALESCE(cancellerPerson.name, ''), "
                + "COALESCE(cb.comments, ''), b.netTotal) "
                + "FROM BilledBill b "
                + "LEFT JOIN b.creater creater LEFT JOIN creater.webUserPerson creatorPerson "
                + "LEFT JOIN b.cancelledBill cb LEFT JOIN cb.creater canceller "
                + "LEFT JOIN canceller.webUserPerson cancellerPerson "
                + "WHERE b.billType = :bt AND b.createdAt BETWEEN :fd AND :td "
                + "AND b.department = :dep AND b.retired = false ORDER BY b.createdAt DESC";
        sql = applyCriteria(sql, m);
        if (maxResult > 0) {
            issueSearchDtos = (List<com.divudi.core.data.dto.PharmacyIssueSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            issueSearchDtos = (List<com.divudi.core.data.dto.PharmacyIssueSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (issueSearchDtos == null) {
            issueSearchDtos = new ArrayList<>();
        }
    }

    public List<com.divudi.core.data.dto.PharmacyGrnPaymentSearchDTO> getGrnPaymentSearchDtos() {
        return grnPaymentSearchDtos;
    }

    public void setGrnPaymentSearchDtos(List<com.divudi.core.data.dto.PharmacyGrnPaymentSearchDTO> grnPaymentSearchDtos) {
        this.grnPaymentSearchDtos = grnPaymentSearchDtos;
    }

    /**
     * Fetches GrnPaymentPre bills as lightweight DTOs (issue #20523).
     * LEFT JOINs on referenceBill (GRN), cancelledBill and refundedBill capture
     * GRN/cancel/refund metadata without triggering N+1 lazy loads.
     *
     * @param maxResult maximum rows to return; 0 or negative means unlimited
     */
    @SuppressWarnings("unchecked")
    public void fetchGrnPaymentSearchDtos(int maxResult) {
        Map<String, Object> m = new HashMap<>();
        m.put("bt", com.divudi.core.data.BillType.GrnPaymentPre);
        m.put("fd", searchController.getFromDate());
        m.put("td", searchController.getToDate());
        m.put("dep", sessionController.getDepartment());
        String sql = "SELECT new com.divudi.core.data.dto.PharmacyGrnPaymentSearchDTO("
                + "b.id, COALESCE(b.deptId, ''), COALESCE(refBill.deptId, ''), refBill.createdAt, "
                + "b.billTime, COALESCE(b.toInstitution.name, ''), b.createdAt, COALESCE(creatorPerson.name, ''), "
                + "b.cancelled, cb.createdAt, COALESCE(cancellerPerson.name, ''), "
                + "b.refunded, rb.createdAt, COALESCE(refunderPerson.name, ''), "
                + "COALESCE(cb.comments, rb.comments, ''), b.paymentMethod, "
                + "b.netTotal, b.saleValue) "
                + "FROM BilledBill b "
                + "LEFT JOIN b.referenceBill refBill "
                + "LEFT JOIN b.creater creater LEFT JOIN creater.webUserPerson creatorPerson "
                + "LEFT JOIN b.cancelledBill cb LEFT JOIN cb.creater canceller "
                + "LEFT JOIN canceller.webUserPerson cancellerPerson "
                + "LEFT JOIN b.refundedBill rb LEFT JOIN rb.creater refunder "
                + "LEFT JOIN refunder.webUserPerson refunderPerson "
                + "WHERE b.billType = :bt AND b.createdAt BETWEEN :fd AND :td "
                + "AND b.department = :dep AND b.retired = false";

        // billNo filter: this page's "GRN No" input is bound to searchKeyword.billNo
        // but historically filters the bill's own deptId (matches the generic
        // fallback JPQL semantics for BillType.GrnPaymentPre).
        if (searchController.getSearchKeyword().getBillNo() != null
                && !searchController.getSearchKeyword().getBillNo().trim().isEmpty()) {
            sql += " AND (b.deptId) LIKE :billNo";
            m.put("billNo", "%" + searchController.getSearchKeyword().getBillNo().trim().toUpperCase() + "%");
        }
        // refBillNo filter ("PO No" input) filters the referenced GRN bill's deptId.
        if (searchController.getSearchKeyword().getRefBillNo() != null
                && !searchController.getSearchKeyword().getRefBillNo().trim().isEmpty()) {
            sql += " AND (refBill.deptId) LIKE :refBillNo";
            m.put("refBillNo", "%" + searchController.getSearchKeyword().getRefBillNo().trim().toUpperCase() + "%");
        }
        // number filter ("Invoice No" input) filters the bill's own invoice number.
        if (searchController.getSearchKeyword().getNumber() != null
                && !searchController.getSearchKeyword().getNumber().trim().isEmpty()) {
            sql += " AND (b.invoiceNumber) LIKE :invNo";
            m.put("invNo", "%" + searchController.getSearchKeyword().getNumber().trim().toUpperCase() + "%");
        }
        // fromInstitution filter ("Supplier Name" input) filters b.toInstitution.name
        // (the dealer being paid), matching this composite's existing field binding.
        if (searchController.getSearchKeyword().getFromInstitution() != null
                && !searchController.getSearchKeyword().getFromInstitution().trim().isEmpty()) {
            sql += " AND UPPER(b.toInstitution.name) LIKE :toIns";
            m.put("toIns", "%" + searchController.getSearchKeyword().getFromInstitution().trim().toUpperCase() + "%");
        }
        if (searchController.getSearchKeyword().getNetTotal() != null
                && !searchController.getSearchKeyword().getNetTotal().trim().isEmpty()) {
            try {
                double netTotal = Double.parseDouble(searchController.getSearchKeyword().getNetTotal().trim());
                sql += " AND b.netTotal = :netTotal";
                m.put("netTotal", netTotal);
            } catch (NumberFormatException e) {
                // ignore invalid numeric input, skip filter
            }
        }
        if (searchController.getSearchKeyword().getItemName() != null
                && !searchController.getSearchKeyword().getItemName().trim().isEmpty()) {
            sql += " AND b.id IN (SELECT bItem.bill.id FROM BillItem bItem "
                    + "WHERE bItem.retired = false AND bItem.item.name LIKE :itm)";
            m.put("itm", "%" + searchController.getSearchKeyword().getItemName().trim().toUpperCase() + "%");
        }
        if (searchController.getSearchKeyword().getCode() != null
                && !searchController.getSearchKeyword().getCode().trim().isEmpty()) {
            sql += " AND b.id IN (SELECT bItem.bill.id FROM BillItem bItem "
                    + "WHERE bItem.retired = false AND bItem.item.code LIKE :cde)";
            m.put("cde", "%" + searchController.getSearchKeyword().getCode().trim().toUpperCase() + "%");
        }

        sql += " ORDER BY b.createdAt DESC";
        sql = applyCriteria(sql, m);
        if (maxResult > 0) {
            grnPaymentSearchDtos = (List<com.divudi.core.data.dto.PharmacyGrnPaymentSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            grnPaymentSearchDtos = (List<com.divudi.core.data.dto.PharmacyGrnPaymentSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (grnPaymentSearchDtos == null) {
            grnPaymentSearchDtos = new ArrayList<>();
        }
    }

    public List<com.divudi.core.data.dto.PharmacyPurchaseReturnSearchDTO> getPurchaseReturnSearchDtos() {
        return purchaseReturnSearchDtos;
    }

    public void setPurchaseReturnSearchDtos(List<com.divudi.core.data.dto.PharmacyPurchaseReturnSearchDTO> purchaseReturnSearchDtos) {
        this.purchaseReturnSearchDtos = purchaseReturnSearchDtos;
    }

    /**
     * Fetches PurchaseReturn bills as lightweight DTOs (issue #20523).
     * LEFT JOINs on referenceBill (original purchase), cancelledBill and
     * refundedBill capture purchase/cancel/refund metadata without triggering
     * N+1 lazy loads.
     *
     * @param maxResult maximum rows to return; 0 or negative means unlimited
     */
    @SuppressWarnings("unchecked")
    public void fetchPurchaseReturnSearchDtos(int maxResult) {
        Map<String, Object> m = new HashMap<>();
        m.put("bt", com.divudi.core.data.BillType.PurchaseReturn);
        m.put("fd", searchController.getFromDate());
        m.put("td", searchController.getToDate());
        m.put("dep", sessionController.getDepartment());
        String sql = "SELECT new com.divudi.core.data.dto.PharmacyPurchaseReturnSearchDTO("
                + "b.id, refBill.id, COALESCE(b.deptId, ''), COALESCE(refBill.deptId, ''), "
                + "COALESCE(toIns.name, ''), b.createdAt, COALESCE(creatorPerson.name, ''), "
                + "b.cancelled, cb.createdAt, COALESCE(cancellerPerson.name, ''), "
                + "b.refunded, rb.createdAt, COALESCE(refunderPerson.name, ''), "
                + "COALESCE(cb.comments, rb.comments, ''), b.paymentMethod, "
                + "b.netTotal, b.saleValue) "
                + "FROM Bill b "
                + "LEFT JOIN b.referenceBill refBill LEFT JOIN b.toInstitution toIns "
                + "LEFT JOIN b.creater creater LEFT JOIN creater.webUserPerson creatorPerson "
                + "LEFT JOIN b.cancelledBill cb LEFT JOIN cb.creater canceller "
                + "LEFT JOIN canceller.webUserPerson cancellerPerson "
                + "LEFT JOIN b.refundedBill rb LEFT JOIN rb.creater refunder "
                + "LEFT JOIN refunder.webUserPerson refunderPerson "
                + "WHERE b.billType = :bt AND b.createdAt BETWEEN :fd AND :td "
                + "AND b.department = :dep AND b.retired = false "
                + returnBillClassCondition(m).trim();

        // billNo filter ("Return Note No" input) filters the bill's own deptId.
        if (searchController.getSearchKeyword().getBillNo() != null
                && !searchController.getSearchKeyword().getBillNo().trim().isEmpty()) {
            sql += " AND (b.deptId) LIKE :billNo";
            m.put("billNo", "%" + searchController.getSearchKeyword().getBillNo().trim().toUpperCase() + "%");
        }
        // refBillNo filter ("Purchase No" input) filters the referenced purchase bill's deptId.
        if (searchController.getSearchKeyword().getRefBillNo() != null
                && !searchController.getSearchKeyword().getRefBillNo().trim().isEmpty()) {
            sql += " AND (refBill.deptId) LIKE :refBillNo";
            m.put("refBillNo", "%" + searchController.getSearchKeyword().getRefBillNo().trim().toUpperCase() + "%");
        }
        // toInstitution filter ("Supplier Name" input) filters the supplier name.
        if (searchController.getSearchKeyword().getToInstitution() != null
                && !searchController.getSearchKeyword().getToInstitution().trim().isEmpty()) {
            sql += " AND UPPER(toIns.name) LIKE :toIns";
            m.put("toIns", "%" + searchController.getSearchKeyword().getToInstitution().trim().toUpperCase() + "%");
        }
        if (searchController.getSearchKeyword().getNetTotal() != null
                && !searchController.getSearchKeyword().getNetTotal().trim().isEmpty()) {
            try {
                double netTotal = Double.parseDouble(searchController.getSearchKeyword().getNetTotal().trim());
                sql += " AND b.netTotal = :netTotal";
                m.put("netTotal", netTotal);
            } catch (NumberFormatException e) {
                // ignore invalid numeric input, skip filter
            }
        }
        if (searchController.getSearchKeyword().getItemName() != null
                && !searchController.getSearchKeyword().getItemName().trim().isEmpty()) {
            sql += " AND b.id IN (SELECT bItem.bill.id FROM BillItem bItem "
                    + "WHERE bItem.retired = false AND bItem.item.name LIKE :itm)";
            m.put("itm", "%" + searchController.getSearchKeyword().getItemName().trim().toUpperCase() + "%");
        }
        if (searchController.getSearchKeyword().getCode() != null
                && !searchController.getSearchKeyword().getCode().trim().isEmpty()) {
            sql += " AND b.id IN (SELECT bItem.bill.id FROM BillItem bItem "
                    + "WHERE bItem.retired = false AND bItem.item.code LIKE :cde)";
            m.put("cde", "%" + searchController.getSearchKeyword().getCode().trim().toUpperCase() + "%");
        }

        sql += " ORDER BY b.createdAt DESC";
        sql = applyCriteria(sql, m);
        if (maxResult > 0) {
            purchaseReturnSearchDtos = (List<com.divudi.core.data.dto.PharmacyPurchaseReturnSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP, maxResult);
        } else {
            purchaseReturnSearchDtos = (List<com.divudi.core.data.dto.PharmacyPurchaseReturnSearchDTO>)
                    billFacade.findLightsByJpql(sql, m, TemporalType.TIMESTAMP);
        }
        if (purchaseReturnSearchDtos == null) {
            purchaseReturnSearchDtos = new ArrayList<>();
        }
    }

    public boolean isBillACancellationBill() {
        return com.divudi.core.util.CancellationBillCheck.isCancellationBill(getBill());
    }

}
