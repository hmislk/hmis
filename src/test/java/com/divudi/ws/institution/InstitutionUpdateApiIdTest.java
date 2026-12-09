package com.divudi.ws.institution;

import com.divudi.bean.common.ApiKeyController;
import com.divudi.core.data.dto.department.DepartmentResponseDTO;
import com.divudi.core.data.dto.department.DepartmentUpdateRequestDTO;
import com.divudi.core.data.dto.institution.InstitutionResponseDTO;
import com.divudi.core.data.dto.institution.InstitutionUpdateRequestDTO;
import com.divudi.core.data.dto.site.SiteResponseDTO;
import com.divudi.core.data.dto.site.SiteUpdateRequestDTO;
import com.divudi.core.entity.ApiKey;
import com.divudi.core.entity.WebUser;
import com.divudi.service.institution.DepartmentApiService;
import com.divudi.service.institution.InstitutionApiService;
import com.divudi.service.institution.SiteApiService;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Date;
import javax.servlet.http.HttpServletRequest;
import javax.ws.rs.core.Response;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Unit tests verifying PUT /api/institutions/{id}, /api/departments/{id}, and
 * /api/sites/{id} accept payloads without id and reject mismatched ids with 400 (#26560).
 */
public class InstitutionUpdateApiIdTest {

    private static final String TEST_KEY = "valid-finance-key";

    private static final class Capture {
        int code;
        String errorMessage;
        Object successData;
    }

    private static HttpServletRequest validRequestContext() {
        return (HttpServletRequest) Proxy.newProxyInstance(
                HttpServletRequest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class},
                (proxy, method, args) -> "getHeader".equals(method.getName()) && args != null && args.length == 1
                        && "Finance".equals(args[0]) ? TEST_KEY : null);
    }

    private static ApiKeyController validApiKeyController() {
        WebUser user = new WebUser();
        user.setId(1L);
        user.setActivated(true);
        user.setRetired(false);

        ApiKey key = new ApiKey();
        key.setWebUser(user);
        key.setRetired(false);
        key.setDateOfExpiary(new Date(System.currentTimeMillis() + 3_600_000L));

        return new ApiKeyController() {
            @Override
            public ApiKey findApiKey(String keyValue) {
                return TEST_KEY.equals(keyValue) ? key : null;
            }
        };
    }

    private static void setField(Class<?> owner, Object target, String name, Object value) throws Exception {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    @Test
    public void institutionPutAcceptsBodyWithoutIdAndRejectsMismatchedId() throws Exception {
        Capture capture = new Capture();
        InstitutionUpdateRequestDTO[] seenRequest = new InstitutionUpdateRequestDTO[1];
        RuntimeException[] serviceFailure = new RuntimeException[1];

        InstitutionApiService service = new InstitutionApiService() {
            @Override
            public InstitutionResponseDTO updateInstitution(Long id, InstitutionUpdateRequestDTO request, WebUser user) throws Exception {
                if (serviceFailure[0] != null) {
                    throw serviceFailure[0];
                }
                seenRequest[0] = request;
                InstitutionResponseDTO dto = new InstitutionResponseDTO();
                dto.setId(id);
                dto.setCode(request.getCode());
                return dto;
            }
        };

        InstitutionApi api = new InstitutionApi() {
            @Override
            Response errorResponse(String message, int code) {
                capture.code = code;
                capture.errorMessage = message;
                capture.successData = null;
                return null;
            }

            @Override
            Response successResponse(Object data) {
                capture.code = 200;
                capture.errorMessage = null;
                capture.successData = data;
                return null;
            }
        };
        setField(InstitutionApi.class, api, "requestContext", validRequestContext());
        setField(InstitutionApi.class, api, "apiKeyController", validApiKeyController());
        setField(InstitutionApi.class, api, "institutionService", service);

        api.updateInstitution(3L, "{\"code\":\"X\"}");
        assertEquals(200, capture.code);
        assertNotNull(seenRequest[0]);
        assertEquals(3L, seenRequest[0].getId());
        assertEquals("X", ((InstitutionResponseDTO) capture.successData).getCode());

        api.updateInstitution(3L, "{\"id\":3,\"code\":\"Y\"}");
        assertEquals(200, capture.code);
        assertEquals(3L, seenRequest[0].getId());

        seenRequest[0] = null;
        api.updateInstitution(3L, "{\"id\":99,\"code\":\"Z\"}");
        assertEquals(400, capture.code);
        assertEquals("Path id and payload id mismatch", capture.errorMessage);
        assertNull(seenRequest[0]);

        serviceFailure[0] = new RuntimeException((String) null);
        api.updateInstitution(3L, "{\"code\":\"X\"}");
        assertEquals(500, capture.code);
        assertEquals("An error occurred: Unknown error", capture.errorMessage);
    }

    @Test
    public void departmentPutAcceptsBodyWithoutIdAndRejectsMismatchedIdSafely() throws Exception {
        Capture capture = new Capture();
        DepartmentUpdateRequestDTO[] seenRequest = new DepartmentUpdateRequestDTO[1];
        Exception[] serviceFailure = new Exception[1];

        DepartmentApiService service = new DepartmentApiService() {
            @Override
            public DepartmentResponseDTO updateDepartment(Long id, DepartmentUpdateRequestDTO request, WebUser user) throws Exception {
                if (serviceFailure[0] != null) {
                    throw serviceFailure[0];
                }
                seenRequest[0] = request;
                DepartmentResponseDTO dto = new DepartmentResponseDTO();
                dto.setId(id);
                dto.setCode(request.getCode());
                return dto;
            }
        };

        DepartmentApi api = new DepartmentApi() {
            @Override
            Response errorResponse(String message, int code) {
                capture.code = code;
                capture.errorMessage = message;
                capture.successData = null;
                return null;
            }

            @Override
            Response successResponse(Object data) {
                capture.code = 200;
                capture.errorMessage = null;
                capture.successData = data;
                return null;
            }
        };
        setField(DepartmentApi.class, api, "requestContext", validRequestContext());
        setField(DepartmentApi.class, api, "apiKeyController", validApiKeyController());
        setField(DepartmentApi.class, api, "departmentService", service);

        api.updateDepartment(102L, "{\"code\":\"PH02\"}");
        assertEquals(200, capture.code);
        assertNotNull(seenRequest[0]);
        assertEquals(102L, seenRequest[0].getId());

        seenRequest[0] = null;
        api.updateDepartment(102L, "{\"id\":500,\"code\":\"PH03\"}");
        assertEquals(400, capture.code);
        assertEquals("Path id and payload id mismatch", capture.errorMessage);
        assertNull(seenRequest[0]);

        serviceFailure[0] = new Exception("Department not found with ID: 102");
        api.updateDepartment(102L, "{\"code\":\"PH02\"}");
        assertEquals(404, capture.code);

        serviceFailure[0] = new RuntimeException((String) null);
        api.updateDepartment(102L, "{\"code\":\"PH02\"}");
        assertEquals(500, capture.code);
        assertEquals("An error occurred: Unknown error", capture.errorMessage);
    }

    @Test
    public void sitePutAcceptsBodyWithoutIdAndRejectsMismatchedId() throws Exception {
        Capture capture = new Capture();
        SiteUpdateRequestDTO[] seenRequest = new SiteUpdateRequestDTO[1];
        Exception[] serviceFailure = new Exception[1];

        SiteApiService service = new SiteApiService() {
            @Override
            public SiteResponseDTO updateSite(Long id, SiteUpdateRequestDTO request, WebUser user) throws Exception {
                if (serviceFailure[0] != null) {
                    throw serviceFailure[0];
                }
                seenRequest[0] = request;
                SiteResponseDTO dto = new SiteResponseDTO();
                dto.setId(id);
                dto.setCode(request.getCode());
                return dto;
            }
        };

        SiteApi api = new SiteApi() {
            @Override
            Response errorResponse(String message, int code) {
                capture.code = code;
                capture.errorMessage = message;
                capture.successData = null;
                return null;
            }

            @Override
            Response successResponse(Object data) {
                capture.code = 200;
                capture.errorMessage = null;
                capture.successData = data;
                return null;
            }
        };
        setField(SiteApi.class, api, "requestContext", validRequestContext());
        setField(SiteApi.class, api, "apiKeyController", validApiKeyController());
        setField(SiteApi.class, api, "siteService", service);

        api.updateSite(502L, "{\"code\":\"SITE02\"}");
        assertEquals(200, capture.code);
        assertNotNull(seenRequest[0]);
        assertEquals(502L, seenRequest[0].getId());

        seenRequest[0] = null;
        api.updateSite(502L, "{\"id\":888,\"code\":\"SITE03\"}");
        assertEquals(400, capture.code);
        assertEquals("Path id and payload id mismatch", capture.errorMessage);
        assertNull(seenRequest[0]);

        serviceFailure[0] = new Exception("Institution is not a site");
        api.updateSite(502L, "{\"code\":\"SITE02\"}");
        assertEquals(404, capture.code);
    }
}
