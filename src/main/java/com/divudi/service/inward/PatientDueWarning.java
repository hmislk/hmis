package com.divudi.service.inward;

import com.divudi.core.util.JsfUtil;
import java.text.DecimalFormat;

/**
 * One shared check and one wording for the "payment is less than the patient's
 * due" warning (#26403). It warns only; it never stops an action. The caller
 * works out the patient due (the credit company share is not part of it) and
 * reads the paid figures from the database.
 */
public final class PatientDueWarning {

    /** Config key (boolean, default false) that turns the warning on at every place. */
    public static final String CONFIG_KEY = "Inpatient Payment - Warn When Payment Is Less Than Patient Due";

    /** A shortfall below this is a rounding difference and gives no warning. */
    public static final double TOLERANCE = 1.00;

    private PatientDueWarning() {
    }

    /** True when the payment is below the patient due by the tolerance or more. */
    public static boolean isBelowDue(double payment, double patientDue) {
        return patientDue - payment >= TOLERANCE - 1e-9;
    }

    /** The warning text, or null when the payment covers the due (within the tolerance). */
    public static String message(double payment, double patientDue) {
        if (!isBelowDue(payment, patientDue)) {
            return null;
        }
        DecimalFormat df = new DecimalFormat("#,##0.00");
        return "The payment is less than the patient's due amount of Rs " + df.format(patientDue)
                + ". The patient will still owe Rs " + df.format(patientDue - payment) + ".";
    }

    /** Shows the warning as a warning message. Does nothing when there is no shortfall. */
    public static void show(double payment, double patientDue) {
        String text = message(payment, patientDue);
        if (text != null) {
            JsfUtil.addWarningMessage(text);
        }
    }
}
