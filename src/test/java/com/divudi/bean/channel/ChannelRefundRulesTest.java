package com.divudi.bean.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.OnlineBooking;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ChannelRefundRulesTest {

    private static BillFee fee(Double changed) {
        BillFee bf = new BillFee();
        bf.setTmpChangedValue(changed);
        return bf;
    }

    @Test
    public void ownFees_whenNoOnlineBooking() {
        Bill bill = new Bill();
        List<BillFee> own = new ArrayList<>();
        own.add(fee(100.0));
        assertSame(own, ChannelRefundRules.refundFees(bill, own));
    }

    @Test
    public void referenceBillFees_whenOnlineBooking() {
        Bill reference = new Bill();
        List<BillFee> referenceFees = new ArrayList<>();
        referenceFees.add(fee(2500.0));
        reference.setBillFees(referenceFees);
        reference.setOnlineBooking(new OnlineBooking());
        Bill bill = new Bill();
        bill.setReferenceBill(reference);
        bill.setBillFees(new ArrayList<>());
        assertSame(referenceFees, ChannelRefundRules.refundFees(bill, bill.getBillFees()));
        assertEquals(2500.0, ChannelRefundRules.refundTotal(ChannelRefundRules.refundFees(bill, bill.getBillFees())), 0.0001);
    }

    @Test
    public void referenceBillWithoutOnlineBooking_keepsOwnFees() {
        Bill bill = new Bill();
        bill.setReferenceBill(new Bill());
        List<BillFee> own = new ArrayList<>();
        assertSame(own, ChannelRefundRules.refundFees(bill, own));
    }

    @Test
    public void total_skipsEmptyValues() {
        List<BillFee> fees = new ArrayList<>();
        fees.add(fee(null));
        fees.add(fee(1000.0));
        fees.add(fee(1500.5));
        assertEquals(2500.5, ChannelRefundRules.refundTotal(fees), 0.0001);
        assertEquals(0.0, ChannelRefundRules.refundTotal(null), 0.0001);
    }

    @Test
    public void creditGivenBack_lowersByTheAmount() {
        assertEquals(3500.0, ChannelRefundRules.creditAfterGiveBack(7000.0, 3500.0), 0.0001);
        assertEquals(3500.0, ChannelRefundRules.creditAfterGiveBack(7000.0, -3500.0), 0.0001);
    }
}
