package com.divudi.service.inward;

import com.divudi.core.data.BillType;
import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.inward.AdmissionStatus;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.data.inward.InwardMedicineBillTypes;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.PatientItem;
import com.divudi.core.entity.inward.AdmissionType;
import com.divudi.core.entity.inward.InpatientPackage;
import com.divudi.core.entity.inward.PatientRoom;
import com.divudi.core.entity.inward.PatientRoomTimedItemCharge;
import com.divudi.core.entity.inward.TheatreRoom;
import com.divudi.core.entity.inward.TimedItem;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PatientItemFacade;
import com.divudi.core.facade.PatientRoomFacade;
import com.divudi.core.util.InpatientPackagePricing;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.persistence.TemporalType;

/**
 * Shared bulk-query helper for per-admission (BHT) charge/discount aggregation.
 * Used by InwardInvoiceJournalController and InwardProfessionalFeeSummaryController
 * so this JPQL — and its bug-fix history (see "bug #5"/"bug #6" references in the
 * method comments below) — lives in exactly one place. Extracted 2026-08-15 from
 * InwardInvoiceJournalController (issue #19321) without changing any query logic.
 *
 * All methods (except fetchEncounters) take an already-fetched
 * List&lt;PatientEncounter&gt; and return bulk-fetched Maps keyed by
 * PatientEncounter.id — no N+1 per-encounter queries.
 *
 * Cancelled bills are deliberately NOT filtered out (no {@code cancelled = false}).
 * Cancelling a bill sets {@code cancelled=true} on the original and writes a
 * separate CancelledBill (same billType, negated values, {@code cancelled=false}).
 * Summing both nets the cancelled charge to zero, which is what the interim
 * bill (InwardBeanController) does. Filtering on {@code cancelled = false} kept
 * only the negative half and showed a cancelled charge as a deduction (#24548).
 * <p>
 * Read only. NOT_SUPPORTED keeps every entity it loads detached: a still-admitted
 * patient's rooms are recalculated in memory, and that must never be saved.
 */
@Stateless
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class InwardBhtChargeAggregationService implements Serializable {

    @EJB
    private PatientEncounterFacade patientEncounterFacade;
    @EJB
    private BillFeeFacade billFeeFacade;
    @EJB
    private PatientRoomFacade patientRoomFacade;
    @EJB
    private PatientItemFacade patientItemFacade;
    @EJB
    private TimedItemPricingService timedItemPricingService;
    @EJB
    private InwardProfessionalFeeClassificationService professionalFeeClassificationService;
    @EJB
    private InwardServiceItemChargeTypeService serviceItemChargeTypeService;
    @EJB
    private InwardRoomChargeCalculationService roomChargeCalculationService;
    /** The admission fee follows the type the admission started with (#25814). */
    @EJB
    private AdmissionTypeHistoryService admissionTypeHistoryService;
    @EJB
    private InpatientPackagePricingService packagePricingService;

    /** Filter parameters for fetchEncounters(), mirroring the report filter panels. */
    public static class EncounterFilter {
        private Date fromDate;
        private Date toDate;
        /** "admissionDate" or "dischargeDate" */
        private String dateBasis = "dischargeDate";
        private AdmissionStatus admissionStatus;
        private AdmissionType admissionType;
        private PaymentMethod paymentMethod;
        private Institution institution;
        private Institution site;
        private Department department;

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
    }

    // -------------------------------------------------------------------------
    // Encounter search (moved from InwardInvoiceJournalController.fetchEncounters())
    // -------------------------------------------------------------------------
    public List<PatientEncounter> fetchEncounters(EncounterFilter filter) {
        Map<String, Object> params = new HashMap<>();
        StringBuilder jpql = new StringBuilder(
                "select distinct c from PatientEncounter c where c.retired = false"
                // Child encounters are reported inside their mother admission's row.
                + " and c.parentEncounter is null");

        boolean forceAdmissionDate = filter.getAdmissionStatus() == AdmissionStatus.ADMITTED_BUT_NOT_DISCHARGED;

        if (filter.getFromDate() != null && filter.getToDate() != null) {
            if ("admissionDate".equals(filter.getDateBasis()) || forceAdmissionDate) {
                jpql.append(" and c.dateOfAdmission between :fromDate and :toDate");
            } else {
                jpql.append(" and c.dateOfDischarge between :fromDate and :toDate");
            }
            params.put("fromDate", filter.getFromDate());
            params.put("toDate", filter.getToDate());
        }

        if (filter.getAdmissionStatus() != null && filter.getAdmissionStatus() != AdmissionStatus.ANY_STATUS) {
            switch (filter.getAdmissionStatus()) {
                case ADMITTED_BUT_NOT_DISCHARGED:
                    jpql.append(" and c.discharged = :dis");
                    params.put("dis", false);
                    break;
                case DISCHARGED_BUT_FINAL_BILL_NOT_COMPLETED:
                    jpql.append(" and c.discharged = :dis and c.paymentFinalized = :pf");
                    params.put("dis", true);
                    params.put("pf", false);
                    break;
                case DISCHARGED_AND_FINAL_BILL_COMPLETED:
                    jpql.append(" and c.discharged = :dis and c.paymentFinalized = :pf");
                    params.put("dis", true);
                    params.put("pf", true);
                    break;
                default:
                    break;
            }
        }

        if (filter.getAdmissionType() != null) {
            jpql.append(" and c.admissionType = :admType");
            params.put("admType", filter.getAdmissionType());
        }

        if (filter.getInstitution() != null) {
            jpql.append(" and c.institution = :ins");
            params.put("ins", filter.getInstitution());
        }

        if (filter.getSite() != null) {
            jpql.append(" and c.department.site = :site");
            params.put("site", filter.getSite());
        }

        if (filter.getDepartment() != null) {
            jpql.append(" and c.department = :dept");
            params.put("dept", filter.getDepartment());
        }

        if (filter.getPaymentMethod() != null) {
            jpql.append(" and c.paymentMethod = :pm");
            params.put("pm", filter.getPaymentMethod());
        }

        jpql.append(" order by c.bhtNo");
        return patientEncounterFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);
    }

    // -------------------------------------------------------------------------
    // Charge totals per InwardChargeType
    // -------------------------------------------------------------------------

    /**
     * Gross charge per InwardChargeType for each given admission, built the
     * way the interim bill (BhtSummeryController) builds it: child encounters
     * (surgery procedure encounters, baby admissions) are folded into their
     * mother admission's figures, and a still-admitted patient's rooms are
     * priced up to now (issue #24717). Margins and discounts are returned
     * separately by {@link #fetchDiscountAndMarginByEncounter}.
     * An admission with a saved final bill also carries that bill's computed
     * VAT line ({@code ComputedVAT}); one without a final bill has none (#25766).
     */
    public Map<Long, Map<InwardChargeType, Double>> fetchChargesByEncounter(
            List<PatientEncounter> encounters) {

        if (encounters == null || encounters.isEmpty()) {
            return new HashMap<>();
        }
        Family family = family(encounters);
        Map<Long, Map<InwardChargeType, Double>> result = rawCharges(family);
        // Package admissions show each covered charge type at the package's
        // price, as on the interim bill (issue #24744).
        for (Map.Entry<Long, PackagePricing> e : packageAdjustments(family, result).entrySet()) {
            Map<InwardChargeType, Double> adjusted = new EnumMap<>(InwardChargeType.class);
            adjusted.putAll(e.getValue().adjustment.getGross());
            result.put(e.getKey(), adjusted);
        }
        // The computed VAT line exists only on a saved final bill (#25766).
        mergeChargeMaps(result, family.foldCharges(fetchComputedVatCharges(family.all)));
        return result;
    }

    /**
     * The computed VAT line of each admission's final bill (issue #25766), as
     * {@code InwardChargeType.ComputedVAT}. The VAT is known only when the
     * final bill is processed, so an admission without a live final bill gets
     * none. A cancelled or retired final bill contributes nothing; a final
     * bill cancelled through InwardSearch is also detached from the admission.
     * With every VAT rate at 0 the final bill has no such line and this
     * returns nothing. The amount is {@code BillItem.vat}, which the final
     * bill sets from the line's total; the bill header VAT stays 0.
     * One query for all admissions.
     */
    private Map<Long, Map<InwardChargeType, Double>> fetchComputedVatCharges(List<PatientEncounter> encounters) {
        Map<Long, Map<InwardChargeType, Double>> result = new HashMap<>();
        List<Long> ids = new ArrayList<>();
        for (PatientEncounter pe : encounters) {
            ids.add(pe.getId());
        }
        if (ids.isEmpty()) {
            return result;
        }
        String jpql = "select enc.id, sum(bi.vat)"
                + " from BillItem bi join bi.bill b, PatientEncounter enc"
                + " where enc.finalBill = b"
                + " and enc.id in :encIds"
                + " and bi.retired = false"
                + " and b.retired = false"
                + " and b.cancelled = false"
                + " and bi.inwardChargeType = :vatType"
                + " group by enc.id";
        Map<String, Object> params = new HashMap<>();
        params.put("encIds", ids);
        params.put("vatType", InwardChargeType.ComputedVAT);
        List<Object[]> rows = patientEncounterFacade.findObjectArrayByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (rows != null) {
            for (Object[] r : rows) {
                double vat = r[1] == null ? 0.0 : ((Number) r[1]).doubleValue();
                if (vat != 0.0) {
                    result.computeIfAbsent((Long) r[0], k -> new EnumMap<>(InwardChargeType.class))
                            .put(InwardChargeType.ComputedVAT, vat);
                }
            }
        }
        return result;
    }

    /**
     * Gross per charge type before package pricing, child encounters folded
     * into their mother admission.
     */
    private Map<Long, Map<InwardChargeType, Double>> rawCharges(Family family) {
        Map<Long, Map<InwardChargeType, Double>> result = new HashMap<>();
        List<PatientEncounter> all = family.all;

        mergeChargeMaps(result, fetchInwardBillItemCharges(all));
        mergeChargeMaps(result, fetchOutsideBillItemCharges(all));
        mergeChargeMaps(result, fetchUnbilledTimedItemCharges(all));
        mergeChargeMaps(result, fetchRunningTimedItemTopUps(all));
        mergeChargeMaps(result, fetchAdmissionFeeCharges(all));
        mergeChargeMaps(result, fetchPatientRoomCharges(family));
        mergeChargeMaps(result, fetchProfessionalFeeCharges(all));
        mergeChargeMaps(result, fetchAssistingFeeCharges(all));
        mergeChargeMaps(result, fetchTechnicianFeeCharges(all));
        mergeChargeMaps(result, fetchIssueBillGross(all, InwardMedicineBillTypes.ALL, null, InwardChargeType.Medicine));
        mergeChargeMaps(result, fetchIssueBillGross(all, null, BillType.StoreBhtPre, InwardChargeType.GeneralIssuing));

        return toRowTypes(family.foldCharges(result));
    }

    /**
     * Re-keys each charge type to the bill row it is shown under, so a merged
     * hospital's Assistant Fee services land in the Professional Charge column
     * the interim and final bill put them in (issues #25030, #25031) instead
     * of a column that is not shown but still counted in Gross and Net.
     */
    private Map<Long, Map<InwardChargeType, Double>> toRowTypes(Map<Long, Map<InwardChargeType, Double>> source) {
        Map<Long, Map<InwardChargeType, Double>> result = new HashMap<>();
        for (Map.Entry<Long, Map<InwardChargeType, Double>> e : source.entrySet()) {
            Map<InwardChargeType, Double> inner = new EnumMap<>(InwardChargeType.class);
            for (Map.Entry<InwardChargeType, Double> ie : e.getValue().entrySet()) {
                inner.merge(professionalFeeClassificationService.rowTypeFor(ie.getKey()), ie.getValue(), Double::sum);
            }
            result.put(e.getKey(), inner);
        }
        return result;
    }

    /**
     * Net interim-bill charge per encounter: gross (all InwardChargeTypes from
     * fetchChargesByEncounter) - discount + service charge (fetchDiscountAndMarginByEncounter).
     * Same figure as InwardInvoiceJournalRowDto.getGrandTotal() before the
     * charge-type and bill-level discounts entered on the final bill.
     */
    public Map<Long, Double> fetchNetChargesByEncounter(List<PatientEncounter> encounters) {
        Map<Long, Double> result = new HashMap<>();
        if (encounters == null || encounters.isEmpty()) {
            return result;
        }

        Map<Long, Map<InwardChargeType, Double>> charges = fetchChargesByEncounter(encounters);
        Map<Long, double[]> discountMargin = fetchDiscountAndMarginByEncounter(encounters);

        for (Map.Entry<Long, Map<InwardChargeType, Double>> e : charges.entrySet()) {
            double gross = 0.0;
            if (e.getValue() != null) {
                for (Double v : e.getValue().values()) {
                    gross += v == null ? 0.0 : v;
                }
            }
            result.put(e.getKey(), gross);
        }
        for (Map.Entry<Long, double[]> e : discountMargin.entrySet()) {
            double[] dm = e.getValue();
            double discount = dm == null || dm.length < 1 ? 0.0 : dm[0];
            double serviceCharge = dm == null || dm.length < 2 ? 0.0 : dm[1];
            result.merge(e.getKey(), serviceCharge - discount, Double::sum);
        }
        return result;
    }

    /**
     * The given admissions plus their child encounters, and which mother
     * admission each child's charges belong to. The interim bill adds the
     * charges of direct children (InwardBeanController.fetchChildPatientEncounter)
     * to the mother's bill, so the reports fold them the same way.
     */
    private static final class Family {

        private final List<PatientEncounter> all = new ArrayList<>();
        private final Map<Long, Long> parentOf = new HashMap<>();
        private final Map<Long, PatientEncounter> byId = new HashMap<>();

        private Long billingIdOf(Long encounterId) {
            return parentOf.getOrDefault(encounterId, encounterId);
        }

        private Map<Long, Map<InwardChargeType, Double>> foldCharges(Map<Long, Map<InwardChargeType, Double>> source) {
            Map<Long, Map<InwardChargeType, Double>> folded = new HashMap<>();
            for (Map.Entry<Long, Map<InwardChargeType, Double>> e : source.entrySet()) {
                Map<InwardChargeType, Double> inner = folded.computeIfAbsent(
                        billingIdOf(e.getKey()), k -> new EnumMap<>(InwardChargeType.class));
                for (Map.Entry<InwardChargeType, Double> ie : e.getValue().entrySet()) {
                    inner.merge(ie.getKey(), ie.getValue(), Double::sum);
                }
            }
            return folded;
        }

        private Map<Long, double[]> foldArrays(Map<Long, double[]> source) {
            Map<Long, double[]> folded = new HashMap<>();
            for (Map.Entry<Long, double[]> e : source.entrySet()) {
                double[] v = e.getValue();
                double[] target = folded.computeIfAbsent(billingIdOf(e.getKey()), k -> new double[v.length]);
                for (int i = 0; i < v.length; i++) {
                    target[i] += v[i];
                }
            }
            return folded;
        }
    }

    private Family family(List<PatientEncounter> encounters) {
        Family family = new Family();
        for (PatientEncounter pe : encounters) {
            if (pe != null && pe.getId() != null && !family.byId.containsKey(pe.getId())) {
                family.all.add(pe);
                family.byId.put(pe.getId(), pe);
            }
        }
        if (family.all.isEmpty()) {
            return family;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("encs", new ArrayList<>(family.all));
        List<PatientEncounter> children = patientEncounterFacade.findByJpql(
                "select c from PatientEncounter c where c.retired = false and c.parentEncounter in :encs",
                params, TemporalType.TIMESTAMP);
        if (children != null) {
            for (PatientEncounter child : children) {
                if (child.getId() == null || child.getParentEncounter() == null) {
                    continue;
                }
                family.parentOf.put(child.getId(), child.getParentEncounter().getId());
                if (!family.byId.containsKey(child.getId())) {
                    family.all.add(child);
                    family.byId.put(child.getId(), child);
                }
            }
        }
        return family;
    }

    private void mergeChargeMaps(Map<Long, Map<InwardChargeType, Double>> target,
            Map<Long, Map<InwardChargeType, Double>> source) {
        for (Map.Entry<Long, Map<InwardChargeType, Double>> e : source.entrySet()) {
            Map<InwardChargeType, Double> inner = target.computeIfAbsent(
                    e.getKey(), k -> new EnumMap<>(InwardChargeType.class));
            for (Map.Entry<InwardChargeType, Double> ie : e.getValue().entrySet()) {
                inner.merge(ie.getKey(), ie.getValue(), Double::sum);
            }
        }
    }

    private Map<Long, Map<InwardChargeType, Double>> collectChargeTypeRows(List<Object[]> rows) {
        Map<Long, Map<InwardChargeType, Double>> result = new HashMap<>();
        if (rows == null) {
            return result;
        }
        for (Object[] r : rows) {
            Long              encId = (Long) r[0];
            InwardChargeType  type  = (InwardChargeType) r[1];
            double            total = r[2] == null ? 0.0 : ((Number) r[2]).doubleValue();
            result.computeIfAbsent(encId, k -> new EnumMap<>(InwardChargeType.class))
                  .merge(type, total, Double::sum);
        }
        return result;
    }

    /**
     * Rows of {encounter id, item charge type, bill item charge type, values...}
     * to rows of {encounter id, resolved charge type, values...}, where an item
     * with no charge type counts under the bill item's type or the configured
     * default (issue #26272).
     */
    private List<Object[]> resolveItemChargeTypes(List<Object[]> rows) {
        List<Object[]> out = new ArrayList<>();
        if (rows == null) {
            return out;
        }
        InwardChargeType dflt = null;
        for (Object[] r : rows) {
            InwardChargeType type = (InwardChargeType) r[1];
            if (type == null && r[2] == null && dflt == null) {
                dflt = serviceItemChargeTypeService.getDefaultChargeType();
            }
            InwardChargeType resolved = InwardServiceItemChargeTypeService.resolve(type, (InwardChargeType) r[2], dflt);
            Object[] o = new Object[r.length - 1];
            o[0] = r[0];
            o[1] = resolved;
            System.arraycopy(r, 3, o, 2, r.length - 3);
            out.add(o);
        }
        return out;
    }

    /**
     * Service and investigation items on InwardBill, grouped by the item's own
     * charge type as the interim bill does
     * (InwardBeanController.calServiceBillItemsTotalByInwardChargeTypeBulk).
     * Many saved bill items have no charge type of their own, so grouping by
     * BillItem.inwardChargeType dropped them. Gross only: the margin and
     * discount come from fetchDiscountAndMarginByEncounter. The whitelist
     * leaves out the discharge-snapshot final bills (bug #6 fix).
     */
    private Map<Long, Map<InwardChargeType, Double>> fetchInwardBillItemCharges(List<PatientEncounter> encounters) {
        // An item with no charge type counts under the bill item's own type, else
        // the configured default (issue #26272).
        String jpql = "select enc.id, i.inwardChargeType, bi.inwardChargeType, sum(bi.grossValue)"
                + " from BillItem bi join bi.bill b join b.patientEncounter enc join bi.item i"
                + " where bi.retired = false"
                + " and b.retired = false"
                + " and b.billType = :btp"
                + " and enc in :encs"
                + " group by enc.id, i.inwardChargeType, bi.inwardChargeType";

        Map<String, Object> params = new HashMap<>();
        params.put("btp", BillType.InwardBill);
        params.put("encs", encounters);

        List<Object[]> rows = patientEncounterFacade.findObjectArrayByJpql(jpql, params, TemporalType.TIMESTAMP);
        return collectChargeTypeRows(resolveItemChargeTypes(rows));
    }

    /**
     * Outside Charge items, by the charge type chosen on the item, at their
     * net value, as InwardBeanController.caltValueFromAdditionalChargeBulk.
     */
    private Map<Long, Map<InwardChargeType, Double>> fetchOutsideBillItemCharges(List<PatientEncounter> encounters) {
        String jpql = "select enc.id, bi.inwardChargeType, sum(bi.netValue)"
                + " from BillItem bi join bi.bill b join b.patientEncounter enc"
                + " where bi.retired = false"
                + " and b.retired = false"
                + " and b.billType = :btp"
                + " and enc in :encs"
                + " and bi.inwardChargeType is not null"
                + " group by enc.id, bi.inwardChargeType";

        Map<String, Object> params = new HashMap<>();
        params.put("btp", BillType.InwardOutSideBill);
        params.put("encs", encounters);

        List<Object[]> rows = patientEncounterFacade.findObjectArrayByJpql(jpql, params, TemporalType.TIMESTAMP);
        return collectChargeTypeRows(rows);
    }

    /**
     * Timed services that have no BillItem yet (PatientItem.billItem is null).
     * New timed services get an InwardBill BillItem when they are added, which
     * fetchInwardBillItemCharges already counts; older ones may only exist as a
     * PatientItem. Mirrors InwardBeanController.calTimedPatientItemByInwardChargeType,
     * which the interim bill adds for the same rows (#19760).
     */
    private Map<Long, Map<InwardChargeType, Double>> fetchUnbilledTimedItemCharges(List<PatientEncounter> encounters) {
        String jpql = "select enc.id, i.item.inwardChargeType, sum(i.serviceValue)"
                + " from PatientItem i join i.patientEncounter enc"
                + " where i.retired = false"
                + " and type(i.item) = :cls"
                + " and i.billItem is null"
                + " and i.item.inwardChargeType is not null"
                + " and enc in :encs"
                + " group by enc.id, i.item.inwardChargeType";

        Map<String, Object> params = new HashMap<>();
        params.put("cls", TimedItem.class);
        params.put("encs", encounters);

        List<Object[]> rows = patientEncounterFacade.findObjectArrayByJpql(jpql, params, TemporalType.TIMESTAMP);
        return collectChargeTypeRows(rows);
    }

    /**
     * Live accrual of timed services that are still running (toTime is null),
     * billed or not. Their saved value (PatientItem.serviceValue, mirrored on the
     * BillItem) is priced once when the service is added and does not grow, so
     * each running service is re-priced as of now and only the positive
     * difference is added. Mirrors BhtSummeryController.addRunningTimedServiceLiveTopUp,
     * so the journal matches the interim bill while a service runs.
     */
    private Map<Long, Map<InwardChargeType, Double>> fetchRunningTimedItemTopUps(List<PatientEncounter> encounters) {
        Map<Long, Map<InwardChargeType, Double>> result = new HashMap<>();

        // Skip a service whose bill was cancelled or retired: its bill rows net to
        // zero, so it must not accrue. Left joins keep unbilled services.
        String jpql = "select i from PatientItem i"
                + " left join i.billItem bi"
                + " left join bi.bill b"
                + " where i.retired = false"
                + " and type(i.item) = :cls"
                + " and i.toTime is null"
                + " and i.item.inwardChargeType is not null"
                + " and i.patientEncounter in :encs"
                + " and (bi is null or (bi.retired = false and (b is null or (b.retired = false and b.cancelled = false))))";

        Map<String, Object> params = new HashMap<>();
        params.put("cls", TimedItem.class);
        params.put("encs", encounters);

        List<PatientItem> running = patientItemFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (running == null) {
            return result;
        }
        Date now = new Date();
        for (PatientItem pi : running) {
            PatientEncounter enc = pi.getPatientEncounter();
            if (enc == null || enc.getId() == null || !(pi.getItem() instanceof TimedItem)) {
                continue;
            }
            // A start time in the future has not accrued anything yet.
            if (pi.getFromTime() == null || now.before(pi.getFromTime())) {
                continue;
            }
            TimedItem item = (TimedItem) pi.getItem();
            // No configured fee would price at zero; keep the saved value.
            if (timedItemPricingService.getAllTimedItemFees(item).isEmpty()) {
                continue;
            }
            double liveValue = timedItemPricingService.calTotalTimedChargeForItem(
                    item, pi.getFromTime(), now, enc.isForiegner());
            double savedValue = pi.getServiceValue() != null ? pi.getServiceValue() : 0.0;
            double delta = liveValue - savedValue;
            if (delta <= 0.0) {
                continue;
            }
            result.computeIfAbsent(enc.getId(), k -> new EnumMap<>(InwardChargeType.class))
                  .merge(item.getInwardChargeType(), delta, Double::sum);
        }
        return result;
    }

    /**
     * ADMISSION_FEE: a flat AdmissionType.admissionFee value per encounter, not
     * persisted as a BillItem, as InwardBeanController.getAdmissionCharge. Services
     * filed under Admission Fee are added by fetchInwardBillItemCharges.
     */
    private Map<Long, Map<InwardChargeType, Double>> fetchAdmissionFeeCharges(List<PatientEncounter> encounters) {
        Map<Long, Map<InwardChargeType, Double>> result = new HashMap<>();
        Map<Long, com.divudi.core.data.inward.AdmissionTypeTimeline> timelines = admissionTypeHistoryService.timelinesFor(encounters);
        for (PatientEncounter enc : encounters) {
            if (enc.getAdmissionType() == null || enc.getId() == null) {
                continue;
            }
            com.divudi.core.entity.inward.AdmissionType feeType = timelines.containsKey(enc.getId())
                    ? timelines.get(enc.getId()).firstType() : enc.getAdmissionType();
            double fee = feeType != null ? feeType.getAdmissionFee() : 0.0;
            if (fee == 0.0) {
                continue;
            }
            result.computeIfAbsent(enc.getId(), k -> new EnumMap<>(InwardChargeType.class))
                  .merge(InwardChargeType.AdmissionFee, fee, Double::sum);
        }
        return result;
    }

    /**
     * Room stays and their linked time-based charges, net of the room discount,
     * as InwardBeanController.getPatientRoomChargeSumsBulk adds them to the
     * interim bill.
     * <p>
     * The stored PatientRoom figures are only refreshed when someone opens the
     * interim bill, so for a patient still admitted they are recalculated up to
     * now here with the interim bill's own calculator, in memory only. A
     * discharged admission's rooms are closed, so the stored figures stand.
     */
    private Map<Long, Map<InwardChargeType, Double>> fetchPatientRoomCharges(Family family) {
        Map<Long, Map<InwardChargeType, Double>> result = new HashMap<>();

        Map<String, Object> params = new HashMap<>();
        params.put("encs", family.all);
        List<PatientRoom> rooms = patientRoomFacade.findByJpql(
                "select pr from PatientRoom pr where pr.retired = false and pr.patientEncounter in :encs order by pr.createdAt",
                params, TemporalType.TIMESTAMP);
        if (rooms == null || rooms.isEmpty()) {
            return result;
        }

        Map<PatientEncounter, List<PatientRoom>> liveRooms = new LinkedHashMap<>();
        Set<Long> storedEncounterIds = new HashSet<>();
        for (PatientRoom pr : rooms) {
            if (pr.getPatientEncounter() == null || pr.getPatientEncounter().getId() == null) {
                continue;
            }
            Long encId = pr.getPatientEncounter().getId();
            PatientEncounter billing = family.byId.get(family.billingIdOf(encId));
            if (billing != null && !billing.isDischarged()) {
                liveRooms.computeIfAbsent(billing, k -> new ArrayList<>()).add(pr);
            } else {
                storedEncounterIds.add(encId);
            }
        }
        List<PatientRoomTimedItemCharge> liveTimedCharges = roomChargeCalculationService.recalculateAll(liveRooms);

        boolean theatreAsOt = roomChargeCalculationService.isTheatreTimeBilledAsOt();
        for (PatientRoom pr : rooms) {
            if (pr.getPatientEncounter() == null || pr.getPatientEncounter().getId() == null) {
                continue;
            }
            Map<InwardChargeType, Double> inner = result.computeIfAbsent(
                    pr.getPatientEncounter().getId(), k -> new EnumMap<>(InwardChargeType.class));
            double room = pr.getCalculatedRoomCharge() - pr.getDiscountRoomCharge();
            double mo = pr.getCalculatedMoCharge() - pr.getDiscountMoCharge();
            double nursing = pr.getCalculatedNursingCharge() - pr.getDiscountNursingCharge();
            double maintain = pr.getCalculatedMaintainCharge() - pr.getDiscountMaintainCharge();
            double medicalCare = pr.getCalculatedMedicalCareCharge() - pr.getDiscountMedicalCareCharge();
            double administration = pr.getCalculatedAdministrationCharge() - pr.getDiscountAdministrationCharge();
            double linen = pr.getCalculatedLinenCharge() - pr.getDiscountLinenCharge();
            if (theatreAsOt && pr instanceof TheatreRoom) {
                // Theatre time billed under Operation Theatre Charges (#24723).
                mergeIfNonZero(inner, InwardChargeType.OperationTheatreCharges,
                        room + mo + nursing + maintain + medicalCare + administration + linen);
                continue;
            }
            mergeIfNonZero(inner, InwardChargeType.RoomCharges, room);
            mergeIfNonZero(inner, InwardChargeType.MOCharges, mo);
            mergeIfNonZero(inner, InwardChargeType.NursingCharges, nursing);
            mergeIfNonZero(inner, InwardChargeType.MaintainCharges, maintain);
            mergeIfNonZero(inner, InwardChargeType.MedicalCareICU, medicalCare);
            mergeIfNonZero(inner, InwardChargeType.AdministrationCharge, administration);
            mergeIfNonZero(inner, InwardChargeType.LinenCharges, linen);
        }

        for (PatientRoomTimedItemCharge tc : liveTimedCharges) {
            if (tc.getPatientRoom() == null || tc.getPatientRoom().getPatientEncounter() == null
                    || tc.getTimedItem() == null || tc.getTimedItem().getInwardChargeType() == null) {
                continue;
            }
            result.computeIfAbsent(tc.getPatientRoom().getPatientEncounter().getId(), k -> new EnumMap<>(InwardChargeType.class))
                  .merge(tc.getTimedItem().getInwardChargeType(), tc.getCalculatedCharge() - tc.getDiscountCharge(), Double::sum);
        }
        if (!storedEncounterIds.isEmpty()) {
            List<PatientEncounter> storedEncounters = new ArrayList<>();
            for (Long id : storedEncounterIds) {
                storedEncounters.add(family.byId.get(id));
            }
            Map<String, Object> tp = new HashMap<>();
            tp.put("encs", storedEncounters);
            List<Object[]> rows = patientEncounterFacade.findObjectArrayByJpql(
                    "select pr.patientEncounter.id, t.timedItem.inwardChargeType, sum(t.calculatedCharge - t.discountCharge)"
                    + " from PatientRoomTimedItemCharge t join t.patientRoom pr"
                    + " where pr.retired = false"
                    + " and pr.patientEncounter in :encs"
                    + " group by pr.patientEncounter.id, t.timedItem.inwardChargeType",
                    tp, TemporalType.TIMESTAMP);
            mergeChargeMaps(result, collectChargeTypeRows(rows));
        }
        return result;
    }

    private void mergeIfNonZero(Map<InwardChargeType, Double> map, InwardChargeType type, double value) {
        if (value != 0.0) {
            map.merge(type, value, Double::sum);
        }
    }

    /** BILL_FEE — professional fees. Covers assisting fees too when the hospital merges them. */
    private Map<Long, Map<InwardChargeType, Double>> fetchProfessionalFeeCharges(List<PatientEncounter> encounters) {
        return fetchBillFeeCharges(encounters, InwardChargeType.ProfessionalCharge);
    }

    /** BILL_FEE — assisting fees (non-Consultant staff). Empty for a merged hospital. */
    private Map<Long, Map<InwardChargeType, Double>> fetchAssistingFeeCharges(List<PatientEncounter> encounters) {
        if (professionalFeeClassificationService.isSuppressed(InwardChargeType.DoctorAndNurses)) {
            return new HashMap<>();
        }
        return fetchBillFeeCharges(encounters, InwardChargeType.DoctorAndNurses);
    }

    /** BILL_FEE — technician/paramedical fees. Their own bucket whether or not the hospital merges (issue #23982). */
    private Map<Long, Map<InwardChargeType, Double>> fetchTechnicianFeeCharges(List<PatientEncounter> encounters) {
        return fetchBillFeeCharges(encounters, InwardChargeType.TechnicianAndParamedicalCharge);
    }

    private Map<Long, Map<InwardChargeType, Double>> fetchBillFeeCharges(
            List<PatientEncounter> encounters, InwardChargeType targetType) {

        Map<Long, Map<InwardChargeType, Double>> result = new HashMap<>();

        Map<String, Object> params = new HashMap<>();

        String jpql = "select bf.bill.patientEncounter.id, sum(coalesce(bf.feeGrossValue, bf.feeValue))"
                + " from BillFee bf"
                + " where bf.retired = false"
                + " and bf.bill.retired = false"
                + " and bf.bill.billType = :btp"
                + " and bf.fee.feeType = :ftp"
                + professionalFeeClassificationService.staffCondition("bf", targetType, params)
                + " and bf.bill.patientEncounter in :encs"
                + " group by bf.bill.patientEncounter.id";

        params.put("btp", BillType.InwardProfessional);
        params.put("ftp", FeeType.Staff);
        params.put("encs", encounters);

        List<Object[]> rows = billFeeFacade.findObjectArrayByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (rows != null) {
            for (Object[] r : rows) {
                Long   encId = (Long) r[0];
                double total = r[1] == null ? 0.0 : ((Number) r[1]).doubleValue();
                result.computeIfAbsent(encId, k -> new EnumMap<>(InwardChargeType.class))
                      .merge(targetType, total, Double::sum);
            }
        }
        return result;
    }

    /**
     * Medicine and store issues to the patient: gross ({@code Bill.total}) per
     * encounter under the given charge type. The interim bill takes these from
     * the bills, not the items ({@code calCostOfIssueByBill},
     * {@code calNetCostOfIssue}): a return item's value is stored positive, so
     * summing items counted returns as charges. The margin
     * ({@code netTotal - total}) is returned by fetchIssueBillMargins.
     *
     * @param btas     bill type atomics to include, or null to use billType
     * @param billType bill type to include when btas is null
     */
    private Map<Long, Map<InwardChargeType, Double>> fetchIssueBillGross(List<PatientEncounter> encounters,
            List<BillTypeAtomic> btas, BillType billType, InwardChargeType chargeType) {
        Map<Long, Map<InwardChargeType, Double>> result = new HashMap<>();
        for (Map.Entry<Long, double[]> e : fetchIssueBillTotals(encounters, btas, billType).entrySet()) {
            mergeIfNonZero(result.computeIfAbsent(e.getKey(), k -> new EnumMap<>(InwardChargeType.class)),
                    chargeType, e.getValue()[0]);
        }
        return result;
    }

    /** Per encounter: {sum(Bill.total), sum(Bill.netTotal)} of the given issue bills. */
    private Map<Long, double[]> fetchIssueBillTotals(List<PatientEncounter> encounters,
            List<BillTypeAtomic> btas, BillType billType) {
        Map<Long, double[]> result = new HashMap<>();
        Map<String, Object> params = new HashMap<>();
        String jpql = "select b.patientEncounter.id, sum(b.total), sum(b.netTotal)"
                + " from Bill b"
                + " where b.retired = false"
                + " and b.patientEncounter in :encs";
        if (btas != null) {
            jpql += " and b.billTypeAtomic in :btas";
            params.put("btas", btas);
        } else {
            jpql += " and b.billType = :btp";
            params.put("btp", billType);
        }
        jpql += " group by b.patientEncounter.id";
        params.put("encs", encounters);

        List<Object[]> rows = patientEncounterFacade.findObjectArrayByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (rows != null) {
            for (Object[] r : rows) {
                double total = r[1] == null ? 0.0 : ((Number) r[1]).doubleValue();
                double net = r[2] == null ? 0.0 : ((Number) r[2]).doubleValue();
                result.put((Long) r[0], new double[]{total, net});
            }
        }
        return result;
    }

    // -------------------------------------------------------------------------
    // Discount / service-charge totals
    // -------------------------------------------------------------------------

    /**
     * Returns Map&lt;encounterId, double[]{discount, serviceCharge}&gt;, child
     * encounters folded into their mother admission. The sum of the
     * professional and other buckets of
     * {@link #fetchDiscountAndMarginSplitByProfessional}.
     */
    public Map<Long, double[]> fetchDiscountAndMarginByEncounter(List<PatientEncounter> encounters) {
        Map<Long, double[]> result = new HashMap<>();
        for (Map.Entry<Long, double[]> e : fetchDiscountAndMarginSplitByProfessional(encounters).entrySet()) {
            double[] v = e.getValue();
            result.put(e.getKey(), new double[]{v[0] + v[2], v[1] + v[3]});
        }
        return result;
    }

    /**
     * Discount and service charge (margin) per encounter, split into the
     * professional-fee bucket and everything else, from the same sources the
     * interim bill uses:
     * <ul>
     * <li>services on InwardBill: {@code BillItem.discount} and
     * {@code BillItem.marginValue}, for items with a charge type, matching
     * fetchInwardBillItemCharges (other);</li>
     * <li>medicine and store issues: {@code Bill.netTotal - Bill.total}
     * (other);</li>
     * <li>staff fees on InwardProfessional bills: {@code BillFee.feeDiscount}
     * and {@code BillFee.feeMargin}, split by the SAME criterion the gross
     * charge split uses (fetchProfessionalFeeCharges → fetchBillFeeCharges(ProfessionalCharge)):
     * a fee counts as "professional" only if its fee is Staff-type AND its
     * saved fee category is Consultant Fee (or Consultant/Assistant when
     * merged), i.e. exactly InwardProfessionalFeeClassificationService.staffCondition
     * for ProfessionalCharge. The staff subtype is not used: since #23874 the
     * category is persisted per fee, and a technician is often a Consultant
     * record (issue #23982).</li>
     * </ul>
     * The BillFee rows of InwardBill services carry the same margin as their
     * BillItems, so they are not read again here.
     * <p>
     * otherJpql uses explicit LEFT JOINs on bf.fee/bf.staff, not the implicit
     * inner-join path navigation professionalJpql uses (BillFee.fee and
     * BillFee.staff are both nullable @ManyToOne). Writing bf.fee.feeType or
     * type(bf.staff) anywhere in a query — even inside NOT(...) — forces an
     * implicit inner join, which structurally drops any row with a null fee/staff
     * from the result set before the WHERE predicate is evaluated (CodeRabbit
     * review, PR #22964). Its category test is notProfessionalChargeCategory(),
     * the exact complement of the professional side's, so the two buckets never
     * overlap or leak.
     * <p>
     * Child encounters are folded into their mother admission. Returns
     * Map&lt;encounterId, double[]{professionalDiscount, professionalServiceCharge,
     * otherDiscount, otherServiceCharge}&gt;.
     */
    public Map<Long, double[]> fetchDiscountAndMarginSplitByProfessional(List<PatientEncounter> encounters) {
        Map<Long, double[]> result = new HashMap<>();
        if (encounters == null || encounters.isEmpty()) {
            return result;
        }
        Family family = family(encounters);

        // The merge toggle is handled inside the classification service: when
        // merged, "professional" widens to every staffed non-technician fee and
        // "other" narrows by exactly the same rows, so the two buckets stay
        // complementary in both configurations.
        Map<String, Object> params = new HashMap<>();

        String professionalJpql = "select bf.bill.patientEncounter.id, sum(bf.feeDiscount), sum(bf.feeMargin)"
                + " from BillFee bf"
                + " where bf.retired = false"
                + " and bf.bill.retired = false"
                + " and bf.bill.billType = :btp"
                + " and bf.fee.feeType = :ftp"
                + professionalFeeClassificationService.staffCondition("bf", InwardChargeType.ProfessionalCharge, params)
                + " and bf.bill.patientEncounter in :encs"
                + " group by bf.bill.patientEncounter.id";

        String otherJpql = "select bf.bill.patientEncounter.id, sum(bf.feeDiscount), sum(bf.feeMargin)"
                + " from BillFee bf left join bf.fee f left join bf.staff s"
                + " where bf.retired = false"
                + " and bf.bill.retired = false"
                + " and bf.bill.billType = :btp"
                + " and (f.id is null or f.feeType != :ftp or s.id is null"
                + " or" + professionalFeeClassificationService.notProfessionalChargeCategory("bf") + ")"
                + professionalFeeClassificationService.excludeCollectedByDoctor("bf")
                + " and bf.bill.patientEncounter in :encs"
                + " group by bf.bill.patientEncounter.id";

        params.put("encs", family.all);
        params.put("btp", BillType.InwardProfessional);
        params.put("ftp", FeeType.Staff);

        addDiscountMarginRows(result, patientEncounterFacade.findObjectArrayByJpql(professionalJpql, params, TemporalType.TIMESTAMP), 0);
        addDiscountMarginRows(result, patientEncounterFacade.findObjectArrayByJpql(otherJpql, params, TemporalType.TIMESTAMP), 2);

        String serviceJpql = "select enc.id, sum(bi.discount), sum(bi.marginValue)"
                + " from BillItem bi join bi.bill b join b.patientEncounter enc join bi.item i"
                + " where bi.retired = false"
                + " and b.retired = false"
                + " and b.billType = :btp"
                + " and enc in :encs"
                + " group by enc.id";
        Map<String, Object> serviceParams = new HashMap<>();
        serviceParams.put("btp", BillType.InwardBill);
        serviceParams.put("encs", family.all);
        addDiscountMarginRows(result, patientEncounterFacade.findObjectArrayByJpql(serviceJpql, serviceParams, TemporalType.TIMESTAMP), 2);

        addIssueMargins(result, fetchIssueBillTotals(family.all, InwardMedicineBillTypes.ALL, null));
        addIssueMargins(result, fetchIssueBillTotals(family.all, null, BillType.StoreBhtPre));

        Map<Long, double[]> folded = family.foldArrays(result);
        // A package-covered charge type carries no margin or discount of its
        // own on the interim bill (issue #24744).
        // A dropped Professional Charge amount can hold both consultant staff
        // fees (counted in the professional bucket) and service items filed
        // under Professional Charge (counted in the other bucket), so each part
        // comes off the bucket that holds it.
        for (Map.Entry<Long, PackagePricing> e : packageAdjustments(family, null).entrySet()) {
            double[] bucket = folded.computeIfAbsent(e.getKey(), k -> new double[4]);
            PackagePricing pp = e.getValue();
            for (Map.Entry<InwardChargeType, Double> m : pp.adjustment.getDroppedDiscount().entrySet()) {
                double staffPart = m.getKey() == InwardChargeType.ProfessionalCharge ? pp.professionalFeeDiscount : 0.0;
                bucket[0] -= staffPart;
                bucket[2] -= m.getValue() - staffPart;
            }
            for (Map.Entry<InwardChargeType, Double> m : pp.adjustment.getDroppedMargin().entrySet()) {
                double staffPart = m.getKey() == InwardChargeType.ProfessionalCharge ? pp.professionalFeeMargin : 0.0;
                bucket[1] -= staffPart;
                bucket[3] -= m.getValue() - staffPart;
            }
        }
        return folded;
    }

    // -------------------------------------------------------------------------
    // Inpatient packages
    // -------------------------------------------------------------------------

    /**
     * Package pricing for the package admissions among the family's mothers,
     * keyed by mother id; empty when there are none, so other admissions cost
     * nothing extra. Uses the interim bill's own allocation lookup
     * (InpatientPackagePricingService) and netting rule
     * (InpatientPackagePricing.applyPackage).
     *
     * @param charges the family's folded gross per charge type, or null to
     *                compute it for the package admissions only
     */
    private Map<Long, PackagePricing> packageAdjustments(
            Family family, Map<Long, Map<InwardChargeType, Double>> charges) {
        Map<Long, PackagePricing> result = new HashMap<>();
        List<PatientEncounter> packageMothers = new ArrayList<>();
        for (PatientEncounter pe : family.all) {
            if (!family.parentOf.containsKey(pe.getId()) && pe.getInpatientPackage() != null) {
                packageMothers.add(pe);
            }
        }
        if (packageMothers.isEmpty()) {
            return result;
        }
        Family packageFamily = family(packageMothers);
        Map<Long, Map<InwardChargeType, Double>> gross = charges != null ? charges : rawCharges(packageFamily);
        Map<Long, Map<InwardChargeType, Double>> margin = new HashMap<>();
        Map<Long, Map<InwardChargeType, Double>> discount = new HashMap<>();
        Map<Long, double[]> professionalFeePart = new HashMap<>();
        fetchMarginAndDiscountByChargeType(packageFamily, margin, discount, professionalFeePart);

        for (PatientEncounter mother : packageMothers) {
            InpatientPackage pkg = mother.getInpatientPackage();
            Map<InwardChargeType, Double> allocations = packagePricingService.allocationsFor(pkg, mother);
            double packageTotal = pkg.getTotalPrice() != null ? pkg.getTotalPrice() : 0.0;
            double[] feePart = professionalFeePart.getOrDefault(mother.getId(), new double[2]);
            PackagePricing pricing = new PackagePricing(InpatientPackagePricing.applyPackage(
                    gross.get(mother.getId()), margin.get(mother.getId()), discount.get(mother.getId()),
                    allocations, packageTotal), feePart[0], feePart[1]);
            pricing.coveredTypes = allocations.keySet();
            result.put(mother.getId(), pricing);
        }
        return result;
    }

    /**
     * A package admission's adjustment, plus the consultant staff-fee part of
     * its Professional Charge discount and margin (the part held in the
     * professional bucket of fetchDiscountAndMarginSplitByProfessional).
     */
    private static final class PackagePricing {

        private final InpatientPackagePricing.PackageAdjustment adjustment;
        private final double professionalFeeDiscount;
        private final double professionalFeeMargin;
        private Set<InwardChargeType> coveredTypes;

        private PackagePricing(InpatientPackagePricing.PackageAdjustment adjustment,
                double professionalFeeDiscount, double professionalFeeMargin) {
            this.adjustment = adjustment;
            this.professionalFeeDiscount = professionalFeeDiscount;
            this.professionalFeeMargin = professionalFeeMargin;
        }
    }

    /**
     * Margin and discount per charge type, child encounters folded into their
     * mother, from the same sources as fetchDiscountAndMarginSplitByProfessional:
     * InwardBill items by their item's charge type, medicine and store issue
     * margins, and InwardProfessional staff fees by their fee category.
     *
     * @param professionalFeePart filled with {discount, margin} of the
     *                            Professional Charge staff fees alone, per mother
     */
    private void fetchMarginAndDiscountByChargeType(Family family,
            Map<Long, Map<InwardChargeType, Double>> margin, Map<Long, Map<InwardChargeType, Double>> discount,
            Map<Long, double[]> professionalFeePart) {
        Map<Long, Map<InwardChargeType, Double>> rawMargin = new HashMap<>();
        Map<Long, Map<InwardChargeType, Double>> rawDiscount = new HashMap<>();

        Map<String, Object> params = new HashMap<>();
        params.put("btp", BillType.InwardBill);
        params.put("encs", family.all);
        List<Object[]> rows = patientEncounterFacade.findObjectArrayByJpql(
                "select enc.id, i.inwardChargeType, bi.inwardChargeType, sum(bi.marginValue), sum(bi.discount)"
                + " from BillItem bi join bi.bill b join b.patientEncounter enc join bi.item i"
                + " where bi.retired = false"
                + " and b.retired = false"
                + " and b.billType = :btp"
                + " and enc in :encs"
                + " group by enc.id, i.inwardChargeType, bi.inwardChargeType",
                params, TemporalType.TIMESTAMP);
        rows = resolveItemChargeTypes(rows);
        if (rows != null) {
            for (Object[] r : rows) {
                Long encId = (Long) r[0];
                InwardChargeType type = (InwardChargeType) r[1];
                rawMargin.computeIfAbsent(encId, k -> new EnumMap<>(InwardChargeType.class))
                        .merge(type, r[2] == null ? 0.0 : ((Number) r[2]).doubleValue(), Double::sum);
                rawDiscount.computeIfAbsent(encId, k -> new EnumMap<>(InwardChargeType.class))
                        .merge(type, r[3] == null ? 0.0 : ((Number) r[3]).doubleValue(), Double::sum);
            }
        }

        for (Map.Entry<Long, double[]> e : fetchIssueBillTotals(family.all, InwardMedicineBillTypes.ALL, null).entrySet()) {
            rawMargin.computeIfAbsent(e.getKey(), k -> new EnumMap<>(InwardChargeType.class))
                    .merge(InwardChargeType.Medicine, e.getValue()[1] - e.getValue()[0], Double::sum);
        }
        for (Map.Entry<Long, double[]> e : fetchIssueBillTotals(family.all, null, BillType.StoreBhtPre).entrySet()) {
            rawMargin.computeIfAbsent(e.getKey(), k -> new EnumMap<>(InwardChargeType.class))
                    .merge(InwardChargeType.GeneralIssuing, e.getValue()[1] - e.getValue()[0], Double::sum);
        }

        List<InwardChargeType> feeTypes = new ArrayList<>();
        feeTypes.add(InwardChargeType.ProfessionalCharge);
        if (!professionalFeeClassificationService.isSuppressed(InwardChargeType.DoctorAndNurses)) {
            feeTypes.add(InwardChargeType.DoctorAndNurses);
        }
        feeTypes.add(InwardChargeType.TechnicianAndParamedicalCharge);
        for (InwardChargeType feeType : feeTypes) {
            Map<String, Object> fp = new HashMap<>();
            String jpql = "select bf.bill.patientEncounter.id, sum(bf.feeMargin), sum(bf.feeDiscount)"
                    + " from BillFee bf"
                    + " where bf.retired = false"
                    + " and bf.bill.retired = false"
                    + " and bf.bill.billType = :btp"
                    + " and bf.fee.feeType = :ftp"
                    + professionalFeeClassificationService.staffCondition("bf", feeType, fp)
                    + " and bf.bill.patientEncounter in :encs"
                    + " group by bf.bill.patientEncounter.id";
            fp.put("btp", BillType.InwardProfessional);
            fp.put("ftp", FeeType.Staff);
            fp.put("encs", family.all);
            List<Object[]> feeRows = billFeeFacade.findObjectArrayByJpql(jpql, fp, TemporalType.TIMESTAMP);
            if (feeRows != null) {
                for (Object[] r : feeRows) {
                    Long encId = (Long) r[0];
                    double feeMargin = r[1] == null ? 0.0 : ((Number) r[1]).doubleValue();
                    double feeDiscount = r[2] == null ? 0.0 : ((Number) r[2]).doubleValue();
                    rawMargin.computeIfAbsent(encId, k -> new EnumMap<>(InwardChargeType.class))
                            .merge(feeType, feeMargin, Double::sum);
                    rawDiscount.computeIfAbsent(encId, k -> new EnumMap<>(InwardChargeType.class))
                            .merge(feeType, feeDiscount, Double::sum);
                    if (feeType == InwardChargeType.ProfessionalCharge) {
                        double[] part = professionalFeePart.computeIfAbsent(family.billingIdOf(encId), k -> new double[2]);
                        part[0] += feeDiscount;
                        part[1] += feeMargin;
                    }
                }
            }
        }

        margin.putAll(toRowTypes(family.foldCharges(rawMargin)));
        discount.putAll(toRowTypes(family.foldCharges(rawDiscount)));
    }

    /** The given admissions, loaded read only like every other entity here. */
    public List<PatientEncounter> fetchEncountersByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return new ArrayList<>();
        }
        Map<String, Object> params = new HashMap<>();
        params.put("ids", ids);
        List<PatientEncounter> found = patientEncounterFacade.findByJpql(
                "select c from PatientEncounter c where c.id in :ids", params, TemporalType.TIMESTAMP);
        return found == null ? new ArrayList<>() : found;
    }

    /**
     * Service charge (margin) and discount per charge type for the Inpatient
     * Income Ledger (issue #27477): Map&lt;encounterId, Map&lt;type, double[]{margin,
     * discount}&gt;&gt;. The per-type view of
     * {@link #fetchDiscountAndMarginByEncounter}: child encounters are folded
     * into their mother, and a package-covered type carries no margin or
     * discount. Fees with no staff or no Staff-type fee have no charge type,
     * so they are in that total but not here.
     *
     * @param packageCoveredTypes filled with the charge types that each package
     *                            admission's package covers, which show the
     *                            package's price
     */
    public Map<Long, Map<InwardChargeType, double[]>> fetchMarginAndDiscountPerChargeType(
            List<PatientEncounter> encounters, Map<Long, Set<InwardChargeType>> packageCoveredTypes) {
        Map<Long, Map<InwardChargeType, double[]>> result = new HashMap<>();
        if (encounters == null || encounters.isEmpty()) {
            return result;
        }
        Family family = family(encounters);
        Map<Long, Map<InwardChargeType, Double>> margin = new HashMap<>();
        Map<Long, Map<InwardChargeType, Double>> discount = new HashMap<>();
        fetchMarginAndDiscountByChargeType(family, margin, discount, new HashMap<>());
        addPerChargeType(result, margin, 0, 1);
        addPerChargeType(result, discount, 1, 1);

        Map<Long, Map<InwardChargeType, Double>> droppedMargin = new HashMap<>();
        Map<Long, Map<InwardChargeType, Double>> droppedDiscount = new HashMap<>();
        for (Map.Entry<Long, PackagePricing> e : packageAdjustments(family, null).entrySet()) {
            droppedMargin.put(e.getKey(), e.getValue().adjustment.getDroppedMargin());
            droppedDiscount.put(e.getKey(), e.getValue().adjustment.getDroppedDiscount());
            packageCoveredTypes.put(e.getKey(), e.getValue().coveredTypes);
        }
        addPerChargeType(result, droppedMargin, 0, -1);
        addPerChargeType(result, droppedDiscount, 1, -1);
        return result;
    }

    private void addPerChargeType(Map<Long, Map<InwardChargeType, double[]>> target,
            Map<Long, Map<InwardChargeType, Double>> source, int index, int sign) {
        for (Map.Entry<Long, Map<InwardChargeType, Double>> e : source.entrySet()) {
            Map<InwardChargeType, double[]> inner = target.computeIfAbsent(
                    e.getKey(), k -> new EnumMap<>(InwardChargeType.class));
            for (Map.Entry<InwardChargeType, Double> ie : e.getValue().entrySet()) {
                inner.computeIfAbsent(ie.getKey(), k -> new double[2])[index] += sign * ie.getValue();
            }
        }
    }

    /**
     * Medicine issued by departments of one type, before package pricing:
     * Map&lt;encounterId, double[]{gross, margin}&gt;, child encounters folded into
     * their mother. The issuing department is found the same way as on the
     * final bill (InwardBeanController.calGrossCostOfIssueByBill with a
     * department type): a return or cancellation belongs to the department of
     * the bill it reverses, and an issue on request to the requested department.
     */
    public Map<Long, double[]> fetchMedicineTotalsByDepartmentType(
            List<PatientEncounter> encounters, DepartmentType departmentType) {
        if (encounters == null || encounters.isEmpty()) {
            return new HashMap<>();
        }
        Family family = family(encounters);
        String jpql = "select pe.id, sum(b.total), sum(b.netTotal)"
                + " from Bill b"
                + " join b.patientEncounter pe"
                + " left join b.department dept"
                + " left join b.billedBill bb"
                + " left join bb.department bbDept"
                + " left join b.referenceBill rb"
                + " left join rb.fromDepartment rbFromDept"
                + " left join rb.department rbDept"
                + " where b.retired = false"
                + " and b.billTypeAtomic in :btas"
                + " and pe in :encs"
                + " and ("
                + " (bb is not null and bbDept.departmentType = :type)"
                + " or (bb is null and type(b) = BilledBill and rb is not null and rbFromDept is not null and rbFromDept.departmentType = :type)"
                + " or (bb is null and type(b) = BilledBill and rb is not null and rbFromDept is null and rbDept.departmentType = :type)"
                + " or (bb is null and (type(b) <> BilledBill or rb is null) and dept.departmentType = :type)"
                + " )"
                + " group by pe.id";
        Map<String, Object> params = new HashMap<>();
        params.put("btas", InwardMedicineBillTypes.ALL);
        params.put("encs", family.all);
        params.put("type", departmentType);
        Map<Long, double[]> raw = new HashMap<>();
        List<Object[]> rows = patientEncounterFacade.findObjectArrayByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (rows != null) {
            for (Object[] r : rows) {
                double gross = r[1] == null ? 0.0 : ((Number) r[1]).doubleValue();
                double net = r[2] == null ? 0.0 : ((Number) r[2]).doubleValue();
                raw.put((Long) r[0], new double[]{gross, net - gross});
            }
        }
        return family.foldArrays(raw);
    }

    /** As fetchMedicineTotalsByDepartmentType, for the issues of all departments. */
    public Map<Long, double[]> fetchMedicineIssueTotals(List<PatientEncounter> encounters) {
        if (encounters == null || encounters.isEmpty()) {
            return new HashMap<>();
        }
        Family family = family(encounters);
        Map<Long, double[]> raw = new HashMap<>();
        for (Map.Entry<Long, double[]> e
                : fetchIssueBillTotals(family.all, InwardMedicineBillTypes.ALL, null).entrySet()) {
            raw.put(e.getKey(), new double[]{e.getValue()[0], e.getValue()[1] - e.getValue()[0]});
        }
        return family.foldArrays(raw);
    }

    /**
     * Services and outside charges filed under Medicine, which no department
     * issued, before package pricing: Map&lt;encounterId, Map&lt;service name,
     * double[]{gross, margin, discount}&gt;&gt;, child encounters folded into
     * their mother. The same rows and values that fetchInwardBillItemCharges
     * and fetchOutsideBillItemCharges count as Medicine.
     */
    public Map<Long, Map<String, double[]>> fetchMedicineServicesByName(List<PatientEncounter> encounters) {
        if (encounters == null || encounters.isEmpty()) {
            return new HashMap<>();
        }
        Family family = family(encounters);
        Map<String, Object> params = new HashMap<>();
        params.put("btp", BillType.InwardBill);
        params.put("encs", family.all);
        params.put("med", InwardChargeType.Medicine);
        List<Object[]> rows = resolveItemChargeTypes(patientEncounterFacade.findObjectArrayByJpql(
                "select enc.id, i.inwardChargeType, bi.inwardChargeType, i.name,"
                + " sum(bi.grossValue), sum(bi.marginValue), sum(bi.discount)"
                + " from BillItem bi join bi.bill b join b.patientEncounter enc join bi.item i"
                + " where bi.retired = false"
                + " and b.retired = false"
                + " and b.billType = :btp"
                + " and enc in :encs"
                + " and (i.inwardChargeType = :med or i.inwardChargeType is null)"
                + " group by enc.id, i.inwardChargeType, bi.inwardChargeType, i.name",
                params, TemporalType.TIMESTAMP));
        params.put("btp", BillType.InwardOutSideBill);
        List<Object[]> outside = patientEncounterFacade.findObjectArrayByJpql(
                "select enc.id, bi.inwardChargeType, i.name, sum(bi.netValue)"
                + " from BillItem bi join bi.bill b join b.patientEncounter enc left join bi.item i"
                + " where bi.retired = false"
                + " and b.retired = false"
                + " and b.billType = :btp"
                + " and enc in :encs"
                + " and bi.inwardChargeType = :med"
                + " group by enc.id, bi.inwardChargeType, i.name",
                params, TemporalType.TIMESTAMP);
        if (outside != null) {
            rows.addAll(outside);
        }
        return sumMedicineRowsByName(family, rows);
    }

    /**
     * The staff fees inside the services of fetchMedicineServicesByName, by the
     * same names and in the same form. The Medicine part of fetchStaffFees.
     */
    public Map<Long, Map<String, double[]>> fetchMedicineServiceStaffFeesByName(List<PatientEncounter> encounters) {
        if (encounters == null || encounters.isEmpty()) {
            return new HashMap<>();
        }
        Family family = family(encounters);
        Map<String, Object> params = new HashMap<>();
        params.put("btp", BillType.InwardBill);
        params.put("encs", family.all);
        params.put("med", InwardChargeType.Medicine);
        return sumMedicineRowsByName(family, resolveItemChargeTypes(patientEncounterFacade.findObjectArrayByJpql(
                "select enc.id, i.inwardChargeType, bi.inwardChargeType, i.name,"
                + " sum(coalesce(bf.feeGrossValue, bf.feeValue)), sum(bf.feeMargin), sum(bf.feeDiscount)"
                + " from BillFee bf join bf.bill b join b.patientEncounter enc join bf.staff st"
                + " join bf.billItem bi join bi.item i"
                + " where bf.retired = false"
                + " and bi.retired = false"
                + " and b.retired = false"
                + " and b.billType = :btp"
                + " and enc in :encs"
                + " and (i.inwardChargeType = :med or i.inwardChargeType is null)"
                + professionalFeeClassificationService.excludeCollectedByDoctor("bf")
                + " group by enc.id, i.inwardChargeType, bi.inwardChargeType, i.name",
                params, TemporalType.TIMESTAMP)));
    }

    /** Rows of {encounter id, charge type, service name, gross, margin, discount}, the Medicine ones only. */
    private Map<Long, Map<String, double[]>> sumMedicineRowsByName(Family family, List<Object[]> rows) {
        Map<Long, Map<String, double[]>> result = new HashMap<>();
        for (Object[] r : rows) {
            if (r[1] != InwardChargeType.Medicine) {
                continue;
            }
            String name = r[2] == null || ((String) r[2]).trim().isEmpty()
                    ? "Medicine (Outside Charge)" : ((String) r[2]).trim();
            double[] total = result.computeIfAbsent(family.billingIdOf((Long) r[0]), k -> new HashMap<>())
                    .computeIfAbsent(name, k -> new double[3]);
            for (int i = 3; i < r.length; i++) {
                total[i - 3] += r[i] == null ? 0.0 : ((Number) r[i]).doubleValue();
            }
        }
        return result;
    }

    /**
     * Fees that belong to a doctor or other staff member, from professional
     * fee bills and from service bills, by the charge type the journal counts
     * them under: Map&lt;encounterId, Map&lt;type, double[]{gross, margin,
     * discount}&gt;&gt;, child encounters folded into their mother. Fees
     * collected by the doctor are left out, as on every bill.
     *
     * @param technicianOnly true for the fees that the Inward Technician
     *                       Charges Report shows; false for all of them, as in
     *                       the Inpatient Professional Payment Report
     */
    public Map<Long, Map<InwardChargeType, double[]>> fetchStaffFees(
            List<PatientEncounter> encounters, boolean technicianOnly) {
        Map<Long, Map<InwardChargeType, double[]>> result = new HashMap<>();
        if (encounters == null || encounters.isEmpty()) {
            return result;
        }
        Family family = family(encounters);
        Map<String, Object> params = new HashMap<>();
        params.put("proBill", BillType.InwardProfessional);
        params.put("serviceBill", BillType.InwardBill);
        params.put("ftp", FeeType.Staff);
        params.put("encs", family.all);
        String jpql = "select enc.id, i.inwardChargeType, bi.inwardChargeType, b.billType, bf.professionalFeeCategory,"
                + " sum(coalesce(bf.feeGrossValue, bf.feeValue)), sum(bf.feeMargin), sum(bf.feeDiscount)"
                + " from BillFee bf join bf.bill b join b.patientEncounter enc join bf.staff st"
                + " left join bf.billItem bi left join bi.item i left join bf.fee fe"
                + " left join bf.speciality fsp left join st.speciality ssp"
                + " where bf.retired = false"
                + " and b.retired = false"
                + " and enc in :encs"
                + " and ((b.billType = :proBill and fe.feeType = :ftp)"
                + " or (b.billType = :serviceBill and bi.retired = false and i is not null))"
                + professionalFeeClassificationService.excludeCollectedByDoctor("bf");
        if (technicianOnly) {
            params.put("technicianType", InwardChargeType.TechnicianAndParamedicalCharge);
            jpql += " and fe.feeType = :ftp"
                    + " and (bf.professionalFeeCategory = :technicianType or (b.billType = :serviceBill and ("
                    + professionalFeeClassificationService.legacyServiceTechnicianCondition(params) + ")))";
        }
        jpql += " group by enc.id, i.inwardChargeType, bi.inwardChargeType, b.billType, bf.professionalFeeCategory";
        List<Object[]> rows = resolveItemChargeTypes(
                patientEncounterFacade.findObjectArrayByJpql(jpql, params, TemporalType.TIMESTAMP));
        for (Object[] r : rows) {
            InwardChargeType type = (InwardChargeType) r[1];
            if (r[2] == BillType.InwardProfessional) {
                type = r[3] == null ? InwardChargeType.ProfessionalCharge : (InwardChargeType) r[3];
            }
            double[] total = result.computeIfAbsent(family.billingIdOf((Long) r[0]), k -> new EnumMap<>(InwardChargeType.class))
                    .computeIfAbsent(professionalFeeClassificationService.rowTypeFor(type), k -> new double[3]);
            for (int i = 0; i < 3; i++) {
                total[i] += r[i + 4] == null ? 0.0 : ((Number) r[i + 4]).doubleValue();
            }
        }
        return result;
    }

    private void addDiscountMarginRows(Map<Long, double[]> result, List<Object[]> rows, int offset) {
        if (rows == null) {
            return;
        }
        for (Object[] r : rows) {
            double disc = r[1] == null ? 0.0 : ((Number) r[1]).doubleValue();
            double marg = r[2] == null ? 0.0 : ((Number) r[2]).doubleValue();
            double[] bucket = result.computeIfAbsent((Long) r[0], k -> new double[4]);
            bucket[offset] += disc;
            bucket[offset + 1] += marg;
        }
    }

    private void addIssueMargins(Map<Long, double[]> result, Map<Long, double[]> issueTotals) {
        for (Map.Entry<Long, double[]> e : issueTotals.entrySet()) {
            double margin = e.getValue()[1] - e.getValue()[0];
            if (margin != 0.0) {
                result.computeIfAbsent(e.getKey(), k -> new double[4])[3] += margin;
            }
        }
    }
}
