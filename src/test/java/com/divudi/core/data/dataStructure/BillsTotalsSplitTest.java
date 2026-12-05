package com.divudi.core.data.dataStructure;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class BillsTotalsSplitTest {

    @Test
    public void splitRows_showInMethodColumnsAndTotals() {
        BillsTotals totals = new BillsTotals();
        totals.setCash(-3500.0);
        Bill bill = new Bill();
        bill.setId(7L);
        totals.addSplit(7L, PaymentMethod.Cash, -2000.0);
        totals.addSplit(7L, PaymentMethod.Card, -1500.0);
        assertEquals(-2000.0, totals.splitValue(bill, "Cash"), 0.0001);
        assertEquals(-1500.0, totals.splitValue(bill, "Card"), 0.0001);
        assertEquals(0.0, totals.splitValue(bill, "Slip"), 0.0001);
        assertEquals(-5500.0, totals.getCash(), 0.0001);
        assertEquals(-1500.0, totals.getCard(), 0.0001);
    }

    @Test
    public void methodWithoutColumn_isIgnored() {
        BillsTotals totals = new BillsTotals();
        totals.addSplit(7L, PaymentMethod.ewallet, 100.0);
        assertEquals(0.0, totals.getCash(), 0.0001);
        assertNull(BillsTotals.columnOf(PaymentMethod.ewallet));
    }

    @Test
    public void singleMethodBill_hasNoSplit() {
        BillsTotals totals = new BillsTotals();
        Bill bill = new Bill();
        bill.setId(9L);
        assertEquals(0.0, totals.splitValue(bill, "Cash"), 0.0001);
        assertEquals(0.0, totals.splitValue(new Bill(), "Cash"), 0.0001);
    }

    @Test
    public void creditAndAgentShareTheCreditColumn() {
        assertEquals("Credit", BillsTotals.columnOf(PaymentMethod.Credit));
        assertEquals("Credit", BillsTotals.columnOf(PaymentMethod.Agent));
    }
}
