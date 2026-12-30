package com.divudi.service.lab;

import javax.ejb.ApplicationException;

/**
 * An analyzer reagent rule cannot be saved or retired (missing value, duplicate
 * rule, rule already retired). Rolls back the transaction.
 */
@ApplicationException(rollback = true)
public class AnalyzerTestConsumptionException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public AnalyzerTestConsumptionException(String message) {
        super(message);
    }
}
