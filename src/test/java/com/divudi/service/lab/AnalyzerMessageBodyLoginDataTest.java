package com.divudi.service.lab;

import com.divudi.service.lab.AnalyzerMessageBody.Prepared;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Login data and header fields in every shape of the text (review of 27236).
 * The secret is the text SECRETONE (the hash test uses SECRETTWO).
 */
public class AnalyzerMessageBodyLoginDataTest {

    private static final String ONE = "SECRETONE";
    private static final String TWO = "SECRETTWO";

    private static void clean(Prepared p, String secret) {
        assertFalse(p.storedBody.contains(secret), "stored text has the secret: " + p.storedBody);
        assertTrue(p.messageId == null || !p.messageId.contains(secret), "message id has the secret");
        assertTrue(p.analyzerText == null || !p.analyzerText.contains(secret), "analyzer text has the secret");
    }

    /** The secret is not in the text, and it does not change the hash. */
    private static void cleanAndSameHash(Function<String, Prepared> f, String template) {
        Prepared a = f.apply(template.replace("SECRET", ONE));
        Prepared b = f.apply(template.replace("SECRET", TWO));
        clean(a, ONE);
        assertEquals(a.hash, b.hash, "the secret is in the hash");
    }

    /** The secret is cut in two parts by the end of one ASTM frame and the start of the next one. */
    private static void splitAndSameHash(Function<String, Prepared> f, String before, String after) {
        Prepared[] p = new Prepared[2];
        String[] secrets = {ONE, TWO};
        for (int i = 0; i < 2; i++) {
            String first = secrets[i].substring(0, 7);
            String second = secrets[i].substring(7);
            p[i] = f.apply(before + first + "\u001799\r\n\u00022" + second + after);
            clean(p[i], secrets[i]);
            clean(p[i], first);
            assertFalse(p[i].storedBody.contains(second + "|"), p[i].storedBody);
        }
        assertEquals(p[0].hash, p[1].hash, "the secret is in the hash");
    }

    // ---- 1: anything before the header

    @Test
    public void controlCharactersSpacesAndBomBeforeAnAstmHeaderAreSkipped() {
        String body = "|\\^&|C|SECRET|XN\rR|1|^WBC|7.5\rL|1|N\r";
        String[] prefixes = {"\u0005\u00021H", "\u0005H", "\u0004\u0005\u00021H", "\u0002\u00021H", " H", "\uFEFFH", "\uFEFF \u0002H", "\u00a0H"};
        for (String prefix : prefixes) {
            String text = prefix + body;
            cleanAndSameHash(AnalyzerMessageBody::forAstm, text);
            cleanAndSameHash(AnalyzerMessageBody::forText, text);
            cleanAndSameHash(m -> AnalyzerMessageBody.forMachineText("M", m), text);
        }
    }

    @Test
    public void aSecondAstmMessageAfterTheEndOfTheFirstIsCleanedToo() {
        String first = "\u00021H|\\^&|C1|OK|XN\rL|1|N\r\u0003AB\r\n\u0004";
        cleanAndSameHash(AnalyzerMessageBody::forAstm, first + "\u0005\u00021H|\\^&|C2|SECRET|XN\rL|1|N\r");
        // no line break between the end of the first message and the second one
        cleanAndSameHash(AnalyzerMessageBody::forAstm, "H|\\^&|C1|OK|XN\rL|1|N\u0004\u0005\u00021H|\\^&|C2|SECRET|XN\rL|1|N\r");
    }

    @Test
    public void spaceAndBomBeforeAnHl7HeaderAreSkipped() {
        for (String prefix : new String[]{" ", "\uFEFF", "\u000b", "\u000b \uFEFF", "\u0005\u000b"}) {
            cleanAndSameHash(AnalyzerMessageBody::forHl7, prefix + "MSH|^~\\&|A|B|C|D|t|SECRET|ORU^R01|C1|P|2.5\rPID|1\r");
            cleanAndSameHash(AnalyzerMessageBody::forText, prefix + "MSH|^~\\&|A|B|C|D|t|SECRET|ORU^R01|C1|P|2.5\rPID|1\r");
        }
    }

    // ---- 2: clinical text is not a header

    @Test
    public void clinicalTextThatStartsWithHAndASymbolIsNotChanged() {
        Prepared a = AnalyzerMessageBody.forJson("{\"comment\":\"H/O DM/HTN/IHD\"}");
        Prepared b = AnalyzerMessageBody.forJson("{\"comment\":\"H/O DM/HTN/CKD\"}");
        assertEquals("{\"comment\":\"H/O DM/HTN/IHD\"}", a.storedBody);
        assertNotEquals(a.hash, b.hash);
        for (String line : new String[]{"H/O DM/HTN/IHD", "H-1 H2 note", "H: high", "H|x", "MSH-level note", "MSH 5/6", "MSH/5/x"}) {
            String text = "C|1|I|ok\r" + line + "\rL|1|N\r";
            assertEquals(text, AnalyzerMessageBody.forAstm(text).storedBody, line);
            assertEquals(text, AnalyzerMessageBody.forText(text).storedBody, line);
            assertNotEquals(AnalyzerMessageBody.forAstm(text).hash, AnalyzerMessageBody.forAstm(text.replace("ok", "no")).hash);
            String json = "{\"c\":\"" + line + "\"}";
            assertEquals(json, AnalyzerMessageBody.forJson(json).storedBody, line);
        }
        assertEquals("H|ab|cd", AnalyzerMessageBody.forAstm("H|ab|cd").storedBody);
    }

    // ---- 3: a line that is not a segment is checked before it is joined

    @Test
    public void hl7LineAfterASegmentThatIsAHeaderOrAnAuthorizationLineIsNotJoined() {
        cleanAndSameHash(AnalyzerMessageBody::forHl7, "MSH|^~\\&|A|B|C|D|t||ORU|1\rPID|1\rMSH#^~\\&#A#B#C#D#t#SECRET#ORU#1\r");
        cleanAndSameHash(AnalyzerMessageBody::forHl7, "MSH|^~\\&|A|B|C|D|t||ORU|1\rPID|1\rH|\\^&|C|SECRET|XN\r");
        Prepared auth = AnalyzerMessageBody.forHl7("MSH|^~\\&|A|B|C|D|t||ORU|1\rPID|1\rAuthorization: Basic " + ONE + "\rOBX|1|NM|NA||5\r");
        clean(auth, ONE);
        assertTrue(auth.storedBody.contains("PID|1\r"), auth.storedBody);
        assertTrue(auth.storedBody.contains("OBX|1|NM|NA||5"), auth.storedBody);
        Prepared shortMsh = AnalyzerMessageBody.forHl7("MSH|^~\\&|A\rAuthorization: Basic " + ONE + "\r");
        clean(shortMsh, ONE);
        Prepared shortHeader = AnalyzerMessageBody.forHl7("MSH|^~\\&|A|B|C|D|t|\rMSH#^~\\&#A#B#C#D#t#" + ONE + "#ORU#1\r");
        clean(shortHeader, ONE);
    }

    @Test
    public void anImageContinuationLineIsStillJoinedInHl7() {
        Prepared p = AnalyzerMessageBody.forHl7("MSH|^~\\&|A|B|C|D|t||ORU|1\rOBX|1|ED|IMG||^Image^BMP^Base64^QUJD\rQUJE\rQUJF|||F\rOBX|2|NM|NA||5\r");
        assertFalse(p.storedBody.contains("QUJ"), p.storedBody);
        assertTrue(p.storedBody.endsWith("\rOBX|2|NM|NA||5"), p.storedBody);
    }

    // ---- 4: ASTM frames that split the header

    @Test
    public void astmFramesThatSplitTheHeaderAreJoinedBeforeTheHeaderIsRead() {
        cleanAndSameHash(AnalyzerMessageBody::forAstm, "\u00021H|\\^&|C\u001799\r\n\u00022|SECRET|XN\r\u0003AB\r\n");
        splitAndSameHash(AnalyzerMessageBody::forAstm, "\u00021H|\\^&|C|", "|XN\r\u0003AB\r\n");
        splitAndSameHash(AnalyzerMessageBody::forText, "\u00021H|\\^&|C|", "|XN\r\u0003AB\r\n");
        splitAndSameHash(m -> AnalyzerMessageBody.forMachineText("M", m), "\u00021H|\\^&|C|", "|XN\r\u0003AB\r\n");
        Prepared p = AnalyzerMessageBody.forAstm("\u00021H|\\^&|C\u001799\r\n\u00022|SECRETONE|XN\r\u0003AB\r\n");
        assertEquals("C", p.messageId);
        assertEquals("XN", p.analyzerText);
    }

    // ---- 5, 6: the sysmex address and JSON in other shapes

    @Test
    public void sysmexTextThatIsCutOrHasTextAfterTheJsonIsNotStoredAsItIs() {
        for (String text : new String[]{"{\"password\":\"" + ONE + "\"} trailing", "{\"password\":\"" + ONE + "\"", "{\"a\":1,\"password\":\"" + ONE}) {
            Prepared p = AnalyzerMessageBody.forText(text);
            clean(p, ONE);
            assertEquals("[message sha256=" + AnalyzerMessageBody.sha256(text) + " size=" + text.length() + "]", p.storedBody);
            assertEquals(AnalyzerMessageBody.sha256(text), p.hash, "the hash is of the text as it is");
        }
    }

    @Test
    public void sysmexJsonArrayAndQuotedBodyAreCleaned() {
        Prepared array = AnalyzerMessageBody.forText("[{\"password\":\"" + ONE + "\",\"v\":1}]");
        clean(array, ONE);
        assertEquals("[{\"v\":1}]", array.storedBody);
        Prepared quoted = AnalyzerMessageBody.forText("\"{\\\"password\\\":\\\"" + ONE + "\\\",\\\"v\\\":1}\"");
        clean(quoted, ONE);
        assertTrue(quoted.storedBody.contains("\\\"v\\\":1"), quoted.storedBody);
        Prepared quotedAstm = AnalyzerMessageBody.forText("\"H|\\\\^&|C|" + ONE + "|XN\"");
        clean(quotedAstm, ONE);
    }

    @Test
    public void headerInsideAOneLineJsonStringAndEscapedJsonInsideAStringAreCleaned() {
        cleanAndSameHash(AnalyzerMessageBody::forJson, "{\"m\":\"\\u000bMSH|^~\\\\&|A|B|C|D|t|SECRET|ORU|1\"}");
        cleanAndSameHash(AnalyzerMessageBody::forJson, "{\"m\":\"\\u00021H|\\\\^&|C|SECRET|XN\"}");
        cleanAndSameHash(AnalyzerMessageBody::forJson, "{\"m\":\"\\u0005\\u00021H|\\\\^&|C|SECRET|XN\\rL|1|N\"}");
        Prepared nested = AnalyzerMessageBody.forJson("{\"payload\":\"{\\\"password\\\":\\\"" + ONE + "\\\",\\\"x\\\":1}\"}");
        clean(nested, ONE);
        assertTrue(nested.storedBody.contains("x"), nested.storedBody);
    }

    // ---- 7: key names

    @Test
    public void keyNamesAreMatchedAfterTheyAreNormalised() {
        String[] secretKeys = {"password", "Password", "dbPassword", "PASS-WORD", "passwd", "pwd", "clientSecret", "secret", "accessToken", "access_token",
            "authToken", "refreshToken", "sessionToken", "token", "x-api-key", "apiKey", "api_key", "credentials", "Authorization", "user", "userName",
            "User_Name", "login", "pass", "limsSettings", "patientRecord"};
        for (String k : secretKeys) {
            Prepared p = AnalyzerMessageBody.forJson("{\"" + k + "\":\"" + ONE + "\",\"sampleId\":\"5\",\"n\":{\"" + k + "\":\"" + ONE + "\"}}");
            clean(p, ONE);
            assertEquals("{\"sampleId\":\"5\",\"n\":{}}", p.storedBody, k);
        }
        Prepared words = AnalyzerMessageBody.forJson("{\"secretions\":\"thick\",\"tokenNo\":\"45\",\"passStatus\":\"ok\",\"userCount\":3,\"loginAt\":\"x\","
                + "\"passwordHint\":\"h\",\"credentialed\":\"yes\",\"password\":true}");
        assertEquals("{\"secretions\":\"thick\",\"tokenNo\":\"45\",\"passStatus\":\"ok\",\"userCount\":3,\"loginAt\":\"x\","
                + "\"passwordHint\":\"h\",\"credentialed\":\"yes\",\"password\":true}", words.storedBody);
        Prepared keep = AnalyzerMessageBody.forJson("{\"pass\":true,\"user\":false,\"sampleId\":\"5\",\"passed\":\"yes\",\"testCode\":\"NA\",\"resultValueString\":\"136\"}");
        assertTrue(keep.storedBody.contains("\"pass\":true"), keep.storedBody);
        assertTrue(keep.storedBody.contains("\"user\":false"), keep.storedBody);
        assertTrue(keep.storedBody.contains("\"passed\":\"yes\""), keep.storedBody);
        assertTrue(keep.storedBody.contains("\"resultValueString\":\"136\""), keep.storedBody);
    }

    // ---- 8, 9: text forms

    @Test
    public void loginDataInPlainTextIsRemovedInEachForm() {
        String[] texts = {
            "Authorization : Basic SECRET", "POST / Authorization: Basic SECRET", "authorization:Bearer SECRET", "Proxy-Authorization: Digest SECRET",
            "X-Api-Key: SECRET", "x-api-key=SECRET&a=1", "a=1&password=SECRET", "password:SECRET,x", "access_token=SECRET", 
            "{\"password\":\"SECRET\"}", "password = 'SECRET'", "passwd=\"SECRET\""};
        for (String t : texts) {
            String text = t.replace("SECRET", ONE);
            for (Prepared p : new Prepared[]{AnalyzerMessageBody.forText("C|1|I|ok\r" + text + "\rL|1|N\r"), AnalyzerMessageBody.forAstm("C|1|I|ok\r" + text + "\r"),
                AnalyzerMessageBody.forHl7("MSH|^~\\&|A|B|C|D|t||ORU|1\rPID|1\r" + text + "\r"), AnalyzerMessageBody.forMachineText("M", "R|1|\r" + text)}) {
                clean(p, ONE);
                assertFalse(p.storedBody.contains("SECRETONE1"), p.storedBody);
            }
            Prepared a = AnalyzerMessageBody.forText("C|1|I|ok\r" + t.replace("SECRET", ONE) + "\r");
            Prepared b = AnalyzerMessageBody.forText("C|1|I|ok\r" + t.replace("SECRET", TWO) + "\r");
            assertEquals(a.hash, b.hash, t);
        }
    }

    @Test
    public void aCommentThatSaysAuthorizationWithoutASchemeOrATokenStays() {
        for (String line : new String[]{"Authorization: Dr X approved, K 5.6", "authorization = done by the doctor", "Authorization: Hyperkalaemia-confirmed", "No authorization needed: yes", "Authorization: Basic metabolic panel"}) {
            String text = "C|1|I|" + line + "\r";
            assertEquals(text, AnalyzerMessageBody.forAstm(text).storedBody, line);
            assertEquals("{\"c\":\"" + line + "\"}", AnalyzerMessageBody.forJson("{\"c\":\"" + line + "\"}").storedBody, line);
        }
    }

    @Test
    public void cleaningIsDoneOnceAndTheResultIsStable() {
        String text = "Authorization: Basic " + ONE + "\rx=1&password=" + ONE + "\r";
        String once = AnalyzerMessageBody.scrubLogin(text);
        assertNotEquals(text, once);
        assertSame(once, AnalyzerMessageBody.scrubLogin(once));
    }

    // ---- 10: an image of an ASTM record with line breaks

    @Test
    public void astmImageWithLineBreaksIsOneImageValue() {
        String image = "^Image^BMP^Base64^QUJDQUJD\r\nQUJEQUJE\r\nQUJFQUJF";
        String joined = "^Image^BMP^Base64^QUJDQUJDQUJEQUJEQUJFQUJF";
        String astm = "H|\\^&|||X\rR|1|^IMG|" + image + "\rL|1|N\r";
        for (Prepared p : new Prepared[]{AnalyzerMessageBody.forAstm(astm), AnalyzerMessageBody.forText(astm)}) {
            assertFalse(p.storedBody.contains("QUJ"), p.storedBody);
            assertEquals("H|\\^&|||X\rR|1|^IMG|[image sha256=" + AnalyzerMessageBody.sha256(joined) + " size=" + joined.length() + "]\rL|1|N\r", p.storedBody);
        }
        assertNotEquals(AnalyzerMessageBody.forAstm(astm).hash, AnalyzerMessageBody.forAstm(astm.replace("QUJFQUJF", "QUJFQUJG")).hash);
    }

    // ---- review of the pull request

    @Test
    public void aQuotedValueEndsAtItsOwnClosingQuote() {
        // each backslash and quote below is a character of the text
        cleanAndSameHash(AnalyzerMessageBody::forText, "x password=\"\\\"SECRET\" K 5.6");
        cleanAndSameHash(AnalyzerMessageBody::forText, "x password=\"ab\\\"SECRET\" K 5.6");
        cleanAndSameHash(AnalyzerMessageBody::forText, "x {\\\"password\\\":\\\"ab\\\\\\\"SECRET\\\",\\\"k\\\":5.6}");
        cleanAndSameHash(AnalyzerMessageBody::forText, "x {\\\\\\\"password\\\\\\\":\\\\\\\"SECRET\\\\\\\",\\\\\\\"k\\\\\\\":5.6}");
        assertTrue(AnalyzerMessageBody.forText("x \\\\\\\"password\\\\\\\":\\\\\\\"ab\\\\\\\",\\\\\\\"k\\\\\\\":5.6").storedBody.endsWith(",\\\\\\\"k\\\\\\\":5.6"));
        assertTrue(AnalyzerMessageBody.forText("x password=\"ab\\\"cd\" K 5.6").storedBody.endsWith("\" K 5.6"));
        assertTrue(AnalyzerMessageBody.forText("x password=\"ab\\\\\" K 5.6").storedBody.endsWith("\" K 5.6"));
        assertTrue(AnalyzerMessageBody.forText("x password='ab' K 5.6").storedBody.endsWith("' K 5.6"));
    }

    @Test
    public void eachValueAfterASchemeThatIsNotBasicGoes() {
        String value = "abcdefgh";
        for (String scheme : new String[]{"Bearer", "bearer", "Digest", "Negotiate", "NTLM"}) {
            String text = "Authorization: " + scheme + " " + value;
            for (Prepared p : new Prepared[]{AnalyzerMessageBody.forText("C|1|I|ok\r" + text + "\rL|1|N\r"),
                AnalyzerMessageBody.forAstm("H|\\^&|||X\rC|1|I|" + text + "\rL|1|N\r"),
                AnalyzerMessageBody.forHl7("MSH|^~\\&|A|B|C|D|t||ORU|1\rNTE|1||" + text + "\r"),
                AnalyzerMessageBody.forJson("{\"comment\":\"" + text + " K 5.6\"}")}) {
                clean(p, value);
            }
        }
        assertTrue(AnalyzerMessageBody.forJson("{\"comment\":\"Authorization: Bearer ab K 5.6\"}").storedBody.endsWith(" K 5.6\"}"));
    }

    @Test
    public void aShortBasicLoginGoesAndABasicTestNameStays() {
        String shortLogin = java.util.Base64.getEncoder().encodeToString("u:p".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        Prepared p = AnalyzerMessageBody.forJson("{\"comment\":\"Authorization: Basic " + shortLogin + " K 5.6\"}");
        clean(p, shortLogin);
        assertTrue(p.storedBody.contains(" K 5.6"), p.storedBody);
        for (String text : new String[]{"Authorization: Basic metabolic panel", "Authorization: basic test done", "Authorization: Basic iron 12"}) {
            assertEquals("{\"comment\":\"" + text + "\"}", AnalyzerMessageBody.forJson("{\"comment\":\"" + text + "\"}").storedBody);
        }
    }

    @Test
    public void loginInALongJsonTextIsNotInTheHash() {
        String longText = "k".repeat(AnalyzerMessageBody.MAX_VALUE_LENGTH + 1);
        assertEquals(AnalyzerMessageBody.forJson("{\"comment\":\"password=" + ONE + " " + longText + "\"}").storedBody,
                AnalyzerMessageBody.forJson("{\"comment\":\"password=" + TWO + " " + longText + "\"}").storedBody);
        cleanAndSameHash(AnalyzerMessageBody::forJson, "{\"m\":\"MSH|^~\\\\&|A|B|C|D|t|SECRET|ORU^R01|C1|P|2.5\\rNTE|1||" + longText + "\"}");
        cleanAndSameHash(AnalyzerMessageBody::forJson, "{\"comment\":\"password=SECRET " + "k".repeat(AnalyzerMessageBody.MAX_VALUE_LENGTH + 1) + "\"}");
        assertNotEquals(AnalyzerMessageBody.forJson("{\"c\":\"" + "k".repeat(5000) + "\"}").hash,
                AnalyzerMessageBody.forJson("{\"c\":\"" + "m".repeat(5000) + "\"}").hash);
    }
}
