package com.divudi.core.util;

import com.divudi.core.data.ClientAccountApprovalStatus;
import com.divudi.core.entity.ClientAccount;
import com.divudi.core.entity.Patient;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Pure rules for remote client portal registration (#25849).
 */
public class ClientPortalRegistrationRules {

    private ClientPortalRegistrationRules() {
    }

    /** Lower case, trimmed, runs of spaces collapsed; null gives an empty string. */
    public static String normalizeName(String name) {
        if (name == null) {
            return "";
        }
        return name.trim().replaceAll("[ \t\r\n]+", " ").toLowerCase(Locale.ROOT);
    }

    private static LocalDate toLocalDate(Date date) {
        if (date == null) {
            return null;
        }
        return new java.util.Date(date.getTime()).toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }

    /**
     * Duplicate rule for a new remote patient: same phone (the candidates are
     * already the patients saved under that phone), same name and same date of
     * birth. Returns the first matching patient, or null.
     */
    public static Patient findDuplicate(List<Patient> candidatesOnSamePhone, String name, Date dob) {
        if (candidatesOnSamePhone == null || dob == null) {
            return null;
        }
        String wantedName = normalizeName(name);
        if (wantedName.isEmpty()) {
            return null;
        }
        LocalDate wantedDob = toLocalDate(dob);
        for (Patient candidate : candidatesOnSamePhone) {
            if (candidate == null || candidate.getPerson() == null || candidate.getPerson().getDob() == null) {
                continue;
            }
            if (wantedName.equals(normalizeName(candidate.getPerson().getName()))
                    && wantedDob.equals(toLocalDate(candidate.getPerson().getDob()))) {
                return candidate;
            }
        }
        return null;
    }

    /** True when the comma-separated list holds the field name (case and spaces ignored). */
    public static boolean hasField(String csv, String field) {
        if (csv == null || field == null) {
            return false;
        }
        for (String part : csv.split(",")) {
            if (part.trim().equalsIgnoreCase(field.trim())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Sets the first approval state of a self-registered account. With approval on the
     * account waits as Pending. With approval off it is approved at once; no user
     * approved it, so approvedBy stays empty and the comment says why.
     */
    public static void applyInitialApproval(ClientAccount account, boolean approvalRequired, Date now) {
        if (approvalRequired) {
            account.setApprovalStatus(ClientAccountApprovalStatus.PENDING);
            return;
        }
        account.setApprovalStatus(ClientAccountApprovalStatus.APPROVED);
        account.setApprovedAt(now);
        account.setApprovalComments("Automatic: staff approval is not required");
    }
}
