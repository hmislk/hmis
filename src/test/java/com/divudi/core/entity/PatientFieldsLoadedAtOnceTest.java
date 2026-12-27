package com.divudi.core.entity;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import javax.persistence.Basic;
import javax.persistence.FetchType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** All simple fields of a patient are loaded together with the patient. */
class PatientFieldsLoadedAtOnceTest {

    @Test
    void allSimpleFieldsLoadWithThePatient() {
        List<String> late = new ArrayList<>();
        for (Class<?> type : new Class<?>[]{Patient.class, Person.class}) {
            for (Field field : type.getDeclaredFields()) {
                Basic basic = field.getAnnotation(Basic.class);
                if (basic != null && basic.fetch() == FetchType.LAZY) {
                    late.add(type.getSimpleName() + "." + field.getName());
                }
            }
        }
        assertEquals(new ArrayList<>(), late);
    }
}
