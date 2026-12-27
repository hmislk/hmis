package com.divudi.bean.clinical;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.entity.PatientEncounter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import javax.faces.application.FacesMessage;
import javax.faces.component.UIViewRoot;
import javax.faces.context.PartialViewContextWrapper;
import javax.faces.event.PhaseEvent;
import javax.faces.event.PhaseId;
import javax.faces.lifecycle.Lifecycle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Issue #27405: a click on a visit page belongs to the visit of that page.
 */
class PatientEncounterControllerPageCheckTest {

    private static final String REFUSAL = "[Nothing was saved. This page was opened for another visit. "
            + "Open that visit again and enter the values again.]";

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final PatientEncounterController c = new PatientEncounterController();

    @BeforeEach
    void setUp() {
        faces.install();
        c.setCurrent(visit(1L));
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    private static PatientEncounter visit(Long id) {
        PatientEncounter e = new PatientEncounter();
        e.setId(id);
        return e;
    }

    private static Lifecycle lifecycle() {
        return new Lifecycle() {
            @Override
            public void addPhaseListener(javax.faces.event.PhaseListener listener) {
            }

            @Override
            public void execute(javax.faces.context.FacesContext context) {
            }

            @Override
            public javax.faces.event.PhaseListener[] getPhaseListeners() {
                return new javax.faces.event.PhaseListener[0];
            }

            @Override
            public void removePhaseListener(javax.faces.event.PhaseListener listener) {
            }

            @Override
            public void render(javax.faces.context.FacesContext context) {
            }
        };
    }

    private void phase(PhaseId id) {
        faces.setCurrentPhaseId(id);
        c.checkVisitOfPage(new PhaseEvent(faces, id, lifecycle()));
    }

    private UIViewRoot openPage() {
        faces.viewRoot = new UIViewRoot();
        faces.partialViewContext = null;
        phase(PhaseId.RENDER_RESPONSE);
        return faces.viewRoot;
    }

    /** A click in the form of the visit page. Returns true when the request goes on. */
    private boolean click(UIViewRoot page, Partial partial) {
        faces.requestParameters.clear();
        faces.requestParameters.put("formImage", "formImage");
        return submit(page, partial);
    }

    private boolean submit(UIViewRoot page, Partial partial) {
        faces.messages.clear();
        faces.renderResponseCalled = false;
        faces.validationFailed = false;
        faces.viewRoot = page;
        faces.partialViewContext = partial;
        phase(PhaseId.APPLY_REQUEST_VALUES);
        return !faces.renderResponseCalled;
    }

    private void assertRefused(boolean goesOn) {
        assertFalse(goesOn);
        assertEquals(REFUSAL, faces.messages.toString());
        assertTrue(faces.validationFailed);
    }

    @Test
    void fullRequestOfAnOldPageStopsBeforeTheValuesAreRead() {
        UIViewRoot oldPage = openPage();
        c.setCurrent(visit(2L));
        UIViewRoot newPage = openPage();
        assertRefused(click(oldPage, null));
        assertTrue(click(newPage, null));
        assertEquals("[]", faces.messages.toString());
    }

    @Test
    void afterAFullRequestTheOldPageShowsTheOpenVisitAndWorks() {
        UIViewRoot page = openPage();
        c.setCurrent(visit(2L));
        assertRefused(click(page, null));
        phase(PhaseId.RENDER_RESPONSE);
        assertTrue(click(page, null));
    }

    @Test
    void partialRequestOfAnOldPageDrawsOnlyTheMessageAndIsRefusedAgain() {
        UIViewRoot page = openPage();
        c.setCurrent(visit(2L));
        for (int i = 0; i < 2; i++) {
            Partial partial = new Partial("formImage:tblView:panel", "formImage:tblView");
            assertRefused(click(page, partial));
            assertEquals(Arrays.asList("formImage:msg", "refusedPageMessage"), partial.renderIds);
            phase(PhaseId.RENDER_RESPONSE);
        }
    }

    /** The page was loaded again with the open visit. The error stays until a button click passes. */
    @Test
    void firstGoodButtonClickRemovesTheErrorOfTheRefusedClick() {
        UIViewRoot page = openPage();
        c.setCurrent(visit(2L));
        assertRefused(click(page, null));
        phase(PhaseId.RENDER_RESPONSE);
        faces.requestMap.clear();
        faces.validationFailed = false;
        String button = "formImage:tblView:btn";

        assertEquals(Arrays.asList("x"), idsAfterClick(page, button, "javax.faces.behavior.event"));
        assertEquals(Arrays.asList("x"), idsAfterClick(page, button, button, button + "_query"));
        assertEquals(Arrays.asList("x"), idsAfterClick(page, button, button, button + "_pagination"));
        String bell = "j_idt146:notificationPushForm:j_idt150";
        assertEquals(Arrays.asList("x"), idsAfterClick(page, bell, bell, "j_idt146:notificationPushForm"));
        faces.maximumSeverity = FacesMessage.SEVERITY_ERROR;
        assertEquals(Arrays.asList("x"), idsAfterClick(page, button, button));
        faces.maximumSeverity = FacesMessage.SEVERITY_INFO;
        assertEquals(Arrays.asList("x", "refusedPageMessage"), idsAfterClick(page, button, button));
        assertEquals(Arrays.asList("x"), idsAfterClick(page, button, button));
    }

    private List<String> idsAfterClick(UIViewRoot page, String source, String... parameters) {
        Partial partial = new Partial("x");
        faces.requestParameters.clear();
        faces.requestParameters.put("javax.faces.source", source);
        for (String parameter : parameters) {
            faces.requestParameters.put(parameter, parameter);
        }
        assertTrue(submit(page, partial));
        phase(PhaseId.RENDER_RESPONSE);
        return partial.renderIds;
    }

    @Test
    void partialRequestThatNamesOnlyItsSourceIsCheckedToo() {
        UIViewRoot page = openPage();
        c.setCurrent(visit(2L));
        faces.requestParameters.put("javax.faces.source", "formImage:tblView:btn");
        assertRefused(submit(page, new Partial()));
    }

    @Test
    void menuWorksOnAnOldPage() {
        UIViewRoot page = openPage();
        c.setCurrent(visit(2L));
        faces.requestParameters.put("j_idt146:menuForm", "j_idt146:menuForm");
        assertTrue(submit(page, null));
        assertEquals("[]", faces.messages.toString());
        faces.requestParameters.clear();
        faces.requestParameters.put("javax.faces.source", "j_idt146:notificationPushForm:j_idt150");
        assertTrue(submit(page, new Partial()));
        assertEquals("[]", faces.messages.toString());
    }

    @Test
    void pageOfTheOpenVisitKeepsItsUpdates() {
        UIViewRoot page = openPage();
        c.setCurrent(visit(1L));
        Partial partial = new Partial("formImage:tblView");
        assertTrue(click(page, partial));
        assertEquals(Arrays.asList("formImage:tblView"), partial.renderIds);
    }

    @Test
    void pageOfANewVisitWorksAfterTheSaveAndNotForAnotherVisit() {
        PatientEncounter newVisit = visit(null);
        c.setCurrent(newVisit);
        UIViewRoot page = openPage();
        assertTrue(click(page, null));
        newVisit.setId(3L);
        assertTrue(click(page, null));
        c.setCurrent(visit(2L));
        assertRefused(click(page, null));
    }

    @Test
    void pageWithNoOpenVisitIsRefusedAfterAVisitIsOpened() {
        c.setCurrent(null);
        UIViewRoot page = openPage();
        c.setCurrent(visit(2L));
        assertRefused(click(page, null));
    }

    @Test
    void pageWithNoVisitIsRefused() {
        assertRefused(click(new UIViewRoot(), null));
    }

    @Test
    void visitPageTakesThePatientOnlyFromTheOpenVisit() throws Exception {
        // The Patient Profile button gives the patient of the visit to the other bean. The page reads nothing from it.
        String profileButton = "value=\"#{patientEncounterController.current.patient}\" target=\"#{patientController.current}\"";
        assertTrue(visitPage().contains(profileButton));
        assertFalse(visitPage().replace(profileButton, "").contains("patientController.current"));
    }

    private static String visitPage() throws Exception {
        return new String(Files.readAllBytes(Paths.get("src/main/webapp/emr/opd_visit.xhtml")), StandardCharsets.UTF_8);
    }

    /** Without this line on the page, no other test here has a meaning. */
    @Test
    void visitPageCallsTheCheckAndHasTheFormAndTheMessageArea() throws Exception {
        String page = visitPage();
        assertTrue(page.contains("<f:view beforePhase=\"#{patientEncounterController.checkVisitOfPage}\""));
        assertTrue(page.contains("<h:form id=\"formImage\""));
        assertTrue(page.contains("<p:growl id=\"msg\""));
        assertEquals(1, page.split("<h:form", -1).length - 1, "a second form is not checked");
    }

    private static class Partial extends PartialViewContextWrapper {

        private final List<String> renderIds;

        Partial(String... renderIds) {
            super(null);
            this.renderIds = new ArrayList<>(Arrays.asList(renderIds));
        }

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
            return renderIds;
        }

        @Override
        public void setPartialRequest(boolean isPartialRequest) {
        }
    }
}
