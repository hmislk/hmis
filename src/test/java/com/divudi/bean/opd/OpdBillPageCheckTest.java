package com.divudi.bean.opd;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.OpdPreBillController;
import com.divudi.bean.common.PatientController;
import com.divudi.core.entity.Patient;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A billing page checks its patient, and follows the patient that the user selects on it. */
class OpdBillPageCheckTest {

    private static final String SAVED_PAGE = "Nothing was saved. Search for the patient and start the bill again.";
    private static final String NEW_PAGE = "The new patient was NOT saved and no bill was made.";

    private final RecordingFacesContext faces = new RecordingFacesContext();

    @BeforeEach
    void setUp() {
        faces.install();
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    /** A billing controller. */
    private static final class Billing {

        private final Object controller;
        private final Consumer<PhaseEvent> check;

        private Billing(Object controller, Consumer<PhaseEvent> check) {
            this.controller = controller;
            this.check = check;
        }

        /** The field itself. */
        private Patient open() {
            try {
                Field field = controller.getClass().getDeclaredField("patient");
                field.setAccessible(true);
                return (Patient) field.get(controller);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        private void select(Patient patient) {
            try {
                Field field = controller.getClass().getDeclaredField("patient");
                field.setAccessible(true);
                field.set(controller, patient);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private static List<Billing> billings() {
        OpdBillController bill = new OpdBillController();
        OpdPreBillController preBill = new OpdPreBillController();
        return Arrays.asList(new Billing(bill, bill::checkPatientOfBillPage),
                new Billing(preBill, preBill::checkPatientOfBillPage));
    }

    private static Patient patient(Long id) {
        Patient p = new Patient();
        p.setId(id);
        return p;
    }

    private void phase(Billing billing, PhaseId id) {
        faces.setCurrentPhaseId(id);
        billing.check.accept(new PhaseEvent(faces, id, new NoLifecycle()));
    }

    private void newRequest(UIViewRoot page, Partial partial, String parameter) {
        faces.renderResponseCalled = false;
        faces.responseCompleteCalled = false;
        faces.redirects.clear();
        faces.requestMap.clear();
        faces.requestParameters.clear();
        faces.requestParameters.put(parameter, parameter);
        faces.viewRoot = page;
        faces.partialViewContext = partial;
    }

    private UIViewRoot openPage(Billing billing) {
        UIViewRoot page = new UIViewRoot();
        newRequest(page, null, "none");
        phase(billing, PhaseId.RENDER_RESPONSE);
        return page;
    }

    /** @return true when the values of the page are read and the action runs */
    private boolean click(Billing billing, UIViewRoot page, Partial partial, Runnable action) {
        return submit(billing, page, partial, "j_idt200", action);
    }

    private boolean click(Billing billing, UIViewRoot page, Partial partial) {
        return click(billing, page, partial, () -> {
        });
    }

    private boolean submit(Billing billing, UIViewRoot page, Partial partial, String parameter, Runnable action) {
        newRequest(page, partial, parameter);
        phase(billing, PhaseId.APPLY_REQUEST_VALUES);
        boolean goesOn = !faces.renderResponseCalled && !faces.responseCompleteCalled;
        if (goesOn) {
            action.run();
        }
        if (!faces.responseCompleteCalled) {
            phase(billing, PhaseId.RENDER_RESPONSE);
        }
        return goesOn;
    }

    private void assertRefused(Billing billing, UIViewRoot page, String text) {
        Patient open = billing.open();
        for (int i = 0; i < 2; i++) {
            Partial partial = new Partial("j_idt200", "msg");
            assertFalse(click(billing, page, partial), "partial click " + i);
            assertEquals(Arrays.asList("refusedPageMessage"), partial.renderIds);
            assertTrue(faces.requestMap.get("refusedPageMessage").toString().startsWith(text));
            assertTrue(faces.redirects.isEmpty());
        }
        assertFalse(click(billing, page, null));
        assertEquals(1, faces.redirects.size());
        assertTrue(faces.responseCompleteCalled, "goes to the search page");
        String[] address = faces.redirects.get(0).split("\\?refused=");
        assertEquals("/app/faces/opd/patient_search.xhtml", address[0]);
        faces.requestParameters.clear();
        faces.requestParameters.put("refused", address[1]);
        assertTrue(new PatientController().getRefusedPageText().startsWith(text), "the search page shows the text");
        assertTrue(open == billing.open(), "the patient of the bean is unchanged");
    }

    @Test
    void billPageChecksItsPatient() {
        for (Billing billing : billings()) {
            billing.select(patient(1L));
            UIViewRoot page = openPage(billing);
            billing.select(patient(2L));
            assertRefused(billing, page, SAVED_PAGE);
        }
    }

    @Test
    void refusalOnEmptyPatient() {
        for (Billing billing : billings()) {
            billing.select(patient(1L));
            UIViewRoot page = openPage(billing);
            billing.select(null);
            assertRefused(billing, page, SAVED_PAGE);
            assertNull(billing.open());
        }
    }

    @Test
    void acceptsItsPatient() {
        for (Billing billing : billings()) {
            billing.select(patient(1L));
            UIViewRoot page = openPage(billing);
            assertTrue(click(billing, page, new Partial("x")));
            assertTrue(click(billing, page, new Partial("x")));
            billing.select(patient(1L));
            assertTrue(click(billing, page, null), "the patient read again");
            assertTrue(faces.redirects.isEmpty());
        }
    }

    @Test
    void thePageTakesThePatientThatIsSelectedOnIt() {
        for (Billing billing : billings()) {
            billing.select(patient(1L));
            UIViewRoot page = openPage(billing);
            assertTrue(click(billing, page, new Partial("x"), () -> billing.select(patient(2L))), "quick search");
            assertTrue(click(billing, page, new Partial("x"), () -> billing.select(new Patient())), "Add New Patient");
            assertTrue(click(billing, page, new Partial("x"), () -> billing.select(patient(3L))), "selection");
            assertTrue(click(billing, page, null, () -> billing.select(null)), "New Bill");
            assertNotNull(billing.open(), "the page has a patient");
            assertTrue(click(billing, page, new Partial("x")));
            billing.select(patient(3L));
            assertRefused(billing, page, NEW_PAGE);
        }
    }

    @Test
    void firstRenderWithoutAPatient() {
        for (Billing billing : billings()) {
            UIViewRoot page = openPage(billing);
            assertNotNull(billing.open());
            assertTrue(click(billing, page, new Partial("x")));
            assertTrue(click(billing, page, null));
            billing.select(new Patient());
            assertRefused(billing, page, NEW_PAGE);
        }
    }

    @Test
    void newPatientThatIsSavedOnThePage() {
        for (Billing billing : billings()) {
            UIViewRoot page = openPage(billing);
            assertTrue(click(billing, page, new Partial("x"), () -> billing.open().setId(5L)), "the tick button");
            assertTrue(click(billing, page, new Partial("x")));
            billing.select(patient(6L));
            assertRefused(billing, page, SAVED_PAGE);
        }
    }

    /** Settle saves the new patient. A click on the same page passes. */
    @Test
    void settleOfANewPatient() {
        for (Billing billing : billings()) {
            UIViewRoot page = openPage(billing);
            billing.open().setId(5L);
            assertTrue(click(billing, page, null));
        }
    }

    @Test
    void menuWorksOnTheBillPage() {
        for (Billing billing : billings()) {
            billing.select(patient(1L));
            UIViewRoot page = openPage(billing);
            billing.select(patient(2L));
            assertTrue(submit(billing, page, new Partial("x"), "j_idt146:menuForm", () -> {
            }));
            assertTrue(submit(billing, page, new Partial("x"), "j_idt146:notificationPushForm", () -> {
            }));
            assertRefused(billing, page, SAVED_PAGE);
        }
    }

    @Test
    void refusedRequestForTheWholePage() {
        for (Billing billing : billings()) {
            billing.select(patient(1L));
            UIViewRoot page = openPage(billing);
            billing.select(patient(2L));
            Partial all = new Partial("x");
            all.renderAll = true;
            assertFalse(click(billing, page, all));
            assertRefused(billing, page, SAVED_PAGE);
        }
    }

    @Test
    void eachBillingPageHasTheCheck() throws Exception {
        String[][] pages = {
            {"opd_bill.xhtml", "opdBillController"},
            {"opd_bill_ac.xhtml", "opdBillController"},
            {"opd_pre_bill.xhtml", "opdPreBillController"}};
        for (String[] page : pages) {
            String text = new String(Files.readAllBytes(Paths.get("src/main/webapp/opd", page[0])), StandardCharsets.UTF_8);
            assertTrue(text.contains("<f:view beforePhase=\"#{" + page[1] + ".checkPatientOfBillPage}\""), page[0]);
            assertFalse(text.contains("@all"), page[0]);
            int forms = text.split("<h:form", -1).length - 1;
            assertTrue(forms > 0, page[0]);
            assertEquals(forms, text.split("<h:form pt:autocomplete=\"off\"", -1).length - 1, page[0]);
        }
    }

    /** The button is disabled while a partial request runs. */
    @Test
    void newBillButtonsSendAPartialRequest() throws Exception {
        int buttons = 0;
        for (String page : new String[]{"opd_bill.xhtml", "opd_bill_ac.xhtml", "opd_pre_bill.xhtml"}) {
            String text = new String(Files.readAllBytes(Paths.get("src/main/webapp/opd", page)), StandardCharsets.UTF_8);
            for (String part : text.split("<p:commandButton", -1)) {
                String tag = part.split("</p:commandButton>|/>", 2)[0];
                if (tag.contains("value=\"New OPD Bill\"") || tag.contains("value=\"New Bill\"")) {
                    buttons++;
                    assertFalse(tag.contains("ajax=\"false\""), page);
                    assertTrue(tag.contains("process=\""), page);
                }
            }
        }
        assertEquals(4, buttons);
    }

    private static class Partial extends PartialViewContextWrapper {

        private final List<String> renderIds;
        private boolean renderAll;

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
            return renderAll;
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
