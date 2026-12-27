package com.divudi.core.facade;

import com.divudi.core.entity.lab.AnalyzerMessage;
import java.util.Date;
import java.util.List;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.TemporalType;

@Stateless
public class AnalyzerMessageFacade extends AbstractFacade<AnalyzerMessage> {

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public AnalyzerMessageFacade() {
        super(AnalyzerMessage.class);
    }

    /**
     * The id of the first message of the query. For a message that is a duplicate
     * itself, the id of its first message. In its own transaction, so a fault of
     * the query cannot mark the transaction of the caller for rollback.
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public Long findEarlierId(String jpql, java.util.Map<String, Object> parameters) {
        AnalyzerMessage e = findFirstByJpql(jpql, parameters, TemporalType.TIMESTAMP);
        if (e == null) {
            return null;
        }
        if (e.getStatus() == com.divudi.core.data.lab.AnalyzerMessageStatus.DUPLICATE && e.getDuplicateOf() != null) {
            return e.getDuplicateOf().getId();
        }
        return e.getId();
    }

    /**
     * Empties the text of one batch of old messages, in its own transaction.
     * The header, the hash and the status stay. A row without a received time
     * is never touched.
     *
     * @return the number of rows emptied; less than the limit when no more are due
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public int clearBodiesBefore(Date cutoff, int limit) {
        List<Long> ids = em.createQuery("select m.id from AnalyzerMessage m"
                + " where m.receivedAt < :cutoff and m.bodyClearedAt is null order by m.id", Long.class)
                .setParameter("cutoff", cutoff, TemporalType.TIMESTAMP)
                .setMaxResults(limit)
                .getResultList();
        if (ids.isEmpty()) {
            return 0;
        }
        em.createQuery("update AnalyzerMessage m set m.message = null, m.bodyClearedAt = :now where m.id in :ids")
                .setParameter("now", new Date(), TemporalType.TIMESTAMP)
                .setParameter("ids", ids)
                .executeUpdate();
        return ids.size();
    }
}
