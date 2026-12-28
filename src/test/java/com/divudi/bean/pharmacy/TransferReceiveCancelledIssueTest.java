package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.dto.TransferReceiveItemRowDto;
import com.divudi.core.entity.BilledBill;
import com.divudi.service.pharmacy.TransferReceiveNativeSqlService;
import java.lang.reflect.Field;
import java.util.Collections;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The Transfer Receive pages refuse a cancelled issue. All data is synthetic.
 */
class TransferReceiveCancelledIssueTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();

    @BeforeEach
    void setUp() {
        faces.install();
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static TransferReceiveNativeSqlController page() throws Exception {
        TransferReceiveNativeSqlController page = new TransferReceiveNativeSqlController();
        set(page, "transferReceiveNativeSqlService", new TransferReceiveNativeSqlService() {
            @Override
            public boolean isIssueCancelled(long issuedBillId) {
                return true;
            }
        });
        set(page, "sessionController", new SessionController());
        set(page, "webUserController", new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return true;
            }
        });
        BilledBill issue = new BilledBill();
        issue.setId(5L);
        page.setIssuedBill(issue);
        return page;
    }

    @Test
    void receivePageDoesNotOpen() throws Exception {
        assertNull(page().navigateToReceiveRequestNative());
        assertEquals(Collections.singletonList(TransferReceiveNativeSqlService.ISSUE_CANCELLED_MESSAGE),
                faces.messages);
    }

    @Test
    void openPageCannotSettle() throws Exception {
        TransferReceiveNativeSqlController page = page();
        page.setItemRowList(Collections.singletonList(new TransferReceiveItemRowDto()));

        page.settle();

        assertFalse(page.isPrintPreview());
        assertEquals(Collections.singletonList(TransferReceiveNativeSqlService.ISSUE_CANCELLED_MESSAGE),
                faces.messages);
    }
}
