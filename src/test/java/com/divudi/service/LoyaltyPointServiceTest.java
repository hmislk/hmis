package com.divudi.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
