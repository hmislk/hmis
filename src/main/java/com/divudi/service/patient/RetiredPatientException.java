package com.divudi.service.patient;

import javax.ejb.ApplicationException;

/**
 * The patient is merged away or retired in the database, so it must not be written.
 * Rolls back the transaction and keeps its own message for the user (#26631).
 */
@ApplicationException(rollback = true)
public class RetiredPatientException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public RetiredPatientException(String message) {
        super(message);
    }
}
