package com.divudi.service.lab;

import com.divudi.service.lab.AnalyzerMessageBody.Prepared;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Clinical text stays byte for byte in every format, and two different values give two hashes. */
public class AnalyzerMessageBodyClinicalTextTest {

    private static final String[] TEXTS = {
        "Secretion: scanty", "Secretion: purulent", "Vaginal secretion: thick white", "Secretions: thick", "Secretary: Dr Silva",
        "Token No: 45", "Token: 45", "Pass=3", "QC pass = 3 of 3", "login: ward 5", "user: Nimal", "username=Nimal", "credentialed: yes",
        "Authorization: Dr X approved", "Authorization: Basic metabolic panel", "H/O DM/HTN/IHD", "H-5-6-7-8", "10*3/uL",
        "password policy: strict", "Hypertoken=5"};

    @Test
    public void clinicalTextStaysInEveryFormat() {
        for (String t : TEXTS) {
            String text = "C|1|I|" + t + "\r";
            String other = "C|1|I|" + t + "x\r";
            assertEquals(text, AnalyzerMessageBody.forText(text).storedBody, t);
            assertEquals(text, AnalyzerMessageBody.forAstm(text).storedBody, t);
            assertEquals(text, AnalyzerMessageBody.forMachineText("M", text).storedBody, t);
            assertNotEquals(AnalyzerMessageBody.forText(text).hash, AnalyzerMessageBody.forText(other).hash, t);
            assertNotEquals(AnalyzerMessageBody.forAstm(text).hash, AnalyzerMessageBody.forAstm(other).hash, t);

            String hl7 = "MSH|^~\\&|A|B|C|D|t||ORU|1\rNTE|1||" + t;
            assertEquals(hl7, AnalyzerMessageBody.forHl7(hl7).storedBody, t);
            assertNotEquals(AnalyzerMessageBody.forHl7(hl7).hash, AnalyzerMessageBody.forHl7(hl7 + "x").hash, t);

            String json = "{\"comment\":\"" + t + "\"}";
            Prepared p = AnalyzerMessageBody.forJson(json);
            assertEquals(json, p.storedBody, t);
            assertNotEquals(p.hash, AnalyzerMessageBody.forJson(json.replace("\"}", "x\"}")).hash, t);
            assertEquals(json, AnalyzerMessageBody.forText(json).storedBody, t);
        }
    }

    @Test
    public void clinicalJsonKeysAndValuesStayAndTheBodyIsNotReplacedByAMarker() {
        String json = "{\"testName\":\"Secretions:\",\"result\":\"thick\",\"secretions\":\"scanty\",\"tokenNo\":\"45\",\"passStatus\":\"3 of 3\"}";
        assertEquals(json, AnalyzerMessageBody.forJson(json).storedBody);
        assertEquals(json, AnalyzerMessageBody.forText(json).storedBody);
        assertNotEquals(AnalyzerMessageBody.forJson(json).hash, AnalyzerMessageBody.forJson(json.replace("thick", "thin")).hash);
        assertNotEquals(AnalyzerMessageBody.forJson(json).hash, AnalyzerMessageBody.forJson(json.replace("scanty", "heavy")).hash);
    }

    @Test
    public void lineBreaksInsideAnHl7CommentStay() {
        String start = "MSH|^~\\&|A|B|C|D|20260101||ORU^R01|1|P|2.5\rOBX|1|TX|CULT||Growth: 10";
        String broken = AnalyzerMessageBody.forHl7(start + "\n5 CFU/mL\nE. coli").storedBody;
        assertTrue(broken.contains("Growth: 10\n5 CFU/mL\nE. coli"), broken);
        assertNotEquals(AnalyzerMessageBody.forHl7(start + "\n5 CFU/mL").hash, AnalyzerMessageBody.forHl7(start + "5 CFU/mL").hash);
    }

    @Test
    public void pwdInFreeTextStaysAndALoginSentAsANumberGoes() {
        String kept = AnalyzerMessageBody.forText("O|1||S1\rC|1|PWD: 15.2, Pwd = 9 mm").storedBody;
        assertTrue(kept.contains("PWD: 15.2, Pwd = 9 mm"), kept);
        String body = AnalyzerMessageBody.forJson("{\"username\":98765,\"password\":98766,\"pass\":3,\"login\":4,\"v\":1}").storedBody;
        assertEquals("{\"pass\":3,\"login\":4,\"v\":1}", body);
    }
}
