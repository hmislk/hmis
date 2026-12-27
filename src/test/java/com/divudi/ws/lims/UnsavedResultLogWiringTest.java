package com.divudi.ws.lims;

import com.divudi.core.entity.Item;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.util.UnsavedResultLog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import javax.ws.rs.core.Response;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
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

    /**
     * The HL7 library writes the file id_file into its home folder, which is
     * the current folder when nothing is set. Keep it out of the project folder.
     */
    @BeforeAll
    static void hl7LibraryWritesIntoTarget() throws IOException {
        System.setProperty("hapi.home", Files.createDirectories(Paths.get("target", "hapi-home")).toString());
    }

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
                    com.divudi.core.entity.lab.Machine m, boolean create, com.divudi.core.entity.WebUser u) {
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

    private void savingFails(RuntimeException fault) {
        ResultTestKit.set(kit.lims, "patientReportItemValueFacade", new com.divudi.core.facade.PatientReportItemValueFacade() {
            @Override
            public void create(com.divudi.core.entity.lab.PatientReportItemValue entity) {
                throw fault;
            }

            @Override
            public void edit(com.divudi.core.entity.lab.PatientReportItemValue entity) {
                throw fault;
            }
        });
    }

    @Test
    public void resultThatEndsInAnExceptionIsLoggedOnceAndTheSameExceptionIsThrown() {
        kit.existingReport(kit.addInvestigation(1L, "MWSIM test", "NA"));
        IllegalStateException fault = new IllegalStateException("fault");
        savingFails(fault);
        assertSame(fault, assertThrows(IllegalStateException.class,
                () -> kit.lims.addResultToReport("100", "NA", "136.0", "", "")));
        oneLine("source=limsmw", "sample=100", "test=NA", "value=136.0");
    }

    private static final String SYSMEX = "H|\\^&|||XN\rO|1||^^%s|\rR|1|^^^^WBC|7.5|\rL|1|N\r";
    private static final String BASIC = "Basic " + java.util.Base64.getEncoder().encodeToString("mwsim:secret".getBytes());

    @Test
    public void sysmexMessageThatEndsInAnExceptionIsLoggedOnce() {
        com.divudi.core.entity.lab.Machine m = new com.divudi.core.entity.lab.Machine();
        m.setName("Sysmex XN");
        // PLT is not in the message
        kit.addInvestigation(1L, "MWSIM test", "PLT").getInvestigation().setMachine(m);
        assertThrows(NullPointerException.class,
                () -> kit.lims.receiveSysmexMessage(String.format(SYSMEX, "100"), BASIC));
        oneLine("source=limsmw/sysmex", "sample=100");
        assertFalse(lines.get(0).contains("Patient"));
    }

    @Test
    public void sysmexMessageOfAnUnknownSampleIsLoggedAndKeepsItsAnswer() {
        Response r = kit.lims.receiveSysmexMessage(String.format(SYSMEX, "999"), BASIC);
        assertEquals("#{success=false|msg=Wrong Sample ID. Please resent results 999}", r.getEntity());
        oneLine("source=limsmw/sysmex", "sample=999");
    }

    @Test
    public void oldSysmexTextThatIsNotSavedIsLoggedOnce() {
        StringBuilder text = new StringBuilder(String.format("%46s", "999")).append("007500");
        for (int i = 0; i < 12; i++) {
            text.append("00500");
        }
        assertEquals("#{success=false|msg=Wrong Sample ID. Please resent results 999}",
                kit.lims.extractDataFromSysMexTypeA(text.toString()));
        oneLine("sample=999");
    }

    @Test
    public void observationThatEndsInAnExceptionIsLoggedOnlyOnce() {
        com.divudi.core.entity.lab.Machine m = new com.divudi.core.entity.lab.Machine();
        m.setId(7L);
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM a1c", "A1C");
        pi.getInvestigation().setMachine(m);
        lookups();
        ResultTestKit.set(kit.lims, "machineController", new com.divudi.bean.lab.MachineController() {
            @Override
            public com.divudi.core.entity.lab.Machine findMachine(String s) {
                return m;
            }
        });
        // The department analyzer has a department, so the code goes on to the injected fault.
        ResultTestKit.set(kit.lims, "departmentMachineController", new com.divudi.bean.common.DepartmentMachineController() {
            @Override
            public com.divudi.core.entity.lab.DepartmentMachine findDepartmentMachine(String s) {
                return new com.divudi.core.entity.lab.DepartmentMachine(kit.department, m);
            }

            @Override
            public com.divudi.core.entity.lab.DepartmentMachine findDepartmentMachine(com.divudi.core.entity.Department d,
                    com.divudi.core.entity.lab.Machine mm, boolean create, com.divudi.core.entity.WebUser u) {
                return new com.divudi.core.entity.lab.DepartmentMachine(kit.department, m);
            }
        });
        java.util.concurrent.atomic.AtomicInteger faultsReached = new java.util.concurrent.atomic.AtomicInteger();
        ResultTestKit.set(kit.lims, "prFacade", new com.divudi.core.facade.PatientReportFacade() {
            @Override
            public void create(com.divudi.core.entity.lab.PatientReport entity) {
                faultsReached.incrementAndGet();
                throw new NullPointerException();
            }

            @Override
            public void edit(com.divudi.core.entity.lab.PatientReport entity) {
                faultsReached.incrementAndGet();
                throw new NullPointerException();
            }
        });
        String body = "{\"sampleId\":\"100\",\"analyzerName\":\"BioRadD10\",\"analyzerId\":\"7\",\"departmentId\":\"3\","
                + "\"observationValueCodingSystem\":\"http://loinc.org\",\"observationValueCode\":\"4548-4\","
                + "\"observationValue\":\"5.6\",\"username\":\"mwsim\",\"password\":\"secret\"}";
        assertEquals(500, kit.lims.receiveObservation(body).getStatus());
        assertEquals(1, faultsReached.get(), "the injected fault of PatientReportFacade is reached");
        oneLine("source=limsmw/observation", "sample=100", "test=4548-4", "value=5.6");
    }
}
