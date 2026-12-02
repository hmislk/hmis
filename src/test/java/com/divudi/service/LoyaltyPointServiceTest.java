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
}
