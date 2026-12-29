package com.divudi.core.data.lab;

/**
 * Why an analyzer used a reagent.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public enum AnalyzerConsumptionUsageType {
    STARTUP("Startup"),
    MAINTENANCE("Maintenance"),
    BLANK("Blank"),
    WASH("Wash"),
    SHUTDOWN("Shutdown");

    private final String label;

    AnalyzerConsumptionUsageType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
