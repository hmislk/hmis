package com.divudi.bean.channel;

import com.divudi.bean.cashTransaction.DrawerController;
import com.divudi.bean.cashTransaction.FinancialTransactionController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;

import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.MessageType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.PersonInstitutionType;
import com.divudi.core.data.ProfessionalPaymentVoucherGroup;
import com.divudi.service.ProfessionalPaymentService;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.SmsManagerEjb;
import com.divudi.core.entity.Sms;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.ServiceSession;
import com.divudi.core.entity.Speciality;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.cashTransaction.Drawer;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.DrawerFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.facade.ServiceSessionFacade;
import com.divudi.core.facade.SmsFacade;
import com.divudi.core.facade.StaffFacade;
import com.divudi.core.util.CommonFunctions;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.faces.convert.Converter;
import javax.faces.convert.FacesConverter;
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
public class ChannelStaffPaymentBillController implements Serializable {

    private static final long serialVersionUID = 1L;
    /**
     * When true, Pay Session pays the fees of absent patients after a warning.
     * When false, it blocks them, except in Paid Appointment Only sessions,
     * which always pay after a warning (#27075).
     */
    public static final String CONFIG_ALLOW_ABSENT_PATIENTS_IN_PAY_SESSION
            = "Allow Doctor Payment for Absent Patients in Pay Session";
    @EJB
    private BillFacade billFacade;
    @EJB
    BillFeeFacade billFeeFacade;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    StaffFacade staffFacade;
    @EJB
    private ServiceSessionFacade serviceSessionFacade;
    @EJB
    private PaymentFacade paymentFacade;
    @EJB
    DrawerFacade drawerFacade;
    @EJB
    private ProfessionalPaymentService professionalPaymentService;
    /////////////////

    @EJB
    BillNumberGenerator billNumberBean;
    @EJB
    BillSessionFacade billSessionFacade;
    @EJB
    private SmsFacade smsFacade;
    @EJB
    private SmsManagerEjb smsManager;
    @Inject
    SessionController sessionController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    FinancialTransactionController financialTransactionController;
    @Inject
    DrawerController drawerController;
    /////////////////////
    private List<BillItem> billItems;
    List<Bill> selectedItems;
    private List<Bill> items = null;
    private List<BillFee> dueBillFeeReport;
    private List<BillFee> filteredBillFee;
    List<BillFee> dueBillFees;
    List<BillFee> payingBillFees;
    /** What the page sent back: see getWarnedAbsentBookings(). */
    private String warnedAbsentBookings = "";
    private List<BillFee> billFees;
    private List<ServiceSession> serviceSessions;
    private List<ServiceSession> serviceSessionList;
    /////////////////////
    private Date fromDate;
    private Date toDate;
    private Date date;
    private Bill current;
    private List<ProfessionalPaymentVoucherGroup> individualVoucherGroups;
    private Bill individualVoucherGroupsBill;
    Staff currentStaff;
    Institution institution;
    double totalDue;
    double totalPaying;
    private Boolean printPreview = false;
    PaymentMethod paymentMethod;
    Speciality speciality;
    private ServiceSession selectedServiceSession;
    private SessionInstance sessionInstance;
    boolean considerDate = false;
    BillFee billFee;

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public List<BillFee> getBillFees() {
        if (getCurrent() != null) {
            if (billFees == null) {
                String sql = "SELECT b FROM BillFee b WHERE b.retired=false and b.bill.id=" + getCurrent().getId();
                billFees = getBillFeeFacade().findByJpql(sql);
                if (billFees == null) {
                    billFees = new ArrayList<BillFee>();
                }
            }
        }

        return billFees;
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
        /////////////////////
        fromDate = null;
        toDate = null;
        current = null;
        currentStaff = null;
        totalDue = 0.0;
        totalPaying = 0.0;
        printPreview = false;
        paymentMethod = null;
        speciality = null;
        serviceSessions = null;
    }

    public void makenull() {
        billFees = null;
        billItems = null;
        printPreview = false;
        selectedItems = null;
        items = null;
        dueBillFeeReport = null;
        dueBillFees = null;
        payingBillFees = null;
        billFees = null;
        /////////////////////
        fromDate = null;
        toDate = null;
        current = null;
        currentStaff = null;
        totalDue = 0.0;
        totalPaying = 0.0;
        //printPreview = false;
        paymentMethod = null;
        speciality = null;
        serviceSessions = null;
        serviceSessionList = null;
        sessionInstance = null;
        currentStaff = null;
        dueBillFees = new ArrayList<BillFee>();
        payingBillFees = new ArrayList<BillFee>();
        totalPaying = 0.0;
        totalDue = 0.0;
        recreateModel();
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
//        dueBillFees = new ArrayList<BillFee>();
//        payingBillFees = new ArrayList<BillFee>();
//        totalPaying = 0.0;
//        totalDue = 0.0;
    }

//    public List<Staff> completeStaff(String query) {
//        List<Staff> suggestions;
//        String sql;
//        if (query == null) {
//            suggestions = new ArrayList<>();
//        } else {
//            if (speciality != null) {
//                sql = "select p from Staff p where p.retired=false and ((p.person.name) like '%" + query.toUpperCase() + "%'or  (p.code) like '%" + query.toUpperCase() + "%' ) and p.speciality.id = " + getSpeciality().getId() + " order by p.person.name";
//            } else {
//                sql = "select p from Staff p where p.retired=false and ((p.person.name) like '%" + query.toUpperCase() + "%'or  (p.code) like '%" + query.toUpperCase() + "%' ) order by p.person.name";
//            }
//            //////// // System.out.println(sql);
//            suggestions = getStaffFacade().findByJpql(sql);
//        }
//        return suggestions;
//    }
    public List<Staff> completeStaff(String query) {
        List<Staff> suggestions = new ArrayList<>();
        String sql;
        Map m = new HashMap();

        if (getSpeciality() != null) {
            if (getSessionController().getApplicationPreference().isShowOnlyMarkedDoctors()) {

                sql = " select pi.staff from PersonInstitution pi where pi.retired=false "
                        + " and pi.type=:typ "
                        + " and pi.institution=:ins "
                        + " and ((pi.staff.person.name) like :q or  (pi.staff.code) like :q )"
                        + " and pi.staff.speciality=:spe "
                        + " order by pi.staff.person.name ";

                m.put("ins", getSessionController().getInstitution());
                m.put("spe", getSpeciality());
                m.put("typ", PersonInstitutionType.Channelling);
                m.put("q", "%" + query.toUpperCase() + "%");
            } else {
                sql = "select p from Staff p where p.retired=false and ((p.person.name) like :q or  (p.code) like :q ) and p.speciality.id = " + getSpeciality().getId() + " order by p.person.name";
            }
        } else {
            sql = "select p from Staff p where p.retired=false and ((p.person.name) like :q or  (p.code) like :q ) order by p.person.name";
        }
        m.put("q", "%" + query.toUpperCase() + "%");
        suggestions = getStaffFacade().findByJpql(sql, m);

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

    public void calculateDueFeesOld() {
        if (currentStaff == null || currentStaff.getId() == null || selectedServiceSession == null) {
            dueBillFees = new ArrayList<>();
        } else {
            String sql;
            HashMap h = new HashMap();

            sql = "select b from BillFee b where b.retired=false and (b.bill.billType=:btp or b.bill.billType=:btp2)"
                    + "and b.bill.id in(Select bs.bill.id From BillSession bs where bs.retired=false and bs.serviceSession.id=" + getSelectedServiceSession().getId() + " and bs.sessionDate= :ssDate) "
                    + "and b.bill.cancelled=false and b.bill.refunded=false  and (b.feeValue - b.paidValue) > 0 and b.staff.id = " + currentStaff.getId();
            h.put("btp", BillType.ChannelPaid);
            h.put("btp2", BillType.ChannelCredit);
            h.put("ssDate", getDate());

            List<BillFee> tmp = getBillFeeFacade().findByJpql(sql, h, TemporalType.DATE);

            for (BillFee bf : tmp) {
                if (bf.getBill().getBillType() == BillType.ChannelCredit) {
                    bf.setFeeValue(0.0);
                }
            }

            dueBillFees = tmp;

        }

    }

    public void debugDueFees() {
        Date startTime = new Date();

        if (getSpeciality() == null) {
            JsfUtil.addErrorMessage("Select Specility");
            return;
        }

        if (getCurrentStaff() == null) {
            JsfUtil.addErrorMessage("Select Doctor");
            return;
        }
        if (considerDate) {
            if (getToDate().getTime() > CommonFunctions.getEndOfDay().getTime()) {
                JsfUtil.addErrorMessage("You Can't search after current Date");
                return;
            }
        }

        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelPaid, BillType.ChannelStaff};
        List<BillType> bts = Arrays.asList(billTypes);
        String sql = " SELECT b FROM BillFee b "
                + "  where type(b.bill)=:class "
                + " and b.bill.retired=false "
                + " and b.bill.paidAmount!=0 "
                + " and b.fee.feeType=:ftp"
                + " and b.bill.refunded=false "
                + " and b.bill.cancelled=false "
                + " and (b.feeValue - b.paidValue) > 0 "
                + " and b.bill.billType in :bt "
                + " and b.staff=:stf ";

        HashMap hm = new HashMap();
        if (getFromDate() != null && getToDate() != null && considerDate) {
            sql += " and b.bill.appointmentAt between :frm and  :to";
            hm.put("frm", getFromDate());
            hm.put("to", getToDate());
        } else {
            sql += " and b.bill.appointmentAt <= :nd";
            hm.put("nd", CommonFunctions.getEndOfDay());
        }

        if (getSelectedServiceSession() != null) {
            sql += " and b.bill.singleBillSession.sessionInstance.originatingSession=:ss";
            hm.put("ss", getSelectedServiceSession());
        }

//        sql += " and b.bill.singleBillSession.absent=false "
//                + " order by b.bill.singleBillSession.serviceSession.sessionDate,"
//                + " b.bill.singleBillSession.serviceSession.sessionTime,"
//                + " b.bill.singleBillSession.serialNo ";
        sql += " order by b.bill.singleBillSession.serviceSession.sessionDate,"
                + " b.bill.singleBillSession.serviceSession.sessionTime,"
                + " b.bill.singleBillSession.serialNo ";

        hm.put("stf", getCurrentStaff());
        //hm.put("ins", sessionController.getInstitution());
        hm.put("bt", bts);
        hm.put("ftp", FeeType.Staff);
        hm.put("class", BilledBill.class);
        dueBillFees = billFeeFacade.findByJpql(sql, hm, TemporalType.TIMESTAMP);
        //// // System.out.println("dueBillFees.size() = " + dueBillFees.size());
        //// // System.out.println("hm = " + hm);
        //// // System.out.println("sql = " + sql);

        HashMap m = new HashMap();
        sql = " SELECT b FROM BillFee b "
                + "  where type(b.bill)=:class "
                + " and b.bill.retired=false "
                + " and b.bill.paidAmount!=0 "
                + " and b.fee.feeType=:ftp"
                + " and b.bill.refunded=false  "
                + " and b.bill.cancelled=false "
                + " and (b.feeValue - b.paidValue) > 0 "
                + " and b.bill.billType in :bt "
                + " and b.staff=:stf ";

        if (getFromDate() != null && getToDate() != null && considerDate) {
            sql += " and b.bill.appointmentAt between :frm and  :to";
            m.put("frm", getFromDate());
            m.put("to", getToDate());
        }

        if (getSelectedServiceSession() != null) {
            sql += " and b.bill.singleBillSession.serviceSession.originatingSession=:ss";
            m.put("ss", getSelectedServiceSession());
        }

        sql += " and b.bill.singleBillSession.absent=true "
                + " and b.bill.singleBillSession.serviceSession.originatingSession.refundable=false "
                + " order by b.bill.singleBillSession.serviceSession.sessionDate,"
                + " b.bill.singleBillSession.serviceSession.sessionTime,"
                + " b.bill.singleBillSession.serialNo ";
        m.put("stf", getCurrentStaff());
        //hm.put("ins", sessionController.getInstitution());
        m.put("bt", bts);
        m.put("ftp", FeeType.Staff);
        m.put("class", BilledBill.class);
        List<BillFee> nonRefundableBillFees = new ArrayList<>();
        nonRefundableBillFees = billFeeFacade.findByJpql(sql, m, TemporalType.TIMESTAMP);
        dueBillFees.addAll(nonRefundableBillFees);

    }

    public void calculateDueFees() {
        Date startTime = new Date();

        if (getSpeciality() == null) {
            JsfUtil.addErrorMessage("Select Specility");
            return;
        }

        if (getCurrentStaff() == null) {
            JsfUtil.addErrorMessage("Select Doctor");
            return;
        }
        if (considerDate) {
            if (getToDate().getTime() > CommonFunctions.getEndOfDay().getTime()) {
                JsfUtil.addErrorMessage("You Can't search after current Date");
                return;
            }
        }

        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelPaid, BillType.ChannelResheduleWithPayment};
        List<BillType> bts = Arrays.asList(billTypes);
        String sql = " SELECT b FROM BillFee b "
                + "  where type(b.bill)=:class "
                + " and b.retired=false "
                + " and b.bill.retired=false "
                + " and b.bill.paidAmount!=0 "
                + " and b.fee.feeType=:ftp"
                + " and b.bill.refunded=false "
                + " and b.bill.cancelled=false "
                //                + " and b.bill.singleBillSession.absent=false"

                + " and (b.feeValue - b.paidValue) > 0 "
                + " and b.bill.billType in :bt "
                + " and b.staff=:stf ";

        HashMap hm = new HashMap();
        if (getFromDate() != null && getToDate() != null && considerDate) {
            sql += " and b.bill.appointmentAt between :frm and  :to";
            hm.put("frm", getFromDate());
            hm.put("to", getToDate());
        } else {
            sql += " and b.bill.appointmentAt <= :nd";
            hm.put("nd", CommonFunctions.getEndOfDay());
        }

        if (getSelectedServiceSession() != null) {
            sql += " and b.bill.singleBillSession.sessionInstance.originatingSession=:ss";
            hm.put("ss", getSelectedServiceSession());
        }

        if (configOptionApplicationController.getBooleanValueByKey("Only Show Completed Channel Bookings On Doctor Payments")) {
            sql += " and b.bill.singleBillSession.completed=:com ";
            hm.put("com", true);
        }

//        sql += " and b.bill.singleBillSession.absent=false "
//                + " order by b.bill.singleBillSession.serviceSession.sessionDate,"
//                + " b.bill.singleBillSession.serviceSession.sessionTime,"
//                + " b.bill.singleBillSession.serialNo ";
        sql += " order by b.bill.singleBillSession.serviceSession.sessionDate,"
                + " b.bill.singleBillSession.serviceSession.sessionTime,"
                + " b.bill.singleBillSession.serialNo ";

        hm.put("stf", getCurrentStaff());
        //hm.put("ins", sessionController.getInstitution());
        hm.put("bt", bts);
        hm.put("ftp", FeeType.Staff);
        hm.put("class", BilledBill.class);
        // Load the patient in the same query, so the page never lazy-loads it later (#26395)
        dueBillFees = billFeeFacade.findByJpqlWithLeftJoinFetch(sql, hm, TemporalType.TIMESTAMP, "b.bill.patient");
        //// // System.out.println("dueBillFees.size() = " + dueBillFees.size());
        //// // System.out.println("hm = " + hm);
        //// // System.out.println("sql = " + sql);

        HashMap m = new HashMap();
        sql = " SELECT b FROM BillFee b "
                + "  where type(b.bill)=:class "
                + " and b.retired=false "
                + " and b.bill.retired=false "
                + " and b.bill.paidAmount!=0 "
                + " and b.fee.feeType=:ftp"
                + " and b.bill.refunded=false  "
                + " and b.bill.cancelled=false "
                + " and (b.feeValue - b.paidValue) > 0 "
                + " and b.bill.billType in :bt "
                + " and b.staff=:stf ";

        if (getFromDate() != null && getToDate() != null && considerDate) {
            sql += " and b.bill.appointmentAt between :frm and  :to";
            m.put("frm", getFromDate());
            m.put("to", getToDate());
        }

        if (getSelectedServiceSession() != null) {
            sql += " and b.bill.singleBillSession.serviceSession.originatingSession=:ss";
            m.put("ss", getSelectedServiceSession());
        }

        sql += " and b.bill.singleBillSession.absent=true "
                + " and b.bill.singleBillSession.serviceSession.originatingSession.refundable=false "
                + " order by b.bill.singleBillSession.serviceSession.sessionDate,"
                + " b.bill.singleBillSession.serviceSession.sessionTime,"
                + " b.bill.singleBillSession.serialNo ";
        m.put("stf", getCurrentStaff());
        //hm.put("ins", sessionController.getInstitution());
        m.put("bt", bts);
        m.put("ftp", FeeType.Staff);
        m.put("class", BilledBill.class);
        List<BillFee> nonRefundableBillFees = new ArrayList<>();
        // Load the patient in the same query, so the page never lazy-loads it later (#26395)
        nonRefundableBillFees = billFeeFacade.findByJpqlWithLeftJoinFetch(sql, m, TemporalType.TIMESTAMP, "b.bill.patient");
        // Without the completed-only filter the first query already returns absent bookings
        for (BillFee bf : nonRefundableBillFees) {
            if (!dueBillFees.contains(bf)) {
                dueBillFees.add(bf);
            }
        }

        for (BillFee bf : dueBillFees) {
            bf.setPayingAmount(bf.getFeeValue() - bf.getPaidValue());
        }

    }

    /**
     * A new list must not keep the selection of the old list: the old rows can
     * hold an old absent status (#27075).
     */
    private void clearSelectedFees() {
        payingBillFees = new ArrayList<>();
        totalPaying = 0.0;
    }

    public void calculateSessionDueFees() {
        Date startTime = new Date();
        if (getSessionInstance() == null) {
            JsfUtil.addErrorMessage("Select Specility");
            return;
        }
        clearSelectedFees();

//        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelPaid};
//        List<BillType> bts = Arrays.asList(billTypes);
//        HashMap hm = new HashMap();
//        String sql = " SELECT b "
//                + " FROM BillFee b "
//                + " where type(b.bill)=:class "
//                + " and b.bill.retired=false "
//                + " and b.bill.paidAmount!=0 "
//                + " and b.fee.feeType=:ftp"
//                + " and b.bill.refunded=false "
//                + " and b.bill.cancelled=false "
//                + " and abs(abs(b.feeValue) - abs(b.paidValue)) > 1 "
//                + " and b.bill.billType in :bt "
//                + " and b.bill.singleBillSession.sessionInstance=:si"
//
//        if(configOptionApplicationController.getBooleanValueByKey("Only Show Completed Channel Bookings On Doctor Payments")) {
//            sql +=" and b.bill.singleBillSession.completed=:com";
//            hm.put("com", true);
//        }
//
//        sql += " order by b.bill.singleBillSession.serialNo ";
//        hm.put("si", getSessionInstance());
//        hm.put("bt", bts);
//        hm.put("ftp", FeeType.Staff);
//        hm.put("class", BilledBill.class);
//        dueBillFees = billFeeFacade.findByJpql(sql, hm, TemporalType.TIMESTAMP);
        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelPaid};
        List<BillType> bts = Arrays.asList(billTypes);
        HashMap<String, Object> hm = new HashMap<>();
        String sql = " SELECT b "
                + " FROM BillFee b "
                + " where type(b.bill) in :classes "
                + " and b.retired=false "
                + " and b.bill.retired=false "
                + " and b.fee.feeType=:ftp "
                + " and b.bill.paymentMethod!=:pay"
                + " and b.bill.paidAmount!=0 "
                + " and b.bill.refunded=false "
                + " and b.bill.cancelled=false "
                + " and abs(abs(b.feeValue) - abs(b.paidValue)) > 0 "
                + " and b.bill.singleBillSession.sessionInstance=:si ";
        if (configOptionApplicationController.getBooleanValueByKey("Only Show Completed Channel Bookings On Doctor Payments")) {
            sql += " and b.bill.singleBillSession.completed=:com ";
            hm.put("com", true);
        }
        sql += " order by b.bill.singleBillSession.serialNo ";
        List<Class<?>> classes = new ArrayList<>();
        classes.add(BilledBill.class);

        hm.put("si", getSessionInstance());
        hm.put("pay", paymentMethod.OnCall);
        hm.put("ftp", FeeType.Staff);
        hm.put("classes", classes);
//        System.out.println("sql = " + sql);
//        System.out.println("hm = " + hm);
        dueBillFees = billFeeFacade.findByJpql(sql, hm, TemporalType.TIMESTAMP);
//        System.out.println("dueBillFees = " + dueBillFees);

        HashMap m = new HashMap();
        sql = " SELECT b "
                + " FROM BillFee b "
                + " where type(b.bill)=:class "
                + " and b.retired=false "
                + " and b.bill.retired=false "
                + " and b.bill.paidAmount!=0 "
                + " and b.fee.feeType=:ftp"
                + " and b.bill.refunded=false  "
                + " and b.bill.cancelled=false "
                + " and (b.feeValue - b.paidValue) > 0 "
                + " and b.bill.billType in :bt "
                + " and b.bill.singleBillSession.sessionInstance=:si "
                + " and b.bill.singleBillSession.absent=true "
                + " and b.bill.singleBillSession.serviceSession.originatingSession.refundable=false ";
        sql += " order by b.bill.singleBillSession.serialNo ";
        m.put("si", getSessionInstance());
        m.put("bt", bts);
        m.put("ftp", FeeType.Staff);
        m.put("class", BilledBill.class);
        List<BillFee> nonRefundableBillFees = billFeeFacade.findByJpql(sql, m, TemporalType.TIMESTAMP);
        // Without the completed-only filter the first query already returns absent bookings
        for (BillFee bf : nonRefundableBillFees) {
            if (!dueBillFees.contains(bf)) {
                dueBillFees.add(bf);
            }
        }

    }

    public void calculateSessionDoneFees() {
        if (getSessionInstance() == null) {
            JsfUtil.addErrorMessage("Select Specility");
            return;
        }
        clearSelectedFees();

        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelPaid};
        List<BillType> bts = Arrays.asList(billTypes);
        HashMap hm = new HashMap();
        String sql = " SELECT b "
                + " FROM BillFee b "
                + " where type(b.bill)=:class "
                + " and b.bill.retired=false "
                + " and b.bill.paidAmount!=0 "
                + " and b.fee.feeType=:ftp "
                + " and b.bill.refunded=false "
                + " and b.bill.cancelled=false "
                + " and b.bill.singleBillSession.absent=false "
                + " and abs(abs(b.feeValue) - abs(b.paidValue))= 0 "
                + " and b.bill.billType in :bt "
                + " and b.bill.singleBillSession.sessionInstance=:si";
        sql += " order by b.bill.singleBillSession.serialNo ";
        hm.put("si", getSessionInstance());
        hm.put("bt", bts);
        hm.put("ftp", FeeType.Staff);
        hm.put("class", BilledBill.class);
        dueBillFees = billFeeFacade.findByJpql(sql, hm, TemporalType.TIMESTAMP);

        HashMap m = new HashMap();
        sql = " SELECT b "
                + " FROM BillFee b "
                + " where type(b.bill)=:class "
                + " and b.bill.retired=false "
                + " and b.bill.paidAmount!=0 "
                + " and b.fee.feeType=:ftp "
                + " and b.bill.refunded=false "
                + " and b.bill.cancelled=false "
                + " and  abs(abs(b.feeValue) - abs(b.paidValue))=0 "
                + " and b.bill.billType in :bt "
                + " and b.bill.singleBillSession.sessionInstance=:si "
                + " and b.bill.singleBillSession.absent=true "
                + " and b.bill.singleBillSession.serviceSession.originatingSession.refundable=false ";
        sql += " order by b.bill.singleBillSession.serialNo ";
        m.put("si", getSessionInstance());
        m.put("bt", bts);
        m.put("ftp", FeeType.Staff);
        m.put("class", BilledBill.class);
        List<BillFee> nonRefundableBillFees = billFeeFacade.findByJpql(sql, m, TemporalType.TIMESTAMP);
        dueBillFees.addAll(nonRefundableBillFees);

    }

    public void calculateSessionAllFees() {
        if (getSessionInstance() == null) {
            JsfUtil.addErrorMessage("Select Specility");
            return;
        }
        clearSelectedFees();

        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelPaid};
        List<BillType> bts = Arrays.asList(billTypes);
        HashMap<String, Object> hm = new HashMap<>();
        String sql = " SELECT b "
                + " FROM BillFee b "
                + " where type(b.bill) in :classes "
                + " and b.retired=false "
                + " and b.bill.retired=false "
                + " and b.fee.feeType=:ftp "
                + " and b.bill.paymentMethod!=:pay"
                + " and b.bill.singleBillSession.sessionInstance=:si";
        sql += " order by b.bill.singleBillSession.serialNo ";
        List<Class<?>> classes = new ArrayList<>();
        classes.add(BilledBill.class);

        hm.put("si", getSessionInstance());
        hm.put("ftp", FeeType.Staff);
        hm.put("classes", classes);
        hm.put("pay", paymentMethod.OnCall);
        dueBillFees = billFeeFacade.findByJpql(sql, hm, TemporalType.TIMESTAMP);
    }

    public void calculateDueFeesAgency() {
        Date startTime = new Date();

        String sql = " SELECT b FROM BillFee b "
                + "  where type(b.bill)=:class "
                + " and b.retired=false "
                + " and b.bill.retired=false "
                + " and b.bill.paidAmount!=0 "
                + " and b.fee.feeType=:ftp"
                + " and b.bill.refunded=false"
                + " and b.bill.cancelled=false "
                + " and (b.feeValue - b.paidValue) > 0 "
                + " and b.bill.billType=:bt ";

        HashMap hm = new HashMap();
        if (getFromDate() != null && getToDate() != null) {
            sql += " and b.bill.appointmentAt between :frm and  :to";
            hm.put("frm", getFromDate());
            hm.put("to", getToDate());
        }

        if (getSelectedServiceSession() != null) {
            sql += " and b.serviceSession=:ss";
            hm.put("ss", getSelectedServiceSession());
        }

        if (getInstitution() != null) {
            sql += " and b.institution=:ins";
            hm.put("ins", getInstitution());
        }

        //hm.put("ins", sessionController.getInstitution());
        //hm.put("bt", bts);
        hm.put("ftp", FeeType.OtherInstitution);
        hm.put("class", BilledBill.class);
        hm.put("bt", BillType.ChannelAgent);
        dueBillFees = billFeeFacade.findByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    public void calculateTotalDue() {
        if (dueBillFees != null) {
            totalDue = 0;
            for (BillFee f : dueBillFees) {
                totalDue = totalDue + f.getFeeValue() - f.getPaidValue();
            }
        }
    }

    /**
     * Warning text naming the absent patients among the currently selected
     * fees; empty when none. Used for a non-blocking confirmation (#25047).
     */
    public String getAbsentPatientsWarning() {
        String absentPatients = selectedAbsentPatients();
        if (absentPatients.isEmpty()) {
            return "";
        }
        return "Marked as absent: " + absentPatients + ". Are you sure you want to proceed with the payment?";
    }

    /**
     * Whether Pay Session may pay the fees of absent patients: always in a Paid
     * Appointment Only session, else only when the option allows it (#27075).
     */
    public boolean isAbsentPatientsAllowedInSessionPayment() {
        if (sessionInstance != null
                && sessionInstance.getOriginatingSession() != null
                && sessionInstance.getOriginatingSession().isPaidAppointmentsOnly()) {
            return true;
        }
        return configOptionApplicationController.getBooleanValueByKey(CONFIG_ALLOW_ABSENT_PATIENTS_IN_PAY_SESSION, false);
    }

    /**
     * Error text naming the selected absent patients when Pay Session must not
     * pay them; empty when the payment can continue (#27075).
     */
    public String getSessionAbsentPatientsError() {
        String absentPatients = selectedAbsentPatients();
        if (absentPatients.isEmpty() || isAbsentPatientsAllowedInSessionPayment()) {
            return "";
        }
        return "Absent patients are selected: " + absentPatients + ". Please unselect them and try again.";
    }

    /**
     * Reads the absent status of the selected bookings again, because another
     * user can change it after this page listed the fees (#27075).
     */
    private void refreshSelectedAbsentStatus() {
        List<BillSession> bookings = new ArrayList<>();
        for (BillFee bf : payingBillFees) {
            BillSession bs = bf.getBill() == null ? null : bf.getBill().getSingleBillSession();
            if (bs != null && bs.getId() != null) {
                bookings.add(bs);
            }
        }
        if (bookings.isEmpty()) {
            return;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("ids", bookings.stream().map(BillSession::getId).distinct().collect(Collectors.toList()));
        Map<Long, Boolean> absentNow = new HashMap<>();
        for (Object row : billSessionFacade.findLightsByJpqlStrict(
                "select s.id, s.absent from BillSession s where s.id in :ids", params)) {
            Object[] values = (Object[]) row;
            absentNow.put((Long) values[0], Boolean.TRUE.equals(values[1]));
        }
        for (BillSession bs : bookings) {
            bs.setAbsent(absentNow.getOrDefault(bs.getId(), bs.isAbsent()));
        }
    }

    /**
     * The ids of the selected absent bookings. The page keeps them in a hidden
     * field next to the warning, so each Pay Doctor click sends the bookings
     * that the user was warned about (#27075).
     */
    public String getWarnedAbsentBookings() {
        if (payingBillFees == null) {
            return "";
        }
        return payingBillFees.stream()
                .filter(bf -> bf != null && bf.getBill() != null)
                .map(bf -> bf.getBill().getSingleBillSession())
                .filter(bs -> bs != null && bs.isAbsent())
                .map(bs -> String.valueOf(bs.getId()))
                .distinct().sorted().collect(Collectors.joining(","));
    }

    public void setWarnedAbsentBookings(String warnedAbsentBookings) {
        this.warnedAbsentBookings = warnedAbsentBookings == null ? "" : warnedAbsentBookings;
    }

    /**
     * The absent patients among the selected fees, as "Name (Appointment No
     * 8)"; empty when none.
     */
    private String selectedAbsentPatients() {
        if (payingBillFees == null) {
            return "";
        }
        List<String> names = new ArrayList<>();
        for (BillFee bf : payingBillFees) {
            if (bf == null || bf.getBill() == null) {
                continue;
            }
            BillSession bs = bf.getBill().getSingleBillSession();
            if (bs == null || !bs.isAbsent()) {
                continue;
            }
            names.add((bookedPatientName(bf.getBill()) + " (Appointment No " + bs.getSerialNo() + ")").trim());
        }
        return String.join(", ", names);
    }

    private String bookedPatientName(Bill bill) {
        // Online bookings show the name from the online booking, as the fee tables do
        if (bill.getBillTypeAtomic() == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT
                && bill.getReferenceBill() != null
                && bill.getReferenceBill().getOnlineBooking() != null
                && bill.getReferenceBill().getOnlineBooking().getPatientName() != null) {
            String title = bill.getReferenceBill().getOnlineBooking().getTitle();
            return (title == null || title.trim().isEmpty() ? "" : title + ". ")
                    + bill.getReferenceBill().getOnlineBooking().getPatientName();
        }
        if (bill.getPatient() != null && bill.getPatient().getPerson() != null
                && bill.getPatient().getPerson().getNameWithTitle() != null) {
            return bill.getPatient().getPerson().getNameWithTitle();
        }
        return "";
    }

    public void performCalculations() {
        calculateTotalDue();
        calculateTotalPay();
    }

    public void calculateTotalPay() {
        totalPaying = 0;
        for (BillFee f : payingBillFees) {
            double amountToPay = f.getPayingAmount() != null
                    ? f.getPayingAmount()
                    : (f.getFeeValue() - f.getPaidValue());
            totalPaying = totalPaying + amountToPay;
        }
    }

    public List<ServiceSession> getServiceSessions() {
        serviceSessions = new ArrayList<ServiceSession>();
        String sql;

        if (currentStaff != null) {
            Calendar c = Calendar.getInstance();
            c.setTime(getDate());
            int wd = c.get(Calendar.DAY_OF_WEEK);
            sql = "Select s From ServiceSession s where s.retired=false and s.staff.id=" + getCurrentStaff().getId() + " and s.sessionWeekday=" + wd;
            serviceSessions = getServiceSessionFacade().findByJpql(sql);
        }

        return serviceSessions;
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

    public void prepareAdd() {
        current = new BilledBill();
    }

    public void setSelectedItems(List<Bill> selectedItems) {
        this.selectedItems = selectedItems;
    }

    public void fillSessions() {
        String sql;
        Map m = new HashMap();
        sql = "Select s From ServiceSession s "
                + " where s.retired=false "
                + " and type(s)=:class "
                + " and s.staff=:doc "
                + " and s.originatingSession is null "
                + " order by s.sessionWeekday,s.startingTime";
        m.put("doc", currentStaff);
        m.put("class", ServiceSession.class);
        serviceSessionList = getServiceSessionFacade().findByJpql(sql, m);
    }

    private Bill createPaymentBill() {
        BilledBill tmp = new BilledBill();
        tmp.setBillDate(Calendar.getInstance().getTime());
        tmp.setBillTime(Calendar.getInstance().getTime());
        tmp.setBillType(BillType.ChannelProPayment);
        tmp.setCreatedAt(Calendar.getInstance().getTime());
        tmp.setCreater(getSessionController().getLoggedUser());
        tmp.setDepartment(getSessionController().getDepartment());
        tmp.setDeptId(getBillNumberBean().departmentBillNumberGenerator(getSessionController().getDepartment(), BillType.ChannelProPayment, BillClassType.BilledBill, BillNumberSuffix.CHNPROPAY));
        tmp.setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), BillType.ChannelProPayment, BillClassType.BilledBill, BillNumberSuffix.CHNPROPAY));
        tmp.setBillTypeAtomic(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_CHANNELING_SERVICE_SESSION);
        tmp.setDiscount(0.0);
        tmp.setDiscountPercent(0.0);

        tmp.setInstitution(getSessionController().getInstitution());
        tmp.setNetTotal(0 - totalPaying);
        tmp.setPaymentMethod(paymentMethod);
        tmp.setStaff(currentStaff);
        tmp.setToStaff(currentStaff);
        tmp.setTotal(0 - totalPaying);

        return tmp;
    }

    public Payment createPaymentProPayment(Bill bill, PaymentMethod pm) {
        Payment p = new Payment();
        p.setBill(bill);
        double valueToSet = 0 - Math.abs(bill.getNetTotal());
        p.setPaidValue(valueToSet);
        if (pm == null) {
            pm = bill.getPaymentMethod();
        }
        setPaymentMethodData(p, pm);
        return p;
    }

    public void setPaymentMethodData(Payment p, PaymentMethod pm) {
        p.setInstitution(getSessionController().getInstitution());
        p.setDepartment(getSessionController().getDepartment());
        p.setCreatedAt(new Date());
        p.setCreater(getSessionController().getLoggedUser());
        p.setPaymentMethod(pm);
        if (p.getId() == null) {
            getPaymentFacade().create(p);
        }
        getPaymentFacade().edit(p);
    }

    private Bill createPaymentBillForSession() {
        BilledBill tmp = new BilledBill();
        tmp.setBillDate(Calendar.getInstance().getTime());
        tmp.setBillTime(Calendar.getInstance().getTime());
        tmp.setBillType(BillType.ChannelProPayment);
        tmp.setBillTypeAtomic(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_CHANNELING_SERVICE);
        tmp.setCreatedAt(Calendar.getInstance().getTime());
        tmp.setCreater(getSessionController().getLoggedUser());
        tmp.setDepartment(getSessionController().getDepartment());

        tmp.setDeptId(getBillNumberBean().departmentBillNumberGenerator(getSessionController().getDepartment(), BillType.ChannelProPayment, BillClassType.BilledBill, BillNumberSuffix.CHNPROPAY));
        tmp.setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), BillType.ChannelProPayment, BillClassType.BilledBill, BillNumberSuffix.CHNPROPAY));

        tmp.setDiscount(0.0);
        tmp.setDiscountPercent(0.0);

        tmp.setInstitution(getSessionController().getInstitution());
        tmp.setNetTotal(0 - totalPaying);
        tmp.setPaymentMethod(paymentMethod);
        if (sessionInstance == null || sessionInstance.getStaff() == null) {
            if (currentStaff != null) {
                tmp.setStaff(currentStaff);
                tmp.setToStaff(currentStaff);
            } else {
                // Handle the case when both sessionInstance and currentStaff are null
                // Depending on your requirements, you might throw an exception or handle it differently
                throw new IllegalStateException("Both sessionInstance and currentStaff are null.");
            }
        } else {
            tmp.setStaff(sessionInstance.getStaff());
            tmp.setToStaff(sessionInstance.getStaff());
        }
        tmp.setTotal(0 - totalPaying);

        return tmp;
    }

    private Bill createPaymentBillAgent() {
        BilledBill tmp = new BilledBill();
        tmp.setBillDate(Calendar.getInstance().getTime());
        tmp.setBillTime(Calendar.getInstance().getTime());
        tmp.setBillType(BillType.ChannelAgencyCommission);
        tmp.setBillTypeAtomic(BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_CHANNELING_SERVICE_FOR_AGENCIES);
        tmp.setCreatedAt(Calendar.getInstance().getTime());
        tmp.setCreater(getSessionController().getLoggedUser());
        tmp.setDepartment(getSessionController().getDepartment());

        tmp.setDeptId(getBillNumberBean().departmentBillNumberGenerator(getSessionController().getDepartment(), BillType.ChannelAgencyCommission, BillClassType.BilledBill, BillNumberSuffix.AGNPAY));
        tmp.setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), BillType.ChannelAgencyCommission, BillClassType.BilledBill, BillNumberSuffix.AGNPAY));

        tmp.setDiscount(0.0);
        tmp.setDiscountPercent(0.0);

        tmp.setInstitution(getSessionController().getInstitution());
        tmp.setNetTotal(0 - totalPaying);
        tmp.setPaymentMethod(paymentMethod);
        tmp.setToInstitution(institution);
//        tmp.setStaff(currentStaff);
        //tmp.setToStaff(currentStaff);
        tmp.setTotal(0 - totalPaying);

        return tmp;
    }

    private boolean checkBillFeeValue() {
        for (BillFee f : payingBillFees) {
            if (f.getFeeValue() == 0.0) {
                return true;
            }
        }
        return false;
    }

    private boolean errorCheck() {
        if (currentStaff == null) {
            JsfUtil.addErrorMessage("Please select a Staff Memeber");
            return true;
        }

        if (checkBillFeeValue()) {
            JsfUtil.addErrorMessage("There is a Credit Bill");
            return true;
        }

        for (BillFee bf : getPayingBillFees()) {
            double outstanding = bf.getFeeValue() - bf.getPaidValue();
            if (bf.getPayingAmount() == null || bf.getPayingAmount() <= 0) {
                JsfUtil.addErrorMessage("Please enter a valid paying amount for all selected fees");
                return true;
            }
            if (bf.getPayingAmount() - outstanding > 0.1) {
                JsfUtil.addErrorMessage("Paying amount cannot exceed the due amount for a fee");
                return true;
            }
        }

        performCalculations();
        if (totalPaying == 0) {
            JsfUtil.addErrorMessage("Total Paying Amount is zero. Please select payments to update");
            return true;
        }
        if (paymentMethod == null) {
            JsfUtil.addErrorMessage("Please select a payment method");
            return true;
        }

        return false;
    }

    private boolean errorCheckForSessionPayments() {
        if (sessionInstance == null) {
            JsfUtil.addErrorMessage("Error. No Session Instance");
            return true;
        }
        if (checkBillFeeValue()) {
            JsfUtil.addErrorMessage("There is a Credit Bill");
            return true;
        }
        refreshSelectedAbsentStatus();
        String absentPatientsError = getSessionAbsentPatientsError();
        if (!absentPatientsError.isEmpty()) {
            JsfUtil.addErrorMessage(absentPatientsError);
            return true;
        }
        String absentBookings = getWarnedAbsentBookings();
        if (!absentBookings.isEmpty()
                && !Arrays.asList(warnedAbsentBookings.split(",")).containsAll(Arrays.asList(absentBookings.split(",")))) {
            // The page did not show the warning for these patients yet, so the user did not confirm
            JsfUtil.addErrorMessage("Absent patients are selected. Check the warning and click Pay Doctor again.");
            return true;
        }

        performCalculations();
        if (totalPaying == 0) {
            JsfUtil.addErrorMessage("Total Paying Amount is zero. Please select payments to update");
            return true;
        }
        if (paymentMethod == null) {
            JsfUtil.addErrorMessage("Please select a payment method");
            return true;
        }

        return false;
    }

    private boolean errorCheckForAgency() {
//        if (currentStaff == null) {
//            JsfUtil.addErrorMessage("Please select a Staff Memeber");
//            return true;
//        }

        if (checkBillFeeValue()) {
            JsfUtil.addErrorMessage("There is a Credit Bill");
            return true;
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

    public void settleBill() {
        if (errorCheck()) {
            return;
        }
        if (isDrawerCashShort()) {
            return;
        }
        calculateTotalPay();
        Bill b = createPaymentBillForSession();
        current = b;
        getBillFacade().create(b);
        Payment payment = createPaymentProPayment(b, paymentMethod);
        drawerController.updateDrawerForOuts(payment);
        saveBillItemsAndFees(b);
        if (sessionController.getDepartmentPreference().isSendSmsOnChannelBookingDocterPayment()) {
            sendSmsAfterDocPayment();
        }
        printPreview = true;
        currentStaff = null;
        JsfUtil.addSuccessMessage("Successfully Paid");
    }

    private boolean isDrawerCashShort() {
        if (paymentMethod != PaymentMethod.Cash) {
            return false;
        }
        // The drawer is read only when drawer management is on
        if (configOptionApplicationController.getBooleanValueByKey("Enable Drawer Manegment", true)
                && findStoredCashInHand() < totalPaying) {
            JsfUtil.addErrorMessage("Not enough cash in your drawer to make this payment");
            return true;
        }
        return false;
    }

    /**
     * The cash in the drawer as the database has it now. The session keeps an
     * older copy of the drawer, which does not show the payments made after it
     * was read. No drawer, or no value, counts as no cash.
     */
    private double findStoredCashInHand() {
        Drawer drawer = financialTransactionController.getLoggedUserDrawer();
        if (drawer != null && drawer.getId() != null) {
            drawer = drawerFacade.findWithoutCache(drawer.getId());
        }
        if (drawer == null || drawer.getCashInHandValue() == null) {
            return 0;
        }
        return drawer.getCashInHandValue();
    }

    public void settleSessionPaymentBill() {
        if (errorCheckForSessionPayments()) {
            return;
        }
        calculateTotalPay();
        // The bill goes to the doctor that the page shows
        currentStaff = getSessionPaymentStaff();
        Bill b = createPaymentBill();

        getBillFacade().create(b);
        createPaymentProPayment(b, paymentMethod);
        List<BillItem> bis = saveBillItemsAndFees(b);
        if (bis != null && !bis.isEmpty()) {
            BillSession bs = createBillSession(bis.get(0), sessionInstance);
            b.setSingleBillSession(bs);
            b.setSingleBillItem(bis.get(0));
        }
        current = b;
        if (sessionController.getDepartmentPreference().isSendSmsOnChannelBookingDocterPayment()) {
            sendSmsAfterSessionPayment();
        }
        printPreview = true;
        currentStaff = null;
        JsfUtil.addSuccessMessage("Successfully Paid");
    }

    private BillSession createBillSession(BillItem billItem, SessionInstance si) {
        BillSession bs = new BillSession();
        bs.setAbsent(false);
        bs.setBill(billItem.getBill());
        bs.setBillItem(billItem);
        bs.setCreatedAt(new Date());
        bs.setCreater(getSessionController().getLoggedUser());
        bs.setDepartment(si.getDepartment());
        bs.setInstitution(si.getInstitution());
        bs.setSessionInstance(si);
        bs.setSessionDate(si.getSessionDate());
        bs.setSessionTime(si.getSessionTime());
        bs.setStaff(si.getOriginatingSession().getStaff());
        billSessionFacade.create(bs);
        return bs;
    }

    public void sendSmsAfterDocPayment() {
        Sms e = new Sms();
        e.setCreatedAt(new Date());
        e.setCreater(sessionController.getLoggedUser());
        e.setBill(current);
        e.setCreatedAt(new Date());
        e.setCreater(sessionController.getLoggedUser());
        e.setReceipientNumber(current.getStaff().getPerson().getPhone());
        e.setSendingMessage(generateDoctorPaymentSms(current));
        e.setDepartment(getSessionController().getLoggedUser().getDepartment());
        e.setInstitution(getSessionController().getLoggedUser().getInstitution());
        e.setPending(false);
        e.setSmsType(MessageType.DoctorPayment);
        getSmsFacade().create(e);
        Boolean sent = smsManager.sendSms(e);
        if (sent) {
            JsfUtil.addSuccessMessage("SMS Sent");
        } else {
            JsfUtil.addSuccessMessage("SMS Failed");
        }
        e.setSentSuccessfully(sent);
        getSmsFacade().edit(e);
    }

    public void sendSmsAfterSessionPayment() {
        Sms e = new Sms();
        e.setCreatedAt(new Date());
        e.setCreater(sessionController.getLoggedUser());
        e.setBill(current);
        e.setCreatedAt(new Date());
        e.setCreater(sessionController.getLoggedUser());
        e.setReceipientNumber(current.getStaff().getPerson().getMobile());
        e.setSendingMessage(generateSessionPaymentSms(current, sessionInstance));
        e.setDepartment(getSessionController().getLoggedUser().getDepartment());
        e.setInstitution(getSessionController().getLoggedUser().getInstitution());
        e.setPending(false);
        e.setSmsType(MessageType.DoctorPayment);
        getSmsFacade().create(e);
        Boolean sent = smsManager.sendSms(e);
        if (sent) {
            JsfUtil.addSuccessMessage("SMS Sent");
        } else {
            JsfUtil.addSuccessMessage("SMS Failed");
        }
        e.setSentSuccessfully(sent);
        getSmsFacade().edit(e);

    }

    private String generateDoctorPaymentSms(Bill b) {
        String s;
        String template;
        String date = CommonFunctions.getDateFormat(b.getBillDate(),
                "dd MMM");
        //System.out.println("date = " + date);
        String time = CommonFunctions.getDateFormat(
                b.getBillTime(),
                "hh:mm a");
        //System.out.println("time = " + time);
        ServiceSession ss = null;
        if (b != null && b.getSingleBillSession() != null && b.getSingleBillSession().getSessionInstance() != null
                && b.getSingleBillSession().getSessionInstance().getOriginatingSession() != null) {
            ss = b.getSingleBillSession().getSessionInstance().getOriginatingSession();
        }
        if (ss != null && ss.getStartingTime() != null) {
            time = CommonFunctions.getDateFormat(
                    ss.getStartingTime(),
                    "hh:mm a");
        } else {
            //System.out.println("Null Error");
        }
        if (sessionController.getDepartmentPreference().getSmsTemplateForChannelBookingDoctorPayment() == null) {
            String doc = b.getStaff().getPerson().getNameWithTitle();
            s = "Dear "
                    + "{doctor}"
                    + "{dept_id}"
                    + "Your Payment of the "
                    + ""
                    + "{session_name}"
                    + " on "
                    + "{date} "
                    + ""
                    + "Patient Count - "
                    + "{patient_count}"
                    + " and the total is "
                    + "{net_total}"
                    + ". Thank you";
            sessionController.getDepartmentPreference().setSmsTemplateForChannelBookingDoctorPayment(doc);
            template = doc;
        } else {
            template = sessionController.getDepartmentPreference().getSmsTemplateForChannelBookingDoctorPayment();
        }
        s = genarateTemplateForSms(b, template);

        return s;
    }

    private String generateSessionPaymentSms(Bill b, SessionInstance si) {
        String s;
        String template;
        String date = CommonFunctions.getDateFormat(si.getSessionDate(),
                "dd MMM");
        //System.out.println("date = " + date);
        String time = "";
        if (si.getSessionTime() != null) {
            time = CommonFunctions.getDateFormat(
                    si.getSessionTime(),
                    "hh:mm a");
        } else if (si.getOriginatingSession().getStartingTime() != null) {
            time = CommonFunctions.getDateFormat(
                    si.getOriginatingSession().getStartingTime(),
                    "hh:mm a");
        }
        template = sessionController.getDepartmentPreference().getSmsTemplateForChannelBookingDoctorPayment();
        s = genarateTemplateForSms(b, sessionInstance, template);
        return s;
    }

    public String genarateTemplateForSms(Bill b, String input) {
        String s;
        if (b == null) {
            s = "error in bill";
            return s;
        }
        if (b.getSingleBillSession() == null) {
            s = "error in bill session";
            return s;
        }
        if (b.getSingleBillSession().getSessionInstance() == null) {
            s = "error in session Instance";
            return s;
        }
        if (b.getSingleBillSession().getSessionInstance().getOriginatingSession() == null) {
            s = "error in Originating Session";
            return s;
        }

        SessionInstance si = b.getSingleBillSession().getSessionInstance();
        ServiceSession oss = si.getOriginatingSession();

        String time = CommonFunctions.getDateFormat(
                oss.getStartingTime(),
                sessionController.getApplicationPreference().getShortTimeFormat());

        String date = CommonFunctions.getDateFormat(si.getSessionDate(),
                "dd MMM");

        String doc = b.getStaff().getPerson().getNameWithTitle();
        int no = b.getBillItems().size();
        double total = b.getTotal();
        String sessionName = oss.getName();

//        String input = sessionController.getDepartmentPreference().getDocterPaymentSMSTemplate();
        s = input.replace("{doctor}", doc)
                .replace("{patient_count}", String.valueOf(no))
                .replace("{doc}", doc)
                .replace("{time}", time)
                .replace("{date}", date)
                .replace("{No}", String.valueOf(no))
                .replace("{ins_id}", b.getInsId())
                .replace("{dept_id}", b.getDeptId())
                .replace("{net_total}", String.valueOf(-total))
                .replace("{session_name}", sessionName);

        return s;
    }

    public String genarateTemplateForSms(Bill b, SessionInstance sii, String template) {
        String s;
        if (b == null) {
            s = "error in bill";
            return s;
        }

        SessionInstance si = sii;
        ServiceSession oss = si.getOriginatingSession();

        String time = CommonFunctions.getDateFormat(
                oss.getStartingTime(),
                sessionController.getApplicationPreference().getShortTimeFormat());

        String date = CommonFunctions.getDateFormat(si.getSessionDate(),
                "dd MMM");

        String doc = b.getStaff().getPerson().getNameWithTitle();
        int no = b.getBillItems().size();
        double total = b.getTotal();
        String sessionName = oss.getName();

//        String input = sessionController.getDepartmentPreference().getDocterPaymentSMSTemplate();
        s = template.replace("{doctor}", doc)
                .replace("{patient_count}", String.valueOf(no))
                .replace("{doc}", doc)
                .replace("{time}", time)
                .replace("{date}", date)
                .replace("{No}", String.valueOf(no))
                .replace("{ins_id}", b.getInsId())
                .replace("{dept_id}", b.getDeptId())
                .replace("{net_total}", String.valueOf(-total))
                .replace("{session_name}", sessionName);

        return s;
    }

    public void settleBillAgent() {
        if (errorCheckForAgency()) {
            return;
        }
        if (isDrawerCashShort()) {
            return;
        }
        calculateTotalPay();
        Bill b = createPaymentBillAgent();
        current = b;
        getBillFacade().create(b);
        Payment payment = createPaymentProPayment(b, paymentMethod);
        drawerController.updateDrawerForOuts(payment);
        saveBillItemsAndFees(b);
        printPreview = true;
        JsfUtil.addSuccessMessage("Successfully Paid");
        //////// // System.out.println("Paid");
    }

    private List<BillItem> saveBillItemsAndFees(Bill b) {
        List<BillItem> bis = new ArrayList<>();
        for (BillFee bf : getPayingBillFees()) {
            double amountPaidNow = bf.getPayingAmount() != null
                    ? bf.getPayingAmount()
                    : (bf.getFeeValue() - bf.getPaidValue());
            BillItem i = saveBillItemForPaymentBill(b, bf, amountPaidNow);
            bf.setPaidValue(bf.getPaidValue() + amountPaidNow);
            bf.setSettleValue(bf.getSettleValue() + amountPaidNow);
            getBillFeeFacade().edit(bf);
            BillFee nbf = new BillFee();
            nbf.setBillItem(i);
            nbf.setBill(b);
            nbf.setReferenceBillFee(bf);
            nbf.setFeeValue(amountPaidNow);
            billFeeFacade.create(nbf);
            bis.add(i);
        }
        return bis;
    }

    private BillItem saveBillItemForPaymentBill(Bill b, BillFee bf, double amountPaidNow) {
        BillItem i = new BillItem();
        i.setReferanceBillItem(bf.getBillItem());
        i.setReferenceBill(bf.getBill());
        i.setPaidForBillFee(bf);
        i.setBill(b);
        i.setCreatedAt(Calendar.getInstance().getTime());
        i.setCreater(getSessionController().getLoggedUser());
        i.setDiscount(0.0);
        i.setGrossValue(amountPaidNow);
        i.setNetValue(amountPaidNow);
        i.setQty(1.0);
        i.setRate(amountPaidNow);
        getBillItemFacade().create(i);
        b.getBillItems().add(i);
        return i;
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

    public ChannelStaffPaymentBillController() {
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

    public void setCurrent(Bill current) {
//        currentStaff = null;
//        dueBillFees = new ArrayList<BillFee>();
//        payingBillFees = new ArrayList<BillFee>();
//        totalPaying = 0.0;
//        totalDue = 0.0;
//        recreateModel();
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
        //Dont Remove Comments if u want ask Safrin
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
        //Dont Remove Comments if u want ask Safrin
        if (fromDate == null) {
            fromDate = CommonFunctions.getStartOfDay(new Date());
        }
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
        //  resetLists();
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public List<BillFee> getDueBillFeeReport() {
        String sql;
        Map temMap = new HashMap();
        sql = "select b from BillFee b where b.retired=false and b.bill.cancelled=false and (b.feeValue - b.paidValue) > 0 and b.bill.institution.id=" + getSessionController().getInstitution().getId() + " and b.bill.billDate between :fromDate and :toDate order by b.staff.id  ";
        //////// // System.out.println("sql is " + sql);
        temMap.put("toDate", getToDate());
        temMap.put("fromDate", getFromDate());

        dueBillFeeReport = getBillFeeFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);
        //////// // System.out.println(dueBillFeeReport.size());

        if (dueBillFeeReport == null) {
            dueBillFeeReport = new ArrayList<>();
        }

        return dueBillFeeReport;
    }

//     sql = "select b from BillFee b where b.retired=false and (b.bill.billType=:btp or b.bill.billType=:btp2)"
//                    + "and b.bill.id in(Select bs.bill.id From BillSession bs where bs.retired=false and bs.serviceSession.id=" + getSelectedServiceSession().getId() + " and bs.sessionDate= :ssDate) "
//                    + "and b.bill.cancelled=false and b.bill.refunded=false  and (b.feeValue - b.paidValue) > 0 and b.staff.id = " + currentStaff.getId();
    public void setDueBillFeeReport(List<BillFee> dueBillFeeReport) {
        this.dueBillFeeReport = dueBillFeeReport;
    }

    public List<BillItem> getBillItems() {
        if (getCurrent() != null) {
            String sql = "SELECT b FROM BillItem b WHERE b.retired=false and b.bill.id = " + current.getId();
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

    public void setBillFees(List<BillFee> billFees) {
        this.billFees = billFees;
    }

    public void setItems(List<Bill> items) {
        this.items = items;

    }

    public Date getDate() {
        if (date == null) {
            date = new Date();
        }
        return date;
    }

    public void setDate(Date date) {
        this.date = date;
    }

    public List<ServiceSession> getServiceSession() {
        return serviceSessions;
    }

    public void setServiceSession(List<ServiceSession> serviceSession) {
        this.serviceSessions = serviceSession;
    }

    public List<ServiceSession> getServiceSessionList() {
        return serviceSessionList;
    }

    public void setServiceSessionList(List<ServiceSession> serviceSessionList) {
        this.serviceSessionList = serviceSessionList;
    }

    public ServiceSessionFacade getServiceSessionFacade() {
        return serviceSessionFacade;
    }

    public void setServiceSessionFacade(ServiceSessionFacade serviceSessionFacade) {
        this.serviceSessionFacade = serviceSessionFacade;

    }

    public ServiceSession getSelectedServiceSession() {
        return selectedServiceSession;
    }

    public void setSelectedServiceSession(ServiceSession selectedServiceSession) {
        this.selectedServiceSession = selectedServiceSession;
    }

    public List<BillFee> getFilteredBillFee() {
        return filteredBillFee;
    }

    public void setFilteredBillFee(List<BillFee> filteredBillFee) {
        this.filteredBillFee = filteredBillFee;
    }

    public boolean isConsiderDate() {
        return considerDate;
    }

    public void setConsiderDate(boolean considerDate) {
        this.considerDate = considerDate;
    }

    public BillFee getBillFee() {
        return billFee;
    }

    public void setBillFee(BillFee billFee) {
        if (billFee != null) {
            setSpeciality(billFee.getSpeciality());
            setCurrentStaff(billFee.getStaff());
            calculateDueFees();
        }
        this.billFee = billFee;
    }

    public SmsManagerEjb getSmsManager() {
        return smsManager;
    }

    public void setSmsManager(SmsManagerEjb smsManager) {
        this.smsManager = smsManager;
    }

    public SmsFacade getSmsFacade() {
        return smsFacade;
    }

    public void setSmsFacade(SmsFacade smsFacade) {
        this.smsFacade = smsFacade;
    }

    public SessionInstance getSessionInstance() {
        return sessionInstance;
    }

    public void setSessionInstance(SessionInstance sessionInstance) {
        this.sessionInstance = sessionInstance;
    }

    public PaymentFacade getPaymentFacade() {
        return paymentFacade;
    }

    public void setPaymentFacade(PaymentFacade paymentFacade) {
        this.paymentFacade = paymentFacade;
    }

    public void newPayment() {
        makenull();
    }

    /**
     * Opens the doctor payment page for a due selected on the Payment Due
     * Search page. Clears the state of an earlier payment first, so the page
     * shows the payment form and not the last paid bill (#26988).
     */
    public String navigateToPayDueBillFee(BillFee dueBillFee) {
        if (dueBillFee == null) {
            JsfUtil.addErrorMessage("Select a due to pay");
            return null;
        }
        makenull();
        selectedServiceSession = null;
        considerDate = false;
        setBillFee(dueBillFee);
        calculateTotalDue();
        if (currentStaff != null) {
            fillSessions();
        }
        // Keep any message from loading the dues across the redirect
        FacesContext.getCurrentInstance().getExternalContext().getFlash().setKeepMessages(true);
        return "/channel/channel_payment_staff_bill?faces-redirect=true";
    }

    /**
     * The doctor a session payment is made to: the session's own doctor, else
     * the doctor of the session setup, else the selected doctor. The session
     * payment pages, the payment bill and the payment SMS all use this, so the
     * cashier always sees the doctor who is paid (#26988).
     */
    public Staff getSessionPaymentStaff() {
        if (sessionInstance != null) {
            if (sessionInstance.getStaff() != null) {
                return sessionInstance.getStaff();
            }
            if (sessionInstance.getOriginatingSession() != null
                    && sessionInstance.getOriginatingSession().getStaff() != null) {
                return sessionInstance.getOriginatingSession().getStaff();
            }
        }
        return currentStaff;
    }

    /**
     * Prepares the session payment page for the Pay Session button. Clears the
     * state of an earlier payment first, so the page shows the payment form
     * for this session and not the last paid bill (#26988).
     */
    public void prepareSessionPayment(SessionInstance sessionInstanceToPay) {
        makenull();
        setSessionInstance(sessionInstanceToPay);
        currentStaff = getSessionPaymentStaff();
        calculateSessionDueFees();
        calculateTotalDue();
    }

    /**
     *
     */
    @FacesConverter(forClass = BilledBill.class)
    public static class StaffPaymentBillControllerConverter implements Converter {

        @Override
        public Object getAsObject(FacesContext facesContext, UIComponent component, String value) {
            if (value == null || value.isEmpty()) {
                return null;
            }
            ChannelStaffPaymentBillController controller = (ChannelStaffPaymentBillController) facesContext.getApplication().getELResolver().
                    //getValue(facesContext.getELContext(), null, "billController");
                    getValue(facesContext.getELContext(), null, "staffPaymentBillController");
            return controller.billFacade.find(getKey(value));
        }

        java.lang.Long getKey(String value) {
            java.lang.Long key;
            key = Long.valueOf(value);
            return key;
        }

        String getStringKey(java.lang.Long value) {
            StringBuilder sb = new StringBuilder();
            sb.append(value);
            return sb.toString();
        }

        @Override
        public String getAsString(FacesContext facesContext, UIComponent component, Object object) {
            if (object == null) {
                return null;
            }
            if (object instanceof BilledBill) {
                BilledBill o = (BilledBill) object;
                return getStringKey(o.getId());
            } else {
                throw new IllegalArgumentException("object " + object + " is of type "
                        + object.getClass().getName() + "; expected type: " + ChannelStaffPaymentBillController.class.getName());
            }
        }
    }
}
