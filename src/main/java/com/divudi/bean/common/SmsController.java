/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.bean.common;

import com.divudi.bean.lab.LabTestHistoryController;
import com.divudi.core.data.MessageType;
import com.divudi.core.data.Sex;
import com.divudi.core.data.hr.ReportKeyWord;
import com.divudi.ejb.SmsManagerEjb;
import com.divudi.core.entity.Area;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Sms;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.SmsFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.util.SmsBatchSender;
import com.divudi.core.util.CommonFunctions;

import java.util.List;
import java.util.Map;
import java.util.Calendar;

import javax.inject.Named;
import javax.enterprise.context.SessionScoped;
import java.io.Serializable;
import java.util.Date;
import java.util.HashMap;
import javax.ejb.EJB;
import javax.inject.Inject;
import javax.persistence.TemporalType;

import com.divudi.core.data.dto.SmsDTO;

import java.util.ArrayList;

/**
 *
 * @author Dushan
 */
@Named
@SessionScoped
public class SmsController implements Serializable {

    /*
    EJB
     */
    @EJB
    SmsFacade smsFacade;
    @EJB
    PatientFacade patientFacade;
    @EJB
    private SmsManagerEjb smsManager;
    /*
    Controllers
     */
    @Inject
    SessionController sessionController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    LabTestHistoryController labTestHistoryController;

    /*
    Class Variables
     */
    List<Sms> smses;
    List<Sms> faildsms;
    private Sms selectedSms;
    private Boolean bool;

    private String smsMessage;
    private String smsNumber;
    private String smsNumbersInput;
    private String smsOutput;

    // Bulk SMS related fields
    private Integer ageFrom;
    private Integer ageTo;
    private Long maxNumberToList;
    private Sex sex;
    private Area area;
    private String smsTemplate;
    private List<Patient> patientsForSms;
    private List<Patient> selectedPatients;

    private List<SmsDTO> smsDtoList;

    // New variable to control SMS sending
    private static boolean doNotSendAnySms = false;

    public List<Sms> getFaildsms() {
        return faildsms;
    }

    public void setFaildsms(List<Sms> faildsms) {
        this.faildsms = faildsms;
    }

    List<SmsSummeryRow> smsSummeryRows;
    ReportKeyWord reportKeyWord;
    private String number;
    private String message;
    private String messageOutput;
    private Date fromDate;
    private Date toDate;

    /**
     * Creates a new instance of SmsController
     */
    public SmsController() {
    }

    public void makeNull() {
        smsDtoList = new ArrayList<>();
        fromDate = null;
        toDate = null;
    }

    public String navigateToSmsList() {
        makeNull();
        return "/analytics/sms_list?faces-redirect=true";
    }

    public Boolean sendSms(String number, String message, String username, String password, String sendingAlias) {
        if (doNotSendAnySms) {
            return false;
        }
        selectedSms = new Sms();
        selectedSms.setReceipientNumber(number);
        selectedSms.setSendingMessage(message);
        return smsManager.sendSms(selectedSms);
    }

    public void sendSms() {
        if (doNotSendAnySms) {
            return;
        }
        Sms s = new Sms();
        s.setReceipientNumber(smsNumber);
        s.setSendingMessage(smsMessage);
        save(s);
        boolean b = smsManager.sendSms(s);
        selectedSms = s;
    }

    public void sendSmsFromWeb() {
        if (doNotSendAnySms) {
            return;
        }
        Sms s = new Sms();
        s.setSmsType(MessageType.CustomSMS);
        s.setReceipientNumber(smsNumber);
        s.setSendingMessage(smsMessage);
        save(s);
        boolean b = smsManager.sendSms(s);
        selectedSms = s;
    }

    public Boolean sendSms(String number, String message) {
        if (doNotSendAnySms) {
            return false;
        }
        Sms s = new Sms();
        s.setReceipientNumber(number);
        s.setSendingMessage(message);
        return smsManager.sendSms(s);
    }

//    public void fillAllSms() {
//        String j = "select s "
//                + " from Sms s "
//                + " where s.createdAt between :fd and :td ";
//        Map m = new HashMap();
//        m.put("fd", fromDate);
//        m.put("td", toDate);
//        smses = smsFacade.findByJpql(j, m, TemporalType.TIMESTAMP);
//    }
    @Deprecated
    public void fillAllSms() {
        String j = "select s from Sms s where s.createdAt between :fd and :td";
        Map m = new HashMap();
        m.put("fd", fromDate);
        m.put("td", toDate);

        // Existing entity list (DO NOT REMOVE)
        smses = smsFacade.findByJpql(j, m, TemporalType.TIMESTAMP);

        // NEW DTO list (PARALLEL)
        //SmsDTO = new java.util.ArrayList<>();
        for (Sms s : smses) {
            //allSmsListDtos.add(toDto(s));
        }
    }

    public void fillAllSmsDtos() {
        smsDtoList = new ArrayList<>();
        String jpql = "select new com.divudi.core.data.dto.SmsDTO("
                + " COALESCE(s.id,0),"
                + " s.createdAt,"
                + " s.sentAt,"
                + " s.smsType,"
                + " COALESCE(s.sendingMessage,'N/A'),"
                + " COALESCE(s.receipientNumber,'N/A'),"
                + " s.sentSuccessfully,"
                + " s.pending,"
                + " COALESCE(s.receivedMessage,'N/A'),"
                + " p.title, "
                + " COALESCE(p.name,'')"
                + " )"
                + " from Sms s "
                + " LEFT JOIN s.bill b "
                + " LEFT JOIN b.patient pt "
                + " LEFT JOIN pt.person p "
                + " where s.createdAt between :fd and :td "
                + " and s.retired =:ret"
                + " ORDER BY s.id asc";

        Map params = new HashMap();
        params.put("fd", fromDate);
        params.put("td", toDate);
        params.put("ret", false);

        smsDtoList = (List<SmsDTO>) smsFacade.findLightsByJpqlWithoutCache(jpql, params, TemporalType.TIMESTAMP);

    }

    public void fillAllFailedSmsDtos() {
        cancelResend();
        smsDtoList = new ArrayList<>();

        String jpql
                = "select new com.divudi.core.data.dto.SmsDTO("
                + " COALESCE(s.id, 0), "
                + " s.createdAt, "
                + " s.sentAt, "
                + " s.smsType, "
                + " COALESCE(s.sendingMessage, 'N/A'), "
                + " COALESCE(s.receipientNumber, 'N/A'), "
                + " s.sentSuccessfully, "
                + " s.pending, "
                + " COALESCE(s.receivedMessage, 'Unknown failure'), "
                + " p.title, "
                + " COALESCE(p.name, '') "
                + ") "
                + " from Sms s "
                + " LEFT JOIN s.bill b "
                + " LEFT JOIN b.patient pt "
                + " LEFT JOIN pt.person p "
                + " where s.sentSuccessfully = false "
                + " and s.createdAt between :fd and :td "
                + " order by s.createdAt desc";

        Map<String, Object> params = new HashMap<>();
        params.put("fd", fromDate);
        params.put("td", toDate);

        smsDtoList = (List<SmsDTO>) (List<?>) smsFacade.findLightsByJpqlWithoutCache(jpql, params, TemporalType.TIMESTAMP
        );

    }

    @Deprecated
    public void fillAllFaildSms() {
        // Modified by Dr M H B Ariyaratne with assistance from ChatGPT from OpenAI
        String j = "select s "
                + "from Sms s "
                + "where s.sentSuccessfully <> :suc "
                + "AND s.createdAt between :fd and :td";
        Map m = new HashMap();
        m.put("fd", fromDate);
        m.put("td", toDate);
        m.put("suc", true);
        faildsms = smsFacade.findByJpql(j, m, TemporalType.TIMESTAMP);
    }

    public void sentUnsentSms() {
        if (doNotSendAnySms) {
            JsfUtil.addErrorMessage("SMS sending is disabled");
            return;
        }
        if (selectedSms == null) {
            JsfUtil.addErrorMessage("No SMS selected");
            return;
        }
        Boolean sendSms = smsManager.sendSms(selectedSms);
        if (sendSms) {
            JsfUtil.addSuccessMessage("Sent Successfully");
        } else {
            JsfUtil.addSuccessMessage("Sending failed");
        }
    }

    public List<Sms> allsms() {
        return getSmsFacade().findAll();
    }

    public List<SmsSummeryRow> getSmsSummeryRows() {
        return smsSummeryRows;
    }

    public void setSmsSummeryRows(List<SmsSummeryRow> smsSummeryRows) {
        this.smsSummeryRows = smsSummeryRows;
    }

    public String getNumber() {
        return number;
    }

    public void setNumber(String number) {
        this.number = number;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getMessageOutput() {
        return messageOutput;
    }

    public void setMessageOutput(String messageOutput) {
        this.messageOutput = messageOutput;
    }

    public SmsManagerEjb getSmsManager() {
        return smsManager;
    }

    public void setSmsManager(SmsManagerEjb smsManager) {
        this.smsManager = smsManager;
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

    public Date getToDate() {
        if (toDate == null) {
            toDate = CommonFunctions.getEndOfDay();
        }
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public Sms getSelectedSms() {
        return selectedSms;
    }

    public void setSelectedSms(Sms selectedSms) {
        this.selectedSms = selectedSms;
    }

    public String getSmsMessage() {
        return smsMessage;
    }

    public void setSmsMessage(String smsMessage) {
        this.smsMessage = smsMessage;
    }

    public String getSmsNumber() {
        return smsNumber;
    }

    public void setSmsNumber(String smsNumber) {
        this.smsNumber = smsNumber;
    }

    public String getSmsOutput() {
        return smsOutput;
    }

    public void setSmsOutput(String smsOutput) {
        this.smsOutput = smsOutput;
    }

    public Boolean getBool() {
        return bool;
    }

    public void setBool(Boolean bool) {
        this.bool = bool;
    }

    private Long resendSmsId;
    private String resendSavedNumber;
    private String resendPresentNumber;
    private boolean resendChoiceOpen;

    /**
     * Resend button of a table row. The row posts the id of the SMS it shows. The id is
     * read from the request, not from the row object, because a stale tab can post a row
     * index that now holds another SMS in the session list.
     */
    public void startResendFromRequest() {
        Long id = SmsResendNumbers.parseId(JsfUtil.getRequestParameter("resendRowSmsId"));
        if (id == null) {
            cancelResend();
            JsfUtil.addErrorMessage("Invalid SMS. Nothing was sent.");
            return;
        }
        startResend(id);
    }

    /**
     * Resend: when the saved number differs from the present number of the
     * SMS owner, open the choice dialog; else send as before (#27099).
     */
    public void startResend(Long smsId) {
        resendChoiceOpen = false;
        resendSmsId = null;
        resendSavedNumber = null;
        resendPresentNumber = null;
        if (doNotSendAnySms) {
            JsfUtil.addErrorMessage("SMS sending is disabled");
            return;
        }
        if (smsId == null) {
            JsfUtil.addErrorMessage("Invalid SMS");
            return;
        }
        Sms s = smsFacade.findWithoutCache(smsId);
        if (s == null) {
            JsfUtil.addErrorMessage("SMS not found");
            return;
        }
        String present = SmsResendNumbers.presentNumber(s);
        if (SmsResendNumbers.numbersDiffer(s.getReceipientNumber(), present)) {
            resendSmsId = smsId;
            resendSavedNumber = s.getReceipientNumber();
            resendPresentNumber = present;
            resendChoiceOpen = true;
            return;
        }
        sendFailedSmsById(smsId);
    }

    public void resendToPresentNumber() {
        resendChosen(true);
    }

    public void resendToSavedNumber() {
        resendChosen(false);
    }

    /**
     * Dialog choice. The page posts the id of the SMS it showed; the pending state
     * is cleared before the send, so a second click, a refresh or a dialog opened
     * in another tab cannot send anything else or send twice.
     */
    private void resendChosen(boolean presentNumber) {
        Long postedId = SmsResendNumbers.parseId(JsfUtil.getRequestParameter("resendSmsId"));
        Long pendingId = resendSmsId;
        String number = presentNumber ? resendPresentNumber : resendSavedNumber;
        String postedNumber = JsfUtil.getRequestParameter("resendShownNumber");
        String saved = resendSavedNumber;
        resendChoiceOpen = false;
        resendSmsId = null;
        resendSavedNumber = null;
        resendPresentNumber = null;
        // A dialog of another tab may show other numbers for the same SMS: send only what this dialog showed
        if (!SmsResendNumbers.samePending(pendingId, postedId) || !SmsResendNumbers.sameShownNumber(number, postedNumber)) {
            JsfUtil.addErrorMessage("Open the dialog again. Nothing was sent.");
            return;
        }
        sendFailedSmsToNumber(pendingId, number, saved);
    }

    public void cancelResend() {
        resendChoiceOpen = false;
        resendSmsId = null;
        resendSavedNumber = null;
        resendPresentNumber = null;
    }

    public Long getResendSmsId() {
        return resendSmsId;
    }

    public String getResendSavedNumber() {
        return resendSavedNumber;
    }

    public String getResendPresentNumber() {
        return resendPresentNumber;
    }

    public boolean isResendChoiceOpen() {
        return resendChoiceOpen;
    }

    /** Sends the SMS to the chosen number. The record is saved by the send, with the number tried. */
    public void sendFailedSmsToNumber(Long smsId, String number) {
        sendFailedSmsToNumber(smsId, number, null);
    }

    private void sendFailedSmsToNumber(Long smsId, String number, String previousNumber) {
        if (smsId == null || number == null || number.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Invalid SMS");
            return;
        }
        Sms s = smsFacade.findWithoutCache(smsId);
        if (s == null) {
            JsfUtil.addErrorMessage("SMS not found");
            return;
        }
        if (previousNumber != null) {
            // The number the dialog showed as saved is the expected recipient of the claim: if
            // another user changed the row while the dialog was open, the claim gets 0 rows
            s.setReceipientNumber(previousNumber);
        }
        sendLoadedSms(s, number.trim(), previousNumber);
    }

    public void sendFailedSmsById(Long smsId) {
        if (doNotSendAnySms) {
            JsfUtil.addErrorMessage("SMS sending is disabled");
            return;
        }

        if (smsId == null) {
            JsfUtil.addErrorMessage("Invalid SMS");
            return;
        }

        Sms s = smsFacade.findWithoutCache(smsId);

        if (s == null) {
            JsfUtil.addErrorMessage("SMS not found");
            return;
        }
        sendLoadedSms(s, null, null);
    }

    /**
     * Sends a freshly loaded SMS. Skips it when it is already sent. A new number is set
     * in memory only; the send saves it, and the old number is kept in the reply text.
     */
    private void sendLoadedSms(Sms s, String newNumber, String previousNumber) {
        if (doNotSendAnySms) {
            JsfUtil.addErrorMessage("SMS sending is disabled");
            return;
        }
        if (Boolean.TRUE.equals(s.getSentSuccessfully())) {
            JsfUtil.addErrorMessage("This SMS was already sent. Nothing was sent again.");
            return;
        }
        String oldNumber = s.getReceipientNumber();
        boolean numberChanged = newNumber != null && !newNumber.equals(oldNumber);
        // The note stays on every later retry; the send replaces the reply text
        String note = numberChanged
                ? SmsResendNumbers.newNote(previousNumber != null ? previousNumber : oldNumber)
                : SmsResendNumbers.previousNumberNote(s.getReceivedMessage());

        // One conditional update claims the row; of two overlapping resends only one sends
        if (com.divudi.ejb.SmsManagerEjb.isQueuedLabSms(s, new Date())) {
            JsfUtil.addErrorMessage("This lab SMS is still queued. The system sends it automatically.");
            return;
        }
        // #27066: a row that a time-change batch send owns is refused for 10 minutes; checked in every resend entry
        if (!resendAllowed(s)) {
            return;
        }
        Boolean result = smsManager.resendFailedSms(s, numberChanged ? newNumber : null, note);
        if (result == null) {
            JsfUtil.addErrorMessage("This SMS is already sent, is being sent, or was changed by another user. Open the list again. Nothing was sent.");
            return;
        }
        boolean sent = result;
        refreshDto(s);

        if (sent) {
            if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                labTestHistoryController.addResentFailureSMSHistory(s.getPatientInvestigation(), s.getPatientReport(), s);
            }
            JsfUtil.addSuccessMessage("SMS sent successfully");
        } else {
            if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                labTestHistoryController.addSentSMSFailureHistory(s.getPatientInvestigation(), s.getPatientReport(), s, s.getReceivedMessage());
            }
            JsfUtil.addErrorMessage("SMS sending failed to number " + s.getReceipientNumber());
        }
    }

    /** Shows the saved recipient, result and reply text of a resent SMS in the table. */
    private void refreshDto(Sms s) {
        if (smsDtoList == null || s == null) {
            return;
        }
        for (SmsDTO d : smsDtoList) {
            if (d.getSmsId() != null && d.getSmsId().equals(s.getId())) {
                d.setRecipient(s.getReceipientNumber());
                d.setSuccess(s.getSentSuccessfully());
                d.setPending(s.isPending());
                d.setFailureMessage(s.getReceivedMessage() == null ? "Unknown failure" : s.getReceivedMessage());
                return;
            }
        }
    }

    /**
     * Resend guard for rows that a time-change send run may still own (#27066). Refuses a row
     * that is already sent or still being sent. A queued row left by a dead run is claimed first.
     */
    private boolean resendAllowed(Sms s) {
        String reason = SmsBatchSender.resendBlockReason(s, new Date());
        if (reason != null) {
            JsfUtil.addErrorMessage(reason);
            return false;
        }
        if (s.isPending() && !smsManager.claimQueuedSms(s)) {
            JsfUtil.addErrorMessage("This SMS is being sent by another user. Nothing was sent again.");
            return false;
        }
        return true;
    }

    private void save(Sms s) {
        if (s == null) {
            JsfUtil.addErrorMessage("No SMS");
            return;
        }
        if (s.getId() == null) {
            s.setCreatedAt(new Date());
            s.setCreater(sessionController.getLoggedUser());
            smsFacade.create(s);
        } else {
            smsFacade.edit(s);
        }
    }

    public void searchPatientsForBulkSms() {
        if (doNotSendAnySms) {
            JsfUtil.addErrorMessage("SMS sending is disabled");
            return;
        }

        String j = "select p from Patient p where p.retired=false";
        Map<String, Object> m = new HashMap<>();
        if (sex != null) {
            j += " and p.person.sex=:sx";
            m.put("sx", sex);
        }
        if (area != null) {
            j += " and p.person.area=:ar";
            m.put("ar", area);
        }
        Date dobFrom = null;
        Date dobTo = null;
        if (ageFrom != null) {
            Calendar cal = Calendar.getInstance();
            cal.add(Calendar.YEAR, -ageFrom);
            dobTo = cal.getTime();
        }
        if (ageTo != null) {
            Calendar cal = Calendar.getInstance();
            cal.add(Calendar.YEAR, -ageTo);
            dobFrom = cal.getTime();
        }
        if (dobFrom != null) {
            j += " and p.person.dob >= :df";
            m.put("df", dobFrom);
        }
        if (dobTo != null) {
            j += " and p.person.dob <= :dt";
            m.put("dt", dobTo);
        }
        j += " order by p.person.name";
        patientsForSms = patientFacade.findByJpql(j, m, TemporalType.DATE, maxNumberToList.intValue());
    }

    private String applyPatientPlaceholders(Patient p, String template) {
        if (p == null || p.getPerson() == null) {
            return template;
        }
        String msg = template;
        msg = msg.replace("{name}", nvl(p.getPerson().getName()));
        msg = msg.replace("{phone1}", nvl(p.getPerson().getPhone()));
        msg = msg.replace("{phone2}", nvl(p.getPerson().getMobile()));
        msg = msg.replace("{address}", nvl(p.getPerson().getAddress()));
        msg = msg.replace("{area}", p.getPerson().getArea() != null ? p.getPerson().getArea().getName() : "");
        if (p.getPerson().getSex() != null) {
            msg = msg.replace("{he/she}", p.getPerson().getSex() == Sex.Male ? "he" : "she");
            msg = msg.replace("{sir/madam}", p.getPerson().getSex() == Sex.Male ? "sir" : "madam");
        }
        msg = msg.replace("{title}", p.getPerson().getTitle() != null ? p.getPerson().getTitle().getLabel() : "");
        return msg;
    }

    private String nvl(String s) {
        return s == null ? "" : s;
    }

    public void sendBulkSmsToPatients() {
        if (selectedPatients == null || selectedPatients.isEmpty()) {
            JsfUtil.addErrorMessage("No patients selected");
            return;
        }
        if (smsTemplate == null || smsTemplate.trim().isEmpty()) {
            JsfUtil.addErrorMessage("No SMS template");
            return;
        }
        for (Patient p : selectedPatients) {
            String msg = applyPatientPlaceholders(p, smsTemplate);
            String number = nvl(p.getPerson().getMobile());
            if (number.isEmpty()) {
                number = nvl(p.getPerson().getPhone());
            }
            if (number.isEmpty()) {
                continue;
            }
            Sms s = new Sms();
            s.setReceipientNumber(number);
            s.setSendingMessage(msg);
            save(s);
            smsManager.sendSms(s);
        }
        JsfUtil.addSuccessMessage("SMS sending initiated");
    }

    public String navigateToBillContactNumbers() {
        //to do. completly rewrite this method and page in a seperate issue
        return "/admin/users/sent_bulk_sms_to_bills.xhtml?faces-redirect=true";
    }

    public String navigateToSendBulkSmsToPatients() {
        selectedPatients = null;
        patientsForSms = null;
        smsTemplate = null;
        ageFrom = null;
        ageTo = null;
        sex = null;
        area = null;
        return "/admin/users/send_bulk_sms_patients?faces-redirect=true";
    }

    public String navigateToSendBulkSmsToNumbers() {
        smsNumbersInput = null;
        smsMessage = null;
        return "/admin/users/send_bulk_sms_numbers?faces-redirect=true";
    }

    public void sendBulkSmsToNumbers() {
        if (doNotSendAnySms) {
            JsfUtil.addErrorMessage("SMS sending is disabled");
            return;
        }
        if (smsNumbersInput == null || smsNumbersInput.trim().isEmpty()) {
            JsfUtil.addErrorMessage("No numbers specified");
            return;
        }
        if (smsMessage == null || smsMessage.trim().isEmpty()) {
            JsfUtil.addErrorMessage("No SMS message specified");
            return;
        }
        String[] arr = smsNumbersInput.split("[\n,]+");
        for (String n : arr) {
            String number = n.trim();
            if (number.isEmpty()) {
                continue;
            }
            Sms s = new Sms();
            s.setReceipientNumber(number);
            s.setSendingMessage(smsMessage.trim());
            s.setSmsType(MessageType.BulkNumberSms);
            save(s);
            smsManager.sendSms(s);
        }
        JsfUtil.addSuccessMessage("SMS sending initiated");
    }

    public Long getMaxNumberToList() {
        if (maxNumberToList == null) {
            maxNumberToList = configOptionApplicationController.getLongValueByKey("Maximum Number of Patients to List to Send Bulkl SMS", 100l);
        }
        return maxNumberToList;
    }

    public void setMaxNumberToList(Long maxNumberToList) {
        this.maxNumberToList = maxNumberToList;
    }

    public List<SmsDTO> getSmsDtoList() {
        return smsDtoList;
    }

    public void setSmsDtoList(List<SmsDTO> smsDtoList) {
        this.smsDtoList = smsDtoList;
    }

    public class SmsSummeryRow {

        MessageType smsType;
        long count;

        public MessageType getSmsType() {
            return smsType;
        }

        public void setSmsType(MessageType smsType) {
            this.smsType = smsType;
        }

        public long getCount() {
            return count;
        }

        public void setCount(long count) {
            this.count = count;
        }
    }

    //---------Getters and Setters
    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public SmsFacade getSmsFacade() {
        return smsFacade;
    }

    public void setSmsFacade(SmsFacade smsFacade) {
        this.smsFacade = smsFacade;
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

    public List<Sms> getSmses() {
        return smses;
    }

    public void setSmses(List<Sms> smses) {
        this.smses = smses;
    }

    public Integer getAgeFrom() {
        return ageFrom;
    }

    public void setAgeFrom(Integer ageFrom) {
        this.ageFrom = ageFrom;
    }

    public Integer getAgeTo() {
        return ageTo;
    }

    public void setAgeTo(Integer ageTo) {
        this.ageTo = ageTo;
    }

    public Sex getSex() {
        return sex;
    }

    public void setSex(Sex sex) {
        this.sex = sex;
    }

    public Area getArea() {
        return area;
    }

    public void setArea(Area area) {
        this.area = area;
    }

    public String getSmsTemplate() {
        return smsTemplate;
    }

    public void setSmsTemplate(String smsTemplate) {
        this.smsTemplate = smsTemplate;
    }

    public List<Patient> getPatientsForSms() {
        return patientsForSms;
    }

    public void setPatientsForSms(List<Patient> patientsForSms) {
        this.patientsForSms = patientsForSms;
    }

    public List<Patient> getSelectedPatients() {
        return selectedPatients;
    }

    public void setSelectedPatients(List<Patient> selectedPatients) {
        this.selectedPatients = selectedPatients;
    }

    public String getSmsNumbersInput() {
        return smsNumbersInput;
    }

    public void setSmsNumbersInput(String smsNumbersInput) {
        this.smsNumbersInput = smsNumbersInput;
    }

}
