package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.PreBill;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.util.ShownBillCheck;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An inpatient medicine issue cancel that waited for its bill's lock acts only
 * if the session still holds the same bill (#27290).
 */
@Timeout(30)
public class InpatientIssueCancelBillChangedTest {

    private static Bill issue(Long id, String comments) {
        Bill bill = new PreBill();
        bill.setId(id);
        bill.setComments(comments);
        return bill;
    }

    private static PharmacyBillSearch page(Bill pageBill, Bill stored, List<Object> reads) {
        PharmacyBillSearch page = new PharmacyBillSearch();
        page.setBill(pageBill);
        try {
            Field f = PharmacyBillSearch.class.getDeclaredField("billFacade");
            f.setAccessible(true);
            f.set(page, new BillFacade() {
                @Override
                public Bill findWithoutCache(Object id) {
                    reads.add(id);
                    return stored;
                }
            });
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return page;
    }

    @SuppressWarnings("unchecked")
    private static ReentrantLock lockOf(Long billId) throws ReflectiveOperationException {
        Field f = PharmacyBillSearch.class.getDeclaredField("ISSUE_CANCEL_LOCKS");
        f.setAccessible(true);
        return ((Map<Long, ReentrantLock>) f.get(null)).computeIfAbsent(billId, k -> new ReentrantLock());
    }

    private final AtomicBoolean refused = new AtomicBoolean();

    /**
     * Starts the cancel while this thread holds the bill's lock, runs
     * {@code duringWait} once the cancel is queued on the lock, and then
     * releases the lock. Returns the messages of the cancel.
     */
    private List<String> cancelAfterWaiting(PharmacyBillSearch page, Long billId,
            Runnable duringWait, List<String> cancelled)
            throws ReflectiveOperationException, InterruptedException, ExecutionException, TimeoutException {
        RecordingFacesContext faces = new RecordingFacesContext();
        FutureTask<Void> task = new FutureTask<>(() -> {
            faces.install();
            try {
                refused.set(page.cancelIssueToBhtOnceWithTypedReason(billId, (issue, typed) -> cancelled.add(typed)));
            } finally {
                faces.uninstall();
            }
        }, null);
        Thread waiter = new Thread(task);
        waiter.setDaemon(true);

        ReentrantLock lock = lockOf(billId);
        lock.lock();
        try {
            waiter.start();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (!lock.hasQueuedThread(waiter)) {
                assertTrue(System.nanoTime() < deadline, "the cancel did not wait for the lock");
                Thread.yield();
            }
            duringWait.run();
        } finally {
            lock.unlock();
        }
        task.get(10, TimeUnit.SECONDS);
        return faces.messages;
    }

    @Test
    public void anotherBillOpenedDuringTheWaitIsNotCancelled() throws Exception {
        List<Object> reads = new ArrayList<>();
        List<String> cancelled = new ArrayList<>();
        PharmacyBillSearch page = page(issue(11L, "typed reason"), issue(11L, "issue comment"), reads);
        Bill other = issue(12L, "other comment");

        List<String> messages = cancelAfterWaiting(page, 11L, () -> page.setBill(other), cancelled);

        assertEquals(Collections.singletonList(ShownBillCheck.DIFFERENT_BILL_MESSAGE), messages);
        assertTrue(refused.get());
        assertTrue(cancelled.isEmpty());
        assertTrue(reads.isEmpty());
        assertEquals("other comment", other.getComments());
        assertFalse(other.isCancelled());
    }

    @Test
    public void theSameBillIsStillCancelledAfterTheWait() throws Exception {
        List<Object> reads = new ArrayList<>();
        List<String> cancelled = new ArrayList<>();
        PharmacyBillSearch page = page(issue(13L, "typed reason"), issue(13L, "issue comment"), reads);

        List<String> messages = cancelAfterWaiting(page, 13L, () -> {
        }, cancelled);

        assertTrue(messages.isEmpty());
        assertFalse(refused.get());
        assertEquals(Collections.singletonList("typed reason"), cancelled);
        assertEquals(Collections.singletonList(13L), reads);
    }
}
