package com.divudi.service.otp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Codes sent to a patient (Patient Points, #25848), run against in-memory fakes: no
 * database and no SMS gateway. Phone numbers are fictional.
 */
class OtpServicePatientCodeTest {

    private static final String KEY = "test-signing-key";
    private static final String MOBILE = "0771234567";
    private static final int TRIES = 5;

    private final List<OtpCode> rows = new ArrayList<>();
    private final List<String> sentTexts = new ArrayList<>();
    private long clock;
    private OtpService service;
    private WebUser cashier;
    private Patient patient;
    private OtpPatientSettings settings;
    private String binding;
    private String verifyBinding;
    /** What the fake gateway does: 0 accepts, 1 refuses, 2 gives no answer. */
    private int gatewayMode;

    @BeforeEach
    void setUp() throws Exception {
        clock = 1_700_000_000_000L;
        gatewayMode = 0;
        binding = "points=1500";
        verifyBinding = "points=1500";
        rows.clear();
        sentTexts.clear();
        cashier = new WebUser();
        cashier.setId(7L);
        patient = new Patient();
        patient.setId(11L);
        settings = new OtpPatientSettings(300, 60, 100, 5, MessageType.LoyaltyRedeemCode,
                "{code} for {app_name}, {minutes} minutes");

        service = new OtpService() {
            @Override
            protected Date now() {
                return new Date(clock);
            }
        };
        inject("otpCodeFacade", new FakeOtpFacade());
        inject("smsFacade", new SmsFacade() {
            @Override
            public void create(Sms entity) {
                // not stored in this test
            }
        });
        inject("smsManagerEjb", new SmsManagerEjb() {
            @Override
            public boolean sendSms(Sms sms) {
                sentTexts.add(sms.getSendingMessage());
                sms.setDeliveryNotKnown(gatewayMode == 2);
                return gatewayMode == 0;
            }
        });
        inject("configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public String getTwoFactorSmsAllowedCountryCodes() {
                return "+94";
            }

            @Override
            public String getAuthenticatorAppIssuerName() {
                return "HMIS";
            }
        });
    }

    private void inject(String field, Object value) throws Exception {
        Field f = OtpService.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(service, value);
    }

    private OtpIssueResult send() {
        return service.issueSmsCodeToPatient(cashier, patient, OtpPurpose.LOYALTY_REDEEM, MOBILE, KEY, settings,
                binding, "127.0.0.1", "test");
    }

    private OtpVerifyResult verify(String code) {
        return service.verifyCodeForPatient(patient, OtpPurpose.LOYALTY_REDEEM, code, KEY, TRIES, verifyBinding);
    }

    private String lastCode() {
        String text = sentTexts.get(sentTexts.size() - 1);
        return text.substring(0, 6);
    }

    @Test
    void noGatewayAnswerKeepsTheCodeValidUntilItsNormalEndTime() {
        gatewayMode = 2;
        OtpIssueResult r = send();
        assertEquals(OtpIssueResult.Status.SENT_NOT_CONFIRMED, r.getStatus());
        assertTrue(r.isCodeActive());
        assertEquals(clock + 300_000L, r.getExpiresAt().getTime());
        assertNull(rows.get(0).getInvalidatedAt());
        // the SMS arrives late: the code still works, once
        String code = lastCode();
        clock += 200_000L;
        assertTrue(verify(code).isVerified());
        assertEquals(OtpVerifyResult.Status.NO_ACTIVE_CODE, verify(code).getStatus());
    }

    @Test
    void noGatewayAnswerCodeStillExpiresAtTheNormalEndTime() {
        gatewayMode = 2;
        send();
        String code = lastCode();
        clock += 300_000L + 1;
        assertFalse(verify(code).isVerified());
    }

    @Test
    void noGatewayAnswerStillCountsTowardTheResendWait() {
        gatewayMode = 2;
        send();
        assertEquals(OtpIssueResult.Status.RATE_LIMITED, send().getStatus());
    }

    @Test
    void refusedSmsIsNotSentAndTheCodeDoesNotWork() {
        gatewayMode = 1;
        OtpIssueResult r = send();
        assertEquals(OtpIssueResult.Status.SEND_FAILED, r.getStatus());
        assertFalse(r.isCodeActive());
        assertNotNull(rows.get(0).getInvalidatedAt());
        assertFalse(verify(lastCode()).isVerified());
    }

    @Test
    void acceptedSmsBehavesAsBefore() {
        OtpIssueResult r = send();
        assertEquals(OtpIssueResult.Status.SENT, r.getStatus());
        assertTrue(r.isSent());
        assertNull(rows.get(0).getInvalidatedAt());
    }

    @Test
    void rightCodeIsAcceptedOnceOnly() {
        assertTrue(send().isSent());
        String code = lastCode();
        assertTrue(verify(code).isVerified());
        // the same code again: it is used up
        assertEquals(OtpVerifyResult.Status.NO_ACTIVE_CODE, verify(code).getStatus());
    }

    @Test
    void storedCodeHoldsOnlyAHashAndTheExpiry() {
        send();
        OtpCode row = rows.get(0);
        String code = lastCode();
        assertFalse(row.getCodeHash().contains(code));
        assertEquals(64, row.getCodeHash().length());
        assertEquals(clock + 300_000L, row.getExpiresAt().getTime());
        assertEquals(patient, row.getPatient());
        assertEquals(OtpPurpose.LOYALTY_REDEEM, row.getPurpose());
        assertEquals(OtpChannel.SMS, row.getChannel());
    }

    @Test
    void codeOlderThanFiveMinutesIsRefused() {
        send();
        String code = lastCode();
        clock += 300_000L + 1;
        assertEquals(OtpVerifyResult.Status.EXPIRED, verify(code).getStatus());
        // and it stays closed
        assertEquals(OtpVerifyResult.Status.NO_ACTIVE_CODE, verify(code).getStatus());
    }

    @Test
    void codeJustInsideFiveMinutesWorks() {
        send();
        String code = lastCode();
        clock += 299_000L;
        assertTrue(verify(code).isVerified());
    }

    @Test
    void fiveWrongCodesCloseTheCodeAndTheRightCodeIsThenRefused() {
        send();
        String right = lastCode();
        String wrong = "000000".equals(right) ? "111111" : "000000";
        for (int i = 0; i < TRIES; i++) {
            assertEquals(OtpVerifyResult.Status.INVALID, verify(wrong).getStatus());
        }
        assertNotNull(rows.get(0).getInvalidatedAt());
        assertEquals(TRIES, rows.get(0).getAttempts());
        assertEquals(OtpVerifyResult.Status.NO_ACTIVE_CODE, verify(right).getStatus());
    }

    @Test
    void fourWrongCodesThenTheRightCodeStillWorks() {
        send();
        String right = lastCode();
        String wrong = "000000".equals(right) ? "111111" : "000000";
        for (int i = 0; i < TRIES - 1; i++) {
            verify(wrong);
        }
        assertTrue(verify(right).isVerified());
    }

    @Test
    void sendingAgainInsideTheWaitIsRefused() {
        assertTrue(send().isSent());
        clock += 30_000L;
        OtpIssueResult again = send();
        assertEquals(OtpIssueResult.Status.RATE_LIMITED, again.getStatus());
        assertEquals(30L, again.getRetryAfterSeconds());
        assertEquals(1, sentTexts.size());
    }

    @Test
    void sendingAgainAfterTheWaitClosesTheOldCode() {
        send();
        String first = lastCode();
        clock += 61_000L;
        assertTrue(send().isSent());
        String second = lastCode();
        if (!first.equals(second)) {
            assertEquals(OtpVerifyResult.Status.INVALID, verify(first).getStatus());
        }
        assertTrue(verify(second).isVerified());
    }

    @Test
    void perPatientHourlyCapStopsTheSend() {
        settings = new OtpPatientSettings(300, 60, 100, 2, MessageType.LoyaltyRedeemCode, "{code}");
        assertTrue(send().isSent());
        clock += 61_000L;
        assertTrue(send().isSent());
        clock += 61_000L;
        OtpIssueResult r = send();
        assertEquals(OtpIssueResult.Status.RATE_LIMITED, r.getStatus());
        assertEquals(2, sentTexts.size());
        // the first code leaves the hour window after 3600 s from its creation
        assertEquals(3600L - 122L, r.getRetryAfterSeconds());
    }

    @Test
    void storedNumberIsMaskedAndTheSenderIsRecorded() {
        send();
        OtpCode row = rows.get(0);
        assertFalse(row.getIdentifier().contains("771234"));
        assertEquals(cashier, row.getWebUser());
    }

    @Test
    void codeSentForOnePointsAmountFailsForAnotherAndCountsAsAWrongTry() {
        send();
        String code = lastCode();
        verifyBinding = "points=2000";
        assertEquals(OtpVerifyResult.Status.INVALID, verify(code).getStatus());
        assertEquals(1, rows.get(0).getAttempts());
        assertNull(rows.get(0).getConsumedAt());
        // the same code passes for the amount it was sent for
        verifyBinding = "points=1500";
        assertTrue(verify(code).isVerified());
    }

    @Test
    void firstTryRedemptionsLeaveNoWrongEntriesAndAMixCountsOnlyTheWrongOnes() {
        // three codes, each used on the first try: no wrong entries
        for (int i = 0; i < 3; i++) {
            send();
            assertTrue(verify(lastCode()).isVerified());
            clock += 61_000L;
        }
        int wrong = 0;
        for (OtpCode o : rows) {
            wrong += com.divudi.service.LoyaltyRedeemCodeService.wrongEntries(o.getAttempts(), o.getConsumedAt() != null);
        }
        assertEquals(0, wrong);
        // a code with two wrong entries and then the right code: two wrong entries
        send();
        String right = lastCode();
        String bad = "000000".equals(right) ? "111111" : "000000";
        verify(bad);
        verify(bad);
        assertTrue(verify(right).isVerified());
        wrong = 0;
        for (OtpCode o : rows) {
            wrong += com.divudi.service.LoyaltyRedeemCodeService.wrongEntries(o.getAttempts(), o.getConsumedAt() != null);
        }
        assertEquals(2, wrong);
    }

    @Test
    void invalidMobileSendsNothing() {
        OtpIssueResult r = service.issueSmsCodeToPatient(cashier, patient, OtpPurpose.LOYALTY_REDEEM, "12", KEY,
                settings, binding, null, null);
        assertEquals(OtpIssueResult.Status.INVALID_MOBILE, r.getStatus());
        assertTrue(sentTexts.isEmpty());
        assertTrue(rows.isEmpty());
    }

    @Test
    void hourlyLimitForAllPatientsStopsTheSend() {
        settings = new OtpPatientSettings(300, 60, 1, 5, MessageType.LoyaltyRedeemCode, "{code}");
        assertTrue(send().isSent());
        Patient other = new Patient();
        other.setId(12L);
        OtpIssueResult r = service.issueSmsCodeToPatient(cashier, other, OtpPurpose.LOYALTY_REDEEM, MOBILE, KEY,
                settings, binding, null, null);
        assertEquals(OtpIssueResult.Status.RATE_LIMITED, r.getStatus());
    }

    @Test
    void codeOfOnePatientNeverWorksForAnother() {
        send();
        String code = lastCode();
        Patient other = new Patient();
        other.setId(12L);
        assertEquals(OtpVerifyResult.Status.NO_ACTIVE_CODE,
                service.verifyCodeForPatient(other, OtpPurpose.LOYALTY_REDEEM, code, KEY, TRIES, binding).getStatus());
        assertTrue(verify(code).isVerified());
    }

    @Test
    void emptyOrNonNumericEntryIsWrongAndCounts() {
        send();
        assertEquals(OtpVerifyResult.Status.INVALID, verify("").getStatus());
        assertEquals(OtpVerifyResult.Status.INVALID, verify("abc").getStatus());
        assertEquals(2, rows.get(0).getAttempts());
        assertNull(rows.get(0).getConsumedAt());
    }

    /** In-memory stand-in for the code table. */
    private class FakeOtpFacade extends OtpCodeFacade {

        private long nextId = 1;

        @Override
        public void create(OtpCode entity) {
            entity.setId(nextId++);
            rows.add(entity);
        }

        @Override
        public void edit(OtpCode entity) {
            // rows are shared objects, nothing to save
        }

        @Override
        public OtpCode findForUpdate(Long id) {
            for (OtpCode o : rows) {
                if (o.getId().equals(id)) {
                    return o;
                }
            }
            return null;
        }

        @Override
        public Long findLatestActiveIdForPatient(Long patientId, OtpPurpose purpose) {
            Long found = null;
            for (OtpCode o : rows) {
                if (o.getPatient() != null && o.getPatient().getId().equals(patientId)
                        && o.getPurpose() == purpose && o.isActive()) {
                    found = o.getId();
                }
            }
            return found;
        }

        @Override
        public List<OtpCode> findActiveForPatient(Long patientId, OtpPurpose purpose) {
            List<OtpCode> out = new ArrayList<>();
            for (OtpCode o : rows) {
                if (o.getPatient() != null && o.getPatient().getId().equals(patientId)
                        && o.getPurpose() == purpose && o.isActive()) {
                    out.add(o);
                }
            }
            return out;
        }

        @Override
        public List<Date> findCreatedTimesForPatientSince(Long patientId, OtpPurpose purpose, Date since) {
            List<Date> out = new ArrayList<>();
            for (OtpCode o : rows) {
                if (o.getPatient() != null && o.getPatient().getId().equals(patientId)
                        && o.getPurpose() == purpose && !o.getCreatedAt().before(since)) {
                    out.add(o.getCreatedAt());
                }
            }
            return out;
        }

        @Override
        public Long countByChannelAndPurposeSince(OtpChannel channel, OtpPurpose purpose, Date since) {
            long n = 0;
            for (OtpCode o : rows) {
                if (o.getChannel() == channel && o.getPurpose() == purpose && !o.getCreatedAt().before(since)) {
                    n++;
                }
            }
            return n;
        }
    }
}
