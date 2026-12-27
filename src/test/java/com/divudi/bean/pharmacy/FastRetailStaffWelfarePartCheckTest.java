package com.divudi.bean.pharmacy;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.entity.Staff;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Staff Welfare parts of a Multiple Payment Methods payment are checked before
 * settle, with the same rules as PharmacySaleController.
 */
class FastRetailStaffWelfarePartCheckTest {

    private static PaymentMethodData multipleWith(double cashAmount, double welfareAmount, Staff staff) {
        PaymentMethodData data = new PaymentMethodData();
        ComponentDetail cash = new ComponentDetail();
        cash.setPaymentMethod(PaymentMethod.Cash);
        cash.setPaymentMethodData(new PaymentMethodData());
        cash.getPaymentMethodData().getCash().setTotalValue(cashAmount);
        ComponentDetail welfare = new ComponentDetail();
        welfare.setPaymentMethod(PaymentMethod.Staff_Welfare);
        welfare.setPaymentMethodData(new PaymentMethodData());
        welfare.getPaymentMethodData().getStaffWelfare().setTotalValue(welfareAmount);
        welfare.getPaymentMethodData().getStaffWelfare().setToStaff(staff);
        data.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().add(cash);
        data.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().add(welfare);
        return data;
    }

    private static Staff staff(double qualified, double utilized) {
        Staff s = new Staff();
        s.setAnnualWelfareQualified(qualified);
        s.setAnnualWelfareUtilized(utilized);
        return s;
    }

    @Test
    void refusesWelfarePartWithoutStaff() {
        PaymentMethodData data = multipleWith(600, 400, null);
        assertEquals("Please fill the Paying Amount and Staff Name",
                PharmacyFastRetailSaleController.staffWelfarePartError(PaymentMethod.MultiplePaymentMethods, data));
    }

    @Test
    void refusesWelfarePartWithZeroAmount() {
        PaymentMethodData data = multipleWith(1000, 0, staff(5000, 0));
        assertEquals("Please fill the Paying Amount and Staff Name",
                PharmacyFastRetailSaleController.staffWelfarePartError(PaymentMethod.MultiplePaymentMethods, data));
    }

    @Test
    void refusesWelfarePartAboveAvailableWelfare() {
        // utilized is stored negative; 4800 used + 400 > 5000
        PaymentMethodData data = multipleWith(600, 400, staff(5000, -4800));
        assertEquals("No enough credit.",
                PharmacyFastRetailSaleController.staffWelfarePartError(PaymentMethod.MultiplePaymentMethods, data));
    }

    @Test
    void passesValidWelfarePart() {
        PaymentMethodData data = multipleWith(600, 400, staff(5000, -4600));
        assertNull(PharmacyFastRetailSaleController.staffWelfarePartError(PaymentMethod.MultiplePaymentMethods, data));
    }

    @Test
    void ignoresSingleMethodPayments() {
        PaymentMethodData data = multipleWith(600, 400, null);
        assertNull(PharmacyFastRetailSaleController.staffWelfarePartError(PaymentMethod.Cash, data));
        assertNull(PharmacyFastRetailSaleController.staffWelfarePartError(PaymentMethod.Staff_Welfare, data));
    }
}
