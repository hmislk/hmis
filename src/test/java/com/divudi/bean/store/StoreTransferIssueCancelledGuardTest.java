package com.divudi.bean.store;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.facade.BillFacade;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for #26850: Store Transfer Issue refuses a cancelled store transfer request
 * on open and on settle, including a stale page.
 */
class StoreTransferIssueCancelledGuardTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();

    static class InMemoryBillFacade extends BillFacade {
        final Map<Long, Bill> store = new HashMap<>();

        @Override
        public Bill findWithoutCache(Object id) {
            return store.get(id);
        }
    }

    @BeforeEach
    void setUp() {
        faces.messages.clear();
        faces.install();
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    private static BilledBill request(long id) {
        BilledBill b = new BilledBill();
        b.setId(id);
        return b;
    }

    private static void inject(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    @Test
    void activeRequestIsNotCancelled() {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(1L);
        facade.store.put(1L, req);
        assertFalse(StoreTransferIssueController.isRequestCancelledFresh(facade, req));
    }

    @Test
    void staleObjectIsCaughtByFreshRead() {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill stale = request(2L);
        BilledBill dbCopy = request(2L);
        dbCopy.setCancelled(true);
        facade.store.put(2L, dbCopy);
        assertTrue(StoreTransferIssueController.isRequestCancelledFresh(facade, stale));
    }

    @Test
    void retiredOrMissingRequestIsRefused() {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill retired = request(3L);
        retired.setRetired(true);
        facade.store.put(3L, retired);
        assertTrue(StoreTransferIssueController.isRequestCancelledFresh(facade, retired));
        assertTrue(StoreTransferIssueController.isRequestCancelledFresh(facade, request(4L)));
        assertTrue(StoreTransferIssueController.isRequestCancelledFresh(facade, null));
    }

    @Test
    void openRefusesCancelledRequest() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(5L);
        req.setCancelled(true);
        facade.store.put(5L, req);
        StoreTransferIssueController c = new StoreTransferIssueController();
        inject(c, "billFacade", facade);
        inject(c, "requestedBill", req);
        assertEquals("", c.navigateToStoreIssueForRequests());
        assertTrue(faces.messages.toString().contains("This transfer request has been cancelled and cannot be issued."));
    }

    @Test
    void settleRefusesCancelledRequestBeforeSaving() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(6L);
        req.setCancelled(true);
        facade.store.put(6L, req);
        StoreTransferIssueController c = new StoreTransferIssueController();
        inject(c, "billFacade", facade);
        inject(c, "requestedBill", req);
        c.settle();
        assertTrue(faces.messages.toString().contains("This transfer request has been cancelled and cannot be issued."));
    }
}
