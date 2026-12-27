package com.divudi.bean.clinical;

import com.divudi.bean.lab.VisitReportFixture;
import com.divudi.core.data.InvestigationReportType;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.clinical.ClinicalFindingValue;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.facade.ClinicalFindingValueFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
            }

            @Override
            public List<ClinicalFindingValue> findByJpql(String jpql, Map<String, Object> parameters) {
                return new ArrayList<>();
            }
        });
        VisitReportFixture.set(PatientEncounterController.class, c, "piFacade", x.investigationFacade);
        VisitReportFixture.set(PatientEncounterController.class, c, "sessionController", x.session);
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
        }
        for (PatientReport r : x.savedReports) {
            assertTrue(r.isRetired());
        }
        for (ClinicalFindingValue v : savedFindings) {
            assertTrue(v.isRetired());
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
        x.valuesFail = true;
        addTest(InvestigationReportType.General);
        assertSame(open, x.controller.getCurrentPatientReport());
        assertSame(billed, x.controller.getCurrentPtIx());
        assertFalse(open.isRetired());
        assertFalse(billed.isRetired());
        assertNull(savedFindings.get(0).getPatientReport());
    }

    @Test
    void nothingIsSavedWhenTheVisitHasNoSavedPatient() {
        visit.setPatient(null);
        c.setEncounterInvestigationResult(new ClinicalFindingValue());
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

    @Test
    void resultGoesToTheVisitThatIsOpenNow() {
        c.getEncounterInvestigationResult(); // the page of the first visit makes the empty entry
        Person otherPerson = new Person();
        otherPerson.setId(61L);
        Patient other = new Patient();
        other.setId(51L);
        other.setPerson(otherPerson);
        PatientEncounter otherVisit = visitOf(other, 21L);
        c.setCurrent(otherVisit);
        addTest(InvestigationReportType.General);
        assertSame(otherVisit, savedFindings.get(0).getEncounter());
        assertSame(other, savedFindings.get(0).getPatient());
        assertSame(otherPerson, savedFindings.get(0).getPerson());
        assertSame(other, x.savedInvestigations.get(0).getPatient());
        assertSame(otherVisit, x.savedInvestigations.get(0).getEncounter());
    }
}
