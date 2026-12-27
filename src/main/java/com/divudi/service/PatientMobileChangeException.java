package com.divudi.service;

import javax.ejb.ApplicationException;

/**
 * An API call tried to change the mobile number of a patient who has loyalty
 * points, and the API user has no privilege for it. The whole call is refused
 * and nothing is saved.
 */
@ApplicationException(rollback = true)
public class PatientMobileChangeException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public PatientMobileChangeException(String message) {
        super(message);
    }
}
