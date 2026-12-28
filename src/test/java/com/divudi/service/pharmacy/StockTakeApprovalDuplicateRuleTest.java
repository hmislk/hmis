package com.divudi.service.pharmacy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class StockTakeApprovalDuplicateRuleTest {

    @Test
    public void singleLineIsNotDuplicate() {
        assertFalse(StockTakeApprovalService.isDuplicateCountedStock(1, 1));
        assertFalse(StockTakeApprovalService.isDuplicateCountedStock(1, 0));
    }

    @Test
    public void allZeroVarianceLinesPass() {
        assertFalse(StockTakeApprovalService.isDuplicateCountedStock(2, 0));
    }

    @Test
    public void zeroPlusNonzeroIsRefused() {
        assertTrue(StockTakeApprovalService.isDuplicateCountedStock(2, 1));
    }

    @Test
    public void nonzeroPlusNonzeroIsRefused() {
        assertTrue(StockTakeApprovalService.isDuplicateCountedStock(2, 2));
    }
}
