package com.divudi.core.util;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Messages for a page that is left with a redirect (#23810). The JSF flash loses
 * them when the redirect is already sent, or when two requests of one page are
 * refused together. The text stays in the session, and only its key goes into
 * the address of the next page. Reading does not remove it, because the browser
 * can load that page after a second refusal replaced the first load.
 */
public final class GrnNotices {

    private static final String SESSION_KEY = "grnNotices";
    private static final int KEPT = 10;

    private GrnNotices() {
    }

    /**
     * @return the key of the message
     */
    public static synchronized String put(Map<String, Object> session, String message) {
        LinkedHashMap<String, String> notices = new LinkedHashMap<>(read(session));
        while (notices.size() >= KEPT) {
            notices.remove(notices.keySet().iterator().next());
        }
        String key = UUID.randomUUID().toString();
        notices.put(key, message);
        session.put(SESSION_KEY, notices);
        return key;
    }

    /**
     * @return the message of this key, or null
     */
    public static synchronized String get(Map<String, Object> session, String key) {
        return key == null ? null : read(session).get(key);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> read(Map<String, Object> session) {
        Object notices = session.get(SESSION_KEY);
        return notices == null ? new LinkedHashMap<>() : (Map<String, String>) notices;
    }
}
