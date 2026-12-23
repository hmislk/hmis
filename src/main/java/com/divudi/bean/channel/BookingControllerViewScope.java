/*
 * To change this template, choose Tools | Templates
 * and open the template in the editor.
 */
package com.divudi.bean.channel;

import com.divudi.bean.cashTransaction.DrawerController;
import com.divudi.bean.cashTransaction.FinancialTransactionController;
import com.divudi.bean.common.BillBeanController;
import com.divudi.bean.common.BillController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.ConfigOptionController;
import com.divudi.bean.common.ControllerWithMultiplePayments;
import com.divudi.bean.common.ControllerWithPatientViewScope;
import com.divudi.bean.common.DoctorSpecialityController;
import com.divudi.bean.common.EnumController;
import com.divudi.bean.common.ItemForItemController;
import com.divudi.bean.common.PriceMatrixController;
import com.divudi.bean.common.SecurityController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.ViewScopeDataTransferController;
import com.divudi.bean.common.WebUserController;

import com.divudi.core.data.ApplicationInstitution;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillType;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.HistoryType;
import com.divudi.core.data.MessageType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.PersonInstitutionType;
import com.divudi.core.data.channel.ChannelScheduleEvent;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.ChannelBean;
import com.divudi.ejb.ServiceSessionBean;
import com.divudi.ejb.SmsManagerEjb;
import com.divudi.core.entity.AgentHistory;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.ItemFee;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.PriceMatrix;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.ServiceSession;
import com.divudi.core.entity.Sms;
import com.divudi.core.entity.Speciality;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.channel.ArrivalRecord;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.entity.membership.MembershipScheme;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.core.facade.AgentHistoryFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.service.channel.ChannelPatientChangeException;
import com.divudi.service.channel.ChannelPatientChangeService;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.FingerPrintRecordFacade;
import com.divudi.core.facade.InstitutionFacade;
import com.divudi.core.facade.ItemFeeFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PersonFacade;
import com.divudi.core.facade.ServiceSessionFacade;
import com.divudi.core.facade.SmsFacade;
import com.divudi.core.facade.StaffFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.util.SmsSendSummary;
import com.divudi.bean.hr.StaffController;
import com.divudi.bean.membership.PaymentSchemeController;
import com.divudi.bean.opd.OpdBillController;
import com.divudi.core.data.BillFinanceType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.OnlineBookingStatus;
import com.divudi.core.data.OptionScope;

import static com.divudi.core.data.PaymentMethod.Card;
import static com.divudi.core.data.PaymentMethod.Cash;

import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.service.StaffService;
import com.divudi.core.entity.Category;
import com.divudi.core.entity.Doctor;
import com.divudi.core.entity.OnlineBooking;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.UserPreference;
import com.divudi.core.entity.channel.AgentReferenceBook;
import com.divudi.core.entity.channel.AppointmentActivity;
import com.divudi.core.entity.channel.SessionInstanceActivity;
import com.divudi.core.facade.AgentReferenceBookFacade;
import com.divudi.core.facade.OnlineBookingFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.facade.SessionInstanceFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.SessionBookingLock;
import com.divudi.service.BillService;
import com.divudi.service.ChannelService;
import com.divudi.service.channel.ChannelMoveRefusedException;
import com.divudi.service.channel.ChannelMoveService;
import com.divudi.service.MultiplePaymentSplitService;
import org.primefaces.event.TabChangeEvent;

import java.io.Serializable;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.faces.application.FacesMessage;
import javax.faces.context.FacesContext;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;

import org.primefaces.event.RowEditEvent;
import org.primefaces.event.SelectEvent;
import org.primefaces.event.schedule.ScheduleEntryMoveEvent;
import org.primefaces.event.schedule.ScheduleEntryResizeEvent;
import org.primefaces.model.DefaultScheduleEvent;
import org.primefaces.model.DefaultScheduleModel;
import org.primefaces.model.ScheduleEvent;
import org.primefaces.model.ScheduleModel;

/**
 * @author Dr M H B Ariyaratne
 */
@Named
@ViewScoped
public class BookingControllerViewScope implements Serializable, ControllerWithPatientViewScope, ControllerWithMultiplePayments {

    // Striped JVM-wide locks for settleCredit(), keyed by the booking bill id.
    // Static so a double-submit, a second tab and a second cashier all contend on
    // the same lock; striped so the set stays bounded (issue #23776). Package-private:
    // the By Month page settles the same bookings and shares these locks (#24724).
    static final Object[] SETTLE_LOCKS = new Object[64];

    static {
        for (int i = 0; i < SETTLE_LOCKS.length; i++) {
            SETTLE_LOCKS[i] = new Object();
        }
    }

    /**
     * EJBs
     */
    @EJB
    private com.divudi.service.channel.SessionInstanceTimeService sessionInstanceTimeService;
    @EJB
    private StaffFacade staffFacade;
    @EJB
    private ServiceSessionFacade serviceSessionFacade;
    @EJB
    private BillSessionFacade billSessionFacade;
    @EJB
    private InstitutionFacade institutionFacade;
    @EJB
    private BillFacade billFacade;
    @EJB
    private ChannelPatientChangeService channelPatientChangeService;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    private PersonFacade personFacade;
    @EJB
    private PatientFacade patientFacade;
    @EJB
    private BillFeeFacade billFeeFacade;
    @EJB
    ItemFeeFacade ItemFeeFacade;
    @EJB
    private ChannelBean channelBean;
    @EJB
    FingerPrintRecordFacade fpFacade;
    @EJB
    private BillNumberGenerator billNumberBean;
    @EJB
    private ServiceSessionBean serviceSessionBean;
    @EJB
    AgentHistoryFacade agentHistoryFacade;
    @EJB
    ItemFeeFacade itemFeeFacade;
    @EJB
    SmsManagerEjb smsManager;
    @EJB
    PaymentFacade paymentFacade;
    @EJB
    SessionInstanceFacade sessionInstanceFacade;
    @EJB
    private SmsFacade smsFacade;
    @EJB
    StaffService staffBean;
    @EJB
    AgentReferenceBookFacade agentReferenceBookFacade;
    @EJB
    ChannelService channelService;
    @EJB
    private ChannelMoveService channelMoveService;
    @EJB
    BillService billService;
    /**
     * Controllers
     */
    @Inject
    ConfigOptionController configOptionController;
    @Inject
    PriceMatrixController priceMatrixController;
    @Inject
    private SessionController sessionController;
    @Inject
    private ChannelBillController channelCancelController;
    @Inject
    private ChannelReportController channelReportController;
    @Inject
    private ChannelSearchController channelSearchController;
    @Inject
    ServiceSessionLeaveController serviceSessionLeaveController;
    @Inject
    ChannelBillController channelBillController;
    @Inject
    DoctorSpecialityController doctorSpecialityController;
    @Inject
    ChannelStaffPaymentBillController channelStaffPaymentBillController;
    @Inject
    AgentReferenceBookController agentReferenceBookController;
    @Inject
    BillBeanController billBeanController;
    @Inject
    BillController billController;
    @Inject
    SessionInstanceController sessionInstanceController;
    @Inject
    ItemForItemController itemForItemController;
    @Inject
    AppointmentActivityController appointmentActivityController;
    @Inject
    SessionInstanceActivityController sessionInstanceActivityController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    private PaymentSchemeController paymentSchemeController;
    @Inject
    FinancialTransactionController financialTransactionController;
    @Inject
    ViewScopeDataTransferController viewScopeDataTransferController;
    @Inject
    WebUserController webUserController;
    @Inject
    OpdBillController opdBillController;
    @Inject
    ChannelScheduleController channelScheduleController;
    @Inject
    SecurityController securityController;
    @Inject
    StaffController staffController;
    @Inject
    EnumController enumController;
    @Inject
    DrawerController drawerController;
    /**
     * Properties
     */
    private Speciality speciality;
    private Staff staff;
    private Staff toStaff;
    private boolean foriegn;
    private PaymentScheme paymentScheme;
    private boolean settleSucessFully;
    private Bill printingBill;
    boolean activeCreditLimitPannel = false;
    private Date channelDay;

    private SessionInstance selectedSessionInstance;
    private List<ItemFee> selectedItemFees;
    private List<ItemFee> sessionFees;
    private List<ItemFee> addedItemFees;
    private BillSession selectedBillSession;
    private List<AppointmentActivity> selectedAppointmentActivities;

    private List<SessionInstance> sessionInstances;
    private List<SessionInstance> sessionInstancesFiltered;
    private List<SessionInstance> sortedSessionInstances;
    private List<SessionInstance> oldSessionInstancesFiltered;
    private String sessionInstanceFilter;
    private Date smsPreviousStartingTime;
    private List<BillSession> billSessions;
    private List<BillSession> temporaryBillSessions;
    private List<BillSession> allBillSessionsWithTemporaryBookings;

    private List releasedAppoinmentNumbers;
    private Long assignedReleasedAppoinmentNumber;

    private List<Staff> consultants;
    private List<BillSession> getSelectedBillSession;
    private boolean printPreview;
    private boolean printPreviewForSettle;
    private boolean printPreviewForReprintingAsOriginal;
    private boolean printPreviewForReprintingAsDuplicate;
    private boolean printPreviewForOnlineBill;
    private boolean printPreviewC;
    // Position of the "Change Patient" tab in manage_booking_by_date.xhtml; the tabs before it are always rendered
    private static final int CHANGE_PATIENT_TAB_INDEX = 5;
    private int manageBookingTabIndex;

    private double absentCount;
    private int serealNo;
    private Date fromDate;
    private Date toDate;
    private Boolean needToFillBillSessions;
    private Boolean needToFillBillSessionDetails;
    private Boolean needToFillSessionInstances;
    private Boolean needToFillSessionInstanceDetails;
    private boolean absent;

    private String comment;
    private String commentR;
    private Date sessionStartingDate;
    private String selectTextSpeciality = "";
    private String selectTextConsultant = "";
    private String selectTextSession = "";
    private ArrivalRecord arrivalRecord;
    private String errorText;
    private Integer selectedReserverdBookingNumber;
    private List<Integer> reservedBookingNumbers;
    private Patient patient;
    private PaymentMethod paymentMethod;
    private PaymentMethodData paymentMethodData;
    private AppointmentActivity appointmentActivity;
    private String quickSearchPhoneNumber;

    private ScheduleModel eventModel;
    boolean patientDetailsEditable;

    private Item itemToAddToBooking;
    private List<Item> itemsAvailableToAddToBooking;
    private List<Item> itemsAddedToBooking;
    private Institution institution;
    private String agentRefNo;
    private List<BillFee> listBillFees;

    private ChannelScheduleEvent event = new ChannelScheduleEvent();

    private Double feeTotalForSelectedBill;
    private Double feeDiscountForSelectedBill;
    private Double feeNetTotalForSelectedBill;
    private PaymentMethod cancelPaymentMethod;
    private PaymentMethod settlePaymentMethod;

    private PaymentMethod refundPaymentMethod;

    private Institution settleInstitution;
    private double refundableTotal = 0;
    private boolean disableRefund;
    private List<Patient> quickSearchPatientList;
    private double total;
    private List<Payment> payments;

    @Deprecated
    private ServiceSession selectedServiceSession;
    @Deprecated
    private BillSession managingBillSession;
    private String strTenderedValue;
    private double cashPaid;
    private double cashBalance = 0.0;
    private List<BillItem> additionalBillItems;

    private Institution referredByInstitution;
    private Doctor referredBy;
    private Institution collectingCentre;
    private double netPlusVat;
    private Institution creditCompany;
    private List<SessionInstance> sessionInstanceByDoctor;
    private Staff selectedConsultant;
    private SessionInstance selectedSessionInstanceForRechedule;
    private boolean reservedBooking;
    private BillItem selectedBillItem;
    private BillSession newBillSessionForSMS;

    private String encryptedBillSessionId;
    private String encryptedExpiary;

    private boolean listOngoing;
    private boolean listPending;
    private boolean listCancelled;
    private boolean listCompleted;
    private boolean listAll;
    private boolean sessionInstanceStartedEdited;

    boolean billingStarted = false;

    private List<Integer> serialnumbersBySelectedSessionInstance;

    //----------------------------------------------
    private Staff consultant;
    private ScheduleModel channelModel;
    private String serverTimeZone = ZoneId.systemDefault().toString();
    private List<ServiceSession> selectedServiceSessions;
    private ScheduleEvent<?> sEvent = new DefaultScheduleEvent<>();

    private List<BillFee> lstBillFees;

    public List<BillSession> getAllBillSessionsWithTemporaryBookings() {
        return allBillSessionsWithTemporaryBookings;
    }

    public void setAllBillSessionsWithTemporaryBookings(List<BillSession> allBillSessionsWithTemporaryBookings) {
        this.allBillSessionsWithTemporaryBookings = allBillSessionsWithTemporaryBookings;
    }

    public void makeNull() {
        consultant = null;
        speciality = null;
        channelModel = null;
    }

    public long getAssignedReleasedAppoinmentNumber() {
        if (assignedReleasedAppoinmentNumber == null) {

            assignedReleasedAppoinmentNumber = 0L;
        }
        return assignedReleasedAppoinmentNumber;
    }

    private List<PaymentMethod> paymentMethodsToChannelCancellation;

    public List<PaymentMethod> getPaymentMethodsToChannelCancellation() {
        PaymentMethod[] p = enumController.getPaymentMethodsForChannel();
        paymentMethodsToChannelCancellation = new ArrayList<>(Arrays.asList(p));

        if (selectedBillSession != null && selectedBillSession.getBill().getBillTypeAtomic() == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
            paymentMethodsToChannelCancellation.add(PaymentMethod.OnlineBookingAgent);
        }

        return paymentMethodsToChannelCancellation;
    }

    public void setPaymentMethodsToChannelCancellation(List<PaymentMethod> paymentMethodsToChannelCancellation) {
        this.paymentMethodsToChannelCancellation = paymentMethodsToChannelCancellation;
    }

    // <editor-fold defaultstate="collapsed" desc="Cancel and refund methods (#26378)">
    /**
     * Which action the lines of Multiple Payment Methods belong to. The Settle,
     * Cancel and Refund tabs share one set of lines. The lines of the tab
     * that was opened last are the live ones.
     */
    private enum SplitPurpose {
        NONE, CANCEL, REFUND
    }

    private SplitPurpose splitPurpose = SplitPurpose.NONE;
    private List<Payment> splitPaidPayments;
    private double lastSplitRefundTotal;

    /**
     * Online bookings keep their own cancel and refund rule (#26378).
     */
    public boolean isOnlineBookingSelected() {
        return selectedBillSession != null
                && selectedBillSession.getBill() != null
                && selectedBillSession.getBill().getBillTypeAtomic() == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT;
    }

    /**
     * True for a booking made on credit (Staff Credit, Credit, or On Call not
     * paid yet), by the payment method of the booking itself. A Staff Credit
     * booking made on the booking page has a paid bill (itself), so the paid
     * bill alone does not tell. It keeps the old cancel and refund lists and
     * flow. See MultiplePaymentSplitService.isCreditFlowBooking.
     */
    private boolean isCreditFlowBooking() {
        if (selectedBillSession == null || selectedBillSession.getBill() == null) {
            return false;
        }
        Bill b = selectedBillSession.getBill();
        Bill pb = b.getPaidBill();
        if (MultiplePaymentSplitService.isCreditFlowBooking(b.getPaymentMethod(), pb != null, pb != null ? pb.getPaymentMethod() : null)) {
            return true;
        }
        return (b.getBillType() == BillType.ChannelOnCall || b.getBillType() == BillType.ChannelStaff) && b.getPaidBill() == null;
    }

    /**
     * The bill that holds the payment of the selected booking.
     */
    private Bill paidBillOfSelectedBooking() {
        Bill b = selectedBillSession.getBill();
        return b.getPaidBill() != null ? b.getPaidBill() : b;
    }

    /**
     * What the old "Same As Billed Bill" item gave: the method of the paid bill,
     * or of the booking when it has no paid bill.
     */
    private PaymentMethod sameAsBilledMethod() {
        Bill b = selectedBillSession.getBill();
        return b.getPaidBill() != null ? b.getPaidBill().getPaymentMethod() : b.getPaymentMethod();
    }

    /**
     * The amount a whole-booking cancel returns: the net total of the paid bill.
     */
    public double getCancelAmount() {
        if (selectedBillSession == null || selectedBillSession.getBill() == null) {
            return 0;
        }
        return Math.abs(paidBillOfSelectedBooking().getNetTotal());
    }

    /**
     * The paid Payment rows of the selected booking (not the reversal rows).
     */
    private List<Payment> fetchPaidPaymentsOfSelectedBooking() {
        List<Payment> paid = new ArrayList<>();
        if (selectedBillSession == null || selectedBillSession.getBill() == null) {
            return paid;
        }
        List<Payment> all = billService.fetchBillPayments(paidBillOfSelectedBooking());
        if (all != null) {
            for (Payment p : all) {
                if (p.getPaidValue() > 0) {
                    paid.add(p);
                }
            }
        }
        return paid;
    }

    /**
     * The default method of a cancel or refund: the paid method, Multiple
     * Payment Methods for a booking paid by more than one method, or the method
     * of the bill when there are no Payment rows.
     */
    private PaymentMethod defaultMethodOfSelectedBooking(List<Payment> paid) {
        PaymentMethod m = MultiplePaymentSplitService.defaultMethodOfPayments(paid);
        if (m == null) {
            Bill paidBill = paidBillOfSelectedBooking();
            m = paidBill.getPaymentMethod() != null ? paidBill.getPaymentMethod() : selectedBillSession.getBill().getPaymentMethod();
        }
        return m;
    }

    public List<PaymentMethod> getChannelCancelMethods() {
        return channelCancelOrRefundMethods(true);
    }

    public List<PaymentMethod> getChannelRefundMethods() {
        return channelCancelOrRefundMethods(false);
    }

    /**
     * The methods a cashier can pick. No credit method is in the list. Only the
     * unpaid On Call or Staff cancel keeps its old list, with Staff Credit.
     * Multiple Payment Methods is in the list when the booking has payments.
     */
    private List<PaymentMethod> channelCancelOrRefundMethods(boolean cancel) {
        if (selectedBillSession == null || selectedBillSession.getBill() == null) {
            return new ArrayList<>(enumController.getPaymentMethodsForChannelRefundLines());
        }
        if (isCreditFlowBooking()) {
            // The old list, as before this change. On Call is not a refund method.
            List<PaymentMethod> old = new ArrayList<>(Arrays.asList(enumController.getPaymentMethodsForChannel()));
            if (!cancel) {
                old.remove(PaymentMethod.OnCall);
            } else if (sameAsBilledMethod() != null && !old.contains(sameAsBilledMethod())
                    && !isBalanceMethodNotReversedHere(sameAsBilledMethod())) {
                // As the old "Same As Billed Bill" item did. Patient Deposit and Staff Welfare are not added:
                // this page does not give the balance back (#26378)
                old.add(sameAsBilledMethod());
            }
            return old;
        }
        List<PaymentMethod> list = new ArrayList<>(enumController.getPaymentMethodsForChannelRefundLines());
        Bill bill = selectedBillSession.getBill();
        return MultiplePaymentSplitService.channelPaidMethods(list, bill.getPaymentMethod());
    }

    /**
     * True for Patient Deposit and Staff Welfare. The channel cancel and refund
     * code writes a negative Payment row but does not credit the deposit or the
     * welfare balance, so this page does not offer them.
     */
    private static boolean isBalanceMethodNotReversedHere(PaymentMethod method) {
        return method == PaymentMethod.PatientDeposit || method == PaymentMethod.Staff_Welfare;
    }

    /**
     * The method when the channel code can reverse it, otherwise null, so the
     * cashier must choose. A paid Patient Deposit, Staff Welfare, Credit and the
     * like are not defaults: no code gives the balance back.
     */
    private PaymentMethod allowedOrNull(PaymentMethod method, boolean cancel) {
        return method != null && channelCancelOrRefundMethods(cancel).contains(method) ? method : null;
    }

    /**
     * Refuses a single cancel or refund method the channel code cannot reverse.
     *
     * @return an error message, or null when the method is allowed or empty
     */
    private String methodNotAllowedError(PaymentMethod method, boolean cancel) {
        if (method == null || channelCancelOrRefundMethods(cancel).contains(method)) {
            return null;
        }
        if (isBalanceMethodNotReversedHere(method)) {
            return "The " + method.getLabel() + " balance is not given back on this page. Select another method.";
        }
        return "The payment method " + method.getLabel() + " cannot be used to " + (cancel ? "cancel" : "refund")
                + " this booking. Select another method.";
    }

    public static final String CONFIG_DEFAULT_CASH_FOR_CANCEL_AND_REFUND = "Channel - Default Cash as Cancellation and Refund Payment Method";

    /**
     * True when the Cancel and Refund tabs must open with Cash, not the paid
     * method (#26833). Off by default: the paid method stays the default. An
     * agent booking keeps the Agent default, so the agent balance is given back.
     */
    private boolean isDefaultCashForCancelAndRefund() {
        if (sameAsBilledMethod() == PaymentMethod.Agent) {
            return false;
        }
        return configOptionApplicationController.getBooleanValueByKey(CONFIG_DEFAULT_CASH_FOR_CANCEL_AND_REFUND, false);
    }

    private void clearSplitLines() {
        getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().clear();
    }

    private void fillSplitLines(List<Payment> paid, double amount) {
        clearSplitLines();
        getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()
                .addAll(MultiplePaymentSplitService.refundLinesFromPayments(paid, amount, selectedBillSession.getBill().getPatient(),
                        enumController.getPaymentMethodsForChannelRefundLines()));
    }

    /**
     * Sets the Cancel tab to the paid method or methods. The cashier may change
     * them. Does nothing for an online booking or a finished booking.
     */
    public void applyCancelDefaults() {
        if (selectedBillSession == null || selectedBillSession.getBill() == null || isOnlineBookingSelected()
                || selectedBillSession.getBill().isCancelled() || selectedBillSession.getBill().isRefunded()) {
            return;
        }
        clearSplitLines();
        splitPurpose = SplitPurpose.CANCEL;
        if (isCreditFlowBooking()) {
            // Same as the old "Same As Billed Bill": the method of the booking
            cancelPaymentMethod = allowedOrNull(sameAsBilledMethod(), true);
            return;
        }
        splitPaidPayments = fetchPaidPaymentsOfSelectedBooking();
        if (isDefaultCashForCancelAndRefund() && allowedOrNull(PaymentMethod.Cash, true) != null) {
            // The hospital pays the money back in cash (#26833). Without Cash, the paid method stays the default.
            cancelPaymentMethod = PaymentMethod.Cash;
            return;
        }
        cancelPaymentMethod = allowedOrNull(defaultMethodOfSelectedBooking(splitPaidPayments), true);
        if (cancelPaymentMethod == PaymentMethod.MultiplePaymentMethods) {
            fillSplitLines(splitPaidPayments, getCancelAmount());
        }
    }

    /**
     * Sets the Refund tab to the paid method or methods, with the lines by the
     * share of each paid method. The cashier may change them.
     */
    public void applyRefundDefaults() {
        if (selectedBillSession == null || selectedBillSession.getBill() == null || isOnlineBookingSelected()
                || selectedBillSession.getBill().isCancelled() || selectedBillSession.getBill().isRefunded()) {
            return;
        }
        clearSplitLines();
        splitPurpose = SplitPurpose.REFUND;
        calRefundTotal();
        lastSplitRefundTotal = refundableTotal;
        if (isCreditFlowBooking()) {
            // The old flow had no default: the cashier chooses
            refundPaymentMethod = null;
            return;
        }
        splitPaidPayments = fetchPaidPaymentsOfSelectedBooking();
        if (isDefaultCashForCancelAndRefund() && allowedOrNull(PaymentMethod.Cash, false) != null) {
            // The hospital pays the money back in cash (#26833). Without Cash, the paid method stays the default.
            refundPaymentMethod = PaymentMethod.Cash;
            return;
        }
        // On Call and the methods the code cannot reverse are not defaults: the cashier chooses
        refundPaymentMethod = allowedOrNull(defaultMethodOfSelectedBooking(splitPaidPayments), false);
        if (refundPaymentMethod == PaymentMethod.MultiplePaymentMethods) {
            fillSplitLines(splitPaidPayments, refundableTotal);
        }
    }

    /**
     * The cashier picked a cancel method. Multiple Payment Methods gets the
     * paid methods as its lines.
     */
    public void onCancelMethodChange() {
        splitPurpose = SplitPurpose.CANCEL;
        if (cancelPaymentMethod == PaymentMethod.MultiplePaymentMethods) {
            if (splitPaidPayments == null) {
                splitPaidPayments = fetchPaidPaymentsOfSelectedBooking();
            }
            fillSplitLines(splitPaidPayments, getCancelAmount());
        } else {
            clearSplitLines();
        }
    }

    /**
     * The cashier picked a refund method. Multiple Payment Methods gets the paid
     * methods as its lines, by share.
     */
    public void onRefundMethodChange() {
        splitPurpose = SplitPurpose.REFUND;
        calRefundTotal();
        lastSplitRefundTotal = refundableTotal;
        if (refundPaymentMethod == PaymentMethod.MultiplePaymentMethods) {
            if (splitPaidPayments == null) {
                splitPaidPayments = fetchPaidPaymentsOfSelectedBooking();
            }
            fillSplitLines(splitPaidPayments, refundableTotal);
        } else {
            clearSplitLines();
        }
    }

    /**
     * The Cancel or Refund tab opens: load the default method. Other tabs drop
     * the lines of a cancel or refund.
     */
    public void onManageTabChange(TabChangeEvent event) {
        if (event == null || event.getTab() == null) {
            return;
        }
        String tabId = event.getTab().getId();
        if ("cancel".equals(tabId)) {
            applyCancelDefaults();
        } else if ("refund".equals(tabId)) {
            applyRefundDefaults();
        } else if (splitPurpose != SplitPurpose.NONE) {
            clearSplitLines();
            splitPurpose = SplitPurpose.NONE;
        }
    }

    public boolean isCancelSplitActive() {
        return splitPurpose == SplitPurpose.CANCEL
                && cancelPaymentMethod == PaymentMethod.MultiplePaymentMethods
                && !isOnlineBookingSelected();
    }

    public boolean isRefundSplitActive() {
        return splitPurpose == SplitPurpose.REFUND
                && refundPaymentMethod == PaymentMethod.MultiplePaymentMethods
                && !isOnlineBookingSelected();
    }

    /**
     * The fee values of the refund changed: the lines follow the paid shares
     * again. A change of a line by the cashier is kept while the total stays.
     */
    private void recalculateRefundSplit() {
        if (!isRefundSplitActive() || selectedBillSession == null) {
            return;
        }
        if (Math.abs(refundableTotal - lastSplitRefundTotal) < 0.005) {
            return;
        }
        lastSplitRefundTotal = refundableTotal;
        if (splitPaidPayments == null) {
            splitPaidPayments = fetchPaidPaymentsOfSelectedBooking();
        }
        fillSplitLines(splitPaidPayments, refundableTotal);
    }

    private double splitLinesTotal() {
        double sum = 0;
        for (ComponentDetail cd : getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
            sum += Math.abs(MultiplePaymentSplitService.lineAmount(cd));
        }
        return sum;
    }

    /**
     * The check of the lines of a Multiple Payment Methods cancel or refund.
     *
     * @return an error message, or null when the lines are valid
     */
    private String splitLinesError(SplitPurpose purpose, double amount) {
        if (splitPurpose != purpose) {
            return "Open the " + (purpose == SplitPurpose.CANCEL ? "Cancel" : "Refund") + " tab again to load the payment lines.";
        }
        String error = MultiplePaymentSplitService.refundComponentsError(
                getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails(), amount,
                enumController.getPaymentMethodsForChannelRefundLines());
        // The check words are for a refund; a cancel says cancel
        return error != null && purpose == SplitPurpose.CANCEL ? error.replace("refund", "cancel") : error;
    }

    /**
     * Checks the drawer for each Cash and Card line of a Multiple Payment
     * Methods cancel or refund.
     *
     * @return an error message, or null when the drawer holds enough
     */
    private String splitDrawerError() {
        if (!configOptionApplicationController.getBooleanValueByKey("Enable Drawer Manegment", true)) {
            return null;
        }
        long cash = 0;
        long card = 0;
        for (ComponentDetail cd : getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
            if (cd.getPaymentMethod() == PaymentMethod.Cash) {
                cash += toCents(MultiplePaymentSplitService.lineAmount(cd));
            } else if (cd.getPaymentMethod() == PaymentMethod.Card) {
                card += toCents(MultiplePaymentSplitService.lineAmount(cd));
            }
        }
        if (cash > 0 && !MultiplePaymentSplitService.drawerCovers(financialTransactionController.getLoggedUserDrawer().getCashInHandValue(), cash / 100.0)) {
            return "Not enough cash in your drawer to make this payment";
        }
        if (card > 0 && !MultiplePaymentSplitService.drawerCovers(financialTransactionController.getLoggedUserDrawer().getCardInHandValue(), card / 100.0)) {
            return "Not enough card value in your drawer to make this payment";
        }
        return null;
    }

    /**
     * An amount in whole cents (absolute value), so drawer checks do not fail on
     * binary rounding, for example 0.10 + 0.20 against 0.30.
     */
    private static long toCents(double amount) {
        return Math.round(Math.abs(amount) * 100);
    }

    /**
     * Writes the Payment rows of a refund bill and moves the drawer once for
     * the whole list. An online booking keeps its single Payment row.
     */
    private void createRefundPaymentsAndUpdateDrawer(Bill refundBill, PaymentMethod method) {
        if (method == null) {
            method = refundPaymentMethod;
        }
        if (method == null) {
            JsfUtil.addErrorMessage("Select a payment method for the refund.");
            return;
        }
        if (isOnlineBookingSelected()) {
            Payment p = createPaymentForCancellationsAndRefunds(refundBill, method);
            if (refundPaymentMethod != PaymentMethod.Agent) {
                drawerController.updateDrawerForOuts(p);
            }
            return;
        }
        List<Payment> payments = channelService.createPaymentForChannelAppoinmentCancellation(refundBill, method, getPaymentMethodData(), getSessionController());
        if (refundPaymentMethod != PaymentMethod.Agent) {
            drawerController.updateDrawerForOuts(payments);
        }
    }
    // </editor-fold>

    public void setAssignedReleasedAppoinmentNumber(long assignedReleasedAppoinmentNumber) {
        this.assignedReleasedAppoinmentNumber = assignedReleasedAppoinmentNumber;
    }

    public List<BillSession> getTemporaryBillSessions() {
        return temporaryBillSessions;
    }

    public void setTemporaryBillSessions(List<BillSession> temporaryBillSessions) {
        this.temporaryBillSessions = temporaryBillSessions;
    }

    public String checkBillClass(Bill bill) {
        if (bill instanceof CancelledBill) {
            return "CancelBill";
        } else if (bill instanceof RefundBill) {
            return "RefundBill";
        } else if (bill instanceof BilledBill) {
            return "BilledBill";
        } else {
            return "";
        }
    }

    public boolean isAbsent() {
        if (selectedBillSession != null) {
            return selectedBillSession.isAbsent();
        }
        return absent;
    }

    public void setAbsent(boolean absent) {
        this.absent = absent;
    }

    public void loadBillSessions() {
        fillBillSessions();
        fillTemporaryBillSessions();
        allBillSessionsWithTemporaryBookings = Stream.concat(billSessions.stream(), temporaryBillSessions.stream())
                .collect(Collectors.toList());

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

    public List getReleasedAppoinmentNumbers() {
        long nextNumber = 1L;

        List releasedNumberList = new ArrayList();

        if (selectedSessionInstance == null) {
            return releasedNumberList;
        }

        if (selectedSessionInstance.getNextAvailableAppointmentNumber() != null) {
            nextNumber = selectedSessionInstance.getNextAvailableAppointmentNumber();
        }

        loadBillSessions();

        List<Integer> reservedSerialNumbers = allBillSessionsWithTemporaryBookings.stream()
                .map(BillSession::getSerialNo)
                .collect(Collectors.toList());

        for (int i = 1; i < nextNumber; ++i) {
            boolean isAssign = false;
            for (Integer number : reservedSerialNumbers) {
                if (i == number) {
                    isAssign = true;

                }
            }

            if (!isAssign) {
                releasedNumberList.add(i);
            }
        }
        releasedAppoinmentNumbers = releasedNumberList;
        return releasedAppoinmentNumbers;
    }

    public String navigateToScheduleCalendarFromMenu() {
        makeNull();
        return "/channel/schedule_calendar?faces-redirect=true";
    }

    public List<Staff> specialityStaff() {
        consultants = staffController.getSpecialityStaff(speciality);
        return consultants;
    }

    public void findSessionsForCalendar() {
        findSessions();
    }

    /**
     * @param selectEvent
     */
    public void onEventSelectCal(SelectEvent<ScheduleEvent<?>> selectEvent) {
        sEvent = selectEvent.getObject();
        if (sEvent != null && sEvent.getData() instanceof SessionInstance) {
            selectedSessionInstance = (SessionInstance) sEvent.getData();
        } else {
            selectedSessionInstance = null;
        }
    }

    public void onDateSelect(SelectEvent<LocalDateTime> selectEvent) {
        sEvent = null;
        selectedSessionInstance = null;
        event = (ChannelScheduleEvent) DefaultScheduleEvent.builder()
                .startDate(selectEvent.getObject())
                .endDate(selectEvent.getObject().plusHours(1))
                .build();
    }

    public void onEventMove(ScheduleEntryMoveEvent event) {
        FacesMessage message = new FacesMessage(FacesMessage.SEVERITY_INFO, "Event moved",
                "Delta:" + event.getDeltaAsDuration());

        addMessage(message);
    }

    public void onEventResize(ScheduleEntryResizeEvent event) {
        FacesMessage message = new FacesMessage(FacesMessage.SEVERITY_INFO, "Event resized",
                "Start-Delta:" + event.getDeltaStartAsDuration() + ", End-Delta: " + event.getDeltaEndAsDuration());

        addMessage(message);
    }

    private void addMessage(FacesMessage message) {
        FacesContext.getCurrentInstance().addMessage(null, message);
    }

    public void findSessions() {
        if (getSpeciality() == null) {
            JsfUtil.addErrorMessage("Please Select the Speciality.");
            return;
        }
        sessionInstances = new ArrayList<>();
        selectedServiceSessions = new ArrayList<>();
        String jpql;
        Map params = new HashMap();

        jpql = "Select s From ServiceSession s "
                + " where s.retired=false "
                + " and s.originatingSession is null"
                + " and type(s)=:class "
                + " and s.staff.speciality=:speciality";

        params.put("speciality", getSpeciality());

        params
                .put("class", ServiceSession.class
                );

        if (consultant != null) {
            jpql += " and s.staff=:staff ";
            params.put("staff", getConsultant());
        }

        boolean listChannelSessionsForLoggedDepartmentOnly = configOptionApplicationController.getBooleanValueByKey("List Channel Sessions For Logged Department Only", false);
        boolean listChannelSessionsForLoggedInstitutionOnly = configOptionApplicationController.getBooleanValueByKey("List Channel Sessions For Logged Institution Only", false);
        if (listChannelSessionsForLoggedDepartmentOnly) {
            jpql += " and s.department=:dept ";
            params.put("dept", sessionController.getDepartment());
        }
        if (listChannelSessionsForLoggedInstitutionOnly) {
            jpql += " and s.institution=:ins ";
            params.put("ins", sessionController.getInstitution());
        }
        jpql += " order by s.sessionWeekday";
        selectedServiceSessions = getServiceSessionFacade().findByJpql(jpql, params);
        calculateFee(selectedServiceSessions, channelBillController.getPaymentMethod());

        try {
            sessionInstances = getChannelBean().generateSesionInstancesFromServiceSessions(selectedServiceSessions);
        } catch (Exception e) {
        }
        generateChaneelSessionEvents(sessionInstances);
    }

    public void generateChaneelSessionEvents(List<SessionInstance> lsi) {
        channelModel = new DefaultScheduleModel();
        for (SessionInstance si : lsi) {

            Calendar sdt = Calendar.getInstance();
            sdt.setTime(si.getSessionDate());

            Calendar st = Calendar.getInstance();
            st.setTime(si.getStartingTime());

            sdt.set(Calendar.HOUR, st.get(Calendar.HOUR));
            sdt.set(Calendar.MINUTE, st.get(Calendar.MINUTE));

            Calendar edt = Calendar.getInstance();
            sdt.setTime(si.getSessionDate());

            Calendar et = Calendar.getInstance();
            st.setTime(si.getStartingTime());

            edt.set(Calendar.HOUR, et.get(Calendar.HOUR));
            edt.set(Calendar.MINUTE, et.get(Calendar.MINUTE));

            DefaultScheduleEvent event = new DefaultScheduleEvent<SessionInstance>().builder()
                    .title(si.getName() + " - " + si.getStaff().getPerson().getName())
                    .borderColor("#27AE60")
                    .backgroundColor("#BDE8CA")
                    .startDate(CommonFunctions.convertDateToLocalDateTime(sdt.getTime()))
                    .endDate(CommonFunctions.convertDateToLocalDateTime(edt.getTime()))
                    .data(si)
                    .build();

            channelModel.addEvent(event);
        }
    }

    //----------------------------------------------
    public void sessionReschedule() {
        if (getSelectedSessionInstanceForRechedule() == null) {
            JsfUtil.addErrorMessage("Pleace Select Session For Rechedule");
            return;
        }

        if (selectedBillSession == null) {
            JsfUtil.addErrorMessage("Bill session is not valid !");
            return;
        }

        // An online (eChannelling) booking is refunded later from its paid bill, so the totals must match whatever the key says.
        boolean onlineOrigin = BillSession.onlineOriginBill(selectedBillSession) != null;
        String totalMismatch = (onlineOrigin || configOptionApplicationController.getBooleanValueByKey(BookingController.RESCHEDULE_TOTAL_CHECK_KEY, true))
                ? BookingController.rescheduleTotalMismatchMessage(selectedBillSession, getSelectedSessionInstanceForRechedule())
                : null;
        if (totalMismatch != null) {
            JsfUtil.addErrorMessage(totalMismatch);
            return;
        }

        if (getSelectedSessionInstanceForRechedule().getMaxNo() != 0 && configOptionApplicationController.getBooleanValueByKey("Limited appoinments session can't get appoinement more than max amount.")) {
            if (getSelectedSessionInstanceForRechedule().getBookedPatientCount() != null) {
                int maxNo = getSelectedSessionInstanceForRechedule().getMaxNo();
                long bookedPatientCount = getSelectedSessionInstanceForRechedule().getBookedPatientCount();
                long reservedNumberCount = getSelectedSessionInstanceForRechedule().getReservedBookingCount() != null ? getSelectedSessionInstanceForRechedule().getReservedBookingCount() : 0L;
                long totalPatientCount;

                // if (maxNo <= bookedPatientCount) {
                //     JsfUtil.addErrorMessage("Cannot reschedule the selected session: The session has reached its maximum booking capacity.");
                //     return;

                // }

                List<Integer> reservedNumbers = CommonFunctions.convertStringToIntegerList(getSelectedSessionInstanceForRechedule().getReserveNumbers());
                bookedPatientCount = bookedPatientCount + reservedNumbers.size() - reservedNumberCount;

                if (getSelectedSessionInstanceForRechedule().getCancelPatientCount() != null) {
                    long canceledPatientCount = getSelectedSessionInstanceForRechedule().getCancelPatientCount();
                    totalPatientCount = bookedPatientCount - canceledPatientCount;
                } else {
                    totalPatientCount = bookedPatientCount;
                }
                if (maxNo <= totalPatientCount) {
                    JsfUtil.addErrorMessage("Cannot reschedule the selected session: The session has reached its maximum booking capacity.");
                    return;
                }
            }
        }

        if (selectedBillSession.getBill().isCancelled()) {
            JsfUtil.addErrorMessage("Cannot reschedule: This bill session has been cancelled.");
            return;
        }

        if (selectedBillSession.isRecheduledSession()) {
            JsfUtil.addErrorMessage("Cannot reschedule: This bill session has been Alrady Recheduled To Another Session !");
            return;
        }

        // Re-read the booking just before the first write: an eChannelling cancel through the
        // API (or another user) may have cancelled or moved it after this page loaded it.
        if (ChannelRescheduleRules.changedSinceLoaded(selectedBillSession,
                getBillFacade().findWithoutCache(selectedBillSession.getBill().getId()),
                getBillSessionFacade().findWithoutCache(selectedBillSession.getId()))) {
            JsfUtil.addErrorMessage("This booking was changed or cancelled. Open it again.");
            return;
        }

        if (selectedBillSession.getRescheduledFromBillSession() == null) {    // TODO: can remove after ReferenceBillSession is deprecated
            if (!moveUnderLock(selectedBillSession, getSelectedSessionInstanceForRechedule())) {
                return;
            }
            JsfUtil.addSuccessMessage("Reschedule Successfully");
            sendSmsOnChannelBookingReschedule();
        } else {
            JsfUtil.addErrorMessage("Cannot reschedule the selected session: This appointment has already been rescheduled.");
        }

    }

    public void sendSmsOnChannelBookingReschedule() {
        if (selectedBillSession == null) {
            return;
        }
        if (selectedBillSession.getBill() == null) {
            return;
        }
        // An eChannelling booking has no patient record; its phone number is on the online booking.
        String smsNumber = ChannelRescheduleRules.smsNumber(ChannelRescheduleRules.contactBill(selectedBillSession));
        if (smsNumber == null) {
            return;
        }
        if (getSelectedSessionInstanceForRechedule() == null) {
            return;
        }
        Sms e = new Sms();
        e.setCreatedAt(new Date());
        e.setCreater(sessionController.getLoggedUser());
        e.setBill(selectedBillSession.getBill());
        e.setReceipientNumber(smsNumber);
        e.setSendingMessage(createChanelBookingRescheduleSms(selectedBillSession.getBill(), newBillSessionForSMS));
        e.setDepartment(getSessionController().getLoggedUser().getDepartment());
        e.setInstitution(getSessionController().getLoggedUser().getInstitution());
        e.setPending(false);
        e.setSmsType(MessageType.ChannelPatientReschedule);
        getSmsFacade().create(e);
        Boolean sent = smsManager.sendSms(e);
        e.setSentSuccessfully(sent);
        getSmsFacade().edit(e);

//        JsfUtil.addSuccessMessage("SMS Sent to all Patients.");
    }

    private String createChanelBookingRescheduleSms(Bill b, BillSession s) {
//        String template = sessionController.getDepartmentPreference().getSmsTemplateForChannelBooking();
        String template = configOptionController.getLongTextValueByKey("Template for SMS sent on Booking Rescheduled", OptionScope.APPLICATION, null, null, null);
        if (template == null || template.isEmpty()) {
            template = "Dear {patient_name}, Your appointment No. {serial_no} with {doctor} is rescheduled to appointment No. {new_serial_no} with {new_doctor} on {new_appointment_date} at {new_appointment_time} . {ins_name}";
        }
        return createSmsForChannelBookingReschedule(b, s, template);
    }

    /**
     * Creates the reschedule bill and bill session. Returns false, with a message and
     * before any write, when the reschedule cannot be done.
     */
    private boolean createBillSessionForReschedule(Bill lockedBill, BillSession bs, SessionInstance si, String deptId) {
        BillSession newBillSession = new BillSession();
        if (bs == null) {
            return false;
        }
        if (si == null) {
            return false;
        }
        // Checks that can refuse run before the first write, so a refusal leaves no orphan bills.
        if (reservedBooking && CommonFunctions.convertStringToIntegerList(getSelectedSessionInstance().getOriginatingSession().getReserveNumbers()).isEmpty()) {
            JsfUtil.addErrorMessage("No Reserved Numbers FInd !");
            return false;
        }

        Bill printingBill = createBillForChannelReshedule(lockedBill, bs, deptId);
        if (printingBill == null) {
            JsfUtil.addErrorMessage("Cannot reschedule: no bill number for this department.");
            return false;
        }
        // The session item was created with the bill; it is reused so the bill holds one session item.
        BillItem savingBillItem = printingBill.getBillItems().get(0);
        if (printingBill.getBillType() == BillType.ChannelResheduleWithPayment) {
            List<Payment> p = createPayment(printingBill, paymentMethod);
            printingBill.getPayments().addAll(p);
            // The drawer is updated after the move has committed (drawer save flushes and clears the
            // persistence context, which must not happen inside the move transaction) (#27187).
            reschedulePaymentsForDrawer = p;
        }

        newBillSession.copy(bs);
        newBillSession.setBill(printingBill);
        newBillSession.setBillItem(savingBillItem);
        newBillSession.setRescheduledFromBillSession(bs);
        newBillSession.setCreatedAt(new Date());
        newBillSession.setCreater(getSessionController().getLoggedUser());
        newBillSession.setSessionInstance(getSelectedSessionInstanceForRechedule());
        newBillSession.setSessionDate(getSelectedSessionInstanceForRechedule().getSessionDate());
        newBillSession.setSessionTime(getSelectedSessionInstanceForRechedule().getSessionTime());
        newBillSession.setStaff(getSelectedSessionInstanceForRechedule().getStaff());
        newBillSession.setSerialNo(0);

        newBillSession.setPaidBillSession(bs.getPaidBillSession());

        getBillSessionFacade().create(newBillSession);

        printingBill.setSingleBillSession(newBillSession);
        printingBill.setSingleBillItem(savingBillItem);
        printingBill.getSingleBillItem().setItem(savingBillItem.getItem());

        newBillSession.setBill(printingBill);

        PriceMatrix priceMatrix;

        // Fees follow the booking being moved (its payment method, scheme and foreign status), not the page values.
        PaymentMethod feePaymentMethod = ChannelRescheduleRules.feePaymentMethod(lockedBill, paymentMethod);
        priceMatrix = priceMatrixController.fetchChannellingMemberShipDiscount(feePaymentMethod, ChannelRescheduleRules.feePaymentScheme(bs, paymentScheme), getSelectedSessionInstanceForRechedule().getOriginatingSession().getCategory());

        ArrayList<BillFee> savingBillFees = new ArrayList<>();

        List<BillFee> savingBillFeesFromSession = createBillFeeForSessions(printingBill, savingBillItem, true, priceMatrix,
                feePaymentMethod, ChannelRescheduleRules.foreignFees(lockedBill, foriegn), ChannelRescheduleRules.agency(lockedBill, institution));

        if (savingBillFeesFromSession != null) {
            savingBillFees.addAll(savingBillFeesFromSession);
            savingBillItem.getBillFees().addAll(savingBillFeesFromSession);
        }

        Map<Long, BillItem> billItemsByItem = new HashMap<>();

        for (BillFee originalBillFee : lockedBill.getBillFees()) {
            BillItem originalBillItem = originalBillFee.getBillItem();
            if (originalBillItem.getItem() instanceof ServiceSession) {
                continue;  // do not create. it's created above
            }

            if (!billItemsByItem.containsKey(originalBillItem.getId())) {
                BillItem bi = new BillItem();
                bi.copy(originalBillItem);
                bi.setBill(printingBill);
                bi.setSessionDate(si.getSessionAt());
                bi.setBillSession(newBillSession);
                bi.setBillFees(new ArrayList<>());
                getBillItemFacade().create(bi);
                billItemsByItem.put(originalBillItem.getId(), bi);
            }

            BillItem newBillItem = billItemsByItem.get(originalBillItem.getId());
            BillFee bf = new BillFee();
            bf.copy(originalBillFee);
            bf.setBillItem(newBillItem);
            bf.setBill(printingBill);
            getBillFeeFacade().create(bf);
            savingBillFees.add(bf);

            newBillItem.getBillFees().add(bf);
            getBillItemFacade().edit(newBillItem);
        }
        printingBill.getBillItems().addAll(billItemsByItem.values());

        savingBillItem.setHospitalFee(billBeanController.calFeeValue(FeeType.OwnInstitution, savingBillItem));
        savingBillItem.setStaffFee(billBeanController.calFeeValue(FeeType.Staff, savingBillItem));
        savingBillItem.setBillSession(newBillSession);
        getBillItemFacade().edit(savingBillItem);
        printingBill.setHospitalFee(billBeanController.calFeeValue(FeeType.OwnInstitution, printingBill));
        printingBill.setStaffFee(billBeanController.calFeeValue(FeeType.Staff, printingBill));
        printingBill.setSingleBillItem(savingBillItem);
        printingBill.setSingleBillSession(newBillSession);
        printingBill.setBillFees(savingBillFees);

        calculateBillTotalsFromBillFees(printingBill, savingBillFees);

        List<Integer> lastSessionReservedNumbers = CommonFunctions.convertStringToIntegerList(getSelectedSessionInstance().getOriginatingSession().getReserveNumbers());
        List<Integer> reservedNumbers = CommonFunctions.convertStringToIntegerList(getSelectedSessionInstanceForRechedule().getOriginatingSession().getReserveNumbers());

        { // the session-booking lock is held by moveUnderLock until the move has committed (#27187)
            Integer count = null;
            boolean reservedSession;

            if (reservedBooking) {
                if (lastSessionReservedNumbers.isEmpty()) {
                    JsfUtil.addErrorMessage("No Reserved Numbers FInd !");
                    return false;
                }
                for (Integer rn : lastSessionReservedNumbers) {
    //                System.out.println("rn = " + rn);
                    if (bs.getSerialNo() == rn) {
                        count = serviceSessionBean.getNextAvailableReservedNumber(getSelectedSessionInstanceForRechedule(), reservedNumbers, selectedReserverdBookingNumber);
                        if (count == null) {
                            count = serviceSessionBean.getNextNonReservedSerialNumber(getSelectedSessionInstanceForRechedule(), reservedNumbers);
                            JsfUtil.addErrorMessage("No reserved numbers available. Normal number is given");
                        }
                    }
                }

            } else {
                count = serviceSessionBean.getNextNonReservedSerialNumber(getSelectedSessionInstanceForRechedule(), reservedNumbers);
            }
            if (count != null) {
                newBillSession.setSerialNo(count);
    //            System.out.println("count = " + count);
            } else {
                newBillSession.setSerialNo(1);
    //            System.out.println("count serial number= " + bs.getSerialNo());
            }
            getBillSessionFacade().edit(newBillSession);
        }
        bs.setRecheduledSession(true);
        bs.setRescheduledToBillSession(newBillSession);
        getBillSessionFacade().edit(bs);
        newBillSessionForSMS = newBillSession;
//        System.out.println("newBillSessionForSMS = " + newBillSessionForSMS);
//        printingBill.setSingleBillSession(newBillSession);
        billFacade.edit(printingBill);
//        for (BillItem bi : printingBill.getBillItems()) {
//            bi.setBillSession(newBillSession);
//            billItemFacade.edit(bi);
//        }
        return true;
    }

    // The bill type that decides which bill-number counter a reschedule bill uses (see createBillForChannelReshedule).
    private static BillType rescheduleNumberBillType(Bill source) {
        if (source == null || source.getPaymentMethod() == null) {
            return BillType.ChannelCash;
        }
        switch (source.getPaymentMethod()) {
            case OnCall:
                return BillType.ChannelOnCall;
            case Staff:
                return BillType.ChannelStaff;
            default:
                return BillType.ChannelCash;
        }
    }

    /**
     * Moves the booking in one transaction under a row lock on the old booking. It is read again
     * under the lock and refused when it is already moved. The page copy is never saved; it only
     * shows the result. The counts are recounted after the commit.
     */
    private List<Payment> reschedulePaymentsForDrawer;

    private boolean moveUnderLock(BillSession selected, SessionInstance si) {
        boolean done;
        // Lock order, same on every path: session-booking lock, then the bill number (its own commit),
        // then the move transaction: booking Bill row, then BillSession row. The session-booking lock
        // is released only after the move has committed, so two moves cannot get the same serial number (#27187).
        reschedulePaymentsForDrawer = null;
        try (SessionBookingLock.Hold hold = SessionBookingLock.acquire(si)) {
            BillType numberType = rescheduleNumberBillType(selected.getBill());
            Bill probe = new BilledBill();
            probe.setBillType(numberType);
            String deptId = generateBillNumberDeptId(probe);
            if (deptId == null || deptId.isEmpty()) {
                JsfUtil.addErrorMessage("Cannot reschedule: no bill number for this department.");
                return false;
            }
            done = channelMoveService.moveOnce(selected.getId(), (lockedBill, fresh) -> {
                // The payment method may have changed since the page loaded it, so the counter would be another one.
                if (rescheduleNumberBillType(lockedBill) != numberType) {
                    throw new ChannelMoveRefusedException(ChannelMoveService.MOVED_MESSAGE);
                }
                return createBillSessionForReschedule(lockedBill, fresh, si, deptId);
            });
        } catch (ChannelMoveRefusedException e) {
            JsfUtil.addErrorMessage(e.getMessage());
            return false;
        }
        if (!done) {
            return false;
        }
        // The move is committed here; the session-booking lock is released. Update the drawer now.
        List<Payment> drawerPayments = reschedulePaymentsForDrawer;
        reschedulePaymentsForDrawer = null;
        if (drawerPayments != null) {
            drawerController.updateDrawerForIns(drawerPayments);
        }
        selected.setRecheduledSession(true);
        selected.setRescheduledToBillSession(newBillSessionForSMS);
        recountSessionsAfterMove(selected.getSessionInstance(), si);
        return true;
    }

    // After a move the list must show the right P and B at once, with no open of the session (#27090).
    // Each session has its own try, so a failed recount never undoes or hides the completed move.
    private void recountSessionsAfterMove(SessionInstance oldSession, SessionInstance newSession) {
        for (SessionInstance copy : ChannelBookingCountRules.sessionsToRecount(oldSession, newSession)) {
            try {
                SessionInstance fresh = channelService.recountSessionAfterMove(copy);
                ChannelBookingCountRules.copyCounts(fresh, copy);
                // every copy of this session that the page holds gets the new counts, so no stale copy is saved later
                List<List<SessionInstance>> pageLists = Arrays.asList(sessionInstances, sessionInstancesFiltered,
                        sortedSessionInstances, oldSessionInstancesFiltered, sessionInstanceByDoctor);
                List<SessionInstance> pageCopies = new ArrayList<>();
                pageCopies.add(selectedSessionInstance);
                for (List<SessionInstance> l : pageLists) {
                    if (l != null) {
                        pageCopies.addAll(l);
                    }
                }
                for (SessionInstance other : pageCopies) {
                    if (other != null && copy.getId() != null && copy.getId().equals(other.getId())) {
                        ChannelBookingCountRules.copyCounts(fresh, other);
                    }
                }
            } catch (RuntimeException e) {
                java.util.logging.Logger.getLogger(getClass().getName()).log(java.util.logging.Level.SEVERE,
                        "Recount of a session after a reschedule failed; the reschedule is complete (#27090)", e);
            }
        }
    }

    private Bill createBillForChannelReshedule(Bill lockedBill, BillSession bs, String deptId) {
        Bill bill = new BilledBill();
        List<BillItem> billItems = new ArrayList<>();
        bill.setBillItems(billItems);
        bill.setStaff(getSelectedSessionInstanceForRechedule().getOriginatingSession().getStaff());
        bill.setToStaff(toStaff);
        bill.setAppointmentAt(getSelectedSessionInstanceForRechedule().getSessionDate());
        bill.setTotal(getSelectedSessionInstanceForRechedule().getOriginatingSession().getTotal());
        bill.setNetTotal(getSelectedSessionInstanceForRechedule().getOriginatingSession().getTotal());
        bill.setPaymentMethod(lockedBill.getPaymentMethod());
        bill.setPatient(lockedBill.getPatient());
        if (lockedBill.getPaidBill() != null) {
            bill.setPaidBill(lockedBill.getPaidBill());
        }
        switch (lockedBill.getPaymentMethod()) {
            case OnCall:
                bill.setBillType(BillType.ChannelOnCall);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_OUT_PAYMENT);
                break;

            case Cash:
                bill.setBillType(BillType.ChannelCash);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_PAYMENT);
                break;

            case Card:
                bill.setBillType(BillType.ChannelCash);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_PAYMENT);
                break;

            case Cheque:
                bill.setBillType(BillType.ChannelCash);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_PAYMENT);
                break;

            case Slip:
                bill.setBillType(BillType.ChannelCash);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_PAYMENT);
                break;
            case Agent:
                // An agent or eChannelling booking keeps its agency and reference number.
                bill.setBillType(BillType.ChannelAgent);
                bill.setCreditCompany(ChannelRescheduleRules.agency(lockedBill, institution));
                bill.setAgentRefNo(ChannelRescheduleRules.agentRefNo(lockedBill, agentRefNo));
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_PAYMENT);
                break;
            case Staff:
                bill.setBillType(BillType.ChannelStaff);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_OUT_PAYMENT);
                break;
            case Credit:
                bill.setBillType(BillType.ChannelCredit);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_OUT_PAYMENT);
                break;
            case OnlineSettlement:
                bill.setBillType(BillType.ChannelCash);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT_ONLINE);
                break;

            case MultiplePaymentMethods:
                bill.setBillType(BillType.ChannelCash);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_PAYMENT);
                break;
        }

        bill.setDeptId(deptId);
        bill.setInsId(deptId);

        bill.setPaidAmount(lockedBill.getPaidAmount());
        bill.setPaidAt(lockedBill.getPaidAt());
        bill.setPaidBill(lockedBill.getPaidBill());

        bill.setBillDate(new Date());
        bill.setBillTime(new Date());
        bill.setCreatedAt(new Date());
        bill.setCreater(getSessionController().getLoggedUser());
        bill.setDepartment(getSessionController().getDepartment());
        bill.setInstitution(sessionController.getInstitution());

        bill.setToDepartment(getSelectedSessionInstanceForRechedule().getDepartment());
        bill.setToInstitution(getSelectedSessionInstanceForRechedule().getInstitution());
        getBillFacade().create(bill);
        BillItem savingBillItem = createSessionItemForReshedule(bill);
        billItems.add(savingBillItem);
        bill.setBillItems(billItems);
        getBillFacade().edit(bill);
        if (lockedBill.getBillType() == BillType.ChannelCash || lockedBill.getBillType() == BillType.ChannelAgent) {
            bill.setPaidBill(bill);
            getBillFacade().edit(bill);
        }
        return bill;
    }

    private BillItem createSessionItemForReshedule(Bill bill) {
        BillItem bi = new BillItem();
        bi.setAdjustedValue(0.0);
        bi.setAgentRefNo(ChannelRescheduleRules.agentRefNo(bill, agentRefNo));
        bi.setBill(bill);
        bi.setBillTime(new Date());
        bi.setCreatedAt(new Date());
        bi.setCreater(getSessionController().getLoggedUser());
        bi.setGrossValue(getSelectedSessionInstanceForRechedule().getOriginatingSession().getTotal());
        bi.setItem(getSelectedSessionInstanceForRechedule().getOriginatingSession());
//        bi.setItem(getSelectedSessionInstance().getOriginatingSession());
        bi.setNetRate(getSelectedSessionInstanceForRechedule().getOriginatingSession().getTotal());
        bi.setNetValue(getSelectedSessionInstanceForRechedule().getOriginatingSession().getTotal());
        bi.setQty(1.0);
        bi.setRate(getSelectedSessionInstanceForRechedule().getOriginatingSession().getTotal());
        bi.setSessionDate(getSelectedSessionInstanceForRechedule().getSessionAt());

        billItemFacade.create(bi);
        return bi;
    }

    public void fillSessionInstanceByDoctor() {
        sessionInstanceByDoctor = new ArrayList<>();
        Date currentDate = new Date();
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(currentDate);
        calendar.add(Calendar.DAY_OF_MONTH, 2);
        Map<String, Object> m = new HashMap<>();
        selectedConsultant = selectedBillSession.getSessionInstance().getStaff();
        String jpql = "select i from SessionInstance i where i.retired = :ret and i.sessionDate >=:cd and i.id != :currentSession";

        if (selectedConsultant != null) {
            jpql += " and i.originatingSession.staff =:staff";
            m.put("staff", selectedConsultant);
        }

        jpql += " order by i.sessionDate, i.sessionTime";

        m.put("ret", false);
        m.put("cd", currentDate);
        m.put("currentSession", selectedSessionInstance.getId());
        sessionInstanceByDoctor = sessionInstanceFacade.findByJpql(jpql.toString(), m, TemporalType.DATE);
//        System.out.println("sessionInstanceByDoctor = " + sessionInstanceByDoctor.size());
    }

    public void removeAddedAditionalItems(Item item) {
        itemsAddedToBooking.remove(item);
        List<ItemFee> feesToRemove = new ArrayList<>();
        for (ItemFee itemFee : getAddedItemFees()) {
            if (itemFee.getItem() == null) {
                continue;
            }
            if (itemFee.getItem().equals(item)) {
                feesToRemove.add(itemFee);
            }
        }
        addedItemFees.removeAll(feesToRemove);
        selectedItemFees.removeAll(feesToRemove);
        calculateSelectedBillSessionTotal();
    }

    public void feeChangedInAnAddedAditionalItem() {
        calculateSelectedBillSessionTotal();
    }

    public void closePrinting() {
        printPreview = false;
        printPreviewForSettle = false;
        printPreviewForReprintingAsDuplicate = false;
        printPreviewForReprintingAsOriginal = false;
        printPreviewForOnlineBill = false;
    }

    public void toReprintAsOriginal() {
        markBillAsRePrinted();
        printPreview = true;
        printPreviewForSettle = false;
        printPreviewForReprintingAsDuplicate = false;
        printPreviewForReprintingAsOriginal = true;
    }

    public void toReprintAsDuplicate() {
        markBillAsRePrinted();
        printPreview = true;
        printPreviewForSettle = false;
        printPreviewForReprintingAsDuplicate = true;
        printPreviewForReprintingAsOriginal = false;
    }

    public void toPrintOnlineBill() {
        selectedBillSession.getBill().setPrinted(true);
        billSessionFacade.edit(selectedBillSession);
        printPreviewForOnlineBill = true;
        printPreview = true;
        printPreviewForSettle = false;
        printPreviewForReprintingAsDuplicate = false;
        printPreviewForReprintingAsOriginal = false;
    }

    public void markSettlingBillAsPrinted() {
//        System.out.println("markSettlingBillAsPrinted");
//        System.out.println("selectedBillSession.getBillItem().getBill() = " + selectedBillSession.getBillItem().getBill());
        if (selectedBillSession != null && selectedBillSession.getBillItem() != null && selectedBillSession.getBillItem().getBill() != null) {
            selectedBillSession.getBillItem().getBill().setPrinted(true);
            selectedBillSession.getBillItem().getBill().setPrintedAt(new Date());
            selectedBillSession.getBillItem().getBill().setPrintedUser(sessionController.getLoggedUser());
            billFacade.edit(selectedBillSession.getBillItem().getBill());
        } else {
//            System.out.println("Can not mark as Printed = " + selectedBillSession.getBillItem().getBill());
        }
        if (selectedBillSession != null && selectedBillSession.getBillItem() != null && selectedBillSession.getBillItem().getBill() != null
                && selectedBillSession.getBillItem().getBill().getPaidBill() != null) {
            selectedBillSession.getBillItem().getBill().getPaidBill().setPrinted(true);
            selectedBillSession.getBillItem().getBill().getPaidBill().setPrintedAt(new Date());
            selectedBillSession.getBillItem().getBill().getPaidBill().setPrintedUser(sessionController.getLoggedUser());
            Bill manageBill = billFacade.find(selectedBillSession.getBillItem().getBill().getPaidBill().getId());
            billFacade.edit(manageBill);
        } else {
//            System.out.println("Can not mark Paid Bill as Printed = " + selectedBillSession.getBillItem().getBill().getPaidBill());
        }
    }

    public void markBillAsRePrinted() {
        if (selectedBillSession != null && selectedBillSession.getBillItem() != null && selectedBillSession.getBillItem().getBill() != null) {
            selectedBillSession.getBillItem().getBill().setDuplicatePrintedAt(new Date());
            selectedBillSession.getBillItem().getBill().setDuplicatedPrinted(true);
            selectedBillSession.getBillItem().getBill().setDuplicatePrintedUser(sessionController.getLoggedUser());
            billFacade.edit(selectedBillSession.getBillItem().getBill());
        } else {
//            System.out.println("Can not mark as Printed = " + selectedBillSession.getBillItem().getBill());
        }
        if (selectedBillSession != null && selectedBillSession.getBillItem() != null && selectedBillSession.getBillItem().getBill() != null
                && selectedBillSession.getBillItem().getBill().getPaidBill() != null) {
            selectedBillSession.getBillItem().getBill().getPaidBill().setDuplicatedPrinted(true);
            selectedBillSession.getBillItem().getBill().getPaidBill().setDuplicatePrintedAt(new Date());
            selectedBillSession.getBillItem().getBill().getPaidBill().setDuplicatePrintedUser(sessionController.getLoggedUser());
            billFacade.edit(selectedBillSession.getBillItem().getBill().getPaidBill());
        } else {
//            System.out.println("Can not mark Paid Bill as Printed = " + selectedBillSession.getBillItem().getBill().getPaidBill());
        }
    }

    public double calculatRemainForMultiplePaymentTotal() {

        // Cancel and refund lines add up to the cancel or refund amount, not to the settle total (#26378)
        if (isCancelSplitActive() && selectedBillSession != null) {
            return getCancelAmount() - splitLinesTotal();
        }
        if (isRefundSplitActive() && selectedBillSession != null) {
            return refundableTotal - splitLinesTotal();
        }

        if ((settlePaymentMethod == PaymentMethod.MultiplePaymentMethods || paymentMethod == PaymentMethod.MultiplePaymentMethods) && paymentMethodData != null) {
            double multiplePaymentMethodTotalValue = 0.0;
            for (ComponentDetail cd : paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getCash().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getCreditCard().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getCheque().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getEwallet().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getPatient_deposit().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getSlip().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getStaffCredit().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getOnlineSettlement().getTotalValue();

            }
            return feeTotalForSelectedBill - multiplePaymentMethodTotalValue;
        }
        return feeTotalForSelectedBill;
    }

    public void recieveRemainAmountAutomatically() {
        double remainAmount = calculatRemainForMultiplePaymentTotal();
        if ((isCancelSplitActive() || isRefundSplitActive()) && remainAmount < 0) {
            // The lines are already above the cancel or refund amount: do not put a negative amount in a line (#26378)
            return;
        }
        if (paymentMethod == PaymentMethod.MultiplePaymentMethods || settlePaymentMethod == PaymentMethod.MultiplePaymentMethods
                || isCancelSplitActive() || isRefundSplitActive()) {
            int arrSize = paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().size();
            ComponentDetail pm = com.divudi.core.data.dataStructure.ComponentDetail.autoFillTarget(paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails());
            if (pm == null) {
                return;
            }
            if (pm.getPaymentMethod() == PaymentMethod.Cash) {
                pm.getPaymentMethodData().getCash().setTotalValue(remainAmount);
            } else if (pm.getPaymentMethod() == PaymentMethod.Card) {
                pm.getPaymentMethodData().getCreditCard().setTotalValue(remainAmount);
            } else if (pm.getPaymentMethod() == PaymentMethod.Cheque) {
                pm.getPaymentMethodData().getCheque().setTotalValue(remainAmount);
            } else if (pm.getPaymentMethod() == PaymentMethod.Slip) {
                pm.getPaymentMethodData().getSlip().setTotalValue(remainAmount);
            } else if (pm.getPaymentMethod() == PaymentMethod.ewallet) {
                pm.getPaymentMethodData().getEwallet().setTotalValue(remainAmount);
            } else if (pm.getPaymentMethod() == PaymentMethod.PatientDeposit) {
                pm.getPaymentMethodData().getPatient_deposit().setTotalValue(remainAmount);
            } else if (pm.getPaymentMethod() == PaymentMethod.Credit) {
                pm.getPaymentMethodData().getCredit().setTotalValue(remainAmount);
            } else if (pm.getPaymentMethod() == PaymentMethod.Staff) {
                pm.getPaymentMethodData().getStaffCredit().setTotalValue(remainAmount);
            } else if (pm.getPaymentMethod() == PaymentMethod.OnlineSettlement) {
                pm.getPaymentMethodData().getOnlineSettlement().setTotalValue(remainAmount);
            }

        }
    }

    @Override
    public boolean isLastPaymentEntry(ComponentDetail cd) {
        if (cd == null ||
            paymentMethodData == null ||
            paymentMethodData.getPaymentMethodMultiple() == null ||
            paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails() == null ||
            paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().isEmpty()) {
            return false;
        }

        List<ComponentDetail> details = paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails();
        int lastIndex = details.size() - 1;
        int currentIndex = details.indexOf(cd);
        return currentIndex != -1 && currentIndex == lastIndex;
    }

    public String navigateToManageSessionInstance(SessionInstance sessionInstance) {

        if (sessionInstance == null) {
            return "";
        }
        this.selectedSessionInstance = sessionInstance;

        // Setting the properties in the viewScopeDataTransferController
        viewScopeDataTransferController.setSelectedSessionInstance(sessionInstance);
        viewScopeDataTransferController.setSessionInstanceFilter(sessionInstanceFilter);
        viewScopeDataTransferController.setFromDate(fromDate);
        viewScopeDataTransferController.setToDate(toDate);
        viewScopeDataTransferController.setNeedToFillSessionInstances(false);
        viewScopeDataTransferController.setNeedToFillBillSessions(true);
        viewScopeDataTransferController.setNeedToFillSessionInstanceDetails(true);
        viewScopeDataTransferController.setNeedToFillBillSessionDetails(true);
        viewScopeDataTransferController.setNeedToFillMembershipDetails(false);
        viewScopeDataTransferController.setNeedToPrepareForNewBooking(false);

        return "/channel/session_instance?faces-redirect=true";
    }

    public String navigateToManageSessionInstanceFromProfPay(SessionInstance sessionInstance) {
        this.selectedSessionInstance = sessionInstance;

        // Setting the properties in the viewScopeDataTransferController
        viewScopeDataTransferController.setSelectedSessionInstance(sessionInstance);
        viewScopeDataTransferController.setSessionInstanceFilter(sessionInstanceFilter);
        viewScopeDataTransferController.setFromDate(fromDate);
        viewScopeDataTransferController.setToDate(toDate);
        viewScopeDataTransferController.setNeedToFillSessionInstances(false);
        viewScopeDataTransferController.setNeedToFillBillSessions(true);
        viewScopeDataTransferController.setNeedToFillSessionInstanceDetails(true);
        viewScopeDataTransferController.setNeedToFillBillSessionDetails(false);
        viewScopeDataTransferController.setNeedToFillMembershipDetails(false);
        viewScopeDataTransferController.setNeedToPrepareForNewBooking(false);
        channelStaffPaymentBillController.makenull();

        return "/channel/session_instance?faces-redirect=true";
    }

    public String navigateToManageSessionInstanceFromBillSession() {
        if (selectedBillSession == null) {
            JsfUtil.addErrorMessage("No Bill Session");
            return null;
        }
        // Setting the properties in the viewScopeDataTransferController
        viewScopeDataTransferController.setSelectedSessionInstance(selectedBillSession.getSessionInstance());
        viewScopeDataTransferController.setSessionInstanceFilter(sessionInstanceFilter);
        viewScopeDataTransferController.setFromDate(fromDate);
        viewScopeDataTransferController.setToDate(toDate);
        viewScopeDataTransferController.setNeedToFillBillSessions(true);
        viewScopeDataTransferController.setNeedToFillBillSessionDetails(false);
        viewScopeDataTransferController.setNeedToFillSessionInstances(false);
        viewScopeDataTransferController.setNeedToFillSessionInstanceDetails(true);
        viewScopeDataTransferController.setNeedToFillMembershipDetails(false);
        viewScopeDataTransferController.setNeedToPrepareForNewBooking(false);
        return "/channel/session_instance?faces-redirect=true";
    }

    public void multipleSessionCancellation(List<SessionInstance> sessions, boolean cancelStatus) {
        if (sessions != null) {
            if (cancelStatus) {
                for (SessionInstance session : sessions) {
                    if (session.isCancelled()) {
                        continue;
                    }
                    selectedSessionInstance = session;
                    fillBillSessions();
                    cancelSession();
                }

            } else {
                for (SessionInstance session : sessions) {
                    if (!session.isCancelled()) {
                        continue;
                    }
                    selectedSessionInstance = session;
                    fillBillSessions();
                    reopenCancelSession();
                }
            }
        }
    }

    public void cancelSession() {
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("No Session Instance is Selected");
            return;
        }
        if (selectedSessionInstance.isStarted()) {
            JsfUtil.addErrorMessage("Session Already Started. Can not cancel.");
            return;
        }
        if (selectedSessionInstance.isCompleted()) {
            JsfUtil.addErrorMessage("Session Already Completed. Can not cancel.");
            return;
        }
        selectedSessionInstance.setCancelled(true);
        selectedSessionInstance.setCancelledAt(new Date());
        selectedSessionInstance.setCancelledBy(sessionController.getLoggedUser());
        sessionInstanceController.save(selectedSessionInstance);
        // eChannelling bookings stay ACTIVE here. Staff then reschedule each booking or
        // cancel it with a refund; the single-booking cancel sets DOCTOR_CANCELED.
        sendSmsChannelSessionCancelNotification();
        JsfUtil.addSuccessMessage((selectedSessionInstance != null ? selectedSessionInstance.getName() + "is" : "") + " Cancelled");

    }

    public void reopenCancelSession() {
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("No Session Instance is Selected");
            return;
        }
        if (selectedSessionInstance.isStarted()) {
            JsfUtil.addErrorMessage("Session Already Started. Can not cancel.");
            return;
        }
        if (selectedSessionInstance.isCompleted()) {
            JsfUtil.addErrorMessage("Session Already Completed. Can not cancel.");
            return;
        }
        selectedSessionInstance.setCancelled(false);
        //selectedSessionInstance.setCancelledAt(new Date());
        //selectedSessionInstance.setCancelledBy(sessionController.getLoggedUser());
        sessionInstanceController.save(selectedSessionInstance);
        cancelAllOnlineBookings(getBillSessions(), false);
        //sendSmsChannelSessionCancelNotification();
        JsfUtil.addSuccessMessage((selectedSessionInstance != null ? selectedSessionInstance.getName() + "is" : "") + " Re-Opened");

    }

    /**
     * A re-open only undoes a cancel that an older session cancel set on the booking.
     * A booking that staff cancelled with a refund (its bill is cancelled) stays cancelled.
     */
    public static boolean shouldReopenOnlineBooking(OnlineBooking booking, Bill referenceBill) {
        if (booking == null || !booking.isCanceled()) {
            return false;
        }
        return referenceBill == null || !referenceBill.isCancelled();
    }

    public void cancelAllOnlineBookings(List<BillSession> allBillSessions, boolean cancelStatus) {
        for (BillSession bs : allBillSessions) {
            if (bs.getBill().getBillTypeAtomic() != BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
                continue;
            }

            if (bs.getBill().getReferenceBill() != null && bs.getBill().getReferenceBill().getOnlineBooking() != null) {
                OnlineBooking booking = bs.getBill().getReferenceBill().getOnlineBooking();

                if (cancelStatus) {
                    if (booking.isCanceled()) {
                        continue;
                    }
                    booking.setCanceled(true);
                    booking.setCancelledBy("From System Cancelled by: " + getSessionController().getLoggedUser().getName() + " at " + new Date());
                    booking.setOnlineBookingStatus(OnlineBookingStatus.DOCTOR_CANCELED);
                    getOnlineBookingFacade().edit(booking);
                } else {
                    if (!shouldReopenOnlineBooking(booking, bs.getBill().getReferenceBill())) {
                        continue;
                    }
                    booking.setCanceled(false);
                    booking.setOnlineBookingStatus(OnlineBookingStatus.ACTIVE);
                    booking.setCancelledBy((booking.getCancelledBy() != null ? booking.getCancelledBy() : "") + " Re-OpenedBy : " + getSessionController().getLoggedUser().getName());
                    getOnlineBookingFacade().edit(booking);
                }

            }

        }
    }

    public void sendSmsChannelSessionCancelNotification() {

        if (selectedSessionInstance == null) {
            return;
        }

        SmsSendSummary smsSummary = new SmsSendSummary();
        for (BillSession bs : billSessions) {
            if (bs.getBill() == null) {
                continue;
            }
            String mobile = "";
            if (bs.getBill().getBillTypeAtomic() != BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
                mobile = ChannelRescheduleRules.smsNumber(ChannelRescheduleRules.contactBill(bs));
            } else if (bs.getBill().getReferenceBill() != null
                    && bs.getBill().getReferenceBill().getOnlineBooking() != null) {
                mobile = bs.getBill().getReferenceBill().getOnlineBooking().getPhoneNo();
            }

            String smsTo = mobile;
            if (SmsSendSummary.isBlank(smsTo)) {
                smsSummary.addNoPhone();
                continue;
            }
            Sms e = new Sms();
            e.setCreatedAt(new Date());
            e.setCreater(sessionController.getLoggedUser());
            e.setBill(bs.getBill());
            e.setReceipientNumber(smsTo);
            e.setSendingMessage(createChanellSessionCancellationBookingSms(bs.getBill()));
            e.setDepartment(getSessionController().getLoggedUser().getDepartment());
            e.setInstitution(getSessionController().getLoggedUser().getInstitution());
            e.setPending(false);
            e.setSmsType(MessageType.ChannelCancellation);
            getSmsFacade().create(e);
            Boolean sent = smsManager.sendSms(e);
            smsSummary.add(sent);
            e.setSentSuccessfully(sent);
            getSmsFacade().edit(e);

        }
        smsSummary.report("SMS to all Patients");
    }

    public void sendSmsChannelSessionTImeChangeNotification() {

        if (selectedSessionInstance == null) {
            return;
        }

        SmsSendSummary smsSummary = new SmsSendSummary();
        for (BillSession bs : billSessions) {
            if (bs.getBill() == null) {
                continue;
            }
            // Same audience as the bulk time update: active bookings only
            if (bs.getBill().isCancelled() || bs.getBill().isRefunded()) {
                continue;
            }
            String smsTo = ChannelRescheduleRules.smsNumber(ChannelRescheduleRules.contactBill(bs));
            if (SmsSendSummary.isBlank(smsTo)) {
                smsSummary.addNoPhone();
                continue;
            }
            Sms e = new Sms();
            e.setCreatedAt(new Date());
            e.setCreater(sessionController.getLoggedUser());
            e.setBill(bs.getBill());
            e.setReceipientNumber(smsTo);
            e.setSendingMessage(createChanellSessionTimeChangeSms(bs.getBill()));
            e.setDepartment(getSessionController().getLoggedUser().getDepartment());
            e.setInstitution(getSessionController().getLoggedUser().getInstitution());
            e.setPending(false);
            e.setSmsType(MessageType.ChannelTimeDateChange);
            getSmsFacade().create(e);
            Boolean sent = smsManager.sendSms(e);
            smsSummary.add(sent);
            e.setSentSuccessfully(sent);
            getSmsFacade().edit(e);

        }
        smsSummary.report("SMS to all Patients");
    }

    public void reopenSession() {
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("No Session Instance is Selected");
            return;
        }
        if (!selectedSessionInstance.isCompleted()) {
            JsfUtil.addErrorMessage("Session Not Completed. Can not Reopen.");
            return;
        }
        selectedSessionInstance.setCompleted(false);
        sessionInstanceFacade.editAndCommit(selectedSessionInstance);
        JsfUtil.addErrorMessage("Reopened");
    }

    public void completeSession() {
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("No Session Instance is Selected");
            return;
        }
        if (selectedSessionInstance.isStarted()) {
            JsfUtil.addErrorMessage("Session not yet Started. Can not complete.");
            return;
        }
        if (selectedSessionInstance.isCompleted()) {
            JsfUtil.addErrorMessage("Session already Completed. Can not complete again.");
            return;
        }
        selectedSessionInstance.setCompleted(true);
        selectedSessionInstance.setCompletedAt(new Date());
        selectedSessionInstance.setCompletedBy(sessionController.getLoggedUser());
        sessionInstanceFacade.editAndCommit(selectedSessionInstance);
        JsfUtil.addErrorMessage("Reopened");
    }

    public void saveSessionInstanceDetails() {
        if (sessionInstanceStartedEdited) {
            return;
        }
        sessionInstanceStartedEdited = true;
        // The flag blocks a double click. It must always be cleared: a failure used to leave it set,
        // and every later save on the page then returned without a message and saved nothing.
        try {
            if (selectedSessionInstance == null) {
                JsfUtil.addErrorMessage("No Session Instance is Selected");
                return;
            }
            if (selectedSessionInstance.getStartingTime() == null || !selectedSessionInstance.hasEndingTime() || selectedSessionInstance.getEndingTime() == null) {
                JsfUtil.addErrorMessage("Starting Time and Endtime must be filled");
                restoreSelectedSessionInstanceFromStore();
                return;
            }
            if (selectedSessionInstance.getEndingTime().equals(selectedSessionInstance.getStartingTime()) || selectedSessionInstance.getEndingTime().before(selectedSessionInstance.getStartingTime())) {
                JsfUtil.addErrorMessage("Starting Time and Endtime are the same or Endtime is before Starting Time");
                restoreSelectedSessionInstanceFromStore();
                return;
            }
            if (selectedSessionInstance.getMaxNo() < 0) {
                JsfUtil.addErrorMessage("Max Number cannot be negative");
                restoreSelectedSessionInstanceFromStore();
                return;
            }
            // Times before this edit, read from the stored row
            Date oldStartingTime = null;
            try {
                if (selectedSessionInstance.getId() != null) {
                    SessionInstance stored = sessionInstanceFacade.findWithoutCache(selectedSessionInstance.getId());
                    if (stored != null) {
                        oldStartingTime = stored.getStartingTime();
                    }
                }
            } catch (RuntimeException e) {
                JsfUtil.addErrorMessage("The session time could not be saved. Please try again.");
                restoreSelectedSessionInstanceFromStore();
                return;
            }
            // No stored start means the template start was in effect; compare effective starts, as the service and the SMS text do
            if (oldStartingTime == null && selectedSessionInstance.getOriginatingSession() != null) {
                oldStartingTime = selectedSessionInstance.getOriginatingSession().getStartingTime();
            }
            selectedSessionInstance.setEditedAt(new Date());
            selectedSessionInstance.setEditer(sessionController.getLoggedUser());
            try {
                // Sets the session time, saves the session and updates the time of its bookings in one transaction
                sessionInstanceTimeService.saveSessionAndSyncBookingTimes(selectedSessionInstance);
            } catch (com.divudi.service.channel.SessionInstanceTimeException e) {
                JsfUtil.addErrorMessage(e.getMessage());
                restoreSelectedSessionInstanceFromStore();
                return;
            } catch (RuntimeException e) {
                JsfUtil.addErrorMessage("The session time could not be saved. Please try again.");
                restoreSelectedSessionInstanceFromStore();
                return;
            }
            // The bulk update changed the stored booking times. Reload the list so a later completion or edit does not write the old time back.
            boolean bookingsReloaded = true;
            try {
                reloadBillSessionsWithoutSaving();
            } catch (RuntimeException e) {
                bookingsReloaded = false;
                billSessions = new ArrayList<>();
                JsfUtil.addErrorMessage("The session instance is saved, but the booking list could not be refreshed. Please open the session again.");
            }
            JsfUtil.addSuccessMessage("Updated");

            // Tell the patients only when this save changed the time. The earlier check compared with the
            // session template, so every save of an instance that differed from it sent the SMS again.
            if (!sameInstant(oldStartingTime, selectedSessionInstance.getStartingTime())) {
                if (!bookingsReloaded) {
                    // The patient list is empty, so the SMS loop would send nothing and still report success
                    JsfUtil.addErrorMessage("The new time is saved, but the bookings could not be reloaded, so no time-change SMS was sent. Open the session again and inform the patients.");
                    return;
                }
                try {
                    smsPreviousStartingTime = oldStartingTime;
                    sendSmsChannelSessionTImeChangeNotification();
                } catch (RuntimeException e) {
                    JsfUtil.addErrorMessage("The session instance is saved, but the SMS to the patients failed.");
                } finally {
                    smsPreviousStartingTime = null;
                }
            }
        } finally {
            sessionInstanceStartedEdited = false;
        }
    }

    // The Session Details form writes straight into the page-held session. After a refused save, put the stored
    // values back, or a later list reload (which saves the session) would write the refused values to the database.
    // findWithoutCache reads the row from the database, not from the shared cache, and returns a copy that is not the page object.
    private void restoreSelectedSessionInstanceFromStore() {
        try {
            if (selectedSessionInstance == null || selectedSessionInstance.getId() == null) {
                return;
            }
            SessionInstance stored = sessionInstanceFacade.findWithoutCache(selectedSessionInstance.getId());
            if (stored == null) {
                return;
            }
            selectedSessionInstance.setName(stored.getName());
            selectedSessionInstance.setStartingTime(stored.getStartingTime());
            // The service sets the session time before the write, so a failed write leaves the refused value here
            selectedSessionInstance.setSessionTime(stored.getSessionTime());
            selectedSessionInstance.setEndingTime(stored.getEndingTime());
            selectedSessionInstance.setMaxNo(stored.getMaxNo());
            selectedSessionInstance.setDuration(stored.getDuration());
            selectedSessionInstance.setRoomNo(stored.getRoomNo());
            selectedSessionInstance.setRefundable(stored.isRefundable());
            selectedSessionInstance.setAcceptOnlineBookings(stored.isAcceptOnlineBookings());
            selectedSessionInstance.setDoctorHoliday(stored.isDoctorHoliday());
            selectedSessionInstance.setReserveNumbers(stored.getReserveNumbers());
            selectedSessionInstance.setDisplayCount(stored.getDisplayCount());
            selectedSessionInstance.setDisplayPercent(stored.getDisplayPercent());
            selectedSessionInstance.setCreditNumbers(stored.getCreditNumbers());
            selectedSessionInstance.setCashNumbers(stored.getCashNumbers());
            selectedSessionInstance.setAgencyNumbers(stored.getAgencyNumbers());
            selectedSessionInstance.setReserveName(stored.getReserveName());
            selectedSessionInstance.setSessionNumberGenerator(stored.getSessionNumberGenerator());
            selectedSessionInstance.setAfterSession(stored.getAfterSession());
            selectedSessionInstance.setSpecialNoticeSessionInstance(stored.getSpecialNoticeSessionInstance());
            selectedSessionInstance.setEditedAt(stored.getEditedAt());
            selectedSessionInstance.setEditer(stored.getEditer());
            // The form also binds these two flags onto the session template row; put the stored values back
            ServiceSession template = selectedSessionInstance.getOriginatingSession();
            if (template != null && template.getId() != null) {
                ServiceSession storedTemplate = serviceSessionFacade.findWithoutCache(template.getId());
                if (storedTemplate != null) {
                    template.setPaidAppointmentsOnly(storedTemplate.isPaidAppointmentsOnly());
                    template.setExcludeFromPatientPortal(storedTemplate.isExcludeFromPatientPortal());
                }
            }
        } catch (RuntimeException e) {
            JsfUtil.addErrorMessage("The stored session values could not be reloaded. Please open the session again.");
            // The refused values may still be on the page object. Drop the selection so no later action (for example Cancel Session) can save them.
            selectedSessionInstance = null;
        }
    }

    // A stored time can be a java.sql.Timestamp, and Timestamp is not equal to Date in Date.equals, so compare the instants.
    private static boolean sameInstant(Date a, Date b) {
        if (a == null || b == null) {
            return a == b;
        }
        return a.getTime() == b.getTime();
    }

    public String navigateToEditSessionInstance() {
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("No Session Instance is selected");
            return null;
        }
        if (selectedSessionInstance.getOriginatingSession() == null) {
            JsfUtil.addErrorMessage("No Originating Session is available");
            return null;
        }
        if (selectedSessionInstance.getOriginatingSession().getStaff() == null) {
            JsfUtil.addErrorMessage("No Staff linked to the Originating Session");
            return null;
        }
        if (selectedSessionInstance.getOriginatingSession().getStaff().getSpeciality() == null) {
            JsfUtil.addErrorMessage("Staff member has no Speciality defined");
            return null;
        }
        channelScheduleController.setSpeciality(selectedSessionInstance.getStaff().getSpeciality());
        channelScheduleController.getSpecialityStaff();
        channelScheduleController.setCurrentStaff(selectedSessionInstance.getStaff());
        channelScheduleController.getItems();
        channelScheduleController.setCurrent(selectedSessionInstance.getOriginatingSession());
        channelScheduleController.fillSessionInstance();
        channelScheduleController.setCurrentSessionInstance(selectedSessionInstance);
//        channelScheduleController.fillBaseFees();
        return channelScheduleController.navigateToChannelScheduleManagement();
    }

    public String navigateToEditOriginatingSession() {
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("No Session Instance is selected");
            return null;
        }
        if (selectedSessionInstance.getOriginatingSession() == null) {
            JsfUtil.addErrorMessage("No Originating Session is available");
            return null;
        }
        if (selectedSessionInstance.getOriginatingSession().getStaff() == null) {
            JsfUtil.addErrorMessage("No Staff linked to the Originating Session");
            return null;
        }
        if (selectedSessionInstance.getOriginatingSession().getStaff().getSpeciality() == null) {
            JsfUtil.addErrorMessage("Staff member has no Speciality defined");
            return null;
        }
        channelScheduleController.setSpeciality(selectedSessionInstance.getStaff().getSpeciality());
        channelScheduleController.getSpecialityStaff();
        channelScheduleController.setCurrentStaff(selectedSessionInstance.getStaff());
        channelScheduleController.getItems();
        channelScheduleController.fillSessionInstance();
        channelScheduleController.setCurrent(selectedSessionInstance.getOriginatingSession());
        channelScheduleController.fillFees();
        return channelScheduleController.navigateToChannelSchedule();
    }

    public void addSingleDateToToDate() {
        Calendar cal = Calendar.getInstance();
        cal.setTime(getFromDate());
        cal.add(Calendar.DATE, 1);
        toDate = cal.getTime();
        listAndFilterSessionInstances();
//        filterSessionInstances();
    }

    public void addToDayToToDate() {
        toDate = new Date();
        listAndFilterSessionInstances();
//        filterSessionInstances();
    }

    public void addTwoDays() {
        Calendar cal = Calendar.getInstance();
        cal.setTime(getFromDate());
        cal.add(Calendar.DATE, 2);
        toDate = cal.getTime();
        listAndFilterSessionInstances();
//        filterSessionInstances();
    }

    public void addSevenDays() {
        Calendar cal = Calendar.getInstance();
        cal.setTime(getFromDate());
        cal.add(Calendar.DATE, 7);
        toDate = cal.getTime();
        listAndFilterSessionInstances();
//        filterSessionInstances();
    }

    public void addMonth() {
        Calendar cal = Calendar.getInstance();
        cal.setTime(getFromDate());
        cal.add(Calendar.MONTH, 1);
        toDate = cal.getTime();
        listAndFilterSessionInstances();
//        filterSessionInstances();
    }

    public void addMonthNew() {
        Calendar cal = Calendar.getInstance();
        cal.setTime(getFromDate());
        cal.add(Calendar.MONTH, 1);
        toDate = cal.getTime();
        listAndFilterSessionInstances();
    }

    public void addSingleDateToToDateNew() {
        Calendar cal = Calendar.getInstance();
        cal.setTime(getFromDate());
        cal.add(Calendar.DATE, 1);
        toDate = cal.getTime();
        listAndFilterSessionInstances();
    }

    public void addToDayToToDateNew() {
        fromDate = new Date();
        toDate = new Date();
        listAndFilterSessionInstances();
    }

    public void filterSessionInstancesNew() {
        sessionInstancesFiltered = new ArrayList<>();
        if (sessionInstanceFilter == null) {
            return;
        }
        if (sessionInstanceFilter.trim().equals("")) {
            return;
        }
        if (sessionInstanceFilter.length() < 4) {
            return;
        }
        listAndFilterSessionInstances();
    }

    public void addTwoDaysNew() {
        Calendar cal = Calendar.getInstance();
        cal.setTime(getFromDate());
        cal.add(Calendar.DATE, 2);
        toDate = cal.getTime();
        listAndFilterSessionInstances();
    }

    public void addSevenDaysNew() {
        Calendar cal = Calendar.getInstance();
        cal.setTime(getFromDate());
        cal.add(Calendar.DATE, 7);
        toDate = cal.getTime();
        listAndFilterSessionInstances();
    }

    public void listAll() {
        listAll = true;
        listPending = false;
        listCancelled = false;
        listOngoing = false;
        listCompleted = false;
        listAndFilterSessionInstances();

    }

    public void listPending() {
        listAll = false;
        listPending = true;
        listCancelled = false;
        listOngoing = false;
        listCompleted = false;
        listAndFilterSessionInstances();
    }

    public void listOngoing() {
        listAll = false;
        listPending = false;
        listCancelled = false;
        listOngoing = true;
        listCompleted = false;
        listAndFilterSessionInstances();
    }

    public void listCompleted() {
        listAll = false;
        listPending = false;
        listCancelled = false;
        listOngoing = false;
        listCompleted = true;
        listAndFilterSessionInstances();
    }

    public void listCancelled() {
        listAll = false;
        listPending = false;
        listCancelled = true;
        listOngoing = false;
        listCompleted = false;
        listAndFilterSessionInstances();
    }

    public void addBillSessionData() {
        if (configOptionApplicationController.getBooleanValueByKey("Calculate All Patient Count When Loading Channel Booking By Dates")) {
            if (sessionInstancesFiltered != null) {
                fillBillSessions(sessionInstancesFiltered);
            }
        }
    }

    public String sessionInstanceFetchFromChannelBooking() {
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("Please select a session.");
            return "";
        }

        StringBuilder jpql = new StringBuilder("select i from SessionInstance i where i.retired=:ret and i.originatingSession.retired=:ret and i.id = :id");

        Map<String, Object> params = new HashMap();
        params.put("ret", false);
        params.put("id", selectedSessionInstance.getId());

        List<SessionInstance> sessions = sessionInstanceFacade.findByJpqlWithoutCache(jpql.toString(), params);

        if (sessions != null && !sessions.isEmpty()) {
            sessionInstancesFiltered = sessions;
            selectedSessionInstance = sessions.get(0);
            viewScopeDataTransferController.setSelectedSessionInstance(selectedSessionInstance);
            viewScopeDataTransferController.setSessionsFiltered(sessions);

            viewScopeDataTransferController.setFromDate(selectedSessionInstance.getSessionDate());
            viewScopeDataTransferController.setToDate(selectedSessionInstance.getSessionDate());

            viewScopeDataTransferController.setNeedToFillBillSessions(false);
            viewScopeDataTransferController.setNeedToFillBillSessionDetails(false);
            viewScopeDataTransferController.setNeedToFillSessionInstances(false);
            viewScopeDataTransferController.setNeedToFillSessionInstanceDetails(true);
            viewScopeDataTransferController.setNeedToFillMembershipDetails(false);
            viewScopeDataTransferController.setNeedToPrepareForNewBooking(true);
            return "/channel/channel_booking_by_date?faces-redirect=true";
        }
        return "";
    }

    public void refreshSessionsForUpdates(SessionInstance selectSession) {

        // Remember the session the user is currently working on, so a background refresh does not switch it
        SessionInstance previouslySelected = selectedSessionInstance;
        Long previouslySelectedId = previouslySelected != null ? previouslySelected.getId() : null;

        if (selectSession == null || sessionInstancesFiltered == null || sessionInstancesFiltered.size() > 1) {
            loadSessionInstances(false);
            addBillSessionData();
            if (!restoreSelectedSessionAfterRefresh(previouslySelectedId)) {
                if (previouslySelected != null) {
                    // The selected session is outside the reloaded (capped) list; keep it listed and selected
                    // rather than switch the booking target to the first row
                    sessionInstancesFiltered = sessionInstancesFiltered == null
                            ? new ArrayList<>() : new ArrayList<>(sessionInstancesFiltered);
                    sessionInstancesFiltered.add(previouslySelected);
                    selectedSessionInstance = previouslySelected;
                } else if (sessionInstancesFiltered != null && !sessionInstancesFiltered.isEmpty()) {
                    selectedSessionInstance = sessionInstancesFiltered.get(0);
                    sessionInstanceSelected();
                }
            }
        } else {
            loadSessionInstances(false);
            addBillSessionData();
            if (!restoreSelectedSessionAfterRefresh(previouslySelectedId)) {
                if (previouslySelected != null) {
                    selectedSessionInstance = previouslySelected;
                } else {
                    selectedSessionInstance = selectSession;
                    sessionInstanceSelected();
                }
            }
            fillBillSessions();
            sessionInstancesFiltered = new ArrayList<>();
            sessionInstancesFiltered.add(selectedSessionInstance != null ? selectedSessionInstance : selectSession);
        }

    }

    /**
     * After a background reload, points selectedSessionInstance back at the
     * session the user was working on (matched by id) without clearing the
     * items, fees or patient already entered.
     *
     * @return true if the session was found in the reloaded list and restored.
     */
    private boolean restoreSelectedSessionAfterRefresh(Long previouslySelectedId) {
        if (previouslySelectedId == null || sessionInstancesFiltered == null) {
            return false;
        }
        for (SessionInstance si : sessionInstancesFiltered) {
            if (si != null && previouslySelectedId.equals(si.getId())) {
                selectedSessionInstance = si;
                if (si.getOriginatingSession() != null) {
                    fillBillSessions();
                }
                return true;
            }
        }
        return false;
    }

    private SessionInstance refetchSessionInstance(SessionInstance session) {
        StringBuilder jpql = new StringBuilder("select i from SessionInstance i where i.retired=:ret and i.originatingSession.retired=:ret"
                + " and i.id = :id");

        // Initializing the parameters map
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("id", session.getId());

        return sessionInstanceFacade.findFirstByJpql(jpql.toString(), params);
    }

    public void listAndFilterSessionInstances() {
        loadSessionInstances();
        addBillSessionData();
    }

    public void loadSessionInstances() {
        loadSessionInstances(true);
    }

    public void loadSessionInstances(boolean selectFirstSession) {
        sessionInstancesFiltered = new ArrayList<>();
        StringBuilder jpql = new StringBuilder("select i from SessionInstance i where i.retired=:ret and i.originatingSession.retired=:ret");

        // Initializing the parameters map
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);

        // Adding date conditions
        if (fromDate != null && toDate != null) {
            jpql.append(" and i.sessionDate between :fromDate and :toDate");
            params.put("fromDate", fromDate);
            params.put("toDate", toDate);
        } else if (fromDate != null) {
            jpql.append(" and i.sessionDate >= :fromDate");
            params.put("fromDate", fromDate);
        } else if (toDate != null) {
            jpql.append(" and i.sessionDate <= :toDate");
            params.put("toDate", toDate);
        } else {
            jpql.append(" and i.sessionDate = :sd");
            params.put("sd", new Date());
        }

        // Dynamically appending conditions based on parameters
        List<String> conditions = new ArrayList<>();
        if (listOngoing) {
            conditions.add("(i.started = true and i.completed = false)");
        }
        if (listCompleted) {
            conditions.add("i.completed = true");
        }
        if (listPending) {
            conditions.add("(i.started = false and i.completed = false)");
        }
        if (listCancelled) {
            conditions.add("i.cancelled = true");
        }

        // Adding the conditions to the JPQL query
        if (!conditions.isEmpty()) {
            jpql.append(" and (").append(String.join(" or ", conditions)).append(")");
        }

        // Adding string filter conditions
        if (sessionInstanceFilter != null && !sessionInstanceFilter.trim().isEmpty()) {
            String[] filterKeywords = sessionInstanceFilter.trim().toLowerCase().split("\\s+");
            List<String> filterConditions = new ArrayList<>();
            for (int i = 0; i < filterKeywords.length; i++) {
                String keyword = filterKeywords[i];
                filterConditions.add("(lower(i.originatingSession.name) like :keyword" + i
                        + " or lower(i.originatingSession.staff.person.name) like :keyword" + i
                        + " or lower(i.originatingSession.staff.speciality.name) like :keyword" + i + ")");
                params.put("keyword" + i, "%" + keyword.trim().toLowerCase() + "%");
            }
            jpql.append(" and (").append(String.join(" or ", filterConditions)).append(")");
        }

        // Adding sorting to JPQL with custom order
        jpql.append(" order by case when i.completed = true then 1 else 0 end, i.completed asc, i.started desc, i.sessionDate asc, i.startingTime asc");

        Long numberOfSessionToLoad = configOptionApplicationController.getLongValueByKey("Maximum Number of Sessions to Load during channel booking by dates page.", 30L);

        sessionInstancesFiltered = sessionInstanceFacade.findByJpql(jpql.toString(), params, TemporalType.DATE, numberOfSessionToLoad.intValue());

        // Select the first item if the filtered list is not empty
        if (selectFirstSession && sessionInstancesFiltered != null && !sessionInstancesFiltered.isEmpty()) {
            selectedSessionInstance = sessionInstancesFiltered.get(0);
            sessionInstanceSelected();
        }
    }

    @Deprecated
    public void filterSessionInstances() {
        if (sessionInstanceFilter == null || sessionInstanceFilter.trim().isEmpty()) {
            if (sessionInstances != null) {
                sessionInstancesFiltered = new ArrayList<>(sessionInstances);
            } else {
                sessionInstancesFiltered = new ArrayList<>();
                return;
            }
            return;
        }

        sessionInstancesFiltered = new ArrayList<>();
        String[] filterKeywords = sessionInstanceFilter.trim().toLowerCase().split("\\s+");

        for (SessionInstance si : sessionInstances) {
            String match1 = (si.getOriginatingSession() != null && si.getOriginatingSession().getName() != null)
                    ? si.getOriginatingSession().getName().toLowerCase() : "";
            String match2 = (si.getOriginatingSession() != null && si.getOriginatingSession().getStaff() != null
                    && si.getOriginatingSession().getStaff().getPerson() != null
                    && si.getOriginatingSession().getStaff().getPerson().getName() != null)
                    ? si.getOriginatingSession().getStaff().getPerson().getName().toLowerCase() : "";
            String match3 = (si.getOriginatingSession() != null && si.getOriginatingSession().getStaff() != null
                    && si.getOriginatingSession().getStaff().getSpeciality() != null
                    && si.getOriginatingSession().getStaff().getSpeciality().getName() != null)
                    ? si.getOriginatingSession().getStaff().getSpeciality().getName().toLowerCase() : "";

            boolean matchesAll = true;
            for (String keyword : filterKeywords) {
                if (!(match1.contains(keyword) || match2.contains(keyword) || match3.contains(keyword))) {
                    matchesAll = false;
                    break;
                }
            }

            if (matchesAll) {
                sessionInstancesFiltered.add(si);
            }
        }
        if (!sessionInstancesFiltered.isEmpty()) {
            selectedSessionInstance = selectedSessionInstance = sessionInstancesFiltered.get(0);
            sessionInstanceSelected();
        }
    }

    public void handleDropAndNavigate() {
        // Retrieve the session ID from the request parameter
        String sessionId = FacesContext.getCurrentInstance().getExternalContext().getRequestParameterMap().get("sessionId");

        // Find the session by ID and navigate
        SessionInstance selectedSession = sessionInstancesFiltered.stream()
                .filter(s -> s.getId().equals(sessionId))
                .findFirst()
                .orElse(null);

        if (selectedSession != null) {
            this.selectedSessionInstance = selectedSession;
            navigateToAddBooking();
        }
    }

    public void sessionInstanceSelected() {
        clearSessionInstanceData();
        fillSessionInstanceDetails();
        fillBaseFees();
        calculateSelectedBillSessionTotal();
        releasedAppoinmentNumbers = getReleasedAppoinmentNumbers();
    }

    public void clearSessionInstanceData() {
        additionalBillItems = new ArrayList<>();
        itemsAddedToBooking = new ArrayList<>();
        addedItemFees = new ArrayList<>();
        sessionFees = new ArrayList<>();
        selectedItemFees = new ArrayList<>();
    }

    public void fillSessionInstanceDetails() {
        System.out.println("fillSessionInstanceDetails");
        System.out.println("selectedSessionInstance = " + selectedSessionInstance);
        if (selectedSessionInstance == null) {
            return;
        }
        if (selectedSessionInstance.getOriginatingSession() == null) {
            return;
        }
        fillItemAvailableToAdd();
        fillBaseFees();
        fillReservedNumbers();
        printPreview = false;
        for (PaymentMethod dpm : enumController.getPaymentMethodsForChanneling()) {
            if (configOptionApplicationController.getBooleanValueByKey("Default Payment Method for Channelling is " + dpm.getLabel())) {
                paymentMethod = dpm;
            }
        }
    }

    public void fillReservedNumbers() {
        reservedBookingNumbers = CommonFunctions.convertStringToIntegerList(getSelectedSessionInstance().getOriginatingSession().getReserveNumbers());
    }

    public boolean chackNull(String template) {
        boolean chack;
        chack = template.isEmpty();
        return chack;
    }

    public String fillDataForChannelingBillHeader(String template, Bill bill) {
        String output;

        output = template
                .replace("{from_department}", bill.getDepartment().getName())
                .replace("{from_department_address}", bill.getDepartment().getAddress())
                .replace("{telephone1}", bill.getDepartment().getTelephone1())
                .replace("{telephone2}", bill.getDepartment().getTelephone2())
                .replace("{email}", bill.getDepartment().getEmail())
                .replace("{fax}", bill.getDepartment().getFax());
        return output;
    }

    public void markSessionInstanceAsStarted() {
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("No session selected");
            return;
        }
        // Re-read the flag: another user may have cancelled the session after this page was opened
        SessionInstance latestSessionInstance = selectedSessionInstance.getId() == null ? null : sessionInstanceFacade.find(selectedSessionInstance.getId());
        if (selectedSessionInstance.isCancelled() || (latestSessionInstance != null && latestSessionInstance.isCancelled())) {
            JsfUtil.addErrorMessage("This session has been cancelled and cannot be started.");
            return;
        }

        if (!selectedSessionInstance.isArrived()) {
            markAsArrived();
        }
        selectedSessionInstance.setStarted(true);
        selectedSessionInstance.setStartedAt(new Date());
        selectedSessionInstance.setStartedBy(sessionController.getLoggedUser());
        if (configOptionApplicationController.getBooleanValueByKey("Disable Accept Online Booking Appoinment When Channel is started.", true)) {
            selectedSessionInstance.setAcceptOnlineBookings(false);
        }
        sessionInstanceController.save(selectedSessionInstance);
        JsfUtil.addSuccessMessage("Session Started");
        if (sessionController.getDepartmentPreference().isSendSmsOnChannelDoctorArrival()) {
            sendSmsOnChannelDoctorArrival();
        }
        boolean firstIncompleteFound = false;

        for (BillSession bs : billSessions) {
            if (configOptionApplicationController.getBooleanValueByKey("Sent Channelling Status Update Notification SMS on Channel Session Start", true)) {
                sendChannellingStatusUpdateNotificationSms(bs);
//                System.out.println("bs = " + bs);
            }
            if (!firstIncompleteFound && !bs.isCompleted() && (!bs.getBill().isCancelled() && !bs.getBill().isRefunded())) {
                bs.setNextInLine(true);
                billSessionFacade.edit(bs);
                selectedSessionInstance.setNextInLineBillSession(bs);
                sessionInstanceFacade.edit(selectedSessionInstance);
                firstIncompleteFound = true;
            }
        }

    }

    public void reopenSessionInstance() {
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("No session selected");
            return;
        }
        selectedSessionInstance.setCompleted(false);
        sessionInstanceController.save(selectedSessionInstance);
        JsfUtil.addSuccessMessage("Session Re-Started");
//        for (BillSession bs : billSessions) {
//            if (!bs.isCompleted()) {
//                bs.setNextInLine(true);
//                billSessionFacade.edit(bs);
//                selectedSessionInstance.setNextInLineBillSession(bs);
//                sessionInstanceFacade.edit(selectedSessionInstance);
//                return;
//            }
//        }
    }

    public void sendChannellingStatusUpdateNotificationSms(BillSession methodBillSession) {
        if (methodBillSession == null) {
            JsfUtil.addErrorMessage("Nothing to send");
            return;
        }
        if (methodBillSession.getSessionInstance() == null) {
            JsfUtil.addErrorMessage("No Session");
            return;
        }
        if (methodBillSession.getSessionInstance().getOriginatingSession() == null) {
            JsfUtil.addErrorMessage("No Originating Session");
            return;
        }
        if (methodBillSession.getBill() == null) {
            JsfUtil.addErrorMessage("No Bill");
            return;
        }
        if (methodBillSession.getBill().getPatient() == null && methodBillSession.getBill().getBillTypeAtomic() != BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
            JsfUtil.addErrorMessage("No Bill");
            return;
        }

        String mobile = "";

        if (methodBillSession.getBill().getBillTypeAtomic() != BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
            if (!(ChannelRescheduleRules.smsNumber(ChannelRescheduleRules.contactBill(methodBillSession)) == null || ChannelRescheduleRules.smsNumber(ChannelRescheduleRules.contactBill(methodBillSession)).trim().equals(""))) {
                mobile = ChannelRescheduleRules.smsNumber(ChannelRescheduleRules.contactBill(methodBillSession));
            }
        } else {
            if (methodBillSession.getBill().getReferenceBill() != null && methodBillSession.getBill().getReferenceBill().getOnlineBooking() != null) {
                mobile = methodBillSession.getBill().getReferenceBill().getOnlineBooking().getPhoneNo();
            }
        }

        if (mobile != null && !mobile.equals("")) {
            Sms e = new Sms();
            e.setCreatedAt(new Date());
            e.setCreater(sessionController.getLoggedUser());
            e.setBill(methodBillSession.getBill());
            e.setCreatedAt(new Date());
            e.setSmsType(MessageType.ChannelStatusUpdate);
            e.setCreater(sessionController.getLoggedUser());
            e.setReceipientNumber(mobile);
            e.setSendingMessage(smsBody(methodBillSession));
            e.setDepartment(getSessionController().getLoggedUser().getDepartment());
            e.setInstitution(getSessionController().getLoggedUser().getInstitution());
            e.setPending(true);
            getSmsFacade().create(e);

            // Sent after this request returns, so the settle does not wait for the SMS gateway (#24970)
            smsManager.sendSavedSmsAsync(e.getId());

        }

    }

    public String smsBody(BillSession r) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DATE, 2);
        String temId = securityController.createLinkToken(SecurityController.LINK_SESSION, r.getId(), c.getTime(), sessionController);
        String url = CommonFunctions.getBaseUrl() + "faces/requests/cbss.xhtml?id=" + temId;
        String b = "Your session of "
                + r.getSessionInstance().getOriginatingSession().getName()
                + " Started. "
                + url;
        return b;
    }

    public void reloadSessionInstance() {
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("No session selected");
            return;
        }
        fillBillSessions();
        fillSessionActivities();
    }

    public void markOnlineBookingStatusForCompletedBooking(List<BillSession> allBookings) {
        for (BillSession appoinment : allBookings) {
            if (appoinment.getBill().getBillTypeAtomic() == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT
                    && !appoinment.getBill().isCancelled()
                    && !appoinment.getBill().isRefunded()
                    && !appoinment.isAbsent()) {

                if (appoinment.getBill().getReferenceBill() != null && appoinment.getBill().getReferenceBill().getOnlineBooking() != null) {
                    appoinment.getBill().getReferenceBill().getOnlineBooking().setOnlineBookingStatus(OnlineBookingStatus.COMPLETED);
                    getOnlineBookingFacade().edit(appoinment.getBill().getReferenceBill().getOnlineBooking());
                }

            }
        }
    }

    public void markSessionInstanceAsCompleted() {
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("No session selected");
            return;
        }
        selectedSessionInstance.setCompleted(true);
        selectedSessionInstance.setCompletedAt(new Date());
        selectedSessionInstance.setCompletedBy(sessionController.getLoggedUser());
        sessionInstanceController.save(selectedSessionInstance);
        JsfUtil.addSuccessMessage("Session Completed");
        markOnlineBookingStatusForCompletedBooking(getBillSessions());

        if (sessionController.getDepartmentPreference().isSendSmsOnChannelBookingNoShow()) {
            sendSmsOnChannelMissingChannelBookings();
        }
    }

    public String navigateToAddBooking() {
        if (staff == null) {
            JsfUtil.addErrorMessage("Please select a Docter");
            return "";
        }
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("Please select a Session Instance");
            return "";
        }
        if (selectedSessionInstance.getOriginatingSession() == null) {
            JsfUtil.addErrorMessage("Please select a Session");
            return "";
        }

        fillItemAvailableToAdd();
        fillBaseFees();
        printPreview = false;
        patient = new Patient();
        if (speciality == null) {
            speciality = staff.getSpeciality();
        }
        paymentMethod = sessionController.getDepartmentPreference().getChannellingPaymentMethod();
        return "/channel/add_booking?faces-redirect=true";
    }

    /**
     * When a booking is done with additional items, total needs to consider
     * additional items in the bill
     */
    public void fillAdditionalFeesFromSelectedBillSession() {
        if (selectedBillSession != null) {  // at manage booking
            for (BillFee billFee : selectedBillSession.getBill().getBillFees()) {
                if (billFee.getFee() != null && billFee.getFee().getServiceSession() == null) {     // adding additional items which are not service session bound
                    if (foriegn) {
                        feeTotalForSelectedBill += billFee.getFee().getFfee();
                    } else {
                        feeTotalForSelectedBill += billFee.getFee().getFee();
                    }
                }
            }
        }
    }

    public void fillBaseFees() {
        System.out.println("Fill Fees");
        selectedItemFees = new ArrayList<>();
        sessionFees = new ArrayList<>();
        addedItemFees = new ArrayList<>();
        if (selectedSessionInstance == null || selectedSessionInstance.getOriginatingSession() == null) {
            return;
        }

        String sql;
        Map<String, Object> m = new HashMap<>();
        sql = "Select f from ItemFee f where f.retired=false and f.serviceSession=:ses order by f.id";
        m.put("ses", selectedSessionInstance.getOriginatingSession());
        sessionFees = itemFeeFacade.findByJpql(sql, m);

        if (itemsAddedToBooking != null && !itemsAddedToBooking.isEmpty()) {
            m = new HashMap<>();
            sql = "Select f from ItemFee f where f.retired=false and f.item in :items order by f.id";
            m.put("items", itemsAddedToBooking);
            addedItemFees = itemFeeFacade.findByJpql(sql, m);
        }

        if (sessionFees != null) {
            selectedItemFees.addAll(sessionFees);
        }
        if (addedItemFees != null) {
            selectedItemFees.addAll(addedItemFees);
        }

        feeTotalForSelectedBill = 0.0;
        for (ItemFee tbf : selectedItemFees) {
            if (foriegn) {
                feeTotalForSelectedBill += tbf.getFfee();
            } else {
                feeTotalForSelectedBill += tbf.getFee();
            }
        }
    }

    @PostConstruct
    public void init() {
        fromDate = new Date();
        toDate = new Date();
        channelModel = new DefaultScheduleModel();

        Date tmpfromDate = viewScopeDataTransferController.getFromDate();
        Date tmptoDate = viewScopeDataTransferController.getToDate();
        if (tmpfromDate != null) {
            fromDate = tmpfromDate;
        }
        if (tmptoDate != null) {
            toDate = tmptoDate;
        }
        sessionInstanceFilter = viewScopeDataTransferController.getSessionInstanceFilter();

        needToFillSessionInstances = viewScopeDataTransferController.getNeedToFillSessionInstances();
        if (needToFillSessionInstances == null || needToFillSessionInstances != false) {
            listAndFilterSessionInstances();
        } else {
            sessionInstancesFiltered = viewScopeDataTransferController.getSessionsFiltered();
            if (sessionInstancesFiltered == null) {
                // Transfer controller carried no list (e.g. navigation back from a bill session); load it
                // without selecting the first row, so the transferred session set below is the one used
                loadSessionInstances(false);
                addBillSessionData();
            }
        }

        selectedSessionInstance = viewScopeDataTransferController.getSelectedSessionInstance();
        needToFillSessionInstanceDetails = viewScopeDataTransferController.getNeedToFillSessionInstanceDetails();
        if (needToFillSessionInstanceDetails == null || needToFillSessionInstanceDetails != false) {
            fillSessionInstanceDetails();
        }

        needToFillBillSessions = viewScopeDataTransferController.getNeedToFillBillSessions();
        if (needToFillBillSessions != null && needToFillBillSessions) {
            fillBillSessions();
        }
        selectedBillSession = viewScopeDataTransferController.getSelectedBillSession();
        needToFillBillSessionDetails = viewScopeDataTransferController.getNeedToFillBillSessionDetails();

        fillAdditionalFeesFromSelectedBillSession();

        if (Boolean.TRUE.equals(needToFillBillSessionDetails) && selectedBillSession != null) {
            fillBillSessionDetails();
            fillBaseFees();
        }

        if (viewScopeDataTransferController.getNeedToPrepareForNewBooking() != null && viewScopeDataTransferController.getNeedToPrepareForNewBooking()) {
            prepareForNewChannellingBill();
        }

        if (viewScopeDataTransferController.getNeedToFillMembershipDetails() != null && viewScopeDataTransferController.getNeedToFillMembershipDetails()) {
            patient = viewScopeDataTransferController.getPatient();
            paymentScheme = viewScopeDataTransferController.getPaymentScheme();
        }

        if ((needToFillSessionInstanceDetails == null || needToFillSessionInstanceDetails) && selectedSessionInstance != null) {
            // Totals (including the net total used for validation) must come from the transferred session's own fees
            calculateSelectedBillSessionTotal();
        }

        if (viewScopeDataTransferController.getNeedToFillFeeTotalsByBillFees() != null && viewScopeDataTransferController.getNeedToFillFeeTotalsByBillFees()) {
            if (getBillSession() != null) {
                // calculateSelectedBillSessionTotalForSettling();
                calculateSelectedBillSessionTotalForSettlingByBillFees();
            }
            viewScopeDataTransferController.setNeedToFillFeeTotalsByBillFees(false);
        }

        if (Boolean.TRUE.equals(viewScopeDataTransferController.getNeedToOpenChangePatientTab())) {
            viewScopeDataTransferController.setNeedToOpenChangePatientTab(false);
            if (isChangePatientTabAvailable()) {
                manageBookingTabIndex = CHANGE_PATIENT_TAB_INDEX;
            }
        }

    }

    // Mirrors the rendered condition of the "Change Patient" tab in manage_booking_by_date.xhtml
    private boolean isChangePatientTabAvailable() {
        if (selectedBillSession == null || selectedBillSession.getBill() == null) {
            return false;
        }
        return webUserController.hasPrivilege("ChannelBookingChange")
                && selectedBillSession.getBill().getBillTypeAtomic() != BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT;
    }

    public String navigateToChannelBookingFromMenuByDate() {
        Boolean opdBillingAfterShiftStart = sessionController.getApplicationPreference().isOpdBillingAftershiftStart();

        viewScopeDataTransferController.setFromDate(fromDate);
        viewScopeDataTransferController.setToDate(toDate);

        viewScopeDataTransferController.setNeedToFillBillSessions(false);
        viewScopeDataTransferController.setNeedToFillBillSessionDetails(false);
        viewScopeDataTransferController.setNeedToFillSessionInstances(true);
        viewScopeDataTransferController.setNeedToFillSessionInstanceDetails(true);
        viewScopeDataTransferController.setNeedToFillMembershipDetails(false);
        viewScopeDataTransferController.setNeedToPrepareForNewBooking(true);

        if (opdBillingAfterShiftStart) {
            financialTransactionController.findNonClosedShiftStartFundBillIsAvailable();
            if (financialTransactionController.getNonClosedShiftStartFundBill() != null) {
                fromDate = new Date();
                toDate = new Date();
//                listAndFilterSessionInstances();
                prepareForNewChannellingBill();
                return "/channel/channel_booking_by_date?faces-redirect=true";
            } else {
                JsfUtil.addStartShiftFirstMessageForRedirect();
                return "/cashier/index?faces-redirect=true";
            }
        } else {
            fromDate = new Date();
            toDate = new Date();
//            listAndFilterSessionInstances();
//            prepareForNewChannellingBill();
            return "/channel/channel_booking_by_date?faces-redirect=true";
        }

    }

    public String navigateToChannelBookingFromMenuByDateNew() {
        Boolean opdBillingAfterShiftStart = sessionController.getApplicationPreference().isOpdBillingAftershiftStart();

        viewScopeDataTransferController.setFromDate(fromDate);
        viewScopeDataTransferController.setToDate(toDate);

        viewScopeDataTransferController.setNeedToFillBillSessions(false);
        viewScopeDataTransferController.setNeedToFillBillSessionDetails(false);
        viewScopeDataTransferController.setNeedToFillSessionInstances(true);
        viewScopeDataTransferController.setNeedToFillSessionInstanceDetails(true);
        viewScopeDataTransferController.setNeedToFillMembershipDetails(false);
        viewScopeDataTransferController.setNeedToPrepareForNewBooking(true);

        if (opdBillingAfterShiftStart) {
            financialTransactionController.findNonClosedShiftStartFundBillIsAvailable();
            if (financialTransactionController.getNonClosedShiftStartFundBill() != null) {
                fromDate = new Date();
                toDate = new Date();
                listAndFilterSessionInstances();
                prepareForNewChannellingBill();
                return "/channel/channel_booking_by_date?faces-redirect=true";
            } else {
                JsfUtil.addStartShiftFirstMessageForRedirect();
                return "/cashier/index?faces-redirect=true";
            }
        } else {
            fromDate = new Date();
            toDate = new Date();
            listAndFilterSessionInstances();
            prepareForNewChannellingBill();
            return "/channel/channel_booking_by_date?faces-redirect=true";
        }

    }

    public String navigateToChannelBookingFromMembershipByDate(Patient pt, PaymentScheme ps) {

        if (pt == null) {
            JsfUtil.addErrorMessage("No Patient Selected");
            return "";
        }
        if (ps == null) {
            JsfUtil.addErrorMessage("No Membership");
            return "";
        }

        Boolean opdBillingAfterShiftStart = sessionController.getApplicationPreference().isOpdBillingAftershiftStart();

        viewScopeDataTransferController.setFromDate(fromDate);
        viewScopeDataTransferController.setToDate(toDate);
        viewScopeDataTransferController.setPatient(pt);
        viewScopeDataTransferController.setPaymentScheme(ps);

        viewScopeDataTransferController.setNeedToFillBillSessions(false);
        viewScopeDataTransferController.setNeedToFillBillSessionDetails(false);
        viewScopeDataTransferController.setNeedToFillSessionInstances(true);
        viewScopeDataTransferController.setNeedToFillSessionInstanceDetails(true);
        viewScopeDataTransferController.setNeedToFillMembershipDetails(true);
        viewScopeDataTransferController.setNeedToPrepareForNewBooking(true);

        if (opdBillingAfterShiftStart) {
            financialTransactionController.findNonClosedShiftStartFundBillIsAvailable();
            if (financialTransactionController.getNonClosedShiftStartFundBill() != null) {
                return "/channel/channel_booking_by_date?faces-redirect=true";
            } else {
                JsfUtil.addStartShiftFirstMessageForRedirect();
                return "/cashier/index?faces-redirect=true";
            }
        } else {
            return "/channel/channel_booking_by_date?faces-redirect=true";
        }

    }

    public UserPreference getDepartmentPreference() {
        return sessionController.getDepartmentPreference();
    }

    @Deprecated
    public String navigateToChannelBookingByDate() {
        fillBillSessions();
        prepareForNewChannellingBill();
        return null;
    }

    @Deprecated
    public String navigateToChannelQueueFromMenu() {
        sessionInstances = channelBean.listTodaysSesionInstances();
        return "/channel/channel_queue?faces-redirect=true";
    }

    @Deprecated
    public String navigateToChannelDisplayFromMenu() {
        sessionInstances = channelBean.listTodaysSessionInstances(true, false, false);
        return "/channel/channel_display?faces-redirect=true";
    }

    @Deprecated
    public String navigateToChannelQueueFromConsultantRoom() {
        sessionInstances = channelBean.listTodaysSesionInstances();
        return "/channel/channel_queue?faces-redirect=true";
    }

    @Deprecated
    public void listOngoingSesionInstances() {
        sessionInstances = channelBean.listSessionInstances(fromDate, toDate, true, null, null);
        filterSessionInstances();
    }

    @Deprecated
    public void listCompletedSesionInstances() {
        sessionInstances = channelBean.listSessionInstances(fromDate, toDate, null, true, null);
        filterSessionInstances();
    }

    @Deprecated
    public void listPendingSesionInstances() {
        sessionInstances = channelBean.listSessionInstances(fromDate, toDate, null, null, true);
        filterSessionInstances();
    }

    @Deprecated
    public void listCancelledSesionInstances() {
        sessionInstances = channelBean.listSessionInstances(fromDate, toDate, null, null, null, true);
        filterSessionInstances();
    }

    public void prepareForNewChannellingBill() {
        selectedBillSession = null;
        getSelectedBillSession();
        printPreview = false;
    }

    public String navigateToViewSessionData() {
        return "/channel/session_data?faces-redirect=true";
    }

    public String navigateToConsultantRoom() {
        return "/channel/consultant_room?faces-redirect=true";
    }

    public void loadSessionInstance() {
        sessionInstances = channelBean.listTodaysSessionInstances(true, false, false);
    }

    public String navigateToManageBookingFromChannelBooking(BillSession bs, SessionInstance ss) {
        if (bs == null || bs.getId() == null || ss == null) {
            JsfUtil.addErrorMessage("Please select a Patient");
            return "";
        }

        selectedBillSession = bs;
        selectedSessionInstance = ss;

        return navigateToManageBooking(bs);
    }

    public void callNextAppoinmentFromSessionInstance(BillSession bs) {

        if (bs != null) {
            bs.setNextInLine(true);
            billSessionFacade.edit(bs);
        }

    }

    public void completeAppoinmentFromSessionInstance(BillSession bs) {

        if (bs != null) {

            if (bs.getBill().getPaymentMethod() == PaymentMethod.OnCall) {
                if (bs.getBill().getPaidBill() == null) {
                    JsfUtil.addErrorMessage("Not a paid Appoinment");
                    return;
                }
            }

            bs.setCompleted(true);
            bs.setNextInLine(false);

            if (bs.getBill().getBillTypeAtomic() == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
                bs.getBill().getReferenceBill().getOnlineBooking().setOnlineBookingStatus(OnlineBookingStatus.COMPLETED);
                onlineBookingFacade.edit(bs.getBill().getReferenceBill().getOnlineBooking());
            }
            billSessionFacade.edit(bs);
        }

    }

    public void CancelCompleteAppoinmentFromSessionInstance(BillSession bs) {

        if (bs != null) {
            bs.setCompleted(false);
            bs.setNextInLine(false);
            if (bs.getBill().getBillTypeAtomic() == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
                bs.getBill().getReferenceBill().getOnlineBooking().setOnlineBookingStatus(OnlineBookingStatus.ACTIVE);
                onlineBookingFacade.edit(bs.getBill().getReferenceBill().getOnlineBooking());
            }
            billSessionFacade.edit(bs);
        }

    }

    public String navigateToChangePatient(BillSession bs) {
        String outcome = navigateToManageBooking(bs);
        if (outcome != null && !outcome.isEmpty()) {
            viewScopeDataTransferController.setNeedToOpenChangePatientTab(true);
        }
        return outcome;
    }

    public String navigateToManageBooking(BillSession bs) {
        selectedBillSession = bs;
        if (selectedBillSession == null) {
            JsfUtil.addErrorMessage("Please select a Patient");
            return "";
        }

        // Setting the properties in the viewScopeDataTransferController
        viewScopeDataTransferController.setSelectedBillSession(selectedBillSession);
        viewScopeDataTransferController.setSelectedSessionInstance(selectedSessionInstance);
        viewScopeDataTransferController.setSessionInstanceFilter(sessionInstanceFilter);
        viewScopeDataTransferController.setFromDate(fromDate);
        viewScopeDataTransferController.setToDate(toDate);

        viewScopeDataTransferController.setNeedToFillBillSessions(true);
        viewScopeDataTransferController.setNeedToFillBillSessionDetails(false);
        viewScopeDataTransferController.setNeedToFillSessionInstances(false);
        viewScopeDataTransferController.setNeedToFillSessionInstanceDetails(true);
        viewScopeDataTransferController.setNeedToFillMembershipDetails(false);
        viewScopeDataTransferController.setNeedToPrepareForNewBooking(false);
        printPreviewC = false;

        // calculate feeTotals by bill fees for settling
        Bill bill = getBillSession() != null ? getBillSession().getBill() : null;
        if (bill != null && bill.getBillType().getParent() == BillType.ChannelOnCall.getParent() && bill.getPaidAmount() == 0 && !bill.isCancelled()) {
            viewScopeDataTransferController.setNeedToFillFeeTotalsByBillFees(true);
        }

        if (configOptionApplicationController.getBooleanValueByKey("Automatically Load and Display the Refund Amount Upon Page Load")) {
            if (configOptionApplicationController.getBooleanValueByKey("Disable Hospital Fee Refunds")) {
                for (BillFee bf : autoLoadRefundFees(bs.getBill())) {
                    if (!(bf.getFee().getFeeType() == FeeType.OwnInstitution)) {
                        copyValue(bf);
                        calRefundTotal();
                        checkRefundTotal();
                    }
                }
            } else {
                for (BillFee bf : autoLoadRefundFees(bs.getBill())) {
                    copyValue(bf);
                    calRefundTotal();
                    checkRefundTotal();
                }
            }
        }

        // fillBaseFees();
        // fillSessionInstanceByDoctor();
        // calculateSelectedBillSessionTotal();
        return "/channel/manage_booking_by_date?faces-redirect=true";
    }

    public BillSession getBillSessionFromBill(Bill bill) {
        String sql = " select bs from BillSession bs "
                + " where bs.bill = :bill "
                + " and bs.retired = :ret"
                + " and bs.bill.retired = :ret ";

        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("bill", bill);

        return billSessionFacade.findFirstByJpql(sql, params);
    }

    // Get BillSession from Bill ID
    public BillSession getBillSessionFromBillId(Long billId) {
        String sql = " select bs from BillSession bs "
                + " where bs.bill.id = :bill "
                + " and bs.retired = :ret"
                + " and bs.bill.retired = :ret ";

        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("bill", billId);

        return billSessionFacade.findFirstByJpql(sql, params);
    }

    public String navigateToViewBillSession(BillSession bs) {

        selectedBillSession = bs;
        setSelectedSessionInstance(selectedBillSession.getSessionInstance());
        if (selectedBillSession == null) {
            JsfUtil.addErrorMessage("Please select a Patient");
            return "";
        }

        // Setting the properties in the viewScopeDataTransferController
        viewScopeDataTransferController.setSelectedBillSession(selectedBillSession);
        viewScopeDataTransferController.setSelectedSessionInstance(getSelectedSessionInstance());
        viewScopeDataTransferController.setSessionInstanceFilter(sessionInstanceFilter);
        viewScopeDataTransferController.setFromDate(fromDate);
        viewScopeDataTransferController.setToDate(toDate);

        viewScopeDataTransferController.setNeedToFillBillSessionDetails(false);
        viewScopeDataTransferController.setNeedToFillMembershipDetails(false);
        viewScopeDataTransferController.setNeedToPrepareForNewBooking(false);
        printPreviewC = false;

        // calculate feeTotals by bill fees for settling
        Bill bill = getBillSession() != null ? getBillSession().getBill() : null;
        if (bill != null && bill.getBillType().getParent() == BillType.ChannelOnCall.getParent() && bill.getPaidAmount() == 0 && !bill.isCancelled()) {
            viewScopeDataTransferController.setNeedToFillFeeTotalsByBillFees(true);
        }
        
        if (configOptionApplicationController.getBooleanValueByKey("Automatically Load and Display the Refund Amount Upon Page Load")) {
            if (configOptionApplicationController.getBooleanValueByKey("Disable Hospital Fee Refunds")) {
                for (BillFee bf : autoLoadRefundFees(bs.getBill())) {
                    if (!(bf.getFee().getFeeType() == FeeType.OwnInstitution)) {
                        copyValue(bf);
                        calRefundTotal();
                        checkRefundTotal();
                    }
                }
            } else {
                for (BillFee bf : autoLoadRefundFees(bs.getBill())) {
                    copyValue(bf);
                    calRefundTotal();
                    checkRefundTotal();
                }
            }
        }
        fillBaseFees();
        calculateSelectedBillSessionTotal();
        return "/channel/manage_booking_by_date?faces-redirect=true";
    }

    public void markBillSessionForAbsent() {
        if (getSelectedBillSession() == null) {
            JsfUtil.addErrorMessage("Select Patient First !");
            return;
        }
        getSelectedBillSession().setAbsent(true);
        getSelectedBillSession().setAbsentMarkedAt(new Date());
        getSelectedBillSession().setAbsentMarkedUser(sessionController.getLoggedUser());
        if (getSelectedBillSession().getBill().getBillTypeAtomic() == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
            getSelectedBillSession().getBill().getReferenceBill().getOnlineBooking().setAbsent(true);
            getSelectedBillSession().getBill().getReferenceBill().getOnlineBooking().setOnlineBookingStatus(OnlineBookingStatus.ABSENT);
            getOnlineBookingFacade().edit(getSelectedBillSession().getBill().getReferenceBill().getOnlineBooking());
        }
        billSessionFacade.edit(getSelectedBillSession());
    }

    public void markBillSessionForAbsent(BillSession bs) {
        if (bs == null) {
            JsfUtil.addErrorMessage("Select Patient First !");
            return;
        }
        if (!bs.isAbsent()) {
            bs.setNextInLine(false);
            bs.setCompleted(false);
            bs.setAbsent(true);
            bs.setAbsentMarkedAt(new Date());
            bs.setAbsentMarkedUser(sessionController.getLoggedUser());
            if (bs.getBill().getBillTypeAtomic() == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
                bs.getBill().getReferenceBill().getOnlineBooking().setAbsent(true);
                bs.getBill().getReferenceBill().getOnlineBooking().setOnlineBookingStatus(OnlineBookingStatus.ABSENT);
                getOnlineBookingFacade().edit(bs.getBill().getReferenceBill().getOnlineBooking());
            }
            if (bs.getBill().getPaymentMethod() == PaymentMethod.OnCall) {
                if (bs.getPaidBillSession() != null) {
                    bs.getPaidBillSession().setAbsent(true);
                    billSessionFacade.edit(bs.getPaidBillSession());
                }
            }
        } else if (bs.isAbsent()) {
            bs.setAbsent(false);
            if (bs.getBill().getBillTypeAtomic() == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
                bs.getBill().getReferenceBill().getOnlineBooking().setAbsent(false);
                bs.getBill().getReferenceBill().getOnlineBooking().setOnlineBookingStatus(OnlineBookingStatus.ACTIVE);
                getOnlineBookingFacade().edit(bs.getBill().getReferenceBill().getOnlineBooking());
            }
            if (bs.getBill().getPaymentMethod() == PaymentMethod.OnCall) {
                if (bs.getPaidBillSession() != null) {
                    bs.getPaidBillSession().setAbsent(false);
                    billSessionFacade.edit(bs.getPaidBillSession());
                }
            }
        }

        billSessionFacade.edit(bs);
    }

    public void unMarkBillSessionForAbsent() {
        if (getSelectedBillSession() == null) {
            JsfUtil.addErrorMessage("Select Patient First !");
            return;
        }
        getSelectedBillSession().setAbsent(false);
        getSelectedBillSession().setAbsentUnmarkedAt(new Date());
        getSelectedBillSession().setAbsentUnmarkedUser(sessionController.getLoggedUser());
        billSessionFacade.edit(getSelectedBillSession());
    }

    public String navigateToOpdBilling(BillSession bs) {
        selectedBillSession = bs;
        if (selectedBillSession == null) {
            JsfUtil.addErrorMessage("Please select a Patient");
            return "";
        }
        // Setting the properties in the viewScopeDataTransferController
        viewScopeDataTransferController.setSelectedBillSession(selectedBillSession);
        viewScopeDataTransferController.setNeedToCreateOpdBillForChannellingBillSession(true);
        viewScopeDataTransferController.setNeedToFillBillSessions(false);
        viewScopeDataTransferController.setNeedToFillBillSessionDetails(false);
        viewScopeDataTransferController.setNeedToFillMembershipDetails(false);
        viewScopeDataTransferController.setNeedToPrepareForNewBooking(false);

        return opdBillController.navigateToNewOpdBillFromChannelling();
    }

    public void fillBillSessionDetails() {
        if (selectedBillSession == null) {
            JsfUtil.addErrorMessage("Selected Bill Session is Null");
            return;
        }
        if (selectedBillSession.getBill() == null) {
            JsfUtil.addErrorMessage("Selected Bill Session is Null");
            return;
        }
        if (selectedBillSession.getBill().getBillItems() == null) {
            selectedBillSession.getBill().setBillItems(billController.billItemsOfBill(selectedBillSession.getBill()));
        }
        if (selectedBillSession.getBill().getBillItems() == null) {
            JsfUtil.addErrorMessage("Bill Items Null");
            return;
        }
        if (selectedBillSession.getBill().getBillItems().isEmpty()) {
            JsfUtil.addErrorMessage("No Bill Items");
            return;
        }

        if (selectedBillSession.getBill().getBillFees() == null) {
            selectedBillSession.getBill().setBillFees(billController.billFeesOfBill(selectedBillSession.getBill()));
        }

        if (selectedBillSession.getBill().getBillFees() == null) {
            JsfUtil.addErrorMessage("Bill Fees Null");
            return;
        }

        if (selectedBillSession.getBill().getBillFees().isEmpty()) {
            JsfUtil.addErrorMessage("No Bill Fees");
            return;
        }
        setPrintPreview(false);
    }

    public String navigateBackToBookingsFromSessionInstance() {
        viewScopeDataTransferController.setSelectedSessionInstance(selectedSessionInstance);
        viewScopeDataTransferController.setSelectedBillSession(selectedBillSession);
        viewScopeDataTransferController.setSessionInstanceFilter(sessionInstanceFilter);
        viewScopeDataTransferController.setFromDate(fromDate);
        viewScopeDataTransferController.setToDate(toDate);

        viewScopeDataTransferController.setNeedToFillBillSessions(false);
        viewScopeDataTransferController.setNeedToFillBillSessionDetails(false);
        viewScopeDataTransferController.setNeedToFillSessionInstances(true);
        viewScopeDataTransferController.setNeedToFillSessionInstanceDetails(true);
        viewScopeDataTransferController.setNeedToFillMembershipDetails(false);
        viewScopeDataTransferController.setNeedToPrepareForNewBooking(true);

        return "/channel/channel_booking_by_date?faces-redirect=true";
    }

    public String navigateBackToBookingsFromProfPay() {
        viewScopeDataTransferController.setSelectedSessionInstance(selectedSessionInstance);
        viewScopeDataTransferController.setSelectedBillSession(selectedBillSession);
        viewScopeDataTransferController.setSessionInstanceFilter(sessionInstanceFilter);
        viewScopeDataTransferController.setFromDate(fromDate);
        viewScopeDataTransferController.setToDate(toDate);
        channelStaffPaymentBillController.makenull();

        viewScopeDataTransferController.setNeedToFillBillSessions(false);
        viewScopeDataTransferController.setNeedToFillBillSessionDetails(false);
        viewScopeDataTransferController.setNeedToFillSessionInstances(true);
        viewScopeDataTransferController.setNeedToFillSessionInstanceDetails(true);
        viewScopeDataTransferController.setNeedToFillMembershipDetails(false);
        viewScopeDataTransferController.setNeedToPrepareForNewBooking(true);

        return "/channel/channel_booking_by_date?faces-redirect=true";
    }

    public String navigateBackToBookingsFromBillSession() {
        viewScopeDataTransferController.setSelectedBillSession(selectedBillSession);
        if (printingBill != null) {
            viewScopeDataTransferController.setSelectedSessionInstance(printingBill.getSingleBillSession().getSessionInstance());
        }

        viewScopeDataTransferController.setSessionInstanceFilter(sessionInstanceFilter);
        viewScopeDataTransferController.setFromDate(fromDate);
        viewScopeDataTransferController.setToDate(toDate);

        viewScopeDataTransferController.setNeedToFillBillSessions(false);
        viewScopeDataTransferController.setNeedToFillBillSessionDetails(false);
        viewScopeDataTransferController.setNeedToFillSessionInstances(false);
        viewScopeDataTransferController.setNeedToFillSessionInstanceDetails(true);
        viewScopeDataTransferController.setNeedToFillMembershipDetails(false);
        viewScopeDataTransferController.setNeedToPrepareForNewBooking(true);

        return "/channel/channel_booking_by_date?faces-redirect=true";
    }

    public String navigateBackToBookingsLoagingBillSessions() {
        fillBillSessions();
        return "/channel/channel_booking?faces-redirect=true";
    }

    public String navigateToManageSessionQueueAtConsultantRoom() {
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("Not Selected");
            return null;
        }
        fillBillSessions();
        fillSessionActivities();
        return "/channel/channel_queue_session?faces-redirect=true";
    }

    public String navigateBackToManageSessionQueueAtConsultantRoom() {
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("Not Selected");
            return null;
        }
        return "/channel/channel_queue_session?faces-redirect=true";
    }

    public String navigateToDisplatSessionQueueAtConsultantRoom() {
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("Not Selected");
            return null;
        }
        fillBillSessions();
        return "/channel/channel_queue_display?faces-redirect=true";
    }

    public String navigateToNurseView() {
        if (preSet()) {
            getChannelReportController().fillNurseView();
            return "/channel/channel_views/channel_nurse_view?faces-redirect=true";
        } else {
            return "";
        }
    }

    public String navigateToNurseViewWithItems() {
        if (preSet()) {
            getChannelReportController().fillNurseView();
            return "/channel/channel_views/channel_nurse_view_with_items?faces-redirect=true";
        } else {
            return "";
        }
    }

    public String navigateToDoctorView() {
        if (preSet()) {
            getChannelReportController().fillDoctorView();
            return "/channel/channel_views/channel_doctor_view?faces-redirect=true";
        } else {
            return "";
        }
    }

    /**
     * Doctor fee the Doctor View counts for a booking: the fee of a paid booking
     * that is not cancelled or refunded, and not absent unless the session is
     * non-refundable. Any other booking shows only its status, so it counts 0.
     */
    public double doctorViewStaffFee(BillSession bs) {
        if (!isPayableInDoctorView(bs)) {
            return 0.0;
        }
        return bs.getBill().getStaffFee();
    }

    private boolean isPayableInDoctorView(BillSession bs) {
        if (bs == null || bs.getBill() == null) {
            return false;
        }
        Bill b = bs.getBill();
        if (b.getBalance() != 0.0 || b.isCancelled() || b.isRefunded()) {
            return false;
        }
        boolean nonRefundableSession = bs.getServiceSession() != null
                && bs.getServiceSession().getOriginatingSession() != null
                && !bs.getServiceSession().getOriginatingSession().isRefundable();
        return nonRefundableSession || !bs.isAbsent();
    }

    public double getDoctorViewStaffFeeTotal() {
        double total = 0.0;
        if (billSessions != null) {
            for (BillSession bs : billSessions) {
                total += doctorViewStaffFee(bs);
            }
        }
        return total;
    }

    /**
     * Opens the A4 landscape print view of the Doctor View for the selected
     * session. The print page reloads the session's bookings itself.
     */
    public String navigateToDoctorViewPrint() {
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("No session selected");
            return null;
        }
        viewScopeDataTransferController.setSelectedSessionInstance(selectedSessionInstance);
        viewScopeDataTransferController.setSessionInstanceFilter(sessionInstanceFilter);
        viewScopeDataTransferController.setFromDate(fromDate);
        viewScopeDataTransferController.setToDate(toDate);
        viewScopeDataTransferController.setSessionsFiltered(sessionInstancesFiltered);
        viewScopeDataTransferController.setNeedToFillSessionInstances(false);
        viewScopeDataTransferController.setNeedToFillSessionInstanceDetails(false);
        viewScopeDataTransferController.setNeedToFillBillSessions(true);
        viewScopeDataTransferController.setSelectedBillSession(null);
        viewScopeDataTransferController.setNeedToFillBillSessionDetails(false);
        viewScopeDataTransferController.setNeedToFillMembershipDetails(false);
        viewScopeDataTransferController.setNeedToPrepareForNewBooking(false);
        return "/channel/channel_views/session_doctor_view_print?faces-redirect=true";
    }

    public String navigateToSessionView() {
        if (preSet()) {
            getChannelReportController().fillNurseView();
            return "/channel/channel_session_view?faces-redirect=true";
        } else {
            return "";
        }
    }

    public String navigateToPhoneView() {
        if (preSet()) {
            getChannelReportController().fillNurseView();
            return "/channel/channel_phone_view?faces-redirect=true";
        } else {
            return "";
        }
    }

    public String navigateToUserView() {
        if (preSet()) {
            getChannelReportController().fillDoctorView();
            return "/channel/channel_views/channel_user_view?faces-redirect=true";
        } else {
            return "";
        }
    }

    public String navigateToAllDoctorView() {
        return "/channel/channel_views/channel_patient_view_today?faces-redirect=true";
    }

    public String navigateToAllPatientView() {
        return "/channel/channel_user_view?faces-redirect=true";
    }

    /**
     * Refuses a cancel or refund on the old session of a rescheduled booking.
     */
    private boolean refuseRescheduledAwaySession() {
        if (ChannelRescheduleRules.isRescheduledAway(selectedBillSession)) {
            JsfUtil.addErrorMessage(ChannelRescheduleRules.RESCHEDULED_AWAY_MESSAGE);
            return true;
        }
        return false;
    }

    public OnlineBooking getSelectedOnlineBooking() {
        return ChannelRescheduleRules.onlineBookingOf(selectedBillSession);
    }

    public void channelBookingCancel() {
        // The old session of a rescheduled booking must not be cancelled or refunded (money moved to the new session).
        if (refuseRescheduledAwaySession()) {
            return;
        }
        if (selectedBillSession != null && com.divudi.core.util.CancellationBillCheck.refuse(selectedBillSession.getBill())) {
            return;
        }

        if (selectedBillSession.getBill() instanceof RefundBill) {
            JsfUtil.addErrorMessage("This is a Refund Bill. Cant cancel it.");
            return;
        }

        // Multiple Payment Methods cancel: no credit method, and the lines add up to the cancel amount (#26378)
        if (!isOnlineBookingSelected()) {
            String cancelMethodError = methodNotAllowedError(getCancelPaymentMethod(), true);
            if (cancelMethodError != null) {
                JsfUtil.addErrorMessage(cancelMethodError);
                return;
            }
        }
        if (!isOnlineBookingSelected() && getCancelPaymentMethod() == PaymentMethod.MultiplePaymentMethods) {
            String multipleCancelError = splitLinesError(SplitPurpose.CANCEL, getCancelAmount());
            if (multipleCancelError == null) {
                multipleCancelError = splitDrawerError();
            }
            if (multipleCancelError != null) {
                JsfUtil.addErrorMessage(multipleCancelError);
                return;
            }
        }

        if (getCancelPaymentMethod() != null) {
            if (getCancelPaymentMethod() == Cash) {
                double drawerBalance = financialTransactionController.getLoggedUserDrawer().getCashInHandValue();
                double paymentAmount = selectedBillSession.getBill().getPaidAmount();
                if (configOptionApplicationController.getBooleanValueByKey("Enable Drawer Manegment", true)) {
                    if (drawerBalance < paymentAmount) {
                        JsfUtil.addErrorMessage("Not enough cash in your drawer to make this payment");
                        return;
                    }
                }
            } else if (getCancelPaymentMethod() == PaymentMethod.Card && !isOnlineBookingSelected()
                    && configOptionApplicationController.getBooleanValueByKey("Enable Drawer Manegment", true)
                    && !MultiplePaymentSplitService.drawerCovers(financialTransactionController.getLoggedUserDrawer().getCardInHandValue(), getCancelAmount())) {
                // A booking paid by Card now cancels with Card by default: check the card drawer as for Cash (#26378)
                JsfUtil.addErrorMessage("Not enough card value in your drawer to make this payment");
                return;
            }
        }

        if (selectedBillSession.getBill().getBillType() == BillType.ChannelAgent || selectedBillSession.getBill().getBillTypeAtomic() == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
            cancelAgentPaidBill();
            return;
        }
        if (selectedBillSession.getBill().getBillType().getParent() == BillType.ChannelCashFlow && selectedBillSession.getBill().getBillType() != BillType.ChannelAgent) {
            cancelCashFlowBill();
            return;
        }
        if ((selectedBillSession.getBill().getBillType() == BillType.ChannelOnCall || selectedBillSession.getBill().getBillType() == BillType.ChannelStaff) && selectedBillSession.getBill().getPaidBill() == null) {
            cancelBookingBill();
            return;
        }
        if (selectedBillSession.getBill().getBillType().getParent() == BillType.ChannelCreditFlow && selectedBillSession.getBill().getBillType() != BillType.ChannelAgent) {
            if (selectedBillSession.getBill().getPaidAmount() == 0) {
                JsfUtil.addErrorMessage("Can't Cancel. No Payments");
            } else {
                cancelCreditPaidBill();
                return;
            }
        }
    }
    @EJB
    private OnlineBookingFacade onlineBookingFacade;

    public OnlineBookingFacade getOnlineBookingFacade() {
        return onlineBookingFacade;
    }

    public void setOnlineBookingFacade(OnlineBookingFacade onlineBookingFacade) {
        this.onlineBookingFacade = onlineBookingFacade;
    }

    public void cancelAgentPaidBill() {
        // The old session of a rescheduled booking must not be cancelled or refunded (money moved to the new session).
        if (refuseRescheduledAwaySession()) {
            return;
        }
        if (getBillSession() != null && com.divudi.core.util.CancellationBillCheck.refuse(getBillSession().getBill())) {
            return;
        }
        if (getBillSession() == null) {
            JsfUtil.addErrorMessage("No BillSession");
            return;
        }

        if (getBillSession().getBill() == null) {
            JsfUtil.addErrorMessage("No Bill To Cancel");
            return;
        }

        if (getBillSession().getPaidBillSession() == null) {
            if (getBillSession().getBillItem().getBill().getBalance() == 0.0) {
                getBillSession().setPaidBillSession(getBillSession());
            } else {
                JsfUtil.addErrorMessage("No Paid. Can not cancel.");
                return;
            }
        }

        if (getBillSession().getPaidBillSession().getBill() == null) {
            JsfUtil.addErrorMessage("No Paid Paid Bill Session");
            return;
        }

        if (getBillSession().getPaidBillSession().getBill().isRefunded()) {
            JsfUtil.addErrorMessage("Already Refunded");
            return;
        }

        if (getBillSession().getPaidBillSession().getBill().isCancelled()) {
            JsfUtil.addErrorMessage("Already Cancelled");
            return;
        }

        if (getCancelPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Select Payment Method");
            return;
        }
        if (getComment() == null || getComment().trim().equals("")) {
            JsfUtil.addErrorMessage("Please enter a comment");
            return;
        }

        //cancel(getBillSession().getPaidBillSession().getBill(), getBillSession().getPaidBillSession().getBillItem(), getBillSession().getPaidBillSession());
        cancel(getBillSession().getBill(), getBillSession().getBillItem(), getBillSession());

        if (getBillSession().getBill().getCancelledBill() == null) {
            return;
        }

        // An eChannelling booking that staff rescheduled has a new bill; its online origin bill still owns the booking.
        Bill onlineOriginBill = BillSession.onlineOriginBill(getBillSession());
        if (onlineOriginBill != null) {
            Bill refundBill = getBillSession().getBill().getCancelledBill();
            if (onlineOriginBill != getBillSession().getBill()) {
                onlineOriginBill.setCancelled(true);
                if (onlineOriginBill.getCancelledBill() == null) {
                    onlineOriginBill.setCancelledBill(refundBill);
                }
                getBillFacade().edit(onlineOriginBill);
            }
            onlineOriginBill.getReferenceBill().setCancelled(true);
            refundBill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT_ONLINE_BOOKING);
            OnlineBooking booking = onlineOriginBill.getReferenceBill().getOnlineBooking();
            booking.setOnlineBookingStatus(OnlineBookingStatus.DOCTOR_CANCELED);
            booking.setCanceled(true);
            booking.setCancelledBy("From system : " + getSessionController().getLoggedUser().getName());
            onlineBookingFacade.edit(booking);
            getBillFacade().edit(onlineOriginBill.getReferenceBill());
            getBillFacade().edit(refundBill);
        }
        sendSmsOnChannelCancellationBookings();
        cancelPaymentMethod = null;
        comment = null;
        printPreviewC = true;
    }

    public void cancelCashFlowBill() {
        // The old session of a rescheduled booking must not be cancelled or refunded (money moved to the new session).
        if (refuseRescheduledAwaySession()) {
            return;
        }
        if (getBillSession() != null && com.divudi.core.util.CancellationBillCheck.refuse(getBillSession().getBill())) {
            return;
        }
        if (errorCheckCancelling()) {
            return;
        }

        cancel(getBillSession().getBill(), getBillSession().getBillItem(), getBillSession());
        sendSmsOnChannelCancellationBookings();
        comment = null;
        printPreviewC = true;
    }

    public void cancelBookingBill() {
        // The old session of a rescheduled booking must not be cancelled or refunded (money moved to the new session).
        if (refuseRescheduledAwaySession()) {
            return;
        }
        if (getBillSession() != null && com.divudi.core.util.CancellationBillCheck.refuse(getBillSession().getBill())) {
            return;
        }
//        System.out.println("Error check Start");
        if (errorCheckCancelling()) {
            return;
        }

//        System.out.println("Error check End");
        CancelledBill cb = createCancelBill1(getBillSession().getBill());
        BillItem cItem = cancelBillItems(getBillSession().getBillItem(), cb);
        BillSession cbs = cancelBillSession(getBillSession(), cb, cItem);
        getBillSession().getBill().setCancelled(true);
        getBillSession().getBill().setCancelledBill(cb);
        getBillFacade().edit(getBillSession().getBill());
        getBillSession().setReferenceBillSession(cbs);
        billSessionFacade.edit(selectedBillSession);

        if (cancelPaymentMethod == PaymentMethod.Staff) {
//            System.out.println("Staff");
//            System.out.println("Before Balance = " + getBillSession().getBill().getToStaff().getCurrentCreditValue());
            getBillSession().getBill().getToStaff().setCurrentCreditValue(Math.abs(getBillSession().getBill().getToStaff().getCurrentCreditValue()) - Math.abs(getBillSession().getBill().getNetTotal()));
            staffFacade.edit(getBillSession().getBill().getToStaff());
//            System.out.println("Before Balance = " + getBillSession().getBill().getToStaff().getCurrentCreditValue());
//            System.out.println("Staff Credit Balance Updated");
        }

        sendSmsOnChannelCancellationBookings();
        comment = null;
        printPreviewC = true;
    }

    private BillItem cancelBillItems(BillItem bi, CancelledBill can) {

        BillItem b = new BillItem();
        b.setBill(can);
        b.copy(bi);
        b.invertValue(bi);
        b.setCreatedAt(new Date());
        b.setCreater(getSessionController().getLoggedUser());

        getBillItemFacade().create(b);
        String sql = "Select bf From BillFee bf where bf.retired=false and bf.billItem.id=" + bi.getId();
        List<BillFee> tmp = getBillFeeFacade().findByJpql(sql);
        cancelBillFee(can, b, tmp);

        return b;
    }

    private BillSession cancelBillSession(BillSession selectedBillSession, CancelledBill can, BillItem canBillItem) {
        BillSession bs = new BillSession();
        bs.copy(selectedBillSession);
        bs.setBill(can);
        bs.setBillItem(canBillItem);
        bs.setCreatedAt(new Date());
        bs.setCreater(getSessionController().getLoggedUser());
        getBillSessionFacade().create(bs);

        can.setSingleBillSession(bs);
        getBillFacade().edit(can);
        return bs;
    }

    private boolean errorCheckCancelling() {
        if (getBillSession() == null) {
            return true;
        }

        if (getCancelPaymentMethod() == PaymentMethod.Staff) {
            if (getBillSession().getBill().getToStaff() == null) {
                JsfUtil.addErrorMessage("Can't Cancel Bill under Staff Method");
                return true;
            }
        }
        if (getCancelPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Can't Cancel Bill Without a Payement method");
            return true;
        }

//        if (getCancelPaymentMethod() == PaymentMethod.MultiplePaymentMethods) {
//            JsfUtil.addErrorMessage("Can't Cancel Bill under Multiple Payment method");
//            return true;
//        }
        if (getBillSession().getBill().isCancelled()) {
            JsfUtil.addErrorMessage("Already Cancelled");
            return true;
        }

        if (getBillSession().getBill().isRefunded()) {
            JsfUtil.addErrorMessage("Already Refunded");
            return true;
        }

        if (checkPaid()) {
            JsfUtil.addErrorMessage("Doctor Payment has paid");
            return true;
        }
        if (getComment() == null || getComment().trim().equals("")) {
            JsfUtil.addErrorMessage("Please enter a comment");
            return true;
        }
        return false;
    }

    public boolean checkPaid() {
        String sql = "SELECT bf FROM BillFee bf where bf.retired=false and bf.bill.id=" + getBillSession().getBill().getId();
        List<BillFee> tempFe = getBillFeeFacade().findByJpql(sql);

        for (BillFee f : tempFe) {
            if (f.getPaidValue() != 0.0) {
                return true;
            }

        }
        return false;
    }

    public void cancelCreditPaidBill() {
        // The old session of a rescheduled booking must not be cancelled or refunded (money moved to the new session).
        if (refuseRescheduledAwaySession()) {
            return;
        }
        if (getBillSession() != null && com.divudi.core.util.CancellationBillCheck.refuse(getBillSession().getBill())) {
            return;
        }
        if (getBillSession() == null) {
            JsfUtil.addErrorMessage("No BillSession");
            return;
        }
        if (getBillSession().getBill() == null) {
            JsfUtil.addErrorMessage("No Bill To Cancel");
            return;
        }
        if (getBillSession().getPaidBillSession() == null) {
            JsfUtil.addErrorMessage("No Paid Paid Bill Session");
            return;
        }
        if (getBillSession().getPaidBillSession().getBill() == null) {
            JsfUtil.addErrorMessage("No Paid Paid Bill Session");
            return;
        }
        if (getBillSession().getPaidBillSession().getBill().isRefunded()) {
            JsfUtil.addErrorMessage("Already Refunded");
            return;
        }
        if (getBillSession().getPaidBillSession().getBill().isCancelled()) {
            JsfUtil.addErrorMessage("Already Cancelled");
            return;
        }
        if (getComment() == null || getComment().trim().equals("")) {
            JsfUtil.addErrorMessage("Please enter a comment");
            return;
        }
        //cancel1(getBillSession().getPaidBillSession().getBill(), getBillSession().getPaidBillSession().getBillItem(), getBillSession().getPaidBillSession());
        cancel(getBillSession().getBill(), getBillSession().getBillItem(), getBillSession());
        sendSmsOnChannelCancellationBookings();
        comment = null;
        printPreviewC = true;
    }

    public void cancel(Bill bill, BillItem billItem, BillSession billSession) {
        if (errorCheckCancelling()) {
            return;
        }

        if ((bill.getBillType() == BillType.ChannelCash || bill.getBillType() == BillType.ChannelAgent) && bill.getPaidBill() == null) {
            bill.setPaidBill(bill);
            billFacade.edit(bill);
        } else if (bill.getPaidBill() == null) {
            bill.setPaidBill(bill);
        }

        //dr. buddhika said
        if (bill.getPaidBill() == null) {
            return;
        }

        // An online booking keeps its rule. Other bookings send the lines of Multiple Payment Methods on (#26378).
        if (cancelPaymentMethod == PaymentMethod.MultiplePaymentMethods && isOnlineBookingSelected()) {
            cancelPaymentMethod = null;
        }

        if (bill.getPaidBill().equals(bill)) {
            CancelledBill cb = createCancelCashBill(bill);
            List<Payment> payments = channelService.createPaymentForChannelAppoinmentCancellation(cb, cancelPaymentMethod, getPaymentMethodData(), getSessionController());
            //Payment p = createPaymentForCancellationsAndRefunds(cb, cb.getPaymentMethod());
            if (cancelPaymentMethod != PaymentMethod.Agent && cancelPaymentMethod != PaymentMethod.OnlineBookingAgent) {
                drawerController.updateDrawerForOuts(payments);
            }

            BillItem cItem = cancelBillItems(billItem, cb);
            BillSession cbs = cancelBillSession(billSession, cb, cItem);
            bill.setCancelled(true);
            bill.setCancelledBill(cb);
            cb.setSingleBillSession(cbs);
            cItem = billItemFacade.findWithoutCache(cItem.getId());
            List<BillItem> billItems = new ArrayList<>();
            billItems.add(cItem);
            cb.setBillItems(billItems);

            getBillFacade().edit(bill);
            getBillFacade().edit(cb);

            if (bill.getPaymentMethod() == PaymentMethod.Agent) {
                if (cancelPaymentMethod == PaymentMethod.Agent) {
                    updateBallance(cb.getCreditCompany(), Math.abs(bill.getNetTotal()), HistoryType.ChannelBooking, cb, cItem, cbs, cbs.getBillItem().getAgentRefNo());
                }
            }

            // A booking cancelled as Staff Credit gives the credit back to the staff, once.
            // Cancelled with another method (for example Cash), the credit stays (#26378)
            if (bill.getPaymentMethod() == PaymentMethod.Staff && cancelPaymentMethod == PaymentMethod.Staff) {
                giveBackStaffCredit(bill.getToStaff(), Math.abs(cb.getNetTotal()));
            }

            //Update BillSession
            billSession.setReferenceBillSession(cbs);
            billSessionFacade.edit(billSession);

        } else {
            CancelledBill cb = createCancelBill(bill);
//            List<Payment> payments = channelService.createPaymentForChannelAppoinmentCancellation(cb, cancelPaymentMethod, getPaymentMethodData(), getSessionController());
//            //Payment p = createPaymentForCancellationsAndRefunds(cb, bill.getPaidBill().getPaymentMethod());
//            drawerController.updateDrawerForOuts(payments);
            BillItem cItem = cancelBillItems(billItem, cb);
            BillSession cbs = cancelBillSession(billSession, cb, cItem);
            bill.setCancelled(true);
            bill.setCancelledBill(cb);
            getBillFacade().edit(bill);
            billSession.setReferenceBillSession(cbs);
            billSessionFacade.edit(billSession);

            if (bill.getPaidBill() != null) {
                CancelledBill cpb = createCancelBill(bill.getPaidBill());
                cpb.setBillTypeAtomic(BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT);
                List<Payment> paymentsForPaidBill = channelService.createPaymentForChannelAppoinmentCancellation(cpb, cancelPaymentMethod, getPaymentMethodData(), getSessionController());
                //Payment p = createPaymentForCancellationsAndRefunds(cb, bill.getPaidBill().getPaymentMethod());
                drawerController.updateDrawerForOuts(paymentsForPaidBill);

                BillItem cpItem = cancelBillItems(bill.getPaidBill().getSingleBillItem(), cb);
                BillSession cpbs = cancelBillSession(billSession.getPaidBillSession(), cpb, cpItem);
                bill.getPaidBill().setCancelled(true);
                bill.getPaidBill().setCancelledBill(cpb);
                getBillFacade().edit(bill.getPaidBill());
                billSession.getPaidBillSession().setReferenceBillSession(cpbs);
                billSessionFacade.edit(billSession.getPaidBillSession());
                if (bill.getPaymentMethod() == PaymentMethod.Agent) {
                    if (cancelPaymentMethod == PaymentMethod.Agent) {
                        updateBallance(cb.getCreditCompany(), Math.abs(bill.getNetTotal()), HistoryType.ChannelBooking, cb, cItem, cbs, cbs.getBillItem().getAgentRefNo());
                    }
                }
            }

        }

        JsfUtil.addSuccessMessage("Channel Cancelled");

    }

    /**
     * Lowers the current credit of the staff by the amount. The booking raised
     * it with StaffService.updateStaffCredit; this undoes it on the staff
     * record read fresh from the database, so a stale copy is not saved.
     */
    private void giveBackStaffCredit(Staff staff, double amount) {
        if (staff == null || staff.getId() == null || amount == 0) {
            return;
        }
        Staff fresh = staffFacade.findWithoutCache(staff.getId());
        if (fresh == null) {
            return;
        }
        fresh.setCurrentCreditValue(ChannelRefundRules.creditAfterGiveBack(fresh.getCurrentCreditValue(), amount));
        staffFacade.edit(fresh);
    }

    public void cancel1(Bill bill, BillItem billItem, BillSession billSession) {
        if (errorCheckCancelling()) {
            return;
        }

        if ((bill.getBillType() == BillType.ChannelCash || bill.getBillType() == BillType.ChannelAgent) && bill.getPaidBill() == null) {
            bill.setPaidBill(bill);
            billFacade.edit(bill);
        } else if (bill.getPaidBill() == null) {
            bill.setPaidBill(bill);
        }

        //dr. buddhika said
        if (bill.getPaidBill() == null) {
            return;
        }

        if (bill.getPaidBill().equals(bill)) {
            CancelledBill cb = createCancelCashBill1(bill);
            BillItem cItem = cancelBillItems(billItem, cb);
            BillSession cbs = cancelBillSession(billSession, cb, cItem);
            bill.setCancelled(true);
            bill.setCancelledBill(cb);
            getBillFacade().edit(bill);

            if (bill.getPaymentMethod() == PaymentMethod.Agent) {
                if (cancelPaymentMethod == PaymentMethod.Agent) {
                    updateBallance(cb.getCreditCompany(), Math.abs(bill.getNetTotal()), HistoryType.ChannelBooking, cb, cItem, cbs, cbs.getBillItem().getAgentRefNo());
                }
            }

            //Update BillSession
            billSession.setReferenceBillSession(cbs);
            billSessionFacade.edit(billSession);

        } else {
            CancelledBill cb = createCancelBill1(bill);
            BillItem cItem = cancelBillItems(billItem, cb);
            BillSession cbs = cancelBillSession(billSession, cb, cItem);
            bill.setCancelled(true);
            bill.setCancelledBill(cb);
            getBillFacade().edit(bill);
            billSession.setReferenceBillSession(cbs);
            billSessionFacade.edit(billSession);

            CancelledBill cpb = createCancelBill(bill.getPaidBill());
            BillItem cpItem = cancelBillItems(bill.getPaidBill().getSingleBillItem(), cb);
            BillSession cpbs = cancelBillSession(billSession.getPaidBillSession(), cpb, cpItem);
            bill.getPaidBill().setCancelled(true);
            bill.getPaidBill().setCancelledBill(cpb);
            getBillFacade().edit(bill.getPaidBill());
            billSession.getPaidBillSession().setReferenceBillSession(cpbs);
            billSessionFacade.edit(billSession.getPaidBillSession());
            if (bill.getPaymentMethod() == PaymentMethod.Agent) {
                if (cancelPaymentMethod == PaymentMethod.Agent) {
                    updateBallance(cb.getCreditCompany(), Math.abs(bill.getNetTotal()), HistoryType.ChannelBooking, cb, cItem, cbs, cbs.getBillItem().getAgentRefNo());
                }
            }

        }

        JsfUtil.addSuccessMessage("Cancelled");

    }

    public void fetchRecentChannelBooks(Institution ins) {
        String sql;
        HashMap m = new HashMap();

        sql = "select a from AgentReferenceBook a "
                + " where a.retired=false "
                + " and a.institution=:ins"
                + " and a.deactivate=false "
                + " order by a.id desc ";

        m.put("ins", ins);

        List<AgentReferenceBook> agentReferenceBooks = agentReferenceBookFacade.findByJpql(sql, m, 5);
        if (agentReferenceBooks.size() > 0) {
            ins.setAgentReferenceBooks(agentReferenceBooks);
        }
    }

    private boolean errorCheckAgentValidate() {
        if (getSelectedSessionInstance() == null) {
            errorText = "Please Select Specility and Doctor.";
            JsfUtil.addErrorMessage("Please Select Specility and Doctor.");
            return true;
        }

        if (getSelectedSessionInstance().isDeactivated()) {
            errorText = "******** Doctor Leave day Can't Channel ********";
            JsfUtil.addErrorMessage("Doctor Leave day Can't Channel.");
            return true;
        }

        if (getSelectedSessionInstance().getOriginatingSession() == null) {
            errorText = "Please Select Session.";
            JsfUtil.addErrorMessage("Please Select Session");
            return true;
        }

        if (paymentMethod == PaymentMethod.Agent) {
            if (institution == null) {
                errorText = "Please select Agency";
                JsfUtil.addErrorMessage("Please select Agency");
                return true;
            }

            //To Do
//            if (institution.getBallance() - amount < 0 - institution.getAllowedCreditLimit()) {
//                errorText = "Agency Balance is Not Enough";
//                JsfUtil.addErrorMessage("Agency Balance is Not Enough");
//                return true;
//            }
        }

        ////System.out.println("getSessionController().getInstitutionPreference().isChannelWithOutReferenceNumber() = " + getSessionController().getInstitutionPreference().isChannelWithOutReferenceNumber());
        return false;
    }

    public void validateAgentBalance() {
        fetchRecentChannelBooks(institution);
        activeCreditLimitPannel = false;

        if (errorCheckAgentValidate()) {
            activeCreditLimitPannel = true;
            return;
        }

        if (isForiegn()) {
            if (getSelectedSessionInstance().getOriginatingSession().getTotalFfee() > (institution.getBallance() + institution.getAllowedCreditLimit())) {
                JsfUtil.addErrorMessage("Please Increase Credit Limit or Balance");
                activeCreditLimitPannel = true;
                return;
            }
        }

        if (!isForiegn()) {
            if (getSelectedSessionInstance().getOriginatingSession().getTotalFee() > (institution.getBallance() + institution.getAllowedCreditLimit())) {
                JsfUtil.addErrorMessage("Please Increase Credit Limit or Balance");
                activeCreditLimitPannel = true;
                return;
            }
        }
        setAgentRefNo("");
    }

    private CancelledBill createCancelBill(Bill bill) {
        CancelledBill cb = new CancelledBill();

        cb.copy(bill);
        cb.invertAndAssignValuesFromOtherBill(bill);
        cb.setBilledBill(bill);
        cb.setBillDate(new Date());
        cb.setBillTime(new Date());
        cb.setCreatedAt(new Date());
        cb.setCreater(getSessionController().getLoggedUser());
        cb.setDepartment(getSessionController().getLoggedUser().getDepartment());
        cb.setInstitution(getSessionController().getInstitution());
        cb.setComments(comment);

//        cb.setInsId(billNumberBean.institutionChannelBillNumberGenerator(sessionController.getInstitution(), cb));
        String insId = generateBillNumberInsId(cb);

        if (insId.equals("")) {
            return null;
        }
        cb.setInsId(insId);

        String deptId = generateBillNumberDeptId(cb);

        if (deptId.equals("")) {
            return null;
        }
        cb.setDeptId(deptId);
        cb.setBillTypeAtomic(BillTypeAtomic.CHANNEL_CANCELLATION_WITHOUT_PAYMENT);
        getBillFacade().create(cb);

        if (bill.getPaymentMethod() == PaymentMethod.Agent) {
            cb.setPaymentMethod(cancelPaymentMethod);
//            if (cancelPaymentMethod == PaymentMethod.Agent) {
//                updateBallance(cb.getCreditCompany(), Math.abs(bill.getNetTotal()), HistoryType.ChannelBooking, cb, selectedBillSession.getBillItem(), selectedBillSession, selectedBillSession.getBill().getReferralNumber());
//            }
        } else {
            if (cancelPaymentMethod != null) {
                cb.setPaymentMethod(cancelPaymentMethod);
            } else {
                cb.setPaymentMethod(bill.getPaymentMethod());
            }

        }

        getBillFacade().edit(cb);
        return cb;
    }

    private CancelledBill createCancelCashBill(Bill bill) {
        CancelledBill cb = new CancelledBill();

        cb.copy(bill);
        cb.setPaymentMethod(cancelPaymentMethod);
        cb.invertAndAssignValuesFromOtherBill(bill);
        cb.setBilledBill(bill);
        cb.setBillDate(new Date());
        cb.setBillTime(new Date());
        cb.setCreatedAt(new Date());
        cb.setCreater(getSessionController().getLoggedUser());
        cb.setDepartment(getSessionController().getLoggedUser().getDepartment());
        cb.setInstitution(getSessionController().getInstitution());
        cb.setComments(comment);

//        cb.setInsId(billNumberBean.institutionChannelBillNumberGenerator(sessionController.getInstitution(), cb));
        String insId = generateBillNumberInsId(cb);

        if (insId.equals("")) {
            return null;
        }
        cb.setInsId(insId);

        String deptId = generateBillNumberDeptId(cb);

        if (deptId.equals("")) {
            return null;
        }
        cb.setDeptId(deptId);
        if (bill.getBillTypeAtomic() == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
            cb.setBillTypeAtomic(BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT_ONLINE_BOOKING);
        } else {
            cb.setBillTypeAtomic(BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT);
        }
//        if (cancelPaymentMethod == PaymentMethod.OnlineBookingAgent) {
//            cb.setBillTypeAtomic(BillTypeAtomic.CHANNEL_CANCELLATION_WITHOUT_PAYMENT);
//        } else {
//            cb.setBillTypeAtomic(BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT);
//        }

        getBillFacade().create(cb);

//        if (bill.getPaymentMethod() == PaymentMethod.MultiplePaymentMethods) {
//            //cb.setPaymentMethod(cancelPaymentMethod);
//            //this is temp solution
//            cb.setPaymentMethod(PaymentMethod.Cash);
////            if (cancelPaymentMethod == PaymentMethod.Agent) {
////                updateBallance(cb.getCreditCompany(), Math.abs(bill.getNetTotal()), HistoryType.ChannelBooking, cb, selectedBillSession.getBillItem(), selectedBillSession, selectedBillSession.getBill().getReferralNumber());
////            }
//        } else if (bill.getPaymentMethod() == PaymentMethod.Card) {
//            cb.setPaymentMethod(bill.getPaymentMethod());
//        } else {
//            cb.setPaymentMethod(bill.getPaymentMethod());
//        }
        getBillFacade().edit(cb);
        return cb;
    }

    private CancelledBill createCancelBill1(Bill bill) {
        CancelledBill cb = new CancelledBill();

        cb.copy(bill);
        cb.invertAndAssignValuesFromOtherBill(bill);
        cb.setBilledBill(bill);
        cb.setBillDate(new Date());
        cb.setBillTime(new Date());
        cb.setCreatedAt(new Date());
        cb.setCreater(getSessionController().getLoggedUser());
        cb.setDepartment(getSessionController().getLoggedUser().getDepartment());
        cb.setInstitution(getSessionController().getInstitution());
        cb.setComments(comment);

//        cb.setInsId(billNumberBean.institutionChannelBillNumberGenerator(sessionController.getInstitution(), cb));
        String insId = generateBillNumberInsId(cb);

        if (insId.equals("")) {
            return null;
        }
        cb.setInsId(insId);

        String deptId = generateBillNumberDeptId(cb);

        if (deptId.equals("")) {
            return null;
        }
        cb.setDeptId(deptId);
        getBillFacade().create(cb);

        if (bill.getPaymentMethod() == PaymentMethod.Agent) {
            cb.setPaymentMethod(cancelPaymentMethod);
//            if (cancelPaymentMethod == PaymentMethod.Agent) {
//                updateBallance(cb.getCreditCompany(), Math.abs(bill.getNetTotal()), HistoryType.ChannelBooking, cb, selectedBillSession.getBillItem(), selectedBillSession, selectedBillSession.getBill().getReferralNumber());
//            }
        } else {
            cb.setPaymentMethod(bill.getPaymentMethod());
        }

        getBillFacade().edit(cb);
        return cb;
    }

    private CancelledBill createCancelCashBill1(Bill bill) {
        CancelledBill cb = new CancelledBill();

        cb.copy(bill);
        cb.invertAndAssignValuesFromOtherBill(bill);
        cb.setBilledBill(bill);
        cb.setBillDate(new Date());
        cb.setBillTime(new Date());
        cb.setCreatedAt(new Date());
        cb.setCreater(getSessionController().getLoggedUser());
        cb.setDepartment(getSessionController().getLoggedUser().getDepartment());
        cb.setInstitution(getSessionController().getInstitution());
        cb.setComments(comment);

//        cb.setInsId(billNumberBean.institutionChannelBillNumberGenerator(sessionController.getInstitution(), cb));
        String insId = generateBillNumberInsId(cb);

        if (insId.equals("")) {
            return null;
        }
        cb.setInsId(insId);

        String deptId = generateBillNumberDeptId(cb);

        if (deptId.equals("")) {
            return null;
        }
        cb.setDeptId(deptId);
        getBillFacade().create(cb);

        if (bill.getPaymentMethod() == PaymentMethod.Agent) {
            cb.setPaymentMethod(cancelPaymentMethod);
//            if (cancelPaymentMethod == PaymentMethod.Agent) {
//                updateBallance(cb.getCreditCompany(), Math.abs(bill.getNetTotal()), HistoryType.ChannelBooking, cb, selectedBillSession.getBillItem(), selectedBillSession, selectedBillSession.getBill().getReferralNumber());
//            }
        } else {
            cb.setPaymentMethod(bill.getPaymentMethod());
        }

        getBillFacade().edit(cb);
        return cb;
    }

    private void cancelBillFee(Bill can, BillItem bt, List<BillFee> tmp) {
        for (BillFee nB : tmp) {
            BillFee bf = new BillFee();
            bf.copy(nB);
            bf.invertValue(nB);
            bf.setBill(can);
            bf.setBillItem(bt);

            bf.setCreatedAt(new Date());
            bf.setCreater(getSessionController().getLoggedUser());

            getBillFeeFacade().create(bf);
        }
    }

    public List<BillSession> getGetSelectedBillSession() {
        return getSelectedBillSession;
    }

    public void setGetSelectedBillSession(List<BillSession> getSelectedBillSession) {
        this.getSelectedBillSession = getSelectedBillSession;
    }

    public void addItemToBooking() {
       
        if (itemToAddToBooking == null) {
            JsfUtil.addErrorMessage("Item to add to booking");
            return;
        }
//        List<Item> items = getItemsAddedToBooking();
        for (Item item : getItemsAddedToBooking()) {
            if (item.equals(itemToAddToBooking)) {
                JsfUtil.addErrorMessage("Item is Already Added");
                return;
            }
        }
        getItemsAddedToBooking().add(itemToAddToBooking);

        String sql;
        Map<String, Object> m = new HashMap<>();
        sql = "Select f from ItemFee f where f.retired=false and f.item=:item order by f.id";
        m.put("item", itemToAddToBooking);
        List<ItemFee> feesOfNewItem = itemFeeFacade.findByJpql(sql, m);
        if (feesOfNewItem != null) {
            addedItemFees.addAll(feesOfNewItem);
            selectedItemFees.addAll(feesOfNewItem);
        }
        calculateSelectedBillSessionTotal();
        itemToAddToBooking = null;
    }

    public boolean checkItemIsSessionInstance(BillItem bi) {
        if (bi.getItem() != null) {
            if (bi.getItem() instanceof ServiceSession) {
                return true;
            }
        }
        return false;
    }

    public void removeAddedAditionalItem() {
        if (selectedBillItem == null) {
            JsfUtil.addErrorMessage("Pleace Select A Bill Item !");
        }
        List<ItemFee> itemFeesofTheRemovingItem = billBeanController.fillFees(selectedBillItem.getItem());
        List<BillFee> billFeesToRemove = selectedBillItem.getBillFees();
        if (billFeesToRemove == null || billFeesToRemove.isEmpty()) {
            billFeesToRemove = billBeanController.fillBillItemFees(selectedBillItem);
        }
        if (billFeesToRemove != null) {
            selectedBillSession.getBillItem().getBill().getBillFees().removeAll(billFeesToRemove);
        }
        selectedBillSession.getBillItem().getBill().getBillItems().remove(selectedBillItem);
        // calculateBillTotalsFromBillFees(selectedBillSession.getBillItem().getBill());
        calculateSelectedBillSessionTotalForSettlingByBillFees();
        getBillFacade().edit(selectedBillSession.getBillItem().getBill());
        calculateCashBalance();
    }

    public void addItemToBookingAtSettling() {
        if (itemToAddToBooking == null) {
            JsfUtil.addErrorMessage("Item to add to booking");
            return;
        }
        if (selectedBillSession == null) {
            JsfUtil.addErrorMessage("No Bill Session");
            return;
        }
        if (selectedBillSession.getBillItem() == null) {
            JsfUtil.addErrorMessage("No Bill Item");
            return;
        }
        if (selectedBillSession.getBillItem().getBill() == null) {
            JsfUtil.addErrorMessage("No Bill");
            return;
        }
        if (selectedBillSession.getBillItem().getBill().getBillItems() == null) {
            JsfUtil.addErrorMessage("No Bill Items");
            return;
        }
        BillItem newBillItem = new BillItem();
        newBillItem.setBill(selectedBillSession.getBillItem().getBill());
        newBillItem.setBillSession(selectedBillSession);
        newBillItem.setCreatedAt(new Date());
        newBillItem.setCreater(sessionController.getLoggedUser());
        newBillItem.setInwardChargeType(itemToAddToBooking.getInwardChargeType());
        newBillItem.setItem(itemToAddToBooking);
        newBillItem.setItemId(itemToAddToBooking.getId() + "");

        if (newBillItem.getQty() == null || newBillItem.getQty() == 0.0) {
            newBillItem.setQty(1.0);
        }
        if (foriegn) {
            newBillItem.setGrossValue(itemToAddToBooking.getTotalForForeigner() * newBillItem.getQty());
        } else {
            newBillItem.setGrossValue(itemToAddToBooking.getTotal() * newBillItem.getQty());
        }

        newBillItem.setDiscountRate(0);
        newBillItem.setDiscount(0);

        newBillItem.setNetRate(0);
        newBillItem.setNetValue(newBillItem.getGrossValue() - newBillItem.getDiscount());

        if (newBillItem.getId() == null) {
            billItemFacade.create(newBillItem);
        } else {
            billItemFacade.edit(newBillItem);
        }

        List<ItemFee> itemFeesofTheAddingItem = billBeanController.fillFees(itemToAddToBooking);

        List<BillFee> billFeesToAdd = null;
        if (itemFeesofTheAddingItem != null) {
            billFeesToAdd = billBeanController.createNewBillFeesAndReturnThem(newBillItem, itemFeesofTheAddingItem, sessionController.getLoggedUser(), null, null, foriegn);
        }

        selectedBillSession.getBillItem().getBill().getBillItems().add(newBillItem);
        if (billFeesToAdd != null) {
            selectedBillSession.getBillItem().getBill().getBillFees().addAll(billFeesToAdd);
            newBillItem.setBillFees(billFeesToAdd);
        }

        // calculateBillTotalsFromBillFees(selectedBillSession.getBillItem().getBill());
//        fillBaseFees();  
        calculateSelectedBillSessionTotalForSettlingByBillFees();
        getBillFacade().edit(selectedBillSession.getBillItem().getBill());
        calculateCashBalance();

        itemToAddToBooking = null;

    }

    public boolean errorCheckForSerial() {
        if (selectedBillSession == null || billSessions == null) {
            // Handle the case when selectedBillSession or billSessions is null
            return false;
        }

        boolean alreadyExists = false;
        for (BillSession bs : billSessions) {
            if (bs == null) {
                // Skip null elements in billSessions
                continue;
            }

            if (selectedBillSession.equals(bs)) {
                // Skip comparison with selectedBillSession itself
                continue;
            }

            if (bs.getSerialNo() == selectedBillSession.getSerialNo()) {
                alreadyExists = true;
                break; // No need to continue checking if alreadyExists is true
            }

            for (BillItem bi : bs.getBill().getBillItems()) {
                if (bi != null && bi.getBillSession() != null && serealNo == bi.getBillSession().getSerialNo()) {
                    alreadyExists = true;
                    JsfUtil.addErrorMessage("This Number Is Already Exist");
                    break; // No need to continue checking if alreadyExists is true
                }
            }
        }

        return alreadyExists;
    }

    public String startNewChannelBookingForSelectingSpeciality() {
        resetToStartFromSelectingSpeciality();
        printPreview = false;
        return navigateBackToBookingsFromSessionInstance();
    }

    @Deprecated
    public String startNewChannelBookingFormSelectingConsultant() {
        resetToStartFromSelectingConsultant();
        generateSessions();
        printPreview = false;
        return navigateBackToBookingsFromSessionInstance();
    }

    public String startNewChannelBookingForSelectingSession() {
        resetToStartFromSameSessionInstance();
        fillBillSessions();
        printPreview = false;
        return navigateBackToBookingsFromSessionInstance();
    }

    public String startNewChannelBookingForSameSession() {
        resetToStartFromSameSessionInstance();
        printPreview = false;
        return navigateToAddBooking();
    }

    public String navigateToManageBookingForSameSession() {
        printPreview = false;
        if (printingBill == null) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        selectedBillSession = printingBill.getSingleBillSession();
        return navigateToManageBooking(selectedBillSession);
    }

    public boolean billSessionErrorPresent() {
        boolean flag = false;
        if (billSessions != null && getSelectedBillSession() != null) {
            for (BillSession bs : billSessions) {
                if (!bs.equals(selectedBillSession)) {
                    List<BillItem> billItems = bs.getBill().getBillItems();
                    if (billItems != null) {
                        for (BillItem bi : billItems) {
                            BillSession selectedBillSession = bi.getBillSession();
                            if (selectedBillSession != null && serealNo == selectedBillSession.getSerialNo()) {
                                JsfUtil.addErrorMessage("This Number Is Already Exist");
                                flag = true;
                                break; // No need to continue checking if flag is already true
                            }
                        }
                    }
                }
            }
        }
        return flag;
    }

    public double getAbsentCount() {
        return absentCount;
    }

    public void setAbsentCount(double absentCount) {
        this.absentCount = absentCount;
    }

    //    public void errorCheckChannelNumber() {
//
//        for (BillSession bs : billSessions) {
//            //System.out.println("billSessions" + bs.getName());
//            for (BillItem bi : getSelectedBillSession().getBill().getBillItems()) {
//                //System.out.println("billitem" + bi.getId());
//                if (bs.getSerialNo() == bi.getBillSession().getSerialNo()) {
//                    JsfUtil.addErrorMessage("Number you entered already exist");
//                    setSelectedBillSession(bs);
//
//                }
//
//            }
//        }
//
//    }
    public void updatePatient() {
        getPersonFacade().edit(getSelectedBillSession().getBill().getPatient().getPerson());
        JsfUtil.addSuccessMessage("Patient Updated");
    }

    public void updatePresentStatusOfPatient(boolean status) {
        updateSelectedBillSessionPatient();
        if (selectedBillSession == null) {
            return;
        }

        if (checkPaid()) {
            return;
        }

        if (selectedBillSession.getBill().getBillTypeAtomic() == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT && selectedBillSession.getBill().getReferenceBill() != null) {
            if (selectedBillSession.getBill().getReferenceBill().getOnlineBooking() != null) {
                if (selectedBillSession.getBill().getReferenceBill().getOnlineBooking().isAbsent()) {
                    selectedBillSession.getBill().getReferenceBill().getOnlineBooking().setAbsent(false);
                    selectedBillSession.getBill().getReferenceBill().getOnlineBooking().setOnlineBookingStatus(OnlineBookingStatus.ACTIVE);
                    selectedBillSession.setAbsent(false);
                } else {
                    selectedBillSession.getBill().getReferenceBill().getOnlineBooking().setAbsent(true);
                    selectedBillSession.getBill().getReferenceBill().getOnlineBooking().setOnlineBookingStatus(OnlineBookingStatus.ABSENT);
                    selectedBillSession.setAbsent(true);
                }

                getOnlineBookingFacade().edit(selectedBillSession.getBill().getReferenceBill().getOnlineBooking());
            }
        } else {
            if (selectedBillSession.isAbsent()) {
                selectedBillSession.setAbsent(false);
            } else {
                selectedBillSession.setAbsent(true);
            }
//            selectedBillSession.setAbsent(status);
        }

        getBillSessionFacade().edit(selectedBillSession);
    }

    public void updateSelectedBillSessionPatient() {
        if (selectedBillSession == null) {
            return;
        }
        if (selectedBillSession.getId() == null) {
            billSessionFacade.create(selectedBillSession);
        } else {
            billSessionFacade.edit(selectedBillSession);
        }
    }

    public boolean patientErrorPresent(Patient p) {
        if (p == null) {
            JsfUtil.addErrorMessage("No Current. Error. NOT SAVED");
            return true;
        }
        if (p.getPerson() == null) {
            p = patientFacade.find(p.getId());
        }
        if (p.getPerson() == null) {
            JsfUtil.addErrorMessage("No Person. Not Saved");
            return true;
        }
        if (p.getPerson().getName() == null) {
            JsfUtil.addErrorMessage("Please enter a name");
            return true;
        }

        if (p.getPerson().getName().trim().equals("")) {
            JsfUtil.addErrorMessage("Please enter a name");
            return true;
        }

        if (!configOptionApplicationController.getBooleanValueByKey("Allow bill settlement without patient age")) {
            if (p.getPerson().getDob() == null) {
                JsfUtil.addErrorMessage("Please enter patient age");
                return true;
            }
        }

        if (p.getPerson().getPhone() == null || p.getPerson().getPhone().trim().equals("")) {
            JsfUtil.addErrorMessage("Please enter a phone number");
            return true;
        }

        if (p.getPerson().getMobile() == null || p.getPerson().getMobile().trim().equals("")) {
            JsfUtil.addErrorMessage("Please enter a mobile number");
            return true;
        }

        if (configOptionApplicationController.getBooleanValueByKey("Allow bill settlement without patient area")) {
            if (p.getPerson().getArea() == null) {
                JsfUtil.addErrorMessage("Please enter a area");
                return true;
            }
        }

        return false;
    }

    private boolean paymentMethodErrorPresent() {
        if (paymentMethod == null) {
            return true;
        }

        if (!(paymentMethod == PaymentMethod.Cash || paymentMethod == PaymentMethod.Card || paymentMethod == PaymentMethod.MultiplePaymentMethods || paymentMethod == PaymentMethod.Agent)) {
            if (selectedSessionInstance.getOriginatingSession().isPaidAppointmentsOnly()) {
                JsfUtil.addErrorMessage("This session is only available for paid appointments.");
                return true;
            }
        }

        if (paymentMethod == PaymentMethod.Agent) {
            if (institution == null) {
                return true;
            }
        }

        if (paymentMethod == PaymentMethod.Staff) {

            if (toStaff == null) {
                return true;
            }
            setNetPlusVat(feeTotalForSelectedBill);
            if (toStaff.getCreditLimitQualified() >= toStaff.getCurrentCreditValue() + netPlusVat) {
                staffBean.updateStaffCredit(toStaff, netPlusVat);
            } else {
                JsfUtil.addErrorMessage("Staff credit limit exceeded. The current credit value cannot exceed the credit limit qualified by the staff member.");
                return true;
            }

        }

        if (paymentMethod == PaymentMethod.MultiplePaymentMethods) {
            if (getPaymentMethodData() == null) {
                JsfUtil.addErrorMessage("No Details on multiple payment methods given");
                return true;
            }
            if (getPaymentMethodData().getPaymentMethodMultiple() == null) {
                JsfUtil.addErrorMessage("No Details on multiple payment methods given");
                return true;
            }
            if (getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails() == null) {
                JsfUtil.addErrorMessage("No Details on multiple payment methods given");
                return true;
            }
            double multiplePaymentMethodTotalValue = 0.0;
            for (ComponentDetail cd : paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                if (paymentSchemeController.checkPaymentMethodError(cd.getPaymentMethod(), cd.getPaymentMethodData())) {
                    return true;
                }
                if (cd.getPaymentMethod().equals(PaymentMethod.Staff)) {
                    if (cd.getPaymentMethodData().getStaffCredit().getTotalValue() == 0.0 || cd.getPaymentMethodData().getStaffCredit().getToStaff() == null) {
                        JsfUtil.addErrorMessage("Please fill the Paying Amount and Staff Name");
                        return true;
                    }
                    if (cd.getPaymentMethodData().getStaffCredit().getToStaff().getCurrentCreditValue() + cd.getPaymentMethodData().getStaffCredit().getTotalValue() > cd.getPaymentMethodData().getStaffCredit().getToStaff().getCreditLimitQualified()) {
                        JsfUtil.addErrorMessage("No enough Credit.");
                        return true;
                    }
                }
                //TODO - filter only relavant value
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getCash().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getCreditCard().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getCheque().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getEwallet().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getPatient_deposit().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getSlip().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getOnlineSettlement().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getStaffCredit().getTotalValue();
            }
            double differenceOfBillTotalAndPaymentValue = feeTotalForSelectedBill - multiplePaymentMethodTotalValue;
            differenceOfBillTotalAndPaymentValue = Math.abs(differenceOfBillTotalAndPaymentValue);
            if (differenceOfBillTotalAndPaymentValue > 1.0) {
                JsfUtil.addErrorMessage("Mismatch in differences of multiple payment method total and bill total");
                return true;
            }
            if (cashPaid == 0.0) {
                setCashPaid(multiplePaymentMethodTotalValue);
            }

        }

        if (configOptionApplicationController.getBooleanValueByKey("Channel Credit Booking Settle Requires Additional Information")) {
            if (paymentMethod == PaymentMethod.Card) {
                if (paymentMethodData.getCreditCard().getInstitution() == null) {
                    return true;
                }
                if (paymentMethodData.getCreditCard().getNo() == null) {
                    return true;
                }
            }
            if (paymentMethod == PaymentMethod.Cheque) {
                if (paymentMethodData.getCheque().getNo() == null) {
                    return true;
                }
                if (paymentMethodData.getCheque().getInstitution() == null) {
                    return true;
                }
                if (paymentMethodData.getCheque().getDate() == null) {
                    return true;
                }
            }
            if (paymentMethod == PaymentMethod.Slip) {
                if (paymentMethodData.getSlip().getInstitution() == null) {
                    return true;
                }
                if (paymentMethodData.getSlip().getDate() == null) {
                    return true;
                }
            }
        }
        return false;
    }

    public void addNormalChannelBooking() {
        if (billingStarted) {
            JsfUtil.addErrorMessage("A booking is already being saved. Please wait.");
            return;
        }
        billingStarted = true;
        // Reset in finally: a flag left true by an exception made every later click return silently (#25052)
        try {
            if (selectedSessionInstance == null) {
                JsfUtil.addErrorMessage("Please select a Session");
                return;
            }

            if (selectedSessionInstance.isDoctorHoliday()) {
                JsfUtil.addErrorMessage("Doctor is in Holiday.");
                return;
            }

            addChannelBooking(false);

            fillBillSessions();
            //setSelectedSessionInstance(null);
        } finally {
            billingStarted = false;
        }
    }

    public void addReservedChannelBooking() {
        if (billingStarted) {
            JsfUtil.addErrorMessage("A booking is already being saved. Please wait.");
            return;
        }
        billingStarted = true;
        try {
            if (selectedSessionInstance == null) {
                JsfUtil.addErrorMessage("Please select a Session Instance");
                return;
            }
            boolean reservedBooking = true;
            addChannelBooking(reservedBooking);
            fillBillSessions();
        } finally {
            billingStarted = false;
        }
    }

    public boolean checkApoinmentNumberIsAvailable(int no) {
        loadBillSessions();
        List<Integer> unavailableNumber = allBillSessionsWithTemporaryBookings.stream().map(BillSession::getSerialNo).collect(Collectors.toList());
        for (Integer number : unavailableNumber) {
            if (no == number) {
                return false;
            }
        }
        return true;
    }

    public void addChannelBooking(boolean reservedBooking) {
        errorText = "";
        if (patient == null) {
            JsfUtil.addErrorMessage("Please select a patient");
            return;
        }
        if (patient.getPerson() != null) {
            patient.getPerson().fillDobFromAgeComponentsIfMissing();
        }
        if (patientErrorPresent(patient)) {
            JsfUtil.addErrorMessage("Please Enter Patient Details.");
            settleSucessFully = false;
            return;
        }
        
        if (patient.isBlacklisted()) {
            JsfUtil.addErrorMessage("This patient is blacklisted from the system. Can't Bill.");
            settleSucessFully = false;
            return;
        }
        
        if (paymentMethodErrorPresent()) {
            JsfUtil.addErrorMessage("Please Enter Payment Details");
            settleSucessFully = false;
            return;
        }
        if (configOptionApplicationController.getBooleanValueByKey("Channelling Patients Cannot Be Added After the Channel Has Been Completed")) {
            if (selectedSessionInstance.isCompleted()) {
                JsfUtil.addErrorMessage("This Session Has Been Completed");
                settleSucessFully = false;
                return;
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("Channel Scan Sessions Require Item Presence")) {
            if ((itemsAvailableToAddToBooking != null && !itemsAvailableToAddToBooking.isEmpty())) {
                if (itemsAddedToBooking == null || itemsAddedToBooking.isEmpty()) {
                    JsfUtil.addErrorMessage("There is No Item Added");
                    settleSucessFully = false;
                    return;
                }
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("Channel Hearing Test Sessions Require Item Presence")) {
            if ((itemsAvailableToAddToBooking != null && !itemsAvailableToAddToBooking.isEmpty())) {
                if (itemsAddedToBooking == null || itemsAddedToBooking.isEmpty()) {
                    JsfUtil.addErrorMessage("There is No Item Added");
                    settleSucessFully = false;
                    return;
                }
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("Channel EEG Sessions Require Item Presence")) {
            if ((itemsAvailableToAddToBooking != null && !itemsAvailableToAddToBooking.isEmpty())) {
                if (itemsAddedToBooking == null || itemsAddedToBooking.isEmpty()) {
                    JsfUtil.addErrorMessage("There is No Item Added");
                    settleSucessFully = false;
                    return;
                }
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("Channel Items Sessions Need to Have a Referance Doctor")) {
            if (!(itemsAddedToBooking == null || itemsAddedToBooking.isEmpty())) {
                if (referredBy == null) {
                    JsfUtil.addErrorMessage("Referring Doctor is required");
                    settleSucessFully = false;
                    return;
                }
            }
        }

        boolean limitToMaxNo = selectedSessionInstance.getMaxNo() != 0 && configOptionApplicationController.getBooleanValueByKey("Limited appoinments session can't get appoinement more than max amount.");

        if (configOptionApplicationController.getBooleanValueByKey("Allow Tenderd amount for channel booking")) {
            if (paymentMethod == PaymentMethod.Cash) {
                String tenderedError = ChannelTenderedAmountRules.tenderedAmountError(strTenderedValue, feeNetTotalForSelectedBill, true);
                if (tenderedError != null) {
                    JsfUtil.addErrorMessage(tenderedError);
                    return;
                }
            }
        }

        if (selectedSessionInstance.isCancelled()) {
            JsfUtil.addErrorMessage("Cannot add patient to a canceled session. Please select an active session.");
            return;
        }

        if (paymentMethod == PaymentMethod.Agent) {
            if (institution.getBallance() + institution.getAllowedCreditLimit() < feeNetTotalForSelectedBill) {
                JsfUtil.addErrorMessage("Agency (balance+credit limit) exeeded. Please get a agency deposit or increase credit limit");
                return;
            }

            if (getAgentRefNo() == null || getAgentRefNo().isEmpty()) {
                JsfUtil.addErrorMessage("Please add Agent Reference No. ");
                return;
            }

            if (channelService.checkDuplicateAgentRefNo(institution, agentRefNo)) {
                JsfUtil.addErrorMessage("Please add different Agent Reference No. ");
                return;
            }

        }
        // A staff-chosen released number must still be free, and the session must still have room, when the
        // booking row is inserted, so hold the lock from the checks until the bill (and its BillSession) is saved (#24785).
        // The lock is re-entrant, so createBillSession taking it again is safe.
        try (SessionBookingLock.Hold hold = SessionBookingLock.acquire(getSelectedSessionInstance())) {
            if (limitToMaxNo) {
                // The stored counts can be stale (another counter or an online booking); the shared check
                // recounts the rows and adds open agent holds (#25074). Its database row lock is released when
                // it returns, so it is SessionBookingLock above that serialises this check and the save.
                if (channelService.isSessionFullForNewBooking(getSelectedSessionInstance(), reservedBooking)) {
                    JsfUtil.addErrorMessage("Error: The maximum number of bookings (" + getSelectedSessionInstance().getMaxNo() + ") has been Reached.");
                    return;
                }
            }
            if (getAssignedReleasedAppoinmentNumber() != 0L) {
                Long num = getAssignedReleasedAppoinmentNumber();
                boolean checkNumber = checkApoinmentNumberIsAvailable(num.intValue());

                if (!checkNumber) {
                    JsfUtil.addErrorMessage("No is already Booked by Online Booking now. Change Number ");
                    return;
                }
            }

            saveSelected(patient);
            printingBill = saveBilledBill(reservedBooking);
        }

        if (printingBill.getBillTypeAtomic()
                .getBillFinanceType() == BillFinanceType.CASH_IN) {

            List<Payment> p = createPayment(printingBill, paymentMethod);

            if (printingBill.getBillType() != BillType.ChannelAgent) {
                drawerController.updateDrawerForIns(p);
            }
        }

        boolean sendSmsAfterBooking = configOptionApplicationController.getBooleanValueByKey("Send SMS after Channel Booking", true);
        if (sendSmsAfterBooking) {
            sendSmsAfterBooking();
        }

        if (selectedSessionInstance.isStarted()) {
            sendChannellingStatusUpdateNotificationSms(printingBill.getSingleBillSession());
        }
        settleSucessFully = true;
        printPreview = true;

        JsfUtil.addSuccessMessage("Channel Booking Added.");
    }

    public long totalReservedNumberCount(SessionInstance s) {
        List<Integer> reservedNumbers = CommonFunctions.convertStringToIntegerList(s.getReserveNumbers());
        long reservedNumberCount = reservedNumbers.size();
        return reservedNumberCount;
    }

    public BillSession addChannelBookingForOnlinePayment() {
        errorText = "";
        if (billSessionErrorPresent()) {
            JsfUtil.addErrorMessage("Session Selection Error. Please Retry From Beginning");
            settleSucessFully = false;
            return null;
        }
        if (patientErrorPresent(patient)) {
            JsfUtil.addErrorMessage("Please Enter Patient Details.");
            settleSucessFully = false;
            return null;
        }
        if (paymentMethodErrorPresent()) {
            JsfUtil.addErrorMessage("Please Enter Payment Details");
            settleSucessFully = false;
            return null;
        }

        if (configOptionApplicationController.getBooleanValueByKey("Channelling Patients Cannot Be Added After the Channel Has Been Completed")) {
            if (selectedSessionInstance.isCompleted()) {
                JsfUtil.addErrorMessage("This Session Has Been Completed");
                settleSucessFully = false;
                return null;
            }
        }
        saveSelected(patient);
        return saveBilledBillForPatientPortal();
    }

    public void sendSmsAfterBooking() {
        Sms e = new Sms();
        e.setCreatedAt(new Date());
        e.setCreater(sessionController.getLoggedUser());
        e.setBill(printingBill);
        e.setCreatedAt(new Date());
        e.setCreater(sessionController.getLoggedUser());

        String phoneNo = "";
        if (printingBill.getBillTypeAtomic() == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT
                && printingBill.getReferenceBill() != null && printingBill.getReferenceBill().getOnlineBooking() != null) {
            phoneNo = printingBill.getReferenceBill().getOnlineBooking().getPhoneNo();
        } else {
            phoneNo = printingBill.getPatient().getPerson().getPhone();
        }

        e.setReceipientNumber(phoneNo);
        e.setSendingMessage(createChanellBookingSms(printingBill));
        e.setDepartment(getSessionController().getLoggedUser().getDepartment());
        e.setInstitution(getSessionController().getLoggedUser().getInstitution());
        e.setPending(true);
        e.setSmsType(MessageType.ChannelBooking);
        getSmsFacade().create(e);
        // Sent after this request returns, so the settle does not wait for the SMS gateway (#24970)
        smsManager.sendSavedSmsAsync(e.getId());

    }

    public void sendSmsOnChannelDoctorArrival() {
        if (billSessions == null || billSessions.isEmpty()) {
            return;
        }
        SmsSendSummary smsSummary = new SmsSendSummary();
        for (BillSession bs : billSessions) {
            if (bs.getBill() == null) {
                continue;
            }

            String mobile;
            if (bs.getBill().getBillTypeAtomic() != BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
                mobile = ChannelRescheduleRules.smsNumber(ChannelRescheduleRules.contactBill(bs));
            } else {
                mobile = bs.getBill().getReferenceBill().getOnlineBooking().getPhoneNo();
            }

            String smsTo = mobile;
            if (SmsSendSummary.isBlank(smsTo)) {
                smsSummary.addNoPhone();
                continue;
            }
            Sms e = new Sms();
            e.setCreatedAt(new Date());
            e.setCreater(sessionController.getLoggedUser());
            e.setBill(bs.getBill());
            e.setReceipientNumber(smsTo);
            e.setSendingMessage(createChanellBookingDoctorArrivalSms(bs.getBill()));
            e.setDepartment(getSessionController().getLoggedUser().getDepartment());
            e.setInstitution(getSessionController().getLoggedUser().getInstitution());
            e.setPending(false);
            e.setSmsType(MessageType.ChannelDoctorArrival);
            getSmsFacade().create(e);
            Boolean sent = smsManager.sendSms(e);
            smsSummary.add(sent);
            e.setSentSuccessfully(sent);
            getSmsFacade().edit(e);

        }
        smsSummary.report("SMS to all Patients");
    }

    public void sendSmsOnChannelMissingChannelBookings() {
        if (billSessions == null || billSessions.isEmpty()) {
            return;
        }
        SmsSendSummary smsSummary = new SmsSendSummary();
        for (BillSession bs : billSessions) {
            if (bs.getBill() == null) {
                continue;
            }
            if (bs.isCompleted()) {
                continue;
            }
            String smsTo = ChannelRescheduleRules.smsNumber(ChannelRescheduleRules.contactBill(bs));
            if (SmsSendSummary.isBlank(smsTo)) {
                smsSummary.addNoPhone();
                continue;
            }
            Sms e = new Sms();
            e.setCreatedAt(new Date());
            e.setCreater(sessionController.getLoggedUser());
            e.setBill(bs.getBill());
            e.setReceipientNumber(smsTo);
            e.setSendingMessage(createChanellBookingNoShowSms(bs.getBill()));
            e.setDepartment(getSessionController().getLoggedUser().getDepartment());
            e.setInstitution(getSessionController().getLoggedUser().getInstitution());
            e.setPending(false);
            e.setSmsType(MessageType.ChannelNoShow);
            getSmsFacade().create(e);
            Boolean sent = smsManager.sendSms(e);
            smsSummary.add(sent);
            e.setSentSuccessfully(sent);
            getSmsFacade().edit(e);

        }
        smsSummary.report("SMS to all No Show Patients");
    }

    public void sendSmsOnChannelCancellationBookings() {
        if (billSessions == null || billSessions.isEmpty()) {
            return;
        }
        BillSession bs = getBillSession();
        if (bs.getBill() == null) {
            return;
        }
        if (bs.getBill().getBillTypeAtomic() != BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
            // A rescheduled eChannelling booking has no patient; its phone is on the online booking.
            if (ChannelRescheduleRules.smsNumber(ChannelRescheduleRules.contactBill(bs)) == null) {
                JsfUtil.addWarningMessage("No SMS was sent: the booking has no phone number.");
                return;
            }
        }

        if (bs.isCompleted()) {
            return;
        }
        Sms e = new Sms();
        e.setCreatedAt(new Date());
        e.setCreater(sessionController.getLoggedUser());
        e.setBill(bs.getBill());

        String mobile = "";
        if (bs.getBill().getBillTypeAtomic() != BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
            mobile = ChannelRescheduleRules.smsNumber(ChannelRescheduleRules.contactBill(bs));
        } else {
            if (bs.getBill().getReferenceBill() != null && bs.getBill().getReferenceBill().getOnlineBooking() != null) {
                mobile = bs.getBill().getReferenceBill().getOnlineBooking().getPhoneNo();
            }
        }

        if (mobile == null || mobile.isEmpty()) {
            JsfUtil.addWarningMessage("No SMS was sent: the booking has no phone number.");
            return;
        }
        e.setReceipientNumber(mobile);
        e.setSendingMessage(createChanellCancellationBookingSms(bs.getBill()));
        e.setDepartment(getSessionController().getLoggedUser().getDepartment());
        e.setInstitution(getSessionController().getLoggedUser().getInstitution());
        e.setPending(false);
        e.setSmsType(MessageType.ChannelBookingCancellation);
        getSmsFacade().create(e);
        Boolean sent = smsManager.sendSms(e);
        e.setSentSuccessfully(sent);
        getSmsFacade().edit(e);

        if (sent) {
            JsfUtil.addSuccessMessage("SMS Sent Patient.");
        } else {
            JsfUtil.addErrorMessage("SMS was not sent to the patient. It is saved as not sent.");
        }
    }

    private String createChanellBookingDoctorArrivalSms(Bill b) {
        return createSmsForChannelBooking(b, sessionController.getDepartmentPreference().getSmsTemplateForChannelDoctorArrival());
    }

    private String createChanellBookingNoShowSms(Bill b) {
        return createSmsForChannelBooking(b, sessionController.getDepartmentPreference().getSmsTemplateForChannelBookingNoShow());
    }

    private String createChanellBookingSms(Bill b) {
//        String template = sessionController.getDepartmentPreference().getSmsTemplateForChannelBooking();
        String template = configOptionController.getLongTextValueByKey("Template for SMS sent on Channel Booking", OptionScope.APPLICATION, null, null, null);
        if (template == null || template.isEmpty()) {
            template = "Dear {patient_name}, Your appointment with {doctor} is confirmed for {appointment_time} on {appointment_date}. Your serial No. is {serial_no}. Please arrive 10 minutes early. Thank you.";
        }
        return createSmsForChannelBooking(b, template);
    }

    private String createChanellCancellationBookingSms(Bill b) {
//        String template = sessionController.getDepartmentPreference().getSmsTemplateForChannelBooking();
        String template = configOptionController.getLongTextValueByKey("Template for SMS sent on Channel Booking Cancellation", OptionScope.APPLICATION, null, null, null);
        if (template == null || template.isEmpty()) {
            template = "Dear {patient_name}, Your appointment No. {serial_no} with {doctor} on {appointment_date} at {appointment_time} is cancelled. {ins_name}";
        }
        return createSmsForChannelBooking(b, template);
    }

    private String createChanellSessionCancellationBookingSms(Bill b) {
//        String template = sessionController.getDepartmentPreference().getSmsTemplateForChannelBooking();
        String smsTemplateForchannelSessionCancellation = configOptionController.getLongTextValueByKey("Template for SMS Sent on Channel Booking Session Cancellation", OptionScope.APPLICATION, null, null, null);
        if (smsTemplateForchannelSessionCancellation == null || smsTemplateForchannelSessionCancellation.isEmpty()) {
            smsTemplateForchannelSessionCancellation = "Dear {patient_name}, We are sorry! {doctor}'s consultation session on {appointment_date} at {appointment_time} is cancelled. {ins_name}";
        }
        return createSmsForChannelBooking(b, smsTemplateForchannelSessionCancellation);
    }

    private String createChanellSessionTimeChangeSms(Bill b) {
//        String template = sessionController.getDepartmentPreference().getSmsTemplateForChannelBooking();
        String smsTemplateForchannelSessionCancellation = configOptionController.getLongTextValueByKey("Template for SMS sent on Channel Booking Appointment Time Changed", OptionScope.APPLICATION, null, null, null);
        if (smsTemplateForchannelSessionCancellation == null || smsTemplateForchannelSessionCancellation.isEmpty()) {
            smsTemplateForchannelSessionCancellation = "Your appointment No. {serial_no} with Dr.{doctor} on {oldDayMonth}, at {oldTime} time changed to {newTime}.";
        }
        return createSmsForChannelBookingTimeChange(b, smsTemplateForchannelSessionCancellation);
    }

    public String createSmsForChannelBooking(Bill b, String template) {
        if (b == null) {
            return "";
        }
        if (b.getSingleBillSession() == null) {
            return "";
        }
        if (b.getSingleBillSession().getSessionInstance() == null) {
            return "";
        }
        if (b.getSingleBillSession().getSessionInstance().getOriginatingSession() == null) {
            return "";
        }
        SessionInstance si = b.getSingleBillSession().getSessionInstance();
        BillSession bs = b.getSingleBillSession();
        ServiceSession ss = b.getSingleBillSession().getSessionInstance().getOriginatingSession();
        String s;

        String sessionTime = CommonFunctions.getDateFormat(si.getStartingTime(), sessionController.getApplicationPreference().getShortTimeFormat());
        String sessionDate = CommonFunctions.getDateFormat(si.getSessionDate(), sessionController.getApplicationPreference().getLongDateFormat());
        String doc = bs.getStaff().getPerson().getNameWithTitle();

        String patientName = "";

        if (b.getBillTypeAtomic() == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
            patientName = b.getReferenceBill().getOnlineBooking().getTitle() + "." + b.getReferenceBill().getOnlineBooking().getPatientName();
        } else {
            // A rescheduled eChannelling booking has no patient; use the online booking name.
            patientName = ChannelRescheduleRules.patientName(ChannelRescheduleRules.contactBill(bs));
        }

        int no = b.getSingleBillSession().getSerialNo();

        String insName = sessionController.getLoggedUser().getInstitution().getName();

        s = template.replace("{patient_name}", patientName)
                .replace("{doctor}", doc)
                .replace("{appointment_time}", sessionTime)
                .replace("{appointment_date}", sessionDate)
                .replace("{serial_no}", String.valueOf(no))
                .replace("{doc}", doc)
                .replace("{time}", sessionTime)
                .replace("{date}", sessionDate)
                .replace("{ins_name}", insName)
                .replace("{No}", String.valueOf(no));

        return s;
    }

    public String createSmsForChannelBookingTimeChange(Bill b, String template) {
        if (b == null) {
            return "";
        }
        if (b.getSingleBillSession() == null) {
            return "";
        }
        if (b.getSingleBillSession().getSessionInstance() == null) {
            return "";
        }
        if (b.getSingleBillSession().getSessionInstance().getOriginatingSession() == null) {
            return "";
        }
        SessionInstance si = b.getSingleBillSession().getSessionInstance();
        BillSession bs = b.getSingleBillSession();
        ServiceSession ss = b.getSingleBillSession().getSessionInstance().getOriginatingSession();
        String s;

        String sessionTime = CommonFunctions.getDateFormat(selectedSessionInstance.getStartingTime(), sessionController.getApplicationPreference().getShortTimeFormat());
        String sessionDate = CommonFunctions.getDateFormat(selectedSessionInstance.getSessionDate(), sessionController.getApplicationPreference().getLongDateFormat());
        // The start time before this save, kept by saveSessionInstanceDetails; the template time when the builder runs without it
        Date previousStartingTime = smsPreviousStartingTime != null ? smsPreviousStartingTime : selectedSessionInstance.getOriginatingSession().getStartingTime();
        String oldSessionTime = CommonFunctions.getDateFormat(previousStartingTime, sessionController.getApplicationPreference().getShortTimeFormat());
        String oldSessionDate = CommonFunctions.getDateFormat(selectedSessionInstance.getSessionDate(), sessionController.getApplicationPreference().getLongDateFormat());
        String doc = bs.getStaff().getPerson().getNameWithTitle();
        String patientName = ChannelRescheduleRules.patientName(ChannelRescheduleRules.contactBill(b.getSingleBillSession()));
        int no = b.getSingleBillSession().getSerialNo();

        String insName = sessionController.getLoggedUser().getInstitution().getName();

        s = template.replace("{patient_name}", patientName)
                .replace("{doctor}", doc)
                .replace("{appointment_time}", sessionTime)
                .replace("{appointment_date}", sessionDate)
                .replace("{newTime}", sessionTime)
                .replace("{newDate}", sessionDate)
                .replace("{serial_no}", String.valueOf(no))
                .replace("{doc}", doc)
                .replace("{oldTime}", oldSessionTime)
                .replace("{oldDayMonth}", oldSessionDate)
                .replace("{time}", sessionTime)
                .replace("{date}", sessionDate)
                .replace("{ins_name}", insName)
                .replace("{No}", String.valueOf(no));

        return s;
    }

    public String createSmsForChannelBookingReschedule(Bill b, BillSession b1, String template) {
        if (b == null) {
            return "";
        }
        if (b.getSingleBillSession() == null) {
            return "";
        }
        if (b.getSingleBillSession().getSessionInstance() == null) {
            return "";
        }
        if (b.getSingleBillSession().getSessionInstance().getOriginatingSession() == null) {
            return "";
        }
        SessionInstance si = b.getSingleBillSession().getSessionInstance();
        BillSession bs = b.getSingleBillSession();
        ServiceSession ss = b.getSingleBillSession().getSessionInstance().getOriginatingSession();
        String s;

        String sessionTime = CommonFunctions.getDateFormat(si.getStartingTime(), sessionController.getApplicationPreference().getShortTimeFormat());
        String sessionDate = CommonFunctions.getDateFormat(si.getSessionDate(), sessionController.getApplicationPreference().getLongDateFormat());
        String doc = bs.getStaff().getPerson().getNameWithTitle();
        String patientName = ChannelRescheduleRules.patientName(b);
        int no = b.getSingleBillSession().getSerialNo();
        String insName = sessionController.getLoggedUser().getInstitution().getName();

        String newSessionTime = CommonFunctions.getDateFormat(b1.getSessionTime(), sessionController.getApplicationPreference().getShortTimeFormat());
        String newSessionDate = CommonFunctions.getDateFormat(b1.getSessionDate(), sessionController.getApplicationPreference().getLongDateFormat());
        String newDoc = bs.getStaff().getPerson().getNameWithTitle();
        int newNo = b1.getSerialNo();

        s = template.replace("{patient_name}", patientName)
                .replace("{doctor}", doc)
                .replace("{appointment_time}", sessionTime)
                .replace("{appointment_date}", sessionDate)
                .replace("{serial_no}", String.valueOf(no))
                .replace("{doc}", doc)
                .replace("{time}", sessionTime)
                .replace("{date}", sessionDate)
                .replace("{No}", String.valueOf(no))
                .replace("{new_serial_no}", String.valueOf(newNo))
                .replace("{new_doctor}", newDoc)
                .replace("{new_appointment_date}", newSessionDate)
                .replace("{new_appointment_time}", newSessionTime)
                .replace("{ins_name}", insName);

        return s;
    }

    public void updateSerial() {
        if (errorCheckForSerial()) {
            return;
        }
        if (billSessionErrorPresent()) {
            return;
        }

        BillSession selectedBillSession = getSelectedBillSession();
        if (selectedBillSession == null) {
            // Handle case when selectedBillSession is null
            return;
        }

//        for (BillItem bi : selectedBillSession.getBill().getBillItems()) {
//            BillSession tmpSession = bi.getBillSession();
//            if (tmpSession != null) {
//                tmpSession.setSerialNo(serealNo);
//                getBillItemFacade().edit(bi);
//            }
//        }
        getBillSessionFacade().edit(selectedBillSession);
        JsfUtil.addSuccessMessage("Serial Updated");
    }

    public void resetToStartFromSelectingSpeciality() {
        speciality = null;
        staff = null;
        sessionInstances = null;
        billSessions = null;
        sessionStartingDate = null;
        itemsAvailableToAddToBooking = new ArrayList<>();
        itemToAddToBooking = null;
        itemsAddedToBooking = null;
        patient = new Patient();
    }

    public void resetToStartFromSelectingConsultant() {
        staff = null;
        sessionInstances = null;
        billSessions = null;
        sessionStartingDate = null;
        itemToAddToBooking = null;
        itemsAddedToBooking = null;
        itemsAvailableToAddToBooking = new ArrayList<>();
        patient = new Patient();
    }

    public void resetToStartFromSelectingSessionInstance() {
        sessionInstances = null;
        billSessions = null;
        sessionStartingDate = null;
        itemToAddToBooking = null;
        itemsAddedToBooking = null;
        patient = new Patient();
    }

    public void resetToStartFromSameSessionInstance() {
        patient = new Patient();
        itemToAddToBooking = null;
        itemsAddedToBooking = null;
    }

    public List<Staff> completeStaff(String query) {
        List<Staff> suggestions;
        String sql;
        if (query == null) {
            suggestions = new ArrayList<>();
        } else {
            if (getSpeciality() != null) {
                sql = "select p from Staff p where p.retired=false and ((p.person.name) like :q or  (p.code) like :q ) and p.speciality.id = " + getSpeciality().getId() + " order by p.person.name";
            } else {
                sql = "select p from Staff p where p.retired=false and ((p.person.name) like :q or  (p.code) like :q ) order by p.person.name";
            }
            java.util.Map<String, Object> qm = new java.util.HashMap<>();
            qm.put("q", "%" + query.toUpperCase() + "%");
            suggestions = getStaffFacade().findByJpql(sql, qm);
        }
        return suggestions;
    }

    public void fillConsultants() {
        String sql;
        Map m = new HashMap();
        m.put("sp", getSpeciality());
        if (getSpeciality() != null) {
            if (getSessionController().getInstitutionPreference().isShowOnlyMarkedDoctors()) {

                sql = " select pi.staff from PersonInstitution pi where pi.retired=false "
                        + " and pi.type=:typ "
                        + " and pi.institution=:ins "
                        + " and pi.staff.speciality=:sp "
                        + " order by pi.staff.person.name ";

                m.put("ins", getSessionController().getInstitution());
                m.put("typ", PersonInstitutionType.Channelling);

            } else {
                sql = "select p from Staff p where p.retired=false and p.speciality=:sp order by p.person.name";
            }

            consultants = getStaffFacade().findByJpql(sql, m);
        } else {
            sql = "select p from Staff p where p.retired=false order by p.person.name";
            consultants = getStaffFacade().findByJpql(sql);
        }
//        //System.out.println("consultants = " + consultants);
        setStaff(null);
    }

    public List<Staff> getSelectedConsultants() {
        String sql;
        Map m = new HashMap();
        if (getSpeciality() == null) {
            sql = " select s "
                    + " from Staff s "
                    + " where s.retired=:ret "
                    + " and s.speciality in :sps "
                    + " order by s.person.name ";
            m.put("ret", false);
            m.put("sps", doctorSpecialityController.getSelectedItems());
            consultants = getStaffFacade().findByJpql(sql, m);
        } else {
            sql = "select s "
                    + " from Staff s "
                    + " where s.retired=:ret "
                    + " and s.speciality=:sp "
                    + "order by s.person.name";
            m.put("ret", false);
            m.put("sp", getSpeciality());
            consultants = getStaffFacade().findByJpql(sql, m);
        }
        if (consultants == null) {
            consultants = new ArrayList<>();
        }
        return consultants;
    }

    public List<Staff> getConsultants() {
        if (consultants == null) {
            consultants = new ArrayList<>();
        }
        return consultants;
    }

    public void setConsultants(List<Staff> consultants) {
        this.consultants = consultants;
    }

    /**
     * Creates a new instance of BookingController
     */
    public BookingControllerViewScope() {
    }

    public Speciality getSpeciality() {
        return speciality;
    }

    public void setSpeciality(Speciality speciality) {
        this.speciality = speciality;
    }

    //    public void setSpeciality(Speciality speciality) {
//        this.speciality = speciality;
//        fillConsultants();
//        setStaff(null);
//    }
    public Staff getStaff() {
        return staff;
    }

    public void setStaff(Staff staff) {
        this.staff = staff;
    }

    //    public void setStaff(Staff staff) {
////        System.err.println("CLIKED");
//        this.staff = staff;
//        //generateSessions();
//        setSelectedServiceSession(null);
//        serviceSessionLeaveController.setSelectedServiceSession(null);
//        serviceSessionLeaveController.setCurrentStaff(staff);
//    }
    public Date getFromDate() {
        if (fromDate == null) {
            fromDate = new Date();
        }
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public StaffFacade getStaffFacade() {
        return staffFacade;
    }

    public void setStaffFacade(StaffFacade staffFacade) {
        this.staffFacade = staffFacade;
    }

    private Double[] fetchFee(Item item, FeeType feeType) {
        String jpql;
        Map m = new HashMap();
        jpql = "Select sum(f.fee),sum(f.ffee) "
                + " from ItemFee f "
                + " where f.retired=false "
                + " and f.item=:ses "
                + " and f.feeType=:ftp";
        m.put("ses", item);
        m.put("ftp", feeType);
        Object[] obj = getItemFeeFacade().findAggregateModified(jpql, m, TemporalType.TIMESTAMP);

        if (obj == null) {
            Double[] dbl = new Double[2];
            dbl[0] = 0.0;
            dbl[1] = 0.0;
            return dbl;

        }

        Double[] dbl = Arrays.copyOf(obj, obj.length, Double[].class
        );
//        System.err.println("Fetch Fee Values " + dbl);
        return dbl;
    }

    private double fetchLocalFee(Item item, PaymentMethod paymentMethod) {
        String jpql;
        Map m = new HashMap();
        FeeType[] fts = {FeeType.Service, FeeType.OwnInstitution, FeeType.Staff};
        List<FeeType> feeTypes = Arrays.asList(fts);
        jpql = "Select sum(f.fee)"
                + " from ItemFee f "
                + " where f.retired=false "
                + " and f.item=:ses ";

        if (paymentMethod == PaymentMethod.Agent) {
            FeeType[] fts1 = {FeeType.Service, FeeType.OwnInstitution, FeeType.Staff, FeeType.OtherInstitution};
            feeTypes = Arrays.asList(fts1);
            jpql += " and f.feeType in :fts1 "
                    + " and f.name!=:name";
            m.put("name", "On-Call Fee");
            m.put("fts1", feeTypes);
        } else {
            if (paymentMethod == PaymentMethod.OnCall) {
                jpql += " and f.feeType in :fts2 ";
                m.put("fts2", feeTypes);
            } else {
                jpql += " and f.feeType in :fts3 "
                        + " and f.name!=:name";
                m.put("name", "On-Call Fee");
                m.put("fts3", feeTypes);
            }
        }
        m.put("ses", item);
        Double obj = getItemFeeFacade().findDoubleByJpql(jpql, m);

        if (obj == null) {
            return 0;
        }

        return obj;
    }

    private double fetchForiegnFee(Item item, PaymentMethod paymentMethod) {
        String jpql;
        Map m = new HashMap();
        FeeType[] fts = {FeeType.Service, FeeType.OwnInstitution, FeeType.Staff};
        List<FeeType> feeTypes = Arrays.asList(fts);
        jpql = "Select sum(f.ffee)"
                + " from ItemFee f "
                + " where f.retired=false "
                + " and f.item=:ses ";

        if (paymentMethod == PaymentMethod.Agent) {
            FeeType[] fts1 = {FeeType.Service, FeeType.OwnInstitution, FeeType.Staff, FeeType.OtherInstitution};
            feeTypes = Arrays.asList(fts1);
            jpql += " and f.feeType in :fts1 "
                    + " and f.name!=:name";
            m.put("name", "On-Call Fee");
            m.put("fts1", feeTypes);
        } else {
            if (paymentMethod == PaymentMethod.OnCall) {
                jpql += " and f.feeType in :fts2 ";
                m.put("fts2", feeTypes);
            } else {
                jpql += " and f.feeType in :fts3 "
                        + " and f.name!=:name";
                m.put("name", "On-Call Fee");
                m.put("fts3", feeTypes);
            }
        }
        m.put("ses", item);
        Double obj = getItemFeeFacade().findDoubleByJpql(jpql, m);

        if (obj == null) {
            return 0;
        }

        return obj;
    }

    private List<ItemFee> fetchFee(Item item) {
        String jpql;
        Map m = new HashMap();
        jpql = "Select f "
                + " from ItemFee f "
                + " where f.retired=false "
                + " and f.item=:ses ";
        m.put("ses", item);
        List<ItemFee> list = getItemFeeFacade().findByJpql(jpql, m, TemporalType.TIMESTAMP);
//        System.err.println("Fetch Fess " + list.size());
        return list;
    }

    public void calculateFee(List<ServiceSession> lstSs, PaymentMethod paymentMethod) {
        for (ServiceSession ss : lstSs) {
            Double[] dbl = fetchFee(ss, FeeType.OwnInstitution);
            ss.setHospitalFee(dbl[0]);
            ss.setHospitalFfee(dbl[1]);
            dbl = fetchFee(ss, FeeType.Staff);
            ss.setProfessionalFee(dbl[0]);
            ss.setProfessionalFfee(dbl[1]);
//            System.err.println("1111");
            dbl = fetchFee(ss, FeeType.Tax);
//            System.err.println("2222");
            ss.setTaxFee(dbl[0]);
            ss.setTaxFfee(dbl[1]);
            ss.setTotalFee(fetchLocalFee(ss, paymentMethod));
            ss.setTotalFfee(fetchForiegnFee(ss, paymentMethod));
            ss.setItemFees(fetchFee(ss));
        }
    }

    @Deprecated
    public void calculateFeeBooking(List<ServiceSession> lstSs, PaymentMethod paymentMethod) {
        for (ServiceSession ss : lstSs) {
            Double[] dbl = fetchFee(ss.getOriginatingSession(), FeeType.OwnInstitution);
            ss.setHospitalFee(dbl[0]);
            ss.setHospitalFfee(dbl[1]);
            //For Settle bill
            ss.getOriginatingSession().setHospitalFee(dbl[0]);
            ss.getOriginatingSession().setHospitalFfee(dbl[1]);
            //For Settle bill
            dbl = fetchFee(ss.getOriginatingSession(), FeeType.Staff);
            ss.setProfessionalFee(dbl[0]);
            ss.setProfessionalFfee(dbl[1]);
            //For Settle bill
            ss.getOriginatingSession().setProfessionalFee(dbl[0]);
            ss.getOriginatingSession().setProfessionalFfee(dbl[1]);
            //For Settle bill
            dbl = fetchFee(ss.getOriginatingSession(), FeeType.Tax);
            ss.setTaxFee(dbl[0]);
            ss.setTaxFfee(dbl[1]);
            //For Settle bill
            ss.getOriginatingSession().setTaxFee(dbl[0]);
            ss.getOriginatingSession().setTaxFfee(dbl[1]);
            //For Settle bill
            ss.setTotalFee(fetchLocalFee(ss.getOriginatingSession(), paymentMethod));
            ss.setTotalFfee(fetchForiegnFee(ss.getOriginatingSession(), paymentMethod));
            ss.setItemFees(fetchFee(ss.getOriginatingSession()));
            //For Settle bill
            ss.getOriginatingSession().setTotalFee(fetchLocalFee(ss.getOriginatingSession(), paymentMethod));
            ss.getOriginatingSession().setTotalFfee(fetchForiegnFee(ss.getOriginatingSession(), paymentMethod));
            ss.getOriginatingSession().setItemFees(fetchFee(ss.getOriginatingSession()));
            //For Settle bill
        }
    }

    public void calculateFeeForSessionInstances(List<SessionInstance> lstSs, PaymentMethod paymentMethod) {
        for (SessionInstance ss : lstSs) {
            Double[] dbl = fetchFee(ss.getOriginatingSession(), FeeType.OwnInstitution);
            ss.setHospitalFee(dbl[0]);
            ss.setHospitalFfee(dbl[1]);
            //For Settle bill
            ss.getOriginatingSession().setHospitalFee(dbl[0]);
            ss.getOriginatingSession().setHospitalFfee(dbl[1]);
            //For Settle bill
            dbl = fetchFee(ss.getOriginatingSession(), FeeType.Staff);
            ss.setProfessionalFee(dbl[0]);
            ss.setProfessionalFfee(dbl[1]);
            //For Settle bill
            ss.getOriginatingSession().setProfessionalFee(dbl[0]);
            ss.getOriginatingSession().setProfessionalFfee(dbl[1]);
            //For Settle bill
            dbl = fetchFee(ss.getOriginatingSession(), FeeType.Tax);
            ss.setTaxFee(dbl[0]);
            ss.setTaxFfee(dbl[1]);
            //For Settle bill
            ss.getOriginatingSession().setTaxFee(dbl[0]);
            ss.getOriginatingSession().setTaxFfee(dbl[1]);
            //For Settle bill
            ss.setTotalFee(fetchLocalFee(ss.getOriginatingSession(), paymentMethod));
            ss.setTotalFfee(fetchForiegnFee(ss.getOriginatingSession(), paymentMethod));
            ss.setItemFees(fetchFee(ss.getOriginatingSession()));
            //For Settle bill
            ss.getOriginatingSession().setTotalFee(fetchLocalFee(ss.getOriginatingSession(), paymentMethod));
            ss.getOriginatingSession().setTotalFfee(fetchForiegnFee(ss.getOriginatingSession(), paymentMethod));
            ss.getOriginatingSession().setItemFees(fetchFee(ss.getOriginatingSession()));
            //For Settle bill
        }
    }

    public void generateSessions() {
        sessionInstances = new ArrayList<>();
        String jpql;
        Map params = new HashMap();
        params.put("staff", getStaff());
        params
                .put("class", ServiceSession.class
                );
        if (staff
                != null) {
            jpql = "Select s From ServiceSession s "
                    + " where s.retired=false "
                    + " and s.staff=:staff "
                    + " and s.originatingSession is null"
                    + " and type(s)=:class ";
            boolean listChannelSessionsForLoggedDepartmentOnly = configOptionApplicationController.getBooleanValueByKey("List Channel Sessions For Logged Department Only", false);
            boolean listChannelSessionsForLoggedInstitutionOnly = configOptionApplicationController.getBooleanValueByKey("List Channel Sessions For Logged Institution Only", false);
            if (listChannelSessionsForLoggedDepartmentOnly) {
                jpql += " and s.department=:dept ";
                params.put("dept", sessionController.getDepartment());
            }
            if (listChannelSessionsForLoggedInstitutionOnly) {
                jpql += " and s.institution=:ins ";
                params.put("ins", sessionController.getInstitution());
            }
            jpql += " order by s.sessionWeekday,s.startingTime ";
            List<ServiceSession> selectedDoctorsServiceSessions = getServiceSessionFacade().findByJpql(jpql, params);
            calculateFee(selectedDoctorsServiceSessions, channelBillController.getPaymentMethod());
            try {
                sessionInstances = getChannelBean().generateSesionInstancesFromServiceSessions(selectedDoctorsServiceSessions, sessionStartingDate);
            } catch (Exception e) {
            }
            generateSessionEvents(sessionInstances);
        } else {
            sessionInstances = new ArrayList<>();
        }

    }

    public void generateSessionEvents(List<SessionInstance> sss) {
        eventModel = new DefaultScheduleModel();
        for (SessionInstance s : sss) {
            ChannelScheduleEvent e = new ChannelScheduleEvent();
            e.setSessionInstance(s);
            e.setTitle(s.getName());
            e.setStartDate(CommonFunctions.convertDateToLocalDateTime(s.getTransStartTime()));
            e.setEndDate(CommonFunctions.convertDateToLocalDateTime(s.getTransEndTime()));
            eventModel.addEvent(e);
        }
    }

    public void onEventSelect(SelectEvent selectEvent) {
        event = (ChannelScheduleEvent) selectEvent.getObject();
        selectedServiceSession = event.getServiceSession();
        fillBillSessions();
    }

    public void generateSessionsFutureBooking(SelectEvent event) {
        fromDate = null;
        fromDate = ((Date) event.getObject());
        sessionInstances = new ArrayList<>();
        Map m = new HashMap();

        Date currenDate = new Date();
        if (getFromDate().before(currenDate)) {
            JsfUtil.addErrorMessage("Please Select Future Date");
            return;
        }

        String sql = "";

        if (staff != null) {
            Calendar c = Calendar.getInstance();
            c.setTime(getFromDate());
            int wd = c.get(Calendar.DAY_OF_WEEK);

            sql = "Select s From ServiceSession s "
                    + " where s.retired=false "
                    + " and s.staff=:staff "
                    + " and s.sessionWeekday=:wd ";

            m.put("staff", getStaff());
            m.put("wd", wd);
            List<ServiceSession> tmp = getServiceSessionFacade().findByJpql(sql, m);
            calculateFee(tmp, channelBillController.getPaymentMethod());//check work future bokking
            sessionInstances = getChannelBean().generateSesionInstancesFromServiceSessions(tmp, fromDate);
        }

        billSessions = new ArrayList<>();
    }

    public boolean isPrintPreview() {
        return printPreview;
    }

    public void setPrintPreview(boolean printPreview) {
        this.printPreview = printPreview;
    }

    public List<SessionInstance> getServiceSessions() {
        return sessionInstances;
    }

    public void setServiceSessions(List<SessionInstance> serviceSessions) {
        this.sessionInstances = serviceSessions;
    }

    public ServiceSessionFacade getServiceSessionFacade() {
        return serviceSessionFacade;
    }

    public void setServiceSessionFacade(ServiceSessionFacade serviceSessionFacade) {
        this.serviceSessionFacade = serviceSessionFacade;
    }

    public List<BillSession> getBillSessions() {
        if (billSessions == null) {
            billSessions = new ArrayList<>();
        }
        return billSessions;
    }

    public void fillTemporaryBillSessions() {

        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelOnCall};

        List<BillType> bts = Arrays.asList(billTypes);

        String sql = "Select bs "
                + " From BillSession bs "
                + " where bs.retired=false"
                + " and bs.bill.billType in :bts"
                + " and type(bs.bill)=:class "
                + " and bs.bill.paid = false"
                + " and bs.sessionInstance=:ss "
                + " and bs.bill.billTypeAtomic = :bta"
                + " order by bs.serialNo ";
        HashMap hh = new HashMap();
        hh.put("bts", bts);
        hh
                .put("class", BilledBill.class
                );
        //hh.put("ssDate", getSelectedServiceSession().getSessionAt());
        hh.put("ss", getSelectedSessionInstance());
        hh.put("bta", BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_PENDING_PAYMENT);
        temporaryBillSessions = getBillSessionFacade().findByJpql(sql, hh, TemporalType.DATE);

        Bill b = new Bill();
        b.getPaidBill();

    }

    //    public void fillTemporaryBillSessions(SelectEvent event) {
//        selectedBillSession = null;
//        selectedServiceSession = ((ServiceSession) event.getObject());
//
//        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelOnCall, BillType.ChannelStaff};
//        List<BillType> bts = Arrays.asList(billTypes);
//
//        String sql = "Select bs From BillSession bs "
//                + " where bs.retired=false"
//                + " and bs.serviceSession=:ss "
//                + " and bs.bill.billType in :bt"
//                + " and type(bs.bill)=:class "
//                + " and bs.sessionDate= :ssDate "
//                + " order by bs.serialNo ";
//        HashMap hh = new HashMap();
//        hh.put("bt", bts);
//        hh.put("class", BilledBill.class);
//        hh.put("ssDate", getSelectedServiceSession().getSessionAt());
//        hh.put("ss", getSelectedServiceSession());
//        billSessions = getBillSessionFacade().findByJpql(sql, hh, TemporalType.DATE);
//        System.out.println("hh = " + hh);
//        System.out.println("getSelectedServiceSession().isTransLeave() = " + getSelectedServiceSession().isTransLeave());
//        if (getSelectedServiceSession().isTransLeave()) {
//            billSessions=null;
//        }
//        System.out.println("billSessions" + billSessions);
//
//    }
    public void findArrivals() {

        String sql = "Select bs From ArrivalRecord bs "
                + " where bs.retired=false"
                + " and bs.serviceSession=:ss "
                + " and bs.sessionDate= :ssDate ";
        HashMap hh = new HashMap();
        hh.put("ssDate", getSelectedServiceSession().getSessionDate());
        hh.put("ss", getSelectedServiceSession());
        arrivalRecord = (ArrivalRecord) fpFacade.findFirstByJpql(sql, hh);
    }

    public void markAsArrived() {
        if (selectedSessionInstance == null) {
            return;
        }
        if (selectedSessionInstance.getSessionDate() == null) {
            return;
        }
        if (arrivalRecord == null) {
            arrivalRecord = new ArrivalRecord();
            arrivalRecord.setSessionDate(selectedSessionInstance.getSessionDate());
            arrivalRecord.setSessionInstance(selectedSessionInstance);
            arrivalRecord.setCreatedAt(new Date());
            arrivalRecord.setCreater(sessionController.getLoggedUser());
            fpFacade.create(arrivalRecord);
        }
        selectedSessionInstance.setArrived(true);
        selectedSessionInstance.setArrivalRecord(arrivalRecord);
        sessionInstanceFacade.edit(selectedSessionInstance);
        arrivalRecord.setRecordTimeStamp(new Date());
        arrivalRecord.setApproved(false);
        fpFacade.edit(arrivalRecord);
        sendSmsOnChannelDoctorArrival();
    }

    public void markAsNotArrived() {
        if (selectedSessionInstance == null) {
            return;
        }
        if (selectedSessionInstance.getSessionDate() == null) {
            return;
        }
        if (arrivalRecord == null) {
            arrivalRecord = new ArrivalRecord();
            arrivalRecord.setSessionDate(selectedSessionInstance.getSessionDate());
            arrivalRecord.setSessionInstance(selectedSessionInstance);
            arrivalRecord.setCreatedAt(new Date());
            arrivalRecord.setCreater(sessionController.getLoggedUser());
            fpFacade.create(arrivalRecord);
        }
        selectedSessionInstance.setArrived(false);
        selectedSessionInstance.setArrivalRecord(arrivalRecord);
        sessionInstanceFacade.edit(selectedSessionInstance);
        arrivalRecord.setRecordTimeStamp(new Date());
        arrivalRecord.setApproved(false);
        fpFacade.edit(arrivalRecord);
        sendSmsOnChannelDoctorArrival();
    }

    public void markAsLeft() {
        if (selectedServiceSession == null) {
            return;
        }
        if (selectedServiceSession.getSessionDate() == null) {
            return;
        }
        if (arrivalRecord == null) {
            arrivalRecord = new ArrivalRecord();
            arrivalRecord.setSessionDate(selectedServiceSession.getSessionDate());
            arrivalRecord.setServiceSession(selectedServiceSession);
            arrivalRecord.setCreatedAt(new Date());
            arrivalRecord.setCreater(sessionController.getLoggedUser());
            fpFacade.create(arrivalRecord);
        }

        arrivalRecord.setApproved(true);
        arrivalRecord.setApprovedAt(new Date());
        arrivalRecord.setApprover(sessionController.getLoggedUser());
        fpFacade.edit(arrivalRecord);
    }

    public void markToCancel() {
        if (selectedBillSession == null) {
            JsfUtil.addErrorMessage("Nothing to cancel");
            return;
        }
        if (Boolean.TRUE.equals(selectedBillSession.getMarkedToRefund())) {
            JsfUtil.addErrorMessage("Cannot cancel a session marked for refund.");
            return;
        }
        selectedBillSession.setMarkedToCancel(true);
        selectedBillSession.setMarkedToCancelAt(new Date());
        selectedBillSession.setMarkedToCancelBy(sessionController.getLoggedUser());
        billSessionFacade.edit(selectedBillSession);
        JsfUtil.addErrorMessage("Marked to Cancelled");
    }

    public void markToCancelReversed() {
        if (selectedBillSession == null) {
            JsfUtil.addErrorMessage("Nothing to cancel");
            return;
        }
        if (Boolean.TRUE.equals(selectedBillSession.getMarkedToCancel())) {
            JsfUtil.addErrorMessage("Not a session marked as cancelled. Can not reverse.");
            return;
        }

        selectedBillSession.setMarkedToCancel(false);
        selectedBillSession.setMarkedToCancelAt(new Date());
        selectedBillSession.setMarkedToCancelBy(sessionController.getLoggedUser());
        billSessionFacade.edit(selectedBillSession);
        JsfUtil.addErrorMessage("Marked to Cancelle Reversed");
    }

    public void markToRefund() {
        if (selectedBillSession == null) {
            JsfUtil.addErrorMessage("Nothing to refund");
            return;
        }
        if (Boolean.TRUE.equals(selectedBillSession.getMarkedToCancel())) {
            JsfUtil.addErrorMessage("Cannot cancel a session marked for refund.");
            return;
        }

        selectedBillSession.setMarkedToRefund(true);
        selectedBillSession.setMarkedToRefundAt(new Date());
        selectedBillSession.setMarkedToRefundBy(sessionController.getLoggedUser());
        billSessionFacade.edit(selectedBillSession);
        JsfUtil.addErrorMessage("Marked to Refund");
    }

    public void markToRefundReversed() {
        if (selectedBillSession == null) {
            JsfUtil.addErrorMessage("Nothing to cancel");
            return;
        }
        if (Boolean.TRUE.equals(selectedBillSession.getMarkedToRefund())) {
            JsfUtil.addErrorMessage("Is not a session marked as to refund. Can not reverse.");
            return;
        }
        selectedBillSession.setMarkedToRefund(false);
        selectedBillSession.setMarkedToRefundAt(new Date());
        selectedBillSession.setMarkedToRefundBy(sessionController.getLoggedUser());
        billSessionFacade.edit(selectedBillSession);
        JsfUtil.addErrorMessage("Marked to Refund was reversed.");
    }

    public void markCurrentCompleteAndCallNext() {
        BillSession lastCompletedSession = null;
        BillSession currentSession = null;
        BillSession nextSession = null;

        // Iterate through the billSessions list
        for (int i = 0; i < getValidBillSessions().size(); i++) {
            BillSession bs = getValidBillSessions().get(i);
            if (Boolean.TRUE.equals(bs.getCurrentlyConsulted())) {
                // Mark the currently consulted session as completed
                bs.setCompleted(true);
                bs.setCurrentlyConsulted(false);
                lastCompletedSession = bs; // This becomes the last completed session
                billSessionFacade.edit(bs);

                // Check for the next session in the list
                if (i + 1 < getValidBillSessions().size()) {
                    nextSession = getValidBillSessions().get(i + 1);
                    nextSession.setCurrentlyConsulted(true);
                    nextSession.setNextInLine(false);
                    currentSession = nextSession; // This is now the currently consulting session
                    billSessionFacade.edit(nextSession);
                }
                break;
            }
        }

        // Set the next in line session if there is one
        if (nextSession != null && getValidBillSessions().size() > getValidBillSessions().indexOf(nextSession) + 1) {
            BillSession newNextInLine = getValidBillSessions().get(getValidBillSessions().indexOf(nextSession) + 1);
            newNextInLine.setNextInLine(true);
            billSessionFacade.edit(newNextInLine); // Update the next in line session
            selectedSessionInstance.setNextInLineBillSession(newNextInLine);
        } else {
            selectedSessionInstance.setNextInLineBillSession(null);
        }

        // Update the SessionInstance with the new lastCompleted, currentlyConsulting, and nextInLine sessions
        selectedSessionInstance.setLastCompletedBillSession(lastCompletedSession);
        selectedSessionInstance.setCurrentlyConsultingBillSession(currentSession);
        // Note: The next in line has already been set above if available

        // Persist changes to the SessionInstance
        sessionInstanceFacade.edit(selectedSessionInstance);
    }

    public List<BillSession> getValidBillSessions() {
        List<BillSession> validBillSessions = new ArrayList<>();
        if (billSessions == null) {
            return null;
        }
        if (billSessions.isEmpty()) {
            return validBillSessions;
        }
        for (BillSession tbs : billSessions) {
            if (tbs.getPaidBillSession() == null) {
                continue;
            }
            if (tbs.isRetired()) {
                continue;
            }
            if (tbs.getBill().isCancelled()) {
                continue;
            }
            validBillSessions.add(tbs);
        }
        return validBillSessions;
    }

    public void startFirstSession() {
        BillSession lastCompletedSession = null;
        BillSession currentSession = null;
        BillSession nextSession = null;
        boolean currentFound = false;

        if (getValidBillSessions() == null) {
            return;
        }
        if (getValidBillSessions().isEmpty()) {
            return;
        }

        currentSession = getValidBillSessions().get(0);
        currentSession.setCurrentlyConsulted(true);
        currentSession.setNextInLine(false);
        billSessionFacade.edit(currentSession);

        if (getValidBillSessions().size() > 1) {
            nextSession = getValidBillSessions().get(1);
            nextSession.setCurrentlyConsulted(false);
            nextSession.setNextInLine(true);
            billSessionFacade.edit(nextSession);
            selectedSessionInstance.setNextInLineBillSession(nextSession);
        }

        selectedSessionInstance.setLastCompletedBillSession(null);
        selectedSessionInstance.setCurrentlyConsultingBillSession(currentSession);
        sessionInstanceFacade.edit(selectedSessionInstance);

    }

    public void reverseCurrentCompleteAndCallPrevious() {
        BillSession currentSession = null;
        BillSession previousSession = null;

        // Find the index of the currently consulting session
        int currentIndex = -1;
        for (int i = 0; i < getValidBillSessions().size(); i++) {
            if (Boolean.TRUE.equals(getValidBillSessions().get(i).getCurrentlyConsulted())) {
                currentIndex = i;
                break;
            }
        }

        // If a currently consulting session is found
        if (currentIndex != -1) {
            // Reverse the completion of the current session
            currentSession = getValidBillSessions().get(currentIndex);
            currentSession.setCompleted(false);
            billSessionFacade.edit(currentSession);

            // There is a session before the current one
            if (currentIndex - 1 >= 0) {
                previousSession = getValidBillSessions().get(currentIndex - 1);

                // Reverse the last completed session to the previous session
                previousSession.setCurrentlyConsulted(true);
                if (!previousSession.isCompleted()) {
                    selectedSessionInstance.setLastCompletedBillSession(null);
                } else {
                    // If the previous session was completed, update the lastCompletedBillSession accordingly
                    selectedSessionInstance.setLastCompletedBillSession(previousSession);
                }
                billSessionFacade.edit(previousSession);

                // Update currently consulting session to previous session
                selectedSessionInstance.setCurrentlyConsultingBillSession(previousSession);

                // Set the nextInLineBillSession to the currentSession
                currentSession.setNextInLine(true);
                billSessionFacade.edit(currentSession);
                selectedSessionInstance.setNextInLineBillSession(currentSession);
            } else {
                // If there's no previous session, handle accordingly, perhaps clearing the currentlyConsulted status
                selectedSessionInstance.setCurrentlyConsultingBillSession(null);
                selectedSessionInstance.setNextInLineBillSession(null);
            }
        }

        // If a previous session is found and set as the current session
        if (previousSession != null) {
            // Update the currentlyConsulted status for the session that was just reversed
            currentSession.setCurrentlyConsulted(false);
            billSessionFacade.edit(currentSession);
        }

        // Update changes to SessionInstance
        sessionInstanceFacade.edit(selectedSessionInstance);
    }

    public void markSelectedAsCurrentSession() {
        if (selectedBillSession == null) {
            JsfUtil.addErrorMessage("Select");
            return;
        }
        BillSession currentSession = selectedBillSession;
        billSessionFacade.edit(currentSession);

        selectedSessionInstance.setCurrentlyConsultingBillSession(currentSession);
        if (selectedSessionInstance.getNextInLineBillSession() != null && selectedSessionInstance.getNextInLineBillSession().equals(currentSession)) {
            selectedSessionInstance.setNextInLineBillSession(null);
        }
        if (selectedSessionInstance.getLastCompletedBillSession() != null && selectedSessionInstance.getLastCompletedBillSession().equals(currentSession)) {
            selectedSessionInstance.setLastCompletedBillSession(null);
        }
        sessionInstanceFacade.edit(selectedSessionInstance);
    }

    public void markSelectedAsLastCompleted() {
        if (selectedBillSession == null) {
            JsfUtil.addErrorMessage("Select a session to mark as last completed.");
            return;
        }
        BillSession lastCompletedSession = selectedBillSession;
        billSessionFacade.edit(lastCompletedSession);

        selectedSessionInstance.setLastCompletedBillSession(lastCompletedSession);
        if (selectedSessionInstance.getCurrentlyConsultingBillSession() != null && selectedSessionInstance.getCurrentlyConsultingBillSession().equals(lastCompletedSession)) {
            selectedSessionInstance.setCurrentlyConsultingBillSession(null);
        }
        if (selectedSessionInstance.getNextInLineBillSession() != null && selectedSessionInstance.getNextInLineBillSession().equals(lastCompletedSession)) {
            selectedSessionInstance.setNextInLineBillSession(null);
        }
        sessionInstanceFacade.edit(selectedSessionInstance);
    }

    public void markSelectedAsNextInLine() {
        if (selectedBillSession == null) {
            JsfUtil.addErrorMessage("Select a session to mark as next in line.");
            return;
        }
        BillSession nextInLineSession = selectedBillSession;
        billSessionFacade.edit(nextInLineSession);

        selectedSessionInstance.setNextInLineBillSession(nextInLineSession);
        if (selectedSessionInstance.getCurrentlyConsultingBillSession() != null && selectedSessionInstance.getCurrentlyConsultingBillSession().equals(nextInLineSession)) {
            selectedSessionInstance.setCurrentlyConsultingBillSession(null);
        }
        if (selectedSessionInstance.getLastCompletedBillSession() != null && selectedSessionInstance.getLastCompletedBillSession().equals(nextInLineSession)) {
            selectedSessionInstance.setLastCompletedBillSession(null);
        }
        sessionInstanceFacade.edit(selectedSessionInstance);
    }

    public void resetAndSetSelectedAsCurrentlyConsulted() {
        if (selectedBillSession == null) {
            // Handle the case where no session is selected
            return;
        }

        BillSession nextInLineSession = null;
        BillSession lastCompletedSession = null;

        // Reset the status for all sessions and identify nextInLine and lastCompleted sessions
        for (int i = 0; i < billSessions.size(); i++) {
            BillSession bs = billSessions.get(i);
            bs.setNextInLine(false);
            bs.setCurrentlyConsulted(false);

            // Do not reset the completed status; determine nextInLine and lastCompleted sessions instead
            // If selectedBillSession is found, look for the next session that is not completed to be the nextInLine
            if (selectedBillSession.equals(bs) && i + 1 < billSessions.size()) {
                for (int j = i + 1; j < billSessions.size(); j++) {
                    if (!billSessions.get(j).isCompleted()) {
                        nextInLineSession = billSessions.get(j);
                        break;
                    }
                }
            }
            // Find the last completed session before the selectedBillSession
            if (selectedBillSession.equals(bs) && i - 1 >= 0) {
                for (int k = i - 1; k >= 0; k--) {
                    if (Boolean.TRUE.equals(billSessions.get(k).isCompleted())) {
                        lastCompletedSession = billSessions.get(k);
                        break;
                    }
                }
            }

            billSessionFacade.edit(bs);
        }

        // Set the selectedBillSession as currentlyConsulted
        selectedBillSession.setCurrentlyConsulted(true);
        billSessionFacade.edit(selectedBillSession);

        // Update the SessionInstance with nextInLine and lastCompleted sessions
        selectedSessionInstance.setCurrentlyConsultingBillSession(selectedBillSession);
        selectedSessionInstance.setLastCompletedBillSession(lastCompletedSession);
        selectedSessionInstance.setNextInLineBillSession(nextInLineSession);

        // If there's a nextInLine session, mark it accordingly
        if (nextInLineSession != null) {
            nextInLineSession.setNextInLine(true);
            billSessionFacade.edit(nextInLineSession);
        }
        // Similarly, update lastCompletedSession if necessary
        if (lastCompletedSession != null) {
            lastCompletedSession.setCompleted(true); // Ensure it's marked as completed
            billSessionFacade.edit(lastCompletedSession);
        }

        sessionInstanceFacade.edit(selectedSessionInstance);
    }

    public void fillSessionActivities() {
        if (selectedSessionInstance == null) {
            return;
        } else {
            if (selectedSessionInstance.getOriginatingSession().getActivities() == null || selectedSessionInstance.getOriginatingSession().getActivities().trim().equals("")) {
                return;
            }
            selectedAppointmentActivities = appointmentActivityController.findActivitiesByCodesOrNames(selectedSessionInstance.getOriginatingSession().getActivities());
        }
    }

    public boolean getActivityStatus(AppointmentActivity activity, BillSession selectedBillSession) {
        if (activity == null) {
            JsfUtil.addErrorMessage("No Activity Selected");
            return false;
        }
        if (selectedBillSession == null) {
            JsfUtil.addErrorMessage("No Session Selected");
            return false;
        }
        SessionInstanceActivity sia = sessionInstanceActivityController.findSessionInstanceActivity(selectedBillSession.getSessionInstance(), activity, selectedBillSession);
        if (sia == null) {
            return false;
        }

        if (sia.getActivityCompleted() == null) {
            return false;
        }
        return sia.getActivityCompleted();
    }

    public void markActivity(AppointmentActivity activity, BillSession selectedBillSession) {
        if (activity == null) {
            JsfUtil.addErrorMessage("No Activity Selected");
            return;
        }
        if (selectedBillSession == null) {
            JsfUtil.addErrorMessage("No Session Selected");
            return;
        }
        SessionInstanceActivity sia = sessionInstanceActivityController.findSessionInstanceActivity(selectedBillSession.getSessionInstance(), activity, selectedBillSession);
        if (sia == null) {
            sia = new SessionInstanceActivity();
            sia.setBillSession(selectedBillSession);
            sia.setSessionInstance(selectedBillSession.getSessionInstance());
            sia.setAppointmentActivity(activity);
        }
        sia.setActivityCompleted(true);
        sessionInstanceActivityController.save(sia);
        JsfUtil.addSuccessMessage("Marked");
    }

    public void unmarkActivity(AppointmentActivity activity, BillSession session) {
        if (activity == null) {
            JsfUtil.addErrorMessage("No Activity Selected");
            return;
        }
        if (session == null) {
            JsfUtil.addErrorMessage("No Session Selected");
            return;
        }
        SessionInstanceActivity sia = sessionInstanceActivityController.findSessionInstanceActivity(session.getSessionInstance(), activity, session);
        if (sia == null) {
            sia = new SessionInstanceActivity();
            sia.setBillSession(selectedBillSession);
            sia.setSessionInstance(selectedBillSession.getSessionInstance());
            sia.setAppointmentActivity(activity);
        }
        sia.setActivityCompleted(false);
        sessionInstanceActivityController.save(sia);
        JsfUtil.addSuccessMessage("Un Marked");
    }

    public String navigateToListSessionInstanceActivities(AppointmentActivity activity, SessionInstance instance) {
        if (activity == null) {
            JsfUtil.addErrorMessage("No Activity Selected");
            return null;
        }
        if (instance == null) {
            JsfUtil.addErrorMessage("No Instance is Selected");
            return null;
        }
        appointmentActivity = activity;
        return "/channel/channel_session_activities?faces-redirect=true";
    }

    // Reads the bookings of the selected session from the database. Saves nothing.
    private List<BillSession> findBillSessionsOfSelectedSession() {
        BillType[] billTypes = {
            BillType.ChannelAgent,
            BillType.ChannelCash,
            BillType.ChannelOnCall,
            BillType.ChannelStaff,
            BillType.ChannelCredit,
            BillType.ChannelResheduleWithPayment,
            BillType.ChannelResheduleWithOutPayment,};

        List<BillType> bts = Arrays.asList(billTypes);
        String sql = "Select bs "
                + " From BillSession bs "
                + " where bs.retired=false"
                + " and bs.bill.billType in :bts"
                + " and type(bs.bill)=:class "
                + " and bs.bill.billTypeAtomic != :bta"
                + " and bs.sessionInstance=:ss "
                + " order by bs.serialNo ";
        HashMap<String, Object> hh = new HashMap<>();

        Bill b = new Bill();
        b.getBillTypeAtomic();
        hh.put("bts", bts);
        hh.put("bta", BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_PENDING_PAYMENT);
        hh.put("class", BilledBill.class);
        hh.put("ss", getSelectedSessionInstance());

        return getBillSessionFacade().findByJpql(sql, hh, TemporalType.DATE);
    }

    // After a session time save: reload the bookings only. It does not recount or save the session instance again,
    // so a newer edit by another user is not overwritten.
    private void reloadBillSessionsWithoutSaving() {
        selectedBillSession = null;
        billSessions = findBillSessionsOfSelectedSession();
    }

    public void fillBillSessions() {
        selectedBillSession = null;
        billSessions = findBillSessionsOfSelectedSession();

        // Initialize counts
        long bookedPatientCount = 0;
        long paidPatientCount = 0;
        long completedPatientCount = 0;
        long cancelPatientCount = 0;
        long refundedPatientCount = 0;
        long onCallPatientCount = 0;
        long reservedBookingCount = 0;
        long sessionStartingNumber = 0;
        long nextAvailableAppointmentNumber = 0;

        if (selectedSessionInstance != null && selectedSessionInstance.getOriginatingSession() != null
                && selectedSessionInstance.getOriginatingSession().getSessionStartingNumber() != null
                && !selectedSessionInstance.getOriginatingSession().getSessionStartingNumber().trim().equals("")) {

            int ssn = Integer.parseInt(selectedSessionInstance.getOriginatingSession().getSessionStartingNumber().trim());
            sessionStartingNumber = ssn;
        } else {
            sessionStartingNumber = 1; // Use 1 instead of 01 since it's an integer
        }

        if (billSessions == null) {
            selectedSessionInstance.setBookedPatientCount(0l);
            selectedSessionInstance.setPaidPatientCount(0l);
            selectedSessionInstance.setCompletedPatientCount(0l);
            selectedSessionInstance.setRemainingPatientCount(0l);
            selectedSessionInstance.setNextAvailableAppointmentNumber(sessionStartingNumber);
            sessionInstanceController.save(selectedSessionInstance);
            return;
        }
        serialnumbersBySelectedSessionInstance = new ArrayList<>();
        // Loop through billSessions to calculate counts
        for (BillSession bs : billSessions) {
            if (bs != null) {
                bookedPatientCount++; // Always increment if bs is not null
                serialnumbersBySelectedSessionInstance.add(bs.getSerialNo());
                // Additional check for reserved status
                try {
                    if (bs.isReservedBooking()) {
                        reservedBookingCount++;
                    }
                } catch (NullPointerException npe) {
                    // Log or handle the fact that there was an NPE checking completion status

                }

                // Additional check for completion status
                try {
                    if (bs.isCompleted()) {
                        completedPatientCount++;
                    }
                } catch (NullPointerException npe) {
                    // Log or handle the fact that there was an NPE checking completion status

                }

                // Additional check for paid status
                try {
                    // Same rule as the session list and ChannelService (#27090)
                    if (ChannelBookingCountRules.isPaid(bs)) {
                        paidPatientCount++;
                    }
                } catch (NullPointerException npe) {
                    // Log or handle the fact that there was an NPE checking paid status

                }
                // Additional check for cancel status
                try {
                    if (bs.getBill().isCancelled()) {
                        cancelPatientCount++;
                    }
                } catch (NullPointerException npe) {
                    // Log or handle the fact that there was an NPE checking paid status

                }

                // Additional check for refund status
                try {
                    if (bs.getBill().isRefunded()) {
                        refundedPatientCount++;
                    }
                } catch (NullPointerException npe) {
                    // Log or handle the fact that there was an NPE checking paid status

                }

                // Additional check for Oncall status
                try {
                    if (ChannelBookingCountRules.isOnCall(bs)) {
                        onCallPatientCount++;
                    }
                } catch (NullPointerException npe) {
                    // Log or handle the fact that there was an NPE checking paid status

                }
            }
        }

        // Set calculated counts to selectedSessionInstance
        selectedSessionInstance.setBookedPatientCount(bookedPatientCount);

        selectedSessionInstance.setPaidPatientCount(paidPatientCount);

        selectedSessionInstance.setCompletedPatientCount(completedPatientCount);

        selectedSessionInstance.setCancelPatientCount(cancelPatientCount);

        selectedSessionInstance.setRefundedPatientCount(refundedPatientCount);

        selectedSessionInstance.setOnCallPatientCount(onCallPatientCount);

        selectedSessionInstance.setReservedBookingCount(reservedBookingCount);

        selectedSessionInstance.setNextAvailableAppointmentNumber(generateNextAvailableAppointmentNumberBySessionInstance(selectedSessionInstance, serialnumbersBySelectedSessionInstance));

        // Assuming remainingPatientCount is calculated as booked - completed
        selectedSessionInstance.setRemainingPatientCount(bookedPatientCount
                - completedPatientCount);
        sessionInstanceController.save(selectedSessionInstance);
    }

    public long generateNextAvailableAppointmentNumberBySessionInstance(SessionInstance ssi, List<Integer> serialNumberArray) {
        long nextAvailable = 0;

        if (ssi == null || serialNumberArray == null) {
            return nextAvailable;
        }

        List<Integer> reservedNumbersBySessionInstance = CommonFunctions.convertStringToIntegerList(ssi.getReserveNumbers());

        if (reservedNumbersBySessionInstance != null && !reservedNumbersBySessionInstance.isEmpty()) {
            serialNumberArray.removeAll(reservedNumbersBySessionInstance);
        }

        int maxNumber = 0;
        if (!serialNumberArray.isEmpty()) {
            maxNumber = serialNumberArray.stream().max(Integer::compareTo).orElse(0);
        }

        nextAvailable = maxNumber + 1;

        while (reservedNumbersBySessionInstance.contains((int) nextAvailable)) {
            nextAvailable++;
        }

        return nextAvailable;
    }

    public void fillBillSessions(List<SessionInstance> sessionInstances) {
        if (sessionInstances == null || sessionInstances.isEmpty()) {
            return;
        }

        // An API booking is counted once, by its completed bill, which has no paidBillSession of its own (#24927)
        // JPQL, not native SQL: native table names break on case-sensitive MySQL (#25001)
        String jpql = "select bs.sessionInstance.id, "
                + " count(bs), "
                + " sum(case when bs.rescheduledToBillSession is null and (bs.paidBillSession is not null or b.billTypeAtomic = :apiCompleted"
                + "   or fb1.billTypeAtomic = :apiCompleted or fb2.billTypeAtomic = :apiCompleted or fb3.billTypeAtomic = :apiCompleted) then 1 else 0 end), "
                + " sum(case when bs.completed = true then 1 else 0 end), "
                + " sum(case when b.cancelled = true then 1 else 0 end), "
                + " sum(case when b.refunded = true then 1 else 0 end), "
                + " sum(case when bs.paidBillSession is null and b.cancelled = false and (b.billTypeAtomic is null or b.billTypeAtomic <> :apiCompleted)"
                + "   and (fb1.billTypeAtomic is null or fb1.billTypeAtomic <> :apiCompleted)"
                + "   and (fb2.billTypeAtomic is null or fb2.billTypeAtomic <> :apiCompleted)"
                + "   and (fb3.billTypeAtomic is null or fb3.billTypeAtomic <> :apiCompleted) then 1 else 0 end), "
                + " sum(case when bs.reservedBooking = true then 1 else 0 end) "
                + " from BillSession bs join bs.bill b "
                // the first bills of a reschedule chain (three steps back), to find an online origin
                + " left join bs.rescheduledFromBillSession f1 left join f1.bill fb1 "
                + " left join f1.rescheduledFromBillSession f2 left join f2.bill fb2 "
                + " left join f2.rescheduledFromBillSession f3 left join f3.bill fb3 "
                + " where bs.retired = false "
                + " and b.billType in :bts "
                + " and type(b) = :class "
                + " and (b.billTypeAtomic is null or b.billTypeAtomic <> :pending) "
                + " and bs.sessionInstance.id in :ids "
                + " group by bs.sessionInstance.id";

        List<Long> sessionInstanceIds = sessionInstances.stream()
                .map(SessionInstance::getId)
                .collect(Collectors.toList());
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("apiCompleted", BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT);
        parameters.put("pending", BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_PENDING_PAYMENT);
        parameters.put("bts", Arrays.asList(BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelOnCall, BillType.ChannelStaff,
                BillType.ChannelCredit, BillType.ChannelResheduleWithPayment, BillType.ChannelResheduleWithOutPayment));
        parameters.put("class", BilledBill.class);
        parameters.put("ids", sessionInstanceIds);

        List<Object[]> results = billSessionFacade.findObjectsArrayByJpql(jpql, parameters, TemporalType.TIMESTAMP);

        // Process the results
        Map<Long, SessionInstance> sessionInstanceMap = sessionInstances.stream()
                .collect(Collectors.toMap(SessionInstance::getId, si -> si));

        for (Object[] result : results) {
            Long sessionInstanceId = ((Number) result[0]).longValue();
            long bookedPatientCount = ((Number) result[1]).longValue();
            long paidPatientCount = ((Number) result[2]).longValue();
            long completedPatientCount = ((Number) result[3]).longValue();
            long cancelPatientCount = ((Number) result[4]).longValue();
            long refundedPatientCount = ((Number) result[5]).longValue();
            long onCallPatientCount = ((Number) result[6]).longValue();
            long reservedBookingCount = ((Number) result[7]).longValue();

            SessionInstance sessionInstance = sessionInstanceMap.get(sessionInstanceId);
            if (sessionInstance != null) {
                sessionInstance.setBookedPatientCount(bookedPatientCount);
                sessionInstance.setPaidPatientCount(paidPatientCount);
                sessionInstance.setCompletedPatientCount(completedPatientCount);
                sessionInstance.setCancelPatientCount(cancelPatientCount);
                sessionInstance.setRefundedPatientCount(refundedPatientCount);
                sessionInstance.setOnCallPatientCount(onCallPatientCount);
                sessionInstance.setReservedBookingCount(reservedBookingCount);
                sessionInstance.setRemainingPatientCount(bookedPatientCount - completedPatientCount);

                sessionInstanceController.save(sessionInstance);
            }
            sessionInstanceMap.remove(sessionInstanceId);
        }

        // A session with no counted bill (e.g. only pending online bills) has no result row; clear stale stored counts
        for (SessionInstance sessionInstance : sessionInstanceMap.values()) {
            if (!hasNonZeroBookingCount(sessionInstance)) {
                continue;
            }
            // Re-check and write under the booking lock, so a booking cannot commit between the count and the zero save
            try (SessionBookingLock.Hold hold = SessionBookingLock.acquire(sessionInstance)) {
                if (countCountedBillSessions(sessionInstance) == 0) {
                    sessionInstance.setBookedPatientCount(0L);
                    sessionInstance.setPaidPatientCount(0L);
                    sessionInstance.setCompletedPatientCount(0L);
                    sessionInstance.setCancelPatientCount(0L);
                    sessionInstance.setRefundedPatientCount(0L);
                    sessionInstance.setOnCallPatientCount(0L);
                    sessionInstance.setReservedBookingCount(0L);
                    sessionInstance.setRemainingPatientCount(0L);
                    sessionInstanceController.save(sessionInstance);
                }
            }
        }
    }

    private long countCountedBillSessions(SessionInstance si) {
        String jpql = "select count(bs) from BillSession bs "
                + " where bs.retired=false"
                + " and bs.sessionInstance=:si"
                + " and bs.bill.billType in :bt"
                + " and type(bs.bill)=:class"
                + " and (bs.bill.billTypeAtomic is null or bs.bill.billTypeAtomic <> :bta)";
        Map<String, Object> params = new HashMap<>();
        params.put("si", si);
        params.put("bt", Arrays.asList(BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelOnCall, BillType.ChannelStaff,
                BillType.ChannelCredit, BillType.ChannelResheduleWithPayment, BillType.ChannelResheduleWithOutPayment));
        params.put("class", BilledBill.class);
        params.put("bta", BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_PENDING_PAYMENT);
        return billSessionFacade.findLongByJpql(jpql, params);
    }

    private boolean hasNonZeroBookingCount(SessionInstance si) {
        Long[] counts = {si.getBookedPatientCount(), si.getPaidPatientCount(), si.getCompletedPatientCount(),
            si.getCancelPatientCount(), si.getRefundedPatientCount(), si.getOnCallPatientCount(),
            si.getReservedBookingCount(), si.getRemainingPatientCount()};
        for (Long c : counts) {
            if (c != null && c != 0L) {
                return true;
            }
        }
        return false;
    }

    private boolean errorCheckForAddingNewBooking() {
        if (getSelectedSessionInstance() == null) {
            errorText = "Please Select Specility and Doctor.";
            JsfUtil.addErrorMessage("Please Select Specility and Doctor.");
            return true;
        }

        if (getSelectedSessionInstance().isDeactivated()) {
            errorText = "******** Doctor Leave day Can't Channel ********";
            JsfUtil.addErrorMessage("Doctor Leave day Can't Channel.");
            return true;
        }

        if (getSelectedSessionInstance().getOriginatingSession() == null) {
            errorText = "Please Select Session.";
            JsfUtil.addErrorMessage("Please Select Session");
            return true;
        }

        if (getPatient().getPerson().getName() == null || getPatient().getPerson().getName().trim().equals("")) {
            errorText = "Can not bill without Patient.";
            JsfUtil.addErrorMessage("Can't Settle Without Patient.");
            return true;
        }
        if ((getPatient().getPerson().getPhone() == null || getPatient().getPerson().getPhone().trim().equals("")) && !getSessionController().getInstitutionPreference().isChannelSettleWithoutPatientPhoneNumber()) {
            errorText = "Can not bill without Patient Contact Number.";
            JsfUtil.addErrorMessage("Can't Settle Without Patient Contact Number.");
            return true;
        }

        if (paymentMethod == null) {
            errorText = "Please select Paymentmethod";
            JsfUtil.addErrorMessage("Please select Paymentmethod");
            return true;
        }

        if (paymentMethod == PaymentMethod.Agent) {
            if (institution == null) {
                errorText = "Please select Agency";
                JsfUtil.addErrorMessage("Please select Agency");
                return true;
            }

            if (institution.getBallance() - getSelectedSessionInstance().getOriginatingSession().getTotal() < 0 - institution.getAllowedCreditLimit()) {
                errorText = "Agency Balance is Not Enough";
                JsfUtil.addErrorMessage("Agency Balance is Not Enough");
                return true;
            }
            if (agentReferenceBookController.checkAgentReferenceNumber(getAgentRefNo()) && !getSessionController().getInstitutionPreference().isChannelWithOutReferenceNumber()) {
                errorText = "Invaild Reference Number.";
                JsfUtil.addErrorMessage("Invaild Reference Number.");
                return true;
            }
            if (agentReferenceBookController.checkAgentReferenceNumberAlredyExsist(getAgentRefNo(), institution, BillType.ChannelAgent, PaymentMethod.Agent) && !getSessionController().getInstitutionPreference().isChannelWithOutReferenceNumber()) {
                errorText = "This Reference Number( " + getAgentRefNo() + " ) is alredy Given.";
                JsfUtil.addErrorMessage("This Reference Number is alredy Given.");
                setAgentRefNo("");
                return true;
            }
            if (agentReferenceBookController.checkAgentReferenceNumber(institution, getAgentRefNo()) && !getSessionController().getInstitutionPreference().isChannelWithOutReferenceNumber()) {
                errorText = "This Reference Number is Blocked Or This channel Book is Not Issued.";
                JsfUtil.addErrorMessage("This Reference Number is Blocked Or This channel Book is Not Issued.");
                return true;
            }
        }
        if (paymentMethod == PaymentMethod.Staff) {
            if (toStaff == null) {
                errorText = "Please Select Staff.";
                JsfUtil.addErrorMessage("Please Select Staff.");
                return true;
            }
        }
        ////System.out.println("getSessionController().getInstitutionPreference().isChannelWithOutReferenceNumber() = " + getSessionController().getInstitutionPreference().isChannelWithOutReferenceNumber());
        if (institution != null) {
            if (getAgentRefNo().trim().isEmpty() && !getSessionController().getInstitutionPreference().isChannelWithOutReferenceNumber()) {
                errorText = "Please Enter Agent Ref No";
                JsfUtil.addErrorMessage("Please Enter Agent Ref No.");
                return true;
            }
        }
        ////System.out.println("getSessionController().getInstitutionPreference().isChannelWithOutReferenceNumber() = " + getSessionController().getInstitutionPreference().isChannelWithOutReferenceNumber());
        if (getSelectedSessionInstance().getOriginatingSession().getMaxNo() != 0.0 && getSelectedSessionInstance().getTransDisplayCountWithoutCancelRefund() >= getSelectedSessionInstance().getOriginatingSession().getMaxNo()) {
            errorText = "No Space to Book.";
            JsfUtil.addErrorMessage("No Space to Book");
            return true;
        }

        ////System.out.println("getSessionController().getInstitutionPreference().isChannelWithOutReferenceNumber() = " + getSessionController().getInstitutionPreference().isChannelWithOutReferenceNumber());
        return false;
    }

    public void fillAbsentBillSessions(SelectEvent event) {
        selectedBillSession = null;
        selectedServiceSession = ((ServiceSession) event.getObject());

        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelOnCall, BillType.ChannelStaff, BillType.ChannelCredit};
        List<BillType> bts = Arrays.asList(billTypes);

        String sql = "Select bs From BillSession bs "
                + " where bs.retired=false"
                + " and bs.serviceSession=:ss "
                + " and bs.bill.billType in :bt "
                + " and bs.absent=true "
                + " and type(bs.bill)=:class "
                + " and bs.sessionDate= :ssDate "
                + " order by bs.serialNo ";
        HashMap hh = new HashMap();
        hh.put("bt", bts);
        hh
                .put("class", BilledBill.class
                );
        hh.put(
                "ssDate", getSelectedServiceSession().getSessionAt());
        hh.put(
                "ss", getSelectedServiceSession());
        billSessions = getBillSessionFacade().findByJpql(sql, hh, TemporalType.DATE);
        //absentCount=billSessions.size();

    }

    public String paySelectedDoctor() {
        // if (getSpeciality() == null) {
        //     JsfUtil.addErrorMessage("Please Select Specility And Staff");
        //     return "";
        // }
        // if (getStaff() == null) {
        //     JsfUtil.addErrorMessage("Please Select Staff");
        //     return "";
        // }

        if (selectedBillSession == null || selectedBillSession.getSessionInstance() == null) {
            JsfUtil.addErrorMessage("Bill Session or Session Instance is not selected");
            return "";
        }
        if (selectedBillSession.getStaff() == null) {
            JsfUtil.addErrorMessage("Please Select Staff");
            return "";
        } else {
            if (selectedBillSession.getStaff().getSpeciality() == null) {
                JsfUtil.addErrorMessage("Please Select Speciality");
                return "";
            }
        }
        channelStaffPaymentBillController.makenull();
        channelStaffPaymentBillController.setSpeciality(selectedBillSession.getStaff().getSpeciality());
        channelStaffPaymentBillController.setCurrentStaff(selectedBillSession.getStaff());
        channelStaffPaymentBillController.setConsiderDate(true);
        channelStaffPaymentBillController.calculateDueFees();

        return "/channel/channel_payment_staff_bill?faces-redirect=true";

    }

    public String paySelectedSession() {
        if (getSelectedSessionInstance() == null) {
            JsfUtil.addErrorMessage("Please Select Session Instance");
            return "";
        }
        if (selectedSessionInstance.getOriginatingSession() == null) {
            JsfUtil.addErrorMessage("Please Select Session");
            return "";
        }
        if (selectedSessionInstance.getOriginatingSession().getStaff() == null) {
            JsfUtil.addErrorMessage("Please Select Staff");
            return "";
        }
        if (selectedSessionInstance.getOriginatingSession().getStaff().getSpeciality() == null) {
            JsfUtil.addErrorMessage("Please Select Speciality");
            return "";
        }
        channelStaffPaymentBillController.setSessionInstance(selectedSessionInstance);
        channelStaffPaymentBillController.calculateSessionDueFees();
        return "/channel/channel_payment_session?faces-redirect=true";

    }

    public String paySelectedSessionByDates() {
        if (getSelectedSessionInstance() == null) {
            JsfUtil.addErrorMessage("Please Select Session Instance");
            return "";
        }
        if (selectedSessionInstance.getOriginatingSession() == null) {
            JsfUtil.addErrorMessage("Please Select Session");
            return "";
        }
        if (selectedSessionInstance.getOriginatingSession().getStaff() == null) {
            JsfUtil.addErrorMessage("Please Select Staff");
            return "";
        }
        if (selectedSessionInstance.getOriginatingSession().getStaff().getSpeciality() == null) {
            JsfUtil.addErrorMessage("Please Select Speciality");
            return "";
        }
        channelStaffPaymentBillController.setSessionInstance(selectedSessionInstance);
        channelStaffPaymentBillController.calculateSessionDueFees();
        return "/channel/channel_payment_session_by_dates?faces-redirect=true";

    }

    private Bill saveBilledBill(boolean forReservedNumbers) {
        Bill savingBill = createBill();
        BillItem savingBillItemForSession = createSessionItem(savingBill);

        PriceMatrix priceMatrix;
        if (itemsAddedToBooking != null && !itemsAddedToBooking.isEmpty()) {
            for (Item ai : itemsAddedToBooking) {
                BillItem aBillItem = createAdditionalItem(savingBill, ai);
                getAdditionalBillItems().add(aBillItem);
            }
        }
        BillSession savingBillSession;

        savingBillSession = createBillSession(savingBill, savingBillItemForSession, forReservedNumbers);

        List<BillFee> savingBillFees = new ArrayList<>();

        priceMatrix = priceMatrixController.fetchChannellingMemberShipDiscount(paymentMethod, paymentScheme, selectedSessionInstance.getOriginatingSession().getCategory());
//        System.out.println("priceMatrix = " + priceMatrix);

        List<BillFee> savingBillFeesFromSession = createBillFeeForSessions(savingBill, savingBillItemForSession, false, priceMatrix);

        List<BillFee> savingBillFeesFromAdditionalItems = new ArrayList<>();

        if (additionalBillItems != null && !additionalBillItems.isEmpty()) {
            for (BillItem abi : additionalBillItems) {
                List<BillFee> blf = createBillFeeForSessions(savingBill, abi, addedItemFees, priceMatrix);
                for (BillFee bf : blf) {
                    savingBillFeesFromAdditionalItems.add(bf);
                }
            }
        }

        if (savingBillFeesFromSession != null) {
            savingBillFees.addAll(savingBillFeesFromSession);
        }
        if (!savingBillFeesFromAdditionalItems.isEmpty()) {
            savingBillFees.addAll(savingBillFeesFromAdditionalItems);
        }

        List<BillItem> savingBillItems = new ArrayList<>();
        savingBillItems.add(savingBillItemForSession);
        getBillItemFacade().edit(savingBillItemForSession);
        savingBillItemForSession.setHospitalFee(billBeanController.calFeeValue(FeeType.OwnInstitution, savingBillItemForSession));
        savingBillItemForSession.setStaffFee(billBeanController.calFeeValue(FeeType.Staff, savingBillItemForSession));
        savingBillItemForSession.setBillSession(savingBillSession);

        getBillSessionFacade().edit(savingBillSession);
        savingBill.setHospitalFee(billBeanController.calFeeValue(FeeType.OwnInstitution, savingBill));
        savingBill.setStaffFee(billBeanController.calFeeValue(FeeType.Staff, savingBill));
        savingBill.setSingleBillItem(savingBillItemForSession);
        savingBill.setSingleBillSession(savingBillSession);
        savingBill.setBillItems(savingBillItems);
        savingBill.setBillFees(savingBillFees);
        savingBill.setCashPaid(cashPaid);
        savingBill.setCashBalance(cashBalance);

        if (additionalBillItems != null && !additionalBillItems.isEmpty()) {
            savingBill.getBillItems().addAll(additionalBillItems);
        }

        if (savingBill.getBillType() == BillType.ChannelAgent) {
            updateBallance(savingBill.getCreditCompany(), 0 - savingBill.getNetTotal(), HistoryType.ChannelBooking, savingBill, savingBillItemForSession, savingBillSession, savingBillItemForSession.getAgentRefNo());
            savingBill.setBalance(0.0);
            savingBillSession.setPaidBillSession(savingBillSession);
        } else if (savingBill.getBillType() == BillType.ChannelCash) {
            savingBill.setBalance(0.0);
            savingBillSession.setPaidBillSession(savingBillSession);
        } else if (savingBill.getBillType() == BillType.ChannelOnCall) {
            savingBill.setBalance(savingBill.getNetTotal());
        } else if (savingBill.getBillType() == BillType.ChannelStaff) {
            savingBill.setBalance(0.0);
            savingBillSession.setPaidBillSession(savingBillSession);
        }

        savingBill.setSingleBillItem(savingBillItemForSession);
        savingBill.setSingleBillSession(savingBillSession);
        if (referredBy != null) {
            savingBill.setReferredBy(referredBy);
        }
        if (referredByInstitution != null) {
            savingBill.setReferenceInstitution(referredByInstitution);
        }
        if (collectingCentre != null) {
            savingBill.setCollectingCentre(collectingCentre);
        }
        if (savingBill.getPaidAmount() == 0.0) {
            if (!(savingBill.getPaymentMethod() == PaymentMethod.OnCall)) {
                savingBill.setPaidAmount(feeNetTotalForSelectedBill);
            } else {
                if (feeNetTotalForSelectedBill != null) {
                    savingBill.setNetTotal(feeNetTotalForSelectedBill);
                }
            }
        }

        calculateBillTotalsFromBillFees(savingBill, savingBillFees);

        getBillFacade().edit(savingBill);
        getBillSessionFacade().edit(savingBillSession);
        return savingBill;
    }

    private BillSession saveBilledBillForPatientPortal() {
        paymentMethod = PaymentMethod.OnlineSettlement;
        paymentScheme = null;
        Bill savingBill = new BilledBill();
        savingBill.setStaff(getSelectedSessionInstance().getOriginatingSession().getStaff());
        savingBill.setToStaff(toStaff);
        savingBill.setAppointmentAt(getSelectedSessionInstance().getSessionDate());
        savingBill.setTotal(getSelectedSessionInstance().getOriginatingSession().getTotal());
        savingBill.setNetTotal(getSelectedSessionInstance().getOriginatingSession().getTotal());
        savingBill.setPaymentMethod(paymentMethod);
        savingBill.setPatient(getPatient());
        savingBill.setToDepartment(getSelectedSessionInstance().getDepartment());
        savingBill.setToInstitution(getSelectedSessionInstance().getInstitution());
        savingBill.setDepartment(selectedSessionInstance.getDepartment());
        savingBill.setInstitution(selectedSessionInstance.getInstitution());
        savingBill.setBillType(BillType.ChannelOnCall);
        savingBill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_PENDING_PAYMENT);
        savingBill.setRetired(true);
        String deptId = generateBillNumberDeptIdForOnlinePayment(savingBill);

        if (deptId.equals("")) {
            return null;
        }
        savingBill.setDeptId(deptId);
        savingBill.setInsId(deptId);
        savingBill.setPaidAmount(0.0);
        savingBill.setBalance(getSelectedSessionInstance().getOriginatingSession().getTotal());
        savingBill.setBillDate(new Date());
        savingBill.setBillTime(new Date());
        savingBill.setCreatedAt(new Date());
        getBillFacade().create(savingBill);

        BillItem savingBillItem = new BillItem();
        savingBillItem.setAdjustedValue(0.0);
        savingBillItem.setAgentRefNo(agentRefNo);
        savingBillItem.setBill(savingBill);
        savingBillItem.setBillTime(new Date());
        savingBillItem.setCreatedAt(new Date());
        savingBillItem.setGrossValue(getSelectedSessionInstance().getOriginatingSession().getTotal());
        savingBillItem.setItem(getSelectedSessionInstance().getOriginatingSession());
        savingBillItem.setNetRate(getSelectedSessionInstance().getOriginatingSession().getTotal());
        savingBillItem.setNetValue(getSelectedSessionInstance().getOriginatingSession().getTotal());
        savingBillItem.setQty(1.0);
        savingBillItem.setRate(getSelectedSessionInstance().getOriginatingSession().getTotal());
        savingBillItem.setSessionDate(getSelectedSessionInstance().getSessionAt());
        billItemFacade.create(savingBillItem);

        BillItem additionalBillItem = createAdditionalItem(savingBill, itemToAddToBooking);

        if (itemToAddToBooking != null) {
            BillItem bi = new BillItem();
            bi.setAdjustedValue(0.0);
            bi.setAgentRefNo(agentRefNo);
            bi.setBill(savingBill);
            bi.setBillTime(new Date());
            bi.setCreatedAt(new Date());
            bi.setGrossValue(itemToAddToBooking.getDblValue());
            bi.setItem(itemToAddToBooking);
            bi.setNetRate(itemToAddToBooking.getDblValue());
            bi.setNetValue(itemToAddToBooking.getDblValue());
            bi.setQty(1.0);
            bi.setRate(itemToAddToBooking.getDblValue());
            bi.setSessionDate(getSelectedSessionInstance().getSessionAt());
            billItemFacade.create(bi);
        }

        BillSession savingBillSession;
        savingBillSession = createBillSession(savingBill, savingBillItem, false);

        List<BillFee> savingBillFees = new ArrayList<>();

        List<BillFee> savingBillFeesFromSession = createBillFeeForSessionsForPatientPortal(savingBill, savingBillItem, false);
        List<BillFee> savingBillFeesFromAdditionalItem = createBillFeeForSessionsForPatientPortal(savingBill, additionalBillItem, true);

        if (savingBillFeesFromSession != null) {
            savingBillFees.addAll(savingBillFeesFromSession);
        }
        if (savingBillFeesFromAdditionalItem != null) {
            savingBillFees.addAll(savingBillFeesFromAdditionalItem);
        }

        List<BillItem> savingBillItems = new ArrayList<>();
        savingBillItems.add(savingBillItem);
        getBillItemFacade().edit(savingBillItem);
        savingBillItem.setHospitalFee(billBeanController.calFeeValue(FeeType.OwnInstitution, savingBillItem));
        savingBillItem.setStaffFee(billBeanController.calFeeValue(FeeType.Staff, savingBillItem));
        savingBillItem.setBillSession(savingBillSession);
        getBillSessionFacade().edit(savingBillSession);
        savingBill.setHospitalFee(billBeanController.calFeeValue(FeeType.OwnInstitution, savingBill));
        savingBill.setStaffFee(billBeanController.calFeeValue(FeeType.Staff, savingBill));
        savingBill.setSingleBillItem(savingBillItem);
        savingBill.setSingleBillSession(savingBillSession);
        savingBill.setBillItems(savingBillItems);
        savingBill.setBillFees(savingBillFees);
        savingBill.setBalance(savingBill.getNetTotal());
        savingBill.setSingleBillItem(savingBillItem);
        savingBill.setSingleBillSession(savingBillSession);

        calculateBillTotalsFromBillFees(savingBill, savingBillFees);

        getBillFacade().edit(savingBill);
        getBillSessionFacade().edit(savingBillSession);
        return savingBillSession;
    }

    public List<Payment> createPayment(Bill bill, PaymentMethod pm) {
        List<Payment> ps = new ArrayList<>();
        if (pm == PaymentMethod.MultiplePaymentMethods) {
            for (ComponentDetail cd : paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                Payment p = new Payment();
                p.setBill(bill);
                p.setInstitution(getSessionController().getInstitution());
                p.setDepartment(getSessionController().getDepartment());
                p.setCreatedAt(new Date());
                p.setCreater(getSessionController().getLoggedUser());
                p.setPaymentMethod(cd.getPaymentMethod());

                switch (cd.getPaymentMethod()) {
                    case Card:
                        p.setBank(cd.getPaymentMethodData().getCreditCard().getInstitution());
                        p.setCreditCardRefNo(cd.getPaymentMethodData().getCreditCard().getNo());
                        p.setPaidValue(cd.getPaymentMethodData().getCreditCard().getTotalValue());
                        break;
                    case Cheque:
                        p.setChequeDate(cd.getPaymentMethodData().getCheque().getDate());
                        p.setChequeRefNo(cd.getPaymentMethodData().getCheque().getNo());
                        p.setPaidValue(cd.getPaymentMethodData().getCheque().getTotalValue());
                        break;
                    case Cash:
                        p.setPaidValue(cd.getPaymentMethodData().getCash().getTotalValue());
                        break;
                    case ewallet:
                    case OnlineSettlement:
                        // Each part keeps its own amount, so reports show it under its own method
                        p.setPaidValue(MultiplePaymentSplitService.lineAmount(cd));
                        break;
                    case Slip:
                        p.setPaidValue(MultiplePaymentSplitService.lineAmount(cd));
                        p.setBank(cd.getPaymentMethodData().getSlip().getInstitution());
                        p.setRealizedAt(cd.getPaymentMethodData().getSlip().getDate());
                        break;
                    case Staff:
                        p.setPaidValue(cd.getPaymentMethodData().getStaffCredit().getTotalValue());
                        if (cd.getPaymentMethodData().getStaffCredit().getToStaff() != null) {
                            staffBean.updateStaffCredit(cd.getPaymentMethodData().getStaffCredit().getToStaff(), cd.getPaymentMethodData().getStaffCredit().getTotalValue());
                            JsfUtil.addSuccessMessage("Staff Welfare Balance Updated");
                        }
                        break;
                    case Agent:
                    case Credit:
                    case PatientDeposit:
                    case OnCall:
                    case YouOweMe:
                    case MultiplePaymentMethods:
                    default:
                        break;
                }

                paymentFacade.create(p);
                ps.add(p);
            }
        } else {
            Payment p = new Payment();
            p.setBill(bill);
            p.setInstitution(getSessionController().getInstitution());
            p.setDepartment(getSessionController().getDepartment());
            p.setCreatedAt(new Date());
            p.setCreater(getSessionController().getLoggedUser());
            p.setPaymentMethod(pm);

            switch (pm) {
                case Card:
                    p.setBank(paymentMethodData.getCreditCard().getInstitution());
                    p.setCreditCardRefNo(paymentMethodData.getCreditCard().getNo());
                    break;
                case Cheque:
                    p.setChequeDate(paymentMethodData.getCheque().getDate());
                    p.setChequeRefNo(paymentMethodData.getCheque().getNo());
                    break;
                case Cash:
                    break;
                case ewallet:
                    break;
                case Agent:
                    p.setInstitution(institution);
                case Credit:
                    break;
                case PatientDeposit:
                    break;
                case Slip:
                    p.setBank(paymentMethodData.getSlip().getInstitution());
                    p.setRealizedAt(paymentMethodData.getSlip().getDate());
                case OnCall:
                    break;
                case OnlineSettlement:
                    break;
                case Staff:
                    break;
                case YouOweMe:
                    break;
                case MultiplePaymentMethods:
                    break;
            }

            p.setPaidValue(p.getBill().getNetTotal());
            paymentFacade.create(p);

            ps.add(p);
        }
        return ps;
    }

    public void updateBallance(Institution ins, double transactionValue, HistoryType historyType, Bill bill, BillItem billItem, BillSession selectedBillSession, String refNo) {
        AgentHistory agentHistory = new AgentHistory();
        agentHistory.setCreatedAt(new Date());
        agentHistory.setCreater(getSessionController().getLoggedUser());
        agentHistory.setBill(bill);
        agentHistory.setBillItem(billItem);
        agentHistory.setBillSession(selectedBillSession);
        agentHistory.setBalanceBeforeTransaction(ins.getBallance());
        agentHistory.setTransactionValue(transactionValue);
        agentHistory.setReferenceNumber(refNo);
        agentHistory.setHistoryType(historyType);
        double[] balances = getInstitutionFacade().adjustBalance(ins, transactionValue);
        if (balances != null) {
            agentHistory.setBalanceBeforeTransaction(balances[0]);
            agentHistory.setBalanceAfterTransaction(balances[1]);
        }
        agentHistoryFacade.create(agentHistory);

    }

    public void createBillfees(SelectEvent event) {
        BillSession bs = ((BillSession) event.getObject());
        String sql;
        HashMap hm = new HashMap();
        sql = "Select bf From BillFee bf where bf.retired=false"
                + " and bf.billItem=:bt ";
        hm.put("bt", bs.getBillItem());

        listBillFees = billFeeFacade.findByJpql(sql, hm);
        selectedBillSession = bs;

        for (BillFee bf : selectedBillSession.getBill().getBillFees()) {
            if (bf.getFee().getFeeType() == FeeType.Staff && getSessionController().getInstitutionPreference().getApplicationInstitution() == ApplicationInstitution.Ruhuna) {
                bf.setTmpChangedValue(bf.getFeeValue());
            }
        }
    }

    public List<ItemFee> findServiceSessionFees(ServiceSession ss) {
        String sql;
        Map m = new HashMap();
        sql = "Select f from ItemFee f "
                + " where f.retired=false "
                + " and (f.serviceSession=:ses "
                + " or f.item=:ses )"
                + " order by f.id";
        m.put("ses", ss);
        List<ItemFee> tfs = itemFeeFacade.findByJpql(sql, m);
        return tfs;
    }

    public List<ItemFee> findItemFees(Item i) {
        String sql;
        Map m = new HashMap();
        sql = "Select f from ItemFee f "
                + " where f.retired=false "
                + " and f.item=:i "
                + " order by f.id";
        m.put("i", i);
        return itemFeeFacade.findByJpql(sql, m);
    }

    private List<BillFee> createBillFeeForSessions(Bill bill, BillItem billItem, boolean thisIsAnAdditionalFee, PriceMatrix priceMatrix) {
        return createBillFeeForSessions(bill, billItem, thisIsAnAdditionalFee, priceMatrix, paymentMethod, foriegn, institution);
    }

    /**
     * Same as above, with the payment method and foreign status given by the caller.
     * A reschedule passes the values of the booking it moves, not the page values.
     */
    private List<BillFee> createBillFeeForSessions(Bill bill, BillItem billItem, boolean thisIsAnAdditionalFee, PriceMatrix priceMatrix, PaymentMethod feePaymentMethod, boolean foreignFees, Institution otherInstitution) {
        List<BillFee> billFeeList = new ArrayList<>();
        double tmpTotal = 0;
        double tmpDiscount = 0;
        double tmpGrossTotal = 0.0;

        List<ItemFee> sessionsFees = null;

        if (thisIsAnAdditionalFee) {
            sessionsFees = findItemFees(billItem.getItem());
        } else {
            if (billItem.getItem() instanceof ServiceSession) {
                sessionsFees = findServiceSessionFees((ServiceSession) billItem.getItem());
            }
        }

        if (sessionsFees == null) {
            return billFeeList;
        }
        for (ItemFee f : sessionsFees) {
            if (feePaymentMethod != PaymentMethod.Agent) {
                if (f.getFeeType() == FeeType.OtherInstitution) {
                    continue;
                }
            }
            if (feePaymentMethod != PaymentMethod.OnCall) {
                if (f.getFeeType() == FeeType.OwnInstitution && f.getName().equalsIgnoreCase("On-Call Fee")) {
                    continue;
                }
            }
            BillFee bf = new BillFee();
            bf.setBill(bill);
            bf.setBillItem(billItem);
            bf.setCreatedAt(new Date());
            bf.setCreater(getSessionController().getLoggedUser());
            if (f.getFeeType() == FeeType.OwnInstitution) {
                bf.setInstitution(f.getInstitution());
                bf.setDepartment(f.getDepartment());
            } else if (f.getFeeType() == FeeType.OtherInstitution) {
                bf.setInstitution(otherInstitution);
            } else if (f.getFeeType() == FeeType.Staff) {
                bf.setSpeciality(f.getSpeciality());
                bf.setStaff(f.getStaff());
            }

            bf.setFee(f);
            bf.setFeeAt(new Date());
            bf.setOrderNo(0);
            bf.setPatient(bill.getPatient());

            if (bf.getPatienEncounter() != null) {
                bf.setPatienEncounter(bill.getPatientEncounter());
            }

            bf.setPatient(bill.getPatient());

            if (f.getFeeType() == FeeType.Staff) {
                bf.setStaff(f.getStaff());
            }

            if (f.getFeeType() == FeeType.OwnInstitution) {
                bf.setInstitution(sessionController.getInstitution());
            }

            double d = 0;
            if (foreignFees) {
                bf.setFeeValue(f.getFfee());
                bf.setFeeGrossValue(f.getFfee());
            } else {
                bf.setFeeValue(f.getFee());
                bf.setFeeGrossValue(f.getFee());
            }

//            priceMatrix = priceMatrixController.fetchChannellingMemberShipDiscount(paymentMethod, paymentScheme, selectedSessionInstance.getOriginatingSession().getCategory());

            // check discountable for each fee
            if (priceMatrix != null) {
                if (f.isDiscountAllowed()) {
                    d = bf.getFeeValue() * (priceMatrix.getDiscountPercent() / 100);
                    bf.setFeeDiscount(d);
                } else {
                    bf.setFeeDiscount(0.0);
                }

                bf.setFeeValue(bf.getFeeGrossValue() - bf.getFeeDiscount());
                tmpDiscount += d;
            }

            tmpGrossTotal += bf.getFeeGrossValue();
            tmpTotal += bf.getFeeValue();
            billFeeFacade.create(bf);
            billFeeList.add(bf);
        }

        billItem.setGrossValue(tmpGrossTotal);
        billItem.setDiscount(tmpDiscount);
        billItem.setNetValue(tmpTotal);
        getBillItemFacade().edit(billItem);

        return billFeeList;

    }

    private List<BillFee> createBillFeeForSessions(Bill bill, BillItem billItem, List<ItemFee> itemFees, PriceMatrix priceMatrix) {
        List<BillFee> billFeeList = new ArrayList<>();
        double tmpTotal = 0;
        double tmpDiscount = 0;
        double tmpGrossTotal = 0.0;
        if (itemFees == null) {
            return billFeeList;
        }
        for (ItemFee f : itemFees) {

            if (paymentMethod != PaymentMethod.Agent) {
                if (f.getFeeType() == FeeType.OtherInstitution) {
                    continue;
                }
            }
            if (paymentMethod != PaymentMethod.OnCall) {
                if (f.getFeeType() == FeeType.OwnInstitution && f.getName().equalsIgnoreCase("On-Call Fee")) {
                    continue;
                }
            }

            if (f.getItem().equals(billItem.getItem())) {
                BillFee bf = new BillFee();
                bf.setBill(bill);
                bf.setBillItem(billItem);
                bf.setCreatedAt(new Date());
                bf.setCreater(getSessionController().getLoggedUser());
                if (f.getFeeType() == FeeType.OwnInstitution) {
                    bf.setInstitution(f.getInstitution());
                    bf.setDepartment(f.getDepartment());
                } else if (f.getFeeType() == FeeType.OtherInstitution) {
                    bf.setInstitution(institution);
                } else if (f.getFeeType() == FeeType.Staff) {
                    bf.setSpeciality(f.getSpeciality());
                    bf.setStaff(f.getStaff());
                }

                bf.setFee(f);
                bf.setFeeAt(new Date());
                bf.setOrderNo(0);
                bf.setPatient(bill.getPatient());

                if (bf.getPatienEncounter() != null) {
                    bf.setPatienEncounter(bill.getPatientEncounter());
                }

                bf.setPatient(bill.getPatient());

                if (f.getFeeType() == FeeType.Staff) {
                    bf.setStaff(f.getStaff());
                }

                if (f.getFeeType() == FeeType.OwnInstitution) {
                    bf.setInstitution(sessionController.getInstitution());
                }

                double d = 0;
                if (foriegn) {
                    bf.setFeeValue(f.getFfee());
                    bf.setFeeGrossValue(f.getFfee());
                } else {
                    bf.setFeeValue(f.getFee());
                    bf.setFeeGrossValue(f.getFee());
                }

//            priceMatrix = priceMatrixController.fetchChannellingMemberShipDiscount(paymentMethod, paymentScheme, selectedSessionInstance.getOriginatingSession().getCategory());
                if (priceMatrix != null) {
                    if (f.isDiscountAllowed()) {
                        d = bf.getFeeValue() * (priceMatrix.getDiscountPercent() / 100);
                        bf.setFeeDiscount(d);
                    } else {
                        bf.setFeeDiscount(0.0);
                    }

                    bf.setFeeValue(bf.getFeeGrossValue() - bf.getFeeDiscount());
                    tmpDiscount += d;
                }

                tmpGrossTotal += bf.getFeeGrossValue();
                tmpTotal += bf.getFeeValue();
                billFeeFacade.create(bf);
                billFeeList.add(bf);
            }

        }

        billItem.setGrossValue(tmpGrossTotal);
        billItem.setDiscount(tmpDiscount);
        billItem.setNetValue(tmpTotal);
        getBillItemFacade().edit(billItem);

        return billFeeList;

    }

    private List<BillFee> createBillFeeForSessionsForPatientPortal(Bill bill, BillItem billItem, boolean thisIsAnAdditionalFee) {
        List<BillFee> billFeeList = new ArrayList<>();
        double tmpTotal = 0;
        double tmpDiscount = 0;
        double tmpGrossTotal = 0.0;
        List<ItemFee> sessionsFees = null;
        if (thisIsAnAdditionalFee) {
            sessionsFees = findItemFees(billItem.getItem());
        } else {
            if (billItem.getItem() instanceof ServiceSession) {
                sessionsFees = findServiceSessionFees((ServiceSession) billItem.getItem());
            }
        }
        if (sessionsFees == null) {
            return billFeeList;
        }
        for (ItemFee f : sessionsFees) {
            BillFee bf = new BillFee();
            bf.setBill(bill);
            bf.setBillItem(billItem);
            bf.setCreatedAt(new Date());
            if (f.getFeeType() == FeeType.OwnInstitution) {
                bf.setInstitution(f.getInstitution());
                bf.setDepartment(f.getDepartment());
            } else if (f.getFeeType() == FeeType.OtherInstitution) {
                bf.setInstitution(f.getInstitution());
            } else if (f.getFeeType() == FeeType.Staff) {
                bf.setSpeciality(f.getSpeciality());
                bf.setStaff(f.getStaff());
            }

            bf.setFee(f);
            bf.setFeeAt(new Date());
            bf.setFeeDiscount(0.0);
            bf.setOrderNo(0);
            bf.setPatient(bill.getPatient());

            bf.setPatient(bill.getPatient());

            if (f.getFeeType() == FeeType.Staff) {
                bf.setStaff(f.getStaff());
            }

            PaymentSchemeDiscount paymentSchemeDiscount = priceMatrixController.fetchPaymentSchemeDiscount(paymentScheme, paymentMethod);

            double d = 0;
            if (foriegn) {
                bf.setFeeValue(f.getFfee());
                bf.setFeeGrossValue(f.getFfee());
            } else {
                bf.setFeeValue(f.getFee());
                bf.setFeeGrossValue(f.getFee());
            }

            if (f.getFeeType() == FeeType.OwnInstitution && paymentSchemeDiscount != null) {
                d = bf.getFeeValue() * (paymentSchemeDiscount.getDiscountPercent() / 100);
                bf.setFeeDiscount(d);
                bf.setFeeGrossValue(bf.getFeeGrossValue());
                bf.setFeeValue(bf.getFeeGrossValue() - bf.getFeeDiscount());
                tmpDiscount += d;
            } else if (bill.getPatient().getPerson().getMembershipScheme() != null && f.getFeeType() == FeeType.OwnInstitution) {
//                MembershipScheme membershipScheme = membershipSchemeController.fetchPatientMembershipScheme(bill.getPatient());

                MembershipScheme membershipScheme = bill.getPatient().getPerson().getMembershipScheme();

                PriceMatrix priceMatrix = priceMatrixController.getChannellingDisCount(paymentMethod, membershipScheme, f.getDepartment());
//                priceMatrix.getDiscountPercent();
//                //System.out.println("priceMatrix.getDiscountPercent() = " + priceMatrix.getDiscountPercent());

                if (priceMatrix != null) {

                    d = bf.getFeeValue() * (priceMatrix.getDiscountPercent() / 100);
                    bf.setFeeDiscount(d);
                    bf.setFeeGrossValue(bf.getFeeGrossValue());
                    bf.setFeeValue(bf.getFeeGrossValue() - bf.getFeeDiscount());
                    tmpDiscount += d;
                }
            }

            tmpGrossTotal += bf.getFeeGrossValue();
            tmpTotal += bf.getFeeValue();
            billFeeFacade.create(bf);
            billFeeList.add(bf);
        }

        billItem.setDiscount(tmpDiscount);
        billItem.setNetValue(tmpTotal);
        getBillItemFacade().edit(billItem);

        return billFeeList;

    }

    public void calculateBillTotalsFromBillFeesForChangingFeeBeforeBillSettlings(BillFee updatingFee) {
        if (updatingFee == null) {
            return;
        }

        //TODO: Until Discount is finalized
        //updatingFee.setFeeValue(updatingFee.getFeeGrossValue());
        updatingFee.setFeeValue(updatingFee.getFeeValue());
        updatingFee.setFeeGrossValue(updatingFee.getFeeValue());

        billFeeFacade.editAndCommit(updatingFee);

        selectedBillSession = billSessionFacade.find(selectedBillSession.getId());

        double calculatingGrossBillTotal = 0.0;
        double calculatingNetBillTotal = 0.0;
        for (BillItem bi : selectedBillSession.getBill().getBillItems()) {

            double calculatingGrossBillItemTotal = 0.0;
            double calculatingNetBillItemTotal = 0.0;
            double billItemHospitalFee = 0.0;
            double billItemStaffFee = 0.0;
            for (BillFee iteratingBillFee : billBeanController.getBillFee(bi)) {

                if (iteratingBillFee.getFee() == null) {
                    continue;
                }
                calculatingNetBillItemTotal += iteratingBillFee.getFeeValue();
                calculatingGrossBillItemTotal += iteratingBillFee.getFeeGrossValue();
                calculatingGrossBillTotal += iteratingBillFee.getFeeGrossValue();
                calculatingNetBillTotal += iteratingBillFee.getFeeValue();

                if (iteratingBillFee.getStaff() != null || iteratingBillFee.getSpeciality() != null) {
                    billItemStaffFee += iteratingBillFee.getFeeGrossValue();
                } else {
                    billItemHospitalFee += iteratingBillFee.getFeeGrossValue();
                }

            }
            bi.setGrossValue(calculatingGrossBillItemTotal);
            bi.setNetValue(calculatingNetBillItemTotal);
            bi.setHospitalFee(billItemHospitalFee);
            bi.setStaffFee(billItemStaffFee);
            billItemFacade.edit(bi);
        }
        selectedBillSession.getBill().setDiscount(calculatingGrossBillTotal - calculatingNetBillTotal);
        selectedBillSession.getBill().setNetTotal(calculatingNetBillTotal);
        selectedBillSession.getBill().setTotal(calculatingNetBillTotal);
        getBillFacade().edit(selectedBillSession.getBill());
        feeTotalForSelectedBill = calculatingNetBillTotal;
        billSessionFacade.edit(selectedBillSession);
        selectedBillSession = billSessionFacade.find(selectedBillSession.getId());

        calculateBillTotalsFromBillFees(selectedBillSession.getBill());
        calculateCashBalance();
    }

    public void calculateBillTotalsFromBillFeesForChangingFeeBeforeBillSettlings(boolean byBillItem) {
        double calculatingGrossBillTotal = 0.0;
        double calculatingNetBillTotal = 0.0;
        for (BillFee iteratingBillFee : selectedBillSession.getBill().getBillFees()) {
            if (iteratingBillFee.getFee() == null) {
                continue;
            }
            calculatingGrossBillTotal += iteratingBillFee.getFeeGrossValue();
            calculatingNetBillTotal += iteratingBillFee.getFeeValue();
        }
        selectedBillSession.getBill().setDiscount(calculatingGrossBillTotal - calculatingNetBillTotal);
        selectedBillSession.getBill().setNetTotal(calculatingNetBillTotal);
        selectedBillSession.getBill().setTotal(calculatingGrossBillTotal);
        getBillFacade().edit(selectedBillSession.getBill());

    }

    private void calculateBillTotalsFromBillFees(Bill billToCaclculate, List<BillFee> billfeesAvailable) {
//        System.out.println("calculateBillTotalsFromBillFees");
//        System.out.println("billToCaclculate = " + billToCaclculate);
//        System.out.println("billfeesAvailable = " + billfeesAvailable);
        double calculatingGrossBillTotal = 0.0;
        double calculatingNetBillTotal = 0.0;

        for (BillFee iteratingBillFee : billfeesAvailable) {
//            System.out.println("iteratingBillFee = " + iteratingBillFee);
            if (iteratingBillFee.getFee() == null) {
                continue;
            }

            calculatingGrossBillTotal += iteratingBillFee.getFeeGrossValue();
//            System.out.println("calculatingGrossBillTotal = " + calculatingGrossBillTotal);
            calculatingNetBillTotal += iteratingBillFee.getFeeValue();
//            System.out.println("calculatingNetBillTotal = " + calculatingNetBillTotal);

        }
        billToCaclculate.setDiscount(calculatingGrossBillTotal - calculatingNetBillTotal);
        billToCaclculate.setNetTotal(calculatingNetBillTotal);
        billToCaclculate.setTotal(calculatingGrossBillTotal);
        getBillFacade().edit(billToCaclculate);
    }

    private void calculateBillTotalsFromBillFees(Bill billToCaclculate) {
        double calculatingGrossBillTotal = 0.0;
        double calculatingNetBillTotal = 0.0;
        List<BillFee> billfeesAvailable = billToCaclculate.getBillFees();
        if (billfeesAvailable == null || billfeesAvailable.isEmpty()) {
            billfeesAvailable = billBeanController.getBillFee(billToCaclculate);
        }
        if (billfeesAvailable == null || billfeesAvailable.isEmpty()) {
            billToCaclculate.setDiscount(0.0);
            billToCaclculate.setNetTotal(0.0);
            billToCaclculate.setTotal(0.0);
            getBillFacade().edit(billToCaclculate);
            return;
        }

        for (BillFee iteratingBillFee : billfeesAvailable) {
            if (iteratingBillFee.getFee() == null) {
                continue;
            }
            calculatingGrossBillTotal += iteratingBillFee.getFeeGrossValue();
            calculatingNetBillTotal += iteratingBillFee.getFeeValue();
        }
        billToCaclculate.setDiscount(calculatingGrossBillTotal - calculatingNetBillTotal);
        billToCaclculate.setNetTotal(calculatingNetBillTotal);
        billToCaclculate.setTotal(calculatingGrossBillTotal);
        getBillFacade().edit(billToCaclculate);
        feeTotalForSelectedBill = calculatingGrossBillTotal;
        feeNetTotalForSelectedBill = calculatingNetBillTotal;

    }

    public void prepareBillSessionForReportLink() {
        selectedBillSession = null;
        if (encryptedBillSessionId == null) {
            return;
        }
        // Signed, self-expiring token only (the alphanumeric encoding of a
        // numeric id did not depend on the key).
        Long id = securityController.decodeLinkId(SecurityController.LINK_SESSION, encryptedBillSessionId, sessionController);
        if (id == null) {
            return;
        }

        selectedBillSession = billSessionFacade.find(id);

    }

    private Bill createBill() {
        Bill bill = new BilledBill();
        bill.setStaff(getSelectedSessionInstance().getOriginatingSession().getStaff());
        bill.setToStaff(toStaff);
        bill.setAppointmentAt(getSelectedSessionInstance().getSessionDate());
        bill.setTotal(getSelectedSessionInstance().getOriginatingSession().getTotal());
        bill.setNetTotal(getSelectedSessionInstance().getOriginatingSession().getTotal());
        bill.setPaymentMethod(paymentMethod);
        bill.setPatient(getPatient());
        switch (paymentMethod) {
            case OnCall:
                bill.setBillType(BillType.ChannelOnCall);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_WITHOUT_PAYMENT);
                break;

            case Cash:
                bill.setBillType(BillType.ChannelCash);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
                break;

            case Card:
                bill.setBillType(BillType.ChannelCash);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
                break;

            case Cheque:
                bill.setBillType(BillType.ChannelCash);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
                break;

            case Slip:
                bill.setBillType(BillType.ChannelCash);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
                break;
            case Agent:
                bill.setBillType(BillType.ChannelAgent);
                bill.setCreditCompany(institution);
                bill.setAgentRefNo(agentRefNo);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
                break;
            case Staff:
                bill.setBillType(BillType.ChannelStaff);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_WITHOUT_PAYMENT);
                break;
            case Credit:
                bill.setBillType(BillType.ChannelCredit);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_WITHOUT_PAYMENT);
                break;
            case OnlineSettlement:
                bill.setBillType(BillType.ChannelCash);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT_ONLINE);
                break;

            case MultiplePaymentMethods:
                bill.setBillType(BillType.ChannelCash);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
                break;
        }
//        String insId = generateBillNumberInsId(bill);
//
//        if (insId.equals("")) {
//            return null;
//        }
//        bill.setInsId(insId);
//        String insId = generateBillNumberInsId(bill);
//
//        if (insId.equals("")) {
//            return null;
//        }
//        bill.setInsId(insId);
//        String insId = generateBillNumberInsId(bill);
//
//        if (insId.equals("")) {
//            return null;
//        }
//        bill.setInsId(insId);
//        String insId = generateBillNumberInsId(bill);
//
//        if (insId.equals("")) {
//            return null;
//        }
//        bill.setInsId(insId);
//        String insId = generateBillNumberInsId(bill);
//
//        if (insId.equals("")) {
//            return null;
//        }
//        bill.setInsId(insId);
//        String insId = generateBillNumberInsId(bill);
//
//        if (insId.equals("")) {
//            return null;
//        }
//        bill.setInsId(insId);
//        String insId = generateBillNumberInsId(bill);
//
//        if (insId.equals("")) {
//            return null;
//        }
//        bill.setInsId(insId);
//        String insId = generateBillNumberInsId(bill);
//
//        if (insId.equals("")) {
//            return null;
//        }
//        bill.setInsId(insId);
        String deptId = generateBillNumberDeptId(bill);

        if (deptId.equals("")) {
            return null;
        }
        bill.setDeptId(deptId);
        bill.setInsId(deptId);

        if (bill.getBillType().getParent() == BillType.ChannelCashFlow) {
//            bill.setBookingId(billNumberBean.bookingIdGenerator(sessionController.getInstitution(), new BilledBill()));
            bill.setPaidAmount(getSelectedSessionInstance().getOriginatingSession().getTotal());
            bill.setPaidAt(new Date());
        }

        bill.setBillDate(new Date());
        bill.setBillTime(new Date());
        bill.setCreatedAt(new Date());
        bill.setCreater(getSessionController().getLoggedUser());
        bill.setDepartment(getSessionController().getDepartment());
        bill.setInstitution(sessionController.getInstitution());

        bill.setToDepartment(getSelectedSessionInstance().getDepartment());
        bill.setToInstitution(getSelectedSessionInstance().getInstitution());

        getBillFacade().create(bill);

        if (bill.getBillType() == BillType.ChannelCash || bill.getBillType() == BillType.ChannelAgent || bill.getBillType() == BillType.ChannelStaff) {
            bill.setPaidBill(bill);
            getBillFacade().edit(bill);
        }
        return bill;
    }

    private String generateBillNumberDeptId(Bill bill) {
        String suffix = getSessionController().getDepartment().getDepartmentCode();
        BillClassType billClassType = null;
        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelOnCall, BillType.ChannelStaff, BillType.ChannelCredit};
        List<BillType> bts = Arrays.asList(billTypes);
        BillType billType = null;
        String deptId = null;
        if (bill instanceof BilledBill) {

            billClassType = BillClassType.BilledBill;
            if (bill.getBillType() == BillType.ChannelOnCall || bill.getBillType() == BillType.ChannelStaff) {
                billType = bill.getBillType();
                if (billType == BillType.ChannelOnCall) {
                    suffix += "BKONCALL";
                } else {
                    suffix += "BKSTAFF";
                }
                deptId = billNumberBean.departmentBillNumberGenerator(getSessionController().getInstitution(), getSessionController().getDepartment(), billType, billClassType, suffix);
            } else {
                suffix += "CHANN";
                deptId = billNumberBean.departmentBillNumberGenerator(getSessionController().getInstitution(), getSessionController().getDepartment(), bts, billClassType, suffix);
            }
        }

        if (bill instanceof CancelledBill) {
            suffix += "CHANNCAN";
            billClassType = BillClassType.CancelledBill;
            deptId = billNumberBean.departmentBillNumberGenerator(getSessionController().getInstitution(), getSessionController().getDepartment(), bts, billClassType, suffix);
        }

        if (bill instanceof RefundBill) {
            suffix += "CHANNREF";
            billClassType = BillClassType.RefundBill;
            deptId = billNumberBean.departmentBillNumberGenerator(getSessionController().getInstitution(), getSessionController().getDepartment(), bts, billClassType, suffix);
        }

        return deptId;
    }

    private String generateBillNumberDeptIdForOnlinePayment(Bill bill) {
        String suffix = bill.getDepartment().getDepartmentCode();
        BillClassType billClassType = null;
        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelOnCall, BillType.ChannelStaff, BillType.ChannelCredit};
        List<BillType> bts = Arrays.asList(billTypes);
        BillType billType = null;
        String deptId = null;
        if (bill instanceof BilledBill) {

            billClassType = BillClassType.BilledBill;
            if (bill.getBillType() == BillType.ChannelOnCall || bill.getBillType() == BillType.ChannelStaff) {
                billType = bill.getBillType();
                if (billType == BillType.ChannelOnCall) {
                    suffix += "BKONCALL";
                } else {
                    suffix += "BKSTAFF";
                }
                deptId = billNumberBean.departmentBillNumberGenerator(bill.getInstitution(), bill.getDepartment(), billType, billClassType, suffix);
            } else {
                suffix += "CHANN";
                deptId = billNumberBean.departmentBillNumberGenerator(bill.getInstitution(), bill.getDepartment(), bts, billClassType, suffix);
            }
        }

        if (bill instanceof CancelledBill) {
            suffix += "CHANNCAN";
            billClassType = BillClassType.CancelledBill;
            deptId = billNumberBean.departmentBillNumberGenerator(bill.getInstitution(), bill.getDepartment(), bts, billClassType, suffix);
        }

        if (bill instanceof RefundBill) {
            suffix += "CHANNREF";
            billClassType = BillClassType.RefundBill;
            deptId = billNumberBean.departmentBillNumberGenerator(bill.getInstitution(), bill.getDepartment(), bts, billClassType, suffix);
        }

        return deptId;
    }

    private BillItem createSessionItem(Bill bill) {
        BillItem bi = new BillItem();
        bi.setAdjustedValue(0.0);
        bi.setAgentRefNo(agentRefNo);
        bi.setBill(bill);
        bi.setBillTime(new Date());
        bi.setCreatedAt(new Date());
        bi.setCreater(getSessionController().getLoggedUser());
        bi.setGrossValue(getSelectedSessionInstance().getOriginatingSession().getTotal());
        bi.setItem(getSelectedSessionInstance().getOriginatingSession());
//        bi.setItem(getSelectedSessionInstance().getOriginatingSession());
        bi.setNetRate(getSelectedSessionInstance().getOriginatingSession().getTotal());
        bi.setNetValue(getSelectedSessionInstance().getOriginatingSession().getTotal());
        bi.setQty(1.0);
        bi.setRate(getSelectedSessionInstance().getOriginatingSession().getTotal());
        bi.setSessionDate(getSelectedSessionInstance().getSessionAt());

        billItemFacade.create(bi);
        return bi;
    }

    private BillItem createAdditionalItem(Bill bill, Item i) {
        BillItem bi = new BillItem();
        bi.setAdjustedValue(0.0);
        bi.setAgentRefNo(agentRefNo);
        bi.setBill(bill);
        bi.setBillTime(new Date());
        bi.setCreatedAt(new Date());
        bi.setCreater(getSessionController().getLoggedUser());
        if (i != null) {
            bi.setGrossValue(i.getDblValue());
            bi.setItem(i);
            bi.setNetRate(i.getDblValue());
            bi.setNetValue(i.getDblValue());
            bi.setQty(1.0);
            bi.setRate(i.getDblValue());
        }
        bi.setSessionDate(getSelectedSessionInstance().getSessionAt());
        billItemFacade.create(bi);
        return bi;
    }

    private BillSession createBillSession(Bill bill, BillItem billItem, boolean forReservedNumbers) {
        BillSession bs = new BillSession();
        bs.setAbsent(false);
        bs.setBill(bill);
        bs.setReservedBooking(forReservedNumbers);
        bs.setBillItem(billItem);
        bs.setCreatedAt(new Date());
        bs.setCreater(getSessionController().getLoggedUser());
        bs.setDepartment(getSelectedSessionInstance().getOriginatingSession().getDepartment());
        bs.setInstitution(getSelectedSessionInstance().getOriginatingSession().getInstitution());
        bs.setItem(getSelectedSessionInstance().getOriginatingSession());
//        bs.setPresent(true);
//        bs.setPresent(true);
//        bs.setItem(getSelectedSessionInstance().getOriginatingSession());

        bs.setServiceSession(getSelectedSessionInstance().getOriginatingSession());
        bs.setSessionInstance(getSelectedSessionInstance());
//        bs.setServiceSession(getSelectedSessionInstance().getOriginatingSession());
        bs.setSessionDate(getSelectedSessionInstance().getSessionDate());
        bs.setSessionTime(getSelectedSessionInstance().getSessionTime());
        bs.setStaff(getSelectedSessionInstance().getStaff());

        List<Integer> reservedNumbers = CommonFunctions.convertStringToIntegerList(getSelectedSessionInstance().getOriginatingSession().getReserveNumbers());
        try (SessionBookingLock.Hold hold = SessionBookingLock.acquire(getSelectedSessionInstance())) {
            Integer count;

            if (forReservedNumbers) {
                // Pass the selectedReservedBookingNumber to the service method
                count = serviceSessionBean.getNextAvailableReservedNumber(getSelectedSessionInstance(), reservedNumbers, selectedReserverdBookingNumber);
                if (count == null) {
                    count = serviceSessionBean.getNextNonReservedSerialNumber(getSelectedSessionInstance(), reservedNumbers);
                    JsfUtil.addErrorMessage("No reserved numbers available. Normal number is given");
                }
            } else if (assignedReleasedAppoinmentNumber != null && assignedReleasedAppoinmentNumber != 0L) {
                count = assignedReleasedAppoinmentNumber.intValue();
            } else {
                count = serviceSessionBean.getNextNonReservedSerialNumber(getSelectedSessionInstance(), reservedNumbers);
            }

            if (count != null) {
                bs.setSerialNo(count);
            } else {
                bs.setSerialNo(1);
            }

            getBillSessionFacade().create(bs);
        }

        return bs;
    }

    public int getNextAvailableNumberWithTemporaryBookings(SessionInstance ss) {
        List<Integer> reservedNumbers = CommonFunctions.convertStringToIntegerList(ss.getOriginatingSession().getReserveNumbers());
        return serviceSessionBean.getNextNonReservedSerialNumber(ss, reservedNumbers);
    }

    public String generateBillNumberInsId(Bill bill) {
        String suffix = getSessionController().getInstitution().getInstitutionCode();
        BillClassType billClassType = null;
        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelOnCall, BillType.ChannelStaff, BillType.ChannelCredit, BillType.ChannelOnlineBookingAgentPaidToHospital, BillType.ChannelOnlineBookingAgentPaidToHospitalBillCancellation};
        List<BillType> bts = Arrays.asList(billTypes);
        BillType billType = null;
        String insId = null;
        if (bill instanceof BilledBill) {

            billClassType = BillClassType.BilledBill;
            if (bill.getBillType() == BillType.ChannelOnCall || bill.getBillType() == BillType.ChannelStaff) {
                billType = bill.getBillType();
                if (billType == BillType.ChannelOnCall) {
                    suffix += "BKONCALL";
                } else {
                    suffix += "BKSTAFF";
                }
                insId = billNumberBean.institutionBillNumberGenerator(sessionController.getInstitution(), billType, billClassType, suffix);
            } else {
                suffix += "CHANN";
                insId = billNumberBean.institutionBillNumberGenerator(sessionController.getInstitution(), bts, billClassType, suffix);
            }
        }

        if (bill instanceof CancelledBill) {
            suffix += "CHANNCAN";
            billClassType = BillClassType.CancelledBill;
            insId = billNumberBean.institutionBillNumberGenerator(sessionController.getInstitution(), bts, billClassType, suffix);
        }

        if (bill instanceof RefundBill) {
            suffix += "CHANNREF";
            billClassType = BillClassType.RefundBill;
            insId = billNumberBean.institutionBillNumberGenerator(sessionController.getInstitution(), bts, billClassType, suffix);
        }

        return insId;
    }

    public void onEditItem(RowEditEvent event) {
        ServiceSession tmp = (ServiceSession) event.getObject();
        ServiceSession ss = getServiceSessionFacade().find(tmp.getId());
        if (ss.getMaxNo() != tmp.getMaxNo()) {
            tmp.setEditedAt(new Date());
            tmp.setEditer(getSessionController().getLoggedUser());
        }
        getServiceSessionFacade().edit(tmp);
    }

    public void listnerStaffListForRowSelect() {
        getSelectedConsultants();
        setStaff(null);
        sessionInstances = new ArrayList<>();
        selectedBillSession = null;
    }

    public void markAsForeigner() {
        setForiegn(true);
        calculateSelectedBillSessionTotal();
        calculateCashBalance();
    }

    public void markAsLocal() {
        setForiegn(false);
        calculateSelectedBillSessionTotal();
        calculateCashBalance();
    }

    public void markAsForeignerWithBillUpdate() {
        if (selectedBillSession.getBill().getBillFeesWIthoutZeroValue().size() > 0 && selectedSessionInstance.getOriginatingSession().getCategory().getName().equalsIgnoreCase("Scanning")) {
            JsfUtil.addErrorMessage("First Remove the added item.");
            return;
        }
        setForiegn(true);
        calculateSelectedBillSessionTotalWithBillUpdate();
    }

    public void markAsLocalWithBillUpdate() {
        if (selectedBillSession.getBill().getBillFeesWIthoutZeroValue().size() > 0 && selectedSessionInstance.getOriginatingSession().getCategory().getName().equalsIgnoreCase("Scanning")) {
            JsfUtil.addErrorMessage("First Remove the added item.");
            return;
        }
        setForiegn(false);
        calculateSelectedBillSessionTotalWithBillUpdate();
    }

    @Deprecated
    public void listnerStaffRowSelect() {
        getSelectedConsultants();
        setSelectedServiceSession(null);
        serviceSessionLeaveController.setSelectedServiceSession(null);
        serviceSessionLeaveController.setCurrentStaff(staff);
    }

    @Deprecated
    public void listnerSessionRowSelect() {
        if (sessionInstances == null) {
            selectedServiceSession = null;
            return;
        }
        for (SessionInstance ss : sessionInstances) {
            if (ss.getSessionText().toLowerCase().contains(selectTextSession.toLowerCase())) {
                selectedSessionInstance = ss;
            }
        }
    }

    public void listnerStaffListForSpecilitySelectedText() {
        if (doctorSpecialityController.getSelectedItems().size() > 0) {
            setSpeciality(doctorSpecialityController.getSelectedItems().get(0));
            listnerStaffListForRowSelect();
        }
    }

    public void listnerForPaymentMethodChangeOnCreditSettle() {
        if (settlePaymentMethod == PaymentMethod.Card) {
            getPaymentMethodData().getCreditCard().setTotalValue(getBillSession().getBill().getNetTotal());
        }
    }

    public void setBillSessions(List<BillSession> billSessions) {
        this.billSessions = billSessions;
    }

    @Deprecated
    public ServiceSession getSelectedServiceSession() {
        return selectedServiceSession;
    }

    @Deprecated
    public void setSelectedServiceSession(ServiceSession selectedServiceSession) {
        this.selectedServiceSession = selectedServiceSession;

    }

    public void makeBillSessionNull() {
        billSessions = null;
    }

    public BillSessionFacade getBillSessionFacade() {
        return billSessionFacade;
    }

    public void setBillSessionFacade(BillSessionFacade billSessionFacade) {
        this.billSessionFacade = billSessionFacade;
    }

    public InstitutionFacade getInstitutionFacade() {
        return institutionFacade;
    }

    public void setInstitutionFacade(InstitutionFacade institutionFacade) {
        this.institutionFacade = institutionFacade;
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

    public PersonFacade getPersonFacade() {
        return personFacade;
    }

    public void setPersonFacade(PersonFacade personFacade) {
        this.personFacade = personFacade;
    }

    public PatientFacade getPatientFacade() {
        return patientFacade;
    }

    public void setPatientFacade(PatientFacade patientFacade) {
        this.patientFacade = patientFacade;
    }

    public void createNewChannelBooking() {
        patient = new Patient();
        selectedBillSession = new BillSession();
        Bill b = new BilledBill();
        b.setPatient(patient);
        selectedBillSession.setBill(b);
    }

    public BillSession getSelectedBillSession() {
        if (selectedBillSession == null) {
            createNewChannelBooking();
        }
        return selectedBillSession;
    }

    private static Long idOf(BillSession billSession) {
        return billSession == null ? null : billSession.getId();
    }

    public void setSelectedBillSession(BillSession selectedBillSession) {
        if (!Objects.equals(idOf(this.selectedBillSession), idOf(selectedBillSession))) {
            // A tendered amount typed for another booking must not be validated against this one.
            setStrTenderedValue(null);
        }
        this.selectedBillSession = selectedBillSession;
        if (selectedBillSession != null) {
            Bill bill = selectedBillSession.getBill();
            if (bill != null) {
                if (bill.getBillItems() != null) {
                    bill.getBillItems().size();
                }
                if (bill.getBillFees() != null) {
                    bill.getBillFees().size();
                }
            }
        }
        getChannelCancelController().resetVariablesFromBooking();
        getChannelCancelController().setBillSession(selectedBillSession);
    }

    @Override
    public void toggalePatientEditable() {
        patientDetailsEditable = !patientDetailsEditable;
    }

    @Override
    public boolean isPatientDetailsEditable() {
        return patientDetailsEditable;
    }

    @Override
    public void setPatientDetailsEditable(boolean patientDetailsEditable) {
        this.patientDetailsEditable = patientDetailsEditable;
    }

    @Override
    public Patient getPatient() {
        if (patient == null) {
            patient = new Patient();
            Person p = new Person();
            patientDetailsEditable = true;
            patient.setPerson(p);
        }
        return patient;
    }

    @Override
    public void setPatient(Patient patient) {
        this.patient = patient;
    }

    public BillFeeFacade getBillFeeFacade() {
        return billFeeFacade;
    }

    public void setBillFeeFacade(BillFeeFacade billFeeFacade) {
        this.billFeeFacade = billFeeFacade;
    }

    public ChannelBillController getChannelCancelController() {
        return channelCancelController;
    }

    public void setChannelCancelController(ChannelBillController channelCancelController) {
        this.channelCancelController = channelCancelController;
    }

    public ChannelReportController getChannelReportController() {
        return channelReportController;
    }

    public void setChannelReportController(ChannelReportController channelReportController) {
        this.channelReportController = channelReportController;
    }

    public Boolean preSet() {
        if (getSelectedSessionInstance() == null) {
            JsfUtil.addErrorMessage("Please select Service Session");
            return false;
        }
        getChannelReportController().setSessionInstance(selectedSessionInstance);
        return true;
    }

    public ChannelSearchController getChannelSearchController() {
        return channelSearchController;
    }

    public void setChannelSearchController(ChannelSearchController channelSearchController) {
        this.channelSearchController = channelSearchController;
    }

    public ChannelBean getChannelBean() {
        return channelBean;
    }

    public void setChannelBean(ChannelBean channelBean) {
        this.channelBean = channelBean;
    }

    public ItemFeeFacade getItemFeeFacade() {
        return ItemFeeFacade;
    }

    public void setItemFeeFacade(ItemFeeFacade ItemFeeFacade) {
        this.ItemFeeFacade = ItemFeeFacade;
    }

    public Date getChannelDay() {
        return channelDay;
    }

    public void setChannelDay(Date channelDay) {
        this.channelDay = channelDay;
    }

    public int getSerealNo() {
        return serealNo;
    }

    public void setSerealNo(int serealNo) {
        this.serealNo = serealNo;
    }

    public ScheduleModel getEventModel() {
        if (eventModel == null) {
            eventModel = new DefaultScheduleModel();
        }
        return eventModel;
    }

    public void setEventModel(ScheduleModel eventModel) {
        this.eventModel = eventModel;
    }

    public ChannelScheduleEvent getEvent() {
        if (event == null) {
            event = new ChannelScheduleEvent();
        }
        return event;
    }

    public void setEvent(ChannelScheduleEvent event) {
        this.event = event;
    }

    public Date getSessionStartingDate() {
        if (sessionStartingDate == null) {
            sessionStartingDate = new Date();
        }
        return sessionStartingDate;
    }

    public void setSessionStartingDate(Date sessionStartingDate) {
        this.sessionStartingDate = sessionStartingDate;
    }

    public String getSelectTextSpeciality() {
        return selectTextSpeciality;
    }

    public void setSelectTextSpeciality(String selectTextSpeciality) {
        this.selectTextSpeciality = selectTextSpeciality;
    }

    public String getSelectTextConsultant() {
        return selectTextConsultant;
    }

    public void setSelectTextConsultant(String selectTextConsultant) {
        this.selectTextConsultant = selectTextConsultant;
    }

    public String getSelectTextSession() {
        return selectTextSession;
    }

    public void setSelectTextSession(String selectTextSession) {
        this.selectTextSession = selectTextSession;
    }

    public ArrivalRecord getArrivalRecord() {
        return arrivalRecord;
    }

    public void setArrivalRecord(ArrivalRecord arrivalRecord) {
        this.arrivalRecord = arrivalRecord;
    }

    public FingerPrintRecordFacade getFpFacade() {
        return fpFacade;
    }

    public ServiceSessionLeaveController getServiceSessionLeaveController() {
        return serviceSessionLeaveController;
    }

    public ChannelBillController getChannelBillController() {
        return channelBillController;
    }

    public DoctorSpecialityController getDoctorSpecialityController() {
        return doctorSpecialityController;
    }

    public ChannelStaffPaymentBillController getChannelStaffPaymentBillController() {
        return channelStaffPaymentBillController;
    }

    @Deprecated
    public BillSession getManagingBillSession() {
        return managingBillSession;
    }

    @Deprecated
    public void setManagingBillSession(BillSession managingBillSession) {
        if (managingBillSession != null) {
            Bill bill = managingBillSession.getBill();
            if (bill != null) {
                if (bill.getBillItems() != null) {
                    bill.getBillItems().size();
                }
                if (bill.getBillFees() != null) {
                    bill.getBillFees().size();
                }
            }
        }
        this.managingBillSession = managingBillSession;
    }

    public SessionInstance getSelectedSessionInstance() {
        return selectedSessionInstance;
    }

    public void setSelectedSessionInstance(SessionInstance selectedSessionInstance) {
        this.selectedSessionInstance = selectedSessionInstance;
    }

    public List<SessionInstance> getSessionInstances() {
        return sessionInstances;
    }

    public void setSessionInstances(List<SessionInstance> sessionInstances) {
        this.sessionInstances = sessionInstances;
    }

    public String getErrorText() {
        return errorText;
    }

    public void setErrorText(String errorText) {
        this.errorText = errorText;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public String getAgentRefNo() {
        return agentRefNo;
    }

    public void setAgentRefNo(String agentRefNo) {
        this.agentRefNo = agentRefNo;
    }

    public Staff getToStaff() {
        return toStaff;
    }

    public void setToStaff(Staff toStaff) {
        this.toStaff = toStaff;
    }

    public boolean isForiegn() {
        return foriegn;
    }

    public void setForiegn(boolean foriegn) {
        this.foriegn = foriegn;
    }

    public PaymentScheme getPaymentScheme() {
        return paymentScheme;
    }

    public void setPaymentScheme(PaymentScheme paymentScheme) {
        this.paymentScheme = paymentScheme;
    }

    public List<BillFee> getListBillFees() {
        return listBillFees;
    }

    public void setListBillFees(List<BillFee> listBillFees) {
        this.listBillFees = listBillFees;
    }

    public BillSession getBillSession() {
        return selectedBillSession;
    }

    public void setBillSession(BillSession selectedBillSession) {
        this.selectedBillSession = selectedBillSession;
    }

    public boolean isSettleSucessFully() {
        return settleSucessFully;
    }

    public void setSettleSucessFully(boolean settleSucessFully) {
        this.settleSucessFully = settleSucessFully;
    }

    public Bill getPrintingBill() {
        return printingBill;
    }

    public void setPrintingBill(Bill printingBill) {
        this.printingBill = printingBill;
    }

    /**
     * Paper type chosen on the print preview of Channel Booking by Date. Page
     * only; it is not saved. Null means the configured bill components show.
     */
    private com.divudi.core.data.PaperType previewPaperType;

    public com.divudi.core.data.PaperType getPreviewPaperType() {
        return previewPaperType;
    }

    public void setPreviewPaperType(com.divudi.core.data.PaperType previewPaperType) {
        this.previewPaperType = previewPaperType;
    }

    public void settleCreditWithCash() {
        settlePaymentMethod = PaymentMethod.Cash;
        settleCredit();
    }

    public void settleCreditWithCard() {
        settlePaymentMethod = PaymentMethod.Card;
        settleCredit();
    }

    public void settleCreditWithOnlinePayment() {
        settlePaymentMethod = PaymentMethod.OnlineSettlement;
        settleCredit();
    }

    public void settleCreditWithCredit() {
        settlePaymentMethod = PaymentMethod.Credit;
        settleCredit();
    }

    private boolean errorCheckForSettle() {

        if (settlePaymentMethod == null) {
            JsfUtil.addErrorMessage("Please select a payment method for settling.");
            return true;
        }

        // Fresh DB read; runs inside settleCredit()'s per-bill lock, so a concurrent
        // settle of the same booking has either fully saved its paid bill or not started.
        Bill currentBookingBill = getBillFacade().findWithoutCache(getBillSession().getBill().getId());
        String freshError = freshBookingSettleError(currentBookingBill, getBillSession().getBill());
        if (freshError != null) {
            JsfUtil.addErrorMessage(freshError);
            return true;
        }

        if (settlePaymentMethod == paymentMethod.OnCall) {
            JsfUtil.addErrorMessage("Settlement using 'On Call' is not allowed. Please select a different payment method.");
            return true;
        }

        if (selectedBillSession.isRecheduledSession()) {
            JsfUtil.addErrorMessage("This session has already been rescheduled. Please pay to the active session.");
            return true;
        }

        if (getBillSession().getBill().getPaymentMethod() == PaymentMethod.Credit) {
            if (getBillSession().getBill().getFromInstitution() != null
                    && getBillSession().getBill().getFromInstitution().getBallance()
                    - getBillSession().getBill().getTotal() < -getBillSession().getBill().getFromInstitution().getAllowedCreditLimit()) {
                JsfUtil.addErrorMessage("Agency Balance is Not Enough");
                return true;
            }
        }

        if (settlePaymentMethod == PaymentMethod.Agent && institution == null) {
            JsfUtil.addErrorMessage("Please select Agency");
            return true;
        }

        return false;
    }

    public void settleCredit() {
        if (getBillSession() == null || getBillSession().getBill() == null || getBillSession().getBill().getId() == null) {
            JsfUtil.addErrorMessage("No booking selected to settle.");
            return;
        }
        // Hold the lock across the already-paid check AND every settlement write,
        // otherwise two submits can both pass the check before either saves (#23776).
        Long bookingBillId = getBillSession().getBill().getId();
        synchronized (SETTLE_LOCKS[(int) Math.floorMod(bookingBillId, (long) SETTLE_LOCKS.length)]) {
            settleCreditUnderLock();
        }
    }

    private void settleCreditUnderLock() {
        if (errorCheckForSettle()) {
            return;
        }

        if (configOptionApplicationController.getBooleanValueByKey("Channel Credit Booking Settle Requires Additional Information")) {

            if (settlePaymentMethod == PaymentMethod.Card) {
                if (paymentMethodData.getCreditCard().getInstitution() == null) {
                    JsfUtil.addErrorMessage("Please Enter Bank Details");
                    return;
                }
                if (paymentMethodData.getCreditCard().getNo() == null || paymentMethodData.getCreditCard().getNo().isEmpty()) {
                    JsfUtil.addErrorMessage("Please Enter Reference No.");
                    return;
                }
            }
            if (settlePaymentMethod == PaymentMethod.Credit) {
                if (toStaff == null && creditCompany == null) {
                    JsfUtil.addErrorMessage("Please Select the Staff or Credit Company");
                    return;
                }
            }

            if (errorChecksettle()) {
                return;
            }

        }

        if (errorCheckForSettleTenderedAmount()) {
            return;
        }

        if (hasUnsavedPatient(getBillSession().getBill())) {
            JsfUtil.addErrorMessage("The patient of this booking is not saved. Please open the booking again and retry.");
            return;
        }

        Bill b = savePaidBill();
        BillItem billItemForPaidSession = savePaidBillItem(b);
        
        // savePaidBillFee(b, bi);
        PriceMatrix priceMatrix = priceMatrixController.fetchChannellingMemberShipDiscount(settlePaymentMethod, paymentScheme, selectedSessionInstance.getOriginatingSession().getCategory());

        if (selectedBillSession.getBill().getBillItems() != null && !selectedBillSession.getBill().getBillItems().isEmpty()) {
            for (BillItem abi : selectedBillSession.getBill().getBillItems()) {
                createBillFeesForPaidBill(b, abi, priceMatrix, billItemForPaidSession);
            }
        }

        BillItem bi = selectedBillSession.getBillItem();
        Bill creditBill = getBillSession().getBill();
        bi.setHospitalFee(billBeanController.calFeeValue(FeeType.OwnInstitution, bi));
        bi.setStaffFee(billBeanController.calFeeValue(FeeType.Staff, bi));
        getBillItemFacade().edit(bi);
        billItemForPaidSession.setHospitalFee(bi.getHospitalFee());
        billItemForPaidSession.setStaffFee(bi.getStaffFee());
        getBillItemFacade().edit(billItemForPaidSession);

        creditBill.setHospitalFee(billBeanController.calFeeValue(FeeType.OwnInstitution, creditBill));
        creditBill.setStaffFee(billBeanController.calFeeValue(FeeType.Staff, creditBill));
        getBillFacade().edit(creditBill);
        b.setHospitalFee(creditBill.getHospitalFee());
        b.setStaffFee(creditBill.getStaffFee());

        BillSession bs = savePaidBillSession(b, billItemForPaidSession);

        getBillSession().setPaidBillSession(bs);
        getBillSessionFacade().edit(bs);
        getBillSessionFacade().edit(getBillSession());

        getBillSession().getBill().setPaidAmount(b.getPaidAmount());
        getBillSession().getBill().setBalance(0.0);
        getBillSession().getBill().setPaidBill(b);

        getBillFacade().edit(getBillSession().getBill());

        if (selectedBillSession != null && selectedBillSession.getBillItem() != null && selectedBillSession.getBillItem().getBill() != null) {
            selectedBillSession.getBillItem().getBill().setPaidAmount(b.getPaidAmount());
            selectedBillSession.getBillItem().getBill().setBalance(0.0);
            selectedBillSession.getBillItem().getBill().setPaidBill(b);
        }

        b.setSingleBillItem(billItemForPaidSession);
        b.setSingleBillSession(bs);
        getBillFacade().editAndCommit(b);

        List<Payment> p = createPayment(b, settlePaymentMethod);
        drawerController.updateDrawerForIns(p);

        if (toStaff != null && settlePaymentMethod == PaymentMethod.Staff_Welfare) {
            staffBean.updateStaffWelfare(toStaff, getBillSession().getBill().getTotal());
            JsfUtil.addSuccessMessage("User Credit Updated");
        } else if (toStaff != null && settlePaymentMethod == PaymentMethod.Staff) {
            staffBean.updateStaffCredit(toStaff, getBillSession().getBill().getTotal());
            JsfUtil.addSuccessMessage("Staff Welfare Balance Updated");
        }

        if (settlePaymentMethod == PaymentMethod.PatientDeposit) {
            if (getBillSession().getBill().getPatient().getRunningBalance() != null) {
                getBillSession().getBill().getPatient().setRunningBalance(getBillSession().getBill().getPatient().getRunningBalance() - getBillSession().getBill().getTotal());
            } else {
                getBillSession().getBill().getPatient().setRunningBalance(0.0 - getBillSession().getBill().getTotal());
            }
            getPatientFacade().edit(getBillSession().getBill().getPatient());
        }
        markSettlingBillAsPrinted();
        printPreview = true;
        printPreviewForSettle = true;
        printPreviewForReprintingAsDuplicate = false;
        printPreviewForReprintingAsOriginal = false;
        creditCompany = null;
        toStaff = null;
        setStrTenderedValue(null);
        JsfUtil.addSuccessMessage("On Call Channel Booking Settled");
    }

    private BillSession savePaidBillSession(Bill bill, BillItem billItem) {
        BillSession bs = new BillSession();
        bs.copy(getBillSession());
        bs.setBill(bill);
        bs.setBillItem(billItem);
        bs.setCreatedAt(new Date());
        bs.setCreater(getSessionController().getLoggedUser());

        getBillSessionFacade().create(bs);
        return bs;

    }

    private boolean errorCheckForSettleTenderedAmount() {
        if (settlePaymentMethod != PaymentMethod.Cash) {
            return false;
        }
        boolean tenderedRequired = configOptionApplicationController.getBooleanValueByKey("Allow Tenderd amount for channel booking");
        if (!tenderedRequired && !configOptionApplicationController.getBooleanValueByKey("Reject cash settlement of an on-call channel booking when the entered tendered amount is less than the net total", true)) {
            return false;
        }
        // Compare against the amount savePaidBill() records as paid.
        String tenderedError = ChannelTenderedAmountRules.tenderedAmountError(strTenderedValue, getBillSession().getBill().getNetTotal(), tenderedRequired);
        if (tenderedError != null) {
            JsfUtil.addErrorMessage(tenderedError);
            return true;
        }
        return false;
    }

    /** Only a new patient is saved here; a saved patient is attached as it is, never rewritten from page data. */
    static boolean needsPatientSave(Patient p) {
        return p != null && p.getId() == null;
    }

    /** The per-booking lock that Settle holds; Change Patient holds it too. */
    static Object settleLock(Long bookingBillId) {
        return SETTLE_LOCKS[(int) Math.floorMod(bookingBillId, (long) SETTLE_LOCKS.length)];
    }

    /**
     * Change Patient: a new patient gets the same checks as Save Patient Details.
     * A saved patient is not checked here. Returns the error, or null.
     */
    static String newPatientErrorForChange(Patient p) {
        if (!needsPatientSave(p)) {
            return null;
        }
        if (p.getPerson() != null) {
            p.getPerson().fillDobFromAgeComponentsIfMissing();
        }
        return ChannelPatientValidationRules.validatePatientForSave(p);
    }

    static boolean hasUnsavedPatient(Bill bill) {
        return bill != null && bill.getPatient() != null && bill.getPatient().getId() == null;
    }

    /**
     * Settle checks on the booking as read again from the database, inside the settle lock.
     * Returns the error message, or null when Settle may go on.
     */
    static String freshBookingSettleError(Bill freshBookingBill, Bill pageBookingBill) {
        if (freshBookingBill == null) {
            return null;
        }
        if (freshBookingBill.getPaidAmount() != 0 || freshBookingBill.getPaidBill() != null) {
            return "Payment Already Settled.";
        }
        if (freshBookingBill.isCancelled()) {
            return "Booking was cancelled. Reload.";
        }
        if (freshBookingBill.isRefunded()) {
            return "Booking was refunded. Reload.";
        }
        Long pagePatientId = pageBookingBill == null || pageBookingBill.getPatient() == null ? null : pageBookingBill.getPatient().getId();
        Long freshPatientId = freshBookingBill.getPatient() == null ? null : freshBookingBill.getPatient().getId();
        if (pagePatientId != null && !pagePatientId.equals(freshPatientId)) {
            return "Patient was changed. Reload.";
        }
        return null;
    }

    private Bill savePaidBill() {
        Bill temp = new BilledBill();
        temp.copy(getBillSession().getBill());
        temp.copyValue(getBillSession().getBill());
        temp.setPaidAmount(getBillSession().getBill().getNetTotal());
        temp.setBalance(0.0);
        temp.setPaymentMethod(settlePaymentMethod);
        temp.setReferenceBill(getBillSession().getBill());
        temp.setBillType(BillType.ChannelPaid);
        temp.setBillTypeAtomic(BillTypeAtomic.CHANNEL_PAYMENT_FOR_BOOKING_BILL);
        String deptId = generateBillNumberDeptId(temp);
        temp.setInsId(deptId);
        temp.setDeptId(deptId);
        temp.setBookingId(deptId);
        temp.setDepartment(getSessionController().getDepartment());
        temp.setInstitution(getSessionController().getInstitution());
        temp.setBillDate(new Date());
        temp.setBillTime(new Date());
        temp.setCreatedAt(new Date());
        temp.setCreater(getSessionController().getLoggedUser());

        getBillFacade().create(temp);

        return temp;
    }

    private BillItem savePaidBillItem(Bill b) {
        BillItem bi = new BillItem();
        bi.copy(selectedBillSession.getBillItem());
        bi.setCreatedAt(new Date());
        bi.setCreater(getSessionController().getLoggedUser());
        bi.setBill(b);
        getBillItemFacade().create(bi);

        return bi;
    }

    private void savePaidBillFee(Bill b, BillItem bi) {

        for (BillFee f : selectedBillSession.getBill().getBillFees()) {

            BillFee bf = new BillFee();
            bf.copy(f);
            bf.setCreatedAt(Calendar.getInstance().getTime());
            bf.setCreater(getSessionController().getLoggedUser());
            bf.setBill(b);
            bf.setBillItem(bi);
            getBillFeeFacade().create(bf);
        }
    }

    private void createBillFeesForPaidBill(Bill b, BillItem billItem, PriceMatrix priceMatrix, BillItem paidBillItem) {
        if (selectedBillSession.getBill() == null || selectedBillSession.getBill().getBillFees() == null || selectedBillSession.getBill().getBillFees().isEmpty()) {
            return;
        }
        double tmpTotal = 0;
        double tmpDiscount = 0;
        double tmpGrossTotal = 0.0;
        
        for (BillFee bf : selectedBillSession.getBill().getBillFees()) {
            ItemFee f = (ItemFee) bf.getFee();

            if (f.getItem().equals(billItem.getItem())) {
                BillFee newBillFee = new BillFee();
                newBillFee.copy(bf);
                newBillFee.setCreatedAt(Calendar.getInstance().getTime());
                newBillFee.setCreater(getSessionController().getLoggedUser());
                newBillFee.setBill(b);
                newBillFee.setBillItem(paidBillItem);
                getBillFeeFacade().create(newBillFee);

                double d = 0;

                if (priceMatrix != null) {
                    if (f.isDiscountAllowed()) {
                        d = bf.getFeeValue() * (priceMatrix.getDiscountPercent() / 100);
                        bf.setFeeDiscount(d);
                        bf.setFeeGrossValue(bf.getFeeValue());
                        newBillFee.setFeeGrossValue(bf.getFeeGrossValue());
                        newBillFee.setFeeDiscount(d);
                    }

                    bf.setFeeValue(bf.getFeeGrossValue() - bf.getFeeDiscount());
                    newBillFee.setFeeValue(bf.getFeeValue());
                    tmpDiscount += d;
                }
                tmpGrossTotal += bf.getFeeGrossValue();
                tmpTotal += bf.getFeeValue();
                // BillFees of both bills are updated
                getBillFeeFacade().edit(bf);
                getBillFeeFacade().edit(newBillFee);
            }            
        }
        billItem.setGrossValue(tmpGrossTotal);
        billItem.setNetValue(tmpTotal);
        billItem.setDiscount(tmpDiscount);
        getBillItemFacade().edit(billItem);

        if (paidBillItem.getItem().equals(billItem.getItem())) {
            paidBillItem.setGrossValue(tmpGrossTotal);
            paidBillItem.setNetValue(tmpTotal);
            paidBillItem.setDiscount(tmpDiscount);
            getBillItemFacade().edit(paidBillItem);
        }
    }

    private boolean errorChecksettle() {
        if (getPaymentSchemeController().checkPaymentMethodError(settlePaymentMethod, getPaymentMethodData())) {
            return true;
        }

        if (settlePaymentMethod == PaymentMethod.PatientDeposit) {
            if (!getBillSession().getBill().getPatient().getHasAnAccount()) {
                JsfUtil.addErrorMessage("Patient has not account. Can't proceed with Patient Deposits");
                return true;
            }
            double creditLimitAbsolute = Math.abs(getBillSession().getBill().getPatient().getCreditLimit());
            double runningBalance;
            if (getBillSession().getBill().getPatient().getRunningBalance() != null) {
                runningBalance = getBillSession().getBill().getPatient().getRunningBalance();
            } else {
                runningBalance = 0.0;
            }
            double availableForPurchase = runningBalance + creditLimitAbsolute;

            if (getBillSession().getBill().getTotal() > availableForPurchase) {
                JsfUtil.addErrorMessage("No Sufficient Patient Deposit");
                return true;
            }

        }

        if (settlePaymentMethod == PaymentMethod.Credit) {
            if (creditCompany == null) {
                JsfUtil.addErrorMessage("Please select Staff Member under welfare or credit company.");
                return true;
            }
        }

        if (settlePaymentMethod == PaymentMethod.Staff) {
            if (toStaff == null) {
                JsfUtil.addErrorMessage("Please select Staff Member.");
                return true;
            }
            if (toStaff.getCurrentCreditValue() + getBillSession().getBill().getTotal() > toStaff.getCreditLimitQualified()) {
                JsfUtil.addErrorMessage("No enough Credit.");
                return true;
            }
        }

        if (settlePaymentMethod == PaymentMethod.Staff_Welfare) {
            if (toStaff == null) {
                JsfUtil.addErrorMessage("Please select Staff Member under welfare.");
                return true;
            }
            if (Math.abs(toStaff.getAnnualWelfareUtilized()) + getBillSession().getBill().getTotal() > toStaff.getAnnualWelfareQualified()) {
                JsfUtil.addErrorMessage("No enough credit.");
                return true;
            }

        }

        if (settlePaymentMethod == PaymentMethod.MultiplePaymentMethods) {
            if (getPaymentMethodData() == null) {
                JsfUtil.addErrorMessage("No Details on multiple payment methods given");
                return true;
            }
            if (getPaymentMethodData().getPaymentMethodMultiple() == null) {
                JsfUtil.addErrorMessage("No Details on multiple payment methods given");
                return true;
            }
            if (getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails() == null) {
                JsfUtil.addErrorMessage("No Details on multiple payment methods given");
                return true;
            }
            double multiplePaymentMethodTotalValue = 0.0;
            for (ComponentDetail cd : paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                if (paymentSchemeController.checkPaymentMethodError(cd.getPaymentMethod(), cd.getPaymentMethodData())) {
                    return true;
                }
                if (cd.getPaymentMethod().equals(PaymentMethod.Staff)) {
                    if (cd.getPaymentMethodData().getStaffCredit().getTotalValue() == 0.0 || cd.getPaymentMethodData().getStaffCredit().getToStaff() == null) {
                        JsfUtil.addErrorMessage("Please fill the Paying Amount and Staff Name");
                        return true;
                    }
                    if (cd.getPaymentMethodData().getStaffCredit().getToStaff().getCurrentCreditValue() + cd.getPaymentMethodData().getStaffCredit().getTotalValue() > cd.getPaymentMethodData().getStaffCredit().getToStaff().getCreditLimitQualified()) {
                        JsfUtil.addErrorMessage("No enough Credit.");
                        return true;
                    }
                }
                //TODO - filter only relavant value
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getCash().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getCreditCard().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getCheque().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getEwallet().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getPatient_deposit().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getSlip().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getOnlineSettlement().getTotalValue();
                multiplePaymentMethodTotalValue += cd.getPaymentMethodData().getStaffCredit().getTotalValue();
            }
//            System.out.println("multiplePaymentMethodTotalValue = " + multiplePaymentMethodTotalValue);
            double differenceOfBillTotalAndPaymentValue = getSelectedBillSession().getBillItem().getBill().getNetTotal() - multiplePaymentMethodTotalValue;
            differenceOfBillTotalAndPaymentValue = Math.abs(differenceOfBillTotalAndPaymentValue);
//            System.out.println("differenceOfBillTotalAndPaymentValue = " + differenceOfBillTotalAndPaymentValue);
            if (differenceOfBillTotalAndPaymentValue > 1.0) {
                JsfUtil.addErrorMessage("Mismatch in differences of multiple payment method total and bill total");
                return true;
            }
            if (cashPaid == 0.0) {
                setCashPaid(multiplePaymentMethodTotalValue);
            }
        }
        return false;
    }

    public void channelBookingRefund() {
        // The old session of a rescheduled booking must not be cancelled or refunded (money moved to the new session).
        if (refuseRescheduledAwaySession()) {
            return;
        }

        if (refundPaymentMethod == null) {
            JsfUtil.addErrorMessage("Please select payment method to refund");
            return;
        }

        // Multiple Payment Methods refund: no credit method, and the lines add up to the refund (#26378)
        if (!isOnlineBookingSelected() && selectedBillSession != null) {
            calRefundTotal();
            String refundMethodError = methodNotAllowedError(refundPaymentMethod, false);
            if (refundMethodError != null) {
                JsfUtil.addErrorMessage(refundMethodError);
                return;
            }
            if (refundPaymentMethod == PaymentMethod.MultiplePaymentMethods && refundableTotal > 0.0) {
                String multipleRefundError = splitLinesError(SplitPurpose.REFUND, refundableTotal);
                if (multipleRefundError == null) {
                    multipleRefundError = splitDrawerError();
                }
                if (multipleRefundError != null) {
                    JsfUtil.addErrorMessage(multipleRefundError);
                    return;
                }
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("Enable Drawer Manegment", true)) {
            switch (getRefundPaymentMethod()) {
                case Cash:
                    if (!MultiplePaymentSplitService.drawerCovers(financialTransactionController.getLoggedUserDrawer().getCashInHandValue(), getRefundableTotal())) {
                        JsfUtil.addErrorMessage("No Enough Money in the Drawer");
                        return;
                    }
                    break;
                case Card:
                    if (!MultiplePaymentSplitService.drawerCovers(financialTransactionController.getLoggedUserDrawer().getCardInHandValue(), getRefundableTotal())) {
                        JsfUtil.addErrorMessage("No Enough Money in the Drawer");
                        return;
                    }
                    break;
            }
        }

        if (refundableTotal > 0.0) {
            if (selectedBillSession.getBillItem().getBill().getPaymentMethod() == PaymentMethod.Agent) {
                refundAgentBill();
                return;
            }
            if (selectedBillSession.getBill().getBillType().getParent() == BillType.ChannelCashFlow && selectedBillSession.getBillItem().getBill().getPaymentMethod() != PaymentMethod.Agent) {
                refundCashFlowBill();
                return;
            }
            if (selectedBillSession.getBill().getBillType().getParent() == BillType.ChannelCreditFlow) {
                if (selectedBillSession.getBill().getPaidAmount() == 0) {
                    JsfUtil.addErrorMessage("Can't Refund. No Payments");
                } else {
                    refundCreditPaidBill();
                }
            }
            setPrintPreview(false);
        } else {
            JsfUtil.addErrorMessage("Nothing to Refund");
        }
    }

    public void refundCashFlowBill() {
        // The old session of a rescheduled booking must not be cancelled or refunded (money moved to the new session).
        if (refuseRescheduledAwaySession()) {
            return;
        }
        if (getBillSession() == null) {
            return;
        }

        if (getBillSession().getBill().isCancelled()) {
            JsfUtil.addErrorMessage("Already Cancelled");
            return;
        }

        if (getBillSession().getBill().isRefunded()) {
            JsfUtil.addErrorMessage("Already Refunded");
            return;
        }
        if (getCommentR() == null || getCommentR().trim().equals("")) {
            JsfUtil.addErrorMessage("Please enter a comment");
            return;
        }

        refund(getBillSession().getBill(), getBillSession().getBillItem(), getBillSession().getBill().getBillFees(), getBillSession());
        commentR = null;
    }

    public void refundAgentBill() {
        // The old session of a rescheduled booking must not be cancelled or refunded (money moved to the new session).
        if (refuseRescheduledAwaySession()) {
            return;
        }
        if (getBillSession() == null) {
            return;
        }

        if (getBillSession().getBill().isCancelled()) {
            JsfUtil.addErrorMessage("Already Cancelled");
            return;
        }

        if (getBillSession().getBill().isRefunded()) {
            JsfUtil.addErrorMessage("Already Refunded");
            return;
        }
        if (refundPaymentMethod == null) {
            JsfUtil.addErrorMessage("Select Refund Payment Method");
            return;
        }
        if (getCommentR() == null || getCommentR().trim().equals("")) {
            JsfUtil.addErrorMessage("Please enter a comment");
            return;
        }

        refund(getBillSession().getBill(), getBillSession().getBillItem(), getBillSession().getBill().getBillFees(), getBillSession());

        refundPaymentMethod = null;
        commentR = null;
    }

    public void refundCreditPaidBill() {
        // The old session of a rescheduled booking must not be cancelled or refunded (money moved to the new session).
        if (refuseRescheduledAwaySession()) {
            return;
        }
        if (getBillSession() == null) {
            return;
        }

        if (getBillSession().getPaidBillSession() == null) {
            JsfUtil.addErrorMessage("No Paid Bill Session");
            return;
        }

        if (getBillSession().getPaidBillSession().getBill().isCancelled()) {
            JsfUtil.addErrorMessage("Already Cancelled");
            return;
        }

        if (getBillSession().getPaidBillSession().getBill().isRefunded()) {
            JsfUtil.addErrorMessage("Already Refunded");
            return;
        }

        if (getRefundPaymentMethod() == PaymentMethod.Staff) {
            if (getBillSession().getPaidBillSession().getBill().getToStaff() == null) {
                JsfUtil.addErrorMessage("Cant't Refund to Use Staff Method");
                return;
            }
        }

        if (getCommentR() == null || getCommentR().trim().equals("")) {
            JsfUtil.addErrorMessage("Please enter a comment");
            return;
        }

        if (getBillSession().getBill().getBillFees() != null) {

            for (BillFee bf : getBillSession().getBill().getBillFees()) {

                if (bf.getTmpChangedValue() == null) {
                    continue;
                }

                switch (bf.getFee().getFeeType()) {
                    case OtherInstitution:
                        if (bf.getFeeValue() < bf.getTmpChangedValue()) {
                            JsfUtil.addErrorMessage("Enter Lesser Amount for Agency Fee");
                            return;
                        }
                        break;
                    case Staff:
                        if (bf.getFeeValue() < bf.getTmpChangedValue()) {
                            JsfUtil.addErrorMessage("Enter Lesser Amount for Doctor Fee");
                            return;
                        }
                        break;

                    case Service:
                        if (bf.getFeeValue() < bf.getTmpChangedValue()) {
                            JsfUtil.addErrorMessage("Enter Lesser Amount for Scan Fee");
                            return;
                        }
                        break;

                    case OwnInstitution:
                        if (bf.getFeeValue() < bf.getTmpChangedValue()) {
                            JsfUtil.addErrorMessage("Enter Lesser Amount for Hospital Fee");
                            return;
                        }
                        break;

                    default:
                        JsfUtil.addErrorMessage("Enter Refund Amount");
                        break;

                }
            }

        }

        //refund1(getBillSession().getPaidBillSession().getBill(), getBillSession().getPaidBillSession().getBillItem(), getBillSession().getBill().getBillFees(), getBillSession().getPaidBillSession());
        refund(getBillSession().getBill(), getBillSession().getBillItem(), getBillSession().getBill().getBillFees(), getBillSession());
        commentR = null;
//        bookingController.fillBillSessions();
    }

    public void refund(Bill bill, BillItem billItem, List<BillFee> billFees, BillSession billSession) {
        // The same fees as the Refund table shows; an online booking shows its reference bill (#26378)
        billFees = ChannelRefundRules.refundFees(bill, billFees);
        if (configOptionApplicationController.getBooleanValueByKey("Channel Booking by date appoinment allow rufund doctor fee only", false)) {
            for (BillFee fee : billFees) {
                if (fee.getFee().getFeeType() != FeeType.Staff) {
                    if (fee.getTmpChangedValue() == null) {
                        continue;
                    } else if (fee.getTmpChangedValue() != 0) {
                        JsfUtil.addErrorMessage("Admins allow refund doctor payment only.");
                        return;
                    }
                }
            }
        }

        calRefundTotal();

        if ((bill.getBillType() == BillType.ChannelCash || bill.getBillType() == BillType.ChannelAgent) && bill.getPaidBill() == null) {
            bill.setPaidBill(bill);
            billFacade.edit(bill);
        }

        if (bill.getPaidBill() == null) {
            return;
        }

        if (bill.getPaidBill().equals(bill)) {
            RefundBill rb = (RefundBill) createCashRefundBill(bill);
            BillItem rBilItm = refundBillItems(billItem, rb);
            createReturnBillFee(billFees, rb, rBilItm);
            createRefundPaymentsAndUpdateDrawer(rb, rb.getPaymentMethod());

            BillSession rSession = refundBillSession(billSession, rb, rBilItm);

            billSession.setReferenceBillSession(rSession);
            billSessionFacade.edit(billSession);

            if (refundPaymentMethod == PaymentMethod.Agent) {
                updateBallance(rb.getCreditCompany(), refundableTotal, HistoryType.ChannelBooking, rb, rBilItm, rSession, rSession.getBillItem().getAgentRefNo());
            }

            // A refund taken back as Staff Credit lowers the staff's credit by the refund (#26378)
            if (bill.getPaymentMethod() == PaymentMethod.Staff && refundPaymentMethod == PaymentMethod.Staff) {
                giveBackStaffCredit(bill.getToStaff(), refundableTotal);
            }

//            if (bill.getPaymentMethod() == PaymentMethod.Agent || bill.getPaymentMethod() == PaymentMethod.Card) {
//                //rb.setPaymentMethod(refundPaymentMethod);
//                //temp solution
//                rb.setPaymentMethod(PaymentMethod.Cash);
//                if (refundPaymentMethod == PaymentMethod.Agent) {
//                    updateBallance(rb.getCreditCompany(), refundableTotal, HistoryType.ChannelBooking, rb, rBilItm, rSession, rSession.getBillItem().getAgentRefNo());
//                }
//            }
            bill.setRefunded(true);
            bill.setRefundedBill(rb);
            getBillFacade().edit(bill);
            JsfUtil.addSuccessMessage("Successfully Refunded");

        } else {
            if (refundPaymentMethod == null) {
                refundPaymentMethod = bill.getPaidBill().getPaymentMethod();
            }
            RefundBill rb = (RefundBill) createRefundBill(bill);
            if (!isOnlineBookingSelected()) {
                // The refund bill shows the method the cashier refunded by, as the Payment rows do (#26378)
                rb.setPaymentMethod(refundPaymentMethod);
            }
            BillItem rBilItm = refundBillItems(billItem, rb);
            createReturnBillFee(billFees, rb, rBilItm);

            BillSession rSession = refundBillSession(billSession, rb, rBilItm);

            billSession.setReferenceBillSession(rSession);
            billSessionFacade.edit(billSession);

            bill.setRefunded(true);
            bill.setRefundedBill(rb);
            getBillFacade().edit(bill);

            RefundBill rpb = (RefundBill) createCashRefundBill(bill.getPaidBill());

            createRefundPaymentsAndUpdateDrawer(rpb, refundPaymentMethod);

            BillItem rpBilItm = refundBillItems(bill.getSingleBillItem(), rb);
            BillSession rpSession = refundBillSession(billSession.getPaidBillSession(), rpb, rpBilItm);

            billSession.getPaidBillSession().setReferenceBillSession(rpSession);
            billSessionFacade.edit(billSession.getPaidBillSession());

            if (bill.getPaymentMethod() == PaymentMethod.Agent) {
                rb.setPaymentMethod(refundPaymentMethod);
                if (refundPaymentMethod == PaymentMethod.Agent) {
                    updateBallance(rb.getCreditCompany(), refundableTotal, HistoryType.ChannelBooking, rb, rBilItm, rSession, rSession.getBillItem().getAgentRefNo());
                }
            }

            bill.getPaidBill().setRefunded(true);
            bill.getPaidBill().setRefundedBill(rpb);
            getBillFacade().edit(bill.getPaidBill());
            JsfUtil.addSuccessMessage("Successfully Refunded");
        }

    }

    public void refund1(Bill bill, BillItem billItem, List<BillFee> billFees, BillSession billSession) {
        calRefundTotal();

        if ((bill.getBillType() == BillType.ChannelCash || bill.getBillType() == BillType.ChannelAgent) && bill.getPaidBill() == null) {
            bill.setPaidBill(bill);
            billFacade.edit(bill);
        }

        if (bill.getPaidBill() == null) {
            return;
        }

        if (bill.getPaidBill().equals(bill)) {
            RefundBill rb = (RefundBill) createCashRefundBill1(bill);
            BillItem rBilItm = refundBillItems(billItem, rb);
            createReturnBillFee(billFees, rb, rBilItm);
            BillSession rSession = refundBillSession(billSession, rb, rBilItm);

            billSession.setReferenceBillSession(rSession);
            billSessionFacade.edit(billSession);

            if (bill.getPaymentMethod() == PaymentMethod.Agent) {
                rb.setPaymentMethod(refundPaymentMethod);
                if (refundPaymentMethod == PaymentMethod.Agent) {
                    updateBallance(rb.getCreditCompany(), refundableTotal, HistoryType.ChannelBooking, rb, rBilItm, rSession, rSession.getBillItem().getAgentRefNo());
                }
            }

            if (refundPaymentMethod == PaymentMethod.Staff) {
                //System.out.println("Credit Limit Update ");
                //System.out.println("Before = " + bill.getToStaff().getCurrentCreditValue());
                //System.out.println("Refund Paid bill Total = " + rb.getNetTotal());
                bill.getToStaff().setCurrentCreditValue(Math.abs(bill.getPaidBill().getToStaff().getCurrentCreditValue() - Math.abs(rb.getNetTotal())));
                staffFacade.edit(bill.getToStaff());
                //System.out.println("After = " + bill.getToStaff().getCurrentCreditValue());
                //System.out.println("staff Credit Limit Updated");
            }

            bill.setRefunded(true);
            bill.setRefundedBill(rb);
            getBillFacade().edit(bill);

        } else {
            RefundBill rb = (RefundBill) createRefundBill1(bill);
            BillItem rBilItm = refundBillItems(billItem, rb);
            createReturnBillFee(billFees, rb, rBilItm);
            BillSession rSession = refundBillSession(billSession, rb, rBilItm);

            billSession.setReferenceBillSession(rSession);
            billSessionFacade.edit(billSession);

            bill.setRefunded(true);
            bill.setRefundedBill(rb);
            getBillFacade().edit(bill);

            RefundBill rpb = (RefundBill) createRefundBill1(bill.getPaidBill());
            BillItem rpBilItm = refundBillItems(bill.getSingleBillItem(), rb);
            BillSession rpSession = refundBillSession(billSession.getPaidBillSession(), rpb, rpBilItm);

            billSession.getPaidBillSession().setReferenceBillSession(rpSession);
            billSessionFacade.edit(billSession.getPaidBillSession());

            if (bill.getPaymentMethod() == PaymentMethod.Agent) {
                rb.setPaymentMethod(refundPaymentMethod);
                if (refundPaymentMethod == PaymentMethod.Agent) {
                    updateBallance(rb.getCreditCompany(), refundableTotal, HistoryType.ChannelBooking, rb, rBilItm, rSession, rSession.getBillItem().getAgentRefNo());
                }
            }

            bill.getPaidBill().setRefunded(true);
            bill.getPaidBill().setRefundedBill(rpb);
            getBillFacade().edit(bill.getPaidBill());
            JsfUtil.addSuccessMessage("Successfully Refunded");
        }

    }

    public Payment createPaymentForCancellationsAndRefunds(Bill bill, PaymentMethod pm) {
        Payment p = new Payment();
        p.setBill(bill);
        double valueToSet = 0 - Math.abs(bill.getNetTotal());
        p.setPaidValue(valueToSet);
        if (pm == null) {
            pm = bill.getPaymentMethod();
        }
        setPaymentMethodData(p, pm);
        return p;
    }

    public void setPaymentMethodData(Payment p, PaymentMethod pm) {
        p.setInstitution(getSessionController().getInstitution());
        p.setDepartment(getSessionController().getDepartment());
        p.setCreatedAt(new Date());
        p.setCreater(getSessionController().getLoggedUser());
        p.setPaymentMethod(pm);
        if (p.getId() == null) {
            paymentFacade.create(p);
        }
        paymentFacade.edit(p);
    }

    private BillSession refundBillSession(BillSession billSession, Bill bill, BillItem billItem) {
        BillSession bs = new BillSession();
        bs.copy(billSession);
        bs.setBill(bill);
        bs.setBillItem(billItem);
        bs.setCreatedAt(new Date());
        bs.setCreater(getSessionController().getLoggedUser());
        getBillSessionFacade().create(bs);

        bill.setSingleBillSession(bs);
        getBillFacade().edit(bill);

        return bs;
    }

    public BillItem refundBillItems(BillItem bi, RefundBill rb) {
        BillItem rbi = new BillItem();
        rbi.copy(bi);
        rbi.resetValue();
        rbi.setBill(rb);
        rbi.setCreatedAt(Calendar.getInstance().getTime());
        rbi.setCreater(getSessionController().getLoggedUser());
        rbi.setItem(bi.getItem());
        rbi.setQty(0 - 1.0);
        rbi.setGrossValue(0 - getRefundableTotal());
        rbi.setNetValue(0 - getRefundableTotal());
        rbi.setReferanceBillItem(bi);
        getBillItemFacade().create(rbi);

        bi.setRefunded(true);
        getBillItemFacade().edit(bi);

        return rbi;

    }

    private void createReturnBillFee(List<BillFee> billFees, Bill b, BillItem bt) {
        double hf = 0.0;
        double sf = 0.0;
        for (BillFee bf : billFees) {
            if (bf.getTmpChangedValue() != null && bf.getTmpChangedValue() != 0) {
                BillFee newBf = new BillFee();
                newBf.copy(bf);
                newBf.setFeeGrossValue(0 - bf.getTmpChangedValue());
                newBf.setFeeValue(0 - bf.getTmpChangedValue());
                newBf.setBill(b);
                newBf.setBillItem(bt);
                newBf.setCreatedAt(new Date());
                newBf.setCreater(sessionController.getLoggedUser());
                billFeeFacade.create(newBf);

                if (bf.getFee().getFeeType() == FeeType.Staff) {
                    bt.setStaffFee(0 - bf.getTmpChangedValue());
                    sf += bt.getStaffFee();
                }

                if (bf.getFee().getFeeType() == FeeType.OwnInstitution) {
                    bt.setHospitalFee(0 - bf.getTmpChangedValue());
                    hf += bt.getHospitalFee();
                }

            }
        }
        b.setHospitalFee(hf);
        b.setStaffFee(sf);
        billFacade.edit(b);

        billItemFacade.edit(bt);
    }

    /**
     * The fees the automatic refund load fills: the same fees the Refund table
     * sums (the reference bill fees for an online booking), without zero fees (#26378).
     */
    private List<BillFee> autoLoadRefundFees(Bill bill) {
        List<BillFee> own = bill.getBillFeesWIthoutZeroValue();
        if (bill.getReferenceBill() == null || bill.getReferenceBill().getOnlineBooking() == null) {
            return own;
        }
        List<BillFee> result = new ArrayList<>();
        for (BillFee bf : ChannelRefundRules.refundFees(bill, bill.getBillFees())) {
            if (bf.getFeeValue() > 0 || bf.getFeeDiscount() > 0) {
                result.add(bf);
            }
        }
        return result;
    }

    public void calRefundTotal() {
        // The same fees as the Refund table shows; an online booking shows its reference bill (#26378)
        refundableTotal = ChannelRefundRules.refundTotal(
                ChannelRefundRules.refundFees(selectedBillSession.getBill(), selectedBillSession.getBill().getBillFees()));
    }

    public void copyValue(BillFee bf) {
        bf.setTmpChangedValue(bf.getFeeValue());
    }

    /**
     * The Copy button of the Refund table: copies the fee value, then updates
     * the refund total and the split lines, so it does not depend on the order
     * of the ajax listeners (#26378).
     */
    public void copyValueAndRecalculate(BillFee bf) {
        copyValue(bf);
        if (selectedBillSession != null && selectedBillSession.getBill() != null) {
            checkRefundTotal();
        }
    }

    public void checkRefundTotal() {
        refundableTotal = 0;
        for (BillFee bf : ChannelRefundRules.refundFees(selectedBillSession.getBill(), selectedBillSession.getBill().getBillFees())) {
            if (bf.getTmpChangedValue() != null) {
                if (bf.getTmpChangedValue() > bf.getFeeValue()) {
                    bf.setTmpChangedValue(bf.getFeeValue());
                }
            }
        }

        calRefundTotal();
        recalculateRefundSplit();
    }

    private Bill createRefundBill(Bill bill) {
        RefundBill rb = new RefundBill();
        rb.copy(bill);
        rb.setBilledBill(bill);
        Date bd = Calendar.getInstance().getTime();
        rb.setBillDate(bd);
        rb.setBillTime(bd);
        rb.setCreatedAt(bd);
        rb.setBilledBill(bill);
        rb.setComments(comment);
        rb.setCreater(getSessionController().getLoggedUser());
        rb.setDepartment(getSessionController().getDepartment());
        rb.setInstitution(getSessionController().getInstitution());

        rb.setNetTotal(0 - getRefundableTotal());
        rb.setTotal(0 - getRefundableTotal());
        rb.setPaidAmount(0 - getRefundableTotal());

        String insId = generateBillNumberInsId(rb);

        if (insId.equals("")) {
            return null;
        }
        rb.setInsId(insId);

        String deptId = generateBillNumberDeptId(rb);

        if (deptId.equals("")) {
            return null;
        }
        rb.setDeptId(deptId);
        rb.setBillTypeAtomic(BillTypeAtomic.CHANNEL_REFUND_WITH_PAYMENT_FOR_CREDIT_SETTLED_BOOKINGS);

        getBillFacade().create(rb);

        if (bill.getPaymentMethod() == PaymentMethod.Agent) {
            rb.setPaymentMethod(refundPaymentMethod);
//            if (refundPaymentMethod == PaymentMethod.Agent) {
//                updateBallance(rb.getCreditCompany(), refundableTotal, HistoryType.ChannelBooking, rb, billSession.getBillItem(), billSession, billSession.getBill().getReferralNumber());
//            }
        } else {
            rb.setPaymentMethod(bill.getPaymentMethod());
        }

        getBillFacade().edit(rb);

//Need To Update Agent BAllance
        return rb;

    }

    private Bill createCashRefundBill(Bill bill) {
        RefundBill rb = new RefundBill();
        rb.copy(bill);
        rb.setBilledBill(bill);
        Date bd = Calendar.getInstance().getTime();
        rb.setBillDate(bd);
        rb.setBillTime(bd);
        rb.setCreatedAt(bd);
        rb.setBilledBill(bill);
        rb.setComments(comment);
        rb.setCreater(getSessionController().getLoggedUser());
        rb.setDepartment(getSessionController().getDepartment());
        rb.setInstitution(getSessionController().getInstitution());

        rb.setNetTotal(0 - getRefundableTotal());
        rb.setTotal(0 - getRefundableTotal());
        rb.setPaidAmount(0 - getRefundableTotal());

        String insId = generateBillNumberInsId(rb);

        if (insId.equals("")) {
            return null;
        }
        rb.setInsId(insId);

        String deptId = generateBillNumberDeptId(rb);

        if (deptId.equals("")) {
            return null;
        }
        rb.setDeptId(deptId);
        rb.setBillTypeAtomic(BillTypeAtomic.CHANNEL_REFUND_WITH_PAYMENT);

        getBillFacade().create(rb);

        rb.setPaymentMethod(refundPaymentMethod);

//        if (bill.getPaymentMethod() == PaymentMethod.Agent) {
//            //rb.setPaymentMethod(refundPaymentMethod);
//            //tempsolution
//            rb.setPaymentMethod(PaymentMethod.Cash);
////            if (refundPaymentMethod == PaymentMethod.Agent) {
////                updateBallance(rb.getCreditCompany(), refundableTotal, HistoryType.ChannelBooking, rb, billSession.getBillItem(), billSession, billSession.getBill().getReferralNumber());
////            }
//        } else if (bill.getPaymentMethod() == PaymentMethod.Card) {
//            rb.setPaymentMethod(bill.getPaymentMethod());
//        } else {
//            rb.setPaymentMethod(bill.getPaymentMethod());
//        }
        getBillFacade().edit(rb);

//Need To Update Agent BAllance
        return rb;

    }

    private Bill createRefundBill1(Bill bill) {
        RefundBill rb = new RefundBill();
        rb.copy(bill);
        rb.setBilledBill(bill);
        Date bd = Calendar.getInstance().getTime();
        rb.setBillDate(bd);
        rb.setBillTime(bd);
        rb.setCreatedAt(bd);
        rb.setBilledBill(bill);
        rb.setComments(comment);
        rb.setCreater(getSessionController().getLoggedUser());
        rb.setDepartment(getSessionController().getDepartment());
        rb.setInstitution(getSessionController().getInstitution());

        rb.setNetTotal(0 - getRefundableTotal());
        rb.setTotal(0 - getRefundableTotal());
        rb.setPaidAmount(0 - getRefundableTotal());

        String insId = generateBillNumberInsId(rb);

        if (insId.equals("")) {
            return null;
        }
        rb.setInsId(insId);

        String deptId = generateBillNumberDeptId(rb);

        if (deptId.equals("")) {
            return null;
        }
        rb.setDeptId(deptId);

        getBillFacade().create(rb);

        rb.setPaymentMethod(refundPaymentMethod);

//        if (bill.getPaymentMethod() == PaymentMethod.Agent) {
//            rb.setPaymentMethod(refundPaymentMethod);
////            if (refundPaymentMethod == PaymentMethod.Agent) {
////                updateBallance(rb.getCreditCompany(), refundableTotal, HistoryType.ChannelBooking, rb, billSession.getBillItem(), billSession, billSession.getBill().getReferralNumber());
////            }
//        } else {
//            rb.setPaymentMethod(bill.getPaymentMethod());
//        }
        getBillFacade().edit(rb);

//Need To Update Agent BAllance
        return rb;

    }

    private Bill createCashRefundBill1(Bill bill) {
        RefundBill rb = new RefundBill();
        rb.copy(bill);
        rb.setBilledBill(bill);
        Date bd = Calendar.getInstance().getTime();
        rb.setBillDate(bd);
        rb.setBillTime(bd);
        rb.setCreatedAt(bd);
        rb.setBilledBill(bill);
        rb.setComments(comment);
        rb.setCreater(getSessionController().getLoggedUser());
        rb.setDepartment(getSessionController().getDepartment());
        rb.setInstitution(getSessionController().getInstitution());

        rb.setNetTotal(0 - getRefundableTotal());
        rb.setTotal(0 - getRefundableTotal());
        rb.setPaidAmount(0 - getRefundableTotal());

        String insId = generateBillNumberInsId(rb);

        if (insId.equals("")) {
            return null;
        }
        rb.setInsId(insId);

        String deptId = generateBillNumberDeptId(rb);

        if (deptId.equals("")) {
            return null;
        }
        rb.setDeptId(deptId);

        getBillFacade().create(rb);

        if (bill.getPaymentMethod() == PaymentMethod.Agent) {
            rb.setPaymentMethod(refundPaymentMethod);
//            if (refundPaymentMethod == PaymentMethod.Agent) {
//                updateBallance(rb.getCreditCompany(), refundableTotal, HistoryType.ChannelBooking, rb, billSession.getBillItem(), billSession, billSession.getBill().getReferralNumber());
//            }
        }
        if (bill.getPaymentMethod() == PaymentMethod.Staff) {
            rb.setPaymentMethod(refundPaymentMethod);
        } else {
            rb.setPaymentMethod(bill.getPaymentMethod());
        }

        getBillFacade().edit(rb);

//Need To Update Agent BAllance
        return rb;

    }

    public String changePatient() {
        if (selectedBillSession == null) {
            JsfUtil.addErrorMessage("No Session Selected");
            return null;
        }
        if (patient == null) {
            JsfUtil.addErrorMessage("No Session Selected");
            return null;
        }
        if (patient.getPerson().getName().isEmpty()) {
            JsfUtil.addErrorMessage("Please Enter a Name");
            return null;
        }

        String newPatientError = BookingControllerViewScope.newPatientErrorForChange(patient);
        if (newPatientError != null) {
            JsfUtil.addErrorMessage(newPatientError);
            return null;
        }
        Long bookingBillId = selectedBillSession.getBill() == null ? null : selectedBillSession.getBill().getId();
        if (bookingBillId == null) {
            JsfUtil.addErrorMessage("No Session Selected");
            return null;
        }
        // Same lock as Settle. The booking is read again and only its patient changes (#27120).
        Patient changed;
        synchronized (BookingControllerViewScope.settleLock(bookingBillId)) {
            try {
                changed = channelPatientChangeService.changePatient(bookingBillId, patient,
                        sessionController.getLoggedUser(), sessionController.getInstitution());
            } catch (ChannelPatientChangeException e) {
                JsfUtil.addErrorMessage(e.getMessage());
                return null;
            }
        }
        patient = changed;
        selectedBillSession.getBill().setPatient(changed);
        JsfUtil.addSuccessMessage("Patient Changed");

        if (getSelectedBillSession().isAbsent()) {
            unMarkBillSessionForAbsent();
        }

        return navigateToManageBooking(selectedBillSession);
    }

    public void calculateSelectedBillSessionTotal() {
        SessionInstance session = getSelectedSessionInstance() != null ? getSelectedSessionInstance() : getBillSession() != null ? getBillSession().getSessionInstance() : null;
        if (session == null) {
            return;
        }
        if (session.getOriginatingSession() == null) {
            return;
        }
        PaymentSchemeDiscount paymentSchemeDiscount = priceMatrixController.fetchChannellingMemberShipDiscount(paymentMethod, paymentScheme, session.getOriginatingSession().getCategory());
        feeTotalForSelectedBill = 0.0;
        feeDiscountForSelectedBill = 0.0;
        feeNetTotalForSelectedBill = 0.0;
        if (paymentSchemeDiscount != null) {
            for (ItemFee itmf : getSelectedItemFees()) {
                if (paymentMethod != null) {
                    if (paymentMethod != PaymentMethod.Agent) {
                        if (itmf.getFeeType() == FeeType.OtherInstitution) {
                            continue;
                        }
                    }
                    if (paymentMethod != PaymentMethod.OnCall) {
                        if (itmf.getFeeType() == FeeType.OwnInstitution && itmf.getName().equalsIgnoreCase("On-Call Fee")) {
                            continue;
                        }
                    }
                }
                if (foriegn) {
                    feeTotalForSelectedBill += itmf.getFfee();
                    if (itmf.isDiscountAllowed()) {
                        feeDiscountForSelectedBill += itmf.getFfee() * (paymentSchemeDiscount.getDiscountPercent() / 100);
                    }
                } else {
                    feeTotalForSelectedBill += itmf.getFee();
                    if (itmf.isDiscountAllowed()) {
                        feeDiscountForSelectedBill += itmf.getFee() * (paymentSchemeDiscount.getDiscountPercent() / 100);
                    }
                }
            }
        } else {
            for (ItemFee itmf : getSelectedItemFees()) {
                if (paymentMethod != null) {
                    if (paymentMethod != PaymentMethod.Agent) {
                        if (itmf.getFeeType() == FeeType.OtherInstitution) {
                            continue;
                        }
                    }
                    if (paymentMethod != PaymentMethod.OnCall) {
                        if (itmf.getFeeType() == FeeType.OwnInstitution && itmf.getName().equalsIgnoreCase("On-Call Fee")) {
                            continue;
                        }
                    }
                }
                if (foriegn) {
                    feeTotalForSelectedBill += itmf.getFfee();
                } else {
                    feeTotalForSelectedBill += itmf.getFee();
                }
            }

        }

        feeNetTotalForSelectedBill = feeTotalForSelectedBill - feeDiscountForSelectedBill;
        if (paymentMethod == PaymentMethod.Card) {
            getPaymentMethodData().getCreditCard().setTotalValue(feeNetTotalForSelectedBill);
        }
    }

    public void calculateSelectedBillSessionTotalWithBillUpdate() {
        PaymentSchemeDiscount paymentSchemeDiscount = priceMatrixController.fetchChannellingMemberShipDiscount(settlePaymentMethod, paymentScheme, getSelectedSessionInstance().getOriginatingSession().getCategory());
        feeTotalForSelectedBill = 0.0;
        feeDiscountForSelectedBill = 0.0;
        feeNetTotalForSelectedBill = 0.0;

        List<BillFee> billFees = getBillSession().getBill().getBillFees();
        if (billFees == null) {
            billFees = billBeanController.getBillFee(getBillSession().getBill());
        }

        if (paymentSchemeDiscount != null) {
            double d = 0.0;
            for (BillFee bf : billFees) {
                d = 0.0;
                ItemFee itmf = (ItemFee) bf.getFee();
                if (foriegn) {
                    feeTotalForSelectedBill += itmf.getFfee();
                    bf.setFeeGrossValue(itmf.getFfee());

                    if (itmf.isDiscountAllowed()) {
                        d = itmf.getFfee() * (paymentSchemeDiscount.getDiscountPercent() / 100);
                        feeDiscountForSelectedBill += d;     
                    }

                } else {
                    feeTotalForSelectedBill += itmf.getFee();
                    bf.setFeeGrossValue(itmf.getFee());
                    
                    if (itmf.isDiscountAllowed()) {
                        d = itmf.getFee() * (paymentSchemeDiscount.getDiscountPercent() / 100);
                        feeDiscountForSelectedBill += d; 
                    }
                }
                bf.setFeeDiscount(d);
                bf.setFeeValue(bf.getFeeGrossValue() - d);
            }
        } else {
            for (BillFee bf : billFees) {
                ItemFee itmf = (ItemFee) bf.getFee();
                if (foriegn) {
                    feeTotalForSelectedBill += itmf.getFfee();
                    bf.setFeeGrossValue(itmf.getFfee());
                } else {
                    feeTotalForSelectedBill += itmf.getFee();
                    bf.setFeeGrossValue(itmf.getFee());
                }
                bf.setFeeValue(bf.getFeeGrossValue());
                bf.setFeeDiscount(0.0);
            }

        }
        feeNetTotalForSelectedBill = feeTotalForSelectedBill - feeDiscountForSelectedBill;

        selectedBillSession.getBill().setNetTotal(feeNetTotalForSelectedBill);
        selectedBillSession.getBill().setTotal(feeTotalForSelectedBill);
        selectedBillSession.getBill().setDiscount(feeDiscountForSelectedBill);

        updateBillItemValuesForForeign();
        calculateCashBalance();
    }

    // private void updateBillItemValuesForForeign() {
    //     List<BillFee> billFees = selectedBillSession.getBill().getBillFeesWIthoutZeroValue();
    //     List<BillItem> billItems = selectedBillSession.getBill().getBillItems();

    //     for (BillFee billFee : billFees) {
    //         BillItem billItem = billFee.getBillItem();

    //         if (isForiegn()) {
    //             if (billFee.getFee().getFeeType().equals(FeeType.Staff)) {
    //                 billItem.setStaffFee(billFee.getFee().getProfessionalFfee());
    //             } else if (billFee.getFee().getFeeType().equals(FeeType.OwnInstitution)) {
    //                 billItem.setHospitalFee(billFee.getFee().getHospitalFfee());
    //             }

    //             billItem.setNetValue(billFee.getFee().getFfee());
    //         } else {
    //             if (billFee.getFee().getFeeType().equals(FeeType.Staff)) {
    //                 billItem.setStaffFee(billFee.getFee().getProfessionalFee());
    //             } else if (billFee.getFee().getFeeType().equals(FeeType.OwnInstitution)) {
    //                 billItem.setHospitalFee(billFee.getFee().getHospitalFee());
    //             }

    //             billItem.setNetValue(billFee.getFee().getFee());
    //         }

    //         billItems.get(billItems.indexOf(billItem)).setNetValue(billItem.getNetValue());
    //         billItems.get(billItems.indexOf(billItem)).setStaffFee(billItem.getStaffFee());
    //         billItems.get(billItems.indexOf(billItem)).setHospitalFee(billItem.getHospitalFee());
    //     }
    // }

    private void updateBillItemValuesForForeign() {
        if (selectedBillSession.getBill().getBillItems() == null || selectedBillSession.getBill().getBillItems().isEmpty()) {
            return;
        }

        List<BillFee> billFees = getBillSession().getBill().getBillFees();
        if (billFees == null) {
            billFees = billBeanController.getBillFee(getBillSession().getBill());
        }

        for (BillItem billItem : selectedBillSession.getBill().getBillItems()) {
            double totalGross = 0.0;
            double totalDiscount = 0.0;
            double totalNet = 0.0;
            double hosFee = 0.0;
            double staffFee = 0.0;

            for (BillFee billFee : billFees) {
                ItemFee f = (ItemFee) billFee.getFee();

                if (f.getItem().equals(billItem.getItem())) {
                    totalGross += billFee.getFeeGrossValue();
                    totalDiscount += billFee.getFeeDiscount();
                    totalNet += billFee.getFeeValue();

                    if (f.getFeeType().equals(FeeType.Staff)) {
                        staffFee += billFee.getFeeValue();
                    }
                    if (f.getFeeType().equals(FeeType.OwnInstitution)) {
                        hosFee += billFee.getFeeValue();
                    }
                }                
            }
            billItem.setGrossValue(totalGross);
            billItem.setDiscount(totalDiscount);
            billItem.setNetValue(totalNet);
            billItem.setStaffFee(staffFee);
            billItem.setHospitalFee(hosFee);
        }
    }

    public void calculateSelectedBillSessionTotalForSettling() {
//        System.out.println("calculateSelectedBillSessionTotalForSettling");
        Category cat = getBillSession().getSessionInstance().getOriginatingSession().getCategory();
        PaymentSchemeDiscount paymentSchemeDiscount = priceMatrixController.fetchChannellingMemberShipDiscount(settlePaymentMethod, paymentScheme, cat);
        feeTotalForSelectedBill = 0.0;
        feeDiscountForSelectedBill = 0.0;
        feeNetTotalForSelectedBill = 0.0;
//        System.out.println("paymentSchemeDiscount = " + paymentSchemeDiscount);
//        System.out.println("settlePaymentMethod = " + settlePaymentMethod);
//        System.out.println("paymentScheme = " + paymentScheme);
        List<BillFee> billFees = getBillSession().getBill().getBillFees();
//        System.out.println("billFees = " + billFees);
        if (billFees == null) {
            billFees = billBeanController.getBillFee(getBillSession().getBill());
        }
//        System.out.println("billFees = " + billFees);
        if (paymentSchemeDiscount != null) {
            for (BillFee bf : billFees) {

                ItemFee itmf = (ItemFee) bf.getFee();

//                System.out.println("itmf = " + itmf);
                if (foriegn) {
                    feeTotalForSelectedBill += itmf.getFfee();
                    if (itmf.isDiscountAllowed()) {
                        feeDiscountForSelectedBill += itmf.getFfee() * (paymentSchemeDiscount.getDiscountPercent() / 100);
                    }
                } else {
                    feeTotalForSelectedBill += itmf.getFee();
//                    System.out.println("itmf = " + itmf.getFee());
//                    System.out.println("feeTotalForSelectedBill = " + feeTotalForSelectedBill);
                    if (itmf.isDiscountAllowed()) {
                        feeDiscountForSelectedBill += itmf.getFee() * (paymentSchemeDiscount.getDiscountPercent() / 100);
                    }
                }
            }
        } else {
            for (BillFee bf : billFees) {
//                System.out.println("itmf = " + itmf);
                ItemFee itmf = (ItemFee) bf.getFee();
                if (foriegn) {
                    feeTotalForSelectedBill += itmf.getFfee();
//                    System.out.println("itmf = " + itmf);
                } else {
                    feeTotalForSelectedBill += itmf.getFee();
//                    System.out.println("itmf 2 = " + itmf);
                }
            }

        }

//        System.out.println("feeTotalForSelectedBill = " + feeTotalForSelectedBill);
//        System.out.println("feeDiscountForSelectedBill = " + feeDiscountForSelectedBill);
//        System.out.println("feeNetTotalForSelectedBill 3 = " + feeNetTotalForSelectedBill);
        feeNetTotalForSelectedBill = feeTotalForSelectedBill - feeDiscountForSelectedBill;
//        System.out.println("feeNetTotalForSelectedBill 4 = " + feeNetTotalForSelectedBill);
        getBillSession().getBill().setNetTotal(feeNetTotalForSelectedBill);
        getBillSession().getBill().setDiscount(feeDiscountForSelectedBill);
        getBillSession().getBill().setTotal(feeTotalForSelectedBill);

        // for paymentMethod.CARD set the value after total calculation
        if (settlePaymentMethod == PaymentMethod.Card) {
            getPaymentMethodData().getCreditCard().setTotalValue(getBillSession().getBill().getNetTotal());
        }
    }

    public void calculateSelectedBillSessionTotalForSettlingByBillFees() {
        Category cat = getBillSession().getSessionInstance().getOriginatingSession().getCategory();
        PaymentSchemeDiscount paymentSchemeDiscount = priceMatrixController.fetchChannellingMemberShipDiscount(settlePaymentMethod, paymentScheme, cat);
        feeTotalForSelectedBill = 0.0;
        feeDiscountForSelectedBill = 0.0;
        feeNetTotalForSelectedBill = 0.0;

        List<BillFee> billFees = getBillSession().getBill().getBillFees();
        if (billFees == null) {
            billFees = billBeanController.getBillFee(getBillSession().getBill());
        }
        if (paymentSchemeDiscount != null) {
            for (BillFee bf : billFees) {
                feeTotalForSelectedBill += bf.getFeeValue();

                ItemFee itmf = (ItemFee) bf.getFee();
                if (itmf.isDiscountAllowed()) {
                    feeDiscountForSelectedBill += bf.getFeeValue() * (paymentSchemeDiscount.getDiscountPercent() / 100);
                }
            }
        } else {
            for (BillFee bf : billFees) {
                feeTotalForSelectedBill += bf.getFeeGrossValue();
                feeNetTotalForSelectedBill += bf.getFeeValue();
                feeDiscountForSelectedBill += bf.getFeeDiscount();
            }

        }

        feeNetTotalForSelectedBill = feeTotalForSelectedBill - feeDiscountForSelectedBill;
        getBillSession().getBill().setNetTotal(feeNetTotalForSelectedBill);
        getBillSession().getBill().setDiscount(feeDiscountForSelectedBill);
        getBillSession().getBill().setTotal(feeTotalForSelectedBill);

        if (settlePaymentMethod == PaymentMethod.Card) {
            getPaymentMethodData().getCreditCard().setTotalValue(getBillSession().getBill().getNetTotal());
        }
    }

    public SmsFacade getSmsFacade() {
        return smsFacade;
    }

    public void setSmsFacade(SmsFacade smsFacade) {
        this.smsFacade = smsFacade;
    }

    public List<ItemFee> getSelectedItemFees() {
        return selectedItemFees;
    }

    public List<ItemFee> getSelectedItemFeesWithouZeros() {
        if (selectedItemFees == null) {
            return null;
        }
        List<ItemFee> feesWithoutZeros = new ArrayList<>();
        if (selectedItemFees.isEmpty()) {
            return feesWithoutZeros;
        }
        for (ItemFee bf : selectedItemFees) {
            if (bf.getFee() > 0) {
                feesWithoutZeros.add(bf);
            }
        }
        return feesWithoutZeros;
    }

    public List<ItemFee> getFilteredSelectedItemFees() {
        if (selectedItemFees == null) {

            return null;
        }
        return selectedItemFees.stream()
                .filter(i -> (foriegn ? i.getFfee() != 0 : i.getFee() != 0))
                .collect(Collectors.toList());
    }

    public void setSelectedItemFees(List<ItemFee> selectedItemFees) {
        this.selectedItemFees = selectedItemFees;
    }

    public Item getItemToAddToBooking() {
        return itemToAddToBooking;
    }

    public void setItemToAddToBooking(Item itemToAddToBooking) {
        this.itemToAddToBooking = itemToAddToBooking;
    }

    public List<Item> getItemsAvailableToAddToBooking() {
        return itemsAvailableToAddToBooking;
    }

    public void setItemsAvailableToAddToBooking(List<Item> itemsAvailableToAddToBooking) {
        this.itemsAvailableToAddToBooking = itemsAvailableToAddToBooking;
    }

    private void fillItemAvailableToAdd() {
        itemsAvailableToAddToBooking = itemForItemController.getItemsForParentItem(selectedSessionInstance.getOriginatingSession());
    }

    public List<ItemFee> getSessionFees() {
        return sessionFees;
    }

    public void setSessionFees(List<ItemFee> sessionFees) {
        this.sessionFees = sessionFees;
    }

    public List<ItemFee> getAddedItemFees() {
        return addedItemFees;
    }

    public void setAddedItemFees(List<ItemFee> addedItemFees) {
        this.addedItemFees = addedItemFees;
    }

    public Double getFeeTotalForSelectedBill() {
        return feeTotalForSelectedBill;
    }

    public void setFeeTotalForSelectedBill(Double feeTotalForSelectedBill) {
        this.feeTotalForSelectedBill = feeTotalForSelectedBill;
    }

    public List<AppointmentActivity> getSelectedAppointmentActivities() {
        return selectedAppointmentActivities;
    }

    public void setSelectedAppointmentActivities(List<AppointmentActivity> selectedAppointmentActivities) {
        this.selectedAppointmentActivities = selectedAppointmentActivities;
    }

    public AppointmentActivity getAppointmentActivity() {
        return appointmentActivity;
    }

    public void setAppointmentActivity(AppointmentActivity appointmentActivity) {
        this.appointmentActivity = appointmentActivity;
    }

    public Date getToDate() {
        if (toDate == null) {
            toDate = new Date();
        }
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public List<SessionInstance> getSessionInstancesFiltered() {
        return sessionInstancesFiltered;
    }

    @Deprecated
    public List<SessionInstance> getSortedSessionInstances() {

        if (oldSessionInstancesFiltered == null) {
            oldSessionInstancesFiltered = sessionInstancesFiltered;
        }

        if (sortedSessionInstances == null) {
            if (sessionInstancesFiltered != null) {
                sessionInstances = channelBean.listSessionInstances(fromDate, toDate, null, null, null);
//                System.out.println("sortedSessionInstances == null");
                filterSessionInstances();
                sortSessions();
            }
        }

        if (oldSessionInstancesFiltered != sessionInstancesFiltered) {
            if (sessionInstancesFiltered != null) {
                sessionInstances = channelBean.listSessionInstances(fromDate, toDate, null, null, null);
//                System.out.println("sortedSessionInstances == null");
                filterSessionInstances();
                sortSessions();
            }
            oldSessionInstancesFiltered = sortedSessionInstances;
        }

        return sortedSessionInstances;
    }

    private void sortSessions() {
        sortedSessionInstances = new ArrayList<>(sessionInstancesFiltered);
        Collections.sort(sortedSessionInstances, new Comparator<SessionInstance>() {
            @Override
            public int compare(SessionInstance s1, SessionInstance s2) {
                // First, compare based on start and completion status
                if (s1.isStarted() && !s2.isStarted() && !s1.isCompleted()) {
                    return -1;
                } else if (!s1.isStarted() && s2.isStarted() && !s2.isCompleted()) {
                    return 1;
                } else if (s1.isCompleted() && !s2.isCompleted()) {
                    return 1;
                } else if (!s1.isCompleted() && s2.isCompleted()) {
                    return -1;
                }

                // If statuses are the same, compare based on startingTime
                if (s1.getStartingTime() != null && s2.getStartingTime() != null) {
                    return s1.getStartingTime().compareTo(s2.getStartingTime());
                } else if (s1.getStartingTime() != null) {
                    return -1; // s1 has startingTime, s2 does not
                } else if (s2.getStartingTime() != null) {
                    return 1; // s2 has startingTime, s1 does not
                }

                return 0; // Both startingTime are null or equal
            }
        });
    }

    public void setSessionInstancesFiltered(List<SessionInstance> sessionInstancesFiltered) {
        this.sessionInstancesFiltered = sessionInstancesFiltered;
    }

    public String getSessionInstanceFilter() {
        return sessionInstanceFilter;
    }

    public void setSessionInstanceFilter(String sessionInstanceFilter) {
        this.sessionInstanceFilter = sessionInstanceFilter;
    }

    public Boolean getNeedToFillBillSessions() {
        return needToFillBillSessions;
    }

    public void setNeedToFillBillSessions(Boolean needToFillBillSessions) {
        this.needToFillBillSessions = needToFillBillSessions;
    }

    public PaymentMethod getCancelPaymentMethod() {
        return cancelPaymentMethod;
    }

    public void setCancelPaymentMethod(PaymentMethod cancelPaymentMethod) {
        this.cancelPaymentMethod = cancelPaymentMethod;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public Boolean getNeedToFillBillSessionDetails() {
        return needToFillBillSessionDetails;
    }

    public void setNeedToFillBillSessionDetails(Boolean needToFillBillSessionDetails) {
        this.needToFillBillSessionDetails = needToFillBillSessionDetails;
    }

    public PaymentMethod getSettlePaymentMethod() {
        if (settlePaymentMethod == null) {
            settlePaymentMethod = paymentMethod.Cash;
        }
        return settlePaymentMethod;
    }

    public void setSettlePaymentMethod(PaymentMethod settlePaymentMethod) {
        this.settlePaymentMethod = settlePaymentMethod;
    }

    public Institution getSettleInstitution() {
        return settleInstitution;
    }

    public void setSettleInstitution(Institution settleInstitution) {
        this.settleInstitution = settleInstitution;
    }

    public PaymentSchemeController getPaymentSchemeController() {
        return paymentSchemeController;
    }

    public double getRefundableTotal() {
        return refundableTotal;
    }

    public void setRefundableTotal(double refundableTotal) {
        this.refundableTotal = refundableTotal;
    }

    public PaymentMethod getRefundPaymentMethod() {
//        if (selectedBillSession != null) {
//            if (selectedBillSession.getBillItem().getBill() != null) {
//                refundPaymentMethod = selectedBillSession.getBillItem().getBill().getPaymentMethod();
//            }
//        }
        return refundPaymentMethod;
    }

    public void setRefundPaymentMethod(PaymentMethod refundPaymentMethod) {
        this.refundPaymentMethod = refundPaymentMethod;
    }

    public String getCommentR() {
        return commentR;
    }

    public void setCommentR(String commentR) {
        this.commentR = commentR;
    }

    public boolean isDisableRefund() {
        if (selectedBillSession != null && selectedBillSession.getBill().getBillType().getParent() == BillType.ChannelCreditFlow) {
            if (selectedBillSession.getBill().getPaidAmount() == 0) {
                disableRefund = true;
            } else {
                disableRefund = false;
            }
        }
        return disableRefund;
    }

    public void setDisableRefund(boolean disableRefund) {
        this.disableRefund = disableRefund;
    }

    @Override
    public void selectQuickOneFromQuickSearchPatient() {
        setPatient(patient);
        setPatientDetailsEditable(false);
        quickSearchPatientList = null;
    }

    /**
     * Saves the patient without validation or messages. The booking flow calls
     * this just before it saves the bill, and it has its own checks (a phone is
     * optional there when the institution allows it). The Save Patient Details
     * button goes through {@link #saveSelectedPatient()}, which validates first.
     */
    @Override
    public void saveSelected(Patient p) {
        Patient target = (p != null) ? p : this.patient;
        if (target == null || target.getPerson() == null) {
            return;
        }
        target.getPerson().fillDobFromAgeComponentsIfMissing();

        Person person = target.getPerson();
        if (person.getId() == null) {
            person.setCreatedAt(new Date());
            person.setCreater(sessionController.getLoggedUser());
            if (target.getId() != null) {
                // Existing patient: the patient is merged below, which cascades a merge, so a
                // brand-new person still has to be persisted here.
                personFacade.create(person);
            }
            // New patient: the person is persisted by the cascade from Patient.person
            // (cascade = ALL) in patientFacade.create below. Persisting it here too leaves an
            // unreferenced duplicate PERSON row (#23900).
        } else {
            personFacade.edit(person);
        }
        if (target.getId() == null) {
            target.setCreatedAt(new Date());
            target.setCreatedInstitution(sessionController.getInstitution());
            target.setCreater(sessionController.getLoggedUser());
            patientFacade.create(target);
        } else {
            patientFacade.edit(target);
        }
    }

    public void saveSelected() {
        saveSelectedPatient();
    }

    /**
     * The Save Patient Details button: validates, saves, closes the edit panel
     * and tells the user.
     */
    @Override
    public void saveSelectedPatient() {
        Patient target = this.patient;
        if (target != null && target.getPerson() != null) {
            target.getPerson().fillDobFromAgeComponentsIfMissing();
        }
        String error = ChannelPatientValidationRules.validatePatientForSave(target);
        if (error != null) {
            JsfUtil.addErrorMessage(error);
            return;
        }
        boolean isNew = target.getId() == null;
        saveSelected(target);
        setPatientDetailsEditable(false);
        JsfUtil.addSuccessMessage(isNew ? "Patient details saved successfully" : "Patient details updated successfully");
    }

    @Override
    public String getQuickSearchPhoneNumber() {
        return quickSearchPhoneNumber;
    }

    @Override
    public void setQuickSearchPhoneNumber(String quickSearchPhoneNumber) {
        this.quickSearchPhoneNumber = quickSearchPhoneNumber;
    }

    @Override
    public void quickSearchPatientLongPhoneNumber() {
        Patient patientSearched = null;
        String j;
        Map m = new HashMap();
        j = "select p from Patient p where p.retired=false and (p.patientPhoneNumber=:pp or p.patientMobileNumber=:pp)";
        Long searchedPhoneNumber = CommonFunctions.removeSpecialCharsInPhonenumber(quickSearchPhoneNumber);
        if (searchedPhoneNumber == null) {
            JsfUtil.addErrorMessage("Please enter the phone number");
            return;
        }
        m.put("pp", searchedPhoneNumber);
        quickSearchPatientList = patientFacade.findByJpql(j, m);
        if (quickSearchPatientList == null) {
            JsfUtil.addErrorMessage("No Patient found for " + quickSearchPhoneNumber);
            setPatientDetailsEditable(true);
            setPatient(null);
            getPatient().setPhoneNumberStringTransient(quickSearchPhoneNumber);
            getPatient().setMobileNumberStringTransient(quickSearchPhoneNumber);
            setPatientDetailsEditable(true);
            return;
        } else if (quickSearchPatientList.isEmpty()) {
            JsfUtil.addErrorMessage("No Patient found for " + quickSearchPhoneNumber);
            setPatient(null);
            getPatient().setPhoneNumberStringTransient(quickSearchPhoneNumber);
            getPatient().setMobileNumberStringTransient(quickSearchPhoneNumber);
            setPatientDetailsEditable(true);
            return;
        } else if (quickSearchPatientList.size() == 1) {
            patientSearched = quickSearchPatientList.get(0);
            setPatient(patientSearched);
            setPatientDetailsEditable(false);
            quickSearchPatientList = null;
        } else {
            setPatient(null);
            patientSearched = null;
            setPatientDetailsEditable(false);
            JsfUtil.addErrorMessage("Pleace Select Patient");
        }
    }

    @Override
    public void quickSearchNewPatient() {
        quickSearchPatientList = null;
        setPatient(new Patient());
        setPatientDetailsEditable(true);
        if (quickSearchPhoneNumber != null) {
            getPatient().setPhoneNumberStringTransient(quickSearchPhoneNumber);
            getPatient().setMobileNumberStringTransient(quickSearchPhoneNumber);
        }
    }

    @Override
    public List<Patient> getQuickSearchPatientList() {
        return quickSearchPatientList;
    }

    @Override
    public void setQuickSearchPatientList(List<Patient> quickSearchPatientList) {
        this.quickSearchPatientList = quickSearchPatientList;
    }

    public double getTotal() {
        return total;
    }

    public void setTotal(double total) {
        this.total = total;
    }

    public String getStrTenderedValue() {
        return strTenderedValue;
    }

    public List<Item> getItemsAddedToBooking() {
        if (itemsAddedToBooking == null) {
            itemsAddedToBooking = new ArrayList<>();
        }
        return itemsAddedToBooking;
    }

    public void setItemsAddedToBooking(List<Item> itemsAddedToBooking) {
        this.itemsAddedToBooking = itemsAddedToBooking;
    }

    public void setStrTenderedValue(String strTenderedValue) {
        this.strTenderedValue = strTenderedValue;
        
        // Null check and set cash paid to 0 if the input is null or empty
        if (strTenderedValue == null || strTenderedValue.trim().isEmpty()) {
            cashPaid = 0.0;
            return;
        }

        try {
            cashPaid = Double.parseDouble(strTenderedValue);
        } catch (NumberFormatException e) {
        }
    }

    public double getCashPaid() {
        return cashPaid;
    }

    public void setCashPaid(double cashPaid) {
        this.cashPaid = cashPaid;
    }

    public void calculateCashBalance() {
        if (feeNetTotalForSelectedBill != null) {
            cashBalance = feeNetTotalForSelectedBill - cashPaid;
        } else {
            feeNetTotalForSelectedBill = 0.0;
            cashBalance = feeNetTotalForSelectedBill - cashPaid;
        }
    }

    public double getCashBalance() {
        calculateCashBalance();
        return cashBalance;
    }

    public void setCashBalance(double cashBalance) {
        this.cashBalance = cashBalance;
    }

    public List<Payment> getPayments() {
        return payments;
    }

    public void setPayments(List<Payment> payments) {
        this.payments = payments;
    }

    public List<BillItem> getAdditionalBillItems() {
        if (additionalBillItems == null) {
            additionalBillItems = new ArrayList<>();
        }
        return additionalBillItems;
    }

    public void setAdditionalBillItems(List<BillItem> additionalBillItems) {
        this.additionalBillItems = additionalBillItems;
    }

    public Institution getReferredByInstitution() {
        return referredByInstitution;
    }

    public void setReferredByInstitution(Institution referredByInstitution) {
        this.referredByInstitution = referredByInstitution;
    }

    public Doctor getReferredBy() {
        return referredBy;
    }

    public void setReferredBy(Doctor referredBy) {
        this.referredBy = referredBy;
    }

    public Institution getCollectingCentre() {
        return collectingCentre;
    }

    public void setCollectingCentre(Institution collectingCentre) {
        this.collectingCentre = collectingCentre;
    }

    public boolean isActiveCreditLimitPannel() {
        return activeCreditLimitPannel;
    }

    public void setActiveCreditLimitPannel(boolean activeCreditLimitPannel) {
        this.activeCreditLimitPannel = activeCreditLimitPannel;
    }

    public Integer getSelectedReserverdBookingNumber() {
        return selectedReserverdBookingNumber;
    }

    public void setSelectedReserverdBookingNumber(Integer selectedReserverdBookingNumber) {
        this.selectedReserverdBookingNumber = selectedReserverdBookingNumber;
    }

    public List<Integer> getReservedBookingNumbers() {
        return reservedBookingNumbers;
    }

    public void setReservedBookingNumbers(List<Integer> reservedBookingNumbers) {
        this.reservedBookingNumbers = reservedBookingNumbers;
    }

    public Boolean getNeedToFillSessionInstances() {
        return needToFillSessionInstances;
    }

    public void setNeedToFillSessionInstances(Boolean needToFillSessionInstances) {
        this.needToFillSessionInstances = needToFillSessionInstances;
    }

    public Boolean getNeedToFillSessionInstanceDetails() {
        return needToFillSessionInstanceDetails;
    }

    public void setNeedToFillSessionInstanceDetails(Boolean needToFillSessionInstanceDetails) {
        this.needToFillSessionInstanceDetails = needToFillSessionInstanceDetails;
    }

    public double getNetPlusVat() {
        return netPlusVat;
    }

    public void setNetPlusVat(double netPlusVat) {
        this.netPlusVat = netPlusVat;
    }

    public Institution getCreditCompany() {
        return creditCompany;
    }

    public void setCreditCompany(Institution creditCompany) {
        this.creditCompany = creditCompany;
    }

    public boolean isPrintPreviewForSettle() {
        return printPreviewForSettle;
    }

    public void setPrintPreviewForSettle(boolean printPreviewForSettle) {
        this.printPreviewForSettle = printPreviewForSettle;
    }

    public boolean isPrintPreviewForReprintingAsOriginal() {
        return printPreviewForReprintingAsOriginal;
    }

    public void setPrintPreviewForReprintingAsOriginal(boolean printPreviewForReprintingAsOriginal) {
        this.printPreviewForReprintingAsOriginal = printPreviewForReprintingAsOriginal;
    }

    public boolean isPrintPreviewForReprintingAsDuplicate() {
        return printPreviewForReprintingAsDuplicate;
    }

    public void setPrintPreviewForReprintingAsDuplicate(boolean printPreviewForReprintingAsDuplicate) {
        this.printPreviewForReprintingAsDuplicate = printPreviewForReprintingAsDuplicate;
    }

    public List<SessionInstance> getSessionInstanceByDoctor() {
        return sessionInstanceByDoctor;
    }

    public void setSessionInstanceByDoctor(List<SessionInstance> sessionInstanceByDoctor) {
        this.sessionInstanceByDoctor = sessionInstanceByDoctor;
    }

    public Staff getSelectedConsultant() {
        return selectedConsultant;
    }

    public void setSelectedConsultant(Staff selectedConsultant) {
        this.selectedConsultant = selectedConsultant;
    }

    public SessionInstance getSelectedSessionInstanceForRechedule() {
        return selectedSessionInstanceForRechedule;
    }

    public void setSelectedSessionInstanceForRechedule(SessionInstance selectedSessionInstanceForRechedule) {
        this.selectedSessionInstanceForRechedule = selectedSessionInstanceForRechedule;
    }

    public Double getFeeDiscountForSelectedBill() {
        return feeDiscountForSelectedBill;
    }

    public void setFeeDiscountForSelectedBill(Double feeDiscountForSelectedBill) {
        this.feeDiscountForSelectedBill = feeDiscountForSelectedBill;
    }

    public Double getFeeNetTotalForSelectedBill() {
        return feeNetTotalForSelectedBill;
    }

    public void setFeeNetTotalForSelectedBill(Double feeNetTotalForSelectedBill) {
        this.feeNetTotalForSelectedBill = feeNetTotalForSelectedBill;
    }

    public BillItem getSelectedBillItem() {
        return selectedBillItem;
    }

    public void setSelectedBillItem(BillItem selectedBillItem) {
        this.selectedBillItem = selectedBillItem;
    }

    public boolean isPrintPreviewForOnlineBill() {
        return printPreviewForOnlineBill;
    }

    public void setPrintPreviewForOnlineBill(boolean printPreviewForOnlineBill) {
        this.printPreviewForOnlineBill = printPreviewForOnlineBill;
    }

    public boolean isPrintPreviewC() {
        return printPreviewC;
    }

    public void setPrintPreviewC(boolean printPreviewC) {
        this.printPreviewC = printPreviewC;
    }

    public int getManageBookingTabIndex() {
        return manageBookingTabIndex;
    }

    public void setManageBookingTabIndex(int manageBookingTabIndex) {
        this.manageBookingTabIndex = manageBookingTabIndex;
    }

    public String getEncryptedBillSessionId() {
        return encryptedBillSessionId;
    }

    public void setEncryptedBillSessionId(String encryptedBillSessionId) {
        this.encryptedBillSessionId = encryptedBillSessionId;
    }

    public String getEncryptedExpiary() {
        return encryptedExpiary;
    }

    public void setEncryptedExpiary(String encryptedExpiary) {
        this.encryptedExpiary = encryptedExpiary;
    }

    public boolean isListOngoing() {
        return listOngoing;
    }

    public void setListOngoing(boolean listOngoing) {
        this.listOngoing = listOngoing;
    }

    public boolean isListPending() {
        return listPending;
    }

    public void setListPending(boolean listPending) {
        this.listPending = listPending;
    }

    public boolean isListCancelled() {
        return listCancelled;
    }

    public void setListCancelled(boolean listCancelled) {
        this.listCancelled = listCancelled;
    }

    public boolean isListCompleted() {
        return listCompleted;
    }

    public void setListCompleted(boolean listCompleted) {
        this.listCompleted = listCompleted;
    }

    public boolean isListAll() {
        return listAll;
    }

    public void setListAll(boolean listAll) {
        this.listAll = listAll;
    }

    public boolean isSessionInstanceStartedEdited() {
        return sessionInstanceStartedEdited;
    }

    public void setSessionInstanceStartedEdited(boolean sessionInstanceStartedEdited) {
        this.sessionInstanceStartedEdited = sessionInstanceStartedEdited;
    }

    public ScheduleModel getChannelModel() {
        return channelModel;
    }

    public void setChannelModel(ScheduleModel channelModel) {
        this.channelModel = channelModel;
    }

    public String getServerTimeZone() {
        return serverTimeZone;
    }

    public void setServerTimeZone(String serverTimeZone) {
        this.serverTimeZone = serverTimeZone;
    }

    public Staff getConsultant() {
        return consultant;
    }

    public void setConsultant(Staff consultant) {
        this.consultant = consultant;
    }

    public List<ServiceSession> getSelectedServiceSessions() {
        return selectedServiceSessions;
    }

    public void setSelectedServiceSessions(List<ServiceSession> selectedServiceSessions) {
        this.selectedServiceSessions = selectedServiceSessions;
    }

    public ScheduleEvent<?> getsEvent() {
        return sEvent;
    }

    public void setsEvent(ScheduleEvent<?> sEvent) {
        this.sEvent = sEvent;
    }

    public List<Integer> getSerialnumbersBySelectedSessionInstance() {
        return serialnumbersBySelectedSessionInstance;
    }

    public void setSerialnumbersBySelectedSessionInstance(List<Integer> serialnumbersBySelectedSessionInstance) {
        this.serialnumbersBySelectedSessionInstance = serialnumbersBySelectedSessionInstance;
    }

    public List<BillFee> getLstBillFees() {
        return lstBillFees;
    }

    public void setLstBillFees(List<BillFee> lstBillFees) {
        this.lstBillFees = lstBillFees;
    }

    public boolean isSelectedBillACancellationBill() {
        return selectedBillSession != null && com.divudi.core.util.CancellationBillCheck.isCancellationBill(selectedBillSession.getBill());
    }

}
