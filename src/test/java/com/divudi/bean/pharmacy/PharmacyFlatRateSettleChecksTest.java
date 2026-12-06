package com.divudi.bean.pharmacy;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.PreBill;
import com.divudi.service.FlatRateDiscountService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Issue #26591: the pharmacy cashier settle compares the cash with the net total that the settle records.
 */
class PharmacyFlatRateSettleChecksTest {

    // The range changed since the screen was shown: 5% instead of 10%.
    private static class ChangedRange extends FlatRateDiscountService {

        @Override
        public boolean isFlatRateApplied(PaymentScheme scheme) {
            return true;
        }

        @Override
        public void applyToRetailLines(Collection<BillItem> lines, PaymentScheme scheme, PaymentMethod paymentMethod) {
            for (BillItem line : lines) {
                line.setDiscount(100.0);
                line.setNetValue(1900.0);
            }
        }
    }

    private static void inject(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    @Test
    void theBalanceUsesTheTotalsWorkedOutAgain() throws Exception {
        PharmacyPreSettleController controller = new PharmacyPreSettleController();
        inject(controller, "flatRateDiscountService", new ChangedRange());
        BillItem line = new BillItem();
        line.setGrossValue(2000.0);
        line.setNetValue(1800.0);
        PreBill preBill = new PreBill();
        preBill.setPaymentScheme(new PaymentScheme());
        preBill.setPaymentMethod(PaymentMethod.Cash);
        preBill.setBillItems(new ArrayList<>(Arrays.asList(line)));
        preBill.setNetTotal(1800.0);
        inject(controller, "preBill", preBill);
        controller.setCashPaid(1800.0);
        preBill.setNetTotal(1800.0);

        double balance = controller.checkAndUpdateBalance();

        assertEquals(100.0, balance, 0.001);
        assertEquals(1900.0, preBill.getNetTotal(), 0.001);
    }
}
