package com.divudi.service.opd;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import java.util.List;

/**
 * Queues the recalculated fees, items and individual pre-bills of an OPD cashier settle (#26481).
 * The cashier's recalculation (scheme discount, price basis, withheld discount) changes the fees in
 * memory. This puts the fees, the bill items and the individual pre-bills on the request, with item
 * and bill values taken from the fees, so the writer saves them in its transaction and the individual
 * settled bills copy the same values as the batch bill.
 */
public final class OpdPreSettleRecalculation {

    private OpdPreSettleRecalculation() {
    }

    public static void queue(List<Bill> preBills, OpdPreSettleRequest request) {
        if (preBills == null) {
            return;
        }
        for (Bill b : preBills) {
            double billGross = 0.0;
            double billDiscount = 0.0;
            double billNet = 0.0;
            boolean anyFee = false;
            if (b.getBillFees() != null) {
                for (BillFee bff : b.getBillFees()) {
                    if (bff.isRetired()) {
                        continue;
                    }
                    request.getFeesToSave().add(bff);
                    anyFee = true;
                }
            }
            if (b.getBillItems() != null) {
                for (BillItem bi : b.getBillItems()) {
                    if (bi.isRetired()) {
                        continue;
                    }
                    double gross = 0.0;
                    double discount = 0.0;
                    double net = 0.0;
                    boolean matched = false;
                    if (b.getBillFees() != null) {
                        for (BillFee bff : b.getBillFees()) {
                            if (!bff.isRetired() && bff.getBillItem() != null && bi.equals(bff.getBillItem())) {
                                gross += bff.getFeeGrossValue();
                                discount += bff.getFeeDiscount();
                                net += bff.getFeeValue();
                                matched = true;
                            }
                        }
                    }
                    if (matched) {
                        bi.setGrossValue(gross);
                        bi.setDiscount(discount);
                        bi.setNetValue(net);
                        billGross += gross;
                        billDiscount += discount;
                        billNet += net;
                    } else {
                        // No fee for this item: keep its stored values and count them in the bill.
                        billGross += bi.getGrossValue();
                        billDiscount += bi.getDiscount();
                        billNet += bi.getNetValue();
                    }
                    request.getItemsToSave().add(bi);
                }
            }
            if (anyFee) {
                b.setTotal(billGross);
                b.setDiscount(billDiscount);
                b.setNetTotal(billNet);
            }
            request.getBillsToSave().add(b);
        }
    }
}
