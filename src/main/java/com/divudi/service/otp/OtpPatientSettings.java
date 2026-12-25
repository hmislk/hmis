package com.divudi.service.otp;

import com.divudi.core.data.MessageType;
import java.io.Serializable;

/**
 * Limits and text for a code sent to a patient. The caller reads them from its
 * own configuration, so they are kept apart from the staff two-factor settings.
 */
public class OtpPatientSettings implements Serializable {

    private static final long serialVersionUID = 1L;

    private final int validitySeconds;
    private final int resendWaitSeconds;
    private final int maxSmsPerHour;
    private final int maxSmsPerPatientPerHour;
    private final MessageType messageType;
    private final String messageTemplate;

    /**
     * @param validitySeconds how long a code works
     * @param resendWaitSeconds minimum time between two codes for one patient
     * @param maxSmsPerHour codes of this purpose sent in one hour, all patients together
     * @param maxSmsPerPatientPerHour codes sent to one patient in one hour
     * @param messageType type stored on the SMS record
     * @param messageTemplate SMS text with {code}, {app_name} and {minutes}
     */
    public OtpPatientSettings(int validitySeconds, int resendWaitSeconds, int maxSmsPerHour,
            int maxSmsPerPatientPerHour, MessageType messageType, String messageTemplate) {
        this.validitySeconds = validitySeconds;
        this.resendWaitSeconds = resendWaitSeconds;
        this.maxSmsPerHour = maxSmsPerHour;
        this.maxSmsPerPatientPerHour = maxSmsPerPatientPerHour;
        this.messageType = messageType;
        this.messageTemplate = messageTemplate;
    }

    public int getValiditySeconds() {
        return validitySeconds;
    }

    public int getResendWaitSeconds() {
        return resendWaitSeconds;
    }

    public int getMaxSmsPerHour() {
        return maxSmsPerHour;
    }

    public int getMaxSmsPerPatientPerHour() {
        return maxSmsPerPatientPerHour;
    }

    public MessageType getMessageType() {
        return messageType;
    }

    public String getMessageTemplate() {
        return messageTemplate;
    }
}
