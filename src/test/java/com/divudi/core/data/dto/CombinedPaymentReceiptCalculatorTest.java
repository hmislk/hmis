package com.divudi.core.data.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.data.BillCategory;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentMethod;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;

class CombinedPaymentReceiptCalculatorTest {

    private static CombinedPaymentReceiptLine line(BillTypeAtomic type, double net) {
        return new CombinedPaymentReceiptLine(1L, "D1", "I1", new Date(), type, PaymentMethod.Cash, net);
    }

    @Test
    void depositAndPaymentArePositive() {
        assertEquals(100.0, CombinedPaymentReceiptCalculator.signedAmount(BillTypeAtomic.INWARD_DEPOSIT, 100.0), 0.001);
        assertEquals(50.0, CombinedPaymentReceiptCalculator.signedAmount(BillTypeAtomic.POST_FINAL_BILL_INWARD_PAYMENT, 50.0), 0.001);
    }

    @Test
    void refundIsNegativeWhateverTheStoredSign() {
        assertEquals(-30.0, CombinedPaymentReceiptCalculator.signedAmount(BillTypeAtomic.INWARD_DEPOSIT_REFUND, 30.0), 0.001);
        assertEquals(-30.0, CombinedPaymentReceiptCalculator.signedAmount(BillTypeAtomic.INWARD_PAYMENT_REFUND, -30.0), 0.001);
    }

    @Test
    void nullInputGivesZero() {
        assertEquals(0.0, CombinedPaymentReceiptCalculator.signedAmount(null, 10.0), 0.001);
        assertEquals(0.0, CombinedPaymentReceiptCalculator.signedAmount(BillTypeAtomic.INWARD_PAYMENT, null), 0.001);
    }

    @Test
    void totalNetsPaymentsAndRefunds() {
        List<CombinedPaymentReceiptLine> lines = new ArrayList<>();
        lines.add(line(BillTypeAtomic.INWARD_DEPOSIT, 1000.0));
        lines.add(line(BillTypeAtomic.INWARD_PAYMENT, 500.0));
        lines.add(line(BillTypeAtomic.INWARD_DEPOSIT_REFUND, 200.0));
        assertEquals(1300.0, CombinedPaymentReceiptCalculator.total(lines), 0.001);
        assertEquals(0.0, CombinedPaymentReceiptCalculator.total(null), 0.001);
    }

    @Test
    void includedTypesHaveNoCancellationAndNoCreditCompany() {
        for (BillTypeAtomic t : CombinedPaymentReceiptCalculator.INCLUDED_TYPES) {
            assertFalse(t.getBillCategory() == BillCategory.CANCELLATION, t.name());
            assertFalse(t.name().contains("CREDIT_COMPANY"), t.name());
        }
        assertTrue(CombinedPaymentReceiptCalculator.INCLUDED_TYPES.contains(BillTypeAtomic.INWARD_DEPOSIT));
    }

    @Test
    void billNumberFallsBackToInstitutionNumber() {
        CombinedPaymentReceiptLine l = new CombinedPaymentReceiptLine(1L, " ", "I9", new Date(),
                BillTypeAtomic.INWARD_PAYMENT, PaymentMethod.Cash, 1.0);
        assertEquals("I9", l.getBillNo());
    }
}
