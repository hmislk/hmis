package com.divudi.service;

import java.io.Serializable;

/**
 * Outcome of sending or checking a Patient Points SMS code. The message is
 * ready to show to the cashier and never contains the code.
 */
public class LoyaltyRedeemCodeResult implements Serializable {

    private static final long serialVersionUID = 1L;

    public enum Status {
        /** A code was sent to the patient */
        SENT,
        /** The gateway gave no answer; the code stays valid and the SMS can arrive late */
        SENT_NOT_CONFIRMED,
        /** The SMS gateway did not accept the code */
        SEND_FAILED,
        /** Asked again inside the resend wait, or the hourly SMS limit is reached */
        WAIT,
        /** The code is right and is now used up */
        VERIFIED,
        /** The code is wrong; more tries are left */
        WRONG,
        /** The code is older than its validity time */
        EXPIRED,
        /** No unused code exists for the patient */
        NO_CODE,
        /** Too many wrong entries: the code is closed and a new code is needed */
        CLOSED,
        /** Too many closed codes: the patient is locked for a while */
        LOCKED
    }

    private final Status status;
    private final String message;

    public LoyaltyRedeemCodeResult(Status status, String message) {
        this.status = status;
        this.message = message;
    }

    public Status getStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }

    public boolean isSent() {
        return status == Status.SENT || status == Status.SENT_NOT_CONFIRMED;
    }

    public boolean isVerified() {
        return status == Status.VERIFIED;
    }
}
