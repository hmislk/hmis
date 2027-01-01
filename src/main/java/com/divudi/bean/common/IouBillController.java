/*
 * To change this currentlate, choose Tools | currentlates
 * (94) 71 5812399 open the currentlate in the editor.
 */
package com.divudi.bean.common;

import com.divudi.bean.cashTransaction.DrawerController;
import com.divudi.bean.cashTransaction.PaymentController;
import com.divudi.bean.membership.PaymentSchemeController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.Title;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.CashTransactionBean;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.PersonFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.util.CommonFunctions;
import java.io.Serializable;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import com.divudi.service.IouAlreadySettledException;
import com.divudi.service.IouSettlementService;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;
import org.primefaces.event.TabChangeEvent;

/**
 *
 * @author safrin
 */
@Named
@SessionScoped
public class IouBillController implements Serializable {

    private static final String IOU_SETTLE_SUFFIX_WHEN_BLANK = "IOUS";
    private static final Logger LOGGER = Logger.getLogger(IouBillController.class.getName());

    @EJB
    private PersonFacade personFacade;
    @EJB
    private CashTransactionBean cashTransactionBean;
    @EJB
    private BillNumberGenerator billNumberBean;
    @EJB
    private BillFacade billFacade;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    private PaymentFacade paymentFacade;
    @EJB
    private IouSettlementService iouSettlementService;

    @Inject
    BillBeanController billBean;
    @Inject
    private SessionController sessionController;
    @Inject
    private BillController billController;
    @Inject
    PaymentSchemeController paymentSchemeController;
    @Inject
    private DrawerController drawerController;
    @Inject
    private PaymentController paymentController;

    private Bill current;
    private List<Payment> myIousToSettle;
    private List<Payment> settlingIuos;
    private List<Payment> paymentsForsettlingIuos;
    private Payment currentPayment;
    private Payment removingPayment;
    private boolean printPreview = false;
    private Person newPerson;
    private PaymentMethodData paymentMethodData;
    private String comment;
    private double returnAmount;
    private double returnTotal;
    private Bill currentReturnBill;
    private PaymentMethod paymentMethod;
    private boolean printPriview;
    private List<Bill> billList;
    private String tabId = "tabStaff";

    private double settlingIouTotal = 0.0;
    private double paymentTotal = 0.0;

    // My IOU Conversions list and cancellation
    private List<Bill> myIouConversionBills;
    private Bill selectedIouConversionBill;
    private String cancellationComment;
    private Date myConversionsFromDate;
    private Date myConversionsToDate;

    // Admin Reports: IOU Conversion Bill List and Payment List
    private List<Bill> reportIouConversionBills;
    private List<Payment> reportIouConversionPayments;
    private Date reportFromDate;
    private Date reportToDate;
    private WebUser reportUser;
    private Department reportDepartment;

    public PaymentMethodData getPaymentMethodData() {
        if (paymentMethodData == null) {
            paymentMethodData = new PaymentMethodData();
        }
        return paymentMethodData;
    }

    public void setPaymentMethodData(PaymentMethodData paymentMethodData) {
        this.paymentMethodData = paymentMethodData;
    }

    public IouBillController() {
    }

    public Title[] getTitle() {
        return Title.values();
    }

    public PaymentSchemeController getPaymentSchemeController() {
        return paymentSchemeController;
    }

    public void setPaymentSchemeController(PaymentSchemeController paymentSchemeController) {
        this.paymentSchemeController = paymentSchemeController;
    }

    public void fillBillsReferredByCurrentBill() {
        billList = new ArrayList<>();
        String sql = "Select b from Bill b where b.retired=:ret and b.billedBill=:cb";
        HashMap m = new HashMap();
        m.put("ret", false);
        m.put("cb", getCurrent());
        billList = getBillFacade().findByJpql(sql, m);
    }

    private boolean errorInIouCreateBill() {
        if (getCurrent().getPaymentMethod() == null) {
            return true;
        }

//        //Edited 2014.10.04 p
//        if (getCurrent().getStaff() == null && getCurrent().getPerson() == null && getNewPerson() == null) {
//            JsfUtil.addErrorMessage("Can't settle without Person");
//            return true;
//        }
        if (getCurrent().getPaymentMethod() != null && getCurrent().getPaymentMethod() == PaymentMethod.Cheque) {
            if (getCurrent().getBank() == null || getCurrent().getChequeRefNo() == null || getCurrent().getChequeDate() == null) {
                JsfUtil.addErrorMessage("Please select Cheque Number,Bank and Cheque Date");
                return true;
            }

        }

        if (getPaymentSchemeController().checkPaymentMethodError(getCurrent().getPaymentMethod(), paymentMethodData)) {
            return true;
        }

        if (getCurrent().getNetTotal() < 1) {
            JsfUtil.addErrorMessage("Type Amount");
            return true;
        }

        if (checkInvoice()) {
            JsfUtil.addErrorMessage("Invoice Number Already Exist");
            return true;
        }

        return false;
    }

    private boolean errorInSettlingIouBill() {
        if (settlingIuos == null) {
            JsfUtil.addErrorMessage("No IOUs selected. ");
            return true;
        }
        if (settlingIuos.isEmpty()) {
            JsfUtil.addErrorMessage("No IOUs selected. ");
            return true;
        }
        if (paymentsForsettlingIuos == null) {
            JsfUtil.addErrorMessage("No IOUs selected. ");
            return true;
        }
        if (paymentsForsettlingIuos.isEmpty()) {
            JsfUtil.addErrorMessage("No IOUs selected. ");
            return true;
        }
        for (Payment pin : paymentsForsettlingIuos) {
            if (pin.getPaymentMethod() != PaymentMethod.Cash) {
                JsfUtil.addErrorMessage("IOUs can only be settled in cash");
                return true;
            }
        }
        if (Math.abs(settlingIouTotal) != Math.abs(paymentTotal)) {
            JsfUtil.addErrorMessage("Settling Total and Payment Totals do not match. Please check and retry");
            return true;
        }

        return false;
    }

    private void calculateTotalsForSettlingIouBill() {

        if (settlingIuos == null) {
            JsfUtil.addErrorMessage("No IOUs selected. ");
            return;
        }
        if (settlingIuos.isEmpty()) {
            JsfUtil.addErrorMessage("No IOUs selected. ");
            return;
        }
        if (paymentsForsettlingIuos == null) {
            JsfUtil.addErrorMessage("No IOUs selected. ");
            return;
        }
        if (paymentsForsettlingIuos.isEmpty()) {
            JsfUtil.addErrorMessage("No IOUs selected. ");
            return;
        }
        settlingIouTotal = 0.0;
        paymentTotal = 0.0;

        for (Payment pout : settlingIuos) {
            settlingIouTotal += pout.getPaidValue();
        }
        for (Payment pin : paymentsForsettlingIuos) {
            paymentTotal += pin.getPaidValue();
        }

        getCurrent().setTotal(paymentTotal);
        getCurrent().setNetTotal(paymentTotal);

    }

    private boolean checkInvoice() {
        Calendar year = Calendar.getInstance();
        Calendar c = Calendar.getInstance();
        c.set(year.get(Calendar.YEAR), 3, 1, 0, 0, 0);
        Date fd = c.getTime();
        //// // System.out.println("d = " + fd);
        DecimalFormat df = new DecimalFormat("00000");
        String s = df.format(getCurrent().getIntInvoiceNumber());
        String inv = createInvoiceNumberSuffix() + s;
        String sql = "Select b From BilledBill b where "
                + " b.retired=false "
                + " and b.cancelled=false "
                + " and b.billType= :btp "
                + " and b.createdAt > :fd "
                + " and b.invoiceNumber=:inv ";
//                + " and (b.invoiceNumber) like '%" + inv.trim().toUpperCase() + "%'";
        HashMap h = new HashMap();
        h.put("btp", BillType.IouIssue);
        h.put("fd", fd);
        h.put("inv", inv);
        List<Bill> tmp = getBillFacade().findByJpql(sql, h, TemporalType.TIMESTAMP);

        if (tmp.size() > 0) {
            return true;
        }

        return false;
    }

    public void checkInvoiceNumber() {
    }

    private String createInvoiceNumberSuffix() {

        Calendar c = Calendar.getInstance();
        int y = c.get(Calendar.YEAR);
        int m = c.get(Calendar.MONTH);
        String s1;
        String s2;
        if (m < 3) {
            s1 = Integer.toString(y - 1);
            s2 = Integer.toString(y);

        } else {
            s1 = Integer.toString(y);
            s2 = Integer.toString(y + 1);

        }
        String s = s1.substring(2, 4) + s2.substring(2, 4) + "-";

        return s;
    }

    public BillBeanController getBillBean() {
        return billBean;
    }

    public void setBillBean(BillBeanController billBean) {
        this.billBean = billBean;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public String navigateToCreateIou() {
        prepareNewBill();
        return "/cashier/iou_bill?faces-redirect=true";
    }

    public String navigateToTrackIous() {
        return "/cashier/iou_track?faces-redirect=true";
    }

    public String navigateToSettleIous() {
        if (!prepareNewIouSettleBill()) {
            return null;
        }
        return "/cashier/settle_iou?faces-redirect=true";
    }

    public String navigateToConvertIouToCash() {
        recreateModel();
        current = new Bill();
        current.setBillType(BillType.IouSettle);
        current.setBillTypeAtomic(BillTypeAtomic.IOU_TO_CASH_CONVERSION);
        current.setDepartment(sessionController.getDepartment());
        current.setInstitution(sessionController.getInstitution());
        printPreview = false;
        String jpql = "select p "
                + " from Payment p "
                + " where p.retired=:ret "
                + " and (p.currentHolder=:user or (p.currentHolder is null and p.creater=:user)) "
                + " and p.paymentMethod=:pm"
                + " and p.cancelled=:can "
                + " and p.cancelledBill is null "
                + " and p.paidValue > 0 ";
        Map params = new HashMap();
        params.put("ret", false);
        params.put("can", false);
        params.put("pm", PaymentMethod.IOU);
        params.put("user", sessionController.getLoggedUser());
        myIousToSettle = paymentFacade.findByJpql(jpql, params);
        settlingIuos = new ArrayList<>();
        if (myIousToSettle == null || myIousToSettle.isEmpty()) {
            JsfUtil.addErrorMessage("You do not have any IOUs to convert to cash");
            return null;
        }
        return "/cashier/convert_iou_to_cash?faces-redirect=true";
    }

    public void convertSelectedIousToCash() {
        if (settlingIuos == null || settlingIuos.isEmpty()) {
            JsfUtil.addErrorMessage("Please select at least one IOU to convert");
            return;
        }
        if (comment == null || comment.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please enter a comment");
            return;
        }

        String deptId = billNumberBean.departmentBillNumberGeneratorYearly(sessionController.getDepartment(),
                BillTypeAtomic.IOU_TO_CASH_CONVERSION);
        getCurrent().setInsId(deptId);
        getCurrent().setDeptId(deptId);
        getCurrent().setBillType(BillType.IouSettle);
        getCurrent().setBillClassType(BillClassType.BilledBill);
        getCurrent().setBillTypeAtomic(BillTypeAtomic.IOU_TO_CASH_CONVERSION);
        getCurrent().setDepartment(sessionController.getDepartment());
        getCurrent().setInstitution(sessionController.getInstitution());
        getCurrent().setBillDate(new Date());
        getCurrent().setBillTime(new Date());
        getCurrent().setCreatedAt(new Date());
        getCurrent().setCreater(sessionController.getLoggedUser());
        getCurrent().setComments(comment);

        double totalValue = 0.0;
        for (Payment p : settlingIuos) {
            totalValue += p.getPaidValue();
        }
        getCurrent().setTotal(totalValue);
        getCurrent().setNetTotal(totalValue);

        getBillFacade().create(getCurrent());

        List<Payment> iouReversals = new ArrayList<>();
        List<Payment> cashPayments = new ArrayList<>();
        for (Payment iouPayment : settlingIuos) {
            // Create a reversed IOU payment (negative value) to balance out.
            // This is a pure accounting offset — not a physical payment to hand over.
            // Mark it handingOverStarted=true and cashbookEntryStated=true so it never
            // surfaces in the shift handover or cashbook pages.
            Payment iouReversal = new Payment();
            iouReversal.setBill(current);
            iouReversal.setPaymentMethod(PaymentMethod.IOU);
            iouReversal.setPaidValue(0 - Math.abs(iouPayment.getPaidValue()));
            iouReversal.setDepartment(sessionController.getDepartment());
            iouReversal.setInstitution(sessionController.getInstitution());
            iouReversal.setCreatedAt(new Date());
            iouReversal.setCreater(sessionController.getLoggedUser());
            iouReversal.setCurrentHolder(sessionController.getLoggedUser());
            iouReversal.setHandingOverStarted(true);
            iouReversal.setCashbookEntryStated(true);
            paymentController.save(iouReversal);
            iouReversals.add(iouReversal);

            // Create corresponding Cash payment (positive value)
            Payment cashPayment = new Payment();
            cashPayment.setBill(current);
            cashPayment.setPaymentMethod(PaymentMethod.Cash);
            cashPayment.setPaidValue(Math.abs(iouPayment.getPaidValue()));
            cashPayment.setDepartment(sessionController.getDepartment());
            cashPayment.setInstitution(sessionController.getInstitution());
            cashPayment.setCreatedAt(new Date());
            cashPayment.setCreater(sessionController.getLoggedUser());
            cashPayment.setCurrentHolder(sessionController.getLoggedUser());
            paymentController.save(cashPayment);
            cashPayments.add(cashPayment);
        }

        drawerController.updateDrawerForOuts(iouReversals);
        drawerController.updateDrawerForIns(cashPayments);

        // Mark original IOU payments as processed. The conversion bill takes over their
        // accounting role: the -500 IOU reversal and +500 Cash handle the cashbook entry.
        // Setting handingOverStarted=true and cashbookEntryStated=true prevents the original
        // IOU from double-appearing in handover alongside the +500 Cash payment.
        for (Payment iouPayment : settlingIuos) {
            iouPayment.setCancelledBill(current);
            iouPayment.setHandingOverStarted(true);
            iouPayment.setCashbookEntryStated(true);
            paymentController.save(iouPayment);
        }

        paymentsForsettlingIuos = cashPayments;
        JsfUtil.addSuccessMessage("IOUs converted to cash successfully");
        settlingIuos = null;
        myIousToSettle = null;
        printPreview = true;
    }

    private void saveIouCreateBill() {
        String deptId = billNumberBean.departmentBillNumberGeneratorYearly(sessionController.getDepartment(),
                BillTypeAtomic.IOU_CASH_ISSUE);
        getCurrent().setInsId(deptId);
        getCurrent().setDeptId(deptId);
        getCurrent().setBillType(BillType.IouIssue);
        getCurrent().setBillClassType(BillClassType.BilledBill);
        getCurrent().setBillTypeAtomic(BillTypeAtomic.IOU_CASH_ISSUE);
        getCurrent().setDepartment(getSessionController().getDepartment());
        getCurrent().setInstitution(getSessionController().getInstitution());
        getCurrent().setBillDate(new Date());
        getCurrent().setBillTime(new Date());
        getCurrent().setCreatedAt(new Date());
        getCurrent().setCreater(getSessionController().getLoggedUser());
        getCurrent().setTotal(0 - getCurrent().getNetTotal());
        getCurrent().setNetTotal(0 - getCurrent().getNetTotal());

        getBillFacade().create(getCurrent());
    }

    private void saveSettleIouBill() {
        // With a blank suffix, a settlement number could match an issue or conversion number
        String deptId = billNumberBean.departmentBillNumberGeneratorYearly(sessionController.getDepartment(),
                BillTypeAtomic.IOU_SETTLE, IOU_SETTLE_SUFFIX_WHEN_BLANK);
        getCurrent().setInsId(deptId);
        getCurrent().setDeptId(deptId);
        getCurrent().setBillType(BillType.IouSettle);
        getCurrent().setBillClassType(BillClassType.BilledBill);
        getCurrent().setBillTypeAtomic(BillTypeAtomic.IOU_SETTLE);
        getCurrent().setDepartment(getSessionController().getDepartment());
        getCurrent().setInstitution(getSessionController().getInstitution());
        getCurrent().setBillDate(new Date());
        getCurrent().setBillTime(new Date());
        getCurrent().setCreatedAt(new Date());
        getCurrent().setCreater(getSessionController().getLoggedUser());
        // The total follows the cash: a settlement brings cash in, so it stays positive.

        getBillFacade().create(getCurrent());
    }

    public String navigateToIouReturnBill() {
        return "";
    }

    public void addPaymentToSettlingIouBill() {
        if (current == null) {
            JsfUtil.addErrorMessage("Error - Current Null");
            return;
        }
        if (current.getBillType() != BillType.IouSettle) {
            JsfUtil.addErrorMessage("Error - Wrong Bill Type");
            return;
        }
        if (currentPayment == null) {
            JsfUtil.addErrorMessage("Error - No current Payment");
            return;
        }
        if (currentPayment.getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Select a Payment Method");
            return;
        }
        if (currentPayment.getPaymentMethod() != PaymentMethod.Cash) {
            JsfUtil.addErrorMessage("IOUs can only be settled in cash");
            return;
        }
        // Settle requires the funds to equal the selected IOUs, so stop an over-amount at Add
        if (settlingIuos != null && !settlingIuos.isEmpty()) {
            double selectedIouTotal = 0.0;
            for (Payment pout : settlingIuos) {
                selectedIouTotal += Math.abs(pout.getPaidValue());
            }
            double addedFundTotal = Math.abs(currentPayment.getPaidValue());
            for (Payment pin : getPaymentsForsettlingIuos()) {
                addedFundTotal += Math.abs(pin.getPaidValue());
            }
            if (addedFundTotal > selectedIouTotal + 0.005) {
                JsfUtil.addErrorMessage("Entered amount cannot exceed the IOU amount. Selected IOUs total "
                        + String.format("%,.2f", selectedIouTotal) + ".");
                return;
            }
        }
        currentPayment.setDepartment(sessionController.getDepartment());
        currentPayment.setInstitution(sessionController.getInstitution());
        currentPayment.setBill(current);
        getPaymentsForsettlingIuos().add(currentPayment);
        calculateTotalsForSettlingIouBill();
        currentPayment = null;
        getCurrentPayment();
    }

    public void removePayment() {
        if (removingPayment == null) {
            JsfUtil.addErrorMessage("No payment selected to remove");
            return;
        }
        // Payment.equals compares ids only, so it treats all unsaved rows as the same row
        getPaymentsForsettlingIuos().removeIf(p -> p == removingPayment);
        if (!getPaymentsForsettlingIuos().isEmpty()) {
            calculateTotalsForSettlingIouBill();
        } else {
            settlingIouTotal = 0.0;
            if (settlingIuos != null) {
                for (Payment pout : settlingIuos) {
                    settlingIouTotal += pout.getPaidValue();
                }
            }
            paymentTotal = 0.0;
            getCurrent().setTotal(0.0);
            getCurrent().setNetTotal(0.0);
        }
    }

    public void settleIouSettlingBill() {
        // This bean is session scoped: a double click runs this twice over the same lists
        List<Payment> selectedIous = settlingIuos;
        if (errorInSettlingIouBill()) {
            return;
        }
        // Settling an IOU twice moves the drawer twice, and the page's list can be stale
        List<Long> selectedIouIds = new ArrayList<>();
        for (Payment selectedIou : selectedIous) {
            selectedIouIds.add(selectedIou.getId());
        }
        try {
            iouSettlementService.claimOpenIous(selectedIouIds);
        } catch (IouAlreadySettledException e) {
            JsfUtil.addErrorMessage(e.getMessage());
            return;
        }
        LOGGER.log(Level.INFO, "IOU settlement claimed IOU payment ids {0}", selectedIouIds);
        try {
            saveSettleIouBill();
        } catch (RuntimeException e) {
            // The claim is committed, so without a release these IOUs would stay settled with no bill
            LOGGER.log(Level.SEVERE, "IOU settlement bill was not created; releasing claimed IOU payment ids " + selectedIouIds, e);
            // The failed insert rolled back, so the bill is not in the database; a retry must insert it again
            getCurrent().setId(null);
            try {
                int released = iouSettlementService.releaseClaimedIous(selectedIouIds);
                if (released != selectedIouIds.size()) {
                    LOGGER.log(Level.SEVERE, "IOU settlement released {0} of {1} claimed IOU payments, ids {2}",
                            new Object[]{released, selectedIouIds.size(), selectedIouIds});
                    JsfUtil.addErrorMessage("The IOU settlement could not be saved, and not every selected IOU could be reopened. Please refresh the list, and contact system support if an IOU stays unavailable.");
                } else {
                    JsfUtil.addErrorMessage("The IOU settlement could not be saved. The IOUs are still open. Please try Settle again.");
                }
            } catch (RuntimeException releaseError) {
                LOGGER.log(Level.SEVERE, "IOU settlement could not release claimed IOU payment ids " + selectedIouIds, releaseError);
                JsfUtil.addErrorMessage("The IOU settlement could not be saved, and the selected IOUs could not be reopened. Please contact system support before trying again.");
            }
            return;
        }

        for (Payment pi : getPaymentsForsettlingIuos()) {
            pi.setBill(current);
            pi.setCreatedAt(new Date());
            pi.setCreater(sessionController.getLoggedUser());
            pi.setCurrentHolder(sessionController.getLoggedUser());
            paymentController.save(pi);
        }
        for (Payment po : getSettlingIuos()) {
            po.setCancelledBill(current);
            po.setCancelled(true);
            po.setCancelledBy(sessionController.getLoggedUser());
            po.setCancelledAt(new Date());
            paymentController.save(po);
        }

        // Written from the bill, not the original IOU payments: those are positive and belong
        // to the issue bill, so their history row would be positive and on the wrong bill.
        double settledIouValue = 0.0;
        for (Payment po : getSettlingIuos()) {
            settledIouValue += Math.abs(po.getPaidValue());
        }
        drawerController.updateDrawerForOuts(getCurrent(), PaymentMethod.IOU, settledIouValue, sessionController.getLoggedUser());
        drawerController.updateDrawerForIns(getPaymentsForsettlingIuos());
        JsfUtil.addSuccessMessage("IOU Settled Successfully");
        settlingIuos = null;
        myIousToSettle = null;
        printPreview = true;

    }

    public void settleIouCreateBill() {
        if (errorInIouCreateBill()) {
            return;
        }
        switch (getTabId()) {
            case "tabStaff":
                if (current.getStaff() == null) {
                    JsfUtil.addErrorMessage("Staff?");
                    return;
                }
                break;
            case "tabSearchPerson":
                if (current.getPerson() == null) {
                    JsfUtil.addErrorMessage("Person?");
                    return;
                }
                break;
            case "tabNew":
                if (getNewPerson().getName().trim().equals("")) {
                    JsfUtil.addErrorMessage("Person?");
                    return;
                }
                break;
            default:
                JsfUtil.addErrorMessage(getTabId());
                return;
        }

        if (getTabId().equals("tabNew")) {
            getPersonFacade().create(getNewPerson());
            getCurrent().setPerson(getNewPerson());
        }

        getCurrent().setTotal(getCurrent().getNetTotal());
        DecimalFormat df = new DecimalFormat("00000");
        String s = df.format(getCurrent().getIntInvoiceNumber());
        getCurrent().setInvoiceNumber(createInvoiceNumberSuffix() + s);
        saveIouCreateBill();
        saveBillItem();
        List<Payment> paymentOuts = getBillBean().createPaymentsForNonCreditOuts(getCurrent(), getCurrent().getPaymentMethod(), getPaymentMethodData());
        PaymentMethodData pmd = new PaymentMethodData();
        pmd.setPaymentMethod(PaymentMethod.IOU);
        pmd.getIou().setReferenceNo(getCurrent().getReferenceNumber());
        List<Payment> paymentsIn = getBillBean().createPaymentsForNonCreditIns(getCurrent(),
                PaymentMethod.IOU,
                pmd);
        drawerController.updateDrawerForOuts(paymentOuts);
        drawerController.updateDrawerForIns(paymentsIn);
        paymentsForsettlingIuos = null;
        myIousToSettle = null;
        settlingIuos = null;
        JsfUtil.addSuccessMessage("IOU Created");
        printPreview = true;

    }

    public void settleReturnBill() {
        if (comment == null || comment.trim().equals("")) {
            JsfUtil.addErrorMessage("Please enter a comment");
            return;
        }

        if (getCurrent() != null && getCurrent().getId() != null && getCurrent().getId() != 0) {
            Bill rb = createIouCashReturnBill();
            Payment p = createPaymentForIouBillReturn(rb, paymentMethod);
            p.setPaidValue(returnAmount);
            paymentFacade.edit(p);
            getBillFacade().edit(getCurrent());
            saveIouReturnBill(rb);
            printPriview = true;
        }
    }

    public Payment createPaymentForIouBillReturn(Bill rb, PaymentMethod pm) {
        Payment p = new Payment();
        p.setBill(rb);
        p.setPaidValue(0 - Math.abs(rb.getNetTotal()));
        setPaymentMethodData(p, pm);
        return p;
    }

    public void setPaymentMethodData(Payment p, PaymentMethod pm) {
        p.setInstitution(getSessionController().getInstitution());
        p.setDepartment(getSessionController().getDepartment());
        p.setCreatedAt(new Date());
        p.setCreater(getSessionController().getLoggedUser());
        p.setPaymentMethod(pm);

        if (p.getBill().getBillType() == BillType.PaymentBill) {
            p.setPaidValue(p.getBill().getNetTotal());
        } else {
            p.setPaidValue(p.getBill().getCashPaid());
        }

        if (p.getId() == null) {
            paymentFacade.create(p);
        }

    }

    private Bill createIouCashReturnBill() {
        Bill rb = new RefundBill();
        rb.copy(getCurrent());
        rb.invertAndAssignValuesFromOtherBill(getCurrent());
        rb.setBillType(BillType.IouSettle);
        rb.setBillTypeAtomic(BillTypeAtomic.IOU_SETTLE);
        rb.setBilledBill(getCurrent());
        Date bd = Calendar.getInstance().getTime();
        rb.setBillDate(bd);
        rb.setBillTime(bd);
        rb.setCreatedAt(bd);
        rb.setCreater(getSessionController().getLoggedUser());
        rb.setDepartment(getSessionController().getDepartment());
        rb.setInstitution(getSessionController().getLoggedUser().getInstitution());
        rb.setDiscount(0.00);
        rb.setDiscountPercent(0.0);
        rb.setComments(comment);
        rb.setPaymentMethod(paymentMethod);
        rb.setTotal(0 - returnAmount);
        getBillFacade().create(rb);

        return rb;

    }

    private boolean saveIouReturnBill(Bill rb) {
        if (rb == null) {
            JsfUtil.addErrorMessage("No bill");
            return false;
        }
        if (rb.getBilledBill() == null) {
            rb.setBilledBill(getCurrent());
        }
        Date bd = Calendar.getInstance().getTime();
        rb.setBillDate(bd);
        rb.setBillTime(bd);
        rb.setCreatedAt(bd);
        rb.setCreater(getSessionController().getLoggedUser());
        rb.setDepartment(getSessionController().getDepartment());
        rb.setInstitution(getSessionController().getLoggedUser().getInstitution());
        rb.setComments(comment);
        rb.setPaymentMethod(paymentMethod);
        rb.setReferenceBill(getCurrent());
        rb.setBilledBill(getCurrent());
        rb.setBillType(BillType.IouSettle);
        rb.setBillTypeAtomic(BillTypeAtomic.IOU_SETTLE);
        billController.save(rb);
        currentReturnBill = rb;
        return true;
    }

    public String navigateToMyIouConversions() {
        myConversionsFromDate = CommonFunctions.getStartOfDay(CommonFunctions.getAddedDate(new Date(), -30));
        myConversionsToDate = CommonFunctions.getEndOfDay(new Date());
        fillMyIouConversionBills();
        return "/cashier/my_iou_conversions?faces-redirect=true";
    }

    public void fillMyIouConversionBills() {
        String jpql = "select b from Bill b "
                + " where b.retired=:ret "
                + " and b.billTypeAtomic=:bta "
                + " and b.creater=:usr "
                + " and b.createdAt between :fd and :td "
                + " order by b.createdAt desc";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("bta", BillTypeAtomic.IOU_TO_CASH_CONVERSION);
        params.put("usr", sessionController.getLoggedUser());
        params.put("fd", myConversionsFromDate);
        params.put("td", myConversionsToDate);
        myIouConversionBills = billFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
    }

    public String navigateToViewIouConversion(Bill bill) {
        if (bill == null) {
            JsfUtil.addErrorMessage("No conversion bill selected");
            return null;
        }
        selectedIouConversionBill = bill;
        cancellationComment = null;
        return "/cashier/view_iou_conversion?faces-redirect=true";
    }

    public String cancelIouConversion() {
        if (selectedIouConversionBill == null) {
            JsfUtil.addErrorMessage("No conversion bill selected");
            return null;
        }
        if (cancellationComment == null || cancellationComment.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please enter a cancellation comment");
            return null;
        }
        // Refresh from database to get current state
        Bill freshBill = billFacade.find(selectedIouConversionBill.getId());
        if (freshBill == null) {
            JsfUtil.addErrorMessage("Conversion bill not found");
            return null;
        }
        if (freshBill.getBillTypeAtomic() != BillTypeAtomic.IOU_TO_CASH_CONVERSION) {
            JsfUtil.addErrorMessage("Invalid conversion bill type");
            return null;
        }
        if (freshBill.getCreater() == null
                || sessionController.getLoggedUser() == null
                || !freshBill.getCreater().getId().equals(sessionController.getLoggedUser().getId())) {
            JsfUtil.addErrorMessage("You are not allowed to cancel this conversion");
            return null;
        }
        if (freshBill.isCancelled()) {
            JsfUtil.addErrorMessage("This conversion has already been cancelled");
            return null;
        }

        // Create cancellation bill
        CancelledBill cancellationBill = new CancelledBill();
        cancellationBill.setBillType(BillType.IouSettle);
        cancellationBill.setBillTypeAtomic(BillTypeAtomic.IOU_TO_CASH_CONVERSION_CANCELLED);
        cancellationBill.setDepartment(freshBill.getDepartment());
        cancellationBill.setInstitution(freshBill.getInstitution());
        cancellationBill.setCreater(sessionController.getLoggedUser());
        cancellationBill.setCreatedAt(new Date());
        cancellationBill.setBillDate(new Date());
        cancellationBill.setBillTime(new Date());
        cancellationBill.setComments(cancellationComment);
        cancellationBill.setBilledBill(freshBill);
        cancellationBill.setTotal(freshBill.getTotal());
        cancellationBill.setNetTotal(freshBill.getNetTotal());

        String deptId = billNumberBean.departmentBillNumberGeneratorYearly(
                sessionController.getDepartment(),
                BillTypeAtomic.IOU_TO_CASH_CONVERSION_CANCELLED);
        cancellationBill.setDeptId(deptId);
        cancellationBill.setInsId(deptId);
        billFacade.create(cancellationBill);

        // Find all payments on the original conversion bill
        String paymentJpql = "select p from Payment p where p.bill=:bill and p.retired=:ret";
        Map<String, Object> pParams = new HashMap<>();
        pParams.put("bill", freshBill);
        pParams.put("ret", false);
        List<Payment> conversionPayments = paymentFacade.findByJpql(paymentJpql, pParams);

        List<Payment> newIouPayments = new ArrayList<>();
        List<Payment> reversedCashPayments = new ArrayList<>();

        for (Payment p : conversionPayments) {
            if (p.getPaymentMethod() == PaymentMethod.IOU) {
                // Reverse the IOU reversal: create positive IOU payment to restore IOU balance
                Payment restoredIou = new Payment();
                restoredIou.setBill(cancellationBill);
                restoredIou.setPaymentMethod(PaymentMethod.IOU);
                restoredIou.setPaidValue(Math.abs(p.getPaidValue()));
                restoredIou.setDepartment(sessionController.getDepartment());
                restoredIou.setInstitution(sessionController.getInstitution());
                restoredIou.setCreatedAt(new Date());
                restoredIou.setCreater(sessionController.getLoggedUser());
                restoredIou.setCurrentHolder(sessionController.getLoggedUser());
                paymentController.save(restoredIou);
                newIouPayments.add(restoredIou);
            } else if (p.getPaymentMethod() == PaymentMethod.Cash) {
                // Reverse the cash payment: create negative cash payment
                Payment reversedCash = new Payment();
                reversedCash.setBill(cancellationBill);
                reversedCash.setPaymentMethod(PaymentMethod.Cash);
                reversedCash.setPaidValue(0 - Math.abs(p.getPaidValue()));
                reversedCash.setDepartment(sessionController.getDepartment());
                reversedCash.setInstitution(sessionController.getInstitution());
                reversedCash.setCreatedAt(new Date());
                reversedCash.setCreater(sessionController.getLoggedUser());
                reversedCash.setCurrentHolder(sessionController.getLoggedUser());
                paymentController.save(reversedCash);
                reversedCashPayments.add(reversedCash);
            }
        }

        // Update drawer: restored IOUs come in, cash goes out
        drawerController.updateDrawerForIns(newIouPayments);
        drawerController.updateDrawerForOuts(reversedCashPayments);

        // Clear cancelledBill reference on original IOU payments so they are available again
        String origIouJpql = "select p from Payment p where p.cancelledBill=:bill and p.retired=:ret";
        Map<String, Object> origParams = new HashMap<>();
        origParams.put("bill", freshBill);
        origParams.put("ret", false);
        List<Payment> originalIouPayments = paymentFacade.findByJpql(origIouJpql, origParams);
        for (Payment origIou : originalIouPayments) {
            origIou.setCancelledBill(null);
            paymentController.save(origIou);
        }

        // Mark original conversion bill as cancelled
        freshBill.setCancelled(true);
        freshBill.setCancelledBill(cancellationBill);
        billFacade.edit(freshBill);

        selectedIouConversionBill = freshBill;
        JsfUtil.addSuccessMessage("IOU conversion cancelled successfully");
        return null;
    }

    public String navigateBackToMyIouConversions() {
        fillMyIouConversionBills();
        return "/cashier/my_iou_conversions?faces-redirect=true";
    }

    public String navigateToIouConversionBillReport() {
        reportFromDate = CommonFunctions.getStartOfDay(CommonFunctions.getAddedDate(new Date(), -30));
        reportToDate = CommonFunctions.getEndOfDay(new Date());
        reportUser = null;
        reportDepartment = null;
        reportIouConversionBills = null;
        return "/reports/cashier_reports/iou_conversion_bill_report?faces-redirect=true";
    }

    public String navigateToIouConversionPaymentReport() {
        reportFromDate = CommonFunctions.getStartOfDay(CommonFunctions.getAddedDate(new Date(), -30));
        reportToDate = CommonFunctions.getEndOfDay(new Date());
        reportUser = null;
        reportDepartment = null;
        reportIouConversionPayments = null;
        return "/reports/cashier_reports/iou_conversion_payment_report?faces-redirect=true";
    }

    public void fillIouConversionBillReport() {
        StringBuilder jpql = new StringBuilder("select b from Bill b where b.retired=:ret"
                + " and b.billTypeAtomic=:bta"
                + " and b.createdAt between :fd and :td");
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("bta", BillTypeAtomic.IOU_TO_CASH_CONVERSION);
        params.put("fd", reportFromDate);
        params.put("td", reportToDate);
        if (reportUser != null) {
            jpql.append(" and b.creater=:usr");
            params.put("usr", reportUser);
        }
        if (reportDepartment != null) {
            jpql.append(" and b.department=:dept");
            params.put("dept", reportDepartment);
        }
        jpql.append(" order by b.createdAt desc");
        reportIouConversionBills = billFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);
    }

    public void fillIouConversionPaymentReport() {
        StringBuilder jpql = new StringBuilder("select p from Payment p where p.retired=:ret"
                + " and p.bill.billTypeAtomic=:bta"
                + " and p.createdAt between :fd and :td");
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("bta", BillTypeAtomic.IOU_TO_CASH_CONVERSION);
        params.put("fd", reportFromDate);
        params.put("td", reportToDate);
        if (reportUser != null) {
            jpql.append(" and p.creater=:usr");
            params.put("usr", reportUser);
        }
        if (reportDepartment != null) {
            jpql.append(" and p.bill.department=:dept");
            params.put("dept", reportDepartment);
        }
        jpql.append(" order by p.createdAt desc");
        reportIouConversionPayments = paymentFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);
    }

    public void recreateModle() {
        returnAmount = 0.0;
        printPreview = false;
        currentReturnBill = null;
    }

    private void saveBillItem() {
        BillItem tmp = new BillItem();
        tmp.setCreatedAt(new Date());
        tmp.setCreater(getSessionController().getLoggedUser());
        tmp.setBill(getCurrent());
        tmp.setNetValue(0 - getCurrent().getNetTotal());
        getBillItemFacade().create(tmp);
    }

    public void recreateModel() {
        current = null;
        printPreview = false;
        newPerson = null;
        comment = null;
        tabId = "tabStaff";
    }

    public void onTabChange(TabChangeEvent event) {
        setTabId(event.getTab().getId());
    }

    public void prepareNewBill() {
        recreateModel();
        current = new Bill();
        current.setBillType(BillType.IouIssue);
        current.setBillTypeAtomic(BillTypeAtomic.IOU_CASH_ISSUE);
        current.setDepartment(sessionController.getDepartment());
        current.setInstitution(sessionController.getInstitution());
        printPreview = false;

    }

    public boolean prepareNewIouSettleBill() {
        recreateModel();
        current = new Bill();
        current.setBillType(BillType.IouSettle);
        current.setBillTypeAtomic(BillTypeAtomic.IOU_SETTLE);
        current.setDepartment(sessionController.getDepartment());
        current.setInstitution(sessionController.getInstitution());
        printPreview = false;
        String jpql = "select p "
                + " from Payment p "
                + " where p.retired=:ret "
                + " and p.currentHolder=:user "
                + " and p.paymentMethod=:pm"
                + " and p.cancelled=:can "
                // Converted to cash: the conversion sets cancelledBill, not cancelled
                + " and p.cancelledBill is null "
                + " and p.paidValue > 0 "
                // Conversion and its cancellation post IOU offsets, not IOUs given to anyone.
                // Cancelling a conversion also reopens the original, so its restored row would list it twice.
                + " and (p.bill.billTypeAtomic is null or p.bill.billTypeAtomic not in :offsetTypes) ";
        Map params = new HashMap();
        params.put("ret", false);
        params.put("can", false);
        params.put("pm", PaymentMethod.IOU);
        params.put("user", sessionController.getLoggedUser());
        params.put("offsetTypes", Arrays.asList(BillTypeAtomic.IOU_TO_CASH_CONVERSION,
                BillTypeAtomic.IOU_TO_CASH_CONVERSION_CANCELLED));
        myIousToSettle = paymentFacade.findByJpql(jpql, params);
        paymentsForsettlingIuos = new ArrayList<>();
        settlingIuos = new ArrayList<>();
        if (myIousToSettle == null) {
            JsfUtil.addErrorMessage("You do not have any IOUs to settle");
            return false;
        }

        return true;
    }

    public Bill getCurrent() {
        if (current == null) {
            current = new BilledBill();

        }
        return current;
    }

    public void setCurrent(Bill current) {
        this.current = current;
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

    public void setBillNumberBean(BillNumberGenerator billNumberBean) {
        this.billNumberBean = billNumberBean;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public BillFacade getBillFacade() {
        return billFacade;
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

    public Person getNewPerson() {
        if (newPerson == null) {
            newPerson = new Person();
        }
        return newPerson;
    }

    public void setNewPerson(Person newPerson) {
        this.newPerson = newPerson;
    }

    public String getTabId() {
        return tabId;
    }

    public void setTabId(String tabId) {
        this.tabId = tabId;
    }

    public PersonFacade getPersonFacade() {
        return personFacade;
    }

    public void setPersonFacade(PersonFacade personFacade) {
        this.personFacade = personFacade;
    }

    public CashTransactionBean getCashTransactionBean() {
        return cashTransactionBean;
    }

    public void setCashTransactionBean(CashTransactionBean cashTransactionBean) {
        this.cashTransactionBean = cashTransactionBean;
    }

    public double getReturnAmount() {
        return returnAmount;
    }

    public void setReturnAmount(double returnAmount) {
        this.returnAmount = returnAmount;
    }

    public double getReturnTotal() {
        return returnTotal;
    }

    public void setReturnTotal(double returnTotal) {
        this.returnTotal = returnTotal;
    }

    public Bill getCurrentReturnBill() {
        return currentReturnBill;
    }

    public void setCurrentReturnBill(Bill currentReturnBill) {
        this.currentReturnBill = currentReturnBill;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public boolean isPrintPriview() {
        return printPriview;
    }

    public void setPrintPriview(boolean printPriview) {
        this.printPriview = printPriview;
    }

    public List<Bill> getBillList() {
        return billList;
    }

    public void setBillList(List<Bill> billList) {
        this.billList = billList;
    }

    public PaymentFacade getPaymentFacade() {
        return paymentFacade;
    }

    public void setPaymentFacade(PaymentFacade paymentFacade) {
        this.paymentFacade = paymentFacade;
    }

    public BillController getBillController() {
        return billController;
    }

    public void setBillController(BillController billController) {
        this.billController = billController;
    }

    public DrawerController getDrawerController() {
        return drawerController;
    }

    public void setDrawerController(DrawerController drawerController) {
        this.drawerController = drawerController;
    }

    public List<Payment> getMyIousToSettle() {
        return myIousToSettle;
    }

    public void setMyIousToSettle(List<Payment> myIousToSettle) {
        this.myIousToSettle = myIousToSettle;
    }

    public List<Payment> getSettlingIuos() {
        return settlingIuos;
    }

    public void setSettlingIuos(List<Payment> settlingIuos) {
        this.settlingIuos = settlingIuos;
    }

    public List<Payment> getPaymentsForsettlingIuos() {
        if (paymentsForsettlingIuos == null) {
            paymentsForsettlingIuos = new ArrayList<>();
        }
        return paymentsForsettlingIuos;
    }

    public void setPaymentsForsettlingIuos(List<Payment> paymentsForsettlingIuos) {
        this.paymentsForsettlingIuos = paymentsForsettlingIuos;
    }

    public Payment getCurrentPayment() {
        if (currentPayment == null) {
            currentPayment = new Payment();
        }
        return currentPayment;
    }

    public void setCurrentPayment(Payment currentPayment) {
        this.currentPayment = currentPayment;
    }

    public Payment getRemovingPayment() {
        return removingPayment;
    }

    public void setRemovingPayment(Payment removingPayment) {
        this.removingPayment = removingPayment;
    }

    public double getSettlingIouTotal() {
        return settlingIouTotal;
    }

    public void setSettlingIouTotal(double settlingIouTotal) {
        this.settlingIouTotal = settlingIouTotal;
    }

    public double getPaymentTotal() {
        return paymentTotal;
    }

    public void setPaymentTotal(double paymentTotal) {
        this.paymentTotal = paymentTotal;
    }

    public List<Bill> getMyIouConversionBills() {
        return myIouConversionBills;
    }

    public void setMyIouConversionBills(List<Bill> myIouConversionBills) {
        this.myIouConversionBills = myIouConversionBills;
    }

    public Bill getSelectedIouConversionBill() {
        return selectedIouConversionBill;
    }

    public void setSelectedIouConversionBill(Bill selectedIouConversionBill) {
        this.selectedIouConversionBill = selectedIouConversionBill;
    }

    public String getCancellationComment() {
        return cancellationComment;
    }

    public void setCancellationComment(String cancellationComment) {
        this.cancellationComment = cancellationComment;
    }

    public Date getMyConversionsFromDate() {
        return myConversionsFromDate;
    }

    public void setMyConversionsFromDate(Date myConversionsFromDate) {
        this.myConversionsFromDate = myConversionsFromDate;
    }

    public Date getMyConversionsToDate() {
        return myConversionsToDate;
    }

    public void setMyConversionsToDate(Date myConversionsToDate) {
        this.myConversionsToDate = myConversionsToDate;
    }

    public List<Bill> getReportIouConversionBills() {
        return reportIouConversionBills;
    }

    public void setReportIouConversionBills(List<Bill> reportIouConversionBills) {
        this.reportIouConversionBills = reportIouConversionBills;
    }

    public List<Payment> getReportIouConversionPayments() {
        return reportIouConversionPayments;
    }

    public void setReportIouConversionPayments(List<Payment> reportIouConversionPayments) {
        this.reportIouConversionPayments = reportIouConversionPayments;
    }

    public Date getReportFromDate() {
        return reportFromDate;
    }

    public void setReportFromDate(Date reportFromDate) {
        this.reportFromDate = reportFromDate;
    }

    public Date getReportToDate() {
        return reportToDate;
    }

    public void setReportToDate(Date reportToDate) {
        this.reportToDate = reportToDate;
    }

    public WebUser getReportUser() {
        return reportUser;
    }

    public void setReportUser(WebUser reportUser) {
        this.reportUser = reportUser;
    }

    public Department getReportDepartment() {
        return reportDepartment;
    }

    public void setReportDepartment(Department reportDepartment) {
        this.reportDepartment = reportDepartment;
    }

}
