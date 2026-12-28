package com.divudi.service.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.Payment;
import java.util.List;

/**
 * What {@link ChannelCreditSettleService} saved.
 */
public class ChannelCreditSettleResult {

    private final Bill paidBill;
    private final BillItem paidBillItem;
    private final BillSession paidBillSession;
    private final List<Payment> payments;
    private final Double patientRunningBalance;

    public ChannelCreditSettleResult(Bill paidBill, BillItem paidBillItem, BillSession paidBillSession,
            List<Payment> payments, Double patientRunningBalance) {
        this.paidBill = paidBill;
        this.paidBillItem = paidBillItem;
        this.paidBillSession = paidBillSession;
        this.payments = payments;
        this.patientRunningBalance = patientRunningBalance;
    }

    public Bill getPaidBill() {
        return paidBill;
    }

    public BillItem getPaidBillItem() {
        return paidBillItem;
    }

    public BillSession getPaidBillSession() {
        return paidBillSession;
    }

    public List<Payment> getPayments() {
        return payments;
    }

    /** The patient's new running balance, or null when the settle did not change it. */
    public Double getPatientRunningBalance() {
        return patientRunningBalance;
    }
}
