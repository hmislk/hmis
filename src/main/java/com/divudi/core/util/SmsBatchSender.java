package com.divudi.core.util;

import com.divudi.core.data.MessageType;
import com.divudi.core.entity.Sms;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Sends a list of SMS that are already saved, one by one, and counts the results (#27066).
 * Each SMS is saved as queued (pending = true) and not sent (sentSuccessfully = false)
 * before this runs. If the run stops part-way, the rows not reached stay queued, so the
 * Failed SMS report lists them and staff can send them again once the run is clearly dead.
 * A sender must claim a row (pending true to false, with the claim time) before it sends,
 * so only one sender sends a row. The result is written after the send; if that write
 * fails, the gateway answer still counts and the failure is logged.
 */
public final class SmsBatchSender {

    /** A queued row, or an in-flight row whose send started this long ago, is treated as left by a dead run. */
    public static final long STALE_MINUTES = 10;

    private SmsBatchSender() {
    }

    /** Makes a new SMS row ready to save: queued and not sent, so it shows in the Failed SMS report. */
    public static void markQueued(Sms sms) {
        sms.setSentSuccessfully(false);
        sms.setPending(true);
    }

    /**
     * Sends each claimed SMS and saves its result. A row that cannot be claimed is skipped:
     * another sender has it. An error on one SMS counts as failed and the loop goes on.
     * A failed result save never changes the gateway answer: an accepted SMS stays counted
     * and marked as sent.
     */
    public static SmsSendSummary sendAll(List<Sms> prepared, Predicate<Sms> claimer,
            Function<Sms, Boolean> sender, Consumer<Sms> saver, SmsSendSummary summary) {
        if (prepared == null) {
            return summary;
        }
        for (Sms sms : prepared) {
            boolean claimed;
            try {
                claimed = claimer.test(sms);
            } catch (RuntimeException ex) {
                Logger.getLogger(SmsBatchSender.class.getName()).log(Level.SEVERE, "SMS claim failed", ex);
                summary.add(false);
                continue;
            }
            if (!claimed) {
                continue;
            }
            Boolean result;
            try {
                result = sender.apply(sms);
            } catch (RuntimeException ex) {
                result = false;
            }
            boolean ok = Boolean.TRUE.equals(result);
            summary.add(ok);
            sms.setPending(false);
            sms.setSentSuccessfully(ok);
            if (ok) {
                sms.setSentAt(new Date());
            } else {
                sms.setSendingFailed(true);
            }
            try {
                saver.accept(sms);
            } catch (RuntimeException ex) {
                Logger.getLogger(SmsBatchSender.class.getName()).log(Level.SEVERE,
                        "SMS result not saved for SMS " + sms.getId(), ex);
            }
        }
        return summary;
    }

    /**
     * Why the Failed SMS report must not resend this row now, or null when it may be resent.
     * A row that is already sent is refused. A time-change row that is still queued, or is
     * being sent, is refused for STALE_MINUTES. The time counts from the claim of the row
     * (sendingStartedAt), or from creation when the row was never claimed. A failed row is
     * complete and may be resent at once.
     */
    public static String resendBlockReason(Sms sms, Date now) {
        if (Boolean.TRUE.equals(sms.getSentSuccessfully())) {
            return "This SMS was already sent. Nothing was sent again.";
        }
        Date since = sms.getSendingStartedAt() != null ? sms.getSendingStartedAt() : sms.getCreatedAt();
        if (sms.getSmsType() == MessageType.ChannelTimeDateChange && since != null
                && now.getTime() - since.getTime() < STALE_MINUTES * 60_000L) {
            boolean queued = sms.isPending();
            boolean inFlight = !sms.isPending() && !Boolean.TRUE.equals(sms.getSendingFailed());
            if (queued || inFlight) {
                return "This SMS is still being sent. Try again in " + STALE_MINUTES + " minutes.";
            }
        }
        return null;
    }
}
