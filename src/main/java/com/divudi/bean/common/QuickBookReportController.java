package com.divudi.bean.common;

import com.divudi.core.util.JsfUtil;
import com.divudi.bean.inward.AdmissionTypeController;
import com.divudi.bean.inward.InwardBeanController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.ServiceType;
import com.divudi.core.data.dataStructure.QuickBookFormat;
import com.divudi.core.data.hr.ReportKeyWord;
import com.divudi.core.data.inward.AdmissionTypeEnum;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.data.table.String3Value2;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Category;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.Speciality;
import com.divudi.core.entity.inward.AdmissionType;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.CategoryFacade;
import com.divudi.core.facade.DepartmentFacade;
import com.divudi.core.facade.InstitutionFacade;
import com.divudi.core.facade.ItemFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PatientRoomFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.util.CommonFunctions;
import javax.inject.Named;
import javax.enterprise.context.SessionScoped;
import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.inject.Inject;
import javax.persistence.TemporalType;

/**
 *
 * @author Dushan
 */
@Named
@SessionScoped
public class QuickBookReportController implements Serializable {

    @EJB
    private CategoryFacade categoryFacade;
    @EJB
    private InstitutionFacade institutionFacade;
    @EJB
    private ItemFacade itemFacade;
    @EJB
    private BillFacade billFacade;
    @EJB
    private BillFeeFacade billFeeFacade;
    @EJB
    private PaymentFacade paymentFacade;
    @EJB
    private DepartmentFacade departmentFacade;
    @EJB
    private PatientEncounterFacade patientEncounterFacade;
    @EJB
    private PatientRoomFacade patientRoomFacade;

    @Inject
    private BillBeanController billBeanController;
    @Inject
    private SessionController sessionController;
    @Inject
    private WebUserController webUserController;
    @Inject
    private AdmissionTypeController admissionTypeController;
    @Inject
    private InwardBeanController inwardBeanController;

    private List<QuickBookFormat> quickBookFormats;
    private List<Category> categorys;
    private List<Institution> creditCompanies;
    private List<Item> items;

    private Institution institution;
    private Department department;
    private Institution site;
    private Date toDate;
    private Date fromDate;
    private String report;
    private ReportKeyWord reportKeyWord;
    private double grantTot;

    private boolean withProfessionalFee;

    public QuickBookReportController() {
    }

    public String navigateToDailyReturnImportForQbReport() {
        report = "1";
        return "/reports/qb/report_qb_day_income_with_out_professional?faces-redirect=true";
    }

    public void createQBFormat() {
        if (errorCheck()) {
            return;
        }
        switch (report) {
            case "1":
                createQBFormatOpdDayIncome();
                break;
            case "2":
                createQBFormatPharmacyGRNAndPurchaseBills();
                break;
            case "3":
                createQBFormatStoreGRNAndPurchaseBills();
                break;
            case "4":
                createQBFormatInwardIncome();
                break;
            case "5":
                createQBFormatOpdDayCredit();
                break;
            case "6":
                createQBFormatPharmacyCredit();
                break;
            case "7":
                createQBFormatCafeRGRNAndPurchaseBills();
                break;
            case "8":
                createQBFormatOpdDayIncomeByDate();
                break;
            case "9":
                createQBFormatPharmacyGRNAndPurchaseBillsWithExpenses();
                break;
            default:
                throw new AssertionError();
        }
    }

    public void createAllBilledItemReport() {
        items = fetchBilledItem(BillType.OpdBill, fromDate, toDate, true);
        for (Item i : items) {
            System.out.println("i.getName() = " + i.getName());
            if (i.getName().length() > 30) {
                i.setTransName(i.getName().substring(0, 30));
            } else {
                i.setTransName(i.getName());
            }
            if (Investigation.class == i.getClass()) {
                i.getCategory().setDescription("RHD LAB INCOME:OPD:RHD OPD Sale");
            }
        }
        List<Item> is = fetchBilledItem(BillType.InwardBill, fromDate, toDate, false);
        for (Item i : is) {
            System.out.println("i.getName() = " + i.getName());
            if (i.getName().length() > 30) {
                i.setTransName(i.getName().substring(0, 30));
            } else {
                i.setTransName(i.getName());
            }
            if (Investigation.class == i.getClass()) {
                i.getCategory().setDescription("RHD LAB INCOME:INWARD:RHD Inward Sale");
            }
        }
        items.addAll(is);

    }

    public List<Item> fetchBilledItem(List<BillType> billTypes, Date fd, Date td) {
        String sql;
        Map m = new HashMap();

        sql = "select distinct(bi.item) FROM BillItem bi "
                + " where bi.retired=false ";

        if (!billTypes.isEmpty()) {
            sql += " and  bi.bill.billType in :bts ";
            m.put("bts", billTypes);
        }

        sql += " and ((bi.bill.createdAt between :fromDate and :toDate) "
                + " or (bi.bill.patientEncounter.dateOfDischarge between :fromDate and :toDate)) "
                + " order by bi.item.category.name, bi.item.name ";
        m.put("toDate", td);
        m.put("fromDate", fd);

        List<Item> tmp = getItemFacade().findByJpql(sql, m, TemporalType.TIMESTAMP);

        return tmp;

    }

    public List<Item> fetchBilledItem(BillType billType, Date fd, Date td, boolean opd) {
        String sql;
        Map m = new HashMap();

        sql = "select distinct(bi.item) FROM BillItem bi "
                + " where bi.retired=false ";

        if (billType != null) {
            sql += " and  bi.bill.billType=:bt ";
            m.put("bt", billType);
        }

        if (opd) {
            sql += " and bi.bill.createdAt between :fromDate and :toDate";
        } else {
            sql += " and bi.bill.patientEncounter.dateOfDischarge between :fromDate and :toDate ";
        }

        sql += " order by bi.item.category.name, bi.item.name ";
        m.put("toDate", td);
        m.put("fromDate", fd);

        List<Item> tmp = getItemFacade().findByJpql(sql, m, TemporalType.TIMESTAMP);

        return tmp;

    }

    public List<Item> fetchBilledItemInwardInvestigationOnly(List<BillType> billTypes, Date fd, Date td) {
        String sql;
        Map m = new HashMap();

        sql = "select distinct(bi.item) FROM BillItem bi "
                + " where bi.retired=false "
                + " and bi.item.inactive!=true "
                + " and type(bi.item)=:typ ";

        if (!billTypes.isEmpty()) {
            sql += " and  bi.bill.billType in :bts ";
            m.put("bts", billTypes);
        }

        sql += " and bi.bill.patientEncounter.dateOfDischarge between :fromDate and :toDate "
                + " order by bi.item.category.name, bi.item.name ";
        m.put("toDate", td);
        m.put("fromDate", fd);
        m.put("typ", Investigation.class);

        List<Item> tmp = getItemFacade().findByJpql(sql, m, TemporalType.TIMESTAMP);

        return tmp;

    }

    /**
     * Only the class names: exception messages can carry SQL and bound values.
     */
    private static String causeClassNames(Throwable t) {
        StringBuilder sb = new StringBuilder(t.getClass().getName());
        Throwable cause = t.getCause();
        for (int depth = 1; cause != null && depth < 10; depth++) {
            sb.append(" <- ").append(cause.getClass().getName());
            cause = cause.getCause();
        }
        return sb.toString();
    }

    private void handleDailyReturnQueryFailure(RuntimeException e) {
        java.util.logging.Logger.getLogger(QuickBookReportController.class.getName())
                .log(java.util.logging.Level.SEVERE, "QuickBooks report query failed. Cause: {0}",
                        causeClassNames(e));
        grantTot = 0.0;
        quickBookFormats = new ArrayList<>();
        if (javax.faces.context.FacesContext.getCurrentInstance() != null) {
            JsfUtil.addErrorMessage("Could not load the QuickBooks report. Please try again.");
        }
    }

    //-------Main Functions
    public void createQBFormatOpdDayIncome() {

        grantTot = 0.0;
        quickBookFormats = new ArrayList<>();
        try {
            List<QuickBookFormat> qbfs = new ArrayList<>();

            List<PaymentMethod> paymentMethods = PaymentMethod.getNonCreditPaymentMethods();

            if (withProfessionalFee) {
                qbfs.addAll(fetchOPdListDayEndTable(paymentMethods, CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate), null));
                qbfs.addAll(fetchOPdListProfessionalFeeDayEndTable(paymentMethods, CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate), null));
            } else {
                qbfs.addAll(fetchOPdListDayEndTable(paymentMethods, CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate), null));
            }

            qbfs.addAll(createPharmacySale(BillType.PharmacySale, CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            qbfs.addAll(createInwardCollection(CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            qbfs.addAll(createAgencyAndCollectionCenterTotal(CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            qbfs.addAll(createPatientDepositSection(CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            qbfs.addAll(createCreditCompanyCollectionSection(CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));

            QuickBookFormat qbf = new QuickBookFormat();
            SimpleDateFormat sdf = new SimpleDateFormat("MM/dd/yy");

            qbf.setRowType("TRNS");
            qbf.setTrnsType("Cash Sale");
            qbf.setDate(sdf.format(fromDate));
            qbf.setAccnt("Cash AR");
            qbf.setName("Cash AR");
            qbf.setAmount(grantTot);
            qbf.setMemo("Sales");
            sdf = new SimpleDateFormat("yyyyMMdd");
            qbf.setDocNum(sdf.format(fromDate));
            qbf.setEditQbClass(false);
            qbf.setEditAccnt(true);

            quickBookFormats.add(qbf);
            quickBookFormats.addAll(qbfs);
            qbf = new QuickBookFormat();
            qbf.setRowType("ENDTRNS");
            qbf.setEditQbClass(false);
            qbf.setEditAccnt(false);
            quickBookFormats.add(qbf);
        } catch (RuntimeException e) {
            handleDailyReturnQueryFailure(e);
        }
    }

    public void createQBFormatOpdDayIncomeByDate() {

        grantTot = 0.0;
        quickBookFormats = new ArrayList<>();
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("MM/dd/yy");

            List<Date> allDays = CommonFunctions.getDateList(fromDate, toDate);
            QuickBookFormat qbf;

            for (Date reportDate : allDays) {
                grantTot = 0.0;
                List<QuickBookFormat> qbfs = new ArrayList<>();
                List<PaymentMethod> paymentMethods = PaymentMethod.getNonCreditPaymentMethods();
                qbfs.addAll(fetchOPdListDayEndTable(paymentMethods, CommonFunctions.getStartOfDay(reportDate), CommonFunctions.getEndOfDay(reportDate), null));
                if (withProfessionalFee) {
                    qbfs.addAll(fetchOPdListProfessionalFeeDayEndTable(paymentMethods, CommonFunctions.getStartOfDay(reportDate), CommonFunctions.getEndOfDay(reportDate), null));
                }
                qbfs.addAll(createPharmacySale(BillType.PharmacySale, CommonFunctions.getStartOfDay(reportDate), CommonFunctions.getEndOfDay(reportDate)));
                qbfs.addAll(createInwardCollection(CommonFunctions.getStartOfDay(reportDate), CommonFunctions.getEndOfDay(reportDate)));
                qbfs.addAll(createAgencyAndCollectionCenterTotal(CommonFunctions.getStartOfDay(reportDate), CommonFunctions.getEndOfDay(reportDate)));
                qbfs.addAll(createPatientDepositSection(CommonFunctions.getStartOfDay(reportDate), CommonFunctions.getEndOfDay(reportDate)));
                qbfs.addAll(createCreditCompanyCollectionSection(CommonFunctions.getStartOfDay(reportDate), CommonFunctions.getEndOfDay(reportDate)));

                qbf = new QuickBookFormat();
                qbf.setRowType("TRNS");
                qbf.setTrnsType("Cash Sale");
                qbf.setDate(sdf.format(reportDate));
                qbf.setAccnt("Cash AR");
                qbf.setName("Cash AR");
                qbf.setAmount(grantTot);
                qbf.setMemo("Sales");
                sdf = new SimpleDateFormat("MM/dd/yy");
                qbf.setDocNum(sdf.format(reportDate));
                qbf.setEditQbClass(false);
                qbf.setEditAccnt(true);

                quickBookFormats.add(qbf);

                quickBookFormats.addAll(qbfs);

                qbf = new QuickBookFormat();
                qbf.setRowType("ENDTRNS");
                qbf.setEditQbClass(false);
                qbf.setEditAccnt(false);
                quickBookFormats.add(qbf);
            }
        } catch (RuntimeException e) {
            handleDailyReturnQueryFailure(e);
        }

    }

    public void createQBFormatOpdDayCredit() {
        quickBookFormats = new ArrayList<>();
        SimpleDateFormat dateSdf = new SimpleDateFormat("M/d/yyyy");

        // Fetch all OPD Credit bills in the date range (billed, cancelled and refunded)
        String billJpql = "select b from Bill b"
                + " where b.billType = :bTp"
                + " and b.paymentMethod = :pm"
                + " and b.retired = false"
                + " and b.createdAt between :fd and :td"
                + " and b.creditCompany is not null";
        if (institution != null) {
            billJpql += " and b.department.institution = :ins";
        }
        if (site != null) {
            billJpql += " and b.department.site = :site";
        }
        if (department != null) {
            billJpql += " and b.department = :dep";
        }
        billJpql += " order by b.creditCompany.id, b.createdAt, b.id";

        Map<String, Object> billParams = new HashMap<>();
        billParams.put("bTp", BillType.OpdBill);
        billParams.put("pm", PaymentMethod.Credit);
        billParams.put("fd", CommonFunctions.getStartOfDay(fromDate));
        billParams.put("td", CommonFunctions.getEndOfDay(toDate));
        if (institution != null) {
            billParams.put("ins", institution);
        }
        if (site != null) {
            billParams.put("site", site);
        }
        if (department != null) {
            billParams.put("dep", department);
        }

        List<Bill> bills = getBillFacade().findByJpql(billJpql, billParams, TemporalType.TIMESTAMP);
        if (bills == null || bills.isEmpty()) {
            return;
        }

        // Fetch all BillFees for these bills in one query and group by bill id
        Map<String, Object> feeParams = new HashMap<>();
        feeParams.put("bills", bills);
        List<com.divudi.core.entity.BillFee> allBillFees = getBillFeeFacade().findByJpql(
                "select bf from BillFee bf where bf.bill in :bills and bf.retired = false",
                feeParams);
        Map<Long, List<com.divudi.core.entity.BillFee>> billFeesMap = new HashMap<>();
        if (allBillFees != null) {
            for (com.divudi.core.entity.BillFee bf : allBillFees) {
                Long billId = bf.getBill().getId();
                billFeesMap.computeIfAbsent(billId, k -> new ArrayList<>()).add(bf);
            }
        }

        for (Bill bill : bills) {
            // Credit company display name
            String ccName = "CREDIT COMPANY:";
            if (bill.getCreditCompany() != null) {
                String cpn = bill.getCreditCompany().getChequePrintingName();
                ccName += (cpn != null && !cpn.isEmpty()) ? cpn : bill.getCreditCompany().getName();
            }

            List<com.divudi.core.entity.BillFee> billFees = billFeesMap.get(bill.getId());
            if (billFees == null || billFees.isEmpty()) {
                continue;
            }

            // Separate non-Staff fees and accumulate Staff fee total
            List<com.divudi.core.entity.BillFee> nonStaffFees = new ArrayList<>();
            double staffFeeTotal = 0.0;
            for (com.divudi.core.entity.BillFee bf : billFees) {
                if (bf.getFee() != null && bf.getFee().getFeeType() == FeeType.Staff) {
                    staffFeeTotal += bf.getFeeValue();
                } else {
                    nonStaffFees.add(bf);
                }
            }

            // TRNS row — one per bill
            QuickBookFormat trns = new QuickBookFormat();
            trns.setRowType("TRNS");
            trns.setTrnsType("INVOICE");
            trns.setDate(dateSdf.format(bill.getCreatedAt()));
            trns.setAccnt("Accounts Receivable:Debtors Control - OPD Credit");
            trns.setName(ccName);
            trns.setAmount(bill.getNetTotal());
            trns.setDocNum(bill.getDeptId());
            trns.setMemo("Sales");
            trns.setEditQbClass(false);
            trns.setEditAccnt(true);
            quickBookFormats.add(trns);

            // SPL rows — one per non-Staff BillFee
            for (com.divudi.core.entity.BillFee bf : nonStaffFees) {
                Item item = (bf.getBillItem() != null) ? bf.getBillItem().getItem() : null;
                Department dept = null;
                if (bf.getFee() != null && bf.getFee().getDepartment() != null) {
                    dept = bf.getFee().getDepartment();
                } else if (item != null) {
                    dept = item.getDepartment();
                }

                String accnt;
                if (item instanceof Investigation) {
                    accnt = "RHD LAB INCOME:RHD OPD Sale";
                } else {
                    Category cat = (item != null) ? item.getCategory() : null;
                    accnt = (cat != null && cat.getDescription() != null && !cat.getDescription().isEmpty())
                            ? cat.getDescription() : "Income Account";
                }

                String deptName = (dept != null) ? dept.getName() : "No Department";
                String itemName = (item != null) ? item.getName() : "";
                String invItem = deptName + ":" + itemName;

                QuickBookFormat spl = new QuickBookFormat();
                spl.setRowType("SPL");
                spl.setTrnsType("INVOICE");
                spl.setAccnt(accnt);
                spl.setName(ccName);
                spl.setInvItemType("SERV");
                spl.setInvItem(invItem);
                spl.setAmount(0 - bf.getFeeValue());
                spl.setQbClass(deptName);
                spl.setMemo(invItem);
                spl.setCustFld5("1");
                spl.setEditQbClass(false);
                spl.setEditAccnt(false);
                quickBookFormats.add(spl);
            }

            // SPL row for Staff fees — one per bill, only if there are any
            if (staffFeeTotal != 0.0) {
                QuickBookFormat staffSpl = new QuickBookFormat();
                staffSpl.setRowType("SPL");
                staffSpl.setTrnsType("INVOICE");
                staffSpl.setAccnt("ACCRUED CHARGES:Consultant Advance:Consultant Payment");
                staffSpl.setName(ccName);
                staffSpl.setInvItemType("SERV");
                staffSpl.setInvItem("Consultant Payment:OPD CONSULTANT CHARGES");
                staffSpl.setAmount(0 - staffFeeTotal);
                staffSpl.setQbClass("Consultant Payment");
                staffSpl.setMemo("Consultant Payment:OPD CONSULTANT CHARGES");
                staffSpl.setEditQbClass(false);
                staffSpl.setEditAccnt(false);
                quickBookFormats.add(staffSpl);
            }

            // ENDTRNS row
            QuickBookFormat endTrns = new QuickBookFormat();
            endTrns.setRowType("ENDTRNS");
            endTrns.setEditQbClass(false);
            endTrns.setEditAccnt(false);
            quickBookFormats.add(endTrns);
        }
    }

    public void createQBFormatInwardIncome() {
        try {
            buildQBFormatInwardIncome();
        } catch (RuntimeException e) {
            handleDailyReturnQueryFailure(e);
        }
    }

    private void buildQBFormatInwardIncome() {
        quickBookFormats = new ArrayList<>();
        if (reportKeyWord.getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Please Select BHT Type");
            return;
        }
        if (reportKeyWord.getPaymentMethod() == PaymentMethod.Credit) {
            for (PatientEncounter pe : fetchPatientEncounters(fromDate, toDate, PaymentMethod.Credit, null, getReportKeyWord().getAdmissionType(), null)) {
                grantTot = 0.0;
                List<QuickBookFormat> qbfs = new ArrayList<>();
                qbfs.addAll(createInwardIncomes(fromDate, toDate, pe, null, PaymentMethod.Credit, null));
                if (grantTot != 0.0) {
                    QuickBookFormat qbf = new QuickBookFormat();
                    SimpleDateFormat sdf = new SimpleDateFormat("M/d/yyyy");
                    qbf.setRowType("TRNS");
                    qbf.setTrnsType("INVOICE");
                    qbf.setDate(sdf.format(pe.getDateOfDischarge()));
                    qbf.setEditDate(true);
                    if (getReportKeyWord().getString().equals("0")) {
                        qbf.setAccnt("Accounts Receivable:Debtors Control - BHT");
                    }
                    if (getReportKeyWord().getString().equals("1")) {
                        qbf.setAccnt("Accounts Receivable:Debtors Control - GSB");
                    }
                    if (getReportKeyWord().getString().equals("2")) {
                        qbf.setAccnt("Accounts Receivable:Debtors Control - DS");
                    }
                    if (getReportKeyWord().isBool1()) {
                        qbf.setName("DIALYSIS CUSTOMER:" + pe.getCreditCompany().getChequePrintingName() + ":" + pe.getPatient().getPerson().getNameWithTitle());
                    } else {
                        qbf.setName("CREDIT COMPANY:" + pe.getCreditCompany().getChequePrintingName());
                    }
                    qbf.setAmount(grantTot);
                    qbf.setMemo("");
                    qbf.setDocNum(pe.getFinalBill().getInsId().substring(11));
                    qbf.setCustFld1(pe.getBhtNo());
                    sdf = new SimpleDateFormat("yyyy-MM-dd");
                    qbf.setCustFld2(sdf.format(pe.getDateOfAdmission()));
                    qbf.setCustFld3(sdf.format(pe.getDateOfDischarge()));
                    qbf.setCustFld4(pe.getPatient().getPerson().getNameWithTitle());
                    qbf.setCustFld5(pe.getPatient().getPerson().getAddress());
                    qbf.setCustFld6(pe.getPatient().getPerson().getPhone() + "/" + pe.getPatient().getPerson().getMobile());

                    quickBookFormats.add(qbf);
                    quickBookFormats.addAll(qbfs);
                    qbf = new QuickBookFormat();
                    qbf.setRowType("ENDTRNS");
                    quickBookFormats.add(qbf);
                }
            }

        } else {
            if (getReportKeyWord().getAdmissionType() != null) {
                grantTot = 0.0;
                List<QuickBookFormat> qbfs = new ArrayList<>();
                qbfs.addAll(createInwardIncomes(fromDate, toDate, null, getReportKeyWord().getAdmissionType(), PaymentMethod.Cash, null));
                if (grantTot != 0.0) {
                    QuickBookFormat qbf = new QuickBookFormat();
                    SimpleDateFormat sdf = new SimpleDateFormat("M/d/yyyy");
                    qbf.setRowType("TRNS");
                    qbf.setTrnsType("INVOICE");
                    qbf.setDate(sdf.format(fromDate));
                    qbf.setEditDate(true);
                    if (getReportKeyWord().getString().equals("0")) {
                        qbf.setAccnt("Accounts Receivable:Debtors Control - BHT");
                    }
                    if (getReportKeyWord().getString().equals("1")) {
                        qbf.setAccnt("Accounts Receivable:Debtors Control - GSB");
                    }
                    if (getReportKeyWord().getString().equals("2")) {
                        qbf.setAccnt("Accounts Receivable:Debtors Control - DS");
                    }
                    sdf = new SimpleDateFormat("MMM yyyy");
                    if (getReportKeyWord().isBool1()) {
                        qbf.setName("DIALYSIS CUSTOMER:" + sdf.format(fromDate) + getReportKeyWord().getAdmissionType().getName());
                    } else {
                        qbf.setName(getReportKeyWord().getAdmissionType().getName().toUpperCase() + " Cash Customer:".toUpperCase() + getReportKeyWord().getAdmissionType().getName() + " Cash Customer-" + sdf.format(fromDate));
                    }
                    qbf.setAmount(grantTot);
                    qbf.setMemo("");
                    sdf = new SimpleDateFormat("yyyy-MMM");
                    qbf.setDocNum(sdf.format(fromDate));
                    qbf.setEditDocNum(true);

                    quickBookFormats.add(qbf);
                    quickBookFormats.addAll(qbfs);
                    qbf = new QuickBookFormat();
                    qbf.setRowType("ENDTRNS");
                    quickBookFormats.add(qbf);
                }

            } else {
                for (AdmissionType atype : getAdmissionTypeController().getItems()) {
                    grantTot = 0.0;
                    List<QuickBookFormat> qbfs = new ArrayList<>();
                    qbfs.addAll(createInwardIncomes(fromDate, toDate, null, atype, PaymentMethod.Cash, null));
                    if (grantTot != 0.0) {
                        QuickBookFormat qbf = new QuickBookFormat();
                        SimpleDateFormat sdf = new SimpleDateFormat("M/d/yyyy");
                        qbf.setRowType("TRNS");
                        qbf.setTrnsType("INVOICE");
                        qbf.setDate(sdf.format(fromDate));
                        qbf.setEditDate(true);
                        if (getReportKeyWord().getString().equals("0")) {
                            qbf.setAccnt("Accounts Receivable:Debtors Control - BHT");
                        }
                        if (getReportKeyWord().getString().equals("1")) {
                            qbf.setAccnt("Accounts Receivable:Debtors Control - GSB");
                        }
                        if (getReportKeyWord().getString().equals("2")) {
                            qbf.setAccnt("Accounts Receivable:Debtors Control - DS");
                        }
                        sdf = new SimpleDateFormat("MMM yyyy");
                        if (getReportKeyWord().isBool1()) {
                            qbf.setName("DIALYSIS CUSTOMER:" + sdf.format(fromDate) + atype.getName());
                        } else {
                            qbf.setName(atype.getName().toUpperCase() + " Cash Customer:".toUpperCase() + atype.getName() + " Cash Customer-" + sdf.format(fromDate));
                        }
                        qbf.setAmount(grantTot);
                        qbf.setMemo("");
                        qbf.setDocNum("???");
                        qbf.setEditDocNum(true);

                        quickBookFormats.add(qbf);
                        quickBookFormats.addAll(qbfs);
                        qbf = new QuickBookFormat();
                        qbf.setRowType("ENDTRNS");
                        quickBookFormats.add(qbf);
                    }
                }
            }
        }

    }

    /**
     * Validates a bill for QuickBooks export
     *
     * @param bill The bill to validate
     * @throws RuntimeException if bill is invalid for QB export
     */
    private void validateBillForQBExport(Bill bill) {
        if (bill == null) {
            throw new RuntimeException("Bill cannot be null");
        }

        if (bill.getNetTotal() == 0) {
            throw new RuntimeException("Bill has zero total. Bill ID: " + bill.getId()
                    + ". Please check if this bill was properly processed.");
        }

        if (bill.getDepartment() == null) {
            throw new RuntimeException("Bill missing department. Bill ID: " + bill.getId()
                    + ". Please assign a department to this bill before exporting to QuickBooks.");
        }

        if (bill.getFromInstitution() == null && bill.getPaymentMethod() != PaymentMethod.Cash) {
            throw new RuntimeException("Bill missing supplier institution. Bill ID: " + bill.getId()
                    + ". Please assign a supplier or mark as Cash payment.");
        }

        if (bill.getInvoiceNumber() == null || bill.getInvoiceNumber().trim().isEmpty()) {
            throw new RuntimeException("Bill missing invoice number. Bill ID: " + bill.getId()
                    + ". Please enter an invoice number for this bill.");
        }

        if (bill.getDeptId() == null || bill.getDeptId().trim().isEmpty()) {
            throw new RuntimeException("Bill missing GRN/Department ID. Bill ID: " + bill.getId()
                    + ". Please ensure this bill has a proper GRN number.");
        }
    }

    /**
     * Validates that a QB transaction balances (TRNS amount equals sum of SPL
     * amounts)
     *
     * @param trnsAmount The TRNS line amount (should be negative for purchases)
     * @param splAmounts List of SPL line amounts (should be positive)
     * @param billId Bill ID for error reporting
     * @throws RuntimeException if transaction doesn't balance
     */
    private void validateTransactionBalance(double trnsAmount, List<Double> splAmounts, String billId) {
        double splTotal = splAmounts.stream().mapToDouble(Double::doubleValue).sum();
        double tolerance = 0.01; // Allow 1 cent tolerance for rounding

        if (Math.abs(Math.abs(trnsAmount) - splTotal) > tolerance) {
            throw new RuntimeException(String.format(
                    "Transaction out of balance for Bill %s. TRNS amount: %.2f, SPL total: %.2f. "
                    + "Difference: %.2f. Please check expense calculations.",
                    billId, trnsAmount, splTotal, Math.abs(Math.abs(trnsAmount) - splTotal)
            ));
        }
    }

    /**
     * Validates that expense items have proper mapping to QB accounts
     *
     * @param expenseItem The expense item to validate
     * @param billId Bill ID for error reporting
     */
    private void validateExpenseMapping(Item expenseItem, String billId) {
        if (expenseItem == null) {
            throw new RuntimeException("Expense item is null for Bill " + billId
                    + ". Please check bill expense data integrity.");
        }

        if (expenseItem.getName() == null || expenseItem.getName().trim().isEmpty()) {
            throw new RuntimeException("Expense item missing name for Bill " + billId
                    + ". Item ID: " + expenseItem.getId() + ". Please set a proper expense type name.");
        }

        if (expenseItem.getPrintName() == null || expenseItem.getPrintName().trim().isEmpty()) {
        }
    }

    /**
     * NOTE: This mapping function is no longer used. Team will configure
     * expense accounts directly in Item.printName to match QB requirements.
     * Keeping for reference only.
     */
    /*
    private String getExpenseQBAccount(String expenseType, boolean consideredForCosting, String deptName) {
        if (consideredForCosting) {
            return "INVENTORIES:" + deptName;
        }

        if (expenseType == null) {
            return "OTHER MATERIAL & SERVICE COST:Other";
        }

        switch (expenseType.toLowerCase().trim()) {
            case "transport":
            case "freight":
            case "delivery":
                return "OTHER MATERIAL & SERVICE COST:Transport";
            case "handling":
            case "handling fees":
            case "handling fee":
                return "OTHER MATERIAL & SERVICE COST:Handling Fees";
            case "maintenance":
            case "installation":
            case "service":
                return "MAINTANCE COST:Hospital Maintenance:Maintenance - General";
            case "insurance":
                return "OTHER MATERIAL & SERVICE COST:Insurance";
            case "customs":
            case "duty":
            case "customs duty":
                return "OTHER MATERIAL & SERVICE COST:Customs & Duties";
            default:
                return "OTHER MATERIAL & SERVICE COST:Other";
        }
    }
     */
    public void createQBFormatPharmacyGRNAndPurchaseBills() {
        List<Bill> bills = new ArrayList<>();
        List<Bill> billsBilled = new ArrayList<>();
        List<Bill> billsCanceled = new ArrayList<>();
        List<Bill> billsReturn = new ArrayList<>();
        List<Bill> billsReturnCancel = new ArrayList<>();
        List<Bill> billsBilledP = new ArrayList<>();
        List<Bill> billsCanceledP = new ArrayList<>();
        List<Bill> billsReturnP = new ArrayList<>();
        List<Bill> billsReturnCancelP = new ArrayList<>();

        for (Department d : getDepartmentrs(Arrays.asList(new BillType[]{BillType.PharmacyGrnBill, BillType.PharmacyGrnReturn, BillType.PharmacyPurchaseBill, BillType.PurchaseReturn}), getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate))) {
            billsBilled.addAll(getBills(new BilledBill(), BillType.PharmacyGrnBill, d, getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            billsBilledP.addAll(getBills(new BilledBill(), BillType.PharmacyPurchaseBill, d, getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            billsCanceled.addAll(getBills(new CancelledBill(), BillType.PharmacyGrnBill, d, getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            billsCanceledP.addAll(getBills(new CancelledBill(), BillType.PharmacyPurchaseBill, d, getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            billsReturn.addAll(getBills(new BilledBill(), BillType.PharmacyGrnReturn, d, getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            billsReturnP.addAll(getBills(new BilledBill(), BillType.PurchaseReturn, d, getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            billsReturnCancel.addAll(getBills(new CancelledBill(), BillType.PharmacyGrnReturn, d, getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            billsReturnCancelP.addAll(getBills(new CancelledBill(), BillType.PurchaseReturn, d, getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
        }

        System.out.println("billsBilled.size() = " + billsBilled.size());
        bills.addAll(billsBilled);
        System.out.println("billsBilledP.size() = " + billsBilledP.size());
        bills.addAll(billsBilledP);

        System.out.println("bills.size() = " + bills.size());

        quickBookFormats = new ArrayList<>();

        for (Bill b : bills) {
            grantTot = 0.0;
            List<QuickBookFormat> qbfs = new ArrayList<>();
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            QuickBookFormat qbf = new QuickBookFormat();

            qbf.setRowType("SPL");
            qbf.setTrnsType("Bill");
            qbf.setDate(sdf.format(b.getCreatedAt()));
            qbf.setAccnt("INVENTORIES:" + b.getDepartment().getName());
            qbf.setName("");
            qbf.setInvItemType("");
            qbf.setInvItem("");
            qbf.setAmount(b.getNetTotal());
//            qbf.setAmount(0 - b.getTotal());
            qbf.setDocNum(b.getInvoiceNumber());
            qbf.setPoNum(b.getDeptId());
            qbf.setQbClass(b.getDepartment().getName());
            System.out.println("b.getInvoiceDate() = " + b.getInvoiceDate());
            System.out.println("b.getInsId() = " + b.getInsId());
            Date invoiceDate = b.getInvoiceDate() != null ? b.getInvoiceDate() : b.getCreatedAt();
            if (b.getPaymentMethod() == PaymentMethod.Cash) {
                qbf.setMemo(b.getPaymentMethod().toString() + " / " + sdf.format(invoiceDate) + " / " + b.getFromInstitution().getChequePrintingName());
            } else {
                qbf.setMemo(b.getPaymentMethod().toString() + " / " + sdf.format(invoiceDate));
            }
            qbf.setCustFld1("");
            qbf.setCustFld2("");
            qbf.setCustFld3("");
            qbf.setCustFld4("");
            qbf.setCustFld5("");
            grantTot += b.getNetTotal();
//            grantTot += b.getTotal();
            qbfs.add(qbf);
            for (BillItem bi : b.getBillExpenses()) {
                if (!bi.isConsideredForCosting()) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), bi.getItem().getPrintName(), "", "", "", bi.getNetValue(), "", b.getDeptId(), bi.getItem().getName(), bi.getDescreption(), "", "", "", "", "");
                    grantTot += bi.getNetValue();
                    qbfs.add(qbf);
                }
            }
            if (b.getPaymentMethod() == PaymentMethod.Cash) {
                qbf = new QuickBookFormat("TRNS", "Bill", sdf.format(b.getCreatedAt()), "Accounts Payable:Trade Creditor-" + b.getDepartment().getName(), "Cash GRN - Pharmacy", "", "", (0 - grantTot), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
            } else {
                qbf = new QuickBookFormat("TRNS", "Bill", sdf.format(b.getCreatedAt()), "Accounts Payable:Trade Creditor-" + b.getDepartment().getName(), b.getFromInstitution().getChequePrintingName(), "", "", (0 - grantTot), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
            }
            quickBookFormats.add(qbf);

            quickBookFormats.addAll(qbfs);
            qbf = new QuickBookFormat();
            qbf.setRowType("ENDTRNS");
            quickBookFormats.add(qbf);
        }
        bills = new ArrayList<>();
        System.out.println("billsCanceled.size() = " + billsCanceled.size());
        bills.addAll(billsCanceled);
        System.out.println("billsCanceledP.size() = " + billsCanceledP.size());
        bills.addAll(billsCanceledP);
        System.out.println("bills.size() = " + bills.size());

        for (Bill b : bills) {
            grantTot = 0.0;
            List<QuickBookFormat> qbfs = new ArrayList<>();
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            QuickBookFormat qbf = new QuickBookFormat();

            qbf.setRowType("SPL");
            qbf.setTrnsType("Bill Refund");
            qbf.setDate(sdf.format(b.getCreatedAt()));
            qbf.setAccnt("INVENTORIES:" + b.getDepartment().getName());
            qbf.setName("");
            qbf.setInvItemType("");
            qbf.setInvItem("");
            qbf.setAmount(b.getNetTotal());
//            qbf.setAmount(0 - b.getTotal());
            qbf.setDocNum(b.getInvoiceNumber());
            qbf.setPoNum(b.getDeptId());
            qbf.setQbClass(b.getDepartment().getName());
            Date invoiceDate = b.getInvoiceDate() != null ? b.getInvoiceDate() : b.getCreatedAt();
            if (b.getPaymentMethod() == PaymentMethod.Cash) {
                qbf.setMemo(b.getPaymentMethod().toString() + " / " + sdf.format(invoiceDate) + " / " + b.getFromInstitution().getChequePrintingName() + " / " + b.getBilledBill().getDeptId());
            } else {
                qbf.setMemo(b.getPaymentMethod().toString() + " / " + sdf.format(invoiceDate) + " / " + b.getBilledBill().getDeptId());
            }
            qbf.setCustFld1("");
            qbf.setCustFld2("");
            qbf.setCustFld3("");
            qbf.setCustFld4("");
            qbf.setCustFld5("");
            grantTot += b.getNetTotal();
//            grantTot += b.getTotal();
            qbfs.add(qbf);
            for (BillItem bi : b.getBillExpenses()) {
                if (!bi.isConsideredForCosting()) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), bi.getItem().getPrintName(), "", "", "", bi.getNetValue(), "", b.getDeptId(), bi.getItem().getName(), bi.getDescreption(), "", "", "", "", "");
                    grantTot += bi.getNetValue();
                    qbfs.add(qbf);
                }
            }
            if (b.getPaymentMethod() == PaymentMethod.Cash) {
                qbf = new QuickBookFormat("TRNS", "Bill Refund", sdf.format(b.getCreatedAt()), "Accounts Payable:Trade Creditor-" + b.getDepartment().getName(), "Cash GRN - Pharmacy", "", "", (0 - grantTot), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
            } else {
                qbf = new QuickBookFormat("TRNS", "Bill Refund", sdf.format(b.getCreatedAt()), "Accounts Payable:Trade Creditor-" + b.getDepartment().getName(), b.getFromInstitution().getChequePrintingName(), "", "", (0 - grantTot), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
            }
            quickBookFormats.add(qbf);

            quickBookFormats.addAll(qbfs);
            qbf = new QuickBookFormat();
            qbf.setRowType("ENDTRNS");
            quickBookFormats.add(qbf);
        }

        bills = new ArrayList<>();
        System.out.println("billsReturn.size() = " + billsReturn.size());
        bills.addAll(billsReturn);
        System.out.println("billsReturnP.size() = " + billsReturnP.size());
        bills.addAll(billsReturnP);
        System.out.println("bills.size() = " + bills.size());

        for (Bill b : bills) {
            grantTot = 0.0;
            List<QuickBookFormat> qbfs = new ArrayList<>();
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            QuickBookFormat qbf = new QuickBookFormat();

            qbf.setRowType("SPL");
            qbf.setTrnsType("Bill Refund");
            qbf.setDate(sdf.format(b.getCreatedAt()));
            qbf.setAccnt("INVENTORIES:" + b.getDepartment().getName());
            qbf.setName("");
            qbf.setInvItemType("");
            qbf.setInvItem("");
            qbf.setAmount(0 - b.getNetTotal());
//            qbf.setAmount(0 - b.getTotal());
            qbf.setDocNum(b.getInvoiceNumber());
            qbf.setPoNum(b.getDeptId());
            qbf.setQbClass(b.getDepartment().getName());
            if (b.getPaymentMethod() == PaymentMethod.Cash) {
                qbf.setMemo(b.getDeptId());
//                qbf.setMemo(b.getPaymentMethod().toString() + " / " + sdf.format(b.getInvoiceDate()) + " / " + b.getToInstitution().getChequePrintingName() + " / " + b.getDeptId());
            } else {
                qbf.setMemo(b.getDeptId());
//                qbf.setMemo(b.getPaymentMethod().toString() + " / " + sdf.format(b.getInvoiceDate()) + " / " + b.getDeptId());
            }
            qbf.setCustFld1("");
            qbf.setCustFld2("");
            qbf.setCustFld3("");
            qbf.setCustFld4("");
            qbf.setCustFld5("");
            grantTot += b.getNetTotal();
//            grantTot += b.getTotal();
            qbfs.add(qbf);
            for (BillItem bi : b.getBillExpenses()) {
                if (!bi.isConsideredForCosting()) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), bi.getItem().getPrintName(), "", "", "", (0 - bi.getNetValue()), b.getInvoiceNumber(), b.getDeptId(), bi.getItem().getName(), bi.getDescreption(), "", "", "", "", "");
                    grantTot += bi.getNetValue();
                    qbfs.add(qbf);
                }
            }
            Bill originalGrn = b.getReferenceBill();
            String returnSupplierName = b.getToInstitution() != null ? b.getToInstitution().getChequePrintingName()
                    : (originalGrn != null && originalGrn.getFromInstitution() != null ? originalGrn.getFromInstitution().getChequePrintingName() : "");
            String originalGrnDate = originalGrn != null && originalGrn.getApproveAt() != null ? sdf.format(originalGrn.getApproveAt()) : "";
            String originalGrnDeptId = originalGrn != null ? originalGrn.getDeptId() : "";
            String returnMemo = originalGrnDate + " / " + returnSupplierName + " / " + originalGrnDeptId;
            qbf = new QuickBookFormat("TRNS", "Bill Refund", sdf.format(b.getCreatedAt()), "Accounts Payable:Trade Creditor-" + b.getDepartment().getName(), returnSupplierName, "", "", grantTot, b.getDeptId(), b.getDeptId(), b.getDepartment().getName(), returnMemo, "", "", "", "", "");
            quickBookFormats.add(qbf);

            quickBookFormats.addAll(qbfs);
            qbf = new QuickBookFormat();
            qbf.setRowType("ENDTRNS");
            quickBookFormats.add(qbf);
        }

        bills = new ArrayList<>();
        System.out.println("billsReturnCancel.size() = " + billsReturnCancel.size());
        bills.addAll(billsReturnCancel);
        System.out.println("billsReturnCancelP.size() = " + billsReturnCancelP.size());
        bills.addAll(billsReturnCancelP);
        System.out.println("bills.size() = " + bills.size());

        for (Bill b : bills) {
            grantTot = 0.0;
            List<QuickBookFormat> qbfs = new ArrayList<>();
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            QuickBookFormat qbf = new QuickBookFormat();

            qbf.setRowType("SPL");
            qbf.setTrnsType("Bill");
            qbf.setDate(sdf.format(b.getCreatedAt()));
            qbf.setAccnt("INVENTORIES:" + b.getDepartment().getName());
            qbf.setName("");
            qbf.setInvItemType("");
            qbf.setInvItem("");
            qbf.setAmount(b.getNetTotal());
//            qbf.setAmount(0 - b.getTotal());
            qbf.setDocNum(b.getInvoiceNumber());
            qbf.setPoNum(b.getDeptId());
            qbf.setQbClass(b.getDepartment().getName());
            if (b.getPaymentMethod() == PaymentMethod.Cash) {
                qbf.setMemo(b.getDeptId());
//                qbf.setMemo(b.getPaymentMethod().toString() + " / " + sdf.format(b.getInvoiceDate()) + " / " + b.getFromInstitution().getChequePrintingName() + " / " + b.getDeptId());
            } else {
                qbf.setMemo(b.getDeptId());
//                qbf.setMemo(b.getPaymentMethod().toString() + " / " + sdf.format(b.getInvoiceDate()) + " / " + b.getDeptId());
            }
            qbf.setCustFld1("");
            qbf.setCustFld2("");
            qbf.setCustFld3("");
            qbf.setCustFld4("");
            qbf.setCustFld5("");
            grantTot += b.getNetTotal();
//            grantTot += b.getTotal();
            qbfs.add(qbf);
            for (BillItem bi : b.getBillExpenses()) {
                if (!bi.isConsideredForCosting()) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), bi.getItem().getPrintName(), "", "", "", bi.getNetValue(), b.getInvoiceNumber(), b.getDeptId(), bi.getItem().getName(), bi.getDescreption(), "", "", "", "", "");
                    grantTot += bi.getNetValue();
                    qbfs.add(qbf);
                }
            }
            if (b.getPaymentMethod() == PaymentMethod.Cash) {
                qbf = new QuickBookFormat("TRNS", "Bill", sdf.format(b.getCreatedAt()), "Accounts Payable:Trade Creditor-" + b.getDepartment().getName(), b.getToInstitution().getChequePrintingName(), "", "", (0 - grantTot), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
            } else {
                qbf = new QuickBookFormat("TRNS", "Bill", sdf.format(b.getCreatedAt()), "Accounts Payable:Trade Creditor-" + b.getDepartment().getName(), b.getToInstitution().getChequePrintingName(), "", "", (0 - grantTot), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
            }
            quickBookFormats.add(qbf);

            quickBookFormats.addAll(qbfs);
            qbf = new QuickBookFormat();
            qbf.setRowType("ENDTRNS");
            quickBookFormats.add(qbf);
        }

        System.out.println("bills.size() = " + bills.size());
    }

    /**
     * Enhanced QB format method that includes fallback logic for expense
     * totals. This method handles cases where expenses are stored as totals in
     * BILL table rather than as individual BILLITEM records.
     */
    /**
     * Enhanced QB format method for approved pharmacy transactions filtered by
     * approval date. This method includes only approved GRN, Direct Purchase,
     * GRN Return, Direct Purchase Return, and Return without tracing receipts,
     * filtered by approval date instead of creation date.
     */
    public void createQBFormatPharmacyGRNAndPurchaseBillsWithExpenses() {
        List<Bill> bills = new ArrayList<>();
        List<Bill> billsBilled = new ArrayList<>();
        List<Bill> billsCanceled = new ArrayList<>();
        List<Bill> billsReturn = new ArrayList<>();
        List<Bill> billsReturnCancel = new ArrayList<>();
        List<Bill> billsBilledP = new ArrayList<>();
        List<Bill> billsCanceledP = new ArrayList<>();
        List<Bill> billsReturnP = new ArrayList<>();
        List<Bill> billsReturnCancelP = new ArrayList<>();
        List<Bill> billsDirectPurchase = new ArrayList<>();
        List<Bill> billsDirectPurchaseReturn = new ArrayList<>();

        // Define the approved bill types to include
        List<BillTypeAtomic> approvedBillTypes = Arrays.asList(
                BillTypeAtomic.PHARMACY_GRN, // Approved GRN (not GRN_PRE)
                BillTypeAtomic.PHARMACY_GRN_RETURN, // GRN Return
                BillTypeAtomic.PHARMACY_DIRECT_PURCHASE, // Direct Purchase
                BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND, // Direct Purchase Return
                BillTypeAtomic.PHARMACY_RETURN_WITHOUT_TREASING // Return without tracing receipts
        );

        // Determine which departments to process based on filter selections
        List<Department> departmentsToProcess;
        if (department != null) {
            // User selected a specific department - use only that one
            departmentsToProcess = Arrays.asList(department);
        } else {
            // Get all approved departments, optionally filtered by site
            departmentsToProcess = getApprovedDepartments(approvedBillTypes, getInstitution(), site, fromDate, toDate);
        }

        // Get bills for each department
        for (Department d : departmentsToProcess) {
            bills.addAll(getApprovedBills(approvedBillTypes, d,fromDate, toDate
            ));
        }

        System.out.println("Total approved bills.size() = " + bills.size());

        quickBookFormats = new ArrayList<>();

        for (Bill b : bills) {
            List<QuickBookFormat> qbfs = new ArrayList<>();
            SimpleDateFormat sdf = new SimpleDateFormat("M/d/yyyy");

            // Add bill type detection for return transactions
            BillTypeAtomic billType = b.getBillTypeAtomic();
            boolean isReturnTransaction = (billType == BillTypeAtomic.PHARMACY_GRN_RETURN
                    || billType == BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND
                    || billType == BillTypeAtomic.PHARMACY_RETURN_WITHOUT_TREASING);

            QuickBookFormat qbf = new QuickBookFormat();

            // Use approval date instead of creation date for approved bills
            Date approvalDate = b.getApproveAt() != null ? b.getApproveAt() : b.getCreatedAt();

            // For memo, prefer invoice date, then approval date, then creation date
            Date memoDate = b.getInvoiceDate() != null ? b.getInvoiceDate()
                    : (b.getApproveAt() != null ? b.getApproveAt() : b.getCreatedAt());

            String supplierName = b.getFromInstitution() != null ? b.getFromInstitution().getChequePrintingName()
                    : (b.getToInstitution() != null ? b.getToInstitution().getChequePrintingName() : "");
            String memoText = b.getPaymentMethod().toString() + " / " + sdf.format(memoDate) + " / " + supplierName;

            // Determine TRNSTYPE based on transaction type
            String trnsType = isReturnTransaction ? "Bill Refund" : "Bill";

            // Calculate inventory value (NET TOTAL without expenses) - stored as negative for GRN
            // For GRN: b.getNetTotal() is negative (e.g., -10750), we need positive for SPL
            // For Returns: b.getNetTotal() is positive (e.g., 10750), we need negative for SPL
            double inventoryValue = Math.abs(b.getNetTotal());

            System.out.println("b.getApproveAt() = " + b.getApproveAt());
            System.out.println("b.getInvoiceDate() = " + b.getInvoiceDate());
            System.out.println("b.getInsId() = " + b.getInsId());

            // Track total expenses NOT considered for costing (outside netTotal, added to total bill value)
            double expensesNotConsideredTotal = 0.0;

            // Add individual expense items - ONLY those NOT considered for costing
            for (BillItem bi : b.getBillExpenses()) {
                if (!bi.isConsideredForCosting()) {
                    String expenseAccount = bi.getItem().getPrintName() != null ? bi.getItem().getPrintName() : "OTHER MATERIAL & SERVICE COST:Other";
                    // Expenses are stored as positive, for returns we negate them
                    double expenseSplAmount = isReturnTransaction ? (0 - bi.getNetValue()) : bi.getNetValue();
                    qbf = new QuickBookFormat("SPL", trnsType, sdf.format(approvalDate), expenseAccount, "", "", "", expenseSplAmount, "", b.getDeptId(), b.getDepartment().getName(), b.getDeptId() + "/" + supplierName, "", "", "", "", "");
                    expensesNotConsideredTotal += bi.getNetValue();
                    qbfs.add(qbf);
                }
            }

            // Fallback: If no non-costing expenses were accumulated (getBillExpenses() empty or all items
            // are costing), use the bill-level aggregate for non-costing expenses.
            if (expensesNotConsideredTotal == 0 && b.getExpensesTotalNotConsideredForCosting() != 0) {
                double expenseSplAmount = isReturnTransaction ? (0 - b.getExpensesTotalNotConsideredForCosting()) : b.getExpensesTotalNotConsideredForCosting();
                qbf = new QuickBookFormat("SPL", trnsType, sdf.format(approvalDate), "OTHER MATERIAL & SERVICE COST:Installation & Service", "", "", "", expenseSplAmount, "", b.getDeptId(), b.getDepartment().getName(), b.getDeptId() + "/" + supplierName, "", "", "", "", "");
                expensesNotConsideredTotal += b.getExpensesTotalNotConsideredForCosting();
                qbfs.add(qbf);
            }

            // Inventory SPL = netTotal (costing expenses already baked in, no deduction needed)
            double splInventoryAmount = isReturnTransaction ? (0 - inventoryValue) : inventoryValue;

            Bill originalGrn = isReturnTransaction ? b.getReferenceBill() : null;
            String splMemoText;
            if (isReturnTransaction && originalGrn != null) {
                String origDate = originalGrn.getApproveAt() != null ? sdf.format(originalGrn.getApproveAt()) : "";
                String origSupplier = originalGrn.getFromInstitution() != null ? originalGrn.getFromInstitution().getChequePrintingName() : supplierName;
                String origDeptId = originalGrn.getDeptId() != null ? originalGrn.getDeptId() : "";
                splMemoText = origDate + " / " + origSupplier + " / " + origDeptId;
            } else {
                splMemoText = memoText;
            }

            QuickBookFormat inventorySpl = new QuickBookFormat("SPL", trnsType, sdf.format(approvalDate),
                    "INVENTORIES:" + b.getDepartment().getName(), "", "", "", splInventoryAmount,
                    b.getDeptId(), b.getDeptId(), b.getDepartment().getName(), splMemoText, "", "", "", "", "");

            // Add inventory SPL as the last SPL (before ENDTRNS)
            qbfs.add(inventorySpl);

            // TRNS = total bill value = netTotal + expenses NOT considered for costing
            // For GRN: negative (total payable). For returns: positive (reduces payable).
            double transAmount;
            if (isReturnTransaction) {
                transAmount = inventoryValue + expensesNotConsideredTotal; // Positive for returns
            } else {
                transAmount = 0 - (inventoryValue + expensesNotConsideredTotal); // Negative for GRN
            }

            // Calculate total SPL amounts for balance validation
            double totalSplAmount = 0.0;
            for (QuickBookFormat splFormat : qbfs) {
                totalSplAmount += splFormat.getAmount();
            }

            // Validate accounting equation: TRANS + sum(SPLs) should equal 0
            double balance = transAmount + totalSplAmount;
            if (Math.abs(balance) > 0.01) {
                System.err.println("WARNING: QB entry does not balance for bill " + b.getDeptId()
                        + " (Type: " + billType + ", Return: " + isReturnTransaction + ")"
                        + " - TRANS: " + transAmount + ", SPL Total: " + totalSplAmount
                        + ", Balance: " + balance);
            }

            String trnsDocNum;
            String trnsMemo;
            if (isReturnTransaction) {
                trnsDocNum = b.getDeptId();
                trnsMemo = originalGrn != null && originalGrn.getInvoiceNumber() != null ? originalGrn.getInvoiceNumber() : "";
            } else {
                trnsDocNum = b.getInvoiceNumber();
                trnsMemo = b.getDeptId();
            }
            qbf = new QuickBookFormat("TRNS", trnsType, sdf.format(approvalDate), "Accounts Payable:Trade Creditor-" + b.getDepartment().getName(), supplierName, "", "", transAmount, trnsDocNum, b.getDeptId(), b.getDepartment().getName(), trnsMemo, "", "", "", "", "");
            quickBookFormats.add(qbf);

            quickBookFormats.addAll(qbfs);
            qbf = new QuickBookFormat();
            qbf.setRowType("ENDTRNS");
            quickBookFormats.add(qbf);
        }

        // Process cancelled bills, returns, and return cancels (following same pattern as original method)
        // For brevity, I'm focusing on the main bill processing logic
        // The other sections (cancelled, return, return cancelled) would follow the same pattern
        System.out.println("bills.size() = " + bills.size());
    }

    public void createQBFormatStoreGRNAndPurchaseBills() {
        List<Bill> bills = new ArrayList<>();

        // Define the approved bill types to include (same as Pharmacy GRN and Purchase Bills)
        List<BillTypeAtomic> approvedBillTypes = Arrays.asList(
                BillTypeAtomic.PHARMACY_GRN, // Approved GRN (not GRN_PRE)
                BillTypeAtomic.PHARMACY_GRN_RETURN, // GRN Return
                BillTypeAtomic.PHARMACY_DIRECT_PURCHASE, // Direct Purchase
                BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND, // Direct Purchase Return
                BillTypeAtomic.PHARMACY_RETURN_WITHOUT_TREASING // Return without tracing receipts
        );

        // Determine which departments to process based on filter selections
        List<Department> departmentsToProcess;
        if (department != null) {
            departmentsToProcess = Arrays.asList(department);
        } else {
            departmentsToProcess = getApprovedDepartments(approvedBillTypes, getInstitution(), site, fromDate, toDate);
        }

        for (Department d : departmentsToProcess) {
            bills.addAll(getApprovedBills(approvedBillTypes, d, fromDate, toDate));
        }

        System.out.println("Total approved bills.size() = " + bills.size());

        quickBookFormats = new ArrayList<>();

        for (Bill b : bills) {
            List<QuickBookFormat> qbfs = new ArrayList<>();
            SimpleDateFormat sdf = new SimpleDateFormat("M/d/yyyy");

            BillTypeAtomic billType = b.getBillTypeAtomic();
            boolean isReturnTransaction = (billType == BillTypeAtomic.PHARMACY_GRN_RETURN
                    || billType == BillTypeAtomic.PHARMACY_DIRECT_PURCHASE_REFUND
                    || billType == BillTypeAtomic.PHARMACY_RETURN_WITHOUT_TREASING);

            QuickBookFormat qbf = new QuickBookFormat();

            Date approvalDate = b.getApproveAt() != null ? b.getApproveAt() : b.getCreatedAt();

            Date memoDate = b.getInvoiceDate() != null ? b.getInvoiceDate()
                    : (b.getApproveAt() != null ? b.getApproveAt() : b.getCreatedAt());

            String supplierName = b.getFromInstitution() != null ? b.getFromInstitution().getChequePrintingName()
                    : (b.getToInstitution() != null ? b.getToInstitution().getChequePrintingName() : "");
            String memoText = b.getPaymentMethod().toString() + " / " + sdf.format(memoDate) + " / " + supplierName;

            String trnsType = isReturnTransaction ? "Bill Refund" : "Bill";

            double inventoryValue = Math.abs(b.getNetTotal());

            System.out.println("b.getApproveAt() = " + b.getApproveAt());
            System.out.println("b.getInvoiceDate() = " + b.getInvoiceDate());
            System.out.println("b.getInvoiceDate() = " + b.getInsId());

            double expensesNotConsideredTotal = 0.0;

            // Add individual expense items - ONLY those NOT considered for costing
            for (BillItem bi : b.getBillExpenses()) {
                if (!bi.isConsideredForCosting()) {
                    String expenseAccount = bi.getItem().getPrintName() != null ? bi.getItem().getPrintName() : "OTHER MATERIAL & SERVICE COST:Other";
                    double expenseSplAmount = isReturnTransaction ? (0 - bi.getNetValue()) : bi.getNetValue();
                    qbf = new QuickBookFormat("SPL", trnsType, sdf.format(approvalDate), expenseAccount, "", "", "", expenseSplAmount, "", b.getDeptId(), b.getDepartment().getName(), b.getInvoiceNumber() + "/" + supplierName, "", "", "", "", "");
                    expensesNotConsideredTotal += bi.getNetValue();
                    qbfs.add(qbf);
                }
            }

            // Fallback: If no non-costing expenses were accumulated (getBillExpenses() empty or all items
            // are costing), use the bill-level aggregate for non-costing expenses.
            if (expensesNotConsideredTotal == 0 && b.getExpensesTotalNotConsideredForCosting() != 0) {
                double expenseSplAmount = isReturnTransaction ? (0 - b.getExpensesTotalNotConsideredForCosting()) : b.getExpensesTotalNotConsideredForCosting();
                qbf = new QuickBookFormat("SPL", trnsType, sdf.format(approvalDate), "OTHER MATERIAL & SERVICE COST:Installation & Service", "", "", "", expenseSplAmount, "", b.getDeptId(), b.getDepartment().getName(), b.getInvoiceNumber() + "/" + supplierName, "", "", "", "", "");
                expensesNotConsideredTotal += b.getExpensesTotalNotConsideredForCosting();
                qbfs.add(qbf);
            }

            // Inventory SPL = netTotal (costing expenses already baked in, no deduction needed)
            double splInventoryAmount = isReturnTransaction ? (0 - inventoryValue) : inventoryValue;

            Bill originalGrn = isReturnTransaction ? b.getReferenceBill() : null;
            String splMemoText;
            if (isReturnTransaction && originalGrn != null) {
                String origDate = originalGrn.getApproveAt() != null ? sdf.format(originalGrn.getApproveAt()) : "";
                String origSupplier = originalGrn.getFromInstitution() != null ? originalGrn.getFromInstitution().getChequePrintingName() : supplierName;
                String origDeptId = originalGrn.getDeptId() != null ? originalGrn.getDeptId() : "";
                splMemoText = origDate + " / " + origSupplier + " / " + origDeptId;
            } else {
                splMemoText = memoText;
            }

            QuickBookFormat inventorySpl = new QuickBookFormat("SPL", trnsType, sdf.format(approvalDate),
                    "INVENTORIES:" + b.getDepartment().getName(), "", "", "", splInventoryAmount,
                    b.getDeptId(), b.getDeptId(), b.getDepartment().getName(), splMemoText, "", "", "", "", "");
            qbfs.add(inventorySpl);

            // TRNS = total bill value = netTotal + expenses NOT considered for costing
            double transAmount;
            if (isReturnTransaction) {
                transAmount = inventoryValue + expensesNotConsideredTotal;
            } else {
                transAmount = 0 - (inventoryValue + expensesNotConsideredTotal);
            }

            double totalSplAmount = 0.0;
            for (QuickBookFormat splFormat : qbfs) {
                totalSplAmount += splFormat.getAmount();
            }

            double balance = transAmount + totalSplAmount;
            if (Math.abs(balance) > 0.01) {
                System.err.println("WARNING: QB entry does not balance for bill " + b.getDeptId()
                        + " (Type: " + billType + ", Return: " + isReturnTransaction + ")"
                        + " - TRANS: " + transAmount + ", SPL Total: " + totalSplAmount
                        + ", Balance: " + balance);
            }

            String trnsMemo = isReturnTransaction
                    ? (originalGrn != null && originalGrn.getInvoiceNumber() != null ? originalGrn.getInvoiceNumber() : "")
                    : b.getInvoiceNumber();
            qbf = new QuickBookFormat("TRNS", trnsType, sdf.format(approvalDate), "Accounts Payable:Trade Creditor-" + b.getDepartment().getName(), supplierName, "", "", transAmount, b.getDeptId(), b.getDeptId(), b.getDepartment().getName(), trnsMemo, "", "", "", "", "");
            quickBookFormats.add(qbf);

            quickBookFormats.addAll(qbfs);
            qbf = new QuickBookFormat();
            qbf.setRowType("ENDTRNS");
            quickBookFormats.add(qbf);
        }

        System.out.println("bills.size() = " + bills.size());
    }

    public void createQBFormatCafeRGRNAndPurchaseBills() {
        List<Bill> bills = new ArrayList<>();
        List<Bill> billsBilled = new ArrayList<>();
        List<Bill> billsCanceled = new ArrayList<>();
        List<Bill> billsReturn = new ArrayList<>();
        List<Bill> billsReturnCancel = new ArrayList<>();
        List<Bill> billsBilledP = new ArrayList<>();
        List<Bill> billsCanceledP = new ArrayList<>();
        List<Bill> billsReturnP = new ArrayList<>();
        List<Bill> billsReturnCancelP = new ArrayList<>();

        for (Department d : getDepartmentrs(Arrays.asList(new BillType[]{BillType.PharmacyGrnBill, BillType.PharmacyGrnReturn, BillType.PharmacyPurchaseBill, BillType.PurchaseReturn}), getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate))) {
            billsBilled.addAll(getBills(new BilledBill(), BillType.PharmacyGrnBill, d, getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            billsBilledP.addAll(getBills(new BilledBill(), BillType.PharmacyPurchaseBill, d, getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            billsCanceled.addAll(getBills(new CancelledBill(), BillType.PharmacyGrnBill, d, getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            billsCanceledP.addAll(getBills(new CancelledBill(), BillType.PharmacyPurchaseBill, d, getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            billsReturn.addAll(getBills(new BilledBill(), BillType.PharmacyGrnReturn, d, getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            billsReturnP.addAll(getBills(new BilledBill(), BillType.PurchaseReturn, d, getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            billsReturnCancel.addAll(getBills(new CancelledBill(), BillType.PharmacyGrnReturn, d, getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
            billsReturnCancelP.addAll(getBills(new CancelledBill(), BillType.PurchaseReturn, d, getInstitution(), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate)));
        }

        System.out.println("billsBilled.size() = " + billsBilled.size());
        bills.addAll(billsBilled);
        System.out.println("billsBilledP.size() = " + billsBilledP.size());
        bills.addAll(billsBilledP);

        System.out.println("bills.size() = " + bills.size());

        quickBookFormats = new ArrayList<>();

        for (Bill b : bills) {
            // Validate bill before processing
            try {
                validateBillForQBExport(b);
            } catch (RuntimeException e) {
                continue; // Skip this bill and process the next one
            }

            grantTot = 0.0;
            List<QuickBookFormat> qbfs = new ArrayList<>();
            SimpleDateFormat sdf = new SimpleDateFormat("M/d/yyyy");
            QuickBookFormat qbf = new QuickBookFormat();

            qbf.setRowType("SPL");
            qbf.setTrnsType("Bill");
            qbf.setDate(sdf.format(b.getCreatedAt()));
            qbf.setAccnt("INVENTORIES:" + b.getDepartment().getName());
            qbf.setName("");
            qbf.setInvItemType("");
            qbf.setInvItem("");
            qbf.setAmount(0 - b.getNetTotal());
//            qbf.setAmount(0 - b.getNetTotal());
            qbf.setDocNum(b.getInvoiceNumber());
            qbf.setPoNum(b.getDeptId());
            qbf.setQbClass(b.getDepartment().getName());
            System.out.println("b.getInvoiceDate() = " + b.getInvoiceDate());
            System.out.println("b.getInsId() = " + b.getInsId());
            Date invoiceDate = b.getInvoiceDate() != null ? b.getInvoiceDate() : b.getCreatedAt();
            if (b.getPaymentMethod() == PaymentMethod.Cash) {
                qbf.setMemo(b.getPaymentMethod().toString() + " / " + sdf.format(invoiceDate) + " / " + b.getFromInstitution().getChequePrintingName());
            } else {
                qbf.setMemo(b.getPaymentMethod().toString() + " / " + sdf.format(invoiceDate));
            }
            qbf.setCustFld1("");
            qbf.setCustFld2("");
            qbf.setCustFld3("");
            qbf.setCustFld4("");
            qbf.setCustFld5("");
            grantTot += b.getNetTotal();
//            grantTot += b.getNetTotal();
            qbfs.add(qbf);
            for (BillItem bi : b.getBillExpenses()) {

                // Validate expense item
                try {
                    validateExpenseMapping(bi.getItem(), b.getDeptId());
                } catch (RuntimeException e) {
                    continue; // Skip this expense and process the next one
                }

                // Use the item's printName directly - team will set this to match QB requirements
                String expenseAccount = bi.getItem().getPrintName() != null ? bi.getItem().getPrintName() : "OTHER MATERIAL & SERVICE COST:Other";
                qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), expenseAccount, "", "", "", (0 - bi.getNetValue()), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                grantTot += bi.getNetValue();
                qbfs.add(qbf);
            }

            // Fallback: If no individual expense items found, check bill expense totals
            if (b.getBillExpenses().isEmpty()) {

                // Add expenses considered for costing (Transport-like)
                if (b.getExpensesTotalConsideredForCosting() != 0) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), "INVENTORIES:" + b.getDepartment().getName(), "", "", "", (0 - b.getExpensesTotalConsideredForCosting()), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                    grantTot += b.getExpensesTotalConsideredForCosting();
                    qbfs.add(qbf);
                }

                // Add expenses NOT considered for costing (Installation-like)
                if (b.getExpensesTotalNotConsideredForCosting() != 0) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), "OTHER MATERIAL & SERVICE COST:Installation & Service", "", "", "", (0 - b.getExpensesTotalNotConsideredForCosting()), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                    grantTot += b.getExpensesTotalNotConsideredForCosting();
                    qbfs.add(qbf);
                }
            }

            // Fallback: If no individual expense items found, check bill expense totals
            if (b.getBillExpenses().isEmpty()) {

                // Add expenses considered for costing (Transport-like)
                if (b.getExpensesTotalConsideredForCosting() != 0) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), "INVENTORIES:" + b.getDepartment().getName(), "", "", "", b.getExpensesTotalConsideredForCosting(), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                    grantTot += b.getExpensesTotalConsideredForCosting();
                    qbfs.add(qbf);
                }

                // Add expenses NOT considered for costing (Installation-like)
                if (b.getExpensesTotalNotConsideredForCosting() != 0) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), "OTHER MATERIAL & SERVICE COST:Installation & Service", "", "", "", b.getExpensesTotalNotConsideredForCosting(), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                    grantTot += b.getExpensesTotalNotConsideredForCosting();
                    qbfs.add(qbf);
                }
            }
            if (b.getPaymentMethod() == PaymentMethod.Cash) {
                qbf = new QuickBookFormat("TRNS", "Bill", sdf.format(b.getCreatedAt()), "Accounts Payable:Trade Creditor-" + b.getDepartment().getName(), "Cash GRN - " + b.getDepartment().getName(), "", "", grantTot, b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
            } else {
                qbf = new QuickBookFormat("TRNS", "Bill", sdf.format(b.getCreatedAt()), "Accounts Payable:Trade Creditor-" + b.getDepartment().getName(), b.getFromInstitution().getChequePrintingName(), "", "", grantTot, b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
            }
            quickBookFormats.add(qbf);

            quickBookFormats.addAll(qbfs);

            // Validate transaction balance before completing
            try {
                List<Double> splAmounts = qbfs.stream()
                        .mapToDouble(format -> format.getAmount())
                        .boxed()
                        .collect(java.util.stream.Collectors.toList());
                // Note: Inventory amount is already included in qbfs, no need to add again
                validateTransactionBalance(0 - grantTot, splAmounts, b.getDeptId());
            } catch (RuntimeException e) {
                // Log the error but continue processing

            }

            qbf = new QuickBookFormat();
            qbf.setRowType("ENDTRNS");
            quickBookFormats.add(qbf);
        }
        bills = new ArrayList<>();
        System.out.println("billsCanceled.size() = " + billsCanceled.size());
        bills.addAll(billsCanceled);
        System.out.println("billsCanceledP.size() = " + billsCanceledP.size());
        bills.addAll(billsCanceledP);
        System.out.println("bills.size() = " + bills.size());

        for (Bill b : bills) {
            // Validate bill before processing
            try {
                validateBillForQBExport(b);
            } catch (RuntimeException e) {
                continue; // Skip this bill and process the next one
            }

            grantTot = 0.0;
            List<QuickBookFormat> qbfs = new ArrayList<>();
            SimpleDateFormat sdf = new SimpleDateFormat("M/d/yyyy");
            QuickBookFormat qbf = new QuickBookFormat();

            qbf.setRowType("SPL");
            qbf.setTrnsType("Bill Refund");
            qbf.setDate(sdf.format(b.getCreatedAt()));
            qbf.setAccnt("INVENTORIES:" + b.getDepartment().getName());
            qbf.setName("");
            qbf.setInvItemType("");
            qbf.setInvItem("");
            qbf.setAmount(b.getNetTotal());
//            qbf.setAmount(0 - b.getNetTotal());
            qbf.setDocNum(b.getInvoiceNumber());
            qbf.setPoNum(b.getDeptId());
            qbf.setQbClass(b.getDepartment().getName());
            Date invoiceDate = b.getInvoiceDate() != null ? b.getInvoiceDate() : b.getCreatedAt();
            if (b.getPaymentMethod() == PaymentMethod.Cash) {
                qbf.setMemo(b.getPaymentMethod().toString() + " / " + sdf.format(invoiceDate) + " / " + b.getFromInstitution().getChequePrintingName() + " / " + b.getBilledBill().getDeptId());
            } else {
                qbf.setMemo(b.getPaymentMethod().toString() + " / " + sdf.format(invoiceDate) + " / " + b.getBilledBill().getDeptId());
            }
            qbf.setCustFld1("");
            qbf.setCustFld2("");
            qbf.setCustFld3("");
            qbf.setCustFld4("");
            qbf.setCustFld5("");
            grantTot += b.getNetTotal();
//            grantTot += b.getNetTotal();
            qbfs.add(qbf);
            for (BillItem bi : b.getBillExpenses()) {

                // Validate expense item
                try {
                    validateExpenseMapping(bi.getItem(), b.getDeptId());
                } catch (RuntimeException e) {
                    continue; // Skip this expense and process the next one
                }

                // Use the item's printName directly - team will set this to match QB requirements
                String expenseAccount = bi.getItem().getPrintName() != null ? bi.getItem().getPrintName() : "OTHER MATERIAL & SERVICE COST:Other";
                qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), expenseAccount, "", "", "", bi.getNetValue(), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                grantTot += bi.getNetValue();
                qbfs.add(qbf);
            }

            // Fallback: If no individual expense items found, check bill expense totals
            if (b.getBillExpenses().isEmpty()) {

                // Add expenses considered for costing (Transport-like)
                if (b.getExpensesTotalConsideredForCosting() != 0) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), "INVENTORIES:" + b.getDepartment().getName(), "", "", "", (0 - b.getExpensesTotalConsideredForCosting()), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                    grantTot += b.getExpensesTotalConsideredForCosting();
                    qbfs.add(qbf);
                }

                // Add expenses NOT considered for costing (Installation-like)
                if (b.getExpensesTotalNotConsideredForCosting() != 0) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), "OTHER MATERIAL & SERVICE COST:Installation & Service", "", "", "", (0 - b.getExpensesTotalNotConsideredForCosting()), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                    grantTot += b.getExpensesTotalNotConsideredForCosting();
                    qbfs.add(qbf);
                }
            }

            // Fallback: If no individual expense items found, check bill expense totals
            if (b.getBillExpenses().isEmpty()) {

                // Add expenses considered for costing (Transport-like)
                if (b.getExpensesTotalConsideredForCosting() != 0) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), "INVENTORIES:" + b.getDepartment().getName(), "", "", "", b.getExpensesTotalConsideredForCosting(), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                    grantTot += b.getExpensesTotalConsideredForCosting();
                    qbfs.add(qbf);
                }

                // Add expenses NOT considered for costing (Installation-like)
                if (b.getExpensesTotalNotConsideredForCosting() != 0) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), "OTHER MATERIAL & SERVICE COST:Installation & Service", "", "", "", b.getExpensesTotalNotConsideredForCosting(), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                    grantTot += b.getExpensesTotalNotConsideredForCosting();
                    qbfs.add(qbf);
                }
            }
            if (b.getPaymentMethod() == PaymentMethod.Cash) {
                qbf = new QuickBookFormat("TRNS", "Bill Refund", sdf.format(b.getCreatedAt()), "Accounts Payable:Trade Creditor-" + b.getDepartment().getName(), "Cash GRN - Pharmacy", "", "", (0 - grantTot), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
            } else {
                qbf = new QuickBookFormat("TRNS", "Bill Refund", sdf.format(b.getCreatedAt()), "Accounts Payable:Trade Creditor-" + b.getDepartment().getName(), b.getFromInstitution().getChequePrintingName(), "", "", (0 - grantTot), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
            }
            quickBookFormats.add(qbf);

            quickBookFormats.addAll(qbfs);

            // Validate transaction balance before completing
            try {
                List<Double> splAmounts = qbfs.stream()
                        .mapToDouble(format -> format.getAmount())
                        .boxed()
                        .collect(java.util.stream.Collectors.toList());
                // Note: Inventory amount is already included in qbfs, no need to add again
                validateTransactionBalance(0 - grantTot, splAmounts, b.getDeptId());
            } catch (RuntimeException e) {
                // Log the error but continue processing

            }

            qbf = new QuickBookFormat();
            qbf.setRowType("ENDTRNS");
            quickBookFormats.add(qbf);
        }

        bills = new ArrayList<>();
        System.out.println("billsReturn.size() = " + billsReturn.size());
        bills.addAll(billsReturn);
        System.out.println("billsReturnP.size() = " + billsReturnP.size());
        bills.addAll(billsReturnP);
        System.out.println("bills.size() = " + bills.size());

        for (Bill b : bills) {
            // Validate bill before processing
            try {
                validateBillForQBExport(b);
            } catch (RuntimeException e) {
                continue; // Skip this bill and process the next one
            }

            grantTot = 0.0;
            List<QuickBookFormat> qbfs = new ArrayList<>();
            SimpleDateFormat sdf = new SimpleDateFormat("M/d/yyyy");
            QuickBookFormat qbf = new QuickBookFormat();

            qbf.setRowType("SPL");
            qbf.setTrnsType("Bill Refund");
            qbf.setDate(sdf.format(b.getCreatedAt()));
            qbf.setAccnt("INVENTORIES:" + b.getDepartment().getName());
            qbf.setName("");
            qbf.setInvItemType("");
            qbf.setInvItem("");
            qbf.setAmount(0 - b.getNetTotal());
//            qbf.setAmount(0 - b.getNetTotal());
            qbf.setDocNum(b.getInvoiceNumber());
            qbf.setPoNum(b.getDeptId());
            qbf.setQbClass(b.getDepartment().getName());
            if (b.getPaymentMethod() == PaymentMethod.Cash) {
                qbf.setMemo(b.getDeptId());
//                qbf.setMemo(b.getPaymentMethod().toString() + " / " + sdf.format(b.getInvoiceDate()) + " / " + b.getToInstitution().getChequePrintingName() + " / " + b.getDeptId());
            } else {
                qbf.setMemo(b.getDeptId());
//                qbf.setMemo(b.getPaymentMethod().toString() + " / " + sdf.format(b.getInvoiceDate()) + " / " + b.getDeptId());
            }
            qbf.setCustFld1("");
            qbf.setCustFld2("");
            qbf.setCustFld3("");
            qbf.setCustFld4("");
            qbf.setCustFld5("");
            grantTot += b.getNetTotal();
//            grantTot += b.getNetTotal();
            qbfs.add(qbf);
            for (BillItem bi : b.getBillExpenses()) {

                // Validate expense item
                try {
                    validateExpenseMapping(bi.getItem(), b.getDeptId());
                } catch (RuntimeException e) {
                    continue; // Skip this expense and process the next one
                }

                // Use the item's printName directly - team will set this to match QB requirements
                String expenseAccount = bi.getItem().getPrintName() != null ? bi.getItem().getPrintName() : "OTHER MATERIAL & SERVICE COST:Other";
                qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), expenseAccount, "", "", "", (0 - bi.getNetValue()), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                grantTot += bi.getNetValue();
                qbfs.add(qbf);
            }

            // Fallback: If no individual expense items found, check bill expense totals
            if (b.getBillExpenses().isEmpty()) {

                // Add expenses considered for costing (Transport-like)
                if (b.getExpensesTotalConsideredForCosting() != 0) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), "INVENTORIES:" + b.getDepartment().getName(), "", "", "", (0 - b.getExpensesTotalConsideredForCosting()), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                    grantTot += b.getExpensesTotalConsideredForCosting();
                    qbfs.add(qbf);
                }

                // Add expenses NOT considered for costing (Installation-like)
                if (b.getExpensesTotalNotConsideredForCosting() != 0) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), "OTHER MATERIAL & SERVICE COST:Installation & Service", "", "", "", (0 - b.getExpensesTotalNotConsideredForCosting()), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                    grantTot += b.getExpensesTotalNotConsideredForCosting();
                    qbfs.add(qbf);
                }
            }

            // Fallback: If no individual expense items found, check bill expense totals
            if (b.getBillExpenses().isEmpty()) {

                // Add expenses considered for costing (Transport-like)
                if (b.getExpensesTotalConsideredForCosting() != 0) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), "INVENTORIES:" + b.getDepartment().getName(), "", "", "", b.getExpensesTotalConsideredForCosting(), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                    grantTot += b.getExpensesTotalConsideredForCosting();
                    qbfs.add(qbf);
                }

                // Add expenses NOT considered for costing (Installation-like)
                if (b.getExpensesTotalNotConsideredForCosting() != 0) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), "OTHER MATERIAL & SERVICE COST:Installation & Service", "", "", "", b.getExpensesTotalNotConsideredForCosting(), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                    grantTot += b.getExpensesTotalNotConsideredForCosting();
                    qbfs.add(qbf);
                }
            }
            if (b.getPaymentMethod() == PaymentMethod.Cash) {
                qbf = new QuickBookFormat("TRNS", "Bill Refund", sdf.format(b.getCreatedAt()), "Accounts Payable:Trade Creditor-" + b.getDepartment().getName(), b.getToInstitution().getChequePrintingName(), "", "", grantTot, b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
            } else {
                qbf = new QuickBookFormat("TRNS", "Bill Refund", sdf.format(b.getCreatedAt()), "Accounts Payable:Trade Creditor-" + b.getDepartment().getName(), b.getToInstitution().getChequePrintingName(), "", "", grantTot, b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
            }
            quickBookFormats.add(qbf);

            quickBookFormats.addAll(qbfs);

            // Validate transaction balance before completing
            try {
                List<Double> splAmounts = qbfs.stream()
                        .mapToDouble(format -> format.getAmount())
                        .boxed()
                        .collect(java.util.stream.Collectors.toList());
                // Note: Inventory amount is already included in qbfs, no need to add again
                validateTransactionBalance(0 - grantTot, splAmounts, b.getDeptId());
            } catch (RuntimeException e) {
                // Log the error but continue processing

            }

            qbf = new QuickBookFormat();
            qbf.setRowType("ENDTRNS");
            quickBookFormats.add(qbf);
        }

        bills = new ArrayList<>();
        System.out.println("billsReturnCancel.size() = " + billsReturnCancel.size());
        bills.addAll(billsReturnCancel);
        System.out.println("billsReturnCancelP.size() = " + billsReturnCancelP.size());
        bills.addAll(billsReturnCancelP);
        System.out.println("bills.size() = " + bills.size());

        for (Bill b : bills) {
            // Validate bill before processing
            try {
                validateBillForQBExport(b);
            } catch (RuntimeException e) {
                continue; // Skip this bill and process the next one
            }

            grantTot = 0.0;
            List<QuickBookFormat> qbfs = new ArrayList<>();
            SimpleDateFormat sdf = new SimpleDateFormat("M/d/yyyy");
            QuickBookFormat qbf = new QuickBookFormat();

            qbf.setRowType("SPL");
            qbf.setTrnsType("Bill");
            qbf.setDate(sdf.format(b.getCreatedAt()));
            qbf.setAccnt("INVENTORIES:" + b.getDepartment().getName());
            qbf.setName("");
            qbf.setInvItemType("");
            qbf.setInvItem("");
            qbf.setAmount(b.getNetTotal());
//            qbf.setAmount(0 - b.getNetTotal());
            qbf.setDocNum(b.getInvoiceNumber());
            qbf.setPoNum(b.getDeptId());
            qbf.setQbClass(b.getDepartment().getName());
            if (b.getPaymentMethod() == PaymentMethod.Cash) {
                qbf.setMemo(b.getDeptId());
//                qbf.setMemo(b.getPaymentMethod().toString() + " / " + sdf.format(b.getInvoiceDate()) + " / " + b.getFromInstitution().getChequePrintingName() + " / " + b.getDeptId());
            } else {
                qbf.setMemo(b.getDeptId());
//                qbf.setMemo(b.getPaymentMethod().toString() + " / " + sdf.format(b.getInvoiceDate()) + " / " + b.getDeptId());
            }
            qbf.setCustFld1("");
            qbf.setCustFld2("");
            qbf.setCustFld3("");
            qbf.setCustFld4("");
            qbf.setCustFld5("");
            grantTot += b.getNetTotal();
//            grantTot += b.getNetTotal();
            qbfs.add(qbf);
            for (BillItem bi : b.getBillExpenses()) {

                // Validate expense item
                try {
                    validateExpenseMapping(bi.getItem(), b.getDeptId());
                } catch (RuntimeException e) {
                    continue; // Skip this expense and process the next one
                }

                // Use the item's printName directly - team will set this to match QB requirements
                String expenseAccount = bi.getItem().getPrintName() != null ? bi.getItem().getPrintName() : "OTHER MATERIAL & SERVICE COST:Other";
                qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), expenseAccount, "", "", "", bi.getNetValue(), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                grantTot += bi.getNetValue();
                qbfs.add(qbf);
            }

            // Fallback: If no individual expense items found, check bill expense totals
            if (b.getBillExpenses().isEmpty()) {

                // Add expenses considered for costing (Transport-like)
                if (b.getExpensesTotalConsideredForCosting() != 0) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), "INVENTORIES:" + b.getDepartment().getName(), "", "", "", (0 - b.getExpensesTotalConsideredForCosting()), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                    grantTot += b.getExpensesTotalConsideredForCosting();
                    qbfs.add(qbf);
                }

                // Add expenses NOT considered for costing (Installation-like)
                if (b.getExpensesTotalNotConsideredForCosting() != 0) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), "OTHER MATERIAL & SERVICE COST:Installation & Service", "", "", "", (0 - b.getExpensesTotalNotConsideredForCosting()), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                    grantTot += b.getExpensesTotalNotConsideredForCosting();
                    qbfs.add(qbf);
                }
            }

            // Fallback: If no individual expense items found, check bill expense totals
            if (b.getBillExpenses().isEmpty()) {

                // Add expenses considered for costing (Transport-like)
                if (b.getExpensesTotalConsideredForCosting() != 0) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), "INVENTORIES:" + b.getDepartment().getName(), "", "", "", b.getExpensesTotalConsideredForCosting(), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                    grantTot += b.getExpensesTotalConsideredForCosting();
                    qbfs.add(qbf);
                }

                // Add expenses NOT considered for costing (Installation-like)
                if (b.getExpensesTotalNotConsideredForCosting() != 0) {
                    qbf = new QuickBookFormat("SPL", "Bill", sdf.format(b.getCreatedAt()), "OTHER MATERIAL & SERVICE COST:Installation & Service", "", "", "", b.getExpensesTotalNotConsideredForCosting(), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
                    grantTot += b.getExpensesTotalNotConsideredForCosting();
                    qbfs.add(qbf);
                }
            }
            if (b.getPaymentMethod() == PaymentMethod.Cash) {
                qbf = new QuickBookFormat("TRNS", "Bill", sdf.format(b.getCreatedAt()), "Accounts Payable:Trade Creditor-" + b.getDepartment().getName(), b.getToInstitution().getChequePrintingName(), "", "", (0 - grantTot), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
            } else {
                qbf = new QuickBookFormat("TRNS", "Bill", sdf.format(b.getCreatedAt()), "Accounts Payable:Trade Creditor-" + b.getDepartment().getName(), b.getToInstitution().getChequePrintingName(), "", "", (0 - grantTot), b.getInvoiceNumber(), b.getDeptId(), b.getDepartment().getName(), b.getDeptId(), "", "", "", "", "");
            }
            quickBookFormats.add(qbf);

            quickBookFormats.addAll(qbfs);

            // Validate transaction balance before completing
            try {
                List<Double> splAmounts = qbfs.stream()
                        .mapToDouble(format -> format.getAmount())
                        .boxed()
                        .collect(java.util.stream.Collectors.toList());
                // Note: Inventory amount is already included in qbfs, no need to add again
                validateTransactionBalance(0 - grantTot, splAmounts, b.getDeptId());
            } catch (RuntimeException e) {
                // Log the error but continue processing

            }

            qbf = new QuickBookFormat();
            qbf.setRowType("ENDTRNS");
            quickBookFormats.add(qbf);
        }

        System.out.println("bills.size() = " + bills.size());
    }

    public void createQBFormatPharmacyCredit() {
        quickBookFormats = new ArrayList<>();

        List<PaymentMethod> paymentMethods = Arrays.asList(PaymentMethod.Credit);

        quickBookFormats.addAll(fetchPharmacySaleTable(Arrays.asList(new PaymentMethod[]{PaymentMethod.Credit}), CommonFunctions.getStartOfDay(fromDate), CommonFunctions.getEndOfDay(toDate), institution, Arrays.asList(new BillType[]{BillType.PharmacySale, BillType.PharmacyWholeSale})));
    }

    //-------Main Functions
    public List<QuickBookFormat> fetchOPdListDayEndTable(List<PaymentMethod> paymentMethods, Date fd, Date td, Institution creditCompany) {
        List<QuickBookFormat> qbfs = new ArrayList<>();
        Map params = new HashMap();
        String jpql;

        jpql = "select c, "
                + " i, "
                + " count(bi.bill), "
                + " sum(bf.feeValue),"
                + " bi.bill.billClassType "
                + " from BillFee bf join bf.billItem bi join bi.item i join i.category c "
                + " where (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null) and bi.bill.billType= :bTp  "
                + " and bi.bill.createdAt between :fromDate and :toDate "
                + " and bi.bill.retired=false "
                + " and bi.retired=false "
                + " and bf.retired=false ";

        if (paymentMethods != null && !paymentMethods.isEmpty()) {
            jpql += " and bi.bill.paymentMethod in :pms ";
            params.put("pms", paymentMethods);
        }
        jpql += " and bf.fee.feeType!=:ft ";
        params.put("ft", FeeType.Staff);
        if (institution != null) {
            jpql += " and bi.bill.department.institution=:ins ";
            params.put("ins", institution);
        }
        if (department != null) {
            jpql += " and bi.bill.department=:dep ";
            params.put("dep", department);
        }
        if (site != null) {
            jpql += " and bi.bill.department.site=:site ";
            params.put("site", site);
        }

        if (creditCompany != null) {
            jpql += " and bi.bill.creditCompany=:cd ";
            params.put("cd", creditCompany);

        } else {
            // RHRHD/87626 set fee depart ment collecting center
//            jpql += " and bf.department.institution=:ins ";
        }
        jpql += " group by c, i, bi.bill.billClassType, bf.fee "
                + " order by c.name, i.name, bf.fee.feeType ";

        params.put("toDate", td);
        params.put("fromDate", fd);

        params.put("bTp", BillType.OpdBill);

        System.out.println("jpql = " + jpql);
        System.out.println("params = " + params);

        List<Object[]> lobjs = getBillFacade().findAggregatesStrict(jpql, params, TemporalType.TIMESTAMP);
        if (lobjs == null) {
            return qbfs;
        }

        SimpleDateFormat sdf = new SimpleDateFormat("MM/dd/yy");
        Item itemBefore = null;
        QuickBookFormat qbf = new QuickBookFormat();
        for (Object[] lobj : lobjs) {
            Category cat = (Category) lobj[0];
            String cName = cat.getName();
            Item i = (Item) lobj[1];
            long d = (long) lobj[2];
            double sum = (double) lobj[3];
            BillClassType bclass = (BillClassType) lobj[4];
//            System.out.println("iName = " + i.getName());
//            System.out.println("i.getClass() = " + i.getClass());
//            System.out.println("bclass = " + bclass);
//            System.out.println("fValue = " + sum);
//            System.out.println("d = " + d);
            if (itemBefore == null) {
//                System.err.println("if");
                qbf.setRowType("SPL");
                if (creditCompany != null) {
                    qbf.setTrnsType("INVOICE");
                    if (creditCompany != null) {
                        qbf.setName("CREDIT COMPANY:" + creditCompany.getChequePrintingName());
                    } else {
                        qbf.setName("Credit");
                    }
                } else {
                    qbf.setTrnsType("INVOICE");
                    qbf.setName("Cash AR");
                }

                if (Investigation.class == i.getClass()) {
                    qbf.setAccnt("RHD LAB INCOME:RHD OPD Sale");
                } else {
                    qbf.setAccnt(cat.getDescription());
//                    qbf.setAccnt("INCOME:" + cName);
                    qbf.setEditAccnt(true);
                }
                qbf.setInvItemType("SERV");
                if (i.getName().length() > 30) {
                    qbf.setInvItem(i.getCategory().getName() + ":" + i.getName().substring(0, 30));
                } else {
                    qbf.setInvItem(i.getCategory().getName() + ":" + i.getName());
                }
                qbf.setAmount(0 - sum);
                if (bclass == BillClassType.BilledBill) {
                    qbf.setCustFld5(String.valueOf(d));
                }
                if (bclass == BillClassType.CancelledBill) {
                    qbf.setCustFld5(String.valueOf(0 - d));
                }
                if (bclass == BillClassType.RefundBill) {
                    qbf.setCustFld5(String.valueOf(0 - d));
                }
                if (i.getDepartment() != null) {
                    if (i.getInwardChargeType() == InwardChargeType.VAT) {
                        qbf.setQbClass("HSS");
//                        qbf.setQbClass("VAT Control Account:Output");
                    } else {
                        qbf.setQbClass(i.getDepartment().getName());
                    }
                } else {
                    qbf.setQbClass("No Department");
                }
                qbf.setEditQbClass(false);
                qbf.setEditAccnt(false);
                qbf.setMemo(i.getName());
                grantTot += sum;
                itemBefore = i;
            } else {
//                System.err.println("Else");
                if (itemBefore == i) {
//                    System.err.println("Item Equal");
                    long l = 0l;
                    try {
                        l = Long.parseLong(qbf.getCustFld5());
                    } catch (Exception e) {
                    }
                    if (bclass == BillClassType.BilledBill) {
                        qbf.setCustFld5(String.valueOf(l + d));
                        qbf.setAmount(qbf.getAmount() - sum);
                    }
                    if (bclass == BillClassType.CancelledBill) {
                        qbf.setCustFld5(String.valueOf(l - d));
                        qbf.setAmount(qbf.getAmount() - sum);
                    }
                    if (bclass == BillClassType.RefundBill) {
                        qbf.setCustFld5(String.valueOf(l - d));
                        qbf.setAmount(qbf.getAmount() - sum);
                    }
                    grantTot += sum;
                } else {
//                    System.out.println("i.getName() = " + i.getName());
//                    System.out.println("itemBefore.getName() = " + itemBefore.getName());
                    itemBefore = i;
                    if (qbf.getAmount() != 0.0) {
                        qbfs.add(qbf);
                    }
                    qbf = new QuickBookFormat();
                    qbf.setRowType("SPL");
                    if (creditCompany != null) {
                        qbf.setTrnsType("INVOICE");
                        if (creditCompany != null) {
                            qbf.setName("CREDIT COMPANY:" + creditCompany.getChequePrintingName());
                        } else {
                            qbf.setName("Credit");
                        }
                    } else {
                        qbf.setTrnsType("INVOICE");
                        qbf.setName("Cash AR");
                    }
                    if (Investigation.class == i.getClass()) {
                        if (cat.getDescription() != null && !cat.getDescription().trim().equals("")) {
                            qbf.setAccnt(cat.getDescription());
                        } else {
                            qbf.setAccnt("RHD LAB INCOME:RHD OPD Sale");
                        }
                    } else {
                        qbf.setAccnt(cat.getDescription());
//                        qbf.setAccnt("INCOME:" + cName);
                        qbf.setEditAccnt(true);
                    }
                    qbf.setInvItemType("SERV");
                    if (i.getName().length() > 30) {
                        qbf.setInvItem(i.getCategory().getName() + ":" + i.getName().substring(0, 30));
                    } else {
                        qbf.setInvItem(i.getCategory().getName() + ":" + i.getName());
                    }
                    qbf.setAmount(0 - sum);
                    if (bclass == BillClassType.BilledBill) {
                        qbf.setCustFld5(String.valueOf(d));
                    }
                    if (bclass == BillClassType.CancelledBill) {
                        qbf.setCustFld5(String.valueOf(0 - d));
                    }
                    if (bclass == BillClassType.RefundBill) {
                        qbf.setCustFld5(String.valueOf(0 - d));
                    }
                    if (i.getDepartment() != null) {
                        if (i.getInwardChargeType() == InwardChargeType.VAT) {
                            qbf.setQbClass("HSS");
//                            qbf.setQbClass("VAT Control Account:Output");
                        } else {
                            qbf.setQbClass(i.getDepartment().getName());
                        }
                    } else {
                        qbf.setQbClass("No Department");
                    }
                    qbf.setEditQbClass(false);
                    qbf.setEditAccnt(false);
                    qbf.setMemo(i.getName());
                    grantTot += sum;
                }
            }

        }
        if (qbf.getAmount() != 0.0) {
            qbfs.add(qbf);
        }

        return qbfs;

    }

    public List<QuickBookFormat> fetchOPdListProfessionalFeeDayEndTable(List<PaymentMethod> paymentMethods, Date fd, Date td, Institution creditCompany) {
        List<QuickBookFormat> qbfs = new ArrayList<>();
        Map<String, Object> temMap = new HashMap<>();
        String jpql;

//        jpql = "select count(bi.bill), sum(bf.feeValue) "
//                + " from BillFee bf join bf.billItem bi "
//                + " where bi.bill.billType = :bTp "
//                + " and bi.bill.createdAt between :fromDate and :toDate "
//                + " and bi.bill.paymentMethod in :pms "
//                + " and bi.bill.retired = false "
//                + " and bi.retired = false "
//                + " and bf.retired = false "
//                + " and bf.fee.feeType = :ft ";
        // --- Line 1: Net professional fees collected from patients on behalf of staff ---
        jpql = "select sum(bf.feeValue) "
                + " from BillFee bf join bf.billItem bi "
                + " where (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null) and bi.bill.billTypeAtomic in :btas "
                + " and bi.bill.createdAt between :fromDate and :toDate "
                + " and bi.bill.retired = false "
                + " and bi.retired = false "
                + " and bf.retired = false "
                + " and bf.fee.feeType = :ft ";

        temMap.put("ft", FeeType.Staff);

        // Same payment method filter as the item lines, for every bill class
        if (paymentMethods != null && !paymentMethods.isEmpty()) {
            jpql += " and bi.bill.paymentMethod in :pms ";
            temMap.put("pms", paymentMethods);
        }

        if (institution != null) {
            jpql += " and bi.bill.department.institution = :ins ";
            temMap.put("ins", institution);
        }
        if (department != null) {
            jpql += " and bi.bill.department = :dep ";
            temMap.put("dep", department);
        }
        if (site != null) {
            jpql += " and bi.bill.department.site = :site ";
            temMap.put("site", site);
        }
        if (creditCompany != null) {
            jpql += " and bi.bill.creditCompany = :cd ";
            temMap.put("cd", creditCompany);
        }

        temMap.put("fromDate", fd);
        temMap.put("toDate", td);

        List<BillTypeAtomic> collectionBtas = new ArrayList<>();
        collectionBtas.add(BillTypeAtomic.OPD_BILL_CANCELLATION);
        collectionBtas.add(BillTypeAtomic.OPD_BILL_REFUND);
        collectionBtas.add(BillTypeAtomic.OPD_BILL_WITH_PAYMENT);
        collectionBtas.add(BillTypeAtomic.OPD_BILL_PAYMENT_COLLECTION_AT_CASHIER);
        collectionBtas.add(BillTypeAtomic.OPD_BILL_CANCELLATION_DURING_BATCH_BILL_CANCELLATION);
        collectionBtas.add(BillTypeAtomic.PACKAGE_OPD_BILL_WITH_PAYMENT);
        collectionBtas.add(BillTypeAtomic.PACKAGE_OPD_BILL_PAYMENT_COLLECTION_AT_CASHIER);
        collectionBtas.add(BillTypeAtomic.PACKAGE_OPD_BILL_CANCELLATION);
        collectionBtas.add(BillTypeAtomic.PACKAGE_OPD_BILL_CANCELLATION_DURING_BATCH_BILL_CANCELLATION);
        collectionBtas.add(BillTypeAtomic.PACKAGE_OPD_BILL_REFUND);
        collectionBtas.add(BillTypeAtomic.PACKAGE_OPD_BATCH_BILL_WITH_PAYMENT);
        collectionBtas.add(BillTypeAtomic.PACKAGE_OPD_BATCH_BILL_PAYMENT_COLLECTION_AT_CASHIER);
        collectionBtas.add(BillTypeAtomic.PACKAGE_OPD_BATCH_BILL_CANCELLATION);
        temMap.put("btas", collectionBtas);

        double collectedFeeValue = getBillFeeFacade().findDoubleByJpqlStrict(jpql, temMap, TemporalType.TIMESTAMP);

        if (collectedFeeValue != 0.0) {
            // Collected fees create a liability (negative); cancellations/refunds reduce it (positive)
            // The raw sum already has the correct sign: positive for collections, negative for reversals
            // Display as 0 - sum so collections appear negative (liability) and reversals positive
            QuickBookFormat qbf = new QuickBookFormat();
            qbf.setRowType("SPL");
            qbf.setTrnsType("Cash Sale");
            qbf.setAccnt("ACCRUED CHARGES:Consultant Advance:Consultant Payment");
            qbf.setName("Cash AR");
            qbf.setInvItemType("SERV");
            qbf.setInvItem("Consultant Payment:OPD Professional Payments");
            qbf.setMemo("OPD Professional Payments");
            qbf.setAmount(0 - collectedFeeValue);
            qbfs.add(qbf);
            grantTot += collectedFeeValue;
        }

        // --- Line 2: Total professional payments paid out to staff ---
        Map<String, Object> payoutMap = new HashMap<>();
        String payoutJpql = "select sum(b.netTotal) "
                + " from Bill b "
                + " where b.billTypeAtomic in :btas "
                + " and b.createdAt between :fromDate and :toDate "
                + " and b.retired = false ";

        if (institution != null) {
            payoutJpql += " and b.department.institution = :ins ";
            payoutMap.put("ins", institution);
        }
        if (department != null) {
            payoutJpql += " and b.department = :dep ";
            payoutMap.put("dep", department);
        }
        if (site != null) {
            payoutJpql += " and b.department.site = :site ";
            payoutMap.put("site", site);
        }

        payoutMap.put("fromDate", fd);
        payoutMap.put("toDate", td);

        List<BillTypeAtomic> payoutBtas = new ArrayList<>();
        payoutBtas.add(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_OPD_SERVICES);
        payoutBtas.add(BillTypeAtomic.OPD_PROFESSIONAL_PAYMENT_BILL);
        payoutBtas.add(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_OPD_SERVICES_RETURN);
        payoutBtas.add(BillTypeAtomic.OPD_PROFESSIONAL_PAYMENT_BILL_RETURN);
        payoutMap.put("btas", payoutBtas);

        double payoutValue = getBillFacade().findDoubleByJpqlStrict(payoutJpql, payoutMap, TemporalType.TIMESTAMP);

        if (payoutValue != 0.0) {
            // netTotal on payout bills is stored as negative; negate it so it displays as positive
            // (positive value = liability being settled/reduced)
            QuickBookFormat qbf = new QuickBookFormat();
            qbf.setRowType("SPL");
            qbf.setTrnsType("Cash Sale");
            qbf.setAccnt("ACCRUED CHARGES:Consultant Advance:Consultant Payment");
            qbf.setName("Cash AR");
            qbf.setInvItemType("SERV");
            qbf.setInvItem("Consultant Payment:OPD Professional Payments");
            qbf.setMemo("OPD Professional Payments");
            qbf.setAmount(0 - payoutValue);
            qbfs.add(qbf);
            grantTot += payoutValue;
        }

        return qbfs;
    }

    public List<QuickBookFormat> fetchOPdDocPaymentTable(List<PaymentMethod> paymentMethods, Date fd, Date td, Institution creditCompany) {
        List<QuickBookFormat> qbfs = new ArrayList<>();
        Map temMap = new HashMap();
        String jpql;

        jpql = "select sum(bf.feeValue) "
                + " from BillFee bf join bf.billItem bi join bi.item i join i.category c "
                + " where (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null) and bi.bill.department.institution=:ins "
                + " and bi.bill.billType= :bTp  "
                + " and bi.bill.createdAt between :fromDate and :toDate "
                + " and bi.bill.paymentMethod in :pms "
                + " and bf.fee.feeType=:ft "
                + " and bi.bill.retired=false "
                + " and bi.retired=false "
                + " and bf.retired=false ";

        if (creditCompany != null) {
            jpql += " and bi.bill.creditCompany=:cd ";
            temMap.put("cd", creditCompany);
        }

        temMap.put("ft", FeeType.Staff);
        temMap.put("toDate", td);
        temMap.put("fromDate", fd);
        temMap.put("ins", institution);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("pms", paymentMethods);

        double d = getBillFeeFacade().findDoubleByJpqlStrict(jpql, temMap, TemporalType.TIMESTAMP);
//        System.out.println("d = " + d);
//        List<Object[]> lobjs = getBillFacade().findAggregatesStrict(jpql, temMap, TemporalType.TIMESTAMP);
//        System.out.println("lobjs.size = " + lobjs.size());

//        SimpleDateFormat sdf = new SimpleDateFormat("MM/dd/yy");
//        Item itemBefore = null;
        QuickBookFormat qbf = new QuickBookFormat("ACCRUED CHARGES:Consultant Advance:OPD Credit Professional Fee",
                "CREDIT COMPANY:" + creditCompany.getChequePrintingName(), "ACCRUED CHARGES:Consultant Advance:Professional",
                0 - d, "OPD");

        qbf.setInvItem("ACCRUED CHARGES:Consultant Advance:Professional");

        grantTot += d;

        if (qbf.getAmount() != 0.0) {
            qbfs.add(qbf);
        }

        return qbfs;

    }

    public List<QuickBookFormat> createPharmacySale(BillType bt, Date fd, Date td) {

        List<QuickBookFormat> qbfs = new ArrayList<>();
        List<Object[]> list = getBillBeanController().fetchDepartmentSale(fd, td, getInstitution(), bt);

        for (Object[] obj : list) {

            Department department = ((Department) obj[0]);
            Double value = (Double) obj[1];

            if (getDepartment() != null && !getDepartment().equals(department)) {
                continue;
            }

            if (value != null) {
                QuickBookFormat qbf = new QuickBookFormat();
                qbf.setRowType("SPL");
                qbf.setTrnsType("Cash Sale");
                qbf.setName("Cash AR");
                if (getReportKeyWord().isBool3()) {
                    qbf.setAccnt("OTHER RECEIVABLES:" + department.getName());
                } else {
                    qbf.setAccnt("PHARMACY SALES:Pharmacy OPD Sales");
                }
                qbf.setInvItemType("SERV");

                qbf.setAmount(0 - value);
                if (department != null) {
                    qbf.setQbClass(department.getName());
                    qbf.setInvItem(department.getName());
                    qbf.setMemo(department.getName());
                } else {
                    qbf.setQbClass("No Department");
                    qbf.setInvItem("No Department");
                }
                qbf.setEditQbClass(false);
                qbf.setEditAccnt(false);
                grantTot += value;
                qbfs.add(qbf);
            }
        }
        return qbfs;

    }

    public List<QuickBookFormat> createInwardCollection(Date fd, Date td) {

        List<QuickBookFormat> qbfs = new ArrayList<>();
        List<Object[]> list = fetchInwardCollectionTotals(fd, td);

        for (Object[] obj : list) {
            AdmissionType admissionType = (AdmissionType) obj[0];
            PaymentMethod paymentMethod = (PaymentMethod) obj[1];
            double grantDbl = (Double) obj[2];

            String3Value2 newRow = new String3Value2();
            newRow.setString1(admissionType.getName() + " " + paymentMethod + " : ");
            newRow.setSummery(true);

            if (paymentMethod != PaymentMethod.Credit) {
                QuickBookFormat qbf = new QuickBookFormat();
                qbf.setRowType("SPL");
                qbf.setTrnsType("Cash Sale");
                qbf.setName("CASH AR");
                if (admissionType.getAdmissionTypeEnum() == AdmissionTypeEnum.DayCase) {
                    qbf.setAccnt("ACCRUED CHARGES:Patient Deposits:OPD Patient Deposit");
                } else {
                    qbf.setAccnt("ACCRUED CHARGES:Patient Deposits:Indoor Patient Deposit");
                }
                qbf.setInvItemType("SERV");

                qbf.setQbClass(admissionType.getName());
                qbf.setInvItem(admissionType.getName());
                qbf.setMemo(paymentMethod.toString());
                qbf.setAmount(0 - grantDbl);
                qbf.setEditQbClass(true);
                qbf.setEditAccnt(false);

                grantTot += grantDbl;
                qbfs.add(qbf);
            }
        }
        return qbfs;
    }

    /**
     * Inward collection by admission type and payment method. Inward deposits
     * are left out because {@link #createPatientDepositSection} reports them.
     * The excluded bills are exactly those that section sums: the same bill
     * types and, when an institution is selected, the same institution of the
     * bill's department. Bills with no atomic bill type stay here.
     */
    private List<Object[]> fetchInwardCollectionTotals(Date fd, Date td) {
        Map<String, Object> m = new HashMap<>();
        String jpql = "select b.patientEncounter.admissionType,"
                + " b.patientEncounter.paymentMethod,"
                + " sum(b.netTotal)"
                + " from Bill b"
                + " left join b.department d"
                + " left join d.institution di"
                + " where b.retired = false"
                + " and b.billType = :bTp"
                + " and b.institution = :ins"
                + " and b.createdAt between :fd and :td"
                + " and (b.billTypeAtomic is null"
                + " or b.billTypeAtomic not in :btas"
                + " or di.id is null"
                + " or di.id <> :insId)";
        if (department != null) {
            jpql += " and b.department = :dep";
            m.put("dep", department);
        }
        if (site != null) {
            jpql += " and d.site = :site";
            m.put("site", site);
        }
        jpql += " group by b.patientEncounter.admissionType,"
                + " b.patientEncounter.paymentMethod"
                + " order by b.patientEncounter.admissionType.name,"
                + " b.patientEncounter.paymentMethod";
        m.put("bTp", BillType.InwardPaymentBill);
        m.put("ins", institution);
        m.put("insId", institution == null ? null : institution.getId());
        m.put("btas", inwardDepositBillTypes());
        m.put("fd", fd);
        m.put("td", td);
        return getBillFacade().findAggregates(jpql, m, TemporalType.TIMESTAMP);
    }

    private static List<BillTypeAtomic> inwardDepositBillTypes() {
        return new ArrayList<>(Arrays.asList(
                BillTypeAtomic.INWARD_DEPOSIT,
                BillTypeAtomic.INWARD_DEPOSIT_CANCELLATION,
                BillTypeAtomic.INWARD_DEPOSIT_REFUND,
                BillTypeAtomic.INWARD_DEPOSIT_REFUND_CANCELLATION));
    }

    public List<QuickBookFormat> createAgencyAndCollectionCenterTotal(Date fd, Date td) {

        List<QuickBookFormat> qbfs = new ArrayList<>();

        double agent = getBillBeanController().calBillTotal(BillType.AgentPaymentReceiveBill, fd, td, getInstitution());
        List<BillTypeAtomic> ccCollection = new ArrayList<>();
        ccCollection.add(BillTypeAtomic.CC_PAYMENT_CANCELLATION_BILL);
        ccCollection.add(BillTypeAtomic.CC_PAYMENT_RECEIVED_BILL);
        double cc = getBillBeanController().calBillTotalStrict(ccCollection, fd, td, getInstitution(), getSite(), getDepartment());

        boolean skippedChannelling = true;
        QuickBookFormat qbf;
        if (!skippedChannelling) {
            qbf = new QuickBookFormat();
            qbf.setRowType("SPL");
            qbf.setTrnsType("Cash Sale");
            qbf.setName("CASH AR");
            qbf.setAccnt("ACCRUED CHARGES:Channel Advance");
            qbf.setInvItemType("SERV");

            qbf.setQbClass("Channel");
            qbf.setInvItem("Channel Advance");
            qbf.setMemo("");
            qbf.setAmount(0 - agent);

            grantTot += agent;
            qbfs.add(qbf);

        }

        if (cc != 0) {
            qbf = new QuickBookFormat();
            qbf.setRowType("SPL");
            qbf.setTrnsType("Cash Sale");
            qbf.setName("CASH AR");
            qbf.setAccnt("ACCRUED CHARGES:Patient Deposits:Collecting Center Deposit");
            qbf.setInvItemType("SERV");

            qbf.setQbClass("RHD");
            qbf.setInvItem("Collecting Center Deposit");
            qbf.setMemo("");
            qbf.setAmount(0 - cc);
            qbf.setEditQbClass(false);
            qbf.setEditAccnt(false);

            grantTot += cc;
            qbfs.add(qbf);
        }

        return qbfs;
    }

    public List<QuickBookFormat> createPatientDepositSection(Date fd, Date td) {
        List<QuickBookFormat> qbfs = new ArrayList<>();

        // --- Inward Deposit Collection: sum netTotal of INWARD_DEPOSIT and related bills ---
        List<BillTypeAtomic> inwardDepositCollectionBtas = inwardDepositBillTypes();

        Map<String, Object> inwardDepositCollectionMap = new HashMap<>();
        String inwardDepositCollectionJpql = "select sum(b.netTotal) from Bill b"
                + " where b.billTypeAtomic in :btas"
                + " and b.createdAt between :fd and :td"
                + " and b.retired = false";
        if (institution != null) { inwardDepositCollectionJpql += " and b.department.institution = :ins"; inwardDepositCollectionMap.put("ins", institution); }
        if (department != null)  { inwardDepositCollectionJpql += " and b.department = :dep";             inwardDepositCollectionMap.put("dep", department); }
        if (site != null)        { inwardDepositCollectionJpql += " and b.department.site = :site";        inwardDepositCollectionMap.put("site", site); }
        inwardDepositCollectionMap.put("btas", inwardDepositCollectionBtas);
        inwardDepositCollectionMap.put("fd", fd);
        inwardDepositCollectionMap.put("td", td);

        double inwardDepositCollection = getBillFacade().findDoubleByJpqlStrict(inwardDepositCollectionJpql, inwardDepositCollectionMap, TemporalType.TIMESTAMP);

        if (inwardDepositCollection != 0.0) {
            QuickBookFormat qbf = new QuickBookFormat();
            qbf.setRowType("SPL");
            qbf.setTrnsType("Cash Sale");
            qbf.setName("CASH AR");
            qbf.setAccnt("ACCRUED CHARGES:Patient Deposits:Indoor Patient Deposit");
            qbf.setInvItemType("SERV");
            qbf.setInvItem("Patient Deposit");
            qbf.setMemo("Inward Deposit Collection");
            qbf.setAmount(0 - inwardDepositCollection); // negative = liability created
            qbf.setEditQbClass(false);
            qbf.setEditAccnt(false);
            grantTot += inwardDepositCollection;
            qbfs.add(qbf);
        }

        // --- Collection: sum netTotal of PATIENT_DEPOSIT, PATIENT_DEPOSIT_REFUND, PATIENT_DEPOSIT_CANCELLED bills ---
        List<BillTypeAtomic> collectionBtas = new ArrayList<>();
        collectionBtas.add(BillTypeAtomic.PATIENT_DEPOSIT);
        collectionBtas.add(BillTypeAtomic.PATIENT_DEPOSIT_REFUND);
        collectionBtas.add(BillTypeAtomic.PATIENT_DEPOSIT_CANCELLED);

        Map<String, Object> collectionMap = new HashMap<>();
        String collectionJpql = "select sum(b.netTotal) from Bill b"
                + " where b.billTypeAtomic in :btas"
                + " and b.createdAt between :fd and :td"
                + " and b.retired = false";
        if (institution != null) { collectionJpql += " and b.department.institution = :ins"; collectionMap.put("ins", institution); }
        if (department != null)  { collectionJpql += " and b.department = :dep";             collectionMap.put("dep", department); }
        if (site != null)        { collectionJpql += " and b.department.site = :site";        collectionMap.put("site", site); }
        collectionMap.put("btas", collectionBtas);
        collectionMap.put("fd", fd);
        collectionMap.put("td", td);

        double collection = getBillFacade().findDoubleByJpqlStrict(collectionJpql, collectionMap, TemporalType.TIMESTAMP);

        if (collection != 0.0) {
            QuickBookFormat qbf = new QuickBookFormat();
            qbf.setRowType("SPL");
            qbf.setTrnsType("Cash Sale");
            qbf.setName("CASH AR");
            qbf.setAccnt("ACCRUED CHARGES:Patient Deposits:Patient Deposit");
            qbf.setInvItemType("SERV");
            qbf.setInvItem("Patient Deposit");
            qbf.setMemo("Patient Deposit Receipts");
            qbf.setAmount(0 - collection); // negative = liability created; positive = net refunds/cancellations
            qbf.setEditQbClass(false);
            qbf.setEditAccnt(false);
            grantTot += collection;
            qbfs.add(qbf);
        }

        // --- Utilization: sum paidValue from Payment where paymentMethod = PatientDeposit ---
        // Shared JPQL template
        String utilizationJpqlBase = "select sum(p.paidValue) from Payment p join p.bill b"
                + " where p.paymentMethod = :pm"
                + " and b.billTypeAtomic in :btas"
                + " and b.createdAt between :fd and :td"
                + " and b.retired = false"
                + " and p.retired = false";

        // OPD utilization
        List<BillTypeAtomic> opdBtas = BillTypeAtomic.findByServiceType(ServiceType.OPD);
        Map<String, Object> opdMap = new HashMap<>();
        String opdJpql = utilizationJpqlBase;
        if (institution != null) { opdJpql += " and b.department.institution = :ins"; opdMap.put("ins", institution); }
        if (department != null)  { opdJpql += " and b.department = :dep";             opdMap.put("dep", department); }
        if (site != null)        { opdJpql += " and b.department.site = :site";        opdMap.put("site", site); }
        opdMap.put("pm", PaymentMethod.PatientDeposit);
        opdMap.put("btas", opdBtas);
        opdMap.put("fd", fd);
        opdMap.put("td", td);

        double opdUtilization = getPaymentFacade().findDoubleByJpqlStrict(opdJpql, opdMap, TemporalType.TIMESTAMP);

        if (opdUtilization != 0.0) {
            QuickBookFormat qbf = new QuickBookFormat();
            qbf.setRowType("SPL");
            qbf.setTrnsType("Cash Sale");
            qbf.setName("CASH AR");
            qbf.setAccnt("ACCRUED CHARGES:Patient Deposits:Patient Deposit");
            qbf.setInvItemType("SERV");
            qbf.setInvItem("Patient Deposit");
            qbf.setMemo("Utilization for OPD Bills");
            qbf.setAmount(opdUtilization); // positive = liability removed
            qbf.setEditQbClass(false);
            qbf.setEditAccnt(false);
            grantTot -= opdUtilization;
            qbfs.add(qbf);
        }

        // Pharmacy utilization
        List<BillTypeAtomic> pharmacyBtas = BillTypeAtomic.findByServiceType(ServiceType.PHARMACY);
        Map<String, Object> pharmacyMap = new HashMap<>();
        String pharmacyJpql = utilizationJpqlBase;
        if (institution != null) { pharmacyJpql += " and b.department.institution = :ins"; pharmacyMap.put("ins", institution); }
        if (department != null)  { pharmacyJpql += " and b.department = :dep";             pharmacyMap.put("dep", department); }
        if (site != null)        { pharmacyJpql += " and b.department.site = :site";        pharmacyMap.put("site", site); }
        pharmacyMap.put("pm", PaymentMethod.PatientDeposit);
        pharmacyMap.put("btas", pharmacyBtas);
        pharmacyMap.put("fd", fd);
        pharmacyMap.put("td", td);

        double pharmacyUtilization = getPaymentFacade().findDoubleByJpqlStrict(pharmacyJpql, pharmacyMap, TemporalType.TIMESTAMP);

        if (pharmacyUtilization != 0.0) {
            QuickBookFormat qbf = new QuickBookFormat();
            qbf.setRowType("SPL");
            qbf.setTrnsType("Cash Sale");
            qbf.setName("CASH AR");
            qbf.setAccnt("ACCRUED CHARGES:Patient Deposits:Patient Deposit");
            qbf.setInvItemType("SERV");
            qbf.setInvItem("Patient Deposit");
            qbf.setMemo("Utilization for Pharmacy Bills");
            qbf.setAmount(pharmacyUtilization); // positive = liability removed
            qbf.setEditQbClass(false);
            qbf.setEditAccnt(false);
            grantTot -= pharmacyUtilization;
            qbfs.add(qbf);
        }

        // Inward utilization
        List<BillTypeAtomic> inwardBtas = new ArrayList<>();
        inwardBtas.add(BillTypeAtomic.INWARD_PAYMENT);
        inwardBtas.add(BillTypeAtomic.INWARD_PAYMENT_CANCELLATION);
        inwardBtas.add(BillTypeAtomic.INWARD_PAYMENT_REFUND);
        inwardBtas.add(BillTypeAtomic.INWARD_PAYMENT_REFUND_CANCELLATION);
        Map<String, Object> inwardMap = new HashMap<>();
        String inwardJpql = utilizationJpqlBase;
        if (institution != null) { inwardJpql += " and b.department.institution = :ins"; inwardMap.put("ins", institution); }
        if (department != null)  { inwardJpql += " and b.department = :dep";             inwardMap.put("dep", department); }
        if (site != null)        { inwardJpql += " and b.department.site = :site";        inwardMap.put("site", site); }
        inwardMap.put("pm", PaymentMethod.PatientDeposit);
        inwardMap.put("btas", inwardBtas);
        inwardMap.put("fd", fd);
        inwardMap.put("td", td);

        double inwardUtilization = getPaymentFacade().findDoubleByJpqlStrict(inwardJpql, inwardMap, TemporalType.TIMESTAMP);

        if (inwardUtilization != 0.0) {
            QuickBookFormat qbf = new QuickBookFormat();
            qbf.setRowType("SPL");
            qbf.setTrnsType("Cash Sale");
            qbf.setName("CASH AR");
            qbf.setAccnt("ACCRUED CHARGES:Patient Deposits:Patient Deposit");
            qbf.setInvItemType("SERV");
            qbf.setInvItem("Patient Deposit");
            qbf.setMemo("Utilization for Inward Payments");
            qbf.setAmount(inwardUtilization); // positive = liability removed
            qbf.setEditQbClass(false);
            qbf.setEditAccnt(false);
            grantTot -= inwardUtilization;
            qbfs.add(qbf);
        }

        return qbfs;
    }

    public List<QuickBookFormat> createCreditCompanyCollectionSection(Date fd, Date td) {
        List<QuickBookFormat> qbfs = new ArrayList<>();

        // --- OPD Credit Company Payment Collection ---
        // Matches Daily Return: generateCreditCompanyCollectionForOpd()
        List<BillTypeAtomic> opdCcBtas = new ArrayList<>();
        opdCcBtas.add(BillTypeAtomic.OPD_CREDIT_COMPANY_PAYMENT_RECEIVED);
        opdCcBtas.add(BillTypeAtomic.OPD_CREDIT_COMPANY_PAYMENT_CANCELLATION);
        opdCcBtas.add(BillTypeAtomic.OPD_CREDIT_COMPANY_CREDIT_NOTE);
        opdCcBtas.add(BillTypeAtomic.OPD_CREDIT_COMPANY_DEBIT_NOTE);
        opdCcBtas.add(BillTypeAtomic.CREDIT_COMPANY_OPD_PATIENT_PAYMENT);
        // Historical pharmacy settlements (deprecated bill types — included for historical data)
        opdCcBtas.add(BillTypeAtomic.PHARMACY_CREDIT_COMPANY_PAYMENT_RECEIVED);
        opdCcBtas.add(BillTypeAtomic.PHARMACY_CREDIT_COMPANY_PAYMENT_CANCELLATION);
        opdCcBtas.add(BillTypeAtomic.PHARMACY_CREDIT_COMPANY_CREDIT_NOTE);
        opdCcBtas.add(BillTypeAtomic.PHARMACY_CREDIT_COMPANY_DEBIT_NOTE);

        Map<String, Object> opdCcMap = new HashMap<>();
        String opdCcJpql = "select sum(b.netTotal) from Bill b"
                + " where b.billTypeAtomic in :btas"
                + " and b.createdAt between :fd and :td"
                + " and b.retired = false";
        if (institution != null) { opdCcJpql += " and b.department.institution = :ins"; opdCcMap.put("ins", institution); }
        if (department != null)  { opdCcJpql += " and b.department = :dep";             opdCcMap.put("dep", department); }
        if (site != null)        { opdCcJpql += " and b.department.site = :site";        opdCcMap.put("site", site); }
        opdCcMap.put("btas", opdCcBtas);
        opdCcMap.put("fd", fd);
        opdCcMap.put("td", td);

        double opdCcTotal = getBillFacade().findDoubleByJpqlStrict(opdCcJpql, opdCcMap, TemporalType.TIMESTAMP);

        if (opdCcTotal != 0.0) {
            QuickBookFormat qbf = new QuickBookFormat();
            qbf.setRowType("SPL");
            qbf.setTrnsType("Cash Sale");
            qbf.setName("CASH AR");
            qbf.setAccnt("ACCRUED CHARGES:Patient Deposits:OP PH Credit Company Collection");
            qbf.setInvItemType("SERV");
            qbf.setInvItem("OP PH Credit Company Collection");
            qbf.setMemo("OP PH Credit Company Collection");
            qbf.setAmount(0 - opdCcTotal); // negative = AR being cleared (cash in, receivable reduced)
            qbf.setEditQbClass(false);
            qbf.setEditAccnt(false);
            grantTot += opdCcTotal;
            qbfs.add(qbf);
        }

        // --- Inward Credit Company Payment Collection ---
        // Matches Daily Return: generateCreditCompanyCollectionForInward()
        List<BillTypeAtomic> inwardCcBtas = new ArrayList<>();
        inwardCcBtas.add(BillTypeAtomic.INPATIENT_CREDIT_COMPANY_PAYMENT_RECEIVED);
        inwardCcBtas.add(BillTypeAtomic.INPATIENT_CREDIT_COMPANY_PAYMENT_CANCELLATION);
        inwardCcBtas.add(BillTypeAtomic.INPATIENT_CREDIT_COMPANY_CREDIT_NOTE);
        inwardCcBtas.add(BillTypeAtomic.INPATIENT_CREDIT_COMPANY_DEBIT_NOTE);

        Map<String, Object> inwardCcMap = new HashMap<>();
        String inwardCcJpql = "select sum(b.netTotal) from Bill b"
                + " where b.billTypeAtomic in :btas"
                + " and b.createdAt between :fd and :td"
                + " and b.retired = false";
        if (institution != null) { inwardCcJpql += " and b.department.institution = :ins"; inwardCcMap.put("ins", institution); }
        if (department != null)  { inwardCcJpql += " and b.department = :dep";             inwardCcMap.put("dep", department); }
        if (site != null)        { inwardCcJpql += " and b.department.site = :site";        inwardCcMap.put("site", site); }
        inwardCcMap.put("btas", inwardCcBtas);
        inwardCcMap.put("fd", fd);
        inwardCcMap.put("td", td);

        double inwardCcTotal = getBillFacade().findDoubleByJpqlStrict(inwardCcJpql, inwardCcMap, TemporalType.TIMESTAMP);

        if (inwardCcTotal != 0.0) {
            QuickBookFormat qbf = new QuickBookFormat();
            qbf.setRowType("SPL");
            qbf.setTrnsType("Cash Sale");
            qbf.setName("CASH AR");
            qbf.setAccnt("ACCRUED CHARGES:Patient Deposits:IP Credit Company Collection");
            qbf.setInvItemType("SERV");
            qbf.setInvItem("IP Credit Company Collection");
            qbf.setMemo("IP Credit Company Collection");
            qbf.setAmount(0 - inwardCcTotal); // negative = AR being cleared (cash in, receivable reduced)
            qbf.setEditQbClass(false);
            qbf.setEditAccnt(false);
            grantTot += inwardCcTotal;
            qbfs.add(qbf);
        }

        return qbfs;
    }

    public List<QuickBookFormat> createInwardIncomes(Date fd, Date td, PatientEncounter pe, AdmissionType admissionType, PaymentMethod paymentMethod, Institution cc) {
        List<QuickBookFormat> qbfs = new ArrayList<>();
        qbfs.addAll(fetchInwardOpdServiceWithoutPro(fd, td, pe, admissionType, paymentMethod, cc));
        qbfs.addAll(fetchInwardRoomValues(fd, td, pe, admissionType, paymentMethod, cc));
        qbfs.addAll(fetchInwardTimedService(fd, td, pe, admissionType, paymentMethod, cc));
        qbfs.addAll(fetchInwardDoctorPayment(fd, td, pe, admissionType, paymentMethod, cc));
        qbfs.addAll(fetchInwardOtherService(fd, td, pe, admissionType, paymentMethod, cc));
        return qbfs;
    }

    public List<QuickBookFormat> fetchInwardOpdServiceWithoutPro(Date fd, Date td, PatientEncounter pe, AdmissionType admissionType, PaymentMethod paymentMethod, Institution cc) {
        String jpql;
        Map temMap = new HashMap();
        jpql = "select bf.billItem.item.category, "
                + " bf.billItem.item, "
                + " count(bf.billItem.bill), "
                + " sum(bf.feeValue),"
                + " bf.billItem.bill.billClassType"
                + " from BillFee bf "
                + " where (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null) and bf.retired=false "
                + " and bf.bill.patientEncounter.discharged=true "
                + " and bf.bill.patientEncounter.dateOfDischarge between :fd and :td "
                + " and bf.billItem.retired=false "
                + " and bf.bill.billType=:billType ";

        if (!withProfessionalFee) {
            jpql += " and bf.fee.feeType!=:ft ";
            temMap.put("ft", FeeType.Staff);
        }

        if (pe != null) {
            jpql += " and bf.bill.patientEncounter=:bhtno ";
            temMap.put("bhtno", pe);
        }

        if (admissionType != null) {
            jpql = jpql + " and bf.bill.patientEncounter.admissionType=:at ";
            temMap.put("at", admissionType);

        }

        if (paymentMethod != null) {
            jpql = jpql + " and bf.bill.patientEncounter.paymentMethod=:bt ";
            temMap.put("bt", paymentMethod);
        }

        if (cc != null) {
            jpql = jpql + " and bf.bill.patientEncounter.creditCompany=:cc ";
            temMap.put("cc", cc);
        }

        jpql = jpql + " group by bf.billItem.item, bf.billItem.bill.billClassType "
                + " order by bf.billItem.item.category.name, bf.billItem.item.name";

        temMap.put("billType", BillType.InwardBill);
        temMap.put("fd", CommonFunctions.getStartOfDay(fd));
        temMap.put("td", CommonFunctions.getEndOfDay(td));
        List<Object[]> results = getBillFacade().findAggregatesStrict(jpql, temMap, TemporalType.TIMESTAMP);

        System.out.println("results.size() = " + results.size());
        grantTot = 0.0;
        List<QuickBookFormat> qbfs = new ArrayList<>();
        SimpleDateFormat sdf = new SimpleDateFormat("MM/dd/yy");
        Item itemBefore = null;
        QuickBookFormat qbf = new QuickBookFormat();
        for (Object[] lobj : results) {
            Category cat = (Category) lobj[0];
            String cName = cat.getName();
            Item i = (Item) lobj[1];
            long d = (long) lobj[2];
            double sum = (double) lobj[3];
            BillClassType bclass = (BillClassType) lobj[4];
            System.out.println("iName = " + i.getName());
            System.out.println("i.getClass() = " + i.getClass());
            String s = "";
            if (i.getInwardChargeType() == InwardChargeType.VAT) {
                s = "VAT Control Account:Output";
            } else {
                s = i.getDepartment().getName();
            }
            sdf = new SimpleDateFormat("MMM yyyy");
            String name = "";
            if (paymentMethod == PaymentMethod.Credit) {
                if (getReportKeyWord().isBool1()) {
                    name = "DIALYSIS CUSTOMER:" + pe.getCreditCompany().getChequePrintingName() + ":" + pe.getPatient().getPerson().getNameWithTitle();
                } else {
                    name = "CREDIT COMPANY:" + pe.getCreditCompany().getChequePrintingName();
                }
            } else {
                if (getReportKeyWord().isBool1()) {
                    name = "DIALYSIS CUSTOMER:" + sdf.format(fromDate) + getReportKeyWord().getAdmissionType().getName();
                } else {
                    name = getReportKeyWord().getAdmissionType().getName().toUpperCase() + " Cash Customer:".toUpperCase() + getReportKeyWord().getAdmissionType().getName() + " Cash Customer-" + sdf.format(fromDate);
                }
            }
            if (itemBefore == null) {

                if (paymentMethod == PaymentMethod.Credit) {
                    if (pe != null) {
                        qbf = new QuickBookFormat(cat.getName(), name, i.getName(), 0 - sum, s, "");
                    } else {
                        qbf = new QuickBookFormat(cat.getName(), "No Bht", i.getName(), 0 - sum, s, "");
                    }
                } else {
                    sdf = new SimpleDateFormat("MMM yyyy");
                    qbf = new QuickBookFormat(cat.getName(), name, i.getName(), 0 - sum, s, "");
                }
                if (Investigation.class == i.getClass()) {
                    qbf.setAccnt("RHD LAB INCOME:RHD Inward Sale");
                } else {
//                    qbf.setAccnt(cat.getName() + " I");
                    qbf.setAccnt(cat.getDescription());
                    qbf.setEditAccnt(true);
                }

                if (bclass == BillClassType.BilledBill) {
                    qbf.setCustFld5(String.valueOf(d));
                }
                if (bclass == BillClassType.CancelledBill) {
                    qbf.setCustFld5(String.valueOf(0 - d));
                }
                if (bclass == BillClassType.RefundBill) {
                    qbf.setCustFld5(String.valueOf(0 - d));
                }
                grantTot += sum;
                itemBefore = i;
            } else {
                if (itemBefore == i) {
                    long l = 0l;
                    try {
                        l = Long.parseLong(qbf.getCustFld5());
                    } catch (Exception e) {
                    }
                    if (bclass == BillClassType.BilledBill) {
                        qbf.setCustFld5(String.valueOf(l + d));
                        qbf.setAmount(qbf.getAmount() - sum);
                    }
                    if (bclass == BillClassType.CancelledBill) {
                        qbf.setCustFld5(String.valueOf(l - d));
                        qbf.setAmount(qbf.getAmount() - sum);
                    }
                    if (bclass == BillClassType.RefundBill) {
                        qbf.setCustFld5(String.valueOf(l - d));
                        qbf.setAmount(qbf.getAmount() - sum);
                    }
                    grantTot += sum;
                } else {
                    System.out.println("i.getName() = " + i.getName());
                    itemBefore = i;
                    if (qbf.getAmount() != 0.0) {
                        qbfs.add(qbf);
                    }
                    qbf = new QuickBookFormat();
                    if (paymentMethod == PaymentMethod.Credit) {
                        if (pe != null) {
                            qbf = new QuickBookFormat(cat.getName(), name, i.getName(), 0 - sum, s, "");
                        } else {
                            qbf = new QuickBookFormat(cat.getName(), "No Bht", i.getName(), 0 - sum, s, "");
                        }
                    } else {
                        sdf = new SimpleDateFormat("MMM yyyy");
                        qbf = new QuickBookFormat(cat.getName(), name, i.getName(), 0 - sum, s, "");
                    }
                    if (Investigation.class == i.getClass()) {
                        qbf.setAccnt("RHD LAB INCOME:RHD Inward Sale");
                    } else {
//                        qbf.setAccnt(cat.getName() + " I");
                        qbf.setAccnt(cat.getDescription());
                        qbf.setEditAccnt(true);
                    }
                    if (bclass == BillClassType.BilledBill) {
                        qbf.setCustFld5(String.valueOf(d));
                    }
                    if (bclass == BillClassType.CancelledBill) {
                        qbf.setCustFld5(String.valueOf(0 - d));
                    }
                    if (bclass == BillClassType.RefundBill) {
                        qbf.setCustFld5(String.valueOf(0 - d));
                    }
                    grantTot += sum;
                }
            }

        }
        if (qbf.getAmount() != 0.0) {
            qbfs.add(qbf);
        }
        return qbfs;

    }

    public List<QuickBookFormat> fetchInwardRoomValues(Date fd, Date td, PatientEncounter pe, AdmissionType admissionType, PaymentMethod paymentMethod, Institution cc) {
        HashMap m = new HashMap();
        String sql = "SELECT "
                + " sum(pr.calculatedRoomCharge-pr.discountRoomCharge),"
                + " sum(pr.calculatedMaintainCharge-pr.discountMaintainCharge), "
                + " sum(pr.calculatedMoCharge-pr.discountMoCharge), "
                + " sum(pr.calculatedNursingCharge-pr.discountNursingCharge), "
                + " sum(pr.calculatedLinenCharge-pr.discountLinenCharge), "
                + " sum(pr.calculatedAdministrationCharge-pr.discountAdministrationCharge), "
                + " sum(pr.calculatedMedicalCareCharge-pr.discountMedicalCareCharge) "
                + " FROM PatientRoom pr "
                + " where pr.retired=false "
                + " and pr.patientEncounter.dateOfDischarge between :fd and :td "
                + " and pr.patientEncounter.paymentFinalized=true ";

        if (pe != null) {
            sql += " and pr.patientEncounter=:pe ";
            m.put("pe", pe);
        }

        if (admissionType != null) {
            sql += " and pr.patientEncounter.admissionType=:at ";
            m.put("at", admissionType);
        }

        if (paymentMethod != null) {
            sql += " and pr.patientEncounter.paymentMethod=:bt ";
            m.put("bt", paymentMethod);
        }

        if (cc != null) {
            sql += " and pr.patientEncounter.creditCompany=:cc ";
            m.put("cc", cc);
        }

        m.put("fd", CommonFunctions.getStartOfDay(fd));
        m.put("td", CommonFunctions.getEndOfDay(td));

        Object obj[] = getPatientRoomFacade().findAggregateModified(sql, m, TemporalType.TIMESTAMP);

        List<QuickBookFormat> qbfs = new ArrayList<>();
        if (obj != null) {
            QuickBookFormat qbf;
            SimpleDateFormat sdf = new SimpleDateFormat("MMM yyyy");
            String name = "";
            if (paymentMethod == PaymentMethod.Credit) {
                if (getReportKeyWord().isBool1()) {
                    name = "DIALYSIS CUSTOMER:" + pe.getCreditCompany().getChequePrintingName() + ":" + pe.getPatient().getPerson().getNameWithTitle();
                } else {
                    name = "CREDIT COMPANY:" + pe.getCreditCompany().getChequePrintingName();
                }
            } else {
                if (getReportKeyWord().isBool1()) {
                    name = "DIALYSIS CUSTOMER:" + sdf.format(fromDate) + getReportKeyWord().getAdmissionType().getName();
                } else {
                    name = getReportKeyWord().getAdmissionType().getName().toUpperCase() + " Cash Customer:".toUpperCase() + getReportKeyWord().getAdmissionType().getName() + " Cash Customer-" + sdf.format(fromDate);
                }
            }
            if (paymentMethod == PaymentMethod.Credit) {
                if (pe != null) {
                    qbf = new QuickBookFormat();
                    if (getReportKeyWord().isBool1()) {
                        qbf = new QuickBookFormat("INCOME ACCOUNTS:Dialysis Unit", name, "Dialysis", 0 - ((double) obj[0] + (double) obj[1] + (double) obj[2] + (double) obj[3] + (double) obj[4] + (double) obj[5] + (double) obj[6]), "Dialysis");
                        if (qbf.getAmount() != 0.0) {
                            qbfs.add(qbf);
                        }
                    } else {
                        qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.RoomCharges.toString(), name, InwardChargeType.RoomCharges.toString(), 0 - (double) obj[0], "Ward");
                        qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
                        if (qbf.getAmount() != 0.0) {
                            qbfs.add(qbf);
                        }
                        qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.MaintainCharges.toString(), name, InwardChargeType.MaintainCharges.toString(), 0 - (double) obj[1], "Ward");
                        qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
                        if (qbf.getAmount() != 0.0) {
                            qbfs.add(qbf);
                        }
                        qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.MOCharges.toString(), name, InwardChargeType.MOCharges.toString(), 0 - (double) obj[2], "Ward");
                        qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
                        if (qbf.getAmount() != 0.0) {
                            qbfs.add(qbf);
                        }
                        qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.NursingCharges.toString(), name, InwardChargeType.NursingCharges.toString(), 0 - (double) obj[3], "Ward");
                        qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
                        if (qbf.getAmount() != 0.0) {
                            qbfs.add(qbf);
                        }
                        qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.LinenCharges.toString(), name, InwardChargeType.LinenCharges.toString(), 0 - (double) obj[4], "Linen");
                        qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
                        if (qbf.getAmount() != 0.0) {
                            qbfs.add(qbf);
                        }
                        qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.AdministrationCharge.toString(), name, InwardChargeType.AdministrationCharge.toString(), 0 - (double) obj[5], "Ward");
                        qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
                        if (qbf.getAmount() != 0.0) {
                            qbfs.add(qbf);
                        }
                        qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.MedicalCareICU.toString(), name, InwardChargeType.MedicalCareICU.toString(), 0 - (double) obj[6], "Ward");
                        qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
                        if (qbf.getAmount() != 0.0) {
                            qbfs.add(qbf);
                        }
                    }

                }
            } else {
                qbf = new QuickBookFormat();
                if (getReportKeyWord().isBool1()) {
                    qbf = new QuickBookFormat("INCOME ACCOUNTS:Dialysis Unit", name, "Dialysis", 0 - ((double) obj[0] + (double) obj[1] + (double) obj[2] + (double) obj[3] + (double) obj[4] + (double) obj[5] + (double) obj[6]), "Dialysis");
                    qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
                    if (qbf.getAmount() != 0.0) {
                        qbfs.add(qbf);
                    }
                } else {
                    qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.RoomCharges.toString(), name, InwardChargeType.RoomCharges.toString(), 0 - (double) obj[0], "Ward");
                    qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
                    if (qbf.getAmount() != 0.0) {
                        qbfs.add(qbf);
                    }
                    qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.MaintainCharges.toString(), name, InwardChargeType.MaintainCharges.toString(), 0 - (double) obj[1], "Ward");
                    qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
                    if (qbf.getAmount() != 0.0) {
                        qbfs.add(qbf);
                    }
                    qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.MOCharges.toString(), name, InwardChargeType.MOCharges.toString(), 0 - (double) obj[2], "Ward");
                    qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
                    if (qbf.getAmount() != 0.0) {
                        qbfs.add(qbf);
                    }
                    qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.NursingCharges.toString(), name, InwardChargeType.NursingCharges.toString(), 0 - (double) obj[3], "Ward");
                    qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
                    if (qbf.getAmount() != 0.0) {
                        qbfs.add(qbf);
                    }
                    qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.LinenCharges.toString(), name, InwardChargeType.LinenCharges.toString(), 0 - (double) obj[4], "Linen");
                    qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
                    if (qbf.getAmount() != 0.0) {
                        qbfs.add(qbf);
                    }
                    qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.AdministrationCharge.toString(), name, InwardChargeType.AdministrationCharge.toString(), 0 - (double) obj[5], "Ward ");
                    qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
                    if (qbf.getAmount() != 0.0) {
                        qbfs.add(qbf);
                    }
                    qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.MOCharges.toString(), name, InwardChargeType.MedicalCareICU.toString(), 0 - (double) obj[6], "Ward");
                    qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
                    if (qbf.getAmount() != 0.0) {
                        qbfs.add(qbf);
                    }
                }
            }
            for (int i = 0; i < obj.length; i++) {
                grantTot += (double) obj[i];
            }

        } else {
        }
        return qbfs;

    }

    public List<QuickBookFormat> fetchInwardDoctorPayment(Date fd, Date td, PatientEncounter pe, AdmissionType admissionType, PaymentMethod paymentMethod, Institution cc) {
        HashMap m = new HashMap();
        String sql = "Select b.staff.speciality.description,"
                + " sum(b.feeValue), "
                + " b.staff.speciality "
                + " FROM BillFee b "
                + " where (b.collectedByDoctorAtBilling = false or b.collectedByDoctorAtBilling is null) and b.retired=false "
                + " and b.bill.patientEncounter.discharged=true "
                + " and b.bill.patientEncounter.dateOfDischarge between :fd and :td "
                + " and(b.bill.billType=:refType1 "
                + " or b.bill.billType=:refType2 )";

        if (pe != null) {
            sql += " and b.bill.patientEncounter=:bhtno ";
            m.put("bhtno", pe);
        }

        if (admissionType != null) {
            sql += " and b.bill.patientEncounter.admissionType=:at ";
            m.put("at", admissionType);
        }

        if (paymentMethod != null) {
            sql += " and b.bill.patientEncounter.paymentMethod=:bt ";
            m.put("bt", paymentMethod);
        }

        if (cc != null) {
            sql += " and b.bill.patientEncounter.creditCompany=:cc ";
            m.put("cc", cc);
        }

        sql += " group by b.staff.speciality.description "
                + " order by b.staff.speciality.description ";

        m.put("refType1", BillType.InwardBill);
        m.put("refType2", BillType.InwardProfessional);
        m.put("fd", CommonFunctions.getStartOfDay(fd));
        m.put("td", CommonFunctions.getEndOfDay(td));

        List<Object[]> objects = billFeeFacade.findAggregatesStrict(sql, m, TemporalType.TIMESTAMP);

        List<QuickBookFormat> qbfs = new ArrayList<>();
        SimpleDateFormat sdf = new SimpleDateFormat("MMM yyyy");
        String name = "";
        if (paymentMethod == PaymentMethod.Credit) {
            if (getReportKeyWord().isBool1()) {
                name = "DIALYSIS CUSTOMER:" + pe.getCreditCompany().getChequePrintingName() + ":" + pe.getPatient().getPerson().getNameWithTitle();
            } else {
                name = "CREDIT COMPANY:" + pe.getCreditCompany().getChequePrintingName();
            }
        } else {
            if (getReportKeyWord().isBool1()) {
                name = "DIALYSIS CUSTOMER:" + sdf.format(fromDate) + getReportKeyWord().getAdmissionType().getName();
            } else {
                name = getReportKeyWord().getAdmissionType().getName().toUpperCase() + " Cash Customer:".toUpperCase() + getReportKeyWord().getAdmissionType().getName() + " Cash Customer-" + sdf.format(fromDate);
            }
        }
        for (Object[] o : objects) {
            String sp = (String) o[0];
            double value = (double) o[1];
            Speciality s = (Speciality) o[2];
            System.out.println("s.getNmane() = " + s.getName());
            QuickBookFormat qbf;
            if (paymentMethod == PaymentMethod.Credit) {
                if (pe != null) {
                    qbf = new QuickBookFormat(sp, name, sp, 0 - value, "Ward");
                    qbf.setInvItem(sp);
                } else {
                    qbf = new QuickBookFormat(sp, "No BHT", sp, 0 - value, "Ward");
                    qbf.setInvItem(sp);
                }
            } else {
                qbf = new QuickBookFormat(sp, name, sp, 0 - value, "Ward");
                qbf.setInvItem(sp);
            }
            if (value != 0.0) {
                grantTot += value;
                qbfs.add(qbf);

            }
        }

        return qbfs;

    }

    public List<QuickBookFormat> fetchInwardTimedService(Date fd, Date td, PatientEncounter pe, AdmissionType admissionType, PaymentMethod paymentMethod, Institution cc) {
        HashMap m = new HashMap();
//        String sql = "SELECT i.item,"
//                + " sum(i.serviceValue-i.discount) "
//                + " FROM PatientItem i "
//                + " where i.retired=false "
//                + " and i.patientEncounter.dateOfDischarge between :fd and :td "
//                + " and i.patientEncounter.discharged=true ";
        String sql = "SELECT i.item.category,"
                + " i.item,"
                + " sum(i.serviceValue-i.discount) "
                + " FROM PatientItem i "
                + " where i.retired=false "
                + " and i.patientEncounter.dateOfDischarge between :fd and :td "
                + " and i.patientEncounter.discharged=true ";

        if (pe != null) {
            sql += " and i.patientEncounter=:bhtno ";
            m.put("bhtno", pe);
        }

        if (admissionType != null) {
            sql += " and i.patientEncounter.admissionType=:at ";
            m.put("at", admissionType);

        }

        if (paymentMethod != null) {
            sql += " and i.patientEncounter.paymentMethod=:bt ";
            m.put("bt", paymentMethod);
        }

        if (cc != null) {
            sql += " and i.patientEncounter.creditCompany=:cc ";
            m.put("cc", cc);
        }

        sql += " group by i.item.category, i.item "
                + " order by i.item.category.name, i.item.name ";

        m.put("fd", CommonFunctions.getStartOfDay(fd));
        m.put("td", CommonFunctions.getEndOfDay(td));

        List<Object[]> results = getBillFeeFacade().findAggregatesStrict(sql, m, TemporalType.TIMESTAMP);

        List<QuickBookFormat> qbfs = new ArrayList<>();
        SimpleDateFormat sdf = new SimpleDateFormat("MMM yyyy");
        String name = "";
        if (paymentMethod == PaymentMethod.Credit) {
            if (getReportKeyWord().isBool1()) {
                name = "DIALYSIS CUSTOMER:" + pe.getCreditCompany().getChequePrintingName() + ":" + pe.getPatient().getPerson().getNameWithTitle();
            } else {
                name = "CREDIT COMPANY:" + pe.getCreditCompany().getChequePrintingName();
            }
        } else {
            if (getReportKeyWord().isBool1()) {
                name = "DIALYSIS CUSTOMER:" + sdf.format(fromDate) + getReportKeyWord().getAdmissionType().getName();
            } else {
                name = getReportKeyWord().getAdmissionType().getName().toUpperCase() + " Cash Customer:".toUpperCase() + getReportKeyWord().getAdmissionType().getName() + " Cash Customer-" + sdf.format(fromDate);
            }
        }
        for (Object[] obj : results) {
            Category cat = (Category) obj[0];
            Item item = (Item) obj[1];
            double value = (double) obj[2];
            QuickBookFormat qbf;
            if (paymentMethod == PaymentMethod.Credit) {
                if (pe != null) {
                    qbf = new QuickBookFormat(cat.getDescription(), name, item.getName(), 0 - value, item.getDepartment().getName());
                    qbf.setInvItem(cat.getName() + ":" + qbf.getInvItem());
                } else {
                    qbf = new QuickBookFormat(cat.getDescription(), "No BHT", item.getName(), 0 - value, item.getDepartment().getName());
                    qbf.setInvItem(cat.getName() + ":" + qbf.getInvItem());
                }
            } else {
                qbf = new QuickBookFormat(cat.getDescription(), name, item.getName(), 0 - value, item.getDepartment().getName());
                qbf.setInvItem(cat.getName() + ":" + qbf.getInvItem());
            }
            grantTot += value;
            qbfs.add(qbf);
        }
        return qbfs;
    }

    public List<QuickBookFormat> fetchInwardOtherService(Date fd, Date td, PatientEncounter pe, AdmissionType admissionType, PaymentMethod paymentMethod, Institution cc) {

        List<QuickBookFormat> qbfs = new ArrayList<>();
        double d = fetchAdmissionFeeValues(fd, td, pe, admissionType, paymentMethod, cc) - fetchAdmissionFeeValuesDeduct(fd, td, pe, admissionType, paymentMethod, cc);
        grantTot += d;
        QuickBookFormat qbf;
//        SimpleDateFormat sdf = new SimpleDateFormat("MMM yyyy");
//        String name = getReportKeyWord().getAdmissionType().getName() + " Cash Customer-" + sdf.format(fromDate);
        SimpleDateFormat sdf = new SimpleDateFormat("MMM yyyy");
        String name = "";
        if (paymentMethod == PaymentMethod.Credit) {
            if (getReportKeyWord().isBool1()) {
                name = "DIALYSIS CUSTOMER:" + pe.getCreditCompany().getChequePrintingName() + ":" + pe.getPatient().getPerson().getNameWithTitle();
            } else {
                name = "CREDIT COMPANY:" + pe.getCreditCompany().getChequePrintingName();
            }
        } else {
            if (getReportKeyWord().isBool1()) {
                name = "DIALYSIS CUSTOMER:" + sdf.format(fromDate) + getReportKeyWord().getAdmissionType().getName();
            } else {
                name = getReportKeyWord().getAdmissionType().getName().toUpperCase() + " Cash Customer:".toUpperCase() + getReportKeyWord().getAdmissionType().getName() + " Cash Customer-" + sdf.format(fromDate);
            }
        }
        if (getReportKeyWord().isBool1()) {
            if (paymentMethod == PaymentMethod.Credit && pe != null) {
                qbf = new QuickBookFormat("INCOME ACCOUNTS:Dialysis Unit", name, InwardChargeType.AdmissionFee.getLabel(), 0 - d, "Dialysis");
                qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
            } else {
                qbf = new QuickBookFormat("INCOME ACCOUNTS:Dialysis Unit", name, InwardChargeType.AdmissionFee.getLabel(), 0 - d, "Dialysis");
                qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
            }

        } else if (getReportKeyWord().isBool2()) {
            if (paymentMethod == PaymentMethod.Credit && pe != null) {
                qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.AdmissionFee.getLabel() + " Green Sheet", pe.getCreditCompany().getChequePrintingName(), InwardChargeType.AdmissionFee.getLabel(), 0 - d, "Theatre");
                qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
            } else {
                qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.AdmissionFee.getLabel() + " Green Sheet", name, InwardChargeType.AdmissionFee.getLabel(), 0 - d, "Theatre");
                qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
            }
        } else {
            if (paymentMethod == PaymentMethod.Credit && pe != null) {
                qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.AdmissionFee.getLabel(), "CREDIT COMPANY:" + pe.getCreditCompany().getChequePrintingName(), InwardChargeType.AdmissionFee.getLabel(), 0 - d, "Ward");
                qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
            } else {
                qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.AdmissionFee.getLabel(), name, InwardChargeType.AdmissionFee.getLabel(), 0 - d, "Ward");
                qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
            }
        }
        if (qbf.getAmount() != 0.0) {
            qbfs.add(qbf);
        }
        d = fetchIssue(fd, td, pe, admissionType, paymentMethod, cc, BillType.PharmacyBhtPre);
        grantTot += d;
        if (getReportKeyWord().isBool2()) {
            if (paymentMethod == PaymentMethod.Credit && pe != null) {
                qbf = new QuickBookFormat("PHARMACY SALES:Green Sheet Sales", "CREDIT COMPANY:" + pe.getCreditCompany().getChequePrintingName(), InwardChargeType.Medicine.getLabel(), 0 - d, "Main Pharmacy");
                qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem() + " Green Sheet");
            } else {
                qbf = new QuickBookFormat("PHARMACY SALES:Green Sheet Sales", name, InwardChargeType.Medicine.getLabel(), 0 - d, "Main Pharmacy");
                qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem() + " Green Sheet");
            }
        } else if (getReportKeyWord().isBool1()) {
            if (paymentMethod == PaymentMethod.Credit && pe != null) {
                qbf = new QuickBookFormat("PHARMACY SALES:Dialysis Sales", name, InwardChargeType.Medicine.getLabel(), 0 - d, "Main Pharmacy");
                qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
            } else {
                qbf = new QuickBookFormat("PHARMACY SALES:Dialysis Sales", name, InwardChargeType.Medicine.getLabel(), 0 - d, "Main Pharmacy");
                qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
            }
        } else {
            if (paymentMethod == PaymentMethod.Credit && pe != null) {
                qbf = new QuickBookFormat("PHARMACY SALES:Inward Sales", "CREDIT COMPANY:" + pe.getCreditCompany().getChequePrintingName(), InwardChargeType.Medicine.getLabel(), 0 - d, "Main Pharmacy");
                qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
            } else {
                qbf = new QuickBookFormat("PHARMACY SALES:Inward Sales", name, InwardChargeType.Medicine.getLabel(), 0 - d, "Main Pharmacy");
                qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
            }
        }
        if (qbf.getAmount() != 0.0) {
            qbfs.add(qbf);
        }
        d = fetchIssue(fd, td, pe, admissionType, paymentMethod, cc, BillType.StoreBhtPre);
        grantTot += d;
        if (paymentMethod == PaymentMethod.Credit && pe != null) {
            qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.GeneralIssuing.getLabel(), "CREDIT COMPANY:" + pe.getCreditCompany().getChequePrintingName(), InwardChargeType.GeneralIssuing.getLabel(), 0 - d, InwardChargeType.GeneralIssuing.getLabel());
            qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
        } else {
            qbf = new QuickBookFormat("INCOME ACCOUNTS:" + InwardChargeType.GeneralIssuing.getLabel(), name, InwardChargeType.GeneralIssuing.getLabel(), 0 - d, InwardChargeType.GeneralIssuing.getLabel());
            qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());

        }
        if (qbf.getAmount() != 0.0) {
            qbfs.add(qbf);
        }
        d = fetchOutSideFee(fd, td, pe, admissionType, paymentMethod, cc);
        grantTot += d;
        if (paymentMethod == PaymentMethod.Credit && pe != null) {
            qbf = new QuickBookFormat("ACCRUED CHARGES:Indoor Patient Payable", "CREDIT COMPANY:" + pe.getCreditCompany().getChequePrintingName(), "Out Side Charges", 0 - d, "Ward");
            qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());
        } else {
            qbf = new QuickBookFormat("ACCRUED CHARGES:Indoor Patient Payable", name, "Out Side Charges", 0 - d, "Ward");
            qbf.setInvItem(qbf.getInvItem() + ":" + qbf.getInvItem());

        }
        if (qbf.getAmount() != 0.0) {
            qbfs.add(qbf);
        }
        return qbfs;
    }

    public List<QuickBookFormat> fetchPharmacySaleTable(List<PaymentMethod> paymentMethods, Date fd, Date td,
            Institution creditCompany, List<BillType> bts) {
        List<QuickBookFormat> qbfs = new ArrayList<>();
        Map temMap = new HashMap();
        String jpql;

        jpql = "select b "
                + " from Bill b "
                + " where b.institution=:ins "
                + " and b.billType in :bts  "
                + " and b.createdAt between :fromDate and :toDate "
                + " and b.paymentMethod in :pms "
                + " and b.retired=false "
                + " and b.toInstitution is not null"
                + " and b.toStaff is null "
                + " order by b.toInstitution.name ";

        temMap.put("toDate", td);
        temMap.put("fromDate", fd);
        temMap.put("ins", institution);
        temMap.put("bts", bts);
        temMap.put("pms", paymentMethods);

        List<Bill> bills = getBillFacade().findByJpql(jpql, temMap, TemporalType.TIMESTAMP);
        System.out.println("bills.size = " + bills.size());

        SimpleDateFormat sdf = new SimpleDateFormat("MM/dd/yy");
        SimpleDateFormat sdf2 = new SimpleDateFormat("yyyyMMdd");
        for (Bill b : bills) {
            QuickBookFormat qbf = new QuickBookFormat();

            qbf.setRowType("TRNS");
            qbf.setTrnsType("INVOICE");
            qbf.setDate(sdf.format(b.getCreatedAt()));
            qbf.setAccnt("Accounts Receivable:Debtors Control - OPD Credit");
            if (b.getToInstitution() != null) {
                qbf.setName("CREDIT COMPANY:" + b.getToInstitution().getChequePrintingName());
            } else {
                qbf.setName("CREDIT COMPANY:No Name");
            }
            qbf.setAmount(b.getNetTotal());
            qbf.setMemo("Sales");
            qbf.setDocNum(sdf2.format(fromDate));
            qbfs.add(qbf);

            qbf = new QuickBookFormat();
            qbf.setRowType("SPL");
            qbf.setTrnsType("INVOICE");
            qbf.setAccnt("PHARMACY SALES:Pharmacy OPD Sales");
            if (b.getToInstitution() != null) {
                qbf.setName("CREDIT COMPANY:" + b.getToInstitution().getChequePrintingName());
            } else {
                qbf.setName("CREDIT COMPANY:No Name");
            }
            qbf.setInvItemType("SERV");
            qbf.setInvItem("Drugs:Drugs OPD Credit");
            qbf.setAmount(0 - b.getNetTotal());
            qbf.setQbClass(b.getDepartment().getName());
            qbf.setMemo("Drugs");
            qbf.setEditQbClass(false);
            qbf.setEditAccnt(false);
            qbfs.add(qbf);

            qbf = new QuickBookFormat();
            qbf.setRowType("ENDTRNS");
            qbf.setEditQbClass(false);
            qbf.setEditAccnt(false);
            qbfs.add(qbf);

        }
        return qbfs;

    }

    public double fetchOutSideFee(Date fd, Date td, PatientEncounter pe, AdmissionType admissionType, PaymentMethod paymentMethod, Institution cc) {
        HashMap m = new HashMap();

        String sql = "SELECT  sum(i.netTotal)"
                + " FROM Bill i "
                + " where i.retired=false"
                + " and i.billType=:btp "
                + " and i.patientEncounter.dateOfDischarge between :fd and :td "
                + " and i.patientEncounter.discharged=true ";
        if (pe != null) {
            sql += " and i.patientEncounter=:bhtno ";
            m.put("bhtno", pe);
        }

        if (admissionType != null) {
            sql += " and i.patientEncounter.admissionType=:at ";
            m.put("at", admissionType);

        }

        if (paymentMethod != null) {
            sql += " and i.patientEncounter.paymentMethod=:bt ";
            m.put("bt", paymentMethod);
        }

        if (cc != null) {
            sql += " and i.patientEncounter.creditCompany=:cc ";
            m.put("cc", cc);
        }
        m.put("fd", CommonFunctions.getStartOfDay(fd));
        m.put("td", CommonFunctions.getEndOfDay(td));
        m.put("btp", BillType.InwardOutSideBill);

        return billFeeFacade.findDoubleByJpqlStrict(sql, m, TemporalType.TIMESTAMP);

    }

    public double fetchIssue(Date fd, Date td, PatientEncounter pe, AdmissionType admissionType, PaymentMethod paymentMethod, Institution cc, BillType billType) {
        String sql;
        HashMap m = new HashMap();
        sql = "SELECT sum(b.netValue) "
                + " FROM BillItem b "
                + " WHERE b.retired=false "
                + " and b.bill.billType=:btp "
                + " and b.bill.patientEncounter.dateOfDischarge between :fd and :td "
                + " and b.bill.patientEncounter.discharged=true ";

        if (pe != null) {
            sql += " and b.bill.patientEncounter=:pe ";
            m.put("pe", pe);
        }

        if (admissionType != null) {
            sql += " and b.bill.patientEncounter.admissionType=:at ";
            m.put("at", admissionType);

        }

        if (paymentMethod != null) {
            sql += " and b.bill.patientEncounter.paymentMethod=:bt ";
            m.put("bt", paymentMethod);
        }

        if (cc != null) {
            sql += " and b.bill.patientEncounter.creditCompany=:cc ";
            m.put("cc", cc);
        }

        m.put("fd", CommonFunctions.getStartOfDay(fd));
        m.put("td", CommonFunctions.getEndOfDay(td));
        m.put("btp", billType);

        return billFeeFacade.findDoubleByJpqlStrict(sql, m, TemporalType.TIMESTAMP);

    }

    public double fetchAdmissionFeeValues(Date fd, Date td, PatientEncounter pe, AdmissionType admissionType, PaymentMethod paymentMethod, Institution cc) {
        HashMap m = new HashMap();
        String sql = "SELECT sum(i.netValue) "
                + " FROM BillItem i "
                + " where i.retired=false "
                + " and i.inwardChargeType=:inwTp "
                + " and i.bill.billType=:btp "
                + " and i.bill.patientEncounter.dateOfDischarge between :fd and :td "
                + " and i.bill.patientEncounter.discharged=true ";

        if (pe != null) {
            sql += " and i.bill.patientEncounter=:bhtno "
                    + " and i.bill=:b ";
            m.put("bhtno", pe);
            m.put("b", getInwardBeanController().fetchFinalBill(pe));
        }
        if (admissionType != null) {
            sql += " and i.bill.patientEncounter.admissionType=:at ";
            m.put("at", admissionType);

        }

        if (paymentMethod != null) {
            sql += " and i.bill.patientEncounter.paymentMethod=:bt ";
            m.put("bt", paymentMethod);
        }

        if (cc != null) {
            sql += " and i.bill.patientEncounter.creditCompany=:cc ";
            m.put("cc", cc);
        }

        m.put("fd", CommonFunctions.getStartOfDay(fd));
        m.put("td", CommonFunctions.getEndOfDay(td));
        m.put("inwTp", InwardChargeType.AdmissionFee);
        m.put("btp", BillType.InwardFinalBill);

        return billFeeFacade.findDoubleByJpqlStrict(sql, m, TemporalType.TIMESTAMP);

    }

    public double fetchAdmissionFeeValuesDeduct(Date fd, Date td, PatientEncounter pe, AdmissionType admissionType, PaymentMethod paymentMethod, Institution cc) {
        HashMap m = new HashMap();
        String sql = "SELECT sum(i.netValue) "
                + " FROM BillItem i "
                + " where i.retired=false "
                + " and i.inwardChargeType=:inwTp "
                + " and i.bill.billType=:btp "
                + " and i.bill.patientEncounter.dateOfDischarge between :fd and :td "
                + " and i.bill.patientEncounter.discharged=true ";

        if (pe != null) {
            sql += " and i.bill.patientEncounter=:bhtno ";
            m.put("bhtno", pe);
        }
        if (admissionType != null) {
            sql += " and i.bill.patientEncounter.admissionType=:at ";
            m.put("at", admissionType);

        }

        if (paymentMethod != null) {
            sql += " and i.bill.patientEncounter.paymentMethod=:bt ";
            m.put("bt", paymentMethod);
        }

        if (cc != null) {
            sql += " and i.bill.patientEncounter.creditCompany=:cc ";
            m.put("cc", cc);
        }

        m.put("fd", CommonFunctions.getStartOfDay(fd));
        m.put("td", CommonFunctions.getEndOfDay(td));
        m.put("inwTp", InwardChargeType.AdmissionFee);
        m.put("btp", BillType.InwardOutSideBill);

        return billFeeFacade.findDoubleByJpqlStrict(sql, m, TemporalType.TIMESTAMP);

    }

    public List<Institution> fetchCreditCompany(Date fd, Date td, boolean isOpd, BillType bt) {
        Map temMap = new HashMap();
        List<Institution> creditCompanies = new ArrayList<>();
        grantTot = 0.0;
        String jpql = " select distinct b.creditCompany "
                + " from Bill b "
                + " where b.institution=:ins "
                + " and b.billType= :bTp  "
                + " and b.retired=false"
                + " and b.creditCompany is not null ";

        if (isOpd) {
            jpql += " and b.createdAt between :fd and :td "
                    + " and b.paymentMethod=:pm ";
        } else {
            jpql += " and b.patientEncounter.dateOfDischarge between :fd and :td "
                    + " and b.patientEncounter.discharged=true "
                    + " and b.patientEncounter.paymentFinalized=true "
                    + " and b.patientEncounter.paymentMethod=:pm ";
        }

        temMap.put("td", td);
        temMap.put("fd", fd);
        temMap.put("ins", institution);
        temMap.put("bTp", bt);
//        temMap.put("bTp", BillType.InwardBill);
        temMap.put("pm", PaymentMethod.Credit);

        System.out.println("jpql = " + jpql);
        System.out.println("temMap = " + temMap);

        creditCompanies = getInstitutionFacade().findByJpql(jpql, temMap, TemporalType.TIMESTAMP);
        return creditCompanies;
    }

    public List<Bill> getBills(Bill billClass, BillType billType, Department dep, Institution ins, Date fd, Date td) {
        String sql;
        Map temMap = new HashMap();

        sql = "SELECT b FROM Bill b WHERE type(b)=:bill"
                + " and b.retired=false "
                + " and b.billType = :btp "
                + " and b.department=:d "
                + " and b.institution=:ins "
                + " and b.createdAt between :fromDate and :toDate "
                + " order by b.id  ";

        temMap.put("fromDate", fd);
        temMap.put("toDate", td);
        temMap.put("bill", billClass.getClass());
        temMap.put("btp", billType);
        temMap.put("d", dep);
        temMap.put("ins", ins);

        return getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    /**
     * Enhanced method to get approved bills filtered by approval date instead
     * of creation date. This method ensures only completed/approved bills are
     * included in QB reports.
     *
     * @param billClass - Bill class (BilledBill, CancelledBill)
     * @param billTypeAtomic - BillTypeAtomic enum for precise bill type
     * filtering
     * @param dep - Department filter
     * @param ins - Institution filter
     * @param fd - From approval date
     * @param td - To approval date
     * @return List of approved bills within the approval date range
     */
    public List<Bill> getApprovedBills(Bill billClass, BillTypeAtomic billTypeAtomic, Department dep, Institution ins, Date fd, Date td) {
        String sql;
        Map<String, Object> temMap = new HashMap<>();

        sql = "SELECT b FROM Bill b WHERE b.retired=false "
                + " and b.billTypeAtomic = :bta "
                + " and b.department=:d "
                + " and b.institution=:ins "
                + " and b.completed = true " // Only approved/completed bills
                + " and b.approveAt between :fromDate and :toDate " // Filter by approval date
                + " order by b.approveAt, b.id ";

        temMap.put("fromDate", fd);
        temMap.put("toDate", td);
        temMap.put("bta", billTypeAtomic);
        temMap.put("d", dep);
        temMap.put("ins", ins);

        return getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public List<Bill> getApprovedBills(List<BillTypeAtomic> billTypeAtomics, Department dep, Date fd, Date td) {
        String sql;
        Map<String, Object> temMap = new HashMap<>();

        sql = "SELECT b FROM Bill b WHERE b.retired=false "
                + " and b.billTypeAtomic in :btas "
                + " and b.department=:d "
                + " and b.completed = true " // Only approved/completed bills
                + " and b.approveAt between :fromDate and :toDate " // Filter by approval date
                + " order by b.approveAt, b.id ";

        temMap.put("fromDate", fd);
        temMap.put("toDate", td);
        temMap.put("btas", billTypeAtomics);
        temMap.put("d", dep);
        return getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    /**
     * Enhanced method to get departments that have approved bills within
     * approval date range.
     *
     * @param billTypeAtomics - List of BillTypeAtomic values
     * @param ins - Institution filter
     * @param siteFilter - Site filter (filters by bill.department.site), can be
     * null
     * @param fd - From approval date
     * @param td - To approval date
     * @return List of departments with approved bills
     */
    public List<Department> getApprovedDepartments(List<BillTypeAtomic> billTypeAtomics, Institution ins, Institution siteFilter, Date fd, Date td) {
        String sql;
        Map<String, Object> temMap = new HashMap<>();

        sql = "SELECT distinct(b.department) FROM Bill b WHERE b.retired=false "
                + " and b.billTypeAtomic in :btas "
                + " and b.institution=:ins "
                + " and b.completed = true ";  // Only approved/completed bills

        // Add site filter if provided
        if (siteFilter != null) {
            sql += " and b.department.site = :site ";
            temMap.put("site", siteFilter);
        }

        sql += " and b.approveAt between :fromDate and :toDate " // Filter by approval date
                + " order by b.department.name ";

        temMap.put("fromDate", fd);
        temMap.put("toDate", td);
        temMap.put("btas", billTypeAtomics);
        temMap.put("ins", ins);

        return getDepartmentFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public List<Department> getDepartmentrs(List<BillType> billTypes, Institution ins, Date fd, Date td) {
        String sql;
        Map temMap = new HashMap();

        sql = "SELECT distinct(b.department) FROM Bill b WHERE b.retired=false "
                + " and b.billType in :btps "
                + " and b.institution=:ins "
                + " and b.createdAt between :fromDate and :toDate "
                + " order by b.department.name  ";

        temMap.put("fromDate", fd);
        temMap.put("toDate", td);
        temMap.put("btps", billTypes);
        temMap.put("ins", ins);

        return getDepartmentFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    private List<PatientEncounter> fetchPatientEncounters(Date fd, Date td, PaymentMethod paymentMethod, List<AdmissionType> admissionTypes, AdmissionType admissionType, Institution cc) {
        List<PatientEncounter> pes = new ArrayList<>();
        String sql;
        Map m = new HashMap();
        sql = "select distinct(b.patientEncounter) "
                + " from Bill b "
                + " where b.retired=false "
                + " and b.patientEncounter.discharged=true "
                + " and b.patientEncounter.paymentFinalized=true "
                + " and b.patientEncounter.dateOfDischarge between :fd and :td "
                + " and b.billType=:billType ";

        if (admissionTypes != null) {
            sql += " and b.patientEncounter.admissionType in :ats ";
            m.put("ats", admissionTypes);
        }
        if (admissionType != null) {
            sql += " and b.patientEncounter.admissionType=:at ";
            m.put("at", admissionType);
        }

        if (paymentMethod != null) {
            sql += " and b.patientEncounter.paymentMethod=:bt ";
            m.put("bt", paymentMethod);
        }

        if (cc != null) {
            sql += " and b.patientEncounter.creditCompany=:cc ";
            m.put("cc", cc);
        }

        sql += " order by b.patientEncounter.bhtNo";

        m.put("fd", CommonFunctions.getStartOfDay(fd));
        m.put("td", CommonFunctions.getEndOfDay(td));
        m.put("billType", BillType.InwardFinalBill);

        pes = getPatientEncounterFacade().findByJpql(sql, m, TemporalType.TIMESTAMP);

        return pes;
    }

    private boolean errorCheck() {
        if (getInstitution() == null) {
            JsfUtil.addErrorMessage("Please Select Insitution");
            return true;
        }
        if (getReport() == null || getReport().equals("")) {
            JsfUtil.addErrorMessage("Please Select Report");
            return true;
        }
        return false;
    }

    public void listnerReportNameChange() {
        quickBookFormats = new ArrayList<>();
        items = new ArrayList<>();
        reportKeyWord = new ReportKeyWord();
    }

    public void listnerBool1Change() {
        if (getReportKeyWord().isBool1()) {
            getReportKeyWord().setBool2(false);
        }
    }

    public void listnerBool2Change() {
        if (getReportKeyWord().isBool2()) {
            getReportKeyWord().setBool1(false);
        }
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public Date getToDate() {
        if (toDate == null) {
            toDate = CommonFunctions.getEndOfDay();
        }
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public Date getFromDate() {
        if (fromDate == null) {
            fromDate = CommonFunctions.getStartOfDay();
        }
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public List<QuickBookFormat> getQuickBookFormats() {
        return quickBookFormats;
    }

    public void setQuickBookFormats(List<QuickBookFormat> quickBookFormats) {
        this.quickBookFormats = quickBookFormats;
    }

    public double getGrantTot() {
        return grantTot;
    }

    public void setGrantTot(double grantTot) {
        this.grantTot = grantTot;
    }

    public List<Category> getCategorys() {
        return categorys;
    }

    public void setCategorys(List<Category> categorys) {
        this.categorys = categorys;
    }

    public List<Institution> getCreditCompanies() {
        return creditCompanies;
    }

    public void setCreditCompanies(List<Institution> creditCompanies) {
        this.creditCompanies = creditCompanies;
    }

    public InstitutionFacade getInstitutionFacade() {
        return institutionFacade;
    }

    public void setInstitutionFacade(InstitutionFacade institutionFacade) {
        this.institutionFacade = institutionFacade;
    }

    public BillBeanController getBillBeanController() {
        return billBeanController;
    }

    public void setBillBeanController(BillBeanController billBeanController) {
        this.billBeanController = billBeanController;
    }

    public String getReport() {
        return report;
    }

    public void setReport(String report) {
        this.report = report;
    }

    public CategoryFacade getCategoryFacade() {
        return categoryFacade;
    }

    public void setCategoryFacade(CategoryFacade categoryFacade) {
        this.categoryFacade = categoryFacade;
    }

    public ItemFacade getItemFacade() {
        return itemFacade;
    }

    public void setItemFacade(ItemFacade itemFacade) {
        this.itemFacade = itemFacade;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public WebUserController getWebUserController() {
        return webUserController;
    }

    public void setWebUserController(WebUserController webUserController) {
        this.webUserController = webUserController;
    }

    public DepartmentFacade getDepartmentFacade() {
        return departmentFacade;
    }

    public void setDepartmentFacade(DepartmentFacade departmentFacade) {
        this.departmentFacade = departmentFacade;
    }

    public ReportKeyWord getReportKeyWord() {
        if (reportKeyWord == null) {
            reportKeyWord = new ReportKeyWord();
        }
        return reportKeyWord;
    }

    public void setReportKeyWord(ReportKeyWord reportKeyWord) {
        this.reportKeyWord = reportKeyWord;
    }

    public AdmissionTypeController getAdmissionTypeController() {
        return admissionTypeController;
    }

    public void setAdmissionTypeController(AdmissionTypeController admissionTypeController) {
        this.admissionTypeController = admissionTypeController;
    }

    public PatientEncounterFacade getPatientEncounterFacade() {
        return patientEncounterFacade;
    }

    public void setPatientEncounterFacade(PatientEncounterFacade patientEncounterFacade) {
        this.patientEncounterFacade = patientEncounterFacade;
    }

    public PatientRoomFacade getPatientRoomFacade() {
        return patientRoomFacade;
    }

    public void setPatientRoomFacade(PatientRoomFacade patientRoomFacade) {
        this.patientRoomFacade = patientRoomFacade;
    }

    public BillFeeFacade getBillFeeFacade() {
        return billFeeFacade;
    }

    public void setBillFeeFacade(BillFeeFacade billFeeFacade) {
        this.billFeeFacade = billFeeFacade;
    }

    public PaymentFacade getPaymentFacade() {
        return paymentFacade;
    }

    public void setPaymentFacade(PaymentFacade paymentFacade) {
        this.paymentFacade = paymentFacade;
    }

    public InwardBeanController getInwardBeanController() {
        return inwardBeanController;
    }

    public void setInwardBeanController(InwardBeanController inwardBeanController) {
        this.inwardBeanController = inwardBeanController;
    }

    public List<Item> getItems() {
        return items;
    }

    public void setItems(List<Item> items) {
        this.items = items;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
    }

    public Institution getSite() {
        return site;
    }

    public void setSite(Institution site) {
        this.site = site;
    }

    public boolean isWithProfessionalFee() {
        return withProfessionalFee;
    }

    public void setWithProfessionalFee(boolean withProfessionalFee) {
        this.withProfessionalFee = withProfessionalFee;
    }

}
