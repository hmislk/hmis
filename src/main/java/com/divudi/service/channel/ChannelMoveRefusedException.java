package com.divudi.service.channel;

import javax.ejb.ApplicationException;

/**
 * A move of a channel booking is refused. Rolls back, so nothing of the move is saved (#27187).
 */
@ApplicationException(rollback = true)
public class ChannelMoveRefusedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ChannelMoveRefusedException(String message) {
        super(message);
    }
}
