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
}
