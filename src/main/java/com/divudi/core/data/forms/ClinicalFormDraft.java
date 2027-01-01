package com.divudi.core.data.forms;

import com.divudi.core.entity.inward.PatientFormEntry;
import com.divudi.core.entity.web.CaptureComponent;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * An entry that is open on the screen. Nothing here is saved until
 * ClinicalFormService.save is called.
 * <p>
 * CaptureComponent.equals treats all unsaved components as equal, so never use
 * List.remove(component) or contains on these lists; compare with ==.
 */
public class ClinicalFormDraft implements Serializable {

    private static final long serialVersionUID = 1L;

    private PatientFormEntry entry;
    private List<CaptureComponent> components = new ArrayList<>();
    private int loadedSaveCount;
    private List<CaptureComponent> removedComponents = new ArrayList<>();

    public PatientFormEntry getEntry() {
        return entry;
    }

    public void setEntry(PatientFormEntry entry) {
        this.entry = entry;
    }

    public List<CaptureComponent> getComponents() {
        return components;
    }

    public void setComponents(List<CaptureComponent> components) {
        this.components = components;
    }

    public int getLoadedSaveCount() {
        return loadedSaveCount;
    }

    public void setLoadedSaveCount(int loadedSaveCount) {
        this.loadedSaveCount = loadedSaveCount;
    }

    public List<CaptureComponent> getRemovedComponents() {
        return removedComponents;
    }

    public void setRemovedComponents(List<CaptureComponent> removedComponents) {
        this.removedComponents = removedComponents;
    }
}
