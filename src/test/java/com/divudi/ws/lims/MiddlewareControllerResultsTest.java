package com.divudi.ws.lims;

import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientReportItemValue;
import com.divudi.core.facade.PatientReportItemValueFacade;
import javax.ws.rs.core.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class MiddlewareControllerResultsTest {

    private ResultTestKit kit;
    private MiddlewareController mw;

    @BeforeEach
    void setUp() {
        FakeJaxRs.install();
        kit = new ResultTestKit();
        mw = new MiddlewareController();
        ResultTestKit.set(mw, "apiUserAuthenticationService", kit.auth);
        ResultTestKit.set(mw, "limsMiddlewareController", kit.lims);
    }

    private static String json(String analyzer, String password, String records) {
        return "{\"middlewareSettings\":{\"analyzerDetails\":{\"analyzerName\":\"" + analyzer + "\"},"
                + "\"limsSettings\":{\"username\":\"mwsim\",\"password\":\"" + password + "\"}},"
                + "\"resultsRecords\":" + records + "}";
    }

    private static String record(String sampleId, String code, String value) {
        return "{\"frameNumber\":0,\"testCode\":\"" + code + "\",\"resultValue\":0.0,\"resultValueString\":\""
                + value + "\",\"resultUnits\":\"u\",\"sampleId\":\"" + sampleId + "\"}";
    }

    private PatientReport onlyReport() {
        assertEquals(1, kit.storedReports.size());
        return kit.storedReports.get(0);
    }

    @Test
    public void fourTypesThatSavedNothingNowSaveAndKeepTheirAnswer() {
        String[][] types = {
            {"Dimension_Clinical_Chemistry_System", "{\"status\":\"Dimension Clinical Chemistry System processed successfully.\"}"},
            {"Gallery_Indiko", "{\"status\":\"Gallery Indiko processed successfully.\"}"},
            {"Celltac_MEK", "{\"status\":\"Celltac MEK processed successfully.\"}"},
            {"BA400", "{\"status\":\"BA400 processed successfully.\"}"}
        };
        for (String[] t : types) {
            kit = new ResultTestKit();
            ResultTestKit.set(mw, "limsMiddlewareController", kit.lims);
            ResultTestKit.set(mw, "apiUserAuthenticationService", kit.auth);
            kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "GLU"));
            Response r = mw.receivePatientResults(json(t[0], "secret", "[" + record("100", "GLU", "98.4") + "]"));
            assertEquals(200, r.getStatus(), t[0]);
            assertEquals(t[1], r.getEntity(), t[0]);
            assertEquals("98.4", ResultTestKit.valueOf(kit.storedReports.get(0), "GLU").getStrValue(), t[0]);
            assertEquals(98.4, ResultTestKit.valueOf(kit.storedReports.get(0), "GLU").getDoubleValue(), t[0]);
        }
    }

    @Test
    public void resultThatCannotBeSavedStillGivesTheSuccessAnswerOfTheType() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "GLU"));
        Response r = mw.receivePatientResults(json("BA400", "secret", "[" + record("999", "GLU", "98.4") + "]"));
        assertEquals(200, r.getStatus());
        assertEquals("{\"status\":\"BA400 processed successfully.\"}", r.getEntity());
    }

    @Test
    public void typesThatSavedNothingAnswerAsBeforeForEmptyAndNullRecords() {
        for (String records : new String[]{"[]", "null", "[null]"}) {
            Response r = mw.receivePatientResults(json("Gallery_Indiko", "secret", records));
            assertEquals(200, r.getStatus(), records);
            assertEquals("{\"status\":\"Gallery Indiko processed successfully.\"}", r.getEntity(), records);
        }
    }

    @Test
    public void wrongLoginStillGives401() {
        Response r = mw.receivePatientResults(json("BA400", "wrong", "[]"));
        assertEquals(401, r.getStatus());
    }

    @Test
    public void commonTypeKeepsItsAnswerWithDetails() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "NA"));
        Response r = mw.receivePatientResults(json("HumaLyte", "secret", "[" + record("100", "NA", "136.0") + "]"));
        assertEquals(200, r.getStatus());
        String body = (String) r.getEntity();
        assertTrue(body.startsWith("{\"status\":\"Results Plus processed with details.\", \"details\":[{"), body);
        assertTrue(body.contains("\"status\":\"Success\""), body);
    }

    @Test
    public void reportMadeByTestResultsHasCreaterAndDataEntryPlace() {
        kit.addInvestigation(1L, "MWSIM test", "NA");
        Response r = mw.receivePatientResults(json("HumaLyte", "secret", "[" + record("100", "NA", "136.0") + "]"));
        assertEquals(200, r.getStatus());
        PatientReport report = onlyReport();
        assertSame(kit.user, report.getCreater());
        assertSame(kit.department, report.getDataEntryDepartment());
        assertSame(kit.institution, report.getDataEntryInstitution());
    }

    @Test
    public void textResultHasNoNumericValue() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "HIV"));
        mw.receivePatientResults(json("HumaLyte", "secret", "[" + record("100", "HIV", "Positive") + "]"));
        PatientReportItemValue v = ResultTestKit.valueOf(kit.storedReports.get(0), "HIV");
        assertEquals("Positive", v.getStrValue());
        assertNull(v.getDoubleValue());
    }

    @Test
    public void serverFaultGives500WithTheOriginalMessageAndEarlierRecordsStaySaved() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM test", "NA", "K");
        kit.existingReport(pi);
        int[] calls = {0};
        ResultTestKit.set(kit.lims, "patientReportItemValueFacade", new PatientReportItemValueFacade() {
            @Override
            public void create(PatientReportItemValue entity) {
                if (++calls[0] == 2) {
                    throw new NullPointerException();
                }
            }

            @Override
            public void edit(PatientReportItemValue entity) {
                create(entity);
            }
        });
        Response r = mw.receivePatientResults(json("HumaLyte", "secret",
                "[" + record("100", "NA", "136.0") + "," + record("100", "K", "4.1") + "]"));
        assertEquals(500, r.getStatus());
        assertEquals("{\"status\":\"error\",\"message\":\"An error occurred while processing results: null\"}", r.getEntity());
        // one locked transaction for each record
        assertEquals(2, kit.service.lockCalls);
        assertEquals("136.0", ResultTestKit.valueOf(kit.storedReports.get(0), "NA").getStrValue());
    }

    @Test
    public void serverFaultOfATypeThatSavedNothingBeforeGives500() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "GLU"));
        ResultTestKit.set(kit.lims, "patientReportItemValueFacade", new PatientReportItemValueFacade() {
            @Override
            public void create(PatientReportItemValue entity) {
                throw new NullPointerException();
            }

            @Override
            public void edit(PatientReportItemValue entity) {
                throw new NullPointerException();
            }
        });
        Response r = mw.receivePatientResults(json("BA400", "secret", "[" + record("100", "GLU", "98.4") + "]"));
        assertEquals(500, r.getStatus());
    }

    private void faultForTheFirstValue() {
        int[] calls = {0};
        ResultTestKit.set(kit.lims, "patientReportItemValueFacade", new PatientReportItemValueFacade() {
            @Override
            public void create(PatientReportItemValue entity) {
                calls[0]++;
                if (calls[0] != 2) {
                    throw new IllegalStateException("fault " + calls[0]);
                }
            }

            @Override
            public void edit(PatientReportItemValue entity) {
                create(entity);
            }
        });
    }

    @Test
    public void afterAServerFaultTheLaterResultsAreStillTriedAndTheFirstFaultIsAnswered() {
        for (String type : new String[]{"BA400", "Dimension_Clinical_Chemistry_System", "Gallery_Indiko", "Celltac_MEK"}) {
            kit = new ResultTestKit();
            ResultTestKit.set(mw, "limsMiddlewareController", kit.lims);
            ResultTestKit.set(mw, "apiUserAuthenticationService", kit.auth);
            kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "NA", "K", "CL"));
            faultForTheFirstValue();
            Response r = mw.receivePatientResults(json(type, "secret", "[" + record("100", "NA", "136.0") + ","
                    + record("100", "K", "4.1") + "," + record("100", "CL", "99") + "]"));
            assertEquals(500, r.getStatus(), type);
            assertEquals("{\"status\":\"error\",\"message\":\"An error occurred while processing results: fault 1\"}",
                    r.getEntity(), type);
            assertEquals(3, kit.service.lockCalls, type);
            assertEquals("4.1", ResultTestKit.valueOf(kit.storedReports.get(0), "K").getStrValue(), type);
        }
    }

    private void faultOnTheValueCalls(int... faultCalls) {
        int[] calls = {0};
        ResultTestKit.set(kit.lims, "patientReportItemValueFacade", new PatientReportItemValueFacade() {
            @Override
            public void create(PatientReportItemValue entity) {
                calls[0]++;
                for (int c : faultCalls) {
                    if (c == calls[0]) {
                        throw new IllegalStateException("fault " + calls[0]);
                    }
                }
            }

            @Override
            public void edit(PatientReportItemValue entity) {
                create(entity);
            }
        });
    }

    private static final String THREE = "[" + record("100", "NA", "136.0") + ","
            + record("100", "K", "4.1") + "," + record("100", "CL", "99") + "]";

    @Test
    public void commonPathTriesTheLaterResultsAfterAFaultAndAnswersTheSameError() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "NA", "K", "CL"));
        faultOnTheValueCalls(2);
        Response r = mw.receivePatientResults(json("HumaLyte", "secret", THREE));
        assertEquals(500, r.getStatus());
        assertEquals("{\"status\":\"error\",\"message\":\"An error occurred while processing results: fault 2\"}", r.getEntity());
        assertEquals(3, kit.service.lockCalls);
        assertEquals("136.0", ResultTestKit.valueOf(kit.storedReports.get(0), "NA").getStrValue());
        assertEquals("99", ResultTestKit.valueOf(kit.storedReports.get(0), "CL").getStrValue());
    }

    @Test
    public void commonPathAnswersTheFirstFaultWhenTwoResultsFault() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "NA", "K", "CL"));
        faultOnTheValueCalls(1, 3);
        Response r = mw.receivePatientResults(json("HumaLyte", "secret", THREE));
        assertEquals(500, r.getStatus());
        assertEquals("{\"status\":\"error\",\"message\":\"An error occurred while processing results: fault 1\"}", r.getEntity());
        assertEquals(3, kit.service.lockCalls);
        assertEquals("4.1", ResultTestKit.valueOf(kit.storedReports.get(0), "K").getStrValue());
    }

    @Test
    public void commonPathWithoutFaultGivesAllRecordsAsSuccess() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "NA", "K", "CL"));
        Response r = mw.receivePatientResults(json("HumaLyte", "secret", THREE));
        assertEquals(200, r.getStatus());
        String body = (String) r.getEntity();
        assertTrue(body.startsWith("{\"status\":\"Results Plus processed with details.\", \"details\":[{"), body);
        assertEquals(3, body.split("\"status\":\"Success\"", -1).length - 1, body);
        assertFalse(body.contains("Failure"), body);
    }

    @Test
    public void commonPathRefusedResultIsFailureAndAnswerStaysOk() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "NA"));
        Response r = mw.receivePatientResults(json("HumaLyte", "secret",
                "[" + record("999", "NA", "136.0") + "," + record("100", "NA", "136.0") + "]"));
        assertEquals(200, r.getStatus());
        String body = (String) r.getEntity();
        assertTrue(body.startsWith("{\"status\":\"Results Plus processed with details.\", \"details\":[{"), body);
        assertEquals(1, body.split("\"status\":\"Failure\"", -1).length - 1, body);
        assertEquals(1, body.split("\"status\":\"Success\"", -1).length - 1, body);
    }

    @Test
    public void commonPathNullRecordStillTriesTheLaterRecordsThenGives500() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "NA"));
        Response r = mw.receivePatientResults(json("HumaLyte", "secret",
                "[null," + record("100", "NA", "136.0") + "]"));
        assertEquals(500, r.getStatus());
        assertEquals("136.0", ResultTestKit.valueOf(kit.storedReports.get(0), "NA").getStrValue());
    }

    @Test
    public void commonPathNullResultsListGives500() {
        Response r = mw.receivePatientResults(json("HumaLyte", "secret", "null"));
        assertEquals(500, r.getStatus());
    }
}
