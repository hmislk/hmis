package com.divudi.ws.common;

import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class ConfigApiAuditTest {

    @Test
    public void plainKeyKeepsValue() {
        Map<String, Object> s = ConfigApiAudit.state("Some Feature", "APPLICATION", "BOOLEAN", "true");
        Assertions.assertEquals("Some Feature", s.get("optionKey"));
        Assertions.assertEquals("APPLICATION", s.get("scope"));
        Assertions.assertEquals("BOOLEAN", s.get("valueType"));
        Assertions.assertEquals("true", s.get("optionValue"));
    }

    @Test
    public void secretKeyValueIsMasked() {
        Map<String, Object> s = ConfigApiAudit.state("Payment Gateway - API Key", "APPLICATION", "SHORT_TEXT", "abc123-secret");
        Assertions.assertNotEquals("abc123-secret", s.get("optionValue"));
        Assertions.assertFalse(String.valueOf(s.get("optionValue")).contains("abc123"));
    }

    @Test
    public void emptyAndNullValuePassThrough() {
        Assertions.assertNull(ConfigApiAudit.state("K", "APPLICATION", "SHORT_TEXT", null).get("optionValue"));
        Assertions.assertEquals("", ConfigApiAudit.state("Some Token", "APPLICATION", "SHORT_TEXT", "").get("optionValue"));
    }

    @Test
    public void triggerIsCreateWhenNoBefore() {
        Assertions.assertEquals(ConfigApiAudit.TRIGGER_CREATE, ConfigApiAudit.trigger(null));
        Assertions.assertEquals(ConfigApiAudit.TRIGGER_UPDATE,
                ConfigApiAudit.trigger(ConfigApiAudit.state("K", "APPLICATION", "BOOLEAN", "true")));
    }

    @Test
    public void clientIpNeverNull() {
        Assertions.assertEquals("Unknown", ConfigApiAudit.clientIp(null));
        Assertions.assertEquals("Unknown", ConfigApiAudit.clientIp(" "));
        Assertions.assertEquals("10.1.2.3", ConfigApiAudit.clientIp("10.1.2.3"));
    }

    @Test
    public void afterStateIsApplicationScopedAndMasksSecrets() {
        Map<String, Object> s = ConfigApiAudit.afterState("Some Feature", "BOOLEAN", "false");
        Assertions.assertEquals("APPLICATION", s.get("scope"));
        Assertions.assertEquals("false", s.get("optionValue"));
        Assertions.assertNotEquals("abc123-secret",
                ConfigApiAudit.afterState("Payment Gateway - API Key", "SHORT_TEXT", "abc123-secret").get("optionValue"));
    }

    @Test
    public void storedLongTextIsSanitisedLikeTheSetter() {
        Assertions.assertEquals("<b>hi</b>", ConfigApiAudit.storedLongText("<b>hi</b><script>x()</script>"));
    }

    @Test
    public void secretKeyIsMaskedWhateverTheTypeOrValue() {
        for (String type : new String[]{"INTEGER", "SHORT_TEXT", "DOUBLE", "BOOLEAN", null}) {
            for (String v : new String[]{"123456", "12.5", "true"}) {
                Object shown = ConfigApiAudit.state("Payment Gateway - API Key", "APPLICATION", type, v).get("optionValue");
                Assertions.assertNotEquals(v, shown, type + "/" + v);
            }
        }
        Assertions.assertEquals("123456",
                ConfigApiAudit.afterState("Some Feature", "INTEGER", "123456").get("optionValue"));
    }
}
