package com.divudi.service.pharmacy;

import javax.ejb.ApplicationException;

/**
 * A saved stock-take count cannot be approved now (#26990). The message is shown
 * to the user as it is. Rolls back the claim, so the count stays pending.
 */
@ApplicationException(rollback = true)
public class StockTakeApprovalRefusedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public StockTakeApprovalRefusedException(String message) {
        super(message);
    }
}
