package com.divudi.service.otp;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.MessageType;
import com.divudi.core.data.OtpChannel;
import com.divudi.core.data.OtpPurpose;
import com.divudi.core.entity.OtpCode;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Sms;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.OtpCodeFacade;
import com.divudi.core.facade.SmsFacade;
import com.divudi.ejb.SmsManagerEjb;
import java.util.Date;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.ejb.Schedule;
import javax.ejb.Stateless;
import javax.inject.Inject;

/**
 * Issues and verifies one-time codes sent by SMS.
 *
 * Security notes: the code is generated with SecureRandom, only its HMAC is
 * stored, the stored SMS text is masked after sending, comparison is constant
 * time, and verification locks the row so a code can be used once only.
 * Account-level lockout after repeated failures is handled by the caller
 * (TwoFactorAuthController), which shares one failure counter between the
 * authenticator app and SMS codes.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
@Stateless
public class OtpService {

    private static final Logger LOG = Logger.getLogger(OtpService.class.getName());

    public static final int CODE_LENGTH = 6;
    /** Wrong entries allowed on one code before it is closed */
    public static final int MAX_ATTEMPTS_PER_CODE = 5;
    private static final long ONE_HOUR_MS = 60L * 60L * 1000L;
    private static final int KEEP_DAYS = 30;
    /**
     * Local development only: when the JVM is started with
     * -Dhmis.otp.devLogCode=true the code is written to the server log
     * because no SMS gateway is configured. Never set this on a server.
     */
    private static final String DEV_LOG_PROPERTY = "hmis.otp.devLogCode";

    @EJB
    private OtpCodeFacade otpCodeFacade;
    @EJB
    private SmsFacade smsFacade;
    @EJB
    private SmsManagerEjb smsManagerEjb;
    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;

    /**
     * Sends a new code to the given mobile number. Earlier unused codes of the
     * same user and purpose stop working.
     *
     * @param mobile the number to send to (as stored on the user)
     * @param signingKey HMAC key (application encryption key)
     */
    public OtpIssueResult issueSmsCode(WebUser user, OtpPurpose purpose, String mobile,
            String signingKey, String requestIp, String userAgent) {
        if (user == null || user.getId() == null || purpose == null) {
            throw new IllegalArgumentException("User and purpose are required");
        }
        String e164 = OtpCodeUtil.normalizeMobile(mobile, allowedCountryCodes());
        if (e164 == null) {
            return OtpIssueResult.invalidMobile();
        }

        Date now = now();
        long cooldownSeconds = configOptionApplicationController.getTwoFactorSmsResendCooldownSeconds();
        List<Date> recent = otpCodeFacade.findCreatedTimesSince(user.getId(), new Date(now.getTime() - ONE_HOUR_MS));
        if (!recent.isEmpty()) {
            long sinceLastMs = now.getTime() - recent.get(recent.size() - 1).getTime();
            if (sinceLastMs < cooldownSeconds * 1000L) {
                return OtpIssueResult.rateLimited(ceilSeconds(cooldownSeconds * 1000L - sinceLastMs));
            }
            int maxPerHour = configOptionApplicationController.getTwoFactorSmsMaxCodesPerUserPerHour();
            if (recent.size() >= maxPerHour) {
                long freeAtMs = recent.get(recent.size() - maxPerHour).getTime() + ONE_HOUR_MS;
                return OtpIssueResult.rateLimited(ceilSeconds(freeAtMs - now.getTime()));
            }
        }
        long sentLastHour = otpCodeFacade.countByChannelSince(OtpChannel.SMS, new Date(now.getTime() - ONE_HOUR_MS));
        if (sentLastHour >= configOptionApplicationController.getTwoFactorSmsMaxPerHourForAllUsers()) {
            LOG.log(Level.WARNING, "OTP SMS hourly limit for all users reached ({0}); request refused", sentLastHour);
            return OtpIssueResult.rateLimited(cooldownSeconds);
        }

        for (OtpCode old : otpCodeFacade.findActive(user.getId(), purpose)) {
            old.setInvalidatedAt(now);
            otpCodeFacade.edit(old);
        }

        int validitySeconds = configOptionApplicationController.getTwoFactorSmsValiditySeconds();
        return sendAndStore(user, null, user.getId(), purpose.name(), purpose, mobile, signingKey, validitySeconds, cooldownSeconds,
                MessageType.StaffTwoFactorOTP, configOptionApplicationController.getTwoFactorSmsMessageTemplate(),
                requestIp, userAgent, now);
    }

    /**
     * Sends a code to a patient (for example before Patient Points are spent).
     * Earlier unused codes of the same patient and purpose stop working. The
     * limits come from the settings, and the hourly count for all patients is
     * kept apart from the staff two-factor count. The caller applies any
     * patient lock before calling this.
     *
     * @param sender the staff user who asked for the code (shown as the creator of the SMS)
     * @param patient the patient the code belongs to; its id is part of the code hash
     * @param mobile the patient's mobile number
     * @param binding extra text that is part of the code hash (for example the points the
     * code is for), or null; the same text must be given when the code is checked
     */
    public OtpIssueResult issueSmsCodeToPatient(WebUser sender, Patient patient, OtpPurpose purpose, String mobile,
            String signingKey, OtpPatientSettings settings, String binding, String requestIp, String userAgent) {
        if (sender == null || sender.getId() == null || patient == null || patient.getId() == null
                || purpose == null || settings == null) {
            throw new IllegalArgumentException("Sender, patient, purpose and settings are required");
        }
        String e164 = OtpCodeUtil.normalizeMobile(mobile, allowedCountryCodes());
        if (e164 == null) {
            return OtpIssueResult.invalidMobile();
        }
        Date now = now();
        long cooldownSeconds = settings.getResendWaitSeconds();
        List<Date> recent = otpCodeFacade.findCreatedTimesForPatientSince(patient.getId(), purpose,
                new Date(now.getTime() - ONE_HOUR_MS));
        if (!recent.isEmpty()) {
            long sinceLastMs = now.getTime() - recent.get(recent.size() - 1).getTime();
            if (sinceLastMs < cooldownSeconds * 1000L) {
                return OtpIssueResult.rateLimited(ceilSeconds(cooldownSeconds * 1000L - sinceLastMs));
            }
            int maxPerPatient = Math.max(1, settings.getMaxSmsPerPatientPerHour());
            if (recent.size() >= maxPerPatient) {
                long freeAtMs = recent.get(recent.size() - maxPerPatient).getTime() + ONE_HOUR_MS;
                return OtpIssueResult.rateLimited(ceilSeconds(freeAtMs - now.getTime()));
            }
        }
        long sentLastHour = otpCodeFacade.countByChannelAndPurposeSince(OtpChannel.SMS, purpose,
                new Date(now.getTime() - ONE_HOUR_MS));
        if (sentLastHour >= settings.getMaxSmsPerHour()) {
            LOG.log(Level.WARNING, "Patient code SMS hourly limit reached ({0}); request refused", sentLastHour);
            return OtpIssueResult.rateLimited(Math.max(cooldownSeconds, 60L));
        }
        for (OtpCode old : otpCodeFacade.findActiveForPatient(patient.getId(), purpose)) {
            old.setInvalidatedAt(now);
            otpCodeFacade.edit(old);
        }
        return sendAndStore(sender, patient, patient.getId(), hashPurpose(purpose, binding), purpose, mobile, signingKey, settings.getValiditySeconds(),
                cooldownSeconds, settings.getMessageType(), settings.getMessageTemplate(), requestIp, userAgent, now);
    }

    private OtpIssueResult sendAndStore(WebUser user, Patient patient, Long hashSubjectId, String hashPurpose, OtpPurpose purpose,
            String mobile, String signingKey, int validitySeconds, long cooldownSeconds, MessageType messageType,
            String messageTemplate, String requestIp, String userAgent, Date now) {
        String e164 = OtpCodeUtil.normalizeMobile(mobile, allowedCountryCodes());
        String code = OtpCodeUtil.generateNumericCode(CODE_LENGTH);
        Date expiresAt = new Date(now.getTime() + validitySeconds * 1000L);

        String sendTo = mobile.trim();
        Sms sms = new Sms();
        sms.setCreatedAt(now);
        sms.setCreater(user);
        sms.setReceipientNumber(sendTo);
        sms.setSmsType(messageType);
        sms.setPending(false);
        sms.setSendingMessage(buildMessage(messageTemplate, code, validitySeconds));
        boolean sent;
        boolean notKnown = false;
        try {
            sent = smsManagerEjb.sendSms(sms);
            notKnown = !sent && sms.isDeliveryNotKnown();
        } catch (RuntimeException e) {
            LOG.log(Level.SEVERE, "OTP SMS gateway call failed for {0}", OtpCodeUtil.maskMobile(e164));
            sent = false;
        }
        OtpSendDecision.Outcome outcome = OtpSendDecision.decide(sent, notKnown);
        // The stored copy never contains the code, so SMS logs and reports cannot reveal it
        sms.setSendingMessage(buildMessage(messageTemplate, maskedCode(), validitySeconds));
        sms.setSentSuccessfully(sent);
        sms.setSendingFailed(!sent);
        if (sent) {
            sms.setSentAt(now);
        }
        smsFacade.create(sms);

        // Codes are logged only on a developer machine started with -Dhmis.otp.devLogCode=true
        boolean devLog = Boolean.getBoolean(DEV_LOG_PROPERTY);
        if (devLog) {
            LOG.log(Level.WARNING, "[DEV ONLY - hmis.otp.devLogCode] OTP for {0} {1} ({2}): {3}",
                    new Object[]{patient == null ? "user" : "patient", hashSubjectId, purpose, code});
        }

        OtpCode otp = new OtpCode();
        otp.setWebUser(user);
        otp.setPatient(patient);
        otp.setPurpose(purpose);
        otp.setChannel(OtpChannel.SMS);
        // A code for a patient keeps only the masked number; the sending user is in webUser
        otp.setIdentifier(patient == null ? sendTo : OtpCodeUtil.maskMobile(e164));
        otp.setCodeHash(OtpCodeUtil.hash(signingKey, hashSubjectId, hashPurpose, code));
        otp.setCreatedAt(now);
        otp.setExpiresAt(expiresAt);
        otp.setRequestIp(truncate(requestIp, 255));
        otp.setUserAgent(truncate(userAgent, 500));
        otp.setSentSuccessfully(sent);
        otp.setSms(sms);
        if (!OtpSendDecision.codeStaysValid(outcome) && !devLog) {
            // A refused code cannot be used; it still counts toward the limits.
            // A code with no gateway answer stays valid until its normal end time (#27097).
            otp.setInvalidatedAt(now);
        }
        otpCodeFacade.create(otp);

        if (outcome == OtpSendDecision.Outcome.REFUSED && !devLog) {
            return OtpIssueResult.sendFailed();
        }
        if (outcome == OtpSendDecision.Outcome.NOT_CONFIRMED) {
            return OtpIssueResult.sentNotConfirmed(expiresAt, cooldownSeconds);
        }
        return OtpIssueResult.sent(expiresAt, cooldownSeconds);
    }

    /**
     * Checks a code against the user's latest unused code for the purpose.
     * The row is locked for the check, and a correct code is marked used in
     * the same transaction.
     */
    public OtpVerifyResult verifyCode(WebUser user, OtpPurpose purpose, String enteredCode, String signingKey) {
        if (user == null || user.getId() == null || purpose == null) {
            return OtpVerifyResult.of(OtpVerifyResult.Status.NO_ACTIVE_CODE);
        }
        return verify(otpCodeFacade.findLatestActiveId(user.getId(), purpose), user.getId(), purpose.name(), enteredCode,
                signingKey, MAX_ATTEMPTS_PER_CODE);
    }

    /**
     * Checks a code against the patient's latest unused code for the purpose.
     * Same rules as {@link #verifyCode}: row lock, single use, and a wrong entry
     * counts as an attempt. A wrong entry is recorded and returned as a result,
     * never thrown, so the count survives.
     *
     * @param maxAttempts wrong entries allowed on one code before it is closed
     * @param binding the text given when the code was sent; a different text makes the
     * code wrong and counts as a wrong entry
     */
    public OtpVerifyResult verifyCodeForPatient(Patient patient, OtpPurpose purpose, String enteredCode,
            String signingKey, int maxAttempts, String binding) {
        if (patient == null || patient.getId() == null || purpose == null) {
            return OtpVerifyResult.of(OtpVerifyResult.Status.NO_ACTIVE_CODE);
        }
        return verify(otpCodeFacade.findLatestActiveIdForPatient(patient.getId(), purpose), patient.getId(),
                hashPurpose(purpose, binding), enteredCode, signingKey, Math.max(1, maxAttempts));
    }

    private static String hashPurpose(OtpPurpose purpose, String binding) {
        return binding == null ? purpose.name() : purpose.name() + ":" + binding;
    }

    private OtpVerifyResult verify(Long id, Long hashSubjectId, String hashPurpose, String enteredCode,
            String signingKey, int maxAttempts) {
        OtpCode otp = otpCodeFacade.findForUpdate(id);
        if (otp == null || !otp.isActive()) {
            return OtpVerifyResult.of(OtpVerifyResult.Status.NO_ACTIVE_CODE);
        }
        Date now = now();
        if (otp.getExpiresAt() == null || !now.before(otp.getExpiresAt())) {
            otp.setInvalidatedAt(now);
            otpCodeFacade.edit(otp);
            return OtpVerifyResult.of(OtpVerifyResult.Status.EXPIRED);
        }
        if (otp.getAttempts() >= maxAttempts) {
            otp.setInvalidatedAt(now);
            otpCodeFacade.edit(otp);
            return OtpVerifyResult.of(OtpVerifyResult.Status.TOO_MANY_ATTEMPTS);
        }
        otp.setAttempts(otp.getAttempts() + 1);
        String code = OtpCodeUtil.cleanCode(enteredCode);
        boolean match = code != null
                && OtpCodeUtil.hashesMatch(otp.getCodeHash(), OtpCodeUtil.hash(signingKey, hashSubjectId, hashPurpose, code));
        if (match) {
            otp.setConsumedAt(now);
            otpCodeFacade.edit(otp);
            return OtpVerifyResult.verified(otp.getIdentifier());
        }
        if (otp.getAttempts() >= maxAttempts) {
            otp.setInvalidatedAt(now);
        }
        otpCodeFacade.edit(otp);
        return OtpVerifyResult.of(OtpVerifyResult.Status.INVALID);
    }

    /**
     * Closes the user's unused codes for the purpose (e.g. login cancelled).
     */
    public void invalidateActiveCodes(WebUser user, OtpPurpose purpose) {
        if (user == null || user.getId() == null || purpose == null) {
            return;
        }
        Date now = now();
        for (OtpCode old : otpCodeFacade.findActive(user.getId(), purpose)) {
            old.setInvalidatedAt(now);
            otpCodeFacade.edit(old);
        }
    }

    /**
     * True when the number is valid and in an allowed country.
     */
    public boolean isMobileAcceptable(String mobile) {
        return OtpCodeUtil.normalizeMobile(mobile, allowedCountryCodes()) != null;
    }

    /**
     * The number in one format (+94771234567), or null when it is not valid
     * or not from an allowed country; used to compare two numbers.
     */
    public String normalizeMobile(String mobile) {
        return OtpCodeUtil.normalizeMobile(mobile, allowedCountryCodes());
    }

    @Schedule(hour = "3", minute = "20", second = "0", persistent = false)
    public void deleteOldCodes() {
        try {
            Date before = new Date(now().getTime() - KEEP_DAYS * 24L * ONE_HOUR_MS);
            otpCodeFacade.deleteCreatedBefore(before);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Deleting old one-time codes failed; will retry tomorrow", e);
        }
    }

    private String buildMessage(String template, String code, int validitySeconds) {
        long minutes = Math.max(1, Math.round(validitySeconds / 60.0));
        return template.replace("\\n", "\n")
                .replace("{code}", code)
                .replace("{app_name}", configOptionApplicationController.getAuthenticatorAppIssuerName())
                .replace("{minutes}", String.valueOf(minutes));
    }

    private static String maskedCode() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append('*');
        }
        return sb.toString();
    }

    private List<String> allowedCountryCodes() {
        return OtpCodeUtil.parseCountryCodes(configOptionApplicationController.getTwoFactorSmsAllowedCountryCodes());
    }

    private static long ceilSeconds(long ms) {
        return (ms + 999) / 1000;
    }

    private static String truncate(String s, int max) {
        if (s == null || s.length() <= max) {
            return s;
        }
        return s.substring(0, max);
    }

    protected Date now() {
        return new Date();
    }
}
