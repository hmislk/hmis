package com.divudi.bean.inward;

import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import java.util.Date;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #26804: only an active, not cancelled, not approved final bill waits for approval. */
public class InwardFinalBillPendingApprovalControllerTest {

    private static Bill pendingFinalBill() {
        Bill b = new Bill();
        b.setBillType(BillType.InwardFinalBill);
        b.setBillTypeAtomic(BillTypeAtomic.INWARD_FINAL_BILL);
        return b;
    }

    @Test
    public void unapprovedFinalBillIsPending() {
        assertTrue(InwardFinalBillPendingApprovalController.isPendingApproval(pendingFinalBill()));
    }

    @Test
    public void approvedFinalBillIsNotPending() {
        Bill b = pendingFinalBill();
        b.setApproveAt(new Date());
        assertFalse(InwardFinalBillPendingApprovalController.isPendingApproval(b));
    }

    @Test
    public void cancelledFinalBillIsNotPending() {
        Bill b = pendingFinalBill();
        b.setCancelled(true);
        assertFalse(InwardFinalBillPendingApprovalController.isPendingApproval(b));
    }

    @Test
    public void retiredFinalBillIsNotPending() {
        Bill b = pendingFinalBill();
        b.setRetired(true);
        assertFalse(InwardFinalBillPendingApprovalController.isPendingApproval(b));
        assertFalse(InwardFinalBillPendingApprovalController.isActiveFinalBill(b));
    }

    @Test
    public void otherBillTypeIsNotPending() {
        Bill b = pendingFinalBill();
        b.setBillTypeAtomic(BillTypeAtomic.CANCELLED_INWARD_FINAL_BILL);
        assertFalse(InwardFinalBillPendingApprovalController.isPendingApproval(b));

        Bill interim = new Bill();
        interim.setBillType(BillType.InwardIntrimBill);
        interim.setBillTypeAtomic(BillTypeAtomic.INWARD_FINAL_BILL);
        assertFalse(InwardFinalBillPendingApprovalController.isPendingApproval(interim));
    }

    @Test
    public void nullBillIsNotPending() {
        assertFalse(InwardFinalBillPendingApprovalController.isPendingApproval(null));
    }
}
