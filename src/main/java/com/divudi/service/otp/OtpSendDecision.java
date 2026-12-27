package com.divudi.service.otp;

import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Decides what to do with a one-time code after the SMS gateway call (#27097).
 * The gateway can accept the SMS, refuse it, or give no answer in time.
 */
public final class OtpSendDecision {

    public enum Outcome {
        /** The gateway accepted the SMS. */
        SENT,
        /** The gateway gave no answer. The SMS can still arrive. */
        NOT_CONFIRMED,
        /** The gateway refused the SMS, or no gateway call was made. */
        REFUSED
    }

    private OtpSendDecision() {
    }

    public static Outcome decide(boolean sent, boolean deliveryNotKnown) {
        if (sent) {
            return Outcome.SENT;
        }
        return deliveryNotKnown ? Outcome.NOT_CONFIRMED : Outcome.REFUSED;
    }

    /** A code stays valid to its normal end time unless the gateway refused the SMS. */
    public static boolean codeStaysValid(Outcome outcome) {
        return outcome != Outcome.REFUSED;
    }

    /** The text for the page when the gateway gave no answer. */
    public static String notConfirmedMessage(Date expiresAt) {
        String text = "The SMS was sent, but the gateway did not confirm it. The SMS can arrive late.";
        if (expiresAt != null) {
            text += " The code is valid until " + new SimpleDateFormat("HH:mm").format(expiresAt) + ".";
        }
        return text;
    }
}
