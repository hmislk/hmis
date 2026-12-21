package com.divudi.core.facade;

import com.divudi.core.entity.membership.LoyaltyRate;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

@Stateless
public class LoyaltyRateFacade extends AbstractFacade<LoyaltyRate> {

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public LoyaltyRateFacade() {
        super(LoyaltyRate.class);
    }
}
