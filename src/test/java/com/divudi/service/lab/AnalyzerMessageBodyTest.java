package com.divudi.service.lab;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class AnalyzerMessageBodyTest {

    private static String bundle(String user, String pass, String issued, String value, String order) {
        String records = "\"resultsRecords\":[{\"sampleId\":\"100\",\"testCode\":\"NA\",\"resultValueString\":\"" + value + "\"}]";
        String settings = "\"middlewareSettings\":{\"analyzerDetails\":{\"analyzerName\":\"HumaLyte\",\"analyzerId\":\"7\"},"
                + "\"limsSettings\":{\"limsServerBaseUrl\":\"http://example.invalid/api\",\"username\":\"" + user
                + "\",\"password\":\"" + pass + "\"}}";
        String patient = "\"patientRecord\":{\"patientName\":\"MWSIM Patient\"}";
        String issuedPart = "\"issuedDate\":\"" + issued + "\"";
        if ("ab".equals(order)) {
            return "{" + settings + "," + records + "," + patient + "," + issuedPart + "}";
        }
        return "{" + issuedPart + "," + patient + "," + records + "," + settings + "}";
    }

    @Test
    public void testResultsBodyHasNoLoginDataUrlOrPatientRecord() {
        AnalyzerMessageBody.Prepared p = AnalyzerMessageBody.forJson(bundle("mwsim", "s3cret-pw", "t1", "136", "ab"));
        assertFalse(p.storedBody.contains("mwsim"), p.storedBody);
        assertFalse(p.storedBody.contains("s3cret-pw"), p.storedBody);
        assertFalse(p.storedBody.contains("example.invalid"), p.storedBody);
        assertFalse(p.storedBody.contains("MWSIM Patient"), p.storedBody);
        assertTrue(p.storedBody.contains("\"testCode\":\"NA\""), p.storedBody);
        assertTrue(p.storedBody.contains("\"issuedDate\":\"t1\""), p.storedBody);
    }

    @Test
    public void observationBodyHasNoUsernameOrPasswordAtAnyDepthAndAnyCase() {
        String json = "{\"sampleId\":\"5\",\"username\":\"mwsim\",\"PassWord\":\"s3cret-pw\","
                + "\"extra\":{\"USERNAME\":\"x1\",\"list\":[{\"password\":\"y2\"}]},\"observationValue\":\"4.1\"}";
        AnalyzerMessageBody.Prepared p = AnalyzerMessageBody.forJson(json);
        for (String s : new String[]{"mwsim", "s3cret-pw", "x1", "y2", "sername", "assword"}) {
            assertFalse(p.storedBody.toLowerCase().contains(s.toLowerCase()), s + " in " + p.storedBody);
        }
        assertTrue(p.storedBody.contains("\"observationValue\":\"4.1\""));
    }

    @Test
    public void hashIsStableForKeyOrderLoginAndIssuedDate() {
        String a = AnalyzerMessageBody.forJson(bundle("mwsim", "pw1", "t1", "136", "ab")).hash;
        String b = AnalyzerMessageBody.forJson(bundle("other", "pw2", "t2", "136", "ba")).hash;
        assertEquals(a, b);
        assertEquals(64, a.length());
        assertNotEquals(a, AnalyzerMessageBody.forJson(bundle("mwsim", "pw1", "t1", "137", "ab")).hash);
    }

    @Test
    public void imageIsReplacedByHashAndSizeButTheHashIsOfTheWholeMessage() {
        String image = "^Image^BMP^Base64^" + "QUJD".repeat(50);
        String json = "{\"sampleId\":\"5\",\"observationValue\":\"" + image + "\"}";
        AnalyzerMessageBody.Prepared p = AnalyzerMessageBody.forJson(json);
        assertFalse(p.storedBody.contains("QUJD"), p.storedBody);
        assertTrue(p.storedBody.contains("[image sha256=" + AnalyzerMessageBody.sha256(image) + " size=" + image.length() + "]"), p.storedBody);
        String other = "{\"sampleId\":\"5\",\"observationValue\":\"" + image + "A\"}";
        assertNotEquals(p.hash, AnalyzerMessageBody.forJson(other).hash);
    }

    @Test
    public void longValueIsReplacedLikeAnImage() {
        String longValue = "x".repeat(4001);
        AnalyzerMessageBody.Prepared p = AnalyzerMessageBody.forJson("{\"v\":\"" + longValue + "\",\"w\":\"" + "y".repeat(4000) + "\"}");
        assertFalse(p.storedBody.contains("xxxx"));
        assertTrue(p.storedBody.contains("size=4001]"));
        assertTrue(p.storedBody.contains("yyyy"), "4000 characters is kept");
    }

    @Test
    public void notJsonThrows() {
        assertThrows(IllegalArgumentException.class, () -> AnalyzerMessageBody.forJson("not json {"));
        assertThrows(IllegalArgumentException.class, () -> AnalyzerMessageBody.forJson("[1,2]"));
        assertThrows(IllegalArgumentException.class, () -> AnalyzerMessageBody.forJson(null));
    }

    private static String hl7(String time, String controlId, String edValue) {
        return "MSH|^~\\&|HumaLyte|LAB1|oHIMS|HOSP|" + time + "||OUL^R22^OUL_R22|" + controlId + "|P|2.5\r"
                + "SPM|1|100\r"
                + "OBX|1|NM|NA^Sodium||136|mmol/L|||||F\r"
                + "OBX|2|ED|IMG^Histogram||" + edValue + "|||||F\r";
    }

    @Test
    public void hl7HashIgnoresMessageTimeAndControlIdAndKeepsTheControlIdAsMessageId() {
        AnalyzerMessageBody.Prepared a = AnalyzerMessageBody.forHl7(hl7("20260101120000", "C1", "^Image^BMP^Base64^QUJD"));
        AnalyzerMessageBody.Prepared b = AnalyzerMessageBody.forHl7(hl7("20260101120500", "C2", "^Image^BMP^Base64^QUJD"));
        assertEquals(a.hash, b.hash);
        assertEquals("C1", a.messageId);
        assertEquals("C2", b.messageId);
        assertEquals("HumaLyte / LAB1", a.analyzerText);
        assertNotEquals(a.hash, AnalyzerMessageBody.forHl7(hl7("20260101120000", "C1", "^Image^BMP^Base64^QUJE")).hash);
    }

    @Test
    public void hl7EdFieldAndImageValueAreReplacedAndOtherSegmentsStay() {
        String raw = hl7("20260101120000", "C1", "JVBERi0xLjQ=");
        AnalyzerMessageBody.Prepared p = AnalyzerMessageBody.forHl7(raw);
        assertFalse(p.storedBody.contains("JVBERi0xLjQ="), p.storedBody);
        assertTrue(p.storedBody.contains("[image sha256=" + AnalyzerMessageBody.sha256("JVBERi0xLjQ=") + " size=12]"), p.storedBody);
        assertTrue(p.storedBody.contains("OBX|1|NM|NA^Sodium||136|mmol/L|||||F"), p.storedBody);
        assertTrue(p.storedBody.startsWith("MSH|^~\\&|HumaLyte|LAB1|oHIMS|HOSP|20260101120000||OUL^R22^OUL_R22|C1|"), p.storedBody);
        AnalyzerMessageBody.Prepared q = AnalyzerMessageBody.forHl7(hl7("20260101120000", "C1", "^Image^BMP^Base64^QUJD"));
        assertFalse(q.storedBody.contains("QUJD"));
    }

    @Test
    public void astmHashIgnoresTheTimeOfTheHeaderRecord() {
        String a = "H|\\^&|||Sysmex^XN|||||||P||20260101120000\rP|1\rR|1|^WBC|7.5|10^3/uL\rL|1|N\r";
        String b = "H|\\^&|||Sysmex^XN|||||||P||20260101130000\rP|1\rR|1|^WBC|7.5|10^3/uL\rL|1|N\r";
        String c = "H|\\^&|||Sysmex^XN|||||||P||20260101130000\rP|1\rR|1|^WBC|7.6|10^3/uL\rL|1|N\r";
        assertEquals(AnalyzerMessageBody.forAstm(a).hash, AnalyzerMessageBody.forAstm(b).hash);
        assertNotEquals(AnalyzerMessageBody.forAstm(a).hash, AnalyzerMessageBody.forAstm(c).hash);
        assertEquals(a, AnalyzerMessageBody.forAstm(a).storedBody, "the stored text is the decoded text");
        assertEquals("Sysmex^XN", AnalyzerMessageBody.forAstm(a).analyzerText);
    }

    @Test
    public void mwapiHashIsMachineAndMessage() {
        AnalyzerMessageBody.Prepared a = AnalyzerMessageBody.forMachineText("SysMex", "02 41 42");
        assertEquals("02 41 42", a.storedBody);
        assertEquals(AnalyzerMessageBody.sha256("SysMex\n02 41 42"), a.hash);
        assertNotEquals(a.hash, AnalyzerMessageBody.forMachineText("Dimension", "02 41 42").hash);
    }

    @Test
    public void errorTextIsTheClassNameOnly() {
        assertEquals("IllegalStateException", AnalyzerMessageBody.errorTextOf(new IllegalStateException("Bad value 'Jane Doe' for sample 123456789")));
        assertEquals("NullPointerException", AnalyzerMessageBody.errorTextOf(new NullPointerException()));
        assertNull(AnalyzerMessageBody.errorTextOf(null));
    }

    @Test
    public void bodyOverTheLimitIsStoredAsHashAndSizeButTheHashIsOfTheWholeText() {
        String big = "x".repeat(1_000_001);
        AnalyzerMessageBody.Prepared p = AnalyzerMessageBody.forText(big);
        assertEquals("[message sha256=" + AnalyzerMessageBody.sha256(big) + " size=1000001]", p.storedBody);
        assertEquals(AnalyzerMessageBody.sha256(big), p.hash);
        assertEquals(1_000_000, AnalyzerMessageBody.forText("x".repeat(1_000_000)).storedBody.length());
        assertTrue(AnalyzerMessageBody.forHl7("MSH|^~\\&|a|b|c|d|t||ORU|1|P|2.5\rNTE|1||" + big).storedBody.startsWith("[message sha256="));
        assertTrue(AnalyzerMessageBody.forAstm(big).storedBody.startsWith("[message sha256="));
        assertTrue(AnalyzerMessageBody.forMachineText("M", big).storedBody.startsWith("[message sha256="));
        assertTrue(AnalyzerMessageBody.forJson("{\"a\":\"" + "y".repeat(3000) + "\",\"b\":[" + "1,".repeat(500_000) + "1]}").storedBody.startsWith("[message sha256="));
    }

    @Test
    public void imageWithLineBreaksInsideIsJoinedBeforeItIsReplaced() {
        String image = "^Image^BMP^Base64^QUJD";
        String broken = "MSH|^~\\&|HumaLyte|LAB1|oHIMS|HOSP|20260101120000||OUL^R22|C1|P|2.5\r"
                + "SPM|1|100\r"
                + "OBX|1|ED|IMG^Histogram||" + image + "\r\nRFVGR0hJ\nSktM|||||F\r";
        String joined = broken.replace("\r\nRFVGR0hJ\nSktM", "RFVGR0hJSktM");
        AnalyzerMessageBody.Prepared p = AnalyzerMessageBody.forHl7(broken);
        assertFalse(p.storedBody.contains("RFVGR0hJ"), p.storedBody);
        assertFalse(p.storedBody.contains("SktM"), p.storedBody);
        assertTrue(p.storedBody.contains("size=" + (image + "RFVGR0hJSktM").length() + "]"), p.storedBody);
        assertEquals(AnalyzerMessageBody.forHl7(joined).hash, p.hash);
        // a normal message is not changed
        String normal = "MSH|^~\\&|a|b|c|d|t||OUL^R22|C1|P|2.5\rSPM|1|100\rOBX|1|NM|NA||136|u|||||F\r";
        assertEquals("MSH|^~\\&|a|b|c|d|t||OUL^R22|C1|P|2.5\rSPM|1|100\rOBX|1|NM|NA||136|u|||||F", AnalyzerMessageBody.forHl7(normal).storedBody);
    }
}
