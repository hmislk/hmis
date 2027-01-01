package com.divudi.bean.clinical;

import com.divudi.core.data.inward.PatientEncounterType;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.facade.PatientEncounterFacade;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The encounter list of the patient profile: only the child visits of the clinical forms are left out. */
public class PatientEncounterListTest {

    private String jpql;
    private Map<String, Object> parameters;
    private int limit;

    private PatientEncounterController controller() throws Exception {
        PatientEncounterController c = new PatientEncounterController();
        PatientEncounterFacade facade = new PatientEncounterFacade() {
            @Override
            public List<PatientEncounter> findByJpql(String query, Map<String, Object> m, int count) {
                jpql = query;
                parameters = m;
                limit = count;
                return Collections.emptyList();
            }
        };
        for (Field f : PatientEncounterController.class.getDeclaredFields()) {
            if (f.getType() == PatientEncounterFacade.class) {
                f.setAccessible(true);
                f.set(c, facade);
            }
        }
        return c;
    }

    @Test
    public void childVisitsAreLeftOutBeforeTheCount() throws Exception {
        Patient patient = new Patient();
        controller().fillPatientEncounters(patient, 10);
        assertEquals(10, limit);
        assertSame(patient, parameters.get("p"));
        assertEquals(PatientEncounterType.ClinicVisit, parameters.get("child"));
        assertTrue(jpql.contains("(e.parentEncounter is null or e.patientEncounterType is null or e.patientEncounterType<>:child)"), jpql);
        assertTrue(jpql.endsWith(" order by e.id desc"), jpql);
    }

    @Test
    public void theProfileHidesNoRowOfTheList() throws Exception {
        String page = new String(Files.readAllBytes(Paths.get("src/main/webapp/emr/patient_profile.xhtml")), StandardCharsets.UTF_8);
        assertTrue(page.contains("value=\"#{patientEncounterController.encounters}\""));
        assertFalse(page.contains("visit.parentEncounter"));
    }
}
