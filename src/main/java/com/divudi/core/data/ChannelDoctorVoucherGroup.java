package com.divudi.core.data;

import com.divudi.core.entity.BillItem;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One service block (for example Consultation or Scanning) of a channel
 * doctor payment bill. The summary voucher prints one row for each group;
 * the detailed voucher prints the group's rows, one row for each booked
 * appointment (patient), with the group subtotal.
 */
public class ChannelDoctorVoucherGroup implements Serializable {

    private static final long serialVersionUID = 1L;

    private String serviceName;
    private final Map<Object, ChannelDoctorVoucherRow> rowsByBooking = new LinkedHashMap<>();
    private BigDecimal subtotal = BigDecimal.ZERO;

    public ChannelDoctorVoucherGroup() {
    }

    public ChannelDoctorVoucherGroup(String serviceName) {
        this.serviceName = serviceName;
    }

    /**
     * Adds a payment bill item. Items of the same booked item (the same
     * appointment) go into one row.
     */
    public void addBillItem(BillItem billItem) {
        if (billItem == null) {
            return;
        }
        Object key;
        if (billItem.getReferanceBillItem() != null && billItem.getReferanceBillItem().getId() != null) {
            key = "booked:" + billItem.getReferanceBillItem().getId();
        } else if (billItem.getId() != null) {
            key = "payment:" + billItem.getId();
        } else {
            key = billItem;
        }
        ChannelDoctorVoucherRow row = rowsByBooking.get(key);
        if (row == null) {
            row = new ChannelDoctorVoucherRow();
            rowsByBooking.put(key, row);
        }
        row.addPaymentBillItem(billItem);
        subtotal = subtotal.add(BigDecimal.valueOf(billItem.getNetValue()));
    }

    public List<ChannelDoctorVoucherRow> getRows() {
        return new ArrayList<>(rowsByBooking.values());
    }

    /**
     * Number of booked appointments (patients), not of paid fees.
     */
    public int getPatientCount() {
        return rowsByBooking.size();
    }

    /**
     * Group heading for the detailed voucher, for example
     * "Consultation (48 patients)".
     */
    public String getHeading() {
        int n = getPatientCount();
        return serviceName + " (" + n + (n == 1 ? " patient)" : " patients)");
    }

    public String getServiceName() {
        return serviceName;
    }

    public void setServiceName(String serviceName) {
        this.serviceName = serviceName;
    }

    /**
     * Sub total of the group, rounded to two decimals (half up) for display.
     */
    public double getSubtotal() {
        return subtotal.setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    /**
     * Exact (not rounded) sub total. Add these to get the Net Total, then
     * round once.
     */
    public BigDecimal getExactSubtotal() {
        return subtotal;
    }
}
