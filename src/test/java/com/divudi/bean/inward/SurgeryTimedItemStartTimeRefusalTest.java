package com.divudi.bean.inward;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** A surgery timed service update with no Start Time is refused before it is saved. */
public class SurgeryTimedItemStartTimeRefusalTest {

    @Test
    void updateRefusesMissingStartTimeBeforeSaving() throws Exception {
        String src = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/divudi/bean/inward/InwardTimedItemController.java")), StandardCharsets.UTF_8);
        int start = src.indexOf("private void applyTimedServiceUpdate(BillFee bf)");
        assertTrue(start > 0);
        int check = src.indexOf("isStartTimeMissing(bf.getPatientItem())", start);
        int refuse = src.indexOf("Enter the Start Time.", start);
        int refresh = src.indexOf("refreshTimedEncounterComponents()", start);
        int save = src.indexOf("savePatientItem(bf.getPatientItem())", start);
        assertTrue(check > 0 && check < refuse);
        assertTrue(refuse < refresh && refresh < save);
    }
}
