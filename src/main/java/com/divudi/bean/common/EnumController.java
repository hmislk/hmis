/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.bean.common;

import com.divudi.core.data.*;
import com.divudi.core.data.ScheduledProcess;
import com.divudi.core.data.ScheduledFrequency;
import com.divudi.core.data.analytics.ReportTemplateColumn;
import com.divudi.core.data.analytics.ReportTemplateFilter;
import com.divudi.core.data.hr.*;
import com.divudi.core.data.inward.AdmissionStatus;
import com.divudi.core.data.inward.AdmissionTypeEnum;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.data.inward.PatientEncounterComponentType;
import com.divudi.core.data.lab.PatientInvestigationStatus;
import com.divudi.core.data.lab.Priority;
import com.divudi.core.data.lab.SearchDateType;
import com.divudi.core.data.lab.TestHistoryType;
import com.divudi.core.entity.Person;
import com.divudi.service.BillService;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.enterprise.context.ApplicationScoped;
import javax.inject.Inject;
import javax.inject.Named;

/**
 *
 * @author safrin
 */
@Named
@ApplicationScoped
public class EnumController implements Serializable {

    @EJB
    BillService billService;

    @Inject
    ConfigOptionApplicationController configOptionApplicationController;

    @EJB
    com.divudi.service.inward.InwardProfessionalFeeClassificationService professionalFeeClassificationService;

    // PaymentScheme removed from instance field to avoid cross-user state in ApplicationScoped bean
    // Use local variables or session-scoped beans for user-specific state
    private List<Class<? extends Enum<?>>> enumList;
    List<PaymentMethod> paymentMethodsForOpdBilling;
    private List<PaymentMethod> paymentMethodsForGrn;
    private List<PaymentMethod> paymentMethodsForDirectPurchase;
    List<PaymentMethod> paymentMethodsForChanneling;
    List<PaymentMethod> paymentMethodsForChannelSettling;
    List<PaymentMethod> paymentMethodsForPharmacyBilling;
    private List<PaymentMethod> paymentMethodsForPettyCashBilling;
    private List<PaymentMethod> paymentMethodsUnderMultipleForPharmacyBilling;
    private List<PaymentMethod> paymentMethodsForMultiplePaymentMethod;
    private List<PaymentMethod> paymentMethodsForPatientDepositRefund;
    private List<PaymentMethod> paymentMethodsForPatientDepositCancel;
    private List<PaymentMethod> paymentMethodsForStaffCreditSettle;
    private List<PaymentMethod> paymentMethodsForPatientDeposit;
    private List<PaymentMethod> paymentMethodsForOpdBillCanceling;
    SessionNumberType[] sessionNumberTypes;
    private List<PatientInvestigationStatus> patientInvestigationStatuses;
    private List<PaymentMethod> paymentTypeOfPaymentMethods;

    private List<PatientInvestigationStatus> availableStatusforCancel;

    private List<BillTypeAtomic> allUtilizedBillTypeAtomics;
    private List<BillTypeAtomic> allUtilizedBillTypeAtomicsForPharmacy;
    private List<BillTypeAtomic> billTypeAtomicsForPharmacyBillSearch;

    private List<PettyCashType> pettyCashBillTypes;

    @PostConstruct
    public void init() {
        enumList = new ArrayList<>();
        enumList.add(PaymentMethod.class);
        enumList.add(PaperType.class);
        enumList.add(ItemType.class);
        enumList.add(DiscountType.class);
    }

    public List<PettyCashType> getPettyCashBillTypes() {
        if (pettyCashBillTypes == null) {
            pettyCashBillTypes = new ArrayList<>();
            pettyCashBillTypes.add(PettyCashType.STAFF);
            pettyCashBillTypes.add(PettyCashType.DEPARTMENT);
            pettyCashBillTypes.add(PettyCashType.PERSON);
            pettyCashBillTypes.add(PettyCashType.NEWPERSON);
        }
        return pettyCashBillTypes;
    }

    List<InwardChargeType> roomChargeType;

    public List<InwardChargeType> getRoomChargeType() {
        if (roomChargeType == null) {
            roomChargeType = new ArrayList<>();
            roomChargeType.add(InwardChargeType.AdministrationCharge);
            roomChargeType.add(InwardChargeType.LinenCharges);
            roomChargeType.add(InwardChargeType.MaintainCharges);
            roomChargeType.add(InwardChargeType.MedicalCareICU);
            roomChargeType.add(InwardChargeType.MOCharges);
            roomChargeType.add(InwardChargeType.NursingCharges);
            roomChargeType.add(InwardChargeType.RoomCharges);
        }
        return roomChargeType;
    }

    public Sex[] getSex() {
        return Sex.values();
    }

    public List<PaymentMethod> getPaymentMethodsForOpdBilling() {
        if (paymentMethodsForOpdBilling == null) {
            fillPaymentMethodsForOpdBilling();
        }
        return paymentMethodsForOpdBilling;
    }

    public List<PaymentMethod> getPaymentMethodsForPackageBilling() {
        if (paymentMethodsForOpdBilling == null) {
            fillPaymentMethodsForPackageBilling();
        }
        return paymentMethodsForOpdBilling;
    }

    public List<PaymentMethod> getPaymentMethodsForPackageBillingWIthoutMultiple() {
        if (paymentMethodsForOpdBilling == null) {
            fillPaymentMethodsForPackageBilling();
        }
        try {
            paymentMethodsForOpdBilling.remove(PaymentMethod.MultiplePaymentMethods);
        } catch (Exception e) {

        }
        return paymentMethodsForOpdBilling;
    }

    public void resetPaymentMethods() {
        paymentMethodsForOpdBilling = null;
        paymentMethodsForChanneling = null;
        paymentMethodsForChannelSettling = null;
        paymentMethodsForPharmacyBilling = null;
        paymentMethodsUnderMultipleForPharmacyBilling = null;
        paymentMethodsForPettyCashBilling = null;
        paymentMethodsForMultiplePaymentMethod = null;
        paymentMethodsForPatientDepositRefund = null;
        paymentMethodsForPatientDepositCancel = null;
        paymentMethodsForStaffCreditSettle = null;
        paymentMethodsForPatientDeposit = null;
        paymentMethodsForOpdBillCanceling = null;
        paymentMethodsForGrn = null;
        paymentMethodsForDirectPurchase = null;
    }

    public void fillPaymentMethodsForPatientDeposit() {
        // Build into a local list: loading config options can reset the shared field mid-loop (#26262).
        List<PaymentMethod> built = new ArrayList<>();
        for (PaymentMethod pm : PaymentMethod.values()) {
            boolean include = configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for Patient Deposit", true);
            if (include) {
                built.add(pm);
            }
        }
        paymentMethodsForPatientDeposit = built;
    }

    public void fillPaymentMethodsForOpdBilling() {
        // Build into a local list: loading config options can reset the shared field mid-loop (#26262).
        List<PaymentMethod> built = new ArrayList<>();
        for (PaymentMethod pm : PaymentMethod.values()) {
            boolean include = configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for OPD Billing", true);
            if (include) {
                built.add(pm);
            }
        }
        paymentMethodsForOpdBilling = built;
    }

    public void fillPaymentMethodsForGrn() {
        // Build into a local list: loading config options can reset the shared field mid-loop (#26262).
        List<PaymentMethod> built = new ArrayList<>();
        for (PaymentMethod pm : PaymentMethod.values()) {
            boolean include;
            if (pm == PaymentMethod.Cash || pm == PaymentMethod.Credit) {
                include = configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for GRN", true);
            } else {
                include = configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for GRN", false);
            }
            if (include) {
                built.add(pm);
            }
        }
        paymentMethodsForGrn = built;
    }

    public void fillPaymentMethodsForDirectPurchase() {
        paymentMethodsForDirectPurchase = new ArrayList<>();
        // Include other methods based on configuration (default false)
        for (PaymentMethod pm : PaymentMethod.values()) {
            boolean include;
            if (pm == PaymentMethod.Cash || pm == PaymentMethod.Credit) {
                include = configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for Direct Purchase", true);
            } else {
                include = configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for Direct Purchase", false);
            }

            if (include) {
                paymentMethodsForDirectPurchase.add(pm);
            }
        }
    }

    public void fillPaymentMethodsForPackageBilling() {
        // Build into a local list: loading config options can reset the shared field mid-loop (#26262).
        List<PaymentMethod> built = new ArrayList<>();
        for (PaymentMethod pm : PaymentMethod.values()) {
            boolean include = configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for Package Billing", true);
            if (include) {
                built.add(pm);
            }
        }
        paymentMethodsForOpdBilling = built;
    }

    public List<PaymentMethod> getPaymentMethodsForChanneling() {
        if (paymentMethodsForChanneling == null) {
            fillPaymentMethodsForChanneling();
        }
        return paymentMethodsForChanneling;
    }

    public List<InvestigationReportType> getInvestigationReportTypes() {
        return Arrays.asList(InvestigationReportType.values());
    }

    public List<PaymentMethod> getPaymentMethodsForChannelSettling() {
        if (paymentMethodsForChannelSettling == null) {
            fillPaymentMethodsForChannelSettling();
        }
        return paymentMethodsForChannelSettling;
    }

    public void fillPaymentMethodsForChanneling() {
        // Build into a local list: loading config options can reset the shared field mid-loop (#26262).
        List<PaymentMethod> built = new ArrayList<>();
        for (PaymentMethod pm : PaymentMethod.values()) {
            if (pm == PaymentMethod.PatientDeposit) {
                continue; // see withoutPatientDeposit
            }
            boolean include = configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for Channeling", true);
            if (include) {
                built.add(pm);
            }
        }
        paymentMethodsForChanneling = built;
    }

    public void fillPaymentMethodsForChannelSettling() {
        // Build into a local list: loading config options can reset the shared field mid-loop (#26262).
        List<PaymentMethod> built = new ArrayList<>();
        for (PaymentMethod pm : PaymentMethod.values()) {
            if (!pm.equals(PaymentMethod.OnCall) && pm != PaymentMethod.PatientDeposit) {
                boolean include = configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for Channeling", true);
                if (include) {
                    built.add(pm);
                }
            }
        }
        paymentMethodsForChannelSettling = built;
    }

    /**
     * Methods for the filter of a channel report. It has Patient Deposit, because
     * older bookings are paid with it; new channel, clinic and optician bills do
     * not offer it.
     */
    public List<PaymentMethod> getPaymentMethodsForChannelReports() {
        List<PaymentMethod> built = new ArrayList<>(getPaymentMethodsForChannelSettling());
        if (configOptionApplicationController.getBooleanValueByKey(PaymentMethod.PatientDeposit.getLabel() + " is available for Channeling", true)) {
            built.add(PaymentMethod.PatientDeposit);
        }
        return built;
    }

    /** The pharmacy methods without Patient Deposit. */
    public List<PaymentMethod> getPaymentMethodsForOpticianSale() {
        return withoutPatientDeposit(getPaymentMethodsForPharmacyBilling());
    }

    /** The OPD methods without Patient Deposit. */
    public List<PaymentMethod> getPaymentMethodsForOpticianRepair() {
        return withoutPatientDeposit(getPaymentMethodsForOpdBilling());
    }

    /**
     * Channel, clinic and optician bills do not offer Patient Deposit. A copy is
     * returned: the OPD and pharmacy pages use the given list.
     */
    private static List<PaymentMethod> withoutPatientDeposit(List<PaymentMethod> methods) {
        List<PaymentMethod> built = new ArrayList<>(methods);
        built.remove(PaymentMethod.PatientDeposit);
        return built;
    }

    public List<PaymentMethod> getPaymentMethodsForPharmacyBilling() {
        if (paymentMethodsForPharmacyBilling == null) {
            fillPaymentMethodsForPharmacyBilling();
        }
        return paymentMethodsForPharmacyBilling;
    }

    public List<PaymentMethod> getPaymentMethodsForPettyCashBilling() {
        if (paymentMethodsForPettyCashBilling == null) {
            fillPaymentMethodsForPettyCashBilling();
        }
        return paymentMethodsForPettyCashBilling;
    }

    public List<PaymentMethod> getPaymentMethodsForPharmacyBillCancellations() {
        List<PaymentMethod> paymentMethodsForPharmacyBillCancellations = new ArrayList<>();
        if (paymentMethodsForPharmacyBilling == null) {
            fillPaymentMethodsForPharmacyBilling();
        }
        if (paymentMethodsForPharmacyBilling == null) {
            paymentMethodsForPharmacyBilling = new ArrayList<>();
        }
        if (paymentMethodsForPharmacyBilling.isEmpty()) {
            paymentMethodsForPharmacyBilling.add(PaymentMethod.Cash);
            paymentMethodsForPharmacyBilling.add(PaymentMethod.Card);
        }
        paymentMethodsForPharmacyBillCancellations.addAll(paymentMethodsForPharmacyBilling);
        try {
            paymentMethodsForPharmacyBillCancellations.remove(PaymentMethod.MultiplePaymentMethods);
        } catch (Exception e) {
        }
        return paymentMethodsForPharmacyBillCancellations;
    }

    public void fillPaymentMethodsForPharmacyBilling() {
        // Build into a local list: loading config options can reset the shared field mid-loop (#26262).
        List<PaymentMethod> built = new ArrayList<>();
        for (PaymentMethod pm : PaymentMethod.values()) {
            boolean include = configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for Pharmacy Billing", true);
            if (include) {
                built.add(pm);
            }
        }
        paymentMethodsForPharmacyBilling = built;
    }

    public void fillPaymentMethodsForPettyCashBilling() {
        // Build into a local list: loading config options can reset the shared field mid-loop (#26262).
        List<PaymentMethod> built = new ArrayList<>();
        for (PaymentMethod pm : PaymentMethod.values()) {
            boolean include = false;
            if (pm == PaymentMethod.Cash) {
                include = configOptionApplicationController.getBooleanValueByKey(
                        pm.getLabel() + " is available for Petty Cash Billing", true); // DEFAULT TRUE
            } else {
                include = configOptionApplicationController.getBooleanValueByKey(
                        pm.getLabel() + " is available for Petty Cash Billing", false); // DEFAULT FALSE
            }
            if (include) {
                built.add(pm);
            }
        }
        paymentMethodsForPettyCashBilling = built;
    }

    public void fillPaymentMethodsUnderMultipleForPharmacyBilling() {
        // Build into a local list: loading config options can reset the shared field mid-loop (#26262).
        List<PaymentMethod> built = new ArrayList<>();
        for (PaymentMethod pm : PaymentMethod.values()) {
            if (pm == PaymentMethod.MultiplePaymentMethods) {
                continue;
            }
            if (pm == PaymentMethod.Credit) {
                continue;
            }
            if (pm == PaymentMethod.Staff) {
                continue;
            }
            boolean include = configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for Pharmacy Billing", true);
            if (include) {
                built.add(pm);
            }
        }
        paymentMethodsUnderMultipleForPharmacyBilling = built;
    }

    public List<PaymentMethod> getPaymentTypeOfPaymentMethods(PaymentType paymentType) {
        paymentTypeOfPaymentMethods = new ArrayList<>();
        for (PaymentMethod pm : PaymentMethod.asList()) {
            if (pm.getPaymentType() == paymentType) {
                paymentTypeOfPaymentMethods.add(pm);
            }
        }
        return paymentTypeOfPaymentMethods;
    }

    public void setPaymentTypeOfPaymentMethods(List<PaymentMethod> paymentTypeOfPaymentMethods) {
        this.paymentTypeOfPaymentMethods = paymentTypeOfPaymentMethods;
    }

    public List<SearchDateType> getSearchDateTypes() {
        return Arrays.asList(SearchDateType.values());
    }

    public List<String> getEnumValues(String enumClassName) {
        try {
            Class<?> enumClass = Class.forName(enumClassName);
            if (enumClass.isEnum()) {
                Object[] enumConstants = enumClass.getEnumConstants();
                return Arrays.stream(enumConstants)
                        .map(e -> ((Enum<?>) e).name())
                        .collect(Collectors.toList());
            }
        } catch (ClassNotFoundException e) {
            return new ArrayList<>();
        }
        return new ArrayList<>();
    }

    public <E extends Enum<E>> E getEnumValue(Class<E> enumType, String enumName) {
        for (E enumConstant : enumType.getEnumConstants()) {
            if (enumConstant.name().equals(enumName)) {
                return enumConstant;
            }
        }
        return null; // Return null if no match is found
    }

    public List<Priority> getPriorities() {
        List<Priority> list = new ArrayList<>();
        list.add(Priority.NORMAL);
        list.add(Priority.HIGH);
        list.add(Priority.URGENT);
        list.add(Priority.CRITICAL);

        return list;
    }

    public List<CategoryType> getCategoryTypes() {
        return Arrays.asList(CategoryType.values());
    }

    public List<HistoryType> getHistoryTypes() {
        return Arrays.asList(HistoryType.values());
    }

    public List<ScheduledProcess> getScheduledProcesses() {
        return Arrays.asList(ScheduledProcess.values());
    }

    public List<EmployeeStatus> getEmploymentStatuses() {
        return Arrays.asList(EmployeeStatus.values());
    }

    public List<ScheduledFrequency> getScheduledFrequencies() {
        return Arrays.asList(ScheduledFrequency.values());
    }

    public Dashboard[] getDashboardTypes() {
        return Dashboard.values();
    }

    public SessionNumberType[] getSessionNumberTypes() {
        sessionNumberTypes = SessionNumberType.values();
        return sessionNumberTypes;
    }

    public List<PatientInvestigationStatus> getPatientInvestigationStatuses() {
        patientInvestigationStatuses = Arrays.asList(PatientInvestigationStatus.values());
        return patientInvestigationStatuses;
    }

    public List<LoginPage> getLoginPages() {
        return Arrays.asList(LoginPage.values());
    }

    public List<ReportViewType> getReportViewTypes() {
        return Arrays.asList(ReportViewType.values());
    }

    public List<ReportViewType> getPharmacyIncomeReportViewTypes() {
        return Arrays.asList(
                ReportViewType.BY_BILL,
                ReportViewType.BY_BILL_TYPE,
                ReportViewType.BY_DISCOUNT_TYPE_AND_ADMISSION_TYPE,
                ReportViewType.BY_BILL_TYPE_AND_DISCOUNT_TYPE_AND_ADMISSION_TYPE
        //                ReportViewType.BY_ITEM
        );
    }

    public List<ReportViewType> getPharmacyProcurementByBillItemViewTypes() {
        return Arrays.asList(
                ReportViewType.BY_BILL,
                ReportViewType.BY_BILL_ITEM
        );
    }

    public List<ReportViewType> getPharmacyIncomeCostReportViewTypes() {
        return Arrays.asList(
                ReportViewType.BY_BILL,
                ReportViewType.BY_BILL_ITEM,
                ReportViewType.BY_BILL_TYPE
        );
    }

    public ItemListingStrategy[] getItemListingStrategys() {
        return ItemListingStrategy.values();
    }

    public SymanticType[] getSymanticTypes() {
        return SymanticType.values();
    }

    public ItemListingStrategy[] getOpdItemListingStrategys() {
        ItemListingStrategy[] sts
                = {ItemListingStrategy.ALL_ITEMS,
                    ItemListingStrategy.SITE_FEE_ITEMS,
                    ItemListingStrategy.ITEMS_OF_LOGGED_DEPARTMENT,
                    ItemListingStrategy.ITEMS_OF_LOGGED_INSTITUTION,
                    ItemListingStrategy.ITEMS_MAPPED_TO_LOGGED_DEPARTMENT,
                    ItemListingStrategy.ITEMS_MAPPED_TO_LOGGED_INSTITUTION};
        return sts;
    }

    public ItemListingStrategy[] getCcItemListingStrategys() {
        ItemListingStrategy[] sts
                = {ItemListingStrategy.ALL_ITEMS,
                    ItemListingStrategy.ITEMS_OF_SELECTED_DEPARTMENT,
                    ItemListingStrategy.ITEMS_OF_SELECTED_INSTITUTIONS,
                    ItemListingStrategy.ITEMS_MAPPED_TO_SELECTED_DEPARTMENT,
                    ItemListingStrategy.ITEMS_MAPPED_TO_SELECTED_INSTITUTION,
                    ItemListingStrategy.ITEMS_OF_LOGGED_DEPARTMENT,
                    ItemListingStrategy.ITEMS_OF_LOGGED_INSTITUTION,
                    ItemListingStrategy.ITEMS_MAPPED_TO_LOGGED_DEPARTMENT,
                    ItemListingStrategy.ITEMS_MAPPED_TO_LOGGED_INSTITUTION};
        return sts;
    }

    public ItemListingStrategy[] getInwardItemListingStrategys() {
        ItemListingStrategy[] sts
                = {ItemListingStrategy.ALL_ITEMS,
                    ItemListingStrategy.ITEMS_OF_LOGGED_DEPARTMENT,
                    ItemListingStrategy.ITEMS_OF_LOGGED_INSTITUTION,
                    ItemListingStrategy.ITEMS_MAPPED_TO_LOGGED_DEPARTMENT,
                    ItemListingStrategy.ITEMS_MAPPED_TO_LOGGED_INSTITUTION};
        return sts;
    }

    public RestAuthenticationType[] getRestAuthenticationTypes() {
        return RestAuthenticationType.values();
    }

    public BillItemStatus[] getBillItemStatuses() {
        return BillItemStatus.values();
    }

    public AdmissionStatus[] getAdmissionStatuses() {
        return AdmissionStatus.values();
    }

    public CssVerticalAlign[] getCssVerticalAlign() {
        return CssVerticalAlign.values();
    }

    public DepartmentListMethod[] getDepartmentListMethods() {
        return DepartmentListMethod.values();
    }

    public DepartmentType[] getDepartmentType() {
        return DepartmentType.values();
    }

    public ApplicationInstitution[] getApplicationInstitutions() {
        return ApplicationInstitution.values();
    }

    public PaperType[] getPaperTypes() {
        return PaperType.values();
    }

    public ReportItemType[] getReportItemTypes() {
        Person p;
        return ReportItemType.values();
    }

    public LeaveType[] getLeaveType() {
        LeaveType[] ltp = {LeaveType.Annual,
            LeaveType.AnnualHalf,
            LeaveType.Casual,
            LeaveType.CasualHalf,
            LeaveType.DutyLeave,
            LeaveType.DutyLeaveHalf,
            LeaveType.Lieu,
            LeaveType.LieuHalf,
            LeaveType.Maternity1st,
            LeaveType.Maternity2nd,
            LeaveType.Medical,
            LeaveType.No_Pay,
            LeaveType.No_Pay_Half};
        return ltp;
    }

    public List<InvestigationItemType> getAvailbleInvestigationItemType() {
        List<InvestigationItemType> list = new ArrayList<>();
        list.add(InvestigationItemType.Value);
        list.add(InvestigationItemType.Image);
        list.add(InvestigationItemType.ExternalImage);
        list.add(InvestigationItemType.ReportImage);
        list.add(InvestigationItemType.Calculation);
        list.add(InvestigationItemType.Flag);
        list.add(InvestigationItemType.Html);
        list.add(InvestigationItemType.Template);
        return list;
    }

    public Times[] getTimeses() {
        return new Times[]{Times.inTime, Times.outTime};
    }

    public void setSessionNumberTypes(SessionNumberType[] sessionNumberTypes) {
        this.sessionNumberTypes = sessionNumberTypes;
    }

    public FeeType[] getFeeTypes() {
        return FeeType.values();
    }

    public DayType[] getDayTypes() {
        return DayType.values();
    }

    public DayType[] getDayTypeForShift() {
        DayType[] dayTypes = {DayType.Normal, DayType.DayOff, DayType.SleepingDay, DayType.Poya};

        return dayTypes;
    }

    public DayType[] getDayTypesForPh() {
        DayType[] dayTypes = {DayType.MurchantileHoliday, DayType.Poya, DayType.PublicHoliday};

        return dayTypes;
    }

    public InvestigationItemType[] getInvestigationItemTypes() {
        return InvestigationItemType.values();
    }

    public InvestigationItemValueType[] getInvestigationItemValueTypes() {
        return InvestigationItemValueType.values();
    }

    public PaysheetComponentType[] getAddingComponentTypes() {
        return PaysheetComponentType.addition.children();

    }

    public BillType[] getBillTypes() {
        return BillType.values();
    }

    public BillTypeAtomic[] getBillTypesAtomic() {
        return BillTypeAtomic.values();
    }

    public List<BillTypeAtomic> getBillTypesAtomicForLabTests() {
        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.add(BillTypeAtomic.CC_BILL);
        btas.add(BillTypeAtomic.CC_BILL_CANCELLATION);
        btas.add(BillTypeAtomic.CC_BILL_REFUND);
        btas.add(BillTypeAtomic.OPD_BILL_WITH_PAYMENT);
        btas.add(BillTypeAtomic.OPD_BILL_CANCELLATION);
        btas.add(BillTypeAtomic.OPD_BILL_CANCELLATION_DURING_BATCH_BILL_CANCELLATION);
        btas.add(BillTypeAtomic.OPD_BILL_REFUND);
        btas.add(BillTypeAtomic.INWARD_SERVICE_BILL);
        btas.add(BillTypeAtomic.INWARD_SERVICE_BILL_CANCELLATION);
        btas.add(BillTypeAtomic.INWARD_SERVICE_BILL_REFUND);
        return btas;
    }

    public List<RequestType> getRequestTypes() {
        List<RequestType> rt = new ArrayList<>();
        rt.add(RequestType.BILL_CANCELLATION);
        rt.add(RequestType.ITEM_REFUND);
        rt.add(RequestType.FULL_REFUND);
        rt.add(RequestType.PARTIAL_REFUND);
        rt.add(RequestType.SERVICE_REFUND);
        rt.add(RequestType.DRAWER_ADJUSTMENT);
        rt.add(RequestType.NON_CASH_SETTLEMENT_APPROVAL);
        rt.add(RequestType.PETTYCASH_APROVEL);
        rt.add(RequestType.PETTYCASH_CANCELLATION);
        rt.add(RequestType.PHARMACY_RETAIL_SALE_RETURN_APPROVAL);
        rt.add(RequestType.PHARMACY_STOCK_QTY_ADJUSTMENT_APPROVAL);
        rt.add(RequestType.PHARMACY_PRICE_ADJUSTMENT_APPROVAL);
        rt.add(RequestType.PHARMACY_EXPIRY_DATE_ADJUSTMENT_APPROVAL);
        //rt.add(RequestType.EDIT_REQUEST);
        //rt.add(RequestType.INFORMATION_UPDATE);
        //rt.add(RequestType.QUANTITY_CHANGE);
        //rt.add(RequestType.DATE_MODIFICATION);
        return rt;
    }

    public List<RequestStatus> getRequestStatus() {
        List<RequestStatus> rs = new ArrayList<>();
        rs.add(RequestStatus.PENDING);
        rs.add(RequestStatus.UNDER_REVIEW);
        rs.add(RequestStatus.APPROVED);
        rs.add(RequestStatus.REJECTED);
        rs.add(RequestStatus.COMPLETED);
        rs.add(RequestStatus.CANCELLED);
        rs.add(RequestStatus.EXPIRED);
        return rs;
    }

    public List<AppointmentType> getAppointmentTypes() {
        List<AppointmentType> apt = new ArrayList<>();
        apt.add(AppointmentType.IP_APPOINTMENT);
        return apt;
    }

    public List<AppointmentStatus> getAppointmentStatus() {
        List<AppointmentStatus> aps = new ArrayList<>();
        aps.add(AppointmentStatus.PENDING);
        aps.add(AppointmentStatus.COMPLETE);
        aps.add(AppointmentStatus.CANCEL);
        return aps;
    }

    public List<BillTypeAtomic> getBillTypesAtomic(String query) {
        return Arrays.stream(BillTypeAtomic.values())
                .filter(bt -> bt.getLabel().toLowerCase().contains(query.toLowerCase()))
                .collect(Collectors.toList());
    }

    public List<String> completeBillTypeAtomics(String query) {
        return Arrays.stream(BillTypeAtomic.values())
                .map(Enum::toString) // Using toString() to get the string representation of the enum
                .filter(name -> name.toLowerCase().contains(query.toLowerCase()))
                .collect(Collectors.toList());
    }

    public List<String> completeReportTemplateColumns(String query) {
        return Arrays.stream(ReportTemplateColumn.values())
                .map(ReportTemplateColumn::getLabel) // Using getLabel() to get the user-friendly string
                .filter(label -> label.toLowerCase().contains(query.toLowerCase())) // Filtering based on query
                .collect(Collectors.toList()); // Collecting results into a List
    }

    public List<String> completeReportTemplateFilters(String query) {
        return Arrays.stream(ReportTemplateFilter.values())
                .map(ReportTemplateFilter::getLabel) // Using getLabel() to get the user-friendly string
                .filter(label -> label.toLowerCase().contains(query.toLowerCase())) // Filtering based on query
                .collect(Collectors.toList()); // Collecting results into a List
    }

    public StaffWelfarePeriod[] getStaffWelfarePeriods() {
        return StaffWelfarePeriod.values();
    }

    public BillClassType[] getBillClassTypes() {
        return BillClassType.values();
    }

    public CalculationType[] getCalculationTypes() {
        return CalculationType.values();
    }

    public PaysheetComponentType[] getDiductionComponentTypes() {
        return PaysheetComponentType.subtraction.children();

    }

    public PaysheetComponentType[] getPaysheetComponentTypes() {
        List<PaysheetComponentType> list = new ArrayList<>();

        for (PaysheetComponentType pct : PaysheetComponentType.addition.children()) {
            list.add(pct);
        }

        for (PaysheetComponentType pct : PaysheetComponentType.subtraction.children()) {
            list.add(pct);
        }

        return list.toArray(new PaysheetComponentType[list.size()]);
    }

    public List<PaysheetComponentType> getPaysheetComponentTypesUserDefinded() {
        return PaysheetComponentType.addition.getUserDefinedComponents();
    }

    public List<PaysheetComponentType> getPaysheetComponentTypesSystemDefinded() {
        return PaysheetComponentType.addition.getSystemDefinedComponents();
    }

    public Title[] getTitle() {
        return Title.values();
    }

    public Title[] getTitleDoctor() {
        Title[] tem = {
            Title.Dr,
            Title.DrMrs,
            Title.DrMs,
            Title.DrMiss,
            Title.Prof,
            Title.ProfMrs,
            Title.Mr,
            Title.Ms,
            Title.Miss,
            Title.Mrs,
            Title.Other,};
        return tem;
    }

    public Sex[] getGender() {
        Sex[] sexes = {Sex.Male, Sex.Female};
        return sexes;
    }

    public PaymentMethod[] getPaymentMethodForAdmission() {
        PaymentMethod[] tmp = {PaymentMethod.Credit, PaymentMethod.Cash};
        return tmp;
    }

    /**
     * Every inward charge type the hospital actually uses. A hospital that merges
     * assisting fees into professional fees does not have an Assisting Charge at
     * all, so it is filtered out here rather than at each call site (issue #23543).
     */
    public InwardChargeType[] getInwardChargeTypes() {
        // ComputedVAT is a calculated row of the inward bill, never a charge type for a service (#17491).
        return professionalFeeClassificationService.visible(Arrays.stream(InwardChargeType.values())
                .filter(t -> t != InwardChargeType.ComputedVAT)
                .toArray(InwardChargeType[]::new));
    }

    /**
     * The three inpatient professional Fee Categories, for the Speciality
     * admin page's Default Professional Fee Category (issue #23983).
     */
    public InwardChargeType[] getProfessionalFeeCategories() {
        return new InwardChargeType[]{
            InwardChargeType.ProfessionalCharge,
            InwardChargeType.DoctorAndNurses,
            InwardChargeType.TechnicianAndParamedicalCharge};
    }

    public InwardChargeType[] getInwardChargeTypesForSetting() {
        InwardChargeType[] settable = Arrays.stream(InwardChargeType.values())
                .filter(InwardChargeType::isAllowToSetItems)
                .toArray(InwardChargeType[]::new);
        return professionalFeeClassificationService.visible(settable);
    }

    public PatientEncounterComponentType[] getPatientEncounterComponentTypes() {
        return PatientEncounterComponentType.values();
    }

    public BillType[] getCashFlowBillTypes() {
        BillType[] b = {
            BillType.OpdBill,
            BillType.PaymentBill,
            BillType.PettyCash,
            BillType.CashRecieveBill,
            BillType.AgentPaymentReceiveBill,
            BillType.InwardPaymentBill,
            BillType.PharmacySale,
            BillType.ChannelCash,
            BillType.ChannelPaid,
            BillType.GrnPaymentPre,
            BillType.CollectingCentrePaymentReceiveBill,//            BillType.PharmacyPurchaseBill,
        //            BillType.GrnPayment,
        };

        return b;
    }

    public BillType[] getCashFlowBillTypesCashier() {
        BillType[] b = {
            BillType.OpdBill,
            BillType.PaymentBill,
            BillType.PettyCash,
            BillType.CashRecieveBill,
            BillType.AgentPaymentReceiveBill,
            BillType.InwardPaymentBill,
            BillType.PharmacySale,
            BillType.GrnPaymentPre,
            BillType.CollectingCentrePaymentReceiveBill,};

        return b;
    }

    public BillType[] getCashFlowBillTypesChannel() {
        BillType[] b = {
            BillType.ChannelCash,
            BillType.ChannelPaid,
            BillType.ChannelProPayment,
            BillType.ChannelIncomeBill,
            BillType.ChannelExpenesBill,};

        return b;
    }

    public BillType[] getStoreBillTypes() {

        BillType[] b = {
            BillType.StoreGrnBill,
            BillType.StoreGrnReturn,
            BillType.StoreOrder,
            BillType.StoreOrderApprove,
            BillType.StorePre,
            BillType.StorePurchase,
            BillType.StoreSale,
            BillType.StoreAdjustment,
            BillType.StorePurchaseReturn,
            BillType.StoreTransferRequest,
            BillType.StoreTransferIssue,};

        return b;
    }

    public BillType[] getPharmacyBillTypes() {
        BillType[] b = {
            BillType.PharmacyGrnBill,
            BillType.PharmacyGrnReturn,
            BillType.PharmacyReturnWithoutTraising,
            BillType.PharmacyOrder,
            BillType.PharmacyOrderApprove,
            BillType.PharmacyPre,
            BillType.PharmacyPurchaseBill,
            BillType.PharmacySale,
            BillType.PharmacyAdjustment,
            BillType.PurchaseReturn,
            BillType.GrnPaymentPre,
            BillType.PharmacyTransferRequest,
            BillType.PharmacyTransferIssue,
            BillType.PharmacyWholeSale,
            BillType.PharmacyIssue,
            BillType.PharmacyTransferReceive};

        return b;
    }

    public BillType[] getPharmacyBillTypes2() {
        BillType[] b = {
            BillType.PharmacySale,
            BillType.PharmacyAdjustment,
            BillType.PharmacyTransferIssue,
            BillType.PharmacyIssue,
            BillType.PharmacyBhtPre};

        return b;
    }

    public BillType[] getPharmacyBillTypesForMovementReports() {
        BillType[] b = {
            BillType.PharmacySale,
            BillType.PharmacyWholeSale,
            BillType.PharmacyBhtPre,
            BillType.PharmacyIssue,
            BillType.PharmacyTransferIssue,
            BillType.PharmacyDisposalIssue};
        return b;
    }

    public BillType[] getPharmacyBillTypes3() {
        BillType[] b = {
            BillType.PharmacyPre,
            BillType.PharmacyWholesalePre,
            BillType.PharmacyAdjustment,
            BillType.PharmacyTransferIssue,
            BillType.PharmacyIssue,
            BillType.PharmacyBhtPre};

        return b;
    }

    public BillType[] getPharmacyBillTypes4() {
        BillType[] b = {
            BillType.PharmacyPre,
            BillType.PharmacyWholesalePre,
            BillType.PharmacyAdjustment,
            BillType.PharmacyTransferIssue,
            BillType.PharmacyIssue,
            BillType.PharmacyBhtPre,
            BillType.PharmacyDisposalIssue};

        return b;
    }

    public BillType[] getPharmacySaleBillTypes() {
        BillType[] bt = {
            BillType.PharmacySale,
            BillType.PharmacyWholeSale,};
        return bt;
    }

    public PaymentMethod[] getPaymentMethods() {
        PaymentMethod[] p = {
            PaymentMethod.Cash,
            PaymentMethod.Card,
            PaymentMethod.Cheque,
            PaymentMethod.Slip,
            PaymentMethod.Credit,
            PaymentMethod.ewallet,
            PaymentMethod.Staff_Welfare,
            PaymentMethod.PatientDeposit,
            PaymentMethod.MultiplePaymentMethods};

        return p;
    }

    public PaymentMethod[] getPaymentMethodsForChannelAbsentReport() {
        PaymentMethod[] p = {
            PaymentMethod.Cash,
            PaymentMethod.OnCall,
            PaymentMethod.Agent,
            PaymentMethod.Card,
            PaymentMethod.Cheque,
            PaymentMethod.Slip,
            PaymentMethod.Credit,
            PaymentMethod.ewallet,
            PaymentMethod.Staff_Welfare,
            PaymentMethod.PatientDeposit,
            PaymentMethod.MultiplePaymentMethods};

        return p;
    }

    public PaymentMethod[] getPaymentMethodsForIncome() {
        PaymentMethod[] p = {
            PaymentMethod.Cash,
            PaymentMethod.Card,
            PaymentMethod.Cheque,
            PaymentMethod.Slip};

        return p;
    }

    public PaymentMethod[] getPaymentMethodsExceptMultiple() {
        PaymentMethod[] p = {
            PaymentMethod.Cash,
            PaymentMethod.Card,
            PaymentMethod.Cheque,
            PaymentMethod.Slip,
            PaymentMethod.Credit,
            PaymentMethod.ewallet,
            PaymentMethod.PatientDeposit};
        return p;
    }

    public InwardChargeType getInaChargeType(String name) {
        for (InwardChargeType chargeType : InwardChargeType.values()) {
            if (chargeType.getLabel().equalsIgnoreCase(name)) {
                return chargeType;
            }
        }
        return null; // or throw an exception if an unknown name is not acceptable
    }

    public PaymentMethod[] getPaymentMethodsNonCreditExceptMultiple() {
        PaymentMethod[] p = {
            PaymentMethod.Cash,
            PaymentMethod.Card,
            PaymentMethod.Cheque,
            PaymentMethod.Slip,
            PaymentMethod.ewallet,
            PaymentMethod.Staff,
            PaymentMethod.PatientDeposit};
        return p;
    }

    public List<PaymentMethod> getPaymentMethodsNonCreditExceptMultiple(List<PaymentMethod> pm) {
        List<PaymentMethod> paymentMethod = new ArrayList<>();
        if (pm == null) {
            paymentMethod.add(PaymentMethod.Cash);
            paymentMethod.add(PaymentMethod.Card);
            paymentMethod.add(PaymentMethod.Cheque);
            paymentMethod.add(PaymentMethod.Slip);
            paymentMethod.add(PaymentMethod.ewallet);
            paymentMethod.add(PaymentMethod.Staff);
            paymentMethod.add(PaymentMethod.PatientDeposit);
        } else {
            paymentMethod.addAll(pm);
            paymentMethod.remove(PaymentMethod.MultiplePaymentMethods);
        }
        return paymentMethod;
    }

    public PaymentMethod[] getPaymentMethodsforAgencyManagement() {
        PaymentMethod[] pm = {
            PaymentMethod.Card,
            PaymentMethod.Cash,
            PaymentMethod.Cheque,
            PaymentMethod.Slip
        };

        return pm;
    }

    public PaymentMethod[] getCollectingCentrePaymentMethods() {
        PaymentMethod[] p = {
            PaymentMethod.Agent,};
        return p;
    }

    public PaymentMethod[] getPaymentMethodsWithoutCredit() {
        PaymentMethod[] p = {PaymentMethod.Cash,
            PaymentMethod.Card,
            PaymentMethod.Cheque,
            PaymentMethod.Slip,
            PaymentMethod.ewallet};
        return p;
    }

    public PaymentMethod[] getPaymentMethodsForSupplierPayments() {
        PaymentMethod[] p = {PaymentMethod.Cash,
            PaymentMethod.Card,
            PaymentMethod.Cheque,
            PaymentMethod.Slip,
            PaymentMethod.IOU};
        return p;
    }

    public PaymentMethod[] getPaymentMethodsForIwardDeposit() {
        PaymentMethod[] p = {PaymentMethod.Cash,
            PaymentMethod.Card,
            PaymentMethod.Cheque,
            PaymentMethod.Slip,
            PaymentMethod.ewallet,
            PaymentMethod.PatientDeposit,
            PaymentMethod.OnlineSettlement};
        return p;
    }

    /** Payment methods allowed on the inward patient co-payment page.
     *  Excludes PatientDeposit and MultiplePaymentMethods which have no
     *  corresponding input panel on that page. */
    public PaymentMethod[] getPaymentMethodsForCopay() {
        return new PaymentMethod[]{
            PaymentMethod.Cash,
            PaymentMethod.Card,
            PaymentMethod.Cheque,
            PaymentMethod.Slip,
            PaymentMethod.ewallet,
            PaymentMethod.OnlineSettlement};
    }

    public PaymentMethod[] getPaymentMethodsForIou() {
        PaymentMethod[] p = {PaymentMethod.Cash,
            PaymentMethod.Cheque,
            PaymentMethod.Slip};
        return p;
    }

    public PaymentMethod[] getPaymentMethodsForIouSettle() {
        PaymentMethod[] p = {PaymentMethod.Cash};
        return p;
    }

    public PaymentMethod[] getPaymentMethodsForIpReports() {
        PaymentMethod[] p = {
            PaymentMethod.Cash,
            PaymentMethod.Credit};
        return p;
    }

    @Deprecated // Use getPaymentMethodsForPharmacyBilling
    public PaymentMethod[] PaymentMethodsForPharmacyRetailSale() {
        PaymentMethod[] p = {
            PaymentMethod.Cash,
            PaymentMethod.Card,
            PaymentMethod.Credit,
            PaymentMethod.Cheque,
            PaymentMethod.Slip,
            PaymentMethod.MultiplePaymentMethods};
        return p;
    }

    public PaymentMethod[] getPaymentMethodsForPo() {
        PaymentMethod[] p = {PaymentMethod.Cash, PaymentMethod.Credit, PaymentMethod.Cheque, PaymentMethod.Slip};
        return p;
    }

    public List<PaymentMethod> getPaymentMethodsForPurchases() {
        return PaymentMethod.getMethodsByContext(PaymentContext.PURCHASES);
    }

    public CreditDuration[] getCreditDuration() {
        CreditDuration[] c = {CreditDuration.D30, CreditDuration.D60, CreditDuration.D90};

        return c;
    }

    public PaymentMethod[] getPaymentMethodsForChannel() {
        PaymentMethod[] p = {PaymentMethod.OnCall, PaymentMethod.Cash, PaymentMethod.Agent, PaymentMethod.Staff, PaymentMethod.Card, PaymentMethod.Cheque, PaymentMethod.Slip};
        return p;
    }

    /**
     * Methods a cashier can pick when a channelling booking is cancelled or
     * refunded, and for each line of a Multiple Payment Methods cancel or
     * refund. Non-credit methods that the channel cancel and refund code
     * can reverse, switched by the "is available for Channeling" options.
     * Credit methods (Staff Credit, Credit) are never in this list.
     */
    public List<PaymentMethod> getPaymentMethodsForChannelRefundLines() {
        List<PaymentMethod> built = new ArrayList<>();
        PaymentMethod[] candidates = {PaymentMethod.Cash, PaymentMethod.Card, PaymentMethod.Cheque, PaymentMethod.Slip, PaymentMethod.ewallet};
        for (PaymentMethod pm : candidates) {
            if (configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for Channeling", true)) {
                built.add(pm);
            }
        }
        return built;
    }

    public PaymentMethod[] getPaymentMethodsForMakingProfessionalPayments() {
        PaymentMethod[] p = {PaymentMethod.Cash, PaymentMethod.Cheque, PaymentMethod.Slip};
        return p;
    }

    public PaymentMethod[] getPaymentMethodsForChannelSettle() {
        PaymentMethod[] p = {PaymentMethod.Cash, PaymentMethod.Card};
        return p;
    }

    public PaymentMethod[] getPaymentMethodsForChannelAgentSettle() {
        PaymentMethod[] p = {PaymentMethod.Cash, PaymentMethod.Agent};
        return p;
    }

    public List<ItemBarcodeGenerationStrategy> getItemBarcodeGenerationStrategies() {
        return Arrays.asList(ItemBarcodeGenerationStrategy.values());
    }

    public PaymentMethod[] getAllPaymentMethods() {
        return PaymentMethod.values();
    }

    public List<BankAccountType> getBankAccountTypes() {
        return BankAccountType.getAllValues();
    }

    public List<PaymentMethod> getActivePaymentMethods() {
        return PaymentMethod.getActivePaymentMethods();
    }

    public BillType[] getChannelType() {
        BillType[] bt = {BillType.Channel, BillType.XrayScan};
        return bt;
    }

//    public boolean checkPaymentScheme(PaymentScheme scheme, String paymentMathod) {
//        if (scheme != null && scheme.getPaymentMethod() != null) {
//            //System.err.println("Payment Scheme : " + scheme.getPaymentMethod());
//            //System.err.println("Payment Method : " + PaymentMethod.valueOf(paymentMathod));
//            if (scheme.getPaymentMethod().equals(PaymentMethod.valueOf(paymentMathod))) {
//                //System.err.println("Returning True");
//                return true;
//            } else {
//                return false;
//            }
//        }
//
//        return false;
//
//    }
//    public boolean checkPaymentScheme(String paymentMathod) {
//        if (getPaymentScheme() != null && getPaymentScheme().getPaymentMethod() != null) {
//            //System.err.println("Payment Scheme : " +getPaymentScheme().getPaymentMethod());
//            //System.err.println("Payment Method : " + PaymentMethod.valueOf(paymentMathod));
//            if (getPaymentScheme().getPaymentMethod().equals(PaymentMethod.valueOf(paymentMathod))) {
//                //System.err.println("Returning True");
//                return true;
//            } else {
//                return false;
//            }
//        }
//
//        return false;
//
//    }
    public boolean checkPaymentMethod(PaymentMethod paymentMethod, String paymentMethodStr) {
        if (paymentMethod != null && paymentMethodStr != null && !paymentMethodStr.trim().isEmpty()) {
            try {
                PaymentMethod parsedMethod = PaymentMethod.valueOf(paymentMethodStr);
                return paymentMethod.equals(parsedMethod);
            } catch (IllegalArgumentException e) {
                // Log the error and return false for invalid enum values
                java.util.logging.Logger.getLogger(getClass().getName()).log(
                        java.util.logging.Level.WARNING,
                        "Invalid PaymentMethod string: " + paymentMethodStr, e);
                return false;
            }
        }
        return false;
    }

    public AdmissionTypeEnum[] getAdmissionTypeEnum() {
        return AdmissionTypeEnum.values();
    }

    public MessageType[] getSmsType() {
        return MessageType.values();
    }

    /**
     * Creates a new instance of EnumController
     */
    public EnumController() {
    }

    // PaymentScheme getters/setters removed - use local variables or session-scoped beans for user-specific state
    public List<PaymentMethod> getPaymentMethodsForPatientDeposit() {
        // Build into a local list: loading config options can reset the shared field mid-loop (#26262).
        List<PaymentMethod> built = new ArrayList<>();
        for (PaymentMethod pm : PaymentMethod.values()) {
            boolean include = configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for Patient Deposit", true);
            if (include) {
                built.add(pm);
            }
        }
        paymentMethodsForPatientDeposit = built;
        return paymentMethodsForPatientDeposit;
    }

    public void setPaymentMethodsForPatientDeposit(List<PaymentMethod> paymentMethodsForPatientDeposit) {
        this.paymentMethodsForPatientDeposit = paymentMethodsForPatientDeposit;
    }

    public List<PaymentMethod> getPaymentMethodsForStaffCreditSettle() {
        // Build into a local list: loading config options can reset the shared field mid-loop (#26262).
        List<PaymentMethod> built = new ArrayList<>();
        for (PaymentMethod pm : PaymentMethod.values()) {
            boolean include = configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for Staff Credit Settle", true);
            if (include) {
                built.add(pm);
            }
        }
        paymentMethodsForStaffCreditSettle = built;
        return paymentMethodsForStaffCreditSettle;
    }

    public void setPaymentMethodsForStaffCreditSettle(List<PaymentMethod> paymentMethodsForStaffCreditSettle) {
        this.paymentMethodsForStaffCreditSettle = paymentMethodsForStaffCreditSettle;
    }

    public List<PaymentMethod> getPaymentMethodsForPatientDepositRefund() {
        // Build into a local list: loading config options can reset the shared field mid-loop (#26262).
        List<PaymentMethod> built = new ArrayList<>();
        for (PaymentMethod pm : PaymentMethod.values()) {
            boolean include = configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for Patient Deposit Return", true);
            if (include) {
                built.add(pm);
            }
        }
        paymentMethodsForPatientDepositRefund = built;
        return paymentMethodsForPatientDepositRefund;
    }

    public void setPaymentMethodsForPatientDepositRefund(List<PaymentMethod> paymentMethodsForPatientDepositRefund) {
        this.paymentMethodsForPatientDepositRefund = paymentMethodsForPatientDepositRefund;
    }

    public List<PaymentMethod> getPaymentMethodsForOpdBillCanceling() {
        // Build into a local list: loading config options can reset the shared field mid-loop (#26262).
        List<PaymentMethod> built = new ArrayList<>();
        for (PaymentMethod pm : PaymentMethod.values()) {
            boolean include = configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for OPD Bill Cancel", true);
            if (include) {
                if (pm != PaymentMethod.MultiplePaymentMethods) {
                    built.add(pm);
                }
            }
        }
        paymentMethodsForOpdBillCanceling = built;
        return paymentMethodsForOpdBillCanceling;
    }

    /**
     * Cancellation methods of the OPD single bill cancel page. Same as
     * getPaymentMethodsForOpdBillCanceling plus Multiple Payment Methods, so a
     * bill paid by Multiple Payment Methods shows it selected and the cashier
     * can return to it. Credit methods are inside Multiple Payment Methods
     * never; the lines list for it is built elsewhere.
     */
    public List<PaymentMethod> getPaymentMethodsForOpdBillCancelingWithMultiple() {
        List<PaymentMethod> built = new ArrayList<>(getPaymentMethodsForOpdBillCanceling());
        if (!built.contains(PaymentMethod.MultiplePaymentMethods)) {
            built.add(PaymentMethod.MultiplePaymentMethods);
        }
        return built;
    }

    public void setPaymentMethodsForOpdBillCanceling(List<PaymentMethod> paymentMethodsForOpdBillCanceling) {
        this.paymentMethodsForOpdBillCanceling = paymentMethodsForOpdBillCanceling;
    }

    public List<PaymentMethod> getPaymentMethodsForPatientDepositCancel() {
        // Build into a local list: loading config options can reset the shared field mid-loop (#26262).
        List<PaymentMethod> built = new ArrayList<>();
        for (PaymentMethod pm : PaymentMethod.values()) {
            boolean include = configOptionApplicationController.getBooleanValueByKey(pm.getLabel() + " is available for Patient Deposit Cancel", true);
            if (include) {
                built.add(pm);
            }
        }
        paymentMethodsForPatientDepositCancel = built;
        return paymentMethodsForPatientDepositCancel;
    }

    public void setPaymentMethodsForPatientDepositCancel(List<PaymentMethod> paymentMethodsForPatientDepositCancel) {
        this.paymentMethodsForPatientDepositCancel = paymentMethodsForPatientDepositCancel;
    }

    public List<PaymentMethod> getPaymentMethodsForMultiplePaymentMethod() {
        List<PaymentMethod> p = new ArrayList<>();
        p.add(PaymentMethod.Cash);
        p.add(PaymentMethod.Card);
        p.add(PaymentMethod.Cheque);
        p.add(PaymentMethod.Slip);
        p.add(PaymentMethod.OnlineSettlement);
        p.add(PaymentMethod.Staff_Welfare);
        p.add(PaymentMethod.ewallet);
        p.add(PaymentMethod.PatientDeposit);
        paymentMethodsForMultiplePaymentMethod = p;
        return paymentMethodsForMultiplePaymentMethod;
    }

    public void setPaymentMethodsForMultiplePaymentMethod(List<PaymentMethod> paymentMethodsForMultiplePaymentMethod) {
        this.paymentMethodsForMultiplePaymentMethod = paymentMethodsForMultiplePaymentMethod;
    }

    public List<PatientInvestigationStatus> getAvailableStatusforCancel() {
        availableStatusforCancel = new ArrayList<>();
        availableStatusforCancel.add(PatientInvestigationStatus.ORDERED);
        availableStatusforCancel.add(PatientInvestigationStatus.SAMPLE_GENERATED);
        availableStatusforCancel.add(PatientInvestigationStatus.SAMPLE_COLLECTED);
        availableStatusforCancel.add(PatientInvestigationStatus.SAMPLE_REJECTED);
        return availableStatusforCancel;
    }

    public void setAvailableStatusforCancel(List<PatientInvestigationStatus> availableStatusforCancel) {
        this.availableStatusforCancel = availableStatusforCancel;
    }

    public List<PaymentMethod> getPaymentMethodsForGrn() {
        if (paymentMethodsForGrn == null) {
            fillPaymentMethodsForGrn();
        }
        return paymentMethodsForGrn;
    }

    public InvestigationItemType getInvestigationItemType(String name) {
        for (InvestigationItemType type : InvestigationItemType.values()) {
            if (type.toString().equalsIgnoreCase(name.trim())) {
                return type;
            }
        }
        return null;
    }

    public InvestigationItemValueType getInvestigationItemValueType(String name) {
        for (InvestigationItemValueType type : InvestigationItemValueType.values()) {
            if (type.toString().equalsIgnoreCase(name)) {
                return type;
            }
        }
        return null;
    }

    public CssVerticalAlign getCssVerticalAlign(String name) {
        for (CssVerticalAlign verAlign : CssVerticalAlign.values()) {
            if (verAlign.toString().equalsIgnoreCase(name)) {
                return verAlign;
            }
        }
        return null;
    }

    public CssTextDecoration getCssTextDecoration(String name) {
        for (CssTextDecoration txDeco : CssTextDecoration.values()) {
            if (txDeco.toString().equalsIgnoreCase(name)) {
                return txDeco;
            }
        }
        return null;
    }

    public CssFontStyle getCssFontStyle(String name) {
        for (CssFontStyle fontstyle : CssFontStyle.values()) {
            if (fontstyle.toString().equalsIgnoreCase(name)) {
                return fontstyle;
            }
        }
        return null;
    }

    public CssTextAlign getCssTextAlign(String name) {
        for (CssTextAlign txetAlign : CssTextAlign.values()) {
            if (txetAlign.toString().equalsIgnoreCase(name)) {
                return txetAlign;
            }
        }
        return null;
    }

    public synchronized List<BillTypeAtomic> getAllUtilizedBillTypeAtomics() {
        if (allUtilizedBillTypeAtomics == null) {
            try {
                allUtilizedBillTypeAtomics = billService.fetchAllUtilizedBillTypeAtomics();
            } catch (Exception e) {
                java.util.logging.Logger.getLogger(getClass().getName()).log(java.util.logging.Level.SEVERE, "Error fetching BillTypeAtomics", e);
                allUtilizedBillTypeAtomics = new ArrayList<>();
            }
        }
        return allUtilizedBillTypeAtomics;
    }

    public void setAllUtilizedBillTypeAtomics(List<BillTypeAtomic> allUtilizedBillTypeAtomics) {
        this.allUtilizedBillTypeAtomics = allUtilizedBillTypeAtomics;
        this.billTypeAtomicsForPharmacyBillSearch = null;
    }

    public synchronized List<BillTypeAtomic> getAllUtilizedBillTypeAtomicsForPharmacy() {
        if (allUtilizedBillTypeAtomicsForPharmacy == null) {
            allUtilizedBillTypeAtomicsForPharmacy = filterBillTypeAtomics(getAllUtilizedBillTypeAtomics(), ServiceType.PHARMACY);
        }
        return allUtilizedBillTypeAtomicsForPharmacy;
    }

    /**
     * Every pharmacy bill type, for the Pharmacy Bill Search by Bill Type page
     * (issue #24250). Bills saved without a bill type atomic can only be found
     * there, so this list must stay complete. {@link #getPharmacyBillTypes()}
     * is a separate, shorter list used by the ordering pages.
     */
    public BillType[] getPharmacyBillTypesForBillSearch() {
        return new BillType[]{
            BillType.PharmacyPre,
            BillType.PharmacySale,
            BillType.PharmacySaleWithoutStock,
            BillType.PharmacyWholesalePre,
            BillType.PharmacyWholeSale,
            BillType.PharmacyAddtoStock,
            BillType.PharmacyBill,
            BillType.PharmacyOrder,
            BillType.PharmacyOrderApprove,
            BillType.PharmacyGrnBill,
            BillType.PharmacyGrnBillImport,
            BillType.PharmacyPurchaseBill,
            BillType.PharmacyDonationBill,
            BillType.PharmacyGrnReturn,
            BillType.PurchaseReturn,
            BillType.PharmacyReturnWithoutTraising,
            BillType.GrnPaymentPre,
            BillType.GrnPayment,
            BillType.PharmacyTransferRequest,
            BillType.PharmacyTransferIssue,
            BillType.PharmacyDirectIssue,
            BillType.PharmacyTransferReceive,
            BillType.PharmacyDirectReceive,
            BillType.PharmacyIssue,
            BillType.PharmacyDisposalIssue,
            BillType.PharmacyBhtIssue,
            BillType.PharmacyBhtPre,
            BillType.PharmacyAdjustment,
            BillType.PharmacyAdjustmentDepartmentStock,
            BillType.PharmacyAdjustmentDepartmentSingleStock,
            BillType.PharmacyAdjustmentBatchChange,
            BillType.PharmacyAdjustmentStaffStock,
            BillType.PharmacyAdjustmentSaleRate,
            BillType.PharmacyAdjustmentWholeSaleRate,
            BillType.PharmacyAdjustmentPurchaseRate,
            BillType.PharmacyAdjustmentCostRate,
            BillType.PharmacyAdjustmentExpiryDate,
            BillType.PharmacyMajorAdjustment,
            BillType.PharmacyAdjustmentApprovalRequest,
            BillType.PharmacyStockAdjustmentBill,
            BillType.PharmacyPhysicalCountBill,
            BillType.PharmacySnapshotBill};
    }

    /**
     * Bill type atomics offered on the Pharmacy Bill Search by Bill Type Atomic
     * and by Item pages (issue #24250): the atomics in use in this database
     * that are pharmacy atomics, or that belong to a pharmacy bill type (e.g.
     * inpatient medicine issues and supplier payments, whose service type is
     * not PHARMACY).
     */
    public synchronized List<BillTypeAtomic> getBillTypeAtomicsForPharmacyBillSearch() {
        if (billTypeAtomicsForPharmacyBillSearch == null) {
            List<BillType> pharmacyBillTypes = Arrays.asList(getPharmacyBillTypesForBillSearch());
            List<BillTypeAtomic> list = new ArrayList<>();
            for (BillTypeAtomic bta : getAllUtilizedBillTypeAtomics()) {
                if (bta == null) {
                    continue;
                }
                if (ServiceType.PHARMACY.equals(bta.getServiceType())
                        || pharmacyBillTypes.contains(bta.getBillType())) {
                    list.add(bta);
                }
            }
            list.sort(Comparator.comparing(BillTypeAtomic::getLabel));
            // Don't cache an empty list (e.g. the base query failed) so a later call retries.
            if (list.isEmpty()) {
                return list;
            }
            billTypeAtomicsForPharmacyBillSearch = list;
        }
        return billTypeAtomicsForPharmacyBillSearch;
    }

    public List<BillTypeAtomic> filterBillTypeAtomics(List<BillTypeAtomic> btas, ServiceType serviceType) {
        List<BillTypeAtomic> filteredList = new ArrayList<>();

        if (btas == null || serviceType == null) {
            return filteredList;
        }

        for (BillTypeAtomic bta : btas) {
            if (bta != null && serviceType.equals(bta.getServiceType())) {
                filteredList.add(bta);
            }
        }

        return filteredList;
    }

    public void setAllUtilizedBillTypeAtomicsForPharmacy(List<BillTypeAtomic> allUtilizedBillTypeAtomicsForPharmacy) {
        this.allUtilizedBillTypeAtomicsForPharmacy = allUtilizedBillTypeAtomicsForPharmacy;
    }

    public TestHistoryType[] getLabTestHistoryList() {
        return TestHistoryType.values();
    }

    public TestHistoryType getLabTestHistory(String name) {
        for (TestHistoryType type : TestHistoryType.values()) {
            if (type.toString().equalsIgnoreCase(name)) {
                return type;
            }
        }
        return null;
    }

    public List<PaymentMethod> getPaymentMethodsForDirectPurchase() {
        if (paymentMethodsForDirectPurchase == null) {
            fillPaymentMethodsForDirectPurchase();
        }
        return paymentMethodsForDirectPurchase;
    }

    public List<PaymentMethod> getPaymentMethodsUnderMultipleForPharmacyBilling() {
        if (paymentMethodsUnderMultipleForPharmacyBilling == null) {
            fillPaymentMethodsUnderMultipleForPharmacyBilling();
        }
        return paymentMethodsUnderMultipleForPharmacyBilling;
    }

    public void setPaymentMethodsUnderMultipleForPharmacyBilling(List<PaymentMethod> paymentMethodsUnderMultipleForPharmacyBilling) {
        this.paymentMethodsUnderMultipleForPharmacyBilling = paymentMethodsUnderMultipleForPharmacyBilling;
    }

}
