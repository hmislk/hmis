package com.divudi.bean.clinical;

import com.divudi.bean.opd.OpdBillController;
import com.divudi.core.entity.Doctor;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientEncounter;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression test for #27521: clicking Order from an OPD visit or past visit
 * must prepare a clean OPD bill on OpdBillController with the visit's patient.
 */
public class EncounterIssueServicesTest {

    private static OpdBillController stubOpdBillController(
            AtomicReference<Patient> capturedPatient, AtomicBoolean preparedClean) {
        return new OpdBillController() {
            @Override
            public String navigateToNewOpdBill(Patient pt) {
                preparedClean.set(true);
                capturedPatient.set(pt);
                return "/opd/opd_bill?faces-redirect=true";
            }
        };
    }

    @Test
    public void currentVisitIssueServicesSetsPatientOnOpdBillController() throws Exception {
        Patient patient = new Patient();
        patient.setId(42L);
        Doctor doctor = new Doctor();
        doctor.setId(7L);
        PatientEncounter encounter = new PatientEncounter();
        encounter.setPatient(patient);
        encounter.setComments("visit note");

        AtomicReference<Patient> capturedPatient = new AtomicReference<>();
        AtomicBoolean preparedClean = new AtomicBoolean(false);
        OpdBillController opd = stubOpdBillController(capturedPatient, preparedClean);

        PatientEncounterController controller = new PatientEncounterController();
        controller.setCurrent(encounter);
        controller.setDoctor(doctor);
        Field fOpd = PatientEncounterController.class.getDeclaredField("opdBillController");
        fOpd.setAccessible(true);
        fOpd.set(controller, opd);

        String nav = controller.issueServices();

        assertEquals("/opd/opd_bill?faces-redirect=true", nav);
        assertTrue(preparedClean.get());
        assertSame(patient, capturedPatient.get());
        assertTrue(opd.isFromOpdEncounter());
        assertEquals("visit note", opd.getOpdEncounterComments());
        assertSame(doctor, opd.getReferredBy());
    }

    @Test
    public void pastVisitIssueServicesSetsPatientOnOpdBillController() throws Exception {
        Patient patient = new Patient();
        patient.setId(43L);
        Doctor doctor = new Doctor();
        doctor.setId(8L);
        PatientEncounter encounter = new PatientEncounter();
        encounter.setPatient(patient);
        encounter.setComments("past visit note");

        AtomicReference<Patient> capturedPatient = new AtomicReference<>();
        AtomicBoolean preparedClean = new AtomicBoolean(false);
        OpdBillController opd = stubOpdBillController(capturedPatient, preparedClean);

        PastPatientEncounterController controller = new PastPatientEncounterController();
        controller.setCurrent(encounter);
        controller.setDoctor(doctor);
        Field fOpd = PastPatientEncounterController.class.getDeclaredField("opdBillController");
        fOpd.setAccessible(true);
        fOpd.set(controller, opd);

        String nav = controller.issueServices();

        assertEquals("/opd/opd_bill?faces-redirect=true", nav);
        assertTrue(preparedClean.get());
        assertSame(patient, capturedPatient.get());
        assertTrue(opd.isFromOpdEncounter());
        assertEquals("past visit note", opd.getOpdEncounterComments());
        assertSame(doctor, opd.getReferredBy());
    }
}
