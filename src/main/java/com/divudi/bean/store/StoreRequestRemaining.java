package com.divudi.bean.store;

import com.divudi.core.data.BillType;
import com.divudi.core.entity.BillItem;
import java.util.List;

/**
 * Hardening, tracked under #26854. Remaining quantity of transfer request lines,
 * shared by the issue guard and the cancel path.
 */
final class StoreRequestRemaining {

    static final double TOLERANCE = 0.001;

    private StoreRequestRemaining() {
    }

    /**
     * Requested quantity less issued quantity net of cancelled issues.
     */
    static double remainingQtyOf(StoreCalculation calc, BillItem requestItem) {
        double billedIssue = calc.getBilledIssuedByRequestedItem(requestItem, BillType.StoreTransferIssue);
        double cancelledIssue = calc.getCancelledIssuedByRequestedItem(requestItem, BillType.StoreTransferIssue);
        return requestItem.getQty() - (Math.abs(billedIssue) - Math.abs(cancelledIssue));
    }

    /**
     * True when any line still has remaining quantity.
     */
    static boolean anyRemaining(StoreCalculation calc, List<BillItem> lines) {
        if (lines == null) {
            return false;
        }
        for (BillItem line : lines) {
            if (remainingQtyOf(calc, line) > TOLERANCE) {
                return true;
            }
        }
        return false;
    }
}
