package com.divudi.bean.pharmacy;

import com.divudi.bean.common.SessionController;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.facade.BillFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Settle of a GRN writes its own bill only. A GRN that an earlier page left in
 * the session must not be written or linked (#27606).
 */
class GrnSettleSaveBillTest {

    private static final class RecordingBillFacade extends BillFacade {

        private final List<Bill> written = new ArrayList<>();

        @Override
        public void create(Bill bill) {
            written.add(bill);
        }

        @Override
        public void edit(Bill bill) {
            written.add(bill);
        }

        @Override
        public Bill findWithoutCache(Object id) {
            Bill saved = new BilledBill();
            saved.setBillTypeAtomic(BillTypeAtomic.PHARMACY_GRN_PRE);
            return saved;
        }
    }

    private final RecordingBillFacade facade = new RecordingBillFacade();
    private final GrnController controller = new GrnController();
    private final Bill grn = new BilledBill();

    @BeforeEach
    void setUp() throws Exception {
        Field field = GrnController.class.getDeclaredField("billFacade");
        field.setAccessible(true);
        field.set(controller, facade);
        controller.setSessionController(new SessionController());
        controller.setApproveBill(new BilledBill());
        controller.setGrnBill(grn);
    }

    private static Bill earlierGrn(BillTypeAtomic type) {
        Bill b = new BilledBill();
        b.setId(7L);
        b.setBillTypeAtomic(type);
        return b;
    }

    private void assertOnlyTheNewGrnIsWritten() {
        controller.saveBill();
        assertEquals(1, facade.written.size());
        assertSame(grn, facade.written.get(0));
    }

    @Test
    void savedGrnOfAnotherPurchaseOrderIsNotWritten() {
        Bill leftOver = earlierGrn(BillTypeAtomic.PHARMACY_GRN_PRE);
        leftOver.setReferenceBill(new BilledBill());
        controller.setCurrentGrnBillPre(leftOver);

        assertOnlyTheNewGrnIsWritten();
        assertNull(leftOver.getForwardReferenceBill());
    }

    @Test
    void approvedGrnLeftInTheSessionIsNotWritten() {
        Bill leftOver = earlierGrn(BillTypeAtomic.PHARMACY_GRN);
        controller.setCurrentGrnBillPre(leftOver);

        assertOnlyTheNewGrnIsWritten();
        assertNull(leftOver.getForwardReferenceBill());
    }

    @Test
    void noEmptyGrnIsCreatedWhenTheSessionHasNone() {
        assertOnlyTheNewGrnIsWritten();
    }
}
