package com.divudi.ws.common;

import com.divudi.bean.common.ApiKeyController;
import com.divudi.core.entity.ApiKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

public class ApiMembershipKeyTest {

    private ApiMembership api;

    @BeforeEach
    void setUp() {
        api = new ApiMembership();
        api.apiKeyController = new ApiKeyController() {
            @Override
            public ApiKey findApiKey(String keyValue) {
                return null;
            }
        };
    }

    @Test
    void refusesWithoutKey() {
        assertRefused(api.getPatient(null, "1"));
        assertRefused(api.getPatient("  ", "1"));
        assertRefused(api.getSavePatient(null, "Mr", "A", "Male", "1990-01-01", "B", "0700000000", "C"));
        assertRefused(api.getServiceValue(null));
        assertRefused(api.getPayForMembership(null, "1", "1", "R", "M"));
    }

    @Test
    void refusesUnknownKey() {
        assertRefused(api.getPatient("unknown", "1"));
    }

    private void assertRefused(String json) {
        assertTrue(json.contains("Unauthorized"), json);
    }
}
