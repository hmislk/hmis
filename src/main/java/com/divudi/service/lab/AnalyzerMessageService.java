package com.divudi.service.lab;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.lab.AnalyzerMessageStatus;
import com.divudi.core.entity.lab.AnalyzerMessage;
import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.facade.AnalyzerMessageFacade;
import com.divudi.core.facade.DepartmentMachineFacade;
import com.divudi.core.facade.MachineFacade;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.ejb.Schedule;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.inject.Inject;

/**
 * Saves the raw messages of analyzers and middleware programs (issue 27236).
 *
 * <p>Both methods start their own transaction, so a row stays when the
 * processing of the results fails, and a failure here never touches a result.
 * The caller catches everything that these methods throw (a commit error comes
 * after the body of the method), writes one log line without the content of
 * the message, and goes on. The answer to the sender never changes.
 */
@Stateless
public class AnalyzerMessageService {

    public static final String KEY_RESEND_WINDOW = "Analyzer Message Resend Window in Minutes";
    public static final String KEY_RETENTION_MONTHS = "Analyzer Message Retention in Months";
    public static final long DEFAULT_RESEND_WINDOW_MINUTES = 10L;
    public static final int DEFAULT_RETENTION_MONTHS = 12;
    public static final int MAX_RETENTION_MONTHS = 1200;
    static final int PURGE_BATCH = 500;
    static final int PURGE_MAX_BATCHES = 200;

    private static final Logger LOGGER = Logger.getLogger(AnalyzerMessageService.class.getName());

    @EJB
    private AnalyzerMessageFacade analyzerMessageFacade;
    @EJB
    private DepartmentMachineFacade departmentMachineFacade;
    @EJB
    private MachineFacade machineFacade;
    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;

    /**
     * Saves the message with the status RECEIVED (or the status of the draft).
     * Marks it as a duplicate (link only; the status is set by
     * {@link #finish}) when the same message came before.
     *
     * @return the id of the new row
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public Long saveReceived(AnalyzerMessageDraft d) {
        Date now = new Date();
        AnalyzerMessage m = new AnalyzerMessage();
        m.setReceivedAt(now);
        m.setEndpoint(cut(d.endpoint, AnalyzerMessage.LEN_TEXT));
        m.setMessageType(cut(d.messageType, AnalyzerMessage.LEN_TEXT));
        m.setMessageId(cut(d.messageId, AnalyzerMessage.LEN_TEXT));
        m.setMessage(d.body);
        m.setAnalyzerText(cut(d.analyzerText, AnalyzerMessage.LEN_TEXT));
        m.setIpAddress(cut(d.ipAddress, 64));
        m.setContentHash(cut(d.contentHash, AnalyzerMessage.LEN_HASH));
        m.setStatus(d.status == null ? AnalyzerMessageStatus.RECEIVED : d.status);
        m.setErrorText(cut(d.errorText, AnalyzerMessage.LEN_ERROR_TEXT));
        m.setResultCount(d.resultCount);
        m.setTrustedTime(d.trustedTime);
        m.setWebUser(d.user);
        if (d.user != null) {
            m.setDepartment(d.user.getDepartment());
        }
        m.setDepartmentMachine(activeDepartmentMachine(d.departmentMachineId));
        m.setMachine(activeMachine(d.machineId));
        if (d.contentHash != null && d.user != null) {
            try {
                m.setDuplicateOf(findEarlier(d, now));
            } catch (RuntimeException e) {
                // the row must not be lost: it is saved with no link
                LOGGER.log(Level.WARNING, "Duplicate search of an analyzer message failed: {0}", e.getClass().getName());
            }
        }
        try {
            analyzerMessageFacade.create(m);
            // the id is needed by the caller before the commit
            analyzerMessageFacade.flush();
        } catch (AnalyzerMessageSaveException e) {
            throw e;
        } catch (RuntimeException e) {
            // the text of a database error can have a part of the message: only the class names leave the method
            throw new AnalyzerMessageSaveException("save", e);
        }
        return m.getId();
    }

    /**
     * Writes the result of the processing into the row. A message that is a
     * duplicate and has no failure gets the status DUPLICATE; if it failed, the
     * status stays PARTIAL or FAILED and the link stays.
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void finish(Long id, AnalyzerMessageStatus status, String errorText, Integer resultCount, Integer savedCount) {
        AnalyzerMessage m = analyzerMessageFacade.find(id);
        if (m == null) {
            return;
        }
        AnalyzerMessageStatus s = status;
        if (s == AnalyzerMessageStatus.PROCESSED && m.getDuplicateOf() != null) {
            s = AnalyzerMessageStatus.DUPLICATE;
        }
        m.setStatus(s);
        m.setErrorText(cut(errorText, AnalyzerMessage.LEN_ERROR_TEXT));
        if (resultCount != null) {
            m.setResultCount(resultCount);
        }
        m.setSavedCount(savedCount);
        try {
            analyzerMessageFacade.edit(m);
        } catch (AnalyzerMessageSaveException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new AnalyzerMessageSaveException("finish", e);
        }
    }

    /**
     * The first earlier row of the same hash, endpoint, user and analyzer text
     * whose status is PROCESSED (or DUPLICATE: then its first one). With a
     * trusted time there is no time limit; else the earlier row must be inside
     * the resend window.
     */
    private AnalyzerMessage findEarlier(AnalyzerMessageDraft d, Date now) {
        Map<String, Object> p = new HashMap<>();
        StringBuilder j = new StringBuilder("select m from AnalyzerMessage m"
                + " where m.contentHash=:h and m.endpoint=:e and m.webUser=:u"
                + " and m.status in :st");
        p.put("h", d.contentHash);
        p.put("e", cut(d.endpoint, AnalyzerMessage.LEN_TEXT));
        p.put("u", d.user);
        p.put("st", Arrays.asList(AnalyzerMessageStatus.PROCESSED, AnalyzerMessageStatus.DUPLICATE));
        String a = cut(d.analyzerText, AnalyzerMessage.LEN_TEXT);
        if (a == null) {
            j.append(" and m.analyzerText is null");
        } else {
            j.append(" and m.analyzerText=:a");
            p.put("a", a);
        }
        if (!d.trustedTime) {
            j.append(" and m.receivedAt>=:since");
            p.put("since", new Date(now.getTime() - resendWindowMinutes() * 60_000L));
        }
        j.append(" order by m.id");
        // both reads in their own transaction: a fault must not mark this one for rollback
        Long earlierId = analyzerMessageFacade.findEarlierId(j.toString(), p);
        return earlierId == null ? null : analyzerMessageFacade.findInNewTransaction(earlierId);
    }

    protected long resendWindowMinutes() {
        Long v = configOptionApplicationController == null ? null
                : configOptionApplicationController.getLongValueByKey(KEY_RESEND_WINDOW, DEFAULT_RESEND_WINDOW_MINUTES);
        return v == null || v <= 0 ? DEFAULT_RESEND_WINDOW_MINUTES : v;
    }

    protected int retentionMonths() {
        Long v = configOptionApplicationController == null ? null
                : configOptionApplicationController.getLongValueByKey(KEY_RETENTION_MONTHS, (long) DEFAULT_RETENTION_MONTHS);
        return retentionMonthsOf(v);
    }

    /** An empty, zero or negative setting works as 12 months. */
    public static int retentionMonthsOf(Long setting) {
        if (setting == null || setting <= 0) {
            return DEFAULT_RETENTION_MONTHS;
        }
        // a larger number must never delete earlier than the setting says
        return setting > MAX_RETENTION_MONTHS ? MAX_RETENTION_MONTHS : setting.intValue();
    }

    public static Date cutoffOf(Date now, int months) {
        Calendar c = Calendar.getInstance();
        c.setTime(now);
        c.add(Calendar.MONTH, -months);
        return c.getTime();
    }

    private DepartmentMachine activeDepartmentMachine(String id) {
        Long key = idOf(id);
        if (key == null) {
            return null;
        }
        DepartmentMachine dm = departmentMachineFacade.find(key);
        return dm == null || dm.isRetired() ? null : dm;
    }

    private Machine activeMachine(String id) {
        Long key = idOf(id);
        if (key == null) {
            return null;
        }
        Machine m = machineFacade.find(key);
        return m == null || m.isRetired() ? null : m;
    }

    private static Long idOf(String text) {
        if (text == null) {
            return null;
        }
        try {
            return Long.valueOf(text.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    /**
     * Nightly: empties the text of the messages that are older than the
     * retention setting. The header, the hash and the status stay. Batches of
     * 500 rows, each in its own transaction; a night does at most 200 batches.
     */
    @Schedule(hour = "3", minute = "20", second = "0", persistent = false)
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public void purgeOldBodies() {
        try {
            purgeBodiesBefore(cutoffOf(new Date(), retentionMonths()));
        } catch (Throwable t) {
            try {
                LOGGER.log(Level.WARNING, "Clearing old analyzer message texts failed; will retry tomorrow", t);
            } catch (Throwable ignored) {
                // nothing more can be done
            }
        }
    }

    /** @return the number of rows emptied */
    protected int purgeBodiesBefore(Date cutoff) {
        int total = 0;
        for (int i = 0; i < PURGE_MAX_BATCHES; i++) {
            int n = analyzerMessageFacade.clearBodiesBefore(cutoff, PURGE_BATCH);
            total += n;
            if (n < PURGE_BATCH) {
                break;
            }
        }
        return total;
    }
}
