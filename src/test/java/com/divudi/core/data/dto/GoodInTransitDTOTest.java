package com.divudi.core.data.dto;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the quantity and values the Good In Transit report shows for each
 * document status.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
class GoodInTransitDTOTest {

    private static final double DELTA = 0.0001;

    private GoodInTransitDTO row(String itemClass, Double billItemQty, Double qty, String unitsPerPack,
            String retail, String purchase, String cost) {
        return new GoodInTransitDTO(1L, 2L, "BILL", "Staff", "Item", "Code", "Tablet", itemClass,
                billItemQty, qty, decimal(unitsPerPack), null, "From", "To", null,
                decimal(retail), decimal(purchase), decimal(cost), null);
    }

    private BigDecimal decimal(String value) {
        return value == null ? null : new BigDecimal(value);
    }

    @Test
    void issuedValuesAreShownAsPositiveNumbers() {
        GoodInTransitDTO row = row("Amp", -10.0, -10.0, "1", "-200", "-150", "-120");
        row.showIssuedValues();
        assertFalse(row.isPackDetailsShown());
        assertEquals(10.0, row.getDisplayQty(), DELTA);
        assertEquals(200.0, row.getDisplayRetailValue(), DELTA);
        assertEquals(150.0, row.getDisplayPurchaseValue(), DELTA);
        assertEquals(120.0, row.getDisplayCostValue(), DELTA);
    }

    @Test
    void issuedPackItemIsShownInUnitsWithPackDetails() {
        GoodInTransitDTO row = row("Ampp", -5.0, -50.0, "10", null, null, null);
        row.showIssuedValues();
        assertTrue(row.isPackDetailsShown());
        assertEquals(50.0, row.getDisplayQty(), DELTA);
        assertEquals(5.0, row.getPackQty(), DELTA);
        assertEquals(0.0, row.getDisplayRetailValue(), DELTA);
    }

    @Test
    void receivedValuesStayBlankWhenMissing() {
        GoodInTransitDTO row = row("Amp", 4.0, 4.0, "1", "80", null, null);
        row.showReceivedValues();
        assertEquals(4.0, row.getDisplayQty(), DELTA);
        assertEquals(80.0, row.getDisplayRetailValue(), DELTA);
        assertNull(row.getDisplayPurchaseValue());
        assertNull(row.getDisplayCostValue());
    }

    @Test
    void partlyReceivedItemShowsItsRemainingShare() {
        GoodInTransitDTO row = row("Amp", -10.0, -10.0, "1", "-200", "-150", "-100");
        assertTrue(row.showRemainingValues(4.0));
        assertEquals(6.0, row.getDisplayQty(), DELTA);
        assertEquals(120.0, row.getDisplayRetailValue(), DELTA);
        assertEquals(90.0, row.getDisplayPurchaseValue(), DELTA);
        assertEquals(60.0, row.getDisplayCostValue(), DELTA);
    }

    @Test
    void fullyReceivedItemIsNotPending() {
        assertFalse(row("Amp", -10.0, -10.0, "1", "-200", "-150", "-100").showRemainingValues(10.0));
        assertFalse(row("Amp", -10.0, null, "1", "-200", "-150", "-100").showRemainingValues(0.0));
    }
}
