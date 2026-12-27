package com.divudi.bean.channel;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;

/**
 * Pure rules for the paid amount and balance of a new channel booking (#27200, #27168).
 */
public final class ChannelBookingAmountRules {

    private ChannelBookingAmountRules() {
    }

    /**
     * Call after the totals of the new booking are calculated from its bill
     * fees. An On Call booking owes the net total. A booking paid at once has
     * paid the net total. Other payment methods are not changed.
     */
    public static void applyFinalAmounts(Bill bill) {
        if (bill == null || bill.getPaymentMethod() == null) {
            return;
        }
        switch (bill.getPaymentMethod()) {
            case OnCall:
                bill.setBalance(bill.getNetTotal());
                break;
            case Cash:
            case Card:
            case Cheque:
            case Slip:
            case OnlineSettlement:
            case Agent:
                bill.setPaidAmount(bill.getNetTotal());
                bill.setBalance(0.0);
                break;
            default:
                break;
        }
    }

    /**
     * By Month page (#27205): a booking that is not On Call has paid its net
     * total, whatever the paid method (also Multiple Payment Methods, Staff,
     * Credit). Call after the totals are final. On Call stays unpaid and the
     * balance is not changed.
     */
    public static void applyPaidAmountFromNetTotal(Bill bill) {
        if (bill == null || bill.getPaymentMethod() == null
                || bill.getPaymentMethod() == PaymentMethod.OnCall) {
            return;
        }
        bill.setPaidAmount(bill.getNetTotal());
    }
}
