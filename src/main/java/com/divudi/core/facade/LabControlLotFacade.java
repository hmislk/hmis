package com.divudi.core.facade;

import com.divudi.core.entity.lab.LabControlLot;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

/**
 *
 * @author Dr M H B Ariyaratne, buddhika.ari@gmail.com
 */
@Stateless
public class LabControlLotFacade extends AbstractFacade<LabControlLot> {

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public LabControlLotFacade() {
        super(LabControlLot.class);
    }

}
