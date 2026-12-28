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
 * What {@link ChannelPageSettleService} needs from the By Date or By Month page to settle one
 * booking. The amounts are the values that the page shows. No page entity of the booking is passed.
 */
public class ChannelPageSettleRequest {

    public static final String NO_PAYMENT_MESSAGE = "Please enter the payment details.";

    /** The values of one fee of the booking, as the page shows them. */
    public static class ShownFee {

        private final Long feeId;
        private final double grossValue;
        private final double discount;
        private final double value;

        public ShownFee(Long feeId, double grossValue, double discount, double value) {
            this.feeId = feeId;
            this.grossValue = grossValue;
            this.discount = discount;
            this.value = value;
        }

        public Long getFeeId() {
            return feeId;
        }

        public double getGrossValue() {
            return grossValue;
        }

        public double getDiscount() {
            return discount;
        }

        public double getValue() {
            return value;
        }
    }

    private Long bookingBillId;
    /** The bill session that the page shows. A moved booking has more than one. */
    private Long bookingBillSessionId;
    private Long pagePatientId;

    private double total;
    private double discount;
    private double netTotal;
    private List<ShownFee> fees = new ArrayList<>();
    private double itemGrossValue;
    private double itemDiscount;
    private double itemNetValue;
    /** Percent of the payment scheme discount, or null when there is none. */
    private Double discountPercent;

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
    /** The staff member selected for a Staff or Staff Welfare settle. */
    private Long staffId;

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

    public double getTotal() {
        return total;
    }

    public void setTotal(double total) {
        this.total = total;
    }

    public double getDiscount() {
        return discount;
    }

    public void setDiscount(double discount) {
        this.discount = discount;
    }

    public double getNetTotal() {
        return netTotal;
    }

    public void setNetTotal(double netTotal) {
        this.netTotal = netTotal;
    }

    public List<ShownFee> getFees() {
        return fees;
    }

    public void setFees(List<ShownFee> fees) {
        this.fees = fees;
    }

    public double getItemGrossValue() {
        return itemGrossValue;
    }

    public void setItemGrossValue(double itemGrossValue) {
        this.itemGrossValue = itemGrossValue;
    }

    public double getItemDiscount() {
        return itemDiscount;
    }

    public void setItemDiscount(double itemDiscount) {
        this.itemDiscount = itemDiscount;
    }

    public double getItemNetValue() {
        return itemNetValue;
    }

    public void setItemNetValue(double itemNetValue) {
        this.itemNetValue = itemNetValue;
    }

    public Double getDiscountPercent() {
        return discountPercent;
    }

    public void setDiscountPercent(Double discountPercent) {
        this.discountPercent = discountPercent;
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

    /** True when the request has no payment row. A settle needs one. */
    public boolean isPaymentMissing() {
        return payments == null || payments.isEmpty();
    }

    public Long getStaffId() {
        return staffId;
    }

    public void setStaffId(Long staffId) {
        this.staffId = staffId;
    }
}
