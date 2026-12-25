package com.divudi.core.data;

/**
 * Staff approval state of a client portal registration (#25849). A stored value of
 * null means an account made before approvals existed; it counts as approved.
 */
public enum ClientAccountApprovalStatus {
    PENDING("Pending"),
    APPROVED("Approved"),
    REJECTED("Rejected");

    private final String label;

    ClientAccountApprovalStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
