package com.divudi.bean.common;

import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.OptionScope;
import com.divudi.core.data.OptionValueType;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.ConfigOption;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.ConfigOptionFacade;
import javax.inject.Named;
import java.io.Serializable;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.enterprise.context.ApplicationScoped;
import javax.inject.Inject;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

/**
 *
 * @author Dr M H B Ariyaratne <buddhika.ari at gmail.com>
 */
@Named
@ApplicationScoped
public class ConfigOptionApplicationController implements Serializable {

    @EJB
    private ConfigOptionFacade optionFacade;

    @Inject
    private EnumController enumController;

    private List<ConfigOption> options;
//    private List<Denomination> denominations;

    /**
     * Creates a new instance of OptionController
     */
    public ConfigOptionApplicationController() {
    }

    private Map<String, ConfigOption> applicationOptions;
    private boolean isLoadingApplicationOptions = false;

    private ConfigOption findActiveOptionWithLock(String key, OptionScope scope, Institution institution, Department department, WebUser webUser) {
        StringBuilder jpql = new StringBuilder("SELECT o FROM ConfigOption o WHERE o.retired=false AND o.optionKey=:key AND o.scope=:scope");
        Map<String, Object> params = new HashMap<>();
        params.put("key", key);
        params.put("scope", scope);
        if (institution != null) {
            jpql.append(" AND o.institution = :institution");
            params.put("institution", institution);
        } else {
            jpql.append(" AND o.institution IS NULL");
        }
        if (department != null) {
            jpql.append(" AND o.department = :department");
            params.put("department", department);
        } else {
            jpql.append(" AND o.department IS NULL");
        }
        if (webUser != null) {
            jpql.append(" AND o.webUser = :webUser");
            params.put("webUser", webUser);
        } else {
            jpql.append(" AND o.webUser IS NULL");
        }
        return optionFacade.findFirstByJpqlWithLock(jpql.toString(), params);
    }

    private ConfigOption findActiveOption(String key, OptionScope scope, Institution institution, Department department, WebUser webUser) {
        StringBuilder jpql = new StringBuilder("SELECT o FROM ConfigOption o WHERE o.retired=false AND o.optionKey=:key AND o.scope=:scope");
        Map<String, Object> params = new HashMap<>();
        params.put("key", key);
        params.put("scope", scope);
        if (institution != null) {
            jpql.append(" AND o.institution = :institution");
            params.put("institution", institution);
        } else {
            jpql.append(" AND o.institution IS NULL");
        }
        if (department != null) {
            jpql.append(" AND o.department = :department");
            params.put("department", department);
        } else {
            jpql.append(" AND o.department IS NULL");
        }
        if (webUser != null) {
            jpql.append(" AND o.webUser = :webUser");
            params.put("webUser", webUser);
        } else {
            jpql.append(" AND o.webUser IS NULL");
        }
        return optionFacade.findFirstByJpql(jpql.toString(), params);
    }

    public ConfigOption createApplicationOptionIfAbsent(String key, OptionValueType type, String value) {
        ConfigOption option = optionFacade.createOptionIfNotExists(key, OptionScope.APPLICATION, null, null, null, type, value);
        if (!isLoadingApplicationOptions) {
            loadApplicationOptions();
        }
        return option;
    }

    /**
     * Runs {@code seeding} with the same reentrancy guard {@link #loadApplicationOptions()}
     * uses internally, so any {@code getXxxValueByKey}/{@code createApplicationOptionIfAbsent}
     * calls inside it that lazily create a missing row do NOT each trigger their own
     * synchronized full cache reload — at most one reload happens, after {@code seeding}
     * finishes. Use this around any loop that may touch many keys that could all be
     * missing at once (e.g. seeding every {@code InwardChargeType}'s rows on a hospital's
     * first visit to an admin/discovery page) — without it, such a loop could trigger one
     * full, synchronized, application-wide cache reload per missing key (found in review
     * of issue #23340's charge-type ordering/grouping follow-up).
     */
    public void seedInBatch(Runnable seeding) {
        boolean alreadyBatching = isLoadingApplicationOptions;
        if (!alreadyBatching) {
            isLoadingApplicationOptions = true;
        }
        try {
            seeding.run();
        } finally {
            if (!alreadyBatching) {
                isLoadingApplicationOptions = false;
                loadApplicationOptions();
            }
        }
    }

    @PostConstruct
    public void init() {
        loadApplicationOptions();
    }

    public synchronized void loadApplicationOptions() {
        isLoadingApplicationOptions = true;
        try {
            applicationOptions = new HashMap<>();
            List<ConfigOption> options = getApplicationOptions();
            for (ConfigOption option : options) {
                applicationOptions.put(option.getOptionKey(), option);
            }
            loadEmailGatewayConfigurationDefaults();
            loadPharmacyConfigurationDefaults();
            loadPharmacyIssueReceiptConfigurationDefaults();
            loadPharmacyTransferIssueReceiptConfigurationDefaults();
            loadPharmacyTransferReceiveReceiptConfigurationDefaults();
            loadPharmacyTransferRequestReceiptConfigurationDefaults();
            loadPharmacyDirectPurchaseWithoutCostingConfigurationDefaults();
            loadPharmacyCommonBillConfigurationDefaults();
            loadPharmacyAdjustmentReceiptConfigurationDefaults();
            loadPatientNameConfigurationDefaults();
            loadPhnConfigurationDefaults();
            loadSecurityConfigurationDefaults();
            loadPharmacyAnalyticsConfigurationDefaults();
            loadReportMethodConfigurationDefaults();
            loadAllCashierSummaryConfigurationDefaults();
            loadOpdBillingConfigurationDefaults();
            loadChannelConfigurationDefaults();
            loadPettyCashBillingConfigurationDefaults();
            loadDatabaseVersionConfigurationDefaults();
            loadAiChatConfigurationDefaults();
            loadStockHistoryArchiveConfigurationDefaults();
            loadSapIntegrationConfigurationDefaults();
            loadInwardConfigurationDefaults();
            loadSaleForCashierTokenDisplayConfigurationDefaults();
            loadChannelFiveFiveCustom5BillConfigurationDefaults();
            enumController.resetPaymentMethods();
        } finally {
            isLoadingApplicationOptions = false;
        }
    }

    private void loadOpdBillingConfigurationDefaults() {
        // Feature toggle: whether all departments share the same OPD payment methods
        getBooleanValueByKey("All Departments Use Same Payment Methods for OPD Billing", true);
        // Seeded so an admin can find it; the OPD billing page reads it with the read-only getter (#25731).
        getBooleanValueByKey(OPD_BILLING_ALLOW_FEE_COLLECTED_BY_DOCTOR, false);
    }

    private void loadChannelConfigurationDefaults() {
        // Seeded so an admin can find it before the first channel cancel or refund (#26833).
        getBooleanValueByKey(com.divudi.bean.channel.BookingControllerViewScope.CONFIG_DEFAULT_CASH_FOR_CANCEL_AND_REFUND, false);
        // Seeded so an admin can find it before the first session payment (#27075).
        getBooleanValueByKey(com.divudi.bean.channel.ChannelStaffPaymentBillController.CONFIG_ALLOW_ABSENT_PATIENTS_IN_PAY_SESSION, false);
    }

    private void loadInwardConfigurationDefaults() {
        // Reservation admission window: admission is allowed from this many hours before
        // reservedFrom until this many hours after the reservation end (reservedTo, or
        // reservedFrom when reservedTo is null). Consumed by AppointmentController.navigatePatientAdmit().
        getLongValueByKey("Inward - Reservation Admission Early Window (Hours)", 24L);
        getLongValueByKey("Inward - Reservation Admission Grace Period (Hours)", 24L);
        // Settlement gate: unchecked inward service / professional / pharmacy /
        // store / payment bills block the final bill. Seeded here so an admin
        // can find and toggle it without first having to settle a bill.
        // Replaces "Need to check inward bills before discharge", which was read
        // inverted - see BhtSummeryController.INWARD_BILL_CHECKING_REQUIRED.
        getBooleanValueByKey("Inward bills must be checked before the final bill is settled", true);
        // Seeded so an admin can find it; the fee page reads it with the read-only getter (#17490).
        getBooleanValueByKey(INWARD_PROFESSIONAL_FEE_ALLOW_FEE_COLLECTED_BY_DOCTOR, false);
        // Theatre surgery service bill item list. Four booleans selecting one
        // mode, read in a fixed precedence by ItemController.completeTheatreItems
        // (mapped, then all services and investigations, then all services,
        // then the default of theatre services only).
        // Seeded here so an admin can find and toggle them without first having
        // to open a surgery bill. Overridable per department with the
        // "<Department Name> - <key>" form.
        getBooleanValueByKey(ItemController.THEATRE_LIST_MAPPED_SERVICES, false);
        getBooleanValueByKey(ItemController.THEATRE_LIST_ALL_SERVICES_AND_INVESTIGATIONS, false);
        getBooleanValueByKey(ItemController.THEATRE_LIST_ALL_SERVICES, false);
        getBooleanValueByKey(ItemController.THEATRE_LIST_THEATRE_SERVICES_ONLY, true);
        // Controls whether the printed pharmacy bill handed to the ward on BHT
        // issue shows any monetary field: item rate/value columns and totals
        // (still requires NursingIPBillingViewRates, same as the on-screen
        // 'Nursing IP Billing - Show Rate and Value' table) and the discount
        // line (still requires IPBillingViewDiscount). A user without the
        // relevant privilege never sees that field, on screen or on the
        // printout - this key only controls the separate institution-level
        // choice of whether a *privileged* user's printout includes it.
        // Default true = print (issue #23834; Coop wants these details,
        // Ruhunu does not - toggle off per-hospital as needed).
        getBooleanValueByKey("Pharmacy Bill Sent to Ward - Show Rate and Value", true);
    }

    /**
     * Keys that select the channel 5x5 Custom 5 bill, one for each place that
     * has a matching Custom 3 key. All are off by default. They are created at
     * start so that they show in Application Options before a page uses them.
     */
    private void loadChannelFiveFiveCustom5BillConfigurationDefaults() {
        String[] keys = {
            "Channel Booking By Dates Bill is FiveFiveCustom5",
            "Channel Booking By Dates Settling Bill is FiveFiveCustom5",
            "Channel Booking By Dates Duplicate Bill is FiveFiveCustom5",
            "Channel Booking By Dates Reprint Original Bill is FiveFiveCustom5",
            "Channel Booking By Dates Cancel Bill is FiveFiveCustom5",
            "Channel Booking By Dates Refund Bill is FiveFiveCustom5",
            "Channel Booking Bill is FiveFiveCustom5",
            "Channel Booking Settling Bill is FiveFiveCustom5",
            "Channel Booking Duplicate Bill is FiveFiveCustom5",
            "Channel Booking Reprint Original Bill is FiveFiveCustom5",
            "Channel Booking Cancel Bill is FiveFiveCustom5",
            "Channel Booking Refund Bill is FiveFiveCustom5",
            "Channel Booking By Month Bill is FiveFiveCustom5",
            "Channel Booking By Month Settling Bill is FiveFiveCustom5",
            "Channel Booking By Month Duplicate Bill is FiveFiveCustom5",
            "Channel Booking By Month Reprint Original Bill is FiveFiveCustom5",
            "Channel Booking By Month Cancel Bill is FiveFiveCustom5",
            "Channel Booking By Month Refund Bill is FiveFiveCustom5"
        };
        for (String key : keys) {
            getBooleanValueByKey(key, false);
        }
    }

    private void loadPettyCashBillingConfigurationDefaults() {
        // Cash enabled by default, all others disabled
        for (PaymentMethod pm : PaymentMethod.values()) {
            String key = pm.getLabel() + " is available for Petty Cash Billing";
            boolean defaultValue = (pm == PaymentMethod.Cash); // Only Cash = true
            getBooleanValueByKey(key, defaultValue);
        }
    }

    private void loadDatabaseVersionConfigurationDefaults() {
        // Database migration system configuration
        getLongTextValueByKey("Database Schema Version", "1.0.0");
        getLongTextValueByKey("Application Version", "2.1.0");
        getBooleanValueByKey("Auto Execute Database Migrations", false);
        getBooleanValueByKey("Show Migration Management to Admins", true);
        getBooleanValueByKey("Require Migration Confirmation", true);
        getBooleanValueByKey("Enable Migration Progress Tracking", true);
        getBooleanValueByKey("Log Migration Execution Details", true);
        // Wiki DDL version tracking — UNCHECKED means not yet verified against wiki
        getShortTextValueByKey("DATABASE_DDL_VERSION", "UNCHECKED");
    }

    private void loadEmailGatewayConfigurationDefaults() {
        getIntegerValueByKey("Email Gateway - SMTP Port", 587);
        getBooleanValueByKey("Email Gateway - SMTP Auth Enabled", true);
        getBooleanValueByKey("Email Gateway - StartTLS Enabled", true);
        getBooleanValueByKey("Email Gateway - SSL Enabled", false);
        // DO NOT set defaults for these, just trigger their presence in DB:
        getShortTextValueByKey("Email Gateway - Username", "");
        getShortTextValueByKey("Email Gateway - Password", "");
        getShortTextValueByKey("Email Gateway - SMTP Host", "");
        getShortTextValueByKey("Email Gateway - URL", "");
        //
        getBooleanValueByKey("Sending Email After Lab Report Approval Strategy - Send after one minute", false);
        getBooleanValueByKey("Sending Email After Lab Report Approval Strategy - Send after two minutes", false);
        getBooleanValueByKey("Sending Email After Lab Report Approval Strategy - Send after 5 minutes", false);
        getBooleanValueByKey("Sending Email After Lab Report Approval Strategy - Send after 10 minutes", true);
        getBooleanValueByKey("Sending Email After Lab Report Approval Strategy - Send after 15 minutes", false);
        getBooleanValueByKey("Sending Email After Lab Report Approval Strategy - Send after 20 minutes", false);
        getBooleanValueByKey("Sending Email After Lab Report Approval Strategy - Send after half an hour", false);
        getBooleanValueByKey("Sending Email After Lab Report Approval Strategy - Send after one hour", false);
        getBooleanValueByKey("Sending Email After Lab Report Approval Strategy - Send after two hours", false);
    }

    private void loadPharmacyConfigurationDefaults() {
        getDoubleValueByKey("Wholesale Rate Factor", 1.08);
        getDoubleValueByKey("Retail to Purchase Factor", 1.15);
        getDoubleValueByKey("Maximum Retail Price Change Percentage", 15.0);
        getBooleanValueByKey("Direct Issue Based On Retail Rate", true);
        getBooleanValueByKey("Direct Issue Based On Purchase Rate", false);
        getBooleanValueByKey("Direct Issue Based On Cost Rate", false);
        getBooleanValueByKey("Pharmacy Issue is by Purchase Rate", true);
        getBooleanValueByKey("Pharmacy Issue is by Cost Rate", false);
        getBooleanValueByKey("Pharmacy Issue is by Retail Rate", false);
        getBooleanValueByKey("Purchase Return Based On Purchase Rate", true);
        getBooleanValueByKey("Purchase Return Based On Line Cost Rate", false);
        getBooleanValueByKey("Purchase Return Based On Total Cost Rate", false);
        getBooleanValueByKey("Purchase Return by Quantity and Free Quantity", true);
        getBooleanValueByKey("Purchase Return by Total Quantity", false);
        getBooleanValueByKey("Show Profit Percentage in GRN", true);
        getBooleanValueByKey("Print Profit % in GRN Bill", true);
        getBooleanValueByKey("Display Colours for Stock Autocomplete Items", true);
        getBooleanValueByKey("Enable Consignment in Pharmacy Purchasing", true);
        getBooleanValueByKey("Consignment Option is checked in new Pharmacy Purchasing Bills", false);
        getBooleanValueByKey("GRN Returns is only after Approval", true);
        getBooleanValueByKey("GRN Return can be done without Approval", true);
        getBooleanValueByKey("Pharmacy - Allow Cross-Department PO Receiving", false);
        getBooleanValueByKey("Pharmacy - PO Item Search for GRN Shows Only POs with the Item Not Fully Received", false);

        // Stock Upload Configuration
        getBooleanValueByKey("Allow Expired Items in Direct Purchase Stock Upload", false);

        // Payment Generation Configuration
        getBooleanValueByKey("Generate Payments for GRN, GRN Returns, Direct Purchase, and Direct Purchase Returns", false);

        // Quantity Validation Configuration
        getBooleanValueByKey("Pharmacy Direct Issue to BHT - Allow Decimals Universally", false);
        getBooleanValueByKey("Pharmacy Direct Issue to BHT - Quantity Must Be Integer", true);

        // Consumption Restriction Configuration
        getBooleanValueByKey("Restrict Consumption to Items with Consumption Allowed Flag", true);

        // Performance Configuration Options
        getBooleanValueByKey("Load Item Instructions in Pharmacy Retail Sale", false);

        // Bill Numbering Configuration Options - Added for improved bill numbering functionality
        // These options enable configurable bill numbering strategies across different bill types
        // Future development: Apply these patterns to additional bill types as needed

        getShortTextValueByKey("Bill Number Delimiter", "/");
        getIntegerValueByKey("Bill Number Serial Digit Count", 6);

        // Generic bill numbering strategies (for backward compatibility)
        getBooleanValueByKey("Bill Number Generation Strategy for Department ID is Prefix Dept Ins Year Count", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Department ID is Prefix Ins Year Count", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Institution ID is Prefix Ins Year Count", false);
        getBooleanValueByKey("Bill Number Generation Strategy - Unique Serial Per Admission Type for Inward Payments", false);
        getBooleanValueByKey("Inward Payment Bill Numbers - Omit Year", false);
        getBooleanValueByKey("Inward Payment Bill Numbers - Omit Admission Type Code", false);
        getBooleanValueByKey("Inward Payment Bill Numbers - Use Yearly Generator for Post Final Payments", false);

        // Bill-type-specific numbering strategies for Purchase Order Requests (POR)
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Purchase Order Request - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Purchase Order Request - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Purchase Order Request - Prefix + Institution Code + Year + Yearly Number", false);

        // Bill-type-specific numbering strategies for Purchase Order Approvals (POA)
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Purchase Order Approval - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Purchase Order Approval - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Purchase Order Approval - Prefix + Institution Code + Year + Yearly Number", false);

        // Bill-type-specific numbering strategies for GRN
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy GRN - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy GRN - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy GRN - Prefix + Institution Code + Year + Yearly Number", false);

        // Bill-type-specific numbering strategies for Cancelled Purchase Order Requests (C-POR)
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Cancelled Purchase Order Request - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Cancelled Purchase Order Request - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Cancelled Purchase Order Request - Prefix + Institution Code + Year + Yearly Number", false);

        // Bill-type-specific numbering strategies for Cancelled GRN (C-GRN)
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Cancelled GRN - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Cancelled GRN - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Cancelled GRN - Prefix + Institution Code + Year + Yearly Number", false);

        // Bill-type-specific numbering strategies for GRN Return (GRNR)
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy GRN Return - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy GRN Return - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy GRN Return - Prefix + Institution Code + Year + Yearly Number", false);


        // Bill-type-specific numbering strategies for Transfer Issue (TI)
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Issue - Prefix + Institution Code + Year + Yearly Number", false);

        // Bill-type-specific numbering strategies for Sale Pre Bill (SPB)
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Pre Bill - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Pre Bill - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Pre Bill - Prefix + Institution Code + Year + Yearly Number", false);

        // Bill-type-specific numbering strategies for Sale Cashier Pre Bill (SCPB)
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Cashier Pre Bill - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Cashier Pre Bill - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Cashier Pre Bill - Prefix + Institution Code + Year + Yearly Number", false);

        // Configuration for Cashier Settlement Bill Number Generation
        // Primary control configuration - enables separate bill number generation for cashier settlement
        getBooleanValueByKey("Generate Separate Bill Numbers for Cashier Settlement - Pharmacy", false);

        // Bill-type-specific numbering strategies for Cashier Settlement Bills (CSB)
        getBooleanValueByKey("Cashier Settlement Bill Number Strategy - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Cashier Settlement Bill Number Strategy - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Cashier Settlement Bill Number Strategy - Prefix + Institution Code + Year + Yearly Number", false);

        // Custom prefix configuration for cashier settlement bills
        getShortTextValueByKey("Cashier Settlement Bill Number Custom Prefix", "CS");

        // Bill-type-specific numbering strategies for Sale Refund (SR)
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Refund - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Refund - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Refund - Prefix + Institution Code + Year + Yearly Number", false);

        // Bill-type-specific numbering strategies for Sale Refund Pre Bill (SRP)
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Refund Pre Bill - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Refund Pre Bill - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Refund Pre Bill - Prefix + Institution Code + Year + Yearly Number", false);

        // Bill-type-specific numbering strategies for Retail Sale Return Item Payments
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Retail Sale Return Item Payments - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Retail Sale Return Item Payments - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Retail Sale Return Item Payments - Prefix + Institution Code + Year + Yearly Number", false);

        // Bill-type-specific numbering strategies for Disposal Issue (DI)
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Disposal Issue - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Disposal Issue - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Disposal Issue - Prefix + Institution Code + Year + Yearly Number", false);


        // Bill-type-specific numbering strategies for Transfer Receive (TR)
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Receive - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Receive - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Receive - Prefix + Institution Code + Year + Yearly Number", false);

        // Bill-type-specific numbering strategies for Sale Cancel (SC)
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Cancel - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Cancel - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Sale Cancel - Prefix + Institution Code + Year + Yearly Number", false);

        // Bill-type-specific numbering strategies for Direct Purchase Refund (DPR)
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Direct Purchase Refund - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Direct Purchase Refund - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Direct Purchase Refund - Prefix + Institution Code + Year + Yearly Number", false);

        // Bill-type-specific numbering strategies for Issue Return (IR)
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Issue Return - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Issue Return - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Issue Return - Prefix + Institution Code + Year + Yearly Number", false);


        // Bill-type-specific numbering strategies for Issue Cancelled (IC)
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Issue Cancelled - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Issue Cancelled - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Issue Cancelled - Prefix + Institution Code + Year + Yearly Number", false);

        // Bill-type-specific numbering strategies for Transfer Request (TRQ)
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Request - Prefix + Department Code + Institution Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Request - Prefix + Institution Code + Department Code + Year + Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Pharmacy Transfer Request - Prefix + Institution Code + Year + Yearly Number", false);

        // Bill-type-specific numbering strategies for Stock Adjustments (SA)
        getBooleanValueByKey("Bill Number Generation Strategy for Stock Adjustments - Prefix + Department Code + Institution Code + Year + Yearly Number and Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Stock Adjustments - Prefix + Institution Code + Department Code + Year + Yearly Number and Yearly Number", false);
        getBooleanValueByKey("Bill Number Generation Strategy for Stock Adjustments - Prefix + Institution Code + Year + Yearly Number and Yearly Number", false);
        getBooleanValueByKey("Institution Number Generation Strategy for Stock Adjustments - Prefix + Institution Code + Year + Yearly Number and Yearly Number", false);

        // Bill Number Suffix Configuration Options - Default suffixes for different bill types
        // These provide default values when bill number suffix configurations are empty
        getShortTextValueByKey("Bill Number Suffix for Purchase Order Request", "POR");
        getShortTextValueByKey("Bill Number Suffix for Purchase Order Approval", "POA");
        getShortTextValueByKey("Bill Number Suffix for Cancelled Purchase Order Request", "C-POR");
        getShortTextValueByKey("Bill Number Suffix for Cancelled GRN", "C-GRN");
        getShortTextValueByKey("Bill Number Suffix for GRN Return", "GRNR");
        getShortTextValueByKey("Bill Number Suffix for GRN", "GRN");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_DIRECT_PURCHASE", "DP");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_DIRECT_PURCHASE_CANCELLED", "C-DP");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_ISSUE", "TI");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_DIRECT_ISSUE", "DTI");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_RETAIL_SALE_PRE", "SPB");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_RETAIL_SALE_PRE_TO_SETTLE_AT_CASHIER", "SCPB");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_RETAIL_SALE", "SB");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_RETAIL_SALE_PREBILL_SETTLED_AT_CASHIER", "CSB");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS", "SR");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS_PREBILL", "SRP");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_RETAIL_SALE_RETURN_ITEM_PAYMENTS", "SRIP");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_RETAIL_SALE_CANCELLED", "SC");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_DIRECT_PURCHASE_REFUND", "DPR");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_ISSUE_CANCELLED", "C-DIS");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_RECEIVE", "TR");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_DISPOSAL_ISSUE", "DIS");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_DISPOSAL_ISSUE_RETURN", "DISR");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_RETAIL_SALE_CANCELLED", "SC");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_DIRECT_PURCHASE_REFUND", "DPR");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_ISSUE_CANCELLED", "C-DIS");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_RECEIVE", "TR");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_TRANSFER_REQUEST", "PHTRQ");
        getShortTextValueByKey("Bill Number Suffix for PHARMACY_TRANSFER_REQUEST_PRE", "PHTRQ-PRE");

        // Pharmacy Sale Validation Configuration Options
        // These options control mandatory fields for pharmacy retail sales
        getBooleanValueByKey("Patient is required in Pharmacy Retail Sale", false);
        getBooleanValueByKey("Patient Name is required in Pharmacy Retail Sale", false);
        getBooleanValueByKey("Patient Phone is required in Pharmacy Retail Sale", false);
        getBooleanValueByKey("Patient Gender is required in Pharmacy Retail Sale", false);
        getBooleanValueByKey("Patient Address is required in Pharmacy Retail Sale", false);
        getBooleanValueByKey("Patient Area is required in Pharmacy Retail Sale", false);
        getBooleanValueByKey("Referring Doctor is required in Pharmacy Retail Sale", false);

        // Pharmacy Sale UI Configuration Options
        // These options control UI behavior in pharmacy retail sales
        getBooleanValueByKey("Allow Editing Quantity of Added Items in Pharmacy Retail Sale for Cashier", false);
    }

    private void loadPharmacyIssueReceiptConfigurationDefaults() {
        getLongTextValueByKey("Pharmacy Issue Receipt CSS",
                ".receipt-container {\n"
                + "    font-family: Verdana, sans-serif;\n"
                + "    font-size: 12px;\n"
                + "    color: #000;\n"
                + "}\n"
                + ".receipt-header, .receipt-title, .receipt-separator, .receipt-summary {\n"
                + "    margin-bottom: 10px;\n"
                + "}\n"
                + ".receipt-institution-name {\n"
                + "    font-weight: bold;\n"
                + "    font-size: 16px;\n"
                + "    text-align: center;\n"
                + "}\n"
                + ".receipt-institution-contact {\n"
                + "    text-align: center;\n"
                + "    font-size: 11px;\n"
                + "}\n"
                + ".receipt-title {\n"
                + "    text-align: center;\n"
                + "    font-size: 14px;\n"
                + "    font-weight: bold;\n"
                + "    text-decoration: underline;\n"
                + "}\n"
                + ".receipt-details-table, .receipt-items-table, .receipt-summary-table {\n"
                + "    width: 100%;\n"
                + "    border-collapse: collapse;\n"
                + "}\n"
                + ".receipt-items-header {\n"
                + "    font-weight: bold;\n"
                + "    border-bottom: 1px solid #ccc;\n"
                + "}\n"
                + ".item-name, .item-qty, .item-rate, .item-value {\n"
                + "    padding: 4px;\n"
                + "    text-align: left;\n"
                + "}\n"
                + ".item-qty, .item-rate, .item-value {\n"
                + "    text-align: right;\n"
                + "}\n"
                + ".summary-label {\n"
                + "    font-weight: bold;\n"
                + "}\n"
                + ".summary-value {\n"
                + "    text-align: right;\n"
                + "    font-weight: bold;\n"
                + "}\n"
                + ".total-amount {\n"
                + "    font-size: 14px;\n"
                + "    font-weight: bold;\n"
                + "}\n"
                + ".receipt-cashier {\n"
                + "    margin-top: 20px;\n"
                + "    text-align: right;\n"
                + "    text-decoration: overline;\n"
                + "}"
        );
    }

    private void loadPharmacyTransferIssueReceiptConfigurationDefaults() {
        getLongTextValueByKey("Pharmacy Transfer Issue Receipt CSS",
                ".receipt-container {\n"
                + "    font-family: Verdana, sans-serif;\n"
                + "    font-size: 12px;\n"
                + "    color: #000;\n"
                + "    width: 21cm;\n"
                + "    margin: auto;\n"
                + "}\n"
                + ".receipt-header, .receipt-title, .receipt-separator, .receipt-summary {\n"
                + "    margin-bottom: 10px;\n"
                + "}\n"
                + ".receipt-institution-name {\n"
                + "    font-weight: bold;\n"
                + "    font-size: 16px;\n"
                + "    text-align: center;\n"
                + "}\n"
                + ".receipt-institution-contact {\n"
                + "    text-align: center;\n"
                + "    font-size: 11px;\n"
                + "}\n"
                + ".receipt-title {\n"
                + "    text-align: center;\n"
                + "    font-size: 14px;\n"
                + "    font-weight: bold;\n"
                + "    text-decoration: underline;\n"
                + "}\n"
                + ".receipt-details-table, .receipt-items-table, .receipt-summary-table {\n"
                + "    width: 100%;\n"
                + "    border-collapse: collapse;\n"
                + "}\n"
                + ".receipt-items-header {\n"
                + "    font-weight: bold;\n"
                + "    border-bottom: 1px solid #ccc;\n"
                + "}\n"
                + ".item-name, .item-qty, .item-rate, .item-value {\n"
                + "    padding: 4px;\n"
                + "    text-align: left;\n"
                + "}\n"
                + ".item-qty, .item-rate, .item-value {\n"
                + "    text-align: right;\n"
                + "}\n"
                + ".summary-label {\n"
                + "    font-weight: bold;\n"
                + "}\n"
                + ".summary-value {\n"
                + "    text-align: right;\n"
                + "    font-weight: bold;\n"
                + "}\n"
                + ".total-amount {\n"
                + "    font-size: 14px;\n"
                + "    font-weight: bold;\n"
                + "}\n"
                + ".receipt-cashier {\n"
                + "    margin-top: 20px;\n"
                + "    text-align: right;\n"
                + "    text-decoration: overline;\n"
                + "}\n"
                + "@media print {\n"
                + "  .receipt-container {\n"
                + "    width: 21cm;\n"
                + "    margin: auto;\n"
                + "    page-break-after: always;\n"
                + "  }\n"
                + "}"
        );
    }

    private void loadPharmacyTransferReceiveReceiptConfigurationDefaults() {
        getLongTextValueByKey("Pharmacy Transfer Receive Receipt CSS",
                ".receipt-container {\n"
                + "    font-family: Verdana, sans-serif;\n"
                + "    font-size: 12px;\n"
                + "    color: #000;\n"
                + "    width: 21cm;\n"
                + "    margin: auto;\n"
                + "}\n"
                + ".receipt-header, .receipt-title, .receipt-separator, .receipt-summary {\n"
                + "    margin-bottom: 10px;\n"
                + "}\n"
                + ".receipt-institution-name {\n"
                + "    font-weight: bold;\n"
                + "    font-size: 16px;\n"
                + "    text-align: center;\n"
                + "}\n"
                + ".receipt-institution-contact {\n"
                + "    text-align: center;\n"
                + "    font-size: 11px;\n"
                + "}\n"
                + ".receipt-title {\n"
                + "    text-align: center;\n"
                + "    font-size: 14px;\n"
                + "    font-weight: bold;\n"
                + "    text-decoration: underline;\n"
                + "}\n"
                + ".receipt-details-table, .receipt-items-table, .receipt-summary-table {\n"
                + "    width: 100%;\n"
                + "    border-collapse: collapse;\n"
                + "}\n"
                + ".receipt-items-header {\n"
                + "    font-weight: bold;\n"
                + "    border-bottom: 1px solid #ccc;\n"
                + "}\n"
                + ".item-name, .item-qty, .item-rate, .item-value {\n"
                + "    padding: 4px;\n"
                + "    text-align: left;\n"
                + "}\n"
                + ".item-qty, .item-rate, .item-value {\n"
                + "    text-align: right;\n"
                + "}\n"
                + ".summary-label {\n"
                + "    font-weight: bold;\n"
                + "}\n"
                + ".summary-value {\n"
                + "    text-align: right;\n"
                + "    font-weight: bold;\n"
                + "}\n"
                + ".total-amount {\n"
                + "    font-size: 14px;\n"
                + "    font-weight: bold;\n"
                + "}\n"
                + ".receipt-cashier {\n"
                + "    margin-top: 20px;\n"
                + "    text-align: right;\n"
                + "    text-decoration: overline;\n"
                + "}\n"
                + "@media print {\n"
                + "  .receipt-container {\n"
                + "    width: 21cm;\n"
                + "    margin: auto;\n"
                + "    page-break-after: always;\n"
                + "  }\n"
                + "}"
        );
        getLongTextValueByKey("Pharmacy Transfer Receive Receipt Header",
                "<table class=\"receipt-header-table\">\n"
                + "    <!-- Institution Details -->\n"
                + "    <tr>\n"
                + "        <td colspan=\"2\" class=\"receipt-institution-name\">\n"
                + "            {{institution_name}}\n"
                + "        </td>\n"
                + "    </tr>\n"
                + "    <tr>\n"
                + "        <td colspan=\"2\" class=\"receipt-institution-contact\">\n"
                + "            {{institution_address}}\n"
                + "        </td>\n"
                + "    </tr>\n"
                + "    <tr>\n"
                + "        <td colspan=\"2\" class=\"receipt-institution-contact\">\n"
                + "            {{institution_phones}}\n"
                + "        </td>\n"
                + "    </tr>\n"
                + "    <tr>\n"
                + "        <td colspan=\"2\" class=\"receipt-institution-contact\">\n"
                + "            {{institution_fax}}\n"
                + "        </td>\n"
                + "    </tr>\n"
                + "    <tr>\n"
                + "        <td colspan=\"2\" class=\"receipt-institution-contact\">\n"
                + "            {{institution_email}}\n"
                + "        </td>\n"
                + "    </tr>\n"
                + "    <!-- Bill Heading -->\n"
                + "    <tr>\n"
                + "        <td colspan=\"2\" class=\"receipt-title\">\n"
                + "            Transfer Receive Note{{cancelled_status}}\n"
                + "        </td>\n"
                + "    </tr>\n"
                + "    <!-- Bill Details -->\n"
                + "    <tr>\n"
                + "        <td class=\"receipt-details-cell\">\n"
                + "            Location From: {{location_from}}\n"
                + "        </td>\n"
                + "        <td class=\"receipt-details-cell\">\n"
                + "            Location To: {{location_to}}\n"
                + "        </td>\n"
                + "    </tr>\n"
                + "    <tr>\n"
                + "        <td class=\"receipt-details-cell\">\n"
                + "            Received Person: {{received_person}}\n"
                + "        </td>\n"
                + "        <td class=\"receipt-details-cell\">\n"
                + "            Issued Person: {{issued_person}}\n"
                + "        </td>\n"
                + "    </tr>\n"
                + "    <tr>\n"
                + "        <td class=\"receipt-details-cell\">\n"
                + "            Receive No: {{receive_no}}\n"
                + "        </td>\n"
                + "        <td class=\"receipt-details-cell\">\n"
                + "            Issue No: {{issue_no}}\n"
                + "        </td>\n"
                + "    </tr>\n"
                + "    <tr>\n"
                + "        <td class=\"receipt-details-cell\">\n"
                + "            Received Time: {{received_time}}\n"
                + "        </td>\n"
                + "        <td class=\"receipt-details-cell\">\n"
                + "            Issue Time: {{issue_time}}\n"
                + "        </td>\n"
                + "    </tr>\n"
                + "</table>\n");
        getLongTextValueByKey("Pharmacy Transfer Receive Receipt Footer", "");
    }

    private void loadPharmacyTransferRequestReceiptConfigurationDefaults() {
        getLongTextValueByKey("Pharmacy Transfer Request Receipt CSS",
                ".receipt-container {\n"
                + "    font-family: Verdana, sans-serif;\n"
                + "    font-size: 12px;\n"
                + "    color: #000;\n"
                + "    width: 21cm;\n"
                + "    margin: auto;\n"
                + "}\n"
                + ".receipt-header, .receipt-title, .receipt-separator, .receipt-summary {\n"
                + "    margin-bottom: 10px;\n"
                + "}\n"
                + ".receipt-institution-name {\n"
                + "    font-weight: bold;\n"
                + "    font-size: 16px;\n"
                + "    text-align: center;\n"
                + "}\n"
                + ".receipt-institution-contact {\n"
                + "    text-align: center;\n"
                + "    font-size: 11px;\n"
                + "}\n"
                + ".receipt-title {\n"
                + "    text-align: center;\n"
                + "    font-size: 14px;\n"
                + "    font-weight: bold;\n"
                + "    text-decoration: underline;\n"
                + "}\n"
                + ".receipt-details-table, .receipt-items-table, .receipt-summary-table {\n"
                + "    width: 100%;\n"
                + "    border-collapse: collapse;\n"
                + "}\n"
                + ".receipt-items-header {\n"
                + "    font-weight: bold;\n"
                + "    border-bottom: 1px solid #ccc;\n"
                + "}\n"
                + ".item-name, .item-qty, .item-rate, .item-value {\n"
                + "    padding: 4px;\n"
                + "    text-align: left;\n"
                + "}\n"
                + ".item-qty, .item-rate, .item-value {\n"
                + "    text-align: right;\n"
                + "}\n"
                + ".summary-label {\n"
                + "    font-weight: bold;\n"
                + "}\n"
                + ".summary-value {\n"
                + "    text-align: right;\n"
                + "    font-weight: bold;\n"
                + "}\n"
                + ".total-amount {\n"
                + "    font-size: 14px;\n"
                + "    font-weight: bold;\n"
                + "}\n"
                + ".receipt-cashier {\n"
                + "    margin-top: 20px;\n"
                + "    text-align: right;\n"
                + "    text-decoration: overline;\n"
                + "}\n"
                + "@media print {\n"
                + "  .receipt-container {\n"
                + "    width: 21cm;\n"
                + "    margin: auto;\n"
                + "    page-break-after: always;\n"
                + "  }\n"
                + "}"
        );
        getLongTextValueByKey("Pharmacy Transfer Request Receipt Header",
                "<table class=\"receipt-details-table\">\n"
                + "    <tr>\n"
                + "        <td>Request From</td>\n"
                + "        <td>:</td>\n"
                + "        <td>\n"
                + "            {{from_dept}} ({{from_ins}})\n"
                + "        </td>\n"
                + "    </tr>\n"
                + "    <tr>\n"
                + "        <td>Request To</td>\n"
                + "        <td>:</td>\n"
                + "        <td>\n"
                + "            {{to_dept}} ({{to_ins}})\n"
                + "        </td>\n"
                + "    </tr>\n"
                + "    <tr>\n"
                + "        <td>Req No</td>\n"
                + "        <td>:</td>\n"
                + "        <td>{{bill_id}}</td>\n"
                + "    </tr>\n"
                + "    <tr>\n"
                + "        <td>Req By</td>\n"
                + "        <td>:</td>\n"
                + "        <td>{{user}}</td>\n"
                + "    </tr>\n"
                + "    <tr>\n"
                + "        <td>Req Date/Time</td>\n"
                + "        <td>:</td>\n"
                + "        <td>\n"
                + "           {{bill_date}}\n"
                + "        </td>\n"
                + "    </tr>\n"
                + "    <tr>\n"
                + "        <td>Document Status</td>\n"
                + "        <td>:</td>\n"
                + "        <td>{{bill_status}}</td>\n"
                + "    </tr>\n"
                + "</table>\n");
        getBooleanValueByKey("Pharmacy Transfer Request - Show Rate and Value", false);
        getBooleanValueByKey("Pharmacy Transfer Request - Hide Rates and Values", false);

    }

    private void loadPharmacyDirectPurchaseWithoutCostingConfigurationDefaults() {
        getLongTextValueByKey("Pharmacy Direct Purchase without Costing Receipt CSS",
                ".receipt-container {\n"
                + "    font-family: Verdana, sans-serif;\n"
                + "    font-size: 12px;\n"
                + "    color: #000;\n"
                + "    page-break-inside: avoid;\n"
                + "}\n"
                + ".receipt-header-section {\n"
                + "    padding: 10px 0;\n"
                + "    page-break-after: avoid;\n"
                + "}\n"
                + ".receipt-body-section {\n"
                + "    padding: 10px 0;\n"
                + "    page-break-after: always;\n"
                + "}\n"
                + ".receipt-footer-section {\n"
                + "    padding: 10px 0;\n"
                + "    page-break-before: always;\n"
                + "}\n"
                + ".receipt-institution-name {\n"
                + "    font-weight: bold;\n"
                + "    font-size: 23px;\n"
                + "    text-align: center;\n"
                + "    font-family: monospace;\n"
                + "    text-transform: capitalize;\n"
                + "}\n"
                + ".receipt-institution-contact {\n"
                + "    text-align: center;\n"
                + "    font-size: 16px;\n"
                + "    font-family: monospace;\n"
                + "}\n"
                + ".receipt-title {\n"
                + "    text-align: center;\n"
                + "    font-size: 18px;\n"
                + "    font-weight: bold;\n"
                + "}\n"
                + ".receipt-details-table {\n"
                + "    font-size: 16px;\n"
                + "    font-family: sans-serif;\n"
                + "    width: 100%;\n"
                + "    border-collapse: collapse;\n"
                + "}\n"
                + ".receipt-items-table {\n"
                + "    font-size: 16px;\n"
                + "    width: 100%;\n"
                + "    border-collapse: collapse;\n"
                + "    margin-left: 3%;\n"
                + "    margin-right: 3%;\n"
                + "}\n"
                + ".receipt-items-table td, .receipt-items-table th {\n"
                + "    padding: 4px;\n"
                + "    text-align: right;\n"
                + "}\n"
                + ".receipt-items-table td:first-child {\n"
                + "    text-align: left;\n"
                + "}\n"
                + ".receipt-cashier {\n"
                + "    margin-top: 20px;\n"
                + "    margin-left: 3%;\n"
                + "    margin-right: 3%;\n"
                + "    text-align: right;\n"
                + "}\n"
                + ".showRetailValue {\n"
                + "    display: table-cell;\n"
                + "}\n"
                + ".hideRetailValue {\n"
                + "    display: none;\n"
                + "}\n"
                + ".showProfit {\n"
                + "    display: table-cell;\n"
                + "}\n"
                + ".hideProfit {\n"
                + "    display: none;\n"
                + "}\n"
                + "@media print {\n"
                + "  .receipt-body-section {\n"
                + "    page-break-after: always;\n"
                + "  }\n"
                + "  .receipt-footer-section {\n"
                + "    page-break-before: always;\n"
                + "  }\n"
                + "}"
        );
    }

    private void loadPharmacyCommonBillConfigurationDefaults() {
        getLongTextValueByKey("Pharmacy Common Bill CSS",
                ".receipt-container {\n"
                + "    font-family: Verdana, sans-serif;\n"
                + "    font-size: 12px;\n"
                + "    color: #000;\n"
                + "    width: 21cm;\n"
                + "    margin: auto;\n"
                + "    page-break-inside: avoid;\n"
                + "}\n"
                + ".receipt-header {\n"
                + "    margin-bottom: 15px;\n"
                + "    text-align: center;\n"
                + "}\n"
                + ".receipt-institution-name {\n"
                + "    font-weight: bold;\n"
                + "    font-size: 18px;\n"
                + "    margin-bottom: 5px;\n"
                + "}\n"
                + ".receipt-institution-contact {\n"
                + "    font-size: 10px;\n"
                + "    margin-bottom: 10px;\n"
                + "}\n"
                + ".receipt-title {\n"
                + "    text-align: center;\n"
                + "    font-size: 16px;\n"
                + "    font-weight: bold;\n"
                + "    margin: 15px 0;\n"
                + "    text-decoration: underline;\n"
                + "}\n"
                + ".receipt-separator {\n"
                + "    margin: 10px 0;\n"
                + "    border-top: 1px solid #333;\n"
                + "}\n"
                + ".receipt-details-table {\n"
                + "    width: 100%;\n"
                + "    margin-bottom: 15px;\n"
                + "    border-collapse: collapse;\n"
                + "}\n"
                + ".receipt-details-table td {\n"
                + "    padding: 3px 5px;\n"
                + "    vertical-align: top;\n"
                + "}\n"
                + ".receipt-details-table td:first-child {\n"
                + "    font-weight: bold;\n"
                + "    width: 20%;\n"
                + "}\n"
                + ".receipt-details-table td:nth-child(2) {\n"
                + "    width: 5%;\n"
                + "    text-align: center;\n"
                + "}\n"
                + ".noBorder, .noBorder td, .noBorder th {\n"
                + "    border: none !important;\n"
                + "}\n"
                + ".normalFont {\n"
                + "    font-size: 12px;\n"
                + "}\n"
                + ".text-end {\n"
                + "    text-align: right;\n"
                + "}\n"
                + "@media print {\n"
                + "    .receipt-container {\n"
                + "        margin: 0;\n"
                + "        page-break-after: always;\n"
                + "    }\n"
                + "}\n"
        );
        getLongTextValueByKey("Pharmacy Common Bill Header", "");
        getLongTextValueByKey("Pharmacy Common Bill Footer", "");
    }

    private void loadPharmacyAdjustmentReceiptConfigurationDefaults() {
        // Purchase Rate Adjustment specific configurations
        getLongTextValueByKey("Pharmacy Adjustment Purchase Rate CSS", "");
        getLongTextValueByKey("Pharmacy Adjustment Purchase Rate Header", "");
        getLongTextValueByKey("Pharmacy Adjustment Purchase Rate Footer", "");

        // Cost Rate Adjustment specific configurations
        getLongTextValueByKey("Pharmacy Adjustment Cost Rate CSS", "");
        getLongTextValueByKey("Pharmacy Adjustment Cost Rate Header", "");
        getLongTextValueByKey("Pharmacy Adjustment Cost Rate Footer", "");

        // Retail Rate Adjustment specific configurations
        getLongTextValueByKey("Pharmacy Adjustment Retail Rate CSS", "");
        getLongTextValueByKey("Pharmacy Adjustment Retail Rate Header", "");
        getLongTextValueByKey("Pharmacy Adjustment Retail Rate Footer", "");

        // Stock Adjustment specific configurations
        getLongTextValueByKey("Pharmacy Adjustment Stock CSS", "");
        getLongTextValueByKey("Pharmacy Adjustment Stock Header", "");
        getLongTextValueByKey("Pharmacy Adjustment Stock Footer", "");

        // Wholesale Rate Adjustment specific configurations
        getLongTextValueByKey("Pharmacy Adjustment Wholesale Rate CSS", "");
        getLongTextValueByKey("Pharmacy Adjustment Wholesale Rate Header", "");
        getLongTextValueByKey("Pharmacy Adjustment Wholesale Rate Footer", "");
    }

    private void loadPatientNameConfigurationDefaults() {
        getBooleanValueByKey("Capitalize Entire Patient Name", false);
        getBooleanValueByKey("Capitalize Each Word in Patient Name", false);
    }

    private void loadPhnConfigurationDefaults() {
        // PHN Standard Version: V1 (NeGS sequential), V2 (NDHGS random), External (manual), None (disabled)
        // Default: V2 for new deployments; existing deployments that used the old random method are V2-compatible
        getShortTextValueByKey("PHN Standard Version", "V2");
        // POI Scope: Global (one POI for all institutions) or PerInstitution (POI from Institution.pointOfIssueNo)
        getShortTextValueByKey("PHN POI Number Scope", "Global");
        // Global POI value — used when scope is Global (4 chars, alphanumeric for V2, numeric for V1)
        getShortTextValueByKey("PHN POI Number", "");
        // Auto-generate PHN on patient registration (true) or allow manual entry (false)
        getBooleanValueByKey("PHN Auto-generate on Registration", true);
        // Starting sequential number for V1 generation (applies per POI scope)
        getIntegerValueByKey("PHN Sequential Start", 1);
    }

    private void loadSecurityConfigurationDefaults() {
        getBooleanValueByKey("prevent_password_reuse", false);
        // Admin-triggered JPA L2 cache clear is disabled by default
        getBooleanValueByKey("Allow manual JPA cache clear", false);
        // Authenticator app (TOTP) two-factor login. Master switch off by default;
        // when on, users flagged "Require 2FA" (or everyone, if the second key is true)
        // must enter a 6-digit authenticator code after their password.
        getBooleanValueByKey("Enable authenticator app two-factor login", false);
        getBooleanValueByKey("Require authenticator app two-factor login for all users", false);
        // Seeded so an admin can find it; the login check reads it with the read-only getter
        getBooleanValueByKey(SERVICE_LOGIN_ONLY_SERVICE_ACCOUNTS_KEY, false);
        getShortTextValueByKey("Authenticator app issuer name", "HMIS");
    }

    private void loadPharmacyAnalyticsConfigurationDefaults() {
        List<String> tabOptions = Arrays.asList(
                "Pharmacy Analytics - Show Pharmacy Analytics Summary Reports Tab",
                "Pharmacy Analytics - Show Pharmacy Analytics Financial Reports Tab",
                "Pharmacy Analytics - Show Pharmacy Analytics Stock Reports Tab",
                "Pharmacy Analytics - Show Pharmacy Analytics Item Reports Tab",
                "Pharmacy Analytics - Show Pharmacy Analytics Movement Reports Tab",
                "Pharmacy Analytics - Show Pharmacy Analytics Retail Sale Reports Tab",
                "Pharmacy Analytics - Show Pharmacy Analytics Wholesale Reports Tab",
                "Pharmacy Analytics - Show Pharmacy Analytics Inpatient Reports Tab",
                "Pharmacy Analytics - Show Pharmacy Analytics Procurement Reports Tab",
                "Pharmacy Analytics - Show Pharmacy Analytics Disbursement Reports Tab",
                "Pharmacy Analytics - Show Pharmacy Analytics Adjustment Reports Tab",
                "Pharmacy Analytics - Show Pharmacy Analytics Disposal Reports Tab"
        );
        tabOptions.forEach(k -> getBooleanValueByKey(k, true));

        List<String> buttonOptions = Arrays.asList(
                "Pharmacy Analytics - Show Pharmacy Income Report",
                "Pharmacy Analytics - Show Pharmacy Income and Cost",
                "Pharmacy Analytics - Show Daily Stock Values",
                "Pharmacy Analytics - Show Bill Types",
                "Pharmacy Analytics - Show Cash In/Out Report",
                "Pharmacy Analytics - Show Cashier Report",
                "Pharmacy Analytics - Show Cashier Summary",
                "Pharmacy Analytics - Show All Cashier Report",
                "Pharmacy Analytics - Show All Cashier Summary",
                "Pharmacy Analytics - Show Cashier Detailed Report by Department",
                "Pharmacy Analytics - Show Pharmacy Sale Summary",
                "Pharmacy Analytics - Show Pharmacy Sale Summary Date",
                "Pharmacy Analytics - Show All Department Sale Summary",
                "Pharmacy Analytics - Show Sale Summary - By Bill Type",
                "Pharmacy Analytics - Show Sale Summary - By Payment Method",
                "Pharmacy Analytics - Show Sale Summary - By Payment Method (By Bill)",
                "Pharmacy Analytics - Show Stock Overview Report",
                "Pharmacy Analytics - Show Stock Report by Batch",
                "Pharmacy Analytics - Show Expiring Stock Report by Batch",
                "Pharmacy Analytics - Show Stock Report by Expiry",
                "Pharmacy Analytics - Show Zero Stock Item Report",
                "Pharmacy Analytics - Show Suppliers Expiring Stocks",
                "Pharmacy Analytics - Show Stock Report by Item",
                "Pharmacy Analytics - Show Stock Report by Item - Order by VMP",
                "Pharmacy Analytics - Show Stock Report by Product",
                "Pharmacy Analytics - Show Stock Report of Single Product",
                "Pharmacy Analytics - Show Supplier Stock Report",
                "Pharmacy Analytics - Show Suppliers Stock Summary",
                "Pharmacy Analytics - Show Category Stock Report",
                "Pharmacy Analytics - Show Category Stock Summary",
                "Pharmacy Analytics - Show All Staff Stock",
                "Pharmacy Analytics - Show Stock History",
                "Pharmacy Analytics - Show Before Stock Taking Report",
                "Pharmacy Analytics - Show After Stock Taking Report",
                "Pharmacy Analytics - Show Stock Taking Report(New)",
                "Pharmacy Analytics - Show Stock With Movement",
                "Pharmacy Analytics - Show Stock Summary (with Suppliers)",
                "Pharmacy Analytics - Show Stock Report (with Suppliers)",
                "Pharmacy Analytics - Show Stock Report by Batch for Export",
                "Pharmacy Analytics - Show Bin Card",
                "Pharmacy Analytics - Show Items (AMP) List",
                "Pharmacy Analytics - Show Medicine (VTM,ATM,VMP,AMP,VMPP and AMPP) List",
                "Pharmacy Analytics - Show Single Items Summary",
                "Pharmacy Analytics - Show All Items Summary",
                "Pharmacy Analytics - Show Items Without Distributor",
                "Pharmacy Analytics - Show Items With Suppliers and Prices",
                "Pharmacy Analytics - Show Items With Distributor",
                "Pharmacy Analytics - Show Items With Multiple Distributor(Items Only)",
                "Pharmacy Analytics - Show Item With Multiple Distributor",
                "Pharmacy Analytics - Show ROL and ROQ Management",
                "Pharmacy Analytics - Show Reorder Analysis",
                "Pharmacy Analytics - Show Movement Report Stock By Date",
                "Pharmacy Analytics - Show Movement Report Stock By Date - By Batch",
                "Pharmacy Analytics - Show Pharmacy All Report",
                "Pharmacy Analytics - Show Movement Out by Sale, Issue, and Consumption with Current Stock Report",
                "Pharmacy Analytics - Show Sale Report",
                "Pharmacy Analytics - Show Prescription Report",
                "Pharmacy Analytics - Show Institution Item Movement",
                "Pharmacy Analytics - Show Fast Moving",
                "Pharmacy Analytics - Show Slow Moving",
                "Pharmacy Analytics - Show Non Moving",
                "Pharmacy Analytics - Show Prescription Summary",
                "Pharmacy Analytics - Show Referring Doctor Wise Sale Report",
                "Pharmacy Analytics - Show Presciption List",
                "Pharmacy Analytics - Show List of Pharmacy Bills",
                "Pharmacy Analytics - Show Retail Sale Bill List",
                "Pharmacy Analytics - Show Sale Detail - By Bill",
                "Pharmacy Analytics - Show Sale Detail - By Bill Items",
                "Pharmacy Analytics - Show Sale Detail - By Discount Scheme",
                "Pharmacy Analytics - Show Sale Summary By Discount Scheme Summary",
                "Pharmacy Analytics - Show Sale Detail - By Payment Method",
                "Pharmacy Analytics - Show Pharmacy Sale Report",
                "Pharmacy Analytics - Show Pharmacy Wholesale Report",
                "Pharmacy Analytics - Show Pharmacy Wholesale Credit Bills",
                "Pharmacy Analytics - Show BHT Issue - By Bill",
                "Pharmacy Analytics - Show BHT Issue - By Bill Item",
                "Pharmacy Analytics - Show BHT Issue - By Item",
                "Pharmacy Analytics - Show BHT Issue - Staff",
                "Pharmacy Analytics - Show BHT Issue With Margin Report",
                "Pharmacy Analytics - Show Pharmacy Procurement Report",
                "Pharmacy Analytics - Show GRN Summary",
                "Pharmacy Analytics - Show Department Stock By Batch",
                "Pharmacy Analytics - Show Purchase Orders Not Approved",
                "Pharmacy Analytics - Show Department Stock By Batch to Upload",
                "Pharmacy Analytics - Show Item - wise Purchase/Good Receive",
                "Pharmacy Analytics - Show Purcharse Bill with Supplier",
                "Pharmacy Analytics - Show Pharmacy GRN Report",
                "Pharmacy Analytics - Show Pharmacy GRN and purchase Report",
                "Pharmacy Analytics - Show GRN Purchase Items by Supplier",
                "Pharmacy Analytics - Show GRN Summary By Supplier",
                "Pharmacy Analytics - Show GRN Bill Item Report",
                "Pharmacy Analytics - Show GRN Registry",
                "Pharmacy Analytics - Show GRN Return List",
                "Pharmacy Analytics - Show Purchase Order Summary",
                "Pharmacy Analytics - Show Purchase Bills by Department",
                "Pharmacy Analytics - Show Purchase Summary By Supplier",
                "Pharmacy Analytics - Show Purchase Summary (Credit / Cash )",
                "Pharmacy Analytics - Show Purchase and GRN Summary (Credit / Cash )",
                "Pharmacy Analytics - Show Purchase Summary By Supplier (Credit / Cash)",
                "Pharmacy Analytics - Show Purchase Bill Item",
                "Pharmacy Analytics - Show GRN Payment Summary",
                "Pharmacy Analytics - Show GRN Payment Summary By Supplier",
                "Pharmacy Analytics - Show Pharmacy Return Without Traising",
                "Pharmacy Analytics - Show Procurement Bill Item List",
                "Pharmacy Analytics - Show Transfer Issue By Bill Item",
                "Pharmacy Analytics - Show Transfer Receive By Bill Item",
                "Pharmacy Analytics - Show Transfer Issue by Bill",
                "Pharmacy Analytics - Show Transfer Receive by Bill",
                "Pharmacy Analytics - Show Transfer Issue by Bill(Summary)",
                "Pharmacy Analytics - Show Transfer Receive by Bill(Summary)",
                "Pharmacy Analytics - Show Report Transfer Issued not Recieved",
                "Pharmacy Analytics - Show Staff Stock Report",
                "Pharmacy Analytics - Show Transfer Report Summary",
                "Pharmacy Analytics - Show Transfer Issue Summary Report By Date",
                "Pharmacy Analytics - Show Transfer Receive Vs BHT Issue Quntity Totals By Item",
                "Pharmacy Analytics - Show Item-vice adjustments",
                "Pharmacy Analytics - Show Unit Issue by bill",
                "Pharmacy Analytics - Show Unit Issue by Department",
                "Pharmacy Analytics - Show Unit Issue by Item (Batch)",
                "Pharmacy Analytics - Show Unit Issue by Item"
        );

        buttonOptions.forEach(k -> getBooleanValueByKey(k, true));
    }

    private void loadReportMethodConfigurationDefaults() {
        // Lab Reports
        getBooleanValueByKey("Lab Daily Summary Report - Legacy Method", true);
        getBooleanValueByKey("Lab Daily Summary Report - Optimized Method", false);
        getBooleanValueByKey("Test Wise Count Report - Legacy Method", true);
        getBooleanValueByKey("Test Wise Count Report - Optimized Method", false);
        getBooleanValueByKey("Laboratory Income Report - Legacy Method", true);
        getBooleanValueByKey("Laboratory Income Report - Optimized Method", false);

        // OPD Reports
        getBooleanValueByKey("OPD Itemized Sale Summary - Legacy Method", true);
        getBooleanValueByKey("OPD Itemized Sale Summary - Optimized Method", false);
        getBooleanValueByKey("OPD Income Report - Legacy Method", true);
        getBooleanValueByKey("OPD Income Report - Optimized Method", false);

        // Pharmacy Reports
        getBooleanValueByKey("Pharmacy Transfer Issue Bill Report - Legacy Method", true);
        getBooleanValueByKey("Pharmacy Transfer Issue Bill Report - Optimized Method", false);
        getBooleanValueByKey("Pharmacy Income Report - Legacy Method", true);
        getBooleanValueByKey("Pharmacy Income Report - Optimized Method", false);
        getBooleanValueByKey("Pharmacy Search Sale Bill - Legacy Method", true);
        getBooleanValueByKey("Pharmacy Search Sale Bill - Optimized Method", false);

        // Inventory Reports
        getBooleanValueByKey("Cost of Goods Sold Report - Display Stock Correction Section", true);

        // Analytics Reports
        getBooleanValueByKey("All Bill List Report - Legacy Method", true);
        getBooleanValueByKey("All Bill List Report - Optimized Method", false);

    }

    private void loadAllCashierSummaryConfigurationDefaults() {
        for (PaymentMethod paymentMethod : PaymentMethod.values()) {
            boolean defaultValue = shouldIncludePaymentMethodInCollection(paymentMethod);
            getBooleanValueByKey(buildAllCashierCollectionOptionKey(paymentMethod), defaultValue);
        }
    }

    private boolean shouldIncludePaymentMethodInCollection(PaymentMethod paymentMethod) {
        if (paymentMethod == null) {
            return true;
        }
        if (paymentMethod == PaymentMethod.PatientDeposit || paymentMethod == PaymentMethod.None) {
            return false;
        }
        return !isDeprecatedPaymentMethod(paymentMethod);
    }

    private boolean isDeprecatedPaymentMethod(PaymentMethod paymentMethod) {
        if (paymentMethod == null) {
            return false;
        }
        try {
            Field field = PaymentMethod.class.getField(paymentMethod.name());
            return field.isAnnotationPresent(Deprecated.class);
        } catch (NoSuchFieldException | SecurityException ex) {
            return false;
        }
    }

    private String buildAllCashierCollectionOptionKey(PaymentMethod paymentMethod) {
        String label = paymentMethod != null ? paymentMethod.getLabel() : "Unknown";
        return "Include " + label + " in Collection Total";
    }

    // Registers the Sale for Cashier TV board options so an admin finds them in
    // Application Options before the board is first opened. Defaults match the page.
    private void loadSaleForCashierTokenDisplayConfigurationDefaults() {
        getBooleanValueByKey("Pharmacy Sale for Cashier Token Display - Show Header", true);
        getBooleanValueByKey("Pharmacy Sale for Cashier Token Display - Show Date and Time", true);
        getBooleanValueByKey("Pharmacy Sale for Cashier Token Display - Show Patient Name", true);
        getBooleanValueByKey("Pharmacy Sale for Cashier Token Display - Show Bill Number", false);
        getBooleanValueByKey("Pharmacy Sale for Cashier Token Display - Show Bill Value", false);
        getBooleanValueByKey("Pharmacy Sale for Cashier Token Display - Show Status Picture", true);
        getBooleanValueByKey("Pharmacy Sale for Cashier Token Display - Show Status Label", true);
        getBooleanValueByKey("Pharmacy Sale for Cashier Token Display - Show In-Progress Tokens", true);
        getIntegerValueByKey("Pharmacy Sale for Cashier Token Display - Called Token Number Font Size in Points", 70);
        getIntegerValueByKey("Pharmacy Sale for Cashier Token Display - In-Progress Token Number Font Size in Points", 25);
        getIntegerValueByKey("Pharmacy Sale for Cashier Token Display - Patient Details Font Size in Points", 28);
        getIntegerValueByKey("Pharmacy Sale for Cashier Token Display - Status Picture Width in Pixels", 250);
        getIntegerValueByKey("Pharmacy Sale for Cashier Token Display - Status Label Font Size in Pixels", 20);
        getIntegerValueByKey("Pharmacy Sale for Cashier Token Display - Maximum Number of Called Tokens to Show (0 for All)", 0);
        getIntegerValueByKey("Pharmacy Sale for Cashier Token Display - Maximum Number of In-Progress Tokens to Show (0 for All)", 0);
        // Anonymous board: off by default, so login stays required. Department id 0 shows nothing.
        getBooleanValueByKey("Pharmacy Sale for Cashier Token Display - Open Without Login", false);
        getLongValueByKey("Pharmacy Sale for Cashier Token Display - Department Id Shown Without Login", 0L);
        getShortTextValueByKey("Pharmacy Sale for Cashier Token Display - Additional Department Ids Allowed Without Login", "");
    }

    private void loadStockHistoryArchiveConfigurationDefaults() {
        getIntegerValueByKey("StockHistory Archive - Retention Days", 730);
        getIntegerValueByKey("StockHistory Archive - Batch Size", 2000);
        getIntegerValueByKey("StockHistory Archive - Max Batches Per Run", 50);
    }

    public synchronized ConfigOption getApplicationOption(String key) {
        if (applicationOptions == null) {
            loadApplicationOptions();
        }
        ConfigOption c = applicationOptions.get(key);
        return c;
    }

    public void saveOption(ConfigOption option) {
        if (option == null) {
            JsfUtil.addErrorMessage("Nothing to save");
            return;
        }
        if (option.getId() == null) {
            option.setCreatedAt(new Date());
            optionFacade.create(option);
        } else {
            optionFacade.edit(option);
        }
    }

    public void saveShortTextOption(String key, String value) {
        ConfigOption option = getApplicationOption(key);
        if (option == null) {
            createApplicationOptionIfAbsent(key, OptionValueType.SHORT_TEXT, value);
        } else {
            option.setOptionValue(value);
            optionFacade.edit(option);
            loadApplicationOptions();
        }
    }

    /**
     * Create-or-update a SHORT_TEXT option by key — the text-value sibling of
     * {@link #setLongTextValueByKey(String, String)}/{@link #setLongValueByKey(String, Long)}.
     * Added for issue #23678 so callers reaching for the same
     * "set{Type}ValueByKey" naming used by every other value type (e.g. for
     * {@code POST /api/config/setShortText/...}) find a same-shaped method,
     * without having to know the older {@link #saveShortTextOption(String, String)}
     * name. Unlike that older method, this one also retags an existing row
     * to SHORT_TEXT if it was created under a different type — CodeRabbit
     * review of this PR noted that silently keeping the old type while
     * writing a new value lets a later read return the wrong type or
     * silently null.
     */
    public void setShortTextValueByKey(String key, String value) {
        ConfigOption option = getApplicationOption(key);
        if (option == null) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.SHORT_TEXT, value);
        }
        option.setValueType(OptionValueType.SHORT_TEXT);
        option.setOptionValue(value);
        optionFacade.edit(option);
        loadApplicationOptions();
    }

    /**
     * Create-or-update a DOUBLE option by key — same shape as
     * {@link #setLongValueByKey(String, Long)}, added for issue #23678 so a
     * brand-new DOUBLE key has a create-capable setter (previously only
     * {@link #getDoubleValueByKey(String, Double)} could seed one, and only
     * as a side effect of a read). Also retags an existing row to DOUBLE if
     * it was created under a different type — see
     * {@link #setShortTextValueByKey(String, String)}'s note on why.
     */
    public void setDoubleValueByKey(String key, Double value) {
        ConfigOption option = getApplicationOption(key);
        if (option == null) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.DOUBLE, String.valueOf(value));
        }
        option.setValueType(OptionValueType.DOUBLE);
        option.setOptionValue(String.valueOf(value));
        optionFacade.edit(option);
        loadApplicationOptions();
    }

    public <E extends Enum<E>> E getEnumValue(ConfigOption option, Class<E> enumClass) {
        if (option.getEnumType() == null || option.getEnumValue() == null) {
            return null; // Or throw an exception if appropriate
        }
        if (!option.getEnumType().equals(enumClass.getName())) {
            throw new IllegalArgumentException("The option does not match the expected enum type.");
        }
        return E.valueOf(enumClass, option.getEnumValue());
    }

    public <E extends Enum<E>> E getEnumValueByKey(String key, Class<E> enumClass) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.ENUM || !option.getEnumType().equals(enumClass.getName())) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.ENUM, "");
            option.setEnumType(enumClass.getName());
            optionFacade.edit(option);
        }

        return getEnumValue(option, enumClass);
    }

    public Integer getIntegerValueByKey(String key) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.INTEGER) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.INTEGER, "0");
        }
        try {
            return Integer.valueOf(option.getOptionValue());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public Integer getIntegerValueByKey(String key, Integer defaultValue) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.INTEGER) {
            String dv = defaultValue == null ? "" : defaultValue + "";
            option = createApplicationOptionIfAbsent(key, OptionValueType.INTEGER, dv);
        }
        try {
            return Integer.valueOf(option.getOptionValue());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Returns a list of {@code count} zero-based Integers, for {@code ui:repeat}
     * loops that just need to render N copies of something (e.g. blank leading
     * lines above a pre-printed dot-matrix letterhead). Clamps to [0, 40].
     */
    public java.util.List<Integer> integerList(Integer count) {
        int n = count == null ? 0 : Math.max(0, Math.min(40, count));
        java.util.List<Integer> out = new java.util.ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            out.add(i);
        }
        return out;
    }

    public Double getDoubleValueByKey(String key) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.DOUBLE) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.DOUBLE, "0.0");
        }
        try {
            return Double.valueOf(option.getOptionValue());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public Double getDoubleValueByKey(String key, Double defaultValue) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.DOUBLE) {
            String dv = defaultValue == null ? "" : defaultValue + "";
            option = createApplicationOptionIfAbsent(key, OptionValueType.DOUBLE, dv);
        }
        try {
            return Double.valueOf(option.getOptionValue());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public String getLongTextValueByKey(String key) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.LONG_TEXT) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.LONG_TEXT, "");
        }
        return option.getOptionValue();
    }

    public String getLongTextValueByKey(String key, String defaultValue) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.LONG_TEXT) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.LONG_TEXT, defaultValue);
        }
        return option.getOptionValue();
    }

    public String getPharmacyBillCSSWithFallback(String specificKey) {
        String specificCSS = getLongTextValueByKey(specificKey);
        if (specificCSS != null && !specificCSS.trim().isEmpty()) {
            return specificCSS;
        }
        return getLongTextValueByKey("Pharmacy Common Bill CSS");
    }

    public String getPharmacyBillHeaderWithFallback(String specificKey) {
        String specificHeader = getLongTextValueByKey(specificKey);
        if (specificHeader != null && !specificHeader.trim().isEmpty()) {
            return specificHeader;
        }
        return getLongTextValueByKey("Pharmacy Common Bill Header");
    }

    public String getPharmacyTransferBillHeaderWithFallback(String specificKey) {
        String specificHeader = getLongTextValueByKey(specificKey);
        if (specificHeader != null && !specificHeader.trim().isEmpty()) {
            return specificHeader;
        }
        return getLongTextValueByKey("Pharmacy Transfer Request Receipt Header");
    }

    public String getPharmacyBillFooterWithFallback(String specificKey) {
        String specificFooter = getLongTextValueByKey(specificKey);
        if (specificFooter != null && !specificFooter.trim().isEmpty()) {
            return specificFooter;
        }
        return getLongTextValueByKey("Pharmacy Common Bill Footer");
    }

    public void setLongTextValueByKey(String key, String value) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.LONG_TEXT) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.LONG_TEXT, "");
        }
        String sanitized = Jsoup.clean(value, Safelist.basic());
        option.setOptionValue(sanitized);
        optionFacade.edit(option);
        loadApplicationOptions();
    }

    public String getShortTextValueByKey(String key) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.SHORT_TEXT) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.SHORT_TEXT, "");
        }
        return option.getOptionValue();
    }

    public String getShortTextValueByKey(String key, String defaultValue) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.SHORT_TEXT) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.SHORT_TEXT, defaultValue);
        }
        return option.getOptionValue();
    }

    /**
     * Read-only variant of {@link #getShortTextValueByKey(String, String)} —
     * the text-value sibling of {@link #getBooleanValueByKeyReadOnly(String, boolean)}:
     * returns {@code defaultValue} without persisting a new ConfigOption row
     * when the key does not yet exist. Use this for {@code rendered="..."}/
     * output-value reads that must not silently create configuration rows
     * just because a page was viewed.
     */
    public String getShortTextValueByKeyReadOnly(String key, String defaultValue) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.SHORT_TEXT) {
            return defaultValue;
        }
        return option.getOptionValue();
    }

    /**
     * Read-only variant of {@link #getLongTextValueByKey(String, String)} —
     * returns {@code defaultValue} without persisting a new ConfigOption row
     * when the key does not yet exist.
     */
    public String getLongTextValueByKeyReadOnly(String key, String defaultValue) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.LONG_TEXT) {
            return defaultValue;
        }
        return option.getOptionValue();
    }

    public String getInwardChargeTypeLabel(InwardChargeType type) {
        String key = "Inward Charge Type Label - " + type.name();
        String custom = getShortTextValueByKey(key, "");
        if (custom == null || custom.trim().isEmpty()) {
            return type.getLabel();
        }
        return custom;
    }

    /**
     * Display name for an inward charge type <b>on the Final Bill print only</b>.
     * <p>
     * Two naming mechanisms exist side by side:
     * <ul>
     * <li>legacy — {@code "Inward Charge Type - Name For <default label>"},
     * loaded onto the enum's mutable {@code name} field at login by
     * {@code SessionController#init()}. This is what the Final Bill has always
     * printed, via {@code #{bip.inwardChargeType.name}}.</li>
     * <li>current — {@code "Inward Charge Type Label - <EnumName>"}, read by
     * {@link #getInwardChargeTypeLabel(InwardChargeType)} and used by the
     * interim bill, the charge-type breakdown/detail reports, the invoice
     * journal and the config API.</li>
     * </ul>
     * The bundled Final Bill row builder resolved labels through the current
     * key, so switching on "Inward Final Bill - Bundle Grouped Charge Types"
     * silently renamed rows: COOP has 22 legacy names ("Resident Medical
     * Officer Charges", "Radiology &amp; Imaging", "Theatre Surgical
     * Consumables &amp; Drugs" …) and would have lost all of them just by
     * enabling bundling.
     * <p>
     * Legacy therefore wins here, so enabling bundling changes only how rows
     * are <em>grouped</em>, never what they are <em>called</em>. This resolver
     * is deliberately separate from
     * {@link #getInwardChargeTypeLabel(InwardChargeType)} so nothing outside
     * the Final Bill changes.
     * <p>
     * The legacy read is read-only: {@code SessionController#init()} already
     * creates all of those rows at login, so this never needs to create one —
     * and must not create a full set from a session-less context.
     */
    public String getInwardChargeTypeFinalBillLabel(InwardChargeType type) {
        String legacy = getLongTextValueByKeyReadOnly(
                "Inward Charge Type - Name For " + type.getLabel(), "");
        if (legacy != null && !legacy.trim().isEmpty()) {
            return legacy;
        }
        String custom = getShortTextValueByKeyReadOnly(
                "Inward Charge Type Label - " + type.name(), "");
        if (custom != null && !custom.trim().isEmpty()) {
            return custom;
        }
        return type.getLabel();
    }

    /**
     * Charge type label for the final and interim bills when
     * "Inward Final and Interim Bill - Use Configured Charge Type Order and
     * Labels" is on: the "Inward Charge Type Label - X" value when set, then
     * the old "Inward Charge Type - Name For X" value when set, else
     * {@code fallback}. The caller passes what the same surface shows with the
     * option off, so a type with neither value looks the same as with the
     * option off. Read-only: creates no row. Does not change
     * {@link #getInwardChargeTypeLabel} or {@link #getInwardChargeTypeFinalBillLabel}.
     */
    public String getInwardChargeTypeConfiguredLabel(InwardChargeType type, String fallback) {
        return com.divudi.core.data.inward.InwardChargeTypeDisplay.resolveLabel(
                getShortTextValueByKeyReadOnly("Inward Charge Type Label - " + type.name(), ""),
                getLongTextValueByKeyReadOnly("Inward Charge Type - Name For " + type.getLabel(), ""),
                fallback);
    }

    /**
     * The saved Final Bill Order of a charge type, or null when no order row
     * exists. Read-only: creates no row (unlike
     * {@link #getInwardChargeTypeFinalBillOrder}).
     */
    public Integer getInwardChargeTypeFinalBillOrderIfSet(InwardChargeType type) {
        ConfigOption option = getApplicationOption("Inward Charge Type Final Bill Order - " + type.name());
        if (option == null || option.getValueType() != OptionValueType.INTEGER) {
            return null;
        }
        try {
            return Integer.valueOf(option.getOptionValue());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public void saveInwardChargeTypeLabel(InwardChargeType type, String customLabel) {
        String key = "Inward Charge Type Label - " + type.name();
        saveShortTextOption(key, customLabel == null ? "" : customLabel.trim());
    }

    public int getInwardChargeTypeReportOrder(InwardChargeType type) {
        String key = "Inward Charge Type Report Order - " + type.name();
        Integer v = getIntegerValueByKey(key, (type.ordinal() + 1) * 10);
        return v == null ? (type.ordinal() + 1) * 10 : v;
    }

    public void saveInwardChargeTypeReportOrder(InwardChargeType type, int order) {
        setIntegerValueByKey("Inward Charge Type Report Order - " + type.name(), order);
    }

    public int getInwardChargeTypeFinalBillOrder(InwardChargeType type) {
        String key = "Inward Charge Type Final Bill Order - " + type.name();
        Integer v = getIntegerValueByKey(key, (type.ordinal() + 1) * 10);
        return v == null ? (type.ordinal() + 1) * 10 : v;
    }

    public void saveInwardChargeTypeFinalBillOrder(InwardChargeType type, int order) {
        setIntegerValueByKey("Inward Charge Type Final Bill Order - " + type.name(), order);
    }

    /**
     * Free-text grouping key for the "Bundled Custom 1" Final Bill print
     * format: charge types sharing the same non-blank group text print as
     * one summed line (see BhtSummeryController#buildBundledRows). Default
     * empty — every charge type prints on its own line until an admin sets
     * this, so no hospital is affected until it opts in.
     */
    public String getInwardChargeTypeFinalBillGroup(InwardChargeType type) {
        String key = "Inward Charge Type Final Bill Group - " + type.name();
        return getShortTextValueByKey(key, "");
    }

    public void saveInwardChargeTypeFinalBillGroup(InwardChargeType type, String group) {
        String key = "Inward Charge Type Final Bill Group - " + type.name();
        saveShortTextOption(key, group == null ? "" : group.trim());
    }

    /**
     * Key holding the VAT rate (percent) for one inward charge type (issue
     * #17491). Uses the enum {@code name()}, not the label, because labels can
     * be renamed. Default 0 = no VAT.
     */
    public static String inwardVatPercentageKey(InwardChargeType type) {
        return "Inward VAT Percentage - " + type.name();
    }

    /**
     * VAT rate (percent) for one inward charge type; 0 when the key was never
     * set. Read-only: never creates the ConfigOption row, so bill calculation
     * writes nothing. A malformed or negative stored value counts as 0.
     */
    public double getInwardVatPercentage(InwardChargeType type) {
        if (type == null || type == InwardChargeType.ComputedVAT) {
            return 0.0;
        }
        ConfigOption option = getApplicationOption(inwardVatPercentageKey(type));
        if (option == null || option.getValueType() != OptionValueType.DOUBLE) {
            return 0.0;
        }
        try {
            double rate = Double.parseDouble(option.getOptionValue());
            return isValidInwardVatPercentage(rate) && rate > 0 ? rate : 0.0;
        } catch (NumberFormatException | NullPointerException e) {
            return 0.0;
        }
    }

    /** A usable VAT rate is a finite number from 0 to 100 (percent). */
    public static boolean isValidInwardVatPercentage(double rate) {
        return Double.isFinite(rate) && rate >= 0 && rate <= 100;
    }

    public void saveInwardVatPercentage(InwardChargeType type, double percentage) {
        if (type == null || type == InwardChargeType.ComputedVAT || !isValidInwardVatPercentage(percentage)) {
            return;
        }
        setDoubleValueByKey(inwardVatPercentageKey(type), percentage > 0 ? percentage : 0.0);
    }

    /**
     * Key holding the "discountable" flag of one inward charge type (issue
     * #26527). Uses the enum {@code name()}, not the label. Default true.
     */
    public static String inwardChargeTypeDiscountableKey(InwardChargeType type) {
        return "Inward Charge Type Discountable - " + type.name();
    }

    /**
     * True when the bill-level discount of the final bill may fall on this
     * charge type. Read-only: never creates the ConfigOption row. A type with
     * no key (or a non-boolean row) is discountable, so nothing changes until an
     * admin unticks a type. The computed VAT row is never discounted.
     */
    public boolean isInwardChargeTypeDiscountable(InwardChargeType type) {
        if (type == null || type == InwardChargeType.ComputedVAT) {
            return false;
        }
        return getBooleanValueByKeyReadOnly(inwardChargeTypeDiscountableKey(type), true);
    }

    /** Saves the flag; a type that is still on the default and stays discountable writes no row. */
    public void saveInwardChargeTypeDiscountable(InwardChargeType type, boolean discountable) {
        if (type == null || type == InwardChargeType.ComputedVAT) {
            return;
        }
        if (isInwardChargeTypeDiscountable(type) == discountable) {
            return;
        }
        setBooleanValueByKey(inwardChargeTypeDiscountableKey(type), discountable);
    }

    public String getColorValueByKey(String key) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.COLOR) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.COLOR, "");
        }
        return option.getOptionValue();
    }

    public String getColorValueByKey(String key, String defaultColorHashCode) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.COLOR) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.COLOR, defaultColorHashCode);
        }
        return option.getOptionValue();
    }

    public String getEnumValueByKey(String key) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.ENUM) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.ENUM, "");
        }
        return option.getOptionValue();
    }

    public Long getLongValueByKey(String key) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.LONG) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.LONG, "0");
        }

        try {
            // Attempt to convert the option's value to a Long
            return Long.parseLong(option.getOptionValue());
        } catch (NumberFormatException e) {
// Log or handle the case where the value cannot be parsed into a Long
            return null;
        }
    }

    public Long getLongValueByKey(String key, Long defaultValue) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.LONG) {
            String dv = defaultValue != null ? "" + defaultValue : "0";
            option = createApplicationOptionIfAbsent(key, OptionValueType.LONG, dv);
        }
        try {
            return Long.parseLong(option.getOptionValue());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Read-only: never creates a row. Used on paths an anonymous request can
     * reach. Returns null when the option is missing, not a LONG, or unparsable.
     */
    public Long getLongValueByKeyReadOnly(String key) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.LONG) {
            return null;
        }
        try {
            return Long.parseLong(option.getOptionValue());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public void setLongValueByKey(String key, Long value) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.LONG) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.LONG, "" + value);
        }
        option.setOptionValue("" + value);
        optionFacade.edit(option);
        loadApplicationOptions();
    }

    public List<String> getListOfCustomOptions(String optionName) {
        // Fetch the string that contains options separated by line breaks
        String listOfOptionSeperatedByLineBreaks = getLongTextValueByKey("Custom option values for " + optionName);
        // Check if the string is not null or empty before processing
        if (listOfOptionSeperatedByLineBreaks == null || listOfOptionSeperatedByLineBreaks.isEmpty()) {
            return Collections.emptyList(); // Return an empty list if there's nothing to process
        }
        // Split the string by any standard line break sequence and convert to a list
        List<String> listOfCustomOptions = Arrays.stream(listOfOptionSeperatedByLineBreaks.split("\\r?\\n|\\r"))
                .map(String::trim) // Trim leading and trailing whitespaces
                .filter(s -> !s.isEmpty()) // Filter out any empty strings
                .collect(Collectors.toList());
        return listOfCustomOptions;
    }

    public Boolean getBooleanValueByKey(String key) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.BOOLEAN) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.BOOLEAN, "false");
        }
        return Boolean.parseBoolean(option.getOptionValue());
    }

    public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.BOOLEAN) {
            String dv = defaultValue ? "true" : "false";
            option = createApplicationOptionIfAbsent(key, OptionValueType.BOOLEAN, dv);
        }
        return Boolean.parseBoolean(option.getOptionValue());
    }

    /**
     * Key of the option that makes a hospital treat assisting (non-Consultant)
     * professional fees as ordinary professional charges.
     */
    public static final String PROFESSIONAL_AND_ASSISTING_FEES_MERGED
            = "Professional Fee and Assisting Fees are shown as one charge type on the final bill.";

    /**
     * True when professional and assisting fees are a single professional
     * charge for this hospital, i.e. {@code InwardChargeType.DoctorAndNurses}
     * should not appear anywhere — not as a bill row, a report column, or a
     * selectable charge type.
     *
     * <p>Read-only on purpose: this is consulted from {@code rendered="..."}
     * gates and from charge-type list building, neither of which should create
     * a ConfigOption row just because a page was viewed.
     */
    public boolean isProfessionalAndAssistingFeesMerged() {
        return getBooleanValueByKeyReadOnly(PROFESSIONAL_AND_ASSISTING_FEES_MERGED, false);
    }

    /**
     * Key that lets an inward professional fee be marked "Collected by Doctor" when it is added.
     * It controls only the marking of NEW fees. A marked fee is not payable by the hospital: it is
     * left out of the patient's bill total, due and claimable amount and out of the doctor payment
     * due lists, and is printed on patient bills only as the note "Fees Collected by the Doctor".
     * The fee is not recorded as paid (paidValue and settleValue stay 0). Turning the key off
     * later does not change fees already marked. Default false.
     */
    public static final String INWARD_PROFESSIONAL_FEE_ALLOW_FEE_COLLECTED_BY_DOCTOR
            = "Inward Professional Fee - Allow Fee Collected By Doctor";

    public boolean isInwardProfessionalFeeCollectedByDoctorAllowed() {
        return getBooleanValueByKeyReadOnly(INWARD_PROFESSIONAL_FEE_ALLOW_FEE_COLLECTED_BY_DOCTOR, false);
    }

    /**
     * Key that lets a doctor (staff) fee be marked "Collected by Doctor" on the OPD billing page.
     * It controls only the marking of NEW fees. A marked fee is left out of the bill net total
     * and the amount paid at the cashier, is not payable by the hospital (left out of the doctor
     * payment due lists) and the printed bill labels the fee under its item with the doctor's name
     * and "Collected by the Doctor", with no amount. Turning the key off later does not change fees already marked. Default false.
     */
    public static final String OPD_BILLING_ALLOW_FEE_COLLECTED_BY_DOCTOR
            = "OPD Billing - Allow Fee Collected By Doctor";

    public boolean isOpdFeeCollectedByDoctorAllowed() {
        return getBooleanValueByKeyReadOnly(OPD_BILLING_ALLOW_FEE_COLLECTED_BY_DOCTOR, false);
    }

    /**
     * Read-only variant of {@link #getBooleanValueByKey(String, boolean)} —
     * returns {@code defaultValue} without persisting a new ConfigOption row
     * when the key does not yet exist. Use this for {@code rendered="..."}
     * gates and other pure reads that must not silently create configuration
     * rows just because a page was viewed; reserve the mutating
     * {@code getBooleanValueByKey} for paths that are meant to seed a
     * default the first time a key is consulted (e.g. an explicit save).
     */
    public boolean getBooleanValueByKeyReadOnly(String key, boolean defaultValue) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.BOOLEAN) {
            return defaultValue;
        }
        return Boolean.parseBoolean(option.getOptionValue());
    }

    public void setBooleanValueByKey(String key, boolean value) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.BOOLEAN) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.BOOLEAN, Boolean.toString(value));
        }
        option.setOptionValue(Boolean.toString(value));
        optionFacade.edit(option);
        loadApplicationOptions();
    }

    /**
     * Retrieves a department-scoped boolean preference (OptionScope.DEPARTMENT).
     * Falls back to the application-scoped value when department is null.
     * Creates the department-scoped ConfigOption (with defaultValue) if absent.
     *
     * @param key the preference key (e.g. "Pharmacy - Allow Issue to Same Department")
     * @param dept the department the preference is scoped to
     * @param defaultValue the value to persist if the option does not exist yet
     * @return the current boolean value of the department-scoped preference
     */
    public Boolean getBooleanValueByKeyForDepartment(String key, Department dept, boolean defaultValue) {
        if (dept == null) {
            return getBooleanValueByKey(key, defaultValue);
        }
        ConfigOption option = findActiveOption(key, OptionScope.DEPARTMENT, null, dept, null);
        if (option == null || option.getValueType() != OptionValueType.BOOLEAN) {
            option = optionFacade.createOptionIfNotExists(key, OptionScope.DEPARTMENT, null, dept, null,
                    OptionValueType.BOOLEAN, Boolean.toString(defaultValue));
        }
        return Boolean.parseBoolean(option.getOptionValue());
    }

    /**
     * Persists a department-scoped boolean preference (OptionScope.DEPARTMENT),
     * creating the ConfigOption if it does not already exist. Falls back to the
     * application-scoped setter when department is null.
     *
     * @param key the preference key
     * @param dept the department the preference is scoped to
     * @param value the value to persist
     */
    public void setBooleanValueByKeyForDepartment(String key, Department dept, boolean value) {
        if (dept == null) {
            setBooleanValueByKey(key, value);
            return;
        }
        ConfigOption option = findActiveOptionWithLock(key, OptionScope.DEPARTMENT, null, dept, null);
        if (option == null) {
            option = optionFacade.createOptionIfNotExists(key, OptionScope.DEPARTMENT, null, dept, null,
                    OptionValueType.BOOLEAN, Boolean.toString(value));
        }
        option.setValueType(OptionValueType.BOOLEAN);
        option.setOptionValue(Boolean.toString(value));
        optionFacade.edit(option);
    }

    /**
     * Retrieves a department-scoped long-text preference (OptionScope.DEPARTMENT).
     * Falls back to the application-scoped value when department is null.
     * Creates the department-scoped ConfigOption (with defaultValue) if absent.
     *
     * @param key the preference key
     * @param dept the department the preference is scoped to
     * @param defaultValue the value to persist if the option does not exist yet
     * @return the current text value of the department-scoped preference
     */
    public String getLongTextValueByKeyForDepartment(String key, Department dept, String defaultValue) {
        if (dept == null) {
            return getLongTextValueByKey(key, defaultValue);
        }
        ConfigOption option = findActiveOption(key, OptionScope.DEPARTMENT, null, dept, null);
        if (option == null || option.getValueType() != OptionValueType.LONG_TEXT) {
            option = optionFacade.createOptionIfNotExists(key, OptionScope.DEPARTMENT, null, dept, null,
                    OptionValueType.LONG_TEXT, defaultValue);
        }
        return option.getOptionValue();
    }

    /**
     * Persists a department-scoped long-text preference (OptionScope.DEPARTMENT),
     * creating the ConfigOption if it does not already exist. Falls back to the
     * application-scoped setter when department is null.
     *
     * @param key the preference key
     * @param dept the department the preference is scoped to
     * @param value the value to persist
     */
    public void setLongTextValueByKeyForDepartment(String key, Department dept, String value) {
        String sanitized = Jsoup.clean(value, Safelist.basic());
        if (dept == null) {
            setLongTextValueByKey(key, value);
            return;
        }
        ConfigOption option = findActiveOptionWithLock(key, OptionScope.DEPARTMENT, null, dept, null);
        if (option == null) {
            option = optionFacade.createOptionIfNotExists(key, OptionScope.DEPARTMENT, null, dept, null,
                    OptionValueType.LONG_TEXT, sanitized);
        }
        option.setValueType(OptionValueType.LONG_TEXT);
        option.setOptionValue(sanitized);
        optionFacade.edit(option);
    }

    /**
     * Retrieves a department-scoped long preference (OptionScope.DEPARTMENT).
     * Falls back to the application-scoped value when department is null.
     * Creates the department-scoped ConfigOption (with defaultValue) if absent.
     *
     * @param key the preference key
     * @param dept the department the preference is scoped to
     * @param defaultValue the value to persist if the option does not exist yet
     * @return the current long value of the department-scoped preference
     */
    public Long getLongValueByKeyForDepartment(String key, Department dept, Long defaultValue) {
        if (dept == null) {
            return getLongValueByKey(key, defaultValue);
        }
        ConfigOption option = findActiveOption(key, OptionScope.DEPARTMENT, null, dept, null);
        if (option == null || option.getValueType() != OptionValueType.LONG) {
            String dv = defaultValue != null ? "" + defaultValue : "0";
            option = optionFacade.createOptionIfNotExists(key, OptionScope.DEPARTMENT, null, dept, null,
                    OptionValueType.LONG, dv);
        }
        try {
            return Long.parseLong(option.getOptionValue());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    /**
     * Persists a department-scoped long preference (OptionScope.DEPARTMENT),
     * creating the ConfigOption if it does not already exist. Falls back to the
     * application-scoped setter when department is null.
     *
     * @param key the preference key
     * @param dept the department the preference is scoped to
     * @param value the value to persist
     */
    public void setLongValueByKeyForDepartment(String key, Department dept, Long value) {
        if (dept == null) {
            setLongValueByKey(key, value);
            return;
        }
        ConfigOption option = findActiveOptionWithLock(key, OptionScope.DEPARTMENT, null, dept, null);
        if (option == null) {
            option = optionFacade.createOptionIfNotExists(key, OptionScope.DEPARTMENT, null, dept, null,
                    OptionValueType.LONG, "" + value);
        }
        option.setValueType(OptionValueType.LONG);
        option.setOptionValue("" + value);
        optionFacade.edit(option);
    }

    public boolean isPreventPasswordReuse() {
        return getBooleanValueByKey("prevent_password_reuse", false);
    }

    public void setPreventPasswordReuse(boolean value) {
        setBooleanValueByKey("prevent_password_reuse", value);
    }

    public ConfigOption getPreventPasswordReuseOption() {
        return getApplicationOption("prevent_password_reuse");
    }

    public int getPasswordHistoryLimit() {
        return getIntegerValueByKey("password_history_limit", 5);
    }

    public boolean isAuthenticatorAppTwoFactorLoginEnabled() {
        return getBooleanValueByKey("Enable authenticator app two-factor login", false);
    }

    public boolean isAuthenticatorAppTwoFactorLoginRequiredForAllUsers() {
        return getBooleanValueByKey("Require authenticator app two-factor login for all users", false);
    }

    /**
     * Whether two-factor login protects this account one by one: the
     * service-login rule used by machine-to-machine logins (lab analysers,
     * middleware, channelling API), which cannot ask for a code. A user who
     * is linked, flagged as required, or allowed SMS codes is refused. The
     * "for all users" switch is not applied, so unflagged service accounts
     * keep working, unless the separate key
     * "Refuse API logins of accounts not ticked as Service account while two-factor login is required for all users"
     * is on: then, while the "for all users" switch is on, only accounts
     * ticked as service accounts are accepted.
     */
    public boolean doesTwoFactorApplyToServiceLogin(WebUser u) {
        if (u == null || !isAuthenticatorAppTwoFactorLoginEnabled()) {
            return false;
        }
        if (isServiceLoginRestrictedToServiceAccounts() && !u.isServiceAccount()) {
            return true;
        }
        return u.isTwoFactorRequired()
                || u.isTwoFactorEnrolled()
                || (isTwoFactorSmsLoginEnabled() && u.isTwoFactorSmsAllowed());
    }

    /**
     * True when machine logins must come from accounts ticked as Service
     * account: the "for all users" switch is on and the new refusal key
     * (default false) is on.
     */
    public boolean isServiceLoginRestrictedToServiceAccounts() {
        return isAuthenticatorAppTwoFactorLoginRequiredForAllUsers()
                && getBooleanValueByKeyReadOnly(SERVICE_LOGIN_ONLY_SERVICE_ACCOUNTS_KEY, false);
    }

    public static final String SERVICE_LOGIN_ONLY_SERVICE_ACCOUNTS_KEY
            = "Refuse API logins of accounts not ticked as Service account while two-factor login is required for all users";

    // Set-up window (see TwoFactorAuthController): the system records when each 2FA switch was turned on
    public static final String TWO_FACTOR_MASTER_KEY = "Enable authenticator app two-factor login";
    public static final String TWO_FACTOR_ALL_USERS_KEY = "Require authenticator app two-factor login for all users";
    private static final String TWO_FACTOR_MASTER_ON_AT_KEY = "Two-factor login master switch turned on at (set by the system)";
    private static final String TWO_FACTOR_ALL_USERS_ON_AT_KEY = "Two-factor all-users switch turned on at (set by the system)";

    /**
     * Called by the Application Options page after a value is saved: when one
     * of the two switches changed, records the time it was turned on (0 when
     * turned off). A set-up window for a user starts no earlier than this.
     */
    public void recordTwoFactorSwitchChange(String key, boolean wasOn, boolean isOn) {
        if (wasOn == isOn) {
            return;
        }
        String timeKey;
        if (TWO_FACTOR_MASTER_KEY.equals(key)) {
            timeKey = TWO_FACTOR_MASTER_ON_AT_KEY;
        } else if (TWO_FACTOR_ALL_USERS_KEY.equals(key)) {
            timeKey = TWO_FACTOR_ALL_USERS_ON_AT_KEY;
        } else {
            return;
        }
        setLongValueByKey(timeKey, isOn ? System.currentTimeMillis() : 0L);
    }

    /**
     * The later of the times the master switch and the all-users switch were
     * last turned on; null when neither time was recorded.
     */
    public Date getTwoFactorSwitchesOnAt() {
        long a = onAtOf(TWO_FACTOR_MASTER_ON_AT_KEY, isAuthenticatorAppTwoFactorLoginEnabled());
        long b = onAtOf(TWO_FACTOR_ALL_USERS_ON_AT_KEY, isAuthenticatorAppTwoFactorLoginRequiredForAllUsers());
        long t = Math.max(a, b);
        return t > 0 ? new Date(t) : null;
    }

    /**
     * The recorded time a switch was turned on. A switch that is on but has
     * no recorded time (it was on before times were kept, or the write after
     * a save failed) gets the current time recorded here, so a covered user
     * always has a 24-hour set-up period from the first check.
     */
    private long onAtOf(String timeKey, boolean switchIsOn) {
        if (!switchIsOn) {
            // A switch that is off has no activation time, whatever is stored
            return 0L;
        }
        Long v = getLongValueByKey(timeKey, 0L);
        long t = v == null ? 0L : v;
        if (t <= 0) {
            t = System.currentTimeMillis();
            // Written only while the stored time is still unset, so a concurrent change is never overwritten
            Map<String, Object> p = new HashMap<>();
            p.put("k", timeKey);
            p.put("v", Long.toString(t));
            int done = optionFacade.updateByJpql("update ConfigOption o set o.optionValue=:v"
                    + " where o.optionKey=:k and o.retired=false and (o.optionValue='0' or o.optionValue is null)", p);
            loadApplicationOptions();
            if (done != 1) {
                Long again = getLongValueByKey(timeKey, 0L);
                t = again == null ? 0L : again;
            }
        }
        return t;
    }

    public String getAuthenticatorAppIssuerName() {
        return getShortTextValueByKey("Authenticator app issuer name", "HMIS");
    }

    // SMS code as the other two-factor login option (TwoFactorSmsController / OtpService)
    public boolean isTwoFactorSmsLoginEnabled() {
        return getBooleanValueByKey("Allow SMS code as an alternative to the authenticator app at login", false);
    }

    public int getTwoFactorSmsValiditySeconds() {
        return Math.max(30, integerOrDefault(getIntegerValueByKey("Two-factor SMS code - validity seconds", 120), 120));
    }

    public int getTwoFactorSmsResendCooldownSeconds() {
        return Math.max(0, integerOrDefault(getIntegerValueByKey("Two-factor SMS code - resend cooldown seconds", 60), 60));
    }

    public int getTwoFactorSmsMaxCodesPerUserPerHour() {
        return Math.max(1, integerOrDefault(getIntegerValueByKey("Two-factor SMS code - max codes per user per hour", 5), 5));
    }

    public int getTwoFactorSmsMaxPerHourForAllUsers() {
        return Math.max(1, integerOrDefault(getIntegerValueByKey("Two-factor SMS code - max SMS per hour for all users", 200), 200));
    }

    // A cleared or non-numeric option value comes back as null; use the default instead of unboxing it
    private static int integerOrDefault(Integer value, int defaultValue) {
        return value == null ? defaultValue : value;
    }

    public String getTwoFactorSmsAllowedCountryCodes() {
        return getShortTextValueByKey("Two-factor SMS code - allowed country codes", "+94");
    }

    public String getTwoFactorSmsMessageTemplate() {
        String t = getLongTextValueByKey("Two-factor SMS code - message template",
                "{code} is your {app_name} login code. Valid for {minutes} minutes. Do not share this code with anyone. Our staff will never ask for it.");
        if (t == null || !t.contains("{code}")) {
            return "{code} is your {app_name} login code. Valid for {minutes} minutes. Do not share this code with anyone.";
        }
        return t;
    }

    public void setIntegerValueByKey(String key, int value) {
        ConfigOption option = getApplicationOption(key);
        if (option == null || option.getValueType() != OptionValueType.INTEGER) {
            option = createApplicationOptionIfAbsent(key, OptionValueType.INTEGER, Integer.toString(value));
        }
        option.setOptionValue(Integer.toString(value));
        optionFacade.edit(option);
        loadApplicationOptions();
    }

    public void setPasswordHistoryLimit(int value) {
        setIntegerValueByKey("password_history_limit", value);
    }

    public ConfigOption getPasswordHistoryLimitOption() {
        return getApplicationOption("password_history_limit");
    }

    public List<ConfigOption> getAllOptions(Object entity) {
        String jpql = "SELECT o FROM ConfigOption o WHERE o.retired = false"; // Assuming there's a 'retired' field.
        Map<String, Object> params = new HashMap<>();

        if (entity == null) {
            // Fetch options that are not associated with any specific department, institution, or user.
            jpql += " AND o.department IS NULL AND o.institution IS NULL AND o.webUser IS NULL";
        } else if (entity instanceof Department) {
            jpql += " AND o.department = :entity";
            params.put("entity", entity);
        } else if (entity instanceof Institution) {
            jpql += " AND o.institution = :entity";
            params.put("entity", entity);
        } else if (entity instanceof WebUser) {
            jpql += " AND o.webUser = :entity";
            params.put("entity", entity);
        } else {
            // This could be adjusted if there are more entity types to consider or removed if all types are accounted for.
            throw new IllegalArgumentException("Unsupported entity type provided.");
        }

        return optionFacade.findByJpql(jpql, params);
    }

    public List<ConfigOption> getApplicationOptions() {
        return getAllOptions(null);
    }

    private <T> T convertOptionValue(ConfigOption option, Class<T> type) {
        String value = option.getOptionValue();
        OptionValueType valueType = option.getValueType();

        try {
            switch (valueType) {
                case LONG_TEXT:
                case SHORT_TEXT:
                    if (String.class.equals(type)) {
                        return type.cast(value);
                    }
                    break; // Could add more specific handling for text types if needed
                case BOOLEAN:
                    if (Boolean.class.equals(type) || boolean.class.equals(type)) {
                        return type.cast(Boolean.valueOf(value));
                    }
                    break;
                case LONG:
                    if (Long.class.equals(type) || long.class.equals(type)) {
                        return type.cast(Long.valueOf(value));
                    }
                    break;
                case DOUBLE:
                    if (Double.class.equals(type) || double.class.equals(type)) {
                        return type.cast(Double.valueOf(value));
                    }
                    break;
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Failed to convert value to the requested type.", e);
        }

        throw new IllegalArgumentException("Unsupported type conversion requested: " + type.getSimpleName() + " for value type " + valueType);
    }

    private void loadAiChatConfigurationDefaults() {
        getBooleanValueByKey("AI Chat - Enabled", true);
        getShortTextValueByKey("AI Chat - Claude API Key", "");
        getShortTextValueByKey("AI Chat - Claude Model", "claude-opus-4-6");
        getShortTextValueByKey("AI Chat - GitHub Branch", "development");
        getShortTextValueByKey("AI Chat - GitHub Token", "");
        getIntegerValueByKey("AI Chat - Max Tokens", 4096);
    }

    public List<ConfigOption> getOptions() {
        return options;
    }

    public void setOptions(List<ConfigOption> options) {
        this.options = options;
    }

    public void listApplicationOptions() {
        options = getApplicationOptions();
    }

    private void loadSapIntegrationConfigurationDefaults() {
        getBooleanValueByKey("SAP Integration - Enabled", false);
        getShortTextValueByKey("SAP Integration - Base URL", "");
        getShortTextValueByKey("SAP Integration - Token URL", "");
        getShortTextValueByKey("SAP Integration - Client ID", "");
        getShortTextValueByKey("SAP Integration - Client Secret", "");
        getShortTextValueByKey("SAP Integration - Material Code Field", "code");
        getShortTextValueByKey("SAP Integration - Inventory Last Sync", "");
        getShortTextValueByKey("SAP Integration - Inventory Sync From Days", "7");
        getShortTextValueByKey("SAP Integration - Company Code", "");
        getShortTextValueByKey("SAP Integration - AR Account", "");
        getShortTextValueByKey("SAP Integration - Revenue Account", "");
        getShortTextValueByKey("SAP Integration - Currency", "LKR");
    }

}
