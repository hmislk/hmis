/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.ejb;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.SmsResendNumbers;
import com.divudi.core.data.MessageType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Sms;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.facade.PatientReportFacade;
import com.divudi.core.facade.SessionInstanceFacade;
import com.divudi.core.facade.SmsFacade;
import com.divudi.core.util.CommonFunctions;
import java.io.UnsupportedEncodingException;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import javax.ejb.Asynchronous;
import javax.annotation.Resource;
import javax.ejb.SessionContext;
import javax.ejb.EJB;
import javax.ejb.Schedule;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.persistence.TemporalType;
import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import javax.inject.Inject;
import org.json.JSONObject;

/**
 *
 * @author Buddhika
 */
@Stateless
public class SmsManagerEjb {

    @Resource
    private SessionContext sessionContext;
    @EJB
    SmsFacade smsFacade;
    @EJB
    private SessionInstanceFacade sessionInstanceFacade;
    @EJB
    private ChannelBean channelBean;
    @EJB 
    PatientReportFacade patientReportFacade;

    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    private SessionController sessionController;
    @EJB
    LabTestHistoryService labTestHistoryService;


    private static final boolean doNotSendAnySms = false;

    // ChatGPT and CodeRabbitAI contributed method:
    // Processes pending lab report approval SMS messages based on configurable delay strategies
    @Schedule(second = "0", minute = "*/1", hour = "*", persistent = false)
    public void processPendingLabReportApprovalSmsQueue() {
        // Guard the automatic-timer callback. If a timeout method throws an
        // exception out to the EJB container (e.g. a transient database
        // connectivity failure while reading config options or running the
        // query below), the non-persistent automatic timer can stop firing and
        // never recover until the server is restarted. That was the root cause
        // of the recurring "pending Lab Report SMS freeze" on Southern Lanka
        // production: a brief DB outage killed this timer, and every restart
        // only masked it. Swallow everything here so the timer always survives
        // and resumes sending on its own once the underlying issue clears.
        try {
            processPendingLabReportApprovalSmsQueueInternal();
        } catch (Throwable t) {
            Logger.getLogger(SmsManagerEjb.class.getName()).log(Level.SEVERE,
                    "processPendingLabReportApprovalSmsQueue failed; timer will retry next minute", t);
        }
    }

    private void processPendingLabReportApprovalSmsQueueInternal() {
        if (configOptionApplicationController == null || smsFacade == null) {
            return;
        }

        if (configOptionApplicationController.getBooleanValueByKey("Sending SMS After Lab Report Approval Strategy - Do Not Sent Automatically", false)) {
            return;
        }

        // Ensure all strategy keys are registered with one default true
        configOptionApplicationController.getBooleanValueByKey("Sending SMS After Lab Report Approval Strategy - Send after one minute", false);
        configOptionApplicationController.getBooleanValueByKey("Sending SMS After Lab Report Approval Strategy - Send after two minutes", false);
        configOptionApplicationController.getBooleanValueByKey("Sending SMS After Lab Report Approval Strategy - Send after 5 minutes", false);
        configOptionApplicationController.getBooleanValueByKey("Sending SMS After Lab Report Approval Strategy - Send after 10 minutes", true); // Default true
        configOptionApplicationController.getBooleanValueByKey("Sending SMS After Lab Report Approval Strategy - Send after 15 minutes", false);
        configOptionApplicationController.getBooleanValueByKey("Sending SMS After Lab Report Approval Strategy - Send after 20 minutes", false);
        configOptionApplicationController.getBooleanValueByKey("Sending SMS After Lab Report Approval Strategy - Send after half an hour", false);
        configOptionApplicationController.getBooleanValueByKey("Sending SMS After Lab Report Approval Strategy - Send after one hour", false);
        configOptionApplicationController.getBooleanValueByKey("Sending SMS After Lab Report Approval Strategy - Send after two hours", false);

        Map<String, Integer> strategyMinutes = new LinkedHashMap<>();
        strategyMinutes.put("Sending SMS After Lab Report Approval Strategy - Send after one minute", 1);
        strategyMinutes.put("Sending SMS After Lab Report Approval Strategy - Send after two minutes", 2);
        strategyMinutes.put("Sending SMS After Lab Report Approval Strategy - Send after 5 minutes", 5);
        strategyMinutes.put("Sending SMS After Lab Report Approval Strategy - Send after 10 minutes", 10);
        strategyMinutes.put("Sending SMS After Lab Report Approval Strategy - Send after 15 minutes", 15);
        strategyMinutes.put("Sending SMS After Lab Report Approval Strategy - Send after 20 minutes", 20);
        strategyMinutes.put("Sending SMS After Lab Report Approval Strategy - Send after half an hour", 30);
        strategyMinutes.put("Sending SMS After Lab Report Approval Strategy - Send after one hour", 60);
        strategyMinutes.put("Sending SMS After Lab Report Approval Strategy - Send after two hours", 120);

        int delayMinutes = 0;
        for (Map.Entry<String, Integer> entry : strategyMinutes.entrySet()) {
            if (configOptionApplicationController.getBooleanValueByKey(entry.getKey(), false)) {
                delayMinutes = entry.getValue();
                break;
            }
        }

        if (delayMinutes == 0) {
            return;
        }

        Calendar now = Calendar.getInstance();

        Calendar delayThreshold = (Calendar) now.clone();
        delayThreshold.add(Calendar.MINUTE, -delayMinutes);

        Calendar minCreatedAt = (Calendar) now.clone();
        minCreatedAt.add(Calendar.HOUR_OF_DAY, -24);

        String jpql = "Select e from Sms e where e.pending=true and e.retired=false "
                + " and e.smsType = :smsType and (e.sendingFailed = false or e.sendingFailed is null) "
                + " and e.createdAt between :from and :to";
        Map<String, Object> params = new HashMap<>();
        params.put("from", minCreatedAt.getTime());
        params.put("to", delayThreshold.getTime());
        params.put("smsType", MessageType.LabReport);

        List<Sms> smses = smsFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);

        for (Sms sms : smses) {
            try {
                // Skip if investigation is null
                if (sms.getPatientInvestigation() == null) {
                    continue;
                }

                Bill bill = sms.getPatientInvestigation().getBillItem() != null
                        ? sms.getPatientInvestigation().getBillItem().getBill()
                        : null;

                if (bill == null || bill.getBalance() > 0.99) {
                    continue;
                }

                boolean success = sendSms(sms);

                if (success) {
                    sms.setSentSuccessfully(success);
                    sms.setPending(false);
                    sms.setSentAt(new Date());

                    smsFacade.edit(sms);
                    
                    System.out.println(sms.getPatientInvestigation().getInvestigation().getName() + "Report Link Send to = " + sms.getReceipientNumber());

                    PatientReport currentPr = patientReportFacade.findWithoutCache(sms.getPatientReport().getId());

                    if(!currentPr.getSendSMSComplete()){
                        currentPr.setSendSMSComplete(true);
                        patientReportFacade.edit(currentPr);
                        System.out.println("The SMS was successfully sent and it was updated in the LAB Report. ---> " + currentPr.getSendSMSComplete());
                    }
                    
                    if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                        labTestHistoryService.addReportSentSMSToPatientHistory(sms.getPatientInvestigation(), sms.getPatientReport(), sms);
                    }

                }else{
                    sms.setSendingFailed(true);
                    smsFacade.edit(sms);
                    
                    if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                        labTestHistoryService.addSentSMSFailureHistory(sms.getPatientInvestigation(), sms.getPatientReport(), sms, sms.getReceivedMessage());
                    }
                }

            } catch (Exception e) {
                Logger.getLogger(SmsManagerEjb.class.getName()).log(Level.SEVERE,"Failed to process SMS ID: " + (sms != null ? sms.getId() : "unknown"), e);
            }
        }
    }

    // Schedule sendSmsToDoctorsBeforeSession to run every 30 minutes
    @SuppressWarnings("unused")
    @Schedule(second = "*", minute = "*/1", hour = "*", persistent = false)
    public void sendSmsToDoctorsBeforeSessionTimer() {
        if (doNotSendAnySms) {
            return;
        }
        if (configOptionApplicationController.getBooleanValueByKey("Send SMS for Doctor Reminder")) {
            if (configOptionApplicationController.getBooleanValueByKey("Check & Send SMS for Doctor Reminder")) {
                sendSmsToDoctorsBeforeSessionWithChecks();
            } else {
                sendSmsToDoctorsBeforeSession();
            }
        }
    }

    void sendSmsToDoctorsBeforeSessionWithChecks() {
        if (doNotSendAnySms) {
            return;
        }

        Date fromTime = new Date();
        Calendar calf = Calendar.getInstance();
        calf.setTime(fromTime);
        calf.add(Calendar.MINUTE, 30);
        Date fromTime1 = calf.getTime();

        Calendar cal = Calendar.getInstance();
        cal.setTime(fromTime);
        cal.add(Calendar.MINUTE, 60);
        Date toTime = cal.getTime();

        List<SessionInstance> upcomingSessions;
        Map<String, Object> m = new HashMap<>();
        Map<String, TemporalType> temporalTypes = new HashMap<>();

        String jpql = "select i from SessionInstance i "
                + "where i.retired=:ret "
                + "and i.originatingSession.retired=:retos "
                + "and i.sessionDate=:sessionDate "
                + "and i.startingTime between :startingTime and :endingTime";

        m.put("ret", false);
        m.put("retos", false);
        m.put("sessionDate", new Date());
        temporalTypes.put("sessionDate", TemporalType.DATE);

        m.put("startingTime", fromTime1);
        m.put("endingTime", toTime);
        temporalTypes.put("startingTime", TemporalType.TIME);
        temporalTypes.put("endingTime", TemporalType.TIME);

        upcomingSessions = sessionInstanceFacade.findByJpql(jpql, m, temporalTypes);

        dispatchDoctorReminders(upcomingSessions);
    }

    public void sendSmsToDoctorsBeforeSession() {
        if (doNotSendAnySms) {
            return;
        }
        Date fromDate = CommonFunctions.getStartOfDay();
        Date toDate = CommonFunctions.getEndOfDay();
        List<SessionInstance> sessions = channelBean.listSessionInstances(fromDate, toDate, null, null, null);

        Date fromTime = new Date();
        Calendar calf = Calendar.getInstance();
        calf.setTime(fromTime);
        calf.add(Calendar.MINUTE, 30);
        Date fromTime1 = calf.getTime();

        Calendar cal = Calendar.getInstance();
        cal.setTime(fromTime);
        cal.add(Calendar.MINUTE, 60);
        Date toTime = cal.getTime();

        List<SessionInstance> upcomingSessions = sessions.stream()
                .filter(session -> {
                    Date sessionStartDateTime = getSessionStartDateTime(session);
                    return sessionStartDateTime != null && sessionStartDateTime.after(fromTime1) && sessionStartDateTime.before(toTime);
                })
                .collect(Collectors.toList());

        dispatchDoctorReminders(upcomingSessions);
    }

    /** Each session has its own transaction, so one failure does not stop or undo the others (#27098). */
    private void dispatchDoctorReminders(List<SessionInstance> upcomingSessions) {
        if (upcomingSessions == null || upcomingSessions.isEmpty()) {
            return;
        }
        SmsManagerEjb executor = getDoctorReminderExecutor();
        for (SessionInstance s : upcomingSessions) {
            try {
                executor.sendDoctorReminderForSession(s);
            } catch (Exception ex) {
                Logger.getLogger(SmsManagerEjb.class.getName()).log(
                        Level.WARNING,
                        "Failed to send doctor reminder SMS for session ID: " + (s != null ? s.getId() : null),
                        ex
                );
            }
        }
    }

    protected SmsManagerEjb getDoctorReminderExecutor() {
        if (sessionContext != null) {
            try {
                return sessionContext.getBusinessObject(SmsManagerEjb.class);
            } catch (IllegalStateException ex) {
                Logger.getLogger(SmsManagerEjb.class.getName()).log(Level.WARNING,
                        "No EJB proxy: doctor reminders run without a transaction for each session", ex);
            }
        }
        return this;
    }

    /**
     * No transaction here, so each save commits on its own: a failed save of the gateway answer
     * cannot undo the final result, and no transaction stays open while the gateway answers.
     */
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public void sendDoctorReminderForSession(SessionInstance session) {
        if (doNotSendAnySms || session == null) {
            return;
        }
        if (session.getBookedPatientCount() == null || session.isCancelled() || session.getBookedPatientCount() <= 0) {
            return;
        }
        sendReminderIfNotSentBefore(session);
    }

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void createDoctorReminderSmsRecord(Sms sms) {
        getSmsFacade().create(sms);
    }

    /** One reminder for each session, in both timer modes (#27089). */
    void sendReminderIfNotSentBefore(SessionInstance session) {
        if (!checkSmsToDoctors(session)) {
            sendSmsToDoctors(session);
        }
    }

    /** Null when the date or the time is empty, so one such session does not stop the run. */
    private Date getSessionStartDateTime(SessionInstance session) {
        if (session.getSessionDate() == null || session.getSessionTime() == null) {
            return null;
        }
        Calendar sessionDateTimeCal = Calendar.getInstance();
        sessionDateTimeCal.setTime(session.getSessionDate());

        Calendar sessionTimeCal = Calendar.getInstance();
        sessionTimeCal.setTime(session.getSessionTime());

        sessionDateTimeCal.set(Calendar.HOUR_OF_DAY, sessionTimeCal.get(Calendar.HOUR_OF_DAY));
        sessionDateTimeCal.set(Calendar.MINUTE, sessionTimeCal.get(Calendar.MINUTE));
        sessionDateTimeCal.set(Calendar.SECOND, sessionTimeCal.get(Calendar.SECOND));

        return sessionDateTimeCal.getTime();
    }

    /**
     * The number of a doctor reminder: the mobile, else the phone; null when both are
     * missing or blank. The check and the send both use it, so they never differ (#27089).
     */
    static String doctorReminderNumber(SessionInstance session) {
        String number = session.getStaff().getPerson().getMobile();
        if (number == null || number.trim().isEmpty()) {
            number = session.getStaff().getPerson().getPhone();
        }
        return number == null || number.trim().isEmpty() ? null : number;
    }

    void sendSmsToDoctors(SessionInstance session) {
        if (doNotSendAnySms) {
            return;
        }
        String number = doctorReminderNumber(session);
        if (number == null) {
            // No number: no SMS record and no gateway call (the timer runs every second)
            return;
        }
        Sms e = new Sms();
        e.setCreatedAt(new Date());
        e.setReceipientNumber(number);
        e.setSendingMessage(createDoctorRemiderSms(session));
        e.setPending(false);
        e.setSmsType(MessageType.ChannelDoctorReminder);
        e.setSessionInstance(session);
        // Commit the reminder row before calling the gateway so a later edit failure
        // cannot roll back the audit/deduplication record for an already-sent SMS.
        getDoctorReminderExecutor().createDoctorReminderSmsRecord(e);
        boolean sent = false;
        try {
            sent = sendSms(e);
        } catch (Exception ex) {
            // The row is already committed: save it as failed, so it shows in the SMS Failed List.
            Logger.getLogger(SmsManagerEjb.class.getName()).log(Level.WARNING,
                    "Doctor reminder SMS could not be sent for session ID: " + session.getId(), ex);
        }
        e.setSentSuccessfully(sent);
        if (!sent) {
            e.setSendingFailed(true);
        }
        getSmsFacade().edit(e);
    }

    /** Old reminder rows with no session count only when they are this young (the first run after the deploy). */
    static final long LEGACY_REMINDER_LOOKBACK_MILLIS = 24L * 60L * 60L * 1000L;

    /**
     * True when the reminder for this session must not be sent now: any earlier reminder
     * row for the session and phone number (sent, failed or still being sent) blocks a new one. A failed
     * reminder is not sent again, because "no answer" after a read timeout can mean that
     * the SMS did go out. The earlier SMS is found by session and message type, not by
     * text: the text holds booked and paid counts that change between timer runs (#27089).
     * A reminder saved before the session link existed has no session, so a second query
     * finds it by text and number. Two plain queries, so no join can drop the old rows.
     */
    boolean checkSmsToDoctors(SessionInstance session) {
        if (doNotSendAnySms) {
            return true;
        }
        String number = doctorReminderNumber(session);
        if (number == null) {
            // Nothing can be sent to this doctor, so there is nothing to check
            return true;
        }

        String bySession = "select s "
                + "from Sms s "
                + "where s.retired = :ret "
                + "and s.smsType = :st "
                + "and s.sessionInstance.id = :sid "
                + "and s.receipientNumber = :rn";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("st", MessageType.ChannelDoctorReminder);
        params.put("sid", session.getId());
        params.put("rn", number);
        List<Sms> earlier = smsFacade.findByJpql(bySession, params, TemporalType.TIMESTAMP);
        if (earlier != null && !earlier.isEmpty()) {
            return true;
        }

        String legacy = "select s "
                + "from Sms s "
                + "where s.retired = :ret "
                + "and s.smsType = :st "
                + "and s.sessionInstance is null "
                + "and s.sendingMessage = :sm "
                + "and s.receipientNumber = :rn "
                + "and s.createdAt > :since";
        Map<String, Object> legacyParams = new HashMap<>();
        legacyParams.put("ret", false);
        legacyParams.put("st", MessageType.ChannelDoctorReminder);
        legacyParams.put("sm", createDoctorRemiderSms(session));
        legacyParams.put("rn", number);
        legacyParams.put("since", new Date(System.currentTimeMillis() - LEGACY_REMINDER_LOOKBACK_MILLIS));
        List<Sms> old = smsFacade.findByJpql(legacy, legacyParams, TemporalType.TIMESTAMP);
        return old != null && !old.isEmpty();
    }

    private String createDoctorRemiderSms(SessionInstance s) {
        String template = configOptionApplicationController.getLongTextValueByKey("Template for SMS sent on Doctor Reminder");
        if (template == null || template.isEmpty()) {
            template = "Dear {doctor}, Your consultation session on today {appointment_date} at {appointment_time} has {booked} appointments ( {paid} paid). {ins_name}";
        }
        return createSmsForCDoctorRemider(s, template);
    }

    public String createSmsForCDoctorRemider(SessionInstance si, String template) {
        if (si == null) {
            return "";
        }
        String s;
        String sessionTime = CommonFunctions.getDateFormat(si.getStartingTime(), "HH:mm");
        String sessionDate = CommonFunctions.getDateFormat(si.getSessionDate(), "dd MMMMM yyyy");
        String doc = si.getStaff().getPerson().getNameWithTitle();
        String booked = si.getBookedPatientCount().toString();
        String paid = si.getPaidPatientCount().toString();

        String insName = si.getInstitution().getName();

        s = template.replace("{doctor}", doc)
                .replace("{appointment_time}", sessionTime)
                .replace("{appointment_date}", sessionDate)
                .replace("{booked}", booked)
                .replace("{paid}", paid)
                .replace("{ins_name}", insName);

        return s;
    }

    /**
     * Answer of a gateway HTTP call. The code is -1 when no answer came; then the body
     * holds a short failure text (class of the error only, never the URL, which can carry
     * credentials). For an HTTP error the body is the gateway's error answer (#27089).
     */
    static final class GatewayReply {

        static final int MAX_TEXT_LENGTH = 2000;
        /** A gateway answer is read up to this many characters only. */
        static final int MAX_BODY_LENGTH = 64 * 1024;
        final int code;
        /** The raw body, as the gateway sent it (not trimmed, not cleaned). */
        final String body;
        /** True when the body was cut at MAX_BODY_LENGTH. */
        final boolean truncated;
        /** True when the call got no answer in time (a timeout or a broken connection). Delivery is then not known (#27097). */
        final boolean noAnswer;

        GatewayReply(int code, String body) {
            this(code, body, false);
        }

        GatewayReply(int code, String body, boolean truncated) {
            this(code, body, truncated, false);
        }

        GatewayReply(int code, String body, boolean truncated, boolean noAnswer) {
            this.code = code;
            this.body = body == null ? "" : body;
            this.truncated = truncated;
            this.noAnswer = noAnswer;
        }

        boolean isOk() {
            return code >= 200 && code < 300;
        }

        /** The full text of a failed call. Clean it with cleanText before it is saved. */
        String failureText() {
            return code < 0 ? body : ("HTTP " + code + (body.isEmpty() ? "" : ": " + body));
        }
    }

    /**
     * Reads the answer of a gateway call, from the error stream when the status is an error.
     * It reads at most MAX_BODY_LENGTH characters, then closes the stream.
     */
    static GatewayReply readReply(HttpURLConnection connection) throws IOException {
        int code = connection.getResponseCode();
        InputStream in = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
        StringBuilder response = new StringBuilder();
        boolean truncated = false;
        if (in != null) {
            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                char[] buffer = new char[4096];
                int n;
                while ((n = reader.read(buffer)) != -1) {
                    int room = GatewayReply.MAX_BODY_LENGTH - response.length();
                    if (n >= room) {
                        response.append(buffer, 0, room);
                        truncated = n > room || reader.read() != -1;
                        break;
                    }
                    response.append(buffer, 0, n);
                }
            }
        }
        return new GatewayReply(code, response.toString(), truncated);
    }

    /**
     * Joins the lines of an answer without their line ends and the spaces and tabs next to
     * them, and trims the outer spaces. One pass, linear in the length of the text.
     */
    static String normalize(String text) {
        if (text == null) {
            return null;
        }
        StringBuilder out = new StringBuilder(text.length());
        boolean afterLineEnd = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\r' || c == '\n') {
                int end = out.length();
                while (end > 0 && (out.charAt(end - 1) == ' ' || out.charAt(end - 1) == '\t')) {
                    end--;
                }
                out.setLength(end);
                afterLineEnd = true;
            } else if ((c == ' ' || c == '\t') && afterLineEnd) {
                // spaces after a line end are dropped
            } else {
                afterLineEnd = false;
                out.append(c);
            }
        }
        return out.toString().trim();
    }

    static GatewayReply noAnswer(Exception e) {
        return new GatewayReply(-1, "No answer from the gateway (" + e.getClass().getSimpleName() + ")", false,
                isNoAnswerException(e));
    }

    /**
     * True when the error means the gateway may have taken the SMS but did not answer in time
     * (a timeout, or a connection cut after the request). False when the request cannot have
     * reached the gateway (no route, connection refused, unknown host): that SMS was not sent (#27097).
     */
    static boolean isNoAnswerException(Exception e) {
        // Allow list: only a failure after the request went out counts as "no answer".
        // Every other error (TLS, proxy, connect, DNS) means nothing was sent.
        // HttpURLConnection sends the request and does the TLS step lazily, so the phase
        // cannot be tracked reliably with a flag; the error type decides.
        if (e instanceof javax.net.ssl.SSLException) {
            return false;
        }
        String m = e.getMessage() == null ? "" : e.getMessage().toLowerCase();
        if (e instanceof java.net.SocketTimeoutException) {
            return !m.contains("connect timed out");
        }
        if (e instanceof java.io.EOFException) {
            return true;
        }
        if (e instanceof java.net.ConnectException || e instanceof java.net.UnknownHostException
                || e instanceof java.net.NoRouteToHostException || e instanceof java.net.MalformedURLException
                || m.contains("tunnel")) {
            return false;
        }
        if (e instanceof java.net.SocketException) {
            return m.contains("connection reset") || m.contains("broken pipe")
                    || m.contains("unexpected end of file");
        }
        return e instanceof IOException && m.contains("unexpected end of file");
    }

    /** The forms in which a secret can come back in an answer, longest first. */
    private static java.util.Set<String> secretForms(String... secrets) {
        java.util.Set<String> forms = new java.util.TreeSet<>(
                java.util.Comparator.comparingInt(String::length).reversed().thenComparing(java.util.Comparator.naturalOrder()));
        for (String secret : secrets) {
            if (secret == null) {
                continue;
            }
            // the value as configured, and the value with its outer spaces removed
            for (String base : new String[]{secret, secret.trim()}) {
                if (base.isEmpty()) {
                    continue;
                }
                forms.add(base);
                try {
                    String url = URLEncoder.encode(base, "UTF-8");
                    forms.add(url);
                    forms.add(url.replace("+", "%20"));
                } catch (UnsupportedEncodingException ignored) {
                    // UTF-8 is always supported
                }
                String json = JSONObject.quote(base);
                forms.add(json.substring(1, json.length() - 1));
            }
        }
        return forms;
    }

    /** Removes secret values (password, token) from text, in the forms in which they can come back. */
    static String scrub(String text, String... secrets) {
        if (text == null) {
            return null;
        }
        // the longest form first, so a short form never leaves part of a longer one
        for (String form : secretForms(secrets)) {
            text = text.replace(form, "***");
        }
        return text;
    }

    /** Length of the longest start of the form that is also the end of the text (shorter than the form). */
    private static int splitLengthAtEnd(String text, String form) {
        int tailLength = Math.min(form.length() - 1, text.length());
        if (tailLength <= 0) {
            return 0;
        }
        // linear border search (prefix function) over form + separator + tail of the text
        String joined = form + '\u0000' + text.substring(text.length() - tailLength);
        int[] pi = new int[joined.length()];
        for (int i = 1; i < joined.length(); i++) {
            int k = pi[i - 1];
            while (k > 0 && joined.charAt(i) != joined.charAt(k)) {
                k = pi[k - 1];
            }
            if (joined.charAt(i) == joined.charAt(k)) {
                k++;
            }
            pi[i] = k;
        }
        return pi[joined.length() - 1];
    }

    /** Removes from the end of a cut text any start of a secret that the cut split. */
    static String removeSplitSecretAtEnd(String text, String... secrets) {
        java.util.Set<String> forms = secretForms(secrets);
        boolean changed = true;
        while (changed && !text.isEmpty()) {
            changed = false;
            for (String form : forms) {
                int len = splitLengthAtEnd(text, form);
                if (len > 0) {
                    text = text.substring(0, text.length() - len);
                    changed = true;
                }
            }
        }
        return text;
    }

    /**
     * Removes credentials from the raw text first, then joins its lines and removes them again (a
     * line break can split a value), then cuts it to the saved length, so a value at the cut is never
     * left in part (#27089).
     */
    static String cleanText(String text, String... secrets) {
        return cleanText(text, false, secrets);
    }

    static String cleanText(String text, boolean endWasCut, String... secrets) {
        return toSavedLength(removeCredentials(text, endWasCut, secrets));
    }

    /**
     * As cleanText, and then removes the submitted message text. The message is removed only after
     * all credential passes, so that it can never break a credential match.
     */
    static String cleanGatewayText(String text, boolean endWasCut, Sms sms, String... secrets) {
        return toSavedLength(removeMessage(removeCredentials(text, endWasCut, secrets), endWasCut, sms, secrets));
    }

    private static String removeCredentials(String text, boolean endWasCut, String... secrets) {
        if (text == null) {
            return null;
        }
        String clean = scrub(text, secrets);
        if (endWasCut) {
            clean = removeSplitSecretAtEnd(clean, secrets);
        }
        clean = normalize(clean);
        clean = scrub(clean, secrets);
        if (endWasCut) {
            clean = removeSplitSecretAtEnd(clean, secrets);
        }
        return clean;
    }

    private static String toSavedLength(String text) {
        if (text == null || text.length() <= GatewayReply.MAX_TEXT_LENGTH) {
            return text;
        }
        return text.substring(0, GatewayReply.MAX_TEXT_LENGTH);
    }

    /** A message shorter than this is not removed from an answer: it would damage the answer. */
    static final int MIN_ECHO_LENGTH = 6;

    /**
     * Removes the submitted message text from text that has no credentials any more. An echo of a
     * message that itself holds a credential has that part masked already, so the message is also
     * matched after the same credential cleaning. In a cut answer, a start of the message that the
     * cut left at the end is removed too, in one pass.
     */
    private static String removeMessage(String text, boolean endWasCut, Sms sms, String... secrets) {
        String message = sms == null ? null : sms.getSendingMessage();
        if (text == null || message == null || message.trim().length() < MIN_ECHO_LENGTH) {
            return text;
        }
        List<String> variants = new java.util.ArrayList<>();
        for (String variant : new String[]{message, normalize(message), scrub(message, secrets),
            removeCredentials(message, false, secrets)}) {
            if (variant.length() >= MIN_ECHO_LENGTH) {
                variants.add(variant);
            }
        }
        String[] forms = variants.toArray(new String[0]);
        String clean = scrub(text, forms);
        if (endWasCut) {
            int split = 0;
            for (String form : secretForms(forms)) {
                split = Math.max(split, splitLengthAtEnd(clean, form));
            }
            if (split >= MIN_ECHO_LENGTH) {
                clean = clean.substring(0, clean.length() - split);
            }
        }
        return clean;
    }

    /** The text of a gateway answer for the SMS record: the body when sent, else the failure text. */
    static String cleanReply(GatewayReply reply, boolean failed, Sms sms, String... secrets) {
        return cleanGatewayText(failed ? reply.failureText() : reply.body, reply.truncated, sms, secrets);
    }

    GatewayReply postJsonForReply(String targetURL, JSONObject jsonPayload) {
        if (doNotSendAnySms) {
            return new GatewayReply(-1, "SMS sending is disabled");
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(targetURL).openConnection();
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            connection.setDoOutput(true);
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(30000);
            try (OutputStream os = connection.getOutputStream()) {
                byte[] input = jsonPayload.toString().getBytes("UTF-8");
                os.write(input, 0, input.length);
            }
            return readReply(connection);
        } catch (IOException e) {
            Logger.getLogger(SmsManagerEjb.class.getName()).log(Level.SEVERE, "HTTP request failed: {0}", e.getClass().getSimpleName());
            return noAnswer(e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    public String executeJsonPost(String targetURL, JSONObject jsonPayload) {
        if (doNotSendAnySms) {
            return null;
        }
        GatewayReply reply = postJsonForReply(targetURL, jsonPayload);
        return reply.isOk() ? normalize(reply.body) : null;
    }

    GatewayReply getForReply(String targetURL, Map<String, String> parameters) {
        if (doNotSendAnySms) {
            return new GatewayReply(-1, "SMS sending is disabled");
        }
        HttpURLConnection connection = null;
        StringBuilder urlParameters = new StringBuilder();

        if (parameters != null && !parameters.isEmpty()) {
            for (Map.Entry<String, String> entry : parameters.entrySet()) {
                try {
                    urlParameters.append(URLEncoder.encode(entry.getKey(), "UTF-8"))
                            .append("=")
                            .append(URLEncoder.encode(entry.getValue(), "UTF-8"))
                            .append("&");
                } catch (UnsupportedEncodingException ex) {
                    Logger.getLogger(SmsManagerEjb.class.getName()).log(Level.SEVERE, null, ex);
                }
            }
            urlParameters.setLength(urlParameters.length() - 1);
            targetURL += "?" + urlParameters.toString();
        }

        try {
            connection = (HttpURLConnection) new URL(targetURL).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(30000);
            connection.setDoOutput(true);

            try (DataOutputStream wr = new DataOutputStream(connection.getOutputStream())) {
                wr.writeBytes(targetURL);
                wr.flush();
            }
            return readReply(connection);
        } catch (IOException e) {
            return noAnswer(e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    public String executePost(String targetURL, Map<String, String> parameters) {
        if (doNotSendAnySms) {
            return null;
        }
        GatewayReply reply = getForReply(targetURL, parameters);
        return reply.isOk() ? normalize(reply.body) : null;
    }

    GatewayReply postBearerForReply(String targetURL, JSONObject jsonPayload, String accessToken) {
        if (doNotSendAnySms) {
            return new GatewayReply(-1, "SMS sending is disabled");
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(targetURL).openConnection();
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Accept", "*/*");
            connection.setRequestProperty("X-API-VERSION", "v1");
            connection.setRequestProperty("Authorization", "Bearer " + accessToken);
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(30000);
            connection.setDoOutput(true);

            try (OutputStream os = connection.getOutputStream()) {
                byte[] input = jsonPayload.toString().getBytes("utf-8");
                os.write(input, 0, input.length);
            }
            return readReply(connection);
        } catch (IOException e) {
            return noAnswer(e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    public String executePost(String targetURL, JSONObject jsonPayload, String accessToken) {
        if (doNotSendAnySms) {
            return null;
        }
        GatewayReply reply = postBearerForReply(targetURL, jsonPayload, accessToken);
        return reply.isOk() ? normalize(reply.body) : null;
    }

    public SmsFacade getSmsFacade() {
        return smsFacade;
    }

    /**
     * Sends an already saved SMS on a container thread, so the request that
     * saved it (e.g. a channel booking settle) does not wait for the gateway
     * (#24970). Call it through the injected EJB, not from inside this bean.
     */
    @Asynchronous
    public void sendSavedSmsAsync(Long smsId) {
        if (smsId == null) {
            return;
        }
        Sms sms = smsFacade.find(smsId);
        if (sms == null || !sms.isPending()) {
            return;
        }
        sendPendingSms(sms);
    }

    /**
     * Claims a queued SMS: pending true to false in one update. Returns true for the one
     * caller that changed the row; that caller alone may send it (#27066). The object
     * in memory is set to the same state, so a later save does not queue it again.
     */
    public boolean claimQueuedSms(Sms sms) {
        if (sms == null || sms.getId() == null) {
            return false;
        }
        Date startedAt = new Date();
        Map<String, Object> claim = new HashMap<>();
        claim.put("id", sms.getId());
        claim.put("startedAt", startedAt);
        if (smsFacade.updateByJpql("update Sms e set e.pending=false, e.sendingStartedAt=:startedAt "
                + "where e.id=:id and e.pending=true", claim, TemporalType.TIMESTAMP) != 1) {
            return false;
        }
        sms.setPending(false);
        sms.setSendingStartedAt(startedAt);
        return true;
    }

    /**
     * Sends a claimed SMS outside any transaction, so a failed result save cannot undo the
     * outcome the gateway gave (#27066). Returns what the gateway said. If the gateway
     * accepted the SMS, this never returns false.
     */
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public boolean sendClaimedSms(Sms sms) {
        return sendSms(sms);
    }

    /**
     * Writes the result of a batch send (the state set in the object) with one JPQL update, not a merge of the object in
     * memory (the claim changed the row behind that object). A failed write is tried once more.
     * If the SMS was sent and the write still fails, the row is logged at SEVERE.
     * Runs outside any transaction, so each facade update starts its own transaction: a failed
     * first attempt cannot leave the second one in a rollback-only transaction.
     */
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public void writeBatchResult(Sms sms) {
        boolean sent = Boolean.TRUE.equals(sms.getSentSuccessfully());
        Date sentAt = sms.getSentAt();
        Map<String, Object> p = new HashMap<>();
        p.put("id", sms.getId());
        p.put("sent", sent);
        String jpql = "update Sms e set e.sentSuccessfully=:sent, e.pending=false";
        if (sent) {
            jpql += ", e.sendingFailed=false, e.sentAt=:sentAt";
            p.put("sentAt", sentAt == null ? new Date() : sentAt);
        } else {
            jpql += ", e.sendingFailed=true";
        }
        if (sms.getReceivedMessage() != null) {
            // The cleaned gateway text, so the Failed SMS report shows the reason, not "Unknown failure"
            jpql += ", e.receivedMessage=:msg";
            p.put("msg", sms.getReceivedMessage());
        }
        jpql += " where e.id=:id";
        RuntimeException last = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                smsFacade.updateByJpql(jpql, p, TemporalType.DATE);
                return;
            } catch (RuntimeException ex) {
                last = ex;
            }
        }
        Logger.getLogger(SmsManagerEjb.class.getName()).log(Level.SEVERE,
                "SMS result not saved for SMS " + sms.getId() + " (sent=" + sent + ")", last);
        throw last;
    }

    /**
     * Sends a pending SMS once and records the result. The row is claimed
     * first (pending true to false in one update), so only one sender sends it,
     * even when two applications share this database.
     */
    private void sendPendingSms(Sms sms) {
        Map<String, Object> claim = new HashMap<>();
        claim.put("id", sms.getId());
        if (smsFacade.updateByJpql("update Sms e set e.pending=false where e.id=:id and e.pending=true", claim, null) != 1) {
            return;
        }
        try {
            boolean sent = sendSms(sms);
            sms.setSentSuccessfully(sent);
            if (sent) {
                sms.setSentAt(new Date());
            } else {
                sms.setSendingFailed(true);
            }
        } catch (Exception e) {
            Logger.getLogger(SmsManagerEjb.class.getName()).log(Level.SEVERE, "Failed to send SMS ID: " + sms.getId(), e);
            sms.setSentSuccessfully(false);
            sms.setSendingFailed(true);
            sms.setReceivedMessage("Exception: " + e.getMessage());
        }
        sms.setPending(false);
        smsFacade.edit(sms);
    }

    /**
     * Sends channel SMS that are still pending two minutes after they were
     * saved, e.g. when the server stopped before sendSavedSmsAsync ran (#24970).
     */
    @Schedule(second = "30", minute = "*/2", hour = "*", persistent = false)
    public void sendPendingChannelSmsQueue() {
        // Swallow everything so the non-persistent timer keeps firing (see processPendingLabReportApprovalSmsQueue)
        try {
            Calendar to = Calendar.getInstance();
            to.add(Calendar.MINUTE, -2);
            Calendar from = Calendar.getInstance();
            from.add(Calendar.HOUR_OF_DAY, -24);
            String jpql = "select e from Sms e where e.pending=true and e.retired=false "
                    + " and e.smsType in :types and (e.sendingFailed = false or e.sendingFailed is null) "
                    + " and e.createdAt between :from and :to";
            Map<String, Object> params = new HashMap<>();
            params.put("types", Arrays.asList(MessageType.ChannelBooking, MessageType.ChannelStatusUpdate));
            params.put("from", from.getTime());
            params.put("to", to.getTime());
            for (Sms sms : smsFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP)) {
                sendPendingSms(sms);
            }
        } catch (Throwable t) {
            Logger.getLogger(SmsManagerEjb.class.getName()).log(Level.SEVERE,
                    "sendPendingChannelSmsQueue failed; timer will retry", t);
        }
    }

    public boolean sendSms(Sms sms) {
        if (sms != null) {
            sms.setDeliveryNotKnown(false);
        }
        if (doNotSendAnySms) {
            return false;
        }
        boolean sendSmsWithOAuth2 = configOptionApplicationController.getBooleanValueByKey("SMS Sent Using OAuth 2.0 Supported SMS Gateway", false);
        boolean sendSmsWithBasicAuthentication = configOptionApplicationController.getBooleanValueByKey("SMS Sent Using Basic Authentication Supported SMS Gateway", false);
        boolean sendSmsWithBasicAuthenticationWithJson = configOptionApplicationController.getBooleanValueByKey("SMS Sent Using Basic Authentication Supported SMS Gateway with JQON", false);
        boolean sendSmsWithBasicAuthenticationWithSimpleJson = configOptionApplicationController.getBooleanValueByKey("SMS Sent Using Basic Authentication Supported SMS Gateway with Simple JSON", false);
        boolean sendSmsViaESms = configOptionApplicationController.getBooleanValueByKey("SMS Sent Using E -SMS Supported SMS Gateway", false);
        if (sendSmsWithOAuth2) {
            return sendSmsByOauth2(sms);
        } else if (sendSmsWithBasicAuthentication) {
            return sendSmsByBasicAuthentication(sms);
        } else if (sendSmsWithBasicAuthenticationWithJson) {
            return sendSmsWithJson(sms);
        } else if (sendSmsViaESms) {
            return sendSmsByESms(sms);
        } else if (sendSmsWithBasicAuthenticationWithSimpleJson) {
            return sendSmsWithSimpleJson(sms);
        }
        return false;
    }

    public boolean sendSmsByESms(Sms sms) {
        if (doNotSendAnySms) {
            return false;
        }
        // The E-SMS gateway call is switched off in this build, so no SMS is sent through it.
        sms.setSentSuccessfully(false);
        sms.setReceivedMessage("The E-SMS gateway is not available in this build");
        saveSms(sms);
        return false;
    }

    /** Records the result of a gateway call in the SMS and returns true when it was sent. */
    private boolean recordResult(Sms sms, boolean sent, String text) {
        return recordResult(sms, sent, text, false);
    }

    /**
     * As above. When noAnswer is true and the SMS is not sent, the SMS is marked "delivery not
     * known" in memory (not saved), so the caller can tell it from a refusal (#27097).
     */
    private boolean recordResult(Sms sms, boolean sent, String text, boolean noAnswer) {
        sms.setDeliveryNotKnown(!sent && noAnswer);
        sms.setSentSuccessfully(sent);
        sms.setReceivedMessage(text);
        try {
            saveSms(sms);
        } catch (RuntimeException ex) {
            // The gateway already gave its answer; a failed save must not hide it (#27066).
            Logger.getLogger(SmsManagerEjb.class.getName()).log(sent ? Level.SEVERE : Level.WARNING,
                    "SMS gateway result not saved for SMS " + sms.getId() + " (sent=" + sent + ")", ex);
        }
        return sent;
    }

    public boolean sendSmsWithJson(Sms sms) {
        if (doNotSendAnySms) {
            return false;
        }

        String password = configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Basic Authentication - Password");
        // Prepare JSON payload using JSONObject
        JSONObject payload = new JSONObject();
        payload.put("username", configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Basic Authentication - Username"));
        payload.put("password", password);
        payload.put("userAlias", configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Basic Authentication - User Alias"));
        payload.put("number", sms.getReceipientNumber());
        payload.put("message", sms.getSendingMessage());
        payload.put("promo", configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Basic Authentication - Additional parameter 1 value"));

        String smsUrl = configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Basic Authentication - URL");

        // Execute POST request with JSON payload
        GatewayReply reply = postJsonForReply(smsUrl, payload);

        if (!reply.isOk()) {
            return recordResult(sms, false, cleanReply(reply, true, sms, password), reply.noAnswer);
        }
        return recordResult(sms, reply.body.toUpperCase().contains("OK"), cleanReply(reply, false, sms, password));
    }

    public boolean sendSmsWithSimpleJson(Sms sms) {
        if (doNotSendAnySms) {
            return false;
        }

        String password = configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Simple JSON - Password");
        try {
            // Prepare JSON payload
            JSONObject payload = new JSONObject();
            payload.put("username", configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Simple JSON - Username"));
            payload.put("password", password);
            payload.put("from", configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Simple JSON - User Alias"));
            payload.put("to", sms.getReceipientNumber()); // For multiple, use comma-separated
            payload.put("text", sms.getSendingMessage());
            payload.put("mesageType", Integer.parseInt(configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Simple JSON - Additional parameter 1 value (Only Numbers)"))); // 0 or 1

            String smsUrl = configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Simple JSON - URL");

            // Send POST request
            HttpURLConnection conn = (HttpURLConnection) new URL(smsUrl).openConnection();
            GatewayReply reply;
            try {
                // Bounded, so a gateway that stops answering cannot hold a sender thread (#24970)
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(30000);
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setDoOutput(true);
                try (OutputStream os = conn.getOutputStream()) {
                    byte[] input = payload.toString().getBytes("utf-8");
                    os.write(input, 0, input.length);
                }
                reply = readReply(conn);
            } finally {
                conn.disconnect();
            }

            if (!reply.isOk()) {
                return recordResult(sms, false, cleanReply(reply, true, sms, password), reply.noAnswer);
            }
            boolean sent = reply.code == 200 && reply.body.toUpperCase().contains("200");
            return recordResult(sms, sent, cleanReply(reply, false, sms, password));

        } catch (IOException e) {
            GatewayReply noReply = noAnswer(e);
            return recordResult(sms, false, cleanGatewayText(noReply.failureText(), false, sms, password), noReply.noAnswer);
        } catch (Exception e) {
            return recordResult(sms, false, cleanGatewayText("Exception: " + e.getMessage(), false, sms, password));
        }
    }

    public boolean sendSmsByBasicAuthentication(Sms sms) {
        if (doNotSendAnySms) {
            return false;
        }
        Map<String, String> m = new HashMap<>();
        String smsUsernameParameter = configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Basic Authentication - Username parameter");
        String smsUsername = configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Basic Authentication - Username");

        String smsPasswordParameter = configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Basic Authentication - Password parameter");
        String smsPassword = configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Basic Authentication - Password");

        String smsUserAliasParameter = configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Basic Authentication - User Alias parameter");
        String smsUserAlias = configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Basic Authentication - User Alias");

        String smsAdditionalParameter1 = configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Basic Authentication - Additional parameter 1");
        String smsAdditionalParameter1Value = configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Basic Authentication - Additional parameter 1 value");

        String smsPhoneNumberParameter = configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Basic Authentication - Phone Number parameter");
        String smsMessageParameter = configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Basic Authentication - Message parameter");
        String smsUrl = configOptionApplicationController.getShortTextValueByKey("SMS Gateway with Basic Authentication - URL");

        m.put(smsUsernameParameter, smsUsername);
        m.put(smsPasswordParameter, smsPassword);
        if (smsUserAliasParameter != null && !smsUserAliasParameter.trim().isEmpty()) {
            m.put(smsUserAliasParameter, smsUserAlias);
        }
        if (smsAdditionalParameter1 != null && !smsAdditionalParameter1.trim().isEmpty()) {
            m.put(smsAdditionalParameter1, smsAdditionalParameter1Value);
        }
        m.put(smsPhoneNumberParameter, sms.getReceipientNumber());
        m.put(smsMessageParameter, sms.getSendingMessage());

        GatewayReply reply = getForReply(smsUrl, m);

        if (!reply.isOk()) {
            return recordResult(sms, false, cleanReply(reply, true, sms, smsPassword), reply.noAnswer);
        }
        return recordResult(sms, reply.body.toUpperCase().contains("OK"), cleanReply(reply, false, sms, smsPassword));
    }

    public boolean sendSmsByOauth2(Sms sms) {
        if (doNotSendAnySms) {
            return false;
        }
        String password = null;
        String accessToken = null;
        try {
            JSONObject jsonPayload = new JSONObject();
            jsonPayload.put(configOptionApplicationController.getShortTextValueByKey("OAuth2 SMS Gateway - Parameter 1 Name", "campaignName"), configOptionApplicationController.getShortTextValueByKey("OAuth2 SMS Gateway - Parameter 1 Value", "Test"));
            jsonPayload.put(configOptionApplicationController.getShortTextValueByKey("OAuth2 SMS Gateway - Parameter 2 Name", "mask"), configOptionApplicationController.getShortTextValueByKey("OAuth2 SMS Gateway - Parameter 2 Value", "Test"));
            jsonPayload.put(configOptionApplicationController.getShortTextValueByKey("OAuth2 SMS Gateway - Parameter Name for SMS Numbers", "numbers"), sms.getReceipientNumber());
            jsonPayload.put(configOptionApplicationController.getShortTextValueByKey("OAuth2 SMS Gateway - Parameter Name for SMS Text", "content"), sms.getSendingMessage());

            String loginUrl = configOptionApplicationController.getShortTextValueByKey("OAuth2 SMS Gateway - Login URL", "https://bsms.hutch.lk/api/login");
            String refreshTokenUrl = configOptionApplicationController.getShortTextValueByKey("OAuth2 SMS Gateway - Refresh Token URL", "https://bsms.hutch.lk/api/login/api/token/accessToken");
            String smsGatewayUrl = configOptionApplicationController.getShortTextValueByKey("OAuth2 SMS Gateway - URL", "https://bsms.hutch.lk/api/login/api/sendsms");
            String userName = configOptionApplicationController.getShortTextValueByKey("OAuth2 SMS Gateway - Username");
            password = configOptionApplicationController.getShortTextValueByKey("OAuth2 SMS Gateway - Password");
            URL url = new URL(smsGatewayUrl);

            accessToken = configOptionApplicationController.getShortTextValueByKey("OAuth2 SMS Gateway - Access Token");
            if (accessToken == null || accessToken.trim().isEmpty()) {
                accessToken = getNewAccessToken(userName, password, loginUrl);
            }

            long expiresIn = getExpiryFromJWT(accessToken) - Instant.now().getEpochSecond();
            if (expiresIn < 3) {
                accessToken = getAccessToken(loginUrl, accessToken, accessToken, loginUrl, refreshTokenUrl);
                configOptionApplicationController.saveShortTextOption("OAuth2 SMS Gateway - Access Token", accessToken);
            }
            if (accessToken == null || accessToken.trim().isEmpty()) {
                return recordResult(sms, false, "No access token from the SMS gateway login");
            }

            GatewayReply reply = postBearerForReply(url.toString(), jsonPayload, accessToken);
            // A refused request (HTTP error) is a failure, with the gateway's error text kept (#27089)
            return recordResult(sms, reply.isOk(), cleanReply(reply, !reply.isOk(), sms, accessToken, password), reply.noAnswer);
        } catch (Exception e) {
            return recordResult(sms, false, cleanGatewayText("Exception: " + e.getMessage(), false, sms, accessToken, password));
        }
    }

    /**
     * True for a lab SMS the lab timer still sends: pending, not marked sending-failed, and
     * created in the last 24 hours (the timer window in processPendingLabReportApprovalSmsQueue).
     * A resend of it could send twice. A failed lab SMS stays pending with sendingFailed true
     * and is not queued; a row older than the window is not picked by the timer.
     */
    public static boolean isQueuedLabSms(Sms sms, Date now) {
        if (sms == null || sms.getSmsType() != MessageType.LabReport || !sms.isPending()
                || Boolean.TRUE.equals(sms.getSendingFailed()) || sms.getCreatedAt() == null) {
            return false;
        }
        return sms.getCreatedAt().getTime() >= now.getTime() - 24L * 60 * 60 * 1000;
    }

    /**
     * Claims a failed SMS for one resend (#27099). One conditional update marks the row
     * as sent while the send runs; it changes a row only when it is not sent yet, so of
     * two overlapping resends only one gets 1 row. The row must also still hold the
     * recipient that the caller loaded, else the caller read an old row and is refused. It also clears pending, so the
     * channel timer cannot send the same row. A timer never selects a row with pending
     * false. The claim and the result are in the one transaction of resendFailedSms: a
     * crash or an error rolls the claim back and the row stays failed. The cost is that
     * the row is locked while the gateway call runs.
     * A lab report that is still queued for the lab timer is refused (see isQueuedLabSms):
     * the timer sends it without a claim. A failed lab SMS (sendingFailed) is claimed as any other.
     */
    boolean claimForResend(Sms sms) {
        if (sms == null || sms.getId() == null) {
            return false;
        }
        if (isQueuedLabSms(sms, new Date())) {
            return false;
        }
        Map<String, Object> claim = new HashMap<>();
        claim.put("id", sms.getId());
        // The row must still hold the recipient this request was prepared with: a request
        // that read the row before another user corrected the number is refused.
        String recipientTest;
        String number = sms.getReceipientNumber();
        if (number == null) {
            recipientTest = " and e.receipientNumber is null";
        } else {
            recipientTest = " and e.receipientNumber=:expectedNumber";
            claim.put("expectedNumber", number);
        }
        return smsFacade.updateByJpql("update Sms e set e.sentSuccessfully=true, e.pending=false "
                + " where e.id=:id and (e.sentSuccessfully=false or e.sentSuccessfully is null)" + recipientTest, claim) == 1;
    }

    /**
     * Resends a failed SMS from the Failed SMS page. Returns null when another resend
     * holds the row or the row may not be resent (nothing is sent); else the result of
     * the send. A new number is set only after the claim. The note keeps the earlier
     * number in the reply text, which the send replaces.
     * The final result is written with explicit JPQL updates, not with a merge of the
     * loaded object: the claim changed the row behind that object, so a merge could
     * leave the claim value (sent) on a failed send.
     */
    public Boolean resendFailedSms(Sms sms, String newNumber, String note) {
        if (!claimForResend(sms)) {
            return null;
        }
        if (newNumber != null) {
            sms.setReceipientNumber(newNumber);
        }
        boolean sent = false;
        try {
            sent = sendSms(sms);
        } catch (Exception e) {
            Logger.getLogger(SmsManagerEjb.class.getName()).log(Level.SEVERE, "Failed to resend SMS ID: " + sms.getId(), e);
            sms.setReceivedMessage("Exception: " + e.getMessage());
        }
        sms.setSentSuccessfully(sent);
        Date sentAt = sent ? new Date() : null;
        if (sent) {
            sms.setSentAt(sentAt);
        }
        sms.setPending(false);
        if (note != null) {
            sms.setReceivedMessage(SmsResendNumbers.withNote(note, sms.getReceivedMessage()));
        }
        try {
            writeResendResult(sms, sent, sentAt);
        } catch (RuntimeException e) {
            // The claim rolls back with this error; the row stays failed. A sent SMS may be sent again.
            Logger.getLogger(SmsManagerEjb.class.getName()).log(Level.SEVERE,
                    "Resend result not saved for SMS ID " + sms.getId() + " (sent=" + sent + "); the claim is rolled back", e);
            throw e;
        }
        return sent;
    }

    private void writeResendResult(Sms sms, boolean sent, Date sentAt) {
        Map<String, Object> p = new HashMap<>();
        p.put("id", sms.getId());
        p.put("sent", sent);
        p.put("num", sms.getReceipientNumber());
        p.put("msg", sms.getReceivedMessage() == null ? "" : sms.getReceivedMessage());
        String jpql = "update Sms e set e.sentSuccessfully=:sent, e.pending=false, "
                + " e.receipientNumber=:num, e.receivedMessage=:msg";
        if (sentAt != null) {
            jpql += ", e.sentAt=:sentAt";
            p.put("sentAt", sentAt);
        }
        if (!sent) {
            // A failed resend of a row that a batch claimed must not look in-flight to the 10-minute gate (#27066)
            jpql += ", e.sendingFailed=true";
        }
        smsFacade.updateByJpql(jpql + " where e.id=:id", p);
    }

    public void saveSms(Sms savingSms) {
        if (savingSms == null) {
            return;
        }
        if (savingSms.getId() == null) {
            smsFacade.create(savingSms);
        } else {
            smsFacade.edit(savingSms);
        }
    }

    private static final String LOGIN_URL = "https://bsms.hutch.lk/api/login";
    private static final String REFRESH_TOKEN_URL = "https://bsms.hutch.lk/api/login/api/token/accessToken";

    public static String getAccessToken(String username, String password, String refreshToken, String loginUrl, String refreshTokenUrl) {
        if (refreshToken == null || refreshToken.isEmpty()) {
            return getNewAccessToken(username, password, loginUrl);
        } else {
            return refreshAccessToken(refreshToken, refreshTokenUrl);
        }
    }

    private static String getNewAccessToken(String username, String password, String loginUrl) {
        try {
            URL url = new URL(loginUrl);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Accept", "*/*");
            conn.setRequestProperty("X-API-VERSION", "v1");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(30000);

            JSONObject credentials = new JSONObject();
            credentials.put("username", username);
            credentials.put("password", password);

            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) {
                byte[] input = credentials.toString().getBytes(StandardCharsets.UTF_8);
                os.write(input, 0, input.length);
            }

            return extractTokenFromResponse(conn);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private static String refreshAccessToken(String refreshToken, String refreshTokenUrl) {
        try {
            URL url = new URL(refreshTokenUrl);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Accept", "*/*");
            conn.setRequestProperty("X-API-VERSION", "v1");
            conn.setRequestProperty("Authorization", "Bearer " + refreshToken);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(30000);

            return extractTokenFromResponse(conn);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private static String extractTokenFromResponse(HttpURLConnection conn) throws IOException {
        int responseCode = conn.getResponseCode();
        if (responseCode == HttpURLConnection.HTTP_OK) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder response = new StringBuilder();
                String responseLine;
                while ((responseLine = br.readLine()) != null) {
                    response.append(responseLine.trim());
                }
                JSONObject responseJson = new JSONObject(response.toString());
                return responseJson.getString("accessToken");
            }
        } else {
            return null;
        }
    }

    public static long getExpiryFromJWT(String jwtToken) {
        try {
            String[] splitToken = jwtToken.split("\\.");
            String base64EncodedBody = splitToken[1];
            String body = new String(Base64.getUrlDecoder().decode(base64EncodedBody));
            JSONObject jsonBody = new JSONObject(body);
            return jsonBody.getLong("exp");
        } catch (Exception e) {
            e.printStackTrace();
            return Long.MIN_VALUE;
        }
    }

    public SessionInstanceFacade getSessionInstanceFacade() {
        return sessionInstanceFacade;
    }

    public void setSessionInstanceFacade(SessionInstanceFacade sessionInstanceFacade) {
        this.sessionInstanceFacade = sessionInstanceFacade;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }
}
