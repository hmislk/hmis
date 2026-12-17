package com.divudi.service.inward;

import com.divudi.bean.common.BillBeanController;
import com.divudi.core.data.FeeType;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Fee;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Issue #26899: at settle, the price matrix is applied to the fees again. The
 * bill line must then show the discount, net and margin of the settled fees,
 * not the values the cart had before the matrix was applied again.
 */
class InwardServiceBillWriterSettledFiguresTest {

    private static BillFee fee(FeeType type, double gross, double margin, double discount, double vat) {
        Fee f = new Fee();
        f.setFeeType(type);
        BillFee bf = new BillFee();
        bf.setFee(f);
        bf.setFeeGrossValue(gross);
        bf.setFeeMargin(margin);
        bf.setFeeDiscount(discount);
        bf.setFeeValue(gross + margin - discount);
        bf.setFeeVat(vat);
        return bf;
    }

    /** Sets a new margin and discount on a fee, as the price matrix does at settle. */
    private static void applyMatrix(BillFee bf, double margin, double discount) {
        bf.setFeeMargin(margin);
        bf.setFeeDiscount(discount);
        bf.setFeeValue(bf.getFeeGrossValue() + margin - discount);
    }

    @Test
    void billLineTakesTheDiscountTheMatrixGaveAtSettle() {
        BillItem item = new BillItem();
        BillFee hospital = fee(FeeType.OwnInstitution, 100.0, 0.0, 0.0, 0.0);
        BillFee staff = fee(FeeType.Staff, 50.0, 0.0, 0.0, 0.0);
        item.getBillFees().add(hospital);
        item.getBillFees().add(staff);

        // Cart-time figures, copied to the line before the matrix runs again.
        BillBeanController.applyBillFeeSumsToBillItem(item, InwardServiceBillSums.itemSums(item.getBillFees()));
        assertEquals(0.0, item.getDiscount(), 0.0001);

        // The matrix gives a new margin and discount at settle.
        applyMatrix(hospital, 10.0, 11.0);

        InwardServiceBillWriter.applySettledFeeFigures(item);

        assertEquals(150.0, item.getGrossValue(), 0.0001);
        assertEquals(10.0, item.getMarginValue(), 0.0001);
        assertEquals(11.0, item.getDiscount(), 0.0001);
        assertEquals(149.0, item.getNetValue(), 0.0001);
        assertEquals(item.getGrossValue() + item.getMarginValue() - item.getDiscount(), item.getNetValue(), 0.0001);
        assertEquals(99.0, item.getHospitalFee(), 0.0001);
        assertEquals(50.0, item.getStaffFee(), 0.0001);
    }

    @Test
    void vatPlusNetFollowsTheSettledNet() {
        BillItem item = new BillItem();
        BillFee hospital = fee(FeeType.OwnInstitution, 200.0, 0.0, 20.0, 5.0);
        item.getBillFees().add(hospital);
        BillBeanController.applyBillFeeSumsToBillItem(item, InwardServiceBillSums.itemSums(item.getBillFees()));

        // The matrix removes the cart-time discount at settle.
        applyMatrix(hospital, 0.0, 0.0);

        InwardServiceBillWriter.applySettledFeeFigures(item);

        assertEquals(0.0, item.getDiscount(), 0.0001);
        assertEquals(200.0, item.getNetValue(), 0.0001);
        assertEquals(5.0, item.getVat(), 0.0001);
        assertEquals(205.0, item.getVatPlusNetValue(), 0.0001);
    }

    @Test
    void retiredFeeIsNotCountedInTheLineDiscount() {
        BillItem item = new BillItem();
        BillFee live = fee(FeeType.OwnInstitution, 100.0, 0.0, 10.0, 0.0);
        BillFee retired = fee(FeeType.OwnInstitution, 100.0, 0.0, 30.0, 0.0);
        retired.setRetired(true);
        item.getBillFees().add(live);
        item.getBillFees().add(retired);

        InwardServiceBillWriter.applySettledFeeFigures(item);

        assertEquals(10.0, item.getDiscount(), 0.0001);
        assertEquals(90.0, item.getNetValue(), 0.0001);
    }
}
