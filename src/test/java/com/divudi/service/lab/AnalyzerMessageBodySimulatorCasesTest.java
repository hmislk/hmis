package com.divudi.service.lab;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The normal messages of the middleware simulator keep their text: none of them
 * falls back to the hash-and-size marker, and no value other than the login
 * fields, the images and the security field of the header changes.
 */
public class AnalyzerMessageBodySimulatorCasesTest {

    private static final Path CASES = Paths.get(System.getProperty("basedir", "."), "tools", "middleware-simulator", "cases");

    private static List<Path> files(String dir, String ext) throws IOException {
        try (Stream<Path> s = Files.list(CASES.resolve(dir))) {
            return s.filter(f -> f.getFileName().toString().endsWith(ext)).sorted().collect(Collectors.toList());
        }
    }

    private static String read(Path f) throws IOException {
        return new String(Files.readAllBytes(f), StandardCharsets.ISO_8859_1);
    }

    private static JsonElement expected(JsonElement e) {
        if (e.isJsonObject()) {
            JsonObject out = new JsonObject();
            for (Map.Entry<String, JsonElement> en : e.getAsJsonObject().entrySet()) {
                String k = en.getKey().toLowerCase();
                if (!k.equals("username") && !k.equals("password") && !k.equals("limssettings") && !k.equals("patientrecord")) {
                    out.add(en.getKey(), expected(en.getValue()));
                }
            }
            return out;
        }
        if (e.isJsonArray()) {
            JsonArray out = new JsonArray();
            e.getAsJsonArray().forEach(x -> out.add(expected(x)));
            return out;
        }
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() && AnalyzerMessageBody.isImage(e.getAsString())) {
            return new JsonPrimitive(AnalyzerMessageBody.imageMarker(e.getAsString()));
        }
        return e;
    }

    @Test
    public void everyJsonSampleKeepsItsValues() throws IOException {
        int count = 0;
        for (Path f : files("samples", ".json")) {
            String text = read(f);
            JsonElement root;
            try {
                root = JsonParser.parseString(text);
            } catch (RuntimeException notJson) {
                continue;
            }
            if (!root.isJsonObject()) {
                continue;
            }
            AnalyzerMessageBody.Prepared p = AnalyzerMessageBody.forJson(text);
            assertFalse(p.storedBody.startsWith("[message sha256="), f.toString());
            assertEquals(expected(root), JsonParser.parseString(p.storedBody), f.toString());
            AnalyzerMessageBody.Prepared t = AnalyzerMessageBody.forText(text);
            assertEquals(p.storedBody, t.storedBody, f.toString());
            count++;
        }
        assertTrue(count > 40, "samples read: " + count);
    }

    /** The lines of the text (HL7 drops empty lines), without the security field of a header. */
    private static List<String> lines(String text, boolean blank) {
        List<String> out = new ArrayList<>();
        for (String line : text.split("\r\n|\r|\n", -1)) {
            if (blank && line.startsWith("MSH|")) {
                String[] f = line.split("\\|", -1);
                f[7] = "";
                line = String.join("|", f);
            } else if (blank && line.startsWith("H|")) {
                String[] f = line.split("\\|", -1);
                f[3] = "";
                line = String.join("|", f);
            }
            if (!line.isEmpty()) {
                out.add(line);
            }
        }
        return out;
    }

    @Test
    public void everyRawMessageKeepsItsText() throws IOException {
        int count = 0;
        for (Path f : files("raw", ".msg")) {
            String name = f.getFileName().toString();
            String text = read(f);
            AnalyzerMessageBody.Prepared p;
            if (name.contains("mwapi-")) {
                p = AnalyzerMessageBody.forMachineText("Dimension", text);
            } else if (text.startsWith("MSH")) {
                p = AnalyzerMessageBody.forHl7(text);
            } else {
                p = AnalyzerMessageBody.forAstm(text);
            }
            assertFalse(p.storedBody.startsWith("[message sha256="), name);
            // the end of an MLLP frame (FS) after the last segment stays in the text of the last segment
            String shown = text.startsWith("MSH") ? p.storedBody.replace("\u001c", "") : p.storedBody;
            assertEquals(lines(text.startsWith("MSH") ? text.replace("\u001c", "") : text, true), lines(shown, false), name);
            if (!name.contains("mwapi-")) {
                assertEquals(lines(text.replace("\u001c", ""), true), lines(AnalyzerMessageBody.forText(text).storedBody.replace("\u001c", ""), false), name);
            }
            count++;
        }
        assertTrue(count >= 15, "raw files read: " + count);
    }
}
