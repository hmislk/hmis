package com.divudi.bean.pharmacy;

import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.pharmacy.UserStock;
import com.divudi.core.entity.pharmacy.UserStockContainer;
import com.divudi.core.facade.UserStockContainerFacade;
import com.divudi.core.facade.UserStockFacade;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for #26852: releasing a reservation container keeps the object retryable when
 * the write fails.
 */
class UserStockControllerReleaseTest {

    private static UserStockContainer container() {
        UserStockContainer c = new UserStockContainer();
        c.setId(1L);
        UserStock us = new UserStock();
        us.setId(10L);
        us.setUserStockContainer(c);
        c.getUserStocks().add(us);
        return c;
    }

    @Test
    void failedContainerWriteLeavesContainerRetryable() {
        List<String> writes = new ArrayList<>();
        UserStockController usc = new UserStockController();
        usc.setUserStockFacade(new UserStockFacade() {
            @Override
            public void edit(UserStock entity) {
                writes.add("stock");
            }
        });
        boolean[] fail = {true};
        usc.setUserStockContainerFacade(new UserStockContainerFacade() {
            @Override
            public void edit(UserStockContainer entity) {
                if (fail[0]) {
                    throw new IllegalStateException("db down");
                }
                writes.add("container");
            }
        });
        UserStockContainer c = container();
        assertThrows(IllegalStateException.class, () -> usc.releaseUserStockContainer(c, new WebUser(), "r"));
        assertFalse(c.isRetired());
        assertEquals(null, c.getRetiredAt());
        // The reservation write succeeded and stays retired.
        assertTrue(c.getUserStocks().get(0).isRetired());

        fail[0] = false;
        usc.releaseUserStockContainer(c, new WebUser(), "r");
        assertTrue(c.isRetired());
        assertTrue(writes.contains("container"));
    }

    @Test
    void failedReservationWriteLeavesReservationRetryable() {
        UserStockController usc = new UserStockController();
        usc.setUserStockFacade(new UserStockFacade() {
            @Override
            public void edit(UserStock entity) {
                throw new IllegalStateException("db down");
            }
        });
        usc.setUserStockContainerFacade(new UserStockContainerFacade() {
            @Override
            public void edit(UserStockContainer entity) {
            }
        });
        UserStockContainer c = container();
        assertThrows(IllegalStateException.class, () -> usc.releaseUserStockContainer(c, new WebUser(), "r"));
        assertFalse(c.getUserStocks().get(0).isRetired());
        assertFalse(c.isRetired());
    }
}
