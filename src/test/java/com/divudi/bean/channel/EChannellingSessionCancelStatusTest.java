package com.divudi.bean.channel;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.OnlineBooking;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;

// eChannelling: a session cancel keeps agent bookings ACTIVE; a reschedule moves the API view.
class EChannellingSessionCancelStatusTest {

    @Test
    void followRescheduleReturnsNewSession() {
        BillSession oldBs = new BillSession();
        BillSession newBs = new BillSession();
        oldBs.setRescheduledToBillSession(newBs);
        assertSame(newBs, BillSession.followReschedule(oldBs));
    }

    @Test
    void followRescheduleKeepsSessionWhenNotRescheduled() {
        BillSession bs = new BillSession();
        assertSame(bs, BillSession.followReschedule(bs));
        assertNull(BillSession.followReschedule(null));
    }

    @Test
    void followRescheduleStopsOnLoop() {
        BillSession a = new BillSession();
        BillSession b = new BillSession();
        a.setRescheduledToBillSession(b);
        b.setRescheduledToBillSession(a);
        BillSession result = BillSession.followReschedule(a);
        assertTrue(result == a || result == b);
    }

    @Test
    void reopenOnlyUndoesCancelOfBookingWithOpenBill() {
        OnlineBooking booking = new OnlineBooking();
        Bill bill = new Bill();
        assertFalse(BookingControllerViewScope.shouldReopenOnlineBooking(booking, bill));
        booking.setCanceled(true);
        assertTrue(BookingControllerViewScope.shouldReopenOnlineBooking(booking, bill));
        bill.setCancelled(true);
        assertFalse(BookingControllerViewScope.shouldReopenOnlineBooking(booking, bill));
    }

    @Test
    void sessionCancelDoesNotCancelOnlineBookings() throws Exception {
        String src = new String(Files.readAllBytes(
                Paths.get("src/main/java/com/divudi/bean/channel/BookingControllerViewScope.java")), StandardCharsets.UTF_8);
        int start = src.indexOf("public void cancelSession()");
        int end = src.indexOf("\n    }", start);
        assertTrue(start >= 0);
        assertFalse(src.substring(start, end).contains("cancelAllOnlineBookings"));
    }

    @Test
    void originOfRescheduleReturnsFirstSession() {
        BillSession first = new BillSession();
        BillSession second = new BillSession();
        second.setRescheduledFromBillSession(first);
        assertSame(first, BillSession.originOfReschedule(second));
        assertSame(first, BillSession.originOfReschedule(first));
    }

    @Test
    void onlineOriginBillFoundFromRescheduledSession() {
        Bill completed = new Bill();
        completed.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT);
        BillSession first = new BillSession();
        first.setBill(completed);
        BillSession second = new BillSession();
        second.setBill(new Bill());
        second.setRescheduledFromBillSession(first);
        assertSame(completed, BillSession.onlineOriginBill(second));
    }

    @Test
    void onlineOriginBillIsNullForWalkInBooking() {
        BillSession walkIn = new BillSession();
        Bill bill = new Bill();
        bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
        walkIn.setBill(bill);
        assertNull(BillSession.onlineOriginBill(walkIn));
    }

    @Test
    void agentCancelFollowsRescheduleToCurrentSession() throws Exception {
        String svc = new String(Files.readAllBytes(
                Paths.get("src/main/java/com/divudi/service/ChannelService.java")), StandardCharsets.UTF_8);
        int start = svc.indexOf("public BillSession cancelBookingBill(");
        int end = svc.indexOf("\n    }", start);
        assertTrue(svc.substring(start, end).contains("BillSession.followReschedule("));
        String api = new String(Files.readAllBytes(
                Paths.get("src/main/java/com/divudi/ws/channel/ChannelApi.java")), StandardCharsets.UTF_8);
        int a = api.indexOf("channelService.cancelBookingBill(");
        assertTrue(api.lastIndexOf("BillSession.followReschedule(completedSaveBill", a) > 0);
    }

    @Test
    void paidFeeCheckRunsOnCurrentBookingBeforeCancel() throws Exception {
        String api = new String(Files.readAllBytes(
                Paths.get("src/main/java/com/divudi/ws/channel/ChannelApi.java")), StandardCharsets.UTF_8);
        int check = api.indexOf("channelService.isStaffFeePaidForCurrentBooking(");
        int cancel = api.indexOf("channelService.cancelBookingBill(");
        assertTrue(check > 0 && check < cancel);
    }
    @Test
    void currentOfBookingStartsFromPaidBillAndFollowsReschedule() {
        Bill pending = new Bill();
        Bill paid = new Bill();
        pending.setPaidBill(paid);
        BillSession pendingBs = new BillSession();
        BillSession paidBs = new BillSession();
        BillSession movedBs = new BillSession();
        pending.setSingleBillSession(pendingBs);
        paid.setSingleBillSession(paidBs);
        paidBs.setRescheduledToBillSession(movedBs);
        assertSame(movedBs, BillSession.currentOfBooking(pending));
        assertSame(movedBs, BillSession.currentOfBooking(paid));
        assertNull(BillSession.currentOfBooking(null));
    }

    @Test
    void currentOfBookingWithoutPaidBillUsesOwnSession() {
        Bill pending = new Bill();
        BillSession pendingBs = new BillSession();
        pending.setSingleBillSession(pendingBs);
        assertSame(pendingBs, BillSession.currentOfBooking(pending));
    }

    @Test
    void apiCancelsTheValidatedSession() throws Exception {
        String api = new String(Files.readAllBytes(
                Paths.get("src/main/java/com/divudi/ws/channel/ChannelApi.java")), StandardCharsets.UTF_8);
        assertTrue(api.contains("channelService.cancelBookingBill(completedSaveBill, bookingData, currentBillSession)"));
    }
}
