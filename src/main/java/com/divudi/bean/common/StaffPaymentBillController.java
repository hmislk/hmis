package com.divudi.bean.common;

import com.divudi.bean.cashTransaction.DrawerController;
import com.divudi.bean.common.PageMetadataRegistry;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.OptionScope;
import com.divudi.core.data.admin.ConfigOptionInfo;
import com.divudi.core.data.admin.PageMetadata;
import com.divudi.core.data.admin.PrivilegeInfo;
import javax.annotation.PostConstruct;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.SearchKeyword;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.CashTransactionBean;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillComponent;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillFeePayment;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.Speciality;
import com.divudi.core.entity.Staff;
import com.divudi.core.facade.BillComponentFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillFeePaymentFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.CancelledBillFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.facade.RefundBillFacade;
import com.divudi.core.facade.StaffFacade;
import com.divudi.core.util.CommonFunctions;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;
import org.primefaces.model.LazyDataModel;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.Title;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.entity.cashTransaction.Drawer;
import com.divudi.core.data.ProfessionalPaymentVoucherGroup;
import com.divudi.service.DrawerService;
import com.divudi.service.ProfessionalPaymentService;
import java.text.DecimalFormat;

/**
 *
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics) Acting
 * Consultant (Health Informatics)
 */
@Named
@SessionScoped
public class StaffPaymentBillController implements Serializable {

    @EJB
    DrawerService drawerService;
    @EJB
    private RefundBillFacade refundBillFacade;
    @EJB
    private CancelledBillFacade cancelledBillFacade;
    @EJB
    private BillComponentFacade billComponentFacade;
    @EJB
    BillFeeFacade billFeeFacade;
    @EJB
    private BillFacade billFacade;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    PaymentFacade paymentFacade;
    @EJB
    BillFeePaymentFacade BillFeePaymentFacade;
    @EJB
    StaffFacade staffFacade;
    @EJB
    BillNumberGenerator billNumberBean;
    @EJB
    CashTransactionBean cashTransactionBean;

    @EJB
    ProfessionalPaymentService professionalPaymentService;

    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    SessionController sessionController;
    @Inject
    private BillBeanController billBean;
    @Inject
    DrawerController drawerController;
    @Inject
    PageMetadataRegistry pageMetadataRegistry;

    private List<BillComponent> billComponents;
    private List<BillItem> billItems;
    private static final long serialVersionUID = 1L;
    private Date fromDate;
    private Date toDate;
    List<Bill> selectedItems;
    private Bill current;
    private List<ProfessionalPaymentVoucherGroup> individualVoucherGroups;
    private Bill individualVoucherGroupsBill;
    private List<Bill> items = null;
    String selectText = "";
    private String withholdingTaxCalculationStatus;
    private List<String> withholdingTaxCalculationStatuses;

    Staff currentStaff;
    private List<BillFee> dueBillFeeReport;
    List<BillFee> dueBillFees;
    List<BillFee> payingBillFees;
    double totalDue;
    double totalPaying;
    private double totalPayingWithoutWht;
    private double withholdingTax;
    private double totalPaidForCurrentProfessionalForCurrentMonthForCurrentInstitute;
    private Double withholdingTaxLimit;
    private Double withholdingTaxPercentage;

    private Boolean printPreview = false;
    PaymentMethod paymentMethod;
    Speciality speciality;
    private SearchKeyword searchKeyword;
    private PaymentMethodData staffPaymentMethodData;
    private List<BillFee> billFees;
    private List<BillFee> tblBillFees;
    private LazyDataModel<BillFee> dueBillFee;
    private boolean allowUserToSelectPayWithholdingTaxDuringProfessionalPayments;
    
    private String patientPhn;

    @PostConstruct
    public void init() {
        registerPageMetadata();
    }

    private void registerPageMetadata() {
        if (pageMetadataRegistry == null) {
            return;
        }

        PageMetadata metadata = new PageMetadata();
        metadata.setPagePath("opd/professional_payments/payment_staff_bill");
        metadata.setPageName("OPD Doctor Payment Voucher");
        metadata.setDescription("OPD professional payment settlement and voucher printing with detailed, summarised, and summary formats");
        metadata.setControllerClass("StaffPaymentBillController");

        metadata.addConfigOption(new ConfigOptionInfo(
            "OPD Doctor payment bill is A4 paper",
            "Uses A4 paper format for OPD Doctor Payment voucher (default enabled)",
            "opd/professional_payments/payment_staff_bill",
            OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
            "OPD Doctor payment bill is five five paper.",
            "Uses 5x5 inch paper format with headings for OPD Doctor Payment voucher",
            "opd/professional_payments/payment_staff_bill",
            OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
            "OPD Doctor payment bill is five five printed paper",
            "Uses the 5x5 voucher for pre-printed paper (no letterhead) for OPD Doctor Payment voucher (default off)",
            "opd/professional_payments/payment_staff_bill",
            OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
            "OPD Doctor payment bill is POS paper",
            "Uses POS receipt format for OPD Doctor Payment voucher",
            "opd/professional_payments/payment_staff_bill",
            OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
            "Hide the details on the OPD Doctor Payment Bill",
            "Hides detailed line items on the OPD Doctor Payment Bill",
            "opd/professional_payments/payment_staff_bill",
            OptionScope.APPLICATION
        ));

        metadata.addConfigOption(new ConfigOptionInfo(
            "Hide the Header Details on the OPD Doctor Payment 5x5 Bill",
            "Hides the header details on the OPD Doctor Payment 5x5 paper format",
            "opd/professional_payments/payment_staff_bill",
            OptionScope.APPLICATION
        ));

        metadata.addPrivilege(new PrivilegeInfo(
            "Admin",
            "Administrative access to page configuration management - displays the Config button"
        ));

        metadata.addPrivilege(new PrivilegeInfo(
            "ChangeReceiptPrintingPaperTypes",
            "Permission to access printer configuration settings dialog for changing OPD Doctor Payment receipt paper formats"
        ));

        pageMetadataRegistry.registerPage(metadata);
    }

    public Title[] getTitle() {
        return Title.values();
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public List<BillComponent> getBillComponents() {
        if (getCurrent() != null) {
            String sql = "SELECT b FROM BillComponent b WHERE b.retired=false and b.bill.id=" + getCurrent().getId();
            billComponents = getBillComponentFacade().findByJpql(sql);
            if (billComponents == null) {
                billComponents = new ArrayList<>();
            }
        }
        return billComponents;
    }

    public List<BillFee> getBillFees() {
        if (getCurrent() != null) {
            if (billFees == null) {
                String sql = "SELECT b FROM BillFee b WHERE b.retired=false and b.bill.id=" + getCurrent().getId();
                billFees = getBillFeeFacade().findByJpql(sql);
                if (billFees == null) {
                    billFees = new ArrayList<>();
                }
            }
        }

        return billFees;
    }

    public void newPayment() {
        recreateModel();

    }

    private void recreateModel() {
        billFees = null;
        billItems = null;
        printPreview = false;
        billItems = null;
        selectedItems = null;
        items = null;
        dueBillFeeReport = null;
        dueBillFees = null;
        payingBillFees = null;
        billFees = null;
        current = null;
        selectText = "";
        currentStaff = null;
        totalDue = 0.0;
        totalPaying = 0.0;
        withholdingTax = 0.0;
        printPreview = false;
        paymentMethod = PaymentMethod.Cash;
        speciality = null;
        patientPhn = null;
    }

    public StaffFacade getStaffFacade() {
        return staffFacade;
    }

    public void setStaffFacade(StaffFacade staffFacade) {
        this.staffFacade = staffFacade;
    }

    public Speciality getSpeciality() {
        return speciality;
    }

    public void setSpeciality(Speciality speciality) {
        this.speciality = speciality;
//        currentStaff = null;
//        dueBillFees = new ArrayList<>();
//        payingBillFees = new ArrayList<>();
//        totalPaying = 0.0;
//        totalDue = 0.0;
    }

    public List<Staff> completeStaff(String query) {
        List<Staff> suggestions;
        String sql;
        if (query == null) {
            suggestions = new ArrayList<>();
        }

        HashMap hm = new HashMap();
        if (speciality != null) {
            sql = "select p from Staff p "
                    + " where p.retired=false "
                    + " and ((p.person.name) like :q "
                    + " or  (p.code) like :q ) "
                    + " and p.speciality=:sp "
                    + " order by p.person.name";
            hm.put("sp", getSpeciality());
        } else {
            sql = "select p from Staff p "
                    + " where p.retired=false "
                    + " and ((p.person.name) like :q "
                    + " or  (p.code) like :q )"
                    + " order by p.person.name";
        }
        //////// // System.out.println(sql);
        hm.put("q", "%" + query.toUpperCase() + "%");
        suggestions = getStaffFacade().findByJpql(sql, hm, 20);

        return suggestions;
    }

    public BillNumberGenerator getBillNumberBean() {
        return billNumberBean;
    }

    public void setBillNumberBean(BillNumberGenerator billNumberBean) {
        this.billNumberBean = billNumberBean;
    }

    public double getTotalDue() {
        return totalDue;
    }

    public void setTotalDue(double totalDue) {
        this.totalDue = totalDue;
    }

    public double getTotalPaying() {
        return totalPaying;
    }

    public void setTotalPaying(double totalPaying) {
        this.totalPaying = totalPaying;
    }

    public void calculateDueFeesForOpdForSelectedPeriod() {
//        if (currentStaff == null || currentStaff.getId() == null) {
//            dueBillFees = new ArrayList<>();
//            return;
//        }
        List<BillTypeAtomic> btcs = new ArrayList<>();
        btcs.add(BillTypeAtomic.OPD_BILL_WITH_PAYMENT);
        btcs.add(BillTypeAtomic.OPD_BILL_PAYMENT_COLLECTION_AT_CASHIER);
        btcs.add(BillTypeAtomic.PACKAGE_OPD_BILL_WITH_PAYMENT);
        btcs.add(BillTypeAtomic.CC_BILL);
        btcs.add(BillTypeAtomic.MISCELLANEOUS_STAFF_FEE_BILL);
        String jpql;
        HashMap params = new HashMap();
        jpql = "select bf "
                + " from BillFee bf "
                + " where bf.retired=false "
                + " and bf.bill.billTypeAtomic in :btcs "
                + " and bf.bill.cancelled=:bc "
                + " and bf.bill.refunded=:brfnd "
                + " and bf.bill.createdAt between :fd and :td "
                + " and (bf.feeValue - bf.paidValue) > 0 and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null) ";

        if (currentStaff != null) {
            jpql += " and bf.staff=:staff ";
            params.put("staff", currentStaff);
        } else {
            jpql += " and bf.staff is not null ";
        }

        if (speciality != null) {
            jpql += " and bf.staff.speciality=:speciality ";
            params.put("speciality", speciality);
        } else {
            jpql += " and bf.staff is not null ";
        }

        if(patientPhn != null && !patientPhn.trim().equals("")){
            jpql += " and bf.bill.patient.phn like :phn ";
            params.put("phn", "%" + patientPhn.trim() + "%");
        }
        
        params.put("btcs", btcs);
        params.put("bc", false);
        params.put("brfnd", false);
        params.put("fd", fromDate);
        params.put("td", toDate);

        boolean testing = false;
        if (testing) {
            BillFee bf = new BillFee();
            bf.getBill();
        }
        // Load the patient in the same query, so the page never lazy-loads it later (#26395)
        dueBillFees = getBillFeeFacade().findByJpqlWithLeftJoinFetch(jpql, params, TemporalType.TIMESTAMP, "bf.bill.patient");

        if (configOptionApplicationController.getBooleanValueByKey("Remove Refunded Bill From OPD Staff Payment")) {
            List<BillFee> removeingBillFees = new ArrayList<>();
            for (BillFee bf : dueBillFees) {
                params = new HashMap();
                jpql = "SELECT bi FROM BillItem bi where "
                        + " bi.retired=false"
                        + " and bi.bill.cancelled=false "
                        + " and type(bi.bill)=:class "
                        + " and bi.referanceBillItem.id=" + bf.getBillItem().getId();
                params.put("class", RefundBill.class);
                BillItem rbi = getBillItemFacade().findFirstByJpql(jpql, params);

                if (rbi != null) {
                    removeingBillFees.add(bf);
                }

            }
            dueBillFees.removeAll(removeingBillFees);
        }
        initializePayingAmounts(dueBillFees);
        calculateTotalPaymentsForTheProfessionalForCurrentMonthForCurrentInstitution();
        performCalculations();
    }

    public void calculateDueFees() {
        if (currentStaff == null || currentStaff.getId() == null) {
            dueBillFees = new ArrayList<>();
        } else {
            List<BillTypeAtomic> btcs = new ArrayList<>();
            btcs.add(BillTypeAtomic.OPD_BILL_WITH_PAYMENT);
            btcs.add(BillTypeAtomic.OPD_BILL_PAYMENT_COLLECTION_AT_CASHIER);
            btcs.add(BillTypeAtomic.PACKAGE_OPD_BILL_WITH_PAYMENT);
            btcs.add(BillTypeAtomic.CC_BILL);
            btcs.add(BillTypeAtomic.MISCELLANEOUS_STAFF_FEE_BILL);
            String sql;
            HashMap h = new HashMap();
            sql = "select b from BillFee b where "
                    + " b.retired=false"
                    + " and b.bill.billTypeAtomic in :btcs"
                    + " and b.bill.cancelled=false "
                    + " and (b.feeValue - b.paidValue) > 0 and (b.collectedByDoctorAtBilling = false or b.collectedByDoctorAtBilling is null) "
                    + " and b.staff=:staff ";
            h.put("btcs", btcs);
            h.put("staff", currentStaff);

            dueBillFees = getBillFeeFacade().findByJpql(sql, h, TemporalType.TIMESTAMP);

            if (configOptionApplicationController.getBooleanValueByKey("Remove Refunded Bill From OPD Staff Payment")) {
                List<BillFee> removeingBillFees = new ArrayList<>();
                for (BillFee bf : dueBillFees) {
                    h = new HashMap();
                    sql = "SELECT bi FROM BillItem bi where "
                            + " bi.retired=false"
                            + " and bi.bill.cancelled=false "
                            + " and type(bi.bill)=:class "
                            + " and bi.referanceBillItem.id=" + bf.getBillItem().getId();
                    h.put("class", RefundBill.class);
                    BillItem rbi = getBillItemFacade().findFirstByJpql(sql, h);

                    if (rbi != null) {
                        removeingBillFees.add(bf);
                    }

                }
                dueBillFees.removeAll(removeingBillFees);
            }

            initializePayingAmounts(dueBillFees);
        }
    }

    public void calculateDueFeesOpdForSelectedPeriod() {
        if (currentStaff == null || currentStaff.getId() == null) {
            dueBillFees = new ArrayList<>();
        } else {
            List<BillTypeAtomic> btcs = new ArrayList<>();
            btcs.add(BillTypeAtomic.OPD_BILL_WITH_PAYMENT);
            btcs.add(BillTypeAtomic.OPD_BILL_PAYMENT_COLLECTION_AT_CASHIER);
            btcs.add(BillTypeAtomic.PACKAGE_OPD_BILL_WITH_PAYMENT);
            btcs.add(BillTypeAtomic.CC_BILL);
            btcs.add(BillTypeAtomic.MISCELLANEOUS_STAFF_FEE_BILL);
            String jpql;
            HashMap params = new HashMap();
            jpql = "select bf from BillFee bf where "
                    + " bf.retired=false"
                    + " and bf.bill.createdAt between :fd and :td "
                    + " and bf.bill.billTypeAtomic in :btcs"
                    + " and bf.bill.cancelled=false "
                    + " and (bf.feeValue - bf.paidValue) > 0 and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null) "
                    + " and bf.staff=:staff ";
            params.put("btcs", btcs);
            params.put("fd", fromDate);
            params.put("td", toDate);
            params.put("staff", currentStaff);

            // Load the patient in the same query, so the page never lazy-loads it later (#26395)
            dueBillFees = getBillFeeFacade().findByJpqlWithLeftJoinFetch(jpql, params, TemporalType.TIMESTAMP, "bf.bill.patient");

            if (configOptionApplicationController.getBooleanValueByKey("Remove Refunded Bill From OPD Staff Payment")) {
                List<BillFee> removeingBillFees = new ArrayList<>();
                for (BillFee bf : dueBillFees) {
                    params = new HashMap();
                    jpql = "SELECT bi FROM BillItem bi where "
                            + " bi.retired=false"
                            + " and bi.bill.cancelled=false "
                            + " and type(bi.bill)=:class "
                            + " and bi.referanceBillItem.id=" + bf.getBillItem().getId();
                    params.put("class", RefundBill.class);
                    BillItem rbi = getBillItemFacade().findFirstByJpql(jpql, params);

                    if (rbi != null) {
                        removeingBillFees.add(bf);
                    }

                }
                dueBillFees.removeAll(removeingBillFees);
            }

            initializePayingAmounts(dueBillFees);
        }
    }

    public void calculateTotalDue() {
        totalDue = 0;
        for (BillFee f : dueBillFees) {
            totalDue = totalDue + f.getFeeValue() - f.getPaidValue();
        }
    }

    /**
     * Defaults the UI-only, transient payingAmount for each due BillFee to
     * the full outstanding balance (feeValue - paidValue). The cashier can
     * then reduce this amount on the UI to make a partial payment.
     */
    private void initializePayingAmounts(List<BillFee> fees) {
        if (fees == null) {
            return;
        }
        for (BillFee bf : fees) {
            bf.setPayingAmount(bf.getFeeValue() - bf.getPaidValue());
        }
    }

    public void performCalculations() {
        calculateTotalDue();
        calculatePaymentsSelected();

        String status = withholdingTaxCalculationStatus != null ? withholdingTaxCalculationStatus : "Depending On Payments";
        switch (status) {
            case "Depending On Payments":
                calculateWithholdingTaxDependingOnPayments();
                break;
            case "Include Withholding Tax":
                calculateWithWithholdingTax();
                break;
            case "Exclude Withholding Tax":
                calculateWithoutWithholdingTax();
                break;
            default:
                calculateWithholdingTaxDependingOnPayments();
        }
    }

    public void calculatePaymentsSelected() {
        totalPaying = 0;
        for (BillFee f : payingBillFees) {
            double outstanding = f.getFeeValue() - f.getPaidValue();
            double amount = f.getPayingAmount() != null ? f.getPayingAmount() : outstanding;
            totalPaying = totalPaying + amount;
        }
    }

    private void calculateWithholdingTaxDependingOnPayments() {
        if (totalPaidForCurrentProfessionalForCurrentMonthForCurrentInstitute == 0.0) {
            withholdingTax = 0.0;
            totalPayingWithoutWht = totalPaying;
            return;
        }
        Double paidValue = Math.abs(totalPaidForCurrentProfessionalForCurrentMonthForCurrentInstitute);
        if (getWithholdingTaxLimit() < paidValue) {
            withholdingTax = totalPaying * (getWithholdingTaxPercentage() / 100);
        } else {
            withholdingTax = 0.0; // Ensure withholdingTax is set to 0.0
        }
        totalPayingWithoutWht = totalPaying - withholdingTax;
    }

    private void calculateWithWithholdingTax() {
        withholdingTax = totalPaying * (getWithholdingTaxPercentage() / 100);
        totalPayingWithoutWht = totalPaying - withholdingTax;
    }

    private void calculateWithoutWithholdingTax() {
        withholdingTax = 0.0; // Ensure withholdingTax is set to 0.0
        totalPayingWithoutWht = totalPaying - withholdingTax;
    }

    public void calculateTotalPaymentsForTheProfessionalForCurrentMonthForCurrentInstitution() {
        if (currentStaff == null) {
            return;
        }
        totalPaidForCurrentProfessionalForCurrentMonthForCurrentInstitute
                = professionalPaymentService.findSumOfProfessionalPaymentsDone(sessionController.getInstitution(), currentStaff);
    }

    public BillFeeFacade getBillFeeFacade() {
        return billFeeFacade;
    }

    public void setBillFeeFacade(BillFeeFacade billFeeFacade) {
        this.billFeeFacade = billFeeFacade;
    }

    public List<BillFee> getDueBillFees() {
        return dueBillFees;
    }

    public void setDueBillFees(List<BillFee> dueBillFees) {
        this.dueBillFees = dueBillFees;
    }

    public List<BillFee> getPayingBillFees() {
        return payingBillFees;
    }

    public void setPayingBillFees(List<BillFee> payingBillFees) {
        //////// // System.out.println("setting paying bill fees " + payingBillFees.size());
        this.payingBillFees = payingBillFees;
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public Staff getCurrentStaff() {
        return currentStaff;

    }

    public void setCurrentStaff(Staff currentStaff) {
        this.currentStaff = currentStaff;
    }

    public List<Bill> getSelectedItems() {
        Map<String, Object> likeParams = new HashMap<>();
        likeParams.put("txt", "%" + getSelectText().toUpperCase() + "%");
        selectedItems = getFacade().findByJpql("select c from Bill c where c.retired=false and (c.name) like :txt order by c.name", likeParams);
        return selectedItems;
    }

    public void prepareAdd() {
        current = new BilledBill();
    }

    public void setSelectedItems(List<Bill> selectedItems) {
        this.selectedItems = selectedItems;
    }

    public String getSelectText() {
        return selectText;
    }

    private Bill createPaymentBill() {
        BilledBill tmp = new BilledBill();
        tmp.setBillDate(Calendar.getInstance().getTime());
        tmp.setBillTime(Calendar.getInstance().getTime());
        tmp.setBillType(BillType.PaymentBill);
        tmp.setBillTypeAtomic(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_OPD_SERVICES);
        tmp.setCreatedAt(Calendar.getInstance().getTime());
        tmp.setCreater(getSessionController().getLoggedUser());
        tmp.setDepartment(getSessionController().getDepartment());
        String deptId = billNumberBean.departmentBillNumberGeneratorYearly(sessionController.getDepartment(), BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_OPD_SERVICES);
        tmp.setDeptId(deptId);
        tmp.setInsId(deptId);

        tmp.setDiscount(0.0);
        tmp.setDiscountPercent(0.0);

        tmp.setInstitution(getSessionController().getInstitution());
        tmp.setNetTotal(0 - totalPayingWithoutWht);
        tmp.setTax(withholdingTax);
        tmp.setPaymentMethod(paymentMethod);
        tmp.setStaff(currentStaff);
        tmp.setToStaff(currentStaff);
        tmp.setTotal(0 - totalPaying);

        return tmp;
    }

    public String navigateToStaffPaymentFromDuePayment(Staff s) {
        currentStaff = s;
        speciality = s.getSpeciality();
        calculateDueFeesOpdForSelectedPeriod();
        initializeWithholdingTaxOptions();
        return "/opd/professional_payments/payment_staff_bill?faces-redirect=true";
    }

    public String navigateToViewOpdPayProfessionalPayments() {
        recreateModel();
        initializeWithholdingTaxOptions();
        return "/opd/professional_payments/payment_staff_bill?faces-redirect=true";
    }

    // Shared by both navigation entry points into payment_staff_bill.xhtml (this bean is
    // @SessionScoped, so withholdingTaxCalculationStatus must be set here for either path
    // to get a config-driven default; performCalculations() falls back to "Depending On
    // Payments" if this was ever skipped, but that fallback ignores this installation's
    // configured WHT default).
    private void initializeWithholdingTaxOptions() {
        allowUserToSelectPayWithholdingTaxDuringProfessionalPayments
                = configOptionApplicationController.getBooleanValueByKey(
                        "Allow User To Select Whether To Pay Withholding Tax During Professional Payments", true);

        // Initialize withholding tax calculation statuses with updated, clear options
        withholdingTaxCalculationStatuses = new ArrayList<>();
        withholdingTaxCalculationStatuses.add("Depending On Payments");
        withholdingTaxCalculationStatuses.add("Include Withholding Tax");
        withholdingTaxCalculationStatuses.add("Exclude Withholding Tax");

        // Determine the default selection based on configuration values
        if (configOptionApplicationController.getBooleanValueByKey(
                "Withholding Tax Calculated Depending On This Month's Payments During Professional Payments", false)) {
            withholdingTaxCalculationStatus = "Depending On Payments";  // Tax calculated based on payments
        } else if (configOptionApplicationController.getBooleanValueByKey(
                "Withholding Tax Is Always Calculated During Professional Payments", true)) {
            withholdingTaxCalculationStatus = "Include Withholding Tax";  // Tax is always included
        } else if (configOptionApplicationController.getBooleanValueByKey(
                "Withholding Tax Is Never Calculated During Professional Payments", false)) {
            withholdingTaxCalculationStatus = "Exclude Withholding Tax";  // Tax is excluded
        } else {
            withholdingTaxCalculationStatus = "Depending On Payments";  // Default to "Depending On Payments"
        }
    }

    private boolean errorCheck() {
        if (currentStaff == null) {
            JsfUtil.addErrorMessage("Please select a Staff Memeber");
            return true;
        }
        if (dueBillFees == null) {
            JsfUtil.addErrorMessage("Please select payments to update");
            return true;
        }
        if (payingBillFees != null) {
            for (BillFee f : payingBillFees) {
                double outstanding = f.getFeeValue() - f.getPaidValue();
                if (f.getPayingAmount() == null || f.getPayingAmount() <= 0) {
                    JsfUtil.addErrorMessage("Please enter a valid paying amount for all selected fees");
                    return true;
                }
                if (f.getPayingAmount() - outstanding > 0.1) {
                    JsfUtil.addErrorMessage("Paying amount cannot exceed the outstanding due amount");
                    return true;
                }
            }
        }
        performCalculations();
        if (totalPaying == 0) {
            JsfUtil.addErrorMessage("Please select payments to update");
            return true;
        }
        if (paymentMethod == null) {
            JsfUtil.addErrorMessage("Please select a payment method");
            return true;
        }

        return false;
    }

    public Boolean isPrintPreview() {
        return printPreview;
    }

    public CashTransactionBean getCashTransactionBean() {
        return cashTransactionBean;
    }

    public void setCashTransactionBean(CashTransactionBean cashTransactionBean) {
        this.cashTransactionBean = cashTransactionBean;
    }

    public void settleBill() {
        if (errorCheck()) {
            return;
        }
        if (paymentMethod == PaymentMethod.Cash) {
            Drawer userDrawer = drawerService.getUsersDrawer(sessionController.getLoggedUser());
            if (userDrawer == null) {
                JsfUtil.addErrorMessage("Your drawer could not be found. Please contact your administrator.");
                return;
            }
            double drawerBalance = userDrawer.getCashInHandValue() != null ? userDrawer.getCashInHandValue() : 0.0;
            double paymentAmount = getTotalPayingWithoutWht();

            boolean allowNegativeDrawer = configOptionApplicationController.getBooleanValueByKey(
                    "OPD Professional Payments - Allow Negative Drawer Balance", false);
            if (configOptionApplicationController.getBooleanValueByKey("Enable Drawer Manegment", true) && !allowNegativeDrawer) {
                if (drawerBalance < paymentAmount) {
                    JsfUtil.addErrorMessage("Not enough cash in your drawer to make this payment");
                    return;
                }
            }
        }
        performCalculations();
        Bill newlyCreatedPaymentBill = createPaymentBill();
        current = newlyCreatedPaymentBill;
        getBillFacade().create(newlyCreatedPaymentBill);
        Payment newlyCreatedPayment = createPayment(newlyCreatedPaymentBill, paymentMethod);
        drawerController.updateDrawerForOuts(newlyCreatedPayment);
        saveBillCompo(newlyCreatedPaymentBill, newlyCreatedPayment);
        printPreview = true;
        JsfUtil.addSuccessMessage("Successfully Paid");
    }

    private void saveBillCompo(Bill paymentBill, Payment paymentBillPayment) {
        for (BillFee originalBillFee : getPayingBillFees()) {
            double amountPaidNow = originalBillFee.getPayingAmount() != null
                    ? originalBillFee.getPayingAmount()
                    : (originalBillFee.getFeeValue() - originalBillFee.getPaidValue());
//            saveBillItemForPaymentBill(b, bf); //for create bill fees and billfee payments
            saveBillItemForPaymentBill(paymentBill, originalBillFee, paymentBillPayment, amountPaidNow);
//            saveBillFeeForPaymentBill(b,bf); No need to add fees for this bill
            originalBillFee.setPaidValue(originalBillFee.getPaidValue() + amountPaidNow);
            originalBillFee.setSettleValue(originalBillFee.getSettleValue() + amountPaidNow);
            getBillFeeFacade().edit(originalBillFee);
            //////// // System.out.println("marking as paid");
        }
    }

    private void saveBillItemForPaymentBill(Bill b, BillFee bf) {
        BillItem i = new BillItem();
        i.setReferanceBillItem(bf.getBillItem());
        i.setReferenceBill(bf.getBill());
        i.setPaidForBillFee(bf);
        i.setBill(b);
        i.setCreatedAt(Calendar.getInstance().getTime());
        i.setCreater(getSessionController().getLoggedUser());
        i.setDiscount(0.0);
        i.setGrossValue(bf.getFeeValue());
//        if (bf.getBillItem() != null && bf.getBillItem().getItem() != null) {
//            i.setItem(bf.getBillItem().getItem());
//        }
        i.setNetValue(bf.getFeeValue());
        i.setQty(1.0);
        i.setRate(bf.getFeeValue());
        getBillItemFacade().create(i);
        b.getBillItems().add(i);
    }

    private void saveBillItemForPaymentBill(Bill newPaymentBill, BillFee originalBillFee, Payment p, double amountPaidNow) {
        BillItem newlyCreatedPayingBillItem = new BillItem();
        newlyCreatedPayingBillItem.setReferanceBillItem(originalBillFee.getBillItem());
        newlyCreatedPayingBillItem.setReferenceBill(originalBillFee.getBill());
        newlyCreatedPayingBillItem.setPaidForBillFee(originalBillFee);
        newlyCreatedPayingBillItem.setBill(newPaymentBill);
        newlyCreatedPayingBillItem.setCreatedAt(Calendar.getInstance().getTime());
        newlyCreatedPayingBillItem.setCreater(getSessionController().getLoggedUser());
        newlyCreatedPayingBillItem.setDiscount(0.0);
        newlyCreatedPayingBillItem.setGrossValue(amountPaidNow);
        newlyCreatedPayingBillItem.setNetValue(amountPaidNow);
        newlyCreatedPayingBillItem.setQty(1.0);
        newlyCreatedPayingBillItem.setRate(amountPaidNow);
        getBillItemFacade().create(newlyCreatedPayingBillItem);

        BillFee newlyCreatedBillFee = saveBillFee(newlyCreatedPayingBillItem, p);

        originalBillFee.setReferenceBillFee(newlyCreatedBillFee);
        getBillFeeFacade().edit(originalBillFee);

        newPaymentBill.getBillItems().add(newlyCreatedPayingBillItem);
    }

    public void setSelectText(String selectText) {
        this.selectText = selectText;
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

    public StaffPaymentBillController() {
    }

    public Bill getCurrent() {
        if (current == null) {
            current = new BilledBill();
        }
        return current;
    }

    public List<ProfessionalPaymentVoucherGroup> getIndividualVoucherGroups() {
        if (individualVoucherGroups == null || individualVoucherGroupsBill != current) {
            individualVoucherGroups = professionalPaymentService
                    .groupPaymentBillItemsByPatientOrBht(current);
            individualVoucherGroupsBill = current;
        }
        return individualVoucherGroups;
    }

    public void prepareToInitializeNewProfessionalPayment() {
        currentStaff = null;
        dueBillFees = new ArrayList<>();
        payingBillFees = new ArrayList<>();
        totalPaying = 0.0;
        totalDue = 0.0;
        recreateModel();
    }

    public void setCurrent(Bill current) {
        this.current = current;
    }

    public void delete() {
        if (current != null) {
            current.setRetired(true);
            current.setRetiredAt(new Date());
            current.setRetirer(getSessionController().getLoggedUser());
            getFacade().edit(current);
            JsfUtil.addSuccessMessage("Deleted Successfully");
        } else {
            JsfUtil.addErrorMessage("Nothing to Delete");
        }
        recreateModel();
//        getItems();
        current = null;
        getCurrent();
    }

    //for bill fee payments
    public Payment createPayment(Bill bill, PaymentMethod pm) {
        Payment p = new Payment();
        p.setBill(bill);
        setPaymentMethodData(p, pm);
        return p;
    }

    public void setPaymentMethodData(Payment p, PaymentMethod pm) {

        p.setInstitution(getSessionController().getInstitution());
        p.setDepartment(getSessionController().getDepartment());
        p.setCreatedAt(new Date());
        p.setCreater(getSessionController().getLoggedUser());
        p.setPaymentMethod(pm);

        p.setPaidValue(p.getBill().getNetTotal());

        if (p.getId() == null) {
            getPaymentFacade().create(p);
        }

    }

    public void createBillFeePaymentAndPayment(BillFee bf, Payment p) {
        // BillFeePayment is deprecated and no longer used
    }

    public BillFee saveBillFee(BillItem bi, Payment p) {
        BillFee bf = new BillFee();
        bf.setCreatedAt(Calendar.getInstance().getTime());
        bf.setCreater(getSessionController().getLoggedUser());
        bf.setBillItem(bi);
        bf.setReferenceBillFee(bi.getPaidForBillFee());
        bf.setReferenceBillItem(bi.getReferanceBillItem());
        bf.setPatienEncounter(bi.getBill().getPatientEncounter());
        bf.setPatient(bi.getBill().getPatient());
        bf.setFeeValue(0 - bi.getNetValue());
        bf.setFeeGrossValue(0 - bi.getGrossValue());
        bf.setSettleValue(0 - bi.getNetValue());
        bf.setCreatedAt(new Date());
        bf.setDepartment(getSessionController().getDepartment());
        bf.setInstitution(getSessionController().getInstitution());
        bf.setBill(bi.getBill());

        if (bf.getId() == null) {
            getBillFeeFacade().create(bf);
        }
        createBillFeePaymentAndPayment(bf, p);
        return bf;
    }

    //for bill fee payments
    private BillFacade getFacade() {
        return billFacade;
    }

    public BillItemFacade getBillItemFacade() {
        return billItemFacade;
    }

    public void setBillItemFacade(BillItemFacade billItemFacade) {
        this.billItemFacade = billItemFacade;
    }

    public Boolean getPrintPreview() {
        return printPreview;
    }

    public void setPrintPreview(Boolean printPreview) {
        this.printPreview = printPreview;
    }

    public Date getToDate() {
        if (toDate == null) {
            toDate = CommonFunctions.getEndOfDay(new Date());
        }
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
        //  resetLists();
    }

    public Date getFromDate() {
        if (fromDate == null) {
            fromDate = CommonFunctions.getStartOfDay(new Date());
        }
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
        //  resetLists();
    }

    public List<BillFee> getDueBillFeeReport() {
        String sql;
        Map temMap = new HashMap();
        sql = "select b from BillFee b where b.retired=false and b.bill.cancelled=false and (b.feeValue - b.paidValue) > 0 and (b.collectedByDoctorAtBilling = false or b.collectedByDoctorAtBilling is null) and b.bill.institution.id=" + getSessionController().getInstitution().getId() + " and b.bill.billDate between :fromDate and :toDate order by b.staff.id  ";
        //////// // System.out.println("sql is " + sql);
        temMap.put("toDate", getToDate());
        temMap.put("fromDate", getFromDate());

        dueBillFeeReport = getBillFeeFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);
        //////// // System.out.println(dueBillFeeReport.size());

        if (dueBillFeeReport == null) {
            dueBillFeeReport = new ArrayList<BillFee>();
        }

        return dueBillFeeReport;
    }

    public List<BillFee> getDueBillFeeReportAll() {

        String sql;
        Map temMap = new HashMap();
        if (!getSelectText().equals("")) {
            sql = "select b from BillFee b where b.retired=false and (b.bill.billType!=:btp and b.bill.billType!=:btp2) and b.bill.cancelled=false and (b.feeValue - b.paidValue) > 0 and (b.collectedByDoctorAtBilling = false or b.collectedByDoctorAtBilling is null) and  b.bill.billDate between :fromDate and :toDate and (b.staff.person.name) like :txt order by b.staff.id  ";
            temMap.put("txt", "%" + selectText.toUpperCase() + "%");
        } else {
            sql = "select b from BillFee b where b.retired=false and (b.bill.billType!=:btp and b.bill.billType!=:btp2) and b.bill.cancelled=false and (b.feeValue - b.paidValue) > 0 and (b.collectedByDoctorAtBilling = false or b.collectedByDoctorAtBilling is null) and  b.bill.billDate between :fromDate and :toDate order by b.staff.id  ";
        }
        //////// // System.out.println("sql is " + sql);
        temMap.put("toDate", getToDate());
        temMap.put("fromDate", getFromDate());
        temMap.put("btp", BillType.ChannelPaid);
        temMap.put("btp2", BillType.ChannelCredit);

        dueBillFeeReport = getBillFeeFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);
        //////// // System.out.println(dueBillFeeReport.size());

        if (dueBillFeeReport == null) {
            dueBillFeeReport = new ArrayList<BillFee>();
        }

        return dueBillFeeReport;
    }

    private boolean paymentMethodDataErrorCheck() {
        if (getCurrent().getPaymentMethod() == PaymentMethod.Card) {
            if (getStaffPaymentMethodData().getCreditCard().getNo().trim().equalsIgnoreCase("")) {
                JsfUtil.addErrorMessage("Add CreditCard No");
                return true;
            } else if (getStaffPaymentMethodData().getCreditCard().getInstitution() == null) {
                JsfUtil.addErrorMessage("Select Card Bank");
                return true;
            } else if (getStaffPaymentMethodData().getCreditCard().getComment().trim().equalsIgnoreCase("") && configOptionApplicationController.getBooleanValueByKey("Staff Credit Settle - CreditCard Comment is Mandatory", false)) {
                JsfUtil.addErrorMessage("Add Comment");
                return true;
            }
            return false;
        } else if (getCurrent().getPaymentMethod() == PaymentMethod.Cheque) {
            if (getStaffPaymentMethodData().getCheque().getNo().trim().equalsIgnoreCase("")) {
                JsfUtil.addErrorMessage("Add Cheque No");
                return true;
            } else if (getStaffPaymentMethodData().getCheque().getInstitution() == null) {
                JsfUtil.addErrorMessage("Select Cheque Bank");
                return true;
            } else if (getStaffPaymentMethodData().getCheque().getDate() == null) {
                JsfUtil.addErrorMessage("Add Cheque Date");
                return true;
            } else if (getStaffPaymentMethodData().getCheque().getComment().trim().equalsIgnoreCase("") && configOptionApplicationController.getBooleanValueByKey("Staff Credit Settle - Cheque Comment is Mandatory", false)) {
                JsfUtil.addErrorMessage("Add Comment");
                return true;
            }
            return false;
        } else if (getCurrent().getPaymentMethod() == PaymentMethod.Slip) {
            if (getStaffPaymentMethodData().getSlip().getInstitution() == null) {
                JsfUtil.addErrorMessage("Select Slip Bank");
                return true;
            } else if (getStaffPaymentMethodData().getSlip().getDate() == null) {
                JsfUtil.addErrorMessage("Add Slip Date");
                return true;
            } else if (getStaffPaymentMethodData().getSlip().getComment().trim().equalsIgnoreCase("") && configOptionApplicationController.getBooleanValueByKey("Staff Credit Settle - Slip Comment is Mandatory", false)) {
                JsfUtil.addErrorMessage("Add Comment");
                return true;
            }
            return false;
        }
        return false;
    }

    private boolean errorCheckForCreditSettle() {
        if (getCurrentStaff() == null) {
            JsfUtil.addErrorMessage("Select Staff");
            return true;
        }

        if (getCurrent().getPaymentMethod() == null) {
            JsfUtil.addErrorMessage("Select Payment Method");
            return true;
        }

        if (getCurrent().getNetTotal() < 1) {
            JsfUtil.addErrorMessage("Type Amount");
            return true;
        }

        return false;
    }

    public void settleStaffCredit() {

        if (errorCheckForCreditSettle()) {
            return;
        }

        if (paymentMethodDataErrorCheck()) {
            return;
        }

        getCurrent().setTotal(getCurrent().getNetTotal());
        DecimalFormat df = new DecimalFormat("00000");
        String s = df.format(getCurrent().getIntInvoiceNumber());
        getCurrent().setInvoiceNumber(createInvoiceNumberSuffix() + s);
        saveBill();
        saveBillItem();
        createPaymentForStaffCreditSettleBill(getCurrent(), getCurrent().getPaymentMethod());

        currentStaff.setCurrentCreditValue(currentStaff.getCurrentCreditValue() - getCurrent().getNetTotal());
        staffFacade.edit(currentStaff);
        JsfUtil.addSuccessMessage("Bill Saved");
        printPreview = true;

    }

    private void saveBill() {

        getCurrent().setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), BillType.StaffCreditSettle, BillClassType.BilledBill, BillNumberSuffix.PTYPAY));
        getCurrent().setDeptId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), BillType.StaffCreditSettle, BillClassType.BilledBill, BillNumberSuffix.PTYPAY));
        getCurrent().setBillTypeAtomic(BillTypeAtomic.STAFF_CREDIT_SETTLE);
        getCurrent().setBillType(BillType.StaffCreditSettle);

        getCurrent().setDepartment(getSessionController().getDepartment());
        getCurrent().setInstitution(getSessionController().getInstitution());
//        getCurrent().setComments(comment);

        getCurrent().setBillDate(new Date());
        getCurrent().setBillTime(new Date());

        getCurrent().setStaff(currentStaff);

        getCurrent().setCreatedAt(new Date());
        getCurrent().setCreater(getSessionController().getLoggedUser());

        getCurrent().setTotal(getCurrent().getNetTotal());
        getCurrent().setNetTotal(getCurrent().getNetTotal());

        getBillBean().setPaymentMethodData(getCurrent(), getCurrent().getPaymentMethod(), getStaffPaymentMethodData());

        getBillFacade().create(getCurrent());
    }

    private String createInvoiceNumberSuffix() {

        Calendar c = Calendar.getInstance();
        int y = c.get(Calendar.YEAR);
        int m = c.get(Calendar.MONTH);
        String s1;
        String s2;
        if (m < 3) {
            s1 = Integer.toString(y - 1);
            s2 = Integer.toString(y);

        } else {
            s1 = Integer.toString(y);
            s2 = Integer.toString(y + 1);

        }
        String s = s1.substring(2, 4) + s2.substring(2, 4) + "-";

        return s;
    }

    public void createPaymentForStaffCreditSettleBill(Bill b, PaymentMethod pm) {
        Payment p = new Payment();
        p.setBill(b);
        p.setPaidValue(0 - Math.abs(b.getNetTotal()));
        setPaymentMethodData(p, pm);
    }

    private void saveBillItem() {
        BillItem tmp = new BillItem();

        tmp.setCreatedAt(new Date());
        tmp.setCreater(getSessionController().getLoggedUser());
        tmp.setBill(getCurrent());
        tmp.setNetValue(0 - getCurrent().getNetTotal());
        getBillItemFacade().create(tmp);
    }

    public void createNewSettleBill() {
        current = new Bill();
        makeNull();
    }

    public void makeNull() {
        paymentMethod = null;
        staffPaymentMethodData = null;
        currentStaff = null;
        printPreview = false;
    }

    public void setDueBillFeeReport(List<BillFee> dueBillFeeReport) {
        this.dueBillFeeReport = dueBillFeeReport;
    }

    public List<BillItem> getBillItems() {
        if (getCurrent() != null) {
            String sql = "SELECT b FROM BillItem b WHERE b.retired=false and b.bill.id=" + getCurrent().getId();
            billItems = getBillItemFacade().findByJpql(sql);
            if (billItems == null) {
                billItems = new ArrayList<BillItem>();
            }
        }

        return billItems;
    }

    public void setBillItems(List<BillItem> billItems) {
        this.billItems = billItems;
    }

    public CancelledBillFacade getCancelledBillFacade() {
        return cancelledBillFacade;
    }

    public void setCancelledBillFacade(CancelledBillFacade cancelledBillFacade) {
        this.cancelledBillFacade = cancelledBillFacade;
    }

    public BillComponentFacade getBillComponentFacade() {
        return billComponentFacade;
    }

    public void setBillComponentFacade(BillComponentFacade billComponentFacade) {
        this.billComponentFacade = billComponentFacade;
    }

    public RefundBillFacade getRefundBillFacade() {
        return refundBillFacade;
    }

    public void setRefundBillFacade(RefundBillFacade refundBillFacade) {
        this.refundBillFacade = refundBillFacade;
    }

    public void setBillComponents(List<BillComponent> billComponents) {
        this.billComponents = billComponents;
    }

    public void setBillFees(List<BillFee> billFees) {
        this.billFees = billFees;
    }

    public void setItems(List<Bill> items) {
        this.items = items;
    }

    public LazyDataModel<BillFee> getDueBillFee() {
        return dueBillFee;
    }

    public void setDueBillFee(LazyDataModel<BillFee> dueBillFee) {
        this.dueBillFee = dueBillFee;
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

    public List<BillFee> getTblBillFees() {
        return tblBillFees;
    }

    public void setTblBillFees(List<BillFee> tblBillFees) {
        this.tblBillFees = tblBillFees;
    }

    public PaymentFacade getPaymentFacade() {
        return paymentFacade;
    }

    public void setPaymentFacade(PaymentFacade paymentFacade) {
        this.paymentFacade = paymentFacade;
    }

    public BillFeePaymentFacade getBillFeePaymentFacade() {
        return BillFeePaymentFacade;
    }

    public void setBillFeePaymentFacade(BillFeePaymentFacade BillFeePaymentFacade) {
        this.BillFeePaymentFacade = BillFeePaymentFacade;
    }

    public PaymentMethodData getStaffPaymentMethodData() {
        if (staffPaymentMethodData == null) {
            staffPaymentMethodData = new PaymentMethodData();
        }
        return staffPaymentMethodData;
    }

    public void setStaffPaymentMethodData(PaymentMethodData staffPaymentMethodData) {
        this.staffPaymentMethodData = staffPaymentMethodData;
    }

    public BillBeanController getBillBean() {
        return billBean;
    }

    public void setBillBean(BillBeanController billBean) {
        this.billBean = billBean;
    }

    public double getTotalPaidForCurrentProfessionalForCurrentMonthForCurrentInstitute() {
        return totalPaidForCurrentProfessionalForCurrentMonthForCurrentInstitute;
    }

    public void setTotalPaidForCurrentProfessionalForCurrentMonthForCurrentInstitute(double totalPaidForCurrentProfessionalForCurrentMonthForCurrentInstitute) {
        this.totalPaidForCurrentProfessionalForCurrentMonthForCurrentInstitute = totalPaidForCurrentProfessionalForCurrentMonthForCurrentInstitute;
    }

    public Double getWithholdingTaxLimit() {
        if (withholdingTaxLimit == null) {
            withholdingTaxLimit = configOptionApplicationController.getDoubleValueByKey("Withholding Tax Limit");
            if (withholdingTaxLimit == null || withholdingTaxLimit == 0.0) {
                withholdingTaxLimit = 100000.00;
            }
        }
        return withholdingTaxLimit;
    }

    public void setWithholdingTaxLimit(Double withholdingTaxLimit) {
        this.withholdingTaxLimit = withholdingTaxLimit;
    }

    public double getWithholdingTax() {
        return withholdingTax;
    }

    public void setWithholdingTax(double withholdingTax) {
        this.withholdingTax = withholdingTax;
    }

    public Double getWithholdingTaxPercentage() {
        if (withholdingTaxPercentage == null) {
            withholdingTaxPercentage = configOptionApplicationController.getDoubleValueByKey("Withholding Tax Percentage");
        }

        if (withholdingTaxPercentage == null) {
            withholdingTaxPercentage = 0.0;
        }

        return withholdingTaxPercentage;
    }

    public void setWithholdingTaxPercentage(Double withholdingTaxPercentage) {
        this.withholdingTaxPercentage = withholdingTaxPercentage;
    }

    public double getTotalPayingWithoutWht() {
        return totalPayingWithoutWht;
    }

    public void setTotalPayingWithoutWht(double totalPayingWithoutWht) {
        this.totalPayingWithoutWht = totalPayingWithoutWht;
    }

    public String getWithholdingTaxCalculationStatus() {
        return withholdingTaxCalculationStatus;
    }

    public void setWithholdingTaxCalculationStatus(String withholdingTaxCalculationStatus) {
        this.withholdingTaxCalculationStatus = withholdingTaxCalculationStatus;
    }

    public List<String> getWithholdingTaxCalculationStatuses() {
        return withholdingTaxCalculationStatuses;
    }

    public void setWithholdingTaxCalculationStatuses(List<String> withholdingTaxCalculationStatuses) {
        this.withholdingTaxCalculationStatuses = withholdingTaxCalculationStatuses;
    }

    public boolean isAllowUserToSelectPayWithholdingTaxDuringProfessionalPayments() {
        return allowUserToSelectPayWithholdingTaxDuringProfessionalPayments;
    }

    public void setAllowUserToSelectPayWithholdingTaxDuringProfessionalPayments(boolean allowUserToSelectPayWithholdingTaxDuringProfessionalPayments) {
        this.allowUserToSelectPayWithholdingTaxDuringProfessionalPayments = allowUserToSelectPayWithholdingTaxDuringProfessionalPayments;
    }

    public String getPatientPhn() {
        return patientPhn;
    }

    public void setPatientPhn(String patientPhn) {
        this.patientPhn = patientPhn;
    }

}
