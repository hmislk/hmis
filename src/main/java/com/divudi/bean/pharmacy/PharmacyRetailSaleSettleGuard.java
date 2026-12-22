package com.divudi.bean.pharmacy;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.clinical.Prescription;
import java.util.List;

/**
 * Checks for the pharmacy retail sale settle. The settle saves the pre bill, the
 * sale bill, the sale items, the payments, the drawer and the finance details in
 * separate steps. A failure in a later step must not show a finished bill. This
 * class holds the checks that need no database, so unit tests can run them.
 */
public final class PharmacyRetailSaleSettleGuard {

    public static final String SETTLE_FAILED_MESSAGE
            = "The sale could not be completed. The bill is not final. Do not give the medicines. "
            + "Tell the support team, then open a new bill.";

    private PharmacyRetailSaleSettleGuard() {
    }

    /**
     * Returns the patient only when it is saved (has an id), else null. A patient
     * that is not saved must never be linked to an entity that is saved.
     */
    public static Patient savedPatientOrNull(Patient patient) {
        if (patient == null || patient.getId() == null) {
            return null;
        }
        return patient;
    }

    /** Removes a patient that is not saved from the prescription, if there is one. */
    public static void dropUnsavedPatient(Prescription prescription) {
        if (prescription == null) {
            return;
        }
        if (prescription.getPatient() != null && prescription.getPatient().getId() == null) {
            prescription.setPatient(null);
        }
    }

    /**
     * Returns null when the sale bill is complete: it is saved, it has as many
     * items as the pre bill, and it has at least one payment. Otherwise returns
     * the reason, for the log.
     */
    public static String incompleteReason(Bill saleBill, int expectedItemCount, List<Payment> payments) {
        if (saleBill == null || saleBill.getId() == null) {
            return "The sale bill is not saved.";
        }
        List<BillItem> items = saleBill.getBillItems();
        int itemCount = items == null ? 0 : items.size();
        if (itemCount == 0) {
            return "The sale bill has no items.";
        }
        if (itemCount != expectedItemCount) {
            return "The sale bill has " + itemCount + " items, the pre bill has " + expectedItemCount + ".";
        }
        if (payments == null || payments.isEmpty()) {
            return "The sale bill has no payment.";
        }
        return null;
    }
}
