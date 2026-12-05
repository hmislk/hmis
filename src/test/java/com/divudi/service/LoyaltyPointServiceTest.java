package com.divudi.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.data.LoyaltyEntryType;
import com.divudi.core.data.dto.LoyaltyLedgerRowDTO;
import java.util.Arrays;
import java.util.Date;

import org.junit.jupiter.api.Test;

class LoyaltyPointServiceTest {

    @Test
    void earnedPointsAreRoundedDown() {
        assertEquals(1L, LoyaltyPointService.pointsEarned(1000.0, 0.1));
        assertEquals(0L, LoyaltyPointService.pointsEarned(999.0, 0.1));
        assertEquals(5L, LoyaltyPointService.pointsEarned(1000.0, 0.5));
        assertEquals(10L, LoyaltyPointService.pointsEarned(250.0, 4.0));
    }

    @Test
    void noPointsForZeroRateOrValue() {
        assertEquals(0L, LoyaltyPointService.pointsEarned(1000.0, 0.0));
        assertEquals(0L, LoyaltyPointService.pointsEarned(0.0, 5.0));
        assertEquals(0L, LoyaltyPointService.pointsEarned(-100.0, 5.0));
    }

    @Test
    void pointsThatPayAnAmountAreRoundedUp() {
        assertEquals(1000L, LoyaltyPointService.pointsForAmount(1000.0));
        assertEquals(1001L, LoyaltyPointService.pointsForAmount(1000.01));
        assertEquals(0L, LoyaltyPointService.pointsForAmount(0.0));
    }

    @Test
    void proportionalTakeBackIsExact() {
        assertEquals(850L, LoyaltyPointService.pointsTakenBackForReturn(2179L, 2179.0, 850.0));
        assertEquals(2179L, LoyaltyPointService.pointsTakenBackForReturn(2179L, 2179.0, 2179.0));
        assertEquals(8L, LoyaltyPointService.pointsTakenBackForReturn(25L, 1000.0, 333.0));
    }

    @Test
    void takeBackEdgeCases() {
        assertEquals(0L, LoyaltyPointService.pointsTakenBackForReturn(25L, 0.0, 10.0));
        assertEquals(0L, LoyaltyPointService.pointsTakenBackForReturn(25L, -100.0, 10.0));
        assertEquals(25L, LoyaltyPointService.pointsTakenBackForReturn(25L, 1000.0, 1500.0));
    }

    @Test
    void giveBackIsAllPointsForTheFullBillValue() {
        assertEquals(1100L, LoyaltyPointService.pointsGivenBackForReturn(1100L, 1000.0, 1000.0));
    }

    @Test
    void giveBackForHalfAVatBillIsHalfTheGrossRoundedUp() {
        assertEquals(550L, LoyaltyPointService.pointsGivenBackForReturn(1100L, 1000.0, 500.0));
        assertEquals(4L, LoyaltyPointService.pointsGivenBackForReturn(11L, 20.0, 7.0));
    }

    @Test
    void giveBackIsZeroForZeroOrNegativeInputs() {
        assertEquals(0L, LoyaltyPointService.pointsGivenBackForReturn(0L, 1000.0, 500.0));
        assertEquals(0L, LoyaltyPointService.pointsGivenBackForReturn(1100L, 0.0, 500.0));
        assertEquals(0L, LoyaltyPointService.pointsGivenBackForReturn(1100L, 1000.0, 0.0));
        assertEquals(0L, LoyaltyPointService.pointsGivenBackForReturn(1100L, 1000.0, -5.0));
    }

    @Test
    void giveBackForAnAmountAboveTheBillIsAllPoints() {
        assertEquals(1100L, LoyaltyPointService.pointsGivenBackForReturn(1100L, 1000.0, 1500.0));
    }

    @Test
    void correctionNeedsAReason() {
        assertNotNull(LoyaltyPointService.correctionRefusal(10L, null, 0L));
        assertNotNull(LoyaltyPointService.correctionRefusal(10L, "", 0L));
        assertNotNull(LoyaltyPointService.correctionRefusal(10L, "   ", 0L));
    }

    @Test
    void correctionNeedsNonZeroPoints() {
        assertNotNull(LoyaltyPointService.correctionRefusal(0L, "Entry error", 50L));
    }

    @Test
    void correctionCanAddAnyAmount() {
        assertNull(LoyaltyPointService.correctionRefusal(1L, "Entry error", 0L));
        assertNull(LoyaltyPointService.correctionRefusal(1000000000L, "Entry error", 0L));
    }

    @Test
    void removalMayTakeBalanceToZeroButNotBelow() {
        assertNull(LoyaltyPointService.correctionRefusal(-50L, "Entry error", 50L));
        assertNull(LoyaltyPointService.correctionRefusal(-10L, "Entry error", 50L));
        assertNotNull(LoyaltyPointService.correctionRefusal(-51L, "Entry error", 50L));
        assertNotNull(LoyaltyPointService.correctionRefusal(-1L, "Entry error", 0L));
    }

    @Test
    void adjustmentIsAnEntryType() {
        assertEquals("Manual correction", LoyaltyEntryType.ADJUSTMENT.getLabel());
    }

    @Test
    void ledgerTotalIsTheSumOfTheRowsShown() {
        LoyaltyLedgerRowDTO a = new LoyaltyLedgerRowDTO(1L, new Date(), 1L, "P1", "A", LoyaltyEntryType.EARN, 25L, null, null, null);
        LoyaltyLedgerRowDTO b = new LoyaltyLedgerRowDTO(2L, new Date(), 1L, "P1", "A", LoyaltyEntryType.REDEEM, -10L, null, null, null);
        LoyaltyLedgerRowDTO c = new LoyaltyLedgerRowDTO(3L, new Date(), 2L, "P2", "B", LoyaltyEntryType.ADJUSTMENT, 5L, null, "x", null);
        assertEquals(20L, LoyaltyPointService.sumPoints(Arrays.asList(a, b, c)));
        assertEquals(0L, LoyaltyPointService.sumPoints(null));
        assertEquals(0L, LoyaltyPointService.sumPoints(Arrays.<LoyaltyLedgerRowDTO>asList()));
    }

    @Test
    void ledgerQueryAddsFiltersOnlyWhenSet() {
        String none = LoyaltyPointService.ledgerJpql(false, false);
        assertTrue(none.contains("e.createdAt between :fd and :td"));
        assertFalse(none.contains(":pid"));
        assertFalse(none.contains(":et"));
        String both = LoyaltyPointService.ledgerJpql(true, true);
        assertTrue(both.contains("p.id=:pid"));
        assertTrue(both.contains("e.entryType=:et"));
    }
}
