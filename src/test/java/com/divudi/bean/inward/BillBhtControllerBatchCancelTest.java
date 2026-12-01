package com.divudi.bean.inward;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for Batch Cancel availability on the surgery service page (#26304).
 */
public class BillBhtControllerBatchCancelTest {

    private static Bill activeBill(long id) {
        Bill bill = new BilledBill();
        bill.setId(id);
        return bill;
    }

    @Test
    public void nullOrEmptyListHasNoCancellableBills() {
        assertFalse(BillBhtController.hasAnyCancellableBill(null));
        assertFalse(BillBhtController.hasAnyCancellableBill(Collections.emptyList()));
    }

    @Test
    public void activePersistedBillIsCancellable() {
        assertTrue(BillBhtController.hasAnyCancellableBill(Collections.singletonList(activeBill(10L))));
    }

    @Test
    public void allCancelledBillsDisableBatchCancel() {
        Bill b1 = activeBill(1L);
        b1.setCancelled(true);
        Bill b2 = activeBill(2L);
        b2.setCancelled(true);
        assertFalse(BillBhtController.hasAnyCancellableBill(Arrays.asList(b1, b2)));
    }

    @Test
    public void partiallyCancelledListRemainsCancellable() {
        Bill cancelled = activeBill(1L);
        cancelled.setCancelled(true);
        Bill active = activeBill(2L);
        assertTrue(BillBhtController.hasAnyCancellableBill(Arrays.asList(cancelled, active)));
    }

    @Test
    public void unsavedRetiredRefundedAndCancellationBillsAreNotCancellable() {
        Bill unsaved = new BilledBill();
        Bill zeroId = activeBill(0L);
        Bill retired = activeBill(3L);
        retired.setRetired(true);
        Bill refunded = activeBill(4L);
        refunded.setRefunded(true);
        CancelledBill cancellation = new CancelledBill();
        cancellation.setId(5L);
        Bill cancelAtomic = activeBill(6L);
        cancelAtomic.setBillTypeAtomic(BillTypeAtomic.INWARD_SERVICE_BILL_CANCELLATION);

        assertFalse(BillBhtController.hasAnyCancellableBill(
                Arrays.asList(null, unsaved, zeroId, retired, refunded, cancellation, cancelAtomic)));
    }
}
