package com.divudi.core.facade;

import com.divudi.core.entity.lab.AnalyzerTestConsumption;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

@Stateless
public class AnalyzerTestConsumptionFacade extends AbstractFacade<AnalyzerTestConsumption> {

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public AnalyzerTestConsumptionFacade() {
        super(AnalyzerTestConsumption.class);
    }

}
