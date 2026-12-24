package com.divudi.bean.pharmacy;

import com.divudi.bean.common.SessionController;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.facade.BillFacade;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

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
}
