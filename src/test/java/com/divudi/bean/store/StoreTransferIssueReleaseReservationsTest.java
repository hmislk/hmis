package com.divudi.bean.store;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.pharmacy.UserStockController;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for #26852 (store): a refused open or settle retires the stock
 * reservations of this issue page only, and settle saves only the issued bill.
 */
class StoreTransferIssueReleaseReservationsTest {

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

    private static UserStockContainer containerWithOneStock(long id) {
        UserStockContainer c = new UserStockContainer();
        c.setId(id);
        UserStock us = new UserStock();
        us.setId(id * 10);
        us.setUserStockContainer(c);
        c.getUserStocks().add(us);
        return c;
    }

    private static StoreTransferIssueController controller(InMemoryBillFacade facade, Bill requested,
            UserStockContainer container) throws Exception {
        UserStockController usc = new UserStockController();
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
        c.setUserStockContainer(container);
        inject(c, "userStockContainerRequestId", requested != null ? requested.getId() : null);
        return c;
    }

    @Test
    void openRefusalReleasesOwnReservationsOnly() throws Exception {
        UserStockContainer mine = containerWithOneStock(1L);
        UserStockContainer othersContainer = containerWithOneStock(2L);
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill dbCopy = request(10L);
        dbCopy.setCancelled(true);
        facade.store.put(10L, dbCopy);

        StoreTransferIssueController c = controller(facade, request(10L), mine);
        assertEquals("", c.navigateToStoreIssueForRequests());

        assertTrue(mine.isRetired());
        assertTrue(mine.getUserStocks().get(0).isRetired());
        assertFalse(othersContainer.isRetired());
        assertFalse(othersContainer.getUserStocks().get(0).isRetired());
    }

    @Test
    void activeRequestKeepsReservations() throws Exception {
        UserStockContainer mine = containerWithOneStock(3L);
        InMemoryBillFacade facade = new InMemoryBillFacade();
        facade.store.put(11L, request(11L));
        StoreTransferIssueController c = controller(facade, request(11L), mine);
        assertFalse(c.refuseIfRequestCancelled());
        assertFalse(mine.isRetired());
        assertFalse(mine.getUserStocks().get(0).isRetired());
    }

    @Test
    void settleRefusesRequestCancelledInDatabase() throws Exception {
        UserStockContainer mine = containerWithOneStock(4L);
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill dbCopy = request(12L);
        dbCopy.setCancelled(true);
        facade.store.put(12L, dbCopy);

        StoreTransferIssueController c = controller(facade, request(12L), mine);
        c.settle();

        assertTrue(faces.messages.stream().anyMatch(m -> m.contains("cancelled")));
        assertTrue(facade.edited.isEmpty(), "no bill may be written when settle is refused");
        assertTrue(dbCopy.isCancelled());
        assertTrue(mine.isRetired());
        assertTrue(mine.getUserStocks().get(0).isRetired());
    }

    @Test
    void refusingAnotherRequestKeepsReservationsOfRequestInProgress() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill cancelledB = request(30L);
        cancelledB.setCancelled(true);
        facade.store.put(30L, cancelledB);
        UserStockContainer forA = containerWithOneStock(22L);

        StoreTransferIssueController c = controller(facade, request(30L), forA);
        inject(c, "userStockContainerRequestId", 99L);
        assertEquals("", c.navigateToStoreIssueForRequests());

        assertFalse(forA.isRetired());
        assertFalse(forA.getUserStocks().get(0).isRetired());
    }
}
