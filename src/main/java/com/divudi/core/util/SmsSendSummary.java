package com.divudi.core.util;

/**
 * Counts the results of a loop that sends SMS to many patients, and shows how many were
 * sent, how many failed and how many bookings had no phone number (#27089).
 */
public class SmsSendSummary {

    private int sent;
    private int failed;
    private int noPhone;
    private final java.util.List<String> notPrepared = new java.util.ArrayList<>();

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

    /**
     * Counts a booking whose SMS could not be made or saved. No SMS row exists for it, so the
     * Failed SMS report cannot show it. The label names the booking for manual follow-up.
     */
    public void addNotPrepared(String bookingLabel) {
        notPrepared.add(bookingLabel);
    }

    /** Names a booking for staff: the bill number when it has one, else the serial number. */
    public static String bookingLabel(String billNumber, int serialNo) {
        if (!isBlank(billNumber)) {
            return billNumber.trim();
        }
        return "serial " + serialNo;
    }

    public int getNotPrepared() {
        return notPrepared.size();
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
            if (noPhone > 0 || !notPrepared.isEmpty()) {
                StringBuilder none = new StringBuilder(label).append(": no SMS was sent.");
                if (noPhone > 0) {
                    none.append(' ').append(noPhone).append(" with no phone number.");
                }
                appendNotPrepared(none);
                return none.toString();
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
        if (!notPrepared.isEmpty()) {
            sb.append(", ").append(notPrepared.size()).append(" not prepared: ")
                    .append(String.join(", ", notPrepared)).append(". Inform these patients another way");
        }
        return sb.append('.').toString();
    }

    private void appendNotPrepared(StringBuilder sb) {
        if (!notPrepared.isEmpty()) {
            sb.append(' ').append(notPrepared.size()).append(" not prepared: ")
                    .append(String.join(", ", notPrepared)).append(". Inform these patients another way.");
        }
    }

    /** True when the page shows the text as an error: an SMS failed, or none was sent. */
    public boolean isError() {
        return failed > 0 || !notPrepared.isEmpty() || sent == 0;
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
