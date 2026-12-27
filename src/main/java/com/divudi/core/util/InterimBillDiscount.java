package com.divudi.core.util;

/**
 * Pure rules for the discount (an amount) given at the Interim Bill stage
 * (issue #26526). No state, no database; the controller applies the results.
 */
public final class InterimBillDiscount {

    /** Application option that turns the interim discount on. Default off. */
    public static final String OPTION_KEY = "Inward Interim Bill - Allow Discount";

    /** Same length as the column on the admission. */
    public static final int MAX_COMMENT_LENGTH = 500;

    private InterimBillDiscount() {
    }

    /** A missing or negative value counts as no discount. */
    public static double amountOrZero(Double stored) {
        if (stored == null || stored.isNaN() || stored < 0) {
            return 0.0;
        }
        return stored;
    }

    /** An amount rounded to 2 decimals (half up), the precision of money on a bill. */
    public static double roundToCents(double amount) {
        if (Double.isNaN(amount) || Double.isInfinite(amount)) {
            return 0.0;
        }
        return java.math.BigDecimal.valueOf(amount).setScale(2, java.math.RoundingMode.HALF_UP).doubleValue();
    }

    /**
     * True when the discounts together are more than the charges before VAT.
     * Both sides are compared at 2 decimals, so saving and settling use the same boundary.
     */
    public static boolean exceedsCharges(double itemDiscount, double chargeTypeDiscount,
            double billLevelDiscount, double chargesBeforeVat) {
        return exceedsCharges(itemDiscount + chargeTypeDiscount + billLevelDiscount, chargesBeforeVat);
    }

    /** Same rule for an aggregate discount (item + charge type + bill level). */
    public static boolean exceedsCharges(double totalDiscount, double chargesBeforeVat) {
        return roundToCents(totalDiscount) > roundToCents(chargesBeforeVat);
    }

    /** Trimmed comment, cut to the column length; null when empty. */
    public static String cleanComment(String comment) {
        if (comment == null) {
            return null;
        }
        String t = comment.trim();
        if (t.isEmpty()) {
            return null;
        }
        return t.length() > MAX_COMMENT_LENGTH ? t.substring(0, MAX_COMMENT_LENGTH) : t;
    }

    /** What to store on the admission: the amount at 2 decimals; null for no discount. */
    public static Double amountToStore(double amount) {
        double cents = roundToCents(amount);
        return cents > 0 ? cents : null;
    }
}
