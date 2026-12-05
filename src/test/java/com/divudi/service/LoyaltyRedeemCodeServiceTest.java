package com.divudi.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.service.otp.OtpVerifyResult;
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
}
