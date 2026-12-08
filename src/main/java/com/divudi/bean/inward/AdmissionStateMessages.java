package com.divudi.bean.inward;

import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Builds the refusal messages shown when a step tries to add charges to an
 * admission whose latest database state is discharged or has a saved final bill
 * (issue #26407).
 */
public final class AdmissionStateMessages {

    private static final String TIME_FORMAT = "dd MMM yyyy HH:mm";

    private AdmissionStateMessages() {
    }

    /** The person name when it is not blank, else the user name. */
    public static String preferName(String personName, String userName) {
        return personName != null && !personName.trim().isEmpty() ? personName : userName;
    }

    public static String finalBillSaved(String userName, Date savedAt) {
        return finalBillSaved(userName, savedAt, "add charges");
    }

    public static String finalBillSaved(String userName, Date savedAt, String action) {
        StringBuilder sb = new StringBuilder("The final bill for this patient was saved");
        if (userName != null && !userName.trim().isEmpty()) {
            sb.append(" by ").append(userName.trim());
        }
        if (savedAt != null) {
            sb.append(" at ").append(new SimpleDateFormat(TIME_FORMAT).format(savedAt));
        }
        return sb.append(". You cannot ").append(action).append(".").toString();
    }

    /**
     * The final bill of the mother's admission covers a baby admission, so the
     * baby admission is refused too.
     */
    public static String motherFinalBillSaved(String motherBhtNo, String userName, Date savedAt, String action) {
        StringBuilder sb = new StringBuilder("The final bill of the mother's admission");
        if (motherBhtNo != null && !motherBhtNo.trim().isEmpty()) {
            sb.append(" ").append(motherBhtNo.trim());
        }
        sb.append(" was saved");
        if (userName != null && !userName.trim().isEmpty()) {
            sb.append(" by ").append(userName.trim());
        }
        if (savedAt != null) {
            sb.append(" at ").append(new SimpleDateFormat(TIME_FORMAT).format(savedAt));
        }
        return sb.append(". You cannot ").append(action).append(".").toString();
    }

    public static String checkFailed() {
        return "The system could not check the latest state of this admission, so the step was stopped. Try again.";
    }

    public static String discharged(Date dischargedAt) {
        StringBuilder sb = new StringBuilder("This patient was already discharged");
        if (dischargedAt != null) {
            sb.append(" at ").append(new SimpleDateFormat(TIME_FORMAT).format(dischargedAt));
        }
        return sb.append(". You cannot add charges. To add anything, first cancel all final bills,"
                + " then cancel the discharge on the Interim Bill page.").toString();
    }
}
