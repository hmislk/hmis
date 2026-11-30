package com.divudi.bean.inward;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * A small inward balance is shown as zero (#26397).
 */
class InwardBalanceDisplayTest {

    @Test
    void halfCentDueIsShownAsZero() {
        assertEquals(0.0, InwardBalanceDisplay.shown(0.005000000004, 1.0), 0.0);
    }

    @Test
    void dueBelowOneIsShownAsZero() {
        assertEquals(0.0, InwardBalanceDisplay.shown(0.99, 1.0), 0.0);
    }

    @Test
    void refundDueBelowOneIsShownAsZero() {
        assertEquals(0.0, InwardBalanceDisplay.shown(-0.99, 1.0), 0.0);
    }

    @Test
    void dueOfOneOrMoreIsShownAsItIs() {
        assertEquals(1.0, InwardBalanceDisplay.shown(1.0, 1.0), 0.0);
        assertEquals(1500.25, InwardBalanceDisplay.shown(1500.25, 1.0), 0.0);
        assertEquals(-2.5, InwardBalanceDisplay.shown(-2.5, 1.0), 0.0);
    }

    @Test
    void zeroThresholdShowsEveryBalance() {
        assertEquals(0.01, InwardBalanceDisplay.shown(0.01, 0.0), 0.0);
    }
}
