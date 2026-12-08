package com.divudi.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.entity.BillSession;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;

// API cancel re-checks the booking at write time (staff reschedule race).
class ChannelServiceCancelRecheckTest {

    @Test
    void sameBillSessionComparesById() {
        BillSession a = new BillSession();
        BillSession b = new BillSession();
        a.setId(5L);
        b.setId(5L);
        assertTrue(ChannelService.sameBillSession(a, b));
        b.setId(6L);
        assertFalse(ChannelService.sameBillSession(a, b));
        assertTrue(ChannelService.sameBillSession(a, a));
        assertFalse(ChannelService.sameBillSession(a, null));
        assertFalse(ChannelService.sameBillSession(new BillSession(), new BillSession()));
    }

    @Test
    void cancelLocksAndRechecksBeforeTheFirstWrite() throws Exception {
        String src = new String(Files.readAllBytes(Paths.get("src/main/java/com/divudi/service/ChannelService.java")), StandardCharsets.UTF_8);
        int i = src.indexOf("public BillSession cancelBookingBill(Bill bill, OnlineBooking bookingDetails, BillSession currentBs) {");
        assertTrue(i > 0);
        int lock = src.indexOf("findWithLock(bill.getId())", i);
        int check = src.indexOf("throw new ChannelBookingChangedException", i);
        int firstWrite = src.indexOf("createCancelBill1(bill)", i);
        assertTrue(lock > 0 && check > lock && firstWrite > check, "lock and re-check must come before the first write");
    }
}
