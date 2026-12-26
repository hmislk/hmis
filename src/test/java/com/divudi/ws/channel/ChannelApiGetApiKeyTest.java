package com.divudi.ws.channel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.data.ApiKeyType;
import com.divudi.core.entity.ApiKey;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.ApiKeyFacade;
import com.divudi.service.ChannelService;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// Hardening: which key POST /channel/getApiKey returns, renews or refuses.
class ChannelApiGetApiKeyTest {

    private static final String REFUSAL = "Ask the hospital to create an API key";

    private final List<ApiKey> stored = new ArrayList<>();
    private final List<ApiKey> created = new ArrayList<>();
    private final Institution keyInstitution = new Institution();
    private WebUser user;
    private ChannelApi api;

    @BeforeEach
    void setUp() throws Exception {
        user = new WebUser();
        user.setActivated(true);

        ChannelService service = new ChannelService();
        // Returns every stored row, so the tests also prove the in-code type and retired filters.
        ApiKeyFacade facade = new ApiKeyFacade() {
            @Override
            public List<ApiKey> findByJpql(String jpql, Map<String, Object> parameters) {
                return new ArrayList<>(stored);
            }

            @Override
            public void create(ApiKey entity) {
                created.add(entity);
            }
        };
        set(ChannelService.class, service, "apiKeyFacade", facade);
        api = new ChannelApi();
        set(ChannelApi.class, api, "channelService", service);
    }

    private static void set(Class<?> type, Object target, String name, Object value) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static Date daysFromToday(int days) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DATE, days);
        return c.getTime();
    }

    private ApiKey key(ApiKeyType type, String value, int days) {
        ApiKey k = new ApiKey();
        k.setId((long) stored.size() + 1);
        k.setWebUser(user);
        k.setKeyType(type);
        k.setKeyValue(value);
        k.setDateOfExpiary(daysFromToday(days));
        stored.add(k);
        return k;
    }

    private Map<String, String> call() {
        return api.tokenKeyReply(user, "agent");
    }

    private void assertRefused() {
        assertNull(call());
        assertTrue(created.isEmpty());
    }

    @Test
    void validTokenKeyIsReturned() {
        ApiKey k = key(ApiKeyType.Token, "t1", 30);
        Map<String, String> r = call();
        assertEquals("t1", r.get("value"));
        assertEquals("Token", r.get("key"));
        assertEquals("agent", r.get("userName"));
        assertEquals(k.getDateOfExpiary().toString(), r.get("expiryDate"));
        assertEquals(4, r.size());
        assertTrue(created.isEmpty());
    }

    @Test
    void latestExpiryWins() {
        key(ApiKeyType.Token, "soon", 5);
        key(ApiKeyType.Token, "late", 90);
        key(ApiKeyType.Token, "middle", 30);
        key(ApiKeyType.Finance, "other", 900);
        key(ApiKeyType.Token, "retired", 900).setRetired(true);
        for (int i = 0; i < 20; i++) {
            assertEquals("late", call().get("value"));
        }
        assertTrue(created.isEmpty());
    }

    @Test
    void keysOfOtherTypesOnlyAreRefused() {
        for (ApiKeyType t : ApiKeyType.values()) {
            if (t != ApiKeyType.Token) {
                key(t, t.name(), 100);
                key(t, t.name() + "-old", -100);
            }
        }
        assertRefused();
    }

    @Test
    void expiredTokenKeyIsRenewedWithItsInstitution() {
        key(ApiKeyType.Token, "older", -400).setInstitution(new Institution());
        key(ApiKeyType.Token, "old", -10).setInstitution(keyInstitution);
        key(ApiKeyType.Finance, "other", 100).setInstitution(new Institution());
        Map<String, String> r = call();
        assertEquals(1, created.size());
        ApiKey n = created.get(0);
        assertSame(keyInstitution, n.getInstitution());
        assertSame(user, n.getWebUser());
        assertSame(user, n.getCreater());
        assertNotNull(n.getCreatedAt());
        assertEquals(ApiKeyType.Token, n.getKeyType());
        assertFalse(n.isRetired());
        assertTrue(n.getDateOfExpiary().after(daysFromToday(360)));
        assertTrue(n.getDateOfExpiary().before(daysFromToday(368)));
        assertEquals(n.getKeyValue(), r.get("value"));
        assertEquals(3, r.size());
    }

    @Test
    void renewalKeepsAnEmptyInstitution() {
        key(ApiKeyType.Token, "old", -10);
        assertNotNull(call());
        assertNull(created.get(0).getInstitution());
    }

    @Test
    void keyEndingTodayCountsAsExpired() {
        key(ApiKeyType.Token, "today", 0);
        Map<String, String> r = call();
        assertEquals(1, created.size());
        assertEquals(created.get(0).getKeyValue(), r.get("value"));
    }

    @Test
    void tokenKeyRuleCaseOne() {
        key(ApiKeyType.Token, "noExpiry", 1).setDateOfExpiary(null);
        Map<String, String> r = call();
        assertEquals(1, created.size());
        assertEquals(created.get(0).getKeyValue(), r.get("value"));
    }

    @Test
    void retiredTokenKeysOnlyAreRefused() {
        key(ApiKeyType.Token, "valid", 100).setRetired(true);
        key(ApiKeyType.Token, "expired", -100).setRetired(true);
        assertRefused();
    }

    @Test
    void noKeysIsRefused() {
        assertRefused();
    }

    @Test
    void accountThatIsNotActivatedIsRefused() {
        key(ApiKeyType.Token, "t1", 30);
        user.setActivated(false);
        assertRefused();
    }

    // Source check: building a JAX-RS response needs a server runtime.
    @Test
    void loginRuleCaseOne() throws Exception {
        String src = new String(Files.readAllBytes(
                Paths.get("src/main/java/com/divudi/ws/channel/ChannelApi.java")), StandardCharsets.UTF_8);
        int start = src.indexOf("public Response getApiKeyWithRenewal(");
        int end = src.indexOf("Map<String, String> tokenKeyReply(", start);
        String body = src.substring(start, end);
        int refusal = body.indexOf("commonFunctionToErrorResponse(\"Authentication failed\")");
        assertTrue(refusal > 0);
        assertTrue(body.indexOf("Response.Status.UNAUTHORIZED", refusal) > refusal);
        assertTrue(body.indexOf("tokenKeyReply(user") > refusal);
        assertTrue(body.contains("\"Ask the hospital to create an API key\""));
    }
}
