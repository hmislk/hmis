package com.divudi.bean.common;

import com.divudi.core.data.FeeType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.Fee;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.service.FlatRateDiscountService;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Issue #26591: cash tendered at the OPD cashier settle against a flat rate net total.
 */
class OpdPreSettleFlatRateCashTest {

    private static OpdPreSettleController controller(boolean flatRate, double netTotal) throws Exception {
        OpdPreSettleController c = new OpdPreSettleController();
        Field service = OpdPreSettleController.class.getDeclaredField("flatRateDiscountService");
        service.setAccessible(true);
        service.set(c, new FlatRateDiscountService() {
            @Override
            public boolean isFlatRateApplied(PaymentScheme scheme) {
                return flatRate;
            }
        });
        c.getPreBill().setPaymentScheme(new PaymentScheme());
        c.getPreBill().setNetTotal(netTotal);
        c.setPaymentMethod(PaymentMethod.Cash);
        return c;
    }

    private static boolean covers(OpdPreSettleController c, double cash) throws Exception {
        c.setCashPaid(cash);
        Method check = OpdPreSettleController.class.getDeclaredMethod("paymentCoversNewNetTotal");
        check.setAccessible(true);
        return (Boolean) check.invoke(c);
    }

    // The net total of a 1001 fee at 7% as the settle works it out; the screen shows 930.93.
    private static double netOfExample() {
        Fee fee = new Fee();
        fee.setFeeType(FeeType.OwnInstitution);
        BillFee billFee = new BillFee();
        billFee.setFee(fee);
        billFee.setFeeGrossValue(1001.0);
        PaymentSchemeDiscount rate = new PaymentSchemeDiscount();
        rate.setDiscountPercent(7.0);
        FlatRateDiscountService.applyToBilledFee(billFee, true, rate);
        return billFee.getFeeValue();
    }

    @Test
    void theAmountOnTheScreenCoversAFlatRateNetTotal() throws Exception {
        assertTrue(covers(controller(true, netOfExample()), 930.93));
        assertTrue(covers(controller(true, 931.3949), 931.39));
    }

    @Test
    void aShortTenderIsStillRefused() throws Exception {
        assertFalse(covers(controller(true, netOfExample()), 930.92));
        assertFalse(covers(controller(true, 931.40), 931.39));
    }

    @Test
    void otherSchemesAreComparedAsBefore() throws Exception {
        assertFalse(covers(controller(false, 931.3949), 931.39));
        assertTrue(covers(controller(false, 931.39), 931.39));
    }

    @Test
    void aNewNetTotalMovesTheBalance() throws Exception {
        OpdPreSettleController c = controller(true, 900);
        c.setNetTotal(900);
        c.setCashPaid(1000);
        c.setNetTotal(800);
        assertEquals(200.0, c.getBalance(), 0.001);
    }
}
