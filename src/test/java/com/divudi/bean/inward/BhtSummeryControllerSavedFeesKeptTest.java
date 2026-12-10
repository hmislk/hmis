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
}
