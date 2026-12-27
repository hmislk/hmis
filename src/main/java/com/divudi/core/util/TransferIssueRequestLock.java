package com.divudi.core.util;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * JVM-wide striped lock that serialises the over-issue check and the save
 * for one transfer request on the old Pharmacy Transfer Issue page (#26369).
 *
 * The controller is session scoped, so its own lock covers one user only.
 * Two users who settle or approve the same request at the same time would
 * both read the same live remaining quantity and both pass. Hold this lock
 * from before the live check until the last save has committed. The caller
 * runs outside a container transaction and every facade call commits on its
 * own, so wrapping the check and the save is enough.
 *
 * The lock array has a fixed size, so the lock table never grows and no entry
 * is ever removed while it is held. Two requests that share a stripe only wait
 * for each other; they stay correct.
 *
 * Only correct while the application runs as a single server instance. It
 * does not serialise against the native Transfer Issue page, which has its own
 * conditional update.
 */
public final class TransferIssueRequestLock {

    public static final long DEFAULT_TIMEOUT_SECONDS = 10;

    private static final TransferIssueRequestLock INSTANCE = new TransferIssueRequestLock(64);

    private final ReentrantLock[] locks;

    public TransferIssueRequestLock(int stripes) {
        if (stripes < 1) {
            throw new IllegalArgumentException("stripes must be at least 1");
        }
        locks = new ReentrantLock[stripes];
        for (int i = 0; i < stripes; i++) {
            locks[i] = new ReentrantLock();
        }
    }

    public static TransferIssueRequestLock getInstance() {
        return INSTANCE;
    }

    /** Holds one stripe; close() releases it. */
    public static final class Hold implements AutoCloseable {

        private final ReentrantLock lock;
        private boolean released;

        private Hold(ReentrantLock lock) {
            this.lock = lock;
        }

        @Override
        public void close() {
            if (!released) {
                released = true;
                lock.unlock();
            }
        }
    }

    /**
     * Waits up to the timeout for the lock of one transfer request.
     *
     * @return the hold, or null when the wait timed out or the thread was
     * interrupted (the interrupt flag is kept). The caller must then save nothing.
     */
    public Hold tryAcquire(Long requestBillId, long timeout, TimeUnit unit) {
        long key = requestBillId == null ? 0L : requestBillId;
        ReentrantLock lock = locks[(int) Math.floorMod(key, (long) locks.length)];
        try {
            if (lock.tryLock(timeout, unit)) {
                return new Hold(lock);
            }
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    public Hold tryAcquire(Long requestBillId) {
        return tryAcquire(requestBillId, DEFAULT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }
}
