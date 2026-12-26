package com.divudi.service.pharmacy;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.RequestStatus;
import com.divudi.core.data.RequestType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillFinanceDetails;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillItemFinanceDetails;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.Request;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.pharmacy.ItemBatch;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.core.entity.pharmacy.Stock;
import com.divudi.core.entity.pharmacy.StockHistory;
import com.divudi.core.util.ChildRows;
import com.divudi.core.util.GrnStateCheck;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.annotation.Resource;
import javax.ejb.EJB;
import javax.ejb.SessionContext;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.persistence.Cache;
import javax.persistence.CacheRetrieveMode;
import javax.persistence.CacheStoreMode;
import javax.persistence.EntityManager;
import javax.persistence.LockModeType;
import javax.persistence.PersistenceContext;
import javax.persistence.Query;
import javax.persistence.TemporalType;

/**
 * State changes of a GRN that is not approved yet: Reject, Send back and line
 * removal (#23810). None of them moves stock, payments or supplier balances.
 * <p>
 * Each method that changes a GRN is one transaction. It first locks the bill
 * row, then compares the saved GRN with what the page opened, so another action
 * at the same moment waits and then fails. A refused method throws and nothing
 * is changed.
 * <p>
 * A transaction here holds the bill as it was before native or bulk updates, and
 * its commit can put that copy back in the shared cache. So each public method
 * that changes a GRN evicts after its transaction has ended (#24671 pattern).
 */
@Stateless
public class GrnReviewService {

    /** Start of Bill.retireComments for a rejected GRN. */
    public static final String REJECTED_PREFIX = "Rejected: ";

    /** A GRN that is not approved, not rejected and not claimed for approval. */
    private static final String OPEN_GRN = " WHERE b.id = :id AND b.billTypeAtomic = :pre"
            + " AND b.retired = false AND b.cancelled = false"
            + " AND (b.checked IS NULL OR b.checked = false)";

    private static final String NOT_FINALIZED = " AND (b.completed IS NULL OR b.completed = false)";

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Resource
    private SessionContext context;

    @EJB
    private GrnCostingNativeSqlService grnCostingNativeSqlService;

    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public void reject(long billId, long userId, String reason, boolean finalized, Date openedCompletedAt,
            long openedSendBackId) {
        thenEvict(billId, true, service -> service.rejectInTransaction(billId, userId, reason, finalized, openedCompletedAt,
                openedSendBackId));
    }

    /**
     * Closes the GRN with a reason. This frees the purchase order.
     *
     * @param finalized the state the user saw; the GRN must still be in it
     * @param openedCompletedAt the finalize time the user saw
     * @param openedSendBackId the newest Send back record the user saw, or 0
     */
    public void rejectInTransaction(long billId, long userId, String reason, boolean finalized, Date openedCompletedAt,
            long openedSendBackId) {
        lockOpenGrn(billId, finalized, openedCompletedAt, openedSendBackId);
        Query q = em.createQuery("UPDATE Bill b SET b.retired = true, b.retirer = :user,"
                + " b.retiredAt = :now, b.retireComments = :comment"
                + OPEN_GRN + (finalized ? " AND b.completed = true" : NOT_FINALIZED));
        q.setParameter("user", em.getReference(WebUser.class, userId));
        q.setParameter("now", new Date(), TemporalType.TIMESTAMP);
        q.setParameter("comment", REJECTED_PREFIX + reason);
        requireOneRow(q, billId, "Cannot reject. The GRN was approved, rejected or changed by another user. Open it again.");
    }

    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public void sendBack(long billId, long userId, String reason, Long institutionId, Long departmentId,
            Date openedCompletedAt, long openedSendBackId) {
        thenEvict(billId, true, service -> service.sendBackInTransaction(billId, userId, reason, institutionId, departmentId,
                openedCompletedAt, openedSendBackId));
    }

    /**
     * Reopens a finalized GRN for correction and records the reason.
     */
    public void sendBackInTransaction(long billId, long userId, String reason, Long institutionId, Long departmentId,
            Date openedCompletedAt, long openedSendBackId) {
        lockOpenGrn(billId, true, openedCompletedAt, openedSendBackId);
        WebUser user = em.getReference(WebUser.class, userId);
        Date now = new Date();
        Query q = em.createQuery("UPDATE Bill b SET b.completed = false, b.completedBy = null,"
                + " b.completedAt = null, b.editor = :user, b.editedAt = :now"
                + OPEN_GRN + " AND b.completed = true");
        q.setParameter("user", user);
        q.setParameter("now", now, TemporalType.TIMESTAMP);
        requireOneRow(q, billId, "Cannot send back. The GRN was approved, rejected or changed by another user. Open it again.");

        Request record = new Request();
        record.setRequestType(RequestType.GRN_SEND_BACK);
        record.setStatus(RequestStatus.COMPLETED);
        record.setCompleted(true);
        record.setCompletedBy(user);
        record.setCompletedAt(now);
        record.setBill(em.getReference(Bill.class, billId));
        record.setRequester(user);
        record.setRequestAt(now);
        record.setRequestReason(reason);
        record.setCreator(user);
        record.setCreatedAt(now);
        if (institutionId != null) {
            record.setInstitution(em.getReference(Institution.class, institutionId));
        }
        if (departmentId != null) {
            record.setDepartment(em.getReference(Department.class, departmentId));
        }
        em.persist(record);
        em.flush();
    }

    /**
     * The newest Send back record of a GRN, or null.
     */
    public Request findLatestSendBack(long billId) {
        List<Request> found = em.createQuery("SELECT r FROM Request r WHERE r.retired = false"
                + " AND r.requestType = :type AND r.bill.id = :billId ORDER BY r.id DESC", Request.class)
                .setParameter("type", RequestType.GRN_SEND_BACK)
                .setParameter("billId", billId)
                .setMaxResults(1)
                .getResultList();
        return found.isEmpty() ? null : found.get(0);
    }

    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public void removeLines(long billId, List<Long> billItemIds, long userId, long openedSendBackId) {
        thenEvict(billId, true, service -> service.removeLinesInTransaction(billId, billItemIds, userId, openedSendBackId));
    }

    /**
     * Retires saved lines of a GRN that is still not finalized (native page).
     */
    public void removeLinesInTransaction(long billId, List<Long> billItemIds, long userId, long openedSendBackId) {
        lockOpenGrn(billId, false, null, openedSendBackId);
        lockUnfinalized(billId, userId);
        for (Long billItemId : billItemIds) {
            grnCostingNativeSqlService.retireLine(billItemId, userId);
        }
    }

    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public void removeAndDetachLines(long billId, List<Long> billItemIds, long userId, long openedSendBackId) {
        thenEvict(billId, true, service -> service.removeAndDetachLinesInTransaction(billId, billItemIds, userId, openedSendBackId));
    }

    /**
     * The same for the legacy page, which also takes the line off the bill.
     */
    public void removeAndDetachLinesInTransaction(long billId, List<Long> billItemIds, long userId, long openedSendBackId) {
        lockOpenGrn(billId, false, null, openedSendBackId);
        lockUnfinalized(billId, userId);
        WebUser user = em.getReference(WebUser.class, userId);
        for (Long billItemId : billItemIds) {
            BillItem line = em.find(BillItem.class, billItemId);
            if (line == null) {
                continue;
            }
            line.setBill(null);
            line.setRetired(true);
            line.setRetiredAt(new Date());
            line.setRetirer(user);
        }
    }

    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public void claimForApproval(long billId, Date openedCompletedAt, long openedSendBackId) {
        thenEvict(billId, true, service -> service.claimForApprovalInTransaction(billId, openedCompletedAt, openedSendBackId));
    }

    /**
     * Claims a finalized GRN for the legacy approval, which is not one
     * transaction. Reject, Send back and a second approval are refused while the
     * claim is held.
     */
    public void claimForApprovalInTransaction(long billId, Date openedCompletedAt, long openedSendBackId) {
        lockOpenGrn(billId, true, openedCompletedAt, openedSendBackId);
        Query q = em.createQuery("UPDATE Bill b SET b.checked = true" + OPEN_GRN + " AND b.completed = true");
        requireOneRow(q, billId, "This GRN was not approved. It was changed or its approval was already started. Open it again.");
    }

    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public void releaseApprovalClaim(long billId) {
        thenEvict(billId, true, service -> service.releaseApprovalClaimInTransaction(billId));
    }

    /**
     * Gives the claim back after a legacy approval that did not finish.
     */
    public void releaseApprovalClaimInTransaction(long billId) {
        em.createQuery("UPDATE Bill b SET b.checked = false WHERE b.id = :id AND b.billTypeAtomic = :pre")
                .setParameter("id", billId)
                .setParameter("pre", BillTypeAtomic.PHARMACY_GRN_PRE)
                .executeUpdate();
    }

    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public void writeOpenGrn(long billId, boolean openedCompleted, Date openedCompletedAt, long openedSendBackId,
            boolean nativeWrites, Runnable writes) {
        thenEvict(billId, nativeWrites, service -> service.writeOpenGrnInTransaction(billId, openedCompleted, openedCompletedAt,
                openedSendBackId, writes));
    }

    /**
     * Runs the writes of one Save, Finalize, Approve or expense change. They are
     * one transaction, on a locked GRN that is still as the page opened it. The
     * facades that the writes call join this transaction.
     */
    public void writeOpenGrnInTransaction(long billId, boolean openedCompleted, Date openedCompletedAt, long openedSendBackId,
            Runnable writes) {
        lockOpenGrn(billId, openedCompleted, openedCompletedAt, openedSendBackId);
        writes.run();
    }

    /**
     * writeOpenGrn() for a GRN that is not saved yet, so there is no row to
     * lock. Its id may not be known after a rollback, so the cache is dropped by
     * class, which includes the purchase order.
     */
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public void writeNewGrn(Runnable writes) {
        thenEvict(0L, true, service -> service.writeNewGrnInTransaction(writes));
    }

    public void writeNewGrnInTransaction(Runnable writes) {
        writes.run();
    }

    /**
     * Merges the page's copy of a GRN. Unlike a plain merge it deletes no saved
     * line, fee or payment that the copy does not hold.
     */
    public void mergeGrn(Bill page) {
        // Gives new lines that were just saved their ids.
        em.flush();
        Bill saved = em.find(Bill.class, page.getId());
        if (saved == null || saved == page) {
            em.merge(page);
            return;
        }
        List<BillItem> items = page.getBillItems();
        List<BillFee> fees = page.getBillFees();
        List<Payment> payments = page.getPayments();
        page.setBillItems(ChildRows.keepSaved(items, saved.getBillItems(), BillItem::getId));
        page.setBillFees(ChildRows.keepSaved(fees, saved.getBillFees(), BillFee::getId));
        page.setPayments(ChildRows.keepSaved(payments, saved.getPayments(), Payment::getId));
        try {
            Bill merged = em.merge(page);
            em.flush();
            copyNewIds(page, items, merged);
        } finally {
            page.setBillItems(items);
            page.setBillFees(fees);
            page.setPayments(payments);
        }
    }

    /**
     * A merge saves a copy of a new child row and leaves the page's object
     * without an id, so that the next save adds the row again.
     */
    private void copyNewIds(Bill page, List<BillItem> pageItems, Bill merged) {
        BillFinanceDetails details = page.getBillFinanceDetails();
        if (details != null && details.getId() == null && merged.getBillFinanceDetails() != null) {
            details.setId(merged.getBillFinanceDetails().getId());
        }
        Map<Long, BillItem> mergedItems = new HashMap<>();
        for (BillItem item : merged.getBillItems()) {
            mergedItems.put(item.getId(), item);
        }
        for (BillItem item : pageItems) {
            BillItem copy = item.getId() == null ? null : mergedItems.get(item.getId());
            if (copy == null || copy == item) {
                continue;
            }
            PharmaceuticalBillItem pharmaceutical = item.getPharmaceuticalBillItem();
            if (pharmaceutical != null && pharmaceutical.getId() == null && copy.getPharmaceuticalBillItem() != null) {
                pharmaceutical.setId(copy.getPharmaceuticalBillItem().getId());
            }
            BillItemFinanceDetails finance = item.getBillItemFinanceDetails();
            if (finance != null && finance.getId() == null && copy.getBillItemFinanceDetails() != null) {
                finance.setId(copy.getBillItemFinanceDetails().getId());
            }
        }
    }

    /**
     * The id of the newest Send back record of a GRN, or 0.
     */
    public long latestSendBackId(long billId) {
        Request latest = findLatestSendBack(billId);
        return latest == null ? 0L : latest.getId();
    }

    /**
     * Runs one transaction of this service, then drops from the shared cache what
     * it can leave stale there, also when it fails.
     *
     * @param byClass true after native or bulk writes; else only the GRN and its
     * purchase order are dropped
     */
    private void thenEvict(long billId, boolean byClass, Consumer<GrnReviewService> transaction) {
        try {
            transaction.accept(context.getBusinessObject(GrnReviewService.class));
        } finally {
            evict(billId, byClass);
        }
    }

    private void evict(long billId, boolean byClass) {
        Cache cache = em.getEntityManagerFactory().getCache();
        if (!byClass) {
            cache.evict(Bill.class, billId);
            List<Long> orderIds = em.createQuery("SELECT b.referenceBill.id FROM Bill b WHERE b.id = :id", Long.class)
                    .setParameter("id", billId)
                    .getResultList();
            for (Long orderId : orderIds) {
                if (orderId != null) {
                    cache.evict(Bill.class, orderId);
                }
            }
            return;
        }
        cache.evict(Bill.class);
        cache.evict(BillItem.class);
        cache.evict(PharmaceuticalBillItem.class);
        cache.evict(BillFinanceDetails.class);
        cache.evict(BillItemFinanceDetails.class);
        cache.evict(ItemBatch.class);
        cache.evict(Stock.class);
        cache.evict(StockHistory.class);
        cache.evict(Payment.class);
    }

    private void lockOpenGrn(long billId, boolean openedCompleted, Date openedCompletedAt, long openedSendBackId) {
        Map<String, Object> fresh = new HashMap<>();
        fresh.put("javax.persistence.cache.retrieveMode", CacheRetrieveMode.BYPASS);
        fresh.put("javax.persistence.cache.storeMode", CacheStoreMode.REFRESH);
        Bill saved = em.find(Bill.class, billId, LockModeType.PESSIMISTIC_WRITE, fresh);
        // Read after the lock: Send back adds its record while it holds the lock.
        String problem = GrnStateCheck.changedSinceOpened(saved, openedCompleted, openedCompletedAt,
                openedSendBackId, latestSendBackId(billId));
        if (problem != null) {
            throw new GrnApprovalException(problem);
        }
    }

    private void lockUnfinalized(long billId, long userId) {
        Query q = em.createQuery("UPDATE Bill b SET b.editor = :user, b.editedAt = :now"
                + OPEN_GRN + NOT_FINALIZED);
        q.setParameter("user", em.getReference(WebUser.class, userId));
        q.setParameter("now", new Date(), TemporalType.TIMESTAMP);
        requireOneRow(q, billId, "Items cannot be removed. The GRN was finalized, approved or rejected.");
    }

    private void requireOneRow(Query q, long billId, String message) {
        q.setParameter("id", billId);
        q.setParameter("pre", BillTypeAtomic.PHARMACY_GRN_PRE);
        if (q.executeUpdate() != 1) {
            throw new GrnApprovalException(message);
        }
    }
}
