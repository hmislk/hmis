package com.divudi.service.pharmacy;

import javax.ejb.ApplicationException;

/**
 * Business error of the native Transfer Issue settle (nothing to issue, over-issue,
 * insufficient stock, lock conflict with another user; #26371), also used when a
 * Transfer Receive is refused because its issue is cancelled (#27289). It is an application
 * exception, so the caller gets this type and its message (not an EJBException
 * wrapper), and the settle transaction is rolled back.
 */
@ApplicationException(rollback = true)
public class TransferIssueConflictException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public TransferIssueConflictException(String message) {
        super(message);
    }
}
