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
    void lockOrderIsAscendingAndDistinct() {
        java.util.List<com.divudi.core.data.dto.TransferIssueItemRowDto> rows = new java.util.ArrayList<>();
        for (long id : new long[]{30L, 10L, 20L, 10L}) {
            com.divudi.core.data.dto.TransferIssueItemRowDto r = new com.divudi.core.data.dto.TransferIssueItemRowDto();
            r.setRequestedBillItemId(id);
            rows.add(r);
        }
        assertEquals(java.util.Arrays.asList(10L, 20L, 30L),
                TransferIssueNativeSqlService.sortedRequestItemIds(rows));
    }

    @Test
    void deadlockAndLockWaitAreLockConflicts() {
        assertTrue(TransferIssueNativeSqlService.isLockConflict(
                new RuntimeException("wrapped", new java.sql.SQLException("x", "40001", 1213))));
        assertTrue(TransferIssueNativeSqlService.isLockConflict(
                new RuntimeException(new java.sql.SQLException("x", "HY000", 1205))));
        assertFalse(TransferIssueNativeSqlService.isLockConflict(new RuntimeException("other")));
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
