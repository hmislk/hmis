package com.divudi.bean.channel;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Source check (#27205): the checked fee list and the bill writer use one fee query.
 */
public class ByMonthFillFeesSourceTest {

    private static String source() throws Exception {
        return new String(Files.readAllBytes(Paths.get("src/main/java/com/divudi/bean/channel/BookingControllerViewScopeMonth.java")), StandardCharsets.UTF_8);
    }

    private static String methodBody(String src, String header) {
        int start = src.indexOf(header);
        assertTrue(start >= 0, header);
        int next = src.indexOf("@PostConstruct", start);
        return src.substring(start, next > 0 ? next : start + 3000);
    }

    @Test
    public void fillFeesUsesTheSameSessionFeeQueryAsTheBillWriter() throws Exception {
        String src = source();
        String fill = methodBody(src, "public void fillFees() {");
        assertTrue(fill.contains("sessionFees = findServiceSessionFees(selectedSessionInstance.getOriginatingSession());"));
        assertFalse(fill.contains("f.serviceSession=:ses"));
        assertTrue(src.contains("and (f.serviceSession=:ses \"\n                + \" or f.item=:ses )\"")
                || src.contains("or f.item=:ses )"));
        assertTrue(src.contains("sessionsFees = findServiceSessionFees((ServiceSession) billItem.getItem());"));
    }
}
