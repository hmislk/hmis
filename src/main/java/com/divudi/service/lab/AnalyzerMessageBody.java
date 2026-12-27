package com.divudi.service.lab;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Makes the text to store and the hash of a raw analyzer message. Pure
 * functions, no database.
 *
 * <ul>
 * <li>Login data (any key named username or password at any depth, any case,
 * and the whole limsSettings object, which has the server address too) and
 * the patientRecord are removed before anything else. The address and the
 * headers of the request are never given to this class.</li>
 * <li>The hash is the SHA-256 of a canonical text: JSON with sorted keys and
 * without issuedDate; HL7 without MSH-7 (time) and MSH-10 (control id);
 * ASTM without the time field of the H record (H-14); mwapi is the machine
 * name, a line break and the message. It is computed before the images are
 * replaced.</li>
 * <li>An image value (starts with ^Image^, or is longer than 4,000
 * characters, or is an HL7 OBX ED value) is stored as
 * "[image sha256=... size=...]".</li>
 * </ul>
 */
public final class AnalyzerMessageBody {

    /** A value longer than this is taken as an image or a blob. */
    public static final int MAX_VALUE_LENGTH = 4000;
    /** A stored body longer than this is stored as its hash and size. */
    public static final int MAX_BODY_LENGTH = 1_000_000;
    private static final String IMAGE_START = "^Image^";
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final String SEGMENT_BREAK = "\r\n|\r|\n";

    private AnalyzerMessageBody() {
    }

    /** The result of the preparation of one message. */
    public static final class Prepared {

        /** The text to store: no login data, no image data. */
        public String storedBody;
        /** SHA-256 in lower case hex. */
        public String hash;
        /** The id the sender gave to the message (HL7 MSH-10), or null. */
        public String messageId;
        /** Name and ids of the sending analyzer as the message gave them, or null. */
        public String analyzerText;
    }

    // ---------------------------------------------------------------- JSON

    /**
     * A JSON object (test_results bundle, observation).
     *
     * @throws IllegalArgumentException when the text is not a JSON object
     */
    public static Prepared forJson(String json) {
        JsonElement root;
        try {
            root = json == null ? null : JsonParser.parseString(json);
        } catch (JsonParseException | IllegalStateException e) {
            throw new IllegalArgumentException("Not JSON");
        }
        if (root == null || !root.isJsonObject()) {
            throw new IllegalArgumentException("Not a JSON object");
        }
        JsonElement stripped = strip(root);
        Prepared p = new Prepared();
        p.hash = sha256(GSON.toJson(canonical(stripped)));
        p.storedBody = capped(GSON.toJson(replaceImages(stripped)));
        return p;
    }

    private static boolean isLoginKey(String key) {
        return "username".equalsIgnoreCase(key) || "password".equalsIgnoreCase(key)
                || "limsSettings".equalsIgnoreCase(key) || "patientRecord".equalsIgnoreCase(key);
    }

    private static JsonElement strip(JsonElement e) {
        if (e.isJsonObject()) {
            JsonObject out = new JsonObject();
            for (Map.Entry<String, JsonElement> en : e.getAsJsonObject().entrySet()) {
                if (!isLoginKey(en.getKey())) {
                    out.add(en.getKey(), strip(en.getValue()));
                }
            }
            return out;
        }
        if (e.isJsonArray()) {
            JsonArray out = new JsonArray();
            for (JsonElement x : e.getAsJsonArray()) {
                out.add(strip(x));
            }
            return out;
        }
        return e;
    }

    /** Sorted keys, no issuedDate. */
    private static JsonElement canonical(JsonElement e) {
        if (e.isJsonObject()) {
            TreeMap<String, JsonElement> sorted = new TreeMap<>();
            for (Map.Entry<String, JsonElement> en : e.getAsJsonObject().entrySet()) {
                if (!"issuedDate".equalsIgnoreCase(en.getKey())) {
                    sorted.put(en.getKey(), canonical(en.getValue()));
                }
            }
            JsonObject out = new JsonObject();
            for (Map.Entry<String, JsonElement> en : sorted.entrySet()) {
                out.add(en.getKey(), en.getValue());
            }
            return out;
        }
        if (e.isJsonArray()) {
            JsonArray out = new JsonArray();
            for (JsonElement x : e.getAsJsonArray()) {
                out.add(canonical(x));
            }
            return out;
        }
        return e;
    }

    private static JsonElement replaceImages(JsonElement e) {
        if (e.isJsonObject()) {
            JsonObject out = new JsonObject();
            for (Map.Entry<String, JsonElement> en : e.getAsJsonObject().entrySet()) {
                out.add(en.getKey(), replaceImages(en.getValue()));
            }
            return out;
        }
        if (e.isJsonArray()) {
            JsonArray out = new JsonArray();
            for (JsonElement x : e.getAsJsonArray()) {
                out.add(replaceImages(x));
            }
            return out;
        }
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            String v = e.getAsString();
            if (isImage(v)) {
                return new JsonPrimitive(imageMarker(v));
            }
        }
        return e;
    }

    // ----------------------------------------------------------------- HL7

    /** An HL7 message, decoded. Segments are written to the stored text with a carriage return. */
    public static Prepared forHl7(String text) {
        Prepared p = new Prepared();
        List<String> storedSegments = new ArrayList<>();
        List<String> hashSegments = new ArrayList<>();
        for (String segment : hl7SegmentsOf(text)) {
            String stored = segment;
            String hashed = segment;
            if (segment.startsWith("MSH|")) {
                String[] f = segment.split("\\|", -1);
                if (f.length > 9) {
                    p.messageId = f[9].isEmpty() ? null : f[9];
                }
                if (f.length > 3) {
                    p.analyzerText = joinNonEmpty(" / ", f[2], f[3]);
                }
                if (f.length > 6) {
                    f[6] = "";
                }
                if (f.length > 9) {
                    f[9] = "";
                }
                hashed = String.join("|", f);
            } else if (segment.startsWith("OBX|")) {
                String[] f = segment.split("\\|", -1);
                if (f.length > 5 && !f[5].isEmpty()
                        && ("ED".equals(f[2]) || isImage(f[5]))) {
                    f[5] = imageMarker(f[5]);
                    stored = String.join("|", f);
                }
            }
            storedSegments.add(stored);
            hashSegments.add(hashed);
        }
        p.storedBody = capped(String.join("\r", storedSegments));
        p.hash = sha256(String.join("\r", hashSegments));
        return p;
    }

    // ---------------------------------------------------------------- ASTM

    /**
     * An ASTM message, decoded. The time of the H record (H-14) is left out of
     * the hash when the record starts with "H|" (an optional frame prefix is
     * accepted).
     */
    public static Prepared forAstm(String text) {
        Prepared p = new Prepared();
        p.storedBody = capped(text == null ? "" : text);
        List<String> hashSegments = new ArrayList<>();
        for (String segment : segmentsOf(text)) {
            String hashed = segment;
            if (segment.matches("^\\u0002?[0-7]?H\\|.*")) {
                String[] f = segment.split("\\|", -1);
                if (f.length > 4 && p.analyzerText == null && !f[4].isEmpty()) {
                    p.analyzerText = f[4];
                }
                if (f.length > 13) {
                    f[13] = "";
                    hashed = String.join("|", f);
                }
            }
            hashSegments.add(hashed);
        }
        p.hash = sha256(String.join("\r", hashSegments));
        return p;
    }

    // --------------------------------------------------------------- others

    /** The mwapi message: the machine name and the message text. */
    public static Prepared forMachineText(String machine, String msg) {
        Prepared p = new Prepared();
        p.storedBody = capped(msg == null ? "" : msg);
        p.hash = sha256((machine == null ? "" : machine.trim()) + "\n" + (msg == null ? "" : msg));
        p.analyzerText = machine == null ? null : machine.trim();
        return p;
    }

    /** A plain text message (the sysmex address). */
    public static Prepared forText(String text) {
        Prepared p = new Prepared();
        String whole = text == null ? "" : text;
        p.storedBody = capped(whole);
        p.hash = sha256(whole);
        return p;
    }

    // -------------------------------------------------------------- helpers

    /** A body over the limit is stored as its hash and size. */
    static String capped(String body) {
        return body.length() > MAX_BODY_LENGTH
                ? "[message sha256=" + sha256(body) + " size=" + body.length() + "]" : body;
    }

    /**
     * A line that does not start with a segment name (three capital letters or
     * digits and "|") is a part of the segment before it (an image with line
     * breaks inside). It is joined to that segment.
     */
    private static List<String> hl7SegmentsOf(String text) {
        List<String> out = new ArrayList<>();
        for (String line : segmentsOf(text)) {
            if (!out.isEmpty() && !line.matches("^[A-Z0-9]{3}\\|.*")) {
                out.set(out.size() - 1, out.get(out.size() - 1) + line);
            } else {
                out.add(line);
            }
        }
        return out;
    }

    private static List<String> segmentsOf(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) {
            return out;
        }
        for (String s : text.split(SEGMENT_BREAK)) {
            if (!s.isEmpty()) {
                out.add(s);
            }
        }
        return out;
    }

    private static String joinNonEmpty(String separator, String... parts) {
        StringBuilder b = new StringBuilder();
        for (String s : parts) {
            if (s != null && !s.isEmpty()) {
                if (b.length() > 0) {
                    b.append(separator);
                }
                b.append(s);
            }
        }
        return b.length() == 0 ? null : b.toString();
    }

    public static boolean isImage(String value) {
        return value != null && (value.startsWith(IMAGE_START) || value.length() > MAX_VALUE_LENGTH);
    }

    public static String imageMarker(String value) {
        return "[image sha256=" + sha256(value) + " size=" + value.length() + "]";
    }

    public static String sha256(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest((text == null ? "" : text).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : d) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * The error text of a row: the class name of the exception only. The
     * message of an exception can have a value or a patient text, so it is never
     * stored.
     */
    public static String errorTextOf(Throwable t) {
        return t == null ? null : t.getClass().getSimpleName();
    }
}
