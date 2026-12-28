package com.divudi.bean.clientportal;

import com.divudi.service.otp.OtpSendDecision;
import com.divudi.bean.common.ApplicationController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SecurityController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.ClientAccountCreationChannel;
import com.divudi.core.data.MessageType;
import com.divudi.core.data.PatientRegistrationSource;
import com.divudi.core.data.Sex;
import com.divudi.core.data.Title;
import com.divudi.core.entity.ClientAccount;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.Sms;
import com.divudi.core.facade.ClientAccountFacade;
import com.divudi.core.facade.InstitutionFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.SmsFacade;
import com.divudi.core.util.ClientPortalMatcher;
import com.divudi.core.util.ClientPortalOtpGenerator;
import com.divudi.core.util.ClientPortalRegistrationRules;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.JsfUtil;
import com.divudi.ejb.SmsManagerEjb;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;

@Named
@ViewScoped
public class ClientPortalPhoneRegistrationController implements Serializable {
    private static final Logger LOGGER = Logger.getLogger(ClientPortalPhoneRegistrationController.class.getName());

    @EJB
    private SmsFacade smsFacade;
    @EJB
    private SmsManagerEjb smsManager;
    @EJB
    private PatientFacade patientFacade;
    @EJB
    private ClientAccountFacade clientAccountFacade;
    @EJB
    private InstitutionFacade institutionFacade;

    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    private SessionController sessionController;
    @Inject
    private SecurityController securityController;
    @Inject
    private ApplicationController applicationController;

    private String phoneNumber;
    private String enteredOtp;
    private String otp;
    private Date otpSentTime;
    private boolean otpSendSuccess;
    private boolean otpVerified;

    private List<Patient> matchedPatients;
    private ClientPortalMatcher.MatchResult matchResult;
    private Patient selectedPatient;
    private boolean creatingNewPatient;
    private Patient newPatient;

    private String password;
    private String passwordConfirm;
    private boolean registrationComplete;
    private boolean registrationApprovalPending;
    private boolean duplicateAccountBlocked;

    private void clearMessages() {
        java.util.Iterator<javax.faces.application.FacesMessage> iter = javax.faces.context.FacesContext.getCurrentInstance().getMessages();
        while (iter.hasNext()) {
            iter.next();
            iter.remove();
        }
    }

    public void sendOtp() {
        clearMessages();
        registrationComplete = false;
        duplicateAccountBlocked = false;
        if (phoneNumber == null || phoneNumber.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Mobile number is required.");
            return;
        }
        if (!phoneNumber.trim().matches("^(07[0-9]{8}|\\+[1-9][0-9]{6,14})$")) {
            JsfUtil.addErrorMessage("Invalid mobile number. Enter a local number (e.g. 0712345678) or international format with country code (e.g. +447911123456).");
            return;
        }

        otp = ClientPortalOtpGenerator.generate(getOtpLength());
        otpSendSuccess = false;

        Sms sms = new Sms();
        sms.setCreatedAt(new Date());
        sms.setCreater(sessionController.getLoggedUser());
        sms.setReceipientNumber(phoneNumber);
        sms.setSendingMessage(smsBody(otp));
        sms.setPending(false);
        sms.setSmsType(MessageType.ClientPortalRegistrationOTP);
        sms.setOtp(otp);
        smsFacade.create(sms);

        Boolean sent = smsManager.sendSms(sms);
        // Matches PatientPortalController.sendOtp(): when no SMS gateway is configured
        // (e.g. local dev), sendSms() always returns false. The OTP is still persisted
        // on the Sms row above, so advance to the verify step regardless of delivery
        // status rather than permanently blocking the flow when no gateway is set up.
        otpSendSuccess = true;
        otpSentTime = new Date();
        if (Boolean.TRUE.equals(sent)) {
            JsfUtil.addSuccessMessage("OTP sent successfully.");
        } else if (sms.isDeliveryNotKnown()) {
            JsfUtil.addWarningMessage(OtpSendDecision.notConfirmedMessage(null));
        } else {
            JsfUtil.addErrorMessage("OTP SMS failed to send.");
        }
        sms.setSentSuccessfully(sent);
        smsFacade.edit(sms);
    }

    public String smsBody(String otpCode) {
        String template = configOptionApplicationController.getLongTextValueByKey("Client Portal - Custom SMS Body Message for Send OTP");
        if (template != null && !template.trim().isEmpty()) {
            return template.replace("\\n", "\n").replace("{otp}", otpCode);
        }
        return "Your Client Portal registration code is " + otpCode;
    }

    public void verifyOtp() {
        clearMessages();

        String jpql = "select s from Sms s where s.retired=false and s.receipientNumber=:mobile and s.smsType=:type order by s.id desc";
        Map<String, Object> params = new HashMap<>();
        params.put("mobile", phoneNumber);
        params.put("type", MessageType.ClientPortalRegistrationOTP);
        Sms lastSms = smsFacade.findFirstByJpql(jpql, params);

        if (lastSms == null) {
            JsfUtil.addErrorMessage("No OTP request found. Please request a new OTP.");
            return;
        }

        // Checked against the persisted Sms.createdAt, not the view-scoped otpSentTime,
        // so a page refresh mid-flow (which resets otpSentTime) can't bypass expiry.
        long ageMs = System.currentTimeMillis() - lastSms.getCreatedAt().getTime();
        if (ageMs > getOtpTimeoutMinutes() * 60_000L) {
            JsfUtil.addErrorMessage("OTP has expired. Please request a new OTP.");
            otp = null;
            enteredOtp = null;
            otpSentTime = null;
            otpSendSuccess = false;
            return;
        }

        if (enteredOtp == null || enteredOtp.trim().isEmpty()) {
            JsfUtil.addErrorMessage("Enter the authentication code.");
            return;
        }
        if (!enteredOtp.equalsIgnoreCase(lastSms.getOtp())) {
            JsfUtil.addErrorMessage("Enter correct authentication code.");
            enteredOtp = null;
            return;
        }

        otpVerified = true;
        findMatchingPatients();
    }

    private void findMatchingPatients() {
        Long phoneAsLong = CommonFunctions.convertStringToLongOrZero(phoneNumber);
        String jpql = "select p from Patient p where p.retired=false and p.patientPhoneNumber=:pp";
        Map<String, Object> params = new HashMap<>();
        params.put("pp", phoneAsLong);
        matchedPatients = patientFacade.findByJpql(jpql, params);

        matchResult = ClientPortalMatcher.classify(matchedPatients);
        switch (matchResult) {
            case NO_MATCH:
                // Remote new-patient path (#25849): no record under this phone, so the
                // patient enters their details here and gets a PHN at once.
                startNewPatient();
                break;
            case SINGLE_MATCH:
                selectPatientProfile(matchedPatients.get(0));
                break;
            case MULTIPLE_MATCH:
                // rendered as a list for selectPatientProfile(Patient)
                break;
            default:
                break;
        }
    }

    private void startNewPatient() {
        creatingNewPatient = true;
        selectedPatient = null;
        duplicateAccountBlocked = false;
        newPatient = new Patient();
        newPatient.setPerson(new Person());
        newPatient.getPerson().setPhone(phoneNumber);
        newPatient.getPerson().setMobile(phoneNumber);
    }

    /** Lets a patient who is not in the list (for example a family member) register under the same phone. */
    public void registerDifferentPerson() {
        clearMessages();
        if (!otpVerified) {
            return;
        }
        startNewPatient();
    }

    public void updateSexByTitle() {
        if (newPatient == null || newPatient.getPerson() == null || newPatient.getPerson().getTitle() == null) {
            return;
        }
        Title title = newPatient.getPerson().getTitle();
        switch (title) {
            case Mrs:
            case Ms:
            case Miss:
            case DrMrs:
            case DrMs:
            case DrMiss:
            case ProfMrs:
                newPatient.getPerson().setSex(Sex.Female);
                break;
            case Mr:
            case Master:
                newPatient.getPerson().setSex(Sex.Male);
                break;
            default:
                break;
        }
    }

    public void saveNewPatient() {
        clearMessages();
        if (!otpVerified || newPatient == null || newPatient.getPerson() == null) {
            JsfUtil.addErrorMessage("Unexpected error. Please start over.");
            return;
        }
        Person person = newPatient.getPerson();
        if (person.getTitle() == null) {
            JsfUtil.addErrorMessage("Title is required.");
            return;
        }
        if (person.getName() == null || person.getName().trim().isEmpty()) {
            JsfUtil.addErrorMessage("Full name is required.");
            return;
        }
        if (person.getSex() == null) {
            JsfUtil.addErrorMessage("Gender is required.");
            return;
        }
        if (person.getDob() == null) {
            JsfUtil.addErrorMessage("Date of birth is required.");
            return;
        }
        if (!ClientPortalRegistrationRules.checkAgeSexAllowingNewborn(person.getDob(), person.getSex(), person.getTitle())) {
            JsfUtil.addErrorMessage("Title and Gender do not match. Please check Title, Age and Sex.");
            return;
        }

        Long phone = CommonFunctions.convertStringToLongOrZero(phoneNumber);

        // Duplicate rule: same phone + name + date of birth. Link to that patient, do not create another.
        String jpql = "select p from Patient p where p.retired=false and p.patientPhoneNumber=:pp";
        Map<String, Object> params = new HashMap<>();
        params.put("pp", phone);
        Patient duplicate = ClientPortalRegistrationRules.findDuplicate(
                patientFacade.findByJpql(jpql, params), person.getName(), person.getDob());
        if (duplicate != null) {
            creatingNewPatient = false;
            newPatient = null;
            JsfUtil.addSuccessMessage("We found your existing patient record. We linked it to your account.");
            selectPatientProfile(duplicate);
            return;
        }

        newPatient.setPatientPhoneNumber(phone);
        newPatient.setPatientMobileNumber(phone);
        person.setName(person.getName().trim());
        person.setCreatedAt(new Date());
        // No separate person persist: Patient.person is cascade = ALL (see the kiosk controller, #23900).
        newPatient.setRegistrationSource(PatientRegistrationSource.ONLINE_SELF);
        newPatient.setCreatedAt(new Date());
        String phn = applicationController.createNewPersonalHealthNumberQuietly(institutionFacade.findDefaultInstitution());
        if (phn == null) {
            // PHN numbering is None or External: do not save a patient without a PHN. The form stays open for a retry.
            LOGGER.log(Level.WARNING, "Client portal registration stopped: no PHN could be generated (PHN numbering is not set up).");
            JsfUtil.addErrorMessage("Registration cannot finish because this hospital has no PHN numbering set up. Please contact the hospital.");
            return;
        }
        newPatient.setPhn(phn);
        patientFacade.createAndFlush(newPatient);

        creatingNewPatient = false;
        selectPatientProfile(newPatient);
    }

    public boolean isShowNic() {
        return ClientPortalRegistrationRules.hasField(getExtraFields(), "nic");
    }

    public boolean isShowAddress() {
        return ClientPortalRegistrationRules.hasField(getExtraFields(), "address");
    }

    public boolean isShowEmail() {
        return ClientPortalRegistrationRules.hasField(getExtraFields(), "email");
    }

    private String getExtraFields() {
        return configOptionApplicationController.getLongTextValueByKey("Client Portal - Registration Form Extra Fields", "");
    }

    public void selectPatientProfile(Patient patient) {
        this.selectedPatient = patient;
        checkDuplicateAccount();
    }

    private void checkDuplicateAccount() {
        if (selectedPatient == null || selectedPatient.getPerson() == null) {
            return;
        }
        ClientAccount existing = clientAccountFacade.findByPerson(selectedPatient.getPerson().getId());
        duplicateAccountBlocked = existing != null;
    }

    public void register() {
        clearMessages();
        if (selectedPatient == null || selectedPatient.getPerson() == null) {
            JsfUtil.addErrorMessage("Error in Development.");
            return;
        }
        if (password == null || password.length() < 6) {
            JsfUtil.addErrorMessage("Password must be at least 6 characters.");
            return;
        }
        if (!password.equals(passwordConfirm)) {
            JsfUtil.addErrorMessage("Password and confirmation do not match.");
            return;
        }

        Person person = selectedPatient.getPerson();

        ClientAccount account = new ClientAccount();
        account.setPerson(person);
        account.setPasswordHash(securityController.hashAndCheck(password));
        account.setVerifiedPhone(phoneNumber);
        account.setPhoneVerified(true);
        account.setCreatedVia(ClientAccountCreationChannel.SELF_PHONE);
        account.setCreatedAt(new Date());
        account.setRetired(false);
        ClientPortalRegistrationRules.applyInitialApproval(account,
                configOptionApplicationController.getBooleanValueByKey("Client Portal - Require Staff Approval of New Registrations", false),
                new Date());

        ClientAccount created = clientAccountFacade.createIfNoActiveAccount(person.getId(), account);
        if (created == null) {
            duplicateAccountBlocked = true;
            JsfUtil.addErrorMessage("A portal account already exists for this person. Please log in or reset your password instead.");
            return;
        }

        registrationApprovalPending = !created.isApproved();
        registrationComplete = true;
    }

    public int getOtpLength() {
        Long configured = configOptionApplicationController.getLongValueByKey("Client Portal - OTP Length", 6L);
        if (configured == null || configured < 4L || configured > 12L) {
            return 6;
        }
        return configured.intValue();
    }

    public int getOtpTimeoutMinutes() {
        return configOptionApplicationController.getIntegerValueByKey("Client Portal - OTP Timeout Minutes", 2);
    }

    public long getOtpExpiryEpochMs() {
        if (otpSentTime == null) {
            return 0;
        }
        return otpSentTime.getTime() + ((long) getOtpTimeoutMinutes() * 60 * 1000L);
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }

    public String getEnteredOtp() {
        return enteredOtp;
    }

    public void setEnteredOtp(String enteredOtp) {
        this.enteredOtp = enteredOtp;
    }

    public boolean isOtpSendSuccess() {
        return otpSendSuccess;
    }

    public void setOtpSendSuccess(boolean otpSendSuccess) {
        this.otpSendSuccess = otpSendSuccess;
    }

    public boolean isOtpVerified() {
        return otpVerified;
    }

    public void setOtpVerified(boolean otpVerified) {
        this.otpVerified = otpVerified;
    }

    public List<Patient> getMatchedPatients() {
        if (matchedPatients == null) {
            return new ArrayList<>();
        }
        return matchedPatients;
    }

    public void setMatchedPatients(List<Patient> matchedPatients) {
        this.matchedPatients = matchedPatients;
    }

    public ClientPortalMatcher.MatchResult getMatchResult() {
        return matchResult;
    }

    public void setMatchResult(ClientPortalMatcher.MatchResult matchResult) {
        this.matchResult = matchResult;
    }

    public boolean isMultipleMatch() {
        return matchResult == ClientPortalMatcher.MatchResult.MULTIPLE_MATCH;
    }

    public boolean isCreatingNewPatient() {
        return creatingNewPatient;
    }

    public Patient getNewPatient() {
        return newPatient;
    }

    public void setNewPatient(Patient newPatient) {
        this.newPatient = newPatient;
    }

    public Title[] getTitles() {
        return Title.values();
    }

    public Sex[] getSexValues() {
        return Sex.values();
    }

    public boolean isRegistrationApprovalPending() {
        return registrationApprovalPending;
    }

    /** The PHN of the patient the account was made for, for the confirmation screen. */
    public String getSelectedPatientPhn() {
        return selectedPatient == null ? null : selectedPatient.getPhn();
    }

    public Patient getSelectedPatient() {
        return selectedPatient;
    }

    public void setSelectedPatient(Patient selectedPatient) {
        this.selectedPatient = selectedPatient;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getPasswordConfirm() {
        return passwordConfirm;
    }

    public void setPasswordConfirm(String passwordConfirm) {
        this.passwordConfirm = passwordConfirm;
    }

    public boolean isRegistrationComplete() {
        return registrationComplete;
    }

    public void setRegistrationComplete(boolean registrationComplete) {
        this.registrationComplete = registrationComplete;
    }

    public boolean isDuplicateAccountBlocked() {
        return duplicateAccountBlocked;
    }

    public void setDuplicateAccountBlocked(boolean duplicateAccountBlocked) {
        this.duplicateAccountBlocked = duplicateAccountBlocked;
    }
}
