package com.divudi.core.util;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillItemFinanceDetails;
import com.divudi.core.entity.BilledBill;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GrnStateCheckTest {

    private static Bill grn(boolean completed, Date completedAt) {
        Bill b = new BilledBill();
        b.setBillTypeAtomic(BillTypeAtomic.PHARMACY_GRN_PRE);
        b.setCompleted(completed);
        b.setCompletedAt(completedAt);
        return b;
    }

    private static BillItem line(String qty, String freeQty) {
        BillItem bi = new BillItem();
        BillItemFinanceDetails f = new BillItemFinanceDetails(bi);
        f.setQuantity(new BigDecimal(qty));
        f.setFreeQuantity(new BigDecimal(freeQty));
        bi.setBillItemFinanceDetails(f);
        return bi;
    }

    @Test
    void upToDatePageIsAccepted() {
        Date finalizedAt = new Date(10_000L);
        assertNull(GrnStateCheck.changedSinceOpened(grn(false, null), false, null, 0L, 0L));
        assertNull(GrnStateCheck.changedSinceOpened(grn(true, finalizedAt), true, new Date(10_400L), 0L, 0L));
    }

    @Test
    void rejectedAndApprovedGrnsAreRefused() {
        Bill rejected = grn(false, null);
        rejected.setRetired(true);
        assertEquals("This GRN was rejected. You cannot change it.",
                GrnStateCheck.changedSinceOpened(rejected, false, null, 0L, 0L));
        Bill approved = grn(true, new Date());
        approved.setBillTypeAtomic(BillTypeAtomic.PHARMACY_GRN);
        assertEquals("This GRN is already approved",
                GrnStateCheck.changedSinceOpened(approved, true, approved.getCompletedAt(), 0L, 0L));
    }

    @Test
    void oldPageIsRefusedAfterSendBackFinalizeOrSecondFinalize() {
        assertTrue(GrnStateCheck.changedSinceOpened(grn(false, null), true, new Date(10_000L), 0L, 0L)
                .contains("sent back"));
        assertTrue(GrnStateCheck.changedSinceOpened(grn(true, new Date(10_000L)), false, null, 0L, 0L)
                .contains("finalized after"));
        assertTrue(GrnStateCheck.changedSinceOpened(grn(true, new Date(90_000L)), true, new Date(10_000L), 0L, 0L)
                .contains("finalized again"));
    }

    @Test
    void draftPageOpenedBeforeFinalizeAndSendBackIsRefused() {
        // Both say "not finalized", so only the Send back record differs.
        assertTrue(GrnStateCheck.changedSinceOpened(grn(false, null), false, null, 0L, 5L)
                .contains("sent back"));
        assertNull(GrnStateCheck.changedSinceOpened(grn(false, null), false, null, 5L, 5L));
    }

    @Test
    void newSendBackIsRefusedEvenWithTheSameFinalizeSecond() {
        Date finalizedAt = new Date(10_000L);
        assertTrue(GrnStateCheck.changedSinceOpened(grn(true, new Date(10_400L)), true, finalizedAt, 5L, 6L)
                .contains("sent back"));
    }

    @Test
    void finalizeTimeThatIsOnlyOnOneSideIsRefused() {
        Date finalizedAt = new Date(10_000L);
        assertTrue(GrnStateCheck.changedSinceOpened(grn(true, finalizedAt), true, null, 0L, 0L)
                .contains("finalized again"));
        assertTrue(GrnStateCheck.changedSinceOpened(grn(true, null), true, finalizedAt, 0L, 0L)
                .contains("finalized again"));
        assertNull(GrnStateCheck.changedSinceOpened(grn(true, null), true, null, 0L, 0L));
    }

    @Test
    void rejectedOrApprovedGrnIsClosedForAnOldCopy() {
        Bill saved = new Bill();
        saved.setBillTypeAtomic(BillTypeAtomic.PHARMACY_GRN_PRE);
        assertNull(GrnStateCheck.closedProblem(saved, true));
        saved.setRetired(true);
        assertNotNull(GrnStateCheck.closedProblem(saved, false));
        assertNotNull(GrnStateCheck.closedProblem(null, false));
        saved.setRetired(false);
        saved.setChecked(true);
        assertEquals(GrnStateCheck.APPROVAL_NOT_FINISHED, GrnStateCheck.closedProblem(saved, true));
        assertEquals(GrnStateCheck.APPROVAL_NOT_FINISHED, GrnStateCheck.closedProblem(saved, false));
        saved.setBillTypeAtomic(BillTypeAtomic.PHARMACY_GRN);
        assertNull(GrnStateCheck.closedProblem(saved, false));
        assertNotNull(GrnStateCheck.closedProblem(saved, true));
    }

    @Test
    void onlyTheCurrentPageTokenIsAccepted() {
        assertFalse(GrnStateCheck.isStalePage("a1", "a1"));
        assertTrue(GrnStateCheck.isStalePage("a1", "b2"));
        assertTrue(GrnStateCheck.isStalePage("", "a1"));
        assertTrue(GrnStateCheck.isStalePage(null, "a1"));
        assertTrue(GrnStateCheck.isStalePage("a1", null));
    }

    @Test
    void repeatedExpenseIsFound() {
        BillItem first = new BillItem();
        BillItem second = new BillItem();
        assertFalse(GrnStateCheck.hasRepeatedExpense(null));
        assertFalse(GrnStateCheck.hasRepeatedExpense(Arrays.asList(first)));
        assertTrue(GrnStateCheck.hasRepeatedExpense(Arrays.asList(first, second)));
        second.setDescreption("freight");
        assertFalse(GrnStateCheck.hasRepeatedExpense(Arrays.asList(first, second)));
    }

    @Test
    void claimedGrnThatIsNotApprovedIsRefused() {
        Date finalizedAt = new Date(10_000L);
        Bill claimed = grn(true, finalizedAt);
        claimed.setChecked(true);
        // An up to date page, and a page opened before the finalize.
        assertEquals(GrnStateCheck.APPROVAL_NOT_FINISHED,
                GrnStateCheck.changedSinceOpened(claimed, true, finalizedAt, 0L, 0L));
        assertEquals(GrnStateCheck.APPROVAL_NOT_FINISHED,
                GrnStateCheck.changedSinceOpened(claimed, false, null, 0L, 0L));
    }

    @Test
    void quantityOrFreeQuantityIsNeeded() {
        assertFalse(GrnStateCheck.hasReceivedQuantity(null));
        assertFalse(GrnStateCheck.hasReceivedQuantity(Collections.emptyList()));
        assertFalse(GrnStateCheck.hasReceivedQuantity(Arrays.asList(line("0", "0"), line("0.00", "0"))));
        assertTrue(GrnStateCheck.hasReceivedQuantity(Arrays.asList(line("0", "0"), line("5", "0"))));
        assertTrue(GrnStateCheck.hasReceivedQuantity(Arrays.asList(line("0", "2"))));
        BillItem removed = line("5", "0");
        removed.setRetired(true);
        assertFalse(GrnStateCheck.hasReceivedQuantity(Arrays.asList(removed)));
    }

    @Test
    void reasonIsMandatoryAndShort() {
        assertEquals("Please enter a reason", GrnStateCheck.reasonError(null));
        assertEquals("Please enter a reason", GrnStateCheck.reasonError("   "));
        assertNull(GrnStateCheck.reasonError("Wrong batch"));
        char[] longReason = new char[GrnStateCheck.MAX_REASON_LENGTH + 1];
        Arrays.fill(longReason, 'a');
        assertTrue(GrnStateCheck.reasonError(new String(longReason)).contains("too long"));
    }
}
