package com.divudi.service;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillSession;
import com.divudi.core.facade.BillFacade;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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
        BillSession oldBs = new BillSession();
        BillSession newBs = new BillSession();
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

    // ---- isDoctorPaidForCancel (#27163) ----

    private final Map<Object, Bill> savedBills = new HashMap<>();
    private final Map<Object, BillSession> savedSessions = new HashMap<>();

    private FixedCount withSavedRecords(long count) {
        FixedCount s = new FixedCount(count);
        s.setBillFacade(new BillFacade() {
            @Override
            public List<?> findLightsByJpqlStrict(String jpql, Map<String, Object> parameters) {
                Object id = parameters.get("id");
                if (jpql.contains("from BillSession s")) {
                    BillSession bs = savedSessions.get(id);
                    return bs == null ? Collections.emptyList() : Collections.singletonList(new Object[]{
                        id(bs.getBill()), bs.getPaidBillSession() == null ? null : id(bs.getPaidBillSession().getBill()),
                        id(bs.getRescheduledToBillSession()), id(bs.getRescheduledFromBillSession())});
                }
                Bill b = savedBills.get(id);
                return b == null ? Collections.emptyList()
                        : Collections.singletonList(new Object[]{id(b.getPaidBill()), id(b.getReferenceBill())});
            }

            @Override
            public Bill findWithoutCache(Object id) {
                throw new AssertionError("the check loads no bill");
            }
        });
        return s;
    }

    private static Long id(Bill b) {
        return b == null ? null : b.getId();
    }

    private static Long id(BillSession bs) {
        return bs == null ? null : bs.getId();
    }

    private static BillSession session(Long id, Bill b) {
        BillSession bs = new BillSession();
        bs.setId(id);
        bs.setBill(b);
        b.setSingleBillSession(bs);
        return bs;
    }

    private static Set<Long> ids(Long... ids) {
        return new HashSet<>(Arrays.asList(ids));
    }

    @Test
    public void cancel_usesTheSavedPaidBill_notThePageCopy() {
        BillSession onPage = session(11L, bill(1L));
        Bill saved = bill(1L);
        saved.setPaidBill(bill(2L));
        savedBills.put(1L, saved);
        savedSessions.put(11L, session(11L, saved));
        FixedCount s = withSavedRecords(1);
        assertTrue(s.isDoctorPaidForCancel(onPage));
        assertEquals(ids(1L, 2L), s.askedIds);
    }

    @Test
    public void cancel_twoSessionsOnOneBill_checksTheBookingAndItsPaidBill() {
        Bill booking = bill(1L);
        booking.setPaidBill(bill(2L));
        BillSession oldBs = session(11L, booking);
        BillSession newBs = session(12L, booking);
        booking.setSingleBillSession(oldBs);
        oldBs.setRescheduledToBillSession(newBs);
        newBs.setRescheduledFromBillSession(oldBs);
        savedBills.put(1L, booking);
        savedSessions.put(11L, oldBs);
        savedSessions.put(12L, newBs);
        FixedCount s = withSavedRecords(0);
        assertFalse(s.isDoctorPaidForCancel(newBs));
        assertEquals(ids(1L, 2L), s.askedIds);
        s.isDoctorPaidForCancel(oldBs);
        assertEquals(ids(1L, 2L), s.askedIds);
    }

    @Test
    public void cancel_movedToANewBill_checksEveryBillOfTheBooking() {
        Bill first = bill(1L);
        first.setPaidBill(first);
        Bill second = bill(3L);
        second.setPaidBill(second);
        Bill third = bill(5L);
        third.setPaidBill(third);
        BillSession a = session(11L, first);
        BillSession b = session(12L, second);
        BillSession c = session(13L, third);
        a.setPaidBillSession(a);
        b.setPaidBillSession(a);
        c.setPaidBillSession(a);
        a.setRescheduledToBillSession(b);
        b.setRescheduledFromBillSession(a);
        b.setRescheduledToBillSession(c);
        c.setRescheduledFromBillSession(b);
        savedBills.put(1L, first);
        savedBills.put(3L, second);
        savedBills.put(5L, third);
        savedSessions.put(11L, a);
        savedSessions.put(12L, b);
        savedSessions.put(13L, c);
        FixedCount s = withSavedRecords(1);
        assertTrue(s.isDoctorPaidForCancel(c));
        assertEquals(ids(1L, 3L, 5L), s.askedIds);
    }

    @Test
    public void cancel_paidBillSessionWithoutARescheduleLink_isChecked() {
        Bill booking = bill(1L);
        BillSession bs = session(11L, booking);
        bs.setPaidBillSession(session(12L, bill(2L)));
        savedBills.put(1L, booking);
        savedSessions.put(11L, bs);
        FixedCount s = withSavedRecords(1);
        assertTrue(s.isDoctorPaidForCancel(bs));
        assertEquals(ids(1L, 2L), s.askedIds);
    }

    @Test
    public void cancel_noSession_noQuery() {
        FixedCount s = withSavedRecords(1);
        assertFalse(s.isDoctorPaidForCancel(null));
        assertFalse(s.isDoctorPaidForCancel(new BillSession()));
        assertNull(s.askedIds);
    }
}
