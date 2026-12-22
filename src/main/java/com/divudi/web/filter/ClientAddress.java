package com.divudi.web.filter;

import java.net.InetAddress;
import java.net.UnknownHostException;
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
        if (remote != null && isTrusted(remote, trustedProxies)) {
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

    /**
     * True when the remote address is in the list. Addresses are compared as
     * parsed IP literals, so "::1" matches "0:0:0:0:0:0:0:1", and any loopback
     * address matches a loopback entry. Entries that are not IP literals
     * (host names) are skipped; no name lookup is ever made.
     */
    static boolean isTrusted(String remote, List<String> trustedProxies) {
        if (remote == null || trustedProxies == null) {
            return false;
        }
        if (trustedProxies.contains(remote)) {
            return true;
        }
        InetAddress r = literal(remote);
        if (r == null) {
            return false;
        }
        for (String entry : trustedProxies) {
            InetAddress t = literal(entry);
            if (t != null && (t.equals(r) || (t.isLoopbackAddress() && r.isLoopbackAddress()))) {
                return true;
            }
        }
        return false;
    }

    /** Parses an IPv4 or IPv6 literal; null for anything else (never a DNS lookup). */
    private static InetAddress literal(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        if (t.isEmpty() || t.length() > MAX_LENGTH) {
            return null;
        }
        boolean colon = t.indexOf(':') >= 0;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            if (!(hex || c == ':' || c == '.')) {
                return null;
            }
            if (!colon && !((c >= '0' && c <= '9') || c == '.')) {
                return null;
            }
        }
        try {
            return InetAddress.getByName(t);
        } catch (UnknownHostException | RuntimeException e) {
            return null;
        }
    }
}
