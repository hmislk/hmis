package com.divudi.bean.inward;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A surgery timed service update with no Start Time is refused before it is saved. */
public class SurgeryTimedItemStartTimeRefusalTest {

    private static String source() throws Exception {
        return new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/divudi/bean/inward/InwardTimedItemController.java")), StandardCharsets.UTF_8)
                .replace("\r\n", "\n");
    }

    private static String body(String src, String signature) {
        int start = src.indexOf(signature);
        assertTrue(start > 0, signature);
        int end = src.indexOf("\n    }\n", start);
        return src.substring(start, end);
    }

    @Test
    void updateRefusalReturnsBeforeSave() throws Exception {
        String b = body(source(), "private void applyTimedServiceUpdate(BillFee bf)");
        int check = b.indexOf("if (isStartTimeMissing(bf.getPatientItem())) {");
        int ret = b.indexOf("return;", check);
        int save = b.indexOf("savePatientItem(");
        assertTrue(check >= 0 && ret > check && ret < save);
        // Only the refusal's own lines sit between the check and its return.
        String block = b.substring(check, ret);
        assertTrue(block.contains("reloadSurgeryTimedComponents();"));
        assertFalse(block.contains("}"), "return must be inside the refusal block, not after it closes");
        assertTrue(block.indexOf("{") < block.indexOf("reloadSurgeryTimedComponents();"));
    }

    @Test
    void stopChecksStartTimeBeforeAssigningEndTime() throws Exception {
        String b = body(source(), "public void stopTimedService(BillFee bf)");
        int check = b.indexOf("if (isStartTimeMissing(bf.getPatientItem())) {");
        int ret = b.indexOf("return;", check);
        int assign = b.indexOf("setToTime(now)");
        assertTrue(check >= 0 && ret > check);
        assertTrue(assign > ret, "End Time must be assigned after the refusal");
        assertFalse(b.substring(check, ret).contains("}"));
    }

    @Test
    void refusalReloadsThisControllersList() throws Exception {
        String src = source();
        String b = body(src, "private void reloadSurgeryTimedComponents()");
        assertTrue(b.contains("refreshTimedEncounterComponents()") && b.contains("selectSurgeryBillListener()"));
    }
}
