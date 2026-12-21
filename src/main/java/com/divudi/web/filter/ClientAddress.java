package com.divudi.web.filter;

import java.util.List;
import javax.servlet.http.HttpServletRequest;

/**
 * Finds the address of the real client. The X-Real-IP header is used only when
 * the request comes from a trusted proxy address; any other caller could set
 * the header to anything.
 */
public final class ClientAddress {

    private static final int MAX_LENGTH = 45;

    private ClientAddress() {
    }

    /** Client address; "unknown" when the container gives none. Never null. */
    public static String resolve(HttpServletRequest request, List<String> trustedProxies) {
        String remote = request.getRemoteAddr();
        if (remote != null && trustedProxies != null && trustedProxies.contains(remote)) {
            String forwarded = request.getHeader("X-Real-IP");
            if (forwarded != null) {
                forwarded = forwarded.trim();
                if (!forwarded.isEmpty() && forwarded.length() <= MAX_LENGTH) {
                    return forwarded;
                }
            }
        }
        return remote == null ? "unknown" : remote;
    }
}
