package com.divudi.bean.common;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillComponent;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillComponentFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Tests for #26948: OPD batch bill cancellation must negate reagentFee and
 * otherFee on generated cancellation items in both
 * OpdBatchBillCancellationController and BillController.
 */
class OpdBatchCancelReagentOtherFeeTest {

    @Test
    void opdBatchCancellationNegatesReagentAndOtherFeesOnItems() throws Exception {
        OpdBatchBillCancellationController controller = new OpdBatchBillCancellationController();
        WebUser user = new WebUser();
        user.setId(1L);

        SessionController sc = new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                return user;
            }
        };
        BillItemFacade itemFacade = new BillItemFacade() {
            @Override
            public void create(BillItem entity) {
                // No-op in unit test.
            }
        };
        BillComponentFacade componentFacade = new BillComponentFacade() {
            @Override
            public List<BillComponent> findByJpql(String jpql) {
                return Collections.emptyList();
            }
        };
        BillFeeFacade feeFacade = new BillFeeFacade() {
            @Override
            public List<BillFee> findByJpql(String jpql) {
                return Collections.emptyList();
            }
        };

        setField(controller, "sessionController", sc);
        setField(controller, "billItemFacade", itemFacade);
        setField(controller, "billComponentFacade", componentFacade);
        setField(controller, "billFeeFacade", feeFacade);

        Bill originalBill = new BilledBill();
        originalBill.setId(100L);
        BillItem originalItem = sampleItem(10L);
        originalBill.setBillItems(Collections.singletonList(originalItem));

        CancelledBill cancelBill = new CancelledBill();
        cancelBill.setId(200L);

        List<BillItem> cancelledItems = controller.createBillItemsForOpdBatchBillCancellation(originalBill, cancelBill);
        assertEquals(1, cancelledItems.size());
        assertNegatedFees(originalItem, cancelledItems.get(0), cancelBill, user);
    }

    @Test
    void billControllerBatchCancellationNegatesReagentAndOtherFeesOnItems() throws Exception {
        BillController controller = new BillController();
        WebUser user = new WebUser();
        user.setId(2L);

        SessionController sc = new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                return user;
            }
        };
        BillItemFacade itemFacade = new BillItemFacade() {
            @Override
            public void create(BillItem entity) {
                // No-op in unit test.
            }
        };
        BillComponentFacade componentFacade = new BillComponentFacade() {
            @Override
            public List<BillComponent> findByJpql(String jpql) {
                return Collections.emptyList();
            }
        };
        BillFeeFacade feeFacade = new BillFeeFacade() {
            @Override
            public List<BillFee> findByJpql(String jpql) {
                return Collections.emptyList();
            }
        };

        setField(controller, "sessionController", sc);
        setField(controller, "billItemFacade", itemFacade);
        setField(controller, "billComponentFacade", componentFacade);
        setField(controller, "billFeeFacade", feeFacade);

        Bill originalBill = new BilledBill();
        originalBill.setId(101L);
        BillItem originalItem = sampleItem(11L);
        originalBill.setBillItems(Collections.singletonList(originalItem));

        CancelledBill cancelBill = new CancelledBill();
        cancelBill.setId(201L);

        List<BillItem> cancelledItems = controller.createBillItemsForOpdBatchBillCancellation(originalBill, cancelBill);
        assertEquals(1, cancelledItems.size());
        assertNegatedFees(originalItem, cancelledItems.get(0), cancelBill, user);
    }

    private static BillItem sampleItem(long id) {
        BillItem item = new BillItem();
        item.setId(id);
        item.setGrossValue(200.0);
        item.setDiscount(10.0);
        item.setMarginValue(12.0);
        item.setNetValue(190.0);
        item.setHospitalFee(100.0);
        item.setStaffFee(35.0);
        item.setCollectingCentreFee(15.0);
        item.setReagentFee(25.0);
        item.setOtherFee(15.0);
        item.setVat(5.0);
        item.setVatPlusNetValue(195.0);
        item.setQty(1.0);
        return item;
    }

    private static void assertNegatedFees(BillItem original, BillItem cancelled, Bill cancelBill, WebUser user) {
        assertSame(cancelBill, cancelled.getBill());
        assertSame(original, cancelled.getReferanceBillItem());
        assertSame(user, cancelled.getCreater());
        assertEquals(-190.0, cancelled.getNetValue(), 0.0001);
        assertEquals(-200.0, cancelled.getGrossValue(), 0.0001);
        assertEquals(-100.0, cancelled.getHospitalFee(), 0.0001);
        assertEquals(-35.0, cancelled.getStaffFee(), 0.0001);
        assertEquals(-15.0, cancelled.getCollectingCentreFee(), 0.0001);
        assertEquals(-25.0, cancelled.getReagentFee(), 0.0001);
        assertEquals(-15.0, cancelled.getOtherFee(), 0.0001);
        assertEquals(-5.0, cancelled.getVat(), 0.0001);
        assertEquals(-195.0, cancelled.getVatPlusNetValue(), 0.0001);
        assertEquals(-10.0, cancelled.getDiscount(), 0.0001);
        assertEquals(-12.0, cancelled.getMarginValue(), 0.0001);
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }
}
