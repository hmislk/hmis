package com.divudi.bean.store;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.BillController;
import com.divudi.core.data.BillType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import java.util.ArrayList;
import java.util.Date;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hardening, tracked under #26854.
 */
class StoreBillSearchCompletionTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();

    @BeforeEach
    void setUp() {
        faces.messages.clear();
        faces.install();
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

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

    static class FakeCalculation extends StoreCalculation {
        double issued;

        @Override
        public double getBilledIssuedByRequestedItem(BillItem b, BillType billType) {
            return issued;
        }

        @Override
        public double getCancelledIssuedByRequestedItem(BillItem b, BillType billType) {
            return 0;
        }
    }

    private static StoreBillSearch search(InMemoryBillFacade facade, double requested, double issued) {
        BillItem line = new BillItem();
        line.setId(9L);
        line.setQty(requested);
        FakeCalculation calc = new FakeCalculation();
        calc.issued = issued;
        StoreBillSearch s = new StoreBillSearch();
        s.setBillFacade(facade);
        s.storeCalculation = calc;
        s.billController = new BillController() {
            @Override
            public List<BillItem> billItemsOfBill(Bill bill) {
                return Collections.singletonList(line);
            }
        };
        return s;
    }

    private static BilledBill markedRequest(InMemoryBillFacade facade, long id) {
        BilledBill request = bill(id);
        request.setFullyIssued(true);
        request.setFullyIssuedAt(new Date());
        request.setFullyIssuedBy(new WebUser());
        facade.store.put(id, request);
        return request;
    }

    private static BilledBill bill(long id) {
        BilledBill b = new BilledBill();
        b.setId(id);
        return b;
    }

    @Test
    void clearsWhenQuantityAvailable() {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill request = markedRequest(facade, 1L);
        BilledBill issue = bill(2L);
        issue.setReferenceBill(request);
        StoreBillSearch s = search(facade, 10, 4);

        s.recomputeRequestCompletion(issue);
        assertFalse(request.isFullyIssued());
        assertNull(request.getFullyIssuedAt());
        assertNull(request.getFullyIssuedBy());
        assertEquals(1, facade.edited.size());
    }

    @Test
    void keepsFlagWhenNothingRemains() {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill request = markedRequest(facade, 1L);
        BilledBill issue = bill(2L);
        issue.setReferenceBill(request);
        StoreBillSearch s = search(facade, 10, 10);

        s.recomputeRequestCompletion(issue);
        assertTrue(request.isFullyIssued());
        assertTrue(facade.edited.isEmpty());
    }

    @Test
    void untouchedWhenNotMarked() {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill request = bill(3L);
        facade.store.put(3L, request);
        BilledBill issue = bill(4L);
        issue.setReferenceBill(request);
        StoreBillSearch s = search(facade, 10, 4);

        s.recomputeRequestCompletion(issue);
        assertTrue(facade.edited.isEmpty());
    }

    @Test
    void failingEditDoesNotThrow() {
        InMemoryBillFacade facade = new InMemoryBillFacade() {
            @Override
            public void edit(Bill entity) {
                throw new IllegalStateException("fail");
            }
        };
        BilledBill request = markedRequest(facade, 5L);
        BilledBill issue = bill(6L);
        issue.setReferenceBill(request);
        StoreBillSearch s = search(facade, 10, 4);

        assertDoesNotThrow(() -> s.recomputeRequestCompletionSafely(issue));
        assertTrue(faces.messages.toString().contains("request status was not updated"));
    }
}
