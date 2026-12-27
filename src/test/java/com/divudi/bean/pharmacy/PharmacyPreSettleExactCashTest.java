package com.divudi.bean.pharmacy;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.PreBill;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The balance that the cashier settle saves on a cash sale bill (#27366).
 */
public class PharmacyPreSettleExactCashTest {

    private static final double NET = 41.60 + 41.60 + 41.60;

    private BilledBill settle(double tendered, double netTotal) {
        PharmacyPreSettleController controller = new PharmacyPreSettleController();
        PreBill preBill = new PreBill();
        preBill.setNetTotal(netTotal);
        BilledBill saleBill = new BilledBill();
        controller.setCashPaid(tendered);
        controller.updateBalanceInBill(preBill, saleBill, PaymentMethod.Cash, null);
        return saleBill;
    }

    @Test
    public void exactTenderWithCentsSavesPositiveZeroBalance() {
        BilledBill saleBill = settle(124.80, NET);
        // assertEquals on doubles tells 0.0 and -0.0 apart.
        assertEquals(0.0, saleBill.getBalance());
        assertEquals(124.80, saleBill.getCashPaid());
        assertEquals(124.80, saleBill.getPaidAmount());
    }

    @Test
    public void moreThanTheNetTotalKeepsTheChange() {
        assertEquals(130.00 - NET, settle(130.00, NET).getBalance());
    }

    @Test
    public void zeroBillWithZeroTenderSavesZeroBalance() {
        assertEquals(0.0, settle(0.0, 0.0).getBalance());
    }
}
