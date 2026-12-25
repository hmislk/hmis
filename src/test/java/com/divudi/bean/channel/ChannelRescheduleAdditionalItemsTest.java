package com.divudi.bean.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.ServiceSession;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChannelRescheduleAdditionalItemsTest {

    private BillFee fee(Bill bill, BillItem item, double value) {
        BillFee f = new BillFee();
        f.setBill(bill);
        f.setBillItem(item);
        f.setFeeValue(value);
        item.getBillFees().add(f);
        bill.getBillFees().add(f);
        return f;
    }

    @Test
    void additionalItemsMoveWithFeesAndSessionItemIsSkipped() {
        Bill old = new BilledBill();
        old.setBillFees(new ArrayList<>());
        BillItem session = new BillItem();
        session.setItem(new ServiceSession());
        session.setBillFees(new ArrayList<>());
        BillItem extra = new BillItem();
        extra.setItem(new Item());
        extra.setBillFees(new ArrayList<>());
        fee(old, session, 100);
        fee(old, extra, 20);
        fee(old, extra, 5);

        Bill nb = new BilledBill();
        nb.setBillItems(new ArrayList<>());
        List<BillItem> created = new ArrayList<>();
        List<BillFee> createdFees = new ArrayList<>();
        List<BillFee> result = ChannelRescheduleRules.copyAdditionalItems(old, nb, null, new Date(),
                created::add, createdFees::add, bi -> { });

        assertEquals(1, created.size());
        assertEquals(2, result.size());
        assertEquals(2, createdFees.size());
        assertEquals(1, nb.getBillItems().size());
        assertSame(nb, created.get(0).getBill());
        assertNotSame(extra, created.get(0));
        assertEquals(25.0, result.get(0).getFeeValue() + result.get(1).getFeeValue(), 0.001);
        assertEquals(2, created.get(0).getBillFees().size());
        assertTrue(old.getBillFees().stream().noneMatch(createdFees::contains));
    }

    @Test
    void noAdditionalItemsCopiesNothing() {
        Bill old = new BilledBill();
        old.setBillFees(new ArrayList<>());
        BillItem session = new BillItem();
        session.setItem(new ServiceSession());
        session.setBillFees(new ArrayList<>());
        fee(old, session, 100);
        Bill nb = new BilledBill();
        nb.setBillItems(new ArrayList<>());
        assertTrue(ChannelRescheduleRules.copyAdditionalItems(old, nb, null, new Date(), bi -> fail(), bf -> fail(), bi -> fail()).isEmpty());
        assertTrue(nb.getBillItems().isEmpty());
    }

    @Test
    void additionalItemWithoutFeeIsStillCopied() {
        Bill old = new BilledBill();
        old.setBillFees(new ArrayList<>());
        old.setBillItems(new ArrayList<>());
        BillItem session = new BillItem();
        session.setItem(new ServiceSession());
        BillItem noFee = new BillItem();
        noFee.setItem(new Item());
        noFee.setBillFees(new ArrayList<>());
        old.getBillItems().add(session);
        old.getBillItems().add(noFee);
        Bill nb = new BilledBill();
        nb.setBillItems(new ArrayList<>());
        List<BillItem> created = new ArrayList<>();
        List<BillFee> result = ChannelRescheduleRules.copyAdditionalItems(old, nb, null, new Date(),
                created::add, bf -> fail(), bi -> { });
        assertTrue(result.isEmpty());
        assertEquals(1, created.size());
        assertEquals(1, nb.getBillItems().size());
        assertSame(nb, created.get(0).getBill());
    }
}
