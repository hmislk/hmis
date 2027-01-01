package com.divudi.core.util;

import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import java.util.ArrayList;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Final bill lines printed after their Type Discount. */
class InwardFinalBillPrintAmountsTest {

    private static BillItem line(InwardChargeType type, double price, double typeDiscount) {
        BillItem bi = new BillItem();
        bi.setInwardChargeType(type);
        bi.setAdjustedValue(price);
        bi.setChargeTypeDiscount(typeDiscount);
        return bi;
    }

    private static Bill bill(BillItem... lines) {
        Bill b = new BilledBill();
        b.setBillItems(new ArrayList<>(Arrays.asList(lines)));
        double discount = 0;
        for (BillItem line : lines) {
            line.setBill(b);
            discount += line.getChargeTypeDiscount();
        }
        b.setDiscount(discount);
        return b;
    }

    private static void assertAddsUp(Bill b, double savedTotal, double savedDiscount) {
        double off = InwardFinalBillPrintAmounts.lineDiscountTotal(b);
        double lines = b.getBillItems().stream().mapToDouble(InwardFinalBillPrintAmounts::lineAmount).sum();
        double printedTotal = InwardFinalBillPrintAmounts.lessLineDiscounts(savedTotal, off);
        double printedDiscount = InwardFinalBillPrintAmounts.lessLineDiscounts(savedDiscount, off);
        assertEquals(printedTotal, lines, 0.001, "the lines add up to the printed total");
        assertEquals(savedTotal - savedDiscount, printedTotal - printedDiscount, 0.001, "the net total does not change");
    }

    @Test
    void lineShowsDiscountedPriceAndDiscountIsNotPrinted() {
        Bill b = bill(line(InwardChargeType.AdmissionFee, 7500, 500), line(InwardChargeType.LinenCharges, 3000, 0));
        assertEquals(7000.0, InwardFinalBillPrintAmounts.lineAmount(b.getBillItems().get(0)));
        assertEquals(3000.0, InwardFinalBillPrintAmounts.lineAmount(b.getBillItems().get(1)));
        assertEquals(0.0, InwardFinalBillPrintAmounts.lessLineDiscounts(500, InwardFinalBillPrintAmounts.lineDiscountTotal(b)));
        assertAddsUp(b, 10500, 500);
    }

    @Test
    void staffFeeLinesKeepFullPriceAndTheirDiscountStaysInTheDiscountRow() {
        for (InwardChargeType type : new InwardChargeType[]{InwardChargeType.ProfessionalCharge,
            InwardChargeType.DoctorAndNurses, InwardChargeType.TechnicianAndParamedicalCharge}) {
            Bill b = bill(line(type, 5000, 1000), line(InwardChargeType.AdmissionFee, 7500, 500));
            assertEquals(5000.0, InwardFinalBillPrintAmounts.lineAmount(b.getBillItems().get(0)));
            // 1000 staff line + 500 admission + 250 item and bill level discounts
            assertEquals(1250.0, InwardFinalBillPrintAmounts.lessLineDiscounts(1750, InwardFinalBillPrintAmounts.lineDiscountTotal(b)));
            assertAddsUp(b, 12500, 1750);
        }
    }

    @Test
    void fullDiscountPrintsZero() {
        assertEquals(0.0, InwardFinalBillPrintAmounts.lineAmount(
                bill(line(InwardChargeType.AdmissionFee, 7500, 7500)).getBillItems().get(0)));
    }

    @Test
    void discountAboveThePriceNeverPrintsANegativeLine() {
        Bill b = bill(line(InwardChargeType.AdmissionFee, 300, 500), line(InwardChargeType.LinenCharges, 0, 100),
                line(InwardChargeType.Laboratory, 1000, 0));
        assertEquals(0.0, InwardFinalBillPrintAmounts.lineAmount(b.getBillItems().get(0)));
        assertEquals(0.0, InwardFinalBillPrintAmounts.lineAmount(b.getBillItems().get(1)));
        assertAddsUp(b, 1300, 600);
    }

    @Test
    void cancelledBillHasTheSameAmountsWithTheOppositeSign() {
        Bill b = bill(line(InwardChargeType.AdmissionFee, -7500, -500));
        assertEquals(-7000.0, InwardFinalBillPrintAmounts.lineAmount(b.getBillItems().get(0)));
        assertAddsUp(b, -7500, -500);
    }

    @Test
    void centsDoNotLeaveATinyDiscountBehind() {
        Bill b = bill(line(InwardChargeType.AdmissionFee, 100, 0.1), line(InwardChargeType.LinenCharges, 100, 0.2));
        assertEquals(0.0, InwardFinalBillPrintAmounts.lessLineDiscounts(0.3, InwardFinalBillPrintAmounts.lineDiscountTotal(b)));
    }

    @Test
    void missingValuesAreSafe() {
        assertEquals(0.0, InwardFinalBillPrintAmounts.lineAmount(null));
        assertEquals(0.0, InwardFinalBillPrintAmounts.lineDiscountTotal(null));
        assertEquals(12.345, InwardFinalBillPrintAmounts.lessLineDiscounts(12.345, 0));
    }

    /** Edit Provisional Bill can lower the bill discount and leave the line discounts as they were. */
    @Test
    void billDiscountBelowTheLineDiscountsPrintsTheFullPrices() {
        Bill b = bill(line(InwardChargeType.AdmissionFee, 10000, 1000));
        b.setDiscount(0);
        assertEquals(10000.0, InwardFinalBillPrintAmounts.lineAmount(b.getBillItems().get(0)));
        assertEquals(0.0, InwardFinalBillPrintAmounts.lineDiscountTotal(b));
        assertAddsUp(b, 10000, 0);
    }
}
