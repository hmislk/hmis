package com.divudi.core.util;

import com.divudi.core.entity.Bill;

/**
 * A page that was opened for one bill must not act on another bill that the
 * session holds later. The page sends the id of the bill it shows; the action
 * compares it with the session bill.
 */
public final class ShownBillCheck {

    public static final String DIFFERENT_BILL_MESSAGE
            = "This page shows a different bill. Open the bill again.";

    private ShownBillCheck() {
    }

    public static boolean matches(Long shownBillId, Bill sessionBill) {
        return shownBillId != null
                && sessionBill != null
                && sessionBill.getId() != null
                && shownBillId.equals(sessionBill.getId());
    }

    /**
     * Adds the standard error message and returns true when the shown bill id
     * is missing or is not the session bill.
     */
    public static boolean refuse(Long shownBillId, Bill sessionBill) {
        if (!matches(shownBillId, sessionBill)) {
            JsfUtil.addErrorMessage(DIFFERENT_BILL_MESSAGE);
            return true;
        }
        return false;
    }
}
