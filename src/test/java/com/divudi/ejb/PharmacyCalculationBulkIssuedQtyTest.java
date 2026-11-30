package com.divudi.ejb;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.dto.BillItemCalculationDTO;
import com.divudi.core.entity.BillItem;
import com.divudi.core.facade.PharmaceuticalBillItemFacade;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Netting of cancelled transfer issues in getBulkCalculationsForBillItems (#26375).
 * The fake facade holds issue rows in memory and applies the "bill.cancelled = false"
 * filter only if the JPQL text contains it, so the test fails if the filter is removed.
 */
public class PharmacyCalculationBulkIssuedQtyTest {

    private static class IssueRow {
        final long requestItemId;
        final double qty;
        final boolean billCancelled;

        IssueRow(long requestItemId, double qty, boolean billCancelled) {
            this.requestItemId = requestItemId;
            this.qty = qty;
            this.billCancelled = billCancelled;
        }
    }

    private static class FakeFacade extends PharmaceuticalBillItemFacade {
        final Map<Long, Double> requestQty = new LinkedHashMap<>();
        final List<IssueRow> issues = new ArrayList<>();
        final List<String> queries = new ArrayList<>();

        @Override
        public List<Object[]> findObjectArrayByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
            queries.add(jpql);
            List<Object[]> out = new ArrayList<>();
            if (jpql.startsWith("SELECT bi.id, bi.qty")) {
                for (Map.Entry<Long, Double> e : requestQty.entrySet()) {
                    out.add(new Object[]{e.getKey(), e.getValue()});
                }
                return out;
            }
            boolean excludeCancelled = jpql.contains("bi.bill.cancelled = false");
            Map<Long, Double> sums = new LinkedHashMap<>();
            for (IssueRow r : issues) {
                if (excludeCancelled && r.billCancelled) {
                    continue;
                }
                sums.merge(r.requestItemId, Math.abs(r.qty), Double::sum);
            }
            for (Map.Entry<Long, Double> e : sums.entrySet()) {
                out.add(new Object[]{e.getKey(), e.getValue()});
            }
            return out;
        }
    }

    private PharmacyCalculation calc(FakeFacade f) {
        PharmacyCalculation c = new PharmacyCalculation();
        c.setPharmaceuticalBillItemFacade(f);
        return c;
    }

    private List<BillItem> items(long... ids) {
        List<BillItem> l = new ArrayList<>();
        for (long id : ids) {
            BillItem b = new BillItem();
            b.setId(id);
            l.add(b);
        }
        return l;
    }

    @Test
    public void issueThenCancelWholeBill_remainingIsFullRequest_unlinkedCancel() {
        // Flow 1: the cancel item has no link to the issue item; only the issue bill is marked cancelled.
        FakeFacade f = new FakeFacade();
        f.requestQty.put(1L, 10.0);
        f.issues.add(new IssueRow(1L, -10.0, true));
        BillItemCalculationDTO d = calc(f).getBulkCalculationsForBillItems(items(1L), BillTypeAtomic.PHARMACY_ISSUE).get(1L);
        assertEquals(0.0, d.getNetIssuedQty(), 0.001);
        assertEquals(10.0, d.getRemainingQty(), 0.001);
    }

    @Test
    public void issueThenCancelWholeBill_remainingIsFullRequest_linkedCancel_notDoubleNetted() {
        // Flow 2: the cancel item is linked. Remaining must be 10, not 20 (no second subtraction).
        FakeFacade f = new FakeFacade();
        f.requestQty.put(1L, 10.0);
        f.issues.add(new IssueRow(1L, -10.0, true));
        BillItemCalculationDTO d = calc(f).getBulkCalculationsForBillItems(items(1L), BillTypeAtomic.PHARMACY_ISSUE).get(1L);
        assertEquals(10.0, d.getRemainingQty(), 0.001);
        assertEquals(0.0, d.getCancelledIssuedQty(), 0.001);
        for (String q : f.queries) {
            assertFalse(q.contains("referanceBillItem.referanceBillItem"), "no cancelled-quantity subtraction");
        }
    }

    @Test
    public void partialIssueAndCancelOfAnotherIssue() {
        FakeFacade f = new FakeFacade();
        f.requestQty.put(1L, 10.0);
        f.issues.add(new IssueRow(1L, -4.0, false)); // live issue
        f.issues.add(new IssueRow(1L, -3.0, true));  // cancelled issue
        BillItemCalculationDTO d = calc(f).getBulkCalculationsForBillItems(items(1L), BillTypeAtomic.PHARMACY_ISSUE).get(1L);
        assertEquals(4.0, d.getNetIssuedQty(), 0.001);
        assertEquals(6.0, d.getRemainingQty(), 0.001);
    }

    @Test
    public void cancelledBillIsExcludedAndOtherItemsUnaffected() {
        FakeFacade f = new FakeFacade();
        f.requestQty.put(1L, 10.0);
        f.requestQty.put(2L, 5.0);
        f.issues.add(new IssueRow(1L, -10.0, true));
        f.issues.add(new IssueRow(2L, -5.0, false));
        Map<Long, BillItemCalculationDTO> m = calc(f).getBulkCalculationsForBillItems(items(1L, 2L), BillTypeAtomic.PHARMACY_ISSUE);
        assertEquals(10.0, m.get(1L).getRemainingQty(), 0.001);
        assertEquals(0.0, m.get(2L).getRemainingQty(), 0.001);
    }

    @Test
    public void jpqlFiltersCancelledBillsAndHasNoSubtraction() {
        assertTrue(PharmacyCalculation.BULK_ISSUED_QTY_JPQL.contains("bi.bill.cancelled = false"));
        assertTrue(PharmacyCalculation.BULK_ISSUED_QTY_JPQL.contains("bi.retired = false"));
        assertFalse(PharmacyCalculation.BULK_ISSUED_QTY_JPQL.contains("referanceBillItem.referanceBillItem"));
    }

    @Test
    public void emptyInputGivesEmptyMap() {
        assertTrue(calc(new FakeFacade()).getBulkCalculationsForBillItems(Collections.emptyList(), BillTypeAtomic.PHARMACY_ISSUE).isEmpty());
    }
}
