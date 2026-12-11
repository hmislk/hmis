package com.divudi.service.institution;

import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.InstitutionType;
import com.divudi.core.data.dto.department.DepartmentResponseDTO;
import com.divudi.core.data.dto.department.DepartmentUpdateRequestDTO;
import com.divudi.core.data.dto.institution.InstitutionResponseDTO;
import com.divudi.core.data.dto.institution.InstitutionUpdateRequestDTO;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.DepartmentFacade;
import com.divudi.core.facade.InstitutionFacade;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests for the optional institutionCode / departmentCode update fields (#26747).
 */
public class BillNumberCodeUpdateTest {

    private static final class FakeInstitutionFacade extends InstitutionFacade {
        private final Map<Long, Institution> store = new HashMap<>();
        private int flushCalls;

        @Override
        public Institution find(Object id) {
            return store.get(id);
        }

        @Override
        public void editAndFlush(Institution entity) {
            flushCalls++;
        }
    }

    private static final class FakeDepartmentFacade extends DepartmentFacade {
        private final Map<Long, Department> store = new HashMap<>();
        private int flushCalls;

        @Override
        public Department find(Object id) {
            return store.get(id);
        }

        @Override
        public void editAndFlush(Department entity) {
            flushCalls++;
        }
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static InstitutionApiService institutionService(FakeInstitutionFacade facade) throws Exception {
        Institution existing = new Institution();
        existing.setId(3L);
        existing.setName("City Medical");
        existing.setCode("OLD");
        existing.setInstitutionCode("KEEP");
        existing.setInstitutionType(InstitutionType.Hospital);
        facade.store.put(3L, existing);
        InstitutionApiService service = new InstitutionApiService();
        setField(service, "institutionFacade", facade);
        return service;
    }

    private static DepartmentApiService departmentService(FakeDepartmentFacade facade) throws Exception {
        Department existing = new Department();
        existing.setId(102L);
        existing.setName("Main Pharmacy");
        existing.setCode("OLD");
        existing.setDepartmentCode("KEEP");
        existing.setDepartmentType(DepartmentType.Pharmacy);
        facade.store.put(102L, existing);
        DepartmentApiService service = new DepartmentApiService();
        setField(service, "departmentFacade", facade);
        return service;
    }

    @Test
    public void institutionCodeIsTrimmedAndSet() throws Exception {
        FakeInstitutionFacade facade = new FakeInstitutionFacade();
        InstitutionApiService service = institutionService(facade);
        InstitutionUpdateRequestDTO request = new InstitutionUpdateRequestDTO();
        request.setInstitutionCode("  CMC  ");
        InstitutionResponseDTO response = service.updateInstitution(3L, request, new WebUser());
        assertEquals("CMC", facade.store.get(3L).getInstitutionCode());
        assertEquals("CMC", response.getInstitutionCode());
        assertEquals("OLD", response.getCode());
    }

    @Test
    public void institutionCodeAbsentLeavesValueUnchanged() throws Exception {
        FakeInstitutionFacade facade = new FakeInstitutionFacade();
        InstitutionApiService service = institutionService(facade);
        InstitutionUpdateRequestDTO request = new InstitutionUpdateRequestDTO();
        request.setCode("NEWCODE");
        InstitutionResponseDTO response = service.updateInstitution(3L, request, new WebUser());
        assertEquals("KEEP", facade.store.get(3L).getInstitutionCode());
        assertEquals("KEEP", response.getInstitutionCode());
        assertEquals("NEWCODE", response.getCode());
    }

    @Test
    public void institutionCodeBlankIsRejected() throws Exception {
        FakeInstitutionFacade facade = new FakeInstitutionFacade();
        InstitutionApiService service = institutionService(facade);
        InstitutionUpdateRequestDTO request = new InstitutionUpdateRequestDTO();
        request.setCode("CHANGED");
        request.setInstitutionCode("   ");
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.updateInstitution(3L, request, new WebUser()));
        assertEquals("institutionCode cannot be empty", ex.getMessage());
        assertEquals("KEEP", facade.store.get(3L).getInstitutionCode());
        assertEquals("OLD", facade.store.get(3L).getCode());
        assertEquals(0, facade.flushCalls);
    }

    @Test
    public void departmentCodeIsTrimmedAndSet() throws Exception {
        FakeDepartmentFacade facade = new FakeDepartmentFacade();
        DepartmentApiService service = departmentService(facade);
        DepartmentUpdateRequestDTO request = new DepartmentUpdateRequestDTO();
        request.setDepartmentCode("  PH2 ");
        DepartmentResponseDTO response = service.updateDepartment(102L, request, new WebUser());
        assertEquals("PH2", facade.store.get(102L).getDepartmentCode());
        assertEquals("PH2", response.getDepartmentCode());
        assertEquals("OLD", response.getCode());
    }

    @Test
    public void departmentCodeAbsentLeavesValueUnchanged() throws Exception {
        FakeDepartmentFacade facade = new FakeDepartmentFacade();
        DepartmentApiService service = departmentService(facade);
        DepartmentUpdateRequestDTO request = new DepartmentUpdateRequestDTO();
        request.setCode("NEWCODE");
        DepartmentResponseDTO response = service.updateDepartment(102L, request, new WebUser());
        assertEquals("KEEP", facade.store.get(102L).getDepartmentCode());
        assertEquals("KEEP", response.getDepartmentCode());
    }

    private static Object readField(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    @Test
    public void institutionLegacyNullCodeIsNotStoredByResponse() throws Exception {
        FakeInstitutionFacade facade = new FakeInstitutionFacade();
        InstitutionApiService service = institutionService(facade);
        Institution stored = facade.store.get(3L);
        stored.setInstitutionCode(null);
        InstitutionUpdateRequestDTO request = new InstitutionUpdateRequestDTO();
        request.setAddress("New address");
        InstitutionResponseDTO response = service.updateInstitution(3L, request, new WebUser());
        assertEquals("OLD", response.getInstitutionCode());
        assertNull(readField(stored, "institutionCode"));

        InstitutionResponseDTO found = service.findInstitutionById(3L);
        assertEquals("OLD", found.getInstitutionCode());
        assertNull(readField(stored, "institutionCode"));
    }

    @Test
    public void departmentLegacyNullCodeIsNotStoredByResponse() throws Exception {
        FakeDepartmentFacade facade = new FakeDepartmentFacade();
        DepartmentApiService service = departmentService(facade);
        Department stored = facade.store.get(102L);
        stored.setDepartmentCode(null);
        DepartmentUpdateRequestDTO request = new DepartmentUpdateRequestDTO();
        request.setAddress("New address");
        DepartmentResponseDTO response = service.updateDepartment(102L, request, new WebUser());
        assertEquals("OLD", response.getDepartmentCode());
        assertNull(readField(stored, "departmentCode"));

        DepartmentResponseDTO found = service.findDepartmentById(102L);
        assertEquals("OLD", found.getDepartmentCode());
        assertNull(readField(stored, "departmentCode"));
    }

    @Test
    public void departmentCodeBlankIsRejected() throws Exception {
        FakeDepartmentFacade facade = new FakeDepartmentFacade();
        DepartmentApiService service = departmentService(facade);
        DepartmentUpdateRequestDTO request = new DepartmentUpdateRequestDTO();
        request.setDepartmentCode("");
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.updateDepartment(102L, request, new WebUser()));
        assertEquals("departmentCode cannot be empty", ex.getMessage());
        assertEquals("KEEP", facade.store.get(102L).getDepartmentCode());
        assertEquals(0, facade.flushCalls);
    }
}
