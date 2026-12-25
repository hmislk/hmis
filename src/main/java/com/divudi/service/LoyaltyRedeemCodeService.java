package com.divudi.service;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.MessageType;
import com.divudi.core.data.OtpPurpose;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.OtpCodeFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.service.otp.OtpCodeUtil;
import com.divudi.service.otp.OtpIssueResult;
import com.divudi.service.otp.OtpSendDecision;
import com.divudi.service.otp.OtpPatientSettings;
import com.divudi.service.otp.OtpService;
import com.divudi.service.otp.OtpVerifyResult;
import java.util.ArrayList;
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
    public static final String MAX_SMS_PATIENT_KEY = "Loyalty Points - SMS code max SMS per patient per hour";

    /** Largest values the config is allowed to set. A larger value is read as the limit. */
    public static final int MAX_TRIES_LIMIT = 10;
    public static final int MAX_BAD_CODES_LIMIT = 10;
    public static final int MAX_LOCK_MINUTES_LIMIT = 1440;
    public static final int MAX_SMS_LIMIT = 1000;
    public static final int MAX_SMS_PATIENT_LIMIT = 20;

    /** The resend wait is never shorter than this, whatever the config says. */
    public static final int MIN_RESEND_WAIT_SECONDS = 30;

    /** Fixed: a code works for 5 minutes. It is not the two-factor login setting. */
    public static final int VALIDITY_SECONDS = 5 * 60;

    /** {points} is filled in before sending; {code}, {app_name} and {minutes} by the OTP service. */
    static final String MESSAGE_TEMPLATE = "Code {code} to pay {points} Patient Points at {app_name}. Valid {minutes} minutes."
            + " Give it to our cashier only. If you did not ask for it, ignore this SMS.";

    @EJB
    private OtpService otpService;
    @EJB
    private OtpCodeFacade otpCodeFacade;
    @EJB
    private PatientFacade patientFacade;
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
     * The saved mobile number of the patient, read from the database. The number on
     * the page can be edited, so it is never used to send a code.
     */
    String savedMobileOf(Patient patient) {
        if (patient == null || patient.getId() == null) {
            return null;
        }
        Patient saved = patientFacade.find(patient.getId());
        if (saved == null || saved.getPerson() == null) {
            return null;
        }
        String m = saved.getPerson().getMobile();
        return m == null || m.trim().isEmpty() ? null : m.trim();
    }

    /**
     * The saved mobile number of the patient with the middle digits hidden, for the
     * screen. Empty when the patient has no saved mobile number.
     */
    public String maskedTargetOf(Patient patient) {
        String m = savedMobileOf(patient);
        return m == null ? "" : OtpCodeUtil.maskMobile(m);
    }

    /**
     * Sends a new code to the saved mobile number of the patient. The text shows the
     * points the patient approves.
     *
     * @param points whole points the code is for (shown in the SMS)
     * @throws LoyaltyRedeemCodeException when nothing was saved: feature off, patient not
     * saved, no valid saved mobile number, the number on the page differs from the saved
     * one, or the patient is locked
     */
    public LoyaltyRedeemCodeResult sendCode(Patient patient, WebUser sender, long points, String signingKey,
            String requestIp, String userAgent) {
        requireCodeMode(patient);
        if (sender == null || sender.getId() == null) {
            throw new LoyaltyRedeemCodeException("Log in again to send the code.");
        }
        String mobile = savedMobileOf(patient);
        if (mobile == null) {
            throw new LoyaltyRedeemCodeException("The patient has no saved mobile number. Save one on the patient first.");
        }
        String onPage = patient.getPerson() == null ? null : patient.getPerson().getMobile();
        if (!sameMobile(onPage, mobile)) {
            throw new LoyaltyRedeemCodeException("The mobile number on the page is not the saved number "
                    + OtpCodeUtil.maskMobile(mobile) + ". Save the patient first, or restore the saved number.");
        }
        if (!otpService.isMobileAcceptable(mobile)) {
            throw new LoyaltyRedeemCodeException("The saved mobile number of the patient is not valid. Correct it first.");
        }
        long locked = lockedSecondsLeft(patient, new Date());
        if (locked > 0) {
            throw new LoyaltyRedeemCodeException(lockedMessage(locked));
        }
        OtpIssueResult r = otpService.issueSmsCodeToPatient(sender, patient, OtpPurpose.LOYALTY_REDEEM, mobile,
                signingKey, settings(points), pointsBinding(points), requestIp, userAgent);
        switch (r.getStatus()) {
            case SENT:
                return new LoyaltyRedeemCodeResult(LoyaltyRedeemCodeResult.Status.SENT,
                        "Code sent to " + OtpCodeUtil.maskMobile(mobile) + ". It works for "
                        + (VALIDITY_SECONDS / 60) + " minutes.");
            case SENT_NOT_CONFIRMED:
                return new LoyaltyRedeemCodeResult(LoyaltyRedeemCodeResult.Status.SENT_NOT_CONFIRMED,
                        OtpSendDecision.notConfirmedMessage(r.getExpiresAt()));
            case RATE_LIMITED:
                return new LoyaltyRedeemCodeResult(LoyaltyRedeemCodeResult.Status.WAIT,
                        "Wait " + r.getRetryAfterSeconds() + " seconds before sending another code.");
            case SEND_FAILED:
                return new LoyaltyRedeemCodeResult(LoyaltyRedeemCodeResult.Status.SEND_FAILED,
                        "The SMS was not sent. Try again, or pay with another payment method.");
            default:
                return new LoyaltyRedeemCodeResult(LoyaltyRedeemCodeResult.Status.SEND_FAILED,
                        "The saved mobile number of the patient is not valid. Correct it first.");
        }
    }

    /** Same number, ignoring spaces and dashes. */
    static boolean sameMobile(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return a.replaceAll("[\\s\\-().]", "").equals(b.replaceAll("[\\s\\-().]", ""));
    }

    /**
     * Checks the code the patient gave. A right code is used up in the same
     * transaction, so it cannot be used again.
     *
     * @throws LoyaltyRedeemCodeException when nothing was saved: feature off, patient not
     * saved, or the patient is locked
     */
    public LoyaltyRedeemCodeResult checkCode(Patient patient, String enteredCode, long points, String signingKey) {
        requireCodeMode(patient);
        Date now = new Date();
        long locked = lockedSecondsLeft(patient, now);
        if (locked > 0) {
            throw new LoyaltyRedeemCodeException(lockedMessage(locked));
        }
        // The code was sent to the saved number only. If the number on the page differs, refuse before the code is used.
        String saved = savedMobileOf(patient);
        String onPage = patient.getPerson() == null ? null : patient.getPerson().getMobile();
        if (saved == null || !sameMobile(onPage, saved)) {
            throw new LoyaltyRedeemCodeException("The mobile number on the page is not the saved number"
                    + (saved == null ? "" : " " + OtpCodeUtil.maskMobile(saved))
                    + ". Save the patient first, or restore the saved number.");
        }
        int tries = tries();
        OtpVerifyResult r = otpService.verifyCodeForPatient(patient, OtpPurpose.LOYALTY_REDEEM, enteredCode,
                signingKey, tries, pointsBinding(points));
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
                        "The code is wrong, or the points to pay changed after the code was sent. Check it, or send a new code.");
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
        Date since = new Date(now.getTime() - lockMs);
        List<Date> bad = otpCodeFacade.findBadCodeTimesForPatientSince(patient.getId(), OtpPurpose.LOYALTY_REDEEM,
                tries(), since);
        long byClosedCodes = lockedSecondsLeft(bad, now, badCodes, lockMs);
        List<Date> times = new ArrayList<>();
        List<Integer> attempts = new ArrayList<>();
        for (Object[] row : otpCodeFacade.findAttemptsForPatientSince(patient.getId(), OtpPurpose.LOYALTY_REDEEM, since)) {
            times.add((Date) row[0]);
            attempts.add(wrongEntries(((Number) row[1]).intValue(), row[2] != null));
        }
        long byWrongEntries = lockedSecondsByWrongEntries(times, attempts, now, (long) tries() * badCodes, lockMs);
        return Math.max(byClosedCodes, byWrongEntries);
    }

    /**
     * Wrong entries on a code. A used code has one right entry among its entries.
     */
    public static int wrongEntries(int entries, boolean used) {
        return Math.max(0, used ? entries - 1 : entries);
    }

    /**
     * Seconds the patient stays locked because of the total of wrong entries on all
     * codes inside the lock window, 0 when not locked. Sending a new code does not
     * reset this total. The lock ends when enough of the oldest codes leave the window
     * to bring the total under the limit.
     *
     * @param createdTimes creation times of the codes in the window, oldest first
     * @param attempts wrong entries of each code, same order
     * @param limit total wrong entries that lock the patient
     */
    static long lockedSecondsByWrongEntries(List<Date> createdTimes, List<Integer> attempts, Date now,
            long limit, long lockMs) {
        if (createdTimes == null || attempts == null || createdTimes.size() != attempts.size()) {
            return 0L;
        }
        long total = 0;
        for (Integer a : attempts) {
            total += a == null ? 0 : a;
        }
        if (total < limit) {
            return 0L;
        }
        int i = 0;
        while (i < createdTimes.size() && total >= limit) {
            total -= attempts.get(i) == null ? 0 : attempts.get(i);
            i++;
        }
        long leftMs = createdTimes.get(i - 1).getTime() + lockMs - now.getTime();
        return leftMs <= 0 ? 0L : (leftMs + 999) / 1000;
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

    /** The points are part of the code hash: a code sent for one amount is wrong for another. */
    static String pointsBinding(long points) {
        return "points=" + Math.max(0L, points);
    }

    static int clamp(int value, int min, int max) {
        return Math.min(max, Math.max(min, value));
    }

    private OtpPatientSettings settings(long points) {
        return new OtpPatientSettings(VALIDITY_SECONDS, resendWaitSeconds(), maxSmsPerHour(), maxSmsPerPatientPerHour(),
                MessageType.LoyaltyRedeemCode, MESSAGE_TEMPLATE.replace("{points}", String.valueOf(Math.max(0L, points))));
    }

    public int resendWaitSeconds() {
        return Math.max(MIN_RESEND_WAIT_SECONDS, intKey(RESEND_WAIT_KEY, 60));
    }

    public int maxSmsPerPatientPerHour() {
        return clamp(intKey(MAX_SMS_PATIENT_KEY, 5), 1, MAX_SMS_PATIENT_LIMIT);
    }

    public int tries() {
        return clamp(intKey(TRIES_KEY, 5), 1, MAX_TRIES_LIMIT);
    }

    public int badCodesBeforeLock() {
        return clamp(intKey(BAD_CODES_KEY, 3), 1, MAX_BAD_CODES_LIMIT);
    }

    public int lockMinutes() {
        return clamp(intKey(LOCK_MINUTES_KEY, 30), 1, MAX_LOCK_MINUTES_LIMIT);
    }

    public int maxSmsPerHour() {
        return clamp(intKey(MAX_SMS_KEY, 100), 1, MAX_SMS_LIMIT);
    }

    // A cleared or non-numeric option value comes back as null; use the default instead of unboxing it
    private int intKey(String key, int defaultValue) {
        Integer v = configOptionApplicationController.getIntegerValueByKey(key, defaultValue);
        return v == null ? defaultValue : v;
    }
}
