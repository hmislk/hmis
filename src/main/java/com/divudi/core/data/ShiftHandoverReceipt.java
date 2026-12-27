package com.divudi.core.data;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.cashTransaction.DenominationTransaction;
import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Figures printed on the cashier shift end handover receipt (#26827).
 *
 * The system cash balance depends on which payments were still with the cashier
 * when the cash was counted, so it cannot be worked out again later. The figures
 * are therefore kept as JSON in {@code Bill.paymentBreakdown} of the "Record
 * Shift End Cash" bill, so that a reprint shows the same values.
 *
 * Print-only. Nothing here creates a payment, a shortage or excess bill, or
 * changes a drawer balance.
 */
public class ShiftHandoverReceipt implements Serializable {

    private static final long serialVersionUID = 1L;

    private static final String TYPE = "SHIFT_HANDOVER_RECEIPT";
    private static final double TOLERANCE = 0.005;

    private String type = TYPE;
    private String drawerName;

    // Cash that makes up the system cash balance. Money going out is held as a positive figure.
    private double broughtForward;
    private double receivedFromOthers;
    private double cashReceipts;
    private double floatTransfers;
    private double doctorPayments;
    private double doctorPaymentReturns;
    private double refunds;
    private double otherPayments;
    private double systemCashBalance;

    private double cardReceipts;
    private Double actualCash;
    private Double cashCarriedForward;
    private List<MethodLine> otherMethods = new ArrayList<>();

    /**
     * Splits the cash in a shift handover bundle into the lines of the receipt.
     * The system cash balance is the bundle's expected cash figure, the same one
     * the shift end screen shows.
     */
    public static ShiftHandoverReceipt fromBundle(ReportTemplateRowBundle bundle, Bill startBill) {
        ShiftHandoverReceipt receipt = new ShiftHandoverReceipt();
        if (bundle == null) {
            return receipt;
        }
        receipt.systemCashBalance = bundle.getCashHandoverValue();
        receipt.cardReceipts = bundle.getCardHandoverValue();
        if (bundle.getBundles() == null) {
            return receipt;
        }
        for (ReportTemplateRowBundle child : bundle.getBundles()) {
            if (child.isFloatRow()) {
                receipt.floatTransfers += child.getCashHandoverValue();
                continue;
            }
            for (ReportTemplateRow row : child.getReportTemplateRows()) {
                if (row != null && row.getPayment() != null
                        && row.getPayment().getPaymentMethod() == PaymentMethod.Cash) {
                    receipt.addCashPayment(row.getPayment(), startBill);
                }
            }
        }
        return receipt;
    }

    private void addCashPayment(Payment payment, Bill startBill) {
        double value = payment.getPaidValue();
        Bill bill = payment.getBill();
        BillTypeAtomic billType = bill == null ? null : bill.getBillTypeAtomic();

        if (isBroughtForward(payment, startBill)) {
            broughtForward += value;
            return;
        }
        if (isCollectedByAnotherUser(payment, startBill)) {
            receivedFromOthers += value;
            return;
        }
        if (billType != null) {
            if (billType.name().contains("PROFESSIONAL_PAYMENT")) {
                // A return or cancellation of a doctor payment brings cash back
                if (value > 0) {
                    doctorPaymentReturns += value;
                } else {
                    doctorPayments -= value;
                }
                return;
            }
            if (isFloatOrBankMovement(billType.getBillFinanceType())) {
                floatTransfers += value;
                return;
            }
            if (billType.getBillCategory() == BillCategory.REFUND
                    || billType.getBillCategory() == BillCategory.CANCELLATION) {
                refunds -= value;
                return;
            }
        }
        if (value >= 0) {
            cashReceipts += value;
        } else {
            otherPayments -= value;
        }
    }

    private static boolean isFloatOrBankMovement(BillFinanceType financeType) {
        return financeType != null
                && (financeType.name().startsWith("FLOAT_") || financeType.name().startsWith("BANK_"));
    }

    /**
     * The shift starting balance, and cash from before this shift started.
     */
    private static boolean isBroughtForward(Payment payment, Bill startBill) {
        Bill bill = payment.getBill();
        if (bill == null) {
            return false;
        }
        if (bill.getBillTypeAtomic() == BillTypeAtomic.FUND_SHIFT_START_BILL) {
            return true;
        }
        return startBill != null && bill.getCreatedAt() != null && startBill.getCreatedAt() != null
                && bill.getCreatedAt().before(startBill.getCreatedAt());
    }

    /**
     * Cash another user collected during this shift and handed over to this
     * cashier.
     */
    private static boolean isCollectedByAnotherUser(Payment payment, Bill startBill) {
        WebUser shiftOwner = startBill == null ? null : startBill.getCreater();
        return shiftOwner != null && payment.getCreater() != null && !shiftOwner.equals(payment.getCreater());
    }

    /**
     * Total of the cash the cashier typed, from the single cash field or the
     * denomination rows. Rows of other payment methods are ignored.
     *
     * @return null when nothing has been typed yet
     */
    public static Double sumEnteredCash(List<DenominationTransaction> transactions) {
        if (transactions == null) {
            return null;
        }
        Double sum = null;
        for (DenominationTransaction dt : transactions) {
            if (dt == null || dt.getDenominationValue() == null) {
                continue;
            }
            if (dt.getDenomination() == null && dt.getPaymentMethod() != null
                    && dt.getPaymentMethod() != PaymentMethod.Cash) {
                continue;
            }
            sum = (sum == null ? 0.0 : sum) + dt.getDenominationValue();
        }
        return sum;
    }

    public void setOtherMethodsFrom(List<DenominationTransaction> transactions) {
        otherMethods = new ArrayList<>();
        if (transactions == null) {
            return;
        }
        for (DenominationTransaction dt : transactions) {
            if (dt == null || dt.getPaymentMethod() == null) {
                continue;
            }
            otherMethods.add(new MethodLine(dt.getPaymentMethod().getLabel(),
                    dt.getExpectedValue() == null ? 0.0 : dt.getExpectedValue(),
                    dt.getDenominationValue() == null ? 0.0 : dt.getDenominationValue()));
        }
    }

    public String toJson() {
        return new Gson().toJson(this);
    }

    /**
     * @return null when the text is not a saved handover receipt, for example on
     * bills recorded before this receipt existed
     */
    public static ShiftHandoverReceipt fromJson(String json) {
        if (json == null || !json.contains(TYPE)) {
            return null;
        }
        try {
            return new Gson().fromJson(json, ShiftHandoverReceipt.class);
        } catch (JsonSyntaxException e) {
            return null;
        }
    }

    public double getTotalCashReceived() {
        return broughtForward + receivedFromOthers + cashReceipts + floatTransfers + doctorPaymentReturns;
    }

    public double getTotalCashPayments() {
        return doctorPayments + refunds + otherPayments;
    }

    /**
     * Actual cash minus system cash balance. Negative when cash is short.
     */
    public double getDifference() {
        return (actualCash == null ? 0.0 : actualCash) - systemCashBalance;
    }

    public double getDifferenceAmount() {
        return Math.abs(getDifference());
    }

    public String getDifferenceStatus() {
        if (actualCash == null) {
            return "Not Entered";
        }
        if (getDifference() < -TOLERANCE) {
            return "Short";
        }
        if (getDifference() > TOLERANCE) {
            return "Excess";
        }
        return "Balanced";
    }

    /**
     * True when the cash to be left for the next cashier is more than the cash
     * in hand.
     */
    public boolean isCarriedForwardMoreThanCashInHand() {
        return cashCarriedForward != null
                && cashCarriedForward - (actualCash == null ? 0.0 : actualCash) > TOLERANCE;
    }

    public double getNetCashInHand() {
        return (actualCash == null ? 0.0 : actualCash)
                - (cashCarriedForward == null ? 0.0 : cashCarriedForward);
    }

    public String getDrawerName() {
        return drawerName;
    }

    public void setDrawerName(String drawerName) {
        this.drawerName = drawerName;
    }

    public double getBroughtForward() {
        return broughtForward;
    }

    public double getReceivedFromOthers() {
        return receivedFromOthers;
    }

    public double getCashReceipts() {
        return cashReceipts;
    }

    public double getFloatTransfers() {
        return floatTransfers;
    }

    public double getDoctorPayments() {
        return doctorPayments;
    }

    public double getDoctorPaymentReturns() {
        return doctorPaymentReturns;
    }

    public double getRefunds() {
        return refunds;
    }

    public double getOtherPayments() {
        return otherPayments;
    }

    public double getSystemCashBalance() {
        return systemCashBalance;
    }

    public double getCardReceipts() {
        return cardReceipts;
    }

    public Double getActualCash() {
        return actualCash;
    }

    public void setActualCash(Double actualCash) {
        this.actualCash = actualCash;
    }

    public Double getCashCarriedForward() {
        return cashCarriedForward;
    }

    public void setCashCarriedForward(Double cashCarriedForward) {
        this.cashCarriedForward = cashCarriedForward;
    }

    public List<MethodLine> getOtherMethods() {
        return otherMethods;
    }

    /**
     * System and declared totals of one payment method other than cash.
     */
    public static class MethodLine implements Serializable {

        private static final long serialVersionUID = 1L;

        private String label;
        private double system;
        private double declared;

        public MethodLine() {
        }

        public MethodLine(String label, double system, double declared) {
            this.label = label;
            this.system = system;
            this.declared = declared;
        }

        public String getLabel() {
            return label;
        }

        public double getSystem() {
            return system;
        }

        public double getDeclared() {
            return declared;
        }
    }
}
