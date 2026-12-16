package com.divudi.core.data.lab;

/**
 * Why an investigation used a reagent.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public enum InvestigationConsumptionUsageType {
    PATIENT_TEST("Patient Test"),
    REPEAT("Repeat"),
    DILUTION("Dilution"),
    QC("QC"),
    CALIBRATION("Calibration"),
    BLANK("Blank");

    private final String label;

    InvestigationConsumptionUsageType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
