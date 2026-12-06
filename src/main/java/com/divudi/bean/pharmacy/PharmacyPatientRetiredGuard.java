package com.divudi.bean.pharmacy;

import com.divudi.core.entity.Patient;
import com.divudi.core.facade.PatientFacade;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Settle-time check for the pharmacy sale pages (#26631). The patient held in
 * the session can be merged into another patient in a second tab. The session
 * copy then still shows retired=false, so the check reads the database.
 * Same message as the OPD fix (#26628).
 */
public final class PharmacyPatientRetiredGuard {

    private static final Logger LOGGER = Logger.getLogger(PharmacyPatientRetiredGuard.class.getName());

    private PharmacyPatientRetiredGuard() {
    }

    /**
     * Returns null when the settle may go on, or the message to show when it
     * must stop. A new patient (no id) passes. A failed check stops the settle
     * (fail closed).
     */
    public static String refusalMessage(PatientFacade facade, Patient patient) {
        if (patient == null || patient.getId() == null) {
            return null;
        }
        try {
            if (facade.isRetiredInDatabase(patient.getId())) {
                LOGGER.log(Level.WARNING, "Settle refused, the patient is retired in the database. Patient id {0}", patient.getId());
                return PatientFacade.RETIRED_PATIENT_MESSAGE;
            }
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "Patient retired check failed", e);
            return PatientFacade.PATIENT_CHECK_FAILED_MESSAGE;
        }
        return null;
    }
}
