package com.divudi.bean.inward;

import com.divudi.bean.common.ClinicalFindingValueController;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.clinical.ClinicalFindingValue;
import com.divudi.core.entity.inward.Admission;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Admit button of a family member starts a new admission for that member. */
class FamilyMemberAdmitTest {

    /** An admission controller without the database reads of a new admission. */
    private static class Admissions extends AdmissionController {

        private Admissions() {
            clinicalFindingValueController = new ClinicalFindingValueController() {
                @Override
                public List<ClinicalFindingValue> findPatientAllergies(Patient pt) {
                    return new ArrayList<>();
                }
            };
        }

        @Override
        public void loadPendingAppointments() {
        }

        @Override
        public void bhtNumberCalculation() {
        }
    }

    private static Patient patient(Long id) {
        Patient p = new Patient();
        p.setId(id);
        return p;
    }

    @Test
    void admitSetsMemberOnNewAdmission() {
        Admissions admissions = new Admissions();
        Patient member = patient(2L);
        admissions.setPatientDetailsEditable(true);

        assertEquals("/inward/inward_admission", admissions.toAdmitAMember(member));

        assertNull(admissions.getCurrent().getId());
        assertNull(admissions.getCurrent().getBhtNo());
        assertSame(member, admissions.getCurrent().getPatient());
        assertSame(member, admissions.getPatient());
        assertFalse(admissions.isPatientDetailsEditable());
    }

    @Test
    void eachMemberGetsAnOwnAdmission() {
        Admissions admissions = new Admissions();
        admissions.toAdmitAMember(patient(1L));
        Admission one = admissions.getCurrent();

        admissions.toAdmitAMember(patient(2L));

        assertNotSame(one, admissions.getCurrent());
    }

    @Test
    void theMemberListPassesTheMember() throws Exception {
        String text = new String(Files.readAllBytes(Paths.get("src/main/webapp/membership/add_family.xhtml")),
                StandardCharsets.UTF_8);
        assertTrue(text.contains("action=\"#{admissionController.toAdmitAMember(fm.patient)}\""));
    }
}
