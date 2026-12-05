package com.divudi.bean.pharmacy;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PharmacyConfigControllerInwardPaperTest {

    @Test
    void acceptsLengthsInInMmAndCm() {
        assertTrue(PharmacyConfigController.isSafeCssLength("2.5in"));
        assertTrue(PharmacyConfigController.isSafeCssLength("63mm"));
        assertTrue(PharmacyConfigController.isSafeCssLength("6cm"));
        assertTrue(PharmacyConfigController.isSafeCssLength("2.5cm"));
    }

    @Test
    void refusesAnythingElse() {
        assertFalse(PharmacyConfigController.isSafeCssLength(null));
        assertFalse(PharmacyConfigController.isSafeCssLength(""));
        assertFalse(PharmacyConfigController.isSafeCssLength("2.5"));
        assertFalse(PharmacyConfigController.isSafeCssLength("100px"));
        assertFalse(PharmacyConfigController.isSafeCssLength("2in; color:red"));
        assertFalse(PharmacyConfigController.isSafeCssLength("-2in"));
        assertFalse(PharmacyConfigController.isSafeCssLength("expression(1)"));
    }

    @Test
    void fallsBackToTheDefaultForABadValue() {
        assertEquals("1.5in", PharmacyConfigController.safeCssLengthOrDefault("bad", "1.5in"));
        assertEquals("1.5in", PharmacyConfigController.safeCssLengthOrDefault(null, "1.5in"));
        assertEquals("2.5in", PharmacyConfigController.safeCssLengthOrDefault(" 2.5IN ", "1.5in"));
        assertEquals("2.5cm", PharmacyConfigController.safeCssLengthOrDefault(" 2.5CM ", "1.5in"));
    }
}
