package com.divudi.core.util;

/**
 * Counts the results of a loop that sends SMS to many patients, and shows how many were
 * sent and how many failed (#27089).
 */
public class SmsSendSummary {

    private int sent;
    private int failed;

    /** Adds one result. A missing result counts as failed. */
    public void add(Boolean result) {
        if (Boolean.TRUE.equals(result)) {
            sent++;
        } else {
            failed++;
        }
    }

    public int getSent() {
        return sent;
    }

    public int getFailed() {
        return failed;
    }

    /** The text for the page. The label names the group, for example "SMS to all Patients". */
    public String getMessage(String label) {
        if (sent == 0 && failed == 0) {
            return label + ": no SMS was sent. No booking needed an SMS, or no phone number was found.";
        }
        if (failed == 0) {
            return label + ": " + sent + " sent.";
        }
        return label + ": " + sent + " sent, " + failed + " failed.";
    }

    /** Shows the text on the page: as an error when no SMS was sent or any SMS failed. */
    public void report(String label) {
        String message = getMessage(label);
        if (failed == 0 && sent > 0) {
            JsfUtil.addSuccessMessage(message);
        } else {
            JsfUtil.addErrorMessage(message);
        }
    }
}
