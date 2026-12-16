package com.divudi.core.data;

import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.WebUser;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Agencies and online booking agents have no departments of their own. A user
 * of such an institution gets a department of that institution, never the
 * department of the administrator who creates the user. Issue #26964.
 */
public final class AgencyDepartments {

    private AgencyDepartments() {
    }

    public static boolean appliesTo(Institution institution) {
        return institution != null
                && (institution.getInstitutionType() == InstitutionType.Agency
                || institution.getInstitutionType() == InstitutionType.OnlineBookingAgent);
    }

    /** Drops retired and inactive departments: a user cannot log in with one. */
    public static List<Department> usable(List<Department> departments) {
        return departments.stream()
                .filter(d -> !d.isRetired() && !d.isInactive())
                .collect(Collectors.toList());
    }

    /**
     * The department to reuse: the selected one if it belongs to the
     * institution, else the only one, else the one named after the institution.
     *
     * @param existing the institution's usable departments
     * @return null when there is no single clear choice
     */
    public static Department choose(Institution institution, Department selected, List<Department> existing) {
        if (selected != null && existing.contains(selected)) {
            return selected;
        }
        if (existing.size() == 1) {
            return existing.get(0);
        }
        for (Department d : existing) {
            if (d.getName() != null && d.getName().equalsIgnoreCase(institution.getName())) {
                return d;
            }
        }
        return null;
    }

    /** A new department for the institution, not yet saved. */
    public static Department newFor(Institution institution, WebUser creater) {
        Department d = new Department();
        d.setName(institution.getName());
        d.setInstitution(institution);
        d.setDepartmentType(DepartmentType.Other);
        d.setCreater(creater);
        d.setCreatedAt(new Date());
        return d;
    }
}
