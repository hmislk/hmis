package com.divudi.service;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    void pointsRefundIsRefusedWhenNoPointsAreStillSpent() {
        assertNotNull(LoyaltyPointService.pointsRefundRefusal(true, true, 0L));
        assertNull(LoyaltyPointService.pointsRefundRefusal(true, true, 500L));
    }

    @Test
    void pointsRefundRuleDoesNothingWhenOffOrNotRefundedInPoints() {
        assertNull(LoyaltyPointService.pointsRefundRefusal(false, true, 0L));
        assertNull(LoyaltyPointService.pointsRefundRefusal(true, false, 0L));
    }

    @Test
    void detectsPatientPointsAlone() {
        assertTrue(LoyaltyPointService.usesPatientPoints(PaymentMethod.PatientPoints, null));
        assertFalse(LoyaltyPointService.usesPatientPoints(PaymentMethod.Cash, null));
        assertFalse(LoyaltyPointService.usesPatientPoints(null, null));
    }

    @Test
    void detectsPatientPointsInMultiplePaymentMethods() {
        ComponentDetail cash = new ComponentDetail();
        cash.setPaymentMethod(PaymentMethod.Cash);
        ComponentDetail points = new ComponentDetail();
        points.setPaymentMethod(PaymentMethod.PatientPoints);
        ComponentDetail multiple = new ComponentDetail();
        multiple.getMultiplePaymentMethodComponentDetails().add(cash);
        PaymentMethodData data = new PaymentMethodData();
        data.setPaymentMethodMultiple(multiple);
        assertFalse(LoyaltyPointService.usesPatientPoints(PaymentMethod.MultiplePaymentMethods, data));
        multiple.getMultiplePaymentMethodComponentDetails().add(points);
        assertTrue(LoyaltyPointService.usesPatientPoints(PaymentMethod.MultiplePaymentMethods, data));
        assertFalse(LoyaltyPointService.usesPatientPoints(PaymentMethod.Cash, data));
    }

    @Test
    void balanceIsFormatted() {
        assertEquals("0 points", LoyaltyPointService.formatBalance(0L));
        assertEquals("1 point", LoyaltyPointService.formatBalance(1L));
        assertEquals("120 points", LoyaltyPointService.formatBalance(120L));
    }
}
