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

    @Test
    public void laterCompanySettlementIsAddedBack() {
        assertEquals(1000.0, BillController.balanceAsAt(500, 300, 200), 0.0001);
    }

    @Test
    public void laterCompanyCancellationLowersTheBalanceAgain() {
        // a later company settlement of 200 and its cancellation of -200 net to 0
        assertEquals(800.0, BillController.balanceAsAt(500, 300, 200 + -200), 0.0001);
        // a later cancellation of an earlier company payment is negative
        assertEquals(700.0, BillController.balanceAsAt(500, 300, -100), 0.0001);
    }

    @Test
    public void noLaterCompanyRowsKeepsThePatientOnlyFigure() {
        assertEquals(BillController.balanceAsAt(500, 300), BillController.balanceAsAt(500, 300, 0), 0.0001);
    }

    @Test
    public void companyCutoffUsesTheItemSaveTimeNotTheBillId() {
        String q = BillController.LATER_COMPANY_ITEMS_JPQL;
        org.junit.jupiter.api.Assertions.assertTrue(q.contains("b.createdAt > :at"));
        org.junit.jupiter.api.Assertions.assertTrue(q.contains("b.bill.createdAt > :at"));
        org.junit.jupiter.api.Assertions.assertFalse(q.contains("bill.id"));
    }
}
