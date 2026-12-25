/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.bean.inward;

import com.divudi.bean.common.BillBeanController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.CompanyShareAllocation;
import com.divudi.core.data.CountedServiceType;
import com.divudi.core.data.FinalBillPaidFigures;
import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ChargeItemTotal;
import com.divudi.core.data.dataStructure.DepartmentBillItems;
import com.divudi.core.data.inward.InwardChargeType;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Fee;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.PatientItem;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.PriceMatrix;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.inward.AdmissionType;
import com.divudi.core.entity.inward.InwardFee;
import com.divudi.core.entity.inward.PatientRoom;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.entity.inward.TheatreRoom;
import com.divudi.core.entity.inward.Room;
import com.divudi.core.entity.inward.RoomFacilityCharge;
import com.divudi.core.entity.inward.TimedItem;
import com.divudi.core.entity.inward.TimedItemFee;
import com.divudi.core.entity.inward.AdmissionNumber;
import com.divudi.core.entity.inward.PatientRoomTimedItemCharge;
import com.divudi.core.entity.inward.RoomFacilityTimedItem;
import com.divudi.core.facade.AdmissionFacade;
import com.divudi.core.facade.PatientRoomTimedItemChargeFacade;
import com.divudi.core.facade.RoomFacilityTimedItemFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.DepartmentFacade;
import com.divudi.core.facade.FeeFacade;
import com.divudi.core.facade.ItemFacade;
import com.divudi.core.facade.ItemFeeFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PatientItemFacade;
import com.divudi.core.facade.PatientRoomFacade;
import com.divudi.core.facade.PriceMatrixFacade;
import com.divudi.core.facade.RoomFacade;
import com.divudi.core.facade.TimedItemFeeFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.service.inward.TimedItemPricingService;
import java.io.Serializable;
import com.divudi.core.util.JsfUtil;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.EnumMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;

/**
 *
 * @author safrin
 */
@Named
@SessionScoped
public class InwardBeanController implements Serializable {

    @EJB
    private com.divudi.ejb.CreditBean creditBean;
    @EJB
    private PatientRoomFacade patientRoomFacade;
    @EJB
    PatientEncounterFacade patientEncounterFacade;
    @EJB
    private RoomFacade roomFacade;
    @EJB
    private BillFacade billFacade;
    @EJB
    private FeeFacade feeFacade;
    @EJB
    private DepartmentFacade departmentFacade;
    @EJB
    private ItemFacade itemFacade;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    PatientItemFacade patientItemFacade;
    @EJB
    private TimedItemFeeFacade timedItemFeeFacade;
    @EJB
    private TimedItemPricingService timedItemPricingService;
    @EJB
    private RoomFacilityTimedItemFacade roomFacilityTimedItemFacade;
    @EJB
    private PatientRoomTimedItemChargeFacade patientRoomTimedItemChargeFacade;
    @EJB
    private ItemFeeFacade itemFeeFacade;
    @EJB
    private PriceMatrixFacade priceMatrixFacade;
    @EJB
    private AdmissionFacade admissionFacade;
    @EJB
    private PatientEncounterFacade encounterFacade;
    @EJB
    BillNumberGenerator billNumberGenerator;
    @EJB
    private com.divudi.core.facade.EncounterCreditCompanyFacade encounterCreditCompanyFacade;

    @Inject
    BillBeanController billBean;
    @Inject
    InwardReportControllerBht inwardReportControllerBht;
    @Inject
    SessionController sessionController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    com.divudi.bean.common.PriceMatrixController priceMatrixController;
    @Inject
    com.divudi.service.inward.InwardProfessionalFeeClassificationService professionalFeeClassificationService;
    @javax.inject.Inject
    com.divudi.service.inward.InwardServiceItemChargeTypeService serviceItemChargeTypeService;
    /** Which admission type was in force at a date (#25814). */
    @javax.ejb.EJB
    com.divudi.service.inward.AdmissionTypeHistoryService admissionTypeHistoryService;

    private Long lastGeneratedBhtLong;

    public Long getLastGeneratedBhtLong() {
        return lastGeneratedBhtLong;
    }

    public String inwardDepositBillText(Bill b) {
        String template = sessionController.getDepartmentPreference().getInwardDepositBillTemplate();
        Map<String, String> replaceables = Bill.toMap(b);
        return CommonFunctions.replaceText(replaceables, template);
    }

    public List<BillItem> createBillItems(Item item, PatientEncounter patientEncounter) {
        String sql = "SELECT  b FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and b.item=:itm"
                + " and b.bill.patientEncounter=:pe ";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        hm.put("pe", patientEncounter);
        hm.put("itm", item);
        return getBillItemFacade().findByJpql(sql, hm, TemporalType.TIME);
    }

    /**
     * Inward service BillItems for the "Inward Services" breakdown.
     * <p>
     * TimedItems are excluded because the breakdown screens list them
     * separately from their PatientItems (see
     * {@code resources/inward/breakDown/timedService.xhtml}); leaving them in
     * would show each timed service twice on the same page.
     */
    public List<BillItem> fetchBillItems(PatientEncounter patientEncounter) {
        String sql = "SELECT  b FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and type(b.item)!=:cls "
                + " and b.bill.patientEncounter=:pe ";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        hm.put("cls", TimedItem.class);
        hm.put("pe", patientEncounter);
        return getBillItemFacade().findByJpql(sql, hm);
    }

    /**
     * Uncached variant of {@link #fetchBillItems(PatientEncounter)}; TimedItems
     * are excluded for the same reason.
     */
    public List<BillItem> fetchEagerBillItems(PatientEncounter patientEncounter) {
        String sql = "SELECT  b FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and type(b.item)!=:cls "
                + " and b.bill.patientEncounter=:pe ";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        hm.put("cls", TimedItem.class);
        hm.put("pe", patientEncounter);
        return getBillItemFacade().findByJpqlWithoutCache(sql, hm);
    }

    public List<BillItem> fetchBillItems(BillType billType, Bill bill) {
        String sql = "SELECT  b FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and type(b.bill)=:class ";
        HashMap hm = new HashMap();
        hm.put("btp", billType);
        hm.put("class", bill.getClass());
        return getBillItemFacade().findByJpql(sql, hm);
    }

    public List<BillItem> fetchBillItems(PatientEncounter patientEncounter, InwardChargeType inwardChargeType) {
        String sql = "SELECT  b FROM BillItem b "
                + " WHERE b.retired=false "
                + " and " + serviceItemChargeTypeService.lineCountsUnderJpql("b", "inw", inwardChargeType)
                + " and b.bill.billType=:btp "
                + " and b.bill.patientEncounter=:pe ";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        hm.put("inw", inwardChargeType);
        hm.put("pe", patientEncounter);
        return getBillItemFacade().findByJpql(sql, hm, TemporalType.TIME);
    }

    public List<BillFee> fetchBillFees(PatientEncounter patientEncounter) {
        String sql = "SELECT  b FROM BillFee b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and b.bill.patientEncounter=:pe ";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        hm.put("pe", patientEncounter);
        return billFeeFacade.findByJpql(sql, hm, TemporalType.TIME);
    }

    public List<BillFee> fetchBillFees(PatientEncounter patientEncounter, InwardChargeType inwardChargeType) {
        String sql = "SELECT  b FROM BillFee b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and b.billItem.item.inwardChargeType=:inw "
                + " and b.bill.patientEncounter=:pe ";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        hm.put("inw", inwardChargeType);
        hm.put("pe", patientEncounter);
        return billFeeFacade.findByJpql(sql, hm, TemporalType.TIME);
    }

    public boolean checkRoomDischarge(Date date, PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT pr FROM PatientRoom pr "
                + " where pr.retired=false"
                + " and pr.dischargedAt>:dt "
                + " and pr.patientEncounter=:pe ";
        hm.put("pe", patientEncounter);
        hm.put("dt", date);
        PatientRoom tmp = getPatientRoomFacade().findFirstByJpql(sql, hm, TemporalType.TIMESTAMP);

        if (tmp != null) {
            return true;
        }

        return false;
    }

    public double calTimedPatientItemByInwardChargeType(InwardChargeType inwardChargeType, PatientEncounter patientEncounter) {

        HashMap hm = new HashMap();
        String sql = " SELECT sum(i.serviceValue) "
                + " FROM PatientItem i where "
                + " type(i.item)=:cls "
                + " and i.retired=false "
                + " and i.billItem is null "
                + " and i.patientEncounter=:pe "
                + " and i.item.inwardChargeType=:inw ";
        hm.put("pe", patientEncounter);
        hm.put("cls", TimedItem.class);
        hm.put("inw", inwardChargeType);
        return getPatientItemFacade().findDoubleByJpql(sql, hm);

    }

    public List<BillItem> getIssueBillItemByInwardChargeType(PatientEncounter patientEncounter, BillType billType) {
        String sql = "Select s From BillItem s"
                + " where s.retired=false"
                + " and s.bill.billType=:btp"
                + " and s.bill.patientEncounter=:pe ";

        HashMap hm = new HashMap();
        hm.put("btp", billType);
        hm.put("pe", patientEncounter);

        return getBillItemFacade().findByJpql(sql, hm);

    }

    public Double[] fetchDiscountAndNetTotalByBillItem(Bill b) {
        String sql = "Select sum(s.discount),"
                + " sum(s.netValue) "
                + "  From BillItem s"
                + " where s.retired=false"
                + " and s.bill=:bill";

        HashMap hm = new HashMap();
        hm.put("bill", b);

        Object[] obj = getBillItemFacade().findAggregateModified(sql, hm, TemporalType.DATE);

        if (obj == null) {
            Double[] dbl = new Double[2];
            dbl[0] = 0.0;
            dbl[0] = 0.0;

            return dbl;
        }

        return Arrays.copyOf(obj, obj.length, Double[].class);

    }

    public List<Bill> fetchIssueBills(PatientEncounter patientEncounter, BillType billType) {
        String sql = "Select distinct(s.bill)"
                + "  From BillItem s"
                + " where s.retired=false"
                + " and s.bill.billType=:btp"
                + " and s.bill.patientEncounter=:pe ";

        HashMap hm = new HashMap();
        hm.put("btp", billType);
        hm.put("pe", patientEncounter);

        return billFacade.findByJpql(sql, hm);

    }

    public double calIssueBillItemDiscountByInwardChargeType(PatientEncounter patientEncounter, BillType billType) {
        String sql = "Select sum(s.discount) From BillItem s"
                + " where s.retired=false"
                + " and s.bill.billType=:btp"
                + " and s.bill.patientEncounter=:pe ";

        HashMap hm = new HashMap();
        hm.put("btp", billType);
        hm.put("pe", patientEncounter);

        return getBillItemFacade().findDoubleByJpql(sql, hm);

    }

    public double getTimedItemFeeTotalByInwardChargeType(InwardChargeType inwardChargeType, PatientEncounter patientEncounter, List<PatientEncounter> cpts) {

        HashMap hm = new HashMap();
        String sql = " SELECT sum(i.serviceValue) "
                + " FROM PatientItem i where "
                + " type(i.item)=:cls "
                + " and i.retired=false "
                + " and i.billItem is null "
                + " and i.patientEncounter IN :pe "
                + " and i.item.inwardChargeType=:inw ";
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        hm.put("cls", TimedItem.class);
        hm.put("inw", inwardChargeType);
        double dbl = getPatientItemFacade().findDoubleByJpql(sql, hm);

        return dbl;
    }

    /**
     * OPTIMIZED: Bulk version - fetches all timed item fee totals in ONE query
     * <p>
     * Only PatientItems with no BillItem are counted here. A timed service that
     * already has a BillItem is charged through
     * {@link #calServiceBillItemsTotalByInwardChargeTypeBulk}, which sums every
     * BillItem on an InwardBill regardless of item type — counting it on both
     * sides would double-charge the patient. The same {@code billItem is null}
     * guard therefore applies to every PatientItem query that feeds a total or
     * a discount.
     */
    public Map<InwardChargeType, Double> getTimedItemFeeTotalByInwardChargeTypeBulk(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        HashMap hm = new HashMap();
        String sql = " SELECT i.item.inwardChargeType, sum(i.serviceValue) "
                + " FROM PatientItem i WHERE "
                + " type(i.item)=:cls "
                + " AND i.retired=false "
                + " AND i.billItem is null "
                + " AND i.patientEncounter IN :pe "
                + " GROUP BY i.item.inwardChargeType";

        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        hm.put("cls", TimedItem.class);

        List<Object[]> results = getPatientItemFacade().findObjectsArrayByJpql(sql, hm, TemporalType.TIMESTAMP);

        Map<InwardChargeType, Double> totalsMap = new HashMap<>();
        if (results != null) {
            for (Object[] row : results) {
                InwardChargeType chargeType = (InwardChargeType) row[0];
                Double total = row[1] != null ? ((Number) row[1]).doubleValue() : 0.0;
                totalsMap.merge(professionalFeeClassificationService.rowTypeFor(chargeType), total, Double::sum);
            }
        }

        return totalsMap;
    }

    public List<PatientItem> fetchTimedPatientItemByInwardChargeType(InwardChargeType inwardChargeType, PatientEncounter patientEncounter) {

        HashMap hm = new HashMap();
        String sql = " SELECT i "
                + " FROM PatientItem i where "
                + " type(i.item)=:cls "
                + " and i.retired=false "
                + " and i.billItem is null "
                + " and i.patientEncounter=:pe "
                + " and i.item.inwardChargeType=:inw ";
        hm.put("pe", patientEncounter);
        hm.put("cls", TimedItem.class);
        hm.put("inw", inwardChargeType);
        return getPatientItemFacade().findByJpql(sql, hm);

    }

    public List<PatientRoom> fetchPatientRoomAll(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        HashMap hm = new HashMap();
        String sql = "SELECT pr FROM PatientRoom pr "
                + " where pr.retired=false"
                + " and pr.patientEncounter in :pe "
                + " order by pr.createdAt";
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        return getPatientRoomFacade().findByJpql(sql, hm);

    }

    public double calCostOfIssue(PatientEncounter patientEncounter, BillType billType, List<PatientEncounter> cpts) {
        String sql;
        HashMap hm;
        sql = "SELECT  sum(b.grossValue+b.marginValue)"
                + " FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and  b.bill.patientEncounter IN :pe";
        hm = new HashMap();
        hm.put("btp", billType);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        return getBillItemFacade().findDoubleByJpql(sql, hm);

    }

    public double calNetCostOfIssue(PatientEncounter patientEncounter, BillType billType, List<PatientEncounter> cpts) {
        String sql = "SELECT sum(b.netTotal)"
                + " FROM Bill b"
                + " WHERE b.retired=false"
                + " and b.billType=:btp"
                + " and b.patientEncounter IN :pe";
        HashMap hm = new HashMap();
        hm.put("btp", billType);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        return getBillFacade().findDoubleByJpql(sql, hm);
    }

    public double calCostOfIssueByBill(PatientEncounter patientEncounter, List<BillTypeAtomic> btas, List<PatientEncounter> cpts) {
        String sql;
        HashMap hm;
        sql = "SELECT  sum(b.netTotal)"
                + " FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billTypeAtomic IN :btp "
                + " and  b.patientEncounter IN :pe";
        hm = new HashMap();
        hm.put("btp", btas);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        return getBillItemFacade().findDoubleByJpql(sql, hm);
    }

    /**
     * Same filter as {@link #calCostOfIssueByBill(PatientEncounter, List, List)}, but sums
     * {@code Bill.total} (gross, pre-margin) instead of {@code Bill.netTotal}. Exists so the
     * Medicine charge category can report gross and margin as their own breakout lines —
     * previously only {@code .setTotal(...)} (net) was ever called for Medicine in
     * {@code BhtSummeryController.setKnownChargeTot()}, so the Interim Bill's "Service Charge
     * (Margin)" line always showed 0.00 for Medicine even though the margin was correctly
     * applied to every pharmacy bill (QA report, 2026-10-01).
     *
     * <p>Margin is deliberately derived as {@code netTotal - gross} by the caller rather than
     * summed from a third {@code Bill.margin} field: margin is set independently by close to
     * a dozen different pharmacy issue/return/cancellation controllers, several of which (e.g.
     * ward-to-pharmacy returns) compute it as its own separate expression rather than as
     * {@code netTotal - total}, so a row-by-row rounding/computation drift between
     * {@code Bill.margin} and {@code Bill.netTotal - Bill.total} is plausible even though
     * {@code total}/{@code netTotal} themselves are trustworthy (they drive the actual amount
     * due everywhere else in the app). Deriving margin from the two already-reliable fields
     * instead of trusting a third, independently-maintained one removes that whole class of
     * drift — caught in review on #24213's follow-up by a second Claude session cross-checking
     * live {@code coop} data, 2026-10-01.
     */
    public double calGrossCostOfIssueByBill(PatientEncounter patientEncounter, List<BillTypeAtomic> btas, List<PatientEncounter> cpts) {
        String sql;
        HashMap hm;
        sql = "SELECT  sum(b.total)"
                + " FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billTypeAtomic IN :btp "
                + " and  b.patientEncounter IN :pe";
        hm = new HashMap();
        hm.put("btp", btas);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        return getBillItemFacade().findDoubleByJpql(sql, hm);
    }

    /**
     * Sums the value of cancelled/returned issue bills as a positive magnitude, so it can be
     * printed as its own breakup line instead of silently netting out of the parent charge
     * total (issue #22674). {@code cancellationBtas} should be the cancellation-only subset of
     * the {@link BillTypeAtomic} list already used to compute the parent charge type's net total.
     */
    public double calCancelledCostOfIssueByBill(PatientEncounter patientEncounter, List<BillTypeAtomic> cancellationBtas, List<PatientEncounter> cpts) {
        String sql;
        HashMap hm;
        sql = "SELECT  sum(b.netTotal)"
                + " FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billTypeAtomic IN :btp "
                + " and  b.patientEncounter IN :pe";
        hm = new HashMap();
        hm.put("btp", cancellationBtas);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        return -getBillItemFacade().findDoubleByJpql(sql, hm);
    }

    /**
     * Sums {@code Bill.netTotal} for the given {@code btas} restricted to one issuing
     * department. Resolves "issuing department" the same way as
     * {@link #fetchMedicineIssueTable(PatientEncounter, List, DepartmentType)} - a return's
     * own {@code department} is often the department that processed the return, not the one
     * that issued the medicine, so a {@code RefundBill}/{@code BilledBill} return is attributed
     * back to its linked issue/receive bill's department instead (issue #23871). This keeps the
     * department-split Medicine totals (via {@code BhtSummeryController.setKnownChargeTot()})
     * consistent with the department-split Medicine list built by
     * {@code fetchMedicineIssueTable}.
     */
    public double calCostOfIssueByBill(PatientEncounter patientEncounter, List<BillTypeAtomic> btas, List<PatientEncounter> cpts, DepartmentType billingDepartmentType) {
        String sql;
        HashMap hm;
        sql = "SELECT  sum(b.netTotal)"
                + " FROM Bill b "
                + " LEFT JOIN b.billedBill bb "
                + " LEFT JOIN b.referenceBill rb "
                + " LEFT JOIN rb.fromDepartment rbFromDept "
                + " LEFT JOIN rb.department rbDept "
                + " LEFT JOIN bb.department bbDept "
                + " WHERE b.retired=false "
                + " AND b.billTypeAtomic IN :btp "
                + " AND b.patientEncounter IN :pe "
                + " AND ("
                + "      (bb IS NOT NULL AND bbDept.departmentType = :type) "
                + "   OR (bb IS NULL AND type(b) = BilledBill AND rb IS NOT NULL AND rbFromDept IS NOT NULL AND rbFromDept.departmentType = :type) "
                + "   OR (bb IS NULL AND type(b) = BilledBill AND rb IS NOT NULL AND rbFromDept IS NULL AND rbDept.departmentType = :type) "
                + "   OR (bb IS NULL AND (type(b) <> BilledBill OR rb IS NULL) AND b.department.departmentType = :type) "
                + "     )";
        hm = new HashMap();
        hm.put("btp", btas);
        hm.put("type", billingDepartmentType);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        return getBillItemFacade().findDoubleByJpql(sql, hm);
    }

    /**
     * Department-split sibling of {@link #calGrossCostOfIssueByBill(PatientEncounter, List, List)}
     * — same issuing-department resolution as {@link #calCostOfIssueByBill(PatientEncounter, List, List, DepartmentType)}.
     */
    public double calGrossCostOfIssueByBill(PatientEncounter patientEncounter, List<BillTypeAtomic> btas, List<PatientEncounter> cpts, DepartmentType billingDepartmentType) {
        String sql;
        HashMap hm;
        sql = "SELECT  sum(b.total)"
                + " FROM Bill b "
                + " LEFT JOIN b.billedBill bb "
                + " LEFT JOIN b.referenceBill rb "
                + " LEFT JOIN rb.fromDepartment rbFromDept "
                + " LEFT JOIN rb.department rbDept "
                + " LEFT JOIN bb.department bbDept "
                + " WHERE b.retired=false "
                + " AND b.billTypeAtomic IN :btp "
                + " AND b.patientEncounter IN :pe "
                + " AND ("
                + "      (bb IS NOT NULL AND bbDept.departmentType = :type) "
                + "   OR (bb IS NULL AND type(b) = BilledBill AND rb IS NOT NULL AND rbFromDept IS NOT NULL AND rbFromDept.departmentType = :type) "
                + "   OR (bb IS NULL AND type(b) = BilledBill AND rb IS NOT NULL AND rbFromDept IS NULL AND rbDept.departmentType = :type) "
                + "   OR (bb IS NULL AND (type(b) <> BilledBill OR rb IS NULL) AND b.department.departmentType = :type) "
                + "     )";
        hm = new HashMap();
        hm.put("btp", btas);
        hm.put("type", billingDepartmentType);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        return getBillItemFacade().findDoubleByJpql(sql, hm);
    }

    public double calServiceBillItemsTotalByInwardChargeType(InwardChargeType inwardChargeType, PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        String sql = "Select sum(s.grossValue+s.marginValue) "
                + " From BillItem s"
                + " where s.retired=false "
                + " and s.bill.billType=:btp "
                + " and s.bill.patientEncounter IN :pe"
                + " and " + serviceItemChargeTypeService.lineCountsUnderJpql("s", "inw", inwardChargeType);
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        hm.put("inw", inwardChargeType);

        double dbl = getBillFeeFacade().findDoubleByJpql(sql, hm);

        return dbl;

    }

    /**
     * OPTIMIZED: Fetches all inward charge type totals in ONE query instead of N queries
     * Performance: 52 seconds -> <2 seconds
     */
    /**
     * Sum of the discounts stored on inward service bill lines, per inward
     * charge type, over the same lines as
     * {@link #calServiceBillItemsTotalByInwardChargeTypeBulk} (issue #24011).
     */
    public Map<InwardChargeType, Double> calServiceBillItemsDiscountByInwardChargeTypeBulk(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        String sql = "SELECT s.item.inwardChargeType, s.inwardChargeType, sum(s.discount) "
                + " FROM BillItem s"
                + " WHERE s.retired=false "
                + " AND s.bill.billType=:btp "
                + " AND s.bill.patientEncounter IN :pe"
                + " GROUP BY s.item.inwardChargeType, s.inwardChargeType";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        List<Object[]> results = getBillItemFacade().findObjectsArrayByJpql(sql, hm, TemporalType.TIMESTAMP);
        Map<InwardChargeType, Double> map = new HashMap<>();
        InwardChargeType defaultType = serviceItemChargeTypeService.getDefaultChargeType();
        if (results != null) {
            for (Object[] row : results) {
                InwardChargeType type = com.divudi.service.inward.InwardServiceItemChargeTypeService.resolve((InwardChargeType) row[0], (InwardChargeType) row[1], defaultType);
                if (type != null && row[2] != null) {
                    map.merge(professionalFeeClassificationService.rowTypeFor(type), ((Number) row[2]).doubleValue(), Double::sum);
                }
            }
        }
        return map;
    }

    public Map<InwardChargeType, Double> calServiceBillItemsTotalByInwardChargeTypeBulk(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        // An item with no charge type counts under the bill item's own type, else
        // the configured default (issue #26272).
        String sql = "SELECT s.item.inwardChargeType, s.inwardChargeType, sum(s.grossValue+s.marginValue) "
                + " FROM BillItem s"
                + " WHERE s.retired=false "
                + " AND s.bill.billType=:btp "
                + " AND s.bill.patientEncounter IN :pe"
                + " GROUP BY s.item.inwardChargeType, s.inwardChargeType";

        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if(cpts != null && !cpts.isEmpty()){
            pts.addAll(cpts);
        }
        hm.put("pe", pts);

        List<Object[]> results = getBillItemFacade().findObjectsArrayByJpql(sql, hm, TemporalType.TIMESTAMP);

        Map<InwardChargeType, Double> totalsMap = new HashMap<>();
        InwardChargeType defaultType = serviceItemChargeTypeService.getDefaultChargeType();
        if (results != null) {
            for (Object[] row : results) {
                InwardChargeType chargeType = com.divudi.service.inward.InwardServiceItemChargeTypeService.resolve((InwardChargeType) row[0], (InwardChargeType) row[1], defaultType);
                Double total = row[2] != null ? ((Number) row[2]).doubleValue() : 0.0;
                totalsMap.merge(professionalFeeClassificationService.rowTypeFor(chargeType), total, Double::sum);
            }
        }

        return totalsMap;
    }

    /**
     * Bulk query to get the Gross/Margin/VAT totals per InwardChargeType for
     * services/investigations (BillItem-backed), mirroring
     * {@link #calServiceBillItemsTotalByInwardChargeTypeBulk}. Returns a map of
     * InwardChargeType -> {gross, margin, vat}.
     */
    public Map<InwardChargeType, double[]> calServiceBillItemsGrossMarginVatByInwardChargeTypeBulk(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        String sql = "SELECT s.item.inwardChargeType, s.inwardChargeType, sum(s.grossValue), sum(s.marginValue), sum(s.vat) "
                + " FROM BillItem s"
                + " WHERE s.retired=false "
                + " AND s.bill.billType=:btp "
                + " AND s.bill.patientEncounter IN :pe"
                + " GROUP BY s.item.inwardChargeType, s.inwardChargeType";

        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);

        List<Object[]> results = getBillItemFacade().findObjectsArrayByJpql(sql, hm, TemporalType.TIMESTAMP);

        Map<InwardChargeType, double[]> totalsMap = new HashMap<>();
        InwardChargeType defaultType = serviceItemChargeTypeService.getDefaultChargeType();
        if (results != null) {
            for (Object[] row : results) {
                InwardChargeType chargeType = com.divudi.service.inward.InwardServiceItemChargeTypeService.resolve((InwardChargeType) row[0], (InwardChargeType) row[1], defaultType);
                double gross = row[2] != null ? ((Number) row[2]).doubleValue() : 0.0;
                double margin = row[3] != null ? ((Number) row[3]).doubleValue() : 0.0;
                double vat = row[4] != null ? ((Number) row[4]).doubleValue() : 0.0;
                double[] sums = totalsMap.computeIfAbsent(professionalFeeClassificationService.rowTypeFor(chargeType), k -> new double[3]);
                sums[0] += gross;
                sums[1] += margin;
                sums[2] += vat;
            }
        }

        return totalsMap;
    }

    /**
     * True when the admission (or one of its child encounters) has a live
     * professional fee marked "Collected by Doctor". Patient bills use it to
     * print the single note "Fees Collected by the Doctor" outside the net
     * total; the fee amount and doctor are never printed. Reads the saved flag
     * only, so it does not depend on
     * "Inward Professional Fee - Allow Fee Collected By Doctor" being on.
     */
    public boolean hasFeesCollectedByDoctor(PatientEncounter patientEncounter) {
        if (patientEncounter == null || patientEncounter.getId() == null) {
            return false;
        }
        HashMap hm = new HashMap();
        String sql = "SELECT count(bf) FROM BillFee bf"
                + " WHERE bf.retired=false"
                + " and bf.collectedByDoctorAtBilling=true"
                + " and bf.bill.retired=false"
                + " and bf.bill.cancelled=false"
                + " and bf.bill.billType=:btp"
                + " and bf.bill.billTypeAtomic=:bta"
                + " and bf.bill.patientEncounter.id IN :peIds";
        hm.put("btp", BillType.InwardProfessional);
        hm.put("bta", BillTypeAtomic.INWARD_PROFESSIONAL_FEE_BILL);
        List<Long> peIds = new ArrayList<>();
        for (PatientEncounter e : encounterWithChildren(patientEncounter, fetchChildPatientEncounter(patientEncounter))) {
            peIds.add(e.getId());
        }
        hm.put("peIds", peIds);
        return getBillFeeFacade().findLongByJpql(sql, hm, TemporalType.TIMESTAMP) > 0;
    }

    /**
     * Bulk query for the amount, per InwardChargeType, of the service /
     * investigation items that carry their own VAT (BillItem.vat other than 0; cancel and refund lines are negated copies and carry a negative VAT, so they net the same way the row total does), for
     * the computed inward VAT (issue #17491). The amount is what the item adds
     * to the charge-type row net: gross + margin - discount. That mirrors the
     * row total (sum of gross + margin, VAT is kept separately and is not in
     * it) less the row discount (sum of discount), so subtracting this from the
     * row net leaves exactly the items without their own VAT.
     */
    public Map<InwardChargeType, Double> calServiceBillItemsOwnVatNetByInwardChargeTypeBulk(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        String sql = "SELECT s.item.inwardChargeType, s.inwardChargeType, sum(s.grossValue + s.marginValue - s.discount) "
                + " FROM BillItem s"
                + " WHERE s.retired=false "
                + " AND s.vat <> 0 "
                + " AND s.bill.billType=:btp "
                + " AND s.bill.patientEncounter IN :pe"
                + " GROUP BY s.item.inwardChargeType, s.inwardChargeType";

        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);

        List<Object[]> results = getBillItemFacade().findObjectsArrayByJpql(sql, hm, TemporalType.TIMESTAMP);

        Map<InwardChargeType, Double> map = new HashMap<>();
        InwardChargeType defaultType = serviceItemChargeTypeService.getDefaultChargeType();
        if (results != null) {
            for (Object[] row : results) {
                InwardChargeType type = com.divudi.service.inward.InwardServiceItemChargeTypeService.resolve((InwardChargeType) row[0], (InwardChargeType) row[1], defaultType);
                if (type != null && row[2] != null) {
                    map.merge(professionalFeeClassificationService.rowTypeFor(type), ((Number) row[2]).doubleValue(), Double::sum);
                }
            }
        }
        return map;
    }

    public double calculateProfessionalCharges(PatientEncounter patientEncounter, List<PatientEncounter> cpts, boolean isEstimatedBill) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(bt.feeValue)"
                + " FROM BillFee bt"
                + " WHERE bt.retired=false"
                + professionalFeeClassificationService.staffCondition("bt", InwardChargeType.ProfessionalCharge, hm)
                + " and bt.fee.feeType=:ftp  "
                + " and bt.bill.patientEncounter IN :pe";
        hm.put("ftp", FeeType.Staff);
        //  hm.put("btp", BillType.InwardBill);

        if (isEstimatedBill) {
            sql += " and bt.bill.billType in :bt";
            List<BillType> bts = List.of(BillType.InwardProfessional, BillType.InwardProfessionalEstimates);
            hm.put("bt", bts);

        } else if (!isEstimatedBill) {
            sql += " and bt.bill.billType = :bt";
            hm.put("bt", BillType.InwardProfessional);
        }

        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);

        double val = getBillFeeFacade().findDoubleByJpql(sql, hm, TemporalType.TIME);

        return val;
    }

    /**
     * Total of the technician/paramedical fees on an admission (issue #23982).
     * This category is its own bucket whatever the merge toggle says, so
     * neither {@link #calculateProfessionalCharges} nor
     * {@link #calculateDoctorAndNurseCharges} includes these fees. Without this
     * they were left out of the interim and final bill altogether.
     */
    public double calculateTechnicianCharges(PatientEncounter patientEncounter, List<PatientEncounter> cpts, boolean isEstimatedBill) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(bt.feeValue)"
                + " FROM BillFee bt"
                + " WHERE bt.retired=false"
                + professionalFeeClassificationService.staffCondition("bt", InwardChargeType.TechnicianAndParamedicalCharge, hm)
                + " and bt.fee.feeType=:ftp  "
                + " and bt.bill.billType in :bt"
                + " and bt.bill.patientEncounter IN :pe";
        hm.put("ftp", FeeType.Staff);
        hm.put("bt", technicianFeeBillTypes(isEstimatedBill));
        hm.put("pe", encounterWithChildren(patientEncounter, cpts));

        return getBillFeeFacade().findDoubleByJpql(sql, hm, TemporalType.TIME);
    }

    /**
     * The technician/paramedical fees behind {@link #calculateTechnicianCharges},
     * over the same bill types so the listed fees always add up to that total.
     */
    public List<BillFee> createTechnicianFee(PatientEncounter patientEncounter, List<PatientEncounter> cpts, boolean isEstimatedBill) {
        HashMap hm = new HashMap();
        String sql = "SELECT bt FROM BillFee bt WHERE "
                + " bt.retired=false "
                + professionalFeeClassificationService.staffCondition("bt", InwardChargeType.TechnicianAndParamedicalCharge, hm)
                + " and bt.fee.feeType=:ftp "
                + " and bt.bill.billType in :bt"
                + " and bt.bill.patientEncounter IN :pe ";
        hm.put("ftp", FeeType.Staff);
        hm.put("bt", technicianFeeBillTypes(isEstimatedBill));
        hm.put("pe", encounterWithChildren(patientEncounter, cpts));

        return getBillFeeFacade().findByJpql(sql, hm, TemporalType.TIME);
    }

    private List<BillType> technicianFeeBillTypes(boolean isEstimatedBill) {
        if (isEstimatedBill) {
            return List.of(BillType.InwardProfessional, BillType.InwardProfessionalEstimates);
        }
        return List.of(BillType.InwardProfessional);
    }

    private List<PatientEncounter> encounterWithChildren(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        return pts;
    }

    public double calOutSideBillItemsTotalByInwardChargeType(InwardChargeType inwardChargeType, PatientEncounter patientEncounter) {
        String sql = "Select sum(s.feeValue) From BillFee s"
                + " where s.retired=false "
                + " and s.billItem.bill.billType=:btp "
                + " and s.billItem.bill.patientEncounter=:pe"
                + " and s.billItem.inwardChargeType=:inw ";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardOutSideBill);
        hm.put("pe", patientEncounter);
        hm.put("inw", inwardChargeType);

        double dbl = getBillFeeFacade().findDoubleByJpql(sql, hm);

        return dbl;

    }

    public List<BillFee> getServiceBillFeesByInwardChargeType(InwardChargeType inwardChargeType, PatientEncounter patientEncounter) {
        String sql = "Select s From BillFee s"
                + " where s.retired=false"
                //  + " and s.bill.cancelled=false"
                // + " and type(s.bill)=:billedClass "
                + " and s.billItem.bill.billType=:btp "
                + " and s.billItem.bill.patientEncounter=:pe"
                + " and " + serviceItemChargeTypeService.lineCountsUnderJpql("s.billItem", "inw", inwardChargeType)
                + " and s.fee.feeType!=:st ";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        hm.put("pe", patientEncounter);
        hm.put("inw", inwardChargeType);
        //  hm.put("billedClass", BilledBill.class);
        hm.put("st", FeeType.Staff);

        return getBillFeeFacade().findByJpql(sql, hm);

    }

    /**
     * Service BillItems whose net value is derived from their BillFees.
     * <p>
     * TimedItem BillItems are excluded on purpose. A timed service is priced by
     * duration and carries no BillFee, so running it through
     * {@code updateBillItemByBillFee} would recompute its net value as the sum
     * of zero fees and silently wipe the charge. Timed services are discounted
     * directly on the BillItem instead — see
     * {@link #fetchTimedServiceBillItemsByInwardChargeType}.
     */
    public List<BillItem> getServiceBillItemByInwardChargeType(InwardChargeType inwardChargeType, PatientEncounter patientEncounter) {
        String sql = "Select s From BillItem s"
                + " where s.retired=false "
                + " and s.bill.billType=:btp "
                + " and s.bill.patientEncounter=:pe"
                + " and type(s.item)!=:cls "
                + " and " + serviceItemChargeTypeService.lineCountsUnderJpql("s", "inw", inwardChargeType);
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        hm.put("pe", patientEncounter);
        hm.put("cls", TimedItem.class);
        hm.put("inw", inwardChargeType);

        return getBillItemFacade().findByJpql(sql, hm);

    }

    /**
     * Timed-service BillItems for one charge type.
     * These are priced from the PatientItem duration, so their discount is
     * applied straight to the BillItem rather than through BillFees.
     */
    public List<BillItem> fetchTimedServiceBillItemsByInwardChargeType(InwardChargeType inwardChargeType, PatientEncounter patientEncounter) {
        String sql = "Select s From BillItem s"
                + " where s.retired=false "
                + " and s.bill.billType=:btp "
                + " and s.bill.patientEncounter=:pe"
                + " and type(s.item)=:cls "
                + " and s.item.inwardChargeType=:inw ";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        hm.put("pe", patientEncounter);
        hm.put("cls", TimedItem.class);
        hm.put("inw", inwardChargeType);

        return getBillItemFacade().findByJpql(sql, hm);
    }

    /**
     * Everything the discount step of Create Final Bill reads per charge type,
     * for all charge types of the admission at once: a handful of statements
     * instead of the same reads once per charge type per admission-type period
     * (#17562). Projections and id rows only where the step needs no entity.
     * The rows are the ones the per-type methods
     * ({@link #getServiceBillFeesByInwardChargeType},
     * {@link #getServiceBillItemByInwardChargeType},
     * {@link #fetchTimedPatientItemByInwardChargeType},
     * {@link #fetchTimedServiceBillItemsByInwardChargeType}) return, in id order.
     */
    public InwardChargeTypeRunData loadChargeTypeRunData(PatientEncounter patientEncounter) {
        InwardChargeTypeRunData data = new InwardChargeTypeRunData();

        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        hm.put("pe", patientEncounter);
        hm.put("st", FeeType.Staff);
        // A line with no item charge type counts under its stored type, else the
        // configured default, as the interim bill does (issue #26272).
        InwardChargeType defaultType = serviceItemChargeTypeService.getDefaultChargeType();
        data.setServiceFees(getBillFeeFacade().findObjectArrayByJpql(
                "Select s, s.billItem.item.inwardChargeType, s.billItem.inwardChargeType From BillFee s"
                + " where s.retired=false"
                + " and s.billItem.bill.billType=:btp"
                + " and s.billItem.bill.patientEncounter=:pe"
                + " and s.fee.feeType!=:st"
                + " order by s.id", hm, TemporalType.TIMESTAMP), defaultType);

        hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        hm.put("pe", patientEncounter);
        hm.put("cls", TimedItem.class);
        data.setServiceItems(getBillItemFacade().findObjectArrayByJpql(
                "Select s, s.item.inwardChargeType, s.inwardChargeType From BillItem s"
                + " where s.retired=false"
                + " and s.bill.billType=:btp"
                + " and s.bill.patientEncounter=:pe"
                + " and type(s.item)!=:cls"
                + " order by s.id", hm, TemporalType.TIMESTAMP), defaultType);

        // id, gross, margin, bill time, charge type
        data.setTimedItemRows(getBillItemFacade().findObjectArrayByJpql(
                "Select s.id, COALESCE(s.grossValue, 0.0), COALESCE(s.marginValue, 0.0), b.createdAt, s.item.inwardChargeType"
                + " From BillItem s join s.bill b"
                + " where s.retired=false"
                + " and b.billType=:btp"
                + " and b.patientEncounter=:pe"
                + " and type(s.item)=:cls"
                + " order by s.id", hm, TemporalType.TIMESTAMP));

        hm = new HashMap();
        hm.put("pe", patientEncounter);
        hm.put("cls", TimedItem.class);
        data.setTimedPatientItems(getPatientItemFacade().findObjectArrayByJpql(
                "Select i, i.item.inwardChargeType From PatientItem i"
                + " where type(i.item)=:cls"
                + " and i.retired=false"
                + " and i.billItem is null"
                + " and i.patientEncounter=:pe"
                + " order by i.id", hm, TemporalType.TIMESTAMP));

        // Charge types the "no matrix" clear steps would still reach.
        hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        hm.put("pe", patientEncounter);
        data.addBillItemRowTypes(getBillItemFacade().findObjectArrayByJpql(
                "Select s.item.inwardChargeType, s.inwardChargeType, count(s) From BillItem s"
                + " where s.retired=false"
                + " and s.bill.billType=:btp"
                + " and s.bill.patientEncounter=:pe"
                + " group by s.item.inwardChargeType, s.inwardChargeType", hm, TemporalType.TIMESTAMP), defaultType);
        hm = new HashMap();
        hm.put("pe", patientEncounter);
        hm.put("cls", TimedItem.class);
        data.addOtherRowTypes(getPatientItemFacade().findObjectArrayByJpql(
                "Select s.item.inwardChargeType, count(s) From PatientItem s"
                + " where s.retired=false"
                + " and type(s.item)=:cls"
                + " and s.billItem is not null"
                + " and s.patientEncounter=:pe"
                + " group by s.item.inwardChargeType", hm, TemporalType.TIMESTAMP));
        return data;
    }

    /**
     * Id, gross, margin and bill time of the timed-service BillItems of one
     * charge type, in id order. A projection, so no BillItem (with its fees and
     * price matrix) is loaded per row. Same rows as
     * {@link #fetchTimedServiceBillItemsByInwardChargeType}.
     */
    public List<Object[]> fetchTimedServiceBillItemRows(InwardChargeType inwardChargeType, PatientEncounter patientEncounter) {
        String sql = "Select s.id, COALESCE(s.grossValue, 0.0), COALESCE(s.marginValue, 0.0), b.createdAt From BillItem s join s.bill b"
                + " where s.retired=false "
                + " and b.billType=:btp"
                + " and b.patientEncounter=:pe"
                + " and type(s.item)=:cls "
                + " and s.item.inwardChargeType=:inw "
                + " order by s.id";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        hm.put("pe", patientEncounter);
        hm.put("cls", TimedItem.class);
        hm.put("inw", inwardChargeType);
        return getBillItemFacade().findObjectArrayByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    /**
     * Sets the discount of the given timed-service BillItems to
     * {@code (gross + margin) * percent / 100} and the net value to
     * {@code gross + margin - discount}, in the database, in id chunks. Same
     * arithmetic and order as the per-row Java version, so the values match.
     */
    public void applyDiscountPercentToBillItems(List<Long> billItemIds, double discountPercent) {
        String sql = "UPDATE BillItem s SET"
                + " s.discount = ((COALESCE(s.grossValue, 0.0) + COALESCE(s.marginValue, 0.0)) * :pct) / 100,"
                + " s.netValue = (COALESCE(s.grossValue, 0.0) + COALESCE(s.marginValue, 0.0)) - (((COALESCE(s.grossValue, 0.0) + COALESCE(s.marginValue, 0.0)) * :pct) / 100)"
                + " WHERE s.id IN :ids";
        for (List<Long> chunk : chunkIds(billItemIds, BULK_UPDATE_ID_CHUNK)) {
            HashMap hm = new HashMap();
            hm.put("pct", discountPercent);
            hm.put("ids", chunk);
            getBillItemFacade().updateByJpql(sql, hm);
        }
    }

    /**
     * Mirrors a discount onto the PatientItems behind the given BillItems.
     * One UPDATE per chunk of BillItems that share the same discount.
     */
    public void mirrorDiscountToPatientItems(List<Long> billItemIds, double discount) {
        String sql = "UPDATE PatientItem p SET p.discount = :dis"
                + " WHERE p.retired=false AND p.billItem.id IN :ids";
        for (List<Long> chunk : chunkIds(billItemIds, BULK_UPDATE_ID_CHUNK)) {
            HashMap hm = new HashMap();
            hm.put("dis", discount);
            hm.put("ids", chunk);
            getPatientItemFacade().updateByJpql(sql, hm);
        }
    }

    /**
     * The PatientItem carrying the timing behind a timed-service BillItem.
     * BillItem has no back-reference, so it is looked up from the owning side.
     */
    public PatientItem fetchPatientItemByBillItem(BillItem billItem) {
        if (billItem == null) {
            return null;
        }
        String sql = "Select i From PatientItem i"
                + " where i.retired=false"
                + " and i.billItem=:bi";
        HashMap hm = new HashMap();
        hm.put("bi", billItem);
        return getPatientItemFacade().findFirstByJpql(sql, hm);
    }

    /**
     * Timed services still running (no stop time) on an admission and on any
     * child encounters attached to it. Used to close them off automatically at
     * discharge.
     * <p>
     * Child encounters are included because a baby's charges are settled on the
     * mother's final bill — the timed-service totals already sum both — so a
     * baby's running service has to be stopped and repriced along with hers.
     */
    public List<PatientItem> fetchRunningTimedPatientItems(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        // A timed service whose bill was cancelled before cancellation retired
        // it (#24548) must not count as running: left joins keep unbilled ones.
        String sql = "Select i From PatientItem i"
                + " left join i.billItem bi"
                + " left join bi.bill b"
                + " where i.retired=false"
                + " and type(i.item)=:cls"
                + " and i.patientEncounter IN :pe"
                + " and i.toTime is null"
                + " and (bi is null or (bi.retired=false and (b is null or (b.retired=false and b.cancelled=false))))";
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        HashMap hm = new HashMap();
        hm.put("cls", TimedItem.class);
        hm.put("pe", pts);
        return getPatientItemFacade().findByJpql(sql, hm);
    }

    /** Largest id list bound to one bulk UPDATE. */
    public static final int BULK_UPDATE_ID_CHUNK = 500;

    /**
     * Splits {@code ids} into consecutive lists of at most {@code size}. The
     * lists are copies, so the source can change afterwards.
     */
    public static List<List<Long>> chunkIds(List<Long> ids, int size) {
        if (size < 1) {
            throw new IllegalArgumentException("size must be at least 1");
        }
        List<List<Long>> chunks = new ArrayList<>();
        if (ids == null) {
            return chunks;
        }
        for (int i = 0; i < ids.size(); i += size) {
            chunks.add(new ArrayList<>(ids.subList(i, Math.min(ids.size(), i + size))));
        }
        return chunks;
    }

    /**
     * Rewrites {@code UPDATE X s SET ... WHERE <path conditions>} so MySQL gets
     * plain {@code UPDATE ... WHERE id IN (...)} statements. EclipseLink turns
     * a bulk UPDATE whose WHERE walks a relationship into a temporary-table
     * dance (CREATE / INSERT / UPDATE join / DELETE, issue #17562). Here the
     * ids are read once with the same WHERE (a SELECT, no entities loaded),
     * then updated by id in chunks. Nothing is sent when no row matches.
     *
     * @param updateJpql the original "UPDATE X alias SET ... WHERE ..." text
     * @return rows matched by the WHERE
     */
    private <T> int bulkUpdateByIds(com.divudi.core.facade.AbstractFacade<T> facade, String entityName, String updateJpql, Map<String, Object> params) {
        String lower = updateJpql.toLowerCase();
        int whereAt = lower.indexOf(" where ");
        int setAt = lower.indexOf(" set ");
        String alias = updateJpql.substring(lower.indexOf(entityName.toLowerCase()) + entityName.length(), setAt).trim();
        String selectJpql = "SELECT " + alias + ".id FROM " + entityName + " " + alias + updateJpql.substring(whereAt);
        List<Long> ids = facade.findLongList(selectJpql, params);
        if (ids == null) {
            throw new RuntimeException("Failed to read the rows for bulk update: " + selectJpql);
        }
        int updated = 0;
        String setClause = updateJpql.substring(setAt + 5, whereAt);
        String byId = "UPDATE " + entityName + " " + alias + " SET " + setClause + " WHERE " + alias + ".id IN :ids";
        for (List<Long> chunk : chunkIds(ids, BULK_UPDATE_ID_CHUNK)) {
            Map<String, Object> idParams = new HashMap<>();
            idParams.put("ids", chunk);
            updated += facade.updateByJpql(byId, idParams);
        }
        return updated;
    }

    /**
     * Clears any previously applied discount on timed-service BillItems when no
     * price matrix applies. Mirrors {@link #bulkClearPatientItemsWithOutMatrix}
     * for the BillItem side.
     * <p>
     * The matching PatientItems are cleared too. Their discount is a mirror of
     * the BillItem's, kept for the breakdown screens and for
     * {@code InwardChargeTypeBreakdownController} /
     * {@code InwardChargeTypeDetailController}, which subtract it to show a net
     * figure. {@link #bulkClearPatientItemsWithOutMatrix} cannot reach them —
     * it filters on {@code billItem is null} — so without this they would keep
     * displaying a discount that has just been removed from the bill.
     */
    public void bulkClearTimedServiceBillItemsWithOutMatrix(InwardChargeType inwardChargeType, PatientEncounter patientEncounter) {
        String sql = "UPDATE BillItem s SET s.discount = 0.0, s.netValue = s.grossValue + s.marginValue"
                + " WHERE s.retired = false"
                + " AND s.bill.billType = :btp"
                + " AND s.bill.patientEncounter = :pe"
                + " AND type(s.item) = :cls"
                + " AND s.item.inwardChargeType = :inw";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        hm.put("cls", TimedItem.class);
        hm.put("pe", patientEncounter);
        hm.put("inw", inwardChargeType);
        bulkUpdateByIds(getBillItemFacade(), "BillItem", sql, hm);
        String piSql = "UPDATE PatientItem s SET s.discount = 0.0"
                + " WHERE s.retired = false"
                + " AND type(s.item) = :cls"
                + " AND s.billItem is not null"
                + " AND s.patientEncounter = :pe"
                + " AND s.item.inwardChargeType = :inw";
        HashMap piHm = new HashMap();
        piHm.put("cls", TimedItem.class);
        piHm.put("pe", patientEncounter);
        piHm.put("inw", inwardChargeType);
        bulkUpdateByIds(getPatientItemFacade(), "PatientItem", piSql, piHm);
    }

    public List<BillFee> createDoctorAndNurseFee(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        if (professionalFeeClassificationService.isSuppressed(InwardChargeType.DoctorAndNurses)) {
            // Merged hospital: there are no assisting fees — every fee is already
            // returned by createProfesionallFee().
            return new ArrayList<>();
        }

        HashMap hm = new HashMap();
        String sql = "SELECT bt FROM BillFee bt WHERE "
                + " bt.retired=false "
                + professionalFeeClassificationService.staffCondition("bt", InwardChargeType.DoctorAndNurses, hm)
                + " and bt.fee.feeType=:ftp "
                + " and (bt.bill.billType=:btp)"
                + " and bt.bill.patientEncounter IN :pe ";
        hm.put("ftp", FeeType.Staff);
        hm.put("btp", BillType.InwardProfessional);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);

        return getBillFeeFacade().findByJpql(sql, hm, TemporalType.TIME);

    }

    public List<BillFee> createProfesionallFee(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        HashMap hm = new HashMap();
        String sql = "SELECT bt FROM BillFee bt WHERE "
                + " bt.retired=false "
                + professionalFeeClassificationService.staffCondition("bt", InwardChargeType.ProfessionalCharge, hm)
                + " and bt.fee.feeType=:ftp "
                + " and (bt.bill.billType=:btp)"
                + " and bt.bill.patientEncounter IN :pe "
                + " order by bt.feeAdjusted desc ";
        hm.put("ftp", FeeType.Staff);
        hm.put("btp", BillType.InwardProfessional);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);

        return getBillFeeFacade().findByJpql(sql, hm, TemporalType.TIME);
        //////// // System.out.println("Size : " + profesionallFee.size());

    }

    public List<BillFee> createProfesionallFeeEstimated(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT bt FROM BillFee bt WHERE "
                + " bt.retired=false "
                + professionalFeeClassificationService.staffCondition("bt", InwardChargeType.ProfessionalCharge, hm)
                + " and bt.fee.feeType=:ftp "
                + " and (bt.bill.billType=:btp)"
                + " and bt.bill.patientEncounter=:pe "
                + " order by bt.feeAdjusted desc ";
        hm.put("ftp", FeeType.Staff);
        hm.put("btp", BillType.InwardProfessionalEstimates);
        hm.put("pe", patientEncounter);

        return getBillFeeFacade().findByJpql(sql, hm, TemporalType.TIME);
        //////// // System.out.println("Size : " + profesionallFee.size());

    }

    public void setProfesionallFeeAdjusted(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        HashMap hm = new HashMap();
        String sql = "UPDATE BillFee bt SET bt.feeAdjusted = bt.feeValue"
                + " WHERE bt.retired=false"
                + professionalFeeClassificationService.staffCondition("bt", InwardChargeType.ProfessionalCharge, hm)
                + " AND bt.fee.feeType=:ftp"
                + " AND bt.bill.billType=:btp"
                + " AND bt.bill.patientEncounter IN :pe";
        hm.put("ftp", FeeType.Staff);
        hm.put("btp", BillType.InwardProfessional);
        hm.put("pe", pts);
        bulkUpdateByIds(getBillFeeFacade(), "BillFee", sql, hm);
    }

    /**
     * Mirror of {@link #setProfesionallFeeAdjusted} for assisting fees
     * (non-Consultant staff). Keeps the adjusted fee equal to the fee value for
     * assistant doctors on every navigation, so the Professional Fee and
     * Adjusted Fee columns always match - exactly as they do for consultants.
     */
    public void setAssistingFeeAdjusted(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        if (professionalFeeClassificationService.isSuppressed(InwardChargeType.DoctorAndNurses)) {
            // Merged hospital: setProfesionallFeeAdjusted() already covers every fee.
            return;
        }
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        HashMap hm = new HashMap();
        String sql = "UPDATE BillFee bt SET bt.feeAdjusted = bt.feeValue"
                + " WHERE bt.retired=false"
                + professionalFeeClassificationService.staffCondition("bt", InwardChargeType.DoctorAndNurses, hm)
                + " AND bt.fee.feeType=:ftp"
                + " AND bt.bill.billType=:btp"
                + " AND bt.bill.patientEncounter IN :pe";
        hm.put("ftp", FeeType.Staff);
        hm.put("btp", BillType.InwardProfessional);
        hm.put("pe", pts);
        bulkUpdateByIds(getBillFeeFacade(), "BillFee", sql, hm);
    }

    /**
     * Mirror of {@link #setAssistingFeeAdjusted} for technician/paramedical
     * fees, which are their own bucket in both merged and unmerged mode.
     */
    public void setTechnicianFeeAdjusted(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        HashMap hm = new HashMap();
        String sql = "UPDATE BillFee bt SET bt.feeAdjusted = bt.feeValue"
                + " WHERE bt.retired=false"
                + professionalFeeClassificationService.staffCondition("bt", InwardChargeType.TechnicianAndParamedicalCharge, hm)
                + " AND bt.fee.feeType=:ftp"
                + " AND bt.bill.billType=:btp"
                + " AND bt.bill.patientEncounter IN :pe";
        hm.put("ftp", FeeType.Staff);
        hm.put("btp", BillType.InwardProfessional);
        hm.put("pe", encounterWithChildren(patientEncounter, cpts));
        bulkUpdateByIds(getBillFeeFacade(), "BillFee", sql, hm);
    }

    public void bulkClearServiceBillFeesWithOutMatrix(InwardChargeType inwardChargeType, PatientEncounter patientEncounter) {
        String sql = "UPDATE BillFee s SET s.feeDiscount = 0.0, s.feeValue = s.feeGrossValue + s.feeMargin"
                + " WHERE s.retired = false"
                + " AND s.billItem.bill.billType = :btp"
                + " AND s.billItem.bill.patientEncounter = :pe"
                + " AND " + serviceItemChargeTypeService.lineCountsUnderJpql("s.billItem", "inw", inwardChargeType)
                + " AND s.fee.feeType != :st";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        hm.put("pe", patientEncounter);
        hm.put("inw", inwardChargeType);
        hm.put("st", FeeType.Staff);
        bulkUpdateByIds(getBillFeeFacade(), "BillFee", sql, hm);

        String biSql = "UPDATE BillItem s SET s.discount = 0.0, s.netValue = s.grossValue + s.marginValue"
                + " WHERE s.retired = false"
                + " AND s.bill.billType = :btp"
                + " AND s.bill.patientEncounter = :pe"
                + " AND " + serviceItemChargeTypeService.lineCountsUnderJpql("s", "inw", inwardChargeType);
        HashMap biHm = new HashMap();
        biHm.put("btp", BillType.InwardBill);
        biHm.put("pe", patientEncounter);
        biHm.put("inw", inwardChargeType);
        bulkUpdateByIds(getBillItemFacade(), "BillItem", biSql, biHm);
    }

    public void bulkClearPatientItemsWithOutMatrix(InwardChargeType inwardChargeType, PatientEncounter patientEncounter) {
        String sql = "UPDATE PatientItem s SET s.discount = 0.0"
                + " WHERE s.retired = false"
                + " AND type(s.item) = :cls"
                + " AND s.billItem is null"
                + " AND s.patientEncounter = :pe"
                + " AND s.item.inwardChargeType = :inw";
        HashMap hm = new HashMap();
        hm.put("cls", TimedItem.class);
        hm.put("pe", patientEncounter);
        hm.put("inw", inwardChargeType);
        bulkUpdateByIds(getPatientItemFacade(), "PatientItem", sql, hm);
    }

    /**
     * Fetches the bills shown in the Interim Bill's issue/return list for a
     * given {@code billType}. For {@link BillType#PharmacyBhtPre} (the
     * Medicine list) this now queries by the same
     * {@link #INWARD_MEDICINE_BILL_TYPES} set the Medicine total uses
     * (issue #23871), so every bill flow that feeds the total - including
     * the porter-based ward return, which is a {@code BilledBill} with no
     * {@code billedBill} link rather than a {@code PreBill}/{@code RefundBill}
     * pair - is guaranteed to have a row here too. Any other
     * {@code billType} (e.g. {@link BillType#StoreBhtPre} for General
     * Issuing) keeps the original {@code PreBill}/{@code RefundBill}
     * query, unaffected by this change.
     */
    public List<Bill> fetchIssueTable(PatientEncounter patientEncounter, BillType billType, List<PatientEncounter> cpts) {
        if (billType == BillType.PharmacyBhtPre) {
            return fetchMedicineIssueTable(patientEncounter, cpts);
        }
        return fetchIssueTableLegacy(patientEncounter, billType, cpts);
    }

    /**
     * @see #fetchIssueTable(PatientEncounter, BillType, List)
     */
    public List<Bill> fetchIssueTable(PatientEncounter patientEncounter, BillType billType, List<PatientEncounter> cpts, DepartmentType billingDepartmentType) {
        if (billType == BillType.PharmacyBhtPre) {
            return fetchMedicineIssueTable(patientEncounter, cpts, billingDepartmentType);
        }
        return fetchIssueTableLegacy(patientEncounter, billType, cpts, billingDepartmentType);
    }

    private List<PatientEncounter> patientEncountersWithChildren(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        return pts;
    }

    private List<Bill> fetchMedicineIssueTable(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        String sql = "SELECT b FROM Bill b "
                + " WHERE b.retired=false "
                + " AND b.billTypeAtomic IN :btas "
                + " AND b.patientEncounter IN :pe "
                + " ORDER BY b.createdAt";
        HashMap hm = new HashMap();
        hm.put("btas", INWARD_MEDICINE_BILL_TYPES);
        hm.put("pe", patientEncountersWithChildren(patientEncounter, cpts));

        return getBillFacade().findByJpql(sql, hm);
    }

    /**
     * Same as {@link #fetchMedicineIssueTable(PatientEncounter, List)} but
     * restricted to the bills whose <em>issuing</em> department matches
     * {@code billingDepartmentType} - used by the department-split Medicine
     * tabs. "Issuing department" is resolved per bill shape (issue #23871):
     * <ul>
     * <li>A {@code RefundBill} return linked via {@code billedBill} (direct
     * issue / issue-on-request returns): the linked issue bill's
     * {@code department}.</li>
     * <li>A {@code BilledBill} return linked via {@code referenceBill}
     * (porter-based ward return): the referenced receive bill's
     * {@code fromDepartment} (the department that originally issued the
     * medicine to the ward), falling back to its own {@code department} if
     * {@code fromDepartment} was never set.</li>
     * <li>Everything else (issues, cancellations, and any other bill shape) -
     * including a {@code PreBill}/{@code BilledBill} issue that itself carries
     * a {@code referenceBill} back to its originating request bill, which is
     * a different relationship from the porter-return case above and must
     * NOT be resolved the same way: its own {@code department}.</li>
     * </ul>
     */
    private List<Bill> fetchMedicineIssueTable(PatientEncounter patientEncounter, List<PatientEncounter> cpts, DepartmentType billingDepartmentType) {
        String sql = "SELECT b FROM Bill b "
                + " LEFT JOIN b.billedBill bb "
                + " LEFT JOIN b.referenceBill rb "
                + " LEFT JOIN rb.fromDepartment rbFromDept "
                + " LEFT JOIN rb.department rbDept "
                + " LEFT JOIN bb.department bbDept "
                + " WHERE b.retired=false "
                + " AND b.billTypeAtomic IN :btas "
                + " AND b.patientEncounter IN :pe "
                + " AND ("
                + "      (bb IS NOT NULL AND bbDept.departmentType = :type) "
                + "   OR (bb IS NULL AND type(b) = BilledBill AND rb IS NOT NULL AND rbFromDept IS NOT NULL AND rbFromDept.departmentType = :type) "
                + "   OR (bb IS NULL AND type(b) = BilledBill AND rb IS NOT NULL AND rbFromDept IS NULL AND rbDept.departmentType = :type) "
                + "   OR (bb IS NULL AND (type(b) <> BilledBill OR rb IS NULL) AND b.department.departmentType = :type) "
                + "     )"
                + " ORDER BY b.createdAt";
        HashMap hm = new HashMap();
        hm.put("btas", INWARD_MEDICINE_BILL_TYPES);
        hm.put("pe", patientEncountersWithChildren(patientEncounter, cpts));
        hm.put("type", billingDepartmentType);

        return getBillFacade().findByJpql(sql, hm);
    }

    private List<Bill> fetchIssueTableLegacy(PatientEncounter patientEncounter, BillType billType, List<PatientEncounter> cpts) {
        List<Bill> list = new ArrayList<>();
        String sql;
        HashMap hm;
        sql = "SELECT  b FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billType=:btp "
                + " and (b.billedBill is null )  "
                + " and  b.patientEncounter IN :pe"
                + " and (type(b)=:class) ";
        hm = new HashMap();
        hm.put("btp", billType);
        hm.put("class", PreBill.class);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);

        List<Bill> bills = getBillFacade().findByJpql(sql, hm);

        hm.clear();
        sql = "SELECT  b FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billType=:btp"
                + " and type(b.billedBill)=:billedClass "
                + " and  b.patientEncounter IN :pe"
                + " and (type(b)=:class) ";
        hm = new HashMap();
        hm.put("btp", billType);
        hm.put("class", RefundBill.class);
        hm.put("billedClass", PreBill.class);
        List<PatientEncounter> pts1 = new ArrayList<>();
        pts1.add(patientEncounter);
        List<PatientEncounter> cpts1 = cpts;
        if (cpts1.size() > 0) {
            for (PatientEncounter pt : cpts1) {
                pts1.add(pt);
            }
        }
        hm.put("pe", pts1);

        List<Bill> bills2 = getBillFacade().findByJpql(sql, hm);

        list.addAll(bills);
        list.addAll(bills2);

        List<Bill> sortedList = list.stream()
                .sorted(Comparator.comparing(Bill::getCreatedAt))
                .collect(Collectors.toList());

        return sortedList;
    }

    private List<Bill> fetchIssueTableLegacy(PatientEncounter patientEncounter, BillType billType, List<PatientEncounter> cpts, DepartmentType billingDepartmentType) {
        List<Bill> list = new ArrayList<>();
        String sql;
        HashMap hm;
        sql = "SELECT  b FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billType=:btp "
                + " and b.department.departmentType = :type"
                + " and (b.billedBill is null )  "
                + " and  b.patientEncounter IN :pe"
                + " and (type(b)=:class) ";
        hm = new HashMap();
        hm.put("btp", billType);
        hm.put("class", PreBill.class);
        hm.put("type", billingDepartmentType);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);

        List<Bill> bills = getBillFacade().findByJpql(sql, hm);

        hm.clear();
        sql = "SELECT  b FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billType=:btp"
                + " and  b.department.departmentType = :type"
                + " and type(b.billedBill)=:billedClass "
                + " and  b.patientEncounter IN :pe"
                + " and (type(b)=:class) ";
        hm = new HashMap();
        hm.put("btp", billType);
        hm.put("class", RefundBill.class);
        hm.put("billedClass", PreBill.class);
        hm.put("type", billingDepartmentType);
        List<PatientEncounter> pts1 = new ArrayList<>();
        pts1.add(patientEncounter);
        List<PatientEncounter> cpts1 = cpts;
        if (cpts1.size() > 0) {
            for (PatientEncounter pt : cpts1) {
                pts1.add(pt);
            }
        }
        hm.put("pe", pts1);

        List<Bill> bills2 = getBillFacade().findByJpql(sql, hm);

        list.addAll(bills);
        list.addAll(bills2);

        List<Bill> sortedList = list.stream()
                .sorted(Comparator.comparing(Bill::getCreatedAt))
                .collect(Collectors.toList());

        return sortedList;
    }

    public List<BillItem> fetchPharmacyIssueBillItem(PatientEncounter patientEncounter, BillType billType) {
        List<BillItem> grantList = new ArrayList<>();
        String sql;
        HashMap hm;
        sql = "SELECT  b FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and  b.bill.patientEncounter=:pe"
                + " and (type(b.bill)=:class) ";
        hm = new HashMap();
        hm.put("btp", billType);
        hm.put("class", PreBill.class);
        hm.put("pe", patientEncounter);

        List<BillItem> list = getBillItemFacade().findByJpql(sql, hm);

        hm.clear();
        sql = "SELECT  b FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp"
                + " and  b.bill.patientEncounter=:pe"
                + " and (type(b.bill)=:class) ";
        hm = new HashMap();
        hm.put("btp", billType);
        hm.put("class", RefundBill.class);
        hm.put("pe", patientEncounter);

        List<BillItem> list2 = getBillItemFacade().findByJpql(sql, hm);

        grantList.addAll(list);
        grantList.addAll(list2);

        return grantList;

    }

    public List<BillItem> fetchBillItem1(BillType billType) {
//        List<BillItem> grantList = new ArrayList<>();
        String sql;
        HashMap hm;
        sql = "SELECT  b FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and b.marginValue=0 "
                + " and b.discount=0 "
                + " and b.grossValue!=b.netValue";
        hm = new HashMap();
        hm.put("btp", billType);

        List<BillItem> list = getBillItemFacade().findByJpql(sql, hm);
        return list;

    }

    public List<BillFee> fetchBillFee1(BillType billType) {
//        List<BillItem> grantList = new ArrayList<>();
        String sql;
        HashMap hm;
        sql = "SELECT  b FROM BillFee b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and b.feeMargin=0 "
                + " and b.feeDiscount=0 "
                + " and b.feeGrossValue!=b.feeValue";
        hm = new HashMap();
        hm.put("btp", billType);

        List<BillFee> list = billFeeFacade.findByJpql(sql, hm);
        return list;

    }

    public List<BillItem> fetchBillItem2(BillType billType) {
//        List<BillItem> grantList = new ArrayList<>();
        String sql;
        HashMap hm;
        sql = "SELECT  b FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and b.marginValue!=0 "
                + " and b.discount=0 "
                + " and (b.grossValue+b.marginValue)!=b.netValue";
        hm = new HashMap();
        hm.put("btp", billType);

        List<BillItem> list = getBillItemFacade().findByJpql(sql, hm);
        return list;

    }

    public List<BillFee> fetchBillFee2(BillType billType) {
//        List<BillItem> grantList = new ArrayList<>();
        String sql;
        HashMap hm;
        sql = "SELECT  b FROM BillFee b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and b.feeMargin!=0 "
                + " and b.feeDiscount=0 "
                + " and (b.feeGrossValue+b.feeMargin)!=b.feeValue";
        hm = new HashMap();
        hm.put("btp", billType);

        List<BillFee> list = billFeeFacade.findByJpql(sql, hm);
        return list;

    }

    public List<BillItem> fetchBillItem3(BillType billType) {
//        List<BillItem> grantList = new ArrayList<>();
        String sql;
        HashMap hm;
        sql = "SELECT  b FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and b.marginValue!=0 "
                + " and b.discount!=0 "
                + " and (b.grossValue+b.marginValue-b.discount)!=b.netValue";
        hm = new HashMap();
        hm.put("btp", billType);

        List<BillItem> list = getBillItemFacade().findByJpql(sql, hm);
        return list;

    }

    public List<BillFee> fetchBillFee3(BillType billType) {
//        List<BillItem> grantList = new ArrayList<>();
        String sql;
        HashMap hm;
        sql = "SELECT  b FROM BillFee b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and b.feeMargin!=0 "
                + " and b.feeDiscount!=0 "
                + " and (b.feeGrossValue+b.feeMargin-b.feeDiscount)!=b.feeValue";
        hm = new HashMap();
        hm.put("btp", billType);

        List<BillFee> list = billFeeFacade.findByJpql(sql, hm);
        return list;

    }

    public List<BillItem> createIssueItemTable(PatientEncounter patientEncounter, BillType billType) {
        List<BillItem> grantList = new ArrayList<>();
        String sql;
        HashMap hm;
        sql = "SELECT  b FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp"
                + " and (b.bill.billedBill is null ) "
                + " and  b.bill.patientEncounter=:pe"
                + " and (type(b.bill)=:class) ";
        hm = new HashMap();
        hm.put("btp", billType);
        hm.put("class", PreBill.class);
        hm.put("pe", patientEncounter);

        List<BillItem> list = getBillItemFacade().findByJpql(sql, hm);

        hm.clear();
        sql = "SELECT  b FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp"
                + " and type(b.bill.billedBill)=:billedClass "
                + " and  b.bill.patientEncounter=:pe"
                + " and (type(b.bill)=:class) ";
        hm = new HashMap();
        hm.put("btp", billType);
        hm.put("class", RefundBill.class);
        hm.put("billedClass", PreBill.class);
        hm.put("pe", patientEncounter);

        List<BillItem> list2 = getBillItemFacade().findByJpql(sql, hm);

        grantList.addAll(list);
        grantList.addAll(list2);

        return grantList;
    }

    public List<Bill> createStoreTable(PatientEncounter patientEncounter) {
        String sql;
        HashMap hm;
        sql = "SELECT  b FROM Bill b"
                + " WHERE b.retired=false "
                + " and b.billType=:btp  "
                + " and  b.patientEncounter=:pe"
                + " and type(b)=:class ";
        hm = new HashMap();
        hm.put("btp", BillType.StoreBhtPre);
        hm.put("class", PreBill.class);
        hm.put("pe", patientEncounter);
        return getBillFacade().findByJpql(sql, hm);

    }

    public List<BillItem> getService(InwardChargeType inwardChargeType, PatientEncounter patientEncounter) {

        String sql = "SELECT  b FROM BillItem b"
                + "  WHERE b.retired=false  "
                + " and b.bill.billType=:btp"
                + " and Type(b.item)!=TimedItem  "
                + " and b.bill.patientEncounter=:pe "
                + " and b.bill.cancelled=false"
                + " and " + serviceItemChargeTypeService.lineCountsUnderJpql("b", "inw", inwardChargeType);
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardBill);
        hm.put("pe", patientEncounter);
        hm.put("inw", inwardChargeType);
        return getBillItemFacade().findByJpql(sql, hm, TemporalType.TIME);

    }

    public double calculateDoctorAndNurseCharges(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        if (professionalFeeClassificationService.isSuppressed(InwardChargeType.DoctorAndNurses)) {
            // Merged hospital: calculateProfessionalCharges() already includes these fees.
            return 0.0;
        }

        HashMap hm = new HashMap();
        String sql = "SELECT sum(bt.feeValue)"
                + " FROM BillFee bt"
                + " WHERE bt.retired=false"
                + professionalFeeClassificationService.staffCondition("bt", InwardChargeType.DoctorAndNurses, hm)
                + " and bt.fee.feeType=:ftp  "
                + " and (bt.bill.billType=:btp2) "
                + " and bt.bill.patientEncounter IN :pe";
        hm.put("ftp", FeeType.Staff);
        //     hm.put("btp", BillType.InwardBill);
        hm.put("btp2", BillType.InwardProfessional);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);

        double val = getBillFeeFacade().findDoubleByJpql(sql, hm, TemporalType.TIME);

        //   System.err.println("NURSE " + val);
        return val;
    }

    public boolean isRoomFilled(Room room) {
        String sql = "select p from PatientRoom p "
                + " where p.retired=false "
                + " and p.roomFacilityCharge.room=:rm "
                + " and p.discharged=false ";
        HashMap hm = new HashMap();
        hm.put("rm", room);
        PatientRoom patientRoom = getPatientRoomFacade().findFirstByJpql(sql, hm);

        if (patientRoom != null) {
            return true;
        } else {
            return false;
        }
    }

    public double getRoomCharge(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        String sql = "select sum(p.calculatedRoomCharge) "
                + " from PatientRoom p "
                + " where p.retired=false "
                + " and p.patientEncounter IN :pe ";
        HashMap hm = new HashMap();
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);

        return getPatientRoomFacade().findDoubleByJpql(sql, hm);
    }

    public double getAdmissionCharge(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        Double total = 0.0;
        List<PatientEncounter> pts = new ArrayList<>();

        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }

        for (PatientEncounter pt : pts) {
            // The admission fee is charged once, at admission, so it follows the type
            // the admission started with, not a type it was changed to later (#25814).
            com.divudi.core.entity.inward.AdmissionType feeType = admissionTypeHistoryService.firstType(pt);
            if (feeType != null) {
                total = total + feeType.getAdmissionFee();
            }
        }
        return total;
    }

    public double getMoCharge(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        String sql = "select sum(p.calculatedMoCharge) "
                + " from PatientRoom p "
                + " where p.retired=false "
                + " and p.patientEncounter IN :pe ";
        HashMap hm = new HashMap();
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);

        return getPatientRoomFacade().findDoubleByJpql(sql, hm);
    }

    public double getProfessionalCharge(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        String sql = "select sum(p.feeAdjusted) "
                + " from BillFee p "
                + " where p.retired=false "
                + " and p.bill.patientEncounter IN :pe"
                + " and p.bill.billType=:bilTp ";
        HashMap hm = new HashMap();
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        hm.put("bilTp", BillType.InwardProfessional);
        return getBillFeeFacade().findDoubleByJpql(sql, hm);
    }

    public double getNursingCharge(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        String sql = "select sum(p.calculatedNursingCharge) "
                + " from PatientRoom p "
                + " where p.retired=false "
                + " and p.patientEncounter IN :pe ";
        HashMap hm = new HashMap();
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);

        return getPatientRoomFacade().findDoubleByJpql(sql, hm);
    }

    public double getMaintainCharge(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        String sql = "select sum(p.calculatedMaintainCharge) "
                + " from PatientRoom p "
                + " where p.retired=false "
                + " and p.patientEncounter IN :pe ";
        HashMap hm = new HashMap();
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);

        return getPatientRoomFacade().findDoubleByJpql(sql, hm);
    }

    public double getMedicalCareIcuCharge(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        String sql = "select sum(p.calculatedMedicalCareCharge) "
                + " from PatientRoom p "
                + " where p.retired=false "
                + " and p.patientEncounter IN :pe ";
        HashMap hm = new HashMap();
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);

        return getPatientRoomFacade().findDoubleByJpql(sql, hm);
    }

    public double getAdminCharge(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        String sql = "select sum(p.calculatedAdministrationCharge) "
                + " from PatientRoom p "
                + " where p.retired=false "
                + " and p.patientEncounter IN :pe ";
        HashMap hm = new HashMap();
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);

        return getPatientRoomFacade().findDoubleByJpql(sql, hm);
    }

    public double getLinenCharge(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        String sql = "select sum(p.calculatedLinenCharge) "
                + " from PatientRoom p "
                + " where p.retired=false "
                + " and p.patientEncounter IN :pe ";
        HashMap hm = new HashMap();
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);

        return getPatientRoomFacade().findDoubleByJpql(sql, hm);
    }

    /**
     * Fetches all seven PatientRoom charge sums for the given encounters
     * in a single JPQL query instead of seven separate queries.
     */
    public Map<InwardChargeType, Double> getPatientRoomChargeSumsBulk(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        String sql = "SELECT SUM(p.calculatedRoomCharge - p.discountRoomCharge),"
                + " SUM(p.calculatedMoCharge - p.discountMoCharge),"
                + " SUM(p.calculatedNursingCharge - p.discountNursingCharge),"
                + " SUM(p.calculatedMaintainCharge - p.discountMaintainCharge),"
                + " SUM(p.calculatedMedicalCareCharge - p.discountMedicalCareCharge),"
                + " SUM(p.calculatedAdministrationCharge - p.discountAdministrationCharge),"
                + " SUM(p.calculatedLinenCharge - p.discountLinenCharge)"
                + " FROM PatientRoom p"
                + " WHERE p.retired=false"
                + " AND p.patientEncounter IN :pe";
        boolean theatreAsOt = billTheatreTimeAsOt();
        if (theatreAsOt) {
            sql += " AND TYPE(p) <> :theatreClass";
        }
        HashMap hm = new HashMap();
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        if (theatreAsOt) {
            hm.put("theatreClass", TheatreRoom.class);
        }

        Map<InwardChargeType, Double> result = new EnumMap<>(InwardChargeType.class);
        List<Object> rows = getPatientRoomFacade().findObjectByJpql(sql, hm, TemporalType.TIMESTAMP);
        if (rows != null && !rows.isEmpty()) {
            Object row = rows.get(0);
            if (row instanceof Object[]) {
                Object[] arr = (Object[]) row;
                result.put(InwardChargeType.RoomCharges,          toDoubleOrZero(arr[0]));
                result.put(InwardChargeType.MOCharges,            toDoubleOrZero(arr[1]));
                result.put(InwardChargeType.NursingCharges,       toDoubleOrZero(arr[2]));
                result.put(InwardChargeType.MaintainCharges,      toDoubleOrZero(arr[3]));
                result.put(InwardChargeType.MedicalCareICU,       toDoubleOrZero(arr[4]));
                result.put(InwardChargeType.AdministrationCharge, toDoubleOrZero(arr[5]));
                result.put(InwardChargeType.LinenCharges,         toDoubleOrZero(arr[6]));
            }
        }
        if (theatreAsOt) {
            String otSql = "SELECT SUM((p.calculatedRoomCharge - p.discountRoomCharge)"
                    + " + (p.calculatedMoCharge - p.discountMoCharge)"
                    + " + (p.calculatedNursingCharge - p.discountNursingCharge)"
                    + " + (p.calculatedMaintainCharge - p.discountMaintainCharge)"
                    + " + (p.calculatedMedicalCareCharge - p.discountMedicalCareCharge)"
                    + " + (p.calculatedAdministrationCharge - p.discountAdministrationCharge)"
                    + " + (p.calculatedLinenCharge - p.discountLinenCharge))"
                    + " FROM PatientRoom p"
                    + " WHERE p.retired=false"
                    + " AND p.patientEncounter IN :pe"
                    + " AND TYPE(p) = :theatreClass";
            List<Object> otRows = getPatientRoomFacade().findObjectByJpql(otSql, hm, TemporalType.TIMESTAMP);
            if (otRows != null && !otRows.isEmpty()) {
                result.merge(InwardChargeType.OperationTheatreCharges, toDoubleOrZero(otRows.get(0)), Double::sum);
            }
        }
        Map<InwardChargeType, Double> timedItemSums = getTimedItemChargeSumsBulk(patientEncounter, cpts);
        for (Map.Entry<InwardChargeType, Double> entry : timedItemSums.entrySet()) {
            result.merge(entry.getKey(), entry.getValue(), Double::sum);
        }
        return result;
    }

    public boolean billTheatreTimeAsOt() {
        return configOptionApplicationController.getBooleanValueByKey(com.divudi.service.inward.InwardRoomChargeCalculationService.THEATRE_TIME_AS_OT_KEY, false);
    }

    public boolean isTheatreTimeAsOt(PatientRoom pr) {
        return pr instanceof TheatreRoom && billTheatreTimeAsOt();
    }

    private double toDoubleOrZero(Object value) {
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        return 0.0;
    }

    public PatientItemFacade getPatientItemFacade() {
        return patientItemFacade;
    }

    public void setPatientItemFacade(PatientItemFacade patientItemFacade) {
        this.patientItemFacade = patientItemFacade;
    }

    public BillBeanController getBillBean() {
        return billBean;
    }

    public void setBillBean(BillBeanController billBean) {
        this.billBean = billBean;
    }

    private List<Department> getToDepartmentList(PatientEncounter patientEncounter, Bill forwardRefBill, List<PatientEncounter> cpts) {
        String sql;
        HashMap hm = new HashMap();

        sql = "SELECT  distinct(b.bill.toDepartment) FROM BillItem b "
                + " WHERE   b.retired=false "
                + " and b.bill.billType=:btp ";

        if (forwardRefBill != null) {
            sql += " and b.bill.forwardReferenceBill=:fB";
            hm.put("fB", forwardRefBill);
        }

        sql += " and Type(b.item)!=TimedItem "
                + " and b.bill.toDepartment is not null "
                + " and b.bill.patientEncounter in :pe ";

        hm.put("btp", BillType.InwardBill);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);

        return getDepartmentFacade().findByJpql(sql, hm, TemporalType.TIME);
    }

    private List<Item> getToDepartmentItems(PatientEncounter patientEncounter, Department department, Bill forwardBill, List<PatientEncounter> cpts) {
        HashMap hm = new HashMap();
        String sql = "SELECT  distinct(b.item) FROM BillItem b "
                + " WHERE b.retired=false"
                + " and b.bill.billType=:btp";

        if (forwardBill != null) {
            sql += " and b.bill.forwardReferenceBill=:fB";
            hm.put("fB", forwardBill);
        }

        sql += " and Type(b.item)!=TimedItem"
                + "  and b.bill.patientEncounter IN :pe"
                + " and b.bill.toDepartment=:dep "
                + "  order by b.item.name ";

        hm.put("btp", BillType.InwardBill);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        hm.put("dep", department);

        return getItemFacade().findByJpql(sql, hm, TemporalType.TIME);
    }

    public boolean checkByBillItem(PatientEncounter patientEncounter, Bill billClass, BillType billType) {
        String sql = "Select b.bill From BillItem b"
                + " where b.bill.retired=false "
                + " and b.retired=false"
                + " and b.bill.cancelled=false "
                + " and (b.refunded is null "
                + " or b.refunded=false) ";

        if (billClass instanceof PreBill) {
            sql += " and b.bill.billedBill is null ";
        }
        sql += " and b.bill.refundedBill is null "
                + " and b.bill.checkedBy is null"
                + " and b.bill.billType=:bt"
                + " and b.bill.patientEncounter=:pe "
                + " and b.bill.netTotal !=0 "
                + " and type(b.bill)=:class";
        HashMap hm = new HashMap();
        hm.put("bt", billType);
        hm.put("pe", patientEncounter);
        hm.put("class", billClass.getClass());
        Bill bill = getBillFacade().findFirstByJpql(sql, hm);

        if (bill != null) {
            return true;
        }

        return false;

    }

    public boolean checkByBillFee(PatientEncounter patientEncounter, Bill billClass, BillType billType) {
        String sql = "Select b.bill From BillFee b"
                + " where b.bill.retired=false"
                + " and b.retired=false "
                + " and b.bill.cancelled=false "
                + " and (b.billItem.refunded is null "
                + " or b.billItem.refunded=false) "
                + " and b.bill.billedBill is null"
                + " and b.bill.checkedBy is null"
                + " and b.bill.billType=:bt"
                + " and b.bill.patientEncounter=:pe "
                + " and b.bill.netTotal !=0 "
                + " and type(b.bill)=:class";
        HashMap hm = new HashMap();
        hm.put("bt", billType);
        hm.put("pe", patientEncounter);
        hm.put("class", billClass.getClass());
        Bill bill = getBillFacade().findFirstByJpql(sql, hm);

        if (bill != null) {
            return true;
        }

        return false;

    }

//    public boolean checkRefundedBill(PatientEncounter patientEncounter, BillType billType) {
//        String sql = "Select b From RefundBill b"
//                + " where b.retired=false "
//                + " and b.cancelled=false "
//                + " and b.billedBill is null "
//                + " and b.checkedBy is null "
//                + " and b.netTotal!=0"
//                + " and b.billType=:bt "
//                + " and b.patientEncounter=:pe ";
//        HashMap hm = new HashMap();
//        hm.put("bt", billType);
//        hm.put("pe", patientEncounter);
//        Bill bill = getBillFacade().findFirstByJpql(sql, hm);
//
//        if (bill != null) {
//            return true;
//        }
//
//        return false;
//
//    }
    private double calBillItemCount(Bill bill, Item item, PatientEncounter patientEncounter, Bill forwardBill, List<PatientEncounter> cpts) {
        HashMap hm = new HashMap();
        String sql = "SELECT  count(b) FROM BillItem b "
                + " WHERE b.retired=false "
                + "  and b.bill.billType=:btp ";

        if (forwardBill != null) {
            sql += " and b.bill.forwardReferenceBill=:fB";
            hm.put("fB", forwardBill);
        }

        sql += " and b.bill.patientEncounter IN :pe "
                + " and b.item=:itm "
                + " and type(b.bill)=:cls";

        hm.put("btp", BillType.InwardBill);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        hm.put("itm", item);
        hm.put("cls", bill.getClass());
        double dbl = getBillItemFacade().countByJpql(sql, hm, TemporalType.TIME);

        return dbl;
    }

    private double calCheckedBillItemCount(Item item, PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT  count(b) FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and b.bill.patientEncounter=:pe "
                + " and b.item=:itm "
                + " and type(b.bill)=:cls"
                + " and b.bill.checkedBy is not null "
                + " and b.bill.cancelled=false ";

        hm.put("btp", BillType.InwardBill);
        hm.put("pe", patientEncounter);
        hm.put("itm", item);
        hm.put("cls", BilledBill.class);

        double dbl = getBillItemFacade().countByJpql(sql, hm);

        return dbl;
    }

    public List<Bill> fetchOutSideBill(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {

        String sql = "Select i From BilledBill i "
                + " where i.retired=false"
                + "  and i.billType=:btp "
                + " and i.patientEncounter in :pe ";

        HashMap m = new HashMap();
        m.put("btp", BillType.InwardOutSideBill);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        m.put("pe", pts);
        return getBillFacade().findByJpql(sql, m, TemporalType.DATE);

        //return additionalChargeBill;
    }

    public List<Bill> fetchOutSideBill2(PatientEncounter patientEncounter) {

        String sql = "Select i From Bill i "
                + " where i.retired=false"
                + "  and i.billType=:btp "
                + " and i.patientEncounter=:pe ";

        HashMap m = new HashMap();
        m.put("btp", BillType.InwardOutSideBill);
        m.put("pe", patientEncounter);
        return getBillFacade().findByJpql(sql, m, TemporalType.DATE);

        //return additionalChargeBill;
    }

    public double caltValueFromAdditionalCharge(InwardChargeType inwardChargeType, PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        //   additionalChargeBill = new ArrayList<>();
        String sql = "Select sum(i.netValue)"
                + " From BillItem i "
                + " where i.retired=false "
                + " and i.bill.billType=:btp "
                + "and i.bill.patientEncounter IN :pe "
                + " and i.inwardChargeType=:inwCh ";
        HashMap m = new HashMap();
        m.put("btp", BillType.InwardOutSideBill);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        m.put("pe", pts);
        m.put("inwCh", inwardChargeType);
        double val = getBillFacade().findDoubleByJpql(sql, m, TemporalType.DATE);

        return val;
    }

    /**
     * OPTIMIZED: Bulk version - fetches all additional charge totals in ONE query
     */
    public Map<InwardChargeType, Double> caltValueFromAdditionalChargeBulk(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        String sql = "SELECT i.inwardChargeType, sum(i.netValue)"
                + " FROM BillItem i "
                + " WHERE i.retired=false "
                + " AND i.bill.billType=:btp "
                + " AND i.bill.patientEncounter IN :pe "
                + " GROUP BY i.inwardChargeType";

        HashMap m = new HashMap();
        m.put("btp", BillType.InwardOutSideBill);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        m.put("pe", pts);

        List<Object[]> results = getBillItemFacade().findObjectsArrayByJpql(sql, m, TemporalType.DATE);

        Map<InwardChargeType, Double> totalsMap = new HashMap<>();
        if (results != null) {
            for (Object[] row : results) {
                InwardChargeType chargeType = (InwardChargeType) row[0];
                Double total = row[1] != null ? ((Number) row[1]).doubleValue() : 0.0;
                totalsMap.merge(professionalFeeClassificationService.rowTypeFor(chargeType), total, Double::sum);
            }
        }

        return totalsMap;
    }

    /**
     * The specific Outside Charge items (name + amount, summed per item
     * name) contributing to each charge type's total, so the Interim Bill
     * can list the actual items instead of only the category label
     * (issue #22989) — the InwardChargeType a charge belongs to is already
     * derivable from the item, so callers can show the item directly rather
     * than the shared category row. Companion to
     * {@link #caltValueFromAdditionalChargeBulk} — same filter, broken out
     * per item instead of summed into one value.
     */
    public Map<InwardChargeType, List<ChargeItemTotal.AdditionalChargeItem>> caltAdditionalChargeItemDetailsBulk(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        String sql = "SELECT i.inwardChargeType, i.item.name, i.netValue"
                + " FROM BillItem i "
                + " WHERE i.retired=false "
                + " AND i.bill.billType=:btp "
                + " AND i.bill.patientEncounter IN :pe "
                + " AND i.item IS NOT NULL";

        HashMap m = new HashMap();
        m.put("btp", BillType.InwardOutSideBill);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        m.put("pe", pts);

        List<Object[]> results = getBillItemFacade().findObjectsArrayByJpql(sql, m, TemporalType.DATE);

        // Group by charge type, then merge same-named items within a type
        // (e.g. the same Outside Charge item added twice) into one summed row.
        Map<InwardChargeType, Map<String, Double>> amountsByTypeAndName = new EnumMap<>(InwardChargeType.class);
        if (results != null) {
            for (Object[] row : results) {
                InwardChargeType chargeType = (InwardChargeType) row[0];
                String itemName = (String) row[1];
                double amount = row[2] != null ? ((Number) row[2]).doubleValue() : 0.0;
                if (chargeType == null || itemName == null || itemName.isEmpty()) {
                    continue;
                }
                amountsByTypeAndName.computeIfAbsent(professionalFeeClassificationService.rowTypeFor(chargeType), k -> new LinkedHashMap<>())
                        .merge(itemName, amount, Double::sum);
            }
        }

        Map<InwardChargeType, List<ChargeItemTotal.AdditionalChargeItem>> itemsMap = new EnumMap<>(InwardChargeType.class);
        for (Map.Entry<InwardChargeType, Map<String, Double>> byType : amountsByTypeAndName.entrySet()) {
            List<ChargeItemTotal.AdditionalChargeItem> items = new ArrayList<>();
            for (Map.Entry<String, Double> byName : byType.getValue().entrySet()) {
                items.add(new ChargeItemTotal.AdditionalChargeItem(byName.getKey(), byName.getValue()));
            }
            itemsMap.put(byType.getKey(), items);
        }

        return itemsMap;
    }

    public List<PatientEncounter> fetchChildPatientEncounter(PatientEncounter patientEncounter) {
        List<PatientEncounter> cpt = new ArrayList<>();

        HashMap hm = new HashMap();
        String sql = "SELECT pe FROM PatientEncounter pe "
                + " where pe.parentEncounter = :pe "
                + " and pe.retired=false ";
        hm.put("pe", patientEncounter);

        cpt = encounterFacade.findByJpql(sql, hm);

        return cpt;
    }

    /**
     * The earliest theatre stay (TheatreRoom) still open on this admission or
     * one of its child (surgery procedure) encounters, or null. A theatre stay
     * bills by the hour until the patient is returned to the ward from theatre
     * (PatientTransferController.returnToWard), so discharge must not proceed
     * while one is open (#24718).
     */
    public PatientRoom findOpenTheatreRoom(PatientEncounter admission) {
        if (admission == null || admission.getId() == null) {
            return null;
        }
        String jpql = "SELECT pr FROM PatientRoom pr"
                + " LEFT JOIN pr.patientEncounter e"
                + " LEFT JOIN e.parentEncounter par"
                + " WHERE TYPE(pr) = :theatreClass"
                + " AND pr.retired = false"
                + " AND (pr.discharged = false OR pr.discharged IS NULL)"
                + " AND (e = :pe OR par = :pe)"
                + " ORDER BY pr.admittedAt";
        Map<String, Object> params = new HashMap<>();
        params.put("theatreClass", TheatreRoom.class);
        params.put("pe", admission);
        return getPatientRoomFacade().findFirstByJpql(jpql, params);
    }

    /**
     * Baby admissions of this mother that are still on the ward: child
     * Admissions not yet nursing discharged. A baby's charges are billed on the
     * mother's bill, so the mother's administrative discharge must wait for
     * them (#24743). An OPD card converted to this BHT is also a child
     * Admission and is left out.
     */
    public List<PatientEncounter> findBabyAdmissionsNotNursingDischarged(PatientEncounter mother) {
        if (mother == null || mother.getId() == null) {
            return new ArrayList<>();
        }
        String jpql = "SELECT a FROM PatientEncounter a"
                + " WHERE TYPE(a) = :admissionClass"
                + " AND a.retired = false"
                + " AND a.parentEncounter = :mother"
                + " AND a.convertedToAnotherEncounter = false"
                + " AND (a.nursingDischarged = false OR a.nursingDischarged IS NULL)"
                + " ORDER BY a.id";
        Map<String, Object> params = new HashMap<>();
        params.put("admissionClass", Admission.class);
        params.put("mother", mother);
        List<PatientEncounter> babies = encounterFacade.findByJpql(jpql, params);
        return babies != null ? babies : new ArrayList<>();
    }

    /**
     * User message for a theatre stay that blocks {@code action}, e.g.
     * "nursing discharge".
     */
    public String openTheatreRoomMessage(PatientRoom theatreRoom, String action) {
        String theatre = theatreRoom.getRoomFacilityCharge() != null
                ? theatreRoom.getRoomFacilityCharge().getName() : "theatre";
        String since = theatreRoom.getAdmittedAt() != null
                ? CommonFunctions.getDateFormat(theatreRoom.getAdmittedAt(), "dd MMM yyyy hh:mm a") : "an unknown time";
        return "Patient is still in theatre (" + theatre + ", since " + since + "). Theatre charges keep running until the"
                + " patient is returned to the ward from the Theatre Dashboard. Complete Return to Ward before " + action + ".";
    }

    public List<PatientItem> fetchPatientItem(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        HashMap hm = new HashMap();
        String sql = "SELECT i FROM PatientItem i "
                + " where Type(i.item)=TimedItem "
                + " and i.retired=false "
                + " and i.patientEncounter in :pe";
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        return getPatientItemFacade().findByJpql(sql, hm);
    }

    /**
     * Refuses a step that adds charges when the latest database state of the
     * admission has a saved final bill or is discharged. The session's copy of
     * the admission can predate both, so it is not used (issue #26407). No
     * config option allows adding charges after discharge today.
     * A state that cannot be read also refuses.
     * After a refusal the caller reloads the admission with
     * {@link #reloadAdmission(PatientEncounter)}.
     *
     * @return true, after showing the error, when charges are refused
     */
    public boolean refuseChargesOnLatestState(PatientEncounter encounter) {
        if (encounter == null || encounter.getId() == null) {
            return false;
        }
        Object[] r = readAdmissionState(
                "select pe.paymentFinalized, fb.id, fb.createdAt, p.name, u.name,"
                + " pe.discharged, pe.dateOfDischarge, pe.timeOfDischarge,"
                + " parent.discharged, parent.dateOfDischarge, parent.timeOfDischarge,"
                + " parent.paymentFinalized, pfb.createdAt, pp.name, pu.name, parent.bhtNo"
                + " from PatientEncounter pe left join pe.finalBill fb"
                + " left join fb.creater u left join u.webUserPerson p"
                + " left join pe.parentEncounter parent"
                + " left join parent.finalBill pfb left join pfb.creater pu left join pu.webUserPerson pp"
                + " where pe.id = :id", encounter.getId());
        if (r == null) {
            return true;
        }
        if (Boolean.TRUE.equals(r[0])) {
            String who = AdmissionStateMessages.preferName((String) r[3], (String) r[4]);
            JsfUtil.addErrorMessage(AdmissionStateMessages.finalBillSaved(who, (Date) r[2]));
            return true;
        }
        if (Boolean.TRUE.equals(r[5])) {
            JsfUtil.addErrorMessage(AdmissionStateMessages.discharged(r[6] != null ? (Date) r[6] : (Date) r[7]));
            return true;
        }
        if (Boolean.TRUE.equals(r[11])) {
            JsfUtil.addErrorMessage(AdmissionStateMessages.motherFinalBillSaved((String) r[15],
                    AdmissionStateMessages.preferName((String) r[13], (String) r[14]), (Date) r[12], "add charges"));
            return true;
        }
        if (Boolean.TRUE.equals(r[8])) {
            JsfUtil.addErrorMessage(AdmissionStateMessages.discharged(r[9] != null ? (Date) r[9] : (Date) r[10]));
            return true;
        }
        return false;
    }

    /**
     * Refuses a step that changes charges when the latest database state of the
     * admission has a saved final bill, or when that state cannot be read.
     * Discharge alone does not refuse, so a return from an inpatient stays
     * allowed (issue #26407).
     *
     * @return true, after showing the error, when the step is refused
     */
    public boolean refuseChangesAfterFinalBill(PatientEncounter encounter) {
        if (encounter == null || encounter.getId() == null) {
            return false;
        }
        Object[] r = readAdmissionState(
                "select pe.paymentFinalized, fb.createdAt, p.name, u.name,"
                + " parent.paymentFinalized, pfb.createdAt, pp.name, pu.name, parent.bhtNo"
                + " from PatientEncounter pe left join pe.finalBill fb"
                + " left join fb.creater u left join u.webUserPerson p"
                + " left join pe.parentEncounter parent"
                + " left join parent.finalBill pfb left join pfb.creater pu left join pu.webUserPerson pp"
                + " where pe.id = :id", encounter.getId());
        if (r == null) {
            return true;
        }
        if (Boolean.TRUE.equals(r[0])) {
            String who = AdmissionStateMessages.preferName((String) r[2], (String) r[3]);
            JsfUtil.addErrorMessage(AdmissionStateMessages.finalBillSaved(who, (Date) r[1], "change charges"));
            return true;
        }
        if (Boolean.TRUE.equals(r[4])) {
            JsfUtil.addErrorMessage(AdmissionStateMessages.motherFinalBillSaved((String) r[8],
                    AdmissionStateMessages.preferName((String) r[6], (String) r[7]), (Date) r[5], "change charges"));
            return true;
        }
        return false;
    }

    /**
     * The state row of one admission. A failed query and a missing row both
     * return null after showing the error, so the caller refuses the step.
     */
    private Object[] readAdmissionState(String jpql, Long encounterId) {
        Map<String, Object> params = new HashMap<>();
        params.put("id", encounterId);
        try {
            List<?> rows = patientEncounterFacade.findLightsByJpqlStrict(jpql, params);
            if (!rows.isEmpty()) {
                return (Object[]) rows.get(0);
            }
        } catch (RuntimeException e) {
            Logger.getLogger(InwardBeanController.class.getName()).log(Level.SEVERE, "Admission state lookup failed", e);
        }
        JsfUtil.addErrorMessage(AdmissionStateMessages.checkFailed());
        return null;
    }

    /**
     * Reads the admission again from the database, so a page shows the latest
     * state. Returns the given copy when the admission cannot be read.
     */
    public PatientEncounter reloadAdmission(PatientEncounter encounter) {
        if (encounter == null || encounter.getId() == null) {
            return encounter;
        }
        try {
            PatientEncounter fresh = patientEncounterFacade.findWithoutCache(encounter.getId());
            return fresh != null ? fresh : encounter;
        } catch (RuntimeException e) {
            Logger.getLogger(InwardBeanController.class.getName()).log(Level.SEVERE, "Admission reload failed", e);
            return encounter;
        }
    }

    /**
     * Nothing can be added to an admission after administrative discharge. The
     * discharge is read from the database, because the session's copy of the
     * admission can predate it. A baby's charges go on the mother's bill, so her
     * discharge closes the baby's admission too.
     *
     * @return true, after showing the error, when the admission is discharged
     */
    public boolean blockIfDischarged(PatientEncounter encounter) {
        if (encounter == null || encounter.getId() == null) {
            return false;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("id", encounter.getId());
        long discharged = patientEncounterFacade.findLongByJpql("select count(pe) from PatientEncounter pe"
                + " left join pe.parentEncounter parent"
                + " where pe.id = :id and (pe.discharged = true or parent.discharged = true)", params);
        if (discharged == 0) {
            return false;
        }
        JsfUtil.addErrorMessage("This patient has been discharged. To add anything, first cancel all final bills, then cancel the discharge on the Interim Bill page.");
        return true;
    }

    /**
     * Unconfirms every final bill of the admission except {@code keep}. Found
     * by query, not through {@code pe.getFinalBill()}: a session's copy of the
     * admission can predate the bill that has to be unconfirmed, which would
     * leave two confirmed final bills for reports to count (issue #24966).
     */
    public void unconfirmOtherFinalBills(PatientEncounter pe, Bill keep) {
        if (keep == null || keep.getId() == null) {
            // A null id binds as NULL, matches no row, and leaves older versions confirmed (#26767).
            throw new IllegalStateException("The final bill to keep must be saved before the older versions are unconfirmed.");
        }
        String jpql = "select b from Bill b"
                + " where b.patientEncounter.id = :peId"
                + " and b.billTypeAtomic = :bta"
                + " and b.confirmedFinalBill = true"
                + " and b.id <> :keepId";
        Map<String, Object> params = new HashMap<>();
        params.put("peId", pe.getId());
        params.put("bta", BillTypeAtomic.INWARD_FINAL_BILL);
        params.put("keepId", keep.getId());
        List<Bill> others = getBillFacade().findByJpql(jpql, params);
        if (others == null) {
            return;
        }
        for (Bill other : others) {
            other.setConfirmedFinalBill(false);
            getBillFacade().edit(other);
        }
    }

    public List<Bill> fetchPaymentBill(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {

        HashMap hm = new HashMap();
        String sql = "SELECT  b FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billType=:btp "
                + " and b.patientEncounter IN :pe ";
        hm.put("btp", BillType.InwardPaymentBill);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        return getBillFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    /**
     * The admission's own deposits and payments, and their refunds, for the
     * "Paid By Patient" breakdown on the final bill prints.
     * <p>
     * Read straight from {@code Bill.patientEncounter} — deliberately NOT from
     * the {@code forwardReferenceBill}/{@code backwardReferenceBills} links to
     * a final bill version, which drift when an admission has more than one
     * version and left the confirmed version printing the paid total with no
     * lines. Appointment deposits are not listed: they are converted into an
     * Inward Deposit, which is. Credit company receipts are not part of this
     * list.
     */
    public List<Bill> fetchPatientPaymentBillsForFinalBill(PatientEncounter patientEncounter) {
        if (patientEncounter == null || patientEncounter.getId() == null) {
            return new ArrayList<>();
        }
        String jpql = "select b from Bill b "
                + " where b.retired = false "
                + " and b.cancelled = false "
                + " and b.patientEncounter = :pe "
                + " and b.billTypeAtomic in :bts "
                + " order by b.createdAt";
        Map<String, Object> params = new HashMap<>();
        params.put("pe", patientEncounter);
        params.put("bts", Arrays.asList(
                BillTypeAtomic.INWARD_DEPOSIT,
                BillTypeAtomic.INWARD_DEPOSIT_REFUND,
                BillTypeAtomic.INWARD_PAYMENT,
                BillTypeAtomic.INWARD_PAYMENT_REFUND));
        return getBillFacade().findByJpql(jpql, params);
    }

    private List<Long> encounterIdsWithChildren(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        List<Long> ids = new ArrayList<>();
        if (patientEncounter != null && patientEncounter.getId() != null) {
            ids.add(patientEncounter.getId());
        }
        if (cpts != null) {
            for (PatientEncounter c : cpts) {
                if (c != null && c.getId() != null && !ids.contains(c.getId())) {
                    ids.add(c.getId());
                }
            }
        }
        return ids;
    }

    /**
     * Rows of the "Paid by Patient" section of the BHT break down pages: the
     * patient's own money for the admission (and its child encounters) -
     * deposits, payments and their refunds - without cancelled bills and
     * without the cancellation bills, so the rows add up to the section
     * total. Credit-method bills are left out, as in
     * {@link #getPaidByPatientValue(PatientEncounter)}.
     */
    public List<Bill> fetchPatientPaymentBillsForBreakDown(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        List<Long> ids = encounterIdsWithChildren(patientEncounter, cpts);
        if (ids.isEmpty()) {
            return new ArrayList<>();
        }
        // An original is dropped only while its cancellation bill is live; if the
        // cancellation was itself cancelled (flagged, or cancelled by a bill that
        // points back to it through billedBill) the money stands and the row stays.
        String jpql = "select b from Bill b left join b.cancelledBill cb "
                + " where b.retired = false "
                + " and (b.cancelled = false or cb.cancelled = true "
                + "      or exists (select x.id from Bill x where x.billedBill = cb and x.retired = false)) "
                + " and b.patientEncounter.id in :peIds "
                + " and b.billTypeAtomic in :bts "
                + " and (b.paymentMethod is null or b.paymentMethod <> :pm) "
                + " order by b.createdAt";
        Map<String, Object> params = new HashMap<>();
        params.put("peIds", ids);
        params.put("bts", Arrays.asList(
                BillTypeAtomic.INWARD_DEPOSIT,
                BillTypeAtomic.INWARD_DEPOSIT_REFUND,
                BillTypeAtomic.INWARD_PAYMENT,
                BillTypeAtomic.INWARD_PAYMENT_REFUND));
        params.put("pm", PaymentMethod.Credit);
        return getBillFacade().findByJpql(jpql, params, TemporalType.TIMESTAMP);
    }

    /**
     * Bill items of the Medicine section of the BHT break down pages: every
     * bill that feeds the Medicine charge total ({@link #INWARD_MEDICINE_BILL_TYPES}:
     * direct issues, issues on request, theatre issues, their returns and
     * cancellations, and the porter-flow accepted ward returns), plus the old
     * refund bills that were saved before bill type atomics existed. Child
     * encounters are included, as in the total.
     */
    public List<BillItem> fetchInwardMedicineBillItems(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        List<Long> ids = encounterIdsWithChildren(patientEncounter, cpts);
        if (ids.isEmpty()) {
            return new ArrayList<>();
        }
        String jpql = "select bi from BillItem bi "
                + " where bi.retired = false "
                + " and bi.bill.retired = false "
                + " and bi.bill.patientEncounter.id in :peIds "
                + " and (bi.bill.billTypeAtomic in :btas "
                + "      or (bi.bill.billTypeAtomic is null and bi.bill.billType = :legacyType and type(bi.bill) = :refundClass)) "
                + " order by bi.bill.createdAt, bi.id";
        Map<String, Object> params = new HashMap<>();
        params.put("peIds", ids);
        params.put("btas", INWARD_MEDICINE_BILL_TYPES);
        params.put("legacyType", BillType.PharmacyBhtPre);
        params.put("refundClass", RefundBill.class);
        List<BillItem> list = getBillItemFacade().findByJpql(jpql, params);
        return list == null ? new ArrayList<>() : list;
    }

    /**
     * Ward return request bills ({@code RETURN_MEDICINE_INWARD}) saved before
     * #25509, when the BHT was credited from the request and the accept bill had
     * no value and no encounter. Only requests that have accept bills, none of
     * them valued, qualify, so a return is never counted twice. Whether the
     * final bill actually contains them is decided by the caller.
     */
    public List<BillItem> fetchLegacyWardReturnRequestItems(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        List<Long> ids = encounterIdsWithChildren(patientEncounter, cpts);
        if (ids.isEmpty()) {
            return new ArrayList<>();
        }
        String jpql = "select bi from BillItem bi "
                + " where bi.retired = false "
                + " and bi.bill.retired = false "
                + " and bi.bill.patientEncounter.id in :peIds "
                + " and bi.bill.billTypeAtomic = :retBta "
                + " and exists (select a.id from Bill a where a.backwardReferenceBill = bi.bill and a.retired = false and a.billTypeAtomic = :accBta) "
                + " and not exists (select v.id from Bill v where v.backwardReferenceBill = bi.bill and v.retired = false and v.billTypeAtomic = :accBta and v.netTotal <> 0) "
                + " order by bi.bill.createdAt, bi.id";
        Map<String, Object> params = new HashMap<>();
        params.put("peIds", ids);
        params.put("retBta", BillTypeAtomic.RETURN_MEDICINE_INWARD);
        params.put("accBta", BillTypeAtomic.ACCEPT_RETURN_MEDICINE_INWARD);
        List<BillItem> list = getBillItemFacade().findByJpql(jpql, params);
        return list == null ? new ArrayList<>() : list;
    }

    /**
     * Bill numbers of the admission's ward return requests ({@code RETURN_MEDICINE_INWARD})
     * that pharmacy has not fully accepted yet. The BHT is credited only on acceptance
     * (#25509), so discharging with one pending would leave the return off the bill
     * (issue #23973). Same rules as the Accept Returns from Ward list: not cancelled or
     * retired, not marked completed or fully issued (NULL counts as not), and at least
     * one line with quantity still to accept.
     */
    public List<String> findWardReturnsAwaitingPharmacy(PatientEncounter patientEncounter) {
        List<String> pending = new ArrayList<>();
        if (patientEncounter == null || patientEncounter.getId() == null) {
            return pending;
        }
        String itemJpql = "select bi.id, bi.qty, bi.bill.deptId, bi.bill.id from BillItem bi "
                + " where bi.bill.patientEncounter.id = :peId "
                + " and bi.bill.billTypeAtomic = :retBta "
                + " and (bi.bill.retired = false or bi.bill.retired is null) "
                + " and bi.bill.cancelled = false "
                + " and (bi.bill.completed = false or bi.bill.completed is null) "
                + " and (bi.bill.fullyIssued = false or bi.bill.fullyIssued is null) "
                + " and (bi.retired = false or bi.retired is null) "
                + " order by bi.bill.createdAt, bi.id";
        Map<String, Object> params = new HashMap<>();
        params.put("peId", patientEncounter.getId());
        params.put("retBta", BillTypeAtomic.RETURN_MEDICINE_INWARD);
        List<Object[]> rows = getBillItemFacade().findObjectsArrayByJpql(itemJpql, params, TemporalType.TIMESTAMP);
        if (rows == null || rows.isEmpty()) {
            return pending;
        }

        List<Long> itemIds = new ArrayList<>();
        for (Object[] row : rows) {
            if (row[0] != null) {
                itemIds.add((Long) row[0]);
            }
        }
        Map<Long, Double> acceptedQty = new HashMap<>();
        if (!itemIds.isEmpty()) {
            String acceptedJpql = "select bi.referanceBillItem.id, sum(abs(bi.qty)) from BillItem bi "
                    + " where bi.referanceBillItem.id in :refIds "
                    + " and bi.bill.billTypeAtomic = :accBta "
                    + " and (bi.bill.retired = false or bi.bill.retired is null) "
                    + " and bi.bill.cancelled = false "
                    + " group by bi.referanceBillItem.id";
            Map<String, Object> accParams = new HashMap<>();
            accParams.put("refIds", itemIds);
            accParams.put("accBta", BillTypeAtomic.ACCEPT_RETURN_MEDICINE_INWARD);
            List<Object[]> accRows = getBillItemFacade().findObjectsArrayByJpql(acceptedJpql, accParams, TemporalType.TIMESTAMP);
            if (accRows != null) {
                for (Object[] r : accRows) {
                    if (r[0] != null) {
                        acceptedQty.put((Long) r[0], r[1] != null ? ((Number) r[1]).doubleValue() : 0.0);
                    }
                }
            }
        }

        Set<Long> seenBills = new HashSet<>();
        for (Object[] row : rows) {
            Long itemId = (Long) row[0];
            Long billId = (Long) row[3];
            if (itemId == null || billId == null || seenBills.contains(billId)) {
                continue;
            }
            double returned = row[1] != null ? Math.abs(((Number) row[1]).doubleValue()) : 0.0;
            Double accepted = acceptedQty.get(itemId);
            if (returned - (accepted != null ? accepted : 0.0) > 0.001) {
                seenBills.add(billId);
                pending.add(row[2] != null ? (String) row[2] : "(no bill number)");
            }
        }
        return pending;
    }

    /** The Medicine charge lines (all issuing departments) stored on the admission's final bill, summed, or null. */
    public Double fetchFinalBillMedicineNet(PatientEncounter patientEncounter) {
        if (patientEncounter == null || patientEncounter.getFinalBill() == null
                || patientEncounter.getFinalBill().getId() == null) {
            return null;
        }
        String jpql = "select sum(bi.netValue) from BillItem bi "
                + " where bi.retired = false "
                + " and bi.bill.id = :fbId "
                + " and bi.inwardChargeType in :icts";
        Map<String, Object> params = new HashMap<>();
        params.put("fbId", patientEncounter.getFinalBill().getId());
        params.put("icts", Arrays.asList(InwardChargeType.Opd_Medicine, InwardChargeType.Etu_Medicine,
                InwardChargeType.Pharmacy_Medicine, InwardChargeType.Inward_Medicine,
                InwardChargeType.Theatre_Medicine, InwardChargeType.Other_Medicine));
        return getBillItemFacade().findDoubleByJpql(jpql, params);
    }

    /**
     * Bill items of the Store Issue section of the BHT break down pages: all
     * store-to-inward bills (issues, returns, cancellations), the same set
     * {@link #calCostOfIssue(PatientEncounter, BillType, List)} totals.
     */
    public List<BillItem> fetchStoreIssueBillItems(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        List<Long> ids = encounterIdsWithChildren(patientEncounter, cpts);
        if (ids.isEmpty()) {
            return new ArrayList<>();
        }
        String jpql = "select bi from BillItem bi "
                + " where bi.retired = false "
                + " and bi.bill.retired = false "
                + " and bi.bill.billType = :bt "
                + " and bi.bill.patientEncounter.id in :peIds "
                + " order by bi.bill.createdAt, bi.id";
        Map<String, Object> params = new HashMap<>();
        params.put("bt", BillType.StoreBhtPre);
        params.put("peIds", ids);
        List<BillItem> list = getBillItemFacade().findByJpql(jpql, params);
        return list == null ? new ArrayList<>() : list;
    }

    /**
     * Receipts from credit companies against the admission for the
     * "Credit Company Payment" section: one row per receipt item, leaving out
     * cancelled receipts and their cancellation bills.
     */
    public List<BillItem> fetchCreditCompanyReceiptItems(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        List<Long> ids = encounterIdsWithChildren(patientEncounter, cpts);
        if (ids.isEmpty()) {
            return new ArrayList<>();
        }
        String jpql = "select bi from BillItem bi left join bi.bill bl left join bl.cancelledBill cb "
                + " where bi.retired = false "
                + " and bi.bill.retired = false "
                + " and (bi.bill.cancelled = false or cb.cancelled = true "
                + "      or exists (select x.id from Bill x where x.billedBill = cb and x.retired = false)) "
                + " and bi.bill.billTypeAtomic = :bta "
                + " and bi.patientEncounter.id in :peIds "
                + " order by bi.bill.createdAt, bi.id";
        Map<String, Object> params = new HashMap<>();
        params.put("bta", BillTypeAtomic.INPATIENT_CREDIT_COMPANY_PAYMENT_RECEIVED);
        params.put("peIds", ids);
        List<BillItem> list = getBillItemFacade().findByJpql(jpql, params);
        return list == null ? new ArrayList<>() : list;
    }

    /**
     * The amounts committed to credit companies when the admission's final
     * bill was settled (one bill per company), with what each company has
     * paid so far in {@code settledAmountBySponsor}.
     */
    public List<Bill> fetchCreditCompanyCommitmentBills(PatientEncounter patientEncounter) {
        if (patientEncounter == null || patientEncounter.getFinalBill() == null
                || patientEncounter.getFinalBill().getId() == null) {
            return new ArrayList<>();
        }
        String jpql = "select b from Bill b "
                + " where b.retired = false "
                + " and b.cancelled = false "
                + " and b.billTypeAtomic = :bta "
                + " and b.referenceBill.id = :fbId "
                + " order by b.createdAt, b.id";
        Map<String, Object> params = new HashMap<>();
        params.put("bta", BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);
        params.put("fbId", patientEncounter.getFinalBill().getId());
        List<Bill> list = getBillFacade().findByJpql(jpql, params);
        return list == null ? new ArrayList<>() : list;
    }

    public List<Bill> fetchPostFinalPaymentBill(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {

        HashMap hm = new HashMap();
        String sql = "SELECT  b FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billType=:btp "
                + " and b.patientEncounter IN :pe ";
        hm.put("btp", BillType.PostFinalBillInwardPayment);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        hm.put("pe", pts);
        return getBillFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    public double calPatientRoomChargeDiscount(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(pr.discountRoomCharge) FROM PatientRoom pr "
                + " where pr.retired=false"
                + " and pr.patientEncounter=:pe "
                + " order by pr.createdAt";
        hm.put("pe", patientEncounter);
        return getPatientRoomFacade().findDoubleByJpql(sql, hm);

    }

    public double calPatientRoomAdminChargeDiscount(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(pr.discountAdministrationCharge) FROM PatientRoom pr "
                + " where pr.retired=false"
                + " and pr.patientEncounter=:pe "
                + " order by pr.createdAt";
        hm.put("pe", patientEncounter);
        return getPatientRoomFacade().findDoubleByJpql(sql, hm);

    }

    public double calPatientRoomMadicalCareChargeDiscount(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(pr.discountMedicalCareCharge) FROM PatientRoom pr "
                + " where pr.retired=false"
                + " and pr.patientEncounter=:pe "
                + " order by pr.createdAt";
        hm.put("pe", patientEncounter);
        return getPatientRoomFacade().findDoubleByJpql(sql, hm);

    }

    public double calPatientRoomLinenChargeDiscount(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(pr.discountLinenCharge) FROM PatientRoom pr "
                + " where pr.retired=false"
                + " and pr.patientEncounter=:pe "
                + " order by pr.createdAt";
        hm.put("pe", patientEncounter);
        return getPatientRoomFacade().findDoubleByJpql(sql, hm);

    }

    public double calPatientMoChargeDiscount(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(pr.discountMoCharge) FROM PatientRoom pr "
                + " where pr.retired=false"
                + " and pr.patientEncounter=:pe "
                + " order by pr.createdAt";
        hm.put("pe", patientEncounter);
        return getPatientRoomFacade().findDoubleByJpql(sql, hm);

    }

    public double calPatientMaintananceChargeDiscount(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(pr.discountMaintainCharge) FROM PatientRoom pr "
                + " where pr.retired=false"
                + " and pr.patientEncounter=:pe "
                + " order by pr.createdAt";
        hm.put("pe", patientEncounter);
        return getPatientRoomFacade().findDoubleByJpql(sql, hm);

    }

    public double calPatientNursingChargeDiscount(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(pr.discountNursingCharge) FROM PatientRoom pr "
                + " where pr.retired=false"
                + " and pr.patientEncounter=:pe "
                + " order by pr.createdAt";
        hm.put("pe", patientEncounter);
        return getPatientRoomFacade().findDoubleByJpql(sql, hm);

    }

    public double calPatientRoomChargeAdjusted(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(pr.adjustedRoomCharge) FROM PatientRoom pr "
                + " where pr.retired=false"
                + " and pr.patientEncounter=:pe "
                + " order by pr.createdAt";
        hm.put("pe", patientEncounter);
        return getPatientRoomFacade().findDoubleByJpql(sql, hm);

    }

    public double calPatientRoomLinenChargeAdjusted(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(pr.ajdustedLinenCharge) FROM PatientRoom pr "
                + " where pr.retired=false"
                + " and pr.patientEncounter=:pe "
                + " order by pr.createdAt";
        hm.put("pe", patientEncounter);
        return getPatientRoomFacade().findDoubleByJpql(sql, hm);

    }

    public double calPatientRoomAdminAdjusted(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(pr.ajdustedAdministrationCharge) "
                + " FROM PatientRoom pr "
                + " where pr.retired=false"
                + " and pr.patientEncounter=:pe "
                + " order by pr.createdAt";
        hm.put("pe", patientEncounter);
        return getPatientRoomFacade().findDoubleByJpql(sql, hm);

    }

    public double calPatientRoomMadicalCareAdjusted(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(pr.ajdustedMedicalCareCharge) FROM PatientRoom pr "
                + " where pr.retired=false"
                + " and pr.patientEncounter=:pe "
                + " order by pr.createdAt";
        hm.put("pe", patientEncounter);
        return getPatientRoomFacade().findDoubleByJpql(sql, hm);

    }

    public double calPatientMoChargeAdjusted(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(pr.adjustedMoCharge) FROM PatientRoom pr "
                + " where pr.retired=false"
                + " and pr.patientEncounter=:pe "
                + " order by pr.createdAt";
        hm.put("pe", patientEncounter);
        return getPatientRoomFacade().findDoubleByJpql(sql, hm);

    }

    public double calPatientMaintananceChargeAdjusted(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(pr.adjustedMaintainCharge) FROM PatientRoom pr "
                + " where pr.retired=false"
                + " and pr.patientEncounter=:pe "
                + " order by pr.createdAt";
        hm.put("pe", patientEncounter);
        return getPatientRoomFacade().findDoubleByJpql(sql, hm);

    }

    public double calPatientNursingChargeAdjusted(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(pr.ajdustedNursingCharge) "
                + " FROM PatientRoom pr "
                + " where pr.retired=false"
                + " and pr.patientEncounter=:pe "
                + " order by pr.createdAt";
        hm.put("pe", patientEncounter);
        return getPatientRoomFacade().findDoubleByJpql(sql, hm);

    }

    public List<DepartmentBillItems> createDepartmentBillItems(PatientEncounter patientEncounter, Bill forwardRefBill, List<PatientEncounter> cpts) {
        long startTime = System.currentTimeMillis();
        System.out.println("=== createDepartmentBillItems START ===");

        List<DepartmentBillItems> list = new ArrayList<>();

        List<Department> deptList = getToDepartmentList(patientEncounter, forwardRefBill, cpts);
        System.out.println("Found " + deptList.size() + " departments");

        for (Department dep : deptList) {
            // A bill item with a null toDepartment can make the DISTINCT query above
            // return a null element; skip it rather than NPE on dep.getName().
            if (dep == null) {
                continue;
            }
            long deptStartTime = System.currentTimeMillis();
            DepartmentBillItems table = new DepartmentBillItems();

            List<Item> items = getToDepartmentItems(patientEncounter, dep, forwardRefBill, cpts);
            System.out.println("Department: " + dep.getName() + " has " + items.size() + " items");

            for (Item itm : items) {
                long itemStartTime = System.currentTimeMillis();
                double billed = calBillItemCount(new BilledBill(), itm, patientEncounter, forwardRefBill, cpts);
                double cancelld = calBillItemCount(new CancelledBill(), itm, patientEncounter, forwardRefBill, cpts);
                double refund = calBillItemCount(new RefundBill(), itm, patientEncounter, forwardRefBill, cpts);
//                System.err.println("Billed " + billed);
//                System.err.println("Cancelled " + cancelld);
//                System.err.println("Refun " + refund);

                itm.setTransCheckedCount(calCheckedBillItemCount(itm, patientEncounter));
                itm.setTransBillItemCount(billed - (cancelld + refund));
                itm.setTransCancelledBillItemCount(cancelld);
                itm.setTransRefundedBillItemCount(refund);

                long itemTime = System.currentTimeMillis() - itemStartTime;
                if (itemTime > 100) {
                    System.out.println("  SLOW Item: " + itm.getName() + " took " + itemTime + "ms");
                }
            }

            table.setDepartment(dep);
            table.setItems(items);

            list.add(table);

            long deptTime = System.currentTimeMillis() - deptStartTime;
            System.out.println("Department " + dep.getName() + " completed in " + deptTime + "ms");
        }

        long totalTime = System.currentTimeMillis() - startTime;
        System.out.println("=== createDepartmentBillItems END: Total time = " + totalTime + "ms ===");
//        calServiceTot(departmentBillItems);
        return list;

    }

    /**
     * OPTIMIZED VERSION: Fetches all bill item counts in bulk queries instead of N+1 queries
     * This reduces 88 database round-trips to just 4 round-trips
     * Performance: 30 seconds -> <2 seconds on high-latency connections
     */
    public List<DepartmentBillItems> createDepartmentBillItemsOptimized(PatientEncounter patientEncounter, Bill forwardRefBill, List<PatientEncounter> cpts) {
        long startTime = System.currentTimeMillis();
        System.out.println("=== createDepartmentBillItemsOptimized START ===");

        List<DepartmentBillItems> list = new ArrayList<>();
        List<Department> deptList = getToDepartmentList(patientEncounter, forwardRefBill, cpts);
        System.out.println("Found " + deptList.size() + " departments");

        // Build list of patient encounters
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }

        for (Department dep : deptList) {
            // A bill item with a null toDepartment can make the DISTINCT query above
            // return a null element; skip it rather than NPE on dep.getName().
            if (dep == null) {
                continue;
            }
            long deptStartTime = System.currentTimeMillis();
            DepartmentBillItems table = new DepartmentBillItems();

            List<Item> items = getToDepartmentItems(patientEncounter, dep, forwardRefBill, cpts);
            System.out.println("Department: " + dep.getName() + " has " + items.size() + " items");

            if (!items.isEmpty()) {
                // BULK QUERY 1: Get all billed quantities for all items in one query
                Map<Long, Double> billedCounts = getBulkBillItemCounts(items, pts, forwardRefBill, BilledBill.class);

                // BULK QUERY 2: Get all cancelled quantities
                Map<Long, Double> cancelledCounts = getBulkBillItemCounts(items, pts, forwardRefBill, CancelledBill.class);

                // BULK QUERY 3: Get all refund quantities
                Map<Long, Double> refundCounts = getBulkBillItemCounts(items, pts, forwardRefBill, RefundBill.class);

                // BULK QUERY 4: Get all checked quantities
                Map<Long, Double> checkedCounts = getBulkCheckedBillItemCounts(items, patientEncounter);

                // BULK QUERY 5: Get Gross/Discount/Margin/Net/VAT value breakdown
                Map<Long, double[]> valueBreakdown = getBulkBillItemValueBreakdown(items, pts);

                // BULK QUERY 6: Get pending-check bill counts (distinct bills, not quantity)
                Map<Long, Long> pendingCheckBillCounts = getBulkPendingCheckBillCounts(items, pts, forwardRefBill);

                // Apply the counts to items (no more database queries!)
                for (Item itm : items) {
                    double billed = billedCounts.getOrDefault(itm.getId(), 0.0);
                    double cancelled = cancelledCounts.getOrDefault(itm.getId(), 0.0);
                    double refund = refundCounts.getOrDefault(itm.getId(), 0.0);
                    double checked = checkedCounts.getOrDefault(itm.getId(), 0.0);
                    double[] values = valueBreakdown.getOrDefault(itm.getId(), new double[5]);
                    long pendingCheckBillCount = pendingCheckBillCounts.getOrDefault(itm.getId(), 0L);

                    itm.setTransCheckedCount(checked);
                    itm.setTransBillItemCount(billed - (cancelled + refund));
                    itm.setTransCancelledBillItemCount(cancelled);
                    itm.setTransRefundedBillItemCount(refund);
                    itm.setTransGrossValue(values[0]);
                    itm.setTransDiscount(values[1]);
                    itm.setTransMarginValue(values[2]);
                    itm.setTransNetValue(values[3]);
                    itm.setTransVat(values[4]);
                    itm.setTransPendingCheckBillCount(pendingCheckBillCount);
                }
            }

            table.setDepartment(dep);
            table.setItems(items);
            list.add(table);

            long deptTime = System.currentTimeMillis() - deptStartTime;
            System.out.println("Department " + dep.getName() + " completed in " + deptTime + "ms");
        }

        long totalTime = System.currentTimeMillis() - startTime;
        System.out.println("=== createDepartmentBillItemsOptimized END: Total time = " + totalTime + "ms ===");
        return list;
    }

    /**
     * Bulk query to get bill item quantities for multiple items at once.
     * Returns a map of itemId -> total quantity (sum of BillItem.qty, not
     * a row count - a single BillItem can carry qty > 1).
     */
    private Map<Long, Double> getBulkBillItemCounts(List<Item> items, List<PatientEncounter> pts, Bill forwardBill, Class billClass) {
        if (items == null || items.isEmpty()) {
            return new HashMap<>();
        }

        HashMap hm = new HashMap();
        String sql = "SELECT b.item.id, SUM(ABS(b.qty)) FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and b.bill.patientEncounter IN :pe "
                + " and b.item IN :items "
                + " and type(b.bill)=:cls";

        if (forwardBill != null) {
            sql += " and b.bill.forwardReferenceBill=:fB";
            hm.put("fB", forwardBill);
        }

        sql += " GROUP BY b.item.id";

        hm.put("btp", BillType.InwardBill);
        hm.put("pe", pts);
        hm.put("items", items);
        hm.put("cls", billClass);

        List<Object[]> results = getBillItemFacade().findObjectsArrayByJpql(sql, hm, TemporalType.TIME);

        Map<Long, Double> countMap = new HashMap<>();
        if (results != null) {
            for (Object[] row : results) {
                Long itemId = (Long) row[0];
                Double count = row[1] != null ? ((Number) row[1]).doubleValue() : 0.0;
                countMap.put(itemId, count);
            }
        }

        return countMap;
    }

    /**
     * Bulk query to get the Gross/Discount/Margin/Net/VAT value breakdown for
     * multiple items at once. Returns a map of itemId -> {gross, discount, margin, net, vat}.
     */
    private Map<Long, double[]> getBulkBillItemValueBreakdown(List<Item> items, List<PatientEncounter> pts) {
        if (items == null || items.isEmpty()) {
            return new HashMap<>();
        }

        HashMap hm = new HashMap();
        String sql = "SELECT b.item.id, sum(b.grossValue), sum(b.discount), sum(b.marginValue), sum(b.netValue), sum(b.vat) "
                + " FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and b.bill.patientEncounter IN :pe "
                + " and b.item IN :items "
                + " GROUP BY b.item.id";

        hm.put("btp", BillType.InwardBill);
        hm.put("pe", pts);
        hm.put("items", items);

        List<Object[]> results = getBillItemFacade().findObjectsArrayByJpql(sql, hm, TemporalType.TIME);

        Map<Long, double[]> valueMap = new HashMap<>();
        if (results != null) {
            for (Object[] row : results) {
                Long itemId = (Long) row[0];
                double gross = row[1] != null ? ((Number) row[1]).doubleValue() : 0.0;
                double discount = row[2] != null ? ((Number) row[2]).doubleValue() : 0.0;
                double margin = row[3] != null ? ((Number) row[3]).doubleValue() : 0.0;
                double net = row[4] != null ? ((Number) row[4]).doubleValue() : 0.0;
                double vat = row[5] != null ? ((Number) row[5]).doubleValue() : 0.0;
                valueMap.put(itemId, new double[]{gross, discount, margin, net, vat});
            }
        }

        return valueMap;
    }

    /**
     * Bulk query to get checked bill item quantities for multiple items at
     * once. Returns a map of itemId -> total checked quantity (sum of
     * BillItem.qty), matching the quantity basis of getBulkBillItemCounts so
     * Pending Check Count (billed - checked) stays in the same unit.
     */
    private Map<Long, Double> getBulkCheckedBillItemCounts(List<Item> items, PatientEncounter patientEncounter) {
        if (items == null || items.isEmpty()) {
            return new HashMap<>();
        }

        HashMap hm = new HashMap();
        String sql = "SELECT b.item.id, SUM(ABS(b.qty)) FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and b.bill.patientEncounter=:pe "
                + " and b.item IN :items "
                + " and type(b.bill)=:cls "
                + " and b.bill.checkedBy is not null "
                + " and b.bill.cancelled=false "
                + " GROUP BY b.item.id";

        hm.put("btp", BillType.InwardBill);
        hm.put("pe", patientEncounter);
        hm.put("items", items);
        hm.put("cls", BilledBill.class);

        List<Object[]> results = getBillItemFacade().findObjectsArrayByJpql(sql, hm, TemporalType.TIMESTAMP);

        Map<Long, Double> countMap = new HashMap<>();
        if (results != null) {
            for (Object[] row : results) {
                Long itemId = (Long) row[0];
                Double count = row[1] != null ? ((Number) row[1]).doubleValue() : 0.0;
                countMap.put(itemId, count);
            }
        }

        return countMap;
    }

    /**
     * Bulk query to get the pending-check bill count for multiple items at
     * once. Unlike getBulkBillItemCounts/getBulkCheckedBillItemCounts (which
     * are quantity-based), this counts distinct Bills - not summed qty -
     * since "Pending Check Count" on the Service Details tab means "how many
     * bills for this item still need checking", not a quantity.
     */
    private Map<Long, Long> getBulkPendingCheckBillCounts(List<Item> items, List<PatientEncounter> pts, Bill forwardBill) {
        if (items == null || items.isEmpty()) {
            return new HashMap<>();
        }

        HashMap hm = new HashMap();
        String sql = "SELECT b.item.id, COUNT(DISTINCT b.bill) FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and b.bill.patientEncounter IN :pe "
                + " and b.item IN :items "
                + " and type(b.bill)=:cls "
                + " and b.bill.checkedBy is null "
                + " and b.bill.cancelled=false";

        if (forwardBill != null) {
            sql += " and b.bill.forwardReferenceBill=:fB";
            hm.put("fB", forwardBill);
        }

        sql += " GROUP BY b.item.id";

        hm.put("btp", BillType.InwardBill);
        hm.put("pe", pts);
        hm.put("items", items);
        hm.put("cls", BilledBill.class);

        List<Object[]> results = getBillItemFacade().findObjectsArrayByJpql(sql, hm, TemporalType.TIME);

        Map<Long, Long> countMap = new HashMap<>();
        if (results != null) {
            for (Object[] row : results) {
                Long itemId = (Long) row[0];
                Long count = (Long) row[1];
                countMap.put(itemId, count);
            }
        }

        return countMap;
    }

    /**
     * Bulk query returning the most recently checked inward BillItem for each
     * item of the given patient encounter. Used by the Service Details tab to
     * display "Checked By" / "Checked At" per aggregated item row without adding
     * transient fields to the shared Item entity.
     *
     * @return map of itemId -> latest checked BillItem
     */
    public Map<Long, BillItem> getLatestCheckedBillItemsByItem(PatientEncounter patientEncounter) {
        Map<Long, BillItem> map = new HashMap<>();
        if (patientEncounter == null) {
            return map;
        }

        HashMap hm = new HashMap();
        String sql = "SELECT b FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and b.bill.patientEncounter=:pe "
                + " and type(b.bill)=:cls "
                + " and b.bill.checkedBy is not null "
                + " and b.bill.checkeAt is not null "
                + " and b.bill.cancelled=false "
                + " order by b.bill.checkeAt desc ";

        hm.put("btp", BillType.InwardBill);
        hm.put("pe", patientEncounter);
        hm.put("cls", BilledBill.class);

        List<BillItem> results = getBillItemFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);
        if (results != null) {
            // Ordered by checkeAt desc, so the first row seen per item is the latest.
            for (BillItem bi : results) {
                if (bi.getItem() != null && bi.getItem().getId() != null
                        && !map.containsKey(bi.getItem().getId())) {
                    map.put(bi.getItem().getId(), bi);
                }
            }
        }
        return map;
    }

    public Fee getStaffFeeForInward(WebUser webUser) {
        String sql = "Select f From InwardFee f "
                + " where f.retired=false "
                + " and f.feeType=:st ";

        HashMap hm = new HashMap();
        hm.put("st", FeeType.Staff);

        Fee fee = getFeeFacade().findFirstByJpql(sql, hm);
        if (fee == null) {
            fee = new InwardFee();
            fee.setCreatedAt(new Date());
            fee.setCreater(webUser);
            fee.setFeeType(FeeType.Staff);

            if (fee.getId() == null) {
                getFeeFacade().create(fee);
            }
        }

        return fee;

    }

    public Bill fetchFinalBill(PatientEncounter patientEncounter) {
        String sql = "Select b From BilledBill b "
                + " where b.retired=false "
                + " and b.cancelled=false "
                + " and b.billType=:btp "
                + " and b.confirmedFinalBill=true "
                + " and b.patientEncounter=:pe"
                + " order by b.id desc";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardFinalBill);
        hm.put("pe", patientEncounter);

        return getBillFacade().findFirstByJpql(sql, hm);
    }

    public List<Bill> fetchFinalBills() {
        String sql = "Select b From BilledBill b "
                + " where b.retired=false "
                + " and b.cancelled=false "
                + " and b.billType=:btp "
                + " and b.confirmedFinalBill=true "
                + " and b.patientEncounter.paymentFinalized=true";
        HashMap hm = new HashMap();
        hm.put("btp", BillType.InwardFinalBill);

        return getBillFacade().findByJpql(sql, hm);
    }

    public void updateFinalFill(PatientEncounter patientEncounter) {
        Bill b = fetchFinalBill(patientEncounter);
        if (b == null) {
            return;
        }
        recountFinalBillPaid(b);
        getBillFacade().edit(b);
    }

    /**
     * The one recount of an inpatient final bill's paid amount, balance,
     * settledAmountByPatient and settledAmountBySponsor (#26152). Every path
     * that changes them calls this, so they never depend on the order of
     * earlier actions: a credit company receipt is not lost by the next
     * patient payment, and a refund or cancel is not missed. See
     * {@link FinalBillPaidFigures} for how the parts add up. An approved
     * final bill carries only the post final payments made up to its approval
     * time (#23848). Sets the fields on the bill and does NOT save it; the
     * caller saves, under the per-admission final bill lock.
     */
    public void recountFinalBillPaid(Bill finalBill) {
        if (finalBill == null || finalBill.getPatientEncounter() == null) {
            return;
        }
        PatientEncounter pe = finalBill.getPatientEncounter();
        FinalBillPaidFigures figures = FinalBillPaidFigures.of(
                getPaidValue(pe),
                getPaidByCreditMethodValue(pe),
                getPostFinalPaymentTotalIncludedIn(finalBill),
                getCreditCompanyReceiptsNet(pe));
        finalBill.setPaidAmount(figures.getPaidAmount());
        finalBill.setSettledAmountByPatient(figures.getSettledAmountByPatient());
        finalBill.setSettledAmountBySponsor(figures.getSettledAmountBySponsor());
        finalBill.setBalance(figures.balanceFor(finalBill.getNetTotal()));
    }

    /**
     * Recounts the credit company shares of a settled final bill after a post
     * final patient payment, cancel or refund (#26159). Each commitment bill
     * keeps the share fixed at settle in {@code total}; {@code netTotal} (what
     * the company still owes, read by the company receipt page and the credit
     * reports) is that share lowered by the post final payments the final bill
     * carries, last company first, never below 0 and never below what that
     * company has already paid ({@link CompanyShareAllocation}); the rest is a
     * patient overpayment (final bill balance below 0). A recount, not increments, so the order
     * of payments and cancels does not matter. An approved final bill carries
     * only the rows created up to its approval time (#23848), the same rule as
     * {@link #getPostFinalPaymentTotalIncludedIn}. Each commitment bill is
     * reloaded and only that fresh copy is saved. Call it under the
     * per-admission final bill lock.
     */
    public void recountCreditCompanyShares(Bill finalBill) {
        if (finalBill == null || finalBill.getId() == null || finalBill.getPatientEncounter() == null
                || finalBill.getPatientEncounter().getId() == null) {
            return;
        }
        // Read the confirmed state fresh, inside the lock: only the confirmed version
        // carries the company shares (#26163).
        PatientEncounter freshPe = patientEncounterFacade.findWithoutCache(finalBill.getPatientEncounter().getId());
        Bill freshFinal = getBillFacade().findWithoutCache(finalBill.getId());
        if (freshPe == null || freshFinal == null || !freshFinal.isConfirmedFinalBill()
                || (freshPe.getFinalBill() != null && freshPe.getFinalBill().getId() != null
                && !freshPe.getFinalBill().getId().equals(freshFinal.getId()))) {
            return;
        }
        finalBill = freshFinal;
        List<Bill> found = fetchCreditCompanyCommitmentBills(freshPe);
        List<Bill> commitments = new ArrayList<>();
        for (Bill b : found) {
            if (b.getReferenceBill() != null && finalBill.getId().equals(b.getReferenceBill().getId())) {
                commitments.add(b);
            }
        }
        if (commitments.isEmpty()) {
            return;
        }
        commitments.sort(Comparator.comparing(Bill::getId));
        List<Bill> fresh = new ArrayList<>();
        double[] originals = new double[commitments.size()];
        double[] paid = new double[commitments.size()];
        double[] settledByCompany = new double[commitments.size()];
        double[] settledByPatient = new double[commitments.size()];
        Object[] companyKeys = new Object[commitments.size()];
        for (int i = 0; i < commitments.size(); i++) {
            Bill f = getBillFacade().findWithoutCache(commitments.get(i).getId());
            if (f == null) {
                return;
            }
            fresh.add(f);
            companyKeys[i] = f.getCreditCompany() == null ? null : f.getCreditCompany().getId();
            // total is the share fixed at settle and nothing else writes it afterwards;
            // a commitment with no total (older data) takes it from netTotal once.
            originals[i] = f.getTotal() > 0 ? f.getTotal() : f.getNetTotal();
            // What the company has paid this admission, across every version's commitment (#26163).
            // Duplicate commitments of one company all read the same company total here.
            settledByCompany[i] = sumSettled(f, CountedServiceType.CREDIT_SETTLE_BY_COMPANY);
            settledByPatient[i] = sumSettled(f, CountedServiceType.CREDIT_SETTLE_BY_PATIENT);
            paid[i] = settledByCompany[i] + settledByPatient[i];
        }
        // One floor per company, spread back over its commitments (#26163).
        double[] lowered = CompanyShareAllocation.lowerSharesByCompany(originals, companyKeys, paid,
                getPostFinalPaymentTotalIncludedIn(finalBill));
        double[] fractions = CompanyShareAllocation.paidFractions(companyKeys, lowered, paid);
        for (int i = 0; i < fresh.size(); i++) {
            Bill f = fresh.get(i);
            if (f.getTotal() <= 0) {
                f.setTotal(originals[i]);
            }
            f.setNetTotal(lowered[i]);
            f.setPaidAmount(paid[i] * fractions[i]);
            f.setSettledAmountBySponsor(settledByCompany[i] * fractions[i]);
            f.setSettledAmountByPatient(settledByPatient[i] * fractions[i]);
            f.setBalance(creditBean.calculateOutstandingBalance(f));
            getBillFacade().edit(f);
        }
    }

    /**
     * Credit companies that have receipts (company or patient settle items) on
     * any non-cancelled commitment bill of the admission, whichever final bill
     * version the commitment belongs to (#26163), with what each has paid
     * (company receipts net of cancels). Used to block a share below the paid
     * figure even for a company left out of the new version.
     */
    public Map<Institution, Double> fetchPaidByCompanyWithReceipts(PatientEncounter encounter) {
        Map<Institution, Double> result = new java.util.LinkedHashMap<>();
        if (encounter == null) {
            return result;
        }
        String jpql = "select b from Bill b "
                + " where b.retired = false "
                + " and b.cancelled = false "
                + " and b.billTypeAtomic = :bta "
                + " and b.patientEncounter = :pe "
                + " and b.creditCompany is not null "
                + " and exists (select bi.id from BillItem bi where bi.retired = false and bi.referenceBill = b)";
        Map<String, Object> params = new HashMap<>();
        params.put("bta", BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);
        params.put("pe", encounter);
        List<Bill> bills = getBillFacade().findByJpql(jpql, params);
        if (bills != null) {
            for (Bill b : bills) {
                Institution c = b.getCreditCompany();
                if (c != null && !result.containsKey(c)) {
                    result.put(c, fetchCompanyPaidAmount(encounter, c));
                }
            }
        }
        return result;
    }

    /**
     * The settle items (company or patient, net of cancels) on every
     * non-cancelled company commitment bill of the same credit company in the
     * same admission, whichever final bill version the commitment belongs to
     * (#26163). A commitment with no credit company counts only itself.
     */
    private double sumSettled(Bill commitment, CountedServiceType type) {
        return creditBean.getSettledAmountOnCommitments(fetchCommitmentIdsOfSameCompany(commitment), type);
    }

    /**
     * What one credit company has paid in an admission: company receipts net of
     * cancels on all of that company's commitment bills, across every final
     * bill version (#26163).
     */
    public double fetchCompanyPaidAmount(PatientEncounter encounter, Institution company) {
        if (encounter == null || company == null) {
            return 0.0;
        }
        String jpql = "select b.id from Bill b "
                + " where b.retired = false "
                + " and b.cancelled = false "
                + " and b.billTypeAtomic = :bta "
                + " and b.patientEncounter = :pe "
                + " and b.creditCompany = :cc ";
        Map<String, Object> params = new HashMap<>();
        params.put("bta", BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);
        params.put("pe", encounter);
        params.put("cc", company);
        List<Long> ids = getBillFacade().findLongList(jpql, params);
        return creditBean.getSettledAmountOnCommitments(ids, CountedServiceType.CREDIT_SETTLE_BY_COMPANY);
    }

    /**
     * Ids of the non-cancelled, non-retired company commitment bills of the
     * same credit company in the same admission as {@code commitment}
     * (itself included), across every final bill version (#26163).
     */
    public List<Long> fetchCommitmentIdsOfSameCompany(Bill commitment) {
        List<Long> ids = new ArrayList<>();
        if (commitment == null || commitment.getId() == null) {
            return ids;
        }
        ids.add(commitment.getId());
        if (commitment.getCreditCompany() == null || commitment.getPatientEncounter() == null) {
            return ids;
        }
        String jpql = "select b.id from Bill b "
                + " where b.retired = false "
                + " and b.cancelled = false "
                + " and b.billTypeAtomic = :bta "
                + " and b.patientEncounter = :pe "
                + " and b.creditCompany = :cc ";
        Map<String, Object> params = new HashMap<>();
        params.put("bta", BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);
        params.put("pe", commitment.getPatientEncounter());
        params.put("cc", commitment.getCreditCompany());
        List<Long> found = getBillFacade().findLongList(jpql, params);
        if (found != null) {
            for (Long id : found) {
                if (id != null && !ids.contains(id)) {
                    ids.add(id);
                }
            }
        }
        return ids;
    }

    /**
     * The part of {@link #getPaidValue} paid with the Credit method (old flows
     * recorded company money that way). Signed like getPaidValue.
     */
    public double getPaidByCreditMethodValue(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(b.netTotal) FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billType=:btp "
                + " and b.paymentMethod=:pm "
                + " and b.patientEncounter=:pe ";
        hm.put("btp", BillType.InwardPaymentBill);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("pe", patientEncounter);
        return getBillFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    /**
     * What credit companies paid against the admission, net of cancelled
     * receipts (#26152). The receipt bills carry the admission on their items,
     * not on the bill. Same coverage as the sum the APIs and the discharge
     * book used before: every non-retired item of a CashRecieveBill bill
     * (receipts and their cancellations, whatever their billTypeAtomic, so
     * older receipts with no atomic type are in) for the admission. Receipt
     * items count positive and the items of the cancellation bill carry the
     * negative of them, so the sum is net, and the receipt bill's own cancelled
     * flag is deliberately not filtered. Only inpatient receipts have an
     * admission on their items, so OPD and pharmacy receipts are not in it.
     */
    public double getCreditCompanyReceiptsNet(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT sum(bi.netValue) FROM BillItem bi "
                + " WHERE bi.retired=false "
                + " and bi.bill.retired=false "
                + " and bi.bill.billType=:bty "
                + " and bi.patientEncounter=:pe ";
        hm.put("bty", BillType.CashRecieveBill);
        hm.put("pe", patientEncounter);
        return getBillItemFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    /**
     * The part of the Post Final Bill Payments (payments, and their
     * cancellations and refunds as negative rows) that the final bill's
     * paidAmount carries (#26125). An unapproved final bill is live, so it
     * carries all of them. An approved final bill is frozen (#23848), so it
     * carries only the rows created up to its approval time. Deliberately
     * unfiltered by cancelled, as the cancellation is its own negative row.
     */
    public double getPostFinalPaymentTotalIncludedIn(Bill finalBill) {
        if (finalBill == null || finalBill.getPatientEncounter() == null) {
            return 0.0;
        }
        HashMap hm = new HashMap();
        String sql = "SELECT sum(b.netTotal) FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billType=:btp "
                + " and b.patientEncounter=:pe ";
        hm.put("btp", BillType.PostFinalBillInwardPayment);
        hm.put("pe", finalBill.getPatientEncounter());
        if (finalBill.getApproveAt() != null) {
            sql += " and b.createdAt<=:approveAt ";
            hm.put("approveAt", finalBill.getApproveAt());
        }
        return getBillFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    /**
     * What the admission had paid before {@code before}, leaving out the post
     * final payments (#26152): the inward payment bills (signed) plus the credit
     * company receipts net of their cancels, each created strictly before that
     * time. Same rules as {@link #recountFinalBillPaid}, scoped in time, so a
     * reprinted post final receipt does not change when a later receipt arrives.
     */
    public double getPaidExcludingPostFinalBefore(PatientEncounter patientEncounter, Date before) {
        if (patientEncounter == null || before == null) {
            return 0.0;
        }
        HashMap hm = new HashMap();
        String sql = "SELECT sum(b.netTotal) FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billType=:btp "
                + " and b.patientEncounter=:pe "
                + " and b.createdAt<:before ";
        hm.put("btp", BillType.InwardPaymentBill);
        hm.put("pe", patientEncounter);
        hm.put("before", before);
        double payments = getBillFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);

        HashMap hm2 = new HashMap();
        String sql2 = "SELECT sum(bi.netValue) FROM BillItem bi "
                + " WHERE bi.retired=false "
                + " and bi.bill.retired=false "
                + " and bi.bill.billType=:bty "
                + " and bi.patientEncounter=:pe "
                + " and bi.bill.createdAt<:before ";
        hm2.put("bty", BillType.CashRecieveBill);
        hm2.put("pe", patientEncounter);
        hm2.put("before", before);
        double receipts = getBillItemFacade().findDoubleByJpql(sql2, hm2, TemporalType.TIMESTAMP);
        return payments + receipts;
    }

    public double getPaidValue(PatientEncounter patientEncounter) {

        HashMap hm = new HashMap();
        String sql = "SELECT  sum(b.netTotal) FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billType=:btp "
                + " and b.patientEncounter=:pe ";
        hm.put("btp", BillType.InwardPaymentBill);
        hm.put("pe", patientEncounter);
       
        double dbl = getBillFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);

        return dbl;

    }

    public double getPaidByPatientValue(PatientEncounter patientEncounter) {

        HashMap hm = new HashMap();
        String sql = "SELECT  sum(b.netTotal) FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billType=:btp "
                + " and b.paymentMethod !=:pm "
                + " and b.patientEncounter=:pe ";
        hm.put("btp", BillType.InwardPaymentBill);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("pe", patientEncounter);

        double dbl = getBillFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);

        return dbl;

    }

    public double getPaidByCompanyValue(PatientEncounter patientEncounter) {

        HashMap hm = new HashMap();
        String sql = "SELECT  sum(b.netTotal) FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billTypeAtomic in :bts "
                + " and b.patientEncounter=:pe ";
        List<BillTypeAtomic> bts = new ArrayList<>();
        bts.add(BillTypeAtomic.INPATIENT_CREDIT_COMPANY_PAYMENT_RECEIVED);
        hm.put("bts", bts);
        hm.put("pe", patientEncounter);

        double dbl = getBillFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);

        return dbl;

    }

    public void updateCreditDetail(PatientEncounter patientEncounter, double netTotal) {
        if (patientEncounter == null) {
            return;
        }

        // When the final bill split the due between credit companies and the
        // patient, the companies' share is exactly what was committed to them at
        // settlement. Taking it from the net total instead would record the
        // patient's co-payment as company-covered, so the patient's due would
        // read as zero everywhere creditUsedAmount is used.
        Bill finalBill = patientEncounter.getFinalBill();
        if (finalBill != null && finalBill.getId() != null) {
            String jpql = " from Bill b where b.retired=false "
                    + " and (b.cancelled=false or b.cancelled is null) "
                    + " and b.billTypeAtomic=:bta "
                    + " and b.referenceBill=:fb ";
            HashMap<String, Object> params = new HashMap<>();
            params.put("bta", BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);
            params.put("fb", finalBill);
            long commitmentCount = getBillFacade().findLongByJpql("select count(b)" + jpql, params);
            if (commitmentCount > 0) {
                double committed = getBillFacade().findDoubleByJpql("select sum(b.netTotal)" + jpql, params);
                patientEncounter.setCreditUsedAmount(committed);
                patientEncounterFacade.edit(patientEncounter);
                return;
            }
        }

        if (patientEncounter.getCreditLimit() == 0) {
            patientEncounter.setCreditUsedAmount(netTotal);
            patientEncounterFacade.edit(patientEncounter);
            return;
        }

        if (patientEncounter.getCreditLimit() <= netTotal) {
            patientEncounter.setCreditUsedAmount(patientEncounter.getCreditLimit());
        } else {
            patientEncounter.setCreditUsedAmount(netTotal);
        }

        patientEncounterFacade.edit(patientEncounter);
    }

    public PatientRoom savePatientRoom(PatientRoom patientRoom, PatientRoom previousRoom, RoomFacilityCharge newRoomFacilityCharge, PatientEncounter patientEncounter, Date admittedAt, WebUser webUser) {
//     patientRoom.setCurrentLinenCharge(patientRoom.getRoomFacilityCharge().getLinenCharge());
        if (patientRoom == null) {
            return null;
        }

        if (sessionController.getApplicationPreference().isInwardMoChargeCalculateInitialTime()) {
            patientRoom.setCurrentMoChargeForAfterDuration(newRoomFacilityCharge.getMoChargeForAfterDuration());
        }

        if (newRoomFacilityCharge.getMaintananceCharge() != null) {
            patientRoom.setCurrentMaintananceCharge(newRoomFacilityCharge.getMaintananceCharge());
        }
        if (newRoomFacilityCharge.getMoCharge() != null) {
            patientRoom.setCurrentMoCharge(newRoomFacilityCharge.getMoCharge());
        }
        if (newRoomFacilityCharge.getNursingCharge() != null) {
            patientRoom.setCurrentNursingCharge(newRoomFacilityCharge.getNursingCharge());
        }
        if (newRoomFacilityCharge.getRoomCharge() != null) {
            patientRoom.setCurrentRoomCharge(newRoomFacilityCharge.getRoomCharge());
        }
        if (newRoomFacilityCharge.getLinenCharge() != null) {
            patientRoom.setCurrentLinenCharge(newRoomFacilityCharge.getLinenCharge());
        }
        patientRoom.setCurrentMedicalCareCharge(newRoomFacilityCharge.getMedicalCareCharge());
        patientRoom.setCurrentAdministrationCharge(newRoomFacilityCharge.getAdminstrationCharge());

        patientRoom.setPreviousRoom(previousRoom);
        patientRoom.setCreatedAt(Calendar.getInstance().getTime());
        patientRoom.setCreater(webUser);
        patientRoom.setAdmittedAt(admittedAt);
        patientRoom.setAddmittedBy(webUser);
        patientRoom.setPatientEncounter(patientEncounter);
        patientRoom.setRoomFacilityCharge(newRoomFacilityCharge);

//        if (patientEncounter.getAdmissionType().isRoomChargesAllowed() == false) {
//            patientRoom.setDischarged(true);
//        }
        if (patientRoom.getId() == null || patientRoom.getId() == 0) {
            getPatientRoomFacade().create(patientRoom);
        } else {
            getPatientRoomFacade().edit(patientRoom);
        }
        snapshotTimedItems(patientRoom, newRoomFacilityCharge);

        return patientRoom;
    }

    /**
     * Same as the 6-arg {@link #savePatientRoom(PatientRoom, PatientRoom, RoomFacilityCharge, PatientEncounter, Date, WebUser)}
     * but additionally sets {@code PatientRoom.admitted}, for callers (e.g. the "simultaneous"
     * admit-and-room-assign flow) that must mark the room as occupied immediately rather than
     * leaving it pending a separate handover/accept step.
     */
    public PatientRoom savePatientRoom(PatientRoom patientRoom, PatientRoom previousRoom, RoomFacilityCharge newRoomFacilityCharge, PatientEncounter patientEncounter, Date admittedAt, WebUser webUser, boolean admitted) {
        if (patientRoom != null) {
            patientRoom.setAdmitted(admitted);
        }
        return savePatientRoom(patientRoom, previousRoom, newRoomFacilityCharge, patientEncounter, admittedAt, webUser);
    }

    public PatientRoom admitPatientRoom(PatientRoom patientRoom, RoomFacilityCharge newRoomFacilityCharge, Date admittedAt, WebUser webUser) {
//     patientRoom.setCurrentLinenCharge(patientRoom.getRoomFacilityCharge().getLinenCharge());
        if (patientRoom == null) {
            return null;
        }

        if (newRoomFacilityCharge == null) {
            return null;
        }

        if (sessionController.getApplicationPreference().isInwardMoChargeCalculateInitialTime()) {
            patientRoom.setCurrentMoChargeForAfterDuration(newRoomFacilityCharge.getMoChargeForAfterDuration());
        }

        if (newRoomFacilityCharge.getMaintananceCharge() != null) {
            patientRoom.setCurrentMaintananceCharge(newRoomFacilityCharge.getMaintananceCharge());
        }
        if (newRoomFacilityCharge.getMoCharge() != null) {
            patientRoom.setCurrentMoCharge(newRoomFacilityCharge.getMoCharge());
        }
        if (newRoomFacilityCharge.getNursingCharge() != null) {
            patientRoom.setCurrentNursingCharge(newRoomFacilityCharge.getNursingCharge());
        }
        if (newRoomFacilityCharge.getRoomCharge() != null) {
            patientRoom.setCurrentRoomCharge(newRoomFacilityCharge.getRoomCharge());
        }
        if (newRoomFacilityCharge.getLinenCharge() != null) {
            patientRoom.setCurrentLinenCharge(newRoomFacilityCharge.getLinenCharge());
        }
        patientRoom.setCurrentMedicalCareCharge(newRoomFacilityCharge.getMedicalCareCharge());
        patientRoom.setCurrentAdministrationCharge(newRoomFacilityCharge.getAdminstrationCharge());

        patientRoom.setAdmitted(true);
        patientRoom.setAdmittedAt(admittedAt);
        patientRoom.setAddmittedBy(webUser);
        patientRoom.setRoomFacilityCharge(newRoomFacilityCharge);

        if (patientRoom.getId() == null || patientRoom.getId() == 0) {
            getPatientRoomFacade().create(patientRoom);
        } else {
            getPatientRoomFacade().edit(patientRoom);
        }
        snapshotTimedItems(patientRoom, newRoomFacilityCharge);

        return patientRoom;
    }

    public PatientRoom savePatientRoom(PatientRoom patientRoom, PatientEncounter patientEncounter, WebUser webUser) {
        if (patientRoom == null) {
            return null;
        }

        if (patientEncounter == null) {
            return null;
        }

        patientRoom.setCreatedAt(new Date());
        patientRoom.setCreater(webUser);
        patientRoom.setAdmitted(false);
        patientRoom.setPatientEncounter(patientEncounter);

        if (patientRoom.getId() == null || patientRoom.getId() == 0) {
            getPatientRoomFacade().create(patientRoom);
        } else {
            getPatientRoomFacade().edit(patientRoom);
        }
        return patientRoom;
    }

    public PatientRoom savePatientRoom(PatientRoom patientRoom, RoomFacilityCharge newRoomFacilityCharge, PatientEncounter patientEncounter, Date admittedAt, WebUser webUser) {

//     patientRoom.setCurrentLinenCharge(patientRoom.getRoomFacilityCharge().getLinenCharge());
        if (patientRoom == null) {
            return null;
        }
        if (newRoomFacilityCharge == null) {
            return null;
        }

        patientRoom.setCurrentMaintananceCharge(newRoomFacilityCharge.getMaintananceCharge());
        patientRoom.setCurrentMoCharge(newRoomFacilityCharge.getMoCharge());

        if (sessionController.getApplicationPreference().isInwardMoChargeCalculateInitialTime()) {
            patientRoom.setCurrentMoChargeForAfterDuration(newRoomFacilityCharge.getMoChargeForAfterDuration());
        }

        patientRoom.setCurrentNursingCharge(newRoomFacilityCharge.getNursingCharge());
        patientRoom.setCurrentRoomCharge(newRoomFacilityCharge.getRoomCharge());
        patientRoom.setCurrentLinenCharge(newRoomFacilityCharge.getLinenCharge());
        patientRoom.setCurrentMedicalCareCharge(newRoomFacilityCharge.getMedicalCareCharge());
        patientRoom.setCurrentAdministrationCharge(newRoomFacilityCharge.getAdminstrationCharge());

        patientRoom.setCreatedAt(Calendar.getInstance().getTime());
        patientRoom.setCreater(webUser);
        patientRoom.setAdmittedAt(admittedAt);
        patientRoom.setAddmittedBy(webUser);
        patientRoom.setPatientEncounter(patientEncounter);
        patientRoom.setRoomFacilityCharge(newRoomFacilityCharge);

//        if (patientEncounter.getAdmissionType().isRoomChargesAllowed() == false) {
//            patientRoom.setDischarged(true);
//        }
        if (patientRoom.getId() == null || patientRoom.getId() == 0) {
            getPatientRoomFacade().create(patientRoom);
        } else {
            getPatientRoomFacade().edit(patientRoom);
        }
        snapshotTimedItems(patientRoom, newRoomFacilityCharge);

        return patientRoom;
    }

    public void snapshotTimedItems(PatientRoom patientRoom, RoomFacilityCharge rfc) {
        if (patientRoom == null || rfc == null) {
            return;
        }
        String jpql = "SELECT r FROM RoomFacilityTimedItem r WHERE r.roomFacilityCharge = :rfc AND r.retired = false";
        HashMap<String, Object> params = new HashMap<>();
        params.put("rfc", rfc);
        List<RoomFacilityTimedItem> links = roomFacilityTimedItemFacade.findByJpql(jpql, params);
        if (links == null || links.isEmpty()) {
            return;
        }
        for (RoomFacilityTimedItem link : links) {
            if (link.getTimedItem() == null) {
                continue;
            }
            HashMap<String, Object> existsParams = new HashMap<>();
            existsParams.put("pr", patientRoom);
            existsParams.put("ti", link.getTimedItem());
            PatientRoomTimedItemCharge existing = patientRoomTimedItemChargeFacade.findFirstByJpql(
                    "SELECT t FROM PatientRoomTimedItemCharge t WHERE t.patientRoom = :pr AND t.timedItem = :ti",
                    existsParams);
            if (existing != null) {
                continue;
            }
            PatientRoomTimedItemCharge snapshot = new PatientRoomTimedItemCharge();
            snapshot.setPatientRoom(patientRoom);
            snapshot.setTimedItem(link.getTimedItem());
            patientRoomTimedItemChargeFacade.create(snapshot);
        }
    }

    public List<PatientRoomTimedItemCharge> fetchTimedItemCharges(PatientRoom patientRoom) {
        if (patientRoom == null || patientRoom.getId() == null) {
            return new ArrayList<>();
        }
        String jpql = "SELECT t FROM PatientRoomTimedItemCharge t WHERE t.patientRoom = :pr";
        HashMap<String, Object> params = new HashMap<>();
        params.put("pr", patientRoom);
        List result = patientRoomTimedItemChargeFacade.findByJpql(jpql, params);
        return result != null ? result : new ArrayList<>();
    }

    public Map<InwardChargeType, Double> getTimedItemChargeSumsBulk(PatientEncounter patientEncounter, List<PatientEncounter> cpts) {
        Map<InwardChargeType, Double> result = new EnumMap<>(InwardChargeType.class);
        List<PatientEncounter> pts = new ArrayList<>();
        pts.add(patientEncounter);
        if (cpts != null && !cpts.isEmpty()) {
            pts.addAll(cpts);
        }
        String jpql = "SELECT t.timedItem.inwardChargeType, SUM(t.calculatedCharge - t.discountCharge)"
                + " FROM PatientRoomTimedItemCharge t"
                + " WHERE t.patientRoom.retired = false"
                + " AND t.patientRoom.patientEncounter IN :pe"
                + " GROUP BY t.timedItem.inwardChargeType";
        HashMap<String, Object> params = new HashMap<>();
        params.put("pe", pts);
        List<Object> rows = patientRoomTimedItemChargeFacade.findObjectByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (rows != null) {
            for (Object row : rows) {
                if (row instanceof Object[]) {
                    Object[] arr = (Object[]) row;
                    if (arr[0] instanceof InwardChargeType && arr[1] instanceof Number) {
                        InwardChargeType ict = (InwardChargeType) arr[0];
                        double val = ((Number) arr[1]).doubleValue();
                        result.merge(ict, val, Double::sum);
                    }
                }
            }
        }
        return result;
    }

    // Add business logic below. (Right-click in editor and choose
    // "Insert Code > Add Business Method")
    public PatientRoomFacade getPatientRoomFacade() {
        return patientRoomFacade;
    }

    public void setPatientRoomFacade(PatientRoomFacade patientRoomFacade) {
        this.patientRoomFacade = patientRoomFacade;
    }

    public RoomFacade getRoomFacade() {
        return roomFacade;
    }

    public void setRoomFacade(RoomFacade roomFacade) {
        this.roomFacade = roomFacade;
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public FeeFacade getFeeFacade() {
        return feeFacade;
    }

    public void setFeeFacade(FeeFacade feeFacade) {
        this.feeFacade = feeFacade;
    }

    public DepartmentFacade getDepartmentFacade() {
        return departmentFacade;
    }

    public void setDepartmentFacade(DepartmentFacade departmentFacade) {
        this.departmentFacade = departmentFacade;
    }

    public ItemFacade getItemFacade() {
        return itemFacade;
    }

    public void setItemFacade(ItemFacade itemFacade) {
        this.itemFacade = itemFacade;
    }

    public BillItemFacade getBillItemFacade() {
        return billItemFacade;
    }

    public void setBillItemFacade(BillItemFacade billItemFacade) {
        this.billItemFacade = billItemFacade;
    }

    public InwardReportControllerBht getInwardReportControllerBht() {
        return inwardReportControllerBht;
    }

    public void setInwardReportControllerBht(InwardReportControllerBht inwardReportControllerBht) {
        this.inwardReportControllerBht = inwardReportControllerBht;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public List<PatientRoom> getPatientRooms(PatientEncounter patientEncounter) {
        HashMap hm = new HashMap();
        String sql = "SELECT pr FROM PatientRoom pr where pr.retired=false"
                + " and pr.patientEncounter=:pe order by pr.createdAt";
        hm.put("pe", patientEncounter);
        List<PatientRoom> tmp = getPatientRoomFacade().findByJpql(sql, hm);

        if (tmp == null) {
            tmp = new ArrayList<>();
        }

        return tmp;
    }

    public String getBhtText(AdmissionType admissionType) {
        boolean institutionBasedBht = configOptionApplicationController
                .getBooleanValueByKey("Generate Separate BHT Number Series for Each Institution");
        Institution currentInstitution = getSessionController().getInstitution();

        AdmissionNumber an = billNumberGenerator.fetchNextAdmissionNumber(
                admissionType, currentInstitution, institutionBasedBht);

        Long temp = an.getLastAdmissionNumber();
        lastGeneratedBhtLong = temp;

        return formatBhtText(admissionType, temp, institutionBasedBht, currentInstitution);
    }

    public String getBhtTextPreview(AdmissionType admissionType) {
        boolean institutionBasedBht = configOptionApplicationController
                .getBooleanValueByKey("Generate Separate BHT Number Series for Each Institution");
        Institution currentInstitution = getSessionController().getInstitution();

        Long temp = billNumberGenerator.peekNextAdmissionNumber(
                admissionType, currentInstitution, institutionBasedBht);

        return formatBhtText(admissionType, temp, institutionBasedBht, currentInstitution);
    }

    private String formatBhtText(AdmissionType admissionType, Long temp, boolean institutionBasedBht, Institution currentInstitution) {
        String bhtText;

        // Zero-pad the running number (0 = no padding, the old behaviour).
        Integer minDigits = configOptionApplicationController
                .getIntegerValueByKey("BHT Number Minimum Digits", 0);
        // Bounded (0..12) so a bad setting cannot overflow the bhtNo column; padded as
        // plain ASCII so the digits never depend on the server locale.
        int width = minDigits == null ? 0 : Math.max(0, Math.min(12, minDigits));
        StringBuilder number = new StringBuilder(Long.toString(temp));
        while (number.length() < width) {
            number.insert(0, '0');
        }

        if (configOptionApplicationController.getBooleanValueByKey("BHT Number Shows Only Year And Number", false)) {
            // YYYY/NNNN: no admission type code, no "BHT". The institution code
            // is still added below when each institution has its own series.
            bhtText = Calendar.getInstance().get(Calendar.YEAR) + "/" + number;
        } else {
            if (getSessionController().getApplicationPreference().isBhtNumberWithOutAdmissionType()) {
                bhtText = "BHT";
            } else {
                bhtText = admissionType.getCode().trim();
            }

            if (billNumberGenerator.isYearInBhtText()) {
                Calendar c = Calendar.getInstance();
                bhtText = bhtText + "/" + c.get(Calendar.YEAR);
            }

            bhtText += "/" + number;
        }

        if (institutionBasedBht && currentInstitution != null
                && currentInstitution.getInstitutionCode() != null
                && !currentInstitution.getInstitutionCode().trim().isEmpty()) {
            bhtText = currentInstitution.getInstitutionCode().trim() + "/" + bhtText;
        }

        return bhtText;
    }

    public Fee createAdditionalFee() {
        String sql = "Select f from Fee f where f.retired=false and f.feeType=:nm";
        HashMap hm = new HashMap();
        hm.put("nm", FeeType.Additional);
        List<Fee> fee = getFeeFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);
        Fee additional;

        if (fee.isEmpty()) {
            additional = new Fee();
            additional.setName("Additional");
            additional.setFeeType(FeeType.Additional);
            additional.setCreatedAt(new Date());
            if (additional.getId() == null) {
                getFeeFacade().create(additional);
            }
            return additional;
        } else {
            return fee.get(0);
        }
    }

    public void setBillFeeMargin(BillFee billFee, Item item, PriceMatrix priceMatrix) {
        double margin = 0;

        if (billFee == null || item.isMarginNotAllowed()
                || billFee.getFee() == null
                || Boolean.FALSE.equals(billFee.getFee().getMarginAllowed())) {
            // Fix C: clear stale discount and recompute net so calTotals() sees correct feeValue
            if (billFee != null) {
                billFee.setFeeDiscount(0.0);
                billFee.setFeeUnitDiscount(0.0);
                double gross = billFee.getFeeGrossValue() != null ? billFee.getFeeGrossValue() : 0.0;
                billFee.setFeeValue(gross);
            }
            return;
        }

        if (billFee.getFee().getFeeType() != FeeType.Staff && priceMatrix != null) {
            margin = (billFee.getFeeGrossValue() * priceMatrix.getMargin()) / 100;
            billFee.setFeeMargin(margin);
            billFeeFacade.edit(billFee);
        }

        // Fix A: reset discount before recalculating so stale values don't survive
        billFee.setFeeDiscount(0.0);
        billFee.setFeeUnitDiscount(0.0);

        double net = (billFee.getFeeGrossValue() + margin) - billFee.getFeeDiscount();

        billFee.setFeeValue(net);
    }

    /**
     * The admission type in force on the date the fee's bill was created, so a
     * fee on a bill made before an admission type change is still priced with
     * the old type (#25814). A fee on a bill not yet dated is priced now, with
     * the current type; with no history that is always the current type.
     */
    private com.divudi.core.entity.inward.AdmissionType admissionTypeForFee(PatientEncounter patientEncounter, BillFee billFee) {
        Date billDate = (billFee != null && billFee.getBillItem() != null && billFee.getBillItem().getBill() != null)
                ? billFee.getBillItem().getBill().getCreatedAt() : null;
        return admissionTypeAtDate(patientEncounter, billDate);
    }

    public com.divudi.core.entity.inward.AdmissionType admissionTypeAtDate(PatientEncounter patientEncounter, Date date) {
        if (patientEncounter == null) {
            return null;
        }
        if (date == null) {
            return patientEncounter.getAdmissionType();
        }
        return admissionTypeHistoryService.typeAt(patientEncounter, date);
    }

    public void setBillFeeMargin(BillFee billFee, Item item, PriceMatrix priceMatrix, PatientEncounter patientEncounter) {
        if (billFee == null || item == null || billFee.getFee() == null) {
            return;
        }
        setBillFeeMargin(billFee, item, priceMatrix, patientEncounter,
                admissionTypeForFee(patientEncounter, billFee), null, true);
    }

    /**
     * As the four-argument form, for a caller that already knows the admission
     * type in force on the fee's bill date and wants the lookups of one run
     * remembered (#17562).
     *
     * @param typeAtBill the admission type to price the fee with
     * @param cache values shared by the fees of one run, or null for none
     * @param writeFee true to save the fee after the margin is set (the fee is
     * already saved); false when the caller saves it later, so a fee that has
     * no row yet is not merged into a second copy
     */
    public void setBillFeeMargin(BillFee billFee, Item item, PriceMatrix priceMatrix, PatientEncounter patientEncounter,
            com.divudi.core.entity.inward.AdmissionType typeAtBill, DiscountRunCache cache, boolean writeFee) {
        if (billFee == null || item == null || billFee.getFee() == null) {
            return;
        }

        double qty = (billFee.getBillItem() != null && billFee.getBillItem().getQty() != null && billFee.getBillItem().getQty() > 0)
                ? billFee.getBillItem().getQty() : 1.0;
        double unitGross = (billFee.getFeeUnitGrossValue() != null)
                ? billFee.getFeeUnitGrossValue()
                : (billFee.getFeeGrossValue() != null ? billFee.getFeeGrossValue() / qty : 0.0);

        // Margin and discount are independent — a fee that disallows margin can still receive a discount.
        boolean marginEligible = !item.isMarginNotAllowed()
                && !Boolean.FALSE.equals(billFee.getFee().getMarginAllowed())
                && billFee.getFee().getFeeType() != FeeType.Staff
                && patientEncounter != null
                && typeAtBill != null
                && typeAtBill.isAllowToCalculateMargin();

        double unitMargin = 0;
        if (marginEligible) {
            // Try CC-specific priceMatrix first; fall back to the caller-provided one.
            PriceMatrix effectivePriceMatrix = priceMatrix;
            com.divudi.core.entity.Institution cc = cache != null
                    ? cache.creditCompany(() -> resolveSingleCreditCompany(patientEncounter))
                    : resolveSingleCreditCompany(patientEncounter);
            if (cc != null && billFee.getBillItem() != null) {
                BillItem bi = billFee.getBillItem();
                double svcValue = bi.getRate() != 0.0 ? Math.abs(bi.getRate()) : unitGross;
                Department dept = resolveFeeDepartment(patientEncounter);
                com.divudi.core.entity.inward.RoomCategory roomCategory = resolveCurrentRoomCategory(patientEncounter);
                PriceMatrix ccMatrix;
                if (cache == null) {
                    ccMatrix = priceMatrixController.fetchInwardMargin(bi, svcValue, dept,
                            patientEncounter.getPaymentMethod(), cc, typeAtBill, roomCategory);
                } else {
                    final double value = svcValue;
                    ccMatrix = cache.matrix(
                            marginMatrixKey(priceMatrixController.resolveInwardMatrixCategory(bi.getItem(), dept),
                                    value, dept, patientEncounter.getPaymentMethod(), cc, typeAtBill, roomCategory),
                            () -> priceMatrixController.fetchInwardMargin(bi, value, dept,
                                    patientEncounter.getPaymentMethod(), cc, typeAtBill, roomCategory));
                }
                if (ccMatrix != null) {
                    effectivePriceMatrix = ccMatrix;
                }
            }
            if (effectivePriceMatrix != null) {
                unitMargin = (unitGross * effectivePriceMatrix.getMargin()) / 100;
                billFee.setFeeUnitMargin(unitMargin);
                billFee.setFeeMargin(unitMargin * qty);
                if (writeFee) {
                    billFeeFacade.edit(billFee);
                }
            }
        }

        // Reset discount fields before applying so stale values don't survive.
        billFee.setFeeUnitDiscount(0.0);
        billFee.setFeeDiscount(0.0);

        // Apply discount (has its own eligibility guards inside).
        if (patientEncounter != null && typeAtBill != null) {
            applyInwardDiscountToBillFee(billFee, item, patientEncounter, typeAtBill, cache);
        } else {
            billFee.setFeeUnitValue(unitGross);
            billFee.setFeeValue(unitGross * qty);
            return;
        }

        double unitDiscount = (billFee.getFeeUnitDiscount() != null) ? billFee.getFeeUnitDiscount() : 0.0;
        double unitNet = (unitGross + unitMargin) - unitDiscount;
        billFee.setFeeUnitValue(unitNet);
        billFee.setFeeValue(unitNet * qty);
    }

    private com.divudi.core.entity.Institution resolveSingleCreditCompany(PatientEncounter encounter) {
        if (encounter == null) {
            return null;
        }
        String jpql = "select e from EncounterCreditCompany e where e.retired = false and e.patientEncounter = :enc";
        java.util.HashMap<String, Object> hm = new java.util.HashMap<>();
        hm.put("enc", encounter);
        List<com.divudi.core.entity.EncounterCreditCompany> list = encounterCreditCompanyFacade.findByJpql(jpql, hm, 2);
        if (list != null && list.size() == 1) {
            return list.get(0).getInstitution();
        }
        return null;
    }

    /**
     * Room category of the encounter's current room, or null when the patient is
     * not in a room (or the room has no facility charge / category). Drives the
     * room-category dimension of the inward margin matrix (issue #21977); null
     * means "wildcard row only", preserving legacy behaviour.
     */
    private com.divudi.core.entity.inward.RoomCategory resolveCurrentRoomCategory(PatientEncounter encounter) {
        if (encounter == null
                || encounter.getCurrentPatientRoom() == null
                || encounter.getCurrentPatientRoom().getRoomFacilityCharge() == null) {
            return null;
        }
        return encounter.getCurrentPatientRoom().getRoomFacilityCharge().getRoomCategory();
    }

    /**
     * The department the inward margin matrix is looked up against, mirroring
     * {@code BillBhtController.feeDepartment(PatientEncounter)}: the current
     * room's facility-charge department when the patient is in a room,
     * otherwise the encounter's own department. The credit-company-specific
     * override in {@link #setBillFeeMargin} must use this same ward
     * department as the base lookup — using the item's or bill's department
     * instead meant a per-ward CC-specific row was never found (issue #24155).
     */
    private Department resolveFeeDepartment(PatientEncounter encounter) {
        if (encounter == null) {
            return null;
        }
        if (encounter.getCurrentPatientRoom() != null
                && encounter.getCurrentPatientRoom().getRoomFacilityCharge() != null) {
            return encounter.getCurrentPatientRoom().getRoomFacilityCharge().getDepartment();
        }
        return encounter.getDepartment();
    }

    /**
     * Apply the Inward Discount Matrix discount to a BillFee.
     *
     * Runs on hospital-portion fees only (skips Staff fees). Skipped when the
     * item does not allow discount or the fee does not allow discount.
     * The discount scheme is taken from the admission/encounter itself
     * (set at admission time). BHT type is the encounter's paymentMethod.
     * When exactly one credit company is on the encounter, a credit-company-
     * specific matrix row is tried first before falling back to generic rows.
     * When no matrix row matches the discount is 0, so existing behaviour is
     * preserved for sites that have not configured the matrix.
     */
    public void applyInwardDiscountToBillFee(BillFee billFee, Item item, PatientEncounter patientEncounter) {
        if (billFee == null || item == null || patientEncounter == null) {
            return;
        }
        applyInwardDiscountToBillFee(billFee, item, patientEncounter, admissionTypeForFee(patientEncounter, billFee));
    }

    /**
     * Same as the three-argument form, with the admission type to look up the
     * discount under (the type in force on the fee's bill date, #25814).
     */
    public void applyInwardDiscountToBillFee(BillFee billFee, Item item, PatientEncounter patientEncounter,
            com.divudi.core.entity.inward.AdmissionType admissionTypeAtBill) {
        applyInwardDiscountToBillFee(billFee, item, patientEncounter, admissionTypeAtBill, null);
    }

    /**
     * Values shared by every fee of one discount run (#17562): the encounter's
     * single credit company (read once) and the discount percents already looked
     * up, keyed by everything the lookup depends on. It lives only for one run,
     * so a change in the matrix is seen on the next run.
     */
    public static class DiscountRunCache {

        private boolean creditCompanyRead;
        private com.divudi.core.entity.Institution creditCompany;
        private final Map<List<Object>, Double> percents = new HashMap<>();
        private final Map<List<Object>, PriceMatrix> matrices = new HashMap<>();

        /** The encounter's single credit company; read once per run. */
        public com.divudi.core.entity.Institution creditCompany(java.util.function.Supplier<com.divudi.core.entity.Institution> loader) {
            if (!creditCompanyRead) {
                creditCompany = loader.get();
                creditCompanyRead = true;
            }
            return creditCompany;
        }

        /**
         * The margin row for a key; a lookup that found no row is remembered too.
         * A null key (a part not saved yet) always loads.
         */
        public PriceMatrix matrix(List<Object> key, java.util.function.Supplier<PriceMatrix> loader) {
            if (key == null) {
                return loader.get();
            }
            if (matrices.containsKey(key)) {
                return matrices.get(key);
            }
            PriceMatrix loaded = loader.get();
            matrices.put(key, loaded);
            return loaded;
        }

        public Double percent(List<Object> key, java.util.function.DoubleSupplier loader) {
            if (key == null) {
                return loader.getAsDouble();
            }
            Double known = percents.get(key);
            if (known == null) {
                known = loader.getAsDouble();
                percents.put(key, known);
            }
            return known;
        }

        int size() {
            return percents.size();
        }
    }

    /**
     * Memo key for one percent lookup. Null when a part is not saved yet (no id),
     * so two different unsaved rows are never mistaken for one.
     */
    public static List<Object> discountPercentKey(Object bhtType, Object scheme, Object admissionType,
            Object department, Object item, Object creditCompany) {
        Object[] parts = {bhtType, scheme, admissionType, department, item, creditCompany};
        List<Object> key = new ArrayList<>(parts.length);
        for (Object part : parts) {
            Object id = null;
            if (part instanceof com.divudi.core.entity.Item) {
                id = ((com.divudi.core.entity.Item) part).getId();
            } else if (part instanceof Department) {
                id = ((Department) part).getId();
            } else if (part instanceof com.divudi.core.entity.Institution) {
                id = ((com.divudi.core.entity.Institution) part).getId();
            } else if (part instanceof com.divudi.core.entity.inward.AdmissionType) {
                id = ((com.divudi.core.entity.inward.AdmissionType) part).getId();
            } else if (part instanceof com.divudi.core.entity.PaymentScheme) {
                id = ((com.divudi.core.entity.PaymentScheme) part).getId();
            } else {
                key.add(part);
                continue;
            }
            if (id == null) {
                if (part != null) {
                    return null;
                }
                key.add(null);
            } else {
                key.add(part.getClass().getName() + "#" + id);
            }
        }
        return key;
    }

    /**
     * Memo key for one margin lookup: everything the lookup depends on. The item
     * only matters through its matrix category, so two items of one category
     * with the same value share a key. Null when a part is not saved yet.
     */
    public static List<Object> marginMatrixKey(com.divudi.core.entity.Category category, double serviceValue,
            Department department, Object paymentMethod, com.divudi.core.entity.Institution creditCompany,
            com.divudi.core.entity.inward.AdmissionType admissionType, com.divudi.core.entity.inward.RoomCategory roomCategory) {
        Object[] ids = {
            category == null ? null : category.getId(),
            department == null ? null : department.getId(),
            creditCompany == null ? null : creditCompany.getId(),
            admissionType == null ? null : admissionType.getId(),
            roomCategory == null ? null : roomCategory.getId()
        };
        Object[] saved = {category, department, creditCompany, admissionType, roomCategory};
        List<Object> key = new ArrayList<>();
        key.add("margin");
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] == null && saved[i] != null) {
                return null;
            }
            key.add(ids[i]);
        }
        key.add(Double.valueOf(serviceValue));
        key.add(paymentMethod);
        return key;
    }

    /**
     * As the four-argument form; a non-null cache supplies the credit company and
     * remembers discount percents for the rest of the run. A null cache behaves
     * exactly as before.
     */
    public void applyInwardDiscountToBillFee(BillFee billFee, Item item, PatientEncounter patientEncounter,
            com.divudi.core.entity.inward.AdmissionType admissionTypeAtBill, DiscountRunCache cache) {
        if (billFee == null || item == null || patientEncounter == null) {
            return;
        }
        if (billFee.getFee() == null
                || billFee.getFee().getFeeType() == FeeType.Staff
                || !Boolean.TRUE.equals(item.isDiscountAllowed())
                || !billFee.getFee().isDiscountAllowed()) {
            billFee.setFeeUnitDiscount(0.0);
            billFee.setFeeDiscount(0.0);
            return;
        }
        Department matrixDept = item.getDepartment();
        if (matrixDept == null && billFee.getBillItem() != null && billFee.getBillItem().getBill() != null) {
            matrixDept = billFee.getBillItem().getBill().getDepartment();
        }
        com.divudi.core.entity.Institution creditCompany;
        double pct;
        if (cache == null) {
            creditCompany = resolveSingleCreditCompany(patientEncounter);
            pct = priceMatrixController.getInwardDiscountPercent(
                    patientEncounter.getPaymentMethod(),
                    patientEncounter.getPaymentScheme(),
                    admissionTypeAtBill,
                    matrixDept,
                    item,
                    creditCompany);
        } else {
            creditCompany = cache.creditCompany(() -> resolveSingleCreditCompany(patientEncounter));
            final com.divudi.core.entity.Institution cc = creditCompany;
            final Department dept = matrixDept;
            pct = cache.percent(
                    discountPercentKey(patientEncounter.getPaymentMethod(), patientEncounter.getPaymentScheme(),
                            admissionTypeAtBill, matrixDept, item, creditCompany),
                    () -> priceMatrixController.getInwardDiscountPercent(
                            patientEncounter.getPaymentMethod(),
                            patientEncounter.getPaymentScheme(),
                            admissionTypeAtBill,
                            dept,
                            item,
                            cc));
        }
        double qty = (billFee.getBillItem() != null && billFee.getBillItem().getQty() != null && billFee.getBillItem().getQty() > 0)
                ? billFee.getBillItem().getQty() : 1.0;
        double unitGross = (billFee.getFeeUnitGrossValue() != null)
                ? billFee.getFeeUnitGrossValue()
                : (billFee.getFeeGrossValue() != null ? billFee.getFeeGrossValue() / qty : 0.0);
        double unitDiscount = pct > 0.0 ? (unitGross * pct) / 100.0 : 0.0;
        billFee.setFeeUnitDiscount(unitDiscount);
        billFee.setFeeDiscount(unitDiscount * qty);
    }

    public void updateBillItemMargin(BillItem billItem, double serviceValue, PatientEncounter patientEncounter, Department matrixDepartment, PriceMatrix priceMatrix) {
        PriceMatrix effectivePriceMatrix = priceMatrix;
        com.divudi.core.entity.inward.AdmissionType typeAtBill = admissionTypeAtDate(patientEncounter,
                billItem != null && billItem.getBill() != null ? billItem.getBill().getCreatedAt() : null);
        if (patientEncounter != null) {
            com.divudi.core.entity.Institution creditCompany = resolveSingleCreditCompany(patientEncounter);
            if (creditCompany != null) {
                PriceMatrix ccMatrix = priceMatrixController.fetchInwardMargin(billItem, serviceValue, matrixDepartment,
                        patientEncounter.getPaymentMethod(), creditCompany, typeAtBill, resolveCurrentRoomCategory(patientEncounter));
                if (ccMatrix != null) {
                    effectivePriceMatrix = ccMatrix;
                }
            }
        }

        List<BillFee> billFees = getBillBean().getBillFee(billItem);

        for (BillFee billFee : billFees) {
            if (patientEncounter != null && typeAtBill != null) {
                setBillFeeMargin(billFee, billItem.getItem(), effectivePriceMatrix, patientEncounter);
            } else {
                setBillFeeMargin(billFee, billItem.getItem(), effectivePriceMatrix);
            }

            if (billFee.getId() != null) {
                getBillFeeFacade().edit(billFee);
            }
        }

    }

    public void updateBillItemMargin(BillFee billFee, double serviceValue, PatientEncounter patientEncounter, Department matrixDepartment, PriceMatrix priceMatrix) {
        PriceMatrix effectivePriceMatrix = priceMatrix;
        com.divudi.core.entity.inward.AdmissionType typeAtBill = admissionTypeForFee(patientEncounter, billFee);
        if (patientEncounter != null && billFee.getBillItem() != null) {
            com.divudi.core.entity.Institution creditCompany = resolveSingleCreditCompany(patientEncounter);
            if (creditCompany != null) {
                PriceMatrix ccMatrix = priceMatrixController.fetchInwardMargin(billFee.getBillItem(), serviceValue,
                        matrixDepartment, patientEncounter.getPaymentMethod(), creditCompany, typeAtBill, resolveCurrentRoomCategory(patientEncounter));
                if (ccMatrix != null) {
                    effectivePriceMatrix = ccMatrix;
                }
            }
        }

        if (patientEncounter != null && typeAtBill != null) {
            setBillFeeMargin(billFee, billFee.getBillItem().getItem(), effectivePriceMatrix, patientEncounter);
        } else {
            setBillFeeMargin(billFee, billFee.getBillItem().getItem(), effectivePriceMatrix);
        }

        if (billFee.getId() != null) {
            getBillFeeFacade().edit(billFee);
        }

    }

    /**
     * Sets the links and audit fields a bill fee carries when it is saved on a
     * bill item, without saving it. {@link #saveBillFee} does this and then saves.
     */
    public void prepareBillFee(BillFee bf, BillItem billItem, Bill b, WebUser wu) {
        bf.setCreatedAt(Calendar.getInstance().getTime());
        bf.setCreater(wu);
        bf.setBillItem(billItem);
        bf.setPatienEncounter(b.getPatientEncounter());
        bf.setPatient(b.getPatient());

        bf.setBill(b);
    }

    public void saveBillFee(BillFee bf, BillItem billItem, Bill b, WebUser wu) {

        prepareBillFee(bf, billItem, b, wu);
        if (bf.getId() == null) {
            getBillFeeFacade().create(bf);
        }

    }

//    public void updateBillItemMargin(BillItem billItem, List<BillFee> billFees, PriceMatrix priceMatrix, PatientEncounter patientEncounter) {
//        System.err.println("///////////////////////");
//        System.err.println("Margin " + priceMatrix.getMargin());
//
//        for (BillFee billFee : billFees) {
//            updateBillFeeMargin(billFee, priceMatrix);
//            getBillFeeFacade().edit(billFee);
//        }
//
//    }
    @EJB
    private BillFeeFacade billFeeFacade;

    public BillFee getIssueBillFee(BillItem billItem, Institution institution) {
        String sql = "Select bf from BillFee bf where bf.retired=false and "
                + " bf.billItem=:bItem and bf.fee.feeType=:ftp ";
        HashMap hm = new HashMap();
        hm.put("bItem", billItem);
        hm.put("ftp", FeeType.Issue);

        BillFee billtItemFee = getBillFeeFacade().findFirstByJpql(sql, hm);

        if (billtItemFee == null) {
            billtItemFee = new BillFee();

            Fee issueFee = getIssueFee();

            billtItemFee.setBillItem(billItem);
            billtItemFee.setFee(issueFee);
            billtItemFee.setCreatedAt(new Date());
            billtItemFee.setInstitution(institution);
//            getBillFeeFacade().create(billFee);
        }

        return billtItemFee;
    }

    private Fee getIssueFee() {
        String sql = "Select f from Fee f where f.retired=false and f.feeType=:nm";
        HashMap hm = new HashMap();
        hm.put("nm", FeeType.Issue);
        Fee issue = getFeeFacade().findFirstByJpql(sql, hm);

        if (issue == null) {
            issue = new Fee();
            issue.setName("Issue");
            issue.setFeeType(FeeType.Issue);
            issue.setCreatedAt(new Date());

            if (issue.getId() == null) {
                getFeeFacade().create(issue);
            }

        }

        return issue;
    }

    public TimedItemFee getTimedItemFee(TimedItem ti) {
        TimedItemFee tmp = new TimedItemFee();
        if (ti.getId() != null) {
            String sql = "SELECT tif FROM TimedItemFee tif where tif.retired=false AND tif.item.id=" + ti.getId();
            tmp = getTimedItemFeeFacade().findFirstByJpql(sql);
        }

        if (tmp == null) {
            tmp = new TimedItemFee();
            tmp.setDurationHours(0);
            tmp.setOverShootHours(0);
        }
        return tmp;
    }

    /** Delegates to {@link TimedItemPricingService#getAllTimedItemFees}. */
    public List<TimedItemFee> getAllTimedItemFees(TimedItem ti) {
        return timedItemPricingService.getAllTimedItemFees(ti);
    }

    /** Delegates to {@link TimedItemPricingService#getFeeForBlock}. */
    public TimedItemFee getFeeForBlock(List<TimedItemFee> fees, int blockNumber) {
        return timedItemPricingService.getFeeForBlock(fees, blockNumber);
    }

    /** Delegates to {@link TimedItemPricingService#calTotalTimedChargeForItem}. */
    public double calTotalTimedChargeForItem(TimedItem ti, Date fromTime, Date toTime, boolean foreigner) {
        return timedItemPricingService.calTotalTimedChargeForItem(ti, fromTime, toTime, foreigner);
    }

    public TimedItemFeeFacade getTimedItemFeeFacade() {
        return timedItemFeeFacade;
    }

    public void setTimedItemFeeFacade(TimedItemFeeFacade timedItemFeeFacade) {
        this.timedItemFeeFacade = timedItemFeeFacade;
    }

    /**
     * Linen charge per day of the stay (the admission type's per-day value),
     * split by the admission type in force on each day.
     */
    public static double linenForDays(com.divudi.core.data.inward.AdmissionTypeTimeline timeline, Date admittedAt, Date dischargedAt) {
        double linen = 0.0;
        for (com.divudi.core.data.inward.AdmissionTypeTimeline.TypeDays td : timeline.splitDays(admittedAt, dischargedAt)) {
            if (td.getAdmissionType() != null && td.getAdmissionType().getDblValue() != null) {
                linen += td.getAdmissionType().getDblValue() * td.getDays();
            }
        }
        return linen;
    }

    public double calTotalLinen(PatientEncounter patientEncounter) {

        if (patientEncounter == null || patientEncounter.getAdmissionType() == null) {
            return 0;
        }

        double linen = 0.0;

        for (PatientRoom pr : getPatientRooms(patientEncounter)) {
            linen += pr.getAddedLinenCharge();
        }

        // Days before an admission type change are charged at the old type and the days
        // after it at the new type (#25814). With no history this is the single current
        // type for every day, exactly as before.
        linen += linenForDays(admissionTypeHistoryService.timelineFor(patientEncounter),
                patientEncounter.getDateOfAdmission(), patientEncounter.getDateOfDischarge());

        return linen;
    }

    public double calCountWithoutOverShoot(TimedItemFee tif, Date admittedAt, Date dischargedAt) {

        // No fee configured at all counts the same as a fee with no duration set:
        // nothing to bill. RoomFacilityCharge.timedItemFee is a nullable mapping,
        // so this is reachable from the room paths, and a missing configuration
        // should not break the page that is rendering the bill.
        if (tif == null) {
            return 0;
        }

        // A one-time fee is charged once for the whole service, however long it ran.
        if (tif.isOneTime()) {
            return 1;
        }

        double duration = tif.getDurationMinutes();

        // Same guard calCount already applies. Persisted data can still carry a
        // time-based fee with no duration set, and dividing by it below yields
        // Infinity — which casts to a huge block count and overcharges the bill.
        if (duration <= 0) {
            return 0;
        }

        double consumeTimeM = 0L;

        if (admittedAt == null) {
            admittedAt = new Date();
        }

        if (dischargedAt == null) {
            dischargedAt = new Date();
        }

        consumeTimeM = CommonFunctions.calculateDurationMin(admittedAt, dischargedAt);

        double count = 0;

        if (tif.isBooleanValue()) {
            //For Minute Calculation
            count = (consumeTimeM / duration);
        } else {
            //For Hour Calculation
            count = (long) (consumeTimeM / duration);
        }

        //  System.err.println("Min " + duration);
        //     System.err.println("Consume " + consumeTimeM);
        //   System.err.println("Count " + count);
        if (0 != (consumeTimeM % duration)) {
            count++;
        }

        return count;
    }
    
    /**
     * The complete set of {@link BillTypeAtomic} values that make up the
     * Inward Medicine charge category, across every issue/return flow
     * (Direct Issue, Direct Issue Discharge, Issue on Request, the
     * porter-based ward return, and Theatre medicine) plus their
     * cancellations. This is the single source of truth shared by the
     * Medicine total ({@link #calculateInwardTotal}, and
     * {@code BhtSummeryController.setKnownChargeTot()} via
     * {@link #getInwardMedicineBillTypes()}) and the Medicine issue list
     * ({@link #fetchIssueTable}) so the two can no longer drift apart the
     * way they did in issue #23871 (a porter-flow return counted in the
     * total but missing from the list).
     */
    private static final List<BillTypeAtomic> INWARD_MEDICINE_BILL_TYPES = com.divudi.core.data.inward.InwardMedicineBillTypes.ALL;

    /**
     * Exposes {@link #INWARD_MEDICINE_BILL_TYPES} so callers such as
     * {@code BhtSummeryController.setKnownChargeTot()} can share the exact
     * same bill-type universe as {@link #fetchIssueTable} and
     * {@link #calculateInwardTotal} instead of keeping their own
     * independently-maintained copy (issue #23871).
     */
    public List<BillTypeAtomic> getInwardMedicineBillTypes() {
        return INWARD_MEDICINE_BILL_TYPES;
    }

    public double calculateInwardTotal(PatientEncounter patientEncounter) {
        if (patientEncounter == null) {
            return 0.0;
        }
        return calculateInwardTotal(patientEncounter, fetchChildPatientEncounter(patientEncounter));
    }

    public double calculateInwardTotal(PatientEncounter patientEncounter, List<PatientEncounter> childPatientEncounters) {
        if (patientEncounter == null) {
            return 0.0;
        }

        double total = 0.0;

        total += getAdmissionCharge(patientEncounter, childPatientEncounters);
        total += getRoomCharge(patientEncounter, childPatientEncounters);
        total += getMoCharge(patientEncounter, childPatientEncounters);
        total += getNursingCharge(patientEncounter, childPatientEncounters);
        total += getMaintainCharge(patientEncounter, childPatientEncounters);
        total += getMedicalCareIcuCharge(patientEncounter, childPatientEncounters);
        total += getAdminCharge(patientEncounter, childPatientEncounters);
        total += getLinenCharge(patientEncounter, childPatientEncounters);

        total += calCostOfIssueByBill(patientEncounter, INWARD_MEDICINE_BILL_TYPES, childPatientEncounters);
        total += calCostOfIssue(patientEncounter, BillType.StoreBhtPre, childPatientEncounters);
        total += calculateProfessionalCharges(patientEncounter, childPatientEncounters, false);
        total += calculateDoctorAndNurseCharges(patientEncounter, childPatientEncounters);
        total += calculateTechnicianCharges(patientEncounter, childPatientEncounters, false);

        total += sumTotals(calServiceBillItemsTotalByInwardChargeTypeBulk(patientEncounter, childPatientEncounters));
        total += sumTotals(getTimedItemFeeTotalByInwardChargeTypeBulk(patientEncounter, childPatientEncounters));
        total += sumTotals(caltValueFromAdditionalChargeBulk(patientEncounter, childPatientEncounters));

        return Math.max(0.0, total);
    }

    private double sumTotals(Map<InwardChargeType, Double> totals) {
        double total = 0.0;
        if (totals != null && !totals.isEmpty()) {
            for (Double value : totals.values()) {
                if (value != null) {
                    total += value;
                }
            }
        }
        return total;
    }
    

    /** Delegates to {@link TimedItemPricingService#calCount}. */
    public double calCount(TimedItemFee tif, Date admittedDate, Date dischargedDate) {
        return timedItemPricingService.calCount(tif, admittedDate, dischargedDate);
    }

    public ItemFeeFacade getItemFeeFacade() {
        return itemFeeFacade;
    }

    public void setItemFeeFacade(ItemFeeFacade itemFeeFacade) {
        this.itemFeeFacade = itemFeeFacade;
    }

    public AdmissionFacade getAdmissionFacade() {
        return admissionFacade;
    }

    public void setAdmissionFacade(AdmissionFacade admissionFacade) {
        this.admissionFacade = admissionFacade;
    }

    public BillFeeFacade getBillFeeFacade() {
        return billFeeFacade;
    }

    public void setBillFeeFacade(BillFeeFacade billFeeFacade) {
        this.billFeeFacade = billFeeFacade;
    }

    public PriceMatrixFacade getPriceMatrixFacade() {
        return priceMatrixFacade;
    }

    public void setPriceMatrixFacade(PriceMatrixFacade priceMatrixFacade) {
        this.priceMatrixFacade = priceMatrixFacade;
    }

}
