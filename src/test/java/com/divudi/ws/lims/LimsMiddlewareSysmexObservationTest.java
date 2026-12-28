package com.divudi.ws.lims;

import com.divudi.bean.common.DepartmentController;
import com.divudi.bean.common.DepartmentMachineController;
import com.divudi.bean.lab.MachineController;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReport;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javax.ws.rs.core.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class LimsMiddlewareSysmexObservationTest {

    private static final String BASIC = "Basic " + Base64.getEncoder()
            .encodeToString("mwsim:secret".getBytes(StandardCharsets.UTF_8));
    private static final String ANSWER = "#{success=true|msg=Data Added to LIMS \n"
            + "Patient = MWSIM Patient\nBill No = null\nInvestigation = MWSIM test\n}";

    private ResultTestKit kit;
    private Machine sysmex;

    @BeforeEach
    void setUp() {
        FakeJaxRs.install();
        kit = new ResultTestKit();
        sysmex = new Machine();
        sysmex.setId(7L);
        sysmex.setName("Sysmex XN");
    }

    private static String sysmexMessage(String wbc, String hgb) {
        return "H|\\^&|||XN\r"
                + "O|1||^^100|\r"
                + "R|1|^^^^WBC|" + wbc + "|\r"
                + "R|2|^^^^HGB|" + hgb + "|\r"
                + "L|1|N\r";
    }

    private PatientInvestigation sysmexInvestigation() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM test", "WBC", "HGB");
        pi.getInvestigation().setMachine(sysmex);
        return pi;
    }

    private Response send(String message) {
        return kit.lims.receiveSysmexMessage(message, BASIC);
    }

    @Test
    public void firstMessageMakesOneReportWithTheValues() {
        sysmexInvestigation();
        Response r = send(sysmexMessage("7.5", "13.2"));
        assertEquals(200, r.getStatus());
        assertEquals(ANSWER, r.getEntity());
        assertEquals(1, kit.storedReports.size());
        PatientReport report = kit.storedReports.get(0);
        assertEquals("7500.0", ResultTestKit.valueOf(report, "WBC").getStrValue());
        assertEquals(7500.0, ResultTestKit.valueOf(report, "WBC").getDoubleValue());
        assertEquals(13.2, ResultTestKit.valueOf(report, "HGB").getDoubleValue());
    }

    @Test
    public void sameMessageAgainGivesTheSameAnswerAndStillOneReport() {
        sysmexInvestigation();
        send(sysmexMessage("7.5", "13.2"));
        Response second = send(sysmexMessage("8.1", "13.2"));
        assertEquals(ANSWER, second.getEntity());
        assertEquals(1, kit.storedReports.size());
        assertEquals(8100.0, ResultTestKit.valueOf(kit.storedReports.get(0), "WBC").getDoubleValue());
    }

    @Test
    public void afterApprovalANewReportIsMade() {
        sysmexInvestigation();
        send(sysmexMessage("7.5", "13.2"));
        kit.storedReports.get(0).setApproved(true);
        send(sysmexMessage("8.1", "13.2"));
        assertEquals(2, kit.storedReports.size());
        assertEquals(8100.0, ResultTestKit.valueOf(kit.storedReports.get(1), "WBC").getDoubleValue());
    }

    @Test
    public void textValueIsSavedAsTextWithoutNumericValueAndDoesNotFail() {
        sysmexInvestigation();
        Response r = send(sysmexMessage("7.5", "----"));
        assertEquals(200, r.getStatus());
        PatientReport report = kit.storedReports.get(0);
        assertEquals("----", ResultTestKit.valueOf(report, "HGB").getStrValue());
        assertNull(ResultTestKit.valueOf(report, "HGB").getDoubleValue());
    }

    @Test
    public void oneMessageTakesOneLockOfAllItsInvestigationsInAscendingOrder() {
        sysmexInvestigation();
        PatientInvestigation second = kit.addInvestigation(0L + 3L, "MWSIM test 3", "WBC");
        second.getInvestigation().setMachine(sysmex);
        PatientInvestigation third = kit.addInvestigation(2L, "MWSIM test 2", "WBC");
        third.getInvestigation().setMachine(sysmex);
        send(sysmexMessage("7.5", "13.2"));
        assertEquals(1, kit.service.lockCalls);
        assertEquals("lock [1, 2, 3]", kit.log.get(0));
    }

    @Test
    public void childInvestigationOfTheMachineGetsItsOwnReportAndIsReusedToo() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM test", "OTHER");
        Investigation child = new Investigation();
        child.setId(4000L);
        child.setName("MWSIM child");
        child.setMachine(sysmex);
        for (String code : new String[]{"WBC", "HGB"}) {
            com.divudi.core.entity.Item test = new com.divudi.core.entity.Item();
            test.setCode(code);
            InvestigationItem ii = new InvestigationItem();
            ii.setId(4100L + code.length() + (code.equals("WBC") ? 1 : 0));
            ii.setIxItemType(com.divudi.core.data.InvestigationItemType.Value);
            ii.setTest(test);
            ii.setResultCode(code);
            child.getReportItems().add(ii);
        }
        kit.children.add(child);

        send(sysmexMessage("7.5", "13.2"));
        send(sysmexMessage("8.1", "13.2"));

        assertEquals(1, kit.storedReports.size());
        assertSame(child, kit.storedReports.get(0).getItem());
        assertEquals(8100.0, ResultTestKit.valueOf(kit.storedReports.get(0), "WBC").getDoubleValue());
    }

    @Test
    public void wrongLoginGives401() {
        sysmexInvestigation();
        Response r = kit.lims.receiveSysmexMessage(sysmexMessage("7.5", "13.2"),
                "Basic " + Base64.getEncoder().encodeToString("mwsim:bad".getBytes(StandardCharsets.UTF_8)));
        assertEquals(401, r.getStatus());
        assertEquals(0, kit.service.lockCalls);
    }

    // ----- /observation -----
    private void fakeLookups(DepartmentMachine[] holder) {
        Department dept = kit.department;
        Machine analyzer = sysmex;
        DepartmentMachine dm = new DepartmentMachine();
        dm.setId(9L);
        dm.setDepartment(dept);
        dm.setMachine(analyzer);
        holder[0] = dm;
        ResultTestKit.set(kit.lims, "departmentController", new DepartmentController() {
            @Override
            public Department findDepartment(String strId) {
                return dept;
            }
        });
        ResultTestKit.set(kit.lims, "machineController", new MachineController() {
            @Override
            public Machine findMachine(String strId) {
                return analyzer;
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
                + "\"username\":\"mwsim\",\"password\":\"secret\"}";
    }

    private PatientInvestigation observationInvestigation() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM a1c", "A1C");
        pi.getInvestigation().setMachine(sysmex);
        InvestigationItem ii = pi.getInvestigation().getReportItems().get(0);
        ii.setValueCodeSystem("http://loinc.org");
        ii.setValueCode("4548-4");
        return pi;
    }

    @Test
    public void observationValueIsSavedInNewReportWithSenderAndLock() {
        observationInvestigation();
        fakeLookups(new DepartmentMachine[1]);
        Response r = kit.lims.receiveObservation(observation("5.6"));
        assertEquals(201, r.getStatus());
        assertEquals("Results Added Successfully for Sample ID : 100", r.getEntity());
        assertEquals(1, kit.service.lockCalls);
        PatientReport report = kit.storedReports.get(0);
        assertEquals(5.6, ResultTestKit.valueOf(report, "A1C").getDoubleValue());
        assertSame(kit.user, report.getCreater());
        assertSame(kit.department, report.getDataEntryDepartment());
        assertSame(kit.institution, report.getDataEntryInstitution());
    }

    @Test
    public void observationTextValueStillGives400() {
        observationInvestigation();
        fakeLookups(new DepartmentMachine[1]);
        Response r = kit.lims.receiveObservation(observation("Positive"));
        assertEquals(400, r.getStatus());
        assertEquals("Invalid observation value: Positive", r.getEntity());
        assertEquals(0, kit.service.lockCalls);
    }

    @Test
    public void observationValueThatIsNotAPlainNumberKeepsItsAnswerWithoutNumericValue() {
        observationInvestigation();
        fakeLookups(new DepartmentMachine[1]);
        Response r = kit.lims.receiveObservation(observation("1d"));
        assertEquals(201, r.getStatus());
        assertNull(ResultTestKit.valueOf(kit.storedReports.get(0), "A1C").getDoubleValue());
        assertEquals("1d", ResultTestKit.valueOf(kit.storedReports.get(0), "A1C").getStrValue());
    }

    @Test
    public void observationForUnknownCodeKeepsItsAnswerAndSavesNoValue() {
        observationInvestigation();
        fakeLookups(new DepartmentMachine[1]);
        Response r = kit.lims.receiveObservation(observation("5.6").replace("4548-4", "0000-0"));
        assertEquals(417, r.getStatus());
        assertEquals("Results Could NOT be Added for Sample ID : 100", r.getEntity());
    }

    // ----- old Sysmex ASTM text (limsProcessAnalyzerMessage) -----
    private static String astmText(String wbc) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 31; i++) {
            b.append(' ');
        }
        b.append(String.format("%15s", "100"));
        b.append(wbc);
        for (int i = 0; i < 12; i++) {
            b.append("00500");
        }
        return b.toString();
    }

    @Test
    public void astmTextMessageTakesOneLockAndIsReusedWhenSentAgain() {
        sysmexInvestigation();
        String first = kit.lims.extractDataFromSysMexTypeA(astmText("007500"));
        String second = kit.lims.extractDataFromSysMexTypeA(astmText("008100"));
        assertEquals(ANSWER, first);
        assertEquals(ANSWER, second);
        assertEquals(2, kit.service.lockCalls);
        assertEquals(1, kit.storedReports.size());
        assertEquals(8.1, ResultTestKit.valueOf(kit.storedReports.get(0), "WBC").getDoubleValue());
    }

    @Test
    public void unreadableImageOfAnObservationGives400AndSavesNothing() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM image", "IMG");
        pi.getInvestigation().setMachine(sysmex);
        InvestigationItem ii = pi.getInvestigation().getReportItems().get(0);
        ii.setIxItemType(com.divudi.core.data.InvestigationItemType.ReportImage);
        ii.setValueCodeSystem("http://loinc.org");
        ii.setValueCode("4548-4");
        fakeLookups(new DepartmentMachine[1]);
        Response r = kit.lims.receiveObservation(observation("^Image^BMP^Base64^%%%not base64%%%"));
        assertEquals(400, r.getStatus());
        assertEquals("Invalid image observation value: 4548-4", r.getEntity());
    }

    @Test
    public void anotherItemWithNoTestCodeDoesNotStopASysmexMessage() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM test", null, "WBC", "HGB");
        pi.getInvestigation().setMachine(sysmex);
        assertEquals(ANSWER, send(sysmexMessage("7.5", "13.2")).getEntity());
        assertEquals(ANSWER, kit.lims.extractDataFromSysMexTypeA(astmText("007500")));
        assertEquals(1, kit.storedReports.size());
    }

    @Test
    public void sysmexUsesOnlyTheCodeOfTheTest() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM test", "OTHER");
        pi.getInvestigation().setMachine(sysmex);
        pi.getInvestigation().getReportItems().get(0).setResultCode("WBC");
        send(sysmexMessage("7.5", "13.2"));
        assertNull(ResultTestKit.valueOf(kit.storedReports.get(0), "WBC").getStrValue());
    }

    @Test
    public void blankSysmexValueLeavesTheValueThatIsThere() {
        sysmexInvestigation();
        send(sysmexMessage("7.5", "13.2"));
        assertEquals(ANSWER, send(sysmexMessage("8.1", " ")).getEntity());
        PatientReport report = kit.storedReports.get(0);
        assertEquals(8100.0, ResultTestKit.valueOf(report, "WBC").getDoubleValue());
        assertEquals("13.2", ResultTestKit.valueOf(report, "HGB").getStrValue());
        assertEquals(13.2, ResultTestKit.valueOf(report, "HGB").getDoubleValue());
    }

    @Test
    public void theWordNullIsNeverStored() {
        sysmexInvestigation();
        send(sysmexMessage("7.5", "null"));
        assertNull(ResultTestKit.valueOf(kit.storedReports.get(0), "HGB").getStrValue());
    }

    @Test
    public void sysmexValueThatIsMissingInTheMessageStillFails() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM test", "WBC", "PLT");
        pi.getInvestigation().setMachine(sysmex);
        NullPointerException e = assertThrows(NullPointerException.class, () -> send(sysmexMessage("7.5", "13.2")));
        assertNull(e.getMessage());
    }

    @Test
    public void blankFieldOfTheOldSysmexTextLeavesTheValueThatIsThere() {
        sysmexInvestigation();
        kit.lims.extractDataFromSysMexTypeA(astmText("007500"));
        // the field after WBC is RBC, then HGB: HGB is blank in the second message
        String second = astmText("008100");
        second = second.substring(0, 57) + "     " + second.substring(62);
        assertEquals(ANSWER, kit.lims.extractDataFromSysMexTypeA(second));
        PatientReport report = kit.storedReports.get(0);
        assertEquals(8.1, ResultTestKit.valueOf(report, "WBC").getDoubleValue());
        assertEquals(5.0, ResultTestKit.valueOf(report, "HGB").getDoubleValue());
        assertEquals("5.0", ResultTestKit.valueOf(report, "HGB").getStrValue());
    }

    @Test
    public void fieldOfTheOldSysmexTextThatIsNotANumberKeepsItsTextAndTheOthersAreSaved() {
        sysmexInvestigation();
        String message = astmText("007500");
        // the five letters of HGB are not a number
        message = message.substring(0, 57) + "-----" + message.substring(62);
        assertEquals(ANSWER, kit.lims.extractDataFromSysMexTypeA(message));
        PatientReport report = kit.storedReports.get(0);
        assertEquals(7.5, ResultTestKit.valueOf(report, "WBC").getDoubleValue());
        assertEquals("-----", ResultTestKit.valueOf(report, "HGB").getStrValue());
        assertNull(ResultTestKit.valueOf(report, "HGB").getDoubleValue());
    }

    @Test
    public void secondOldSysmexTextWithATextFieldDoesNotChangeTheOtherValuesToZero() {
        sysmexInvestigation();
        kit.lims.extractDataFromSysMexTypeA(astmText("007500"));
        String second = astmText("-----*");
        assertEquals(ANSWER, kit.lims.extractDataFromSysMexTypeA(second));
        assertEquals(1, kit.storedReports.size());
        PatientReport report = kit.storedReports.get(0);
        assertEquals("-----*", ResultTestKit.valueOf(report, "WBC").getStrValue());
        assertNull(ResultTestKit.valueOf(report, "WBC").getDoubleValue());
        assertEquals(5.0, ResultTestKit.valueOf(report, "HGB").getDoubleValue());
        assertEquals("5.0", ResultTestKit.valueOf(report, "HGB").getStrValue());
    }
}
