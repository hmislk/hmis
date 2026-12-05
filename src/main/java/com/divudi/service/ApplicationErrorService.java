package com.divudi.service;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.entity.AppEmail;
import com.divudi.core.entity.ApplicationError;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.ApplicationErrorFacade;
import com.divudi.core.facade.EmailFacade;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.ejb.Schedule;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.inject.Inject;
import javax.persistence.TemporalType;

/**
 * Saves errors shown on the general error page (issue #26396). A failed save
 * never throws: the error page must show as before.
 */
@Stateless
public class ApplicationErrorService {

    private static final Logger LOGGER = Logger.getLogger(ApplicationErrorService.class.getName());

    /** Same user, page and exception inside this window count as one record. */
    public static final long REPEAT_WINDOW_MILLIS = 60_000L;

    /** At most one support email in this time, for the whole application. */
    public static final long EMAIL_INTERVAL_MILLIS = 60_000L;

    /** Shared by all bean instances of this server. */
    private static final AtomicLong LAST_EMAIL_QUEUED_AT = new AtomicLong(Long.MIN_VALUE);

    @EJB
    private ApplicationErrorFacade applicationErrorFacade;
    @EJB
    private EmailFacade emailFacade;
    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;

    /** Config key (short text, application scope) for the support address. Blank means no email. */
    public static final String SUPPORT_EMAIL_KEY = "Error Report - Support Email Address";

    /**
     * Saves the error, or counts it on an existing row when the same user, page
     * and exception type occurred within the last 60 seconds.
     *
     * @return the reference number, or null when the save failed
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public String saveError(ApplicationError error) {
        try {
            if (error == null) {
                return null;
            }
            Date now = error.getErrorTime() != null ? error.getErrorTime() : new Date();
            error.setErrorTime(now);
            error.setLastOccurredAt(now);
            truncateColumns(error);

            ApplicationError existing = findRecentRepeat(error, now);
            if (existing != null) {
                // atomic bulk update; the managed copy is not modified, so the commit does not overwrite the count
                applicationErrorFacade.incrementOccurrence(existing.getId(), now);
                return existing.getReferenceNo();
            }

            applicationErrorFacade.create(error);
            applicationErrorFacade.flush();
            error.setReferenceNo(formatReferenceNo(currentYear(now), error.getId()));
            return error.getReferenceNo();
        } catch (Throwable t) {
            try {
                LOGGER.log(Level.WARNING, "Could not save application error", t);
            } catch (Throwable ignored) {
                // nothing more can be done
            }
            return null;
        }
    }

    private ApplicationError findRecentRepeat(ApplicationError error, Date now) {
        Date since = new Date(now.getTime() - REPEAT_WINDOW_MILLIS);
        Map<String, Object> params = new HashMap<>();
        StringBuilder jpql = new StringBuilder("select e from ApplicationError e where e.lastOccurredAt > :since");
        params.put("since", since);
        if (error.getWebUser() != null) {
            jpql.append(" and e.webUser = :wu");
            params.put("wu", error.getWebUser());
        } else {
            jpql.append(" and e.webUser is null");
        }
        if (error.getRequestUri() != null) {
            jpql.append(" and e.requestUri = :uri");
            params.put("uri", error.getRequestUri());
        } else {
            jpql.append(" and e.requestUri is null");
        }
        if (error.getExceptionType() != null) {
            jpql.append(" and e.exceptionType = :et");
            params.put("et", error.getExceptionType());
        } else {
            jpql.append(" and e.exceptionType is null");
        }
        jpql.append(" order by e.lastOccurredAt desc");
        Map<String, TemporalType> temporal = new HashMap<>();
        temporal.put("since", TemporalType.TIMESTAMP);
        return applicationErrorFacade.findByJpql(jpql.toString(), params, temporal).stream().findFirst().orElse(null);
    }

    /** Maximum length kept from the "what were you doing" note. */
    public static final int MAX_NOTE_LENGTH = 2000;
    /** Error records are kept this many months. */
    public static final int RETENTION_MONTHS = 12;

    /**
     * Marks the error with this reference number as reported by the user and
     * stores the optional note. Never throws.
     *
     * @param loggedUser the user of the current session, or null when none
     * @return true when the record was updated
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ReportResult reportError(String referenceNo, String note, WebUser loggedUser) {
        try {
            if (referenceNo == null || referenceNo.trim().isEmpty()) {
                return ReportResult.FAILED;
            }
            Map<String, Object> params = new HashMap<>();
            params.put("ref", referenceNo.trim());
            ApplicationError e = applicationErrorFacade.findFirstByJpql(
                    "select e from ApplicationError e where e.referenceNo = :ref", params);
            if (e == null) {
                return ReportResult.FAILED;
            }
            if (!mayReport(e.getWebUser(), loggedUser)) {
                return ReportResult.FAILED;
            }
            int rows = applicationErrorFacade.markReported(referenceNo.trim(), cleanNote(note), new Date());
            return rows > 0 ? ReportResult.REPORTED : ReportResult.ALREADY_REPORTED;
        } catch (Throwable t) {
            try {
                LOGGER.log(Level.WARNING, "Could not mark application error as reported", t);
            } catch (Throwable ignored) {
                // nothing more can be done
            }
            return ReportResult.FAILED;
        }
    }

    /**
     * Saves (in its own transaction) one pending email to the support address
     * that names the reference number only. The caller sends it after this
     * method returns, so the row is committed before the async send runs.
     * Returns the email, or null when none was saved. Does nothing when the config key is blank or not an address. Never
     * throws: a failed email must not break the error page or the report.
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public AppEmail queueSupportEmail(String referenceNo) {
        boolean claimed = false;
        long claimedAt = 0L;
        long previous = Long.MIN_VALUE;
        try {
            String to = configOptionApplicationController.getShortTextValueByKeyReadOnly(SUPPORT_EMAIL_KEY, "");
            if (!isUsableAddress(to) || referenceNo == null || referenceNo.trim().isEmpty()) {
                return null;
            }
            claimedAt = System.currentTimeMillis();
            previous = LAST_EMAIL_QUEUED_AT.get();
            if (!tryClaimEmailSlot(LAST_EMAIL_QUEUED_AT, claimedAt)) {
                LOGGER.log(Level.INFO, "Support email not queued: the limit of one per {0} seconds is reached", EMAIL_INTERVAL_MILLIS / 1000);
                return null;
            }
            claimed = true;
            AppEmail email = new AppEmail();
            email.setCreatedAt(new Date());
            email.setReceipientEmail(to.trim());
            email.setMessageSubject(supportEmailSubject(referenceNo));
            email.setMessageBody(supportEmailBody(referenceNo));
            email.setSentSuccessfully(false);
            email.setPending(true);
            emailFacade.create(email);
            return email;
        } catch (Throwable t) {
            if (claimed) {
                releaseEmailSlot(LAST_EMAIL_QUEUED_AT, claimedAt, previous);
            }
            try {
                LOGGER.log(Level.WARNING, "Could not queue the support email for an error report", t);
            } catch (Throwable ignored) {
                // nothing more can be done
            }
            return null;
        }
    }

    /** True when an email may be queued at nowMillis, given the time of the last one. */
    static boolean isEmailAllowed(long nowMillis, long lastMillis) {
        return lastMillis == Long.MIN_VALUE || nowMillis - lastMillis >= EMAIL_INTERVAL_MILLIS || nowMillis < lastMillis;
    }

    /** Takes the slot with compareAndSet; only one of many concurrent callers wins. */
    static boolean tryClaimEmailSlot(AtomicLong last, long nowMillis) {
        long prev = last.get();
        return isEmailAllowed(nowMillis, prev) && last.compareAndSet(prev, nowMillis);
    }

    /** Gives the slot back when the email was not saved; does nothing if a later claim replaced it. */
    static void releaseEmailSlot(AtomicLong last, long claimedAt, long previous) {
        last.compareAndSet(claimedAt, previous);
    }

    /** One address, no spaces, no line breaks or separators (blocks header injection). */
    public static boolean isUsableAddress(String address) {
        if (address == null) {
            return false;
        }
        String a = address.trim();
        return a.matches("[^\\s@,;<>\"]+@[^\\s@,;<>\"]+\\.[^\\s@,;<>\"]+");
    }

    public static String supportEmailSubject(String referenceNo) {
        return "HMIS error report " + referenceNo;
    }

    public static String supportEmailBody(String referenceNo) {
        return "<p>A user reported an error in the HMIS.</p>"
                + "<p>Reference number: <b>" + escapeHtml(referenceNo.trim()) + "</b></p>"
                + "<p>Open Administration &gt; Error Log and search for this reference number.</p>";
    }

    private static String escapeHtml(String v) {
        return v.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    public enum ReportResult { REPORTED, ALREADY_REPORTED, FAILED }

    /** Session key for the set of reference numbers this browser session was shown. */
    public static final String SESSION_REFS_KEY = "hmisErrorRefs";

    /** Adds a reference number to the session set (created when missing). */
    public static void addSessionRef(java.util.Map<String, Object> sessionMap, String ref) {
        if (sessionMap == null || ref == null) {
            return;
        }
        Object o = sessionMap.get(SESSION_REFS_KEY);
        java.util.Set<String> refs;
        if (o instanceof java.util.Set) {
            @SuppressWarnings("unchecked")
            java.util.Set<String> existing = (java.util.Set<String>) o;
            refs = existing;
        } else {
            refs = java.util.Collections.synchronizedSet(new java.util.HashSet<String>());
            sessionMap.put(SESSION_REFS_KEY, refs);
        }
        refs.add(ref);
    }

    /** True when this session was shown the reference number. */
    public static boolean sessionHasRef(java.util.Map<String, Object> sessionMap, String ref) {
        if (sessionMap == null || ref == null) {
            return false;
        }
        Object o = sessionMap.get(SESSION_REFS_KEY);
        return o instanceof java.util.Set && ((java.util.Set<?>) o).contains(ref);
    }

    /** A record with an owner can be reported only by that owner; a record with no owner by anyone. */
    public static boolean mayReport(WebUser owner, WebUser requestUser) {
        if (owner == null) {
            return true;
        }
        return requestUser != null && requestUser.getId() != null
                && requestUser.getId().equals(owner.getId());
    }

    public static String cleanNote(String note) {
        if (note == null) {
            return null;
        }
        String t = note.trim();
        if (t.isEmpty()) {
            return null;
        }
        return truncate(t, MAX_NOTE_LENGTH);
    }

    /** Nightly: deletes error records whose last occurrence is older than the retention period (12 months since lastOccurredAt). Touches no other table. */
    @Schedule(hour = "2", minute = "40", second = "0", persistent = false)
    public void purgeOldErrors() {
        try {
            Calendar c = Calendar.getInstance();
            c.add(Calendar.MONTH, -RETENTION_MONTHS);
            applicationErrorFacade.deleteErrorsBefore(c.getTime());
        } catch (Throwable t) {
            try {
                LOGGER.log(Level.WARNING, "Purging old application errors failed; will retry tomorrow", t);
            } catch (Throwable ignored) {
                // nothing more can be done
            }
        }
    }

    public static String formatReferenceNo(int year, long id) {
        return String.format("ERR-%04d-%06d", year, id);
    }

    public static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private static int currentYear(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        return c.get(Calendar.YEAR);
    }

    private static void truncateColumns(ApplicationError e) {
        e.setRequestUri(truncate(e.getRequestUri(), ApplicationError.LEN_REQUEST_URI));
        e.setStatusCode(truncate(e.getStatusCode(), ApplicationError.LEN_STATUS_CODE));
        e.setExceptionType(truncate(e.getExceptionType(), ApplicationError.LEN_EXCEPTION_TYPE));
        e.setUserAgent(truncate(e.getUserAgent(), ApplicationError.LEN_USER_AGENT));
    }
}
