/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.ejb;

import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.CountedServiceType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.*;
import com.divudi.core.entity.inward.AdmissionType;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.InstitutionFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.service.BillService;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.persistence.TemporalType;

/**
 * @author safrin
 */
@Stateless
public class CreditBean {

    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    private InstitutionFacade institutionFacade;
    @EJB
    private BillFacade billFacade;
    @EJB
    PatientEncounterFacade patientEncounterFacade;
    @EJB
    BillService billService;
    @EJB
    PaymentFacade paymentFacade;

    public List<Bill> getCreditBills(Institution ins, BillType billType, Date fromDate, Date toDate, boolean lessThan) {
        String sql = "Select b From BilledBill b"
                + " where b.retired=false "
                + " and b.createdAt  between :frm and :to ";

        if (lessThan) {
            sql += " and (abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))>:val ";
        } else {
            sql += " and (abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))<:val ";
        }

        sql += " and b.cancelledBill is null  "
                + " and b.refundedBill is null"
                + " and b.creditCompany=:cc "
                + " and b.paymentMethod= :pm "
                + " and b.billType=:tp";

        HashMap hm = new HashMap();
        hm.put("frm", fromDate);
        hm.put("to", toDate);
        hm.put("cc", ins);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("tp", billType);
        hm.put("val", 0.1);

        return (List<Bill>) getBillFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    public List<Bill> getCreditBills(Institution ins, List<BillTypeAtomic> billTypeAtomics, Date fromDate, Date toDate, boolean lessThan) {
        String jpql = "Select b From Bill b"
                + " where b.retired=false "
                + " and b.createdAt  between :frm and :to ";

        if (lessThan) {
            jpql += " and (abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))>:val ";
        } else {
            jpql += " and (abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))<:val ";
        }

        jpql += " and b.creditCompany=:cc "
                + " and b.paymentMethod= :pm "
                + " and b.billTypeAtomic in :billTypeAtomics ";

        HashMap params = new HashMap();
        params.put("frm", fromDate);
        params.put("to", toDate);
        params.put("cc", ins);
        params.put("pm", PaymentMethod.Credit);
        params.put("billTypeAtomics", billTypeAtomics);
        params.put("val", 0.1);

        List<Bill> bs = (List<Bill>) getBillFacade().findByJpql(jpql, params, TemporalType.TIMESTAMP);

        return bs;

    }

    public List<Payment> getCreditPayments(Institution ins, List<BillTypeAtomic> billTypeAtomics, Date fromDate, Date toDate, boolean lessThan) {
        String jpql = "Select p From Payment p"
                + " where p.retired=false "
                + " and p.bill.createdAt  between :frm and :to ";

        if (lessThan) {
            // Due = net total less refunds less settlements. Negative bills (refund and
            // cancellation bills) are not receivables, so they are never listed (#16982).
            jpql += " and p.bill.netTotal>0 and p.bill.cancelled=false "
                    + " and (p.bill.netTotal-(coalesce(p.bill.refundAmount,0)+coalesce(p.bill.paidAmount,0)+coalesce(p.bill.writtenOffAmount,0)))>:val ";
        } else {
            jpql += " and (abs(p.bill.netTotal)-(abs(p.bill.paidAmount)+coalesce(p.bill.writtenOffAmount,0)))<:val ";
        }

        jpql += " and p.bill.creditCompany=:cc "
                + " and p.bill.paymentMethod= :pm "
                + " and p.bill.billTypeAtomic in :billTypeAtomics ";

        HashMap params = new HashMap();
        params.put("frm", fromDate);
        params.put("to", toDate);
        params.put("cc", ins);
        params.put("pm", PaymentMethod.Credit);
        params.put("billTypeAtomics", billTypeAtomics);
        params.put("val", 0.1);

        List<Payment> bs = (List<Payment>) paymentFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);

        return bs;

    }

    public List<Bill> getCreditBillsPharmacy(Institution ins, List<BillType> billTypes, Date fromDate, Date toDate, boolean lessThan) {
        return getCreditBillsPharmacy(ins, billTypes, fromDate, toDate, lessThan, null, null, null, null);
    }

    public List<Bill> getCreditBillsPharmacy(Institution ins,
            List<BillType> billTypes,
            Date fromDate,
            Date toDate,
            boolean lessThan,
            Institution institutionOfDepartment,
            Institution site,
            Department department,
            String visitType) {

        StringBuilder sql = new StringBuilder("Select b From BilledBill b"
                + " where b.retired=false "
                + " and b.createdAt  between :frm and :to ");

        if (lessThan) {
            sql.append(" and (b.netTotal-(coalesce(b.refundAmount,0)+coalesce(b.paidAmount,0)+coalesce(b.writtenOffAmount,0)))>:val ");
        } else {
            sql.append(" and (b.netTotal-(coalesce(b.refundAmount,0)+coalesce(b.paidAmount,0)+coalesce(b.writtenOffAmount,0)))<:val ");
        }

        sql.append(" and b.cancelledBill is null  "
                + " and b.refundedBill is null "
                + " and b.toInstitution=:cc "
                + " and b.paymentMethod=:pm "
                + " and b.billType in :tps "
                + " and b.toStaff is null ");

        Map<String, Object> hm = new HashMap<>();
        hm.put("frm", fromDate);
        hm.put("to", toDate);
        hm.put("cc", ins);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("tps", billTypes);
        hm.put("val", 0.1);

        if (institutionOfDepartment != null) {
            sql.append(" and b.institution = :insd ");
            hm.put("insd", institutionOfDepartment);
        }

        if (site != null) {
            sql.append(" and b.department.site = :site ");
            hm.put("site", site);
        }

        if (department != null) {
            sql.append(" and b.department = :dep ");
            hm.put("dep", department);
        }

        if (visitType != null && !visitType.trim().isEmpty()) {
            sql.append(" and b.ipOpOrCc = :visitType ");
            hm.put("visitType", visitType.trim());
        }

        List<Bill> results = (List<Bill>) getBillFacade().findByJpql(sql.toString(), hm, TemporalType.TIMESTAMP);
        return results == null ? Collections.emptyList() : results;
    }

    public List<BillItem> getCreditBillItems(Institution ins, BillType billType, Date fromDate, Date toDate, boolean lessThan) {
        String sql = "Select bi From BillItem bi join  bi.bill b"
                + " where b.retired=false "
                + " and b.createdAt  between :frm and :to ";

        if (lessThan) {
            sql += " and (abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))>:val ";
        } else {
            sql += " and (abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))<:val ";
        }

        sql += " and b.cancelledBill is null  "
                + " and b.refundedBill is null"
                + " and b.creditCompany=:cc "
                + " and b.paymentMethod= :pm "
                + " and b.billType=:tp "
                + " and type(b)=:cla ";

        HashMap hm = new HashMap();
        hm.put("frm", fromDate);
        hm.put("to", toDate);
        hm.put("cc", ins);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("tp", billType);
        hm.put("val", 0.1);
        hm.put("cla", BilledBill.class);

        return (List<BillItem>) getBillItemFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    public List<Institution> getCreditInstitution(BillType billType, Date fromDate, Date toDate, boolean lessThan) {
        String sql;
        HashMap hm;
        sql = "Select distinct(b.creditCompany) From BilledBill b "
                + " where b.retired=false ";

        if (lessThan) {
            sql += " and (abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))>:val ";
        } else {
            sql += " and (abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))<:val ";
        }

        sql += " and b.cancelled=false "
                + " and b.refundedBill is null"
                + " and b.createdAt between :frm and :to "
                + " and b.paymentMethod= :pm "
                + " and b.billType=:tp"
                + " order by b.creditCompany.name  ";

        hm = new HashMap();
        hm.put("frm", fromDate);
        hm.put("to", toDate);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("tp", billType);
        hm.put("val", 0.1);

        return (List<Institution>) getInstitutionFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    public List<Institution> getCreditInstitution(List<BillTypeAtomic> billTypeAtomics,
            Date fromDate,
            Date toDate,
            boolean lessThan) {
        // ChatGPT contribution – 15 May 2025
        if (billTypeAtomics == null || billTypeAtomics.isEmpty()) {
            return Collections.emptyList();
        }

        Calendar cal = Calendar.getInstance();
        cal.setTime(toDate);
        cal.add(Calendar.DATE, 1); // include the whole final day
        Date toInclusive = cal.getTime();

        StringBuilder jpqlBuilder = new StringBuilder();
        jpqlBuilder.append("SELECT DISTINCT b.creditCompany FROM Bill b ")
                .append("WHERE b.retired = FALSE ");

        if (lessThan) {
            // Due = net total less refunds less settlements; refund and cancellation
            // bills (negative net total) are not receivables (#16982).
            jpqlBuilder.append("AND b.netTotal > 0 AND b.cancelled = FALSE ")
                    .append("AND (b.netTotal - (coalesce(b.refundAmount,0)+coalesce(b.paidAmount,0)+coalesce(b.writtenOffAmount,0))) > :val ");
        } else {
            jpqlBuilder.append("AND (ABS(b.netTotal) - (ABS(b.paidAmount) + COALESCE(b.writtenOffAmount, 0))) < :val ");
        }

        jpqlBuilder.append("AND b.createdAt BETWEEN :frm AND :to ")
                .append("AND b.paymentMethod = :pm ")
                .append("AND b.billTypeAtomic IN :billTypeAtomics ")
                .append("AND b.creditCompany IS NOT NULL ")
                .append("ORDER BY b.creditCompany.name");

        String jpql = jpqlBuilder.toString();

        Map params = new HashMap<>();
        params.put("frm", fromDate);
        params.put("to", toInclusive);
        params.put("pm", PaymentMethod.Credit);
        params.put("billTypeAtomics", billTypeAtomics);
        params.put("val", 0.1);

        List<Institution> ins = getInstitutionFacade()
                .findByJpql(jpql, params, TemporalType.TIMESTAMP);

        return ins == null ? Collections.emptyList() : ins;
    }

    public List<Institution> getCreditInstitutionPharmacy(List<BillType> billTypes, Date fromDate, Date toDate, boolean lessThan) {
        return getCreditInstitutionPharmacy(billTypes, fromDate, toDate, lessThan, null, null, null, null, null);
    }

    public List<Institution> getCreditInstitutionPharmacy(List<BillType> billTypes,
            Date fromDate,
            Date toDate,
            boolean lessThan,
            Institution institutionOfDepartment,
            Institution site,
            Department department,
            String visitType,
            Institution creditCompany) {

        StringBuilder sql = new StringBuilder("Select distinct(b.toInstitution) From BilledBill b "
                + " where b.retired=false ");

        if (lessThan) {
            sql.append(" and (b.netTotal-(coalesce(b.refundAmount,0)+coalesce(b.paidAmount,0)+coalesce(b.writtenOffAmount,0)))>:val ");
        } else {
            sql.append(" and (b.netTotal-(coalesce(b.refundAmount,0)+coalesce(b.paidAmount,0)+coalesce(b.writtenOffAmount,0)))<:val ");
        }

        sql.append(" and b.cancelled=false "
                + " and b.createdAt between :frm and :to "
                + " and b.paymentMethod=:pm "
                + " and b.billType in :tps "
                + " and b.toStaff is null ");

        Map<String, Object> hm = new HashMap<>();
        hm.put("frm", fromDate);
        hm.put("to", toDate);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("tps", billTypes);
        hm.put("val", 0.1);

        if (creditCompany != null) {
            sql.append(" and b.toInstitution = :creditCompany ");
            hm.put("creditCompany", creditCompany);
        }

        if (institutionOfDepartment != null) {
            sql.append(" and b.institution = :insd ");
            hm.put("insd", institutionOfDepartment);
        }

        if (site != null) {
            sql.append(" and b.department.site = :site ");
            hm.put("site", site);
        }

        if (department != null) {
            sql.append(" and b.department = :dep ");
            hm.put("dep", department);
        }

        if (visitType != null && !visitType.trim().isEmpty()) {
            sql.append(" and b.ipOpOrCc = :visitType ");
            hm.put("visitType", visitType.trim());
        }

        sql.append(" order by b.toInstitution.name ");

        List<Institution> results = (List<Institution>) getInstitutionFacade().findByJpql(sql.toString(), hm, TemporalType.TIMESTAMP);
        return results == null ? Collections.emptyList() : results;
    }

    public List<PatientEncounter> getCreditPatientEncounterWithFinalizedPayments(Institution institution, Date fromDate, Date toDate, PaymentMethod paymentMethod,
            Institution institutionOfDepartment, Department department, Institution site) {
        String sql;
        HashMap hm = new HashMap();

        sql = "Select b From PatientEncounter b "
                + " JOIN b.finalBill fb "
                + " where b.retired=false "
                + " and b.paymentFinalized=true ";

        if (institutionOfDepartment != null) {
            sql += " and fb.institution = :insd ";
            hm.put("insd", institutionOfDepartment);
        }

        if (department != null) {
            sql += " and fb.department = :dep ";
            hm.put("dep", department);
        }

        if (site != null) {
            sql += " and fb.department.site = :site ";
            hm.put("site", site);
        }

        sql += " and b.dateOfDischarge between :frm and :to "
                + " and b.discharged = true "
                + " and b.paymentMethod= :pm "
                + " and b.creditCompany=:ins  ";

        hm.put("frm", fromDate);
        hm.put("to", toDate);
        hm.put("pm", paymentMethod);
        hm.put("ins", institution);

        return (List<PatientEncounter>) getPatientEncounterFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    /**
     * Returns unpaid InwardFinalBillCCPayment bills for a specific credit company in a date range.
     * Outstanding balance is bill.netTotal - bill.paidAmount.
     */
    public List<Bill> getUnpaidInwardCCBills(Institution creditCompany, Date fromDate, Date toDate) {
        String sql = "Select b From Bill b "
                + " where b.retired=false "
                + " and (b.cancelled=false or b.cancelled is null) "
                + " and b.billTypeAtomic=:bta "
                + " and b.patientEncounter.finalBill is not null "
                + " and b.referenceBill.id = b.patientEncounter.finalBill.id "
                + " and b.creditCompany=:cc "
                + " and b.billDate between :frm and :to "
                + " and (abs(b.netTotal)-abs(b.paidAmount)) >:val "
                + " order by b.billDate";
        HashMap hm = new HashMap();
        hm.put("bta", BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);
        hm.put("cc", creditCompany);
        hm.put("frm", fromDate);
        hm.put("to", toDate);
        hm.put("val", 0.01);
        return getBillFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    public List<Bill> getUnpaidInwardCCBills(Institution creditCompany, Date fromDate, Date toDate,
            AdmissionType admissionType, String dateBasis) {
        return getUnpaidInwardCCBills(creditCompany, fromDate, toDate, admissionType, dateBasis,
                null, null, null, null);
    }

    /**
     * As above, also limited by the admission's payment method and by the
     * institution, site and department of its final bill (each only when not
     * null), the same paths as the other inward credit company reports (#25772).
     */
    public List<Bill> getUnpaidInwardCCBills(Institution creditCompany, Date fromDate, Date toDate,
            AdmissionType admissionType, String dateBasis, PaymentMethod paymentMethod,
            Institution institution, Institution site, Department department) {
        String dateField = "admissionDate".equals(dateBasis)
                ? "b.patientEncounter.dateOfAdmission"
                : "b.patientEncounter.dateOfDischarge";
        String sql = "Select b From Bill b "
                + " where b.retired=false "
                + " and (b.cancelled=false or b.cancelled is null) "
                + " and b.billTypeAtomic=:bta "
                + " and b.patientEncounter.finalBill is not null "
                + " and b.referenceBill.id = b.patientEncounter.finalBill.id "
                + " and b.creditCompany=:cc "
                + " and " + dateField + " between :frm and :to "
                + " and (abs(b.netTotal)-abs(b.paidAmount)) >:val ";
        HashMap hm = new HashMap();
        hm.put("bta", BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);
        hm.put("cc", creditCompany);
        hm.put("frm", fromDate);
        hm.put("to", toDate);
        hm.put("val", 0.01);
        if (admissionType != null) {
            sql += " and b.patientEncounter.admissionType =:at ";
            hm.put("at", admissionType);
        }
        sql += inwardCCAdmissionFilters(hm, paymentMethod, institution, site, department);
        sql += " order by " + dateField;
        return getBillFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    /**
     * Returns distinct credit companies that have unpaid InwardFinalBillCCPayment bills
     * within the given date range.
     */
    public List<Institution> getCreditCompaniesWithUnpaidInwardCCBills(Date fromDate, Date toDate) {
        return getCreditCompaniesWithUnpaidInwardCCBills(fromDate, toDate, null, "dischargeDate");
    }

    public List<Institution> getCreditCompaniesWithUnpaidInwardCCBills(Date fromDate, Date toDate,
            AdmissionType admissionType, String dateBasis) {
        return getCreditCompaniesWithUnpaidInwardCCBills(fromDate, toDate, admissionType, dateBasis,
                null, null, null, null);
    }

    /**
     * JPQL for the optional payment method, institution, site and department
     * filters of the inward CC due search (#25772). Institution, department and
     * site are read from the admission's final bill; payment method from the
     * admission.
     */
    private String inwardCCAdmissionFilters(HashMap hm, PaymentMethod paymentMethod,
            Institution institution, Institution site, Department department) {
        String sql = "";
        if (paymentMethod != null) {
            sql += " and b.patientEncounter.paymentMethod=:pm ";
            hm.put("pm", paymentMethod);
        }
        if (institution != null) {
            sql += " and b.patientEncounter.finalBill.institution = :insd ";
            hm.put("insd", institution);
        }
        if (department != null) {
            sql += " and b.patientEncounter.finalBill.department = :dep ";
            hm.put("dep", department);
        }
        if (site != null) {
            sql += " and b.patientEncounter.finalBill.department.site = :site ";
            hm.put("site", site);
        }
        return sql;
    }

    public List<Institution> getCreditCompaniesWithUnpaidInwardCCBills(Date fromDate, Date toDate,
            AdmissionType admissionType, String dateBasis, PaymentMethod paymentMethod,
            Institution institution, Institution site, Department department) {
        String dateField = "admissionDate".equals(dateBasis)
                ? "b.patientEncounter.dateOfAdmission"
                : "b.patientEncounter.dateOfDischarge";
        String sql = "Select distinct(b.creditCompany) From Bill b "
                + " where b.retired=false "
                + " and (b.cancelled=false or b.cancelled is null) "
                + " and b.billTypeAtomic=:bta "
                + " and b.patientEncounter.finalBill is not null "
                + " and b.referenceBill.id = b.patientEncounter.finalBill.id "
                + " and " + dateField + " between :frm and :to "
                + " and (abs(b.netTotal)-abs(b.paidAmount)) >:val ";
        HashMap hm = new HashMap();
        hm.put("bta", BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY);
        hm.put("frm", fromDate);
        hm.put("to", toDate);
        hm.put("val", 0.01);
        if (admissionType != null) {
            sql += " and b.patientEncounter.admissionType =:at ";
            hm.put("at", admissionType);
        }
        sql += inwardCCAdmissionFilters(hm, paymentMethod, institution, site, department);
        return getInstitutionFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    public List<Institution> getCreditInstitutionByPatientEncounterWithFinalizedPayments(Date fromDate, Date toDate, PaymentMethod paymentMethod,
            Institution institution, Department department, Institution site) {
        String sql;
        HashMap<String, Object> hm = new HashMap<>();
        sql = "Select distinct(b.creditCompany)"
                + " From PatientEncounter b "
                + " JOIN b.finalBill fb "
                + " where b.retired=false "
                + " and b.paymentFinalized=true ";

        sql += " and b.dateOfDischarge between :frm and :to "
                + " and b.discharged = true "
                + " and b.paymentMethod = :pm ";

        if (institution != null) {
            sql += " and fb.institution = :insd ";
            hm.put("insd", institution);
        }

        if (department != null) {
            sql += " and fb.department = :dep ";
            hm.put("dep", department);
        }

        if (site != null) {
            sql += " and fb.department.site = :site ";
            hm.put("site", site);
        }

        sql += " order by b.creditCompany.name";

        hm.put("frm", fromDate);
        hm.put("to", toDate);
        hm.put("pm", paymentMethod);

        return getInstitutionFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    public double getPaidAmount(Bill b, BillType billType) {
        return getPaidAmount(b, Collections.singletonList(billType)); // Calls the overloaded method
    }

    public double getPaidAmount(Bill b, List<BillType> billTypes) {
        if (b == null || billTypes == null || billTypes.isEmpty()) {
            return 0.0; // Return zero if no valid data
        }

        String sql = "SELECT SUM(b.netValue) FROM BillItem b "
                + "WHERE b.retired=false "
                + "AND b.referenceBill=:rB "
                + "AND b.bill.billType IN :btps";

        HashMap<String, Object> params = new HashMap<>();
        params.put("rB", b);
        params.put("btps", billTypes);

        return getBillItemFacade().findDoubleByJpql(sql, params);
    }

    public double getPaidAmountByBillTypeAtomic(Bill b, BillTypeAtomic billType) {
        return getPaidAmountByBillTypeAtomic(b, Collections.singletonList(billType)); // Calls the overloaded method
    }

    public double getPaidAmountByBillTypeAtomic(Bill b, List<BillTypeAtomic> billTypes) {
        if (b == null || billTypes == null || billTypes.isEmpty()) {
            return 0.0; // Return zero if no valid data
        }
        String sql = "SELECT SUM(b.netValue) FROM BillItem b "
                + "WHERE b.retired=false "
                + "AND b.referenceBill=:rB "
                + "AND b.bill.billTypeAtomic IN :btps";
        HashMap<String, Object> params = new HashMap<>();
        params.put("rB", b);
        params.put("btps", billTypes);
        return getBillItemFacade().findDoubleByJpql(sql, params);
    }

    public double getTotalCreditSettledAmount(Bill b) {
        String sql = "Select sum(b.netValue) "
                + " From BillItem b "
                + " where b.retired=false "
                + " and b.referenceBill=:rB "
                + " and b.bill.billTypeAtomic in :btas ";
        HashMap hm = new HashMap();
        hm.put("rB", b);
        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.addAll(BillTypeAtomic.findByCountedServiceType(CountedServiceType.CREDIT_SETTLE_BY_COMPANY));
        btas.addAll(BillTypeAtomic.findByCountedServiceType(CountedServiceType.CREDIT_SETTLE_BY_PATIENT));
        hm.put("btas", btas);
        return getBillItemFacade().findDoubleByJpql(sql, hm);
    }

    public double getPaidAmount(Bill b, BillTypeAtomic billTypeAtomic) {
        String sql = "Select sum(b.netValue) From BillItem b "
                + " where b.retired=false "
                + " and b.referenceBill=:rB "
                + " and b.bill.billTypeAtomic=:bta ";
        HashMap hm = new HashMap();
        hm.put("rB", b);
        hm.put("bta", billTypeAtomic);
        return getBillItemFacade().findDoubleByJpql(sql, hm);
    }

    /**
     * Recounts what has been settled against a bill and saves the result, in
     * one transaction under a row lock on the bill, so two settlements saved at
     * the same time cannot overwrite each other's recount (#26741). The counts
     * are read after the lock is taken. A null cashPaid leaves cashPaid as it is.
     *
     * @return the saved bill, or null when the bill id is null or not found
     */
    public Bill recountCreditSettlementsOfBill(Long billId, Double cashPaid) {
        if (billId == null) {
            return null;
        }
        Bill bill = getBillFacade().findWithLock(billId);
        if (bill == null) {
            return null;
        }
        if (cashPaid != null) {
            bill.setCashPaid(cashPaid);
        }
        // strict: a failed sum query must roll the transaction back, not save zero (#26741)
        double settledByCompany = settledAmountByCompany(bill, true);
        double settledByPatient = settledAmountByPatient(bill, true);
        bill.setPaidAmount(settledByCompany + settledByPatient);
        bill.setSettledAmountByPatient(settledByPatient);
        bill.setSettledAmountBySponsor(settledByCompany);
        // strict: a failed refund lookup must roll the transaction back, not count zero refunds (#26741)
        bill.setBalance(calculateOutstandingBalance(bill, true));
        getBillFacade().edit(bill);
        return bill;
    }

    public double getSettledAmountByCompany(Bill b) {
        return settledAmountByCompany(b, false);
    }

    private double settledAmountByCompany(Bill b, boolean strict) {

        String sql = "Select sum(b.netValue)"
                + " from BillItem b "
                + " where b.retired=false "
                + " and b.referenceBill=:rB "
                + " and b.bill.billTypeAtomic in :btas ";

        HashMap<String, Object> hm = new HashMap<>();
        List<BillTypeAtomic> btas = BillTypeAtomic.findByCountedServiceType(CountedServiceType.CREDIT_SETTLE_BY_COMPANY);

        hm.put("rB", b);
        hm.put("btas", btas);

        return runSum(getBillItemFacade(), sql, hm, strict);
    }

    public double getSettledAmountByPatient(Bill b) {
        return settledAmountByPatient(b, false);
    }

    private double settledAmountByPatient(Bill b, boolean strict) {
        if (b == null || b.getId() == null) {
            return 0.0;
        }
        String sql = "Select sum(b.netValue)"
                + " from BillItem b "
                + " where b.retired=false "
                + " and b.referenceBill=:rB "
                + " and b.bill.billTypeAtomic in :btas ";
        HashMap hm = new HashMap();
        List<BillTypeAtomic> btas = BillTypeAtomic.findByCountedServiceType(CountedServiceType.CREDIT_SETTLE_BY_PATIENT);
        hm.put("rB", b);
        hm.put("btas", btas);
        double itemSum = runSum(getBillItemFacade(), sql, hm, strict);
        // OPD patient receipts are Bills (no settle BillItem) that point at the settled bill (#26739).
        // Include both #26340 tagged receipts (verified by a non-retired Payment) and pre-#26340
        // legacy CashRecieveBill receipts (billTypeAtomic is null), excluding CancelledBill/RefundBill.
        String receiptJpql = "select sum(r.netTotal) from Bill r"
                + " where r.retired=false and r.cancelled=false"
                + " and r.referenceBill.id=:bid"
                + " and ("
                + "   (r.billTypeAtomic=:bta and exists (select p.id from Payment p where p.bill.id = r.id and p.retired = false))"
                + "   or (r.billTypeAtomic is null and r.billType=:legacyBt"
                + "       and TYPE(r) <> CancelledBill and TYPE(r) <> RefundBill"
                + "       and (r.billClassType is null or r.billClassType not in :excludedClassTypes))"
                + " )";
        HashMap<String, Object> rp = new HashMap<>();
        rp.put("bid", b.getId());
        rp.put("bta", BillTypeAtomic.CREDIT_SETTLE_FOR_OPD_SERVICES_BY_PATIENT);
        rp.put("legacyBt", BillType.CashRecieveBill);
        rp.put("excludedClassTypes", Arrays.asList(BillClassType.CancelledBill, BillClassType.RefundBill));
        double receiptSum = runSum(getBillFacade(), receiptJpql, rp, strict);
        return combineSettledAmounts(itemSum, receiptSum);
    }

    // strict: findSingleResultByJpql throws on a query error (null = empty sum = 0); not strict: findDoubleByJpql swallows errors and returns 0.
    private static double runSum(com.divudi.core.facade.AbstractFacade<?> facade, String jpql, Map<String, Object> params, boolean strict) {
        if (!strict) {
            return facade.findDoubleByJpql(jpql, params);
        }
        Double d = facade.findSingleResultByJpql(jpql, params);
        return d == null ? 0.0 : d;
    }

    static double combineSettledAmounts(double itemSum, double receiptSum) {
        return itemSum + receiptSum;
    }

    /**
     * What has been settled against a set of credit commitment bills: the
     * receipt items that point at any of them, of the given counted service
     * type (company or patient settlement), net of cancels (a cancel item
     * carries the negative). Used to count what one credit company has paid
     * across every version of an admission's final bill (#26163).
     */
    public double getSettledAmountOnCommitments(List<Long> commitmentIds, CountedServiceType type) {
        if (commitmentIds == null || commitmentIds.isEmpty() || type == null) {
            return 0.0;
        }
        String sql = "Select sum(b.netValue)"
                + " from BillItem b "
                + " where b.retired=false "
                + " and b.referenceBill.id in :ids "
                + " and b.bill.billTypeAtomic in :btas ";
        HashMap<String, Object> hm = new HashMap<>();
        hm.put("ids", commitmentIds);
        hm.put("btas", BillTypeAtomic.findByCountedServiceType(type));
        return getBillItemFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    /**
     * The outstanding balance of a credit bill, computed from scratch so it
     * never depends on earlier values: |netTotal + vat| less paid, refunded
     * and written off, never below 0. The one formula for the company receipt,
     * its cancel and the post final share recount (#26159).
     */
    public double calculateOutstandingBalance(Bill b) {
        return calculateOutstandingBalance(b, false);
    }

    /**
     * Live outstanding balance before clamping at 0, used when rebuilding an
     * earlier receipt's as-at balance on an overpaid bill (#26762).
     */
    public double calculateUnclampedOutstandingBalance(Bill b) {
        return rawOutstandingBalance(b, true);
    }

    /**
     * Unclamped live balance recovery for receipt reprints (#26762). Computes
     * paid total directly from live DB settlements so both historical OPD returns
     * (that deducted paidAmount) and pre-upgrade itemless cancels (that left stale
     * paidAmount/balance) reconstruct on a consistent VAT-inclusive basis.
     */
    public double calculateUnclampedOutstandingBalanceForReprint(Bill b) {
        if (b == null) {
            return 0.0;
        }
        double billTotal = Math.abs(b.getNetTotal() + b.getVat());
        double settledFromDb = settledAmountByCompany(b, true) + settledAmountByPatient(b, true);
        double refund = Math.abs(getRefundAmount(b, true));
        return billTotal - (settledFromDb + refund + b.getWrittenOffAmount());
    }

    private double calculateOutstandingBalance(Bill b, boolean strict) {
        return Math.max(0.0, rawOutstandingBalance(b, strict));
    }

    private double rawOutstandingBalance(Bill b, boolean strict) {
        if (b == null) {
            return 0.0;
        }
        double billTotal = Math.abs(b.getNetTotal() + b.getVat());
        double refund = Math.abs(getRefundAmount(b, strict));
        return billTotal - (b.getPaidAmount() + refund + b.getWrittenOffAmount());
    }

    public double getRefundAmount(Bill b) {
        return getRefundAmount(b, false);
    }

    /**
     * Sum of refunds linked to {@code b} saved after {@code afterBillId}, used when
     * reconstructing an earlier receipt's as-at balance (#26762).
     */
    public double getRefundAmountAfter(Bill b, Long afterBillId) {
        if (afterBillId == null) {
            return 0.0;
        }
        return getRefundAmount(b, true, afterBillId);
    }

    // strict: a failed lookup (null id list) throws, so the caller's transaction rolls back; not strict: it counts as no refunds.
    private double getRefundAmount(Bill b, boolean strict) {
        return getRefundAmount(b, strict, null);
    }

    static final String REFUND_NET_JPQL = "Select sum(rb.netTotal) From Bill rb where rb.id in :ids";
    static final String REFUND_ITEM_VAT_JPQL = "Select sum(abs(bi.vat)) From BillItem bi"
            + " where bi.retired=false and bi.bill.id in :ids";
    static final String REFUND_HEADER_VAT_JPQL = "Select sum(abs(rb.vat)) From Bill rb where rb.id in :ids"
            + " and not exists (Select bi.id From BillItem bi where bi.retired=false and bi.bill=rb)";

    private double getRefundAmount(Bill b, boolean strict, Long afterBillId) {
        // Finds the refund/cancellation bills linked to a bill, handling different structures:
        // 1. Direct refunds: rb.billedBill = b
        // 2. Via billedBill.referenceBill: rb.billedBill.referenceBill = b (pharmacy/other bills)
        // 3. OPD batch bill returns: rb.referenceBill.backwardReferenceBill = b
        //    (the refund links via referenceBill to the individual bill, which points to the batch bill)
        // 4. OPD batch bill cancellations: rb.billedBill.backwardReferenceBill = b
        //    (the cancellation links via billedBill to the individual bill, which points to the batch bill)
        // A refund bill can match more than one of these (an OPD fee refund has billedBill and
        // referenceBill both pointing to the individual bill), so the ids are collected first and
        // each bill is counted once (#16982). Receipt cancellations (CashRecieveBill) are excluded
        // because cancelling a receipt reverses settledAmount rather than refunding billed services.
        if (b == null || b.getId() == null) {
            return 0.0;
        }
        HashMap params = new HashMap();
        params.put("bid", b.getId());
        params.put("receiptBillTypes", Arrays.asList(BillType.CashRecieveBill, BillType.PatientPaymentReceiveBill));
        String extraFilters = " and (rb.billType is null or rb.billType not in :receiptBillTypes)";
        if (afterBillId != null) {
            params.put("afterId", afterBillId);
            extraFilters += " and rb.id > :afterId";
        }

        Set<Long> refundBillIds = new HashSet<>();
        String[] conditions = {
            "rb.billedBill.id=:bid",
            "rb.billedBill.referenceBill.id=:bid",
            "rb.referenceBill.backwardReferenceBill.id=:bid",
            "rb.billedBill.backwardReferenceBill.id=:bid"
        };
        for (String condition : conditions) {
            String jpql = "Select rb.id From Bill rb where rb.retired=false and " + condition + extraFilters;
            List<Long> ids = getBillFacade().findLongList(jpql, params);
            if (ids != null) {
                refundBillIds.addAll(ids);
            } else if (strict) {
                throw new IllegalStateException("Refund lookup failed for bill id " + b.getId());
            }
        }
        if (refundBillIds.isEmpty()) {
            return 0.0;
        }

        // The net amount comes from the bill header: the items of older package cancellations are
        // positive. Only the VAT comes from the items, because the header VAT of an older partial
        // return is not the VAT of the returned items. It is always a decrease (#26762).
        HashMap ids = new HashMap();
        ids.put("ids", new ArrayList<>(refundBillIds));
        double net = runSum(getBillItemFacade(), REFUND_NET_JPQL, ids, strict);
        double itemVat = runSum(getBillItemFacade(), REFUND_ITEM_VAT_JPQL, ids, strict);
        double headerVat = runSum(getBillItemFacade(), REFUND_HEADER_VAT_JPQL, ids, strict);
        return net - itemVat - headerVat;
    }

    public Object[] getRefundAmounts(Bill b) {
        String sql = "Select sum(b.netTotal),sum(b.vat) "
                + " From Bill b "
                + " where b.retired=false "
                + " and b.billedBill=:b ";

        HashMap hm = new HashMap();
        hm.put("b", b);

        return getBillItemFacade().findSingleAggregate(sql, hm);

    }

    public List<Bill> getPaidBills(Bill b, BillType billType) {
        String sql = "Select b.bill From BillItem b "
                + " where b.retired=false "
                + " and b.referenceBill=:rB "
                + " and b.bill.billType=:btp ";

        HashMap hm = new HashMap();
        hm.put("rB", b);
        hm.put("btp", billType);

        return billFacade.findByJpql(sql, hm);

    }

    public double getPaidAmount(PatientEncounter p, BillType billType) {
        String sql = "Select sum(b.netValue) From BillItem b "
                + " where b.retired=false "
                + " and b.patientEncounter=:pe "
                + " and b.bill.billType=:btp ";

        HashMap hm = new HashMap();
        hm.put("pe", p);
        hm.put("btp", billType);

        return getBillItemFacade().findDoubleByJpql(sql, hm);

    }

    public double getPaidAmount(PatientEncounter p, BillType billType, Date date) {
        String sql = "Select sum(b.netValue)"
                + "  From BillItem b "
                + " where b.retired=false "
                + " and b.patientEncounter=:pe "
                + " and b.bill.billType=:btp "
                + " and b.bill.createdAt < :date";

        HashMap hm = new HashMap();
        hm.put("pe", p);
        hm.put("btp", billType);
        hm.put("date", date);

        return getBillItemFacade().findDoubleByJpql(sql, hm);

    }

    public List<Institution> getDealorFromReturnBills(Date frmDate, Date toDate, List<BillType> billTypes) {
        String sql;
        HashMap hm;
        sql = "Select distinct(b.toInstitution) From BilledBill b "
                + " where b.retired=false "
                + " and b.cancelled=false "
                + " and b.paymentMethod=:pm "
                + " and b.createdAt between :frm and :to "
                + " and b.billType in :bts"
                + " order by b.toInstitution.name  ";
        hm = new HashMap();
        hm.put("frm", frmDate);
        hm.put("to", toDate);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("bts", billTypes);
        return getInstitutionFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    public List<Bill> getBills(Institution institution, Date frmDate, Date toDate, List<BillType> billTypes) {
        String sql;
        HashMap hm = new HashMap();
        sql = "Select b From BilledBill b"
                + " where  b.retired=false "
                + " and b.cancelled=false "
                + " and b.paymentMethod=:pm "
                + " and b.createdAt  between :frm and :to"
                + " and ((abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))> :val) "
                + " and (b.fromInstitution=:ins ) "
                + " and b.billType in :bts";
        hm.put("frm", frmDate);
        hm.put("to", toDate);
        hm.put("val", 0.1);
        hm.put("ins", institution);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("bts", billTypes);
        return getBillFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    public double getGrnReturnValue(Bill refBill, List<BillType> billTypes) {
        String sql = "select sum(b.netTotal) from"
                + " Bill b where "
                + " b.retired=false "
                //                + " and b.paymentMethod=:pm "
                + " and b.referenceBill=:refBill "
                + " and b.billType in :bts";

        HashMap hm = new HashMap();
        hm.put("refBill", refBill);
//        hm.put("pm", PaymentMethod.Credit);
        hm.put("bts", billTypes);
        return getBillFacade().findDoubleByJpql(sql, hm, TemporalType.DATE);
    }

    public List<Bill> getGrnReturnBills(Bill refBill, List<BillType> billTypes) {
        String sql = "select b from"
                + " Bill b where "
                + " b.retired=false "
                + " and b.paymentMethod=:pm "
                + " and b.referenceBill=:refBill "
                + " and b.billType in :bts";

        HashMap hm = new HashMap();
        hm.put("refBill", refBill);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("bts", billTypes);
        return getBillFacade().findByJpql(sql, hm, TemporalType.DATE);
    }

    public List<Institution> getDealorFromBills(List<BillType> billTypes) {
        String sql;
        HashMap hm;
        sql = "Select distinct(b.fromInstitution)"
                + " From BilledBill b "
                + " where b.retired=false "
                + " and b.cancelled=false "
                + " and b.paymentMethod=:pm "
                + " and ((abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))> :val) "
                + " and b.billType in :bts ";
        hm = new HashMap();
        hm.put("val", 0.1);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("bts", billTypes);
        return getInstitutionFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    public List<Institution> getCreditCompanyFromBills(boolean lessThan) {
        String sql;
        HashMap hm;
        sql = "Select distinct(b.creditCompany) "
                + " From BilledBill b "
                + " where b.retired=false "
                + " and b.cancelled=false "
                + " and b.paymentMethod=:pm "
                + " and b.billType=:tp1 ";

        if (lessThan) {
            sql += " and ((abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))> :val) ";
        } else {
            sql += " and ((abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))< :val) ";
        }

        hm = new HashMap();
        hm.put("val", 0.1);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("tp1", BillType.OpdBill);
        return getInstitutionFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    public List<Institution> getCreditCompanyFromBillsFromBillTypeAtomic(boolean lessThan) {
        String sql;
        HashMap hm;
        sql = "Select distinct(b.creditCompany) "
                + " From Bill b "
                + " where b.retired=false "
                + " and b.cancelled=false "
                + " and b.paymentMethod=:pm "
                + " and b.billTypeAtomic in :billTypeAtomics ";

        if (lessThan) {
            sql += " and ((abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))> :val) ";
        } else {
            sql += " and ((abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))< :val) ";
        }

        List<BillTypeAtomic> btas = billService.fetchBillTypeAtomicsForOpdFinance();

        hm = new HashMap();
        hm.put("val", 0.1);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("billTypeAtomics", btas);
        return getInstitutionFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    public List<Institution> getCreditCompanyFromBillsPharmacy(boolean lessThan) {
        String sql;
        HashMap hm;
        sql = "Select distinct(b.toInstitution) "
                + " From BilledBill b "
                + " where b.retired=false "
                + " and b.cancelled=false "
                + " and b.paymentMethod=:pm "
                + " and b.billType in :tp1 "
                + " and b.toStaff is null ";

        if (lessThan) {
            sql += " and ((b.netTotal-(coalesce(b.refundAmount,0)+coalesce(b.paidAmount,0)+coalesce(b.writtenOffAmount,0)))> :val) ";
        } else {
            sql += " and ((b.netTotal-(coalesce(b.refundAmount,0)+coalesce(b.paidAmount,0)+coalesce(b.writtenOffAmount,0)))< :val) ";
        }

        hm = new HashMap();
        hm.put("val", 0.1);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("tp1", Arrays.asList(BillType.PharmacyWholeSale, BillType.PharmacySale));
        return getInstitutionFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    public List<Institution> getDealorFromReturnBills() {
        String sql;
        HashMap hm;
        sql = "Select distinct(b.toInstitution) "
                + " From BilledBill b "
                + " where b.retired=false "
                + " and b.cancelled=false "
                + " and b.paymentMethod=:pm "
                + " and (b.billType=:tp1 or b.billType=:tp2)"
                + " order by b.toInstitution.name  ";
        hm = new HashMap();
        hm.put("pm", PaymentMethod.Credit);
        hm.put("tp1", BillType.PharmacyGrnReturn);
        hm.put("tp2", BillType.PurchaseReturn);
        return getInstitutionFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    public List<Institution> getDealorFromReturnBills(List<BillType> billTypes) {
        String sql;
        HashMap hm;
        sql = "Select distinct(b.toInstitution) "
                + " From BilledBill b "
                + " where b.retired=false "
                + " and b.cancelled=false "
                + " and b.paymentMethod=:pm "
                + " and b.billType in :bts "
                + " order by b.toInstitution.name  ";
        hm = new HashMap();
        hm.put("pm", PaymentMethod.Credit);
        hm.put("bts", billTypes);
        return getInstitutionFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    public List<Bill> getBills(Institution institution, List<BillType> billTypes) {
        String sql;
        HashMap hm = new HashMap();
        sql = "Select b From BilledBill b "
                + " where b.retired=false "
                + " and b.cancelled=false  "
                + " and b.paymentMethod=:pm "
                + " and b.createdAt is not null "
                + " and ((abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))> :val) "
                + " and (b.fromInstitution=:ins ) "
                + " and b.billType in :bts";

        hm.put("val", 0.1);
        hm.put("ins", institution);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("bts", billTypes);
        return getBillFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    public List<Bill> getCreditBills(Institution institution, boolean lessThan) {
        String sql;
        HashMap hm = new HashMap();
        sql = "Select b From BilledBill b "
                + " where b.retired=false "
                + " and b.cancelled=false "
                + " and b.paymentMethod=:pm "
                + " and b.createdAt is not null "
                + " and(b.creditCompany=:ins ) "
                + " and b.billType=:tp1";

        if (lessThan) {
            sql += " and ((abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))> :val) ";
        } else {
            sql += " and ((abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))< :val) ";
        }

        hm.put("val", 0.1);
        hm.put("ins", institution);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("tp1", BillType.OpdBill);
        return getBillFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    /**
     * Credit OPD finance bills of one company that still have a due, for OPD Due
     * Age. Same bill set and rule as OPD Due Search (getCreditPayments, #16982):
     * bill types from fetchBillTypeAtomicsForOpdFinance, no cancelled or negative
     * bills, due = netTotal - (refundAmount + paidAmount) above 0.1. No date range:
     * the age buckets cover every open bill.
     */
    public List<Bill> getOutstandingOpdFinanceCreditBills(Institution creditCompany) {
        String jpql = "Select b From Bill b"
                + " where b.retired=false "
                + " and b.cancelled=false "
                + " and b.netTotal>0 "
                + " and (b.netTotal-(coalesce(b.refundAmount,0)+coalesce(b.paidAmount,0)+coalesce(b.writtenOffAmount,0)))>:val "
                + " and b.createdAt is not null "
                + " and b.creditCompany=:cc "
                + " and b.paymentMethod=:pm "
                + " and b.billTypeAtomic in :billTypeAtomics ";
        HashMap params = new HashMap();
        params.put("cc", creditCompany);
        params.put("pm", PaymentMethod.Credit);
        params.put("billTypeAtomics", billService.fetchBillTypeAtomicsForOpdFinance());
        params.put("val", 0.1);
        return getBillFacade().findByJpql(jpql, params, TemporalType.TIMESTAMP);
    }

    // Fully settled OPD credit bills: refunds and settlements are kept on the credit batch
    // bill, so "settled" is net total less refunds less settlements, never the stored
    // balance (#25465, same rule as OPD Due Search #25463).
    private static final String SETTLED_OPD_FINANCE_CREDIT_WHERE = " where b.retired=false "
            + " and b.cancelled=false "
            + " and b.netTotal>0 "
            + " and (b.netTotal-(coalesce(b.refundAmount,0)+coalesce(b.paidAmount,0)+coalesce(b.writtenOffAmount,0)))<=:val "
            + " and b.createdAt between :frm and :to "
            + " and b.paymentMethod=:pm "
            + " and b.billTypeAtomic in :billTypeAtomics ";

    public List<Institution> getCreditCompaniesWithSettledOpdFinanceBills(Date fromDate, Date toDate) {
        String jpql = "Select distinct b.creditCompany From Bill b"
                + SETTLED_OPD_FINANCE_CREDIT_WHERE
                + " and b.creditCompany is not null ";
        HashMap params = settledOpdFinanceCreditParams(fromDate, toDate);
        List<Institution> companies = new ArrayList<>(getInstitutionFacade().findByJpql(jpql, params, TemporalType.TIMESTAMP));
        companies.sort(java.util.Comparator.comparing(Institution::getName,
                java.util.Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        return companies;
    }

    public List<Bill> getSettledOpdFinanceCreditBills(Institution creditCompany, Date fromDate, Date toDate) {
        String jpql = "Select b From Bill b"
                + SETTLED_OPD_FINANCE_CREDIT_WHERE
                + " and b.creditCompany=:cc "
                + " order by b.createdAt ";
        HashMap params = settledOpdFinanceCreditParams(fromDate, toDate);
        params.put("cc", creditCompany);
        return getBillFacade().findByJpql(jpql, params, TemporalType.TIMESTAMP);
    }

    private HashMap settledOpdFinanceCreditParams(Date fromDate, Date toDate) {
        HashMap params = new HashMap();
        params.put("frm", fromDate);
        params.put("to", toDate);
        params.put("pm", PaymentMethod.Credit);
        params.put("billTypeAtomics", billService.fetchBillTypeAtomicsForOpdFinance());
        params.put("val", 0.1);
        return params;
    }

    public List<Bill> getCreditBillsPharmacy(Institution institution, boolean lessThan) {
        String sql;
        HashMap hm = new HashMap();
        sql = "Select b From BilledBill b "
                + " where b.retired=false "
                + " and b.cancelled=false "
                + " and b.paymentMethod=:pm "
                + " and b.createdAt is not null "
                + " and b.toInstitution=:ins "
                + " and b.billType in :tps "
                + " and b.toStaff is null ";

        if (lessThan) {
            sql += " and ((b.netTotal-(coalesce(b.refundAmount,0)+coalesce(b.paidAmount,0)+coalesce(b.writtenOffAmount,0)))> :val) ";
        } else {
            sql += " and ((b.netTotal-(coalesce(b.refundAmount,0)+coalesce(b.paidAmount,0)+coalesce(b.writtenOffAmount,0)))< :val) ";
        }

        hm.put("val", 0.1);
        hm.put("ins", institution);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("tps", Arrays.asList(BillType.PharmacyWholeSale, BillType.PharmacySale));
        return getBillFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    public List<Institution> getDealorFromBills(Date frmDate, Date toDate, List<BillType> billTypes) {
        String sql;
        HashMap hm;
        sql = "Select distinct(b.fromInstitution) "
                + " From BilledBill b "
                + " where b.retired=false "
                + " and b.cancelled=false "
                + " and b.paymentMethod=:pm "
                + " and ((abs(b.netTotal)-(abs(b.paidAmount)+coalesce(b.writtenOffAmount,0)))> :val) "
                + " and b.createdAt between :frm and :to "
                + " and b.billType in :bts";
        hm = new HashMap();
        hm.put("frm", frmDate);
        hm.put("to", toDate);
        hm.put("val", 0.1);
        hm.put("pm", PaymentMethod.Credit);
        hm.put("bts", billTypes);
        return getInstitutionFacade().findByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    // Add business logic below. (Right-click in editor and choose
    // "Insert Code > Add Business Method")
    public BillItemFacade getBillItemFacade() {
        return billItemFacade;
    }

    public void setBillItemFacade(BillItemFacade billItemFacade) {
        this.billItemFacade = billItemFacade;
    }

    public InstitutionFacade getInstitutionFacade() {
        return institutionFacade;
    }

    public void setInstitutionFacade(InstitutionFacade institutionFacade) {
        this.institutionFacade = institutionFacade;
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public PatientEncounterFacade getPatientEncounterFacade() {
        return patientEncounterFacade;
    }

    public void setPatientEncounterFacade(PatientEncounterFacade patientEncounterFacade) {
        this.patientEncounterFacade = patientEncounterFacade;
    }

}
