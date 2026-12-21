/*
* Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.core.facade;

import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.channel.SessionInstance;
import java.util.HashMap;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.TemporalType;

/**
 *
 * @author Buddhika
 */
@Stateless
public class BillSessionFacade extends AbstractFacade<BillSession> {
    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        if(em == null){}return em;
    }

    public BillSessionFacade() {
        super(BillSession.class);
    }

    /**
     * Sets the session time of the active (not retired, cancelled or refunded) bookings of a session
     * instance to the session time of that instance. One statement changes only the time column, so other
     * columns written by another user in the meantime are not touched. Throws a RuntimeException on failure.
     *
     * @return the number of bookings updated
     */
    public int updateSessionTimeOfActiveBookings(SessionInstance si) {
        if (si == null || si.getId() == null || si.getSessionTime() == null) {
            return 0;
        }
        String jpql = "update BillSession bs set bs.sessionTime=:t"
                + " where bs.sessionInstance.id=:siId"
                + " and bs.retired=false"
                + " and bs.bill in (select b from BilledBill b where b.cancelled=false and b.refunded=false)";
        HashMap<String, Object> params = new HashMap<>();
        params.put("t", si.getSessionTime());
        params.put("siId", si.getId());
        return updateByJpql(jpql, params, TemporalType.TIME);
    }

}
