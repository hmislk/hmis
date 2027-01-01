package com.divudi.bean.channel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.OnlineBooking;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.Person;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;

// Staff reschedule of an eChannelling booking: the bill has no patient record.
class ChannelRescheduleRulesTest {

    private static Bill eChannellingPaidBill(String phone, String name, boolean foreign) {
        OnlineBooking ob = new OnlineBooking();
        ob.setPhoneNo(phone);
        ob.setPatientName(name);
        ob.setForeignStatus(foreign);
        Bill pending = new Bill();
        pending.setOnlineBooking(ob);
        Bill paid = new Bill();
        paid.setReferenceBill(pending);
        paid.setPaymentMethod(PaymentMethod.Agent);
        paid.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT);
        return paid;
    }

    private static Bill patientBill(String sms) {
        Person p = new Person();
        p.setMobile(sms);
        Patient pt = new Patient();
        pt.setPerson(p);
        Bill b = new Bill();
        b.setPatient(pt);
        b.setPaymentMethod(PaymentMethod.Cash);
        return b;
    }

    @Test
    void smsNumberOfEChannellingBookingComesFromOnlineBooking() {
        assertEquals("0700000000", ChannelRescheduleRules.smsNumber(eChannellingPaidBill(" 0700000000 ", "Test", false)));
        assertNull(ChannelRescheduleRules.smsNumber(eChannellingPaidBill("  ", "Test", false)));
        assertNull(ChannelRescheduleRules.smsNumber(new Bill()));
        assertNull(ChannelRescheduleRules.smsNumber(null));
    }

    @Test
    void smsNumberOfStaffBookingComesFromPatient() {
        assertEquals("0711111111", ChannelRescheduleRules.smsNumber(patientBill("0711111111")));
    }

    @Test
    void blankPatientNumberIsNull() {
        assertNull(ChannelRescheduleRules.smsNumber(patientBill("")));
        assertNull(ChannelRescheduleRules.smsNumber(patientBill("   ")));
        assertNull(ChannelRescheduleRules.smsNumber(patientBill(null)));
    }

    @Test
    void patientNameIsNullSafe() {
        assertEquals("Test Patient", ChannelRescheduleRules.patientName(eChannellingPaidBill("0700000000", "Test Patient", false)));
        assertEquals("", ChannelRescheduleRules.patientName(new Bill()));
        assertEquals("", ChannelRescheduleRules.patientName(null));
    }

    @Test
    void contactBillOfRescheduledEChannellingBookingIsTheOnlineBill() {
        Bill paid = eChannellingPaidBill("0700000000", "Test", false);
        BillSession oldBs = new BillSession();
        oldBs.setBill(paid);
        Bill rescheduleBill = new Bill();
        BillSession newBs = new BillSession();
        newBs.setBill(rescheduleBill);
        newBs.setRescheduledFromBillSession(oldBs);

        assertSame(paid, ChannelRescheduleRules.contactBill(newBs));
        assertEquals("0700000000", ChannelRescheduleRules.smsNumber(ChannelRescheduleRules.contactBill(newBs)));
        assertSame(paid, ChannelRescheduleRules.contactBill(oldBs));
    }

    @Test
    void contactBillOfStaffBookingIsItsOwnBill() {
        Bill b = patientBill("0711111111");
        BillSession bs = new BillSession();
        bs.setBill(b);
        assertSame(b, ChannelRescheduleRules.contactBill(bs));
        assertNull(ChannelRescheduleRules.contactBill(null));
    }

    @Test
    void feesFollowTheMovedBookingNotThePage() {
        Bill paid = eChannellingPaidBill("0700000000", "Test", true);
        assertEquals(PaymentMethod.Agent, ChannelRescheduleRules.feePaymentMethod(paid, PaymentMethod.Cash));
        assertTrue(ChannelRescheduleRules.foreignFees(paid, false));
        assertFalse(ChannelRescheduleRules.foreignFees(eChannellingPaidBill("0700000000", "Test", false), true));
        // A staff booking has no foreign flag on the bill side: the page value stays.
        assertTrue(ChannelRescheduleRules.foreignFees(patientBill("0711111111"), true));
        assertEquals(PaymentMethod.Card, ChannelRescheduleRules.feePaymentMethod(new Bill(), PaymentMethod.Card));
    }

    @Test
    void agentBookingKeepsAgencyAndReference() {
        Institution agency = new Institution();
        Institution pageAgency = new Institution();
        Bill paid = eChannellingPaidBill("0700000000", "Test", false);
        paid.setCreditCompany(agency);
        paid.setAgentRefNo("REF-1");
        assertSame(agency, ChannelRescheduleRules.agency(paid, pageAgency));
        assertEquals("REF-1", ChannelRescheduleRules.agentRefNo(paid, "PAGE"));
        assertSame(pageAgency, ChannelRescheduleRules.agency(new Bill(), pageAgency));
        assertEquals("PAGE", ChannelRescheduleRules.agentRefNo(new Bill(), "PAGE"));
    }

    @Test
    void byDatesPageShowsRescheduleTabForEChannellingBookings() throws Exception {
        String page = new String(Files.readAllBytes(Paths.get("src/main/webapp/channel/manage_booking_by_date.xhtml")), StandardCharsets.UTF_8);
        assertFalse(page.contains("<p:tab title=\"Reshedule\" rendered="), "Reshedule tab must not be hidden for eChannelling bookings");
    }

    @Test
    void patientEditTabsAreHiddenWhenTheBillHasNoPatient() throws Exception {
        // A form submit (Reshedule, Cancel) would read bill.patient.person and fail for an eChannelling bill.
        for (String f : new String[]{"manage_booking_by_date.xhtml", "manage_booking_by_month.xhtml"}) {
            String page = new String(Files.readAllBytes(Paths.get("src/main/webapp/channel/" + f)), StandardCharsets.UTF_8);
            for (String id : new String[]{"id=\"change\"", "id=\"changeNumber\""}) {
                int i = page.indexOf(id);
                assertTrue(i > 0, f + " " + id);
                String rendered = page.substring(i, page.indexOf(">", i));
                assertTrue(rendered.contains("selectedBillSession.bill.patient ne null"), f + " " + id + " must be hidden when the bill has no patient");
            }
        }
    }

    @Test
    void oldSessionOfARescheduledBookingIsRescheduledAway() {
        BillSession oldBs = new BillSession();
        BillSession newBs = new BillSession();
        oldBs.setRecheduledSession(true);
        oldBs.setRescheduledToBillSession(newBs);
        newBs.setRescheduledFromBillSession(oldBs);
        assertTrue(ChannelRescheduleRules.isRescheduledAway(oldBs));
        assertFalse(ChannelRescheduleRules.isRescheduledAway(newBs));
        assertFalse(ChannelRescheduleRules.isRescheduledAway(new BillSession()));
        assertFalse(ChannelRescheduleRules.isRescheduledAway(null));
        // Either marker is enough.
        BillSession onlyLink = new BillSession();
        onlyLink.setRescheduledToBillSession(newBs);
        assertTrue(ChannelRescheduleRules.isRescheduledAway(onlyLink));
    }

    @Test
    void everyStaffCancelAndRefundRefusesTheOldSession() throws Exception {
        String[] methods = {"channelBookingCancel", "cancelAgentPaidBill", "cancelCashFlowBill", "cancelBookingBill",
            "cancelCreditPaidBill", "channelBookingRefund", "refundCashFlowBill", "refundAgentBill", "refundCreditPaidBill"};
        for (String f : new String[]{"BookingControllerViewScope.java", "BookingControllerViewScopeMonth.java"}) {
            String src = new String(Files.readAllBytes(Paths.get("src/main/java/com/divudi/bean/channel/" + f)), StandardCharsets.UTF_8);
            for (String m : methods) {
                int i = src.indexOf("public void " + m + "() {");
                assertTrue(i > 0, f + " " + m);
                String head = src.substring(i, Math.min(src.length(), i + 300));
                assertTrue(head.contains("refuseRescheduledAwaySession()"), f + " " + m + " must refuse the old session of a rescheduled booking");
            }
        }
    }

    @Test
    void onlineBookingOfARescheduleBillComesFromTheOrigin() {
        Bill paid = eChannellingPaidBill("0700000000", "Test", false);
        BillSession oldBs = new BillSession();
        oldBs.setBill(paid);
        BillSession newBs = new BillSession();
        newBs.setBill(new Bill());
        newBs.setRescheduledFromBillSession(oldBs);
        assertSame(paid.getReferenceBill().getOnlineBooking(), ChannelRescheduleRules.onlineBookingOf(newBs));
        assertSame(paid.getReferenceBill().getOnlineBooking(), ChannelRescheduleRules.onlineBookingOf(oldBs));
        BillSession staff = new BillSession();
        staff.setBill(patientBill("0711111111"));
        assertNull(ChannelRescheduleRules.onlineBookingOf(staff));
        assertNull(ChannelRescheduleRules.onlineBookingOf((BillSession) null));
    }

    @Test
    void discountSchemeOfAReschedule() {
        PaymentScheme page = new PaymentScheme();
        PaymentScheme stored = new PaymentScheme();
        BillSession staff = new BillSession();
        staff.setBill(patientBill("0711111111"));
        // No scheme stored on a staff booking: the page value stays (as before).
        assertSame(page, ChannelRescheduleRules.feePaymentScheme(staff, page));
        staff.getBill().setPaymentScheme(stored);
        assertSame(stored, ChannelRescheduleRules.feePaymentScheme(staff, page));
        // An eChannelling booking had no discount: none at reschedule.
        BillSession online = new BillSession();
        online.setBill(eChannellingPaidBill("0700000000", "Test", false));
        assertNull(ChannelRescheduleRules.feePaymentScheme(online, page));
    }

    @Test
    void staffMadeAgentBookingRescheduleKeepsAgentValues() throws Exception {
        // A non-eChannelling agent booking: agent bill with a patient, no online booking.
        Institution agency = new Institution();
        Bill agentBill = patientBill("0711111111");
        agentBill.setPaymentMethod(PaymentMethod.Agent);
        agentBill.setCreditCompany(agency);
        agentBill.setAgentRefNo("AG-7");
        assertEquals(PaymentMethod.Agent, ChannelRescheduleRules.feePaymentMethod(agentBill, PaymentMethod.Cash));
        assertSame(agency, ChannelRescheduleRules.agency(agentBill, new Institution()));
        assertEquals("AG-7", ChannelRescheduleRules.agentRefNo(agentBill, null));
        assertFalse(ChannelRescheduleRules.foreignFees(agentBill, false));
        BillSession bs = new BillSession();
        bs.setBill(agentBill);
        assertSame(agentBill, ChannelRescheduleRules.contactBill(bs));
        // Both pages make a paid agent reschedule bill for every agent booking.
        for (String f : new String[]{"BookingControllerViewScope.java", "BookingControllerViewScopeMonth.java"}) {
            String src = new String(Files.readAllBytes(Paths.get("src/main/java/com/divudi/bean/channel/" + f)), StandardCharsets.UTF_8);
            int i = src.indexOf("private Bill createBillForChannelReshedule(");
            int a = src.indexOf("case Agent:", i);
            int b = src.indexOf("break;", a);
            String agentCase = src.substring(a, b);
            assertTrue(agentCase.contains("BillType.ChannelAgent"), f);
            assertTrue(agentCase.contains("CHANNEL_RESHEDULE_WITH_PAYMENT"), f);
        }
    }

    @Test
    void rescheduleRefusesABookingChangedSinceTheTabLoaded() {
        BillSession loaded = new BillSession();
        Bill freshBill = new Bill();
        BillSession freshSession = new BillSession();
        assertFalse(ChannelRescheduleRules.changedSinceLoaded(loaded, freshBill, freshSession));
        freshBill.setCancelled(true);
        assertTrue(ChannelRescheduleRules.changedSinceLoaded(loaded, freshBill, freshSession));
        freshBill.setCancelled(false);
        freshSession.setRecheduledSession(true);
        assertTrue(ChannelRescheduleRules.changedSinceLoaded(loaded, freshBill, freshSession));
        assertTrue(ChannelRescheduleRules.changedSinceLoaded(loaded, null, new BillSession()));
    }

    @Test
    void refundOfARescheduleBillFindsTheOnlineBookingName() {
        Bill paid = eChannellingPaidBill("0700000000", "Test Name", false);
        BillSession oldBs = new BillSession();
        oldBs.setBill(paid);
        paid.setSingleBillSession(oldBs);
        Bill rescheduleBill = new Bill();
        BillSession newBs = new BillSession();
        newBs.setBill(rescheduleBill);
        newBs.setRescheduledFromBillSession(oldBs);
        rescheduleBill.setSingleBillSession(newBs);
        assertEquals("Test Name", BillSession.onlineBookingOfBill(rescheduleBill).getPatientName());
        assertEquals("Test Name", BillSession.onlineBookingOfBill(paid).getPatientName());
        assertNull(BillSession.onlineBookingOfBill(patientBill("0711111111")));
        assertNull(BillSession.onlineBookingOfBill(null));
    }

    /** After a restart the item link can give the old session; the bill has the present one (#27095). */
    @Test
    void afterAMoveTheItemGivesThePresentSessionOfTheBill() {
        Bill bill = new Bill();
        com.divudi.core.entity.BillItem sessionItem = new com.divudi.core.entity.BillItem();
        sessionItem.setBill(bill);
        com.divudi.core.entity.BillItem otherItem = new com.divudi.core.entity.BillItem();
        otherItem.setBill(bill);
        BillSession oldBs = new BillSession();
        oldBs.setSerialNo(12);
        oldBs.setBillItem(sessionItem);
        BillSession newBs = new BillSession();
        newBs.setSerialNo(1);
        newBs.setBillItem(sessionItem);
        sessionItem.setBillSession(oldBs);
        bill.setSingleBillSession(oldBs);
        assertEquals(12, sessionItem.getBillSession().getSerialNo());

        ChannelRescheduleRules.linkMovedSession(bill, newBs);

        assertEquals(1, bill.getSingleBillSession().getSerialNo());
        assertEquals(1, sessionItem.getBillSession().getSerialNo());
        assertNull(otherItem.getBillSession());
        ChannelRescheduleRules.linkMovedSession(null, newBs);
        ChannelRescheduleRules.linkMovedSession(bill, null);
        assertEquals(1, bill.getSingleBillSession().getSerialNo());
    }

    @Test
    void anItemKeepsItsOwnSessionWhenTheBillSessionIsOfAnotherItem() {
        Bill bill = new Bill();
        com.divudi.core.entity.BillItem item = new com.divudi.core.entity.BillItem();
        item.setBill(bill);
        BillSession own = new BillSession();
        item.setBillSession(own);
        org.junit.jupiter.api.Assertions.assertSame(own, item.getBillSession());
        BillSession ofAnotherItem = new BillSession();
        ofAnotherItem.setBillItem(new com.divudi.core.entity.BillItem());
        bill.setSingleBillSession(ofAnotherItem);
        org.junit.jupiter.api.Assertions.assertSame(own, item.getBillSession());
    }

    /** The receipts read the start time, the room and the doctor from the service session (#27095). */
    @Test
    void aMovedBookingBelongsToTheServiceSessionOfTheNewSession() {
        com.divudi.core.entity.ServiceSession oldService = new com.divudi.core.entity.ServiceSession();
        com.divudi.core.entity.ServiceSession newService = new com.divudi.core.entity.ServiceSession();
        com.divudi.core.entity.channel.SessionInstance target = new com.divudi.core.entity.channel.SessionInstance();
        BillSession oldBs = new BillSession();
        oldBs.setServiceSession(oldService);
        BillSession moved = new BillSession();
        moved.copy(oldBs);
        assertSame(oldService, moved.getServiceSession());

        ChannelRescheduleRules.useServiceSessionOf(moved, target);
        assertSame(oldService, moved.getServiceSession());

        target.setOriginatingSession(newService);
        ChannelRescheduleRules.useServiceSessionOf(moved, target);
        assertSame(newService, moved.getServiceSession());
        assertSame(oldService, oldBs.getServiceSession());
        ChannelRescheduleRules.useServiceSessionOf(null, target);
        ChannelRescheduleRules.useServiceSessionOf(moved, null);
        assertSame(newService, moved.getServiceSession());
    }
}
