package com.divudi.bean.lab;

import com.divudi.bean.common.ApplicationController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.ItemForItemController;
import com.divudi.bean.common.PdfController;
import com.divudi.bean.common.SecurityController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.TransferController;
import com.divudi.bean.hr.StaffController;
import com.divudi.core.data.BooleanMessage;
import com.divudi.core.data.CalculationType;
import com.divudi.core.data.InvestigationItemType;
import com.divudi.core.data.InvestigationItemValueType;
import com.divudi.core.data.InvestigationReportType;
import com.divudi.core.data.MessageType;
import com.divudi.core.data.Sex;
import com.divudi.core.data.lab.ReportPageSettings;
import com.divudi.core.data.lab.Selectable;
import com.divudi.ejb.EmailManagerEjb;
import com.divudi.ejb.PatientReportBean;
import com.divudi.ejb.SmsManagerEjb;
import com.divudi.core.entity.AppEmail;
import com.divudi.core.entity.Doctor;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Sms;
import com.divudi.core.entity.UserPreference;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.IxCal;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.data.lab.PendingReportNote;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientReportItemValue;
import com.divudi.core.entity.lab.TestFlag;
import com.divudi.core.facade.EmailFacade;
import com.divudi.core.facade.IxCalFacade;
import com.divudi.core.facade.PatientInvestigationFacade;
import com.divudi.core.facade.PatientInvestigationItemValueFacade;
import com.divudi.core.facade.PatientReportFacade;
import com.divudi.core.facade.PatientReportItemValueFacade;
import com.divudi.core.facade.SmsFacade;
import com.divudi.core.facade.TestFlagFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.util.OrganismNameFormatter;
import com.divudi.core.data.ReportType;
import com.divudi.core.data.UploadType;
import com.divudi.core.data.lab.PatientInvestigationStatus;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.Upload;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.clinical.ClinicalFindingValue;
import com.divudi.core.entity.lab.PatientReportGroup;
import com.divudi.core.entity.lab.PatientSample;
import com.divudi.core.entity.lab.PatientSampleComponant;
import com.divudi.core.entity.lab.ReportFormat;
import com.divudi.core.facade.ClinicalFindingValueFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.UploadFacade;
import java.io.IOException;
import java.io.Serializable;
import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Calendar;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TimeZone;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.component.UIComponent;
import javax.faces.convert.Converter;
import javax.faces.convert.FacesConverter;
import javax.faces.event.AbortProcessingException;
import javax.inject.Inject;
import javax.inject.Named;
import javax.script.ScriptEngine;
import javax.script.ScriptEngineManager;
import com.divudi.core.util.CommonFunctions;
import org.apache.commons.lang3.math.NumberUtils;
import org.apache.commons.text.StringEscapeUtils;
import org.primefaces.event.CellEditEvent;
import javax.faces.context.FacesContext;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.persistence.TemporalType;
import org.primefaces.model.StreamedContent;

/**
 *
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics) Acting
 * Consultant (Health Informatics)
 */
@Named
@SessionScoped
public class PatientReportController implements Serializable {

    private static final long serialVersionUID = 1L;
    // EJBs
    @EJB
    private PatientReportFacade ejbFacade;
    @EJB
    private EmailManagerEjb emailManagerEjb;
    @EJB
    PatientInvestigationItemValueFacade piivFacade;
    @EJB
    PatientReportItemValueFacade pirivFacade;
    @EJB
    PatientInvestigationFacade piFacade;
    @EJB
    IxCalFacade ixCalFacade;
    @EJB
    private TestFlagFacade testFlagFacade;
    @EJB
    private EmailFacade emailFacade;
    @EJB
    SmsManagerEjb smsManager;
    @EJB
    SmsFacade smsFacade;
    @EJB
    ClinicalFindingValueFacade clinicalFindingValueFacade;
    @EJB
    private UploadFacade uploadFacade;

//Controllers
    @Inject
    PdfController pdfController;
    @Inject
    com.divudi.bean.common.WebUserController webUserController;
    @Inject
    private PatientReportBean prBean;
    @Inject
    SessionController sessionController;
    @Inject
    StaffController staffController;
    @Inject
    TransferController transferController;
    @Inject
    ItemForItemController itemForItemController;
    @Inject
    private InvestigationItemController investigationItemController;
    @Inject
    CommonReportItemController commonReportItemController;
    @Inject
    ReportFormatController reportFormatController;
    @Inject
    private ApplicationController applicationController;
    @Inject
    private SecurityController securityController;
    @Inject
    PatientInvestigationController patientInvestigationController;
    @Inject
    PatientReportUploadController patientReportUploadController;
    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    LabTestHistoryController labTestHistoryController;

    //Class Variables
    String selectText = "";
    private String groupName;
    // Length of the PatientReportGroup.groupName column
    private static final int ORGANISM_NAME_MAX_LENGTH = 255;
    private PatientReportGroup organismToRename;
    private String organismNewName;
    /**
     * Error text for the "same organism name" dialog on the Microbiology page.
     */
    private String organismDuplicateMessage;
    private PatientInvestigation currentPtIx;
    private PatientReport currentPatientReport;
    /**
     * Texts of the pending approval note for the report link and customer view
     * pages. Set only when the report of that page is not approved.
     */
    private PendingReportNote pendingReportNote;
    /**
     * Report whose values {@link #loadedValues} holds.
     */
    private Long loadedValuesReportId;
    /**
     * Value id to value, as this session loaded or last saved the current
     * report. Used to detect values another session changed.
     */
    private Map<Long, String> loadedValues;
    private String receipientEmail;
    private PatientSample currentPatientSample;
    Investigation currentReportInvestigation;
    Investigation alternativeInvestigation;
    private PatientSampleComponant currentPatientSampleComponant;
    List<PatientReportItemValue> patientReportItemValues;
    List<PatientReportItemValue> patientReportItemValuesValues;
    List<PatientReportItemValue> patientReportItemValuesFlags;
    List<PatientReportItemValue> patientReportItemValuesDynamicLabels;
    List<PatientReportItemValue> patientReportItemValuesCalculations;
    List<PatientReport> customerReports = new ArrayList<>();
    List<PatientInvestigation> customerPis;
    InvestigationItem investigationItem;
    private List<Selectable> selectables = new ArrayList<>();
    private String encryptedPatientReportId;
    private String encryptedExpiary;
    private List<PatientReport> recentReportsOrderedByDoctor;
    private String smsNumber;
    private String smsMessage;
    private boolean showBackground = false;
    private ClinicalFindingValue clinicalFindingValue;
    private String comment;

    private boolean calculatedRequerd = false;

    public StreamedContent getReportAsPdf() {
        StreamedContent pdfSc = null;
        try {
            pdfSc = pdfController.createPdfForPatientReport(currentPatientReport);
        } catch (IOException e) {
            System.err.println("e = " + e);
        }
        return pdfSc;
    }

    public String navigateToViewPatientReport(PatientReport patientReport) {
        if (patientReport.getPatientInvestigation().getInvestigation().isCalculatedRequerd()) {
            if (patientReport.getApproved()) {
                calculatedRequerd = false;
            } else {
                calculatedRequerd = true;
            }
        } else {
            calculatedRequerd = false;
        }

        if (null == patientReport.getReportType()) {
            setCurrentPatientReport(patientReport);
            return patientReportPageFor(patientReport) + "?faces-redirect=true";
        } else {
            switch (patientReport.getReportType()) {
                case INTERFACE:
                case GENARATE:
                    setCurrentPatientReport(patientReport);
                    fillReportFormats(patientReport);
                    return patientReportPageFor(patientReport) + "?faces-redirect=true";
                case UPLOAD:
                    Upload u = loadUpload(patientReport);

                    if (u != null) {
                        patientReportUploadController.setReportUpload(u);
                    } else {
                        patientReportUploadController.setReportUpload(null);
                    }

                    patientReportUploadController.setPatientInvestigation(patientReport.getPatientInvestigation());
                    return "/lab/upload_patient_report?faces-redirect=true";
                default:
                    return "";
            }
        }
    }

    public Upload loadUpload(PatientReport pr) {
        String jpql = "select u "
                + " from Upload u "
                + " where u.retired=:ret"
                + " and u.patientReport=:pr"
                + " and u.patientReport.retired=:prr"
                + " and u.uploadType=:ut";

        Map params = new HashMap<>();
        params.put("ret", false);
        params.put("pr", pr);
        params.put("ut", UploadType.Lab_Report);
        params.put("prr", false);

        return uploadFacade.findFirstByJpql(jpql, params);
    }

    public void reloadPatientDetailsInReport() {
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("No Select Patient Report");
            return;
        }
        if (refuseIfValuesChangedElsewhere()) {
            return;
        }

        Patient pt = patientFacade.findWithoutCache(currentPatientReport.getPatientInvestigation().getPatient().getId());
        if (refuseWhenSexIsMissing(pt)) {
            return;
        }

        currentPatientReport.setPatientName(pt.getPerson().getNameWithTitle());
        currentPatientReport.setPatientAge(pt.getAgeOnBilledDate(dateForAge(currentPatientReport.getPatientInvestigation())));
        currentPatientReport.setPatientGender(pt.getPerson().getSex().getLabel());
        getFacade().edit(currentPatientReport);

        if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
            labTestHistoryController.addParientDetailsEditHistory(currentPtIx, currentPatientReport);
        }

        calculatedRequerd = true;

        Boolean updateDynamicLabel = false;

        if (currentPatientReport.getPatientReportItemValues() != null && !currentPatientReport.getPatientReportItemValues().isEmpty()) {

            for (PatientReportItemValue priv : currentPatientReport.getPatientReportItemValues()) {
                if (priv.getInvestigationItem().getIxItemType() == InvestigationItemType.DynamicLabel) {
                    priv.setStrValue(prBean.getPatientDynamicLabel(priv.getInvestigationItem(), pt));
                    updateDynamicLabel = true;
                }
            }

            if (updateDynamicLabel) {
                savePatientReportItemValues();
                if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                    labTestHistoryController.addReCalculateDynamicLabelHistory(currentPtIx, currentPatientReport);
                }
            }
        }

        if (currentPatientReport.getPatientInvestigation().getInvestigation().isCalculatedRequerd()) {
            calculatedRequerd = true;
        } else {
            calculatedRequerd = false;
        }

    }

    public String navigateToPrintPatientReport(PatientReport pr) {
        if (pr == null) {
            JsfUtil.addErrorMessage("No Select Patient Report");
            return "";
        }

        if (pr.getReportType() == null) {
            setCurrentPatientReport(pr);
            return "/lab/patient_report_print?faces-redirect=true";
        } else {
            switch (pr.getReportType()) {
                case INTERFACE:
                case GENARATE:
                    setCurrentPatientReport(pr);
                    return "/lab/patient_report_print?faces-redirect=true";
                case UPLOAD:
                    Upload currentReportUpload = loadUpload(pr);
                    patientReportUploadController.setReportUpload(currentReportUpload);
                    return "/lab/upload_patient_report_print?faces-redirect=true";
                default:
                    return "";
            }
        }

    }

    public String navigateToPrintPatientReportForInward(PatientReport pr) {
        if (pr == null) {
            JsfUtil.addErrorMessage("No Select Patient Report");
            return "";
        }

        if (pr.getReportType() == null) {
            setCurrentPatientReport(pr);
            return "/inward/inward_patient_report_print?faces-redirect=true";
        } else {
            switch (pr.getReportType()) {
                case INTERFACE:
                case GENARATE:
                    setCurrentPatientReport(pr);
                    return "/inward/inward_patient_report_print?faces-redirect=true";
                case UPLOAD:
                    Upload currentReportUpload = loadUpload(pr);
                    patientReportUploadController.setReportUpload(currentReportUpload);
                    return "/inward/inward_upload_patient_report_print?faces-redirect=true";
                default:
                    return "";
            }
        }

    }

    public String navigateToPrintPatientReportForCourier(PatientReport pr) {
        if (pr == null) {
            JsfUtil.addErrorMessage("No Select Patient Report");
            return "";
        }

        if (pr.getReportType() == null) {
            setCurrentPatientReport(pr);
            return "/collecting_centre/courier/patient_report_print?faces-redirect=true";
        } else {
            switch (pr.getReportType()) {
                case INTERFACE:
                case GENARATE:
                    setCurrentPatientReport(pr);
                    return "/collecting_centre/courier/patient_report_print?faces-redirect=true";
                case UPLOAD:
                    Upload currentReportUpload = loadUpload(pr);
                    patientReportUploadController.setReportUpload(currentReportUpload);
                    return "/collecting_centre/courier/upload_patient_report_print?faces-redirect=true";
                default:
                    return "";
            }
        }

    }

    public String searchRecentReportsOrderedByMyself() {
        Doctor doctor;
        String j = "Select r from PatientReport r "
                + " where r.patientInvestigation.billItem.bill.referredBy=:doc "
                + " and r.approved=:app "
                + " order by r.approveAt";
        Map m = new HashMap();
        if (getSessionController()
                .getLoggedUser().getStaff() instanceof Doctor) {
            doctor = (Doctor) getSessionController().getLoggedUser().getStaff();
        } else {
            JsfUtil.addErrorMessage("You are NOT a Doctor. Only Doctors can view recent Investigations you order.");
            recentReportsOrderedByDoctor = null;
            return "";
        }
        m.put("doc", doctor);
        m.put("app", true);
        recentReportsOrderedByDoctor = getFacade().findByJpql(j, m, 100);
        if (false) {
            PatientReport r = new PatientReport();
            r.getApproved();
            r.getPatientInvestigation().getBillItem().getBill().getReferredBy();
            r.getApproveAt();
        }

        return "/mobile/recent_reports_ordered_by_mysqlf";
    }

    public void preparePatientReportByIdForRequests() {
        currentPatientReport = null;
        currentPtIx = null;
        pendingReportNote = null;
        rememberLoadedValues();
        if (encryptedPatientReportId == null) {
            return;
        }
        if (encryptedPatientReportId.startsWith("hmac.")) {
            // New HMAC-SHA256 path — token embeds both report ID and expiry
            String hmacKey = sessionController.getApplicationPreference().getEncrptionKey();
            if (hmacKey == null || hmacKey.trim().isEmpty()) {
                return;
            }
            long[] decoded = securityController.decodeBillToken(SecurityController.LINK_REPORT, encryptedPatientReportId, hmacKey);
            if (decoded == null) {
                return;
            }
            if (new Date().getTime() > decoded[1]) {
                return; // link expired
            }
            PatientReport report = getFacade().find(decoded[0]);
            if (report == null) {
                return;
            }
            if (!Boolean.TRUE.equals(report.getApproved())) {
                pendingReportNote = new PendingReportNote(report);
                return;
            }
            currentPatientReport = report;
            rememberLoadedValues();
        }
        // Legacy jasypt-encrypted links (fixed key, issue #19863) are no longer
        // accepted. Their 1-month TTL lapsed after 2026-07-09, so none remain
        // valid, and the fixed key is public in the repository. A non-HMAC token
        // now resolves to no report (see #25249).
    }

    public void preparePatientReportByIdForRequestsWithoutExpiary() {
        // Historically decrypted the id with the fixed public jasypt key and no
        // expiry, so any report could be opened without signing in (#25249).
        // Now hardened to accept only signed, self-expiring HMAC tokens.
        preparePatientReportByIdForRequests();
    }

    public void preparePatientReportForReportLink() {
        // Accepts only the signed, self-expiring HMAC token. The older
        // alphanumeric id encoding did not depend on the key for digits, so
        // it is no longer accepted.
        preparePatientReportByIdForRequests();
        setShowBackground(true);
    }

    /**
     * Keeps the current report for a customer view page only while it is
     * approved. If it is not, the page gets the pending approval note.
     */
    public void prepareReportForCustomerView() {
        if (currentPatientReport == null) {
            return;
        }
        pendingReportNote = null;
        if (Boolean.TRUE.equals(currentPatientReport.getApproved())
                && isPatientReportApprovedInDatabase(currentPatientReport)) {
            return;
        }
        pendingReportNote = new PendingReportNote(currentPatientReport);
        currentPatientReport = null;
        currentPtIx = null;
        rememberLoadedValues();
    }

    public PendingReportNote getPendingReportNote() {
        return pendingReportNote;
    }

    private String reportLinkToken(PatientReport r) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.MONTH, 1);
        String token = getSecurityController().createBillToken(SecurityController.LINK_REPORT, r.getId(), c.getTime(), getSecurityController().obtainHmacSigningKey(sessionController));
        try {
            return URLEncoder.encode(token, "UTF-8");
        } catch (UnsupportedEncodingException ex) {
            return token;
        }
    }

    public List<PatientReport> patientReports(PatientInvestigation pi) {
        String j = "select r from PatientReport r "
                + " where r.patientInvestigation=:pi "
                + " and r.retired =:ret ";
        Map m = new HashMap();
        m.put("pi", pi);
        m.put("ret", false);
        return getFacade().findByJpql(j, m);
    }

    public List<PatientReport> allPatientReports(PatientInvestigation pi) {
        String j = "select r from PatientReport r "
                + " where r.patientInvestigation=:pi ";
        Map m = new HashMap();
        m.put("pi", pi);
        return getFacade().findByJpql(j, m);
    }

    public List<PatientReport> allPatientReportsInBill(Bill bill) {
        String j = "select r from PatientReport r "
                + " where r.patientInvestigation.billItem.bill=:bi "
                + " and r.retired =:ret";
        Map m = new HashMap();
        m.put("bi", bill);
        m.put("ret", false);
        return getFacade().findByJpql(j, m);
    }

    public List<PatientReport> approvedPatientReports(PatientInvestigation pi) {
        String j = "select r from PatientReport r "
                + " where r.patientInvestigation=:pi"
                + " and r.returned =:ret";
        Map m = new HashMap();
        m.put("pi", pi);
        m.put("ret", false);
        return getFacade().findByJpql(j, m);
    }

    public List<PatientReport> approvedPatientReportList(Investigation i) {
        String j = "select r from PatientReport r "
                + " where r.patientInvestigation.investigation=:ins"
                + " and r.approved =:approved "
                + " and r.retired =:ret";
        Map m = new HashMap();
        m.put("ins", i);
        m.put("ret", false);
        m.put("approved", true);
        return getFacade().findByJpql(j, m);
    }

    public int approvedPatientReportCount(PatientInvestigation pi) {
        int reportCount = 0;
        reportCount = approvedPatientReports(pi).size();
        return reportCount;
    }

    public void sendEmail() {

//        if (getCurrentPatientReport().getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getEmail() == null) {
//            JsfUtil.addErrorMessage("Email not given");
//            return;
//        }
//        if (!CommonController.isValidEmail(getCurrentPatientReport().getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getEmail())) {
//            JsfUtil.addErrorMessage("Given email is NOT valid.");
//            return;
//        }
//
//        boolean sent = getEmailManagerEjb().sendEmail(
//                getCurrentPatientReport().getApproveInstitution().getEmailSendingUsername(),
//                getCurrentPatientReport().getApproveInstitution().getEmailSendingPassword(),
//                getCurrentPatientReport().getApproveInstitution().getEmail(),
//                getCurrentPatientReport().getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getEmail(),
//                getCurrentPatientReport().getPatientInvestigation().getInvestigation().getName() + " Results",
//                emailMessageBody(currentPatientReport),
//                createPDFAndSaveAsaFile());
//
//        if (sent) {
//            JsfUtil.addSuccessMessage("Email Sent");
//        } else {
//            JsfUtil.addErrorMessage("Email Sending Failed");
//        }
    }
//
//    public void sendEmailOld() {
//
//        final String username = getCurrentPatientReport().getPatientInvestigation().getBillItem().getItem().getDepartment().getInstitution().getEmailSendingUsername();
//        final String password = getCurrentPatientReport().getPatientInvestigation().getBillItem().getItem().getDepartment().getInstitution().getEmailSendingPassword();
//
//        Properties props = new Properties();
//        props.put("mail.smtp.starttls.enable", "true");
//        props.put("mail.smtp.auth", "true");
//        props.put("mail.smtp.host", "smtp.gmail.com");
//        props.put("mail.smtp.port", "587");
////        Authenticator auth = new SMTPAuthenticator();
//        Session session = Session.getInstance(props,
//                new javax.mail.Authenticator() {
//            protected PasswordAuthentication getPasswordAuthentication() {
//                return new PasswordAuthentication(username, password);
//            }
//        });
//
//        try {
//            Message message = new MimeMessage(session);
//            message.setFrom(new InternetAddress(getCurrentPatientReport().getPatientInvestigation().getBillItem().getBill().getToDepartment().getInstitution().getEmailSendingUsername()));
//            message.setRecipients(Message.RecipientType.TO,
//                    InternetAddress.parse(getCurrentPatientReport().getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getEmail()));
//            message.setSubject(getCurrentPatientReport().getPatientInvestigation().getInvestigation().getName() + " Results");
////            message.setText("Dear " + getCurrentPatientReport().getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getNameWithTitle()
////                    + ",\n\n Please find the results of your " + getCurrentPatientReport().getPatientInvestigation().getInvestigation().getName() + ".");
//
//            message.setContent(emailMessageBody(currentPatientReport), "text/html; charset=utf-8");
//            //3) create MimeBodyPart object and set your message text
//            BodyPart msbp1 = new MimeBodyPart();
//            msbp1.setText("Final Lab report of patient");
//
//            //4) create new MimeBodyPart object and set DataHandler object to this object
//            MimeBodyPart msbp2 = new MimeBodyPart();
////            createHtmlFile();
//            DataSource source = new FileDataSource(createPDFAndSaveAsaFile());
//            msbp2.setDataHandler(new DataHandler(source));
//            msbp2.setFileName("/tmp/report" + getCurrentPatientReport().getId() + ".pdf");
//
//            //5) create Multipart object and add Mimdler(soeBodyPart objects to this object
//            Multipart multipart = new MimeMultipart();
//            multipart.addBodyPart(msbp1);
//            multipart.addBodyPart(msbp2);
//
//            //6) set the multiplart object to the message object
//            message.setContent(multipart);
//
//            Transport.send(message);
//
//            JsfUtil.addSuccessMessage("Email Sent SUccessfully");
//
//        } catch (MessagingException e) {
//            JsfUtil.addErrorMessage("Error. " + e.getMessage());
//        } catch (Exception e) {
//            JsfUtil.addErrorMessage("Error. " + e.getMessage());
//        }
//
//    }

    public void addTemplateToReport() {
        if (investigationItem == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (selectables == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        if (currentPatientReport.getTemplateItem() == null) {
            JsfUtil.addErrorMessage("Error");
            return;
        }
        String finalText = investigationItem.getHtmltext();
        for (Selectable s : selectables) {

            String patternStart = "#{";
            String patternEnd = "}";
            String toBeReplaced;

            toBeReplaced = patternStart + s.getFullText() + patternEnd;

            finalText = finalText.replace(toBeReplaced, s.getSelectedValue());
        }

        currentPatientReport.getTemplateItem().setLobValue(finalText);
    }

    public void toAddNewTemplate() {
        if (investigationItem == null) {
            JsfUtil.addErrorMessage("Select a template first");
            return;
        }

        selectables = new ArrayList<>();

        String patternStart = "#{";
        String patternEnd = "}";
        String regexString = Pattern.quote(patternStart) + "(.*?)" + Pattern.quote(patternEnd);

        String text = investigationItem.getHtmltext();

        Pattern p = Pattern.compile(regexString);
        Matcher m = p.matcher(text);
        List<String> strBlocks = new ArrayList<>();

        while (m.find()) {
            String block = m.group(1);
            if (!block.trim().equals("")) {
                Selectable s = new Selectable();

                s.setFullText(block);

                if (block.contains("|")) {
                    String[] blockParts = block.split("\\|");
                    boolean hasOptions = false;
                    for (int i = 0; i < blockParts.length; i++) {
                        if (i == 0) {
                            s.setName(blockParts[i]);
                        } else {
                            s.getOptions().add(blockParts[i]);
                            hasOptions = true;
                        }
                    }

                    s.setInputText(false);
                    s.setSelectOneMenu(true);

                } else {
                    s.setName(block);
                    s.setInputText(true);
                    s.setSelectOneMenu(false);
                }
                selectables.add(s);
            }
        }

    }

    public List<PatientInvestigation> getCustomerPis() {
        return customerPis;
    }

    public void setCustomerPis(List<PatientInvestigation> customerPis) {
        this.customerPis = customerPis;
    }

    public String fillPatientReports() {
        String sql;
        Map m = new HashMap();
        m.put("phone", getSessionController().getPhoneNo());
        m.put("billno", getSessionController().getBillNo().toUpperCase());
        sql = "select pr from PatientInvestigation pr where pr.retired=false and "
                + "(pr.billItem.bill.patient.person.phone)=:phone and "
                + " ((pr.billItem.bill.insId)=:billno or (pr.billItem.bill.deptId)=:billno)  "
                + "order by pr.id desc ";
        customerPis = getPiFacade().findByJpql(sql, m, 50);
        return "/reports_list";
    }

    public String patientReportSearch() {
        if (currentPatientReport == null || currentPatientReport.getPatientInvestigation() == null || currentPatientReport.getPatientInvestigation().getPatient() == null) {
            return "";
        }
        getTransferController().setPatient(currentPatientReport.getPatientInvestigation().getPatient());
        return "/lab/search_for_reporting_patient";
    }

    public String lastPatientReport(PatientInvestigation pi) {
        if (pi == null) {
            currentPatientReport = null;
            return "";
        }
        Investigation ix;
        ix = (Investigation) pi.getInvestigation().getReportedAs();
        currentReportInvestigation = ix;
        currentPtIx = pi;
        String sql;
        Map m = new HashMap();
        sql = "select r from PatientReport r where r.patientInvestigation=:pi and r.retired=false order by r.id desc";
        m.put("pi", pi);
        PatientReport r = getFacade().findFirstByJpql(sql, m);

        if (r == null) {
            if (refuseWhenSexIsMissing(pi)) {
                return "";
            }
//            if (ix.getReportType()==InvestigationReportType.Microbiology ) {
            if (ix.getReportType() == InvestigationReportType.Microbiology) {
                r = createNewMicrobiologyReport(pi, ix);
            } else {
                r = createNewPatientReport(pi, ix);
            }
            getCommonReportItemController().setCategory(ix.getReportFormat());
        } else {
            getCommonReportItemController().setCategory(currentReportInvestigation.getReportFormat());
        }
        currentPatientReport = r;
        rememberLoadedValues();
        if (currentPatientReport != null && currentPatientReport.getApproveUser() != null) {
            getStaffController().setCurrent(currentPatientReport.getApproveUser().getStaff());
        } else {
            getStaffController().setCurrent(null);
        }
        return patientReportPageFor(currentPatientReport);
    }

    public List<PatientReportItemValue> getPatientReportItemValues() {
        String sql = "Select v from PatientReportItemValue v where v.patientReport=:r "
                + " order by v.investigationItem.cssTop";
        Map m = new HashMap();
        m.put("r", getCurrentPatientReport());
        patientReportItemValues = getPirivFacade().findByJpql(sql, m);
        // getPirivFacade
        return patientReportItemValues;
    }

    public StaffController getStaffController() {
        return staffController;
    }

    public void setStaffController(StaffController staffController) {
        this.staffController = staffController;
    }

    /** Set while a formula is built when it reads a calculated item that has no valid value. */
    private boolean calculationDependencyBlank;

    private double findPtReportItemVal(InvestigationItem ii) {
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("No Report to calculate");
            return 0;
        }
        if (currentPatientReport.getPatientReportItemValues() == null) {
            JsfUtil.addErrorMessage("Report Items values is null");
            return 0;
        }
        if (currentPatientReport.getPatientReportItemValues().isEmpty()) {
            JsfUtil.addErrorMessage("Report Items values is empty");
            return 0;
        }

        for (PatientReportItemValue priv : currentPatientReport.getPatientReportItemValues()) {
            if (priv != null) {
                if (Objects.equals(priv.getInvestigationItem().getId(), ii.getId())) {
                    if (priv.getDoubleValue() == null) {
                        if (priv.getInvestigationItem().getIxItemType() == InvestigationItemType.Calculation) {
                            calculationDependencyBlank = true;
                        }
                        return 0.0;
                    }
                    return priv.getDoubleValue();
                }
            }
        }
        return 0.0;
    }

    private double findPtReportItemVal(String nameOfIxItem) {
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("No Report to calculate");
            return 0;
        }
        if (currentPatientReport.getPatientReportItemValues() == null) {
            JsfUtil.addErrorMessage("Report Items values is null");
            return 0;
        }
        if (currentPatientReport.getPatientReportItemValues().isEmpty()) {
            JsfUtil.addErrorMessage("Report Items values is empty");
            return 0;
        }
        for (PatientReportItemValue priv : currentPatientReport.getPatientReportItemValues()) {
            if (priv != null) {
                if (Objects.equals(priv.getInvestigationItem().getName(), nameOfIxItem)) {
                    if (priv.getDoubleValue() == null) {
                        if (priv.getInvestigationItem().getIxItemType() == InvestigationItemType.Calculation) {
                            calculationDependencyBlank = true;
                        }
                        return 0.0;
                    }
                    return priv.getDoubleValue();
                }
            }
        }
        return 0.0;
    }

    public void calculate() {
        Date startTime = new Date();
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("No Report to calculate");
            return;
        }
        if (currentPatientReport.getPatientReportItemValues() == null) {
            JsfUtil.addErrorMessage("Report Items values is null");
            return;
        }
        if (currentPatientReport.getPatientReportItemValues().isEmpty()) {
            JsfUtil.addErrorMessage("Report Items values is empty");
            return;
        }
        if (refuseIfValuesChangedElsewhere()) {
            return;
        }
        List<PatientReportItemValue> values = currentPatientReport.getPatientReportItemValues();

        // Pass 1: convert every typed (non-calculated) value to its number, so formulas can read them in any order.
        int calculatedCount = 0;
        for (PatientReportItemValue priv : values) {
            if (priv.getInvestigationItem().getIxItemType() == InvestigationItemType.Calculation) {
                calculatedCount++;
                continue;
            }
            applyTypedValue(priv);
        }

        // Pass 2: evaluate calculated items until no calculated value changes (calculations may use later calculations).
        // A chain of N calculations needs N passes to settle plus one to confirm nothing changed.
        Set<PatientReportItemValue> failedCalculations = new LinkedHashSet<>();
        Set<PatientReportItemValue> changedInLastPass = new LinkedHashSet<>();
        int maxPasses = Math.max(1, calculatedCount) + 1;
        for (int pass = 0; pass < maxPasses; pass++) {
            changedInLastPass.clear();
            for (PatientReportItemValue priv : values) {
                if (priv.getInvestigationItem().getIxItemType() == InvestigationItemType.Calculation) {
                    if (evaluateCalculation(priv, failedCalculations)) {
                        changedInLastPass.add(priv);
                    }
                }
            }
            if (changedInLastPass.isEmpty()) {
                break;
            }
        }
        // Values that still change after the last pass (circular formulas) are not stored as results.
        for (PatientReportItemValue priv : changedInLastPass) {
            priv.setDoubleValue(null);
            priv.setStrValue("");
            failedCalculations.remove(priv);
            JsfUtil.addErrorMessage("Calculation did not settle for " + priv.getInvestigationItem().getName());
        }
        // Report each failed calculation once, after the final pass.
        for (PatientReportItemValue priv : failedCalculations) {
            JsfUtil.addErrorMessage("Calculation failed for " + priv.getInvestigationItem().getName());
        }

        // Pass 3: flags, then save each value once.
        for (PatientReportItemValue priv : values) {
            if (priv.getInvestigationItem().getIxItemType() == InvestigationItemType.Flag) {
                priv.setStrValue(findFlagValue(priv));
            }
            try {
                getPirivFacade().edit(priv);
                // Only a saved row moves forward; a failed row keeps its loaded value.
                rememberSavedValue(priv);
            } catch (Exception e) {
                System.err.println("e = " + e.getMessage());
            }
        }
        if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
            labTestHistoryController.addCalculateHistory(currentPtIx, currentPatientReport);
        }

        if (currentPatientReport.getPatientInvestigation().getInvestigation().isCalculatedRequerd()) {
            calculatedRequerd = false;
        } else {
            calculatedRequerd = false;
        }

    }

    /**
     * Parses typed result text to a number; returns null when it is not a
     * plain number (empty, "&lt;0.001", "&gt;100", text). Commas are removed.
     */
    static Double parseTypedNumber(String text) {
        String typed = text == null ? "" : text.replace(",", "").trim();
        try {
            double parsed = Double.parseDouble(typed);
            if (!Double.isNaN(parsed) && !Double.isInfinite(parsed)) {
                return parsed;
            }
        } catch (NumberFormatException e) {
            // not a number
        }
        return null;
    }

    static void applyTypedValue(PatientReportItemValue priv) {
        if (!priv.getTextWithoutNumber().isEmpty()) {
            // A text result (for example "<2.3") stays as it is; without this it becomes 0.0
            return;
        }
        InvestigationItem item = priv.getInvestigationItem();
        boolean hasFormat = item.getFormatString() != null && !item.getFormatString().trim().isEmpty();
        if (item.getIxItemValueType() == InvestigationItemValueType.Varchar) {
            Double typedNumber = parseTypedNumber(priv.getStrValue());
            if (hasFormat) {
                if (typedNumber != null) {
                    // Numeric result: format the text and keep the number
                    priv.setStrValue(CommonFunctions.formatNumber(typedNumber, item.getFormatString()));
                    priv.setDoubleValue(typedNumber);
                } else {
                    // Non-numeric result (e.g. "<0.001", ">100", empty): keep the text as typed, number is 0
                    priv.setDoubleValue(0.0);
                }
            } else {
                // No format string: keep the text unchanged; formulas and flags read the number
                // of the current text, or none when the text is not a plain number (e.g. "<0.001", empty)
                priv.setDoubleValue(typedNumber);
            }
        } else if (hasFormat && item.getIxItemValueType() == InvestigationItemValueType.Double) {
            Double numberWithLargeNumberOfDecimals = priv.getDoubleValue();
            if (numberWithLargeNumberOfDecimals != null) {
                Double numberWithFormatter = CommonFunctions.formatDouble(numberWithLargeNumberOfDecimals, item.getFormatString());
                priv.setDoubleValue(numberWithFormatter);
                priv.setStrValue(numberWithFormatter + "");
            } else if (parseTypedNumber(priv.getStrValue()) != null) {
                // The user cleared the number: flags and charts must not read its old text
                priv.setStrValue(null);
            }
        }
    }

    /**
     * Evaluates one calculated item; returns true when its stored value changed.
     */
    private boolean evaluateCalculation(PatientReportItemValue priv, Set<PatientReportItemValue> failedCalculations) {
        calculationDependencyBlank = false;
        failedCalculations.remove(priv);
        Double oldDouble = priv.getDoubleValue();
        String oldStr = priv.getStrValue();
        String sql = "select i "
                + " from IxCal i "
                + " where (i.retired=false or i.retired is null) "
                + " and i.calIxItem = :iii "
                + " order by i.id";
        Map m = new HashMap();
        m.put("iii", priv.getInvestigationItem());
        List<IxCal> ixCals = getIxCalFacade().findByJpql(sql, m);
        double result = 0;
        String resultStr = "";
        String calString = "";

        String baseJs = null;
        for (IxCal c : ixCals) {
            if (c.getCalculationType() == CalculationType.JavaScript) {
                baseJs = c.getJavascript();
                break;
            }
            if (c.getCalculationType() == CalculationType.Constant) {
                calString = calString + c.getConstantValue();
            }
            if (c.getCalculationType() == CalculationType.GenderDependentConstant) {
                if (currentPatientReport.getPatientInvestigation().getPatient().getPerson().getSex() == Sex.Male) {
                    calString = calString + c.getMaleConstantValue();
                } else {
                    calString = calString + c.getFemaleConstantValue();
                }
            }
            if (c.getCalculationType() == CalculationType.Value) {
                calString = calString + " " + findPtReportItemVal(c.getValIxItem()) + " ";
            }

            if (c.getCalculationType() == CalculationType.Addition) {
                calString = calString + " + ";
            }

            if (c.getCalculationType() == CalculationType.Substraction) {
                calString = calString + " - ";
            }

            if (c.getCalculationType() == CalculationType.Multiplication) {
                calString = calString + " * ";
            }

            if (c.getCalculationType() == CalculationType.Devision) {
                calString = calString + " / ";
            }

            if (c.getCalculationType() == CalculationType.OpeningBracket) {
                calString = calString + " ( ";
            }

            if (c.getCalculationType() == CalculationType.ClosingBracket) {
                calString = calString + " ) ";
            }

            if (c.getCalculationType() == CalculationType.Power) {
                calString = calString + "Math.pow";
            }

            if (c.getCalculationType() == CalculationType.Comma) {
                calString = calString + ",";
            }

            if (c.getCalculationType() == CalculationType.AgeInDays) {
                calString = calString + currentPatientReport.getPatientInvestigation().getPatient().getAgeDays();
            }
            if (c.getCalculationType() == CalculationType.AgeInMonths) {
                calString = calString + currentPatientReport.getPatientInvestigation().getPatient().getAgeMonths();
            }
            if (c.getCalculationType() == CalculationType.AgeInYears) {
                calString = calString + currentPatientReport.getPatientInvestigation().getPatient().getAgeYears();
            }
        }
        if (baseJs != null) {
            calString = generateModifiedJavascriptFromBaseJavaScript(currentPatientReport, baseJs);
        }

        if (calculationDependencyBlank) {
            // An input is a calculated item that has no valid value (failed or not yet calculated): leave this blank, not 0
            priv.setDoubleValue(null);
            priv.setStrValue("");
            return oldDouble != null || !Objects.equals(oldStr, "");
        }

        ScriptEngineManager mgr = new ScriptEngineManager();
        ScriptEngine engine = mgr.getEngineByName("JavaScript");
        Object resultObj;
        try {
            resultObj = engine.eval(calString);
            if (resultObj == null) {
                result = 0.0;
                resultStr = "";
            } else if (resultObj instanceof String) {
                resultStr = (String) resultObj;
            } else if (resultObj instanceof Number) {
                result = ((Number) resultObj).doubleValue();
                resultStr = result + "";
            } else {
                result = 0.0;
                resultStr = "";
            }

        } catch (Exception ex) {
            Logger.getLogger(PatientReportController.class
                    .getName()).log(Level.SEVERE, null, ex);
            result = 0.0;
        }
        if (Double.isNaN(result) || Double.isInfinite(result)) {
            // Never store NaN or Infinity (e.g. division by an input that is still empty)
            failedCalculations.add(priv);
            priv.setDoubleValue(null);
            priv.setStrValue("");
            return !Objects.equals(oldDouble, null) || !Objects.equals(oldStr, "");
        }

        priv.setDoubleValue(result);
        priv.setStrValue(resultStr);
        return !Objects.equals(oldDouble, priv.getDoubleValue()) || !Objects.equals(oldStr, priv.getStrValue());
    }

    private String generateModifiedJavascriptFromBaseJavaScript(PatientReport pr, String baseJs) {
        String modifiedJs = "";
        if (pr == null) {
            return modifiedJs;
        }
        if (baseJs == null || baseJs.isEmpty()) {
            return modifiedJs;
        } else {
            modifiedJs = baseJs;
        }

        if (pr.getPatientInvestigation() == null) {
            return modifiedJs;
        }
        // A test with no bill has its patient only on the investigation.
        Bill bill = billOf(pr.getPatientInvestigation());
        Patient patient = bill != null ? bill.getPatient() : pr.getPatientInvestigation().getPatient();
        if (patient == null) {
            return modifiedJs;
        }

        String sex = patient.getPerson().getSex() == Sex.Male ? "male" : "female";
        int ageInYears = patient.getPerson().getAgeYearsComponent();

        Pattern pattern = Pattern.compile("\\{\\{[^}]+\\}\\}");
        Matcher matcher = pattern.matcher(modifiedJs);

        while (matcher.find()) {
            String placeholder = matcher.group();
            String placeholderWithoutBraces = placeholder.substring(2, placeholder.length() - 2); // Remove double braces for matching

            if ("sex".equalsIgnoreCase(placeholderWithoutBraces)) {
                modifiedJs = modifiedJs.replace(placeholder, sex);
            } else if ("age".equalsIgnoreCase(placeholderWithoutBraces)) {
                modifiedJs = modifiedJs.replace(placeholder, String.valueOf(ageInYears));
            } else {
                double reportItemValue = findPtReportItemVal(placeholderWithoutBraces);
                modifiedJs = modifiedJs.replace(placeholder, String.valueOf(reportItemValue));
            }
        }

        return modifiedJs;
    }

    private PatientReportItemValue findItemValue(PatientReport pr, InvestigationItem ii) {
        PatientReportItemValue iv = null;

        if (pr != null && ii != null) {
            for (PatientReportItemValue v : pr.getPatientReportItemValues()) {
                if (v.getInvestigationItem().equals(ii)) {
                    iv = v;
                } else {
                }
            }
        }
        return iv;
    }

    private String findFlagValue(PatientReportItemValue v) {
        Map m = new HashMap();
        String sql;
        m.put("s", v.getPatient().getPerson().getSex());
        m.put("f", v.getInvestigationItem());
//        m.put("a", v.getPatient().getAgeInDays());

        sql = "Select f from TestFlag f where f.retired=false and f.investigationItemOfFlagType=:f and f.sex=:s order by f.orderNo";
        List<TestFlag> fs = getTestFlagFacade().findByJpql(sql, m);
        
        for (TestFlag f : fs) {

            Long a = v.getPatient().getAgeInDays();

            if (f.getFromAge() <= a && f.getToAge() >= a) {

                PatientReportItemValue val = findItemValue(currentPatientReport, f.getInvestigationItemOfValueType());
                if (val == null) {
                    continue;
                }
                Double d = val.getDoubleValue();
                
                if (d == null || d == 0) {
                    try {
                        String strValue = val.getStrValue() == null ? "" : val.getStrValue().trim();
                        if (NumberUtils.isNumber(strValue)) {
                            d = Double.parseDouble(strValue);
                        } else if (!strValue.isEmpty()) {
                            if (f.getMaxPossibleValue() != null && f.getMaxPossibleValue().trim().equalsIgnoreCase(strValue)) {
                                return f.getHighMessage();
                            }
                            if (f.getMinPossibleValue() != null && f.getMinPossibleValue().trim().equalsIgnoreCase(strValue)) {
                                return f.getLowMessage();
                            }
                            // Non-numeric text that matches neither Min nor Max Possible Value: try later rules; no flag if none match
                            continue;
                        } else {
                            d = 0.0;
                        }

                    } catch (NumberFormatException e) {
                        d = 0.0;
                    }
                }

                if (f.getFromVal() > d) {
                    return f.getLowMessage();
                } else if (f.getToVal() < d) {
                    return f.getHighMessage();
                } else {
                    return f.getFlagMessage();
                }
            }
        }
        return "";
    }

    public IxCalFacade getIxCalFacade() {
        return ixCalFacade;
    }

    public void setIxCalFacade(IxCalFacade ixCalFacade) {
        this.ixCalFacade = ixCalFacade;
    }

    public Investigation getAlternativeInvestigation() {
        return alternativeInvestigation;
    }

    public void setAlternativeInvestigation(Investigation alternativeInvestigation) {
        PatientInvestigation pi = new PatientInvestigation();
        this.alternativeInvestigation = alternativeInvestigation;
    }

    public void onCellEdit(CellEditEvent event) {
        try {
        } catch (Exception e) {
            JsfUtil.addErrorMessage(e.getMessage());
        }
    }

    public ItemForItemController getItemForItemController() {
        return itemForItemController;
    }

    public void setItemForItemController(ItemForItemController itemForItemController) {
        this.itemForItemController = itemForItemController;
    }

    public Investigation getCurrentReportInvestigation() {
        return currentReportInvestigation;
    }

    public void setCurrentReportInvestigation(Investigation currentReportInvestigation) {
        this.currentReportInvestigation = currentReportInvestigation;
    }

    public PatientReportItemValueFacade getPirivFacade() {
        return pirivFacade;
    }

    public void setPirivFacade(PatientReportItemValueFacade pirivFacade) {
        this.pirivFacade = pirivFacade;
    }

    public PatientInvestigationItemValueFacade getPiivFacade() {
        return piivFacade;
    }

    public void setPiivFacade(PatientInvestigationItemValueFacade piivFacade) {
        this.piivFacade = piivFacade;
    }

    public PatientInvestigationFacade getPiFacade() {
        return piFacade;
    }

    public void setPiFacade(PatientInvestigationFacade piFacade) {
        this.piFacade = piFacade;
    }

    public void savePatientReportItemValues() {
        if (refuseIfValuesChangedElsewhere()) {
            return;
        }
        saveItemValuesOfCurrentReport();
    }

    private void saveItemValuesOfCurrentReport() {
        if (currentPatientReport != null && currentPatientReport.getPatientReportItemValues() != null) {
            for (PatientReportItemValue v : currentPatientReport.getPatientReportItemValues()) {
                preserveMultipleSpacesInRichTextMemo(v);
                pirivFacade.edit(v);
                // Record each row as soon as it is saved, so a later row that fails
                // does not leave saved rows looking changed by another session.
                rememberSavedValue(v);
            }
        }

        if (currentPatientReport.getPatientInvestigation().getInvestigation().isCalculatedRequerd()) {
            calculatedRequerd = true;
        } else {
            calculatedRequerd = false;
        }

    }

    /**
     * Rich-text memo results (entered through the Quill Text Editor, e.g. the
     * microbiology memo box) are stored as HTML. Quill collapses runs of ASCII
     * spaces down to a single space when it re-loads that HTML into the editor,
     * so the extra spacing a user typed is lost on the next edit. To keep it,
     * convert the 2nd and each subsequent space of every run into a
     * non-breaking space (&nbsp;), which Quill preserves on reload. &nbsp;
     * renders as an ordinary space in both the editor and the print view.
     * <p>
     * Only values that contain HTML tags are touched, so plain-textarea memos
     * (e.g. the grouped antibiotic memo) are left exactly as entered. The
     * conversion is idempotent because &nbsp; is not an ASCII space.
     */
    private void preserveMultipleSpacesInRichTextMemo(PatientReportItemValue v) {
        if (v == null || v.getInvestigationItem() == null) {
            return;
        }
        if (v.getInvestigationItem().getIxItemValueType() != InvestigationItemValueType.Memo) {
            return;
        }
        String lob = v.getLobValue();
        if (lob == null || lob.indexOf('<') < 0) {
            return; // plain text (not from the Text Editor) - leave untouched
        }
        // Replace each space that immediately follows another space with a
        // non-breaking space, preserving the run length while still allowing
        // the line to wrap at the first (normal) space.
        String preserved = lob.replaceAll("(?<= ) ", "&nbsp;");
        if (!preserved.equals(lob)) {
            v.setLobValue(preserved);
        }
    }

    public void savePatientReport() {
        if (currentPatientReport == null || currentPtIx == null) {
            JsfUtil.addErrorMessage("Nothing to save");
            return;
        }
        if (refuseIfValuesChangedElsewhere()) {
            return;
        }

        getCurrentPtIx().setDataEntered(true);
        currentPtIx.setDataEntryAt(Calendar.getInstance().getTime());
        currentPtIx.setDataEntryUser(getSessionController().getLoggedUser());
        currentPtIx.setDataEntryDepartment(getSessionController().getDepartment());

        currentPatientReport.setDataEntered(Boolean.TRUE);

        currentPatientReport.setDataEntryAt(Calendar.getInstance().getTime());
        currentPatientReport.setDataEntryDepartment(getSessionController().getLoggedUser().getDepartment());
        currentPatientReport.setDataEntryInstitution(getSessionController().getLoggedUser().getInstitution());
        currentPatientReport.setDataEntryUser(getSessionController().getLoggedUser());

        currentPatientReport.setPrinted(false);
        currentPatientReport.setPrintingUser(null);

        updateTemplate();

        saveItemValuesOfCurrentReport();

        getFacade().edit(currentPatientReport);
        getPiFacade().edit(currentPtIx);

        if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
            labTestHistoryController.addDataEnterHistory(currentPtIx, currentPatientReport);
        }

        if (currentPatientReport.getPatientInvestigation().getInvestigation().isCalculatedRequerd()) {
            calculatedRequerd = true;
        } else {
            calculatedRequerd = false;
        }

        JsfUtil.addSuccessMessage("Saved");
    }

    public void removePatientReport() {

        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("No Patient Report");
            return;
        }
        if (comment == null || comment.trim() == null) {
            JsfUtil.addErrorMessage("Add Comment");
            return;
        }

        currentPatientReport.setRetireComments(comment);
        currentPatientReport.setRetired(Boolean.TRUE);
        currentPatientReport.setRetiredAt(Calendar.getInstance().getTime());
        currentPatientReport.setRetirer(getSessionController().getLoggedUser());

        if (currentPatientReport.getReportType() == ReportType.UPLOAD) {
            Upload currentReportUpload = patientReportUploadController.loadUploads(currentPatientReport);

            if (currentReportUpload != null) {
                currentReportUpload.setRetireComments(comment);
                currentReportUpload.setRetired(true);
                currentReportUpload.setRetiredAt(new Date());
                currentReportUpload.setRetirer(sessionController.getLoggedUser());
                uploadFacade.create(currentReportUpload);
            }
        }

        if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
            labTestHistoryController.addReportRemoveHistory(currentPatientReport.getPatientInvestigation(), currentPatientReport, comment);
        }

        getFacade().edit(currentPatientReport);
        JsfUtil.addSuccessMessage("Successfully Removed");
        patientInvestigationController.searchPatientReports();
    }

    public void updateTemplate() {
        Investigation currentInvestigation = (Investigation) currentPatientReport.getItem();
        if (currentInvestigation == null || currentPatientReport == null) {
            return; // Handle the case where the investigation or report is null
        }

        // Identify the InvestigationItem with placeholders
        InvestigationItem templateItem = null;
        if (currentInvestigation.getReportType() == InvestigationReportType.HtmlTemplate) {
            for (InvestigationItem ixi : currentInvestigation.getReportItems()) {
                if (ixi != null && ixi.getIxItemType() == InvestigationItemType.Html) {
                    templateItem = ixi;
                    break; // Assume there is only one template; exit loop after finding it
                }
            }
        }

        if (templateItem == null) {
            return;
        }

        // Extract placeholders from the identified template
        List<String> placeholders = CommonFunctions.extractPlaceholders(templateItem.getHtmltext());

        // Store replacements in a map
        Map<String, String> replacementMap = new HashMap<>();

        // Iterate through patient values and match with placeholders
        for (PatientReportItemValue priv : currentPatientReport.getPatientReportItemValues()) {
            if (priv == null || priv.getInvestigationItem() == null) {
                continue; // Skip null values to avoid null pointer exceptions
            }

            String itemName = priv.getInvestigationItem().getName();
            if (placeholders.contains(itemName)) {
                String valueToReplacePlaceholder = null;

                switch (priv.getInvestigationItem().getIxItemValueType()) {
                    case Varchar:
                        valueToReplacePlaceholder = priv.getStrValue();
                        break;
                    case Double:
                        Double dbl = priv.getDoubleValue();
                        if (dbl != null) {
                            String formatString = priv.getInvestigationItem().getFormatString();
                            if (formatString == null || formatString.isEmpty()) {
                                formatString = "%.2f"; // Default format if none provided
                            }
                            String suffix = priv.getInvestigationItem().getFormatSuffix() != null ? priv.getInvestigationItem().getFormatSuffix() : "";
                            String prefix = priv.getInvestigationItem().getFormatPrefix() != null ? priv.getInvestigationItem().getFormatPrefix() : "";
                            valueToReplacePlaceholder = prefix + String.format(formatString, dbl) + suffix;
                        } else {
                            valueToReplacePlaceholder = textForHtmlTemplate(priv);
                        }
                        break;
                    case Memo:
                        valueToReplacePlaceholder = wrapMemoForHtmlTemplate(priv.getLobValue());
                        break;
                    default:
                        valueToReplacePlaceholder = ""; // Handle other types if necessary
                        break;
                }

                if (valueToReplacePlaceholder != null && !valueToReplacePlaceholder.isEmpty()) {
                    replacementMap.put(itemName, valueToReplacePlaceholder);
                }
            }
        }

        // Replace placeholders in the template with values from the map, or make them blank if no value is found
        String updatedHtmlText = templateItem.getHtmltext();
        for (String placeholder : placeholders) {
            String replacementValue = replacementMap.get(placeholder);
            if (replacementValue != null && !replacementValue.isEmpty()) {
                updatedHtmlText = updatedHtmlText.replace("{" + placeholder + "}", replacementValue);
            } else {
                // Replace with an empty string if no replacement value is found
                updatedHtmlText = updatedHtmlText.replace("{" + placeholder + "}", "");
            }
        }

// Save the updated HTML text back to the patient-specific report item
        for (PatientReportItemValue privHtml : currentPatientReport.getPatientReportItemValues()) {
            if (privHtml == null) {
                continue; // Skip null PatientReportItemValue
            }

            if (privHtml.getInvestigationItem() == null) {
                continue; // Skip if InvestigationItem is null
            }

            if (privHtml.getInvestigationItem().equals(templateItem)) {
                // Set the updated HTML content
                privHtml.setLobValue(updatedHtmlText);
            }
        }

    }

    /**
     * Wraps a rich-text (Quill) memo value in a div with the htmlMemoValue
     * class, so html_patient_report.xhtml can collapse the editor's paragraph
     * margins and multi-line memos print without gaps between lines, the same
     * as the microbiology report.
     */
    private String wrapMemoForHtmlTemplate(String memo) {
        if (memo == null || memo.isEmpty()) {
            return memo;
        }
        return "<div class=\"htmlMemoValue\">" + memo + "</div>";
    }

    public String getHtmlTemplateContent() {
        if (currentPatientReport == null) {
            return "";
        }
        Investigation investigation = (Investigation) currentPatientReport.getItem();
        if (investigation == null || investigation.getReportType() != InvestigationReportType.HtmlTemplate) {
            return "";
        }

        // Find the Html-type InvestigationItem (the template)
        InvestigationItem templateItem = null;
        for (InvestigationItem ii : investigation.getReportItems()) {
            if (ii != null && !ii.isRetired() && ii.getIxItemType() == InvestigationItemType.Html) {
                templateItem = ii;
                break;
            }
        }
        if (templateItem == null || templateItem.getHtmltext() == null || templateItem.getHtmltext().isEmpty()) {
            return "";
        }

        String htmlTemplate = templateItem.getHtmltext();
        List<String> placeholders = CommonFunctions.extractPlaceholders(htmlTemplate);
        if (placeholders.isEmpty()) {
            return htmlTemplate;
        }

        // Build a map of placeholder name -> current value from in-memory PRIVs
        Map<String, String> replacementMap = new HashMap<>();
        if (currentPatientReport.getPatientReportItemValues() == null) {
            return htmlTemplate;
        }
        for (PatientReportItemValue prv : currentPatientReport.getPatientReportItemValues()) {
            if (prv == null || prv.getInvestigationItem() == null) {
                continue;
            }
            String name = prv.getInvestigationItem().getName();
            if (!placeholders.contains(name)) {
                continue;
            }
            InvestigationItemValueType valueType = prv.getInvestigationItem().getIxItemValueType();
            if (valueType == null) {
                continue;
            }
            String value = null;
            switch (valueType) {
                case Varchar:
                    value = prv.getStrValue();
                    break;
                case Double:
                    Double dbl = prv.getDoubleValue();
                    if (dbl != null) {
                        String fmt = prv.getInvestigationItem().getFormatString();
                        if (fmt == null || fmt.isEmpty()) {
                            fmt = "%.2f";
                        }
                        String prefix = prv.getInvestigationItem().getFormatPrefix() != null ? prv.getInvestigationItem().getFormatPrefix() : "";
                        String suffix = prv.getInvestigationItem().getFormatSuffix() != null ? prv.getInvestigationItem().getFormatSuffix() : "";
                        value = prefix + String.format(fmt, dbl) + suffix;
                    } else {
                        value = textForHtmlTemplate(prv);
                    }
                    break;
                case Memo:
                    value = wrapMemoForHtmlTemplate(prv.getLobValue());
                    break;
                default:
                    break;
            }
            if (value != null && !value.isEmpty()) {
                replacementMap.put(name, value);
            }
        }

        // Substitute placeholders with current values (empty string if no value entered)
        for (String ph : placeholders) {
            htmlTemplate = htmlTemplate.replace("{" + ph + "}", replacementMap.getOrDefault(ph, ""));
        }
        return htmlTemplate;
    }

    public String emailMessageBody(PatientReport r) {
        String b = "<!DOCTYPE html>"
                + "<html xmlns=\"http://www.w3.org/1999/xhtml\" xml:lang=\"en\" lang=\"en\">"
                + "<head>"
                + "<title>"
                + r.getPatientInvestigation().getInvestigation().getName()
                + "</title>"
                + "</head>"
                + "<h:body>";
        b += "<p>Dear " + r.getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getNameWithTitle() + ",<br/>";
        b += "Your " + r.getPatientInvestigation().getInvestigation().getName() + " is ready.<br/></p>";
        b += "<table>"
                + "<tr>"
                + "<th>"
                + "Test"
                + "</th>"
                + "<th>"
                + "Result"
                + "</th>"
                + "<th>"
                + "Unit"
                + "</th>"
                + "<th>"
                + "Reference"
                + "</th>"
                + "</tr>"
                + "";
        for (PatientReportItemValue v : r.getPatientReportItemValues()) {
            if (v.getInvestigationItem().getIxItemType() == InvestigationItemType.Value) {
                b += "<tr><td>";
                if (v.getInvestigationItem().getTestLabel() != null) {
                    b += v.getInvestigationItem().getTestLabel().getName();
                } else {
                    b += v.getInvestigationItem().getName();
                }
                b += "</td><td>";
                switch (v.getInvestigationItem().getIxItemValueType()) {
                    case Varchar:
                        b += v.getStrValue() + "\t";
                        break;
                    case Memo:
                        b += v.getLobValue() + "\t";
                        break;
                    case Double:
                        b += v.getDoubleValue() + "\t";
                        break;
                }
                b += "</td><td>";
                if (v.getInvestigationItem().getUnitLabel() != null) {
                    b += v.getInvestigationItem().getUnitLabel().getName();
                }
                b += "</td><td>";
                if (v.getInvestigationItem().getReferenceLabel() != null) {
                    b += v.getInvestigationItem().getReferenceLabel().getName();
                }
                b += "</td></tr>";
            }
        }
        b += "</table>";
        Calendar c = Calendar.getInstance();
        c.add(Calendar.MONTH, 1);

        String emailToken = getSecurityController().createBillToken(SecurityController.LINK_REPORT, r.getId(), c.getTime(), getSecurityController().obtainHmacSigningKey(sessionController));
        String encodedEmailToken;
        try {
            encodedEmailToken = URLEncoder.encode(emailToken, "UTF-8");
        } catch (UnsupportedEncodingException ex) {
            encodedEmailToken = emailToken;
        }
        String url = CommonFunctions.getBaseUrl() + "faces/requests/report.xhtml?id=" + encodedEmailToken;
        b += "<p>"
                + "Your Report is attached"
                + "<br/>"
                + "Please visit "
                + "<a href=\""
                + url
                + "\">this link</a>"
                + " to view or print the report.The link will expire in one month for privacy and confidentially issues."
                + "<br/>"
                + "</p>";

        b += "</h:body></html>";
        return b;
    }

    /**
     * The number of a result, or its escaped text when it has no number, or
     * nothing.
     */
    static String numberOrTextForHtml(PatientReportItemValue v) {
        return v.getDoubleValue() != null ? v.getDoubleValue().toString() : escapedTextWithoutNumber(v);
    }

    private static String escapedTextWithoutNumber(PatientReportItemValue v) {
        return StringEscapeUtils.escapeHtml4(v.getTextWithoutNumber());
    }

    /**
     * The escaped text of a result that has no number, with the prefix and the
     * suffix that the number has in an HTML template report; empty when there
     * is no text.
     */
    private static String textForHtmlTemplate(PatientReportItemValue v) {
        String text = escapedTextWithoutNumber(v);
        if (text.isEmpty()) {
            return text;
        }
        InvestigationItem item = v.getInvestigationItem();
        return (item.getFormatPrefix() == null ? "" : item.getFormatPrefix()) + text
                + (item.getFormatSuffix() == null ? "" : item.getFormatSuffix());
    }

    public String cancelApprovalEmailMessageBody(PatientReport r) {
        String b = "<!DOCTYPE html>"
                + "<html xmlns=\"http://www.w3.org/1999/xhtml\" xml:lang=\"en\" lang=\"en\">"
                + "<head>"
                + "<title>"
                + r.getPatientInvestigation().getInvestigation().getName()
                + "</title>"
                + "</head>"
                + "<h:body>";
        b += "<p>The Following Report's approval was cancelled. </p><br/>";
        b += "<p>Patient Name : " + r.getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getNameWithTitle() + "</p><br/>";
        b += "<p>Investigation Name : " + r.getPatientInvestigation().getInvestigation().getName() + " </p><br/>";
        b += "<p>Bill Number : " + r.getPatientInvestigation().getBillItem().getBill().getInsId() + "</p><br/>";
        b += "<p>Approved User : " + r.getPatientInvestigation().getApproveUser().getWebUserPerson().getNameWithTitle() + " </p><br/>";
        b += "<p>Approved at : " + r.getPatientInvestigation().getApproveAt() + "</p><br/>";
        b += "<p>Approval Reversing User : " + getSessionController().getLoggedUser().getWebUserPerson().getNameWithTitle() + " </p><br/>";
        b += "<p>Approval Reversing Time : " + new Date() + " </p><br/>";
        b += "<br/><br/><p>The Results before Reversing is as below. </p><br/>";
        b += "<table>"
                + "<tr>"
                + "<th>"
                + "Test"
                + "</th>"
                + "<th>"
                + "Result"
                + "</th>"
                + "<th>"
                + "Unit"
                + "</th>"
                + "<th>"
                + "Reference"
                + "</th>"
                + "</tr>"
                + "";
        for (PatientReportItemValue v : r.getPatientReportItemValues()) {
            if (v.getInvestigationItem().getIxItemType() == InvestigationItemType.Value) {
                b += "<tr><td>";
                if (v.getInvestigationItem().getTestLabel() != null) {
                    b += v.getInvestigationItem().getTestLabel().getName();
                } else {
                    b += v.getInvestigationItem().getName();
                }
                b += "</td><td>";
                switch (v.getInvestigationItem().getIxItemValueType()) {
                    case Varchar:
                        b += v.getStrValue() + "\t";
                        break;
                    case Memo:
                        b += v.getLobValue() + "\t";
                        break;
                    case Double:
                        b += numberOrTextForHtml(v) + "\t";
                        break;
                }
                b += "</td><td>";
                if (v.getInvestigationItem().getUnitLabel() != null) {
                    b += v.getInvestigationItem().getUnitLabel().getName();
                }
                b += "</td><td>";
                if (v.getInvestigationItem().getReferenceLabel() != null) {
                    b += v.getInvestigationItem().getReferenceLabel().getName();
                }
                b += "</td></tr>";
            }
        }
        b += "</table>";
        Calendar c = Calendar.getInstance();
        c.add(Calendar.MONTH, 1);

        String cancelToken = getSecurityController().createBillToken(SecurityController.LINK_REPORT, r.getId(), c.getTime(), getSecurityController().obtainHmacSigningKey(sessionController));
        String encodedCancelToken;
        try {
            encodedCancelToken = URLEncoder.encode(cancelToken, "UTF-8");
        } catch (UnsupportedEncodingException ex) {
            encodedCancelToken = cancelToken;
        }
        String url = CommonFunctions.getBaseUrl() + "faces/requests/report.xhtml?id=" + encodedCancelToken;
        b += "<p>"
                + "The report before reversing approval is attached. The current report can be viewed at following link"
                + "<br/>"
                + "Please visit "
                + "<a href=\""
                + url
                + "\">this link</a>"
                + " to view or print the report.The link will expire in one month for privacy and confidentially issues."
                + "<br/>"
                + "</p>";

        b += "</h:body></html>";
        return b;
    }

    public String smsBody(PatientReport r) {
        String smsBody = "";
        String url = CommonFunctions.getBaseUrl() + "faces/requests/ix.xhtml?id=" + reportLinkToken(r);

        String template = configOptionApplicationController.getLongTextValueByKey("Custom SMS Body Massage for Lab Report");
        if (!template.equalsIgnoreCase("")) {
            smsBody = replaceReporSMSBody(template, r, url);
        } else {
            smsBody = "Your " + r.getPatientInvestigation().getInvestigation().getName() + " is ready. " + url;
        }
        return smsBody;
    }

    public String replaceReporSMSBody(String template, PatientReport patientReport, String url) {
        String output;
        String processedTemplate = template.replace("\\n", "\n");
        String location = "";
        if ("CC".equalsIgnoreCase(patientReport.getPatientInvestigation().getBillItem().getBill().getIpOpOrCc())) {
            location = patientReport.getPatientInvestigation().getBillItem().getBill().getCollectingCentre().getName();
        } else {
            location = patientReport.getPatientInvestigation().getBillItem().getBill().getDepartment().getPrintingName();
        }
        output = processedTemplate
                .replace("{patient_name}", patientReport.getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getNameWithTitle())
                .replace("{patient_report}", patientReport.getPatientInvestigation().getInvestigation().getName())
                .replace("{report_url}", url)
                .replace("{collecting_location}", location);
        return output;
    }

    public String emailBody(PatientReport r) {
        String reportLink = CommonFunctions.getBaseUrl() + "faces/requests/ix.xhtml?id=" + reportLinkToken(r);

        String template = configOptionApplicationController.getLongTextValueByKey(
                "Email Body for Lab Report Email",
                "Dear {patient_name},\n\nYour report for {investigation_name} is now available.\n\nPlease use the following link to view your report:\n{report_link}\n\nThank you."
        );

        String patientName = r.getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getNameWithTitle();
        String investigationName = r.getPatientInvestigation().getInvestigation().getName();

        return template
                .replace("{patient_name}", patientName)
                .replace("{investigation_name}", investigationName)
                .replace("{report_link}", reportLink);
    }

    public String emailSubject(PatientReport r) {
        String template = configOptionApplicationController.getLongTextValueByKey(
                "Email Subject for Lab Report Email",
                "Your report for {investigation_name} is ready"
        );

        String investigationName = r.getPatientInvestigation().getInvestigation().getName();

        return template.replace("{investigation_name}", investigationName);
    }

    public String smsBody(PatientReport r, String old) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.MONTH, 1);
        String temId = getSecurityController().encrypt(r.getId().toString());
        try {
            temId = URLEncoder.encode(temId, "UTF-8");
        } catch (UnsupportedEncodingException ex) {
            // Handle the exception
        }
        String url = CommonFunctions.getBaseUrl() + "faces/requests/report1.xhtml?id=" + temId;
        String b = "Your "
                + r.getPatientInvestigation().getInvestigation().getName()
                + " is ready. "
                + url;
        return b;
    }

    public String smsBody(PatientReport r, boolean old) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.MONTH, 1);
        String temId = currentPatientReport.getId() + "";
        temId = getSecurityController().encrypt(temId);
        try {
            temId = URLEncoder.encode(temId, "UTF-8");
        } catch (UnsupportedEncodingException ex) {
        }
        String ed = CommonFunctions.getDateFormat(c.getTime(), "ddMMMMyyyyhhmmss");
        ed = getSecurityController().encrypt(ed);
        try {
            ed = URLEncoder.encode(ed, "UTF-8");
        } catch (UnsupportedEncodingException ex) {
        }
        String url = CommonFunctions.getBaseUrl() + "faces/requests/report.xhtml?id=" + temId + "&user=" + ed;
        String b = "Your "
                + r.getPatientInvestigation().getInvestigation().getName()
                + " is ready. "
                + url;
        return b;
    }

    public String generateQrCodeLink(PatientReport r) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.MONTH, 1);
        String qrToken = getSecurityController().createBillToken(SecurityController.LINK_REPORT, r.getId(), c.getTime(), getSecurityController().obtainHmacSigningKey(sessionController));
        String encodedQrToken;
        try {
            encodedQrToken = URLEncoder.encode(qrToken, "UTF-8");
        } catch (UnsupportedEncodingException ex) {
            encodedQrToken = qrToken;
        }
        return CommonFunctions.getBaseUrl() + "faces/requests/report.xhtml?id=" + encodedQrToken;
    }

    public String generateQrCodeDetails(PatientReport r) {
        if (r != null) {
            Calendar c = Calendar.getInstance();
            c.add(Calendar.MONTH, 1);

            // Ensure all chained method calls do not result in null
            if (r.getPatientInvestigation() != null
                    && r.getPatientInvestigation().getBillItem() != null
                    && r.getPatientInvestigation().getBillItem().getBill() != null
                    && r.getPatientInvestigation().getBillItem().getBill().getPatient() != null
                    && r.getPatientInvestigation().getBillItem().getBill().getPatient().getPerson() != null) {

                // Initialize variables to store values
                String patientName = "";
                String patientAge = "";
                String patientSex = "";
                String patientAddress = "";
                String identityNumber = "";
                String investigationName = "";

                // Retrieve values if not null
                if (r.getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getName() != null) {
                    patientName = r.getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getName();
                }

                if (r.getPatientInvestigation().getBillItem().getBill().getBillDate() != null) {
                    patientAge = r.getPatientInvestigation().getBillItem().getBill().getPatient().getAgeOnBilledDate(r.getPatientInvestigation().getBillItem().getBill().getBillDate());
                }

                if (r.getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getSex() != null) {
                    patientSex = r.getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getSex().name();
                }

                if (r.getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getAddress() != null) {
                    patientAddress = r.getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getAddress();
                }

                if (r.getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getNic() != null) {
                    identityNumber = r.getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getNic();
                }

                if (r.getPatientInvestigation().getInvestigation().getName() != null) {
                    investigationName = r.getPatientInvestigation().getInvestigation().getName();
                }

                // Construct the URL
                String qrDetailsToken = "";
                if (r != null) {
                    String rawToken = getSecurityController().createBillToken(SecurityController.LINK_REPORT, r.getId(), c.getTime(), getSecurityController().obtainHmacSigningKey(sessionController));
                    try {
                        qrDetailsToken = URLEncoder.encode(rawToken, "UTF-8");
                    } catch (UnsupportedEncodingException ex) {
                        qrDetailsToken = rawToken;
                    }
                }
                String url = CommonFunctions.getBaseUrl() + "faces/requests/report.xhtml?id=" + qrDetailsToken;

                // Create the QR code contents using the variables and URL
                String qrCodeContents = "Patient Name: " + patientName + "\n"
                        + "Patient Age: " + patientAge + "\n"
                        + "Patient Sex: " + patientSex + "\n";

                if (!patientAddress.isEmpty()) {
                    qrCodeContents += "Patient Address: " + patientAddress + "\n";
                }

                if (!identityNumber.isEmpty()) {
                    qrCodeContents += "Identity Number: " + identityNumber + "\n";
                }

                qrCodeContents += "Investigation Name: " + investigationName + "\n";
                qrCodeContents += "URL: " + url;

                return qrCodeContents;
            }
        }

        // Return an empty string if any of the objects is null
        return "";
    }

    public BooleanMessage canApproveThePatientReport(PatientReport prForApproval) {
        //System.out.println("canApproveThePatientReport");
        BooleanMessage bm = new BooleanMessage();
        boolean flag = true;
        StringBuilder appMgs = new StringBuilder();
        if (prForApproval == null) {
            bm.setFlag(flag);
            bm.setMessage(appMgs.toString());
            return bm;
        }
        //System.out.println("stage = " + 1);
        for (PatientReportItemValue temIv : prForApproval.getPatientReportItemValues()) {
            InvestigationItem temii = temIv.getInvestigationItem();
            if (temii.getIxItemType() == InvestigationItemType.Value || temii.getIxItemType() == InvestigationItemType.Calculation) {
                if (temii.isCanNotApproveIfValueIsEmpty()) {
                    //System.out.println("stage = " + 3);
                    if (temii.getIxItemValueType() == InvestigationItemValueType.Varchar) {
                        if (temIv.getStrValue() == null || temIv.getStrValue().trim().isEmpty()) {
                            flag = false;
                            appMgs.append(temii.getEmptyValueWarning()).append("\n");
                        }
                    }
                    if (temii.getIxItemValueType() == InvestigationItemValueType.Double) {
                        // A text result has no number, but it is not empty.
                        if (temIv.getDoubleValue() == null && temIv.getTextWithoutNumber().isEmpty()) {
                            flag = false;
                            appMgs.append(temii.getEmptyValueWarning()).append("\n");
                        }
                    }
                    if (temii.getIxItemValueType() == InvestigationItemValueType.Memo) {
                        if (temIv.getLobValue() == null || temIv.getLobValue().trim().isEmpty()) {
                            flag = false;
                            appMgs.append(temii.getEmptyValueWarning()).append("\n");
                        }
                    }
                }
                if (temii.isCanNotApproveIfValueIsAboveAbsoluteHighValue() || temii.isCanNotApproveIfValueIsBelowAbsoluteLowValue()) {
                    //System.out.println("stage = " + 12);
                    Double tv = null;
                    if (temii.getIxItemValueType() == InvestigationItemValueType.Double) {
                        tv = temIv.getDoubleValue();
                        // A result with no number (text, or no text at all, from an analyzer) is compared as 0.0
                        if (tv == null) {
                            tv = 0.0;
                        }
                    }
                    if (temii.getIxItemValueType() == InvestigationItemValueType.Varchar) {
                        tv = CommonFunctions.getDouble(temIv.getStrValue());
                    }
                    //System.out.println("tv = " + tv);
                    if (temii.isCanNotApproveIfValueIsAboveAbsoluteHighValue()) {
                        if (tv > temii.getAbsoluteHighValue()) {
                            flag = false;
                            appMgs.append(temii.getAboveAbsoluteWarning()).append("\n");
                        }
                    }
                    if (temii.isCanNotApproveIfValueIsBelowAbsoluteLowValue()) {
                        if (tv < temii.getAbsoluteLowValue()) {
                            flag = false;
                            appMgs.append(temii.getBelowAbsoluteWarning()).append("\n");
                        }
                    }

                }

            }
        }
        bm.setFlag(flag);
        bm.setMessage(appMgs.toString());
        return bm;
    }

    public void sendSms() {
        Sms e = new Sms();
        e.setPending(true);
        e.setCreatedAt(new Date());
        e.setCreater(sessionController.getLoggedUser());

        e.setCreatedAt(new Date());
        e.setCreater(sessionController.getLoggedUser());

        e.setReceipientNumber(smsNumber);
        e.setSendingMessage(smsMessage);
        e.setDepartment(getSessionController().getLoggedUser().getDepartment());
        e.setInstitution(getSessionController().getLoggedUser().getInstitution());
        e.setSentSuccessfully(false);
        getSmsFacade().create(e);

    }

    public boolean checkAlreadyGeneratedPatientReportsExists(PatientInvestigation patientInvestigation) {
        boolean allowNewReport = false;
        PatientReport pr = null;

        if (patientInvestigation.getBillItem().getItem().isMultipleReportsAllowed()) {
            allowNewReport = true;
        } else {
            Map params = new HashMap<>();

            String jpql = "SELECT r "
                    + "FROM PatientReport r "
                    + " WHERE r.retired=:ret"
                    + " and r.patientInvestigation=:pi";

            params.put("pi", patientInvestigation);
            params.put("ret", false);

            pr = getFacade().findFirstByJpql(jpql, params);

            if (pr != null) {
                allowNewReport = false;
            } else {
                allowNewReport = true;
            }

        }
        return allowNewReport;
    }

    public boolean checkAlreadyApprovedPatientReportsExists(PatientInvestigation patientInvestigation) {
        boolean allowNewReport = false;
        PatientReport pr = null;

        // A test with no bill item has the item only as its investigation.
        Item billedItem = patientInvestigation.getBillItem() == null ? null : patientInvestigation.getBillItem().getItem();
        Item item = billedItem != null ? billedItem : patientInvestigation.getInvestigation();
        if (item.isMultipleReportsAllowed()) {
            allowNewReport = true;
        } else {
            Map params = new HashMap<>();

            String jpql = "SELECT r "
                    + "FROM PatientReport r "
                    + " WHERE r.retired=:ret "
                    + " and r.approved=:app "
                    + " and r.patientInvestigation=:pi";

            params.put("pi", patientInvestigation);
            params.put("ret", false);
            params.put("app", true);

            pr = getFacade().findFirstByJpql(jpql, params);

            if (pr != null) {
                allowNewReport = false;
            } else {
                allowNewReport = true;
            }

        }
        return allowNewReport;
    }

    public void addPatientReportGroupForMicrobiology() {
        if (!validateAndPrepareGroupAddition()) {
            return;
        }
        // Also read the saved state: another tab may have approved the report
        // after this session loaded it.
        if (Boolean.TRUE.equals(currentPatientReport.getApproved())
                || isPatientReportApprovedInDatabase(currentPatientReport)) {
            JsfUtil.addErrorMessage("Cannot add an organism to an approved report");
            return;
        }
        // Results are matched to organisms by name, so two organisms in one
        // report must not share a name.
        String newName = OrganismNameFormatter.toStored(groupName);
        if (refuseInvalidOrganismName(newName)) {
            return;
        }
        if (refuseDuplicateOrganismName(newName, null)) {
            return;
        }
        // Check before the group is saved, so a refused save leaves no new group.
        if (refuseIfValuesChangedElsewhere()) {
            return;
        }

        // Persist the group first (so it gets a real id), then create a fresh
        // antibiotic sensitivity list assigned to that group.
        PatientReportGroup newlyAddedGroup = getPrBean()
                .addAntibioticGroupWithValues(currentPatientReport, newName, sessionController.getLoggedUser());

        if (newlyAddedGroup == null) {
            JsfUtil.addErrorMessage("Could not add the antibiotic group");
            return;
        }

        savePatientReport();
        setGroupName(null);
        JsfUtil.addSuccessMessage("Antibiotic group added");
    }

    /**
     * Permanently deletes an added organism (antibiotic group) and all its
     * values from the current Microbiology report. Not allowed once the
     * report is approved.
     */
    public void removePatientReportGroupForMicrobiology(PatientReportGroup group) {
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("No patient report available");
            return;
        }
        if (group == null) {
            JsfUtil.addErrorMessage("No organism selected");
            return;
        }
        if (Boolean.TRUE.equals(currentPatientReport.getApproved())) {
            JsfUtil.addErrorMessage("Cannot delete an organism from an approved report");
            return;
        }
        // Check before the organism is deleted, so a refused save deletes nothing.
        if (refuseIfValuesChangedElsewhere()) {
            return;
        }

        String removedName = group.getGroupName();
        getPrBean().removeOrganismGroup(currentPatientReport, group);

        // Save the report so its cached lists no longer hold the deleted rows.
        savePatientReport();
        JsfUtil.addSuccessMessage("Organism removed"
                + (removedName == null ? "" : ": " + OrganismNameFormatter.toPlainText(removedName)));
    }

    /**
     * Opens the rename dialog for an added organism (antibiotic group).
     */
    public void prepareRenamePatientReportGroupForMicrobiology(PatientReportGroup group) {
        organismToRename = group;
        organismNewName = group == null ? null : OrganismNameFormatter.toEditor(group.getGroupName());
    }

    /**
     * Saves the new name of the organism selected in the rename dialog. Not
     * allowed once the report is approved, and the name must stay unique
     * within the report because results are matched to organisms by name.
     */
    public void renamePatientReportGroupForMicrobiology() {
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("No patient report available");
            return;
        }
        if (organismToRename == null) {
            JsfUtil.addErrorMessage("No organism selected");
            return;
        }
        // Also read the saved state: another user may have approved the report
        // while this dialog was open.
        if (Boolean.TRUE.equals(currentPatientReport.getApproved())
                || isPatientReportApprovedInDatabase(currentPatientReport)) {
            JsfUtil.addErrorMessage("Cannot rename an organism in an approved report");
            return;
        }
        String newName = OrganismNameFormatter.toStored(organismNewName);
        if (refuseInvalidOrganismName(newName)) {
            return;
        }
        String oldName = organismToRename.getGroupName();
        if (newName.equals(OrganismNameFormatter.toStored(oldName))) {
            organismToRename = null;
            organismNewName = null;
            org.primefaces.PrimeFaces.current().ajax().addCallbackParam("organismRenamed", true);
            return;
        }
        if (refuseDuplicateOrganismName(newName, organismToRename)) {
            return;
        }

        // Check before the rename is saved, so a refused save renames nothing.
        if (refuseIfValuesChangedElsewhere()) {
            return;
        }
        getPrBean().renameOrganismGroup(currentPatientReport, organismToRename, newName);
        savePatientReport();
        organismToRename = null;
        organismNewName = null;
        org.primefaces.PrimeFaces.current().ajax().addCallbackParam("organismRenamed", true);
        JsfUtil.addSuccessMessage("Organism renamed to " + OrganismNameFormatter.toPlainText(newName));
    }

    /**
     * Refuses an empty organism name, and one that is too long for its column
     * (the format tags count too).
     *
     * @param newName the name to check, as it is saved
     * @return true when the name cannot be used
     */
    private boolean refuseInvalidOrganismName(String newName) {
        if (OrganismNameFormatter.toPlainText(newName).isEmpty()) {
            JsfUtil.addErrorMessage("Enter an Organism Name");
            return true;
        }
        if (newName.length() > ORGANISM_NAME_MAX_LENGTH) {
            JsfUtil.addErrorMessage("The Organism Name is too long. Enter a shorter name.");
            return true;
        }
        return false;
    }

    /**
     * The organism name for display with escape="false": text, bold, italic and
     * underline only.
     */
    public String organismNameHtml(String name) {
        return OrganismNameFormatter.toHtml(name);
    }

    /**
     * A name without any formatting is bold as a whole, as it always was. When
     * staff formatted the name, only the words they made bold are bold.
     */
    public String organismNameFontWeight(String name) {
        return OrganismNameFormatter.isFormatted(name) ? "normal" : "bold";
    }

    /**
     * Refuses an organism name that another organism of the current report
     * already has (spaces around the name, letter case and format are ignored). On a
     * refusal it sets the dialog message and the "organismDuplicate" callback
     * parameter, so the page shows the error in the middle of the screen.
     *
     * @param newName the name to check, as it is saved
     * @param exclude the organism being renamed, or null when adding
     * @return true when the name is already used
     */
    private boolean refuseDuplicateOrganismName(String newName, PatientReportGroup exclude) {
        organismDuplicateMessage = null;
        if (currentPatientReport == null || currentPatientReport.getPatientReportGroups() == null) {
            return false;
        }
        String newPlainName = OrganismNameFormatter.toPlainText(newName);
        Long excludeId = exclude == null ? null : exclude.getId();
        for (PatientReportGroup g : currentPatientReport.getPatientReportGroups()) {
            if (g == null) {
                continue;
            }
            boolean sameGroup = exclude != null
                    && (g == exclude || (excludeId != null && excludeId.equals(g.getId())));
            if (!sameGroup && g.getGroupName() != null && OrganismNameFormatter.toPlainText(g.getGroupName()).equalsIgnoreCase(newPlainName)) {
                organismDuplicateMessage = "An organism named '" + OrganismNameFormatter.toPlainText(g.getGroupName())
                        + "' is already added to this report. Enter a different Organism Name.";
                org.primefaces.PrimeFaces.current().ajax().addCallbackParam("organismDuplicate", true);
                return true;
            }
        }
        return false;
    }

    public PatientReportGroup addPatientReportGroup() {
        if (!validateAndPrepareGroupAddition()) {
            return null;
        }

        PatientReportGroup prg = new PatientReportGroup();
        prg.setGroupName(groupName);
        prg.setPatientReport(currentPatientReport);
        prg.setCreatedAt(new Date());
        prg.setCreater(sessionController.getLoggedUser());

        if (currentPatientReport.getPatientReportGroups() == null) {
            currentPatientReport.setPatientReportGroups(new ArrayList<>());
        }

        currentPatientReport.getPatientReportGroups().add(prg);
        savePatientReport();
        return prg;
    }

    private boolean validateAndPrepareGroupAddition() {
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("No patient report available");
            return false;
        }

        if (groupName == null || groupName.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Enter a Group Name");
            return false;
        }

        return true;
    }

    /**
     * True when the report's test is marked "bypass sample workflow" (for
     * example a glucometer test). Only these reports may open on
     * lab/patient_report_without_sample_sending_process.xhtml.
     */
    public boolean isBypassSampleWorkflowReport(PatientReport pr) {
        if (pr == null || pr.getPatientInvestigation() == null
                || pr.getPatientInvestigation().getInvestigation() == null) {
            return false;
        }
        return pr.getPatientInvestigation().getInvestigation().isBypassSampleWorkflow();
    }

    public boolean isCurrentReportBypassSampleWorkflow() {
        return isBypassSampleWorkflowReport(currentPatientReport);
    }

    /**
     * Server-side approval privilege check, also used by the Approve button of
     * the bypass page. A bypass-sample-workflow test needs LabAutherizing or
     * LabApproveBypassSampleTests; every other test needs LabAutherizing.
     */
    public boolean hasApprovalPrivilegeFor(PatientReport pr) {
        if (webUserController.hasPrivilege("LabAutherizing")) {
            return true;
        }
        return isBypassSampleWorkflowReport(pr)
                && webUserController.hasPrivilege("LabApproveBypassSampleTests");
    }

    public void approvePatientReport() {
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("Nothing to approve");
            return;
        }

        if (!hasApprovalPrivilegeFor(currentPatientReport)) {
            JsfUtil.addErrorMessage("You do not have the privilege to approve this report.");
            return;
        }

        if (currentPatientReport.getDataEntered() == false) {
            JsfUtil.addErrorMessage("First Save report");
            return;
        }

        if (!checkAlreadyApprovedPatientReportsExists(currentPatientReport.getPatientInvestigation())) {
            JsfUtil.addErrorMessage("Another Report of this Investigation has been Approved");
            return;
        }

        BooleanMessage tbm = canApproveThePatientReport(currentPatientReport);
        if (!tbm.isFlag()) {
            JsfUtil.addErrorMessage(tbm.getMessage());
            return;
        }

        if (currentPatientReport.getPatientInvestigation().getInvestigation().isCalculatedRequerd()) {
            if (calculatedRequerd == true) {
                JsfUtil.addErrorMessage("Calculation is required after the report is saved.");
                return;
            }
        }

        boolean authorized = configOptionApplicationController.getBooleanValueByKey("The relevant authorized user must approve the test report himself.", false);
        if (authorized) {
            if (currentPatientReport.getPatientInvestigation().getInvestigation().getStaff() != null) {
                if (!(sessionController.getLoggedUser().getStaff().getId().equals(currentPatientReport.getPatientInvestigation().getInvestigation().getStaff().getId()))) {
                    JsfUtil.addErrorMessage("You can't access to Approve this Report");
                    return;
                }
            }
        }

        if (refuseIfValuesChangedElsewhere()) {
            return;
        }

        getCurrentPtIx().setApproved(true);
        currentPtIx.setApproveAt(Calendar.getInstance().getTime());
        currentPtIx.setApproveUser(getSessionController().getLoggedUser());
        currentPtIx.setApproveDepartment(getSessionController().getDepartment());

        currentPtIx.setStatus(PatientInvestigationStatus.REPORT_APPROVED);

        getPiFacade().edit(currentPtIx);

        currentPatientReport.setApproved(Boolean.TRUE);

        currentPatientReport.setApproveAt(Calendar.getInstance().getTime());
        currentPatientReport.setApproveDepartment(getSessionController().getLoggedUser().getDepartment());
        currentPatientReport.setApproveInstitution(getSessionController().getLoggedUser().getInstitution());
        currentPatientReport.setApproveUser(getSessionController().getLoggedUser());
        currentPatientReport.setQrCodeContentsDetailed(generateQrCodeDetails(currentPatientReport));
        currentPatientReport.setQrCodeContentsLink(generateQrCodeLink(currentPatientReport));

        currentPatientReport.setPrinted(Boolean.FALSE);
        currentPatientReport.setPrintingAt(null);
        currentPatientReport.setPrintingUser(null);

        getFacade().edit(currentPatientReport);
        rememberLoadedValues();
        getStaffController().setCurrent(getSessionController().getLoggedUser().getStaff());
        getTransferController().setStaff(getSessionController().getLoggedUser().getStaff());

        if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
            labTestHistoryController.addApprovalHistory(currentPtIx, currentPatientReport);
        }

        // With no bill there is no bill e-mail and no bill SMS.
        boolean hasBill = billOf(currentPtIx) != null;

        if (hasBill && CommonFunctions.isValidEmail(currentPtIx.getBillItem().getBill().getPatient().getPerson().getEmail())) {
            AppEmail e;
            e = new AppEmail();

            e.setCreatedAt(new Date());
            e.setCreater(sessionController.getLoggedUser());
            e.setReceipientEmail(currentPtIx.getBillItem().getBill().getPatient().getPerson().getEmail());
            e.setMessageSubject(emailSubject(currentPatientReport));
//            e.setMessageBody(emailMessageBody(currentPatientReport)); // No longer User. We do NOT send the report within the email. Instead we send the Link
            e.setMessageBody(emailBody(currentPatientReport));
//                e.setAttachment1(createPDFAndSaveAsaFile());// No longer User. We do NOT send the report within the email. Instead we send the Link

//            e.setSenderPassword(getCurrentPatientReport().getApproveInstitution().getEmailSendingPassword()); // THese are taken from configuration options
//            e.setSenderUsername(getCurrentPatientReport().getApproveInstitution().getEmailSendingUsername());// THese are taken from configuration options
//            e.setSenderEmail(getCurrentPatientReport().getApproveInstitution().getEmail());// THese are taken from configuration options
            e.setDepartment(getSessionController().getLoggedUser().getDepartment());
            e.setInstitution(getSessionController().getLoggedUser().getInstitution());

            e.setBill(currentPtIx.getBillItem().getBill());
            e.setPatientReport(currentPatientReport);
            e.setPatientInvestigation(currentPtIx);
            e.setMessageType(MessageType.LabReport);

            e.setSentSuccessfully(false);
            e.setPending(true);

            getEmailFacade().create(e);

            if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                labTestHistoryController.addReportCreateEmailHistory(currentPtIx, currentPatientReport, e);
            }
        }

        if (hasBill && currentPtIx.getBillItem().getBill().getPatient().getPatientPhoneNumber() != null) {
            Patient tmp = currentPtIx.getBillItem().getBill().getPatient();
            tmp.getPerson().setSmsNumber(String.valueOf(tmp.getPatientPhoneNumber()));
        }

        if (currentPtIx.getInvestigation().isAllowToSendSMS()) {

            if (currentPtIx != null
                    && currentPtIx.getBillItem() != null
                    && currentPtIx.getBillItem().getBill() != null
                    && currentPtIx.getBillItem().getBill().getPatient() != null
                    && currentPtIx.getBillItem().getBill().getPatient().getPerson() != null
                    && currentPtIx.getBillItem().getBill().getPatient().getPerson().getSmsNumber() != null
                    && !currentPtIx.getBillItem().getBill().getPatient().getPerson().getSmsNumber().trim().isEmpty()) {

                Sms e = new Sms();
                e.setPending(true);
                e.setCreatedAt(new Date());
                e.setCreater(sessionController.getLoggedUser());
                e.setBill(currentPtIx.getBillItem().getBill());
                e.setPatientReport(currentPatientReport);
                e.setPatientInvestigation(currentPtIx);
                e.setSmsType(MessageType.LabReport);
                e.setReceipientNumber(currentPtIx.getBillItem().getBill().getPatient().getPerson().getSmsNumber());
                e.setSendingMessage(smsBody(currentPatientReport));
                e.setDepartment(sessionController.getLoggedUser().getDepartment());
                e.setInstitution(sessionController.getLoggedUser().getInstitution());
                e.setSentSuccessfully(false);
                e.setSendingFailed(false);
                getSmsFacade().create(e);

                if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                    labTestHistoryController.addReportCreateSentSMSHistory(currentPtIx, currentPatientReport, e);
                }
            }

            if (configOptionApplicationController.getBooleanValueByKey("Allow the collection center to be notified via SMS when the report is approved.", false)) {
                if (hasBill && currentPtIx.getBillItem().getBill().getCollectingCentre() != null) {

                    if (!currentPtIx.getBillItem().getBill().getCollectingCentre().getPhone().trim().equals("")) {
                        Sms e = new Sms();
                        e.setPending(true);
                        e.setCreatedAt(new Date());
                        e.setCreater(sessionController.getLoggedUser());
                        e.setBill(currentPtIx.getBillItem().getBill());
                        e.setPatientReport(currentPatientReport);
                        e.setPatientInvestigation(currentPtIx);
                        e.setCreatedAt(new Date());
                        e.setSmsType(MessageType.LabReport);
                        e.setCreater(sessionController.getLoggedUser());
                        e.setReceipientNumber(currentPtIx.getBillItem().getBill().getCollectingCentre().getPhone());
                        e.setSendingMessage(smsBody(currentPatientReport));
                        e.setDepartment(getSessionController().getLoggedUser().getDepartment());
                        e.setInstitution(getSessionController().getLoggedUser().getInstitution());
                        e.setSentSuccessfully(false);
                        e.setSendingFailed(false);
                        getSmsFacade().create(e);
                    }
                }
            }
        }

        calculatedRequerd = true;

        JsfUtil.addSuccessMessage("Approved");

    }

    public void approveEmrPatientReport() {
        Date startTime = new Date();
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("Nothing to approve");
            return;
        }
        if (!webUserController.hasPrivilege("LabAutherizing")) {
            JsfUtil.addErrorMessage("You do not have the privilege to approve this report.");
            return;
        }
        if (currentPatientReport.getDataEntered() == false) {
            JsfUtil.addErrorMessage("First Save report");
            return;
        }

        BooleanMessage tbm = canApproveThePatientReport(currentPatientReport);
        if (!tbm.isFlag()) {
            JsfUtil.addErrorMessage(tbm.getMessage());
            return;
        }

        getCurrentPtIx().setApproved(true);
        currentPtIx.setApproveAt(Calendar.getInstance().getTime());
        currentPtIx.setApproveUser(getSessionController().getLoggedUser());
        currentPtIx.setApproveDepartment(getSessionController().getDepartment());
        getPiFacade().edit(currentPtIx);
        currentPatientReport.setApproved(Boolean.FALSE);
        currentPatientReport.setApproved(Boolean.TRUE);
        currentPatientReport.setApproveAt(Calendar.getInstance().getTime());
        currentPatientReport.setApproveDepartment(getSessionController().getLoggedUser().getDepartment());
        currentPatientReport.setApproveInstitution(getSessionController().getLoggedUser().getInstitution());
        currentPatientReport.setApproveUser(getSessionController().getLoggedUser());
        currentPatientReport.setQrCodeContentsDetailed(generateQrCodeDetails(currentPatientReport));
        currentPatientReport.setQrCodeContentsLink(generateQrCodeLink(currentPatientReport));
        getFacade().edit(currentPatientReport);
        getStaffController().setCurrent(getSessionController().getLoggedUser().getStaff());
        getTransferController().setStaff(getSessionController().getLoggedUser().getStaff());

        if (clinicalFindingValue != null) {
            getClinicalFindingValue().setPatientInvestigation(currentPtIx);
            if (clinicalFindingValue.getId() != null) {
                clinicalFindingValueFacade.edit(clinicalFindingValue);
            }
            clinicalFindingValue = null;
        }

        JsfUtil.addSuccessMessage("Approved");

    }

    public void sendSmsForPatientReport() {
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("Nothing to approve");
            return;
        }
        if (currentPatientReport.getDataEntered() == false) {
            JsfUtil.addErrorMessage("First Save report");
            return;
        }
        if (currentPatientReport.getApproved() == false) {
            JsfUtil.addErrorMessage("First Approve report");
            return;
        }

        if (billOf(currentPtIx) == null) {
            JsfUtil.addErrorMessage("This report has no bill. The SMS was not sent.");
            return;
        }

        String currentSMSReceipientNumber = currentPtIx.getBillItem().getBill().getPatient().getPerson().getSmsNumber();

        if (currentSMSReceipientNumber != null && !currentSMSReceipientNumber.trim().isEmpty()) {

            String jpql = "Select e from Sms e where e.pending=true and e.retired=false "
                    + " and e.smsType =:smsType and e.patientReport =:pr ";
            Map<String, Object> params = new HashMap<>();
            params.put("pr", currentPatientReport);
            params.put("smsType", MessageType.LabReport);

            Sms sms = smsFacade.findFirstByJpql(jpql, params, TemporalType.TIMESTAMP);

            Sms currentSMS = null;

            String ptMobile = currentSMSReceipientNumber.trim();

            if (sms != null) {

                if (!sms.getReceipientNumber().equalsIgnoreCase(ptMobile)) {
                    sms.setReceipientNumber(ptMobile);
                    smsFacade.edit(sms);
                }

                currentSMS = sms;

            } else {

                Sms e = new Sms();
                e.setCreatedAt(new Date());
                e.setCreater(sessionController.getLoggedUser());
                e.setBill(currentPtIx.getBillItem().getBill());
                e.setPatientReport(currentPatientReport);
                e.setPatientInvestigation(currentPtIx);
                e.setCreatedAt(new Date());
                e.setSmsType(MessageType.LabReport);
                e.setCreater(sessionController.getLoggedUser());
                e.setReceipientNumber(currentPtIx.getBillItem().getBill().getPatient().getPerson().getSmsNumber());
                e.setSendingMessage(smsBody(currentPatientReport));
                e.setDepartment(getSessionController().getLoggedUser().getDepartment());
                e.setInstitution(getSessionController().getLoggedUser().getInstitution());
                e.setPending(true);
                e.setSendingFailed(false);
                getSmsFacade().create(e);

                currentSMS = e;

                if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                    labTestHistoryController.addReportCreateSentManualSMSHistory(currentPtIx, currentPatientReport, e);
                }
            }

            Boolean sent = smsManager.sendSms(currentSMS);

            if (sent) {
                currentSMS.setSentSuccessfully(true);
                currentSMS.setPending(false);
                getSmsFacade().edit(currentSMS);

                if (!currentPatientReport.getSendSMSComplete()) {
                    currentPatientReport.setSendSMSComplete(true);
                    getFacade().edit(currentPatientReport);
                }

                if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                    labTestHistoryController.addReportSentManualSMSHistory(currentPatientReport.getPatientInvestigation(), currentPatientReport, currentSMS);
                }
                JsfUtil.addSuccessMessage("SMS Sent");

            } else {
                currentSMS.setSendingFailed(true);
                smsFacade.edit(currentSMS);

                if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                    labTestHistoryController.addSentSMSFailureHistory(currentPatientReport.getPatientInvestigation(), currentPatientReport, currentSMS, currentSMS.getReceivedMessage());
                }

                JsfUtil.addErrorMessage("SMS Sent Failed");
            }
        } else {
            JsfUtil.addErrorMessage("Parient Mobile Number is Missing");
        }
    }

    public void sendEmailForPatientReport() {
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("No patient report selected");
            return;
        }
        if (currentPatientReport.getPatientInvestigation() == null) {
            JsfUtil.addErrorMessage("Internal Error");
            return;
        }
        if (currentPatientReport.getPatientInvestigation().getBillItem() == null) {
            JsfUtil.addErrorMessage("Internal Error");
            return;
        }
        if (currentPatientReport.getPatientInvestigation().getBillItem().getBill() == null) {
            JsfUtil.addErrorMessage("Internal Error");
            return;
        }

        Bill bill = currentPatientReport.getPatientInvestigation().getBillItem().getBill();
        if (bill.getBalance() > 0.99) {
            JsfUtil.addErrorMessage("Bill is NOT Fully Settled. Please settle the bill first before sending an email");
            return;
        }

        if (!currentPatientReport.getDataEntered()) {
            JsfUtil.addErrorMessage("First Save report");
            return;
        }
        if (!currentPatientReport.getApproved()) {
            JsfUtil.addErrorMessage("First Approve report");
            return;
        }

        if (receipientEmail == null || receipientEmail.isEmpty()) {
            JsfUtil.addErrorMessage("No recipient Email");
            return;
        }
        if (!CommonFunctions.isValidEmail(receipientEmail)) {
            JsfUtil.addErrorMessage("Recipient Email is NOT valid");
            return;
        }

        AppEmail email = new AppEmail();
        email.setCreatedAt(new Date());
        email.setCreater(sessionController.getLoggedUser());
        email.setReceipientEmail(receipientEmail);
        email.setMessageSubject(emailSubject(currentPatientReport));
        email.setMessageBody(emailBody(currentPatientReport));
        email.setDepartment(sessionController.getLoggedUser().getDepartment());
        email.setInstitution(sessionController.getLoggedUser().getInstitution());
        email.setBill(bill);
        email.setPatientReport(currentPatientReport);
        email.setPatientInvestigation(currentPatientReport.getPatientInvestigation());
        email.setMessageType(MessageType.LabReport);
        email.setSentSuccessfully(false);
        email.setPending(true);
        getEmailFacade().create(email);

        if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
            labTestHistoryController.addReportCreateEmailHistory(currentPtIx, currentPatientReport, email);
        }

        try {
            boolean success = emailManagerEjb.sendEmail(
                    Collections.singletonList(email.getReceipientEmail()),
                    email.getMessageBody(),
                    email.getMessageSubject(),
                    true
            );

            if (success) {
                email.setSentAt(new Date());
                email.setSentSuccessfully(true);
                email.setPending(false);

                emailFacade.edit(email);

                if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                    labTestHistoryController.addReportSentEmailHistory(currentPatientReport.getPatientInvestigation(), currentPatientReport, email);
                }

                if (!currentPatientReport.getSendEmailComplete()) {
                    currentPatientReport.setSendEmailComplete(true);
                    getFacade().edit(currentPatientReport);
                }

                JsfUtil.addSuccessMessage("Email Sent Successfully");
            } else {
                if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                    labTestHistoryController.addSentEmailFailureHistory(currentPatientReport.getPatientInvestigation(), currentPatientReport, email, "");
                }
                JsfUtil.addErrorMessage("Sending Email Failed");
            }

        } catch (Exception ex) {
            JsfUtil.addErrorMessage("Sending Email Failed");
            Logger.getLogger(this.getClass().getName()).log(Level.SEVERE,
                    "Failed to process Email ID: " + (email != null ? email.getId() : "unknown"), ex);
        }
    }

    public void reverseApprovalOfPatientReport() {
        Date startTime = new Date();
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("Nothing to approve");
            return;
        }
        if (!webUserController.hasPrivilege("LabDeAutherizing")) {
            JsfUtil.addErrorMessage("You do not have the privilege to reverse the approval of this report.");
            return;
        }
        if (currentPatientReport.getDataEntered() == false) {
            JsfUtil.addErrorMessage("First Save report");
            return;
        }
        if (currentPatientReport.getApproved() == false) {
            JsfUtil.addErrorMessage("First Approve report");
            return;
        }
        if (refuseIfValuesChangedElsewhere()) {
            return;
        }
        getCurrentPtIx().setApproved(false);
        currentPtIx.setCancelled(Boolean.FALSE);
        currentPtIx.setCancelledAt(Calendar.getInstance().getTime());
        currentPtIx.setCancelledUser(getSessionController().getLoggedUser());
        currentPtIx.setCancellDepartment(getSessionController().getDepartment());

        currentPtIx.setApproveAt(null);
        currentPtIx.setApproveDepartment(null);
        currentPtIx.setApproveUser(null);

        getPiFacade().edit(currentPtIx);
        currentPatientReport.setApproved(Boolean.FALSE);
        currentPatientReport.setApproveUser(null);
        currentPatientReport.setCancelledAt(Calendar.getInstance().getTime());
        currentPatientReport.setCancellDepartment(getSessionController().getLoggedUser().getDepartment());
        currentPatientReport.setCancellInstitution(getSessionController().getLoggedUser().getInstitution());
        currentPatientReport.setCancelledUser(getSessionController().getLoggedUser());
        getFacade().edit(currentPatientReport);
        getStaffController().setCurrent(getSessionController().getLoggedUser().getStaff());
        getTransferController().setStaff(getSessionController().getLoggedUser().getStaff());
        JsfUtil.addSuccessMessage("Approval Reversed");

        if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
            labTestHistoryController.addApprovalCancelHistory(currentPtIx, currentPatientReport);
        }

//      When canceling approval, remove unsent SMS related to that report
        String jpql = "Select e from Sms e where e.pending=true and e.retired=false "
                + " and e.smsType = :smsType and e.patientReport =:pr ";
        Map<String, Object> params = new HashMap<>();
        params.put("pr", currentPatientReport);
        params.put("smsType", MessageType.LabReport);

        List<Sms> smses = smsFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);

        if (smses != null && !smses.isEmpty()) {

            int successCount = 0;
            for (Sms s : smses) {
                s.setRetired(true);
                s.setRetiredAt(new Date());
                s.setRetirer(sessionController.getLoggedUser());
                s.setRetireComments("Due to the cancellation of approval of the report");

                smsFacade.edit(s);
                successCount++;
            }

        }

        try {
            if (CommonFunctions.isValidEmail(getSessionController().getLoggedUser().getInstitution().getOwnerEmail())) {
                AppEmail e = new AppEmail();
                e.setCreatedAt(new Date());
                e.setCreater(sessionController.getLoggedUser());

                e.setReceipientEmail(getSessionController().getLoggedUser().getInstitution().getOwnerEmail());
                e.setMessageSubject("This Report is Reversed after Athorizing");
                e.setMessageBody(cancelApprovalEmailMessageBody(currentPatientReport));
//                e.setAttachment1(createPDFAndSaveAsaFile());

                e.setSenderPassword(getCurrentPatientReport().getApproveInstitution().getEmailSendingPassword());
                e.setSenderUsername(getCurrentPatientReport().getApproveInstitution().getEmailSendingUsername());
                e.setSenderEmail(getCurrentPatientReport().getApproveInstitution().getEmail());

                e.setDepartment(getSessionController().getLoggedUser().getDepartment());
                e.setInstitution(getSessionController().getLoggedUser().getInstitution());

                e.setSentSuccessfully(false);

                getEmailFacade().create(e);
            }

        } catch (Exception e) {
        }

        if (currentPatientReport.getPatientInvestigation().getInvestigation().isCalculatedRequerd()) {
            calculatedRequerd = true;
        } else {
            calculatedRequerd = false;
        }

    }

    public void printPatientReport() {
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("Nothing to approve");
            return;
        }

        if (currentPtIx == null) {
            JsfUtil.addErrorMessage("Patient investigation not found");
            return;
        }

        if (!markReportAsPrinted(sessionController.getDepartment(), sessionController.getInstitution())) {
            return;
        }

        laboratoryManagementController.addReportPrintHistory(currentPatientReport.getId());

    }

    /**
     * Records the print on FRESH copies of the report and its investigation.
     * <p>
     * The session copies ({@code currentPatientReport} / {@code currentPtIx})
     * may have been loaded before another user approved the report. Merging
     * those stale objects would write back approved=false and wipe the
     * approve user/time and QR codes while keeping printed=true. So only the
     * print fields are changed, on rows re-read from the database (bypassing
     * the shared cache), and the session copies are then replaced with them.
     */
    private boolean markReportAsPrinted(Department printingDepartment, Institution printingInstitution) {
        PatientReport freshReport = getFacade().findWithoutCache(currentPatientReport.getId());
        if (freshReport == null) {
            JsfUtil.addErrorMessage("Patient report not found");
            return false;
        }

        Date printingTime = new Date();

        PatientInvestigation freshPtIx = null;
        if (currentPtIx != null && currentPtIx.getId() != null) {
            freshPtIx = getPiFacade().findWithoutCache(currentPtIx.getId());
        }
        if (freshPtIx != null) {
            freshPtIx.setPrinted(true);
            freshPtIx.setPrintingAt(printingTime);
            freshPtIx.setPrintingUser(sessionController.getLoggedUser());
            freshPtIx.setPrintingDepartment(sessionController.getDepartment());
            getPiFacade().edit(freshPtIx);
            currentPtIx = freshPtIx;
        }

        freshReport.setPrinted(Boolean.TRUE);
        freshReport.setPrintingAt(printingTime);
        freshReport.setPrintingDepartment(printingDepartment);
        freshReport.setPrintingInstitution(printingInstitution);
        freshReport.setPrintingUser(sessionController.getLoggedUser());
        getFacade().edit(freshReport);
        currentPatientReport = freshReport;
        // Same report, fresh copy: its values are the database values now.
        rememberLoadedValues();
        return true;
    }

    public void reportExport() {
        laboratoryManagementController.addReportExportHistory(currentPatientReport.getId());
    }

    public void printUnapprovedReport() {
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("Nothing to print");
            return;
        }
        laboratoryManagementController.addUnapprovedReportPrintHistory(currentPatientReport.getId());
    }

    public void exportUnapprovedReport() {
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("Nothing to export");
            return;
        }
        laboratoryManagementController.addUnapprovedReportExportHistory(currentPatientReport.getId());
    }

    public void printPatientLabReport() {
        if (currentPatientReport == null) {
            JsfUtil.addErrorMessage("Nothing to approve");
            return;
        }
        markReportAsPrinted(getSessionController().getLoggedUser().getDepartment(),
                getSessionController().getLoggedUser().getInstitution());
    }

//    public void pdfPatientReport() throws DocumentException, com.lowagie.text.DocumentException, IOException {
////        long serialVersionUID = 626953318628565053L;
//        //System.out.println("enter 1");
////        long serialVersionUID = 626953318628565053L;
//        //        long serialVersionUID = 626953318628565053L;
//        //        long serialVersionUID = 626953318628565053L;
//        //        long serialVersionUID = 626953318628565053L;
//        FacesContext facesContext = FacesContext.getCurrentInstance();
//        HttpServletResponse response = (HttpServletResponse) facesContext.getExternalContext().getResponse();
//        //System.out.println("enter 2");
//        response.reset();
//
//        String pdf_url = commonController.getBaseUrl() + "faces/lab/patient_report.xhtml";
//
//        response.setHeader(pdf_url, "application/pdf");
//        //System.out.println("enter 3");
//        OutputStream outputStream = response.getOutputStream();
//        //System.out.println("enter 4");
//        URL url = new URL(pdf_url);
//        InputStream pdfInputStream = url.openStream();
//        byte[] byteBuffer = new byte[2048];
//        int byteRead;
//        while ((byteRead = pdfInputStream.read(byteBuffer)) > 0) {
//            outputStream.write(byteBuffer, 0, byteRead);
//        }
//        outputStream.flush();
//        pdfInputStream.close();
//
//        facesContext.responseComplete();
//
//    }
    public void createPDF() {
//        FacesContext facesContext = FacesContext.getCurrentInstance();
//        ExternalContext externalContext = facesContext.getExternalContext();
//        HttpSession session = (HttpSession) externalContext.getSession(true);
////        String url = "http://localhost:8080/new/faces/lab/lab/patient_report_print.xhtml:jsessionid=" + session.getId() + "?pdf=true";
//        String url = commonController.getBaseUrl() + "faces/requests/report.xhtml?id=" + securityController.encrypt(currentPatientReport.getId() + "");
//        try {
//            ITextRenderer renderer = new ITextRenderer();
//            renderer.setDocument(new URL(url).toString());
//            renderer.layout();
//            HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
//            response.reset();
//            response.setContentType("application/pdf");
//            response.setHeader("Content-Disposition", "inline; filename=\"print.pdf\"");
//            OutputStream outputStream = response.getOutputStream();
//            renderer.createPDF(outputStream);
//            JsfUtil.addSuccessMessage("PDF Created");
//        } catch (Exception e) {
//            e.printStackTrace();
//        }
//        facesContext.responseComplete();
    }

//    public String createPDFAndSaveAsaFile() {
//        String temId = currentPatientReport.getId() + "";
//        temId = securityController.encrypt(temId);
//        try {
//            temId = URLEncoder.encode(temId, "UTF-8");
//        } catch (UnsupportedEncodingException ex) {
//        }
//        String url = commonController.getBaseUrl() + "faces/requests/report.xhtml?id=" + temId;
//        FileOutputStream fop = null;
//        File file;
//        try {
//            try {
//                url = URLEncoder.encode(url, "UTF-8");
//            } catch (UnsupportedEncodingException ex) {
//            }
//            ITextRenderer renderer = new ITextRenderer();
//            renderer.setDocument(new URL(url).toString());
//
//            renderer.layout();
//            file = new File("/tmp/" + currentPatientReport.getId() + ".pdf");
//            fop = new FileOutputStream(file);
//            if (!file.exists()) {
//                file.createNewFile();
//            }
//            OutputStream outputStream = fop;
//            renderer.createPDF(outputStream);
////            JsfUtil.addSuccessMessage("PDF Created");
////            JsfUtil.addSuccessMessage("PDF Created");
//            return file.getAbsolutePath();
//        } catch (DocumentException | IOException e) {
//        }
//        return "";
//    }
    public String getSelectText() {
        return selectText;
    }

    public void setSelectText(String selectText) {
        this.selectText = selectText;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public PatientReportController() {
    }

    private PatientReportFacade getFacade() {
        return ejbFacade;
    }

    public PatientInvestigation getCurrentPtIx() {
        if (currentPtIx == null) {
            if (currentPatientReport != null) {
                currentPtIx = currentPatientReport.getPatientInvestigation();
            }
        }
        updateRecipientEmail();
        return currentPtIx;
    }

    private void updateRecipientEmail() {
        receipientEmail = null; // Reset first
        if (currentPtIx == null) {
            return;
        }
        BillItem bi = currentPtIx.getBillItem();
        if (bi == null) {
            return;
        }
        Bill bill = bi.getBill();
        if (bill == null) {
            return;
        }
        Patient patient = bill.getPatient();
        if (patient == null) {
            return;
        }
        Person person = patient.getPerson();
        if (person != null) {
            receipientEmail = person.getEmail();
        }
    }

    @EJB
    PatientFacade patientFacade;

    /**
     * The bill of an investigation. It is null for a test that is added in an
     * EMR visit, because that test has no bill item.
     */
    private static Bill billOf(PatientInvestigation pi) {
        return pi == null || pi.getBillItem() == null ? null : pi.getBillItem().getBill();
    }

    /**
     * The date for the patient age on a report: the created date of the bill.
     * With no bill, it is the encounter date, then the created date of the
     * investigation, then now.
     */
    private static Date dateForAge(PatientInvestigation pi) {
        Bill bill = billOf(pi);
        if (bill != null) {
            return bill.getCreatedAt();
        }
        if (pi.getEncounter() != null && pi.getEncounter().getEncounterDate() != null) {
            return pi.getEncounter().getEncounterDate();
        }
        return pi.getCreatedAt() != null ? pi.getCreatedAt() : new Date();
    }

    /**
     * A report needs the sex of the patient. Call this before a report is made.
     *
     * @return true, with a message for the user, when the patient has no sex
     */
    public boolean refuseWhenSexIsMissing(PatientInvestigation pi) {
        if (pi == null || pi.getPatient() == null) {
            return false;
        }
        return refuseWhenSexIsMissing(patientFacade.findWithoutCache(pi.getPatient().getId()));
    }

    private boolean refuseWhenSexIsMissing(Patient pt) {
        if (pt == null || pt.getPerson() == null || pt.getPerson().getSex() != null) {
            return false;
        }
        JsfUtil.addErrorMessage("Patient Gender is Invalid or Missing");
        return true;
    }

    /**
     * For the methods that pages call as an action listener. The exception makes
     * JSF skip the action of the button, so that the page does not open the
     * report that was open before, which can be of another patient.
     */
    private void stopActionWhenSexIsMissing(PatientInvestigation pi) {
        if (refuseWhenSexIsMissing(pi)) {
            throw new AbortProcessingException("The patient has no sex. No report was made.");
        }
    }

    /**
     * Retires the reports of an investigation that could not be completed.
     */
    public void retireReportsOfInvestigation(PatientInvestigation pi, String comments) {
        List<PatientReport> reports = patientReports(pi);
        if (reports == null) {
            return;
        }
        for (PatientReport r : reports) {
            r.setRetired(Boolean.TRUE);
            r.setRetiredAt(new Date());
            r.setRetirer(getSessionController().getLoggedUser());
            r.setRetireComments(comments);
            getFacade().edit(r);
        }
    }

    public PatientReport createNewPatientReportForRequests(PatientInvestigation pi, Investigation ix) {
        PatientReport r = null;
        if (pi != null && ix != null) {
            r = new PatientReport();
            Patient pt = patientFacade.findWithoutCache(pi.getPatient().getId());

            r.setPatientName(pt.getPerson().getNameWithTitle());
            r.setPatientAge(pt.getAgeOnBilledDate(pi.getBillItem().getBill().getCreatedAt()));
            r.setPatientGender(pt.getPerson().getSex().getLabel());
            r.setCreatedAt(Calendar.getInstance(TimeZone.getTimeZone("IST")).getTime());
            r.setCreater(getSessionController().getLoggedUser());
            r.setItem(ix);
            r.setDataEntryDepartment(sessionController.getLoggedUser().getDepartment());
            r.setDataEntryInstitution(sessionController.getLoggedUser().getInstitution());
            getFacade().create(r);
            r.setPatientInvestigation(pi);
            getPrBean().addPatientReportItemValuesForReport(r);
//            getEjbFacade().edit(r);
//            setCurrentPatientReport(r);
            pi.getPatientReports().add(r);
            getPiFacade().edit(pi);
//            getCommonReportItemController().setCategory(ix.getReportFormat());
        } else {
            JsfUtil.addErrorMessage("No ptIx or Ix selected to add");
        }
        return r;
    }

    public PatientReport getUnapprovedPatientReport(PatientInvestigation pi) {
        String j = "select r from PatientReport r "
                + " where r.patientInvestigation = :pi "
                + " and (r.approved = :a or r.approved is null) "
                + " order by r.id desc";

        Map m = new HashMap();
        m.put("pi", pi);
        m.put("a", false);
        PatientReport r = getFacade().findFirstByJpql(j, m);
        return r;
    }

    public PatientReport createNewPatientReport(PatientInvestigation pi, Investigation ix) {
        String sampleIDs = "";
        List<PatientSampleComponant> pscs = patientInvestigationController.getPatientSampleComponentsByInvestigation(pi);
        if (pscs != null) {
            for (PatientSampleComponant psc : pscs) {
                if (!psc.getPatientSample().getSampleRejected()) {
                    sampleIDs += psc.getPatientSample().getIdStr() + " ";
                }

            }
        }
        return createNewPatientReport(pi, ix, sampleIDs);
    }

    public boolean hasWarningFlagInPatientReport() {
        List<PatientReportItemValue> reportItems = getCurrentPatientReport().getPatientReportItemValues();

        if (reportItems == null || reportItems.isEmpty()) {
            return false;
        }

        return reportItems.stream().anyMatch(item -> item.getInvestigationItem() != null
                && item.getInvestigationItem().getIxItemType() == InvestigationItemType.WarningFlag);
    }

    public PatientReport createNewPatientReportForUpload(PatientInvestigation pi, Investigation ix) {
        String sampleIDs = "";
        List<PatientSampleComponant> pscs = patientInvestigationController.getPatientSampleComponentsByInvestigation(pi);
        if (pscs != null) {
            for (PatientSampleComponant psc : pscs) {
                sampleIDs += psc.getPatientSample().getIdStr() + " ";
            }
        }
        return createNewPatientReportForUpload(pi, ix, sampleIDs);
    }

    public PatientReport createNewPatientReport(PatientInvestigation pi, Investigation ix, String sampleIds) {
        PatientReport r = null;
        if (pi != null && pi.getId() != null && ix != null) {
            r = new PatientReport();
            Patient pt = patientFacade.findWithoutCache(pi.getPatient().getId());

            r.setPatientName(pt.getPerson().getNameWithTitle());
            r.setPatientAge(pt.getAgeOnBilledDate(dateForAge(pi)));
            r.setPatientGender(pt.getPerson().getSex().getLabel());
            r.setReportType(ReportType.GENARATE);
            r.setSampleIDs(sampleIds);
            r.setRequiresImmediateDoctorReview(false);
            r.setCreatedAt(new Date());
            r.setCreater(getSessionController().getLoggedUser());
            r.setItem(ix);
            r.setDataEntryDepartment(sessionController.getLoggedUser().getDepartment());
            r.setDataEntryInstitution(sessionController.getLoggedUser().getInstitution());
            if (r.getTransInvestigation() != null) {
                if (r.getTransInvestigation().getReportFormat() != null) {
                    r.setReportFormat(r.getTransInvestigation().getReportFormat());
                } else {
                    ReportFormat nrf = reportFormatController.getValidReportFormat();
                    r.setReportFormat(nrf);
                }
            }

            r.setPatientInvestigation(pi);
            getFacade().create(r);
            getPrBean().addPatientReportItemValuesForReport(r);
            getFacade().edit(r);
            setCurrentPatientReport(r);
            pi.getPatientReports().add(r);
            pi.setStatus(PatientInvestigationStatus.SAMPLE_INTERFACED);
            pi.setPerformed(true);
            pi.setPerformDepartment(sessionController.getDepartment());
            pi.setPerformInstitution(sessionController.getInstitution());
            pi.setPerformedAt(new Date());
            pi.setPerformedUser(sessionController.getLoggedUser());

            pi.setPrinted(false);
            pi.setPrintingAt(null);
            pi.setPrintingDepartment(null);
            pi.setPrintingInstitution(null);
            pi.setPrintingUser(null);

            piFacade.edit(pi);
            getCommonReportItemController().setCategory(ix.getReportFormat());
        } else {
            JsfUtil.addErrorMessage("No ptIx or Ix selected to add");
        }
        return r;
    }

    public PatientReport createNewPatientReportForUpload(PatientInvestigation pi, Investigation ix, String sampleIds) {
        PatientReport r = null;
        if (pi != null && pi.getId() != null && ix != null) {
            r = new PatientReport();
            Patient pt = patientFacade.findWithoutCache(pi.getPatient().getId());

            r.setPatientName(pt.getPerson().getNameWithTitle());
            r.setPatientAge(pt.getAgeOnBilledDate(pi.getBillItem().getBill().getCreatedAt()));
            r.setPatientGender(pt.getPerson().getSex().getLabel());
            r.setSampleIDs(sampleIds);
            r.setReportType(ReportType.UPLOAD);
            r.setCreatedAt(Calendar.getInstance(TimeZone.getTimeZone("IST")).getTime());
            r.setCreater(getSessionController().getLoggedUser());
            r.setItem(ix);
            r.setDataEntryDepartment(sessionController.getLoggedUser().getDepartment());
            r.setDataEntryInstitution(sessionController.getLoggedUser().getInstitution());
            if (r.getTransInvestigation() != null) {
                if (r.getTransInvestigation().getReportFormat() != null) {
                    r.setReportFormat(r.getTransInvestigation().getReportFormat());
                } else {
                    ReportFormat nrf = reportFormatController.getValidReportFormat();
                    r.setReportFormat(nrf);
                }
            }
            getFacade().create(r);
            r.setPatientInvestigation(pi);
            getFacade().edit(r);
            setCurrentPatientReport(r);
            pi.getPatientReports().add(r);
            pi.setStatus(PatientInvestigationStatus.SAMPLE_INTERFACED);
            pi.setPerformed(true);
            pi.setPerformDepartment(sessionController.getDepartment());
            pi.setPerformInstitution(sessionController.getInstitution());
            pi.setPerformedAt(new Date());
            pi.setPerformedUser(sessionController.getLoggedUser());

            pi.setPrinted(false);
            pi.setPrintingAt(null);
            pi.setPrintingDepartment(null);
            pi.setPrintingInstitution(null);
            pi.setPrintingUser(null);

            piFacade.edit(pi);
            getCommonReportItemController().setCategory(ix.getReportFormat());
        } else {
            JsfUtil.addErrorMessage("No ptIx or Ix selected to add");
        }
        return r;
    }

    public PatientReport createNewPatientTemplateReport(PatientInvestigation pi, Investigation ix) {
        //System.err.println("creating a new patient report");
        PatientReport r = null;
        if (pi != null && pi.getId() != null && ix != null) {
            r = new PatientReport();
            Patient pt = patientFacade.findWithoutCache(pi.getPatient().getId());

            r.setPatientName(pt.getPerson().getNameWithTitle());
            r.setPatientAge(pt.getAgeOnBilledDate(dateForAge(pi)));
            r.setPatientGender(pt.getPerson().getSex().getLabel());
            r.setCreatedAt(Calendar.getInstance(TimeZone.getTimeZone("IST")).getTime());
            r.setCreater(getSessionController().getLoggedUser());
            r.setItem(ix);
            r.setDataEntryDepartment(sessionController.getLoggedUser().getDepartment());
            r.setDataEntryInstitution(sessionController.getLoggedUser().getInstitution());
            if (r.getTransInvestigation() != null) {
                if (r.getTransInvestigation().getReportFormat() != null) {
                    r.setReportFormat(r.getTransInvestigation().getReportFormat());
                } else {
                    ReportFormat nrf = reportFormatController.getValidReportFormat();
                    r.setReportFormat(nrf);
                }
            }
            boolean noBill = billOf(pi) == null;
            if (noBill) {
                // The visit page opens this report from the database, so the
                // row must hold the investigation from the start.
                r.setPatientInvestigation(pi);
            }
            getFacade().create(r);
            r.setPatientInvestigation(pi);
            getPrBean().addPatientReportItemValuesForTemplateReport(r);
//            getEjbFacade().edit(r);
            if (noBill) {
                getFacade().edit(r);
            }
            setCurrentPatientReport(r);
            pi.getPatientReports().add(r);
            getCommonReportItemController().setCategory(ix.getReportFormat());
        } else {
            JsfUtil.addErrorMessage("No ptIx or Ix selected to add");
        }
        return r;
    }

    public PatientReport createNewMicrobiologyReport(PatientInvestigation pi, Investigation ix) {
        PatientReport r = null;
        if (pi != null && pi.getId() != null && ix != null) {
            r = new PatientReport();
            Patient pt = patientFacade.findWithoutCache(pi.getPatient().getId());

            r.setPatientName(pt.getPerson().getNameWithTitle());
            r.setPatientAge(pt.getAgeOnBilledDate(dateForAge(pi)));
            r.setPatientGender(pt.getPerson().getSex().getLabel());
            r.setCreatedAt(Calendar.getInstance(TimeZone.getTimeZone("IST")).getTime());
            r.setReportType(ReportType.GENARATE);
            r.setCreater(getSessionController().getLoggedUser());
            r.setItem(ix);
            if (r.getTransInvestigation() != null) {
                r.setReportFormat(r.getTransInvestigation().getReportFormat());
            } else {
                ReportFormat nrf = reportFormatController.getValidReportFormat();
                r.setReportFormat(nrf);
            }
            boolean noBill = billOf(pi) == null;
            if (noBill) {
                // The visit page opens this report from the database, so the
                // row must hold the investigation from the start.
                r.setPatientInvestigation(pi);
            }
            getFacade().create(r);
            r.setPatientInvestigation(pi);
            // Only create the non-antibiotic values (memos, etc.) on navigation.
            // The antibiotic sensitivity list is added manually per group via "Add Group".
            getPrBean().addMicrobiologyNonAntibioticReportItemValuesForReport(r);

            if (noBill) {
                getFacade().edit(r);
            }
            setCurrentPatientReport(r);
            pi.getPatientReports().add(r);

            // Prefill the group name field so the user can add the first antibiotic group.
            String gName = configOptionApplicationController.getLongTextValueByKey("First Antibiotic List Group Name in Microbiology Report", "Antibiotic Sensitivity Test");
            setGroupName(gName);
            getCommonReportItemController().setCategory(ix.getReportFormat());
        } else {
            JsfUtil.addErrorMessage("No ptIx or Ix selected to add");
        }
        return r;
    }

    public void setCurrentPtIx(PatientInvestigation currentPtIx) {
        this.currentPtIx = currentPtIx;
        updateRecipientEmail();
    }

    public PatientReportBean getPrBean() {
        return prBean;
    }

    public void setPrBean(PatientReportBean prBean) {
        this.prBean = prBean;
    }

    public ReportFormatController getReportFormatController() {
        return reportFormatController;
    }

    public void setReportFormatController(ReportFormatController reportFormatController) {
        this.reportFormatController = reportFormatController;
    }

    public CommonReportItemController getCommonReportItemController() {
        return commonReportItemController;
    }

    public void setCommonReportItemController(CommonReportItemController commonReportItemController) {
        this.commonReportItemController = commonReportItemController;
    }

    public PatientReport getCurrentPatientReport() {
        if (currentPatientReport != null && currentPatientReport.getId() != null
                && !currentPatientReport.getId().equals(loadedValuesReportId)) {
            rememberLoadedValues();
        }
        return currentPatientReport;
    }

    /**
     * Id of the report this session holds, as the report pages post it in
     * {@link PatientReportPageGuard#PARAM}. Empty when there is no report.
     */
    public String getPageReportId() {
        if (currentPatientReport == null || currentPatientReport.getId() == null) {
            return "";
        }
        return currentPatientReport.getId().toString();
    }

    /**
     * Whether the report id a page posted is the report this session holds.
     * False means the post comes from a stale tab that shows another report.
     */
    public boolean isPageReportCurrent(String postedReportId) {
        String posted = postedReportId == null ? "" : postedReportId.trim();
        return getPageReportId().equals(posted);
    }

    /**
     * Records the values of the current report as this session loaded or last
     * saved them, so a later save can see values another session changed in
     * the meantime (see {@link #refuseIfValuesChangedElsewhere()}).
     */
    private void rememberLoadedValues() {
        loadedValues = new HashMap<>();
        loadedValuesReportId = null;
        if (currentPatientReport == null || currentPatientReport.getId() == null) {
            return;
        }
        loadedValuesReportId = currentPatientReport.getId();
        loadedValues = currentValueSignatures();
    }

    /**
     * Keeps the report that is open now, with its values as they were loaded.
     * To set the report again would take unsaved values as the loaded ones, and
     * the next save would then refuse them as a change of another user.
     *
     * @return the action that opens this report again as it was
     */
    public Runnable keepOpenReport() {
        final PatientReport report = currentPatientReport;
        final PatientInvestigation ptIx = currentPtIx;
        final Investigation investigation = currentReportInvestigation;
        final Long valuesReportId = loadedValuesReportId;
        final Map<Long, String> values = loadedValues;
        return () -> {
            currentPatientReport = report;
            currentPtIx = ptIx;
            currentReportInvestigation = investigation;
            loadedValuesReportId = valuesReportId;
            loadedValues = values;
            if (report != null && report.getItem() != null) {
                getCommonReportItemController().setCategory(report.getItem().getReportFormat());
            }
        };
    }

    /**
     * Records one value row as saved by this session. Call it only after the
     * row was written to the database.
     */
    private void rememberSavedValue(PatientReportItemValue v) {
        if (v == null || v.getId() == null || loadedValues == null || currentPatientReport == null
                || currentPatientReport.getId() == null || !currentPatientReport.getId().equals(loadedValuesReportId)) {
            return;
        }
        loadedValues.put(v.getId(), valueSignature(v.getStrValue(), v.getDoubleValue(), v.getLobValue()));
    }

    private Map<Long, String> currentValueSignatures() {
        Map<Long, String> signatures = new HashMap<>();
        if (currentPatientReport == null || currentPatientReport.getPatientReportItemValues() == null) {
            return signatures;
        }
        for (PatientReportItemValue v : currentPatientReport.getPatientReportItemValues()) {
            if (v != null && v.getId() != null) {
                signatures.put(v.getId(), valueSignature(v.getStrValue(), v.getDoubleValue(), v.getLobValue()));
            }
        }
        return signatures;
    }

    private static String valueSignature(String strValue, Double doubleValue, String lobValue) {
        return (strValue == null ? "" : strValue)
                + "\u0001" + (doubleValue == null ? "" : doubleValue.toString())
                + "\u0001" + (lobValue == null ? "" : lobValue);
    }

    /**
     * Stops a save that would overwrite values another session saved after
     * this session loaded the report.
     * <p>
     * Saving merges the whole report with all its values (cascade), so a
     * session that holds an old copy would write its old (often empty) values
     * over newer results. A value conflicts when the database copy differs
     * both from what this session loaded and from what this session now holds.
     * On a conflict nothing is saved, the report is reloaded from the database
     * and the user sees a message.
     *
     * @return true when the save must stop.
     */
    /**
     * Reads the approval flag of the report from the database, not from the
     * copy held in this session, which can be stale.
     */
    private boolean isPatientReportApprovedInDatabase(PatientReport report) {
        if (report == null || report.getId() == null) {
            return false;
        }
        String jpql = "select r.approved from PatientReport r where r.id = :rid";
        Map<String, Object> params = new HashMap<>();
        params.put("rid", report.getId());
        List<Object> rows = getFacade().findObjectByJpql(jpql, params, null);
        return rows != null && !rows.isEmpty() && Boolean.TRUE.equals(rows.get(0));
    }

    private boolean refuseIfValuesChangedElsewhere() {
        if (currentPatientReport == null || currentPatientReport.getId() == null
                || loadedValues == null || !currentPatientReport.getId().equals(loadedValuesReportId)) {
            return false;
        }
        String jpql = "select v.id, v.strValue, v.doubleValue, v.lobValue "
                + " from PatientReportItemValue v "
                + " where v.patientReport.id = :rid";
        Map<String, Object> params = new HashMap<>();
        params.put("rid", currentPatientReport.getId());
        List<Object[]> rows = getPirivFacade().findObjectsArrayByJpql(jpql, params, null);
        if (rows == null) {
            rows = new ArrayList<>();
        }
        Map<Long, String> held = currentValueSignatures();
        Set<Long> idsInDatabase = new HashSet<>();
        boolean changedElsewhere = false;
        for (Object[] row : rows) {
            Long valueId = (Long) row[0];
            idsInDatabase.add(valueId);
            String loaded = loadedValues.get(valueId);
            if (loaded == null) {
                continue;
            }
            String inDatabase = valueSignature((String) row[1], (Double) row[2], (String) row[3]);
            if (!inDatabase.equals(loaded) && !inDatabase.equals(held.get(valueId))) {
                changedElsewhere = true;
                break;
            }
        }
        // A value this session loaded and still holds, but which is no longer in
        // the database, was deleted by another session (for example an organism
        // removed). Saving it would write it back. A value this session removed
        // itself is no longer in its list, so it is not counted.
        if (!changedElsewhere) {
            for (Long loadedId : loadedValues.keySet()) {
                if (held.containsKey(loadedId) && !idsInDatabase.contains(loadedId)) {
                    changedElsewhere = true;
                    break;
                }
            }
        }
        if (!changedElsewhere) {
            return false;
        }
        PatientReport fresh = getFacade().findWithoutCache(currentPatientReport.getId());
        if (fresh != null) {
            setCurrentPatientReport(fresh);
        }
        JsfUtil.addErrorMessage("Nothing was saved. Another user changed this report after you opened it. "
                + "The report now shows the newest values. Check them and enter your changes again.");
        reloadCurrentPage();
        return true;
    }

    /**
     * Reloads the whole page after a refused save, so the input boxes show the
     * reloaded values (an AJAX auto-save updates only the report view) and the
     * message is shown. Messages are kept across the redirect.
     */
    private void reloadCurrentPage() {
        FacesContext context = FacesContext.getCurrentInstance();
        if (context == null || !context.isPostback() || context.getViewRoot() == null) {
            return;
        }
        try {
            context.getExternalContext().getFlash().setKeepMessages(true);
            context.getExternalContext().redirect(context.getApplication().getViewHandler()
                    .getRedirectURL(context, context.getViewRoot().getViewId(), Collections.emptyMap(), false));
            context.responseComplete();
        } catch (IOException e) {
            System.err.println("Reload of the patient report page failed: " + e.getMessage());
        }
    }

    /**
     * Multi-page lab reports are off unless the hospital turns this option on.
     */
    public boolean isMultiPageEnabled() {
        return configOptionApplicationController.getBooleanValueByKey(ReportPageSettings.CONFIG_KEY_ENABLED, false);
    }

    /**
     * Number of pages of the current report's template: the highest page of any
     * non-retired template item, at least 1.
     */
    public int getCurrentReportPageCount() {
        if (currentPatientReport == null || currentPatientReport.getItem() == null) {
            return 1;
        }
        int pages = 1;
        for (InvestigationItem ii : currentPatientReport.getItem().getReportItems()) {
            // hidden page-settings items do not make a page: only real content does
            if (ii != null && !ii.isRetired() && !ReportPageSettings.isSettingsItem(ii)) {
                pages = Math.max(pages, ReportPageSettings.pageOf(ii));
            }
        }
        return pages;
    }

    public boolean isCurrentReportMultiPage() {
        // Only General (absolute-positioned) reports can have more than one page
        if (currentPatientReport == null
                || !(currentPatientReport.getItem() instanceof Investigation)
                || ((Investigation) currentPatientReport.getItem()).getReportType() != InvestigationReportType.General) {
            return false;
        }
        return isMultiPageEnabled() && getCurrentReportPageCount() > 1;
    }

    /**
     * Values of the current report that belong on page 1. For a single-page
     * report (or with the option off) this is the unchanged full list.
     */
    public List<PatientReportItemValue> getPageOneItemValues() {
        return getItemValuesForPage(1);
    }

    public List<PatientReportItemValue> getItemValuesForPage(int page) {
        if (currentPatientReport == null) {
            return new ArrayList<>();
        }
        List<PatientReportItemValue> all = currentPatientReport.getPatientReportItemValues();
        if (!isCurrentReportMultiPage()) {
            return page == 1 ? all : new ArrayList<>();
        }
        List<PatientReportItemValue> onPage = new ArrayList<>();
        for (PatientReportItemValue v : all) {
            if (v.getInvestigationItem() == null || ReportPageSettings.pageOf(v.getInvestigationItem()) == page) {
                onPage.add(v);
            }
        }
        return onPage;
    }

    /**
     * Template items of the current report that belong on page 1, without the
     * hidden page-settings items.
     */
    public List<InvestigationItem> getPageOneReportItems() {
        return getReportItemsForPage(1);
    }

    public List<InvestigationItem> getReportItemsForPage(int page) {
        if (currentPatientReport == null || currentPatientReport.getItem() == null) {
            return new ArrayList<>();
        }
        List<InvestigationItem> all = currentPatientReport.getItem().getReportItems();
        if (!isCurrentReportMultiPage()) {
            return page == 1 ? all : new ArrayList<>();
        }
        List<InvestigationItem> onPage = new ArrayList<>();
        for (InvestigationItem ii : all) {
            if (ReportPageSettings.pageOf(ii) == page && !ReportPageSettings.isSettingsItem(ii)) {
                onPage.add(ii);
            }
        }
        return onPage;
    }

    /**
     * Page numbers 2..N of the current report; empty for a single-page report,
     * so the extra page boxes add nothing to today's markup.
     */
    public List<Integer> getExtraPageNumbers() {
        List<Integer> extra = new ArrayList<>();
        if (isCurrentReportMultiPage()) {
            int pages = getCurrentReportPageCount();
            for (int p = 2; p <= pages; p++) {
                extra.add(p);
            }
        }
        return extra;
    }

    /**
     * Hidden settings item of a page of the current report's template, or null.
     */
    public InvestigationItem getPageSettingsItem(int page) {
        if (currentPatientReport == null || currentPatientReport.getItem() == null) {
            return null;
        }
        for (InvestigationItem ii : currentPatientReport.getItem().getReportItems()) {
            if (!ii.isRetired() && ReportPageSettings.isSettingsItem(ii) && ReportPageSettings.pageOf(ii) == page) {
                return ii;
            }
        }
        return null;
    }

    public ReportPageSettings getPageSettings(int page) {
        InvestigationItem ii = getPageSettingsItem(page);
        return ii == null ? new ReportPageSettings() : ReportPageSettings.fromJson(ii.getHtmltext());
    }

    /**
     * "Page n of N" for a page of a multi-page report; empty when the page has
     * it switched off or the report has a single page.
     */
    public String getPageNumberText(int page) {
        if (!isCurrentReportMultiPage()) {
            return "";
        }
        ReportPageSettings s = getPageSettings(page);
        return s.isPageNumber() ? s.formatPageNumber(page, getCurrentReportPageCount()) : "";
    }

    /**
     * Placement of "Page n of N": where the settings item was placed in the
     * template designer, otherwise bottom centre.
     */
    public String getPageNumberStyle(int page) {
        InvestigationItem ii = getPageSettingsItem(page);
        if (ii != null && (ii.getRiLeft() != 0 || ii.getRiTop() != 0)) {
            return ii.getCssStyle() + "; position:absolute; z-index:1000;";
        }
        return "position:absolute; bottom:8mm; left:0; width:100%; text-align:center; font-size:9pt; z-index:1000;";
    }

    public PatientReport getLastPatientReport(Investigation ix) {
        String j;
        PatientReport pr;
        Map m = new HashMap();
        if (ix.getReportedAs() == null) {
            m.put("ix", ix);
        } else {
            Investigation ixr = (Investigation) ix.getReportedAs();
            m.put("ix", ixr);
        }
        j = "select pr from PatientReport pr"
                + " where pr.item=:ix "
                + " order by pr.id desc";
        pr = getFacade().findFirstByJpql(j, m);
        return pr;
    }

    public String navigateToCreatedPatientReport(PatientInvestigation pi) {
        String link;
        if (pi == null) {
            JsfUtil.addErrorMessage("No Patient Investigation");
            return null;
        }

        if (pi.getInvestigation().isAlternativeReportAllowed()) {
            link = patientInvestigationController.navigateToAlternativeReportSelector(pi);
        } else {
            link = navigateToNewlyCreatedPatientReport(pi);
        }

        if (pi.getInvestigation().isCalculatedRequerd()) {
            calculatedRequerd = true;
        } else {
            calculatedRequerd = false;
        }

        return link;
    }

    public String navigateToCreatedPatientReport(Long patientInvestigationId) {
        if (patientInvestigationId == null) {
            JsfUtil.addErrorMessage("Error in PatientInvestigation ID");
            return "";
        }

        PatientInvestigation pi = piFacade.findWithoutCache(patientInvestigationId);

        if (pi == null) {
            JsfUtil.addErrorMessage("Error in Patient Investigation");
            return "";
        }

        Patient pt = patientFacade.findWithoutCache(pi.getBillItem().getBill().getPatient().getId());

        if (pt == null) {
            JsfUtil.addErrorMessage("Patient is Invalid");
            return "";
        }

        if (pt.getPerson().getDob() == null) {
            JsfUtil.addErrorMessage("Patient Age is Invalid or Missing");
            return "";
        }

        if (pt.getPerson().getSex() == null) {
            JsfUtil.addErrorMessage("Patient Gender is Invalid or Missing");
            return "";
        }

        laboratoryManagementController.setReportHandoverStaff(null);
        return navigateToCreatedPatientReport(pi);
    }

    @Inject
    LaboratoryManagementController laboratoryManagementController;

    public String navigateToUploadNewPatientReport(PatientInvestigation pi) {
        if (pi == null) {
            JsfUtil.addErrorMessage("No Patient Investigation");
            return null;
        }
        Investigation ix = null;
        if (pi.getInvestigation() == null) {
            JsfUtil.addErrorMessage("No Investigation for Patient Report");
            return null;
        } else {
            ix = (Investigation) pi.getInvestigation();
        }
        if (ix.getReportedAs() != null) {
            ix = (Investigation) pi.getInvestigation().getReportedAs();
        }
        if (!checkAlreadyGeneratedPatientReportsExists(pi)) {
            JsfUtil.addErrorMessage("Already Created Report for this Investigation");
            return null;
        }
        if (refuseWhenSexIsMissing(pi)) {
            return null;
        }

        currentReportInvestigation = ix;
        currentPtIx = pi;
        PatientReport newlyCreatedReport = null;

        newlyCreatedReport = createNewPatientReportForUpload(pi, ix);

        if (newlyCreatedReport == null) {
            JsfUtil.addErrorMessage("Error");
            return null;
        }
        currentPatientReport = newlyCreatedReport;
        rememberLoadedValues();

        getCommonReportItemController().setCategory(ix.getReportFormat());

        patientReportUploadController.setReportUpload(null);
        patientReportUploadController.setPatientInvestigation(pi);

        return "/lab/upload_patient_report?faces-redirect=true";

    }

    /**
     * Returns the data entry page for the given patient report (without the
     * faces-redirect suffix). Microbiology reports open in their own page; all
     * other reports open in the general patient report page.
     */
    public String patientReportPageFor(PatientReport patientReport) {
        if (patientReport != null
                && patientReport.getTransInvestigation() != null
                && patientReport.getTransInvestigation().getReportType() == InvestigationReportType.Microbiology) {
            return "/lab/microbiology_patient_report";
        }
        return "/lab/patient_report";
    }

    public String navigateToNewlyCreatedPatientReport(PatientInvestigation pi) {
        if (pi == null) {
            JsfUtil.addErrorMessage("No Patient Report");
            return null;
        }

        if (!checkAlreadyGeneratedPatientReportsExists(pi)) {
            JsfUtil.addErrorMessage("Another Report of this Investigation has been Approved");
            return null;
        }

        Investigation ix = null;
        if (pi.getInvestigation() == null) {
            JsfUtil.addErrorMessage("No Investigation for Patient Report");
            return null;
        } else {
            ix = (Investigation) pi.getInvestigation();
        }
        if (ix.getReportedAs() != null) {
            ix = (Investigation) pi.getInvestigation().getReportedAs();
        }
        if (refuseWhenSexIsMissing(pi)) {
            return null;
        }

        currentReportInvestigation = ix;
        currentPtIx = pi;
        PatientReport newlyCreatedReport = null;
        if (ix.getReportType() == InvestigationReportType.Microbiology) {
            newlyCreatedReport = createNewMicrobiologyReport(pi, ix);
        } else {
            newlyCreatedReport = createNewPatientReport(pi, ix);
        }

        if (newlyCreatedReport == null) {
            JsfUtil.addErrorMessage("Error");
            return null;
        }

        if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
            labTestHistoryController.addCreateReportHistory(currentPtIx, currentPatientReport);
        }

        currentPatientReport = newlyCreatedReport;
        rememberLoadedValues();
        getCommonReportItemController().setCategory(ix.getReportFormat());

        fillReportFormats(currentPatientReport);

        return patientReportPageFor(currentPatientReport) + "?faces-redirect=true";
    }

    private List<ReportFormat> avalilableReportFormats;

    public List<ReportFormat> fillReportFormats(PatientReport patientReport) {
        avalilableReportFormats = new ArrayList<>();
        if (!patientReport.getApproved()) {
            if (configOptionApplicationController.getBooleanValueByKey("Obtaining the report format related to the logged-in department's site.", false)) {
                avalilableReportFormats = reportFormatController.fillReportFormatsForLoggedDepartmentSite(patientReport);

                if (!avalilableReportFormats.isEmpty()) {
                    if (avalilableReportFormats.size() >= 1) {
                        patientReport.setReportFormat(avalilableReportFormats.get(0));
                    }
                } else {
                    ReportFormat currentPatientReportFormat = (ReportFormat) patientReport.getPatientInvestigation().getInvestigation().getReportFormat();
                    avalilableReportFormats.add(currentPatientReportFormat);
                    patientReport.setReportFormat(currentPatientReportFormat);
                }
            } else {
                avalilableReportFormats = reportFormatController.getParentFormat();
            }
        } else {
            avalilableReportFormats.add((ReportFormat) patientReport.getReportFormat());
        }

        return avalilableReportFormats;
    }

    public void createNewReport(PatientInvestigation pi) {
        if (pi == null) {
            JsfUtil.addErrorMessage("No Patient Report");
            return;
        }
        Investigation ix = null;
        if (pi.getInvestigation() == null) {
            JsfUtil.addErrorMessage("No Investigation for Patient Report");
            return;
        } else {
            ix = (Investigation) pi.getInvestigation();
        }
        if (ix.getReportedAs() != null) {
            ix = (Investigation) pi.getInvestigation().getReportedAs();
        }
        stopActionWhenSexIsMissing(pi);

        currentReportInvestigation = ix;
        currentPtIx = pi;
        if (ix.getReportType() == InvestigationReportType.Microbiology) {
            createNewMicrobiologyReport(pi, ix);
        } else if (ix.getReportType() == InvestigationReportType.HtmlTemplate) {
            createNewPatientTemplateReport(pi, ix);
        } else {
            createNewPatientReport(pi, ix);
        }
        getCommonReportItemController().setCategory(ix.getReportFormat());
    }

    public String enterNewReportFormat(PatientInvestigation pi, Investigation ix) {
        stopActionWhenSexIsMissing(pi);
        currentReportInvestigation = ix;
        currentPtIx = pi;

        createNewPatientReport(pi, ix);
        getCommonReportItemController().setCategory(ix.getReportFormat());
        return patientReportPageFor(currentPatientReport);
    }

    public String enterNewAlternativeReportFormat(PatientInvestigation pi) {
        if (refuseWhenSexIsMissing(pi)) {
            return "";
        }
        currentPtIx = pi;
        String sampleId = null;

        if (currentPatientSampleComponant != null
                && currentPatientSampleComponant.getPatientSample() != null) {
            sampleId = currentPatientSampleComponant.getPatientSample().getIdStr();
        }

        createNewPatientReport(pi, currentReportInvestigation, sampleId);
        if (currentReportInvestigation != null) {
            getCommonReportItemController().setCategory(currentReportInvestigation.getReportFormat());
        }

        return patientReportPageFor(currentPatientReport) + "?faces-redirect=true";
    }

    public List<PatientReport> getCustomerReports() {
        return customerReports;
    }

    public void setCustomerReports(List<PatientReport> customerReports) {
        this.customerReports = customerReports;
    }

    public void setCurrentPatientReport(PatientReport currentPatientReport) {
        this.currentPatientReport = currentPatientReport;
        rememberLoadedValues();
        if (currentPatientReport != null) {
            getCommonReportItemController().setCategory(currentPatientReport.getItem().getReportFormat());
            currentPtIx = currentPatientReport.getPatientInvestigation();
        }
    }

    public TestFlagFacade getTestFlagFacade() {
        return testFlagFacade;
    }

    public void setTestFlagFacade(TestFlagFacade testFlagFacade) {
        this.testFlagFacade = testFlagFacade;
    }

    public TransferController getTransferController() {
        return transferController;
    }

    public void setTransferController(TransferController transferController) {
        this.transferController = transferController;
    }

    public InvestigationItem getInvestigationItem() {
        return investigationItem;
    }

    public void setInvestigationItem(InvestigationItem investigationItem) {
        this.investigationItem = investigationItem;
    }

    public List<Selectable> getSelectables() {
        return selectables;
    }

    public String getReceipientEmail() {
        if (receipientEmail == null) {
            updateRecipientEmail();
        }
        return receipientEmail;
    }

    public void setReceipientEmail(String receipientEmail) {
        this.receipientEmail = receipientEmail;
    }

    public void setSelectables(List<Selectable> selectables) {
        this.selectables = selectables;
    }

    public InvestigationItemController getInvestigationItemController() {
        return investigationItemController;
    }

    public ApplicationController getApplicationController() {
        return applicationController;
    }

    public SecurityController getSecurityController() {
        return securityController;
    }

    public EmailFacade getEmailFacade() {
        return emailFacade;
    }

    public EmailManagerEjb getEmailManagerEjb() {
        return emailManagerEjb;
    }

    public String getEncryptedExpiary() {
        return encryptedExpiary;
    }

    public void setEncryptedExpiary(String encryptedExpiary) {
        this.encryptedExpiary = encryptedExpiary;
    }

    public List<PatientReport> getRecentReportsOrderedByDoctor() {
        return recentReportsOrderedByDoctor;
    }

    public void setRecentReportsOrderedByDoctor(List<PatientReport> recentReportsOrderedByDoctor) {
        this.recentReportsOrderedByDoctor = recentReportsOrderedByDoctor;
    }

    public String getSmsNumber() {
        return smsNumber;
    }

    public void setSmsNumber(String smsNumber) {
        this.smsNumber = smsNumber;
    }

    public String getSmsMessage() {
        return smsMessage;
    }

    public void setSmsMessage(String smsMessage) {
        this.smsMessage = smsMessage;
    }

    public boolean isShowBackground() {
        return showBackground;
    }

    public void setShowBackground(boolean showBackground) {
        this.showBackground = showBackground;
    }

    public ClinicalFindingValue getClinicalFindingValue() {
        return clinicalFindingValue;
    }

    public void setClinicalFindingValue(ClinicalFindingValue clinicalFindingValue) {
        this.clinicalFindingValue = clinicalFindingValue;
    }

    public String getComment() {
        if (comment == null) {
            comment = "";
        }
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public PatientSample getCurrentPatientSample() {
        return currentPatientSample;
    }

    public void setCurrentPatientSample(PatientSample currentPatientSample) {
        this.currentPatientSample = currentPatientSample;
    }

    public PatientSampleComponant getCurrentPatientSampleComponant() {
        return currentPatientSampleComponant;
    }

    public void setCurrentPatientSampleComponant(PatientSampleComponant currentPatientSampleComponant) {
        this.currentPatientSampleComponant = currentPatientSampleComponant;

    }

    public List<ReportFormat> getAvalilableReportFormats() {
        return avalilableReportFormats;
    }

    public void setAvalilableReportFormats(List<ReportFormat> avalilableReportFormats) {
        this.avalilableReportFormats = avalilableReportFormats;

    }

    public ConfigOptionApplicationController getConfigOptionApplicationController() {
        return configOptionApplicationController;
    }

    public void setConfigOptionApplicationController(ConfigOptionApplicationController configOptionApplicationController) {
        this.configOptionApplicationController = configOptionApplicationController;
    }

    public String getGroupName() {
        return groupName;
    }

    public void setGroupName(String groupName) {
        this.groupName = groupName;

    }

    public PatientReportGroup getOrganismToRename() {
        return organismToRename;
    }

    public void setOrganismToRename(PatientReportGroup organismToRename) {
        this.organismToRename = organismToRename;
    }

    public String getOrganismNewName() {
        return organismNewName;
    }

    public void setOrganismNewName(String organismNewName) {
        this.organismNewName = organismNewName;
    }

    public String getOrganismDuplicateMessage() {
        return organismDuplicateMessage;
    }

    public boolean isCalculatedRequerd() {
        return calculatedRequerd;
    }

    public void setCalculatedRequerd(boolean calculatedRequerd) {
        this.calculatedRequerd = calculatedRequerd;
    }

    @FacesConverter(forClass = PatientReport.class)
    public static class PatientReportControllerConverter implements Converter {

        @Override
        public Object getAsObject(FacesContext facesContext, UIComponent component, String value) {
            if (value == null || value.length() == 0) {
                return null;
            }
            PatientReportController controller = (PatientReportController) facesContext.getApplication().getELResolver().
                    getValue(facesContext.getELContext(), null, "patientReportController");
            return controller.getFacade().find(getKey(value));
        }

        java.lang.Long getKey(String value) {
            java.lang.Long key;
            if (NumberUtils.isNumber(value)) {
                key = Long.valueOf(value);
            } else {
                key = 0l;
            }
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
            if (object instanceof PatientReport) {
                PatientReport o = (PatientReport) object;
                return getStringKey(o.getId());
            } else {
                throw new IllegalArgumentException("object " + object + " is of type "
                        + object.getClass().getName() + "; expected type: " + PatientReportController.class.getName());
            }
        }
    }

    public String getEncryptedPatientReportId() {
        return encryptedPatientReportId;
    }

    public void setEncryptedPatientReportId(String encryptedPatientReportId) {
        this.encryptedPatientReportId = encryptedPatientReportId;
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

}
