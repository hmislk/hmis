package com.divudi.service.lab;

import javax.ejb.ApplicationException;

/**
 * An analyzer event cannot be saved or deleted (missing analyzer, a future or
 * too old event time, no delete reason). Rolls back the transaction.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
@ApplicationException(rollback = true)
public class AnalyzerEventException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public AnalyzerEventException(String message) {
        super(message);
    }
}
