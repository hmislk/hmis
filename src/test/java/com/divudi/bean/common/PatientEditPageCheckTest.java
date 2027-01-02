package com.divudi.bean.common;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.inward.AdmissionController;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.inward.Admission;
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
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.faces.FactoryFinder;
import javax.faces.component.UIViewRoot;
import javax.faces.context.FacesContext;
import javax.faces.context.PartialViewContextWrapper;
import javax.faces.event.PhaseEvent;
import javax.faces.event.PhaseId;
import javax.faces.event.PhaseListener;
import javax.faces.lifecycle.Lifecycle;
import javax.faces.lifecycle.LifecycleFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A page that edits a patient works only for the patient that it shows. */
class PatientEditPageCheckTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final PatientController patients = new PatientController();

    @BeforeEach
    void setUp() {
        faces.install();
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    private static Patient patient(Long id) {
        Patient p = new Patient();
        p.setId(id);
        return p;
    }

    private void select(Patient patient) {
        try {
            Field current = PatientController.class.getDeclaredField("current");
            current.setAccessible(true);
            current.set(patients, patient);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void phase(PhaseId id) {
        faces.setCurrentPhaseId(id);
        patients.checkPatientOfEditPage(new PhaseEvent(faces, id, new NoLifecycle()));
    }

    private UIViewRoot openPage() {
        faces.viewRoot = new UIViewRoot();
        faces.partialViewContext = null;
        phase(PhaseId.RENDER_RESPONSE);
        return faces.viewRoot;
    }

    /** @return true when the values of the page are read and the action runs */
    private boolean click(UIViewRoot page, Partial partial) {
        return submit(page, partial, "j_idt200", "j_idt200");
    }

    private boolean submit(UIViewRoot page, Partial partial, String parameter, String value) {
        faces.renderResponseCalled = false;
        faces.responseCompleteCalled = false;
        faces.redirects.clear();
        faces.requestMap.clear();
        faces.requestParameters.clear();
        faces.requestParameters.put(parameter, value);
        faces.viewRoot = page;
        faces.partialViewContext = partial;
        phase(PhaseId.APPLY_REQUEST_VALUES);
        boolean goesOn = !faces.renderResponseCalled && !faces.responseCompleteCalled;
        if (!faces.responseCompleteCalled) {
            phase(PhaseId.RENDER_RESPONSE);
        }
        return goesOn;
    }

    private void assertRefused(UIViewRoot page, String text) {
        for (int i = 0; i < 2; i++) {
            Partial partial = new Partial("j_idt200", "growl");
            assertFalse(click(page, partial), "partial click " + i);
            assertEquals(Arrays.asList("refusedPageMessage"), partial.renderIds);
            assertTrue(faces.requestMap.get("refusedPageMessage").toString().startsWith(text));
            assertTrue(faces.redirects.isEmpty());
        }
        assertFalse(click(page, null));
        assertEquals(1, faces.redirects.size());
        String[] address = faces.redirects.get(0).split("\\?refused=");
        assertEquals("/app/faces/opd/patient_search.xhtml", address[0]);
        assertTrue(faces.responseCompleteCalled, "goes to the search page");
        faces.requestParameters.clear();
        assertNull(patients.getRefusedPageText());
        faces.requestParameters.put("refused", address[1]);
        assertTrue(patients.getRefusedPageText().startsWith(text));
        faces.requestParameters.put("refused", "x");
        assertNull(patients.getRefusedPageText());
    }

    @Test
    void refusesAClickWhenTheOpenPatientChanged() {
        select(patient(1L));
        UIViewRoot page = openPage();
        select(patient(2L));
        assertRefused(page, "Nothing was saved. This page was opened for another patient.");
    }

    @Test
    void refusesAnOldNewPatientPage() {
        patients.navigateToAddNewPatientForOpd();
        UIViewRoot page = openPage();
        select(patient(3L));
        assertRefused(page, "The new patient was NOT saved.");
    }

    @Test
    void acceptsTheLastNewPatientPage() {
        patients.navigateToAddNewPatientForOpd();
        UIViewRoot first = openPage();
        patients.navigateToAddNewPatientForOpd();
        UIViewRoot second = openPage();
        assertRefused(first, "The new patient was NOT saved.");
        assertTrue(click(second, null));
    }

    @Test
    void refusesTheNewPatientPageOfASavedPatient() {
        patients.navigateToAddNewPatientForOpd();
        UIViewRoot page = openPage();
        assertTrue(click(page, new Partial("x")));
        patients.getCurrent().setId(5L);
        assertRefused(page, "Nothing was changed. The new patient of this page is already saved.");
    }

    @Test
    void sameRecordWorks() {
        select(patient(1L));
        UIViewRoot page = openPage();
        assertTrue(click(page, new Partial("x")));
        assertTrue(click(page, new Partial("x")));
        select(patient(1L));
        assertTrue(click(page, null), "the same patient, read again");

        patients.navigateToAddNewPatientForOpd();
        page = openPage();
        assertTrue(click(page, new Partial("x")));
        assertTrue(click(page, null));
        assertTrue(faces.requestMap.isEmpty());
        assertTrue(faces.redirects.isEmpty());
    }

    @Test
    void menuAlwaysWorks() {
        select(patient(1L));
        UIViewRoot page = openPage();
        select(patient(2L));
        assertFalse(submit(page, null, "formOfmenuForm", "formOfmenuForm"));
        assertTrue(submit(page, new Partial("x"), "javax.faces.source", "j_idt146:notificationPushForm:j_idt150"));
        assertTrue(submit(page, null, "j_idt146:menuForm", "j_idt146:menuForm"));
    }

    /** The complete first phase of JSF: a refused click does not read the values of the page. */
    @Test
    void refusedClickDoesNotReadTheValues() {
        FactoryFinder.setFactory(FactoryFinder.LIFECYCLE_FACTORY, OneLifecycle.class.getName());
        select(patient(1L));
        List<String> read = new ArrayList<>();
        UIViewRoot page = new UIViewRoot() {
            @Override
            public void decode(FacesContext context) {
                read.add("read");
            }
        };
        faces.viewRoot = page;
        phase(PhaseId.RENDER_RESPONSE);
        page.addPhaseListener(new PhaseListener() {
            @Override
            public void beforePhase(PhaseEvent event) {
                patients.checkPatientOfEditPage(event);
            }

            @Override
            public void afterPhase(PhaseEvent event) {
            }

            @Override
            public PhaseId getPhaseId() {
                return PhaseId.APPLY_REQUEST_VALUES;
            }
        });
        for (Partial partial : new Partial[]{new Partial(false, "x"), new Partial(true, "x")}) {
            select(patient(2L));
            decode(page, partial);
            assertTrue(read.isEmpty(), "refused");
            select(patient(1L));
            decode(page, partial);
            assertEquals(Arrays.asList("read"), read);
            read.clear();
        }
    }

    private void decode(UIViewRoot page, Partial partial) {
        faces.renderResponseCalled = false;
        faces.responseCompleteCalled = false;
        faces.requestParameters.clear();
        faces.requestParameters.put("j_idt200", "j_idt200");
        faces.partialViewContext = partial;
        faces.setCurrentPhaseId(PhaseId.APPLY_REQUEST_VALUES);
        page.processDecodes(faces);
    }

    public static class OneLifecycle extends LifecycleFactory {

        @Override
        public void addLifecycle(String lifecycleId, Lifecycle lifecycle) {
        }

        @Override
        public Lifecycle getLifecycle(String lifecycleId) {
            return new NoLifecycle();
        }

        @Override
        public Iterator<String> getLifecycleIds() {
            return Arrays.asList(DEFAULT_LIFECYCLE).iterator();
        }
    }

    @Test
    void addNewPatientOpensAnEmptyPage() throws Exception {
        String home = read(Paths.get("src/main/webapp/home.xhtml"));
        int icon = home.indexOf("id=\"Patient_Add_New\"");
        String link = home.substring(icon, home.indexOf("</p:commandLink>", icon));
        assertTrue(link.contains("action=\"#{patientController.navigateToAddNewPatientForOpd()}\""));
        select(patient(1L));
        patients.navigateToAddNewPatientForOpd();
        assertNotNull(patients.getCurrent());
        assertNull(patients.getCurrent().getId());
    }

    @Test
    void newPatientHasNoInsuranceBeforeTheSave() throws Exception {
        PatientInsuranceController insurance = new PatientInsuranceController();
        Field field = PatientController.class.getDeclaredField("patientInsuranceController");
        field.setAccessible(true);
        field.set(patients, insurance);
        Field shown = PatientInsuranceController.class.getDeclaredField("patient");
        shown.setAccessible(true);
        shown.set(insurance, patient(1L));
        patients.toAddNewPatient();
        assertSame(patients.getCurrent(), shown.get(insurance));
        insurance.addInsurance();
        assertTrue(faces.messages.toString().contains("Save the patient first."), faces.messages.toString());
    }

    /** The Inpatient Dashboard button works only for the admission of the patient of the page. */
    @Test
    void inpatientDashboardIsOfThePatientOfThePage() throws Exception {
        List<Patient> saved = new ArrayList<>();
        PatientController controller = new PatientController() {
            @Override
            public boolean saveSelected(Patient p) {
                saved.add(p);
                return true;
            }
        };
        Admission admission = new Admission();
        admission.setId(10L);
        admission.setPatient(patient(1L));
        controller.admissionController = new AdmissionController() {
            @Override
            public Admission getCurrent() {
                return admission;
            }

            @Override
            public String navigateToAdmissionProfilePage() {
                return "admission";
            }
        };
        Field current = PatientController.class.getDeclaredField("current");
        current.setAccessible(true);

        for (Patient other : new Patient[]{patient(2L), new Patient()}) {
            current.set(controller, other);
            faces.messages.clear();
            assertFalse(controller.isAdmissionOfCurrentPatient());
            assertNull(controller.checkBeforeSaveAndGoToAdmission());
            assertNull(controller.saveAndNavigateToAdmissionProfile());
            assertTrue(saved.isEmpty(), "nothing is saved");
            assertTrue(faces.messages.toString().contains("Nothing was saved."), faces.messages.toString());
        }

        Patient same = patient(1L);
        current.set(controller, same);
        assertTrue(controller.isAdmissionOfCurrentPatient());
        assertEquals("admission", controller.checkBeforeSaveAndGoToAdmission());
        assertEquals(Arrays.asList(same), saved);

        admission.setId(null);
        assertFalse(controller.isAdmissionOfCurrentPatient(), "an admission that is not saved");

        for (String page : new String[]{"opd/patient.xhtml", "opd/patient_edit.xhtml"}) {
            String text = read(Paths.get("src/main/webapp", page));
            int button = text.indexOf("\"Inpatient Dashboard\"");
            assertTrue(text.substring(text.lastIndexOf("<p:commandButton", button), text.indexOf(">", button))
                    .contains("rendered=\"#{patientController.admissionOfCurrentPatient}\""), page);
        }
    }

    /** Each form of these pages sets autocomplete off. */
    @Test
    void formsSetAutocompleteOff() throws Exception {
        List<String> without = new ArrayList<>();
        int forms = 0;
        List<Path> files;
        try (Stream<Path> walk = Files.walk(Paths.get("src/main/webapp"))) {
            files = walk.filter(f -> f.toString().endsWith(".xhtml")).collect(Collectors.toList());
        }
        for (Path file : files) {
            String page = read(file);
            if (!page.contains("#{patientController.checkPatientOfEditPage}")
                    && !page.contains("#{patientController.checkPatientOfEmrEditPage}")
                    && !file.endsWith("ezcomp/emr/edit_patient.xhtml")) {
                continue;
            }
            for (String form : page.split("<h:form", -1)) {
                if (form.startsWith(" ") && form.substring(0, form.indexOf('>')).contains(":autocomplete=\"off\"")) {
                    forms++;
                } else if (!form.startsWith("<")) {
                    without.add(file.toString());
                }
            }
        }
        assertEquals(new ArrayList<>(), without);
        assertTrue(forms > 30, "forms " + forms);
    }

    /** Every page that changes the open patient of the patient controller has the check. */
    @Test
    void editPagesCallTheCheck() throws Exception {
        List<String> without = new ArrayList<>();
        int pages = 0;
        List<Path> files;
        try (Stream<Path> walk = Files.walk(Paths.get("src/main/webapp"))) {
            files = walk.filter(f -> f.toString().endsWith(".xhtml") && !f.toString().contains("resources")).collect(Collectors.toList());
        }
        for (Path file : files) {
            String page = read(file);
            if (!page.contains("<emr:edit_patient ")
                    && !page.contains("patientController.checkBeforeSavePatient()")
                    && !page.contains("patientController.saveAndNavigateToProfile()")
                    && !page.contains("patientController.saveAndNavigateToOpdPatientProfile()")
                    && !page.contains("patientController.saveSelected()")
                    && !page.contains("patientController.deletePatient()")
                    && !page.contains("patientController.uploadPhoto}")) {
                continue;
            }
            pages++;
            if (!page.contains("<f:view beforePhase=\"#{patientController.checkPatientOfEditPage}\"")
                    && !page.contains("<f:view beforePhase=\"#{patientController.checkPatientOfEmrEditPage}\"")) {
                without.add(Paths.get("src/main/webapp").relativize(file).toString().replace('\\', '/'));
            }
        }
        assertEquals(13, pages);
        // These two pages have no check of their own.
        without.sort(null);
        assertEquals(Arrays.asList("edit_patient.xhtml", "membership/patient.xhtml"), without);
    }

    @Test
    void templateShowsTheErrorAndNamesOfTheMenuFormsAreRight() throws Exception {
        String template = read(Paths.get("src/main/webapp/resources/template/template.xhtml"));
        int area = template.indexOf("<h:panelGroup id=\"refusedPageMessage\"");
        assertTrue(area > 0 && area < template.indexOf("<ui:insert name=\"content\""));
        String menu = read(Paths.get("src/main/webapp/resources/ezcomp/menu.xhtml"));
        assertEquals(2, menu.split("<h:form", -1).length - 1, "a new form of the menu needs a line in ShownPageCheck");
        assertTrue(menu.contains("<h:form id=\"menuForm\""));
        assertTrue(menu.contains("<h:form id=\"notificationPushForm\""));
    }

    private static String read(Path file) throws Exception {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }

    private static class Partial extends PartialViewContextWrapper {

        private final List<String> renderIds;

        private final boolean partial;

        Partial(String... renderIds) {
            this(true, renderIds);
        }

        Partial(boolean partial, String... renderIds) {
            super(null);
            this.partial = partial;
            this.renderIds = new ArrayList<>(Arrays.asList(renderIds));
        }

        @Override
        public boolean isPartialRequest() {
            return partial;
        }

        @Override
        public boolean isExecuteAll() {
            return true;
        }

        @Override
        public boolean isRenderAll() {
            return false;
        }

        @Override
        public Collection<String> getRenderIds() {
            return renderIds;
        }

        @Override
        public void setPartialRequest(boolean isPartialRequest) {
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
