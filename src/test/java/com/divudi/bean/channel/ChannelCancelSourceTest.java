package com.divudi.bean.channel;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Source checks for the cancel of a settled channel booking (#27158).
 */
public class ChannelCancelSourceTest {

    private static final String RULE = "if (!ChannelCancelRules.paidBillCancelledWithBooking(";

    private static String source(String name) throws Exception {
        return new String(Files.readAllBytes(Paths.get("src/main/java/com/divudi/bean/channel/" + name + ".java")), StandardCharsets.UTF_8);
    }

    private static int count(String text, String part) {
        return text.split(java.util.regex.Pattern.quote(part), -1).length - 1;
    }

    @Test
    public void paidItemIsSavedOnTheCancelBillOfThePaidBill() throws Exception {
        for (String name : new String[]{"ChannelBillController", "BookingControllerViewScope", "BookingControllerViewScopeMonth"}) {
            String src = source(name);
            assertEquals(0, count(src, "cancelBillItems(bill.getPaidBill().getSingleBillItem(), cb)"), name);
            assertTrue(count(src, "cancelBillItems(bill.getPaidBill().getSingleBillItem(), cpb)") > 0, name);
        }
    }

    @Test
    public void extraCancelOfThePaidBillIsBehindTheRule() throws Exception {
        for (String name : new String[]{"ChannelBillController", "BookingControllerViewScopeMonth"}) {
            String src = source(name);
            assertEquals(1, count(src, " cancel1(selected.getPaidBillSession()"), name);
            int rule = src.indexOf(RULE);
            int call = src.indexOf(" cancel1(selected.getPaidBillSession()");
            assertTrue(rule > 0 && call > rule && !src.substring(rule, call).contains("}"), name);
        }
        assertFalse(source("BookingControllerViewScope").contains("cancel1("));
    }

    @Test
    public void unpaidDoctorQueriesListBookingBillsOnly() throws Exception {
        for (String name : new String[]{"ChannelReportController", "ChannelReportTemplateController"}) {
            String src = source(name);
            for (String method : new String[]{"public List<Bill> getChannelUnPaidBillListbyClassTypes(", "public List<Staff> getChannelUnPaidStaffbyClassType("}) {
                int start = src.indexOf(method);
                assertTrue(start > 0, name + " " + method);
                String body = src.substring(start, src.indexOf("return ", start));
                assertTrue(body.contains("type(bf.bill)=:class"), name + " " + method);
                assertTrue(body.contains("hm.put(\"class\", BilledBill.class);"), name + " " + method);
            }
        }
    }

    /** #27163: ChannelCancelStateService checks and saves the cancel state. */
    @Test
    public void cancelStateIsSavedByTheService() throws Exception {
        for (String name : new String[]{"ChannelBillController", "BookingControllerViewScope", "BookingControllerViewScopeMonth"}) {
            String src = source(name);
            int start = src.indexOf("private boolean cancel(Bill bill,");
            String nextMethod = "BookingControllerViewScope".equals(name) ? "private void giveBackStaffCredit(" : "JsfUtil.addSuccessMessage(\"Cancelled\");";
            String body = src.substring(start, src.indexOf(nextMethod, start));
            assertFalse(body.contains("getBillFacade().edit(bill"), name);
            assertFalse(body.contains("billFacade.edit("), name);
            assertEquals(4, count(src, "if (!cancelUnderLock(selected, "), name);
        }
    }
}
