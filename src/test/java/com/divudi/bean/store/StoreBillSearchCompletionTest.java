package com.divudi.bean.store;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hardening, tracked under #26854.
 */
class StoreBillSearchCompletionTest {

    static class InMemoryBillFacade extends BillFacade {
        final Map<Long, Bill> store = new HashMap<>();
        final List<Bill> edited = new ArrayList<>();

        @Override
        public Bill findWithoutCache(Object id) {
            return store.get(id);
        }

        @Override
        public void edit(Bill entity) {
            edited.add(entity);
        }
    }

    private static BilledBill bill(long id) {
        BilledBill b = new BilledBill();
        b.setId(id);
        return b;
    }

    @Test
    void clearFullyIssuedOnRequestTest() {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill request = bill(1L);
        request.setFullyIssued(true);
        request.setFullyIssuedAt(new Date());
        request.setFullyIssuedBy(new WebUser());
        facade.store.put(1L, request);
        BilledBill issue = bill(2L);
        issue.setReferenceBill(request);
        StoreBillSearch s = new StoreBillSearch();
        s.setBillFacade(facade);

        s.clearFullyIssuedOnRequest(issue);
        assertFalse(request.isFullyIssued());
        assertNull(request.getFullyIssuedAt());
        assertNull(request.getFullyIssuedBy());
        assertEquals(1, facade.edited.size());
    }

    @Test
    void untouchedWhenNotMarked() {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill request = bill(3L);
        facade.store.put(3L, request);
        BilledBill issue = bill(4L);
        issue.setReferenceBill(request);
        StoreBillSearch s = new StoreBillSearch();
        s.setBillFacade(facade);

        s.clearFullyIssuedOnRequest(issue);
        assertTrue(facade.edited.isEmpty());
    }
}
