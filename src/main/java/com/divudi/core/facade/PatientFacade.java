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

    public static final String RETIRED_PATIENT_MESSAGE = "This patient was merged into another patient or is retired. Select the patient again.";
    public static final String PATIENT_CHECK_FAILED_MESSAGE = "The patient could not be checked. Try again.";

    /**
     * Reads the retired flag from the database, not from a session copy. A null
     * id is a new patient and is never retired. A query failure propagates, so
     * the caller decides how to fail (#26631).
     */
    public boolean isRetiredInDatabase(Long patientId) {
        if (patientId == null) {
            return false;
        }
        Map<String, Object> m = new java.util.HashMap<>();
        m.put("id", patientId);
        return findLongByJpqlStrict("select count(p) from Patient p where p.id=:id and p.retired=true", m) > 0;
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
