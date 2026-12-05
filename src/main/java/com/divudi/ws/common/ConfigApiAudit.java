package com.divudi.ws.common;

import com.divudi.bean.common.ConfigOptionController;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

/**
 * Pure helpers that build the audit record for a configuration change made
 * through the configuration REST API. Secret values are masked with the same
 * rule the admin page uses ({@link ConfigOptionController#auditDisplay}).
 */
public final class ConfigApiAudit {

    public static final String ENTITY_TYPE = "ConfigOption";
    public static final String TRIGGER_CREATE = "Create Config Option (API)";
    public static final String TRIGGER_UPDATE = "Update Config Option (API)";

    private ConfigApiAudit() {
    }

    /**
     * State of one option for the audit record: key, scope, value type and
     * the value, masked when the key is secret.
     */
    public static Map<String, Object> state(String key, String scope, String valueType, String value) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("optionKey", key);
        m.put("scope", scope);
        m.put("valueType", valueType);
        // The key decides masking, not the type: a secret-named option keeps no
        // plain value, even a number or true/false (the stored type can differ
        // from the type of the written value).
        String maskType = ConfigOptionController.isSecretKey(key) ? "SECRET" : valueType;
        m.put("optionValue", ConfigOptionController.auditDisplay(key, maskType, value));
        return m;
    }

    /**
     * State a request wrote to an application-scoped option. The value must
     * already have the normalisation the setter applies (see storedLongText).
     */
    public static Map<String, Object> afterState(String key, String valueType, String value) {
        return state(key, "APPLICATION", valueType, value);
    }

    /** The LONG_TEXT value as the setter stores it: Jsoup basic safelist. */
    public static String storedLongText(String value) {
        return Jsoup.clean(value, Safelist.basic());
    }

    /** A new key has no earlier state, so the event is a create. */
    public static String trigger(Map<String, Object> before) {
        return before == null ? TRIGGER_CREATE : TRIGGER_UPDATE;
    }

    /** Client address for the record; never null. */
    public static String clientIp(String remoteAddr) {
        return remoteAddr == null || remoteAddr.trim().isEmpty() ? "Unknown" : remoteAddr.trim();
    }
}
