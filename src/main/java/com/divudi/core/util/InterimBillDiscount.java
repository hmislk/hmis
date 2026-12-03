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

    /**
     * True when the discounts together are more than the charges before VAT.
     * A small rounding margin is allowed.
     */
    public static boolean exceedsCharges(double itemDiscount, double chargeTypeDiscount,
            double billLevelDiscount, double chargesBeforeVat) {
        return itemDiscount + chargeTypeDiscount + billLevelDiscount > chargesBeforeVat + 0.005;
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

    /** What to store on the admission: null for no discount. */
    public static Double amountToStore(double amount) {
        return amount > 0 ? amount : null;
    }
}
