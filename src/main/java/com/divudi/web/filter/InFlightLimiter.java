package com.divudi.web.filter;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Counts requests that are running now, per key and for the whole pool. A
 * request is either counted at once or refused at once; nothing is queued.
 * A limit of zero or less means "no limit". Every successful
 * {@link #tryAcquire} must be paired with one {@link #release} using the same
 * key.
 */
public final class InFlightLimiter {

    public enum Result {
        ACQUIRED, KEY_LIMIT, POOL_LIMIT
    }

    private final ConcurrentHashMap<String, AtomicInteger> perKey = new ConcurrentHashMap<>();
    private final AtomicInteger pool = new AtomicInteger();
    private final AtomicInteger poolHighWater = new AtomicInteger();

    public Result tryAcquire(String key, int keyMax, int poolMax) {
        int now = pool.incrementAndGet();
        if (poolMax > 0 && now > poolMax) {
            pool.decrementAndGet();
            return Result.POOL_LIMIT;
        }
        final boolean[] refused = new boolean[1];
        perKey.compute(key, (k, counter) -> {
            if (counter == null) {
                return new AtomicInteger(1);
            }
            if (keyMax > 0 && counter.get() >= keyMax) {
                refused[0] = true;
                return counter;
            }
            counter.incrementAndGet();
            return counter;
        });
        if (refused[0]) {
            pool.decrementAndGet();
            return Result.KEY_LIMIT;
        }
        raiseHighWater(now);
        return Result.ACQUIRED;
    }

    public void release(String key) {
        boolean[] found = new boolean[1];
        perKey.computeIfPresent(key, (k, counter) -> {
            found[0] = true;
            return counter.decrementAndGet() <= 0 ? null : counter;
        });
        if (found[0]) {
            pool.decrementAndGet();
        }
    }

    public int inFlight(String key) {
        AtomicInteger counter = perKey.get(key);
        return counter == null ? 0 : counter.get();
    }

    public int inFlightTotal() {
        return pool.get();
    }

    public int trackedKeys() {
        return perKey.size();
    }

    /**
     * Returns the highest pool count seen since the last call and starts a new
     * period from the current count.
     */
    public int takeHighWater() {
        return poolHighWater.getAndSet(pool.get());
    }

    private void raiseHighWater(int now) {
        poolHighWater.accumulateAndGet(now, Math::max);
    }
}
