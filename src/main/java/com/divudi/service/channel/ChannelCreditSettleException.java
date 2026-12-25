package com.divudi.service.channel;

import javax.ejb.ApplicationException;

/**
 * A channel credit booking cannot be settled (#27144). Rolls the settle back and
 * keeps its own message for the user.
 */
@ApplicationException(rollback = true)
public class ChannelCreditSettleException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ChannelCreditSettleException(String message) {
        super(message);
    }
}
