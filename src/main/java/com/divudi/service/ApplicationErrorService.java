package com.divudi.service;

import com.divudi.core.entity.ApplicationError;
import com.divudi.core.facade.ApplicationErrorFacade;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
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

    @EJB
    private ApplicationErrorFacade applicationErrorFacade;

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
                existing.setOccurrenceCount(existing.getOccurrenceCount() + 1);
                existing.setLastOccurredAt(now);
                // existing is managed in this transaction; the commit writes the change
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
