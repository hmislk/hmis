/*
* Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.core.facade;

import com.divudi.core.entity.PatientDeposit;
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
public class PatientDepositFacade extends AbstractFacade<PatientDeposit> {
    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        if(em == null){}return em;
    }

    public PatientDepositFacade() {
        super(PatientDeposit.class);
    }

    /**
     * Locking read of deposit rows. A locking read sees the latest committed
     * rows. A query failure propagates (it is not read as "no rows").
     */
    public List<PatientDeposit> findByJpqlWithLock(String jpql, Map<String, Object> parameters, LockModeType lockMode) {
        TypedQuery<PatientDeposit> q = getEntityManager().createQuery(jpql, PatientDeposit.class);
        for (Map.Entry<String, Object> e : parameters.entrySet()) {
            q.setParameter(e.getKey(), e.getValue());
        }
        q.setLockMode(lockMode);
        q.setHint("javax.persistence.cache.retrieveMode", "BYPASS");
        return q.getResultList();
    }

}
