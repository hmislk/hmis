package com.divudi.service.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillSessionFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import javax.persistence.EntityManager;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelMoveServiceTest {

    private final List<Long> locked = new ArrayList<>();
    private BillSession stored;
    private Bill storedBill;
    private Long billIdRead;
    private final List<String> order = new ArrayList<>();

    private ChannelMoveService service() throws Exception {
        BillSessionFacade facade = new BillSessionFacade() {
            @Override
            protected EntityManager getEntityManager() {
                return null;
            }

            @Override
            public Long findBillIdOfSession(Long id) {
                if (billIdRead != null) {
                    return billIdRead;
                }
                return stored == null || stored.getBill() == null ? null : stored.getBill().getId();
            }

            @Override
            public BillSession findWithLock(Object id) {
                locked.add((Long) id);
                order.add("session");
                return stored;
            }
        };
        BillFacade billFacade = new BillFacade() {
            @Override
            protected EntityManager getEntityManager() {
                return null;
            }

            @Override
            public Bill findWithLock(Object id) {
                order.add("bill");
                return storedBill != null ? storedBill : (stored == null ? null : stored.getBill());
            }
        };
        ChannelMoveService s = new ChannelMoveService();
        Field f = ChannelMoveService.class.getDeclaredField("billSessionFacade");
        f.setAccessible(true);
        f.set(s, facade);
        Field fb = ChannelMoveService.class.getDeclaredField("billFacade");
        fb.setAccessible(true);
        fb.set(s, billFacade);
        return s;
    }

    private static BillSession session(long id) {
        BillSession bs = new BillSession();
        bs.setId(id);
        Bill bill = new BilledBill();
        bill.setId(id + 1000);
        bs.setBill(bill);
        return bs;
    }

    @Test
    void writesRunOnTheLockedFreshBooking() throws Exception {
        stored = session(5L);
        List<BillSession> seen = new ArrayList<>();
        boolean done = service().moveOnce(5L, (lockedBill, fresh) -> {
            seen.add(fresh);
            return true;
        });
        assertTrue(done);
        assertEquals(1, locked.size());
        assertEquals(1, seen.size());
        assertSame(stored, seen.get(0));
    }

    @Test
    void billIsLockedBeforeTheSessionAndTheWritesGetTheLockedBill() throws Exception {
        stored = session(5L);
        storedBill = new BilledBill();
        storedBill.setId(stored.getBill().getId());
        List<Bill> seenBills = new ArrayList<>();
        assertTrue(service().moveOnce(5L, (lockedBill, fresh) -> {
            seenBills.add(lockedBill);
            return true;
        }));
        assertEquals(java.util.Arrays.asList("bill", "session"), order);
        assertSame(storedBill, seenBills.get(0));
    }

    @Test
    void sessionWhoseBillChangedIsRefused() throws Exception {
        stored = session(5L);
        storedBill = new BilledBill();
        storedBill.setId(stored.getBill().getId() + 1);
        // the unlocked read saw the other bill; the locked session now belongs to another bill
        billIdRead = storedBill.getId();
        int[] writes = {0};
        assertThrows(ChannelMoveRefusedException.class, () -> service().moveOnce(5L, (lockedBill, fresh) -> {
            writes[0]++;
            return true;
        }));
        assertEquals(0, writes[0]);
    }

    @Test
    void refundedBookingIsRefused() throws Exception {
        stored = session(5L);
        stored.getBill().setRefunded(true);
        assertThrows(ChannelMoveRefusedException.class, () -> service().moveOnce(5L, (lockedBill, fresh) -> true));
    }

    @Test
    void cancelledStateIsReadFromTheLockedBill() throws Exception {
        stored = session(5L);
        storedBill = new BilledBill();
        storedBill.setId(stored.getBill().getId());
        storedBill.setCancelled(true);
        assertThrows(ChannelMoveRefusedException.class, () -> service().moveOnce(5L, (lockedBill, fresh) -> true));
    }

    @Test
    void secondMoveOfSameBookingIsRefused() throws Exception {
        stored = session(5L);
        stored.setRecheduledSession(true);
        int[] writes = {0};
        assertThrows(ChannelMoveRefusedException.class, () -> service().moveOnce(5L, (lockedBill, fresh) -> {
            writes[0]++;
            return true;
        }));
        assertEquals(0, writes[0]);
    }

    @Test
    void moveOfBookingWithANewSessionAlreadySetIsRefused() throws Exception {
        stored = session(5L);
        stored.setRescheduledToBillSession(session(6L));
        assertThrows(ChannelMoveRefusedException.class, () -> service().moveOnce(5L, (lockedBill, fresh) -> true));
    }

    @Test
    void moveOfCancelledBookingIsRefused() throws Exception {
        stored = session(5L);
        stored.getBill().setCancelled(true);
        assertThrows(ChannelMoveRefusedException.class, () -> service().moveOnce(5L, (lockedBill, fresh) -> true));
    }

    @Test
    void moveOfMissingBookingIsRefused() throws Exception {
        stored = null;
        assertThrows(ChannelMoveRefusedException.class, () -> service().moveOnce(5L, (lockedBill, fresh) -> true));
        assertThrows(ChannelMoveRefusedException.class, () -> service().moveOnce(null, (lockedBill, fresh) -> true));
    }

    @Test
    void refusedWritesAreReported() throws Exception {
        stored = session(5L);
        assertFalse(service().moveOnce(5L, (lockedBill, fresh) -> false));
    }
}
