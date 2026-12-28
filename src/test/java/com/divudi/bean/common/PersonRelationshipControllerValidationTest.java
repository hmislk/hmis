package com.divudi.bean.common;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.data.clinical.PersonRelationship;
import com.divudi.core.data.hr.Relationship;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.PersonRelationshipFacade;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression test for #27450: saveRelationship must mark FacesContext as
 * validationFailed when required fields are missing so the Add Relationship
 * dialog stays open and displays the error message.
 */
public class PersonRelationshipControllerValidationTest {

    private static final class TrackingFacesContext extends RecordingFacesContext {
        boolean failed;

        TrackingFacesContext() {
            setCurrentInstance(this);
        }

        @Override
        public void validationFailed() {
            failed = true;
        }

        @Override
        public boolean isValidationFailed() {
            return failed;
        }

        @Override
        public void release() {
            setCurrentInstance(null);
        }
    }

    private static PersonRelationshipController controller(List<PersonRelationship> created) throws Exception {
        PersonRelationshipController c = new PersonRelationshipController();
        c.init();

        Field fFacade = PersonRelationshipController.class.getDeclaredField("ejbFacade");
        fFacade.setAccessible(true);
        fFacade.set(c, new PersonRelationshipFacade() {
            @Override
            public void create(PersonRelationship entity) {
                created.add(entity);
            }

            @Override
            public List<PersonRelationship> findByJpql(String jpql, Map<String, Object> parameters) {
                return Collections.emptyList();
            }
        });

        SessionController sc = new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                return new WebUser();
            }
        };
        Field fSc = PersonRelationshipController.class.getDeclaredField("sessionController");
        fSc.setAccessible(true);
        fSc.set(c, sc);
        return c;
    }

    private static Patient patientWithPerson(String name) {
        Patient p = new Patient();
        Person person = new Person();
        person.setName(name);
        p.setPerson(person);
        return p;
    }

    @Test
    public void missingRelatedPatientMarksValidationFailedAndAddsError() throws Exception {
        List<PersonRelationship> created = new java.util.ArrayList<>();
        PersonRelationshipController c = controller(created);
        c.prepareAdd(patientWithPerson("Alice"));

        TrackingFacesContext fc = new TrackingFacesContext();
        try {
            c.saveRelationship();
        } finally {
            fc.release();
        }

        assertTrue(fc.isValidationFailed());
        assertTrue(created.isEmpty());
        assertFalse(fc.messages.isEmpty());
    }

    @Test
    public void missingRelationshipTypeMarksValidationFailedAndAddsError() throws Exception {
        List<PersonRelationship> created = new java.util.ArrayList<>();
        PersonRelationshipController c = controller(created);
        c.prepareAdd(patientWithPerson("Alice"));
        c.setRelatedPatient(patientWithPerson("Bob"));

        TrackingFacesContext fc = new TrackingFacesContext();
        try {
            c.saveRelationship();
        } finally {
            fc.release();
        }

        assertTrue(fc.isValidationFailed());
        assertTrue(created.isEmpty());
        assertFalse(fc.messages.isEmpty());
    }

    @Test
    public void validRelationshipSavesWithoutValidationFailure() throws Exception {
        List<PersonRelationship> created = new java.util.ArrayList<>();
        PersonRelationshipController c = controller(created);
        c.prepareAdd(patientWithPerson("Alice"));
        c.setRelatedPatient(patientWithPerson("Bob"));
        c.getCurrent().setApToBpRelationship(Relationship.values()[0]);

        TrackingFacesContext fc = new TrackingFacesContext();
        try {
            c.saveRelationship();
        } finally {
            fc.release();
        }

        assertFalse(fc.isValidationFailed());
        assertEquals(1, created.size());
        assertFalse(fc.messages.isEmpty());
    }
}
