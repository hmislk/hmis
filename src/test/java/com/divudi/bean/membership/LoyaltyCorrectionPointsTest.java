package com.divudi.bean.membership;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class LoyaltyCorrectionPointsTest {

    @Test
    void refusesNullZeroAndNegative() {
        String msg = "Enter a number more than zero. To take points away, select Remove points.";
        assertEquals(msg, LoyaltyCorrectionController.pointsError(null));
        assertEquals(msg, LoyaltyCorrectionController.pointsError(0L));
        assertEquals(msg, LoyaltyCorrectionController.pointsError(-40L));
        assertNotNull(LoyaltyCorrectionController.pointsError(-1L));
    }

    @Test
    void acceptsPositive() {
        assertNull(LoyaltyCorrectionController.pointsError(40L));
        assertNull(LoyaltyCorrectionController.pointsError(1L));
    }
}
