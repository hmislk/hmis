package com.divudi.service.channel;

import com.divudi.core.entity.BillSession;
import com.divudi.core.facade.BillSessionFacade;
import java.util.function.Predicate;
import javax.annotation.Resource;
import javax.ejb.EJB;
import javax.ejb.SessionContext;
import javax.ejb.Stateless;

/**
 * Runs the writes of a move of a channel booking in one transaction, under a row lock on
 * the old booking. The booking is read again under the lock and refused when it is already
 * moved or cancelled. The lock is held until the new rows commit (#27187).
 */
@Stateless
public class ChannelMoveService {

    public static final String MOVED_MESSAGE = "This booking was changed or cancelled. Open it again.";

    @EJB
    private BillSessionFacade billSessionFacade;
    @Resource
    private SessionContext sessionContext;

    /**
     * @param oldBillSessionId id of the saved booking that is moved
     * @param writes gets the locked, fresh booking; returns false when it refused (the
     * transaction is then rolled back, so no orphan row stays)
     * @return what writes returned
     * @throws ChannelMoveRefusedException when the booking is moved or cancelled already
     */
    public boolean moveOnce(Long oldBillSessionId, Predicate<BillSession> writes) {
        if (oldBillSessionId == null) {
            throw new ChannelMoveRefusedException(MOVED_MESSAGE);
        }
        BillSession fresh = billSessionFacade.findWithLock(oldBillSessionId);
        if (fresh == null || fresh.getBill() == null || fresh.getBill().isCancelled()
                || fresh.isRecheduledSession() || fresh.getRescheduledToBillSession() != null) {
            throw new ChannelMoveRefusedException(MOVED_MESSAGE);
        }
        boolean done = writes.test(fresh);
        if (!done && sessionContext != null) {
            sessionContext.setRollbackOnly();
        }
        return done;
    }
}
