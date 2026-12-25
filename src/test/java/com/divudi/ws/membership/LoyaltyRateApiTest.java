package com.divudi.ws.membership;

import com.divudi.bean.common.ApiKeyController;
import com.divudi.core.data.ApiKeyType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.ApiKey;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.WebUserPrivilege;
import com.divudi.core.entity.membership.LoyaltyRate;
import com.divudi.core.entity.membership.MembershipScheme;
import com.divudi.core.facade.LoyaltyRateFacade;
import com.divudi.core.facade.MembershipSchemeFacade;
import com.divudi.core.facade.WebUserPrivilegeFacade;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoyaltyRateApiTest {

    private static final String KEY = "test-key";
    private static final String OPD = BillTypeAtomic.OPD_BILL_WITH_PAYMENT.name();

    private final List<LoyaltyRate> rows = new ArrayList<>();
    private int writes;
    private boolean privileged;
    private ApiKey apiKey;
    private WebUser user;
    private MembershipScheme scheme;
    private LoyaltyRateApi api;

    @BeforeEach
    void setUp() {
        privileged = true;
        user = new WebUser();
        user.setActivated(true);
        user.setDepartment(new Department());
        apiKey = new ApiKey();
        apiKey.setKeyType(ApiKeyType.Finance);
        apiKey.setWebUser(user);
        apiKey.setDateOfExpiary(new Date(System.currentTimeMillis() + 3_600_000L));
        scheme = new MembershipScheme();
        scheme.setId(7L);
        scheme.setName("Test Scheme");

        api = new LoyaltyRateApi();
        api.apiKeyController = new ApiKeyController() {
            @Override
            public ApiKey findApiKey(String keyValue) {
                return KEY.equals(keyValue) ? apiKey : null;
            }
        };
        api.membershipSchemeFacade = new MembershipSchemeFacade() {
            @Override
            public MembershipScheme findFirstByJpql(String jpql, Map<String, Object> parameters) {
                return scheme.getId().equals(parameters.get("id")) ? scheme : null;
            }
        };
        api.webUserPrivilegeFacade = new WebUserPrivilegeFacade() {
            @Override
            public List<WebUserPrivilege> findByJpql(String jpql, Map<String, Object> parameters) {
                return privileged ? Collections.singletonList(new WebUserPrivilege()) : new ArrayList<>();
            }
        };
        api.rateFacade = new LoyaltyRateFacade() {
            @Override
            public LoyaltyRate findFirstByJpql(String jpql, Map<String, Object> parameters) {
                return rows.stream().filter(r -> !r.isRetired()).findFirst().orElse(null);
            }

            @Override
            public List<LoyaltyRate> findByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                assertTrue(jpql.contains("r.retired=false"));
                List<LoyaltyRate> active = new ArrayList<>();
                rows.stream().filter(r -> !r.isRetired()).forEach(active::add);
                return active;
            }

            @Override
            public void create(LoyaltyRate entity) {
                writes++;
                entity.setId((long) rows.size() + 1);
                rows.add(entity);
            }

            @Override
            public void edit(LoyaltyRate entity) {
                writes++;
            }

            @Override
            public int updateByJpql(String jpql, Map<String, Object> parameters) {
                writes++;
                rows.forEach(r -> {
                    r.setRetired(true);
                    r.setRetirer((WebUser) parameters.get("u"));
                    r.setRetiredAt((Date) parameters.get("now"));
                });
                return rows.size();
            }
        };
    }

    private static String body(Object schemeId, String billType, String rate) {
        return "{\"membershipSchemeId\":" + schemeId + ",\"billTypeAtomic\":\"" + billType
                + "\",\"ratePercent\":" + rate + "}";
    }

    private void assertRejected(int code, String key, String body) {
        LoyaltyRateApi.Result result = api.setRate(key, body);
        assertEquals(code, result.code, String.valueOf(result.body));
        assertEquals("error", result.body.get("status"));
        assertEquals(0, writes);
        assertTrue(rows.isEmpty());
    }

    @Test
    void missingOrUnknownKeyIsRejected() {
        assertRejected(401, null, body(7, OPD, "1"));
        assertRejected(401, " ", body(7, OPD, "1"));
        assertRejected(401, "other", body(7, OPD, "1"));
        assertEquals(401, api.listRates(null, null).code);
        assertEquals(401, api.listMembershipSchemes("other").code);
    }

    @Test
    void keyOfAnotherTypeIsRejected() {
        for (ApiKeyType type : ApiKeyType.values()) {
            if (type != ApiKeyType.Finance) {
                apiKey.setKeyType(type);
                assertRejected(401, KEY, body(7, OPD, "1"));
                assertEquals(401, api.listRates(KEY, null).code);
            }
        }
    }

    @Test
    void expiredKeyRetiredKeyAndInactiveUserAreRejected() {
        apiKey.setDateOfExpiary(new Date(0));
        assertRejected(401, KEY, body(7, OPD, "1"));
        apiKey.setDateOfExpiary(new Date(System.currentTimeMillis() + 3_600_000L));
        apiKey.setRetired(true);
        assertRejected(401, KEY, body(7, OPD, "1"));
        apiKey.setRetired(false);
        user.setActivated(false);
        assertRejected(401, KEY, body(7, OPD, "1"));
    }

    @Test
    void userWithoutPrivilegeCannotWrite() {
        privileged = false;
        assertRejected(403, KEY, body(7, OPD, "1"));
        privileged = true;
        user.setDepartment(null);
        assertRejected(403, KEY, body(7, OPD, "1"));
    }

    @Test
    void invalidInputSavesNothing() {
        assertRejected(400, KEY, null);
        assertRejected(400, KEY, "");
        assertRejected(400, KEY, "{}");
        assertRejected(400, KEY, "not json");
        assertRejected(400, KEY, "[1]");
        assertRejected(400, KEY, body(99, OPD, "1"));
        assertRejected(400, KEY, body("\"abc\"", OPD, "1"));
        assertRejected(400, KEY, body(7, "NO_SUCH_TYPE", "1"));
        assertRejected(400, KEY, body(7, BillTypeAtomic.PACKAGE_OPD_BILL_WITH_PAYMENT.name(), "1"));
        assertRejected(400, KEY, body(7, OPD, "-0.1"));
        assertRejected(400, KEY, body(7, OPD, "100.001"));
        assertRejected(400, KEY, body(7, OPD, "0.0001"));
        assertRejected(400, KEY, body(7, OPD, "\"NaN\""));
        assertRejected(400, KEY, body(7, OPD, "null"));
        assertRejected(400, KEY, "{\"membershipSchemeId\":7,\"billTypeAtomic\":\"" + OPD + "\"}");
    }

    @Test
    void valueThatADoubleWouldTurnIntoZeroDoesNotRetireTheRate() {
        api.setRate(KEY, body(7, OPD, "1.5"));
        writes = 0;
        for (String rate : new String[]{"1e-400", "\"1e-400\"", "-1e-400", "100.0000000000000000001", "1e400"}) {
            assertEquals(400, api.setRate(KEY, body(7, OPD, rate)).code, rate);
        }
        assertEquals(0, writes);
        assertFalse(rows.get(0).isRetired());
        assertEquals(1.5, rows.get(0).getRatePercent());
    }

    @Test
    void everyWayToWriteZeroStillRetires() {
        for (String zero : new String[]{"0", "0.000", "\"0\"", "0e-400", "-0.0"}) {
            rows.clear();
            api.setRate(KEY, body(7, OPD, "1.5"));
            assertEquals(200, api.setRate(KEY, body(7, OPD, zero)).code, zero);
            assertTrue(rows.get(0).isRetired(), zero);
        }
    }

    @Test
    void createThenUpdateKeepsOneRowAndRecordsTheCreator() {
        assertEquals(200, api.setRate(KEY, body(7, OPD, "0.5")).code);
        assertEquals(200, api.setRate(KEY, body(7, OPD, "100")).code);
        assertEquals(1, rows.size());
        assertEquals(100.0, rows.get(0).getRatePercent());
        assertSame(user, rows.get(0).getCreater());
        assertTrue(rows.get(0).getCreatedAt() != null);
    }

    @Test
    void zeroRetiresTheRateAndRecordsTheRetirer() {
        api.setRate(KEY, body(7, OPD, "2.125"));
        assertEquals(200, api.setRate(KEY, body(7, OPD, "0")).code);
        assertTrue(rows.get(0).isRetired());
        assertSame(user, rows.get(0).getRetirer());
        assertTrue(rows.get(0).getRetiredAt() != null);
        assertTrue(((List<?>) api.listRates(KEY, null).body.get("data")).isEmpty());
    }

    @Test
    void zeroWithoutARateWritesNothing() {
        assertEquals(200, api.setRate(KEY, body(7, OPD, "0")).code);
        assertEquals(0, writes);
    }

    @Test
    void listReturnsSchemeBillTypeAndRate() {
        api.setRate(KEY, body(7, OPD, "1.5"));
        LoyaltyRateApi.Result result = api.listRates(KEY, "7");
        assertEquals(200, result.code);
        Map<?, ?> row = (Map<?, ?>) ((List<?>) result.body.get("data")).get(0);
        assertEquals(7L, row.get("membershipSchemeId"));
        assertEquals("Test Scheme", row.get("membershipSchemeName"));
        assertEquals(OPD, row.get("billTypeAtomic"));
        assertEquals(1.5, row.get("ratePercent"));
        assertEquals(400, api.listRates(KEY, "x").code);
    }
}
