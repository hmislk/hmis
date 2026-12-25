package com.divudi.core.data;

import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Issue #26964. */
class AgencyDepartmentsTest {

    private static Institution institution(InstitutionType type) {
        Institution i = new Institution();
        i.setName("Sample Agency");
        i.setInstitutionType(type);
        return i;
    }

    private static Department department(long id, String name) {
        Department d = new Department();
        d.setId(id);
        d.setName(name);
        return d;
    }

    @Test
    void appliesToAgenciesAndOnlineBookingAgentsOnly() {
        assertTrue(AgencyDepartments.appliesTo(institution(InstitutionType.Agency)));
        assertTrue(AgencyDepartments.appliesTo(institution(InstitutionType.OnlineBookingAgent)));
        assertFalse(AgencyDepartments.appliesTo(institution(InstitutionType.Company)));
        assertFalse(AgencyDepartments.appliesTo(null));
    }

    @Test
    void neverKeepsADepartmentOfAnotherInstitution() {
        Department adminDepartment = department(1, "Office");
        assertNull(AgencyDepartments.choose(institution(InstitutionType.Agency),
                adminDepartment, Collections.<Department>emptyList()));
    }

    @Test
    void reusesTheSelectedTheOnlyOrTheNamesakeDepartment() {
        Institution agency = institution(InstitutionType.Agency);
        Department a = department(2, "A");
        Department namesake = department(3, "sample agency");
        assertSame(a, AgencyDepartments.choose(agency, a, Arrays.asList(a, namesake)));
        assertSame(a, AgencyDepartments.choose(agency, null, Collections.singletonList(a)));
        assertSame(namesake, AgencyDepartments.choose(agency, null, Arrays.asList(a, namesake)));
        assertNull(AgencyDepartments.choose(agency, null, Arrays.asList(a, department(4, "B"))));
    }

    @Test
    void skipsInactiveAndRetiredDepartments() {
        Department active = department(2, "A");
        Department inactive = department(3, "Sample Agency");
        inactive.setInactive(true);
        Department retired = department(4, "B");
        retired.setRetired(true);
        assertEquals(Collections.singletonList(active),
                AgencyDepartments.usable(Arrays.asList(inactive, active, retired)));
        assertTrue(AgencyDepartments.usable(Collections.singletonList(inactive)).isEmpty());
    }

    @Test
    void namesTheNewDepartmentAfterTheInstitution() {
        Institution agency = institution(InstitutionType.Agency);
        Department d = AgencyDepartments.newFor(agency, null);
        assertEquals("Sample Agency", d.getName());
        assertSame(agency, d.getInstitution());
        assertEquals(DepartmentType.Other, d.getDepartmentType());
    }
}
