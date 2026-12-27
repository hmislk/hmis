package com.divudi.bean.inward;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.SessionController;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.clinical.ClinicalFindingValue;
import com.divudi.core.entity.clinical.Prescription;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.facade.ClinicalFindingValueFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PrescriptionFacade;
import com.divudi.core.util.ShownPageCheck;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.faces.component.UIViewRoot;
import javax.faces.context.FacesContext;
import javax.faces.event.PhaseEvent;
import javax.faces.event.PhaseId;
import javax.faces.event.PhaseListener;
import javax.faces.lifecycle.Lifecycle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Issue #27410: a click on a clinical page of an admission belongs to the admission of that page.
 */
class InpatientClinicalDataPageCheckTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final List<String> filled = new ArrayList<>();
    private final InpatientClinicalDataController c = new InpatientClinicalDataController() {
        @Override
        public void fillCurrentPatientLists(Patient patient) {
        }

        @Override
        public void fillCurrentEncounterLists(PatientEncounter encounter) {
            filled.add("visit " + encounter.getId());
            set("visitOfLists", encounter);
        }

        @Override
        public void fillAdmissionWardMedicines(PatientEncounter admission) {
            filled.add("ward " + admission.getId());
            set("admissionOfWardMedicines", admission);
        }

        @Override
        public void fillClinicalAssessments() {
            filled.add("assessments " + getParentAdmission().getId());
            set("admissionOfAssessments", getParentAdmission());
        }
    };

    private final MedicationAdministrationController dialogs = new MedicationAdministrationController();
    private final List<ClinicalFindingValue> saved = new ArrayList<>();
    private final List<Prescription> changedPrescriptions = new ArrayList<>();
    private final PatientEncounter a = admission(1L);
    private final PatientEncounter b = admission(2L);

    @BeforeEach
    void setUp() {
        faces.install();
        set("medicationAdministrationController", dialogs);
        set("sessionController", new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                return null;
            }

            @Override
            public Department getDepartment() {
                return null;
            }
        });
        set("clinicalFindingValueFacade", new ClinicalFindingValueFacade() {
            @Override
            public void create(ClinicalFindingValue v) {
                saved.add(v);
            }

            @Override
            public List<ClinicalFindingValue> findByJpql(String jpql, Map<String, Object> parameters) {
                return new ArrayList<>();
            }
        });
        set("ejbFacade", new PatientEncounterFacade() {
            @Override
            public void edit(PatientEncounter e) {
            }
        });
        set("prescriptionFacade", new PrescriptionFacade() {
            @Override
            public void edit(Prescription p) {
                changedPrescriptions.add(p);
            }
        });
        set("encounterFindingValues", new ArrayList<>());
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    private void set(String name, Object value) {
        try {
            Field field = InpatientClinicalDataController.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(c, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static PatientEncounter admission(Long id) {
        PatientEncounter e = new PatientEncounter();
        e.setId(id);
        e.setPatient(new Patient());
        return e;
    }

    private void open(PatientEncounter current, PatientEncounter admission) {
        c.setCurrent(current);
        c.setParentAdmission(admission);
    }

    private void phase(PhaseId id, Consumer<PhaseEvent> check) {
        faces.setCurrentPhaseId(id);
        check.accept(new PhaseEvent(faces, id, new NoLifecycle()));
    }

    private UIViewRoot openPage(Consumer<PhaseEvent> check) {
        faces.viewRoot = new UIViewRoot();
        phase(PhaseId.RENDER_RESPONSE, check);
        return faces.viewRoot;
    }

    private boolean click(UIViewRoot page, Consumer<PhaseEvent> check) {
        faces.messages.clear();
        faces.renderResponseCalled = false;
        faces.requestParameters.clear();
        faces.requestParameters.put("form", "form");
        faces.viewRoot = page;
        phase(PhaseId.APPLY_REQUEST_VALUES, check);
        return !faces.renderResponseCalled;
    }

    @Test
    void oldPageOfAnotherAdmissionIsRefused() {
        List<Consumer<PhaseEvent>> checks = List.of(c::checkVisitOfPage, c::checkAdmissionOfWardMedicines,
                c::checkAdmissionOfTimeline, c::checkAdmissionOfAssessments);
        for (Consumer<PhaseEvent> check : checks) {
            open(a, a);
            UIViewRoot page = openPage(check);
            assertTrue(click(page, check));
            open(b, b);
            assertFalse(click(page, check));
            assertEquals("[Nothing was saved. Another record was opened after this page. "
                    + "Open the record of this page again and enter the values again.]", faces.messages.toString());
        }
    }

    /** The assessment list of another admission changes the admission and leaves the open record. */
    @Test
    void wardMedicinePageIsRefusedWhenOnlyTheAdmissionChanged() {
        open(a, a);
        UIViewRoot page = openPage(c::checkAdmissionOfWardMedicines);
        open(a, b);
        assertFalse(click(page, c::checkAdmissionOfWardMedicines));
    }

    /** An assessment that is opened from the list changes the open record and keeps the admission. */
    @Test
    void assessmentListStillWorksWhenOnlyTheOpenRecordChanged() {
        open(a, a);
        UIViewRoot page = openPage(c::checkAdmissionOfAssessments);
        open(admission(5L), a);
        assertTrue(click(page, c::checkAdmissionOfAssessments));
    }

    /** A diagnosis saves a new assessment, so the assessment gets its id while its page is open. */
    @Test
    void newAssessmentThatGetsItsIdIsAccepted() {
        PatientEncounter assessment = admission(null);
        open(assessment, a);
        UIViewRoot page = openPage(c::checkVisitOfPage);
        assessment.setId(7L);
        assertTrue(click(page, c::checkVisitOfPage));
        open(admission(null), a);
        assertFalse(click(page, c::checkVisitOfPage));
    }

    @Test
    void pagesFillTheListsOfTheirOwnRecord() {
        open(a, a);
        openPage(c::checkVisitOfPage);
        UIViewRoot ward = openPage(c::checkAdmissionOfWardMedicines);
        openPage(c::checkAdmissionOfAssessments);
        assertEquals(List.of("visit 1", "ward 1", "assessments 1"), filled);
        filled.clear();

        assertTrue(click(ward, c::checkAdmissionOfWardMedicines));
        assertTrue(filled.isEmpty(), "the lists are filled only when they are of another record");

        set("admissionOfWardMedicines", b);
        assertTrue(click(ward, c::checkAdmissionOfWardMedicines));
        assertEquals(List.of("ward 1"), filled);
    }

    private static ClinicalFindingValue entry(Long id, PatientEncounter encounter) {
        ClinicalFindingValue v = new ClinicalFindingValue();
        v.setId(id);
        v.setEncounter(encounter);
        v.setPrescription(new Prescription());
        return v;
    }

    /** The entries of the page were removed with the change, so the page is old also when its admission is open again. */
    @Test
    void pageIsRefusedWhenItsAdmissionIsOpenedAgainAfterAnotherOne() {
        open(a, a);
        UIViewRoot page = openPage(c::checkVisitOfPage);
        open(b, b);
        openPage(c::checkVisitOfPage);
        open(a, a);
        UIViewRoot newPage = openPage(c::checkVisitOfPage);
        assertFalse(click(page, c::checkVisitOfPage));
        assertTrue(click(newPage, c::checkVisitOfPage));
    }

    @Test
    void sameAdmissionInTwoTabsIsAccepted() {
        open(a, a);
        UIViewRoot first = openPage(c::checkVisitOfPage);
        open(admission(1L), admission(1L));
        UIViewRoot second = openPage(c::checkVisitOfPage);
        assertTrue(click(first, c::checkVisitOfPage));
        assertTrue(click(second, c::checkVisitOfPage));
    }

    /** One tab: the page of A makes the empty entries when it is drawn. */
    @Test
    void entriesOfOneAdmissionDoNotGoToTheNext() {
        open(a, a);
        openPage(c::checkVisitOfPage);
        c.getEncounterInvestigation();
        c.getEncounterProcedure();
        c.setEncounterReferral(entry(30L, a));
        dialogs.setAdministeringCfv(entry(31L, a));
        c.setSelectedWardMedicineToOmit(entry(32L, a));

        open(b, b);
        openPage(c::checkVisitOfPage);
        assertSame(b, c.getEncounterInvestigation().getEncounter());
        assertSame(b.getPatient(), c.getEncounterInvestigation().getPatient());
        assertSame(b, c.getEncounterProcedure().getEncounter());
        assertNull(c.getEncounterReferral());
        assertNull(dialogs.getAdministeringCfv());
        assertNull(c.getSelectedWardMedicineToOmit());
    }

    @Test
    void entriesStayWhileTheSameAdmissionIsOpen() {
        open(a, a);
        openPage(c::checkVisitOfPage);
        ClinicalFindingValue letter = entry(30L, a);
        c.setEncounterReferral(letter);
        openPage(c::checkVisitOfPage);
        assertSame(letter, c.getEncounterReferral());
    }

    @Test
    void addedInvestigationIsSavedForTheOpenAdmission() {
        open(a, a);
        ClinicalFindingValue investigation = c.getEncounterInvestigation();
        investigation.setItemValue(new Investigation());
        open(b, b);
        c.addEncounterInvestigation();
        assertEquals(List.of(), saved, "an entry that was not added does not go to the next admission");
        c.setEncounterInvestigation(investigation);
        c.addEncounterInvestigation();
        assertEquals(List.of(investigation), saved);
        assertSame(b, investigation.getEncounter());
        assertSame(b.getPatient(), investigation.getPatient());
    }

    @Test
    void omitIsRefusedWhenTheDialogShowsAnotherMedicine() {
        open(a, a);
        c.setSelectedWardMedicineToOmit(entry(41L, a));
        c.setOmissionReason("reason");
        faces.requestParameters.put(ShownPageCheck.SHOWN_ENTRY, "40");
        c.omitAdmissionWardMedicine();
        assertTrue(changedPrescriptions.isEmpty());

        faces.requestParameters.put(ShownPageCheck.SHOWN_ENTRY, "41");
        c.omitAdmissionWardMedicine();
        assertEquals(1, changedPrescriptions.size());
    }

    @Test
    void administerIsRefusedWhenTheDialogShowsAnotherMedicine() {
        dialogs.setAdministeringCfv(entry(41L, a));
        faces.requestParameters.put(ShownPageCheck.SHOWN_ENTRY, "40");
        dialogs.recordAdministration();
        assertEquals("[Nothing was saved. Another entry was selected in another browser tab. Select the entry again.]", faces.messages.toString());
    }

    @Test
    void timelineIsMadeAgainForItsAdmission() {
        open(a, a);
        openPage(c::checkAdmissionOfTimeline);
        set("admissionOfTimeline", b); // the timeline of another admission, while the medicines are of this one
        openPage(c::checkAdmissionOfTimeline);
        assertSame(a, get("admissionOfTimeline"));
    }

    private Object get(String name) {
        try {
            Field field = InpatientClinicalDataController.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(c);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Each page that uses the open record of this bean needs the line of the check. */
    @Test
    void pagesCallTheCheck() throws Exception {
        String[][] pages = {
            {"checkVisitOfPage", "clinical_data", "clinical_data_images", "clinical_data_investigations",
                "clinical_data_diagnosis_card", "inward_clinical_assessment", "inward_clinical_discharge",
                "inward_assessment_inward_medicines", "inward_assessment_discharge_medicines",
                "inward_diagnosis_cards", "inward_letters"},
            {"checkAdmissionOfWardMedicines", "inward_ward_medicines"},
            {"checkAdmissionOfTimeline", "inward_ward_medicines_timeline"},
            {"checkAdmissionOfAssessments", "inward_clinical_assessment_list"}};
        for (String[] group : pages) {
            for (int i = 1; i < group.length; i++) {
                String text = new String(Files.readAllBytes(Paths.get("src/main/webapp/inward/" + group[i] + ".xhtml")), StandardCharsets.UTF_8);
                assertTrue(text.contains("<f:view beforePhase=\"#{inpatientClinicalDataController." + group[0] + "}\""), group[i]);
                assertFalse(text.contains("patient=\"#{patientController.current}\""), group[i]);
            }
        }
    }

    private static class NoLifecycle extends Lifecycle {

        @Override
        public void addPhaseListener(PhaseListener listener) {
        }

        @Override
        public void execute(FacesContext context) {
        }

        @Override
        public PhaseListener[] getPhaseListeners() {
            return new PhaseListener[0];
        }

        @Override
        public void removePhaseListener(PhaseListener listener) {
        }

        @Override
        public void render(FacesContext context) {
        }
    }
}
