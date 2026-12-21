package com.divudi.service;

import javax.ejb.ApplicationException;

/**
 * Business error from the loyalty point service. Rolls back the transaction
 * and keeps its own message for the cashier.
 */
@ApplicationException(rollback = true)
public class LoyaltyPointException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public LoyaltyPointException(String message) {
        super(message);
    }
}
