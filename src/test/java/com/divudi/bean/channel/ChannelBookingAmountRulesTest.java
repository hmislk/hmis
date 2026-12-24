package com.divudi.bean.channel;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChannelBookingAmountRulesTest {

    private static Bill booking(PaymentMethod method, double paid, double balance) {
        Bill b = new BilledBill();
        b.setPaymentMethod(method);
        b.setNetTotal(2900);
        b.setPaidAmount(paid);
        b.setBalance(balance);
        return b;
    }

    @Test
    void onCallBookingOwesTheNetTotal() {
        Bill b = booking(PaymentMethod.OnCall, 0, 2200);
        ChannelBookingAmountRules.applyFinalAmounts(b);
        assertEquals(2900, b.getBalance(), 0.001);
        assertEquals(0, b.getPaidAmount(), 0.001);
    }

    @Test
    void bookingPaidAtOnceHasPaidTheNetTotal() {
        for (PaymentMethod method : new PaymentMethod[]{PaymentMethod.Cash, PaymentMethod.Card, PaymentMethod.Cheque,
            PaymentMethod.Slip, PaymentMethod.OnlineSettlement, PaymentMethod.Agent}) {
            Bill b = booking(method, 2200, 0);
            ChannelBookingAmountRules.applyFinalAmounts(b);
            assertEquals(2900, b.getPaidAmount(), 0.001, method.name());
            assertEquals(0, b.getBalance(), 0.001, method.name());
        }
    }

    @Test
    void otherPaymentMethodsAreNotChanged() {
        for (PaymentMethod method : new PaymentMethod[]{PaymentMethod.MultiplePaymentMethods, PaymentMethod.Staff,
            PaymentMethod.Credit}) {
            Bill b = booking(method, 2200, 5);
            ChannelBookingAmountRules.applyFinalAmounts(b);
            assertEquals(2200, b.getPaidAmount(), 0.001, method.name());
            assertEquals(5, b.getBalance(), 0.001, method.name());
        }
    }

    @Test
    void byMonthPaidAmountFollowsTheNetTotalExceptOnCall() {
        for (PaymentMethod method : new PaymentMethod[]{PaymentMethod.Cash, PaymentMethod.MultiplePaymentMethods,
            PaymentMethod.Staff, PaymentMethod.Credit, PaymentMethod.ewallet}) {
            Bill b = booking(method, 3000, 5);
            ChannelBookingAmountRules.applyPaidAmountFromNetTotal(b);
            assertEquals(2900, b.getPaidAmount(), 0.001, method.name());
            assertEquals(5, b.getBalance(), 0.001, method.name());
        }
        Bill onCall = booking(PaymentMethod.OnCall, 0, 2900);
        ChannelBookingAmountRules.applyPaidAmountFromNetTotal(onCall);
        assertEquals(0, onCall.getPaidAmount(), 0.001);
    }
}
