package com.divudi.core.util;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.clinical.PastPatientEncounterController;
import com.divudi.bean.clinical.PatientEncounterController;
import com.divudi.bean.common.PatientController;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.Person;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.faces.component.UIComponent;
import javax.faces.component.UIForm;
import javax.faces.component.UIPanel;
import javax.faces.component.UIViewRoot;
import javax.faces.context.FacesContext;
import javax.faces.context.PartialViewContextWrapper;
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
 * Issue #27410: a click on a clinical page belongs to the record of that page.
 */
class ShownPageCheckTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final List<Patient> filled = new ArrayList<>();
    private final PatientEncounterController visits = new PatientEncounterController() {
        @Override
        public void fillCurrentPatientLists(Patient patient) {
            filled.add(patient);
            set(PatientEncounterController.class, this, "patientOfLists", patient);
        }
    };
    private final PatientController patients = new PatientController();

    @BeforeEach
    void setUp() {
        faces.install();
        set(PatientController.class, patients, "patientEncounterController", visits);
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    private static void set(Class<?> type, Object target, String name, Object value) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Patient patient(Long id) {
        Patient p = new Patient();
        p.setId(id);
        return p;
    }

    private static PatientEncounter visit(Long id, Patient p) {
        PatientEncounter e = new PatientEncounter();
        e.setId(id);
        e.setPatient(p);
        return e;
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

    private boolean click(UIViewRoot page, String form, Consumer<PhaseEvent> check) {
        faces.messages.clear();
        faces.renderResponseCalled = false;
        faces.requestParameters.clear();
        faces.requestParameters.put(form, form);
        faces.viewRoot = page;
        phase(PhaseId.APPLY_REQUEST_VALUES, check);
        return !faces.renderResponseCalled;
    }

    @Test
    void formsSetAutocompleteOff() {
        set(PatientController.class, patients, "current", patient(1L));
        UIForm form = new UIForm();
        UIForm formOfFacet = new UIForm();
        faces.viewRoot = new UIViewRoot() {
            @Override
            public Iterator<UIComponent> getFacetsAndChildren() {
                return Arrays.<UIComponent>asList(new UIPanel() {
                    @Override
                    public Iterator<UIComponent> getFacetsAndChildren() {
                        return Arrays.<UIComponent>asList(formOfFacet).iterator();
                    }
                }, form).iterator();
            }
        };
        phase(PhaseId.RENDER_RESPONSE, patients::checkPatientOfPage);
        assertEquals("off", form.getPassThroughAttributes().get("autocomplete"));
        assertEquals("off", formOfFacet.getPassThroughAttributes().get("autocomplete"));
    }

    @Test
    void refusesAnOldProfileInEveryForm() {
        set(PatientController.class, patients, "current", patient(1L));
        UIViewRoot oldPage = openPage(patients::checkPatientOfPage);
        assertTrue(click(oldPage, "j_idt200", patients::checkPatientOfPage));
        set(PatientController.class, patients, "current", patient(2L));
        for (String form : new String[]{"j_idt200", "j_idt300", "formJourney"}) {
            assertFalse(click(oldPage, form, patients::checkPatientOfPage));
            assertEquals("[Nothing was saved. This page was opened for another patient. "
                    + "Open that patient again and enter the values again.]", faces.messages.toString());
        }
        assertTrue(click(oldPage, "j_idt146:menuForm", patients::checkPatientOfPage));
        assertTrue(click(oldPage, "j_idt146:notificationPushForm", patients::checkPatientOfPage));
        assertFalse(click(oldPage, "formOfmenuForm", patients::checkPatientOfPage));
    }

    @Test
    void profileWritesToItsPatientAndShowsTheListsOfItsPatient() {
        Patient shown = patient(1L);
        set(PatientController.class, patients, "current", shown);
        visits.setPatient(patient(9L));
        UIViewRoot page = openPage(patients::checkPatientOfPage);
        assertSame(shown, get("patient"));
        assertEquals(List.of(shown), filled);

        // The page of another visit fills the lists for its own patient.
        visits.fillCurrentPatientLists(patient(2L));
        filled.clear();
        assertTrue(click(page, "j_idt200", patients::checkPatientOfPage));
        assertEquals(List.of(shown), filled);
        filled.clear();
        assertTrue(click(page, "j_idt200", patients::checkPatientOfPage));
        assertTrue(filled.isEmpty(), "the lists are filled only when they are of another patient");
    }

    /** Setting the patient again clears the journey, so a partial update of the same patient must not do it. */
    @Test
    void partialUpdateOfTheProfileKeepsThePatientJourney() {
        Patient shown = patient(1L);
        set(PatientController.class, patients, "current", shown);
        openPage(patients::checkPatientOfPage);
        set(PatientEncounterController.class, visits, "patientJourneyTimelinePatientId", 1L);
        phase(PhaseId.RENDER_RESPONSE, patients::checkPatientOfPage);
        assertEquals(1L, get("patientJourneyTimelinePatientId"));

        set(PatientController.class, patients, "current", patient(2L));
        phase(PhaseId.RENDER_RESPONSE, patients::checkPatientOfPage);
        assertNull(get("patientJourneyTimelinePatientId"), "the journey of another patient is cleared");
    }

    @Test
    void patientWithoutIdShowsNoListOfAnotherPatient() {
        List<Object> old = new ArrayList<>(List.of("allergy of another patient"));
        set(PatientEncounterController.class, visits, "patientAllergies", old);
        visits.setCurrent(visit(10L, patient(null)));
        openPage(visits::checkVisitOfPage);
        assertEquals(List.of(), get("patientAllergies"));
    }

    private Object get(String name) {
        try {
            Field field = PatientEncounterController.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(visits);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void visitPageFillsTheListsForItsPatientBeforeAClickAndBeforeAFullRender() {
        Patient shown = patient(1L);
        visits.setCurrent(visit(10L, shown));
        UIViewRoot page = openPage(visits::checkVisitOfPage);
        assertEquals(List.of(shown), filled);

        visits.fillCurrentPatientLists(patient(2L));
        filled.clear();
        assertTrue(click(page, "formImage", visits::checkVisitOfPage));
        assertEquals(List.of(shown), filled);

        visits.fillCurrentPatientLists(patient(2L));
        filled.clear();
        openPage(visits::checkVisitOfPage);
        assertEquals(List.of(shown), filled);
    }

    /** The button opens the patient of the other bean, so each visit page must first give it the patient of the visit. */
    @Test
    void eachProfileButtonOfAVisitPageOpensThePatientOfTheVisit() throws Exception {
        List<Path> pages;
        try (Stream<Path> files = Files.walk(Paths.get("src/main/webapp"))) {
            pages = files.filter(f -> f.toString().endsWith(".xhtml")).collect(Collectors.toList());
        }
        int buttons = 0;
        for (Path file : pages) {
            String page = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            Matcher check = Pattern.compile("beforePhase=\"#\\{(\\w+)\\.checkVisitOf\\w*}\"").matcher(page);
            if (!check.find()) {
                continue;
            }
            String listener = "<f:setPropertyActionListener value=\"#{" + check.group(1)
                    + ".current.patient}\" target=\"#{patientController.current}\" />";
            int at = page.indexOf("patientController.toEmrPatientProfile()");
            while (at >= 0) {
                buttons++;
                int end = page.indexOf("</p:commandButton>", at);
                assertTrue(page.substring(at, end).contains(listener), file.toString());
                at = page.indexOf("patientController.toEmrPatientProfile()", end);
            }
        }
        assertEquals(7, buttons, "2 EMR pages, 3 inward pages and 2 optician pages");
    }

    /** The visit page makes its empty entries when it is drawn. */
    @Test
    void entriesOfOneVisitDoNotGoToTheNext() {
        visits.setCurrent(visit(10L, patient(1L)));
        UIViewRoot page = openPage(visits::checkVisitOfPage);
        visits.getEncounterInvestigation();
        visits.getEncounterProcedure();
        visits.getEncounterPlanOfAction();
        PatientEncounter next = visit(20L, patient(2L));
        visits.setCurrent(next);
        openPage(visits::checkVisitOfPage);
        assertSame(next, visits.getEncounterInvestigation().getEncounter());
        assertSame(next, visits.getEncounterProcedure().getEncounter());
        assertSame(next, visits.getEncounterPlanOfAction().getEncounter());

        visits.setCurrent(visit(10L, patient(1L)));
        openPage(visits::checkVisitOfPage);
        assertFalse(click(page, "formImage", visits::checkVisitOfPage));
    }

    /** A refused click that loads the page draws the open record, so the message names its patient. */
    @Test
    void refusedFullRequestNamesThePatientThatThePageNowShows() {
        visits.setCurrent(visit(10L, patient(1L)));
        UIViewRoot page = openPage(visits::checkVisitOfPage);
        Patient other = patient(2L);
        other.setPerson(new Person());
        other.getPerson().setName("Test Two");
        other.setPhn("T-0002");
        visits.setCurrent(visit(20L, other));
        assertFalse(click(page, "formImage", visits::checkVisitOfPage));
        String text = "Nothing was saved. This page was opened for another visit. "
                + "Open that visit again and enter the values again. This page now shows Test Two, PHN T-0002.";
        assertEquals("[" + text + "]", faces.messages.toString());
        assertEquals(text, faces.getExternalContext().getRequestMap().get("refusedPageMessage"));
    }

    /** The page kept its first record. When that record is open again, a good click removes the error. */
    @Test
    void errorOfARefusedPartialClickGoesAwayToo() {
        set(PatientController.class, patients, "current", patient(1L));
        UIViewRoot page = openPage(patients::checkPatientOfPage);
        set(PatientController.class, patients, "current", patient(2L));
        assertEquals(Arrays.asList("msg", "refusedPageMessage"), idsAfterPartialClick(page));
        faces.requestMap.clear();
        faces.validationFailed = false;
        set(PatientController.class, patients, "current", patient(1L));
        assertEquals(Arrays.asList("x", "refusedPageMessage"), idsAfterPartialClick(page));
        assertEquals(Arrays.asList("x"), idsAfterPartialClick(page));
    }

    private List<String> idsAfterPartialClick(UIViewRoot page) {
        List<String> ids = new ArrayList<>(Arrays.asList("x"));
        faces.partialViewContext = new PartialViewContextWrapper(null) {
            @Override
            public boolean isPartialRequest() {
                return true;
            }

            @Override
            public boolean isRenderAll() {
                return false;
            }

            @Override
            public Collection<String> getRenderIds() {
                return ids;
            }

            @Override
            public void setPartialRequest(boolean isPartialRequest) {
            }
        };
        faces.requestParameters.clear();
        faces.requestParameters.put("javax.faces.source", "j_idt200:btn");
        faces.requestParameters.put("j_idt200:btn", "j_idt200:btn");
        faces.viewRoot = page;
        phase(PhaseId.APPLY_REQUEST_VALUES, patients::checkPatientOfPage);
        phase(PhaseId.RENDER_RESPONSE, patients::checkPatientOfPage);
        faces.partialViewContext = null;
        return ids;
    }

    @Test
    void templateShowsTheRefusalAtTheTopOfThePage() throws Exception {
        String template = read("src/main/webapp/resources/template/template.xhtml");
        int area = template.indexOf("<h:panelGroup id=\"refusedPageMessage\"");
        assertTrue(area > 0 && area < template.indexOf("<ui:insert name=\"content\""));
        assertTrue(template.contains("value=\"#{requestScope.refusedPageMessage}\""));
    }

    @Test
    void refusedClickDoesNotFillTheLists() {
        visits.setCurrent(visit(10L, patient(1L)));
        UIViewRoot page = openPage(visits::checkVisitOfPage);
        visits.setCurrent(visit(20L, patient(2L)));
        filled.clear();
        assertFalse(click(page, "formImage", visits::checkVisitOfPage));
        assertTrue(filled.isEmpty());
    }

    @Test
    void pastVisitPageAndOlderVisitPageAreChecked() {
        PastPatientEncounterController past = new PastPatientEncounterController();
        past.setCurrent(visit(10L, patient(1L)));
        UIViewRoot page = openPage(past::checkVisitOfPage);
        assertTrue(click(page, "formImage", past::checkVisitOfPage));
        past.setCurrent(visit(20L, patient(2L)));
        assertFalse(click(page, "formImage", past::checkVisitOfPage));

        visits.setCurrent(visit(10L, patient(1L)));
        page = openPage(visits::checkVisitOfOldPage);
        visits.setCurrent(visit(20L, patient(2L)));
        assertFalse(click(page, "j_idt50", visits::checkVisitOfOldPage));
    }

    /** Without the line on each page, no other test here has a meaning. */
    @Test
    void pagesCallTheCheck() throws Exception {
        String[][] pages = {
            {"emr/opd_visit", "patientEncounterController.checkVisitOfPage"},
            {"emr/patient_profile", "patientController.checkPatientOfPage"},
            {"emr/opd_visit_view", "pastPatientEncounterController.checkVisitOfPage"},
            {"optician/opd_visit", "patientEncounterController.checkVisitOfPage"},
            {"optician/opd_visit_view", "pastPatientEncounterController.checkVisitOfPage"},
            {"optician/product_catalog", "patientController.checkPatientOfPage"},
            {"optician/patient_profile", "patientController.checkPatientOfPage"},
            {"optician/repair_management", "patientController.checkPatientOfPage"},
            {"clinical/clinical_new_opd_visit", "patientEncounterController.checkVisitOfOldPage"}};
        for (String[] page : pages) {
            String text = read("src/main/webapp/" + page[0] + ".xhtml");
            assertTrue(text.contains("<f:view beforePhase=\"#{" + page[1] + "}\""), page[0]);
        }
        String menu = read("src/main/webapp/resources/ezcomp/menu.xhtml");
        assertEquals(2, menu.split("<h:form", -1).length - 1, "a new form of the menu needs a line in ShownPageCheck");
        assertTrue(menu.contains("<h:form id=\"menuForm\""));
        assertTrue(menu.contains("<h:form id=\"notificationPushForm\""));
    }

    private static String read(String file) throws Exception {
        return new String(Files.readAllBytes(Paths.get(file)), StandardCharsets.UTF_8);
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
