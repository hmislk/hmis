package com.divudi.bean.clinical;

import com.divudi.bean.lab.VisitReportFixture;
import com.divudi.core.data.InvestigationReportType;
import com.divudi.core.data.Sex;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.clinical.ClinicalFindingValue;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientReportItemValue;
import com.divudi.core.facade.ClinicalFindingValueFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.faces.component.UIViewRoot;
import javax.faces.context.PartialViewContextWrapper;
import javax.faces.event.PhaseId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.divudi.bean.lab.VisitReportFixture.date;
import static com.divudi.bean.lab.VisitReportFixture.investigation;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Issue #27301: "Add Test Results" on the visit page makes a report, and a
 * failure leaves no active investigation without a report.
 */
class PatientEncounterControllerTestResultTest {

    private static final String OTHER_VISIT = "The test and the note were entered for another visit. "
            + "They were removed and nothing was saved. Please open the visit again and enter them again.";

    private VisitReportFixture x;
    private PatientEncounterController c;
    private PatientEncounter visit;
    private final List<ClinicalFindingValue> savedFindings = new ArrayList<>();
    private boolean visitSaveFails;

    @BeforeEach
    void setUp() throws Exception {
        x = new VisitReportFixture();
        x.faces.install();
        c = new PatientEncounterController();
        c.setPatientReportController(x.controller);
        c.setEjbFacade(new PatientEncounterFacade() {
            @Override
            public void edit(PatientEncounter e) {
                if (visitSaveFails) {
                    throw new IllegalStateException("visit save failed");
                }
            }
        });
        c.setClinicalFindingValueFacade(new ClinicalFindingValueFacade() {
            @Override
            public void create(ClinicalFindingValue v) {
                v.setId(500L + savedFindings.size());
                savedFindings.add(v);
            }

            @Override
            public void edit(ClinicalFindingValue v) {
                if (v.isRetired()) {
                    x.retiredByEdit.add(v.getId());
                }
            }

            @Override
            public List<ClinicalFindingValue> findByJpql(String jpql, Map<String, Object> parameters) {
                return new ArrayList<>();
            }
        });
        VisitReportFixture.set(PatientEncounterController.class, c, "piFacade", x.investigationFacade);
        VisitReportFixture.set(PatientEncounterController.class, c, "sessionController", x.session);
        c.setPatientFacade(x.patientFacade);
        visit = visitOf(x.patient, 20L);
        c.setCurrent(visit);
    }

    @AfterEach
    void tearDown() {
        x.faces.uninstall();
    }

    private static PatientEncounter visitOf(Patient p, Long id) {
        PatientEncounter e = new PatientEncounter();
        e.setId(id);
        e.setPatient(p);
        e.setEncounterDate(date(2020, 1, 11));
        return e;
    }

    private void addTest(InvestigationReportType type) {
        c.getEncounterInvestigationResult().setItemValue(investigation(type));
        c.getEncounterInvestigationResult().setLobValue("my note");
        c.addEncounterInvestigationResults();
    }

    private void assertNothingActiveIsLeft() {
        for (PatientInvestigation pi : x.savedInvestigations) {
            assertTrue(pi.isRetired());
            assertNotNull(pi.getRetiredAt());
            assertNotNull(pi.getRetirer());
            assertTrue(x.retiredByEdit.contains(pi.getId()));
        }
        for (PatientReport r : x.savedReports) {
            assertTrue(r.isRetired());
            assertTrue(x.retiredByEdit.contains(r.getId()));
        }
        for (ClinicalFindingValue v : savedFindings) {
            assertTrue(v.isRetired());
            assertTrue(x.retiredByEdit.contains(v.getId()));
        }
        assertTrue(visit.getClinicalFindingValues().isEmpty());
        assertTrue(c.getEncounterFindingValues().isEmpty());
        assertFalse(x.faces.messages.contains("Investigation Report added"));
        assertFalse(x.faces.messages.isEmpty());
    }

    @Test
    void addedTestHasAReportThatTheRowOpens() {
        for (InvestigationReportType type : new InvestigationReportType[]{
            InvestigationReportType.General, InvestigationReportType.Microbiology, InvestigationReportType.HtmlTemplate}) {
            x.faces.messages.clear();
            addTest(type);
            assertEquals("[Investigation Report added]", x.faces.messages.toString(), type.name());
        }
        assertEquals(3, c.getEncounterInvestigationResults().size());
        for (int i = 0; i < 3; i++) {
            PatientReport r = c.getEncounterInvestigationResults().get(i).getPatientReport();
            assertSame(x.savedReports.get(i), r);
            assertSame(x.savedInvestigations.get(i), r.getPatientInvestigation());
            assertFalse(x.savedInvestigations.get(i).isRetired());
            assertEquals("20 Years.", r.getPatientAge());
        }
    }

    @Test
    void failureOfTheReportRetiresTheInvestigationTheReportAndTheLink() {
        for (InvestigationReportType type : new InvestigationReportType[]{
            InvestigationReportType.General, InvestigationReportType.Microbiology, InvestigationReportType.HtmlTemplate}) {
            x.valuesFail = true;
            addTest(type);
        }
        assertEquals(3, x.savedInvestigations.size());
        assertEquals(3, x.savedReports.size());
        assertEquals(3, savedFindings.size());
        assertNothingActiveIsLeft();
    }

    @Test
    void failureOfTheVisitSaveRetiresEverythingThatIsNew() {
        visitSaveFails = true;
        addTest(InvestigationReportType.General);
        assertEquals(1, x.savedInvestigations.size());
        assertNothingActiveIsLeft();
    }

    @Test
    void afterAFailureTheUserCanTryAgainWithTheSameEntries() {
        x.valuesFail = true;
        addTest(InvestigationReportType.General);
        x.valuesFail = false;
        assertEquals("Test Investigation", c.getEncounterInvestigationResult().getItemValue().getName());
        assertEquals("my note", c.getEncounterInvestigationResult().getLobValue());
        assertNull(c.getEncounterInvestigationResult().getId());
        c.addEncounterInvestigationResults();
        assertEquals(1, c.getEncounterInvestigationResults().size());
        assertFalse(c.getEncounterInvestigationResults().get(0).isRetired());
        assertNotNull(c.getEncounterInvestigationResults().get(0).getPatientReport());
    }

    @Test
    void failureKeepsTheReportThatWasOpenBefore() {
        PatientInvestigation billed = x.billedInvestigation(InvestigationReportType.General, date(2022, 1, 11));
        x.controller.createNewReport(billed);
        PatientReport open = x.controller.getCurrentPatientReport();
        Investigation openInvestigation = x.controller.getCurrentReportInvestigation();
        x.valuesFail = true;
        addTest(InvestigationReportType.General);
        assertSame(open, x.controller.getCurrentPatientReport());
        assertSame(billed, x.controller.getCurrentPtIx());
        assertSame(openInvestigation, x.controller.getCurrentReportInvestigation());
        assertFalse(open.isRetired());
        assertFalse(billed.isRetired());
        assertNull(savedFindings.get(0).getPatientReport());
    }

    @Test
    void failureKeepsTheUnsavedValuesOfTheReportThatWasOpenBefore() {
        x.controller.createNewReport(x.billedInvestigation(InvestigationReportType.General, date(2022, 1, 11)));
        PatientReport open = x.controller.getCurrentPatientReport();
        PatientReportItemValue value = new PatientReportItemValue();
        value.setId(70L);
        value.setInvestigationItem(new InvestigationItem());
        value.setStrValue("stored");
        open.getPatientReportItemValues().add(value);
        x.storedValues.add(new Object[]{70L, "stored", null, null});
        x.controller.setCurrentPatientReport(open);
        value.setStrValue("typed, not saved");

        visitSaveFails = true; // after the new report was opened
        addTest(InvestigationReportType.General);
        x.faces.messages.clear();
        x.controller.savePatientReport();

        assertTrue(open.getDataEntered(), x.faces.messages.toString());
        assertEquals("typed, not saved", value.getStrValue());
    }

    @Test
    void messageSaysThatTheResultCanBeLeftWhenItCouldNotBeRetired() {
        x.valuesFail = true;
        x.retireFails = true;
        addTest(InvestigationReportType.General);
        assertEquals("[The result was not added completely. Open the visit again and check the list before you try again.]",
                x.faces.messages.toString());
        assertEquals("my note", c.getEncounterInvestigationResult().getLobValue());
    }

    /** Shows the page of the open visit in a new browser tab. */
    private UIViewRoot openPage() {
        x.faces.viewRoot = new UIViewRoot();
        renderPage(false);
        return x.faces.viewRoot;
    }

    private void renderPage(boolean partial) {
        x.faces.partialViewContext = new FakePartialViewContext(partial);
        x.faces.setCurrentPhaseId(PhaseId.RENDER_RESPONSE);
        c.getEncounterInvestigationResult();
        x.faces.setCurrentPhaseId(PhaseId.UPDATE_MODEL_VALUES);
    }

    @Test
    void addInTheOldTabOfAnotherVisitSavesNothing() {
        UIViewRoot pageOfFirstVisit = openPage();
        PatientEncounter otherVisit = visitOfAnotherPatient();
        c.setCurrent(otherVisit);
        UIViewRoot pageOfOtherVisit = openPage();
        c.getEncounterInvestigationResult().setLobValue("note of the open visit");

        x.faces.viewRoot = pageOfFirstVisit;
        // The page still shows the first patient after the partial update of
        // the first try, so the second try is refused too.
        for (int i = 0; i < 2; i++) {
            x.faces.messages.clear();
            addTest(InvestigationReportType.General);
            assertEquals("[" + OTHER_VISIT + "]", x.faces.messages.toString());
            assertNothingIsSaved();
            renderPage(true);
        }

        x.faces.viewRoot = pageOfOtherVisit;
        assertNull(c.getEncounterInvestigationResult().getItemValue());
        assertEquals("note of the open visit", c.getEncounterInvestigationResult().getLobValue());
        x.faces.messages.clear();
        addTest(InvestigationReportType.General);
        assertEquals("[Investigation Report added]", x.faces.messages.toString());
        assertSame(otherVisit, savedFindings.get(0).getEncounter());
    }

    @Test
    void oldTabCanAddAfterItIsLoadedAgain() {
        openPage();
        PatientEncounter otherVisit = visitOfAnotherPatient();
        c.setCurrent(otherVisit);
        renderPage(false);
        addTest(InvestigationReportType.General);
        assertEquals("[Investigation Report added]", x.faces.messages.toString());
        assertSame(otherVisit, savedFindings.get(0).getEncounter());
    }

    @Test
    void pageOfTheSameVisitCanAdd() {
        openPage();
        c.setCurrent(visitOf(x.patient, visit.getId()));
        addTest(InvestigationReportType.General);
        assertEquals("[Investigation Report added]", x.faces.messages.toString());
    }

    @Test
    void pageOfAVisitThatWasNotSavedYetCanAddAfterTheSave() {
        visit.setId(null);
        openPage();
        visit.setId(20L);
        addTest(InvestigationReportType.General);
        assertEquals("[Investigation Report added]", x.faces.messages.toString());
    }

    @Test
    void nothingIsSavedWhenTheVisitHasNoSavedPatient() {
        visit.setPatient(null);
        addTest(InvestigationReportType.General);
        visit.setPatient(new Patient());
        addTest(InvestigationReportType.General);
        assertTrue(savedFindings.isEmpty());
        assertTrue(x.savedInvestigations.isEmpty());
        assertEquals(2, x.faces.messages.size());
    }

    @Test
    void nothingIsSavedWhenTheVisitIsNotSaved() {
        visit.setId(null);
        addTest(InvestigationReportType.General);
        assertTrue(savedFindings.isEmpty());
        assertTrue(x.savedInvestigations.isEmpty());
        assertEquals(1, x.faces.messages.size());
    }

    private void assertNothingIsSaved() {
        assertTrue(savedFindings.isEmpty());
        assertTrue(x.savedInvestigations.isEmpty());
        assertTrue(x.savedReports.isEmpty());
    }

    private void assertRefused(String message) {
        x.faces.messages.clear();
        addTest(InvestigationReportType.General);
        assertEquals("[" + message + "]", x.faces.messages.toString());
        assertNothingIsSaved();
        assertEquals("my note", c.getEncounterInvestigationResult().getLobValue());
    }

    @Test
    void nothingIsSavedWhenThePatientHasNoDateOfBirthOrNoSex() {
        x.patient.getPerson().setSex(null);
        assertRefused("Patient Gender is Invalid or Missing");
        x.patient.getPerson().setDob(null);
        assertRefused("Patient Age is Invalid or Missing");
        x.patient.getPerson().setSex(Sex.Male);
        assertRefused("Patient Age is Invalid or Missing");
    }

    @Test
    void theStoredPatientIsCheckedNotTheOldCopyInTheVisit() {
        Person old = new Person();
        old.setId(6L);
        Patient oldCopy = new Patient();
        oldCopy.setId(x.patient.getId());
        oldCopy.setPerson(old);
        visit.setPatient(oldCopy);
        addTest(InvestigationReportType.General);
        assertEquals("[Investigation Report added]", x.faces.messages.toString());
    }

    private PatientEncounter visitOfAnotherPatient() {
        Person otherPerson = new Person();
        otherPerson.setId(61L);
        otherPerson.setSex(Sex.Male);
        otherPerson.setDob(date(1990, 1, 10));
        Patient other = new Patient();
        other.setId(51L);
        other.setPerson(otherPerson);
        x.storedPatients.put(other.getId(), other);
        return visitOf(other, 21L);
    }

    private void fillEntry() {
        c.getEncounterInvestigationResult().setItemValue(investigation(InvestigationReportType.General));
        c.getEncounterInvestigationResult().setLobValue("my note");
    }

    private void assertEntryIsEmptyAndOf(PatientEncounter e) {
        assertNull(c.getEncounterInvestigationResult().getItemValue());
        assertNull(c.getEncounterInvestigationResult().getLobValue());
        assertSame(e, c.getEncounterInvestigationResult().getEncounter());
        assertSame(e.getPatient(), c.getEncounterInvestigationResult().getPatient());
    }

    @Test
    void filledEntryIsRemovedWhenAnotherVisitIsOpened() {
        fillEntry();
        PatientEncounter otherVisit = visitOfAnotherPatient();
        c.setCurrent(otherVisit);
        c.addEncounterInvestigationResults();
        assertEquals(1, x.faces.messages.size());
        assertNothingIsSaved();
        assertEntryIsEmptyAndOf(otherVisit);
        c.setCurrent(visit);
        assertEntryIsEmptyAndOf(visit);
    }

    @Test
    void filledEntryIsRemovedWhenANewVisitThatIsNotSavedIsOpened() {
        visit.setId(null);
        fillEntry();
        PatientEncounter otherVisit = visitOfAnotherPatient();
        otherVisit.setId(null);
        c.setCurrent(otherVisit);
        assertEntryIsEmptyAndOf(otherVisit);
    }

    @Test
    void filledEntryIsRemovedWhenTheVisitIsDeleted() {
        fillEntry();
        c.delete();
        assertNotSame(visit, c.getCurrent());
        assertEntryIsEmptyAndOf(c.getCurrent());
    }

    @Test
    void addRefusesAnEntryOfAnotherVisit() {
        PatientEncounter otherVisit = visitOfAnotherPatient();
        ClinicalFindingValue onlyTest = new ClinicalFindingValue();
        onlyTest.setItemValue(investigation(InvestigationReportType.General));
        onlyTest.setEncounter(otherVisit);
        ClinicalFindingValue onlyNote = new ClinicalFindingValue();
        onlyNote.setLobValue("note of another patient");
        onlyNote.setEncounter(otherVisit);
        ClinicalFindingValue noVisit = new ClinicalFindingValue();
        noVisit.setItemValue(investigation(InvestigationReportType.General));
        for (ClinicalFindingValue entry : new ClinicalFindingValue[]{onlyTest, onlyNote, noVisit}) {
            x.faces.messages.clear();
            c.setEncounterInvestigationResult(entry);
            c.addEncounterInvestigationResults();
            assertEquals("[" + OTHER_VISIT + "]", x.faces.messages.toString());
            assertNothingIsSaved();
            assertEntryIsEmptyAndOf(visit);
        }
    }

    @Test
    void filledEntryStaysWhenTheSameVisitIsSetAgain() {
        fillEntry();
        c.setCurrent(visit);
        PatientEncounter sameVisitReadAgain = visitOf(x.patient, visit.getId());
        c.setCurrent(sameVisitReadAgain);
        assertEquals("my note", c.getEncounterInvestigationResult().getLobValue());
        c.addEncounterInvestigationResults();
        assertEquals("[Investigation Report added]", x.faces.messages.toString());
        assertSame(sameVisitReadAgain, savedFindings.get(0).getEncounter());
    }

    @Test
    void resultGoesToTheVisitThatIsOpenNow() {
        c.getEncounterInvestigationResult(); // the page of the first visit makes the empty entry
        PatientEncounter otherVisit = visitOfAnotherPatient();
        Patient other = otherVisit.getPatient();
        Person otherPerson = other.getPerson();
        c.setCurrent(otherVisit);
        addTest(InvestigationReportType.General);
        assertSame(otherVisit, savedFindings.get(0).getEncounter());
        assertSame(other, savedFindings.get(0).getPatient());
        assertSame(otherPerson, savedFindings.get(0).getPerson());
        assertSame(other, x.savedInvestigations.get(0).getPatient());
        assertSame(otherVisit, x.savedInvestigations.get(0).getEncounter());
    }

    private static class FakePartialViewContext extends PartialViewContextWrapper {

        private final boolean partial;

        FakePartialViewContext(boolean partial) {
            super(null);
            this.partial = partial;
        }

        @Override
        public boolean isPartialRequest() {
            return partial;
        }

        @Override
        public boolean isRenderAll() {
            return false;
        }

        @Override
        public void setPartialRequest(boolean isPartialRequest) {
        }
    }
}
