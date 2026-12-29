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
import java.util.concurrent.atomic.AtomicReference;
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

    private static final String MATERIAL_WINDOW = "material";
    private static final String RETIRE_WINDOW = "materialRetire";

    @EJB
    LabControlService labControlService;
    @Inject
    SessionController sessionController;
    @Inject
    WebUserController webUserController;

    // Null until the first read, so a refresh or a new session also loads the list.
    private List<LabControlMaterial> items;

    // The open windows, with the state of the record when the user opened it. Each window
    // posts its key, so a window of an older tab cannot change the record of a newer one.
    // The state shows a change by another user.
    // An atomic reference: a save clears its own window only, also when another tab opens
    // a window at the same moment.
    private final AtomicReference<OpenMaterial> openMaterial = new AtomicReference<>();
    private final AtomicReference<OpenMaterial> openRetire = new AtomicReference<>();

    private static final class OpenMaterial extends WindowRequest.Window {

        private static final long serialVersionUID = 1L;

        private final LabControlMaterial material;
        private final String openedState;

        private OpenMaterial(LabControlMaterial material, String openedState) {
            this.material = material;
            this.openedState = openedState;
        }
    }

    public LabControlMaterialController() {
    }

    // <editor-fold defaultstate="collapsed" desc="Navigation">
    public String navigateToControlMaterials() {
        if (!isPermitted()) {
            JsfUtil.addErrorMessage("You do not have the privilege for this page");
            return "";
        }
        openMaterial.set(null);
        openRetire.set(null);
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

    private static WindowRequest<OpenMaterial> materialRequest() {
        return WindowRequest.of(MATERIAL_WINDOW, "hidMaterialKey", () -> new OpenMaterial(new LabControlMaterial(), null));
    }

    private static WindowRequest<OpenMaterial> retireRequest() {
        return WindowRequest.of(RETIRE_WINDOW, "hidRetireKey", () -> null);
    }

    public void prepareAdd() {
        LabControlMaterial material = new LabControlMaterial();
        material.setMaterialType(LabControlMaterialType.CONTROL);
        openMaterial.set(materialRequest().open(new OpenMaterial(material, null)));
        PrimeFaces.current().executeScript("PF('dlgMaterial').show()");
    }

    /**
     * Opens the material whose ID the button posts.
     */
    public void prepareEdit() {
        LabControlMaterial material = labControlService.findMaterial(requestId("recordId"));
        if (material == null) {
            materialRequest().close();
            JsfUtil.addErrorMessage("This material is not available");
            fillItems();
            return;
        }
        openMaterial.set(materialRequest().open(new OpenMaterial(material, labControlService.stateOf(material))));
        PrimeFaces.current().executeScript("PF('dlgMaterial').show()");
    }

    public void save() {
        WindowRequest<OpenMaterial> request = materialRequest();
        if (!isPermitted()) {
            request.setError("You do not have the privilege to save");
            return;
        }
        OpenMaterial open = request.posted();
        if (open == null) {
            request.close();
            request.setError("Another record was opened. Close this window and open the record again.");
            return;
        }
        try {
            LabControlMaterial saved = labControlService.saveMaterial(open.material, open.openedState, sessionController.getLoggedUser());
            openMaterial.compareAndSet(open, null);
            request.close();
            JsfUtil.addSuccessMessage("Saved " + saved.getName());
            PrimeFaces.current().executeScript("PF('dlgMaterial').hide()");
        } catch (LabControlException ex) {
            request.setError(ex.getMessage());
        }
        fillItems();
    }

    /**
     * Opens the retire window for the material whose ID the button posts.
     */
    public void prepareRetire() {
        LabControlMaterial material = labControlService.findMaterial(requestId("recordId"));
        if (material == null) {
            retireRequest().close();
            JsfUtil.addErrorMessage("This material is not available");
            fillItems();
            return;
        }
        openRetire.set(retireRequest().open(new OpenMaterial(material, labControlService.stateOf(material))));
        PrimeFaces.current().executeScript("PF('dlgRetire').show()");
    }

    public void retire() {
        WindowRequest<OpenMaterial> request = retireRequest();
        if (!isPermitted()) {
            request.setError("You do not have the privilege to retire");
            return;
        }
        OpenMaterial open = request.posted();
        if (open == null) {
            request.close();
            request.setError("Another record was opened. Close this window and open the record again.");
            return;
        }
        try {
            labControlService.retireMaterial(open.material.getId(), open.openedState, request.getText(), sessionController.getLoggedUser());
            openRetire.compareAndSet(open, null);
            request.close();
            JsfUtil.addSuccessMessage("Retired");
            PrimeFaces.current().executeScript("PF('dlgRetire').hide()");
        } catch (LabControlException ex) {
            request.setError(ex.getMessage());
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
        OpenMaterial open = materialRequest().current(openMaterial.get());
        return open == null ? null : open.material;
    }

    /**
     * The window posts this before its other values.
     */
    public String getDraftKey() {
        return materialRequest().keyOf(openMaterial.get());
    }

    public void setDraftKey(String draftKey) {
        materialRequest().post(draftKey, openMaterial.get());
    }

    public String getDraftError() {
        return materialRequest().getError();
    }

    public LabControlMaterial getRetiring() {
        OpenMaterial open = retireRequest().current(openRetire.get());
        return open == null ? null : open.material;
    }

    /**
     * The window posts this before the reason.
     */
    public String getRetireKey() {
        return retireRequest().keyOf(openRetire.get());
    }

    public void setRetireKey(String retireKey) {
        retireRequest().post(retireKey, openRetire.get());
    }

    public String getRetireReason() {
        return retireRequest().getText();
    }

    public void setRetireReason(String retireReason) {
        retireRequest().setText(retireReason);
    }

    public String getRetireError() {
        return retireRequest().getError();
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
