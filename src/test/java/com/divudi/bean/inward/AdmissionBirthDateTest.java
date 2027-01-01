package com.divudi.bean.inward;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.data.inward.EncounterRegistrationFlag;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.inward.Admission;
import java.util.Collections;
import java.util.Date;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** An admission with no birth date is refused (#27434). */
class AdmissionBirthDateTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final AdmissionController controller = new AdmissionController();
    private final Person person = new Person();
    private final Admission admission = new Admission();

    @BeforeEach
    void setUp() {
        faces.install();
        Patient patient = new Patient();
        patient.setPerson(person);
        admission.setPatient(patient);
        controller.setCurrent(admission);
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    @Test
    void newbornWithAgeZeroIsRefused() {
        person.setAgeYearsComponent(0);
        person.setAgeMonthsComponent(0);
        person.setAgeDaysComponent(0);
        person.fillDobFromAgeComponentsIfMissing();

        assertTrue(controller.birthDateMissing());
        assertEquals(Collections.singletonList("Select the birth date"), faces.messages);
    }

    @Test
    void babyAdmissionNeedsTheDateToo() {
        admission.setParentEncounter(new Admission());

        assertTrue(controller.birthDateMissing());
    }

    @Test
    void selectedDateIsAccepted() {
        person.setDob(new Date());

        assertFalse(controller.birthDateMissing());
        assertTrue(faces.messages.isEmpty());
    }

    @Test
    void emergencyAdmissionIsExempt() {
        admission.setEncounterRegistrationFlag(EncounterRegistrationFlag.RAPID_TEMP_AE);

        assertFalse(controller.birthDateMissing());
        assertTrue(faces.messages.isEmpty());
    }
}
