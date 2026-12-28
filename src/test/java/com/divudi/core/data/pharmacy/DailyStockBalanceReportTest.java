package com.divudi.core.data.pharmacy;

import com.divudi.core.data.PharmacyBundle;
import com.divudi.core.data.PharmacyRow;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DailyStockBalanceReportTest {

    private PharmacyBundle createBundle(double cost, double purchase, double retail) {
        PharmacyBundle bundle = new PharmacyBundle();
        PharmacyRow summary = new PharmacyRow();
        summary.setValueOfStocksAtCostRate(BigDecimal.valueOf(cost));
        summary.setValueOfStocksAtPurchaseRate(BigDecimal.valueOf(purchase));
        summary.setValueOfStocksAtRetailSaleRate(BigDecimal.valueOf(retail));
        bundle.setSummaryRow(summary);
        return bundle;
    }

    @Test
    public void closingStockReconcilesWhenSalesAreNegativeInBundle() {
        DailyStockBalanceReport report = new DailyStockBalanceReport();

        // Opening: 1000
        report.setOpeningStockValueAtCostRate(1000.0);
        report.setOpeningStockValueAtPurchaseRate(1100.0);
        report.setOpeningStockValue(1200.0);

        // Purchases: +500 (inflow)
        report.setPharmacyPurchaseByBillTypeBundle(createBundle(500.0, 550.0, 600.0));

        // Sales: -300 (outflow, signed negative in PharmacyBundle)
        report.setPharmacySalesByAdmissionTypeAndDiscountSchemeBundle(createBundle(-300.0, -330.0, -360.0));

        // Transfers: -50 (net issue)
        report.setPharmacyTransferByBillTypeBundle(createBundle(-50.0, -55.0, -60.0));

        // Adjustments: +10
        report.setPharmacyAdjustmentsByBillTypeBundle(createBundle(10.0, 11.0, 12.0));

        // Expected closing:
        // Cost: 1000 + 500 + (-300) + (-50) + 10 = 1160.0
        // Purchase: 1100 + 550 + (-330) + (-55) + 11 = 1276.0
        // Retail: 1200 + 600 + (-360) + (-60) + 12 = 1392.0
        report.setClosingStockValueAtCostRate(1160.0);
        report.setClosingStockValueAtPurchaseRate(1276.0);
        report.setClosingStockValue(1392.0);

        assertFalse(report.isClosingStockCostRateMismatch(), "Cost rate should reconcile without mismatch");
        assertFalse(report.isClosingStockPurchaseRateMismatch(), "Purchase rate should reconcile without mismatch");
        assertFalse(report.isClosingStockRetailRateMismatch(), "Retail rate should reconcile without mismatch");
    }

    @Test
    public void closingStockMismatchFlaggedWhenDiscrepancyExceedsTolerance() {
        DailyStockBalanceReport report = new DailyStockBalanceReport();

        report.setOpeningStockValueAtCostRate(1000.0);
        report.setOpeningStockValueAtPurchaseRate(1100.0);
        report.setOpeningStockValue(1200.0);

        report.setPharmacyPurchaseByBillTypeBundle(createBundle(500.0, 550.0, 600.0));
        report.setPharmacySalesByAdmissionTypeAndDiscountSchemeBundle(createBundle(-300.0, -330.0, -360.0));
        report.setPharmacyTransferByBillTypeBundle(createBundle(-50.0, -55.0, -60.0));
        report.setPharmacyAdjustmentsByBillTypeBundle(createBundle(10.0, 11.0, 12.0));

        // Discrepancy > 1.0
        report.setClosingStockValueAtCostRate(1170.0); // expected 1160, diff 10
        report.setClosingStockValueAtPurchaseRate(1290.0); // expected 1276, diff 14
        report.setClosingStockValue(1410.0); // expected 1392, diff 18

        assertTrue(report.isClosingStockCostRateMismatch(), "Cost rate mismatch should be detected");
        assertTrue(report.isClosingStockPurchaseRateMismatch(), "Purchase rate mismatch should be detected");
        assertTrue(report.isClosingStockRetailRateMismatch(), "Retail rate mismatch should be detected");
    }

    @Test
    public void nullBundlesHandledGracefully() {
        DailyStockBalanceReport report = new DailyStockBalanceReport();

        report.setOpeningStockValueAtCostRate(100.0);
        report.setOpeningStockValueAtPurchaseRate(110.0);
        report.setOpeningStockValue(120.0);

        report.setClosingStockValueAtCostRate(100.0);
        report.setClosingStockValueAtPurchaseRate(110.0);
        report.setClosingStockValue(120.0);

        assertFalse(report.isClosingStockCostRateMismatch());
        assertFalse(report.isClosingStockPurchaseRateMismatch());
        assertFalse(report.isClosingStockRetailRateMismatch());
    }
}
