package com.divudi.bean.channel;

import com.divudi.bean.common.ControllerWithMultiplePayments;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.service.MultiplePaymentSplitService;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Channel Booking By Month: the multiple_payment_methods component needs a controller that
 * implements ControllerWithMultiplePayments (#27205).
 */
class ByMonthMultiplePaymentTest {

    private static ComponentDetail part(PaymentMethod pm) {
        ComponentDetail cd = new ComponentDetail();
        cd.setPaymentMethod(pm);
        return cd;
    }

    @Test
    void byMonthControllerCanDriveTheMultiplePaymentComponent() {
        assertTrue(ControllerWithMultiplePayments.class.isAssignableFrom(BookingControllerViewScopeMonth.class));
    }

    @Test
    void staffAndCreditPartsAreRefused() {
        List<ComponentDetail> parts = new ArrayList<>();
        parts.add(part(PaymentMethod.Cash));
        parts.add(part(PaymentMethod.Card));
        assertNull(MultiplePaymentSplitService.creditPartError(parts));
        parts.add(part(PaymentMethod.Staff));
        assertNotNull(MultiplePaymentSplitService.creditPartError(parts));
        parts.set(2, part(PaymentMethod.Credit));
        assertNotNull(MultiplePaymentSplitService.creditPartError(parts));
    }

    /** A free booking cannot be saved with Multiple Payment Methods: a part of 0 is refused. */
    @Test
    void zeroPartIsRefused() {
        ComponentDetail zero = part(PaymentMethod.Cash);
        zero.getPaymentMethodData().getCash().setTotalValue(0);
        List<ComponentDetail> parts = new ArrayList<>();
        parts.add(zero);
        assertNotNull(MultiplePaymentSplitService.partAmountError(parts));
    }

    /** Each part counts the amount of its own method only. */
    @Test
    void partsTotalUsesSavedAmountOfEachPart() {
        ComponentDetail cd = part(PaymentMethod.Cash);
        cd.getPaymentMethodData().getCash().setTotalValue(400);
        cd.setPaymentMethod(PaymentMethod.Card);
        cd.getPaymentMethodData().getCreditCard().setTotalValue(600);
        List<ComponentDetail> parts = new ArrayList<>();
        parts.add(cd);
        double total = MultiplePaymentSplitService.partsTotal(parts);
        assertEquals(600, total, 0.001);
        assertFalse(MultiplePaymentSplitService.splitMatchesNet(1000, total));
        assertEquals(400, 1000 - total, 0.001);
    }

    @Test
    void partsThatAddToTheNetPass() {
        ComponentDetail cash = part(PaymentMethod.Cash);
        cash.getPaymentMethodData().getCash().setTotalValue(400);
        ComponentDetail card = part(PaymentMethod.Card);
        card.getPaymentMethodData().getCreditCard().setTotalValue(600);
        List<ComponentDetail> parts = new ArrayList<>();
        parts.add(cash);
        parts.add(card);
        double total = MultiplePaymentSplitService.partsTotal(parts);
        assertEquals(1000, total, 0.001);
        assertTrue(MultiplePaymentSplitService.splitMatchesNet(1000, total));
    }
}
