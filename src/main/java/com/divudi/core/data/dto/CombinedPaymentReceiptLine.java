package com.divudi.core.data.dto;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentMethod;
import java.io.Serializable;
import java.util.Date;

/**
 * One line of the combined payment receipt of an admission: a deposit, a
 * payment or a post-final-bill payment (positive), or a refund of one of them
 * (negative). The amount is signed by the bill type's finance direction, not
 * by the stored sign, which is not the same on every bill type.
 */
public class CombinedPaymentReceiptLine implements Serializable {

    private static final long serialVersionUID = 1L;

    private final Long billId;
    private final String billNo;
    private final Date createdAt;
    private final BillTypeAtomic billTypeAtomic;
    private final PaymentMethod paymentMethod;
    private final double signedAmount;

    /**
     * Constructor used by the JPQL constructor query of
     * InwardCombinedPaymentReceiptController. Do not change its signature.
     */
    public CombinedPaymentReceiptLine(Long billId, String deptId, String insId, Date createdAt,
            BillTypeAtomic billTypeAtomic, PaymentMethod paymentMethod, Double netTotal) {
        this.billId = billId;
        this.billNo = deptId != null && !deptId.trim().isEmpty() ? deptId : insId;
        this.createdAt = createdAt;
        this.billTypeAtomic = billTypeAtomic;
        this.paymentMethod = paymentMethod;
        this.signedAmount = CombinedPaymentReceiptCalculator.signedAmount(billTypeAtomic, netTotal);
    }

    public Long getBillId() {
        return billId;
    }

    public String getBillNo() {
        return billNo;
    }

    public Date getCreatedAt() {
        return createdAt;
    }

    public BillTypeAtomic getBillTypeAtomic() {
        return billTypeAtomic;
    }

    public String getTypeLabel() {
        return billTypeAtomic != null ? billTypeAtomic.getLabel() : "";
    }

    /** Short type label for the small 5x5 paper, so that a row stays on one line. */
    public String getShortTypeLabel() {
        if (billTypeAtomic == null) {
            return "";
        }
        switch (billTypeAtomic) {
            case INWARD_DEPOSIT:
                return "Deposit";
            case INWARD_PAYMENT:
                return "Payment";
            case POST_FINAL_BILL_INWARD_PAYMENT:
                return "Final Pay";
            case INWARD_DEPOSIT_REFUND:
                return "Dep Refund";
            case INWARD_PAYMENT_REFUND:
                return "Pay Refund";
            case POST_FINAL_BILL_INWARD_PAYMENT_REFUND:
                return "Final Refund";
            default:
                return billTypeAtomic.getLabel();
        }
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public String getPaymentMethodLabel() {
        return paymentMethod != null ? paymentMethod.getLabel() : "";
    }

    public double getSignedAmount() {
        return signedAmount;
    }
}
