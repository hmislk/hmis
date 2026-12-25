package com.divudi.core.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BillItemRateTest {

    @Test
    void rateEqualsGross_whenQtyIsOne() {
        BillItem bi = new BillItem();
        bi.setQty(1.0);
        bi.setRate(100.0);
        bi.setGrossValue(250.0);
        bi.syncRateWithGrossValue();
        assertEquals(250.0, bi.getRate(), 0.0001);
        assertEquals(bi.getGrossValue(), bi.getRate(), 0.0001);
    }

    @Test
    void rateIsUnitPrice_whenQtyIsMoreThanOne() {
        BillItem bi = new BillItem();
        bi.setQty(3.0);
        bi.setGrossValue(750.0);
        bi.syncRateWithGrossValue();
        assertEquals(250.0, bi.getRate(), 0.0001);
    }

    @Test
    void qtyMissing_isTakenAsOne() {
        BillItem bi = new BillItem();
        bi.setGrossValue(80.0);
        bi.syncRateWithGrossValue();
        assertEquals(80.0, bi.getRate(), 0.0001);
    }
}
