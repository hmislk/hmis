package com.divudi.core.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.divudi.bean.pharmacy.PharmacySummaryReportController;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFinanceDetails;
import java.math.BigDecimal;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** The By Bill totals of the pharmacy income report take the sign from the bill type. */
class IncomeBundleByBillTotalsTest {

    private static Bill bill(BillTypeAtomic type, Double retail, Double purchase) {
        BillFinanceDetails details = new BillFinanceDetails();
        details.setTotalRetailSaleValue(retail == null ? null : BigDecimal.valueOf(retail));
        details.setTotalPurchaseValue(purchase == null ? null : BigDecimal.valueOf(purchase));
        Bill b = new Bill();
        b.setBillTypeAtomic(type);
        b.setBillFinanceDetails(details);
        return b;
    }

    private static void assertTotals(double sale, double purchase, double profit, Bill... bills) {
        IncomeBundle bundle = new IncomeBundle(Arrays.asList(bills));
        bundle.generateRetailAndCostDetailsForPharmaceuticalBill();
        assertEquals(sale, bundle.getSaleValue(), 0.001);
        assertEquals(purchase, bundle.getPurchaseValue(), 0.001);
        assertEquals(profit, bundle.getGrossProfitValue(), 0.001);
    }

    @Test
    void twoSalesWithDifferentStoredSignsAreAdded() {
        assertTotals(200, 120, 80,
                bill(BillTypeAtomic.PHARMACY_RETAIL_SALE, 100.0, 60.0),
                bill(BillTypeAtomic.PHARMACY_RETAIL_SALE, -100.0, -60.0));
    }

    @Test
    void aReturnAndACancellationSubtractForBothStoredSigns() {
        for (double sign : new double[]{1, -1}) {
            assertTotals(50, 30, 20,
                    bill(BillTypeAtomic.PHARMACY_RETAIL_SALE, -100.0, -60.0),
                    bill(BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS, sign * 30, sign * 18),
                    bill(BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED, sign * 20, sign * 12));
        }
    }

    @Test
    void aMissingPurchaseValueGivesNoGrossProfit() {
        assertTotals(100, 0, 0, bill(BillTypeAtomic.PHARMACY_RETAIL_SALE, -100.0, null));
    }

    @Test
    void aBillWithoutATypeKeepsItsStoredSign() {
        assertTotals(-100, -60, -40, bill(null, -100.0, -60.0));
    }

    @Test
    void everyBillTypeOfTheReportHasASign() {
        for (BillTypeAtomic type : new PharmacySummaryReportController().getPharmacyIncomeBillTypes()) {
            boolean out = type.name().matches(".*(CANCEL|REFUND|RETURN).*");
            double expected = out ? -100 : 100;
            assertTotals(expected, expected * 0.6, expected * 0.4, bill(type, -100.0, -60.0));
        }
    }
}
