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
}
