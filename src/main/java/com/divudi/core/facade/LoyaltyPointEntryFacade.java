package com.divudi.core.facade;

import com.divudi.core.entity.membership.LoyaltyPointEntry;
import java.util.List;
import java.util.Map;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.LockModeType;
import javax.persistence.PersistenceContext;
import javax.persistence.TypedQuery;

@Stateless
public class LoyaltyPointEntryFacade extends AbstractFacade<LoyaltyPointEntry> {

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public LoyaltyPointEntryFacade() {
        super(LoyaltyPointEntry.class);
    }

    /**
     * Locking read of ledger rows. A locking read sees the latest committed
     * rows, also in a transaction that already holds a snapshot. A query
     * failure propagates (it is not read as "no rows").
     */
    public List<LoyaltyPointEntry> findByJpqlWithLock(String jpql, Map<String, Object> parameters, LockModeType lockMode) {
        TypedQuery<LoyaltyPointEntry> q = getEntityManager().createQuery(jpql, LoyaltyPointEntry.class);
        for (Map.Entry<String, Object> e : parameters.entrySet()) {
            q.setParameter(e.getKey(), e.getValue());
        }
        q.setLockMode(lockMode);
        q.setHint("javax.persistence.cache.retrieveMode", "BYPASS");
        return q.getResultList();
    }
}
