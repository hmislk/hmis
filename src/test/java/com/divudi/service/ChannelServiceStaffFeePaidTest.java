package com.divudi.service;

import com.divudi.core.entity.Bill;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** #26606: a cancel is refused when a doctor fee of the booking is paid. */
public class ChannelServiceStaffFeePaidTest {

    private static Bill bill(Long id) {
        Bill b = new Bill();
        b.setId(id);
        return b;
    }

    /** Test double: the fee count comes from a fixed value instead of the database. */
    private static class FixedCount extends ChannelService {
        private final long count;
        Set<Long> askedIds;

        FixedCount(long count) {
            this.count = count;
        }

        @Override
        long countPaidFees(Set<Long> billIds) {
            askedIds = billIds;
            return count;
        }
    }

    @Test
    public void collectsBookingPaidAndReferenceBillIds() {
        Bill b = bill(1L);
        b.setPaidBill(bill(2L));
        b.setReferenceBill(bill(3L));
        assertEquals(3, ChannelService.collectBookingBillIds(b).size());
    }

    @Test
    public void sameBillIsCountedOnce() {
        Bill b = bill(1L);
        b.setPaidBill(b);
        assertEquals(1, ChannelService.collectBookingBillIds(b).size());
    }

    @Test
    public void nullBillOrBillWithoutIdHasNoIds() {
        assertTrue(ChannelService.collectBookingBillIds(null).isEmpty());
        assertTrue(ChannelService.collectBookingBillIds(bill(null)).isEmpty());
    }

    @Test
    public void paidFeeIsReported() {
        FixedCount s = new FixedCount(1);
        assertTrue(s.isStaffFeePaid(bill(1L)));
        assertTrue(s.askedIds.contains(1L));
    }

    @Test
    public void unpaidFeeIsNotReported() {
        assertFalse(new FixedCount(0).isStaffFeePaid(bill(1L)));
    }

    @Test
    public void rescheduledBookingChecksBillsOfCurrentSession() {
        Bill original = bill(1L);
        com.divudi.core.entity.BillSession oldBs = new com.divudi.core.entity.BillSession();
        com.divudi.core.entity.BillSession newBs = new com.divudi.core.entity.BillSession();
        newBs.setBill(bill(9L));
        oldBs.setRescheduledToBillSession(newBs);
        original.setSingleBillSession(oldBs);
        FixedCount s = new FixedCount(1);
        assertTrue(s.isStaffFeePaidForCurrentBooking(original));
        assertTrue(s.askedIds.contains(1L));
        assertTrue(s.askedIds.contains(9L));
    }

    @Test
    public void noBillMeansNoQueryAndNotPaid() {
        FixedCount s = new FixedCount(5);
        assertFalse(s.isStaffFeePaid(null));
        assertNull(s.askedIds);
    }
}
