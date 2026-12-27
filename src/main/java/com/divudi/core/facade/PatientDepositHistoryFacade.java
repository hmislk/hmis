/*
* Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.core.facade;

import com.divudi.core.entity.PatientDepositHistory;
import java.util.List;
import java.util.Map;
import javax.ejb.Stateless;
import javax.persistence.LockModeType;
import javax.persistence.TypedQuery;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

/**
 *
 * @author Buddhika
 */
@Stateless
public class PatientDepositHistoryFacade extends AbstractFacade<PatientDepositHistory> {
    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        if(em == null){}return em;
    }

    public PatientDepositHistoryFacade() {
        super(PatientDepositHistory.class);
    }

    /** Locking read of history rows. A query failure propagates (it is not read as "no rows"). */
    public List<PatientDepositHistory> findByJpqlWithLock(String jpql, Map<String, Object> parameters, LockModeType lockMode) {
        TypedQuery<PatientDepositHistory> q = getEntityManager().createQuery(jpql, PatientDepositHistory.class);
        for (Map.Entry<String, Object> e : parameters.entrySet()) {
            q.setParameter(e.getKey(), e.getValue());
        }
        q.setLockMode(lockMode);
        q.setHint("javax.persistence.cache.retrieveMode", "BYPASS");
        return q.getResultList();
    }

}
