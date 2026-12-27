package com.divudi.service.lab;

import com.divudi.core.data.lab.AnalyzerMessageStatus;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.RequestScoped;

/**
 * Keeps the raw message of one request: the id of the row and the counts of
 * the results. The receiving addresses call {@link #begin} after the login
 * check, the save points call {@link #resultSaved}, and {@link #finish} writes
 * the status.
 *
 * <p>Nothing here throws, and nothing here changes an answer: a failure to
 * write the row is written to the server log, without the content of the
 * message, and the work goes on. Without a call of {@link #begin} (a wrong
 * login, a message that is not saved) every other call does nothing.
 */
@RequestScoped
public class AnalyzerMessageRecorder {

    private static final Logger LOGGER = Logger.getLogger(AnalyzerMessageRecorder.class.getName());

    @EJB
    private AnalyzerMessageService analyzerMessageService;

    private boolean started;
    private boolean finished;
    private Long messageId;
    private int declared;
    private int received;
    private int saved;
    private String firstError;
    private boolean firstFault;
    private boolean noResultsExpected;

    /**
     * Saves the message. Call it after the login check, with a text that has
     * no login data. A failure is logged and the recorder goes on without a row.
     */
    public void begin(AnalyzerMessageDraft draft) {
        started = true;
        finished = false;
        messageId = null;
        declared = draft.resultCount == null ? 0 : draft.resultCount;
        received = 0;
        saved = 0;
        firstError = draft.errorText;
        firstFault = false;
        noResultsExpected = false;
        try {
            messageId = analyzerMessageService.saveReceived(draft);
        } catch (Throwable t) {
            logFailure("save", t);
            if (draft.body != null && isBodyDataError(t)) {
                // one more try with no body: the hash and the size stay.
                // Only for a data error: a missing table, a lost connection or a lock timeout
                // would make the result wait a second time for nothing.
                draft.errorText = "Body could not be stored; size " + draft.body.length();
                draft.body = null;
                firstError = draft.errorText;
                try {
                    messageId = analyzerMessageService.saveReceived(draft);
                } catch (Throwable t2) {
                    logFailure("save without body", t2);
                }
            }
        }
    }

    /**
     * True when the failure is about the data of the body (too long, a character
     * that the column cannot hold, a packet that is too large). The text of the
     * failure is only read here, never stored.
     */
    static boolean isBodyDataError(Throwable t) {
        int depth = 0;
        while (t != null && depth++ < 20) {
            if (t instanceof AnalyzerMessageSaveException) {
                return ((AnalyzerMessageSaveException) t).isBodyDataError();
            }
            if (t instanceof java.sql.SQLException) {
                java.sql.SQLException e = (java.sql.SQLException) t;
                String state = e.getSQLState();
                int code = e.getErrorCode();
                if ((state != null && state.startsWith("22")) || code == 1406 || code == 1366 || code == 1265
                        || code == 1292 || code == 1118 || code == 1153 || code == 1301) {
                    return true;
                }
            }
            String name = t.getClass().getName();
            if (name.endsWith("DataTruncation") || name.contains("PacketTooBig")) {
                return true;
            }
            t = t.getCause() == t ? null : t.getCause();
        }
        return false;
    }

    /** A JSON message (test_results, observation). */
    public void beginJson(AnalyzerMessageDraft d, String json) {
        beginPrepared(d, json == null ? 0 : json.length(), () -> AnalyzerMessageBody.forJson(json));
    }

    /** An HL7 message, decoded. */
    public void beginHl7(AnalyzerMessageDraft d, String text) {
        beginPrepared(d, text == null ? 0 : text.length(), () -> AnalyzerMessageBody.forHl7(text));
    }

    /** An ASTM message, decoded. */
    public void beginAstm(AnalyzerMessageDraft d, String text) {
        beginPrepared(d, text == null ? 0 : text.length(), () -> AnalyzerMessageBody.forAstm(text));
    }

    /** A plain text message (the sysmex address). */
    public void beginText(AnalyzerMessageDraft d, String text) {
        beginPrepared(d, text == null ? 0 : text.length(), () -> AnalyzerMessageBody.forText(text));
    }

    /** A message of the mwapi page: machine name and message. */
    public void beginMachineText(AnalyzerMessageDraft d, String machine, String msg) {
        beginPrepared(d, msg == null ? 0 : msg.length(), () -> AnalyzerMessageBody.forMachineText(machine, msg));
    }

    /**
     * The sender is known (the login is correct) but the body cannot be read:
     * a row with no body, status FAILED, and the size in the error text.
     */
    public void beginUnreadable(AnalyzerMessageDraft d, int size) {
        try {
            d.body = null;
            d.contentHash = null;
            d.status = AnalyzerMessageStatus.FAILED;
            d.errorText = "Body could not be read; size " + size;
        } catch (Throwable t) {
            logFailure("prepare", t);
        }
        begin(d);
    }

    private void beginPrepared(AnalyzerMessageDraft d, int size, java.util.function.Supplier<AnalyzerMessageBody.Prepared> prepare) {
        try {
            AnalyzerMessageBody.Prepared p = prepare.get();
            d.body = p.storedBody;
            d.contentHash = p.hash;
            if (d.messageId == null) {
                d.messageId = p.messageId;
            }
            if (d.analyzerText == null) {
                d.analyzerText = p.analyzerText;
            }
        } catch (Throwable t) {
            beginUnreadable(d, size);
            return;
        }
        begin(d);
    }

    /** True after {@link #begin} and before {@link #finish}. */
    public boolean isActive() {
        return started && !finished;
    }

    /** The number of results that the message holds, when it is known before the first save. */
    public void expectResults(int count) {
        if (isActive() && count > declared) {
            declared = count;
        }
    }

    /** The message holds no result (a calibration message): it ends PROCESSED with count 0. */
    public void expectNoResults() {
        noResultsExpected = true;
    }

    /** One result was tried. */
    public void resultReceived() {
        received++;
    }

    /** One result was saved. */
    public void resultSaved() {
        saved++;
    }

    /** The first fault or reason is kept; later ones are dropped. */
    public void fault(Throwable t) {
        if (t != null) {
            firstFault = true;
        }
        if (firstError == null && t != null) {
            firstError = AnalyzerMessageBody.errorTextOf(t);
        }
    }

    /** The first reason given in text from our own code (no values). */
    public void reason(String text) {
        if (firstError == null && text != null) {
            firstError = text;
        }
    }

    /** Writes the status. Safe to call many times; only the first call writes. */
    public void finish() {
        if (!isActive()) {
            return;
        }
        finished = true;
        if (messageId == null) {
            return;
        }
        try {
            int total = Math.max(declared, received);
            AnalyzerMessageStatus s = statusOf(total, saved, noResultsExpected, firstFault);
            String error = s == AnalyzerMessageStatus.PROCESSED ? firstError : errorTextOf(total, saved, firstError);
            analyzerMessageService.finish(messageId, s, error, total, saved);
        } catch (Throwable t) {
            logFailure("finish", t);
        }
    }

    /**
     * All received saved = PROCESSED; some = PARTIAL (also when a fault stopped
     * the loop after some saves); none = FAILED.
     */
    static AnalyzerMessageStatus statusOf(int total, int saved, boolean noResultsExpected, boolean fault) {
        if (noResultsExpected) {
            return fault ? AnalyzerMessageStatus.FAILED : AnalyzerMessageStatus.PROCESSED;
        }
        if (saved > 0) {
            return saved >= total && !fault ? AnalyzerMessageStatus.PROCESSED : AnalyzerMessageStatus.PARTIAL;
        }
        return AnalyzerMessageStatus.FAILED;
    }

    static String errorTextOf(int total, int saved, String firstError) {
        if (firstError != null) {
            return firstError;
        }
        if (total == 0) {
            return "No results in the message";
        }
        return "Not saved: " + (total - saved) + " of " + total;
    }

    private static void logFailure(String step, Throwable t) {
        try {
            // only the class of the failure: its text can hold values of the message
            LOGGER.log(Level.WARNING, "Analyzer message {0} failed: {1}",
                    new Object[]{step, t.getClass().getName()});
        } catch (Throwable ignored) {
            // nothing more can be done
        }
    }
}
