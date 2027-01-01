package com.divudi.bean.channel;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Source checks for the comment of a channel refund (#26920) and a
 * channel cancel (#26921). The Refund tab fills commentR; the Cancel tab fills
 * comment.
 */
public class ChannelCancelRefundCommentSourceTest {

    private static String source(String path) throws Exception {
        return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    }

    private static int count(String text, String part) {
        return text.split(java.util.regex.Pattern.quote(part), -1).length - 1;
    }

    @Test
    public void refundBillsSaveTheRefundComment() throws Exception {
        for (String name : new String[]{"ChannelBillController", "BookingControllerViewScope", "BookingControllerViewScopeMonth"}) {
            String src = source("src/main/java/com/divudi/bean/channel/" + name + ".java");
            assertEquals(4, count(src, "rb.setComments(commentR);"), name);
            assertEquals(0, count(src, "rb.setComments(comment);"), name);
        }
    }

    @Test
    public void custom5BillShowsTheCommentOnlyWhenThereIsOne() throws Exception {
        String src = source("src/main/webapp/resources/ezcomp/channelFiveFiveCustom5.xhtml");
        assertEquals(1, count(src, "rendered=\"#{not empty c5RefBill.discountCommentText}\""));
        assertEquals(1, count(src, "value=\"#{c5RefBill.discountCommentText}\""));
    }

    @Test
    public void cancelBillsSaveTheCancelComment() throws Exception {
        for (String name : new String[]{"ChannelBillController", "BookingControllerViewScope", "BookingControllerViewScopeMonth"}) {
            String src = source("src/main/java/com/divudi/bean/channel/" + name + ".java");
            assertTrue(count(src, "cb.setComments(comment);") > 0, name);
            assertEquals(0, count(src, "cb.setComments(commentR);"), name);
        }
    }

    @Test
    public void custom5BillShowsTheCancelCommentOnlyWhenThereIsOne() throws Exception {
        String src = source("src/main/webapp/resources/ezcomp/channelFiveFiveCustom5.xhtml");
        assertEquals(1, count(src, "rendered=\"#{cc.attrs.bill.cancelled eq true and not empty cc.attrs.bill.cancelledBill.discountCommentText}\""));
        assertEquals(1, count(src, "value=\"#{cc.attrs.bill.cancelledBill.discountCommentText}\""));
    }

    /** The raw comments field can hold an internal "[Bill Data Correction]" note. */
    @Test
    public void billAndBookingDetailsNeverShowTheRawCommentsField() throws Exception {
        for (String page : new String[]{"channel/manage_booking", "channel/manage_booking_by_date",
            "channel/manage_booking_by_month", "resources/ezcomp/channelFiveFiveCustom5"}) {
            String src = source("src/main/webapp/" + page + ".xhtml");
            for (String bill : new String[]{"cancelledBill", "refundedBill", "c5RefBill"}) {
                assertEquals(0, count(src, bill + ".comments"), page + " " + bill);
            }
        }
    }

    @Test
    public void separatelySettledBookingShowsTheComment() throws Exception {
        String src = source("src/main/webapp/channel/manage_booking.xhtml");
        int panel = src.indexOf("<p:panel header=\"Booking\" rendered=\"#{(bookingController.selectedBillSession.bill.paidBill ne");
        assertTrue(panel > 0);
        String booking = src.substring(panel, src.indexOf("</p:panel>", panel));
        assertEquals(1, count(booking, "value=\"Cancel/Refund Comment\""));
    }
}
