package com.divudi.service;

import javax.ejb.ApplicationException;

/**
 * A channel booking changed (rescheduled or cancelled) between the check and the
 * write of a cancel. Rolls back the cancel, so nothing is written.
 */
@ApplicationException(rollback = true)
public class ChannelBookingChangedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ChannelBookingChangedException(String message) {
        super(message);
    }
}
