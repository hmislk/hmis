package com.divudi.bean.common;

import com.divudi.core.entity.Family;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.facade.PatientFacade;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Issue #26640: the membership saves stop, with no success message, no navigation and no form clear, for a merged-away patient. */
class PatientControllerMembershipRetiredPatientTest {

    private PatientControllerRetiredPatientTest.TestFacesContext faces;

    @BeforeEach
    void setUpFaces() {
        faces = new PatientControllerRetiredPatientTest.TestFacesContext();
    }

    @AfterEach
    void releaseFaces() {
        faces.release();
    }

    private PatientController controller(PatientControllerRetiredPatientTest.FakePatientFacade f, Family family) throws Exception {
        PatientController pc = new PatientController();
        pc.setEjbFacade(f);
        Patient p = new Patient();
        p.setId(5L);
        Person person = new Person();
        person.setName("Patient A");
        person.setPhone("0112345678");
        p.setPerson(person);
        java.lang.reflect.Field fld = PatientController.class.getDeclaredField("current");
        fld.setAccessible(true);
        fld.set(pc, p);
        pc.setCurrentFamily(family);
        return pc;
    }

    @Test
    void saveIndividualMembership_returnsFalse_andSavesNothing_whenRetired() throws Exception {
        PatientControllerRetiredPatientTest.FakePatientFacade f = new PatientControllerRetiredPatientTest.FakePatientFacade();
        f.answer = 1;
        // No family facade is set: a family save would fail with a NullPointerException.
        PatientController pc = controller(f, new Family());
        assertFalse(pc.saveIndividualMembership());
        assertEquals(0, f.writes);
        assertEquals(1, faces.messages.size());
        assertEquals(PatientFacade.RETIRED_PATIENT_MESSAGE, faces.messages.get(0).getSummary());
    }

    @Test
    void saveIndividualMembershipAndNavigate_showsNoSuccessAndDoesNotNavigate_whenRetired() throws Exception {
        PatientControllerRetiredPatientTest.FakePatientFacade f = new PatientControllerRetiredPatientTest.FakePatientFacade();
        f.answer = 1;
        PatientController pc = controller(f, new Family());
        assertEquals("", pc.saveIndividualMembershipAndNavigateToManageIndividual());
        assertEquals(1, faces.messages.size());
        assertEquals(PatientFacade.RETIRED_PATIENT_MESSAGE, faces.messages.get(0).getSummary());
    }

    @Test
    void saveAndClearForNewIndividual_doesNotClearTheForm_whenRetired() throws Exception {
        PatientControllerRetiredPatientTest.FakePatientFacade f = new PatientControllerRetiredPatientTest.FakePatientFacade();
        f.answer = 1;
        Family family = new Family();
        PatientController pc = controller(f, family);
        Patient before = pc.getCurrent();
        assertEquals("", pc.saveAndClearForNewIndividual());
        assertEquals(before, pc.getCurrent());
        assertEquals(family, pc.getCurrentFamily());
        assertNull(family.getId());
    }

    @Test
    void saveIndividualMembership_writesNoFamily_whenTheSaveItselfRefuses() throws Exception {
        // The first check passes and the second one (inside save) says retired: the family must not be written.
        PatientControllerRetiredPatientTest.FakePatientFacade f = new PatientControllerRetiredPatientTest.FakePatientFacade() {
            @Override
            public long findLongByJpqlStrict(String jpql, java.util.Map<String, Object> parameters) {
                return calls++ == 0 ? 0 : 1;
            }
        };
        // No family facade is set: a family save would fail with a NullPointerException.
        PatientController pc = controller(f, new Family());
        assertFalse(pc.saveIndividualMembership());
        assertEquals(0, f.writes);
        assertEquals(2, f.calls);
    }
}
