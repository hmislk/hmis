package com.divudi.ws.lims;

import com.divudi.bean.common.DepartmentController;
import com.divudi.bean.common.DepartmentMachineController;
import com.divudi.bean.lab.MachineController;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.entity.lab.PatientInvestigation;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import javax.ws.rs.core.Response;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A D10 observation without a department analyzer makes one only when the
 * message goes on to be saved (issue 27340). A message that ends in a refusal
 * leaves no new row.
 */
public class DepartmentAnalyzerCreationTest {

    private ResultTestKit kit;
    private Machine machine;
    private final List<String> calls = new ArrayList<>();
    private final List<DepartmentMachine> existing = new ArrayList<>();

    @BeforeAll
    static void hl7Home() throws IOException {
        System.setProperty("hapi.home", Files.createDirectories(Paths.get("target", "hapi-home")).toString());
    }

    @BeforeEach
    void setUp() {
        FakeJaxRs.install();
        kit = new ResultTestKit();
        machine = new Machine();
        machine.setId(7L);
        ResultTestKit.set(kit.lims, "departmentController", new DepartmentController() {
            @Override
            public Department findDepartment(String s) {
                return kit.department;
            }
        });
        ResultTestKit.set(kit.lims, "machineController", new MachineController() {
            @Override
            public Machine findMachine(String s) {
                return machine;
            }
        });
        ResultTestKit.set(kit.lims, "departmentMachineController", new DepartmentMachineController() {
            @Override
            public DepartmentMachine findDepartmentMachine(String s) {
                return null;
            }

            @Override
            public DepartmentMachine findDepartmentMachine(Department d, Machine m, boolean create, WebUser creater) {
                calls.add(create ? "create" : "search");
                if (!existing.isEmpty()) {
                    return existing.get(0);
                }
                if (create) {
                    DepartmentMachine dm = new DepartmentMachine(d, m);
                    existing.add(dm);
                    return dm;
                }
                return null;
            }
        });
    }

    private String body(String sample) {
        return "{\"sampleId\":\"" + sample + "\",\"analyzerName\":\"BioRadD10\",\"analyzerId\":\"7\",\"departmentId\":\"3\","
                + "\"departmentAnalyzerId\":\"\",\"observationValueCodingSystem\":\"http://loinc.org\","
                + "\"observationValueCode\":\"4548-4\",\"observationValue\":\"5.6\",\"username\":\"mwsim\",\"password\":\"secret\"}";
    }

    @Test
    public void unknownSampleMakesNoDepartmentAnalyzer() {
        Response r = kit.lims.receiveObservation(body("999"));
        assertEquals(404, r.getStatus());
        assertEquals("Patient sample not found for ID: 999", r.getEntity());
        assertTrue(existing.isEmpty());
        assertFalse(calls.contains("create"), calls.toString());
    }

    @Test
    public void sampleWithoutInvestigationOfThisMachineMakesNoDepartmentAnalyzer() {
        kit.addInvestigation(1L, "MWSIM other", "A1C");
        Response r = kit.lims.receiveObservation(body("100"));
        assertEquals(417, r.getStatus());
        assertEquals("Results Could NOT be Added for Sample ID : 100", r.getEntity());
        assertTrue(existing.isEmpty());
        assertFalse(calls.contains("create"), calls.toString());
    }

    @Test
    public void messageThatWillBeSavedMakesTheDepartmentAnalyzerOnce() {
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM a1c", "A1C");
        pi.getInvestigation().setMachine(machine);
        try {
            kit.lims.receiveObservation(body("100"));
        } catch (RuntimeException e) {
            // the fake services of the kit may stop later; only the order of the calls matters here
        }
        assertEquals(List.of("search", "create"), calls);
        assertEquals(1, existing.size());
    }

    @Test
    public void existingDepartmentAnalyzerIsOnlySearched() {
        existing.add(new DepartmentMachine(kit.department, machine));
        PatientInvestigation pi = kit.addInvestigation(1L, "MWSIM a1c", "A1C");
        pi.getInvestigation().setMachine(machine);
        try {
            kit.lims.receiveObservation(body("100"));
        } catch (RuntimeException e) {
            // see above
        }
        assertEquals(List.of("search"), calls);
    }
}
