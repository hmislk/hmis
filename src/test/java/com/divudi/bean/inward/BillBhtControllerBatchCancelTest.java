package com.divudi.bean.inward;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for Batch Cancel availability on the surgery service page (#26304).
 */
public class BillBhtControllerBatchCancelTest {

    private static Bill activeBill(long id) {
        Bill bill = new BilledBill();
        bill.setId(id);
        return bill;
    }

    private static final class StubInwardSearch extends InwardSearch {
        private final InwardSearch.CancelApprovalState defaultState;
        private final Map<Long, InwardSearch.CancelApprovalState> perBillState;
        private int gateCalls;

        StubInwardSearch(InwardSearch.CancelApprovalState defaultState) {
            this.defaultState = defaultState;
            this.perBillState = new java.util.HashMap<>();
        }

        StubInwardSearch withState(long billId, InwardSearch.CancelApprovalState state) {
            perBillState.put(billId, state);
            return this;
        }

        @Override
        public InwardSearch.CancelApprovalGate cancelApprovalGateOf(Bill b) {
            gateCalls++;
            InwardSearch.CancelApprovalState state = perBillState.getOrDefault(b.getId(), defaultState);
            return new InwardSearch.CancelApprovalGate(state, null);
        }
    }

    private static BillBhtController controllerWithGate(StubInwardSearch stub) throws Exception {
        BillBhtController controller = new BillBhtController();
        Field f = BillBhtController.class.getDeclaredField("inwardSearch");
        f.setAccessible(true);
        f.set(controller, stub);
        return controller;
    }

    @Test
    public void nullOrEmptyListHasNoCancellableBills() throws Exception {
        BillBhtController controller = controllerWithGate(new StubInwardSearch(InwardSearch.CancelApprovalState.NOT_REQUIRED));
        assertFalse(controller.hasAnyCancellableBill(null));
        assertFalse(controller.hasAnyCancellableBill(Collections.emptyList()));
    }

    @Test
    public void activePersistedBillIsCancellable() throws Exception {
        StubInwardSearch stub = new StubInwardSearch(InwardSearch.CancelApprovalState.NOT_REQUIRED);
        BillBhtController controller = controllerWithGate(stub);
        assertTrue(controller.hasAnyCancellableBill(Collections.singletonList(activeBill(10L))));
        assertEquals(1, stub.gateCalls);
    }

    @Test
    public void allCancelledBillsDisableBatchCancel() throws Exception {
        StubInwardSearch stub = new StubInwardSearch(InwardSearch.CancelApprovalState.NOT_REQUIRED);
        BillBhtController controller = controllerWithGate(stub);
        Bill b1 = activeBill(1L);
        b1.setCancelled(true);
        Bill b2 = activeBill(2L);
        b2.setCancelled(true);
        assertFalse(controller.hasAnyCancellableBill(Arrays.asList(b1, b2)));
        assertEquals(0, stub.gateCalls);
    }

    @Test
    public void partiallyCancelledListRemainsCancellable() throws Exception {
        StubInwardSearch stub = new StubInwardSearch(InwardSearch.CancelApprovalState.NOT_REQUIRED);
        BillBhtController controller = controllerWithGate(stub);
        Bill cancelled = activeBill(1L);
        cancelled.setCancelled(true);
        Bill active = activeBill(2L);
        assertTrue(controller.hasAnyCancellableBill(Arrays.asList(cancelled, active)));
        assertEquals(1, stub.gateCalls);
    }

    @Test
    public void unsavedRetiredRefundedAndCancellationBillsAreNotCancellable() throws Exception {
        StubInwardSearch stub = new StubInwardSearch(InwardSearch.CancelApprovalState.NOT_REQUIRED);
        BillBhtController controller = controllerWithGate(stub);
        Bill unsaved = new BilledBill();
        Bill zeroId = activeBill(0L);
        Bill retired = activeBill(3L);
        retired.setRetired(true);
        Bill refunded = activeBill(4L);
        refunded.setRefunded(true);
        CancelledBill cancellation = new CancelledBill();
        cancellation.setId(5L);
        Bill cancelAtomic = activeBill(6L);
        cancelAtomic.setBillTypeAtomic(BillTypeAtomic.INWARD_SERVICE_BILL_CANCELLATION);

        assertFalse(controller.hasAnyCancellableBill(
                Arrays.asList(null, unsaved, zeroId, retired, refunded, cancellation, cancelAtomic)));
        assertEquals(0, stub.gateCalls);
    }

    @Test
    public void approvalRequiredStatesWithoutApprovalDisableBatchCancel() throws Exception {
        Map<InwardSearch.CancelApprovalState, Boolean> expected = new EnumMap<>(InwardSearch.CancelApprovalState.class);
        expected.put(InwardSearch.CancelApprovalState.NOT_REQUIRED, true);
        expected.put(InwardSearch.CancelApprovalState.APPROVED, true);
        expected.put(InwardSearch.CancelApprovalState.NO_REQUEST, false);
        expected.put(InwardSearch.CancelApprovalState.PENDING, false);
        expected.put(InwardSearch.CancelApprovalState.UNDER_REVIEW, false);
        expected.put(InwardSearch.CancelApprovalState.OTHER, false);

        for (Map.Entry<InwardSearch.CancelApprovalState, Boolean> entry : expected.entrySet()) {
            StubInwardSearch stub = new StubInwardSearch(entry.getKey());
            BillBhtController controller = controllerWithGate(stub);
            assertEquals(entry.getValue(), controller.hasAnyCancellableBill(Collections.singletonList(activeBill(10L))),
                    "Unexpected cancellable result for state " + entry.getKey());
        }
    }

    @Test
    public void shortCircuitsOnFirstApprovedBillInMixedList() throws Exception {
        StubInwardSearch stub = new StubInwardSearch(InwardSearch.CancelApprovalState.PENDING)
                .withState(2L, InwardSearch.CancelApprovalState.APPROVED)
                .withState(3L, InwardSearch.CancelApprovalState.NO_REQUEST);
        BillBhtController controller = controllerWithGate(stub);

        assertTrue(controller.hasAnyCancellableBill(Arrays.asList(activeBill(1L), activeBill(2L), activeBill(3L))));
        assertEquals(2, stub.gateCalls);
    }
}
