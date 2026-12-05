package com.divudi.service;

import javax.ejb.ApplicationException;

/**
 * The user may not change the mobile number of a patient who has loyalty
 * points. Rolls back the transaction and keeps its own message for the user.
 */
@ApplicationException(rollback = true)
public class PatientMobileChangeException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public PatientMobileChangeException(String message) {
        super(message);
    }
}
