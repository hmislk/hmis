package com.divudi.bean.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

public class ReceiptBalanceAsAtTest {

    @Test
    public void addsLaterSettlementsToCurrentBalance() {
        assertEquals(800.0, BillController.balanceAsAt(500, 300), 0.0001);
    }

    @Test
    public void noLaterSettlementsKeepsCurrentBalance() {
        assertEquals(500.0, BillController.balanceAsAt(500, 0), 0.0001);
    }
}
