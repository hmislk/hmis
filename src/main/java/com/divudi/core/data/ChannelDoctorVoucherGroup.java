package com.divudi.core.data;

import com.divudi.core.entity.BillItem;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * One service block (for example Consultation or Scanning) of a channel
 * doctor payment bill. The summary voucher prints one row for each group;
 * the detailed voucher prints the group's bill items, one row for each
 * patient, with the group subtotal.
 */
public class ChannelDoctorVoucherGroup implements Serializable {

    private static final long serialVersionUID = 1L;

    private String serviceName;
    private List<BillItem> billItems = new ArrayList<>();
    private double subtotal;

    public ChannelDoctorVoucherGroup() {
    }

    public ChannelDoctorVoucherGroup(String serviceName) {
        this.serviceName = serviceName;
    }

    public void addBillItem(BillItem billItem) {
        if (billItem == null) {
            return;
        }
        billItems.add(billItem);
        subtotal += billItem.getNetValue();
    }

    public int getPatientCount() {
        return billItems.size();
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

    public List<BillItem> getBillItems() {
        return billItems;
    }

    public void setBillItems(List<BillItem> billItems) {
        this.billItems = billItems;
    }

    public double getSubtotal() {
        return subtotal;
    }

    public void setSubtotal(double subtotal) {
        this.subtotal = subtotal;
    }
}
