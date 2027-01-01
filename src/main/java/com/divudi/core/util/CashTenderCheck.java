package com.divudi.core.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Compares a cash tender with a bill net total in money terms (issue #27025).
 * <p>
 * The net total is calculated from item rates as a double, so it can be a
 * value such as 124.80000000001. A direct double compare then treats an exact
 * tender of 124.80 as too little. This class rounds both values to 2 decimals
 * (HALF_UP) before the compare.
 */
public final class CashTenderCheck {

    private static final int MONEY_SCALE = 2;

    private CashTenderCheck() {
    }

    /**
     * Returns true when the tendered amount covers the net total, when both are
     * rounded to 2 decimals (HALF_UP).
     *
     * @param tendered the cash amount the customer gives
     * @param netTotal the bill net total
     * @return true when the rounded tender is equal to or more than the rounded
     * net total
     */
    public static boolean isTenderEnough(double tendered, double netTotal) {
        if (!Double.isFinite(tendered) || !Double.isFinite(netTotal)) {
            return tendered >= netTotal;
        }
        return toMoney(tendered).compareTo(toMoney(netTotal)) >= 0;
    }

    /**
     * Returns true when the amount is 0.00 after it is rounded to 2 decimals
     * (HALF_UP). Such an amount is only floating-point noise, and a plain
     * format of a negative one shows "-0.00" (issue #27366).
     */
    public static boolean isZeroAmount(double amount) {
        return Double.isFinite(amount) && toMoney(amount).signum() == 0;
    }

    private static BigDecimal toMoney(double value) {
        return BigDecimal.valueOf(value).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
