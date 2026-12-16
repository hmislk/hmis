package com.divudi.bean.lab;

import com.divudi.bean.common.ItemController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.lab.AnalyzerConsumptionUsageType;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.lab.AnalyzerConsumption;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.facade.AnalyzerConsumptionFacade;
import com.divudi.core.util.JsfUtil;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
 * Records the reagent quantities that LIMS analyzers use.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
@Named
@SessionScoped
public class AnalyzerConsumptionController implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private AnalyzerConsumptionFacade ejbFacade;

    @Inject
    private SessionController sessionController;
    @Inject
    private ItemController itemController;

    private AnalyzerConsumption current;
    private AnalyzerConsumption editing;
    private Long submittedEditId;
    private List<AnalyzerConsumption> items;

    public AnalyzerConsumptionController() {
    }

    // <editor-fold defaultstate="collapsed" desc="Navigation">
    public String navigateToAnalyzerConsumption() {
        current = new AnalyzerConsumption();
        items = new ArrayList<>();
        return "/admin/lims/analyzer_consumption?faces-redirect=true";
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Actions">
    public void prepareAdd() {
        Machine selectedAnalyzer = current == null ? null : current.getAnalyzer();
        current = new AnalyzerConsumption();
        current.setAnalyzer(selectedAnalyzer);
    }

    public void onAnalyzerChange() {
        fillItems();
    }

    public void toEdit(AnalyzerConsumption ac) {
        if (ac == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return;
        }
        if (ac.getId() == null) {
            JsfUtil.addErrorMessage("This record is not saved yet");
            return;
        }
        submittedEditId = null;
        editing = ejbFacade.find(ac.getId());
        if (editing == null) {
            JsfUtil.addErrorMessage("This record is not available");
            return;
        }
        PrimeFaces.current().executeScript("PF('dlgEditConsumption').show()");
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
        ejbFacade.edit(editing);
        JsfUtil.addSuccessMessage("Updated");
        editing = null;
        submittedEditId = null;
        fillItems();
        PrimeFaces.current().executeScript("PF('dlgEditConsumption').hide()");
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

    private boolean isValidRecord(AnalyzerConsumption ac) {
        if (ac.getAnalyzer() == null) {
            JsfUtil.addErrorMessage("Select an analyzer");
            return false;
        }
        if (ac.getReagent() == null) {
            JsfUtil.addErrorMessage("Select a reagent");
            return false;
        }
        if (ac.getUsageType() == null) {
            JsfUtil.addErrorMessage("Select a usage type");
            return false;
        }
        if (ac.getQuantity() == null || ac.getQuantity() <= 0) {
            JsfUtil.addErrorMessage("Enter a quantity more than zero");
            return false;
        }
        if (ac.getUnit() == null) {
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
        Machine lastAnalyzer = current.getAnalyzer();
        current = new AnalyzerConsumption();
        current.setAnalyzer(lastAnalyzer);
        fillItems();
    }

    public void delete(AnalyzerConsumption ac) {
        if (ac == null || ac.getId() == null) {
            JsfUtil.addErrorMessage("Nothing to delete");
            return;
        }
        ac.setRetired(true);
        ac.setRetiredAt(new Date());
        ac.setRetirer(sessionController.getLoggedUser());
        ejbFacade.edit(ac);
        if (current != null && ac.equals(current)) {
            current = new AnalyzerConsumption();
            current.setAnalyzer(ac.getAnalyzer());
        }
        if (editing != null && ac.equals(editing)) {
            editing = null;
        }
        JsfUtil.addSuccessMessage("Deleted");
        fillItems();
    }

    /**
     * Lists the records of the analyzer selected in the details form.
     */
    public void fillItems() {
        Machine selectedAnalyzer = current == null ? null : current.getAnalyzer();
        if (selectedAnalyzer == null) {
            items = new ArrayList<>();
            return;
        }
        String jpql = "select ac from AnalyzerConsumption ac "
                + " where ac.retired=:ret "
                + " and ac.analyzer=:an "
                + " order by ac.createdAt desc";
        Map<String, Object> m = new HashMap<>();
        m.put("ret", false);
        m.put("an", selectedAnalyzer);
        items = ejbFacade.findByJpql(jpql, m);
        if (items == null) {
            items = new ArrayList<>();
        }
    }

    public List<Item> completeReagent(String query) {
        return itemController.completeItem(query,
                new Class[]{Amp.class},
                new DepartmentType[]{DepartmentType.Lab},
                30);
    }

    public AnalyzerConsumptionUsageType[] getUsageTypes() {
        return AnalyzerConsumptionUsageType.values();
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Getters and Setters">
    public AnalyzerConsumptionFacade getEjbFacade() {
        return ejbFacade;
    }

    public AnalyzerConsumption getCurrent() {
        if (current == null) {
            current = new AnalyzerConsumption();
        }
        return current;
    }

    public void setCurrent(AnalyzerConsumption current) {
        this.current = current;
    }

    public AnalyzerConsumption getEditing() {
        return editing;
    }

    public void setEditing(AnalyzerConsumption editing) {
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

    public List<AnalyzerConsumption> getItems() {
        if (items == null) {
            fillItems();
        }
        return items;
    }

    public void setItems(List<AnalyzerConsumption> items) {
        this.items = items;
    }

    // </editor-fold>

    @FacesConverter(forClass = AnalyzerConsumption.class)
    public static class AnalyzerConsumptionConverter implements Converter {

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
            AnalyzerConsumptionController controller = (AnalyzerConsumptionController) facesContext.getApplication().getELResolver()
                    .getValue(facesContext.getELContext(), null, "analyzerConsumptionController");
            return controller.getEjbFacade().find(key);
        }

        @Override
        public String getAsString(FacesContext facesContext, UIComponent component, Object object) {
            if (object == null) {
                return null;
            }
            if (object instanceof AnalyzerConsumption) {
                AnalyzerConsumption o = (AnalyzerConsumption) object;
                return o.getId() == null ? null : String.valueOf(o.getId());
            }
            throw new IllegalArgumentException("object " + object + " is of type "
                    + object.getClass().getName() + "; expected type: " + AnalyzerConsumption.class.getName());
        }
    }

}
