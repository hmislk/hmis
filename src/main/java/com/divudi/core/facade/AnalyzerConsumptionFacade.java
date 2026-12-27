package com.divudi.core.facade;

import com.divudi.core.entity.lab.AnalyzerConsumption;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

/**
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
@Stateless
public class AnalyzerConsumptionFacade extends AbstractFacade<AnalyzerConsumption> {

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public AnalyzerConsumptionFacade() {
        super(AnalyzerConsumption.class);
    }

}
