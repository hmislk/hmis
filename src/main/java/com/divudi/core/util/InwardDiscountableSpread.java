package com.divudi.core.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Pure arithmetic for the "discountable charge type" rule of the inward final
 * bill (issue #26527), kept free of beans so it can be unit tested.
 * <p>
 * A bill-level discount (amount, or a percentage turned into an amount) falls
 * only on charge types flagged discountable. The discount is spread over those
 * rows in proportion to each row's net, the same rule the VAT already used.
 * A row that is not discountable gets no share.
 */
public final class InwardDiscountableSpread {

    private InwardDiscountableSpread() {
    }

    /** The row's net if it counts for the spread (discountable and net above zero), else zero. */
    public static BigDecimal eligibleNet(BigDecimal rowNet, boolean discountable) {
        if (!discountable || rowNet == null || rowNet.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        return rowNet;
    }

    /**
     * The part of the bill-level discount that falls on one row: zero for a
     * row that is not discountable, else the discount in proportion to the
     * row's net over the sum of the nets of the discountable rows.
     */
    public static BigDecimal share(BigDecimal billDiscount, BigDecimal rowNet, boolean discountable,
            BigDecimal sumOfDiscountableNets) {
        if (!discountable) {
            return BigDecimal.ZERO;
        }
        return InwardVatCalculator.billDiscountShare(billDiscount, rowNet, sumOfDiscountableNets);
    }

    /** A percentage of the discountable net, rounded to 2 decimals HALF_UP. Zero for a bad input. */
    public static BigDecimal percentToAmount(double percent, BigDecimal discountableNet) {
        if (discountableNet == null || discountableNet.signum() <= 0
                || !Double.isFinite(percent) || percent <= 0 || percent > 100) {
            return BigDecimal.ZERO;
        }
        return discountableNet.multiply(BigDecimal.valueOf(percent))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    /** True when the bill-level amount is larger than the discountable net. */
    public static boolean exceedsDiscountableNet(BigDecimal billDiscount, BigDecimal discountableNet) {
        if (billDiscount == null || billDiscount.signum() <= 0) {
            return false;
        }
        BigDecimal limit = discountableNet == null ? BigDecimal.ZERO : discountableNet;
        return billDiscount.compareTo(limit) > 0;
    }
}
