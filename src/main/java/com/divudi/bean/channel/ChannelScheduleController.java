/*
 * To change this template, choose Tools | Templates
 * and open the template in the editor.
 */
package com.divudi.bean.channel;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.ConfigOptionController;
import com.divudi.bean.common.DoctorSpecialityController;
import com.divudi.bean.common.ItemController;
import com.divudi.bean.common.ItemForItemController;
import com.divudi.bean.common.SessionController;

import com.divudi.core.data.FeeChangeType;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.dto.ChannelHospitalFeeDTO;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.FeeChange;
import com.divudi.core.entity.ItemFee;
import com.divudi.core.entity.ServiceSession;
import com.divudi.core.entity.SessionNumberGenerator;
import com.divudi.core.entity.Speciality;
import com.divudi.core.entity.Consultant;
import com.divudi.core.entity.Staff;
import com.divudi.core.facade.DepartmentFacade;
import com.divudi.core.facade.FeeChangeFacade;
import com.divudi.core.facade.FeeFacade;
import com.divudi.core.facade.ItemFeeFacade;
import com.divudi.core.facade.ServiceSessionFacade;
import com.divudi.core.facade.SessionNumberGeneratorFacade;
import com.divudi.core.facade.StaffFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.util.SmsSendSummary;
import com.divudi.core.util.SmsBatchSender;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.MessageType;
import com.divudi.core.data.OptionScope;
import com.divudi.core.data.channel.ChannelScheduleEvent;
import com.divudi.ejb.ChannelBean;
import com.divudi.ejb.SmsManagerEjb;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.DoctorSpeciality;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.Sms;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.entity.lab.ItemForItem;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.DoctorSpecialityFacade;
import com.divudi.core.facade.ItemForItemFacade;
import com.divudi.core.facade.SessionInstanceFacade;
import com.divudi.core.facade.SmsFacade;
import com.divudi.core.util.CommonFunctions;
import java.io.Serializable;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;
import static org.apache.commons.lang3.StringUtils.isNumeric;
import org.primefaces.event.SelectEvent;
import org.primefaces.model.DefaultScheduleModel;
import org.primefaces.model.ScheduleModel;

/**
 *
 * @author safrin
 */
@Named
@SessionScoped
public class ChannelScheduleController implements Serializable {
//SheduleController

    @EJB
    private StaffFacade staffFacade;
    @EJB
    private ServiceSessionFacade facade;
    @EJB
    private FeeFacade feeFacade;
    @EJB
    FeeChangeFacade feeChangeFacade;
    @EJB
    SessionNumberGeneratorFacade sessionNumberGeneratorFacade;
    @EJB
    private ServiceSessionFacade serviceSessionFacade;
    @EJB
    private DoctorSpecialityFacade doctorSpecialityFacade;
    @EJB
    private SessionInstanceFacade sessionInstanceFacade;
    @EJB
    private BillSessionFacade billSessionFacade;
    @EJB
    private SmsFacade smsFacade;
    @EJB
    private SmsManagerEjb smsManager;
    @EJB
    private com.divudi.service.channel.SessionInstanceTimeService sessionInstanceTimeService;
    @EJB
    private ChannelBean channelBean;
    @EJB
    private ItemForItemFacade itemForItemFacade;

    @Inject
    private SessionController sessionController;
    @Inject
    private ItemForItemController itemForItemController;
    @Inject
    private SessionInstanceController sessionInstanceController;
    @Inject
    private BookingController bookingController;
    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    private ItemController itemController;
    @Inject
    private DoctorSpecialityController doctorSpecialityController;
    @Inject
    ChannelScheduleController channelScheduleController;
    @Inject
    ConfigOptionController configOptionController;

    private Speciality speciality;
    ServiceSession current;
    private Item additionalItemToAdd;
    private ItemForItem additionalItemToRemove;
    private List<ItemForItem> additionalItemsAddedForCurrentSession;
    private Staff currentStaff;
    private List<ServiceSession> filteredValue;
    List<SessionNumberGenerator> lstSessionNumberGenerator;
    List<ItemFee> itemFees;
    //change Fee
    Date effectiveDate;
    List<FeeChange> feeChanges;
    List<FeeChange> feeChangesList;
    boolean feeChangeStaff;
    private List<SessionInstance> sessionInstances;
    private SessionInstance currentSessionInstance;
    private List<BillSession> billSessions;
    private Date sessionStartingDate;
    private ScheduleModel eventModel;
    List<Staff> listConsultant;
    ItemFee itemFee;
    List<Department> departments;
    private List<Staff> staffs;
    int tabIndex;

    private SessionInstance updatedSessionInstance;
    private String updatedSessionDateFormatted;
    private String sessionInstanceOldDayMonthFormatted;
    private String updatedSessionStartTimeFormatted;
    private String sessionInstanceOldTimeFormatted;
    private Date sessionInstanceOldDayMonth;
    private Date sessionInstanceOldTime;
    private List<ServiceSession> retiredItems;

    public String channelSheduleForAllDoctor(Staff stf) {
        if (stf == null) {
            getSelectedConsultants();
            for (Staff st : listConsultant) {
                generateSessions(st);
            }
        }
        generateSessions(stf);

        return "/channel/all_doctor_channel?faces-redirect=true";
    }

    public String navigateSheduleManagementFromChannelBooking(Speciality speciality, Staff staff, SessionInstance session) {
        if (speciality != null) {
            this.speciality = speciality;
        }
        if (staff != null) {
            this.currentStaff = staff;
        }
        if (session != null) {
            this.current = session.getOriginatingSession();
            fillFees();
        }

        return "/channel/channel_shedule?faces-redirect=true";
    }

    public String navigateSessionManagementFromChannelBooking(Speciality speciality, Staff staff, SessionInstance session) {
        if (speciality != null) {
            this.speciality = speciality;
        }
        if (staff != null) {
            this.currentStaff = staff;
        }
        if (session != null) {
            this.current = session.getOriginatingSession();
            fillSessionInstance();
            this.currentSessionInstance = session;
            assignOlddateAndOldTimFromCurrentSessionInstance();
        }

        return "/channel/session_instance_management?faces-redirect=true";
    }

    public void updateSessionEndTime() {
        String sessionDuration = configOptionApplicationController.getShortTextValueByKey("Default Channel Session Duration", "2");
        int duration = 0;
        if (isNumeric(sessionDuration)) {
            duration = Integer.parseInt(sessionDuration);
        } else {
            duration = 2;
        }

        if (getCurrent().getStartingTime() == null) {
            getCurrent().setEndingTime(null);
        } else {
            Calendar e = Calendar.getInstance();
            e.setTime(getCurrent().getStartingTime());
            e.add(Calendar.HOUR, duration);
            getCurrent().setEndingTime(e.getTime());
        }
    }

    public void generateSessions(Staff st) {
        sessionInstances = new ArrayList<>();
        String jpql;
        Map params = new HashMap();
        params.put("staff", st);
        params.put("class", ServiceSession.class);
        if (st != null) {
            jpql = "Select s From ServiceSession s "
                    + " where s.retired=false "
                    + " and s.staff=:staff "
                    + " and s.originatingSession is null"
                    + " and type(s)=:class ";
            boolean listChannelSessionsForLoggedDepartmentOnly = configOptionApplicationController.getBooleanValueByKey("List Channel Sessions For Logged Department Only", false);
            boolean listChannelSessionsForLoggedInstitutionOnly = configOptionApplicationController.getBooleanValueByKey("List Channel Sessions For Logged Institution Only", false);
            if (listChannelSessionsForLoggedDepartmentOnly) {
                jpql += " and s.department=:dept ";
                params.put("dept", sessionController.getDepartment());
            }
            if (listChannelSessionsForLoggedInstitutionOnly) {
                jpql += " and s.institution=:ins ";
                params.put("ins", sessionController.getInstitution());
            }
            jpql += " order by s.sessionWeekday,s.startingTime ";
            List<ServiceSession> selectedDoctorsServiceSessions = serviceSessionFacade.findByJpql(jpql, params);
            try {
                sessionInstances = channelBean.generateSesionInstancesFromServiceSessions(selectedDoctorsServiceSessions, sessionStartingDate);
            } catch (Exception e) {
            }
            generateSessionEvents(sessionInstances);
        } else {
            sessionInstances = new ArrayList<>();
        }

    }

    public void generateSessionEvents(List<SessionInstance> sss) {
        eventModel = new DefaultScheduleModel();
        for (SessionInstance s : sss) {
            ChannelScheduleEvent e = new ChannelScheduleEvent();
            e.setSessionInstance(s);
            e.setTitle(s.getName());
            e.setStartDate(CommonFunctions.convertDateToLocalDateTime(s.getTransStartTime()));
            e.setEndDate(CommonFunctions.convertDateToLocalDateTime(s.getTransEndTime()));
            eventModel.addEvent(e);
        }
    }

    public void onEventSelect(SelectEvent<ChannelScheduleEvent> selectEvent) {
        ChannelScheduleEvent event = selectEvent.getObject();
        if (event != null && event.getSessionInstance() != null) {
            currentSessionInstance = event.getSessionInstance();
        }
    }

    public List<Staff> getSelectedConsultants() {
        String sql;
        Map m = new HashMap();
        sql = " select s "
                + " from Staff s "
                + " where s.retired=:ret "
                + " and s.speciality in :sps "
                + " order by s.person.name ";
        m.put("ret", false);
        m.put("sps", doctorSpecialityController.getSelectedItems());
        listConsultant = getStaffFacade().findByJpql(sql, m);

        return listConsultant;
    }

    public List<ItemFee> getItemFees() {
        if (itemFees == null) {
            itemFees = new ArrayList<>();
        }
        return itemFees;
    }

    public void setItemFees(List<ItemFee> itemFees) {
        this.itemFees = itemFees;
    }

    @EJB
    private ItemFeeFacade itemFeeFacade;

    public String navigateToChannelSchedule() {
//        itemController.fillItemsForInward();
        return "/channel/channel_shedule?faces-redirect=true";
    }

    public String navigateToListRetiredChannelSchedules() {
        return "/channel/retired_channel_shedules?faces-redirect=true";
    }

    public String navigateToChannelScheduleManagement() {
        return "/channel/session_instance_management?faces-redirect=true";
    }

    public void fillBillSessions() {

        BillType[] billTypes = {
            BillType.ChannelAgent,
            BillType.ChannelCash,
            BillType.ChannelOnCall,
            BillType.ChannelStaff,
            BillType.ChannelCredit
        };
        List<BillType> bts = Arrays.asList(billTypes);
        String sql = "Select bs "
                + " From BillSession bs "
                + " where bs.retired=false"
                + " and bs.bill.billType in :bts"
                + " and type(bs.bill)=:class "
                + " and (bs.bill.billTypeAtomic is null or bs.bill.billTypeAtomic != :bta) "
                + " and bs.sessionInstance=:ss "
                + " order by bs.serialNo ";
        HashMap<String, Object> hh = new HashMap<>();
        hh.put("bts", bts);
        hh.put("class", BilledBill.class);
        hh.put("bta", BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_PENDING_PAYMENT);
        hh.put("ss", currentSessionInstance);
        billSessions = billSessionFacade.findByJpql(sql, hh);
    }

    public void sendSmsOnChannelDoctorArrival() {
        String smsTemplateForchannelBooking = sessionController.getApplicationPreference().getSmsTemplateForChannelBooking();
        fillBillSessions();
        if (billSessions == null || billSessions.isEmpty()) {
            return;
        }
        SmsSendSummary smsSummary = new SmsSendSummary();
        for (BillSession bs : billSessions) {
            if (bs.getBill() == null) {
                continue;
            }
            String smsTo = bs.getBill().getPatient().getPerson().getSmsNumber();
            if (SmsSendSummary.isBlank(smsTo)) {
                smsSummary.addNoPhone();
                continue;
            }
            Sms e = new Sms();
            e.setCreatedAt(new Date());
            e.setCreater(sessionController.getLoggedUser());
            e.setBill(bs.getBill());
            e.setReceipientNumber(smsTo);
            e.setSendingMessage(bookingController.createSmsForChannelBooking(bs.getBill(), smsTemplateForchannelBooking));
            e.setDepartment(getSessionController().getLoggedUser().getDepartment());
            e.setInstitution(getSessionController().getLoggedUser().getInstitution());
            e.setPending(false);
            e.setSmsType(MessageType.ChannelDoctorArrival);
            smsFacade.create(e);
            Boolean sent = smsManager.sendSms(e);
            smsSummary.add(sent);

        }
        smsSummary.report("SMS to all Patients");
    }

    public void sendSmsOnChannelAppointmentTimeChange() {
        String smsTemplateForchannelBookingAppointmentTImeChange = configOptionController.getLongTextValueByKey("Template for SMS sent on Channel Booking Appointment Time Changed", OptionScope.APPLICATION, null, null, null);
        if (smsTemplateForchannelBookingAppointmentTImeChange == null || smsTemplateForchannelBookingAppointmentTImeChange.trim().isEmpty()) {
            smsTemplateForchannelBookingAppointmentTImeChange = "Your appointment No. {serial_no} with Dr.{doctor} on {oldDayMonth}, at {oldTime} time changed to {newTime}.";
        }
        fillBillSessions();
        if (billSessions == null || billSessions.isEmpty()) {
            return;
        }
        SmsSendSummary smsSummary = new SmsSendSummary();
        List<Sms> prepared = new ArrayList<>();
        for (BillSession bs : billSessions) {
            if (bs.getBill() == null) {
                continue;
            }
            String smsTo = bs.getBill().getPatient() == null || bs.getBill().getPatient().getPerson() == null
                    ? null : bs.getBill().getPatient().getPerson().getSmsNumber();
            if (SmsSendSummary.isBlank(smsTo)) {
                smsSummary.addNoPhone();
                continue;
            }
            try {
                Sms e = new Sms();
                e.setCreatedAt(new Date());
                e.setCreater(sessionController.getLoggedUser());
                e.setBill(bs.getBill());
                e.setReceipientNumber(smsTo);
                e.setSendingMessage(createSmsForChannelBooking(bs.getBill(), smsTemplateForchannelBookingAppointmentTImeChange));
                e.setDepartment(getSessionController().getLoggedUser().getDepartment());
                e.setInstitution(getSessionController().getLoggedUser().getInstitution());
                e.setPending(false);
                e.setSmsType(MessageType.ChannelTimeDateChange);
                SmsBatchSender.markQueued(e);
                smsFacade.create(e);
                prepared.add(e);
            } catch (RuntimeException ex) {
                // One booking must not stop the SMS to the others
                java.util.logging.Logger.getLogger(getClass().getName()).log(java.util.logging.Level.SEVERE, "Time-change SMS row not saved", ex);
                smsSummary.addNotPrepared(SmsSendSummary.bookingLabel(bs.getBill().getDeptId(), bs.getSerialNo()));
            }
        }
        SmsBatchSender.sendAll(prepared, smsManager::claimQueuedSms, smsManager::sendClaimedSms, smsManager::writeBatchResult, smsSummary);
        smsSummary.reportWithResendHint("SMS to all Patients");
    }

    public String createSmsForChannelBooking(Bill b, String template) {
        if (b == null) {
            return "";
        }
        if (b.getSingleBillSession() == null) {
            return "";
        }
        if (b.getSingleBillSession().getSessionInstance() == null) {
            return "";
        }
        if (b.getSingleBillSession().getSessionInstance().getOriginatingSession() == null) {
            return "";
        }
        SessionInstance si = b.getSingleBillSession().getSessionInstance();
        BillSession bs = b.getSingleBillSession();
        ServiceSession ss = b.getSingleBillSession().getSessionInstance().getOriginatingSession();
        String s;

        String sessionTime = CommonFunctions.getDateFormat(si.getStartingTime(), sessionController.getApplicationPreference().getShortTimeFormat());
        String sessionDate = CommonFunctions.getDateFormat(si.getSessionDate(), sessionController.getApplicationPreference().getLongDateFormat());
        String doc = bs.getStaff().getPerson().getNameWithTitle();
        String patientName = b.getPatient().getPerson().getNameWithTitle();

        int no = b.getSingleBillSession().getSerialNo();

        s = template.replace("{patient_name}", patientName)
                .replace("{doctor}", doc)
                .replace("{appointment_time}", sessionTime)
                .replace("{appointment_date}", sessionDate)
                .replace("{serial_no}", String.valueOf(no))
                .replace("{time}", sessionTime)
                .replace("{date}", sessionDate)
                .replace("{oldTime}", getSessionInstanceOldTimeFormatted())
                .replace("{oldDayMonth}", getSessionInstanceOldDayMonthFormatted())
                .replace("{newTime}", getUpdatedSessionStartTimeFormatted())
                .replace("{newDate}", getUpdatedSessionDateFormatted());

        return s;
    }

    public void removeFee(ItemFee ifr) {
        if (ifr == null) {
            JsfUtil.addErrorMessage("Nothing to remove");
            return;
        }
        if (ifr.getId() == null) {
            // The fee was added while creating a new session and is not saved yet: drop it from the list.
            // Remove by identity: Fee.equals treats two unsaved fees as equal, so remove(ifr) could drop another fee.
            getItemFees().removeIf(f -> f == ifr);
            updateUnsavedSessionTotals();
            JsfUtil.addSuccessMessage("Fee Removed");
            return;
        }
        ifr.setRetired(true);
        ifr.setRetiredAt(new Date());
        ifr.setRetirer(sessionController.getLoggedUser());
        itemFeeFacade.edit(ifr);
        fillFees();
        JsfUtil.addSuccessMessage("Fee Removed");
    }

    /**
     * Recalculates the session totals shown on the Fee Details tab from the
     * fee list in memory. Used while a new session is not saved yet.
     */
    private void updateUnsavedSessionTotals() {
        getCurrent().setTotal(calTot());
        getCurrent().setTotalForForeigner(calFTot());
    }

    public void addNewFee() {
        if (current == null) {
            JsfUtil.addErrorMessage("Select Session ?");
            return;
        }
        if (itemFee == null) {
            JsfUtil.addErrorMessage("Select Item Fee");
            return;
        }
        if (itemFee.getName() == null || itemFee.getName().trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please Fill Fee Name");
            return;
        }
        if (itemFee.getFeeType() == null) {
            JsfUtil.addErrorMessage("Please Fill Fee Type");
            return;
        }
        if (itemFee.getFeeType() == FeeType.OtherInstitution || itemFee.getFeeType() == FeeType.OwnInstitution || itemFee.getFeeType() == FeeType.Referral) {
            if (itemFee.getDepartment() == null) {
                JsfUtil.addErrorMessage("Please Select Department");
                return;
            }
        }
        if (itemFee.getFee() == 0.00) {
            JsfUtil.addErrorMessage("Please Enter Local Fee Value");
            return;
        }
        if (itemFee.getFfee() == 0.00) {
            JsfUtil.addErrorMessage("Please Enter Foreign Fee Value");
            return;
        }
        if (current.getId() == null) {
            // New session, not saved yet: keep the fee in the list. Save stores the session and all its fees together.
            itemFee.setServiceSession(current);
            itemFee.setItem(current);
            getItemFees().add(itemFee);
            itemFee = new ItemFee();
            updateUnsavedSessionTotals();
            JsfUtil.addSuccessMessage("Fee added. It is saved when you save the session.");
            return;
        }
        getItemFee().setCreatedAt(new Date());
        getItemFee().setCreater(sessionController.getLoggedUser());
        itemFeeFacade.create(itemFee);

        getItemFee().setItem(current);
        getItemFee().setServiceSession(current);
        itemFeeFacade.edit(itemFee);

        itemFee = new ItemFee();
        itemFees = null;
        fillFees();
        JsfUtil.addSuccessMessage("New Fee Added");
    }

    public List<DoctorSpeciality> completeDOctorSpeciality(String qry) {
        List<DoctorSpeciality> lst;
        String jpql = "Select d "
                + " from DoctorSpeciality d "
                + " where d.retired=:ret "
                + " and d.name like :na "
                + " order by d.name";
        Map m = new HashMap();
        m.put("na", "%" + qry + "%");
        m.put("ret", false);
        lst = getFacade().findByJpql(jpql, m);
        return lst;
    }

    /**
     * Called when a session is picked in the session list. The list can hold an
     * old copy of the session, so read the stored row first. Then the fee
     * update below never writes old values (for example the maximum number)
     * over newer ones.
     */
    public void selectSession() {
        if (current != null && current.getId() != null) {
            ServiceSession stored = getFacade().findWithoutCache(current.getId());
            if (stored != null) {
                current = stored;
            }
        }
        fillFees();
    }

    public void fillFees() {
        if (current == null || current.getId() == null) {
            // A new session is not saved yet, so it has no stored fees. Keep the fees the user is entering.
            return;
        }
        String jpql;
        Map params = new HashMap();
        jpql = "Select f "
                + " from ItemFee f "
                + " where f.retired=false "
                + " and (f.serviceSession=:ses or f.item=:ses )"
                + " order by f.id";
        params.put("ses", current);
        itemFees = itemFeeFacade.findByJpql(jpql, params);
        additionalItemsAddedForCurrentSession = itemForItemController.findItemsForParent(current);

        double tot = 0.0;
        double totf = 0.0;
        for (ItemFee i : getItemFees()) {
            tot += i.getFee();
            totf += i.getFfee();
        }

        current.setTotal(tot);
        current.setTotalForForeigner(totf);
        current.setTotalFee(tot);
        current.setTotalFfee(totf);

        getFacade().edit(current);

    }

    public ItemFee createStaffFee() {
        ItemFee stf = new ItemFee();
        stf.setName("Doctor Fee");
        stf.setFeeType(FeeType.Staff);
        stf.setFee(0.0);
        stf.setFfee(0.0);
        stf.setInstitution(getCurrent().getInstitution());
        stf.setSpeciality(speciality);
        stf.setStaff(currentStaff);
        stf.setServiceSession(current);
        stf.setItem(current);
        return stf;
    }

    public ItemFee createHospitalFee() {
        ItemFee hos = new ItemFee();
        hos.setName("Hospital Fee");
        hos.setFeeType(FeeType.OwnInstitution);
        hos.setFee(0.0);
        hos.setFfee(0.0);
        hos.setInstitution(getCurrent().getInstitution());
        if (getCurrent().getDepartment() != null) {
            hos.setDepartment(getCurrent().getDepartment());
        } else {
            hos.setDepartment(getSessionController().getDepartment());
        }
        hos.setServiceSession(current);
        hos.setItem(current);
        return hos;
    }

    public ItemFee createAgencyFee() {
        ItemFee agency = new ItemFee();
        agency.setName("Agency Fee");
        agency.setFeeType(FeeType.OtherInstitution);
        agency.setFee(0.0);
        agency.setFfee(0.0);
        agency.setServiceSession(current);
        agency.setItem(current);
        return agency;
    }

    public ItemFee createScanFee() {
        ItemFee scn = new ItemFee();
        scn.setName("Scan Fee");
        scn.setFee(0.0);
        scn.setFfee(0.0);
        scn.setFeeType(FeeType.Service);
        scn.setInstitution(getCurrent().getInstitution());
        scn.setServiceSession(current);
        scn.setItem(current);
        return scn;
    }

    public ItemFee createOnCallFee() {
        ItemFee onc = new ItemFee();
        onc.setName("On-Call Fee");
        onc.setFeeType(FeeType.OwnInstitution);
        onc.setFee(0.0);
        onc.setFfee(0.0);
        onc.setInstitution(getCurrent().getInstitution());
        onc.setServiceSession(current);
        onc.setItem(current);
        return onc;
    }

    private void createFees() {
        getItemFees().add(createStaffFee());
        getItemFees().add(createHospitalFee());
        getItemFees().add(createAgencyFee());
        getItemFees().add(createScanFee());
        getItemFees().add(createOnCallFee());
    }

    public void makeNull() {
        speciality = null;
        current = null;
        currentStaff = null;
        filteredValue = null;
        itemFees = null;
        additionalItemToAdd = null;
        additionalItemToRemove = null;
        additionalItemsAddedForCurrentSession = null;
    }

    public List<Staff> completeStaff(String query) {
        List<Staff> suggestions;
        String sql;
        Map m = new HashMap();
        m.put("name", "%" + query.toUpperCase() + "%");
        m.put("code", "%" + query.toUpperCase() + "%");
        if (getSpeciality() != null) {
            sql = "select p from Staff p where p.retired=false and ((p.person.name) like :name or  (p.code) like :code ) and p.speciality =:sp order by p.person.name";
            m.put("sp", speciality);
        } else {
            sql = "select p from Staff p where p.retired=false and ((p.person.name) like :name or  (p.code) like :code ) order by p.person.name";
        }
        suggestions = getStaffFacade().findByJpql(sql, m);
        return suggestions;
    }

    public List<Staff> getSpecialityStaff() {
        List<Staff> suggestions = new ArrayList<>();
        String jpql;
        Map<String, Object> params = new HashMap<>();
        jpql = "select p "
                + " from Staff p "
                + " where p.retired=false ";

        if (getSpeciality() != null) {
            jpql += " and p.speciality = :sp ";
            params.put("sp", getSpeciality());
        }

        jpql += " order by p.person.name";

        suggestions = getStaffFacade().findByJpql(jpql, params);
        return suggestions;
    }

    public List<Staff> getConsultants() {
        List<Staff> suggestions;
        String sql;

        if (getSpeciality() != null) {
            sql = "select p from Staff p where p.retired=false and p.speciality.id = " + getSpeciality().getId() + " order by p.person.name";
        } else {
            sql = "select p from Staff p where p.retired=false order by p.person.name";
        }
        ////System.out.println(sql);
        suggestions = getStaffFacade().findByJpql(sql);

        return suggestions;
    }

    public List<ServiceSession> completeSession(String query) {
        List<ServiceSession> suggestions;
        String sql;
        if (query == null) {
            suggestions = new ArrayList<>();
        } else {
            if (getCurrentStaff() != null) {
                sql = "select p from ServiceSession p where p.retired=false and (p.name) like :q and p.staff.id = " + getCurrentStaff().getId() + " order by p.name";
                java.util.Map<String, Object> qm = new java.util.HashMap<>();
                qm.put("q", "%" + query.toUpperCase() + "%");
                suggestions = getFacade().findByJpql(sql, qm);
            } else {
                suggestions = new ArrayList<>();
            }

        }
        return suggestions;
    }

    public void removeAdditionalItems() {
        if (current == null) {
            JsfUtil.addErrorMessage("No Session Selected yet");
            return;
        }
        if (additionalItemToRemove == null) {
            JsfUtil.addErrorMessage("No Item Selected to add");
            return;
        }
        if (current.getId() == null) {
            JsfUtil.addErrorMessage("Session Not Yet Saved");
            return;
        }
        if (getAdditionalItemsAddedForCurrentSession() == null || getAdditionalItemsAddedForCurrentSession().isEmpty()) {
            JsfUtil.addErrorMessage("No Items List");
            return;
        }
        additionalItemToRemove.setRetired(true);
        additionalItemToRemove.setRetiredAt(new Date());
        additionalItemToRemove.setRetirer(sessionController.getLoggedUser());
        itemForItemFacade.edit(additionalItemToRemove);
        getAdditionalItemsAddedForCurrentSession().remove(additionalItemToRemove);
        additionalItemToRemove = null;
        JsfUtil.addSuccessMessage("Removed");
    }

    public void addAdditionalItems() {
        if (current == null) {
            JsfUtil.addErrorMessage("No Session Selected yet");
            return;
        }
        if (current.getId() == null) {
            JsfUtil.addErrorMessage("Please save the session and add the additional items");
            return;
            // saveSelected();
        }
        if (additionalItemToAdd == null) {
            JsfUtil.addErrorMessage("No Item Selected to add");
            return;
        }
        if (getAdditionalItemsAddedForCurrentSession() == null) {
            JsfUtil.addErrorMessage("No Items List");
            return;
        }
        ItemForItem aii = itemForItemController.findItemForItem(current, additionalItemToAdd);
        if (aii != null) {
            JsfUtil.addErrorMessage("Item is already added");
            return;
        } else {
            aii = itemForItemController.addItemForItem(current, additionalItemToAdd);
        }
        if (aii == null) {
            JsfUtil.addErrorMessage("Error in adding");
            return;
        }
        getAdditionalItemsAddedForCurrentSession().add(aii);
        additionalItemToAdd = null;
        JsfUtil.addSuccessMessage("Added");
    }

    public List<SessionNumberGenerator> getLstSessionNumberGenerator() {
        return lstSessionNumberGenerator;
    }

    public void setLstSessionNumberGenerator(List<SessionNumberGenerator> lstSessionNumberGenerator) {
        this.lstSessionNumberGenerator = lstSessionNumberGenerator;
    }

    public ChannelScheduleController() {
    }

    public int getTabIndex() {
        return tabIndex;
    }

    public void setTabIndex(int tabIndex) {
        this.tabIndex = tabIndex;
    }

    public Speciality getSpeciality() {
        return speciality;
    }

    public void setSpeciality(Speciality speciality) {
        this.speciality = speciality;
    }

    public StaffFacade getStaffFacade() {
        return staffFacade;
    }

    public void setStaffFacade(StaffFacade staffFacade) {
        this.staffFacade = staffFacade;
    }

    @EJB
    private DepartmentFacade departmentFacade;

    public List<Department> getInstitutionDepatrments() {
        List<Department> d;
        if (getCurrent().getInstitution() == null) {
            return new ArrayList<>();
        } else {
            String sql = "Select d From Department d where d.retired=false and d.institution.id=" + getCurrent().getInstitution().getId();
            d = departmentFacade.findByJpql(sql);
        }

        return d;
    }

    public ServiceSession getCurrent() {
        if (current == null) {
            current = new ServiceSession();
            current.setInstitution(sessionController.getInstitution());
            current.setDepartment(sessionController.getDepartment());
            current.setAcceptOnlineBookings(true);
//            createFees();
        }
        return current;
    }

    public SessionNumberGeneratorFacade getSessionNumberGeneratorFacade() {
        return sessionNumberGeneratorFacade;
    }

    public void setSessionNumberGeneratorFacade(SessionNumberGeneratorFacade sessionNumberGeneratorFacade) {
        this.sessionNumberGeneratorFacade = sessionNumberGeneratorFacade;
    }

    public void setCurrent(ServiceSession current) {
        this.current = current;
    }

    public List<ServiceSession> getItems() {
        List<ServiceSession> items;
        String sql;
        HashMap hm = new HashMap();
        sql = "Select s From ServiceSession s "
                + " where s.retired=false "
                + " and type(s)=:class "
                + " and s.staff=:stf "
                + " and s.originatingSession is null "
                + " order by s.sessionWeekday,s.startingTime ";
        hm.put("stf", currentStaff);
        hm.put("class", ServiceSession.class);
        items = getFacade().findByJpql(sql, hm);

        return items;
    }

    public void fillRetiredServiceSessions() {
        System.out.println("fillRetiredServiceSessions");
        String sql;
        HashMap hm = new HashMap();
        sql = "Select s From ServiceSession s "
                + " where s.retired=:ret "
                + " and type(s)=:class "
                + " and s.staff=:stf "
                + " and s.originatingSession is null "
                + " order by s.sessionWeekday,s.startingTime ";
        hm.put("ret", true);
        hm.put("stf", currentStaff);
        hm.put("class", ServiceSession.class);
        retiredItems = getFacade().findByJpql(sql, hm);
    }

    public void unretireCurrentServiceSession() {
        if (current == null) {
            JsfUtil.addErrorMessage("No Current Service Session");
            return;
        }
        if (current.isRetired() == false) {
            JsfUtil.addErrorMessage("THis is NOT a retired Service Session");
            return;
        }
        current.setRetired(false);
        getFacade().edit(current);
    }

    public List<ItemFee> fetchStaffServiceSessions() {
        String sql;
        HashMap m = new HashMap();
        sql = "Select i From ItemFee i join i.serviceSession s "
                + " where s.retired=false "
                + " and type(s)=:class "
                + " and s.originatingSession is null ";
        if (currentStaff != null) {
            sql += " and s.staff=:stf ";
            m.put("stf", currentStaff);
        }
        sql += " order by s.staff.person.name,s.sessionWeekday,s.startingTime ";

        m.put("class", ServiceSession.class);

        return itemFeeFacade.findByJpql(sql, m);
    }

    public void prepareAdd() {
        current = null;
        additionalItemToAdd = null;
        additionalItemToRemove = null;
        additionalItemsAddedForCurrentSession = null;
        itemFees = null;
        createFees();
    }

    public void assignOlddateAndOldTimFromCurrentSessionInstance() {
        if (currentSessionInstance == null) {
            return;
        }
        // The list can hold an old copy of the instance. Read the stored row, so a save never
        // writes old values (for example the maximum number) over newer ones.
        if (currentSessionInstance.getId() != null) {
            SessionInstance stored = sessionInstanceFacade.findWithoutCache(currentSessionInstance.getId());
            if (stored != null) {
                currentSessionInstance = stored;
            }
        }
        setSessionInstanceOldTime(currentSessionInstance.getStartingTime());
        setSessionInstanceOldDayMonth(currentSessionInstance.getSessionDate());
    }

    public void saveNewSessioninstance() {
        if (currentSessionInstance == null) {
            JsfUtil.addErrorMessage("Select a session instance first");
            return;
        }
        if (currentSessionInstance.getMaxNo() < 0) {
            JsfUtil.addErrorMessage("Max Number cannot be negative");
            return;
        }
        if (currentSessionInstance.getStartingTime() != null && currentSessionInstance.getEndingTime() != null
                && !currentSessionInstance.getEndingTime().after(currentSessionInstance.getStartingTime())) {
            JsfUtil.addErrorMessage("Starting Time and Endtime are the same or Endtime is before Starting Time");
            return;
        }
        // The time and date before this edit come from the stored row, so they are right even when the
        // page was opened from the booking screen and no old values were noted.
        Date oldTime = sessionInstanceOldTime;
        Date oldDate = sessionInstanceOldDayMonth;
        if (currentSessionInstance.getId() != null) {
            SessionInstance stored = sessionInstanceFacade.findWithoutCache(currentSessionInstance.getId());
            if (stored != null) {
                oldTime = stored.getStartingTime();
                oldDate = stored.getSessionDate();
            }
        }
        if (current != null) {
            currentSessionInstance.setOriginatingSession(current);
        }
        currentSessionInstance.setEditedAt(new Date());
        currentSessionInstance.setEditer(sessionController.getLoggedUser());
        // The service sets the session time and saves the instance and the time of its bookings in one transaction.
        if (currentSessionInstance.getId() == null) {
            currentSessionInstance.setCreatedAt(new Date());
            currentSessionInstance.setCreater(sessionController.getLoggedUser());
        }
        try {
            sessionInstanceTimeService.saveSessionAndSyncBookingTimes(currentSessionInstance);
        } catch (com.divudi.service.channel.SessionInstanceTimeException e) {
            JsfUtil.addErrorMessage(e.getMessage());
            return;
        } catch (RuntimeException e) {
            JsfUtil.addErrorMessage("The session time could not be saved. Please try again.");
            return;
        }
        updatedSessionInstance = currentSessionInstance;
        DateFormat df = new SimpleDateFormat("yyyy-MM-dd");
        DateFormat tf = new SimpleDateFormat("HH:mm");
        sessionInstanceOldTimeFormatted = oldTime == null ? "" : tf.format(oldTime);
        updatedSessionStartTimeFormatted = updatedSessionInstance.getStartingTime() == null ? "" : tf.format(updatedSessionInstance.getStartingTime());
        sessionInstanceOldDayMonthFormatted = oldDate == null ? "" : df.format(oldDate);
        updatedSessionDateFormatted = updatedSessionInstance.getSessionDate() == null ? "" : df.format(updatedSessionInstance.getSessionDate());

        // Compare the text values. The earlier "!=" compared object references, so it was always true and
        // every save sent the time-change SMS to all booked patients, even when only the maximum number changed.
        boolean timeOrDateChanged = !sessionInstanceOldTimeFormatted.equals(updatedSessionStartTimeFormatted)
                || !sessionInstanceOldDayMonthFormatted.equals(updatedSessionDateFormatted);
        fillSessionInstance();
        JsfUtil.addSuccessMessage("Saved successfully");
        if (timeOrDateChanged) {
            try {
                sendSmsOnChannelAppointmentTimeChange();
            } catch (RuntimeException e) {
                JsfUtil.addErrorMessage("The session instance is saved, but the SMS to the patients failed.");
            }
        }
        sessionInstanceOldTime = updatedSessionInstance.getStartingTime();
        sessionInstanceOldDayMonth = updatedSessionInstance.getSessionDate();
    }

    public void prepareAddFeeChange() {
        prepareAdd();
        createChangeFees();
    }

    public ServiceSessionFacade getFacade() {
        return facade;
    }

    public void setFacade(ServiceSessionFacade facade) {
        this.facade = facade;
    }

    public void delete() {

        if (checkError(current)) {
            JsfUtil.addErrorMessage("you can't Remove This Shedule.Because This Shedule has Channeling Bills");
            return;
        }

        if (current != null) {
            current.setRetired(true);
            current.setRetiredAt(new Date());
            current.setRetirer(getSessionController().getLoggedUser());
            getFacade().edit(current);
            if (checkSessionNumberGenerater(current)) {
                current.getSessionNumberGenerator().setRetired(true);
                current.getSessionNumberGenerator().setRetiredAt(new Date());
                current.getSessionNumberGenerator().setRetirer(getSessionController().getLoggedUser());
                sessionNumberGeneratorFacade.edit(current.getSessionNumberGenerator());
            }
            JsfUtil.addSuccessMessage("Deleted Successfully");
        } else {
            JsfUtil.addErrorMessage("Nothing to Delete");
        }

        getItems();
        current = null;
        getCurrent();
    }

    private boolean checkError() {
        if (configOptionApplicationController.getBooleanValueByKey("The Session Category is mandatory in Channel Schedule Management")) {
            if (current.getCategory() == null) {
                JsfUtil.addErrorMessage("Please add the Session Category");
                return true;
            }
        }
        if (current.getStartingTime() == null) {
            JsfUtil.addErrorMessage("Starting time Must be Filled");
            return true;
        }
        if (current.getName() == null || current.getName().trim().equals("")) {
            JsfUtil.addErrorMessage("Please Select Session Name");
            return true;
        }

        if (current.getSessionWeekday() == null && getCurrent().getSessionDate() == null) {
            JsfUtil.addErrorMessage("Set Weekday or Date");
            return true;
        }

        if (speciality == null) {
            JsfUtil.addErrorMessage("Plaese Select Specility");
            return true;
        }

        if (currentStaff == null) {
            JsfUtil.addErrorMessage("Plaese Select Doctor");
            return true;
        }

        // Only Consultants are channelled. The channelling API publishes its
        // doctor list from Consultant records only, while the session feeds
        // resolve staff as Doctor (Consultant extends Doctor). A schedule
        // created for any other staff type is therefore published with a
        // doctor number that never appears in the doctor list, so booking
        // agents receive bookable sessions they cannot map. Block it at
        // creation. Existing schedules stay editable on purpose, so the
        // sessions already in this state can still be corrected or retired.
        if (current.getId() == null && !(currentStaff instanceof Consultant)) {
            JsfUtil.addErrorMessage("Channel sessions can be created only for Consultants. "
                    + "Please correct the staff record to a Consultant before adding a schedule.");
            return true;
        }

        return false;
    }

    private boolean checkError(ServiceSession ss) {
        String sql;
        Map m = new HashMap();
        sql = " select bs.serviceSession from BillSession bs where "
                + " bs.retired=false "
                + " and bs.sessionDate>:td "
                + " and bs.serviceSession.originatingSession=:ss ";
        m.put("ss", ss);
        m.put("td", new Date());
        List<ServiceSession> sss = getFacade().findByJpql(sql, m, TemporalType.TIMESTAMP);
//        double d=getFacade().findAggregateLong(sql, m, TemporalType.TIMESTAMP);
        return sss.size() > 0;
    }

    public boolean checkSessionNumberGenerater(ServiceSession ss) {
        String sql;
        Map m = new HashMap();
        sql = "Select s From ServiceSession s "
                + " where s.retired=false "
                + " and type(s)=:class "
                + " and s.sessionNumberGenerator=:sg"
                + " and s!=:ss "
                + " and s.originatingSession is null "
                + " order by s.sessionWeekday,s.startingTime ";
        m.put("sg", ss.getSessionNumberGenerator());
        m.put("ss", ss);
        m.put("class", ServiceSession.class);
        List<ServiceSession> sss = getFacade().findByJpql(sql, m, TemporalType.TIMESTAMP);
        sss = getFacade().findByJpql(sql, m, TemporalType.TIMESTAMP);
        return sss.isEmpty();
    }

    public SessionNumberGenerator saveSessionNumber() {
        SessionNumberGenerator sessionNumberGenerator = new SessionNumberGenerator();
        sessionNumberGenerator.setSpeciality(speciality);
        sessionNumberGenerator.setStaff(currentStaff);
        sessionNumberGenerator.setName(currentStaff.getPerson().getName() + " " + current.getName());
        sessionNumberGeneratorFacade.create(sessionNumberGenerator);
        return sessionNumberGenerator;
    }

    public void resetSessionNumbers() {

        String sql;
        sql = " SELECT sg FROM ServiceSession sg WHERE sg.retired=false";
        List<ServiceSession> list = facade.findByJpql(sql);

        for (ServiceSession sng : list) {
            if (sng.getSessionNumberGenerator() != null) {
                continue;
            }
            SessionNumberGenerator sessionNumberGenerator = new SessionNumberGenerator();
            sessionNumberGenerator.setSpeciality(sng.getStaff().getSpeciality());
            sessionNumberGenerator.setStaff(sng.getStaff());
            sessionNumberGenerator.setName(sng.getStaff().getPerson().getName() + " " + sng.getName());
            sessionNumberGeneratorFacade.create(sessionNumberGenerator);

            sng.setSessionNumberGenerator(sessionNumberGenerator);
            facade.edit(sng);
        }

    }

    private void saveFees(ServiceSession serviceSession) {
        if (getItemFees() == null) {
            return;
        }

        for (ItemFee i : getItemFees()) {
            i.setServiceSession(serviceSession);
            i.setItem(serviceSession);
            if (i.getInstitution() == null) {
                i.setInstitution(serviceSession.getInstitution());
            }
            if (i.getId() == null) {
                i.setCreatedAt(new Date());
                i.setCreater(sessionController.getLoggedUser());
                itemFeeFacade.create(i);
            } else {
                itemFeeFacade.edit(i);
            }

        }
    }

    public void saveSelected() {
        //System.out.println("session name"+current.getName());
        if (checkError()) {
            return;

        }

        if (getCurrent().getSessionNumberGenerator() == null) {
            SessionNumberGenerator ss = saveSessionNumber();
            current.setSessionNumberGenerator(ss);
        }

        if (current.getEndingTime() == null) {
            JsfUtil.addErrorMessage("Can't save session without session endtime !");
            return;
        }

        if (current.getDepartment() == null) {
            JsfUtil.addErrorMessage("Can't save session without a department !");
            return;
        }

        if (current.getSessionStartingNumber() != null) {
            if (!current.getSessionStartingNumber().trim().equals("")) {
                int[] resnumbers = Arrays.stream(current.getReserveNumbers().split(","))
                        .filter(s -> !s.isEmpty())
                        .mapToInt(Integer::parseInt)
                        .toArray();
                if (resnumbers.length != 0) {
                    int sessStartnumber = Integer.valueOf(current.getSessionStartingNumber());
                    boolean allLower = IntStream.of(resnumbers).allMatch(n -> n < sessStartnumber);
                    if (allLower) {
                        JsfUtil.addErrorMessage("All reserveNumbers are lower than session starting number");
                        return;
                    }
                }

            }
        }

        getCurrent().setStaff(currentStaff);
        Boolean previousAcceptOnlineBookings = null;
        if (getCurrent().getId() != null && getCurrent().getId() > 0) {
            if (current.getEndingTime().equals(current.getStartingTime()) || current.getEndingTime().before(current.getStartingTime())) {
                JsfUtil.addErrorMessage("Starting Time and Endtime are the same or Endtime is before Starting Time");
                return;
            }
            previousAcceptOnlineBookings = fetchStoredAcceptOnlineBookings(getCurrent());
            getFacade().edit(getCurrent());
            channelScheduleController.channelSheduleForAllDoctor(getCurrent().getStaff());
            JsfUtil.addSuccessMessage("Updated Successfully.");
        } else {
            getCurrent().setCreatedAt(new Date());
            getCurrent().setCreater(getSessionController().getLoggedUser());
            if (current.getEndingTime().equals(current.getStartingTime()) || current.getEndingTime().before(current.getStartingTime())) {
                JsfUtil.addErrorMessage("Starting Time and Endtime are the same or Endtime is before Starting Time");
                return;
            }
            getFacade().create(getCurrent());
            channelScheduleController.channelSheduleForAllDoctor(getCurrent().getStaff());
            JsfUtil.addSuccessMessage("Saved Successfully");
        }

        // Copy the values to the upcoming session instances first, so a problem in the fee save
        // cannot leave the instances (the sessions that booking uses) on the old values.
        int updatedInstances = updateCreatedServicesesions(getCurrent(), previousAcceptOnlineBookings);
        saveFees(getCurrent());
        getCurrent().setTotal(calTot());
        getCurrent().setTotalForForeigner(calFTot());
        facade.edit(getCurrent());
        if (updatedInstances > 0) {
            JsfUtil.addSuccessMessage("Max Number " + getCurrent().getMaxNo() + " and the other session values are applied to "
                    + updatedInstances + " upcoming session instance(s).");
        }
        // The instance list and the picked instance of the Session Management page can hold old copies.
        currentSessionInstance = null;
        fillSessionInstance();
        getItems();
    }

    /**
     * Reads the Accept Online Bookings value stored in the database for a
     * schedule, bypassing the cache. Call it before the schedule is saved.
     * Returns null when the value cannot be read.
     */
    public Boolean fetchStoredAcceptOnlineBookings(ServiceSession ss) {
        if (ss == null || ss.getId() == null) {
            return null;
        }
        String jpql = "select s.acceptOnlineBookings from ServiceSession s where s.id=:id";
        Map<String, Object> m = new HashMap<>();
        m.put("id", ss.getId());
        List<?> l = getFacade().findLightsByJpqlWithoutCache(jpql, m, TemporalType.TIMESTAMP);
        if (l == null || l.isEmpty() || !(l.get(0) instanceof Boolean)) {
            return null;
        }
        return (Boolean) l.get(0);
    }

    public void updateCreatedServicesesions(ServiceSession ss) {
        updateCreatedServicesesions(ss, null);
    }

    /**
     * Copies the schedule values to its future sessions. The Accept Online
     * Bookings flag is copied only when the schedule value changed in this
     * save (previousAcceptOnlineBookings differs from the new value). Turning
     * it on skips sessions that are started, completed, cancelled or on
     * doctor holiday. Turning it off closes all of them. A null previous
     * value means no known change, so the sessions keep their own flag.
     */
    public int updateCreatedServicesesions(ServiceSession ss, Boolean previousAcceptOnlineBookings) {
        int updated = 0;
        boolean flagChanged = previousAcceptOnlineBookings != null
                && previousAcceptOnlineBookings != ss.isAcceptOnlineBookings();
        for (SessionInstance i : fetchCreatedSessionsInstances(ss)) {
            i.setName(ss.getName());
            i.setInstitution(ss.getInstitution());
            i.setDepartment(ss.getDepartment());
            i.setStartingTime(ss.getStartingTime());
            i.setEndingTime(ss.getEndingTime());
            i.setMaxNo(ss.getMaxNo());
            i.setDuration(ss.getDuration());
            i.setRoomNo(ss.getRoomNo());
            i.setAfterSession(ss.getAfterSession());
            i.setDisplayCount(ss.getDisplayCount());
            i.setDisplayPercent(ss.getDisplayPercent());
            i.setRefundable(ss.isRefundable());
            if (flagChanged) {
                if (!ss.isAcceptOnlineBookings()) {
                    i.setAcceptOnlineBookings(false);
                } else if (!i.isStarted() && !i.isCompleted() && !i.isCancelled() && !i.isDoctorHoliday()) {
                    i.setAcceptOnlineBookings(true);
                }
            }
            i.setCreditNumbers(ss.getCreditNumbers());
            i.setCashNumbers(ss.getCashNumbers());
            i.setAgencyNumbers(ss.getAgencyNumbers());
            i.setReserveNumbers(ss.getReserveNumbers());
            i.setReserveName(ss.getReserveName());
            i.setMaxTableRows(ss.getMaxTableRows());
            i.setSessionWeekday(ss.getSessionWeekday());
            if (i.getId() == null) {
                sessionInstanceFacade.create(i);
            } else {
                sessionInstanceFacade.edit(i);
            }
            updated++;
        }
        return updated;
    }

    public List<ServiceSession> fetchCreatedServiceSessions(ServiceSession ss) {
        List<ServiceSession> items;
        String sql;
        HashMap m = new HashMap();
        sql = "Select s From ServiceSession s "
                + " where s.retired=false "
                + " and type(s)=:class "
                + " and s.originatingSession=:ss"
                + " and s.sessionDate>=:sd "
                + " order by s.sessionWeekday,s.startingTime ";
        m.put("ss", ss);
        m.put("class", ServiceSession.class);
        m.put("sd", CommonFunctions.getStartOfDay());
        items = getFacade().findByJpql(sql, m);
        return items;
    }

    public void fillSessionInstance() {
        sessionInstances = fetchCreatedSessionsInstances(current);
    }

    // session_instance_managment load sessionInstances and fees for service session
    public void handleSessionSelectionSessionManagement() {
        currentSessionInstance = null;
        selectSession();
        fillSessionInstance();
    }

    public List<SessionInstance> fetchCreatedSessionsInstances(ServiceSession ss) {
        List<SessionInstance> items;
        String sql;
        HashMap m = new HashMap();
        sql = "Select s From SessionInstance s "
                + " where s.retired=false "
                + " and s.originatingSession=:ss"
                + " and s.sessionDate>=:sd "
                + " order by s.sessionWeekday,s.startingTime ";
        m.put("ss", ss);
        m.put("sd", CommonFunctions.getStartOfDay());
        items = sessionInstanceFacade.findByJpqlWithoutCache(sql, m);
        SessionInstance s = new SessionInstance();
        return items;
    }

    public void createOnCallFeeOldSession() {
        String sql;
        Map m = new HashMap();
        sql = "Select DISTINCT(f.serviceSession) from ItemFee f "
                + " where f.retired=false "
                + " and f.serviceSession is not null ";
        List<ServiceSession> serviceSessionsAll = serviceSessionFacade.findByJpql(sql);
        sql = "Select DISTINCT(f.serviceSession) from ItemFee f "
                + " where f.retired=false "
                + " and f.serviceSession is not null "
                + " and f.feeType=:fType "
                + " and f.name=:name "
                + " order by f.id";
        m.put("name", "On-Call Fee");
        m.put("fType", FeeType.OwnInstitution);
        List<ServiceSession> serviceSessions = serviceSessionFacade.findByJpql(sql, m);
        serviceSessionsAll.removeAll(serviceSessions);
        for (ServiceSession ss : serviceSessionsAll) {
            ItemFee onc = new ItemFee();
            onc.setName("On-Call Fee");
            onc.setFeeType(FeeType.OwnInstitution);
            onc.setFee(0.0);
            onc.setFfee(0.0);
            onc.setInstitution(ss.getInstitution());
            onc.setServiceSession(ss);
            onc.setItem(ss);
            itemFeeFacade.create(onc);
        }

    }

    public void fillStaff() {
        ////// // System.out.println("fill staff");
        String jpql;
        Map m = new HashMap();
        m.put("ins", getItemFee().getSpeciality());
        jpql = "select d from Staff d where d.retired=false and d.speciality=:ins order by d.person.name";
        ////// // System.out.println("m = " + m);
        ////// // System.out.println("jpql = " + jpql);
        staffs = staffFacade.findByJpql(jpql, m);
    }

    public void fillDepartments() {
        ////// // System.out.println("fill dept");
        String jpql;
        Map m = new HashMap();
        m.put("ins", getItemFee().getInstitution());
        jpql = "select d from Department d where d.retired=false and d.institution=:ins order by d.name";
        ////// // System.out.println("m = " + m);
        ////// // System.out.println("jpql = " + jpql);
        departments = departmentFacade.findByJpql(jpql, m);
    }

    private double calTot() {
        double tot = 0.0;
        for (ItemFee i : getItemFees()) {
            tot += i.getFee();
        }
        return tot;
    }

    private double calFTot() {
        double tot = 0.0;
        for (ItemFee i : getItemFees()) {
            tot += i.getFfee();
        }
        return tot;
    }

    public void createChangeFees() {
        feeChanges = new ArrayList<>();
        for (ItemFee f : itemFees) {
            FeeChange fc = new FeeChange();
            fc.setFee(f);
            fc.getFee().setStaff(null);
            fc.getFee().setSpeciality(null);
            fc.getFee().setServiceSession(null);
            fc.getFee().setItem(null);
            fc.setFeeChangeType(FeeChangeType.Channel);
            fc.setDone(false);
            feeChanges.add(fc);
        }
    }

    public void saveFeeChanges() {
        Date nowDate = CommonFunctions.getEndOfDay(new Date());
        if (nowDate.before(effectiveDate)) {
            JsfUtil.addErrorMessage("Please Select Future Date");
            return;
        }
        if (feeChangeStaff) {
            if (speciality == null) {
                JsfUtil.addErrorMessage("Please Select Specility");
                return;
            }
            if (currentStaff == null) {
                JsfUtil.addErrorMessage("Please Select Staff");
                return;
            }
            for (FeeChange fc : feeChanges) {
                fc.getFee().setStaff(currentStaff);
                fc.getFee().setSpeciality(speciality);
            }
        }
        String sql;
        Map m = new HashMap();
        sql = " select fc from FeeChange fc where "
                + " fc.retired=false "
                + " and fc.validFrom=:ed ";
        if (feeChangeStaff) {
            sql += " and fc.fee.staff=:s "
                    + " and fc.fee.speciality=:sp ";
            m.put("s", currentStaff);
            m.put("sp", speciality);
        }
        m.put("ed", effectiveDate);
        List<FeeChange> changes = getFeeChangeFacade().findByJpql(sql, m, TemporalType.DATE);
        for (FeeChange fc : feeChanges) {
            if ((fc.getFee().getFee() == 0) && (fc.getFee().getFfee() == 0)) {
                continue;
            }
            fc.setValidFrom(effectiveDate);
            if (changes.size() > 0) {
                for (FeeChange c : changes) {
                    if ((fc.getFee().getFeeType() == c.getFee().getFeeType())
                            && java.util.Objects.equals(fc.getFee().getName(), c.getFee().getName())
                            && java.util.Objects.equals(fc.getFee().getStaff(), c.getFee().getStaff())
                            && java.util.Objects.equals(fc.getFee().getSpeciality(), c.getFee().getSpeciality())
                            && (fc.getValidFrom().getTime() == c.getValidFrom().getTime())) {
                        JsfUtil.addErrorMessage("This Fee Already Add - " + c.getFee().getName() + " , " + c.getFee().getFeeType() + " , " + c.getValidFrom());
                    } else {
                        if ((fc.getFee().getFee() != 0 || fc.getFee().getFfee() != 0) && (fc.getFee().getFee() != c.getFee().getFee() || fc.getFee().getFfee() != fc.getFee().getFfee())) {
                            fc.setValidFrom(effectiveDate);
                            fc.setCreatedAt(new Date());
                            fc.setCreater(getSessionController().getLoggedUser());
                            getFeeFacade().create(fc.getFee());
                            getFeeChangeFacade().create(fc);
                            JsfUtil.addSuccessMessage("Fee Change Added - " + c.getFee().getName() + " , " + c.getFee().getFeeType() + " , " + c.getValidFrom());
                        } else {
                            JsfUtil.addErrorMessage("Already Added");
                        }

                    }

                }
            } else {
                if (fc.getFee().getFee() != 0 || fc.getFee().getFfee() != 0) {
                    fc.setValidFrom(effectiveDate);
                    fc.setCreatedAt(new Date());
                    fc.setCreater(getSessionController().getLoggedUser());
                    getFeeFacade().create(fc.getFee());
                    getFeeChangeFacade().create(fc);
                    JsfUtil.addSuccessMessage("Fee Change Added - " + fc.getFee().getName() + " , " + fc.getFee().getFeeType() + " , " + fc.getValidFrom());
                } else {
                    JsfUtil.addErrorMessage("Fees Zero");
                }
            }

        }
        prepareAdd();

    }

    public void createFeeChangeTable() {
        String sql;
        Map m = new HashMap();
        sql = " select fc from FeeChange fc where "
                + " fc.retired=false "
                + " and fc.validFrom>:ed ";
        m.put("ed", effectiveDate);
        feeChangesList = getFeeChangeFacade().findByJpql(sql, m, TemporalType.TIMESTAMP);
    }

    public void removeAddFee(FeeChange fc) {
        fc.setRetired(true);
        fc.setRetiredAt(new Date());
        fc.setRetirer(getSessionController().getLoggedUser());
        getFeeChangeFacade().edit(fc);
        JsfUtil.addSuccessMessage("Removed");
    }

    public void feeChangeListner() {
        if (!feeChangeStaff) {
            speciality = null;
            currentStaff = null;
        }
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {

        this.sessionController = sessionController;
    }

    public FeeFacade getFeeFacade() {
        return feeFacade;
    }

    public void setFeeFacade(FeeFacade feeFacade) {
        this.feeFacade = feeFacade;
    }

    public Staff getCurrentStaff() {
        return currentStaff;
    }

    public void setCurrentStaff(Staff currentStaff) {
        this.currentStaff = currentStaff;
    }

    public List<ServiceSession> getAllSession() {
        String sql = "Select s From ServiceSession s where s.retired=false order by s.staff.speciality.name,s.staff.person.name,s.sessionWeekday,s.startingTime ";
        List<ServiceSession> tmp = getFacade().findByJpql(sql);

        return tmp;
    }

    public List<ServiceSession> getFilteredValue() {
        return filteredValue;
    }

    public void setFilteredValue(List<ServiceSession> filteredValue) {
        this.filteredValue = filteredValue;
    }

    public Date getEffectiveDate() {
        if (effectiveDate == null) {
            effectiveDate = CommonFunctions.getEndOfDay(new Date());
        } else {
            effectiveDate = CommonFunctions.getEndOfDay(effectiveDate);
        }
        return effectiveDate;
    }

    public void setEffectiveDate(Date effectiveDate) {
        this.effectiveDate = effectiveDate;
    }

    public List<FeeChange> getFeeChanges() {
        if (feeChanges == null) {
            feeChanges = new ArrayList<>();
        }
        return feeChanges;
    }

    public void setFeeChanges(List<FeeChange> feeChanges) {
        this.feeChanges = feeChanges;
    }

    public FeeChangeFacade getFeeChangeFacade() {
        return feeChangeFacade;
    }

    public void setFeeChangeFacade(FeeChangeFacade feeChangeFacade) {
        this.feeChangeFacade = feeChangeFacade;
    }

    public List<FeeChange> getFeeChangesList() {
        return feeChangesList;
    }

    public void setFeeChangesList(List<FeeChange> feeChangesList) {
        this.feeChangesList = feeChangesList;
    }

    public boolean isFeeChangeStaff() {
        return feeChangeStaff;
    }

    public void setFeeChangeStaff(boolean feeChangeStaff) {
        this.feeChangeStaff = feeChangeStaff;
    }

    public Item getAdditionalItemToAdd() {
        return additionalItemToAdd;
    }

    public void setAdditionalItemToAdd(Item additionalItemToAdd) {
        this.additionalItemToAdd = additionalItemToAdd;
    }

    public List<ItemForItem> getAdditionalItemsAddedForCurrentSession() {
        if (additionalItemsAddedForCurrentSession == null) {
            additionalItemsAddedForCurrentSession = new ArrayList<>();
        }
        return additionalItemsAddedForCurrentSession;
    }

    public void setAdditionalItemsAddedForCurrentSession(List<ItemForItem> additionalItemsAddedForCurrentSession) {
        this.additionalItemsAddedForCurrentSession = additionalItemsAddedForCurrentSession;
    }

    public ItemForItem getAdditionalItemToRemove() {
        return additionalItemToRemove;
    }

    public void setAdditionalItemToRemove(ItemForItem additionalItemToRemove) {
        this.additionalItemToRemove = additionalItemToRemove;
    }

    public List<SessionInstance> getSessionInstances() {
        return sessionInstances;
    }

    public void setSessionInstances(List<SessionInstance> sessionInstances) {
        this.sessionInstances = sessionInstances;
    }

    public SessionInstance getCurrentSessionInstance() {
        return currentSessionInstance;
    }

    public void setCurrentSessionInstance(SessionInstance currentSessionInstance) {
        this.currentSessionInstance = currentSessionInstance;
    }

    public List<Staff> getListConsultant() {
        return listConsultant;
    }

    public void setListConsultant(List<Staff> listConsultant) {
        this.listConsultant = listConsultant;
    }

    public ScheduleModel getEventModel() {
        return eventModel;
    }

    public void setEventModel(ScheduleModel eventModel) {
        this.eventModel = eventModel;
    }

    public Date getSessionStartingDate() {
        if (sessionStartingDate == null) {
            sessionStartingDate = new Date();
        }
        return sessionStartingDate;
    }

    public void setSessionStartingDate(Date sessionStartingDate) {
        this.sessionStartingDate = sessionStartingDate;
    }

    public ServiceSessionFacade getServiceSessionFacade() {
        return serviceSessionFacade;
    }

    public void setServiceSessionFacade(ServiceSessionFacade serviceSessionFacade) {
        this.serviceSessionFacade = serviceSessionFacade;
    }

    public DoctorSpecialityFacade getDoctorSpecialityFacade() {
        return doctorSpecialityFacade;
    }

    public void setDoctorSpecialityFacade(DoctorSpecialityFacade doctorSpecialityFacade) {
        this.doctorSpecialityFacade = doctorSpecialityFacade;
    }

    public SessionInstanceFacade getSessionInstanceFacade() {
        return sessionInstanceFacade;
    }

    public void setSessionInstanceFacade(SessionInstanceFacade sessionInstanceFacade) {
        this.sessionInstanceFacade = sessionInstanceFacade;
    }

    public BillSessionFacade getBillSessionFacade() {
        return billSessionFacade;
    }

    public void setBillSessionFacade(BillSessionFacade billSessionFacade) {
        this.billSessionFacade = billSessionFacade;
    }

    public SmsFacade getSmsFacade() {
        return smsFacade;
    }

    public void setSmsFacade(SmsFacade smsFacade) {
        this.smsFacade = smsFacade;
    }

    public SmsManagerEjb getSmsManager() {
        return smsManager;
    }

    public void setSmsManager(SmsManagerEjb smsManager) {
        this.smsManager = smsManager;
    }

    public ChannelBean getChannelBean() {
        return channelBean;
    }

    public void setChannelBean(ChannelBean channelBean) {
        this.channelBean = channelBean;
    }

    public ItemForItemController getItemForItemController() {
        return itemForItemController;
    }

    public void setItemForItemController(ItemForItemController itemForItemController) {
        this.itemForItemController = itemForItemController;
    }

    public SessionInstanceController getSessionInstanceController() {
        return sessionInstanceController;
    }

    public void setSessionInstanceController(SessionInstanceController sessionInstanceController) {
        this.sessionInstanceController = sessionInstanceController;
    }

    public BookingController getBookingController() {
        return bookingController;
    }

    public void setBookingController(BookingController bookingController) {
        this.bookingController = bookingController;
    }

    public ConfigOptionApplicationController getConfigOptionApplicationController() {
        return configOptionApplicationController;
    }

    public void setConfigOptionApplicationController(ConfigOptionApplicationController configOptionApplicationController) {
        this.configOptionApplicationController = configOptionApplicationController;
    }

    public ItemController getItemController() {
        return itemController;
    }

    public void setItemController(ItemController itemController) {
        this.itemController = itemController;
    }

    public DoctorSpecialityController getDoctorSpecialityController() {
        return doctorSpecialityController;
    }

    public void setDoctorSpecialityController(DoctorSpecialityController doctorSpecialityController) {
        this.doctorSpecialityController = doctorSpecialityController;
    }

    public List<BillSession> getBillSessions() {
        return billSessions;
    }

    public void setBillSessions(List<BillSession> billSessions) {
        this.billSessions = billSessions;
    }

    public ItemFeeFacade getItemFeeFacade() {
        return itemFeeFacade;
    }

    public List<Department> getDepartments() {
        return departments;
    }

    public void setDepartments(List<Department> departments) {
        this.departments = departments;
    }

    public void setItemFeeFacade(ItemFeeFacade itemFeeFacade) {
        this.itemFeeFacade = itemFeeFacade;
    }

    public DepartmentFacade getDepartmentFacade() {
        return departmentFacade;
    }

    public void setDepartmentFacade(DepartmentFacade departmentFacade) {
        this.departmentFacade = departmentFacade;
    }

    public ItemFee getItemFee() {
        if (itemFee == null) {
            itemFee = new ItemFee();
        }
        return itemFee;
    }

    public void setItemFee(ItemFee itemFee) {
        this.itemFee = itemFee;
    }

    public List<Staff> getStaffs() {
        return staffs;
    }

    public void setStaffs(List<Staff> staffs) {
        this.staffs = staffs;
    }

    public SessionInstance getUpdatedSessionInstance() {
        return updatedSessionInstance;
    }

    public void setUpdatedSessionInstance(SessionInstance updatedSessionInstance) {
        this.updatedSessionInstance = updatedSessionInstance;
    }

    public String getUpdatedSessionDateFormatted() {
        return updatedSessionDateFormatted;
    }

    public void setUpdatedSessionDateFormatted(String updatedSessionDateFormatted) {
        this.updatedSessionDateFormatted = updatedSessionDateFormatted;
    }

    public String getSessionInstanceOldDayMonthFormatted() {
        return sessionInstanceOldDayMonthFormatted;
    }

    public void setSessionInstanceOldDayMonthFormatted(String sessionInstanceOldDayMonthFormatted) {
        this.sessionInstanceOldDayMonthFormatted = sessionInstanceOldDayMonthFormatted;
    }

    public String getUpdatedSessionStartTimeFormatted() {
        return updatedSessionStartTimeFormatted;
    }

    public void setUpdatedSessionStartTimeFormatted(String updatedSessionStartTimeFormatted) {
        this.updatedSessionStartTimeFormatted = updatedSessionStartTimeFormatted;
    }

    public String getSessionInstanceOldTimeFormatted() {
        return sessionInstanceOldTimeFormatted;
    }

    public void setSessionInstanceOldTimeFormatted(String sessionInstanceOldTimeFormatted) {
        this.sessionInstanceOldTimeFormatted = sessionInstanceOldTimeFormatted;
    }

    public Date getSessionInstanceOldDayMonth() {
        return sessionInstanceOldDayMonth;
    }

    public void setSessionInstanceOldDayMonth(Date sessionInstanceOldDayMonth) {
        this.sessionInstanceOldDayMonth = sessionInstanceOldDayMonth;
    }

    public Date getSessionInstanceOldTime() {
        return sessionInstanceOldTime;
    }

    public void setSessionInstanceOldTime(Date sessionInstanceOldTime) {
        this.sessionInstanceOldTime = sessionInstanceOldTime;
    }

    public List<ServiceSession> getRetiredItems() {
        return retiredItems;
    }

    public void setRetiredItems(List<ServiceSession> retiredItems) {
        this.retiredItems = retiredItems;
    }

    // Bulk Hospital Fee Editing Properties
    private List<ChannelHospitalFeeDTO> hospitalFeeDTOs;
    private ChannelHospitalFeeDTO[] selectedHospitalFeeDTOs;
    private Double newHospitalFee;
    private Double newHospitalForeignerFee;

    /**
     * Navigate to bulk hospital fee editing page
     */
    public String navigateToBulkHospitalFeeEdit() {
        loadHospitalFeeDTOs();
        return "/channel/bulk_hospital_fee_edit?faces-redirect=true";
    }

    /**
     * Load all hospital fees (OwnInstitution fees) as DTOs
     */
    public void loadHospitalFeeDTOs() {
        String jpql = "SELECT new com.divudi.core.data.dto.ChannelHospitalFeeDTO("
                + "f.id, "
                + "ss.id, "
                + "ss.name, "
                + "st.person.name, "
                + "sp.name, "
                + "d.name, "
                + "ss.sessionWeekday, "
                + "f.fee, "
                + "f.ffee) "
                + "FROM ItemFee f "
                + "JOIN f.serviceSession ss "
                + "LEFT JOIN ss.staff st "
                + "LEFT JOIN st.speciality sp "
                + "LEFT JOIN ss.department d "
                + "WHERE f.retired = false "
                + "AND ss.retired = false "
                + "AND f.feeType = com.divudi.core.data.FeeType.OwnInstitution "
                + "ORDER BY st.person.name, ss.sessionWeekday, ss.name";

        hospitalFeeDTOs = (List<ChannelHospitalFeeDTO>) itemFeeFacade.findLightsByJpql(jpql);

        if (hospitalFeeDTOs == null) {
            hospitalFeeDTOs = new ArrayList<>();
        }

        // Reset selection and new fee values
        selectedHospitalFeeDTOs = null;
        newHospitalFee = null;
        newHospitalForeignerFee = null;
    }

    /**
     * Update selected hospital fees with new values
     */
    public void updateSelectedHospitalFees() {
        if (selectedHospitalFeeDTOs == null || selectedHospitalFeeDTOs.length == 0) {
            JsfUtil.addErrorMessage("Please select at least one hospital fee to update");
            return;
        }

        if (newHospitalFee == null && newHospitalForeignerFee == null) {
            JsfUtil.addErrorMessage("Please enter at least one fee value (Local or Foreigner)");
            return;
        }

        int updatedCount = 0;
        Map<Long, ServiceSession> affectedSessions = new HashMap<>();

        // Update ItemFees and track affected sessions
        for (ChannelHospitalFeeDTO dto : selectedHospitalFeeDTOs) {
            ItemFee itemFee = itemFeeFacade.find(dto.getItemFeeId());
            if (itemFee != null) {
                if (newHospitalFee != null) {
                    itemFee.setFee(newHospitalFee);
                    dto.setHospitalFee(newHospitalFee);
                }
                if (newHospitalForeignerFee != null) {
                    itemFee.setFfee(newHospitalForeignerFee);
                    dto.setHospitalForeignerFee(newHospitalForeignerFee);
                }
                itemFee.setEditer(sessionController.getLoggedUser());
                itemFee.setEditedAt(new Date());
                itemFeeFacade.edit(itemFee);
                updatedCount++;

                // Track affected ServiceSession
                ServiceSession serviceSession = itemFee.getServiceSession();
                if (serviceSession != null && serviceSession.getId() != null) {
                    affectedSessions.put(serviceSession.getId(), serviceSession);
                }
            }
        }

        // Recalculate and update totals for all affected ServiceSessions
        for (ServiceSession session : affectedSessions.values()) {
            recalculateServiceSessionTotals(session);
        }

        JsfUtil.addSuccessMessage("Successfully updated " + updatedCount + " hospital fee(s) and "
                + affectedSessions.size() + " session total(s)");

        // Clear selection and reload the list to reflect changes
        selectedHospitalFeeDTOs = null;
        loadHospitalFeeDTOs();
    }

    /**
     * Recalculate and persist ServiceSession totals based on all its ItemFees
     */
    private void recalculateServiceSessionTotals(ServiceSession session) {
        if (session == null || session.getId() == null) {
            return;
        }

        // Load all ItemFees for this ServiceSession
        String jpql = "SELECT f FROM ItemFee f "
                + "WHERE f.serviceSession.id = :sessionId "
                + "AND f.retired = false";
        Map<String, Object> params = new HashMap<>();
        params.put("sessionId", session.getId());

        List<ItemFee> fees = itemFeeFacade.findByJpql(jpql, params);

        // Calculate totals
        double total = 0.0;
        double totalForForeigner = 0.0;

        if (fees != null) {
            for (ItemFee fee : fees) {
                total += fee.getFee();
                totalForForeigner += fee.getFfee();
            }
        }

        // Update ServiceSession totals
        session.setTotal(total);
        session.setTotalForForeigner(totalForForeigner);
        session.setEditer(sessionController.getLoggedUser());
        session.setEditedAt(new Date());

        // Persist the ServiceSession
        facade.edit(session);
    }

    public List<ChannelHospitalFeeDTO> getHospitalFeeDTOs() {
        return hospitalFeeDTOs;
    }

    public void setHospitalFeeDTOs(List<ChannelHospitalFeeDTO> hospitalFeeDTOs) {
        this.hospitalFeeDTOs = hospitalFeeDTOs;
    }

    public Double getNewHospitalFee() {
        return newHospitalFee;
    }

    public void setNewHospitalFee(Double newHospitalFee) {
        this.newHospitalFee = newHospitalFee;
    }

    public Double getNewHospitalForeignerFee() {
        return newHospitalForeignerFee;
    }

    public void setNewHospitalForeignerFee(Double newHospitalForeignerFee) {
        this.newHospitalForeignerFee = newHospitalForeignerFee;
    }

    public ChannelHospitalFeeDTO[] getSelectedHospitalFeeDTOs() {
        return selectedHospitalFeeDTOs;
    }

    public void setSelectedHospitalFeeDTOs(ChannelHospitalFeeDTO[] selectedHospitalFeeDTOs) {
        this.selectedHospitalFeeDTOs = selectedHospitalFeeDTOs;
    }

}
