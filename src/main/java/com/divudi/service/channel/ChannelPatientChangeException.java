package com.divudi.service.channel;

import javax.ejb.ApplicationException;

/**
 * Change Patient on a channel booking could not be done. Rolls back, so a new
 * patient is never saved without the booking change (#27120).
 */
@ApplicationException(rollback = true)
public class ChannelPatientChangeException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ChannelPatientChangeException(String message) {
        super(message);
    }
}
