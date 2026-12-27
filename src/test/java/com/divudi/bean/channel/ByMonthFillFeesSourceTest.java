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
        int end = src.indexOf("\n    }\n", start);
        return src.substring(start, end > 0 ? end : start + 3000);
    }

    @Test
    public void fillFeesUsesTheSameSessionFeeQueryAsTheBillWriter() throws Exception {
        String src = source();
        String fill = methodBody(src, "public void fillFees() {");
        assertTrue(fill.contains("sessionFees = findServiceSessionFees(selectedSessionInstance.getOriginatingSession());"));
        assertFalse(fill.contains("f.serviceSession=:ses"));
        String query = methodBody(src, "public List<ItemFee> findServiceSessionFees(");
        assertTrue(query.contains("f.serviceSession=:ses") && query.contains("f.item=:ses"));
        String writer = src.substring(src.indexOf("private List<BillFee> createBillFeeForSessions(Bill bill, BillItem billItem, boolean thisIsAnAdditionalFee, PriceMatrix priceMatrix, PaymentMethod"),
                src.indexOf("private List<BillFee> createBillFeeForSessionsForPatientPortal("));
        assertTrue(writer.contains("sessionsFees = findServiceSessionFees((ServiceSession) billItem.getItem());"));
    }
}
