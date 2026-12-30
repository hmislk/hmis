package com.divudi.bean.common;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.entity.Bill;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

/** A deposit page checks its patient. The page that cancels a deposit checks its bill. */
class PatientDepositPageCheckTest {

    private static final String SAVED_PAGE = "Nothing was saved. Search for the patient and start the deposit again.";
    private static final String NEW_PAGE = "The new patient was NOT saved and no deposit was made.";
    private static final String CANCEL_PAGE = "Nothing was cancelled. Search for the deposit bill and open it again.";

    private final RecordingFacesContext faces = new RecordingFacesContext();

    @BeforeEach
    void setUp() {
        faces.install();
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    private static Object get(Object bean, String name) {
        try {
            Field field = bean.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(bean);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void set(Object bean, String name, Object value) {
        try {
            Field field = bean.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(bean, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A controller of deposit pages, and the field that holds its patient. */
    private static final class Deposit {

        private final Object controller;
        private final String name;
        private final Consumer<PhaseEvent> check;

        private Deposit(Object controller, String name, Consumer<PhaseEvent> check) {
            this.controller = controller;
            this.name = name;
            this.check = check;
        }

        private Patient open() {
            return (Patient) get(controller, name);
        }

        private void select(Patient patient) {
            set(controller, name, patient);
        }
    }

    private static List<Deposit> deposits() {
        PatientDepositController deposit = new PatientDepositController();
        PatientController patients = new PatientController();
        return Arrays.asList(new Deposit(deposit, "patient", deposit::checkPatientOfDepositPage),
                new Deposit(patients, "current", patients::checkPatientOfDepositPage));
    }

    private static Patient patient(Long id) {
        Patient p = new Patient();
        p.setId(id);
        return p;
    }

    private static Bill bill(Long id) {
        Bill b = new Bill();
        b.setId(id);
        return b;
    }

    private void phase(Consumer<PhaseEvent> check, PhaseId id) {
        faces.setCurrentPhaseId(id);
        check.accept(new PhaseEvent(faces, id, new NoLifecycle()));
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

    private UIViewRoot openPage(Consumer<PhaseEvent> check) {
        UIViewRoot page = new UIViewRoot();
        newRequest(page, null, "none");
        phase(check, PhaseId.RENDER_RESPONSE);
        return page;
    }

    /** @return true when the values of the page are read and the action runs */
    private boolean submit(Consumer<PhaseEvent> check, UIViewRoot page, Partial partial, String parameter,
            Runnable action) {
        newRequest(page, partial, parameter);
        phase(check, PhaseId.APPLY_REQUEST_VALUES);
        boolean goesOn = !faces.renderResponseCalled && !faces.responseCompleteCalled;
        if (goesOn) {
            action.run();
        }
        if (!faces.responseCompleteCalled) {
            phase(check, PhaseId.RENDER_RESPONSE);
        }
        return goesOn;
    }

    private boolean click(Consumer<PhaseEvent> check, UIViewRoot page, Partial partial, Runnable action) {
        return submit(check, page, partial, "j_idt200", action);
    }

    private boolean click(Consumer<PhaseEvent> check, UIViewRoot page, Partial partial) {
        return click(check, page, partial, () -> {
        });
    }

    private void assertRefused(Consumer<PhaseEvent> check, UIViewRoot page, String text, String nextPage) {
        for (int i = 0; i < 2; i++) {
            Partial partial = new Partial("j_idt200", "msg");
            assertFalse(click(check, page, partial), "partial click " + i);
            assertEquals(Arrays.asList("refusedPageMessage"), partial.renderIds);
            assertTrue(faces.requestMap.get("refusedPageMessage").toString().startsWith(text));
            assertTrue(faces.redirects.isEmpty());
        }
        assertFalse(click(check, page, null));
        assertEquals(1, faces.redirects.size());
        String[] address = faces.redirects.get(0).split("\\?refused=");
        assertEquals("/app/faces" + nextPage, address[0]);
        faces.requestParameters.clear();
        faces.requestParameters.put("refused", address[1]);
        assertTrue(new PatientController().getRefusedPageText().startsWith(text), "the next page shows the text");
    }

    private void assertRefused(Deposit deposit, UIViewRoot page, String text) {
        Patient open = deposit.open();
        assertRefused(deposit.check, page, text, "/opd/patient_search.xhtml");
        assertTrue(open == deposit.open(), "the bean keeps its patient");
    }

    @Test
    void depositPageChecksItsPatient() {
        for (Deposit deposit : deposits()) {
            deposit.select(patient(1L));
            UIViewRoot page = openPage(deposit.check);
            deposit.select(patient(2L));
            assertRefused(deposit, page, SAVED_PAGE);
        }
    }

    @Test
    void refusalOnEmptyPatient() {
        for (Deposit deposit : deposits()) {
            deposit.select(patient(1L));
            UIViewRoot page = openPage(deposit.check);
            deposit.select(null);
            assertRefused(deposit, page, SAVED_PAGE);
            assertNull(deposit.open());
        }
    }

    @Test
    void acceptsItsPatient() {
        for (Deposit deposit : deposits()) {
            deposit.select(patient(1L));
            UIViewRoot page = openPage(deposit.check);
            assertTrue(click(deposit.check, page, new Partial("x")));
            assertTrue(click(deposit.check, page, null), "Settle");
            assertTrue(click(deposit.check, page, null), "print view");
            deposit.select(patient(1L));
            assertTrue(click(deposit.check, page, null), "the patient read again");
        }
    }

    @Test
    void thePageTakesThePatientThatIsSelectedOnIt() {
        for (Deposit deposit : deposits()) {
            UIViewRoot page = openPage(deposit.check);
            assertNotNull(deposit.open(), "the page has a patient");
            assertTrue(click(deposit.check, page, new Partial("x"), () -> deposit.select(patient(2L))), "quick search");
            assertTrue(click(deposit.check, page, null, () -> deposit.select(null)), "list of patients");
            assertTrue(click(deposit.check, page, new Partial("x"), () -> deposit.select(patient(3L))), "selection");
            assertTrue(click(deposit.check, page, null));
            deposit.select(patient(2L));
            assertRefused(deposit, page, SAVED_PAGE);
        }
    }

    @Test
    void newPatientWithAndWithoutTheTick() {
        for (Deposit deposit : deposits()) {
            deposit.select(patient(1L));
            UIViewRoot page = openPage(deposit.check);
            assertTrue(click(deposit.check, page, new Partial("x"), () -> deposit.select(new Patient())),
                    "Add New Patient");
            assertTrue(click(deposit.check, page, null), "Settle without the tick");
            assertTrue(click(deposit.check, page, new Partial("x"), () -> deposit.open().setId(5L)), "the tick button");
            assertTrue(click(deposit.check, page, null), "Settle");

            deposit.select(new Patient());
            page = openPage(deposit.check);
            assertTrue(click(deposit.check, page, null, () -> deposit.open().setId(6L)), "Settle saves the patient");
            assertTrue(click(deposit.check, page, null), "print view");

            deposit.select(new Patient());
            page = openPage(deposit.check);
            deposit.select(patient(1L));
            assertRefused(deposit, page, NEW_PAGE);
        }
    }

    @Test
    void sideMenusWork() {
        for (Deposit deposit : deposits()) {
            deposit.select(patient(1L));
            UIViewRoot page = openPage(deposit.check);
            deposit.select(patient(2L));
            for (String form : new String[]{"depositMenuForm", "j_idt146:paymentMenuForm", "j_idt146:menuForm"}) {
                assertTrue(submit(deposit.check, page, new Partial("x"), form, () -> {
                }), form);
            }
            assertRefused(deposit, page, SAVED_PAGE);
        }
    }

    @Test
    void cancelPageChecksItsBill() {
        PatientController patients = new PatientController();
        Consumer<PhaseEvent> check = patients::checkBillOfDepositCancelPage;
        Patient same = patient(1L);
        Bill first = bill(10L);
        first.setPatient(same);
        set(patients, "bill", first);
        UIViewRoot page = openPage(check);
        assertTrue(click(check, page, new Partial("x")));
        assertTrue(click(check, page, null), "Cancel");
        assertTrue(click(check, page, null), "print view");

        for (Bill other : new Bill[]{bill(11L), new Bill(), null}) {
            set(patients, "bill", other);
            assertRefused(check, page, CANCEL_PAGE, "/patient_deposit/patient_deposit_search.xhtml");
        }
        set(patients, "bill", bill(10L));
        assertTrue(click(check, page, null), "the bill read again");
    }

    private static final String[][] PAGES = {
        {"patient_deposit/receive.xhtml", "patientDepositController.checkPatientOfDepositPage"},
        {"patient_deposit/pay.xhtml", "patientDepositController.checkPatientOfDepositPage"},
        {"patient_deposit/receive_old.xhtml", "patientDepositController.checkPatientOfDepositPage"},
        {"payments/patient/receive.xhtml", "patientController.checkPatientOfDepositPage"},
        {"payments/patient/send.xhtml", "patientController.checkPatientOfDepositPage"},
        {"payments/patient/patient_deposit_search.xhtml", "patientController.checkPatientOfDepositPage"},
        {"patient_deposit/view/bill_cancel.xhtml", "patientController.checkBillOfDepositCancelPage"}};

    private static String read(String page) throws Exception {
        return new String(Files.readAllBytes(Paths.get("src/main/webapp", page)), StandardCharsets.UTF_8);
    }

    @Test
    void eachDepositPageHasTheCheck() throws Exception {
        for (String[] page : PAGES) {
            String text = read(page[0]);
            assertTrue(text.contains("<f:view beforePhase=\"#{" + page[1] + "}\""), page[0]);
            assertFalse(text.contains("@all"), page[0]);
            int forms = text.split("<h:form\\b", -1).length - 1;
            Matcher off = Pattern.compile("<h:form (pt|pass):autocomplete=\"off\"").matcher(text);
            int found = 0;
            while (off.find()) {
                found++;
            }
            assertTrue(forms > 0, page[0]);
            assertEquals(forms, found, page[0]);
        }
    }

    /** The button is disabled while a partial request runs. */
    @Test
    void clearAndNewBillButtonsSendAPartialRequest() throws Exception {
        Pattern button = Pattern.compile("<p:command(?:Button|Link)\\b(?:\"[^\"]*\"|'[^']*'|[^>\"'])*>");
        int buttons = 0;
        for (String[] page : PAGES) {
            Matcher m = button.matcher(read(page[0]));
            while (m.find()) {
                String tag = m.group();
                if (tag.contains("navigateToAddNewPatientDeposit()") || tag.contains("clearDataForPatientDeposit()")
                        || tag.contains("navigateToPatientDepositRefund()")
                        || (tag.contains("clearDataForPatientDeposite()") && !tag.contains("/payments/patient/pay?"))) {
                    buttons++;
                    assertFalse(tag.contains("ajax=\"false\""), page[0]);
                    assertTrue(tag.contains("process=\"@this\""), page[0]);
                }
            }
        }
        assertEquals(11, buttons);
    }

    @Test
    void tickSavesThePatientOfTheDepositPage() throws Exception {
        assertTrue(read("patient_deposit/receive.xhtml")
                .contains("action=\"#{patientController.saveSelected(patientDepositController.patient)}\""));
    }

    @Test
    void sideMenuFormsHaveTheirNames() throws Exception {
        assertTrue(read("patient_deposit/index.xhtml").contains("<h:form id=\"depositMenuForm\">"));
        assertTrue(read("payments/pay_index.xhtml").contains("<h:form id=\"paymentMenuForm\">"));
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
