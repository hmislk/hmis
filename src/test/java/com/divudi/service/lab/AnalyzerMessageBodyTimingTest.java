package com.divudi.service.lab;

import java.time.Duration;
import java.util.Random;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * An 8 MB body must be prepared in a time that grows in line with its size.
 * The limit is generous (20 seconds for each format; a normal run takes well
 * under 2 seconds) so that the test is not flaky on a slow computer.
 */
public class AnalyzerMessageBodyTimingTest {

    private static final int SIZE = 8 * 1024 * 1024;
    private static final Duration LIMIT = Duration.ofSeconds(20);

    private static String base64Text(int length) {
        byte[] b = new byte[length * 3 / 4];
        new Random(7).nextBytes(b);
        return java.util.Base64.getEncoder().encodeToString(b);
    }

    private static String brokenLines(String s, int width, String lineBreak) {
        StringBuilder b = new StringBuilder(s.length() + s.length() / width * lineBreak.length());
        for (int i = 0; i < s.length(); i += width) {
            b.append(s, i, Math.min(s.length(), i + width));
            if (i + width < s.length()) {
                b.append(lineBreak);
            }
        }
        return b.toString();
    }

    private static void timed(String name, Supplier<AnalyzerMessageBody.Prepared> work) {
        long t = System.nanoTime();
        AnalyzerMessageBody.Prepared p = assertTimeout(LIMIT, work::get, name);
        System.out.println("TIMING " + name + " " + (System.nanoTime() - t) / 1_000_000 + " ms");
        assertNotNull(p.hash);
        assertNotNull(p.storedBody);
        assertTrue(p.storedBody.length() <= AnalyzerMessageBody.MAX_BODY_LENGTH + 200, name);
    }

    private static final String IMAGE = base64Text(SIZE);
    private static final String HL7_HEAD = "MSH|^~\\&|HumaLyte|LAB1|oHIMS|HOSP|20260101120000||ORU^R01|C1|P|2.5\rSPM|1|100\r";

    private static String astmRecords() {
        StringBuilder astm = new StringBuilder("H|\\^&|||Sysmex^XN|||||||P||20260101120000\r");
        for (int i = 0; astm.length() < SIZE; i++) {
            astm.append("R|").append(i).append("|^WBC|7.5|10^3/uL\r");
        }
        return astm.toString();
    }

    @Test
    public void hl7ImageInLinesOf76() {
        timed("hl7 image in lines of 76", () -> AnalyzerMessageBody.forHl7(HL7_HEAD + "OBX|1|ED|IMG||^Image^BMP^Base64^" + brokenLines(IMAGE, 76, "\r\n") + "|||||F\r"));
    }

    @Test
    public void hl7ImageInOneLine() {
        timed("hl7 image in one line", () -> AnalyzerMessageBody.forHl7(HL7_HEAD + "OBX|1|ED|IMG||^Image^BMP^Base64^" + IMAGE + "|||||F\r"));
    }

    @Test
    public void hl7ManySegments() {
        StringBuilder many = new StringBuilder(HL7_HEAD);
        for (int i = 0; many.length() < SIZE; i++) {
            many.append("OBX|").append(i).append("|NM|NA^Sodium||136|mmol/L|||||F\r");
        }
        timed("hl7 many segments", () -> AnalyzerMessageBody.forHl7(many.toString()));
    }

    @Test
    public void astmManyRecords() {
        String astm = astmRecords();
        timed("astm many records", () -> AnalyzerMessageBody.forAstm(astm));
    }

    @Test
    public void astmImageInOneRecord() {
        timed("astm image in one record", () -> AnalyzerMessageBody.forAstm("H|\\^&|||Sysmex^XN\rR|1|^IMG|^Image^BMP^Base64^" + IMAGE + "\rL|1|N\r"));
    }

    @Test
    public void astmImageInLinesOf76() {
        timed("astm image in lines of 76", () -> AnalyzerMessageBody.forAstm("H|\\^&|||Sysmex^XN\rR|1|^IMG|^Image^BMP^Base64^" + brokenLines(IMAGE, 76, "\r\n") + "\rL|1|N\r"));
    }

    @Test
    public void textOfTheSysmexAddress() {
        String astm = astmRecords();
        timed("text (sysmex address)", () -> AnalyzerMessageBody.forText(astm));
    }

    @Test
    public void jsonImage() {
        timed("json image", () -> AnalyzerMessageBody.forJson("{\"sampleId\":\"5\",\"observationValue\":\"^Image^BMP^Base64^" + IMAGE + "\"}"));
    }

    @Test
    public void jsonManyRecords() {
        StringBuilder records = new StringBuilder("{\"resultsRecords\":[");
        for (int i = 0; records.length() < SIZE; i++) {
            records.append(i == 0 ? "" : ",").append("{\"sampleId\":\"").append(i).append("\",\"testCode\":\"NA\",\"resultValueString\":\"136\"}");
        }
        records.append("]}");
        timed("json many records", () -> AnalyzerMessageBody.forJson(records.toString()));
    }

    @Test
    public void mwapiByteList() {
        StringBuilder bytes = new StringBuilder();
        for (int i = 0; bytes.length() < SIZE; i++) {
            bytes.append(65 + i % 20).append(' ');
        }
        timed("mwapi byte list", () -> AnalyzerMessageBody.forMachineText("SysMex", bytes.toString()));
    }

    @Test
    public void mwapiTextWithLines() {
        String astm = astmRecords();
        timed("mwapi text with lines", () -> AnalyzerMessageBody.forMachineText("SysMex", astm));
    }

    @Test
    public void astmInFramesThatAreSplit() {
        StringBuilder frames = new StringBuilder("\u00021H|\\^&|C|SECRET|XN\r");
        for (int i = 0; frames.length() < SIZE; i++) {
            frames.append("R|").append(i).append("|^WBC|7.5\u001799\r\n\u00022|10^3/uL\r");
        }
        timed("astm frames split with ETB", () -> AnalyzerMessageBody.forAstm(frames.toString()));
    }

    @Test
    public void textFullOfLoginWordsWithValues() {
        timed("text of password=x pairs", () -> AnalyzerMessageBody.forText("password=abc&access_token=x ".repeat(SIZE / 27)));
        timed("text of words that start like a login word", () -> AnalyzerMessageBody.forText("pass passw authoriz user tok secre ".repeat(SIZE / 35)));
        timed("text with one long unquoted value", () -> AnalyzerMessageBody.forText("password=" + "a".repeat(SIZE)));
    }

    @Test
    public void oneLineOfRepeatedWords() {
        timed("tokentoken...", () -> AnalyzerMessageBody.forText("token".repeat(SIZE / 5)));
        timed("authorization:authorization:...", () -> AnalyzerMessageBody.forText("authorization:".repeat(SIZE / 14)));
        timed("authorization: basic authorization: basic ...", () -> AnalyzerMessageBody.forText("Authorization: Basic ".repeat(SIZE / 21)));
        timed("password password ...", () -> AnalyzerMessageBody.forText("password ".repeat(SIZE / 9)));
        timed("password=password=...", () -> AnalyzerMessageBody.forText("password=".repeat(SIZE / 9)));
        timed("passwordpassword...", () -> AnalyzerMessageBody.forText("password".repeat(SIZE / 8)));
        timed("password\"\"\"...", () -> AnalyzerMessageBody.forText("password" + "\"".repeat(SIZE)));
        timed("authorization: basic token...", () -> AnalyzerMessageBody.forText("Authorization: Basic " + "a".repeat(SIZE)));
        timed("hl7 field of repeated words", () -> AnalyzerMessageBody.forHl7("MSH|^~\\&|A|B|C|D|t||ORU|1\rNTE|1||" + "password=".repeat(SIZE / 9)));
    }

    @Test
    public void manyShortLinesAndAJsonThatCannotBeRead() {
        timed("one million short lines", () -> AnalyzerMessageBody.forText("C|1|I|x\r".repeat(SIZE / 8)));
        timed("json that is cut", () -> AnalyzerMessageBody.forText("{\"a\":\"" + "y".repeat(SIZE)));
        timed("json strings with line breaks", () -> AnalyzerMessageBody.forJson("{\"a\":[" + "\"x\\ny\\rz\",".repeat(SIZE / 10) + "1]}"));
    }

    @Test
    public void recorderPathHl7() {
        timed("recorder path hl7", () -> {
            MessageStoreKit kit = new MessageStoreKit();
            AnalyzerMessageDraft d = new AnalyzerMessageDraft();
            d.endpoint = "x";
            d.user = new com.divudi.core.entity.WebUser();
            kit.recorder.beginHl7(d, HL7_HEAD + "OBX|1|ED|IMG||^Image^BMP^Base64^" + brokenLines(IMAGE, 76, "\r\n") + "|||||F\r");
            AnalyzerMessageBody.Prepared p = new AnalyzerMessageBody.Prepared();
            p.hash = kit.only().getContentHash();
            p.storedBody = kit.only().getMessage();
            return p;
        });
    }
}
