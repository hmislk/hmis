package com.divudi.bean.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure rules for channel booking cancel and refund (#26378).
 */
public final class ChannelRefundRules {

    private ChannelRefundRules() {
    }

    /**
     * The fees the Refund tab shows and refunds. An online booking shows the
     * fees of its reference bill; any other booking shows its own fees.
     */
    public static List<BillFee> refundFees(Bill bill, List<BillFee> ownFees) {
        if (bill != null && bill.getReferenceBill() != null && bill.getReferenceBill().getOnlineBooking() != null) {
            List<BillFee> referenceFees = bill.getReferenceBill().getBillFees();
            return referenceFees == null ? new ArrayList<>() : referenceFees;
        }
        return ownFees == null ? new ArrayList<>() : ownFees;
    }

    /**
     * The sum of the refund amounts the cashier typed on the fees.
     */
    public static double refundTotal(List<BillFee> fees) {
        double total = 0;
        if (fees == null) {
            return total;
        }
        for (BillFee bf : fees) {
            if (bf.getTmpChangedValue() != null) {
                total += bf.getTmpChangedValue();
            }
        }
        return total;
    }

    /**
     * The staff credit after a cancel or refund gives back the amount.
     */
    public static double creditAfterGiveBack(double currentCredit, double amount) {
        return currentCredit - Math.abs(amount);
    }
}
