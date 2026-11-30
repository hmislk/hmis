package com.divudi.core.facade;

import com.divudi.core.entity.ApplicationError;
import java.util.Date;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.TemporalType;

@Stateless
public class ApplicationErrorFacade extends AbstractFacade<ApplicationError> {

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public ApplicationErrorFacade() {
        super(ApplicationError.class);
    }

    /** Atomic repeat count: one UPDATE, so concurrent repeats do not lose increments. */
    public int incrementOccurrence(Long id, Date now) {
        return em.createQuery("update ApplicationError e set e.occurrenceCount = e.occurrenceCount + 1, e.lastOccurredAt = :now where e.id = :id")
                .setParameter("now", now, TemporalType.TIMESTAMP)
                .setParameter("id", id)
                .executeUpdate();
    }

    /** Retention is 12 months since the last occurrence (lastOccurredAt), not since the first (errorTime). Bulk delete of ApplicationError rows only; returns the number deleted. */
    public int deleteErrorsBefore(Date before) {
        return em.createQuery("delete from ApplicationError e where e.lastOccurredAt < :before")
                .setParameter("before", before, TemporalType.TIMESTAMP)
                .executeUpdate();
    }
}
