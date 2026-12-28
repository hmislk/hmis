package com.divudi.service.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.Payment;
import java.util.Date;
import java.util.List;

/**
 * The records that a settle of the By Date or By Month page saved. The page copies the values onto
 * its own objects after the commit.
 */
public class ChannelPageSettleResult {

    private final Bill booking;
    private final List<BillFee> bookingFees;
    private final List<BillItem> bookingItems;
    private final Bill paidBill;
    private final BillItem paidItem;
    private final BillSession paidSession;
    private final List<Payment> payments;
    private final Double patientRunningBalance;

    ChannelPageSettleResult(Bill booking, List<BillFee> bookingFees, List<BillItem> bookingItems, Bill paidBill,
            BillItem paidItem, BillSession paidSession, List<Payment> payments, Double patientRunningBalance) {
        this.booking = booking;
        this.bookingFees = bookingFees;
        this.bookingItems = bookingItems;
        this.paidBill = paidBill;
        this.paidItem = paidItem;
        this.paidSession = paidSession;
        this.payments = payments;
        this.patientRunningBalance = patientRunningBalance;
    }

    public double getBookingHospitalFee() {
        return booking.getHospitalFee();
    }

    public double getBookingStaffFee() {
        return booking.getStaffFee();
    }

    public Date getPrintedAt() {
        return booking.getPrintedAt();
    }

    /** The saved fees of the booking, with their values after the discount. */
    public List<BillFee> getBookingFees() {
        return bookingFees;
    }

    /** The saved items of the booking that the settle changed. */
    public List<BillItem> getBookingItems() {
        return bookingItems;
    }

    public Bill getPaidBill() {
        return paidBill;
    }

    public BillItem getPaidItem() {
        return paidItem;
    }

    public BillSession getPaidSession() {
        return paidSession;
    }

    public List<Payment> getPayments() {
        return payments;
    }

    /** The new running balance of the patient, or null when the settle did not change it. */
    public Double getPatientRunningBalance() {
        return patientRunningBalance;
    }
}
