package com.divudi.core.data.lab;

/**
 * Run status of an analyzer, from its last Startup and Shutdown events.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public enum AnalyzerStatus {
    RUNNING("Running"),
    OFF("Off"),
    UNKNOWN("No events");

    private final String label;

    AnalyzerStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
