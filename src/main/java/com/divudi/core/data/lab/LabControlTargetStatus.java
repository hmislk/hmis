package com.divudi.core.data.lab;

/**
 * State of a control target at a point in time.
 *
 * @author Dr M H B Ariyaratne, buddhika.ari@gmail.com
 */
public enum LabControlTargetStatus {
    IN_FORCE("In force"),
    PLANNED("Planned"),
    REPLACED("Replaced"),
    RETIRED("Retired");

    private final String label;

    LabControlTargetStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
