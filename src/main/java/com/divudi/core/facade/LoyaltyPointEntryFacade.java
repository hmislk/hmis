package com.divudi.core.facade;

import com.divudi.core.entity.membership.LoyaltyPointEntry;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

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
}
