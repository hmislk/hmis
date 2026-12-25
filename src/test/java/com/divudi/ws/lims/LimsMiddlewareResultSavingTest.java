package com.divudi.ws.lims;

import com.divudi.core.data.lab.PatientInvestigationStatus;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientReportItemValue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class LimsMiddlewareResultSavingTest {

    private ResultTestKit kit;

    @BeforeEach
    void setUp() {
        kit = new ResultTestKit();
    }

    private PatientInvestigation oneInvestigationWithReport(String code) {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM test", code);
        kit.existingReport(pi);
        return pi;
    }

    @Test
    public void numberIsSavedAsTextAndNumber() {
        PatientInvestigation pi = oneInvestigationWithReport("NA");
        assertTrue(kit.lims.addResultToReport("100", "NA", "136.0", "mmol/L", ""));
        PatientReportItemValue v = ResultTestKit.valueOf(kit.storedReports.get(0), "NA");
        assertEquals("136.0", v.getStrValue());
        assertEquals(136.0, v.getDoubleValue());
    }

    @Test
    public void textResultHasNoNumericValue() {
        oneInvestigationWithReport("HIV");
        assertTrue(kit.lims.addResultToReport("100", "HIV", "Positive", "", ""));
        PatientReportItemValue v = ResultTestKit.valueOf(kit.storedReports.get(0), "HIV");
        assertEquals("Positive", v.getStrValue());
        assertNull(v.getDoubleValue());
    }

    @Test
    public void numberFormsOnlyJavaReadsHaveNoNumericValue() {
        oneInvestigationWithReport("X");
        assertTrue(kit.lims.addResultToReport("100", "X", "NaN", "", ""));
        assertNull(ResultTestKit.valueOf(kit.storedReports.get(0), "X").getDoubleValue());
        assertTrue(kit.lims.addResultToReport("100", "X", "1d", "", ""));
        assertNull(ResultTestKit.valueOf(kit.storedReports.get(0), "X").getDoubleValue());
    }

    @Test
    public void valueSavedMovesInvestigationAndBillToReportCreated() {
        PatientInvestigation pi = oneInvestigationWithReport("NA");
        assertTrue(kit.lims.addResultToReport("100", "NA", "136.0", "", ""));
        assertEquals(PatientInvestigationStatus.REPORT_CREATED, pi.getStatus());
        assertTrue(pi.getPerformed());
        assertNotNull(pi.getPerformedAt());
        assertEquals(PatientInvestigationStatus.REPORT_CREATED, pi.getBillItem().getBill().getStatus());
        assertEquals(1, kit.editedBills.size());
    }

    @Test
    public void noValueSavedLeavesStatusesAndPerformedAlone() {
        PatientInvestigation pi = oneInvestigationWithReport("NA");
        // the sample is for another component than the report item: the code matches but nothing is saved
        Item sampleComponent = new Item();
        sampleComponent.setId(1L);
        Item otherComponent = new Item();
        otherComponent.setId(2L);
        kit.sample.setInvestigationComponant(sampleComponent);
        kit.components.get(0).setInvestigationComponant(sampleComponent);
        pi.getInvestigation().getReportItems().get(0).setSampleComponent(otherComponent);
        pi.getInvestigation().getReportItems().get(0).setItem(null);

        assertFalse(kit.lims.addResultToReport("100", "NA", "136.0", "", ""));

        assertEquals(PatientInvestigationStatus.SAMPLE_ACCEPTED, pi.getStatus());
        assertEquals(PatientInvestigationStatus.SAMPLE_ACCEPTED, pi.getBillItem().getBill().getStatus());
        assertFalse(Boolean.TRUE.equals(pi.getPerformed()));
        assertNull(pi.getPerformedAt());
        assertTrue(kit.editedInvestigations.isEmpty());
        assertTrue(kit.editedBills.isEmpty());
    }

    @Test
    public void approvedReportExistsStatusAndBillStayButPerformedIsSet() {
        PatientInvestigation pi = oneInvestigationWithReport("NA");
        pi.setStatus(PatientInvestigationStatus.REPORT_APPROVED);
        pi.getBillItem().getBill().setStatus(PatientInvestigationStatus.REPORT_APPROVED);
        kit.approvedExists = true;

        assertTrue(kit.lims.addResultToReport("100", "NA", "140.0", "", ""));

        assertEquals(PatientInvestigationStatus.REPORT_APPROVED, pi.getStatus());
        assertEquals(PatientInvestigationStatus.REPORT_APPROVED, pi.getBillItem().getBill().getStatus());
        assertTrue(pi.getPerformed());
        assertNotNull(pi.getPerformedAt());
        assertTrue(kit.editedBills.isEmpty());
    }

    @Test
    public void unknownTestCodeSavesNothingAndTakesNoLock() {
        PatientInvestigation pi = oneInvestigationWithReport("NA");
        assertFalse(kit.lims.addResultToReport("100", "ZZ", "1", "", ""));
        assertEquals(0, kit.service.lockCalls);
        assertEquals(PatientInvestigationStatus.SAMPLE_ACCEPTED, pi.getStatus());
    }

    @Test
    public void unknownSampleSavesNothingAndTakesNoLock() {
        oneInvestigationWithReport("NA");
        assertFalse(kit.lims.addResultToReport("999", "NA", "1", "", ""));
        assertEquals(0, kit.service.lockCalls);
    }

    @Test
    public void oneRecordLocksAllItsInvestigationsOnceInAscendingOrderBeforeAnySave() {
        PatientInvestigation nine = kit.addInvestigation(9L, "MWSIM nine", "NA");
        PatientInvestigation four = kit.addInvestigation(4L, "MWSIM four", "NA");
        kit.existingReport(nine);
        kit.existingReport(four);

        assertTrue(kit.lims.addResultToReport("100", "NA", "136.0", "", ""));

        assertEquals(1, kit.service.lockCalls);
        assertEquals("lock [4, 9]", kit.log.get(0));
        assertTrue(kit.log.size() > 1);
        assertEquals(PatientInvestigationStatus.REPORT_CREATED, nine.getStatus());
        assertEquals(PatientInvestigationStatus.REPORT_CREATED, four.getStatus());
    }

    @Test
    public void everyRecordHasItsOwnLock() {
        oneInvestigationWithReport("NA");
        kit.lims.addResultToReport("100", "NA", "1", "", "");
        kit.lims.addResultToReport("100", "NA", "2", "", "");
        assertEquals(2, kit.service.lockCalls);
    }

    @Test
    public void firstReportOfAnInvestigationIsMadeOnceAndTheSecondValueGoesIntoIt() {
        kit.addInvestigation(1L, "MWSIM test", "NA", "K");
        assertTrue(kit.lims.addResultToReport("100", "NA", "136.0", "", ""));
        assertTrue(kit.lims.addResultToReport("100", "K", "4.1", "", ""));
        assertEquals(1, kit.storedReports.size());
        PatientReport r = kit.storedReports.get(0);
        assertEquals(136.0, ResultTestKit.valueOf(r, "NA").getDoubleValue());
        assertEquals(4.1, ResultTestKit.valueOf(r, "K").getDoubleValue());
    }

    @Test
    public void failureInsideTheLockedWorkIsThrownAsTheOriginalFailure() {
        oneInvestigationWithReport("NA");
        ResultTestKit.set(kit.lims, "patientReportItemValueFacade", new com.divudi.core.facade.PatientReportItemValueFacade() {
            @Override
            public void create(PatientReportItemValue entity) {
                throw new NullPointerException();
            }

            @Override
            public void edit(PatientReportItemValue entity) {
                throw new NullPointerException();
            }
        });
        NullPointerException e = assertThrows(NullPointerException.class,
                () -> kit.lims.addResultToReport("100", "NA", "136.0", "", ""));
        assertNull(e.getMessage());
    }

    @Test
    public void anotherItemWithNoCodeDoesNotStopTheResult() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM test", null, "NA");
        kit.existingReport(pi);
        assertTrue(kit.lims.addResultToReport("100", "NA", "136.0", "", ""));
        assertEquals(136.0, ResultTestKit.valueOf(kit.storedReports.get(0), "NA").getDoubleValue());
        assertNull(kit.storedReports.get(0).getPatientReportItemValues().get(0).getStrValue());
    }

    @Test
    public void anotherImageItemWithNoCodeDoesNotStopTheResult() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM test", null, "NA");
        pi.getInvestigation().getReportItems().get(0).setIxItemType(com.divudi.core.data.InvestigationItemType.ReportImage);
        kit.existingReport(pi);
        assertTrue(kit.lims.addResultToReport("100", "NA", "136.0", "", ""));
        assertEquals(136.0, ResultTestKit.valueOf(kit.storedReports.get(0), "NA").getDoubleValue());
    }

    @Test
    public void theCodeOfTheTestIsUsedWhenTheResultCodeIsEmpty() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM test", "na");
        pi.getInvestigation().getReportItems().get(0).setResultCode(" ");
        kit.existingReport(pi);
        assertTrue(kit.lims.addResultToReport("100", "NA", "136.0", "", ""));
        assertEquals("136.0", kit.storedReports.get(0).getPatientReportItemValues().get(0).getStrValue());
    }
}
