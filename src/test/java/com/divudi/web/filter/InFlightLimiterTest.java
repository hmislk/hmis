package com.divudi.web.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class InFlightLimiterTest {

    @Test
    void refusesOverKeyLimitAndAllowsAfterRelease() {
        InFlightLimiter l = new InFlightLimiter();
        for (int i = 0; i < 4; i++) {
            assertEquals(InFlightLimiter.Result.ACQUIRED, l.tryAcquire("s:a", 4, 24));
        }
        assertEquals(InFlightLimiter.Result.KEY_LIMIT, l.tryAcquire("s:a", 4, 24));
        assertEquals(4, l.inFlight("s:a"));
        assertEquals(4, l.inFlightTotal());
        l.release("s:a");
        assertEquals(InFlightLimiter.Result.ACQUIRED, l.tryAcquire("s:a", 4, 24));
    }

    @Test
    void keysAreIndependent() {
        InFlightLimiter l = new InFlightLimiter();
        assertEquals(InFlightLimiter.Result.ACQUIRED, l.tryAcquire("s:a", 1, 24));
        assertEquals(InFlightLimiter.Result.KEY_LIMIT, l.tryAcquire("s:a", 1, 24));
        assertEquals(InFlightLimiter.Result.ACQUIRED, l.tryAcquire("s:b", 1, 24));
    }

    @Test
    void poolLimitRefusesAcrossKeysAndDoesNotLeakCounts() {
        InFlightLimiter l = new InFlightLimiter();
        assertEquals(InFlightLimiter.Result.ACQUIRED, l.tryAcquire("a", 5, 2));
        assertEquals(InFlightLimiter.Result.ACQUIRED, l.tryAcquire("b", 5, 2));
        assertEquals(InFlightLimiter.Result.POOL_LIMIT, l.tryAcquire("c", 5, 2));
        assertEquals(0, l.inFlight("c"));
        assertEquals(2, l.inFlightTotal());
        l.release("a");
        assertEquals(InFlightLimiter.Result.ACQUIRED, l.tryAcquire("c", 5, 2));
    }

    @Test
    void keyRefusalDoesNotLeakPoolCount() {
        InFlightLimiter l = new InFlightLimiter();
        l.tryAcquire("a", 1, 10);
        for (int i = 0; i < 50; i++) {
            assertEquals(InFlightLimiter.Result.KEY_LIMIT, l.tryAcquire("a", 1, 10));
        }
        assertEquals(1, l.inFlightTotal());
    }

    @Test
    void keyIsRemovedAtZeroAndExtraReleaseIsIgnored() {
        InFlightLimiter l = new InFlightLimiter();
        l.tryAcquire("a", 2, 10);
        l.release("a");
        assertEquals(0, l.trackedKeys());
        l.release("a");
        l.release("never");
        assertEquals(0, l.inFlightTotal());
    }

    @Test
    void zeroLimitMeansNoLimit() {
        InFlightLimiter l = new InFlightLimiter();
        for (int i = 0; i < 100; i++) {
            assertEquals(InFlightLimiter.Result.ACQUIRED, l.tryAcquire("a", 0, 0));
        }
        assertEquals(100, l.inFlightTotal());
    }

    @Test
    void highWaterReportsPeakThenRestarts() {
        InFlightLimiter l = new InFlightLimiter();
        l.tryAcquire("a", 9, 9);
        l.tryAcquire("a", 9, 9);
        l.tryAcquire("a", 9, 9);
        l.release("a");
        l.release("a");
        assertEquals(3, l.takeHighWater());
        assertEquals(1, l.takeHighWater());
    }

    @Test
    void concurrentUseNeverExceedsLimitAndEndsAtZero() throws Exception {
        InFlightLimiter l = new InFlightLimiter();
        int threads = 16;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger running = new AtomicInteger();
        AtomicInteger overLimit = new AtomicInteger();
        for (int t = 0; t < threads; t++) {
            pool.submit(() -> {
                try {
                    start.await();
                } catch (InterruptedException e) {
                    return;
                }
                for (int i = 0; i < 5000; i++) {
                    if (l.tryAcquire("s:x", 4, 0) == InFlightLimiter.Result.ACQUIRED) {
                        if (running.incrementAndGet() > 4) {
                            overLimit.incrementAndGet();
                        }
                        running.decrementAndGet();
                        l.release("s:x");
                    }
                }
            });
        }
        start.countDown();
        pool.shutdown();
        pool.awaitTermination(60, TimeUnit.SECONDS);
        assertEquals(0, overLimit.get());
        assertEquals(0, l.inFlightTotal());
        assertEquals(0, l.trackedKeys());
    }

    @Test
    void poolCeilingInLogOnlyModeCountsAndLetsIn() {
        InFlightLimiter l = new InFlightLimiter();
        assertEquals(InFlightLimiter.Result.ACQUIRED, l.tryAcquire("a", 5, 2, false));
        assertEquals(InFlightLimiter.Result.ACQUIRED, l.tryAcquire("b", 5, 2, false));
        assertEquals(InFlightLimiter.Result.ACQUIRED_OVER_POOL_LIMIT, l.tryAcquire("c", 5, 2, false));
        assertEquals(3, l.inFlightTotal());
        assertEquals(3, l.takeHighWater());
        l.release("a");
        l.release("b");
        l.release("c");
        assertEquals(0, l.inFlightTotal());
        assertEquals(0, l.trackedKeys());
    }

    @Test
    void keyLimitStillAppliesWhenPoolIsLogOnly() {
        InFlightLimiter l = new InFlightLimiter();
        assertEquals(InFlightLimiter.Result.ACQUIRED, l.tryAcquire("a", 1, 10, false));
        assertEquals(InFlightLimiter.Result.KEY_LIMIT, l.tryAcquire("a", 1, 10, false));
        assertEquals(1, l.inFlightTotal());
    }
}
