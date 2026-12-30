package com.divudi.bean.clinical;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class VisitPageButtonsTest {

    /** The profile page shows the patient of the patient controller, so the button gives it the patient of the visit. */
    @Test
    void profileButtonOpensThePatientOfTheVisit() throws Exception {
        String page = new String(Files.readAllBytes(Paths.get("src/main/webapp/emr/opd_visit.xhtml")), StandardCharsets.UTF_8);
        int at = page.indexOf("action=\"#{patientController.toEmrPatientProfile()}\"");
        assertTrue(at > 0);
        String button = page.substring(at, page.indexOf("</p:commandButton>", at));
        assertTrue(button.contains("<f:setPropertyActionListener value=\"#{patientEncounterController.current.patient}\""
                + " target=\"#{patientController.current}\" />"), button);
    }
}
