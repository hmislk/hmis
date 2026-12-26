package com.divudi.bean.inward;

import org.junit.jupiter.api.Test;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * #26800: the Accept Patients page search filters by part of the patient name
 * or the BHT number, case-insensitive, with a bound parameter.
 */
class PatientTransferControllerSearchTextFilterTest {

    @Test
    void emptySearchAddsNoFilter() {
        PatientTransferController controller = new PatientTransferController();
        HashMap<String, Object> params = new HashMap<>();

        controller.setSearchText(null);
        assertEquals("", controller.searchTextFilter(params));

        controller.setSearchText("   ");
        assertEquals("", controller.searchTextFilter(params));

        assertFalse(params.containsKey("q"));
    }

    @Test
    void searchTextFiltersBhtNoAndStoredNameWithBoundLowerCaseParameter() {
        PatientTransferController controller = new PatientTransferController();
        HashMap<String, Object> params = new HashMap<>();
        controller.setSearchText("  SilVa ");

        String clause = controller.searchTextFilter(params);

        assertEquals("%silva%", params.get("q"));
        assertTrue(clause.contains("LOWER(r.admission.bhtNo) LIKE :q"));
        assertTrue(clause.contains("LOWER(r.admission.patient.person.name) LIKE :q"));
        assertFalse(clause.contains("nameWithTitle"));
        assertFalse(clause.toLowerCase().contains("silva"));
    }

    @Test
    void typedLikeWildcardsAreEscaped() {
        PatientTransferController controller = new PatientTransferController();
        HashMap<String, Object> params = new HashMap<>();
        controller.setSearchText("A_1%!");

        String clause = controller.searchTextFilter(params);

        assertEquals("%a!_1!%!!%", params.get("q"));
        assertTrue(clause.contains("LOWER(r.admission.bhtNo) LIKE :q ESCAPE '!'"));
        assertTrue(clause.contains("LOWER(r.admission.patient.person.name) LIKE :q ESCAPE '!'"));
    }
}
