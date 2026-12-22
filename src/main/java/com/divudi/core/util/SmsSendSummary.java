package com.divudi.core.util;

/**
 * Counts the results of a loop that sends SMS to many patients, and shows how many were
 * sent, how many failed and how many bookings had no phone number (#27089).
 */
public class SmsSendSummary {

    private int sent;
    private int failed;
    private int noPhone;

    /** True for null, empty and spaces-only numbers. */
    public static boolean isBlank(String number) {
        return number == null || number.trim().isEmpty();
    }

    /** Adds one result. A missing result counts as failed. */
    public void add(Boolean result) {
        if (Boolean.TRUE.equals(result)) {
            sent++;
        } else {
            failed++;
        }
    }

    /** Counts a booking that needed an SMS but has no phone number. No SMS is made for it. */
    public void addNoPhone() {
        noPhone++;
    }

    public int getSent() {
        return sent;
    }

    public int getFailed() {
        return failed;
    }

    public int getNoPhone() {
        return noPhone;
    }

    /** The text for the page. The label names the group, for example "SMS to all Patients". */
    public String getMessage(String label) {
        if (sent == 0 && failed == 0) {
            if (noPhone > 0) {
                return label + ": no SMS was sent. " + noPhone + " with no phone number.";
            }
            return label + ": no SMS was sent. No booking needed an SMS.";
        }
        StringBuilder sb = new StringBuilder(label).append(": ").append(sent).append(" sent");
        if (failed > 0) {
            sb.append(", ").append(failed).append(" failed");
        }
        if (noPhone > 0) {
            sb.append(", ").append(noPhone).append(" with no phone number");
        }
        return sb.append('.').toString();
    }

    /** True when the page shows the text as an error: an SMS failed, or none was sent. */
    public boolean isError() {
        return failed > 0 || sent == 0;
    }

    /** True when the page shows the text as a warning: all SMS were sent, but some bookings had no number. */
    public boolean isWarning() {
        return !isError() && noPhone > 0;
    }

    public void report(String label) {
        show(getMessage(label));
    }

    /** Same as report, and tells staff where to send the failed SMS again. */
    public void reportWithResendHint(String label) {
        show(getMessageWithResendHint(label));
    }

    public String getMessageWithResendHint(String label) {
        String message = getMessage(label);
        if (failed > 0) {
            message += " Send the failed SMS again from the Failed SMS report.";
        }
        return message;
    }

    private void show(String message) {
        if (isError()) {
            JsfUtil.addErrorMessage(message);
        } else if (isWarning()) {
            JsfUtil.addWarningMessage(message);
        } else {
            JsfUtil.addSuccessMessage(message);
        }
    }
}
