/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.bean.clinical;

import com.divudi.bean.common.PatientController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.inward.PatientEncounterType;
import com.divudi.core.data.forms.ClinicalFormDraft;
import com.divudi.core.data.forms.ClinicalFormSaveResult;
import com.divudi.core.data.web.ComponentDataType;
import com.divudi.core.data.web.ComponentPresentationType;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.entity.inward.PatientFormEntry;
import com.divudi.core.entity.inward.PatientFormEntryHistory;
import com.divudi.core.entity.web.CaptureComponent;
import com.divudi.core.entity.web.DesignComponent;
import com.divudi.core.entity.web.DesignComponentChoice;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PatientFormEntryFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.util.forms.ClinicalFormRules;
import com.divudi.service.forms.ClinicalFormService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;
import org.primefaces.PrimeFaces;

/**
 * Backs the outpatient clinic forms pages (emr/visit_forms and
 * emr/visit_form_print): the visit family, the forms of one visit, the open
 * form, its history and its print view.
 *
 * Every action checks privileges, restricted forms and visit ownership on the
 * server, because the ids on the page come from the browser.
 */
@Named
@ViewScoped
public class ClinicalFormController implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final Logger LOGGER = Logger.getLogger(ClinicalFormController.class.getName());

    private static final String PRIVILEGE_FILL = "ClinicalFormFill";
    private static final String PRIVILEGE_RESTRICTED = "ClinicalFormViewRestricted";
    private static final String PRIVILEGE_FINALISE = "ClinicalFormFinalise";
    private static final String PRIVILEGE_PRINT = "ClinicalFormPrint";

    private static final String MESSAGE_STALE = "This form was saved by another user after you opened it. "
            + "Your text is kept on the screen: copy it, reload the form, and enter it again.";
    private static final String MESSAGE_FINALISED = "This form is finalised. It cannot be changed.";

    @EJB
    private ClinicalFormService clinicalFormService;
    @EJB
    private PatientEncounterFacade patientEncounterFacade;
    @EJB
    private PatientFormEntryFacade patientFormEntryFacade;

    @Inject
    private SessionController sessionController;
    @Inject
    private WebUserController webUserController;
    @Inject
    private PatientEncounterController patientEncounterController;
    @Inject
    private PatientController patientController;

    // View parameters
    private Long encounterId;
    private Long printEntryId;

    // Page state
    private String errorMessage;
    private PatientEncounter encounter;
    private PatientEncounter topVisit;
    private PatientEncounter selectedVisit;
    private List<PatientEncounter> visits = new ArrayList<>();
    private String childLabel;
    private List<EntryRow> entryRows = new ArrayList<>();
    private List<DesignComponent> availableForms = new ArrayList<>();
    private Long selectedFormId;

    // The open form
    private ClinicalFormDraft draft;
    private List<FormSection> sections = new ArrayList<>();
    private boolean locked;
    private transient Map<CaptureComponent, List<Choice>> choiceCache;

    // History and print
    private String historyFormName;
    private List<HistoryRow> historyRows = new ArrayList<>();
    private List<PrintForm> printForms = new ArrayList<>();

    // <editor-fold defaultstate="collapsed" desc="Navigation">
    /**
     * Used by the "Forms" button of the OPD visit page.
     */
    public String navigateToVisitForms(PatientEncounter visit) {
        if (!isCanFill()) {
            JsfUtil.addErrorMessage("You do not have permission to use clinical forms.");
            return "";
        }
        if (visit == null || visit.getId() == null) {
            JsfUtil.addErrorMessage("Save the visit first.");
            return "";
        }
        if (visit == patientEncounterController.getCurrent()) {
            // Keep what the user typed on the visit page (same as its Save button)
            keepVisitMeasurements(visit);
            patientEncounterController.saveSelected();
        }
        return "/emr/visit_forms?faces-redirect=true&id=" + visit.getId();
    }

    /**
     * The visit page holds its own copy of the visit. A clinical form may have
     * written the weight or height after that copy was read, so an empty value
     * of the copy must not erase the saved one.
     */
    private void keepVisitMeasurements(PatientEncounter visit) {
        PatientEncounter saved = patientEncounterFacade.findWithoutCache(visit.getId());
        if (saved == null) {
            return;
        }
        if (visit.getWeight() == null && saved.getWeight() != null) {
            visit.setWeight(saved.getWeight());
        }
        if (visit.getHeight() == null && saved.getHeight() != null) {
            visit.setHeight(saved.getHeight());
        }
    }

    public String backToVisit() {
        if (topVisit == null) {
            return "";
        }
        PatientEncounter visit = patientEncounterFacade.find(topVisit.getId());
        if (visit == null) {
            JsfUtil.addErrorMessage("The visit was not found.");
            return "";
        }
        if (visit.getPatientEncounterType() == PatientEncounterType.OpdVisit) {
            patientEncounterController.setCurrent(visit);
            String outcome = patientEncounterController.navigateToOldOpdVisitFromSearch();
            if (outcome == null || outcome.isEmpty()) {
                return "";
            }
            return outcome + "?faces-redirect=true";
        }
        patientController.setCurrent(visit.getPatient());
        return patientController.toEmrPatientProfile();
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Page load">
    public void load() {
        errorMessage = null;
        if (!isCanFill()) {
            errorMessage = "You do not have permission to use clinical forms.";
            return;
        }
        if (!loadVisitFamily()) {
            return;
        }
        childLabel = departmentName();
        refreshForms();
        refreshEntries();
    }

    public void loadPrint() {
        errorMessage = null;
        printForms = new ArrayList<>();
        if (!sessionController.isLogged() || !isCanPrint()) {
            errorMessage = "You do not have permission to print clinical forms.";
            return;
        }
        if (!loadVisitFamily()) {
            return;
        }
        PatientFormEntry entry = findEntryOfFamily(printEntryId);
        if (entry == null) {
            errorMessage = "The form was not found.";
            return;
        }
        if (isHidden(entry.getDesignComponent())) {
            errorMessage = "You do not have permission to see this form.";
            return;
        }
        PrintForm main = buildPrintForm(entry);
        List<PrintForm> childBlocks = new ArrayList<>();
        if (entry.getParentEntry() == null) {
            for (PatientFormEntry child : listChildEntries(entry)) {
                if (isHidden(child.getDesignComponent())) {
                    PrintForm notice = new PrintForm();
                    notice.restricted = true;
                    childBlocks.add(notice);
                } else {
                    childBlocks.add(buildPrintForm(child));
                }
            }
        }
        int split = childBlocks.isEmpty() ? -1 : splitIndexForChildForms(main, childBlocks);
        if (split <= 0 || split >= main.sections.size()) {
            printForms.add(main);
            printForms.addAll(childBlocks);
            return;
        }
        // Numbered sections: the child forms go between the sections of the
        // parent form (1, then 2A to 2F, then 3), as on the paper form.
        PrintForm head = new PrintForm();
        head.entry = entry;
        head.sections = new ArrayList<>(main.sections.subList(0, split));
        head.showFooter = false;
        PrintForm tail = new PrintForm();
        tail.entry = entry;
        tail.sections = new ArrayList<>(main.sections.subList(split, main.sections.size()));
        tail.continued = true;
        printForms.add(head);
        printForms.addAll(childBlocks);
        printForms.add(tail);
    }

    /**
     * Index of the first section of the parent form that comes after the child
     * forms, by the number at the start of the titles. -1 when the titles have
     * no such numbers: the child forms then follow the whole parent form.
     */
    private int splitIndexForChildForms(PrintForm main, List<PrintForm> childBlocks) {
        Integer childNumber = null;
        for (PrintForm c : childBlocks) {
            if (c.entry != null && c.entry.getDesignComponent() != null) {
                childNumber = leadingNumber(c.entry.getDesignComponent().getName());
                break;
            }
        }
        if (childNumber == null) {
            return -1;
        }
        for (int i = 0; i < main.sections.size(); i++) {
            Integer n = leadingNumber(main.sections.get(i).getTitle());
            if (n != null && n > childNumber) {
                return i;
            }
        }
        return -1;
    }

    private static Integer leadingNumber(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        int end = 0;
        while (end < t.length() && end < 6 && Character.isDigit(t.charAt(end))) {
            end++;
        }
        return end == 0 ? null : Integer.valueOf(t.substring(0, end));
    }

    private boolean loadVisitFamily() {
        encounter = encounterId == null ? null : patientEncounterFacade.find(encounterId);
        if (encounter == null || encounter.isRetired() || encounter instanceof Admission) {
            errorMessage = "The visit was not found.";
            encounter = null;
            return false;
        }
        topVisit = clinicalFormService.topVisit(encounter);
        if (topVisit == null || topVisit.isRetired() || topVisit instanceof Admission) {
            errorMessage = "The visit was not found.";
            encounter = null;
            return false;
        }
        refreshVisits();
        selectedVisit = findVisitOfFamily(encounter.getId());
        if (selectedVisit == null) {
            selectedVisit = topVisit;
        }
        return true;
    }

    private void refreshVisits() {
        visits = new ArrayList<>();
        visits.add(topVisit);
        visits.addAll(clinicalFormService.listChildVisits(topVisit));
    }

    private void refreshForms() {
        availableForms = clinicalFormService.listAvailableForms(sessionController.getDepartment(), isCanViewRestricted());
    }

    private void refreshEntries() {
        entryRows = new ArrayList<>();
        if (selectedVisit == null) {
            return;
        }
        for (PatientFormEntry entry : clinicalFormService.listEntries(selectedVisit)) {
            if (isHidden(entry.getDesignComponent())) {
                continue;
            }
            EntryRow row = new EntryRow();
            row.entry = entry;
            row.locked = clinicalFormService.isLocked(entry);
            PatientFormEntry parent = entry.getParentEntry();
            row.printId = parent != null && !isHidden(parent.getDesignComponent()) ? parent.getId() : entry.getId();
            entryRows.add(row);
        }
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Visits">
    public void selectVisit(Long visitId) {
        if (!checkPageAccess()) {
            return;
        }
        PatientEncounter visit = findVisitOfFamily(visitId);
        if (visit == null) {
            JsfUtil.addErrorMessage("The visit was not found.");
            return;
        }
        selectedVisit = visit;
        closeForm();
        refreshEntries();
    }

    public void addChildVisit() {
        if (!checkPageAccess()) {
            return;
        }
        String label = childLabel == null || childLabel.trim().isEmpty() ? departmentName() : childLabel.trim();
        PatientEncounter child = clinicalFormService.addChildVisit(topVisit, label,
                sessionController.getLoggedUser(), sessionController.getDepartment(), sessionController.getInstitution());
        if (child == null) {
            JsfUtil.addErrorMessage("The child visit was not added.");
            return;
        }
        refreshVisits();
        selectedVisit = child;
        childLabel = departmentName();
        closeForm();
        refreshEntries();
        JsfUtil.addSuccessMessage("The child visit was added.");
    }

    private PatientEncounter findVisitOfFamily(Long visitId) {
        if (visitId == null) {
            return null;
        }
        refreshVisits();
        for (PatientEncounter v : visits) {
            if (visitId.equals(v.getId()) && !v.isRetired()) {
                return v;
            }
        }
        return null;
    }

    public boolean isSelectedVisit(PatientEncounter visit) {
        return visit != null && selectedVisit != null && Objects.equals(visit.getId(), selectedVisit.getId());
    }

    public String visitLabel(PatientEncounter visit) {
        if (visit == null) {
            return "";
        }
        boolean top = topVisit != null && Objects.equals(visit.getId(), topVisit.getId());
        if (top) {
            return "Main Visit";
        }
        String name = visit.getName();
        return name == null || name.trim().isEmpty() ? "Child Visit" : name;
    }

    public Date visitTime(PatientEncounter visit) {
        if (visit == null) {
            return null;
        }
        if (visit.getEncounterDateTime() != null) {
            return visit.getEncounterDateTime();
        }
        return visit.getCreatedAt() != null ? visit.getCreatedAt() : visit.getEncounterDate();
    }
    // </editor-fold>

    /**
     * Called by the page while a form has text that is not saved, so that the
     * session does not end under the user. It does nothing else.
     */
    public void keepAlive() {
    }

    // <editor-fold defaultstate="collapsed" desc="Open form">
    public void startForm() {
        if (!checkPageAccess()) {
            return;
        }
        if (selectedFormId == null) {
            JsfUtil.addErrorMessage("Select a form.");
            return;
        }
        refreshForms();
        DesignComponent form = null;
        for (DesignComponent f : availableForms) {
            if (selectedFormId.equals(f.getId())) {
                form = f;
                break;
            }
        }
        if (form == null || isHidden(form)) {
            JsfUtil.addErrorMessage("You cannot use this form in this department.");
            return;
        }
        if (clinicalFormService.isParentForm(form)) {
            // The entry of a parent form belongs to the main visit, one at a time
            if (!isSelectedVisit(topVisit)) {
                selectedVisit = findVisitOfFamily(topVisit.getId());
                refreshEntries();
            }
            PatientFormEntry open = clinicalFormService.findOpenEntry(topVisit, form);
            if (open != null) {
                showDraft(clinicalFormService.loadEntry(open.getId()));
                selectedFormId = null;
                JsfUtil.addSuccessMessage("This visit already has this form. It is open now.");
                return;
            }
            List<DesignComponent> childForms = clinicalFormService.listChildForms(form);
            if (!childForms.isEmpty() && clinicalFormService.isParentEntryFinalised(topVisit, childForms.get(0))) {
                JsfUtil.addErrorMessage("This form is finalised for this visit. Start a new visit for a new review.");
                return;
            }
        } else if (clinicalFormService.isParentEntryFinalised(topVisit, form)) {
            JsfUtil.addErrorMessage(ClinicalFormService.PARENT_FINALISED_MESSAGE);
            return;
        }
        showDraft(clinicalFormService.startEntry(selectedVisit, form, sessionController.getDepartment()));
        selectedFormId = null;
    }

    public void openEntry(Long entryId) {
        if (!checkPageAccess()) {
            return;
        }
        PatientFormEntry entry = findEntryOfFamily(entryId);
        if (entry == null) {
            JsfUtil.addErrorMessage("The form was not found.");
            return;
        }
        if (isHidden(entry.getDesignComponent())) {
            JsfUtil.addErrorMessage("You do not have permission to see this form.");
            return;
        }
        showDraft(clinicalFormService.loadEntry(entry.getId()));
    }

    public void reloadForm() {
        if (draft == null || draft.getEntry() == null) {
            return;
        }
        if (draft.getEntry().getId() != null) {
            openEntry(draft.getEntry().getId());
            refreshEntries();
            return;
        }
        if (!checkPageAccess() || !checkOpenForm()) {
            return;
        }
        showDraft(clinicalFormService.startEntry(draft.getEntry().getPatientEncounter(),
                draft.getEntry().getDesignComponent(), sessionController.getDepartment()));
    }

    public void closeForm() {
        draft = null;
        sections = new ArrayList<>();
        locked = false;
        choiceCache = null;
    }

    public void saveForm() {
        if (save()) {
            JsfUtil.addSuccessMessage("The form was saved.");
        }
    }

    /**
     * Saves what is on the screen and then finalises, so that the finalised
     * form is the form the user sees. Stops when the save is refused.
     */
    public void finaliseForm() {
        if (!webUserController.hasPrivilege(PRIVILEGE_FINALISE)) {
            JsfUtil.addErrorMessage("You do not have permission to finalise clinical forms.");
            return;
        }
        if (!isCanFinaliseOpenForm()) {
            JsfUtil.addErrorMessage("You cannot finalise this form.");
            return;
        }
        if (!save() || draft == null) {
            return;
        }
        Long entryId = draft.getEntry().getId();
        ClinicalFormSaveResult result;
        try {
            result = clinicalFormService.finalise(entryId, sessionController.getLoggedUser(),
                    draft.getLoadedSaveCount());
        } catch (RuntimeException ex) {
            LOGGER.log(Level.SEVERE, "Clinical form finalise failed for entry " + entryId, ex);
            JsfUtil.addErrorMessage("The form was saved, but it was not finalised.");
            return;
        }
        if (result.getOutcome() != ClinicalFormSaveResult.Outcome.SAVED) {
            showRefusal(result);
            return;
        }
        showDraft(clinicalFormService.loadEntry(entryId));
        refreshEntries();
        JsfUtil.addSuccessMessage("The form was finalised.");
    }

    private boolean save() {
        if (!checkPageAccess() || !checkOpenForm()) {
            return false;
        }
        ClinicalFormSaveResult result;
        try {
            result = clinicalFormService.save(draft, sessionController.getLoggedUser());
        } catch (RuntimeException ex) {
            LOGGER.log(Level.SEVERE, "Clinical form save failed", ex);
            JsfUtil.addErrorMessage("The form was not saved. Your text is kept on the screen.");
            return false;
        }
        if (result.getOutcome() != ClinicalFormSaveResult.Outcome.SAVED) {
            // Keep the draft as it is: the user must not lose what was typed.
            showRefusal(result);
            return false;
        }
        // Read it back, so that calculated values and the new save count show.
        showDraft(clinicalFormService.loadEntry(result.getEntryId()));
        refreshEntries();
        // Tells the page that nothing unsaved is left on the screen
        PrimeFaces.current().ajax().addCallbackParam("formSaved", true);
        return true;
    }

    private void showRefusal(ClinicalFormSaveResult result) {
        if (result.getErrors() != null && !result.getErrors().isEmpty()) {
            JsfUtil.addErrorMessages(result.getErrors());
            return;
        }
        switch (result.getOutcome()) {
            case STALE:
                JsfUtil.addErrorMessage(MESSAGE_STALE);
                break;
            case FINALISED:
                JsfUtil.addErrorMessage(MESSAGE_FINALISED);
                break;
            case NOT_FOUND:
                JsfUtil.addErrorMessage("The form was not found.");
                break;
            default:
                JsfUtil.addErrorMessage("Check the values and save again.");
        }
    }

    /**
     * Server side checks of the form that is open, before it is changed.
     */
    private boolean checkOpenForm() {
        if (draft == null || draft.getEntry() == null) {
            JsfUtil.addErrorMessage("No form is open.");
            return false;
        }
        PatientFormEntry entry = draft.getEntry();
        if (entry.getPatientEncounter() == null || findVisitOfFamily(entry.getPatientEncounter().getId()) == null) {
            JsfUtil.addErrorMessage("The form does not belong to this visit.");
            return false;
        }
        if (isHidden(entry.getDesignComponent())) {
            JsfUtil.addErrorMessage("You do not have permission to use this form.");
            return false;
        }
        if (entry.getId() != null) {
            PatientFormEntry saved = findEntryOfFamily(entry.getId());
            if (saved == null) {
                JsfUtil.addErrorMessage("The form was not found.");
                return false;
            }
            if (clinicalFormService.isLocked(saved)) {
                JsfUtil.addErrorMessage(MESSAGE_FINALISED);
                return false;
            }
        }
        return true;
    }

    private PatientFormEntry findEntryOfFamily(Long entryId) {
        if (entryId == null) {
            return null;
        }
        PatientFormEntry entry = patientFormEntryFacade.find(entryId);
        if (entry == null || entry.isRetired() || entry.getPatientEncounter() == null) {
            return null;
        }
        if (findVisitOfFamily(entry.getPatientEncounter().getId()) == null) {
            return null;
        }
        return entry;
    }

    private void showDraft(ClinicalFormDraft newDraft) {
        draft = newDraft;
        choiceCache = null;
        if (draft == null || draft.getEntry() == null) {
            closeForm();
            JsfUtil.addErrorMessage("The form was not found.");
            return;
        }
        locked = draft.getEntry().getId() != null && clinicalFormService.isLocked(draft.getEntry());
        sections = buildSections(draft.getComponents());
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="View model">
    private static int orderOf(CaptureComponent cc) {
        if (cc.getOrderNo() != null) {
            return cc.getOrderNo();
        }
        DesignComponent field = cc.getDesignComponent();
        return field != null && field.getOrderNo() != null ? field.getOrderNo() : 0;
    }

    private static int rowOf(CaptureComponent cc) {
        return cc.getRowIndex() == null ? 0 : cc.getRowIndex();
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private List<FormSection> buildSections(List<CaptureComponent> components) {
        List<CaptureComponent> sorted = new ArrayList<>();
        if (components != null) {
            sorted.addAll(components);
        }
        // The sort is stable: fields with the same order number keep their order.
        sorted.sort(Comparator.comparingInt(ClinicalFormController::orderOf)
                .thenComparingInt(ClinicalFormController::rowOf));

        List<FormSection> result = new ArrayList<>();
        Map<String, FormSection> titled = new LinkedHashMap<>();
        Map<String, FormItem> groups = new LinkedHashMap<>();
        Map<String, Map<Integer, FormRow>> groupRows = new LinkedHashMap<>();

        for (CaptureComponent cc : sorted) {
            String group = isBlank(cc.getRepeatGroup()) ? null : cc.getRepeatGroup();
            FormItem item = group == null ? null : groups.get(group);
            if (item == null) {
                FormSection section;
                if (isBlank(cc.getSectionTitle())) {
                    FormSection last = result.isEmpty() ? null : result.get(result.size() - 1);
                    if (last != null && last.title == null) {
                        section = last;
                    } else {
                        section = new FormSection();
                        result.add(section);
                    }
                } else {
                    section = titled.get(cc.getSectionTitle());
                    if (section == null) {
                        section = new FormSection();
                        section.title = cc.getSectionTitle();
                        titled.put(section.title, section);
                        result.add(section);
                    }
                }
                item = new FormItem();
                item.repeatGroup = group;
                section.items.add(item);
                if (group != null) {
                    groups.put(group, item);
                    groupRows.put(group, new LinkedHashMap<>());
                }
            }
            if (group == null) {
                FormRow row = new FormRow();
                row.cells.add(cc);
                item.rows.add(row);
            } else {
                Map<Integer, FormRow> rows = groupRows.get(group);
                FormRow row = rows.get(rowOf(cc));
                if (row == null) {
                    row = new FormRow();
                    row.rowIndex = rowOf(cc);
                    rows.put(row.rowIndex, row);
                }
                row.cells.add(cc);
            }
        }

        for (Map.Entry<String, FormItem> e : groups.entrySet()) {
            FormItem item = e.getValue();
            List<FormRow> rows = new ArrayList<>(groupRows.get(e.getKey()).values());
            rows.sort(Comparator.comparingInt(r -> r.rowIndex));
            item.rows = rows;
            if (!rows.isEmpty()) {
                item.columns = new ArrayList<>(rows.get(0).cells);
            }
        }
        return result;
    }

    public void addRow(String repeatGroup) {
        if (!checkPageAccess() || !checkOpenForm()) {
            return;
        }
        appendRow(repeatGroup);
        sections = buildSections(draft.getComponents());
    }

    public void removeRow(String repeatGroup, int rowIndex) {
        if (!checkPageAccess() || !checkOpenForm()) {
            return;
        }
        List<CaptureComponent> row = new ArrayList<>();
        boolean otherRows = false;
        for (CaptureComponent cc : draft.getComponents()) {
            if (repeatGroup.equals(cc.getRepeatGroup())) {
                if (rowOf(cc) == rowIndex) {
                    row.add(cc);
                } else {
                    otherRows = true;
                }
            }
        }
        if (row.isEmpty()) {
            return;
        }
        if (!otherRows) {
            // A new row copies its settings from an existing row, so add the
            // empty row before the last one goes.
            appendRow(repeatGroup);
        }
        // Compare by identity: all unsaved components are equal to each other.
        for (CaptureComponent cc : row) {
            draft.getComponents().removeIf(c -> c == cc);
            if (cc.getId() != null) {
                draft.getRemovedComponents().add(cc);
            }
        }
        choiceCache = null;
        sections = buildSections(draft.getComponents());
    }

    private void appendRow(String repeatGroup) {
        List<CaptureComponent> added = clinicalFormService.newRepeatRow(draft, repeatGroup);
        if (added == null) {
            return;
        }
        for (CaptureComponent cc : added) {
            if (draft.getComponents().stream().noneMatch(c -> c == cc)) {
                draft.getComponents().add(cc);
            }
        }
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Field helpers">
    public List<Choice> choicesFor(CaptureComponent cc) {
        if (cc == null) {
            return new ArrayList<>();
        }
        if (choiceCache == null) {
            // Keyed by identity, because unsaved components are all "equal".
            choiceCache = new IdentityHashMap<>();
        }
        List<Choice> choices = choiceCache.get(cc);
        if (choices != null) {
            return choices;
        }
        choices = new ArrayList<>();
        if (!isBlank(cc.getChoicesSnapshot())) {
            for (String line : cc.getChoicesSnapshot().split("\r?\n")) {
                if (line.isEmpty()) {
                    continue;
                }
                int tab = line.indexOf('\t');
                String value = tab < 0 ? line : line.substring(0, tab);
                String label = tab < 0 ? line : line.substring(tab + 1);
                choices.add(new Choice(value, label));
            }
        } else if (cc.getDesignComponent() != null) {
            for (DesignComponentChoice c : clinicalFormService.listChoices(cc.getDesignComponent())) {
                choices.add(new Choice(c.getValue(), c.getLabel()));
            }
        }
        choiceCache.put(cc, choices);
        return choices;
    }

    public int radioColumns(CaptureComponent cc) {
        return Math.max(1, Math.min(4, choicesFor(cc).size()));
    }

    public boolean isCalculated(CaptureComponent cc) {
        return cc != null && !isBlank(cc.getCalculationScript());
    }

    public boolean isReadOnly(CaptureComponent cc) {
        return locked || !isCanFill() || isCalculated(cc);
    }

    public String labelFor(CaptureComponent cc) {
        if (cc == null) {
            return "";
        }
        String name = cc.getName() == null ? "" : cc.getName();
        return isBlank(cc.getUnit()) ? name : name + " (" + cc.getUnit() + ")";
    }

    public boolean isRequiredField(CaptureComponent cc) {
        return cc != null && Boolean.TRUE.equals(cc.getRequired());
    }

    /**
     * Decimal places of the number box. Without a setting, keep enough places
     * that the box does not round what the user typed.
     */
    public String decimalPlacesFor(CaptureComponent cc) {
        if (cc.getDecimalPlaces() != null) {
            return String.valueOf(cc.getDecimalPlaces());
        }
        return isWholeNumber(cc) ? "0" : "6";
    }

    public boolean isPadDecimals(CaptureComponent cc) {
        return cc.getDecimalPlaces() != null;
    }

    private static boolean isWholeNumber(CaptureComponent cc) {
        return cc.getComponentDataType() == ComponentDataType.Integer
                || cc.getComponentDataType() == ComponentDataType.Long
                || cc.getComponentDataType() == ComponentDataType.Short;
    }

    public boolean isWideField(CaptureComponent cc) {
        ComponentPresentationType type = cc.getComponentPresentationType();
        return type == ComponentPresentationType.Input_text_Area
                || type == ComponentPresentationType.TextEditor
                || type == ComponentPresentationType.Signature;
    }

    private String formatNumber(CaptureComponent cc, Number n) {
        BigDecimal value = new BigDecimal(String.valueOf(n));
        if (cc.getDecimalPlaces() != null) {
            return value.setScale(cc.getDecimalPlaces(), RoundingMode.HALF_UP).toPlainString();
        }
        return value.signum() == 0 ? "0" : value.stripTrailingZeros().toPlainString();
    }

    private String choiceLabel(CaptureComponent cc, String value) {
        for (Choice c : choicesFor(cc)) {
            if (value.equals(c.getValue())) {
                return c.getLabel();
            }
        }
        return value;
    }

    /**
     * Plain text of an answer, for the print page. Choices show their labels.
     */
    public String displayValue(CaptureComponent cc) {
        if (cc == null || cc.getComponentPresentationType() == null) {
            return "";
        }
        switch (cc.getComponentPresentationType()) {
            case Calendar:
                return cc.getDateValue() == null ? "" : new SimpleDateFormat("dd MMM yyyy").format(cc.getDateValue());
            case SelectBooleanCheckBox:
            case SelectBooleanButton:
            case ToggleSwitch:
            case TriStateCheckBox:
                if (cc.getBooleanValue() == null) {
                    return "";
                }
                return cc.getBooleanValue() ? "Yes" : "No";
            case SelectCheckBoxMenu:
            case SelectManyButton:
            case MultiSelectListBox: {
                List<String> labels = new ArrayList<>();
                for (String v : cc.getSelectedValues()) {
                    labels.add(choiceLabel(cc, v));
                }
                return String.join(", ", labels);
            }
            case Input_Number:
            case Spinner:
            case Slider:
                if (cc.getDoubleValue() != null) {
                    return formatNumber(cc, cc.getDoubleValue());
                }
                if (cc.getIntValue() != null) {
                    return formatNumber(cc, cc.getIntValue());
                }
                return cc.getLongValue() == null ? "" : formatNumber(cc, cc.getLongValue());
            case Rating:
                return cc.getRatingIntValue() == null ? "" : String.valueOf(cc.getRatingIntValue());
            case Input_text:
            case SelectOneMenu:
            case SelectOneRadio:
            case SelectOneListBox:
            case AutoComplete:
                return isBlank(cc.getShortTextValue()) ? "" : choiceLabel(cc, cc.getShortTextValue());
            case Input_text_Area:
                return cc.getLongTextValue() == null ? "" : cc.getLongTextValue();
            case TextEditor:
                // Stored as HTML. Print the text only; never print stored markup.
                return cc.getLongTextValue() == null ? "" : cc.getLongTextValue()
                        .replaceAll("(?i)<br\\s*/?>|</p>|</li>|</h[1-6]>", "\n")
                        .replaceAll("<[^>]*>", "")
                        .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
                        .trim();
            case Signature:
                return isBlank(cc.getLongTextValue()) ? "" : "[Signature captured]";
            default:
                return "";
        }
    }

    public String userName(WebUser user) {
        if (user == null) {
            return "";
        }
        if (user.getWebUserPerson() != null && !isBlank(user.getWebUserPerson().getName())) {
            return user.getWebUserPerson().getName();
        }
        return user.getName();
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="History">
    public void showHistory(Long entryId) {
        historyRows = new ArrayList<>();
        historyFormName = "";
        if (!checkPageAccess()) {
            return;
        }
        PatientFormEntry entry = findEntryOfFamily(entryId);
        if (entry == null || isHidden(entry.getDesignComponent())) {
            JsfUtil.addErrorMessage("The form was not found.");
            return;
        }
        historyFormName = entry.getDesignComponent() == null ? "" : entry.getDesignComponent().getName();
        for (PatientFormEntryHistory h : clinicalFormService.listHistory(entry)) {
            HistoryRow row = new HistoryRow();
            row.history = h;
            row.lines = answerLines(h.getAnswersJson());
            historyRows.add(row);
        }
    }

    private List<String> answerLines(String json) {
        List<String> lines = new ArrayList<>();
        if (isBlank(json)) {
            return lines;
        }
        try {
            for (JsonNode answer : new ObjectMapper().readTree(json)) {
                String value = answer.path("value").isNull() ? "" : answer.path("value").asText("");
                if (value.isEmpty()) {
                    continue;
                }
                String row = answer.path("rowIndex").isInt() ? " [row " + (answer.path("rowIndex").asInt() + 1) + "]" : "";
                lines.add(answer.path("name").asText("") + row + ": " + value);
            }
        } catch (IOException ex) {
            LOGGER.log(Level.WARNING, "Cannot read clinical form history", ex);
            lines.add(json);
        }
        return lines;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Print">
    private PrintForm buildPrintForm(PatientFormEntry entry) {
        PrintForm form = new PrintForm();
        form.entry = entry;
        ClinicalFormDraft loaded = clinicalFormService.loadEntry(entry.getId());
        form.sections = loaded == null ? new ArrayList<>() : buildSections(loaded.getComponents());
        return form;
    }

    /**
     * Entries that belong to a parent entry. They can be on any visit of the
     * family. Ordered by the order number of the child form, then by id.
     */
    private List<PatientFormEntry> listChildEntries(PatientFormEntry parent) {
        List<PatientFormEntry> children = new ArrayList<>();
        for (PatientEncounter visit : visits) {
            for (PatientFormEntry e : clinicalFormService.listEntries(visit)) {
                if (e.getParentEntry() != null && Objects.equals(e.getParentEntry().getId(), parent.getId())) {
                    children.add(e);
                }
            }
        }
        Comparator<PatientFormEntry> byFormOrder = Comparator.comparingInt(e -> {
            DesignComponent f = e.getDesignComponent();
            return f == null || f.getOrderNo() == null ? 0 : f.getOrderNo();
        });
        children.sort(byFormOrder.thenComparing(PatientFormEntry::getId));
        return children;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Privileges">
    public boolean isCanFill() {
        return webUserController.hasPrivilege(PRIVILEGE_FILL);
    }

    public boolean isCanPrint() {
        return webUserController.hasPrivilege(PRIVILEGE_PRINT);
    }

    private boolean isCanViewRestricted() {
        return webUserController.hasPrivilege(PRIVILEGE_RESTRICTED);
    }

    private boolean isHidden(DesignComponent form) {
        return ClinicalFormRules.isRestrictedForm(form) && !isCanViewRestricted();
    }

    private boolean checkPageAccess() {
        if (!isCanFill()) {
            JsfUtil.addErrorMessage("You do not have permission to use clinical forms.");
            return false;
        }
        if (topVisit == null) {
            JsfUtil.addErrorMessage("The visit was not found.");
            return false;
        }
        return true;
    }

    /**
     * A parent or standalone form that is not finalised.
     */
    public boolean isCanFinaliseOpenForm() {
        if (draft == null || draft.getEntry() == null || locked) {
            return false;
        }
        PatientFormEntry entry = draft.getEntry();
        return entry.getParentEntry() == null
                && entry.getDesignComponent() != null
                && entry.getDesignComponent().getParent() == null
                && webUserController.hasPrivilege(PRIVILEGE_FINALISE);
    }
    // </editor-fold>

    private String departmentName() {
        return sessionController.getDepartment() == null ? "" : sessionController.getDepartment().getName();
    }

    // <editor-fold defaultstate="collapsed" desc="Getters and setters">
    public Long getEncounterId() {
        return encounterId;
    }

    public void setEncounterId(Long encounterId) {
        this.encounterId = encounterId;
    }

    public Long getPrintEntryId() {
        return printEntryId;
    }

    public void setPrintEntryId(Long printEntryId) {
        this.printEntryId = printEntryId;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public PatientEncounter getEncounter() {
        return encounter;
    }

    public PatientEncounter getTopVisit() {
        return topVisit;
    }

    public PatientEncounter getSelectedVisit() {
        return selectedVisit;
    }

    public List<PatientEncounter> getVisits() {
        return visits;
    }

    public String getChildLabel() {
        return childLabel;
    }

    public void setChildLabel(String childLabel) {
        this.childLabel = childLabel;
    }

    public List<EntryRow> getEntryRows() {
        return entryRows;
    }

    public List<DesignComponent> getAvailableForms() {
        return availableForms;
    }

    public Long getSelectedFormId() {
        return selectedFormId;
    }

    public void setSelectedFormId(Long selectedFormId) {
        this.selectedFormId = selectedFormId;
    }

    public ClinicalFormDraft getDraft() {
        return draft;
    }

    public List<FormSection> getSections() {
        return sections;
    }

    public boolean isLocked() {
        return locked;
    }

    public String getHistoryFormName() {
        return historyFormName;
    }

    public List<HistoryRow> getHistoryRows() {
        return historyRows;
    }

    public List<PrintForm> getPrintForms() {
        return printForms;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="View model classes">
    public static class FormSection implements Serializable {

        private String title;
        private final List<FormItem> items = new ArrayList<>();

        public String getTitle() {
            return title;
        }

        public List<FormItem> getItems() {
            return items;
        }
    }

    /**
     * One normal field (one row with one cell), or one repeat group (a table).
     */
    public static class FormItem implements Serializable {

        private String repeatGroup;
        private List<FormRow> rows = new ArrayList<>();
        private List<CaptureComponent> columns = new ArrayList<>();

        public String getRepeatGroup() {
            return repeatGroup;
        }

        public boolean isRepeat() {
            return repeatGroup != null;
        }

        public List<FormRow> getRows() {
            return rows;
        }

        public List<CaptureComponent> getColumns() {
            return columns;
        }
    }

    public static class FormRow implements Serializable {

        private int rowIndex;
        private final List<CaptureComponent> cells = new ArrayList<>();

        public int getRowIndex() {
            return rowIndex;
        }

        public List<CaptureComponent> getCells() {
            return cells;
        }
    }

    public static class Choice implements Serializable {

        private final String value;
        private final String label;

        public Choice(String value, String label) {
            this.value = value;
            this.label = label;
        }

        public String getValue() {
            return value;
        }

        public String getLabel() {
            return label;
        }
    }

    public static class EntryRow implements Serializable {

        private PatientFormEntry entry;
        private boolean locked;
        private Long printId;

        public PatientFormEntry getEntry() {
            return entry;
        }

        public boolean isLocked() {
            return locked;
        }

        public Long getPrintId() {
            return printId;
        }

        public Date getLastSavedAt() {
            return entry.getEditedAt() != null ? entry.getEditedAt() : entry.getCreatedAt();
        }

        public WebUser getLastSavedBy() {
            return entry.getEditor() != null ? entry.getEditor() : entry.getCreater();
        }
    }

    public static class HistoryRow implements Serializable {

        private PatientFormEntryHistory history;
        private List<String> lines;

        public PatientFormEntryHistory getHistory() {
            return history;
        }

        public List<String> getLines() {
            return lines;
        }
    }

    public static class PrintForm implements Serializable {

        private PatientFormEntry entry;
        private List<FormSection> sections = new ArrayList<>();
        private boolean restricted;
        private boolean showFooter = true;
        private boolean continued;

        public boolean isShowFooter() {
            return showFooter;
        }

        public boolean isContinued() {
            return continued;
        }

        public PatientFormEntry getEntry() {
            return entry;
        }

        public List<FormSection> getSections() {
            return sections;
        }

        public boolean isRestricted() {
            return restricted;
        }
    }
    // </editor-fold>

}
