package com.divudi.service.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillSession;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillSessionFacade;
import java.util.function.BiPredicate;
import javax.annotation.Resource;
import javax.ejb.EJB;
import javax.ejb.SessionContext;
import javax.ejb.Stateless;

/**
 * Runs the writes of a move of a channel booking in one transaction, under a row lock on
 * the old booking. The booking is read again under the lock and refused when it is already
 * moved or cancelled. The lock is held until the new rows commit (#27187).
 * Lock order is the same as the settle of a channel credit booking: the booking Bill first, then
 * the BillSession. The two orders must never differ, or the two actions can deadlock.
 */
@Stateless
public class ChannelMoveService {

    public static final String MOVED_MESSAGE = "This booking was changed or cancelled. Open it again.";

    @EJB
    private BillFacade billFacade;
    @EJB
    private BillSessionFacade billSessionFacade;
    @Resource
    private SessionContext sessionContext;

    /**
     * @param oldBillSessionId id of the saved booking that is moved
     * @param writes gets the locked booking Bill and the locked BillSession (read the paid state
     * from this Bill, never from a page copy); returns false when it refused (the transaction is
     * then rolled back, so no orphan row stays)
     * @return what writes returned
     * @throws ChannelMoveRefusedException when the booking is moved or cancelled already
     */
    public boolean moveOnce(Long oldBillSessionId, BiPredicate<Bill, BillSession> writes) {
        if (oldBillSessionId == null) {
            throw new ChannelMoveRefusedException(MOVED_MESSAGE);
        }
        // 1. The bill id is read with no lock and no entity, so the shared cache is not used.
        Long billId = billSessionFacade.findBillIdOfSession(oldBillSessionId);
        if (billId == null) {
            throw new ChannelMoveRefusedException(MOVED_MESSAGE);
        }
        // 2. Lock the Bill, then the BillSession (same order as the settle).
        Bill lockedBill = billFacade.findWithLock(billId);
        BillSession fresh = billSessionFacade.findWithLock(oldBillSessionId);
        // 3. The session must still belong to that bill; if not, another action changed it.
        if (lockedBill == null || fresh == null || fresh.getBill() == null
                || !billId.equals(fresh.getBill().getId())
                || lockedBill.isCancelled() || lockedBill.isRefunded()
                || fresh.isRecheduledSession() || fresh.getRescheduledToBillSession() != null) {
            throw new ChannelMoveRefusedException(MOVED_MESSAGE);
        }
        boolean done = writes.test(lockedBill, fresh);
        if (!done && sessionContext != null) {
            sessionContext.setRollbackOnly();
        }
        return done;
    }
}
