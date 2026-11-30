package com.divudi.core.facade;

import com.divudi.core.data.ApplicationErrorStatus;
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
        int n = em.createQuery("update ApplicationError e set e.occurrenceCount = e.occurrenceCount + 1 where e.id = :id")
                .setParameter("id", id)
                .executeUpdate();
        // lastOccurredAt only moves forward, so a late repeat cannot set it back
        em.createQuery("update ApplicationError e set e.lastOccurredAt = :now where e.id = :id and (e.lastOccurredAt is null or e.lastOccurredAt < :now)")
                .setParameter("now", now, TemporalType.TIMESTAMP)
                .setParameter("id", id)
                .executeUpdate();
        return n;
    }

    /** Writes only the status column; other columns (report, count) are untouched. */
    public int updateStatus(Long id, ApplicationErrorStatus status) {
        return em.createQuery("update ApplicationError e set e.status = :s where e.id = :id")
                .setParameter("s", status)
                .setParameter("id", id)
                .executeUpdate();
    }

    /** Reads the record again from the database (after a bulk update the cached copy is stale). */
    public ApplicationError findFresh(Long id) {
        ApplicationError e = em.find(ApplicationError.class, id);
        if (e != null) {
            em.refresh(e);
        }
        return e;
    }

    /** Marks the error as reported once; returns 0 when it was already reported or does not exist. */
    public int markReported(String referenceNo, String note, Date reportedAt) {
        return em.createQuery("update ApplicationError e set e.reportedByUser = true, e.userNote = :n, e.reportedAt = :t where e.referenceNo = :r and e.reportedByUser = false")
                .setParameter("n", note)
                .setParameter("t", reportedAt, TemporalType.TIMESTAMP)
                .setParameter("r", referenceNo)
                .executeUpdate();
    }

    /** Retention is 12 months since the last occurrence (lastOccurredAt), not since the first (errorTime). Bulk delete of ApplicationError rows only; returns the number deleted. */
    public int deleteErrorsBefore(Date before) {
        return em.createQuery("delete from ApplicationError e where e.lastOccurredAt < :before")
                .setParameter("before", before, TemporalType.TIMESTAMP)
                .executeUpdate();
    }
}
