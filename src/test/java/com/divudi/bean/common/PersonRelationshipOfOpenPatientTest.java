package com.divudi.bean.common;

import com.divudi.core.data.Title;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.data.clinical.PersonRelationship;
import com.divudi.core.facade.PersonRelationshipFacade;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** The list of relationships shows the other person of each relationship. */
class PersonRelationshipOfOpenPatientTest {

    private final PersonRelationshipController controller = new PersonRelationshipController();
    private final Patient first = patient(1L);
    private final Patient second = patient(2L);
    private final PersonRelationship relationship = new PersonRelationship();

    @BeforeEach
    void setUp() throws Exception {
        relationship.setAperson(first.getPerson());
        relationship.setBperson(second.getPerson());
        Field facade = PersonRelationshipController.class.getDeclaredField("ejbFacade");
        facade.setAccessible(true);
        facade.set(controller, new PersonRelationshipFacade() {
            @Override
            public List<PersonRelationship> findByJpql(String jpql, Map<String, Object> parameters) {
                return Collections.singletonList(relationship);
            }
        });
    }

    @Test
    void profileOfTheSecondPatientShowsTheFirstPatient() {
        controller.loadRelationshipsForPatient(first);
        assertSame(second.getPerson(), controller.getOtherPerson(relationship));

        controller.loadRelationshipsForPatient(second);
        assertSame(first.getPerson(), controller.getOtherPerson(relationship));
    }

    @Test
    void openPatientIsKnownWithoutAddRelationship() {
        controller.loadRelationshipsForPatient(first);

        assertSame(first, controller.getCurrentPatient());
        assertEquals(1, controller.getPatientRelationships().size());
    }

    private static Patient patient(long id) {
        Person person = new Person();
        person.setId(id);
        person.setTitle(Title.Mr);
        person.setName("Person " + id);
        Patient patient = new Patient();
        patient.setId(id);
        patient.setPerson(person);
        return patient;
    }
}
