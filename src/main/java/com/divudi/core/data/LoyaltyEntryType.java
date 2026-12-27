package com.divudi.core.data;

/**
 * Kind of a loyalty point ledger row. The points of a row are signed:
 * positive adds to the patient balance, negative takes from it.
 */
public enum LoyaltyEntryType {
    /** Points earned when a bill is settled (positive). */
    EARN("Earned"),
    /** Earned points taken back because the bill was cancelled (negative). */
    EARN_CANCEL("Earned points taken back on cancellation"),
    /** Earned points taken back in proportion to a return or refund (negative). */
    EARN_RETURN("Earned points taken back on return"),
    /** Points spent as payment for a bill (negative). */
    REDEEM("Redeemed"),
    /** Redeemed points given back because the bill was cancelled (positive). */
    REDEEM_CANCEL("Redeemed points returned on cancellation"),
    /** Redeemed points given back because the refund was paid in points (positive). */
    REDEEM_RETURN("Redeemed points returned on refund"),
    /** Manual correction by a user with a reason (positive or negative). */
    ADJUSTMENT("Manual correction");

    private final String label;

    LoyaltyEntryType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
