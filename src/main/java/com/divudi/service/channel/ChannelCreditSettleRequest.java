package com.divudi.service.channel;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.WebUser;
import java.util.ArrayList;
import java.util.List;

/**
 * What {@link ChannelCreditSettleService} needs from the page to settle one booking.
 */
public class ChannelCreditSettleRequest {

    private Long bookingBillId;
    /** The bill session that the page shows. A moved booking has more than one. */
    private Long bookingBillSessionId;
    private Long pagePatientId;
    /** The net total that the cashier saw. */
    private double expectedNetTotal;
    private String billNumber;
    private BillTypeAtomic paidBillTypeAtomic;
    private PaymentMethod settlePaymentMethod;
    private Department department;
    private Institution institution;
    private WebUser user;
    /** Unsaved rows, without a bill. */
    private List<Payment> payments = new ArrayList<>();
    /** True when each payment row keeps its own amount. False when the one row takes the net total. */
    private boolean splitPayment;
    private Long staffId;
    /** New cash paid value of the booking, or null to leave it. */
    private Double bookingCashPaid;
    private boolean markBookingCompletelySettled;

    public Long getBookingBillId() {
        return bookingBillId;
    }

    public void setBookingBillId(Long bookingBillId) {
        this.bookingBillId = bookingBillId;
    }

    public Long getBookingBillSessionId() {
        return bookingBillSessionId;
    }

    public void setBookingBillSessionId(Long bookingBillSessionId) {
        this.bookingBillSessionId = bookingBillSessionId;
    }

    public Long getPagePatientId() {
        return pagePatientId;
    }

    public void setPagePatientId(Long pagePatientId) {
        this.pagePatientId = pagePatientId;
    }

    public double getExpectedNetTotal() {
        return expectedNetTotal;
    }

    public void setExpectedNetTotal(double expectedNetTotal) {
        this.expectedNetTotal = expectedNetTotal;
    }

    public String getBillNumber() {
        return billNumber;
    }

    public void setBillNumber(String billNumber) {
        this.billNumber = billNumber;
    }

    public BillTypeAtomic getPaidBillTypeAtomic() {
        return paidBillTypeAtomic;
    }

    public void setPaidBillTypeAtomic(BillTypeAtomic paidBillTypeAtomic) {
        this.paidBillTypeAtomic = paidBillTypeAtomic;
    }

    public PaymentMethod getSettlePaymentMethod() {
        return settlePaymentMethod;
    }

    public void setSettlePaymentMethod(PaymentMethod settlePaymentMethod) {
        this.settlePaymentMethod = settlePaymentMethod;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public WebUser getUser() {
        return user;
    }

    public void setUser(WebUser user) {
        this.user = user;
    }

    public List<Payment> getPayments() {
        return payments;
    }

    public void setPayments(List<Payment> payments) {
        this.payments = payments;
    }

    public boolean isSplitPayment() {
        return splitPayment;
    }

    public void setSplitPayment(boolean splitPayment) {
        this.splitPayment = splitPayment;
    }

    public Long getStaffId() {
        return staffId;
    }

    public void setStaffId(Long staffId) {
        this.staffId = staffId;
    }

    public Double getBookingCashPaid() {
        return bookingCashPaid;
    }

    public void setBookingCashPaid(Double bookingCashPaid) {
        this.bookingCashPaid = bookingCashPaid;
    }

    public boolean isMarkBookingCompletelySettled() {
        return markBookingCompletelySettled;
    }

    public void setMarkBookingCompletelySettled(boolean markBookingCompletelySettled) {
        this.markBookingCompletelySettled = markBookingCompletelySettled;
    }
}
