package com.divudi.service.lab;

import javax.ejb.ApplicationException;

/**
 * A control material, lot or target cannot be saved or retired (missing input, a
 * sample number that is in use, a change that starts in the past). Rolls back
 * the transaction.
 *
 * @author Dr M H B Ariyaratne, buddhika.ari@gmail.com
 */
@ApplicationException(rollback = true)
public class LabControlException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public LabControlException(String message) {
        super(message);
    }
}
