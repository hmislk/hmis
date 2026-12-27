package com.divudi.core.data;

import com.divudi.service.pharmacy.PharmacyBfdBackfillService.AuditValueSemantics;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Issue #23429. */
class StockCorrectionRowTest {

    private static StockCorrectionRow row(BigDecimal financeQty, double qty, double change,
            double before, double after) {
        return new StockCorrectionRow("item", financeQty, qty, change, 1.0, null, 2.0, before, after);
    }

    @Test
    void keepsUnitRatesAsStored() {
        StockCorrectionRow r = row(BigDecimal.valueOf(69), 69, 253.23, 47.83, 51.50);
        r.applySemantics(AuditValueSemantics.RATE);
        assertEquals(47.83, r.getBeforeAdjustment(), 0.0001);
        assertEquals(new BigDecimal("3300.27"), r.getPreciseOldValue());
        assertEquals(new BigDecimal("3553.50"), r.getPreciseNewValue());
    }

    @Test
    void turnsStoredLineTotalsIntoUnitRatesWhenThereAreNoFinanceDetails() {
        StockCorrectionRow r = row(null, 1085, -242280.50, 273745.50, 31465.00);
        r.applySemantics(AuditValueSemantics.VALUE);
        assertEquals(1085, r.getQuantity().doubleValue(), 0.0001);
        assertEquals(new BigDecimal("273745.50"), r.getPreciseOldValue());
        assertEquals(-242280.50,
                (r.getAfterAdjustment() - r.getBeforeAdjustment()) * r.getQuantity().doubleValue(), 0.001);
    }

    @Test
    void showsNoValuesForARowThatCannotBeRead() {
        StockCorrectionRow r = row(null, 0, 500, 100, 200);
        r.applySemantics(AuditValueSemantics.UNRESOLVED);
        assertFalse(r.isValuesDetermined());
        assertNull(r.getPreciseOldValue());
        assertEquals(0.0, r.getAfterAdjustment(), 0.0001);
    }
}
