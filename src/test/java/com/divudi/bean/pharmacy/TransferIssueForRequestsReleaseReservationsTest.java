package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for #26852 on the controller the live pharmacy issue page uses
 * (TransferIssueForRequestsController): refusal retires this page's reservations
 * only, and the request bill is not saved by settle.
 */
class TransferIssueForRequestsReleaseReservationsTest {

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

    private static UserStockContainer containerWithOneStock(long id) {
        UserStockContainer c = new UserStockContainer();
        c.setId(id);
        UserStock us = new UserStock();
        us.setId(id * 10);
        us.setUserStockContainer(c);
        c.getUserStocks().add(us);
        return c;
    }

    private static TransferIssueForRequestsController controller(InMemoryBillFacade facade, Bill requested,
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
        SessionController sc = new SessionController() {
            private final Department dept = new Department();
            private final WebUser user = new WebUser();

            {
                dept.setId(1L);
                user.setId(2L);
            }

            @Override
            public Department getDepartment() {
                return dept;
            }

            @Override
            public WebUser getLoggedUser() {
                return user;
            }
        };
        TransferIssueForRequestsController c = new TransferIssueForRequestsController();
        inject(c, "billFacade", facade);
        inject(c, "userStockController", usc);
        inject(c, "sessionController", sc);
        inject(c, "webUserController", new WebUserController() {
            @Override
            public boolean hasPrivilege(String p) {
                return true;
            }
        });
        inject(c, "configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean dflt) {
                return false;
            }
        });
        c.setRequestedBill(requested);
        c.setUserStockContainer(container);
        inject(c, "userStockContainerRequestId", requested != null ? requested.getId() : null);
        return c;
    }

    @Test
    void openRefusalReleasesOwnReservationsOnly() throws Exception {
        UserStockContainer mine = containerWithOneStock(1L);
        UserStockContainer others = containerWithOneStock(2L);
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill dbCopy = request(10L);
        dbCopy.setCancelled(true);
        facade.store.put(10L, dbCopy);

        TransferIssueForRequestsController c = controller(facade, request(10L), mine);
        assertEquals("", c.navigateToPharmacyIssueForRequests());

        assertTrue(mine.isRetired());
        assertTrue(mine.getUserStocks().get(0).isRetired());
        assertFalse(others.isRetired());
        assertFalse(others.getUserStocks().get(0).isRetired());
    }

    @Test
    void settleRefusesRequestCancelledInDatabase() throws Exception {
        UserStockContainer mine = containerWithOneStock(3L);
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill dbCopy = request(12L);
        dbCopy.setCancelled(true);
        facade.store.put(12L, dbCopy);

        TransferIssueForRequestsController c = controller(facade, request(12L), mine);
        faces.requestParameters.put("renderedRequestId", "12");
        Bill issued = new BilledBill();
        issued.setToDepartment(new Department());
        issued.setToStaff(new Staff());
        c.setIssuedBill(issued);
        c.setBillItems(new ArrayList<>(java.util.Collections.singletonList(new BillItem())));
        c.settle();

        assertTrue(faces.messages.stream().anyMatch(m -> m.contains("cancelled")));
        assertTrue(facade.edited.isEmpty(), "no bill may be written when settle is refused");
        assertTrue(dbCopy.isCancelled());
        assertTrue(mine.isRetired());
        assertTrue(mine.getUserStocks().get(0).isRetired());
    }

    @Test
    void linkingIssuedBillDoesNotSaveRequestBill() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill req = request(14L);
        TransferIssueForRequestsController c = controller(facade, req, containerWithOneStock(5L));
        Bill issued = new BilledBill();
        c.setIssuedBill(issued);
        c.linkIssuedBillToRequest();
        assertTrue(req.getForwardReferenceBills().contains(issued));
        assertTrue(facade.edited.isEmpty(), "request bill must not be written");
    }

    @Test
    void refusingAnotherRequestKeepsReservationsOfRequestInProgress() throws Exception {
        InMemoryBillFacade facade = new InMemoryBillFacade();
        BilledBill cancelledB = request(30L);
        cancelledB.setCancelled(true);
        facade.store.put(30L, cancelledB);
        UserStockContainer forA = containerWithOneStock(21L);

        TransferIssueForRequestsController c = controller(facade, request(30L), forA);
        inject(c, "userStockContainerRequestId", 99L);
        assertEquals("", c.navigateToPharmacyIssueForRequests());

        assertFalse(forA.isRetired());
        assertFalse(forA.getUserStocks().get(0).isRetired());
    }

    @Test
    void makeNullClearsContainerRequestId() throws Exception {
        TransferIssueForRequestsController c = controller(new InMemoryBillFacade(), request(60L),
                containerWithOneStock(61L));
        inject(c, "userStockController", new UserStockController() {
            @Override
            public void retiredAllUserStockContainer(WebUser webUser) {
            }
        });
        assertEquals(Long.valueOf(60L), c.userStockContainerRequestId);
        c.makeNull();
        assertEquals(null, c.userStockContainerRequestId);
    }
}
