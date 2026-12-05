/*
* Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.core.facade;

import com.divudi.core.entity.Patient;
import com.divudi.service.PatientMobileChangeGuard;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.Query;

/**
 *
 * @author buddhika
 */
@Stateless
public class PatientFacade extends AbstractFacade<Patient> {
    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        if(em == null){}return em;
    }

    public PatientFacade() {
        super(Patient.class);
    }

    // Mobile number guard for patients with loyalty points (#25848). Every save path of the entity passes here.
    @EJB
    private PatientMobileChangeGuard mobileChangeGuard;

    @Override
    public void edit(Patient entity) {
        PatientMobileChangeGuard.Pending pending = mobileChangeGuard.beforeSave(entity);
        super.edit(entity);
        mobileChangeGuard.afterSave(pending);
    }

    @Override
    public void editAndFlush(Patient entity) {
        PatientMobileChangeGuard.Pending pending = mobileChangeGuard.beforeSave(entity);
        super.editAndFlush(entity);
        mobileChangeGuard.afterSave(pending);
    }

    @Override
    public void editAndCommit(Patient entity) {
        PatientMobileChangeGuard.Pending pending = mobileChangeGuard.beforeSave(entity);
        super.editAndCommit(entity);
        mobileChangeGuard.afterSave(pending);
    }

    public List<Object[]> findPatientPairsByJpql(String jpql, Map<String, Object> parameters, int maxResults) {
        Query query = getEntityManager().createQuery(jpql);
        if (parameters != null) {
            for (Map.Entry<String, Object> entry : parameters.entrySet()) {
                query.setParameter(entry.getKey(), entry.getValue());
            }
        }
        query.setMaxResults(maxResults);
        return query.getResultList();
    }

}
