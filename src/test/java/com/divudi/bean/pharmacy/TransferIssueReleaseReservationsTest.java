package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Staff;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for #26852 (pharmacy): a refused open or settle retires the stock
 * reservations of this issue page only, and settle saves only the issued bill.
 */
class TransferIssueReleaseReservationsTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();

    static class InMemoryBillFacade extends BillFacade {
        final Map<Long, Bill> store = new HashMap<>();
        final List<Bill> edited = new ArrayList<>();

        @Override
        public Bill find(Object id) {
            return store.get(id);
        }

        @Override
        public Bill findWithoutCache(Object id) {
            return store.get(id);
        }

        @Override
        public void edit(Bill entity) {
            edited.add(entity);
        }
    }

    static class RecordingUserStockFacade extends UserStockFacade {
        @Override
        public void edit(UserStock entity) {
        }
    }

    static class RecordingContainerFacade extends UserStockContainerFacade {
        @Override
        public void edit(UserStockContainer entity) {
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
        b.setBillTypeAtomic(BillTypeAtomic.PHARMACY_TRANSFER_REQUEST);
        return b;
    }

    private static UserStockContainer containerWithOneStock(long id, WebUser owner) {
        UserStockContainer c = new UserStockContainer();
        c.setId(id);
        c.setCreater(owner);
        UserStock us = new UserStock();
        us.setId(id * 10);
        us.setCreater(owner);
        us.setUserStockContainer(c);
        c.getUserStocks().add(us);
        return c;
    }

    private static UserStockController userStockController() throws Exception {
        UserStockController usc = new UserStockController();
        usc.setUserStockFacade(new RecordingUserStockFacade());
        usc.setUserStockContainerFacade(new RecordingContainerFacade());
        return usc;
    }

    private static TransferIssueController controller(InMemoryBillFacade facade, Bill requested,
            UserStockContainer container, UserStockController usc) throws Exception {
        TransferIssueController c = new TransferIssueController();
        SessionController sc = new SessionController();
        sc.setLoggedUser(new WebUser());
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
        WebUser me = new WebUser();
        WebUser other = new WebUser();
        UserStockContainer mine = containerWithOneStock(1L, me);
        UserStockContainer othersContainer = containerWithOneStock(2L, other);
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill dbCopy = request(10L);
        dbCopy.setCancelled(true);
        facade.store.put(10L, dbCopy);

        TransferIssueController c = controller(facade, request(10L), mine, userStockController());
        assertEquals("", c.navigateToPharmacyIssueForRequests());

        assertTrue(mine.isRetired());
        assertTrue(mine.getUserStocks().get(0).isRetired());
        assertNotNull(mine.getUserStocks().get(0).getRetireComments());
        assertFalse(othersContainer.isRetired());
        assertFalse(othersContainer.getUserStocks().get(0).isRetired());
    }

    @Test
    void activeRequestKeepsReservationsOnRefusalCheck() throws Exception {
        UserStockContainer mine = containerWithOneStock(3L, new WebUser());
        InMemoryBillFacade facade = new InMemoryBillFacade();
        facade.store.put(11L, request(11L));
        TransferIssueController c = controller(facade, request(11L), mine, userStockController());
        assertFalse(c.refuseIfRequestCancelled());
        assertFalse(mine.isRetired());
        assertFalse(mine.getUserStocks().get(0).isRetired());
    }

    @Test
    void settleRefusesRequestCancelledInDatabase() throws Exception {
        UserStockContainer mine = containerWithOneStock(4L, new WebUser());
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill pageRequest = request(12L);
        BilledBill dbCopy = request(12L);
        dbCopy.setCancelled(true);
        facade.store.put(12L, dbCopy);

        TransferIssueController c = controller(facade, pageRequest, mine, userStockController());
        c.getIssuedBill().setToDepartment(new Department());
        c.getIssuedBill().setToStaff(new Staff());
        c.getBillItems().add(new BillItem());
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
        UserStockContainer forA = containerWithOneStock(20L, new WebUser());

        TransferIssueController c = controller(facade, request(30L), forA, userStockController());
        inject(c, "userStockContainerRequestId", 99L);
        assertEquals("", c.navigateToPharmacyIssueForRequests());

        assertFalse(forA.isRetired());
        assertFalse(forA.getUserStocks().get(0).isRetired());
    }

    @Test
    void makeNullClearsContainerRequestId() throws Exception {
        TransferIssueController c = controller(new InMemoryBillFacade(), request(50L),
                containerWithOneStock(51L, new WebUser()), new UserStockController() {
            @Override
            public void retiredAllUserStockContainer(WebUser webUser) {
            }
        });
        assertEquals(Long.valueOf(50L), c.userStockContainerRequestId);
        c.makeNull();
        assertEquals(null, c.userStockContainerRequestId);
    }
}
