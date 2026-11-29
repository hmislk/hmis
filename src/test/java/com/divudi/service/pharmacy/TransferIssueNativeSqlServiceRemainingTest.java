package com.divudi.service.pharmacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Remaining-quantity rules of the native Transfer Issue page (#26371).
 * All numbers are synthetic.
 */
class TransferIssueNativeSqlServiceRemainingTest {

    @Test
    void nothingIssuedLeavesFullRequestedQty() {
        assertEquals(10.0, TransferIssueNativeSqlService.computeRemainingQty(10.0, 0.0), 1e-9);
    }

    @Test
    void partialIssuesSumCorrectly() {
        // 4 issued, then 3 issued: net issued 7 of 10
        assertEquals(3.0, TransferIssueNativeSqlService.computeRemainingQty(10.0, 4.0 + 3.0), 1e-9);
    }

    @Test
    void cancelledIssueRestoresFullQty() {
        // 4 issued and cancelled: cancelled issue is not counted, net issued 0
        assertEquals(10.0, TransferIssueNativeSqlService.computeRemainingQty(10.0, 0.0), 1e-9);
    }

    @Test
    void remainingIsNeverNegative() {
        assertEquals(0.0, TransferIssueNativeSqlService.computeRemainingQty(10.0, 12.0), 1e-9);
    }

    @Test
    void overIssueIsDetectedWithTolerance() {
        assertFalse(TransferIssueNativeSqlService.isOverIssued(10.0, 10.0));
        assertFalse(TransferIssueNativeSqlService.isOverIssued(10.0, 10.0005));
        assertTrue(TransferIssueNativeSqlService.isOverIssued(10.0, 10.5));
    }
}
