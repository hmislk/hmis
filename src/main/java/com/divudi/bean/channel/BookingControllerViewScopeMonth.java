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
import com.divudi.bean.common.DoctorSpecialityController;
import com.divudi.bean.common.EnumController;
import com.divudi.bean.common.ItemForItemController;
import com.divudi.bean.common.PriceMatrixController;
import com.divudi.bean.common.SecurityController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.ViewScopeDataTransferController;
import com.divudi.bean.common.ControllerWithMultiplePayments;
import com.divudi.bean.common.ControllerWithPatientViewScope;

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
import com.divudi.core.entity.Department;
import com.divudi.core.entity.WebUser;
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
import com.divudi.service.channel.ChannelSettleStateService;
import com.divudi.service.channel.ChannelCreditSettleException;
import com.divudi.service.channel.ChannelPageSettleRequest;
import com.divudi.service.channel.ChannelPageSettleResult;
import com.divudi.service.channel.ChannelPageSettleService;
import com.divudi.service.channel.ChannelSettlePaymentRows;
import com.divudi.service.channel.ChannelSettleRules;
import com.divudi.service.channel.ChannelSettleSplitRules;
import com.divudi.core.facade.OnlineBookingFacade;
import com.divudi.core.entity.OnlineBooking;
import com.divudi.core.data.OnlineBookingStatus;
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
import com.divudi.core.util.SmsBatchSender;
import com.divudi.bean.membership.PaymentSchemeController;
import com.divudi.bean.opd.OpdBillController;
import com.divudi.core.data.BillFinanceType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.OptionScope;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.service.ChannelService;
import com.divudi.service.channel.ChannelMoveRefusedException;
import com.divudi.service.channel.ChannelMoveService;
import com.divudi.service.channel.ChannelCancelStateService;
import com.divudi.service.MultiplePaymentSplitService;
import com.divudi.service.StaffService;
import com.divudi.core.entity.Doctor;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.UserPreference;
import com.divudi.core.entity.cashTransaction.Drawer;
import com.divudi.core.entity.channel.AgentReferenceBook;
import com.divudi.core.entity.channel.AppointmentActivity;
import com.divudi.core.entity.channel.SessionInstanceActivity;
import com.divudi.core.facade.AgentReferenceBookFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.facade.SessionInstanceFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.SessionBookingLock;
import java.io.Serializable;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import javax.annotation.PostConstruct;
import java.util.function.BooleanSupplier;
import javax.ejb.EJB;
import javax.faces.context.FacesContext;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;
import org.primefaces.event.RowEditEvent;
import org.primefaces.event.SelectEvent;
import org.primefaces.model.DefaultScheduleModel;
import org.primefaces.model.ScheduleModel;

/**
 *
 * @author Dr M H B Ariyaratne
 */
@Named
@ViewScoped
public class BookingControllerViewScopeMonth implements Serializable, ControllerWithPatientViewScope, ControllerWithMultiplePayments {

    /**
     * EJBs
     */
    @EJB
    private com.divudi.service.channel.SessionInstanceTimeService sessionInstanceTimeService;
    @EJB
    private OnlineBookingFacade onlineBookingFacade;
    @EJB
    private StaffFacade staffFacade;
    @EJB
    private ChannelService channelService;
    @EJB
    private ChannelMoveService channelMoveService;
    @EJB
    private ChannelCancelStateService channelCancelStateService;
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
    private ChannelSettleStateService channelSettleStateService;
    @EJB
    private ChannelPageSettleService channelPageSettleService;
    private static final Logger LOGGER = Logger.getLogger(BookingControllerViewScopeMonth.class.getName());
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
//    @EJB
//    private ChannelBean channelBean;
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
    OpdBillController opdBillController;
    @Inject
    ChannelScheduleController channelScheduleController;
    @Inject
    SecurityController securityController;
    @Inject
    DrawerController drawerController;
    @Inject
    EnumController enumController;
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
    private List<Staff> consultants;
    private List<BillSession> getSelectedBillSession;
    private boolean printPreview;
    private boolean printPreviewForSettle;
    private boolean printPreviewForReprintingAsOriginal;
    private boolean printPreviewForReprintingAsDuplicate;
    private boolean printPreviewForOnlineBill;
    private boolean printPreviewC;

    private double absentCount;
    private int serealNo;
    private Date fromDate;
    private Date toDate;
    private Boolean needToFillBillSessions;
    private Boolean needToFillBillSessionDetails;
    private Boolean needToFillSessionInstances;
    private Boolean needToFillSessionInstanceDetails;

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
    // The unsaved patient that a quick search left with nobody or several found.
    // New gives the search number only to this patient.
    private transient Patient quickSearchNumberPatient;
    // False for a number typed after the last search: New always uses that one.
    private boolean quickSearchNumberFromSearch;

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
    private static final String MANAGE_BOOKING_VIEW_ID = "/channel/manage_booking_by_month.xhtml";
    private static final String NEW_BOOKING_VIEW_ID = "/channel/channel_booking_by_month.xhtml";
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

        if (selectedBillSession.getRescheduledFromBillSession() == null) {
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
            printingBill.getPayments().addAll(createPayment(printingBill, paymentMethod));
        }

        newBillSession.copy(bs);
        newBillSession.setBill(printingBill);
        newBillSession.setBillItem(savingBillItem);
        // newBillSession.setReferenceBillSession(bs);
        newBillSession.setRescheduledFromBillSession(bs);
        newBillSession.setCreatedAt(new Date());
        newBillSession.setCreater(getSessionController().getLoggedUser());
        newBillSession.setSessionInstance(getSelectedSessionInstanceForRechedule());
        newBillSession.setSessionDate(getSelectedSessionInstanceForRechedule().getSessionDate());
        newBillSession.setSessionTime(getSelectedSessionInstanceForRechedule().getSessionTime());
        newBillSession.setStaff(getSelectedSessionInstanceForRechedule().getStaff());
        ChannelRescheduleRules.useServiceSessionOf(newBillSession, getSelectedSessionInstanceForRechedule());
        newBillSession.setSerialNo(0);

        newBillSession.setPaidBillSession(bs.getPaidBillSession());

        getBillSessionFacade().create(newBillSession);

        printingBill.setSingleBillSession(newBillSession);
        printingBill.setSingleBillItem(savingBillItem);
        printingBill.getSingleBillItem().setItem(savingBillItem.getItem());

        newBillSession.setBill(printingBill);

        PriceMatrix priceMatrix;
        List<BillFee> savingBillFees = new ArrayList<>();

        // Fees follow the booking being moved (its payment method, scheme and foreign status), not the page values.
        PaymentMethod feePaymentMethod = ChannelRescheduleRules.feePaymentMethod(lockedBill, paymentMethod);
        priceMatrix = priceMatrixController.fetchChannellingMemberShipDiscount(feePaymentMethod, ChannelRescheduleRules.feePaymentScheme(bs, paymentScheme), getSelectedSessionInstanceForRechedule().getOriginatingSession().getCategory());

        List<BillFee> savingBillFeesFromSession = createBillFeeForSessions(printingBill, savingBillItem, true, priceMatrix,
                feePaymentMethod, ChannelRescheduleRules.foreignFees(lockedBill, foriegn), ChannelRescheduleRules.agency(lockedBill, institution));

        if (savingBillFeesFromSession != null) {
            savingBillFees.addAll(savingBillFeesFromSession);
            savingBillItem.getBillFees().addAll(savingBillFeesFromSession);
        }

        // Additional items of the old booking move with it, as on the By Date page. No new payment is made for them.
        savingBillFees.addAll(ChannelRescheduleRules.copyAdditionalItems(lockedBill, printingBill, newBillSession, si.getSessionAt(),
                bi -> {
                    bi.setCreatedAt(new Date());
                    bi.setCreater(getSessionController().getLoggedUser());
                    getBillItemFacade().create(bi);
                },
                bf -> {
                    bf.setCreatedAt(new Date());
                    bf.setCreater(getSessionController().getLoggedUser());
                    getBillFeeFacade().create(bf);
                },
                bi -> getBillItemFacade().edit(bi)));

        savingBillItem.setHospitalFee(billBeanController.calFeeValue(FeeType.OwnInstitution, savingBillItem));
        savingBillItem.setStaffFee(billBeanController.calFeeValue(FeeType.Staff, savingBillItem));
        savingBillItem.setBillSession(newBillSession);
        getBillSessionFacade().edit(newBillSession);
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
            } else {
                newBillSession.setSerialNo(1);
            }
            getBillSessionFacade().edit(newBillSession);
        }
        bs.setRecheduledSession(true);
        bs.setRescheduledToBillSession(newBillSession);
        // bs.setReferenceBillSession(newBillSession);
        getBillSessionFacade().edit(bs);
        newBillSessionForSMS = newBillSession;
        printingBill.setSingleBillSession(newBillSession);
        billFacade.edit(printingBill);
        for (BillItem bi : printingBill.getBillItems()) {
            bi.setBillSession(newBillSession);
            billItemFacade.edit(bi);
        }
        return true;
    }

    // On this page every reschedule bill uses the same counter, whatever the payment method of the old booking.
    private static BillType rescheduleNumberBillType(Bill source) {
        return BillType.ChannelCash;
    }

    /**
     * Moves the booking in one transaction under a row lock on the old booking. It is read again
     * under the lock and refused when it is already moved. The page copy is never saved; it only
     * shows the result. The counts are recounted after the commit.
     */
    private boolean moveUnderLock(BillSession selected, SessionInstance si) {
        boolean done;
        // Lock order, same on every path: session-booking lock, then the bill number (its own commit),
        // then the move transaction: booking Bill row, then BillSession row. The session-booking lock
        // is released only after the move has committed, so two moves cannot get the same serial number (#27187).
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
            // Cancel/refund check paidAmount, so a settled booking must keep it (as the by-date page does).
            bill.setPaidAmount(lockedBill.getPaidAmount());
            bill.setPaidAt(lockedBill.getPaidAt());
        }
        switch (lockedBill.getPaymentMethod()) {
            case OnCall:
                bill.setBillType(BillType.ChannelResheduleWithOutPayment);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_OUT_PAYMENT);
                break;

            case Cash:
                bill.setBillType(BillType.ChannelResheduleWithOutPayment);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_PAYMENT);
                break;

            case Card:
                bill.setBillType(BillType.ChannelResheduleWithPayment);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_PAYMENT);
                break;

            case Cheque:
                bill.setBillType(BillType.ChannelResheduleWithOutPayment);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_OUT_PAYMENT);
                break;

            case Slip:
                bill.setBillType(BillType.ChannelResheduleWithOutPayment);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_OUT_PAYMENT);
                break;
            case Agent:
                // Same as the By Dates page: an agent or eChannelling booking is paid. It keeps its
                // agency and reference number, and a later cancel goes through the agent cancel.
                bill.setBillType(BillType.ChannelAgent);
                bill.setCreditCompany(ChannelRescheduleRules.agency(lockedBill, institution));
                bill.setAgentRefNo(ChannelRescheduleRules.agentRefNo(lockedBill, agentRefNo));
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_PAYMENT);
                // The agent already paid: the money stays as it was paid (no new payment, no refund).
                bill.setPaidAmount(lockedBill.getPaidAmount());
                bill.setPaidAt(lockedBill.getPaidAt());
                break;
            case Staff:
                bill.setBillType(BillType.ChannelResheduleWithOutPayment);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_OUT_PAYMENT);
                break;
            case Credit:
                bill.setBillType(BillType.ChannelResheduleWithOutPayment);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_OUT_PAYMENT);
                break;
            case OnlineSettlement:
                bill.setBillType(BillType.ChannelResheduleWithOutPayment);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_OUT_PAYMENT);
                break;

            case MultiplePaymentMethods:
                bill.setBillType(BillType.ChannelResheduleWithPayment);
                bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_RESHEDULE_WITH_PAYMENT);
                break;
        }

        bill.setDeptId(deptId);
        bill.setInsId(deptId);

        if (bill.getBillTypeAtomic() == BillTypeAtomic.CHANNEL_RESHEDULE_WITH_PAYMENT && lockedBill.getPaymentMethod() != PaymentMethod.Agent) {
            bill.setPaidAmount(getSelectedSessionInstanceForRechedule().getOriginatingSession().getTotal());
            bill.setPaidAt(new Date());
        }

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
        String jpql = "select i from SessionInstance i where i.retired = :ret and i.sessionDate >=:cd";

        if (selectedConsultant != null) {
            jpql += " and i.originatingSession.staff =:staff";
            m.put("staff", selectedConsultant);
        }
        m.put("ret", false);
        m.put("cd", currentDate);
        sessionInstanceByDoctor = sessionInstanceFacade.findByJpql(jpql.toString(), m, TemporalType.DATE);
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

    public void markBillAsRePrinted() {
        if (selectedBillSession != null && selectedBillSession.getBillItem() != null && selectedBillSession.getBillItem().getBill() != null) {
            selectedBillSession.getBillItem().getBill().setDuplicatePrintedAt(new Date());
            selectedBillSession.getBillItem().getBill().setDuplicatedPrinted(true);
            selectedBillSession.getBillItem().getBill().setDuplicatePrintedUser(sessionController.getLoggedUser());
            channelSettleStateService.saveReprinted(selectedBillSession.getBillItem().getBill());
        } else {
        }
        if (selectedBillSession != null && selectedBillSession.getBillItem() != null && selectedBillSession.getBillItem().getBill() != null
                && selectedBillSession.getBillItem().getBill().getPaidBill() != null) {
            selectedBillSession.getBillItem().getBill().getPaidBill().setDuplicatedPrinted(true);
            selectedBillSession.getBillItem().getBill().getPaidBill().setDuplicatePrintedAt(new Date());
            selectedBillSession.getBillItem().getBill().getPaidBill().setDuplicatePrintedUser(sessionController.getLoggedUser());
            channelSettleStateService.saveReprinted(selectedBillSession.getBillItem().getBill().getPaidBill());
        } else {
        }
    }

    public double calculatRemainForMultiplePaymentTotal() {

        if (paymentMethod == PaymentMethod.MultiplePaymentMethods) {
            double multiplePaymentMethodTotalValue = MultiplePaymentSplitService.partsTotal(
                    getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails());
            return netTotalOfNewBooking() - multiplePaymentMethodTotalValue;
        }
        return netTotalOfNewBooking();
    }

    /**
     * The net total that the new booking saves: the fees of the session and of
     * the added items, less the discount. Calculated again, because the
     * payment method, the scheme and the added items can change after the
     * session was selected.
     */
    private double netTotalOfNewBooking() {
        if (selectedSessionInstance != null && selectedSessionInstance.getOriginatingSession() != null) {
            calculateSelectedBillSessionTotal();
        }
        if (feeNetTotalForSelectedBill != null) {
            return feeNetTotalForSelectedBill;
        }
        return feeTotalForSelectedBill == null ? 0.0 : feeTotalForSelectedBill;
    }

    public void recieveRemainAmountAutomatically() {
        double remainAmount = calculatRemainForMultiplePaymentTotal();
        if (paymentMethod == PaymentMethod.MultiplePaymentMethods) {
            ComponentDetail pm = com.divudi.core.data.dataStructure.ComponentDetail.autoFillTarget(getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails());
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

    public String navigateToManageSessionInstance(SessionInstance sessionInstance) {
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

        return "/channel/session_instance_by_month?faces-redirect=true";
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
        sendSmsChannelSessionCancelNotification();
        JsfUtil.addErrorMessage("Cancelled");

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
        List<Sms> prepared = new ArrayList<>();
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
            try {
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
                SmsBatchSender.markQueued(e);
                getSmsFacade().create(e);
                prepared.add(e);
            } catch (RuntimeException ex) {
                // One booking must not stop the SMS to the others
                java.util.logging.Logger.getLogger(getClass().getName()).log(java.util.logging.Level.SEVERE, "Time-change SMS row not saved", ex);
                smsSummary.addNotPrepared(SmsSendSummary.bookingLabel(bs.getBill().getDeptId(), bs.getSerialNo()));
            }
        }
        SmsBatchSender.sendAll(prepared, smsManager::claimQueuedSms, smsManager::sendClaimedSms, smsManager::writeBatchResult, smsSummary);
        smsSummary.reportWithResendHint("SMS to all Patients");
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

        // Start time before this edit, read from the stored row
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

        // Tell the patients only after a successful save, and only when this save changed the start time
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

    // A stored time can be a java.sql.Timestamp, which is not equal to a Date in Date.equals, so compare the instants.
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
//        channelScheduleController.fillFees();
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

    public void addBillSessionData() {
        if (configOptionApplicationController.getBooleanValueByKey("Calculate All Patient Count When Loading Channel Booking By Dates")) {
            if (sessionInstances != null) {
                if (sessionInstances.size() < 21) {
                    for (SessionInstance s : sessionInstances) {
                        fillBillSessions(s);
                    }
                }
            }
        }
    }

    public void listAndFilterSessionInstances() {
        loadSessionInstances();
        addBillSessionData();
    }

    public void loadSessionInstances() {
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
            // params.put("keyword", "%" + sessionInstanceFilter.trim().toLowerCase() + "%");
        }

        // Adding sorting to JPQL with custom order
        jpql.append(" order by case when i.completed = true then 1 else 0 end, i.completed asc, i.started desc, i.sessionDate asc, i.startingTime asc");

        Long numberOfSessionToLoad = configOptionApplicationController.getLongValueByKey("Maximum Number of Sessions to Load during channel booking by dates page.", 30L);
        sessionInstancesFiltered = sessionInstanceFacade.findByJpql(jpql.toString(), params, TemporalType.DATE, numberOfSessionToLoad.intValue());

        // Select the first item if the filtered list is not empty
        if (!sessionInstancesFiltered.isEmpty()) {
            selectedSessionInstance = sessionInstancesFiltered.get(0);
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
        fillSessionInstanceDetails();
        calculateSelectedBillSessionTotal();
    }

    public void fillSessionInstanceDetails() {
        if (selectedSessionInstance == null) {
            return;
        }
        if (selectedSessionInstance.getOriginatingSession() == null) {
            return;
        }
        fillItemAvailableToAdd();
        fillFees();
        fillReservedNumbers();
        printPreview = false;
        paymentMethod = sessionController.getDepartmentPreference().getChannellingPaymentMethod();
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
        sessionInstanceController.save(selectedSessionInstance);
        JsfUtil.addSuccessMessage("Session Started");
        if (sessionController.getDepartmentPreference().isSendSmsOnChannelDoctorArrival()) {
            sendSmsOnChannelDoctorArrival();
        }
        boolean firstIncompleteFound = false;

        for (BillSession bs : billSessions) {
            if (configOptionApplicationController.getBooleanValueByKey("Sent Channelling Status Update Notification SMS on Channel Session Start", true)) {
                sendChannellingStatusUpdateNotificationSms(bs);
            }
            if (!firstIncompleteFound && !bs.isCompleted()) {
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
        for (BillSession bs : billSessions) {
            if (!bs.isCompleted()) {
                bs.setNextInLine(true);
                billSessionFacade.edit(bs);
                selectedSessionInstance.setNextInLineBillSession(bs);
                sessionInstanceFacade.edit(selectedSessionInstance);
                return;
            }
        }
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
        if (methodBillSession.getBill().getPatient() == null) {
            JsfUtil.addErrorMessage("No Bill");
            return;
        }

        if (!(ChannelRescheduleRules.smsNumber(ChannelRescheduleRules.contactBill(methodBillSession)) == null || ChannelRescheduleRules.smsNumber(ChannelRescheduleRules.contactBill(methodBillSession)).trim().equals(""))) {
            Sms e = new Sms();
            e.setCreatedAt(new Date());
            e.setCreater(sessionController.getLoggedUser());
            e.setBill(methodBillSession.getBill());
            e.setCreatedAt(new Date());
            e.setSmsType(MessageType.ChannelStatusUpdate);
            e.setCreater(sessionController.getLoggedUser());
            e.setReceipientNumber(ChannelRescheduleRules.smsNumber(ChannelRescheduleRules.contactBill(methodBillSession)));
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
        fillFees();
        printPreview = false;
        patient = new Patient();
        if (speciality == null) {
            speciality = staff.getSpeciality();
        }
        paymentMethod = sessionController.getDepartmentPreference().getChannellingPaymentMethod();
        return "/channel/add_booking?faces-redirect=true";
    }

    public void fillFees() {
        selectedItemFees = new ArrayList<>();
        sessionFees = new ArrayList<>();
        addedItemFees = new ArrayList<>();
        if (selectedSessionInstance == null || selectedSessionInstance.getOriginatingSession() == null) {
            return;
        }
        String sql;
        Map<String, Object> m;
        // Same list the bill is made from, so the checked total and the saved total agree.
        sessionFees = findServiceSessionFees(selectedSessionInstance.getOriginatingSession());

        List<Item> itemsAddedToBooking = getItemsAddedToBooking();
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
        patientDetailsEditable = true;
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
        }

        selectedSessionInstance = viewScopeDataTransferController.getSelectedSessionInstance();
        // The list above calculates the totals of its first session. They are not the totals of this session.
        feeDiscountForSelectedBill = null;
        feeNetTotalForSelectedBill = null;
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

        if (Boolean.TRUE.equals(needToFillBillSessionDetails) && selectedBillSession != null) {
            fillBillSessionDetails();
            fillFees();
        }

        if (viewScopeDataTransferController.getNeedToPrepareForNewBooking() != null && viewScopeDataTransferController.getNeedToPrepareForNewBooking()) {
            prepareForNewChannellingBill();
        }

        if (viewScopeDataTransferController.getNeedToFillMembershipDetails() != null && viewScopeDataTransferController.getNeedToFillMembershipDetails()) {
            patient = viewScopeDataTransferController.getPatient();
            paymentScheme = viewScopeDataTransferController.getPaymentScheme();
        }

        // After the membership scheme is set: the discount depends on it.
        if (NEW_BOOKING_VIEW_ID.equals(currentViewId())) {
            calculateNewBookingTotals();
        }

        // Runs each time the manage page opens, so a browser refresh shows the settle totals again.
        if (isSettleTotalsNeeded()) {
            // Set the default method first: the totals below depend on it.
            settlePaymentMethod = getSettlePaymentMethod();
            calculateSelectedBillSessionTotalForSettlingByBillFees();
        }

    }

    public String navigateToChannelBookingFromMenuByMonth() {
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
                return "/channel/channel_booking_by_month?faces-redirect=true";
            } else {
                JsfUtil.addStartShiftFirstMessageForRedirect();
                return "/cashier/index?faces-redirect=true";
            }
        } else {
            fromDate = new Date();
            toDate = new Date();
            listAndFilterSessionInstances();
            prepareForNewChannellingBill();
            return "/channel/channel_booking_by_month?faces-redirect=true";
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
                return "/channel/channel_booking_by_month?faces-redirect=true";
            } else {
                JsfUtil.addStartShiftFirstMessageForRedirect();
                return "/cashier/index?faces-redirect=true";
            }
        } else {
            return "/channel/channel_booking_by_month?faces-redirect=true";
        }

    }

    public UserPreference getDepartmentPreference() {
        return sessionController.getDepartmentPreference();
    }

    public String navigateToChannelBookingByDate() {
        fillBillSessions();
        prepareForNewChannellingBill();
        return null;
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
        listAll();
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
        if (configOptionApplicationController.getBooleanValueByKey("Automatically Load and Display the Refund Amount Upon Page Load")) {
            if (configOptionApplicationController.getBooleanValueByKey("Disable Hospital Fee Refunds")) {
                for (BillFee bf : bs.getBill().getBillFeesWIthoutZeroValue()) {
                    if (!(bf.getFee().getFeeType() == FeeType.OwnInstitution)) {
                        copyValue(bf);
                        calRefundTotal();
                        checkRefundTotal();
                    }
                }
            } else {
                for (BillFee bf : bs.getBill().getBillFeesWIthoutZeroValue()) {
                    copyValue(bf);
                    calRefundTotal();
                    checkRefundTotal();
                }
            }
        }
        fillFees();
        fillSessionInstanceByDoctor();
        calculateSelectedBillSessionTotal();
        return "/channel/manage_booking_by_month?faces-redirect=true";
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

        return "/channel/channel_booking_by_month?faces-redirect=true";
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

        return "/channel/channel_booking_by_month?faces-redirect=true";
    }

    public String navigateBackToBookingsFromBillSession() {
        viewScopeDataTransferController.setSelectedBillSession(selectedBillSession);
        viewScopeDataTransferController.setSelectedBillSession(selectedBillSession);
        viewScopeDataTransferController.setSelectedSessionInstance(selectedSessionInstance);
        viewScopeDataTransferController.setSessionInstanceFilter(sessionInstanceFilter);
        viewScopeDataTransferController.setFromDate(fromDate);
        viewScopeDataTransferController.setToDate(toDate);

        viewScopeDataTransferController.setNeedToFillBillSessions(false);
        viewScopeDataTransferController.setNeedToFillBillSessionDetails(false);
        viewScopeDataTransferController.setNeedToFillSessionInstances(true);
        viewScopeDataTransferController.setNeedToFillSessionInstanceDetails(true);
        viewScopeDataTransferController.setNeedToFillMembershipDetails(false);
        viewScopeDataTransferController.setNeedToPrepareForNewBooking(true);

        return "/channel/channel_booking_by_month?faces-redirect=true";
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
        cancelSelectedBooking();
        if (selectedBillSession != null && selectedBillSession.getBill() != null && selectedBillSession.getBill().isCancelled()) {
            // Nothing is left to settle, so the page shows no net total and no balance.
            feeDiscountForSelectedBill = null;
            feeNetTotalForSelectedBill = null;
        }
    }

    private void cancelSelectedBooking() {
        if (selectedBillSession != null && com.divudi.core.util.CancellationBillCheck.refuse(selectedBillSession.getBill())) {
            return;
        }
        if (selectedBillSession.getBill().getBillType() == BillType.ChannelAgent) {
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
        BillSession selected = getBillSession();
        if (!cancelUnderLock(selected, true, () -> cancelAgentPaid(selected))) {
            return;
        }
        sendSmsOnChannelCancellationBookings();
        cancelPaymentMethod = null;
        comment = null;
        printPreviewC = true;
    }

    private boolean cancelAgentPaid(BillSession selected) {
        if (!cancel(selected.getBill(), selected.getBillItem(), selected)) {
            return false;
        }
        // Same as the By Dates page: a staff cancel of an eChannelling booking (also after a
        // reschedule) sets the online booking to Doctor Canceled and cancels its online bills.
        Bill onlineOriginBill = BillSession.onlineOriginBill(selected);
        if (onlineOriginBill != null && onlineOriginBill.getReferenceBill() != null
                && onlineOriginBill.getReferenceBill().getOnlineBooking() != null) {
            Bill refundBill = selected.getBill().getCancelledBill();
            if (onlineOriginBill != selected.getBill()) {
                saveCancelled(onlineOriginBill, onlineOriginBill.getCancelledBill() == null ? refundBill : null);
            }
            refundBill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT_ONLINE_BOOKING);
            OnlineBooking booking = onlineOriginBill.getReferenceBill().getOnlineBooking();
            booking.setOnlineBookingStatus(OnlineBookingStatus.DOCTOR_CANCELED);
            booking.setCanceled(true);
            booking.setCancelledBy("From system : " + getSessionController().getLoggedUser().getName());
            onlineBookingFacade.edit(booking);
            saveCancelled(onlineOriginBill.getReferenceBill(), null);
            getBillFacade().edit(refundBill);
        }
        return true;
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

        BillSession selected = getBillSession();
        if (!cancelUnderLock(selected, false, () -> cancel(selected.getBill(), selected.getBillItem(), selected))) {
            return;
        }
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
        if (errorCheckCancelling()) {
            return;
        }

        BillSession selected = getBillSession();
        if (!cancelUnderLock(selected, false, () -> cancelUnpaid(selected.getBill(), selected))) {
            return;
        }
        sendSmsOnChannelCancellationBookings();
        comment = null;
        printPreviewC = true;
    }

    private boolean cancelUnpaid(Bill bill, BillSession selected) {
        CancelledBill cb = createCancelBill1(bill);
        if (cb == null) {
            JsfUtil.addErrorMessage("The cancel bill has no bill number. The booking was not cancelled.");
            return false;
        }
        BillItem cItem = cancelBillItems(selected.getBillItem(), cb);
        BillSession cbs = cancelBillSession(selected, cb, cItem);
        saveCancelled(bill, cb);
        selected.setReferenceBillSession(cbs);
        billSessionFacade.edit(selected);
        return true;
    }

    /** Saves only the cancel state of an existing bill, then shows it on the page copy. */
    private void saveCancelled(Bill bill, Bill cancelBill) {
        boolean paysItself = bill.equals(bill.getPaidBill());
        channelCancelStateService.saveCancelled(bill.getId(), cancelBill, paysItself);
        bill.setCancelled(true);
        if (cancelBill != null) {
            bill.setCancelledBill(cancelBill);
        }
    }

    private BillItem cancelBillItems(BillItem bi, CancelledBill can) {

        BillItem b = new BillItem();
        b.setBill(can);
        b.copy(bi);
        b.invertValue(bi);
        b.setCreatedAt(new Date());
        b.setCreater(getSessionController().getLoggedUser());

        getBillItemFacade().create(b);
        // Later saves of the cancel bill cascade to its lists, so the lists hold the real children.
        can.getBillItems().add(b);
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

    /**
     * Runs the writes of a cancel under the lock of the booking, the one that Settle holds. The saved
     * booking is checked first; when it cannot be cancelled, the message is shown and nothing is written.
     */
    private boolean cancelUnderLock(BillSession selected, boolean withPaidSession, BooleanSupplier writes) {
        synchronized (BookingControllerViewScope.settleLock(selected.getBill().getId())) {
            String refusal = channelCancelStateService.refusal(selected, withPaidSession);
            if (refusal != null) {
                JsfUtil.addErrorMessage(refusal);
                return false;
            }
            return writes.getAsBoolean();
        }
    }

    /**
     * Runs the writes of a refund under the lock of the booking, the one that Settle and Cancel hold.
     * The saved booking is checked first; when it cannot be refunded, the message is shown and nothing is written.
     */
    private boolean refundUnderLock(BillSession selected, boolean withPaidSession, Runnable writes) {
        synchronized (BookingControllerViewScope.settleLock(selected.getBill().getId())) {
            String refusal = channelCancelStateService.refundRefusal(selected, withPaidSession);
            if (refusal != null) {
                JsfUtil.addErrorMessage(refusal);
                return false;
            }
            writes.run();
            return true;
        }
    }

    private boolean errorCheckCancelling() {
        if (getBillSession() == null) {
            return true;
        }

        if (getBillSession().getBill().isCancelled()) {
            JsfUtil.addErrorMessage("Already Cancelled");
            return true;
        }

        if (getBillSession().getBill().isRefunded()) {
            JsfUtil.addErrorMessage("Already Refunded");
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
        BillSession selected = getBillSession();
        if (!cancelUnderLock(selected, true, () -> cancelCreditPaid(selected))) {
            return;
        }
        sendSmsOnChannelCancellationBookings();
        comment = null;
        printPreviewC = true;
    }

    private boolean cancelCreditPaid(BillSession selected) {
        // cancel() below also cancels the paid bill of a settled booking. Only another old bill, such as the
        // cash bill of a booking moved on By Month, is cancelled here (#27158).
        if (!ChannelCancelRules.paidBillCancelledWithBooking(selected.getBill(), selected.getPaidBillSession().getBill())) {
            boolean oldBillCancelled = cancel1(selected.getPaidBillSession().getBill(), selected.getPaidBillSession().getBillItem(), selected.getPaidBillSession());
            if (!oldBillCancelled) {
                return false;
            }
        }
        return cancel(selected.getBill(), selected.getBillItem(), selected);
    }

    /**
     * @return true when the booking was cancelled, false when the cancel was refused
     */
    private boolean cancel(Bill bill, BillItem billItem, BillSession billSession) {
        if (errorCheckCancelling()) {
            return false;
        }

        // Saved together with the cancelled state.
        if (bill.getPaidBill() == null) {
            bill.setPaidBill(bill);
        }

        if (bill.getPaidBill().equals(bill)) {
            CancelledBill cb = createCancelCashBill(bill);
            if (cb == null) {
                JsfUtil.addErrorMessage("The cancel bill has no bill number. The booking was not cancelled.");
                return false;
            }
            BillItem cItem = cancelBillItems(billItem, cb);
            BillSession cbs = cancelBillSession(billSession, cb, cItem);
            saveCancelled(bill, cb);
            billSession.setReferenceBillSession(cbs);
            billSessionFacade.edit(billSession);

            // The payment comes after the saved state, as for a settled booking.
            cb.getPayments().add(createPaymentForCancellationsAndRefunds(cb, cb.getPaymentMethod()));

            if (bill.getPaymentMethod() == PaymentMethod.Agent) {
                if (cancelPaymentMethod == PaymentMethod.Agent) {
                    updateBallance(cb.getCreditCompany(), Math.abs(bill.getNetTotal()), HistoryType.ChannelBooking, cb, cItem, cbs, cbs.getBillItem().getAgentRefNo());
                }
            }

        } else {
            // The paid bill comes first: all the records of its cancel, then its cancelled state. From then on
            // its doctor fee is not payable. The booking and the payment come after that (#27158).
            if (bill.getPaidBill().isCancelled()) {
                JsfUtil.addErrorMessage("Already Cancelled");
                return false;
            }
            // Both cancel bills have their numbers before the first save.
            CancelledBill cpb = newCancelBill(bill.getPaidBill());
            CancelledBill cb = cpb == null ? null : newCancelBill(bill);
            if (cb == null) {
                JsfUtil.addErrorMessage("The cancel bill has no bill number. The booking was not cancelled.");
                return false;
            }
            saveNewCancelBill(cpb, bill.getPaidBill());
            BillItem cpItem = cancelBillItems(bill.getPaidBill().getSingleBillItem(), cpb);
            BillSession cpbs = cancelBillSession(billSession.getPaidBillSession(), cpb, cpItem);
            billSession.getPaidBillSession().setReferenceBillSession(cpbs);
            billSessionFacade.edit(billSession.getPaidBillSession());
            saveCancelled(bill.getPaidBill(), cpb);

            saveNewCancelBill(cb, bill);
            cb.getPayments().add(createPaymentForCancellationsAndRefunds(cb, bill.getPaidBill().getPaymentMethod()));
            BillItem cItem = cancelBillItems(billItem, cb);
            BillSession cbs = cancelBillSession(billSession, cb, cItem);
            saveCancelled(bill, cb);
            billSession.setReferenceBillSession(cbs);
            billSessionFacade.edit(billSession);

            if (bill.getPaymentMethod() == PaymentMethod.Agent) {
                if (cancelPaymentMethod == PaymentMethod.Agent) {
                    updateBallance(cb.getCreditCompany(), Math.abs(bill.getNetTotal()), HistoryType.ChannelBooking, cb, cItem, cbs, cbs.getBillItem().getAgentRefNo());
                }
            }

        }

        JsfUtil.addSuccessMessage("Channel Cancelled");
        return true;

    }

    /**
     * @return true when the bill was cancelled, false when the cancel was refused and nothing was saved
     */
    private boolean cancel1(Bill bill, BillItem billItem, BillSession billSession) {
        if (errorCheckCancelling()) {
            return false;
        }

        // Saved together with the cancelled state.
        if (bill.getPaidBill() == null) {
            bill.setPaidBill(bill);
        }

        if (bill.getPaidBill().equals(bill)) {
            CancelledBill cb = createCancelCashBill1(bill);
            if (cb == null) {
                JsfUtil.addErrorMessage("The cancel bill has no bill number. The booking was not cancelled.");
                return false;
            }
            BillItem cItem = cancelBillItems(billItem, cb);
            BillSession cbs = cancelBillSession(billSession, cb, cItem);
            saveCancelled(bill, cb);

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
            if (cb == null) {
                JsfUtil.addErrorMessage("The cancel bill has no bill number. The booking was not cancelled.");
                return false;
            }
            BillItem cItem = cancelBillItems(billItem, cb);
            BillSession cbs = cancelBillSession(billSession, cb, cItem);
            saveCancelled(bill, cb);
            billSession.setReferenceBillSession(cbs);
            billSessionFacade.edit(billSession);

            CancelledBill cpb = createCancelBill(bill.getPaidBill());
            if (cpb == null) {
                JsfUtil.addErrorMessage("The cancel bill has no bill number. The booking was not cancelled.");
                return false;
            }
            BillItem cpItem = cancelBillItems(bill.getPaidBill().getSingleBillItem(), cpb);
            BillSession cpbs = cancelBillSession(billSession.getPaidBillSession(), cpb, cpItem);
            saveCancelled(bill.getPaidBill(), cpb);
            billSession.getPaidBillSession().setReferenceBillSession(cpbs);
            billSessionFacade.edit(billSession.getPaidBillSession());
            if (bill.getPaymentMethod() == PaymentMethod.Agent) {
                if (cancelPaymentMethod == PaymentMethod.Agent) {
                    updateBallance(cb.getCreditCompany(), Math.abs(bill.getNetTotal()), HistoryType.ChannelBooking, cb, cItem, cbs, cbs.getBillItem().getAgentRefNo());
                }
            }

        }

        JsfUtil.addSuccessMessage("Cancelled");
        return true;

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
        CancelledBill cb = newCancelBill(bill);
        if (cb != null) {
            saveNewCancelBill(cb, bill);
        }
        return cb;
    }

    /** The cancel bill with its numbers, not saved yet; null when a number is missing. */
    private CancelledBill newCancelBill(Bill bill) {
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
        cb.setBillTypeAtomic(BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT_FOR_CREDIT_SETTLED_BOOKINGS);
        return cb;
    }

    private void saveNewCancelBill(CancelledBill cb, Bill bill) {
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
    }

    private CancelledBill createCancelCashBill(Bill bill) {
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
        cb.setBillTypeAtomic(BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT);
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
            can.getBillFees().add(bf);
            bt.getBillFees().add(bf);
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
        List<Item> items = getItemsAddedToBooking();
        for (Item item : items) {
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
        // fillFees();

    }

    public void removeAddedAditionalItem() {
        if (selectedBillItem == null) {
            JsfUtil.addErrorMessage("Pleace Select A Bill Item !");
            return;
        }
        synchronized (BookingControllerViewScope.settleLock(selectedBillSession.getBill().getId())) {
            if (isBookingChangeRefused()) {
                return;
            }
            removeItemUnderLock();
        }
    }

    private void removeItemUnderLock() {
        List<BillFee> billFeesToRemove = selectedBillItem.getBillFees();
        if (billFeesToRemove == null || billFeesToRemove.isEmpty()) {
            billFeesToRemove = billBeanController.fillBillItemFees(selectedBillItem);
        }
        if (billFeesToRemove != null) {
            shownFees().removeAll(billFeesToRemove);
        }
        selectedBillSession.getBill().getBillItems().remove(selectedBillItem);
        // calculateBillTotalsFromBillFees(selectedBillSession.getBillItem().getBill());
        calculateSettleTotals(selectedBillSession.getBill().getBillFees());
        channelSettleStateService.removeItem(selectedBillSession.getBill(), selectedBillItem);
        channelSettleStateService.readAgain(selectedBillSession.getBill(), selectedBillItem);
    }

    /** The checks of Settle, for a change of the booking amount. Call it under the settle lock. */
    private boolean isBookingChangeRefused() {
        String error = BookingControllerViewScope.bookingChangeError(getBillFacade().findWithoutCache(selectedBillSession.getBill().getId()),
                getBillSessionFacade().findWithoutCache(selectedBillSession.getId()), selectedBillSession.getBill());
        if (error != null) {
            JsfUtil.addErrorMessage(error);
        }
        return error != null;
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
        synchronized (BookingControllerViewScope.settleLock(selectedBillSession.getBill().getId())) {
            if (isBookingChangeRefused()) {
                return;
            }
            addItemUnderLock();
        }
    }

    private void addItemUnderLock() {
        List<BillFee> shownFees = shownFees();
        BillItem newBillItem = new BillItem();
        newBillItem.setBill(selectedBillSession.getBill());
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

        // A list that is read only now already holds the saved item and fees.
        if (!selectedBillSession.getBill().getBillItems().contains(newBillItem)) {
            selectedBillSession.getBill().getBillItems().add(newBillItem);
        }
        if (billFeesToAdd != null) {
            for (BillFee added : billFeesToAdd) {
                if (!shownFees.contains(added)) {
                    shownFees.add(added);
                }
            }
            newBillItem.setBillFees(billFeesToAdd);
        }

        // calculateBillTotalsFromBillFees(selectedBillSession.getBillItem().getBill());
        calculateSelectedBillSessionTotalForSettlingByBillFees();
        channelSettleStateService.saveShownAmounts(selectedBillSession.getBill());
        channelSettleStateService.readAgain(selectedBillSession.getBill(), newBillItem);
        itemToAddToBooking = null;
//        fillFees();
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

            // the number of this row, not of the bill item: a moved booking has its item in another session (#27095)
            if (serealNo == bs.getSerialNo()) {
                JsfUtil.addErrorMessage("This Number Is Already Exist");
                return true;
            }
        }

        return alreadyExists;
    }

    public String startNewChannelBookingForSelectingSpeciality() {
        resetToStartFromSelectingSpeciality();
        printPreview = false;
        return navigateBackToBookingsFromSessionInstance();
    }

//    public String startNewChannelBookingFormSelectingConsultant() {
//        resetToStartFromSelectingConsultant();
//        generateSessions();
//        printPreview = false;
//        return navigateBackToBookingsFromSessionInstance();
//    }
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
        if (billSessions != null && getSelectedBillSession() != null) {
            for (BillSession bs : billSessions) {
                if (!bs.equals(selectedBillSession) && serealNo == bs.getSerialNo()) {
                    JsfUtil.addErrorMessage("This Number Is Already Exist");
                    return true;
                }
            }
        }
        return false;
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

        if (p.getPerson().getDob() == null) {
            JsfUtil.addErrorMessage("Please enter patient age");
            return true;
        }

        if (p.getPerson().getPhone() == null || p.getPerson().getPhone().trim().equals("")) {
            JsfUtil.addErrorMessage("Please enter a phone number");
            return true;
        }

        if (p.getPerson().getMobile() == null || p.getPerson().getMobile().trim().equals("")) {
            JsfUtil.addErrorMessage("Please enter a mobile number");
            return true;
        }

        if (p.getPerson().getArea() == null) {
            JsfUtil.addErrorMessage("Please enter a area");
            return true;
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
            String netTooSmallError = MultiplePaymentSplitService.netTooSmallError(netTotalOfNewBooking());
            if (netTooSmallError != null) {
                JsfUtil.addErrorMessage(netTooSmallError);
                return true;
            }
            String noPartsError = MultiplePaymentSplitService.noPartsError(getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails());
            if (noPartsError != null) {
                JsfUtil.addErrorMessage(noPartsError);
                return true;
            }
            String creditPartError = MultiplePaymentSplitService.creditPartError(getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails());
            if (creditPartError != null) {
                JsfUtil.addErrorMessage(creditPartError);
                return true;
            }
            String partAmountError = MultiplePaymentSplitService.partAmountError(getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails());
            if (partAmountError != null) {
                JsfUtil.addErrorMessage(partAmountError);
                return true;
            }
            double multiplePaymentMethodTotalValue = 0.0;
            for (ComponentDetail cd : paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                if (paymentSchemeController.checkPaymentMethodError(cd.getPaymentMethod(), cd.getPaymentMethodData())) {
                    return true;
                }
            }
            // One amount per part: the amount that is saved.
            multiplePaymentMethodTotalValue = MultiplePaymentSplitService.partsTotal(
                    paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails());
            if (!MultiplePaymentSplitService.splitMatchesNet(netTotalOfNewBooking(), multiplePaymentMethodTotalValue)) {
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
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("Please select a Session");
            return;
        }
        addChannelBooking(false);
        fillBillSessions();
    }

    public void addReservedChannelBooking() {
        if (selectedSessionInstance == null) {
            JsfUtil.addErrorMessage("Please select a Session Instance");
            return;
        }
        boolean reservedBooking = true;
        addChannelBooking(reservedBooking);
        fillBillSessions();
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

        // Before the payment checks: they and the save use the totals.
        if (paymentMethod != null && feeNetTotalForSelectedBill == null && !calculateNewBookingTotals()) {
            JsfUtil.addErrorMessage("The booking amount is not known. Please select the session again.");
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
            if (!(itemsAvailableToAddToBooking.isEmpty())) {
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

        if (configOptionApplicationController.getBooleanValueByKey("Allow bill settlement without patient area")) {
            if (patient.getPerson().getArea() == null || patient.getPerson().getArea().getName().isEmpty()) {
                JsfUtil.addErrorMessage("Pleace Select Patient Area");
                return;
            }
        }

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
            // Check the amount saveBilledBill debits from the agency: the session total set in createBill().
            // It does not depend on feeNetTotalForSelectedBill, which is null after a restored session.
            if (institution == null || getSelectedSessionInstance().getOriginatingSession() == null
                    || institution.getBallance() + institution.getAllowedCreditLimit() < getSelectedSessionInstance().getOriginatingSession().getTotal()) {
                JsfUtil.addErrorMessage("Agency (balance+credit limit) exeeded. Please get a agency deposit or increase credit limit");
                settleSucessFully = false;
                return;
            }
        }

        // Hold SessionBookingLock from the capacity check until the bill (and its BillSession) is saved, as the
        // main booking screen does, so two staff on this server cannot both take the last place (#25074).
        // The lock is released by try-with-resources on every path, including early returns and exceptions.
        try (SessionBookingLock.Hold hold = SessionBookingLock.acquire(selectedSessionInstance)) {
            if (selectedSessionInstance.getMaxNo() != 0 && configOptionApplicationController.getBooleanValueByKey("Limited appoinments session can't get appoinement more than max amount.")) {
                // Fresh recount of the booking rows plus open agent holds. The database row lock taken inside
                // this call is released when it returns, so it is SessionBookingLock above that serialises the check and the save.
                if (channelService.isSessionFullForNewBooking(selectedSessionInstance, reservedBooking)) {
                    JsfUtil.addErrorMessage("Error: The maximum number of bookings (" + selectedSessionInstance.getMaxNo() + ") has been Reached.");
                    return;
                }
            }

            saveSelected(patient);
            printingBill = saveBilledBill(reservedBooking);
        }
        if (printingBill.getBillTypeAtomic().getBillFinanceType() == BillFinanceType.CASH_IN) {
            List<Payment> p = createPayment(printingBill, paymentMethod);

            if (printingBill.getBillType() != BillType.ChannelAgent) {
                drawerController.updateDrawerForIns(p);
            }
        }
        sendSmsAfterBooking();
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
        e.setReceipientNumber(printingBill.getPatient().getPerson().getPhone());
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
        // An eChannelling booking has no patient; its phone is on the online booking.
        String mobile = ChannelRescheduleRules.smsNumber(ChannelRescheduleRules.contactBill(bs));
        if (mobile == null || mobile.isEmpty()) {
            JsfUtil.addWarningMessage("No SMS was sent: the booking has no phone number.");
            return;
        }
        if (bs.isCompleted()) {
            return;
        }
        Sms e = new Sms();
        e.setCreatedAt(new Date());
        e.setCreater(sessionController.getLoggedUser());
        e.setBill(bs.getBill());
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
        String patientName = ChannelRescheduleRules.patientName(ChannelRescheduleRules.contactBill(bs));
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
    public BookingControllerViewScopeMonth() {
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

        Double[] dbl = Arrays.copyOf(obj, obj.length, Double[].class);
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

//    public void generateSessions() {
//        sessionInstances = new ArrayList<>();
//        String jpql;
//        Map params = new HashMap();
//        params.put("staff", getStaff());
//        params
//                .put("class", ServiceSession.class
//                );
//        if (staff != null) {
//            jpql = "Select s From ServiceSession s "
//                    + " where s.retired=false "
//                    + " and s.staff=:staff "
//                    + " and s.originatingSession is null"
//                    + " and type(s)=:class ";
//            boolean listChannelSessionsForLoggedDepartmentOnly = configOptionApplicationController.getBooleanValueByKey("List Channel Sessions For Logged Department Only", false);
//            boolean listChannelSessionsForLoggedInstitutionOnly = configOptionApplicationController.getBooleanValueByKey("List Channel Sessions For Logged Institution Only", false);
//            if (listChannelSessionsForLoggedDepartmentOnly) {
//                jpql += " and s.department=:dept ";
//                params.put("dept", sessionController.getDepartment());
//            }
//            if (listChannelSessionsForLoggedInstitutionOnly) {
//                jpql += " and s.institution=:ins ";
//                params.put("ins", sessionController.getInstitution());
//            }
//            jpql += " order by s.sessionWeekday,s.startingTime ";
//            List<ServiceSession> selectedDoctorsServiceSessions = getServiceSessionFacade().findByJpql(jpql, params);
//            calculateFee(selectedDoctorsServiceSessions, channelBillController.getPaymentMethod());
//            try {
//                sessionInstances = getChannelBean().generateSesionInstancesFromServiceSessions(selectedDoctorsServiceSessions, sessionStartingDate);
//            } catch (Exception e) {
//            }
//            generateSessionEvents(sessionInstances);
//        } else {
//            sessionInstances = new ArrayList<>();
//        }
//
//    }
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

//    public void generateSessionsFutureBooking(SelectEvent event) {
//        fromDate = null;
//        fromDate = ((Date) event.getObject());
//        sessionInstances = new ArrayList<>();
//        Map m = new HashMap();
//
//        Date currenDate = new Date();
//        if (getFromDate().before(currenDate)) {
//            JsfUtil.addErrorMessage("Please Select Future Date");
//            return;
//        }
//
//        String sql = "";
//
//        if (staff != null) {
//            Calendar c = Calendar.getInstance();
//            c.setTime(getFromDate());
//            int wd = c.get(Calendar.DAY_OF_WEEK);
//
//            sql = "Select s From ServiceSession s "
//                    + " where s.retired=false "
//                    + " and s.staff=:staff "
//                    + " and s.sessionWeekday=:wd ";
//
//            m.put("staff", getStaff());
//            m.put("wd", wd);
//            List<ServiceSession> tmp = getServiceSessionFacade().findByJpql(sql, m);
//            calculateFee(tmp, channelBillController.getPaymentMethod());//check work future bokking
//            sessionInstances = getChannelBean().generateSesionInstancesFromServiceSessions(tmp, fromDate);
//        }
//
//        billSessions = new ArrayList<>();
//    }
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

//    public void fillBillSessions(SelectEvent event) {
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
            BillType.ChannelResheduleWithOutPayment
        };
        List<BillType> bts = Arrays.asList(billTypes);
        String sql = "Select bs "
                + " From BillSession bs "
                + " where bs.retired=false"
                + " and bs.bill.billType in :bts"
                + " and type(bs.bill)=:class "
                + " and (bs.bill.billTypeAtomic is null or bs.bill.billTypeAtomic != :bta) "
                + " and bs.sessionInstance=:ss "
                + " order by bs.serialNo ";
        HashMap<String, Object> hh = new HashMap<>();
        hh.put("bts", bts);
        hh.put("class", BilledBill.class);
        hh.put("bta", BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_PENDING_PAYMENT);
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

        if (billSessions == null) {
            selectedSessionInstance.setBookedPatientCount(0l);
            selectedSessionInstance.setPaidPatientCount(0l);
            selectedSessionInstance.setCompletedPatientCount(0l);
            selectedSessionInstance.setRemainingPatientCount(0l);
            sessionInstanceController.save(selectedSessionInstance);
            return;
        }

        // Loop through billSessions to calculate counts
        for (BillSession bs : billSessions) {
            if (bs != null) {
                bookedPatientCount++; // Always increment if bs is not null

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

        // Assuming remainingPatientCount is calculated as booked - completed
        selectedSessionInstance.setRemainingPatientCount(bookedPatientCount - completedPatientCount);
        sessionInstanceController.save(selectedSessionInstance);
    }

    public void fillBillSessions(SessionInstance s) {
        List<BillSession> tempBillSessions;
        BillType[] billTypes = {
            BillType.ChannelAgent,
            BillType.ChannelCash,
            BillType.ChannelOnCall,
            BillType.ChannelStaff,
            BillType.ChannelCredit,
            BillType.ChannelResheduleWithPayment,
            BillType.ChannelResheduleWithOutPayment
        };
        List<BillType> bts = Arrays.asList(billTypes);
        String sql = "Select bs "
                + " From BillSession bs "
                + " where bs.retired=false"
                + " and bs.bill.billType in :bts"
                + " and type(bs.bill)=:class "
                + " and (bs.bill.billTypeAtomic is null or bs.bill.billTypeAtomic != :bta) "
                + " and bs.sessionInstance=:ss "
                + " order by bs.serialNo ";
        HashMap<String, Object> hh = new HashMap<>();
        hh.put("bts", bts);
        hh.put("class", BilledBill.class);
        hh.put("bta", BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_PENDING_PAYMENT);
        hh.put("ss", s);
        tempBillSessions = getBillSessionFacade().findByJpql(sql, hh, TemporalType.DATE);

        // Initialize counts
        long bookedPatientCount = 0;
        long paidPatientCount = 0;
        long completedPatientCount = 0;
        long cancelPatientCount = 0;
        long refundedPatientCount = 0;
        long onCallPatientCount = 0;
        long reservedBookingCount = 0;

        if (tempBillSessions == null) {
            s.setBookedPatientCount(0l);
            s.setPaidPatientCount(0l);
            s.setCompletedPatientCount(0l);
            s.setRemainingPatientCount(0l);
            sessionInstanceController.save(s);
            return;
        }

        // Loop through billSessions to calculate counts
        for (BillSession bs : tempBillSessions) {
            if (bs != null) {
                bookedPatientCount++; // Always increment if bs is not null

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
        s.setBookedPatientCount(bookedPatientCount);
        s.setPaidPatientCount(paidPatientCount);
        s.setCompletedPatientCount(completedPatientCount);
        s.setCancelPatientCount(cancelPatientCount);
        s.setRefundedPatientCount(refundedPatientCount);
        s.setOnCallPatientCount(onCallPatientCount);
        s.setReservedBookingCount(reservedBookingCount);

        // Assuming remainingPatientCount is calculated as booked - completed
        s.setRemainingPatientCount(bookedPatientCount - completedPatientCount);
        sessionInstanceController.save(s);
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
        hh.put("ssDate", getSelectedServiceSession().getSessionAt());
        hh.put("ss", getSelectedServiceSession());
        billSessions = getBillSessionFacade().findByJpql(sql, hh, TemporalType.DATE);
        //absentCount=billSessions.size();

    }

    public String paySelectedDoctor() {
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
        channelStaffPaymentBillController.prepareSessionPayment(selectedSessionInstance);
        return "/channel/channel_payment_session_by_dates?faces-redirect=true";

    }

    private Bill saveBilledBill(boolean forReservedNumbers) {
        Bill savingBill = createBill();
        BillItem savingBillItem = createSessionItem(savingBill);

        PriceMatrix priceMatrix;
        List<BillItem> additionalBillItems = new ArrayList<>();
        if (!getItemsAddedToBooking().isEmpty()) {
            for (Item ai : itemsAddedToBooking) {
                BillItem aBillItem = createAdditionalItem(savingBill, ai);
                additionalBillItems.add(aBillItem);
            }
        }
        BillSession savingBillSession;

        savingBillSession = createBillSession(savingBill, savingBillItem, forReservedNumbers);

        List<BillFee> savingBillFees = new ArrayList<>();

        priceMatrix = priceMatrixController.fetchChannellingMemberShipDiscount(paymentMethod, paymentScheme, selectedSessionInstance.getOriginatingSession().getCategory());

        List<BillFee> savingBillFeesFromSession = createBillFeeForSessions(savingBill, savingBillItem, false, priceMatrix);

        List<BillFee> savingBillFeesFromAdditionalItems = new ArrayList<>();
        if (!additionalBillItems.isEmpty()) {
            for (BillItem abi : additionalBillItems) {
                List<BillFee> blf = createBillFeeForSessions(savingBill, abi, true, priceMatrix);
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
        savingBill.setCashPaid(cashPaid);
        savingBill.setCashBalance(cashBalance);

        // additional items are added to bill -> billItems
        if (additionalBillItems != null && !additionalBillItems.isEmpty()) {
            savingBill.getBillItems().addAll(additionalBillItems);
        }

        if (savingBill.getBillType() == BillType.ChannelAgent) {
            updateBallance(savingBill.getCreditCompany(), 0 - savingBill.getNetTotal(), HistoryType.ChannelBooking, savingBill, savingBillItem, savingBillSession, savingBillItem.getAgentRefNo());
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

        savingBill.setSingleBillItem(savingBillItem);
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
        ChannelBookingAmountRules.applyFinalAmounts(savingBill);
        ChannelBookingAmountRules.applyPaidAmountFromNetTotal(savingBill);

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
        if (paymentMethod == PaymentMethod.MultiplePaymentMethods) {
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
                        MultiplePaymentSplitService.copyPartDetails(p, cd);
                        break;
                    case Cash:
                        p.setPaidValue(cd.getPaymentMethodData().getCash().getTotalValue());
                        break;
                    case ewallet:
                    case OnlineSettlement:
                        // Each part keeps its own amount, so reports show it under its own method
                        p.setPaidValue(MultiplePaymentSplitService.lineAmount(cd));
                        MultiplePaymentSplitService.copyPartDetails(p, cd);
                        break;
                    case Slip:
                        p.setPaidValue(MultiplePaymentSplitService.lineAmount(cd));
                        MultiplePaymentSplitService.copyPartDetails(p, cd);
                        break;
                    case Staff:
                        p.setPaidValue(cd.getPaymentMethodData().getStaffCredit().getTotalValue());
                        if (cd.getPaymentMethodData().getStaffCredit().getToStaff() != null) {
                            staffBean.updateStaffCredit(cd.getPaymentMethodData().getStaffCredit().getToStaff(), cd.getPaymentMethodData().getStaffCredit().getTotalValue());
                            JsfUtil.addSuccessMessage("User Credit Updated");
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
                    p.setBank(paymentMethodData.getCheque().getInstitution());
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

    private void calculateBillTotalsFromBillFees(Bill billToCaclculate, List<BillFee> billfeesAvailable) {
        double calculatingGrossBillTotal = 0.0;
        double calculatingNetBillTotal = 0.0;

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
    }

    public void calculateSelectedBillSessionTotalForSettlingByBillFees() {
        if (getBillSession() == null || getBillSession().getBill() == null) {
            return;
        }
        calculateSettleTotals(shownFees());
    }

    private void calculateSettleTotals(List<BillFee> shownFees) {
        // A fee that the list holds twice is counted once.
        List<BillFee> billFees = ChannelSettleRules.distinctFees(shownFees);
        PaymentSchemeDiscount paymentSchemeDiscount = priceMatrixController.fetchChannellingMemberShipDiscount(settlePaymentMethod, paymentScheme, getBillSession().getSessionInstance().getOriginatingSession().getCategory());
        feeTotalForSelectedBill = 0.0;
        feeDiscountForSelectedBill = 0.0;
        feeNetTotalForSelectedBill = 0.0;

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

        // for paymentMethod.CARD set the value after total calculation
        if (settlePaymentMethod == PaymentMethod.Card) {
            getPaymentMethodData().getCreditCard().setTotalValue(getBillSession().getBill().getNetTotal());
        }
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

        if (bill.getBillType() == BillType.ChannelCash || bill.getBillType() == BillType.ChannelAgent) {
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

    private String generateBillNumberInsId(Bill bill) {
        String suffix = getSessionController().getInstitution().getInstitutionCode();
        BillClassType billClassType = null;
        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelOnCall, BillType.ChannelStaff, BillType.ChannelCredit};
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

    public void listnerStaffRowSelect() {
        getSelectedConsultants();
        setSelectedServiceSession(null);
        serviceSessionLeaveController.setSelectedServiceSession(null);
        serviceSessionLeaveController.setCurrentStaff(staff);
    }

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

//    @Override
    public void toggalePatientEditable() {
        patientDetailsEditable = !patientDetailsEditable;
    }

//    @Override
    public boolean isPatientDetailsEditable() {
        return patientDetailsEditable;
    }

//    @Override
    public void setPatientDetailsEditable(boolean patientDetailsEditable) {
        this.patientDetailsEditable = patientDetailsEditable;
    }

//    @Override
    public Patient getPatient() {
        if (patient == null) {
            patient = new Patient();
            Person p = new Person();
            patientDetailsEditable = true;
            patient.setPerson(p);
        }
        return patient;
    }

//    @Override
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

    public PaymentMethodData getPaymentMethodData() {
        if (paymentMethodData == null) {
            paymentMethodData = new PaymentMethodData();
        }
        return paymentMethodData;
    }

    public void setPaymentMethodData(PaymentMethodData paymentMethodData) {
        this.paymentMethodData = paymentMethodData;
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
            JsfUtil.addErrorMessage("Settle Payment Method for Settling");
            return true;
        }

        // Fresh DB read; runs inside settleCredit()'s per-bill lock, so a concurrent
        // settle of the same booking has either fully saved its paid bill or not started.
        Bill currentBookingBill = getBillFacade().findWithoutCache(getBillSession().getBill().getId());
        String freshError = BookingControllerViewScope.freshBookingSettleError(currentBookingBill, getBillSession().getBill());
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
        // Shares BookingControllerViewScope's locks, so a By Date and a By Month
        // settle of the same booking also serialize.
        Long bookingBillId = getBillSession().getBill().getId();
        Double shownNetTotal = feeNetTotalForSelectedBill;
        synchronized (BookingControllerViewScope.SETTLE_LOCKS[(int) Math.floorMod(bookingBillId, (long) BookingControllerViewScope.SETTLE_LOCKS.length)]) {
            settleCreditUnderLock(shownNetTotal);
        }
    }

    private void settleCreditUnderLock(Double shownNetTotal) {
        if (errorCheckForSettle()) {
            return;
        }

        String shownError = shownNetTotalError(shownNetTotal, getBillSession().getBill().getNetTotal());
        if (shownError != null) {
            JsfUtil.addErrorMessage(shownError);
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

        if (BookingControllerViewScope.hasUnsavedPatient(getBillSession().getBill())) {
            JsfUtil.addErrorMessage("The patient of this booking is not saved. Please open the booking again and retry.");
            return;
        }

        // The price matrix is an option read of the page, so it stays outside the transaction.
        ChannelPageSettleResult result;
        try {
            PriceMatrix priceMatrix = priceMatrixController.fetchChannellingMemberShipDiscount(settlePaymentMethod, paymentScheme, selectedSessionInstance.getOriginatingSession().getCategory());
            result = channelPageSettleService.settle(createPageSettleRequest(priceMatrix));
        } catch (ChannelCreditSettleException e) {
            if (ChannelPageSettleService.FEES_CHANGED_MESSAGE.equals(e.getMessage())) {
                // So that opening the booking again reads its fees from the database.
                channelSettleStateService.readAgain(selectedBillSession.getBill(), selectedBillSession.getBillItem());
            }
            JsfUtil.addErrorMessage(e.getMessage());
            return;
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Channel credit settle failed", e);
            JsfUtil.addErrorMessage("The settle did not finish. Open the booking again and check it before you try again.");
            return;
        }
        // The drawer comes first, so that a display error cannot skip it.
        updateDrawerAfterSettle(result);
        try {
            showSettledBooking(result);
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Channel booking settled but not shown: paid bill id " + result.getPaidBill().getId(), e);
            printPreview = false;
            printPreviewForSettle = false;
            JsfUtil.addErrorMessage("The booking is settled. Open the booking again to print.");
            return;
        }

        if (toStaff != null && settlePaymentMethod == PaymentMethod.Staff_Welfare) {
            JsfUtil.addSuccessMessage("Staff Welfare Balance Updated");
        } else if (toStaff != null && settlePaymentMethod == PaymentMethod.Staff) {
            JsfUtil.addSuccessMessage("User Credit Updated");
        }
        printPreview = true;
        printPreviewForSettle = true;
        printPreviewForReprintingAsDuplicate = false;
        printPreviewForReprintingAsOriginal = false;
        creditCompany = null;
        toStaff = null;
        setStrTenderedValue(null);
        JsfUtil.addSuccessMessage("On Call Channel Booking Settled");
    }

    /** The parts of the Settle panel. The other panels of this page keep their own balance rules. */
    public ChannelSettleSplitPanel getSettleSplitPanel() {
        return new ChannelSettleSplitPanel(this::getPaymentMethodData, this::setPaymentMethodData,
                () -> selectedBillSession == null || selectedBillSession.getBill() == null ? 0.0 : selectedBillSession.getBill().getNetTotal());
    }

    /** The methods that can be a part of a split settle. */
    public List<PaymentMethod> getSettleSplitPaymentMethods() {
        List<PaymentMethod> methods = new ArrayList<>(enumController.getPaymentMethodsForChannelSettling());
        methods.retainAll(ChannelSettleSplitRules.ALLOWED_METHODS);
        return methods;
    }

    /** The values of the page that the settle saves. The bill number is taken last. */
    private ChannelPageSettleRequest createPageSettleRequest(PriceMatrix priceMatrix) {
        Bill booking = selectedBillSession.getBill();
        BillItem item = selectedBillSession.getBillItem();
        Department department = getSessionController().getDepartment();
        Institution loggedInstitution = getSessionController().getInstitution();
        WebUser user = getSessionController().getLoggedUser();

        ChannelPageSettleRequest request = new ChannelPageSettleRequest();
        request.setBookingBillId(booking.getId());
        request.setBookingBillSessionId(selectedBillSession.getId());
        request.setPagePatientId(booking.getPatient() == null ? null : booking.getPatient().getId());
        request.setTotal(booking.getTotal());
        request.setDiscount(booking.getDiscount());
        request.setNetTotal(booking.getNetTotal());
        List<ChannelPageSettleRequest.ShownFee> fees = new ArrayList<>();
        for (BillFee fee : shownFees()) {
            fees.add(new ChannelPageSettleRequest.ShownFee(fee.getId(), fee.getFeeGrossValue(), fee.getFeeDiscount(), fee.getFeeValue()));
        }
        request.setFees(fees);
        request.setItemGrossValue(item.getGrossValue());
        request.setItemDiscount(item.getDiscount());
        request.setItemNetValue(item.getNetValue());
        request.setDiscountPercent(priceMatrix == null ? null : priceMatrix.getDiscountPercent());
        request.setPaidBillTypeAtomic(BillTypeAtomic.CHANNEL_PAYMENT_FOR_BOOKING_BILL);
        request.setSettlePaymentMethod(settlePaymentMethod);
        request.setDepartment(department);
        request.setInstitution(loggedInstitution);
        request.setUser(user);
        request.setStaffId(toStaff == null ? null : toStaff.getId());
        request.setSplitPayment(settlePaymentMethod == PaymentMethod.MultiplePaymentMethods);
        if (request.isSplitPayment()) {
            String splitError = ChannelSettleSplitRules.componentsError(
                    getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails(), booking.getNetTotal());
            if (splitError != null) {
                throw new ChannelCreditSettleException(splitError);
            }
            request.setPayments(ChannelSettlePaymentRows.splitRows(getPaymentMethodData(), null, loggedInstitution, department, user));
        } else {
            request.setPayments(ChannelSettlePaymentRows.pageSingleRow(settlePaymentMethod, getPaymentMethodData(), institution, loggedInstitution, department, user));
        }

        // Last, so that a refused payment does not use a bill number.
        Bill numberedBill = new BilledBill();
        numberedBill.setBillType(BillType.ChannelPaid);
        request.setBillNumber(generateBillNumberDeptId(numberedBill));
        return request;
    }

    /** Copies the saved settle onto the page objects, which the service does not change. */
    private void showSettledBooking(ChannelPageSettleResult result) {
        Bill booking = selectedBillSession.getBill();
        for (BillFee saved : result.getBookingFees()) {
            for (BillFee shown : booking.getBillFees()) {
                if (Objects.equals(shown.getId(), saved.getId())) {
                    shown.setFeeGrossValue(saved.getFeeGrossValue());
                    shown.setFeeDiscount(saved.getFeeDiscount());
                    shown.setFeeValue(saved.getFeeValue());
                }
            }
        }
        List<BillItem> pageItems = new ArrayList<>(booking.getBillItems());
        pageItems.add(selectedBillSession.getBillItem());
        for (BillItem saved : result.getBookingItems()) {
            for (BillItem shown : pageItems) {
                if (Objects.equals(shown.getId(), saved.getId())) {
                    shown.setGrossValue(saved.getGrossValue());
                    shown.setNetValue(saved.getNetValue());
                    shown.setDiscount(saved.getDiscount());
                    shown.setHospitalFee(saved.getHospitalFee());
                    shown.setStaffFee(saved.getStaffFee());
                }
            }
        }
        booking.setHospitalFee(result.getBookingHospitalFee());
        booking.setStaffFee(result.getBookingStaffFee());

        Bill paidBill = result.getPaidBill();
        paidBill.setReferenceBill(booking);
        paidBill.setPatient(booking.getPatient());
        markPrinted(paidBill, result.getPrintedAt());
        selectedBillSession.setPaidBillSession(result.getPaidSession());
        showPaid(booking, paidBill);
        Bill itemBill = selectedBillSession.getBillItem().getBill();
        if (itemBill != null) {
            showPaid(itemBill, paidBill);
            markPrinted(itemBill, result.getPrintedAt());
        }
        if (result.getPatientRunningBalance() != null && booking.getPatient() != null) {
            booking.getPatient().setRunningBalance(result.getPatientRunningBalance());
        }
        channelSettleStateService.readAgain(paidBill, result.getPaidItem());
    }

    private static void showPaid(Bill booking, Bill paidBill) {
        booking.setPaidAmount(paidBill.getPaidAmount());
        booking.setBalance(0.0);
        booking.setPaidBill(paidBill);
    }

    private void markPrinted(Bill bill, Date printedAt) {
        bill.setPrinted(true);
        bill.setPrintedAt(printedAt);
        bill.setPrintedUser(sessionController.getLoggedUser());
    }

    /** The drawer is updated after the commit, so its failure must not look like a failed settle. */
    private void updateDrawerAfterSettle(ChannelPageSettleResult result) {
        try {
            drawerController.updateDrawerForIns(result.getPayments());
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Cash drawer NOT updated after a channel settle: paid bill id " + result.getPaidBill().getId(), e);
            JsfUtil.addErrorMessage("Bill saved, but the cash drawer could not be updated");
        }
    }

    /** The fees on the page copy of the booking. The page copy takes them from the database when it has none. */
    private List<BillFee> shownFees() {
        List<BillFee> fees = selectedBillSession.getBill().getBillFees();
        if (fees.isEmpty()) {
            fees.addAll(channelSettleStateService.findFees(selectedBillSession.getBill()));
        }
        return fees;
    }

    private boolean errorCheckForSettleTenderedAmount() {
        if (settlePaymentMethod != PaymentMethod.Cash) {
            return false;
        }
        boolean tenderedRequired = configOptionApplicationController.getBooleanValueByKey("Allow Tenderd amount for channel booking");
        if (!tenderedRequired && !configOptionApplicationController.getBooleanValueByKey("Reject cash settlement of an on-call channel booking when the entered tendered amount is less than the net total", true)) {
            return false;
        }
        // Compare against the amount that the settle records as paid.
        String tenderedError = ChannelTenderedAmountRules.tenderedAmountError(strTenderedValue, getBillSession().getBill().getNetTotal(), tenderedRequired);
        if (tenderedError != null) {
            JsfUtil.addErrorMessage(tenderedError);
            return true;
        }
        return false;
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

            if (getBillSession().getBill().getNetTotal() > availableForPurchase) {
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
            if (toStaff.getCurrentCreditValue() + getBillSession().getBill().getNetTotal() > toStaff.getCreditLimitQualified()) {
                JsfUtil.addErrorMessage("No enough Credit.");
                return true;
            }
        }

        if (settlePaymentMethod == PaymentMethod.Staff_Welfare) {
            if (toStaff == null) {
                JsfUtil.addErrorMessage("Please select Staff Member under welfare.");
                return true;
            }
            if (Math.abs(toStaff.getAnnualWelfareUtilized()) + getBillSession().getBill().getNetTotal() > toStaff.getAnnualWelfareQualified()) {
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
            double differenceOfBillTotalAndPaymentValue = getSelectedBillSession().getBillItem().getBill().getNetTotal() - multiplePaymentMethodTotalValue;
            differenceOfBillTotalAndPaymentValue = Math.abs(differenceOfBillTotalAndPaymentValue);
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

        BillSession selected = getBillSession();
        if (!refundUnderLock(selected, false, () -> refund(selected.getBill(), selected.getBillItem(), selected.getBill().getBillFees(), selected))) {
            return;
        }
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

        BillSession selected = getBillSession();
        if (!refundUnderLock(selected, false, () -> refund(selected.getBill(), selected.getBillItem(), selected.getBill().getBillFees(), selected))) {
            return;
        }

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

        BillSession selected = getBillSession();
        if (!refundUnderLock(selected, true, () -> {
            refund1(selected.getPaidBillSession().getBill(), selected.getPaidBillSession().getBillItem(), selected.getBill().getBillFees(), selected.getPaidBillSession());
            refund(selected.getBill(), selected.getBillItem(), selected.getBill().getBillFees(), selected);
        })) {
            return;
        }
        commentR = null;
//        bookingController.fillBillSessions();
    }

    public void refund(Bill bill, BillItem billItem, List<BillFee> billFees, BillSession billSession) {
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
            Payment p = createPaymentForCancellationsAndRefunds(rb, refundPaymentMethod);
            BillSession rSession = refundBillSession(billSession, rb, rBilItm);

            billSession.setReferenceBillSession(rSession);
            billSessionFacade.edit(billSession);

            if (bill.getPaymentMethod() == PaymentMethod.Agent) {
                rb.setPaymentMethod(refundPaymentMethod);
                if (refundPaymentMethod == PaymentMethod.Agent) {
                    updateBallance(rb.getCreditCompany(), refundableTotal, HistoryType.ChannelBooking, rb, rBilItm, rSession, rSession.getBillItem().getAgentRefNo());
                }
            }

            bill.setRefunded(true);
            bill.setRefundedBill(rb);
            getBillFacade().edit(bill);

        } else {
            if (refundPaymentMethod == null) {
                refundPaymentMethod = bill.getPaidBill().getPaymentMethod();
            }
            RefundBill rb = (RefundBill) createRefundBill(bill);
            BillItem rBilItm = refundBillItems(billItem, rb);
            createReturnBillFee(billFees, rb, rBilItm);
            Payment p = createPaymentForCancellationsAndRefunds(rb, bill.getPaidBill().getPaymentMethod());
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

    public void calRefundTotal() {
        refundableTotal = 0;
        for (BillFee bf : selectedBillSession.getBill().getBillFees()) {
            if (bf.getTmpChangedValue() != null) {
                refundableTotal += bf.getTmpChangedValue();
            }
        }
    }

    public void copyValue(BillFee bf) {
        bf.setTmpChangedValue(bf.getFeeValue());
    }

    public void checkRefundTotal() {
        refundableTotal = 0;
        for (BillFee bf : selectedBillSession.getBill().getBillFees()) {
            if (bf.getTmpChangedValue() != null) {
                if (bf.getTmpChangedValue() > bf.getFeeValue()) {
                    bf.setTmpChangedValue(bf.getFeeValue());
                }
            }
        }

        calRefundTotal();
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
        return navigateToManageBooking(selectedBillSession);
    }

    public void calculateSelectedBillSessionTotal() {
        SessionInstance session = getSelectedSessionInstance() != null ? getSelectedSessionInstance() : getBillSession() != null ? getBillSession().getSessionInstance() : null;
        if (session == null) {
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

        System.out.println("feeTotalForSelectedBill = " + feeTotalForSelectedBill);
        feeNetTotalForSelectedBill = feeTotalForSelectedBill - feeDiscountForSelectedBill;
        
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
        if (settlePaymentMethod == null || settlePaymentMethod == PaymentMethod.OnCall) {
            settlePaymentMethod = settleMethodOrDefault(settlePaymentMethod, enumController.getPaymentMethodsForChannelSettling());
        }
        return settlePaymentMethod;
    }

    /**
     * Keeps the chosen method. With no choice (or On Call, which cannot settle):
     * Cash if the menu lists it, else the first listed method, else null.
     */
    static PaymentMethod settleMethodOrDefault(PaymentMethod chosen, List<PaymentMethod> listed) {
        if (chosen != null && chosen != PaymentMethod.OnCall) {
            return chosen;
        }
        if (listed == null || listed.isEmpty()) {
            return null;
        }
        return listed.contains(PaymentMethod.Cash) ? PaymentMethod.Cash : listed.get(0);
    }

    String currentViewId() {
        FacesContext fc = FacesContext.getCurrentInstance();
        return fc == null || fc.getViewRoot() == null ? null : fc.getViewRoot().getViewId();
    }

    /**
     * Reads the fees of the selected session and the added items, and calculates
     * the totals of a new booking with the method and scheme on the page.
     *
     * @return false when there is no session, so the net total is not known
     */
    private boolean calculateNewBookingTotals() {
        if (selectedSessionInstance == null || selectedSessionInstance.getOriginatingSession() == null) {
            return false;
        }
        fillFees();
        calculateSelectedBillSessionTotal();
        return feeNetTotalForSelectedBill != null;
    }

    /**
     * Two tabs of one login can hold the same bill, and one tab can change its
     * amount. Settle saves the amount of the bill, so it must be the amount
     * that this page shows.
     *
     * @param shownNetTotal the net total on this page, null when none is shown
     * @param netTotalToSave the net total that Settle saves as paid
     * @return the error message to show, or null when the amounts are the same
     */
    static String shownNetTotalError(Double shownNetTotal, double netTotalToSave) {
        if (shownNetTotal != null && Math.abs(shownNetTotal - netTotalToSave) <= 0.01) {
            return null;
        }
        return "The booking amount was changed. Open the booking again.";
    }

    private boolean isSettleTotalsNeeded() {
        String viewId = currentViewId();
        Bill bill = selectedBillSession == null ? null : selectedBillSession.getBill();
        if (!needsSettleTotals(viewId, bill) || bill.getId() == null) {
            return false;
        }
        // The transferred bill can be old: another page or user may have settled or cancelled the booking.
        // Same check as Settle, so no totals show for a booking that Settle refuses.
        Bill freshBill = getBillFacade().findWithoutCache(bill.getId());
        return BookingControllerViewScope.freshBookingSettleError(freshBill, bill) == null;
    }

    /**
     * This bean also opens on the booking pages and on By Date. The settle totals
     * are only for an unpaid credit booking on the By Month manage page.
     */
    static boolean needsSettleTotals(String viewId, Bill bill) {
        return MANAGE_BOOKING_VIEW_ID.equals(viewId) && isUnpaidCreditBooking(bill);
    }

    /**
     * Net total less the tendered amount, or 0 while the net total is not known,
     * so the tendered amount is never shown as change.
     */
    static double cashBalanceOf(Double netTotal, double tendered) {
        return netTotal == null ? 0.0 : netTotal - tendered;
    }

    static boolean isUnpaidCreditBooking(Bill bill) {
        return bill != null
                && bill.getBillType() != null
                && bill.getBillType().getParent() == BillType.ChannelOnCall.getParent()
                && bill.getPaidAmount() == 0
                && !bill.isCancelled();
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
        if (selectedBillSession.getBill().getBillType().getParent() == BillType.ChannelCreditFlow) {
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

//    @Override
    public void selectQuickOneFromQuickSearchPatient() {
        setPatient(patient);
        setPatientDetailsEditable(false);
        quickSearchPatientList = null;
        quickSearchPhoneNumber = null;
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

//    @Override
    public String getQuickSearchPhoneNumber() {
        return quickSearchPhoneNumber;
    }

//    @Override
    public void setQuickSearchPhoneNumber(String quickSearchPhoneNumber) {
        if (!java.util.Objects.equals(this.quickSearchPhoneNumber, quickSearchPhoneNumber)) {
            quickSearchNumberFromSearch = false;
        }
        this.quickSearchPhoneNumber = quickSearchPhoneNumber;
    }

//    @Override
    public void quickSearchPatientLongPhoneNumber() {
        Patient patientSearched = null;
        String j;
        Map m = new HashMap();
        j = "select p from Patient p where p.retired=false and (p.patientPhoneNumber=:pp or p.patientMobileNumber=:pp)";
        Long searchedPhoneNumber = CommonFunctions.removeSpecialCharsInPhonenumber(quickSearchPhoneNumber);
        m.put("pp", searchedPhoneNumber);
        quickSearchPatientList = patientFacade.findByJpql(j, m);
        if (quickSearchPatientList == null) {
            JsfUtil.addErrorMessage("No Patient found !");
            setPatientDetailsEditable(true);
            setPatient(null);
            getPatient().setPhoneNumberStringTransient(quickSearchPhoneNumber);
            getPatient().setMobileNumberStringTransient(quickSearchPhoneNumber);
            setPatientDetailsEditable(true);
            quickSearchNumberPatient = getPatient();
            quickSearchNumberFromSearch = true;
            return;
        } else if (quickSearchPatientList.isEmpty()) {
            JsfUtil.addErrorMessage("No Patient found !");
            setPatient(null);
            getPatient().setPhoneNumberStringTransient(quickSearchPhoneNumber);
            getPatient().setMobileNumberStringTransient(quickSearchPhoneNumber);
            setPatientDetailsEditable(true);
            quickSearchNumberPatient = getPatient();
            quickSearchNumberFromSearch = true;
            return;
        } else if (quickSearchPatientList.size() == 1) {
            patientSearched = quickSearchPatientList.get(0);
            setPatient(patientSearched);
            setPatientDetailsEditable(false);
            quickSearchPatientList = null;
            quickSearchPhoneNumber = null;
        } else {
            setPatient(null);
            patientSearched = null;
            quickSearchNumberPatient = getPatient();
            quickSearchNumberFromSearch = true;
            setPatientDetailsEditable(false);
            JsfUtil.addErrorMessage("Pleace Select Patient");
        }
    }

//    @Override
    public void quickSearchNewPatient() {
        quickSearchPatientList = null;
        Patient before = getPatient();
        if (quickSearchNumberFromSearch && (before != quickSearchNumberPatient || before.getId() != null)) {
            quickSearchPhoneNumber = null;
        }
        setPatient(new Patient());
        setPatientDetailsEditable(true);
        if (quickSearchPhoneNumber != null) {
            getPatient().setPhoneNumberStringTransient(quickSearchPhoneNumber);
            getPatient().setMobileNumberStringTransient(quickSearchPhoneNumber);
            quickSearchNumberPatient = getPatient();
            quickSearchNumberFromSearch = true;
        }
    }

//    @Override
    public List<Patient> getQuickSearchPatientList() {
        return quickSearchPatientList;
    }

//    @Override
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

    public double getCashBalance() {
        cashBalance = cashBalanceOf(feeNetTotalForSelectedBill, cashPaid);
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

    public boolean checkItemIsSessionInstance(BillItem bi) {
        if (bi.getItem() != null) {
            if (bi.getItem() instanceof ServiceSession) {
                return true;
            }
        }
        return false;
    }

    public void markAsForeigner() {
        setForiegn(true);
        calculateSelectedBillSessionTotal();
    }

    public void markAsLocal() {
        setForiegn(false);
        calculateSelectedBillSessionTotal();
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
    }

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
    public boolean isSelectedBillACancellationBill() {
        return selectedBillSession != null && com.divudi.core.util.CancellationBillCheck.isCancellationBill(selectedBillSession.getBill());
    }

}
