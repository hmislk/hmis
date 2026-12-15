package com.divudi.bean.pharmacy;

import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.entity.pharmacy.Ampp;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The retail-below-purchase check must fail only when retail is strictly lower, also after
 * the retail rate per unit is stored at scale 4 (#26942).
 */
public class DirectPurchaseRetailRateCheckTest {

    private Ampp pack3() {
        Ampp ampp = new Ampp();
        ampp.setDblValue(3.0);
        return ampp;
    }

    @Test
    @DisplayName("Pack of 3, purchase and retail pack rate 1: equal passes, also at the stored scale")
    void equalPackRatesPass() {
        BigDecimal storedRetailPerUnit = new BigDecimal("0.3333");
        assertFalse(PharmacyDirectPurchaseController.isRetailRateBelowPurchaseRate(
                pack3(), new BigDecimal("1.0000"), storedRetailPerUnit, new BigDecimal("3")));
        BigDecimal unroundedRetailPerUnit = BigDecimal.ONE.divide(new BigDecimal("3"), java.math.MathContext.DECIMAL64);
        assertFalse(PharmacyDirectPurchaseController.isRetailRateBelowPurchaseRate(
                pack3(), new BigDecimal("1.0000"), unroundedRetailPerUnit, new BigDecimal("3")));
    }

    @Test
    @DisplayName("Pack of 3, retail one cent lower per pack fails")
    void retailOneCentLowerFails() {
        BigDecimal retailPerUnit = new BigDecimal("0.99").divide(new BigDecimal("3"), java.math.MathContext.DECIMAL64);
        assertTrue(PharmacyDirectPurchaseController.isRetailRateBelowPurchaseRate(
                pack3(), new BigDecimal("1.00"), retailPerUnit, new BigDecimal("3")));
    }

    @Test
    @DisplayName("Single unit item: equal passes, lower fails")
    void ampEqualAndLower() {
        Amp amp = new Amp();
        assertFalse(PharmacyDirectPurchaseController.isRetailRateBelowPurchaseRate(
                amp, new BigDecimal("5.00"), new BigDecimal("5.00"), BigDecimal.ONE));
        assertTrue(PharmacyDirectPurchaseController.isRetailRateBelowPurchaseRate(
                amp, new BigDecimal("5.00"), new BigDecimal("4.99"), BigDecimal.ONE));
    }
}
