package com.divudi.core.facade;

import com.divudi.core.entity.lab.InvestigationConsumption;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

/**
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
@Stateless
public class InvestigationConsumptionFacade extends AbstractFacade<InvestigationConsumption> {

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public InvestigationConsumptionFacade() {
        super(InvestigationConsumption.class);
    }

}
