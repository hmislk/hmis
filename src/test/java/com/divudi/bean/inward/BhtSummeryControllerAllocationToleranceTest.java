package com.divudi.bean.inward;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Credit allocation tolerance: a gap of up to 0.99 either way is allowed. */
class BhtSummeryControllerAllocationToleranceTest {

    private static boolean blocked(double allocated, double due) {
        return BhtSummeryController.isAllocationOutsideTolerance(
                Math.round(allocated * 100), BhtSummeryController.toCents(due));
    }

    @Test
    void oneCentGapIsAllowed() {
        assertFalse(blocked(300000.00, 299999.99));
        assertFalse(blocked(299999.99, 300000.00));
    }

    @Test
    void subCentNetDueIsRoundedHalfUp() {
        assertEquals(30000000L, BhtSummeryController.toCents(299999.995));
        assertFalse(blocked(300000.00, 299999.995));
    }

    @Test
    void underAllocationBelowOneRupeeIsAllowed() {
        assertFalse(blocked(299999.01, 300000.00));
    }

    @Test
    void underAllocationOfOneRupeeOrMoreIsBlocked() {
        assertTrue(blocked(299999.00, 300000.00));
    }

    @Test
    void overAllocationBelowOneRupeeIsAllowedButOneRupeeIsBlocked() {
        assertFalse(blocked(300000.02, 300000.00));
        assertFalse(blocked(300000.99, 300000.00));
        assertTrue(blocked(300001.00, 300000.00));
    }

    @Test
    void exactEqualIsAllowed() {
        assertFalse(blocked(1000.00, 1000.00));
        assertFalse(blocked(0.0, 0.0));
    }

    @Test
    void largeTotalsDoNotLoseCents() {
        assertFalse(blocked(123456789.99, 123456789.00));
        assertTrue(blocked(123456790.00, 123456789.00));
        assertFalse(blocked(123456788.01, 123456789.00));
        assertTrue(blocked(123456788.00, 123456789.00));
    }
}
