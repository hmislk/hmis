package com.divudi.bean.inward;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.data.dataStructure.CreditCompanyAllocation;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Credit allocation tolerance: a gap of up to 0.99 either way is allowed. */
class BhtSummeryControllerAllocationToleranceTest {

    private static boolean blocked(double allocated, double due) {
        return BhtSummeryController.isAllocationOutsideTolerance(
                BhtSummeryController.toCents(allocated), BhtSummeryController.toCents(due));
    }

    private static List<CreditCompanyAllocation> rows(double... amounts) {
        List<CreditCompanyAllocation> list = new ArrayList<>();
        for (double a : amounts) {
            list.add(new CreditCompanyAllocation(a, true));
        }
        return list;
    }

    @Test
    void oneCentGapIsAllowedBothWays() {
        assertFalse(blocked(100.00, 99.99));
        assertFalse(blocked(99.99, 100.00));
    }

    @Test
    void subCentNetDueIsRoundedHalfUp() {
        assertEquals(10000L, BhtSummeryController.toCents(99.995));
        assertFalse(blocked(100.00, 99.995));
    }

    @Test
    void underAllocationBelowOneRupeeIsAllowed() {
        assertFalse(blocked(99.01, 100.00));
    }

    @Test
    void underAllocationOfOneRupeeIsBlocked() {
        assertTrue(blocked(99.00, 100.00));
    }

    @Test
    void overAllocationBelowOneRupeeIsAllowed() {
        assertFalse(blocked(100.02, 100.00));
        assertFalse(blocked(100.99, 100.00));
    }

    @Test
    void overAllocationOfOneRupeeIsBlocked() {
        assertTrue(blocked(101.00, 100.00));
    }

    @Test
    void exactEqualIsAllowed() {
        assertFalse(blocked(100.00, 100.00));
        assertFalse(blocked(0.0, 0.0));
    }

    @Test
    void largerTotalsDoNotLoseCents() {
        assertFalse(blocked(123456.78, 123455.79));
        assertTrue(blocked(123457.78, 123456.78));
    }

    @Test
    void rowsAreAddedInCents() {
        long sum = BhtSummeryController.sumAllocationCents(rows(60.00, 39.99));
        assertEquals(9999L, sum);
        assertFalse(BhtSummeryController.isAllocationOutsideTolerance(sum, BhtSummeryController.toCents(99.99)));
    }

    @Test
    void eachRowIsRoundedOnItsOwn() {
        assertEquals(22L, BhtSummeryController.sumAllocationCents(rows(0.105, 0.105)));
        assertFalse(BhtSummeryController.isAllocationOutsideTolerance(22L, BhtSummeryController.toCents(0.21)));
    }

    @Test
    void threeRowsOneCentOverSubCentDueAreAllowed() {
        long sum = BhtSummeryController.sumAllocationCents(rows(30.00, 30.00, 40.01));
        assertEquals(10001L, sum);
        assertFalse(BhtSummeryController.isAllocationOutsideTolerance(sum, BhtSummeryController.toCents(99.995)));
    }

    @Test
    void halfCentRoundsUpWithTheSameRuleAsTheNetDue() {
        assertEquals(101L, BhtSummeryController.toCents(1.005));
        assertEquals(101L, BhtSummeryController.sumAllocationCents(rows(1.005)));
        assertFalse(BhtSummeryController.isAllocationOutsideTolerance(
                BhtSummeryController.sumAllocationCents(rows(1.005)), BhtSummeryController.toCents(2.00)));
    }

    @Test
    void emptyRowsSumToZero() {
        assertEquals(0L, BhtSummeryController.sumAllocationCents(rows()));
    }
}
