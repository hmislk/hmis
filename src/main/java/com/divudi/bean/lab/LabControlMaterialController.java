package com.divudi.bean.lab;

import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.lab.LabControlMaterialType;
import com.divudi.core.entity.lab.LabControlMaterial;
import com.divudi.core.util.JsfUtil;
import com.divudi.service.lab.LabControlException;
import com.divudi.service.lab.LabControlService;
import java.io.Serializable;
import java.util.List;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.faces.convert.Converter;
import javax.faces.convert.FacesConverter;
import javax.inject.Inject;
import javax.inject.Named;
import org.primefaces.PrimeFaces;

/**
 * Lab Administration, Control Materials page.
 *
 * @author Dr M H B Ariyaratne, buddhika.ari@gmail.com
 */
@Named
@SessionScoped
public class LabControlMaterialController implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * The privilege for the control material, lot and target pages.
     */
    public static final String PRIVILEGE = "LabQualityControlSetup";

    @EJB
    LabControlService labControlService;
    @Inject
    SessionController sessionController;
    @Inject
    WebUserController webUserController;

    // Null until the first read, so a refresh or a new session also loads the list.
    private List<LabControlMaterial> items;

    // Add and edit dialog. The dialog posts the key of the record it was opened for, with
    // the state of the record at that time. So a dialog that another tab opened later
    // cannot change a different record, or hide a change by another user.
    private LabControlMaterial draft;
    private String draftOpenedState;
    private String submittedDraftKey;
    private String draftError;

    // Retire dialog
    private LabControlMaterial retiring;
    private String submittedRetireKey;
    private String retireReason;
    private String retireError;

    public LabControlMaterialController() {
    }

    // <editor-fold defaultstate="collapsed" desc="Navigation">
    public String navigateToControlMaterials() {
        if (!isPermitted()) {
            JsfUtil.addErrorMessage("You do not have the privilege for this page");
            return "";
        }
        draft = null;
        draftError = null;
        retiring = null;
        retireError = null;
        fillItems();
        return "/admin/lims/control_materials?faces-redirect=true";
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Actions">
    private boolean isPermitted() {
        return webUserController.hasPrivilege(PRIVILEGE);
    }

    private void fillItems() {
        items = labControlService.findMaterials();
    }

    /**
     * The record ID that a row button posts. The row number is not safe: another
     * tab of the same session can change the list.
     */
    static Long requestId(String name) {
        String value = JsfUtil.getRequestParameter(name);
        try {
            return value == null ? null : Long.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public void prepareAdd() {
        draftError = null;
        draft = new LabControlMaterial();
        draft.setMaterialType(LabControlMaterialType.CONTROL);
        draftOpenedState = null;
        PrimeFaces.current().executeScript("PF('dlgMaterial').show()");
    }

    /**
     * Opens the material whose ID the button posts.
     */
    public void prepareEdit() {
        draftError = null;
        draft = labControlService.findMaterial(requestId("recordId"));
        if (draft == null) {
            JsfUtil.addErrorMessage("This material is not available");
            fillItems();
            return;
        }
        draftOpenedState = labControlService.stateOf(draft);
        PrimeFaces.current().executeScript("PF('dlgMaterial').show()");
    }

    public void save() {
        draftError = null;
        if (!isPermitted()) {
            draftError = "You do not have the privilege to save";
            return;
        }
        if (draft == null || !getDraftKey().equals(submittedDraftKey)) {
            draft = null;
            draftError = "Another record was opened. Close this window and open the record again.";
            return;
        }
        try {
            LabControlMaterial saved = labControlService.saveMaterial(draft, draftOpenedState, sessionController.getLoggedUser());
            draft = null;
            JsfUtil.addSuccessMessage("Saved " + saved.getName());
            PrimeFaces.current().executeScript("PF('dlgMaterial').hide()");
        } catch (LabControlException ex) {
            draftError = ex.getMessage();
        }
        fillItems();
    }

    /**
     * Opens the retire window for the material whose ID the button posts.
     */
    public void prepareRetire() {
        retireReason = null;
        retireError = null;
        retiring = labControlService.findMaterial(requestId("recordId"));
        if (retiring == null) {
            JsfUtil.addErrorMessage("This material is not available");
            fillItems();
            return;
        }
        PrimeFaces.current().executeScript("PF('dlgRetire').show()");
    }

    public void retire() {
        retireError = null;
        if (!isPermitted()) {
            retireError = "You do not have the privilege to retire";
            return;
        }
        if (retiring == null || !getRetireKey().equals(submittedRetireKey)) {
            retiring = null;
            retireError = "Another record was opened. Close this window and try again.";
            return;
        }
        try {
            labControlService.retireMaterial(retiring.getId(), retireReason, sessionController.getLoggedUser());
            retiring = null;
            JsfUtil.addSuccessMessage("Retired");
            PrimeFaces.current().executeScript("PF('dlgRetire').hide()");
        } catch (LabControlException ex) {
            retireError = ex.getMessage();
        }
        fillItems();
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Getters and Setters">
    public LabControlMaterialType[] getMaterialTypes() {
        return LabControlMaterialType.values();
    }

    /**
     * Reads one material for the converter.
     */
    public LabControlMaterial find(Long id) {
        return labControlService.findMaterial(id);
    }

    public List<LabControlMaterial> getItems() {
        if (items == null) {
            fillItems();
        }
        return items;
    }

    public LabControlMaterial getDraft() {
        return draft;
    }

    public String getDraftKey() {
        return draft == null ? "none" : draft.getId() == null ? "new" : draft.getId() + "-" + draftOpenedState.hashCode();
    }

    public void setDraftKey(String draftKey) {
        this.submittedDraftKey = draftKey;
    }

    public String getDraftError() {
        return draftError;
    }

    public LabControlMaterial getRetiring() {
        return retiring;
    }

    public String getRetireKey() {
        return retiring == null ? "none" : String.valueOf(retiring.getId());
    }

    public void setRetireKey(String retireKey) {
        this.submittedRetireKey = retireKey;
    }

    public String getRetireReason() {
        return retireReason;
    }

    public void setRetireReason(String retireReason) {
        this.retireReason = retireReason;
    }

    public String getRetireError() {
        return retireError;
    }
    // </editor-fold>

    @FacesConverter(forClass = LabControlMaterial.class)
    public static class LabControlMaterialConverter implements Converter {

        @Override
        public Object getAsObject(FacesContext facesContext, UIComponent component, String value) {
            if (value == null || value.trim().isEmpty()) {
                return null;
            }
            Long key;
            try {
                key = Long.valueOf(value.trim());
            } catch (NumberFormatException e) {
                return null;
            }
            LabControlMaterialController controller = (LabControlMaterialController) facesContext.getApplication().getELResolver()
                    .getValue(facesContext.getELContext(), null, "labControlMaterialController");
            return controller.find(key);
        }

        @Override
        public String getAsString(FacesContext facesContext, UIComponent component, Object object) {
            if (object == null) {
                return null;
            }
            if (object instanceof LabControlMaterial) {
                LabControlMaterial o = (LabControlMaterial) object;
                return o.getId() == null ? null : String.valueOf(o.getId());
            }
            throw new IllegalArgumentException("object " + object + " is of type "
                    + object.getClass().getName() + "; expected type: " + LabControlMaterial.class.getName());
        }
    }

}
