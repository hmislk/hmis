package com.divudi.core.util;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TransferIssueRequestLockTest {

    // One stripe per key is not guaranteed in the shared instance, so tests use
    // a large stripe count and keys 1 and 2 (different stripes).
    private final TransferIssueRequestLock lock = new TransferIssueRequestLock(64);

    @Test
    void sameKeyIsSerialisedAndTimesOut() throws Exception {
        try (TransferIssueRequestLock.Hold h = lock.tryAcquire(1L, 1, TimeUnit.SECONDS)) {
            assertNotNull(h);
            ExecutorService ex = Executors.newSingleThreadExecutor();
            try {
                Future<TransferIssueRequestLock.Hold> f
                        = ex.submit(() -> lock.tryAcquire(1L, 100, TimeUnit.MILLISECONDS));
                assertNull(f.get(5, TimeUnit.SECONDS), "second user must time out");
            } finally {
                ex.shutdownNow();
            }
        }
        try (TransferIssueRequestLock.Hold again = lock.tryAcquire(1L, 1, TimeUnit.SECONDS)) {
            assertNotNull(again, "lock is free after close");
        }
    }

    @Test
    void differentKeysRunInParallel() throws Exception {
        try (TransferIssueRequestLock.Hold h = lock.tryAcquire(1L, 1, TimeUnit.SECONDS)) {
            assertNotNull(h);
            ExecutorService ex = Executors.newSingleThreadExecutor();
            try {
                Future<Boolean> f = ex.submit(() -> {
                    try (TransferIssueRequestLock.Hold o = lock.tryAcquire(2L, 100, TimeUnit.MILLISECONDS)) {
                        return o != null;
                    }
                });
                assertTrue(f.get(5, TimeUnit.SECONDS));
            } finally {
                ex.shutdownNow();
            }
        }
    }

    @Test
    void releasedWhenSectionThrows() {
        assertThrows(IllegalStateException.class, () -> {
            try (TransferIssueRequestLock.Hold h = lock.tryAcquire(7L, 1, TimeUnit.SECONDS)) {
                assertNotNull(h);
                throw new IllegalStateException("save failed");
            }
        });
        try (TransferIssueRequestLock.Hold h = lock.tryAcquire(7L, 100, TimeUnit.MILLISECONDS)) {
            assertNotNull(h, "lock must be free after an exception");
        }
    }

    @Test
    void closeTwiceReleasesOnce() {
        TransferIssueRequestLock.Hold h = lock.tryAcquire(3L, 1, TimeUnit.SECONDS);
        h.close();
        h.close();
        try (TransferIssueRequestLock.Hold again = lock.tryAcquire(3L, 100, TimeUnit.MILLISECONDS)) {
            assertNotNull(again);
        }
    }

    @Test
    void nullKeyIsAccepted() {
        try (TransferIssueRequestLock.Hold h = lock.tryAcquire(null, 100, TimeUnit.MILLISECONDS)) {
            assertNotNull(h);
        }
    }

    /** Two users settle the same request: check-then-save under the lock cannot both pass. */
    @Test
    void twoThreadsCannotBothPassSharedRemainingCounter() throws Exception {
        final AtomicInteger remaining = new AtomicInteger(10);
        final AtomicInteger issued = new AtomicInteger(0);
        final AtomicInteger refused = new AtomicInteger(0);
        final CountDownLatch start = new CountDownLatch(1);
        final int[] asks = {8, 7};
        ExecutorService ex = Executors.newFixedThreadPool(2);
        try {
            Future<?>[] fs = new Future<?>[2];
            for (int i = 0; i < 2; i++) {
                final int ask = asks[i];
                fs[i] = ex.submit(() -> {
                    start.await();
                    try (TransferIssueRequestLock.Hold h = lock.tryAcquire(99L, 5, TimeUnit.SECONDS)) {
                        assertNotNull(h);
                        int live = remaining.get();          // live check
                        if (ask > live) {
                            refused.incrementAndGet();
                            return null;
                        }
                        Thread.sleep(50);                    // widen the window before the save
                        remaining.addAndGet(-ask);           // save
                        issued.addAndGet(ask);
                    }
                    return null;
                });
            }
            start.countDown();
            for (Future<?> f : fs) {
                f.get(10, TimeUnit.SECONDS);
            }
        } finally {
            ex.shutdownNow();
        }
        assertEquals(1, refused.get());
        assertTrue(issued.get() <= 10);
        assertTrue(remaining.get() >= 0);
    }
}
