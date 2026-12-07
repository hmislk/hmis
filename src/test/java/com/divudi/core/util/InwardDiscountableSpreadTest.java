package com.divudi.core.util;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InwardDiscountableSpreadTest {

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    @Test
    void notDiscountableRowCountsForNothing() {
        assertEquals(0, InwardDiscountableSpread.eligibleNet(bd("500"), false).signum());
        assertEquals(0, InwardDiscountableSpread.eligibleNet(bd("-5"), true).signum());
        assertEquals(0, InwardDiscountableSpread.eligibleNet(null, true).signum());
        assertEquals(0, bd("500").compareTo(InwardDiscountableSpread.eligibleNet(bd("500"), true)));
    }

    @Test
    void nonDiscountableRowGetsNoShareAndTheRestSumToTheDiscount() {
        // rows: 1000 (yes), 3000 (yes), 6000 (no); discountable sum = 4000
        BigDecimal sum = InwardDiscountableSpread.eligibleNet(bd("1000"), true)
                .add(InwardDiscountableSpread.eligibleNet(bd("3000"), true))
                .add(InwardDiscountableSpread.eligibleNet(bd("6000"), false));
        assertEquals(0, bd("4000").compareTo(sum));
        BigDecimal a = InwardDiscountableSpread.share(bd("400"), bd("1000"), true, sum);
        BigDecimal b = InwardDiscountableSpread.share(bd("400"), bd("3000"), true, sum);
        BigDecimal c = InwardDiscountableSpread.share(bd("400"), bd("6000"), false, sum);
        assertEquals(0, bd("100").compareTo(a));
        assertEquals(0, bd("300").compareTo(b));
        assertEquals(0, c.signum());
        assertEquals(0, bd("400").compareTo(a.add(b)));
    }

    @Test
    void allDiscountableGivesTheSameShareAsBefore() {
        BigDecimal sum = bd("3000");
        assertEquals(InwardVatCalculator.billDiscountShare(bd("300"), bd("1000"), sum),
                InwardDiscountableSpread.share(bd("300"), bd("1000"), true, sum));
    }

    @Test
    void percentIsTakenOnTheDiscountableNetOnly() {
        assertEquals(bd("400.00"), InwardDiscountableSpread.percentToAmount(10, bd("4000")));
        assertEquals(bd("33.33"), InwardDiscountableSpread.percentToAmount(33.333, bd("100")));
        assertEquals(bd("0.01"), InwardDiscountableSpread.percentToAmount(0.5, bd("1.01")));
    }

    @Test
    void badPercentOrNoDiscountableNetGivesZero() {
        assertEquals(0, InwardDiscountableSpread.percentToAmount(-1, bd("100")).signum());
        assertEquals(0, InwardDiscountableSpread.percentToAmount(101, bd("100")).signum());
        assertEquals(0, InwardDiscountableSpread.percentToAmount(Double.NaN, bd("100")).signum());
        assertEquals(0, InwardDiscountableSpread.percentToAmount(10, BigDecimal.ZERO).signum());
        assertEquals(0, InwardDiscountableSpread.percentToAmount(10, null).signum());
    }

    @Test
    void amountAboveTheDiscountableNetIsRefused() {
        assertTrue(InwardDiscountableSpread.exceedsDiscountableNet(bd("4000.01"), bd("4000")));
        assertFalse(InwardDiscountableSpread.exceedsDiscountableNet(bd("4000"), bd("4000")));
        assertFalse(InwardDiscountableSpread.exceedsDiscountableNet(BigDecimal.ZERO, BigDecimal.ZERO));
        assertTrue(InwardDiscountableSpread.exceedsDiscountableNet(bd("1"), BigDecimal.ZERO));
        assertTrue(InwardDiscountableSpread.exceedsDiscountableNet(bd("1"), null));
    }
}
