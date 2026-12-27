package com.divudi.bean.store;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.BillController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.pharmacy.UserStockController;
import com.divudi.core.data.BillType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.pharmacy.UserStock;
import com.divudi.core.entity.pharmacy.UserStockContainer;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.UserStockContainerFacade;
import com.divudi.core.facade.UserStockFacade;
import com.divudi.core.util.TransferIssueRequestLock;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hardening, tracked under #26854.
 */
class StoreTransferIssueRemainingQtyGuardTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();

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

    /** Issued quantity per request line id; no cancelled issues unless set. */
    static class FakeCalculation extends StoreCalculation {
        final Map<Long, Double> issued = new HashMap<>();
        final Map<Long, Double> cancelled = new HashMap<>();

        @Override
        public double getBilledIssuedByRequestedItem(BillItem b, BillType billType) {
            return issued.getOrDefault(b.getId(), 0.0);
        }

        @Override
        public double getCancelledIssuedByRequestedItem(BillItem b, BillType billType) {
            return cancelled.getOrDefault(b.getId(), 0.0);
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

    private static void inject(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static BilledBill request(long id) {
        BilledBill b = new BilledBill();
        b.setId(id);
        return b;
    }

    private static BillItem line(long id, double qty) {
        BillItem bi = new BillItem();
        bi.setId(id);
        Item item = new Item();
        item.setName("Item" + id);
        bi.setItem(item);
        bi.setQty(qty);
        return bi;
    }

    private static UserStockContainer containerWithOneStock(long id) {
        UserStockContainer c = new UserStockContainer();
        c.setId(id);
        UserStock us = new UserStock();
        us.setId(id * 10);
        us.setUserStockContainer(c);
        c.getUserStocks().add(us);
        return c;
    }

    private StoreTransferIssueController controller(InMemoryBillFacade facade, Bill requested,
            List<BillItem> requestLines, FakeCalculation calc, UserStockContainer container) throws Exception {
        UserStockController usc = new UserStockController() {
            @Override
            public void retiredAllUserStockContainer(WebUser webUser) {
            }
        };
        usc.setUserStockFacade(new UserStockFacade() {
            @Override
            public void edit(UserStock entity) {
            }
        });
        usc.setUserStockContainerFacade(new UserStockContainerFacade() {
            @Override
            public void edit(UserStockContainer entity) {
            }
        });
        SessionController sc = new SessionController();
        sc.setLoggedUser(new WebUser());
        StoreTransferIssueController c = new StoreTransferIssueController();
        inject(c, "billFacade", facade);
        inject(c, "requestedBill", requested);
        inject(c, "userStockController", usc);
        inject(c, "sessionController", sc);
        inject(c, "storeCalculation", calc);
        inject(c, "billController", new BillController() {
            @Override
            public List<BillItem> billItemsOfBill(Bill bill) {
                return requestLines;
            }
        });
        c.setUserStockContainer(container);
        inject(c, "userStockContainerRequestId", requested.getId());
        return c;
    }

    @Test
    void openGuardReleasesReservations() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(1L);
        facade.store.put(1L, req);
        FakeCalculation calc = new FakeCalculation();
        calc.issued.put(101L, 4.0);
        calc.issued.put(102L, 2.0);
        UserStockContainer mine = containerWithOneStock(1L);
        StoreTransferIssueController c = controller(facade, req,
                List.of(line(101L, 4), line(102L, 2)), calc, mine);

        assertEquals("", c.navigateToStoreIssueForRequests());
        assertTrue(faces.messages.toString().contains("All items of this transfer request have already been issued."));
        assertTrue(mine.isRetired());
        assertTrue(mine.getUserStocks().get(0).isRetired());
    }

    @Test
    void cancelledIssueGivesQuantityBack() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(2L);
        facade.store.put(2L, req);
        FakeCalculation calc = new FakeCalculation();
        calc.issued.put(201L, 4.0);
        calc.cancelled.put(201L, -1.0);
        StoreTransferIssueController c = controller(facade, req, List.of(line(201L, 4)), calc,
                containerWithOneStock(2L));
        assertFalse(c.isFullyIssuedFresh(req));
        assertFalse(c.refuseIfFullyIssued());
    }

    @Test
    void partiallyIssuedRequestIsNotRefused() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(3L);
        FakeCalculation calc = new FakeCalculation();
        calc.issued.put(301L, 4.0);
        calc.issued.put(302L, 1.0);
        UserStockContainer mine = containerWithOneStock(3L);
        StoreTransferIssueController c = controller(facade, req,
                List.of(line(301L, 4), line(302L, 3)), calc, mine);
        assertFalse(c.refuseIfFullyIssued());
        assertFalse(mine.isRetired());
        assertTrue(faces.messages.isEmpty());
    }

    @Test
    void settleGuardSavesNothing() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(4L);
        facade.store.put(4L, req);
        FakeCalculation calc = new FakeCalculation();
        calc.issued.put(401L, 5.0);
        UserStockContainer mine = containerWithOneStock(4L);
        StoreTransferIssueController c = controller(facade, req, List.of(line(401L, 5)), calc, mine);

        c.settle();
        assertTrue(faces.messages.toString().contains("have already been issued"));
        assertTrue(facade.edited.isEmpty());
        assertTrue(mine.isRetired());
    }

    @Test
    void settleRefusesLineOverLimit() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(5L);
        facade.store.put(5L, req);
        FakeCalculation calc = new FakeCalculation();
        calc.issued.put(501L, 3.0);
        BillItem reqLine = line(501L, 4);
        UserStockContainer mine = containerWithOneStock(5L);
        StoreTransferIssueController c = controller(facade, req, List.of(reqLine), calc, mine);

        // Guard checks the fresh database quantity.
        BillItem page = new BillItem();
        page.setItem(reqLine.getItem());
        page.setReferanceBillItem(reqLine);
        page.setTmpQty(4);
        c.getBillItems().add(page);

        assertEquals("Item501", c.firstOverIssuedItem());
        c.settle();
        assertTrue(faces.messages.toString().contains("more than the remaining quantity"));
        assertTrue(facade.edited.isEmpty());
        assertTrue(mine.isRetired());
    }

    @Test
    void lineQuantitiesAreCheckedPerRequestLine() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(6L);
        FakeCalculation calc = new FakeCalculation();
        BillItem reqLine = line(601L, 4);
        StoreTransferIssueController c = controller(facade, req, List.of(reqLine), calc,
                containerWithOneStock(6L));
        for (double q : new double[]{2, 2}) {
            BillItem page = new BillItem();
            page.setReferanceBillItem(reqLine);
            page.setTmpQty(q);
            c.getBillItems().add(page);
        }
        assertNull(c.firstOverIssuedItem());
        BillItem extra = new BillItem();
        extra.setReferanceBillItem(reqLine);
        extra.setTmpQty(1);
        c.getBillItems().add(extra);
        assertEquals("Item601", c.firstOverIssuedItem());
    }

    @Test
    void markRequestFullyIssuedWhenNothingRemains() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(7L);
        facade.store.put(7L, req);
        FakeCalculation calc = new FakeCalculation();
        calc.issued.put(701L, 4.0);
        StoreTransferIssueController c = controller(facade, req, List.of(line(701L, 4)), calc,
                containerWithOneStock(7L));

        c.markRequestFullyIssuedIfDone();
        assertTrue(req.isFullyIssued());
        assertTrue(facade.store.get(7L).isFullyIssued());
        assertEquals(1, facade.edited.size());
    }

    @Test
    void markRequestFullyIssuedSkippedWhenSomethingRemains() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(8L);
        facade.store.put(8L, req);
        FakeCalculation calc = new FakeCalculation();
        calc.issued.put(801L, 3.0);
        StoreTransferIssueController c = controller(facade, req, List.of(line(801L, 4)), calc,
                containerWithOneStock(8L));

        c.markRequestFullyIssuedIfDone();
        assertFalse(req.isFullyIssued());
        assertFalse(facade.store.get(8L).isFullyIssued());
        assertTrue(facade.edited.isEmpty());
    }

    private static boolean canTakeLock(long requestId) throws Exception {
        java.util.concurrent.atomic.AtomicBoolean ok = new java.util.concurrent.atomic.AtomicBoolean();
        Thread t = new Thread(() -> {
            try (TransferIssueRequestLock.Hold h = TransferIssueRequestLock.getInstance()
                    .tryAcquire(requestId, 1, java.util.concurrent.TimeUnit.SECONDS)) {
                ok.set(h != null);
            }
        });
        t.start();
        t.join();
        return ok.get();
    }

    @Test
    void settleGuardHoldsLock() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(9L);
        facade.store.put(9L, req);
        FakeCalculation calc = new FakeCalculation();
        calc.issued.put(901L, 5.0);
        UserStockContainer mine = containerWithOneStock(9L);
        StoreTransferIssueController c = controller(facade, req, List.of(line(901L, 5)), calc, mine);

        java.util.concurrent.CountDownLatch held = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
        Thread holder = new Thread(() -> {
            try (TransferIssueRequestLock.Hold h = TransferIssueRequestLock.getInstance().tryAcquire(9L)) {
                held.countDown();
                done.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        holder.start();
        try {
            assertTrue(held.await(5, java.util.concurrent.TimeUnit.SECONDS));
            c.settle();
        } finally {
            done.countDown();
            holder.join();
        }
        assertTrue(faces.messages.toString().contains("Another user is issuing this request"));
        assertTrue(facade.edited.isEmpty());
        assertFalse(mine.isRetired());
    }

    @Test
    void settleGuardReleasesLockAfterRefusal() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(10L);
        facade.store.put(10L, req);
        FakeCalculation calc = new FakeCalculation();
        calc.issued.put(1001L, 5.0);
        StoreTransferIssueController c = controller(facade, req, List.of(line(1001L, 5)), calc,
                containerWithOneStock(10L));

        c.settle();
        assertTrue(faces.messages.toString().contains("have already been issued"));
        assertTrue(canTakeLock(10L));
    }

    @Test
    void settleGuardReleasesLockAfterNormalPass() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(11L);
        facade.store.put(11L, req);
        FakeCalculation calc = new FakeCalculation();
        StoreTransferIssueController c = controller(facade, req, List.of(line(1101L, 5)), calc,
                containerWithOneStock(11L));

        // Passes every guard and stops at the missing staff check, saving nothing.
        c.settle();
        assertTrue(faces.messages.toString().contains("Please Select Staff"));
        assertTrue(facade.edited.isEmpty());
        assertTrue(canTakeLock(11L));
    }

    @Test
    void settleGuardSavedPage() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(12L);
        facade.store.put(12L, req);
        FakeCalculation calc = new FakeCalculation();
        UserStockContainer mine = containerWithOneStock(12L);
        StoreTransferIssueController c = controller(facade, req, List.of(line(1201L, 5)), calc, mine);
        BilledBill saved = new BilledBill();
        saved.setId(99L);
        inject(c, "issuedBill", saved);

        // No store bean is injected: any stock call would throw.
        c.settle();
        assertTrue(faces.messages.toString().contains("This issue is already saved."));
        assertTrue(facade.edited.isEmpty());
        assertFalse(mine.isRetired());
        assertTrue(canTakeLock(12L));
    }

    private static BillItem pageRow(BillItem reqLine, double qty) {
        BillItem page = new BillItem();
        page.setItem(reqLine.getItem());
        page.setReferanceBillItem(reqLine);
        page.setQty(1.0);
        page.getPharmaceuticalBillItem().setQty(qty);
        return page;
    }

    @Test
    void pageEditedQuantityIsChecked() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(13L);
        facade.store.put(13L, req);
        FakeCalculation calc = new FakeCalculation();
        calc.issued.put(1301L, 2.0);
        BillItem reqLine = line(1301L, 4);
        UserStockContainer mine = containerWithOneStock(13L);
        StoreTransferIssueController c = controller(facade, req, List.of(reqLine), calc, mine);
        BillItem row = pageRow(reqLine, 3);
        c.getBillItems().add(row);

        assertEquals("Item1301", c.firstOverIssuedItem());
        c.settle();
        assertTrue(faces.messages.toString().contains("more than the remaining quantity"));
        assertTrue(facade.edited.isEmpty());
        assertTrue(mine.isRetired());

        row.getPharmaceuticalBillItem().setQty(2);
        assertNull(c.firstOverIssuedItem());
    }

    @Test
    void removeRetiredRowTest() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(14L);
        StoreTransferIssueController c = controller(facade, req, List.of(), new FakeCalculation(),
                containerWithOneStock(14L));
        BillItem row = new BillItem();
        UserStock us = new UserStock();
        us.setRetired(true);
        row.setTransUserStock(us);
        c.getBillItems().add(row);

        c.remove(row);
        assertTrue(c.getBillItems().isEmpty());
        assertTrue(faces.messages.isEmpty());
    }

    @Test
    void markRequestFullyIssuedSafelyTest() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade() {
            @Override
            public void edit(Bill entity) {
                throw new IllegalStateException("fail");
            }
        };
        BilledBill req = request(15L);
        facade.store.put(15L, req);
        FakeCalculation calc = new FakeCalculation();
        calc.issued.put(1501L, 4.0);
        StoreTransferIssueController c = controller(facade, req, List.of(line(1501L, 4)), calc,
                containerWithOneStock(15L));

        c.markRequestFullyIssuedSafely();
        assertTrue(faces.messages.toString().contains("request status was not updated"));
    }
}
