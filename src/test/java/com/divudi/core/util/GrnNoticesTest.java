package com.divudi.core.util;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class GrnNoticesTest {

    private final Map<String, Object> session = new HashMap<>();

    @Test
    void bothOfTwoRefusalsStayReadable() {
        String first = GrnNotices.put(session, "one");
        String second = GrnNotices.put(session, "two");
        assertEquals("one", GrnNotices.get(session, first));
        assertEquals("one", GrnNotices.get(session, first));
        assertEquals("two", GrnNotices.get(session, second));
    }

    @Test
    void onlyAKnownKeyGivesAMessage() {
        assertNull(GrnNotices.get(session, null));
        assertNull(GrnNotices.get(session, "other"));
    }

    @Test
    void oldNoticesAreDropped() {
        String first = GrnNotices.put(session, "first");
        for (int i = 0; i < 10; i++) {
            GrnNotices.put(session, "later");
        }
        assertNull(GrnNotices.get(session, first));
    }
}
