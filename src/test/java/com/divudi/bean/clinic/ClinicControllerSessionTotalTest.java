package com.divudi.bean.clinic;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.PriceMatrixController;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Category;
import com.divudi.core.entity.ItemFee;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.ServiceSession;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import java.util.Arrays;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Issue #27594: the payment method can change before a session is selected. */
class ClinicControllerSessionTotalTest {

    /** Gives a 10% discount for Slip only. */
    private static class FakePriceMatrix extends PriceMatrixController {

        @Override
        public PaymentSchemeDiscount fetchChannellingMemberShipDiscount(PaymentMethod paymentMethod, PaymentScheme paymentScheme, Category caterogy) {
            if (paymentMethod != PaymentMethod.Slip) {
                return null;
            }
            PaymentSchemeDiscount d = new PaymentSchemeDiscount();
            d.setDiscountPercent(10);
            return d;
        }
    }

    private RecordingFacesContext faces;
    private ClinicController controller;

    @BeforeEach
    void setUp() {
        faces = new RecordingFacesContext();
        faces.install();
        controller = new ClinicController();
        controller.priceMatrixController = new FakePriceMatrix();
        controller.setSelectedItemFees(Arrays.asList(fee(1000, 1500, true), fee(200, 300, false)));
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    private static ItemFee fee(double local, double foreign, boolean discountAllowed) {
        ItemFee f = new ItemFee();
        f.setFee(local);
        f.setFfee(foreign);
        f.setDiscountAllowed(discountAllowed);
        return f;
    }

    private static SessionInstance session() {
        SessionInstance s = new SessionInstance();
        s.setOriginatingSession(new ServiceSession());
        return s;
    }

    private void assertTotals(double total, double discount, double net) {
        assertEquals(total, controller.getFeeTotalForSelectedBill(), 0.001);
        assertEquals(discount, controller.getFeeDiscountForSelectedBill(), 0.001);
        assertEquals(net, controller.getFeeNetTotalForSelectedBill(), 0.001);
    }

    @Test
    void totalsAreZero_whenNoSessionIsSelected() {
        controller.setPaymentMethod(PaymentMethod.Slip);
        controller.calculateSelectedBillSessionTotal();
        assertTotals(0, 0, 0);
        assertTrue(faces.messages.isEmpty());
    }

    @Test
    void totalsAreZero_whenTheSessionHasNoOriginatingSession() {
        controller.setSelectedSessionInstance(new SessionInstance());
        controller.calculateSelectedBillSessionTotal();
        assertTotals(0, 0, 0);
    }

    @Test
    void totalsFollowThePaymentMethod_whenTheSessionIsSelectedAfterTheChange() {
        controller.setPaymentMethod(PaymentMethod.Slip);
        controller.calculateSelectedBillSessionTotal();
        controller.setSelectedSessionInstance(session());
        controller.calculateSelectedBillSessionTotal();
        assertTotals(1200, 100, 1100);

        controller.setPaymentMethod(PaymentMethod.Cash);
        controller.calculateSelectedBillSessionTotal();
        assertTotals(1200, 0, 1200);
    }

    @Test
    void totalsUseTheForeignFees_forAForeigner() {
        controller.setSelectedSessionInstance(session());
        controller.setForiegn(true);
        controller.setPaymentMethod(PaymentMethod.Slip);
        controller.calculateSelectedBillSessionTotal();
        assertTotals(1800, 150, 1650);
    }
}
