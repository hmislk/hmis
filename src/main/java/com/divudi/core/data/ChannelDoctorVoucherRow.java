package com.divudi.core.data;

import com.divudi.core.entity.BillItem;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * One booked appointment (one patient) on a channel doctor payment voucher.
 * A session can have more than one Staff fee for the same doctor, so one
 * booking can have more than one payment bill item. They are shown as one
 * row, with the amounts added together.
 */
public class ChannelDoctorVoucherRow implements Serializable {

    private static final long serialVersionUID = 1L;

    private final List<BillItem> paymentBillItems = new ArrayList<>();
    private BigDecimal amount = BigDecimal.ZERO;

    public ChannelDoctorVoucherRow() {
    }

    public void addPaymentBillItem(BillItem paymentBillItem) {
        if (paymentBillItem == null) {
            return;
        }
        paymentBillItems.add(paymentBillItem);
        amount = amount.add(BigDecimal.valueOf(paymentBillItem.getNetValue()));
    }

    /**
     * The first payment bill item of the booking. Used for the booking data
     * (session date, channel number, bill number, patient).
     */
    public BillItem getBillItem() {
        return paymentBillItems.isEmpty() ? null : paymentBillItems.get(0);
    }

    public List<BillItem> getPaymentBillItems() {
        return paymentBillItems;
    }

    /**
     * Amount of the row, rounded to two decimals (half up) for display.
     */
    public double getAmount() {
        return amount.setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    /**
     * Exact (not rounded) amount of the row.
     */
    public BigDecimal getExactAmount() {
        return amount;
    }
}
