package com.divudi.core.facade;

import com.divudi.core.entity.ApplicationError;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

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
}
