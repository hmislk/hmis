package com.divudi.service.lab;

import com.divudi.core.entity.Item;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.facade.PatientReportFacade;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Supplier;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.persistence.CacheRetrieveMode;
import javax.persistence.CacheStoreMode;
import javax.persistence.EntityManager;
import javax.persistence.LockModeType;
import javax.persistence.PersistenceContext;
import javax.persistence.TypedQuery;

/**
 * Saves the results that an analyzer sends, one transaction for each call of
 * {@link #runLocked}.
 *
 * <p>Rules:
 * <ul>
 * <li>The caller resolves the sample and the patient investigations first,
 * outside any transaction, and gives only the ids.</li>
 * <li>{@link #runLocked} starts a new transaction. Its first statement is one
 * locking read of all the patient investigations, in ascending id order, so two
 * messages for the same investigation run one after the other. The first
 * statement must be the locking read: with MySQL REPEATABLE READ a plain read
 * before it would fix the snapshot, and a later plain read in the same
 * transaction would not see a report that the other transaction committed.</li>
 * <li>The work reads the report and its values fresh after the lock, because
 * the shared cache can hold an older copy.</li>
 * <li>A failure of the work rolls back the whole call.</li>
 * </ul>
 *
 * <p>This service has no run, resend or repeat rules. They are planned in the
 * analyzer runs design (issue 27238) and extend this class.
 */
@Stateless
public class AnalyzerResultReceivingService {

    /**
     * The work to do while the patient investigations are locked.
     */
    public interface LockedWork<T> {

        T apply(List<PatientInvestigation> lockedInvestigations);
    }

    @EJB
    private PatientReportFacade patientReportFacade;
    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    /**
     * Locks the patient investigations in ascending id order in a new
     * transaction, runs the work, and commits. A failure of the work rolls back
     * and arrives as {@link AnalyzerResultSaveException}.
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public <T> T runLocked(Collection<Long> patientInvestigationIds, LockedWork<T> work) {
        List<PatientInvestigation> locked = lockInOrder(lockOrder(patientInvestigationIds));
        try {
            return work.apply(locked);
        } catch (RuntimeException e) {
            throw new AnalyzerResultSaveException(e);
        }
    }

    /**
     * The newest report of the patient investigation (for the item, when an
     * item is given) that is not retired and not approved; a new one, made by
     * the creator, when there is none. Call it only inside
     * {@link #runLocked}.
     */
    public PatientReport findOrCreateUnapprovedReport(PatientInvestigation lockedInvestigation, Item item,
            Supplier<PatientReport> creator) {
        PatientReport r = fetchUnapprovedReport(lockedInvestigation, item);
        if (r == null) {
            r = creator.get();
        }
        return r;
    }

    /**
     * The newest report of the patient investigation that is not retired and
     * has no data entry; a new one, made by the creator, when there is none.
     * Call it only inside {@link #runLocked}.
     */
    public PatientReport findOrCreateUnsavedReport(PatientInvestigation lockedInvestigation,
            Supplier<PatientReport> creator) {
        PatientReport r = fetchUnsavedReport(lockedInvestigation);
        if (r == null) {
            r = creator.get();
        }
        return r;
    }

    /**
     * True when the patient investigation has an approved report that is not
     * retired.
     */
    public boolean hasApprovedReport(PatientInvestigation lockedInvestigation) {
        return fetchHasApprovedReport(lockedInvestigation);
    }

    /**
     * The code that a result must have to go into this report item: the result
     * code of the item, else the code of its test, else null. An item with no
     * code gets no result.
     */
    public static String testCodeOf(InvestigationItem reportItem) {
        if (reportItem == null) {
            return null;
        }
        String resultCode = reportItem.getResultCode();
        if (resultCode != null && !resultCode.trim().isEmpty()) {
            return resultCode;
        }
        return codeOfTest(reportItem);
    }

    /**
     * The code of the test of this report item in capital letters, or null when
     * there is no test or the test has no code.
     */
    public static String codeOfTest(InvestigationItem reportItem) {
        if (reportItem == null || reportItem.getTest() == null || reportItem.getTest().getCode() == null) {
            return null;
        }
        return reportItem.getTest().getCode().toUpperCase();
    }

    /**
     * Ids without null and without repeats, smallest first. Every caller locks
     * in this order, so two calls that need the same investigations cannot
     * wait for each other.
     */
    static List<Long> lockOrder(Collection<Long> ids) {
        TreeSet<Long> sorted = new TreeSet<>(Comparator.naturalOrder());
        if (ids != null) {
            for (Long id : ids) {
                if (id != null) {
                    sorted.add(id);
                }
            }
        }
        return new ArrayList<>(sorted);
    }

    // <editor-fold defaultstate="collapsed" desc="Database access (protected so that tests can replace it)">
    /**
     * One locking read of all the rows, in ascending id order. It is the first
     * statement of the transaction. The cache is not read, and it is refreshed.
     */
    protected List<PatientInvestigation> lockInOrder(List<Long> orderedIds) {
        List<PatientInvestigation> found = new ArrayList<>();
        if (orderedIds.isEmpty()) {
            return found;
        }
        TypedQuery<PatientInvestigation> q = em.createQuery(
                "select p from PatientInvestigation p where p.id in :ids order by p.id",
                PatientInvestigation.class);
        q.setParameter("ids", orderedIds);
        q.setLockMode(LockModeType.PESSIMISTIC_WRITE);
        q.setHint("javax.persistence.cache.retrieveMode", CacheRetrieveMode.BYPASS);
        q.setHint("javax.persistence.cache.storeMode", CacheStoreMode.REFRESH);
        found.addAll(q.getResultList());
        found.sort(Comparator.comparing(PatientInvestigation::getId));
        return found;
    }

    protected PatientReport fetchUnapprovedReport(PatientInvestigation pi, Item item) {
        String j = "select r from PatientReport r "
                + " where r.patientInvestigation = :pi "
                + " and r.retired != true "
                + " and (r.approved = :a or r.approved is null) "
                + (item == null ? "" : " and r.item = :item ")
                + " order by r.id desc";
        Map<String, Object> m = new HashMap<>();
        m.put("pi", pi);
        m.put("a", false);
        if (item != null) {
            m.put("item", item);
        }
        return fetchFirstFresh(j, m);
    }

    protected PatientReport fetchUnsavedReport(PatientInvestigation pi) {
        String j = "select r from PatientReport r "
                + " where r.patientInvestigation = :pi "
                + " and r.retired = false "
                + " and (r.dataEntered = :a or r.dataEntered is null) "
                + " order by r.id desc";
        Map<String, Object> m = new HashMap<>();
        m.put("pi", pi);
        m.put("a", false);
        return fetchFirstFresh(j, m);
    }

    protected boolean fetchHasApprovedReport(PatientInvestigation pi) {
        String j = "select count(r) from PatientReport r "
                + " where r.patientInvestigation = :pi "
                + " and r.retired = false "
                + " and r.approved = :a ";
        Map<String, Object> m = new HashMap<>();
        m.put("pi", pi);
        m.put("a", true);
        return patientReportFacade.findLongByJpqlStrict(j, m) > 0;
    }

    private PatientReport fetchFirstFresh(String jpql, Map<String, Object> params) {
        TypedQuery<PatientReport> q = em.createQuery(jpql, PatientReport.class);
        for (Map.Entry<String, Object> p : params.entrySet()) {
            q.setParameter(p.getKey(), p.getValue());
        }
        q.setMaxResults(1);
        q.setHint("javax.persistence.cache.retrieveMode", CacheRetrieveMode.BYPASS);
        q.setHint("javax.persistence.cache.storeMode", CacheStoreMode.REFRESH);
        List<PatientReport> l = q.getResultList();
        if (l.isEmpty()) {
            return null;
        }
        PatientReport r = l.get(0);
        // The cache can hold an older list of values of this report: read the report and its values again.
        em.refresh(r);
        return r;
    }
    // </editor-fold>
}
