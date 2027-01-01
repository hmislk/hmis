package com.divudi.bean.cashTransaction;

import com.divudi.bean.channel.analytics.ReportTemplateController;
import com.divudi.bean.common.PageMetadataRegistry;
import java.util.HashMap;
import com.divudi.bean.common.BillController;
import com.divudi.bean.common.BillSearch;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SearchController;
import com.divudi.bean.common.AuditEventController;
import com.divudi.bean.common.NotificationController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.OptionScope;
import com.divudi.core.data.admin.ConfigOptionInfo;
import com.divudi.core.data.admin.PageMetadata;
import com.divudi.core.data.admin.PrivilegeInfo;
import javax.annotation.PostConstruct;
import com.divudi.core.data.*;
import com.divudi.core.entity.AuditEvent;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.Request;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.analytics.ReportTemplateType;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.core.entity.BillComponent;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Category;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.PaymentHandoverItem;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.cashTransaction.CashBook;
import com.divudi.core.entity.cashTransaction.CashBookEntry;
import com.divudi.core.entity.cashTransaction.DenominationTransaction;
import com.divudi.core.entity.cashTransaction.DetailedFinancialBill;
import com.divudi.core.entity.cashTransaction.Drawer;
import com.divudi.core.facade.BillComponentFacade;
import com.divudi.core.entity.cashTransaction.DrawerEntry;
import com.divudi.core.facade.DrawerFacade;
import com.divudi.core.facade.DrawerEntryFacade;
import com.divudi.core.facade.PaymentHandoverItemFacade;
import com.divudi.core.facade.PaymentMethodValueFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.service.BillService;
import com.divudi.service.PaymentSettlementService;
import javax.inject.Named;
import javax.enterprise.context.SessionScoped;
import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.ejb.EJB;
import javax.faces.event.AjaxBehaviorEvent;
import javax.faces.context.FacesContext;
import javax.inject.Inject;
import javax.persistence.TemporalType;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 *
 * @author Dr M H B Ariyaratne <buddhika.ari at gmail.com>
 */
@Named
@SessionScoped
public class FinancialTransactionController implements Serializable {

    // <editor-fold defaultstate="collapsed" desc="EJBs">
    @EJB
    private PaymentSettlementService paymentSettlementService;
    @EJB
    private BillFacade billFacade;
    @EJB
    private PaymentFacade paymentFacade;
    @EJB
    private BillComponentFacade billComponentFacade;
    @EJB
    private PaymentMethodValueFacade paymentMethodValueFacade;
    @EJB
    BillNumberGenerator billNumberGenerator;
    @EJB
    DrawerFacade drawerFacade;
    @EJB
    DrawerEntryFacade drawerEntryFacade;
    @EJB
    BillService billService;
    @EJB
    PaymentHandoverItemFacade paymentHandoverItemFacade;
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Controllers">
    @Inject
    private SessionController sessionController;
    @Inject
    private CashBookEntryController cashBookEntryController;
    @Inject
    CashBookController cashBookController;
    @Inject
    private ReportTemplateController reportTemplateController;
    @Inject
    private BillController billController;
    @Inject
    private PaymentController paymentController;
    @Inject
    PaymentHandoverItemController paymentHandoverItemController;
    @Inject
    private SearchController searchController;
    @Inject
    private BillSearch billSearch;
    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    DetailedFinancialBillController detailedFinancialBillController;
    @Inject
    private DenominationTransactionController denominationTransactionController;
    @Inject
    private DrawerController drawerController;
    @Inject
    PageMetadataRegistry pageMetadataRegistry;
    @Inject
    AuditEventController auditEventController;
    @Inject
    private NotificationController notificationController;
    @Inject
    private WebUserController webUserController;
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Class Variables">
    private Bill currentBill;
    private DetailedFinancialBill currentDetailedFinancialBill;
    private List<BillComponent> currentBillComponents;
    private ReportTemplateType reportTemplateType;
    private ReportTemplateRowBundle reportTemplateRowBundle;
    private ReportTemplateRowBundle opdServiceBundle;
    private ReportTemplateRowBundle channellingBundle;
    private ReportTemplateRowBundle opdDocPayment;
    private ReportTemplateRowBundle channellingDocPayment;
    private boolean handoverValuesCreated = false;
    private boolean shortageSubmitting = false;
    private boolean settlementSubmitting = false;
    private boolean handoverSubmitting = false;
    private double shortageSettledSoFar;
    private double shortageOutstanding;

    private ReportTemplateRowBundle opdBilled;
    private ReportTemplateRowBundle opdReturns;
    private ReportTemplateRowBundle opdBundle;
    private ReportTemplateRowBundle channellingBilled;
    private ReportTemplateRowBundle channellingReturns;
    private ReportTemplateRowBundle pharmacyBilld;
    private ReportTemplateRowBundle pharmacyReturned;

    private ReportTemplateRowBundle channellingOnsite;
    private ReportTemplateRowBundle channellingAgent;
    private ReportTemplateRowBundle channellingOnline;
    private ReportTemplateRowBundle opdByDepartment;

    private List<ReportTemplateRowBundle> shiftEndBundles;

    private Payment currentPayment;
    private PaymentMethodData paymentMethodData;
    private Payment removingPayment;
    private List<Payment> currentBillPayments;
    private List<Bill> currentBills;
    private List<Bill> shiaftStartBills;
    private List<Bill> fundTransferBillsToReceive;
    private List<Bill> handovertBillsToReceive;
    private List<Bill> fundBillsForClosureBills;
    private Bill selectedBill;
    private Bill nonClosedShiftStartFundBill;

    private ReportTemplateRowBundle refundBundle;
    private ReportTemplateRowBundle cancelledBundle;

    private List<Payment> paymentsFromShiftSratToNow;
    private List<Payment> cardPaymentsFromShiftSratToNow;
    private List<Payment> chequeFromShiftSratToNow;
    private List<Payment> paymentsSelected;
    private List<Payment> recievedBIllPayments;
    private List<Bill> allBillsShiftStartToNow;

    private ReportTemplateRowBundle chequeTransactionPaymentBundle;
    private ReportTemplateRowBundle cardTransactionPaymentBundle;

    private ReportTemplateRowBundle bundle;
    private ReportTemplateRowBundle selectedBundle;
    private PaymentMethod selectedPaymentMethod;
    private double handoverAcceptSelectTotalValue;
    private double handoverAcceptSelectSelectedTotal;

    private Boolean patientDepositsAreConsideredInHandingover;

    @Deprecated
    private PaymentMethodValues paymentMethodValues;
    private AtomicBillTypeTotals atomicBillTypeTotalsByBills;
    private AtomicBillTypeTotals atomicBillTypeTotalsByPayments;
    private FinancialReport financialReportByBills;
    private FinancialReport financialReportByPayments;
    //Billed Totals
    private double totalOpdBillValue;
    private double totalPharmecyBillValue;
    private double totalChannelBillValue;
    private double totalCcBillValue;
    private double totalProfessionalPaymentBillValue;

    //Cancelled Totals
    private double totalOpdBillCanceledValue;
    private double totalPharmecyBillCanceledValue;
    private double totalChannelBillCancelledValue;
    private double totalCcBillCanceledValue;
    private double totalProfessionalPaymentBillCancelledValue;

    //Refund Totals
    private double totalOpdBillRefundValue;
    private double totalPharmacyBillRefundValue;
    private double totalChannelBillRefundValue;
    private double totalCcBillRefundValue;

    //Totals
    private double totalBillRefundValue;
    private double totalBillCancelledValue;
    private double totalBilledBillValue;

    private double totalShiftStartValue;
    private double totalBalanceTransfer;
    private double totalTransferRecive;

    private double totalFunds;
    private double shiftEndTotalValue;
    private double shiftEndRefundBillValue;
    private double shiftEndCanceledBillValue;
    private double totalWithdrawals;
    private double totalDeposits;

    private double Deductions;
    private double additions;

    private int fundTransferBillsToReceiveCount;
    private int handoverBillsToReceiveCount;
    private Date fromDate;
    private Date toDate;
    private Date cashbookDate;
    private Department cashbookDepartment;
    private List<Date> cashbookDates;
    private List<BillItem> billItems;
    private BillItem removingBillItem;
    private List<Department> cashbookDepartments;
    private List<com.divudi.core.data.PaymentMethodValue> handingOverPaymentMethodValues;

    private ReportTemplateRowBundle paymentSummaryBundle;

    private Department department;
    private WebUser user;
    private WebUser toUser;
    private Staff fromStaff;
    private Staff toStaff;
    private Department forDepartment;
    private Department toDepartment;
    private Date forDate;

    private int tabIndex;

    private Drawer loggedUserDrawer;

    private List<DenominationTransaction> denominationTransactions;
    private DenominationTransaction dt;
    private double totalCashFund;

    private List<DenominationTransaction> fundTransferDenominationTransactions;
    private double fundTransferDenominationTotal;

    boolean floatTransferStarted = false;

    private List<Payment> fundTransferAvailablePayments;
    private List<Payment> depositableNonCashPayments;
    private CashBook depositCashBook;
    private CashBook withdrawalCashBook;

    // Shortage Bill Cancellation Properties
    private String shortageCancellationComment;
    private boolean shortageCancellationSubmitting = false;

    // Float Out Cancellation Properties
    private List<Bill> myFundTransferBillsOut;
    private Bill fundTransferBillToCancel;
    private Bill fundTransferCancellationBill;
    private String fundTransferCancellationReason;
    private Bill fundTransferBillToDecline;
    private String fundTransferDeclineReason;
    private Date myFloatOutsFromDate;
    private Date myFloatOutsToDate;
    private List<Bill> myFundTransferBillsIn;
    private Date myFloatInsFromDate;
    private Date myFloatInsToDate;

    // Float Transfer Request Properties
    private List<Bill> myFundTransferRequestsOut;
    private List<Bill> fundTransferRequestsForMe;
    private int fundTransferRequestsForMeCount;
    private Bill selectedFundTransferRequest;
    private Date myFloatRequestsFromDate;
    private Date myFloatRequestsToDate;
    boolean floatRequestStarted = false;
    // Cache for accepted-status per request bill ID — keyed by bill ID, populated in fillMyFundTransferRequests()
    private Map<Long, Boolean> floatRequestAcceptedCache = new HashMap<>();

    // Float Transfer Report Properties
    private List<Bill> fundTransferReportBills;
    private List<Bill> fundTransferRequestReportBills;

    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="Constructors">
    public FinancialTransactionController() {
    }

    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="Navigational Methods">
    public String navigateToFinancialTransactionIndex() {
        resetClassVariables();
        fillFundTransferBillsForMeToReceive();
        fillFundTransferRequestsForMe();
        return "/cashier/index?faces-redirect=true";
    }

    public String navigateToPaymentManagement() {
        if (sessionController.getPaymentManagementAfterShiftStart()) {
            findNonClosedShiftStartFundBillIsAvailable();
            if (getNonClosedShiftStartFundBill() != null) {
                return "/payments/pay_index?faces-redirect=true";
            } else {
                JsfUtil.addStartShiftFirstMessageForRedirect();
                return "/cashier/index?faces-redirect=true";
            }
        } else {
            return "/payments/pay_index?faces-redirect=true";
        }
    }

    /**
     * Page-level shift guard. Call from f:event type="preRenderView" on any
     * financial transaction page. When the config is enabled and no active
     * shift bill exists for the current user, shows an error and redirects to
     * the cashier index. Safe to call on every page load — does nothing when
     * the config is disabled.
     */
    public void redirectIfShiftNotStarted() {
        if (!sessionController.getPaymentManagementAfterShiftStart()) {
            return;
        }
        FacesContext fc = FacesContext.getCurrentInstance();
        // Skip the check on postbacks — the shift was already verified on initial load
        if (fc.isPostback()) {
            return;
        }
        findNonClosedShiftStartFundBillIsAvailable();
        if (nonClosedShiftStartFundBill != null) {
            return;
        }
        try {
            // Preserve the error message across the redirect
            JsfUtil.addStartShiftFirstMessageForRedirect();
            fc.getExternalContext().redirect(
                    fc.getExternalContext().getRequestContextPath() + "/faces/cashier/index.xhtml");
        } catch (java.io.IOException e) {
            // redirect failed — nothing further we can do at render time
        }
    }

    public String navigateToNewIncomeBill() {
        resetClassVariables();
        currentBill = new Bill();
        currentBill.setBillType(BillType.SUPPLEMENTARY_INCOME);
        currentBill.setBillTypeAtomic(BillTypeAtomic.SUPPLEMENTARY_INCOME);
        return "/cashier/income_bill?faces-redirect=true";
    }

    public String navigateToNewExpenseBill() {
        resetClassVariables();
        currentBill = new Bill();
        currentBill.setBillType(BillType.OPERATIONAL_EXPENSES);
        currentBill.setBillTypeAtomic(BillTypeAtomic.OPERATIONAL_EXPENSES);
        fillFundTransferBillsForMeToReceive();
        return "/cashier/expense_bill?faces-redirect=true";
    }

    public String navigateToTraceIncomeExpenseBills() {
        resetClassVariables();
        fillFundTransferBillsForMeToReceive();
        return "/cashier/trace_income_expenses?faces-redirect=true";
    }

    public String navigateToMyDrawer() {
        loggedUserDrawer = null;
        return "/cashier/my_drawer?faces-redirect=true";
    }

    public String navigateToCreateNewInitialFundBill() {
        resetClassVariables();
        prepareToAddNewInitialFundBill();
        return "/cashier/initial_fund_bill?faces-redirect=true";
    }

    // Method to calculate duration between two Date objects
    public String calculateDuration(Date startDate, Date endDate) {
        if (startDate == null || endDate == null) {
            return "N/A";
        }

        LocalDateTime startDateTime = convertToLocalDateTime(startDate);
        LocalDateTime endDateTime = convertToLocalDateTime(endDate);

        Duration duration = Duration.between(startDateTime, endDateTime);
        long hours = duration.toHours();
        long minutes = duration.minusHours(hours).toMinutes();

        return String.format("%d hours, %d minutes", hours, minutes);
    }

    // Helper method to convert Date to LocalDateTime
    private LocalDateTime convertToLocalDateTime(Date date) {
        return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
    }

    public ReportTemplateRowBundle addChannellingByCategories(
            ReportTemplateType type,
            List<BillTypeAtomic> btas,
            Date paramDate,
            Date paramFromDate,
            Date paramToDate,
            Institution paramInstitution,
            Department paramDepartment,
            Institution paramFromInstitution,
            Department paramFromDepartment,
            Institution paramToInstitution,
            Department paramToDepartment,
            WebUser paramUser,
            Institution paramCreditCompany,
            Long paramStartId,
            Long paramEndId) {

        ReportTemplateRowBundle bundle;
        List<BillTypeAtomic> inBts = BillTypeAtomic.findByServiceTypeAndFinanceType(ServiceType.CHANNELLING, BillFinanceType.CASH_IN);
        List<BillTypeAtomic> outBts = BillTypeAtomic.findByServiceTypeAndFinanceType(ServiceType.CHANNELLING, BillFinanceType.CASH_OUT);

        ReportTemplateRowBundle ins = reportTemplateController.generateReport(
                type,
                inBts,
                paramDate,
                paramFromDate,
                paramToDate,
                paramInstitution,
                paramDepartment,
                paramFromInstitution,
                paramFromDepartment,
                paramToInstitution,
                paramToDepartment,
                paramUser,
                paramCreditCompany,
                paramStartId,
                paramEndId);

        ReportTemplateRowBundle outs = reportTemplateController.generateReport(
                type,
                outBts,
                paramDate,
                paramFromDate,
                paramToDate,
                paramInstitution,
                paramDepartment,
                paramFromInstitution,
                paramFromDepartment,
                paramToInstitution,
                paramToDepartment,
                paramUser,
                paramCreditCompany,
                paramStartId,
                paramEndId);

        bundle = combineBundlesByCategory(ins, outs);

        return bundle;
    }

    public ReportTemplateRowBundle addProfessionalPayments(
            ReportTemplateType type,
            List<BillTypeAtomic> btas,
            Date paramDate,
            Date paramFromDate,
            Date paramToDate,
            Institution paramInstitution,
            Department paramDepartment,
            Institution paramFromInstitution,
            Department paramFromDepartment,
            Institution paramToInstitution,
            Department paramToDepartment,
            WebUser paramUser,
            Institution paramCreditCompany,
            Long paramStartId,
            Long paramEndId) {

        ReportTemplateRowBundle bundle;
        List<BillTypeAtomic> inBts = BillTypeAtomic.findByCountedServiceType(CountedServiceType.CHANNELLING_PROFESSIONAL_PAYMENT);
        inBts.addAll(BillTypeAtomic.findByCountedServiceType(CountedServiceType.OPD_PROFESSIONAL_PAYMENT));
        List<BillTypeAtomic> outBts = BillTypeAtomic.findByCountedServiceType(CountedServiceType.CHANNELLING_PROFESSIONAL_PAYMENT_RETURN);
        outBts.addAll(BillTypeAtomic.findByCountedServiceType(CountedServiceType.OPD_PROFESSIONAL_PAYMENT_RETURN));

        ReportTemplateRowBundle ins = reportTemplateController.generateReport(
                type,
                inBts,
                paramDate,
                paramFromDate,
                paramToDate,
                paramInstitution,
                paramDepartment,
                paramFromInstitution,
                paramFromDepartment,
                paramToInstitution,
                paramToDepartment,
                paramUser,
                paramCreditCompany,
                paramStartId,
                paramEndId);

        ReportTemplateRowBundle outs = reportTemplateController.generateReport(
                type,
                outBts,
                paramDate,
                paramFromDate,
                paramToDate,
                paramInstitution,
                paramDepartment,
                paramFromInstitution,
                paramFromDepartment,
                paramToInstitution,
                paramToDepartment,
                paramUser,
                paramCreditCompany,
                paramStartId,
                paramEndId);

        bundle = combineBundlesByBillTypeAtomic(ins, outs);

        return bundle;
    }

    public ReportTemplateRowBundle addOpdByDepartments(
            ReportTemplateType type,
            List<BillTypeAtomic> btas,
            Date paramDate,
            Date paramFromDate,
            Date paramToDate,
            Institution paramInstitution,
            Department paramDepartment,
            Institution paramFromInstitution,
            Department paramFromDepartment,
            Institution paramToInstitution,
            Department paramToDepartment,
            WebUser paramUser,
            Institution paramCreditCompany,
            Long paramStartId,
            Long paramEndId) {

        ReportTemplateRowBundle bundle;
        List<BillTypeAtomic> inBts = BillTypeAtomic.findByCountedServiceType(CountedServiceType.OPD_IN);
        List<BillTypeAtomic> outBts = BillTypeAtomic.findByCountedServiceType(CountedServiceType.OPD_OUT);

        ReportTemplateRowBundle ins = reportTemplateController.generateReport(
                type,
                inBts,
                paramDate,
                paramFromDate,
                paramToDate,
                paramInstitution,
                paramDepartment,
                paramFromInstitution,
                paramFromDepartment,
                paramToInstitution,
                paramToDepartment,
                paramUser,
                paramCreditCompany,
                paramStartId,
                paramEndId);

        ReportTemplateRowBundle outs = reportTemplateController.generateReport(
                type,
                outBts,
                paramDate,
                paramFromDate,
                paramToDate,
                paramInstitution,
                paramDepartment,
                paramFromInstitution,
                paramFromDepartment,
                paramToInstitution,
                paramToDepartment,
                paramUser,
                paramCreditCompany,
                paramStartId,
                paramEndId);

        bundle = combineBundlesByItemDepartment(ins, outs);

        return bundle;
    }

    public String navigateToMyServiceDepartmentRevenueReportByPeriod() {
        return "/cashier/my_service_department_revenue_report_by_period?faces-redirect=true";
    }

    public void processMyServiceDepartmentRevenueReportByPeriod() {
        List<BillTypeAtomic> btas = null;
        Date paramDate = null;
        Date paramFromDate = fromDate;
        Date paramToDate = toDate;
        Institution paramInstitution = null;
        Department paramDepartment = null;
        Institution paramFromInstitution = null;
        Department paramFromDepartment = null;
        Institution paramToInstitution = null;
        Department paramToDepartment = null;
        WebUser paramUser = sessionController.getLoggedUser();
        Institution paramCreditCompany = null;
        Long paramStartId = null;
        Long paramEndId = null;

        // Calls the new overloaded method with all parameters for backward compatibility
        processShiftEndReport(btas, paramDate, paramFromDate, paramToDate, paramInstitution, paramDepartment,
                paramFromInstitution, paramFromDepartment, paramToInstitution, paramToDepartment,
                paramUser, paramCreditCompany, paramStartId, paramEndId);
    }

    // Original method for backwards compatibility
    public void processShiftEndReport() {
        List<BillTypeAtomic> btas = null;
        Date paramDate = null;
        Date paramFromDate = null;
        Date paramToDate = null;
        Institution paramInstitution = null;
        Department paramDepartment = null;
        Institution paramFromInstitution = null;
        Department paramFromDepartment = null;
        Institution paramToInstitution = null;
        Department paramToDepartment = null;
        WebUser paramUser = nonClosedShiftStartFundBill.getCreater();
        Institution paramCreditCompany = null;
        Long paramStartId = nonClosedShiftStartFundBill.getId();
        Long paramEndId = (nonClosedShiftStartFundBill.getReferenceBill() != null) ? nonClosedShiftStartFundBill.getReferenceBill().getId() : null;

        // Calls the new overloaded method with all parameters for backward compatibility
        processShiftEndReport(btas, paramDate, paramFromDate, paramToDate, paramInstitution, paramDepartment,
                paramFromInstitution, paramFromDepartment, paramToInstitution, paramToDepartment,
                paramUser, paramCreditCompany, paramStartId, paramEndId);
    }

// Overloaded method with all parameters
    public void processShiftEndReport(
            List<BillTypeAtomic> btas,
            Date paramDate,
            Date paramFromDate,
            Date paramToDate,
            Institution paramInstitution,
            Department paramDepartment,
            Institution paramFromInstitution,
            Department paramFromDepartment,
            Institution paramToInstitution,
            Department paramToDepartment,
            WebUser paramUser,
            Institution paramCreditCompany,
            Long paramStartId,
            Long paramEndId) {

        shiftEndBundles = new ArrayList<>();
        ReportTemplateType channelingType = ReportTemplateType.ITEM_CATEGORY_SUMMARY_BY_BILL;
        ReportTemplateType opdType = ReportTemplateType.ITEM_DEPARTMENT_SUMMARY_BY_BILL_ITEM;
        ReportTemplateType paymentsType = ReportTemplateType.BILL_TYPE_ATOMIC_SUMMARY_USING_BILLS;

        // Create report bundles by calling helper methods
        ReportTemplateRowBundle tmpChannellingBundle = addChannellingByCategories(
                channelingType, btas, paramDate, paramFromDate, paramToDate, paramInstitution,
                paramDepartment, paramFromInstitution, paramFromDepartment, paramToInstitution,
                paramToDepartment, paramUser, paramCreditCompany, paramStartId, paramEndId);

        ReportTemplateRowBundle tmpOpdBundle = addOpdByDepartments(
                opdType, btas, paramDate, paramFromDate, paramToDate, paramInstitution,
                paramDepartment, paramFromInstitution, paramFromDepartment, paramToInstitution,
                paramToDepartment, paramUser, paramCreditCompany, paramStartId, paramEndId);

        ReportTemplateRowBundle tmpPaymentBundle = addProfessionalPayments(
                paymentsType, btas, paramDate, paramFromDate, paramToDate, paramInstitution,
                paramDepartment, paramFromInstitution, paramFromDepartment, paramToInstitution,
                paramToDepartment, paramUser, paramCreditCompany, paramStartId, paramEndId);

        // Set names for each bundle
        tmpChannellingBundle.setName("Channelling");
        tmpOpdBundle.setName("OPD");
        tmpPaymentBundle.setName("Payments");

        // Add to shiftEndBundles list
        shiftEndBundles.add(tmpChannellingBundle);
        shiftEndBundles.add(tmpOpdBundle);
        shiftEndBundles.add(tmpPaymentBundle);
    }

    public String navigateToDayEndReport() {
        return "/cashier/day_end_report?faces-redirect=true";
    }

    public void processDayEndReport() {
        List<BillTypeAtomic> channellingOnlineBooking = new ArrayList<>();
        channellingOnlineBooking.add(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT_ONLINE);
        channellingOnline = reportTemplateController.generateReport(
                ReportTemplateType.BILL_NET_TOTAL,
                channellingOnlineBooking,
                null,
                fromDate,
                toDate,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);

        Institution agent = new Institution();
        channellingAgent = reportTemplateController.generateReport(
                ReportTemplateType.BILL_NET_TOTAL,
                BillTypeAtomic.findByServiceTypeAndFinanceType(ServiceType.CHANNELLING, BillFinanceType.CASH_IN),
                null,
                fromDate,
                toDate,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);

        agent.setId(1l);
        channellingBilled = reportTemplateController.generateReport(
                ReportTemplateType.BILL_NET_TOTAL,
                BillTypeAtomic.findByServiceTypeAndFinanceType(ServiceType.CHANNELLING, BillFinanceType.CASH_IN),
                null,
                fromDate,
                toDate,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);

        opdByDepartment = reportTemplateController.generateReport(
                ReportTemplateType.ITEM_DEPARTMENT_SUMMARY_BY_BILL_ITEM,
                BillTypeAtomic.findByServiceTypeAndFinanceType(ServiceType.OPD, BillFinanceType.CASH_IN),
                null,
                fromDate,
                toDate,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);
        channellingReturns = reportTemplateController.generateReport(
                ReportTemplateType.BILL_NET_TOTAL,
                BillTypeAtomic.findByServiceTypeAndFinanceType(ServiceType.CHANNELLING, BillFinanceType.CASH_OUT),
                null,
                fromDate,
                toDate,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);
        opdBilled = reportTemplateController.generateReport(
                ReportTemplateType.BILL_NET_TOTAL,
                BillTypeAtomic.findByServiceTypeAndFinanceType(ServiceType.OPD, BillFinanceType.CASH_IN),
                null,
                fromDate,
                toDate,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);
        opdReturns = reportTemplateController.generateReport(
                ReportTemplateType.BILL_NET_TOTAL,
                BillTypeAtomic.findByServiceTypeAndFinanceType(ServiceType.OPD, BillFinanceType.CASH_OUT),
                null,
                fromDate,
                toDate,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);
        channellingDocPayment = reportTemplateController.generateReport(
                ReportTemplateType.BILL_NET_TOTAL,
                BillTypeAtomic.findBillTypeAtomic(ServiceType.CHANNELLING, BillCategory.PAYMENTS),
                null,
                fromDate,
                toDate,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);
        opdDocPayment = reportTemplateController.generateReport(
                ReportTemplateType.BILL_NET_TOTAL,
                BillTypeAtomic.findBillTypeAtomic(ServiceType.OPD, BillCategory.PAYMENTS),
                null,
                fromDate,
                toDate,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);

        fillPayments(fromDate, toDate, null);
    }

    private ReportTemplateRowBundle combineBundlesByItem(ReportTemplateRowBundle inBundle, ReportTemplateRowBundle outBundle) {
        ReportTemplateRowBundle temOutBundle = new ReportTemplateRowBundle();
        Map<Item, ReportTemplateRow> combinedRows = new HashMap<>();

        if (inBundle != null && inBundle.getReportTemplateRows() != null) {
            for (ReportTemplateRow inRow : inBundle.getReportTemplateRows()) {
                if (inRow != null) {
                    Item item = inRow.getItem();
                    if (item != null) {
                        if (!combinedRows.containsKey(item)) {
                            combinedRows.put(item, new ReportTemplateRow(item));
                        }
                        ReportTemplateRow combinedRow = combinedRows.get(item);
                        combinedRow.setRowCountIn((combinedRow.getRowCountIn() != null ? combinedRow.getRowCountIn() : 0L) + (inRow.getRowCount() != null ? inRow.getRowCount() : 0L));
                        combinedRow.setRowValueIn((combinedRow.getRowValueIn() != null ? combinedRow.getRowValueIn() : 0.0) + (inRow.getRowValue() != null ? inRow.getRowValue() : 0.0));
                    }
                }
            }
        }

        if (outBundle != null && outBundle.getReportTemplateRows() != null) {
            for (ReportTemplateRow outRow : outBundle.getReportTemplateRows()) {
                if (outRow != null) {
                    Item item = outRow.getItem();
                    if (item != null) {
                        if (!combinedRows.containsKey(item)) {
                            combinedRows.put(item, new ReportTemplateRow(item));
                        }
                        ReportTemplateRow combinedRow = combinedRows.get(item);
                        combinedRow.setRowCountOut((combinedRow.getRowCountOut() != null ? combinedRow.getRowCountOut() : 0L) + (outRow.getRowCount() != null ? outRow.getRowCount() : 0L));
                        combinedRow.setRowValueOut((combinedRow.getRowValueOut() != null ? combinedRow.getRowValueOut() : 0.0) + (outRow.getRowValue() != null ? outRow.getRowValue() : 0.0));
                    }
                }
            }
        }

        long totalInCount = 0;
        long totalOutCount = 0;
        double totalInValue = 0.0;
        double totalOutValue = 0.0;

        for (ReportTemplateRow row : combinedRows.values()) {
            row.setRowCount((row.getRowCountIn() != null ? row.getRowCountIn() : 0L) + (row.getRowCountOut() != null ? row.getRowCountOut() : 0L));
            row.setRowValue((row.getRowValueIn() != null ? row.getRowValueIn() : 0.0) + (row.getRowValueOut() != null ? row.getRowValueOut() : 0.0));
            temOutBundle.getReportTemplateRows().add(row);

            totalInCount += (row.getRowCountIn() != null ? row.getRowCountIn() : 0L);
            totalOutCount += (row.getRowCountOut() != null ? row.getRowCountOut() : 0L);
            totalInValue += (row.getRowValueIn() != null ? row.getRowValueIn() : 0.0);
            totalOutValue += (row.getRowValueOut() != null ? row.getRowValueOut() : 0.0);
        }

        temOutBundle.setCountIn(totalInCount);
        temOutBundle.setCountOut(totalOutCount);
        temOutBundle.setCount(totalInCount + totalOutCount);
        temOutBundle.setTotalIn(totalInValue);
        temOutBundle.setTotalOut(totalOutValue);
        temOutBundle.setTotal(totalInValue + totalOutValue);

        return temOutBundle;
    }

    private ReportTemplateRowBundle combineBundlesByCategory(ReportTemplateRowBundle inBundle, ReportTemplateRowBundle outBundle) {
        ReportTemplateRowBundle temOutBundle = new ReportTemplateRowBundle();
        Map<Category, ReportTemplateRow> combinedRows = new HashMap<>();

        if (inBundle != null && inBundle.getReportTemplateRows() != null) {
            for (ReportTemplateRow inRow : inBundle.getReportTemplateRows()) {
                if (inRow != null) {
                    Category c = inRow.getCategory();
                    if (c != null) {
                        if (!combinedRows.containsKey(c)) {
                            combinedRows.put(c, new ReportTemplateRow(c));
                        }
                        ReportTemplateRow combinedRow = combinedRows.get(c);
                        combinedRow.setRowCountIn((combinedRow.getRowCountIn() != null ? combinedRow.getRowCountIn() : 0L) + (inRow.getRowCount() != null ? inRow.getRowCount() : 0L));
                        combinedRow.setRowValueIn((combinedRow.getRowValueIn() != null ? combinedRow.getRowValueIn() : 0.0) + (inRow.getRowValue() != null ? inRow.getRowValue() : 0.0));
                    }
                }
            }
        }

        if (outBundle != null && outBundle.getReportTemplateRows() != null) {
            for (ReportTemplateRow outRow : outBundle.getReportTemplateRows()) {
                if (outRow != null) {
                    Category c = outRow.getCategory();
                    if (c != null) {
                        if (!combinedRows.containsKey(c)) {
                            combinedRows.put(c, new ReportTemplateRow(c));
                        }
                        ReportTemplateRow combinedRow = combinedRows.get(c);
                        combinedRow.setRowCountOut((combinedRow.getRowCountOut() != null ? combinedRow.getRowCountOut() : 0L) + (outRow.getRowCount() != null ? outRow.getRowCount() : 0L));
                        combinedRow.setRowValueOut((combinedRow.getRowValueOut() != null ? combinedRow.getRowValueOut() : 0.0) + (outRow.getRowValue() != null ? outRow.getRowValue() : 0.0));
                    }
                }
            }
        }

        long totalInCount = 0;
        long totalOutCount = 0;
        double totalInValue = 0.0;
        double totalOutValue = 0.0;

        for (ReportTemplateRow row : combinedRows.values()) {
            row.setRowCount((row.getRowCountIn() != null ? row.getRowCountIn() : 0L) + (row.getRowCountOut() != null ? row.getRowCountOut() : 0L));
            row.setRowValue((row.getRowValueIn() != null ? row.getRowValueIn() : 0.0) + (row.getRowValueOut() != null ? row.getRowValueOut() : 0.0));
            temOutBundle.getReportTemplateRows().add(row);

            totalInCount += (row.getRowCountIn() != null ? row.getRowCountIn() : 0L);
            totalOutCount += (row.getRowCountOut() != null ? row.getRowCountOut() : 0L);
            totalInValue += (row.getRowValueIn() != null ? row.getRowValueIn() : 0.0);
            totalOutValue += (row.getRowValueOut() != null ? row.getRowValueOut() : 0.0);
        }

        temOutBundle.setCountIn(totalInCount);
        temOutBundle.setCountOut(totalOutCount);
        temOutBundle.setCount(totalInCount + totalOutCount);
        temOutBundle.setTotalIn(totalInValue);
        temOutBundle.setTotalOut(totalOutValue);
        temOutBundle.setTotal(totalInValue + totalOutValue);

        return temOutBundle;
    }

    private ReportTemplateRowBundle combineBundlesByItemDepartment(ReportTemplateRowBundle inBundle, ReportTemplateRowBundle outBundle) {

        ReportTemplateRowBundle temOutBundle = new ReportTemplateRowBundle();
        temOutBundle.setReportTemplateRows(new ArrayList<>());  // Ensure the list is initialized
        Map<Object, ReportTemplateRow> combinedRows = new HashMap<>();

        final Object NULL_DEPARTMENT_KEY = new Object();  // Placeholder for null departments

        if (inBundle != null && inBundle.getReportTemplateRows() != null) {
            for (ReportTemplateRow inRow : inBundle.getReportTemplateRows()) {
                if (inRow != null) {
                    Department d = inRow.getItemDepartment();
                    Object key = (d != null) ? d : NULL_DEPARTMENT_KEY;
                    if (d == null) {
                    } else {
                    }
                    if (!combinedRows.containsKey(key)) {
                        combinedRows.put(key, new ReportTemplateRow(d));
                    }
                    ReportTemplateRow combinedRow = combinedRows.get(key);
                    combinedRow.setRowCountIn((combinedRow.getRowCountIn() != null ? combinedRow.getRowCountIn() : 0L) + (inRow.getRowCount() != null ? inRow.getRowCount() : 0L));
                    combinedRow.setRowValueIn((combinedRow.getRowValueIn() != null ? combinedRow.getRowValueIn() : 0.0) + (inRow.getRowValue() != null ? inRow.getRowValue() : 0.0));
                } else {
                }
            }
        } else {
        }

        if (outBundle != null && outBundle.getReportTemplateRows() != null) {
            for (ReportTemplateRow outRow : outBundle.getReportTemplateRows()) {
                if (outRow != null) {
                    Department d = outRow.getItemDepartment();
                    Object key = (d != null) ? d : NULL_DEPARTMENT_KEY;
                    if (d == null) {
                    } else {
                    }
                    if (!combinedRows.containsKey(key)) {
                        combinedRows.put(key, new ReportTemplateRow(d));
                    }
                    ReportTemplateRow combinedRow = combinedRows.get(key);
                    combinedRow.setRowCountOut((combinedRow.getRowCountOut() != null ? combinedRow.getRowCountOut() : 0L) + (outRow.getRowCount() != null ? outRow.getRowCount() : 0L));
                    combinedRow.setRowValueOut((combinedRow.getRowValueOut() != null ? combinedRow.getRowValueOut() : 0.0) + (outRow.getRowValue() != null ? outRow.getRowValue() : 0.0));
                } else {
                }
            }
        } else {
        }

        long totalInCount = 0;
        long totalOutCount = 0;
        double totalInValue = 0.0;
        double totalOutValue = 0.0;

        for (ReportTemplateRow row : combinedRows.values()) {
            String deptName = (row.getItemDepartment() != null) ? row.getItemDepartment().getName() : "NULL_DEPARTMENT";
            row.setRowCount((row.getRowCountIn() != null ? row.getRowCountIn() : 0L) + (row.getRowCountOut() != null ? row.getRowCountOut() : 0L));
            row.setRowValue((row.getRowValueIn() != null ? row.getRowValueIn() : 0.0) + (row.getRowValueOut() != null ? row.getRowValueOut() : 0.0));
            temOutBundle.getReportTemplateRows().add(row);

            totalInCount += (row.getRowCountIn() != null ? row.getRowCountIn() : 0L);
            totalOutCount += (row.getRowCountOut() != null ? row.getRowCountOut() : 0L);
            totalInValue += (row.getRowValueIn() != null ? row.getRowValueIn() : 0.0);
            totalOutValue += (row.getRowValueOut() != null ? row.getRowValueOut() : 0.0);
        }

        temOutBundle.setCountIn(totalInCount);
        temOutBundle.setCountOut(totalOutCount);
        temOutBundle.setCount(totalInCount + totalOutCount);
        temOutBundle.setTotalIn(totalInValue);
        temOutBundle.setTotalOut(totalOutValue);
        temOutBundle.setTotal(totalInValue + totalOutValue);

        return temOutBundle;
    }

    private ReportTemplateRowBundle combineBundlesByBillTypeAtomic(ReportTemplateRowBundle inBundle, ReportTemplateRowBundle outBundle) {

        ReportTemplateRowBundle temOutBundle = new ReportTemplateRowBundle();
        temOutBundle.setReportTemplateRows(new ArrayList<>());  // Ensure the list is initialized
        Map<Object, ReportTemplateRow> combinedRows = new HashMap<>();

        final Object NULL_DEPARTMENT_KEY = new Object();  // Placeholder for null departments

        if (inBundle != null && inBundle.getReportTemplateRows() != null) {
            for (ReportTemplateRow inRow : inBundle.getReportTemplateRows()) {
                if (inRow != null) {
                    BillTypeAtomic d = inRow.getBillTypeAtomic();
                    Object key = (d != null) ? d : NULL_DEPARTMENT_KEY;
                    if (d == null) {
                    } else {
                    }
                    if (!combinedRows.containsKey(key)) {
                        combinedRows.put(key, new ReportTemplateRow(d));
                    }
                    ReportTemplateRow combinedRow = combinedRows.get(key);
                    combinedRow.setRowCountIn((combinedRow.getRowCountIn() != null ? combinedRow.getRowCountIn() : 0L) + (inRow.getRowCount() != null ? inRow.getRowCount() : 0L));
                    combinedRow.setRowValueIn((combinedRow.getRowValueIn() != null ? combinedRow.getRowValueIn() : 0.0) + (inRow.getRowValue() != null ? inRow.getRowValue() : 0.0));
                } else {
                }
            }
        } else {
        }

        if (outBundle != null && outBundle.getReportTemplateRows() != null) {
            for (ReportTemplateRow outRow : outBundle.getReportTemplateRows()) {
                if (outRow != null) {
                    BillTypeAtomic d = outRow.getBillTypeAtomic();
                    Object key = (d != null) ? d : NULL_DEPARTMENT_KEY;
                    if (d == null) {
                    } else {
                    }
                    if (!combinedRows.containsKey(key)) {
                        combinedRows.put(key, new ReportTemplateRow(d));
                    }
                    ReportTemplateRow combinedRow = combinedRows.get(key);
                    combinedRow.setRowCountOut((combinedRow.getRowCountOut() != null ? combinedRow.getRowCountOut() : 0L) + (outRow.getRowCount() != null ? outRow.getRowCount() : 0L));
                    combinedRow.setRowValueOut((combinedRow.getRowValueOut() != null ? combinedRow.getRowValueOut() : 0.0) + (outRow.getRowValue() != null ? outRow.getRowValue() : 0.0));
                } else {
                }
            }
        } else {
        }

        long totalInCount = 0;
        long totalOutCount = 0;
        double totalInValue = 0.0;
        double totalOutValue = 0.0;

        for (ReportTemplateRow row : combinedRows.values()) {
            String deptName = (row.getItemDepartment() != null) ? row.getItemDepartment().getName() : "NULL_DEPARTMENT";
            row.setRowCount((row.getRowCountIn() != null ? row.getRowCountIn() : 0L) + (row.getRowCountOut() != null ? row.getRowCountOut() : 0L));
            row.setRowValue((row.getRowValueIn() != null ? row.getRowValueIn() : 0.0) + (row.getRowValueOut() != null ? row.getRowValueOut() : 0.0));
            temOutBundle.getReportTemplateRows().add(row);

            totalInCount += (row.getRowCountIn() != null ? row.getRowCountIn() : 0L);
            totalOutCount += (row.getRowCountOut() != null ? row.getRowCountOut() : 0L);
            totalInValue += (row.getRowValueIn() != null ? row.getRowValueIn() : 0.0);
            totalOutValue += (row.getRowValueOut() != null ? row.getRowValueOut() : 0.0);
        }

        temOutBundle.setCountIn(totalInCount);
        temOutBundle.setCountOut(totalOutCount);
        temOutBundle.setCount(totalInCount + totalOutCount);
        temOutBundle.setTotalIn(totalInValue);
        temOutBundle.setTotalOut(totalOutValue);
        temOutBundle.setTotal(totalInValue + totalOutValue);

        return temOutBundle;
    }

    public void processShiftEndReportOpdCategory() {
        reportTemplateType = ReportTemplateType.ITEM_CATEGORY_SUMMARY_BY_BILL_ITEM;
        List<BillTypeAtomic> bts = new ArrayList<>();
        bts.addAll(BillTypeAtomic.findByServiceTypeAndFinanceType(ServiceType.OPD, BillFinanceType.CASH_IN));
        bts.addAll(BillTypeAtomic.findByCountedServiceType(CountedServiceType.OPD_IN));
        opdBilled = reportTemplateController.generateReport(
                ReportTemplateType.ITEM_CATEGORY_SUMMARY_BY_BILL_ITEM,
                BillTypeAtomic.findByCountedServiceType(CountedServiceType.OPD_IN),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                nonClosedShiftStartFundBill.getCreater(),
                null,
                nonClosedShiftStartFundBill.getId(),
                nonClosedShiftStartFundBill.getReferenceBill().getId());
        opdReturns = reportTemplateController.generateReport(
                ReportTemplateType.ITEM_CATEGORY_SUMMARY_BY_BILL_ITEM,
                BillTypeAtomic.findByCountedServiceType(CountedServiceType.OPD_OUT),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                nonClosedShiftStartFundBill.getCreater(),
                null,
                nonClosedShiftStartFundBill.getId(),
                nonClosedShiftStartFundBill.getReferenceBill().getId());
        opdBundle = combineBundlesByCategory(opdBilled, opdReturns);
    }

    public void processShiftEndReportOpdItem() {
        reportTemplateType = ReportTemplateType.ITEM_SUMMARY_BY_BILL;
        List<BillTypeAtomic> bts = new ArrayList<>();
        bts.addAll(BillTypeAtomic.findByServiceTypeAndFinanceType(ServiceType.OPD, BillFinanceType.CASH_IN));
        bts.addAll(BillTypeAtomic.findByCountedServiceType(CountedServiceType.OPD_IN));
        opdBilled = reportTemplateController.generateReport(
                ReportTemplateType.ITEM_SUMMARY_BY_BILL,
                BillTypeAtomic.findByCountedServiceType(CountedServiceType.OPD_IN),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                nonClosedShiftStartFundBill.getCreater(),
                null,
                nonClosedShiftStartFundBill.getId(),
                nonClosedShiftStartFundBill.getReferenceBill().getId());
        opdReturns = reportTemplateController.generateReport(
                ReportTemplateType.ITEM_SUMMARY_BY_BILL,
                BillTypeAtomic.findByCountedServiceType(CountedServiceType.OPD_OUT),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                nonClosedShiftStartFundBill.getCreater(),
                null,
                nonClosedShiftStartFundBill.getId(),
                nonClosedShiftStartFundBill.getReferenceBill().getId());
        opdBundle = combineBundlesByItem(opdBilled, opdReturns);
    }

    public String navigateToListShiftEndSummaries() {
        resetClassVariables();
        return "/cashier/initial_fund_bill_list?faces-redirect=true";
    }

    public void listShiftStartBills() {
        String jpql = "select b "
                + " from Bill b "
                + " where b.retired=:ret"
                + " and b.billTypeAtomic=:bta "
                + " and b.createdAt between :fd and :td ";

        Map params = new HashMap<>();
        params.put("ret", false);
        params.put("bta", BillTypeAtomic.FUND_SHIFT_START_BILL);
        params.put("fd", fromDate);
        params.put("td", toDate);

        if (getDepartment() != null) {
            jpql += " and b.department =:dept";
            params.put("dept", getDepartment());
        }
        jpql += " order by b.id ";

        shiaftStartBills = billFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
    }

    public String navigateToSelectPaymentsForHandoverCreate(ReportTemplateRowBundle inputBundle, PaymentMethod inputPaymentMethod) {
        if (inputBundle == null) {
            JsfUtil.addErrorMessage("No Bundle Selected");
            return null;
        }
        selectedBundle = inputBundle;
        selectedPaymentMethod = inputPaymentMethod;
        return "/cashier/handover_start_select?faces-redirect=true";
    }

    public String navigateToSelectPaymentsForHandoverCreate(ReportTemplateRowBundle inputBundle, String paymentMethodStr) {
        if (inputBundle == null) {
            JsfUtil.addErrorMessage("No Bundle Selected");
            return null;
        }
        PaymentMethod pm = null;
        if (paymentMethodStr != null && !paymentMethodStr.isEmpty()) {
            try {
                pm = PaymentMethod.valueOf(paymentMethodStr);
            } catch (IllegalArgumentException e) {
                // Try mapping common string variations to enum values
                switch (paymentMethodStr) {
                    case "StaffWelfare":
                        pm = PaymentMethod.Staff_Welfare;
                        break;
                    default:
                        JsfUtil.addErrorMessage("Invalid Payment Method: " + paymentMethodStr);
                        return null;
                }
            }
        }
        selectedBundle = inputBundle;
        selectedPaymentMethod = pm;
        return "/cashier/handover_start_select?faces-redirect=true";
    }

    @Deprecated
    public String navigateToSelectPaymentsForHandoverAccept(ReportTemplateRowBundle inputBundle, PaymentMethod inputPaymentMethod) {
        if (inputBundle == null) {
            JsfUtil.addErrorMessage("No Bundle Selected");
            return null;
        }
        selectedBundle = inputBundle;
        selectedPaymentMethod = inputPaymentMethod;
        initHandoverAcceptSelectTotals();
        return "/cashier/handover_accept_select?faces-redirect=true";
    }

    @Deprecated
    public String navigateToSelectPaymentsForHandoverAccept(ReportTemplateRowBundle inputBundle, String paymentMethodStr) {
        if (inputBundle == null) {
            JsfUtil.addErrorMessage("No Bundle Selected");
            return null;
        }
        PaymentMethod pm = null;
        if (paymentMethodStr != null && !paymentMethodStr.isEmpty()) {
            try {
                pm = PaymentMethod.valueOf(paymentMethodStr);
            } catch (IllegalArgumentException e) {
                switch (paymentMethodStr) {
                    case "StaffWelfare":
                        pm = PaymentMethod.Staff_Welfare;
                        break;
                    default:
                        JsfUtil.addErrorMessage("Invalid Payment Method: " + paymentMethodStr);
                        return null;
                }
            }
        }
        selectedBundle = inputBundle;
        selectedPaymentMethod = pm;
        initHandoverAcceptSelectTotals();
        return "/cashier/handover_accept_select?faces-redirect=true";
    }

    private void initHandoverAcceptSelectTotals() {
        handoverAcceptSelectSelectedTotal = 0.0;
        handoverAcceptSelectTotalValue = 0.0;
        if (selectedPaymentMethod == PaymentMethod.Cash) {
            if (selectedBundle != null && selectedBundle.getDenominationTransactions() != null) {
                for (DenominationTransaction dt : selectedBundle.getDenominationTransactions()) {
                    dt.setSelected(false);
                    if (dt.getDenominationValue() != null) {
                        handoverAcceptSelectTotalValue += dt.getDenominationValue();
                    }
                }
            }
        } else {
            if (selectedBundle != null) {
                List<ReportTemplateRow> rows = selectedBundle.getPaymentRows(selectedPaymentMethod);
                if (rows != null) {
                    for (ReportTemplateRow row : rows) {
                        row.setSelected(false);
                        if (row.getPayment() != null) {
                            handoverAcceptSelectTotalValue += row.getPayment().getPaidValue();
                        }
                    }
                }
            }
        }
    }

    public void calculateHandoverAcceptSelectSelectedTotal() {
        handoverAcceptSelectSelectedTotal = 0.0;
        if (selectedPaymentMethod == PaymentMethod.Cash) {
            if (selectedBundle != null && selectedBundle.getDenominationTransactions() != null) {
                for (DenominationTransaction dt : selectedBundle.getDenominationTransactions()) {
                    if (dt.isSelected() && dt.getDenominationValue() != null) {
                        handoverAcceptSelectSelectedTotal += dt.getDenominationValue();
                    }
                }
            }
        } else {
            if (selectedBundle != null) {
                List<ReportTemplateRow> rows = selectedBundle.getPaymentRows(selectedPaymentMethod);
                if (rows != null) {
                    for (ReportTemplateRow row : rows) {
                        if (row.isSelected() && row.getPayment() != null) {
                            handoverAcceptSelectSelectedTotal += row.getPayment().getPaidValue();
                        }
                    }
                }
            }
        }
    }

    public int getHandoverAcceptSelectProgressPercent() {
        if (handoverAcceptSelectTotalValue == 0) {
            return 0;
        }
        return (int) Math.round((handoverAcceptSelectSelectedTotal / handoverAcceptSelectTotalValue) * 100);
    }

    public String navigateBackToPaymentHandoverCreate() {
        selectedBundle.markSelectedAtHandover();
        bundle.calculateTotalsByChildBundlesForHandover();
        return "/cashier/handover_start_all?faces-redirect=true";
    }

    public void updateForPaymentHandoverSelectionAtCreate() {
//        if (selectedBundle != null) {
//            selectedBundle.calculateTotalsByPaymentsAndDenominationsForHandover();
//        }
        bundle.setPatientDepositsAreConsideredInHandingover(getPatientDepositsAreConsideredInHandingover());
        bundle.calculateTotalsByChildBundlesForHandover();
    }

    public void selectAllForPaymentHandoverSelectionAtCreate() {
        selectedBundle.markAllAtHandover(selectedPaymentMethod);
        selectedBundle.calculateTotalsOfSelectedRowsPlusAllCashForHandover(getPatientDepositsAreConsideredInHandingover());
        boolean selectAllCashToHandover = configOptionApplicationController.getBooleanValueByKey("Select All Cash During Handover", true);
        bundle.setSelectAllCashToHandover(selectAllCashToHandover);
        bundle.calculateTotalsByChildBundlesForHandover();
    }

    public void unselectAllForPaymentHandoverSelection() {
        selectedBundle.unmarkAllAtHandover();
        selectedBundle.calculateTotalsByPaymentsAndDenominations();
        bundle.calculateTotalsBySelectedChildBundles();
    }

    public String navigateBackToPaymentHandoverAccept() {
        return "/cashier/handover_accept?faces-redirect=true";
    }

    public String navigateToFundTransferBill() {
        // Check if float transfer is restricted until shift is started
        if (configOptionApplicationController.getBooleanValueByKey("Restrict Float Transfer Until Shift Start", false)) {
            findNonClosedShiftStartFundBillIsAvailable();
            if (getNonClosedShiftStartFundBill() == null) {
                // Use Flash scope to preserve error message across redirect
                JsfUtil.addStartShiftFirstMessageForRedirect();
                return "/cashier/index?faces-redirect=true";
            }
        }

        resetClassVariables();
        prepareToAddNewFundTransferBill();
        floatTransferStarted = false;
        return "/cashier/fund_transfer_bill?faces-redirect=true";
    }

    public String navigateToFundDepositBill() {
        resetClassVariables();
        prepareToAddNewFundDepositBill();
        loadDepositableNonCashPayments();
        depositCashBook = findLoggedDepartmentCashBook();
        return "/cashier/deposit_funds?faces-redirect=true";
    }

    // Method to navigate to the Record Shift Shortage page
    public String navigateToRecordShiftShortage() {
        resetClassVariables();
        prepareToAddNewShiftShortageRecord();
        return "/cashier/record_shift_shortage?faces-redirect=true";
    }

    // Method to navigate to the Record Shift Excess page
    public String navigateToRecordShiftExcess() {
        resetClassVariables();
        prepareToAddNewShiftExcessRecord();
        return "/cashier/record_shift_excess?faces-redirect=true";
    }

    public String navigateToViewDetailsOfSelectedBundleDuringHandover() {
        if (selectedBundle == null) {
            return null;
        }
        if (selectedBundle.isFloatRow()) {
            populateFloatBundleRows(selectedBundle);
        } else if (selectedBundle.getPaymentHandover() == PaymentHandover.FLOATS) {
            // Shortage rows already have reportTemplateRows from generatePaymentBundleForHandovers;
            // nothing extra needed.
        }
        return "/cashier/handover_start_all_bill_type_details?faces-redirect=true";
    }

    private void populateFloatBundleRows(ReportTemplateRowBundle floatBundle) {
        if (floatBundle == null || bundle == null || bundle.getStartBill() == null) {
            return;
        }
        if (!floatBundle.getReportTemplateRows().isEmpty()) {
            return;
        }
        Bill startBill = bundle.getStartBill();
        Bill endBill = bundle.getEndBill();
        List<Payment> fundTransferPayments = fetchFundTransferPaymentsForShift(startBill, endBill, startBill.getCreater());
        if (fundTransferPayments == null) {
            return;
        }
        // The net float bundle (FLOAT_IN) represents received minus sent, so both
        // FUND_TRANSFER_BILL (sent) and FUND_TRANSFER_RECEIVED_BILL (received) rows
        // must appear so the user can see the full breakdown that produces the net value.
        for (Payment fp : fundTransferPayments) {
            if (fp.getBill() == null) {
                continue;
            }
            BillTypeAtomic bta = fp.getBill().getBillTypeAtomic();
            if (bta == BillTypeAtomic.FUND_TRANSFER_BILL || bta == BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL) {
                ReportTemplateRow row = new ReportTemplateRow();
                row.setPayment(fp);
                floatBundle.getReportTemplateRows().add(row);
            }
        }
    }

    public String navigateToCashierShiftBillSearch() {
        resetClassVariables();
        return "/cashier/cashier_shift_bill_search?faces-redirect=true";
    }


    // Method to navigate to the Transfer Payment Method page
    public String navigateToTransferPaymentMethod() {
        resetClassVariables();
        prepareToTransferPaymentMethod();
        return "/cashier/transfer_payment_method?faces-redirect=true";
    }

    // Method to navigate to the Payment Recording page
    public String navigateToPaymentRecording() {
        resetClassVariables();
        prepareToRecordPayments();
        return "/cashier/payment_recording?faces-redirect=true";
    }

    private void prepareToAddNewShiftShortageRecord() {
        currentBill = new Bill();
        currentBill.setBillType(BillType.ShiftShortage);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_SHORTAGE_BILL);
        currentBill.setBillClassType(BillClassType.Bill);
    }

    private void prepareToAddNewShiftExcessRecord() {
        currentBill = new Bill();
        currentBill.setBillType(BillType.ShiftExcess);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_END_BILL);
        currentBill.setBillClassType(BillClassType.Bill);
    }

    private void prepareToTransferPaymentMethod() {
        // Prepare any necessary configurations or data before transferring payment methods
    }

    private void prepareToRecordPayments() {
        // Set up required data and context before recording payments
    }

    public String navigateToCashierSummary() {
        return "/cashier/cashier_summary?faces-redirect=true";
    }

    public String navigateToMyCashierSummary() {
        return "/cashier/my_cashier_summary?faces-redirect=true";
    }

    public String navigateToMyCashierDetails() {
        return "/cashier/my_cashier_detailed?faces-redirect=true";
    }

    public String navigateToCashierReport() {
        processShiftEndReport();
        return "/cashier/shift_end_report_bill_of_selected_user?faces-redirect=true";
    }

    public String navigateToCashierReportOpd() {
        resetBundles();
        return "/cashier/shift_end_report_bill_of_selected_user_opd?faces-redirect=true";
    }

    public String navigateToCashierSummaryBreakdown() {
        return "/cashier/shift_end_summary_breakdown?faces-redirect=true";
    }

    public String navigateToCashierSummaryBreakdownFromShiftClosingForCash() {
        List<PaymentMethod> pms = new ArrayList<>();
        pms.add(PaymentMethod.Cash);
        return navigateToCashierSummaryBreakdownFromShiftClosing(pms);
    }

    public String navigateToCashierSummaryBreakdownFromShiftClosingForCashAdmin() {
        List<PaymentMethod> pms = new ArrayList<>();
        pms.add(PaymentMethod.Cash);
        return navigateToCashierSummaryBreakdownFromShiftClosing(pms, nonClosedShiftStartFundBill.getCreater(), nonClosedShiftStartFundBill.getId(), nonClosedShiftStartFundBill.getReferenceBill().getId());
    }

    public void selectCashierSummaryBreakdownFromShiftClosingForCashAdmin() {
        List<PaymentMethod> paymentMethods = financialReportByPayments.getPaymentMethodsForCollectedCash();
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForCollectedCash();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (paymentMethods.contains(payment.getPaymentMethod())
                    && billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectRefundedCashDetails() {
        List<PaymentMethod> paymentMethods = financialReportByPayments.getPaymentMethodsForRefundedCash();
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForRefundedCash();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (paymentMethods.contains(payment.getPaymentMethod())
                    && billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectNetCashTotalDetails() {
        List<PaymentMethod> paymentMethods = financialReportByPayments.getPaymentMethodsForNetCashTotal();
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForNetCashTotal();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (paymentMethods.contains(payment.getPaymentMethod())
                    && billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectCollectedCreditCardDetails() {
        List<PaymentMethod> paymentMethods = financialReportByPayments.getPaymentMethodsForCollectedCreditCard();
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForCollectedCreditCard();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (paymentMethods.contains(payment.getPaymentMethod())
                    && billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectRefundedCreditCardDetails() {
        List<PaymentMethod> paymentMethods = financialReportByPayments.getPaymentMethodsForRefundedCreditCard();
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForRefundedCreditCard();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (paymentMethods.contains(payment.getPaymentMethod())
                    && billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectNetCreditCardTotalDetails() {
        List<PaymentMethod> paymentMethods = financialReportByPayments.getPaymentMethodsForNetCreditCardTotal();
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForNetCreditCardTotal();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (paymentMethods.contains(payment.getPaymentMethod())
                    && billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectCollectedVoucherDetails() {
        List<PaymentMethod> paymentMethods = financialReportByPayments.getPaymentMethodsForCollectedVoucher();
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForCollectedVoucher();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (paymentMethods.contains(payment.getPaymentMethod())
                    && billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectRefundedVoucherDetails() {
        List<PaymentMethod> paymentMethods = financialReportByPayments.getPaymentMethodsForRefundedVoucher();
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForRefundedVoucher();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (paymentMethods.contains(payment.getPaymentMethod())
                    && billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectNetVoucherTotalDetails() {
        List<PaymentMethod> paymentMethods = financialReportByPayments.getPaymentMethodsForNetVoucherTotal();
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForNetVoucherTotal();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (paymentMethods.contains(payment.getPaymentMethod())
                    && billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectCollectedOtherNonCreditDetails() {
        List<PaymentMethod> paymentMethods = financialReportByPayments.getPaymentMethodsForCollectedDebitCard();
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForCollectedDebitCard();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (paymentMethods.contains(payment.getPaymentMethod())
                    && billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectRefundedOtherNonCreditDetails() {
        List<PaymentMethod> paymentMethods = financialReportByPayments.getPaymentMethodsForRefundedDebitCard();
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForRefundedDebitCard();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (paymentMethods.contains(payment.getPaymentMethod())
                    && billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectNetOtherNonCreditTotalDetails() {
        List<PaymentMethod> paymentMethods = financialReportByPayments.getPaymentMethodsForBankDeposits();
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForBankDeposits();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (paymentMethods.contains(payment.getPaymentMethod())
                    && billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectShiftStartFundsDetails() {
        List<PaymentMethod> paymentMethods = financialReportByPayments.getPaymentMethodsForFloatMySafe();
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForFloatMySafe();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (paymentMethods.contains(payment.getPaymentMethod())
                    && billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectFloatReceivedDetails() {
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForFloatCollected();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectFloatHandoverDetails() {
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForFloatHandover();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectNetFloatDetails() {

        // A copy: the report keeps its own list
        List<BillTypeAtomic> billTypes = new ArrayList<>(financialReportByPayments.getBillTypesForFloatCollected());
        billTypes.addAll(financialReportByPayments.getBillTypesForFloatHandover());
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectBankWithdrawalsDetails() {
        List<PaymentMethod> paymentMethods = financialReportByPayments.getPaymentMethodsForBankWithdrawals();
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForBankWithdrawals();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (paymentMethods.contains(payment.getPaymentMethod())
                    && billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectBankDepositsDetails() {
        List<PaymentMethod> paymentMethods = financialReportByPayments.getPaymentMethodsForBankDeposits();
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForBankDeposits();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (paymentMethods.contains(payment.getPaymentMethod())
                    && billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectNetBankTransactionDetails() {
        List<PaymentMethod> paymentMethods = financialReportByPayments.getPaymentMethodsForBankWithdrawals();
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForBankWithdrawals();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (paymentMethods.contains(payment.getPaymentMethod())
                    && billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public void selectTotalDetails() {
        // Assuming this method should simply select all payments
        paymentsSelected = new ArrayList<>(paymentsFromShiftSratToNow);
    }

    public void selectShortExcessDetails() {
        List<PaymentMethod> paymentMethods = financialReportByPayments.getPaymentMethodsForShortExcess();
        List<BillTypeAtomic> billTypes = financialReportByPayments.getBillTypesForShortExcess();
        List<Payment> allPayments = paymentsFromShiftSratToNow;
        List<Payment> selectedPayments = new ArrayList<>();
        for (Payment payment : allPayments) {
            if (paymentMethods.contains(payment.getPaymentMethod())
                    && billTypes.contains(payment.getBill().getBillTypeAtomic())) {
                selectedPayments.add(payment);
            }
        }
        paymentsSelected = selectedPayments;
    }

    public String navigateToCashierSummaryBreakdownFromShiftClosingForCard() {
        List<PaymentMethod> pms = new ArrayList<>();
        pms.add(PaymentMethod.Card);
        return navigateToCashierSummaryBreakdownFromShiftClosing(pms);
    }

    public String navigateToCashierSummaryBreakdownFromShiftClosingForVoucher() {
        List<PaymentMethod> pms = new ArrayList<>();
        pms.add(PaymentMethod.Voucher);
        return navigateToCashierSummaryBreakdownFromShiftClosing(pms);
    }

    public String navigateToCashierSummaryBreakdownFromShiftClosingForAllExceptCashCardVaucher() {
        List<PaymentMethod> pms = PaymentMethod.asList();
        pms.remove(PaymentMethod.Voucher);
        pms.remove(PaymentMethod.Cash);
        pms.remove(PaymentMethod.Card);
        return navigateToCashierSummaryBreakdownFromShiftClosing(pms);
    }

    public String navigateToCashierSummaryBreakdownFromShiftClosing(List<PaymentMethod> pms) {
        navigateToCashierSummaryBreakdownFromShiftClosing(pms, sessionController.getLoggedUser(), nonClosedShiftStartFundBill.getId(), null);
        return "/cashier/shift_end_summary_breakdown?faces-redirect=true";
    }

    public String navigateToCashierSummaryBreakdownFromShiftClosing(List<PaymentMethod> pms, WebUser user, Long startId, Long endId) {
        searchController.setWebUser(user);
        searchController.setStartBillId(startId);
        searchController.setEndBillId(endId);
        searchController.setPaymentMethods(pms);
        searchController.processAllFinancialTransactionalSummarybySingleUserByIds();
        return "/analytics/shift_end_summary_breakdown?faces-redirect=true";
    }

    @Deprecated
    public String navigateToReceiveNewFundTransferBill() {
        if (selectedBill == null) {
            JsfUtil.addErrorMessage("Please select a bill");
            return "";
        }
        if (selectedBill.getBillType() != BillType.FundTransferBill) {
            JsfUtil.addErrorMessage("Wrong Bill Type");
            return "";
        }
        resetClassVariablesWithoutSelectedBill();
        prepareToAddNewFundTransferReceiveBill();
        floatTransferStarted = false;
        return "/cashier/fund_transfer_receive_bill?faces-redirect=true";
    }

    public String navigateToReceiveFloatTransferForMe(Bill bill) {
        if (bill == null) {
            JsfUtil.addErrorMessage("Please select a bill");
            return "";
        }
        if (bill.getBillType() != BillType.FundTransferBill) {
            JsfUtil.addErrorMessage("Wrong Bill Type");
            return "";
        }
        if (bill.isCancelled()) {
            JsfUtil.addErrorMessage("This float transfer has been cancelled and cannot be received");
            return "";
        }
        floatTransferStarted = false;
        setSelectedBill(bill);
        resetClassVariablesWithoutSelectedBill();
        prepareToAddNewFundTransferReceiveBill();
        return "/cashier/fund_transfer_receive_bill?faces-redirect=true";
    }

    public String navigateToReceiveNewHandoverBill() {
        // Check for null or invalid selected bill
        if (selectedBill == null) {
            JsfUtil.addErrorMessage("Please select a bill.");
            return null;
        }
        if (selectedBill.getBillTypeAtomic() != BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE) {
            JsfUtil.addErrorMessage("Wrong Bill Type.");
            return null;
        }

        // Reset class variables for accepting handover bill
        resetClassVariablesForAcceptHandoverBill();

        bundle = new ReportTemplateRowBundle();
        bundle.setUser(selectedBill.getFromWebUser());
        bundle.setStartBill(selectedBill.getReferenceBill());
        if (selectedBill.getReferenceBill() != null) {
            bundle.setEndBill(selectedBill.getReferenceBill().getReferenceBill());
        }

        Bill denoBill = billSearch.fetchReferredBill(BillTypeAtomic.FUND_SHIFT_DENOMINATION_HANDOVER_CREATE, selectedBill);
        List<DenominationTransaction> dts = billService.fetchDenominationTransactionFromBill(denoBill);
        if (dts != null && !dts.isEmpty()) {
            bundle.setDenominationTransactions(dts);
            bundle.setCashHandoverValue(denoBill.getNetTotal());
        }

        // Fetch and process shift handover component bills
        List<Bill> shiftHandoverCompletionBills = billSearch.fetchReferredBills(BillTypeAtomic.FUND_SHIFT_COMPONANT_HANDOVER_CREATE, selectedBill);
        // A float-only handover has no component bills; its value is carried by the
        // denomination bill and is shown through the synthetic float rows below (#22116).
        if (shiftHandoverCompletionBills == null) {
            shiftHandoverCompletionBills = new ArrayList<>();
        }
        if (shiftHandoverCompletionBills.isEmpty() && (dts == null || dts.isEmpty())) {
            JsfUtil.addErrorMessage("No component bills found.");
            return null;
        }

        // Recreate data holder objects from persisted objects
        for (Bill b : shiftHandoverCompletionBills) {
            ReportTemplateRowBundle childBundle = new ReportTemplateRowBundle();
            childBundle.setSelected(true);
            childBundle.setDenominations(sessionController.findDefaultDenominations());
            childBundle.setDepartment(b.getDepartment());
            childBundle.setUser(b.getFromWebUser());
            childBundle.setDate(b.getBillDate());
            childBundle.setBundleType(b.getReferenceNumber());

            List<Payment> payments = fetchPaymentsForSummaryHandoverCreation(b);
            if (payments != null && !payments.isEmpty()) {
                for (Payment p : payments) {
                    ReportTemplateRow row = new ReportTemplateRow();
                    row.setPayment(p);
                    row.setSelected(true);
                    childBundle.getReportTemplateRows().add(row);
                }
            }

            childBundle.calculateTotalsByPaymentsAndDenominations();
            // Negative-cash components (bank deposits, float decreases, shortages) and
            // shortage-related ones go to FLOATS. The "Shift Shortage" label itself is
            // driven by childBundle.isShortageRelated(), which checks bill types (#24555).
            if (childBundle.getCashValue() < -0.001 || childBundle.isShortageRelated()) {
                childBundle.setPaymentHandover(PaymentHandover.FLOATS);
            }
            bundle.getBundles().add(childBundle);
        }

        bundle.aggregateTotalsFromAllChildBundles();
        bundle.collectDepartments();

        // Restore cash handover value and float net after aggregate (aggregate
        // overwrites cashHandoverValue with sum of child values = collected cash).
        // The denomination bill holds the physical cash the sender counted.
        if (denoBill != null) {
            double physicalCash = denoBill.getNetTotal();
            bundle.setCashHandoverValue(physicalCash);
            bundle.setDenominatorValue(physicalCash);
            double rebuiltCash = bundle.getCashValue();
            double floatNet = physicalCash - rebuiltCash;
            // Float-only handover where the cashier floated everything out and counted
            // zero: there is no cash to rebuild from, so the float is the create bill net.
            if (shiftHandoverCompletionBills.isEmpty() && Math.abs(physicalCash) < 0.001) {
                floatNet = selectedBill.getNetTotal();
            }
            if (floatNet > 0.001) {
                bundle.setCashFloatInTotal(floatNet);
            } else if (floatNet < -0.001) {
                bundle.setCashFloatOutTotal(-floatNet);
            }
        }
        bundle.setTotalOut(selectedBill.getNetTotal());

        // Append synthetic FLOAT_OUT/FLOAT_IN child bundles so the accept page
        // drill-down table shows float rows alongside department rows.
        if (bundle.getCashFloatOutTotal() > 0.001) {
            ReportTemplateRowBundle floatOutBundle = new ReportTemplateRowBundle();
            floatOutBundle.setPaymentHandover(PaymentHandover.FLOAT_OUT);
            floatOutBundle.setCashValue(-bundle.getCashFloatOutTotal());
            floatOutBundle.setHasCashTransaction(true);
            floatOutBundle.setSelected(true);
            bundle.getBundles().add(floatOutBundle);
        }
        if (bundle.getCashFloatInTotal() > 0.001) {
            ReportTemplateRowBundle floatInBundle = new ReportTemplateRowBundle();
            floatInBundle.setPaymentHandover(PaymentHandover.FLOAT_IN);
            floatInBundle.setCashValue(bundle.getCashFloatInTotal());
            floatInBundle.setHasCashTransaction(true);
            floatInBundle.setSelected(true);
            bundle.getBundles().add(floatInBundle);
        }

        // Fetch float transfer payments for this shift so the accept page can
        // display them. Same query as navigateToViewHandoverBill.
        Bill shiftStartBill = selectedBill.getReferenceBill();
        if (shiftStartBill != null && shiftStartBill.getId() != null) {
            Map<String, Object> floatParams = new HashMap<>();
            String floatJpql = "SELECT p FROM Payment p JOIN p.bill b "
                    + "WHERE ((b.billTypeAtomic = :ftBill AND p.creater = :cu) "
                    + "OR (b.billTypeAtomic = :ftRecv AND p.floatRecipient = :cu)) "
                    + "AND p.retired = false "
                    + "AND p.cancelled = false "
                    + "AND p.handingOverStarted = true "
                    + "AND b.id > :sid "
                    + "AND b.id <= :hid "
                    + "ORDER BY b.id";
            floatParams.put("cu", selectedBill.getFromWebUser());
            floatParams.put("ftBill", BillTypeAtomic.FUND_TRANSFER_BILL);
            floatParams.put("ftRecv", BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL);
            floatParams.put("sid", shiftStartBill.getId());
            floatParams.put("hid", selectedBill.getId());
            List<Payment> floatPayments = paymentFacade.findByJpql(floatJpql, floatParams);
            if (floatPayments != null) {
                for (Payment fp : floatPayments) {
                    ReportTemplateRow floatRow = new ReportTemplateRow();
                    floatRow.setPayment(fp);
                    bundle.getReportTemplateRows().add(floatRow);
                }
            }
        }

        return "/cashier/handover_accept?faces-redirect=true";
    }

    public String navigateToViewHandoverBill() {
        if (selectedBill == null) {
            JsfUtil.addErrorMessage("Please select a bill.");
            return null;
        }
        if (selectedBill.getBillTypeAtomic() != BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE) {
            JsfUtil.addErrorMessage("Wrong Bill Type.");
            return null;
        }
        resetClassVariablesForAcceptHandoverBill();
        bundle = new ReportTemplateRowBundle();
        bundle.setUser(selectedBill.getFromWebUser());
        bundle.setToUser(selectedBill.getToWebUser());
        bundle.setStartBill(selectedBill.getReferenceBill());
        if (selectedBill.getReferenceBill() != null) {
            bundle.setEndBill(selectedBill.getReferenceBill().getReferenceBill());
        }

        Bill denoBill = billSearch.fetchReferredBill(BillTypeAtomic.FUND_SHIFT_DENOMINATION_HANDOVER_CREATE, selectedBill);
        List<DenominationTransaction> dts = billService.fetchDenominationTransactionFromBill(denoBill);
        if (dts != null && !dts.isEmpty()) {
            bundle.setDenominationTransactions(dts);
            bundle.setCashHandoverValue(denoBill.getNetTotal());
        }

        // Fetch and process shift handover component bills
        List<Bill> shiftHandoverCompletionBills = billSearch.fetchReferredBills(BillTypeAtomic.FUND_SHIFT_COMPONANT_HANDOVER_CREATE, selectedBill);
        // A float-only handover has no component bills; its value is carried by the
        // denomination bill and is shown through the synthetic float rows below (#22116).
        if (shiftHandoverCompletionBills == null) {
            shiftHandoverCompletionBills = new ArrayList<>();
        }
        if (shiftHandoverCompletionBills.isEmpty() && (dts == null || dts.isEmpty())) {
            JsfUtil.addErrorMessage("No component bills found.");
            return null;
        }

        // Recreate data holder objects from persisted objects
        for (Bill b : shiftHandoverCompletionBills) {
            ReportTemplateRowBundle childBundle = new ReportTemplateRowBundle();
            childBundle.setSelected(true);
            childBundle.setDenominations(sessionController.findDefaultDenominations());
            childBundle.setDepartment(b.getDepartment());
            childBundle.setUser(b.getFromWebUser());
            childBundle.setDate(b.getBillDate());
            childBundle.setBundleType(b.getReferenceNumber());

            List<Payment> payments = fetchPaymentsForSummaryHandoverCreation(b);
            if (payments != null && !payments.isEmpty()) {
                for (Payment p : payments) {
                    ReportTemplateRow row = new ReportTemplateRow();
                    row.setPayment(p);
                    row.setSelected(true);
                    childBundle.getReportTemplateRows().add(row);
                }
            }

            childBundle.calculateTotalsByPaymentsAndDenominations();
            // Same rule as navigateToReceiveNewHandoverBill(); the label follows
            // childBundle.isShortageRelated() (#24555).
            if (childBundle.getCashValue() < -0.001 || childBundle.isShortageRelated()) {
                childBundle.setPaymentHandover(PaymentHandover.FLOATS);
            }
            bundle.getBundles().add(childBundle);
        }

        bundle.aggregateTotalsFromAllChildBundles();
        bundle.collectDepartments();
        bundle.setHandoverBill(selectedBill);

        // Restore cash handover, denominatorValue, and cash float net from the saved
        // denomination bill. aggregateTotalsFromAllChildBundles() overwrites cashHandoverValue
        // with the sum of child values (= collected cash), so we must set the correct
        // physical-cash value after the aggregate call, not before.
        if (denoBill != null) {
            double physicalCash = denoBill.getNetTotal();
            bundle.setCashHandoverValue(physicalCash);
            bundle.setDenominatorValue(physicalCash);
            double rebuiltCash = bundle.getCashValue();
            double floatNet = physicalCash - rebuiltCash;
            // Same zero-count float-only rule as navigateToReceiveNewHandoverBill().
            if (shiftHandoverCompletionBills.isEmpty() && Math.abs(physicalCash) < 0.001) {
                floatNet = selectedBill.getNetTotal();
            }
            if (floatNet > 0.001) {
                bundle.setCashFloatInTotal(floatNet);
            } else if (floatNet < -0.001) {
                bundle.setCashFloatOutTotal(-floatNet);
            }
        }
        // Restore totalOut so "Handingover Value" is correct on the print.
        bundle.setTotalOut(selectedBill.getNetTotal());

        // Append synthetic FLOAT_OUT / FLOAT_IN child bundles so they appear in the
        // drill-down table (selectedBundles). These mirror the bundles produced by
        // generatePaymentBundleForHandovers() during creation, but are rebuilt here
        // from the already-computed cashFloat totals since the transient value is not persisted.
        if (bundle.getCashFloatOutTotal() > 0.001) {
            ReportTemplateRowBundle floatOutBundle = new ReportTemplateRowBundle();
            floatOutBundle.setPaymentHandover(PaymentHandover.FLOAT_OUT);
            floatOutBundle.setCashValue(-bundle.getCashFloatOutTotal());
            floatOutBundle.setCashHandoverValue(-bundle.getCashFloatOutTotal());
            floatOutBundle.setHasCashTransaction(true);
            floatOutBundle.setSelected(true);
            bundle.getBundles().add(floatOutBundle);
        }
        if (bundle.getCashFloatInTotal() > 0.001) {
            ReportTemplateRowBundle floatInBundle = new ReportTemplateRowBundle();
            floatInBundle.setPaymentHandover(PaymentHandover.FLOAT_IN);
            floatInBundle.setCashValue(bundle.getCashFloatInTotal());
            floatInBundle.setCashHandoverValue(bundle.getCashFloatInTotal());
            floatInBundle.setHasCashTransaction(true);
            floatInBundle.setSelected(true);
            bundle.getBundles().add(floatInBundle);
        }

        // Fetch individual float transfer payments for this shift so the preview can
        // display them as detail rows. Float payments were marked handingOverStarted=true
        // during settleHandoverStartBill(). Scope: bill ID range between shift start and
        // handover bill, for this user as creator or recipient.
        Bill shiftStartBill = selectedBill.getReferenceBill();
        if (shiftStartBill != null && shiftStartBill.getId() != null) {
            Map<String, Object> floatParams = new HashMap<>();
            String floatJpql = "SELECT p FROM Payment p JOIN p.bill b "
                    + "WHERE ((b.billTypeAtomic = :ftBill AND p.creater = :cu) "
                    + "OR (b.billTypeAtomic = :ftRecv AND p.floatRecipient = :cu)) "
                    + "AND p.retired = false "
                    + "AND p.cancelled = false "
                    + "AND p.handingOverStarted = true "
                    + "AND b.id > :sid "
                    + "AND b.id <= :hid "
                    + "ORDER BY b.id";
            floatParams.put("cu", selectedBill.getFromWebUser());
            floatParams.put("ftBill", BillTypeAtomic.FUND_TRANSFER_BILL);
            floatParams.put("ftRecv", BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL);
            floatParams.put("sid", shiftStartBill.getId());
            floatParams.put("hid", selectedBill.getId());
            List<Payment> floatPayments = paymentFacade.findByJpql(floatJpql, floatParams);
            if (floatPayments != null) {
                for (Payment fp : floatPayments) {
                    ReportTemplateRow row = new ReportTemplateRow();
                    row.setPayment(fp);
                    bundle.getReportTemplateRows().add(row);
                }
            }
        }

        return "/cashier/handover_view?faces-redirect=true";
    }

    public String navigateToHandoverAcceptBillReprintFromReport() {
        if (selectedBill == null) {
            JsfUtil.addErrorMessage("No handover selected.");
            return null;
        }
        Bill acceptBill = selectedBill.getBackwardReferenceBill();
        if (acceptBill == null) {
            JsfUtil.addErrorMessage("This handover has not been accepted yet.");
            return null;
        }
        if (bundle == null) {
            bundle = new ReportTemplateRowBundle();
        }
        bundle.setHandoverBill(acceptBill);
        return "/cashier/handover_accept_bill_print?faces-redirect=true";
    }

    public String rejectToReceiveHandoverBill() {
        if (selectedBill == null) {
            JsfUtil.addErrorMessage("Please select a bill.");
            return null;
        }
        if (selectedBill.getBillTypeAtomic() != BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE) {
            JsfUtil.addErrorMessage("Wrong Bill Type.");
            return null;
        }
        if (!claimPendingHandoverBill()) {
            return null;
        }

        selectedBill.setCancelled(true);
        selectedBill.setCompleted(true);
        selectedBill.setCompletedAt(new Date());
        selectedBill.setCompletedBy(sessionController.getLoggedUser());
        billController.save(selectedBill);

        Bill denoBill = billSearch.fetchReferredBill(BillTypeAtomic.FUND_SHIFT_DENOMINATION_HANDOVER_CREATE, selectedBill);
        List<DenominationTransaction> dts = billService.fetchDenominationTransactionFromBill(denoBill);
        if (dts != null && !dts.isEmpty()) {
            for (DenominationTransaction dt : dts) {
                dt.setCancelled(true);
                dt.setCancelledAt(new Date());
                dt.setCancelledBy(sessionController.getLoggedUser());
                denominationTransactionController.save(dt);
            }
        }
        List<Bill> shiftHandoverCompletionBills = billSearch.fetchReferredBills(BillTypeAtomic.FUND_SHIFT_COMPONANT_HANDOVER_CREATE, selectedBill);
        if (shiftHandoverCompletionBills != null) {
            for (Bill b : shiftHandoverCompletionBills) {
                b.setCancelled(true);
                b.setCompleted(true);
                b.setCompletedAt(new Date());
                b.setCompletedBy(sessionController.getLoggedUser());
                billController.save(b);

                List<Payment> payments = fetchPaymentsForSummaryHandoverCreation(b);
                if (payments != null && !payments.isEmpty()) {
                    for (Payment p : payments) {
                        p.setHandingOverCompleted(false);
                        p.setHandingOverStarted(false);
                        paymentController.save(p);

                        PaymentHandoverItem phi = new PaymentHandoverItem(p);
                        phi.setHandoverCreatedBill(null);
                        phi.setHandoverShiftBill(null);
                        phi.setHandoverShiftComponantBill(null);
                        paymentHandoverItemController.save(phi);

                    }
                }
            }
        }

        resetFloatPaymentsOfHandover(selectedBill);
        restoreSenderDrawerOfHandover(selectedBill);

        return navigateToReceiveHandoverBillsForMe();
    }

    public String recallMyHandoverBill() {
        if (selectedBill == null) {
            JsfUtil.addErrorMessage("Please select a bill.");
            return null;
        }
        if (selectedBill.getBillTypeAtomic() != BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE) {
            JsfUtil.addErrorMessage("Wrong Bill Type.");
            return null;
        }
        if (!claimPendingHandoverBill()) {
            return null;
        }

        selectedBill.setCancelled(true);
        selectedBill.setCompleted(true);
        selectedBill.setCompletedAt(new Date());
        selectedBill.setCompletedBy(sessionController.getLoggedUser());
        billController.save(selectedBill);

        Bill denoBill = billSearch.fetchReferredBill(BillTypeAtomic.FUND_SHIFT_DENOMINATION_HANDOVER_CREATE, selectedBill);
        List<DenominationTransaction> dts = billService.fetchDenominationTransactionFromBill(denoBill);
        if (dts != null && !dts.isEmpty()) {
            for (DenominationTransaction dt : dts) {
                dt.setCancelled(true);
                dt.setCancelledAt(new Date());
                dt.setCancelledBy(sessionController.getLoggedUser());
                denominationTransactionController.save(dt);
            }
        }
        List<Bill> shiftHandoverCompletionBills = billSearch.fetchReferredBills(BillTypeAtomic.FUND_SHIFT_COMPONANT_HANDOVER_CREATE, selectedBill);
        if (shiftHandoverCompletionBills != null) {
            for (Bill b : shiftHandoverCompletionBills) {
                b.setCancelled(true);
                b.setCompleted(true);
                b.setCompletedAt(new Date());
                b.setCompletedBy(sessionController.getLoggedUser());
                billController.save(b);

                List<Payment> payments = fetchPaymentsForSummaryHandoverCreation(b);
                if (payments != null && !payments.isEmpty()) {
                    for (Payment p : payments) {
                        p.setHandingOverCompleted(false);
                        p.setHandingOverStarted(false);
//                        p.setHandoverCreatedBill(null);
//                        p.setHandoverShiftBill(null);
//                        p.setHandoverShiftComponantBill(null);
                        paymentController.save(p);
                    }
                }
            }
        }

        resetFloatPaymentsOfHandover(selectedBill);
        restoreSenderDrawerOfHandover(selectedBill);

        return navigateToMyHandovers();
    }

    /**
     * Atomically claims the selected handover for Recall, Reject or Accept: a single
     * conditional UPDATE marks it completed only if it is still pending, so only one
     * request can win. A page left open, or two overlapping requests, can otherwise
     * cancel an accepted handover or accept one twice (#24435). Call it after the
     * caller's own validation, because a claimed handover is no longer pending.
     */
    private boolean claimPendingHandoverBill() {
        Map<String, Object> params = new HashMap<>();
        params.put("id", selectedBill.getId());
        int claimed = billFacade.updateByJpql("UPDATE Bill b SET b.completed = true "
                + "WHERE b.id = :id AND b.completed = false AND b.cancelled = false", params);
        Bill fresh = billFacade.findWithoutCache(selectedBill.getId());
        if (claimed != 1 || fresh == null) {
            if (fresh == null) {
                JsfUtil.addErrorMessage("Handover bill not found.");
            } else if (fresh.isCancelled()) {
                JsfUtil.addErrorMessage("This handover has already been recalled or rejected.");
            } else {
                JsfUtil.addErrorMessage("This handover has already been accepted.");
            }
            return false;
        }
        selectedBill = fresh;
        return true;
    }

    /**
     * Puts back in the sender's drawer what creating the handover took out: the counted
     * cash and each non-cash payment, recorded as negative drawer entries on the create
     * bill. Recall and Reject call it once, after claimPendingHandoverBill (#24463).
     */
    private void restoreSenderDrawerOfHandover(Bill handoverBill) {
        if (handoverBill == null) {
            return;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("bill", handoverBill);
        List<DrawerEntry> entries = drawerEntryFacade.findByJpql("SELECT de FROM DrawerEntry de "
                + "WHERE de.retired = false AND de.bill = :bill AND de.transactionValue < 0", params);
        if (entries == null) {
            return;
        }
        for (DrawerEntry de : entries) {
            if (de.getWebUser() == null || de.getPaymentMethod() == null) {
                continue;
            }
            drawerController.updateDrawer(handoverBill, Math.abs(de.getTransactionValue()), de.getPaymentMethod(), de.getWebUser());
        }
    }

    /**
     * Resets the float transfer payments a handover marked handingOverStarted=true, so a
     * recalled or rejected handover returns them to the sender. Handovers created after
     * #24170 link their floats via PaymentHandoverItem (handoverCreatedBill set, no componant
     * bill), which covers floats that pre-date the shift. Older handovers have no such links,
     * so they fall back to the previous shift-bounded query.
     */
    private void resetFloatPaymentsOfHandover(Bill handoverBill) {
        if (handoverBill == null) {
            return;
        }
        List<BillTypeAtomic> floatTransferBtas = new ArrayList<>();
        floatTransferBtas.add(BillTypeAtomic.FUND_TRANSFER_BILL);
        floatTransferBtas.add(BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL);

        Map<String, Object> phiParams = new HashMap<>();
        String phiJpql = "SELECT phi FROM PaymentHandoverItem phi "
                + "WHERE phi.retired = false "
                + "AND phi.handoverCreatedBill = :hb "
                + "AND phi.handoverShiftComponantBill IS NULL "
                + "AND phi.payment.bill.billTypeAtomic IN :btas";
        phiParams.put("hb", handoverBill);
        phiParams.put("btas", floatTransferBtas);
        List<PaymentHandoverItem> floatPhis = paymentHandoverItemFacade.findByJpql(phiJpql, phiParams);
        if (floatPhis != null && !floatPhis.isEmpty()) {
            for (PaymentHandoverItem phi : floatPhis) {
                Payment ftp = phi.getPayment();
                if (ftp != null && ftp.isHandingOverStarted()) {
                    ftp.setHandingOverStarted(false);
                    paymentController.save(ftp);
                }
                phi.setRetired(true);
                phi.setRetiredAt(new Date());
                phi.setRetirer(sessionController.getLoggedUser());
                paymentHandoverItemController.save(phi);
            }
            return;
        }

        // Legacy handovers: selectedBill.getReferenceBill() is the shift start bill — use its
        // ID as the lower bound to scope float payments to this shift only.
        Bill shiftStartBill = handoverBill.getReferenceBill();
        if (shiftStartBill != null && shiftStartBill.getId() != null) {
            Map<String, Object> floatParams = new HashMap<>();
            String floatJpql = "SELECT p FROM Payment p JOIN p.bill b "
                    + "WHERE (p.creater = :cu OR p.floatRecipient = :cu) "
                    + "AND p.retired = false "
                    + "AND p.cancelled = false "
                    + "AND p.handingOverStarted = true "
                    + "AND p.cashbookEntryStated = false "
                    + "AND b.billTypeAtomic IN :btas "
                    + "AND b.id > :sid";
            floatParams.put("cu", handoverBill.getFromWebUser());
            floatParams.put("btas", floatTransferBtas);
            floatParams.put("sid", shiftStartBill.getId());
            List<Payment> floatPaymentsToReset = paymentFacade.findByJpql(floatJpql, floatParams);
            for (Payment ftp : floatPaymentsToReset) {
                ftp.setHandingOverStarted(false);
                paymentController.save(ftp);
            }
        }
    }

    @Deprecated
    public String navigateToReceiveNewHandoverBill(boolean old) {
        if (selectedBill == null) {
            JsfUtil.addErrorMessage("Please select a bill");
            return "";
        }
        if (selectedBill.getBillTypeAtomic() != BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE) {
            JsfUtil.addErrorMessage("Wrong Bill Type");
            return "";
        }
        resetClassVariablesForAcceptHandoverBill();

        List<Payment> paymentsToAcceptForHandover = fillPaymentsFromViewHandoverAcceptBill();
        Boolean selectAllHandoverPayments = null;
        bundle = generatePaymentBundleForHandovers(selectedBill.getReferenceBill(),
                selectedBill.getReferenceBill().getReferenceBill(),
                paymentsToAcceptForHandover,
                PaymentSelectionMode.SELECT_FOR_HANDOVER_RECEIPT);
        bundle.aggregateTotalsFromAllChildBundles();
        bundle.collectDepartments();

//
//
//         fillPaymentsFromViewHandoverAcceptBill();
        currentBill = new Bill();
        currentBill.setBillType(BillType.CashHandoverAcceptBill);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_HANDOVER_ACCEPT);
        currentBill.setBillClassType(BillClassType.Bill);
        currentBill.setReferenceBill(selectedBill);
        currentBill.setFromDepartment(selectedBill.getFromDepartment());
        currentBill.setFromDate(selectedBill.getFromDate());
        return "/cashier/handover_accept?faces-redirect=true";
    }

    public String navigateToRejectNewHandoverBill() {
        if (selectedBill == null) {
            JsfUtil.addErrorMessage("Please select a bill");
            return "";
        }
        if (selectedBill.getBillTypeAtomic() != BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE) {
            JsfUtil.addErrorMessage("Wrong Bill Type");
            return "";
        }
//        resetClassVariablesForAcceptHandoverBill();
//        fillPaymentsFromViewHandoverAcceptBill();
//        currentBill = new Bill();
//        currentBill.setBillType(BillType.CashHandoverAcceptBill);
//        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_HANDOVER_ACCEPT);
//        currentBill.setBillClassType(BillClassType.Bill);
//        currentBill.setReferenceBill(selectedBill);
//        currentBill.setFromDepartment(selectedBill.getFromDepartment());
//        currentBill.setFromDate(selectedBill.getFromDate());
        return "/cashier/handover_bill_reject?faces-redirect=true";
    }

    public String navigateToReceiveFundTransferBillsForMe() {
        findNonClosedShiftStartFundBillIsAvailable();
        fillFundTransferBillsForMeToReceive();
        return "/cashier/fund_transfer_bills_for_me_to_receive?faces-redirect=true";
    }

    public String navigateToReceiveHandoverBillsForMe() {
        fillHandoverBillsForMeToReceive();
        return "/cashier/handover_bills_for_me_to_receive?faces-redirect=true";
    }

    public String navigateToMyHandovers() {
        fillMyHandovers();
        return "/cashier/handover_bills_from_me?faces-redirect=true";
    }

    public String navigateToHandoverStatusReport() {
        user = null;
        toUser = null;
        fromDate = null;
        toDate = null;
        return "/reports/cashier_reports/handover_status_report?faces-redirect=true";
    }

    public void fillHandoverStatusReport() {
        currentBills = new ArrayList<>();
        Map<String, Object> params = new HashMap<>();
        StringBuilder jpqlBuilder = new StringBuilder("select s from Bill s "
                + "where (s.retired=false or s.retired is null) "
                + "and s.billTypeAtomic=:btype ");
        params.put("btype", BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE);
        Date fd = getFromDate();
        Date td = getToDate();
        if (fd != null && td != null) {
            jpqlBuilder.append("and s.createdAt between :fd and :td ");
            params.put("fd", fd);
            params.put("td", td);
        } else if (fd != null) {
            jpqlBuilder.append("and s.createdAt >= :fd ");
            params.put("fd", fd);
        } else if (td != null) {
            jpqlBuilder.append("and s.createdAt <= :td ");
            params.put("td", td);
        }
        if (user != null) {
            jpqlBuilder.append("and s.fromWebUser=:fromUser ");
            params.put("fromUser", user);
        }
        if (toUser != null) {
            jpqlBuilder.append("and s.toWebUser=:toUser ");
            params.put("toUser", toUser);
        }
        jpqlBuilder.append("order by s.createdAt desc ");
        currentBills = billFacade.findByJpql(jpqlBuilder.toString(), params, TemporalType.TIMESTAMP);
    }

    public String navigateToActiveShiftsReport() {
        fillAllActiveShifts();
        return "/reports/cashier_reports/active_shifts?faces-redirect=true";
    }

    public void fillAllActiveShifts() {
        bundle = new ReportTemplateRowBundle();
        String jpql = "Select new com.divudi.core.data.ReportTemplateRow(b) "
                + " from Bill b "
                + " where b.retired=:ret "
                + " and b.billTypeAtomic=:bta "
                + " and b.referenceBill is null "
                + " order by b.createdAt ";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("bta", BillTypeAtomic.FUND_SHIFT_START_BILL);
        List<ReportTemplateRow> rows = (List<ReportTemplateRow>) billFacade.findLightsByJpql(jpql, params, TemporalType.TIMESTAMP);
        bundle.setReportTemplateRows(rows);
    }

    public String formatDuration(Date startDate) {
        if (startDate == null) {
            return "";
        }
        long totalMinutes = (new Date().getTime() - startDate.getTime()) / (1000 * 60);
        long hours = totalMinutes / 60;
        long minutes = totalMinutes % 60;
        return hours + " h " + minutes + " m";
    }

    private void prepareToAddNewInitialFundBill() {
        currentBill = new Bill();
        currentBill.setBillType(BillType.ShiftStartFundBill);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_START_BILL);
        currentBill.setBillClassType(BillClassType.Bill);
        currentBill.setStaff(sessionController.getLoggedUser().getStaff());

        if (configOptionApplicationController.getBooleanValueByKey("Allow to Denomination for shift Starting Process", false)) {
            denominationTransactions = new ArrayList<>();
            denominationTransactions = denominationTransactionController.createDefaultDenominationTransaction();
        }
    }

    public void calculateTotalCashDenomination() {
        totalCashFund = 0.0;
        if (denominationTransactions == null || denominationTransactions.isEmpty()) {
            return;
        }
        for (DenominationTransaction dt : denominationTransactions) {
            if (dt == null || dt.getDenomination() == null || dt.getDenomination().getDenominationValue() == null) {
                continue;
            }
            if (dt.getDenominationQty() == null) {
                dt.setDenominationQty(0l);
                dt.setDenominationValue(null);
            } else {
                Double dv = dt.getDenomination().getDenominationValue() * dt.getDenominationQty();
                dt.setDenominationValue(dv);
                totalCashFund += dv;
            }
        }
    }

    public void calculateFundTransferDenominationTotal() {
        fundTransferDenominationTotal = 0.0;
        if (fundTransferDenominationTransactions == null || fundTransferDenominationTransactions.isEmpty()) {
            return;
        }
        for (DenominationTransaction d : fundTransferDenominationTransactions) {
            if (d == null || d.getDenomination() == null || d.getDenomination().getDenominationValue() == null) {
                continue;
            }
            if (d.getDenominationQty() == null) {
                d.setDenominationQty(0L);
                d.setDenominationValue(null);
            } else {
                double dv = d.getDenomination().getDenominationValue() * d.getDenominationQty();
                d.setDenominationValue(dv);
                fundTransferDenominationTotal += dv;
            }
        }
    }

    private boolean hasFundTransferDenominationEntries() {
        if (fundTransferDenominationTransactions == null) {
            return false;
        }
        for (DenominationTransaction d : fundTransferDenominationTransactions) {
            if (d.getDenominationQty() != null && d.getDenominationQty() > 0) {
                return true;
            }
        }
        return false;
    }

    private void prepareToAddNewFundTransferBill() {
        currentBill = new Bill();
        currentBill.setBillType(BillType.FundTransferBill);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_TRANSFER_BILL);
        currentBill.setBillClassType(BillClassType.Bill);
        fundTransferDenominationTransactions = denominationTransactionController.createDefaultDenominationTransaction();
        fundTransferDenominationTotal = 0.0;
    }

    public void ensureFundTransferBillInitialized() {
        if (currentBill == null || currentBill.getBillType() != BillType.FundTransferBill) {
            prepareToAddNewFundTransferBill();
            floatTransferStarted = false;
            currentBillPayments = new ArrayList<>();
        }
    }

    private void prepareToAddNewFundTransferRequestBill() {
        currentBill = new Bill();
        currentBill.setBillType(BillType.FundTransferRequestBill);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_TRANSFER_REQUEST);
        currentBill.setBillClassType(BillClassType.Bill);
        fundTransferDenominationTransactions = denominationTransactionController.createDefaultDenominationTransaction();
        fundTransferDenominationTotal = 0.0;
    }

    public void ensureFundTransferRequestBillInitialized() {
        if (currentBill == null || currentBill.getBillType() != BillType.FundTransferRequestBill) {
            prepareToAddNewFundTransferRequestBill();
            floatRequestStarted = false;
        }
    }

    public String navigateToFundTransferRequestBill() {
        resetClassVariables();
        prepareToAddNewFundTransferRequestBill();
        floatRequestStarted = false;
        return "/cashier/fund_transfer_request_bill?faces-redirect=true";
    }

    public String navigateToFundTransferRequestsForMe() {
        fillFundTransferRequestsForMe();
        return "/cashier/fund_transfer_request_bills_for_me?faces-redirect=true";
    }

    public String navigateToMyFundTransferRequests() {
        myFloatRequestsFromDate = CommonFunctions.getStartOfDay(CommonFunctions.getAddedDate(new Date(), -30));
        myFloatRequestsToDate = CommonFunctions.getEndOfDay(new Date());
        fillMyFundTransferRequests();
        return "/cashier/fund_transfer_my_requests?faces-redirect=true";
    }

    public String navigateToFundTransferBillFromRequest(Bill requestBill) {
        if (requestBill == null) {
            JsfUtil.addErrorMessage("Please select a request");
            return "";
        }
        if (requestBill.getBillTypeAtomic() != BillTypeAtomic.FUND_TRANSFER_REQUEST) {
            JsfUtil.addErrorMessage("Invalid request bill type");
            return "";
        }
        if (requestBill.isCancelled()) {
            JsfUtil.addErrorMessage("This request has been cancelled");
            return "";
        }
        if (requestBill.getForwardReferenceBill() != null) {
            JsfUtil.addErrorMessage("This request has already been fulfilled");
            return "";
        }
        // Verify the request is addressed to the logged-in user
        if (!sessionController.getLoggedUser().equals(requestBill.getToWebUser())) {
            JsfUtil.addErrorMessage("You can only initiate transfers for requests addressed to you");
            return "";
        }
        // Enforce the same shift-start restriction as navigateToFundTransferBill()
        if (configOptionApplicationController.getBooleanValueByKey("Restrict Float Transfer Until Shift Start", false)) {
            findNonClosedShiftStartFundBillIsAvailable();
            if (getNonClosedShiftStartFundBill() == null) {
                JsfUtil.addStartShiftFirstMessageForRedirect();
                return "/cashier/index?faces-redirect=true";
            }
        }
        resetClassVariablesWithoutSelectedBill();
        selectedFundTransferRequest = requestBill;
        prepareToAddNewFundTransferBill();
        currentBill.setToWebUser(requestBill.getFromWebUser());
        currentBill.setComments(requestBill.getComments());
        // Pre-populate denominations from the request so the issuer sees the
        // requested breakdown by default (they may still adjust quantities).
        Map<String, Object> reqDenoParams = new HashMap<>();
        reqDenoParams.put("ret", false);
        reqDenoParams.put("refBill", requestBill);
        reqDenoParams.put("btype", BillTypeAtomic.FUND_TRANSFER_REQUEST_DENOMINATION_BILL);
        List<Bill> reqDenoBills = billFacade.findByJpql(
                "select b from Bill b where b.retired=:ret and b.referenceBill=:refBill and b.billTypeAtomic=:btype",
                reqDenoParams, TemporalType.TIMESTAMP);
        if (reqDenoBills != null && !reqDenoBills.isEmpty()) {
            List<DenominationTransaction> savedDenos = billService.fetchDenominationTransactionFromBill(reqDenoBills.get(0));
            if (savedDenos != null && !savedDenos.isEmpty()) {
                Map<Long, Long> reqDenoQtyMap = new HashMap<>();
                for (DenominationTransaction dt : savedDenos) {
                    if (dt.getDenomination() != null && dt.getDenominationQty() != null) {
                        reqDenoQtyMap.put(dt.getDenomination().getId(), dt.getDenominationQty());
                    }
                }
                for (DenominationTransaction dt : fundTransferDenominationTransactions) {
                    if (dt.getDenomination() != null) {
                        Long savedQty = reqDenoQtyMap.get(dt.getDenomination().getId());
                        if (savedQty != null && savedQty > 0) {
                            dt.setDenominationQty(savedQty);
                            if (dt.getDenomination().getDenominationValue() != null) {
                                dt.setDenominationValue(savedQty * dt.getDenomination().getDenominationValue());
                            }
                        }
                    }
                }
                calculateFundTransferDenominationTotal();
            }
        }
        floatTransferStarted = false;
        currentBillPayments = new ArrayList<>();
        return "/cashier/fund_transfer_bill?faces-redirect=true";
    }

    public String settleFloatTransferRequest() {
        if (floatRequestStarted) {
            JsfUtil.addErrorMessage("Already started");
            return "";
        } else {
            floatRequestStarted = true;
        }
        if (currentBill == null) {
            floatRequestStarted = false;
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (currentBill.getBillType() != BillType.FundTransferRequestBill) {
            floatRequestStarted = false;
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (currentBill.getToWebUser() == null) {
            floatRequestStarted = false;
            JsfUtil.addErrorMessage("Select from whom to request float");
            return "";
        }
        if (currentBill.getNetTotal() <= 0) {
            floatRequestStarted = false;
            JsfUtil.addErrorMessage("Requested amount must be greater than zero");
            return "";
        }
        if (hasFundTransferDenominationEntries()) {
            calculateFundTransferDenominationTotal();
            if (Math.abs(fundTransferDenominationTotal - currentBill.getNetTotal()) > 0.001) {
                floatRequestStarted = false;
                JsfUtil.addErrorMessage("Denomination total (" + fundTransferDenominationTotal + ") does not match the requested amount (" + currentBill.getNetTotal() + "). Please correct the denominations or update the requested amount.");
                return "";
            }
        }
        try {
            String deptId = billNumberGenerator.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.FUND_TRANSFER_REQUEST);
            currentBill.setFromWebUser(sessionController.getLoggedUser());
            currentBill.setFromStaff(sessionController.getLoggedUser().getStaff());
            if (currentBill.getToWebUser().getStaff() != null) {
                currentBill.setToStaff(currentBill.getToWebUser().getStaff());
            }
            currentBill.setDepartment(sessionController.getDepartment());
            currentBill.setInstitution(sessionController.getInstitution());
            currentBill.setStaff(sessionController.getLoggedUser().getStaff());
            currentBill.setBillDate(new Date());
            currentBill.setBillTime(new Date());
            currentBill.setCreatedAt(new Date());
            currentBill.setCreater(sessionController.getLoggedUser());
            currentBill.setDeptId(deptId);
            currentBill.setInsId(deptId);
            currentBill.setTotal(currentBill.getNetTotal());
            currentBill.setBalance(currentBill.getNetTotal());
            billController.save(currentBill);
            if (hasFundTransferDenominationEntries()) {
                Bill denoBill = new Bill();
                denoBill.setBillTypeAtomic(BillTypeAtomic.FUND_TRANSFER_REQUEST_DENOMINATION_BILL);
                denoBill.setBillType(BillType.FundTransferRequestBill);
                denoBill.setBillClassType(BillClassType.Bill);
                denoBill.setReferenceBill(currentBill);
                denoBill.setDepartment(currentBill.getDepartment());
                denoBill.setInstitution(currentBill.getInstitution());
                denoBill.setStaff(currentBill.getStaff());
                denoBill.setFromWebUser(currentBill.getFromWebUser());
                denoBill.setToWebUser(currentBill.getToWebUser());
                denoBill.setBillDate(currentBill.getBillDate());
                denoBill.setBillTime(currentBill.getBillTime());
                billController.save(denoBill);
                double denoTotal = 0.0;
                for (DenominationTransaction d : fundTransferDenominationTransactions) {
                    if (d.getDenominationQty() != null && d.getDenominationQty() > 0) {
                        d.setBill(denoBill);
                        denominationTransactionController.save(d);
                        if (d.getDenominationValue() != null) {
                            denoTotal += d.getDenominationValue();
                        }
                    }
                }
                denoBill.setTotal(denoTotal);
                denoBill.setNetTotal(denoTotal);
                billController.save(denoBill);
            }
            notificationController.createNotification(currentBill);
        } finally {
            floatRequestStarted = false;
        }
        return "/cashier/fund_transfer_request_bill_print?faces-redirect=true";
    }

    public String cancelFloatTransferRequest(Bill requestBill) {
        if (requestBill == null) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        // Reload from DB to prevent stale view-state race conditions
        Bill freshBill = billFacade.find(requestBill.getId());
        if (freshBill == null) {
            JsfUtil.addErrorMessage("Request not found");
            return "";
        }
        if (freshBill.getBillTypeAtomic() != BillTypeAtomic.FUND_TRANSFER_REQUEST) {
            JsfUtil.addErrorMessage("Invalid bill type");
            return "";
        }
        if (freshBill.isCancelled()) {
            JsfUtil.addErrorMessage("Already cancelled");
            return "";
        }
        if (freshBill.getForwardReferenceBill() != null) {
            JsfUtil.addErrorMessage("Cannot cancel a fulfilled request");
            return "";
        }
        if (!freshBill.getFromWebUser().equals(sessionController.getLoggedUser())) {
            JsfUtil.addErrorMessage("Only the requester can cancel this request");
            return "";
        }
        freshBill.setCancelled(true);
        billController.save(freshBill);

        Map<String, Object> denoParams = new HashMap<>();
        denoParams.put("ret", false);
        denoParams.put("refBill", freshBill);
        denoParams.put("btype", BillTypeAtomic.FUND_TRANSFER_REQUEST_DENOMINATION_BILL);
        List<Bill> denoBills = billFacade.findByJpql(
                "select b from Bill b where b.retired=:ret and b.referenceBill=:refBill and b.billTypeAtomic=:btype",
                denoParams, TemporalType.TIMESTAMP);
        if (denoBills != null) {
            for (Bill denoBill : denoBills) {
                denoBill.setCancelled(true);
                billController.save(denoBill);
            }
        }

        fillMyFundTransferRequests();
        return "/cashier/fund_transfer_my_requests?faces-redirect=true";
    }

    public void fillFundTransferRequestsForMe() {
        Map<String, Object> params = new HashMap<>();
        String jpql = "select s from Bill s "
                + "where s.retired=:ret "
                + "and (s.cancelled = false or s.cancelled is null) "
                + "and s.billTypeAtomic=:btype "
                + "and s.forwardReferenceBill is null "
                + "and s.toWebUser=:toUser "
                + "order by s.createdAt";
        params.put("ret", false);
        params.put("btype", BillTypeAtomic.FUND_TRANSFER_REQUEST);
        params.put("toUser", sessionController.getLoggedUser());
        fundTransferRequestsForMe = billFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
        fundTransferRequestsForMeCount = fundTransferRequestsForMe != null ? fundTransferRequestsForMe.size() : 0;
    }

    public void fillMyFundTransferRequests() {
        Map<String, Object> params = new HashMap<>();
        String jpql = "select s from Bill s "
                + "where s.retired=:ret "
                + "and s.billTypeAtomic=:btype "
                + "and s.fromWebUser=:fromUser "
                + "and s.createdAt between :fd and :td "
                + "order by s.createdAt desc";
        params.put("ret", false);
        params.put("btype", BillTypeAtomic.FUND_TRANSFER_REQUEST);
        params.put("fromUser", sessionController.getLoggedUser());
        params.put("fd", getMyFloatRequestsFromDate());
        params.put("td", getMyFloatRequestsToDate());
        myFundTransferRequestsOut = billFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
        // Pre-compute accepted status once per load — avoids N×2 JPQL queries in the XHTML
        floatRequestAcceptedCache = new HashMap<>();
        if (myFundTransferRequestsOut != null) {
            for (Bill req : myFundTransferRequestsOut) {
                if (req.getForwardReferenceBill() != null && !req.isCancelled()) {
                    floatRequestAcceptedCache.put(req.getId(), isFloatRequestAccepted(req));
                }
            }
        }
    }

    public double getFulfilledAmountForRequest(Bill request) {
        if (request == null || request.getId() == null) {
            return 0.0;
        }
        String jpql = "select coalesce(sum(t.netTotal), 0.0) from Bill t "
                + "where t.backwardReferenceBill = :req "
                + "and t.billTypeAtomic = :btype "
                + "and (t.cancelled = false or t.cancelled is null) "
                + "and t.retired = false";
        Map<String, Object> params = new HashMap<>();
        params.put("req", request);
        params.put("btype", BillTypeAtomic.FUND_TRANSFER_BILL);
        Double sum = billFacade.findDoubleByJpql(jpql, params, TemporalType.TIMESTAMP);
        return sum != null ? Math.abs(sum) : 0.0;
    }

    public double getRemainingAmountForRequest(Bill request) {
        if (request == null) {
            return 0.0;
        }
        return Math.max(0.0, request.getNetTotal() - getFulfilledAmountForRequest(request));
    }

    /**
     * Returns true only when the requester has physically accepted the float
     * transfer by checking that a FUND_TRANSFER_RECEIVED_BILL exists whose
     * referenceBill is exactly the forwardReferenceBill of the request (i.e.
     * the terminal issued transfer has been received). This avoids false
     * positives from intermediate partial received bills in multi-transfer
     * scenarios.
     * A forwardReferenceBill on the request means B has *issued* the transfer;
     * it does NOT mean A has *accepted* it.
     */
    public boolean isFloatRequestAccepted(Bill request) {
        if (request == null || request.getId() == null || request.getForwardReferenceBill() == null) {
            return false;
        }
        String jpql = "select count(r) from Bill r "
                + "where r.referenceBill = :issuedBill "
                + "and r.billTypeAtomic = :btype "
                + "and (r.cancelled = false or r.cancelled is null) "
                + "and r.retired = false";
        Map<String, Object> params = new HashMap<>();
        params.put("issuedBill", request.getForwardReferenceBill());
        params.put("btype", BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL);
        Long count = billFacade.findLongByJpql(jpql, params, TemporalType.TIMESTAMP);
        return count != null && count > 0;
    }

    /**
     * Returns the precomputed accepted status for a request bill from the cache
     * populated during fillMyFundTransferRequests(). Falls back to a live query
     * if the cache does not contain the entry (e.g. when called from outside
     * the My Float Requests page).
     */
    public boolean isFloatRequestAcceptedCached(Bill request) {
        if (request == null || request.getId() == null) {
            return false;
        }
        Boolean cached = floatRequestAcceptedCache.get(request.getId());
        return cached != null ? cached : isFloatRequestAccepted(request);
    }

    private void prepareToAddNewFundDepositBill() {
        currentBill = new Bill();
        currentBill.setBillType(BillType.DepositFundBill);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_DEPOSIT_BILL);
        currentBill.setBillClassType(BillClassType.Bill);
        currentPayment = new Payment();
        currentPayment.setPaymentMethod(PaymentMethod.Cash);
    }

    private void prepareToAddNewFundTransferReceiveBill() {
        currentBill = new Bill();
        currentBill.setBillType(BillType.FundTransferReceivedBill);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL);

        currentBill.setBillClassType(BillClassType.Bill);
        currentBill.setReferenceBill(selectedBill);
        if (selectedBill != null) {
        }
        currentBillPayments = new ArrayList<>();
        if (selectedBill.getPayments() == null || selectedBill.getPayments().isEmpty()) {
            selectedBill.setPayments(findPaymentsForBill(selectedBill));
        }

        for (Payment p : selectedBill.getPayments()) {
            Payment np = p.createNewPaymentByCopyingAttributes();
            currentBillPayments.add(np);

        }
        // Load denominations from the issued float transfer bill, if any
        Bill denoBill = billSearch.fetchReferredBill(BillTypeAtomic.FUND_TRANSFER_DENOMINATION_BILL, selectedBill);
        List<DenominationTransaction> issuedDenos = billService.fetchDenominationTransactionFromBill(denoBill);
        if (issuedDenos != null && !issuedDenos.isEmpty()) {
            fundTransferDenominationTransactions = new ArrayList<>();
            for (DenominationTransaction dt : issuedDenos) {
                DenominationTransaction copy = new DenominationTransaction();
                copy.setDenomination(dt.getDenomination());
                copy.setDenominationQty(dt.getDenominationQty());
                copy.setDenominationValue(dt.getDenominationValue());
                fundTransferDenominationTransactions.add(copy);
            }
            calculateFundTransferDenominationTotal();
        } else {
            fundTransferDenominationTransactions = denominationTransactionController.createDefaultDenominationTransaction();
            fundTransferDenominationTotal = 0.0;
        }
    }

    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="Functional Methods">
    public void resetClassVariables() {
        paymentsSelected = null;
        currentBill = null;
        currentPayment = null;
        removingPayment = null;
        currentBillPayments = null;
        fundTransferBillsToReceive = null;
        fundBillsForClosureBills = null;
        selectedBill = null;
        nonClosedShiftStartFundBill = null;
        paymentsFromShiftSratToNow = null;
        fundTransferAvailablePayments = null;
        department = null;
        selectedFundTransferRequest = null;
        depositCashBook = null;
        searchController.setBills(null);
    }

    public void resetClassVariablesForAcceptHandoverBill() {
        currentPayment = null;
        removingPayment = null;
        currentBillPayments = null;
        fundTransferBillsToReceive = null;
        fundBillsForClosureBills = null;
        nonClosedShiftStartFundBill = null;
        paymentsFromShiftSratToNow = null;
        fundTransferAvailablePayments = null;
        department = null;

    }

    public void resetClassVariablesWithoutSelectedBill() {
        currentBill = null;
        currentPayment = null;
        removingPayment = null;
        //currentBillPayments = null;
        fundTransferBillsToReceive = null;
        fundBillsForClosureBills = null;
        nonClosedShiftStartFundBill = null;
        paymentsFromShiftSratToNow = null;
        fundTransferAvailablePayments = null;
        selectedFundTransferRequest = null;
    }

    /**
     * Clears the shift/handover summary state carried by this session-scoped
     * bean so the next user to log in on the same browser session never sees
     * the previous user's shift (bundle.user, bundle.startBill, etc.) on the
     * Shift Handover pages. Call on logout, before a new user logs in.
     */
    public void resetForLogout() {
        resetClassVariables();
        bundle = null;
        selectedBundle = null;
        selectedPaymentMethod = null;
        nonClosedShiftStartFundBill = null;
        handoverValuesCreated = false;
    }

    public List<Payment> findPaymentsForBill(Bill b) {
        String jpql = "select p "
                + " from Payment p "
                + " where p.retired=:ret "
                + " and p.bill=:b"
                + " order by p.id";
        Map m = new HashMap();
        m.put("b", b);
        m.put("ret", false);
        return paymentFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);
    }

    public void addPaymentToInitialFundBill() {
        if (currentBill == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentBill.getBillType() != BillType.ShiftStartFundBill) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentPayment == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentPayment.getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Select a Payment Method");
            return;
        }
        if (refuseChequeWithoutDate(currentPayment)) {
            return;
        }
        getCurrentBillPayments().add(currentPayment);
        calculateInitialFundBillTotal();

        if (configOptionApplicationController.getBooleanValueByKey("Allow to Denomination for shift Starting Process", false)) {
            for (DenominationTransaction dt : getDenominationTransactions()) {
                dt.setBill(currentBill);
                dt.setPayment(currentPayment);
                dt.setPaymentMethod(currentPayment.getPaymentMethod());
            }
        }

        currentPayment = null;
        getCurrentPayment();
        getCurrentPayment().setCurrencyDenominations(null);
        getCurrentPayment().setCurrencyDenominationsJson("");

    }

    public void addPaymentToFundTransferBill() {
        if (currentBill == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentBill.getBillType() != BillType.FundTransferBill) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentPayment == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentPayment.getPaidValue() <= 0) {
            JsfUtil.addErrorMessage("Payment value must be greater than zero");
            return;
        }
        currentPayment.setPaymentMethod(PaymentMethod.Cash);

        if (hasFundTransferDenominationEntries()) {
            calculateFundTransferDenominationTotal();
            if (Math.abs(fundTransferDenominationTotal - currentPayment.getPaidValue()) > 0.001) {
                JsfUtil.addErrorMessage("Denomination total (" + fundTransferDenominationTotal + ") does not match the entered cash amount (" + currentPayment.getPaidValue() + "). Please correct the denominations or update the cash amount.");
                return;
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("Enable Drawer Manegment", true)) {
            Drawer drawer = sessionController.getLoggedUserDrawer() != null
                    ? drawerFacade.find(sessionController.getLoggedUserDrawer().getId())
                    : null;
            double drawerBalance = (drawer != null && drawer.getCashInHandValue() != null)
                    ? drawer.getCashInHandValue() : 0.0;
            double cumulativeCash = Math.abs(currentPayment.getPaidValue());
            for (Payment p : getCurrentBillPayments()) {
                if (p.getPaymentMethod() == PaymentMethod.Cash) {
                    cumulativeCash += Math.abs(p.getPaidValue());
                }
            }
            if (cumulativeCash > drawerBalance) {
                JsfUtil.addErrorMessage("Transfer amount cannot exceed available drawer balance (" + drawerBalance + ").");
                return;
            }
        }

        if (selectedFundTransferRequest != null) {
            double remaining = getRemainingAmountForRequest(selectedFundTransferRequest);
            double alreadyAdded = 0.0;
            for (Payment p : getCurrentBillPayments()) {
                alreadyAdded += Math.abs(p.getPaidValue());
            }
            if (alreadyAdded + Math.abs(currentPayment.getPaidValue()) > remaining + 0.001) {
                JsfUtil.addErrorMessage("Payment would exceed the remaining request balance of " + remaining + ".");
                return;
            }
        }

        getCurrentBillPayments().add(currentPayment);
        calculateFundTransferBillTotal();
        currentPayment = null;
    }

    public void loadAvailablePaymentsForFundTransfer() {
        fundTransferAvailablePayments = new ArrayList<>();
        if (currentPayment == null || currentPayment.getPaymentMethod() == null) {
            return;
        }
        if (currentPayment.getPaymentMethod() == PaymentMethod.Cash) {
            return;
        }
        Bill startBill = fetchNonClosedShiftStartFundBill();
        if (startBill == null) {
            return;
        }
        List<Payment> shiftPayments = fetchPaymentsFromShiftStartToEndByDateAndDepartment(startBill, startBill.getReferenceBill());
        List<Payment> othersPayments = fetchAllPaymentInMyHold(startBill, sessionController.getLoggedUser());
        Set<Payment> uniquePayments = new HashSet<>();
        if (shiftPayments != null) {
            uniquePayments.addAll(shiftPayments);
        }
        if (othersPayments != null) {
            uniquePayments.addAll(othersPayments);
        }
        for (Payment p : uniquePayments) {
            if (p.getPaymentSettlementBill() != null) {
                continue;
            }
            if (p.getPaymentMethod() == currentPayment.getPaymentMethod()) {
                p.setSelectedForHandover(false);
                fundTransferAvailablePayments.add(p);
            }
        }
        fundTransferAvailablePayments.sort(Comparator.comparing(Payment::getId));
    }

    public void addSelectedPaymentsToFundTransferBill() {
        if (fundTransferAvailablePayments == null || fundTransferAvailablePayments.isEmpty()) {
            JsfUtil.addErrorMessage("No payments available");
            return;
        }
        Set<Long> existingReferenceIds = new HashSet<>();
        for (Payment existing : getCurrentBillPayments()) {
            if (existing.getReferancePayment() != null && existing.getReferancePayment().getId() != null) {
                existingReferenceIds.add(existing.getReferancePayment().getId());
            }
        }
        boolean anySelected = false;
        for (Payment p : fundTransferAvailablePayments) {
            if (p.isSelectedForHandover()) {
                if (p.getId() != null && existingReferenceIds.contains(p.getId())) {
                    continue;
                }
                Payment transferPayment = new Payment();
                transferPayment.setPaymentMethod(p.getPaymentMethod());
                transferPayment.setPaidValue(Math.abs(p.getPaidValue()));
                transferPayment.setBank(p.getBank());
                transferPayment.setCreditCardRefNo(p.getCreditCardRefNo());
                transferPayment.setChequeRefNo(p.getChequeRefNo());
                transferPayment.setChequeDate(p.getChequeDate());
                transferPayment.setReferenceNo(p.getReferenceNo());
                transferPayment.setComments(p.getComments());
                transferPayment.setRealizedAt(p.getRealizedAt());
                transferPayment.setReferancePayment(p);
                getCurrentBillPayments().add(transferPayment);
                anySelected = true;
            }
        }
        if (!anySelected) {
            JsfUtil.addErrorMessage("Select at least one payment to add");
            return;
        }
        calculateFundTransferBillTotal();
        currentPayment = null;
        fundTransferAvailablePayments = null;
    }

    public boolean isFundTransferHasNonCashPayments() {
        if (currentBillPayments == null) {
            return false;
        }
        for (Payment p : currentBillPayments) {
            if (p.getPaymentMethod() != null && p.getPaymentMethod() != PaymentMethod.Cash) {
                return true;
            }
        }
        return false;
    }

    public boolean getFundTransferHasNonCashPayments() {
        return isFundTransferHasNonCashPayments();
    }

    public List<Payment> getFundTransferAvailablePayments() {
        return fundTransferAvailablePayments;
    }

    public void setFundTransferAvailablePayments(List<Payment> fundTransferAvailablePayments) {
        this.fundTransferAvailablePayments = fundTransferAvailablePayments;
    }

    public List<Payment> getDepositableNonCashPayments() {
        return depositableNonCashPayments;
    }

    public void setDepositableNonCashPayments(List<Payment> depositableNonCashPayments) {
        this.depositableNonCashPayments = depositableNonCashPayments;
    }

    public CashBook getDepositCashBook() {
        return depositCashBook;
    }

    public void setDepositCashBook(CashBook depositCashBook) {
        this.depositCashBook = depositCashBook;
    }

    public CashBook getWithdrawalCashBook() {
        return withdrawalCashBook;
    }

    public void setWithdrawalCashBook(CashBook withdrawalCashBook) {
        this.withdrawalCashBook = withdrawalCashBook;
    }

    public void addPaymentToShiftEndFundBill() {
        if (currentBill == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentBill.getBillType() != BillType.ShiftEndFundBill) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentPayment == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentPayment.getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Select a Payment Method");
            return;
        }
        if (refuseChequeWithoutDate(currentPayment)) {
            return;
        }
        getCurrentBillPayments().add(currentPayment);
        calculateShiftEndFundBillTotal();
        currentPayment = null;
    }

    public void addPaymentToWithdrawalFundBill() {
        if (currentBill == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentBill.getBillType() != BillType.WithdrawalFundBill) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentPayment == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentPayment.getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Select a Payment Method");
            return;
        }
        if (refuseChequeWithoutDate(currentPayment)) {
            return;
        }
        getCurrentBillPayments().add(currentPayment);
        calculateWithdrawalFundBillTotal();
        currentPayment = null;
    }

    private boolean refuseChequeWithoutDate(Payment payment) {
        if (payment.getPaymentMethod() == PaymentMethod.Cheque && payment.getChequeDate() == null) {
            JsfUtil.addErrorMessage("Please enter the cheque date");
            return true;
        }
        return false;
    }

    /**
     * Removes that very row. Payment.equals compares ids only, so it treats all
     * unsaved rows as the same row.
     */
    private boolean removeSameRow(List<Payment> rows, Payment row) {
        return rows.removeIf(p -> p == row);
    }

    public void removePayment() {
        if (removeSameRow(getCurrentBillPayments(), removingPayment)) {
            moveDenominationsFromRemovedRow(removingPayment);
        }
        calculateInitialFundBillTotal();
        currentPayment = null;
    }

    /**
     * Shift start denominations belong to the last added row. A row which is no
     * longer in the list is not saved, so they must not point to it.
     */
    private void moveDenominationsFromRemovedRow(Payment removed) {
        if (denominationTransactions == null) {
            return;
        }
        List<Payment> rows = getCurrentBillPayments();
        Payment last = rows.isEmpty() ? null : rows.get(rows.size() - 1);
        for (DenominationTransaction dt : denominationTransactions) {
            if (dt.getPayment() == removed) {
                dt.setPayment(last);
                dt.setPaymentMethod(last == null ? null : last.getPaymentMethod());
            }
        }
    }

    private void calculateInitialFundBillTotal() {
        double total = 0.0;
        for (Payment p : getCurrentBillPayments()) {
            total += p.getPaidValue();
        }
        currentBill.setTotal(total);
        currentBill.setNetTotal(total);
    }

    private void calculateFundTransferBillTotal() {
        double total = 0.0;
        for (Payment p : getCurrentBillPayments()) {
            total += p.getPaidValue();
        }
        currentBill.setTotal(total);
        currentBill.setNetTotal(total);
    }

    private void calculateShiftEndFundBillTotal() {
        double total = 0.0;
        for (Payment p : getCurrentBillPayments()) {
            total += p.getPaidValue();
        }
        currentBill.setTotal(total);
        currentBill.setNetTotal(total);
    }

    private void calculateWithdrawalFundBillTotal() {
        double total = 0.0;
        for (Payment p : getCurrentBillPayments()) {
            total += p.getPaidValue();
        }
        currentBill.setTotal(total);
        currentBill.setNetTotal(total);
    }

    public String settleInitialFundBill() {
        if (currentBill == null) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (currentBill.getBillType() != BillType.ShiftStartFundBill) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        // An amount entered (or set by the denomination Update button) is only part of the
        // shift start after Add puts it in the Funds List; starting without it would drop it silently.
        if (currentPayment != null && currentPayment.getPaidValue() != 0) {
            JsfUtil.addErrorMessage("The entered fund has not been added to the Funds List. Click Add to include it, or clear the amount, before starting the shift.");
            return "";
        }
        currentBill.setDepartment(sessionController.getDepartment());
        currentBill.setInstitution(sessionController.getInstitution());
        currentBill.setStaff(sessionController.getLoggedUser().getStaff());
        String deptId = billNumberGenerator.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.FUND_SHIFT_START_BILL);
        currentBill.setBillDate(new Date());
        currentBill.setBillTime(new Date());
        currentBill.setDeptId(deptId);
        currentBill.setInsId(deptId);
        findNonClosedShiftStartFundBillIsAvailable();
        if (nonClosedShiftStartFundBill != null) {
            JsfUtil.addErrorMessage("A shift start fund bill is already available for closure.");
            return "";
        }

        List<Payment> payments = new ArrayList();

        billController.save(currentBill);
        for (Payment p : getCurrentBillPayments()) {
            p.setBill(currentBill);
            p.setDepartment(sessionController.getDepartment());
            p.setInstitution(sessionController.getInstitution());
            // Serialize denominations before saving
            p.serializeDenominations();
            paymentController.save(p);
            payments.add(p);
        }

        drawerController.updateDrawerForIns(payments);

        if (configOptionApplicationController.getBooleanValueByKey("Allow to Denomination for shift Starting Process", false)) {
            for (DenominationTransaction dt : getDenominationTransactions()) {
                denominationTransactionController.save(dt);
            }
        }

        return "/cashier/initial_fund_bill_print?faces-redirect=true";
    }

    public String settleIncomeBill() {
        if (currentBill == null) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (currentBill.getBillType() != BillType.SUPPLEMENTARY_INCOME) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (getCurrentBillPayments().isEmpty()) {
            JsfUtil.addErrorMessage("Add at least one payment");
            return "";
        }
        currentBill.setDepartment(sessionController.getDepartment());
        currentBill.setInstitution(sessionController.getInstitution());
        currentBill.setStaff(sessionController.getLoggedUser().getStaff());
        String deptId = billNumberGenerator.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.SUPPLEMENTARY_INCOME);
        currentBill.setBillDate(new Date());
        currentBill.setBillTime(new Date());
        currentBill.setDeptId(deptId);
        currentBill.setInsId(deptId);
        currentBill.setBillClassType(BillClassType.BilledBill);
        billController.save(currentBill);
        for (Payment p : getCurrentBillPayments()) {
            p.setBill(currentBill);
            p.setDepartment(sessionController.getDepartment());
            p.setInstitution(sessionController.getInstitution());
            // Serialize denominations before saving
            p.serializeDenominations();
            paymentController.save(p);
        }
        drawerController.updateDrawerForIns(getCurrentBillPayments());
        return "/cashier/income_bill_print?faces-redirect=true";
    }

    public String settleExpensesBill() {
        if (currentBill == null) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (currentBill.getBillType() != BillType.OPERATIONAL_EXPENSES) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (getCurrentBillPayments().isEmpty()) {
            JsfUtil.addErrorMessage("Add at least one payment");
            return "";
        }
        currentBill.setDepartment(sessionController.getDepartment());
        currentBill.setInstitution(sessionController.getInstitution());
        currentBill.setStaff(sessionController.getLoggedUser().getStaff());
        String deptId = billNumberGenerator.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.OPERATIONAL_EXPENSES);
        currentBill.setBillDate(new Date());
        currentBill.setBillTime(new Date());
        currentBill.setDeptId(deptId);
        currentBill.setInsId(deptId);
        currentBill.setBillClassType(BillClassType.BilledBill);
        billController.save(currentBill);
        for (Payment p : getCurrentBillPayments()) {
            p.setBill(currentBill);
            p.setDepartment(sessionController.getDepartment());
            p.setInstitution(sessionController.getInstitution());
            // Serialize denominations before saving
            p.serializeDenominations();
            paymentController.save(p);
        }
        drawerController.updateDrawerForOuts(getCurrentBillPayments());
        return "/cashier/expense_bill_print?faces-redirect=true";
    }

    public String settleFundTransferBill() {
        if (!webUserController.hasPrivilege("IssueFundTransfer")) {
            JsfUtil.addErrorMessage("You do not have the required privilege to issue a float transfer.");
            return "";
        }
        if (floatTransferStarted) {
            JsfUtil.addErrorMessage("Already Started");
            return "";
        } else {
            floatTransferStarted = true;
        }
        if (currentBill == null) {
            floatTransferStarted = false;
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (currentBill.getBillType() != BillType.FundTransferBill) {
            floatTransferStarted = false;
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (currentBill.getToWebUser() == null) {
            floatTransferStarted = false;
            JsfUtil.addErrorMessage("Select to whom to transfer");
            return "";
        }
        if (currentBill.getComments() == null || currentBill.getComments().trim().isEmpty()) {
            floatTransferStarted = false;
            JsfUtil.addErrorMessage("Comments are required for fund transfer");
            return "";
        }
        if (getCurrentBillPayments() == null || getCurrentBillPayments().isEmpty()) {
            floatTransferStarted = false;
            JsfUtil.addErrorMessage("At least one float must be added before settlement");
            return "";
        }
        for (Payment cp : getCurrentBillPayments()) {
            Payment ref = cp.getReferancePayment();
            if (ref != null && ref.getId() != null) {
                Payment fresh = paymentFacade.find(ref.getId());
                if (fresh != null && fresh.getPaymentSettlementBill() != null) {
                    floatTransferStarted = false;
                    JsfUtil.addErrorMessage("Payment " + ref.getId() + " is in a non-cash settlement request awaiting approval and cannot be transferred.");
                    return "";
                }
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("Enable Drawer Manegment", true)) {
            Drawer drawer = sessionController.getLoggedUserDrawer() != null
                    ? drawerFacade.find(sessionController.getLoggedUserDrawer().getId())
                    : null;
            double drawerBalance = (drawer != null && drawer.getCashInHandValue() != null)
                    ? drawer.getCashInHandValue() : 0.0;
            double totalCash = 0.0;
            for (Payment p : getCurrentBillPayments()) {
                if (p.getPaymentMethod() == PaymentMethod.Cash) {
                    totalCash += Math.abs(p.getPaidValue());
                }
            }
            if (totalCash > drawerBalance) {
                floatTransferStarted = false;
                JsfUtil.addErrorMessage("Transfer amount cannot exceed available drawer balance (" + drawerBalance + ").");
                return "";
            }
        }

        if (hasFundTransferDenominationEntries()) {
            calculateFundTransferDenominationTotal();
            double cashTotal = 0.0;
            for (Payment p : getCurrentBillPayments()) {
                if (p.getPaymentMethod() == PaymentMethod.Cash) {
                    cashTotal += Math.abs(p.getPaidValue());
                }
            }
            if (Math.abs(fundTransferDenominationTotal - cashTotal) > 0.001) {
                floatTransferStarted = false;
                JsfUtil.addErrorMessage("Denomination total (" + fundTransferDenominationTotal + ") does not match the cash payment total (" + cashTotal + "). Please correct the denominations.");
                return "";
            }
        }

        // Check for pending transactions before allowing fund transfer creation
        boolean restrictFundTransferWhenIncomingFundTransfers = configOptionApplicationController
                .getBooleanValueByKey("Restrict Fund Transfer When Incoming Fund Transfers Exist", false);
        boolean restrictFundTransferWhenIncomingHandovers = configOptionApplicationController
                .getBooleanValueByKey("Restrict Fund Transfer When Incoming Handovers Exist", false);
        boolean restrictFundTransferWhenOutgoingFundTransfers = configOptionApplicationController
                .getBooleanValueByKey("Restrict Fund Transfer When Outgoing Fund Transfers Exist", false);
        boolean restrictFundTransferWhenOutgoingHandovers = configOptionApplicationController
                .getBooleanValueByKey("Restrict Fund Transfer When Outgoing Handovers Exist", false);

        if (restrictFundTransferWhenIncomingFundTransfers) {
            boolean hasIncomingFundTransfers = hasAtLeastOneFundTransferBillToReceive(null, null, sessionController.getLoggedUser(), null);
            if (hasIncomingFundTransfers) {
                floatTransferStarted = false;
                JsfUtil.addErrorMessage("Cannot create fund transfer: You have pending fund transfers to receive. Please accept them first before creating a fund transfer.");
                return "";
            }
        }

        if (restrictFundTransferWhenIncomingHandovers) {
            boolean hasIncomingHandovers = hasAtLeastOneHandoverBillToReceive(null, null, sessionController.getLoggedUser(), null);
            if (hasIncomingHandovers) {
                floatTransferStarted = false;
                JsfUtil.addErrorMessage("Cannot create fund transfer: You have pending handovers to receive. Please accept them first before creating a fund transfer.");
                return "";
            }
        }

        if (restrictFundTransferWhenOutgoingFundTransfers) {
            boolean hasOutgoingFundTransfers = hasAtLeastOneFundTransferBillToReceive(sessionController.getLoggedUser(), null, null, null);
            if (hasOutgoingFundTransfers) {
                floatTransferStarted = false;
                JsfUtil.addErrorMessage("Cannot create fund transfer: You have outgoing fund transfers pending acceptance. Please wait for recipients to accept them before creating a fund transfer.");
                return "";
            }
        }

        if (restrictFundTransferWhenOutgoingHandovers) {
            boolean hasOutgoingHandovers = hasAtLeastOneHandoverBillToReceive(sessionController.getLoggedUser(), null, null, null);
            if (hasOutgoingHandovers) {
                floatTransferStarted = false;
                JsfUtil.addErrorMessage("Cannot create fund transfer: You have outgoing handovers pending acceptance. Please wait for recipients to accept them before creating a fund transfer.");
                return "";
            }
        }

        String deptId = billNumberGenerator.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.FUND_TRANSFER_BILL);
        currentBill.setToStaff(currentBill.getToWebUser().getStaff());
        currentBill.setDepartment(sessionController.getDepartment());
        currentBill.setInstitution(sessionController.getInstitution());
        currentBill.setStaff(sessionController.getLoggedUser().getStaff());
        currentBill.setFromStaff(sessionController.getLoggedUser().getStaff());
        currentBill.setFromWebUser(sessionController.getLoggedUser());
        currentBill.setBillDate(new Date());
        currentBill.setBillTime(new Date());
        currentBill.setDeptId(deptId);
        currentBill.setInsId(deptId);

        billController.save(currentBill);
        double billTotal = 0.0;
        List<Payment> originalsToMark = new ArrayList<>();
        for (Payment p : getCurrentBillPayments()) {
            p.setBill(currentBill);
            p.setCreatedAt(new Date());
            p.setCreater(sessionController.getLoggedUser());
            p.setInstitution(null);
            p.setDepartment(null);
            p.setPaidValue(0 - Math.abs(p.getPaidValue()));
            billTotal += p.getPaidValue();
            paymentController.save(p);
            drawerController.updateDrawerForOuts(p);
            // Collect original non-cash payments to mark after transfer is persisted
            if (p.getReferancePayment() != null
                    && p.getPaymentMethod() != null
                    && p.getPaymentMethod() != PaymentMethod.Cash) {
                originalsToMark.add(p.getReferancePayment());
            }
        }
        for (Payment originalPayment : originalsToMark) {
            originalPayment.setHandingOverStarted(true);
            originalPayment.setHandingOverCompleted(false);
            paymentController.save(originalPayment);
        }

        currentBill.setTotal(billTotal);
        currentBill.setNetTotal(billTotal);
        currentBill.setDiscount(0.0);
        currentBill.setTax(0.0);
        currentBill.setBalance(billTotal);
        billController.save(currentBill);
        currentBill.getPayments().addAll(currentBillPayments);
        billController.save(currentBill);

        if (hasFundTransferDenominationEntries()) {
            Bill denoBill = new Bill();
            denoBill.setBillTypeAtomic(BillTypeAtomic.FUND_TRANSFER_DENOMINATION_BILL);
            denoBill.setBillType(BillType.FundTransferBill);
            denoBill.setBillClassType(BillClassType.Bill);
            denoBill.setReferenceBill(currentBill);
            denoBill.setDepartment(currentBill.getDepartment());
            denoBill.setInstitution(currentBill.getInstitution());
            denoBill.setStaff(currentBill.getStaff());
            denoBill.setFromWebUser(currentBill.getFromWebUser());
            denoBill.setToWebUser(currentBill.getToWebUser());
            denoBill.setBillDate(currentBill.getBillDate());
            denoBill.setBillTime(currentBill.getBillTime());
            billController.save(denoBill);
            double denoTotal = 0.0;
            for (DenominationTransaction d : fundTransferDenominationTransactions) {
                if (d.getDenominationQty() != null && d.getDenominationQty() > 0) {
                    d.setBill(denoBill);
                    denominationTransactionController.save(d);
                    if (d.getDenominationValue() != null) {
                        denoTotal += d.getDenominationValue();
                    }
                }
            }
            denoBill.setTotal(denoTotal);
            denoBill.setNetTotal(denoTotal);
            billController.save(denoBill);
        }

        // If this transfer was initiated from a float transfer request, handle partial/full fulfillment
        if (selectedFundTransferRequest != null) {
            Bill freshRequest = billFacade.find(selectedFundTransferRequest.getId());
            if (freshRequest == null
                    || freshRequest.getBillTypeAtomic() != BillTypeAtomic.FUND_TRANSFER_REQUEST
                    || freshRequest.isCancelled()
                    || freshRequest.getForwardReferenceBill() != null
                    || !sessionController.getLoggedUser().equals(freshRequest.getToWebUser())) {
                floatTransferStarted = false;
                JsfUtil.addErrorMessage("Float transfer request is no longer valid");
                return "";
            }
            double alreadyFulfilled = getFulfilledAmountForRequest(freshRequest);
            double remaining = Math.max(0.0, freshRequest.getNetTotal() - alreadyFulfilled);
            double thisTransferAmount = Math.abs(billTotal);
            if (thisTransferAmount > remaining + 0.001) {
                floatTransferStarted = false;
                JsfUtil.addErrorMessage("Transfer amount (" + thisTransferAmount + ") exceeds remaining balance (" + remaining + ")");
                return "";
            }
            // Link this transfer back to its originating request
            currentBill.setBackwardReferenceBill(freshRequest);
            billController.save(currentBill);
            // Mark request as fully fulfilled only when total issued covers the requested amount
            double newTotalFulfilled = alreadyFulfilled + thisTransferAmount;
            if (newTotalFulfilled >= freshRequest.getNetTotal() - 0.001) {
                freshRequest.setForwardReferenceBill(currentBill);
                billController.save(freshRequest);
            }
        }
        floatTransferStarted = false;
        return "/cashier/fund_transfer_bill_print?faces-redirect=true";
    }

    public String settleWithdrawalFundBill() {
        if (currentBill == null) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (currentBill.getBillType() != BillType.WithdrawalFundBill) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (withdrawalCashBook == null) {
            JsfUtil.addErrorMessage("Please select a cashbook for this withdrawal");
            return "";
        }
        if (getCurrentBillPayments() == null || getCurrentBillPayments().isEmpty()) {
            JsfUtil.addErrorMessage("At least one withdrawal payment must be added before settlement");
            return "";
        }

        currentBill.setDepartment(sessionController.getDepartment());
        currentBill.setInstitution(sessionController.getInstitution());
        currentBill.setStaff(sessionController.getLoggedUser().getStaff());
        String deptId = billNumberGenerator.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.FUND_WITHDRAWAL_BILL);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_WITHDRAWAL_BILL);
        currentBill.setBillDate(new Date());
        currentBill.setBillTime(new Date());
        currentBill.setInsId(deptId);
        currentBill.setDeptId(deptId);

        Double netTotal = currentBill.getNetTotal();
        currentBill.setNetTotal(Math.abs(netTotal));
        currentBill.setTotal(Math.abs(netTotal));
        billController.save(currentBill);
        for (Payment p : getCurrentBillPayments()) {
            p.setBill(currentBill);
            p.setDepartment(sessionController.getDepartment());
            p.setInstitution(sessionController.getInstitution());
            p.setPaidValue(Math.abs(p.getPaidValue()));
            paymentController.save(p);
            drawerController.updateDrawerForIns(p);
            cashBookEntryController.writeCashBookEntryAtBankDeposit(p, withdrawalCashBook, currentBill);
        }
        return "/cashier/fund_withdrawal_bill_print?faces-redirect=true";
    }

    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="Sample Code Block">
    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="ShiftEndFundBill">
    public void refreshCashNetTotalForMenu() {
        findNonClosedShiftStartFundBillIsAvailable();
        fillPaymentsFromShiftStartToNow();
    }

    /**
     * No longer reachable from the UI (#24340 removed the "End Shift (OLD)" button on
     * cashier/index.xhtml, since it bypassed every handover/float-transfer guard). Kept
     * in place, unused, in case another institution's deployment still depends on it
     * directly — do not wire a button back to it without adding the same guards as
     * {@link #navigateToCreateShiftEndSummaryBillForHandover()}.
     */
    public String navigateToCreateShiftEndSummaryBill() {
        if (blockedByPendingNonCashSettlement("end your shift")) {
            return null;
        }
        resetClassVariables();
        findNonClosedShiftStartFundBillIsAvailable();
        fillPaymentsFromShiftStartToNow();
        if (nonClosedShiftStartFundBill != null) {
            currentBill = new Bill();
            currentBill.setBillType(BillType.ShiftEndFundBill);
            currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_END_BILL);
            currentBill.setBillClassType(BillClassType.Bill);
            currentBill.setReferenceBill(nonClosedShiftStartFundBill);
        } else {
            currentBill = null;
        }
        return "/cashier/shift_end_summery_bill?faces-redirect=true";
    }

    public String navigateToCreateShiftEndSummaryBillForHandover() {
        if (blockedByPendingNonCashSettlement("end your shift")) {
            return null;
        }
        resetClassVariables();
        Bill startBill = findNonClosedShiftStartFundBill(sessionController.getLoggedUser());
        nonClosedShiftStartFundBill = startBill;

        if (nonClosedShiftStartFundBill == null) {
            JsfUtil.addErrorMessage("No Shift to End");
            return null; // Early exit if no shift to end
        }

        // Read once — bypasses every pending-handover / pending-float-transfer guard below
        // when a hospital does not practice handover/float-transfer acceptance systematically (#22931).
        boolean allowShiftEndWithoutHandoverAcceptance = configOptionApplicationController
                .getBooleanValueByKey("Allow Shift End Without Handover Acceptance", false);

        // Guard: outgoing pending floats — bypassed when 'Allow Shift End Without Handover Acceptance' is true
        if (!allowShiftEndWithoutHandoverAcceptance
                && hasAtLeastOneFundTransferBillToReceive(sessionController.getLoggedUser(), null, null, null)) {
            JsfUtil.addErrorMessage("You have pending float transfers not yet accepted. Please cancel them or wait for the recipient to accept before closing your shift.");
            return null;
        }

        // Guard: incoming pending floats — bypassed when 'Allow Shift End Without Handover Acceptance' is true
        if (!allowShiftEndWithoutHandoverAcceptance
                && hasAtLeastOneFundTransferBillToReceive(null, null, sessionController.getLoggedUser(), null)) {
            JsfUtil.addErrorMessage("You have incoming float transfers awaiting your response. Please accept or decline them before closing your shift.");
            return null;
        }

        if (allowShiftEndWithoutHandoverAcceptance
                && (hasAtLeastOneFundTransferBillToReceive(sessionController.getLoggedUser(), null, null, null)
                || hasAtLeastOneFundTransferBillToReceive(null, null, sessionController.getLoggedUser(), null))) {
            JsfUtil.addInfoMessage("Warning: You are ending your shift while a float transfer is still pending.");
        }

        // Guard: outgoing pending handover — bypassed when 'Allow Shift End Without Handover Acceptance' is true
        if (!allowShiftEndWithoutHandoverAcceptance
                && hasAtLeastOneHandoverBillToReceive(sessionController.getLoggedUser(), null, null, null)) {
            JsfUtil.addErrorMessage("You have a handover awaiting acceptance by the recipient. Please wait for them to accept before closing your shift.");
            return null;
        }

        if (allowShiftEndWithoutHandoverAcceptance
                && hasAtLeastOneHandoverBillToReceive(sessionController.getLoggedUser(), null, null, null)) {
            JsfUtil.addInfoMessage("Warning: You are ending your shift while a handover is still pending acceptance by the recipient.");
        }

        // Guard: incoming pending handover — bypassed when 'Allow Shift End Without Handover Acceptance' is true
        if (!allowShiftEndWithoutHandoverAcceptance
                && hasAtLeastOneHandoverBillToReceive(null, null, sessionController.getLoggedUser(), null)) {
            JsfUtil.addErrorMessage("You have a pending handover to accept. Please accept it before closing your shift.");
            return null;
        }

        // Validate pending transactions before allowing shift end
        fillFundTransferBillsForMeToReceive();

        // Check for pending fund transfers that must be collected first — bypassed when
        // 'Allow Shift End Without Handover Acceptance' is true (#22931)
        if (!allowShiftEndWithoutHandoverAcceptance
                && fundTransferBillsToReceive != null && !fundTransferBillsToReceive.isEmpty()) {
            JsfUtil.addErrorMessage("Please collect funds transferred to you before closing.");
            return null;
        }

        // Configuration-based validations
        boolean mustReceiveAllFundTransfersBeforeClosingShift = configOptionApplicationController
                .getBooleanValueByKey("Must Receive All Fund Transfers Before Closing Shift", false);
        boolean mustWaitUntilOtherUserAcceptsAllFundTransfersBeforeClosingShift = configOptionApplicationController
                .getBooleanValueByKey("Must Wait Until Other User Accepts All Fund Transfers Before Closing Shift", false);
        boolean mustReceiveAllHandoversBeforeClosingShift = configOptionApplicationController
                .getBooleanValueByKey("Must Receive All Handovers Before Closing Shift", false);
        boolean mustWaitUntilOtherUserAcceptsAllHandoversBeforeClosingShift = configOptionApplicationController
                .getBooleanValueByKey("Must Wait Until Other User Accepts All Handovers Before Closing Shift", false);

        if (!allowShiftEndWithoutHandoverAcceptance && mustReceiveAllFundTransfersBeforeClosingShift) {
            boolean haveFundTransfersForMeToReceive = hasAtLeastOneFundTransferBillToReceive(null, null, sessionController.getLoggedUser(), null);
            if (haveFundTransfersForMeToReceive) {
                JsfUtil.addErrorMessage("There are Fund Transfers for you to receive. Please accept them before closing the shift.");
                return null;
            }
        }

        if (!allowShiftEndWithoutHandoverAcceptance && mustWaitUntilOtherUserAcceptsAllFundTransfersBeforeClosingShift) {
            boolean haveFundTransfersToBeReceived = hasAtLeastOneFundTransferBillToReceive(sessionController.getLoggedUser(), null, null, null);
            if (haveFundTransfersToBeReceived) {
                JsfUtil.addErrorMessage("There are Fund Transfers you have created yet to be received by another user. Please ask the other user to accept them. Until they accept your fund transfers, you can not close your shift.");
                return null;
            }
        }

        if (!allowShiftEndWithoutHandoverAcceptance && mustReceiveAllHandoversBeforeClosingShift) {
            boolean haveHandoversForMeToReceive = hasAtLeastOneHandoverBillToReceive(null, null, sessionController.getLoggedUser(), null);
            if (haveHandoversForMeToReceive) {
                JsfUtil.addErrorMessage("There are Handovers for you to receive. Please accept them before closing the shift.");
                return null;
            }
        }

        if (!allowShiftEndWithoutHandoverAcceptance && mustWaitUntilOtherUserAcceptsAllHandoversBeforeClosingShift) {
            boolean haveHandoversToBeReceived = hasAtLeastOneHandoverBillToReceive(sessionController.getLoggedUser(), null, null, null);
            if (haveHandoversToBeReceived) {
                JsfUtil.addErrorMessage("There are Handovers you have created yet to be received by another user. Please ask the other user to accept them. Until they accept your handovers, you can not close your shift.");
                return null;
            }
        }

        // Initializing the current bill with relevant details
        currentBill = new Bill();
        currentBill.setBillType(BillType.ShiftEndFundBill);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_END_BILL);
        currentBill.setBillClassType(BillClassType.Bill);
        currentBill.setReferenceBill(nonClosedShiftStartFundBill);

        // Fetching payments from various sources
        List<Payment> shiftPayments = fetchPaymentsFromShiftStartToEndByDateAndDepartment(startBill, null);
        if (shiftPayments != null) {
            shiftPayments.stream()
                    .forEach(p -> p.setTransientPaymentHandover(PaymentHandover.USER_COLLECTED));
        }

        List<Payment> shiftFloats = fetchShiftFloatsFromShiftStartToEnd(startBill, null, sessionController.getLoggedUser());
        if (shiftFloats != null) {
            shiftFloats.stream()
                    .forEach(p -> p.setTransientPaymentHandover(PaymentHandover.FLOATS));
        }

        List<Payment> othersPayments = fetchAllPaymentInMyHold(startBill, sessionController.getLoggedUser());
        if (othersPayments != null) {
            othersPayments.stream()
                    .forEach(p -> p.setTransientPaymentHandover(PaymentHandover.OTHER_USERS_COLLECTED_AND_HANDED_OVER));
        }

        List<Payment> bankPayments = fetchBankPayments(startBill, null, sessionController.getLoggedUser());

        Set<Payment> uniquePaymentSet = new HashSet<>();
        if (shiftPayments != null) {
            uniquePaymentSet.addAll(shiftPayments);
        }
        if (shiftFloats != null) {
            uniquePaymentSet.addAll(shiftFloats);
        }
        if (othersPayments != null) {
            uniquePaymentSet.addAll(othersPayments);
        }
        if (bankPayments != null) {
            uniquePaymentSet.addAll(bankPayments);
        }

        List<Payment> allUniquePayments = new ArrayList<>(uniquePaymentSet);

        bundle = new ReportTemplateRowBundle();
        bundle.setDenominations(sessionController.findDefaultDenominations());
        boolean selectAllHandoverPayments = configOptionApplicationController.getBooleanValueByKey("Select All Payments for Handovers", handoverValuesCreated);
        if (selectAllHandoverPayments) {
            bundle = generatePaymentBundleForHandovers(nonClosedShiftStartFundBill,
                    null,
                    allUniquePayments,
                    PaymentSelectionMode.SELECT_ALL_FOR_HANDOVER_CREATION
            );
        } else {
            bundle = generatePaymentBundleForHandovers(nonClosedShiftStartFundBill,
                    null,
                    allUniquePayments,
                    PaymentSelectionMode.SELECT_NONE_FOR_HANDOVER_CREATION
            );
        }

        bundle.setUser(sessionController.getLoggedUser());
        bundle.aggregateTotalsFromAllChildBundles();
        bundle.setDenominationTransactions(denominationTransactionController.createDefaultDenominationTransaction());
        bundle.collectDepartments();

        return "/cashier/shift_end_for_handover?faces-redirect=true";
    }

    public String navigateToHandoverCreateBill() {
        if (blockedByPendingNonCashSettlement("create a handover")) {
            return null;
        }
        // Check if handover is restricted until shift is started
        if (configOptionApplicationController.getBooleanValueByKey("Restrict Handover Until Shift Start", false)) {
            findNonClosedShiftStartFundBillIsAvailable();
            if (getNonClosedShiftStartFundBill() == null) {
                JsfUtil.addStartShiftFirstMessageForRedirect();
                return "/cashier/index?faces-redirect=true";
            }
        }

        resetClassVariables();
        handoverValuesCreated = false;
        findNonClosedShiftStartFundBillIsAvailable();
        fillPaymentsFromViewHandoverAcceptBillOld();
        currentBill = new Bill();
        currentBill.setBillType(BillType.CashHandoverCreateBill);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE);
        currentBill.setBillClassType(BillClassType.PreBill);
        currentBill.setReferenceBill(null);
        return "/cashier/handover_start?faces-redirect=true";
    }

    public String navigateToHandoverCreateBillForCurrentShift() {
        if (blockedByPendingNonCashSettlement("create a handover")) {
            return null;
        }
        resetClassVariables();
        Bill startBill = fetchNonClosedShiftStartFundBill();
        bundle = new ReportTemplateRowBundle();
        if (startBill == null) {
            JsfUtil.addErrorMessage("Shift not yet started.");
            return null;
        }

        List<Payment> shiftPayments = fetchPaymentsFromShiftStartToEndByDateAndDepartment(startBill, startBill.getReferenceBill());
        if (shiftPayments != null) {
            shiftPayments.stream()
                    .forEach(p -> p.setTransientPaymentHandover(PaymentHandover.USER_COLLECTED));
        }

        List<Payment> shiftFloats = fetchShiftFloatsFromShiftStartToEnd(startBill, startBill.getReferenceBill(), sessionController.getLoggedUser());
        if (shiftFloats != null) {
            shiftFloats.stream()
                    .forEach(p -> p.setTransientPaymentHandover(PaymentHandover.FLOATS));
        }

        List<Payment> othersPayments = fetchAllPaymentInMyHold(startBill, sessionController.getLoggedUser());
        if (othersPayments != null) {
            othersPayments.stream()
                    .forEach(p -> p.setTransientPaymentHandover(PaymentHandover.OTHER_USERS_COLLECTED_AND_HANDED_OVER));
        }

        // Fund transfer payments (float-out / float-in between users):
        // FUND_TRANSFER_BILL payments have currentHolder=NULL (cash left the sender's drawer),
        // so fetchAllPaymentInMyHold() never returns them. Fetch them separately by creater.
        // FUND_TRANSFER_RECEIVED_BILL payments are already in othersPayments via currentHolder,
        // but including them here too is safe — the Set deduplicates.
        List<Payment> fundTransferPayments = fetchFundTransferPaymentsForShift(startBill, startBill.getReferenceBill(), sessionController.getLoggedUser());

        Set<Payment> uniquePaymentSet = new HashSet<>();

        if (shiftPayments != null) {
            uniquePaymentSet.addAll(shiftPayments);
        }
        if (shiftFloats != null) {
            uniquePaymentSet.addAll(shiftFloats);
        }
        if (othersPayments != null) {
            uniquePaymentSet.addAll(othersPayments);
        }
        if (fundTransferPayments != null) {
            uniquePaymentSet.addAll(fundTransferPayments);
        }

        List<Payment> allUniquePayments = new ArrayList<>(uniquePaymentSet);
        boolean selectAllHandoverPayments = configOptionApplicationController.getBooleanValueByKey("Select all payments by default for Handing over of the shift.", false);

        // Pass the locally fetched startBill (not the class field nonClosedShiftStartFundBill,
        // which is null at this point after resetClassVariables()). The startBill is needed
        // inside generatePaymentBundleForHandovers to identify the shift owner so that
        // FUND_TRANSFER_BILL payments where floatRecipient == shiftOwner are correctly
        // treated as incoming transfers and excluded from cashFloatOutAcc (fix for #20719).
        if (selectAllHandoverPayments) {
            bundle = generatePaymentBundleForHandovers(startBill,
                    null,
                    allUniquePayments,
                    PaymentSelectionMode.SELECT_ALL_FOR_HANDOVER_CREATION
            );
        } else {
            bundle = generatePaymentBundleForHandovers(startBill,
                    null,
                    allUniquePayments,
                    PaymentSelectionMode.SELECT_NONE_FOR_HANDOVER_CREATION
            );
        }

        bundle.setUser(sessionController.getLoggedUser());
        bundle.setStartBill(startBill);
        bundle.selectAllChildBundles();
//        bundle.aggregateTotalsFromAllChildBundles();
        bundle.setDenominationTransactions(denominationTransactionController.createDefaultDenominationTransaction());
        bundle.sortByDateInstitutionSiteDepartmentType();

        bundle.setPatientDepositsAreConsideredInHandingover(getPatientDepositsAreConsideredInHandingover());
        bundle.calculateTotalsByChildBundlesForHandover();
        return "/cashier/handover_start_all?faces-redirect=true";
    }

    public String navigateToRecordShiftEndCash() {
        resetClassVariables();
        Bill startBill = fetchNonClosedShiftStartFundBill();
        if (startBill == null) {
            JsfUtil.addErrorMessage("Shift not yet started.");
            return null;
        }

        // Same payment-gathering steps as navigateToHandoverCreateBillForSelectedShift() —
        // this is what computes the *HandoverValue figures (cashHandoverValue,
        // cardHandoverValue, ...) and hasXxxTransaction flags per payment method for the
        // shift, which this screen shows as the "Expected" reference value next to what
        // the cashier actually declares.
        List<Payment> shiftPayments = fetchPaymentsFromShiftStartToEndByDateAndDepartment(startBill, startBill.getReferenceBill());
        if (shiftPayments != null) {
            shiftPayments.stream()
                    .forEach(p -> p.setTransientPaymentHandover(PaymentHandover.USER_COLLECTED));
        }
        List<Payment> shiftFloats = fetchShiftFloatsFromShiftStartToEnd(startBill, startBill.getReferenceBill(), sessionController.getLoggedUser());
        if (shiftFloats != null) {
            shiftFloats.stream()
                    .forEach(p -> p.setTransientPaymentHandover(PaymentHandover.FLOATS));
        }
        List<Payment> othersPayments = fetchAllPaymentInMyHold(startBill, sessionController.getLoggedUser());
        if (othersPayments != null) {
            othersPayments.stream()
                    .forEach(p -> p.setTransientPaymentHandover(PaymentHandover.OTHER_USERS_COLLECTED_AND_HANDED_OVER));
        }
        // Fund transfer payments (float-out / float-in between users) change the cash this
        // user should physically have, same as navigateToHandoverCreateBillForCurrentShift().
        List<Payment> fundTransferPayments = fetchFundTransferPaymentsForShift(startBill, startBill.getReferenceBill(), sessionController.getLoggedUser());

        Set<Payment> uniquePaymentSet = new HashSet<>();
        if (shiftPayments != null) {
            uniquePaymentSet.addAll(shiftPayments);
        }
        if (shiftFloats != null) {
            uniquePaymentSet.addAll(shiftFloats);
        }
        if (othersPayments != null) {
            uniquePaymentSet.addAll(othersPayments);
        }
        if (fundTransferPayments != null) {
            uniquePaymentSet.addAll(fundTransferPayments);
        }
        List<Payment> allUniquePayments = new ArrayList<>(uniquePaymentSet);

        bundle = generatePaymentBundleForHandovers(startBill,
                startBill.getReferenceBill(),
                allUniquePayments,
                PaymentSelectionMode.SELECT_ALL_FOR_HANDOVER_CREATION
        );
        bundle.setUser(sessionController.getLoggedUser());
        bundle.setStartBill(startBill);
        bundle.setDenominations(sessionController.findDefaultDenominations());
        bundle.selectAllChildBundles();
        // Aggregates *Value/*HandoverValue and hasXxxTransaction from the child bundles
        // without the "zero cashHandoverValue until counted" sync rule that
        // calculateTotalsByChildBundlesForHandover() applies for the separate handover
        // flow — here cashHandoverValue is wanted as the system-expected reference figure.
        bundle.aggregateTotalsFromAllChildBundles();
        // aggregateTotalsFromAllChildBundles() deliberately skips float rows (isFloatRow()),
        // so the net fund-transfer cash adjustment above has to be folded in separately —
        // otherwise a float sent/received mid-shift would silently drop out of the
        // expected cash figure this screen shows.
        double netFloatCash = 0.0;
        if (bundle.getBundles() != null) {
            for (ReportTemplateRowBundle childBundle : bundle.getBundles()) {
                if (childBundle.isFloatRow()) {
                    netFloatCash += childBundle.getCashHandoverValue();
                }
            }
        }
        if (netFloatCash != 0.0) {
            bundle.setCashValue(bundle.getCashValue() + netFloatCash);
            bundle.setCashHandoverValue(bundle.getCashHandoverValue() + netFloatCash);
        }

        boolean requireDenominationBreakdown = configOptionApplicationController.getBooleanValueByKey(
                "Shift End Cash Handover - Require Denomination Breakdown", false);
        if (requireDenominationBreakdown) {
            bundle.setDenominationTransactions(denominationTransactionController.createDefaultDenominationTransaction());
        } else {
            bundle.setDenominationTransactions(bundle.createLumpSumCashHandoverTransaction());
        }
        bundle.setPaymentMethodHandoverTransactions(bundle.createPaymentMethodHandoverTransactions());

        ShiftHandoverReceipt handoverReceipt = ShiftHandoverReceipt.fromBundle(bundle, startBill);
        Drawer drawer = sessionController.getLoggedUserDrawer();
        if (drawer != null) {
            handoverReceipt.setDrawerName(drawer.getName());
        }
        bundle.setShiftHandoverReceipt(handoverReceipt);

        return "/cashier/shift_end_cash_in_hand?faces-redirect=true";
    }

    public String navigateToHandoverCreateBillForSelectedPeriod() {
        if (blockedByPendingNonCashSettlement("create a handover")) {
            return null;
        }
        // Check if handover is restricted until shift is started
        if (configOptionApplicationController.getBooleanValueByKey("Restrict Handover Until Shift Start", false)) {
            findNonClosedShiftStartFundBillIsAvailable();
            if (getNonClosedShiftStartFundBill() == null) {
                JsfUtil.addStartShiftFirstMessageForRedirect();
                return "/cashier/index?faces-redirect=true";
            }
        }

        return "/cashier/handover_start_for_period?faces-redirect=true";
    }

    public void processToHandoverCreateBillForSelectedPeriod() {
        resetClassVariables();
        findNonClosedShiftStartFundBillIsAvailable();
        handoverValuesCreated = false;
        bundle = new ReportTemplateRowBundle();
        bundle.setDenominations(sessionController.findDefaultDenominations());

        List<Payment> shiftPayments = fetchPaymentsFromShiftStartToEndByDateAndDepartment(fromDate, toDate, sessionController.getLoggedUser());
        List<Payment> shiftFloats = fetchShiftFloatsFromShiftStartToEnd(fromDate, toDate, sessionController.getLoggedUser());
        List<Payment> othersPayments = fetchAllPaymentInMyHold(fromDate, toDate, sessionController.getLoggedUser());

        Set<Payment> uniquePaymentSet = new HashSet<>();
        if (shiftPayments != null) {
            uniquePaymentSet.addAll(shiftPayments);
        }
        if (shiftFloats != null) {
            uniquePaymentSet.addAll(shiftFloats);
        }
        if (othersPayments != null) {
            uniquePaymentSet.addAll(othersPayments);
        }

        List<Payment> allUniquePayments = new ArrayList<>(uniquePaymentSet);

        boolean selectAllHandoverPayments = configOptionApplicationController.getBooleanValueByKey("Select all payments by default for Handing over of the shift.", false);

        if (selectAllHandoverPayments) {
            bundle = generatePaymentBundleForHandovers(nonClosedShiftStartFundBill,
                    null,
                    allUniquePayments,
                    PaymentSelectionMode.SELECT_ALL_FOR_HANDOVER_CREATION
            );
        } else {
            bundle = generatePaymentBundleForHandovers(nonClosedShiftStartFundBill,
                    null,
                    allUniquePayments,
                    PaymentSelectionMode.SELECT_NONE_FOR_HANDOVER_CREATION
            );
        }
        bundle.setUser(sessionController.getLoggedUser());
        bundle.aggregateTotalsFromAllChildBundles();
        bundle.setDenominationTransactions(denominationTransactionController.createDefaultDenominationTransaction());
        bundle.setCashHandoverValue(0.0);
    }

    public String navigateToHandoverCreateBillForSelectedShift(Bill startBill) {
        if (blockedByPendingNonCashSettlement("create a handover")) {
            return null;
        }
        resetClassVariables();
        handoverValuesCreated = false;
        bundle = new ReportTemplateRowBundle();
        bundle.setDenominations(sessionController.findDefaultDenominations());

        List<Payment> shiftPayments = fetchPaymentsFromShiftStartToEndByDateAndDepartment(startBill, startBill.getReferenceBill());
        if (shiftPayments != null) {
            shiftPayments.stream()
                    .forEach(p -> p.setTransientPaymentHandover(PaymentHandover.USER_COLLECTED));
        }

        List<Payment> shiftFloats = fetchShiftFloatsFromShiftStartToEnd(startBill, startBill.getReferenceBill(), sessionController.getLoggedUser());
        if (shiftFloats != null) {
            shiftFloats.stream()
                    .forEach(p -> p.setTransientPaymentHandover(PaymentHandover.FLOATS));
        }

        List<Payment> othersPayments = fetchAllPaymentInMyHold(startBill, sessionController.getLoggedUser());
        if (othersPayments != null) {
            othersPayments.stream()
                    .forEach(p -> p.setTransientPaymentHandover(PaymentHandover.OTHER_USERS_COLLECTED_AND_HANDED_OVER));
        }

        Set<Payment> uniquePaymentSet = new HashSet<>();

        if (shiftPayments != null) {
            uniquePaymentSet.addAll(shiftPayments);
        }
        if (shiftFloats != null) {
            uniquePaymentSet.addAll(shiftFloats);
        }
        if (othersPayments != null) {
            uniquePaymentSet.addAll(othersPayments);
        }

        List<Payment> allUniquePayments = new ArrayList<>(uniquePaymentSet);
        boolean selectAllHandoverPayments = configOptionApplicationController.getBooleanValueByKey("Select all payments by default for Handing over of the shift.", false);

        if (selectAllHandoverPayments) {
            bundle = generatePaymentBundleForHandovers(startBill,
                    startBill.getReferenceBill(),
                    allUniquePayments,
                    PaymentSelectionMode.SELECT_ALL_FOR_HANDOVER_CREATION
            );
        } else {
            bundle = generatePaymentBundleForHandovers(startBill,
                    startBill.getReferenceBill(),
                    allUniquePayments,
                    PaymentSelectionMode.SELECT_NONE_FOR_HANDOVER_CREATION
            );
        }
//        bundle = generatePaymentsFromShiftStartToEndToEnterToCashbookFilteredByDateAndDepartment(startBill, startBill.getReferenceBill());
        bundle.setUser(sessionController.getLoggedUser());

        bundle.setDenominations(sessionController.findDefaultDenominations());
        bundle.prepareDenominations();
        bundle.selectAllChildBundles();
        bundle.aggregateTotalsFromAllChildBundles();
//        currentBill = new Bill();
//        currentBill.setBillType(BillType.CashHandoverCreateBill);
//        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE);
//        currentBill.setBillClassType(BillClassType.PreBill);
//        currentBill.setReferenceBill(null);
        return "/cashier/handover_start_all?faces-redirect=true";
    }

    public String navigateToMyShifts() {
        bundle = new ReportTemplateRowBundle();
        fillMyUncompletedShifts(10);
        return "/cashier/my_shifts?faces-redirect=true";
    }

// Original method (kept as-is)
    public void fillMyShifts() {
        fillShifts(null, null, fromDate, toDate, sessionController.getLoggedUser());
    }

// New overloaded method with BillTypeAtomic parameter
    public void fillShifts(Integer count, Boolean completed, Date fromDate, Date toDate, WebUser paramUser, BillTypeAtomic billTypeAtomic) {
        bundle = new ReportTemplateRowBundle();
        String jpql = "Select new com.divudi.core.data.ReportTemplateRow(b) "
                + " from Bill b "
                + " where b.retired=:ret "
                + " and b.billTypeAtomic=:bta ";

        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("bta", billTypeAtomic);

        if (completed != null) {
            jpql += " and b.referenceBill.completed=:completed ";
            params.put("completed", completed);
        }

        if (paramUser != null) {
            jpql += " and b.creater=:user ";
            params.put("user", paramUser);
        }

        if (fromDate != null && toDate != null) {
            jpql += " and b.createdAt between :fd and :td ";
            params.put("fd", fromDate);
            params.put("td", toDate);
        }

        jpql += " order by b.id ";
        List<ReportTemplateRow> rows;

        if (count != null) {
            rows = (List<ReportTemplateRow>) billFacade.findLightsByJpql(jpql, params, TemporalType.TIMESTAMP, count);
        } else {
            rows = (List<ReportTemplateRow>) billFacade.findLightsByJpql(jpql, params, TemporalType.TIMESTAMP);
        }
        bundle.setReportTemplateRows(rows);
    }

// Existing method modified to call the new one
    public void fillShifts(Integer count, Boolean completed, Date fromDate, Date toDate, WebUser paramUser) {
        fillShifts(count, completed, fromDate, toDate, paramUser, BillTypeAtomic.FUND_SHIFT_START_BILL);
    }

    public void fillMyShifts(Integer count) {
        fillShifts(count, null, null, null, sessionController.getLoggedUser());
    }

    public void fillMyUncompletedShifts(Integer count) {
        fillShifts(count, false, null, null, sessionController.getLoggedUser());
    }

    public void fillMyCompletedShifts() {
        fillShifts(null, true, fromDate, toDate, sessionController.getLoggedUser());
    }

    public void fillMyUncompletedShifts() {
        fillShifts(null, false, fromDate, toDate, sessionController.getLoggedUser());
    }

    public void fillUserShifts() {
        fillShifts(null, null, null, null, user);
    }

    public void fillShiftEndCash() {
        fillShifts(null, null, null, null, user, BillTypeAtomic.FUND_SHIFT_END_CASH_RECORD);
    }

    public void fillUserCompletedShifts() {
        fillShifts(null, true, fromDate, toDate, user);
    }

    public void fillUserUncompletedShifts() {
        fillShifts(null, false, fromDate, toDate, user);
    }

    public String navigateToDayEndSummary() {
        return "/analytics/day_end_summery?faces-redirect=true";
    }

    public void processDayEndSummary() {
        resetClassVariables();
        fillPaymentsForDateRange();
        createPaymentSummery();

    }

    private void createPaymentSummery() {

        if (paymentsFromShiftSratToNow == null) {
            return;
        }
        paymentSummaryBundle = new ReportTemplateRowBundle();
        Map<String, Double> aggregatedPayments = new HashMap<>();
        Map<String, ReportTemplateRow> keyMap = new HashMap<>();

        for (Payment p : paymentsFromShiftSratToNow) {

            if (p == null || p.getBill() == null) {
                continue; // Skip this iteration if p or p.getBill() is null
            }

            ReportTemplateRow row = new ReportTemplateRow();

            if (p.getBill().getCategory() != null) {
                row.setCategory(p.getBill().getCategory());
            }

            if (p.getBill().getBillTypeAtomic() != null) {
                row.setBillTypeAtomic(p.getBill().getBillTypeAtomic());

                if (p.getBill().getBillTypeAtomic().getServiceType() != null) {
                    row.setServiceType(p.getBill().getBillTypeAtomic().getServiceType());
                }
            }

            if (p.getBill().getCreditCompany() != null) {
                row.setCreditCompany(p.getBill().getCreditCompany());
            }

            if (p.getBill().getToDepartment() != null) {
                row.setToDepartment(p.getBill().getToDepartment());
            }

            row.setRowValue(p.getPaidValue());

            String keyString = row.getCustomKey();

            if (keyString != null) {
                keyMap.putIfAbsent(keyString, row);
                aggregatedPayments.merge(keyString, p.getPaidValue(), Double::sum);
            }

        }

        List<ReportTemplateRow> rows = aggregatedPayments.entrySet().stream().map(entry -> {
            ReportTemplateRow row = keyMap.get(entry.getKey());

            if (row != null) {
                row.setRowValue(entry.getValue());
            }

            return row;
        }).collect(Collectors.toList());

        getPaymentSummaryBundle().getReportTemplateRows().addAll(rows);

    }

    public String navigateToViewShiftSratToNow(Bill startBill) {
        resetClassVariables();
        if (startBill == null) {
            JsfUtil.addErrorMessage("No Start Bill");
            return null;
        }
        if (startBill.getCreater() == null) {
            JsfUtil.addErrorMessage("No User");
            return null;
        }
        nonClosedShiftStartFundBill = startBill;
        fillPaymentsFromShiftStartToNow(startBill, startBill.getCreater());
        return "/cashier/shift_end_summery_bill_of_selected_user?faces-redirect=true";
    }

    public String navigateToViewShiftSrartToEnd(Bill startBill) {
        resetClassVariables();
        if (startBill == null) {
            JsfUtil.addErrorMessage("No Start Bill");
            return null;
        }
        if (startBill.getCreater() == null) {
            JsfUtil.addErrorMessage("No User");
            return null;
        }
        Bill endBill;
        if (startBill.getReferenceBill() == null) {
            JsfUtil.addErrorMessage("No Start Bill");
            return null;
        }
        endBill = startBill.getReferenceBill();
        nonClosedShiftStartFundBill = startBill;
        fillPaymentsFromShiftStartToEnd(startBill, endBill, startBill.getCreater());
        return "/cashier/shift_end_summery_bill_of_selected_user?faces-redirect=true";
    }

    @Deprecated
    public String navigateToCreateShiftEndSummaryBillByBills() {
        if (blockedByPendingNonCashSettlement("end your shift")) {
            return null;
        }
        resetClassVariables();
        findNonClosedShiftStartFundBillIsAvailable();
        fillBillsFromShiftStartToNow();
        fillPaymentsFromShiftStartToNow();
        if (nonClosedShiftStartFundBill != null) {
            currentBill = new Bill();
            currentBill.setBillType(BillType.ShiftEndFundBill);
            currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_END_BILL);
            currentBill.setBillClassType(BillClassType.Bill);
            currentBill.setReferenceBill(nonClosedShiftStartFundBill);
        } else {
            currentBill = null;
        }
        return "/cashier/shift_end_summery_bill_by_bills?faces-redirect=true";
    }

    public void fillPaymentsFromShiftStartToNow() {
        paymentsFromShiftSratToNow = new ArrayList<>();
        if (nonClosedShiftStartFundBill == null) {
            return;
        }
        String jpql = "SELECT p "
                + "FROM Payment p JOIN p.bill b "
                + "WHERE p.creater = :cr "
                + "AND p.retired = :ret "
                + "AND b.id > :cid "
                + "AND p.cashbookEntryStated = :started "
                + "ORDER BY b.id DESC";
        Map<String, Object> m = new HashMap<>();
        m.put("started", false);
        m.put("cr", nonClosedShiftStartFundBill.getCreater());
        m.put("ret", false);
        m.put("cid", nonClosedShiftStartFundBill.getId());
        paymentsFromShiftSratToNow = paymentFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);

//        paymentMethodValues = new PaymentMethodValues(PaymentMethod.values());
        atomicBillTypeTotalsByPayments = new AtomicBillTypeTotals();
        for (Payment p : paymentsFromShiftSratToNow) {
            if (p.getBill().getBillTypeAtomic() == null) {
            } else {
                atomicBillTypeTotalsByPayments.addOrUpdateAtomicRecord(p.getBill().getBillTypeAtomic(), p.getPaymentMethod(), p.getPaidValue());
            }
            //            calculateBillValuesFromBillTypes(p);
        }
//        calculateTotalFundsFromShiftStartToNow();
        financialReportByPayments = new FinancialReport(atomicBillTypeTotalsByPayments);

    }

    public void fillPaymentsFromViewHandoverAcceptBillOld() {
        paymentsFromShiftSratToNow = new ArrayList<>();
        Map<String, Object> m = new HashMap<>();
        String jpql = "SELECT p "
                + "FROM Payment p "
                + "WHERE p.retired = :ret "
                + "AND p.handoverCreatedBill = :hcb ";
        m.put("hcb", selectedBill);

        jpql += "ORDER BY p.id DESC";

        m.put("ret", false);
        paymentsFromShiftSratToNow = paymentFacade.findByJpql(jpql, m);

        atomicBillTypeTotalsByPayments = new AtomicBillTypeTotals();
        currentBillPayments = paymentsFromShiftSratToNow;
        Set<Department> uniqueDepartments = new HashSet<>();
        Set<LocalDate> uniqueDates = new HashSet<>();

        for (Payment p : paymentsFromShiftSratToNow) {
            Bill bill = p.getBill();
            if (bill == null) {
                continue;
            }

            if (bill.getBillTypeAtomic() == null) {
            } else {
                Department dept = bill.getDepartment();
                if (dept != null) {
                    uniqueDepartments.add(dept);
                } else {
                }

                if (p.getCreatedAt() != null) {
                    LocalDate createdDateOnly = p.getCreatedAt().toInstant()
                            .atZone(ZoneId.systemDefault())
                            .toLocalDate();
                    uniqueDates.add(createdDateOnly);
                } else {
                }

                atomicBillTypeTotalsByPayments.addOrUpdateAtomicRecord(bill.getBillTypeAtomic(), p.getPaymentMethod(), p.getPaidValue());
            }
        }

        cashbookDepartments = new ArrayList<>(uniqueDepartments);

        // Convert Set<LocalDate> to List<Date>
        cashbookDates = new ArrayList<>();
        for (LocalDate localDate : uniqueDates) {
            Date date = Date.from(localDate.atStartOfDay(ZoneId.systemDefault()).toInstant());
            cashbookDates.add(date); // Add converted Date to the list
        }

        financialReportByPayments = new FinancialReport(atomicBillTypeTotalsByPayments);
    }

    public void fillPaymentsFromShiftStartToNowNotYetStartedToEntereToCashbook() {
        paymentsFromShiftSratToNow = new ArrayList<>();
        if (nonClosedShiftStartFundBill == null) {
            return;
        }
        Map<String, Object> m = new HashMap<>();
        String jpql = "SELECT p "
                + "FROM Payment p JOIN p.bill b "
                + "WHERE p.creater = :cr "
                + "AND p.retired = :ret "
                + "AND b.id > :cid "
                + "AND p.cashbookEntryStated = :started "
                + "ORDER BY b.id DESC";
        m.put("started", false);
        m.put("cr", nonClosedShiftStartFundBill.getCreater());
        m.put("ret", false);
        m.put("cid", nonClosedShiftStartFundBill.getId());
        paymentsFromShiftSratToNow = paymentFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);

        atomicBillTypeTotalsByPayments = new AtomicBillTypeTotals();

        Set<Department> uniqueDepartments = new HashSet<>();
        Set<LocalDate> uniqueDates = new HashSet<>();

        for (Payment p : paymentsFromShiftSratToNow) {
            Bill bill = p.getBill();
            if (bill == null) {
                continue;
            }

            if (bill.getBillTypeAtomic() == null) {
            } else {
                Department dept = bill.getDepartment();
                if (dept != null) {
                    uniqueDepartments.add(dept);
                } else {
                }

                if (p.getCreatedAt() != null) {
                    LocalDate createdDateOnly = p.getCreatedAt().toInstant()
                            .atZone(ZoneId.systemDefault())
                            .toLocalDate();
                    uniqueDates.add(createdDateOnly);
                } else {
                }

                atomicBillTypeTotalsByPayments.addOrUpdateAtomicRecord(bill.getBillTypeAtomic(), p.getPaymentMethod(), p.getPaidValue());
            }
        }

        cashbookDepartments = new ArrayList<>(uniqueDepartments);

        // Convert Set<LocalDate> to List<Date>
        cashbookDates = new ArrayList<>();
        for (LocalDate localDate : uniqueDates) {
            Date date = Date.from(localDate.atStartOfDay(ZoneId.systemDefault()).toInstant());
            cashbookDates.add(date); // Add converted Date to the list
        }

        financialReportByPayments = new FinancialReport(atomicBillTypeTotalsByPayments);
    }

    public List<Payment> fillPaymentsFromViewHandoverAcceptBill() {
        List<Payment> paymts = new ArrayList<>();
        Map<String, Object> m = new HashMap<>();
        String jpql = "SELECT p "
                + "FROM Payment p "
                + "WHERE p.retired = :ret "
                + "AND p.handoverCreatedBill = :hcb ";
        m.put("hcb", selectedBill);

        jpql += "ORDER BY p.id DESC";

        m.put("ret", false);
        paymts = paymentFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);
        return paymts;

//        atomicBillTypeTotalsByPayments = new AtomicBillTypeTotals();
//        currentBillPayments = paymts;
//        Set<Department> uniqueDepartments = new HashSet<>();
//        Set<LocalDate> uniqueDates = new HashSet<>();
//
//        for (Payment p : paymts) {
//            Bill bill = p.getBill();
//            if (bill == null) {
//                continue;
//            }
//
//            if (bill.getBillTypeAtomic() == null) {
//            } else {
//                Department dept = bill.getDepartment();
//                if (dept != null) {
//                    uniqueDepartments.add(dept);
//                } else {
//                }
//
//                if (p.getCreatedAt() != null) {
//                    LocalDate createdDateOnly = p.getCreatedAt().toInstant()
//                            .atZone(ZoneId.systemDefault())
//                            .toLocalDate();
//                    uniqueDates.add(createdDateOnly);
//                } else {
//                }
//
//                atomicBillTypeTotalsByPayments.addOrUpdateAtomicRecord(bill.getBillTypeAtomic(), p.getPaymentMethod(), p.getPaidValue());
//            }
//        }
//
//        cashbookDepartments = new ArrayList<>(uniqueDepartments);
//
//        // Convert Set<LocalDate> to List<Date>
//        cashbookDates = new ArrayList<>();
//        for (LocalDate localDate : uniqueDates) {
//            Date date = Date.from(localDate.atStartOfDay(ZoneId.systemDefault()).toInstant());
//            cashbookDates.add(date); // Add converted Date to the list
//        }
//
//        financialReportByPayments = new FinancialReport(atomicBillTypeTotalsByPayments);
    }

    public void fillPaymentsFromShiftStartToNowNotYetStartedToEntereToCashbookFilteredByDateAndDepartment() {
        paymentsFromShiftSratToNow = new ArrayList<>();
        if (nonClosedShiftStartFundBill == null) {
            return;
        }
        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.CASH_IN));
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.CASH_OUT));

        Map<String, Object> m = new HashMap<>();
        String jpql = "SELECT p FROM Payment p JOIN p.bill b "
                + "WHERE p.creater = :cr "
                + "AND p.retired = :ret "
                + "AND b.id > :cid "
                + "AND b.billTypeAtomic IN :btas "
                + "AND p.cashbookEntryStated = :started "
                + "AND FUNCTION('DATE', p.createdAt) = :createdDate "
                + "AND b.department = :dept "
                + "ORDER BY b.id DESC";

        m.put("dept", cashbookDepartment);
        m.put("btas", btas);
        m.put("createdDate", cashbookDate);
        m.put("started", false);
        m.put("cr", nonClosedShiftStartFundBill.getCreater());
        m.put("ret", false);
        m.put("cid", nonClosedShiftStartFundBill.getId());
        paymentsFromShiftSratToNow = paymentFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);

// Filter and collect unique cancelled bills
        Set<Bill> cancelledBills = paymentsFromShiftSratToNow.stream()
                .map(Payment::getBill)
                .filter(bill -> bill.getBillClassType() == BillClassType.CancelledBill)
                .collect(Collectors.toSet()); // Using a Set to ensure uniqueness

// Filter and collect unique refunded bills
        Set<Bill> refundedBills = paymentsFromShiftSratToNow.stream()
                .map(Payment::getBill)
                .filter(bill -> bill.getBillClassType() == BillClassType.RefundBill)
                .collect(Collectors.toSet());

// Create bundles for cancelled and refunded bills
        cancelledBundle = new ReportTemplateRowBundle();
        refundBundle = new ReportTemplateRowBundle();

// Add unique cancelled bills to the cancelled bundle
        for (Bill bill : cancelledBills) {
            ReportTemplateRow row = new ReportTemplateRow();
            row.setBill(bill); // Assuming you have a method to set a Bill in ReportTemplateRow
            cancelledBundle.getReportTemplateRows().add(row);
        }

// Add unique refunded bills to the refund bundle
        for (Bill bill : refundedBills) {
            ReportTemplateRow row = new ReportTemplateRow();
            row.setBill(bill); // Assuming you have a method to set a Bill in ReportTemplateRow
            refundBundle.getReportTemplateRows().add(row);
        }

// Optionally, set other properties for the bundles
        cancelledBundle.setName("Cancelled Bills");
        cancelledBundle.setBundleType("cancelledBillBundle");

        refundBundle.setName("Refunded Bills");
        refundBundle.setBundleType("refundBillBundle");
//
        chequeFromShiftSratToNow = paymentsFromShiftSratToNow.stream()
                .filter(p -> p.getPaymentMethod() == PaymentMethod.Cheque)
                .collect(Collectors.toList());

        cardPaymentsFromShiftSratToNow = paymentsFromShiftSratToNow.stream()
                .filter(p -> p.getPaymentMethod() == PaymentMethod.Card)
                .collect(Collectors.toList());

        // Create bundles for cash and cheque transactions
        cardTransactionPaymentBundle = new ReportTemplateRowBundle();
        chequeTransactionPaymentBundle = new ReportTemplateRowBundle();

// Add filtered cheque payments to the cheque transaction bundle
        for (Payment currentPayment : chequeFromShiftSratToNow) {
            ReportTemplateRow row = new ReportTemplateRow();
            row.setPayment(currentPayment);
            chequeTransactionPaymentBundle.getReportTemplateRows().add(row);
        }

// Add filtered card payments to the cash transaction bundle
        for (Payment currentPayment : cardPaymentsFromShiftSratToNow) {
            ReportTemplateRow row = new ReportTemplateRow();
            row.setPayment(currentPayment);
            cardTransactionPaymentBundle.getReportTemplateRows().add(row);
        }

// Optionally, set other properties for the bundles
        cardTransactionPaymentBundle.setName("Card Payments");
        cardTransactionPaymentBundle.setBundleType("paymentReportCard");

        chequeTransactionPaymentBundle.setName("Cheque Payments");
        chequeTransactionPaymentBundle.setBundleType("paymentReportCheque");

        atomicBillTypeTotalsByPayments = new AtomicBillTypeTotals();

        for (Payment p : paymentsFromShiftSratToNow) {
            Bill bill = p.getBill();
            if (bill == null) {
                continue;
            }

            if (bill.getBillTypeAtomic() == null) {
            } else {
                atomicBillTypeTotalsByPayments.addOrUpdateAtomicRecord(bill.getBillTypeAtomic(), p.getPaymentMethod(), p.getPaidValue());
            }
        }
        financialReportByPayments = new FinancialReport(atomicBillTypeTotalsByPayments);
        financialReportByPayments.getRefundedCash();
    }

    public String navigateToViewIndividualShiftForHandover(ReportTemplateRowBundle childBundle) {
        selectedBundle = childBundle;
        if (selectedBundle.isFloatRow()
                && selectedBundle.getReportTemplateRows().isEmpty()
                && bundle != null
                && !bundle.getReportTemplateRows().isEmpty()) {
            selectedBundle.getReportTemplateRows().addAll(bundle.getReportTemplateRows());
        }
        return "/cashier/handover_accept_row_detail?faces-redirect=true";
    }

    public String navigateToAddExcessForShiftForHandover() {
        return null;
    }

    public Double shortageBillTotal(ReportTemplateRowBundle paramBundle, PaymentMethod pm) {
        String jpql = "Select sum(p.paidValue) "
                + " from Payment p "
                + " where p.retired=:ret "
                + " and p.bill.retired=:br"
                + " and p.bill.cancelled=:can"
                + " and p.bill.webUser=:u"
                + " and p.paymentDate=:pd "
                + " and p.department=:dep "
                + " and p.paymentMethod=:pm "
                + " and p.bill.billTypeAtomic=:bta";
        Map m = new HashMap();
        m.put("ret", false);
        m.put("br", false);
        m.put("can", false);
        m.put("u", paramBundle.getUser());
        m.put("pd", paramBundle.getDate());
        m.put("dep", paramBundle.getDepartment());
        m.put("pm", pm);
        m.put("bta", BillTypeAtomic.FUND_SHIFT_SHORTAGE_BILL);
        Double dbl = billFacade.findDoubleByJpql(jpql, m, TemporalType.DATE);
        return dbl;
    }

    public String navigateToMarkShortagesForShiftForHandover() {
        if (bundle == null) {
            JsfUtil.addErrorMessage("No Bundle available for processing.");
            return null;
        }

        prepareToAddNewShiftShortageRecord();
        currentBillPayments = new ArrayList<>();
        boolean hasShortages = false;
        double cashCollected = bundle.getCashValue();
        double cashHandover = bundle.getDenominatorValue();
        double cashDifference = cashCollected - cashHandover;

        // Handle cash shortage/surplus initially if there's a difference.
        if (Math.abs(cashDifference) > 0) {
            Payment pc = new Payment();
            pc.setPaymentMethod(PaymentMethod.Cash);
            pc.setBill(currentBill);
            pc.setPaidValue(0 - Math.abs(cashDifference));
            pc.setCreatedAt(new Date());
            currentBillPayments.add(pc);
        }

        // Process non-cash payments while avoiding null pointers and using the built-in clone method for payment.
        for (ReportTemplateRowBundle cb : bundle.getBundles()) {
            if (cb == null || cb.getPaymentMethod() == null || cb.getPaymentMethod() == PaymentMethod.Cash) {
                continue; // Skip null bundles or cash payments as it's already processed.
            }

            if (cb.getReportTemplateRows() != null) {
                for (ReportTemplateRow r : cb.getReportTemplateRows()) {
                    if (r == null || r.getPayment() == null || r.getPayment().isSelectedForHandover()) {
                        continue; // Skip null rows, payments, or those already selected for handover.
                    }
                    hasShortages = true;
                    Payment newPaymentForShortageBill = r.getPayment().clonePaymentForNewBill();
                    newPaymentForShortageBill.setPaidValue(0 - Math.abs(newPaymentForShortageBill.getPaidValue()));
                    newPaymentForShortageBill.setCreatedAt(new Date());
                    currentBillPayments.add(newPaymentForShortageBill);
                }
            }
        }

        calculateShortageBillTotal();
        return settleShiftShortages();
    }

    public List<Payment> fetchPaymentsFromShiftStartToEndByDateAndDepartment(
            Bill startBill, Bill endBill) {
        if (startBill == null || startBill.getId() == null || startBill.getCreater() == null) {
            return null;
        }
        WebUser paymentUser = startBill.getCreater();
        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.CASH_IN));
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.CASH_OUT));
        Map<String, Object> m = new HashMap<>();

        StringBuilder jpqlBuilder = new StringBuilder("SELECT p ")
                .append("FROM Payment p ")
                .append("JOIN p.bill b ")
                .append("WHERE p.creater=:cr ")
                .append("AND p.retired=:ret AND b.createdAt>=:startTime ")
                .append("AND b.billTypeAtomic IN :btas ");
        m.put("cr", paymentUser);
        m.put("ret", false);
        m.put("startTime", startBill.getCreatedAt());
        m.put("btas", btas);
        if (endBill != null && endBill.getCreatedAt() != null) {
            jpqlBuilder.append("AND b.createdAt<=:endTime ");
            m.put("endTime", endBill.getCreatedAt());
        }
        jpqlBuilder
                .append("AND p.cashbookEntryStated =:cbes ")
                .append("AND p.handingOverStarted =:hos ")
                .append("ORDER BY p.createdAt, b.department, p.creater");
        m.put("cbes", false);
        m.put("hos", false);

        String jpql = jpqlBuilder.toString();

        List<Payment> shiftPayments = paymentFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);
        List<Payment> shiftPaymentsToEnd = new ArrayList<>();
        for (Payment p : shiftPayments) {
            WebUser u = p.getCurrentHolder();
            if (u == null) {
                p.setCurrentHolder(paymentUser);
                shiftPaymentsToEnd.add(p);
            } else if (paymentUser.equals(u)) {
                shiftPaymentsToEnd.add(p);
            }
        }
        return shiftPaymentsToEnd;
    }

    public List<Payment> fetchPaymentsFromShiftStartToEndByDateAndDepartment(
            Long startBillId, Long endBillId, WebUser wu) {

        if (startBillId == null) {
            return null;
        }

        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.CASH_IN));
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.CASH_OUT));
        Map<String, Object> m = new HashMap<>();

        StringBuilder jpqlBuilder = new StringBuilder("SELECT p ")
                .append("FROM Payment p ")
                .append("JOIN p.bill b ")
                .append("WHERE p.creater=:cr ")
                .append("AND p.retired=:ret AND p.id>:sid ")
                .append("AND b.billTypeAtomic IN :btas ");
        m.put("cr", wu);
        m.put("ret", false);
        m.put("sid", startBillId);
        m.put("btas", btas);
        if (endBillId != null) {
            jpqlBuilder.append("AND p.id<:eid ");
            m.put("eid", endBillId);
        }
        jpqlBuilder
                .append("AND p.cashbookEntryStated =:cbes ")
                .append("AND p.handingOverStarted =:hos ")
                .append("ORDER BY p.createdAt, b.department, p.creater");
        m.put("cbes", false);
        m.put("hos", false);

        String jpql = jpqlBuilder.toString();

        List<Payment> shiftPayments = paymentFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);
        List<Payment> shiftPaymentsToEnd = new ArrayList<>();
        for (Payment p : shiftPayments) {
            WebUser u = p.getCurrentHolder();
            if (u == null) {
                p.setCurrentHolder(wu);
                shiftPaymentsToEnd.add(p);
            } else if (wu.equals(u)) {
                shiftPaymentsToEnd.add(p);
            }
        }
        return shiftPaymentsToEnd;
    }

    public List<Payment> fetchPaymentsFromShiftStartToEndByDateAndDepartment(
            Date fromDate, Date toDate, WebUser wu) {

        if (fromDate == null) {
            return null;
        }

        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.CASH_IN));
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.CASH_OUT));
        Map<String, Object> m = new HashMap<>();

        StringBuilder jpqlBuilder = new StringBuilder("SELECT p ")
                .append("FROM Payment p ")
                .append("JOIN p.bill b ")
                .append("WHERE p.creater=:cr ")
                .append("AND p.retired=:ret AND p.bill.createdAt>:sid ")
                .append("AND b.billTypeAtomic IN :btas ");
        m.put("cr", wu);
        m.put("ret", false);
        m.put("sid", fromDate);
        m.put("btas", btas);
        if (toDate != null) {
            jpqlBuilder.append("AND p.bill.createdAt<:eid ");
            m.put("eid", toDate);
        }
        jpqlBuilder
                .append("AND p.cashbookEntryStated =:cbes ")
                .append("AND p.handingOverStarted =:hos ")
                .append("ORDER BY p.createdAt, b.department, p.creater");
        m.put("cbes", false);
        m.put("hos", false);

        String jpql = jpqlBuilder.toString();

        List<Payment> shiftPayments = paymentFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);
        List<Payment> shiftPaymentsToEnd = new ArrayList<>();
        for (Payment p : shiftPayments) {
            WebUser u = p.getCurrentHolder();
            if (u == null) {
                p.setCurrentHolder(wu);
                shiftPaymentsToEnd.add(p);
            } else if (wu.equals(u)) {
                shiftPaymentsToEnd.add(p);
            }
        }
        return shiftPaymentsToEnd;
    }

    public List<Payment> fetchShiftFloatsFromShiftStartToEnd(
            Bill startBill, Bill endBill, WebUser wu) {
        if (startBill == null || startBill.getId() == null || startBill.getCreater() == null) {
            return null;
        }

        WebUser paymentUser = startBill.getCreater();

        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.FLOAT_CLOSING_BALANCE));
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.FLOAT_DECREASE));
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.FLOAT_INCREASE));
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.FLOAT_CHANGE));
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.FLOAT_STARTING_BALANCE));
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.BANK_OUT));
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.BANK_IN));

        Map<String, Object> m = new HashMap<>();

        StringBuilder jpqlBuilder = new StringBuilder("SELECT p ")
                .append("FROM Payment p JOIN p.bill b ")
                .append("WHERE p.retired=:pr ")
                .append("AND b.retired=:br ")
                .append("AND b.billTypeAtomic IN :btas  ")
                .append("AND (p.creater=:cr OR p.floatRecipient=:cr) ")
                .append("AND p.cancelled=:can ")
                .append("AND b.createdAt >= :startTime ");
        m.put("btas", btas);
        m.put("cr", paymentUser);
        m.put("pr", false);
        m.put("br", false);
        m.put("can", false);
        m.put("startTime", startBill.getCreatedAt());

        jpqlBuilder
                .append("AND p.cashbookEntryStated =:cbes ")
                .append("AND p.handingOverStarted =:hos ");
        m.put("cbes", false);
        m.put("hos", false);

        if (endBill != null && endBill.getCreatedAt() != null) {
            jpqlBuilder.append("AND b.createdAt <= :endTime ");
            m.put("endTime", endBill.getCreatedAt());
        }
        jpqlBuilder.append("ORDER BY p.createdAt, b.department, p.creater");
        String jpql = jpqlBuilder.toString();
        List<Payment> allFloats = paymentFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);
        List<Payment> myFloats = new ArrayList<>();
        for (Payment p : allFloats) {
            WebUser u = p.getCurrentHolder();
            if (u == null) {
                p.setCurrentHolder(paymentUser);
                myFloats.add(p);
            } else if (paymentUser.equals(u)) {
                myFloats.add(p);
            }
        }
        return myFloats;
    }

    public List<Payment> fetchFundTransferPaymentsForShift(Bill startBill, Bill endBill, WebUser wu) {
        if (startBill == null || startBill.getId() == null || startBill.getCreater() == null) {
            return null;
        }
        WebUser paymentUser = startBill.getCreater();

        // FUND_TRANSFER_BILL: fetch by creater (the sender — currentHolder is always NULL on these).
        // FUND_TRANSFER_RECEIVED_BILL: fetch by floatRecipient only (the actual receiver).
        // Using creater for FUND_TRANSFER_RECEIVED_BILL would pull in receipts that this user
        // created on behalf of another user (the accept flow), inflating cashFloatInAcc.
        Map<String, Object> m = new HashMap<>();
        StringBuilder jpql = new StringBuilder("SELECT p FROM Payment p JOIN p.bill b ")
                .append("WHERE p.retired=:pr AND b.retired=:br ")
                .append("AND p.cancelled=:can ")
                .append("AND p.handingOverStarted=:hos ")
                .append("AND b.createdAt >= :startTime ")
                .append("AND ((b.billTypeAtomic=:ftBill AND p.creater=:cu) ")
                .append("  OR (b.billTypeAtomic=:ftRecv AND p.floatRecipient=:cu)) ");
        m.put("pr", false);
        m.put("br", false);
        m.put("ftBill", BillTypeAtomic.FUND_TRANSFER_BILL);
        m.put("ftRecv", BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL);
        m.put("cu", paymentUser);
        m.put("can", false);
        m.put("hos", false);
        m.put("startTime", startBill.getCreatedAt());

        if (endBill != null && endBill.getCreatedAt() != null) {
            jpql.append("AND b.createdAt <= :endTime ");
            m.put("endTime", endBill.getCreatedAt());
        }
        jpql.append("ORDER BY b.createdAt");
        return paymentFacade.findByJpql(jpql.toString(), m, TemporalType.TIMESTAMP);
    }

    public List<Payment> fetchBankPayments(
            Bill startBill, Bill endBill, WebUser wu) {
        if (startBill == null || startBill.getId() == null || startBill.getCreater() == null) {
            return null;
        }

        WebUser paymentUser = startBill.getCreater();

        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.BANK_IN));
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.BANK_OUT));

        Map<String, Object> m = new HashMap<>();

        StringBuilder jpqlBuilder = new StringBuilder("SELECT p ")
                .append("FROM Payment p JOIN p.bill b ")
                .append("WHERE p.retired=:pr ")
                .append("AND b.retired=:br ")
                .append("AND b.billTypeAtomic IN :btas  ")
                .append("AND p.creater=:cr ")
                .append("AND p.cancelled=:can ")
                .append("AND b.createdAt >= :startTime ");
        m.put("btas", btas);
        m.put("cr", paymentUser);
        m.put("pr", false);
        m.put("br", false);
        m.put("can", false);
        m.put("startTime", startBill.getCreatedAt());

        if (endBill != null && endBill.getCreatedAt() != null) {
            jpqlBuilder.append("AND b.createdAt <= :endTime ");
            m.put("endTime", endBill.getCreatedAt());
        }
        jpqlBuilder.append("ORDER BY p.createdAt, b.department, p.creater");
        String jpql = jpqlBuilder.toString();
        List<Payment> bankPayments = paymentFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);
        List<Payment> myBankPayments = new ArrayList<>();
        for (Payment p : bankPayments) {
            WebUser u = p.getCurrentHolder();
            if (u == null) {
                p.setCurrentHolder(paymentUser);
                myBankPayments.add(p);
            } else if (paymentUser.equals(u)) {
                myBankPayments.add(p);
            }
        }
        return myBankPayments;
    }

    public List<Payment> fetchShiftFloatsFromShiftStartToEnd(
            Date fromDate, Date toDate, WebUser wu) {
        if (fromDate == null) {
            return null;
        }

        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.FLOAT_CLOSING_BALANCE));
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.FLOAT_DECREASE));
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.FLOAT_INCREASE));
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.FLOAT_CHANGE));
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.FLOAT_STARTING_BALANCE));

        Map<String, Object> m = new HashMap<>();

        StringBuilder jpqlBuilder = new StringBuilder("SELECT p ")
                .append("FROM Payment p JOIN p.bill b ")
                .append("WHERE p.retired=:pr ")
                .append("AND b.retired=:br ")
                .append("AND b.billTypeAtomic IN :btas  ")
                .append("AND p.creater=:cr ")
                .append("AND p.cancelled=:can ")
                .append("AND p.bill.createdAt > :sid ");
        m.put("btas", btas);
        m.put("cr", wu);
        m.put("pr", false);
        m.put("br", false);
        m.put("can", false);
        m.put("sid", fromDate);

        if (toDate != null) {
            jpqlBuilder.append("AND p.bill.createdAt < :eid ");
            m.put("eid", toDate);
        }
        jpqlBuilder.append("ORDER BY p.createdAt, b.department, p.creater");
        String jpql = jpqlBuilder.toString();
        List<Payment> allFloats = paymentFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);
        List<Payment> myFloats = new ArrayList<>();
        for (Payment p : allFloats) {
            WebUser u = p.getCurrentHolder();
            if (u == null) {
                p.setCurrentHolder(wu);
                myFloats.add(p);
            } else if (wu.equals(u)) {
                myFloats.add(p);
            }
        }
        return myFloats;
    }

    public List<Payment> fetchAllPaymentInMyHold(Bill shiftStartBill, WebUser wu) {
        WebUser paymentUser = wu;
        StringBuilder jpqlBuilder = new StringBuilder("SELECT p ")
                .append("FROM Payment p ")
                .append("JOIN p.bill b ")
                .append("WHERE p.retired=:pret ")
                .append("AND p.currentHolder=:cr ")
                .append("AND p.retired=:bret ")
                .append("AND p.cancelled=:can ")
                .append("AND p.handingOverStarted=:hs ")
                .append("ORDER BY p.createdAt, b.department, p.creater");
        Map<String, Object> params = new HashMap<>();
        params.put("cr", paymentUser);
        params.put("pret", false);
        params.put("bret", false);
        params.put("can", false);
        params.put("hs", false);
        String jpql = jpqlBuilder.toString();
        List<Payment> initialOtherPayments = paymentFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
        List<Payment> finalOtherPayments = new ArrayList<>();
        if (initialOtherPayments != null) {
            for (Payment p : initialOtherPayments) {
                if (p.getBill() == null) {
                    continue;
                }
                // FUND_TRANSFER_RECEIVED_BILL payments are included regardless of when they
                // arrived — they stay outstanding until deposited or handed over.
                // The DB query already ensures handingOverStarted=false and cancelled=false,
                // so no extra date/id boundary is needed here.
                finalOtherPayments.add(p);
            }
        }
        return finalOtherPayments;
    }

    public List<Payment> fetchAllPaymentInMyHold(Date paramFromDate, Date paramToDate, WebUser wu) {
        WebUser paymentUser = wu;
        StringBuilder jpqlBuilder = new StringBuilder("SELECT p ")
                .append("FROM Payment p ")
                .append("JOIN p.bill b ")
                .append("WHERE p.retired=:pret ")
                .append("AND p.currentHolder=:cr ")
                .append("AND p.retired=:bret ")
                .append("AND p.cancelled=:can ")
                .append("AND p.handingOverStarted=:hs ")
                .append("ORDER BY p.createdAt, b.department, p.creater");
        Map<String, Object> params = new HashMap<>();
        params.put("cr", paymentUser);
        params.put("pret", false);
        params.put("bret", false);
        params.put("can", false);
        params.put("hs", false);
        String jpql = jpqlBuilder.toString();
        List<Payment> initialOtherPayments = paymentFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
        List<Payment> finalOtherPayments = new ArrayList<>();
        if (initialOtherPayments != null) {
            for (Payment p : initialOtherPayments) {
                if (p.getBill() == null) {
                    continue;
                }
                // FUND_TRANSFER_RECEIVED_BILL payments are included regardless of date —
                // they remain outstanding until deposited or handed over.
                finalOtherPayments.add(p);
            }
        }
        return finalOtherPayments;
    }

    public ReportTemplateRowBundle generatePaymentBundleForHandovers(
            Bill startBill,
            Bill endBill,
            List<Payment> shiftPayments,
            PaymentSelectionMode selectionMode) {

        Map<String, ReportTemplateRowBundle> groupedBundles = new HashMap<>();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
        double floatOutAcc = 0.0;
        double floatInAcc = 0.0;
        double cashFloatOutAcc = 0.0;
        double cashFloatInAcc = 0.0;
        List<Payment> countedFundTransferPayments = new ArrayList<>();

        if (shiftPayments != null) {
            for (Payment p : shiftPayments) {
                // Fund transfer payments are kept separate from collection rows to avoid
                // mixing float adjustments with department-based collections. Their net
                // effect is tracked in floatOutAcc/floatInAcc and stored on the parent bundle.
                // Cash-only portions are tracked in cashFloatOutAcc/cashFloatInAcc for the
                // Net To Handover formula, which must reflect physical cash only (non-cash
                // floats are already tracked via the currentHolder mechanism on original payments).
                if (isFundTransferPayment(p)) {
                    // Accepting a handover resets the sender's floats to handingOverStarted=false
                    // but marks them completed / in the cashbook while the sender stays their
                    // current holder, so the hold queries return them again. They were already
                    // handed over and must not be counted a second time (#24170).
                    if (p.isHandingOverCompleted() || p.getCashbookEntryStated()) {
                        continue;
                    }
                    if (p.getBill() != null) {
                        BillTypeAtomic bta = p.getBill().getBillTypeAtomic();
                        if (bta == BillTypeAtomic.FUND_TRANSFER_BILL
                                && p.getBill().getReferenceBill() != null
                                && !p.getBill().isCancelled()) {
                            // fetchShiftFloatsFromShiftStartToEnd queries with
                            // (p.creater=user OR p.floatRecipient=user), so it returns
                            // FUND_TRANSFER_BILLs where this user is the RECIPIENT (floatRecipient=user)
                            // as well as ones where this user is the SENDER (creater=user).
                            // Only count the payment as a float-out when this user is the SENDER.
                            // When floatRecipient == shiftOwner the bill was created by someone else
                            // to send cash TO this user; the corresponding FUND_TRANSFER_RECEIVED_BILL
                            // already adds it to cashFloatInAcc, so skip it here to avoid netting to zero.
                            // Fix for: https://github.com/hmislk/hmis/issues/20719
                            WebUser shiftOwner = startBill != null ? startBill.getCreater() : null;
                            if (shiftOwner != null && shiftOwner.equals(p.getFloatRecipient())) {
                                // Incoming transfer — not this user's outgoing float, skip
                            } else {
                                // Accepted float out — deducted from this user's drawer when recipient accepted
                                floatOutAcc += Math.abs(p.getPaidValue());
                                if (p.getPaymentMethod() == PaymentMethod.Cash) {
                                    cashFloatOutAcc += Math.abs(p.getPaidValue());
                                }
                                countedFundTransferPayments.add(p);
                            }
                        } else if (bta == BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL) {
                            // Float in received by this user. A net float carried in by an
                            // accepted handover keeps its sign — negative when the sender's
                            // shift sent more float out than it received (#24428).
                            double floatInValue = isNetFloatFromHandoverAccept(p)
                                    ? p.getPaidValue()
                                    : Math.abs(p.getPaidValue());
                            countedFundTransferPayments.add(p);
                            floatInAcc += floatInValue;
                            if (p.getPaymentMethod() == PaymentMethod.Cash) {
                                cashFloatInAcc += floatInValue;
                            }
                        }
                        // Cancelled, declined, or pending — no drawer effect, skip
                    }
                    continue;
                }
                // Retrieve the payment handover type
                PaymentHandover ph = p.getTransientPaymentHandover(); // Assuming a getter that returns the enum

                // Generate key with fallback values
                String dateKey = (p.getCreatedAt() != null) ? sdf.format(p.getCreatedAt()) : "No Date";
                String deptKey = (p.getDepartment() != null && p.getDepartment().getId() != null) ? p.getDepartment().getId().toString() : "No Department";
                String userKey = (p.getCreater() != null && p.getCreater().getId() != null) ? p.getCreater().getId().toString() : "No User";
                String webUserKey = (p.getCurrentHolder() != null && p.getCurrentHolder().getId() != null) ? p.getCurrentHolder().getId().toString() : "No WebUser";
                String handoverKey = (ph != null) ? ph.name() : "No Handover"; // Use the enum name as part of the key
                // Keep shift shortages out of the bank deposit / float movement row (#24555)
                if (p.getBill() != null && ReportTemplateRowBundle.isShortageBillType(p.getBill().getBillTypeAtomic())) {
                    handoverKey += "-SHORTAGE";
                }

                String key = String.join("-", dateKey, deptKey, userKey, webUserKey, handoverKey);

                ReportTemplateRowBundle b = groupedBundles.getOrDefault(key, new ReportTemplateRowBundle());
                b.setDenominations(sessionController.findDefaultDenominations());

                b.setDate(p.getCreatedAt() != null ? p.getCreatedAt() : new Date());
                b.setDepartment(p.getDepartment() != null ? p.getDepartment() : new Department());
                b.setUser(p.getCreater() != null ? p.getCreater() : new WebUser());
                b.setPaymentHandover(ph);  // Set the payment handover attribute

                ReportTemplateRow r = new ReportTemplateRow();
                r.setPayment(p);
                Boolean selected = null;

                switch (selectionMode) {
                    case SELECT_ALL_FOR_HANDOVER_CREATION:
                        p.setSelectedForHandover(true);
                        selected = true;
                        break;
                    case SELECT_NONE_FOR_HANDOVER_CREATION:
                        selected = false;
                        p.setSelectedForHandover(false);
                        break;
                    case SELECT_FOR_HANDOVER_RECEIPT:
                        selected = p.isSelectedForHandover();
                        p.setSelectedForCashbookEntry(selected);
                        break;
                    case SELECT_FOR_HANDOVER_RECORD:
                        selected = p.isSelectedForRecording();
                        break;
                    case SELECT_FOR_HANDOVER_RECORD_CONFIRMATION:
                        selected = p.isSelectedForRecordingConfirmation();
                        break;
                    case NONE:
                        break;
                }

                if (p.getPaymentMethod() == PaymentMethod.Cash) {
                    r.setSelected(true);
                } else {
                    if (selected != null) {
                        r.setSelected(selected);
                    }
                }
                b.getReportTemplateRows().add(r);

                // Store the bundle in the map
                groupedBundles.put(key, b);
            }

            // Calculate totals for each bundle
            for (ReportTemplateRowBundle tmpBundle : groupedBundles.values()) {
                tmpBundle.calculateTotalsBySelectedPayments();
            }
        }

        List<ReportTemplateRowBundle> childList = new ArrayList<>(groupedBundles.values());

        double netCashFloat = cashFloatInAcc - cashFloatOutAcc;
        if (Math.abs(netCashFloat) > 0.001) {
            ReportTemplateRowBundle netFloatBundle = new ReportTemplateRowBundle();
            netFloatBundle.setPaymentHandover(PaymentHandover.FLOAT_IN);
            netFloatBundle.setCashValue(netCashFloat);
            netFloatBundle.setCashHandoverValue(netCashFloat);
            netFloatBundle.setTotal(netCashFloat);
            netFloatBundle.setHasCashTransaction(true);
            netFloatBundle.setSelected(true);
            childList.add(netFloatBundle);
        }

        ReportTemplateRowBundle bundleToHoldDeptUserDayBundle = new ReportTemplateRowBundle();
        bundleToHoldDeptUserDayBundle.setBundles(childList);
        bundleToHoldDeptUserDayBundle.setStartBill(startBill);
        bundleToHoldDeptUserDayBundle.setEndBill(endBill);
        bundleToHoldDeptUserDayBundle.setFloatOutTotal(floatOutAcc);
        bundleToHoldDeptUserDayBundle.setFloatInTotal(floatInAcc);
        bundleToHoldDeptUserDayBundle.setCashFloatOutTotal(cashFloatOutAcc);
        bundleToHoldDeptUserDayBundle.setCashFloatInTotal(cashFloatInAcc);
        bundleToHoldDeptUserDayBundle.setCountedFundTransferPayments(countedFundTransferPayments);
        if (startBill != null) {
            bundleToHoldDeptUserDayBundle.setUser(startBill.getCreater());
        } else {
            bundleToHoldDeptUserDayBundle.setUser(sessionController.getLoggedUser());
        }

        return bundleToHoldDeptUserDayBundle;
    }

    @Deprecated // Use fetchPaymentsFromShiftStartToEndByDateAndDepartment and generatePaymentBundleForHandovers
    public ReportTemplateRowBundle generatePaymentsFromShiftStartToEndToEnterToCashbookFilteredByDateAndDepartment(
            Bill startBill, Bill endBill) {
        if (startBill == null || startBill.getId() == null || startBill.getCreater() == null) {
            return null;
        }

        WebUser user = startBill.getCreater();

        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.CASH_IN));
        btas.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.CASH_OUT));

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");

        Map<String, Object> m = new HashMap<>();
        m.put("btas", btas);
        m.put("started", false);
        m.put("cr", user);
        m.put("ret", false);
        m.put("sid", startBill.getId());

        StringBuilder jpqlBuilder = new StringBuilder("SELECT p FROM Payment p JOIN p.bill b WHERE p.creater = :cr ")
                .append("AND p.retired = :ret AND b.id > :sid ");

        if (endBill != null && endBill.getId() != null) {
            jpqlBuilder.append("AND b.id < :eid ");
            m.put("eid", endBill.getId());
        }

        jpqlBuilder.append("AND b.billTypeAtomic IN :btas AND p.cashbookEntryStated = :started ")
                .append("ORDER BY p.createdAt, b.department, p.creater");

        String jpql = jpqlBuilder.toString();

        List<Payment> shiftPayments = paymentFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);
        // To hold grouped data
        Map<String, ReportTemplateRowBundle> groupedBundles = new HashMap<>();

        for (Payment p : shiftPayments) {
            String key = sdf.format(p.getCreatedAt()) + "-" + p.getDepartment().getId() + "-" + p.getCreater().getId();

            ReportTemplateRowBundle b = groupedBundles.getOrDefault(key, new ReportTemplateRowBundle());
            b.setUser(user);
            b.setDate(p.getCreatedAt());
            b.setDepartment(p.getDepartment());

            ReportTemplateRow r = new ReportTemplateRow();
            r.setPayment(p);
            b.getReportTemplateRows().add(r);

            // Temporarily store the bundle
            groupedBundles.put(key, b);
        }

        // Calculate totals once all payments have been grouped
        for (ReportTemplateRowBundle tmpBundle : groupedBundles.values()) {
            tmpBundle.calculateTotalsBySelectedPayments();
        }

        ReportTemplateRowBundle bundleToHoldDeptUserDayBundle = new ReportTemplateRowBundle();
        bundleToHoldDeptUserDayBundle.setBundles(new ArrayList<>(groupedBundles.values()));
        bundleToHoldDeptUserDayBundle.setStartBill(startBill);
        bundleToHoldDeptUserDayBundle.setEndBill(endBill);
        return bundleToHoldDeptUserDayBundle;
    }

    public void fillPaymentsForDateRange() {
        paymentsFromShiftSratToNow = new ArrayList<>();
        String jpql = "SELECT p "
                + "FROM Payment p "
                + "WHERE p.bill.retired <> :ret "
                + "AND p.bill.createdAt between :fd and :td "
                + "ORDER BY p.id DESC";
        Map<String, Object> m = new HashMap<>();
        m.put("fd", getFromDate());
        m.put("td", getToDate());
        m.put("ret", true);
    }

    public void fillPaymentsFromShiftStartToNow(Bill startBill, WebUser user) {
        paymentsFromShiftSratToNow = new ArrayList<>();
        if (startBill == null) {
            JsfUtil.addErrorMessage("No Start Bill");
            return;
        }
        if (user == null) {
            JsfUtil.addErrorMessage("No User");
            return;
        }
        String jpql = "SELECT p "
                + "FROM Payment p JOIN p.bill b "
                + "WHERE p.creater = :cr "
                + "AND p.retired = :ret "
                + "AND b.id > :cid "
                + "ORDER BY b.id DESC";
        Map<String, Object> m = new HashMap<>();
        m.put("cr", user);
        m.put("ret", false);
        m.put("cid", startBill.getId());
        paymentsFromShiftSratToNow = paymentFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);
        atomicBillTypeTotalsByPayments = new AtomicBillTypeTotals();
        for (Payment p : paymentsFromShiftSratToNow) {
            if (p.getBill().getBillTypeAtomic() == null) {
            } else {
                atomicBillTypeTotalsByPayments.addOrUpdateAtomicRecord(p.getBill().getBillTypeAtomic(), p.getPaymentMethod(), p.getPaidValue());
            }
        }
        financialReportByPayments = new FinancialReport(atomicBillTypeTotalsByPayments);
    }

    public void fillPayments(Date fromDateParam, Date toDateParam, WebUser user) {
        paymentsFromShiftSratToNow = new ArrayList<>();
        if (fromDateParam == null) {
            JsfUtil.addErrorMessage("No Start Date");
            return;
        }
        if (toDateParam == null) {
            JsfUtil.addErrorMessage("No End Date");
            return;
        }

        String jpql = "SELECT p "
                + "FROM Payment p "
                + "WHERE p.retired = :ret "
                + "AND p.createdAt > :sid "
                + "AND p.createdAt < :eid ";
        Map<String, Object> m = new HashMap<>();
        if (user != null) {
            jpql += " and p.creater = :cr ";
            m.put("cr", user);
        }

        m.put("ret", false);
        m.put("sid", fromDateParam);
        m.put("eid", toDateParam);

        paymentsFromShiftSratToNow = paymentFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);
        atomicBillTypeTotalsByPayments = new AtomicBillTypeTotals();
        for (Payment p : paymentsFromShiftSratToNow) {
            if (p.getBill().getBillTypeAtomic() == null) {
            } else {
                atomicBillTypeTotalsByPayments.addOrUpdateAtomicRecord(p.getBill().getBillTypeAtomic(), p.getPaymentMethod(), p.getPaidValue());
            }
        }
        financialReportByPayments = new FinancialReport(atomicBillTypeTotalsByPayments);
    }

    public void fillPaymentsFromShiftStartToEnd(Bill startBill, Bill endBill, WebUser user) {
        paymentsFromShiftSratToNow = new ArrayList<>();
        if (startBill == null) {
            JsfUtil.addErrorMessage("No Start Bill");
            return;
        }
        if (user == null) {
            JsfUtil.addErrorMessage("No User");
            return;
        }
        String jpql = "SELECT p "
                + "FROM Payment p JOIN p.bill b "
                + "WHERE p.creater = :cr "
                + "AND p.retired = :ret "
                + "AND b.id > :sid "
                + "AND b.id < :eid "
                + "ORDER BY b.id DESC";
        Map<String, Object> m = new HashMap<>();
        m.put("cr", user);
        m.put("ret", false);
        m.put("sid", startBill.getId());
        m.put("eid", endBill.getId());

        paymentsFromShiftSratToNow = paymentFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);
        atomicBillTypeTotalsByPayments = new AtomicBillTypeTotals();
        for (Payment p : paymentsFromShiftSratToNow) {
            if (p.getBill().getBillTypeAtomic() == null) {
            } else {
                atomicBillTypeTotalsByPayments.addOrUpdateAtomicRecord(p.getBill().getBillTypeAtomic(), p.getPaymentMethod(), p.getPaidValue());
            }
        }
        financialReportByPayments = new FinancialReport(atomicBillTypeTotalsByPayments);
    }

    public void fillBillsFromShiftStartToNow() {
        currentBills = new ArrayList<>();
        if (nonClosedShiftStartFundBill == null) {
            return;
        }
        List<BillTypeAtomic> billTypesToFilter = new ArrayList<>();
        billTypesToFilter.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.CASH_IN));
        billTypesToFilter.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.CASH_OUT));
        billTypesToFilter.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.CREDIT_SETTLEMENT));
        billTypesToFilter.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.CREDIT_SETTLEMENT_REVERSE));
        billTypesToFilter.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.FLOAT_DECREASE));
        billTypesToFilter.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.FLOAT_INCREASE));
        billTypesToFilter.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.FLOAT_STARTING_BALANCE));
        billTypesToFilter.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.FLOAT_CLOSING_BALANCE));

        String jpql = "SELECT p "
                + "FROM Bill p "
                + "WHERE p.creater = :cr "
                + "AND p.retired = :ret "
                + "AND p.billTypeAtomic in :btas "
                + "AND p.createdAt >= :startTime "
                + "ORDER BY p.createdAt DESC";
        Map<String, Object> m = new HashMap<>();
        m.put("cr", nonClosedShiftStartFundBill.getCreater());
        m.put("btas", billTypesToFilter);
        m.put("ret", false);
        m.put("startTime", nonClosedShiftStartFundBill.getCreatedAt());
        currentBills = billFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);
//        paymentMethodValues = new PaymentMethodValues(PaymentMethod.values());
        atomicBillTypeTotalsByBills = new AtomicBillTypeTotals();
        for (Bill p : currentBills) {
            if (p.getBillTypeAtomic() == null) {
            } else {
            }
            atomicBillTypeTotalsByBills.addOrUpdateAtomicRecord(p.getBillTypeAtomic(), p.getPaymentMethod(), p.getNetTotal());
//            calculateBillValuesFromBillTypes(p);
        }
        financialReportByBills = new FinancialReport(atomicBillTypeTotalsByBills);
        nonClosedShiftStartFundBill.setTotal(financialReportByBills.getTotal());
        nonClosedShiftStartFundBill.setNetTotal(financialReportByBills.getTotal());
    }

//    public void calculateBillValuesFromBillTypes(Payment p) {
//        if (p.getBill() == null) {
//            return;
//        }
//        if (p.getBill().getBillType() == null) {
//            return;
//        }
//        if (p.getBill().getBillTypeAtomic() == null) {
//            return;
//        }
//
//        switch (p.getBill().getBillTypeAtomic().getBillCategory()) {
//            case BILL:
//                if (p.getPaidValue() != 0.0) {
//                    paymentMethodValues.addValue(p);
//                } else {
//                    paymentMethodValues.addValue(p.getBill());
//                }
//                break;
//            case CANCELLATION:
//            case REFUND:
//                if (p.getPaidValue() != 0.0) {
//                    paymentMethodValues.deductAbsoluteValue(p);
//                } else {
//                    paymentMethodValues.deductAbsoluteValue(p.getBill());
//                }
//                break;
//            default:
//                break;
//
//        }
//    }
    public void calculateBillValuesFromBillTypes(Bill p) {
        if (p == null) {
            return;
        }
        if (p.getBillType() == null) {
            return;
        }
        if (p.getBillTypeAtomic() == null) {
            return;
        }

        paymentMethodValues.addValue(p);

//        switch (p.getBillTypeAtomic().getBillCategory()) {
//            case BILL:
//                if (p.getNetTotal() != 0.0) {
//                    paymentMethodValues.addValue(p);
//                } else {
//                    paymentMethodValues.addValue(p);
//                }
//                break;
//            case CANCELLATION:
//            case REFUND:
//                if (p.getNetTotal() != 0.0) {
//                    paymentMethodValues.deductAbsoluteValue(p);
//                } else {
//                    paymentMethodValues.deductAbsoluteValue(p);
//                }
//                break;
//            default:
//                break;
//
//        }
    }

    public void calculateTotalFundsFromShiftStartToNow() {
        //System.out.println("additions");
        //System.out.println("financialReportByPayments.getBankWithdrawals() = " + financialReportByPayments.getBankWithdrawals());
        //System.out.println("financialReportByPayments.getCashTotal() = " + financialReportByPayments.getCashTotal());
        //System.out.println("financialReportByPayments.getNetCreditCardTotal() = " + financialReportByPayments.getNetCreditCardTotal());
        //System.out.println("financialReportByPayments.getCollectedVoucher() = " + financialReportByPayments.getCollectedVoucher());
        //System.out.println("financialReportByPayments.getNetOtherNonCreditTotal() = " + financialReportByPayments.getNetOtherNonCreditTotal());
        //System.out.println("financialReportByPayments.getBankWithdrawals() = " + financialReportByPayments.getFloatReceived());

        //additions = financialReportByPayments.getCashTotal() + financialReportByPayments.getNetCreditCardTotal() + financialReportByPayments.getCollectedVoucher() + financialReportByPayments.getNetOtherNonCreditTotal() + financialReportByPayments.getBankWithdrawals();
        //Deductions = financialReportByPayments.getRefundedCash() + financialReportByPayments.getRefundedCreditCard() + financialReportByPayments.getRefundedVoucher() + financialReportByPayments.getRefundedOtherNonCredit() + financialReportByPayments.getFloatHandover() + financialReportByPayments.getBankDeposits();
        additions = financialReportByPayments.getBankWithdrawals() + financialReportByPayments.getCashTotal() + financialReportByPayments.getNetCreditCardTotal() + financialReportByPayments.getCollectedVoucher() + financialReportByPayments.getNetOtherNonCreditTotal() + financialReportByPayments.getFloatReceived();
        Deductions = financialReportByPayments.getFloatHandover() + financialReportByPayments.getBankDeposits();

        //System.out.println("\n\nDeductions");
        //System.out.println("financialReportByPayments.getFloatHandover() = " + financialReportByPayments.getFloatHandover());
        //System.out.println("financialReportByPayments.getBankDeposits() = " + financialReportByPayments.getBankDeposits());
        totalFunds = additions - Deductions;
        shiftEndTotalValue = totalFunds;

    }

    public void resetTotalFundsValues() {
        totalOpdBillValue = 0.0;
        totalPharmecyBillValue = 0.0;
        totalChannelBillValue = 0.0;
        totalCcBillValue = 0.0;
        totalProfessionalPaymentBillValue = 0.0;

        totalOpdBillCanceledValue = 0.0;
        totalPharmecyBillCanceledValue = 0.0;
        totalChannelBillCancelledValue = 0.0;
        totalCcBillCanceledValue = 0.0;
        totalProfessionalPaymentBillCancelledValue = 0.0;

        totalOpdBillRefundValue = 0.0;
        totalPharmacyBillRefundValue = 0.0;
        totalChannelBillRefundValue = 0.0;
        totalCcBillRefundValue = 0.0;

        totalBillRefundValue = 0.0;
        totalBillCancelledValue = 0.0;
        totalBilledBillValue = 0.0;

        totalShiftStartValue = 0.0;
        totalBalanceTransfer = 0.0;
        totalTransferRecive = 0.0;

        totalFunds = 0.0;
        shiftEndTotalValue = 0.0;
        shiftEndRefundBillValue = 0.0;
        shiftEndCanceledBillValue = 0.0;
        totalWithdrawals = 0.0;
        totalDeposits = 0.0;

        Deductions = 0.0;
        additions = 0.0;

        fundTransferBillsToReceiveCount = 0;
    }

    public void findNonClosedShiftStartFundBillIsAvailable() {
        nonClosedShiftStartFundBill = null;
        String jpql = "select b "
                + " from Bill b "
                + " where b.staff=:staff "
                + " and b.retired=:ret "
                + " and b.billType=:ofb "
                + " and b.referenceBill is null";
        Map m = new HashMap();
        m.put("staff", sessionController.getLoggedUser().getStaff());
        m.put("ret", false);
        m.put("ofb", BillType.ShiftStartFundBill);
        nonClosedShiftStartFundBill = billFacade.findFirstByJpql(jpql, m);
    }

    public Bill fetchNonClosedShiftStartFundBill() {
        nonClosedShiftStartFundBill = null;
        String jpql = "select b "
                + " from Bill b "
                + " where b.staff=:staff "
                + " and b.retired=:ret "
                + " and b.billType=:ofb "
                + " and b.referenceBill is null";
        Map m = new HashMap();
        m.put("staff", sessionController.getLoggedUser().getStaff());
        m.put("ret", false);
        m.put("ofb", BillType.ShiftStartFundBill);
        return billFacade.findFirstByJpql(jpql, m);
    }

    public Bill findNonClosedShiftStartFundBill(WebUser user) {
        String jpql = "select b "
                + " from Bill b "
                + " where b.creater=:user "
                + " and b.retired=:ret "
                + " and b.billType=:ofb "
                + " and b.referenceBill is null";
        Map m = new HashMap();
        m.put("user", user);
        m.put("ret", false);
        m.put("ofb", BillType.ShiftStartFundBill);
        nonClosedShiftStartFundBill = billFacade.findFirstByJpql(jpql, m);
        return nonClosedShiftStartFundBill;
    }

    public void listBillsFromInitialFundBillUpToNow() {
        List<Bill> shiftStartFundBill;
        String jpql = "select b "
                + " from Bill b "
                + " where b.staff=:staff "
                + " and b.retired=:ret "
                + " and b.billType=:ofb "
                + " and b.referenceBill is null";
        Map m = new HashMap();
        m.put("staff", sessionController.getLoggedUser().getStaff());
        m.put("ret", false);
        m.put("ofb", BillType.ShiftStartFundBill);
        shiftStartFundBill = billFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP);

    }

    public String settleShiftEnd() {
        boolean fundTransferBillTocollect = false;
        if (currentBill == null) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (currentBill.getBillType() != BillType.ShiftEndFundBill) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (currentBill.getReferenceBill() == null) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (blockedByPendingNonCashSettlement("end your shift")) {
            return "";
        }

        nonClosedShiftStartFundBill = currentBill.getReferenceBill();

        boolean mustReceiveAllFundTransfersBeforeClosingShift;
        boolean mustWaitUntilOtherUserAcceptsAllFundTransfersBeforeClosingShift;
        boolean mustReceiveAllHandoversBeforeClosingShift;
        boolean mustWaitUntilOtherUserAcceptsAllHandoversBeforeClosingShift;

        mustReceiveAllFundTransfersBeforeClosingShift = configOptionApplicationController
                .getBooleanValueByKey("Must Receive All Fund Transfers Before Closing Shift", false);

        mustWaitUntilOtherUserAcceptsAllFundTransfersBeforeClosingShift = configOptionApplicationController
                .getBooleanValueByKey("Must Wait Until Other User Accepts All Fund Transfers Before Closing Shift", false);

        mustReceiveAllHandoversBeforeClosingShift = configOptionApplicationController
                .getBooleanValueByKey("Must Receive All Handovers Before Closing Shift", false);

        mustWaitUntilOtherUserAcceptsAllHandoversBeforeClosingShift = configOptionApplicationController
                .getBooleanValueByKey("Must Wait Until Other User Accepts All Handovers Before Closing Shift", false);

        // Read once — bypasses every pending-handover / pending-float-transfer guard below
        // when a hospital does not practice handover/float-transfer acceptance systematically (#22931).
        boolean allowShiftEndWithoutHandoverAcceptance = configOptionApplicationController
                .getBooleanValueByKey("Allow Shift End Without Handover Acceptance", false);

        if (fundTransferBillsToReceive != null && !fundTransferBillsToReceive.isEmpty()) {
            fundTransferBillTocollect = true;
        }

        if (fundTransferBillTocollect) {
            if (!allowShiftEndWithoutHandoverAcceptance) {
                JsfUtil.addErrorMessage("Please collect funds transferred to you before closing.");
                return "";
            }
            JsfUtil.addInfoMessage("Warning: You are ending your shift while a float transfer is still pending collection.");
        }

        // Guard: outgoing pending handover — bypassed when 'Allow Shift End Without Handover Acceptance' is true (#19963)
        if (!allowShiftEndWithoutHandoverAcceptance
                && hasAtLeastOneHandoverBillToReceive(sessionController.getLoggedUser(), null, null, null)) {
            JsfUtil.addErrorMessage("You have a handover awaiting acceptance by the recipient. Please wait for them to accept before closing your shift.");
            return "";
        }

        // Guard: incoming pending handover — bypassed when 'Allow Shift End Without Handover Acceptance' is true (#19963)
        if (!allowShiftEndWithoutHandoverAcceptance
                && hasAtLeastOneHandoverBillToReceive(null, null, sessionController.getLoggedUser(), null)) {
            JsfUtil.addErrorMessage("You have a pending handover to accept. Please accept it before closing your shift.");
            return "";
        }

        if (allowShiftEndWithoutHandoverAcceptance
                && hasAtLeastOneHandoverBillToReceive(sessionController.getLoggedUser(), null, null, null)) {
            JsfUtil.addInfoMessage("Warning: You are ending your shift while a handover is still pending acceptance by the recipient.");
        }

        if (!allowShiftEndWithoutHandoverAcceptance && mustReceiveAllFundTransfersBeforeClosingShift) {
            boolean haveFundTransfersForMeToReceive = hasAtLeastOneFundTransferBillToReceive(null, null, sessionController.getLoggedUser(), null);
            if (haveFundTransfersForMeToReceive) {
                JsfUtil.addErrorMessage("There are Fund Transfers for you to receive. Please accept them before closing the shift.");
                return null;
            }
        }

        if (!allowShiftEndWithoutHandoverAcceptance && mustWaitUntilOtherUserAcceptsAllFundTransfersBeforeClosingShift) {
            boolean haveFundTransfersToBeReceived = hasAtLeastOneFundTransferBillToReceive(sessionController.getLoggedUser(), null, null, null);
            if (haveFundTransfersToBeReceived) {
                JsfUtil.addErrorMessage("There are Fund Transfers you have created yet to be received by another user. Please ask the other user to accept them. Until they accept your fund transfers, you can not close your shift.");
                return null;
            }
        }

        if (!allowShiftEndWithoutHandoverAcceptance && mustReceiveAllHandoversBeforeClosingShift) {
            boolean haveHandoversForMeToReceive = hasAtLeastOneHandoverBillToReceive(null, null, sessionController.getLoggedUser(), null);
            if (haveHandoversForMeToReceive) {
                JsfUtil.addErrorMessage("There are Handovers for you to receive. Please accept them before closing the shift.");
                return null;
            }
        }

        if (!allowShiftEndWithoutHandoverAcceptance && mustWaitUntilOtherUserAcceptsAllHandoversBeforeClosingShift) {
            boolean haveHandoversToBeReceived = hasAtLeastOneHandoverBillToReceive(sessionController.getLoggedUser(), null, null, null);
            if (haveHandoversToBeReceived) {
                JsfUtil.addErrorMessage("There are Handovers you have created yet to be received by another user. Please ask the other user to accept them. Until they accept your handovers, you can not close your shift.");
                return null;
            }
        }

        boolean requireHandoverBeforeShiftEnd = configOptionApplicationController
                .getBooleanValueByKey("Require Handover Before Shift End", false);
        if (requireHandoverBeforeShiftEnd && !allowShiftEndWithoutHandoverAcceptance) {
            boolean hasCollections = bundle != null
                    && bundle.getBundles() != null
                    && !bundle.getBundles().isEmpty()
                    && bundle.getTotal() > 0.0;
            if (hasCollections) {
                double totalHandedOver = getTotalCompletedHandoverAmountForShift(
                        sessionController.getLoggedUser(),
                        nonClosedShiftStartFundBill);
                Double configuredTolerance = configOptionApplicationController
                        .getDoubleValueByKey("Maximum Allowed Difference for Shift End Handover", 0.01);
                double tolerance = (configuredTolerance == null) ? 0.01 : Math.max(0.0, configuredTolerance);
                if ((bundle.getTotal() - totalHandedOver) > tolerance) {
                    JsfUtil.addErrorMessage("Handover not complete. The full collection amount has not been handed over. Please complete the handover before ending your shift.");
                    return null;
                }
            }
            // Also block if a handover has been created but not yet accepted by the recipient.
            // (The enclosing block is already skipped entirely when 'Allow Shift End Without
            // Handover Acceptance' is enabled — see condition above, #19963/#22931.)
            boolean hasPendingHandover = hasAtLeastOneHandoverBillToReceive(sessionController.getLoggedUser(), null, null, null);
            if (hasPendingHandover) {
                JsfUtil.addErrorMessage("Handover pending acceptance. Please wait for the recipient to accept your handover before ending your shift.");
                return null;
            }
        }

        //ToDo: more checks for others . Will have individual issues
        String deptId = billNumberGenerator.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.FUND_SHIFT_END_BILL);
        currentBill.setDeptId(deptId);
        currentBill.setInsId(deptId);
        currentBill.setDepartment(sessionController.getDepartment());
        currentBill.setInstitution(sessionController.getInstitution());
        currentBill.setStaff(sessionController.getLoggedUser().getStaff());
        currentBill.setWebUser(sessionController.getLoggedUser());
        currentBill.setBillDate(new Date());
        currentBill.setBillTime(new Date());
        currentBill.setTotal(bundle.getTotal());
        currentBill.setNetTotal(bundle.getTotal());
        billController.save(currentBill);
        DetailedFinancialBill fb = new DetailedFinancialBill();
        fb.setBill(currentBill);

        fb.setAgentValue(bundle.getAgentValue());
        fb.setCashValue(bundle.getCashValue());
        fb.setCardValue(bundle.getCardValue());
        fb.setChequeValue(bundle.getChequeValue());
        fb.setSlipValue(bundle.getSlipValue());
        fb.setEwalletValue(bundle.getEwalletValue());
        fb.setOnCallValue(bundle.getOnCallValue());
        fb.setMultiplePaymentMethodsValue(bundle.getMultiplePaymentMethodsValue());
        fb.setStaffValue(bundle.getStaffValue());
        fb.setCreditValue(bundle.getCreditValue());
        fb.setStaffWelfareValue(bundle.getStaffWelfareValue());
        fb.setVoucherValue(bundle.getVoucherValue());
        fb.setIouValue(bundle.getIouValue());
        fb.setPatientDepositValue(bundle.getPatientDepositValue());
        fb.setPatientPointsValue(bundle.getPatientPointsValue());
        fb.setOnlineSettlementValue(bundle.getOnlineSettlementValue());

        detailedFinancialBillController.save(fb);

        currentDetailedFinancialBill = fb;

        nonClosedShiftStartFundBill.setReferenceBill(currentBill);
        nonClosedShiftStartFundBill.setCompleted(true);
        billController.save(nonClosedShiftStartFundBill);

        return "/cashier/shift_end_print?faces-redirect=true";
    }

    public String settleShiftEndFundBill() {
        boolean fundTransferBillTocollect = false;

        if (currentBill == null) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (currentBill.getBillType() != BillType.ShiftEndFundBill) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (currentBill.getReferenceBill() == null) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (blockedByPendingNonCashSettlement("end your shift")) {
            return "";
        }
        if (fundTransferBillsToReceive != null && !fundTransferBillsToReceive.isEmpty()) {
            fundTransferBillTocollect = true;
        }

        if (fundTransferBillTocollect) {
            JsfUtil.addErrorMessage("Please collect funds transferred to you before closing.");
            return "";
        }

        currentBill.setDepartment(sessionController.getDepartment());
        currentBill.setInstitution(sessionController.getInstitution());
        currentBill.setStaff(sessionController.getLoggedUser().getStaff());
        currentBill.setBillDate(new Date());
        currentBill.setBillTime(new Date());
        billController.save(currentBill);
        currentBill.setTotal(financialReportByPayments.getTotal());
        currentBill.setNetTotal(financialReportByPayments.getTotal());
        for (Payment p : getCurrentBillPayments()) {
            p.setBill(currentBill);
            p.setDepartment(sessionController.getDepartment());
            p.setInstitution(sessionController.getInstitution());
            paymentController.save(p);
        }
        calculateTotalFundsFromShiftStartToNow();
        nonClosedShiftStartFundBill.setReferenceBill(currentBill);
        billController.save(nonClosedShiftStartFundBill);

        BillComponent bcCollectedCash = new BillComponent();
        bcCollectedCash.setName("Collected Cash");
        bcCollectedCash.setComponentValue(financialReportByPayments.getCollectedCash());
        bcCollectedCash.setBill(currentBill);
        billComponentFacade.create(bcCollectedCash);

        BillComponent bcRefundedCash = new BillComponent();
        bcRefundedCash.setName("Refunded Cash");
        bcRefundedCash.setComponentValue(financialReportByPayments.getRefundedCash());
        bcRefundedCash.setBill(currentBill);
        billComponentFacade.create(bcRefundedCash);

        BillComponent bcNetCashTotal = new BillComponent();
        bcNetCashTotal.setName("Net Cash Total");
        bcNetCashTotal.setComponentValue(financialReportByPayments.getNetCashTotal());
        bcNetCashTotal.setBill(currentBill);
        billComponentFacade.create(bcNetCashTotal);

        BillComponent bcCollectedCreditCard = new BillComponent();
        bcCollectedCreditCard.setName("Collected Credit Card");
        bcCollectedCreditCard.setComponentValue(financialReportByPayments.getCollectedCreditCard());
        bcCollectedCreditCard.setBill(currentBill);
        billComponentFacade.create(bcCollectedCreditCard);

        BillComponent bcRefundedCreditCard = new BillComponent();
        bcRefundedCreditCard.setName("Refunded Credit Card");
        bcRefundedCreditCard.setComponentValue(financialReportByPayments.getRefundedCreditCard());
        bcRefundedCreditCard.setBill(currentBill);
        billComponentFacade.create(bcRefundedCreditCard);

        BillComponent bcNetCreditCardTotal = new BillComponent();
        bcNetCreditCardTotal.setName("Net Credit Card Total");
        bcNetCreditCardTotal.setComponentValue(financialReportByPayments.getNetCreditCardTotal());
        bcNetCreditCardTotal.setBill(currentBill);
        billComponentFacade.create(bcNetCreditCardTotal);

        BillComponent bcCollectedVoucher = new BillComponent();
        bcCollectedVoucher.setName("Collected Voucher");
        bcCollectedVoucher.setComponentValue(financialReportByPayments.getCollectedVoucher());
        bcCollectedVoucher.setBill(currentBill);
        billComponentFacade.create(bcCollectedVoucher);

        BillComponent bcRefundedVoucher = new BillComponent();
        bcRefundedVoucher.setName("Refunded Voucher");
        bcRefundedVoucher.setComponentValue(financialReportByPayments.getRefundedVoucher());
        bcRefundedVoucher.setBill(currentBill);
        billComponentFacade.create(bcRefundedVoucher);

        BillComponent bcNetVoucherTotal = new BillComponent();
        bcNetVoucherTotal.setName("Net Voucher Total");
        bcNetVoucherTotal.setComponentValue(financialReportByPayments.getNetVoucherTotal());
        bcNetVoucherTotal.setBill(currentBill);
        billComponentFacade.create(bcNetVoucherTotal);

        BillComponent bcCollectedOtherNonCredit = new BillComponent();
        bcCollectedOtherNonCredit.setName("Collected Other Non-Credit");
        bcCollectedOtherNonCredit.setComponentValue(financialReportByPayments.getCollectedOtherNonCredit());
        bcCollectedOtherNonCredit.setBill(currentBill);
        billComponentFacade.create(bcCollectedOtherNonCredit);

        BillComponent bcRefundedOtherNonCredit = new BillComponent();
        bcRefundedOtherNonCredit.setName("Refunded Other Non-Credit");
        bcRefundedOtherNonCredit.setComponentValue(financialReportByPayments.getRefundedOtherNonCredit());
        bcRefundedOtherNonCredit.setBill(currentBill);
        billComponentFacade.create(bcRefundedOtherNonCredit);

        BillComponent bcNetOtherNonCreditTotal = new BillComponent();
        bcNetOtherNonCreditTotal.setName("Net Other Non-Credit Total");
        bcNetOtherNonCreditTotal.setComponentValue(financialReportByPayments.getNetOtherNonCreditTotal());
        bcNetOtherNonCreditTotal.setBill(currentBill);
        billComponentFacade.create(bcNetOtherNonCreditTotal);

        BillComponent bcShiftStartFunds = new BillComponent();
        bcShiftStartFunds.setName("Shift Start Funds");
        bcShiftStartFunds.setComponentValue(financialReportByPayments.getShiftStartFunds());
        bcShiftStartFunds.setBill(currentBill);
        billComponentFacade.create(bcShiftStartFunds);

        BillComponent bcFloatReceived = new BillComponent();
        bcFloatReceived.setName("Float Received");
        bcFloatReceived.setComponentValue(financialReportByPayments.getFloatReceived());
        bcFloatReceived.setBill(currentBill);
        billComponentFacade.create(bcFloatReceived);

        BillComponent bcFloatHandover = new BillComponent();
        bcFloatHandover.setName("Float Handover");
        bcFloatHandover.setComponentValue(financialReportByPayments.getFloatHandover());
        bcFloatHandover.setBill(currentBill);
        billComponentFacade.create(bcFloatHandover);

        BillComponent bcBankWithdrawals = new BillComponent();
        bcBankWithdrawals.setName("Bank Withdrawals");
        bcBankWithdrawals.setComponentValue(financialReportByPayments.getBankWithdrawals());
        bcBankWithdrawals.setBill(currentBill);
        billComponentFacade.create(bcBankWithdrawals);

        BillComponent bcBankDeposits = new BillComponent();
        bcBankDeposits.setName("Bank Deposits");
        bcBankDeposits.setComponentValue(financialReportByPayments.getBankDeposits());
        bcBankDeposits.setBill(currentBill);
        billComponentFacade.create(bcBankDeposits);

        BillComponent bcCashCollectedTransferIn = new BillComponent();
        bcCashCollectedTransferIn.setName("Cash Collected Transfer In");
        bcCashCollectedTransferIn.setComponentValue(financialReportByPayments.getCashCollectedTransferIn());
        bcCashCollectedTransferIn.setBill(currentBill);
        billComponentFacade.create(bcCashCollectedTransferIn);

        BillComponent bcCashGivenOutTransferOut = new BillComponent();
        bcCashGivenOutTransferOut.setName("Cash Given Out Transfer Out");
        bcCashGivenOutTransferOut.setComponentValue(financialReportByPayments.getCashGivenOutTransferOut());
        bcCashGivenOutTransferOut.setBill(currentBill);
        billComponentFacade.create(bcCashGivenOutTransferOut);

        BillComponent bcTotal = new BillComponent();
        bcTotal.setName("Total");
        bcTotal.setComponentValue(financialReportByPayments.getTotal());
        bcTotal.setBill(currentBill);
        billComponentFacade.create(bcTotal);

        BillComponent bcShortExcess = new BillComponent();
        bcShortExcess.setName("Short/Excess");
        bcShortExcess.setComponentValue(currentBill.getNetTotal() - financialReportByPayments.getTotal());
        bcShortExcess.setBill(currentBill);
        billComponentFacade.create(bcShortExcess);

        currentBill.getBillComponents().add(bcCollectedCash);
        currentBill.getBillComponents().add(bcRefundedCash);
        currentBill.getBillComponents().add(bcNetCashTotal);
        currentBill.getBillComponents().add(bcCollectedCreditCard);
        currentBill.getBillComponents().add(bcRefundedCreditCard);
        currentBill.getBillComponents().add(bcNetCreditCardTotal);
        currentBill.getBillComponents().add(bcCollectedVoucher);
        currentBill.getBillComponents().add(bcRefundedVoucher);
        currentBill.getBillComponents().add(bcNetVoucherTotal);
        currentBill.getBillComponents().add(bcCollectedOtherNonCredit);
        currentBill.getBillComponents().add(bcRefundedOtherNonCredit);
        currentBill.getBillComponents().add(bcNetOtherNonCreditTotal);
        currentBill.getBillComponents().add(bcShiftStartFunds);
        currentBill.getBillComponents().add(bcFloatReceived);
        currentBill.getBillComponents().add(bcFloatHandover);
        currentBill.getBillComponents().add(bcBankWithdrawals);

        return "/cashier/shift_end_summery_bill_print?faces-redirect=true";
    }

    public String settleHandoverStartBill() {
        if (handoverSubmitting) {
            return null;
        }
        handoverSubmitting = true;
        try {
        if (user == null) {
            JsfUtil.addErrorMessage("Please select a user to handover the shift.");
            return null;
        }
        if (user.equals(sessionController.getLoggedUser())) {
            JsfUtil.addErrorMessage("Cannot handover to yourself. Please select a different user.");
            return null;
        }
        if (blockedByPendingNonCashSettlement("create a handover")) {
            return null;
        }
        if (bundle == null) {
            JsfUtil.addErrorMessage("Error - Null Bundle");
            return null;
        }
        if (bundle.getBundles() == null) {
            JsfUtil.addErrorMessage("No Payments");
            return null;
        }
        if (bundle.getBundles().isEmpty()) {
            JsfUtil.addErrorMessage("No Payments to Handover");
            return null;
        }

        // Mandatory server-side validation: block handover if any float transfers are pending
        if (hasAtLeastOneFundTransferBillToReceive(null, null, sessionController.getLoggedUser(), null)) {
            JsfUtil.addErrorMessage("Cannot create handover: You have pending float transfers to receive. Please accept them before creating a handover.");
            return null;
        }
        if (hasAtLeastOneFundTransferBillToReceive(sessionController.getLoggedUser(), null, null, null)) {
            JsfUtil.addErrorMessage("Cannot create handover: You have float transfers you sent that are not yet accepted. Please ensure they are accepted before creating a handover.");
            return null;
        }

        // Config-gated checks for pending shift handovers (fund-transfer checks are handled
        // by the mandatory blocks above and do not need to be repeated here)
        if (configOptionApplicationController.getBooleanValueByKey("Restrict Handover When Incoming Handovers Exist", false)) {
            if (hasAtLeastOneHandoverBillToReceive(null, null, sessionController.getLoggedUser(), null)) {
                JsfUtil.addErrorMessage("Cannot create handover: You have pending handovers to receive. Please accept them first before creating a handover.");
                return null;
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("Restrict Handover When Outgoing Handovers Exist", false)) {
            if (hasAtLeastOneHandoverBillToReceive(sessionController.getLoggedUser(), null, null, null)) {
                JsfUtil.addErrorMessage("Cannot create handover: You have outgoing handovers pending acceptance. Please wait for recipients to accept them before creating a handover.");
                return null;
            }
        }

        boolean anyBundleSelected = false;
        for (ReportTemplateRowBundle b : bundle.getBundles()) {
            if (b.isSelected()) {
                anyBundleSelected = true;
            }
        }
        if (!anyBundleSelected) {
            JsfUtil.addErrorMessage("No Payments to Handover");
            return null;
        }

        boolean allowHandoverWithUnmatchedBalance = configOptionApplicationController.getBooleanValueByKey("Allow Handover with Unmatched Balance", true);
        if (!allowHandoverWithUnmatchedBalance) {
            for (ReportTemplateRowBundle b : bundle.getBundles()) {
                if (!b.isSelected()) {
                    JsfUtil.addErrorMessage("All collections must be selected for handover.");
                    return null;
                }
            }
            double totalCollected = bundle.getTotal() != null ? bundle.getTotal() : 0.0;
            double totalHandedOver = bundle.getHandoverTotal();
            if (Math.abs(totalCollected - totalHandedOver) > 0.01) {
                JsfUtil.addErrorMessage("Total Collected Value (" + totalCollected + ") and Total Handed Over Value (" + totalHandedOver + ") do not match. Cannot handover.");
                return null;
            }
        }

        bundle.setFromUser(sessionController.getLoggedUser());
        bundle.setToUser(user);

        currentBill = new Bill();

        String cbDeptId = billNumberGenerator.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE);

        currentBill.setDeptId(cbDeptId);
        currentBill.setInsId(cbDeptId);

        currentBill.setBillType(BillType.CashHandoverCreateBill);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE);
        currentBill.setBillClassType(BillClassType.PreBill);

        currentBill.setReferenceBill(bundle.getStartBill());

        currentBill.setInstitution(sessionController.getInstitution());
        currentBill.setFromDate(cashbookDate);

        currentBill.setDepartment(sessionController.getDepartment());
        currentBill.setFromDepartment(cashbookDepartment);

        currentBill.setStaff(sessionController.getLoggedUser().getStaff());
        currentBill.setFromStaff(sessionController.getLoggedUser().getStaff());
        currentBill.setToStaff(user.getStaff());

        currentBill.setToWebUser(user);
        currentBill.setFromWebUser(sessionController.getLoggedUser());
        currentBill.setWebUser(sessionController.getLoggedUser());

        currentBill.setBillDate(new Date());
        currentBill.setBillTime(new Date());
        // Persist the amount actually handed over (totalOut tracks selected
        // payment rows) plus the net cash float. Using bundle.getTotal() here
        // would inflate the bill when the cashier partially selected non-cash
        // rows, and the accept page would then credit phantom float to the
        // receiver.
        double totalOut = bundle.getTotalOut() != null ? bundle.getTotalOut() : 0.0;
        double handoverBillTotal = totalOut + bundle.getCashFloatNetTotal();
        currentBill.setTotal(handoverBillTotal);
        currentBill.setNetTotal(handoverBillTotal);

        currentBill.setCreatedAt(new Date());
        currentBill.setCreater(sessionController.getLoggedUser());

        billController.save(currentBill);

        Bill denos = new Bill();
        denos.setDepartment(sessionController.getDepartment());
        denos.setInstitution(sessionController.getDepartment().getInstitution());
        denos.setCreater(sessionController.getLoggedUser());
        denos.setBillDate(new Date());
        denos.setStaff(sessionController.getLoggedUser().getStaff());
        denos.setBillType(BillType.FUND_SHIFT_COMPONANT_HANDOVER_CREATE);
        denos.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_DENOMINATION_HANDOVER_CREATE);
        denos.setDeptId("");
        denos.setInsId("");
        denos.setFromWebUser(sessionController.getLoggedUser());
        denos.setToWebUser(user);
        denos.setReferenceBill(currentBill);
        denos.setCreatedAt(new Date());
        billFacade.create(denos);
        Double cashHandover = 0.0;
        if (bundle.getDenominationTransactions() != null) {
            for (DenominationTransaction dt : bundle.getDenominationTransactions()) {
                dt.setBill(denos);
                if (dt.getDenominationValue() != null) {
                    cashHandover += dt.getDenominationValue();
                }
                denominationTransactionController.save(dt);
            }
        }
        denos.setTotal(cashHandover);
        denos.setNetTotal(cashHandover);
        billFacade.edit(denos);

        drawerController.updateDrawerForOuts(currentBill, PaymentMethod.Cash, cashHandover, sessionController.getLoggedUser());

        for (ReportTemplateRowBundle shiftBundle : bundle.getBundles()) {
            if (shiftBundle.isSelected() && !shiftBundle.isFloatRow()) {
                String id = billNumberGenerator.departmentBillNumberGeneratorYearly(department, BillTypeAtomic.FUND_SHIFT_COMPONANT_HANDOVER_CREATE);
                Bill shiftHandoverComponantBill = new Bill();
                shiftHandoverComponantBill.setReferenceNumber(shiftBundle.getBundleType());
                shiftHandoverComponantBill.setDeptId(id);
                shiftHandoverComponantBill.setInsId(id);
                billController.save(shiftHandoverComponantBill);
                shiftHandoverComponantBill.setDepartment(shiftBundle.getDepartment());
                shiftHandoverComponantBill.setInstitution(shiftBundle.getDepartment().getInstitution());
                shiftHandoverComponantBill.setCreater(sessionController.getLoggedUser());
                shiftHandoverComponantBill.setBillDate(shiftBundle.getDate());
                billController.save(shiftHandoverComponantBill);
                shiftHandoverComponantBill.setStaff(shiftBundle.getUser().getStaff());
                shiftHandoverComponantBill.setBillType(BillType.FUND_SHIFT_COMPONANT_HANDOVER_CREATE);
                shiftHandoverComponantBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_COMPONANT_HANDOVER_CREATE);
                billController.save(shiftHandoverComponantBill);
                shiftHandoverComponantBill.setDeptId(id);
                shiftHandoverComponantBill.setInsId(id);
                shiftHandoverComponantBill.setFromWebUser(sessionController.getLoggedUser());
                shiftHandoverComponantBill.setToWebUser(user);
                billController.save(shiftHandoverComponantBill);
                shiftHandoverComponantBill.setReferenceBill(currentBill);
                billController.save(shiftHandoverComponantBill);
                shiftHandoverComponantBill.setCreatedAt(new Date());
                billController.save(shiftHandoverComponantBill);

                Double componantTotal = 0.0;

                for (ReportTemplateRow row : shiftBundle.getReportTemplateRows()) {
                    if (row.getPayment() == null) {
                        continue;
                    }
                    Payment p = row.getPayment();
                    if (p.getPaymentMethod() == null) {
                        continue;
                    }
                    // Skip fund transfer payments - they have their own drawer lifecycle
                    // and must not be reprocessed during handover creation
                    if (isFundTransferPayment(p)) {
                        continue;
                    }
                    if (p.getPaymentMethod() != PaymentMethod.Cash && p.isSelectedForHandover() == false) {
                        continue;
                    }
                    if (p.getPaymentMethod() == PaymentMethod.Cash && shiftBundle.getSelectAllCashToHandover() == false) {
                        continue;
                    }

                    p.setHandingOverStarted(true);
                    p.setHandingOverCompleted(false);
                    componantTotal += p.getPaidValue();
                    paymentController.save(p);
                    if (p.getPaymentMethod() != PaymentMethod.Cash) {
                        drawerController.updateDrawer(currentBill, 0 - p.getPaidValue(), p.getPaymentMethod(), sessionController.getLoggedUser());
                    }

                    PaymentHandoverItem phi = new PaymentHandoverItem(p);
                    phi.setHandoverCreatedBill(currentBill);
                    phi.setHandoverShiftComponantBill(shiftHandoverComponantBill);
                    phi.setHandoverShiftBill(shiftBundle.getStartBill());
                    paymentHandoverItemController.save(phi);

                }
                shiftHandoverComponantBill.setTotal(componantTotal);
                shiftHandoverComponantBill.setNetTotal(componantTotal);
                billFacade.edit(shiftHandoverComponantBill);
            }
        }

        billController.save(currentBill);
        bundle.setHandoverBill(currentBill);

        // Mark float transfer payments for this user as handingOverStarted=true so they
        // no longer reappear in the shift end page. All fund transfers are guaranteed accepted
        // at this point (validated at the start of this method).
        Bill shiftStartBillForFloats = bundle.getStartBill();
        if (bundle.isCountedFundTransferPaymentsTracked()) {
            // Mark exactly the floats counted into this handover's Net Float — including
            // received floats that pre-date the current shift, which a shift-bounded re-query
            // would miss, leaving them to reappear on every later handover (#24170).
            // Each is linked to the handover via a PaymentHandoverItem (no componant bill,
            // so componant-based payment lookups are unaffected) for recall/reject to reset.
            for (Payment counted : bundle.getCountedFundTransferPayments()) {
                if (counted == null || counted.getId() == null) {
                    continue;
                }
                Payment ftp = paymentFacade.find(counted.getId());
                if (ftp == null || ftp.isRetired() || ftp.isCancelled()
                        || ftp.isHandingOverStarted() || ftp.getCashbookEntryStated()) {
                    continue;
                }
                ftp.setHandingOverStarted(true);
                paymentController.save(ftp);
                PaymentHandoverItem floatPhi = new PaymentHandoverItem(ftp);
                floatPhi.setHandoverCreatedBill(currentBill);
                floatPhi.setHandoverShiftBill(shiftStartBillForFloats);
                paymentHandoverItemController.save(floatPhi);
                ReportTemplateRow floatRow = new ReportTemplateRow();
                floatRow.setPayment(ftp);
                bundle.getReportTemplateRows().add(floatRow);
            }
        } else if (shiftStartBillForFloats != null && shiftStartBillForFloats.getId() != null) {
            Map<String, Object> floatParams = new HashMap<>();
            String floatJpql = "SELECT p FROM Payment p JOIN p.bill b "
                    + "WHERE ((b.billTypeAtomic = :ftBill AND p.creater = :cu) "
                    + "OR (b.billTypeAtomic = :ftRecv AND p.floatRecipient = :cu)) "
                    + "AND p.retired = false "
                    + "AND p.cancelled = false "
                    + "AND p.handingOverStarted = false "
                    + "AND p.cashbookEntryStated = false "
                    + "AND b.id > :sid";
            floatParams.put("cu", sessionController.getLoggedUser());
            floatParams.put("ftBill", BillTypeAtomic.FUND_TRANSFER_BILL);
            floatParams.put("ftRecv", BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL);
            floatParams.put("sid", shiftStartBillForFloats.getId());
            List<Payment> floatPaymentsToMark = paymentFacade.findByJpql(floatJpql, floatParams);
            for (Payment ftp : floatPaymentsToMark) {
                ftp.setHandingOverStarted(true);
                paymentController.save(ftp);
                ReportTemplateRow floatRow = new ReportTemplateRow();
                floatRow.setPayment(ftp);
                bundle.getReportTemplateRows().add(floatRow);
            }
        }

        bundle.setCashHandoverValue(bundle.getDenominatorValue());

        createHandoverProofMissingBillIfNeeded(currentBill);

        return "/cashier/handover_creation_print_summary?faces-redirect=true";
        } finally {
            handoverSubmitting = false;
        }
    }

    private void createHandoverProofMissingBillIfNeeded(Bill handoverCreateBill) {
        List<Payment> proofMissingPayments = new ArrayList<>();
        if (bundle != null && bundle.getBundles() != null) {
            for (ReportTemplateRowBundle cb : bundle.getBundles()) {
                if (cb == null || cb.getReportTemplateRows() == null) {
                    continue;
                }
                for (ReportTemplateRow r : cb.getReportTemplateRows()) {
                    if (r != null && r.getPayment() != null && r.getPayment().isHandoverProofMissing()) {
                        proofMissingPayments.add(r.getPayment());
                    }
                }
            }
        }
        if (proofMissingPayments.isEmpty()) {
            return;
        }
        Bill proofMissingBill = new Bill();
        String pmBillNo = billNumberGenerator.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.HANDOVER_PROOF_MISSING_BILL);
        proofMissingBill.setDeptId(pmBillNo);
        proofMissingBill.setBillType(BillType.HandoverProofMissing);
        proofMissingBill.setBillTypeAtomic(BillTypeAtomic.HANDOVER_PROOF_MISSING_BILL);
        proofMissingBill.setBillDate(new Date());
        proofMissingBill.setBillTime(new Date());
        proofMissingBill.setCreatedAt(new Date());
        proofMissingBill.setCreater(sessionController.getLoggedUser());
        proofMissingBill.setDepartment(sessionController.getDepartment());
        proofMissingBill.setInstitution(sessionController.getInstitution());
        proofMissingBill.setFromWebUser(sessionController.getLoggedUser());
        proofMissingBill.setToWebUser(user);
        proofMissingBill.setReferenceBill(handoverCreateBill);
        double proofMissingTotal = 0.0;
        for (Payment orig : proofMissingPayments) {
            proofMissingTotal += Math.abs(orig.getPaidValue());
        }
        proofMissingBill.setTotal(proofMissingTotal);
        proofMissingBill.setNetTotal(proofMissingTotal);
        billController.save(proofMissingBill);
        for (Payment orig : proofMissingPayments) {
            Payment clone = orig.clonePaymentForNewBill();
            clone.setBill(proofMissingBill);
            clone.setHandoverProofMissing(true);
            clone.setCreatedAt(new Date());
            paymentController.save(clone);
            Map<String, Object> phiParams = new HashMap<>();
            String phiJpql = "SELECT phi FROM PaymentHandoverItem phi WHERE phi.payment = :p AND phi.handoverCreatedBill = :b";
            phiParams.put("p", orig);
            phiParams.put("b", handoverCreateBill);
            List<PaymentHandoverItem> phis = paymentHandoverItemFacade.findByJpql(phiJpql, phiParams);
            if (!phis.isEmpty()) {
                PaymentHandoverItem phi = phis.get(0);
                phi.setHandoverProofMissing(true);
                phi.setProofMissingBill(proofMissingBill);
                paymentHandoverItemFacade.edit(phi);
            }
        }
    }

    public String navigateToSettleHandoverProofMissingBill() {
        if (!webUserController.hasPrivilege("SettleHandoverProofMissing")) {
            JsfUtil.addErrorMessage("You do not have the required privilege to settle a proof missing bill.");
            return null;
        }
        if (selectedBill == null || selectedBill.getId() == null) {
            JsfUtil.addErrorMessage("No proof missing bill selected.");
            return null;
        }
        Bill fresh = billFacade.find(selectedBill.getId());
        if (fresh == null || fresh.getBillType() != BillType.HandoverProofMissing) {
            JsfUtil.addErrorMessage("Selected bill is not a proof missing bill.");
            return null;
        }
        if (fresh.isCancelled()) {
            JsfUtil.addErrorMessage("Cannot settle a cancelled bill.");
            return null;
        }
        if (fresh.isPaid()) {
            JsfUtil.addErrorMessage("This proof missing bill has already been fully settled.");
            return null;
        }
        selectedBill = fresh;
        currentBill = new Bill();
        currentPayment = new Payment();
        currentPayment.setPaidValue(fresh.getNetTotal());
        return "/cashier/settle_handover_proof_missing?faces-redirect=true";
    }

    public String settleHandoverProofMissingBill() {
        if (!webUserController.hasPrivilege("SettleHandoverProofMissing")) {
            JsfUtil.addErrorMessage("You do not have the required privilege to settle a proof missing bill.");
            return "";
        }
        if (currentPayment == null || currentPayment.getPaidValue() <= 0) {
            JsfUtil.addErrorMessage("Please enter a valid settlement amount greater than zero.");
            return "";
        }
        if (currentBill == null) {
            JsfUtil.addErrorMessage("No settlement context found.");
            return "";
        }
        if (selectedBill == null || selectedBill.getId() == null) {
            JsfUtil.addErrorMessage("No proof missing bill selected.");
            return "";
        }
        Bill fresh = billFacade.find(selectedBill.getId());
        if (fresh == null || fresh.getBillType() != BillType.HandoverProofMissing) {
            JsfUtil.addErrorMessage("Selected bill is not a proof missing bill.");
            return "";
        }
        if (fresh.isCancelled()) {
            JsfUtil.addErrorMessage("Cannot settle a cancelled bill.");
            return "";
        }
        if (fresh.isPaid()) {
            JsfUtil.addErrorMessage("This proof missing bill has already been fully settled.");
            return "";
        }
        selectedBill = fresh;
        try {
            currentBill.setBillType(BillType.HandoverProofMissingSettlement);
            currentBill.setBillTypeAtomic(BillTypeAtomic.HANDOVER_PROOF_MISSING_SETTLEMENT_BILL);
            currentBill.setBillDate(new Date());
            currentBill.setBillTime(new Date());
            currentBill.setCreatedAt(new Date());
            currentBill.setTotal(currentPayment.getPaidValue());
            currentBill.setNetTotal(currentPayment.getPaidValue());
            currentBill.setReferenceBill(selectedBill);
            currentBill.setFromDepartment(sessionController.getDepartment());
            currentBill.setFromInstitution(sessionController.getInstitution());
            currentBill.setFromStaff(sessionController.getLoggedUser().getStaff());
            currentBill.setFromWebUser(sessionController.getLoggedUser());
            currentBill.setCreater(sessionController.getLoggedUser());
            billController.save(currentBill);

            currentPayment.setCreatedAt(new Date());
            currentPayment.setBill(currentBill);
            currentPayment.setCurrentHolder(sessionController.getLoggedUser());
            paymentController.save(currentPayment);

            selectedBill.setPaid(true);
            selectedBill.setEditedAt(new Date());
            selectedBill.setEditor(sessionController.getLoggedUser());
            billController.save(selectedBill);

            Map<String, Object> phiParams = new HashMap<>();
            String phiJpql = "SELECT phi FROM PaymentHandoverItem phi WHERE phi.proofMissingBill = :b";
            phiParams.put("b", selectedBill);
            List<PaymentHandoverItem> phis = paymentHandoverItemFacade.findByJpql(phiJpql, phiParams);
            for (PaymentHandoverItem phi : phis) {
                phi.setProofMissingSettlement(currentBill);
                paymentHandoverItemFacade.edit(phi);
            }

            JsfUtil.addSuccessMessage("Proof missing settlement recorded successfully.");
            return "/cashier/settle_handover_proof_missing_print?faces-redirect=true";
        } catch (Exception e) {
            if (currentBill != null && currentBill.getId() != null) {
                try {
                    currentBill.setCancelled(true);
                    billController.save(currentBill);
                } catch (Exception ignore) {
                }
            }
            JsfUtil.addErrorMessage("Failed to record settlement: " + e.getMessage());
            return "";
        }
    }

    public String navigateToViewShiftEndCashInHandBill(Bill cashInHandBillToView) {
        if (cashInHandBillToView == null) {
            JsfUtil.addErrorMessage("No Bill");
            return null;
        }
        if (cashInHandBillToView.getBillTypeAtomic() == null) {
            JsfUtil.addErrorMessage("No Bill Type");
            return null;
        }
        if (cashInHandBillToView.getBillTypeAtomic() != BillTypeAtomic.FUND_SHIFT_END_CASH_RECORD) {
            JsfUtil.addErrorMessage("Wrong Bill Type");
            return null;
        }
        bundle = new ReportTemplateRowBundle();
        bundle.setHandoverBill(cashInHandBillToView);
        bundle.setFromUser(cashInHandBillToView.getCreater());
        bundle.setToUser(cashInHandBillToView.getCreater());
        bundle.setUser(cashInHandBillToView.getCreater());
        bundle.setStartBill(cashInHandBillToView.getReferenceBill());
        List<DenominationTransaction> denominationTransactionsInCashHandover = billService.fetchDenominationTransactionFromBill(cashInHandBillToView);
        bundle.setDenominationTransactions(denominationTransactionsInCashHandover);
        bundle.setShiftHandoverReceipt(ShiftHandoverReceipt.fromJson(cashInHandBillToView.getPaymentBreakdown()));
        return "shift_end_cash_in_hand_print?faces-redirect=true";
    }

    public String settleRecordingShiftEndCashInHand() {
        if (bundle == null) {
            JsfUtil.addErrorMessage("Error - Null Bundle");
            return null;
        }
        // Pressing Enter submits without the blur event, so work the denomination
        // values out again from the submitted counts. This also refreshes the
        // receipt's actual cash, which stays null when no cash was typed.
        bundle.calculateTotalHandoverByDenominationQuantities();
        ShiftHandoverReceipt handoverReceipt = bundle.getShiftHandoverReceipt();
        if (handoverReceipt != null && handoverReceipt.isCarriedForwardMoreThanCashInHand()) {
            JsfUtil.addErrorMessage("Cash Left for Next Cashier cannot be more than the cash in hand.");
            return null;
        }

        bundle.setFromUser(sessionController.getLoggedUser());
        bundle.setToUser(user);

        currentBill = new Bill();

        String cbDeptId = billNumberGenerator.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.FUND_SHIFT_END_CASH_RECORD);

        currentBill.setDeptId(cbDeptId);
        currentBill.setInsId(cbDeptId);

        currentBill.setBillType(BillType.RecordShiftEndCash);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_END_CASH_RECORD);
        currentBill.setBillClassType(BillClassType.PreBill);

        currentBill.setReferenceBill(bundle.getStartBill());

        currentBill.setInstitution(sessionController.getInstitution());
        currentBill.setFromDate(cashbookDate);

        currentBill.setDepartment(sessionController.getDepartment());
        currentBill.setFromDepartment(cashbookDepartment);

        currentBill.setStaff(sessionController.getLoggedUser().getStaff());
        currentBill.setFromStaff(sessionController.getLoggedUser().getStaff());
        currentBill.setWebUser(sessionController.getLoggedUser());

        currentBill.setBillDate(new Date());
        currentBill.setBillTime(new Date());

        currentBill.setCreatedAt(new Date());
        currentBill.setCreater(sessionController.getLoggedUser());

        currentBill.setFromWebUser(sessionController.getLoggedUser());
        currentBill.setToWebUser(user);

        if (handoverReceipt != null) {
            handoverReceipt.setOtherMethodsFrom(bundle.getPaymentMethodHandoverTransactions());
            currentBill.setPaymentBreakdown(handoverReceipt.toJson());
        }

        billController.save(currentBill);

        List<DenominationTransaction> allHandoverTransactions = new ArrayList<>();
        if (bundle.getDenominationTransactions() != null) {
            allHandoverTransactions.addAll(bundle.getDenominationTransactions());
        }
        if (bundle.getPaymentMethodHandoverTransactions() != null) {
            allHandoverTransactions.addAll(bundle.getPaymentMethodHandoverTransactions());
        }

        Double totalHandover = 0.0;
        for (DenominationTransaction dt : allHandoverTransactions) {
            dt.setBill(currentBill);
            if (dt.getDenominationValue() != null) {
                totalHandover += dt.getDenominationValue();
            }
            denominationTransactionController.save(dt);
        }
        currentBill.setTotal(totalHandover);
        currentBill.setNetTotal(totalHandover);

        billController.save(currentBill);
        bundle.setHandoverBill(currentBill);
        // Combine cash + non-cash rows into one list so the print page — which reads
        // bundle.denominationTransactions directly, the same field
        // navigateToViewShiftEndCashInHandBill() re-populates with every
        // DenominationTransaction row saved against this bill when viewed later —
        // renders both consistently regardless of entry point.
        bundle.setDenominationTransactions(allHandoverTransactions);

        return "/cashier/shift_end_cash_in_hand_print?faces-redirect=true";
    }

// </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="BalanceTransferFundBill">
    /**
     *
     * User click to Crete Transfer Bill Add (fromStaff 0 the user) Select User
     * to transfer (toStaff) settle to print
     *
     */
    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="BalanceTransferReceiveFundBill">
    /**
     *
     * pavan
     *
     * Another User create a BalanceTransferFundBill It has a toStaff attribute
     * loggedUser.getStaff =toStaff List such bills Click on one of them Copy
     * Payments from BalanceTransferFundBill User may change them settle to
     * print
     *
     * @return
     */
    public void fillFundTransferBillsForMeToReceive() {
        fundTransferBillsToReceive = fillFundTransferBillsToReceive(null, null, sessionController.getLoggedUser(), null);
        if (fundTransferBillsToReceive != null) {
            fundTransferBillsToReceiveCount = fundTransferBillsToReceive.size();
        } else {
            fundTransferBillsToReceiveCount = 0;
        }
    }

    public List<Bill> fillFundTransferBillsToReceive(WebUser fromUser,
            Staff fromStaff,
            WebUser toUser,
            Staff toStaff) {
        Map<String, Object> params = new HashMap<>();

        StringBuilder jpql = new StringBuilder(
                "select s from Bill s "
                + "where s.retired=:ret "
                + "and (s.cancelled = false or s.cancelled is null) "
                + "and s.billTypeAtomic=:btype "
                + "and s.referenceBill is null "
        );

        params.put("ret", false);
        params.put("btype", BillTypeAtomic.FUND_TRANSFER_BILL);

        if (fromStaff != null) {
            jpql.append("and s.fromStaff=:fStaff ");
            params.put("fStaff", fromStaff);
        }
        if (fromUser != null) {
            jpql.append("and s.fromWebUser=:fUser ");
            params.put("fUser", fromUser);
        }
        if (toStaff != null) {
            jpql.append("and s.toStaff=:tStaff ");
            params.put("tStaff", toStaff);
        }
        if (toUser != null) {
            jpql.append("and s.toWebUser=:tUser ");
            params.put("tUser", toUser);
        }

        jpql.append("order by s.createdAt");

        return billFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);
    }

    // Float Out Cancellation Methods
    public void fillMyFundTransferBillsOut() {
        Map<String, Object> params = new HashMap<>();
        StringBuilder jpql = new StringBuilder(
                "select s from Bill s "
                + "where s.retired=:ret "
                + "and s.billTypeAtomic=:btype "
                + "and s.fromWebUser=:fromUser "
                + "and s.createdAt between :fd and :td "
        );
        params.put("ret", false);
        params.put("btype", BillTypeAtomic.FUND_TRANSFER_BILL);
        params.put("fromUser", sessionController.getLoggedUser());
        params.put("fd", getMyFloatOutsFromDate());
        params.put("td", getMyFloatOutsToDate());
        jpql.append("order by s.createdAt desc");
        myFundTransferBillsOut = billFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);
    }

    public String navigateToMyFundTransferBillsOut() {
        myFloatOutsFromDate = CommonFunctions.getStartOfDay(CommonFunctions.getAddedDate(new Date(), -30));
        myFloatOutsToDate = CommonFunctions.getEndOfDay(new Date());
        fillMyFundTransferBillsOut();
        return "/cashier/fund_transfer_bills_my_float_outs?faces-redirect=true";
    }

    public void fillMyFundTransferBillsIn() {
        Map<String, Object> params = new HashMap<>();
        StringBuilder jpql = new StringBuilder(
                "select s from Bill s "
                + "where s.retired=:ret "
                + "and s.billTypeAtomic=:btype "
                + "and s.toWebUser=:toUser "
                + "and s.createdAt between :fd and :td "
        );
        params.put("ret", false);
        params.put("btype", BillTypeAtomic.FUND_TRANSFER_BILL);
        params.put("toUser", sessionController.getLoggedUser());
        params.put("fd", getMyFloatInsFromDate());
        params.put("td", getMyFloatInsToDate());
        jpql.append("order by s.createdAt desc");
        myFundTransferBillsIn = billFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);
    }

    public String navigateToMyFundTransferBillsIn() {
        myFloatInsFromDate = CommonFunctions.getStartOfDay(CommonFunctions.getAddedDate(new Date(), -30));
        myFloatInsToDate = CommonFunctions.getEndOfDay(new Date());
        fillMyFundTransferBillsIn();
        return "/cashier/fund_transfer_bills_my_float_ins?faces-redirect=true";
    }

    public String navigateToFundTransferReport() {
        fromDate = CommonFunctions.getStartOfDay(CommonFunctions.getAddedDate(new Date(), -30));
        toDate = CommonFunctions.getEndOfDay(new Date());
        user = null;
        fillFundTransferReport();
        return "/reports/cashier_reports/float_transfer_report?faces-redirect=true";
    }

    public String navigateToMyFundTransferReport() {
        fromDate = CommonFunctions.getStartOfDay(CommonFunctions.getAddedDate(new Date(), -30));
        toDate = CommonFunctions.getEndOfDay(new Date());
        fillMyFundTransferReport();
        return "/cashier/my_float_transfer_report?faces-redirect=true";
    }

    public void fillMyFundTransferReport() {
        Map<String, Object> params = new HashMap<>();
        WebUser loggedUser = sessionController.getLoggedUser();

        params.put("ret", false);
        params.put("btype", BillTypeAtomic.FUND_TRANSFER_BILL);
        params.put("loggedUser", loggedUser);
        params.put("fd", fromDate);
        params.put("td", toDate);

        String outJpql = "select s from Bill s "
                + "where s.retired=:ret "
                + "and s.billTypeAtomic=:btype "
                + "and s.fromWebUser=:loggedUser "
                + "and s.createdAt between :fd and :td "
                + "order by s.createdAt desc";
        myFundTransferBillsOut = billFacade.findByJpql(outJpql, params, TemporalType.TIMESTAMP);

        String inJpql = "select s from Bill s "
                + "where s.retired=:ret "
                + "and s.billTypeAtomic=:btype "
                + "and s.toWebUser=:loggedUser "
                + "and s.createdAt between :fd and :td "
                + "order by s.createdAt desc";
        myFundTransferBillsIn = billFacade.findByJpql(inJpql, params, TemporalType.TIMESTAMP);

        params.put("btype", BillTypeAtomic.FUND_TRANSFER_REQUEST);
        String reqJpql = "select s from Bill s "
                + "where s.retired=:ret "
                + "and s.billTypeAtomic=:btype "
                + "and s.fromWebUser=:loggedUser "
                + "and s.createdAt between :fd and :td "
                + "order by s.createdAt desc";
        myFundTransferRequestsOut = billFacade.findByJpql(reqJpql, params, TemporalType.TIMESTAMP);
    }

    public void fillFundTransferReport() {
        fillFundTransferReportBills();
        fillFundTransferRequestReportBills();
    }

    public void fillFundTransferReportBills() {
        Map<String, Object> params = new HashMap<>();
        StringBuilder jpql = new StringBuilder(
                "select s from Bill s "
                + "where s.retired=:ret "
                + "and s.billTypeAtomic=:btype "
                + "and s.createdAt between :fd and :td "
        );
        params.put("ret", false);
        params.put("btype", BillTypeAtomic.FUND_TRANSFER_BILL);
        params.put("fd", fromDate);
        params.put("td", toDate);
        if (user != null) {
            jpql.append("and s.fromWebUser=:fromUser ");
            params.put("fromUser", user);
        }
        jpql.append("order by s.createdAt desc");
        fundTransferReportBills = billFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);
    }

    public void fillFundTransferRequestReportBills() {
        Map<String, Object> params = new HashMap<>();
        StringBuilder jpql = new StringBuilder(
                "select s from Bill s "
                + "where s.retired=:ret "
                + "and s.billTypeAtomic=:btype "
                + "and s.createdAt between :fd and :td "
        );
        params.put("ret", false);
        params.put("btype", BillTypeAtomic.FUND_TRANSFER_REQUEST);
        params.put("fd", fromDate);
        params.put("td", toDate);
        if (user != null) {
            jpql.append("and s.fromWebUser=:fromUser ");
            params.put("fromUser", user);
        }
        jpql.append("order by s.createdAt desc");
        fundTransferRequestReportBills = billFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);
    }

    /**
     * Navigates to the fund transfer bill cancellation page.
     *
     * Security validations already implemented: - Bill null check - Bill type
     * validation (must be FUND_TRANSFER_BILL) - Already cancelled check
     * (bill.isCancelled()) - Already accepted check (referenceBill != null
     * means accepted) - Ownership authorization (fromWebUser must match logged
     * user)
     *
     * Added per GitHub issue #17652: Audit logging for unauthorized access
     * attempts to track when non-originator users try to cancel another user's
     * float transfer.
     *
     * @param bill The fund transfer bill to cancel
     * @return Navigation outcome to cancellation page, or empty string if
     * validation fails
     */
    public String navigateToFundTransferBillCancel(Bill bill) {
        if (bill == null) {
            JsfUtil.addErrorMessage("No bill selected");
            return "";
        }
        if (bill.getBillTypeAtomic() != BillTypeAtomic.FUND_TRANSFER_BILL) {
            JsfUtil.addErrorMessage("Invalid bill type");
            return "";
        }
        if (bill.isCancelled()) {
            JsfUtil.addErrorMessage("This float transfer has already been cancelled");
            return "";
        }
        if (bill.getReferenceBill() != null) {
            JsfUtil.addErrorMessage("This float transfer has already been accepted and cannot be cancelled");
            return "";
        }
        // Ownership check: Only the originator (fromWebUser) can cancel their own float transfer
        if (bill.getFromWebUser() == null
                || !bill.getFromWebUser().equals(sessionController.getLoggedUser())) {
            // Audit log unauthorized cancellation attempt (GitHub issue #17652)
            String beforeJson = String.format(
                    "{\"billId\": %d, \"billDeptId\": \"%s\", \"originatorUserId\": %d, \"attemptingUserId\": %d}",
                    bill.getId(),
                    bill.getDeptId() != null ? bill.getDeptId() : "",
                    bill.getFromWebUser() != null ? bill.getFromWebUser().getId() : 0,
                    sessionController.getLoggedUser() != null ? sessionController.getLoggedUser().getId() : 0
            );
            AuditEvent auditEvent = auditEventController.createNewAuditEvent(
                    "Unauthorized Fund Transfer Cancellation Attempt - Navigation",
                    beforeJson,
                    bill.getId()
            );
            auditEventController.failAuditEvent(auditEvent,
                    "Non-originator user attempted to access fund transfer cancellation page");
            JsfUtil.addErrorMessage("You can only cancel float transfers you created");
            return "";
        }
        fundTransferBillToCancel = bill;
        fundTransferCancellationReason = null;
        // Load payments for display
        if (fundTransferBillToCancel.getPayments() == null || fundTransferBillToCancel.getPayments().isEmpty()) {
            fundTransferBillToCancel.setPayments(findPaymentsForBill(fundTransferBillToCancel));
        }
        return "/cashier/fund_transfer_bill_cancel?faces-redirect=true";
    }

    public String navigateToViewFundTransferBill(Bill bill) {
        if (bill == null) {
            JsfUtil.addErrorMessage("No bill selected");
            return "";
        }
        currentBill = bill;
        if (currentBill.getPayments() == null || currentBill.getPayments().isEmpty()) {
            currentBill.setPayments(findPaymentsForBill(currentBill));
        }
        currentBillPayments = currentBill.getPayments();
        return "/cashier/fund_transfer_bill_print?faces-redirect=true";
    }

    /**
     * Executes the fund transfer bill cancellation.
     *
     * Security validations already implemented: - Bill null check - Fresh
     * database reload to prevent stale state attacks - Already cancelled check
     * (freshBill.isCancelled()) - Already accepted check (referenceBill != null
     * means accepted) - Ownership authorization (fromWebUser must match logged
     * user) - Cancellation reason required validation
     *
     * Added per GitHub issue #17652: Audit logging for unauthorized execution
     * attempts to track when non-originator users try to execute cancellation
     * of another user's float transfer (defense in depth - complements
     * navigation check).
     *
     * @return Navigation outcome to cancellation print page, or empty string if
     * validation fails
     */
    public String cancelFundTransferBill() {
        if (com.divudi.core.util.CancellationBillCheck.refuse(fundTransferBillToCancel)) {
            return "";
        }
        // Re-validate before executing
        if (fundTransferBillToCancel == null) {
            JsfUtil.addErrorMessage("No bill selected for cancellation");
            return "";
        }
        // Refresh from database to check current state
        Bill freshBill = billFacade.find(fundTransferBillToCancel.getId());
        if (freshBill.isCancelled()) {
            JsfUtil.addErrorMessage("This float transfer has already been cancelled");
            return "";
        }
        if (freshBill.getReferenceBill() != null) {
            JsfUtil.addErrorMessage("This float transfer has been accepted and cannot be cancelled");
            return "";
        }
        // Ownership check: Only the originator (fromWebUser) can execute cancellation
        if (freshBill.getFromWebUser() == null
                || !freshBill.getFromWebUser().equals(sessionController.getLoggedUser())) {
            // Audit log unauthorized cancellation execution attempt (GitHub issue #17652)
            String beforeJson = String.format(
                    "{\"billId\": %d, \"billDeptId\": \"%s\", \"originatorUserId\": %d, \"attemptingUserId\": %d}",
                    freshBill.getId(),
                    freshBill.getDeptId() != null ? freshBill.getDeptId() : "",
                    freshBill.getFromWebUser() != null ? freshBill.getFromWebUser().getId() : 0,
                    sessionController.getLoggedUser() != null ? sessionController.getLoggedUser().getId() : 0
            );
            AuditEvent auditEvent = auditEventController.createNewAuditEvent(
                    "Unauthorized Fund Transfer Cancellation Attempt - Execution",
                    beforeJson,
                    freshBill.getId()
            );
            auditEventController.failAuditEvent(auditEvent,
                    "Non-originator user attempted to execute fund transfer cancellation");
            JsfUtil.addErrorMessage("You are not authorized to cancel this float transfer");
            return "";
        }
        if (fundTransferCancellationReason == null || fundTransferCancellationReason.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Cancellation reason is required");
            return "";
        }

        // Create cancellation bill
        fundTransferCancellationBill = new CancelledBill();
        fundTransferCancellationBill.setBillType(BillType.FundTransferBill);
        fundTransferCancellationBill.setBillTypeAtomic(BillTypeAtomic.FUND_TRANSFER_BILL_CANCELLED);
        fundTransferCancellationBill.setBillClassType(BillClassType.CancelledBill);

        // Copy department info from original
        fundTransferCancellationBill.setDepartment(fundTransferBillToCancel.getDepartment());
        fundTransferCancellationBill.setInstitution(fundTransferBillToCancel.getInstitution());

        // Copy from/to info
        fundTransferCancellationBill.setFromStaff(fundTransferBillToCancel.getFromStaff());
        fundTransferCancellationBill.setFromWebUser(fundTransferBillToCancel.getFromWebUser());
        fundTransferCancellationBill.setToStaff(fundTransferBillToCancel.getToStaff());
        fundTransferCancellationBill.setToWebUser(fundTransferBillToCancel.getToWebUser());

        // Set audit fields
        fundTransferCancellationBill.setCreater(sessionController.getLoggedUser());
        fundTransferCancellationBill.setCreatedAt(new Date());
        fundTransferCancellationBill.setBillDate(new Date());
        fundTransferCancellationBill.setBillTime(new Date());
        fundTransferCancellationBill.setStaff(sessionController.getLoggedUser().getStaff());

        // Set comments
        fundTransferCancellationBill.setComments(fundTransferCancellationReason);

        // Link to original bill
        fundTransferCancellationBill.setBilledBill(fundTransferBillToCancel);
        fundTransferCancellationBill.setBackwardReferenceBill(fundTransferBillToCancel);

        // Generate bill number
        String deptId = billNumberGenerator.departmentBillNumberGeneratorYearly(
                sessionController.getDepartment(),
                BillTypeAtomic.FUND_TRANSFER_BILL_CANCELLED
        );
        fundTransferCancellationBill.setDeptId(deptId);
        fundTransferCancellationBill.setInsId(deptId);

        // Save cancellation bill
        billController.save(fundTransferCancellationBill);

        // Create reversed payments and update drawer
        List<Payment> cancellationPayments = new ArrayList<>();
        double totalValue = 0.0;

        // Get original payments
        List<Payment> originalPayments = findPaymentsForBill(fundTransferBillToCancel);

        for (Payment originalPayment : originalPayments) {
            Payment cancellationPayment = new Payment();
            cancellationPayment.setBill(fundTransferCancellationBill);
            cancellationPayment.setPaymentMethod(originalPayment.getPaymentMethod());
            cancellationPayment.setCreatedAt(new Date());
            cancellationPayment.setCreater(sessionController.getLoggedUser());

            // POSITIVE value for cancellation (reverses the negative from original)
            cancellationPayment.setPaidValue(Math.abs(originalPayment.getPaidValue()));
            totalValue += cancellationPayment.getPaidValue();

            // Copy other payment details
            cancellationPayment.setBank(originalPayment.getBank());
            cancellationPayment.setChequeRefNo(originalPayment.getChequeRefNo());
            cancellationPayment.setChequeDate(originalPayment.getChequeDate());
            cancellationPayment.setCreditCardRefNo(originalPayment.getCreditCardRefNo());
            cancellationPayment.setInstitution(originalPayment.getInstitution());

            paymentController.save(cancellationPayment);
            cancellationPayments.add(cancellationPayment);

            // Reverse drawer update - add back to sender's drawer
            drawerController.updateDrawerForIns(cancellationPayment);
        }

        // Set totals (positive for cancellation)
        fundTransferCancellationBill.setTotal(totalValue);
        fundTransferCancellationBill.setNetTotal(totalValue);
        fundTransferCancellationBill.getPayments().addAll(cancellationPayments);
        billController.save(fundTransferCancellationBill);

        // Update original bill as cancelled
        fundTransferBillToCancel.setCancelled(true);
        fundTransferBillToCancel.setCancelledBill(fundTransferCancellationBill);
        billController.save(fundTransferBillToCancel);

        Map<String, Object> cancelDenoParams = new HashMap<>();
        cancelDenoParams.put("ret", false);
        cancelDenoParams.put("refBill", fundTransferBillToCancel);
        cancelDenoParams.put("btype", BillTypeAtomic.FUND_TRANSFER_DENOMINATION_BILL);
        List<Bill> cancelDenoBills = billFacade.findByJpql(
                "select b from Bill b where b.retired=:ret and b.referenceBill=:refBill and b.billTypeAtomic=:btype",
                cancelDenoParams, TemporalType.TIMESTAMP);
        if (cancelDenoBills != null) {
            for (Bill denoBill : cancelDenoBills) {
                denoBill.setCancelled(true);
                billController.save(denoBill);
            }
        }

        currentBill = fundTransferCancellationBill;
        currentBillPayments = cancellationPayments;

        JsfUtil.addSuccessMessage("Float transfer cancelled successfully");

        return "/cashier/fund_transfer_bill_cancel_print?faces-redirect=true";
    }

    public String navigateBackToMyFloatOuts() {
        fillMyFundTransferBillsOut();
        return "/cashier/fund_transfer_bills_my_float_outs?faces-redirect=true";
    }

    public String navigateBackToMyFloatIns() {
        fillFundTransferBillsForMeToReceive();
        return "/cashier/fund_transfer_bills_for_me_to_receive?faces-redirect=true";
    }

    /**
     * Navigates to the fund transfer bill decline page.
     * Only the intended recipient (toWebUser) may decline a pending transfer.
     */
    public String navigateToFundTransferBillDecline(Bill bill) {
        if (bill == null) {
            JsfUtil.addErrorMessage("No bill selected");
            return "";
        }
        if (bill.getBillTypeAtomic() != BillTypeAtomic.FUND_TRANSFER_BILL) {
            JsfUtil.addErrorMessage("Invalid bill type");
            return "";
        }
        if (bill.isCancelled()) {
            JsfUtil.addErrorMessage("This float transfer has already been cancelled");
            return "";
        }
        if (bill.getReferenceBill() != null) {
            JsfUtil.addErrorMessage("This float transfer has already been accepted and cannot be declined");
            return "";
        }
        if (bill.getToWebUser() == null
                || !bill.getToWebUser().equals(sessionController.getLoggedUser())) {
            String beforeJson = String.format(
                    "{\"billId\": %d, \"billDeptId\": \"%s\", \"recipientUserId\": %d, \"attemptingUserId\": %d}",
                    bill.getId(),
                    bill.getDeptId() != null ? bill.getDeptId() : "",
                    bill.getToWebUser() != null ? bill.getToWebUser().getId() : 0,
                    sessionController.getLoggedUser() != null ? sessionController.getLoggedUser().getId() : 0
            );
            AuditEvent auditEvent = auditEventController.createNewAuditEvent(
                    "Unauthorized Fund Transfer Decline Attempt - Navigation",
                    beforeJson,
                    bill.getId()
            );
            auditEventController.failAuditEvent(auditEvent,
                    "Non-recipient user attempted to access fund transfer decline page");
            JsfUtil.addErrorMessage("You can only decline float transfers sent to you");
            return "";
        }
        fundTransferBillToDecline = bill;
        fundTransferDeclineReason = null;
        if (fundTransferBillToDecline.getPayments() == null || fundTransferBillToDecline.getPayments().isEmpty()) {
            fundTransferBillToDecline.setPayments(findPaymentsForBill(fundTransferBillToDecline));
        }
        return "/cashier/fund_transfer_bill_decline?faces-redirect=true";
    }

    /**
     * Executes the fund transfer bill decline by the recipient.
     * Reverses the sender's drawer deduction by setting the cancellation
     * payment's creater to the original sender (fromWebUser), ensuring
     * DrawerService credits the correct drawer.
     */
    public String declineFundTransferBill() {
        if (fundTransferBillToDecline == null) {
            JsfUtil.addErrorMessage("No bill selected for decline");
            return "";
        }
        Bill freshBill = billFacade.find(fundTransferBillToDecline.getId());
        if (freshBill.isCancelled()) {
            JsfUtil.addErrorMessage("This float transfer has already been cancelled");
            return "";
        }
        if (freshBill.getReferenceBill() != null) {
            JsfUtil.addErrorMessage("This float transfer has been accepted and cannot be declined");
            return "";
        }
        if (freshBill.getToWebUser() == null
                || !freshBill.getToWebUser().equals(sessionController.getLoggedUser())) {
            String beforeJson = String.format(
                    "{\"billId\": %d, \"billDeptId\": \"%s\", \"recipientUserId\": %d, \"attemptingUserId\": %d}",
                    freshBill.getId(),
                    freshBill.getDeptId() != null ? freshBill.getDeptId() : "",
                    freshBill.getToWebUser() != null ? freshBill.getToWebUser().getId() : 0,
                    sessionController.getLoggedUser() != null ? sessionController.getLoggedUser().getId() : 0
            );
            AuditEvent auditEvent = auditEventController.createNewAuditEvent(
                    "Unauthorized Fund Transfer Decline Attempt - Execution",
                    beforeJson,
                    freshBill.getId()
            );
            auditEventController.failAuditEvent(auditEvent,
                    "Non-recipient user attempted to execute fund transfer decline");
            JsfUtil.addErrorMessage("You are not authorized to decline this float transfer");
            return "";
        }
        if (fundTransferDeclineReason == null || fundTransferDeclineReason.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Decline reason is required");
            return "";
        }

        CancelledBill declineBill = new CancelledBill();
        declineBill.setBillType(BillType.FundTransferBill);
        declineBill.setBillTypeAtomic(BillTypeAtomic.FUND_TRANSFER_BILL_DECLINED);
        declineBill.setBillClassType(BillClassType.CancelledBill);

        declineBill.setDepartment(fundTransferBillToDecline.getDepartment());
        declineBill.setInstitution(fundTransferBillToDecline.getInstitution());

        declineBill.setFromStaff(fundTransferBillToDecline.getFromStaff());
        declineBill.setFromWebUser(fundTransferBillToDecline.getFromWebUser());
        declineBill.setToStaff(fundTransferBillToDecline.getToStaff());
        declineBill.setToWebUser(fundTransferBillToDecline.getToWebUser());

        declineBill.setCreater(sessionController.getLoggedUser());
        declineBill.setCreatedAt(new Date());
        declineBill.setBillDate(new Date());
        declineBill.setBillTime(new Date());
        declineBill.setStaff(sessionController.getLoggedUser().getStaff());

        declineBill.setComments(fundTransferDeclineReason);

        declineBill.setBilledBill(fundTransferBillToDecline);
        declineBill.setBackwardReferenceBill(fundTransferBillToDecline);

        String deptId = billNumberGenerator.departmentBillNumberGeneratorYearly(
                sessionController.getDepartment(),
                BillTypeAtomic.FUND_TRANSFER_BILL_DECLINED
        );
        declineBill.setDeptId(deptId);
        declineBill.setInsId(deptId);

        billController.save(declineBill);

        List<Payment> declinePayments = new ArrayList<>();
        double totalValue = 0.0;

        List<Payment> originalPayments = findPaymentsForBill(freshBill);

        for (Payment originalPayment : originalPayments) {
            // Re-enable original non-cash source payment for future handover/shift-end
            if (originalPayment.getReferancePayment() != null
                    && originalPayment.getPaymentMethod() != null
                    && originalPayment.getPaymentMethod() != PaymentMethod.Cash) {
                Payment sourcePayment = originalPayment.getReferancePayment();
                sourcePayment.setHandingOverStarted(false);
                sourcePayment.setHandingOverCompleted(false);
                paymentController.save(sourcePayment);
            }

            Payment declinePayment = new Payment();
            declinePayment.setBill(declineBill);
            declinePayment.setPaymentMethod(originalPayment.getPaymentMethod());
            declinePayment.setCreatedAt(new Date());
            // Use sender (fromWebUser) as creater so DrawerService updates the sender's drawer
            declinePayment.setCreater(freshBill.getFromWebUser());

            declinePayment.setPaidValue(Math.abs(originalPayment.getPaidValue()));
            totalValue += declinePayment.getPaidValue();

            declinePayment.setBank(originalPayment.getBank());
            declinePayment.setChequeRefNo(originalPayment.getChequeRefNo());
            declinePayment.setChequeDate(originalPayment.getChequeDate());
            declinePayment.setCreditCardRefNo(originalPayment.getCreditCardRefNo());
            declinePayment.setInstitution(originalPayment.getInstitution());

            paymentController.save(declinePayment);
            declinePayments.add(declinePayment);

            // Add back to sender's drawer (payment.getCreater() = sender)
            drawerController.updateDrawerForIns(declinePayment);
        }

        declineBill.setTotal(totalValue);
        declineBill.setNetTotal(totalValue);
        declineBill.getPayments().addAll(declinePayments);
        billController.save(declineBill);

        fundTransferBillToDecline.setCancelled(true);
        fundTransferBillToDecline.setCancelledBill(declineBill);
        billController.save(fundTransferBillToDecline);

        Map<String, Object> declineDenoParams = new HashMap<>();
        declineDenoParams.put("ret", false);
        declineDenoParams.put("refBill", fundTransferBillToDecline);
        declineDenoParams.put("btype", BillTypeAtomic.FUND_TRANSFER_DENOMINATION_BILL);
        List<Bill> declineDenoBills = billFacade.findByJpql(
                "select b from Bill b where b.retired=:ret and b.referenceBill=:refBill and b.billTypeAtomic=:btype",
                declineDenoParams, TemporalType.TIMESTAMP);
        if (declineDenoBills != null) {
            for (Bill denoBill : declineDenoBills) {
                denoBill.setCancelled(true);
                billController.save(denoBill);
            }
        }

        JsfUtil.addSuccessMessage("Float transfer declined successfully");
        return "/cashier/fund_transfer_bills_for_me_to_receive?faces-redirect=true";
    }

    public boolean hasAtLeastOneFundTransferBillToReceive(WebUser fromUser,
            Staff fromStaff,
            WebUser toUser,
            Staff toStaff) {
        return hasAtLeastOneToReceived(BillTypeAtomic.FUND_TRANSFER_BILL, fromUser, fromStaff, toUser, toStaff);
    }

    /**
     * Returns true if the payment belongs to a fund transfer bill type.
     * Such payments must be excluded from handover processing because their
     * drawer impact is fully handled at the time of transfer creation, receipt,
     * or cancellation.
     */
    private boolean isFundTransferPayment(Payment payment) {
        if (payment == null || payment.getBill() == null) {
            return false;
        }
        BillTypeAtomic bta = payment.getBill().getBillTypeAtomic();
        return bta == BillTypeAtomic.FUND_TRANSFER_BILL
                || bta == BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL
                || bta == BillTypeAtomic.FUND_TRANSFER_BILL_CANCELLED
                || bta == BillTypeAtomic.FUND_TRANSFER_BILL_DECLINED
                || bta == BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL_CANCELLED;
    }

    /**
     * True for the receiver-side net float payment that
     * acceptHandoverBillAndWriteToCashbook() creates: a FUND_TRANSFER_RECEIVED_BILL
     * whose reference bill is the handover accept bill. Unlike an ordinary float
     * receipt, its paid value is signed.
     */
    private boolean isNetFloatFromHandoverAccept(Payment payment) {
        if (payment == null || payment.getBill() == null) {
            return false;
        }
        Bill bill = payment.getBill();
        return bill.getBillTypeAtomic() == BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL
                && bill.getReferenceBill() != null
                && bill.getReferenceBill().getBillTypeAtomic() == BillTypeAtomic.FUND_SHIFT_HANDOVER_ACCEPT;
    }

    public boolean hasAtLeastOneHandoverBillToReceive(WebUser fromUser,
            Staff fromStaff,
            WebUser toUser,
            Staff toStaff) {
        return hasAtLeastOneToReceived(BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE, fromUser, fromStaff, toUser, toStaff);
    }

    public boolean hasAtLeastOneToReceived(BillTypeAtomic billTypeAtomic,
            WebUser fromUser,
            Staff fromStaff,
            WebUser toUser,
            Staff toStaff) {
        Map<String, Object> params = new HashMap<>();

        StringBuilder jpql = new StringBuilder(
                "select s from Bill s "
                + "where s.retired=:ret "
                + "and s.billTypeAtomic=:btype "
        );

        switch (billTypeAtomic) {
            case FUND_SHIFT_HANDOVER_CREATE:
                jpql.append("and (s.completed = false or s.completed is null) ");
                jpql.append("and (s.cancelled = false or s.cancelled is null) ");
                jpql.append("and (s.referenceBill is null or s.referenceBill.completed = false or s.referenceBill.completed is null) ");
                break;
            case FUND_TRANSFER_BILL:
                jpql.append("and s.referenceBill is null ");
                jpql.append("and (s.cancelled = false or s.cancelled is null) ");
                break;

        }

        params.put("ret", false);
        params.put("btype", billTypeAtomic);

        if (fromStaff != null) {
            jpql.append("and s.fromStaff=:fStaff ");
            params.put("fStaff", fromStaff);
        }
        if (fromUser != null) {
            jpql.append("and s.fromWebUser=:fUser ");
            params.put("fUser", fromUser);
        }
        if (toStaff != null) {
            jpql.append("and s.toStaff=:tStaff ");
            params.put("tStaff", toStaff);
        }
        if (toUser != null) {
            jpql.append("and s.toWebUser=:tUser ");
            params.put("tUser", toUser);
        }

        // Use findFirstByJpql(...) to avoid counting all matching records:
        Bill firstMatch = billFacade.findFirstByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);
        // If there's at least one matching Bill, return true
        return firstMatch != null;
    }

    public boolean hasAtLeastOneCompletedHandoverForShift(WebUser fromUser, Bill startBill) {
        if (fromUser == null || startBill == null) {
            return false;
        }
        Map<String, Object> params = new HashMap<>();
        String jpql = "select s from Bill s "
                + "where s.retired = :ret "
                + "and s.billTypeAtomic = :btype "
                + "and s.fromWebUser = :fUser "
                + "and s.referenceBill = :startBill "
                + "and s.completed = true "
                + "and (s.cancelled = false or s.cancelled is null) ";
        params.put("ret", false);
        params.put("btype", BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE);
        params.put("fUser", fromUser);
        params.put("startBill", startBill);
        Bill firstMatch = billFacade.findFirstByJpql(jpql, params, TemporalType.TIMESTAMP);
        return firstMatch != null;
    }

    public double getTotalCompletedHandoverAmountForShift(WebUser fromUser, Bill startBill) {
        if (fromUser == null || startBill == null) {
            return 0.0;
        }
        Map<String, Object> params = new HashMap<>();
        String jpql = "select sum(s.total) from Bill s "
                + "where s.retired = :ret "
                + "and s.billTypeAtomic = :btype "
                + "and s.fromWebUser = :fUser "
                + "and s.referenceBill = :startBill "
                + "and s.completed = true "
                + "and (s.cancelled = false or s.cancelled is null) ";
        params.put("ret", false);
        params.put("btype", BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE);
        params.put("fUser", fromUser);
        params.put("startBill", startBill);
        return billFacade.findDoubleByJpql(jpql, params, TemporalType.TIMESTAMP);
    }

    /**
     * A user with a non-cash settlement awaiting approval may not end their shift or
     * create a handover (#24541). Not bypassable by any configuration option.
     */
    private boolean blockedByPendingNonCashSettlement(String actionText) {
        Request pending = paymentSettlementService.findPendingRequestOf(sessionController.getLoggedUser());
        if (pending == null) {
            return false;
        }
        JsfUtil.addErrorMessage("You have a non-cash settlement awaiting approval (request "
                + pending.getRequestNo() + "). It must be approved or rejected before you can "
                + actionText + ".");
        return true;
    }

    public boolean isHandoverRequiredButNotComplete() {
        boolean requireHandoverBeforeShiftEnd = configOptionApplicationController
                .getBooleanValueByKey("Require Handover Before Shift End", false);
        if (!requireHandoverBeforeShiftEnd) {
            return false;
        }
        // 'Allow Shift End Without Handover Acceptance' overrides this check too, so the
        // 'End the Current Shift' button is not left disabled when the hospital has opted
        // out of strict handover enforcement (#22931).
        boolean allowShiftEndWithoutHandoverAcceptance = configOptionApplicationController
                .getBooleanValueByKey("Allow Shift End Without Handover Acceptance", false);
        if (allowShiftEndWithoutHandoverAcceptance) {
            return false;
        }
        if (nonClosedShiftStartFundBill == null) {
            return false;
        }
        if (bundle == null || bundle.getBundles() == null || bundle.getBundles().isEmpty()) {
            return false;
        }
        double totalCollections = bundle.getTotal();
        if (totalCollections <= 0.0) {
            return false;
        }
        double totalHandedOver = getTotalCompletedHandoverAmountForShift(
                sessionController.getLoggedUser(),
                nonClosedShiftStartFundBill);
        Double configuredTolerance = configOptionApplicationController
                .getDoubleValueByKey("Maximum Allowed Difference for Shift End Handover", 0.01);
        double tolerance = (configuredTolerance == null) ? 0.01 : Math.max(0.0, configuredTolerance);
        return (totalCollections - totalHandedOver) > tolerance;
    }

    /**
     * Non-blocking informational flag for the End Shift page: true when this user has a
     * pending float transfer (outgoing not yet accepted, or incoming not yet collected) that
     * would normally block shift end but is being bypassed because 'Allow Shift End Without
     * Handover Acceptance' is enabled. Used purely to render an awareness banner — never
     * disables the End Shift button (#22931).
     */
    public boolean isPendingFloatTransferBypassedForShiftEnd() {
        boolean allowShiftEndWithoutHandoverAcceptance = configOptionApplicationController
                .getBooleanValueByKey("Allow Shift End Without Handover Acceptance", false);
        if (!allowShiftEndWithoutHandoverAcceptance) {
            return false;
        }
        return hasAtLeastOneFundTransferBillToReceive(sessionController.getLoggedUser(), null, null, null)
                || hasAtLeastOneFundTransferBillToReceive(null, null, sessionController.getLoggedUser(), null);
    }

    public void fillHandoverBillsForMeToReceive() {
        String sql;
        fundTransferBillsToReceive = new ArrayList<>();
        handoverBillsToReceiveCount = 0;
        Map tempMap = new HashMap();
        sql = "select s "
                + "from Bill s "
                + "where s.retired=:ret "
                + "and s.billTypeAtomic=:btype "
                + "and s.toWebUser=:user "
                + "and s.completed=:com "
                + "and s.cancelled=:can "
                + "order by s.createdAt ";
        tempMap.put("btype", BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE);
        tempMap.put("ret", false);
        tempMap.put("com", false);
        tempMap.put("can", false);
        tempMap.put("user", sessionController.getLoggedUser());
        handovertBillsToReceive = billFacade.findByJpql(sql, tempMap, TemporalType.TIMESTAMP);

        try {
            handoverBillsToReceiveCount = handovertBillsToReceive.size();
        } catch (Exception e) {
            handoverBillsToReceiveCount = 0;
        }

    }

    public void fillMyHandovers() {
        String jpql;
        currentBills = new ArrayList<>();
        Map params = new HashMap();
        jpql = "select s "
                + "from Bill s "
                + "where (s.retired=false or s.retired is null) "
                + "and s.billTypeAtomic=:btype "
                + "and s.fromWebUser=:user "
                + "and s.createdAt between :fd and :td "
                + "order by s.createdAt ";
        params.put("btype", BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE);
        params.put("fd", getFromDate());
        params.put("td", getToDate());
        params.put("user", sessionController.getLoggedUser());
        currentBills = billFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
    }

    public void fillHandovers() {
        String jpql;
        currentBills = new ArrayList<>();
        Map params = new HashMap();
        jpql = "select s "
                + "from Bill s "
                + "where (s.retired=false or s.retired is null) "
                + "and s.billTypeAtomic=:btype "
                + "and s.createdAt between :fd and :td ";

        params.put("btype", BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE);
        params.put("fd", getFromDate());
        params.put("td", getToDate());
        if (user != null) {
            jpql += "and s.fromWebUser=:user ";
            params.put("user", user);

        }
        jpql += "order by s.createdAt ";
        currentBills = billFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
    }

    public List<Bill> findHandoverCompletionBills(ReportTemplateRow row) {
        String jpql;
        List<Bill> bills;
        Map params = new HashMap();
        jpql = "select s "
                + "from Bill s "
                + "where s.retired=:ret "
                + "and s.billType=:btype "
                + "and s.toStaff=:logStaff "
                + "and s.toStaff=:logStaff "
                + "and s.referenceBill is null "
                + "order by s.createdAt ";
        params.put("btype", BillType.CashHandoverAcceptBill);
        params.put("ret", false);
        params.put("logStaff", sessionController.getLoggedUser().getStaff());
        bills = billFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
        return bills;
    }

    public String settleFundTransferReceiveBill() {
        if (floatTransferStarted) {
            JsfUtil.addErrorMessage("Error");
            return "";
        } else {
            floatTransferStarted = true;
        }
        if (currentBill == null) {
            JsfUtil.addErrorMessage("Error");
            floatTransferStarted = false;
            return "";
        }
        if (currentBill.getComments() == null) {
            JsfUtil.addErrorMessage("Comments are required for receiving float transfer");
            floatTransferStarted = false;
            return "";
        }
        if (currentBill.getComments().trim().equals("")) {
            JsfUtil.addErrorMessage("Comments are required for receiving float transfer");
            floatTransferStarted = false;
            return "";
        }
        if (currentBill.getComments().trim().isEmpty()) {
            floatTransferStarted = false;
            JsfUtil.addErrorMessage("Comments are required for receiving float transfer");
            return "";
        }

        if (currentBill.getReferenceBill() == null) {
            JsfUtil.addErrorMessage("Error");
            floatTransferStarted = false;
            return "";
        }

        if (currentBill.getBillType() != BillType.FundTransferReceivedBill) {
            JsfUtil.addErrorMessage("Error - bill type");
            floatTransferStarted = false;
            return "";
        }

        if (currentBill.getReferenceBill().getBillType() != BillType.FundTransferBill) {
            floatTransferStarted = false;
            JsfUtil.addErrorMessage("Error - Reference bill type");
            return "";
        }

        if (currentBill.getReferenceBill().isCancelled()) {
            floatTransferStarted = false;
            JsfUtil.addErrorMessage("This float transfer has been cancelled and cannot be accepted");
            return "";
        }

        currentBill.setDepartment(sessionController.getDepartment());
        currentBill.setInstitution(sessionController.getInstitution());
        currentBill.setStaff(sessionController.getLoggedUser().getStaff());
        currentBill.setToStaff(sessionController.getLoggedUser().getStaff());
        currentBill.setFromStaff(currentBill.getReferenceBill().getFromStaff());
        String deptId = billNumberGenerator.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL);
        currentBill.setDeptId(deptId);
        currentBill.setInsId(deptId);
        billController.save(currentBill);
        double totalValue = 0.0;
        for (Payment p : currentBillPayments) {
            p.setBill(currentBill);
            p.setCurrentHolder(sessionController.getLoggedUser());
            p.setFloatRecipient(sessionController.getLoggedUser());
            p.setDepartment(null);
            p.setInstitution(null);
            p.setPaidValue(Math.abs(p.getPaidValue()));
            totalValue += p.getPaidValue();
            paymentController.save(p);
            drawerController.updateDrawerForIns(p, sessionController.getLoggedUser());
        }

        currentBill.setTotal(totalValue);
        currentBill.setNetTotal(totalValue);
        currentBill.setDiscount(0);
        currentBill.getPayments().addAll(currentBillPayments);
        currentBill.getReferenceBill().setReferenceBill(currentBill);
        billController.save(currentBill.getReferenceBill());

        // Save denomination transactions for the receive bill
        if (hasFundTransferDenominationEntries()) {
            calculateFundTransferDenominationTotal();
            double receivedCashTotal = 0.0;
            for (Payment p : currentBillPayments) {
                if (p.getPaymentMethod() == PaymentMethod.Cash) {
                    receivedCashTotal += Math.abs(p.getPaidValue());
                }
            }
            if (Math.abs(fundTransferDenominationTotal - receivedCashTotal) > 0.001) {
                JsfUtil.addErrorMessage(
                        "Denomination total (" + fundTransferDenominationTotal
                        + ") does not match the received cash total (" + receivedCashTotal
                        + "). Please correct the denominations.");
                return "";
            }
            Bill denoBill = new Bill();
            denoBill.setBillTypeAtomic(BillTypeAtomic.FUND_TRANSFER_RECEIVED_DENOMINATION_BILL);
            denoBill.setBillType(BillType.FundTransferReceivedBill);
            denoBill.setBillClassType(BillClassType.Bill);
            denoBill.setReferenceBill(currentBill);
            denoBill.setDepartment(currentBill.getDepartment());
            denoBill.setInstitution(currentBill.getInstitution());
            denoBill.setStaff(currentBill.getStaff());
            denoBill.setFromWebUser(currentBill.getReferenceBill().getFromWebUser());
            denoBill.setToWebUser(sessionController.getLoggedUser());
            denoBill.setBillDate(currentBill.getBillDate());
            denoBill.setBillTime(currentBill.getBillTime());
            billController.save(denoBill);
            double denoTotal = 0.0;
            for (DenominationTransaction d : fundTransferDenominationTransactions) {
                if (d.getDenominationQty() != null && d.getDenominationQty() > 0) {
                    d.setBill(denoBill);
                    denominationTransactionController.save(d);
                    if (d.getDenominationValue() != null) {
                        denoTotal += d.getDenominationValue();
                    }
                }
            }
            denoBill.setTotal(denoTotal);
            denoBill.setNetTotal(denoTotal);
            billController.save(denoBill);
        }

        // Transfer ownership of original non-cash payments to the receiving user
        List<Payment> fundTransferBillPayments = findPaymentsForBill(currentBill.getReferenceBill());
        if (fundTransferBillPayments != null) {
            for (Payment ftPayment : fundTransferBillPayments) {
                if (ftPayment.getReferancePayment() != null) {
                    Payment originalShiftPayment = ftPayment.getReferancePayment();
                    originalShiftPayment.setCurrentHolder(sessionController.getLoggedUser());
                    originalShiftPayment.setHandingOverCompleted(true);
                    originalShiftPayment.setHandingOverStarted(false);
                    paymentController.save(originalShiftPayment);
                }
            }
        }

        floatTransferStarted = false;
        return "/cashier/fund_transfer_receive_bill_print?faces-redirect=true";
    }

//    @Deprecated
//    public String acceptHandoverBill() {
//        if (bundle == null) {
//            JsfUtil.addErrorMessage("Error - Null Bundle");
//            return null;
//        }
//        if (bundle.getBundles() == null) {
//            JsfUtil.addErrorMessage("No Payments");
//            return null;
//        }
//        if (bundle.getBundles().isEmpty()) {
//            JsfUtil.addErrorMessage("No Payments to Handover");
//            return null;
//        }
//        if (selectedBill == null) {
//            JsfUtil.addErrorMessage("Please select a bill.");
//            return null;
//        }
//        if (selectedBill.getBillTypeAtomic() != BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE) {
//            JsfUtil.addErrorMessage("Wrong Bill Type.");
//            return null;
//        }
//        currentBill = new Bill();
//
//        String deptId = billNumberGenerator.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.FUND_SHIFT_HANDOVER_ACCEPT);
//
//        currentBill.setDeptId(deptId);
//        currentBill.setInsId(deptId);
//
//        currentBill.setBillType(BillType.CashHandoverAcceptBill);
//        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_HANDOVER_ACCEPT);
//        currentBill.setBillClassType(BillClassType.PreBill);
//        currentBill.setReferenceBill(selectedBill);
//
//        currentBill.setDepartment(sessionController.getDepartment());
//        currentBill.setFromDepartment(selectedBill.getDepartment());
//        currentBill.setToDepartment(sessionController.getDepartment());
//
//        currentBill.setInstitution(sessionController.getInstitution());
//        currentBill.setFromInstitution(selectedBill.getInstitution());
//        currentBill.setToInstitution(sessionController.getInstitution());
//
//        currentBill.setFromDate(cashbookDate);
//
//        currentBill.setStaff(sessionController.getLoggedUser().getStaff());
//        currentBill.setFromStaff(selectedBill.getStaff());
//        currentBill.setToStaff(sessionController.getLoggedUser().getStaff());
//
//        currentBill.setToWebUser(sessionController.getLoggedUser());
//        currentBill.setFromWebUser(selectedBill.getCreater());
//        currentBill.setToWebUser(sessionController.getLoggedUser());
//
//        currentBill.setCreatedAt(new Date());
//        currentBill.setCreater(sessionController.getLoggedUser());
//        currentBill.setBillDate(new Date());
//        currentBill.setBillTime(new Date());
//        currentBill.setTotal(bundle.getTotal());
//        currentBill.setNetTotal(bundle.getTotal());
//        billController.save(currentBill);
//
//        List<Payment> payments = new ArrayList();
//        WebUser sender = selectedBill.getCreater();
//        WebUser reciver = sessionController.getLoggedUser();
//
////        System.out.println("Sender = " + sender);
////        System.out.println("Reciver = " + reciver);
//        for (ReportTemplateRowBundle shiftBundle : bundle.getBundles()) {
//            String id = billNumberGenerator.departmentBillNumberGeneratorYearly(department, BillTypeAtomic.FUND_SHIFT_COMPONANT_HANDOVER_CREATE);
//            Bill shiftHandoverComponantAcceptBill = new Bill();
//            shiftHandoverComponantAcceptBill.setDepartment(shiftBundle.getDepartment());
//            shiftHandoverComponantAcceptBill.setInstitution(shiftBundle.getDepartment().getInstitution());
//            shiftHandoverComponantAcceptBill.setCreater(sessionController.getLoggedUser());
//            shiftHandoverComponantAcceptBill.setBillDate(shiftBundle.getDate());
//            shiftHandoverComponantAcceptBill.setStaff(shiftBundle.getUser().getStaff());
//            shiftHandoverComponantAcceptBill.setBillType(BillType.FUND_SHIFT_COMPONANT_HANDOVER_ACCEPT);
//            shiftHandoverComponantAcceptBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_COMPONANT_HANDOVER_ACCEPT);
//            shiftHandoverComponantAcceptBill.setDeptId(id);
//            shiftHandoverComponantAcceptBill.setInsId(id);
//            shiftHandoverComponantAcceptBill.setFromWebUser(sessionController.getLoggedUser());
//            shiftHandoverComponantAcceptBill.setToWebUser(user);
//            shiftHandoverComponantAcceptBill.setReferenceBill(currentBill);
//            shiftHandoverComponantAcceptBill.setCreatedAt(new Date());
//            shiftHandoverComponantAcceptBill.setReferenceNumber(shiftBundle.getBundleType());
//            billFacade.create(shiftHandoverComponantAcceptBill);
////            System.out.println("shiftBundle = " + shiftBundle);
////            System.out.println("shiftBundle.getStartBill() = " + shiftBundle.getStartBill());
//
//            for (ReportTemplateRow row : shiftBundle.getReportTemplateRows()) {
//                //System.out.println("row = " + row);
//                if (row.getPayment() == null) {
//                    //System.out.println("row.getPayment() = " + row.getPayment());
//                    continue;
//                }
//
//                Payment p = row.getPayment();
//                p.setCashbookEntryCompleted(false);
//                p.setHandoverAcceptBill(currentBill);
//                p.setHandoverAcceptComponantBill(shiftHandoverComponantAcceptBill);
//                p.setCurrentHolder(sessionController.getLoggedUser());
//                p.setHandingOverCompleted(true);
//                p.setHandingOverStarted(false);
//                p.setCashbookEntryStated(false);
//                p.setCashbookEntryCompleted(false);
//
//                paymentController.save(p);
//                payments.add(p);
//            }
//        }
//
//        System.out.println("payments = " + payments.size());
//
//        updateDraverForHandoverAccept(payments, reciver, sender);
//
//        billController.save(currentBill);
//
//        selectedBill.setCompleted(true);
//        selectedBill.setCompletedAt(new Date());
//        selectedBill.setCompletedBy(sessionController.getLoggedUser());
//        billController.save(selectedBill);
//
//        return "/cashier/handover_creation_bill_print?faces-redirect=true";
//    }
    public void updateDraverForHandoverAccept(List<Payment> payments, WebUser reciver, WebUser sender) {

        for (Payment p : payments) {
        }

        //System.out.println("Update Resiver Drawer Start");//Accepted Cashier Dravr Update
        drawerController.updateDrawer(payments, reciver);
        //System.out.println("Update Resiver Drawer End");

        //System.out.println("*******************************************");
        //System.out.println("Update Sender Drawer Start");//Sended Cashier Dravr Update
//        drawerController.updateDrawerForOuts(payments, sender);
        //System.out.println("Update Sender Drawer End");
    }

    public String navigateToHandoverReprint() {
        return "/cashier/handover_reprint?faces-redirect=true";
    }

    public String navigateToHandoverCreationPrintSummary() {
        return "/cashier/handover_creation_print_summary?faces-redirect=true";
    }

    public String navigateToHandoverCreationPrintDetails() {
        return "/cashier/handover_creation_print_details?faces-redirect=true";
    }

    public String navigateToHandoverView() {
        return "/cashier/handover_view?faces-redirect=true";
    }

    public String navigateToHandoverViewPrintSummary() {
        return "/cashier/handover_view_print_summary?faces-redirect=true";
    }

    public String navigateToHandoverViewPrintDetails() {
        return "/cashier/handover_view_print_details?faces-redirect=true";
    }

    public String acceptHandoverBillAndWriteToCashbook() {
        if (selectedBill == null) {
            JsfUtil.addErrorMessage("Please select a bill.");
            return null;
        }
        if (bundle == null) {
            JsfUtil.addErrorMessage("Error - Null Bundle");
            return null;
        }
        if (bundle.getBundles() == null) {
            JsfUtil.addErrorMessage("No Payments");
            return null;
        }
        if (bundle.getBundles().isEmpty()) {
            JsfUtil.addErrorMessage("No Payments to Handover");
            return null;
        }
        if (!claimPendingHandoverBill()) {
            return null;
        }
        currentBill = new Bill();
        currentBill.setBillType(BillType.CashHandoverAcceptBill);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_HANDOVER_ACCEPT);
        currentBill.setBillClassType(BillClassType.PreBill);
        currentBill.setReferenceBill(selectedBill);

        String deptId = billNumberGenerator.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.FUND_SHIFT_HANDOVER_ACCEPT);

        currentBill.setDeptId(deptId);
        currentBill.setInsId(deptId);
        currentBill.setDepartment(sessionController.getDepartment());
        currentBill.setFromDepartment(cashbookDepartment);
        currentBill.setToDepartment(sessionController.getDepartment());

        currentBill.setInstitution(sessionController.getInstitution());
        currentBill.setFromInstitution(sessionController.getInstitution());
        currentBill.setToInstitution(sessionController.getInstitution());

        currentBill.setFromDate(cashbookDate);

        currentBill.setStaff(sessionController.getLoggedUser().getStaff());
        currentBill.setToWebUser(user);
        currentBill.setFromWebUser(sessionController.getLoggedUser());
        currentBill.setCreatedAt(new Date());
        currentBill.setCreater(sessionController.getLoggedUser());
        currentBill.setBillDate(new Date());
        currentBill.setBillTime(new Date());
        // Use the CREATE bill's denomination-based total, not the payment sum.
        // The CREATE bill (selectedBill) stores the physical cash the sender counted
        // in denominations (e.g. 470 when 30 was sent as float). Recomputing from
        // PaymentHandoverItem payment values gives the raw collection total (500),
        // inflating the ACCEPT bill and the receiver's drawer by the float amount.
        currentBill.setTotal(selectedBill.getNetTotal());
        currentBill.setNetTotal(selectedBill.getNetTotal());
        billController.save(currentBill);

        List<Payment> payments = new ArrayList();
        WebUser sender = selectedBill.getCreater();
        WebUser reciver = sessionController.getLoggedUser();

        for (ReportTemplateRowBundle shiftBundle : bundle.getBundles()) {

            if (shiftBundle.isFloatRow() || shiftBundle.getDepartment() == null) {
                continue;
            }

            CashBook bundleCb = cashBookController.findAndSaveCashBookBySite(shiftBundle.getDepartment().getSite(), shiftBundle.getDepartment().getInstitution(), shiftBundle.getDepartment());
            String id = billNumberGenerator.departmentBillNumberGeneratorYearly(department, BillTypeAtomic.FUND_SHIFT_COMPONANT_HANDOVER_CREATE);
            Bill shiftHandoverComponantAcceptBill = new Bill();
            shiftHandoverComponantAcceptBill.setDepartment(shiftBundle.getDepartment());
            shiftHandoverComponantAcceptBill.setInstitution(shiftBundle.getDepartment().getInstitution());
            shiftHandoverComponantAcceptBill.setCreater(sessionController.getLoggedUser());
            shiftHandoverComponantAcceptBill.setBillDate(shiftBundle.getDate());
            shiftHandoverComponantAcceptBill.setStaff(shiftBundle.getUser().getStaff());
            shiftHandoverComponantAcceptBill.setBillType(BillType.FUND_SHIFT_COMPONANT_HANDOVER_ACCEPT);
            shiftHandoverComponantAcceptBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_COMPONANT_HANDOVER_ACCEPT);
            shiftHandoverComponantAcceptBill.setDeptId(id);
            shiftHandoverComponantAcceptBill.setInsId(id);
            shiftHandoverComponantAcceptBill.setFromWebUser(sessionController.getLoggedUser());
            shiftHandoverComponantAcceptBill.setToWebUser(user);
            shiftHandoverComponantAcceptBill.setReferenceBill(currentBill);
            shiftHandoverComponantAcceptBill.setCreatedAt(new Date());
            billFacade.create(shiftHandoverComponantAcceptBill);

            List<CashBookEntry> cbEntries = new ArrayList<>();
            if (shiftBundle.getDepartment() != null) {
                cbEntries = cashBookEntryController.writeCashBookEntryAtHandover(shiftBundle, shiftHandoverComponantAcceptBill, bundleCb);
            }

            for (ReportTemplateRow row : shiftBundle.getReportTemplateRows()) {
                if (row.getPayment() == null) {
                    continue;
                }

//                if (!row.getPayment().isSelectedForCashbookEntry()) {
//                    continue;
//                }
                Payment p = row.getPayment();
                // Skip fund transfer payments - they have their own drawer lifecycle
                // and must not be reprocessed during handover acceptance
                if (isFundTransferPayment(p)) {
                    continue;
                }
                p.setCashbook(bundleCb);
                p.setCashbookEntry(findCashbookEntry(p, cbEntries));
                p.setCashbookEntryCompleted(true);

                p.setCurrentHolder(sessionController.getLoggedUser());
                p.setHandingOverCompleted(true);
                p.setHandingOverStarted(false);
                p.setCashbookEntryStated(true);
                p.setCashbookEntryCompleted(true);

                paymentController.save(p);

                payments.add(p);

                PaymentHandoverItem phi = new PaymentHandoverItem(p);
                phi.setHandoverAcceptBill(currentBill);
                phi.setHandoverAcceptComponantBill(shiftHandoverComponantAcceptBill);

                paymentHandoverItemController.save(phi);

            }
        }

        // Drawer update for receiver:
        // - Cash: use the denomination total from the CREATE bill (physical amount handed over).
        //   bundle.getCashHandoverValue() was set from denoBill.getNetTotal() during navigation,
        //   so it reflects what the sender physically counted (e.g. 470, not 500 if 30 went as float).
        // - Non-cash: use each payment's original paidValue (cheque/card are handed over at face value).
        double cashHandoverDenominationTotal = bundle.getCashHandoverValue();
        if (cashHandoverDenominationTotal > 0) {
            drawerController.updateDrawerForIns(currentBill, PaymentMethod.Cash, cashHandoverDenominationTotal, reciver);
        }
        for (Payment p : payments) {
            if (p.getPaymentMethod() != null && p.getPaymentMethod() != PaymentMethod.Cash) {
                drawerController.updateDrawer(currentBill, p.getPaidValue(), p.getPaymentMethod(), reciver);
            }
        }

        // Propagate net cash float to the receiver so it appears on their shift handover.
        // Floats are marked by department=null; accepting a handover that carries a net
        // float must create a receiver-side float payment (new FUND_TRANSFER_RECEIVED_BILL),
        // because the sender's float payments stay attributed to the sender (creater=sender,
        // floatRecipient was never set for shift-handover floats). Without this, the receiver's
        // Shift Handover Create page shows no float row and a missing "Net To Handover" line.
        // The payment's paidValue preserves the signed net (positive = receiver gains cash,
        // negative = receiver transfers cash out). It is a record only: the drawer was
        // already credited with the counted denomination total above, which includes the
        // float, so moving the drawer again would double-count it (#24428).
        double cashFloatNet = bundle.getCashFloatNetTotal();
        if (Math.abs(cashFloatNet) > 0.001) {
            Bill floatReceivedBill = new Bill();
            floatReceivedBill.setBillType(BillType.FundTransferReceivedBill);
            floatReceivedBill.setBillTypeAtomic(BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL);
            floatReceivedBill.setBillClassType(BillClassType.Bill);
            floatReceivedBill.setReferenceBill(currentBill);
            floatReceivedBill.setDepartment(sessionController.getDepartment());
            floatReceivedBill.setInstitution(sessionController.getInstitution());
            floatReceivedBill.setFromDepartment(sender != null ? sender.getDepartment() : null);
            floatReceivedBill.setToDepartment(sessionController.getDepartment());
            floatReceivedBill.setFromInstitution(sender != null ? sender.getInstitution() : sessionController.getInstitution());
            floatReceivedBill.setToInstitution(sessionController.getInstitution());
            floatReceivedBill.setStaff(reciver.getStaff());
            floatReceivedBill.setToStaff(reciver.getStaff());
            floatReceivedBill.setFromStaff(sender != null ? sender.getStaff() : null);
            floatReceivedBill.setFromWebUser(sender);
            floatReceivedBill.setToWebUser(reciver);
            floatReceivedBill.setCreater(reciver);
            floatReceivedBill.setCreatedAt(new Date());
            floatReceivedBill.setBillDate(new Date());
            floatReceivedBill.setBillTime(new Date());
            floatReceivedBill.setTotal(cashFloatNet);
            floatReceivedBill.setNetTotal(cashFloatNet);
            String floatDeptId = billNumberGenerator.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL);
            floatReceivedBill.setDeptId(floatDeptId);
            floatReceivedBill.setInsId(floatDeptId);
            billController.save(floatReceivedBill);

            Payment floatPayment = new Payment();
            floatPayment.setBill(floatReceivedBill);
            floatPayment.setPaymentMethod(PaymentMethod.Cash);
            floatPayment.setPaidValue(cashFloatNet);
            floatPayment.setCreater(sender);
            floatPayment.setFloatRecipient(reciver);
            floatPayment.setCurrentHolder(reciver);
            floatPayment.setDepartment(null);
            floatPayment.setInstitution(null);
            floatPayment.setCreatedAt(new Date());
            paymentController.save(floatPayment);
        }

        billController.save(currentBill);

        bundle.setHandoverBill(currentBill);

        // Complete float transfer payments for the sender so they don't reappear in their
        // shift end page after this handover is accepted. They were marked handingOverStarted=true
        // during the CREATE phase.
        WebUser handoverSender = selectedBill.getCreater();
        if (handoverSender != null) {
            List<BillTypeAtomic> floatTransferBtas = new ArrayList<>();
            floatTransferBtas.add(BillTypeAtomic.FUND_TRANSFER_BILL);
            floatTransferBtas.add(BillTypeAtomic.FUND_TRANSFER_RECEIVED_BILL);
            Map<String, Object> floatParams = new HashMap<>();
            String floatJpql = "SELECT p FROM Payment p JOIN p.bill b "
                    + "WHERE (p.creater = :cu OR p.floatRecipient = :cu) "
                    + "AND p.retired = false "
                    + "AND p.cancelled = false "
                    + "AND p.handingOverStarted = true "
                    + "AND p.cashbookEntryStated = false "
                    + "AND b.billTypeAtomic IN :btas";
            floatParams.put("cu", handoverSender);
            floatParams.put("btas", floatTransferBtas);
            List<Payment> floatPaymentsToComplete = paymentFacade.findByJpql(floatJpql, floatParams);
            for (Payment ftp : floatPaymentsToComplete) {
                ftp.setHandingOverStarted(false);
                ftp.setHandingOverCompleted(true);
                ftp.setCashbookEntryStated(true);
                ftp.setCashbookEntryCompleted(true);
                paymentController.save(ftp);
            }
        }

        selectedBill.setCompleted(true);
        selectedBill.setCompletedAt(new Date());
        selectedBill.setCompletedBy(sessionController.getLoggedUser());
        selectedBill.setBackwardReferenceBill(currentBill);
        billController.save(selectedBill);

        return "/cashier/handover_accept_bill_print?faces-redirect=true";
    }

    public void addMissingBackwordReferancesForShiftStartBills() {
        Bill firstBill = billService.fetchFirstBill();
        Bill lastBill = billService.fetchLastBill();
        Date fd = CommonFunctions.getStartOfDay();
        Date td = CommonFunctions.getEndOfDay();
        if (firstBill != null) {
            if (firstBill.getCreatedAt() != null) {
                fd = CommonFunctions.getStartOfDay(firstBill.getCreatedAt());
            }
        }

        if (lastBill != null) {
            if (lastBill.getCreatedAt() != null) {
                td = CommonFunctions.getEndOfDay(lastBill.getCreatedAt());
            }
        }

        List<Bill> handoverStarts = billService.fetchBills(fd, td, null, null, null, null, BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE);

        if (handoverStarts == null) {
            JsfUtil.addErrorMessage("No bills");
            return;
        }

        for (Bill handoverStartBill : handoverStarts) {
            if (handoverStartBill.getBillTypeAtomic() == null) {
                continue;
            }
            if (handoverStartBill.getBillTypeAtomic() != BillTypeAtomic.FUND_SHIFT_HANDOVER_CREATE) {
                continue;
            }
            if (handoverStartBill.getBackwardReferenceBill() != null) {
                continue;
            }
            Bill handoverAcceptBill = billService.fetchBillReferredAsReferenceBill(handoverStartBill, BillTypeAtomic.FUND_SHIFT_HANDOVER_ACCEPT);
            if (handoverAcceptBill == null) {
                continue;
            }
            if (handoverAcceptBill.getBillTypeAtomic() == null) {
                continue;
            }
            if (handoverAcceptBill.getBillTypeAtomic() != BillTypeAtomic.FUND_SHIFT_HANDOVER_ACCEPT) {
                continue;
            }

            handoverStartBill.setBackwardReferenceBill(handoverAcceptBill);
            billFacade.edit(handoverStartBill);
        }

    }

    public void addMissingBillTimeData() {
        String jpql;
        Map m = new HashMap();
        List<Bill> billsWithoutBillDateAndBillTime;
        jpql = "Select b "
                + "from Bill b "
                + " where b.retired=:ret "
                + " and (b.billDate is null or b.billTime is null) "
                + " and b.createdAt is not null";
        m.put("ret", false);
        billsWithoutBillDateAndBillTime = billFacade.findByJpql(jpql, m);
        for (Bill billWIthoutBillDateAndBillTime : billsWithoutBillDateAndBillTime) {
            billWIthoutBillDateAndBillTime.getBillTime();// Fixed in the getter
            billWIthoutBillDateAndBillTime.getBillDate();// Fixed in the getter
            billFacade.edit(billWIthoutBillDateAndBillTime);
        }

        m = new HashMap();
        List<Bill> billsWithoutCreatedAt;
        jpql = "Select b "
                + "from Bill b "
                + " where b.retired=:ret "
                + " and b.billDate is not null "
                + " and b.createdAt is null";
        m.put("ret", false);
        billsWithoutCreatedAt = billFacade.findByJpql(jpql, m);

        for (Bill billWithoutCreaetedAt : billsWithoutCreatedAt) {
            billWithoutCreaetedAt.getCreatedAt(); // Fixed in the getter
            billFacade.edit(billWithoutCreaetedAt);
        }

    }

    private CashBookEntry findCashbookEntry(Payment p, List<CashBookEntry> cbEntries) {
        if (p == null) {
            return null;
        }
        if (p.getPaymentMethod() == null) {
            return null;
        }
        if (cbEntries == null) {
            return null;
        }
        for (CashBookEntry cbe : cbEntries) {
            if (cbe.getPaymentMethod() == null) {
                continue;
            }
            if (cbe.getPaymentMethod().equals(p)) {
                return cbe;
            }
        }
        return null;
    }

//    public String acceptHandoverBill() {
//        if (currentBill == null) {
//            JsfUtil.addErrorMessage("Error");
//            return "";
//        }
//        if (currentBill.getReferenceBill() == null) {
//            JsfUtil.addErrorMessage("Error");
//            return "";
//        }
//
//        if (currentBill.getBillType() != BillType.CashHandoverAcceptBill) {
//            JsfUtil.addErrorMessage("Error - bill type");
//            return "";
//        }
//
//        if (currentBill.getReferenceBill().getBillType() != BillType.CashHandoverCreateBill) {
//            JsfUtil.addErrorMessage("Error - Reference bill type");
//            return "";
//        }
//
//        currentBill.setDepartment(sessionController.getDepartment());
//        currentBill.setInstitution(sessionController.getInstitution());
//        currentBill.setStaff(sessionController.getLoggedUser().getStaff());
//        currentBill.setToStaff(sessionController.getLoggedUser().getStaff());
//        currentBill.setFromStaff(currentBill.getReferenceBill().getFromStaff());
//        currentBill.setFromDate(currentBill.getReferenceBill().getFromDate());
//        currentBill.setFromDepartment(currentBill.getReferenceBill().getFromDepartment());
//        double total = 0.0;
//        billController.save(currentBill);
//
//        Map<PaymentMethod, Double> paymentMethodTotals = new HashMap<>();
//
//        for (Payment p : currentBillPayments) {
//            PaymentMethod method = p.getPaymentMethod();
//            Double amount = p.getPaidValue();
//            p.setCashbookEntryCompleted(true);
//            p.setHandoverAcceptBill(currentBill);
//            paymentController.save(p);
//            paymentMethodTotals.put(method, paymentMethodTotals.getOrDefault(method, 0.0) + amount);
//            cashBookEntryController.writeCashBookEntryAtHandover(p);
//        }
//
//        // Create the list of PaymentMethodValue
//        List<PaymentMethodValue> pmvs = new ArrayList<>();
//        for (Map.Entry<PaymentMethod, Double> entry : paymentMethodTotals.entrySet()) {
//            PaymentMethodValue pmv = new PaymentMethodValue();
//            pmv.setPaymentMethod(entry.getKey());
//            pmv.setAmount(entry.getValue());
//            pmv.setCreatedAt(new Date());
//            paymentMethodValueFacade.create(pmv);
//            pmvs.add(pmv);
//
//            BillComponent bc = new BillComponent();
//            bc.setName("Collected  " + pmv.getPaymentMethod().getLabel());
//            bc.setComponentValue(pmv.getAmount());
//            bc.setPaymentMethodValue(pmv);
//            bc.setBill(currentBill);
//            billComponentFacade.create(bc);
//
//            currentBill.getBillComponents().add(bc);
//
//        }
//
//        handingOverPaymentMethodValues = pmvs;
//
//        currentBill.getReferenceBill().setReferenceBill(currentBill);
//        currentBill.setNetTotal(total);
//        billController.save(currentBill.getReferenceBill());
//
//        return "/cashier/handover_receive_bill_print?faces-redirect=true";
//    }
    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="DepositFundBill">

    public void loadDepositableNonCashPayments() {
        WebUser loggedUser = sessionController.getLoggedUser();
        if (loggedUser == null) {
            depositableNonCashPayments = new ArrayList<>();
            return;
        }
        String jpql = "SELECT p FROM Payment p JOIN p.bill b "
                + "WHERE p.retired = false "
                + "AND p.cancelled = false "
                + "AND p.deposited = false "
                + "AND p.handingOverStarted = false "
                + "AND p.currentHolder = :holder "
                + "AND p.paymentMethod <> :cash "
                + "AND p.paidValue > 0 "
                + "AND p.paymentSettlementBill IS NULL "
                + "ORDER BY p.createdAt DESC";
        Map<String, Object> params = new HashMap<>();
        params.put("holder", loggedUser);
        params.put("cash", com.divudi.core.data.PaymentMethod.Cash);
        depositableNonCashPayments = paymentFacade.findByJpql(jpql, params);
    }

    public void addNonCashPaymentToDepositBill(Payment original) {
        if (original == null) {
            return;
        }
        if (currentBillPayments == null) {
            currentBillPayments = new ArrayList<>();
        }
        for (Payment p : currentBillPayments) {
            if (original.equals(p.getReferancePayment())) {
                JsfUtil.addErrorMessage("This payment is already added to the deposit.");
                return;
            }
        }
        Payment depositPayment = original.clonePaymentForNewBill();
        depositPayment.setReferancePayment(original);
        currentBillPayments.add(depositPayment);
        if (depositableNonCashPayments != null) {
            depositableNonCashPayments.remove(original);
        }
        calculateFundDepositBillTotal();
    }

    public void removeNonCashPaymentFromDepositBill(Payment depositPayment) {
        if (currentBillPayments == null) {
            return;
        }
        if (!removeSameRow(currentBillPayments, depositPayment)) {
            return;
        }
        Payment original = depositPayment.getReferancePayment();
        if (original != null && depositableNonCashPayments != null) {
            depositableNonCashPayments.add(0, original);
        }
        calculateFundDepositBillTotal();
    }

    //Lawan
    public void addPaymentToFundDepositBill() {
        if (currentBill == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentBill.getBillType() != BillType.DepositFundBill) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentPayment == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentPayment.getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Select a Payment Method");
            return;
        }
        if (currentPayment.getPaymentMethod() != PaymentMethod.Cash) {
            JsfUtil.addErrorMessage("Only Cash is allowed in bank deposits. Cheque deposits are handled separately.");
            return;
        }
        getCurrentBillPayments().add(currentPayment);
        calculateFundDepositBillTotal();
        currentPayment = new Payment();
        currentPayment.setPaymentMethod(PaymentMethod.Cash);
    }

    public void addPaymentToIncomeBill() {
        if (currentBill == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentBill.getBillTypeAtomic() != BillTypeAtomic.SUPPLEMENTARY_INCOME) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentPayment == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentPayment.getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Select a Payment Method");
            return;
        }
        if (refuseChequeWithoutDate(currentPayment)) {
            return;
        }
        getCurrentBillPayments().add(currentPayment);
        calculateIncometBillTotal();
        currentPayment = null;
    }

    public void addPaymentToExpenseBill() {
        if (currentBill == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentBill.getBillTypeAtomic() != BillTypeAtomic.OPERATIONAL_EXPENSES) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentPayment == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentPayment.getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Select a Payment Method");
            return;
        }

        if (currentPayment.getPaymentMethod() == PaymentMethod.Cash) {
            double drawerBalance = getLoggedUserDrawer().getCashInHandValue();
            double paymentAmount = currentPayment.getPaidValue();
            if (configOptionApplicationController.getBooleanValueByKey("Enable Drawer Manegment", true)) {
                if (drawerBalance < paymentAmount) {
                    JsfUtil.addErrorMessage("Not enough cash in your drawer to make this payment");
                    return;
                }
            }
        }

        if (refuseChequeWithoutDate(currentPayment)) {
            return;
        }
        getCurrentBillPayments().add(currentPayment);
        calculateExpenseBillTotal();
        currentPayment = null;
    }


    public void removeShortageRecord(Payment payment) {
        if (payment == null || !removeSameRow(currentBillPayments, payment)) {
            JsfUtil.addErrorMessage("Failed to remove the record or record not found.");
        } else {
            JsfUtil.addSuccessMessage("Record removed successfully.");
        }
    }

    // Method to confirm and settle all recorded shift excesses
    public String settleShiftExcesses() {
        if (currentBill == null || currentBillPayments.isEmpty()) {
            JsfUtil.addErrorMessage("No excess records to settle.");
            return "";  // Staying on the same page due to lack of records
        }

        currentBill.setDepartment(sessionController.getDepartment());
        currentBill.setInstitution(sessionController.getInstitution());
        currentBill.setStaff(sessionController.getLoggedUser().getStaff());

        currentBill.setBillDate(new Date());
        currentBill.setBillTime(new Date());

        // Assuming a method to save the bill and associated payments
        billController.save(currentBill);
        for (Payment p : currentBillPayments) {
            p.setBill(currentBill);
            p.setCurrentHolder(sessionController.getLoggedUser());
            paymentController.save(p);
        }
        // Reflect the excess in the cashier's drawer: positive cash inflow per payment.
        drawerController.updateDrawer(currentBillPayments, sessionController.getLoggedUser());
        JsfUtil.addSuccessMessage("All shift excess records have been successfully settled.");
        return "/cashier/record_shift_excess_print?faces-redirect=true";  // Redirect to a summary page or another relevant page
    }

// Method to add a new excess record to the current bill
    public void addExcessRecord() {
        if (currentPayment == null || currentPayment.getPaidValue() <= 0) {
            JsfUtil.addErrorMessage("Please enter a valid excess amount.");
            return;
        }

        if (refuseChequeWithoutDate(currentPayment)) {
            return;
        }

        currentPayment.setCreatedAt(new Date());
        currentPayment.setPaidValue(Math.abs(currentPayment.getPaidValue()));
        currentBillPayments.add(currentPayment); // Add to current bill's payments list
        calculateExcessBillTotal();
        JsfUtil.addSuccessMessage("Excess record added successfully.");

        currentPayment = new Payment(); // Reset currentPayment for next entry

    }

// Method to remove an excess record
    public void removeExcessRecord(Payment payment) {
        if (payment == null || !removeSameRow(currentBillPayments, payment)) {
            JsfUtil.addErrorMessage("Failed to remove the excess record or record not found.");
        } else {
            JsfUtil.addSuccessMessage("Excess record removed successfully.");
        }
    }

    public String settleShiftShortages() {
        if (currentBill == null || currentBillPayments.isEmpty()) {
            JsfUtil.addErrorMessage("No shortage records to settle or no current bill set.");
            return "";  // Stay on the same page due to lack of records or bill
        }

        // Set attributes specific to this kind of bill
        currentBill.setBillType(BillType.ShiftShortage);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_SHORTAGE_BILL);
        currentBill.setBillDate(new Date());
        currentBill.setBillTime(new Date());

        // Set the department, institution, and staff from session
        currentBill.setDepartment(null);
        currentBill.setInstitution(null);
        currentBill.setStaff(null);
        currentBill.setWebUser(null);

        currentBill.setFromDepartment(sessionController.getDepartment());
        currentBill.setFromInstitution(sessionController.getInstitution());
        currentBill.setFromStaff(sessionController.getLoggedUser().getStaff());
        currentBill.setFromWebUser(sessionController.getLoggedUser());

        String deptId = billNumberGenerator.departmentBillNumberGeneratorYearly(
                sessionController.getDepartment(),
                BillTypeAtomic.FUND_SHIFT_SHORTAGE_BILL);
        currentBill.setDeptId(deptId);
        currentBill.setInsId(deptId);

        try {
            billController.save(currentBill);  // Save the bill
            // Save each payment linked to this bill
            for (Payment p : currentBillPayments) {
                p.setBill(currentBill);
                p.setDepartment(null);
                p.setInstitution(null);
                p.setCurrentHolder(sessionController.getLoggedUser());
                paymentController.save(p);
            }
        } catch (Exception e) {
            JsfUtil.addErrorMessage("Error settling shift shortages: " + e.getMessage());
            return "";  // Optionally, redirect to an error page
        }
        // Drawer update is intentionally outside the try/catch: a drawer failure
        // must not be misreported as a save failure and must not trigger any
        // compensating rollback (matching the convention used in fund-transfer,
        // cancellation, and handover flows).
        drawerController.updateDrawer(currentBillPayments, sessionController.getLoggedUser());
        JsfUtil.addSuccessMessage("All shift shortage records have been successfully recorded.");
        return "/cashier/record_shift_shortage_print?faces-redirect=true";  // Redirect to a summary page
    }

    public String recordAndSettleShiftShortage() {
        if (shortageSubmitting) {
            return "";
        }
        if (currentPayment == null || currentPayment.getPaidValue() <= 0) {
            JsfUtil.addErrorMessage("Please enter a valid shortage amount greater than zero.");
            return "";
        }
        shortageSubmitting = true;
        currentPayment.setPaymentMethod(PaymentMethod.Cash);
        currentPayment.setPaidValue(0 - Math.abs(currentPayment.getPaidValue()));
        currentPayment.setCreatedAt(new Date());
        getCurrentBillPayments().add(currentPayment);
        calculateShortageBillTotal();

        currentBill.setBillType(BillType.ShiftShortage);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_SHORTAGE_BILL);
        currentBill.setBillDate(new Date());
        currentBill.setBillTime(new Date());
        currentBill.setDepartment(sessionController.getDepartment());
        currentBill.setInstitution(sessionController.getInstitution());
        currentBill.setFromDepartment(sessionController.getDepartment());
        currentBill.setFromInstitution(sessionController.getInstitution());
        currentBill.setFromStaff(sessionController.getLoggedUser().getStaff());
        currentBill.setFromWebUser(sessionController.getLoggedUser());

        String deptId = billNumberGenerator.departmentBillNumberGeneratorYearly(
                sessionController.getDepartment(),
                BillTypeAtomic.FUND_SHIFT_SHORTAGE_BILL);
        currentBill.setDeptId(deptId);
        currentBill.setInsId(deptId);

        try {
            billController.save(currentBill);
            currentPayment.setBill(currentBill);
            currentPayment.setCurrentHolder(sessionController.getLoggedUser());
            paymentController.save(currentPayment);
        } catch (Exception e) {
            // If the bill was persisted but the payment failed, cancel the bill so it
            // does not appear as an unmatched record in shortage searches.
            if (currentBill != null && currentBill.getId() != null) {
                try {
                    currentBill.setCancelled(true);
                    billController.save(currentBill);
                } catch (Exception ignore) {
                }
            }
            JsfUtil.addErrorMessage("Failed to record shift shortage: " + e.getMessage());
            return "";
        } finally {
            shortageSubmitting = false;
        }
        // Drawer update is outside the save try/catch so a drawer failure does
        // NOT trigger bill cancellation. paidValue is already negative for a
        // shortage; this subtracts it from the cashier's cash drawer.
        drawerController.updateDrawer(currentPayment, currentPayment.getPaidValue(), sessionController.getLoggedUser());
        JsfUtil.addSuccessMessage("Shift shortage recorded successfully.");
        return "/cashier/record_shift_shortage_print?faces-redirect=true";
    }

    public String navigateToCashierShiftBillSearchWithTodayResults() {
        Date fromDate = Date.from(LocalDate.now().atStartOfDay().atZone(ZoneId.systemDefault()).toInstant());
        Date toDate = Date.from(LocalDate.now().atTime(LocalTime.MAX).atZone(ZoneId.systemDefault()).toInstant());
        searchController.setFromDate(fromDate);
        searchController.setToDate(toDate);
        resetClassVariables();
        searchController.createShiftShortageBillsTable();
        return "/cashier/cashier_shift_bill_search?faces-redirect=true";
    }

    public void prepareToViewShortageBill(Bill bill) {
        selectedBill = findOriginalShortageBill(bill);
        if (selectedBill == null) {
            shortageSettledSoFar = 0.0;
            shortageOutstanding = 0.0;
            return;
        }
        computeShortageSettlementSummary(selectedBill);
    }

    public String navigateToSettleShiftShortageBill() {
        selectedBill = findOriginalShortageBill(selectedBill);
        if (selectedBill == null) {
            JsfUtil.addErrorMessage("No shortage bill selected.");
            return "";
        }
        if (selectedBill.getBillTypeAtomic() != BillTypeAtomic.FUND_SHIFT_SHORTAGE_BILL) {
            JsfUtil.addErrorMessage("Only shortage bills can be settled.");
            return "";
        }
        if (selectedBill.isCancelled()) {
            JsfUtil.addErrorMessage("Cannot settle a cancelled bill.");
            return "";
        }
        if (selectedBill.isPaid()) {
            JsfUtil.addErrorMessage("This shortage has already been fully settled.");
            return "";
        }
        if (selectedBill.getFromWebUser() == null
                || !selectedBill.getFromWebUser().getId().equals(sessionController.getLoggedUser().getId())) {
            JsfUtil.addErrorMessage("You can only settle your own shortage bills.");
            return "";
        }
        computeShortageSettlementSummary(selectedBill);
        if (shortageOutstanding <= 0.001) {
            JsfUtil.addErrorMessage("This shortage has already been fully settled.");
            return "";
        }
        currentBill = new Bill();
        currentPayment = new Payment();
        currentPayment.setPaidValue(shortageOutstanding);
        return "/cashier/settle_shift_shortage_bill?faces-redirect=true";
    }

    public String settleShiftShortageBill() {
        if (settlementSubmitting) {
            return "";
        }
        if (currentPayment == null || currentPayment.getPaidValue() <= 0) {
            JsfUtil.addErrorMessage("Please enter a valid settlement amount greater than zero.");
            return "";
        }
        if (currentBill == null) {
            JsfUtil.addErrorMessage("No settlement context found.");
            return "";
        }
        if (selectedBill == null || selectedBill.getId() == null) {
            JsfUtil.addErrorMessage("No shortage bill selected.");
            return "";
        }
        // Reload from DB to catch cancellations or concurrent settlements in another tab/session
        Bill freshBill = findOriginalShortageBill(billFacade.find(selectedBill.getId()));
        if (freshBill == null) {
            JsfUtil.addErrorMessage("Shortage bill no longer exists.");
            return "";
        }
        if (freshBill.getBillType() != BillType.ShiftShortage
                || freshBill.getBillTypeAtomic() != BillTypeAtomic.FUND_SHIFT_SHORTAGE_BILL) {
            JsfUtil.addErrorMessage("Only shortage bills can be settled.");
            return "";
        }
        if (freshBill.isCancelled()) {
            JsfUtil.addErrorMessage("Cannot settle a cancelled bill.");
            return "";
        }
        if (freshBill.isPaid()) {
            JsfUtil.addErrorMessage("This shortage has already been fully settled.");
            return "";
        }
        if (freshBill.getFromWebUser() == null
                || !freshBill.getFromWebUser().getId().equals(sessionController.getLoggedUser().getId())) {
            JsfUtil.addErrorMessage("You can only settle your own shortage bills.");
            return "";
        }
        if (freshBill.getFromInstitution() != null
                && sessionController.getInstitution() != null
                && !freshBill.getFromInstitution().getId().equals(sessionController.getInstitution().getId())) {
            JsfUtil.addErrorMessage("You can only settle shortages from your institution.");
            return "";
        }
        if (freshBill.getFromDepartment() != null
                && sessionController.getDepartment() != null
                && !freshBill.getFromDepartment().getId().equals(sessionController.getDepartment().getId())) {
            JsfUtil.addErrorMessage("You can only settle shortages from your department.");
            return "";
        }
        selectedBill = freshBill;
        computeShortageSettlementSummary(freshBill);
        if (currentPayment.getPaidValue() > shortageOutstanding + 0.001) {
            JsfUtil.addErrorMessage("Settlement amount cannot exceed the outstanding amount of "
                    + String.format("%.2f", shortageOutstanding) + ".");
            return "";
        }
        settlementSubmitting = true;
        try {
            currentBill.setBillType(BillType.ShiftShortageSettlement);
            currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_SHORTAGE_SETTLEMENT_BILL);
            currentBill.setBillDate(new Date());
            currentBill.setBillTime(new Date());
            currentBill.setTotal(currentPayment.getPaidValue());
            currentBill.setNetTotal(currentPayment.getPaidValue());
            currentBill.setReferenceBill(selectedBill);
            currentBill.setFromDepartment(sessionController.getDepartment());
            currentBill.setFromInstitution(sessionController.getInstitution());
            currentBill.setFromStaff(sessionController.getLoggedUser().getStaff());
            currentBill.setFromWebUser(sessionController.getLoggedUser());
            currentBill.setDepartment(null);
            currentBill.setInstitution(null);
            billController.save(currentBill);

            currentPayment.setPaymentMethod(PaymentMethod.Cash);
            currentPayment.setCreatedAt(new Date());
            currentPayment.setBill(currentBill);
            currentPayment.setDepartment(null);
            currentPayment.setCurrentHolder(sessionController.getLoggedUser());
            paymentController.save(currentPayment);

            if (shortageOutstanding - currentPayment.getPaidValue() <= 0.001) {
                selectedBill.setPaid(true);
                selectedBill.setEditedAt(new Date());
                selectedBill.setEditor(sessionController.getLoggedUser());
                billController.save(selectedBill);
            }
            computeShortageSettlementSummary(selectedBill);
        } catch (Exception e) {
            if (currentBill != null && currentBill.getId() != null) {
                try {
                    currentBill.setCancelled(true);
                    billController.save(currentBill);
                } catch (Exception ignore) {
                }
            }
            JsfUtil.addErrorMessage("Failed to record settlement: " + e.getMessage());
            return "";
        } finally {
            settlementSubmitting = false;
        }
        // Drawer update is outside the save try/catch so a drawer failure does
        // NOT cancel the settlement bill. Cashier is paying back, so cash flows
        // into the drawer.
        drawerController.updateDrawerForIns(currentPayment, sessionController.getLoggedUser());
        JsfUtil.addSuccessMessage("Shortage settlement recorded successfully.");
        return "/cashier/settle_shift_shortage_print?faces-redirect=true";
    }

    private Bill findOriginalShortageBill(Bill bill) {
        if (bill == null) {
            return null;
        }
        Bill original = bill;
        if (bill.getBillTypeAtomic() == BillTypeAtomic.FUND_SHIFT_SHORTAGE_SETTLEMENT_BILL
                || bill.getBillTypeAtomic() == BillTypeAtomic.FUND_SHIFT_SHORTAGE_SETTLEMENT_BILL_CANCELLED) {
            Bill referenceBill = bill.getReferenceBill();
            if (referenceBill == null || referenceBill.getId() == null) {
                return null;
            }
            original = billFacade.find(referenceBill.getId());
        }
        if (original == null || original.getBillTypeAtomic() != BillTypeAtomic.FUND_SHIFT_SHORTAGE_BILL) {
            return null;
        }
        return original;
    }

    private void computeShortageSettlementSummary(Bill shortage) {
        String jpql = "SELECT COALESCE(SUM(b.total), 0.0) FROM Bill b "
                + "WHERE b.referenceBill = :ref "
                + "AND b.billTypeAtomic = :bta "
                + "AND b.cancelled = false";
        Map<String, Object> params = new HashMap<>();
        params.put("ref", shortage);
        params.put("bta", BillTypeAtomic.FUND_SHIFT_SHORTAGE_SETTLEMENT_BILL);
        Double settled = billFacade.findDoubleByJpql(jpql, params);
        shortageSettledSoFar = settled != null ? settled : 0.0;
        shortageOutstanding = Math.abs(shortage.getTotal()) - shortageSettledSoFar;
        if (shortageOutstanding < 0) {
            shortageOutstanding = 0;
        }
    }

    public double getShortageSettledSoFar() {
        return shortageSettledSoFar;
    }

    public double getShortageOutstanding() {
        return shortageOutstanding;
    }

    public boolean shortageInCurrentShift(Bill bill) {
        if (bill == null || bill.getCreatedAt() == null) {
            return false;
        }
        // Always fetch fresh from DB to avoid stale session-cached shift state.
        Bill activeShift = findNonClosedShiftStartFundBill(sessionController.getLoggedUser());
        if (activeShift == null || activeShift.getCreatedAt() == null) {
            return false;
        }
        if (bill.getFromWebUser() == null
                || !bill.getFromWebUser().getId().equals(sessionController.getLoggedUser().getId())) {
            return false;
        }
        return !bill.getCreatedAt().before(activeShift.getCreatedAt());
    }

    public String cancelShiftShortageBill() {
        if (com.divudi.core.util.CancellationBillCheck.refuse(selectedBill)) {
            return "";
        }
        if (shortageCancellationSubmitting) {
            return "";
        }
        shortageCancellationSubmitting = true;
        try {
            return doCancelShiftShortageBill();
        } finally {
            shortageCancellationSubmitting = false;
        }
    }

    private String doCancelShiftShortageBill() {
        if (selectedBill == null || selectedBill.getId() == null) {
            JsfUtil.addErrorMessage("No shortage bill selected.");
            return "";
        }
        Bill freshBill = billFacade.find(selectedBill.getId());
        if (freshBill == null) {
            JsfUtil.addErrorMessage("Shortage bill no longer exists.");
            return "";
        }
        if (freshBill.getBillTypeAtomic() != BillTypeAtomic.FUND_SHIFT_SHORTAGE_BILL) {
            JsfUtil.addErrorMessage("Only shortage bills can be cancelled.");
            return "";
        }
        if (freshBill.isCancelled()) {
            JsfUtil.addErrorMessage("This shortage bill has already been cancelled.");
            return "";
        }
        if (freshBill.isPaid()) {
            JsfUtil.addErrorMessage("Cannot cancel a fully settled shortage bill.");
            return "";
        }
        computeShortageSettlementSummary(freshBill);
        if (shortageSettledSoFar > 0.001) {
            JsfUtil.addErrorMessage("Cannot cancel a shortage bill that already has settlements.");
            return "";
        }
        // Block cancellation once the shortage bill's payments have been included
        // in a handover — either pending (handingOverStarted=true) or already
        // accepted/completed (handingOverCompleted=true, handingOverStarted cleared
        // to false by settleHandoverAcceptBill). Allowing cancellation after either
        // state would cause handover totals to become inconsistent.
        List<Payment> shortageBillPayments = findPaymentsForBill(freshBill);
        boolean includedInHandover = shortageBillPayments.stream()
                .anyMatch(p -> p.isHandingOverStarted() || p.isHandingOverCompleted());
        if (includedInHandover) {
            JsfUtil.addErrorMessage("Cannot cancel a shortage bill that is already included in a handover.");
            return "";
        }
        if (freshBill.getFromWebUser() == null
                || !freshBill.getFromWebUser().getId().equals(sessionController.getLoggedUser().getId())) {
            JsfUtil.addErrorMessage("You can only cancel your own shortage bills.");
            return "";
        }
        if (!shortageInCurrentShift(freshBill)) {
            JsfUtil.addErrorMessage("Shortage bills can only be cancelled within the shift they were created.");
            return "";
        }
        if (shortageCancellationComment == null || shortageCancellationComment.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please provide a reason for cancellation.");
            return "";
        }

        CancelledBill cancellationBill = new CancelledBill();
        cancellationBill.setBillType(BillType.ShiftShortage);
        cancellationBill.setBillTypeAtomic(BillTypeAtomic.FUND_SHIFT_SHORTAGE_BILL_CANCELLED);
        cancellationBill.setBillClassType(BillClassType.CancelledBill);
        cancellationBill.setBillDate(new Date());
        cancellationBill.setBillTime(new Date());
        cancellationBill.setCreatedAt(new Date());
        cancellationBill.setCreater(sessionController.getLoggedUser());
        cancellationBill.setFromDepartment(freshBill.getFromDepartment());
        cancellationBill.setFromInstitution(freshBill.getFromInstitution());
        cancellationBill.setFromStaff(freshBill.getFromStaff());
        cancellationBill.setFromWebUser(freshBill.getFromWebUser());
        cancellationBill.setDepartment(freshBill.getDepartment());
        cancellationBill.setInstitution(freshBill.getInstitution());
        cancellationBill.setComments(shortageCancellationComment);
        cancellationBill.setBilledBill(freshBill);
        cancellationBill.setBackwardReferenceBill(freshBill);

        String deptId = billNumberGenerator.departmentBillNumberGeneratorYearly(
                sessionController.getDepartment(),
                BillTypeAtomic.FUND_SHIFT_SHORTAGE_BILL_CANCELLED);
        cancellationBill.setDeptId(deptId);
        cancellationBill.setInsId(deptId);

        List<Payment> originalPayments = findPaymentsForBill(freshBill);
        List<Payment> cancellationPayments = new ArrayList<>();
        double totalValue = 0.0;

        try {
            billController.save(cancellationBill);

            for (Payment originalPayment : originalPayments) {
                Payment cancellationPayment = new Payment();
                cancellationPayment.setBill(cancellationBill);
                cancellationPayment.setPaymentMethod(originalPayment.getPaymentMethod());
                cancellationPayment.setCreatedAt(new Date());
                cancellationPayment.setCreater(sessionController.getLoggedUser());
                cancellationPayment.setCurrentHolder(sessionController.getLoggedUser());
                // Original paidValue is negative (shortage deducted from drawer);
                // reversal payment is positive to restore the drawer.
                cancellationPayment.setPaidValue(Math.abs(originalPayment.getPaidValue()));
                totalValue += cancellationPayment.getPaidValue();
                paymentController.save(cancellationPayment);
                cancellationPayments.add(cancellationPayment);
            }

            cancellationBill.setTotal(totalValue);
            cancellationBill.setNetTotal(totalValue);
            billController.save(cancellationBill);

            freshBill.setCancelled(true);
            freshBill.setCancelledBill(cancellationBill);
            billController.save(freshBill);
        } catch (Exception e) {
            if (cancellationBill.getId() != null) {
                try {
                    cancellationBill.setCancelled(true);
                    billController.save(cancellationBill);
                } catch (Exception ignore) {
                }
            }
            JsfUtil.addErrorMessage("Failed to cancel shortage bill: " + e.getMessage());
            return "";
        }

        // Restore drawer: add back the amount the shortage had deducted.
        drawerController.updateDrawerForIns(cancellationPayments, sessionController.getLoggedUser());

        currentBill = cancellationBill;
        currentBillPayments = cancellationPayments;
        selectedBill = freshBill;
        shortageCancellationComment = null;
        JsfUtil.addSuccessMessage("Shortage bill cancelled successfully.");
        return "/cashier/shift_shortage_bill_cancellation_print?faces-redirect=true";
    }

    public String getShortageCancellationComment() {
        return shortageCancellationComment;
    }

    public void setShortageCancellationComment(String shortageCancellationComment) {
        this.shortageCancellationComment = shortageCancellationComment;
    }

    private void calculateShortageBillTotal() {
        double total = 0.0;
        for (Payment p : getCurrentBillPayments()) {
            total += p.getPaidValue();
        }
        currentBill.setTotal(total);
        currentBill.setNetTotal(total);
    }

    private void calculateExcessBillTotal() {
        double total = 0.0;
        for (Payment p : getCurrentBillPayments()) {
            total += p.getPaidValue();
        }
        currentBill.setTotal(total);
        currentBill.setNetTotal(total);
    }

    private void calculateFundDepositBillTotal() {
        double total = 0.0;
        for (Payment p : getCurrentBillPayments()) {
            total += p.getPaidValue();
        }
        currentBill.setTotal(total);
        currentBill.setNetTotal(total);
    }

    private void calculateIncometBillTotal() {
        double total = 0.0;
        for (Payment p : getCurrentBillPayments()) {
            total += p.getPaidValue();
        }
        currentBill.setTotal(total);
        currentBill.setNetTotal(total);
    }

    private void calculateExpenseBillTotal() {
        double total = 0.0;
        for (Payment p : getCurrentBillPayments()) {
            double absolutePaymentValue = Math.abs(p.getPaidValue());
            double expenseValue = 0 - absolutePaymentValue;
            p.setPaidValue(expenseValue);
            total += p.getPaidValue();
        }
        currentBill.setTotal(total);
        currentBill.setNetTotal(total);
    }

    public String settleFundDepositBill() {
        if (currentBill == null) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        if (currentBill.getBillType() != BillType.DepositFundBill) {
            JsfUtil.addErrorMessage("Error");
            return "";
        }
        for (Payment cp : getCurrentBillPayments()) {
            Payment ref = cp.getReferancePayment();
            if (ref != null && ref.getId() != null) {
                Payment fresh = paymentFacade.find(ref.getId());
                if (fresh != null && fresh.getPaymentSettlementBill() != null) {
                    JsfUtil.addErrorMessage("Payment " + ref.getId() + " is in a non-cash settlement request awaiting approval and cannot be deposited.");
                    return "";
                }
            }
        }
        currentBill.setDepartment(sessionController.getDepartment());
        currentBill.setInstitution(sessionController.getInstitution());
        currentBill.setStaff(sessionController.getLoggedUser().getStaff());
        String deptId = billNumberGenerator.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.FUND_DEPOSIT_BILL);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_DEPOSIT_BILL);
        currentBill.setBillDate(new Date());
        currentBill.setBillTime(new Date());
        currentBill.setInsId(deptId);
        currentBill.setDeptId(deptId);

        Double netTotal = currentBill.getNetTotal();

        boolean drawerManagementIsEnabled = configOptionApplicationController.getBooleanValueByKey("Enable Drawer Manegment", true);

        if (drawerManagementIsEnabled) {
            double drawerBalance = getLoggedUserDrawer().getCashInHandValue();
            double totalPaymentCash = 0.0;
            for (Payment p : getCurrentBillPayments()) {
                if (p.getPaymentMethod() == PaymentMethod.Cash) {
                    totalPaymentCash += p.getPaidValue();
                }
            }
            if (drawerBalance < totalPaymentCash) {
                JsfUtil.addErrorMessage("Not enough cash in your drawer to make this payment");
                return "";
            }
        }

        if (depositCashBook == null) {
            JsfUtil.addErrorMessage("Please select a cashbook for this deposit");
            return "";
        }

        currentBill.setNetTotal(0 - Math.abs(netTotal));
        currentBill.setTotal(0 - Math.abs(netTotal));
        billController.save(currentBill);
        for (Payment p : getCurrentBillPayments()) {
            p.setBill(currentBill);
            p.setDepartment(sessionController.getDepartment());
            p.setInstitution(sessionController.getInstitution());
            p.setPaidValue(0 - Math.abs(p.getPaidValue()));
            p.setCurrentHolder(null);
            paymentController.save(p);
            drawerController.updateDrawerForOuts(p);
            cashBookEntryController.writeCashBookEntryAtBankDeposit(p, depositCashBook, currentBill);
            Payment original = p.getReferancePayment();
            if (original != null) {
                original.setDeposited(true);
                paymentFacade.edit(original);
            }
        }
        return "/cashier/deposit_funds_print?faces-redirect=true";
    }

    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="WithdrawalFundBill">
    public String navigateToCreateNewFundWithdrawalBill() {
        prepareToAddNewWithdrawalProcessingBill();
        return "/cashier/fund_withdrawal_bill?faces-redirect=true";
    }

    private void prepareToAddNewWithdrawalProcessingBill() {
        currentBillPayments = null;
        currentBill = new Bill();
        currentBill.setBillType(BillType.WithdrawalFundBill);
        currentBill.setBillTypeAtomic(BillTypeAtomic.FUND_WITHDRAWAL_BILL);
        currentBill.setBillClassType(BillClassType.Bill);
        withdrawalCashBook = findLoggedDepartmentCashBook();
    }

    // Default cash book for deposits and withdrawals; the user may still pick any other.
    private CashBook findLoggedDepartmentCashBook() {
        Department loggedDepartment = sessionController.getDepartment();
        if (loggedDepartment == null) {
            return null;
        }
        return cashBookController.findAndSaveCashBookBySite(loggedDepartment.getSite(), loggedDepartment.getInstitution(), loggedDepartment);
    }

    //Damith
    // </editor-fold>
    public void calculateHandingOverValues() {
        // Map to store total amount for each payment method
        Map<PaymentMethod, Double> paymentMethodTotals = new HashMap<>();
        Double totalValue = 0.0;
        // Loop through selected payments
        for (Payment pmt : paymentsSelected) {
            PaymentMethod method = pmt.getPaymentMethod();
            Double amount = pmt.getPaidValue();
            totalValue += pmt.getPaidValue();

            // Add the amount to the corresponding payment method total
            paymentMethodTotals.put(method, paymentMethodTotals.getOrDefault(method, 0.0) + amount);
        }

        // Create the list of PaymentMethodValue
        List<com.divudi.core.data.PaymentMethodValue> pmvs = new ArrayList<>();
        for (Map.Entry<PaymentMethod, Double> entry : paymentMethodTotals.entrySet()) {
            com.divudi.core.data.PaymentMethodValue pmv = new com.divudi.core.data.PaymentMethodValue();
            pmv.setPaymentMethod(entry.getKey());
            pmv.setAmount(entry.getValue());
            pmv.setCreatedAt(new Date());
            pmvs.add(pmv);
//            paymentMethodValueFacade.create(pmv);
        }

        handingOverPaymentMethodValues = pmvs;
        currentBill.setNetTotal(totalValue);
        handoverValuesCreated = true;
        // Now pmvs contains the total amounts for each payment method
    }

    public void updateCashTaralFromDenomination() {
        double denominationTotal = reportTemplateRowBundle.getCashValue();
        currentPayment.setPaidValue(denominationTotal);
    }

    // <editor-fold defaultstate="collapsed" desc="Getters and Setters">
    public Bill getCurrentBill() {
        return currentBill;
    }

    public void setCurrentBill(Bill currentBill) {
        this.currentBill = currentBill;
    }

    public Payment getCurrentPayment() {
        if (currentPayment == null) {
            currentPayment = new Payment();
        }
        if (currentPayment.getCurrencyDenominations() == null) {
//            currentPayment.setCurrencyDenominations(configOptionApplicationController.getDenominations());
        }
        return currentPayment;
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

    public void updateCashDenominations(AjaxBehaviorEvent event) {

        if (currentPayment == null) {
            return;
        }

        double total = 0;
        List<Denomination> denominations = currentPayment.getCurrencyDenominations();
        for (Denomination denomination : denominations) {
            int value = denomination.getCount();
            total += denomination.getValue() * value;
        }
        currentPayment.setPaidValue(total);

        // Serialize updated denominations to JSON
        JSONArray jsonArray = new JSONArray();
        for (Denomination denomination : denominations) {
            JSONObject jsonObject = new JSONObject();
            jsonObject.put("value", denomination.getValue());
            jsonObject.put("count", denomination.getCount());
            jsonArray.put(jsonObject);
        }
        currentPayment.setCurrencyDenominationsJson(jsonArray.toString());
    }

    public void setCurrentPayment(Payment currentPayment) {
        this.currentPayment = currentPayment;
    }

    public List<Payment> getCurrentBillPayments() {
        if (currentBillPayments == null) {
            currentBillPayments = new ArrayList<>();
        }
        return currentBillPayments;
    }

    public void setCurrentBillPayments(List<Payment> currentBillPayments) {
        this.currentBillPayments = currentBillPayments;
    }

    public Payment getRemovingPayment() {
        return removingPayment;
    }

    public void setRemovingPayment(Payment removingPayment) {
        this.removingPayment = removingPayment;
    }

    public List<Bill> getFundTransferBillsToReceive() {
        return fundTransferBillsToReceive;
    }

    public void setFundTransferBillsToReceive(List<Bill> fundTransferBillsToReceive) {
        this.fundTransferBillsToReceive = fundTransferBillsToReceive;
    }

    public Bill getSelectedBill() {
        return selectedBill;
    }

    public void setSelectedBill(Bill selectedBill) {
        this.selectedBill = selectedBill;
    }

    // Float Out Cancellation Getters/Setters
    public List<Bill> getMyFundTransferBillsOut() {
        return myFundTransferBillsOut;
    }

    public void setMyFundTransferBillsOut(List<Bill> myFundTransferBillsOut) {
        this.myFundTransferBillsOut = myFundTransferBillsOut;
    }

    public Bill getFundTransferBillToCancel() {
        return fundTransferBillToCancel;
    }

    public void setFundTransferBillToCancel(Bill fundTransferBillToCancel) {
        this.fundTransferBillToCancel = fundTransferBillToCancel;
    }

    public Bill getFundTransferCancellationBill() {
        return fundTransferCancellationBill;
    }

    public void setFundTransferCancellationBill(Bill fundTransferCancellationBill) {
        this.fundTransferCancellationBill = fundTransferCancellationBill;
    }

    public String getFundTransferCancellationReason() {
        return fundTransferCancellationReason;
    }

    public void setFundTransferCancellationReason(String fundTransferCancellationReason) {
        this.fundTransferCancellationReason = fundTransferCancellationReason;
    }

    public Bill getFundTransferBillToDecline() {
        return fundTransferBillToDecline;
    }

    public void setFundTransferBillToDecline(Bill fundTransferBillToDecline) {
        this.fundTransferBillToDecline = fundTransferBillToDecline;
    }

    public String getFundTransferDeclineReason() {
        return fundTransferDeclineReason;
    }

    public void setFundTransferDeclineReason(String fundTransferDeclineReason) {
        this.fundTransferDeclineReason = fundTransferDeclineReason;
    }

    public Date getMyFloatOutsFromDate() {
        if (myFloatOutsFromDate == null) {
            myFloatOutsFromDate = CommonFunctions.getStartOfDay(CommonFunctions.getStartOfMonth());
        }
        return myFloatOutsFromDate;
    }

    public void setMyFloatOutsFromDate(Date myFloatOutsFromDate) {
        this.myFloatOutsFromDate = myFloatOutsFromDate;
    }

    public Date getMyFloatOutsToDate() {
        if (myFloatOutsToDate == null) {
            myFloatOutsToDate = CommonFunctions.getEndOfDay(new Date());
        }
        return myFloatOutsToDate;
    }

    public void setMyFloatOutsToDate(Date myFloatOutsToDate) {
        this.myFloatOutsToDate = myFloatOutsToDate;
    }

    public List<Bill> getMyFundTransferBillsIn() {
        return myFundTransferBillsIn;
    }

    public void setMyFundTransferBillsIn(List<Bill> myFundTransferBillsIn) {
        this.myFundTransferBillsIn = myFundTransferBillsIn;
    }

    public Date getMyFloatInsFromDate() {
        if (myFloatInsFromDate == null) {
            myFloatInsFromDate = CommonFunctions.getStartOfDay(CommonFunctions.getStartOfMonth());
        }
        return myFloatInsFromDate;
    }

    public void setMyFloatInsFromDate(Date myFloatInsFromDate) {
        this.myFloatInsFromDate = myFloatInsFromDate;
    }

    public Date getMyFloatInsToDate() {
        if (myFloatInsToDate == null) {
            myFloatInsToDate = CommonFunctions.getEndOfDay(new Date());
        }
        return myFloatInsToDate;
    }

    public void setMyFloatInsToDate(Date myFloatInsToDate) {
        this.myFloatInsToDate = myFloatInsToDate;
    }

    // Float Transfer Request Getters/Setters
    public List<Bill> getMyFundTransferRequestsOut() {
        return myFundTransferRequestsOut;
    }

    public void setMyFundTransferRequestsOut(List<Bill> myFundTransferRequestsOut) {
        this.myFundTransferRequestsOut = myFundTransferRequestsOut;
    }

    public List<Bill> getFundTransferRequestsForMe() {
        return fundTransferRequestsForMe;
    }

    public void setFundTransferRequestsForMe(List<Bill> fundTransferRequestsForMe) {
        this.fundTransferRequestsForMe = fundTransferRequestsForMe;
    }

    public List<Bill> getFundTransferReportBills() {
        return fundTransferReportBills;
    }

    public void setFundTransferReportBills(List<Bill> fundTransferReportBills) {
        this.fundTransferReportBills = fundTransferReportBills;
    }

    public List<Bill> getFundTransferRequestReportBills() {
        return fundTransferRequestReportBills;
    }

    public void setFundTransferRequestReportBills(List<Bill> fundTransferRequestReportBills) {
        this.fundTransferRequestReportBills = fundTransferRequestReportBills;
    }

    public int getFundTransferRequestsForMeCount() {
        return fundTransferRequestsForMeCount;
    }

    public void setFundTransferRequestsForMeCount(int fundTransferRequestsForMeCount) {
        this.fundTransferRequestsForMeCount = fundTransferRequestsForMeCount;
    }

    public Bill getSelectedFundTransferRequest() {
        return selectedFundTransferRequest;
    }

    public void setSelectedFundTransferRequest(Bill selectedFundTransferRequest) {
        this.selectedFundTransferRequest = selectedFundTransferRequest;
    }

    public Date getMyFloatRequestsFromDate() {
        if (myFloatRequestsFromDate == null) {
            myFloatRequestsFromDate = CommonFunctions.getStartOfDay(CommonFunctions.getStartOfMonth());
        }
        return myFloatRequestsFromDate;
    }

    public void setMyFloatRequestsFromDate(Date myFloatRequestsFromDate) {
        this.myFloatRequestsFromDate = myFloatRequestsFromDate;
    }

    public Date getMyFloatRequestsToDate() {
        if (myFloatRequestsToDate == null) {
            myFloatRequestsToDate = CommonFunctions.getEndOfDay(new Date());
        }
        return myFloatRequestsToDate;
    }

    public void setMyFloatRequestsToDate(Date myFloatRequestsToDate) {
        this.myFloatRequestsToDate = myFloatRequestsToDate;
    }

    // </editor-fold>
    public List<Bill> getFundBillsForClosureBills() {
        return fundBillsForClosureBills;
    }

    public void setFundBillsForClosureBills(List<Bill> fundBillsForClosureBills) {
        this.fundBillsForClosureBills = fundBillsForClosureBills;
    }

    public Bill getNonClosedShiftStartFundBill() {
        return nonClosedShiftStartFundBill;
    }

    public void setNonClosedShiftStartFundBill(Bill nonClosedShiftStartFundBill) {
        this.nonClosedShiftStartFundBill = nonClosedShiftStartFundBill;
    }

    public List<Payment> getPaymentsFromShiftSratToNow() {
        if (paymentsFromShiftSratToNow == null) {
            paymentsFromShiftSratToNow = new ArrayList<>();
        }
        return paymentsFromShiftSratToNow;
    }

    public void setPaymentsFromShiftSratToNow(List<Payment> paymentsFromShiftSratToNow) {
        this.paymentsFromShiftSratToNow = paymentsFromShiftSratToNow;
    }

    public List<Bill> getAllBillsShiftStartToNow() {
        if (allBillsShiftStartToNow == null) {
            allBillsShiftStartToNow = new ArrayList<>();
        }
        return allBillsShiftStartToNow;
    }

    public void setAllBillsShiftStartToNow(List<Bill> allBillsShiftStartToNow) {
        this.allBillsShiftStartToNow = allBillsShiftStartToNow;
    }

    public double getTotalOpdBillValue() {
        return totalOpdBillValue;
    }

    public void setTotalOpdBillValue(double totalOpdBillValue) {
        this.totalOpdBillValue = totalOpdBillValue;
    }

    public double getTotalPharmecyBillValue() {
        return totalPharmecyBillValue;
    }

    public void setTotalPharmecyBillValue(double totalPharmecyBillValue) {
        this.totalPharmecyBillValue = totalPharmecyBillValue;
    }

    public double getTotalShiftStartValue() {
        return totalShiftStartValue;
    }

    public void setTotalShiftStartValue(double totalShiftStartValue) {
        this.totalShiftStartValue = totalShiftStartValue;
    }

    public double getTotalBalanceTransfer() {
        return totalBalanceTransfer;
    }

    public void setTotalBalanceTransfer(double totalBalanceTransfer) {
        this.totalBalanceTransfer = totalBalanceTransfer;
    }

    public double getTotalTransferRecive() {
        return totalTransferRecive;
    }

    public void setTotalTransferRecive(double totalTransferRecive) {
        this.totalTransferRecive = totalTransferRecive;
    }

    public double getTotalFunds() {
        return totalFunds;
    }

    public void setTotalFunds(double totalFunds) {
        this.totalFunds = totalFunds;
    }

    public double getShiftEndTotalValue() {
        return shiftEndTotalValue;
    }

    public void setShiftEndTotalValue(double shiftEndTotalValue) {
        this.shiftEndTotalValue = shiftEndTotalValue;
    }

    public double getShiftEndRefundBillValue() {
        return shiftEndRefundBillValue;
    }

    public void setShiftEndRefundBillValue(double shiftEndRefundBillValue) {
        this.shiftEndRefundBillValue = shiftEndRefundBillValue;
    }

    public double getShiftEndCanceledBillValue() {
        return shiftEndCanceledBillValue;
    }

    public void setShiftEndCanceledBillValue(double shiftEndCanceledBillValue) {
        this.shiftEndCanceledBillValue = shiftEndCanceledBillValue;
    }

    public double getTotalWithdrawals() {
        return totalWithdrawals;
    }

    public void setTotalWithdrawals(double totalWithdrawals) {
        this.totalWithdrawals = totalWithdrawals;
    }

    public double getTotalDeposits() {
        return totalDeposits;
    }

    public void setTotalDeposits(double totalDeposits) {
        this.totalDeposits = totalDeposits;
    }

    public double getTotalBillRefundValue() {
        return totalBillRefundValue;
    }

    public void setTotalBillRefundValue(double totalBillRefundValue) {
        this.totalBillRefundValue = totalBillRefundValue;
    }

    public double getTotalBillCancelledValue() {
        return totalBillCancelledValue;
    }

    public void setTotalBillCancelledValue(double totalBillCancelledValue) {
        this.totalBillCancelledValue = totalBillCancelledValue;
    }

    public double getTotalBilledBillValue() {
        return totalBilledBillValue;
    }

    public void setTotalBilledBillValue(double totalBilledBillValue) {
        this.totalBilledBillValue = totalBilledBillValue;
    }

    public double getDeductions() {
        return Deductions;
    }

    public void setDeductions(double Deductions) {
        this.Deductions = Deductions;
    }

    public double getAdditions() {
        return additions;
    }

    public void setAdditions(double additions) {
        this.additions = additions;
    }

    public double getTotalCcBillValue() {
        return totalCcBillValue;
    }

    public void setTotalCcBillValue(double totalCcBillValue) {
        this.totalCcBillValue = totalCcBillValue;
    }

    public double getTotalOpdBillCanceledValue() {
        return totalOpdBillCanceledValue;
    }

    public void setTotalOpdBillCanceledValue(double totalOpdBillCanceledValue) {
        this.totalOpdBillCanceledValue = totalOpdBillCanceledValue;
    }

    public double getTotalPharmecyBillCanceledValue() {
        return totalPharmecyBillCanceledValue;
    }

    public void setTotalPharmecyBillCanceledValue(double totalPharmecyBillCanceledValue) {
        this.totalPharmecyBillCanceledValue = totalPharmecyBillCanceledValue;
    }

    public double getTotalCcBillCanceledValue() {
        return totalCcBillCanceledValue;
    }

    public void setTotalCcBillCanceledValue(double totalCcBillCanceledValue) {
        this.totalCcBillCanceledValue = totalCcBillCanceledValue;
    }

    public int getFundTransferBillsToReceiveCount() {
        return fundTransferBillsToReceiveCount;
    }

    public void setFundTransferBillsToReceiveCount(int fundTransferBillsToReceiveCount) {
        this.fundTransferBillsToReceiveCount = fundTransferBillsToReceiveCount;
    }

    public List<Payment> getRecievedBIllPayments() {
        return recievedBIllPayments;
    }

    public void setRecievedBIllPayments(List<Payment> recievedBIllPayments) {
        this.recievedBIllPayments = recievedBIllPayments;
    }

    public double getTotalChannelBillValue() {
        return totalChannelBillValue;
    }

    public void setTotalChannelBillValue(double totalChannelBillValue) {
        this.totalChannelBillValue = totalChannelBillValue;
    }

    public double getTotalChannelBillCancelledValue() {
        return totalChannelBillCancelledValue;
    }

    public void setTotalChannelBillCancelledValue(double totalChannelBillCancelledValue) {
        this.totalChannelBillCancelledValue = totalChannelBillCancelledValue;
    }

    public double getTotalOpdBillRefundValue() {
        return totalOpdBillRefundValue;
    }

    public void setTotalOpdBillRefundValue(double totalOpdBillRefundValue) {
        this.totalOpdBillRefundValue = totalOpdBillRefundValue;
    }

    public double getTotalPharmacyBillRefundValue() {
        return totalPharmacyBillRefundValue;
    }

    public void setTotalPharmacyBillRefundValue(double totalPharmacyBillRefundValue) {
        this.totalPharmacyBillRefundValue = totalPharmacyBillRefundValue;
    }

    public double getTotalChannelBillRefundValue() {
        return totalChannelBillRefundValue;
    }

    public void setTotalChannelBillRefundValue(double totalChannelBillRefundValue) {
        this.totalChannelBillRefundValue = totalChannelBillRefundValue;
    }

    public double getTotalCcBillRefundValue() {
        return totalCcBillRefundValue;
    }

    public void setTotalCcBillRefundValue(double totalCcBillRefundValue) {
        this.totalCcBillRefundValue = totalCcBillRefundValue;
    }

    public double getTotalProfessionalPaymentBillValue() {
        return totalProfessionalPaymentBillValue;
    }

    public void setTotalProfessionalPaymentBillValue(double totalProfessionalPaymentBillValue) {
        this.totalProfessionalPaymentBillValue = totalProfessionalPaymentBillValue;
    }

    public double getTotalProfessionalPaymentBillCancelledValue() {
        return totalProfessionalPaymentBillCancelledValue;
    }

    public void setTotalProfessionalPaymentBillCancelledValue(double totalProfessionalPaymentBillCancelledValue) {
        this.totalProfessionalPaymentBillCancelledValue = totalProfessionalPaymentBillCancelledValue;
    }

    public PaymentMethodValues getPaymentMethodValues() {
        return paymentMethodValues;
    }

    public AtomicBillTypeTotals getAtomicBillTypeTotalsByBills() {
        return atomicBillTypeTotalsByBills;
    }

    public void setAtomicBillTypeTotalsByBills(AtomicBillTypeTotals atomicBillTypeTotalsByBills) {
        this.atomicBillTypeTotalsByBills = atomicBillTypeTotalsByBills;
    }

    public FinancialReport getFinancialReportByBills() {
        return financialReportByBills;
    }

    public void setFinancialReportByBills(FinancialReport financialReportByBills) {
        this.financialReportByBills = financialReportByBills;
    }

    public List<Bill> getCurrentBills() {
        return currentBills;
    }

    public void setCurrentBills(List<Bill> currentBills) {
        this.currentBills = currentBills;
    }

    public AtomicBillTypeTotals getAtomicBillTypeTotalsByPayments() {
        return atomicBillTypeTotalsByPayments;
    }

    public void setAtomicBillTypeTotalsByPayments(AtomicBillTypeTotals atomicBillTypeTotalsByPayments) {
        this.atomicBillTypeTotalsByPayments = atomicBillTypeTotalsByPayments;
    }

    public FinancialReport getFinancialReportByPayments() {
        return financialReportByPayments;
    }

    public void setFinancialReportByPayments(FinancialReport financialReportByPayments) {
        this.financialReportByPayments = financialReportByPayments;
    }

    public Date getFromDate() {
        if (fromDate == null) {
            fromDate = CommonFunctions.getStartOfDay(new Date());
        }
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public Date getToDate() {
        if (toDate == null) {
            toDate = CommonFunctions.getEndOfDay(toDate);
        }
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public ReportTemplateRowBundle getPaymentSummaryBundle() {
        if (paymentSummaryBundle == null) {
            paymentSummaryBundle = new ReportTemplateRowBundle();
        }
        return paymentSummaryBundle;
    }

    public void setPaymentSummaryBundle(ReportTemplateRowBundle paymentSummaryBundle) {
        this.paymentSummaryBundle = paymentSummaryBundle;
    }

    public List<Bill> getShiaftStartBills() {
        return shiaftStartBills;
    }

    public void setShiaftStartBills(List<Bill> shiaftStartBills) {
        this.shiaftStartBills = shiaftStartBills;

    }

    public List<Payment> getPaymentsSelected() {
        return paymentsSelected;
    }

    public void setPaymentsSelected(List<Payment> paymentsSelected) {
        this.paymentsSelected = paymentsSelected;

    }

    public ReportTemplateRowBundle getReportTemplateRowBundle() {
        return reportTemplateRowBundle;
    }

    public void setReportTemplateRowBundle(ReportTemplateRowBundle reportTemplateRowBundle) {
        this.reportTemplateRowBundle = reportTemplateRowBundle;
    }

    public ReportTemplateRowBundle getOpdServiceBundle() {
        return opdServiceBundle;
    }

    public void setOpdServiceBundle(ReportTemplateRowBundle opdServiceBundle) {
        this.opdServiceBundle = opdServiceBundle;
    }

    public ReportTemplateRowBundle getChannellingBundle() {
        return channellingBundle;
    }

    public void setChannellingBundle(ReportTemplateRowBundle channellingBundle) {
        this.channellingBundle = channellingBundle;
    }

    public ReportTemplateRowBundle getOpdDocPayment() {
        return opdDocPayment;
    }

    public void setOpdDocPayment(ReportTemplateRowBundle opdDocPayment) {
        this.opdDocPayment = opdDocPayment;
    }

    public ReportTemplateRowBundle getChannellingDocPayment() {
        return channellingDocPayment;
    }

    public void setChannellingDocPayment(ReportTemplateRowBundle channellingDocPayment) {
        this.channellingDocPayment = channellingDocPayment;
    }

    public ReportTemplateRowBundle getOpdBilled() {
        return opdBilled;
    }

    public void setOpdBilled(ReportTemplateRowBundle opdBilled) {
        this.opdBilled = opdBilled;
    }

    public ReportTemplateRowBundle getOpdReturns() {
        return opdReturns;
    }

    public void setOpdReturns(ReportTemplateRowBundle opdReturns) {
        this.opdReturns = opdReturns;
    }

    public ReportTemplateRowBundle getChannellingBilled() {
        return channellingBilled;
    }

    public void setChannellingBilled(ReportTemplateRowBundle channellingBilled) {
        this.channellingBilled = channellingBilled;
    }

    public ReportTemplateRowBundle getChannellingReturns() {
        return channellingReturns;
    }

    public void setChannellingReturns(ReportTemplateRowBundle channellingReturns) {
        this.channellingReturns = channellingReturns;
    }

    public ReportTemplateRowBundle getPharmacyBilld() {
        return pharmacyBilld;
    }

    public void setPharmacyBilld(ReportTemplateRowBundle pharmacyBilld) {
        this.pharmacyBilld = pharmacyBilld;
    }

    public ReportTemplateRowBundle getPharmacyReturned() {
        return pharmacyReturned;
    }

    public void setPharmacyReturned(ReportTemplateRowBundle pharmacyReturned) {
        this.pharmacyReturned = pharmacyReturned;
    }

    public ReportTemplateRowBundle getOpdBundle() {
        return opdBundle;
    }

    public void setOpdBundle(ReportTemplateRowBundle opdBundle) {
        this.opdBundle = opdBundle;
    }

    private void resetBundles() {
        reportTemplateRowBundle = new ReportTemplateRowBundle();
        opdServiceBundle = new ReportTemplateRowBundle();
        channellingBundle = new ReportTemplateRowBundle();
        opdDocPayment = new ReportTemplateRowBundle();
        channellingDocPayment = new ReportTemplateRowBundle();
        opdBilled = new ReportTemplateRowBundle();
        opdReturns = new ReportTemplateRowBundle();
        opdBundle = new ReportTemplateRowBundle();
        channellingBilled = new ReportTemplateRowBundle();
        channellingReturns = new ReportTemplateRowBundle();
        pharmacyBilld = new ReportTemplateRowBundle();
        pharmacyReturned = new ReportTemplateRowBundle();
    }

    public ReportTemplateType getReportTemplateType() {
        return reportTemplateType;
    }

    public void setReportTemplateType(ReportTemplateType reportTemplateType) {
        this.reportTemplateType = reportTemplateType;
    }

    public ReportTemplateRowBundle getChannellingOnsite() {
        return channellingOnsite;
    }

    public void setChannellingOnsite(ReportTemplateRowBundle channellingOnsite) {
        this.channellingOnsite = channellingOnsite;
    }

    public ReportTemplateRowBundle getChannellingAgent() {
        return channellingAgent;
    }

    public void setChannellingAgent(ReportTemplateRowBundle channellingAgent) {
        this.channellingAgent = channellingAgent;
    }

    public ReportTemplateRowBundle getChannellingOnline() {
        return channellingOnline;
    }

    public void setChannellingOnline(ReportTemplateRowBundle channellingOnline) {
        this.channellingOnline = channellingOnline;
    }

    public ReportTemplateRowBundle getOpdByDepartment() {
        return opdByDepartment;
    }

    public void setOpdByDepartment(ReportTemplateRowBundle opdByDepartment) {
        this.opdByDepartment = opdByDepartment;
    }

    public List<ReportTemplateRowBundle> getShiftEndBundles() {
        return shiftEndBundles;
    }

    public void setShiftEndBundles(List<ReportTemplateRowBundle> shiftEndBundles) {
        this.shiftEndBundles = shiftEndBundles;
    }

    public List<BillComponent> getCurrentBillComponents() {
        return currentBillComponents;
    }

    public void setCurrentBillComponents(List<BillComponent> currentBillComponents) {
        this.currentBillComponents = currentBillComponents;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
    }

    public Date getCashbookDate() {
        return cashbookDate;
    }

    public void setCashbookDate(Date cashbookDate) {
        this.cashbookDate = cashbookDate;
    }

    public Department getCashbookDepartment() {
        return cashbookDepartment;
    }

    public void setCashbookDepartment(Department cashbookDepartment) {
        this.cashbookDepartment = cashbookDepartment;
    }

    public List<Date> getCashbookDates() {
        return cashbookDates;
    }

    public void setCashbookDates(List<Date> cashbookDates) {
        this.cashbookDates = cashbookDates;
    }

    public List<Department> getCashbookDepartments() {
        return cashbookDepartments;
    }

    public void setCashbookDepartments(List<Department> cashbookDepartments) {
        this.cashbookDepartments = cashbookDepartments;
    }

    public List<com.divudi.core.data.PaymentMethodValue> getHandingOverPaymentMethodValues() {
        return handingOverPaymentMethodValues;
    }

    public void setHandingOverPaymentMethodValues(List<com.divudi.core.data.PaymentMethodValue> handingOverPaymentMethodValues) {
        this.handingOverPaymentMethodValues = handingOverPaymentMethodValues;
    }

    public List<Bill> getHandovertBillsToReceive() {
        return handovertBillsToReceive;
    }

    public void setHandovertBillsToReceive(List<Bill> handovertBillsToReceive) {
        this.handovertBillsToReceive = handovertBillsToReceive;
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public PaymentFacade getPaymentFacade() {
        return paymentFacade;
    }

    public void setPaymentFacade(PaymentFacade paymentFacade) {
        this.paymentFacade = paymentFacade;
    }

    public BillComponentFacade getBillComponentFacade() {
        return billComponentFacade;
    }

    public void setBillComponentFacade(BillComponentFacade billComponentFacade) {
        this.billComponentFacade = billComponentFacade;
    }

    public PaymentMethodValueFacade getPaymentMethodValueFacade() {
        return paymentMethodValueFacade;
    }

    public void setPaymentMethodValueFacade(PaymentMethodValueFacade paymentMethodValueFacade) {
        this.paymentMethodValueFacade = paymentMethodValueFacade;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public CashBookEntryController getCashBookEntryController() {
        return cashBookEntryController;
    }

    public void setCashBookEntryController(CashBookEntryController cashBookEntryController) {
        this.cashBookEntryController = cashBookEntryController;
    }

    public ReportTemplateController getReportTemplateController() {
        return reportTemplateController;
    }

    public void setReportTemplateController(ReportTemplateController reportTemplateController) {
        this.reportTemplateController = reportTemplateController;
    }

    public BillController getBillController() {
        return billController;
    }

    public void setBillController(BillController billController) {
        this.billController = billController;
    }

    public PaymentController getPaymentController() {
        return paymentController;
    }

    public void setPaymentController(PaymentController paymentController) {
        this.paymentController = paymentController;
    }

    public SearchController getSearchController() {
        return searchController;
    }

    public void setSearchController(SearchController searchController) {
        this.searchController = searchController;
    }

    public BillSearch getBillSearch() {
        return billSearch;
    }

    public void setBillSearch(BillSearch billSearch) {
        this.billSearch = billSearch;
    }

    public ConfigOptionApplicationController getConfigOptionApplicationController() {
        return configOptionApplicationController;
    }

    public void setConfigOptionApplicationController(ConfigOptionApplicationController configOptionApplicationController) {
        this.configOptionApplicationController = configOptionApplicationController;
    }

    public boolean isHandoverValuesCreated() {
        return handoverValuesCreated;
    }

    public void setHandoverValuesCreated(boolean handoverValuesCreated) {
        this.handoverValuesCreated = handoverValuesCreated;
    }

    public WebUser getUser() {
        return user;
    }

    public void setUser(WebUser user) {
        this.user = user;
    }

    public WebUser getToUser() {
        return toUser;
    }

    public void setToUser(WebUser toUser) {
        this.toUser = toUser;
    }

    public Staff getFromStaff() {
        return fromStaff;
    }

    public void setFromStaff(Staff fromStaff) {
        this.fromStaff = fromStaff;
    }

    public Staff getToStaff() {
        return toStaff;
    }

    public void setToStaff(Staff toStaff) {
        this.toStaff = toStaff;
    }

    public Department getForDepartment() {
        return forDepartment;
    }

    public void setForDepartment(Department forDepartment) {
        this.forDepartment = forDepartment;
    }

    public Department getToDepartment() {
        return toDepartment;
    }

    public void setToDepartment(Department toDepartment) {
        this.toDepartment = toDepartment;
    }

    public Date getForDate() {
        return forDate;
    }

    public void setForDate(Date forDate) {
        this.forDate = forDate;
    }

    public int getHandoverBillsToReceiveCount() {
        return handoverBillsToReceiveCount;
    }

    public void setHandoverBillsToReceiveCount(int handoverBillsToReceiveCount) {
        this.handoverBillsToReceiveCount = handoverBillsToReceiveCount;
    }

    public List<Payment> getCardPaymentsFromShiftSratToNow() {
        return cardPaymentsFromShiftSratToNow;
    }

    public void setCardPaymentsFromShiftSratToNow(List<Payment> cardPaymentsFromShiftSratToNow) {
        this.cardPaymentsFromShiftSratToNow = cardPaymentsFromShiftSratToNow;
    }

    public List<Payment> getChequeFromShiftSratToNow() {
        return chequeFromShiftSratToNow;
    }

    public void setChequeFromShiftSratToNow(List<Payment> chequeFromShiftSratToNow) {
        this.chequeFromShiftSratToNow = chequeFromShiftSratToNow;
    }

    public ReportTemplateRowBundle getChequeTransactionPaymentBundle() {
        return chequeTransactionPaymentBundle;
    }

    public void setChequeTransactionPaymentBundle(ReportTemplateRowBundle chequeTransactionPaymentBundle) {
        this.chequeTransactionPaymentBundle = chequeTransactionPaymentBundle;
    }

    public ReportTemplateRowBundle getCardTransactionPaymentBundle() {
        return cardTransactionPaymentBundle;
    }

    public void setCardTransactionPaymentBundle(ReportTemplateRowBundle cardTransactionPaymentBundle) {
        this.cardTransactionPaymentBundle = cardTransactionPaymentBundle;
    }

    public ReportTemplateRowBundle getRefundBundle() {
        return refundBundle;
    }

    public void setRefundBundle(ReportTemplateRowBundle refundBundle) {
        this.refundBundle = refundBundle;
    }

    public ReportTemplateRowBundle getCancelledBundle() {
        return cancelledBundle;
    }

    public void setCancelledBundle(ReportTemplateRowBundle cancelledBundle) {
        this.cancelledBundle = cancelledBundle;
    }

    public int getTabIndex() {
        return tabIndex;
    }

    public void setTabIndex(int tabIndex) {
        this.tabIndex = tabIndex;
    }

    public ReportTemplateRowBundle getBundle() {
        return bundle;
    }

    public void setBundle(ReportTemplateRowBundle bundle) {
        this.bundle = bundle;
    }

    public ReportTemplateRowBundle getSelectedBundle() {
        return selectedBundle;
    }

    public void setSelectedBundle(ReportTemplateRowBundle selectedBundle) {
        this.selectedBundle = selectedBundle;
    }

    public PaymentMethod getSelectedPaymentMethod() {
        return selectedPaymentMethod;
    }

    public void setSelectedPaymentMethod(PaymentMethod selectedPaymentMethod) {
        this.selectedPaymentMethod = selectedPaymentMethod;
    }

    public double getHandoverAcceptSelectTotalValue() {
        return handoverAcceptSelectTotalValue;
    }

    public double getHandoverAcceptSelectSelectedTotal() {
        return handoverAcceptSelectSelectedTotal;
    }

    public DetailedFinancialBill getCurrentDetailedFinancialBill() {
        return currentDetailedFinancialBill;
    }

    public void setCurrentDetailedFinancialBill(DetailedFinancialBill currentDetailedFinancialBill) {
        this.currentDetailedFinancialBill = currentDetailedFinancialBill;
    }

    private List<Payment> fetchPaymentsForSummaryHandoverCreation(Bill b) {
        if (b == null) {
            return Collections.emptyList();
        }

        List<Payment> payments = new ArrayList<>();
        String jpql = "SELECT p FROM PaymentHandoverItem p WHERE p.retired = :ret AND p.handoverShiftComponantBill = :b";

        Map<String, Object> m = new HashMap<>();
        m.put("ret", false);
        m.put("b", b);

        List<PaymentHandoverItem> phis = paymentHandoverItemFacade != null
                ? paymentHandoverItemFacade.findByJpql(jpql, m, TemporalType.TIMESTAMP) : Collections.emptyList();

        if (phis != null) {
            for (PaymentHandoverItem phi : phis) {
                if (phi != null && phi.getPayment() != null) {
                    payments.add(phi.getPayment());
                }
            }
        }

        return payments;
    }

    public Drawer getLoggedUserDrawer() {
        if (loggedUserDrawer == null) {
            if (sessionController.getLoggedUserDrawer() != null) {
                loggedUserDrawer = drawerFacade.find(sessionController.getLoggedUserDrawer().getId());
            } else {
                loggedUserDrawer = null;
            }
        }
        return loggedUserDrawer;
    }

    public void setLoggedUserDrawer(Drawer loggedUserDrawer) {
        this.loggedUserDrawer = loggedUserDrawer;
    }

    // <editor-fold defaultstate="collapsed" desc="Damitha's Edit">
    // </editor-fold>
    public List<DenominationTransaction> getDenominationTransactions() {
        return denominationTransactions;
    }

    public void setDenominationTransactions(List<DenominationTransaction> denominationTransactions) {
        this.denominationTransactions = denominationTransactions;
    }

    public List<DenominationTransaction> getFundTransferDenominationTransactions() {
        return fundTransferDenominationTransactions;
    }

    public void setFundTransferDenominationTransactions(List<DenominationTransaction> fundTransferDenominationTransactions) {
        this.fundTransferDenominationTransactions = fundTransferDenominationTransactions;
    }

    public double getFundTransferDenominationTotal() {
        return fundTransferDenominationTotal;
    }

    public void setFundTransferDenominationTotal(double fundTransferDenominationTotal) {
        this.fundTransferDenominationTotal = fundTransferDenominationTotal;
    }

    public DenominationTransaction getDt() {
        return dt;
    }

    public void setDt(DenominationTransaction dt) {
        this.dt = dt;
    }

    public double getTotalCashFund() {
        return totalCashFund;
    }

    public void setTotalCashFund(double totalCashFund) {
        this.totalCashFund = totalCashFund;
    }

    public List<BillItem> getBillItems() {
        return billItems;
    }

    public void setBillItems(List<BillItem> billItems) {
        this.billItems = billItems;
    }

    public BillItem getRemovingBillItem() {
        return removingBillItem;
    }

    public void setRemovingBillItem(BillItem removingBillItem) {
        this.removingBillItem = removingBillItem;
    }

    public Boolean getPatientDepositsAreConsideredInHandingover() {
        if (patientDepositsAreConsideredInHandingover == null) {
            patientDepositsAreConsideredInHandingover = configOptionApplicationController.getBooleanValueByKey("Patient Deposits are considered in handingover", false);
        }
        return patientDepositsAreConsideredInHandingover;
    }

    // <editor-fold defaultstate="collapsed" desc="Page Metadata Registration">
    @PostConstruct
    public void init() {
        registerPageMetadata();
    }

    /**
     * Register page metadata for the admin configuration interface. This
     * registers all configuration options used by the Shift Handover page and
     * Fund Transfer Bill page.
     */
    private void registerPageMetadata() {
        if (pageMetadataRegistry == null) {
            return;
        }

        // Register Shift Handover page metadata
        PageMetadata metadata = new PageMetadata();
        metadata.setPagePath("cashier/handover_start_all");
        metadata.setPageName("Shift Handover");
        metadata.setDescription("Shift handover page for cashiers to hand over collected payments at the end of their shift");
        metadata.setControllerClass("FinancialTransactionController");

        // Configuration Options - Patient Deposits
        metadata.addConfigOption(new ConfigOptionInfo(
                "Patient Deposits are considered in handingover",
                "When enabled, patient deposit transactions are included in the shift handover process. When disabled, patient deposits are handled separately.",
                OptionScope.APPLICATION
        ));

        // Configuration Options - Cash Selection
        metadata.addConfigOption(new ConfigOptionInfo(
                "Select All Cash During Handover",
                "When enabled, all cash payments are automatically selected for handover. Default: true",
                OptionScope.APPLICATION
        ));

        // Configuration Options - Denomination Management
        metadata.addConfigOption(new ConfigOptionInfo(
                "Allow to Denomination for shift Starting Process",
                "When enabled, cashiers can enter denomination details when starting their shift. Default: false",
                OptionScope.APPLICATION
        ));

        // Configuration Options - Payment Selection
        metadata.addConfigOption(new ConfigOptionInfo(
                "Select All Payments for Handovers",
                "When enabled, all payments are automatically selected for handover. Used when handover values have already been created.",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Select all payments by default for Handing over of the shift.",
                "When enabled, all payments are selected by default during shift handover. Default: false",
                OptionScope.APPLICATION
        ));

        // Configuration Options - Shift Closing Validations
        metadata.addConfigOption(new ConfigOptionInfo(
                "Must Receive All Fund Transfers Before Closing Shift",
                "When enabled, users must receive all pending fund transfers before they can close their shift. Default: false",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Must Wait Until Other User Accepts All Fund Transfers Before Closing Shift",
                "When enabled, users must wait for recipients to accept all fund transfers before closing their shift. Default: false",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Must Receive All Handovers Before Closing Shift",
                "When enabled, users must receive all pending handovers before they can close their shift. Default: false",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Must Wait Until Other User Accepts All Handovers Before Closing Shift",
                "When enabled, users must wait for recipients to accept all handovers before closing their shift. Default: false",
                OptionScope.APPLICATION
        ));

        // Configuration Options - Cash Handling
        metadata.addConfigOption(new ConfigOptionInfo(
                "Allow Handover with Unmatched Balance",
                "When enabled (default: true), handover proceeds regardless of balance differences or partial payment selection. When disabled, all collections must be selected and total handed over must match total collected within 0.01.",
                OptionScope.APPLICATION
        ));

        // Configuration Options - Drawer Management
        metadata.addConfigOption(new ConfigOptionInfo(
                "Enable Drawer Manegment",
                "When enabled, drawer management features are active for cash handling and shift management. Default: true",
                OptionScope.APPLICATION
        ));

        // Privileges
        metadata.addPrivilege(new PrivilegeInfo(
                "Admin",
                "Administrative access required to view the Config button and manage page configurations",
                "Header facet: Config button visibility"
        ));

        pageMetadataRegistry.registerPage(metadata);

        // Register Fund Transfer Bill page metadata
        PageMetadata fundTransferMetadata = new PageMetadata();
        fundTransferMetadata.setPagePath("cashier/fund_transfer_bill");
        fundTransferMetadata.setPageName("Fund Transfer Bill");
        fundTransferMetadata.setDescription("Float transfer page for cashiers to transfer funds between users");
        fundTransferMetadata.setControllerClass("FinancialTransactionController");

        // Bill Number Generation Configuration
        fundTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Bill Number Suffix for FUND_TRANSFER_BILL",
                "Custom suffix to append to fund transfer bill numbers (used by BillNumberGenerator.departmentBillNumberGeneratorYearly)",
                OptionScope.APPLICATION
        ));

        // Float Transfer Restrictions
        fundTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Restrict Float Transfer Until Shift Start",
                "When enabled, users cannot create fund transfers until they have started their shift. Requires an active shift start fund bill.",
                OptionScope.APPLICATION
        ));

        // Cash and Payment Management
        fundTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Enable Drawer Manegment",
                "When enabled, drawer management features are active for cash handling during fund transfers. Controls cash availability validation.",
                OptionScope.APPLICATION
        ));

        // Handover and Closure Validations for Fund Transfers
        fundTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Must Receive All Fund Transfers Before Closing Shift",
                "When enabled, users must receive all pending fund transfers before they can close their shift.",
                OptionScope.APPLICATION
        ));

        fundTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Must Wait Until Other User Accepts All Fund Transfers Before Closing Shift",
                "When enabled, users must wait for recipients to accept all fund transfers before closing their shift.",
                OptionScope.APPLICATION
        ));

        // Navigation Options that affect fund transfer workflow
        fundTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Legacy Handover is enabled",
                "When enabled, shows legacy handover options in cashier navigation menu. Affects fund transfer workflow options.",
                OptionScope.APPLICATION
        ));

        fundTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Current Shift Handover is enabled",
                "When enabled, shows current shift handover option in cashier navigation menu.",
                OptionScope.APPLICATION
        ));

        fundTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Period Handover is enabled",
                "When enabled, shows period-based handover option in cashier navigation menu.",
                OptionScope.APPLICATION
        ));

        fundTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Completed Shift Handover is enabled",
                "When enabled, shows completed shift handover options in cashier navigation menu.",
                OptionScope.APPLICATION
        ));

        fundTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Recording Shift End Cash is Required Before Viewing Shift Reports",
                "When enabled, requires recording shift end cash before viewing shift reports.",
                OptionScope.APPLICATION
        ));

        fundTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Shift Excess Bills are enabled",
                "When enabled, allows recording and tracking of shift excess bills in cashier operations.",
                OptionScope.APPLICATION
        ));

        // Privileges for Fund Transfer Bill
        fundTransferMetadata.addPrivilege(new PrivilegeInfo(
                "Admin",
                "Administrative access required to view the Config button and manage fund transfer bill configurations",
                "Header facet: Config button visibility"
        ));

        pageMetadataRegistry.registerPage(fundTransferMetadata);

        // Register Fund Transfer Bills for Me to Receive page metadata
        PageMetadata receiveTransferMetadata = new PageMetadata();
        receiveTransferMetadata.setPagePath("cashier/fund_transfer_bills_for_me_to_receive");
        receiveTransferMetadata.setPageName("Fund Transfer Bills to Receive");
        receiveTransferMetadata.setDescription("Page displaying fund transfer bills that the current user needs to receive and accept");
        receiveTransferMetadata.setControllerClass("FinancialTransactionController");

        // Core functionality configurations
        receiveTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Must Receive All Fund Transfers Before Closing Shift",
                "When enabled, users must receive all pending fund transfers before they can close their shift. This page shows the transfers that need to be received.",
                OptionScope.APPLICATION
        ));

        receiveTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Must Wait Until Other User Accepts All Fund Transfers Before Closing Shift",
                "When enabled, users must wait for recipients to accept all fund transfers before closing their shift. Affects the validation when other users view this page.",
                OptionScope.APPLICATION
        ));

        // Shift management configurations that affect this page
        receiveTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Restrict Float Transfer Until Shift Start",
                "When enabled, users must have an active shift to receive fund transfers. This page checks for nonClosedShiftStartFundBill and shows a warning if none exists.",
                OptionScope.APPLICATION
        ));

        // Navigation configurations that affect access to this page
        receiveTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Legacy Handover is enabled",
                "When enabled, affects the cashier navigation menu options and fund transfer workflow integration.",
                OptionScope.APPLICATION
        ));

        receiveTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Current Shift Handover is enabled",
                "When enabled, shows current shift handover option in cashier navigation menu, affecting fund transfer receiving workflow.",
                OptionScope.APPLICATION
        ));

        receiveTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Period Handover is enabled",
                "When enabled, shows period-based handover option in cashier navigation menu, affecting fund transfer workflow.",
                OptionScope.APPLICATION
        ));

        receiveTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Completed Shift Handover is enabled",
                "When enabled, shows completed shift handover options in cashier navigation menu.",
                OptionScope.APPLICATION
        ));

        receiveTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Shift Excess Bills are enabled",
                "When enabled, allows recording and tracking of shift excess bills, affecting overall cashier workflow including fund transfer receiving.",
                OptionScope.APPLICATION
        ));

        receiveTransferMetadata.addConfigOption(new ConfigOptionInfo(
                "Recording Shift End Cash is Required Before Viewing Shift Reports",
                "When enabled, requires recording shift end cash before viewing shift reports, affecting the overall shift management workflow.",
                OptionScope.APPLICATION
        ));

        // Privileges for Fund Transfer Bills to Receive page
        receiveTransferMetadata.addPrivilege(new PrivilegeInfo(
                "Admin",
                "Administrative access required to view the Config button and manage fund transfer receiving configurations",
                "Header facet: Config button visibility"
        ));

        pageMetadataRegistry.registerPage(receiveTransferMetadata);

        // Register Cashier Index/Dashboard page metadata
        PageMetadata cashierIndexMetadata = new PageMetadata();
        cashierIndexMetadata.setPagePath("cashier/index");
        cashierIndexMetadata.setPageName("Cashier Dashboard");
        cashierIndexMetadata.setDescription("Main cashier dashboard with navigation tabs for shift management, float management, income/expense, handover management, cash book, and reports");
        cashierIndexMetadata.setControllerClass("FinancialTransactionController");

        // Shift Management Tab Configurations
        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Legacy Handover is enabled",
                "When enabled, shows legacy handover options in the Shift Management tab including 'Handover (OLD)' and 'Handover Shift (OLD)' buttons.",
                OptionScope.APPLICATION
        ));

        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Recording Shift End Cash is Required Before Viewing Shift Reports",
                "When enabled, shows 'Record Shift End Cash in Hand' button in the Shift Management tab for cash recording before report access.",
                OptionScope.APPLICATION
        ));

        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Current Shift Handover is enabled",
                "When enabled, shows 'Handover Current Shift' button in the Shift Management tab for current shift handover functionality.",
                OptionScope.APPLICATION
        ));

        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Period Handover is enabled",
                "When enabled, shows 'Handover By Period' button in the Shift Management tab for period-based handover functionality.",
                OptionScope.APPLICATION
        ));

        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Completed Shift Handover is enabled",
                "When enabled, shows 'My Shifts' button in the Shift Management tab to view completed shift handovers.",
                OptionScope.APPLICATION
        ));

        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Shift Excess Bills are enabled",
                "When enabled, shows 'Record Shift Excess' button in the Shift Management tab for tracking cash overages.",
                OptionScope.APPLICATION
        ));

        // Reports Tab Configurations
        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Lab Daily Summary Report - Legacy Method",
                "When enabled, shows the daily lab summary by department report button in the Reports tab using legacy reporting method.",
                OptionScope.APPLICATION
        ));

        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Daily Lab Summmary By Department Report Menu Name",
                "Customizes the display text for the daily lab summary report button in the Reports tab. Default: 'Daily Lab Summmary By Department'",
                OptionScope.APPLICATION
        ));

        // Core Workflow Configurations (used across multiple tabs)
        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Allow to Denomination for shift Starting Process",
                "When enabled, allows denomination entry during shift start process, affecting workflow from Shift Management tab.",
                OptionScope.APPLICATION
        ));

        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Restrict Float Transfer Until Shift Start",
                "When enabled, restricts fund transfer operations until shift is started, affecting Float Management tab functionality.",
                OptionScope.APPLICATION
        ));

        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Restrict Handover Until Shift Start",
                "When enabled, restricts handover operations until shift is started, affecting Handover Management tab functionality.",
                OptionScope.APPLICATION
        ));

        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Enable Drawer Manegment",
                "When enabled, activates drawer management features affecting cash handling across all tabs (Float, Income/Expense, Handover Management).",
                OptionScope.APPLICATION
        ));

        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Select All Cash During Handover",
                "When enabled, automatically selects all cash payments during handover process accessible from Handover Management tab.",
                OptionScope.APPLICATION
        ));

        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Select All Payments for Handovers",
                "When enabled, automatically selects all payments for handover when handover values have already been created, affecting Handover Management tab workflow.",
                OptionScope.APPLICATION
        ));

        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Select all payments by default for Handing over of the shift.",
                "When enabled, selects all payments by default during shift handover process, affecting Handover Management tab operations.",
                OptionScope.APPLICATION
        ));

        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Allow Handover with Unmatched Balance",
                "When enabled (default: true), handover proceeds regardless of balance differences or partial payment selection. When disabled, all collections must be selected and total handed over must match total collected within 0.01.",
                OptionScope.APPLICATION
        ));

        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Patient Deposits are considered in handingover",
                "When enabled, includes patient deposit transactions in the handover process accessible from Handover Management tab.",
                OptionScope.APPLICATION
        ));

        // Shift Closure Validation Configurations
        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Must Receive All Fund Transfers Before Closing Shift",
                "When enabled, prevents shift closure until all pending fund transfers are received, affecting all shift management operations.",
                OptionScope.APPLICATION
        ));

        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Must Wait Until Other User Accepts All Fund Transfers Before Closing Shift",
                "When enabled, prevents shift closure until recipients accept all outgoing fund transfers, affecting shift management workflow.",
                OptionScope.APPLICATION
        ));

        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Must Receive All Handovers Before Closing Shift",
                "When enabled, prevents shift closure until all pending handovers are received, affecting shift management operations.",
                OptionScope.APPLICATION
        ));

        cashierIndexMetadata.addConfigOption(new ConfigOptionInfo(
                "Must Wait Until Other User Accepts All Handovers Before Closing Shift",
                "When enabled, prevents shift closure until recipients accept all outgoing handovers, affecting shift management workflow.",
                OptionScope.APPLICATION
        ));

        // Privileges for Cashier Index/Dashboard
        cashierIndexMetadata.addPrivilege(new PrivilegeInfo(
                "Admin",
                "Administrative access required to view the Config button and manage cashier dashboard configurations",
                "Top of navigation panel: Config button visibility"
        ));

        pageMetadataRegistry.registerPage(cashierIndexMetadata);

        // Register Shift End for Handover page metadata
        PageMetadata shiftEndMetadata = new PageMetadata();
        shiftEndMetadata.setPagePath("cashier/shift_end_for_handover");
        shiftEndMetadata.setPageName("End Shift for Handover");
        shiftEndMetadata.setDescription("Shift end summary page displaying collected payments, transaction breakdown, and end shift functionality with handover preparation");
        shiftEndMetadata.setControllerClass("FinancialTransactionController");

        // Comment Management Configuration
        shiftEndMetadata.addConfigOption(new ConfigOptionInfo(
                "Allow Comment for Shift End",
                "When enabled, shows a comment input field in the shift end header allowing users to add notes to the shift end bill. Default: true",
                OptionScope.APPLICATION
        ));

        // Denomination Management Configuration
        shiftEndMetadata.addConfigOption(new ConfigOptionInfo(
                "Allow to Denomination for shift Ending Process",
                "When enabled, displays the denomination counting table and update functionality for cash reconciliation during shift ending.",
                OptionScope.APPLICATION
        ));

        // Core Workflow Configurations affecting shift ending
        shiftEndMetadata.addConfigOption(new ConfigOptionInfo(
                "Enable Drawer Manegment",
                "When enabled, drawer management features are active affecting cash handling and transaction tracking during shift ending.",
                OptionScope.APPLICATION
        ));

        // Shift Closure Validation Configurations
        shiftEndMetadata.addConfigOption(new ConfigOptionInfo(
                "Must Receive All Fund Transfers Before Closing Shift",
                "When enabled, users must receive all pending fund transfers before completing shift end. Affects the shift ending workflow validation.",
                OptionScope.APPLICATION
        ));

        shiftEndMetadata.addConfigOption(new ConfigOptionInfo(
                "Must Wait Until Other User Accepts All Fund Transfers Before Closing Shift",
                "When enabled, users must wait for recipients to accept all outgoing fund transfers before ending shift. Affects shift closure timing.",
                OptionScope.APPLICATION
        ));

        shiftEndMetadata.addConfigOption(new ConfigOptionInfo(
                "Must Receive All Handovers Before Closing Shift",
                "When enabled, users must receive all pending handovers before completing shift end. Validates handover completion before shift closure.",
                OptionScope.APPLICATION
        ));

        shiftEndMetadata.addConfigOption(new ConfigOptionInfo(
                "Must Wait Until Other User Accepts All Handovers Before Closing Shift",
                "When enabled, users must wait for recipients to accept all outgoing handovers before ending shift. Affects shift end authorization.",
                OptionScope.APPLICATION
        ));

        shiftEndMetadata.addConfigOption(new ConfigOptionInfo(
                "Require Handover Before Shift End",
                "When enabled, shift end is blocked until the total of all accepted handovers for the current shift matches the collection total within the configured tolerance (see 'Maximum Allowed Difference for Shift End Handover'). Shifts with no collections are unaffected. Default: false.",
                OptionScope.APPLICATION
        ));

        shiftEndMetadata.addConfigOption(new ConfigOptionInfo(
                "Allow Shift End Without Handover Acceptance",
                "Master override for hospitals that do not practice handover/float-transfer acceptance systematically. When enabled, a shift can be ended even when: a handover or float transfer has been created but not yet accepted by the recipient; a float transfer sent to this user has not yet been collected; the 'Must Receive/Wait ... Before Closing Shift' options would otherwise block; or the handed-over amount does not yet match collections ('Require Handover Before Shift End'). Informational warning messages are shown so the bypass is auditable. Default: false (strict mode — all of the above guards are enforced).",
                OptionScope.APPLICATION
        ));

        shiftEndMetadata.addConfigOption(new ConfigOptionInfo(
                "Maximum Allowed Difference for Shift End Handover",
                "The maximum allowable difference (in currency units) between total collections and total handed-over amount before shift end is blocked. Default: 0.01.",
                OptionScope.APPLICATION
        ));

        // Payment Display and Selection Configurations
        shiftEndMetadata.addConfigOption(new ConfigOptionInfo(
                "Patient Deposits are considered in handingover",
                "When enabled, patient deposit transactions are included in the shift end payment summary and transaction breakdown tables.",
                OptionScope.APPLICATION
        ));

        // Bill Generation Configuration
        shiftEndMetadata.addConfigOption(new ConfigOptionInfo(
                "Bill Number Suffix for FUND_SHIFT_END_SUMMARY_BILL_FOR_HANDOVER",
                "Custom suffix to append to shift end summary bill numbers used by BillNumberGenerator during shift ending process.",
                OptionScope.APPLICATION
        ));

        // Cash Handling Configuration
        shiftEndMetadata.addConfigOption(new ConfigOptionInfo(
                "Allow Handover with Unmatched Balance",
                "When enabled (default: true), handover proceeds regardless of balance differences or partial payment selection. When disabled, all collections must be selected and total handed over must match total collected within 0.01.",
                OptionScope.APPLICATION
        ));

        // Navigation Integration Configurations
        shiftEndMetadata.addConfigOption(new ConfigOptionInfo(
                "Recording Shift End Cash is Required Before Viewing Shift Reports",
                "When enabled, affects the overall shift ending workflow requiring cash recording steps before accessing reports from this page.",
                OptionScope.APPLICATION
        ));

        shiftEndMetadata.addConfigOption(new ConfigOptionInfo(
                "Shift Excess Bills are enabled",
                "When enabled, allows tracking of cash excess transactions that may be identified during the shift ending process.",
                OptionScope.APPLICATION
        ));

        // Handover Integration Configurations
        shiftEndMetadata.addConfigOption(new ConfigOptionInfo(
                "Select All Cash During Handover",
                "When enabled, automatically selects all cash payments when transitioning from shift end to handover process.",
                OptionScope.APPLICATION
        ));

        shiftEndMetadata.addConfigOption(new ConfigOptionInfo(
                "Select All Payments for Handovers",
                "When enabled, automatically selects all payments when creating handover from shift end summary.",
                OptionScope.APPLICATION
        ));

        // Privileges for Shift End for Handover page
        shiftEndMetadata.addPrivilege(new PrivilegeInfo(
                "Admin",
                "Administrative access required to view the Config button and manage shift end configurations",
                "Header facet: Config button visibility"
        ));

        pageMetadataRegistry.registerPage(shiftEndMetadata);

        // Register Shift End Print page metadata
        PageMetadata shiftEndPrintMetadata = new PageMetadata();
        shiftEndPrintMetadata.setPagePath("cashier/shift_end_print");
        shiftEndPrintMetadata.setPageName("Shift End Print");
        shiftEndPrintMetadata.setDescription("Print page for shift end summary showing cashier information, shift times, total values, and payment collection details");
        shiftEndPrintMetadata.setControllerClass("FinancialTransactionController");

        // Configuration Options - All the configurations used by the FinancialTransactionController that may affect this page
        // Cash Handling Configurations
        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Select All Cash During Handover",
                "When enabled, all cash payments are automatically selected for handover. This affects how cash values are calculated and displayed in the shift end summary.",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Enable Drawer Manegment",
                "When enabled, drawer management features are active for cash handling and shift management. Affects cash calculation logic shown in shift summaries.",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Allow Handover with Unmatched Balance",
                "When enabled (default: true), handover proceeds regardless of balance differences or partial payment selection. When disabled, all collections must be selected and total handed over must match total collected within 0.01.",
                OptionScope.APPLICATION
        ));

        // Payment Method Configurations
        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Patient Deposits are considered in handingover",
                "When enabled, patient deposit transactions are included in the shift handover process and reflected in payment collection summaries.",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Select All Payments for Handovers",
                "When enabled, all payments are automatically selected for handover. Affects which payment values are included in shift end calculations.",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Select all payments by default for Handing over of the shift.",
                "When enabled, all payments are selected by default during shift handover. Affects the comprehensive payment collection display.",
                OptionScope.APPLICATION
        ));


        // Shift Management and Validation Configurations
        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Restrict Float Transfer Until Shift Start",
                "When enabled, users cannot create fund transfers until they have started their shift. Affects the validation logic for shift operations displayed.",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Restrict Handover Until Shift Start",
                "When enabled, users cannot perform handovers until they have started their shift. Affects shift completion validation shown in summaries.",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Allow to Denomination for shift Starting Process",
                "When enabled, cashiers can enter denomination details when starting their shift. Affects the detail level available for shift summaries.",
                OptionScope.APPLICATION
        ));

        // Closure Validation Configurations
        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Must Receive All Fund Transfers Before Closing Shift",
                "When enabled, users must receive all pending fund transfers before they can close their shift. Affects shift completion status validation.",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Must Wait Until Other User Accepts All Fund Transfers Before Closing Shift",
                "When enabled, users must wait for recipients to accept all fund transfers before closing their shift. Affects final shift closure validation.",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Must Receive All Handovers Before Closing Shift",
                "When enabled, users must receive all pending handovers before they can close their shift. Affects shift completion validation and summary status.",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Must Wait Until Other User Accepts All Handovers Before Closing Shift",
                "When enabled, users must wait for recipients to accept all handovers before closing their shift. Affects final closure validation shown in summaries.",
                OptionScope.APPLICATION
        ));

        // Restriction Configurations
        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Restrict Fund Transfer When Incoming Fund Transfers Exist",
                "When enabled, users cannot create new fund transfers when they have pending incoming transfers. Affects operational status displayed in shift summaries.",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Restrict Fund Transfer When Incoming Handovers Exist",
                "When enabled, users cannot create fund transfers when they have pending incoming handovers. Affects workflow validation shown in summaries.",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Restrict Fund Transfer When Outgoing Fund Transfers Exist",
                "When enabled, users cannot create additional fund transfers when they have pending outgoing transfers. Affects operational restrictions displayed.",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Restrict Fund Transfer When Outgoing Handovers Exist",
                "When enabled, users cannot create fund transfers when they have pending outgoing handovers. Affects validation logic shown in shift summaries.",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Restrict Handover When Incoming Fund Transfers Exist",
                "When enabled, users cannot perform handovers when they have pending incoming fund transfers. Affects handover completion status displayed.",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Restrict Handover When Incoming Handovers Exist",
                "When enabled, users cannot perform handovers when they have pending incoming handovers. Affects handover validation shown in summaries.",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Restrict Handover When Outgoing Fund Transfers Exist",
                "When enabled, users cannot perform handovers when they have pending outgoing fund transfers. Affects operational status validation displayed.",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Restrict Handover When Outgoing Handovers Exist",
                "When enabled, users cannot perform handovers when they have pending outgoing handovers. Affects final handover completion status shown.",
                OptionScope.APPLICATION
        ));

        // Bill Number Suffix Configurations - Based on BillTypeAtomic values found in the controller
        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Bill Number Suffix for FUND_SHIFT_START_BILL",
                "Custom suffix to append to fund shift start bill numbers (used by BillNumberGenerator.departmentBillNumberGeneratorYearly)",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Bill Number Suffix for FUND_SHIFT_END_BILL",
                "Custom suffix to append to fund shift end bill numbers (used by BillNumberGenerator.departmentBillNumberGeneratorYearly)",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Bill Number Suffix for FUND_SHIFT_HANDOVER_CREATE",
                "Custom suffix to append to fund shift handover creation bill numbers (used by BillNumberGenerator.departmentBillNumberGeneratorYearly)",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Bill Number Suffix for FUND_SHIFT_HANDOVER_ACCEPT",
                "Custom suffix to append to fund shift handover acceptance bill numbers (used by BillNumberGenerator.departmentBillNumberGeneratorYearly)",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Bill Number Suffix for FUND_SHIFT_END_CASH_RECORD",
                "Custom suffix to append to fund shift end cash record bill numbers (used by BillNumberGenerator.departmentBillNumberGeneratorYearly)",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Bill Number Suffix for FUND_TRANSFER_BILL",
                "Custom suffix to append to fund transfer bill numbers (used by BillNumberGenerator.departmentBillNumberGeneratorYearly)",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Bill Number Suffix for FUND_TRANSFER_RECEIVED_BILL",
                "Custom suffix to append to fund transfer received bill numbers (used by BillNumberGenerator.departmentBillNumberGeneratorYearly)",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Bill Number Suffix for FUND_DEPOSIT_BILL",
                "Custom suffix to append to fund deposit bill numbers (used by BillNumberGenerator.departmentBillNumberGeneratorYearly)",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Bill Number Suffix for SUPPLEMENTARY_INCOME",
                "Custom suffix to append to supplementary income bill numbers (used by BillNumberGenerator.departmentBillNumberGeneratorYearly)",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Bill Number Suffix for OPERATIONAL_EXPENSES",
                "Custom suffix to append to operational expense bill numbers (used by BillNumberGenerator.departmentBillNumberGeneratorYearly)",
                OptionScope.APPLICATION
        ));

        shiftEndPrintMetadata.addConfigOption(new ConfigOptionInfo(
                "Bill Number Suffix for FUND_SHIFT_COMPONANT_HANDOVER_CREATE",
                "Custom suffix to append to fund shift component handover creation bill numbers (used by BillNumberGenerator.departmentBillNumberGeneratorYearly)",
                OptionScope.APPLICATION
        ));

        // Privileges
        shiftEndPrintMetadata.addPrivilege(new PrivilegeInfo(
                "Admin",
                "Administrative access required to view the Config button and manage page configurations",
                "Header facet: Config button visibility for shift end print page"
        ));

        pageMetadataRegistry.registerPage(shiftEndPrintMetadata);
    }
    // </editor-fold>

    public boolean isSelectedBillACancellationBill() {
        return com.divudi.core.util.CancellationBillCheck.isCancellationBill(selectedBill);
    }

    public boolean isFundTransferBillToCancelACancellationBill() {
        return com.divudi.core.util.CancellationBillCheck.isCancellationBill(fundTransferBillToCancel);
    }

}
