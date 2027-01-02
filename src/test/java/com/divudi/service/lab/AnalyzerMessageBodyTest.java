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
    public void hl7InsideJsonHasTheSameHashRulesAsHl7() {
        AnalyzerMessageBody.Prepared a = AnalyzerMessageBody.forJson(inJson(hl7("20260101120000", "C1", "^Image^BMP^Base64^QUJD")));
        AnalyzerMessageBody.Prepared b = AnalyzerMessageBody.forJson(inJson(hl7("20260101120500", "C2", "^Image^BMP^Base64^QUJD")));
        assertEquals(a.hash, b.hash);
        assertNotEquals(a.storedBody, b.storedBody);
        assertNotEquals(a.hash, AnalyzerMessageBody.forJson(inJson(hl7("20260101120000", "C1", "^Image^BMP^Base64^QUJE"))).hash);
    }

    private static String inJson(String text) {
        com.google.gson.JsonObject o = new com.google.gson.JsonObject();
        o.addProperty("message", text);
        return o.toString();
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
        // lines of 100 characters: one longer line would be taken as an image
        String line = "R|1|^A|" + "x".repeat(92) + "\r";
        String big = line.repeat(10_001);
        AnalyzerMessageBody.Prepared p = AnalyzerMessageBody.forText(big);
        assertEquals("[message sha256=" + AnalyzerMessageBody.sha256(big) + " size=" + big.length() + "]", p.storedBody);
        assertEquals(64, p.hash.length());
        assertEquals(1_000_000, AnalyzerMessageBody.forText(line.repeat(10_000)).storedBody.length());
        assertTrue(AnalyzerMessageBody.forHl7("MSH|^~\\&|a|b|c|d|t||ORU|1|P|2.5\r" + ("NTE|1||" + "x".repeat(92) + "\r").repeat(10_001)).storedBody.startsWith("[message sha256="));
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

    // ---- header security fields, other formats, images (review of #27342)

    private static void assertNoMarker(AnalyzerMessageBody.Prepared p, String marker) {
        assertFalse(p.storedBody.contains(marker), "stored text has " + marker);
    }

    @Test
    public void hl7SecurityFieldMsh8IsBlankInTheStoredTextAndInTheHash() {
        String a = "MSH|^~\\&|App|Fac|oHIMS|HOSP|20260101120000|SECRETONE|OUL^R22|C1|P|2.5\rSPM|1|100\rOBX|1|NM|NA||136|u\r";
        String b = a.replace("SECRETONE", "SECRETTWO").replace("C1", "C2").replace("20260101120000", "20260101120500");
        AnalyzerMessageBody.Prepared p = AnalyzerMessageBody.forHl7(a);
        assertNoMarker(p, "SECRETONE");
        assertTrue(p.storedBody.startsWith("MSH|^~\\&|App|Fac|oHIMS|HOSP|20260101120000||OUL^R22|C1|P|2.5\r"), p.storedBody);
        assertEquals(p.hash, AnalyzerMessageBody.forHl7(b).hash, "the security field is not in the hash");
        assertEquals(p.hash, AnalyzerMessageBody.forHl7("MSH|^~\\&|App|Fac|oHIMS|HOSP|20260101120000||OUL^R22|C1|P|2.5\rSPM|1|100\rOBX|1|NM|NA||136|u\r").hash);
    }

    @Test
    public void hl7WithOtherSeparatorsAndAMllpFrameIsCleanedToo() {
        String a = "\u000bMSH#^~\\&#App#Fac#oHIMS#HOSP#t#SECRETONE#OUL^R22#C9#P#2.5\rSPM#1#100\rOBX#1#ED#IMG##^Image^BMP^Base64^QUJD\rQUJE#F\r\u001c\r";
        AnalyzerMessageBody.Prepared p = AnalyzerMessageBody.forHl7(a);
        assertNoMarker(p, "SECRETONE");
        assertNoMarker(p, "QUJD");
        assertNoMarker(p, "QUJE");
        assertEquals("C9", p.messageId);
        assertTrue(p.storedBody.startsWith("\u000bMSH#^~\\&#App#Fac#oHIMS#HOSP#t##OUL^R22#C9"), p.storedBody);
        assertEquals(p.hash, AnalyzerMessageBody.forHl7(a.replace("SECRETONE", "SECRETTWO")).hash);
    }

    @Test
    public void astmSecurityFieldH4IsBlankInTheStoredTextAndInTheHash() {
        String a = "H|\\^&|CTRL1|SECRETONE|Sysmex^XN|||||||P||20260101120000\rR|1|^WBC|7.5\rL|1|N\r";
        AnalyzerMessageBody.Prepared p = AnalyzerMessageBody.forAstm(a);
        assertNoMarker(p, "SECRETONE");
        assertTrue(p.storedBody.startsWith("H|\\^&|CTRL1||Sysmex^XN|"), p.storedBody);
        assertEquals(p.hash, AnalyzerMessageBody.forAstm(a.replace("SECRETONE", "SECRETTWO")).hash);
        assertEquals("Sysmex^XN", p.analyzerText);
    }

    @Test
    public void astmFramedTextWithAnotherDelimiterIsCleanedToo() {
        String a = "\u00021H;\\^&;CTRL1;SECRETONE;Sysmex^XN;;;;;;;P;;20260101120000\r\u00022R;1;^WBC;7.5\r\u0003\r\n";
        AnalyzerMessageBody.Prepared p = AnalyzerMessageBody.forAstm(a);
        assertNoMarker(p, "SECRETONE");
        assertTrue(p.storedBody.contains("\u00022R;1;^WBC;7.5"), p.storedBody);
        assertEquals(p.hash, AnalyzerMessageBody.forAstm(a.replace("SECRETONE", "SECRETTWO")).hash);
    }

    @Test
    public void astmControlIdIsNotInTheHashLikeTheHl7ControlId() {
        String a = "H|\\^&|CTRL1||Sysmex^XN|||||||P||20260101120000\rR|1|^WBC|7.5\r";
        AnalyzerMessageBody.Prepared p = AnalyzerMessageBody.forAstm(a);
        assertEquals(p.hash, AnalyzerMessageBody.forAstm(a.replace("CTRL1", "CTRL2")).hash);
        assertEquals("CTRL1", p.messageId);
        assertNotEquals(p.hash, AnalyzerMessageBody.forAstm(a.replace("7.5", "7.6")).hash);
    }

    @Test
    public void textOfTheSysmexAddressIsCleanedLikeAstmAndLikeJson() {
        AnalyzerMessageBody.Prepared a = AnalyzerMessageBody.forText("H|\\^&|C|SECRETONE|XN\rR|1|^^^^WBC|7.5\r");
        assertNoMarker(a, "SECRETONE");
        assertEquals(a.hash, AnalyzerMessageBody.forText("H|\\^&|C|SECRETTWO|XN\rR|1|^^^^WBC|7.5\r").hash);
        AnalyzerMessageBody.Prepared auth = AnalyzerMessageBody.forText("authorization: Basic QWxhZGRpbjpvcGVu\r\nR|1|^^^^WBC|7.5\r\n");
        assertNoMarker(auth, "QWxhZGRpbjpvcGVu");
        assertTrue(auth.storedBody.contains("R|1|^^^^WBC|7.5"));
        AnalyzerMessageBody.Prepared json = AnalyzerMessageBody.forText("{\"username\":\"u1x\",\"pass\":\"p1x\",\"apiKey\":\"k1x\",\"Token\":\"t1x\",\"data\":\"x\"}");
        for (String m : new String[]{"u1x", "p1x", "k1x", "t1x"}) {
            assertNoMarker(json, m);
        }
        assertTrue(json.storedBody.contains("\"data\":\"x\""));
    }

    @Test
    public void moreLoginKeysAreRemovedFromJsonAndAHeaderInsideAStringIsCleaned() {
        String json = "{\"a\":{\"pass\":\"p1x\",\"api_key\":\"k1x\",\"Access-Token\":\"t1x\",\"secret\":\"s1x\",\"Authorization\":\"Basic b1x\"},"
                + "\"m\":\"MSH|^~\\\\&|A|B|C|D|t|SECRETONE|ORU|1\\rOBX|1|NM|NA||136\",\"keep\":\"v\"}";
        AnalyzerMessageBody.Prepared p = AnalyzerMessageBody.forJson(json);
        for (String m : new String[]{"p1x", "k1x", "t1x", "s1x", "b1x", "SECRETONE"}) {
            assertNoMarker(p, m);
        }
        assertTrue(p.storedBody.contains("\"keep\":\"v\""));
        assertEquals(p.hash, AnalyzerMessageBody.forJson(json.replace("SECRETONE", "SECRETTWO").replace("p1x", "other")).hash);
    }

    @Test
    public void mwapiByteListWithAHeaderIsCleanedAndANormalOneIsNotChanged() {
        String header = "H|\\^&|C|SECRETONE|XN";
        AnalyzerMessageBody.Prepared p = AnalyzerMessageBody.forMachineText("SysMex", AnalyzerMessageBody.encodeBytes(header));
        String shown = AnalyzerMessageBody.decodeBytes(p.storedBody);
        assertNotNull(shown);
        assertFalse(shown.contains("SECRETONE"));
        assertEquals(p.hash, AnalyzerMessageBody.forMachineText("SysMex", AnalyzerMessageBody.encodeBytes(header.replace("SECRETONE", "SECRETTWO"))).hash);
        assertEquals("2 65 66 3", AnalyzerMessageBody.forMachineText("SysMex", "2 65 66 3").storedBody);
        assertEquals("not bytes", AnalyzerMessageBody.forMachineText("SysMex", "not bytes").storedBody);
    }

    @Test
    public void imagesInAstmAndInTheSysmexTextAreStoredAsHashAndSize() {
        String image = "^Image^BMP^Base64^QUJDQUJD";
        String astm = "H|\\^&|||X\rR|1|^IMG|" + image + "\rL|1|N\r";
        for (AnalyzerMessageBody.Prepared p : new AnalyzerMessageBody.Prepared[]{AnalyzerMessageBody.forAstm(astm), AnalyzerMessageBody.forText(astm)}) {
            assertNoMarker(p, "QUJD");
            assertTrue(p.storedBody.contains("R|1|^IMG|[image sha256=" + AnalyzerMessageBody.sha256(image) + " size=" + image.length() + "]\r"), p.storedBody);
        }
        assertNotEquals(AnalyzerMessageBody.forAstm(astm).hash, AnalyzerMessageBody.forAstm(astm.replace("QUJDQUJD", "QUJDQUJE")).hash);
    }
}
