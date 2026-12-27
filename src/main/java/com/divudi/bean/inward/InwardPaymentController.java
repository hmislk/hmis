/*
 * Open Hospital Management Information System
 *
 * Dr M H B Ariyaratne
 * Acting Consultant (Health Informatics)
 * (94) 71 5812399
 * (94) 71 5812399
 */
package com.divudi.bean.inward;

import com.divudi.bean.cashTransaction.CashBookEntryController;
import com.divudi.bean.cashTransaction.FinancialTransactionController;
import com.divudi.bean.common.BillBeanController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.ControllerWithMultiplePayments;
import com.divudi.bean.common.PatientDepositController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.util.JsfUtil;
import com.divudi.service.inward.PatientDueWarning;
import com.divudi.bean.membership.PaymentSchemeController;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.CashTransactionBean;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientDeposit;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.inward.AdmissionType;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BilledBillFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.service.PatientDepositService;
import com.divudi.service.PaymentService;
import java.io.Serializable;
import java.text.DecimalFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;

/**
 *
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics) Acting
 * Consultant (Health Informatics)
 */
@Named
@SessionScoped
public class InwardPaymentController implements Serializable, ControllerWithMultiplePayments {

    private static final long serialVersionUID = 1L;

    // <editor-fold defaultstate="collapsed" desc="EJBs">
    @EJB
    private BillNumberGenerator billNumberBean;
    @EJB
    private BilledBillFacade billedBillFacade;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    private BillFeeFacade billFeeFacade;
    @EJB
    PaymentService paymentService;
    @EJB
    private com.divudi.service.inward.InwardPaymentService inwardPaymentService;
    @EJB
    private com.divudi.core.facade.PatientDepositFacade patientDepositFacade;
    @EJB
    CashTransactionBean cashTransactionBean;
    @EJB
    PatientDepositService patientDepositService;
    @EJB
    PatientFacade patientFacade;
    @EJB
    private com.divudi.service.BillService billService;
    @EJB
    private com.divudi.core.facade.PatientEncounterFacade patientEncounterFacade;
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Controllers">
    @Inject
    private InwardBeanController inwardBean;
    @Inject
    private InwardRawTextReceiptController inwardRawTextReceiptController;
    @Inject
    private AdmissionController admissionController;
    @Inject
    private BillBeanController billBean;
    @Inject
    private SessionController sessionController;
    @Inject
    PatientDepositController patientDepositController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    private PaymentSchemeController paymentSchemeController;
    @Inject
    private FinancialTransactionController financialTransactionController;
    // </editor-fold>
    
    // <editor-fold defaultstate="collapsed" desc="Variables">
    private BilledBill current;
    private boolean printPreview;
    private double due;
    String comment;

    /** True only for the "Inward Deposit" entry point - see {@link #navigateToInwardDepositPayment()}. */
    private boolean advanceDepositEntry;

    private PaymentMethod paymentMethod;
    private double remainAmount;
    private double total;
    private Patient patient;
    private PaymentMethodData paymentMethodData;
    /** Net total of the inward final bill; populated by bhtListener for display on the co-payment page. */
    private double finalBillTotal;
    /**
     * Double-submit guard for pay(): set true the instant pay() is entered.
     * Cleared on a pre-payment validation failure (no Payment was created,
     * safe to retry) or by makeNull() when navigating to pay a different
     * BHT - but deliberately NEVER cleared once createPayment() has
     * succeeded for the current bill, success path included. A DB-level
     * pessimistic lock can't close this race because this is a plain
     * @SessionScoped bean, not an EJB - each facade call inside pay() opens
     * and commits its own short transaction, so a lock held during one
     * facade call is already released before the next facade call runs.
     * `synchronized` on pay() closes the execution-order race but not this
     * one: a second request queued on the monitor is released the instant
     * pay() returns, so if this flag were reset to false on success, that
     * queued request would see a clear flag and create a second Payment
     * for the same bill. Mirrors billSettlingStarted in
     * RetailSaleNativeSqlController, adapted for the extra queued-request
     * case that a plain "reset on success" latch does not cover.
     */
    private boolean paymentInProgress;

    // </editor-fold>

    public PaymentMethod[] getPaymentMethods() {
        return PaymentMethod.values();
    }

    private String belowDueWarning;

    public void bhtListener() {
        if (current.getPatientEncounter() == null) {
            JsfUtil.addErrorMessage("Select BHT");
            return;
        }
        
        paymentListener();

    }
    
    public void paymentListener(){
        belowDueWarning = null;
        due = getFinalBillDue();
        finalBillTotal = getFinalBillNetTotal();
        patient = current.getPatientEncounter().getPatient();
        paymentMethod = null;
        paymentMethodData = new PaymentMethodData();
    }

    /** Navigate to the inward patient co-payment collection page, requiring an active shift. */
    public String navigateToInwardPatientCopayment() {
        makeNull();
        financialTransactionController.findNonClosedShiftStartFundBillIsAvailable();
        if (financialTransactionController.getNonClosedShiftStartFundBill() == null) {
            // Use Flash scope to preserve error message across redirect
            JsfUtil.addStartShiftFirstMessageForRedirect();
            return "/cashier/index?faces-redirect=true";
        }
        return "/credit/inward_patient_copay_payment?faces-redirect=true";
    }

    /**
     * Navigate to the inward deposit payment page, requiring an active shift.
     * If the logged user has no open shift start fund bill, show an error and
     * send them to the cashier index to start a shift first.
     */
    public String navigateToInwardDepositPayment() {
        makeNull();
        advanceDepositEntry = true;
        financialTransactionController.findNonClosedShiftStartFundBillIsAvailable();
        if (financialTransactionController.getNonClosedShiftStartFundBill() == null) {
            // Use Flash scope to preserve error message across redirect
            JsfUtil.addStartShiftFirstMessageForRedirect();
            return "/cashier/index?faces-redirect=true";
        }
        return "/inward/inward_bill_payment?faces-redirect=true";
    }

    /** CC amount committed against this admission (sum of CC commitment bills created at finalization). */
    public double getCcCommittedAmount() {
        if (current == null || current.getPatientEncounter() == null) {
            return 0.0;
        }
        PatientEncounter pe = current.getPatientEncounter();
        Bill finalBill = pe.getFinalBill();
        if (finalBill == null || finalBill.getId() == null) {
            return pe.getCreditUsedAmount();
        }
        // Same figure as CreditCompanyDueController.getCcCommitted: the net total of the final bill's
        // commitment bills. Admissions with no commitment bills use the encounter's credit used amount.
        double[] f = commitmentFigures(finalBill);
        return f != null ? f[0] : pe.getCreditUsedAmount();
    }

    /** CC amount already received from credit companies for this admission. */
    public double getCcPaidAmount() {
        if (current == null || current.getPatientEncounter() == null) {
            return 0.0;
        }
        Bill finalBill = current.getPatientEncounter().getFinalBill();
        if (finalBill == null || finalBill.getId() == null) {
            return 0.0;
        }
        // Same figure as CreditCompanyDueController.getCcPaid: receipts less cancels on the
        // current final bill's commitment bills, read fresh because this page is used while
        // payments are being taken. Admissions with no commitment bills use the final bill's sponsor total.
        double[] f = commitmentFigures(finalBill);
        return f != null ? f[1] : finalBill.getSettledAmountBySponsor();
    }

    /** {committed, paid} summed over the final bill's commitment bills, or null when it has none. */
    private double[] commitmentFigures(Bill finalBill) {
        String jpql = "SELECT SUM(c.netTotal), SUM(c.settledAmountBySponsor), COUNT(c) FROM Bill c"
                + " WHERE c.billTypeAtomic = :bta"
                + " AND c.referenceBill.id = :fbId"
                + " AND c.cancelled = false"
                + " AND c.retired = false";
        HashMap<String, Object> m = new HashMap<>();
        m.put("bta", BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);
        m.put("fbId", finalBill.getId());
        List<Object[]> rows = getBilledBillFacade().findAggregates(jpql, m);
        if (rows == null || rows.isEmpty() || rows.get(0)[2] == null || ((Number) rows.get(0)[2]).longValue() == 0) {
            return null;
        }
        Object[] r = rows.get(0);
        return new double[]{
            r[0] == null ? 0.0 : ((Number) r[0]).doubleValue(),
            r[1] == null ? 0.0 : ((Number) r[1]).doubleValue()};
    }

    public double getFinalBillTotal() {
        return finalBillTotal;
    }

    public void setFinalBillTotal(double finalBillTotal) {
        this.finalBillTotal = finalBillTotal;
    }

    /** Fetch only the net total of the final bill (no due calculation). */
    private double getFinalBillNetTotal() {
        String sql = "Select b From BilledBill b where"
                + " b.retired=false "
                + " and b.cancelled=false "
                + " and b.billType=:btp "
                + " and b.confirmedFinalBill=true "
                + " and b.patientEncounter=:pe "
                + " order by b.id desc";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardFinalBill);
        hm.put("pe", getCurrent().getPatientEncounter());
        Bill b = getBilledBillFacade().findFirstByJpql(sql, hm);
        return b != null ? b.getNetTotal() : 0.0;
    }

    public String navigateToInpationDashbord() {
        return admissionController.navigateToInpatientDashboard(
                getCurrent() == null ? null : getCurrent().getPatientEncounter());
    }

    public String navigateToPatientRefund() {
        paymentMethodData = new PaymentMethodData();
        return "inward_cancel_bill_refund?faces-redirect=true";
    }

    /** Latest confirmed final bill of the current admission, or null before the final bill is settled. */
    private Bill fetchConfirmedFinalBill() {
        String sql = "Select b From BilledBill b where"
                + " b.retired=false "
                + " and b.cancelled=false "
                + " and b.billType=:btp "
                + " and b.confirmedFinalBill=true "
                + " and b.patientEncounter=:pe "
                + " order by b.id desc";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardFinalBill);
        hm.put("pe", getCurrent().getPatientEncounter());
        return getBilledBillFacade().findFirstByJpql(sql, hm);
    }

    private double getFinalBillDue() {
        Bill b = fetchConfirmedFinalBill();
        if (b == null) {
            return 0;
        }
        return calculateFinalBillDue(b);
    }

    /**
     * Patient's outstanding due against the confirmed final bill, computed
     * fresh from the database on every call (never trusted from the value
     * cached when the page opened):
     *
     * due = (finalBill.netTotal - CC committed amount)
     *       - SUM(netTotal of InwardPaymentBill rows: payments, deposits,
     *             and their negative cancellation/refund rows)
     *       - SUM(netTotal of PostFinalBillInwardPayment rows)
     *
     * Post final bill payments are included so a payment taken on the Post
     * Final Payment page is not collected a second time here.
     */
    double calculateFinalBillDue(Bill finalBill) {
        // Patient portion = bill total minus the CC committed amount (not paid yet), where
        // committed is the net total of the final bill's commitment bills (the figure the page
        // shows), or the encounter's credit used amount when it has none.
        // This correctly shows patient due before the company has actually remitted.
        // The encounter is taken from the freshly fetched final bill rather than
        // the session copy, so a re-settled CC commitment is picked up.
        PatientEncounter pe = finalBill.getPatientEncounter() != null
                ? finalBill.getPatientEncounter() : getCurrent().getPatientEncounter();
        double[] commitment = finalBill.getId() == null ? null : commitmentFigures(finalBill);
        double committed = commitment != null ? commitment[0] : pe.getCreditUsedAmount();
        double patientPortion = Math.max(0.0, finalBill.getNetTotal() - committed);
        double paidByPatient = getInwardBean().getPaidValue(pe) + getPostFinalPaymentTotal(pe);
        return Math.max(0.0, patientPortion - paidByPatient);
    }

    /**
     * Same unfiltered sum as
     * {@link PostFinalBillInwardPaymentController}'s post final payment
     * total: cancellations and refunds are separate rows with a negated
     * netTotal, so no cancelled=false filter is applied.
     */
    double getPostFinalPaymentTotal(PatientEncounter pe) {
        String sql = "Select sum(b.netTotal) From Bill b where"
                + " b.retired=false "
                + " and b.billType=:btp "
                + " and b.patientEncounter=:pe";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.PostFinalBillInwardPayment);
        hm.put("pe", pe);
        return getBilledBillFacade().findDoubleByJpql(sql, hm);
    }

    /**
     * Sets {@link #due} to the patient's due read fresh from the database (credit
     * company share not counted): the live final-bill due once a final bill is
     * confirmed, else the due of the last Process net of payments since. Returns
     * false when there is no due basis (deposit entry, or never processed).
     */
    private boolean refreshDueFromDatabase() {
        Bill finalBill = fetchConfirmedFinalBill();
        if (finalBill != null) {
            due = calculateFinalBillDue(finalBill);
            return true;
        }
        if (advanceDepositEntry) {
            return false;
        }
        PatientEncounter pe = patientEncounterFacade.find(getCurrent().getPatientEncounter().getId());
        if (pe == null || pe.getLastProcessAt() == null) {
            return false;
        }
        double paidSinceProcessing = getPaymentsSince(pe, pe.getLastProcessAt());
        due = Math.max(0.0, pe.getAmountDueAtFinalProcessing() - paidSinceProcessing);
        return true;
    }

    private static final Logger LOGGER = Logger.getLogger(InwardPaymentController.class.getName());

    /**
     * A credit admission before its final bill is confirmed: the processed due still
     * holds the credit company share, so a below-due warning would show it as patient debt.
     */
    private boolean creditAdmissionBeforeFinalBill() {
        return getCurrent().getPatientEncounter().getCreditCompany() != null
                && fetchConfirmedFinalBill() == null;
    }

    private boolean belowDueWarningOn() {
        return !advanceDepositEntry
                && getCurrent().getPatientEncounter() != null
                && getCurrent().getPatientEncounter().getId() != null
                && configOptionApplicationController.getBooleanValueByKey(PatientDueWarning.CONFIG_KEY, false)
                && !creditAdmissionBeforeFinalBill();
    }

    /**
     * Ajax listener on the paying amount field (#26403). Sets the warning text
     * for the entered amount against the due read fresh from the database. It
     * never stops the payment. Off unless the config key is true.
     */
    public void paymentAmountListener() {
        belowDueWarning = null;
        if (belowDueWarningOn() && refreshDueFromDatabase()) {
            belowDueWarning = PatientDueWarning.message(getCurrent().getTotal(), due);
        }
    }

    /** After a saved payment: warn when the patient still owes. The saved payment is already in the due. */
    private void showBelowDueWarningAfterSave() {
        belowDueWarning = null;
        // The payment is already saved: a failure here must never block the post-save steps.
        try {
            if (belowDueWarningOn() && refreshDueFromDatabase()) {
                PatientDueWarning.show(getCurrent().getTotal(), due + getCurrent().getTotal());
            }
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "Below-due warning check failed after the payment was saved", e);
        }
    }

    public String getBelowDueWarning() {
        return belowDueWarning;
    }

    /**
     * Rejects a paying amount above the due. Once a confirmed final bill
     * exists, the due is the live final-bill due ({@link #calculateFinalBillDue}).
     * Before that, there is no single running bill to compute a live due
     * from (charges accrue across several BillTypes), so the cap falls back
     * to {@code patientEncounter.amountDueAtFinalProcessing} - the same
     * "Due Amount" box this page already shows before finalization (not the
     * separate {@link #due} field, which this page only renders once
     * finalized) - net of any payment taken since that snapshot (re-queried
     * live, so a payment just recorded in another tab/session is picked up
     * and can't be collected twice against the same stale total). That
     * snapshot is only set by the final-bill-edit page's "Process" action,
     * so a never-processed encounter has no due baseline yet and is not
     * capped.
     *
     * This pre-final-bill cap is skipped entirely for the "Inward Deposit"
     * entry point ({@link #advanceDepositEntry}): that flow shares this same
     * page/pay() path but is deliberately uncapped - advance money taken
     * there is a Deposit, with any excess refunded at finalization.
     */
    private boolean payingAmountExceedsDue() {
        if (!refreshDueFromDatabase()) {
            return false;
        }
        double payingAmount = getCurrent().getTotal();
        if (payingAmount > due + 0.01) {
            DecimalFormat df = new DecimalFormat("#,##0.00");
            JsfUtil.addErrorMessage("Paying amount (" + df.format(payingAmount) + ") cannot exceed the due amount (" + df.format(due) + ").");
            return true;
        }
        return false;
    }

    /**
     * Sum of InwardPaymentBill netTotal (payments, deposits, and their
     * negative cancellation/refund rows) recorded strictly after {@code since}
     * - the part of the pre-final-bill due basis that
     * {@code amountDueAtFinalProcessing} cannot already reflect, since it was
     * only computed as of the last "Process" click.
     */
    private double getPaymentsSince(PatientEncounter pe, Date since) {
        String sql = "Select sum(b.netTotal) From Bill b where"
                + " b.retired=false "
                + " and b.billType=:btp "
                + " and b.patientEncounter=:pe "
                + " and b.createdAt > :since";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardPaymentBill);
        hm.put("pe", pe);
        hm.put("since", since);
        return getBilledBillFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    private boolean errorCheck() {
        if (getCurrent().getPatientEncounter() == null) {
            JsfUtil.addErrorMessage("Select BHT");
            return true;
        }

        if (paymentMethod == null) {
            JsfUtil.addErrorMessage("Please Select a Payment Method");
            return true;
        }

        if (checkErrorsInPaymentMethod(paymentMethod, paymentMethodData)) {
            return true;
        }

        // checkErrorsInPaymentMethod has set current.total to the amount of
        // the selected method (or the sum of all components for Multiple).
        if (payingAmountExceedsDue()) {
            return true;
        }

        return false;

    }
    
    private boolean checkErrorsInPaymentMethod(PaymentMethod method, PaymentMethodData methodData) {
        if (method == null) {
            JsfUtil.addErrorMessage("Please Select a Payment Method");
            return true;
        }
        double amountToCheck = 0.0;

        if (method == PaymentMethod.Cash) {
            amountToCheck = getCurrent().getTotal();
            if (amountToCheck <= 0.0) {
                JsfUtil.addErrorMessage("Please enter a payment amount");
                return true;
            }
        } else {
            if (methodData == null) {
                JsfUtil.addErrorMessage("Error in Payment Data.");
                return true;
            }

            switch (method) {
                case Card:
                    if (methodData.getCreditCard() == null) {
                        JsfUtil.addErrorMessage("Error in card payment Details");
                        return true;
                    } else {
                        if (methodData.getCreditCard().getTotalValue() <= 0.0) {
                            JsfUtil.addErrorMessage("Please enter the card payment amount");
                            return true;
                        }
                        if (methodData.getCreditCard().getInstitution() == null || methodData.getCreditCard().getNo() == null) {
                            JsfUtil.addErrorMessage("Please Fill Credit Card Number and Bank.");
                            return true;
                        }
                        amountToCheck = methodData.getCreditCard().getTotalValue();
                    }
                    break;

                case Cheque:
                    if (methodData.getCheque() == null) {
                        JsfUtil.addErrorMessage("Error in Cheque payment Details");
                        return true;
                    } else {
                        if (methodData.getCheque().getTotalValue() <= 0.0) {
                            JsfUtil.addErrorMessage("Please enter the cheque payment amount");
                            return true;
                        }
                        if (methodData.getCheque().getInstitution() == null || methodData.getCheque().getNo() == null || methodData.getCheque().getDate() == null) {
                            JsfUtil.addErrorMessage("Please select Cheque Number, Bank and Cheque Date.");
                            return true;
                        }
                        amountToCheck = methodData.getCheque().getTotalValue();
                    }
                    break;

                case Slip:
                    if (methodData.getSlip() == null) {
                        JsfUtil.addErrorMessage("Error in Slip payment Details");
                        return true;
                    } else {
                        if (methodData.getSlip().getTotalValue() <= 0.0) {
                            JsfUtil.addErrorMessage("Please enter the slip payment details");
                            return true;
                        }
                        if (methodData.getSlip().getInstitution() == null || methodData.getSlip().getDate() == null) {
                            JsfUtil.addErrorMessage("Please Fill Bank and Slip Date.");
                            return true;
                        }
                        amountToCheck = methodData.getSlip().getTotalValue();
                    }
                    break;

                case ewallet:
                    if (methodData.getEwallet() == null) {
                        JsfUtil.addErrorMessage("Error in eWallet payment Details");
                        return true;
                    } else {
                        if (methodData.getEwallet().getTotalValue() <= 0.0) {
                            JsfUtil.addErrorMessage("Please enter the eWallet payment Amount");
                            return true;
                        }
                        if (methodData.getEwallet().getInstitution() == null || ((methodData.getEwallet().getReferenceNo() == null || methodData.getEwallet().getReferenceNo().trim().isEmpty()) && (methodData.getEwallet().getNo() == null || methodData.getEwallet().getNo().trim().isEmpty()))) {
                            JsfUtil.addErrorMessage("Please Fill eWallet Reference Number and Bank.");
                            return true;
                        }
                        amountToCheck = methodData.getEwallet().getTotalValue();
                    }
                    break;

                case PatientDeposit:
                    if (methodData.getPatient_deposit() == null) {
                        JsfUtil.addErrorMessage("Error in Patient Deposit Details");
                        return true;
                    } else {
                        double creditLimitAbsolute = Math.abs(patient.getCreditLimit());
                        PatientDeposit pd = methodData.getPatient_deposit().getPatientDepost();

                        double availableForPurchase = pd.getBalance() + creditLimitAbsolute;
                        double payhingThisTimeValue;

                        if (methodData.getPatient_deposit().getTotalValue() <= 0.0) {
                            JsfUtil.addErrorMessage("Please enter the Patient Deposit payment Amount");
                            return true;
                        } else {
                            payhingThisTimeValue = methodData.getPatient_deposit().getTotalValue();
                            if (payhingThisTimeValue > availableForPurchase) {
                                JsfUtil.addErrorMessage("No Sufficient Patient Deposit");
                                return true;
                            }
                            amountToCheck = methodData.getPatient_deposit().getTotalValue();
                        }
                    }
                    break;

                case OnlineSettlement:
                    if (methodData.getOnlineSettlement() == null) {
                        JsfUtil.addErrorMessage("Error in Online Settlement Details");
                        return true;
                    } else {
                        if (methodData.getOnlineSettlement().getTotalValue() <= 0.0) {
                            JsfUtil.addErrorMessage("Please enter the Online Settlement payment Amount");
                            return true;
                        }
                        if (methodData.getOnlineSettlement().getInstitution() == null || methodData.getOnlineSettlement().getReferenceNo() == null || methodData.getOnlineSettlement().getReferenceNo().trim().isEmpty() || methodData.getOnlineSettlement().getDate() == null) {
                            JsfUtil.addErrorMessage("Please Fill Online Settlement Reference Number, Date and Bank.");
                            return true;
                        }
                        amountToCheck = methodData.getOnlineSettlement().getTotalValue();
                    }
                    break;

                case MultiplePaymentMethods:
                    if (methodData.getPaymentMethodMultiple() == null || methodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails() == null || methodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().isEmpty()) {
                        JsfUtil.addErrorMessage("Please configure payment amounts");
                        return true;
                    }

                    List<ComponentDetail> paymentDetailsList = methodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails();

                    if (paymentDetailsList.isEmpty()) {
                        JsfUtil.addErrorMessage("Please select the first payment method.");
                        return true;
                    }

                    if (paymentDetailsList.size() == 1) {
                        JsfUtil.addErrorMessage("You can't use only one payment method.");
                        return true;
                    }

                    // Calculate total from all components
                    double multipleTotal = 0.0;
                    int componentCount = 0;
                    for (ComponentDetail cd : paymentDetailsList) {
                        componentCount++;
                        if (cd != null && cd.getPaymentMethodData() != null) {
                            // Check based on payment method type in the component
                            Double checkAmount = 0.0;
                            switch (cd.getPaymentMethod()) {
                                case Cash:
                                    if (cd.getPaymentMethodData().getCash() == null) {
                                        JsfUtil.addErrorMessage("Please enter the amount to be paid from Cash.");
                                        return true;
                                    } else {
                                        checkAmount = cd.getPaymentMethodData().getCash().getTotalValue();

                                        if (checkAmount <= 0.0) {
                                            JsfUtil.addErrorMessage("Please enter a cash amount");
                                            return true;
                                        }
                                        multipleTotal += checkAmount;
                                    }
                                    break;

                                case Card:
                                    if (cd.getPaymentMethodData().getCreditCard() == null) {
                                        JsfUtil.addErrorMessage("Error in card payment Details");
                                        return true;
                                    } else {
                                        checkAmount = cd.getPaymentMethodData().getCreditCard().getTotalValue();

                                        if (checkAmount <= 0.0) {
                                            JsfUtil.addErrorMessage("Please enter the amount to be paid from Card.");
                                            return true;
                                        }
                                        if (cd.getPaymentMethodData().getCreditCard().getTotalValue() <= 0.0) {
                                            JsfUtil.addErrorMessage("Please enter card payment amount");
                                            return true;
                                        }
                                        if (cd.getPaymentMethodData().getCreditCard().getInstitution() == null || cd.getPaymentMethodData().getCreditCard().getNo() == null) {
                                            JsfUtil.addErrorMessage("Please Fill Credit Card Number and Bank.");
                                            return true;
                                        }
                                        multipleTotal += checkAmount;
                                    }
                                    break;

                                case Cheque:
                                    if (cd.getPaymentMethodData().getCheque() == null) {
                                        JsfUtil.addErrorMessage("Error in Cheque payment Details");
                                        return true;
                                    } else {
                                        checkAmount = cd.getPaymentMethodData().getCheque().getTotalValue();

                                        if (checkAmount <= 0.0) {
                                            JsfUtil.addErrorMessage("Please enter the amount to be paid from Cheque.");
                                            return true;
                                        }
                                        if (cd.getPaymentMethodData().getCheque().getInstitution() == null || cd.getPaymentMethodData().getCheque().getNo() == null || cd.getPaymentMethodData().getCheque().getDate() == null) {
                                            JsfUtil.addErrorMessage("Please select Cheque Number, Bank and Cheque Date.");
                                            return true;
                                        }

                                        multipleTotal += checkAmount;
                                    }
                                    break;

                                case Slip:
                                    if (cd.getPaymentMethodData().getSlip() == null) {
                                        JsfUtil.addErrorMessage("Error in Slip payment Details");
                                        return true;
                                    } else {
                                        checkAmount = cd.getPaymentMethodData().getSlip().getTotalValue();

                                        if (checkAmount <= 0.0) {
                                            JsfUtil.addErrorMessage("Please enter the amount to be paid from Back Slip.");
                                            return true;
                                        }
                                        if (cd.getPaymentMethodData().getSlip().getInstitution() == null || cd.getPaymentMethodData().getSlip().getDate() == null) {
                                            JsfUtil.addErrorMessage("Please Fill Bank and Slip Date.");
                                            return true;
                                        }
                                        multipleTotal += checkAmount;
                                    }
                                    break;
                                case OnlineSettlement:
                                    if (cd.getPaymentMethodData().getOnlineSettlement() == null) {
                                        JsfUtil.addErrorMessage("Error in Online Settlement Details");
                                        return true;
                                    } else {
                                        checkAmount = cd.getPaymentMethodData().getOnlineSettlement().getTotalValue();

                                        if (checkAmount <= 0.0) {
                                            JsfUtil.addErrorMessage("Please enter the amount to be paid from Online Settlement.");
                                            return true;
                                        }
                                        if (cd.getPaymentMethodData().getOnlineSettlement().getInstitution() == null || cd.getPaymentMethodData().getOnlineSettlement().getReferenceNo() == null || cd.getPaymentMethodData().getOnlineSettlement().getReferenceNo().trim().isEmpty() || cd.getPaymentMethodData().getOnlineSettlement().getDate() == null) {
                                            JsfUtil.addErrorMessage("Please Fill Online Settlement Reference Number, Date and Bank.");
                                            return true;
                                        }
                                        multipleTotal += checkAmount;
                                    }
                                    break;
                                case Staff_Welfare:
                                    if (cd.getPaymentMethodData().getStaffWelfare() == null) {
                                        JsfUtil.addErrorMessage("Error in Staff Welfare Details");
                                        return true;
                                    } else {
                                        checkAmount = cd.getPaymentMethodData().getStaffWelfare().getTotalValue();

                                        if (checkAmount <= 0.0) {
                                            JsfUtil.addErrorMessage("Please enter the amount to be paid from Staff Welfare.");
                                            return true;
                                        }
                                        if (cd.getPaymentMethodData().getStaffWelfare().getToStaff() == null) {
                                            JsfUtil.addErrorMessage("Please Fill Welfare Staff Name");
                                            return true;
                                        }
                                        multipleTotal += checkAmount;
                                    }
                                    break;

                                case ewallet:
                                    if (cd.getPaymentMethodData().getEwallet() == null) {
                                        JsfUtil.addErrorMessage("Error in eWallet payment Details");
                                        return true;
                                    } else {
                                        checkAmount = cd.getPaymentMethodData().getEwallet().getTotalValue();

                                        if (checkAmount <= 0.0) {
                                            JsfUtil.addErrorMessage("Please enter the amount to be paid from eWallet.");
                                            return true;
                                        }
                                        if (cd.getPaymentMethodData().getEwallet().getInstitution() == null || ((cd.getPaymentMethodData().getEwallet().getReferenceNo() == null || cd.getPaymentMethodData().getEwallet().getReferenceNo().trim().isEmpty()) && (cd.getPaymentMethodData().getEwallet().getNo() == null || cd.getPaymentMethodData().getEwallet().getNo().trim().isEmpty()))) {
                                            JsfUtil.addErrorMessage("Please Fill eWallet Reference Number and Bank.");
                                            return true;
                                        }
                                        multipleTotal += checkAmount;
                                    }
                                    break;
                                case PatientDeposit:
                                    if (cd.getPaymentMethodData().getPatient_deposit() == null) {
                                        JsfUtil.addErrorMessage("Error in Patient Deposit Details");
                                        return true;
                                    } else {
                                        double currentPatientCreditLimitAbsolute = Math.abs(patient.getCreditLimit());
                                        PatientDeposit currentPatientDeposit = cd.getPaymentMethodData().getPatient_deposit().getPatientDepost();

                                        double maximumAmount = currentPatientDeposit.getBalance() + currentPatientCreditLimitAbsolute;
                                        double payhingThisTimeAmount = cd.getPaymentMethodData().getPatient_deposit().getTotalValue();

                                        if (payhingThisTimeAmount <= 0.0) {
                                            JsfUtil.addErrorMessage("Please enter the amount to be paid from Patient Deposit.");
                                            return true;
                                        }
                                        if (payhingThisTimeAmount > maximumAmount) {
                                            JsfUtil.addErrorMessage("No Sufficient Patient Deposit");
                                            return true;
                                        }
                                        multipleTotal += payhingThisTimeAmount;
                                    }
                                    break;
                                default:
                                    System.out.println("[DEBUG] Processing default/unknown payment method: " + method);
                            }
                        }
                    }

                    if (multipleTotal <= 0.0) {
                        JsfUtil.addErrorMessage("Please enter valid payment amounts");
                        return true;
                    }
                    amountToCheck = multipleTotal;
                    break;
                default:
                    System.out.println("[DEBUG] Processing default/unknown payment method: " + method);
            }
        }

        getCurrent().setTotal(amountToCheck);
        getCurrent().setNetTotal(amountToCheck);

        return false;
    }

    public CashTransactionBean getCashTransactionBean() {
        return cashTransactionBean;
    }

    public void setCashTransactionBean(CashTransactionBean cashTransactionBean) {
        this.cashTransactionBean = cashTransactionBean;
    }

    public String fillDataForInpatientsDepositBill(String template, Bill bill) {
        if (isInvalidInwardDepositBill(template, bill)) {
            return "";
        }

        PatientEncounter pe = bill.getPatientEncounter();
        Patient patient = pe.getPatient();
        Person person = patient.getPerson();

        DecimalFormat decimalFormat = new DecimalFormat("#,##0.00");

        String finalBillInsId = "";
        String finalBillDeptId = "";

        if (pe.getFinalBill() != null) {
            finalBillInsId = pe.getFinalBill().getInsId();
            finalBillDeptId = pe.getFinalBill().getDeptId();
        }

        boolean showInwardDepositComment = configOptionApplicationController.getBooleanValueByKey("Show Comment on Inward Deposit Bill", false);

        String output;
        output = template
                .replace("{dept_id}", bill.getDeptId() != null ? String.valueOf(bill.getDeptId()) : "")
                .replace("{ins_id}", bill.getInsId() != null ? String.valueOf(bill.getInsId()) : "")
                .replace("{gross_total}", CommonFunctions.convertDoubleToString(bill.getTotal()))
                .replace("{discount}", CommonFunctions.convertDoubleToString(bill.getDiscount()))
                .replace("{net_total}", decimalFormat.format(bill.getNetTotal()))
                .replace("{net_total_in_words}", CommonFunctions.convertToWord(bill.getTotal()))
                .replace("{cancelled}", bill.isRefunded() ? "Yes" : "No")
                .replace("{returned}", bill.isCancelled() ? "Yes" : "No")
                .replace("{cashier_username}", bill.getCreater() != null && bill.getCreater().getName() != null ? bill.getCreater().getName() : "")
                .replace("{patient_nic}", person.getNic() != null ? person.getNic() : "")
                .replace("{patient_phn_number}", patient.getPhn() != null ? patient.getPhn() : "")
                .replace("{admission_number}", pe.getBhtNo() != null ? pe.getBhtNo() : "")
                .replace("{fian_bill_number}", finalBillDeptId != null ? finalBillDeptId : "")
                .replace("{fian_bill_number_dept_id}", finalBillDeptId != null ? finalBillDeptId : "")
                .replace("{fian_bill_number_ins_id}", finalBillInsId != null ? finalBillInsId : "")
                .replace("{admission_date}", pe.getDateOfAdmission() != null ? formatDate(pe.getDateOfAdmission(), sessionController) : "")
                .replace("{date_of_admission}", pe.getDateOfAdmission() != null ? formatDate(pe.getDateOfAdmission(), sessionController) : "")
                .replace("{bht}", pe.getBhtNo() != null ? pe.getBhtNo() : "")
                .replace("{date_of_discharge}", pe.getDateOfDischarge() != null ? formatDate(pe.getDateOfDischarge(), sessionController) : "")
                .replace("{admission_type}", getAdmissionType(pe) != null ? getAdmissionType(pe) : "")
                .replace("{patient_name}", person.getNameWithTitle() != null ? person.getNameWithTitle() : "")
                .replace("{patient_age}", patient.getAgeOnBilledDate(pe.getDateOfAdmission()) != null ? patient.getAgeOnBilledDate(pe.getDateOfAdmission()) : "")
                .replace("{patient_sex}", person.getSex() != null ? person.getSex().name() : "")
                .replace("{patient_address}", person.getAddress() != null ? person.getAddress() : "")
                .replace("{patient_phone}", person.getPhone() != null ? person.getPhone() : "")
                .replace("{from_institution}", getInstitutionName(pe) != null ? getInstitutionName(pe) : "")
                .replace("{to_institution}", getInstitutionName(pe) != null ? getInstitutionName(pe) : "")
                .replace("{from_department}", getDepartmentName(pe) != null ? getDepartmentName(pe) : "")
                .replace("{to_department}", getDepartmentName(pe) != null ? getDepartmentName(pe) : "")
                .replace("{payment_method}", pe.getPaymentMethod() != null && pe.getPaymentMethod().getLabel() != null ? pe.getPaymentMethod().getLabel() : "")
                .replace("{bill_date}", bill.getBillDate() != null ? formatDate(bill.getBillDate(), sessionController) : "")
                .replace("{bill_time}", bill.getBillTime() != null ? formatTime(bill.getBillTime(), sessionController) : "")
                .replace("{time_of_admission}", pe.getDateOfAdmission() != null ? formatDate(pe.getDateOfAdmission(), sessionController) : "")
                .replace("{time_of_discharge}", pe.getDateOfDischarge() != null ? formatTime(pe.getDateOfDischarge(), sessionController) : "")
                .replace("{comment}", showInwardDepositComment && bill.getComments() != null ? bill.getComments() : "")
                .replace("{bill_comment}", showInwardDepositComment && bill.getComments() != null ? bill.getComments() : "");

        return output;
    }

    private String formatDate(Date date, SessionController sessionController) {
        return date != null ? CommonFunctions.dateToString(date, sessionController.getApplicationPreference().getLongDateFormat()) : "";
    }

    private String formatTime(Date time, SessionController sessionController) {
        return time != null ? CommonFunctions.dateToString(time, sessionController.getApplicationPreference().getLongTimeFormat()) : "";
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

    private boolean isInvalidInwardDepositBill(String template, Bill bill) {
        return template == null || template.trim().isEmpty()
                || bill == null || bill.getPatientEncounter() == null
                || bill.getPatientEncounter().getPatient() == null
                || bill.getPatientEncounter().getPatient().getPerson() == null;
    }

    /**
     * Heading for an inpatient payment / deposit receipt. The same print
     * components render payments, deposits and their cancellations and
     * refunds, so the heading is derived from the bill's type rather than
     * hardcoded in the component (issue #23985).
     *
     * @param bill the bill being printed
     * @param fallback heading used when the bill has no, or an unmapped,
     * bill type atomic (e.g. legacy bills)
     */
    public String receiptHeading(Bill bill, String fallback) {
        return receiptHeadingFor(bill == null ? null : bill.getBillTypeAtomic(), fallback);
    }

    static String receiptHeadingFor(BillTypeAtomic billTypeAtomic, String fallback) {
        if (billTypeAtomic == null) {
            return fallback;
        }
        switch (billTypeAtomic) {
            case INWARD_DEPOSIT:
                return "Inward Deposit Receipt";
            case INWARD_DEPOSIT_CANCELLATION:
                return "Inward Deposit Cancellation Receipt";
            case INWARD_DEPOSIT_REFUND:
                return "Inward Deposit Refund Receipt";
            case INWARD_DEPOSIT_REFUND_CANCELLATION:
                return "Inward Deposit Refund Cancellation Receipt";
            case INWARD_PAYMENT:
                return "Inward Payment Receipt";
            case INWARD_PAYMENT_CANCELLATION:
                return "Inward Payment Cancellation Receipt";
            case INWARD_PAYMENT_REFUND:
                return "Inward Payment Refund Receipt";
            case INWARD_PAYMENT_REFUND_CANCELLATION:
                return "Inward Payment Refund Cancellation Receipt";
            case POST_FINAL_BILL_INWARD_PAYMENT:
                return "Post Final Bill Payment Receipt";
            case POST_FINAL_BILL_INWARD_PAYMENT_CANCELLATION:
                return "Post Final Bill Payment Cancellation Receipt";
            case POST_FINAL_BILL_INWARD_PAYMENT_REFUND:
                return "Post Final Bill Payment Refund Receipt";
            default:
                return fallback;
        }
    }

    /**
     * Pay, then show the receipt on its own page. The redirect (POST-redirect-GET)
     * means a refresh or Back cannot submit the payment again. When nothing was
     * saved (validation or save error) it stays on this page so the user can fix
     * the problem.
     */
    public String payAndShowReceipt() {
        pay();
        if (printPreview && getCurrent() != null && getCurrent().getId() != null) {
            javax.faces.context.FacesContext.getCurrentInstance().getExternalContext().getFlash().setKeepMessages(true);
            return "/inward/inward_bill_payment_print?faces-redirect=true";
        }
        return null;
    }

    /** Leaves the receipt page and opens a fresh payment page. */
    public String startNewPayment() {
        makeNull();
        return "/inward/inward_bill_payment?faces-redirect=true";
    }

    public synchronized void pay() {
        // Double-submit guard (double-click, or a retried request before the
        // page re-renders): each facade call below runs in its own short
        // EJB transaction since this is a plain @SessionScoped bean, not an
        // EJB, so a DB-level pessimistic lock can't span the method and
        // gives no protection - a second thread can slip through between
        // two of those facade calls. `synchronized` alone is not enough
        // either: a second request queued on the monitor is released the
        // instant this method returns, and if paymentInProgress was already
        // reset to false by then, the queued request sees a clear flag and
        // calls createPayment() again for the same `current` bill. So
        // paymentInProgress is intentionally NOT reset back to false on the
        // success path below - once a payment is made for `current`, pay()
        // stays latched for the rest of that bill's lifetime. The flag only
        // clears via makeNull(), which is always called first when
        // navigating to pay a *different* BHT (navigateToInwardDepositPayment/
        // navigateToInwardPatientCopayment), so this never blocks a
        // legitimate new payment - only a retry against the same `current`.
        if (paymentInProgress) {
            return;
        }
        paymentInProgress = true;

        if (errorCheck()) {
            paymentInProgress = false;
            return;
        }

        if (configOptionApplicationController.getBooleanValueByKey("Inward Deposit Payment Bill Payment Type Required", false)
                && configOptionApplicationController.getBooleanValueByKey("Get Payment Type Instead of Comment", false)) {

            if (comment == null || comment.trim().isEmpty()) { // Trim to handle whitespace-only cases
                JsfUtil.addErrorMessage("Please Select a Payment Type");
                paymentInProgress = false;
                return;
            }
        }

        // The bill, its bill item, the Payment rows and the drawer update are
        // saved in ONE transaction in the service (#25610): if any step fails,
        // nothing is saved. The latch stays set once the transaction commits
        // (see the class-level latch comment above), so neither a queued
        // duplicate request nor a retry can create a second Payment.
        prepareBill();
        try {
            inwardPaymentService.savePaymentBillWithPayments(
                    current,
                    paymentMethodData,
                    sessionController.getInstitution(),
                    sessionController.getDepartment(),
                    sessionController.getLoggedUser());
        } catch (RuntimeException e) {
            // Rolled back: nothing was saved. Clear the id the failed attempt
            // gave the bill so the user can submit again.
            current.setId(null);
            // PatientDepositService lowered the balance on the deposit objects
            // held in paymentMethodData; the rollback restored only the rows.
            // Reload them so a retry does not debit the failed amount again.
            reloadPatientDepositsAfterRollback();
            paymentInProgress = false;
            Throwable cause = e instanceof javax.ejb.EJBException && e.getCause() != null ? e.getCause() : e;
            String detail = cause.getMessage() != null ? " " + cause.getMessage() : "";
            JsfUtil.addErrorMessage("Payment was not saved. Nothing has been recorded." + detail);
            return;
        }

        // The admission on this page was loaded when the page opened. A final
        // bill settled or cancelled since then (another tab or user) is not in
        // that copy, and saving it would undo the cancel (#25413). Work on the
        // admission as it is in the database now, under the same per-admission
        // lock that final bill settle and cancel hold.
        BillBeanController.FinalBillLinkResult link = getBillBean().linkToFreshFinalBillAndRefresh(getCurrent().getPatientEncounter(), getCurrent());
        getCurrent().setPatientEncounter(link.getEncounter());
        boolean linked = link.isLinked();
        JsfUtil.addSuccessMessage("Payment Bill Saved");
        showBelowDueWarningAfterSave();
        if (!linked) {
            JsfUtil.addErrorMessage("The final bill of this admission is cancelled, so this payment was not added to it. Please check the admission's final bill.");
        }
        paymentMethod = null;
        printPreview = true;
    }

    public Bill pay(PaymentMethod paymentMethod, PatientEncounter patientEncounter, double value) {
        makeNull();
        getCurrent().setPaymentMethod(paymentMethod);
        getCurrent().setPatientEncounter(patientEncounter);
        getCurrent().setTotal(value);

        if (errorCheck()) {
            return null;
        }

        saveBill();
        saveBillItem();
        JsfUtil.addSuccessMessage("Payment Bill Saved");

        Bill curr = getCurrent();

        makeNull();

        return curr;
    }
    
    public void updatePaymentData() {
        belowDueWarning = null;
        if (current == null) {
            JsfUtil.addErrorMessage("No current bill available");
            return;
        }
       
        PaymentMethod pm = getPaymentMethod();
        
        if (pm != null) {
            if (pm == PaymentMethod.PatientDeposit) {

                if (patient == null) {
                    JsfUtil.addErrorMessage("No Patient is selected. Can't proceed with Patient Deposits");
                    return;
                }
                if (patient.getId() == null) {
                    JsfUtil.addErrorMessage("No Patient is selected. Can't proceed with Patient Deposits");
                    return ;
                    
                } else {
                    patient = patientFacade.find(patient.getId());

                    if (patient == null) {
                        JsfUtil.addErrorMessage("Patient not found in system");
                        return;
                    }

                    if (paymentMethodData == null) {
                        paymentMethodData = new PaymentMethodData();
                    }

                    paymentMethodData.getPatient_deposit().setPatient(patient);
                    if (!patient.getHasAnAccount()) {
                        JsfUtil.addErrorMessage("Patient has not account. Can't proceed with Patient Deposits");
                        return;
                    }
                    PatientDeposit pd = patientDepositService.getDepositOfThePatient(patient, sessionController.getDepartment());
                    paymentMethodData.getPatient_deposit().setPatientDepost(pd);
                    paymentMethodData.getPatient_deposit().setTotalValue(0.0);
                }
            }
        }
    }

    
    public void changePaymentMethodChange() {
        if (getPaymentMethod() == PaymentMethod.MultiplePaymentMethods) {
            getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().clear();

            getPaymentMethodData().getPatient_deposit().setPatient(getCurrent().getPatientEncounter().getPatient());

            PatientDeposit pd = patientDepositController.checkDepositOfThePatient(getCurrent().getPatientEncounter().getPatient(), sessionController.getDepartment());

            if (pd != null && pd.getId() != null) {
                boolean hasPatientDeposit = false;
                for (ComponentDetail cd : getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                    if (cd.getPaymentMethod() == PaymentMethod.PatientDeposit) {
                        hasPatientDeposit = true;
                        cd.getPaymentMethodData().getPatient_deposit().setPatient(getCurrent().getPatientEncounter().getPatient());
                        cd.getPaymentMethodData().getPatient_deposit().setPatientDepost(pd);

                    }
                }
            }
        } else {
            listnerForPaymentMethodChange();
        }
    }

    public void listnerForPaymentMethodChange() {

        if (getPaymentMethod() == PaymentMethod.PatientDeposit) {
            getPaymentMethodData().getPatient_deposit().setPatient(getCurrent().getPatientEncounter().getPatient());
            getPaymentMethodData().getPatient_deposit().setTotalValue(getCurrent().getTotal());
            PatientDeposit pd = patientDepositController.checkDepositOfThePatient(getCurrent().getPatientEncounter().getPatient(), sessionController.getDepartment());
            if (pd != null && pd.getId() != null) {
                getPaymentMethodData().getPatient_deposit().getPatient().setHasAnAccount(true);
                getPaymentMethodData().getPatient_deposit().setPatientDepost(pd);
            }
        } else if (getPaymentMethod() == PaymentMethod.Card) {
            getPaymentMethodData().getCreditCard().setTotalValue(getCurrent().getTotal());
        } else if (getPaymentMethod() == PaymentMethod.MultiplePaymentMethods) {

            getPaymentMethodData().getPatient_deposit().setPatient(getCurrent().getPatientEncounter().getPatient());

            PatientDeposit pd = patientDepositController.checkDepositOfThePatient(getCurrent().getPatientEncounter().getPatient(), sessionController.getDepartment());

            if (pd != null && pd.getId() != null) {
                boolean hasPatientDeposit = false;
                for (ComponentDetail cd : getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                    if (cd.getPaymentMethod() == PaymentMethod.PatientDeposit) {
                        hasPatientDeposit = true;
                        cd.getPaymentMethodData().getPatient_deposit().setPatient(getCurrent().getPatientEncounter().getPatient());
                        cd.getPaymentMethodData().getPatient_deposit().setPatientDepost(pd);

                    }
                }
            }

        }
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    // synchronized on the same monitor as pay(): both read/write current,
    // paymentMethod, comment, and paymentMethodData, so an unsynchronized
    // makeNull() (e.g. from the "New" button) could clear that state out
    // from under a pay() call still in flight on the same session.
    public synchronized void makeNull() {
        current = null;
        printPreview = false;
        comment = null;
        paymentMethod = null;
        total = 0.0;
        finalBillTotal = 0.0;
        due = 0.0;
        belowDueWarning = null;
        paymentInProgress = false;
        advanceDepositEntry = false;
    }

    private void saveBill() {
        prepareBill();
        if (getCurrent().getId() == null) {
            getBilledBillFacade().create(getCurrent());
        }
    }

    private void reloadPatientDepositsAfterRollback() {
        if (paymentMethodData == null) {
            return;
        }
        reloadPatientDeposit(paymentMethodData.getPatient_deposit());
        ComponentDetail multiple = paymentMethodData.getPaymentMethodMultiple();
        if (multiple != null && multiple.getMultiplePaymentMethodComponentDetails() != null) {
            for (ComponentDetail cd : multiple.getMultiplePaymentMethodComponentDetails()) {
                if (cd != null && cd.getPaymentMethodData() != null) {
                    reloadPatientDeposit(cd.getPaymentMethodData().getPatient_deposit());
                }
            }
        }
    }

    private void reloadPatientDeposit(ComponentDetail detail) {
        if (detail == null || detail.getPatientDepost() == null || detail.getPatientDepost().getId() == null) {
            return;
        }
        detail.setPatientDepost(patientDepositFacade.find(detail.getPatientDepost().getId()));
    }

    private void prepareBill() {
        getCurrent().setInstitution(getSessionController().getInstitution());
        getCurrent().setDepartment(getSessionController().getDepartment());
        getCurrent().setBillType(BillType.InwardPaymentBill);
        getCurrent().setBillTypeAtomic(BillTypeAtomic.INWARD_PAYMENT);
        getCurrent().setPaymentMethod(paymentMethod);

        AdmissionType admissionTypeForBillNumber = getCurrent().getPatientEncounter() != null
                ? getCurrent().getPatientEncounter().getAdmissionType() : null;
        getCurrent().setDeptId(getBillNumberBean().departmentInwardPaymentBillNumberGenerator(getSessionController().getDepartment(), getCurrent().getBillTypeAtomic(), admissionTypeForBillNumber));
        getCurrent().setInsId(getBillNumberBean().institutionInwardPaymentBillNumberGenerator(getSessionController().getInstitution(), getCurrent().getBillTypeAtomic(), admissionTypeForBillNumber));
        getCurrent().setBillDate(new Date());
        getCurrent().setBillTime(new Date());
        getCurrent().setPatient(getCurrent().getPatientEncounter().getPatient());

        getCurrent().setCreatedAt(new Date());
        getCurrent().setCreater(getSessionController().getLoggedUser());
        getCurrent().setComments(comment);
    }

    private void saveBillItem() {
        BillItem temBi = new BillItem();
        temBi.setBill(getCurrent());
        temBi.setGrossValue(getCurrent().getTotal());
        temBi.setNetValue(getCurrent().getTotal());
        temBi.setCreatedAt(new Date());
        temBi.setCreater(getSessionController().getLoggedUser());

        if (temBi.getId() == null) {
            getBillItemFacade().create(temBi);
        }

    }

    @Override
    public double calculatRemainForMultiplePaymentTotal() {
        double multiplePaymentMethodTotalValue = 0.0;
        if (getPaymentMethod() == PaymentMethod.MultiplePaymentMethods) {

            if (paymentMethodData != null && paymentMethodData.getPaymentMethodMultiple() != null && paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails() != null) {
                for (ComponentDetail cd : paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                    if (cd == null || cd.getPaymentMethodData() == null) {
                        continue;
                    }
                    multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getCash().getTotalValue();
                    multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getCreditCard().getTotalValue();
                    multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getCheque().getTotalValue();
                    multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getEwallet().getTotalValue();
                    multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getPatient_deposit().getTotalValue();
                    multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getSlip().getTotalValue();
                    multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getStaffCredit().getTotalValue();
                    multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getStaffWelfare().getTotalValue();
                    multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getOnlineSettlement().getTotalValue();
                }
            }
            getCurrent().setTotal(multiplePaymentMethodTotalValue);
            getCurrent().setNetTotal(multiplePaymentMethodTotalValue);

        }
        return multiplePaymentMethodTotalValue;
    }

    @Override
    public void recieveRemainAmountAutomatically() {
        calculatRemainForMultiplePaymentTotal();
        if (getPaymentMethod() == PaymentMethod.MultiplePaymentMethods) {

            if (paymentMethodData == null
                    || paymentMethodData.getPaymentMethodMultiple() == null
                    || paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails() == null
                    || paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().isEmpty()) {
                return;
            }

            int arrSize = paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().size();
            ComponentDetail pm = com.divudi.core.data.dataStructure.ComponentDetail.autoFillTarget(paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails());
            if (pm == null) {
                return;
            }

            switch (pm.getPaymentMethod()) {
                case Cash:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getCash().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getCash().setTotalValue(0.0);
                    }
                    break;
                case Card:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getCreditCard().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getCreditCard().setTotalValue(0.0);
                    }
                    break;
                case Cheque:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getCheque().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getCheque().setTotalValue(0.0);
                    }
                    break;
                case Slip:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getSlip().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getSlip().setTotalValue(0.0);
                    }
                    break;
                case ewallet:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getEwallet().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getEwallet().setTotalValue(0.0);
                    }
                    break;
                case PatientDeposit:
                    Patient p = patientFacade.find(patient.getId());

                    if (p == null) {
                        break;
                    } else {
                        pm.getPaymentMethodData().getPatient_deposit().setPatient(p);
                        PatientDeposit pd = patientDepositService.getDepositOfThePatient(p, sessionController.getDepartment());

                        if (pd != null) {
                            pm.getPaymentMethodData().getPatient_deposit().setPatientDepost(pd);
                            pm.getPaymentMethodData().getPatient_deposit().setTotalValue(0.0);
                        }
                    }
                    break;
                case Credit:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getCredit().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getCredit().setTotalValue(0.0);
                    }
                    break;
                case Staff:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getStaffCredit().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getStaffCredit().setTotalValue(0.0);
                    }
                    break;
                case Staff_Welfare:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getStaffWelfare().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getStaffWelfare().setTotalValue(0.0);
                    }
                    break;
                case OnlineSettlement:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getOnlineSettlement().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getOnlineSettlement().setTotalValue(0.0);
                    }
                    break;
                default:
                    throw new IllegalArgumentException("Unexpected value: " + pm.getPaymentMethod());
            }
        }
        listnerForPaymentMethodChange();
    }

    @Override
    public boolean isLastPaymentEntry(ComponentDetail cd) {
        if (cd == null
                || paymentMethodData == null
                || paymentMethodData.getPaymentMethodMultiple() == null
                || paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails() == null
                || paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().isEmpty()) {
            return false;
        }

        List<ComponentDetail> details = paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails();
        int lastIndex = details.size() - 1;
        int currentIndex = details.indexOf(cd);
        return currentIndex != -1 && currentIndex == lastIndex;
    }

    public BilledBillFacade getBilledBillFacade() {
        return billedBillFacade;
    }

    public void setBilledBillFacade(BilledBillFacade billedBillFacade) {
        this.billedBillFacade = billedBillFacade;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public BillItemFacade getBillItemFacade() {
        return billItemFacade;
    }

    public void setBillItemFacade(BillItemFacade billItemFacade) {
        this.billItemFacade = billItemFacade;
    }

    public BillFeeFacade getBillFeeFacade() {
        return billFeeFacade;
    }

    public void setBillFeeFacade(BillFeeFacade billFeeFacade) {
        this.billFeeFacade = billFeeFacade;
    }

    public BilledBill getCurrent() {
        if (current == null) {
            current = new BilledBill();
            current.setBillType(BillType.InwardPaymentBill);
        }

        return current;
    }

    public void setCurrent(BilledBill current) {
        this.current = current;
    }

    /**
     * Streams the current payment receipt as a raw byte file (.prn) for
     * dot-matrix printing that bypasses the browser rasteriser. See
     * tools/client-print-agent/.
     */
    public void streamCurrentPaymentReceiptAsRawText() {
        if (getCurrent() == null || getCurrent().getId() == null) {
            JsfUtil.addErrorMessage("No saved payment to print.");
            return;
        }
        inwardRawTextReceiptController.streamReceipt(getCurrent(), BillTypeAtomic.INWARD_PAYMENT,
                false, sessionController.getDepartment(), "inward-payment-");
    }

    public BillNumberGenerator getBillNumberBean() {
        return billNumberBean;
    }

    public void setBillNumberBean(BillNumberGenerator billNumberBean) {
        this.billNumberBean = billNumberBean;
    }

    public boolean isPrintPreview() {
        return printPreview;
    }

    public void setPrintPreview(boolean printPreview) {
        this.printPreview = printPreview;
    }

    public PaymentSchemeController getPaymentSchemeController() {
        return paymentSchemeController;
    }

    public void setPaymentSchemeController(PaymentSchemeController paymentSchemeController) {
        this.paymentSchemeController = paymentSchemeController;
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

    public BillBeanController getBillBean() {
        return billBean;
    }

    public void setBillBean(BillBeanController billBean) {
        this.billBean = billBean;
    }

    public double getDue() {
        return due;
    }

    public void setDue(double due) {
        this.due = due;
    }

    public InwardBeanController getInwardBean() {
        return inwardBean;
    }

    public void setInwardBean(InwardBeanController inwardBean) {
        this.inwardBean = inwardBean;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public double getRemainAmount() {
        return remainAmount;
    }

    public void setRemainAmount(double remainAmount) {
        this.remainAmount = remainAmount;
    }

    public double getTotal() {
        return total;
    }

    public void setTotal(double total) {
        this.total = total;
    }

    public Patient getPatient() {
        return patient;
    }

    public void setPatient(Patient patient) {
        this.patient = patient;
    }

}
