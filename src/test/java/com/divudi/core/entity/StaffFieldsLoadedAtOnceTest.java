package com.divudi.core.entity;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import javax.persistence.Basic;
import javax.persistence.FetchType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** All simple fields of a staff member are loaded together with the staff member. */
class StaffFieldsLoadedAtOnceTest {

    @Test
    void allSimpleFieldsLoadWithTheStaffMember() {
        List<String> late = new ArrayList<>();
        for (Class<?> type : new Class<?>[]{Staff.class, Doctor.class, Consultant.class}) {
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
