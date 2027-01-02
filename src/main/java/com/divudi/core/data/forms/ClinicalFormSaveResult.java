package com.divudi.core.data.forms;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Result of saving or finalising a clinical form entry.
 */
public class ClinicalFormSaveResult implements Serializable {

    private static final long serialVersionUID = 1L;

    public enum Outcome {
        SAVED, STALE, FINALISED, INVALID, NOT_FOUND
    }

    private Outcome outcome;
    private List<String> errors = new ArrayList<>();
    private int saveCount;
    private Long entryId;

    public ClinicalFormSaveResult() {
    }

    public ClinicalFormSaveResult(Outcome outcome) {
        this.outcome = outcome;
    }

    public Outcome getOutcome() {
        return outcome;
    }

    public void setOutcome(Outcome outcome) {
        this.outcome = outcome;
    }

    public List<String> getErrors() {
        return errors;
    }

    public void setErrors(List<String> errors) {
        this.errors = errors;
    }

    public int getSaveCount() {
        return saveCount;
    }

    public void setSaveCount(int saveCount) {
        this.saveCount = saveCount;
    }

    public Long getEntryId() {
        return entryId;
    }

    public void setEntryId(Long entryId) {
        this.entryId = entryId;
    }
}
