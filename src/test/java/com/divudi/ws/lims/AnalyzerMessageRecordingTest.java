package com.divudi.ws.lims;

import com.divudi.bean.common.DepartmentController;
import com.divudi.bean.common.DepartmentMachineController;
import com.divudi.bean.lab.MachineController;
import com.divudi.core.data.lab.AnalyzerMessageStatus;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.lab.AnalyzerMessage;
import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReportItemValue;
import com.divudi.core.facade.PatientReportItemValueFacade;
import com.divudi.service.lab.MessageStoreKit;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javax.ws.rs.core.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The raw message row (issue 27236) on every address that receives results:
 * the row, its status and counts, the text without login data, and the
 * rule that the row never changes a result or an answer.
 */
public class AnalyzerMessageRecordingTest {

    private static final String LOGIN_SECRET = "secret";
    private static final String BASIC = basic("mwsim", LOGIN_SECRET);

    private ResultTestKit kit;
    private MessageStoreKit store;
    private MiddlewareController mw;

    private static String basic(String user, String password) {
        return "Basic " + Base64.getEncoder().encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    @BeforeEach
    void setUp() {
        FakeJaxRs.install();
        build();
    }

    private void build() {
        kit = new ResultTestKit();
        store = new MessageStoreKit();
        mw = new MiddlewareController();
        ResultTestKit.set(mw, "apiUserAuthenticationService", kit.auth);
        ResultTestKit.set(mw, "limsMiddlewareController", kit.lims);
        ResultTestKit.set(mw, "analyzerMessageRecorder", store.recorder);
        ResultTestKit.set(kit.lims, "analyzerMessageRecorder", store.recorder);
    }

    // ------------------------------------------------------------ test_results

    private static String bundle(String analyzer, String password, String records) {
        return "{\"middlewareSettings\":{\"analyzerDetails\":{\"analyzerName\":\"" + analyzer
                + "\",\"analyzerId\":\"7\",\"departmentAnalyzerId\":\"9\",\"serialNumber\":\"SN1\"},"
                + "\"limsSettings\":{\"limsServerBaseUrl\":\"http://lims.example.invalid/api\",\"username\":\"mwsim\",\"password\":\"" + password + "\"}},"
                + "\"patientRecord\":{\"patientName\":\"MWSIM Patient\"},"
                + "\"resultsRecords\":" + records + "}";
    }

    private static String record(String sampleId, String code, String value) {
        return record(sampleId, code, value, null);
    }

    private static String record(String sampleId, String code, String value, String time) {
        return "{\"frameNumber\":0,\"testCode\":\"" + code + "\",\"resultValue\":0.0,\"resultValueString\":\""
                + value + "\",\"resultUnits\":\"u\",\"sampleId\":\"" + sampleId + "\""
                + (time == null ? "" : ",\"resultDateTime\":\"" + time + "\"") + "}";
    }

    private Response sendResults(String analyzer, String records) {
        return mw.receivePatientResults(bundle(analyzer, LOGIN_SECRET, records));
    }

    @Test
    public void everyAnalyzerTypeOfTestResultsMakesOneRowWithTheSameAnswer() {
        String[] types = {"Dimension_Clinical_Chemistry_System", "Gallery_Indiko", "Celltac_MEK", "BA400", "HumaLyte"};
        for (String type : types) {
            build();
            kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "GLU"));
            Response r = sendResults(type, "[" + record("100", "GLU", "98.4") + "]");
            assertEquals(200, r.getStatus(), type);
            AnalyzerMessage m = store.only();
            assertEquals("middleware/test_results", m.getEndpoint(), type);
            assertSame(kit.user, m.getWebUser(), type);
            assertEquals(AnalyzerMessageStatus.PROCESSED, m.getStatus(), type);
            assertEquals(1, m.getResultCount(), type);
            assertEquals(1, m.getSavedCount(), type);
            assertNull(m.getErrorText(), type);
            assertEquals(type + " / 7 / 9 / SN1", m.getAnalyzerText().replace("HumaLyte", type));
            assertSame(store.departmentMachine, m.getDepartmentMachine(), type);
            assertSame(store.machine, m.getMachine(), type);
            assertEquals(64, m.getContentHash().length());
        }
    }

    @Test
    public void storedTextOfTestResultsHasNoLoginDataUrlOrPatientRecord() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "GLU"));
        sendResults("BA400", "[" + record("100", "GLU", "98.4") + "]");
        String body = store.only().getMessage();
        assertNotNull(body);
        for (String s : new String[]{"mwsim", LOGIN_SECRET, "example.invalid", "MWSIM Patient", "password", "username"}) {
            assertFalse(body.contains(s), s + " in " + body);
        }
        assertTrue(body.contains("\"testCode\":\"GLU\""), body);
    }

    @Test
    public void imageValueIsStoredAsHashAndSizeOnly() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "GLU"));
        String image = "^Image^BMP^Base64^" + "QUJD".repeat(40);
        sendResults("HumaLyte", "[" + record("100", "GLU", image) + "]");
        String body = store.only().getMessage();
        assertFalse(body.contains("QUJDQUJD"), body);
        assertTrue(body.contains("[image sha256="), body);
        assertTrue(body.contains("size=" + image.length() + "]"), body);
    }

    @Test
    public void statusIsProcessedForAllPartialForSomeAndFailedForNone() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "NA", "K"));
        sendResults("HumaLyte", "[" + record("100", "NA", "136") + "," + record("100", "K", "4.1") + "]");
        assertEquals(AnalyzerMessageStatus.PROCESSED, store.statusOf(0));
        assertEquals(2, store.rows.get(0).getResultCount());
        assertEquals(2, store.rows.get(0).getSavedCount());

        sendResults("HumaLyte", "[" + record("100", "NA", "137") + "," + record("999", "K", "4.2") + "]");
        AnalyzerMessage some = store.rows.get(1);
        assertEquals(AnalyzerMessageStatus.PARTIAL, some.getStatus());
        assertEquals(2, some.getResultCount());
        assertEquals(1, some.getSavedCount());
        assertEquals("Not saved: 1 of 2", some.getErrorText());

        sendResults("HumaLyte", "[" + record("999", "NA", "138") + "]");
        AnalyzerMessage none = store.rows.get(2);
        assertEquals(AnalyzerMessageStatus.FAILED, none.getStatus());
        assertEquals(0, none.getSavedCount());
        assertEquals("Not saved: 1 of 1", none.getErrorText());
    }

    @Test
    public void statusAfterAFaultIsPartialWhenSomethingWasSavedAndFailedWhenNot() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "NA", "K"));
        int[] calls = {0};
        ResultTestKit.set(kit.lims, "patientReportItemValueFacade", new PatientReportItemValueFacade() {
            @Override
            public void create(PatientReportItemValue entity) {
                if (++calls[0] == 2) {
                    throw new NullPointerException("value of 'Jane Doe' 1234567");
                }
            }

            @Override
            public void edit(PatientReportItemValue entity) {
                create(entity);
            }
        });
        Response r = sendResults("HumaLyte", "[" + record("100", "NA", "136") + "," + record("100", "K", "4.1") + "]");
        assertEquals(500, r.getStatus(), "the answer is as before");
        AnalyzerMessage m = store.only();
        assertEquals(AnalyzerMessageStatus.PARTIAL, m.getStatus());
        assertEquals(2, m.getResultCount());
        assertEquals(1, m.getSavedCount());
        assertTrue(m.getErrorText().startsWith("NullPointerException"), m.getErrorText());
        assertFalse(m.getErrorText().contains("Jane"), m.getErrorText());
        assertFalse(m.getErrorText().contains("1234567"), m.getErrorText());

        calls[0] = 1; // the first save of the next message fails
        sendResults("HumaLyte", "[" + record("100", "NA", "136") + "]");
        assertEquals(AnalyzerMessageStatus.FAILED, store.statusOf(1));
        assertEquals(0, store.rows.get(1).getSavedCount());
    }

    @Test
    public void anEmptyElementCountsAsAResultThatIsNotSaved() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "NA", "K"));
        Response r = sendResults("HumaLyte", "[" + record("100", "NA", "136") + ",null," + record("100", "K", "4.1") + "]");
        assertEquals(500, r.getStatus(), "the answer is as before");
        AnalyzerMessage m = store.only();
        assertEquals(AnalyzerMessageStatus.PARTIAL, m.getStatus());
        assertEquals(3, m.getResultCount());
        assertEquals(2, m.getSavedCount());
        assertTrue(m.getErrorText().startsWith("NullPointerException"), m.getErrorText());
    }

    @Test
    public void wrongLoginOrUnreadableBodyMakesNoRow() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "GLU"));
        assertEquals(401, mw.receivePatientResults(bundle("BA400", "wrong", "[]")).getStatus());
        assertEquals(400, mw.receivePatientResults("null").getStatus());
        assertEquals(500, mw.receivePatientResults("{not json").getStatus());
        assertEquals(500, mw.receivePatientResults("{\"resultsRecords\":[]}").getStatus());
        assertTrue(store.rows.isEmpty());
    }

    @Test
    public void unsupportedAnalyzerNameKeepsItsAnswerAndMakesAFailedRow() {
        Response r = sendResults("NoSuchAnalyzer", "[]");
        assertEquals(500, r.getStatus());
        assertEquals(AnalyzerMessageStatus.FAILED, store.only().getStatus());
        assertTrue(store.only().getErrorText().startsWith("IllegalArgumentException"), store.only().getErrorText());
    }

    @Test
    public void sameMessageAgainIsMarkedDuplicateAndIsProcessedAsBefore() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "GLU"));
        String message = "[" + record("100", "GLU", "98.4", "20260101120000") + "]";
        Response first = sendResults("BA400", message);
        int editsAfterFirst = kit.editedValues.size();
        Response second = sendResults("BA400", message);
        assertEquals(first.getEntity(), second.getEntity());
        assertEquals(2, store.rows.size());
        assertEquals(AnalyzerMessageStatus.PROCESSED, store.statusOf(0));
        assertEquals(AnalyzerMessageStatus.DUPLICATE, store.statusOf(1));
        assertSame(store.rows.get(0), store.rows.get(1).getDuplicateOf());
        assertTrue(store.rows.get(1).isTrustedTime());
        // the second message was processed in the same way as the first
        assertEquals(editsAfterFirst * 2, kit.editedValues.size());
        assertEquals("98.4", ResultTestKit.valueOf(kit.storedReports.get(0), "GLU").getStrValue());
    }

    @Test
    public void duplicateWithoutResultTimeNeedsTheEarlierMessageInsideTheWindow() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "GLU"));
        String message = "[" + record("100", "GLU", "98.4") + "]";
        sendResults("BA400", message);
        store.rows.get(0).setReceivedAt(new java.util.Date(System.currentTimeMillis() - 11 * 60_000L));
        sendResults("BA400", message);
        assertEquals(AnalyzerMessageStatus.PROCESSED, store.statusOf(1), "outside the window: a real repeat");
        assertNull(store.rows.get(1).getDuplicateOf());
        sendResults("BA400", message);
        assertEquals(AnalyzerMessageStatus.DUPLICATE, store.statusOf(2), "inside the window");
    }

    @Test
    public void aFailingMessageSaveDoesNotChangeTheResultOrTheAnswer() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "GLU"));
        Response expected = sendResults("HumaLyte", "[" + record("100", "GLU", "98.4") + "]");
        String valueBefore = ResultTestKit.valueOf(kit.storedReports.get(0), "GLU").getStrValue();

        build();
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "GLU"));
        store.failCreate = true;
        Response r = sendResults("HumaLyte", "[" + record("100", "GLU", "98.4") + "]");
        assertEquals(expected.getStatus(), r.getStatus());
        assertEquals(expected.getEntity(), r.getEntity());
        assertEquals(valueBefore, ResultTestKit.valueOf(kit.storedReports.get(0), "GLU").getStrValue());
        assertTrue(store.rows.isEmpty());
    }

    @Test
    public void aFailingFinishDoesNotChangeTheResultOrTheAnswer() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "GLU"));
        store.failEdit = true;
        Response r = sendResults("BA400", "[" + record("100", "GLU", "98.4") + "]");
        assertEquals(200, r.getStatus());
        assertEquals("{\"status\":\"BA400 processed successfully.\"}", r.getEntity());
        assertEquals("98.4", ResultTestKit.valueOf(kit.storedReports.get(0), "GLU").getStrValue());
    }

    @Test
    public void withoutAnyRecorderTheEndpointsWorkAsBefore() {
        ResultTestKit.set(mw, "analyzerMessageRecorder", null);
        ResultTestKit.set(kit.lims, "analyzerMessageRecorder", null);
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "GLU"));
        assertEquals(200, sendResults("BA400", "[" + record("100", "GLU", "98.4") + "]").getStatus());
        assertEquals("98.4", ResultTestKit.valueOf(kit.storedReports.get(0), "GLU").getStrValue());
    }

    // ------------------------------------------------------------- observation

    private Machine analyzer() {
        return store.machine;
    }

    private void fakeLookups() {
        Department dept = kit.department;
        DepartmentMachine dm = store.departmentMachine;
        dm.setDepartment(dept);
        dm.setMachine(store.machine);
        ResultTestKit.set(kit.lims, "departmentController", new DepartmentController() {
            @Override
            public Department findDepartment(String strId) {
                return dept;
            }
        });
        ResultTestKit.set(kit.lims, "machineController", new MachineController() {
            @Override
            public Machine findMachine(String strId) {
                return analyzer();
            }
        });
        ResultTestKit.set(kit.lims, "departmentMachineController", new DepartmentMachineController() {
            @Override
            public DepartmentMachine findDepartmentMachine(String strId) {
                return dm;
            }
        });
    }

    private static String observation(String value) {
        return "{\"sampleId\":\"100\",\"analyzerName\":\"BioRadD10\",\"analyzerId\":\"7\",\"departmentId\":\"3\","
                + "\"departmentAnalyzerId\":\"9\",\"observationValueCodingSystem\":\"http://loinc.org\","
                + "\"observationValueCode\":\"4548-4\",\"observationValue\":\"" + value + "\","
                + "\"issuedDate\":\"2026-01-01T10:00:00\",\"username\":\"mwsim\",\"password\":\"secret\"}";
    }

    private PatientInvestigation observationInvestigation() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM a1c", "A1C");
        pi.getInvestigation().setMachine(store.machine);
        pi.getInvestigation().getReportItems().get(0).setValueCodeSystem("http://loinc.org");
        pi.getInvestigation().getReportItems().get(0).setValueCode("4548-4");
        return pi;
    }

    @Test
    public void observationMakesOneRowWithoutUsernameAndPassword() {
        observationInvestigation();
        fakeLookups();
        Response r = kit.lims.receiveObservation(observation("5.6"));
        assertEquals(201, r.getStatus());
        assertEquals("Results Added Successfully for Sample ID : 100", r.getEntity());
        AnalyzerMessage m = store.only();
        assertEquals("limsmw/observation", m.getEndpoint());
        assertEquals(AnalyzerMessageStatus.PROCESSED, m.getStatus());
        assertEquals(1, m.getResultCount());
        assertEquals(1, m.getSavedCount());
        assertFalse(m.getMessage().contains("mwsim"), m.getMessage());
        assertFalse(m.getMessage().contains("secret"), m.getMessage());
        assertTrue(m.getMessage().contains("\"observationValue\":\"5.6\""), m.getMessage());
        assertSame(store.departmentMachine, m.getDepartmentMachine());
        assertSame(store.machine, m.getMachine());
    }

    @Test
    public void observationHashIgnoresTheIssuedDateAndASecondOneIsADuplicateThatIsStillProcessed() {
        observationInvestigation();
        fakeLookups();
        kit.lims.receiveObservation(observation("5.6"));
        int edits = kit.editedValues.size();
        Response r = kit.lims.receiveObservation(observation("5.6").replace("10:00:00", "10:05:00"));
        assertEquals(201, r.getStatus());
        assertEquals(AnalyzerMessageStatus.DUPLICATE, store.statusOf(1));
        assertEquals(edits * 2, kit.editedValues.size());
    }

    @Test
    public void observationThatIsNotSavedGivesFailedRowAndTheSameAnswer() {
        observationInvestigation();
        fakeLookups();
        Response unknownCode = kit.lims.receiveObservation(observation("5.6").replace("4548-4", "0000-0"));
        assertEquals(417, unknownCode.getStatus());
        assertEquals(AnalyzerMessageStatus.FAILED, store.statusOf(0));
        assertEquals("Not saved: status 417", store.rows.get(0).getErrorText());

        // the 400 for a text value comes before the login check: a known user makes a FAILED row
        Response text = kit.lims.receiveObservation(observation("Positive"));
        assertEquals(400, text.getStatus());
        assertEquals("Invalid observation value: Positive", text.getEntity());
        assertEquals(AnalyzerMessageStatus.FAILED, store.statusOf(1));
        assertFalse(store.rows.get(1).getMessage().contains("secret"));
    }

    @Test
    public void observationWithWrongLoginOrBrokenJsonMakesNoRow() {
        observationInvestigation();
        fakeLookups();
        assertEquals(401, kit.lims.receiveObservation(observation("5.6").replace("\"secret\"", "\"bad\"")).getStatus());
        assertEquals(400, kit.lims.receiveObservation(observation("Positive").replace("\"secret\"", "\"bad\"")).getStatus());
        assertEquals(500, kit.lims.receiveObservation("{broken").getStatus());
        assertTrue(store.rows.isEmpty());
    }

    // ------------------------------------------------------------------ sysmex

    private static String sysmexMessage() {
        return "H|\\^&|||XN\r"
                + "O|1||^^100|\r"
                + "R|1|^^^^WBC|7.5|\r"
                + "R|2|^^^^HGB|13.2|\r"
                + "L|1|N\r";
    }

    @Test
    public void sysmexMessageMakesOneProcessedRowAndTheHeaderLoginIsNotStored() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM test", "WBC", "HGB");
        pi.getInvestigation().setMachine(store.machine);
        Response r = kit.lims.receiveSysmexMessage(sysmexMessage(), BASIC);
        assertEquals(200, r.getStatus());
        AnalyzerMessage m = store.only();
        assertEquals("limsmw/sysmex", m.getEndpoint());
        assertEquals(AnalyzerMessageStatus.PROCESSED, m.getStatus());
        assertEquals(1, m.getSavedCount());
        assertEquals(sysmexMessage(), m.getMessage());
    }

    @Test
    public void sysmexMessageThatSavesNothingIsFailedAndWrongLoginMakesNoRow() {
        // no investigation for the sample
        Response r = kit.lims.receiveSysmexMessage(sysmexMessage(), BASIC);
        assertEquals(200, r.getStatus());
        assertEquals(AnalyzerMessageStatus.FAILED, store.statusOf(0));
        assertEquals("Not saved: 1 of 1", store.rows.get(0).getErrorText());
        assertEquals(401, kit.lims.receiveSysmexMessage(sysmexMessage(), basic("mwsim", "bad")).getStatus());
        assertEquals(401, kit.lims.receiveSysmexMessage(sysmexMessage(), null).getStatus());
        assertEquals(1, store.rows.size());
    }

    @Test
    public void sysmexMessageThatWritesNoValueIsFailed() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM test", "WBC", "HGB");
        pi.getInvestigation().setMachine(store.machine);
        String blank = "H|\\^&|||XN\rO|1||^^100|\rR|1|^^^^WBC| |\rR|2|^^^^HGB| |\rL|1|N\r";
        assertEquals(200, kit.lims.receiveSysmexMessage(blank, BASIC).getStatus());
        assertEquals(AnalyzerMessageStatus.FAILED, store.only().getStatus());
        assertEquals(0, store.only().getSavedCount());
        assertEquals("No value of the message was saved", store.only().getErrorText());
        // a message with a value is processed again with a fresh count
        kit.lims.receiveSysmexMessage(sysmexMessage(), BASIC);
        assertEquals(AnalyzerMessageStatus.PROCESSED, store.statusOf(1));
    }

    @Test
    public void sysmexFaultKeepsTheFaultAndMakesAFailedRow() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM test", "WBC", "PLT");
        pi.getInvestigation().setMachine(store.machine);
        assertThrows(NullPointerException.class, () -> kit.lims.receiveSysmexMessage(sysmexMessage(), BASIC));
        assertEquals(AnalyzerMessageStatus.FAILED, store.only().getStatus());
        assertEquals("NullPointerException", store.only().getErrorText());
    }

    // ------------------------------------------------- limsProcessAnalyzerMessage

    private static String hl7(String type, String sample) {
        return "MSH|^~\\&|HumaLyte|LAB1|oHIMS|HOSP|20260101120000||" + type + "|C1|P|2.5\r"
                + "SPM|1|" + sample + "\r"
                + "OBX|1|NM|NA^Sodium||136|mmol/L|||||F||||X\r";
    }

    private static String wrap(String message) {
        return "{\"message\":\"" + Base64.getEncoder().encodeToString(message.getBytes(StandardCharsets.UTF_8)) + "\"}";
    }

    @Test
    public void oulR22MakesOneRowOfTheDecodedTextWithoutLoginData() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "NA"));
        Response r = kit.lims.limsProcessAnalyzerMessage(wrap(hl7("OUL^R22^OUL_R22", "100")), BASIC);
        assertEquals(200, r.getStatus());
        AnalyzerMessage m = store.only();
        assertEquals("limsmw/limsProcessAnalyzerMessage", m.getEndpoint());
        assertEquals("OUL^R22^OUL_R22", m.getMessageType());
        assertEquals("C1", m.getMessageId());
        assertEquals("HumaLyte / LAB1", m.getAnalyzerText());
        assertEquals(AnalyzerMessageStatus.PROCESSED, m.getStatus());
        assertEquals(1, m.getResultCount());
        assertEquals(1, m.getSavedCount());
        assertEquals(hl7("OUL^R22^OUL_R22", "100").replace("\r", "\r").trim(), m.getMessage().trim());
        assertFalse(m.getMessage().contains("secret"));
        assertEquals("136", ResultTestKit.valueOf(kit.storedReports.get(0), "NA").getStrValue());
    }

    @Test
    public void oulR22WithUnknownSampleIsFailedAndWithSomeMissingIsPartial() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "NA"));
        kit.lims.limsProcessAnalyzerMessage(wrap(hl7("OUL^R22", "999")), BASIC);
        assertEquals(AnalyzerMessageStatus.FAILED, store.statusOf(0));
        assertEquals("Not saved: 1 of 1", store.rows.get(0).getErrorText());

        String two = hl7("OUL^R22", "100") + "OBX|2|NM|ZZ^Nothing||1|u|||||F||||X\r";
        kit.lims.limsProcessAnalyzerMessage(wrap(two), BASIC);
        assertEquals(AnalyzerMessageStatus.PARTIAL, store.statusOf(1));
        assertEquals(2, store.rows.get(1).getResultCount());
        assertEquals(1, store.rows.get(1).getSavedCount());
    }

    @Test
    public void queriesAndOrderMessagesAreNotSaved() {
        for (String type : new String[]{"QBP^Q11^QBP_Q11", "OML^O33^OML_O33", "ORL^O34ORL_O34", "ORL^O34^ORL_O34"}) {
            try {
                kit.lims.limsProcessAnalyzerMessage(wrap(hl7(type, "100")), BASIC);
            } catch (RuntimeException ignored) {
                // the query path needs a department: not the point of this test
            }
        }
        assertTrue(store.rows.isEmpty());
    }

    @Test
    public void otherMessageTypeMakesAFailedRowAndTheAnswerOfToday() {
        Response r = kit.lims.limsProcessAnalyzerMessage(wrap(hl7("ADT^A01", "100")), BASIC);
        assertEquals(200, r.getStatus());
        String answer = new String(Base64.getDecoder().decode(new org.json.JSONObject((String) r.getEntity()).getString("result")), StandardCharsets.UTF_8);
        assertEquals("Can not handle this message type > ADT^A01", answer);
        assertEquals(AnalyzerMessageStatus.FAILED, store.only().getStatus());
        assertEquals("Unknown message type", store.only().getErrorText());
    }

    @Test
    public void astmMessageIsSavedAsOneResult() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM test", "WBC", "HGB");
        pi.getInvestigation().setMachine(store.machine);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 31; i++) {
            b.append(' ');
        }
        b.append(String.format("%15s", "100")).append("007500");
        for (int i = 0; i < 12; i++) {
            b.append("00500");
        }
        Response r = kit.lims.limsProcessAnalyzerMessage(wrap(b.toString()), BASIC);
        assertEquals(200, r.getStatus());
        AnalyzerMessage m = store.only();
        assertEquals("ASTM", m.getMessageType());
        assertEquals(AnalyzerMessageStatus.PROCESSED, m.getStatus());
        assertEquals(b.toString(), m.getMessage());
    }

    @Test
    public void wrongLoginMakesNoRowAndBrokenBodyWithCorrectLoginMakesAFailedRowWithoutBody() {
        assertEquals(401, kit.lims.limsProcessAnalyzerMessage(wrap(hl7("OUL^R22", "100")), basic("mwsim", "bad")).getStatus());
        assertEquals(400, kit.lims.limsProcessAnalyzerMessage("{broken", basic("mwsim", "bad")).getStatus());
        assertEquals(400, kit.lims.limsProcessAnalyzerMessage("{broken", null).getStatus());
        assertTrue(store.rows.isEmpty());

        assertEquals(400, kit.lims.limsProcessAnalyzerMessage("{broken", BASIC).getStatus());
        AnalyzerMessage m = store.only();
        assertEquals(AnalyzerMessageStatus.FAILED, m.getStatus());
        assertNull(m.getMessage());
        assertNull(m.getContentHash());
        assertEquals("Body could not be read; size 7", m.getErrorText());
    }
}
