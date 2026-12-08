package com.divudi.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Rules for the discount given at the Interim Bill (#26526).
 */
class InterimBillDiscountTest {

    @Test
    void missingOrNegativeStoredAmountIsZero() {
        assertEquals(0.0, InterimBillDiscount.amountOrZero(null), 0.0);
        assertEquals(0.0, InterimBillDiscount.amountOrZero(-5.0), 0.0);
        assertEquals(0.0, InterimBillDiscount.amountOrZero(Double.NaN), 0.0);
    }

    @Test
    void storedAmountIsKept() {
        assertEquals(250.5, InterimBillDiscount.amountOrZero(250.5), 0.0);
    }

    @Test
    void discountEqualToChargesIsAllowed() {
        assertFalse(InterimBillDiscount.exceedsCharges(100, 50, 850, 1000));
    }

    @Test
    void discountAboveChargesIsRefused() {
        assertTrue(InterimBillDiscount.exceedsCharges(100, 50, 851, 1000));
    }

    @Test
    void roundingMarginIsAllowed() {
        assertFalse(InterimBillDiscount.exceedsCharges(0, 0, 1000.004, 1000));
    }

    @Test
    void amountIsStoredAtTwoDecimalsSoSaveAndSettleAgree() {
        assertEquals(1000.0, InterimBillDiscount.amountToStore(1000.004), 0.0);
        assertFalse(InterimBillDiscount.exceedsCharges(1000.0, 1000));
        assertTrue(InterimBillDiscount.exceedsCharges(1000.01, 1000));
        assertNull(InterimBillDiscount.amountToStore(0.004));
    }

    @Test
    void commentIsTrimmedAndEmptyBecomesNull() {
        assertEquals("approved by matron", InterimBillDiscount.cleanComment("  approved by matron "));
        assertNull(InterimBillDiscount.cleanComment("   "));
        assertNull(InterimBillDiscount.cleanComment(null));
    }

    @Test
    void longCommentIsCutToColumnLength() {
        String longText = "x".repeat(600);
        assertEquals(InterimBillDiscount.MAX_COMMENT_LENGTH, InterimBillDiscount.cleanComment(longText).length());
    }

    @Test
    void zeroAmountIsStoredAsNull() {
        assertNull(InterimBillDiscount.amountToStore(0));
        assertEquals(10.0, InterimBillDiscount.amountToStore(10), 0.0);
    }
}
