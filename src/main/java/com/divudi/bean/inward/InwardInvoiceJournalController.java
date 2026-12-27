package com.divudi.bean.inward;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dto.InwardInvoiceJournalRowDto;
import com.divudi.core.data.inward.AdmissionStatus;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.EncounterCreditCompany;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.inward.AdmissionType;
import com.divudi.core.facade.EncounterCreditCompanyFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.service.inward.InwardBhtChargeAggregationService;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Comparator;
import java.util.Date;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;

/**
 * Controller for the Inpatient Invoice Journal report (Issue #19321).
 *
 * One row per PatientEncounter. Columns show charge totals broken down by
 * InwardChargeType, followed by deposit and credit settlement totals.
 *
 * Performance: charge totals are fetched in a single bulk JPQL GROUP BY query
 * for the entire result set, then pivoted in Java — avoiding N+1 per encounter.
 */
@Named
@SessionScoped
public class InwardInvoiceJournalController implements Serializable {

    // -------------------------------------------------------------------------
    // EJBs / CDI
    // -------------------------------------------------------------------------
    @EJB
    private PatientEncounterFacade patientEncounterFacade;
    @EJB
    private PaymentFacade paymentFacade;
    @EJB
    private EncounterCreditCompanyFacade encounterCreditCompanyFacade;
    @EJB
    private InwardBhtChargeAggregationService chargeAggregationService;
    @EJB
    private com.divudi.core.facade.BillFacade billFacade;
    @EJB
    private com.divudi.ejb.CreditBean creditBean;
    @Inject
    private InwardBeanController inwardBean;
    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;
    @EJB
    private com.divudi.service.inward.InwardProfessionalFeeClassificationService professionalFeeClassificationService;

    // -------------------------------------------------------------------------
    // Filter fields
    // -------------------------------------------------------------------------
    private Date fromDate = startOfCurrentMonth();
    // End of today, so bills settled later today are included (issue #25556).
    private Date toDate   = CommonFunctions.getEndOfDay();

    /** "admissionDate" or "dischargeDate" */
    private String dateBasis = "dischargeDate";

    private AdmissionStatus admissionStatus = AdmissionStatus.DISCHARGED_AND_FINAL_BILL_COMPLETED;
    private AdmissionType   admissionType;
    private PaymentMethod   paymentMethod;
    private Institution     institution;
    private Institution     site;
    private Department      department;

    // -------------------------------------------------------------------------
    // Report output
    // -------------------------------------------------------------------------
    private List<InwardInvoiceJournalRowDto> reportRows;

    /**
     * All InwardChargeType values — drives the dynamic columns in XHTML.
     * Columns where every row has 0 are hidden via rendered="#{...}".
     * Re-sorted by the admin-configurable Report Order at the top of
     * {@link #generateReport()}; the inline default here only covers the very
     * first page render, before the user searches (issue #23340).
     */
    private List<InwardChargeType> allChargeTypes = new ArrayList<>(Arrays.asList(InwardChargeType.values()));

    /**
     * Set of charge types that have at least one non-zero value in the current
     * result set. Used by XHTML to suppress empty columns.
     */
    private Set<InwardChargeType> activeChargeTypes = EnumSet.noneOf(InwardChargeType.class);

    /** Column totals keyed by InwardChargeType. */
    private Map<InwardChargeType, Double> columnTotals = new EnumMap<>(InwardChargeType.class);

    private double grandTotalGross;
    private double grandTotalDiscount;
    private double grandTotalServiceCharge;
    private double grandTotalChargeTypeDiscount;
    private double grandTotalBillLevelDiscount;
    private double grandTotalAdjustment;
    private boolean anyAdjustment;
    private double grandTotalCharges;
    private double grandTotalFinalPayment;
    private double grandTotalDeposit;
    private double grandTotalCreditCompanyDue;
    private double grandTotalCreditSettlement;
    private double grandTotalRefund;
    private double grandTotalPostFinalPayment;
    private boolean anyPostFinalPayment;

    // -------------------------------------------------------------------------
    // Main generate method
    // -------------------------------------------------------------------------

    public void generateReport() {
        // Recompute the column order from the admin-configurable Report Order
        // ConfigOption for each InwardChargeType (issue #23340). A stable
        // sort keeps ordinal order among types the admin has not reordered.
        allChargeTypes = professionalFeeClassificationService.visible(Arrays.asList(InwardChargeType.values()));
        allChargeTypes.sort(Comparator.comparingInt(configOptionApplicationController::getInwardChargeTypeReportOrder));

        reportRows               = new ArrayList<>();
        columnTotals             = new EnumMap<>(InwardChargeType.class);
        activeChargeTypes        = EnumSet.noneOf(InwardChargeType.class);
        grandTotalGross          = 0;
        grandTotalDiscount       = 0;
        grandTotalServiceCharge  = 0;
        grandTotalChargeTypeDiscount = 0;
        grandTotalBillLevelDiscount  = 0;
        grandTotalAdjustment = 0;
        anyAdjustment = false;
        grandTotalCharges        = 0;
        grandTotalFinalPayment   = 0;
        grandTotalDeposit        = 0;
        grandTotalCreditCompanyDue = 0;
        grandTotalCreditSettlement = 0;
        grandTotalRefund = 0;
        grandTotalPostFinalPayment = 0;
        anyPostFinalPayment = false;

        List<PatientEncounter> encounters = chargeAggregationService.fetchEncounters(buildEncounterFilter());
        if (encounters == null || encounters.isEmpty()) {
            return;
        }

        // --- bulk fetch gross charges per InwardChargeType for all encounters ---
        Map<Long, Map<InwardChargeType, Double>> chargeMap = chargeAggregationService.fetchChargesByEncounter(encounters);

        // --- bulk fetch discount / service-charge totals per encounter ---
        Map<Long, double[]> discountMarginMap = chargeAggregationService.fetchDiscountAndMarginByEncounter(encounters);

        // --- bulk fetch charge-type / bill-level discounts entered on the final bill ---
        Map<Long, double[]> finalBillDiscountMap = fetchFinalBillDiscountsByEncounter(encounters);

        // --- bulk fetch "Make a Payment" (final payment) totals for all encounters at once ---
        Map<Long, Double> finalPaymentMap = fetchFinalPaymentTotalsByEncounter(encounters);

        // --- bulk fetch genuine deposit totals for all encounters at once ---
        Map<Long, Double> depositMap = fetchDepositTotalsByEncounter(encounters);

        // --- bulk fetch credit company outstanding due totals ---
        Map<Long, Double> creditCompanyDueMap = fetchCreditCompanyDueByEncounter(encounters);

        // --- bulk fetch credit settlement totals ---
        Map<Long, double[]> creditMap = fetchCreditSettlementByEncounter(encounters);

        // --- bulk fetch post final bill payments and refunds (issue #27364) ---
        Map<Long, Double> postFinalPaymentMap = fetchPostFinalPaymentTotalsByEncounter(encounters);
        Map<Long, Double> refundMap = fetchRefundTotalsByEncounter(encounters);

        // --- bulk fetch credit company names (an encounter may have more than one) ---
        Map<Long, List<String>> creditCompanyNamesMap = fetchCreditCompanyNamesByEncounter(encounters);

        // --- build one row per encounter ---
        for (PatientEncounter enc : encounters) {
            InwardInvoiceJournalRowDto row = buildRow(enc, chargeMap, discountMarginMap, finalBillDiscountMap,
                    finalPaymentMap, depositMap, creditCompanyDueMap, creditMap, creditCompanyNamesMap);
            row.setPostFinalPayment(InwardInvoiceJournalRowDto.roundAsPrinted(
                    postFinalPaymentMap.getOrDefault(enc.getId(), 0.0)));
            row.setRefundTotal(refundMap.getOrDefault(enc.getId(), 0.0));
            reportRows.add(row);

            // accumulate column totals and active types
            for (InwardChargeType ct : allChargeTypes) {
                double v = row.getChargeForType(ct);
                if (v != 0) {
                    activeChargeTypes.add(ct);
                    columnTotals.merge(ct, v, Double::sum);
                }
            }
            grandTotalGross            += row.getGrossTotal();
            grandTotalDiscount         += row.getTotalDiscount();
            grandTotalServiceCharge    += row.getTotalServiceCharge();
            grandTotalChargeTypeDiscount += row.getChargeTypeDiscount();
            grandTotalBillLevelDiscount  += row.getBillLevelDiscount();
            grandTotalAdjustment += row.getAdjustment();
            anyAdjustment = anyAdjustment || row.getAdjustment() != 0;
            grandTotalCharges         += row.getGrandTotal();
            grandTotalFinalPayment     += row.getTotalFinalPayment();
            grandTotalDeposit          += row.getTotalDeposit();
            grandTotalCreditCompanyDue += row.getCreditCompanyDue();
            grandTotalCreditSettlement += row.getCreditSettlementTotal();
            grandTotalRefund += row.getRefundTotal();
            grandTotalPostFinalPayment += row.getPostFinalPayment();
            anyPostFinalPayment = anyPostFinalPayment
                    || InwardInvoiceJournalRowDto.roundAsPrinted(row.getPostFinalPayment()) != 0;
        }
    }

    private InwardBhtChargeAggregationService.EncounterFilter buildEncounterFilter() {
        InwardBhtChargeAggregationService.EncounterFilter filter =
                new InwardBhtChargeAggregationService.EncounterFilter();
        filter.setFromDate(fromDate);
        filter.setToDate(toDate);
        filter.setDateBasis(dateBasis);
        filter.setAdmissionStatus(admissionStatus);
        filter.setAdmissionType(admissionType);
        filter.setPaymentMethod(paymentMethod);
        filter.setInstitution(institution);
        filter.setSite(site);
        filter.setDepartment(department);
        return filter;
    }

    // -------------------------------------------------------------------------
    // Query helpers
    // -------------------------------------------------------------------------

    /**
     * Charge-type and bill-level discounts entered on the Final Bill page, read
     * from each encounter's current final bill (issue #24937).
     *
     * Since the three-level final bill discount (July 2026) these two are
     * stored only on the final bill: the bill-level discount in
     * {@code BillFinanceDetails.billDiscount}, the charge-type discounts in the
     * final bill's own {@code BillItem.chargeTypeDiscount} rows (see
     * {@code BhtSummeryController.writeDiscountBreakdownToFinanceDetails()} and
     * {@code saveBillItem()}). Neither reaches the service, issue or fee bills
     * that {@link InwardBhtChargeAggregationService} reads, so without this the
     * journal's Net Total stays above the final bill's.
     *
     * Older final bills have no {@code BillFinanceDetails}. They pushed
     * charge-type discounts down onto the fees, which the service already
     * reads, and copied them to {@code BillItem.discount}. Their
     * {@code Bill.discount} started as the sum of those amounts, and the old
     * Discount Amount box overwrote it without reaching the fees. So the
     * bill-level discount of an older final bill is {@code Bill.discount} less
     * its items' discounts, and nothing is counted twice (issue #24965).
     * With the option "Allow Final Bill Total Without Restrictions &amp; Price
     * Difference" the bill total is the sum of the adjusted values, while its
     * items keep the charges in grossValue, so the difference is the adjustment
     * typed on the final bill. It is zero when the option is off.
     * Returns Map&lt;encounterId, double[]{chargeTypeDiscount, billLevelDiscount, adjustment}&gt;.
     */
    private Map<Long, double[]> fetchFinalBillDiscountsByEncounter(List<PatientEncounter> encounters) {
        Map<Long, double[]> result = new HashMap<>();

        // Bound as ids, not entities: EclipseLink serialises the Bill objects
        // themselves into the SQL for "b in :bills" on a root variable, which
        // then matches nothing.
        List<Long> finalBillIds = new ArrayList<>();
        for (PatientEncounter enc : encounters) {
            if (enc.getFinalBill() != null && enc.getFinalBill().getId() != null) {
                finalBillIds.add(enc.getFinalBill().getId());
            }
        }
        if (finalBillIds.isEmpty()) {
            return result;
        }

        Map<String, Object> params = new HashMap<>();
        params.put("billIds", finalBillIds);

        String chargeTypeJpql = "select bi.bill.patientEncounter.id, sum(bi.chargeTypeDiscount)"
                + " from BillItem bi"
                + " where bi.retired = false"
                + " and bi.bill.id in :billIds"
                + " group by bi.bill.patientEncounter.id";
        List<Object[]> chargeTypeRows = billFacade.findObjectArrayByJpql(chargeTypeJpql, params, TemporalType.TIMESTAMP);
        if (chargeTypeRows != null) {
            for (Object[] r : chargeTypeRows) {
                if (r[1] != null) {
                    result.computeIfAbsent((Long) r[0], k -> new double[3])[0] = ((Number) r[1]).doubleValue();
                }
            }
        }

        String billLevelJpql = "select b.patientEncounter.id, bfd.billDiscount"
                + " from Bill b join b.billFinanceDetails bfd"
                + " where b.id in :billIds"
                + " and bfd.billDiscount is not null";
        List<Object[]> billLevelRows = billFacade.findObjectArrayByJpql(billLevelJpql, params, TemporalType.TIMESTAMP);
        if (billLevelRows != null) {
            for (Object[] r : billLevelRows) {
                result.computeIfAbsent((Long) r[0], k -> new double[3])[1] = ((Number) r[1]).doubleValue();
            }
        }

        String olderBillJpql = "select b.patientEncounter.id, b.discount, sum(bi.discount)"
                + " from BillItem bi join bi.bill b left join b.billFinanceDetails bfd"
                + " where bi.retired = false"
                + " and b.id in :billIds"
                + " and b.discount <> 0"
                + " and bfd.billDiscount is null"
                + " group by b.patientEncounter.id, b.discount";
        List<Object[]> olderBillRows = billFacade.findObjectArrayByJpql(olderBillJpql, params, TemporalType.TIMESTAMP);
        if (olderBillRows != null) {
            for (Object[] r : olderBillRows) {
                double itemDiscounts = r[2] == null ? 0 : ((Number) r[2]).doubleValue();
                double billLevelDiscount = ((Number) r[1]).doubleValue() - itemDiscounts;
                if (billLevelDiscount > 0.005) {
                    result.computeIfAbsent((Long) r[0], k -> new double[3])[1] = billLevelDiscount;
                }
            }
        }

        String adjustmentJpql = "select b.patientEncounter.id, b.total, sum(bi.grossValue)"
                + " from BillItem bi join bi.bill b"
                + " where bi.retired = false"
                + " and b.id in :billIds"
                + " group by b.patientEncounter.id, b.total";
        List<Object[]> adjustmentRows = billFacade.findObjectArrayByJpql(adjustmentJpql, params, TemporalType.TIMESTAMP);
        if (adjustmentRows != null) {
            for (Object[] r : adjustmentRows) {
                double itemGross = r[2] == null ? 0 : ((Number) r[2]).doubleValue();
                double adjustment = ((Number) r[1]).doubleValue() - itemGross;
                if (Math.abs(adjustment) > 0.005) {
                    result.computeIfAbsent((Long) r[0], k -> new double[3])[2] = adjustment;
                }
            }
        }
        return result;
    }

    /**
     * Single bulk query: sum of "Make a Payment" totals grouped by encounter.
     * Despite the BillTypeAtomic name (INWARD_PAYMENT) this is the final-payment
     * total, NOT a deposit — a naming bug from before issue #22804 split Payment
     * and Deposit into separate BillTypeAtomic families. See
     * {@link #fetchDepositTotalsByEncounter(List)} for the genuine deposit total.
     *
     * Matches the full INWARD_PAYMENT family — {@code INWARD_PAYMENT},
     * {@code INWARD_PAYMENT_CANCELLATION}, {@code INWARD_PAYMENT_REFUND} and
     * {@code INWARD_PAYMENT_REFUND_CANCELLATION} — and deliberately does NOT
     * filter on {@code bill.cancelled}: a cancellation sets
     * {@code cancelled=true} on the original but records the reversal as its
     * own Payment row under the CANCELLATION billTypeAtomic, while a refund
     * leaves the original bill untouched (only {@code refunded=true}) and
     * creates a brand-new RefundBill with its own billTypeAtomic and a
     * negative {@code netTotal}/{@code paidValue} (see
     * {@code InwardRefundController.saveBill()}). Filtering to a single
     * billTypeAtomic and/or excluding cancelled bills would leave a refunded
     * or cancelled payment at its full, un-deducted value. Including every
     * row and summing {@code p.paidValue} with its already-correct sign (no
     * {@code Math.abs()} here or in {@link #buildRow}) nets them out
     * correctly. Mirrors the same 4-type pattern already used for BHT reports
     * in {@code InwardReportControllerBht}. Issue #23539.
     * Returns Map< encounterId, totalFinalPayment >.
     */
    private Map<Long, Double> fetchFinalPaymentTotalsByEncounter(List<PatientEncounter> encounters) {
        Map<Long, Double> result = new HashMap<>();

        String jpql = "select p.bill.patientEncounter.id, sum(p.paidValue)"
                + " from Payment p"
                + " where p.retired = false"
                + " and p.bill.retired = false"
                + " and p.bill.billTypeAtomic in :btas"
                + " and p.bill.patientEncounter in :encs"
                + " group by p.bill.patientEncounter.id";

        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.add(BillTypeAtomic.INWARD_PAYMENT);
        btas.add(BillTypeAtomic.INWARD_PAYMENT_CANCELLATION);
        btas.add(BillTypeAtomic.INWARD_PAYMENT_REFUND);
        btas.add(BillTypeAtomic.INWARD_PAYMENT_REFUND_CANCELLATION);

        Map<String, Object> params = new HashMap<>();
        params.put("btas", btas);
        params.put("encs", encounters);

        List<Object[]> rows = patientEncounterFacade.findObjectArrayByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (rows != null) {
            for (Object[] r : rows) {
                Long   encId = (Long) r[0];
                double total = ((Number) r[1]).doubleValue();
                result.put(encId, total);
            }
        }
        return result;
    }

    /**
     * Single bulk query: sum of genuine deposit payments ("Make a Deposit",
     * BillTypeAtomic.INWARD_DEPOSIT) grouped by encounter. Added by issue
     * #23518 alongside {@link #fetchFinalPaymentTotalsByEncounter(List)} once
     * Payment and Deposit were confirmed to be separate BillTypeAtomic families.
     *
     * Matches the full INWARD_DEPOSIT family — {@code INWARD_DEPOSIT},
     * {@code INWARD_DEPOSIT_CANCELLATION}, {@code INWARD_DEPOSIT_REFUND} and
     * {@code INWARD_DEPOSIT_REFUND_CANCELLATION} — and deliberately does NOT
     * filter on {@code bill.cancelled}: a cancellation sets
     * {@code cancelled=true} on the original but records the reversal as its
     * own Payment row under the CANCELLATION billTypeAtomic, while a refund
     * leaves the original bill untouched (only {@code refunded=true}) and
     * creates a brand-new RefundBill with its own billTypeAtomic and a
     * negative {@code netTotal}/{@code paidValue} (see
     * {@code InwardRefundController.saveBill()}). Filtering to a single
     * billTypeAtomic and/or excluding cancelled bills would leave a refunded
     * or cancelled deposit at its full, un-deducted value. Including every
     * row and summing {@code p.paidValue} with its already-correct sign (no
     * {@code Math.abs()} here or in {@link #buildRow}) nets them out
     * correctly. Mirrors the same 4-type pattern already used for BHT reports
     * in {@code InwardReportControllerBht}. Issue #23539.
     * Returns Map< encounterId, totalDeposit >.
     */
    private Map<Long, Double> fetchDepositTotalsByEncounter(List<PatientEncounter> encounters) {
        Map<Long, Double> result = new HashMap<>();

        String jpql = "select p.bill.patientEncounter.id, sum(p.paidValue)"
                + " from Payment p"
                + " where p.retired = false"
                + " and p.bill.retired = false"
                + " and p.bill.billTypeAtomic in :btas"
                + " and p.bill.patientEncounter in :encs"
                + " group by p.bill.patientEncounter.id";

        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.add(BillTypeAtomic.INWARD_DEPOSIT);
        btas.add(BillTypeAtomic.INWARD_DEPOSIT_CANCELLATION);
        btas.add(BillTypeAtomic.INWARD_DEPOSIT_REFUND);
        btas.add(BillTypeAtomic.INWARD_DEPOSIT_REFUND_CANCELLATION);

        Map<String, Object> params = new HashMap<>();
        params.put("btas", btas);
        params.put("encs", encounters);

        List<Object[]> rows = patientEncounterFacade.findObjectArrayByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (rows != null) {
            for (Object[] r : rows) {
                Long   encId = (Long) r[0];
                double total = ((Number) r[1]).doubleValue();
                result.put(encId, total);
            }
        }
        return result;
    }

    /**
     * Net of the Post Final Bill payments of each encounter, with their
     * cancellations and refunds, each with its stored sign (issue #27364).
     */
    private Map<Long, Double> fetchPostFinalPaymentTotalsByEncounter(List<PatientEncounter> encounters) {
        return fetchPaymentSumsByEncounter(encounters, Arrays.asList(
                BillTypeAtomic.POST_FINAL_BILL_INWARD_PAYMENT,
                BillTypeAtomic.POST_FINAL_BILL_INWARD_PAYMENT_CANCELLATION,
                BillTypeAtomic.POST_FINAL_BILL_INWARD_PAYMENT_REFUND));
    }

    /**
     * Money refunded to each encounter, as a positive figure (issue #27364).
     * The refund payments are negative and a refund cancellation is positive,
     * so both are summed with their sign and the sum is negated. A test for
     * "refund bill not cancelled" would be wrong: a refund whose cancellation
     * was itself cancelled stays flagged as cancelled but still stands.
     * These rows are also inside the deposit, final payment and post final
     * payment totals, so this figure is for information only.
     */
    private Map<Long, Double> fetchRefundTotalsByEncounter(List<PatientEncounter> encounters) {
        Map<Long, Double> result = fetchPaymentSumsByEncounter(encounters, Arrays.asList(
                BillTypeAtomic.INWARD_PAYMENT_REFUND,
                BillTypeAtomic.INWARD_PAYMENT_REFUND_CANCELLATION,
                BillTypeAtomic.INWARD_DEPOSIT_REFUND,
                BillTypeAtomic.INWARD_DEPOSIT_REFUND_CANCELLATION,
                BillTypeAtomic.POST_FINAL_BILL_INWARD_PAYMENT_REFUND));
        // Rounding also turns a negated zero into 0.0, which does not print as "-0.00".
        result.replaceAll((encounterId, sum) -> InwardInvoiceJournalRowDto.roundAsPrinted(-sum));
        return result;
    }

    private Map<Long, Double> fetchPaymentSumsByEncounter(List<PatientEncounter> encounters, List<BillTypeAtomic> btas) {
        Map<Long, Double> result = new HashMap<>();

        List<Long> encounterIds = new ArrayList<>();
        for (PatientEncounter enc : encounters) {
            encounterIds.add(enc.getId());
        }

        String jpql = "select p.bill.patientEncounter.id, sum(p.paidValue)"
                + " from Payment p"
                + " where p.retired = false"
                + " and p.bill.retired = false"
                + " and p.bill.billTypeAtomic in :btas"
                + " and p.bill.patientEncounter.id in :encIds"
                + " group by p.bill.patientEncounter.id";

        Map<String, Object> params = new HashMap<>();
        params.put("btas", btas);
        params.put("encIds", encounterIds);

        List<Object[]> rows = paymentFacade.findObjectArrayByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (rows != null) {
            for (Object[] r : rows) {
                if (r[1] != null) {
                    result.put((Long) r[0], ((Number) r[1]).doubleValue());
                }
            }
        }
        return result;
    }

    /**
     * Single bulk query: outstanding amount still owed by credit company/companies
     * against their INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY "CC commitment"
     * bill(s), summed per encounter (an admission may have more than one
     * commitment bill for multi-company cases).
     *
     * Reuses the same due-calculation pattern as
     * {@code InwardReportController1.inwardCreditCompanyDebtors()} and
     * {@link com.divudi.ejb.CreditBean#getSettledAmountByCompany(com.divudi.core.entity.Bill)} —
     * see developer_docs/billing/inward-cc-settlement-tracking.md. The commitment
     * bill's patientEncounter field is set directly at creation time (see
     * {@code BhtSummeryController.saveCCBillForAllocation()}/{@code saveCCBill()}/
     * {@code saveCCBillByInstitution()}), so it can be queried without a
     * BillItem join.
     *
     * Returns Map< encounterId, totalDue >.
     */
    private Map<Long, Double> fetchCreditCompanyDueByEncounter(List<PatientEncounter> encounters) {
        Map<Long, Double> result = new HashMap<>();

        String jpql = "select b from Bill b left join b.referenceBill fb"
                + " where b.retired = false"
                + " and b.cancelled = false"
                + " and b.billTypeAtomic = :bta"
                + " and (fb is null or fb.confirmedFinalBill = true)"
                + " and b.patientEncounter in :encs";

        Map<String, Object> params = new HashMap<>();
        params.put("bta",  BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);
        params.put("encs", encounters);

        List<com.divudi.core.entity.Bill> bills = billFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (bills != null) {
            // What a company has paid is counted once per company per admission, over every
            // final bill version (#26163). This is right for commitments saved before the
            // change too: it reads the receipt items, not a stored figure that an older
            // final bill never recounted.
            Map<String, Double> paidByCompany = new HashMap<>();
            for (com.divudi.core.entity.Bill b : bills) {
                if (b.getPatientEncounter() == null) {
                    continue;
                }
                Long encId = b.getPatientEncounter().getId();
                result.merge(encId, b.getNetTotal(), Double::sum);
                if (b.getCreditCompany() == null) {
                    result.merge(encId, -creditBean.getSettledAmountByCompany(b), Double::sum);
                    continue;
                }
                String key = encId + ":" + b.getCreditCompany().getId();
                if (paidByCompany.containsKey(key)) {
                    continue;
                }
                double paid = inwardBean.fetchCompanyPaidAmount(b.getPatientEncounter(), b.getCreditCompany());
                paidByCompany.put(key, paid);
                result.merge(encId, -paid, Double::sum);
            }
        }
        return result;
    }

    /**
     * Single bulk query: credit settlement totals grouped by encounter.
     * Returns Map< encounterId, double[]{total} >.
     *
     * Groups/filters on bi.patientEncounter (the per-BillItem encounter link),
     * NOT bi.bill.patientEncounter — the credit settlement Bill created by
     * CashRecieveBillController.settleCreditForInwardCreditCompanyPaymentBills()
     * is never given a patientEncounter (it can span multiple BHTs); only each
     * BillItem carries its own patientEncounter. Filtering on bi.bill.patientEncounter
     * silently dropped every settlement row (bug #5).
     */
    private Map<Long, double[]> fetchCreditSettlementByEncounter(List<PatientEncounter> encounters) {
        Map<Long, double[]> result = new HashMap<>();

        String jpql = "select bi.patientEncounter.id, sum(bi.netValue)"
                + " from BillItem bi"
                + " where bi.retired = false"
                + " and bi.bill.retired = false"
                + " and bi.bill.cancelled = false"
                + " and bi.bill.billTypeAtomic = :bta"
                + " and bi.patientEncounter in :encs"
                + " group by bi.patientEncounter.id";

        Map<String, Object> params = new HashMap<>();
        params.put("bta",  BillTypeAtomic.INPATIENT_CREDIT_COMPANY_PAYMENT_RECEIVED);
        params.put("encs", encounters);

        List<Object[]> rows = patientEncounterFacade.findObjectArrayByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (rows != null) {
            for (Object[] r : rows) {
                Long   encId = (Long) r[0];
                double total = Math.abs(((Number) r[1]).doubleValue());
                result.put(encId, new double[]{total});
            }
        }
        return result;
    }

    /**
     * Single bulk query: names of all non-retired EncounterCreditCompany rows
     * grouped by encounter. A BHT can have more than one active credit company
     * (the legacy PatientEncounter.creditCompany field only ever held one) —
     * see buildRow() for how this is merged with the legacy field.
     * Returns Map< encounterId, List<companyName> >.
     */
    private Map<Long, List<String>> fetchCreditCompanyNamesByEncounter(List<PatientEncounter> encounters) {
        Map<Long, List<String>> result = new HashMap<>();

        String jpql = "select ecc.patientEncounter.id, ecc.institution.name"
                + " from EncounterCreditCompany ecc"
                + " where ecc.retired = false"
                + " and ecc.patientEncounter in :encs";

        Map<String, Object> params = new HashMap<>();
        params.put("encs", encounters);

        List<Object[]> rows = encounterCreditCompanyFacade.findObjectArrayByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (rows != null) {
            for (Object[] r : rows) {
                Long   encId = (Long) r[0];
                String name  = (String) r[1];
                if (name == null) {
                    continue;
                }
                result.computeIfAbsent(encId, k -> new ArrayList<>()).add(name);
            }
        }
        return result;
    }

    private InwardInvoiceJournalRowDto buildRow(
            PatientEncounter enc,
            Map<Long, Map<InwardChargeType, Double>> chargeMap,
            Map<Long, double[]> discountMarginMap,
            Map<Long, double[]> finalBillDiscountMap,
            Map<Long, Double> finalPaymentMap,
            Map<Long, Double> depositMap,
            Map<Long, Double> creditCompanyDueMap,
            Map<Long, double[]> creditMap,
            Map<Long, List<String>> creditCompanyNamesMap) {

        InwardInvoiceJournalRowDto row = new InwardInvoiceJournalRowDto();
        row.setEncounterDatabaseId(enc.getId());
        row.setBhtNo(enc.getBhtNo());
        row.setPatientName(enc.getPatient() != null && enc.getPatient().getPerson() != null
                ? enc.getPatient().getPerson().getNameWithTitle() : "");
        row.setDateOfAdmission(enc.getDateOfAdmission());
        row.setDateOfDischarge(enc.getDateOfDischarge());
        row.setAdmissionType(enc.getAdmissionType());

        if (enc.getFinalBill() != null) {
            row.setFinalBillNo(enc.getFinalBill().getIdStr());
        }

        // charges (gross per InwardChargeType)
        Map<InwardChargeType, Double> charges = chargeMap.get(enc.getId());
        if (charges != null) {
            charges.forEach(row::addCharge);
        }

        // discount & service-charge totals
        double[] dm = discountMarginMap.get(enc.getId());
        if (dm != null) {
            row.setTotalDiscount(dm[0]);
            row.setTotalServiceCharge(dm[1]);
        }

        // charge-type / bill-level discounts from the final bill
        double[] fbd = finalBillDiscountMap.get(enc.getId());
        if (fbd != null) {
            row.setChargeTypeDiscount(fbd[0]);
            row.setBillLevelDiscount(fbd[1]);
            row.setAdjustment(fbd[2]);
        }

        // final payment / deposit / credit company due
        row.setTotalFinalPayment(finalPaymentMap.getOrDefault(enc.getId(), 0.0));
        row.setTotalDeposit(depositMap.getOrDefault(enc.getId(), 0.0));
        row.setCreditCompanyDue(creditCompanyDueMap.getOrDefault(enc.getId(), 0.0));

        // credit settlement
        double[] credit = creditMap.get(enc.getId());
        if (credit != null) {
            row.setCreditSettlementTotal(credit[0]);
        }
        // credit company name(s) — a BHT may have more than one active company
        // via EncounterCreditCompany; the legacy single-valued creditCompany
        // field is kept for backward compat and merged in first.
        Set<String> creditCompanyNames = new LinkedHashSet<>();
        if (enc.getCreditCompany() != null && enc.getCreditCompany().getName() != null) {
            creditCompanyNames.add(enc.getCreditCompany().getName());
        }
        List<String> extraNames = creditCompanyNamesMap.get(enc.getId());
        if (extraNames != null) {
            creditCompanyNames.addAll(extraNames);
        }
        if (!creditCompanyNames.isEmpty()) {
            row.setCreditCompanyName(String.join(", ", creditCompanyNames));
        }

        return row;
    }

    // -------------------------------------------------------------------------
    // UI helpers
    // -------------------------------------------------------------------------

    public void onInstitutionChange() {
        site       = null;
        department = null;
    }

    public void onSiteChange() {
        department = null;
    }

    public boolean isChargeTypeActive(InwardChargeType type) {
        return activeChargeTypes.contains(type);
    }

    public double getColumnTotal(InwardChargeType type) {
        return columnTotals.getOrDefault(type, 0.0);
    }

    public String getChargeTypeLabel(InwardChargeType type) {
        return configOptionApplicationController.getInwardChargeTypeLabel(type);
    }

    public String navigateToReport() {
        makeNull();
        return "/inward/inward_report_invoice_journal?faces-redirect=true";
    }

    public void makeNull() {
        fromDate         = startOfCurrentMonth();
        toDate           = CommonFunctions.getEndOfDay();
        dateBasis        = "dischargeDate";
        admissionStatus  = AdmissionStatus.DISCHARGED_AND_FINAL_BILL_COMPLETED;
        admissionType    = null;
        paymentMethod    = null;
        institution      = null;
        site             = null;
        department       = null;
        reportRows       = null;
        columnTotals     = new EnumMap<>(InwardChargeType.class);
        activeChargeTypes = EnumSet.noneOf(InwardChargeType.class);
        grandTotalGross = grandTotalDiscount = grandTotalServiceCharge = 0;
        grandTotalChargeTypeDiscount = grandTotalBillLevelDiscount = grandTotalAdjustment = 0;
        anyAdjustment = false;
        grandTotalCharges = grandTotalCreditSettlement = 0;
        grandTotalFinalPayment = grandTotalDeposit = grandTotalCreditCompanyDue = 0;
        grandTotalRefund = grandTotalPostFinalPayment = 0;
        anyPostFinalPayment = false;
    }

    private static Date startOfCurrentMonth() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.DAY_OF_MONTH, 1);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTime();
    }

    // -------------------------------------------------------------------------
    // Getters / setters
    // -------------------------------------------------------------------------

    public Date getFromDate() { return fromDate; }
    public void setFromDate(Date fromDate) { this.fromDate = fromDate; }

    public Date getToDate() { return toDate; }
    public void setToDate(Date toDate) { this.toDate = toDate; }

    public String getDateBasis() { return dateBasis; }
    public void setDateBasis(String dateBasis) { this.dateBasis = dateBasis; }

    public AdmissionStatus getAdmissionStatus() { return admissionStatus; }
    public void setAdmissionStatus(AdmissionStatus admissionStatus) { this.admissionStatus = admissionStatus; }

    public AdmissionType getAdmissionType() { return admissionType; }
    public void setAdmissionType(AdmissionType admissionType) { this.admissionType = admissionType; }

    public PaymentMethod getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(PaymentMethod paymentMethod) { this.paymentMethod = paymentMethod; }

    public Institution getInstitution() { return institution; }
    public void setInstitution(Institution institution) { this.institution = institution; }

    public Institution getSite() { return site; }
    public void setSite(Institution site) { this.site = site; }

    public Department getDepartment() { return department; }
    public void setDepartment(Department department) { this.department = department; }

    public List<InwardInvoiceJournalRowDto> getReportRows() { return reportRows; }

    public List<InwardChargeType> getAllChargeTypes() { return allChargeTypes; }

    public Map<InwardChargeType, Double> getColumnTotals() { return columnTotals; }

    public double getGrandTotalGross() { return grandTotalGross; }
    public double getGrandTotalDiscount() { return grandTotalDiscount; }
    public double getGrandTotalServiceCharge() { return grandTotalServiceCharge; }
    public double getGrandTotalChargeTypeDiscount() { return grandTotalChargeTypeDiscount; }
    public double getGrandTotalBillLevelDiscount() { return grandTotalBillLevelDiscount; }
    public double getGrandTotalAdjustment() { return grandTotalAdjustment; }
    public boolean isAnyAdjustment() { return anyAdjustment; }
    public double getGrandTotalCharges() { return grandTotalCharges; }
    public double getGrandTotalFinalPayment() { return grandTotalFinalPayment; }
    public double getGrandTotalDeposit() { return grandTotalDeposit; }
    public double getGrandTotalCreditCompanyDue() { return grandTotalCreditCompanyDue; }
    public double getGrandTotalCreditSettlement() { return grandTotalCreditSettlement; }
    public double getGrandTotalRefund() { return grandTotalRefund; }
    public double getGrandTotalPostFinalPayment() { return grandTotalPostFinalPayment; }
    public boolean isAnyPostFinalPayment() { return anyPostFinalPayment; }

    /** Worked out from the rounded column totals, so the printed footer adds up to zero. */
    public double getGrandTotalPatientBalance() {
        return InwardInvoiceJournalRowDto.balanceOf(grandTotalCharges, grandTotalFinalPayment, grandTotalDeposit,
                grandTotalCreditSettlement, grandTotalCreditCompanyDue, grandTotalPostFinalPayment);
    }
}
