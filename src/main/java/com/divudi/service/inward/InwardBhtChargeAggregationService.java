package com.divudi.service.inward;

import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.inward.AdmissionStatus;
import com.divudi.core.data.inward.CalculationMethod;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.data.inward.InwardMedicineBillTypes;
import com.divudi.core.entity.Consultant;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.inward.AdmissionType;
import com.divudi.core.entity.inward.PatientRoom;
import com.divudi.core.entity.inward.TimedItem;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PatientRoomFacade;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.ejb.Stateless;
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
 */
@Stateless
public class InwardBhtChargeAggregationService implements Serializable {

    @EJB
    private PatientEncounterFacade patientEncounterFacade;
    @EJB
    private BillFeeFacade billFeeFacade;
    @EJB
    private PatientRoomFacade patientRoomFacade;
    @EJB
    private InwardProfessionalFeeClassificationService professionalFeeClassificationService;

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
                "select distinct c from PatientEncounter c where c.retired = false");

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
    // Charge totals per InwardChargeType (moved from InwardInvoiceJournalController)
    // -------------------------------------------------------------------------
    public Map<Long, Map<InwardChargeType, Double>> fetchChargesByEncounter(
            List<PatientEncounter> encounters) {

        Map<Long, Map<InwardChargeType, Double>> result = new HashMap<>();

        mergeChargeMaps(result, fetchBillItemCharges(encounters));
        mergeChargeMaps(result, fetchUnbilledTimedItemCharges(encounters));
        mergeChargeMaps(result, fetchAdmissionFeeCharges(encounters));
        mergeChargeMaps(result, fetchPatientRoomCalculatedCharges(encounters));
        mergeChargeMaps(result, fetchPatientRoomServiceItemCharges(encounters));
        mergeChargeMaps(result, fetchServiceItemsUnderOtherChargeTypes(encounters));
        mergeChargeMaps(result, fetchProfessionalFeeCharges(encounters));
        mergeChargeMaps(result, fetchAssistingFeeCharges(encounters));
        mergeChargeMaps(result, fetchIssueBillGross(encounters, InwardMedicineBillTypes.ALL, null, InwardChargeType.Medicine));
        mergeChargeMaps(result, fetchIssueBillGross(encounters, null, BillType.StoreBhtPre, InwardChargeType.GeneralIssuing));

        return toRowTypes(result);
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

    private List<InwardChargeType> chargeTypesByCalculationMethod(CalculationMethod method) {
        List<InwardChargeType> types = new ArrayList<>();
        for (InwardChargeType ct : InwardChargeType.values()) {
            if (ct.getCalculationMethod() == method) {
                types.add(ct);
            }
        }
        return types;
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
     * BILL_ITEM (default) charge types: BillItem on InwardBill/InwardOutSideBill
     * only — a whitelist, which excludes both INWARD_FINAL_BILL and
     * INWARD_ORIGINAL_FINAL_BILL discharge-snapshot bills (bug #6 fix).
     */
    private Map<Long, Map<InwardChargeType, Double>> fetchBillItemCharges(List<PatientEncounter> encounters) {
        List<InwardChargeType> types = chargeTypesByCalculationMethod(CalculationMethod.BILL_ITEM);
        if (types.isEmpty()) {
            return new HashMap<>();
        }

        String jpql = "select enc.id, bi.inwardChargeType, sum(bi.grossValue)"
                + " from BillItem bi join bi.bill b join b.patientEncounter enc"
                + " where bi.retired = false"
                + " and b.retired = false"
                + " and b.billType in :btps"
                + " and enc in :encs"
                + " and bi.inwardChargeType in :types"
                + " group by enc.id, bi.inwardChargeType";

        Map<String, Object> params = new HashMap<>();
        params.put("btps", Arrays.asList(BillType.InwardBill, BillType.InwardOutSideBill));
        params.put("encs", encounters);
        params.put("types", types);

        List<Object[]> rows = patientEncounterFacade.findObjectArrayByJpql(jpql, params, TemporalType.TIMESTAMP);
        return collectChargeTypeRows(rows);
    }

    /**
     * Timed services that have no BillItem yet (PatientItem.billItem is null).
     * New timed services get an InwardBill BillItem when they are added, which
     * fetchBillItemCharges already counts; older ones may only exist as a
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
     * ADMISSION_FEE: a flat AdmissionType.admissionFee value, not persisted as
     * a BillItem — read straight off the already-loaded encounter list. Services
     * filed under Admission Fee are added by fetchServiceItemsUnderOtherChargeTypes.
     */
    private Map<Long, Map<InwardChargeType, Double>> fetchAdmissionFeeCharges(List<PatientEncounter> encounters) {
        Map<Long, Map<InwardChargeType, Double>> result = new HashMap<>();
        for (PatientEncounter enc : encounters) {
            if (enc.getAdmissionType() == null || enc.getId() == null) {
                continue;
            }
            double fee = enc.getAdmissionType().getAdmissionFee();
            if (fee == 0.0) {
                continue;
            }
            result.computeIfAbsent(enc.getId(), k -> new EnumMap<>(InwardChargeType.class))
                  .merge(InwardChargeType.AdmissionFee, fee, Double::sum);
        }
        return result;
    }

    /** PATIENT_ROOM — time-based half: PatientRoom.getCalculatedXxxCharge() per encounter. */
    private Map<Long, Map<InwardChargeType, Double>> fetchPatientRoomCalculatedCharges(List<PatientEncounter> encounters) {
        Map<Long, Map<InwardChargeType, Double>> result = new HashMap<>();

        String jpql = "select pr from PatientRoom pr join pr.patientEncounter enc"
                + " where pr.retired = false"
                + " and enc in :encs";
        Map<String, Object> params = new HashMap<>();
        params.put("encs", encounters);

        List<PatientRoom> rooms = patientRoomFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (rooms == null) {
            return result;
        }
        for (PatientRoom pr : rooms) {
            PatientEncounter enc = pr.getPatientEncounter();
            if (enc == null || enc.getId() == null) {
                continue;
            }
            Map<InwardChargeType, Double> inner = result.computeIfAbsent(
                    enc.getId(), k -> new EnumMap<>(InwardChargeType.class));
            mergeIfNonZero(inner, InwardChargeType.RoomCharges, pr.getCalculatedRoomCharge());
            mergeIfNonZero(inner, InwardChargeType.MOCharges, pr.getCalculatedMoCharge());
            mergeIfNonZero(inner, InwardChargeType.NursingCharges, pr.getCalculatedNursingCharge());
            mergeIfNonZero(inner, InwardChargeType.LinenCharges, pr.getCalculatedLinenCharge());
            mergeIfNonZero(inner, InwardChargeType.AdministrationCharge, pr.getCalculatedAdministrationCharge());
            mergeIfNonZero(inner, InwardChargeType.MedicalCareICU, pr.getCalculatedMedicalCareCharge());
            mergeIfNonZero(inner, InwardChargeType.MaintainCharges, pr.getCalculatedMaintainCharge());
        }
        return result;
    }

    private void mergeIfNonZero(Map<InwardChargeType, Double> map, InwardChargeType type, double value) {
        if (value != 0.0) {
            map.merge(type, value, Double::sum);
        }
    }

    /** PATIENT_ROOM — service-item half: BillItems filed directly under a PATIENT_ROOM charge type on InwardBill. */
    private Map<Long, Map<InwardChargeType, Double>> fetchPatientRoomServiceItemCharges(List<PatientEncounter> encounters) {
        List<InwardChargeType> types = chargeTypesByCalculationMethod(CalculationMethod.PATIENT_ROOM);
        if (types.isEmpty()) {
            return new HashMap<>();
        }

        String jpql = "select enc.id, bi.inwardChargeType, sum(bi.grossValue)"
                + " from BillItem bi join bi.bill b join b.patientEncounter enc"
                + " where bi.retired = false"
                + " and b.retired = false"
                + " and b.billType = :btp"
                + " and enc in :encs"
                + " and bi.inwardChargeType in :types"
                + " group by enc.id, bi.inwardChargeType";

        Map<String, Object> params = new HashMap<>();
        params.put("btp", BillType.InwardBill);
        params.put("encs", encounters);
        params.put("types", types);

        List<Object[]> rows = patientEncounterFacade.findObjectArrayByJpql(jpql, params, TemporalType.TIMESTAMP);
        return collectChargeTypeRows(rows);
    }

    /**
     * Service BillItems on InwardBill filed under a charge type whose main source
     * is not a BillItem (ADMISSION_FEE, BILL_FEE, PHARMACY_BILL, STORE_BILL), for
     * example an "Admission Fee" service. The interim bill adds every InwardBill
     * item to its charge type on top of that type's main source
     * (BhtSummeryController.setServiceTotCategoryWise), so the journal must too.
     * No overlap with the other sources: BillFee reads InwardProfessional bills
     * and the pharmacy/store queries read their own bill types.
     */
    private Map<Long, Map<InwardChargeType, Double>> fetchServiceItemsUnderOtherChargeTypes(List<PatientEncounter> encounters) {
        List<InwardChargeType> types = new ArrayList<>();
        types.addAll(chargeTypesByCalculationMethod(CalculationMethod.ADMISSION_FEE));
        types.addAll(chargeTypesByCalculationMethod(CalculationMethod.BILL_FEE));
        types.addAll(chargeTypesByCalculationMethod(CalculationMethod.PHARMACY_BILL));
        types.addAll(chargeTypesByCalculationMethod(CalculationMethod.STORE_BILL));
        if (types.isEmpty()) {
            return new HashMap<>();
        }

        String jpql = "select enc.id, bi.inwardChargeType, sum(bi.grossValue)"
                + " from BillItem bi join bi.bill b join b.patientEncounter enc"
                + " where bi.retired = false"
                + " and b.retired = false"
                + " and b.billType = :btp"
                + " and enc in :encs"
                + " and bi.inwardChargeType in :types"
                + " group by enc.id, bi.inwardChargeType";

        Map<String, Object> params = new HashMap<>();
        params.put("btp", BillType.InwardBill);
        params.put("encs", encounters);
        params.put("types", types);

        List<Object[]> rows = patientEncounterFacade.findObjectArrayByJpql(jpql, params, TemporalType.TIMESTAMP);
        return collectChargeTypeRows(rows);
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
     * ({@code netTotal - total}) is added to the service charge by
     * addIssueMargins.
     *
     * @param btas     bill type atomics to include, or null to use billType
     * @param billType bill type to include when btas is null
     */
    private Map<Long, Map<InwardChargeType, Double>> fetchIssueBillGross(List<PatientEncounter> encounters,
            List<BillTypeAtomic> btas, BillType billType, InwardChargeType chargeType) {
        Map<Long, Map<InwardChargeType, Double>> result = new HashMap<>();
        for (Map.Entry<Long, double[]> e : fetchIssueBillTotals(encounters, btas, billType).entrySet()) {
            double total = e.getValue()[0];
            if (total != 0.0) {
                result.computeIfAbsent(e.getKey(), k -> new EnumMap<>(InwardChargeType.class))
                      .merge(chargeType, total, Double::sum);
            }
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

    /**
     * Adds each encounter's medicine and store issue margin
     * ({@code Bill.netTotal - Bill.total}) to the service charge at
     * {@code index}. Issue bills carry no BillFee rows, so the BillFee
     * queries never see this margin.
     */
    private void addIssueMargins(Map<Long, double[]> result, List<PatientEncounter> encounters, int size, int index) {
        List<Map<Long, double[]>> sources = Arrays.asList(
                fetchIssueBillTotals(encounters, InwardMedicineBillTypes.ALL, null),
                fetchIssueBillTotals(encounters, null, BillType.StoreBhtPre));
        for (Map<Long, double[]> issueTotals : sources) {
            for (Map.Entry<Long, double[]> e : issueTotals.entrySet()) {
                double margin = e.getValue()[1] - e.getValue()[0];
                if (margin != 0.0) {
                    result.computeIfAbsent(e.getKey(), k -> new double[size])[index] += margin;
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Discount / service-charge totals (moved from InwardInvoiceJournalController)
    // -------------------------------------------------------------------------

    /**
     * Returns Map&lt;encounterId, double[]{discount, serviceCharge}&gt;, used by the
     * Invoice Journal report: the sum of the professional and other buckets of
     * {@link #fetchDiscountAndMarginSplitByProfessional}. Services on InwardBill
     * come from the bill lines (BillItem.discount and marginValue), staff fees
     * from the fee rows of InwardProfessional bills, and medicine and store
     * issues from netTotal - total.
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
     * Same filter as fetchDiscountAndMarginByEncounter(), but split by the SAME
     * criterion the gross charge split uses (fetchProfessionalFeeCharges /
     * fetchBillFeeCharges(consultantOnly=true)): a BillFee counts as "professional"
     * only if its bill is InwardProfessional AND its fee is Staff-type AND its
     * staff is a Consultant — i.e. exactly the ProfessionalCharge criterion, not
     * "any BillFee on an InwardProfessional bill" (which would also catch
     * DoctorAndNurses/assisting-staff fees and misroute their discount). Used by
     * the Professional & Other Fee Summary report (2026-08-15) to net each bucket
     * independently, consistently with how the gross totals are bucketed.
     *
     * otherJpql uses explicit LEFT JOINs on bf.fee/bf.staff, not the implicit
     * inner-join path navigation professionalJpql uses (BillFee.fee and
     * BillFee.staff are both nullable @ManyToOne). Writing bf.fee.feeType or
     * type(bf.staff) anywhere in a query — even inside NOT(...) — forces an
     * implicit inner join, which structurally drops any row with a null fee/staff
     * from the result set before the WHERE predicate is evaluated. That's correct
     * for professionalJpql (a null-staff row genuinely isn't professional), but
     * would have been wrong here: it silently dropped those rows from BOTH
     * buckets instead of counting them as "other" (CodeRabbit review, PR #22964).
     * Returns Map&lt;encounterId, double[]{professionalDiscount, professionalServiceCharge,
     * otherDiscount, otherServiceCharge}&gt;.
     */
    public Map<Long, double[]> fetchDiscountAndMarginSplitByProfessional(List<PatientEncounter> encounters) {
        Map<Long, double[]> result = new HashMap<>();

        // When the hospital merges assisting fees into professional, "professional"
        // widens to every staffed professional fee and "other" narrows by exactly the
        // same rows, so the two buckets stay complementary in both configurations.
        boolean merged = professionalFeeClassificationService.isMerged();

        String professionalJpql = "select bf.bill.patientEncounter.id, sum(bf.feeDiscount), sum(bf.feeMargin)"
                + " from BillFee bf left join bf.staff s"
                + " where bf.retired = false"
                + " and bf.bill.retired = false"
                + " and (bf.bill.billTypeAtomic is null or bf.bill.billTypeAtomic not in :excludedTypes)"
                + " and bf.bill.billType = :btp"
                + " and bf.fee.feeType = :ftp"
                + (merged ? " and s.id is not null" : " and type(s) = :staffClass")
                + " and bf.bill.patientEncounter in :encs"
                + " group by bf.bill.patientEncounter.id";

        String otherJpql = "select bf.bill.patientEncounter.id, sum(bf.feeDiscount), sum(bf.feeMargin)"
                + " from BillFee bf left join bf.fee f left join bf.staff s"
                + " where bf.retired = false"
                + " and bf.bill.retired = false"
                + " and (bf.bill.billTypeAtomic is null or bf.bill.billTypeAtomic not in :excludedTypes)"
                + " and bf.bill.billType = :btp"
                + " and (f.id is null or f.feeType != :ftp or s.id is null"
                + (merged ? ")" : " or type(s) != :staffClass)")
                + " and bf.bill.patientEncounter in :encs"
                + " group by bf.bill.patientEncounter.id";

        Map<String, Object> params = new HashMap<>();
        params.put("encs", encounters);
        params.put("excludedTypes", Arrays.asList(
                BillTypeAtomic.INWARD_FINAL_BILL, BillTypeAtomic.INWARD_ORIGINAL_FINAL_BILL));
        params.put("btp", BillType.InwardProfessional);
        params.put("ftp", FeeType.Staff);
        if (!merged) {
            params.put("staffClass", Consultant.class);
        }

        List<Object[]> professionalRows = patientEncounterFacade.findObjectArrayByJpql(professionalJpql, params, TemporalType.TIMESTAMP);
        if (professionalRows != null) {
            for (Object[] r : professionalRows) {
                Long encId = (Long) r[0];
                double disc = r[1] == null ? 0.0 : ((Number) r[1]).doubleValue();
                double marg = r[2] == null ? 0.0 : ((Number) r[2]).doubleValue();
                double[] bucket = result.computeIfAbsent(encId, k -> new double[4]);
                bucket[0] += disc;
                bucket[1] += marg;
            }
        }

        List<Object[]> otherRows = patientEncounterFacade.findObjectArrayByJpql(otherJpql, params, TemporalType.TIMESTAMP);
        if (otherRows != null) {
            for (Object[] r : otherRows) {
                Long encId = (Long) r[0];
                double disc = r[1] == null ? 0.0 : ((Number) r[1]).doubleValue();
                double marg = r[2] == null ? 0.0 : ((Number) r[2]).doubleValue();
                double[] bucket = result.computeIfAbsent(encId, k -> new double[4]);
                bucket[2] += disc;
                bucket[3] += marg;
            }
        }

        // Services on InwardBill: the margin and discount saved on the bill lines,
        // as the interim bill reads them. The BillFee rows of these bills are not
        // read, so a bill whose fee rows differ from its lines still counts once.
        // Only lines with a charge type on the bill line, the lines the gross
        // charge queries count, so margin is never counted without its gross.
        String serviceJpql = "select enc.id, sum(bi.discount), sum(bi.marginValue)"
                + " from BillItem bi join bi.bill b join b.patientEncounter enc join bi.item i"
                + " where bi.retired = false"
                + " and b.retired = false"
                + " and b.billType = :btp"
                + " and bi.inwardChargeType is not null"
                + " and enc in :encs"
                + " group by enc.id";
        Map<String, Object> serviceParams = new HashMap<>();
        serviceParams.put("btp", BillType.InwardBill);
        serviceParams.put("encs", encounters);
        List<Object[]> serviceRows = patientEncounterFacade.findObjectArrayByJpql(serviceJpql, serviceParams, TemporalType.TIMESTAMP);
        if (serviceRows != null) {
            for (Object[] r : serviceRows) {
                Long encId = (Long) r[0];
                double disc = r[1] == null ? 0.0 : ((Number) r[1]).doubleValue();
                double marg = r[2] == null ? 0.0 : ((Number) r[2]).doubleValue();
                double[] bucket = result.computeIfAbsent(encId, k -> new double[4]);
                bucket[2] += disc;
                bucket[3] += marg;
            }
        }

        addIssueMargins(result, encounters, 4, 3);
        return result;
    }
}
