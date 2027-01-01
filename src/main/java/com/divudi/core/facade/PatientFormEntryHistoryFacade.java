package com.divudi.core.facade;

import com.divudi.core.entity.inward.PatientFormEntryHistory;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

@Stateless
public class PatientFormEntryHistoryFacade extends AbstractFacade<PatientFormEntryHistory> {

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public PatientFormEntryHistoryFacade() {
        super(PatientFormEntryHistory.class);
    }
}
