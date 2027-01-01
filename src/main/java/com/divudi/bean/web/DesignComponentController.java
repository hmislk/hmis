package com.divudi.bean.web;

import com.divudi.core.data.web.ComponentDataType;
import com.divudi.core.data.web.ComponentPresentationType;
import com.divudi.core.entity.web.DesignComponent;
import com.divudi.core.entity.web.DesignComponentChoice;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.web.ComponentMappingType;
import com.divudi.core.facade.web.DesignComponentChoiceFacade;
import com.divudi.core.facade.web.DesignComponentFacade;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.web.DesignComponentDepartment;
import com.divudi.core.facade.DesignComponentDepartmentFacade;
import com.divudi.core.util.forms.FormCalculator;
import com.divudi.service.forms.ClinicalFormImportService;
import java.util.HashSet;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.Date;
import java.util.Objects;
import java.util.regex.Pattern;
import javax.inject.Inject;
import javax.inject.Named;
import javax.enterprise.context.SessionScoped;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.ejb.EJB;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.faces.convert.Converter;
import javax.faces.convert.FacesConverter;

/**
 *
 * @author Senula Nanayakkara
 */
@Named
@SessionScoped
public class DesignComponentController implements Serializable {

    private static final Logger LOGGER = Logger.getLogger(DesignComponentController.class.getName());

    @EJB
    DesignComponentFacade facade;
    @EJB
    DesignComponentChoiceFacade choiceFacade;
    @EJB
    private DesignComponentDepartmentFacade departmentLinkFacade;
    @EJB
    private ClinicalFormImportService clinicalFormImportService;
    @Inject
    private SessionController sessionController;
    @Inject
    private WebUserController webUserController;
    private static final Set<ComponentPresentationType> SHORT_TEXT_TYPES = EnumSet.of(
            ComponentPresentationType.Input_text,
            ComponentPresentationType.SelectOneMenu,
            ComponentPresentationType.SelectOneRadio,
            ComponentPresentationType.SelectOneListBox,
            ComponentPresentationType.AutoComplete
    );
    private static final Set<ComponentPresentationType> LONG_TEXT_TYPES = EnumSet.of(
            ComponentPresentationType.Input_text_Area,
            ComponentPresentationType.TextEditor,
            ComponentPresentationType.SelectCheckBoxMenu,
            ComponentPresentationType.SelectManyButton,
            ComponentPresentationType.MultiSelectListBox
    );
    private static final Set<ComponentPresentationType> NUMERIC_TYPES = EnumSet.of(
            ComponentPresentationType.Input_Number,
            ComponentPresentationType.Spinner,
            ComponentPresentationType.Slider
    );
    private static final Set<ComponentPresentationType> BOOLEAN_TYPES = EnumSet.of(
            ComponentPresentationType.SelectBooleanCheckBox,
            ComponentPresentationType.SelectBooleanButton,
            ComponentPresentationType.ToggleSwitch,
            ComponentPresentationType.TriStateCheckBox
    );
    private static final Set<ComponentPresentationType> CHOICE_TYPES = EnumSet.of(
            ComponentPresentationType.SelectOneMenu,
            ComponentPresentationType.SelectOneRadio,
            ComponentPresentationType.SelectOneListBox,
            ComponentPresentationType.SelectCheckBoxMenu,
            ComponentPresentationType.SelectManyButton,
            ComponentPresentationType.MultiSelectListBox,
            ComponentPresentationType.AutoComplete
    );

    private int manageEmrIndex;
    private DesignComponent current;
    private List<DesignComponent> list;
    private DesignComponent currentDataEntryForm;
    private List<DesignComponent> listOfDataEntryForms;
    private DesignComponent currentDataEntryItem;
    private List<DesignComponent> listOfDataEntryItems;
    private List<DesignComponentChoice> currentItemChoices;
    private List<DesignComponentChoice> choicesToRetire;
    private DesignComponentChoice currentChoice;
    // Departments of the form on the designer page
    private List<DesignComponentDepartment> formDepartments;
    private Long formDepartmentsFormId;
    private Department departmentToAdd;
    // Forms that can be the parent of the form on the designer page
    private List<DesignComponent> parentFormOptions;
    private DesignComponent parentFormOptionsFor;
    private String importJson;

    public List<ComponentPresentationType> getComponentPresentationTypes() {
        return Arrays.asList(ComponentPresentationType.values());
    }

    public List<ComponentMappingType> getComponentMappingTypes() {
        return Arrays.asList(ComponentMappingType.values());
    }

    public List<ComponentDataType> getComponentDataTypes() {
        return Arrays.asList(ComponentDataType.values());
    }

    public DesignComponent getCurrent() {
        return current;
    }

    public void setCurrent(DesignComponent current) {
        this.current = current;
    }

    public List<DesignComponent> getList() {
        if (list == null) {
            list = new ArrayList<>();
        }
        return list;
    }

    public void setList(List<DesignComponent> list) {
        this.list = list;
    }

    @Deprecated
    public String navigateToAddDesignComponent() {
        current = new DesignComponent();
        return "/webcontent/design_component?faces-redirect=true";
    }

    public String navigateToAddNewDataEntryForm() {
        currentDataEntryForm = new DesignComponent();
        currentDataEntryForm.setComponentPresentationType(ComponentPresentationType.DataEntryForm);
        listOfDataEntryItems = new ArrayList<>();
        forgetFormSettings();
        return "/forms/data_entry_form?faces-redirect=true";
    }

    public String navigateToEditDesignComponent() {
        if (currentDataEntryItem == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return "";
        }
        currentItemChoices = loadChoicesForItem(currentDataEntryItem);
        currentChoice = new DesignComponentChoice();
        return "/forms/data_entry_item?faces-redirect=true";
    }

    public String navigateToEditDataEntryForm() {
        if (currentDataEntryForm == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return "";
        }
        listOfDataEntryItems = listItemsOfDataEntryForm(currentDataEntryForm);
        forgetFormSettings();
        return "/forms/data_entry_form?faces-redirect=true";
    }

    public String navigateToListDataEntryForms() {
        listOfDataEntryForms = listDataEntryForms();
        return "/forms/data_entry_forms?faces-redirect=true";
    }

    public String navigateToListDataEntryItems() {

        listOfDataEntryItems = listDataEntryForms();
        return "/forms/data_entry_items?faces-redirect=true";
    }

    public String navigateToAddComponentsToDataEntryForm() {
        if (currentDataEntryForm == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return "";
        }

        if (currentDataEntryForm.getId() == null) {
            JsfUtil.addErrorMessage("Please save first");
            return "";
        }

        currentDataEntryItem = new DesignComponent();
        currentDataEntryItem.setDataEntryForm(currentDataEntryForm);
        currentItemChoices = new ArrayList<>();
        choicesToRetire = new ArrayList<>();
        currentChoice = new DesignComponentChoice();
        return "/forms/data_entry_item?faces-redirect=true";
    }

    public String navigateToListComponentsOfDataEntryForm() {
        if (currentDataEntryForm == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return "";
        }

        if (currentDataEntryForm.getId() == null) {
            JsfUtil.addErrorMessage("Please save first");
            return "";
        }

        listOfDataEntryItems = listItemsOfDataEntryForm(currentDataEntryForm);
        return "/forms/data_entry_items?faces-redirect=true";
    }

    public void saveCurrent() {
        if (current == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return;
        }

        if (current.getId() == null) {
            facade.create(current);
        } else {
            facade.edit(current);
        }
    }

    public void saveCurrentDataEntryForm() {
        if (currentDataEntryForm == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return;
        }

        if (!validateParentForm(currentDataEntryForm)) {
            return;
        }

        if (currentDataEntryForm.getId() == null) {
            facade.create(currentDataEntryForm);
            getListOfDataEntryForms().add(currentDataEntryForm);
            listOfDataEntryItems = new ArrayList<>();
        } else {
            currentDataEntryForm.setFormVersion(nextVersion(currentDataEntryForm));
            facade.edit(currentDataEntryForm);
        }
    }

    public DesignComponentFacade getFacade() {
        return facade;
    }

    public void saveDataEntryItemOfForm() {
        if (currentDataEntryItem == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return;
        }

        if (currentDataEntryItem.getId() == null) {
            facade.create(currentDataEntryItem);
        } else {
            facade.edit(currentDataEntryItem);
        }
        bumpFormVersion(currentDataEntryItem.getDataEntryForm());
        getListOfDataEntryItems().add(currentDataEntryItem);
        currentDataEntryItem = new DesignComponent();
    }

    public String saveDataEntryComponentOfForm() {
        if (currentDataEntryItem == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return null;
        }

        if (!validatePresentationDataTypeCombination(currentDataEntryItem)) {
            return null;
        }

        if (!validateClinicalSettings(currentDataEntryItem)) {
            return null;
        }

        if (currentDataEntryItem.getId() == null) {
            facade.create(currentDataEntryItem);
            getListOfDataEntryItems().add(currentDataEntryItem);
        } else {
            facade.edit(currentDataEntryItem);
        }

        saveCurrentChoices();
        bumpFormVersion(currentDataEntryItem.getDataEntryForm());
        currentDataEntryItem = new DesignComponent();
        currentItemChoices = new ArrayList<>();
        choicesToRetire = new ArrayList<>();
        currentChoice = new DesignComponentChoice();
        return navigateToListComponentsOfDataEntryForm();
    }

    private void listItems() {
        String jpql = "select d "
                + " from DesignComponent d";
        list = facade.findByJpql(jpql);
    }

    private List<DesignComponent> listDataEntryForms() {
        List<DesignComponent> designComponents;
        String jpql = "select d "
                + " from DesignComponent d"
                + " where d.componentPresentationType=:pt"
                + " and d.retired=:ret";
        Map m = new HashMap();
        m.put("pt", ComponentPresentationType.DataEntryForm);
        m.put("ret", false);
        designComponents = facade.findByJpql(jpql, m);

        return designComponents;
    }

    private List<DesignComponent> listItemsOfDataEntryForm(DesignComponent dataEntryForm) {
        List<DesignComponent> designComponents;
        String jpql = "select d "
                + " from DesignComponent d"
                + " where d.dataEntryForm=:def"
                + " and d.retired=:ret"
                + " order by d.orderNo";
        Map m = new HashMap();
        m.put("def", dataEntryForm);
        m.put("ret", false);
        designComponents = facade.findByJpql(jpql, m);

        return designComponents;
    }

    public void removeDataEntryItem(DesignComponent item) {
        if (item == null || item.getId() == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return;
        }
        item.setRetired(true);
        facade.edit(item);
        bumpFormVersion(item.getDataEntryForm());
        if (currentDataEntryForm != null) {
            listOfDataEntryItems = listItemsOfDataEntryForm(currentDataEntryForm);
        }
        JsfUtil.addSuccessMessage("Removed");
    }

    private boolean validatePresentationDataTypeCombination(DesignComponent item) {
        ComponentPresentationType pt = item.getComponentPresentationType();
        ComponentDataType dt = item.getComponentDataType();
        if (pt == null) {
            JsfUtil.addErrorMessage("Please select an Input Type");
            return false;
        }
        if (dt == null) {
            JsfUtil.addErrorMessage("Please select a Data Type");
            return false;
        }
        if (SHORT_TEXT_TYPES.contains(pt) && dt != ComponentDataType.Short_Text) {
            JsfUtil.addErrorMessage(pt + " requires Data Type: Short_Text");
            return false;
        }
        if (LONG_TEXT_TYPES.contains(pt) && dt != ComponentDataType.Long_Text) {
            JsfUtil.addErrorMessage(pt + " requires Data Type: Long_Text");
            return false;
        }
        if (NUMERIC_TYPES.contains(pt)
                && dt != ComponentDataType.Double
                && dt != ComponentDataType.Integer
                && dt != ComponentDataType.Long
                && dt != ComponentDataType.Short) {
            JsfUtil.addErrorMessage(pt + " requires a numeric Data Type (Double, Integer, Long or Short)");
            return false;
        }
        if (BOOLEAN_TYPES.contains(pt) && dt != ComponentDataType.Boolean) {
            JsfUtil.addErrorMessage(pt + " requires Data Type: Boolean");
            return false;
        }
        if (pt == ComponentPresentationType.Rating && dt != ComponentDataType.Integer) {
            JsfUtil.addErrorMessage("Rating requires Data Type: Integer");
            return false;
        }
        if (pt == ComponentPresentationType.Calendar && dt != ComponentDataType.Date) {
            JsfUtil.addErrorMessage("Calendar requires Data Type: Date");
            return false;
        }
        if (pt == ComponentPresentationType.Signature && dt != ComponentDataType.Long_Text) {
            JsfUtil.addErrorMessage("Signature requires Data Type: Long_Text (stored as Base64 string by PrimeFaces)");
            return false;
        }
        return true;
    }

    // <editor-fold defaultstate="collapsed" desc="Clinical form settings">
    private void forgetFormSettings() {
        formDepartments = null;
        formDepartmentsFormId = null;
        departmentToAdd = null;
        parentFormOptions = null;
        parentFormOptionsFor = null;
    }

    private static int nextVersion(DesignComponent form) {
        return (form.getFormVersion() == null ? 1 : form.getFormVersion()) + 1;
    }

    /**
     * A change of a field or a choice is a new version of its form. The form is
     * read again, so that unsaved text on the form page is not written.
     */
    private void bumpFormVersion(DesignComponent form) {
        if (form == null || form.getId() == null) {
            return;
        }
        DesignComponent saved = facade.find(form.getId());
        if (saved == null) {
            return;
        }
        int version = nextVersion(saved);
        saved.setFormVersion(version);
        facade.edit(saved);
        form.setFormVersion(version);
        if (currentDataEntryForm != null && Objects.equals(currentDataEntryForm.getId(), saved.getId())) {
            currentDataEntryForm.setFormVersion(version);
        }
    }

    private boolean hasChildForms(DesignComponent form) {
        if (form == null || form.getId() == null) {
            return false;
        }
        String jpql = "select d "
                + " from DesignComponent d"
                + " where d.parent=:parent"
                + " and d.componentPresentationType=:pt"
                + " and d.retired=:ret";
        Map<String, Object> m = new HashMap<>();
        m.put("parent", form);
        m.put("pt", ComponentPresentationType.DataEntryForm);
        m.put("ret", false);
        return !facade.findByJpql(jpql, m).isEmpty();
    }

    /**
     * Only one level of child forms is allowed.
     */
    private boolean validateParentForm(DesignComponent form) {
        DesignComponent parent = form.getParent();
        if (parent == null) {
            return true;
        }
        if (parent.getParent() != null || Objects.equals(parent.getId(), form.getId()) && form.getId() != null) {
            JsfUtil.addErrorMessage("Select a top level form as the parent form.");
            return false;
        }
        if (hasChildForms(form)) {
            JsfUtil.addErrorMessage("This form has child forms. It cannot have a parent form.");
            return false;
        }
        return true;
    }

    public List<DesignComponent> getParentFormOptions() {
        if (currentDataEntryForm == null) {
            return new ArrayList<>();
        }
        if (parentFormOptions == null || parentFormOptionsFor != currentDataEntryForm) {
            parentFormOptions = new ArrayList<>();
            parentFormOptionsFor = currentDataEntryForm;
            if (!hasChildForms(currentDataEntryForm)) {
                for (DesignComponent form : listDataEntryForms()) {
                    if (form.getParent() == null && !Objects.equals(form.getId(), currentDataEntryForm.getId())) {
                        parentFormOptions.add(form);
                    }
                }
            }
            DesignComponent parent = currentDataEntryForm.getParent();
            if (parent != null && !parentFormOptions.contains(parent)) {
                parentFormOptions.add(parent);
            }
        }
        return parentFormOptions;
    }

    public List<DesignComponentDepartment> getFormDepartments() {
        if (currentDataEntryForm == null || currentDataEntryForm.getId() == null) {
            return new ArrayList<>();
        }
        if (formDepartments == null || !currentDataEntryForm.getId().equals(formDepartmentsFormId)) {
            String jpql = "select d "
                    + " from DesignComponentDepartment d"
                    + " where d.designComponent=:form"
                    + " and d.retired=:ret"
                    + " order by d.id";
            Map<String, Object> m = new HashMap<>();
            m.put("form", currentDataEntryForm);
            m.put("ret", false);
            formDepartments = departmentLinkFacade.findByJpql(jpql, m);
            formDepartmentsFormId = currentDataEntryForm.getId();
        }
        return formDepartments;
    }

    public void addFormDepartment() {
        if (currentDataEntryForm == null || currentDataEntryForm.getId() == null) {
            JsfUtil.addErrorMessage("Please save first");
            return;
        }
        if (departmentToAdd == null) {
            JsfUtil.addErrorMessage("Select a department.");
            return;
        }
        for (DesignComponentDepartment link : getFormDepartments()) {
            if (departmentToAdd.equals(link.getDepartment())) {
                JsfUtil.addErrorMessage("The department is already in the list.");
                return;
            }
        }
        DesignComponentDepartment link = new DesignComponentDepartment();
        link.setDesignComponent(currentDataEntryForm);
        link.setDepartment(departmentToAdd);
        link.setCreater(sessionController.getLoggedUser());
        link.setCreatedAt(new Date());
        departmentLinkFacade.create(link);
        departmentToAdd = null;
        formDepartments = null;
    }

    public void removeFormDepartment(DesignComponentDepartment link) {
        if (link == null || link.getId() == null) {
            JsfUtil.addErrorMessage("Nothing selected");
            return;
        }
        link.setRetired(true);
        link.setRetirer(sessionController.getLoggedUser());
        link.setRetiredAt(new Date());
        departmentLinkFacade.edit(link);
        formDepartments = null;
    }

    private static String trimToNull(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }

    private static boolean refersTo(String script, String code) {
        return script != null && code != null
                && Pattern.compile("(?<![A-Za-z0-9_$.])" + Pattern.quote(code) + "(?![A-Za-z0-9_$])")
                        .matcher(script).find();
    }

    /**
     * Checks the settings that only clinical forms use. A field without any of
     * them is saved as before.
     */
    private boolean validateClinicalSettings(DesignComponent item) {
        item.setSectionTitle(trimToNull(item.getSectionTitle()));
        item.setUnit(trimToNull(item.getUnit()));
        item.setRepeatGroup(trimToNull(item.getRepeatGroup()));
        item.setCalculationScript(trimToNull(item.getCalculationScript()));
        item.setEncounterTarget(trimToNull(item.getEncounterTarget()));
        if (item.getMaxLength() != null && item.getMaxLength() <= 0) {
            item.setMaxLength(null);
        }
        boolean numeric = NUMERIC_TYPES.contains(item.getComponentPresentationType());
        if (!numeric) {
            // These inputs are hidden for other types, so clear what is left.
            item.setDecimalPlaces(null);
            item.setUnit(null);
            item.setEncounterTarget(null);
        }
        if (item.getCalculationScript() != null
                && item.getComponentPresentationType() != ComponentPresentationType.Input_Number) {
            JsfUtil.addErrorMessage("A calculated field must use the Input Type Input_Number.");
            return false;
        }
        if (item.getEncounterTarget() != null && item.getRepeatGroup() != null) {
            JsfUtil.addErrorMessage("A field in a repeat group cannot be written to the visit.");
            return false;
        }

        String code = trimToNull(item.getCode());
        if (item.getCode() != null) {
            item.setCode(code);
        }
        if (item.getDataEntryForm() == null) {
            return true;
        }
        boolean duplicate = false;
        boolean referred = refersTo(item.getCalculationScript(), code);
        Set<String> codes = new HashSet<>();
        if (code != null) {
            codes.add(code);
        }
        for (DesignComponent other : listItemsOfDataEntryForm(item.getDataEntryForm())) {
            if (Objects.equals(other.getId(), item.getId())) {
                continue;
            }
            if (trimToNull(other.getCode()) != null) {
                codes.add(trimToNull(other.getCode()));
            }
            if (code != null && code.equalsIgnoreCase(trimToNull(other.getCode()))) {
                duplicate = true;
            }
            if (refersTo(other.getCalculationScript(), code)) {
                referred = true;
            }
        }
        if (duplicate && (referred || item.getCalculationScript() != null)) {
            JsfUtil.addErrorMessage("Another field of this form has the code " + code
                    + ". A calculation uses this code, so it must be unique.");
            return false;
        }
        if (item.getCalculationScript() != null) {
            try {
                FormCalculator.check(item.getCalculationScript(), codes);
            } catch (FormCalculator.FormulaException e) {
                JsfUtil.addErrorMessage("Calculation script: " + e.getMessage());
                return false;
            }
        }
        if (duplicate) {
            JsfUtil.addWarningMessage("Another field of this form has the same code: " + code);
        }
        return true;
    }

    public boolean isTextLengthType() {
        return currentDataEntryItem != null
                && (isTextInputType()
                || currentDataEntryItem.getComponentPresentationType() == ComponentPresentationType.TextEditor);
    }

    public void importForm() {
        if (!webUserController.hasPrivilege("InwardFormTemplateAdmin")) {
            JsfUtil.addErrorMessage("You do not have permission to import forms.");
            return;
        }
        if (trimToNull(importJson) == null) {
            JsfUtil.addErrorMessage("Paste the form text (JSON) first.");
            return;
        }
        ClinicalFormImportService.ImportResult result;
        try {
            result = clinicalFormImportService.importForm(importJson, sessionController.getLoggedUser());
        } catch (RuntimeException ex) {
            LOGGER.log(Level.SEVERE, "Clinical form import failed", ex);
            JsfUtil.addErrorMessage("The form was not imported.");
            return;
        }
        if (!result.isOk()) {
            // Keep the text so that it can be corrected
            JsfUtil.addErrorMessage(result.getMessage());
            return;
        }
        JsfUtil.addSuccessMessage(result.getMessage());
        importJson = null;
        listOfDataEntryForms = listDataEntryForms();
        forgetFormSettings();
    }

    public String getImportJson() {
        return importJson;
    }

    public void setImportJson(String importJson) {
        this.importJson = importJson;
    }

    public Department getDepartmentToAdd() {
        return departmentToAdd;
    }

    public void setDepartmentToAdd(Department departmentToAdd) {
        this.departmentToAdd = departmentToAdd;
    }
    // </editor-fold>

    public boolean isChoiceType() {
        return currentDataEntryItem != null
                && CHOICE_TYPES.contains(currentDataEntryItem.getComponentPresentationType());
    }

    public boolean isNumericType() {
        return currentDataEntryItem != null
                && NUMERIC_TYPES.contains(currentDataEntryItem.getComponentPresentationType());
    }

    public boolean isRatingType() {
        return currentDataEntryItem != null
                && currentDataEntryItem.getComponentPresentationType() == ComponentPresentationType.Rating;
    }

    public boolean isBooleanButtonType() {
        return currentDataEntryItem != null
                && currentDataEntryItem.getComponentPresentationType() == ComponentPresentationType.SelectBooleanButton;
    }

    public boolean isTextInputType() {
        return currentDataEntryItem != null
                && (currentDataEntryItem.getComponentPresentationType() == ComponentPresentationType.Input_text
                || currentDataEntryItem.getComponentPresentationType() == ComponentPresentationType.Input_text_Area);
    }

    public void addChoice() {
        if (currentDataEntryItem == null) {
            return;
        }
        if (currentChoice == null || currentChoice.getLabel() == null || currentChoice.getLabel().trim().isEmpty()) {
            JsfUtil.addErrorMessage("Please enter a label for the choice");
            return;
        }
        if (currentChoice.getValue() == null || currentChoice.getValue().trim().isEmpty()) {
            currentChoice.setValue(currentChoice.getLabel());
        }
        // Stored multi-select answers are joined with this character
        if (currentChoice.getValue().contains("|")) {
            JsfUtil.addErrorMessage("The value of a choice cannot contain the character |");
            return;
        }
        currentChoice.setOrderNo(currentItemChoices.size() + 1);
        currentItemChoices.add(currentChoice);
        currentChoice = new DesignComponentChoice();
    }

    public void removeChoice(DesignComponentChoice choice) {
        if (choice == null) {
            return;
        }
        currentItemChoices.remove(choice);
        if (choice.getId() != null) {
            choice.setRetired(true);
            if (choicesToRetire == null) {
                choicesToRetire = new ArrayList<>();
            }
            choicesToRetire.add(choice);
        }
        resequenceChoiceOrderNos();
    }

    private void resequenceChoiceOrderNos() {
        for (int i = 0; i < currentItemChoices.size(); i++) {
            currentItemChoices.get(i).setOrderNo(i + 1);
        }
    }

    private void saveCurrentChoices() {
        if (currentDataEntryItem == null || currentDataEntryItem.getId() == null) {
            return;
        }
        if (choicesToRetire != null) {
            for (DesignComponentChoice retired : choicesToRetire) {
                choiceFacade.edit(retired);
            }
            choicesToRetire.clear();
        }
        for (int i = 0; i < currentItemChoices.size(); i++) {
            DesignComponentChoice choice = currentItemChoices.get(i);
            choice.setOrderNo(i + 1);
            choice.setDesignComponent(currentDataEntryItem);
            if (choice.getId() == null) {
                choiceFacade.create(choice);
            } else {
                choiceFacade.edit(choice);
            }
        }
    }

    private List<DesignComponentChoice> loadChoicesForItem(DesignComponent item) {
        if (item == null || item.getId() == null) {
            return new ArrayList<>();
        }
        String jpql = "select c from DesignComponentChoice c"
                + " where c.designComponent=:dc"
                + " and c.retired=:ret"
                + " order by c.orderNo";
        Map<String, Object> m = new HashMap<>();
        m.put("dc", item);
        m.put("ret", false);
        return choiceFacade.findByJpql(jpql, m);
    }

    public List<DesignComponent> completeDesignComponents(String query) {
        String jpql = "SELECT d FROM DesignComponent d WHERE "
                + " d.retired=false"
                + "and LOWER(d.name) LIKE :query";
        Map<String, Object> params = new HashMap<>();
        params.put("query", "%" + query.toLowerCase() + "%");
        return facade.findByJpql(jpql, params);
    }

    public int getManageEmrIndex() {
        return manageEmrIndex;
    }

    public void setManageEmrIndex(int manageEmrIndex) {
        this.manageEmrIndex = manageEmrIndex;
    }

    public DesignComponent getCurrentDataEntryForm() {
        return currentDataEntryForm;
    }

    public void setCurrentDataEntryForm(DesignComponent currentDataEntryForm) {
        this.currentDataEntryForm = currentDataEntryForm;
    }

    public List<DesignComponent> getListOfDataEntryForms() {
        if (listOfDataEntryForms == null) {
            listOfDataEntryForms = new ArrayList<>();
        }
        return listOfDataEntryForms;
    }

    public void setListOfDataEntryForms(List<DesignComponent> listOfDataEntryForms) {
        this.listOfDataEntryForms = listOfDataEntryForms;
    }

    public DesignComponent getCurrentDataEntryItem() {
        return currentDataEntryItem;
    }

    public void setCurrentDataEntryItem(DesignComponent currentDataEntryItem) {
        this.currentDataEntryItem = currentDataEntryItem;
    }

    public List<DesignComponent> getListOfDataEntryItems() {
        if (listOfDataEntryItems == null) {
            listOfDataEntryItems = new ArrayList<>();
        }
        return listOfDataEntryItems;
    }

    public void setListOfDataEntryItems(List<DesignComponent> listOfDataEntryItems) {
        this.listOfDataEntryItems = listOfDataEntryItems;
    }

    public List<DesignComponentChoice> getCurrentItemChoices() {
        if (currentItemChoices == null) {
            currentItemChoices = new ArrayList<>();
        }
        return currentItemChoices;
    }

    public void setCurrentItemChoices(List<DesignComponentChoice> currentItemChoices) {
        this.currentItemChoices = currentItemChoices;
    }

    public DesignComponentChoice getCurrentChoice() {
        if (currentChoice == null) {
            currentChoice = new DesignComponentChoice();
        }
        return currentChoice;
    }

    public void setCurrentChoice(DesignComponentChoice currentChoice) {
        this.currentChoice = currentChoice;
    }

    @FacesConverter(forClass = DesignComponent.class)
    public static class DesignComponentConverter implements Converter {

        @Override
        public Object getAsObject(FacesContext facesContext, UIComponent component, String value) {
            if (value == null || value.length() == 0) {
                return null;
            }
            DesignComponentController controller = (DesignComponentController) facesContext.getApplication().getELResolver().
                    getValue(facesContext.getELContext(), null, "designComponentController");
            return controller.getFacade().find(getKey(value));
        }

        java.lang.Long getKey(String value) {
            java.lang.Long key;
            key = Long.valueOf(value);
            return key;
        }

        String getStringKey(java.lang.Long value) {
            StringBuilder sb = new StringBuilder();
            sb.append(value);
            return sb.toString();
        }

        @Override
        public String getAsString(FacesContext facesContext, UIComponent component, Object object) {
            if (object == null) {
                return null;
            }
            if (object instanceof DesignComponent) {
                DesignComponent o = (DesignComponent) object;
                return getStringKey(o.getId());
            } else {
                throw new IllegalArgumentException("object " + object + " is of type "
                        + object.getClass().getName() + "; expected type: " + DesignComponentController.class.getName());
            }
        }
    }
}
