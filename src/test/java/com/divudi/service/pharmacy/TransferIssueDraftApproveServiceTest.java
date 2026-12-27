package com.divudi.service.pharmacy;

import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillItemFinanceDetails;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import javax.ejb.ApplicationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class TransferIssueDraftApproveServiceTest {

    private BillItem remaining(Double remaining, Double qty) {
        BillItem b = new BillItem();
        if (remaining != null) {
            b.setRemainingQty(remaining);
        }
        b.setQty(qty);
        return b;
    }

    @Test
    void exceptionRollsBack() {
        ApplicationException ann = TransferIssueDraftApproveException.class.getAnnotation(ApplicationException.class);
        assertNotNull(ann);
        assertTrue(ann.rollback());
    }

    @Test
    void emptyRequestIsNotFullyIssued() {
        assertFalse(TransferIssueDraftApproveService.isAllIssued(new ArrayList<>()));
        assertFalse(TransferIssueDraftApproveService.isAllIssued(null));
    }

    @Test
    void fullyIssuedWhenNothingRemains() {
        List<BillItem> items = new ArrayList<>();
        items.add(remaining(0.0, 5.0));
        items.add(remaining(0.0005, 2.0));
        assertTrue(TransferIssueDraftApproveService.isAllIssued(items));
    }

    @Test
    void notFullyIssuedWhenOneLineRemains() {
        List<BillItem> items = new ArrayList<>();
        items.add(remaining(0.0, 5.0));
        items.add(remaining(1.0, 2.0));
        assertFalse(TransferIssueDraftApproveService.isAllIssued(items));
    }

    @Test
    void issuedQtyPrefersUserEnteredQty() {
        BillItem b = new BillItem();
        BillItemFinanceDetails f = new BillItemFinanceDetails();
        f.setQuantity(BigDecimal.valueOf(-4));
        b.setBillItemFinanceDetails(f);
        assertEquals(4.0, TransferIssueDraftApproveService.issuedQtyThisTime(b, 9.0), 0.0001);
        assertEquals(9.0, TransferIssueDraftApproveService.issuedQtyThisTime(new BillItem(), 9.0), 0.0001);
    }
}
