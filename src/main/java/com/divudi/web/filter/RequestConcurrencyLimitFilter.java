package com.divudi.web.filter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.servlet.AsyncEvent;
import javax.servlet.AsyncListener;
import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

/**
 * Limits how many requests may run at the same time for one browser session,
 * one API key, one client address and the whole application. A request over a
 * limit is turned away at once with a short response, before any work is
 * done. The request is classified from its path and headers only: the filter
 * never reads request parameters or the request body.
 *
 * With "Request Limiter - Reject Excess Requests" off, the filter only logs
 * what it would have turned away.
 */
public class RequestConcurrencyLimitFilter implements Filter {

    private static final Logger LOGGER = Logger.getLogger(RequestConcurrencyLimitFilter.class.getName());

    /** Session attribute holding the login name, set after a successful login. */
    public static final String USER_ATTRIBUTE = "hmis.limiter.user";

    private static final String[] MIDDLEWARE_PREFIXES = {"/api/limsmw/", "/api/lims/", "/api/middleware/"};
    private static final String[] STATIC_EXTENSIONS = {".css", ".js", ".png", ".jpg", ".jpeg", ".gif", ".svg",
        ".ico", ".woff", ".woff2", ".ttf", ".eot", ".map"};
    private static final long WARN_PER_KEY_MILLIS = 60_000L;
    private static final int WARN_PER_MINUTE = 20;
    private static final long HIGH_WATER_MILLIS = 300_000L;

    private final RequestLimiterSettings settings = new RequestLimiterSettings();
    private final InFlightLimiter pages = new InFlightLimiter();
    private final InFlightLimiter apis = new InFlightLimiter();
    private final ConcurrentHashMap<String, Long> lastWarnByKey = new ConcurrentHashMap<>();
    private final AtomicLong warnWindowStart = new AtomicLong();
    private final AtomicInteger warnInWindow = new AtomicInteger();
    private final AtomicLong refusedSincePeriod = new AtomicLong();
    private final AtomicLong periodStart = new AtomicLong(System.currentTimeMillis());

    @Override
    public void init(FilterConfig filterConfig) {
    }

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain) throws IOException, ServletException {
        if (!(req instanceof HttpServletRequest) || !(res instanceof HttpServletResponse)) {
            chain.doFilter(req, res);
            return;
        }
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;
        RequestLimiterSettings.Snapshot cfg = null;
        String path = null;
        boolean exempt = true;
        try {
            cfg = settings.get();
            path = pathOf(request);
            exempt = isExempt(request, path);
        } catch (RuntimeException e) {
            // Fail open: a failure of the limiter itself never stops a request
            LOGGER.log(Level.WARNING, "Request limiter check failed; request let through", e);
            exempt = true;
        }
        if (exempt) {
            // The chain runs once, outside the limiter's own try block
            chain.doFilter(req, res);
            return;
        }

        boolean api = path.startsWith("/api/");
        InFlightLimiter limiter = api ? apis : pages;
        String key = null;
        int keyMax = 0;
        int poolMax = 0;
        String kind = null;
        boolean classified = false;
        try {
            if (api) {
                key = apiKey(request, cfg);
                boolean middleware = isMiddleware(path);
                keyMax = middleware ? cfg.middlewareKey : cfg.apiKey;
                poolMax = cfg.apiApp;
                kind = middleware ? "middleware" : "api";
            } else {
                HttpSession session = request.getSession(false);
                if (session != null) {
                    key = "s:" + session.getId();
                    keyMax = cfg.perSession;
                    kind = "session";
                } else {
                    key = "ip:" + clientIp(request, cfg);
                    keyMax = cfg.perClient;
                    kind = "client";
                }
                poolMax = cfg.pagesApp;
            }
            classified = true;
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "Request limiter classification failed; request let through", e);
        }
        if (!classified) {
            chain.doFilter(req, res);
            return;
        }

        boolean enforcePool = cfg.rejectExcess && cfg.rejectAtApplicationLimit;
        InFlightLimiter.Result result = limiter.tryAcquire(key, keyMax, poolMax, enforcePool);
        if (result == InFlightLimiter.Result.KEY_LIMIT || result == InFlightLimiter.Result.POOL_LIMIT) {
            boolean poolHit = result == InFlightLimiter.Result.POOL_LIMIT;
            try {
                logRefusal(request, key, kind, poolHit, cfg.rejectExcess);
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "Request limiter logging failed", e);
            }
            if (cfg.rejectExcess) {
                reject(request, response, path, api, poolHit, poolHit ? "application" : kind, cfg.retryAfterSeconds);
                return;
            }
            chain.doFilter(req, res);
            return;
        }

        Release release = new Release(limiter, key);
        boolean handedOver = false;
        try {
            if (result == InFlightLimiter.Result.ACQUIRED_OVER_POOL_LIMIT) {
                // Application ceiling is in log-only mode: count it, log it, let it run
                try {
                    logRefusal(request, key, kind, true, false);
                } catch (RuntimeException e) {
                    LOGGER.log(Level.WARNING, "Request limiter logging failed", e);
                }
            }
            chain.doFilter(req, res);
            if (request.isAsyncStarted()) {
                try {
                    request.getAsyncContext().addListener(release);
                    handedOver = true;
                } catch (IllegalStateException e) {
                    // The async work already ended: release below
                }
            }
        } finally {
            if (!handedOver) {
                release.run();
            }
            maybeLogHighWater();
        }
    }

    /** Releases the count taken at acquire time, once only. */
    private static final class Release implements AsyncListener {

        private final InFlightLimiter limiter;
        private final String key;
        private final AtomicBoolean done = new AtomicBoolean();

        Release(InFlightLimiter limiter, String key) {
            this.limiter = limiter;
            this.key = key;
        }

        void run() {
            if (done.compareAndSet(false, true)) {
                limiter.release(key);
            }
        }

        @Override
        public void onComplete(AsyncEvent event) {
            run();
        }

        @Override
        public void onTimeout(AsyncEvent event) {
            run();
        }

        @Override
        public void onError(AsyncEvent event) {
            run();
        }

        @Override
        public void onStartAsync(AsyncEvent event) {
            // The listener must stay on the new async cycle
            try {
                event.getAsyncContext().addListener(this);
            } catch (IllegalStateException e) {
                run();
            }
        }
    }

    static String pathOf(HttpServletRequest request) {
        String path = request.getServletPath() + (request.getPathInfo() == null ? "" : request.getPathInfo());
        int semicolon = path.indexOf(';');
        return semicolon >= 0 ? path.substring(0, semicolon) : path;
    }

    static boolean isExempt(HttpServletRequest request, String path) {
        String method = request.getMethod();
        if ("HEAD".equals(method) || "OPTIONS".equals(method)) {
            return true;
        }
        String upgrade = request.getHeader("Upgrade");
        if (upgrade != null && upgrade.equalsIgnoreCase("websocket")) {
            return true;
        }
        if (path.startsWith("/javax.faces.resource/") || path.startsWith("/resources/")
                || path.startsWith("/omnifaces.push/") || path.startsWith("/ws/") || path.startsWith("/image")) {
            return true;
        }
        if (path.startsWith("/api/")) {
            // API paths are always counted, whatever their suffix
            return false;
        }
        String lower = path.toLowerCase(Locale.ROOT);
        for (String ext : STATIC_EXTENSIONS) {
            if (lower.endsWith(ext)) {
                return true;
            }
        }
        return false;
    }

    static boolean isMiddleware(String path) {
        for (String prefix : MIDDLEWARE_PREFIXES) {
            if (path.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    static boolean isAjax(HttpServletRequest request) {
        String faces = request.getHeader("Faces-Request");
        return faces != null && faces.toLowerCase(Locale.ROOT).contains("partial/ajax");
    }

    private static final String[] KEY_HEADERS = {"Finance", "Token", "Config", "FHIR", "Authorization"};

    private static String apiKey(HttpServletRequest request, RequestLimiterSettings.Snapshot cfg) {
        for (String header : KEY_HEADERS) {
            String value = request.getHeader(header);
            if (value != null && !value.isEmpty()) {
                return "api:" + sha256(header + "|" + value);
            }
        }
        return "apiip:" + clientIp(request, cfg);
    }

    static String clientIp(HttpServletRequest request, RequestLimiterSettings.Snapshot cfg) {
        String remote = request.getRemoteAddr();
        if (remote != null && cfg.trustedProxies.contains(remote)) {
            String forwarded = request.getHeader("X-Real-IP");
            if (forwarded != null) {
                forwarded = forwarded.trim();
                if (!forwarded.isEmpty() && forwarded.length() <= 45) {
                    return forwarded;
                }
            }
        }
        return remote == null ? "unknown" : remote;
    }

    static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private void reject(HttpServletRequest request, HttpServletResponse response, String path, boolean api,
            boolean poolHit, String limitedBy, int retryAfter) throws IOException {
        if (response.isCommitted()) {
            return;
        }
        int status = poolHit ? HttpServletResponse.SC_SERVICE_UNAVAILABLE : 429;
        response.reset();
        response.setStatus(status);
        response.setHeader("Retry-After", String.valueOf(retryAfter));
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-HMIS-Limited", limitedBy);
        if (api) {
            byte[] body = ("{\"status\":\"error\",\"code\":" + status
                    + ",\"message\":\"Too many requests. Try again later.\"}").getBytes(StandardCharsets.UTF_8);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.setContentLength(body.length);
            response.getOutputStream().write(body);
        } else if (isAjax(request)) {
            response.setContentLength(0);
        } else {
            String link = escapeHtml(request.getRequestURI());
            byte[] body = ("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><title>Please wait</title></head><body>"
                    + "<p>The system is busy with your earlier requests. Please wait a few seconds.</p>"
                    + "<p><a href=\"" + link + "\">Reload this page</a></p></body></html>")
                    .getBytes(StandardCharsets.UTF_8);
            response.setContentType("text/html");
            response.setCharacterEncoding("UTF-8");
            response.setContentLength(body.length);
            response.getOutputStream().write(body);
        }
        response.flushBuffer();
    }

    private static String escapeHtml(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private void logRefusal(HttpServletRequest request, String key, String kind, boolean poolHit, boolean enforced) {
        refusedSincePeriod.incrementAndGet();
        long now = System.currentTimeMillis();
        String hash = sha256(key).substring(0, 12);
        Long last = lastWarnByKey.get(hash);
        if (last != null && now - last < WARN_PER_KEY_MILLIS) {
            return;
        }
        long windowStart = warnWindowStart.get();
        if (now - windowStart >= 60_000L && warnWindowStart.compareAndSet(windowStart, now)) {
            warnInWindow.set(0);
        }
        if (warnInWindow.incrementAndGet() > WARN_PER_MINUTE) {
            return;
        }
        if (lastWarnByKey.size() > 5000) {
            lastWarnByKey.clear();
        }
        lastWarnByKey.put(hash, now);
        String user = null;
        HttpSession session = request.getSession(false);
        if (session != null) {
            try {
                Object attribute = session.getAttribute(USER_ATTRIBUTE);
                user = attribute == null ? null : String.valueOf(attribute);
            } catch (IllegalStateException e) {
                // The session was invalidated meanwhile: log without a user name
            }
        }
        LOGGER.log(Level.WARNING, "Request limiter {0}: limit by {1}, key {2}, user {3}, method {4}, path {5}",
                new Object[]{enforced ? "refused a request" : "would refuse a request (log only)",
                    poolHit ? "application" : kind, hash, user == null ? "-" : user,
                    request.getMethod(), safePath(request)});
    }

    private static String safePath(HttpServletRequest request) {
        String path = pathOf(request).replaceAll("\\p{Cntrl}", "_");
        return path.length() > 200 ? path.substring(0, 200) : path;
    }

    private void maybeLogHighWater() {
        long now = System.currentTimeMillis();
        long start = periodStart.get();
        if (now - start < HIGH_WATER_MILLIS || !periodStart.compareAndSet(start, now)) {
            return;
        }
        int pageHigh = pages.takeHighWater();
        int apiHigh = apis.takeHighWater();
        long refused = refusedSincePeriod.getAndSet(0);
        if (refused > 0 || pageHigh >= 12 || apiHigh >= 8) {
            LOGGER.log(Level.INFO,
                    "Request limiter, last 5 minutes: highest page requests running {0}, highest API requests running {1}, requests over a limit {2}",
                    new Object[]{pageHigh, apiHigh, refused});
        }
    }

    @Override
    public void destroy() {
    }
}
