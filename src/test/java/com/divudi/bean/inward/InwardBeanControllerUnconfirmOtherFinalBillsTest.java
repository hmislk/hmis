package com.divudi.bean.inward;

import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.facade.BillFacade;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The bill kept confirmed needs its id when the older versions are searched; a
 * null id binds as NULL, matches nothing and leaves two confirmed bills (#26767).
 */
class InwardBeanControllerUnconfirmOtherFinalBillsTest {

    private Map<String, Object> boundParams;
    private boolean queried;
    private final List<Bill> edited = new ArrayList<>();
    private final List<Bill> found = new ArrayList<>();

    private InwardBeanController controller() {
        InwardBeanController c = new InwardBeanController();
        c.setBillFacade(new BillFacade() {
            @Override
            public List<Bill> findByJpql(String jpql, Map<String, Object> parameters) {
                queried = true;
                boundParams = parameters;
                return found;
            }

            @Override
            public void edit(Bill b) {
                edited.add(b);
            }
        });
        return c;
    }

    private static Admission admission() {
        Admission a = new Admission();
        a.setId(5L);
        return a;
    }

    @Test
    void keepWithoutIdIsRefusedBeforeAnyQuery() {
        Bill keep = new BilledBill();
        assertThrows(IllegalStateException.class,
                () -> controller().unconfirmOtherFinalBills(admission(), keep));
        assertFalse(queried);
        assertTrue(edited.isEmpty());
    }

    @Test
    void nullKeepIsRefused() {
        assertThrows(IllegalStateException.class,
                () -> controller().unconfirmOtherFinalBills(admission(), null));
    }

    @Test
    void keepIdIsBoundAndOlderVersionsAreUnconfirmed() {
        Bill keep = new BilledBill();
        keep.setId(20L);
        Bill older = new BilledBill();
        older.setId(10L);
        older.setConfirmedFinalBill(true);
        found.add(older);

        controller().unconfirmOtherFinalBills(admission(), keep);

        assertEquals(20L, boundParams.get("keepId"));
        assertFalse(older.isConfirmedFinalBill());
        assertEquals(1, edited.size());
    }
}
