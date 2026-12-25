package com.divudi.core.data.lab;

/**
 * Which date the system Patient Test count of the Consumption Analysis report uses.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public enum ConsumptionCountDateType {
    BILLED_DATE("Billing Date"),
    REPORT_CREATED_DATE("Report Created Date"),
    REPORT_APPROVED_DATE("Approved Date");

    private final String label;

    ConsumptionCountDateType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
