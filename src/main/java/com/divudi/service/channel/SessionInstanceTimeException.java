package com.divudi.service.channel;

import javax.ejb.ApplicationException;

/**
 * The session instance or the time of its bookings could not be saved. Rolls back, so the
 * session and its bookings are never saved apart (#27051).
 */
@ApplicationException(rollback = true)
public class SessionInstanceTimeException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public SessionInstanceTimeException(String message, Throwable cause) {
        super(message, cause);
    }
}
