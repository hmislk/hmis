package com.divudi.bean.lab;

import com.divudi.bean.common.ItemController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.lab.InvestigationConsumptionUsageType;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.lab.AnalyzerTestConsumption;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.entity.pharmacy.Amp;
import com.divudi.core.facade.AnalyzerTestConsumptionFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.service.lab.AnalyzerTestConsumptionException;
import com.divudi.service.lab.AnalyzerTestConsumptionService;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.ejb.EJB;
import javax.faces.component.UIComponent;
import javax.faces.component.UIViewRoot;
import javax.faces.context.FacesContext;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;
import org.primefaces.PrimeFaces;
import org.primefaces.component.datatable.DataTable;

/**
 * The Analyzer Reagent Rules page: the reagent rules of one analyzer, for each
 * test code or for each run. View scoped, so each browser tab keeps its own
 * analyzer and its own open record.
 */
@Named
@ViewScoped
public class AnalyzerTestConsumptionController implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    AnalyzerTestConsumptionService ruleService;
    @EJB
    AnalyzerTestConsumptionFacade ruleFacade;

    @Inject
    SessionController sessionController;
    @Inject
    WebUserController webUserController;
    @Inject
    private ItemController itemController;

    private AnalyzerTestConsumption current = new AnalyzerTestConsumption();
    private AnalyzerTestConsumption loaded;
    private AnalyzerTestConsumption editing;
    private Map<String, String> testCodes = new LinkedHashMap<>();
    private List<AnalyzerTestConsumption> items = new ArrayList<>();

    // <editor-fold defaultstate="collapsed" desc="Actions">
    /**
     * The page needs the Lab Administration privilege.
     */
    public boolean isAuthorized() {
        return sessionController.getLoggedUser() != null
                && webUserController.hasPrivilege("LabAdiministrator");
    }

    private boolean isRefused() {
        if (isAuthorized()) {
            return false;
        }
        JsfUtil.addErrorMessage("You need the Lab Administration privilege for this page");
        return true;
    }

    /**
     * Clears the form and keeps the analyzer.
     */
    public void prepareAdd() {
        Machine selected = current.getMachine();
        current = new AnalyzerTestConsumption();
        current.setMachine(selected);
    }

    public void onAnalyzerChange() {
        if (isRefused()) {
            return;
        }
        fillItems();
    }

    public void save() {
        if (isRefused()) {
            return;
        }
        AnalyzerTestConsumption saved = null;
        try {
            useVisibleTestCode(current, "frmReagentRules:acTestCode_input");
            saved = ruleService.add(current, sessionController.getLoggedUser());
            JsfUtil.addSuccessMessage("Saved");
            prepareAdd();
        } catch (AnalyzerTestConsumptionException e) {
            JsfUtil.addErrorMessage(e.getMessage());
        }
        fillItems();
        if (saved != null) {
            showFirst(saved.getId());
        }
    }

    /**
     * Takes the test code from the visible text of the field. Text can enter the
     * field without a key or paste event (a drag of text, some input methods).
     * Then the value that the autocomplete posts is empty or old.
     */
    private void useVisibleTestCode(AnalyzerTestConsumption rule, String inputId) {
        String visible = FacesContext.getCurrentInstance().getExternalContext().getRequestParameterMap().get(inputId);
        if (visible == null) {
            throw new AnalyzerTestConsumptionException("The test code was not received. Open the page again.");
        }
        rule.setTestCode(visible);
    }

    /**
     * Puts the new rule in the first row, and shows the first page of the table
     * with no filter and no sort, so the user sees the new rule.
     */
    private void showFirst(Long ruleId) {
        items.sort(Comparator.comparing(r -> !Objects.equals(r.getId(), ruleId)));
        UIViewRoot view = FacesContext.getCurrentInstance().getViewRoot();
        UIComponent table = view == null ? null : view.findComponent("frmReagentRules:tbl");
        if (table instanceof DataTable) {
            ((DataTable) table).reset();
        }
    }

    public void toEdit(AnalyzerTestConsumption rule) {
        if (isRefused()) {
            return;
        }
        loaded = rule == null || rule.getId() == null ? null : ruleFacade.findWithoutCache(rule.getId());
        if (loaded == null || loaded.isRetired()) {
            cancelEdit();
            fillItems();
            JsfUtil.addErrorMessage("This rule is not available. It was deleted.");
            return;
        }
        editing = AnalyzerTestConsumptionService.copyForEdit(loaded);
        PrimeFaces.current().executeScript("PF('dlgEditRule').show()");
    }

    /**
     * Reloads the list also after a refusal, because another user can have
     * changed or deleted the rule.
     */
    public void saveEdit() {
        if (isRefused()) {
            return;
        }
        if (editing == null) {
            JsfUtil.addErrorMessage("Nothing to update");
            return;
        }
        try {
            useVisibleTestCode(editing, "frmEditRule:acEditTestCode_input");
            ruleService.update(loaded, editing, sessionController.getLoggedUser());
            JsfUtil.addSuccessMessage("Updated");
            cancelEdit();
            PrimeFaces.current().executeScript("PF('dlgEditRule').hide()");
        } catch (AnalyzerTestConsumptionException e) {
            JsfUtil.addErrorMessage(e.getMessage());
        }
        fillItems();
    }

    public void cancelEdit() {
        loaded = null;
        editing = null;
    }

    public void retire(AnalyzerTestConsumption rule) {
        if (isRefused()) {
            return;
        }
        try {
            ruleService.retire(rule == null ? null : rule.getId(), sessionController.getLoggedUser());
            JsfUtil.addSuccessMessage("Deleted");
        } catch (AnalyzerTestConsumptionException e) {
            JsfUtil.addErrorMessage(e.getMessage());
        }
        fillItems();
    }

    private void fillItems() {
        Machine selected = current.getMachine();
        items = ruleService.findActiveRules(selected == null ? null : selected.getId());
    }

    /**
     * Suggests the test codes of the analyzer. The user can type a code that is
     * not in the list.
     */
    public List<String> completeTestCode(String query) {
        if (!isAuthorized()) {
            return new ArrayList<>();
        }
        Machine machine = editing != null ? editing.getMachine() : current.getMachine();
        testCodes = ruleService.findTestCodes(machine == null ? null : machine.getId(), query);
        return new ArrayList<>(testCodes.keySet());
    }

    /**
     * Where a suggested test code comes from, for example "Result code: Glucose".
     */
    public String testCodeSource(String testCode) {
        return testCodes.get(testCode);
    }

    public List<Item> completeReagent(String query) {
        if (!isAuthorized()) {
            return new ArrayList<>();
        }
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
    public AnalyzerTestConsumption getCurrent() {
        return current;
    }

    public AnalyzerTestConsumption getEditing() {
        return editing;
    }

    public List<AnalyzerTestConsumption> getItems() {
        return items;
    }
    // </editor-fold>

}
