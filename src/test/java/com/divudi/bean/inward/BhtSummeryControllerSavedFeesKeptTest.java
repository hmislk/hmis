package com.divudi.bean.inward;

import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A fee saved on its own at final bill settle must also be in the lists of its
 * bill item and its bill. The lists have orphanRemoval, so a later merge of an
 * in-memory bill with empty lists would delete the saved fees.
 */
class BhtSummeryControllerSavedFeesKeptTest {

    @Test
    void savedFeeIsAddedToBillItemAndBill() {
        Bill bill = new BilledBill();
        BillItem item = new BillItem();
        item.setBill(bill);
        BillFee fee = new BillFee();
        fee.setBill(bill);
        fee.setBillItem(item);

        BhtSummeryController.keepSavedFeeInMemory(item, fee);

        assertEquals(1, item.getBillFees().size());
        assertSame(fee, item.getBillFees().get(0));
        assertEquals(1, bill.getBillFees().size());
        assertSame(fee, bill.getBillFees().get(0));
    }

    @Test
    void sameFeeIsNotAddedTwice() {
        Bill bill = new BilledBill();
        BillItem item = new BillItem();
        item.setBill(bill);
        BillFee fee = new BillFee();

        BhtSummeryController.keepSavedFeeInMemory(item, fee);
        BhtSummeryController.keepSavedFeeInMemory(item, fee);

        assertEquals(1, item.getBillFees().size());
        assertEquals(1, bill.getBillFees().size());
    }

    @Test
    void itemWithoutBillOnlyUpdatesItsOwnList() {
        BillItem item = new BillItem();
        BillFee fee = new BillFee();

        BhtSummeryController.keepSavedFeeInMemory(item, fee);
        BhtSummeryController.keepSavedFeeInMemory(null, fee);
        BhtSummeryController.keepSavedFeeInMemory(item, null);

        assertTrue(item.getBillFees().contains(fee));
        assertEquals(1, item.getBillFees().size());
    }

    private static BillFee savedFee(Bill bill, BillItem item) {
        BillFee fee = new BillFee();
        fee.setBill(bill);
        fee.setBillItem(item);
        BhtSummeryController.keepSavedFeeInMemory(item, fee);
        return fee;
    }

    @Test
    void retryAfterFailureLeavesOneSetOfFees() {
        Bill bill = new BilledBill();
        // First attempt: item 1 complete, item 2 failed after its fee was saved.
        BillItem first1 = new BillItem();
        first1.setBill(bill);
        BillFee fee1 = savedFee(bill, first1);
        bill.getBillItems().add(first1);
        BillItem first2 = new BillItem();
        first2.setBill(bill);
        BillFee fee2 = savedFee(bill, first2);

        // Retry.
        BhtSummeryController.dropFeesOfEarlierAttempt(bill);
        assertTrue(bill.getBillFees().isEmpty());
        assertTrue(first1.getBillFees().isEmpty());

        BillItem retry1 = new BillItem();
        retry1.setBill(bill);
        BillFee retryFee1 = savedFee(bill, retry1);
        bill.getBillItems().add(retry1);

        assertEquals(1, bill.getBillFees().size());
        assertSame(retryFee1, bill.getBillFees().get(0));
        assertTrue(!bill.getBillFees().contains(fee1));
        assertTrue(!bill.getBillFees().contains(fee2));
    }

    @Test
    void cleanSettleKeepsItsFees() {
        Bill bill = new BilledBill();
        BillItem item = new BillItem();
        item.setBill(bill);
        BhtSummeryController.dropFeesOfEarlierAttempt(bill);
        BhtSummeryController.dropFeesOfEarlierAttempt(null);
        BillFee fee = savedFee(bill, item);

        assertEquals(1, bill.getBillFees().size());
        assertSame(fee, item.getBillFees().get(0));
    }
}
