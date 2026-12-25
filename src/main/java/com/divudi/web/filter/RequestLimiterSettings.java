package com.divudi.web.filter;

import com.divudi.bean.common.ConfigOptionApplicationController;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.enterprise.inject.spi.CDI;

/**
 * Read-only snapshot of the "Request Limiter - ..." options. The snapshot is
 * read again at most once in 60 seconds, so the filter never reads the
 * database for a single request. If the options cannot be read, the last
 * snapshot stays in use; with no earlier snapshot the limiter only logs and
 * does not refuse (fail-open).
 */
public final class RequestLimiterSettings {

    public static final String KEY_REJECT = "Request Limiter - Reject Excess Requests";
    public static final String KEY_REJECT_APP = "Request Limiter - Reject at Application Limit";
    public static final String KEY_SESSION = "Request Limiter - Max Concurrent Requests per Session";
    public static final String KEY_CLIENT = "Request Limiter - Max Concurrent Requests per Client Without Session";
    public static final String KEY_PAGES_APP = "Request Limiter - Max Concurrent Page Requests for Application";
    public static final String KEY_API_KEY = "Request Limiter - Max Concurrent API Requests per Key";
    public static final String KEY_MW_KEY = "Request Limiter - Max Concurrent Middleware Requests per Key";
    public static final String KEY_API_APP = "Request Limiter - Max Concurrent API Requests for Application";
    public static final String KEY_RETRY = "Request Limiter - Retry After Seconds";
    public static final String KEY_PROXIES = "Request Limiter - Trusted Proxy Addresses";

    private static final Logger LOGGER = Logger.getLogger(RequestLimiterSettings.class.getName());
    private static final long REFRESH_MILLIS = 60_000L;
    private static final long RETRY_AFTER_FAILURE_MILLIS = 10_000L;

    /** Immutable values of one reading. */
    public static final class Snapshot {

        public final boolean rejectExcess;
        public final boolean rejectAtApplicationLimit;
        public final int perSession;
        public final int perClient;
        public final int pagesApp;
        public final int apiKey;
        public final int middlewareKey;
        public final int apiApp;
        public final int retryAfterSeconds;
        public final List<String> trustedProxies;

        public Snapshot(boolean rejectExcess, boolean rejectAtApplicationLimit, int perSession, int perClient, int pagesApp, int apiKey,
                int middlewareKey, int apiApp, int retryAfterSeconds, List<String> trustedProxies) {
            this.rejectExcess = rejectExcess;
            this.rejectAtApplicationLimit = rejectAtApplicationLimit;
            this.perSession = perSession;
            this.perClient = perClient;
            this.pagesApp = pagesApp;
            this.apiKey = apiKey;
            this.middlewareKey = middlewareKey;
            this.apiApp = apiApp;
            this.retryAfterSeconds = retryAfterSeconds;
            this.trustedProxies = trustedProxies;
        }

        public static Snapshot defaults(boolean rejectExcess) {
            return new Snapshot(rejectExcess, false, 4, 8, 24, 8, 16, 16, 5, parseList("127.0.0.1,::1"));
        }
    }

    private volatile Snapshot snapshot = Snapshot.defaults(false);
    private volatile long nextRefresh = 0L;
    private final AtomicBoolean refreshing = new AtomicBoolean();

    public Snapshot get() {
        long now = System.currentTimeMillis();
        if (now >= nextRefresh && refreshing.compareAndSet(false, true)) {
            try {
                snapshot = read();
                nextRefresh = now + REFRESH_MILLIS;
            } catch (RuntimeException e) {
                nextRefresh = now + RETRY_AFTER_FAILURE_MILLIS;
                LOGGER.log(Level.WARNING, "Request limiter options could not be read; previous values stay in use", e);
            } finally {
                refreshing.set(false);
            }
        }
        return snapshot;
    }

    private Snapshot read() {
        ConfigOptionApplicationController config = CDI.current().select(ConfigOptionApplicationController.class).get();
        boolean reject = Boolean.TRUE.equals(config.getBooleanValueByKey(KEY_REJECT, true));
        boolean rejectApp = Boolean.TRUE.equals(config.getBooleanValueByKey(KEY_REJECT_APP, false));
        return new Snapshot(reject, rejectApp,
                number(config.getLongValueByKey(KEY_SESSION, 4L), 4),
                number(config.getLongValueByKey(KEY_CLIENT, 8L), 8),
                number(config.getLongValueByKey(KEY_PAGES_APP, 24L), 24),
                number(config.getLongValueByKey(KEY_API_KEY, 8L), 8),
                number(config.getLongValueByKey(KEY_MW_KEY, 16L), 16),
                number(config.getLongValueByKey(KEY_API_APP, 16L), 16),
                number(config.getLongValueByKey(KEY_RETRY, 5L), 5),
                parseList(config.getShortTextValueByKey(KEY_PROXIES, "127.0.0.1,::1")));
    }

    private static int number(Long value, int fallback) {
        if (value == null || value < 0 || value > 100000) {
            return fallback;
        }
        return value.intValue();
    }

    static List<String> parseList(String text) {
        if (text == null || text.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<String> out = new ArrayList<>();
        for (String part : text.split("[,;\\s]+")) {
            if (!part.isEmpty()) {
                out.add(part);
            }
        }
        return Collections.unmodifiableList(out);
    }
}
