package com.divudi.service.forms;

import com.divudi.core.data.EncounterType;
import com.divudi.core.data.forms.ClinicalFormDraft;
import com.divudi.core.data.forms.ClinicalFormSaveResult;
import com.divudi.core.data.forms.ClinicalFormSaveResult.Outcome;
import com.divudi.core.data.inward.PatientEncounterType;
import com.divudi.core.data.web.ComponentPresentationType;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.inward.PatientFormEntry;
import com.divudi.core.entity.inward.PatientFormEntryHistory;
import com.divudi.core.entity.web.CaptureComponent;
import com.divudi.core.entity.web.DesignComponent;
import com.divudi.core.entity.web.DesignComponentChoice;
import com.divudi.core.entity.web.DesignComponentDepartment;
import com.divudi.core.facade.DesignComponentDepartmentFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PatientFormEntryFacade;
import com.divudi.core.facade.PatientFormEntryHistoryFacade;
import com.divudi.core.facade.web.CaptureComponentFacade;
import com.divudi.core.facade.web.DesignComponentChoiceFacade;
import com.divudi.core.facade.web.DesignComponentFacade;
import com.divudi.core.util.forms.ClinicalFormRules;
import com.divudi.core.util.forms.FormCalculator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javax.ejb.EJB;
import javax.ejb.Stateless;

/**
 * Clinic forms of outpatient visits (#27576): available forms, child visits,
 * filling, saving and finalising entries. Privileges are checked by the caller.
 * <p>
 * Locks are always taken in this order: top visit, parent entry, entry.
 */
@Stateless
public class ClinicalFormService {

    static final String STALE_MESSAGE = "This form was saved by another user after you opened it. "
            + "Your text is kept on the screen: copy it, reload the form, and enter it again.";
    static final String FINALISED_MESSAGE = "This form is finalised. It cannot be changed.";
    private static final String NOT_FOUND_MESSAGE = "This form was not found. It may have been removed.";
    public static final String PARENT_EXISTS_MESSAGE = "This visit already has this form. Open it.";
    public static final String PARENT_FINALISED_MESSAGE = "The parent form of this visit is finalised. "
            + "Start a new visit for a new review.";

    @EJB
    private DesignComponentFacade designComponentFacade;
    @EJB
    private DesignComponentChoiceFacade designComponentChoiceFacade;
    @EJB
    private DesignComponentDepartmentFacade designComponentDepartmentFacade;
    @EJB
    private PatientEncounterFacade patientEncounterFacade;
    @EJB
    private PatientFormEntryFacade patientFormEntryFacade;
    @EJB
    private CaptureComponentFacade captureComponentFacade;
    @EJB
    private PatientFormEntryHistoryFacade patientFormEntryHistoryFacade;

    // ------------------------------------------------------------------ forms

    public List<DesignComponent> listAvailableForms(Department department, boolean canViewRestricted) {
        Map<String, Object> m = new HashMap<>();
        m.put("pt", ComponentPresentationType.DataEntryForm);
        m.put("ret", false);
        List<DesignComponent> forms = designComponentFacade.findByJpql("select d from DesignComponent d "
                + " where d.componentPresentationType=:pt and d.retired=:ret order by d.name", m);

        Map<String, Object> dm = new HashMap<>();
        dm.put("ret", false);
        List<DesignComponentDepartment> rows = designComponentDepartmentFacade.findByJpql(
                "select dd from DesignComponentDepartment dd where dd.retired=:ret", dm);
        Map<Long, Set<Long>> departmentsOfForm = new HashMap<>();
        for (DesignComponentDepartment row : rows) {
            if (row.getDesignComponent() != null && row.getDepartment() != null) {
                departmentsOfForm.computeIfAbsent(row.getDesignComponent().getId(), k -> new HashSet<>())
                        .add(row.getDepartment().getId());
            }
        }

        Map<Long, DesignComponent> available = new LinkedHashMap<>();
        for (DesignComponent form : forms) {
            Set<Long> allowed = departmentsOfForm.get(form.getId());
            boolean inDepartment = allowed == null || (department != null && allowed.contains(department.getId()));
            if (inDepartment && (canViewRestricted || !ClinicalFormRules.isRestrictedForm(form))) {
                available.put(form.getId(), form);
            }
        }

        List<DesignComponent> ordered = new ArrayList<>();
        for (DesignComponent form : available.values()) {
            if (form.getParent() != null && available.containsKey(form.getParent().getId())) {
                continue;
            }
            ordered.add(form);
            available.values().stream()
                    .filter(c -> c.getParent() != null && c.getParent().getId().equals(form.getId()))
                    .sorted(CHILD_FORM_ORDER)
                    .forEach(ordered::add);
        }
        for (DesignComponent form : available.values()) {
            if (!ordered.contains(form)) {
                ordered.add(form);
            }
        }
        return ordered;
    }

    private static final Comparator<DesignComponent> CHILD_FORM_ORDER = Comparator
            .comparing(DesignComponent::getOrderNo, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(DesignComponent::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));

    public List<DesignComponent> listChildForms(DesignComponent parentForm) {
        if (parentForm == null || parentForm.getId() == null) {
            return new ArrayList<>();
        }
        Map<String, Object> m = new HashMap<>();
        m.put("p", parentForm);
        m.put("pt", ComponentPresentationType.DataEntryForm);
        m.put("ret", false);
        List<DesignComponent> children = new ArrayList<>(designComponentFacade.findByJpql(
                "select d from DesignComponent d where d.parent=:p "
                + " and d.componentPresentationType=:pt and d.retired=:ret", m));
        children.sort(CHILD_FORM_ORDER);
        return children;
    }

    public List<DesignComponent> listFields(DesignComponent form) {
        if (form == null || form.getId() == null) {
            return new ArrayList<>();
        }
        Map<String, Object> m = new HashMap<>();
        m.put("def", form);
        m.put("ret", false);
        return designComponentFacade.findByJpql("select d from DesignComponent d "
                + " where d.dataEntryForm=:def and d.retired=:ret order by d.orderNo", m);
    }

    public List<DesignComponentChoice> listChoices(DesignComponent field) {
        if (field == null || field.getId() == null) {
            return new ArrayList<>();
        }
        Map<String, Object> m = new HashMap<>();
        m.put("dc", field);
        m.put("ret", false);
        return designComponentChoiceFacade.findByJpql("select c from DesignComponentChoice c "
                + " where c.designComponent=:dc and c.retired=:ret order by c.orderNo", m);
    }

    // ----------------------------------------------------------------- visits

    public PatientEncounter topVisit(PatientEncounter encounter) {
        if (encounter == null) {
            return null;
        }
        return encounter.getParentEncounter() != null ? encounter.getParentEncounter() : encounter;
    }

    public List<PatientEncounter> listChildVisits(PatientEncounter topVisit) {
        if (topVisit == null || topVisit.getId() == null) {
            return new ArrayList<>();
        }
        Map<String, Object> m = new HashMap<>();
        m.put("p", topVisit);
        m.put("t", PatientEncounterType.ClinicVisit);
        m.put("ret", false);
        return patientEncounterFacade.findByJpql("select e from PatientEncounter e "
                + " where e.parentEncounter=:p and e.patientEncounterType=:t and e.retired=:ret "
                + " order by e.createdAt, e.id", m);
    }

    /**
     * @return the new child visit, or null when the given visit is not saved or
     * is retired
     */
    public PatientEncounter addChildVisit(PatientEncounter anyVisitOfTheFamily, String label, WebUser user,
            Department dept, Institution ins) {
        if (anyVisitOfTheFamily == null || anyVisitOfTheFamily.getId() == null || user == null) {
            return null;
        }
        PatientEncounter top = topVisit(patientEncounterFacade.find(anyVisitOfTheFamily.getId()));
        if (top == null || top.isRetired()) {
            return null;
        }
        String name = label == null ? "" : label.trim();
        if (name.isEmpty()) {
            name = dept != null && dept.getName() != null ? dept.getName() : "Clinic Visit";
        }
        if (name.length() > 255) {
            name = name.substring(0, 255);
        }
        Date now = new Date();
        PatientEncounter child = new PatientEncounter();
        child.setParentEncounter(top);
        child.setPatient(top.getPatient());
        child.setPatientEncounterType(PatientEncounterType.ClinicVisit);
        // Set explicitly: a null encounter type is read as Admission
        child.setEncounterType(EncounterType.Opd);
        child.setEncounterDate(now);
        child.setEncounterDateTime(now);
        child.setFromTime(now);
        child.setCreatedAt(now);
        child.setCreater(user);
        child.setDepartment(dept);
        child.setInstitution(ins);
        child.setName(name);
        patientEncounterFacade.create(child);
        patientEncounterFacade.flush();
        return child;
    }

    // ---------------------------------------------------------------- entries

    public List<PatientFormEntry> listEntries(PatientEncounter visit) {
        if (visit == null || visit.getId() == null) {
            return new ArrayList<>();
        }
        Map<String, Object> m = new HashMap<>();
        m.put("pe", visit);
        m.put("ret", false);
        return patientFormEntryFacade.findByJpql("select pfe from PatientFormEntry pfe "
                + " where pfe.patientEncounter=:pe and pfe.retired=:ret order by pfe.id", m);
    }

    private List<CaptureComponent> listStoredComponents(PatientFormEntry entry) {
        Map<String, Object> m = new HashMap<>();
        m.put("pfe", entry);
        m.put("ret", false);
        return captureComponentFacade.findByJpql("select cc from CaptureComponent cc "
                + " where cc.patientFormEntry=:pfe and cc.retired=:ret order by cc.id", m);
    }

    private List<CaptureComponent> buildComponents(DesignComponent form) {
        return buildComponents(listFields(form), form);
    }

    private List<CaptureComponent> buildComponents(List<DesignComponent> fields, DesignComponent form) {
        List<CaptureComponent> components = new ArrayList<>();
        if (fields.isEmpty()) {
            return components;
        }
        Map<Long, List<DesignComponentChoice>> choices = listChoicesOfForm(form);
        for (DesignComponent field : fields) {
            List<DesignComponentChoice> ofField = choices.get(field.getId());
            components.add(ClinicalFormRules.newComponent(field,
                    ofField == null ? new ArrayList<>() : ofField));
        }
        return components;
    }

    /** The choices of all fields of a form, by field id: one query. */
    private Map<Long, List<DesignComponentChoice>> listChoicesOfForm(DesignComponent form) {
        Map<String, Object> m = new HashMap<>();
        m.put("def", form);
        m.put("ret", false);
        List<DesignComponentChoice> all = designComponentChoiceFacade.findByJpql("select c from DesignComponentChoice c "
                + " where c.designComponent.dataEntryForm=:def and c.retired=:ret order by c.orderNo, c.id", m);
        Map<Long, List<DesignComponentChoice>> byField = new HashMap<>();
        for (DesignComponentChoice c : all) {
            if (c.getDesignComponent() != null) {
                byField.computeIfAbsent(c.getDesignComponent().getId(), k -> new ArrayList<>()).add(c);
            }
        }
        return byField;
    }

    /** True when the form has child forms: its entries live on the top visit. */
    public boolean isParentForm(DesignComponent form) {
        return form != null && form.getParent() == null && !listChildForms(form).isEmpty();
    }

    private List<Long> listEntryIds(PatientEncounter visit, DesignComponent form) {
        Map<String, Object> m = new HashMap<>();
        m.put("pe", visit);
        m.put("f", form);
        m.put("ret", false);
        return patientFormEntryFacade.findLongList("select pfe.id from PatientFormEntry pfe "
                + " where pfe.patientEncounter=:pe and pfe.designComponent=:f and pfe.retired=:ret "
                + " order by pfe.id desc", m);
    }

    /**
     * The newest entry of a form on a visit that is not finalised; null when
     * there is none. Not locked.
     */
    public PatientFormEntry findOpenEntry(PatientEncounter visit, DesignComponent form) {
        if (visit == null || visit.getId() == null || form == null || form.getId() == null) {
            return null;
        }
        for (Long id : listEntryIds(visit, form)) {
            PatientFormEntry e = patientFormEntryFacade.find(id);
            if (e != null && !e.isRetired() && !e.isFinalised()) {
                return e;
            }
        }
        return null;
    }

    /**
     * True when a child form cannot be started on this visit family, because
     * every entry of its parent form on the top visit is finalised.
     */
    public boolean isParentEntryFinalised(PatientEncounter visit, DesignComponent childForm) {
        if (visit == null || childForm == null || childForm.getParent() == null) {
            return false;
        }
        PatientEncounter top = topVisit(visit);
        return !listEntryIds(top, childForm.getParent()).isEmpty()
                && findOpenEntry(top, childForm.getParent()) == null;
    }

    private static int formVersionOf(DesignComponent form) {
        return form.getFormVersion() == null ? 1 : form.getFormVersion();
    }

    private static int saveCountOf(PatientFormEntry entry) {
        return entry.getSaveCount() == null ? 0 : entry.getSaveCount();
    }

    public ClinicalFormDraft startEntry(PatientEncounter visit, DesignComponent form, Department dept) {
        if (visit == null || form == null) {
            return null;
        }
        PatientFormEntry entry = new PatientFormEntry();
        // An entry of a parent form always belongs to the top visit
        entry.setPatientEncounter(isParentForm(form) ? topVisit(visit) : visit);
        entry.setDesignComponent(form);
        entry.setDepartment(dept);
        entry.setFormVersion(formVersionOf(form));
        entry.setSaveCount(0);
        ClinicalFormDraft draft = new ClinicalFormDraft();
        draft.setEntry(entry);
        draft.setComponents(buildComponents(form));
        return draft;
    }

    /**
     * @return the draft, or null when there is no such entry or it is retired.
     * The components are copies: nothing changes in the database until save.
     */
    public ClinicalFormDraft loadEntry(Long entryId) {
        PatientFormEntry entry = entryId == null ? null : patientFormEntryFacade.findWithoutCache(entryId);
        if (entry == null || entry.isRetired()) {
            return null;
        }
        List<CaptureComponent> components = new ArrayList<>();
        for (CaptureComponent stored : listStoredComponents(entry)) {
            CaptureComponent cc = ClinicalFormRules.copy(stored);
            if (cc.getRequired() == null && cc.getDesignComponent() != null) {
                // Saved by the inpatient page, before the snapshot columns
                ClinicalFormRules.fillMissingSnapshot(cc, listChoices(cc.getDesignComponent()));
            }
            components.add(cc);
        }

        // A repeat group saved with no rows still needs one blank row to type in
        DesignComponent form = entry.getDesignComponent();
        if (form != null && entry.getFormVersion() != null && entry.getFormVersion() == formVersionOf(form)
                && !isLocked(entry)) {
            Set<String> groups = new HashSet<>();
            components.stream().map(ClinicalFormRules::groupOf).filter(Objects::nonNull).forEach(groups::add);
            List<DesignComponent> missing = new ArrayList<>();
            for (DesignComponent field : listFields(form)) {
                String group = field.getRepeatGroup() == null ? "" : field.getRepeatGroup().trim();
                if (!group.isEmpty() && !groups.contains(group)) {
                    missing.add(field);
                }
            }
            components.addAll(buildComponents(missing, form));
        }
        components.sort(ClinicalFormRules.DISPLAY_ORDER);

        ClinicalFormDraft draft = new ClinicalFormDraft();
        draft.setEntry(entry);
        draft.setComponents(components);
        draft.setLoadedSaveCount(saveCountOf(entry));
        return draft;
    }

    /**
     * The components of one new row of a repeat group. The draft is not
     * changed: the caller adds them to draft.getComponents().
     */
    public List<CaptureComponent> newRepeatRow(ClinicalFormDraft draft, String repeatGroup) {
        List<CaptureComponent> row = new ArrayList<>();
        if (draft == null || repeatGroup == null || repeatGroup.trim().isEmpty()) {
            return row;
        }
        String group = repeatGroup.trim();
        List<CaptureComponent> present = inGroup(draft.getComponents(), group);
        List<CaptureComponent> removed = inGroup(draft.getRemovedComponents(), group);
        int next = 0;
        List<CaptureComponent> all = new ArrayList<>(present);
        all.addAll(removed);
        for (CaptureComponent cc : all) {
            next = Math.max(next, (cc.getRowIndex() == null ? 0 : cc.getRowIndex()) + 1);
        }
        List<CaptureComponent> source = !present.isEmpty() ? present : removed;
        if (source.isEmpty()) {
            source = inGroup(buildComponents(draft.getEntry().getDesignComponent()), group);
        }
        Integer templateRow = source.stream().map(CaptureComponent::getRowIndex).filter(Objects::nonNull)
                .min(Integer::compareTo).orElse(null);
        for (CaptureComponent cc : source) {
            if (Objects.equals(cc.getRowIndex(), templateRow)) {
                row.add(ClinicalFormRules.emptyCopy(cc, next));
            }
        }
        row.sort(ClinicalFormRules.DISPLAY_ORDER);
        return row;
    }

    private static List<CaptureComponent> inGroup(List<CaptureComponent> components, String group) {
        List<CaptureComponent> result = new ArrayList<>();
        for (CaptureComponent cc : components) {
            if (group.equals(ClinicalFormRules.groupOf(cc))) {
                result.add(cc);
            }
        }
        return result;
    }

    // ------------------------------------------------------------------- save

    private static ClinicalFormSaveResult refused(Outcome outcome, String message) {
        ClinicalFormSaveResult result = new ClinicalFormSaveResult(outcome);
        result.getErrors().add(message);
        return result;
    }

    private static boolean writesToVisit(List<CaptureComponent> components) {
        return components.stream().anyMatch(cc -> cc.getEncounterTarget() != null
                && !cc.getEncounterTarget().trim().isEmpty());
    }

    public ClinicalFormSaveResult save(ClinicalFormDraft draft, WebUser user) {
        if (draft == null || draft.getEntry() == null || user == null
                || draft.getEntry().getDesignComponent() == null
                || draft.getEntry().getPatientEncounter() == null) {
            return refused(Outcome.NOT_FOUND, NOT_FOUND_MESSAGE);
        }
        PatientFormEntry onScreen = draft.getEntry();
        boolean isNew = onScreen.getId() == null;
        // Ids come from the draft so that the first statements of the
        // transaction are the locking reads, which see the latest rows
        Long topVisitId = topVisit(onScreen.getPatientEncounter()).getId();
        DesignComponent screenForm = onScreen.getDesignComponent();
        boolean newParentFormEntry = isNew && isParentForm(screenForm);
        boolean needsVisitLock = writesToVisit(draft.getComponents())
                || (isNew && screenForm.getParent() != null) || newParentFormEntry;
        PatientEncounter top = needsVisitLock ? patientEncounterFacade.findWithLock(topVisitId) : null;

        PatientFormEntry stored = null;
        if (!isNew) {
            PatientFormEntry parent = onScreen.getParentEntry() == null ? null
                    : patientFormEntryFacade.findWithLock(onScreen.getParentEntry().getId());
            stored = patientFormEntryFacade.findWithLock(onScreen.getId());
            if (stored == null || stored.isRetired()) {
                return refused(Outcome.NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            if (saveCountOf(stored) != draft.getLoadedSaveCount()) {
                return refused(Outcome.STALE, STALE_MESSAGE);
            }
            if (stored.isFinalised() || (parent != null && parent.isFinalised())) {
                return refused(Outcome.FINALISED, FINALISED_MESSAGE);
            }
        }

        DesignComponent form = designComponentFacade.find(screenForm.getId());
        PatientEncounter visit = patientEncounterFacade.find(isNew
                ? (newParentFormEntry ? topVisitId : onScreen.getPatientEncounter().getId())
                : stored.getPatientEncounter().getId());
        if (form == null || (isNew && form.isRetired()) || visit == null || visit.isRetired()) {
            return refused(Outcome.NOT_FOUND, NOT_FOUND_MESSAGE);
        }
        if (top == null) {
            top = topVisit(visit);
        }

        DesignComponent parentForm = null;
        PatientFormEntry parentEntry = null;
        if (isNew && form.getParent() != null && !form.getParent().isRetired()
                && form.getParent().getComponentPresentationType() == ComponentPresentationType.DataEntryForm) {
            parentForm = form.getParent();
            parentEntry = lockParentEntry(top, parentForm);
            if (parentEntry != null && parentEntry.isFinalised()) {
                // A finalised report must not gain a new part
                return refused(Outcome.FINALISED, PARENT_FINALISED_MESSAGE);
            }
        }
        if (newParentFormEntry && findOpenEntry(top, form) != null) {
            // One open report for each visit; the top visit is locked here
            return refused(Outcome.INVALID, PARENT_EXISTS_MESSAGE);
        }

        Map<Long, CaptureComponent> storedComponents = new HashMap<>();
        if (!isNew) {
            listStoredComponents(stored).forEach(cc -> storedComponents.put(cc.getId(), cc));
        }
        for (CaptureComponent cc : draft.getComponents()) {
            if (cc.getId() != null && !storedComponents.containsKey(cc.getId())) {
                return refused(Outcome.STALE, STALE_MESSAGE);
            }
        }

        List<FormCalculator.CalculationError> calculationErrors = FormCalculator.calculateAll(draft.getComponents());
        List<String> errors = ClinicalFormRules.validate(draft.getComponents(), calculationErrors);
        if (!errors.isEmpty()) {
            ClinicalFormSaveResult result = new ClinicalFormSaveResult(Outcome.INVALID);
            result.setErrors(errors);
            return result;
        }

        // Only a new or changed weight or height goes to the visit, so that
        // saving an older form again does not put back an older value
        List<CaptureComponent> visitWrites = new ArrayList<>();
        for (CaptureComponent cc : draft.getComponents()) {
            if (cc.getEncounterTarget() == null || ClinicalFormRules.groupOf(cc) != null) {
                continue;
            }
            Double value = ClinicalFormRules.numericValue(cc);
            CaptureComponent before = cc.getId() == null ? null : storedComponents.get(cc.getId());
            if (value != null && (before == null || !value.equals(ClinicalFormRules.numericValue(before)))) {
                visitWrites.add(cc);
            }
        }

        // Everything below writes
        Date now = new Date();
        PatientFormEntry target = stored;
        if (isNew) {
            if (parentForm != null && parentEntry == null) {
                parentEntry = createEmptyEntry(top, parentForm, onScreen.getDepartment(), user, now);
            }
            target = new PatientFormEntry();
            target.setPatientEncounter(visit);
            target.setDesignComponent(form);
            target.setParentEntry(parentEntry);
            target.setDepartment(onScreen.getDepartment());
            target.setFormVersion(onScreen.getFormVersion() != null ? onScreen.getFormVersion() : formVersionOf(form));
            target.setSaveCount(0);
            target.setCreater(user);
            target.setCreatedAt(now);
            patientFormEntryFacade.create(target);
        }
        target.setComments(onScreen.getComments());
        target.setSaveCount(saveCountOf(target) + 1);
        target.setEditor(user);
        target.setEditedAt(now);

        Map<CaptureComponent, Boolean> empty = new IdentityHashMap<>();
        ClinicalFormRules.emptyRepeatRows(draft.getComponents()).forEach(cc -> empty.put(cc, true));
        List<CaptureComponent> kept = new ArrayList<>();
        Set<Long> retireIds = new HashSet<>();
        for (CaptureComponent cc : draft.getComponents()) {
            if (!empty.containsKey(cc)) {
                kept.add(ClinicalFormRules.copy(cc));
            } else if (cc.getId() != null) {
                retireIds.add(cc.getId());
            }
        }
        draft.getRemovedComponents().stream().map(CaptureComponent::getId).filter(Objects::nonNull)
                .forEach(retireIds::add);
        ClinicalFormRules.renumberRows(kept);

        for (CaptureComponent cc : kept) {
            cc.setPatientFormEntry(target);
            if (cc.getId() == null) {
                cc.setCreater(user);
                cc.setCreatedAt(now);
                captureComponentFacade.create(cc);
            } else {
                retireIds.remove(cc.getId());
                captureComponentFacade.edit(cc);
            }
        }
        for (Long id : retireIds) {
            CaptureComponent cc = storedComponents.get(id);
            if (cc != null) {
                cc.setRetired(true);
                cc.setRetirer(user);
                cc.setRetiredAt(now);
                captureComponentFacade.edit(cc);
            }
        }

        writeToVisit(top, visitWrites);
        patientFormEntryFacade.edit(target);
        addHistory(target, kept, user, now, "SAVE");
        patientFormEntryFacade.flush();

        List<CaptureComponent> onScreenAfter = new ArrayList<>(kept);
        onScreenAfter.addAll(blankRowsForEmptiedGroups(draft.getComponents(), kept));
        onScreenAfter.sort(ClinicalFormRules.DISPLAY_ORDER);
        draft.setEntry(target);
        draft.setComponents(onScreenAfter);
        draft.setRemovedComponents(new ArrayList<>());
        draft.setLoadedSaveCount(target.getSaveCount());

        ClinicalFormSaveResult result = new ClinicalFormSaveResult(Outcome.SAVED);
        result.setSaveCount(target.getSaveCount());
        result.setEntryId(target.getId());
        return result;
    }

    private static List<CaptureComponent> blankRowsForEmptiedGroups(List<CaptureComponent> before,
            List<CaptureComponent> kept) {
        Set<String> keptGroups = new HashSet<>();
        kept.stream().map(ClinicalFormRules::groupOf).filter(Objects::nonNull).forEach(keptGroups::add);
        Map<String, Integer> firstRow = new HashMap<>();
        List<CaptureComponent> blanks = new ArrayList<>();
        for (CaptureComponent cc : before) {
            String group = ClinicalFormRules.groupOf(cc);
            if (group == null || keptGroups.contains(group)) {
                continue;
            }
            int row = cc.getRowIndex() == null ? 0 : cc.getRowIndex();
            if (firstRow.computeIfAbsent(group, k -> row) == row) {
                blanks.add(ClinicalFormRules.emptyCopy(cc, 0));
            }
        }
        return blanks;
    }

    /**
     * The entry of the parent form on the top visit, locked: the newest not
     * finalised one, else the newest; null when there is none.
     */
    private PatientFormEntry lockParentEntry(PatientEncounter top, DesignComponent parentForm) {
        List<Long> ids = listEntryIds(top, parentForm);
        PatientFormEntry newest = null;
        for (Long id : ids) {
            PatientFormEntry candidate = patientFormEntryFacade.findWithLock(id);
            if (candidate == null || candidate.isRetired()) {
                continue;
            }
            if (!candidate.isFinalised()) {
                return candidate;
            }
            if (newest == null) {
                newest = candidate;
            }
        }
        return newest;
    }

    private PatientFormEntry createEmptyEntry(PatientEncounter visit, DesignComponent form, Department department,
            WebUser user, Date now) {
        PatientFormEntry entry = new PatientFormEntry();
        entry.setPatientEncounter(visit);
        entry.setDesignComponent(form);
        entry.setDepartment(department);
        entry.setFormVersion(formVersionOf(form));
        entry.setSaveCount(0);
        entry.setCreater(user);
        entry.setCreatedAt(now);
        patientFormEntryFacade.create(entry);
        for (CaptureComponent cc : buildComponents(form)) {
            // Blank repeat rows are not stored
            if (ClinicalFormRules.groupOf(cc) == null) {
                cc.setPatientFormEntry(entry);
                cc.setCreater(user);
                cc.setCreatedAt(now);
                captureComponentFacade.create(cc);
            }
        }
        return entry;
    }

    private void writeToVisit(PatientEncounter top, List<CaptureComponent> components) {
        boolean changed = false;
        for (CaptureComponent cc : components) {
            Double value = ClinicalFormRules.numericValue(cc);
            if (value == null || cc.getEncounterTarget() == null) {
                continue;
            }
            if ("WEIGHT".equals(cc.getEncounterTarget())) {
                top.setWeight(value);
                changed = true;
            } else if ("HEIGHT".equals(cc.getEncounterTarget())) {
                top.setHeight(value);
                changed = true;
            }
        }
        if (changed) {
            patientEncounterFacade.edit(top);
        }
    }

    private void addHistory(PatientFormEntry entry, List<CaptureComponent> components, WebUser user, Date now,
            String action) {
        List<CaptureComponent> ordered = new ArrayList<>(components);
        ordered.sort(ClinicalFormRules.DISPLAY_ORDER);
        PatientFormEntryHistory history = new PatientFormEntryHistory();
        history.setPatientFormEntry(entry);
        history.setSaveCount(saveCountOf(entry));
        history.setSavedBy(user);
        history.setSavedAt(now);
        history.setAnswersJson(ClinicalFormRules.answersJson(ordered, entry.getComments()));
        history.setAction(action);
        patientFormEntryHistoryFacade.create(history);
    }

    // --------------------------------------------------------------- finalise

    public ClinicalFormSaveResult finalise(Long parentOrStandaloneEntryId, WebUser user) {
        return finalise(parentOrStandaloneEntryId, user, null);
    }

    /**
     * @param expectedSaveCount the save count the user saw; when the entry was
     * saved after that, the finalise is refused as STALE. Null = no check.
     */
    public ClinicalFormSaveResult finalise(Long parentOrStandaloneEntryId, WebUser user, Integer expectedSaveCount) {
        if (parentOrStandaloneEntryId == null || user == null) {
            return refused(Outcome.NOT_FOUND, NOT_FOUND_MESSAGE);
        }
        PatientFormEntry entry = patientFormEntryFacade.findWithLock(parentOrStandaloneEntryId);
        if (entry == null || entry.isRetired()) {
            return refused(Outcome.NOT_FOUND, NOT_FOUND_MESSAGE);
        }
        if (entry.getParentEntry() != null) {
            return refused(Outcome.INVALID, "Finalise the parent form. This form is part of it.");
        }
        if (entry.isFinalised()) {
            return refused(Outcome.FINALISED, FINALISED_MESSAGE);
        }
        if (expectedSaveCount != null && saveCountOf(entry) != expectedSaveCount) {
            return refused(Outcome.STALE, STALE_MESSAGE);
        }
        Map<String, Object> m = new HashMap<>();
        m.put("p", entry);
        m.put("ret", false);
        List<Long> childIds = patientFormEntryFacade.findLongList("select pfe.id from PatientFormEntry pfe "
                + " where pfe.parentEntry=:p and pfe.retired=:ret order by pfe.id", m);
        List<PatientFormEntry> entries = new ArrayList<>();
        entries.add(entry);
        for (Long id : childIds) {
            PatientFormEntry child = patientFormEntryFacade.findWithLock(id);
            if (child != null && !child.isRetired() && !child.isFinalised()) {
                entries.add(child);
            }
        }
        Date now = new Date();
        for (PatientFormEntry e : entries) {
            e.setFinalised(true);
            e.setFinalisedBy(user);
            e.setFinalisedAt(now);
            patientFormEntryFacade.edit(e);
            addHistory(e, listStoredComponents(e), user, now, "FINALISE");
        }
        ClinicalFormSaveResult result = new ClinicalFormSaveResult(Outcome.SAVED);
        result.setSaveCount(saveCountOf(entry));
        result.setEntryId(entry.getId());
        return result;
    }

    public boolean isLocked(PatientFormEntry entry) {
        if (entry == null) {
            return false;
        }
        PatientFormEntry current = entry.getId() == null ? entry : patientFormEntryFacade.find(entry.getId());
        if (current == null) {
            current = entry;
        }
        if (current.isFinalised()) {
            return true;
        }
        PatientFormEntry parent = current.getParentEntry();
        if (parent == null) {
            return false;
        }
        PatientFormEntry currentParent = parent.getId() == null ? parent : patientFormEntryFacade.find(parent.getId());
        return currentParent != null && currentParent.isFinalised();
    }

    /** Oldest first. */
    public List<PatientFormEntryHistory> listHistory(PatientFormEntry entry) {
        if (entry == null || entry.getId() == null) {
            return Collections.emptyList();
        }
        Map<String, Object> m = new HashMap<>();
        m.put("e", entry);
        return patientFormEntryHistoryFacade.findByJpql("select h from PatientFormEntryHistory h "
                + " where h.patientFormEntry=:e order by h.id", m);
    }
}
