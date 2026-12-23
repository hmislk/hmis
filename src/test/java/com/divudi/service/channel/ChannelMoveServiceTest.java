package com.divudi.service.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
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

    private ChannelMoveService service() throws Exception {
        BillSessionFacade facade = new BillSessionFacade() {
            @Override
            protected EntityManager getEntityManager() {
                return null;
            }

            @Override
            public BillSession findWithLock(Object id) {
                locked.add((Long) id);
                return stored;
            }
        };
        ChannelMoveService s = new ChannelMoveService();
        Field f = ChannelMoveService.class.getDeclaredField("billSessionFacade");
        f.setAccessible(true);
        f.set(s, facade);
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
        boolean done = service().moveOnce(5L, fresh -> {
            seen.add(fresh);
            return true;
        });
        assertTrue(done);
        assertEquals(1, locked.size());
        assertEquals(1, seen.size());
        assertSame(stored, seen.get(0));
    }

    @Test
    void secondMoveOfSameBookingIsRefused() throws Exception {
        stored = session(5L);
        stored.setRecheduledSession(true);
        int[] writes = {0};
        assertThrows(ChannelMoveRefusedException.class, () -> service().moveOnce(5L, fresh -> {
            writes[0]++;
            return true;
        }));
        assertEquals(0, writes[0]);
    }

    @Test
    void moveOfBookingWithANewSessionAlreadySetIsRefused() throws Exception {
        stored = session(5L);
        stored.setRescheduledToBillSession(session(6L));
        assertThrows(ChannelMoveRefusedException.class, () -> service().moveOnce(5L, fresh -> true));
    }

    @Test
    void moveOfCancelledBookingIsRefused() throws Exception {
        stored = session(5L);
        stored.getBill().setCancelled(true);
        assertThrows(ChannelMoveRefusedException.class, () -> service().moveOnce(5L, fresh -> true));
    }

    @Test
    void moveOfMissingBookingIsRefused() throws Exception {
        stored = null;
        assertThrows(ChannelMoveRefusedException.class, () -> service().moveOnce(5L, fresh -> true));
        assertThrows(ChannelMoveRefusedException.class, () -> service().moveOnce(null, fresh -> true));
    }

    @Test
    void refusedWritesAreReported() throws Exception {
        stored = session(5L);
        assertFalse(service().moveOnce(5L, fresh -> false));
    }
}
