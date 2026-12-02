package com.divudi.service;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.entity.PaymentScheme;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiscountSchemeMinimumBillValueTest {

    private PaymentScheme scheme(Double min) {
        PaymentScheme s = new PaymentScheme();
        s.setMinimumBillValue(min);
        return s;
    }

    @Test
    void decimalTieOfGrossRoundsUp() {
        assertFalse(DiscountSchemeValidationService.isBelowMinimumBillValue(scheme(1.01), 1.005));
    }

    @Test
    void minimumBillValueTextSendsZeroForEmptyAndOmitsAbsent() {
        javax.json.JsonObject absent = javax.json.Json.createObjectBuilder().build();
        javax.json.JsonObject empty = javax.json.Json.createObjectBuilder().add("minimumBillValue", " ").build();
        javax.json.JsonObject zero = javax.json.Json.createObjectBuilder().add("minimumBillValue", "0").build();
        javax.json.JsonObject value = javax.json.Json.createObjectBuilder().add("minimumBillValue", "1000").build();
        assertEquals(null, AnthropicApiService.minimumBillValueText(absent));
        assertEquals("0", AnthropicApiService.minimumBillValueText(empty));
        assertEquals("0", AnthropicApiService.minimumBillValueText(zero));
        assertEquals("1000", AnthropicApiService.minimumBillValueText(value));
    }

    @Test
    void minimumBillValueTextKeepsNumberAndOmitsOtherTypes() {
        javax.json.JsonObject number = javax.json.Json.createObjectBuilder().add("minimumBillValue", 1000).build();
        javax.json.JsonObject jsonNull = javax.json.Json.createObjectBuilder().addNull("minimumBillValue").build();
        javax.json.JsonObject bool = javax.json.Json.createObjectBuilder().add("minimumBillValue", true).build();
        assertEquals("1000", AnthropicApiService.minimumBillValueText(number));
        assertEquals(null, AnthropicApiService.minimumBillValueText(jsonNull));
        assertEquals(null, AnthropicApiService.minimumBillValueText(bool));
    }

    @Test
    void nullSchemeIsNeverBelow() {
        assertFalse(DiscountSchemeValidationService.isBelowMinimumBillValue(null, 10));
    }

    @Test
    void nullOrZeroMinimumMeansNoMinimum() {
        assertFalse(DiscountSchemeValidationService.isBelowMinimumBillValue(scheme(null), 0));
        assertFalse(DiscountSchemeValidationService.isBelowMinimumBillValue(scheme(0.0), 0));
    }

    @Test
    void belowMinimumIsBelow() {
        assertTrue(DiscountSchemeValidationService.isBelowMinimumBillValue(scheme(1000.0), 800));
    }

    @Test
    void equalToMinimumQualifies() {
        assertFalse(DiscountSchemeValidationService.isBelowMinimumBillValue(scheme(1000.0), 1000));
    }

    @Test
    void aboveMinimumQualifies() {
        assertFalse(DiscountSchemeValidationService.isBelowMinimumBillValue(scheme(1000.0), 1200));
    }

    private PaymentMethodData withCard(double v) {
        PaymentMethodData d = new PaymentMethodData();
        d.getCreditCard().setTotalValue(v);
        return d;
    }

    @Test
    void singleCardWithOldAmountDoesNotMatchNewNet() {
        assertFalse(DiscountSchemeValidationService.nonCashPaymentMatchesNewNetTotal(PaymentMethod.Card, withCard(900), 1000));
    }

    @Test
    void singleCardWithNewAmountMatches() {
        assertTrue(DiscountSchemeValidationService.nonCashPaymentMatchesNewNetTotal(PaymentMethod.Card, withCard(1000), 1000));
        assertTrue(DiscountSchemeValidationService.nonCashPaymentMatchesNewNetTotal(PaymentMethod.Card, withCard(1000.5), 1000));
    }

    @Test
    void everySingleNonCashMethodIsChecked() {
        PaymentMethodData d = new PaymentMethodData();
        d.getCheque().setTotalValue(900);
        d.getSlip().setTotalValue(900);
        d.getEwallet().setTotalValue(900);
        d.getOnlineSettlement().setTotalValue(900);
        d.getStaffCredit().setTotalValue(900);
        d.getPatient_deposit().setTotalValue(900);
        for (PaymentMethod pm : new PaymentMethod[]{PaymentMethod.Cheque, PaymentMethod.Slip, PaymentMethod.ewallet,
            PaymentMethod.OnlineSettlement, PaymentMethod.Staff, PaymentMethod.PatientDeposit}) {
            assertFalse(DiscountSchemeValidationService.nonCashPaymentMatchesNewNetTotal(pm, d, 1000), pm.name());
        }
    }

    @Test
    void methodWithNoEnteredAmountSettlesAtNewTotal() {
        assertTrue(DiscountSchemeValidationService.nonCashPaymentMatchesNewNetTotal(PaymentMethod.Card, new PaymentMethodData(), 1000));
        assertTrue(DiscountSchemeValidationService.nonCashPaymentMatchesNewNetTotal(PaymentMethod.OnCall, new PaymentMethodData(), 1000));
        assertTrue(DiscountSchemeValidationService.nonCashPaymentMatchesNewNetTotal(PaymentMethod.Cash, new PaymentMethodData(), 1000));
        assertTrue(DiscountSchemeValidationService.nonCashPaymentMatchesNewNetTotal(PaymentMethod.Card, null, 1000));
    }

    @Test
    void multipleWithNoRowsDoesNotMatch() {
        PaymentMethodData d = new PaymentMethodData();
        assertFalse(DiscountSchemeValidationService.nonCashPaymentMatchesNewNetTotal(PaymentMethod.MultiplePaymentMethods, d, 1000));
    }

    @Test
    void grossIsRoundedToTwoDecimalsBeforeComparing() {
        assertFalse(DiscountSchemeValidationService.isBelowMinimumBillValue(scheme(1000.0), 999.996));
        assertTrue(DiscountSchemeValidationService.isBelowMinimumBillValue(scheme(1000.0), 999.994));
    }

    @Test
    void multiplePaymentSumCountsIouRows() {
        PaymentMethodData iou = new PaymentMethodData();
        iou.getIou().setTotalValue(300);
        ComponentDetail row1 = new ComponentDetail();
        row1.setPaymentMethod(PaymentMethod.IOU);
        row1.setPaymentMethodData(iou);
        ComponentDetail row2 = new ComponentDetail();
        row2.setPaymentMethod(PaymentMethod.YouOweMe);
        row2.setPaymentMethodData(iou);
        PaymentMethodData d = new PaymentMethodData();
        d.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().add(row1);
        d.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().add(row2);
        assertEquals(600.0, DiscountSchemeValidationService.sumOfMultiplePayments(d), 0.001);
    }
}
