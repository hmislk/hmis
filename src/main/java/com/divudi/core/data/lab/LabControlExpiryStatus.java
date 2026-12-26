package com.divudi.core.data.lab;

/**
 * Expiry state of a control lot.
 *
 * @author Dr M H B Ariyaratne, buddhika.ari@gmail.com
 */
public enum LabControlExpiryStatus {
    VALID("Valid"),
    NEAR_EXPIRY("Near expiry"),
    EXPIRED("Expired");

    private final String label;

    LabControlExpiryStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
