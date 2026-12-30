package com.divudi.core.util;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CashTenderCheckTest {

    @Test
    void exactTenderWithCentsIsEnough() {
        assertTrue(CashTenderCheck.isTenderEnough(124.80, 124.80));
    }

    @Test
    void tenderOneCentLessIsNotEnough() {
        assertFalse(CashTenderCheck.isTenderEnough(124.79, 124.80));
    }

    @Test
    void netTotalWithFloatingPointNoiseIsCoveredByExactTender() {
        assertTrue(CashTenderCheck.isTenderEnough(124.80, 124.80000000001));
    }

    @Test
    void tenderWithFloatingPointNoiseCoversExactNetTotal() {
        assertTrue(CashTenderCheck.isTenderEnough(124.80000000001, 124.80));
    }

    @Test
    void sumOfRatesEqualToTenderIsEnough() {
        // 0.1 + 0.2 is 0.30000000000000004 as a double
        assertTrue(CashTenderCheck.isTenderEnough(0.30, 0.1 + 0.2));
    }

    @Test
    void largerTenderIsEnough() {
        assertTrue(CashTenderCheck.isTenderEnough(125.00, 124.80));
    }

    @Test
    void zeroTenderAgainstZeroNetTotalIsEnough() {
        assertTrue(CashTenderCheck.isTenderEnough(0.0, 0.0));
    }

    @Test
    void nonFiniteValuesUseThePlainCompare() {
        assertFalse(CashTenderCheck.isTenderEnough(Double.NaN, 124.80));
        assertTrue(CashTenderCheck.isTenderEnough(Double.POSITIVE_INFINITY, 124.80));
    }

    @Test
    public void floatingPointNoiseIsZeroAmount() {
        double net = 41.60 + 41.60 + 41.60;
        assertTrue(CashTenderCheck.isZeroAmount(124.80 - net));
        assertTrue(CashTenderCheck.isZeroAmount(net - 124.80));
        assertTrue(CashTenderCheck.isZeroAmount(0.0));
        assertTrue(CashTenderCheck.isZeroAmount(-0.0));
    }

    @Test
    public void oneCentEitherSideIsNotZeroAmount() {
        assertFalse(CashTenderCheck.isZeroAmount(124.81 - 124.80));
        assertFalse(CashTenderCheck.isZeroAmount(124.79 - 124.80));
        assertFalse(CashTenderCheck.isZeroAmount(Double.NaN));
    }
}
