package com.divudi.core.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.divudi.bean.pharmacy.PharmacySummaryReportController;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFinanceDetails;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.pharmacy.ItemBatch;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import java.math.BigDecimal;
import java.util.ArrayList;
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

    @Test
    void theCostTotalUsesTheCostAndTheSignOfTheBillType() {
        Bill sale = bill(BillTypeAtomic.PHARMACY_RETAIL_SALE, -100.0, -60.0);
        sale.getBillFinanceDetails().setTotalCostValue(BigDecimal.valueOf(-55));
        Bill refund = bill(BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS, 30.0, 18.0);
        refund.getBillFinanceDetails().setTotalCostValue(BigDecimal.valueOf(16));
        IncomeBundle bundle = new IncomeBundle(Arrays.asList(sale, refund));

        bundle.generateRetailAndCostDetailsForPharmaceuticalBill();
        bundle.generateRetailAndCostDetailsForPharmaceuticalBill();

        assertEquals(39, bundle.getCostValue(), 0.001);
        assertEquals(42, bundle.getPurchaseValue(), 0.001);
    }

    private static IncomeRow itemRow(BillTypeAtomic type, double qty, Double costRate) {
        Bill b = new Bill();
        b.setBillTypeAtomic(type);
        BillItem item = new BillItem();
        item.setBill(b);
        PharmaceuticalBillItem ph = new PharmaceuticalBillItem();
        ph.setBillItem(item);
        ph.setQty(qty);
        if (costRate != null) {
            ItemBatch batch = new ItemBatch();
            batch.setCostRate(costRate);
            ph.setItemBatch(batch);
        }
        // setItemBatch() takes the rates of the batch, so the rates are set after it
        ph.setRetailRate(10.0);
        ph.setPurchaseRate(6.0);
        IncomeRow row = new IncomeRow();
        row.setPharmaceuticalBillItem(ph);
        return row;
    }

    @Test
    void theBillTypeRowsHaveTheirCostAndTheFooterIsTheirSum() {
        IncomeBundle bundle = new IncomeBundle();
        bundle.setRows(new ArrayList<>(Arrays.asList(
                itemRow(BillTypeAtomic.PHARMACY_RETAIL_SALE, -10, 5.5),
                itemRow(BillTypeAtomic.PHARMACY_RETAIL_SALE, -1, null),
                itemRow(BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED, 2, 5.5))));

        bundle.generateRetailAndCostDetailsForPharmaceuticalBillType();

        assertEquals(2, bundle.getRows().size());
        assertEquals(55, bundle.getRows().get(0).getTotalCostValue(), 0.001);
        assertEquals(-11, bundle.getRows().get(1).getTotalCostValue(), 0.001);
        assertEquals(44, bundle.getCostValue(), 0.001);
        assertEquals(90, bundle.getSaleValue(), 0.001);
    }
}
