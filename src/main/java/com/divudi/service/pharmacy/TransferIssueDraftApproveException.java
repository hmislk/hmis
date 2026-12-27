package com.divudi.service.pharmacy;

import javax.ejb.ApplicationException;

/**
 * A draft pharmacy transfer issue could not be approved. Rolls back the whole
 * approve, so the draft stays unapproved and can be approved again (#26389).
 * The message is meant for the user.
 */
@ApplicationException(rollback = true)
public class TransferIssueDraftApproveException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public TransferIssueDraftApproveException(String message) {
        super(message);
    }

    public TransferIssueDraftApproveException(String message, Throwable cause) {
        super(message, cause);
    }
}
