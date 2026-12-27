package com.divudi.core.data.dto;

import com.divudi.core.data.BillFinanceType;
import com.divudi.core.data.BillTypeAtomic;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Rules of the combined payment receipt of an admission. The receipt is a
 * report: it lists the patient payments of one admission and writes nothing.
 *
 * Included: inward deposit, inward payment and post-final-bill payment, and
 * the refund of each (shown as minus). Left out: every cancellation bill, and
 * every bill that was cancelled, so a cancelled payment and its reversal both
 * disappear. Credit company payments and credit company shares are never part
 * of it.
 */
public final class CombinedPaymentReceiptCalculator {

    /**
     * Bill types listed on the receipt. No cancellation type is in this list.
     */
    public static final List<BillTypeAtomic> INCLUDED_TYPES = Collections.unmodifiableList(Arrays.asList(
            BillTypeAtomic.INWARD_DEPOSIT,
            BillTypeAtomic.INWARD_PAYMENT,
            BillTypeAtomic.POST_FINAL_BILL_INWARD_PAYMENT,
            BillTypeAtomic.INWARD_DEPOSIT_REFUND,
            BillTypeAtomic.INWARD_PAYMENT_REFUND,
            BillTypeAtomic.POST_FINAL_BILL_INWARD_PAYMENT_REFUND));

    private CombinedPaymentReceiptCalculator() {
    }

    /**
     * Amount signed by the money direction of the bill type: cash in is
     * positive, cash out (a refund) is negative.
     */
    public static double signedAmount(BillTypeAtomic type, Double netTotal) {
        if (type == null || netTotal == null) {
            return 0.0;
        }
        double magnitude = Math.abs(netTotal);
        return type.getBillFinanceType() == BillFinanceType.CASH_OUT ? -magnitude : magnitude;
    }

    /**
     * Total paid: the sum of the signed lines.
     */
    public static double total(List<CombinedPaymentReceiptLine> lines) {
        double sum = 0.0;
        if (lines != null) {
            for (CombinedPaymentReceiptLine line : lines) {
                if (line != null) {
                    sum += line.getSignedAmount();
                }
            }
        }
        return sum;
    }
}
