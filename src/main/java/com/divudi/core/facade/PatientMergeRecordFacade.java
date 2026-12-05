package com.divudi.core.facade;

import com.divudi.core.entity.PatientMergeRecord;
import java.util.ArrayList;
import java.util.List;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.LockModeType;
import javax.persistence.PersistenceContext;
import javax.persistence.TypedQuery;

@Stateless
public class PatientMergeRecordFacade extends AbstractFacade<PatientMergeRecord> {

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        if (em == null) {
        }
        return em;
    }

    public PatientMergeRecordFacade() {
        super(PatientMergeRecord.class);
    }

    /**
     * Ids of the kept patients of the active merges of a merged-away patient,
     * newest first. A locking read: it sees the latest committed rows, also
     * inside a transaction that already holds a snapshot.
     */
    public List<Long> findKeptPatientIdsWithLock(Long secondaryId) {
        TypedQuery<PatientMergeRecord> q = getEntityManager().createQuery(
                "select r from PatientMergeRecord r where r.secondaryPatient.id=:sid"
                + " and r.status=:st order by r.id desc", PatientMergeRecord.class);
        q.setParameter("sid", secondaryId);
        q.setParameter("st", com.divudi.core.data.PatientMergeStatus.ACTIVE);
        q.setLockMode(LockModeType.PESSIMISTIC_WRITE);
        q.setHint("javax.persistence.cache.retrieveMode", "BYPASS");
        List<Long> ids = new ArrayList<>();
        for (PatientMergeRecord r : q.getResultList()) {
            if (r.getPrimaryPatient() != null) {
                ids.add(r.getPrimaryPatient().getId());
            }
        }
        return ids;
    }
}
