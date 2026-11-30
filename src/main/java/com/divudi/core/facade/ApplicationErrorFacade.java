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

    /** Bulk delete of ApplicationError rows only; returns the number deleted. */
    public int deleteErrorsBefore(Date before) {
        return em.createQuery("delete from ApplicationError e where e.errorTime < :before")
                .setParameter("before", before, TemporalType.TIMESTAMP)
                .executeUpdate();
    }
}
