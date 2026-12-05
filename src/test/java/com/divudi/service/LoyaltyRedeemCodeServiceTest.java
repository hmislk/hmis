package com.divudi.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.service.otp.OtpVerifyResult;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.OtpPurpose;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.PatientFacade;
import com.divudi.service.otp.OtpIssueResult;
import com.divudi.service.otp.OtpPatientSettings;
import com.divudi.service.otp.OtpService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;

class LoyaltyRedeemCodeServiceTest {

    private static final long LOCK_MS = 30 * 60_000L;
    private static final long NOW = 1_700_000_000_000L;

    private static List<Date> closedAt(long... minutesAgo) {
        List<Date> out = new ArrayList<>();
        for (long m : minutesAgo) {
            out.add(new Date(NOW - m * 60_000L));
        }
        return out; // oldest first, as the query returns them
    }

    @Test
    void twoClosedCodesDoNotLockThePatient() {
        assertEquals(0L, LoyaltyRedeemCodeService.lockedSecondsLeft(closedAt(10, 5), new Date(NOW), 3, LOCK_MS));
    }

    @Test
    void threeClosedCodesLockThePatientUntilTheOldestIsThirtyMinutesOld() {
        // oldest closed 10 minutes ago: 20 minutes are left
        assertEquals(20 * 60L, LoyaltyRedeemCodeService.lockedSecondsLeft(closedAt(10, 5, 1), new Date(NOW), 3, LOCK_MS));
    }

    @Test
    void lockEndsWhenTheDecisiveClosingIsOlderThanTheLockTime() {
        assertEquals(0L, LoyaltyRedeemCodeService.lockedSecondsLeft(closedAt(30, 5, 1), new Date(NOW), 3, LOCK_MS));
    }

    @Test
    void moreClosedCodesThanTheLimitUseTheNewestGroup() {
        // 4 closings: the lock follows the 3rd newest (20 min ago), so 10 minutes are left
        assertEquals(10 * 60L,
                LoyaltyRedeemCodeService.lockedSecondsLeft(closedAt(25, 20, 5, 1), new Date(NOW), 3, LOCK_MS));
    }

    @Test
    void noClosedCodesMeansNoLock() {
        assertEquals(0L, LoyaltyRedeemCodeService.lockedSecondsLeft(new ArrayList<>(), new Date(NOW), 3, LOCK_MS));
        assertEquals(0L, LoyaltyRedeemCodeService.lockedSecondsLeft(null, new Date(NOW), 3, LOCK_MS));
    }

    @Test
    void lockLimitFollowsTheConfiguredNumbers() {
        assertEquals(61L, LoyaltyRedeemCodeService.lockedSecondsLeft(Arrays.asList(new Date(NOW - 59 * 1000L)),
                new Date(NOW), 1, 2 * 60_000L));
    }

    @Test
    void resultMessagesNeverCarryACode() {
        for (OtpVerifyResult.Status s : OtpVerifyResult.Status.values()) {
            LoyaltyRedeemCodeResult r = LoyaltyRedeemCodeService.resultFor(s, false);
            assertTrue(r.getMessage() != null && !r.getMessage().matches(".*\\d{6}.*"));
        }
    }

    @Test
    void lastWrongEntryReportsAClosedCode() {
        assertEquals(LoyaltyRedeemCodeResult.Status.WRONG,
                LoyaltyRedeemCodeService.resultFor(OtpVerifyResult.Status.INVALID, false).getStatus());
        assertEquals(LoyaltyRedeemCodeResult.Status.CLOSED,
                LoyaltyRedeemCodeService.resultFor(OtpVerifyResult.Status.INVALID, true).getStatus());
        assertEquals(LoyaltyRedeemCodeResult.Status.EXPIRED,
                LoyaltyRedeemCodeService.resultFor(OtpVerifyResult.Status.EXPIRED, false).getStatus());
        assertEquals(LoyaltyRedeemCodeResult.Status.NO_CODE,
                LoyaltyRedeemCodeService.resultFor(OtpVerifyResult.Status.NO_ACTIVE_CODE, false).getStatus());
    }

    // ---- wrong entries counted over all codes: a new code does not reset the count ----

    @Test
    void wrongEntriesOnSeveralCodesLockThePatient() {
        // 3 codes, 5 wrong entries each, 15 in all: locked although every code is a different one
        List<Date> times = closedAt(20, 15, 10);
        List<Integer> attempts = Arrays.asList(5, 5, 5);
        // the oldest code is 20 minutes old: 10 minutes are left
        assertEquals(10 * 60L, LoyaltyRedeemCodeService.lockedSecondsByWrongEntries(times, attempts, new Date(NOW), 15, LOCK_MS));
    }

    @Test
    void resendingAfterFourWrongEntriesKeepsTheCount() {
        // 4 wrong on each of 4 codes: no code is closed by tries, but 16 wrong entries lock
        List<Date> times = closedAt(25, 20, 10, 5);
        List<Integer> attempts = Arrays.asList(4, 4, 4, 4);
        assertEquals(5 * 60L, LoyaltyRedeemCodeService.lockedSecondsByWrongEntries(times, attempts, new Date(NOW), 15, LOCK_MS));
        // and the closed-codes rule alone would not lock
        assertEquals(0L, LoyaltyRedeemCodeService.lockedSecondsLeft(new ArrayList<>(), new Date(NOW), 3, LOCK_MS));
    }

    @Test
    void fewerWrongEntriesThanTheLimitDoNotLock() {
        assertEquals(0L, LoyaltyRedeemCodeService.lockedSecondsByWrongEntries(closedAt(20, 10),
                Arrays.asList(5, 9), new Date(NOW), 15, LOCK_MS));
    }

    @Test
    void lockByWrongEntriesEndsWhenOldCodesLeaveTheWindow() {
        // 20 wrong in all, limit 15: dropping the oldest code (10) leaves 10, so the lock ends with that code
        assertEquals(5 * 60L, LoyaltyRedeemCodeService.lockedSecondsByWrongEntries(closedAt(25, 10),
                Arrays.asList(10, 10), new Date(NOW), 15, LOCK_MS));
    }

    // ---- sending: saved number only, amount in the text, minimum wait ----

    private static Patient patientWithMobile(String mobile) {
        Patient p = new Patient();
        p.setId(21L);
        Person person = new Person();
        person.setMobile(mobile);
        p.setPerson(person);
        return p;
    }

    private static void set(Object target, String field, Object value) throws Exception {
        Field f = target.getClass().getSuperclass() == Object.class || declares(target.getClass(), field)
                ? target.getClass().getDeclaredField(field)
                : target.getClass().getSuperclass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static boolean declares(Class<?> c, String field) {
        try {
            c.getDeclaredField(field);
            return true;
        } catch (NoSuchFieldException e) {
            return false;
        }
    }

    private int verifyCalls;
    private final List<Object[]> attemptRows = new ArrayList<>();
    private final List<String> sentTo = new ArrayList<>();
    private final List<OtpPatientSettings> usedSettings = new ArrayList<>();
    private final List<String> usedBindings = new ArrayList<>();
    private final java.util.Map<String, Integer> configValues = new java.util.HashMap<>();

    private LoyaltyRedeemCodeService serviceWithSavedMobile(String savedMobile, Integer resendWaitConfig) throws Exception {
        LoyaltyRedeemCodeService s = new LoyaltyRedeemCodeService();
        set(s, "patientFacade", new PatientFacade() {
            @Override
            public Patient find(Object id) {
                return patientWithMobile(savedMobile);
            }
        });
        set(s, "otpService", new OtpService() {
            @Override
            public boolean isMobileAcceptable(String mobile) {
                return true;
            }

            @Override
            public com.divudi.service.otp.OtpVerifyResult verifyCodeForPatient(Patient patient, OtpPurpose purpose,
                    String enteredCode, String signingKey, int maxAttempts, String binding) {
                verifyCalls++;
                return com.divudi.service.otp.OtpVerifyResult.verified("x");
            }

            @Override
            public OtpIssueResult issueSmsCodeToPatient(WebUser sender, Patient patient, OtpPurpose purpose,
                    String mobile, String signingKey, OtpPatientSettings settings, String binding, String requestIp, String userAgent) {
                sentTo.add(mobile);
                usedSettings.add(settings);
                usedBindings.add(binding);
                return OtpIssueResult.sent(new Date(), 60);
            }
        });
        set(s, "configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return true;
            }

            @Override
            public Integer getIntegerValueByKey(String key, Integer defaultValue) {
                if (LoyaltyRedeemCodeService.RESEND_WAIT_KEY.equals(key) && resendWaitConfig != null) {
                    return resendWaitConfig;
                }
                if (configValues.containsKey(key)) {
                    return configValues.get(key);
                }
                return defaultValue;
            }
        });
        set(s, "loyaltyPointService", new LoyaltyPointService() {
            @Override
            public boolean isEnabled() {
                return true;
            }
        });
        set(s, "otpCodeFacade", new com.divudi.core.facade.OtpCodeFacade() {
            @Override
            public List<Date> findBadCodeTimesForPatientSince(Long p, OtpPurpose o, int m, Date since) {
                return new ArrayList<>();
            }

            @Override
            public List<Object[]> findAttemptsForPatientSince(Long p, OtpPurpose o, Date since) {
                return attemptRows;
            }
        });
        return s;
    }

    private static WebUser cashier() {
        WebUser u = new WebUser();
        u.setId(5L);
        return u;
    }

    @Test
    void codeGoesToTheSavedNumber() throws Exception {
        LoyaltyRedeemCodeService s = serviceWithSavedMobile("0771234567", null);
        Patient onPage = patientWithMobile("0771234567");
        onPage.setId(21L);
        LoyaltyRedeemCodeResult r = s.sendCode(onPage, cashier(), 1500L, "k", null, null);
        assertTrue(r.isSent());
        assertEquals(Arrays.asList("0771234567"), sentTo);
    }

    @Test
    void sendIsRefusedWhenTheNumberOnThePageWasChanged() throws Exception {
        LoyaltyRedeemCodeService s = serviceWithSavedMobile("0771234567", null);
        Patient onPage = patientWithMobile("0779999999");
        onPage.setId(21L);
        LoyaltyRedeemCodeException e = assertThrows(LoyaltyRedeemCodeException.class,
                () -> s.sendCode(onPage, cashier(), 1500L, "k", null, null));
        assertTrue(e.getMessage().contains("not the saved number"));
        assertTrue(sentTo.isEmpty());
    }

    @Test
    void sendIsRefusedWhenNoNumberIsSaved() throws Exception {
        LoyaltyRedeemCodeService s = serviceWithSavedMobile(null, null);
        Patient onPage = patientWithMobile("0779999999");
        onPage.setId(21L);
        assertThrows(LoyaltyRedeemCodeException.class, () -> s.sendCode(onPage, cashier(), 1500L, "k", null, null));
        assertTrue(sentTo.isEmpty());
    }

    @Test
    void maskedTargetHidesTheMiddleDigits() throws Exception {
        LoyaltyRedeemCodeService s = serviceWithSavedMobile("0771234567", null);
        Patient p = patientWithMobile("0771234567");
        p.setId(21L);
        String masked = s.maskedTargetOf(p);
        assertTrue(!masked.isEmpty() && !masked.contains("1234"));
    }

    @Test
    void smsTextShowsThePointsToPay() throws Exception {
        LoyaltyRedeemCodeService s = serviceWithSavedMobile("0771234567", null);
        Patient onPage = patientWithMobile("0771234567");
        onPage.setId(21L);
        s.sendCode(onPage, cashier(), 1500L, "k", null, null);
        assertTrue(usedSettings.get(0).getMessageTemplate().contains("1500 Patient Points"));
        assertTrue(usedSettings.get(0).getMessageTemplate().contains("{code}"));
    }

    @Test
    void resendWaitIsNeverUnderThirtySeconds() throws Exception {
        assertEquals(30, serviceWithSavedMobile("0771234567", 0).resendWaitSeconds());
        assertEquals(30, serviceWithSavedMobile("0771234567", 10).resendWaitSeconds());
        assertEquals(90, serviceWithSavedMobile("0771234567", 90).resendWaitSeconds());
        assertEquals(60, serviceWithSavedMobile("0771234567", null).resendWaitSeconds());
    }

    @Test
    void codeIsSentBoundToThePointsAmount() throws Exception {
        LoyaltyRedeemCodeService s = serviceWithSavedMobile("0771234567", null);
        Patient onPage = patientWithMobile("0771234567");
        onPage.setId(21L);
        s.sendCode(onPage, cashier(), 1500L, "k", null, null);
        assertEquals(LoyaltyRedeemCodeService.pointsBinding(1500L), usedBindings.get(0));
        assertTrue(!LoyaltyRedeemCodeService.pointsBinding(1500L).equals(LoyaltyRedeemCodeService.pointsBinding(1501L)));
    }

    @Test
    void configValuesAreClampedToTheLargestAllowed() throws Exception {
        LoyaltyRedeemCodeService s = serviceWithSavedMobile("0771234567", null);
        configValues.put(LoyaltyRedeemCodeService.TRIES_KEY, 500);
        configValues.put(LoyaltyRedeemCodeService.BAD_CODES_KEY, 500);
        configValues.put(LoyaltyRedeemCodeService.LOCK_MINUTES_KEY, 100000);
        configValues.put(LoyaltyRedeemCodeService.MAX_SMS_KEY, 100000);
        configValues.put(LoyaltyRedeemCodeService.MAX_SMS_PATIENT_KEY, 100000);
        assertEquals(10, s.tries());
        assertEquals(10, s.badCodesBeforeLock());
        assertEquals(1440, s.lockMinutes());
        assertEquals(1000, s.maxSmsPerHour());
        assertEquals(20, s.maxSmsPerPatientPerHour());
        configValues.put(LoyaltyRedeemCodeService.TRIES_KEY, 0);
        configValues.put(LoyaltyRedeemCodeService.LOCK_MINUTES_KEY, -5);
        configValues.put(LoyaltyRedeemCodeService.RESEND_WAIT_KEY, 1);
        assertEquals(1, s.tries());
        assertEquals(1, s.lockMinutes());
        assertEquals(30, s.resendWaitSeconds());
    }

    @Test
    void valuesInsideTheLimitsAreKept() throws Exception {
        LoyaltyRedeemCodeService s = serviceWithSavedMobile("0771234567", null);
        configValues.put(LoyaltyRedeemCodeService.TRIES_KEY, 7);
        configValues.put(LoyaltyRedeemCodeService.LOCK_MINUTES_KEY, 90);
        assertEquals(7, s.tries());
        assertEquals(90, s.lockMinutes());
        assertEquals(3, s.badCodesBeforeLock());
    }

    @Test
    void checkIsRefusedBeforeTheCodeIsUsedWhenThePageNumberChanged() throws Exception {
        LoyaltyRedeemCodeService s = serviceWithSavedMobile("0771234567", null);
        Patient onPage = patientWithMobile("0779999999");
        onPage.setId(21L);
        LoyaltyRedeemCodeException e = assertThrows(LoyaltyRedeemCodeException.class,
                () -> s.checkCode(onPage, "123456", 1500L, "k"));
        assertTrue(e.getMessage().contains("not the saved number"));
        assertEquals(0, verifyCalls);
    }

    @Test
    void checkRunsWhenThePageNumberIsTheSavedNumber() throws Exception {
        LoyaltyRedeemCodeService s = serviceWithSavedMobile("0771234567", null);
        Patient onPage = patientWithMobile("077 123 4567");
        onPage.setId(21L);
        assertTrue(s.checkCode(onPage, "123456", 1500L, "k").isVerified());
        assertEquals(1, verifyCalls);
    }

    private static Object[] row(long minutesAgo, int entries, boolean used) {
        Date t = new Date(System.currentTimeMillis() - minutesAgo * 60_000L);
        return new Object[]{t, entries, used ? t : null};
    }

    @Test
    void wrongEntriesLeaveOutTheRightEntryOfAUsedCode() {
        assertEquals(0, LoyaltyRedeemCodeService.wrongEntries(1, true));
        assertEquals(2, LoyaltyRedeemCodeService.wrongEntries(3, true));
        assertEquals(3, LoyaltyRedeemCodeService.wrongEntries(3, false));
        assertEquals(0, LoyaltyRedeemCodeService.wrongEntries(0, true));
    }

    @Test
    void threeFirstTryRedemptionsDoNotLockWithOneTryPerCode() throws Exception {
        LoyaltyRedeemCodeService s = serviceWithSavedMobile("0771234567", null);
        configValues.put(LoyaltyRedeemCodeService.TRIES_KEY, 1);
        configValues.put(LoyaltyRedeemCodeService.BAD_CODES_KEY, 3);
        attemptRows.add(row(20, 1, true));
        attemptRows.add(row(10, 1, true));
        attemptRows.add(row(5, 1, true));
        Patient p = patientWithMobile("0771234567");
        p.setId(21L);
        assertEquals(0L, s.lockedSecondsLeft(p, new Date()));
    }

    @Test
    void mixOfUsedAndOpenCodesLocksOnlyAtTheLimit() throws Exception {
        LoyaltyRedeemCodeService s = serviceWithSavedMobile("0771234567", null);
        Patient p = patientWithMobile("0771234567");
        p.setId(21L);
        // limit 5 x 3 = 15. Wrong entries: used 3 -> 2, used 5 -> 4, open 5 -> 5: total 11
        attemptRows.add(row(25, 3, true));
        attemptRows.add(row(20, 5, true));
        attemptRows.add(row(10, 5, false));
        assertEquals(0L, s.lockedSecondsLeft(p, new Date()));
        // 4 more wrong entries on an open code: total 15
        attemptRows.add(row(5, 4, false));
        assertTrue(s.lockedSecondsLeft(p, new Date()) > 0);
    }
}
