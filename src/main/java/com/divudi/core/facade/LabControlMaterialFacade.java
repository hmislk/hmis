package com.divudi.core.facade;

import com.divudi.core.entity.lab.LabControlMaterial;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.LockModeType;
import javax.persistence.PersistenceContext;

/**
 *
 * @author Dr M H B Ariyaratne, buddhika.ari@gmail.com
 */
@Stateless
public class LabControlMaterialFacade extends AbstractFacade<LabControlMaterial> {

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public LabControlMaterialFacade() {
        super(LabControlMaterial.class);
    }

    /**
     * Locks the first material row until the transaction ends. A material is
     * retired and never deleted, so it is always the same row.
     */
    public void lockFirst() {
        em.createQuery("select m from LabControlMaterial m order by m.id", LabControlMaterial.class)
                .setMaxResults(1)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList();
    }

}
