package com.divudi.service.institution;

import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.InstitutionType;
import com.divudi.core.data.dto.department.DepartmentResponseDTO;
import com.divudi.core.data.dto.department.DepartmentUpdateRequestDTO;
import com.divudi.core.data.dto.institution.InstitutionResponseDTO;
import com.divudi.core.data.dto.institution.InstitutionUpdateRequestDTO;
import com.divudi.core.data.dto.site.SiteResponseDTO;
import com.divudi.core.data.dto.site.SiteUpdateRequestDTO;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests verifying path/payload ID reconciliation in institution, department,
 * and site update services (#26560).
 */
public class InstitutionUpdateServiceIdTest {

    private static final class RecordingInstitutionFacade extends InstitutionFacade {
        private final Map<Long, Institution> store = new HashMap<>();
        private int editCalls;
        private int editAndFlushCalls;

        @Override
        public Institution find(Object id) {
            return store.get(id);
        }

        @Override
        public void edit(Institution entity) {
            editCalls++;
            store.put(entity.getId(), entity);
        }

        @Override
        public void editAndFlush(Institution entity) {
            editAndFlushCalls++;
            store.put(entity.getId(), entity);
        }
    }

    private static final class RecordingDepartmentFacade extends DepartmentFacade {
        private final Map<Long, Department> store = new HashMap<>();
        private int editAndFlushCalls;

        @Override
        public Department find(Object id) {
            return store.get(id);
        }

        @Override
        public void editAndFlush(Department entity) {
            editAndFlushCalls++;
            store.put(entity.getId(), entity);
        }
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    @Test
    public void updateInstitutionPopulatesMissingIdFromPathAndRejectsMismatch() throws Exception {
        RecordingInstitutionFacade facade = new RecordingInstitutionFacade();
        Institution existing = new Institution();
        existing.setId(3L);
        existing.setName("City Medical");
        existing.setCode("OLD");
        existing.setInstitutionType(InstitutionType.Hospital);
        facade.store.put(3L, existing);

        InstitutionApiService service = new InstitutionApiService();
        setField(service, "institutionFacade", facade);
        WebUser user = new WebUser();

        InstitutionUpdateRequestDTO noIdRequest = new InstitutionUpdateRequestDTO();
        noIdRequest.setCode("X");
        InstitutionResponseDTO response = service.updateInstitution(3L, noIdRequest, user);

        assertEquals(3L, noIdRequest.getId());
        assertEquals(3L, response.getId());
        assertEquals("X", response.getCode());
        assertEquals(1, facade.editAndFlushCalls);

        InstitutionUpdateRequestDTO mismatchedRequest = new InstitutionUpdateRequestDTO();
        mismatchedRequest.setId(99L);
        mismatchedRequest.setCode("Y");
        IllegalArgumentException mismatchEx = assertThrows(
                IllegalArgumentException.class,
                () -> service.updateInstitution(3L, mismatchedRequest, user));
        assertTrue(mismatchEx.getMessage().contains("mismatch"));
        assertEquals(1, facade.editAndFlushCalls);
    }

    @Test
    public void updateDepartmentPopulatesMissingIdFromPathAndRejectsMismatch() throws Exception {
        RecordingDepartmentFacade facade = new RecordingDepartmentFacade();
        Department existing = new Department();
        existing.setId(102L);
        existing.setName("Main Pharmacy");
        existing.setCode("OLD");
        existing.setDepartmentType(DepartmentType.Pharmacy);
        facade.store.put(102L, existing);

        DepartmentApiService service = new DepartmentApiService();
        setField(service, "departmentFacade", facade);
        WebUser user = new WebUser();

        DepartmentUpdateRequestDTO noIdRequest = new DepartmentUpdateRequestDTO();
        noIdRequest.setCode("PH02");
        DepartmentResponseDTO response = service.updateDepartment(102L, noIdRequest, user);

        assertEquals(102L, noIdRequest.getId());
        assertEquals(102L, response.getId());
        assertEquals("PH02", response.getCode());
        assertEquals(1, facade.editAndFlushCalls);

        DepartmentUpdateRequestDTO mismatchedRequest = new DepartmentUpdateRequestDTO();
        mismatchedRequest.setId(555L);
        IllegalArgumentException mismatchEx = assertThrows(
                IllegalArgumentException.class,
                () -> service.updateDepartment(102L, mismatchedRequest, user));
        assertTrue(mismatchEx.getMessage().contains("mismatch"));
        assertEquals(1, facade.editAndFlushCalls);
    }

    @Test
    public void updateSitePopulatesMissingIdFromPathAndRejectsMismatch() throws Exception {
        RecordingInstitutionFacade facade = new RecordingInstitutionFacade();
        Institution site = new Institution();
        site.setId(502L);
        site.setName("Branch Campus");
        site.setCode("SITE01");
        site.setInstitutionType(InstitutionType.Site);
        facade.store.put(502L, site);

        SiteApiService service = new SiteApiService();
        setField(service, "institutionFacade", facade);
        WebUser user = new WebUser();

        SiteUpdateRequestDTO noIdRequest = new SiteUpdateRequestDTO();
        noIdRequest.setCode("SITE02");
        SiteResponseDTO response = service.updateSite(502L, noIdRequest, user);

        assertEquals(502L, noIdRequest.getId());
        assertEquals(502L, response.getId());
        assertEquals("SITE02", response.getCode());
        assertEquals(1, facade.editCalls);

        SiteUpdateRequestDTO mismatchedRequest = new SiteUpdateRequestDTO();
        mismatchedRequest.setId(777L);
        IllegalArgumentException mismatchEx = assertThrows(
                IllegalArgumentException.class,
                () -> service.updateSite(502L, mismatchedRequest, user));
        assertTrue(mismatchEx.getMessage().contains("mismatch"));
        assertEquals(1, facade.editCalls);
    }
}
