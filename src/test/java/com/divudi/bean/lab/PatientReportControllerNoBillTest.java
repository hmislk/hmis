package com.divudi.bean.lab;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.CalculationType;
import com.divudi.core.data.InvestigationItemType;
import com.divudi.core.data.InvestigationItemValueType;
import com.divudi.core.data.InvestigationReportType;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.IxCal;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientReportItemValue;
import com.divudi.core.facade.IxCalFacade;
import com.divudi.core.facade.PatientReportFacade;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import javax.faces.event.AbortProcessingException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.divudi.bean.lab.VisitReportFixture.date;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Issue #27301: a test that is added in an EMR visit has no bill. Its report
 * can be made, saved, calculated, approved and printed, and a billed test
 * works as before.
 */
class PatientReportControllerNoBillTest {

    private static final String NO_SEX = "Patient Gender is Invalid or Missing";
    private static final InvestigationReportType[] REPORT_TYPES = {
        InvestigationReportType.General,
        InvestigationReportType.Microbiology,
        InvestigationReportType.HtmlTemplate
    };

    private VisitReportFixture x;
    private PatientReportController c;

    @BeforeEach
    void setUp() throws Exception {
        x = new VisitReportFixture();
        x.faces.install();
        c = x.controller;
    }

    @AfterEach
    void tearDown() {
        x.faces.uninstall();
    }

    private PatientReport newReport(PatientInvestigation pi) {
        c.createNewReport(pi);
        PatientReport r = c.getCurrentPatientReport();
        assertNotNull(r);
        assertSame(pi, r.getPatientInvestigation());
        return r;
    }

    @Test
    void ageIsOnTheEncounterDateWhenThereIsNoBillItem() {
        for (InvestigationReportType type : REPORT_TYPES) {
            PatientReport r = newReport(x.visitInvestigation(type, date(2020, 1, 11)));
            assertEquals("20 Years.", r.getPatientAge(), type.name());
            assertEquals("Female", r.getPatientGender(), type.name());
        }
    }

    @Test
    void ageIsOnTheEncounterDateWhenTheBillItemHasNoBill() {
        PatientInvestigation pi = x.visitInvestigation(InvestigationReportType.General, date(2020, 1, 11));
        pi.setBillItem(new BillItem());
        assertEquals("20 Years.", newReport(pi).getPatientAge());
    }

    @Test
    void ageIsOnTheCreatedDateOfTheInvestigationWhenThereIsNoEncounter() {
        PatientInvestigation pi = x.visitInvestigation(InvestigationReportType.General, null);
        assertEquals("24 Years.", newReport(pi).getPatientAge());
    }

    @Test
    void ageIsTheAgeTodayWhenThereIsNoDate() {
        PatientInvestigation pi = x.visitInvestigation(InvestigationReportType.General, null);
        pi.setCreatedAt(null);
        String today = x.patient.getAgeOnBilledDate(new java.util.Date());
        assertEquals(today, newReport(pi).getPatientAge());
    }

    private void assertRefusedForTheSex(PatientReport openBefore) {
        assertEquals(Collections.singletonList(NO_SEX), x.faces.messages);
        assertTrue(x.savedReports.isEmpty());
        assertSame(openBefore, c.getCurrentPatientReport());
        x.faces.messages.clear();
    }

    @Test
    void noReportIsMadeForABilledTestWhenThePatientHasNoSex() {
        PatientReport open = newReport(x.billedInvestigation(InvestigationReportType.General, date(2022, 1, 11)));
        x.savedReports.clear();
        x.patient.getPerson().setSex(null);
        for (InvestigationReportType type : REPORT_TYPES) {
            PatientInvestigation pi = x.billedInvestigation(type, date(2022, 1, 11));
            pi.getInvestigation().setReportedAs(pi.getInvestigation());
            // These two are action listeners: the exception stops the action,
            // so that the page does not open the report of another patient.
            assertThrows(AbortProcessingException.class, () -> c.createNewReport(pi));
            assertRefusedForTheSex(open);
            assertThrows(AbortProcessingException.class, () -> c.enterNewReportFormat(pi, pi.getInvestigation()));
            assertRefusedForTheSex(open);
            // These are actions: no outcome, so the user stays on the page.
            assertEquals("", c.lastPatientReport(pi));
            assertRefusedForTheSex(open);
            assertEquals("", c.enterNewAlternativeReportFormat(pi));
            assertRefusedForTheSex(open);
            assertNull(c.navigateToNewlyCreatedPatientReport(pi));
            assertRefusedForTheSex(open);
            assertNull(c.navigateToUploadNewPatientReport(pi));
            assertRefusedForTheSex(open);
        }
    }

    @Test
    void reportOfABilledTestIsMadeWithoutADateOfBirthAsBefore() {
        x.patient.getPerson().setDob(null);
        for (InvestigationReportType type : REPORT_TYPES) {
            newReport(x.billedInvestigation(type, date(2022, 1, 11)));
        }
        assertEquals(3, x.savedReports.size());
    }

    @Test
    void ageOfABilledTestIsOnTheCreatedDateOfTheBill() {
        for (InvestigationReportType type : REPORT_TYPES) {
            PatientReport r = newReport(x.billedInvestigation(type, date(2022, 1, 11)));
            assertEquals("22 Years.", r.getPatientAge(), type.name());
            assertEquals("Female", r.getPatientGender(), type.name());
        }
    }

    @Test
    void savedReportWithoutABillKeepsTheLinkToTheInvestigation() {
        for (InvestigationReportType type : REPORT_TYPES) {
            PatientInvestigation pi = x.visitInvestigation(type, date(2020, 1, 11));
            PatientReport r = newReport(pi);
            assertSame(pi, x.storedLinks.get(r.getId()), type.name());
            assertTrue(x.editedReports.contains(r.getId()), type.name());
        }
    }

    @Test
    void templateAndMicrobiologyReportsOfBilledTestsAreNotWrittenTwice() {
        PatientReport m = newReport(x.billedInvestigation(InvestigationReportType.Microbiology, date(2022, 1, 11)));
        PatientReport t = newReport(x.billedInvestigation(InvestigationReportType.HtmlTemplate, date(2022, 1, 11)));
        assertFalse(x.editedReports.contains(m.getId()));
        assertFalse(x.editedReports.contains(t.getId()));
    }

    @Test
    void reportWithoutABillIsSavedApprovedAndPrintedOnTheLabPage() {
        PatientInvestigation pi = x.visitInvestigation(InvestigationReportType.General, date(2020, 1, 11));
        pi.getInvestigation().setAllowToSendSMS(true);
        x.optionsOn.add("Allow the collection center to be notified via SMS when the report is approved.");
        x.patient.getPerson().setEmail("patient@example.com");
        x.patient.getPerson().setMobile("0000000000");
        PatientReport r = newReport(pi);

        c.savePatientReport();
        assertTrue(r.getDataEntered());

        c.approvePatientReport();
        assertTrue(r.getApproved());
        assertTrue(x.faces.messages.contains("Approved"), x.faces.messages.toString());
        assertTrue(x.smses.isEmpty());
        assertTrue(x.emails.isEmpty());

        c.printPatientReport();
        assertTrue(r.getPrinted());
    }

    @Test
    void reportWithoutABillIsApprovedOnTheEmrPage() {
        PatientReport r = newReport(x.visitInvestigation(InvestigationReportType.General, date(2020, 1, 11)));
        c.savePatientReport();
        c.approveEmrPatientReport();
        assertTrue(r.getApproved());
    }

    @Test
    void billedTestStillGetsItsSmsAndEmailOnApproval() {
        PatientInvestigation pi = x.billedInvestigation(InvestigationReportType.General, date(2022, 1, 11));
        pi.getInvestigation().setAllowToSendSMS(true);
        x.patient.getPerson().setEmail("patient@example.com");
        x.patient.getPerson().setMobile("0000000000");
        newReport(pi);
        c.savePatientReport();
        c.approvePatientReport();
        assertEquals(1, x.smses.size());
        assertSame(pi.getBillItem().getBill(), x.smses.get(0).getBill());
        assertEquals(1, x.emails.size());
        assertSame(pi.getBillItem().getBill(), x.emails.get(0).getBill());
    }

    @Test
    void secondApprovalIsRefusedForATestWithoutABill() throws Exception {
        PatientInvestigation pi = x.visitInvestigation(InvestigationReportType.General, date(2020, 1, 11));
        x.set("ejbFacade", new PatientReportFacade() {
            @Override
            public PatientReport findFirstByJpql(String jpql, Map<String, Object> parameters) {
                return new PatientReport();
            }
        });
        assertFalse(c.checkAlreadyApprovedPatientReportsExists(pi));
        pi.getInvestigation().setMultipleReportsAllowed(true);
        assertTrue(c.checkAlreadyApprovedPatientReportsExists(pi));
    }

    @Test
    void sendSmsButtonGivesAMessageWhenThereIsNoBill() {
        newReport(x.visitInvestigation(InvestigationReportType.General, date(2020, 1, 11)));
        c.savePatientReport();
        c.approvePatientReport();
        x.faces.messages.clear();
        c.sendSmsForPatientReport();
        assertEquals(Collections.singletonList("This report has no bill. The SMS was not sent."), x.faces.messages);
        assertTrue(x.smses.isEmpty());
    }

    @Test
    void reportWithoutABillIsHandedOverToThePatient() throws Exception {
        PatientReport r = newReport(x.visitInvestigation(InvestigationReportType.General, date(2020, 1, 11)));
        r.setApproved(true);
        final List<String> history = new ArrayList<>();
        LaboratoryManagementController lab = new LaboratoryManagementController();
        VisitReportFixture.set(LaboratoryManagementController.class, lab, "patientReportFacade", x.reportFacade);
        VisitReportFixture.set(LaboratoryManagementController.class, lab, "patientReportController", c);
        VisitReportFixture.set(LaboratoryManagementController.class, lab, "configOptionApplicationController",
                new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return true;
            }
        });
        VisitReportFixture.set(LaboratoryManagementController.class, lab, "labTestHistoryController",
                new LabTestHistoryController() {
            @Override
            public void addReportIssueToPatientHistory(PatientInvestigation pi, PatientReport report) {
                history.add("to patient");
            }
        });
        lab.addIssueHistory();
        assertTrue(r.getHandoverComplete());
        assertEquals(Collections.singletonList("to patient"), history);
        assertTrue(x.faces.messages.contains("Report handed over to the patient"));
    }

    @Test
    void reloadOfPatientDetailsUsesTheSameAgeRule() {
        PatientReport r = newReport(x.visitInvestigation(InvestigationReportType.General, date(2020, 1, 11)));
        r.setPatientAge("changed");
        c.reloadPatientDetailsInReport();
        assertEquals("20 Years.", r.getPatientAge());
        assertEquals("Female", r.getPatientGender());
    }

    @Test
    void reloadOfPatientDetailsChangesNothingWhenThePatientHasNoSex() {
        PatientReport r = newReport(x.visitInvestigation(InvestigationReportType.General, date(2020, 1, 11)));
        r.setPatientAge("kept");
        x.patient.getPerson().setSex(null);
        c.reloadPatientDetailsInReport();
        assertEquals("kept", r.getPatientAge());
        assertEquals("Female", r.getPatientGender());
        assertEquals(Collections.singletonList(NO_SEX), x.faces.messages);
    }

    @Test
    void savedReportWithoutABillStillOpensWhenThePatientHasNoSex() {
        PatientInvestigation pi = x.visitInvestigation(InvestigationReportType.General, date(2020, 1, 11));
        PatientReport r = newReport(pi);
        r.setPatientGender("");
        x.patient.getPerson().setSex(null);
        x.patient.getPerson().setDob(null);
        c.setCurrentPatientReport(null);
        assertEquals(Collections.singletonList(r), c.patientReports(pi));
        c.setCurrentPatientReport(r);
        assertSame(r, c.getCurrentPatientReport());
        c.savePatientReport();
        assertTrue(r.getDataEntered());
        assertFalse(x.faces.messages.contains(NO_SEX));
    }

    @Test
    void scriptCalculationReadsThePatientOfTheInvestigationWhenThereIsNoBill() throws Exception {
        assertEquals(2.0, calculatedValue(x.visitInvestigation(InvestigationReportType.General, date(2020, 1, 11))));
    }

    @Test
    void scriptCalculationOfABilledTestIsAsBefore() throws Exception {
        assertEquals(2.0, calculatedValue(x.billedInvestigation(InvestigationReportType.General, date(2022, 1, 11))));
    }

    /** The script gives 1 for a male and 2 for a female patient of more than 20 years. */
    private Double calculatedValue(PatientInvestigation pi) throws Exception {
        final IxCal cal = new IxCal();
        cal.setCalculationType(CalculationType.JavaScript);
        cal.setJavascript("{{age}} > 20 ? ('{{sex}}' == 'male' ? 1 : 2) : 0");
        x.set("ixCalFacade", new IxCalFacade() {
            @Override
            public List<IxCal> findByJpql(String jpql, Map<String, Object> parameters) {
                return new ArrayList<>(Collections.singletonList(cal));
            }
        });
        InvestigationItem item = new InvestigationItem();
        item.setId(60L);
        item.setName("Calculated");
        item.setIxItemType(InvestigationItemType.Calculation);
        item.setIxItemValueType(InvestigationItemValueType.Double);
        PatientReportItemValue v = new PatientReportItemValue();
        v.setInvestigationItem(item);
        PatientReport r = newReport(pi);
        r.getPatientReportItemValues().add(v);
        c.calculate();
        return v.getDoubleValue();
    }
}
