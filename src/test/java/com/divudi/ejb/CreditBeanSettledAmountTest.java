package com.divudi.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

class CreditBeanSettledAmountTest {

    @Test
    void combinesItemAndReceiptSums() {
        assertEquals(150.0, CreditBean.combineSettledAmounts(100.0, 50.0), 0.001);
    }

    @Test
    void receiptOnlyAndItemOnly() {
        assertEquals(50.0, CreditBean.combineSettledAmounts(0.0, 50.0), 0.001);
        assertEquals(100.0, CreditBean.combineSettledAmounts(100.0, 0.0), 0.001);
    }
}
