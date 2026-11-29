package com.divudi.bean.pharmacy;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class TransferIssueRequestMatchTest {

    private Bill bill(long id) {
        Bill b = new BilledBill();
        b.setId(id);
        return b;
    }

    private BillItem line(Bill owner) {
        BillItem ref = new BillItem();
        ref.setBill(owner);
        BillItem l = new BillItem();
        l.setReferanceBillItem(ref);
        return l;
    }

    @Test
    void matchingRequestAndLinesPass() {
        List<BillItem> lines = new ArrayList<>();
        lines.add(line(bill(5)));
        lines.add(new BillItem());
        assertTrue(TransferIssueForRequestsController.requestMatchesLock(5L, bill(5), lines));
    }

    @Test
    void otherRequestBillFails() {
        assertFalse(TransferIssueForRequestsController.requestMatchesLock(5L, bill(6), new ArrayList<>()));
    }

    @Test
    void lineFromOtherRequestFails() {
        List<BillItem> lines = new ArrayList<>();
        lines.add(line(bill(5)));
        lines.add(line(bill(6)));
        assertFalse(TransferIssueForRequestsController.requestMatchesLock(5L, bill(5), lines));
    }

    @Test
    void nullLockOrRequestFails() {
        assertFalse(TransferIssueForRequestsController.requestMatchesLock(null, bill(5), null));
        assertFalse(TransferIssueForRequestsController.requestMatchesLock(5L, null, null));
    }

    @Test
    void renderedRequestComparison() {
        assertTrue(TransferIssueForRequestsController.renderedRequestMatches("5", 5L));
        assertFalse(TransferIssueForRequestsController.renderedRequestMatches("6", 5L));
        assertFalse(TransferIssueForRequestsController.renderedRequestMatches(null, 5L));
        assertFalse(TransferIssueForRequestsController.renderedRequestMatches("", 5L));
        assertFalse(TransferIssueForRequestsController.renderedRequestMatches("x", 5L));
        assertFalse(TransferIssueForRequestsController.renderedRequestMatches("5", null));
    }
}
