package com.divudi.bean.lab;

import com.divudi.bean.common.ItemController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.lab.InvestigationConsumptionUsageType;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.InvestigationConsumption;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.facade.InvestigationConsumptionFacade;
import com.divudi.core.util.JsfUtil;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
 * Records the reagent quantities that LIMS investigations use. The page opens
 * from the Manage tab of the Investigation admin page for one investigation.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
@Named
@SessionScoped
public class InvestigationConsumptionController implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private InvestigationConsumptionFacade ejbFacade;

    @Inject
    private SessionController sessionController;
    @Inject
    private ItemController itemController;
    @Inject
    private InvestigationController investigationController;

    private Investigation investigation;
    private InvestigationConsumption current;
    private InvestigationConsumption editing;
    private Long submittedEditId;
    private Long submittedInvestigationId;
    private Long itemsInvestigationId;
    private List<InvestigationConsumption> items;

    public InvestigationConsumptionController() {
    }

    // <editor-fold defaultstate="collapsed" desc="Navigation">
    /**
     * Opens the consumption page for the investigation open on the
     * Investigation admin page.
     */
    public String navigateToInvestigationConsumption() {
        Investigation selected = investigationController.getCurrent();
        if (selected == null || selected.getId() == null) {
            JsfUtil.addErrorMessage("Save the investigation first");
            return null;
        }
        investigation = selected;
        current = new InvestigationConsumption();
        editing = null;
        submittedEditId = null;
        fillItems();
        return "/admin/lims/investigation_consumption?faces-redirect=true";
    }

    /**
     * Goes back to the investigation that this page shows. The Back button
     * posts that investigation's ID, because another tab can change the
     * investigation held in this session.
     */
    public String navigateBackToInvestigation() {
        Long shownId = requestId("investigationId");
        Investigation shown = shownId == null ? investigation
                : investigationController.getEjbFacade().find(shownId);
        if (shown != null) {
            investigationController.setCurrent(shown);
        }
        return "/admin/lims/investigation?faces-redirect=true";
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Actions">
    public void prepareAdd() {
        current = new InvestigationConsumption();
    }

    public void toEdit(InvestigationConsumption ic) {
        if (ic == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return;
        }
        if (ic.getId() == null) {
            JsfUtil.addErrorMessage("This record is not saved yet");
            return;
        }
        if (!isInvestigationOnScreenSelected() || !isRowOnScreen(ic)) {
            return;
        }
        submittedEditId = null;
        editing = ejbFacade.find(ic.getId());
        if (editing == null) {
            JsfUtil.addErrorMessage("This record is not available");
            return;
        }
        PrimeFaces.current().executeScript("PF('dlgEditInvestigationConsumption').show()");
    }

    /**
     * Saves the record that is open in the Edit popup.
     */
    public void saveEdit() {
        if (editing == null || editing.getId() == null) {
            JsfUtil.addErrorMessage("Nothing to update");
            return;
        }
        if (submittedEditId == null || !submittedEditId.equals(editing.getId())) {
            // Another tab opened a different record in this session after this popup opened.
            // Keep that tab's record, but reload it so the values this stale popup submitted
            // are dropped and never saved to the wrong record.
            editing = ejbFacade.find(editing.getId());
            submittedEditId = null;
            JsfUtil.addErrorMessage("Another record was opened for editing. Close this popup and open the record again.");
            return;
        }
        if (!isValidRecord(editing)) {
            return;
        }
        // Apply the popup values to the record as it is now in the database, so a
        // record that another session deleted is not brought back.
        InvestigationConsumption persisted = ejbFacade.find(editing.getId());
        if (persisted == null || persisted.isRetired()) {
            editing = null;
            submittedEditId = null;
            JsfUtil.addErrorMessage("This record was deleted. Close this popup.");
            fillItems();
            return;
        }
        persisted.setReagent(editing.getReagent());
        persisted.setUsageType(editing.getUsageType());
        persisted.setQuantity(editing.getQuantity());
        persisted.setUnit(editing.getUnit());
        ejbFacade.edit(persisted);
        JsfUtil.addSuccessMessage("Updated");
        editing = null;
        submittedEditId = null;
        fillItems();
        PrimeFaces.current().executeScript("PF('dlgEditInvestigationConsumption').hide()");
    }

    /**
     * Clears the Edit popup state only when the closing popup owns the record
     * held in this session, so a stale tab cannot clear another tab's record.
     */
    public void cancelEdit() {
        if (editing != null && editing.getId() != null && editing.getId().equals(submittedEditId)) {
            editing = null;
        }
        submittedEditId = null;
    }

    private boolean isValidRecord(InvestigationConsumption ic) {
        if (ic.getInvestigation() == null) {
            JsfUtil.addErrorMessage("Select an investigation");
            return false;
        }
        if (ic.getReagent() == null) {
            JsfUtil.addErrorMessage("Select a reagent");
            return false;
        }
        if (ic.getUsageType() == null) {
            JsfUtil.addErrorMessage("Select a usage type");
            return false;
        }
        if (ic.getQuantity() == null || ic.getQuantity() <= 0) {
            JsfUtil.addErrorMessage("Enter a quantity more than zero");
            return false;
        }
        if (ic.getUnit() == null) {
            JsfUtil.addErrorMessage("Select a unit");
            return false;
        }
        return true;
    }

    public void save() {
        if (current == null) {
            JsfUtil.addErrorMessage("Nothing to save");
            return;
        }
        if (!isInvestigationOnScreenSelected()) {
            return;
        }
        current.setInvestigation(getSelectedInvestigation());
        if (!isValidRecord(current)) {
            return;
        }
        if (current.getId() == null) {
            current.setCreatedAt(new Date());
            current.setCreater(sessionController.getLoggedUser());
            ejbFacade.create(current);
            JsfUtil.addSuccessMessage("Saved");
        } else {
            ejbFacade.edit(current);
            JsfUtil.addSuccessMessage("Updated");
        }
        current = new InvestigationConsumption();
        fillItems();
    }

    public void delete(InvestigationConsumption ic) {
        if (ic == null || ic.getId() == null) {
            JsfUtil.addErrorMessage("Nothing to delete");
            return;
        }
        if (!isInvestigationOnScreenSelected() || !isRowOnScreen(ic)) {
            return;
        }
        // Retire the record as it is now in the database, not the row copy.
        InvestigationConsumption persisted = ejbFacade.find(ic.getId());
        if (persisted == null || persisted.isRetired()) {
            JsfUtil.addErrorMessage("This record is already deleted");
            fillItems();
            return;
        }
        persisted.setRetired(true);
        persisted.setRetiredAt(new Date());
        persisted.setRetirer(sessionController.getLoggedUser());
        ejbFacade.edit(persisted);
        if (current != null && ic.equals(current)) {
            current = new InvestigationConsumption();
        }
        if (editing != null && ic.equals(editing)) {
            editing = null;
        }
        JsfUtil.addSuccessMessage("Deleted");
        fillItems();
    }

    /**
     * Lists the records of the investigation this page was opened for.
     */
    public void fillItems() {
        Investigation selected = getSelectedInvestigation();
        itemsInvestigationId = selected == null ? null : selected.getId();
        if (selected == null) {
            items = new ArrayList<>();
            return;
        }
        String jpql = "select ic from InvestigationConsumption ic "
                + " where ic.retired=:ret "
                + " and ic.investigation=:inv "
                + " order by ic.createdAt desc";
        Map<String, Object> m = new HashMap<>();
        m.put("ret", false);
        m.put("inv", selected);
        items = ejbFacade.findByJpql(jpql, m);
        if (items == null) {
            items = new ArrayList<>();
        }
    }

    /**
     * True when the investigation the page shows is still the one held in
     * this session. The page posts the ID it shows from a hidden field that no
     * action re-renders, so a stale tab keeps its own ID and stays blocked
     * until the user opens the page again.
     */
    private boolean isInvestigationOnScreenSelected() {
        Investigation selected = getSelectedInvestigation();
        Long submitted = submittedInvestigationId;
        submittedInvestigationId = null;
        if (selected != null && selected.getId().equals(submitted)) {
            return true;
        }
        JsfUtil.addErrorMessage("Another investigation was opened. Open this investigation again from the Investigation page.");
        return false;
    }

    /**
     * True when the row the user clicked is the record it showed. The button
     * posts the record ID, so a list that changed in another tab cannot make
     * the click act on a different record.
     */
    private boolean isRowOnScreen(InvestigationConsumption ic) {
        Long shownId = requestId("recordId");
        if (shownId != null && shownId.equals(ic.getId())) {
            return true;
        }
        fillItems();
        JsfUtil.addErrorMessage("The list changed. Check the records and try again.");
        return false;
    }

    private static Long requestId(String name) {
        String value = FacesContext.getCurrentInstance().getExternalContext().getRequestParameterMap().get(name);
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * The saved investigation this page was opened for, or null.
     */
    private Investigation getSelectedInvestigation() {
        if (investigation == null || investigation.getId() == null) {
            return null;
        }
        return investigation;
    }

    public List<Item> completeReagent(String query) {
        return itemController.completeItem(query,
                new Class[]{Amp.class},
                new DepartmentType[]{DepartmentType.Lab},
                30);
    }

    public InvestigationConsumptionUsageType[] getUsageTypes() {
        return InvestigationConsumptionUsageType.values();
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Getters and Setters">
    public InvestigationConsumptionFacade getEjbFacade() {
        return ejbFacade;
    }

    public InvestigationConsumption getCurrent() {
        if (current == null) {
            current = new InvestigationConsumption();
        }
        return current;
    }

    public void setCurrent(InvestigationConsumption current) {
        this.current = current;
    }

    public InvestigationConsumption getEditing() {
        return editing;
    }

    public void setEditing(InvestigationConsumption editing) {
        this.editing = editing;
    }

    /**
     * The ID of the record the Edit popup shows. The popup posts it back so
     * that saveEdit() can reject a save when another tab changed the record
     * held in this session.
     */
    public Long getEditId() {
        return editing == null ? null : editing.getId();
    }

    public void setEditId(Long editId) {
        this.submittedEditId = editId;
    }

    /**
     * The ID of the investigation the page shows. The page posts it back so
     * that save() can reject a save when another tab opened a different
     * investigation in this session.
     */
    public Long getInvestigationId() {
        Investigation selected = getSelectedInvestigation();
        return selected == null ? null : selected.getId();
    }

    public void setInvestigationId(Long investigationId) {
        this.submittedInvestigationId = investigationId;
    }

    public Investigation getInvestigation() {
        return investigation;
    }

    public List<InvestigationConsumption> getItems() {
        if (items == null || !Objects.equals(itemsInvestigationId, getInvestigationId())) {
            fillItems();
        }
        return items;
    }

    public void setItems(List<InvestigationConsumption> items) {
        this.items = items;
    }

    // </editor-fold>

    @FacesConverter(forClass = InvestigationConsumption.class)
    public static class InvestigationConsumptionConverter implements Converter {

        @Override
        public Object getAsObject(FacesContext facesContext, UIComponent component, String value) {
            if (value == null || value.isEmpty()) {
                return null;
            }
            Long key;
            try {
                key = Long.valueOf(value);
            } catch (NumberFormatException e) {
                return null;
            }
            InvestigationConsumptionController controller = (InvestigationConsumptionController) facesContext.getApplication().getELResolver()
                    .getValue(facesContext.getELContext(), null, "investigationConsumptionController");
            return controller.getEjbFacade().find(key);
        }

        @Override
        public String getAsString(FacesContext facesContext, UIComponent component, Object object) {
            if (object == null) {
                return null;
            }
            if (object instanceof InvestigationConsumption) {
                InvestigationConsumption o = (InvestigationConsumption) object;
                return o.getId() == null ? null : String.valueOf(o.getId());
            }
            throw new IllegalArgumentException("object " + object + " is of type "
                    + object.getClass().getName() + "; expected type: " + InvestigationConsumption.class.getName());
        }
    }

}
