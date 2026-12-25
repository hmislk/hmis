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

    /**
     * Parses an IPv4 or IPv6 literal by hand and builds the address from
     * bytes; null for anything else. It never calls getByName, so no name
     * lookup can happen.
     */
    static InetAddress literal(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        if (t.isEmpty() || t.length() > MAX_LENGTH) {
            return null;
        }
        byte[] bytes = t.indexOf(':') >= 0 ? ipv6(t) : ipv4(t);
        if (bytes == null) {
            return null;
        }
        try {
            return InetAddress.getByAddress(bytes);
        } catch (UnknownHostException | RuntimeException e) {
            return null;
        }
    }

    /** Exactly four decimal parts of 1-3 digits, each 0-255. */
    private static byte[] ipv4(String t) {
        String[] parts = t.split("\\.", -1);
        if (parts.length != 4) {
            return null;
        }
        byte[] out = new byte[4];
        for (int i = 0; i < 4; i++) {
            String p = parts[i];
            if (p.length() < 1 || p.length() > 3) {
                return null;
            }
            int v = 0;
            for (int j = 0; j < p.length(); j++) {
                char c = p.charAt(j);
                if (c < '0' || c > '9') {
                    return null;
                }
                v = v * 10 + (c - '0');
            }
            if (v > 255) {
                return null;
            }
            out[i] = (byte) v;
        }
        return out;
    }

    /** IPv6 text with optional "::" and optional trailing dotted-quad; no scope id. */
    private static byte[] ipv6(String t) {
        int dbl = t.indexOf("::");
        if (dbl >= 0 && t.indexOf("::", dbl + 1) >= 0) {
            return null;
        }
        String head = dbl >= 0 ? t.substring(0, dbl) : t;
        String tail = dbl >= 0 ? t.substring(dbl + 2) : "";
        int[] h = groups(head, dbl < 0);
        int[] l = groups(tail, true);
        if (h == null || l == null) {
            return null;
        }
        // a dotted-quad may only end the address, i.e. the last group of the tail (or of the head when no "::")
        int total = h.length + l.length;
        if (dbl >= 0 ? total > 7 : total != 8) {
            return null;
        }
        int[] all = new int[8];
        System.arraycopy(h, 0, all, 0, h.length);
        System.arraycopy(l, 0, all, 8 - l.length, l.length);
        byte[] out = new byte[16];
        for (int i = 0; i < 8; i++) {
            out[2 * i] = (byte) (all[i] >> 8);
            out[2 * i + 1] = (byte) all[i];
        }
        return out;
    }

    /** Colon-separated 16-bit hex groups; a final dotted-quad counts as two groups when allowed. */
    private static int[] groups(String part, boolean quadAllowed) {
        if (part.isEmpty()) {
            return new int[0];
        }
        String[] items = part.split(":", -1);
        java.util.List<Integer> out = new java.util.ArrayList<>();
        for (int i = 0; i < items.length; i++) {
            String g = items[i];
            if (g.indexOf('.') >= 0) {
                if (i != items.length - 1 || !quadAllowed) {
                    return null;
                }
                byte[] q = ipv4(g);
                if (q == null) {
                    return null;
                }
                out.add(((q[0] & 255) << 8) | (q[1] & 255));
                out.add(((q[2] & 255) << 8) | (q[3] & 255));
                continue;
            }
            if (g.length() < 1 || g.length() > 4) {
                return null;
            }
            int v = 0;
            for (int j = 0; j < g.length(); j++) {
                int d = Character.digit(g.charAt(j), 16);
                if (d < 0 || g.charAt(j) > 'f') {
                    return null;
                }
                v = v * 16 + d;
            }
            out.add(v);
        }
        int[] r = new int[out.size()];
        for (int i = 0; i < r.length; i++) {
            r[i] = out.get(i);
        }
        return r;
    }
}
