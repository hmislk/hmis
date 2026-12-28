package com.divudi.core.facade;

import com.divudi.core.entity.lab.LabControlTarget;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

/**
 *
 * @author Dr M H B Ariyaratne, buddhika.ari@gmail.com
 */
@Stateless
public class LabControlTargetFacade extends AbstractFacade<LabControlTarget> {

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public LabControlTargetFacade() {
        super(LabControlTarget.class);
    }

}
