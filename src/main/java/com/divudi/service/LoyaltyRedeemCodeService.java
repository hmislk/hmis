package com.divudi.service;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.MessageType;
import com.divudi.core.data.OtpPurpose;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.OtpCodeFacade;
import com.divudi.service.otp.OtpIssueResult;
import com.divudi.service.otp.OtpPatientSettings;
import com.divudi.service.otp.OtpService;
import com.divudi.service.otp.OtpVerifyResult;
import java.util.Date;
import java.util.List;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.inject.Inject;

/**
 * SMS code the patient gives before Patient Points are spent (issue #25848).
 *
 * The code is sent by OtpService with purpose LOYALTY_REDEEM. It works for 5
 * minutes, once, and only for the patient it was sent to. Only a hash and the
 * expiry are stored. The whole check is off unless the key
 * "Loyalty Points - SMS code before redeem" is on.
 */
@Stateless
public class LoyaltyRedeemCodeService {

    public static final String REQUIRED_KEY = "Loyalty Points - SMS code before redeem";
    public static final String RESEND_WAIT_KEY = "Loyalty Points - SMS code resend wait seconds";
    public static final String TRIES_KEY = "Loyalty Points - SMS code tries per code";
    public static final String BAD_CODES_KEY = "Loyalty Points - SMS code bad codes before patient lock";
    public static final String LOCK_MINUTES_KEY = "Loyalty Points - SMS code patient lock minutes";
    public static final String MAX_SMS_KEY = "Loyalty Points - SMS code max SMS per hour";

    /** Fixed: a code works for 5 minutes. It is not the two-factor login setting. */
    public static final int VALIDITY_SECONDS = 5 * 60;

    static final String MESSAGE_TEMPLATE = "{code} is your {app_name} Patient Points code. Valid for {minutes} minutes."
            + " Give it to our cashier only when you spend your points. If you did not ask for it, ignore this SMS.";

    @EJB
    private OtpService otpService;
    @EJB
    private OtpCodeFacade otpCodeFacade;
    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;
    @EJB
    private LoyaltyPointService loyaltyPointService;

    /**
     * True when a Patient Points payment needs a code: loyalty points are on and
     * the SMS code key is on. When false, redeeming works as before.
     */
    public boolean isCodeRequired() {
        return loyaltyPointService.isEnabled()
                && configOptionApplicationController.getBooleanValueByKey(REQUIRED_KEY, false);
    }

    /**
     * Sends a new code to the patient's mobile number.
     *
     * @throws LoyaltyRedeemCodeException when nothing was saved: feature off, patient not
     * saved, no valid mobile number, or the patient is locked
     */
    public LoyaltyRedeemCodeResult sendCode(Patient patient, WebUser sender, String signingKey,
            String requestIp, String userAgent) {
        requireCodeMode(patient);
        if (sender == null || sender.getId() == null) {
            throw new LoyaltyRedeemCodeException("Log in again to send the code.");
        }
        String mobile = patient.getPerson() == null ? null : patient.getPerson().getMobile();
        if (mobile == null || mobile.trim().isEmpty()) {
            throw new LoyaltyRedeemCodeException("The patient has no mobile number. Add one to the patient first.");
        }
        if (!otpService.isMobileAcceptable(mobile)) {
            throw new LoyaltyRedeemCodeException("The mobile number of the patient is not valid. Correct it first.");
        }
        long locked = lockedSecondsLeft(patient, new Date());
        if (locked > 0) {
            throw new LoyaltyRedeemCodeException(lockedMessage(locked));
        }
        OtpIssueResult r = otpService.issueSmsCodeToPatient(sender, patient, OtpPurpose.LOYALTY_REDEEM, mobile,
                signingKey, settings(), requestIp, userAgent);
        switch (r.getStatus()) {
            case SENT:
                return new LoyaltyRedeemCodeResult(LoyaltyRedeemCodeResult.Status.SENT,
                        "Code sent to the patient. It works for " + (VALIDITY_SECONDS / 60) + " minutes.");
            case RATE_LIMITED:
                return new LoyaltyRedeemCodeResult(LoyaltyRedeemCodeResult.Status.WAIT,
                        "Wait " + r.getRetryAfterSeconds() + " seconds before sending another code.");
            case SEND_FAILED:
                return new LoyaltyRedeemCodeResult(LoyaltyRedeemCodeResult.Status.SEND_FAILED,
                        "The SMS was not sent. Try again, or pay with another payment method.");
            default:
                return new LoyaltyRedeemCodeResult(LoyaltyRedeemCodeResult.Status.SEND_FAILED,
                        "The mobile number of the patient is not valid. Correct it first.");
        }
    }

    /**
     * Checks the code the patient gave. A right code is used up in the same
     * transaction, so it cannot be used again.
     *
     * @throws LoyaltyRedeemCodeException when nothing was saved: feature off, patient not
     * saved, or the patient is locked
     */
    public LoyaltyRedeemCodeResult checkCode(Patient patient, String enteredCode, String signingKey) {
        requireCodeMode(patient);
        Date now = new Date();
        long locked = lockedSecondsLeft(patient, now);
        if (locked > 0) {
            throw new LoyaltyRedeemCodeException(lockedMessage(locked));
        }
        int tries = tries();
        OtpVerifyResult r = otpService.verifyCodeForPatient(patient, OtpPurpose.LOYALTY_REDEEM, enteredCode,
                signingKey, tries);
        boolean closed = r.getStatus() == OtpVerifyResult.Status.TOO_MANY_ATTEMPTS
                || (r.getStatus() == OtpVerifyResult.Status.INVALID
                && otpCodeFacade.findLatestActiveIdForPatient(patient.getId(), OtpPurpose.LOYALTY_REDEEM) == null);
        if (closed) {
            long lockedNow = lockedSecondsLeft(patient, now);
            if (lockedNow > 0) {
                return new LoyaltyRedeemCodeResult(LoyaltyRedeemCodeResult.Status.LOCKED, lockedMessage(lockedNow));
            }
        }
        return resultFor(r.getStatus(), closed);
    }

    static LoyaltyRedeemCodeResult resultFor(OtpVerifyResult.Status status, boolean closed) {
        switch (status) {
            case VERIFIED:
                return new LoyaltyRedeemCodeResult(LoyaltyRedeemCodeResult.Status.VERIFIED, "Code accepted.");
            case EXPIRED:
                return new LoyaltyRedeemCodeResult(LoyaltyRedeemCodeResult.Status.EXPIRED,
                        "The code has expired. Send a new code.");
            case NO_ACTIVE_CODE:
                return new LoyaltyRedeemCodeResult(LoyaltyRedeemCodeResult.Status.NO_CODE,
                        "No code is waiting for this patient. Send a code first.");
            case TOO_MANY_ATTEMPTS:
                return new LoyaltyRedeemCodeResult(LoyaltyRedeemCodeResult.Status.CLOSED,
                        "Too many wrong codes. Send a new code.");
            default:
                if (closed) {
                    return new LoyaltyRedeemCodeResult(LoyaltyRedeemCodeResult.Status.CLOSED,
                            "Too many wrong codes. Send a new code.");
                }
                return new LoyaltyRedeemCodeResult(LoyaltyRedeemCodeResult.Status.WRONG,
                        "The code is wrong. Check it and enter it again.");
        }
    }

    /**
     * Seconds the patient stays locked, 0 when not locked. The patient is locked
     * when the set number of codes were closed by too many wrong entries inside the
     * lock time. The lock ends when the oldest of those codes is older than the lock time.
     */
    long lockedSecondsLeft(Patient patient, Date now) {
        int badCodes = badCodesBeforeLock();
        long lockMs = lockMinutes() * 60_000L;
        List<Date> bad = otpCodeFacade.findBadCodeTimesForPatientSince(patient.getId(), OtpPurpose.LOYALTY_REDEEM,
                tries(), new Date(now.getTime() - lockMs));
        return lockedSecondsLeft(bad, now, badCodes, lockMs);
    }

    /**
     * @param badCodeTimes close times of bad codes inside the lock window, oldest first
     */
    static long lockedSecondsLeft(List<Date> badCodeTimes, Date now, int badCodes, long lockMs) {
        if (badCodeTimes == null || badCodeTimes.size() < badCodes) {
            return 0L;
        }
        // The lock ends when the newest "badCodes" closings have shrunk below the limit
        Date decisive = badCodeTimes.get(badCodeTimes.size() - badCodes);
        long leftMs = decisive.getTime() + lockMs - now.getTime();
        return leftMs <= 0 ? 0L : (leftMs + 999) / 1000;
    }

    static String lockedMessage(long seconds) {
        long minutes = Math.max(1, (seconds + 59) / 60);
        return "Too many wrong codes. Patient Points are locked for this patient. Try again in " + minutes + " minutes.";
    }

    private void requireCodeMode(Patient patient) {
        if (!isCodeRequired()) {
            throw new LoyaltyRedeemCodeException("The Patient Points SMS code is not switched on.");
        }
        if (patient == null || patient.getId() == null) {
            throw new LoyaltyRedeemCodeException("Select a saved patient first.");
        }
    }

    private OtpPatientSettings settings() {
        return new OtpPatientSettings(VALIDITY_SECONDS, resendWaitSeconds(), maxSmsPerHour(),
                MessageType.LoyaltyRedeemCode, MESSAGE_TEMPLATE);
    }

    public int resendWaitSeconds() {
        return Math.max(0, intKey(RESEND_WAIT_KEY, 60));
    }

    public int tries() {
        return Math.max(1, intKey(TRIES_KEY, 5));
    }

    public int badCodesBeforeLock() {
        return Math.max(1, intKey(BAD_CODES_KEY, 3));
    }

    public int lockMinutes() {
        return Math.max(1, intKey(LOCK_MINUTES_KEY, 30));
    }

    public int maxSmsPerHour() {
        return Math.max(1, intKey(MAX_SMS_KEY, 100));
    }

    // A cleared or non-numeric option value comes back as null; use the default instead of unboxing it
    private int intKey(String key, int defaultValue) {
        Integer v = configOptionApplicationController.getIntegerValueByKey(key, defaultValue);
        return v == null ? defaultValue : v;
    }
}
