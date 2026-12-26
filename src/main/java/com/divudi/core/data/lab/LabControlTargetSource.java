package com.divudi.core.data.lab;

/**
 * Where a target mean and SD come from: the package insert of the maker, or the
 * own results of the laboratory.
 *
 * @author Dr M H B Ariyaratne, buddhika.ari@gmail.com
 */
public enum LabControlTargetSource {
    INSERT("Package insert"),
    LABORATORY("Laboratory");

    private final String label;

    LabControlTargetSource(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
