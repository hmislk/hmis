package com.divudi.ws.lims;

import com.divudi.core.entity.Item;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.util.UnsavedResultLog;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import javax.ws.rs.core.Response;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Every result that cannot be saved is written to the server log, one line
 * for each, and the answer of the address does not change.
 */
public class UnsavedResultLogWiringTest {

    private ResultTestKit kit;
    private MiddlewareController mw;
    private final List<String> lines = new ArrayList<>();
    private final Logger logger = Logger.getLogger(UnsavedResultLog.LOGGER_NAME);
    private Handler handler;

    @BeforeEach
    void setUp() {
        FakeJaxRs.install();
        kit = new ResultTestKit();
        mw = new MiddlewareController();
        ResultTestKit.set(mw, "apiUserAuthenticationService", kit.auth);
        ResultTestKit.set(mw, "limsMiddlewareController", kit.lims);
        handler = new Handler() {
            @Override
            public void publish(LogRecord r) {
                if (r.getLevel() == Level.WARNING) {
                    lines.add(r.getMessage());
                }
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        logger.addHandler(handler);
    }

    @AfterEach
    void tearDown() {
        logger.removeHandler(handler);
    }

    private static String json(String analyzer, String records) {
        return "{\"middlewareSettings\":{\"analyzerDetails\":{\"analyzerName\":\"" + analyzer + "\"},"
                + "\"limsSettings\":{\"username\":\"mwsim\",\"password\":\"secret\"}},\"resultsRecords\":" + records + "}";
    }

    private static String record(String sample, String code, String value) {
        return "{\"testCode\":\"" + code + "\",\"resultValueString\":\"" + value + "\",\"sampleId\":\"" + sample + "\"}";
    }

    private void oneLine(String... parts) {
        assertEquals(1, lines.size(), lines.toString());
        for (String part : parts) {
            assertTrue(lines.get(0).contains(part), lines.get(0) + " lacks " + part);
        }
    }

    @Test
    public void unknownSampleIsLogged() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "NA"));
        assertFalse(kit.lims.addResultToReport("999", "NA", "1", "", ""));
        oneLine("sample=999", "test=NA", "value=1");
    }

    @Test
    public void noMatchingTestCodeIsLogged() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "NA"));
        assertFalse(kit.lims.addResultToReport("100", "ZZ", "1", "", ""));
        oneLine("sample=100", "test=ZZ");
    }

    @Test
    public void noMatchingComponentIsLogged() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM test", "NA");
        kit.existingReport(pi);
        Item a = new Item();
        a.setId(1L);
        Item b = new Item();
        b.setId(2L);
        kit.sample.setInvestigationComponant(a);
        kit.components.get(0).setInvestigationComponant(a);
        pi.getInvestigation().getReportItems().get(0).setSampleComponent(b);
        pi.getInvestigation().getReportItems().get(0).setItem(null);
        assertFalse(kit.lims.addResultToReport("100", "NA", "1", "", ""));
        oneLine("sample=100", "test=NA");
    }

    @Test
    public void savedResultIsNotLogged() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "NA"));
        assertTrue(kit.lims.addResultToReport("100", "NA", "1", "", ""));
        assertTrue(lines.isEmpty());
    }

    @Test
    public void testResultsCommonPathLogsWithTheAnalyzerAndKeepsTheAnswer() {
        Response r = mw.receivePatientResults(json("HumaLyte", "[" + record("999", "NA", "136") + "]"));
        assertEquals(200, r.getStatus());
        assertTrue(((String) r.getEntity()).contains("\"status\":\"Failure\""));
        oneLine("source=HumaLyte", "sample=999", "test=NA", "value=136");
    }

    @Test
    public void formerStubTypeLogsOnceAndKeepsItsAnswer() {
        Response r = mw.receivePatientResults(json("BA400", "[" + record("999", "GLU", "98.4") + "]"));
        assertEquals(200, r.getStatus());
        assertEquals("{\"status\":\"BA400 processed successfully.\"}", r.getEntity());
        oneLine("source=BA400", "sample=999");
    }

    @Test
    public void linesCarryNoLoginDataAndNoControlCharacters() {
        mw.receivePatientResults(json("BA400", "[" + record("99\\n9", "G\\rLU", "9\\t8") + "]"));
        assertEquals(1, lines.size());
        assertFalse(lines.get(0).contains("secret"));
        assertFalse(lines.get(0).contains("mwsim"));
        assertFalse(lines.get(0).matches("(?s).*[\r\n\t].*"));
    }

    private void lookups() {
        ResultTestKit.set(kit.lims, "departmentController", new com.divudi.bean.common.DepartmentController() {
            @Override
            public com.divudi.core.entity.Department findDepartment(String s) {
                return kit.department;
            }
        });
        ResultTestKit.set(kit.lims, "machineController", new com.divudi.bean.lab.MachineController() {
            @Override
            public com.divudi.core.entity.lab.Machine findMachine(String s) {
                return new com.divudi.core.entity.lab.Machine();
            }
        });
        ResultTestKit.set(kit.lims, "departmentMachineController", new com.divudi.bean.common.DepartmentMachineController() {
            @Override
            public com.divudi.core.entity.lab.DepartmentMachine findDepartmentMachine(String s) {
                return new com.divudi.core.entity.lab.DepartmentMachine();
            }

            @Override
            public com.divudi.core.entity.lab.DepartmentMachine findDepartmentMachine(com.divudi.core.entity.Department d,
                    com.divudi.core.entity.lab.Machine m, boolean create) {
                return new com.divudi.core.entity.lab.DepartmentMachine();
            }
        });
    }

    @Test
    public void observationThatSavedNothingIsLoggedAndAnswersAsBefore() {
        // sample 100 has an investigation of another machine: nothing is added (417)
        kit.addInvestigation(1L, "MWSIM a1c", "A1C");
        lookups();
        String body = "{\"sampleId\":\"100\",\"analyzerName\":\"BioRadD10\",\"analyzerId\":\"7\",\"departmentId\":\"3\","
                + "\"observationValueCodingSystem\":\"http://loinc.org\",\"observationValueCode\":\"4548-4\","
                + "\"observationValue\":\"5.6\",\"username\":\"mwsim\",\"password\":\"secret\"}";
        Response r = kit.lims.receiveObservation(body);
        assertEquals(417, r.getStatus());
        assertEquals("Results Could NOT be Added for Sample ID : 100", r.getEntity());
        oneLine("sample=100", "test=4548-4", "value=5.6");
    }

    @Test
    public void observationImageValueIsLoggedAsLengthOnly() {
        lookups();
        String body = "{\"sampleId\":\"999\",\"analyzerName\":\"BioRadD10\",\"analyzerId\":\"7\",\"departmentId\":\"3\",\"observationValueCode\":\"IMG\","
                + "\"observationValue\":\"^Image^BMP^Base64^QUJD\",\"username\":\"mwsim\",\"password\":\"secret\"}";
        Response r = kit.lims.receiveObservation(body);
        assertEquals(404, r.getStatus());
        oneLine("test=IMG", "value=image, length 22");
        assertFalse(lines.get(0).contains("QUJD"));
    }

    @Test
    public void oulR22ResultThatIsNotSavedIsLogged() {
        String msg = "MSH|^~\\&|A|B|C|D|20260101000000||OUL^R22^OUL_R22|1|P|2.5.1\r"
                + "SPM|1|999||||||||||||||||||\r"
                + "OBX|1|NM|GLU^Glucose||98.4|mg/dL|||||F|||||||||||||||X\r";
        kit.lims.sendACK_R22ForoulR22(msg);
        oneLine("source=OUL^R22", "sample=999", "test=GLU", "value=98.4");
    }

    @Test
    public void observationWithTextValueAndKnownLoginIsLoggedAndKeeps400() {
        String body = "{\"sampleId\":\"100\",\"observationValueCode\":\"4548-4\",\"observationValue\":\"Positive\","
                + "\"username\":\"mwsim\",\"password\":\"secret\"}";
        Response r = kit.lims.receiveObservation(body);
        assertEquals(400, r.getStatus());
        oneLine("test=4548-4", "value=Positive");
    }

    @Test
    public void observationWithWrongLoginIsNotLogged() {
        String body = "{\"sampleId\":\"100\",\"observationValueCode\":\"4548-4\",\"observationValue\":\"Positive\","
                + "\"username\":\"mwsim\",\"password\":\"bad\"}";
        assertEquals(400, kit.lims.receiveObservation(body).getStatus());
        assertTrue(lines.isEmpty());
    }
}
