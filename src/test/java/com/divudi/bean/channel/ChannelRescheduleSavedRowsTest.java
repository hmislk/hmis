package com.divudi.bean.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelRescheduleSavedRowsTest {

    private static BillItem item(Bill b, long id) {
        BillItem bi = new BillItem();
        bi.setId(id);
        bi.setBill(b);
        return bi;
    }

    private static BillFee fee(Bill b, BillItem bi, long id) {
        BillFee f = new BillFee();
        f.setId(id);
        f.setBill(b);
        f.setBillItem(bi);
        return f;
    }

    @Test
    void sessionPathHoldsSessionItemExtraItemsAndAllFees() {
        Bill bill = new BilledBill();
        BillItem session = item(bill, 1);
        BillItem extra = item(bill, 2);
        BillFee f1 = fee(bill, session, 11);
        BillFee f2 = fee(bill, session, 12);
        BillFee f3 = fee(bill, extra, 13);
        extra.getBillFees().add(f3); // the page already does this for extra items
        List<BillFee> saved = new ArrayList<>(Arrays.asList(f1, f2, f3));
        bill.setBillFees(saved);

        BookingControllerViewScope.attachSavedRows(bill, Arrays.asList(session, extra), saved);

        assertEquals(2, bill.getBillItems().size());
        assertSame(session, bill.getBillItems().get(0));
        assertEquals(3, bill.getBillFees().size());
        assertEquals(Arrays.asList(f1, f2), session.getBillFees());
        assertEquals(Collections.singletonList(f3), extra.getBillFees());
    }

    @Test
    void monthPathHoldsSessionItemAndItsFees() {
        Bill bill = new BilledBill();
        BillItem session = item(bill, 1);
        BillFee f1 = fee(bill, session, 11);
        List<BillFee> saved = new ArrayList<>(Collections.singletonList(f1));
        bill.setBillFees(saved);

        BookingControllerViewScope.attachSavedRows(bill, Collections.singletonList(session), saved);

        assertEquals(Collections.singletonList(session), bill.getBillItems());
        assertEquals(Collections.singletonList(f1), session.getBillFees());
    }

    @Test
    void nothingIsAddedTwiceAndNothingIsCreated() {
        Bill bill = new BilledBill();
        BillItem session = item(bill, 1);
        BillFee f1 = fee(bill, session, 11);
        bill.getBillItems().add(session);
        bill.getBillFees().add(f1);
        session.getBillFees().add(f1);

        BookingControllerViewScope.attachSavedRows(bill, Collections.singletonList(session), Collections.singletonList(f1));
        BookingControllerViewScope.attachSavedRows(bill, Collections.singletonList(session), Collections.singletonList(f1));

        // the helper only links rows already saved; it has no facade, so it can never create a row
        assertEquals(1, bill.getBillItems().size());
        assertEquals(1, bill.getBillFees().size());
        assertEquals(1, session.getBillFees().size());
        BookingControllerViewScope.attachSavedRows(null, null, null);
        assertTrue(true);
    }
}
