package com.divudi.core.data.dto;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ItemRatesDTOTest {

    private static final double DELTA = 0.0001;

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    @Test
    public void perUnit_packLine_dividesPackRatesButNotCostRate() {
        ItemRatesDTO rates = ItemRatesDTO.perUnit(bd("80"), bd("120"), bd("12"), bd("7.5"), bd("10"));

        assertEquals(8.0, rates.getPurchaseRate(), DELTA);
        assertEquals(12.0, rates.getRetailRate(), DELTA);
        assertEquals(7.5, rates.getCostRate(), DELTA);
    }

    @Test
    public void perUnit_singleUnitLine_keepsRates() {
        ItemRatesDTO rates = ItemRatesDTO.perUnit(bd("8"), bd("12"), null, bd("8"), BigDecimal.ONE);

        assertEquals(8.0, rates.getPurchaseRate(), DELTA);
        assertEquals(12.0, rates.getRetailRate(), DELTA);
        assertEquals(8.0, rates.getCostRate(), DELTA);
    }

    @Test
    public void perUnit_noRetailSaleRate_usesPerUnitRetailRateWithoutDividing() {
        ItemRatesDTO rates = ItemRatesDTO.perUnit(bd("80"), bd("0.0000"), bd("12"), null, bd("10"));

        assertEquals(12.0, rates.getRetailRate(), DELTA);
        assertEquals(0.0, rates.getCostRate(), DELTA);
    }

    @Test
    public void perUnit_missingValuesAndZeroPackSize_givesZeroAndDoesNotDivideByZero() {
        ItemRatesDTO empty = ItemRatesDTO.perUnit(null, null, null, null, null);
        ItemRatesDTO zeroPack = ItemRatesDTO.perUnit(bd("8"), bd("12"), null, null, BigDecimal.ZERO);

        assertEquals(0.0, empty.getPurchaseRate(), DELTA);
        assertEquals(0.0, empty.getRetailRate(), DELTA);
        assertEquals(8.0, zeroPack.getPurchaseRate(), DELTA);
        assertEquals(12.0, zeroPack.getRetailRate(), DELTA);
    }
}
