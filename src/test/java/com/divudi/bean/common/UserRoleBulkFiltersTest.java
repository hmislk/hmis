package com.divudi.bean.common;

import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.facade.DepartmentFacade;
import com.divudi.core.facade.InstitutionFacade;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for #26802 and #26803 on UserRoleManagementController and
 * user_role_bulk_operations.xhtml.
 */
class UserRoleBulkFiltersTest {

    @Test
    void allDepartmentsAndInstitutionsUseLoginDepartmentFiltersAndResetOnNavigate() throws Exception {
        UserRoleManagementController controller = new UserRoleManagementController();

        Department opd = new Department();
        opd.setId(10L);
        opd.setName("OPD");
        Institution hospital = new Institution();
        hospital.setId(20L);
        hospital.setName("Main Hospital");

        final String[] capturedDeptJpql = new String[1];
        final int[] deptCalls = new int[1];
        Field deptFacadeField = UserRoleManagementController.class.getDeclaredField("departmentFacade");
        deptFacadeField.setAccessible(true);
        deptFacadeField.set(controller, new DepartmentFacade() {
            @Override
            public List<Department> findByJpql(String jpql) {
                deptCalls[0]++;
                capturedDeptJpql[0] = jpql;
                return Collections.singletonList(opd);
            }
        });

        final String[] capturedInstJpql = new String[1];
        final int[] instCalls = new int[1];
        Field instFacadeField = UserRoleManagementController.class.getDeclaredField("institutionFacade");
        instFacadeField.setAccessible(true);
        instFacadeField.set(controller, new InstitutionFacade() {
            @Override
            public List<Institution> findByJpql(String jpql) {
                instCalls[0]++;
                capturedInstJpql[0] = jpql;
                return Collections.singletonList(hospital);
            }
        });

        List<Department> firstDepts = controller.getAllDepartments();
        assertEquals(1, firstDepts.size());
        assertSame(opd, firstDepts.get(0));
        assertSame(firstDepts, controller.getAllDepartments());
        assertEquals(1, deptCalls[0]);

        String deptJpql = capturedDeptJpql[0];
        assertTrue(deptJpql.contains("d.retired=false"), deptJpql);
        assertTrue(deptJpql.contains("(d.inactive=false or d.inactive is null)"), deptJpql);
        assertTrue(deptJpql.contains("from WebUserDepartment wd"), deptJpql);
        assertTrue(deptJpql.contains("wd.retired=false"), deptJpql);
        assertTrue(deptJpql.contains("wd.webUser.retired=false"), deptJpql);
        // Whole clauses: "not in" or a missing condition must fail the test.
        String loginDepartments = "select wd.department.id from WebUserDepartment wd "
                + "where wd.retired=false and wd.department is not null "
                + "and wd.webUser is not null and wd.webUser.retired=false)";
        assertTrue(deptJpql.contains("and d.id in (" + loginDepartments), deptJpql);

        List<Institution> firstInsts = controller.getInstitutions();
        assertEquals(1, firstInsts.size());
        assertSame(hospital, firstInsts.get(0));
        assertSame(firstInsts, controller.getInstitutions());
        assertEquals(1, instCalls[0]);

        String instJpql = capturedInstJpql[0];
        assertTrue(instJpql.contains("i.retired=false"), instJpql);
        assertTrue(instJpql.contains("(i.inactive=false or i.inactive is null)"), instJpql);
        assertTrue(instJpql.contains("(d.inactive=false or d.inactive is null)"), instJpql);
        assertTrue(instJpql.contains("from WebUser u"), instJpql);
        assertTrue(instJpql.contains("from WebUserDepartment wd"), instJpql);
        assertTrue(instJpql.contains("and (i.id in (select u.institution.id from WebUser u "
                + "where u.retired=false and u.institution is not null) "
                + "or i.id in (select d.institution.id from Department d "
                + "where d.retired=false and (d.inactive=false or d.inactive is null) "
                + "and d.institution is not null and d.id in (" + loginDepartments), instJpql);

        assertEquals("/admin/users/user_role_bulk_operations?faces-redirect=true",
                controller.navigateToBulkRoleOperations());
        controller.getAllDepartments();
        controller.getInstitutions();
        assertEquals(2, deptCalls[0]);
        assertEquals(2, instCalls[0]);
    }

    @Test
    void bulkOperationsPagePreventsDropdownOverflowAndKeepsDefaultCommand() throws Exception {
        String page = new String(
                Files.readAllBytes(Paths.get("src/main/webapp/admin/users/user_role_bulk_operations.xhtml")),
                StandardCharsets.UTF_8);

        assertTrue(page.contains("id=\"cmbFilterRole\""));
        assertTrue(page.contains("id=\"cmbFilterDepartment\""));
        assertTrue(page.contains("id=\"cmbFilterInstitution\""));
        assertTrue(page.contains("id=\"cmbBulkRole\""));

        int autoWidthCount = page.split("autoWidth=\"false\"", -1).length - 1;
        assertTrue(autoWidthCount >= 4, "Expected autoWidth=false on all 4 selectOneMenu filters, found " + autoWidthCount);
        assertTrue(page.contains("<p:defaultCommand target=\"btnFilterUsers\" />"));
        assertTrue(page.contains("id=\"chkBulkDepartments\""));
        // Check each control on its own: both use the same list, so one match on the page is not enough.
        assertControlUsesDepartmentList(page, "p:selectOneMenu", "cmbFilterDepartment");
        assertControlUsesDepartmentList(page, "p:selectManyCheckbox", "chkBulkDepartments");
        assertTrue(page.contains("#{userRoleManagementController.institutions}"));

        String deptJpql = UserRoleManagementController.ALL_DEPARTMENTS_JPQL;
        assertTrue(deptJpql.contains("d.name is not null"), deptJpql);
        assertTrue(deptJpql.contains("wd.department is not null"), deptJpql);
        assertTrue(deptJpql.contains("wd.webUser is not null"), deptJpql);

        String instJpql = UserRoleManagementController.INSTITUTIONS_JPQL;
        assertTrue(instJpql.contains("i.name is not null"), instJpql);
        assertTrue(instJpql.contains("u.institution is not null"), instJpql);
        assertTrue(instJpql.contains("d.institution is not null"), instJpql);
    }

    private static void assertControlUsesDepartmentList(String page, String tag, String id) {
        int idAt = page.indexOf("id=\"" + id + "\"");
        assertTrue(idAt >= 0, id + " is missing");
        int end = page.indexOf("</" + tag + ">", idAt);
        assertTrue(end > idAt, id + " must be a " + tag);
        String control = page.substring(idAt, end);
        int itemsAt = control.indexOf("<f:selectItems");
        assertTrue(itemsAt >= 0, id + " has no f:selectItems");
        assertTrue(control.substring(itemsAt).contains("value=\"#{userRoleManagementController.allDepartments}\""),
                id + " must list userRoleManagementController.allDepartments");
    }
}
