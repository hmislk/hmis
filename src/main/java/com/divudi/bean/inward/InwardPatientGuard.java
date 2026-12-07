package com.divudi.bean.inward;

import com.divudi.core.entity.Patient;
import com.divudi.core.facade.PatientFacade;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Refuses an inward save when the selected patient was merged or retired in the
 * database after the page selected it (#26631).
 */
final class InwardPatientGuard {

    private static final Logger LOGGER = Logger.getLogger(InwardPatientGuard.class.getName());

    private InwardPatientGuard() {
    }

    /**
     * Returns null when the save may go on. Returns the message to show when the
     * patient is retired in the database, or when the check failed (fail closed).
     * A new patient (no id) is never refused.
     */
    static String refusalMessage(PatientFacade facade, Patient patient) {
        try {
            Long id = patient == null ? null : patient.getId();
            if (facade.isRetiredInDatabase(id)) {
                return PatientFacade.RETIRED_PATIENT_MESSAGE;
            }
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "Patient retired check failed", e);
            return PatientFacade.PATIENT_CHECK_FAILED_MESSAGE;
        }
        return null;
    }
}
