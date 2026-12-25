package com.divudi.service.channel;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.entity.Institution;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ChannelSettleSplitRulesTest {

    private static ComponentDetail part(PaymentMethod method) {
        ComponentDetail cd = new ComponentDetail();
        cd.setPaymentMethod(method);
        return cd;
    }

    private static ComponentDetail cash(double value) {
        ComponentDetail cd = part(PaymentMethod.Cash);
        cd.getPaymentMethodData().getCash().setTotalValue(value);
        return cd;
    }

    private static ComponentDetail card(double value) {
        ComponentDetail cd = part(PaymentMethod.Card);
        cd.getPaymentMethodData().getCreditCard().setTotalValue(value);
        cd.getPaymentMethodData().getCreditCard().setNo("1234");
        cd.getPaymentMethodData().getCreditCard().setInstitution(new Institution());
        return cd;
    }

    private static List<ComponentDetail> parts(ComponentDetail... parts) {
        return new ArrayList<>(Arrays.asList(parts));
    }

    @Test
    void cashAndCardThatAddUpToTheNetTotalAreAccepted() {
        assertNull(ChannelSettleSplitRules.componentsError(parts(cash(300), card(700)), 1000));
        assertNull(ChannelSettleSplitRules.componentsError(parts(cash(333.33), card(666.67)), 1000));
        assertNull(ChannelSettleSplitRules.componentsError(parts(cash(0.1), card(0.2)), 0.3));
        // A net total with more decimals than the cashier can enter
        assertNull(ChannelSettleSplitRules.componentsError(parts(cash(1000), card(33.33)), 1033.333));
    }

    @Test
    void onePartOfTheFullAmountIsAccepted() {
        assertNull(ChannelSettleSplitRules.componentsError(parts(cash(1000)), 1000));
    }

    @Test
    void aWrongSumIsRefused() {
        assertEquals("The payment parts (999.99) do not add up to the net total (1,000.00).",
                ChannelSettleSplitRules.componentsError(parts(cash(299.99), card(700)), 1000));
        assertEquals("The payment parts (1,000.01) do not add up to the net total (1,000.00).",
                ChannelSettleSplitRules.componentsError(parts(cash(300.01), card(700)), 1000));
    }

    @Test
    void noPartsOrAPartWithoutAMethodIsRefused() {
        assertEquals(ChannelSettlePaymentRows.NO_SPLIT_DETAILS_MESSAGE, ChannelSettleSplitRules.componentsError(null, 1000));
        assertEquals(ChannelSettlePaymentRows.NO_SPLIT_DETAILS_MESSAGE, ChannelSettleSplitRules.componentsError(parts(), 1000));
        assertEquals(ChannelSettleSplitRules.NO_METHOD_MESSAGE,
                ChannelSettleSplitRules.componentsError(parts(cash(1000), part(null)), 1000));
    }

    @Test
    void depositStaffAgentAndCreditPartsAreRefused() {
        for (PaymentMethod method : PaymentMethod.values()) {
            if (!ChannelSettleSplitRules.ALLOWED_METHODS.contains(method)) {
                assertEquals(method.getLabel() + " cannot be a part of a split payment here.",
                        ChannelSettleSplitRules.componentsError(parts(cash(1000), part(method)), 1000));
            }
        }
    }

    @Test
    void aZeroOrNegativePartIsRefused() {
        assertEquals(ChannelSettleSplitRules.NO_AMOUNT_MESSAGE,
                ChannelSettleSplitRules.componentsError(parts(cash(1000), card(0)), 1000));
        assertEquals(ChannelSettleSplitRules.NO_AMOUNT_MESSAGE,
                ChannelSettleSplitRules.componentsError(parts(cash(1100), card(-100)), 1000));
    }

    @Test
    void aPartWithoutItsDetailsIsRefused() {
        ComponentDetail noBank = card(700);
        noBank.getPaymentMethodData().getCreditCard().setInstitution(null);
        assertEquals("Please Fill Credit Card Number and Bank",
                ChannelSettleSplitRules.componentsError(parts(cash(300), noBank), 1000));
        ComponentDetail cheque = part(PaymentMethod.Cheque);
        cheque.getPaymentMethodData().getCheque().setTotalValue(1000);
        assertEquals("Please select Cheque Number,Bank and Cheque Date",
                ChannelSettleSplitRules.componentsError(parts(cheque), 1000));
        ComponentDetail slip = part(PaymentMethod.Slip);
        slip.getPaymentMethodData().getSlip().setTotalValue(1000);
        slip.getPaymentMethodData().getSlip().setInstitution(new Institution());
        slip.getPaymentMethodData().getSlip().setDate(new Date());
        assertNull(ChannelSettleSplitRules.componentsError(parts(slip), 1000));
        ComponentDetail wallet = part(PaymentMethod.ewallet);
        wallet.getPaymentMethodData().getEwallet().setTotalValue(1000);
        wallet.getPaymentMethodData().getEwallet().setInstitution(new Institution());
        assertEquals("Please Fill eWallet Reference Number and Bank",
                ChannelSettleSplitRules.componentsError(parts(wallet), 1000));
        wallet.getPaymentMethodData().getEwallet().setNo("W1");
        assertNull(ChannelSettleSplitRules.componentsError(parts(wallet), 1000));
    }

    @Test
    void theRemainingAmountGoesToTheNewPartAndIsNeverNegative() {
        ComponentDetail second = part(PaymentMethod.Card);
        List<ComponentDetail> entered = parts(cash(333.33), second);
        assertEquals(666.67, ChannelSettleSplitRules.remaining(entered, 1000));
        ChannelSettleSplitRules.fillRemaining(entered, 1000);
        assertEquals(666.67, second.getPaymentMethodData().getCreditCard().getTotalValue());
        assertEquals(0.0, ChannelSettleSplitRules.remaining(entered, 1000));

        ComponentDetail extra = part(PaymentMethod.Cash);
        List<ComponentDetail> tooMuch = parts(cash(1200), extra);
        ChannelSettleSplitRules.fillRemaining(tooMuch, 1000);
        assertEquals(0.0, extra.getPaymentMethodData().getCash().getTotalValue());
    }
}
