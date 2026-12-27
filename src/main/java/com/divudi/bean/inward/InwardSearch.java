/*
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.bean.inward;

import com.divudi.bean.cashTransaction.DrawerController;
import com.divudi.bean.cashTransaction.FinancialTransactionController;
import com.divudi.bean.common.*;
import com.divudi.bean.lab.LabTestHistoryController;

import com.divudi.bean.lab.PatientInvestigationController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.Sex;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.data.dataStructure.YearMonthDay;
import com.divudi.core.data.dto.InwardBillReceiptDTO;
import com.divudi.core.data.inward.SurgeryBillType;
import com.divudi.core.data.EmailAttachment;
import com.divudi.core.data.MessageType;
import com.divudi.core.data.hr.ReportKeyWord;
import com.divudi.core.data.inward.SurgeryBillType;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.FinalBillLockBean;
import com.divudi.ejb.CashTransactionBean;

import com.divudi.ejb.EjbApplication;
import com.divudi.core.entity.PatientItem;
import com.divudi.core.entity.*;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.entity.inward.AdmissionType;
import com.divudi.core.entity.inward.EncounterComponent;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.facade.BillComponentFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.EncounterComponentFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PatientInvestigationFacade;
import com.divudi.core.facade.PatientItemFacade;
import com.divudi.core.facade.PersonFacade;
import com.divudi.core.util.FinalBillPdfSnapshotCacheEntry;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.BillCategory;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.RequestStatus;
import com.divudi.core.data.lab.PatientInvestigationStatus;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.service.PaymentService;
import com.divudi.service.RequestService;
import com.divudi.service.ProfessionalPaymentService;
import com.divudi.core.data.ProfessionalPaymentVoucherGroup;
import org.primefaces.model.DefaultStreamedContent;
import org.primefaces.model.StreamedContent;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import javax.persistence.TemporalType;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.Temporal;
import javax.persistence.TemporalType;
import org.primefaces.PrimeFaces;
import org.primefaces.event.FileUploadEvent;
import org.primefaces.model.file.UploadedFile;

/**
 *
 * @author Buddhika
 */
@Named
@SessionScoped
public class InwardSearch implements Serializable {

    private static final Logger LOGGER = Logger.getLogger(InwardSearch.class.getName());

    /**
     * EJBs
     */
    @EJB
    PatientEncounterFacade patientEncounterFacade;
    @EJB
    EjbApplication ejbApplication;
    @EJB
    BillFeeFacade billFeeFacade;
    @EJB
    private BillItemFacade billItemFacede;
    @EJB
    private BillFacade billFacade;
    @EJB
    private BillComponentFacade billCommponentFacade;
    @EJB
    private PatientInvestigationFacade patientInvestigationFacade;
    @EJB
    PersonFacade personFacade;
    @EJB
    private PaymentFacade paymentFacade;
    @EJB
    private ProfessionalPaymentService professionalPaymentService;
    @EJB
    PaymentService paymentService;
    @EJB
    private com.divudi.service.AuditService auditService;
    @EJB
    private PatientItemFacade patientItemFacade;
    @Inject
    private NotificationController notificationController;
    @Inject
    private InwardRawTextReceiptController inwardRawTextReceiptController;
    @EJB
    private com.divudi.core.facade.EmailFacade emailFacade;
    @EJB
    private com.divudi.ejb.EmailManagerEjb emailManagerEjb;
    @EJB
    private com.divudi.service.BillService billService;
    @Inject
    private com.divudi.service.FinalBillPdfSnapshotService finalBillPdfSnapshotService;

    /**
     * JSF Controllers
     */
    @Inject
    DrawerController drawerController;
    @Inject
    private BillBeanController billBean;
    @EJB
    private BillNumberGenerator billNumberBean;
    @EJB
    private FinalBillLockBean finalBillLockBean;
    @Inject
    BhtSummeryFinalizedController bhtSummeryFinalizedController;
    @Inject
    SessionController sessionController;
    @Inject
    FinancialTransactionController financialTransactionController;
    @Inject
    private WebUserController webUserController;
    @Inject
    PatientInvestigationController patientInvestigationController;
    @Inject
    PatientDepositController patientDepositController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    LabTestHistoryController labTestHistoryController;
    @Inject
    InwardPaymentController inwardPaymentController;
    @Inject
    InwardDepositController inwardDepositController;
    @Inject
    private AdmissionController admissionController;
    @Inject
    private InwardFinalBillPendingApprovalController inwardFinalBillPendingApprovalController;

    /**
     * Properties
     */
    private Bill bill;
    private String postedBillId;
    private boolean printPreview = false;

    /**
     * Bill id to render on {@code /inward/inward_view_appointment_bill_receipt}
     * (Issue #22783 — appointment bill / appointment cancel bill view, routed
     * from {@code BillSearch.navigateToViewBillByAtomicBillType}). Appointment
     * bills never have {@code Bill.patientEncounter} populated, so they can't
     * use the regular {@code inward_reprint_bill_payment} template; the DTO
     * query behind {@link #getAppointmentBillReceipt()} handles that via
     * LEFT JOINs instead.
     */
    private Long appointmentReceiptBillId;
    private InwardBillReceiptDTO appointmentBillReceipt;
    private InwardBillReceiptDTO cancelledBillReceipt;
    @Temporal(TemporalType.TIME)
    private Date fromDate;
    @Temporal(TemporalType.TIME)
    private Date toDate;
    private String comment;
    WebUser user;
    ////////////////////
    List<BillEntry> billEntrys;
    List<BillItem> billItems;
    // Individual per-BHT vouchers for the professional payment reprint (issue #25999)
    private List<ProfessionalPaymentVoucherGroup> individualVoucherGroups;
    private Bill individualVoucherGroupsBill;
    List<BillComponent> billComponents;
    List<BillFee> billFees;
    List<BillItem> refundingItems;
    private List<Bill> bills;
    private List<BillItem> tempbillItems;
    private List<Bill> finalBillVersions;
    /**
     * Cached PDF snapshot (bill id + bytes, as one atomic pair - see
     * {@link FinalBillPdfSnapshotCacheEntry}) for the currently loaded final
     * bill ({@link #bill}), populated by
     * {@code refreshFinalBillPdfSnapshot()} in whichever navigation method
     * routed into {@code inward_reprint_bill_final.xhtml}. Served as-is
     * (pure read, no DB writes) by {@link #getFinalBillPdfSnapshotStream()}.
     * Must be refreshed (to a freshly-fetched entry, or explicitly to null)
     * on every such navigation, since this bean is {@code @SessionScoped}
     * and a stale value here would leak a previously-viewed bill's PDF into
     * a later view. Several places in this class also assign {@link #bill}
     * directly rather than through {@link #setBill(Bill)} (which clears
     * this field), so the cache cannot be trusted to have been invalidated
     * on every possible {@code bill} reassignment; checking this entry's
     * {@code billId} against {@code bill.getId()} in
     * {@link #getFinalBillPdfSnapshotStream()} makes the cache
     * self-correcting for any current or future direct {@code bill = ...}
     * assignment site, without needing to find and patch each one. Always
     * assigned in a single statement from a single freshly-constructed
     * {@link FinalBillPdfSnapshotCacheEntry} - never updated by mutating an
     * existing entry or by separately assigning a bytes field and an id
     * field - so a concurrent request refreshing this same session-scoped
     * field for a different bill can only ever leave either the old or the
     * new (billId, bytes) pair here, never a mix of the two.
     */
    private FinalBillPdfSnapshotCacheEntry finalBillPdfSnapshotCacheEntry;
    /////////////////////

    PaymentMethod paymentMethod;

    ReportKeyWord reportKeyWord;

    private YearMonthDay yearMonthDay;
    Patient patient;
    Sex[] sex;
    private Admission admission;
    private PaymentMethodData paymentMethodData;
    private PaymentMethodData originalBillPaymentMethodData;
    boolean showOrginalBill;

    private boolean withProfessionalFee = false;
    /**
     * True when the approve page was opened from the Final Bills Pending
     * Approval list (issue #26804), so that Approve and Back return there.
     */
    private boolean finalBillApproveFromPendingList;
    private boolean showZeroInwardChargeCategoryTypes = false;
    private boolean changed = false;

    public PaymentMethodData loadCurrentBillPaymentMethodData(Bill bill) {
        System.out.println("loadCurrentBillPaymentMethodData");
        System.out.println("bill = " + bill);
        PaymentMethodData newPmd = new PaymentMethodData();
        if (bill == null || bill.getId() == null) {
            System.out.println("bill is null or not persisted, returning empty PaymentMethodData");
            return newPmd;
        }

        List<Payment> originalPayments = getBillBean().fetchBillPayments(bill);
        System.out.println("originalPayments = " + originalPayments);
        if (originalPayments == null || originalPayments.isEmpty()) {
            System.out.println("no original payments found, returning empty PaymentMethodData");
            return newPmd;
        }

        PaymentMethod firstMethod = null;
        boolean mixedMethods = false;

        for (Payment p : originalPayments) {
            PaymentMethod pm = p.getPaymentMethod();
            System.out.println("processing payment p = " + p);
            System.out.println("payment method pm = " + pm);
            if (pm == null) {
                continue;
            }
            if (firstMethod == null) {
                firstMethod = pm;
            } else if (firstMethod != pm) {
                mixedMethods = true;
            }
            populateComponentDetailFromPayment(newPmd, p, bill);
        }

        System.out.println("firstMethod = " + firstMethod);
        System.out.println("mixedMethods = " + mixedMethods);
        newPmd.setPaymentMethod(mixedMethods ? PaymentMethod.MultiplePaymentMethods : firstMethod);
        System.out.println("resolved paymentMethod = " + newPmd.getPaymentMethod());
        return newPmd;
    }

    private void populateComponentDetailFromPayment(PaymentMethodData pmd, Payment p, Bill bill) {
        PaymentMethod pm = p.getPaymentMethod();
        if (pm == null) {
            return;
        }
        double amount = Math.abs(p.getPaidValue());
        switch (pm) {
            case Cash:
                pmd.getCash().setTotalValue(pmd.getCash().getTotalValue() + amount);
                break;
            case Card:
                pmd.getCreditCard().setTotalValue(pmd.getCreditCard().getTotalValue() + amount);
                pmd.getCreditCard().setNo(p.getCreditCardRefNo());
                pmd.getCreditCard().setInstitution(p.getBank());
                pmd.getCreditCard().setComment(p.getComments());
                break;
            case Cheque:
                pmd.getCheque().setTotalValue(pmd.getCheque().getTotalValue() + amount);
                pmd.getCheque().setNo(p.getChequeRefNo());
                pmd.getCheque().setDate(p.getChequeDate());
                pmd.getCheque().setInstitution(p.getBank());
                pmd.getCheque().setComment(p.getComments());
                break;
            case Slip:
                pmd.getSlip().setTotalValue(pmd.getSlip().getTotalValue() + amount);
                pmd.getSlip().setReferenceNo(p.getReferenceNo());
                pmd.getSlip().setDate(p.getPaymentDate());
                pmd.getSlip().setInstitution(p.getBank());
                pmd.getSlip().setComment(p.getComments());
                break;
            case ewallet:
                pmd.getEwallet().setTotalValue(pmd.getEwallet().getTotalValue() + amount);
                pmd.getEwallet().setNo(p.getReferenceNo());
                pmd.getEwallet().setInstitution(p.getBank());
                pmd.getEwallet().setComment(p.getComments());
                break;
            case PatientDeposit:
                pmd.getPatient_deposit().setTotalValue(pmd.getPatient_deposit().getTotalValue() + amount);
                if (bill.getPatientEncounter() != null) {
                    pmd.getPatient_deposit().setPatient(bill.getPatientEncounter().getPatient());
                    PatientDeposit pd = patientDepositController.checkDepositOfThePatient(
                            bill.getPatientEncounter().getPatient(), sessionController.getDepartment());
                    if (pd != null && pd.getId() != null) {
                        pmd.getPatient_deposit().setPatientDepost(pd);
                    }
                }
                break;
            case OnlineSettlement:
                pmd.getOnlineSettlement().setTotalValue(pmd.getOnlineSettlement().getTotalValue() + amount);
                pmd.getOnlineSettlement().setReferenceNo(p.getReferenceNo());
                pmd.getOnlineSettlement().setDate(p.getPaymentDate());
                pmd.getOnlineSettlement().setInstitution(p.getBank());
                pmd.getOnlineSettlement().setComment(p.getComments());
                break;
            default:
                break;
        }
    }

    public void refillPaymentDetail() {
        if (originalBillPaymentMethodData == null) {
            return;
        }
        if (paymentMethodData == null) {
            paymentMethodData = new PaymentMethodData();
        }
        paymentMethodData.setPaymentMethod(originalBillPaymentMethodData.getPaymentMethod());
        
        copyComponentDetail(originalBillPaymentMethodData.getCash(), paymentMethodData.getCash());
        copyComponentDetail(originalBillPaymentMethodData.getCreditCard(), paymentMethodData.getCreditCard());
        copyComponentDetail(originalBillPaymentMethodData.getCheque(), paymentMethodData.getCheque());
        copyComponentDetail(originalBillPaymentMethodData.getSlip(), paymentMethodData.getSlip());
        copyComponentDetail(originalBillPaymentMethodData.getEwallet(), paymentMethodData.getEwallet());
        copyComponentDetail(originalBillPaymentMethodData.getPatient_deposit(), paymentMethodData.getPatient_deposit());
        copyComponentDetail(originalBillPaymentMethodData.getOnlineSettlement(), paymentMethodData.getOnlineSettlement());
    }

    private void copyComponentDetail(ComponentDetail from, ComponentDetail to) {
        if (from == null || to == null) {
            return;
        }
        to.setTotalValue(from.getTotalValue());
        to.setNo(from.getNo());
        to.setReferenceNo(from.getReferenceNo());
        to.setReferralNo(from.getReferralNo());
        to.setComment(from.getComment());
        to.setDate(from.getDate());
        to.setInstitution(from.getInstitution());
        to.setPatient(from.getPatient());
        to.setPatientDepost(from.getPatientDepost());
        to.setToStaff(from.getToStaff());
        to.setCreditDuration(from.getCreditDuration());
    }

    private List<PaymentMethod> inwardDepositCancelationPaymentMethods;
    
    private boolean isCancellationBill(Bill b) {
        if (b == null) {
            return false;
        }
        return b instanceof CancelledBill
                || (b.getBillTypeAtomic() != null && b.getBillTypeAtomic().getBillCategory() == BillCategory.CANCELLATION);
    }

    private boolean isRefundBill(Bill b) {
        if (b == null) {
            return false;
        }
        return b instanceof RefundBill
                || (b.getBillTypeAtomic() != null && b.getBillTypeAtomic().getBillCategory() == BillCategory.REFUND);
    }

    private boolean refuseIfCancellationBill(Bill b) {
        if (isCancellationBill(b)) {
            JsfUtil.addErrorMessage("This is a cancellation bill and cannot be cancelled. To reverse it, create the charge again.");
            return true;
        }
        return false;
    }

    public boolean isBillACancellationBill() {
        return isCancellationBill(bill);
    }

    public String navigateToPaymentBillCancellation() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No bill is selected");
            return "";
        }
        if (isCancellationBill(bill)) {
            JsfUtil.addErrorMessage("This is a cancellation bill and cannot be cancelled. To reverse it, take the payment again.");
            return "";
        }
        if (bill.getCheckeAt() != null) {
            JsfUtil.addErrorMessage("This bill is already checked. A checked bill cannot be cancelled.");
            return "";
        }
        if (bill.isRefunded()) {
            JsfUtil.addErrorMessage("This bill has already been refunded and cannot be cancelled.");
            return "";
        }
        switch (bill.getBillTypeAtomic()) {
            case INWARD_PAYMENT:
                inwardDepositCancelationPaymentMethods = new ArrayList<>();
                getInwardDepositCancelationPaymentMethods().add(PaymentMethod.Cash);
                
                if(bill.getPaymentMethod() != PaymentMethod.Cash){
                    inwardDepositCancelationPaymentMethods.add(bill.getPaymentMethod());
                }
                originalBillPaymentMethodData = new PaymentMethodData();
                originalBillPaymentMethodData = loadCurrentBillPaymentMethodData(bill);
                
                paymentMethodData = new PaymentMethodData();
                
                refillPaymentDetail();
                
                return "inward_deposit_cancel_bill_payment?faces-redirect=true";
            case INWARD_PAYMENT_REFUND:
                // Same page the refund reprint's Cancel opens; cancelBillRefund() works on this bill.
                paymentMethodData = new PaymentMethodData();
                printPreview = false;
                return "inward_cancel_bill_refund?faces-redirect=true";
            default:
                return "inward_cancel_bill_payment?faces-redirect=true";
        }
    }

    public String navigateToDepositBillCancellation() {
        if (bill == null) {
            JsfUtil.addErrorMessage("No bill is selected");
            return "";
        }
        if (isCancellationBill(bill)) {
            JsfUtil.addErrorMessage("This is a cancellation bill and cannot be cancelled. To reverse it, take the payment again.");
            return "";
        }
        if (bill.getCheckeAt() != null) {
            JsfUtil.addErrorMessage("This bill is already checked. A checked bill cannot be cancelled.");
            return "";
        }
        if (bill.isRefunded()) {
            JsfUtil.addErrorMessage("This bill has already been refunded and cannot be cancelled.");
            return "";
        }
        if (bill.getBillTypeAtomic() != BillTypeAtomic.INWARD_DEPOSIT) {
            JsfUtil.addErrorMessage("Selected bill is not an Inward Deposit bill.");
            return "";
        }
        inwardDepositCancelationPaymentMethods = new ArrayList<>();
        getInwardDepositCancelationPaymentMethods().add(PaymentMethod.Cash);
        if (bill.getPaymentMethod() != PaymentMethod.Cash) {
            inwardDepositCancelationPaymentMethods.add(bill.getPaymentMethod());
        }
        originalBillPaymentMethodData = new PaymentMethodData();
        originalBillPaymentMethodData = loadCurrentBillPaymentMethodData(bill);
        paymentMethodData = new PaymentMethodData();
        refillPaymentDetail();
        return "inward_cancel_bill_deposit?faces-redirect=true";
    }

    public String navigateToCancelInwardServiceBillFromReprint() {
        if (refuseIfCancellationBill(getBill())) {
            return "";
        }
        if (bill == null) {
            JsfUtil.addErrorMessage("No bill is selected");
            return "";
        }
        if (bill.getCheckeAt() != null) {
            JsfUtil.addErrorMessage("This bill is already checked. A checked bill cannot be cancelled.");
            return "";
        }
        if (bill.getPatientEncounter() != null && bill.getPatientEncounter().isNursingDischarged()
                && !webUserController.hasPrivilege("InwardProcessCancelAfterNursingDischarge")) {
            JsfUtil.addErrorMessage("Cannot cancel services: nursing discharge has been confirmed for this patient.");
            return "";
        }
        return "/inward/inward_cancel_bill_service?faces-redirect=true";
    }

    public String navigateToCancelInwardProfessionalBill() {
        if (refuseIfCancellationBill(getBill())) {
            return "";
        }
        if (bill == null) {
            JsfUtil.addErrorMessage("No bill is selected");
            return "";
        }
        if (bill.getCheckeAt() != null) {
            JsfUtil.addErrorMessage("This bill is already checked. A checked bill cannot be cancelled.");
            return "";
        }
        return "/inward/inward_cancel_bill_professional?faces-redirect=true";
    }

    public String navigateToViewInwardDepositCancellationBill(Bill b) {
        if (b == null || b.getCancelledBill() == null) {
            JsfUtil.addErrorMessage("No cancellation bill found");
            return "";
        }
        bill = b;
        billItems = null;
        printPreview = true;
        return "/inward/inward_deposit_cancel_bill_payment?faces-redirect=true";
    }

    public String navigateToViewDepositBillCancellation(Bill b) {
        if (b == null || b.getCancelledBill() == null) {
            JsfUtil.addErrorMessage("No cancellation bill found");
            return "";
        }
        bill = b;
        billItems = null;
        printPreview = true;
        return "/inward/inward_cancel_bill_deposit?faces-redirect=true";
    }

    /**
     * Reprint navigation for a row in the Interim Bill's Payments tab, which
     * can hold Payment bills, Deposit bills, and either feature's Refund
     * bills all mixed together (issue #22826). Routes each to the correct
     * reprint page: Refund bills (either feature) go to the shared generic
     * refund reprint page; Deposit pay bills go to the new Deposit reprint
     * page; everything else (Payment pay bills) keeps the existing Payment
     * reprint page.
     */
    public String navigateToPaymentOrDepositReprint(Bill b) {
        if (b == null) {
            JsfUtil.addErrorMessage("No bill is selected");
            return "";
        }
        bill = b;
        billItems = null;
        printPreview = false;
        if (b instanceof RefundBill) {
            return "/inward/inward_reprint_bill_refund?faces-redirect=true";
        }
        if (b.getBillTypeAtomic() == BillTypeAtomic.INWARD_DEPOSIT) {
            return "/inward/inward_reprint_bill_deposit?faces-redirect=true";
        }
        return "/inward/inward_reprint_bill_payment?faces-redirect=true";
    }

    public void editBillDetails() {
        Bill editedBill = bill;
        if (bill == null) {
            JsfUtil.addErrorMessage("Bill Error !");
            return;
        }
        if (referredBy == null) {
            JsfUtil.addErrorMessage("Please Select Referring Doctor !");
            return;
        }
        editedBill.setReferredBy(referredBy);
        if (bill.getId() == null) {
            billFacade.create(editedBill);
        }
        billFacade.edit(editedBill);
        JsfUtil.addSuccessMessage("Saved");
        referredBy = null;
    }

    @Inject
    RequestController requestController;
    @Inject
    RequestService requestService;

    private Doctor referredBy;

    private Request currentRequest;

    public String navigateToCancelInpatientBill() {
        if (refuseIfCancellationBill(getBill())) {
            return "";
        }
        if (bill == null) {
            JsfUtil.addErrorMessage("No bill is selected");
            return "";
        }

        if (bill.getCheckeAt() != null) {
            JsfUtil.addErrorMessage("This bill is already checked. A checked bill cannot be cancelled.");
            return "";
        }

        if (bill.getPatientEncounter() != null && bill.getPatientEncounter().isNursingDischarged()
                && !webUserController.hasPrivilege("InwardProcessCancelAfterNursingDischarge")) {
            JsfUtil.addErrorMessage("Cannot cancel services: nursing discharge has been confirmed for this patient.");
            return "";
        }

        CancelApprovalGate gate = cancelApprovalGateOf(bill);
        if (gate.state != CancelApprovalState.NOT_REQUIRED) {
            currentRequest = gate.request;
        }
        switch (gate.state) {
            case NOT_REQUIRED:
                return "/inward/inward_cancel_bill_service?faces-redirect=true";
            case NO_REQUEST:
                return requestController.navigateToCreateRequest(bill);
            case PENDING:
            case UNDER_REVIEW:
                requestController.setCurrentRequest(currentRequest);
                return "/common/request/request_status?faces-redirect=true";
            case APPROVED:
                requestController.getBills().add(currentRequest.getBill());
                setComment(currentRequest.getRequestReason());
                return "/inward/inward_cancel_bill_service?faces-redirect=true";
            default:
                return "";
        }
    }

    /** Where a bill stands against the cancel-approval rule. */
    public enum CancelApprovalState {
        NOT_REQUIRED, NO_REQUEST, PENDING, UNDER_REVIEW, APPROVED, OTHER
    }

    /** The cancel-approval state of a bill, with the request found for it, if any. */
    public static class CancelApprovalGate {

        public final CancelApprovalState state;
        public final Request request;

        CancelApprovalGate(CancelApprovalState state, Request request) {
            this.state = state;
            this.request = request;
        }
    }

    /**
     * The one place that decides whether cancelling an inward service bill needs
     * an approved request. The single cancel and Batch Cancel both use it, so they
     * apply the same options and the same department type rule.
     */
    public CancelApprovalGate cancelApprovalGateOf(Bill b) {
        DepartmentType toBillDepartmentType = DepartmentType.Other;

        if (b.getToDepartment() != null && b.getToDepartment().getDepartmentType() != null) {
            toBillDepartmentType = b.getToDepartment().getDepartmentType();
        }

        boolean allowType = configOptionApplicationController.getBooleanValueByKey("Inward Billing - Mandatory permission to cancel " + toBillDepartmentType.getLabel() + " type bills", false);

        if (!(configOptionApplicationController.getBooleanValueByKey("Mandatory permission to cancel bills.", false) && allowType)) {
            return new CancelApprovalGate(CancelApprovalState.NOT_REQUIRED, null);
        }
        Request found = requestService.findRequest(b);
        if (found == null) {
            return new CancelApprovalGate(CancelApprovalState.NO_REQUEST, null);
        }
        switch (found.getStatus()) {
            case PENDING:
                return new CancelApprovalGate(CancelApprovalState.PENDING, found);
            case UNDER_REVIEW:
                return new CancelApprovalGate(CancelApprovalState.UNDER_REVIEW, found);
            case APPROVED:
                return new CancelApprovalGate(CancelApprovalState.APPROVED, found);
            default:
                return new CancelApprovalGate(CancelApprovalState.OTHER, found);
        }
    }

    public void edit() {
        if (getBill() == null) {
            return;
        }

        if (getBill().getPatientEncounter() == null) {
            return;
        }

        PatientEncounter pageCopy = getBill().getPatientEncounter();
        if (pageCopy.getId() == null) {
            patientEncounterFacade.edit(pageCopy);
            return;
        }
        // This page only edits the credit limit. The admission held in the
        // session predates any final bill settle or cancel since the page
        // opened, so saving it whole would undo that (#25521): save only the
        // credit limit onto the admission as it is in the database now.
        getFinalBillLockBean().withFinalBillVersionLock(pageCopy, () -> {
            PatientEncounter fresh = patientEncounterFacade.findWithoutCache(pageCopy.getId());
            if (fresh == null) {
                fresh = pageCopy;
            } else {
                fresh.setCreditLimit(pageCopy.getCreditLimit());
            }
            patientEncounterFacade.edit(fresh);
            if (fresh.getPaymentMethod() == PaymentMethod.Credit && fresh.getFinalBill() != null) {
                getInwardBean().updateCreditDetail(fresh, fresh.getFinalBill().getNetTotal());
            }
            getBill().setPatientEncounter(fresh);
            return null;
        });
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

//    public void update() {
//
//        for (BillItem b : bill.getBillItems()) {
//            getBillItemFacede().edit(b);
//        }
//    }
    public Sex[] getSex() {
        return Sex.values();
    }

    public void updatePatiantDetails() {
        if (bill == null || bill.getPatient() == null || bill.getPatient().getPerson() == null) {
            JsfUtil.addErrorMessage("Error in Application. Can not update.");
            return;
        }
        personFacade.edit(getBill().getPatient().getPerson());
        JsfUtil.addSuccessMessage("Patient Details Updated.");
    }

    public String fillDataForInpatientsFinalBillHeader(String template, Bill bill) {

        if (isInvalidInput(template, bill)) {
            return "";
        }

        String output = template
                .replace("{ins_name}", String.valueOf(bill.getInstitution().getName()))
                .replace("{ins_address}", String.valueOf(bill.getInstitution().getAddress()))
                .replace("{ins_phone}", String.valueOf(bill.getInstitution().getPhone()))
                .replace("{ins_fax}", String.valueOf(bill.getInstitution().getFax()))
                .replace("{ins_email}", String.valueOf(bill.getInstitution().getEmail()))
                .replace("{ins_web}", String.valueOf(bill.getInstitution().getWeb()));

        return output;
    }

    private String formatDate(Date date, SessionController sessionController) {
        return date != null ? CommonFunctions.dateToString(date, sessionController.getApplicationPreference().getLongDateFormat()) : "";
    }

    private String formatTime(Date time, SessionController sessionController) {
        return time != null ? CommonFunctions.dateToString(time, sessionController.getApplicationPreference().getLongDateFormat()) : "";
    }

    private String getAdmissionType(PatientEncounter pe) {
        return pe.getAdmissionType() != null ? pe.getAdmissionType().getName() : "";
    }

    private String getInstitutionName(PatientEncounter pe) {
        return pe.getInstitution() != null ? pe.getInstitution().getName() : "";
    }

    private String getDepartmentName(PatientEncounter pe) {
        return pe.getDepartment() != null ? pe.getDepartment().getName() : "";
    }

    private boolean isInvalidInput(String template, Bill bill) {
        return template == null || template.trim().isEmpty()
                || bill == null || bill.getPatientEncounter() == null
                || bill.getPatientEncounter().getPatient() == null
                || bill.getPatientEncounter().getPatient().getPerson() == null;
    }

//    public void replace() {
//        for (BillItem b : bill.getBillItems()) {
//            b.setAdjustedValue(b.getGrossValue());
//            getBillItemFacede().edit(b);
//        }
//    }
    public void refreshFinalBillBackwordReferenceBills() {
        withProfessionalFee = true;
        if (bill == null) {
            return;
        }
        for (Bill b : bill.getBackwardReferenceBills()) {
            //   ////// // System.out.println("b = " + b);
        }
    }

    /**
     * ActionListener chokepoint for the two remaining entry routes into
     * {@code inward_reprint_bill_final.xhtml} that select a bill from a row
     * in a search results table rather than through a dedicated navigation
     * method: {@code inward_search_final.xhtml} and
     * {@code inward_search_final_check.xhtml} (see the routes listed in that
     * page's header comment). Takes the selected bill directly as a
     * parameter instead of relying on a sibling
     * {@code f:setPropertyActionListener} (target={@link #bill}) on the same
     * command component to have already run first: that ordering is NOT
     * guaranteed — observed live, {@link #bill} was still null here when
     * invoked from {@code inward_search_final.xhtml}'s non-ajax
     * {@code p:commandLink}, so the caller must pass the bill explicitly.
     * Deliberately not merged into
     * {@link #refreshFinalBillBackwordReferenceBills()}, which is also used
     * by {@code inward_search_provisional.xhtml} to navigate to an unrelated
     * page ({@code inward_provisional_bill_edit}) where snapshot generation
     * would be pointless.
     */
    public void prepareFinalBillReprintFromSearch(Bill selectedBill) {
        // Takes the bill directly rather than relying on a sibling
        // f:setPropertyActionListener (target=#{inwardSearch.bill}) on the
        // same command component to have already run first: PrimeFaces does
        // not reliably fire this actionListener attribute after nested
        // f:setPropertyActionListener children for every command/ajax
        // combination (observed live: bill was still null here on
        // inward_search_final.xhtml's non-ajax p:commandLink, contradicting
        // the plain-JSF UICommand.broadcast() bytecode order). Setting it
        // here first makes this method self-contained regardless of
        // listener ordering.
        this.bill = selectedBill;
        if (selectedBill != null && selectedBill.getPatientEncounter() instanceof Admission) {
            admissionController.setCurrent((Admission) selectedBill.getPatientEncounter());
            admissionController.setPatient(selectedBill.getPatientEncounter().getPatient());
        }
        refreshFinalBillBackwordReferenceBills();
        refreshFinalBillPdfSnapshot();
    }

    public void makeNull() {
        bill = null;
        printPreview = false;
        fromDate = null;
        toDate = null;
        comment = null;
        user = null;
        billEntrys = null;
        billItems = null;
        billComponents = null;
        billFees = null;
        refundingItems = null;
        bills = null;
        tempbillItems = null;
        sentEmailsForBill = null;
        finalBillPdfSnapshotCacheEntry = null;
    }

    public WebUser getUser() {
        return user;
    }

    public void setUser(WebUser user) {
        // recreateModel();
        this.user = user;
        recreateModel();
    }

    public EjbApplication getEjbApplication() {
        return ejbApplication;
    }

    public void setEjbApplication(EjbApplication ejbApplication) {
        this.ejbApplication = ejbApplication;
    }

    public String navigateToFinalBillForAdmission() {
        if (admission == null) {
            JsfUtil.addErrorMessage("No Admission Selected");
            return "";
        }

        finalBillVersions = null;
        List<Bill> versions = fetchFinalBillVersions(admission);

        if (versions.isEmpty()) {
            JsfUtil.addErrorMessage("No Final Bill Created");
            return "";
        }

        if (versions.size() == 1) {
            return navigateToReprintFinalBill(versions.get(0));
        }

        return "/inward/inward_final_bill_list?faces-redirect=true";
    }

    public String navigateToManageFinalBills() {
        if (admission == null) {
            JsfUtil.addErrorMessage("No Admission Selected");
            return "";
        }

        finalBillVersions = null;
        List<Bill> versions = fetchFinalBillVersions(admission);

        if (versions.isEmpty()) {
            JsfUtil.addErrorMessage("No Final Bill Created");
            return "";
        }

        return "/inward/inward_final_bill_list?faces-redirect=true";
    }

    /**
     * Shared reprint navigation into inward_reprint_bill_final.xhtml, used both
     * by the Manage Final Bills version list ("View / Print") and by the
     * single-version auto-navigate from {@link #navigateToFinalBillForAdmission()}.
     * Forces {@link #withProfessionalFee} to true so the Final Bill / Custom Bill
     * previews render the stored {@code bill.netTotal} rather than the derived
     * hospital-only figure. Every other route into that page already sets this
     * flag; these two were leaving it at its stale session value (issue #23652).
     */
    public String navigateToReprintFinalBill(Bill b) {
        if (b == null) {
            JsfUtil.addErrorMessage("No bill selected");
            return "";
        }
        setBill(b);
        withProfessionalFee = true;
        refreshFinalBillPdfSnapshot();
        return "/inward/inward_reprint_bill_final?faces-redirect=true";
    }

    /**
     * Lazily fetches and caches all final-bill versions for the currently
     * selected {@link #admission}. Callers that switch admissions must reset
     * {@link #finalBillVersions} to null before calling this getter again.
     */
    public List<Bill> getFinalBillVersions() {
        if (finalBillVersions == null && admission != null) {
            finalBillVersions = fetchFinalBillVersions(admission);
        }
        return finalBillVersions;
    }

    private List<Bill> fetchFinalBillVersions(PatientEncounter admission) {
        // billTypeAtomic (not just billType) is required here — the cancellation-record
        // Bill created by createCancelBill() copies billType=InwardFinalBill from the
        // bill it cancels, so filtering on billType alone would list cancellation
        // records as if they were final bill versions.
        String jpql = "select b from Bill b where b.patientEncounter = :pe and b.billType = :billType"
                + " and b.billTypeAtomic = :atomic and b.retired = false order by b.finalBillVersionSerial asc";
        Map<String, Object> params = new HashMap<>();
        params.put("pe", admission);
        params.put("billType", BillType.InwardFinalBill);
        params.put("atomic", BillTypeAtomic.INWARD_FINAL_BILL);
        return getBillFacade().findByJpql(jpql, params);
    }

    public boolean hasAnyFinalBillVersion(PatientEncounter admission) {
        if (admission == null) {
            return false;
        }
        return !fetchFinalBillVersions(admission).isEmpty();
    }

    /**
     * User-facing action to mark {@code newConfirmed} as the confirmed final
     * bill version for its admission. Privilege checks are done in the XHTML
     * via {@code rendered}, not here.
     */
    public void setAsConfirmedFinalBill(Bill newConfirmed) {
        if (newConfirmed == null) {
            JsfUtil.addErrorMessage("No bill selected");
            return;
        }
        if (newConfirmed.isCancelled()) {
            JsfUtil.addErrorMessage("Cannot confirm a cancelled bill");
            return;
        }
        if (newConfirmed.getApproveAt() == null) {
            JsfUtil.addErrorMessage("Cannot confirm an unapproved bill");
            return;
        }
        setAsConfirmedFinalBillInternal(newConfirmed);
        JsfUtil.addSuccessMessage("Final Bill Version Confirmed");
        finalBillVersions = null;
    }

    /**
     * Navigates to the approval page for the given final bill version,
     * mirroring {@link #prepareEmailFinalBillVersion(Bill)}'s use of the
     * shared {@link #bill} session field for the target page.
     *
     * Also refreshes the frozen PDF snapshot cache ({@link #refreshFinalBillPdfSnapshot()})
     * so that when this route lands on an already-approved bill (the row is
     * still reachable from inward_final_bill_list.xhtml after approval, and
     * inward_final_bill_approve.xhtml shows a "This bill has already been
     * approved" panel in that case), the page can render the same frozen
     * snapshot PDF instead of the live, recomputable {@code bi:finalBill}
     * composite (issue #23848 I4). refreshFinalBillPdfSnapshot() itself is a
     * no-op for an unapproved bill, so this is safe to call unconditionally
     * here, same as every other navigation route into the reprint page.
     */
    public String navigateToApproveFinalBill(Bill b) {
        if (!webUserController.hasPrivilege("InwardFinalBillApprove")) {
            JsfUtil.addErrorMessage("You are not authorized to approve final bills");
            return "";
        }
        if (b == null) {
            JsfUtil.addErrorMessage("No bill selected");
            return "";
        }
        finalBillApproveFromPendingList = false;
        bill = b;
        refreshFinalBillPdfSnapshot();
        return "/inward/inward_final_bill_approve?faces-redirect=true";
    }

    /**
     * Approve and Back on the approve page. Goes back to the Final Bills
     * Pending Approval list when the user came from it (issue #26804),
     * otherwise to the Manage Final Bills version list, as before.
     */
    public String navigateBackFromApproveFinalBill() {
        if (finalBillApproveFromPendingList) {
            return inwardFinalBillPendingApprovalController.navigateBackToPendingApprovalList();
        }
        return "/inward/inward_final_bill_list?faces-redirect=true";
    }

    public boolean isFinalBillApproveFromPendingList() {
        return finalBillApproveFromPendingList;
    }

    public void setFinalBillApproveFromPendingList(boolean finalBillApproveFromPendingList) {
        this.finalBillApproveFromPendingList = finalBillApproveFromPendingList;
    }

    /**
     * User-facing action to approve a final bill version. Approval is a
     * prerequisite for confirming a version ({@link #setAsConfirmedFinalBill})
     * and for emailing it ({@link #emailFinalBillVersionInternal}). The
     * XHTML shows the button only with {@code InwardFinalBillApprove}; this
     * method checks the same privilege on the server (issue #26804).
     *
     * Reuses the generic {@code Bill.approveUser}/{@code approveAt} fields
     * (same pair GRN/PO/Petty Cash/etc. approval already uses) rather than a
     * final-bill-specific field, following the existing codebase convention
     * that approval state is a plain {@code approveAt != null} check scoped
     * by {@code billType}/{@code billTypeAtomic} at each call site.
     */
    public void approveFinalBillVersion(Bill b) {
        if (!webUserController.hasPrivilege("InwardFinalBillApprove")) {
            JsfUtil.addErrorMessage("You are not authorized to approve final bills");
            return;
        }
        if (b == null) {
            JsfUtil.addErrorMessage("No bill selected");
            return;
        }
        if (b.getApproveAt() != null) {
            JsfUtil.addErrorMessage("Bill already approved");
            return;
        }
        b.setApproveUser(sessionController.getLoggedUser());
        b.setApproveAt(new Date());
        getBillFacade().edit(b);

        try {
            byte[] snapshotBytes = finalBillPdfSnapshotService.getOrCreateSnapshot(b);
            // Only cache into the session-scoped field if b is the same bill
            // instance currently loaded into the session; approveFinalBillVersion
            // could theoretically be called with a different Bill than whatever
            // this session's `bill` field currently holds, and we must not
            // cross-contaminate the cache with a snapshot for a different bill.
            if (b == bill) {
                finalBillPdfSnapshotCacheEntry = new FinalBillPdfSnapshotCacheEntry(b.getId(), snapshotBytes);
            }
        } catch (Exception ex) {
            // Widened from IOException: the snapshot call can also throw an
            // unchecked PersistenceException/EJBException (e.g. the
            // FINALBILLPDFSNAPSHOT table not yet existing if the WAR is
            // deployed before DDL is applied). The bill approval above has
            // already been committed via getBillFacade().edit(b), so any
            // snapshot failure here must degrade gracefully rather than
            // propagate and give the user a scary error page for an
            // approval that actually succeeded.
            java.util.logging.Logger.getLogger(InwardSearch.class.getName())
                    .log(java.util.logging.Level.SEVERE, "Final bill PDF snapshot generation failed on approval", ex);
            JsfUtil.addErrorMessage("Final bill approved, but the PDF snapshot could not be generated: " + ex.getMessage());
        }

        auditService.logEncounterAudit(b.getPatientEncounter(), "Final Bill Version Approved",
                null, b.getId(), sessionController.getLoggedUser(),
                "Bill", b.getId());
        notificationController.createInwardFinalBillNotification(b, "FinalBillApproved");

        JsfUtil.addSuccessMessage("Final Bill Approved");
        finalBillVersions = null;
    }

    /**
     * Pure read: serves the PDF bytes already fetched/generated by whichever
     * navigation method routed into this reprint page (see
     * {@link #refreshFinalBillPdfSnapshot()}). A JSF getter is evaluated
     * multiple times per render (and again separately by PrimeFaces' dynamic
     * content resource request), so it must never itself call a service
     * method that can PERSIST a new snapshot row — that both violates the
     * "getters are pure reads" rule and caused a documented concurrency race
     * where two near-simultaneous evaluations could both see "no snapshot
     * yet" and both try to create one.
     *
     * <p>Resolved the PR #23848 review finding #1 cross-tab/cross-session
     * leak: {@code p:media} is wired with {@code cache="false"}, which makes
     * PrimeFaces re-invoke this whole getter completely fresh - guard
     * included - on the actual async dynamic-resource fetch request, which
     * is a genuinely separate, later HTTP request from the page's initial
     * render. If this session's {@link #bill} / cache fields had since moved
     * on to a different bill (a second tab, or a fast subsequent
     * navigation), reading only session state here would legitimately (and
     * wrongly) serve that other bill's bytes. The XHTML pages now nest
     * {@code <f:param name="finalBillId" value="#{inwardSearch.bill.id}" />}
     * inside the {@code p:media}, which PrimeFaces appends to the generated
     * resource URL, making the fetch self-describing: this getter reads that
     * id from the request parameter map first and, when present, resolves
     * the response for THAT id independently of whatever the session's
     * mutable fields currently hold (see
     * {@link #buildFinalBillPdfSnapshotStreamForBillId(Long)}). Only when no
     * such parameter is present (e.g. a direct getter invocation from some
     * other code path) does it fall back to the previous session-cache-based
     * behavior below, as a safety net.
     */
    public StreamedContent getFinalBillPdfSnapshotStream() {
        Long requestedBillId = readFinalBillIdRequestParam();
        if (requestedBillId != null) {
            return buildFinalBillPdfSnapshotStreamForBillId(requestedBillId);
        }

        // Fallback: no request-scoped bill id was supplied (e.g. a direct
        // getter invocation outside the p:media dynamic-resource fetch).
        // Capture the single cache entry as a local, right at entry, before
        // doing the guard check against it, so everything below - the guard
        // AND the lambda passed to the builder - reads only this local,
        // never the instance field again.
        FinalBillPdfSnapshotCacheEntry entry = this.finalBillPdfSnapshotCacheEntry;
        if (entry == null || entry.getBytes() == null) {
            return null;
        }
        if (bill == null || bill.getId() == null || !bill.getId().equals(entry.getBillId())) {
            return null;
        }
        byte[] bytes = entry.getBytes();
        String fileName = sanitizedFinalBillPdfFileName(bill.getDeptId(), bill.getId());
        return DefaultStreamedContent.builder()
                .name(fileName)
                .contentType("application/pdf")
                .stream(() -> new ByteArrayInputStream(bytes))
                .build();
    }

    /**
     * Same sanitization {@code streamReprintReceiptAsRawText()} already
     * applies to {@code deptId} before using it in a downloaded file name:
     * a raw {@code deptId} like {@code "Inward/INWFINAL/192/1"} contains
     * {@code /}, which is not valid inside a file name and would otherwise
     * truncate or corrupt the browser's saved/displayed name.
     */
    private String sanitizedFinalBillPdfFileName(String deptId, Long billId) {
        String safeName = deptId == null ? String.valueOf(billId) : deptId.replaceAll("[^A-Za-z0-9._-]", "_");
        return safeName + ".pdf";
    }

    /**
     * Reads the {@code finalBillId} request parameter that {@code p:media}
     * appends to its dynamic-resource fetch URL (via the nested
     * {@code f:param} in the XHTML), if present and parseable. Returns
     * {@code null} when absent or malformed so callers can fall back to the
     * legacy session-cache-based behavior.
     */
    private Long readFinalBillIdRequestParam() {
        try {
            String param = javax.faces.context.FacesContext.getCurrentInstance()
                    .getExternalContext().getRequestParameterMap().get("finalBillId");
            if (param == null || param.isEmpty()) {
                return null;
            }
            return Long.valueOf(param);
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * Resolves the PDF stream for a specific, explicitly-requested bill id,
     * independent of this session's mutable {@link #bill} /
     * {@link #finalBillPdfSnapshotCacheEntry} fields. Serves the session cache
     * only when it happens to already match the requested id (the common,
     * non-racing case); otherwise returns {@code null} rather than looking
     * the requested id up independently.
     *
     * <p>{@code finalBillId} is a plain, client-editable URL query parameter
     * (PrimeFaces' {@code DynamicContentSrcBuilder} just string-concatenates
     * it onto the generated resource URL; the URL's other component,
     * {@code pfdrid}, is a hash of the fixed EL expression string and is
     * constant across all sessions/bills, not a per-render secret). An
     * earlier version of this method treated a mismatch as "resolve the
     * requested id directly" - {@code getBillFacade().find(requestedBillId)}
     * followed by serving that bill's PDF once approved - which let any
     * authenticated user download any other patient's approved final bill by
     * hand-editing the id in the URL (no ownership/authorization check
     * beyond "is it approved"). Returning {@code null} on mismatch still
     * closes the original cross-tab/cross-session race (a mismatched request
     * never gets served the WRONG bill's data - it just gets nothing, which
     * the page already renders as its existing "could not be loaded"
     * fallback panel) without that unauthorized lookup-and-serve path.
     */
    private StreamedContent buildFinalBillPdfSnapshotStreamForBillId(Long requestedBillId) {
        FinalBillPdfSnapshotCacheEntry entry = this.finalBillPdfSnapshotCacheEntry;
        if (entry != null && entry.getBytes() != null && requestedBillId.equals(entry.getBillId())) {
            byte[] cachedBytes = entry.getBytes();
            String fileName = (bill != null && requestedBillId.equals(bill.getId()))
                    ? sanitizedFinalBillPdfFileName(bill.getDeptId(), bill.getId())
                    : sanitizedFinalBillPdfFileName(null, requestedBillId);
            return DefaultStreamedContent.builder()
                    .name(fileName)
                    .contentType("application/pdf")
                    .stream(() -> new ByteArrayInputStream(cachedBytes))
                    .build();
        }

        // Session cache is absent or belongs to a different bill than the
        // one this resource request was generated for. Do NOT perform an
        // independent, unauthorized lookup of the requested id - that would
        // let a client-edited finalBillId serve any other patient's PDF.
        return null;
    }

    /**
     * Generates/fetches the final bill PDF snapshot for the currently loaded
     * {@link #bill} and caches it in {@link #finalBillPdfSnapshotCacheEntry}
     * for {@link #getFinalBillPdfSnapshotStream()} to serve as a pure read.
     * Must be called by every navigation method that routes into
     * {@code inward_reprint_bill_final.xhtml} right after {@code bill} is
     * set, so the cached bytes always reflect whichever bill is currently
     * loaded — this bean is {@code @SessionScoped}, so failing to refresh
     * this field on every such navigation could leak a stale PDF from a
     * previously-viewed bill into a later view.
     *
     * <p>Captures {@link #bill} into a local at entry and uses only that
     * local for every check, the service call, and the cache entry's id -
     * never re-reading the {@link #bill} field partway through. Without
     * this, a concurrent request in the same {@code @SessionScoped} bean
     * reassigning {@link #bill} to a different bill between the service
     * call and the cache-entry construction could still produce a
     * mismatched (billId, bytes) pair even with
     * {@link FinalBillPdfSnapshotCacheEntry} making each individual
     * assignment atomic.
     */
    private void refreshFinalBillPdfSnapshot() {
        Bill snapshotBill = bill;
        finalBillPdfSnapshotCacheEntry = null;
        if (snapshotBill == null || snapshotBill.getApproveAt() == null) {
            return;
        }
        try {
            byte[] bytes = finalBillPdfSnapshotService.getOrCreateSnapshot(snapshotBill);
            finalBillPdfSnapshotCacheEntry = new FinalBillPdfSnapshotCacheEntry(snapshotBill.getId(), bytes);
        } catch (Exception ex) {
            // Degrade gracefully (widened from IOException, same rationale
            // as approveFinalBillVersion): a snapshot failure must not block
            // navigation to the reprint page.
            java.util.logging.Logger.getLogger(InwardSearch.class.getName())
                    .log(java.util.logging.Level.SEVERE, "Final bill PDF snapshot fetch/generation failed", ex);
        }
    }

    /**
     * Repoints {@code pe.finalBill} to {@code newConfirmed}, flips the
     * {@code confirmedFinalBill} flag on the old and new bills, and mirrors
     * the totals copy done in {@link BhtSummeryController#settle()}. Shared
     * by the explicit "set as confirmed" action and the cancel-triggered
     * auto-promotion of the next latest version.
     */
    private void setAsConfirmedFinalBillInternal(Bill newConfirmed) {
        PatientEncounter pe = newConfirmed.getPatientEncounter();

        Long previousFinalBillId = pe.getFinalBill() != null ? pe.getFinalBill().getId() : null;

        // Same lock as a final bill save, so one confirmed version can't race another.
        getFinalBillLockBean().withFinalBillVersionLock(pe, () -> {
            getInwardBean().unconfirmOtherFinalBills(pe, newConfirmed);

            newConfirmed.setConfirmedFinalBill(true);
            getBillFacade().edit(newConfirmed);

            pe.setFinalBill(newConfirmed);
            pe.setGrantTotal(newConfirmed.getGrantTotal());
            pe.setDiscount(newConfirmed.getDiscount());
            pe.setNetTotal(newConfirmed.getNetTotal());
            getPatientEncounterFacade().edit(pe);
            return null;
        });

        relinkPaymentBillsToConfirmedVersion(pe, newConfirmed);

        // The new version carries the admission's paid figures and company shares (#26163).
        // Its own locked transaction after the switch has committed; a failure is logged
        // and the next payment, receipt or admin reset recounts again.
        try {
            getFinalBillLockBean().withFinalBillVersionLock(pe, () -> {
                Bill fresh = getBillFacade().findWithoutCache(newConfirmed.getId());
                if (fresh == null || fresh.isRetired() || fresh.isCancelled() || !fresh.isConfirmedFinalBill()) {
                    return null;
                }
                getInwardBean().recountFinalBillPaid(fresh);
                getBillFacade().edit(fresh);
                getInwardBean().recountCreditCompanyShares(fresh);
                return null;
            });
        } catch (RuntimeException e) {
            java.util.logging.Logger.getLogger(InwardSearch.class.getName())
                    .log(java.util.logging.Level.WARNING, "Recount after confirming a final bill version failed", e);
        }

        auditService.logEncounterAudit(pe, "Final Bill Version Confirmed",
                previousFinalBillId, newConfirmed.getId(), sessionController.getLoggedUser(),
                "Bill", newConfirmed.getId());
    }

    /**
     * Re-points the admission's payment receipts at {@code newConfirmed}.
     * <p>
     * Every final bill print lists the "Paid By Patient" / "Paid By Company"
     * breakdown from {@code pe.finalBill.backwardReferenceBills} — the receipts
     * whose {@code forwardReferenceBill} is the confirmed version. Settle keeps
     * that in step via {@code BhtSummeryController#updatePaymentBillList()},
     * but confirming a different version only moved {@code pe.finalBill}: the
     * receipts stayed on whichever version was settled last, and the newly
     * confirmed version printed the paid total with no breakdown lines.
     * <p>
     * Uses the same receipt set as settle (the admission's and its child
     * admissions' {@code InwardPaymentBill}s) so both paths agree. The previous
     * holder's in-memory collection is trimmed and merged too, so the shared
     * cache does not keep listing a receipt against a version it has left.
     */
    private void relinkPaymentBillsToConfirmedVersion(PatientEncounter pe, Bill newConfirmed) {
        List<PatientEncounter> childEncounters = getInwardBean().fetchChildPatientEncounter(pe);
        List<Bill> paymentBills = getInwardBean().fetchPaymentBill(pe, childEncounters);
        if (paymentBills == null || paymentBills.isEmpty()) {
            return;
        }
        for (Bill payment : paymentBills) {
            Bill previousHolder = payment.getForwardReferenceBill();
            if (previousHolder == null || !previousHolder.getId().equals(newConfirmed.getId())) {
                payment.setForwardReferenceBill(newConfirmed);
                getBillFacade().edit(payment);
                if (previousHolder != null && previousHolder.getBackwardReferenceBills().remove(payment)) {
                    getBillFacade().edit(previousHolder);
                }
            }
            if (!newConfirmed.getBackwardReferenceBills().contains(payment)) {
                newConfirmed.getBackwardReferenceBills().add(payment);
            }
        }
        getBillFacade().edit(newConfirmed);
    }

    /**
     * User-facing action to retire (soft delete) a final bill version.
     * Irreversible — there is no un-retire action. Privilege checks are done
     * in the XHTML via {@code rendered}, not here.
     */
    public void retireFinalBillVersion(Bill b) {
        if (b == null) {
            JsfUtil.addErrorMessage("No bill selected");
            return;
        }
        if (b.isRetired()) {
            JsfUtil.addErrorMessage("Bill is already retired");
            return;
        }
        if (b.isConfirmedFinalBill()) {
            JsfUtil.addErrorMessage("Cannot retire the Confirmed Final Bill. Confirm a different version first.");
            return;
        }
        List<Bill> versions = fetchFinalBillVersions(b.getPatientEncounter());
        if (versions.size() <= 1) {
            JsfUtil.addErrorMessage("Cannot retire the only remaining final bill version");
            return;
        }
        if (hasPaidCreditCompanyBill(b)) {
            JsfUtil.addErrorMessage("Cannot retire: a credit company has paid against this final bill version");
            return;
        }

        // Before the bill itself: a retired bill can't be retired again, so a
        // failure here would otherwise leave credit bills active with no retry.
        retireCreditCompanyBills(b);

        b.setRetired(true);
        b.setRetirer(sessionController.getLoggedUser());
        b.setRetiredAt(new Date());
        getBillFacade().edit(b);

        auditService.logEncounterAudit(b.getPatientEncounter(), "Final Bill Version Retired",
                b.getId(), null, sessionController.getLoggedUser(),
                "Bill", b.getId());

        JsfUtil.addSuccessMessage("Final Bill Version Retired");
        finalBillVersions = null;
    }

    private List<Bill> fetchCreditCompanyBills(Bill finalBill) {
        String jpql = "select b from Bill b where b.referenceBill.id = :billId and b.billTypeAtomic = :bta"
                + " and b.retired = false and (b.cancelled = false or b.cancelled is null)";
        Map<String, Object> params = new HashMap<>();
        params.put("billId", finalBill.getId());
        params.put("bta", BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);
        return getBillFacade().findByJpql(jpql, params);
    }

    private boolean hasPaidCreditCompanyBill(Bill finalBill) {
        for (Bill ccBill : fetchCreditCompanyBills(finalBill)) {
            if (Math.abs(ccBill.getPaidAmount()) > 0.005) {
                return true;
            }
        }
        return false;
    }

    /**
     * A retired or cancelled final bill version no longer claims anything from
     * the credit company, so its commitment bills must not stay selectable for
     * settlement or be listed by reports that do not check the version.
     */
    private void retireCreditCompanyBills(Bill finalBill) {
        for (Bill ccBill : fetchCreditCompanyBills(finalBill)) {
            ccBill.setRetired(true);
            ccBill.setRetirer(sessionController.getLoggedUser());
            ccBill.setRetiredAt(new Date());
            getBillFacade().edit(ccBill);
        }
    }

    private String emailRecipient;
    private String emailSubject;
    private String emailBody;
    private List<EmailAttachment> pendingEmailAttachments;
    private List<AppEmail> sentEmailsForBill;

    public String getEmailRecipient() {
        return emailRecipient;
    }

    public void setEmailRecipient(String emailRecipient) {
        this.emailRecipient = emailRecipient;
    }

    public String getEmailSubject() {
        return emailSubject;
    }

    public void setEmailSubject(String emailSubject) {
        this.emailSubject = emailSubject;
    }

    public String getEmailBody() {
        return emailBody;
    }

    public void setEmailBody(String emailBody) {
        this.emailBody = emailBody;
    }

    public List<EmailAttachment> getPendingEmailAttachments() {
        return pendingEmailAttachments;
    }

    /**
     * Navigates from the Final Bill Versions list to the email review page
     * for {@code b}, prefilling recipient/subject/body so the cashier can
     * check and edit them — and attach extra documents — before anything is
     * actually sent. Replaces the old pattern of sending straight from a
     * "Recipient + Send" dialog with no review step.
     */
    public String prepareEmailFinalBillVersion(Bill b) {
        if (b == null) {
            JsfUtil.addErrorMessage("No bill selected");
            return "";
        }
        bill = b;
        PatientEncounter pe = b.getPatientEncounter();
        emailRecipient = pe != null && pe.getPatient() != null && pe.getPatient().getPerson() != null
                ? pe.getPatient().getPerson().getEmail() : null;
        emailSubject = "Final Bill " + b.getDeptId();
        emailBody = "Please find attached the final bill " + b.getDeptId() + ".";
        pendingEmailAttachments = new ArrayList<>();
        return "/inward/inward_final_bill_email?faces-redirect=true";
    }

    // Attachments are held Base64-encoded in this SessionScoped bean until sent —
    // capped here (in addition to the fileUpload's client-side sizeLimit) so a
    // careless or malicious upload can't grow session memory unbounded.
    private static final int MAX_EMAIL_ATTACHMENTS = 5;
    private static final long MAX_EMAIL_ATTACHMENT_FILE_BYTES = 10_000_000L;
    private static final long MAX_EMAIL_ATTACHMENT_TOTAL_BYTES = 20_000_000L;

    /**
     * Adds a cashier-chosen file (e.g. a supporting document requested by the
     * credit company) to the attachment list for the email being composed.
     * Kept separate from the auto-generated final bill PDF, which is always
     * attached in addition to whatever is added here.
     */
    public void uploadEmailAttachment(FileUploadEvent event) {
        if (pendingEmailAttachments == null) {
            pendingEmailAttachments = new ArrayList<>();
        }
        UploadedFile file = event.getFile();
        if (pendingEmailAttachments.size() >= MAX_EMAIL_ATTACHMENTS) {
            JsfUtil.addErrorMessage("Cannot attach more than " + MAX_EMAIL_ATTACHMENTS + " documents");
            return;
        }
        if (file.getSize() > MAX_EMAIL_ATTACHMENT_FILE_BYTES) {
            JsfUtil.addErrorMessage(file.getFileName() + " exceeds the 10MB attachment size limit");
            return;
        }
        long attachedSoFar = 0;
        for (EmailAttachment existing : pendingEmailAttachments) {
            attachedSoFar += existing.getBase64Content() != null ? existing.getBase64Content().length() * 3L / 4 : 0;
        }
        if (attachedSoFar + file.getSize() > MAX_EMAIL_ATTACHMENT_TOTAL_BYTES) {
            JsfUtil.addErrorMessage("Total attachments cannot exceed 20MB");
            return;
        }
        try {
            EmailAttachment attachment = new EmailAttachment(
                    file.getFileName(),
                    file.getContentType(),
                    Base64.getEncoder().encodeToString(file.getContent()));
            pendingEmailAttachments.add(attachment);
            JsfUtil.addSuccessMessage("Attached " + file.getFileName());
        } catch (Exception ex) {
            JsfUtil.addErrorMessage("Failed to attach file");
            java.util.logging.Logger.getLogger(InwardSearch.class.getName())
                    .log(java.util.logging.Level.SEVERE, "Final bill email attachment failed", ex);
        }
    }

    public void removeEmailAttachment(EmailAttachment attachment) {
        if (pendingEmailAttachments != null) {
            pendingEmailAttachments.remove(attachment);
        }
    }

    /**
     * Emails a one-page summary of the given final bill version (patient,
     * admission, and totals — not a full itemized reprint) as a PDF
     * attachment, plus any cashier-attached documents, and logs the send via
     * {@link AppEmail} so it shows up in the "Sent Emails" history on the
     * view/print screen.
     */
    public void emailFinalBillVersion(Bill b) {
        boolean sent = false;
        try {
            sent = emailFinalBillVersionInternal(b);
        } finally {
            // Tell the client whether the send succeeded so the dialog closes
            // only on success (see the Send button's oncomplete), mirroring
            // BhtSummeryController.addNewCreditCompany()'s creditCompanyAdded.
            if (PrimeFaces.current().isAjaxRequest()) {
                PrimeFaces.current().ajax().addCallbackParam("emailSent", sent);
            }
        }
    }

    private boolean emailFinalBillVersionInternal(Bill b) {
        if (b == null) {
            JsfUtil.addErrorMessage("No bill selected");
            return false;
        }
        // InwardSearch.bill is shared session state set by many unrelated flows
        // (interim estimates, staff payment cancel, etc.), and this page is reachable
        // by direct URL — without this check, a stale/unrelated bill left over from
        // another flow could be sent out mislabeled as a Final Bill.
        // billTypeAtomic is required in addition to billType: createCancelBill()
        // copies billType=InwardFinalBill onto the cancellation record it creates
        // (see fetchFinalBillVersions()), so billType alone would let a cancellation
        // record through as if it were a real final bill.
        if (b.getBillType() != BillType.InwardFinalBill
                || b.getBillTypeAtomic() != BillTypeAtomic.INWARD_FINAL_BILL) {
            JsfUtil.addErrorMessage("Selected bill is not a Final Bill");
            return false;
        }
        if (b.getApproveAt() == null) {
            JsfUtil.addErrorMessage("Cannot email an unapproved Final Bill");
            return false;
        }
        if (emailRecipient == null || emailRecipient.trim().isEmpty()) {
            JsfUtil.addErrorMessage("No recipient Email");
            return false;
        }
        if (!CommonFunctions.isValidEmail(emailRecipient)) {
            JsfUtil.addErrorMessage("Recipient Email is NOT valid");
            return false;
        }

        String subject = (emailSubject != null && !emailSubject.trim().isEmpty())
                ? emailSubject : "Final Bill " + b.getDeptId();
        String body = (emailBody != null && !emailBody.trim().isEmpty())
                ? emailBody : "Please find attached the final bill " + b.getDeptId() + ".";

        AppEmail email = new AppEmail();
        email.setCreatedAt(new Date());
        email.setCreater(sessionController.getLoggedUser());
        email.setReceipientEmail(emailRecipient);
        email.setMessageSubject(subject);
        email.setMessageBody(body);
        email.setDepartment(b.getDepartment());
        email.setInstitution(b.getInstitution());
        email.setBill(b);
        email.setPatientEncounter(b.getPatientEncounter());
        email.setMessageType(MessageType.InwardFinalBillEmail);
        email.setSentSuccessfully(false);
        email.setPending(true);
        emailFacade.create(email);

        boolean success = false;
        try {
            // Use the same frozen snapshot bytes served on the reprint page
            // (issue #23848 I5) instead of a second, divergent PDF generator -
            // b is already confirmed approved above, which is exactly
            // getOrCreateSnapshot's contract.
            byte[] pdfBytes = finalBillPdfSnapshotService.getOrCreateSnapshot(b);
            EmailAttachment attachment = new EmailAttachment(
                    "FinalBill_" + b.getFinalBillVersionSerial() + ".pdf",
                    "application/pdf",
                    Base64.getEncoder().encodeToString(pdfBytes));

            List<EmailAttachment> attachments = new ArrayList<>();
            attachments.add(attachment);
            if (pendingEmailAttachments != null) {
                attachments.addAll(pendingEmailAttachments);
            }

            success = emailManagerEjb.sendEmail(
                    Collections.singletonList(email.getReceipientEmail()),
                    email.getMessageBody(),
                    email.getMessageSubject(),
                    false,
                    attachments);

            if (success) {
                email.setSentAt(new Date());
                email.setSentSuccessfully(true);
                email.setPending(false);
                emailFacade.edit(email);
                JsfUtil.addSuccessMessage("Email Sent Successfully");
                pendingEmailAttachments = new ArrayList<>();
            } else {
                email.setPending(false);
                emailFacade.edit(email);
                JsfUtil.addErrorMessage("Sending Email Failed");
            }
        } catch (Exception ex) {
            email.setPending(false);
            emailFacade.edit(email);
            JsfUtil.addErrorMessage("Sending Email Failed");
            java.util.logging.Logger.getLogger(InwardSearch.class.getName())
                    .log(java.util.logging.Level.SEVERE, "Final bill email failed", ex);
        }

        sentEmailsForBill = null;
        return success;
    }

    public List<AppEmail> getSentEmailsForBill() {
        if (sentEmailsForBill == null && bill != null) {
            sentEmailsForBill = fetchSentEmailsForBill(bill);
        }
        return sentEmailsForBill;
    }

    private List<AppEmail> fetchSentEmailsForBill(Bill b) {
        String jpql = "select e from AppEmail e where e.bill = :bill order by e.createdAt desc";
        Map<String, Object> params = new HashMap<>();
        params.put("bill", b);
        return emailFacade.findByJpql(jpql, params);
    }

    public String navigateToProvisionalBillForAdmission() {
        if (admission == null) {
            JsfUtil.addErrorMessage("No Admission Selected");
            return "";
        }

        String jpql;
        Map temMap = new HashMap();
        jpql = "select b from Bill b where"
                + " b.billType = :billType and "
                + " b.retired=false ";

        jpql += " and  b.patientEncounter=:pe ";
        temMap.put("pe", admission);

        temMap.put("billType", BillType.InwardProvisionalBill);
        jpql += " order by b.id desc ";

        // bill = getBillFacade().findFirstByJpql(jpql, temMap, TemporalType.TIMESTAMP);
        bill = getBillFacade().findFirstByJpql(jpql, temMap);
        billItems = null;

        if (bill == null) {
            JsfUtil.addErrorMessage("No Provisional Bill Created");
            return "";
        }
        withProfessionalFee = false;

        return "/inward/inward_provisional_bill_edit?faces-redirect=true";
    }

    public String navigateDoctorPayment() {
        PatientEncounter pe = inwardPaymentController.getCurrent().getPatientEncounter();
        inwardPaymentController.makeNull();
        inwardPaymentController.getCurrent().setPatientEncounter(pe);
        inwardPaymentController.setPatient(pe.getPatient());
        
        inwardPaymentController.paymentListener();
        
        // Same unconditional shift check as Make a Deposit / Post Final Payment
        financialTransactionController.findNonClosedShiftStartFundBillIsAvailable();
        if (financialTransactionController.getNonClosedShiftStartFundBill() == null) {
            JsfUtil.addStartShiftFirstMessageForRedirect();
            return "/cashier/index?faces-redirect=true";
        }
        return "/inward/inward_bill_payment?faces-redirect=true";
    }

    public String navigateMakeDeposit() {
        PatientEncounter pe = inwardDepositController.getCurrent().getPatientEncounter();
        inwardDepositController.makeNull();
        inwardDepositController.getCurrent().setPatientEncounter(pe);
        inwardDepositController.setPatient(pe.getPatient());

        inwardDepositController.paymentListener();

        return inwardDepositController.navigateToInwardDeposit();
    }

    public boolean calculateRefundTotal() {
        Double d = 0.0;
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

        return true;
    }

    public String navigateToProfessionalFeeList() {
        return "/inward/inward_search_professional_estimate?faces-redirect=true";
    }

    public void dateChangeListen() {
        getBill().getPatient().getPerson().setDob(CommonFunctions.guessDob(yearMonthDay));
    }

    public Patient getPatient() {

        if (patient == null) {
            patient = new Patient();
            Person p = new Person();

            patient.setPerson(p);
        }
        return patient;
    }

    public void setPatient(Patient patient) {
        this.patient = patient;
    }

    public PersonFacade getPersonFacade() {
        return personFacade;
    }

    public void setPersonFacade(PersonFacade personFacade) {
        this.personFacade = personFacade;
    }

    public YearMonthDay getYearMonthDay() {
        if (yearMonthDay == null) {
            yearMonthDay = new YearMonthDay();
        }
        return yearMonthDay;
    }

    public void setYearMonthDay(YearMonthDay yearMonthDay) {
        this.yearMonthDay = yearMonthDay;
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

    private boolean checkInvestigation(BillItem bit) {
        HashMap hm = new HashMap();
        String sql = "SELECT p FROM PatientInvestigation p where p.retired=false and p.billItem=:bi";
        hm.put("bi", bit);
        PatientInvestigation tmp = getPatientInvestigationFacade().findFirstByJpql(sql, hm);

        if (tmp.getDataEntered()) {
            return true;
        }

        return false;
    }

    public void calculateRefundBillFees(RefundBill rb) {
        double s = 0.0;
        double b = 0.0;
        double p = 0.0;
        for (BillItem bi : refundingItems) {
            HashMap hm = new HashMap();
            String sql = "select c from BillFee c where c.billItem=:b";
            hm.put("b", bi);
            List<BillFee> rbf = getBillFeeFacade().findByJpql(sql, hm);
            for (BillFee bf : rbf) {
                if (bf.getFee().getStaff() == null) {
                    p = p + bf.getFeeValue();
                } else {
                    s = s + bf.getFeeValue();
                }
            }

        }
        rb.setStaffFee(0 - s);
        rb.setPerformInstitutionFee(0 - p);
        getBillFacade().edit(rb);
    }

    private void recreateModel() {
        billFees = null;
        billComponents = null;
        billItems = null;
        bills = null;
        printPreview = false;
        tempbillItems = null;
        comment = null;
        sentEmailsForBill = null;
    }

    /** Components of the source bill that belong to the given original item (matched by id, #25843). */
    static List<BillComponent> componentsForItem(List<BillComponent> all, BillItem original) {
        List<BillComponent> out = new ArrayList<>();
        if (all == null || original == null) {
            return out;
        }
        for (BillComponent c : all) {
            BillItem owner = c.getBillItem();
            if (owner == null) {
                continue;
            }
            if (owner == original || (owner.getId() != null && owner.getId().equals(original.getId()))) {
                out.add(c);
            }
        }
        return out;
    }

    /** Components of the source bill that have no bill item; they are reversed once, not once per item. */
    static List<BillComponent> componentsWithoutItem(List<BillComponent> all) {
        List<BillComponent> out = new ArrayList<>();
        if (all == null) {
            return out;
        }
        for (BillComponent c : all) {
            if (c.getBillItem() == null) {
                out.add(c);
            }
        }
        return out;
    }

    private void cancelBillComponents(Bill can, BillItem bt, BillItem original, List<BillComponent> sourceComponents) {
        copyReversedComponents(can, bt, componentsForItem(sourceComponents, original));
    }

    private void copyReversedComponents(Bill can, BillItem bt, List<BillComponent> sourceComponents) {
        for (BillComponent nB : sourceComponents) {
            BillComponent bC = new BillComponent();
            bC.setCatId(nB.getCatId());
            bC.setDeptId(nB.getDeptId());
            bC.setInsId(nB.getInsId());
            bC.setDepartment(nB.getDepartment());
            bC.setDeptId(nB.getDeptId());
            bC.setInstitution(nB.getInstitution());
            bC.setItem(nB.getItem());
            bC.setName(nB.getName());
            bC.setPackege(nB.getPackege());
            bC.setSpeciality(nB.getSpeciality());
            bC.setStaff(nB.getStaff());

            bC.setBill(can);
            bC.setBillItem(bt);
            bC.setCreatedAt(new Date());
            bC.setCreater(getSessionController().getLoggedUser());

            if (bC.getId() == null) {
                getBillCommponentFacade().create(bC);
            }
        }

    }

    @EJB
    private EncounterComponentFacade encounterComponentFacade;

    private void retireEncounterComponents() {
        for (BillItem b : getBillItems()) {
            for (EncounterComponent nB : getBillBean().getEncounterBillComponents(b)) {
                nB.setRetired(true);
                nB.setRetiredAt(new Date());
                nB.setRetirer(getSessionController().getLoggedUser());
                getEncounterComponentFacade().edit(nB);
            }
        }
    }

    private boolean checkPaid() {
        return checkPaid(getBill());
    }

    /** Whether any fee on this bill has already been paid out. */
    private boolean checkPaid(Bill bill) {
        HashMap hm = new HashMap();
        String sql = "SELECT bf FROM BillFee bf where bf.retired=false and bf.bill=:b ";
        hm.put("b", bill);
        List<BillFee> tempFe = getBillFeeFacade().findByJpql(sql, hm);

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

    @Inject
    private EnumController enumController;

    public boolean checkCancelBill(Bill originalBill) {
        List<PatientInvestigationStatus> availableStatus = enumController.getAvailableStatusforCancel();
        boolean canCancelBill = false;
        if (availableStatus.contains(originalBill.getStatus())) {
            canCancelBill = true;
        }
        return canCancelBill;
    }

    private boolean check() {
        if (isCancellationBill(getBill())) {
            JsfUtil.addErrorMessage("This is a cancellation bill and cannot be cancelled. To reverse it, take the payment again.");
            return true;
        }

        if (getBill().isCancelled()) {
            JsfUtil.addErrorMessage("Already Cancelled. Can not cancel again");
            return true;
        }
        
        if (getBill().isRefunded()) {
            JsfUtil.addErrorMessage("Already Returned. Can not cancel.");
            return true;
        }

        if (getBill().getPatientEncounter() == null) {
            JsfUtil.addErrorMessage("You can't cancel Because this Bill has no BHT");
            return true;
        }
        
        if (getBill().getPatientEncounter().isDischarged()) {
            JsfUtil.addErrorMessage("You can't cancel. Because this BHT is Already Discharged.");
            return true;
        }

        if (getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Please select a payment Method.");
            return true;
        }
        
        if (getComment() == null || getComment().trim().equals("")) {
            JsfUtil.addErrorMessage("Please enter a comment");
            return true;
        }

        return false;
    }

    private boolean checkInvestigation() {
        return checkInvestigation(getBill());
    }

    private boolean checkInvestigation(Bill forBill) {
        String sql = "SELECT p FROM PatientInvestigation p where p.retired=false "
                + " and p.billItem.bill.id=" + forBill.getId();
        List<PatientInvestigation> tmp = getPatientInvestigationFacade().findByJpql(sql);

        for (PatientInvestigation p : tmp) {
            if (p.getDataEntered()) {
                return true;
            }
        }

        return false;
    }

    public void cancelBill() {
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {

            if (check()) {
                return;
            }

            if (getBill().getPatientEncounter().isPaymentFinalized()) {
                JsfUtil.addErrorMessage("Final Payment is Finalized You can't Cancel");
                return;
            }

            CancelledBill cb = createCancelBill();
            //Copy & paste
            if (webUserController.hasPrivilege("LabBillCancelling")) {

                if (cb.getId() == null) {
                    getBillFacade().create(cb);
                }
                cancelBillItems(cb);
                getBill().setCancelled(true);
                getBill().setCancelledBill(cb);
                getBillFacade().edit((BilledBill) getBill());
                JsfUtil.addSuccessMessage("Cancelled");

                printPreview = true;
            } else {
                getEjbApplication().getBillsToCancel().add(cb);
                JsfUtil.addSuccessMessage("Awaiting Cancellation");
            }

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
            return;
        }

    }

    /**
     * Re-reads the bill with the given id (and its admission) fresh from the database,
     * for the locked cancel steps, which work only on this copy and never on the
     * session-scoped page state. The page's bill is refreshed only when it is still
     * the same bill, so another tab's selection is not replaced.
     *
     * @return the fresh bill, or null after an error message when it cannot be found,
     * is already cancelled or retired, or no longer belongs to the locked admission.
     */
    private Bill loadFreshBillOrRefuse(Long billId, Long lockEncounterId) {
        Bill freshBill = getBillFacade().findWithoutCache(billId);
        if (freshBill == null) {
            JsfUtil.addErrorMessage("This bill could not be found. Please search it again.");
            return null;
        }
        if (freshBill.getPatientEncounter() != null && freshBill.getPatientEncounter().getId() != null) {
            if (lockEncounterId != null && !lockEncounterId.equals(freshBill.getPatientEncounter().getId())) {
                JsfUtil.addErrorMessage("This bill's admission has changed. Please search it again.");
                return null;
            }
            PatientEncounter freshEncounter = getPatientEncounterFacade().findWithoutCache(freshBill.getPatientEncounter().getId());
            if (freshEncounter != null) {
                freshBill.setPatientEncounter(freshEncounter);
            }
        } else if (lockEncounterId != null) {
            JsfUtil.addErrorMessage("This bill's admission has changed. Please search it again.");
            return null;
        }
        if (lockEncounterId == null && freshBill.getPatientEncounter() != null) {
            // The bill had no admission when selected, so no lock was taken; it has one now.
            JsfUtil.addErrorMessage("This bill's admission has changed. Please search it again.");
            return null;
        }
        if (this.bill != null && billId.equals(this.bill.getId())) {
            this.bill = freshBill;
            this.billItems = null;
        }
        if (refuseIfCancellationBill(freshBill)) {
            return null;
        }
        if (freshBill.isCancelled() || freshBill.isRetired()) {
            JsfUtil.addErrorMessage("This bill was already cancelled, possibly by another user. It was not cancelled again.");
            return null;
        }
        return freshBill;
    }

    public void cancelBillService() {
        final Bill selected = billMatchingPostedIdOrRefuse(CancelPageKind.SERVICE);
        if (selected == null) {
            return;
        }
        if (refuseIfCancellationBill(selected)) {
            return;
        }
        if (selected == null || selected.getId() == null || selected.getId() == 0) {
            JsfUtil.addErrorMessage("No Bill to cancel");
            return;
        }
        // Bind the target now. This bean is session scoped, so another tab can replace the
        // selected bill while this request waits for the lock; the locked part must only
        // use these captured values, never the page state.
        final Long targetBillId = selected.getId();
        final PatientEncounter lockEncounter = selected.getPatientEncounter();
        final Long lockEncounterId = lockEncounter == null ? null : lockEncounter.getId();
        final String targetComment = getComment();
        final PaymentMethod targetPaymentMethod = paymentMethod;
        // Check and cancellation writes run under the admission's lock and commit before it
        // is released, so two sessions cancelling the same bill cannot both pass the check.
        if (lockEncounter == null || lockEncounterId == null) {
            cancelBillServiceUnderLock(targetBillId, lockEncounterId, targetComment, targetPaymentMethod, false);
            return;
        }
        getFinalBillLockBean().withFinalBillVersionLock(lockEncounter, () -> {
            cancelBillServiceUnderLock(targetBillId, lockEncounterId, targetComment, targetPaymentMethod, false);
        });
    }

    /**
     * Cancels one inward service bill for a caller that holds the bill itself, such
     * as the Batch Cancel button on the theatre surgery service page. It runs the
     * same locked checks and the same reversal as {@link #cancelBillService()}, and
     * it needs no payment method, because inward service bills are charged to the
     * admission and not paid.
     *
     * <p>It also applies the cancel-approval rule of
     * {@link #cancelApprovalGateOf(Bill)}. A bill that needs an approved request
     * and has none is skipped with a message naming it. This path never creates a
     * request and never navigates.</p>
     */
    public boolean cancelBillServiceOf(Bill target, String comments) {
        if (target == null || target.getId() == null || target.getId() == 0) {
            JsfUtil.addErrorMessage("No Bill to cancel");
            return false;
        }
        if (refuseIfCancellationBill(target)) {
            return false;
        }
        CancelApprovalGate gate = cancelApprovalGateOf(target);
        if (gate.state != CancelApprovalState.NOT_REQUIRED && gate.state != CancelApprovalState.APPROVED) {
            JsfUtil.addErrorMessage("Bill " + target.getDeptId() + " was not cancelled. It needs an approved cancel request. Cancel it with the single cancel.");
            return false;
        }
        final Long targetBillId = target.getId();
        final PatientEncounter lockEncounter = target.getPatientEncounter();
        final Long lockEncounterId = lockEncounter == null ? null : lockEncounter.getId();
        // The locked cancel opens the print preview of this page; a batch must not.
        final boolean printPreviewBefore = printPreview;
        try {
            if (lockEncounter == null || lockEncounterId == null) {
                cancelBillServiceUnderLock(targetBillId, lockEncounterId, comments, null, true);
            } else {
                getFinalBillLockBean().withFinalBillVersionLock(lockEncounter, () -> {
                    cancelBillServiceUnderLock(targetBillId, lockEncounterId, comments, null, true);
                });
            }
        } finally {
            printPreview = printPreviewBefore;
        }
        Bill after = getBillFacade().findWithoutCache(targetBillId);
        boolean cancelled = after != null && after.isCancelled();
        if (!cancelled) {
            JsfUtil.addErrorMessage("Bill " + target.getDeptId() + " was not cancelled.");
        }
        return cancelled;
    }

    private void cancelBillServiceUnderLock(Long billId, Long lockEncounterId, String c, PaymentMethod pm, boolean completeApprovedRequestOnly) {
        {

            Bill b = loadFreshBillOrRefuse(billId, lockEncounterId);
            if (b == null) {
                return;
            }

            if (b.getCheckedBy() != null) {
                JsfUtil.addErrorMessage("Checked Bill. Can not cancel");
                return;
            }

            if (b.isCancelled()) {
                JsfUtil.addErrorMessage("Already Cancelled. Can not cancel again");
                return;
            }
            if (b.isRefunded()) {
                JsfUtil.addErrorMessage("Already Returned. Can not cancel.");
                return;
            }

            if (b.getPatientEncounter() == null) {
                JsfUtil.addErrorMessage("You can't cancel Because this Bill has no BHT");
                return;
            }

            if (b.getPatientEncounter().isPaymentFinalized()) {
                JsfUtil.addErrorMessage("Final Payment is Finalized You can't Cancel");
                return;
            }

            if (b.getPatientEncounter().isDischarged()) {
                JsfUtil.addErrorMessage("Sorry, patient is discharged.");
                return;
            }

            if (b.getPatientEncounter().isNursingDischarged()
                    && !getWebUserController().hasPrivilege("InwardProcessCancelAfterNursingDischarge")) {
                JsfUtil.addErrorMessage("Cannot cancel services: nursing discharge has been confirmed for this patient.");
                return;
            }

            if (checkPaid(b)) {
                JsfUtil.addErrorMessage("Doctor Payment Already Paid So Cant Cancel Bill");
                return;
            }

            if (!checkCancelBill(b)) {
                JsfUtil.addErrorMessage("This bill is processed in the Laboratory.");
                return;
            }

            if (checkInvestigation(b)) {
                JsfUtil.addErrorMessage("Lab Report was already Entered .you cant Cancel");
                return;
            }

            if (configOptionApplicationController.getBooleanValueByKey("Enable the Special Privilege of Canceling Inward Service Bills", false)) {
                if (!getWebUserController().hasPrivilege("LabBillCancelSpecial")) {
                    JsfUtil.addErrorMessage("You have no privilege to cancel This Bill");
                    return;
                }
            }

            // Same reversal the admission-cancel path runs, so the two cannot drift.
            CancelledBill cb = reverseInwardServiceBill(b, c, BillTypeAtomic.INWARD_SERVICE_BILL_CANCELLATION);

            try {
                if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                    for (PatientInvestigation pi : patientInvestigationController.getPatientInvestigationsFromBill(b)) {
                        labTestHistoryController.addCancelHistory(pi, sessionController.getDepartment(), c);
                    }
                }
            } catch (Exception e) {
            }

            JsfUtil.addSuccessMessage("Cancelled");

            if (configOptionApplicationController.getBooleanValueByKey("Mandatory permission to cancel bills.", false)) {
                Request billRequest = requestService.findRequest(b);
                if (billRequest != null
                        && (!completeApprovedRequestOnly || billRequest.getStatus() == RequestStatus.APPROVED)) {

                    List<Bill> requestBills = new ArrayList<>();
                    requestBills.add(b);
                    requestController.setBills(requestBills);
                    requestController.complteRequest(billRequest);
                }
            }

            printPreview = true;

        }

    }

    public void cancelInwardProfessionalFeeBill() {
        if (refuseIfCancellationBill(getBill())) {
            return;
        }
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {

            if (getBill().getCheckedBy() != null) {
                JsfUtil.addErrorMessage("Checked Bill. Can not cancel");
                return;
            }

            if (getBill().isCancelled()) {
                JsfUtil.addErrorMessage("Already Cancelled. Can not cancel again");
                return;
            }
            if (getBill().isRefunded()) {
                JsfUtil.addErrorMessage("Already Returned. Can not cancel.");
                return;
            }

            if (getBill().getPatientEncounter() == null) {
                JsfUtil.addErrorMessage("You can't cancel Because this Bill has no BHT");
                return;
            }

            if (getBill().getPatientEncounter().isPaymentFinalized()) {
                JsfUtil.addErrorMessage("Final Payment is Finalized You can't Cancel");
                return;
            }

            if (getBill().getPatientEncounter().isDischarged()) {
                JsfUtil.addErrorMessage("Sorry, patient is discharged.");
                return;
            }

            if (checkPaid()) {
                JsfUtil.addErrorMessage("Doctor Payment Already Paid So Cant Cancel Bill");
                return;
            }

            CancelledBill cb = createCancelBill();
            cb.setBillTypeAtomic(BillTypeAtomic.INWARD_PROFESSIONAL_FEE_BILL_CANCELLATION);
            if (cb.getId() == null) {
                getBillFacade().create(cb);
            }
            cancelBillItems(cb);
            getBill().setCancelled(true);
            getBill().setCancelledBill(cb);

            getBill().setPaymentMethod(null);
            cb.setPaymentMethod(null);

            getBillFacade().edit(cb);
            getBillFacade().edit((BilledBill) getBill());
            getBillBean().updateSurgeryServiceBatchBillAfterSave(getBill().getForwardReferenceBill());
            JsfUtil.addSuccessMessage("Cancelled");

            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    public void cancelTheatreProfessionalFeeBill() {
        if (refuseIfCancellationBill(getBill())) {
            return;
        }
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {

            if (getBill().getCheckedBy() != null) {
                JsfUtil.addErrorMessage("Checked Bill. Can not cancel");
                return;
            }

            if (getBill().isCancelled()) {
                JsfUtil.addErrorMessage("Already Cancelled. Can not cancel again");
                return;
            }
            if (getBill().isRefunded()) {
                JsfUtil.addErrorMessage("Already Returned. Can not cancel.");
                return;
            }

            if (getBill().getPatientEncounter() == null) {
                JsfUtil.addErrorMessage("You can't cancel Because this Bill has no BHT");
                return;
            }

            if (getBill().getPatientEncounter().isPaymentFinalized()) {
                JsfUtil.addErrorMessage("Final Payment is Finalized You can't Cancel");
                return;
            }

            if (getBill().getPatientEncounter().isDischarged()) {
                JsfUtil.addErrorMessage("Sorry, patient is discharged.");
                return;
            }

            if (checkPaid()) {
                JsfUtil.addErrorMessage("Doctor Payment Already Paid So Cant Cancel Bill");
                return;
            }

            if (getBill().getPatient() == null && getBill().getPatientEncounter().getPatient() != null) {
                getBill().setPatient(getBill().getPatientEncounter().getPatient());
            }

            CancelledBill cb = createCancelBill();
            cb.setBillTypeAtomic(BillTypeAtomic.INWARD_THEATRE_PROFESSIONAL_FEE_BILL_CANCELLATION);
            if (cb.getPatient() == null && getBill().getPatient() != null) {
                cb.setPatient(getBill().getPatient());
            }
            if (cb.getId() == null) {
                getBillFacade().create(cb);
            }
            cancelBillItems(cb);
            getBill().setCancelled(true);
            getBill().setCancelledBill(cb);

            getBill().setPaymentMethod(null);
            cb.setPaymentMethod(null);

            getBillFacade().edit(cb);
            getBillFacade().edit((BilledBill) getBill());
            getBillBean().updateSurgeryServiceBatchBillAfterSave(getBill().getForwardReferenceBill());
            JsfUtil.addSuccessMessage("Cancelled");

            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    @Inject
    private InwardBeanController inwardBean;
    @EJB
    CashTransactionBean cashTransactionBean;

    /**
     * Writes the reversal Payment rows for an inward cancellation bill (#25178).
     * <p>
     * When the original bill has active payments, they are mirrored one for one
     * with {@link PaymentService#createPaymentsForCancelling(Bill, Bill)}, so
     * each original Payment gets exactly one negated Payment whatever was
     * selected on the cancel page. Only when the original has no Payment rows at all (not even retired ones) is the
     * payment data from the cancel page used (read through the getter, never the
     * raw field).
     *
     * @return the created payments (empty only when the original bill itself
     * had no payments), or null after an error message was shown because the
     * original had payments and no reversal could be written. Callers must
     * return without reporting success on null.
     */
    private List<Payment> createReversalPayments(Bill cb, Bill original, PaymentMethod pm) {
        List<Payment> originalPayments = billService.fetchBillPayments(original);
        int originalCount = countNonRetiredPayments(originalPayments);
        boolean originalHasNoPaymentRows = originalPayments == null || originalPayments.isEmpty();
        PaymentMethodData pmd = getPaymentMethodData();
        List<Payment> created = null;
        if (originalCount > 0) {
            created = paymentService.createPaymentsForCancelling(cb, original, true);
        } else if (originalHasNoPaymentRows && pm != null && hasUsablePaymentData(pm, pmd)) {
            // Only when the original never had Payment rows. If all its rows are
            // retired there is no active money to reverse, so nothing is written.
            // Nothing was ever credited to the drawer for this original, so the
            // fallback must not subtract from it.
            created = paymentService.createPaymentWithoutDrawer(cb, pmd);
        }
        if (created == null) {
            created = new ArrayList<>();
        }
        if (originalCount > 0 && created.size() != originalCount) {
            java.util.logging.Logger.getLogger(InwardSearch.class.getName()).log(java.util.logging.Level.SEVERE,
                    "Inward cancellation bill {0} has no complete reversal payment for original bill {1}",
                    new Object[]{cb.getId(), original.getId()});
            JsfUtil.addErrorMessage("The cancellation bill was saved but its reversal payment could not be written. Do not hand over cash for this cancellation. Please contact support.");
            return null;
        }
        return created;
    }

    private boolean hasUsablePaymentData(PaymentMethod pm, PaymentMethodData pmd) {
        if (pmd == null) {
            return false;
        }
        if (pm == PaymentMethod.MultiplePaymentMethods) {
            return pmd.getPaymentMethodMultiple() != null
                    && pmd.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails() != null
                    && !pmd.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().isEmpty();
        }
        return true;
    }

    private int countNonRetiredPayments(List<Payment> payments) {
        int n = 0;
        if (payments != null) {
            for (Payment p : payments) {
                if (!p.isRetired()) {
                    n++;
                }
            }
        }
        return n;
    }

    public void cancelBillPayment() {
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {

            if (check()) {
                return;
            }

            if (isRefundBill(getBill())) {
                JsfUtil.addErrorMessage("This is a refund bill and cannot be cancelled here.");
                return;
            }

            if (getBill().getCheckedBy() != null) {
                JsfUtil.addErrorMessage("Checked Bill. Can not cancel");
                return;
            }

            double dbl = getInwardBean().getPaidValue(getBill().getPatientEncounter());

            if (dbl < getBill().getNetTotal()) {
                JsfUtil.addErrorMessage("This Bht has No Enough Vallue To Cancel");
            }

//            if (getBill().getPatientEncounter().isPaymentFinalized()) {
//                JsfUtil.addErrorMessage("Final Payment is Finalized You can't Cancel");
//                return;
//            }
            CancelledBill cb = createCancelDepositBill();
            //Copy & paste

            getBillFacade().create(cb);
            cancelBillItems(cb);
            getBill().setCancelled(true);
            getBill().setCancelledBill(cb);
            getBillFacade().edit((BilledBill) getBill());

            BillBeanController.FinalBillLinkResult link = getBillBean().linkToFreshFinalBillAndRefresh(getBill().getPatientEncounter(), cb);
            if (!link.isLinked()) {
                JsfUtil.addErrorMessage("The final bill of this admission is cancelled, so this cancellation was not added to it. Please check the admission's final bill.");
            }

            List<Payment> payments = createReversalPayments(cb, getBill(), cb.getPaymentMethod());
            if (payments == null) {
                return;
            }
            paymentService.updateBalances(payments);

            WebUser wb = getCashTransactionBean().saveBillCashOutTransaction(cb, getSessionController().getLoggedUser());
            getSessionController().setLoggedUser(wb);
            JsfUtil.addSuccessMessage("Cancelled");

            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
            return;
        }

    }

    public void cancelDepositBillPayment() {
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {

            if (check()) {
                return;
            }

            if (isRefundBill(getBill())) {
                JsfUtil.addErrorMessage("This is a refund bill and cannot be cancelled here.");
                return;
            }

            if (getBill().getCheckedBy() != null) {
                JsfUtil.addErrorMessage("Checked Bill. Can not cancel");
                return;
            }

            if (getBill().isRefunded()) {
                JsfUtil.addErrorMessage("This bill has already been refunded and cannot be cancelled.");
                return;
            }

            double dbl = getInwardBean().getPaidValue(getBill().getPatientEncounter());

            if (dbl < getBill().getNetTotal()) {
                JsfUtil.addErrorMessage("This Bht has No Enough Vallue To Cancel");
            }

//            if (getBill().getPatientEncounter().isPaymentFinalized()) {
//                JsfUtil.addErrorMessage("Final Payment is Finalized You can't Cancel");
//                return;
//            }
            CancelledBill cb = createCancelDepositBill();
            //Copy & paste

            getBillFacade().create(cb);
            cancelBillItems(cb);
            getBill().setCancelled(true);
            getBill().setCancelledBill(cb);
            getBillFacade().edit((BilledBill) getBill());

            BillBeanController.FinalBillLinkResult link = getBillBean().linkToFreshFinalBillAndRefresh(getBill().getPatientEncounter(), cb);
            if (!link.isLinked()) {
                JsfUtil.addErrorMessage("The final bill of this admission is cancelled, so this cancellation was not added to it. Please check the admission's final bill.");
            }

            List<Payment> reversalPayments = createReversalPayments(cb, getBill(), cb.getPaymentMethod());
            if (reversalPayments == null) {
                return;
            }
            // These two paths do not call updateBalances (it would also touch staff and
            // credit rows), so restore only the patient deposit balance (#25178).
            paymentService.restorePatientDepositBalances(reversalPayments, getBill());

            WebUser wb = getCashTransactionBean().saveBillCashOutTransaction(cb, getSessionController().getLoggedUser());
            getSessionController().setLoggedUser(wb);
            JsfUtil.addSuccessMessage("Cancelled");

            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
            return;
        }

    }

    public void cancelInwardDepositBill() {
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {

            if (check()) {
                return;
            }

            if (isRefundBill(getBill())) {
                JsfUtil.addErrorMessage("This is a refund bill and cannot be cancelled here.");
                return;
            }

            if (getBill().getCheckedBy() != null) {
                JsfUtil.addErrorMessage("Checked Bill. Can not cancel");
                return;
            }

            if (getBill().isRefunded()) {
                JsfUtil.addErrorMessage("This bill has already been refunded and cannot be cancelled.");
                return;
            }

            double dbl = getInwardBean().getPaidValue(getBill().getPatientEncounter());

            if (dbl < getBill().getNetTotal()) {
                JsfUtil.addErrorMessage("This Bht has No Enough Vallue To Cancel");
                return;
            }

            CancelledBill cb = createCancelInwardDepositBill();

            getBillFacade().create(cb);
            cancelBillItems(cb);
            getBill().setCancelled(true);
            getBill().setCancelledBill(cb);
            getBillFacade().edit((BilledBill) getBill());

            BillBeanController.FinalBillLinkResult link = getBillBean().linkToFreshFinalBillAndRefresh(getBill().getPatientEncounter(), cb);
            if (!link.isLinked()) {
                JsfUtil.addErrorMessage("The final bill of this admission is cancelled, so this cancellation was not added to it. Please check the admission's final bill.");
            }

            List<Payment> reversalPayments = createReversalPayments(cb, getBill(), cb.getPaymentMethod());
            if (reversalPayments == null) {
                return;
            }
            // These two paths do not call updateBalances (it would also touch staff and
            // credit rows), so restore only the patient deposit balance (#25178).
            paymentService.restorePatientDepositBalances(reversalPayments, getBill());

            WebUser wb = getCashTransactionBean().saveBillCashOutTransaction(cb, getSessionController().getLoggedUser());
            getSessionController().setLoggedUser(wb);
            JsfUtil.addSuccessMessage("Cancelled");

            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
        }
    }

    public CashTransactionBean getCashTransactionBean() {
        return cashTransactionBean;
    }

    public void setCashTransactionBean(CashTransactionBean cashTransactionBean) {
        this.cashTransactionBean = cashTransactionBean;
    }

    public void cancelBillRefund() {
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {

            if (check()) {
                return;
            }

            if (getBill().getCheckedBy() != null) {
                JsfUtil.addErrorMessage("Checked Bill. Can not cancel");
                return;
            }

            if (getBill().isCancelled()) {
                JsfUtil.addErrorMessage("This bill has already been cancelled.");
                return;
            }

//            if (getBill().getPatientEncounter().isPaymentFinalized()) {
//                JsfUtil.addErrorMessage("Final Payment is Finalized You can't Cancel");
//                return;
//            }
            RefundBill cb = createRefundCancelBill();
            //Copy & paste
            getBillFacade().create(cb);
            cancelBillItems(cb);
            getBill().setCancelled(true);
            getBill().setCancelledBill(cb);
            getBillFacade().edit(getBill());
            clearOriginalRefundedFlagIfNoActiveRefunds(getBill());

            List<Payment> payments = createReversalPayments(cb, getBill(), cb.getPaymentMethod());
            if (payments == null) {
                return;
            }
            paymentService.updateBalances(payments);

            BillBeanController.FinalBillLinkResult link = getBillBean().linkToFreshFinalBillAndRefresh(getBill().getPatientEncounter(), cb);
            if (!link.isLinked()) {
                JsfUtil.addErrorMessage("The final bill of this admission is cancelled, so this cancellation was not added to it. Please check the admission's final bill.");
            }

            WebUser wb = getCashTransactionBean().saveBillCashInTransaction(cb, getSessionController().getLoggedUser());
            getSessionController().setLoggedUser(wb);
            JsfUtil.addSuccessMessage("Cancelled");

            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
            return;
        }

    }

    /**
     * After a deposit/payment refund is cancelled, frees the original bill
     * when no other active refund remains, so it can be cancelled or refunded
     * again (#25751). If other active refunds remain, keeps the original marked
     * refunded and points it at the latest active one. A failure here is logged
     * and never reported as a failed cancellation.
     *
     * @param cancelledRefund the refund bill that was just cancelled
     */
    private void clearOriginalRefundedFlagIfNoActiveRefunds(Bill cancelledRefund) {
        try {
            Bill originalRef = cancelledRefund.getReferenceBill();
            if (originalRef == null || originalRef.getId() == null) {
                return;
            }
            Bill original = getBillFacade().find(originalRef.getId());
            if (original == null || !original.isRefunded()) {
                return;
            }
            Map<String, Object> params = new HashMap<>();
            params.put("origId", original.getId());
            params.put("btas", Arrays.asList(
                    BillTypeAtomic.INWARD_DEPOSIT_REFUND,
                    BillTypeAtomic.INWARD_PAYMENT_REFUND));
            // countByJpql, not findLongByJpql: findLongByJpql swallows a failure and returns 0,
            // which would wrongly free the original while a refund is still active.
            Long activeRefunds = getBillFacade().countByJpql(
                    "SELECT COUNT(r) FROM Bill r WHERE r.referenceBill.id = :origId "
                    + "AND r.billTypeAtomic IN :btas "
                    + "AND r.cancelled = false "
                    + "AND r.retired = false",
                    params);
            if (activeRefunds == null) {
                return;
            }
            if (activeRefunds == 0L) {
                original.setRefunded(false);
                original.setRefundedBill(null);
                getBillFacade().edit(original);
            } else if (original.getRefundedBill() != null
                    && cancelledRefund.getId() != null
                    && cancelledRefund.getId().equals(original.getRefundedBill().getId())) {
                Bill latest = getBillFacade().findFirstByJpql(
                        "SELECT r FROM Bill r WHERE r.referenceBill.id = :origId "
                        + "AND r.billTypeAtomic IN :btas "
                        + "AND r.cancelled = false "
                        + "AND r.retired = false ORDER BY r.id DESC",
                        params);
                if (latest != null) {
                    original.setRefundedBill(latest);
                    getBillFacade().edit(original);
                }
            }
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Could not recalculate the refunded flag of the original bill after cancelling refund bill id "
                    + (cancelledRefund == null ? null : cancelledRefund.getId()), e);
        }
    }

    public boolean cancelBillPayment(Bill bill) {
        if (bill != null && bill.getId() != null && bill.getId() != 0) {

            if (check()) {
                return true;
            }

            if (isCancellationBill(bill)) {
                JsfUtil.addErrorMessage("This is a cancellation bill and cannot be cancelled. To reverse it, take the payment again.");
                return true;
            }
            if (isRefundBill(bill)) {
                JsfUtil.addErrorMessage("This is a refund bill and cannot be cancelled here.");
                return true;
            }


            CancelledBill cb = createCancelBill();
            //Copy & paste
            getBillFacade().create(cb);
            cancelBillItems(cb);
            bill.setCancelled(true);
            bill.setCancelledBill(cb);
            getBillFacade().edit((BilledBill) bill);

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
            return true;
        }

        return false;
    }

    public void cancelFinalBillPayment() {
        final Bill selected = billMatchingPostedIdOrRefuse(CancelPageKind.FINAL);
        if (selected == null) {
            return;
        }
        if (refuseIfCancellationBill(selected)) {
            return;
        }
        if (selected.getId() != null && selected.getId() != 0) {

            long dayCount = CommonFunctions.getDayCount(selected.getCreatedAt(), new Date());
            boolean disableTimeLimit = configOptionApplicationController.getBooleanValueByKey("Disable Time Limit on Final Bill Cancellation", false);
            boolean hasPrivilege = getWebUserController().hasPrivilege("InwardFinalBillCancel");

            // Skip time check if both conditions are true: time limit is disabled AND user has privilege
            if (!disableTimeLimit && Math.abs(dayCount) > 3 && !hasPrivilege) {
                JsfUtil.addErrorMessage("You can't cancel bills older than 3 days without special privileges.");
                return;
            }

            if (selected.isCancelled()) {
                JsfUtil.addErrorMessage("Already Cancelled. Can not cancel again");
                return;
            }
            if (selected.isRefunded()) {
                JsfUtil.addErrorMessage("Already Returned. Can not cancel.");
                return;
            }

            if (selected.getPatientEncounter() == null) {
                JsfUtil.addErrorMessage("You can't cancel Because this Bill has no BHT");
                return;
            }

            if (getComment() == null || getComment().trim().equals("")) {
                JsfUtil.addErrorMessage("Please enter a comment");
                return;
            }

            if (hasPaidCreditCompanyBill(selected)) {
                JsfUtil.addErrorMessage("Cannot cancel: a credit company has paid against this final bill");
                return;
            }

            // The bill and admission held by this session-scoped page can be older than
            // the database: another user may have cancelled this final bill, paid
            // against it or settled a newer version since the page opened. Re-read
            // both under the final bill lock and decide on those copies, so a stale
            // page never cancels twice or writes old admission totals back (#25544).
            PatientEncounter pageEncounter = selected.getPatientEncounter();
            final Long targetBillId = selected.getId();
            final Long targetEncounterId = pageEncounter.getId();
            boolean cancelled = getFinalBillLockBean().withFinalBillVersionLock(pageEncounter,
                    () -> cancelFinalBillPaymentUnderLock(targetBillId, targetEncounterId));
            if (!cancelled) {
                return;
            }

            JsfUtil.addSuccessMessage("Cancelled");

            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
            return;
        }

    }

    /**
     * The cancel itself, run while holding the final bill lock of the admission.
     * Works on fresh copies of the final bill and the admission.
     *
     * @return true when the bill was cancelled; false after an error message.
     */
    private boolean cancelFinalBillPaymentUnderLock(Long billId, Long encounterId) {
        Bill freshBill = getBillFacade().findWithoutCache(billId);
        if (freshBill == null) {
            JsfUtil.addErrorMessage("This final bill could not be found. Please search it again.");
            return false;
        }
        PatientEncounter freshEncounter = encounterId == null ? null : getPatientEncounterFacade().findWithoutCache(encounterId);
        if (freshEncounter != null) {
            freshBill.setPatientEncounter(freshEncounter);
        }
        // Show the current state from here on, whatever the outcome.
        this.bill = freshBill;

        if (freshBill.isCancelled()) {
            JsfUtil.addErrorMessage("This final bill was already cancelled, possibly by another user. It was not cancelled again.");
            return false;
        }
        if (freshBill.isRefunded()) {
            JsfUtil.addErrorMessage("Already Returned. Can not cancel.");
            return false;
        }
        if (freshBill.getPatientEncounter() == null) {
            JsfUtil.addErrorMessage("You can't cancel Because this Bill has no BHT");
            return false;
        }
        if (hasPaidCreditCompanyBill(freshBill)) {
            JsfUtil.addErrorMessage("Cannot cancel: a credit company has paid against this final bill");
            return false;
        }

        boolean wasConfirmedFinalBill = getBill().isConfirmedFinalBill();

        retireCreditCompanyBills(getBill());

        CancelledBill cb = createCancelBill();
        //Copy & paste
        if (cb.getId() == null) {
            getBillFacade().create(cb);
        }
        cancelBillItems(cb);
        getBill().setCancelled(true);
        getBill().setCancelledBill(cb);
        getBill().setConfirmedFinalBill(false);
        getBillFacade().edit((BilledBill) getBill());

        // Only the cancellation of the *confirmed* version affects the encounter's
        // totals/paymentFinalized/finalBill — cancelling an already-superseded,
        // non-confirmed version must leave the confirmed version's state untouched.
        if (wasConfirmedFinalBill) {
            List<Bill> remainingVersions = fetchFinalBillVersions(getBill().getPatientEncounter());
            List<Bill> nonCancelled = new ArrayList<>();
            if (remainingVersions != null) {
                for (Bill v : remainingVersions) {
                    if (!v.isCancelled()) {
                        nonCancelled.add(v);
                    }
                }
            }
            if (nonCancelled.isEmpty()) {
                getBill().getPatientEncounter().setGrantTotal(0);
                getBill().getPatientEncounter().setDiscount(0);
                getBill().getPatientEncounter().setNetTotal(0);
                getBill().getPatientEncounter().setAdjustedTotal(0);
                getBill().getPatientEncounter().setPaymentFinalized(false);
                getBill().getPatientEncounter().setCreditUsedAmount(0);
                getBill().getPatientEncounter().setFinalBill(null);
                getPatientEncounterFacade().edit(getBill().getPatientEncounter());
            } else {
                Bill nextConfirmed = nonCancelled.get(0);
                for (Bill v : nonCancelled) {
                    if (v.getFinalBillVersionSerial() != null
                            && (nextConfirmed.getFinalBillVersionSerial() == null
                            || v.getFinalBillVersionSerial() > nextConfirmed.getFinalBillVersionSerial())) {
                        nextConfirmed = v;
                    }
                }
                // nextConfirmed was loaded by a separate query, so its patientEncounter
                // association is a distinct (though same-row) managed instance from
                // getBill().getPatientEncounter(). Force identity before promoting so
                // setAsConfirmedFinalBillInternal's edit() is the single, authoritative
                // persist for this encounter — otherwise a second edit() on the stale
                // getBill().getPatientEncounter() instance would silently clobber the
                // finalBill repoint this call just made.
                nextConfirmed.setPatientEncounter(getBill().getPatientEncounter());
                setAsConfirmedFinalBillInternal(nextConfirmed);
            }
        } else {
            getPatientEncounterFacade().edit(getBill().getPatientEncounter());
        }

        return true;
    }

    public void cancelProvisionalBillPayment() {
        final Bill selected = billMatchingPostedIdOrRefuse(CancelPageKind.PROVISIONAL);
        if (selected == null) {
            return;
        }
        if (refuseIfCancellationBill(selected)) {
            return;
        }
        if (selected == null || selected.getId() == null || selected.getId() == 0) {
            JsfUtil.addErrorMessage("No Bill to cancel");
            return;
        }
        // Bind the target now. This bean is session scoped, so another tab can replace the
        // selected bill while this request waits for the lock; the locked part must only
        // use these captured values, never the page state.
        final Long targetBillId = selected.getId();
        final PatientEncounter lockEncounter = selected.getPatientEncounter();
        final Long lockEncounterId = lockEncounter == null ? null : lockEncounter.getId();
        final String targetComment = getComment();
        final PaymentMethod targetPaymentMethod = paymentMethod;
        // Check and cancellation writes run under the admission's lock and commit before it
        // is released, so two sessions cancelling the same bill cannot both pass the check.
        if (lockEncounter == null || lockEncounterId == null) {
            cancelProvisionalBillPaymentUnderLock(targetBillId, lockEncounterId, targetComment, targetPaymentMethod);
            return;
        }
        getFinalBillLockBean().withFinalBillVersionLock(lockEncounter, () -> {
            cancelProvisionalBillPaymentUnderLock(targetBillId, lockEncounterId, targetComment, targetPaymentMethod);
        });
    }

    private void cancelProvisionalBillPaymentUnderLock(Long billId, Long lockEncounterId, String c, PaymentMethod pm) {
        {

            Bill b = loadFreshBillOrRefuse(billId, lockEncounterId);
            if (b == null) {
                return;
            }

            long dayCount = CommonFunctions.getDayCount(b.getCreatedAt(), new Date());
            boolean disableTimeLimit = configOptionApplicationController.getBooleanValueByKey("Disable Time Limit on Provisional Bill Cancellation", false);
            boolean hasPrivilege = true;

            // Skip time check if both conditions are true: time limit is disabled AND user has privilege
            if (!disableTimeLimit && Math.abs(dayCount) > 3 && !hasPrivilege) {
                JsfUtil.addErrorMessage("You can't cancel bills older than 3 days without special privileges.");
                return;
            }

            if (b.isCancelled()) {
                JsfUtil.addErrorMessage("Already Cancelled. Can not cancel again");
                return;
            }
            if (b.isRefunded()) {
                JsfUtil.addErrorMessage("Already Returned. Can not cancel.");
                return;
            }

            if (b.getPatientEncounter() == null) {
                JsfUtil.addErrorMessage("You can't cancel Because this Bill has no BHT");
                return;
            }

            if (c == null || c.trim().equals("")) {
                JsfUtil.addErrorMessage("Please enter a comment");
                return;
            }

            SourceRows rows = loadSourceRowsForCancel(b);
            CancelledBill cb = createCancelBill(b, c, pm, BillTypeAtomic.INWARD_SERVICE_BILL_CANCELLATION);
            cb.setBillTypeAtomic(BillTypeAtomic.INWARD_PROVISIONAL_BILL_CANCELLATION);
            //Copy & paste
            if (cb.getId() == null) {
                getBillFacade().create(cb);
            }
            cancelBillItems(cb, rows);
            b.setCancelled(true);
            b.setCancelledBill(cb);
            getBillFacade().edit((BilledBill) b);

//            b.getPatientEncounter().setGrantTotal(0);
//            b.getPatientEncounter().setDiscount(0);
//            b.getPatientEncounter().setNetTotal(0);
//            b.getPatientEncounter().setAdjustedTotal(0);
//            b.getPatientEncounter().setPaymentFinalized(false);
//            b.getPatientEncounter().setCreditUsedAmount(0);
//            getPatientEncounterFacade().edit(b.getPatientEncounter());
            JsfUtil.addSuccessMessage("Cancelled");

            printPreview = true;

        }

    }

    private boolean checkBathcReferenceBill() {
        String sql = "select b from BilledBill b "
                + " where b.retired=false "
                + " and b.cancelled=false "
                + " and b.forwardReferenceBill=:bil "
                + " and b.surgeryBillType!=:sbt ";
        HashMap hm = new HashMap();
        hm.put("sbt", SurgeryBillType.TimedService);
        hm.put("bil", getBill());
        ////// // System.out.println("getBillFacade().findFirstByJpql(sql, hm) = " + getBillFacade().findFirstByJpql(sql, hm));
        Bill b = getBillFacade().findFirstByJpql(sql, hm);
        if (b == null && checkBathcReferenceBillTimeService()) {
            return false;
        } else {
            if (b != null) {
            }
            return true;
        }
    }

    public String getRowStyleClass(BillItem bip) {
        if (bip.getNetValue() != 0) {
            return "non-zero-value-row";
        }
        return null; // Return null for rows with netValue equal to 0
    }

    public boolean checkBathcReferenceBillTimeService() {
        String sql = "select b from BilledBill b "
                + " where b.retired=false "
                + " and b.cancelled=false "
                + " and b.forwardReferenceBill=:bil "
                + " and b.surgeryBillType=:sbt ";
        HashMap hm = new HashMap();
        hm.put("sbt", SurgeryBillType.TimedService);
        hm.put("bil", getBill());

        List<Bill> bs = getBillFacade().findByJpql(sql, hm);
        ////// // System.out.println("bs = " + bs);
        for (Bill b : bs) {
            List<EncounterComponent> enc = getBillBean().getEncounterComponents(b);
            ////// // System.out.println("enc = " + enc);
            for (EncounterComponent e : enc) {
                ////// // System.out.println("e = " + e);
                ////// // System.out.println("e.getBillFee().getPatientItem().isRetired() = " + e.getBillFee().getPatientItem().isRetired());
                if (!e.getBillFee().getPatientItem().isRetired()) {
                    return false;
                }
            }

        }

        return true;
    }

    public void cancelSurgeryBill() {
        if (refuseIfCancellationBill(getBill())) {
            return;
        }
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {

//            if (check()) {
//                return;
//            }
            if (checkBathcReferenceBill()) {
                JsfUtil.addErrorMessage("There is some bills refering this Surgery .Cancel those bills first");
                return;
            }
            if (getBill().getPatientEncounter() != null && getBill().getPatientEncounter().isDischarged()) {
                JsfUtil.addErrorMessage("Sorry, patient is discharged.");
                return;
            }

            if (getBill().isCompleted()) {
                JsfUtil.addErrorMessage("This surgery has been validated and is locked. Cannot cancel.");
                return;
            }

            if (getBill().getPatientEncounter() != null && getBill().getPatientEncounter().isNursingDischarged()
                    && !webUserController.hasPrivilege("InwardProcessCancelAfterNursingDischarge")) {
                JsfUtil.addErrorMessage("Cannot cancel services: nursing discharge has been confirmed for this patient.");
                return;
            }

            CancelledBill cb = createCancelBill();
            //Copy & paste
            if (cb.getId() == null) {
                getBillFacade().create(cb);
            }
//            only cancell the sergery bill
//            cancelBillItems(cb);
            getBill().setCancelled(true);
            getBill().setCancelledBill(cb);
            getBillFacade().edit((BilledBill) getBill());

            JsfUtil.addSuccessMessage("Cancelled");

            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
            return;
        }

    }

    private CancelledBill createCancelBill() {
        return createCancelBill(getBill(), comment, paymentMethod, BillTypeAtomic.INWARD_SERVICE_BILL_CANCELLATION);
    }

    /**
     * The contra-bill for {@code source}, driven by parameters rather than page
     * state so the same construction serves both the cancel screens and the
     * programmatic reversal in
     * {@link #reverseInwardServiceBill(Bill, String, BillTypeAtomic)}.
     */
    private CancelledBill createCancelBill(Bill source, String comments, PaymentMethod cancelPaymentMethod, BillTypeAtomic cancellationAtomic) {
        CancelledBill cb = new CancelledBill();
        cb.copy(source);
        cb.invertAndAssignValuesFromOtherBill(source);
        cb.setBilledBill(source);

        ////////////
        cb.setBillDate(new Date());
        cb.setBillTime(new Date());
        cb.setCreatedAt(new Date());
        cb.setCreater(getSessionController().getLoggedUser());
        cb.setComments(comments);
        cb.setPaymentMethod(cancelPaymentMethod);
        //TODO: Find null Point Exception

        cb.setDepartment(getSessionController().getDepartment());
        cb.setInstitution(getSessionController().getInstitution());

        cb.setDeptId(getBillNumberBean().departmentBillNumberGeneratorInNewTransaction(getSessionController().getDepartment(), source.getBillType(), BillClassType.CancelledBill, BillNumberSuffix.INWCAN));
        cb.setInsId(getBillNumberBean().institutionBillNumberGeneratorInNewTransaction(getSessionController().getInstitution(), source.getBillType(), BillClassType.CancelledBill, BillNumberSuffix.INWCAN));
//        cb.setBillType(BillType.InwardProfessional);
        cb.setBillTypeAtomic(cancellationAtomic);
        return cb;
    }

    /**
     * Reverses one already-validated inward service bill with an exact-opposite
     * contra-bill, without touching this bean's page state.
     *
     * <p>Same machinery as {@link #cancelBillService()} - that method keeps every
     * one of its guards and delegates the reversal here - so a programmatic
     * caller cannot drift from what the cancel screen produces. Used when an
     * admission carrying automatic admission charges is itself cancelled
     * (issue #23594), stamped with
     * {@code INWARD_SERVICE_BILL_CANCELLATION_DURING_BATCH_BILL_CANCELLATION}.</p>
     *
     * <p>The caller is responsible for the eligibility checks: this method
     * assumes the bill may be reversed.</p>
     */
    public CancelledBill reverseInwardServiceBill(Bill source, String comments, BillTypeAtomic cancellationAtomic) {
        SourceRows rows = loadSourceRowsForCancel(source);
        CancelledBill cb = createCancelBill(source, comments, null, cancellationAtomic);
        if (cb.getId() == null) {
            getBillFacade().create(cb);
        }

        cancelBillItems(cb, rows);
        retireTimedServicesOfCancelledBill(source);

        source.setCancelled(true);
        source.setCancelledBill(cb);
        //To null payment methord
        source.setPaymentMethod(null);
        cb.setPaymentMethod(null);

        getBillFacade().edit(cb);
        getBillFacade().edit(source);

        getBillBean().updateSurgeryServiceBatchBillAfterSave(source.getForwardReferenceBill());

        return cb;
    }

    /**
     * Retires the timed services whose charge sits on a bill being cancelled,
     * the same way the Timed Services page's Remove does. The bill and its
     * contra-bill already net the charge to zero; without this the service
     * itself kept running, so the interim bill and the Invoice Journal added
     * live accrual for it, nursing discharge was blocked by it, and the
     * discharge auto-stop re-priced it onto the cancelled bill (#24548).
     */
    private void retireTimedServicesOfCancelledBill(Bill source) {
        String jpql = "select i from PatientItem i"
                + " where i.retired = false"
                + " and type(i.item) = :cls"
                + " and i.billItem.bill = :bill";
        Map<String, Object> params = new HashMap<>();
        params.put("cls", com.divudi.core.entity.inward.TimedItem.class);
        params.put("bill", source);
        List<PatientItem> items = patientItemFacade.findByJpql(jpql, params);
        if (items == null) {
            return;
        }
        Date now = new Date();
        for (PatientItem pi : items) {
            Map<String, Object> before = new java.util.LinkedHashMap<>();
            before.put("item", pi.getItem() != null ? pi.getItem().getName() : null);
            before.put("fromTime", pi.getFromTime());
            before.put("toTime", pi.getToTime());
            before.put("serviceValue", pi.getServiceValue());
            pi.setRetired(true);
            pi.setRetiredAt(now);
            pi.setRetirer(getSessionController().getLoggedUser());
            pi.setRetireComments("Bill " + source.getDeptId() + " cancelled");
            patientItemFacade.edit(pi);
            Map<String, Object> after = new java.util.LinkedHashMap<>();
            after.put("retired", true);
            after.put("cancelledBill", source.getDeptId());
            auditService.logEncounterAudit(pi.getPatientEncounter(), "Timed Service Retired With Cancelled Bill",
                    before, after, getSessionController().getLoggedUser(), "PatientItem", pi.getId());
        }
    }

    /**
     * Whether {@code bill} can be reversed at all. Mirrors the blocking checks
     * {@link #cancelBillService()} applies to the bill itself.
     *
     * @return null when it can, otherwise the reason it cannot
     */
    public String inwardServiceBillReversalBlockedReason(Bill bill) {
        if (bill == null) {
            return "No bill to cancel";
        }
        if (bill.getCheckedBy() != null) {
            return "Bill " + bill.getDeptId() + " has been checked and cannot be cancelled";
        }
        if (bill.isCancelled()) {
            return null;
        }
        if (bill.isRefunded()) {
            return "Bill " + bill.getDeptId() + " has already been returned and cannot be cancelled";
        }
        if (checkPaid(bill)) {
            return "A doctor payment has already been made against bill " + bill.getDeptId();
        }
        return null;
    }

    private CancelledBill createCancelDepositBill() {
        CancelledBill cb = new CancelledBill();
        cb.copy(getBill());
        cb.invertAndAssignValuesFromOtherBill(getBill());
        cb.setBilledBill(getBill());
        if (getBill().getPatient() != null) {
            cb.setPatient(getBill().getPatient());
        } else if (getBill().getPatientEncounter() != null) {
            cb.setPatient(getBill().getPatientEncounter().getPatient());
        }

        ////////////
        cb.setBillDate(new Date());
        cb.setBillTime(new Date());
        cb.setCreatedAt(new Date());
        cb.setCreater(getSessionController().getLoggedUser());
        cb.setComments(comment);
        cb.setPaymentMethod(paymentMethod);
        //TODO: Find null Point Exception

        cb.setDepartment(getSessionController().getDepartment());
        cb.setInstitution(getSessionController().getInstitution());

//        cb.setBillType(BillType.InwardProfessional);
        cb.setBillTypeAtomic(BillTypeAtomic.INWARD_PAYMENT_CANCELLATION);

        AdmissionType admissionTypeForBillNumber = getBill().getPatientEncounter() != null
                ? getBill().getPatientEncounter().getAdmissionType() : null;
        cb.setDeptId(getBillNumberBean().departmentInwardPaymentBillNumberGenerator(getSessionController().getDepartment(), cb.getBillTypeAtomic(), admissionTypeForBillNumber));
        cb.setInsId(getBillNumberBean().institutionInwardPaymentBillNumberGenerator(getSessionController().getInstitution(), cb.getBillTypeAtomic(), admissionTypeForBillNumber));
        return cb;
    }

    private CancelledBill createCancelInwardDepositBill() {
        CancelledBill cb = new CancelledBill();
        cb.copy(getBill());
        cb.invertAndAssignValuesFromOtherBill(getBill());
        cb.setBilledBill(getBill());
        if (getBill().getPatient() != null) {
            cb.setPatient(getBill().getPatient());
        } else if (getBill().getPatientEncounter() != null) {
            cb.setPatient(getBill().getPatientEncounter().getPatient());
        }

        ////////////
        cb.setBillDate(new Date());
        cb.setBillTime(new Date());
        cb.setCreatedAt(new Date());
        cb.setCreater(getSessionController().getLoggedUser());
        cb.setComments(comment);
        cb.setPaymentMethod(paymentMethod);
        //TODO: Find null Point Exception

        cb.setDepartment(getSessionController().getDepartment());
        cb.setInstitution(getSessionController().getInstitution());

        cb.setBillTypeAtomic(BillTypeAtomic.INWARD_DEPOSIT_CANCELLATION);

        AdmissionType admissionTypeForBillNumber = getBill().getPatientEncounter() != null
                ? getBill().getPatientEncounter().getAdmissionType() : null;
        cb.setDeptId(getBillNumberBean().departmentInwardPaymentBillNumberGenerator(getSessionController().getDepartment(), cb.getBillTypeAtomic(), admissionTypeForBillNumber));
        cb.setInsId(getBillNumberBean().institutionInwardPaymentBillNumberGenerator(getSessionController().getInstitution(), cb.getBillTypeAtomic(), admissionTypeForBillNumber));

        return cb;
    }

    public void listnerForPaymentMethodChange(Bill b) {
        if (getPaymentMethod() == PaymentMethod.PatientDeposit) {
            getPaymentMethodData().getPatient_deposit().setPatient(b.getPatientEncounter().getPatient());
            getPaymentMethodData().getPatient_deposit().setTotalValue(b.getTotal());
            PatientDeposit pd = patientDepositController.checkDepositOfThePatient(b.getPatientEncounter().getPatient(), sessionController.getDepartment());
            if (pd != null && pd.getId() != null) {
                getPaymentMethodData().getPatient_deposit().getPatient().setHasAnAccount(true);
                getPaymentMethodData().getPatient_deposit().setPatientDepost(pd);
            }
        } else if (getPaymentMethod() == PaymentMethod.Card) {
            getPaymentMethodData().getCreditCard().setTotalValue(b.getTotal());
        } else if (getPaymentMethod() == PaymentMethod.MultiplePaymentMethods) {
            getPaymentMethodData().getPatient_deposit().setPatient(b.getPatientEncounter().getPatient());
//            getPaymentMethodData().getPatient_deposit().setTotalValue(calculatRemainForMultiplePaymentTotal());
            PatientDeposit pd = patientDepositController.checkDepositOfThePatient(b.getPatientEncounter().getPatient(), sessionController.getDepartment());

            if (pd != null && pd.getId() != null) {
                boolean hasPatientDeposit = false;
                for (ComponentDetail cd : getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                    if (cd.getPaymentMethod() == PaymentMethod.PatientDeposit) {
                        hasPatientDeposit = true;
                        cd.getPaymentMethodData().getPatient_deposit().setPatient(b.getPatientEncounter().getPatient());
                        cd.getPaymentMethodData().getPatient_deposit().setPatientDepost(pd);

                    }
                }
            }

        }
    }

    private RefundBill createRefundCancelBill() {
        RefundBill cb = new RefundBill();
        cb.invertQty();
        cb.copy(getBill());
        cb.setRefundedBill(getBill());
        cb.setBillDate(new Date());
        cb.setBillTime(new Date());
        cb.setCreatedAt(new Date());
        cb.setCreater(getSessionController().getLoggedUser());
        cb.setPaymentMethod(getPaymentMethod());
        cb.setComments(comment);
        //TODO: Find null Point Exception

        cb.setDepartment(getSessionController().getLoggedUser().getDepartment());
        cb.setInstitution(getSessionController().getInstitution());

        BillTypeAtomic cancelAtomic = getBill().getBillTypeAtomic() == BillTypeAtomic.INWARD_DEPOSIT_REFUND
                ? BillTypeAtomic.INWARD_DEPOSIT_REFUND_CANCELLATION
                : BillTypeAtomic.INWARD_PAYMENT_REFUND_CANCELLATION;
        cb.setBillTypeAtomic(cancelAtomic);

        AdmissionType admissionTypeForBillNumber = getBill().getPatientEncounter() != null
                ? getBill().getPatientEncounter().getAdmissionType() : null;
        cb.setDeptId(getBillNumberBean().departmentInwardPaymentBillNumberGenerator(getSessionController().getDepartment(), cancelAtomic, admissionTypeForBillNumber));
        cb.setInsId(getBillNumberBean().institutionInwardPaymentBillNumberGenerator(getSessionController().getInstitution(), cancelAtomic, admissionTypeForBillNumber));

        cb.invertAndAssignValuesFromOtherBill(getBill());
        return cb;
    }

    public void cancelProfessional() {
        final Bill selected = billMatchingPostedIdOrRefuse(CancelPageKind.PROFESSIONAL);
        if (selected == null) {
            return;
        }
        if (refuseIfCancellationBill(selected)) {
            return;
        }
        if (selected == null || selected.getId() == null || selected.getId() == 0) {
            JsfUtil.addErrorMessage("No Bill to cancel");
            return;
        }
        // Bind the target now. This bean is session scoped, so another tab can replace the
        // selected bill while this request waits for the lock; the locked part must only
        // use these captured values, never the page state.
        final Long targetBillId = selected.getId();
        final PatientEncounter lockEncounter = selected.getPatientEncounter();
        final Long lockEncounterId = lockEncounter == null ? null : lockEncounter.getId();
        final String targetComment = getComment();
        final PaymentMethod targetPaymentMethod = paymentMethod;
        // Check and cancellation writes run under the admission's lock and commit before it
        // is released, so two sessions cancelling the same bill cannot both pass the check.
        if (lockEncounter == null || lockEncounterId == null) {
            cancelProfessionalUnderLock(targetBillId, lockEncounterId, targetComment, targetPaymentMethod);
            return;
        }
        getFinalBillLockBean().withFinalBillVersionLock(lockEncounter, () -> {
            cancelProfessionalUnderLock(targetBillId, lockEncounterId, targetComment, targetPaymentMethod);
        });
    }

    private void cancelProfessionalUnderLock(Long billId, Long lockEncounterId, String c, PaymentMethod pm) {
        {

            Bill b = loadFreshBillOrRefuse(billId, lockEncounterId);
            if (b == null) {
                return;
            }

            if (c == null || c.trim().isEmpty()) {
                JsfUtil.addErrorMessage("Please enter a comment");
                return;
            }

            if (b.getCheckedBy() != null) {
                JsfUtil.addErrorMessage("Checked Bill. Can not cancel");
                return;
            }

            if (b.isCancelled()) {
                JsfUtil.addErrorMessage("Already Cancelled. Can not cancel again");
                return;
            }
            if (b.isRefunded()) {
                JsfUtil.addErrorMessage("Already Returned. Can not cancel.");
                return;
            }

            if (b.getPatientEncounter() == null) {
                JsfUtil.addErrorMessage("You can't cancel Because this Bill has no BHT");
                return;
            }

            if (b.getPatientEncounter().isPaymentFinalized()) {
                JsfUtil.addErrorMessage("Final Payment is Finalized You can't Cancel");
                return;
            }

            if (b.getPatientEncounter().isDischarged()) {
                JsfUtil.addErrorMessage("Sorry, patient is discharged.");
                return;
            }

            if (checkPaid(b)) {
                JsfUtil.addErrorMessage("Doctor Payment Already Paid So Cant Cancel Bill");
                return;
            }

            SourceRows rows = loadSourceRowsForCancel(b);
            CancelledBill cb = createCancelBill(b, c, pm, BillTypeAtomic.INWARD_PROFESSIONAL_FEE_BILL_CANCELLATION);

            //Copy & paste
            if (cb.getId() == null) {
                getBillFacade().create(cb);
            }
            cancelBillItems(cb, rows);
            b.setCancelled(true);
            b.setCancelledBill(cb);
            getBillFacade().edit((BilledBill) b);
            JsfUtil.addSuccessMessage("Cancelled");

            WebUser wb = getCashTransactionBean().saveBillCashInTransaction(cb, getSessionController().getLoggedUser());
            getSessionController().setLoggedUser(wb);
            printPreview = true;

        }

    }

    List<Bill> billsToApproveCancellation;
    List<Bill> billsApproving;
    private CancelledBill billForCancel;

    public void approveCancellation() {

        if (billsApproving == null) {
            JsfUtil.addErrorMessage("Select Bill to Approve Cancell");
            return;
        }
        for (Bill b : billsApproving) {

            b.setApproveUser(getSessionController().getCurrent());
            b.setApproveAt(Calendar.getInstance().getTime());

            if (b.getId() == null) {
                getBillFacade().create(b);
            }

            cancelBillItems(b);
            b.getBilledBill().setCancelled(true);
            b.getBilledBill().setCancelledBill(b);

            getBillFacade().edit((BilledBill) getBill());

            ejbApplication.getBillsToCancel().remove(b);

            JsfUtil.addSuccessMessage("Cancelled");

        }

        billForCancel = null;
    }

    public List<Bill> getBillsToApproveCancellation() {
        //////// // System.out.println("1");
        billsToApproveCancellation = ejbApplication.getBillsToCancel();
        return billsToApproveCancellation;
    }

    public void setBillsToApproveCancellation(List<Bill> billsToApproveCancellation) {
        this.billsToApproveCancellation = billsToApproveCancellation;
    }

    public List<Bill> getBillsApproving() {
        return billsApproving;
    }

    public void setBillsApproving(List<Bill> billsApproving) {
        this.billsApproving = billsApproving;
    }

    private void cancelBillItems(Bill can) {
        for (BillItem nB : getBillItems()) {
            copyCancelledBillItem(can, nB, getBillComponents());
        }
        copyReversedComponents(can, null, componentsWithoutItem(getBillComponents()));
    }

    /** Items and components of a source bill, read before anything is saved. */
    private static class SourceRows {

        final List<BillItem> items;
        final List<BillComponent> components;

        SourceRows(List<BillItem> items, List<BillComponent> components) {
            this.items = items;
            this.components = components;
        }
    }

    /**
     * Reads the rows to reverse from an explicit source bill (not this bean's
     * page state). Call it BEFORE the cancellation bill is saved: a read failure
     * then propagates with nothing persisted, instead of leaving a saved
     * cancellation bill while the original stays uncancelled.
     */
    private SourceRows loadSourceRowsForCancel(Bill source) {
        Map<String, Object> hm = new HashMap<>();
        hm.put("b", source);
        List<BillItem> sourceItems = getBillItemFacede().findByJpql(
                "SELECT b FROM BillItem b WHERE b.retired=false and b.bill=:b ", hm, TemporalType.TIMESTAMP);
        List<BillComponent> sourceComponents = getBillCommponentFacade().findByJpql(
                "SELECT b FROM BillComponent b WHERE b.retired=false and b.bill=:b ", hm, TemporalType.TIMESTAMP);
        return new SourceRows(sourceItems == null ? new ArrayList<>() : sourceItems,
                sourceComponents == null ? new ArrayList<>() : sourceComponents);
    }

    /** Writes the reversal rows, read earlier by {@link #loadSourceRowsForCancel(Bill)}, onto the contra-bill. */
    private void cancelBillItems(Bill can, SourceRows rows) {
        for (BillItem nB : rows.items) {
            copyCancelledBillItem(can, nB, rows.components);
        }
        copyReversedComponents(can, null, componentsWithoutItem(rows.components));
    }

    /**
     * Writes the inverted BillItem, its components and its fees onto the
     * contra-bill. The fees are the half that matters: a reversal that copies
     * only bill items cancels as zero, since the totals are summed from fees.
     */
    private void copyCancelledBillItem(Bill can, BillItem nB, List<BillComponent> sourceComponents) {
        BillItem b = new BillItem();
        b.setBill(can);
        b.copy(nB);
        b.invertValue(nB);

        b.setCreatedAt(new Date());
        b.setCreater(getSessionController().getLoggedUser());

        if (b.getId() == null) {
            getBillItemFacede().create(b);
        }

        cancelBillComponents(can, b, nB, sourceComponents);

        String sql = "Select bf From BillFee bf where bf.retired=false and bf.billItem.id=" + nB.getId();
        List<BillFee> tmp = getBillFeeFacade().findByJpql(sql);

        cancelBillFee(can, b, tmp);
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

        if (checkPaid()) {
            JsfUtil.addErrorMessage("Doctor Payment Already Paid So Cant Cancel Bill");
            return true;
        }

        if (getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Please select a payment scheme.");
            return true;
        }

        if (getComment() == null || getComment().trim().equals("")) {
            JsfUtil.addErrorMessage("Please enter a comment");
            return true;
        }

        return false;
    }

    public List<Payment> createPayment(Bill bill, PaymentMethod pm) {
        List<Payment> pays = new ArrayList<>();
        Payment p = new Payment();
        p.setBill(bill);
        setPaymentMethodData(p, pm);
        pays.add(p);
        return pays;
    }

    public void setPaymentMethodData(Payment p, PaymentMethod pm) {

        p.setInstitution(getSessionController().getInstitution());
        p.setDepartment(getSessionController().getDepartment());
        p.setCreatedAt(new Date());
        p.setCreater(getSessionController().getLoggedUser());
        p.setPaymentMethod(pm);

        p.setPaidValue(p.getBill().getNetTotal());

        if (p.getId() == null) {
            paymentFacade.create(p);
        }

    }

    public void cancelPaymentBill() {
        if (refuseIfCancellationBill(getBill())) {
            return;
        }
        if (getBill() != null && getBill().getId() != null && getBill().getId() != 0) {
            if (errorCheck()) {
                return;
            }
            // No drawer balance check here on purpose. Cancelling a staff payment
            // reverses an outgoing payment, so cash moves *into* the drawer - see the
            // saveBillCashInTransaction() call below. Requiring the drawer to already
            // hold the bill value is the precondition for paying money out, and it
            // blocked cancellations whenever the cashier had since handed cash over.
            // (Issue #23926)
            CancelledBill cb = createCancelBill();
            //Copy & paste

            getBillFacade().create(cb);
            cancelBillItemsPayment(cb);
            cancelPaymentItems(bill);
            getBill().setCancelled(true);
            getBill().setCancelledBill(cb);
            getBillFacade().edit(getBill());
            List<Payment> cancelPayment = createPayment(cb, cb.getPaymentMethod());
            drawerController.updateDrawerForIns(cancelPayment);
            JsfUtil.addSuccessMessage("Cancelled");

            WebUser wb = getCashTransactionBean().saveBillCashInTransaction(cb, getSessionController().getLoggedUser());
            getSessionController().setLoggedUser(wb);
            printPreview = true;

        } else {
            JsfUtil.addErrorMessage("No Bill to cancel");
            return;
        }
    }

    private void cancelPaymentItems(Bill pb) {
        List<BillItem> pbis;
        pbis = getBillItemFacede().findByJpql("SELECT b FROM BillItem b WHERE b.retired=false and b.bill.id=" + pb.getId());
        for (BillItem pbi : pbis) {
            if (pbi.getPaidForBillFee() != null) {
                pbi.getPaidForBillFee().setPaidValue(0.0);
                getBillFeeFacade().edit(pbi.getPaidForBillFee());
            }
        }
    }

    private void cancelBillFee(Bill can, BillItem bt, List<BillFee> tmp) {
        if (tmp == null) {
            return;
        }
        for (BillFee nB : tmp) {
            BillFee bf = new BillFee();
            bf.copy(nB);
            bf.invertValue(nB);
            // A reversal mirrors its original, so a doctor-collected fee stays out of the sums (#17490).
            bf.setCollectedByDoctorAtBilling(nB.isCollectedByDoctorAtBilling());

            bf.setBill(can);
            bf.setBillItem(bt);
            bf.setCreatedAt(new Date());
            bf.setCreater(getSessionController().getLoggedUser());

            if (bf.getId() == null) {
                getBillFeeFacade().create(bf);
            }
        }
    }

    private void cancelBillItemsPayment(Bill can) {
        for (BillItem nB : getBillItems()) {
            BillItem b = new BillItem();
            b.setBill(can);
            b.setItem(nB.getItem());

            b.setNetValue(0 - nB.getNetValue());
            b.setGrossValue(0 - nB.getGrossValue());
            b.setRate(0 - nB.getRate());

            b.setCatId(nB.getCatId());
            b.setDeptId(nB.getDeptId());
            b.setInsId(nB.getInsId());
            b.setDiscount(nB.getDiscount());
            b.setQty(1.0);
            b.setRate(nB.getRate());

            b.setCreatedAt(new Date());
            b.setCreater(getSessionController().getLoggedUser());

            b.setPaidForBillFee(nB.getPaidForBillFee());

            ////// // System.out.println("nB.getPaidForBillFee() = " + nB.getPaidForBillFee());
            getBillItemFacede().create(b);

            cancelBillComponents(can, b, nB, getBillComponents());

            String sql = "Select bf From BillFee bf where bf.retired=false and bf.billItem.id=" + nB.getId();
            List<BillFee> tmp = getBillFeeFacade().findByJpql(sql);

            cancelBillFee(can, b, tmp);

        }
        copyReversedComponents(can, null, componentsWithoutItem(getBillComponents()));
    }

    private void cancelBillFee(Bill can, BillItem bt) {
        for (BillFee nB : getBillFees()) {
            BillFee bf = new BillFee();
            bf.copy(nB);
            bf.invertValue(nB);
            // A reversal mirrors its original, so a doctor-collected fee stays out of the sums (#17490).
            bf.setCollectedByDoctorAtBilling(nB.isCollectedByDoctorAtBilling());

            bf.setBill(can);
            bf.setBillItem(bt);
            bf.setCreatedAt(new Date());
            bf.setCreater(getSessionController().getLoggedUser());

            if (bf.getId() == null) {
                getBillFeeFacade().create(bf);
            }
        }
    }

    public void setBills(List<Bill> bills) {
        this.bills = bills;
    }

    /**
     * Id of the bill this cancel page displayed when it was rendered. The page posts it back
     * with the Cancel action so a stale tab cannot cancel a bill opened in another tab.
     */
    public String getExpectedBillId() {
        Bill b = getBill();
        return b.getId() == null ? null : b.getId().toString();
    }

    public void setExpectedBillId(String expectedBillId) {
        this.postedBillId = expectedBillId;
    }

    /**
     * The kind of bill each inward cancel page cancels.
     */
    private enum CancelPageKind {
        SERVICE, PROFESSIONAL, PROVISIONAL, FINAL
    }

    /**
     * Returns the bill this cancel page showed, or null after an error message when the page is
     * stale: the posted id is not the session's bill (another tab opened a different bill), or
     * the session's bill is not the kind this page cancels. The cancel action must use the
     * returned bill and not read {@link #getBill()} again.
     */
    private Bill billMatchingPostedIdOrRefuse(CancelPageKind kind) {
        String posted = postedBillId;
        postedBillId = null;
        Bill b = getBill();
        if (posted == null || b == null || b.getId() == null
                || !posted.trim().equals(b.getId().toString())
                || !isBillOfCancelPageKind(b, kind)) {
            JsfUtil.addErrorMessage("This page is out of date. Open the bill again.");
            return null;
        }
        return b;
    }

    /**
     * Whether the bill is one the given cancel page is opened for. Final, provisional and
     * professional pages are opened only from lists filtered on their bill type. The service
     * page is opened from many lists (service, theatre, lab, refunds), so it accepts any bill
     * except the kinds that have their own cancel page.
     */
    private boolean isBillOfCancelPageKind(Bill b, CancelPageKind kind) {
        BillType bt = b.getBillType();
        boolean professional = bt == BillType.InwardProfessional || bt == BillType.InwardProfessionalEstimates;
        switch (kind) {
            case FINAL:
                return bt == BillType.InwardFinalBill;
            case PROVISIONAL:
                return bt == BillType.InwardProvisionalBill;
            case PROFESSIONAL:
                return professional;
            case SERVICE:
                return bt != BillType.InwardFinalBill
                        && bt != BillType.InwardProvisionalBill
                        && !professional;
            default:
                return false;
        }
    }

    public Bill getBill() {
        //recreateModel();
        if (bill == null) {
            bill = new BilledBill();
        }
        return bill;
    }

    public List<ProfessionalPaymentVoucherGroup> getIndividualVoucherGroups() {
        if (individualVoucherGroups == null || individualVoucherGroupsBill != getBill()) {
            individualVoucherGroups = professionalPaymentService
                    .groupPaymentBillItemsByPatientOrBht(getBill());
            individualVoucherGroupsBill = getBill();
        }
        return individualVoucherGroups;
    }

    public Long getAppointmentReceiptBillId() {
        return appointmentReceiptBillId;
    }

    public void setAppointmentReceiptBillId(Long appointmentReceiptBillId) {
        this.appointmentReceiptBillId = appointmentReceiptBillId;
        this.appointmentBillReceipt = null;
    }

    /**
     * DTO for {@code /inward/inward_view_appointment_bill_receipt} — null
     * until {@link #appointmentReceiptBillId} is set by the BillSearch
     * routing case. Lazily loaded and cached for the lifetime of this bean
     * (the composite receipt templates dereference it many times per
     * render); the cache is cleared by {@link #setAppointmentReceiptBillId}.
     */
    public InwardBillReceiptDTO getAppointmentBillReceipt() {
        if (appointmentReceiptBillId == null) {
            return null;
        }
        if (appointmentBillReceipt == null) {
            appointmentBillReceipt = billFacade.findInwardBillReceiptDTO(appointmentReceiptBillId);
        }
        return appointmentBillReceipt;
    }

    /**
     * DTO of the cancellation bill of {@link #bill}, for the 5x5 and A4
     * cancellation receipts on the inward deposit/payment cancel pages.
     * Cached per cancellation bill id, because the receipt templates read it
     * many times per render.
     */
    public InwardBillReceiptDTO getCancelledBillReceipt() {
        Bill cb = bill == null ? null : bill.getCancelledBill();
        if (cb == null || cb.getId() == null) {
            return null;
        }
        if (cancelledBillReceipt == null || !cb.getId().equals(cancelledBillReceipt.getBillId())) {
            cancelledBillReceipt = billFacade.findInwardBillReceiptDTO(cb.getId());
            if (cancelledBillReceipt != null) {
                // A cancellation bill points at its original through billedBill, not
                // referenceBill.
                if (cancelledBillReceipt.getReferenceBillDeptId() == null && cb.getBilledBill() != null) {
                    cancelledBillReceipt.setReferenceBillDeptId(cb.getBilledBill().getDeptId());
                }
            }
        }
        return cancelledBillReceipt;
    }

    public void markAsChecked() {
        Bill b = bill;
        if (b == null) {
            return;
        }

        if (b.getPatientEncounter() == null) {
            return;
        }

        if (b.getPatientEncounter().isPaymentFinalized()) {
            return;
        }

        // A running timed service has no final amount yet, so checking its
        // bill would verify a figure that is still growing - the same rule
        // BhtSummeryController.markTimedServiceAsChecked applies per service.
        if (b.getSurgeryBillType() == SurgeryBillType.TimedService) {
            long runningTimedServices = getBillBean().countRunningTimedServices(b);
            if (runningTimedServices > 0) {
                JsfUtil.addErrorMessage("Cannot check: " + runningTimedServices
                        + " timed service(s) on this bill are still running. Enter an End Time and press Update first.");
                return;
            }
        }

        b.setCheckeAt(new Date());
        b.setCheckedBy(getSessionController().getLoggedUser());

        getBillFacade().edit(b);

        JsfUtil.addSuccessMessage("Successfully Cheked");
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

        JsfUtil.addErrorMessage("Successfully Cheked");
    }

    public void updateBillComments() {
        if (bill == null || bill.getId() == null) {
            JsfUtil.addErrorMessage("No bill selected");
            return;
        }
        getBillFacade().edit(bill);
        JsfUtil.addSuccessMessage("Comment Updated");
    }

    public void selectBillItem(BillItem billItem) {
        makeNull();
        BillItem tmp = billItemFacede.find(billItem.getId());
        bill = tmp.getBill();
    }

    public void setBill(Bill bill) {
        recreateModel();
        finalBillPdfSnapshotCacheEntry = null;
        if (bill == null) {
            return;
        }
        this.bill = billFacade.find(bill.getId());
        paymentMethod = bill.getPaymentMethod();

    }

    public void setBillActionListener(String id) {
        setBill(bill);
    }

    public List<BillEntry> getBillEntrys() {
        return billEntrys;
    }

    public void setBillEntrys(List<BillEntry> billEntrys) {
        this.billEntrys = billEntrys;
    }

    public List<BillItem> getBillItems() {
        if (billItems == null) {
            HashMap hm = new HashMap();
            String sql = "SELECT b FROM BillItem b WHERE b.retired=false and b.bill=:b ";
            hm.put("b", getBill());
            billItems = getBillItemFacede().findByJpql(sql, hm);
            if (billItems == null) {
                billItems = new ArrayList<>();
            }
        }

        return billItems;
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
            if (billFees == null) {
                String sql = "SELECT b FROM BillFee b WHERE b.retired=false and b.bill.id=" + getBill().getId();
                billFees = getBillFeeFacade().findByJpql(sql);
                if (billFees == null) {
                    billFees = new ArrayList<>();
                }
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
    public InwardSearch() {
    }

    public BillNumberGenerator getBillNumberBean() {
        return billNumberBean;
    }

    public void setBillNumberBean(BillNumberGenerator billNumberBean) {
        this.billNumberBean = billNumberBean;
    }

    public FinalBillLockBean getFinalBillLockBean() {
        return finalBillLockBean;
    }

    public void setFinalBillLockBean(FinalBillLockBean finalBillLockBean) {
        this.finalBillLockBean = finalBillLockBean;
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

    public double calTot() {
        if (getBillFees() == null) {
            return 0.0;
        }
        double tot = 0.0;
        for (BillFee f : getBillFees()) {
            //////// // System.out.println("Tot" + f.getFeeValue());
            tot += f.getFeeValue();
        }

        return tot;
    }

    public void changeIsMade() {
        changed = true;
    }

    public void refreshBill() {
        changed = false;
    }

    public void updateTotal() {

        double grantTotal = 0.0;

        for (BillItem bi : bill.getBillItems()) {
            grantTotal += bi.getAdjustedValue();
        }

        bill.setGrantTotal(grantTotal);
        bill.setNetTotal(grantTotal - bill.getDiscount());
        changed = true;

    }

    public void updateProTotal(BillItem bi) {

        double totalDr = 0.0;

        for (BillFee bf : bi.getProFees()) {
            if (bf.getFeeAdjusted() != 0) {
                totalDr += bf.getFeeAdjusted();
            } else {
                totalDr += bf.getFeeValue();
            }
        }

        bi.setAdjustedValue(totalDr);

        updateTotal();
    }

    public void saveProvisionalBill(Bill b) {
        if (b.getDiscount() > 0
                && (b.getDiscountCommentText() == null || b.getDiscountCommentText().isEmpty())
                && configOptionApplicationController.getBooleanValueByKey("Inward Final Bill - Discount Comment Required", false)) {
            JsfUtil.addErrorMessage("Please enter a Discount Comment (reason or approver) before saving a bill with a discount.");
            return;
        }
        b.setEditor(sessionController.getLoggedUser());
        b.setEditedAt(new Date());
        billFacade.edit(b);
        for (BillItem bi : b.getBillItems()) {
            billItemFacede.edit(bi);
            if (bi.getProFees() != null && !bi.getProFees().isEmpty()) {
                for (BillFee bf : bi.getProFees()) {
                    billFeeFacade.edit(bf);
                }
            }
        }
        JsfUtil.addSuccessMessage("Provisional Bill Saved");
    }

    public WebUserController getWebUserController() {
        return webUserController;
    }

    public void setWebUserController(WebUserController webUserController) {
        this.webUserController = webUserController;
    }

    public CancelledBill getBillForCancel() {
        return billForCancel;
    }

    public void setBillForCancel(CancelledBill billForCancel) {
        this.billForCancel = billForCancel;
    }

    public boolean isPrintPreview() {
        return printPreview;
    }

    public void setPrintPreview(boolean printPreview) {
        this.printPreview = printPreview;
    }

    public List<BillItem> getTempbillItems() {
        if (tempbillItems == null) {
            tempbillItems = new ArrayList<BillItem>();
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
        bills = null;
        this.toDate = toDate;
    }

    public Date getFromDate() {
        if (fromDate == null) {
            fromDate = CommonFunctions.getStartOfDay(new Date());
        }
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        bills = null;
        this.fromDate = fromDate;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public BillBeanController getBillBean() {
        return billBean;
    }

    public void setBillBean(BillBeanController billBean) {
        this.billBean = billBean;
    }

    public PatientInvestigationFacade getPatientInvestigationFacade() {
        return patientInvestigationFacade;
    }

    public void setPatientInvestigationFacade(PatientInvestigationFacade patientInvestigationFacade) {
        this.patientInvestigationFacade = patientInvestigationFacade;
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

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public List<Bill> getBills() {
        return bills;
    }

    public PatientEncounterFacade getPatientEncounterFacade() {
        return patientEncounterFacade;
    }

    public void setPatientEncounterFacade(PatientEncounterFacade patientEncounterFacade) {
        this.patientEncounterFacade = patientEncounterFacade;
    }

    public InwardBeanController getInwardBean() {
        return inwardBean;
    }

    public void setInwardBean(InwardBeanController inwardBean) {
        this.inwardBean = inwardBean;
    }

    public EncounterComponentFacade getEncounterComponentFacade() {
        return encounterComponentFacade;
    }

    public void setEncounterComponentFacade(EncounterComponentFacade encounterComponentFacade) {
        this.encounterComponentFacade = encounterComponentFacade;
    }

    public ReportKeyWord getReportKeyWord() {
        if (reportKeyWord == null) {
            reportKeyWord = new ReportKeyWord();
        }
        return reportKeyWord;
    }

    public void setReportKeyWord(ReportKeyWord reportKeyWord) {
        this.reportKeyWord = reportKeyWord;
    }

    public Admission getAdmission() {
        return admission;
    }

    public void setAdmission(Admission admission) {
        this.admission = admission;
    }

    public boolean isWithProfessionalFee() {
        return withProfessionalFee;
    }

    public void setWithProfessionalFee(boolean withProfessionalFee) {
        this.withProfessionalFee = withProfessionalFee;
    }

    public boolean isShowOrginalBill() {
        return showOrginalBill;
    }

    public void setShowOrginalBill(boolean showOrginalBill) {
        this.showOrginalBill = showOrginalBill;
    }

    public boolean isShowZeroInwardChargeCategoryTypes() {
        return showZeroInwardChargeCategoryTypes;
    }

    public void setShowZeroInwardChargeCategoryTypes(boolean showZeroInwardChargeCategoryTypes) {
        this.showZeroInwardChargeCategoryTypes = showZeroInwardChargeCategoryTypes;
    }

    public boolean isChanged() {
        return changed;
    }

    public void setChanged(boolean changed) {
        this.changed = changed;
    }

    public Doctor getReferredBy() {
        return referredBy;
    }

    public void setReferredBy(Doctor referredBy) {
        this.referredBy = referredBy;
    }

    public Request getCurrentRequest() {
        return currentRequest;
    }

    public void setCurrentRequest(Request currentRequest) {
        this.currentRequest = currentRequest;
    }

    public List<PaymentMethod> getInwardDepositCancelationPaymentMethods() {
        if(inwardDepositCancelationPaymentMethods == null){
            inwardDepositCancelationPaymentMethods = new ArrayList<>();
        }
        return inwardDepositCancelationPaymentMethods;
    }

    public void setInwardDepositCancelationPaymentMethods(List<PaymentMethod> inwardDepositCancelationPaymentMethods) {
        this.inwardDepositCancelationPaymentMethods = inwardDepositCancelationPaymentMethods;
    }

    public PaymentMethodData getOriginalBillPaymentMethodData() {
        return originalBillPaymentMethodData;
    }

    public void setOriginalBillPaymentMethodData(PaymentMethodData originalBillPaymentMethodData) {
        this.originalBillPaymentMethodData = originalBillPaymentMethodData;
    }

    /**
     * Streams the selected (reprint) inward receipt as a raw .prn for dot-matrix
     * printing, marked as a duplicate. Heading derived from the bill type.
     */
    public void streamReprintReceiptAsRawText() {
        streamReprintRawText(true);
    }

    /**
     * Streams the selected (reprint) inward receipt as a raw .prn without the
     * duplicate marker, for reprinting the original when the first print
     * failed (e.g. printer breakdown).
     */
    public void streamReprintOriginalReceiptAsRawText() {
        streamReprintRawText(false);
    }

    private void streamReprintRawText(boolean duplicate) {
        if (getBill() == null || getBill().getId() == null) {
            JsfUtil.addErrorMessage("Select a bill to reprint first.");
            return;
        }
        inwardRawTextReceiptController.streamReceipt(getBill(), getBill().getBillTypeAtomic(),
                duplicate, getBill().getDepartment(),
                duplicate ? "inward-reprint-" : "inward-reprint-original-");
    }

}
