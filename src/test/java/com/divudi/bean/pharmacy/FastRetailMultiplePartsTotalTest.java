package com.divudi.bean.pharmacy;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The parts of a Multiple Payment Methods payment add up to the bill net total,
 * within 1.00.
 */
public class FastRetailMultiplePartsTotalTest {

    private static final String MISMATCH = "Mismatch in differences of multiple payment method total and bill total";
    private static final String NO_DETAILS = "No Details on multiple payment methods given";

    private static PaymentMethodData cashAndCard(double cashAmount, double cardAmount) {
        PaymentMethodData data = new PaymentMethodData();
        ComponentDetail cash = new ComponentDetail();
        cash.setPaymentMethod(PaymentMethod.Cash);
        cash.getPaymentMethodData().getCash().setTotalValue(cashAmount);
        ComponentDetail card = new ComponentDetail();
        card.setPaymentMethod(PaymentMethod.Card);
        card.getPaymentMethodData().getCreditCard().setTotalValue(cardAmount);
        data.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().add(cash);
        data.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().add(card);
        return data;
    }

    private static String check(PaymentMethodData data, double netTotal) {
        return PharmacyFastRetailSaleController.multiplePartsTotalError(
                PaymentMethod.MultiplePaymentMethods, data, netTotal);
    }

    @Test
    void equalTotalIsAccepted() {
        assertNull(check(cashAndCard(600.0, 400.0), 1000.0));
    }

    @Test
    void lowerTotalIsRefused() {
        assertEquals(MISMATCH, check(cashAndCard(600.0, 400.0), 1050.0));
    }

    @Test
    void higherTotalIsRefused() {
        assertEquals(MISMATCH, check(cashAndCard(600.0, 400.0), 950.0));
    }

    @Test
    void differenceUpToOneIsAccepted() {
        assertNull(check(cashAndCard(600.0, 400.0), 1001.0));
        assertNull(check(cashAndCard(600.0, 400.0), 999.0));
        assertEquals(MISMATCH, check(cashAndCard(600.0, 400.0), 1001.01));
        assertEquals(MISMATCH, check(cashAndCard(600.0, 400.0), 998.99));
    }

    @Test
    void missingPartsAreRefused() {
        assertEquals(NO_DETAILS, check(null, 1000.0));

        PaymentMethodData empty = new PaymentMethodData();
        assertEquals(MISMATCH, check(empty, 1000.0));

        PaymentMethodData withNulls = cashAndCard(600.0, 400.0);
        withNulls.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().add(null);
        withNulls.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().add(new ComponentDetail());
        assertNull(check(withNulls, 1000.0));

        PaymentMethodData nullList = new PaymentMethodData();
        nullList.getPaymentMethodMultiple().setMultiplePaymentMethodComponentDetails(null);
        assertEquals(MISMATCH, check(nullList, 1000.0));
    }

    @Test
    void singleMethodIsNotChecked() {
        assertNull(PharmacyFastRetailSaleController.multiplePartsTotalError(
                PaymentMethod.Cash, new PaymentMethodData(), 1000.0));
        assertNull(PharmacyFastRetailSaleController.multiplePartsTotalError(null, null, 1000.0));
    }
}
