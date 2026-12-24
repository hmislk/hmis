package com.divudi.core.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GrnApprovalProgressTest {

    @Test
    void claimMayBeReleasedBeforeTheFirstStockWrite() {
        assertTrue(new GrnApprovalProgress().mayReleaseClaim());
    }

    @Test
    void claimIsKeptOnceAStockWriteStarted() {
        GrnApprovalProgress progress = new GrnApprovalProgress();
        progress.stockWriteStarting();
        assertFalse(progress.mayReleaseClaim());
        assertEquals(0, progress.getLinesDone());
        progress.lineDone();
        progress.stockWriteStarting();
        progress.lineDone();
        assertFalse(progress.mayReleaseClaim());
        assertEquals(2, progress.getLinesDone());
    }
}
