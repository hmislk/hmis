package com.divudi.bean.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ReceiptAmountCheckTest {

    @Test
    public void receiptAmountCheck_zero() {
        assertFalse(BillController.isPositiveReceiptAmount(0));
    }

    @Test
    public void receiptAmountCheck_smallPositive() {
        assertTrue(BillController.isPositiveReceiptAmount(0.01));
    }

    @Test
    public void receiptAmountCheck_lessThanZero() {
        assertFalse(BillController.isPositiveReceiptAmount(-5));
    }

    @Test
    public void receiptAmountCheck_normal() {
        assertTrue(BillController.isPositiveReceiptAmount(100));
    }
}
