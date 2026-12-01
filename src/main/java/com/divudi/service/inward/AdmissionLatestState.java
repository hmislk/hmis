package com.divudi.service.inward;

import com.divudi.core.entity.PatientEncounter;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Helpers for saving or cancelling an admission from a page whose copy of the
 * admission can be older than the database (issue #26407). The final bill and
 * discharge fields are changed by other pages, so a save from the edit page
 * must not write the page's old values back.
 */
public final class AdmissionLatestState {

    private static final String TIME_FORMAT = "dd MMM yyyy HH:mm";

    private AdmissionLatestState() {
    }

    /**
     * Copies the final bill and discharge fields from the fresh copy onto the
     * page's copy, so a save writes the latest values of these fields.
     */
    public static void copyBillingState(PatientEncounter fresh, PatientEncounter target) {
        if (fresh == null || target == null || fresh == target) {
            return;
        }
        target.setPaymentFinalized(fresh.isPaymentFinalized());
        target.setFinalBill(fresh.getFinalBill());
        target.setDischarged(fresh.isDischarged());
        target.setDateOfDischarge(fresh.getDateOfDischarge());
        target.setTimeOfDischarge(fresh.getTimeOfDischarge());
    }

    public static String cancelRefusedFinalBill(String userName, Date savedAt) {
        StringBuilder sb = new StringBuilder("This admission cannot be cancelled. The final bill was saved");
        if (userName != null && !userName.trim().isEmpty()) {
            sb.append(" by ").append(userName.trim());
        }
        if (savedAt != null) {
            sb.append(" at ").append(new SimpleDateFormat(TIME_FORMAT).format(savedAt));
        }
        return sb.append(".").toString();
    }

    public static String cancelRefusedDischarged(Date dischargedAt) {
        StringBuilder sb = new StringBuilder("This admission cannot be cancelled. The patient was discharged");
        if (dischargedAt != null) {
            sb.append(" at ").append(new SimpleDateFormat(TIME_FORMAT).format(dischargedAt));
        }
        return sb.append(".").toString();
    }
}
