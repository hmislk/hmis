package com.divudi.core.data.lab;

/**
 * What a control material is used for: quality control, or calibration.
 *
 * @author Dr M H B Ariyaratne, buddhika.ari@gmail.com
 */
public enum LabControlMaterialType {
    CONTROL("Control"),
    CALIBRATOR("Calibrator");

    private final String label;

    LabControlMaterialType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
