package com.divudi.ws.channel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

import com.divudi.core.data.OnlineBookingStatus;

// eChannelling cancel call: request checks, status text, response code, patient count.
class ChannelApiCancelTest {

    private static Map<String, Object> body(Object refNo, Object payment) {
        Map<String, Object> m = new HashMap<>();
        if (refNo != null) {
            m.put("refNo", refNo);
        }
        if (payment != null) {
            m.put("payment", payment);
        }
        return m;
    }

    @Test
    void goodRequestHasNoError() {
        Map<String, Object> pay = new HashMap<>();
        pay.put("paymentChannel", "E001");
        assertNull(ChannelApi.cancelRequestError(body("REF-1", pay)));
    }

    @Test
    void missingRefNoIsRefused() {
        Map<String, Object> pay = new HashMap<>();
        assertEquals("Invalid Ref No", ChannelApi.cancelRequestError(body(null, pay)));
        assertEquals("Invalid Ref No", ChannelApi.cancelRequestError(body("", pay)));
        assertEquals("Invalid Ref No", ChannelApi.cancelRequestError(body(12, pay)));
    }

    @Test
    void missingPaymentObjectIsRefused() {
        assertNotNull(ChannelApi.cancelRequestError(body("REF-1", null)));
        assertNotNull(ChannelApi.cancelRequestError(body("REF-1", "E001")));
        assertNotNull(ChannelApi.cancelRequestError(null));
    }

    @Test
    void statusTextFollowsBookingState() {
        assertEquals("Patient-canceled", ChannelApi.cancelResponseStatus(OnlineBookingStatus.PATIENT_CANCELED));
        assertEquals("Doctor-canceled", ChannelApi.cancelResponseStatus(OnlineBookingStatus.DOCTOR_CANCELED));
        assertEquals("Active", ChannelApi.cancelResponseStatus(OnlineBookingStatus.ACTIVE));
    }

    @Test
    void cancelCallUsesFixedCodesAndCount() throws Exception {
        String src = new String(Files.readAllBytes(
                Paths.get("src/main/java/com/divudi/ws/channel/ChannelApi.java")), StandardCharsets.UTF_8);
        int start = src.indexOf("public Response cancelBooking(");
        int end = src.indexOf("\n    @POST", start);
        String body = src.substring(start, end);
        assertTrue(body.contains("Response.Status.UNAUTHORIZED"));
        assertTrue(!body.contains("Response.Status.ACCEPTED).entity(responseError"));
        assertTrue(body.contains("get(\"activePatients\")"));
        assertTrue(!body.contains("\"Patient-canceled\""));
    }

    @Test
    void completeAndHistoryUseActiveBookingCount() throws Exception {
        String src = new String(Files.readAllBytes(
                Paths.get("src/main/java/com/divudi/ws/channel/ChannelApi.java")), StandardCharsets.UTF_8);
        for (String name : new String[]{"completeBooking(", "getBookingDetails("}) {
            int start = src.indexOf("public Response " + name);
            int end = src.indexOf("\n    @POST", start);
            String body = src.substring(start, end < 0 ? src.length() : end);
            assertTrue(body.contains("\"allPatientNo\", channelService.nextAvailableAppoinmentNumberForSession("), name);
            assertTrue(body.contains(".get(\"activePatients\"));"), name);
            assertTrue(!body.contains("get(\"nextNumber\"));"), name);
            assertTrue(!body.contains("get(\"nextNumber\") - 1"), name);
        }
    }
}
