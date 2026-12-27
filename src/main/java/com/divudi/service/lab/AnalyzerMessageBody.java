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
import java.util.Arrays;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Makes the text to store and the hash of a raw analyzer message. Pure
 * functions, no database. All work is linear in the size of the text.
 *
 * <ul>
 * <li>Login data is removed before anything else. In JSON: the values of an
 * exact list of keys (any depth, any case). In HL7 and ASTM: the security
 * field of the MSH segment and of the H record. In free text of every format:
 * only an Authorization value with a scheme and a token, and the value of the
 * whole words password, passwd, pwd, api-key, apikey and access_token. No
 * other word is touched. Text that starts like JSON and cannot be read is
 * stored as "[message sha256=... size=...]" only.</li>
 * <li>The hash is the SHA-256 of a canonical text, computed before the images
 * are replaced: JSON with sorted keys and without issuedDate; HL7 without the
 * time and the control id of the MSH segment; ASTM without the control id and
 * the time of the H record; mwapi is the machine name, a line break and the
 * message.</li>
 * <li>An image value (starts with ^Image^, or is longer than 4,000
 * characters, or is an HL7 OBX ED value) is stored as
 * "[image sha256=... size=...]" in JSON, HL7, ASTM and the text of the sysmex
 * address.</li>
 * </ul>
 */
public final class AnalyzerMessageBody {

    /** A value longer than this is taken as an image or a blob. */
    public static final int MAX_VALUE_LENGTH = 4000;
    /** A stored body longer than this is stored as its hash and size. */
    public static final int MAX_BODY_LENGTH = 1_000_000;
    private static final String IMAGE_START = "^Image^";
    private static final String REMOVED = "[removed]";
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final char STX = '\u0002';
    private static final char EOT = '\u0004';
    private static final char ENQ = '\u0005';
    private static final char ETB = '\u0017';

    /** JSON keys (letters and digits only, lower case) whose value is login data. */
    private static final Set<String> KEYS = new HashSet<>(Arrays.asList("apikey", "authtoken", "accesstoken", "refreshtoken",
            "sessiontoken", "token", "clientsecret", "secret", "credentials", "authorization", "limssettings", "patientrecord"));
    /** ... and these, but only when the value is a string. */
    private static final Set<String> KEYS_STRING = new HashSet<>(Arrays.asList("username", "user", "password", "passwd", "pwd", "pass", "login"));
    /** ... and these also when the value is a number. */
    private static final Set<String> KEYS_NUMBER = new HashSet<>(Arrays.asList("username", "password", "passwd", "pwd"));
    /** Whole words of free text that are followed by : or = and a value. Not pwd: it is also a platelet value ("PWD: 15.2"). */
    private static final String[] WORDS = {"password", "passwd", "apikey", "api-key", "access_token"};
    private static final String[] SCHEMES = {"basic", "bearer", "digest", "negotiate", "ntlm"};
    /** What is read after a word, at most. */
    private static final int LOOK = 64;

    private AnalyzerMessageBody() {
    }

    /** The result of the preparation of one message. */
    public static final class Prepared {

        /** The text to store: no login data, no image data. */
        public String storedBody;
        /** SHA-256 in lower case hex. */
        public String hash;
        /** The id the sender gave to the message (HL7 MSH-10, ASTM H-3), or null. */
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
        JsonElement root = parse(json);
        if (root == null || !root.isJsonObject()) {
            throw new IllegalArgumentException("Not a JSON object");
        }
        return fromJson(root);
    }

    private static JsonElement parse(String s) {
        try {
            JsonElement e = s == null ? null : JsonParser.parseString(s);
            return e == null || e.isJsonNull() ? null : e;
        } catch (JsonParseException | IllegalStateException e) {
            return null;
        }
    }

    private static Prepared fromJson(JsonElement root) {
        return seal(new Prepared(), GSON.toJson(walk(root, false)), GSON.toJson(walk(root, true)));
    }

    private static boolean isSecretKey(String key, JsonElement value) {
        StringBuilder b = new StringBuilder(key.length());
        for (int i = 0; i < key.length(); i++) {
            if (Character.isLetterOrDigit(key.charAt(i))) {
                b.append(Character.toLowerCase(key.charAt(i)));
            }
        }
        String n = b.toString();
        if (KEYS.contains(n) || (n.length() > 8 && n.endsWith("password")) || n.endsWith("apikey")) {
            return true;
        }
        if (!value.isJsonPrimitive() || value.getAsJsonPrimitive().isBoolean()) {
            return false;
        }
        return value.getAsJsonPrimitive().isString() ? KEYS_STRING.contains(n) : KEYS_NUMBER.contains(n);
    }

    /**
     * One walk over the JSON: the login keys go, the text of every string is
     * cleaned. For the stored text the images are replaced; for the hash the
     * keys are sorted, issuedDate goes and the images stay.
     */
    private static JsonElement walk(JsonElement e, boolean forHash) {
        if (e.isJsonObject()) {
            Map<String, JsonElement> entries = forHash ? new TreeMap<>() : new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> en : e.getAsJsonObject().entrySet()) {
                if (!isSecretKey(en.getKey(), en.getValue()) && !(forHash && "issuedDate".equalsIgnoreCase(en.getKey()))) {
                    entries.put(en.getKey(), walk(en.getValue(), forHash));
                }
            }
            JsonObject out = new JsonObject();
            entries.forEach(out::add);
            return out;
        }
        if (e.isJsonArray()) {
            JsonArray out = new JsonArray();
            for (JsonElement x : e.getAsJsonArray()) {
                out.add(walk(x, forHash));
            }
            return out;
        }
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            String v = e.getAsString();
            // a string can hold a header of another format or a login form, a long one too
            String clean;
            if (needsLines(v)) {
                Lines l = process(v, Kind.TEXT);
                clean = forHash ? l.hash : l.stored;
            } else {
                clean = scrubLogin(v);
            }
            if (isImage(v) && !forHash) {
                return new JsonPrimitive(imageMarker(clean));
            }
            return clean.equals(v) ? e : new JsonPrimitive(clean);
        }
        return e;
    }

    /** True when the text has a control character or starts like a header. */
    private static boolean needsLines(String v) {
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if ((c < ' ' && c != '\t') || c == '\uFEFF') {
                return true;
            }
        }
        int p = prefixEnd(v);
        return isMshAt(v, p) || isAstmHeaderAt(v, p);
    }

    // ------------------------------------------------------- text formats

    /** An HL7 message, decoded. Segments are written to the stored text with a carriage return. */
    public static Prepared forHl7(String text) {
        return forLines(text, Kind.HL7);
    }

    /**
     * An ASTM message, decoded. The security field (H-4) is blanked in the
     * stored text and in the hash; the control id (H-3) and the time (H-14) of
     * the H record are left out of the hash.
     */
    public static Prepared forAstm(String text) {
        return forLines(text, Kind.ASTM);
    }

    /**
     * A plain text message (the sysmex address). A text that starts like JSON
     * is read as JSON; if it cannot be read, only its hash and size are stored.
     */
    public static Prepared forText(String text) {
        String t = text == null ? "" : text;
        int k = 0;
        while (k < t.length() && (t.charAt(k) <= ' ' || t.charAt(k) == '\uFEFF')) {
            k++;
        }
        if (k < t.length() && (t.charAt(k) == '{' || t.charAt(k) == '[' || t.charAt(k) == '"')) {
            JsonElement root = parse(t);
            if (root == null) {
                // it starts like JSON and cannot be read: only its hash and size are stored
                Prepared p = new Prepared();
                p.storedBody = marker(t);
                p.hash = sha256(t);
                return p;
            }
            return fromJson(root);
        }
        return forLines(t, Kind.TEXT);
    }

    private static Prepared forLines(String text, Kind kind) {
        String raw = text == null ? "" : text;
        Lines l = process(raw, kind);
        Prepared p = new Prepared();
        p.messageId = l.messageId;
        p.analyzerText = l.analyzerText;
        return seal(p, l.stored, l.hash);
    }

    /**
     * The mwapi message: the machine name and the message. A message that is
     * a list of bytes (numbers separated by spaces) is decoded for the check
     * of the login data and written again as numbers when a field was changed;
     * its images are not replaced.
     */
    public static Prepared forMachineText(String machine, String msg) {
        Prepared p = new Prepared();
        String m = msg == null ? "" : msg;
        String name = machine == null ? "" : machine.trim();
        p.analyzerText = machine == null ? null : name;
        String decoded = decodeBytes(m);
        Lines l = process(decoded == null ? m : decoded, Kind.TEXT);
        String shown = m;
        if (l.securityChanged) {
            shown = decoded == null ? l.stored : encodeBytes(l.stored);
        }
        p.storedBody = capped(shown);
        p.hash = sha256(name + "\n" + shown);
        return p;
    }

    /** The stored text and the hash of one message. */
    private static Prepared seal(Prepared p, String stored, String hashText) {
        p.storedBody = capped(stored);
        p.hash = sha256(hashText);
        return p;
    }

    /** The text of a list of bytes (numbers separated by spaces), or null when it is not one. */
    static String decodeBytes(String msg) {
        StringBuilder out = new StringBuilder(msg.length() / 2 + 1);
        int n = msg.length();
        int i = 0;
        while (i < n) {
            if (Character.isWhitespace(msg.charAt(i))) {
                i++;
                continue;
            }
            int e = i;
            while (e < n && !Character.isWhitespace(msg.charAt(e))) {
                e++;
            }
            int v;
            try {
                v = Integer.parseInt(msg, i, e, 10);
            } catch (NumberFormatException notNumber) {
                return null;
            }
            if (v < -128 || v > 255) {
                return null;
            }
            out.append((char) (v & 0xff));
            i = e;
        }
        return out.length() == 0 ? null : out.toString();
    }

    static String encodeBytes(String text) {
        StringBuilder b = new StringBuilder(text.length() * 3);
        for (int i = 0; i < text.length(); i++) {
            if (i > 0) {
                b.append(' ');
            }
            b.append((int) (text.charAt(i) & 0xff));
        }
        return b.toString();
    }

    // ------------------------------------------------------- login data in text

    /**
     * Replaces the value of the login words of free text: an Authorization
     * value (a scheme and one token), and the value after password, passwd,
     * api-key, apikey or access_token (whole words, then : or =). One pass:
     * after a hit the scan goes on behind the value, and what is read after a
     * word is limited. The same string is returned when nothing changes.
     */
    static String scrubLogin(String s) {
        StringBuilder out = null;
        int copied = 0;
        int n = s.length();
        for (int i = 0; i < n; i++) {
            char c = (char) (s.charAt(i) | 0x20);
            if ((c != 'p' && c != 'a') || (i > 0 && isWordChar(s.charAt(i - 1)))) {
                continue;
            }
            boolean auth = s.regionMatches(true, i, "authorization", 0, 13);
            int len = auth ? 13 : 0;
            for (int k = 0; len == 0 && k < WORDS.length; k++) {
                len = s.regionMatches(true, i, WORDS[k], 0, WORDS[k].length()) ? WORDS[k].length() : 0;
            }
            if (len == 0 || (i + len < n && isWordChar(s.charAt(i + len)))) {
                continue;
            }
            int j = skip(s, i + len, true);
            if (j >= n || (s.charAt(j) != ':' && (auth || s.charAt(j) != '='))) {
                continue;
            }
            j = skip(s, j + 1, false);
            int v = j;
            int e;
            if (auth) {
                v = schemeEnd(s, j);
                e = v;
                while (v > j && e < n && isTokenChar(s.charAt(e))) {
                    e++;
                }
                if (v == j || !isLoginOfScheme(s, j, v, e)) {
                    continue;
                }
            } else {
                char q = 0;
                int slashes = 0;
                while (slashes < LOOK && v + slashes < n && s.charAt(v + slashes) == '\\') {
                    slashes++;
                }
                if (v + slashes < n && isQuote(s.charAt(v + slashes))) {
                    v += slashes;
                    q = s.charAt(v++);
                }
                e = v;
                if (q != 0) {
                    e = closingQuote(s, v, q, slashes);
                } else {
                    while (e < n && !isValueEnd(s.charAt(e))) {
                        e++;
                    }
                }
            }
            if (e > v && !s.startsWith(REMOVED, v)) {
                if (out == null) {
                    out = new StringBuilder(n + 16);
                }
                out.append(s, copied, v).append(REMOVED);
                copied = e;
                i = e - 1;
            } else {
                i += len - 1;
            }
        }
        return out == null ? s : out.append(s, copied, n).toString();
    }

    /**
     * The end of a quoted value: the index of its closing quote, or of the
     * first backslash of that quote when the opening quote was escaped too
     * (openSlashes is 1 for JSON in a JSON string, 3 for one level more). A
     * quote that is escaped inside the value does not end it. With no closing
     * quote the value goes to the end of the text.
     */
    private static int closingQuote(String s, int from, char q, int openSlashes) {
        int slashes = 0;
        for (int k = from; k < s.length(); k++) {
            char c = s.charAt(k);
            if (c == '\\') {
                slashes++;
                continue;
            }
            // the value can end with escaped backslashes: 0, 2, 4 ... for "...", then 1, 5, 9 ... for \"...\"
            if (c == q && slashes % (2 * (openSlashes + 1)) == openSlashes) {
                return k - openSlashes;
            }
            slashes = 0;
        }
        return s.length();
    }

    /** Skips spaces and tabs (and quotes after a word), at most LOOK characters. */
    private static int skip(String s, int from, boolean quotes) {
        int j = from;
        int limit = Math.min(s.length(), from + LOOK);
        while (j < limit && (s.charAt(j) == ' ' || s.charAt(j) == '\t' || (quotes && (isQuote(s.charAt(j)) || s.charAt(j) == '\\')))) {
            j++;
        }
        return j;
    }

    /** The index after a scheme and the spaces behind it, or the same index when there is no scheme. */
    private static int schemeEnd(String s, int j) {
        for (String scheme : SCHEMES) {
            int k = j + scheme.length();
            if (s.regionMatches(true, j, scheme, 0, scheme.length()) && k < s.length() && (s.charAt(k) == ' ' || s.charAt(k) == '\t')) {
                return skip(s, k, false);
            }
        }
        return j;
    }

    /**
     * True when the text after a scheme is login data. The word Basic is also
     * in clinical text ("Basic metabolic panel"), so its value must look like a
     * token. After each other scheme every value is login data.
     */
    private static boolean isLoginOfScheme(String s, int scheme, int v, int e) {
        if (!s.regionMatches(true, scheme, "basic", 0, 5)) {
            return e > v;
        }
        return isToken(s, v, e) || isBasicLogin(s, v, e);
    }

    /** A token: 8 or more characters, with a digit, an upper-case letter inside, or "=". */
    private static boolean isToken(String s, int v, int e) {
        boolean strong = false;
        for (int k = v; k < e; k++) {
            char c = s.charAt(k);
            strong |= (c >= '0' && c <= '9') || c == '=' || (k > v && c >= 'A' && c <= 'Z');
        }
        return e - v >= 8 && strong;
    }

    /** True for a short value that is Base64 of a text with a colon (name:password). */
    private static boolean isBasicLogin(String s, int v, int e) {
        if (e - v < 4 || e - v > LOOK) {
            return false;
        }
        try {
            return new String(Base64.getDecoder().decode(s.substring(v, e)), StandardCharsets.ISO_8859_1).indexOf(':') >= 0;
        } catch (IllegalArgumentException notBase64) {
            return false;
        }
    }

    private static boolean isTokenChar(char c) {
        return (c < 128 && Character.isLetterOrDigit(c)) || "+/=._~-".indexOf(c) >= 0;
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private static boolean isQuote(char c) {
        return c == '"' || c == '\'';
    }

    private static boolean isValueEnd(char c) {
        return c <= ' ' || "&;,}]\"'|".indexOf(c) >= 0;
    }

    // ------------------------------------------------- line by line engine

    private enum Kind { HL7, ASTM, TEXT }

    /** The result of one pass over a text. */
    private static final class Lines {

        /** Login data and security fields removed, images replaced, line ends as received. */
        String stored;
        /** Canonical text for the hash. */
        String hash;
        String messageId;
        String analyzerText;
        boolean securityChanged;
    }

    /**
     * One pass, linear in the length of the text. Frames of ASTM that were
     * split (ETB) are joined first. Each line is cleaned of login data before
     * anything else is decided. A line is joined to the record before it only
     * when it is a continuation: an HL7 line that is not a segment, or an ASTM
     * line that is not a record after a record with an image. A header or a
     * cleaned line is never a continuation.
     */
    private static Lines process(String text, Kind kind) {
        String t = text == null ? "" : text;
        if (kind != Kind.HL7 && t.indexOf(ETB) >= 0) {
            t = joinFrames(t);
        }
        Lines r = new Lines();
        State s = new State(kind, r, t.length());
        StringBuilder segment = null;
        String segmentEnd = "";
        boolean image = false;
        int n = t.length();
        int i = 0;
        while (i <= n) {
            int end = i;
            while (end < n) {
                char c = t.charAt(end);
                if (c == '\r' || c == '\n' || (end > i && (c == EOT || c == ENQ || c == STX))) {
                    break;
                }
                end++;
            }
            String terminator = "";
            int next = end;
            if (end < n && (t.charAt(end) == '\r' || t.charAt(end) == '\n')) {
                next = end + 1;
                if (t.charAt(end) == '\r' && next < n && t.charAt(next) == '\n') {
                    next++;
                }
                terminator = t.substring(end, next);
            }
            if ((end > i || !terminator.isEmpty()) && !(kind == Kind.HL7 && end == i)) {
                String raw = t.substring(i, end);
                String line = scrubLogin(raw);
                boolean changed = line != raw;
                r.securityChanged |= changed;
                boolean continuation = segment != null && !changed && !startsHeader(line)
                        && (kind == Kind.HL7 ? !startsWithSegmentName(line, s.hl7Sep) : image && !startsRecord(line, s.astmSep));
                if (continuation) {
                    // a line break inside a text stays as received; inside an image it has no meaning
                    segment.append(image ? "" : segmentEnd).append(line);
                    segmentEnd = terminator;
                } else {
                    if (segment != null) {
                        s.flush(segment.toString(), segmentEnd);
                    }
                    s.readSeparators(line);
                    segment = new StringBuilder(line.length() + 16).append(line);
                    segmentEnd = terminator;
                    image = line.contains(IMAGE_START);
                }
            }
            if (end >= n) {
                break;
            }
            i = next;
        }
        if (segment != null) {
            s.flush(segment.toString(), segmentEnd);
        }
        r.stored = s.stored.toString();
        r.hash = s.hash.toString();
        return r;
    }

    /** Joins the frames of ASTM that were split: ETB, two check characters, line end, STX and the frame number go. */
    private static String joinFrames(String t) {
        StringBuilder b = new StringBuilder(t.length());
        int n = t.length();
        for (int i = 0; i < n; i++) {
            char c = t.charAt(i);
            if (c != ETB) {
                b.append(c);
                continue;
            }
            int k = i + 1;
            for (int h = 0; h < 2 && k < n && Character.digit(t.charAt(k), 16) >= 0; h++) {
                k++;
            }
            while (k < n && (t.charAt(k) == '\r' || t.charAt(k) == '\n')) {
                k++;
            }
            if (k < n && t.charAt(k) == STX) {
                k++;
                if (k < n && t.charAt(k) >= '0' && t.charAt(k) <= '7') {
                    k++;
                }
            }
            i = k - 1;
        }
        return b.toString();
    }

    private static boolean startsHeader(String line) {
        int p = prefixEnd(line);
        return isMshAt(line, p) || isAstmHeaderAt(line, p);
    }

    /** An HL7 segment starts with three capital letters or digits and the separator. */
    private static boolean startsWithSegmentName(String line, char sep) {
        int p = prefixEnd(line);
        if (line.length() < p + 4 || line.charAt(p + 3) != sep) {
            return false;
        }
        for (int k = p; k < p + 3; k++) {
            char c = line.charAt(k);
            if (!((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9'))) {
                return false;
            }
        }
        return true;
    }

    /** An ASTM record starts with a letter and the separator (after the frame characters). */
    private static boolean startsRecord(String line, char sep) {
        int p = prefixEnd(line);
        return line.length() > p + 1 && Character.isLetter(line.charAt(p)) && line.charAt(p + 1) == sep;
    }

    /**
     * The index after the characters that can stand before a header: control
     * characters, spaces, a byte order mark, and the frame number after STX.
     */
    private static int prefixEnd(String s) {
        int p = 0;
        int n = s.length();
        while (p < n && (s.charAt(p) <= ' ' || s.charAt(p) == '\uFEFF' || Character.isSpaceChar(s.charAt(p)))) {
            p++;
        }
        if (p + 1 < n && s.charAt(p) >= '0' && s.charAt(p) <= '7' && isAstmHeaderAt(s, p + 1)) {
            p++;
        }
        return p;
    }

    /** A separator is a character that is no letter, digit, space or control character. */
    private static boolean isSeparator(char c) {
        return c > ' ' && !Character.isLetterOrDigit(c) && !Character.isSpaceChar(c) && c != '\uFEFF';
    }

    /** "MSH", the separator, then 3 to 5 encoding characters and the separator again (or the end). */
    private static boolean isMshAt(String s, int p) {
        return s.startsWith("MSH", p) && p + 3 < s.length() && isSeparator(s.charAt(p + 3))
                && delimiters(s, p + 4, s.charAt(p + 3), 3);
    }

    /** "H", the separator, then 2 to 4 delimiter characters and the separator again (or the end). */
    private static boolean isAstmHeaderAt(String s, int p) {
        return p + 1 < s.length() && s.charAt(p) == 'H' && isSeparator(s.charAt(p + 1))
                && delimiters(s, p + 2, s.charAt(p + 1), 2);
    }

    private static boolean delimiters(String s, int from, char sep, int min) {
        int k = from;
        while (k < s.length() && k - from < 5 && s.charAt(k) != sep && isSeparator(s.charAt(k))) {
            k++;
        }
        int count = k - from;
        return count >= min && count <= min + 2 && (k == s.length() || s.charAt(k) == sep);
    }

    /** The mutable state of one pass. */
    private static final class State {

        final Kind kind;
        final Lines r;
        final StringBuilder stored;
        final StringBuilder hash;
        char hl7Sep = '|';
        char astmSep = '|';
        boolean firstSegment = true;
        boolean firstHashLine = true;

        State(Kind kind, Lines r, int size) {
            this.kind = kind;
            this.r = r;
            stored = new StringBuilder(size);
            hash = new StringBuilder(size);
        }

        /** Takes the separator of a header as soon as the line is seen. */
        void readSeparators(String line) {
            int p = prefixEnd(line);
            if (isMshAt(line, p)) {
                hl7Sep = line.charAt(p + 3);
            } else if (isAstmHeaderAt(line, p)) {
                astmSep = line.charAt(p + 1);
            }
        }

        /** One record. HL7 segments are joined with a carriage return; the others keep their line end. */
        void flush(String line, String terminator) {
            String[] out = {line, line};
            readRecord(line, out);
            if (kind == Kind.HL7) {
                if (!firstSegment) {
                    stored.append('\r');
                }
                firstSegment = false;
                stored.append(out[0]);
                addHash(out[1]);
            } else {
                stored.append(out[0]).append(terminator);
                if (!line.isEmpty()) {
                    addHash(out[1]);
                }
            }
        }

        void addHash(String h) {
            if (!firstHashLine) {
                hash.append('\r');
            }
            firstHashLine = false;
            hash.append(h);
        }

        /** out[0] = stored text, out[1] = text for the hash. */
        void readRecord(String line, String[] out) {
            int p = prefixEnd(line);
            if (isMshAt(line, p) || isAstmHeaderAt(line, p)) {
                header(line, p, isMshAt(line, p), out);
            } else {
                char sep = kind == Kind.HL7 ? hl7Sep : astmSep;
                boolean obx = kind == Kind.HL7 && line.startsWith("OBX", p) && line.length() > p + 3 && line.charAt(p + 3) == sep;
                if (obx || line.length() > MAX_VALUE_LENGTH || line.contains(IMAGE_START)) {
                    out[0] = replaceImageFields(line, sep, obx);
                }
            }
        }

        /**
         * MSH (hl7) or H record. MSH-n is f[n-1] (f[0] = MSH, f[1] = MSH-2); H-n is
         * f[n-1] (f[1] = the delimiters). The security field (MSH-8, H-4) is
         * blanked in the stored text and the hash; the control id and the time
         * (MSH-10 and MSH-7, H-3 and H-14) are blanked in the hash only.
         */
        void header(String line, int p, boolean hl7, String[] out) {
            char sep = line.charAt(p + (hl7 ? 3 : 1));
            List<String> f = splitFields(line.substring(p), sep);
            int id = hl7 ? 9 : 2;
            int security = hl7 ? 7 : 3;
            int time = hl7 ? 6 : 13;
            if (r.messageId == null && !at(f, id).isEmpty()) {
                r.messageId = at(f, id);
            }
            if (r.analyzerText == null) {
                r.analyzerText = hl7 ? joinNonEmpty(" / ", at(f, 2), at(f, 3)) : joinNonEmpty("", at(f, 4));
            }
            r.securityChanged |= !at(f, security).isEmpty();
            blank(f, security);
            out[0] = line.substring(0, p) + join(f, sep);
            blank(f, id);
            blank(f, time);
            out[1] = line.substring(0, p) + join(f, sep);
        }

        private static String at(List<String> f, int index) {
            return f.size() > index ? f.get(index) : "";
        }

        private static void blank(List<String> f, int index) {
            if (f.size() > index) {
                f.set(index, "");
            }
        }
    }

    /** Replaces the fields that are images. A field of an OBX segment of type ED is replaced too. */
    private static String replaceImageFields(String line, char sep, boolean obx) {
        List<String> f = splitFields(line, sep);
        boolean changed = false;
        for (int k = 0; k < f.size(); k++) {
            String v = f.get(k);
            boolean ed = obx && k == 5 && !v.isEmpty() && f.size() > 2 && "ED".equals(f.get(2));
            if (ed || isImage(v)) {
                f.set(k, imageMarker(v.replace("\r", "").replace("\n", "")));
                changed = true;
            }
        }
        return changed ? join(f, sep) : line;
    }

    private static List<String> splitFields(String s, char sep) {
        List<String> out = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == sep) {
                out.add(s.substring(start, i));
                start = i + 1;
            }
        }
        out.add(s.substring(start));
        return out;
    }

    private static String join(List<String> f, char sep) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < f.size(); i++) {
            if (i > 0) {
                b.append(sep);
            }
            b.append(f.get(i));
        }
        return b.toString();
    }

    // -------------------------------------------------------------- helpers

    /** A body over the limit is stored as its hash and size. */
    static String capped(String body) {
        return body.length() > MAX_BODY_LENGTH ? marker(body) : body;
    }

    private static String marker(String text) {
        return "[message sha256=" + sha256(text) + " size=" + text.length() + "]";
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
                sb.append(Character.forDigit((b >> 4) & 0xf, 16)).append(Character.forDigit(b & 0xf, 16));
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
