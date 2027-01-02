package com.divudi.bean.opd;

import com.divudi.bean.cashTransaction.CashBookEntryController;
import com.divudi.bean.cashTransaction.DrawerController;
import com.divudi.bean.cashTransaction.FinancialTransactionController;
import com.divudi.bean.common.*;
import com.divudi.bean.collectingCentre.CollectingCentreBillController;
import com.divudi.bean.hr.WorkingTimeController;
import com.divudi.bean.membership.MembershipSchemeController;
import com.divudi.bean.membership.PaymentSchemeController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.ItemLight;
import com.divudi.core.data.MessageType;
import com.divudi.core.data.OpdBillingStrategy;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.Sex;
import com.divudi.core.data.Title;
import com.divudi.core.data.dataStructure.BillListWithTotals;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.data.dataStructure.SearchKeyword;
import com.divudi.core.entity.*;
import com.divudi.ejb.BillEjb;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.CashTransactionBean;
import com.divudi.ejb.SmsManagerEjb;
import com.divudi.service.StaffService;
import com.divudi.core.entity.hr.WorkingTime;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.facade.BillComponentFacade;
import com.divudi.bean.common.PageMetadataRegistry;
import com.divudi.core.data.admin.ConfigOptionInfo;
import com.divudi.core.data.admin.PageMetadata;
import com.divudi.core.data.admin.PrivilegeInfo;
import javax.annotation.PostConstruct;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillFeePaymentFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.InstitutionFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PatientInvestigationFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.facade.PersonFacade;
import com.divudi.core.facade.SmsFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.util.ShownPageCheck;
import javax.faces.event.PhaseEvent;
import com.divudi.bean.lab.PatientInvestigationController;
import com.divudi.core.data.BillFeeBundleEntry;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.BooleanMessage;
import com.divudi.core.data.OptionScope;
import com.divudi.core.data.dto.CreditCompanyDetailsDto;
import com.divudi.core.data.lab.Priority;
import com.divudi.core.entity.membership.MembershipScheme;
import com.divudi.core.facade.FamilyFacade;
import com.divudi.core.facade.TokenFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.light.common.BillLight;
import com.divudi.service.BillService;
import com.divudi.service.DepartmentResolver;
import com.divudi.service.DiscountSchemeValidationService;
import com.divudi.service.FlatRateDiscountService;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.service.PatientDepositService;
import com.divudi.service.LoyaltyPointException;
import com.divudi.service.PatientMobileChangeGuard;
import com.divudi.service.LoyaltyPointService;
import com.divudi.service.LoyaltyRedeemCodeException;
import com.divudi.service.LoyaltyRedeemCodeResult;
import com.divudi.service.LoyaltyRedeemCodeService;
import com.divudi.core.entity.membership.LoyaltyPointEntry;
import com.divudi.service.PatientDepositException;
import com.divudi.service.PatientDepositTake;
import com.divudi.service.PaymentService;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import javax.ejb.EJBException;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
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
public class OpdBillController implements Serializable, ControllerWithPatient, ControllerWithMultiplePayments {

    private static final long serialVersionUID = 1L;

    /**
     * EJBs
     */
    @EJB
    private BillNumberGenerator billNumberGenerator;
    @EJB
    private BillFacade billFacade;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    private InstitutionFacade institutionFacade;
    @EJB
    private PatientEncounterFacade patientEncounterFacade;
    @EJB
    private BillEjb billEjb;
    @EJB
    private PaymentFacade paymentFacade;
    @EJB
    private PatientInvestigationFacade patientInvestigationFacade;
    @EJB
    private BillFeePaymentFacade billFeePaymentFacade;
    @EJB
    private CashTransactionBean cashTransactionBean;

    @EJB
    private PersonFacade personFacade;
    @EJB
    private PatientFacade patientFacade;
    @EJB
    private BillComponentFacade billComponentFacade;
    @EJB
    private BillFeeFacade billFeeFacade;
    @EJB
    private SmsFacade SmsFacade;
    @EJB
    private SmsManagerEjb smsManagerEjb;
    @EJB
    private TokenFacade tokenFacade;
    @EJB
    BillService billService;
    @EJB
    PaymentService paymentService;
    @EJB
    DiscountSchemeValidationService discountSchemeValidationService;
    @EJB
    DepartmentResolver departmentResolver;
    @EJB
    PatientDepositService patientDepositService;
    @EJB
    LoyaltyPointService loyaltyPointService;
    @EJB
    PatientMobileChangeGuard patientMobileChangeGuard;
    @EJB
    LoyaltyRedeemCodeService loyaltyRedeemCodeService;

    /**
     * Controllers
     */
    @Inject
    MembershipSchemeController membershipSchemeController;
    @Inject
    WebUserController webUserController;
    @Inject
    private BillController billController;
    @Inject
    private SessionController sessionController;
    @Inject
    private SecurityController securityController;
    @Inject
    private ItemController itemController;
    @Inject
    private ItemFeeManager itemFeeManager;
    @Inject
    private ItemApplicationController itemApplicationController;
    @Inject
    private ItemMappingController itemMappingController;
    @Inject
    private PaymentSchemeController paymentSchemeController;
    @Inject
    private ApplicationController applicationController;
    @Inject
    private EnumController enumController;
    @Inject
    private CollectingCentreBillController collectingCentreBillController;
    @Inject
    private PriceMatrixController priceMatrixController;
    @EJB
    private FlatRateDiscountService flatRateDiscountService;
    @Inject
    private PatientController patientController;
    @Inject
    private BillBeanController billBean;
    @Inject
    private SearchController searchController;
    @Inject
    private AuditEventController auditEventController;
    @Inject
    private WorkingTimeController workingTimeController;
    @Inject
    private FinancialTransactionController financialTransactionController;
    @Inject
    private DepartmentController departmentController;
    @Inject
    ViewScopeDataTransferController viewScopeDataTransferController;
    @Inject
    OpdTokenController opdTokenController;
    @Inject
    ConfigOptionController configOptionController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    CashBookEntryController cashBookEntryController;
    @Inject
    FeeValueController feeValueController;
    @Inject
    PatientDepositController patientDepositController;
    @Inject
    DrawerController drawerController;
    @Inject
    PatientInvestigationController patientInvestigationController;
    @Inject
    PageMetadataRegistry pageMetadataRegistry;
    /**
     * Class Variables
     */
    private ItemLight itemLight;
    private Long selectedItemLightId;
    private PaymentScheme paymentScheme;
    private PaymentMethod paymentMethod;
    private Patient patient;
    private Doctor referredBy;
    private String referredByName;
    private Institution referredByInstitution;
    private String referralId;
    private Institution creditCompany;
    private Institution collectingCentre;
    private Staff staff;
    private Staff toStaff;
    private double total;
    private double discount;
    private double vat;
    private double netTotal;
    private double netPlusVat;
    private double cashPaid;
    private double cashBalance;
    private double cashRemain = cashPaid;
    private double remainMultiplePaymentBalance;
    private BillType billType;

    private Double grosTotal;
    private boolean foreigner = false;
    private Date sessionDate;
    private String strTenderedValue;
    private PaymentMethodData paymentMethodData;
    private Integer index;
    private boolean fromOpdEncounter = false;
    private String opdEncounterComments = "";
    private int patientSearchTab = 0;
    private String comment;
    // SMS code the patient gave before Patient Points are spent (#25848); never stored on a bill
    private String loyaltyRedeemCode;
    // True only when the last check accepted a code, which is then used up
    private boolean loyaltyCodeConsumed;
    // Points the accepted code was bound to; compared with the bill just before the points are taken
    private Long loyaltyVerifiedPoints;
    private String indication;
    private double opdPaymentCredit;
    private Date fromDate;
    private Date toDate;
    private Department department;
    private Institution institution;
    private Category category;
    private SearchKeyword searchKeyword;

    private Institution fromInstitution;
    private Institution toInstitution;
    private Department fromDepartment;
    private Department toDepartment;

    //Print Last Bill
    private Bill bill;
    private Bill batchBill;
    private Bill billPrint;
    private boolean billSettlingStarted;
    // True when the bill gross is below the scheme minimum bill value: the scheme discount is withheld (#26449).
    private boolean schemeDiscountWithheld;

    private List<Bill> bills;
    private List<Bill> selectedBills;

    private BilledBill opdBill;
    private BillItem currentBillItem;

    private List<BillComponent> lstBillComponents;
    private List<BillComponent> lstBillComponentsPrint;

    private List<BillFee> lstBillFees;
    private List<BillFee> lstBillFeesPrint;
    private List<BillFeeBundleEntry> billFeeBundleEntrys;

    private List<Payment> payments;

    private List<BillItem> lstBillItems;
    private List<BillItem> lstBillItemsPrint;

    private List<BillEntry> lstBillEntries;
    private List<Bill> billsPrint;

    private List<BillEntry> lstBillEntriesPrint;

    private List<BillLight> billLights;
    private BillLight billLight;

    private Long billId;
    private int opdSummaryIndex;
    private int opdAnalyticsIndex;

    private List<ItemLight> opdItems;
    private List<ItemLight> departmentOpdItems;
    private boolean patientDetailsEditable;

    private List<Staff> currentlyWorkingStaff;
    private Staff selectedCurrentlyWorkingStaff;
    List<BillSession> billSessions;
    private List<Department> opdItemDepartments;
    private Department selectedOpdItemDepartment;

    private boolean duplicatePrint;
    private Token token;

    private Double totalHospitalFee;
    private Double totalSaffFee;
    private boolean canChangeSpecialityAndDoctorInAddedBillItem;
    private String localNumber;

    private String refNo;
    private double remainAmount;
    private Double currentBillItemQty;
    private PatientEncounter patientEncounter;
    private Priority currentBillItemPriority;

    private List<CreditCompanyDetailsDto> previousCreditCompany;
    
    private boolean needSpecialAttentionInOpdBilling;

    @PostConstruct
    public void init() {
        registerPageMetadata();
    }

    /** The OPD billing pages call this before each phase. See {@link ShownPageCheck}. */
    public void checkPatientOfBillPage(PhaseEvent event) {
        // Read the field. getPatient() is not called here.
        ShownPageCheck.checkBillPage(event, patient, this::getPatient, PatientController.REFUSAL_BILL);
    }

    /**
     * Register page metadata for the admin configuration interface
     */
    private void registerPageMetadata() {
        if (pageMetadataRegistry == null) {
            return;
        }

        PageMetadata metadata = new PageMetadata();
        metadata.setPagePath("opd/opd_bill_ac");
        metadata.setPageName("OPD Billing (OPD Sale)");
        metadata.setDescription("Main OPD billing interface for patient fee generation and bill settlement");
        metadata.setControllerClass("OpdBillController");

        // Navigation and UI Display Configurations
        metadata.addConfigOption(new ConfigOptionInfo(
                "Enable Navigation Button To Channel Booking By Date From OPD Billing",
                "Shows navigation button to channel booking by dates in OPD billing page header",
                "opd_bill_ac.xhtml line 38: Channel booking navigation button",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Save the Patient with Patient Status",
                "Enables patient status field for patient registration and display",
                "opd_bill_ac.xhtml lines 335, 345, 424, 425, 427: Patient status input and display",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Show Mark Foreigner and Mark Local Buttons in Billing",
                "Controls visibility of the Mark Foreigner / Mark Local buttons during OPD billing, channel booking, clinic sessions, and inward service billing",
                "opd_bill_ac.xhtml line 1412 (gpLocalForeign panelGroup) and equivalent panels in opd_bill.xhtml, opd_order.xhtml, opd_pre_bill.xhtml, channel booking pages, clinic sessions, inward service bill pages",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Allow Local Number For Opd Billing",
                "Shows local number panel for entering local reference numbers",
                "opd_bill_ac.xhtml line 461: Local number panel",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Bill Item and Fee Active Index",
                "Sets which tab (items or fees) is active by default in the bill entry section (0=Items, 1=Fees)",
                "opd_bill_ac.xhtml line 694: TabView active index",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Bill - Show the Doctor Details",
                "Shows the working staff/doctor details panel in OPD billing",
                "opd_bill_ac.xhtml line 1395: Doctor details panel",
                OptionScope.APPLICATION
        ));

        // Item Listing and Fee Generation Configurations (CRITICAL for Add button)
        metadata.addConfigOption(new ConfigOptionInfo(
                "List OPD Items by Department",
                "Lists OPD items filtered by department in autocomplete",
                "OpdBillController.java lines 462, 476: Item listing logic in autocomplete methods",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Bill Fees are the same for all departments, institutions and sites for " + sessionController.getDepartment().getName(),
                "Uses standard bill fees regardless of department, institution, or site when adding items to OPD bill",
                "OpdBillController.java lines 2937, 3429: Fee generation in addToBill() method",
                OptionScope.DEPARTMENT
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Bill Fees are based on the site for " + sessionController.getDepartment().getName(),
                "Uses site-specific bill fees when adding items to OPD bill",
                "OpdBillController.java lines 2938, 3430: Fee generation in addToBill() method",
                OptionScope.DEPARTMENT
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Bill Fees are based on the department for " + sessionController.getDepartment().getName(),
                "Uses department-specific bill fees when adding items to OPD bill",
                "OpdBillController.java lines 2939, 3431: Fee generation in addToBill() method",
                OptionScope.DEPARTMENT
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Clear Item After Adding To Opd Bill",
                "Clears the item selection after successfully adding to bill (allows quick re-entry of same item if disabled)",
                "OpdBillController.java line 2979: Item clearing logic in addToBill() method",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Number of Maximum Results for Item Search in Autocompletes",
                "Maximum number of items returned in autocomplete search results",
                "OpdBillController.java line 3425: Autocomplete query limit",
                OptionScope.APPLICATION
        ));

        // Fee Value Editing Configurations
        metadata.addConfigOption(new ConfigOptionInfo(
                "Disable increasing the fee value in OPD Billing",
                "Prevents users from increasing fee values above the standard rate",
                "OpdBillController.java line 917: Fee value validation",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Disable decreasing the fee value in OPD Billing",
                "Prevents users from decreasing fee values below the standard rate",
                "OpdBillController.java line 924: Fee value validation",
                OptionScope.APPLICATION
        ));

        // Payment Method Validation Configurations
        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Billing - CreditCard Comment is Mandatory",
                "Requires comment/reference for credit card payments in OPD billing",
                "OpdBillController.java line 1811: Payment method validation in settleOpdBill()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Billing - Cheque Comment is Mandatory",
                "Requires comment/reference for cheque payments in OPD billing",
                "OpdBillController.java line 1816: Payment method validation in settleOpdBill()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Billing - E-Wallet Comment is Mandatory",
                "Requires comment/reference for e-wallet payments in OPD billing",
                "OpdBillController.java line 1821: Payment method validation in settleOpdBill()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Billing - Slip Comment is Mandatory",
                "Requires comment/reference for slip payments in OPD billing",
                "OpdBillController.java line 1826: Payment method validation in settleOpdBill()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Billing - Credit Comment is Mandatory",
                "Requires comment/reference for credit payments in OPD billing",
                "OpdBillController.java line 1831: Payment method validation in settleOpdBill()",
                OptionScope.APPLICATION
        ));

        // Payment Method Availability Configurations
        metadata.addConfigOption(new ConfigOptionInfo(
                "All Departments Use Same Payment Methods for OPD Billing",
                "When enabled, all departments use the same global payment method settings. When disabled, each department can have separate payment method configurations",
                "ConfigOptionController.java lines 86-87: Global payment method configuration switch in getPaymentMethodsForOpdBilling()",
                OptionScope.APPLICATION
        ));

        // Individual Payment Method Availability Controls
        metadata.addConfigOption(new ConfigOptionInfo(
                "Cash is available for OPD Billing",
                "Enables/disables Cash payment method in OPD billing payment method dropdown",
                "ConfigOptionController.java line 96: Payment method inclusion check in getPaymentMethodsForOpdBilling()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Credit Card is available for OPD Billing",
                "Enables/disables Credit Card payment method in OPD billing payment method dropdown",
                "ConfigOptionController.java line 96: Payment method inclusion check in getPaymentMethodsForOpdBilling()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Multiple Payment Methods is available for OPD Billing",
                "Enables/disables Multiple Payment Methods option in OPD billing payment method dropdown",
                "ConfigOptionController.java line 96: Payment method inclusion check in getPaymentMethodsForOpdBilling()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Staff Credit is available for OPD Billing",
                "Enables/disables Staff Credit payment method in OPD billing payment method dropdown",
                "ConfigOptionController.java line 96: Payment method inclusion check in getPaymentMethodsForOpdBilling()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Credit is available for OPD Billing",
                "Enables/disables Credit payment method in OPD billing payment method dropdown",
                "ConfigOptionController.java line 96: Payment method inclusion check in getPaymentMethodsForOpdBilling()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Staff Welfare is available for OPD Billing",
                "Enables/disables Staff Welfare payment method in OPD billing payment method dropdown",
                "ConfigOptionController.java line 96: Payment method inclusion check in getPaymentMethodsForOpdBilling()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Voucher is available for OPD Billing",
                "Enables/disables Voucher payment method in OPD billing payment method dropdown",
                "ConfigOptionController.java line 96: Payment method inclusion check in getPaymentMethodsForOpdBilling()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "IOU is available for OPD Billing",
                "Enables/disables IOU payment method in OPD billing payment method dropdown",
                "ConfigOptionController.java line 96: Payment method inclusion check in getPaymentMethodsForOpdBilling()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Agent Payment is available for OPD Billing",
                "Enables/disables Agent Payment method in OPD billing payment method dropdown",
                "ConfigOptionController.java line 96: Payment method inclusion check in getPaymentMethodsForOpdBilling()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Cheque is available for OPD Billing",
                "Enables/disables Cheque payment method in OPD billing payment method dropdown",
                "ConfigOptionController.java line 96: Payment method inclusion check in getPaymentMethodsForOpdBilling()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Slip Payment is available for OPD Billing",
                "Enables/disables Slip Payment method in OPD billing payment method dropdown",
                "ConfigOptionController.java line 96: Payment method inclusion check in getPaymentMethodsForOpdBilling()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "e-Wallet Payment is available for OPD Billing",
                "Enables/disables e-Wallet Payment method in OPD billing payment method dropdown",
                "ConfigOptionController.java line 96: Payment method inclusion check in getPaymentMethodsForOpdBilling()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Patient Deposit is available for OPD Billing",
                "Enables/disables Patient Deposit payment method in OPD billing payment method dropdown",
                "ConfigOptionController.java line 96: Payment method inclusion check in getPaymentMethodsForOpdBilling()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Patient Points is available for OPD Billing",
                "Enables/disables Patient Points payment method in OPD billing payment method dropdown",
                "ConfigOptionController.java line 96: Payment method inclusion check in getPaymentMethodsForOpdBilling()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Online Settlement is available for OPD Billing",
                "Enables/disables Online Settlement payment method in OPD billing payment method dropdown",
                "ConfigOptionController.java line 96: Payment method inclusion check in getPaymentMethodsForOpdBilling()",
                OptionScope.APPLICATION
        ));

        // SMS Notification Configurations
        metadata.addConfigOption(new ConfigOptionInfo(
                "Send SMS after OPD Billing",
                "Automatically sends SMS notification to patient after bill settlement",
                "OpdBillController.java line 1864: SMS sending logic in settleOpdBill()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "SMS Tempalte for the Sms after OPD Billing",
                "Template text for SMS sent to patients after OPD bill settlement (supports variables)",
                "OpdBillController.java line 1865: SMS template retrieval",
                OptionScope.APPLICATION
        ));

        // Bill Organization Strategies (CRITICAL)
        metadata.addConfigOption(new ConfigOptionInfo(
                "One OPD Bill For All Departments and Categories",
                "Creates a single bill combining all departments and categories (default behavior)",
                "OpdBillController.java line 1887: Bill organization strategy in executeSettleBillActions()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "One OPD Bill For Each Department",
                "Creates separate bills for each department",
                "OpdBillController.java line 1888: Bill organization strategy in executeSettleBillActions()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "One OPD Bill For Each Category",
                "Creates separate bills for each category",
                "OpdBillController.java line 1889: Bill organization strategy in executeSettleBillActions()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "One OPD Bill For Each Department and Category Combination",
                "Creates separate bills for each unique department and category combination",
                "OpdBillController.java line 1890: Bill organization strategy in executeSettleBillActions()",
                OptionScope.APPLICATION
        ));

        // Laboratory Integration Configuration
        metadata.addConfigOption(new ConfigOptionInfo(
                "Need to Generate Barcodes for Sample Tubes at OPD Billing Automatically",
                "Automatically generates sample tube barcodes for laboratory investigations at billing time",
                "OpdBillController.java line 1986: Barcode generation in executeSettleBillActions()",
                OptionScope.APPLICATION
        ));

        // CRITICAL: Bill Number Generation Strategies
        metadata.addConfigOption(new ConfigOptionInfo(
                "Bill Numbers are based on Year.",
                "Includes year in bill number generation format",
                "OpdBillController.java line 2079: Bill numbering strategy control",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Bill Number Generation Strategy - Separate Bill Number for fromDepartment, toDepartment and BillTypes",
                "Generates separate bill number sequences based on from department, to department, and bill type combinations",
                "OpdBillController.java lines 2083, 2240: departmentBillNumberGeneratorYearlyByFromDepartmentAndToDepartment() method selection",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Bill Number Generation Strategy - Single Number for OPD and Inpatient Investigations and Services",
                "Uses a single unified bill number sequence for both OPD and inpatient investigations and services",
                "OpdBillController.java lines 2086, 2243: Bill type list selection for unified numbering",
                OptionScope.APPLICATION
        ));

        // CRITICAL: Bill Number Suffix Configurations
        metadata.addConfigOption(new ConfigOptionInfo(
                "Bill Number Suffix for OPD_BILL_WITH_PAYMENT",
                "Custom suffix appended to OPD bill with payment numbers (used by BillNumberGenerator.departmentBillNumberGeneratorYearly methods)",
                "OpdBillController.java lines 2247, 2250, 2252: Bill number generation for individual OPD bills",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Bill Number Suffix for OPD_BATCH_BILL_WITH_PAYMENT",
                "Custom suffix appended to OPD batch bill with payment numbers (used by BillNumberGenerator.departmentBillNumberGeneratorYearly methods)",
                "OpdBillController.java lines 2090, 2096, 2102: Bill number generation for batch bills",
                OptionScope.APPLICATION
        ));

        // Patient Validation Configurations
        metadata.addConfigOption(new ConfigOptionInfo(
                "Need Patient Title And Gender To Save Patient",
                "Requires patient title and gender before saving patient record",
                "OpdBillController.java line 2561: Patient validation in settlement",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "Need Patient Age to Save Patient",
                "Requires patient age before saving patient record",
                "OpdBillController.java line 2571: Patient validation in settlement",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Billing - Need Patient Title To Save Patient.",
                "Requires patient title to be selected before settling the OPD bill (default: true)",
                "OpdBillController.java line 3125: Patient title validation in checkErrors()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Billing - Need Patient Name To Save Patient.",
                "Requires patient name to be entered before settling the OPD bill (default: true)",
                "OpdBillController.java line 3132: Patient name validation in checkErrors()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Billing - Need Patient Gender To Save Patient.",
                "Requires patient gender to be selected before settling the OPD bill (default: true)",
                "OpdBillController.java line 3139: Patient gender validation in checkErrors()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Billing - Need Patient Age to Save Patient.",
                "Requires patient date of birth to be entered before settling the OPD bill (default: true)",
                "OpdBillController.java line 3146: Patient DOB validation in checkErrors()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Billing - Need Patient Phone Number to save Patient.",
                "Requires patient phone number to be entered before settling the OPD bill (default: true)",
                "OpdBillController.java line 3153: Patient phone validation in checkErrors()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Billing - Need Patient Mail to save Patient.",
                "Requires a valid patient email address before settling the OPD bill (default: false)",
                "OpdBillController.java line 3166: Patient email validation in checkErrors()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Billing - Need Patient NIC to save Patient.",
                "Requires patient NIC to be entered before settling the OPD bill (default: false)",
                "OpdBillController.java line 3178: Patient NIC validation in checkErrors()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Billing - Need Patient Address to save Patient.",
                "Requires patient address to be entered before settling the OPD bill (default: false)",
                "OpdBillController.java line 3185: Patient address validation in checkErrors()",
                OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Billing - Need Patient Area to save Patient.",
                "Requires patient area to be selected before settling the OPD bill, when area registration is required (default: false)",
                "OpdBillController.java line 3192: Patient area validation in checkErrors()",
                OptionScope.APPLICATION
        ));

        // Advanced Configuration
        metadata.addConfigOption(new ConfigOptionInfo(
                "Allow To Change Doctor Speciality And Doctor Added Bill Items in Opd Bill",
                "Allows modification of doctor specialty and doctor-related bill items after initial entry",
                "OpdBillController.java line 4685: Bill item editing permissions",
                OptionScope.DEPARTMENT
        ));

        // Patient Management and Security Configurations

        // Item Listing Strategy Configuration
        metadata.addConfigOption(new ConfigOptionInfo(
                "OPD Item Listing Strategy",
                "Determines how OPD items are listed and filtered in autocompletes and selection lists. Available strategies: ALL_ITEMS, SITE_FEE_ITEMS, ITEMS_OF_LOGGED_DEPARTMENT, ITEMS_OF_LOGGED_INSTITUTION, ITEMS_MAPPED_TO_LOGGED_DEPARTMENT, ITEMS_MAPPED_TO_LOGGED_INSTITUTION",
                "OpdBillController.java lines 855, 828: Item listing strategy in fillOpdItems() and completeOpdItems() methods via UserPreference.getOpdItemListingStrategy()",
                OptionScope.DEPARTMENT
        ));

        // PRIVILEGES
        metadata.addPrivilege(new PrivilegeInfo(
                "OpdBilling",
                "Primary access privilege for OPD billing functionality",
                "opd_bill_ac.xhtml lines 15, 19: Page access control"
        ));

        metadata.addPrivilege(new PrivilegeInfo(
                "LabCashier",
                "Allows laboratory cashiers to access OPD billing for lab-related bills",
                "opd_bill_ac.xhtml lines 15, 19: Page access control"
        ));

        metadata.addPrivilege(new PrivilegeInfo(
                "OpdAddNewRefferalDoctor",
                "Allows adding new referral doctors from within OPD billing interface",
                "opd_bill_ac.xhtml line 1441: Add new doctor button visibility"
        ));

        metadata.addPrivilege(new PrivilegeInfo(
                "OpdAddNewCollectingCentre",
                "Allows adding new collecting centres from within OPD billing interface",
                "opd_bill_ac.xhtml line 1523: Add new collecting centre button visibility"
        ));

        metadata.addPrivilege(new PrivilegeInfo(
                "Admin",
                "Administrative access to page configuration management",
                "opd_bill_ac.xhtml line 48: Config button visibility"
        ));

        pageMetadataRegistry.registerPage(metadata);
    }

    /**
     *
     * Navigation Methods
     *
     */
    public String navigateToSearchPatients() {
        patientController.clearSearchDetails();
        patientController.setSearchedPatients(null);
        return "/opd/patient_search?faces-redirect=true";
    }

    /** True when the "Collected by Doctor" tick may be offered on the OPD billing page. */
    public boolean isFeeCollectedByDoctorAllowed() {
        return configOptionApplicationController.isOpdFeeCollectedByDoctorAllowed();
    }

    /** True when the fee can carry the "Collected by Doctor" tick: a doctor (staff) fee. */
    public boolean canFeeBeCollectedByDoctor(BillFee bf) {
        return bf != null && bf.getFee() != null && bf.getFee().getFeeType() == FeeType.Staff;
    }

    /** Called when the "Collected by Doctor" tick of a fee is changed on the billing page. */
    public void feeCollectedByDoctorChanged(BillFee bf) {
        if (bf == null) {
            return;
        }
        if (bf.isCollectedByDoctorAtBilling() && !canFeeBeCollectedByDoctor(bf)) {
            bf.setCollectedByDoctorAtBilling(false);
            JsfUtil.addErrorMessage("Only a doctor fee can be marked as collected by the doctor.");
        }
        calTotals();
    }

    public void changeTheSelectedFeeFromFeeBundle(BillFee ibf) {
        if (billFeeBundleEntrys == null) {
            return;
        }
        for (BillFeeBundleEntry bfbe : billFeeBundleEntrys) {
            for (BillFee bf : bfbe.getAvailableBillFees()) {
                if (bf.equals(ibf)) {
                    bfbe.setSelectedBillFee(bf);
                }
            }
        }
        calTotals();
    }

    public String navigateToOpdAnalyticsIndex() {
        return "/opd/analytics/index?faces-redirect=true";
    }

    public String navigateToOpdOriginalBillPrint() {
        return "/opd/original_bill_reprint?faces-redirect=true";
    }

    public String navigateToOpdBatchBillList() {
        return "/opd/analytics/opd_batch_bill_search?faces-redirect=true";
    }

    public String navigateToOpdBillItemList() {
        return "/opd/analytics/opd_bill_item_list?faces-redirect=true";
    }

    public String navigateToOpdBillList() {
        return "/opd/analytics/opd_bill_list?faces-redirect=true";
    }

    public String navigateToOpdCancellationBillList() {
        return "/opd/analytics/opd_cancellation_bill_list?faces-redirect=true";
    }

    public String navigateToSearchOpdBills() {
        batchBill = null;
        bills = null;
        searchController.setShowLoggedDepartmentOnly(true);
        return "/opd/opd_bill_search?faces-redirect=true";
    }

    @Deprecated
    public String navigateToSearchOpdPackageBills() {
        batchBill = null;
        bills = null;
        return "/opd/opd_package_bill_search?faces-redirect=true";
    }

    public void fillOpdBillItems() {
        lstBillItems = new ArrayList<>();
        String jpql;
        Map m = new HashMap();
        jpql = "select i "
                + " from BillItem i"
                + " where i.retired=:ret"
                + " and i.bill.cancelled=:can"
                + " and i.bill.fromDepartment=:dep"
                + " and i.createdAt between :frm and :to";
        m.put("dep", fromDepartment);
        m.put("frm", fromDate);
        m.put("to", toDate);
        m.put("ret", false);
        m.put("can", false);
        lstBillItems = billItemFacade.findByJpql(jpql, m);
        if (lstBillItems == null) {
            return;
        }
        for (BillItem i : lstBillItems) {
            if (i.getBillFees() == null || i.getBillFees().isEmpty()) {
                i.setBillFees(billController.billFeesOfBillItem(i));
            }
        }
    }

    public void reloadCurrentlyWorkingStaff() {
        List<WorkingTime> wts = workingTimeController.findCurrentlyActiveWorkingTimes();
        currentlyWorkingStaff = new ArrayList<>();
//        selectedCurrentlyWorkingStaff = null;  // Commented out to preserve doctor selection across bills
        if (wts == null) {
            return;
        }
        for (WorkingTime wt : wts) {
            if (wt.getStaffShift() != null && wt.getStaffShift().getStaff() != null) {
                currentlyWorkingStaff.add(wt.getStaffShift().getStaff());
//                selectedCurrentlyWorkingStaff = wt.getStaffShift().getStaff();
            }
        }

    }

    public List<Item> completeOpdItems(String query) {
        UserPreference up = sessionController.getDepartmentPreference();
        switch (up.getOpdItemListingStrategy()) {
            case ALL_ITEMS:
                return itemController.completeServicesPlusInvestigationsAll(query);
            case ITEMS_MAPPED_TO_LOGGED_DEPARTMENT:
                return itemMappingController.completeItemByDepartment(query, sessionController.getDepartment());
            case ITEMS_MAPPED_TO_LOGGED_INSTITUTION:
                return itemMappingController.completeItemByInstitution(query, sessionController.getInstitution());
            case ITEMS_MAPPED_TO_SELECTED_DEPARTMENT:
                return itemMappingController.completeItemByDepartment(query, department);
            case ITEMS_MAPPED_TO_SELECTED_INSTITUTION:
                return itemMappingController.completeItemByInstitution(query, institution);
            case ITEMS_OF_LOGGED_DEPARTMENT:
                return itemController.completeItemsByDepartment(query, sessionController.getDepartment());
            case ITEMS_OF_LOGGED_INSTITUTION:
                return itemController.completeItemsByInstitution(query, sessionController.getInstitution());
            case ITEMS_OF_SELECTED_DEPARTMENT:
                return itemController.completeItemsByDepartment(query, department);
            case ITEMS_OF_SELECTED_INSTITUTIONS:
                return itemController.completeItemsByInstitution(query, institution);
            default:
                throw new AssertionError();
        }
    }

    public List<ItemLight> fillOpdItems() {
        UserPreference up = sessionController.getDepartmentPreference();
        List<ItemLight> temItems;
        switch (up.getOpdItemListingStrategy()) {
            case ALL_ITEMS:
                temItems = itemApplicationController.getInvestigationsAndServices();
                break;
            case ITEMS_MAPPED_TO_LOGGED_DEPARTMENT:
                temItems = itemMappingController.fillItemLightByDepartment(sessionController.getDepartment());
                break;
            case ITEMS_MAPPED_TO_LOGGED_INSTITUTION:
                temItems = itemMappingController.fillItemLightByInstitution(sessionController.getInstitution());
                break;
            case ITEMS_OF_LOGGED_DEPARTMENT:
                temItems = itemController.getDepartmentItems();
                break;
            case ITEMS_OF_LOGGED_INSTITUTION:
                temItems = itemController.getInstitutionItems();
                break;
            case SITE_FEE_ITEMS:
                temItems = itemFeeManager.fillItemLightsForSite(sessionController.getDepartment().getSite());
                break;
            default:
                temItems = itemApplicationController.getInvestigationsAndServices();
                break;
        }
        boolean listItemsByDepartment = configOptionApplicationController.getBooleanValueByKey("List OPD Items by Department", false);
        if (listItemsByDepartment) {
            fillOpdItemDepartments(temItems);
        } else {
            opdItemDepartments = null;
        }
        if (getSelectedOpdItemDepartment() != null) {
            departmentOpdItems = filterItemLightesByDepartment(temItems, getSelectedOpdItemDepartment());
        }

        return temItems;
    }

    private List<ItemLight> filterItemLightesByDepartment(List<ItemLight> ils, Department dept) {
        boolean listItemsByDepartment = configOptionApplicationController.getBooleanValueByKey("List OPD Items by Department", false);
        if (!listItemsByDepartment || dept == null || dept.getId() == null) {
            return ils;
        }
        List<ItemLight> tils = new ArrayList<>();
        for (ItemLight il : ils) {
            if (il.getDepartmentId() != null && il.getDepartmentId().equals(dept.getId())) {
                tils.add(il);
            }
        }
        return tils;
    }

    public void departmentChanged() {
        if (selectedOpdItemDepartment == null) {
            departmentOpdItems = getOpdItems();
        } else {
            departmentOpdItems = filterItemLightesByDepartment(getOpdItems(), getSelectedOpdItemDepartment());
        }
        setItemLight(null);
    }

    public void fillOpdItemDepartments(List<ItemLight> itemLightsToAddDepartments) {
        opdItemDepartments = new ArrayList<>();
        Set<Long> uniqueDeptIds = new HashSet<>();
        for (ItemLight il : itemLightsToAddDepartments) {
            if (il.getDepartmentId() != null) {
                uniqueDeptIds.add(il.getDepartmentId());
            }
        }
        for (Long deptId : uniqueDeptIds) {
            Department d = departmentController.findDepartment(deptId);
            opdItemDepartments.add(d);
        }
    }

    public void searchDepartmentOpdBillLights() {
        Date startTime = new Date();
        billLights = searchController.listBillsLights(
                BillType.OpdBill,
                sessionController.getInstitution(),
                sessionController.getDepartment(),
                searchKeyword,
                getFromDate(),
                getToDate());

    }

    @Deprecated
    public String navigateToViewOpdBillByBillLight() {
        if (billLight == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return null;
        }
        if (billLight.getId() == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return null;
        }

        Bill tb = getFacade().find(billLight.getId());
        if (tb == null) {
            JsfUtil.addErrorMessage("No Bill");
            return null;
        }
        if (tb.getBillType() == null) {
            JsfUtil.addErrorMessage("No bill type");
            return null;
        }
        if (tb.getBillType() != BillType.OpdBill) {
            JsfUtil.addErrorMessage("Please Search Again and View Bill");
            bills = new ArrayList<>();
            return "";
        }

        Long batchBillId = null;

        if (tb.getBackwardReferenceBill() != null) {
            batchBillId = tb.getBackwardReferenceBill().getId();
        }
        if (batchBillId == null) {
            JsfUtil.addErrorMessage("No Batch Bill");
            return null;
        }
        batchBill = billFacade.find(batchBillId);
        String jpql;
        Map m = new HashMap();
        jpql = "select b "
                + " from Bill b"
                + " where b.backwardReferenceBill.id=:id";
        m.put("id", batchBillId);
        bills = getFacade().findByJpql(jpql, m);
        return "/opd/opd_batch_bill_print?faces-redirect=true";
    }

    public String navigateToViewOpdBatchBill() {
        if (bill == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return null;
        }
        if (bill.getId() == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return null;
        }

        if (bill.getBillType() == null) {
            JsfUtil.addErrorMessage("No bill type");
            return null;
        }
        if (bill.getBillType() != BillType.OpdBill) {
            JsfUtil.addErrorMessage("Please Search Again and View Bill");
            bills = new ArrayList<>();
            return "";
        }

        Long batchBillId = null;

        if (bill.getBackwardReferenceBill() != null) {
            batchBillId = bill.getBackwardReferenceBill().getId();
        }
        if (batchBillId == null) {
            JsfUtil.addErrorMessage("No Batch Bill");
            return null;
        }
        batchBill = billFacade.find(batchBillId);
        String jpql;
        Map m = new HashMap();
        jpql = "select b "
                + " from Bill b"
                + " where b.backwardReferenceBill.id=:id";
        m.put("id", batchBillId);
        bills = getFacade().findByJpql(jpql, m);

        for (Bill b : bills) {
            getBillBean().checkBillItemFeesInitiated(b);
        }

        duplicatePrint = true;

        switch (batchBill.getBillTypeAtomic()) {
            case OPD_BATCH_BILL_WITH_PAYMENT:
                billSearch.fetchPatientInvestigationsAllowBypassSampleProcess(batchBill);
                return "/opd/opd_batch_bill_print?faces-redirect=true";
            case PACKAGE_OPD_BATCH_BILL_WITH_PAYMENT:
                return "/opd/opd_package_batch_bill_print?faces-redirect=true";
            default:
                return "";
        }

    }

    public String navigateToViewPackageBatchBill() {
        if (bill == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return null;
        }
        if (bill.getId() == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return null;
        }

        if (bill.getBillType() == null) {
            JsfUtil.addErrorMessage("No bill type");
            return null;
        }
        if (bill.getBillType() != BillType.OpdBathcBill) {
            JsfUtil.addErrorMessage("Please Search Again and View Bill");
            bills = new ArrayList<>();
            return "";
        }

        batchBill = billFacade.find(bill.getId());

        String jpql;
        Map m = new HashMap();
        jpql = "select b "
                + " from Bill b"
                + " where b.backwardReferenceBill=:batchBill";
        m.put("batchBill", batchBill);
        bills = getFacade().findByJpql(jpql, m);

        for (Bill b : bills) {
            getBillBean().checkBillItemFeesInitiated(b);
        }

        duplicatePrint = true;

        return "/opd/opd_package_batch_bill_print?faces-redirect=true";
    }

    public String navigateToViewOpdBatchBill(Bill bb) {
        if (bb == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return null;
        }
        if (bb.getId() == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return null;
        }

        if (bb.getBillType() == null) {
            JsfUtil.addErrorMessage("No bill type");
            return null;
        }
        batchBill = bb;
        Long batchBillId = bb.getId();

        batchBill = billFacade.find(batchBillId);
        String jpql;
        Map m = new HashMap();
        jpql = "select b "
                + " from Bill b"
                + " where b.backwardReferenceBill.id=:id";
        m.put("id", batchBillId);
        bills = getFacade().findByJpql(jpql, m);
        payments = billService.fetchBillPayments(batchBill);
        for (Bill b : bills) {
            getBillBean().checkBillItemFeesInitiated(b);
        }
        duplicatePrint = true;
        return "/opd/opd_batch_bill_print?faces-redirect=true";
    }

    /**
     *
     * Getters & Setters
     *
     */
    public BillType getBillType() {
        return billType;
    }

    public void setBillType(BillType billType) {
        this.billType = billType;
    }

    public double getCashRemain() {
        return cashRemain;
    }

    public void setCashRemain(double cashRemain) {
        this.cashRemain = cashRemain;
    }

    public String toAddNewCollectingCentre() {
        return "/admin/institutions/collecting_centre";
    }

//    public List<Bill> validBillsOfBatchBill(Bill batchBill) {
//        String j = "Select b from Bill b where b.backwardReferenceBill=:bb and b.cancelled=false";
//        Map m = new HashMap();
//        m.put("bb", batchBill);
//        return billFacade.findByJpql(j, m);
//    }
    public List<Bill> getSelectedBills() {
        return selectedBills;
    }

    public void setSelectedBills(List<Bill> selectedBills) {
        this.selectedBills = selectedBills;
    }

//    public void calculateSelectedBillTotals() {
//        BillListWithTotals bt = billEjb.calculateBillTotals(selectedBills);
//        grosTotal = bt.getGrossTotal();
//        netTotal = bt.getNetTotal();
//        discount = bt.getDiscount();
//        vat = bt.getVat();
//        netPlusVat = vat + netTotal;
//    }
    public void clear() {
        opdBill = new BilledBill();
        opdPaymentCredit = 0.0;
        comment = null;
        indication = null;
        searchController.createTableByKeywordToPayBills();
    }

//    public void clearPharmacy() {
//        opdBill = new BilledBill();
//        opdPaymentCredit = 0.0;
//        comment = null;
//        searchController.createTablePharmacyCreditToPayBills();
//    }
//    public void saveBillOPDCredit() {
//
//        BilledBill temp = new BilledBill();
//
//        if (opdPaymentCredit == 0) {
//            JsfUtil.addErrorMessage("Please Select Correct Paid Amount");
//            return;
//        }
//        if (opdPaymentCredit > opdBill.getBalance()) {
//            JsfUtil.addErrorMessage("Please Enter Correct Paid Amount");
//            return;
//        }
//
//        temp.setReferenceBill(opdBill);
//        temp.setTotal(opdPaymentCredit);
//        temp.setPaidAmount(opdPaymentCredit);
//        temp.setNetTotal(opdPaymentCredit);
//
//        temp.setDeptId(getBillNumberGenerator().departmentBillNumberGenerator(getSessionController().getDepartment(), getSessionController().getDepartment(), BillType.CashRecieveBill, BillClassType.BilledBill));
//        temp.setInsId(getBillNumberGenerator().institutionBillNumberGenerator(getSessionController().getInstitution(), getSessionController().getDepartment(), BillType.CashRecieveBill, BillClassType.BilledBill, BillNumberSuffix.NONE));
//        temp.setBillType(BillType.CashRecieveBill);
//
//        temp.setDepartment(getSessionController().getLoggedUser().getDepartment());
//        temp.setInstitution(getSessionController().getLoggedUser().getDepartment().getInstitution());
//
//        temp.setFromDepartment(getSessionController().getLoggedUser().getDepartment());
//        temp.setFromInstitution(getSessionController().getLoggedUser().getDepartment().getInstitution());
//
//        temp.setToDepartment(getSessionController().getLoggedUser().getDepartment());
//
//        temp.setComments(comment);
//
//        getBillBean().setPaymentMethodData(temp, paymentMethod, getPaymentMethodData());
//
//        temp.setBillDate(new Date());
//        temp.setBillTime(new Date());
//        temp.setPaymentMethod(paymentMethod);
//        temp.setCreatedAt(new Date());
//        temp.setCreater(getSessionController().getLoggedUser());
//        getFacade().create(temp);
//        //create bill fee payments
//        //create bill fee payments
//        //create bill fee payments
//        //create bill fee payments
//        reminingCashPaid = opdPaymentCredit;
//
//        Payment p = createPayment(temp, paymentMethod);
//
//        String sql = "Select bi From BillItem bi where bi.retired=false and bi.bill.id=" + opdBill.getId();
//        List<BillItem> billItems = getBillItemFacade().findByJpql(sql);
//
//        for (BillItem bi : billItems) {
//            sql = "Select bf From BillFee bf where bf.retired=false and bf.billItem.id=" + bi.getId();
//
//            List<BillFee> billFees = getBillFeeFacade().findByJpql(sql);
//
//            calculateBillfeePayments(billFees, p);
//        }
//        opdBill.setBalance(opdBill.getBalance() - opdPaymentCredit);
//        opdBill.setCashPaid(calBillPaidValue(opdBill));
//        opdBill.setNetTotal(calBillPaidValue(opdBill));
//        getBillFacade().edit(opdBill);
//
//        JsfUtil.addSuccessMessage("Paid");
//        opdBill = temp;
//    }
//    public void saveBillPharmacyCredit() {
//
//        BilledBill temp = new BilledBill();
//
//        if (opdPaymentCredit == 0) {
//            JsfUtil.addErrorMessage("Please Select Correct Paid Amount");
//            return;
//        }
//        if (opdPaymentCredit > (opdBill.getNetTotal() - opdBill.getPaidAmount())) {
//            JsfUtil.addErrorMessage("Please Enter Correct Paid Amount");
//            return;
//        }
//
//        temp.setReferenceBill(opdBill);
//        temp.setTotal(opdPaymentCredit);
//        temp.setPaidAmount(opdPaymentCredit);
//        temp.setNetTotal(opdPaymentCredit);
//        opdBill.setPaidAmount(opdPaymentCredit + opdBill.getPaidAmount());
//        getBillFacade().edit(opdBill);
//
//        temp.setDeptId(getBillNumberGenerator().departmentBillNumberGenerator(getSessionController().getDepartment(), getSessionController().getDepartment(), BillType.CashRecieveBill, BillClassType.BilledBill));
//        temp.setInsId(getBillNumberGenerator().institutionBillNumberGenerator(getSessionController().getInstitution(), getSessionController().getDepartment(), BillType.CashRecieveBill, BillClassType.BilledBill, BillNumberSuffix.NONE));
//        temp.setBillType(BillType.CashRecieveBill);
//
//        temp.setDepartment(getSessionController().getLoggedUser().getDepartment());
//        temp.setInstitution(getSessionController().getLoggedUser().getDepartment().getInstitution());
//
//        temp.setFromDepartment(getSessionController().getLoggedUser().getDepartment());
//        temp.setFromInstitution(getSessionController().getLoggedUser().getDepartment().getInstitution());
//
//        temp.setToDepartment(getSessionController().getLoggedUser().getDepartment());
//
//        temp.setComments(comment);
//
//        getBillBean().setPaymentMethodData(temp, paymentMethod, getPaymentMethodData());
//
//        temp.setBillDate(new Date());
//        temp.setBillTime(new Date());
//        temp.setPaymentMethod(paymentMethod);
//        temp.setCreatedAt(new Date());
//        temp.setCreater(getSessionController().getLoggedUser());
//        getFacade().create(temp);
//
//        JsfUtil.addSuccessMessage("Paid");
//        opdBill = temp;
//
//    }
    public BillNumberGenerator getBillNumberGenerator() {
        return billNumberGenerator;
    }

    public StaffService getStaffBean() {
        return staffBean;
    }

    public void searchPatientListener() {
        //   createPaymentSchemeItems();
        calTotals();
    }

    public Institution getReferredByInstitution() {
        return referredByInstitution;
    }

    public void setReferredByInstitution(Institution referredByInstitution) {
        this.referredByInstitution = referredByInstitution;
    }

//    public int getRecurseCount() {
//        return recurseCount;
//    }
//
//    public void setRecurseCount(int recurseCount) {
//        this.recurseCount = recurseCount;
//    }
    public boolean findByFilter(String property, String value) {
        if (property == null || value == null || !property.matches("^[A-Za-z][A-Za-z0-9_.]*$")) {
            return false;
        }
        String sql = "Select b From Bill b where b.retired=false and (b." + property + ") like :q";
        Map<String, Object> qm = new HashMap<>();
        qm.put("q", "%" + value.toUpperCase() + " %");
        Bill b = getBillFacade().findFirstByJpql(sql, qm);
        //System.err.println("SQL " + sql);
        //System.err.println("Bill " + b);
        if (b != null) {
            return true;
        } else {
            return false;
        }
    }

    public void feeChangeListener(BillFee bf) {
        if (bf.getFeeGrossValue() == null) {
            bf.setFeeGrossValue(0.0);
//            return;
        }

        if (configOptionApplicationController.getBooleanValueByKey("Disable increasing the fee value in OPD Billing", false)) {
            if (bf.getFeeValue() < bf.getFeeGrossValue()) {
                JsfUtil.addErrorMessage("Increasing the fee value is not allowed.");
                bf.setFeeGrossValue(bf.getFeeValue());
                return;
            }
        }
        if (configOptionApplicationController.getBooleanValueByKey("Disable decreasing the fee value in OPD Billing", false)) {

            if (bf.getFeeValue() > bf.getFeeGrossValue()) {
                bf.setFeeGrossValue(bf.getFeeValue());
                JsfUtil.addErrorMessage("Decreasing the fee value is not allowed.");
                return;
            }
        }
        lstBillItems = null;
        getLstBillItems();
        bf.setTmpChangedValue(bf.getFeeGrossValue());
        calTotals();
        JsfUtil.addSuccessMessage("Fee Changed Successfully");
    }

    public void qtyChangeListener(BillEntry be) {
        if (be == null || be.getBillItem() == null || be.getBillItem().getItem() == null) {
            return;
        }
        BillItem bi = be.getBillItem();
        Double qty = bi.getQty();
        if (qty == null) {
            JsfUtil.addErrorMessage("Quantity cannot be empty.");
            return;
        }
        if (qty < 0) {
            bi.setQty(null);
            JsfUtil.addErrorMessage("Quantity cannot be negative. Please enter a positive value.");
            return;
        }
        if (qty % 1 != 0) {
            JsfUtil.addErrorMessage("Quantity cannot be a decimal value. Please enter a whole number.");
            return;
        }
        bi.setNetValue(bi.getRate() * qty);
        if (bi.getItem().isVatable()) {
            bi.setVat(bi.getNetValue() * bi.getItem().getVatPercentage() / 100);
        } else {
            bi.setVat(0.0);
        }
        bi.setVatPlusNetValue(bi.getNetValue() + bi.getVat());
        calTotals();
        if (qty == 0.0) {
            JsfUtil.addErrorMessage("Quantity is zero. Total fee has been set to 0.");
        } else {
            JsfUtil.addSuccessMessage("Quantity updated.");
        }
    }

    public void baseRateChangeListener(BillFee bf) {
        if (bf == null) {
            return;
        }
        if (bf.getTmpChangedValue() == null || bf.getTmpChangedValue() < 0) {
            JsfUtil.addErrorMessage("Invalid rate value.");
            return;
        }
        lstBillItems = null;
        getLstBillItems();
        calTotals();
        JsfUtil.addSuccessMessage("Base rate updated.");
    }

    public void changeBillDoctorByFee(BillFee bf) {
        if (bf == null) {
            return;
        }
        if (bf.getStaff() == null) {
            return;
        }
        getCurrentlyWorkingStaff().add(bf.getStaff());
        selectedCurrentlyWorkingStaff = bf.getStaff();
    }

    public void changeBillDoctorByReferral() {
        if (referredBy == null) {
            JsfUtil.addErrorMessage("No referring doctor");
            return;
        }
        getCurrentlyWorkingStaff().add(referredBy);
        selectedCurrentlyWorkingStaff = referredBy;
    }

    public String getStrTenderedValue() {
        return strTenderedValue;
    }

    public void setStrTenderedValue(String strTenderedValue) {

        this.strTenderedValue = strTenderedValue;
        try {
            cashPaid = Double.parseDouble(strTenderedValue);
        } catch (NumberFormatException e) {
        }
    }

    @Override
    public void toggalePatientEditable() {
        patientDetailsEditable = !patientDetailsEditable;
    }

    public Title[] getTitle() {
        return Title.values();
    }

    public Sex[] getSex() {
        return Sex.values();
    }

//    public List<Bill> completeOpdCreditBill(String qry) {
//        List<Bill> a = null;
//        String sql;
//        HashMap hash = new HashMap();
//        if (qry != null) {
//            sql = "select c from BilledBill c "
//                    + " where abs(c.netTotal)-abs(c.paidAmount)>:val "
//                    + " and c.billType= :btp "
//                    + " and c.paymentMethod= :pm "
//                    + " and c.cancelledBill is null "
//                    + " and c.refundedBill is null "
//                    + " and c.retired=false "
//                    + " and ((c.insId) like :q or"
//                    + " (c.patient.person.name) like :q "
//                    + " or (c.creditCompany.name) like :q ) "
//                    + " order by c.creditCompany.name";
//            hash.put("btp", BillType.OpdBill);
//            hash.put("pm", PaymentMethod.Credit);
//            hash.put("val", 0.1);
//            hash.put("q", "%" + qry.toUpperCase() + "%");
//            a = getFacade().findByJpql(sql, hash);
//        }
//        if (a == null) {
//            a = new ArrayList<>();
//        }
//        return a;
//    }
//    public List<Bill> completePharmacyCreditBill(String qry) {
//        List<Bill> a = null;
//        String sql;
//        HashMap hash = new HashMap();
//        if (qry != null) {
//            sql = "select b from BilledBill b "
//                    + " where (abs(b.netTotal)-abs(b.paidAmount))>:val "
//                    + " and b.billType in :btps "
//                    + " and b.paymentMethod= :pm "
//                    + " and b.institution=:ins "
//                    //                    + " and b.department=:dep "
//                    + " and b.retired=false "
//                    + " and b.refunded=false "
//                    + " and b.cancelled=false "
//                    + " and b.toStaff is null "
//                    + " and ( (b.insId) like :q or "
//                    + " (b.deptId) like :q or "
//                    + " (b.toInstitution.name) like :q ) "
//                    + " order by b.deptId ";
//            hash.put("btps", Arrays.asList(new BillType[]{BillType.PharmacyWholeSale, BillType.PharmacySale}));
//            hash.put("pm", PaymentMethod.Credit);
//            hash.put("val", 0.1);
//            hash.put("q", "%" + qry.toUpperCase() + "%");
//            hash.put("ins", getSessionController().getInstitution());
////            hash.put("dep", getSessionController().getDepartment());
//            a = getFacade().findByJpql(sql, hash);
//        }
//        if (a == null) {
//            a = new ArrayList<>();
//        }
//        return a;
//    }
//    public List<Bill> completeBillFromDealor(String qry) {
//        List<Bill> a = null;
//        String sql;
//        HashMap hash = new HashMap();
//        BillType[] billTypesArrayBilled = {BillType.PharmacyGrnBill, BillType.PharmacyPurchaseBill, BillType.StoreGrnBill, BillType.StorePurchase};
//        List<BillType> billTypesListBilled = Arrays.asList(billTypesArrayBilled);
//        if (qry != null) {
//            sql = "select c from BilledBill c "
//                    + "where  abs(c.netTotal)-abs(c.paidAmount)>:val "
//                    + " and c.billType in :bts "
//                    + " and c.createdAt is not null "
//                    + " and c.deptId is not null "
//                    + " and c.cancelledBill is null "
//                    + " and c.retired=false "
//                    + " and c.paymentMethod=:pm  "
//                    + " and (((c.deptId) like :q ) "
//                    + " or ((c.fromInstitution.name)  like :q ))"
//                    + " order by c.fromInstitution.name";
//            hash.put("bts", billTypesListBilled);
//            hash.put("pm", PaymentMethod.Credit);
//            hash.put("val", 0.1);
//            hash.put("q", "%" + qry.toUpperCase() + "%");
//            //     hash.put("pm", PaymentMethod.Credit);
//            a = getFacade().findByJpql(sql, hash, 20);
//        }
//        if (a == null) {
//            a = new ArrayList<>();
//        }
//        return a;
//    }
//    public List<Bill> completeBillFromDealorStore(String qry) {
//        List<Bill> a = null;
//        String sql;
//        HashMap hash = new HashMap();
//        if (qry != null) {
//            sql = "select c from BilledBill c "
//                    + "where  abs(c.netTotal)-abs(c.paidAmount)>:val "
//                    + " and (c.billType= :btp1 or c.billType= :btp2  )"
//                    + " and c.createdAt is not null "
//                    + " and c.deptId is not null "
//                    + " and c.cancelledBill is null "
//                    + " and c.retired=false "
//                    + " and c.paymentMethod=:pm  "
//                    + " and c.fromInstitution.institutionType=:insTp  "
//                    + " and (((c.deptId) like :q ) "
//                    + " or ((c.fromInstitution.name)  like :q ))"
//                    + " order by c.fromInstitution.name";
//            hash.put("btp1", BillType.PharmacyGrnBill);
//            hash.put("btp2", BillType.PharmacyPurchaseBill);
//            hash.put("pm", PaymentMethod.Credit);
//            hash.put("insTp", InstitutionType.StoreDealor);
//            hash.put("val", 0.1);
//            hash.put("q", "%" + qry.toUpperCase() + "%");
//            //     hash.put("pm", PaymentMethod.Credit);
//            a = getFacade().findByJpql(sql, hash, 10);
//        }
//        if (a == null) {
//            a = new ArrayList<>();
//        }
//        return a;
//    }
//    public List<Bill> completeSurgeryBills(String qry) {
//
//        String sql;
//        Map temMap = new HashMap();
//        sql = "select b from BilledBill b "
//                + " where b.billType = :billType "
//                + " and b.cancelled=false "
//                + " and b.retired=false "
//                + " and b.patientEncounter.discharged=false ";
//
//        sql += " and  (((b.patientEncounter.patient.person.name) like :q )";
//        sql += " or  ((b.patientEncounter.bhtNo) like :q )";
//        sql += " or  ((b.insId) like :q )";
//        sql += " or  ((b.procedure.item.name) like :q ))";
//        sql += " order by b.insId desc  ";
//
//        temMap.put("billType", BillType.SurgeryBill);
//        temMap.put("q", "%" + qry.toUpperCase() + "%");
//        List<Bill> tmps = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP, 20);
//
//        return tmps;
//    }
//    public List<Bill> getDealorBills(Institution institution, List<BillType> billTypes) {
//        String sql;
//        HashMap hash = new HashMap();
//
//        sql = "select c from BilledBill c where "
//                + " abs(c.netTotal)-abs(c.paidAmount)>:val"
//                + " and c.billType in :bts"
//                + " and c.createdAt is not null "
//                + " and c.deptId is not null "
//                + " and c.cancelled=false"
//                + " and c.retired=false"
//                + " and c.paymentMethod=:pm  "
//                + " and c.fromInstitution=:ins "
//                + " order by c.id ";
//        hash.put("bts", billTypes);
//        hash.put("pm", PaymentMethod.Credit);
//        hash.put("val", 0.1);
//        hash.put("ins", institution);
//        //     hash.put("pm", PaymentMethod.Credit);
//        List<Bill> bill = getFacade().findByJpql(sql, hash);
//
//        if (bill == null) {
//            bill = new ArrayList<>();
//        }
//
//        return bill;
//    }
    public List<Bill> getCreditBills(Institution institution) {
        String sql;
        HashMap hash = new HashMap();

        sql = "select c from BilledBill c  where"
                + " abs(c.netTotal)-abs(c.paidAmount)>:val "
                + " and c.billType= :btp"
                + " and c.createdAt is not null "
                + " and c.deptId is not null "
                + " and c.cancelled=false"
                + " and c.retired=false"
                + " and c.paymentMethod=:pm  "
                + " and c.creditCompany=:ins "
                + " order by c.id ";
        hash.put("btp", BillType.OpdBill);
        hash.put("pm", PaymentMethod.Credit);
        hash.put("val", 0.1);
        hash.put("ins", institution);
        //     hash.put("pm", PaymentMethod.Credit);
        List<Bill> bill = getFacade().findByJpql(sql, hash);

        if (bill == null) {
            bill = new ArrayList<>();
        }

        return bill;
    }

    public List<Bill> getCreditBillsPharmacy(Institution institution) {
        String sql;
        HashMap hash = new HashMap();

        sql = "select b from BilledBill b  where"
                + " (abs(b.netTotal)-(coalesce(b.refundAmount,0)+abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))>:val "
                + " and b.billType in :btps"
                + " and b.createdAt is not null "
                + " and b.deptId is not null "
                + " and b.cancelled=false"
                + " and b.retired=false"
                + " and b.paymentMethod=:pm  "
                + " and b.toInstitution=:company "
                + " and b.institution=:ins "
                //                + " and b.department=:dep "
                + " order by b.id ";
        hash.put("btps", Arrays.asList(new BillType[]{BillType.PharmacyWholeSale, BillType.PharmacySale}));
        hash.put("pm", PaymentMethod.Credit);
        hash.put("val", 0.1);
        hash.put("company", institution);
        hash.put("ins", getSessionController().getInstitution());
//        hash.put("dep", getSessionController().getDepartment());
        //     hash.put("pm", PaymentMethod.Credit);
        List<Bill> bill = getFacade().findByJpql(sql, hash);

        if (bill == null) {
            bill = new ArrayList<>();
        }

        return bill;
    }

    public List<Bill> getCreditBills(Institution institution, Date fd, Date td) {
        String sql;
        HashMap m = new HashMap();

        sql = "select c from BilledBill c  where"
                + " abs(c.netTotal)-abs(c.paidAmount)>:val "
                + " and c.billType= :btp"
                + " and c.createdAt between :fd and :td "
                + " and c.deptId is not null "
                + " and c.cancelled=false"
                + " and c.retired=false"
                + " and c.paymentMethod=:pm  "
                + " and c.creditCompany=:ins "
                + " order by c.id ";
        m.put("btp", BillType.OpdBill);
        m.put("pm", PaymentMethod.Credit);
        m.put("val", 0.1);
        m.put("ins", institution);
        m.put("fd", fd);
        m.put("td", td);
        List<Bill> bill = getFacade().findByJpql(sql, m, TemporalType.TIMESTAMP);

        if (bill == null) {
            bill = new ArrayList<>();
        }
        return bill;
    }

    public List<Bill> getBills(Date fromDate, Date toDate, BillType billType1, BillType billType2, Institution institution) {
        String sql;
        HashMap hm = new HashMap();
        sql = "Select b From Bill b where"
                + "  b.retired=false"
                + "  and b.createdAt between :frm and :to"
                + " and (b.fromInstitution=:ins "
                + " or b.toInstitution=:ins) "
                + " and (b.billType=:tp1"
                + " or b.billType=:tp2)";
        hm.put("frm", fromDate);
        hm.put("to", toDate);
        hm.put("ins", institution);
        hm.put("tp1", billType1);
        hm.put("tp2", billType2);
        return getBillFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    public void getOpdBills() {
        Date startTime = new Date();

        BillType[] billTypes = {BillType.OpdBill};
        BillListWithTotals r = billEjb.findBillsAndTotals(fromDate, toDate, billTypes, null, department, institution, null);
        if (r == null) {
            r = new BillListWithTotals();
            bills = r.getBills();
            netTotal = r.getNetTotal();
            discount = r.getDiscount();
            grosTotal = r.getGrossTotal();
            vat = r.getVat();
            return;
        }
        if (r.getBills() != null) {
            bills = r.getBills();
        }
        if (r.getNetTotal() != null) {
            netTotal = r.getNetTotal();
        }
        if (r.getDiscount() != null) {
            discount = r.getDiscount();
        }
        if (r.getVat() != null) {
            vat = r.getVat();
        }
        if (r.getGrossTotal() != null) {
            grosTotal = r.getGrossTotal();
        }

    }

    public void onLineSettleBills() {
        Date startTime = new Date();

        BillType[] billTypes = {BillType.OpdBill, billType.InwardPaymentBill};
        PaymentMethod[] paymentMethods = {PaymentMethod.OnlineSettlement};
        BillListWithTotals r = billEjb.findBillsAndTotals(fromDate, toDate, billTypes, null, department, institution, paymentMethods);
        if (r == null) {
            r = new BillListWithTotals();
            bills = r.getBills();
            netTotal = r.getNetTotal();
            discount = r.getDiscount();
            grosTotal = r.getGrossTotal();
            vat = r.getVat();
            return;
        }
        if (r.getBills() != null) {
            bills = r.getBills();
        }
        if (r.getNetTotal() != null) {
            netTotal = r.getNetTotal();
        }
        if (r.getDiscount() != null) {
            discount = r.getDiscount();
        }
        if (r.getVat() != null) {
            vat = r.getVat();
        }
        if (r.getGrossTotal() != null) {
            grosTotal = r.getGrossTotal();
        }

    }

    public void getPharmacySaleBills() {
        Date startTime = new Date();

        BillType[] billTypes;
        if (billType == null) {
            billTypes = new BillType[]{BillType.PharmacySale, BillType.PharmacyWholeSale};
        } else {
            billTypes = new BillType[]{billType};
        }

        BillListWithTotals r = null;

        if (paymentMethod == null) {
            r = billEjb.findBillsAndTotals(fromDate, toDate, billTypes, null, department, institution, null);
        } else {
            PaymentMethod[] pms = new PaymentMethod[]{
                paymentMethod,};
            r = billEjb.findBillsAndTotals(fromDate, toDate, billTypes, null, department, institution, pms);
        }

        if (r == null) {
            r = new BillListWithTotals();
            bills = r.getBills();
            netTotal = r.getNetTotal();
            discount = r.getDiscount();
            vat = r.getVat();
            grosTotal = r.getGrossTotal();
            return;
        }
        if (r.getBills() != null) {
            bills = r.getBills();
        }
        if (r.getNetTotal() != null) {
            netTotal = r.getNetTotal();
        }
        if (r.getDiscount() != null) {
            discount = r.getDiscount();
        }
        if (r.getVat() != null) {
            vat = r.getVat();
        }
        if (r.getGrossTotal() != null) {
            grosTotal = r.getGrossTotal();
        }

    }

    public Double getGrosTotal() {
        return grosTotal;
    }

    public void setGrosTotal(Double grosTotal) {
        this.grosTotal = grosTotal;
    }

    public void getPharamacyWholeSaleCreditBills() {
        Date startTime = new Date();

        BillType[] billTypes = {BillType.PharmacyWholeSale};
        PaymentMethod[] paymentMethods = {PaymentMethod.Credit};
        BillListWithTotals r = billEjb.findBillsAndTotals(fromDate, toDate, billTypes, null, department, institution, paymentMethods);
        bills = r.getBills();
        netTotal = r.getNetTotal();
        discount = r.getDiscount();
        grosTotal = r.getGrossTotal();
        vat = r.getVat();

    }

    public void getPharmacyBills() {
        Date startTime = new Date();

        BillType[] billTypes = {BillType.PharmacySale};
        BillListWithTotals r = billEjb.findBillsAndTotals(fromDate, toDate, billTypes, null, department, institution, null);
        bills = r.getBills();
        netTotal = r.getNetTotal();
        discount = r.getDiscount();
        grosTotal = r.getGrossTotal();
        vat = r.getVat();

    }

    public void getPharmacyBillsBilled() {
        Date startTime = new Date();

        BillType[] billTypes = {BillType.PharmacyPre};
        BillListWithTotals r = billEjb.findBillsAndTotals(fromDate, toDate, billTypes, null, department, institution, null);
        bills = r.getBills();
        netTotal = r.getNetTotal();
        discount = r.getDiscount();
        grosTotal = r.getGrossTotal();
        vat = r.getVat();

    }

    public void getPharmacyWholeBills() {
        Date startTime = new Date();

        BillType[] billTypes = {BillType.PharmacySale};
        BillListWithTotals r = billEjb.findBillsAndTotals(fromDate, toDate, billTypes, null, department, institution, null);
        bills = r.getBills();
        netTotal = r.getNetTotal();
        discount = r.getDiscount();
        grosTotal = r.getGrossTotal();
        vat = r.getVat();

    }

    public BillEjb getBillEjb() {
        return billEjb;
    }

    public void setBillEjb(BillEjb billEjb) {
        this.billEjb = billEjb;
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
            toDate = CommonFunctions.getEndOfDay(new Date());
        }
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public Category getCategory() {
        return category;
    }

    public void setCategory(Category category) {
        this.category = category;
    }

    public SearchController getSearchController() {
        return searchController;
    }

    public void setSearchController(SearchController searchController) {
        this.searchController = searchController;
    }

    public MembershipSchemeController getMembershipSchemeController() {
        return membershipSchemeController;
    }

    public void setMembershipSchemeController(MembershipSchemeController membershipSchemeController) {
        this.membershipSchemeController = membershipSchemeController;
    }

    public Date getSessionDate() {
        if (sessionDate == null) {
            sessionDate = Calendar.getInstance().getTime();
        }
        return sessionDate;
    }

    public void setSessionDate(Date sessionDate) {
        this.sessionDate = sessionDate;
    }

    /**
     * The patient record decides: a foreign patient is marked, a local one is
     * not. The bean field is used only while no patient is selected.
     */
    public boolean isForeigner() {
        if (patient != null && patient.getPerson() != null) {
            return patient.getPerson().isForeigner();
        }
        return foreigner;
    }

    public void setForeigner(boolean foreigner) {
        this.foreigner = foreigner;
    }

    public List<Bill> getBills() {
        if (bills == null) {
            bills = new ArrayList<>();
        }
        return bills;
    }

    public void setBills(List<Bill> bills) {
        this.bills = bills;
    }

    public String changeTextCases(String nm, String tc) {
        if (tc == null) {
            return nm;
        }
        switch (tc.toUpperCase()) {
            case "UPPERCASE":
                return nm.toUpperCase();
            case "LOWERCASE":
                return nm.toLowerCase();
            case "CAPITALIZE":
                return capitalizeFirstLetter(nm);
            default:
                return nm;
        }
    }

    public String capitalizeFirstLetter(String str) {
        if (str == null || str.isEmpty()) {
            return str;
        }

        StringBuilder result = new StringBuilder();
        String[] words = str.split("\\s");
        for (String word : words) {
            if (!word.isEmpty()) {
                result.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1)).append(" ");
            }
        }
        return result.toString().trim();
    }

    public void savePatient(Patient p) {
        setPatient(p);
        savePatient();
    }

    static final String PATIENT_RETIRED_MESSAGE = "This patient was merged into another patient or is retired. Select the patient again.";

    /**
     * Reads the retired flag of the patient from the database, not from the
     * session copy. A patient without an id is new and is never retired.
     * A query failure propagates, so the caller decides how to fail.
     */
    static boolean isPatientRetiredInDb(PatientFacade facade, Patient patient) {
        if (patient == null || patient.getId() == null) {
            return false;
        }
        Map<String, Object> m = new HashMap<>();
        m.put("id", patient.getId());
        return facade.findLongByJpqlStrict("select count(p) from Patient p where p.id=:id and p.retired=true", m) > 0;
    }

    /** Same check for the write steps: logs and answers true when the write must be skipped. */
    private boolean skipPatientWriteWhenRetiredInDb(String step) {
        return skipPatientWriteWhenRetiredInDb(step, false);
    }

    /**
     * failClosed true: a failed check also answers true (stop). Use it where the
     * caller can still abort the settle. failClosed false: a failed check answers
     * false (write as before). Use it only after the bill is saved, where an abort
     * is impossible.
     */
    private boolean skipPatientWriteWhenRetiredInDb(String step, boolean failClosed) {
        try {
            if (isPatientRetiredInDb(getPatientFacade(), getPatient())) {
                java.util.logging.Logger.getLogger(getClass().getName()).log(java.util.logging.Level.WARNING,
                        "Patient write skipped, the patient is retired in the database. Step: {0}, patient id {1}",
                        new Object[]{step, getPatient().getId()});
                return true;
            }
        } catch (RuntimeException e) {
            java.util.logging.Logger.getLogger(getClass().getName()).log(java.util.logging.Level.WARNING,
                    "Patient retired check failed at step " + step, e);
            return failClosed;
        }
        return false;
    }

    /** Returns false when the settle must stop: the patient is retired in the database, or the check failed. */
    boolean savePatient() {
        if (getPatient().getId() == null) {
            // New patient
            if (getPatient().getPerson().getName() != null) {
                String updatedPatientName;
                updatedPatientName = changeTextCases(getPatient().getPerson().getName(), getSessionController().getApplicationPreference().getChangeTextCasesPatientName());
                getPatient().getPerson().setName(updatedPatientName);
            }

            // Generate PHN upfront
            if (getPatient().getPhn() == null || getPatient().getPhn().trim().equals("")) {
                getPatient().setPhn(applicationController.createNewPersonalHealthNumber(getSessionController().getInstitution()));
            }

            getPatient().setCreatedInstitution(getSessionController().getInstitution());
            getPatient().setCreater(getSessionController().getLoggedUser());
            getPatient().setCreatedAt(new Date());
            getPatient().setHasAnAccount(false);
            getPatient().setCreditLimit(0.0);

            if (getPatient().getPerson().getId() != null) {
                getPersonFacade().edit(getPatient().getPerson());
            } else {
                getPatient().getPerson().setCreater(getSessionController().getLoggedUser());
                getPatient().getPerson().setCreatedAt(new Date());
                // Do NOT persist the Person here. Patient.person is cascade = ALL, so the
                // createAndFlush below saves it in the same transaction. Persisting it here
                // runs in its own transaction and detaches it, and the cascade then inserts
                // a second, unreferenced PERSON row (#23887).
            }

            // Save Patient with immediate flush (flushes both Person and Patient)
            getPatientFacade().createAndFlush(getPatient());

        } else {
            // Existing patient
            // Do not write a patient that was merged or retired after it was selected
            if (skipPatientWriteWhenRetiredInDb("savePatient", true)) {
                return false;
            }
            // Save Person first (no flush yet)
            if (getPatient().getPerson().getId() != null) {
                getPersonFacade().edit(getPatient().getPerson());
            } else {
                getPatient().getPerson().setCreater(getSessionController().getLoggedUser());
                getPatient().getPerson().setCreatedAt(new Date());
                getPersonFacade().create(getPatient().getPerson());
            }

            // Save Patient with immediate flush (THIS WAS MISSING!)
            getPatientFacade().editAndFlush(getPatient());
        }
        return true;
    }

    public void sendSmsOnOpdBillSettling(UserPreference ap, String smsMessage) {
        Sms s = new Sms();
        s.setPending(false);
        s.setBill(batchBill);
        s.setCreatedAt(new Date());
        s.setCreater(sessionController.getLoggedUser());
        s.setDepartment(sessionController.getLoggedUser().getDepartment());
        s.setInstitution(sessionController.getLoggedUser().getInstitution());
        if (getPatient().getPatientPhoneNumber() != null) {
            s.setReceipientNumber(getPatient().getPatientPhoneNumber().toString());
        } else {
            s.setReceipientNumber(getPatient().getPerson().getSmsNumber());
        }
        String messageBody = smsMessage;
        s.setSendingMessage(messageBody);
        s.setSmsType(MessageType.OpdBillSettle);
        getSmsFacade().create(s);

        Boolean sent = smsManagerEjb.sendSms(s);
        if (sent) {
            JsfUtil.addSuccessMessage("Sms send");
        } else {
            JsfUtil.addErrorMessage("Sending SMS Failed.");
        }
    }

    public void sendSmsOnOpdBillSettling(String smsMessage) {
        Sms s = new Sms();
        s.setPending(false);
        s.setBill(batchBill);
        s.setCreatedAt(new Date());
        s.setCreater(sessionController.getLoggedUser());
        s.setDepartment(sessionController.getLoggedUser().getDepartment());
        s.setInstitution(sessionController.getLoggedUser().getInstitution());
        if (getPatient().getPatientPhoneNumber() != null) {
            s.setReceipientNumber(getPatient().getPatientPhoneNumber().toString());
        } else {
            s.setReceipientNumber(getPatient().getPerson().getSmsNumber());
        }
        String messageBody = smsMessage;
        s.setSendingMessage(messageBody);
        s.setSmsType(MessageType.OpdBillSettle);
        getSmsFacade().create(s);

        Boolean sent = smsManagerEjb.sendSms(s);
        if (sent) {
            JsfUtil.addSuccessMessage("Sms send");
        } else {
            JsfUtil.addErrorMessage("Sending SMS Failed.");
        }
    }

//    public boolean createMultipleBillsFromOrderListOld() {
//        bills = new ArrayList<>();
//        Set<Department> billDepts = new HashSet<>();
//        for (BillEntry e : lstBillEntries) {
//            billDepts.add(e.getBillItem().getItem().getDepartment());
//            // Category is available as Category c=e.getBillItem().getItem().getCategory();
//        }
//
//        for (Department d : billDepts) {
//            Bill myBill = new BilledBill();
//            myBill = saveBill(d, myBill);
//            if (myBill == null) {
//                return false;
//            }
//            List<BillEntry> tmp = new ArrayList<>();
//            for (BillEntry e : lstBillEntries) {
//                if (Objects.equals(e.getBillItem().getItem().getDepartment().getId(), d.getId())) {
//                    BillItem bi = getBillBean().saveBillItem(myBill, e, getSessionController().getLoggedUser());
//                    myBill.getBillItems().add(bi);
//                    tmp.add(e);
//                }
//            }
//            if (getSessionController().getApplicationPreference().isPartialPaymentOfOpdBillsAllowed()) {
//                myBill.setCashPaid(cashPaid);
//            }
//            getBillFacade().edit(myBill);
//            getBillBean().calculateBillItemsForOpdBill(myBill, tmp, getBillFeeBundleEntrys());
//            createPaymentsForBills(myBill, tmp);
//            getBillBean().checkBillItemFeesInitiated(myBill);
//            getBills().add(myBill);
//        }
//
//        return true;
//    }
    public boolean createMultipleBillsFromOrderList() {
        bills = new ArrayList<>();
        OpdBillingStrategy strategy = sessionController.getDepartmentPreference().getOpdBillingStrategy();
        if (strategy == OpdBillingStrategy.ONE_BILL_PER_DEPARTMENT) {
            // Process bills by each department
            return processBillsByDepartment();
        } else if (strategy == OpdBillingStrategy.ONE_BILL_PER_DEPARTMENT_AND_CATEGORY) {
            // Process bills by each department and each category
            return processBillsByDepartmentAndCategory();
        }

        return false; // Fallback case, should not reach here.
    }

    static boolean isPersistedBillItem(BillItem bi) {
        return bi != null && bi.getId() != null;
    }

    private void retirePartialBillOnSettlementFailure(Bill bill, List<BillItem> persistedItems) {
        if (bill == null) {
            return;
        }
        for (BillItem bi : persistedItems) {
            if (isPersistedBillItem(bi) && !bi.isRetired()) {
                bi.setRetired(true);
                bi.setRetiredAt(new Date());
                getBillItemFacade().edit(bi);
            }
        }
        if (bill.getId() != null && !bill.isRetired()) {
            bill.setRetired(true);
            bill.setRetiredAt(new Date());
            getBillFacade().edit(bill);
        }
    }

    // A multi-bill settle that fails part-way must also retire the bills already completed for earlier
    // departments/categories; otherwise their persisted items block the retry the error message asks for.
    private void retireAllPartialBillsOnSettlementFailure(Bill failedBill, List<BillItem> failedBillItems) {
        for (Bill b : getBills()) {
            retirePartialBillOnSettlementFailure(b, b.getBillItems());
        }
        retirePartialBillOnSettlementFailure(failedBill, failedBillItems);
    }

    private boolean processBillsByDepartment() {
        Set<Department> billDepts = new HashSet<>();
        for (BillEntry e : lstBillEntries) {
            Department prformingDept = departmentResolver.resolvePerformingDepartment(sessionController.getDepartment(), e.getBillItem().getItem());
            billDepts.add(prformingDept);
        }
        for (Department d : billDepts) {
            Bill myBill = new BilledBill();
            getBills().add(myBill);
            myBill = saveBill(d, myBill, true);
            if (myBill == null) {
                retireAllPartialBillsOnSettlementFailure(null, null);
                return false;
            }
            List<BillEntry> tmp = new ArrayList<>();
            for (BillEntry e : lstBillEntries) {
                Department prformingDept = departmentResolver.resolvePerformingDepartment(sessionController.getDepartment(), e.getBillItem().getItem());
                if (Objects.equals(prformingDept.getId(), d.getId())) {
                    BillItem bi = getBillBean().saveBillItemForOpdBill(myBill, e, getSessionController().getLoggedUser(), getBillFeeBundleEntrys());
                    if (!isPersistedBillItem(bi)) {
                        retireAllPartialBillsOnSettlementFailure(myBill, myBill.getBillItems());
                        JsfUtil.addErrorMessage("Failed to save bill items for department " + d.getName() + ". Please retry the bill settlement.");
                        return false;
                    }
                    myBill.getBillItems().add(bi);
                    tmp.add(e);
                }
            }
            if (tmp.isEmpty()) {
                retireAllPartialBillsOnSettlementFailure(myBill, myBill.getBillItems());
                JsfUtil.addErrorMessage("No bill items were found for department " + d.getName() + ". Please retry the bill settlement.");
                return false;
            }
            if (getSessionController().getApplicationPreference().isPartialPaymentOfOpdBillsAllowed()) {
                myBill.setCashPaid(cashPaid);
            }

            Priority highestPriority = Optional
                    .ofNullable(myBill.getBillItems())
                    .orElse(Collections.emptyList())
                    .stream()
                    .filter(bi -> bi.getPriority() != null)
                    .map(BillItem::getPriority)
                    .max(Comparator.comparingInt(Priority::getLevel))
                    .orElse(Priority.NORMAL);

            myBill.setPriority(highestPriority);

            getBillFacade().edit(myBill);
            getBillBean().calculateBillItemsForOpdBill(myBill, tmp, getBillFeeBundleEntrys());
            getBillBean().checkBillItemFeesInitiated(myBill);
        }
        return true;
    }

    private boolean processBillsByDepartmentAndCategory() {
        Map<Department, Set<Category>> billDeptCats = new HashMap<>();
        // Collecting unique Departments and Categories
        for (BillEntry e : lstBillEntries) {
            Department dept = departmentResolver.resolvePerformingDepartment(sessionController.getDepartment(), e.getBillItem().getItem());
            Category cat = e.getBillItem().getItem().getCategory();
            billDeptCats.computeIfAbsent(dept, k -> new HashSet<>()).add(cat);
        }
        // Processing each Department and Category
        for (Map.Entry<Department, Set<Category>> entry : billDeptCats.entrySet()) {
            Department d = entry.getKey();
            for (Category c : entry.getValue()) {
                Bill newlyCreatedIndividualBill = new BilledBill();
                getBills().add(newlyCreatedIndividualBill);
                newlyCreatedIndividualBill = saveBill(d, c, newlyCreatedIndividualBill); // Saving the bill for each Department and Category
                if (newlyCreatedIndividualBill == null) {
                    retireAllPartialBillsOnSettlementFailure(null, null);
                    return false;
                }
                List<BillEntry> tmp = new ArrayList<>();

                // Adding BillItems to the Bill
                for (BillEntry billEntry : lstBillEntries) {
                    Department dept = departmentResolver.resolvePerformingDepartment(sessionController.getDepartment(), billEntry.getBillItem().getItem());
                    if (Objects.equals(dept.getId(), d.getId())
                            && Objects.equals(billEntry.getBillItem().getItem().getCategory().getId(), c.getId())) {
                        BillItem bi = getBillBean().saveBillItem(newlyCreatedIndividualBill, billEntry, getSessionController().getLoggedUser());
                        if (!isPersistedBillItem(bi)) {
                            retireAllPartialBillsOnSettlementFailure(newlyCreatedIndividualBill, newlyCreatedIndividualBill.getBillItems());
                            JsfUtil.addErrorMessage("Failed to save bill items for department " + d.getName() + " and category " + c.getName() + ". Please retry the bill settlement.");
                            return false;
                        }
                        newlyCreatedIndividualBill.getBillItems().add(bi);
                        tmp.add(billEntry);
                    }
                }
                if (tmp.isEmpty()) {
                    retireAllPartialBillsOnSettlementFailure(newlyCreatedIndividualBill, newlyCreatedIndividualBill.getBillItems());
                    JsfUtil.addErrorMessage("No bill items were found for department " + d.getName() + " and category " + c.getName() + ". Please retry the bill settlement.");
                    return false;
                }

                Priority highestPriority = Optional
                        .ofNullable(newlyCreatedIndividualBill.getBillItems())
                        .orElse(Collections.emptyList())
                        .stream()
                        .filter(bi -> bi.getPriority() != null)
                        .map(BillItem::getPriority)
                        .max(Comparator.comparingInt(Priority::getLevel))
                        .orElse(Priority.NORMAL);

                newlyCreatedIndividualBill.setPriority(highestPriority);

                // Handling partial payments if allowed
                if (getSessionController().getApplicationPreference().isPartialPaymentOfOpdBillsAllowed()) {
                    newlyCreatedIndividualBill.setCashPaid(cashPaid);
                }

                // Finalizing the Bill
                getBillFacade().edit(newlyCreatedIndividualBill);
                getBillBean().calculateBillItemsForOpdBill(newlyCreatedIndividualBill, tmp, getBillFeeBundleEntrys());
//              Payments are Created Only for Batch Bills
//              createPaymentsForBills(myBill, tmp);
                getBillBean().checkBillItemFeesInitiated(newlyCreatedIndividualBill);
            }
        }

        return true;
    }

    public void setPrintigBill() {
        billPrint = bill;
        billsPrint = bills;
        lstBillComponentsPrint = lstBillComponents;
        lstBillEntriesPrint = lstBillEntries;
        lstBillFeesPrint = lstBillFees;
        lstBillItemsPrint = lstBillItems;
    }

    public boolean validatePaymentMethodData() {
        boolean error = false;

        if (getPaymentMethod() == PaymentMethod.Card) {
            getPaymentMethodData().getCreditCard().setTotalValue(netTotal);
            if (getPaymentMethodData().getCreditCard().getComment().trim().equals("") && configOptionApplicationController.getBooleanValueByKey("OPD Billing - CreditCard Comment is Mandatory", false)) {
                JsfUtil.addErrorMessage("Please Enter a Credit Card Comment..");
                error = true;
            }
        } else if (getPaymentMethod() == PaymentMethod.Cheque) {
            if (getPaymentMethodData().getCheque().getComment().trim().equals("") && configOptionApplicationController.getBooleanValueByKey("OPD Billing - Cheque Comment is Mandatory", false)) {
                JsfUtil.addErrorMessage("Please Enter a Cheque Comment..");
                error = true;
            }
        } else if (getPaymentMethod() == PaymentMethod.ewallet) {
            if (getPaymentMethodData().getEwallet().getComment().trim().equals("") && configOptionApplicationController.getBooleanValueByKey("OPD Billing - E-Wallet Comment is Mandatory", false)) {
                JsfUtil.addErrorMessage("Please Enter a E-Wallet Comment..");
                error = true;
            }
        } else if (getPaymentMethod() == PaymentMethod.Slip) {
            if (getPaymentMethodData().getSlip().getComment().trim().equals("") && configOptionApplicationController.getBooleanValueByKey("OPD Billing - Slip Comment is Mandatory", false)) {
                JsfUtil.addErrorMessage("Please Enter a Slip Comment..");
                error = true;
            }
        } else if (getPaymentMethod() == PaymentMethod.Credit) {
            if (getPaymentMethodData().getCredit().getComment().trim().equals("") && configOptionApplicationController.getBooleanValueByKey("OPD Billing - Credit Comment is Mandatory", false)) {
                JsfUtil.addErrorMessage("Please Enter a Credit Comment..");
                error = true;
            }
        }
        return error;
    }

    // synchronized: two overlapping Settle requests from the same session must not both pass the
    // billSettlingStarted check before either sets it.
    public synchronized String settleOpdBill() {
        AuditEvent audirEvent = auditEventController.createNewAuditEvent("Settle OPD Bill");
        if (billSettlingStarted) {
            auditEventController.failAuditEvent(audirEvent, "Failed due to already started OPD Bill Settling Process.");
            return null;
        }
        // billSettlingStarted is reset when the first settle finishes, so a second Settle POST
        // arriving just after it (double-click, Enter pressed twice) would otherwise settle the same,
        // already-persisted bill items again: they get re-parented onto the new bills, fees are not
        // recreated, and the patient is charged twice (issue #23968).
        if (billEntriesAlreadySettled()) {
            auditEventController.failAuditEvent(audirEvent, "Failed because the bill items were already settled in a previous request.");
            // The browser renders the response of the last POST, so send the user to the print page
            // of the bill that was already settled instead of back to an already-used billing screen.
            if (billEntriesSettledIntoCurrentBatchBill()) {
                return patientEncounter != null
                        ? "/inward/inward_service_batch_bill_print?faces-redirect=true"
                        : "/opd/opd_batch_bill_print?faces-redirect=true";
            }
            JsfUtil.addErrorMessage("This bill has already been settled. Please start a new bill.");
            return null;
        }
        billSettlingStarted = true;
        String minimumBillValueNotice = applySchemeMinimumBillValue();
        if (minimumBillValueNotice != null && !paymentCoversNewNetTotal()) {
            auditEventController.failAuditEvent(audirEvent, "Execute Settle Bill Action stopped because the scheme discount was removed (below minimum bill value).");
            billSettlingStarted = false;
            JsfUtil.addWarningMessage("The bill total is less than the minimum for the discount scheme. The discount is removed. The new net total is "
                    + String.format("%.2f", netTotal + vat) + ". Enter the payment again and click Settle.");
            return null;
        }
        patientMobileChangeGuard.applyRule(getPatient());
        if (validatePaymentMethodData()) {
            auditEventController.failAuditEvent(audirEvent, "Execute Settle Bill Action Failed because of Payment Method Validation Error.");
            billSettlingStarted = false;
            return null;
        }
        BooleanMessage discountSchemeValidation = discountSchemeValidationService.validateDiscountScheme(paymentMethod, paymentScheme, getPaymentMethodData());
        if (!discountSchemeValidation.isFlag()) {
            auditEventController.failAuditEvent(audirEvent, "Execute Settle Bill Action Failed because of Discount Scheme Validation Error.");
            billSettlingStarted = false;
            JsfUtil.addErrorMessage(discountSchemeValidation.getMessage());
            return null;
        }

        if (!executeSettleBillActions()) {
            auditEventController.failAuditEvent(audirEvent, "Execute Settle Bill Action Failed because of errors in user inputs.");
            billSettlingStarted = false;
            return "";
        }
        boolean sendSmsAfterOpdBilling = configOptionApplicationController.getBooleanValueByKey("Send SMS after OPD Billing", false);
        String smsTempalteForTheSmsAfterOpdBilling = configOptionApplicationController.getLongTextValueByKey("SMS Tempalte for the Sms after OPD Billing");
        if (sendSmsAfterOpdBilling && smsTempalteForTheSmsAfterOpdBilling != null && !smsTempalteForTheSmsAfterOpdBilling.trim().equals("")) {
            sendSmsOnOpdBillSettling(smsTempalteForTheSmsAfterOpdBilling);
        }

        auditEventController.completeAuditEvent(audirEvent);
        billSettlingStarted = false;
        // The flag is now saved on the settled bills; clear it so it does not carry over to the next bill.
        needSpecialAttentionInOpdBilling = false;
        if (minimumBillValueNotice != null) {
            JsfUtil.addSuccessMessage(minimumBillValueNotice);
        }

        if (patientEncounter != null) {
            return "/inward/inward_service_batch_bill_print?faces-redirect=true";
        } else {
            billSearch.fetchPatientInvestigationsAllowBypassSampleProcess(getBatchBill());
            return "/opd/opd_batch_bill_print?faces-redirect=true";
        }
    }

    /**
     * Minimum bill value of the discount scheme (#26449). Works out again, at Settle, whether the bill
     * gross (before discount) is below the scheme minimum. If it is, the scheme discount is withheld
     * and the totals are recalculated. Returns the notice to show after a successful settle, or null
     * when the discount stays.
     */
    private String applySchemeMinimumBillValue() {
        schemeDiscountWithheld = false;
        // Inpatient service bills share this controller; the minimum rule is for OPD and pharmacy only (#26449).
        if (patientEncounter != null) {
            return null;
        }
        if (paymentScheme == null || paymentMethod == null || patient == null) {
            return null;
        }
        calTotals();
        if (!DiscountSchemeValidationService.isBelowMinimumBillValue(paymentScheme, total)) {
            return null;
        }
        schemeDiscountWithheld = true;
        calTotals();
        return "The bill total is less than the minimum for the discount scheme. The discount is removed. New net total: "
                + String.format("%.2f", netTotal + vat) + ".";
    }

    // True when the payment already entered still covers the net total after the discount is removed.
    private boolean paymentCoversNewNetTotal() {
        double newNet = netTotal + vat;
        if (paymentMethod == PaymentMethod.Cash) {
            return sessionController.getDepartmentPreference().isOpdSettleWithoutCashTendered()
                    || cashPaid >= newNet;
        }
        // validatePaymentMethodData() checks non-cash payments against netTotal, so use the same total here.
        return DiscountSchemeValidationService.nonCashPaymentMatchesNewNetTotal(paymentMethod, getPaymentMethodData(), netTotal);
    }

    // Retired items are left over from a failed partial settlement (retirePartialBillOnSettlementFailure),
    // where the user is asked to retry - those must not be treated as "already settled".
    private boolean billEntriesAlreadySettled() {
        return hasSettledEntry(getLstBillEntries());
    }

    static boolean hasSettledEntry(List<BillEntry> entries) {
        if (entries == null) {
            return false;
        }
        for (BillEntry be : entries) {
            if (be != null && be.getBillItem() != null && be.getBillItem().getId() != null
                    && !be.getBillItem().isRetired()) {
                return true;
            }
        }
        return false;
    }

    // batchBill may still hold an older bill, so only treat it as "the bill just settled" when the
    // persisted entries actually belong to it.
    private boolean billEntriesSettledIntoCurrentBatchBill() {
        return isRepeatedSettle(getBatchBill(), patient, getLstBillEntries());
    }

    // True only for a second Settle of the same bill: same patient, no new item, all saved items on that batch bill.
    static boolean isRepeatedSettle(Bill bb, Patient billPatient, List<BillEntry> entries) {
        if (bb == null || bb.getId() == null || !Objects.equals(idOf(bb.getPatient()), idOf(billPatient))) {
            return false;
        }
        for (BillEntry be : entries) {
            if (be == null || be.getBillItem() == null) {
                continue;
            }
            if (be.getBillItem().getId() == null) {
                return false;
            }
            if (be.getBillItem().isRetired()) {
                continue;
            }
            Bill itemBill = be.getBillItem().getBill();
            if (itemBill == null || itemBill.getBackwardReferenceBill() == null
                    || !Objects.equals(itemBill.getBackwardReferenceBill().getId(), bb.getId())) {
                return false;
            }
        }
        return true;
    }

    static boolean isSamePatient(Patient first, Patient second) {
        return idOf(first) != null && idOf(first).equals(idOf(second));
    }

    private static Long idOf(Patient p) {
        return p == null ? null : p.getId();
    }

    static final String SETTLE_NOT_SAVED_MESSAGE = "The bill was not saved because of an error. Please settle the bill again.";
    static final String SETTLE_CHECK_BILL_MESSAGE = "An error occurred. The bill is possibly already saved. Please check the bill before you settle again.";

    private boolean executeSettleBillActions() {
        if (errorCheck()) {
            return false;
        }
        PatientDepositTake depositTake = null;
        if (paymentMethod == PaymentMethod.PatientDeposit) {
            depositTake = takeSettleAmountFromDeposit();
            if (depositTake == null) {
                return false;
            }
        }
        LoyaltyPointEntry pointsTake = null;
        if (paymentMethod == PaymentMethod.PatientPoints && loyaltyPointService.isEnabled()) {
            if (!checkLoyaltyRedeemCode()) {
                return false;
            }
            pointsTake = takePointsForSettle();
            if (pointsTake == null) {
                if (loyaltyCodeConsumed) {
                    JsfUtil.addErrorMessage("The code is used up. Send a new code to the patient before you try again.");
                }
                return false;
            }
        }
        if (pointsTake != null) {
            // Clear an older bill, so a saved batch bill below means this settle saved it.
            setBatchBill(null);
        }
        boolean settled = false;
        try {
            settled = settleBillAfterDeposit(depositTake);
        } finally {
            if (depositTake != null) {
                if (depositTake.isBillSaved()) {
                    finishDepositAfterSave(depositTake);
                } else if (!settled) {
                    giveBackDeposit(depositTake);
                }
            }
            finishPointsAfterSettle(pointsTake, settled);
        }
        return settled;
    }

    /**
     * Error message when the Patient Points payment cannot be used, else null.
     * Active only when loyalty points are on (issue #25848).
     */
    private String loyaltyRedeemError() {
        if (!loyaltyPointService.isEnabled()) {
            return null;
        }
        if (paymentMethod == PaymentMethod.PatientPoints) {
            if (patientEncounter != null) {
                return "Patient Points cannot pay inpatient bills.";
            }
            if (getPatient() == null || getPatient().getId() == null) {
                return "Select a saved patient to pay with Patient Points.";
            }
            BigDecimal pointsDue = patientPointsPayable();
            if (getSessionController().getApplicationPreference().isPartialPaymentOfOpdBillsAllowed()
                    && BigDecimal.valueOf(cashPaid).setScale(2, RoundingMode.HALF_UP).compareTo(pointsDue) < 0) {
                return "Patient Points must pay the full bill. Partial payment with points is not allowed.";
            }
            long needed = LoyaltyPointService.pointsForAmount(pointsDue.doubleValue());
            long balance = loyaltyPointService.balanceOf(getPatient());
            if (balance < needed) {
                return "Not enough Patient Points. Needed " + needed + ", balance " + balance + ".";
            }
            if (loyaltyRedeemCodeService.isCodeRequired()
                    && (loyaltyRedeemCode == null || loyaltyRedeemCode.trim().isEmpty())) {
                return "Enter the code the patient received by SMS. Send a code first if the patient has none.";
            }
        } else if (paymentMethod == PaymentMethod.MultiplePaymentMethods
                && getPaymentMethodData() != null
                && getPaymentMethodData().getPaymentMethodMultiple() != null
                && getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails() != null) {
            for (ComponentDetail cd : getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                if (cd != null && cd.getPaymentMethod() == PaymentMethod.PatientPoints) {
                    return "Patient Points cannot be one part of Multiple Payment Methods yet. Use Patient Points alone.";
                }
            }
        }
        return null;
    }

    /**
     * Amount Patient Points must pay: net total plus VAT, at 2 decimals.
     */
    private BigDecimal patientPointsPayable() {
        return BigDecimal.valueOf(netTotal + vat).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * True when the Patient Points payment needs an SMS code: the feature is on and
     * Patient Points is the selected method. The page shows the code box with this.
     */
    public boolean isLoyaltyRedeemCodeRequired() {
        return paymentMethod == PaymentMethod.PatientPoints && patientEncounter == null
                && loyaltyRedeemCodeService.isCodeRequired();
    }

    /**
     * The saved mobile number of the patient with the middle digits hidden. The code goes
     * only to this number (#25848).
     */
    public String getLoyaltyRedeemCodeTarget() {
        return loyaltyRedeemCodeService.maskedTargetOf(getPatient());
    }

    /**
     * Sends a Patient Points code by SMS to the saved mobile number of the patient (#25848).
     */
    public void sendLoyaltyRedeemCode() {
        try {
            LoyaltyRedeemCodeResult r = loyaltyRedeemCodeService.sendCode(getPatient(), sessionController.getLoggedUser(),
                    LoyaltyPointService.pointsForAmount(patientPointsPayable().doubleValue()),
                    securityController.obtainHmacSigningKey(sessionController), requestIpForLoyaltyCode(), userAgentForLoyaltyCode());
            if (r.getStatus() == LoyaltyRedeemCodeResult.Status.SENT_NOT_CONFIRMED) {
                JsfUtil.addWarningMessage(r.getMessage());
            } else if (r.isSent()) {
                JsfUtil.addSuccessMessage(r.getMessage());
            } else {
                JsfUtil.addErrorMessage(r.getMessage());
            }
        } catch (LoyaltyRedeemCodeException e) {
            JsfUtil.addErrorMessage(e.getMessage());
        } catch (EJBException e) {
            JsfUtil.addErrorMessage("The code could not be sent. Please try again.");
        }
    }

    /**
     * Checks the SMS code before the points are taken. Returns true when no code is
     * needed or the code is right. The entered code is cleared at once, so a code is
     * never kept in the session after one check (#25848).
     */
    private boolean checkLoyaltyRedeemCode() {
        loyaltyCodeConsumed = false;
        if (!loyaltyRedeemCodeService.isCodeRequired()) {
            return true;
        }
        String entered = loyaltyRedeemCode;
        loyaltyRedeemCode = null;
        loyaltyVerifiedPoints = null;
        try {
            long points = LoyaltyPointService.pointsForAmount(patientPointsPayable().doubleValue());
            LoyaltyRedeemCodeResult r = loyaltyRedeemCodeService.checkCode(getPatient(), entered, points,
                    securityController.obtainHmacSigningKey(sessionController));
            if (r.isVerified()) {
                loyaltyCodeConsumed = true;
                loyaltyVerifiedPoints = points;
                return true;
            }
            JsfUtil.addErrorMessage(r.getMessage());
        } catch (LoyaltyRedeemCodeException e) {
            JsfUtil.addErrorMessage(e.getMessage());
        } catch (EJBException e) {
            JsfUtil.addErrorMessage("The code could not be checked. Nothing was saved. Please try again.");
        }
        return false;
    }

    private static javax.servlet.http.HttpServletRequest requestForLoyaltyCode() {
        javax.faces.context.FacesContext fc = javax.faces.context.FacesContext.getCurrentInstance();
        return fc == null ? null : (javax.servlet.http.HttpServletRequest) fc.getExternalContext().getRequest();
    }

    private static String requestIpForLoyaltyCode() {
        javax.servlet.http.HttpServletRequest req = requestForLoyaltyCode();
        if (req == null) {
            return null;
        }
        return com.divudi.service.ApiUserAuthenticationService.clientIpOf(req);
    }

    private static String userAgentForLoyaltyCode() {
        javax.servlet.http.HttpServletRequest req = requestForLoyaltyCode();
        return req == null ? null : req.getHeader("User-Agent");
    }

    private LoyaltyPointEntry takePointsForSettle() {
        if (loyaltyRedeemCodeService.isCodeRequired()) {
            Long verified = loyaltyVerifiedPoints;
            loyaltyVerifiedPoints = null;
            if (verified == null
                    || verified.longValue() != LoyaltyPointService.pointsForAmount(patientPointsPayable().doubleValue())) {
                loyaltyCodeConsumed = false;
                JsfUtil.addErrorMessage("The bill changed after the code check. The code is used up. Send a new code.");
                return null;
            }
        }
        try {
            return loyaltyPointService.redeem(getPatient(), patientPointsPayable().doubleValue(), sessionController.getLoggedUser(),
                    sessionController.getDepartment(), sessionController.getInstitution());
        } catch (LoyaltyPointException e) {
            JsfUtil.addErrorMessage(e.getMessage());
        } catch (EJBException e) {
            JsfUtil.addErrorMessage("The patient points are busy. Nothing was saved. Please try again.");
        }
        return null;
    }

    /** True when the patient's loyalty points balance is shown on the payment step. */
    public boolean isLoyaltyBalanceVisible() {
        return loyaltyPointService.isBalanceShown(getPatient());
    }

    /** The patient's loyalty points balance for the payment step; read from the ledger on each render. */
    public String getLoyaltyBalanceText() {
        return loyaltyPointService.balanceText(getPatient());
    }

    private void finishPointsAfterSettle(LoyaltyPointEntry pointsTake, boolean settled) {
        if (pointsTake == null) {
            return;
        }
        try {
            // The batch bill was cleared before settle, so an id means this settle saved it.
            // A saved bill keeps the points spent, even if a later step failed.
            if (getBatchBill() != null && getBatchBill().getId() != null) {
                loyaltyPointService.linkRedeemToBill(pointsTake, getBatchBill());
            } else {
                loyaltyPointService.undoRedeemWithRetry(pointsTake);
            }
        } catch (RuntimeException e) {
            java.util.logging.Logger.getLogger(getClass().getName()).log(java.util.logging.Level.SEVERE,
                    "Loyalty points step failed after settle. Bill " + batchBillIdForLog() + ", settled " + settled, e);
            JsfUtil.addErrorMessage("The patient points need a check. Please inform the administrator.");
        }
    }

    /**
     * Earns loyalty points for each settled bill. A failure here never blocks
     * the bill (issue #25848).
     */
    private void earnLoyaltyPointsForSettledBills() {
        try {
            if (!loyaltyPointService.isEnabled() || patientEncounter != null || getPatient() == null) {
                return;
            }
            // Runs after the bills are saved and committed. The service retries a deadlock once in
            // a new transaction and goes on with the next bill after a failure.
            LoyaltyPointService.EarnResult result = loyaltyPointService.earnForBills(getBills(), getPatient(),
                    paymentMethod, sessionController.getLoggedUser(), sessionController.getDepartment(),
                    sessionController.getInstitution());
            if (result.getPoints() > 0) {
                JsfUtil.addSuccessMessage(result.getPoints() + " loyalty points earned.");
            }
            if (result.getMessage() != null) {
                JsfUtil.addErrorMessage(result.getMessage());
            }
        } catch (RuntimeException e) {
            java.util.logging.Logger.getLogger(getClass().getName()).log(java.util.logging.Level.WARNING,
                    "Loyalty points were not earned. Bill " + batchBillIdForLog(), e);
        }
    }

    // Hardening, tracked under #26265.
    private PatientDepositTake takeSettleAmountFromDeposit() {
        try {
            return patientDepositService.takeFromDepositLocked(getPatient(), sessionController.getDepartment(), netTotal, 0.0,
                    sessionController.getLoggedUser(), sessionController.getInstitution());
        } catch (PatientDepositException e) {
            JsfUtil.addErrorMessage(e.getMessage());
        } catch (EJBException e) {
            JsfUtil.addErrorMessage("The patient deposit is busy. Nothing was saved. Please try again.");
        }
        return null;
    }

    // Hardening, tracked under #26265.
    private void giveBackDeposit(PatientDepositTake depositTake) {
        try {
            patientDepositService.giveBackLocked(depositTake);
        } catch (RuntimeException e) {
            java.util.logging.Logger.getLogger(getClass().getName()).log(java.util.logging.Level.SEVERE,
                    "Patient deposit give-back failed. Deposit " + depositTakeDepositId(depositTake)
                    + ", amount " + depositTake.getAmount() + ", bill " + batchBillIdForLog(), e);
            JsfUtil.addErrorMessage("The patient deposit could not be restored. Please inform the administrator.");
        }
    }

    private Long batchBillIdForLog() {
        return getBatchBill() == null ? null : getBatchBill().getId();
    }

    private Long depositTakeDepositId(PatientDepositTake depositTake) {
        return depositTake.getDeposit() == null ? null : depositTake.getDeposit().getId();
    }

    // Hardening, tracked under #26265.
    private void finishDepositAfterSave(PatientDepositTake depositTake) {
        if (depositTake == null || depositTake.isFinished()) {
            return;
        }
        depositTake.markFinished();
        java.util.logging.Logger log = java.util.logging.Logger.getLogger(getClass().getName());
        Bill saved = getBatchBill();
        Long billId = batchBillIdForLog();
        Long depositId = depositTakeDepositId(depositTake);
        try {
            if (getPatient().getRunningBalance() != null) {
                getPatient().setRunningBalance(getPatient().getRunningBalance() - netTotal);
            } else {
                getPatient().setRunningBalance(0.0 - netTotal);
            }
            // Fail open: the bill is already saved, so the settle cannot be aborted here.
            if (!skipPatientWriteWhenRetiredInDb("deposit balance")) {
                getPatientFacade().edit(getPatient());
            }
        } catch (RuntimeException e) {
            log.log(java.util.logging.Level.WARNING, "Patient balance update failed. Bill " + billId + ", deposit " + depositId, e);
        }
        if (saved == null || saved.getId() == null) {
            log.log(java.util.logging.Level.WARNING, "Deposit step skipped, bill not saved. Deposit " + depositId
                    + ", amount " + depositTake.getAmount());
            JsfUtil.addErrorMessage("The patient deposit needs a check. Please inform the administrator.");
            return;
        }
        try {
            double shortfall = patientDepositService.reconcileTake(depositTake, saved.getNetTotal());
            if (shortfall > 0) {
                log.log(java.util.logging.Level.WARNING, "Deposit did not cover the bill. Bill " + billId
                        + ", shortfall " + shortfall + ", deposit " + depositId);
                JsfUtil.addErrorMessage("The patient deposit needs a check. The bill is saved. Please inform the administrator.");
            } else {
                JsfUtil.addSuccessMessage("Balance Updated.");
            }
        } catch (RuntimeException e) {
            log.log(java.util.logging.Level.WARNING, "Deposit reconcile failed. Bill " + billId + ", deposit " + depositId, e);
            JsfUtil.addErrorMessage("The patient deposit needs a check. The bill is saved. Please inform the administrator.");
        }
        try {
            patientDepositService.linkTakeHistory(depositTake, saved);
        } catch (RuntimeException e) {
            log.log(java.util.logging.Level.WARNING, "Deposit history link failed. Bill " + billId + ", deposit " + depositId, e);
        }
    }

    boolean settleBillAfterDeposit(PatientDepositTake depositTake) {
        if (!savePatient()) {
            JsfUtil.addErrorMessage(PATIENT_RETIRED_MESSAGE);
            return false;
        }
        bills = new ArrayList<>();
        // The bill and the payments of an earlier settle must not take part in this one (#27473).
        setBatchBill(null);
        payments = null;
        try {
            if (saveBillsAndPayments(depositTake)) {
                return true;
            }
            if (!discardFailedSettle(depositTake)) {
                JsfUtil.addErrorMessage(SETTLE_CHECK_BILL_MESSAGE);
            }
        } catch (RuntimeException ex) {
            java.util.logging.Logger.getLogger(OpdBillController.class.getName()).log(java.util.logging.Level.SEVERE,
                    "OPD bill settle failed. Batch bill " + batchBillIdForLog(), ex);
            cleanUpAfterSettleError(depositTake);
        }
        return false;
    }

    // A bill with a saved payment stays. A bill without one is retired, so that the user can settle again (#27473).
    private void cleanUpAfterSettleError(PatientDepositTake depositTake) {
        try {
            if (!isPaymentSavedForBatchBill()) {
                JsfUtil.addErrorMessage(discardFailedSettle(depositTake) ? SETTLE_NOT_SAVED_MESSAGE : SETTLE_CHECK_BILL_MESSAGE);
                return;
            }
        } catch (RuntimeException ex) {
            java.util.logging.Logger.getLogger(OpdBillController.class.getName()).log(java.util.logging.Level.SEVERE,
                    "OPD bill clean-up failed. Batch bill " + batchBillIdForLog(), ex);
        }
        JsfUtil.addErrorMessage(SETTLE_CHECK_BILL_MESSAGE);
    }

    // Reads the database: the payments field is set only after all payments are saved. A query error is not "no payment".
    private boolean isPaymentSavedForBatchBill() {
        if (getBatchBill() == null || getBatchBill().getId() == null) {
            return false;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("b", getBatchBill());
        Long count = paymentFacade.countByJpql("select count(p) from Payment p where p.bill=:b and p.retired=false", params);
        return count != null && count > 0;
    }

    // Call it only when no payment is saved. An error in one write does not stop the other writes, and it does not
    // keep the deposit or the points. False: a row can still be active, and the user must check the bill.
    private boolean discardFailedSettle(PatientDepositTake depositTake) {
        Bill failedBatchBill = getBatchBill();
        List<Bill> failedBills = new ArrayList<>(getBills());
        List<BillEntry> savedEntries = new ArrayList<>();
        for (BillEntry e : getLstBillEntries()) {
            if (isPersistedBillItem(e.getBillItem()) && isBillOfThisSettle(e.getBillItem().getBill())) {
                savedEntries.add(e);
            }
        }
        // Without a batch bill, the caller gives the points and the deposit back.
        setBatchBill(null);
        bills = new ArrayList<>();
        payments = null;
        if (depositTake != null) {
            depositTake.markBillNotSaved();
        }

        boolean complete = true;
        for (BillEntry e : savedEntries) {
            complete &= retireSavedRows(e);
        }
        for (Bill b : failedBills) {
            complete &= tryRetire(() -> retirePartialBillOnSettlementFailure(b, b.getBillItems()));
        }
        complete &= tryRetire(() -> retirePartialBillOnSettlementFailure(failedBatchBill, Collections.emptyList()));
        for (BillEntry e : savedEntries) {
            makeEntryNew(e);
        }
        return complete;
    }

    private boolean tryRetire(Runnable write) {
        try {
            write.run();
            return true;
        } catch (RuntimeException ex) {
            java.util.logging.Logger.getLogger(OpdBillController.class.getName()).log(java.util.logging.Level.SEVERE,
                    "OPD bill clean-up: a row is not retired.", ex);
            return false;
        }
    }

    private boolean isBillOfThisSettle(Bill b) {
        for (Bill own : getBills()) {
            if (own == b) {
                return true;
            }
        }
        return false;
    }

    private boolean retireSavedRows(BillEntry e) {
        Date now = new Date();
        BillItem bi = e.getBillItem();
        boolean complete = true;
        // The edit of the item cascades to this list. Its rows are older copies and would undo the retire of the fees.
        bi.setBillFees(new ArrayList<>());
        if (e.getLstBillFees() != null) {
            for (BillFee bf : e.getLstBillFees()) {
                if (bf.getId() != null) {
                    bf.setRetired(true);
                    bf.setRetiredAt(now);
                    complete &= tryRetire(() -> getBillFeeFacade().edit(bf));
                }
            }
        }
        if (e.getLstBillComponents() != null) {
            for (BillComponent bc : e.getLstBillComponents()) {
                if (bc.getId() != null) {
                    bc.setRetired(true);
                    bc.setRetiredAt(now);
                    complete &= tryRetire(() -> getBillComponentFacade().edit(bc));
                }
            }
        }
        complete &= retireInvestigations(bi, now);
        bi.setRetired(true);
        bi.setRetiredAt(now);
        complete &= tryRetire(() -> getBillItemFacade().edit(bi));
        return complete;
    }

    private boolean retireInvestigations(BillItem bi, Date now) {
        Map<String, Object> params = new HashMap<>();
        params.put("bi", bi);
        String from = " from PatientInvestigation pi where pi.billItem=:bi and pi.retired=false";
        List<PatientInvestigation> investigations = new ArrayList<>();
        boolean complete = tryRetire(() -> {
            // findByJpql gives an empty list on a query error. The count throws the error, or does not agree with the list.
            Long expected = patientInvestigationFacade.countByJpql("select count(pi)" + from, params);
            investigations.addAll(patientInvestigationFacade.findByJpql("select pi" + from, params));
            if (expected == null || expected != investigations.size()) {
                throw new IllegalStateException("Investigations of the bill item not read.");
            }
        });
        for (PatientInvestigation pi : investigations) {
            pi.setRetired(true);
            pi.setRetiredAt(now);
            complete &= tryRetire(() -> patientInvestigationFacade.edit(pi));
        }
        return complete;
    }

    // The next settle saves these rows as new rows. The rows of the failed settle stay retired in the database.
    static void makeEntryNew(BillEntry e) {
        BillItem bi = e.getBillItem();
        bi.setId(null);
        bi.setRetired(false);
        bi.setRetiredAt(null);
        bi.setBill(null);
        bi.setBillSession(null);
        bi.setSessionId(null);
        bi.setPatientInvestigation(null);
        bi.setBillFees(new ArrayList<>());
        if (e.getLstBillFees() != null) {
            for (BillFee bf : e.getLstBillFees()) {
                bf.setId(null);
                bf.setRetired(false);
                bf.setRetiredAt(null);
                bf.setBill(null);
            }
        }
        if (e.getLstBillComponents() != null) {
            for (BillComponent bc : e.getLstBillComponents()) {
                bc.setId(null);
                bc.setRetired(false);
                bc.setRetiredAt(null);
                bc.setBill(null);
            }
        }
    }

    boolean saveBillsAndPayments(PatientDepositTake depositTake) {
        boolean oneOpdBillForAllDepartments = configOptionApplicationController.getBooleanValueByKey("One OPD Bill For All Departments and Categories", true);
        boolean oneOpdBillForEachDepartment = configOptionApplicationController.getBooleanValueByKey("One OPD Bill For Each Department", false);
        boolean oneOpdBillForEachCategory = configOptionApplicationController.getBooleanValueByKey("One OPD Bill For Each Category", false);
        boolean oneOpdBillForEachDepartmentAndCategoryCombination = configOptionApplicationController.getBooleanValueByKey("One OPD Bill For Each Department and Category Combination", false);

        BilledBill newBatchBill = new BilledBill();

        if (oneOpdBillForAllDepartments) {
            Bill newSingleBill = new BilledBill();
            // In the list before the save, so that the clean-up finds the bill at each step (#27473).
            getBills().add(newSingleBill);
            newSingleBill = saveBill(sessionController.getDepartment(), newSingleBill);
            if (newSingleBill == null) {
                return false;
            }
            List<BillItem> list = new ArrayList<>();
            for (BillEntry billEntry : getLstBillEntries()) {
                BillItem bi = getBillBean().saveBillItem(newSingleBill, billEntry, getSessionController().getLoggedUser());
                if (!isPersistedBillItem(bi)) {
                    retirePartialBillOnSettlementFailure(newSingleBill, list);
                    JsfUtil.addErrorMessage("Failed to save bill items. Please retry the bill settlement.");
                    return false;
                }
                list.add(bi);
            }
            newSingleBill.setBillItems(list);

            Priority highestPriority = Optional
                    .ofNullable(list)
                    .orElse(Collections.emptyList())
                    .stream()
                    .filter(bi -> bi.getPriority() != null)
                    .map(BillItem::getPriority)
                    .max(Comparator.comparingInt(Priority::getLevel))
                    .orElse(Priority.NORMAL);

            newSingleBill.setPriority(highestPriority);

            newSingleBill.setBillTotal(newSingleBill.getNetTotal());
            if (patientEncounter != null) {
                newSingleBill.setIpOpOrCc("IP");
                newSingleBill.setPatientEncounter(patientEncounter);
            } else {
                newSingleBill.setIpOpOrCc("OP");
            }
            getBillFacade().edit(newSingleBill);
            getBillBean().calculateBillItemsForOpdBill(newSingleBill, getLstBillEntries(), getBillFeeBundleEntrys());
            if (getSessionController().getApplicationPreference().isPartialPaymentOfOpdBillsAllowed()) {
                newSingleBill.setCashPaid(cashPaid);
                if (cashPaid >= newSingleBill.getTransSaleBillTotalMinusDiscount()) {
                    newSingleBill.setBalance(0.0);
                    newSingleBill.setNetTotal(newSingleBill.getTransSaleBillTotalMinusDiscount());
                } else {
                    newSingleBill.setBalance(newSingleBill.getTransSaleBillTotalMinusDiscount() - newSingleBill.getCashPaid());
                    newSingleBill.setNetTotal(newSingleBill.getCashPaid());
                }
            }
            newSingleBill.setVat(newSingleBill.getVat());
            newSingleBill.setVatPlusNetTotal(newSingleBill.getNetTotal() + newSingleBill.getVat());

            getBillFacade().edit(newSingleBill);
            getBillBean().checkBillItemFeesInitiated(newSingleBill);
        } else if (oneOpdBillForEachDepartmentAndCategoryCombination) {
            if (!processBillsByDepartmentAndCategory()) {
                return false;
            }
        } else if (oneOpdBillForEachDepartment) {
            if (!processBillsByDepartment()) {
                return false;
            }
        } else if (oneOpdBillForEachCategory) {
            JsfUtil.addErrorMessage("Still Under Development");
            return false;
        } else {
            JsfUtil.addErrorMessage("Still Under Development");
            return false;
        }

        if (depositTake != null) {
            depositTake.markBillSaved();
        }
        saveBatchBill();
        if (patientEncounter != null) {
            getBatchBill().setIpOpOrCc("IP");
            getBatchBill().setPatientEncounter(patientEncounter);
            getFacade().edit(getBatchBill());
        }
        createPaymentsForBills(getBatchBill(), getLstBillEntries());

        drawerController.updateDrawerForIns(payments);
        saveBillItemSessions();
        if (toStaff != null && getPaymentMethod() == PaymentMethod.Staff_Welfare) {
            staffBean.updateStaffWelfare(toStaff, netPlusVat);
            JsfUtil.addSuccessMessage("Staff Welfare Balance Updated");
        } else if (toStaff != null && getPaymentMethod() == PaymentMethod.Staff) {
            staffBean.updateStaffCredit(toStaff, netPlusVat);
            JsfUtil.addSuccessMessage("Staff Credit Updated");
        }

        if (depositTake != null) {
            finishDepositAfterSave(depositTake);
        }
        if (paymentMethod == PaymentMethod.MultiplePaymentMethods) {
            paymentService.updateBalances(payments);
            // The service changes its own copy of the patient. A later save of this copy must not write the old balance.
            for (Payment p : payments) {
                if (p.getPaymentMethod() == PaymentMethod.PatientDeposit) {
                    double before = getPatient().getRunningBalance() == null ? 0.0 : getPatient().getRunningBalance();
                    getPatient().setRunningBalance(before - p.getPaidValue());
                }
            }
        }

        if (getToken() != null) {
            getToken().setBill(getBatchBill());
            tokenFacade.edit(getToken());
            markToken(getBatchBill());
        }

        JsfUtil.addSuccessMessage("Bill Saved");
        earnLoyaltyPointsForSettledBills();
        setPrintigBill();
        checkBillValues();

        billService.calculateBillBreakdownAsHospitalCcAndStaffTotalsByBillFees(getBills());
        billService.createBillItemFeeBreakdownFromBills(getBills());
        boolean generateBarcodesForSampleTubesAtBilling = configOptionApplicationController.getBooleanValueByKey("Need to Generate Barcodes for Sample Tubes at OPD Billing Automatically", false);
        if (generateBarcodesForSampleTubesAtBilling) {
            for (Bill b : getBills()) {
                patientInvestigationController.generateBarcodesForSelectedBill(b);
            }
        }
        duplicatePrint = false;
        return true;
    }

    public void markToken(Bill b) {
        Token t = getToken();
        if (t == null) {
            return;
        }
        t.setBill(b);
        t.setCalled(true);
        t.setCalledAt(new Date());
        t.setInProgress(false);
        t.setCompleted(false);
        opdTokenController.saveToken(t);
    }

    public boolean checkBillValues(Bill b) {
        if (getSessionController().getApplicationPreference().isPartialPaymentOfOpdBillsAllowed()) {
            return false;
        }

        Double[] billItemValues = billBean.fetchBillItemValues(b);
        double billItemTotal = billItemValues[0];
        double billItemDiscount = billItemValues[1];
        double billItemNetTotal = billItemValues[2];
        double billItemVatPlusNetValue = billItemValues[3] + billItemValues[2];

        if (billItemTotal != b.getTotal() || billItemDiscount != b.getDiscount() || billItemNetTotal != b.getNetTotal() || roundOff(billItemVatPlusNetValue) != roundOff(b.getVatPlusNetTotal())) {
            return true;
        }

        Double[] billFeeValues = billBean.fetchBillFeeValues(b);
        double billFeeTotal = billFeeValues[0];
        double billFeeDiscount = billFeeValues[1];
        double billFeeNetTotal = billFeeValues[2];
        double billFeeVatPlusNetValue = billFeeValues[3] + billFeeValues[2];

        if (billFeeTotal != b.getTotal() || billFeeDiscount != b.getDiscount() || billFeeNetTotal != b.getNetTotal() || roundOff(billItemVatPlusNetValue) != roundOff(b.getVatPlusNetTotal())) {
            return true;
        }

        return false;
    }

    public void checkBillValues() {
        for (Bill b : getBills()) {
            boolean flag = checkBillValues(b);
            b.setTransError(flag);
        }
    }

    @EJB
    StaffService staffBean;

    private void saveBillItemSessions() {
        for (BillEntry be : lstBillEntries) {
            BillSession newlyCreatedBillItemSession;
            newlyCreatedBillItemSession = getServiceSessionBean().createBillSession(be.getBillItem());
            be.getBillItem().setBillSession(newlyCreatedBillItemSession);
            if (be.getBillItem().getBillSession() != null) {
                getBillSessionFacade().create(be.getBillItem().getBillSession());
            }
            if (be.getBillItem().getBill().getSingleBillSession() == null) {
                be.getBillItem().getBill().setSingleBillSession(newlyCreatedBillItemSession);
                billFacade.edit(be.getBillItem().getBill());
            }
        }
    }

    void saveBatchBill() {
        Bill newBatchBill = new BilledBill();
        newBatchBill.setBillType(BillType.OpdBathcBill);
        newBatchBill.setBillTypeAtomic(BillTypeAtomic.OPD_BATCH_BILL_WITH_PAYMENT);
        newBatchBill.setPaymentScheme(paymentScheme);
        newBatchBill.setPaymentMethod(paymentMethod);
        newBatchBill.setInstitution(sessionController.getInstitution());
        newBatchBill.setDepartment(sessionController.getDepartment());
        newBatchBill.setFromInstitution(sessionController.getInstitution());
        newBatchBill.setFromDepartment(sessionController.getDepartment());
        newBatchBill.setPatient(patient);
        newBatchBill.setCreditCompany(creditCompany);
        newBatchBill.setComments(comment);
        newBatchBill.setIndication(indication);
        newBatchBill.setNeedSpecialAttention(needSpecialAttentionInOpdBilling);
        newBatchBill.setIpOpOrCc("OP");
        boolean billNumberByYear;
        String batchBillId;
        billNumberByYear = configOptionApplicationController.getBooleanValueByKey("Bill Numbers are based on Year.", false);

        boolean opdBillNumberGenerateStrategyForFromDepartmentAndToDepartmentCombination
                = configOptionApplicationController.getBooleanValueByKey("OPD Bill Number Generation Strategy - Separate Bill Number for fromDepartment, toDepartment and BillTypes", false);

        boolean opdBillNumberGenerateStrategySingleNumberForOpdAndInpatientInvestigationsAndServices
                = configOptionApplicationController.getBooleanValueByKey("OPD Bill Number Generation Strategy - Single Number for OPD and Inpatient Investigations and Services", false);

        if (opdBillNumberGenerateStrategyForFromDepartmentAndToDepartmentCombination) {
            // A batch bill has no single performed (to) department, so its number uses the billing department only.
            // The delimiter after the institution code appears only in the per-department modes
            // (Each Department, Each Department and Category), as for the individual bills.
            boolean delimiterAfterInstitutionCode
                    = !configOptionApplicationController.getBooleanValueByKey("One OPD Bill For All Departments and Categories", true)
                    && (configOptionApplicationController.getBooleanValueByKey("One OPD Bill For Each Department", false)
                    || configOptionApplicationController.getBooleanValueByKey("One OPD Bill For Each Department and Category Combination", false));
            batchBillId = getBillNumberGenerator().departmentBillNumberGeneratorYearly(getSessionController().getDepartment(), BillTypeAtomic.OPD_BATCH_BILL_WITH_PAYMENT, "OBB", delimiterAfterInstitutionCode);
        } else if (opdBillNumberGenerateStrategySingleNumberForOpdAndInpatientInvestigationsAndServices) {
            List<BillTypeAtomic> opdAndInpatientBills = BillTypeAtomic.findOpdAndInpatientServiceAndInvestigationBatchBillTypes();
            batchBillId = getBillNumberGenerator().departmentBatchBillNumberGeneratorYearlyForInpatientAndOpdServices(getSessionController().getDepartment(), opdAndInpatientBills);
        } else {
            if (billNumberByYear) {
                batchBillId = getBillNumberGenerator().departmentBillNumberGeneratorYearly(
                        getSessionController().getInstitution(),
                        getSessionController().getDepartment(),
                        BillType.OpdBathcBill,
                        BillClassType.BilledBill);
            } else {
                batchBillId = getBillNumberGenerator().departmentBillNumberGeneratorYearly(
                        getSessionController().getDepartment(),
                        BillTypeAtomic.OPD_BATCH_BILL_WITH_PAYMENT);
            }
        }

        if (currentPatientMembershipScheme != null) {
            newBatchBill.setMembershipScheme(currentPatientMembershipScheme);
        }
        if (chiefHouseHolder != null) {
            newBatchBill.setChiefHouseHolder(chiefHouseHolder);
        }
        if (currentPatientFamily != null) {
            newBatchBill.setMemberFamily(currentPatientFamily);
        }

        newBatchBill.setInsId(batchBillId);
        newBatchBill.setDeptId(batchBillId);

        newBatchBill.setGrantTotal(total);
        newBatchBill.setTotal(total);
        newBatchBill.setDiscount(discount);
        newBatchBill.setBillTime(new Date());
        newBatchBill.setBillTotal(netTotal);
        newBatchBill.setBillDate(new Date());
        newBatchBill.setStaff(staff);
        newBatchBill.setToStaff(toStaff);
        newBatchBill.setCreatedAt(new Date());
        newBatchBill.setCreater(getSessionController().getLoggedUser());
        newBatchBill.setFromStaff(selectedCurrentlyWorkingStaff);

        getBillFacade().create(newBatchBill);
        setBatchBill(newBatchBill);

        double dbl = 0;
        double reminingCashPaid = cashPaid;
        int billCount = 1;
        for (Bill b : bills) {
            b.setBackwardReferenceBill(newBatchBill);
            if (billNumberByYear) {
                b.setDeptId(batchBillId + "/" + String.format("%02d", billCount));
            }
            billCount++;
            dbl += b.getNetTotal();

//            if (getSessionController().getDepartmentPreference().isPartialPaymentOfOpdBillsAllowed()) {
//                b.setCashPaid(reminingCashPaid);
//                if (reminingCashPaid > b.getTransSaleBillTotalMinusDiscount()) {
//                    b.setBalance(0.0);
//                    b.setNetTotal(b.getTransSaleBillTotalMinusDiscount());
//                } else {
//                    b.setBalance(b.getTotal() - b.getCashPaid());
//                    b.setNetTotal(reminingCashPaid);
//                }
//            }
            reminingCashPaid = reminingCashPaid - b.getNetTotal();
            getBillFacade().edit(b);

            newBatchBill.getForwardReferenceBills().add(b);
        }

        newBatchBill.setNetTotal(dbl);
        if (reminingCashPaid < 0) {
            newBatchBill.setBalance(Math.abs(reminingCashPaid));
        }

        // Initialize balance field for credit bills
        if (paymentMethod == PaymentMethod.Credit && newBatchBill.getBalance() <= 0.0) {
            double totalAmount = Math.abs(newBatchBill.getNetTotal());
            if (newBatchBill.getVat() != 0.0) {
                totalAmount += Math.abs(newBatchBill.getVat());
            }
            newBatchBill.setBalance(totalAmount);
        }

        newBatchBill.setCashBalance(reminingCashPaid);
        newBatchBill.setCashPaid(cashPaid);
        getBillFacade().edit(newBatchBill);

    }

    @Inject
    private BillSearch billSearch;

    public void cancellAll() {
        Bill tmp = new CancelledBill();
        tmp.setCreatedAt(new Date());
        tmp.setCreater(getSessionController().getLoggedUser());
        getBillFacade().create(tmp);

        Bill billedBill = null;
        for (Bill b : bills) {
            billedBill = b.getBackwardReferenceBill();
            getBillSearch().setBill((BilledBill) b);
            getBillSearch().setPaymentMethod(b.getPaymentMethod());
            getBillSearch().setComment("Batch Cancell");
            getBillSearch().cancelOpdBill();
        }

        tmp.copy(billedBill);
        tmp.setBilledBill(billedBill);

        WebUser wb = getCashTransactionBean().saveBillCashOutTransaction(tmp, getSessionController().getLoggedUser());
        getSessionController().setLoggedUser(wb);
    }

    private Bill saveBill(Department bt, Bill newBill) {
        return saveBill(bt, newBill, false);
    }

    /**
     * @param perDepartmentNumber true only for the "One OPD Bill For Each Department" mode.
     * It selects the number format with a delimiter after the institution code.
     */
    Bill saveBill(Department bt, Bill newBill, boolean perDepartmentNumber) {
        newBill.setBillType(BillType.OpdBill);
        newBill.setBillTypeAtomic(BillTypeAtomic.OPD_BILL_WITH_PAYMENT);
        newBill.setDepartment(getSessionController().getDepartment());
        newBill.setInstitution(getSessionController().getInstitution());
        newBill.setToDepartment(bt);
        newBill.setToInstitution(bt.getInstitution());
        newBill.setFromDepartment(getSessionController().getLoggedUser().getDepartment());
        newBill.setFromInstitution(getSessionController().getLoggedUser().getDepartment().getInstitution());
        newBill.setStaff(staff);
        newBill.setNeedSpecialAttention(needSpecialAttentionInOpdBilling);
        newBill.setToStaff(toStaff);
        newBill.setFromStaff(selectedCurrentlyWorkingStaff);
        newBill.setReferredBy(referredBy);
        newBill.setReferenceNumber(referralId);
        newBill.setReferredByInstitution(referredByInstitution);
        newBill.setCreditCompany(creditCompany);
        newBill.setCollectingCentre(collectingCentre);
        newBill.setIpOpOrCc("OP");
        newBill.setComments(comment);
        newBill.setIndication(indication);
        getBillBean().setPaymentMethodData(newBill, paymentMethod, getPaymentMethodData());
        newBill.setBillDate(new Date());
        newBill.setBillTime(new Date());
        newBill.setPatient(patient);

        if (currentPatientMembershipScheme != null) {
            newBill.setMembershipScheme(currentPatientMembershipScheme);
        }
        if (chiefHouseHolder != null) {
            newBill.setChiefHouseHolder(chiefHouseHolder);
        }
        if (currentPatientFamily != null) {
            newBill.setMemberFamily(currentPatientFamily);
        }

        if (localNumber != null) {
            newBill.setLocalNumber(localNumber);
        }
        if (paymentMethod == PaymentMethod.Credit) {
            String creditRefNo = paymentMethodData.getCredit().getReferenceNo();
            newBill.setReferenceNumber(creditRefNo);
        }
        if (paymentMethod == PaymentMethod.Card) {
            if (comment == null) {
                String cardComment = paymentMethodData.getCreditCard().getComment();
                newBill.setComments(cardComment);
            } else {
                newBill.setComments(comment);
            }
        }
        String deptId;

        boolean opdBillNumberGenerateStrategyForFromDepartmentAndToDepartmentCombination
                = configOptionApplicationController.getBooleanValueByKey("OPD Bill Number Generation Strategy - Separate Bill Number for fromDepartment, toDepartment and BillTypes", false);

        boolean opdBillNumberGenerateStrategySingleNumberForOpdAndInpatientInvestigationsAndServices
                = configOptionApplicationController.getBooleanValueByKey("OPD Bill Number Generation Strategy - Single Number for OPD and Inpatient Investigations and Services", false);

        if (opdBillNumberGenerateStrategyForFromDepartmentAndToDepartmentCombination && perDepartmentNumber) {
            deptId = getBillNumberGenerator().departmentBillNumberGeneratorYearlyByFromDepartmentAndToDepartmentWithDelimiters(bt, sessionController.getDepartment(), BillTypeAtomic.OPD_BILL_WITH_PAYMENT);
        } else if (opdBillNumberGenerateStrategyForFromDepartmentAndToDepartmentCombination) {
            deptId = getBillNumberGenerator().departmentBillNumberGeneratorYearlyByFromDepartmentAndToDepartment(bt, sessionController.getDepartment(), BillTypeAtomic.OPD_BILL_WITH_PAYMENT);
        } else if (opdBillNumberGenerateStrategySingleNumberForOpdAndInpatientInvestigationsAndServices) {
            List<BillTypeAtomic> opdAndInpatientBills = BillTypeAtomic.findOpdAndInpatientServiceAndInvestigationIndividualBillTypes();
            deptId = getBillNumberGenerator().departmentBillNumberGeneratorYearly(sessionController.getDepartment(), opdAndInpatientBills);
        } else {
            deptId = getBillNumberGenerator().departmentBillNumberGeneratorYearly(bt, BillTypeAtomic.OPD_BILL_WITH_PAYMENT);
        }

//        newBill.setMembershipScheme(membershipSchemeController.fetchPatientMembershipScheme(patient, getSessionController().getApplicationPreference().isMembershipExpires()));
        newBill.setPaymentScheme(getPaymentScheme());
        newBill.setPaymentMethod(paymentMethod);
        newBill.setCreatedAt(new Date());
        newBill.setCreater(getSessionController().getLoggedUser());

        //SETTING INS ID
        recurseCount = 0;

        newBill.setInsId(deptId);
        newBill.setDeptId(deptId);

        if (newBill.getId() == null) {
            // Initialize balance field for credit bills before creating
            if (paymentMethod == PaymentMethod.Credit) {
                double totalAmount = Math.abs(newBill.getNetTotal());
                if (newBill.getVat() != 0.0) {
                    totalAmount += Math.abs(newBill.getVat());
                }
                newBill.setBalance(totalAmount);
            }
            getFacade().create(newBill);
        } else {
            getFacade().edit(newBill);
        }

        switch (sessionController.getDepartmentPreference().getOpdTokenNumberGenerationStrategy()) {
            case NO_TOKEN_GENERATION:
                newBill.setSessionId(null);
                break;
            case BILLS_BY_DEPARTMENT:
                newBill.setSessionId(getBillNumberGenerator().generateDailyBillNumberForOpd(newBill.getDepartment()));
                break;
            case BILLS_BY_DEPARTMENT_AND_CATEGORY:
                newBill.setSessionId(getBillNumberGenerator().generateDailyBillNumberForOpd(newBill.getDepartment(), newBill.getCategory()));
                break;
            case BILLS_BY_DEPARTMENT_CATEGORY_AND_FROMSTAFF:
                newBill.setSessionId(getBillNumberGenerator().generateDailyBillNumberForOpd(newBill.getDepartment(), newBill.getCategory(), newBill.getFromStaff()));
                break;
        }

        if (newBill.getId() == null) {
            getFacade().create(newBill);
        } else {
            getFacade().edit(newBill);
        }

        return newBill;

    }

    private Bill saveBill(Department bt, Category cat, Bill newBill) {
        newBill.setBillType(BillType.OpdBill);
        newBill.setBillTypeAtomic(BillTypeAtomic.OPD_BILL_WITH_PAYMENT);

//        newBill.setCategory(cat);
        newBill.setDepartment(getSessionController().getDepartment());
        newBill.setInstitution(getSessionController().getInstitution());
        newBill.setToDepartment(bt);
        newBill.setToInstitution(bt.getInstitution());

        newBill.setFromDepartment(getSessionController().getLoggedUser().getDepartment());
        newBill.setFromInstitution(getSessionController().getLoggedUser().getDepartment().getInstitution());

        newBill.setStaff(staff);
        newBill.setToStaff(toStaff);
        newBill.setFromStaff(selectedCurrentlyWorkingStaff);

        newBill.setReferredBy(referredBy);
        newBill.setReferenceNumber(referralId);
        newBill.setReferredByInstitution(referredByInstitution);

        newBill.setCreditCompany(creditCompany);
        newBill.setCollectingCentre(collectingCentre);
        
        newBill.setNeedSpecialAttention(needSpecialAttentionInOpdBilling);
        
        newBill.setComments(comment);
        newBill.setIndication(indication);
        newBill.setIpOpOrCc("OP");

        getBillBean().setPaymentMethodData(newBill, paymentMethod, getPaymentMethodData());

        newBill.setBillDate(new Date());
        newBill.setBillTime(new Date());
        newBill.setPatient(patient);

//        newBill.setMembershipScheme(membershipSchemeController.fetchPatientMembershipScheme(patient, getSessionController().getApplicationPreference().isMembershipExpires()));
        newBill.setPaymentScheme(getPaymentScheme());
        newBill.setPaymentMethod(paymentMethod);
        newBill.setCreatedAt(new Date());
        newBill.setCreater(getSessionController().getLoggedUser());

        //SETTING INS ID
        recurseCount = 0;
        String insId = generateBillNumberInsId(newBill);

        if (insId.equals("")) {
            return null;
        }
        newBill.setInsId(insId);
        if (newBill.getId() == null) {
            // Initialize balance field for credit bills before creating
            if (paymentMethod == PaymentMethod.Credit) {
                double totalAmount = Math.abs(newBill.getNetTotal());
                if (newBill.getVat() != 0.0) {
                    totalAmount += Math.abs(newBill.getVat());
                }
                newBill.setBalance(totalAmount);
            }
            getFacade().create(newBill);
        } else {
            getFacade().edit(newBill);
        }

        String deptId;
        if (configOptionApplicationController.getBooleanValueByKey("OPD Bill Number Generation Strategy - Separate Bill Number for fromDepartment, toDepartment and BillTypes", false)) {
            deptId = getBillNumberGenerator().departmentBillNumberGeneratorYearlyByFromDepartmentAndToDepartmentWithDelimiters(newBill.getToDepartment(), sessionController.getDepartment(), BillTypeAtomic.OPD_BILL_WITH_PAYMENT);
        } else {
            deptId = getBillNumberGenerator().departmentBillNumberGenerator(newBill.getDepartment(), newBill.getToDepartment(), newBill.getBillType(), BillClassType.BilledBill);
        }
        newBill.setDeptId(deptId);

        newBill.setSessionId(getBillNumberGenerator().generateDailyBillNumberForOpd(newBill.getDepartment()));

        if (currentPatientMembershipScheme != null) {
            newBill.setMembershipScheme(currentPatientMembershipScheme);
        }
        if (chiefHouseHolder != null) {
            newBill.setChiefHouseHolder(chiefHouseHolder);
        }
        if (currentPatientFamily != null) {
            newBill.setMemberFamily(currentPatientFamily);
        }

        if (newBill.getId() == null) {
            getFacade().create(newBill);
        } else {
            getFacade().edit(newBill);
        }
        return newBill;

    }

    int recurseCount = 0;

    private String generateBillNumberInsId(Bill bill) {
        String insId = getBillNumberGenerator().institutionBillNumberGenerator(bill.getInstitution(), bill.getToDepartment(), bill.getBillType(), BillClassType.BilledBill, BillNumberSuffix.NONE);
        return insId;
    }

    private boolean checkPatientAgeSex() {
        if (getPatient().getPerson().getName() == null || getPatient().getPerson().getName().trim().isEmpty() || getPatient().getPerson().getSex() == null || getPatient().getPerson().getDob() == null) {
            JsfUtil.addErrorMessage("Can not bill without Patient Name, Age or Sex.");
            return true;
        }
        if (!Person.checkAgeSex(getPatient().getPerson().getDob(), getPatient().getPerson().getSex(), getPatient().getPerson().getTitle())) {
            JsfUtil.addErrorMessage("Mismatch in Title and Gender. Please Check the Title, Age and Sex");
            return true;
        }
        return false;
    }

    /**
     * Calculates the total value for the selected payment method in a
     * ComponentDetail. This helper method centralizes the logic for extracting
     * the correct payment total based on the selected payment method,
     * preventing code duplication and ensuring consistent handling across
     * different parts of the billing process.
     *
     * @param cd ComponentDetail containing payment method selection and data
     * @return Total value for the selected payment method, or 0.0 if
     * invalid/null
     */
    private double calculateSelectedPaymentTotal(ComponentDetail cd) {
        if (cd == null || cd.getPaymentMethodData() == null || cd.getPaymentMethod() == null) {
            return 0.0;
        }

        switch (cd.getPaymentMethod()) {
            case Cash:
                return cd.getPaymentMethodData().getCash().getTotalValue();
            case Card:
                return cd.getPaymentMethodData().getCreditCard().getTotalValue();
            case Cheque:
                return cd.getPaymentMethodData().getCheque().getTotalValue();
            case ewallet:
                return cd.getPaymentMethodData().getEwallet().getTotalValue();
            case PatientDeposit:
                return cd.getPaymentMethodData().getPatient_deposit().getTotalValue();
            case Slip:
                return cd.getPaymentMethodData().getSlip().getTotalValue();
            case Staff:
                return cd.getPaymentMethodData().getStaffCredit().getTotalValue();
            case Staff_Welfare:
                return cd.getPaymentMethodData().getStaffWelfare().getTotalValue();
            case Credit:
                return cd.getPaymentMethodData().getCredit().getTotalValue();
            case OnlineSettlement:
                return cd.getPaymentMethodData().getOnlineSettlement().getTotalValue();
            case IOU:
                return cd.getPaymentMethodData().getIou().getTotalValue();
            case YouOweMe:
                // YouOweMe maps to the same IOU field in PaymentMethodData
                return cd.getPaymentMethodData().getIou().getTotalValue();
            default:
                // Return 0.0 for unexpected or unsupported payment methods
                return 0.0;
        }
    }

    @Override
    public double calculatRemainForMultiplePaymentTotal() {
        if (paymentMethod == PaymentMethod.MultiplePaymentMethods) {
            double multiplePaymentMethodTotalValue = 0.0;
            for (ComponentDetail cd : paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                if (cd == null) {
                    continue;
                }
                if (cd.getPaymentMethodData() != null && cd.getPaymentMethod() != null) {
                    // Only add the value from the selected payment method for this ComponentDetail
                    multiplePaymentMethodTotalValue += calculateSelectedPaymentTotal(cd);
                }
            }
            remainAmount = netTotal - multiplePaymentMethodTotalValue;
            return netTotal - multiplePaymentMethodTotalValue;

        }
        remainAmount = total;
        return total;
    }

    @Override
    public void recieveRemainAmountAutomatically() {
        remainAmount = calculatRemainForMultiplePaymentTotal();
        if (paymentMethod == PaymentMethod.MultiplePaymentMethods) {
            // Guard against empty component list
            if (paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().isEmpty()) {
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
                        pm.getPaymentMethodData().getCash().setTotalValue(remainAmount);
                    }
                    break;
                case Card:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getCreditCard().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getCreditCard().setTotalValue(remainAmount);
                    }
                    break;
                case Cheque:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getCheque().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getCheque().setTotalValue(remainAmount);
                    }
                    break;
                case Slip:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getSlip().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getSlip().setTotalValue(remainAmount);
                    }
                    break;
                case ewallet:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getEwallet().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getEwallet().setTotalValue(remainAmount);
                    }
                    break;
                case PatientDeposit:
                    if (patient != null) {
                        pm.getPaymentMethodData().getPatient_deposit().setPatient(patient);
                        PatientDeposit pd = patientDepositController.checkDepositOfThePatient(patient, sessionController.getDepartment());
                        pm.getPaymentMethodData().getPatient_deposit().setPatientDepost(pd);
                        // Only set if user hasn't already entered a value
                        if (pm.getPaymentMethodData().getPatient_deposit().getTotalValue() == 0.0) {
                            if (remainAmount >= pm.getPaymentMethodData().getPatient_deposit().getPatientDepost().getBalance()) {
                                pm.getPaymentMethodData().getPatient_deposit().setTotalValue(pm.getPaymentMethodData().getPatient_deposit().getPatientDepost().getBalance());
                            } else {
                                pm.getPaymentMethodData().getPatient_deposit().setTotalValue(remainAmount);
                            }
                        }
                    }

                    break;
                case Credit:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getCredit().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getCredit().setTotalValue(remainAmount);
                    }
                    break;
                case Staff:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getStaffCredit().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getStaffCredit().setTotalValue(remainAmount);
                    }
                    break;
                case Staff_Welfare:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getStaffWelfare().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getStaffWelfare().setTotalValue(remainAmount);
                    }
                    break;
                case OnlineSettlement:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getOnlineSettlement().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getOnlineSettlement().setTotalValue(remainAmount);
                    }
                    break;
                case IOU:
                    // Only set if user hasn't already entered a value
                    if (pm.getPaymentMethodData().getIou().getTotalValue() == 0.0) {
                        pm.getPaymentMethodData().getIou().setTotalValue(remainAmount);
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

    private boolean errorCheck() {
        try {
            if (isPatientRetiredInDb(getPatientFacade(), getPatient())) {
                JsfUtil.addErrorMessage(PATIENT_RETIRED_MESSAGE);
                return true;
            }
        } catch (RuntimeException e) {
            java.util.logging.Logger.getLogger(getClass().getName()).log(java.util.logging.Level.WARNING, "Patient retired check failed", e);
            JsfUtil.addErrorMessage("The patient could not be checked. Try again.");
            return true;
        }
        if (getLstBillEntries().isEmpty()) {
            JsfUtil.addErrorMessage("No Items are added to the bill to settle");
            return true;
        }
        for (BillFeeBundleEntry bfbe : getBillFeeBundleEntrys()) {
            BillFee sf = bfbe.getSelectedBillFee();
            if (sf != null && sf.isCollectedByDoctorAtBilling()) {
                if (!isFeeCollectedByDoctorAllowed()) {
                    sf.setCollectedByDoctorAtBilling(false);
                    calTotals();
                    JsfUtil.addErrorMessage("Collected by Doctor is no longer allowed. Review the fees and settle again.");
                    return true;
                }
                if (!canFeeBeCollectedByDoctor(sf)) {
                    sf.setCollectedByDoctorAtBilling(false);
                    calTotals();
                    JsfUtil.addErrorMessage("Only a doctor fee can be marked as collected by the doctor.");
                    return true;
                }
            }
        }
        if (getPatient() == null) {
            JsfUtil.addErrorMessage("New Patient is NULL. Programming Error. Contact Developer.");
            return true;
        }

        if (getPatient().isBlacklisted()) {
            JsfUtil.addErrorMessage("This patient is blacklisted from the system. Can't Bill.");
            return true;
        }

        if (getPatient().getPerson() == null) {
            JsfUtil.addErrorMessage("New Patient's Person is NULL. Programming Error. Contact Developer.");
            return true;
        }

        if (configOptionApplicationController.getBooleanValueByKey("OPD Billing - Need Patient Title To Save Patient.", true)) {
            if (getPatient().getPerson().getTitle() == null) {
                JsfUtil.addErrorMessage("Please select title");
                return true;
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("OPD Billing - Need Patient Name To Save Patient.", true)) {
            if (getPatient().getPerson().getName() == null || getPatient().getPerson().getName().trim().equals("")) {
                JsfUtil.addErrorMessage("Can not bill without a name for the Patient !");
                return true;
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("OPD Billing - Need Patient Gender To Save Patient.", true)) {
            if (getPatient().getPerson().getSex() == null) {
                JsfUtil.addErrorMessage("Please select gender");
                return true;
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("OPD Billing - Need Patient Age to Save Patient.", true)) {
            if (getPatient().getPerson().getDob() == null) {
                JsfUtil.addErrorMessage("Please select patient date of birth");
                return true;
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("OPD Billing - Need Patient Phone Number to save Patient.", true)) {
            if (!sessionController.getDepartmentPreference().isOpdSettleWithoutPatientPhoneNumber()) {
                if (getPatient().getPerson().getPhone() == null || getPatient().getPerson().getPhone().trim().isEmpty()) {
                    JsfUtil.addErrorMessage("Please enter phone number.");
                    return true;
                }
                if (getPatient().getPerson().getPhone().trim().equals("")) {
                    JsfUtil.addErrorMessage("Please Enter a Phone Number");
                    return true;
                }
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("OPD Billing - Need Patient Mail to save Patient.", false)) {
            String email = getPatient().getPerson().getEmail();
            if (email == null || email.trim().isEmpty()) {
                JsfUtil.addErrorMessage("Please enter patient email.");
                return true;
            }
            if (!CommonFunctions.isValidEmail(email.trim())) {
                JsfUtil.addErrorMessage("Please enter a valid patient email.");
                return true;
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("OPD Billing - Need Patient NIC to save Patient.", false)) {
            if (getPatient().getPerson().getNic() == null || getPatient().getPerson().getNic().trim().isEmpty()) {
                JsfUtil.addErrorMessage("Please enter patient NIC.");
                return true;
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("OPD Billing - Need Patient Address to save Patient.", false)) {
            if (getPatient().getPerson().getAddress() == null || getPatient().getPerson().getAddress().trim().isEmpty()) {
                JsfUtil.addErrorMessage("Please enter patient address.");
                return true;
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("OPD Billing - Need Patient Area to save Patient.", false)) {
            if (sessionController.getDepartmentPreference().isNeedAreaForPatientRegistration()) {
                if (getPatient().getPerson().getArea() == null || getPatient().getPerson().getArea().getName().trim().isEmpty()) {
                    JsfUtil.addErrorMessage("Please select patient area.");
                    return true;
                }
            }
        }

        if (getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Select Payment Method");
            return true;
        }

        if (!configOptionApplicationController.getBooleanValueByKey("Allowing the use of expired payment schemes", true)) {
            if (paymentScheme != null && paymentScheme.getExpired()) {
                Date expiredDate = paymentScheme.getExpiryDate();
                SimpleDateFormat formatter = new SimpleDateFormat("yyyy.MM.dd hh.mm a");
                String formattedDate = formatter.format(expiredDate);
                paymentScheme = null;
                cashPaid = 0.0;
                listnerForPaymentMethodChange();
                JsfUtil.addErrorMessage("The selected discount scheme has expired since " + formattedDate);
                return true;
            }
        }

        if (!sessionController.getDepartmentPreference().isOpdSettleWithoutReferralDetails()) {
            if (referredBy == null && referredByInstitution == null) {
                JsfUtil.addErrorMessage("Please Select a Referring Doctor or a Referring Institute. It is Required for Investigations.");
                return true;
            }
        }

        if (!sessionController.getDepartmentPreference().getCanSettleOpdBillWithInvestigationsWithoutReferringDoctor()) {
            for (BillEntry be : getLstBillEntries()) {
                if (be.getBillItem().getItem() instanceof Investigation) {
                    if (referredBy == null && referredByInstitution == null) {
                        JsfUtil.addErrorMessage("Please Select a Referring Doctor or a Referring Institute. It is Required for Investigations.");
                        return true;
                    }
                }
            }
        }

        if (!sessionController.getDepartmentPreference().isOpdSettleWithoutCashTendered()) {
            if (getPaymentMethod() == PaymentMethod.Cash) {
                if (getStrTenderedValue() == null) {
                    JsfUtil.addErrorMessage("Please Enter Tendered Amount");
                    return true;
                }
                if (cashPaid < (vat + netTotal)) {
                    JsfUtil.addErrorMessage("Please Enter Correct Tendered Amount");
                    return true;
                }
            }

        }

        boolean checkAge = false;
        for (BillEntry be : getLstBillEntries()) {
            if (be.getBillItem().getItem().getDepartment().getDepartmentType() == DepartmentType.Lab) {
                checkAge = true;
                break;
            }
        }

        if (checkAge && checkPatientAgeSex()) {
            return true;
        }

        if (getPaymentSchemeController().checkPaymentMethodError(paymentMethod, getPaymentMethodData())) {
            return true;
        }

        if (paymentMethod == PaymentMethod.PatientDeposit) {
//            if (!getPatient().getHasAnAccount()) {
//                JsfUtil.addErrorMessage("Patient has not account. Can't proceed with Patient Deposits");
//                return true;
//            }
            double creditLimitAbsolute = 0.0;
//            if (getPatient().getCreditLimit() == null) {
//                creditLimitAbsolute = 0.0;
//            } else {
//                creditLimitAbsolute = Math.abs(getPatient().getCreditLimit());
//            }
//
            double runningBalance;
//            if (getPatient().getRunningBalance() != null) {
//                runningBalance = getPatient().getRunningBalance();
//            } else {
//                runningBalance = 0.0;
//            }
            PatientDeposit pd = patientDepositController.getDepositOfThePatient(getPatient(), sessionController.getDepartment());
            runningBalance = pd.getBalance();
            double availableForPurchase = runningBalance + creditLimitAbsolute;

            if (netTotal > availableForPurchase) {
                JsfUtil.addErrorMessage("No Sufficient Patient Deposit");
                return true;
            }

        }

        String loyaltyError = loyaltyRedeemError();
        if (loyaltyError != null) {
            JsfUtil.addErrorMessage(loyaltyError);
            return true;
        }

        if (paymentMethod == PaymentMethod.Credit) {
            ComponentDetail cd = getPaymentMethodData().getCredit();
            if (cd.getInstitution() == null) {
                JsfUtil.addErrorMessage("Please select Credit Company");
                return true;
            }
            creditCompany = cd.getInstitution();
        }

        syncStaffSelectionFromPaymentDetails();

        if (paymentMethod == PaymentMethod.Staff) {
            if (toStaff == null) {
                JsfUtil.addErrorMessage("Please select Staff Member.");
                return true;
            }

            if (toStaff.getCurrentCreditValue() + netTotal > toStaff.getCreditLimitQualified()) {
                JsfUtil.addErrorMessage("No enough Credit.");
                return true;
            }
        }

        if (paymentMethod == PaymentMethod.Staff_Welfare) {
            if (toStaff == null) {
                JsfUtil.addErrorMessage("Please select Staff Member under welfare.");
                return true;
            }
            if (Math.abs(toStaff.getAnnualWelfareUtilized()) + netTotal > toStaff.getAnnualWelfareQualified()) {
                JsfUtil.addErrorMessage("No enough credit.");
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
                if (cd.getPaymentMethod().equals(PaymentMethod.PatientDeposit)) {
                    if (!getPatient().getHasAnAccount()) {
                        JsfUtil.addErrorMessage("Patient has not account. Can't proceed with Patient Deposits");
                        return true;
                    }
                    double creditLimitAbsolute = Math.abs(getPatient().getCreditLimit());
                    PatientDeposit pd = patientDepositController.checkDepositOfThePatient(patient, sessionController.getDepartment());
                    if (pd == null) {
                        JsfUtil.addErrorMessage("No Patient Deposit.");
                        return true;
                    }
                    double runningBalance = pd.getBalance();

                    double availableForPurchase = runningBalance + creditLimitAbsolute;

                    if (cd.getPaymentMethodData().getPatient_deposit().getTotalValue() > availableForPurchase) {

                        JsfUtil.addErrorMessage("No Sufficient Patient Deposit");
                        return true;
                    }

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
                } else if (cd.getPaymentMethod().equals(PaymentMethod.Staff_Welfare)) {
                    if (cd.getPaymentMethodData().getStaffWelfare().getTotalValue() == 0.0 || cd.getPaymentMethodData().getStaffWelfare().getToStaff() == null) {
                        JsfUtil.addErrorMessage("Please fill the Paying Amount and Staff Name");
                        return true;
                    }
                    Staff selectedStaff = cd.getPaymentMethodData().getStaffWelfare().getToStaff();
                    double proposedValue = cd.getPaymentMethodData().getStaffWelfare().getTotalValue();
                    double utilized = Math.abs(selectedStaff.getAnnualWelfareUtilized());
                    if (utilized + proposedValue > selectedStaff.getAnnualWelfareQualified()) {
                        JsfUtil.addErrorMessage("No enough credit.");
                        return true;
                    }
                }
                // Use helper method to get only the selected payment method's value
                multiplePaymentMethodTotalValue += calculateSelectedPaymentTotal(cd);
            }

            double differenceOfBillTotalAndPaymentValue = netTotal - multiplePaymentMethodTotalValue;
            differenceOfBillTotalAndPaymentValue = Math.abs(differenceOfBillTotalAndPaymentValue);

            if (differenceOfBillTotalAndPaymentValue != 0.0) {
                JsfUtil.addErrorMessage("The sum of multiple payments does not match the total of the bill.");
                return true;
            }

            if (cashPaid == 0.0) {
                setCashPaid(multiplePaymentMethodTotalValue);
            }
        }

        if (getSessionController().getApplicationPreference().isPartialPaymentOfOpdBillsAllowed()) {
            if (cashPaid == 0.0) {
                JsfUtil.addErrorMessage("Please enter the paid amount");
                return true;
            }

        }

        if (configOptionApplicationController.getBooleanValueByKey("OPD Bill - Show the Doctor Details", false)) {
            if (configOptionApplicationController.getBooleanValueByKey("Marking doctor is mandatory for OPD Billing.", false)) {
                if (selectedCurrentlyWorkingStaff == null) {
                    JsfUtil.addErrorMessage("Marking Doctor is Missing.");
                    return true;
                }
            }
        }

        for (BillEntry be : getLstBillEntries()) {
            if (be.getBillItem() == null || be.getBillItem().getItem() == null) {
                continue;
            }
            if (!be.getBillItem().getItem().isRequestForQuentity()) {
                continue;
            }
            String itemName = be.getBillItem().getItem().getName();
            Double qty = be.getBillItem().getQty();
            if (qty == null) {
                JsfUtil.addErrorMessage("Quantity is missing for item: " + itemName);
                return true;
            }
            if (qty <= 0) {
                JsfUtil.addErrorMessage("Quantity must be a positive value for item: " + itemName);
                return true;
            }
            if (qty % 1 != 0) {
                JsfUtil.addErrorMessage("Quantity cannot be a decimal value for item: " + itemName);
                return true;
            }
        }

        return false;
    }

    private void syncStaffSelectionFromPaymentDetails() {
        if (paymentMethod == null) {
            return;
        }
        if (paymentMethodData == null) {
            return;
        }
        if (toStaff != null) {
            return;
        }
        if (paymentMethod != PaymentMethod.Staff && paymentMethod != PaymentMethod.Staff_Welfare) {
            return;
        }
        ComponentDetail staffComponent = paymentMethod == PaymentMethod.Staff
                ? paymentMethodData.getStaffCredit()
                : paymentMethodData.getStaffWelfare();
        if (staffComponent != null && staffComponent.getToStaff() != null) {
            setToStaff(staffComponent.getToStaff());
        }
    }

    public PaymentSchemeController getPaymentSchemeController() {
        return paymentSchemeController;
    }

    public void setPaymentSchemeController(PaymentSchemeController paymentSchemeController) {
        this.paymentSchemeController = paymentSchemeController;
    }

    @EJB
    BillSessionFacade billSessionFacade;
    @Inject
    ServiceSessionFunctions serviceSessionBean;

    public List<BillSession> getBillSessions() {
        return billSessions;
    }

    public void fillBillSessions() {
        if (lastBillItem != null && lastBillItem.getItem() != null) {
            billSessions = getServiceSessionBean().getBillSessions(lastBillItem.getItem(), getSessionDate());
        } else if (billSessions == null || !billSessions.isEmpty()) {
            billSessions = new ArrayList<>();
        }
    }

    public void fillBillSessionsLstner() {
        if (lastBillItem != null && lastBillItem.getItem() != null) {
            billSessions = getServiceSessionBean().getBillSessions(lastBillItem.getItem(), getSessionDate());
        } else if (billSessions == null || !billSessions.isEmpty()) {
            billSessions = new ArrayList<>();
        }
    }

    public ServiceSessionFunctions getServiceSessionBean() {
        return serviceSessionBean;
    }

    public void setServiceSessionBean(ServiceSessionFunctions serviceSessionBean) {
        this.serviceSessionBean = serviceSessionBean;
    }

    public BillSessionFacade getBillSessionFacade() {
        return billSessionFacade;
    }

    public void setBillSessionFacade(BillSessionFacade billSessionFacade) {
        this.billSessionFacade = billSessionFacade;
    }

    public void setBillSessions(List<BillSession> billSessions) {
        this.billSessions = billSessions;
    }

    public void addToBill() {
        schemeDiscountWithheld = false;
        if (getCurrentBillItem() == null) {
            JsfUtil.addErrorMessage("Nothing to add");
            return;
        }
        if (getCurrentBillItem().getItem() == null) {
            JsfUtil.addErrorMessage("Please select an Item");
            return;
        }

        if (getCurrentBillItem().getItem().getDepartment() == null) {
            JsfUtil.addErrorMessage("Please set Department to Item");
            return;
        }

        if (getCurrentBillItem().getItem().getCategory() == null) {
            JsfUtil.addErrorMessage("Please set Category to Item");
            return;
        }

        if (getCurrentBillItem().getItem().isAllowedForBillingPriority()) {
            if (currentBillItemPriority == null) {
                currentBillItemPriority = Priority.NORMAL;
            }
        } else {
            currentBillItemPriority = null;
        }

        if (getCurrentBillItem().getItem().isRequestForQuentity()) {
            if (getCurrentBillItemQty() == null || getCurrentBillItemQty() == 0.0) {
                setCurrentBillItemQty(null);
                JsfUtil.addErrorMessage("Quentity is Missing ..! ");
                return;
            }
            if (getCurrentBillItemQty() < 0) {
                setCurrentBillItemQty(null);
                JsfUtil.addErrorMessage("Quantity cannot be negative. Please enter a positive value.");
                return;
            }
            if (getCurrentBillItemQty() % 1 != 0) {
                JsfUtil.addErrorMessage("Quantity cannot be a decimal value. Please enter a whole number.");
                return;
            }
        } else {
            setCurrentBillItemQty(1.0);
        }

        for (BillEntry bi : lstBillEntries) {
            if (bi.getBillItem() != null && getCurrentBillItem() != null && getCurrentBillItem().getItem() != null && bi.getBillItem().getItem().equals(getCurrentBillItem().getItem())) {
                JsfUtil.addErrorMessage("Can't select same item " + getCurrentBillItem().getItem());
                setCurrentBillItem(null);
                setCurrentBillItemQty(null);
                return;
            }
        }

        BillItem bi = new BillItem();
        bi.copy(getCurrentBillItem());
        bi.setTmpQty(getCurrentBillItemQty());
        if (getCurrentBillItem().getItem().isAllowedForBillingPriority()) {
            bi.setPriority(currentBillItemPriority);
        } else {
            bi.setPriority(null);
        }
        bi.setSessionDate(sessionDate);
        lastBillItem = bi;
        BillEntry addingEntry = new BillEntry();
        addingEntry.setBillItem(bi);
        List<BillComponent> currentBillComponents = getBillBean().billComponentsFromBillItem(bi);
        addingEntry.setLstBillComponents(currentBillComponents);

        List<BillFee> allBillFees;

        // Department-based billing functionality is now active and operational
        boolean addAllBillFees = configOptionApplicationController.getBooleanValueByKey("OPD Bill Fees are the same for all departments, institutions and sites for " + sessionController.getDepartment().getName(), true);
        boolean siteBasedBillFees = configOptionApplicationController.getBooleanValueByKey("OPD Bill Fees are based on the site for " + sessionController.getDepartment().getName(), false);
        boolean departmentBasedBillFees = configOptionApplicationController.getBooleanValueByKey("OPD Bill Fees are based on the department for " + sessionController.getDepartment().getName(), false);

        if (addAllBillFees) {
            allBillFees = getBillBean().billFeefromBillItem(bi);
        } else if (siteBasedBillFees) {
            allBillFees = getBillBean().forInstitutionBillFeesFromBillItem(bi, sessionController.getDepartment().getSite());
        } else if (departmentBasedBillFees) {
            allBillFees = getBillBean().forDepartmentBillFeefromBillItem(bi, sessionController.getDepartment());
        } else {
            allBillFees = getBillBean().billFeefromBillItem(bi);
        }

        if (allBillFees == null || allBillFees.isEmpty()) {
            JsfUtil.addErrorMessage("Item Fees is Missing ..! ");
            return;
        }

        List<BillFeeBundleEntry> billItemBillFeeBundleEntries = getBillBean().bundleFeesByName(allBillFees);

        if (billItemBillFeeBundleEntries == null || billItemBillFeeBundleEntries.isEmpty()) {
            getLstBillEntries().remove(addingEntry);
            JsfUtil.addErrorMessage("Item Fees is Missing ..! ");
            return;
        }

        addingEntry.setLstBillFees(allBillFees);

        getBillFeeBundleEntrys().addAll(billItemBillFeeBundleEntries);

        addStaffToBillFees(addingEntry.getLstBillFees());

        //addingEntry.setLstBillSessions(getBillBean().billSessionsfromBillItem(bi));
        getLstBillEntries().add(addingEntry);

        bi.setRate(getBillBean().billItemRate(addingEntry));
        bi.setNetValue(bi.getRate() * bi.getQty());

        if (bi.getItem().isVatable()) {
            bi.setVat(bi.getNetValue() * bi.getItem().getVatPercentage() / 100);
        }

        bi.setVatPlusNetValue(bi.getNetValue() + bi.getVat());

        if (bi.getNetValue() == 0.0) {
            if (!bi.getItem().isUserChangable()) {
                addingEntry.getLstBillFees().removeAll(allBillFees);
                addingEntry.getLstBillComponents().addAll(currentBillComponents);
                getLstBillEntries().remove(addingEntry);

                JsfUtil.addErrorMessage("Item Fee is Zero ..! ");
                return;
            }
        }

        calTotals();

        // Previously the system blocked adding items with a zero value. This
        // restriction prevented recording fees that intentionally have no
        // charge. Issue #12544 requires allowing such entries, so the check for
        // a zero net value is removed. Items with a value of 0 are now
        // permitted and will be processed like any other item.
        clearBillItemValues();
        boolean clearItemAfterAddingToOpdBill = configOptionApplicationController.getBooleanValueByKey("Clear Item After Adding To Opd Bill", true);
        if (clearItemAfterAddingToOpdBill) {
            setItemLight(null);
        } else {
            setItemLight(itemLight);
        }

        setCurrentBillItemQty(null);
        currentBillItemPriority = null;
        JsfUtil.addSuccessMessage("Added");
    }

    private void addStaffToBillFees(List<BillFee> tmpBfs) {
        if (tmpBfs == null) {
            return;
        }
        if (tmpBfs.isEmpty()) {
            return;
        }
        if (getCurrentlyWorkingStaff().isEmpty()) {
            return;
        }

        for (BillFee bf : tmpBfs) {
            if (bf.getFee() == null) {
                continue;
            }
            if (bf.getFee().getFeeType() == null) {
                continue;
            }

            if (bf.getFee().getFeeType() == FeeType.Staff) {
                if (bf.getFee().getStaff() == null) {
                    if (bf.getFee().getSpeciality() != null) {
                        boolean staffSet = false;
                        for (Staff s : currentlyWorkingStaff) {
                            if (bf.getFee().getSpeciality().equals(s.getSpeciality())) {
                                bf.setStaff(s);
                                staffSet = true;
                                break;
                            }
                        }
                        if (!staffSet) {
                        }
                    } else {
                        bf.setStaff(getSelectedCurrentlyWorkingStaff());
                    }
                } else {
                }
            }
        }
    }

    public void clearBillItemValues() {
        currentBillItem = null;
        lstBillComponents = null;
        lstBillFees = null;
        lstBillItems = null;
        currentBillItemQty = null;
    }

    private void clearBillValues() {
        setPatient(null);
//        setReferredBy(null);  // Commented out to preserve doctor selection across bills
        payments = null;
//        setReferredByInstitution(null);
        setReferralId(null);
        setSessionDate(null);
        setCreditCompany(null);
        setCollectingCentre(null);
        setBills(null);
        setPaymentScheme(null);
        paymentMethod = PaymentMethod.Cash;
        paymentMethodData = null;
        currentBillItem = null;
        setLstBillComponents(null);
        setLstBillEntries(null);
        setLstBillFees(null);
        setBillFeeBundleEntrys(null);
        setStaff(null);
        setToStaff(null);
        setComment(null);
        setIndication(null);
        lstBillEntries = new ArrayList<>();
        setForeigner(false);
        setSessionDate(Calendar.getInstance().getTime());
        calTotals();

        setCashPaid(0.0);
        setDiscount(0.0);
        setCashBalance(0.0);

        setStrTenderedValue("");
//        currentlyWorkingStaff = null;  // Commented out to preserve doctor list across bills
        fromOpdEncounter = false;
        opdEncounterComments = "";
        patientSearchTab = 0;
        token = null;
        billSettlingStarted = false;
        schemeDiscountWithheld = false;
    }

    private void clearBillValuesForMember() {
        setPatient(null);
//        setReferredBy(null);  // Commented out to preserve doctor selection across bills
//        setReferredByInstitution(null);
        setReferralId(null);
        setSessionDate(null);
        setCreditCompany(null);
        setCollectingCentre(null);
        setBills(null);
        setPaymentScheme(null);
        paymentMethod = PaymentMethod.Cash;
        paymentMethodData = null;
        currentBillItem = null;
        setLstBillComponents(null);
        setLstBillEntries(null);
        setLstBillFees(null);
        setBillFeeBundleEntrys(null);
        setStaff(null);
        setToStaff(null);
        setComment(null);
        setIndication(null);
        lstBillEntries = new ArrayList<>();
        setForeigner(false);
        setSessionDate(Calendar.getInstance().getTime());
        calTotals();

        setCashPaid(0.0);
        setDiscount(0.0);
        setCashBalance(0.0);
        setStrTenderedValue("");
        fromOpdEncounter = false;
        opdEncounterComments = "";
        patientSearchTab = 1;
    }

    public PriceMatrixController getPriceMatrixController() {
        return priceMatrixController;
    }

    public void setPriceMatrixController(PriceMatrixController priceMatrixController) {
        this.priceMatrixController = priceMatrixController;
    }

    public void calTotals() {
        if (paymentMethod == null) {
            return;
        }
        
        foreigner = getPatient().getPerson().isForeigner();
        
        double billDiscount = 0.0;
        double billGross = 0.0;
        double billNet = 0.0;
        double billVat = 0.0;
        // A flat rate scheme (#26591): one rate for the whole OPD bill, chosen by its gross total.
        // Inpatient service bills share this controller and do not use it.
        boolean flatRate = patientEncounter == null && flatRateDiscountService.isFlatRateApplied(paymentScheme);
        PaymentSchemeDiscount flatRateOfBill = flatRate ? flatRateOfBillEntries() : null;
        for (BillEntry be : getLstBillEntries()) {

            double entryGross = 0.0;
            double entryDis = 0.0;
            double entryNet = 0.0;
            double entryVat = 0.0;
            double entryVatPlusNet = 0.0;

            BillItem bi = be.getBillItem();

            for (BillFee bf : be.getLstBillFees()) {

                boolean needToAdd = billFeeIsThereAsSelectedInBillFeeBundle(bf);
                if (needToAdd) {
                    Institution creditCompany = null;
                    Department department = null;
                    Item item = null;
                    PriceMatrix priceMatrix = null;
                    Category category = null;

                    if (bf.getBillItem() != null && bf.getBillItem().getItem() != null) {
                        department = bf.getBillItem().getItem().getDepartment();
                        item = bf.getBillItem().getItem();
                    }

                    if (flatRate) {
                        // No department or credit company rate.
                        priceMatrix = flatRateOfBill;
                    } else if(paymentMethod == PaymentMethod.Credit){
                        if(paymentMethodData != null && paymentMethodData.getCredit() != null && paymentMethodData.getCredit().getInstitution() != null){
                            creditCompany = paymentMethodData.getCredit().getInstitution();
                            priceMatrix = getPriceMatrixController().getPaymentSchemeDiscount(paymentMethod, paymentScheme, creditCompany, item);
                        }
                    }else{
                        priceMatrix = getPriceMatrixController().getPaymentSchemeDiscount(paymentMethod, paymentScheme, department, item);
                    }
                        
                    if (schemeDiscountWithheld) {
                        // Bill gross is below the scheme minimum bill value: no discount at all, also no credit company discount (#26449).
                        priceMatrix = null;
                    }

                    getBillBean().setBillFees(bf, isForeigner(), paymentMethod, paymentScheme,
                            schemeDiscountWithheld || flatRate ? null : getCreditCompany(), priceMatrix);

                    if (bf.getBillItem().getItem().isVatable()) {
                        if (!(bf.getFee().getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null)) {
                            bf.setFeeVat(bf.getFeeValue() * bf.getBillItem().getItem().getVatPercentage() / 100);
                            bf.setFeeVat(roundOff(bf.getFeeVat()));
                        }
                    }
                    bf.setFeeVatPlusValue(bf.getFeeValue() + bf.getFeeVat());

                    // A fee the doctor collects from the patient is not paid at the counter (#25731).
                    if (bf.isCollectedByDoctorAtBilling()) {
                        continue;
                    }

                    entryGross += bf.getFeeGrossValue();
                    entryNet += bf.getFeeValue();
                    entryDis += bf.getFeeDiscount();
                    entryVat += bf.getFeeVat();
                    entryVatPlusNet += bf.getFeeVatPlusValue();

                }
            }

            bi.setDiscount(entryDis);
            bi.setGrossValue(entryGross);
            bi.syncRateWithGrossValue();
            bi.setNetValue(entryNet);
            bi.setVat(entryVat);
            bi.setVatPlusNetValue(roundOff(entryVatPlusNet));

            billGross += bi.getGrossValue();
            billNet += bi.getNetValue();
            billDiscount += bi.getDiscount();
            billVat += bi.getVat();
            //     billDis = billDis + entryDis;
        }
        setDiscount(billDiscount);
        setTotal(billGross);
        setNetTotal(billNet);
        setVat(billVat);
        setNetPlusVat(getVat() + getNetTotal());
        if (getPaymentMethod() == PaymentMethod.ewallet) {
            getPaymentMethodData().getEwallet().setTotalValue(getNetTotal());
        }
        if (getSessionController() != null) {
            if (getSessionController().getApplicationPreference() != null) {

            }
        }
        getCashBalance();
    }

    // Works out the gross values without a discount and returns the flat rate range of the range total.
    private PaymentSchemeDiscount flatRateOfBillEntries() {
        boolean discountableOnly = flatRateDiscountService.isRangeByDiscountableTotal();
        double rangeTotal = 0.0;
        for (BillEntry be : getLstBillEntries()) {
            for (BillFee bf : be.getLstBillFees()) {
                if (!billFeeIsThereAsSelectedInBillFeeBundle(bf)) {
                    continue;
                }
                getBillBean().setBillFees(bf, isForeigner(), paymentMethod, paymentScheme, null, null);
                if (bf.isCollectedByDoctorAtBilling()) {
                    continue;
                }
                if (discountableOnly && !bf.getBillItem().getItem().isDiscountAllowed()) {
                    continue;
                }
                rangeTotal += bf.getFeeGrossValue();
            }
        }
        return flatRateDiscountService.fetchFlatRate(paymentScheme, paymentMethod, rangeTotal);
    }

    private boolean billFeeIsThereAsSelectedInBillFeeBundle(BillFee bf) {
        if (bf == null) {
            return false;
        }
        if (bf.getFee() == null) {
            return false;
        }
        boolean found = false;
        for (BillFeeBundleEntry bfbe : getBillFeeBundleEntrys()) {
            if (bfbe.getSelectedBillFee().equals(bf)) {
                found = true;
            } else {
            }
        }
        return found;
    }

    public void feeChanged() {
        lstBillItems = null;
        getLstBillItems();
        calTotals();
        //  feeChanged = false;

    }

    /**
     * Saves the Local/Foreigner choice on the patient record. An existing
     * Person is saved now. A new, unsaved Person keeps the value and is saved
     * with the patient.
     */
    private boolean saveForeignerOnPatient(boolean value) {
        if (patient == null || patient.getPerson() == null) {
            JsfUtil.addErrorMessage("Need to Add Patient first ..! ");
            return false;
        }
        Person person = patient.getPerson();
        person.setForeigner(value);
        foreigner = value;
        if (person.getId() != null) {
            getPersonFacade().edit(person);
        }
        return true;
    }

    public void foreignerChanged() {
        if (patient != null && patient.getPerson() != null) {
            saveForeignerOnPatient(patient.getPerson().isForeigner());
        }
        calTotals();
    }

    public void markAsForeigner() {
        if (saveForeignerOnPatient(true)) {
            calTotals();
        }
    }

    public void markAsLocal() {
        if (saveForeignerOnPatient(false)) {
            calTotals();
        }
    }

    long startIdForVat;
    BillType billTypeForVat;
    String txtBillNoForVat;

    public long getStartIdForVat() {
        return startIdForVat;
    }

    public void setStartIdForVat(long startIdForVat) {
        this.startIdForVat = startIdForVat;
    }

    public BillType getBillTypeForVat() {
        return billTypeForVat;
    }

    public void setBillTypeForVat(BillType billTypeForVat) {
        this.billTypeForVat = billTypeForVat;
    }

    public String getTxtBillNoForVat() {
        return txtBillNoForVat;
    }

    public void setTxtBillNoForVat(String txtBillNoForVat) {
        this.txtBillNoForVat = txtBillNoForVat;
    }

    public void addVatToOldBills() {
        String j = "select b from Bill b "
                + "where b.billType=:bt "
                + " and b.id > :id ";
        Map m = new HashMap();
        m.put("bt", billTypeForVat);
        m.put("id", startIdForVat);
        List<Bill> bs = getFacade().findByJpql(j, m, 1000);
        txtBillNoForVat = "";
        for (Bill b : bs) {
            if (b.getVatPlusNetTotal() == 0.00) {
                b.setVatPlusNetTotal(b.getNetTotal());
                getFacade().edit(b);
                startIdForVat = b.getId();
                txtBillNoForVat = txtBillNoForVat + "\n" + "Ind Id = " + b.getInsId();
            }
        }
    }

    public void searchOpdPayments() {
        billType = BillType.OpdBill;
        String j = "select b from Payment b"
                + " where b.createdAt between :fd and :td "
                + " and b.retired=false"
                + " and b.bill.billType = :bt ";
        Map m = new HashMap();
        m.put("fd", fromDate);
        m.put("td", toDate);
        m.put("bt", billType);

        if (institution != null) {
            j += " and b.institution=:ins ";
            m.put("ins", institution);
        }

        if (department != null) {
            j += " and b.department=:dep ";
            m.put("dep", department);
        }

        j += " order by b.createdAt desc  ";
        payments = getPaymentFacade().findByJpql(j, m);
    }

    public PaymentFacade getPaymentFacade() {
        return paymentFacade;
    }

    public void setPaymentFacade(PaymentFacade paymentFacade) {
        this.paymentFacade = paymentFacade;
    }

    public void clearOpdBillSearchData() {
        institution = null;
        department = null;

    }

    public String navigateToNewOpdBill() {
        patientController.setQuickSearchPhoneNumber(null);
        if (sessionController.getOpdBillingAfterShiftStart()) {
            financialTransactionController.findNonClosedShiftStartFundBillIsAvailable();
            if (financialTransactionController.getNonClosedShiftStartFundBill() != null) {
                clearBillItemValues();
                clearBillValues();
                paymentMethodData = null;
                paymentScheme = null;
                paymentMethod = PaymentMethod.Cash;
                patientEncounter = null;
                currentPatientMembershipScheme = null;
                chiefHouseHolder = null;
                currentPatientFamily = null;
                needSpecialAttentionInOpdBilling = false;
                previousCreditCompany = new ArrayList<>();
                if (configOptionApplicationController.getBooleanValueByKey("OPD Billing - Clear Referring Doctor on New Bill", true)) {
                    referredBy = null;
                }
                if (configOptionApplicationController.getBooleanValueByKey("OPD Billing - Clear Referring Institution on New Bill", false)) {
                    referredByInstitution = null;
                }
                collectingCentreBillController.setCollectingCentre(null);
                if (sessionController.getOpdBillItemSearchByAutocomplete()) {
                    return "/opd/opd_bill_ac?faces-redirect=true";
                } else {
                    return "/opd/opd_bill?faces-redirect=true";
                }
            } else {
                JsfUtil.addStartShiftFirstMessageForRedirect();
                return "/cashier/index?faces-redirect=true";
            }
        } else {
            clearBillItemValues();
            clearBillValues();
            paymentMethodData = null;
            previousCreditCompany = new ArrayList<>();
            paymentScheme = null;
            needSpecialAttentionInOpdBilling = false;
            paymentMethod = PaymentMethod.Cash;
            patientEncounter = null;
            if (configOptionApplicationController.getBooleanValueByKey("OPD Billing - Clear Referring Doctor on New Bill", true)) {
                referredBy = null;
            }
            if (configOptionApplicationController.getBooleanValueByKey("OPD Billing - Clear Referring Institution on New Bill", false)) {
                referredByInstitution = null;
            }
            collectingCentreBillController.setCollectingCentre(null);
            if (sessionController.getOpdBillItemSearchByAutocomplete()) {
                return "/opd/opd_bill_ac?faces-redirect=true";
            } else {
                return "/opd/opd_bill?faces-redirect=true";
            }
        }
    }

    public String navigateToNewInwardServiceBill() {
        if (sessionController.getInwardServiceBillingAfterShiftStart()) {
            financialTransactionController.findNonClosedShiftStartFundBillIsAvailable();
            if (financialTransactionController.getNonClosedShiftStartFundBill() != null) {
                clearBillItemValues();
                clearBillValues();
                needSpecialAttentionInOpdBilling = false;
                paymentMethodData = null;
                paymentScheme = null;
                paymentMethod = PaymentMethod.Cash;
                collectingCentreBillController.setCollectingCentre(null);
                patientEncounter = null;
                if (sessionController.getInwardServiceBillItemSearchByAutocomplete()) {
                    return "/inward/inward_service_bill_ac?faces-redirect=true";
                } else {
                    return "/inward/inward_service_bill?faces-redirect=true";
                }
            } else {
                JsfUtil.addStartShiftFirstMessageForRedirect();
                return "/cashier/index?faces-redirect=true";
            }
        } else {
            clearBillItemValues();
            clearBillValues();
            needSpecialAttentionInOpdBilling = false;
            paymentMethodData = null;
            paymentScheme = null;
            paymentMethod = PaymentMethod.Cash;
            collectingCentreBillController.setCollectingCentre(null);
            patientEncounter = null;
            if (sessionController.getInwardServiceBillItemSearchByAutocomplete()) {
                return "/inward/inward_service_bill_ac?faces-redirect=true";
            } else {
                return "/inward/inward_service_bill?faces-redirect=true";
            }
        }
    }

    public String navigateToNewOpdBillAutocomplete() {
        if (sessionController.getOpdBillingAfterShiftStart()) {
            financialTransactionController.findNonClosedShiftStartFundBillIsAvailable();
            if (financialTransactionController.getNonClosedShiftStartFundBill() != null) {
                clearBillItemValues();
                clearBillValues();
                paymentMethodData = null;
                paymentScheme = null;
                needSpecialAttentionInOpdBilling = false;
                paymentMethod = PaymentMethod.Cash;
                collectingCentreBillController.setCollectingCentre(null);
                return "/opd/opd_bill_ac?faces-redirect=true";
            } else {
                JsfUtil.addStartShiftFirstMessageForRedirect();
                return "/cashier/index?faces-redirect=true";
            }
        } else {
            clearBillItemValues();
            clearBillValues();
            paymentMethodData = null;
            paymentScheme = null;
            paymentMethod = PaymentMethod.Cash;
            needSpecialAttentionInOpdBilling = false;
            collectingCentreBillController.setCollectingCentre(null);
            return "/opd/opd_bill_ac?faces-redirect=true";
        }
    }

    public List<ItemLight> completeOpdItemsByWord(String query) {
        List<ItemLight> filteredItems = new ArrayList<>();
        Long defaultValue = 10l;
        Long maxResultsLong = configOptionApplicationController.getLongValueByKey("Number of Maximum Results for Item Search in Autocompletes", defaultValue);
        int maxResults = maxResultsLong.intValue();

        // Department-based billing functionality is now active and operational
        boolean addAllBillFees = configOptionApplicationController.getBooleanValueByKey("OPD Bill Fees are the same for all departments, institutions and sites for " + sessionController.getDepartment().getName(), true);
        boolean siteBasedBillFees = configOptionApplicationController.getBooleanValueByKey("OPD Bill Fees are based on the site for " + sessionController.getDepartment().getName(), false);
        boolean departmentBasedBillFees = configOptionApplicationController.getBooleanValueByKey("OPD Bill Fees are based on the department for " + sessionController.getDepartment().getName(), false);

        // Split the query into individual tokens (space-separated)
        String[] tokens = query.toLowerCase().split("\\s+");

        for (ItemLight opdItem : getOpdItems()) {
            if (opdItem.getName() == null) {
                continue; // unnamed item: cannot be shown or sorted by name
            }
            boolean matchFound = true;

            // Check if all tokens match either the name or code
            for (String token : tokens) {
                if (!((opdItem.getName() != null && opdItem.getName().toLowerCase().contains(token))
                        || (opdItem.getCode() != null && opdItem.getCode().toLowerCase().contains(token)))) {
                    matchFound = false;
                    break;
                }
            }

            if (matchFound) {
                if (siteBasedBillFees) {
                    FeeValue f = feeValueController.getSiteFeeValue(opdItem.getId(), sessionController.getLoggedSite());
                    if (f != null) {
                        opdItem.setTotal(f.getTotalValueForLocals());
                        opdItem.setTotalForForeigner(f.getTotalValueForForeigners());
                    }
                } else if (departmentBasedBillFees) {
                    FeeValue f = feeValueController.getDepartmentFeeValue(opdItem.getId(), sessionController.getDepartment());
                    if (f != null) {
                        opdItem.setTotal(f.getTotalValueForLocals());
                        opdItem.setTotalForForeigner(f.getTotalValueForForeigners());
                    }
                }
                filteredItems.add(opdItem);
            }

            // Limit the result set to maxResults
            if (filteredItems.size() >= maxResults) {
                break;
            }
        }
        return filteredItems;
    }

    public String navigateToNewOpdBillFromToken() {
        if (sessionController.getOpdBillingAfterShiftStart()) {
            financialTransactionController.findNonClosedShiftStartFundBillIsAvailable();
            if (financialTransactionController.getNonClosedShiftStartFundBill() != null) {
                paymentMethodData = null;
                paymentScheme = null;
                paymentMethod = PaymentMethod.Cash;
                needSpecialAttentionInOpdBilling = false;
                collectingCentreBillController.setCollectingCentre(null);
                if (getToken() != null) {
                    setPatient(token.getPatient());
                    closeDetailsOfSavedPatient();
                }
                if (sessionController.getOpdBillItemSearchByAutocomplete()) {
                    return "/opd/opd_bill_ac?faces-redirect=true";
                } else {
                    return "/opd/opd_bill?faces-redirect=true";
                }
            } else {
                JsfUtil.addStartShiftFirstMessageForRedirect();
                return "/cashier/index?faces-redirect=true";
            }
        } else {
            paymentMethodData = null;
            paymentScheme = null;
            paymentMethod = PaymentMethod.Cash;
            needSpecialAttentionInOpdBilling = false;
            collectingCentreBillController.setCollectingCentre(null);
            if (getToken() != null) {
                setPatient(token.getPatient());
                closeDetailsOfSavedPatient();
            }
            if (sessionController.getOpdBillItemSearchByAutocomplete()) {
                return "/opd/opd_bill_ac?faces-redirect=true";
            } else {
                return "/opd/opd_bill?faces-redirect=true";
            }
        }
    }

    public String navigateToNewOpdBill(Patient pt) {
        String navigateLink = navigateToNewOpdBill();
        patient = pt;
        closeDetailsOfSavedPatient();
        return navigateLink;
    }

    // Preparing a bill without a patient opens the details form for a new patient (see getPatient()).
    // A saved patient starts with a closed form; the user opens it with the edit button.
    // An old quick search result would hide the patient on the page.
    private void closeDetailsOfSavedPatient() {
        patientDetailsEditable = patient == null || patient.getId() == null;
        patientController.setQuickSearchPatientList(null);
    }

    /**
     * Prepares the billing page for a patient who comes from the patient
     * profile. Only an unfinished OPD bill of the same patient stays.
     * Synchronized like settleOpdBill(), so it waits for a running Settle.
     */
    public synchronized void prepareOpdBillForPatient(Patient pt) {
        boolean unfinishedBillOfSamePatient = patientEncounter == null
                && isSamePatient(patient, pt)
                && !billEntriesAlreadySettled();
        if (unfinishedBillOfSamePatient) {
            setPatient(pt);
            patientController.setQuickSearchPatientList(null);
            return;
        }
        boolean unsavedItems = !getLstBillEntries().isEmpty() && !billEntriesAlreadySettled();
        String billKind = patientEncounter == null ? "OPD" : "inward service";
        clearForNewOpdBill();
        setPatient(pt);
        closeDetailsOfSavedPatient();
        if (unsavedItems) {
            showWarningAfterRedirect("The unfinished " + billKind + " bill was cleared.");
        }
    }

    // Package-private for the unit test.
    void showWarningAfterRedirect(String message) {
        JsfUtil.addWarningMessageForRedirect(message);
    }

    private void clearForNewOpdBill() {
        clearBillItemValues();
        clearBillValues();
        previousCreditCompany = new ArrayList<>();
        needSpecialAttentionInOpdBilling = false;
        patientEncounter = null;
        currentPatientMembershipScheme = null;
        chiefHouseHolder = null;
        currentPatientFamily = null;
        if (configOptionApplicationController.getBooleanValueByKey("OPD Billing - Clear Referring Doctor on New Bill", true)) {
            referredBy = null;
        }
        if (configOptionApplicationController.getBooleanValueByKey("OPD Billing - Clear Referring Institution on New Bill", false)) {
            referredByInstitution = null;
        }
        collectingCentreBillController.setCollectingCentre(null);
    }

    public String navigateToNewOpdBillFromChannelling() {
        String navigateLink = navigateToNewOpdBill();
        BillSession bs = viewScopeDataTransferController.getSelectedBillSession();
        if (bs == null) {
            return null;
        }
        if (bs.getBill().getBillTypeAtomic() != BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT) {
            if (bs.getBill().getPatient() == null) {
                return null;
            }

            patient = bs.getBill().getPatient();
            closeDetailsOfSavedPatient();
        }

        if (bs.getSessionInstance().getStaff() == null) {
            return null;
        }
        Staff channellingDoc = bs.getSessionInstance().getStaff();
        getCurrentlyWorkingStaff().add(channellingDoc);
        setSelectedCurrentlyWorkingStaff(channellingDoc);
        if (channellingDoc.getDepartment() != null) {
            setSelectedOpdItemDepartment(channellingDoc.getDepartment());
            departmentChanged();
        }
        return navigateLink;
    }

    @Deprecated
    public String navigateToNewOpdBillWithPaymentScheme(Patient pt, PaymentScheme ps) {
        navigateToNewOpdBill();
        patient = pt;
        closeDetailsOfSavedPatient();
        paymentScheme = ps;
        needSpecialAttentionInOpdBilling = false;
        if (sessionController.getOpdBillItemSearchByAutocomplete()) {
            return "/opd/opd_bill_ac?faces-redirect=true";
        } else {
            return "/opd/opd_bill?faces-redirect=true";
        }
    }

    private Patient chiefHouseHolder;
    private MembershipScheme currentPatientMembershipScheme;
    private Family currentPatientFamily;

    @EJB
    FamilyFacade familyFacade;

    public String navigateToNewOpdBillWithPaymentScheme(Patient pt, PaymentScheme ps, Family family) {
        navigateToNewOpdBill();

        Patient currentPatient = patientFacade.findWithoutCache(pt.getId());
        Family currentFamily = familyFacade.findWithoutCache(family.getId());

        if (currentPatient == null) {
            JsfUtil.addErrorMessage("Error in Patiemt");
            return "";
        } else if (currentFamily == null) {
            JsfUtil.addErrorMessage("Error in Family");
            return "";
        } else {
            patient = currentPatient;
            closeDetailsOfSavedPatient();
            chiefHouseHolder = currentFamily.getChiefHouseHolder();
            currentPatientFamily = currentFamily;
            needSpecialAttentionInOpdBilling = false;
            currentPatientMembershipScheme = currentFamily.getMembershipScheme();
            paymentScheme = ps;

            if (sessionController.getOpdBillItemSearchByAutocomplete()) {
                return "/opd/opd_bill_ac?faces-redirect=true";
            } else {
                return "/opd/opd_bill?faces-redirect=true";
            }
        }
    }

    public String toOpdBilling() {
        needSpecialAttentionInOpdBilling = false;
        if (sessionController.getOpdBillItemSearchByAutocomplete()) {
            return "/opd/opd_bill_ac?faces-redirect=true";
        } else {
            return "/opd/opd_bill?faces-redirect=true";
        }
    }

    public void prepareNewBillForMember() {
        clearBillItemValues();
        clearBillValuesForMember();
        paymentMethodData = null;
        paymentScheme = null;
        paymentMethod = PaymentMethod.Cash;
        currentPatientMembershipScheme = null;
        chiefHouseHolder = null;
        currentPatientFamily = null;
        collectingCentreBillController.setCollectingCentre(null);
    }

    public void makeNull() {
        loyaltyRedeemCode = null;
        loyaltyVerifiedPoints = null;
        loyaltyCodeConsumed = false;
        clearBillItemValues();
        clearBillValues();
        currentPatientMembershipScheme = null;
        chiefHouseHolder = null;
        currentPatientFamily = null;
        paymentMethod = null;
    }

    public void removeBillItem() {
        schemeDiscountWithheld = false;
        if (getIndex() != null) {
            BillEntry temp = getLstBillEntries().get(getIndex());
            recreateList(temp);
            calTotals();
        }
    }

    public void recreateList(BillEntry r) {
        List<BillEntry> temp = new ArrayList<>();
        List<BillFeeBundleEntry> newListOfBillFeeBundleEntries = new ArrayList<>();
        for (BillEntry b : getLstBillEntries()) {
            if (b.getBillItem().getItem() != r.getBillItem().getItem()) {
                temp.add(b);
            }
        }
        for (BillFeeBundleEntry bfe : billFeeBundleEntrys) {
            if (bfe.getSelectedBillFee().getBillItem().getItem() != r.getBillItem().getItem()) {
                newListOfBillFeeBundleEntries.add(bfe);
            }
        }
        billFeeBundleEntrys = newListOfBillFeeBundleEntries;
        lstBillEntries = temp;
        lstBillComponents = getBillBean().billComponentsFromBillEntries(lstBillEntries);
        lstBillFees = getBillBean().billFeesFromBillEntries(lstBillEntries);
    }

    public void createPaymentsForBills(Bill b, List<BillEntry> billEntrys) {
        List<Payment> ps = createPayment(b, b.getPaymentMethod());
        payments = ps;
        createBillFeePaymentsByPaymentsAndBillEntry(ps.get(0), billEntrys);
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
                        p.setComments(cd.getPaymentMethodData().getCreditCard().getComment());
                        break;
                    case Cheque:
                        p.setBank(cd.getPaymentMethodData().getCheque().getInstitution());
                        p.setChequeDate(cd.getPaymentMethodData().getCheque().getDate());
                        p.setChequeRefNo(cd.getPaymentMethodData().getCheque().getNo());
                        p.setPaidValue(cd.getPaymentMethodData().getCheque().getTotalValue());
                        p.setComments(cd.getPaymentMethodData().getCheque().getComment());
                        break;
                    case Cash:
                        p.setPaidValue(cd.getPaymentMethodData().getCash().getTotalValue());
                        p.setComments(cd.getPaymentMethodData().getCash().getComment());
                        break;
                    case ewallet:
                        p.setPolicyNo(cd.getPaymentMethodData().getEwallet().getReferralNo());
                        p.setReferenceNo(cd.getPaymentMethodData().getEwallet().getReferenceNo());
                        p.setCreditCompany(cd.getPaymentMethodData().getEwallet().getInstitution());
                        p.setPaidValue(cd.getPaymentMethodData().getEwallet().getTotalValue());
                        p.setComments(cd.getPaymentMethodData().getEwallet().getComment());
                        break;
                    case Agent:
//                        TODO:Add Details
                        break;
                    case Credit:
                        p.setPolicyNo(cd.getPaymentMethodData().getCredit().getReferralNo());
                        p.setReferenceNo(cd.getPaymentMethodData().getCredit().getReferenceNo());
                        p.setCreditCompany(cd.getPaymentMethodData().getCredit().getInstitution());
                        p.setPaidValue(cd.getPaymentMethodData().getCredit().getTotalValue());
                        p.setComments(cd.getPaymentMethodData().getCredit().getComment());
                        break;
                    case PatientDeposit:
                        // paymentService.updateBalances in settle takes the amount once, after the payments are saved.
                        p.setPaidValue(cd.getPaymentMethodData().getPatient_deposit().getTotalValue());
                        break;
                    case Slip:
                        p.setPaidValue(cd.getPaymentMethodData().getSlip().getTotalValue());
                        p.setBank(cd.getPaymentMethodData().getSlip().getInstitution());
                        p.setRealizedAt(cd.getPaymentMethodData().getSlip().getDate());
                        p.setComments(cd.getPaymentMethodData().getSlip().getComment());
                        p.setReferenceNo(cd.getPaymentMethodData().getSlip().getReferenceNo());
                        p.setPaymentDate(cd.getPaymentMethodData().getSlip().getDate());
                        p.setChequeDate(cd.getPaymentMethodData().getSlip().getDate());

                        break;
                    case OnlineSettlement:
                        // Own case: it used to fall through into Staff (#25339).
                        p.setPaidValue(cd.getPaymentMethodData().getOnlineSettlement().getTotalValue());
                        p.setBank(cd.getPaymentMethodData().getOnlineSettlement().getInstitution());
                        p.setPaymentDate(cd.getPaymentMethodData().getOnlineSettlement().getDate());
                        p.setReferenceNo(cd.getPaymentMethodData().getOnlineSettlement().getReferenceNo());
                        p.setComments(cd.getPaymentMethodData().getOnlineSettlement().getComment());
                        break;
                    case OnCall:
                    case Staff:
                        p.setPaidValue(cd.getPaymentMethodData().getStaffCredit().getTotalValue());
                        if (cd.getPaymentMethodData().getStaffCredit().getToStaff() != null
                                && cd.getPaymentMethod() == PaymentMethod.Staff) {
                            // Record the staff on the payment row (#20549). The
                            // credit itself is applied once by
                            // paymentService.updateBalances in settle (#25339).
                            p.setToStaff(cd.getPaymentMethodData().getStaffCredit().getToStaff());
                        }
                        break;
                    case Staff_Welfare:
                        p.setPaidValue(cd.getPaymentMethodData().getStaffWelfare().getTotalValue());
                        // Record the staff so cancellation can reverse it (#20549).
                        // settle() applies the welfare via paymentService.updateBalances.
                        p.setToStaff(cd.getPaymentMethodData().getStaffWelfare().getToStaff());
                        break;
                    case YouOweMe:
                    case MultiplePaymentMethods:
                }

                paymentFacade.create(p);
                if (cd.getPaymentMethod() == PaymentMethod.OnCall
                        && cd.getPaymentMethodData().getStaffCredit().getToStaff() != null) {
                    // OnCall is a no-op in paymentService.updateBalances, so keep its own staff credit (#25339).
                    // After the payment is saved, so that a failed payment does not change the credit (#27473).
                    staffBean.updateStaffCredit(cd.getPaymentMethodData().getStaffCredit().getToStaff(), cd.getPaymentMethodData().getStaffCredit().getTotalValue());
                }
                cashBookEntryController.writeCashBookEntryAtPaymentCreation(p);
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
                    p.setPaidValue(paymentMethodData.getCreditCard().getTotalValue());
                    p.setComments(paymentMethodData.getCreditCard().getComment());
                    break;
                case Cheque:
                    p.setBank(paymentMethodData.getCheque().getInstitution());
                    p.setChequeDate(paymentMethodData.getCheque().getDate());
                    p.setChequeRefNo(paymentMethodData.getCheque().getNo());
                    p.setPaidValue(paymentMethodData.getCheque().getTotalValue());
                    p.setComments(paymentMethodData.getCheque().getComment());
                    break;
                case Cash:
                    p.setPaidValue(paymentMethodData.getCash().getTotalValue());
                    p.setComments(paymentMethodData.getCash().getComment());
                    break;
                case ewallet:
                    p.setBank(paymentMethodData.getEwallet().getInstitution());
                    p.setPolicyNo(paymentMethodData.getEwallet().getReferralNo());
                    p.setReferenceNo(paymentMethodData.getEwallet().getReferenceNo());
                    p.setCreditCompany(paymentMethodData.getEwallet().getInstitution());
                    p.setPaidValue(paymentMethodData.getEwallet().getTotalValue());
                    p.setComments(paymentMethodData.getEwallet().getComment());
                    break;

                case Agent:
                    break;
                case Credit:
                    p.setPolicyNo(paymentMethodData.getCredit().getReferralNo());
                    p.setComments(paymentMethodData.getCredit().getComment());
                    p.setReferenceNo(paymentMethodData.getCredit().getReferenceNo());
                    p.setCreditCompany(paymentMethodData.getCredit().getInstitution());
                    break;
                case PatientDeposit:
                    break;
                case Slip:
                    p.setBank(paymentMethodData.getSlip().getInstitution());
                    p.setPaidValue(paymentMethodData.getSlip().getTotalValue());
                    p.setRealizedAt(paymentMethodData.getSlip().getDate());
                    p.setPaymentDate(paymentMethodData.getSlip().getDate());
                    p.setChequeDate(paymentMethodData.getSlip().getDate());
                    p.setComments(paymentMethodData.getSlip().getComment());
                    p.setReferenceNo(paymentMethodData.getSlip().getReferenceNo());
                    p.setRealizedAt(paymentMethodData.getSlip().getDate());
                    break;
                case OnCall:
                case OnlineSettlement:
                case Staff:
                case YouOweMe:
                case MultiplePaymentMethods:
            }

            p.setPaidValue(p.getBill().getNetTotal());
            paymentFacade.create(p);
            cashBookEntryController.writeCashBookEntryAtPaymentCreation(p);
            ps.add(p);
        }
        return ps;
    }

    private SmsManagerEjb getSmsManagerEjb() {
        return smsManagerEjb;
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
        } else {
            paymentFacade.edit(p);
        }
    }

    private double reminingCashPaid = 0.0;

    public void createBillFeePaymentsByPaymentsAndBillEntry(Payment p, List<BillEntry> billEntrys) {
        double dbl = 0;
        double pid = 0;
        reminingCashPaid = cashPaid;
        for (BillEntry be : billEntrys) {
            if ((reminingCashPaid != 0.0) || !getSessionController().getApplicationPreference().isPartialPaymentOfOpdPreBillsAllowed()) {
                calculateBillfeePayments(be.getLstBillFees(), p);
            }
        }
    }

    public void calculateBillfeePayments(List<BillFee> billFees, Payment p) {
        for (BillFee bf : billFees) {

            if (bf.getId() == null) {
                continue;
            }

            if (bf.getId() == null) {
                continue;
            }

            if (getSessionController().getApplicationPreference().isPartialPaymentOfOpdPreBillsAllowed() || getSessionController().getApplicationPreference().isPartialPaymentOfOpdBillsAllowed()) {
                if (Math.abs((bf.getFeeValue() - bf.getSettleValue())) > 0.1) {
                    if (reminingCashPaid >= (bf.getFeeValue() - bf.getSettleValue())) {
                        double d = (bf.getFeeValue() - bf.getSettleValue());
                        bf.setSettleValue(bf.getFeeValue());
                        setBillFeePaymentAndPayment(d, bf, p);
                        getBillFeeFacade().edit(bf);
                        reminingCashPaid -= d;
                    } else {
                        bf.setSettleValue(bf.getSettleValue() + reminingCashPaid);
                        setBillFeePaymentAndPayment(reminingCashPaid, bf, p);
                        getBillFeeFacade().edit(bf);
                        reminingCashPaid = 0.0;
                    }
                }
            } else {
                bf.setSettleValue(bf.getFeeValue());
                setBillFeePaymentAndPayment(bf.getFeeValue(), bf, p);
                getBillFeeFacade().edit(bf);
            }
        }
    }

    public void setBillFeePaymentAndPayment(double amount, BillFee bf, Payment p) {
        // BillFeePayment is deprecated and no longer used
    }

    public double calBillPaidValue(Bill b) {
        String jpql = "select sum(bfp.amount) "
                + " from BillFeePayment bfp "
                + " where bfp.retired = :ret "
                + " and bfp.billFee.bill.id = :bid";

        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("bid", b.getId());

        double d = billFeePaymentFacade.findDoubleByJpql(jpql, params);
        return d;
    }

    private double roundOff(double d) {
        DecimalFormat newFormat = new DecimalFormat("#.##");
        try {
            return Double.valueOf(newFormat.format(d));
        } catch (Exception e) {
            return 0;
        }
    }

    public void updateReferingDoctor() {
        if (bill.getReferredBy() == null) {
            JsfUtil.addErrorMessage("Empty Doctor");
            return;
        }
        billFacade.edit(bill);
        JsfUtil.addSuccessMessage("Ref Doctor Updated");
    }

    public BillFacade getEjbFacade() {
        return billFacade;
    }

    public void setEjbFacade(BillFacade ejbFacade) {
        this.billFacade = ejbFacade;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public OpdBillController() {
    }

    private BillFacade getFacade() {
        return billFacade;
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public PaymentScheme getPaymentScheme() {
//        if (paymentScheme == null) {
//            paymentScheme = new PaymentScheme();
//        }
        return paymentScheme;
    }

    public void setPaymentScheme(PaymentScheme paymentScheme) {
        this.paymentScheme = paymentScheme;
        //    getEnumController().setPaymentScheme(paymentScheme);

    }

    @Override
    public void listnerForPaymentMethodChange() {
        if (paymentMethod == PaymentMethod.PatientDeposit) {
            getPaymentMethodData().getPatient_deposit().setPatient(patient);
            getPaymentMethodData().getPatient_deposit().setTotalValue(netTotal);
            PatientDeposit pd = patientDepositController.checkDepositOfThePatient(patient, sessionController.getDepartment());
            if (pd != null && pd.getId() != null) {
                getPaymentMethodData().getPatient_deposit().getPatient().setHasAnAccount(true);
                getPaymentMethodData().getPatient_deposit().setPatientDepost(pd);
            }
        } else if (paymentMethod == PaymentMethod.Card) {
            getPaymentMethodData().getCreditCard().setTotalValue(netTotal);
        } else if (paymentMethod == PaymentMethod.MultiplePaymentMethods) {
            getPaymentMethodData().getPatient_deposit().setPatient(patient);
            getPaymentMethodData().getPatient_deposit().setTotalValue(calculatRemainForMultiplePaymentTotal());
            PatientDeposit pd = patientDepositController.checkDepositOfThePatient(patient, sessionController.getDepartment());

            if (pd != null && pd.getId() != null) {
                boolean hasPatientDeposit = false;
                for (ComponentDetail cd : getPaymentMethodData().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                    if (cd.getPaymentMethod() == PaymentMethod.PatientDeposit) {
                        hasPatientDeposit = true;
                        cd.getPaymentMethodData().getPatient_deposit().setPatient(patient);
                        cd.getPaymentMethodData().getPatient_deposit().setPatientDepost(pd);

                    }
                }
            }

        } else if (paymentMethod == PaymentMethod.Credit) {
            previousCreditCompany = new ArrayList<>();
            if (configOptionApplicationController.getBooleanValueByKey("Display the past Credit Company List", false)) {
                if (patient.getId() == null) {
                    return;
                } else {
                    String jpql = "SELECT new com.divudi.core.data.dto.CreditCompanyDetailsDto( "
                            + " p.creditCompany.id, "
                            + " p.creditCompany.name, "
                            + " p.policyNo, "
                            + " p.referenceNo "
                            + " ) "
                            + "FROM Payment p "
                            + "WHERE p.retired = :ret "
                            + "AND p.paymentMethod =:method "
                            + "AND p.bill.cancelled =:can "
                            + "AND p.bill.patient =:pt "
                            + "AND p.creditCompany IS NOT NULL "
                            + "AND p.createdAt between :fDate and :tDate "
                            + "GROUP BY p.creditCompany, p.creditCompany.id, p.creditCompany.name, p.policyNo, p.referenceNo";

                    Long previousYears = configOptionApplicationController.getLongValueByKey("How many years should you search back to find a credit company?", 5L);

                    Date fDate = CommonFunctions.getPreviousDate(previousYears.intValue());
                    Date tDate = CommonFunctions.getEndOfDay();

                    Map<String, Object> m = new HashMap<>();
                    m.put("ret", false);
                    m.put("can", false);
                    m.put("pt", patient);
                    m.put("method", PaymentMethod.Credit);
                    m.put("fDate", fDate);
                    m.put("tDate", tDate);

                    previousCreditCompany = (List<CreditCompanyDetailsDto>) institutionFacade.findLightsByJpqlWithoutCache(jpql, m, TemporalType.TIMESTAMP);

                }
            }
        }
        calTotals();
    }

    public void selectCreditCompany(CreditCompanyDetailsDto selectCompany) {
        if (selectCompany == null) {
            return;
        }
        
        Institution selectedCreditCompany = institutionFacade.findWithoutCache(selectCompany.getCompanyId());

        if (selectedCreditCompany == null) {
            return;
        } else {
            getPaymentMethodData().getCredit().setInstitution(selectedCreditCompany);
            getPaymentMethodData().getCredit().setReferralNo(selectCompany.getPolicyNo());
            getPaymentMethodData().getCredit().setReferenceNo(selectCompany.getReferenceNo());
        }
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
        selectPaymentSchemeAsPerPatientMembership();
    }

    private void selectPaymentSchemeAsPerPatientMembership() {
        if (patient == null) {
            return;
        }
        if (patient.getPerson().getMembershipScheme() == null) {
            paymentScheme = null;
        } else {
            paymentScheme = patient.getPerson().getMembershipScheme().getPaymentScheme();
        }
        listnerForPaymentMethodChange();
    }

    public Doctor getReferredBy() {
        return referredBy;
    }

    public void setReferredBy(Doctor referredBy) {
        this.referredBy = referredBy;
    }

    public Institution getCreditCompany() {
        return creditCompany;
    }

    public void setCreditCompany(Institution creditCompany) {
        this.creditCompany = creditCompany;

    }

    public Staff getStaff() {
        return staff;
    }

    public void setStaff(Staff staff) {
        this.staff = staff;
    }

    public List<BillComponent> getLstBillComponents() {
        if (lstBillComponents == null) {
            lstBillComponents = getBillBean().billComponentsFromBillEntries(getLstBillEntries());
        }

        return lstBillComponents;
    }

    public void setLstBillComponents(List<BillComponent> lstBillComponents) {
        this.lstBillComponents = lstBillComponents;
    }

    public List<BillFee> getLstBillFees() {
        if (lstBillFees == null) {
            lstBillFees = getBillBean().billFeesFromBillEntries(getLstBillEntries());
        }

        return lstBillFees;
    }

    public void setLstBillFees(List<BillFee> lstBillFees) {
        this.lstBillFees = lstBillFees;
    }

    public List<BillItem> getLstBillItems() {
        if (lstBillItems == null) {
            lstBillItems = new ArrayList<>();
        }
        return lstBillItems;
    }

    public void setLstBillItems(List<BillItem> lstBillItems) {
        this.lstBillItems = lstBillItems;
    }

    public List<BillEntry> getLstBillEntries() {
        if (lstBillEntries == null) {
            lstBillEntries = new ArrayList<>();
        }
        return lstBillEntries;
    }

    public void setLstBillEntries(List<BillEntry> lstBillEntries) {
        this.lstBillEntries = lstBillEntries;
    }

    public double getTotal() {
        return total;
    }

    public void setTotal(double total) {
        this.total = total;
    }

    public double getDiscount() {
        return discount;
    }

    public double getVat() {
        return vat;
    }

    public void setVat(double vat) {
        this.vat = vat;
    }

    public void setDiscount(double discount) {
        this.discount = discount;
    }

    public double getNetTotal() {
        return netTotal;
    }

    public void setNetTotal(double netTotal) {
        this.netTotal = netTotal;
    }

    public double getCashPaid() {
        return cashPaid;
    }

    public void setCashPaid(double cashPaid) {
        this.cashPaid = cashPaid;
    }

    public double getCashBalance() {
        cashBalance = cashPaid - (netTotal + vat);
        return cashBalance;
    }

    public void setCashBalance(double cashBalance) {
        this.cashBalance = cashBalance;
    }

    public BillItem getCurrentBillItem() {
        if (currentBillItem == null) {
            currentBillItem = new BillItem();
            currentBillItem.setQty(1.0);
        }

        return currentBillItem;
    }
    BillItem lastBillItem;

    public BillItem getLastBillItem() {
        if (lastBillItem == null) {
            if (getCurrentBillItem() != null) {
                lastBillItem = getCurrentBillItem();
            }
        }
        return lastBillItem;
    }

    public void setLastBillItem(BillItem lastBillItem) {
        this.lastBillItem = lastBillItem;
    }

    public void setCurrentBillItem(BillItem currentBillItem) {
        this.currentBillItem = currentBillItem;
        lastBillItem = currentBillItem;
    }

    public Integer getIndex() {
        return index;
    }

    public void setIndex(Integer index) {
        this.index = index;
    }

    public BillBeanController getBillBean() {
        return billBean;
    }

    public void setBillBean(BillBeanController billBean) {
        this.billBean = billBean;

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

    public BillComponentFacade getBillComponentFacade() {
        return billComponentFacade;
    }

    public void setBillComponentFacade(BillComponentFacade billComponentFacade) {
        this.billComponentFacade = billComponentFacade;
    }

    public BillFeeFacade getBillFeeFacade() {
        return billFeeFacade;
    }

    public void setBillFeeFacade(BillFeeFacade billFeeFacade) {
        this.billFeeFacade = billFeeFacade;
    }

    public BillItemFacade getBillItemFacade() {
        return billItemFacade;
    }

    public void setBillItemFacade(BillItemFacade billItemFacade) {
        this.billItemFacade = billItemFacade;

    }

    public BillSearch getBillSearch() {
        return billSearch;
    }

    public void setBillSearch(BillSearch billSearch) {
        this.billSearch = billSearch;
    }

    public EnumController getEnumController() {
        return enumController;
    }

    public void setEnumController(EnumController enumController) {
        this.enumController = enumController;
    }

    public InstitutionFacade getInstitutionFacade() {
        return institutionFacade;
    }

    public void setInstitutionFacade(InstitutionFacade institutionFacade) {
        this.institutionFacade = institutionFacade;
    }

    public String getLoyaltyRedeemCode() {
        return loyaltyRedeemCode;
    }

    public void setLoyaltyRedeemCode(String loyaltyRedeemCode) {
        this.loyaltyRedeemCode = loyaltyRedeemCode;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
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

    public List<Bill> completeAppointmentBill(String query) {
        List<Bill> suggestions;
        String sql;
        HashMap hm = new HashMap();

        sql = "select p from BilledBill p where p.retired=false and "
                + "p.cancelled=false and p.refunded=false and p.billType=:btp "
                + " and ((p.patient.person.name)  "
                + "like :q or (p.insId)  "
                + "like :q) order by p.insId";
        hm.put("q", "%" + query.toUpperCase() + "%");
        hm.put("btp", BillType.InwardAppointmentBill);
        suggestions = getFacade().findByJpql(sql, hm);

        return suggestions;

    }

    public void selectPatientEncounter() {
        if (patientEncounter != null) {
            setPatient(patientEncounter.getPatient());
        } else {
            JsfUtil.addErrorMessage("Please select an encounter first.");
        }
    }

    public PatientEncounterFacade getPatientEncounterFacade() {
        return patientEncounterFacade;
    }

    public void setPatientEncounterFacade(PatientEncounterFacade patientEncounterFacade) {
        this.patientEncounterFacade = patientEncounterFacade;
    }

    public CashTransactionBean getCashTransactionBean() {
        return cashTransactionBean;
    }

    public void setCashTransactionBean(CashTransactionBean cashTransactionBean) {
        this.cashTransactionBean = cashTransactionBean;
    }

    @Override
    public PaymentMethod getPaymentMethod() {
        if (!sessionController.getDepartmentPreference().isPartialPaymentOfOpdBillsAllowed()) {
            if (paymentMethod != PaymentMethod.Cash) {
                strTenderedValue = String.valueOf(netTotal);
            } else {
                strTenderedValue = String.valueOf(0.00);
            }
        }

        return paymentMethod;
    }

    @Override
    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public boolean isFromOpdEncounter() {
        return fromOpdEncounter;
    }

    public void setFromOpdEncounter(boolean fromOpdEncounter) {
        this.fromOpdEncounter = fromOpdEncounter;
    }

    public String getOpdEncounterComments() {
        return opdEncounterComments;
    }

    public void setOpdEncounterComments(String opdEncounterComments) {
        this.opdEncounterComments = opdEncounterComments;
    }

    public int getPatientSearchTab() {
        return patientSearchTab;
    }

    public void setPatientSearchTab(int patientSearchTab) {
        this.patientSearchTab = patientSearchTab;
    }

    public Bill getBill() {
        if (bill == null) {
            bill = new Bill();
            Bill b = new Bill();

            bill.setBilledBill(b);
        }
        return bill;
    }

    public void setBill(Bill bill) {
        this.bill = bill;
    }

    public Staff getToStaff() {
        return toStaff;
    }

    public void setToStaff(Staff toStaff) {
        this.toStaff = toStaff;
        if (paymentMethodData != null || toStaff != null) {
            getPaymentMethodData().getStaffCredit().setToStaff(toStaff);
            getPaymentMethodData().getStaffWelfare().setToStaff(toStaff);
        }
        if (bill != null) {
            bill.setToStaff(toStaff);
        }
        if (batchBill != null) {
            batchBill.setToStaff(toStaff);
        }
    }

    public Bill getBillPrint() {
        return billPrint;
    }

    public void setBillPrint(Bill billPrint) {
        this.billPrint = billPrint;
    }

    public List<BillComponent> getLstBillComponentsPrint() {
        return lstBillComponentsPrint;
    }

    public void setLstBillComponentsPrint(List<BillComponent> lstBillComponentsPrint) {
        this.lstBillComponentsPrint = lstBillComponentsPrint;
    }

    public List<BillFee> getLstBillFeesPrint() {
        return lstBillFeesPrint;
    }

    public void setLstBillFeesPrint(List<BillFee> lstBillFeesPrint) {
        this.lstBillFeesPrint = lstBillFeesPrint;
    }

    public List<BillItem> getLstBillItemsPrint() {
        return lstBillItemsPrint;
    }

    public void setLstBillItemsPrint(List<BillItem> lstBillItemsPrint) {
        this.lstBillItemsPrint = lstBillItemsPrint;
    }

    public List<BillEntry> getLstBillEntriesPrint() {
        return lstBillEntriesPrint;
    }

    public void setLstBillEntriesPrint(List<BillEntry> lstBillEntriesPrint) {
        this.lstBillEntriesPrint = lstBillEntriesPrint;
    }

    public int getRecurseCount() {
        return recurseCount;
    }

    public void setRecurseCount(int recurseCount) {
        this.recurseCount = recurseCount;
    }

    public List<Bill> getBillsPrint() {
        return billsPrint;
    }

    public void setBillsPrint(List<Bill> billsPrint) {
        this.billsPrint = billsPrint;
    }

    public String getReferralId() {
        return referralId;
    }

    public void setReferralId(String referralId) {
        this.referralId = referralId;
    }

    public double getOpdPaymentCredit() {
        return opdPaymentCredit;
    }

    public void setOpdPaymentCredit(double opdPaymentCredit) {
        this.opdPaymentCredit = opdPaymentCredit;
    }

    public BilledBill getOpdBill() {
        return opdBill;
    }

    public void setOpdBill(BilledBill opdBill) {
        this.opdBill = opdBill;
    }

    public Institution getCollectingCentre() {
        return collectingCentre;
    }

    public void setCollectingCentre(Institution collectingCentre) {
        this.collectingCentre = collectingCentre;
    }

    public String navigateToBillContactNumbers() {
        return "/admin/bill_contact_numbers.xhtml";
    }

    public SearchKeyword getSearchKeyword() {
        if (searchKeyword == null) {
            searchKeyword = new SearchKeyword();
        }
        return searchKeyword;
    }

    public void setSearchKeyword(SearchKeyword searchKeyword) {
        this.searchKeyword = searchKeyword;
    }

    public List<BillLight> getBillLights() {
        return billLights;
    }

    public void setBillLights(List<BillLight> billLights) {
        this.billLights = billLights;
    }

    public BillLight getBillLight() {
        return billLight;
    }

    public void setBillLight(BillLight billLight) {
        this.billLight = billLight;
    }

    public Long getBillId() {
        return billId;
    }

    public void setBillId(Long billId) {
        this.billId = billId;
    }

    public double getNetPlusVat() {
        return netPlusVat;
    }

    public void setNetPlusVat(double netPlusVat) {
        this.netPlusVat = netPlusVat;
    }

    public Bill getBatchBill() {
        return batchBill;
    }

    public void setBatchBill(Bill batchBill) {
        this.batchBill = batchBill;
    }

    public double getReminingCashPaid() {
        return reminingCashPaid;
    }

    public void setReminingCashPaid(double reminingCashPaid) {
        this.reminingCashPaid = reminingCashPaid;
    }

    public SmsFacade getSmsFacade() {
        return SmsFacade;
    }

    public void setSmsFacade(SmsFacade SmsFacade) {
        this.SmsFacade = SmsFacade;
    }

    public int getOpdSummaryIndex() {
        return opdSummaryIndex;
    }

    public void setOpdSummaryIndex(int opdSummaryIndex) {
        this.opdSummaryIndex = opdSummaryIndex;
    }

    public Institution getFromInstitution() {
        return fromInstitution;
    }

    public void setFromInstitution(Institution fromInstitution) {
        this.fromInstitution = fromInstitution;
    }

    public Institution getToInstitution() {
        return toInstitution;
    }

    public void setToInstitution(Institution toInstitution) {
        this.toInstitution = toInstitution;
    }

    public Department getFromDepartment() {
        return fromDepartment;
    }

    public void setFromDepartment(Department fromDepartment) {
        this.fromDepartment = fromDepartment;
    }

    public Department getToDepartment() {
        return toDepartment;
    }

    public void setToDepartment(Department toDepartment) {
        this.toDepartment = toDepartment;
    }

    public int getOpdAnalyticsIndex() {
        return opdAnalyticsIndex;
    }

    public void setOpdAnalyticsIndex(int opdAnalyticsIndex) {
        this.opdAnalyticsIndex = opdAnalyticsIndex;
    }

    public List<ItemLight> getOpdItems() {
        if (opdItems == null) {
            opdItems = fillOpdItems();
        }
        return opdItems;
    }

    public String navigateToOpdBillPayments() {
        bills = null;
        return "/opd/analytics/opd_bill_payments";
    }

    // This is the setter for selectedItemLightId
    public void setSelectedItemLightId(Long id) {
        this.selectedItemLightId = id;
        if (id != null) {
            // Now use this ID to find the corresponding Item or ItemLight
            Item item = itemController.findItem(id);
            this.itemLight = new ItemLight(item);
            getCurrentBillItem().setItem(item);// Assuming you have such a constructor or method
            // Now itemLight is set to the corresponding ItemLight object
        } else {
            this.itemLight = null;
        }
    }

    public Long getSelectedItemLightId() {
        if (getCurrentBillItem().getItem() != null) {
            selectedItemLightId = getCurrentBillItem().getItem().getId();
        }
        return selectedItemLightId;
    }

    public ItemLight getItemLight() {
        if (getCurrentBillItem().getItem() != null) {
            itemLight = new ItemLight(getCurrentBillItem().getItem());
        }
        return itemLight;
    }

    public void setItemLight(ItemLight itemLight) {
        this.itemLight = itemLight;
        if (itemLight != null) {
            getCurrentBillItem().setItem(itemController.findItem(itemLight.getId()));
            // Initialize quantity to 1 when item is selected
            if (currentBillItemQty == null) {
                currentBillItemQty = 1.0;
            }
        }
    }

    @Override
    public boolean isPatientDetailsEditable() {
        return patientDetailsEditable;
    }

    @Override
    public void setPatientDetailsEditable(boolean patientDetailsEditable) {
        // Allow editing for new patients (id is null), or if user has the privilege for existing patients
        if (patientDetailsEditable && patient != null && patient.getId() != null && !webUserController.hasPrivilege("OpdEditPatientDetails")) {
            JsfUtil.addErrorMessage("You don't have permission to edit patient details");
            this.patientDetailsEditable = false;
            return;
        }
        this.patientDetailsEditable = patientDetailsEditable;
    }

    public List<Payment> getPayments() {
        if (payments == null) {
            payments = new ArrayList<>();
        }
        return payments;
    }

    public void setPayments(List<Payment> payments) {
        this.payments = payments;
    }

    public List<Staff> getCurrentlyWorkingStaff() {
        if (currentlyWorkingStaff == null) {
            reloadCurrentlyWorkingStaff();
        }
        return currentlyWorkingStaff;
    }

    public void setCurrentlyWorkingStaff(List<Staff> currentlyWorkingStaff) {
        this.currentlyWorkingStaff = currentlyWorkingStaff;
    }

    public Staff getSelectedCurrentlyWorkingStaff() {
        return selectedCurrentlyWorkingStaff;
    }

    public void setSelectedCurrentlyWorkingStaff(Staff selectedCurrentlyWorkingStaff) {
        this.selectedCurrentlyWorkingStaff = selectedCurrentlyWorkingStaff;
    }

    public boolean isDuplicatePrint() {
        return duplicatePrint;
    }

    public void setDuplicatePrint(boolean duplicatePrint) {
        this.duplicatePrint = duplicatePrint;
    }

    public Token getToken() {
        return token;
    }

    public void setToken(Token token) {
        this.token = token;
    }

    public Double getTotalHospitalFee() {
        return totalHospitalFee;
    }

    public void setTotalHospitalFee(Double totalHospitalFee) {
        this.totalHospitalFee = totalHospitalFee;
    }

    public Double getTotalSaffFee() {
        return totalSaffFee;
    }

    public void setTotalSaffFee(Double totalSaffFee) {
        this.totalSaffFee = totalSaffFee;
    }

    public boolean isCanChangeSpecialityAndDoctorInAddedBillItem() {
        return canChangeSpecialityAndDoctorInAddedBillItem;
    }

    public void setCanChangeSpecialityAndDoctorInAddedBillItem(boolean canChangeSpecialityAndDoctorInAddedBillItem) {
        boolean config = configOptionController.getBooleanValueByKey("Allow To Change Doctor Speciality And Doctor Added Bill Items in Opd Bill", OptionScope.DEPARTMENT, null, null, null);
        this.canChangeSpecialityAndDoctorInAddedBillItem = config;
    }

    public List<Department> getOpdItemDepartments() {
        if (opdItemDepartments == null) {
            getOpdItems();
        }
        return opdItemDepartments;
    }

    public void setOpdItemDepartments(List<Department> opdItemDepartments) {
        this.opdItemDepartments = opdItemDepartments;
    }

    public Department getSelectedOpdItemDepartment() {
        if (selectedOpdItemDepartment == null) {
            if (opdItemDepartments != null && !opdItemDepartments.isEmpty()) {
                selectedOpdItemDepartment = opdItemDepartments.get(0);
            }
        }
        return selectedOpdItemDepartment;
    }

    public void setSelectedOpdItemDepartment(Department selectedOpdItemDepartment) {
        this.selectedOpdItemDepartment = selectedOpdItemDepartment;
    }

    public void fillDepartmentOpdItems() {
        departmentOpdItems = null;
        opdItems = null;
        itemApplicationController.reloadItems();
        itemController.reloadItems();
        getDepartmentOpdItems();
    }

    public List<ItemLight> getDepartmentOpdItems() {
        if (departmentOpdItems == null) {
            getOpdItems();
            departmentOpdItems = filterItemLightesByDepartment(getOpdItems(), getSelectedOpdItemDepartment());
        }
        return departmentOpdItems;
    }

    public void setDepartmentOpdItems(List<ItemLight> departmentOpdItems) {
        this.departmentOpdItems = departmentOpdItems;
    }

    public List<BillFeeBundleEntry> getBillFeeBundleEntrys() {
        if (billFeeBundleEntrys == null) {
            billFeeBundleEntrys = new ArrayList<>();
        }
        return billFeeBundleEntrys;
    }

    public void setBillFeeBundleEntrys(List<BillFeeBundleEntry> billFeeBundleEntrys) {
        this.billFeeBundleEntrys = billFeeBundleEntrys;
    }

    public boolean isBillSettlingStarted() {
        return billSettlingStarted;
    }

    public void setBillSettlingStarted(boolean billSettlingStarted) {
        this.billSettlingStarted = billSettlingStarted;
    }

    public String getLocalNumber() {
        return localNumber;
    }

    public void setLocalNumber(String localNumber) {
        this.localNumber = localNumber;
    }

    public String getRefNo() {
        if (refNo == null) {
            refNo = getPaymentMethodData().getCredit().getReferralNo();
        }
        return refNo;
    }

    public void setRefNo(String refNo) {
        this.refNo = refNo;
    }

    public double getRemainAmount() {
        return remainAmount;
    }

    public void setRemainAmount(double remainAmount) {
        this.remainAmount = remainAmount;
    }

    public String getReferredByName() {
        return referredByName;
    }

    public void setReferredByName(String referredByName) {
        this.referredByName = referredByName;
    }

    public Double getCurrentBillItemQty() {
        return currentBillItemQty;
    }

    public void setCurrentBillItemQty(Double currentBillItemQty) {
        this.currentBillItemQty = currentBillItemQty;
    }

    public PatientEncounter getPatientEncounter() {
        return patientEncounter;
    }

    public void setPatientEncounter(PatientEncounter patientEncounter) {
        this.patientEncounter = patientEncounter;
    }

    public String getIndication() {
        return indication;
    }

    public void setIndication(String indication) {
        this.indication = indication;
    }

    public Patient getChiefHouseHolder() {
        return chiefHouseHolder;
    }

    public void setChiefHouseHolder(Patient chiefHouseHolder) {
        this.chiefHouseHolder = chiefHouseHolder;
    }

    public MembershipScheme getCurrentPatientMembershipScheme() {
        return currentPatientMembershipScheme;
    }

    public void setCurrentPatientMembershipScheme(MembershipScheme currentPatientMembershipScheme) {
        this.currentPatientMembershipScheme = currentPatientMembershipScheme;
    }

    public Family getCurrentPatientFamily() {
        return currentPatientFamily;
    }

    public void setCurrentPatientFamily(Family currentPatientFamily) {
        this.currentPatientFamily = currentPatientFamily;
    }

    public Priority getCurrentBillItemPriority() {
        if (currentBillItemPriority == null) {
            currentBillItemPriority = Priority.NORMAL;
        }
        return currentBillItemPriority;
    }

    public void setCurrentBillItemPriority(Priority currentBillItemPriority) {
        this.currentBillItemPriority = currentBillItemPriority;
    }

    public List<CreditCompanyDetailsDto> getPreviousCreditCompany() {
        return previousCreditCompany;
    }

    public void setPreviousCreditCompany(List<CreditCompanyDetailsDto> previousCreditCompany) {
        this.previousCreditCompany = previousCreditCompany;
    }

    public boolean isNeedSpecialAttentionInOpdBilling() {
        return needSpecialAttentionInOpdBilling;
    }

    public void setNeedSpecialAttentionInOpdBilling(boolean needSpecialAttentionInOpdBilling) {
        this.needSpecialAttentionInOpdBilling = needSpecialAttentionInOpdBilling;
    }

}
