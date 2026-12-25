package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.facade.BillFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The transfer issue cancel page opens with its form, also after an earlier cancel of the same login.
 */
public class TransferIssueCancellationControllerNavigationTest {

    private static void set(Object target, String field, Object value) throws Exception {
        Field f = TransferIssueCancellationController.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    @Test
    public void toCancelAfterAnEarlierCancel_opensTheForm() throws Exception {
        Bill issue = new BilledBill();
        issue.setId(2L);
        issue.getBillItems().add(new BillItem());

        TransferIssueCancellationController page = new TransferIssueCancellationController();
        set(page, "billFacade", new BillFacade() {
            @Override
            public Bill find(Object id) {
                return issue;
            }
        });
        set(page, "sessionController", new SessionController());
        page.setPrintPreview(true);
        set(page, "cancellationReason", "earlier reason");
        page.setOriginalBillId(2L);

        String outcome = page.navigateToCancellationPreviewById();

        assertEquals("/pharmacy/pharmacy_transfer_issue_cancel?faces-redirect=true", outcome);
        assertFalse(page.isPrintPreview());
        assertNull(page.getCancellationReason());
        assertSame(issue, page.getOriginalBill());
    }

    @Test
    public void refusedSelectionOfACancelledIssue_keepsTheChosenOneAndItsDraft() throws Exception {
        Bill cancelled = issue(3L);
        cancelled.setCancelled(true);

        assertRefusedSelectionChangesNothing(cancelled);
    }

    @Test
    public void refusedSelectionOfAReceivedIssue_keepsTheChosenOneAndItsDraft() throws Exception {
        Bill received = issue(3L);
        Bill receipt = new BilledBill();
        receipt.setBillTypeAtomic(BillTypeAtomic.PHARMACY_RECEIVE);
        received.setForwardReferenceBills(new ArrayList<>(Collections.singletonList(receipt)));

        assertRefusedSelectionChangesNothing(received);
    }

    private static Bill issue(Long id) {
        Bill issue = new BilledBill();
        issue.setId(id);
        issue.getBillItems().add(new BillItem());
        return issue;
    }

    private static void assertRefusedSelectionChangesNothing(Bill refused) throws Exception {
        Bill chosen = issue(2L);
        TransferIssueCancellationController page = new TransferIssueCancellationController();
        set(page, "billFacade", new BillFacade() {
            @Override
            public Bill find(Object id) {
                return chosen.getId().equals(id) ? chosen : refused;
            }
        });
        set(page, "sessionController", new SessionController());
        page.setOriginalBillId(2L);
        page.navigateToCancellationPreviewById();
        Bill draft = page.getCancellationBill();
        List<BillItem> draftItems = page.getCancellationBillItems();
        set(page, "cancellationReason", "reason being typed");
        page.setPrintPreview(true);
        page.setOriginalBillId(3L);

        RecordingFacesContext faces = new RecordingFacesContext();
        faces.install();
        try {
            assertEquals("", page.navigateToCancellationPreviewById());
        } finally {
            faces.uninstall();
        }

        assertEquals(1, faces.messages.size());
        assertSame(chosen, page.getOriginalBill());
        assertSame(draft, page.getCancellationBill());
        assertSame(draftItems, page.getCancellationBillItems());
        assertEquals("reason being typed", page.getCancellationReason());
        assertTrue(page.isPrintPreview());
    }
}
