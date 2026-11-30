package com.divudi.bean.pharmacy;

import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillItemFinanceDetails;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class TransferIssueOverIssueGuardTest {

    private BillItem request(long id) {
        BillItem r = new BillItem();
        r.setId(id);
        return r;
    }

    private BillItem line(BillItem ref, double qty) {
        BillItem b = new BillItem();
        b.setReferanceBillItem(ref);
        BillItemFinanceDetails f = new BillItemFinanceDetails();
        f.setQuantity(BigDecimal.valueOf(qty));
        b.setBillItemFinanceDetails(f);
        return b;
    }

    @Test
    @DisplayName("Batch lines of one requested item are summed (5+4+5 against 10)")
    void sumsLinesPerRequestItem() {
        BillItem r1 = request(1L);
        BillItem r2 = request(2L);
        List<BillItem> lines = new ArrayList<>();
        lines.add(line(r1, 5));
        lines.add(line(r1, 4));
        lines.add(line(r1, 5));
        lines.add(line(r2, 3));
        lines.add(line(r2, 0));
        lines.add(line(r2, -2)); // sign ignored: counted as 2, the safe side
        Map<Long, Double> sums = TransferIssueForRequestsController.sumIssuingQtyByRequestItem(lines);
        assertEquals(14.0, sums.get(1L), 0.0001);
        assertEquals(5.0, sums.get(2L), 0.0001);
        assertTrue(TransferIssueForRequestsController.exceedsRemaining(sums.get(1L), 10));
        assertFalse(TransferIssueForRequestsController.exceedsRemaining(sums.get(2L), 5));
    }

    @Test
    @DisplayName("Exact remaining is allowed; tolerance is 0.001")
    void exactIsAllowed() {
        assertFalse(TransferIssueForRequestsController.exceedsRemaining(10, 10));
        assertFalse(TransferIssueForRequestsController.exceedsRemaining(10.0005, 10));
        assertTrue(TransferIssueForRequestsController.exceedsRemaining(10.01, 10));
        assertTrue(TransferIssueForRequestsController.exceedsRemaining(1, 0));
    }

    @Test
    @DisplayName("Lines without a reference item are ignored")
    void ignoresLinesWithoutReference() {
        List<BillItem> lines = new ArrayList<>();
        lines.add(line(null, 5));
        assertTrue(TransferIssueForRequestsController.sumIssuingQtyByRequestItem(lines).isEmpty());
        assertTrue(TransferIssueForRequestsController.sumIssuingQtyByRequestItem(null).isEmpty());
    }

    @Test
    @DisplayName("Live remaining = requested - (issued - cancelled), never below zero")
    void liveRemainingFormula() {
        com.divudi.core.data.dto.BillItemCalculationDTO d
                = new com.divudi.core.data.dto.BillItemCalculationDTO(1L, 10.0, 10.0, 4.0);
        assertEquals(4.0, d.getRemainingQty(), 0.0001);
        assertFalse(TransferIssueForRequestsController.exceedsRemaining(4, d.getRemainingQty()));
        assertTrue(TransferIssueForRequestsController.exceedsRemaining(5, d.getRemainingQty()));
        com.divudi.core.data.dto.BillItemCalculationDTO over
                = new com.divudi.core.data.dto.BillItemCalculationDTO(1L, 10.0, 14.0, 0.0);
        assertEquals(0.0, over.getRemainingQty(), 0.0001);
    }
}
