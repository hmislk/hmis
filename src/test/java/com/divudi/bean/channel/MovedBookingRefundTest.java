package com.divudi.bean.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.ServiceSession;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Refund from a page that was opened before the move, and the session name on the receipt (#27542).
 */
class MovedBookingRefundTest {

    private static ServiceSession session(String name) {
        ServiceSession s = new ServiceSession();
        s.setName(name);
        return s;
    }

    private static Bill bookingBill(String itemName, String sessionName) {
        BillItem item = new BillItem();
        item.setItem(session(itemName));
        Bill bill = new Bill();
        bill.setSingleBillItem(item);
        if (sessionName != null) {
            BillSession bs = new BillSession();
            bs.setServiceSession(session(sessionName));
            bill.setSingleBillSession(bs);
        }
        return bill;
    }

    private static String read(Path p) throws Exception {
        return new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
    }

    @Test
    void movedBookingIsNotRefundedFromTheOldSession() {
        BillSession flagged = new BillSession();
        flagged.setRecheduledSession(true);
        assertEquals(ChannelRescheduleRules.REFUND_MOVED_MESSAGE, ChannelRescheduleRules.refundError(flagged));
        BillSession linked = new BillSession();
        linked.setRescheduledToBillSession(new BillSession());
        assertEquals(ChannelRescheduleRules.REFUND_MOVED_MESSAGE, ChannelRescheduleRules.refundError(linked));
    }

    @Test
    void bookingInItsPresentSessionCanBeRefunded() {
        BillSession present = new BillSession();
        present.setRescheduledFromBillSession(new BillSession());
        assertNull(ChannelRescheduleRules.refundError(present));
    }

    @Test
    void eachRefundChecksTheStoredSessionBeforeItSaves() throws Exception {
        String source = read(Paths.get("src/main/java/com/divudi/bean/channel/ChannelBillController.java"));
        for (String method : new String[]{"refundCashFlowBill", "refundAgentBill", "refundCreditPaidBill"}) {
            int start = source.indexOf("public void " + method + "()");
            assertTrue(start > 0, method);
            String body = source.substring(start, source.indexOf("refund(getBillSession()", start));
            assertTrue(body.contains("if (movedSincePageOpened()) {"), method);
        }
        assertTrue(source.contains("refundError(getBillSessionFacade().findWithoutCache("));
    }

    @Test
    void movedBookingShowsTheNameOfTheNewSession() {
        assertEquals("Evening", bookingBill("Morning", "Evening").getChannelSessionName());
    }

    @Test
    void billWithoutSessionShowsTheNameOfTheItem() {
        assertEquals("Morning", bookingBill("Morning", null).getChannelSessionName());
        assertNull(new Bill().getChannelSessionName());
    }

    @Test
    void noReceiptPrintsTheSessionNameOfTheBillItem() throws Exception {
        List<Path> files;
        try (Stream<Path> all = Files.walk(Paths.get("src/main/webapp/resources"))) {
            files = all.filter(p -> p.toString().endsWith(".xhtml")).collect(Collectors.toList());
        }
        int found = 0;
        for (Path p : files) {
            String page = read(p);
            assertFalse(page.contains("value=\"#{cc.attrs.bill.singleBillItem.item.name}\""), p.toString());
            found += page.contains("#{cc.attrs.bill.channelSessionName}") ? 1 : 0;
        }
        assertEquals(17, found);
    }
}
