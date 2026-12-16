package com.divudi.core.data.lab;

/**
 * Why an analyzer used a reagent.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public enum AnalyzerConsumptionUsageType {
    STARTUP("Startup"),
    QC("QC"),
    CALIBRATION("Calibration"),
    PATIENT_TEST("Patient Test"),
    REPEAT("Repeat"),
    BLANK("Blank"),
    WASH("Wash");

    private final String label;

    AnalyzerConsumptionUsageType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
