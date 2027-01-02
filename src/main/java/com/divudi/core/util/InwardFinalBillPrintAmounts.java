package com.divudi.core.util;

import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;

/**
 * Amounts for a final bill print that shows each charge line after its Type
 * Discount. Display only: no saved value changes, and the net total is the same.
 * No state, no database.
 */
public final class InwardFinalBillPrintAmounts {

    /** Application option that turns this print on. Default off. */
    public static final String OPTION_KEY = "Inward Final Bill - Print Line Prices After Type Discount";

    private InwardFinalBillPrintAmounts() {
    }

    /**
     * The part of the line's Type Discount that is taken off the printed line.
     * Doctor, assistant and technician lines list each person's fee, so they keep
     * the full price. A discount above the line's price takes the line to 0 only;
     * the rest stays in the Discount row. Cancelled bills hold negative values.
     * 0 for every line when the bill's own discount no longer covers them.
     */
    public static double lineDiscount(BillItem line) {
        return line == null || !billCoversLineDiscounts(line.getBill()) ? 0.0 : ownDiscount(line);
    }

    /**
     * False when the bill's discount is less than the Type Discounts of its lines. The bill discount can
     * be edited later without the lines; the Discount row would then print below zero.
     */
    private static boolean billCoversLineDiscounts(Bill bill) {
        if (bill == null || bill.getBillItems() == null) {
            return false;
        }
        double lines = 0.0;
        for (BillItem line : bill.getBillItems()) {
            lines += ownDiscount(line);
        }
        return Math.abs(lines) <= Math.abs(bill.getDiscount()) + 0.005;
    }

    private static double ownDiscount(BillItem line) {
        if (line == null || listsStaffFees(line.getInwardChargeType())) {
            return 0.0;
        }
        double price = line.getAdjustedValue();
        double typeDiscount = line.getChargeTypeDiscount();
        if (price > 0 && typeDiscount > 0) {
            return Math.min(price, typeDiscount);
        }
        if (price < 0 && typeDiscount < 0) {
            return Math.max(price, typeDiscount);
        }
        return 0.0;
    }

    /** The printed price of one line. */
    public static double lineAmount(BillItem line) {
        if (line == null) {
            return 0.0;
        }
        double off = lineDiscount(line);
        return off == 0 ? line.getAdjustedValue() : roundToCents(line.getAdjustedValue() - off);
    }

    /** Sum of the discounts taken off the printed lines of the bill. */
    public static double lineDiscountTotal(Bill bill) {
        double total = 0.0;
        if (bill != null && bill.getBillItems() != null) {
            for (BillItem line : bill.getBillItems()) {
                total += lineDiscount(line);
            }
        }
        return total;
    }

    /** A saved bill amount (total or discount) less the discounts already taken off the lines. */
    public static double lessLineDiscounts(double savedAmount, double lineDiscountTotal) {
        return lineDiscountTotal == 0 ? savedAmount : roundToCents(savedAmount - lineDiscountTotal);
    }

    private static boolean listsStaffFees(InwardChargeType type) {
        return type == InwardChargeType.ProfessionalCharge
                || type == InwardChargeType.DoctorAndNurses
                || type == InwardChargeType.TechnicianAndParamedicalCharge;
    }

    private static double roundToCents(double amount) {
        double rounded = Math.round(amount * 100.0) / 100.0;
        // Avoid printing "-0.00".
        return rounded == 0 ? 0.0 : rounded;
    }
}
