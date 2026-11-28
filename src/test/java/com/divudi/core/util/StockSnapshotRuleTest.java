package com.divudi.core.util;

import com.divudi.core.util.StockSnapshotRule.RateKind;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StockSnapshotRuleTest {

    @Test
    void rowRateIsUsedWhenSet() {
        assertEquals(12.5, StockSnapshotRule.resolveRate(12.5, 99.0), 0.0001);
    }

    @Test
    void batchRateIsUsedWhenRowRateIsZeroOrNull() {
        assertEquals(99.0, StockSnapshotRule.resolveRate(0.0, 99.0), 0.0001);
        assertEquals(99.0, StockSnapshotRule.resolveRate(null, 99.0), 0.0001);
        assertEquals(0.0, StockSnapshotRule.resolveRate(null, null), 0.0001);
    }

    @Test
    void costRateFallsBackToBatchCostThenBatchPurchase() {
        assertEquals(5.0, StockSnapshotRule.resolveCostRate(5.0, 6.0, 7.0), 0.0001);
        assertEquals(6.0, StockSnapshotRule.resolveCostRate(0.0, 6.0, 7.0), 0.0001);
        assertEquals(7.0, StockSnapshotRule.resolveCostRate(null, null, 7.0), 0.0001);
        assertEquals(7.0, StockSnapshotRule.resolveCostRate(null, 0.0, 7.0), 0.0001);
    }

    @Test
    void negativeQuantityIsCounted() {
        assertEquals(-20.0, StockSnapshotRule.value(-2.0, 10.0), 0.0001);
    }

    @Test
    void snapshotSumCountsPositiveZeroAndNegativeBatches() {
        // qty, row rate, batch rate
        double[][] rows = {{10, 2.0, 9.0}, {-3, 4.0, 9.0}, {5, 0.0, 3.0}, {0, 1.0, 1.0}};
        double total = 0;
        for (double[] r : rows) {
            total += StockSnapshotRule.value(r[0], StockSnapshotRule.resolveRate(r[1], r[2]));
        }
        assertEquals(10 * 2.0 - 3 * 4.0 + 5 * 3.0, total, 0.0001);
    }

    @Test
    void nativeAndJpqlExpressionsUseRowRateThenBatchRate() {
        for (RateKind k : RateKind.values()) {
            String n = StockSnapshotRule.nativeRate(k, "sh", "ib");
            String j = StockSnapshotRule.jpqlRate(k, "sh", "ib");
            assertTrue(n.contains("sh.") && n.contains("ib."), n);
            assertTrue(j.contains("sh.") && j.contains("ib."), j);
            assertFalse(n.contains("STOCKQTY"), n);
        }
        assertTrue(StockSnapshotRule.nativeRate(RateKind.PURCHASE, "sh", "ib").contains("NULLIF(sh.PURCHASERATE, 0)"));
        assertTrue(StockSnapshotRule.jpqlRate(RateKind.RETAIL, "sh", "ib").contains("ib.retailsaleRate"));
    }
}
