package com.divudi.core.util;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillItemFinanceDetails;
import java.util.Date;
import java.util.List;

/**
 * Checks on a GRN that is not approved yet (#23810). No container needed.
 */
public final class GrnStateCheck {

    public static final int MAX_REASON_LENGTH = 200;

    /** A claimed GRN that did not reach PHARMACY_GRN. */
    public static final String APPROVAL_NOT_FINISHED = "The approval of this GRN started and did not finish."
            + " Do not make a new GRN for this purchase order. Contact support.";

    private GrnStateCheck() {
    }

    /**
     * Compares the saved GRN with what the page had when it was opened.
     *
     * @param saved the bill as read from the database now
     * @param openedCompleted whether the page's copy is finalized
     * @param openedCompletedAt the finalize time of the page's copy
     * @param openedSendBackId id of the newest Send back record when the page
     * opened the GRN, or 0. A Send back clears the finalize state, so this is
     * what stays different after it.
     * @param savedSendBackId the same, as read now
     * @return the message for the user, or null if the page is up to date
     */
    public static String changedSinceOpened(Bill saved, boolean openedCompleted, Date openedCompletedAt,
            long openedSendBackId, long savedSendBackId) {
        if (saved == null) {
            return "This GRN was not found";
        }
        if (saved.isRetired() || saved.isCancelled()) {
            return "This GRN was rejected. You cannot change it.";
        }
        if (saved.getBillTypeAtomic() == BillTypeAtomic.PHARMACY_GRN) {
            return "This GRN is already approved";
        }
        // Only an approval sets checked on a GRN that is not approved yet.
        if (saved.isChecked()) {
            return APPROVAL_NOT_FINISHED;
        }
        if (openedSendBackId != savedSendBackId) {
            return "This GRN was sent back after you opened it. Open it again.";
        }
        if (saved.isCompleted() != openedCompleted) {
            return saved.isCompleted()
                    ? "This GRN was finalized after you opened it. Open it again."
                    : "This GRN was sent back after you opened it. Open it again.";
        }
        // A second finalize gives a new finalize time.
        // The database can round or cut the time, so allow less than one second.
        if (openedCompleted && !sameFinalize(saved.getCompletedAt(), openedCompletedAt)) {
            return "This GRN was finalized again after you opened it. Open it again.";
        }
        return null;
    }

    private static boolean sameFinalize(Date saved, Date opened) {
        if (saved == null || opened == null) {
            return saved == opened;
        }
        return Math.abs(saved.getTime() - opened.getTime()) < 1000L;
    }

    /**
     * True if at least one line that is not removed has a quantity or a free
     * quantity above zero.
     */
    public static boolean hasReceivedQuantity(List<BillItem> billItems) {
        if (billItems == null) {
            return false;
        }
        for (BillItem bi : billItems) {
            if (bi == null || bi.isRetired()) {
                continue;
            }
            BillItemFinanceDetails f = bi.getBillItemFinanceDetails();
            if (f == null) {
                continue;
            }
            if (BigDecimalUtil.isPositive(f.getQuantity()) || BigDecimalUtil.isPositive(f.getFreeQuantity())) {
                return true;
            }
        }
        return false;
    }

    /**
     * @return the message for the user, or null if the reason is acceptable
     */
    public static String reasonError(String reason) {
        if (reason == null || reason.trim().isEmpty()) {
            return "Please enter a reason";
        }
        if (reason.trim().length() > MAX_REASON_LENGTH) {
            return "The reason is too long. Use " + MAX_REASON_LENGTH + " characters or less.";
        }
        return null;
    }
}
