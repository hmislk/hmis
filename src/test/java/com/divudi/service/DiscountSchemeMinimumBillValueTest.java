package com.divudi.service;

import com.divudi.core.entity.PaymentScheme;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiscountSchemeMinimumBillValueTest {

    private PaymentScheme scheme(Double min) {
        PaymentScheme s = new PaymentScheme();
        s.setMinimumBillValue(min);
        return s;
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
}
