package com.divudi.core.util;

import com.divudi.core.entity.Sms;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Sends a list of SMS that are already saved, one by one, and counts the results (#27066).
 * Each SMS must be saved with sentSuccessfully = false before this runs. If the run stops
 * part-way, the rows not reached stay "failed", so the Failed SMS report lists them and
 * staff can send them again.
 */
public final class SmsBatchSender {

    private SmsBatchSender() {
    }

    /** Makes a new SMS row ready to save: not sent yet, so it shows in the Failed SMS report. */
    public static void markUnsent(Sms sms) {
        sms.setSentSuccessfully(false);
    }

    /**
     * Sends each SMS and saves its result. An error on one SMS counts as failed and
     * the loop goes on with the next one.
     */
    public static SmsSendSummary sendAll(List<Sms> prepared, Function<Sms, Boolean> sender,
            Consumer<Sms> saver, SmsSendSummary summary) {
        if (prepared == null) {
            return summary;
        }
        for (Sms sms : prepared) {
            Boolean result;
            try {
                result = sender.apply(sms);
            } catch (RuntimeException ex) {
                result = false;
            }
            summary.add(result);
            sms.setSentSuccessfully(Boolean.TRUE.equals(result));
            try {
                saver.accept(sms);
            } catch (RuntimeException ex) {
                // The row keeps its earlier result; the page count is still right.
            }
        }
        return summary;
    }
}
