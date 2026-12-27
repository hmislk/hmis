package com.divudi.bean.inward;

import com.divudi.core.data.dataStructure.ChargeItemTotal;
import com.divudi.core.entity.PatientEncounter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Two tabs of one session share the session-scoped bean. Its rebuild, total
 * and settle paths run one at a time under tablesLock (#27115).
 */
class BhtSummeryControllerTablesLockTest {

    private final ExecutorService pool = Executors.newFixedThreadPool(2);

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
    }

    private static PatientEncounter encounter(Long id) {
        PatientEncounter pe = new PatientEncounter();
        pe.setId(id);
        return pe;
    }

    /** Holds tablesLock on a pool thread until release is counted down. */
    private Future<?> holdLock(BhtSummeryController c, CountDownLatch held, CountDownLatch release) {
        return pool.submit(() -> c.runUnderTablesLock(() -> {
            held.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));
    }

    @Test
    @Timeout(10)
    void reentrantCallOnSameThreadDoesNotBlock() {
        BhtSummeryController c = new BhtSummeryController();
        AtomicInteger inner = new AtomicInteger();
        int result = c.underTablesLock(() -> {
            c.runUnderTablesLock(inner::incrementAndGet);
            return c.underTablesLock(() -> 42);
        });
        assertEquals(42, result);
        assertEquals(1, inner.get());
        assertTrue(c.tryTablesLockForRender(), "a page read on a free lock gets it at once");
    }

    @Test
    @Timeout(10)
    void lockIsCreatedAgainWhenNull() throws Exception {
        BhtSummeryController c = new BhtSummeryController();
        java.lang.reflect.Field field = BhtSummeryController.class.getDeclaredField("tablesLock");
        field.setAccessible(true);
        field.set(c, null); // as after a session restored without the lock
        assertEquals(5, (int) c.underTablesLock(() -> 5));
        assertTrue(field.get(c) != null);
    }

    @Test
    @Timeout(10)
    void twoThreadsRunOneAtATime() throws Exception {
        BhtSummeryController c = new BhtSummeryController();
        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Future<?> first = holdLock(c, held, release);
        assertTrue(held.await(5, TimeUnit.SECONDS));

        AtomicInteger secondRan = new AtomicInteger();
        Future<?> second = pool.submit(() -> c.runUnderTablesLock(secondRan::incrementAndGet));
        Thread.sleep(200);
        assertEquals(0, secondRan.get(), "the second request waits while the first holds the lock");

        release.countDown();
        first.get(5, TimeUnit.SECONDS);
        second.get(5, TimeUnit.SECONDS);
        assertEquals(1, secondRan.get());
    }

    @Test
    @Timeout(10)
    void pageReadGivesUpAfterTheWaitAndShowsLastPublishedTotal() throws Exception {
        BhtSummeryController c = new BhtSummeryController();
        c.setPatientEncounter(encounter(7L));
        c.setGrantTotal(1500.0);
        c.publishTotals();
        // A rebuild in the other tab has zeroed the field and still runs.
        c.setGrantTotal(0.0);
        c.renderLockWaitMillis = 50;

        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Future<?> rebuild = holdLock(c, held, release);
        assertTrue(held.await(5, TimeUnit.SECONDS));

        assertFalse(c.tryTablesLockForRender(), "the page read does not wait without limit");
        assertEquals(1500.0, c.getGrantTotal(), 0.0001, "the page shows the last published total, not 0");
        assertTrue(c.getChargeItemTotals().isEmpty(), "rows are never null");

        release.countDown();
        rebuild.get(5, TimeUnit.SECONDS);
        assertEquals(0.0, c.getGrantTotal(), 0.0001, "after the rebuild the page reads the live value");
    }

    @Test
    @Timeout(10)
    void publishedTotalOfOtherAdmissionIsNotShown() throws Exception {
        BhtSummeryController c = new BhtSummeryController();
        c.setPatientEncounter(encounter(7L));
        c.setGrantTotal(1500.0);
        c.publishTotals();
        c.setPatientEncounter(encounter(8L));
        c.setGrantTotal(0.0);
        c.renderLockWaitMillis = 50;

        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Future<?> rebuild = holdLock(c, held, release);
        assertTrue(held.await(5, TimeUnit.SECONDS));

        assertEquals(0.0, c.getGrantTotal(), 0.0001);

        release.countDown();
        rebuild.get(5, TimeUnit.SECONDS);
    }
    @Test
    @Timeout(10)
    void pageReadWithNoPublicationShowsZeroNotTheChangingField() throws Exception {
        BhtSummeryController c = new BhtSummeryController();
        c.setPatientEncounter(encounter(9L));
        // Nothing published for this admission; the other tab is part way through a rebuild.
        c.setGrantTotal(777.0);
        c.renderLockWaitMillis = 50;

        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Future<?> rebuild = holdLock(c, held, release);
        assertTrue(held.await(5, TimeUnit.SECONDS));

        assertEquals(0.0, c.getGrantTotal(), 0.0001, "no half-built value is shown");

        release.countDown();
        rebuild.get(5, TimeUnit.SECONDS);
        assertEquals(777.0, c.getGrantTotal(), 0.0001);
    }

    @Test
    @Timeout(10)
    void publishedRowsAreDetachedFromTheLiveRows() throws Exception {
        BhtSummeryController c = new BhtSummeryController();
        c.setPatientEncounter(encounter(7L));
        ChargeItemTotal live = new ChargeItemTotal();
        live.setTotal(1000.0);
        live.setDiscount(100.0);
        List<ChargeItemTotal> rows = new ArrayList<>();
        rows.add(live);
        c.setChargeItemTotals(rows);
        c.publishTotals();
        // The next rebuild in the other tab changes the live row.
        live.setTotal(0.0);
        live.setDiscount(0.0);
        c.renderLockWaitMillis = 50;

        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Future<?> rebuild = holdLock(c, held, release);
        assertTrue(held.await(5, TimeUnit.SECONDS));

        List<ChargeItemTotal> shown = c.getChargeItemTotals();
        assertEquals(1, shown.size());
        assertEquals(1000.0, shown.get(0).getTotal(), 0.0001, "the published row keeps its values");
        assertEquals(900.0, shown.get(0).getNetTotal(), 0.0001);

        release.countDown();
        rebuild.get(5, TimeUnit.SECONDS);
    }
}
