package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.service.pharmacy.TransferIssueNativeSqlService;
import java.lang.reflect.Field;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for #27356: View Request on the Approved Requests list opens the approved
 * bill, and the requester and request date still come from the original request.
 */
class TransferRequestApprovedViewTest {

    private static final String VIEW = "/pharmacy/pharmacy_reprint_transfer_request?faces-redirect=true";

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final Map<Long, Bill> store = new HashMap<>();
    private PharmacyBillSearch search;

    @BeforeEach
    void setUp() throws Exception {
        faces.install();
        search = new PharmacyBillSearch();
        search.setBillFacade(new BillFacade() {
            @Override
            public Bill findWithoutCache(Object id) {
                return store.get(id);
            }
        });
        Field field = PharmacyBillSearch.class.getDeclaredField("transferIssueNativeSqlService");
        field.setAccessible(true);
        field.set(search, new TransferIssueNativeSqlService() {
            @Override
            public Bill loadRequestBillForView(long billId) {
                return store.get(billId);
            }
        });
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    private BilledBill bill(long id, BillTypeAtomic type) {
        BilledBill b = new BilledBill();
        b.setId(id);
        b.setBillTypeAtomic(type);
        b.setCreater(new WebUser());
        b.setCreatedAt(new Date());
        store.put(id, b);
        return b;
    }

    private BilledBill approve(BilledBill original) {
        BilledBill approved = bill(original.getId() + 1, BillTypeAtomic.PHARMACY_TRANSFER_REQUEST);
        original.setForwardReferenceBill(approved);
        original.setReferenceBill(approved);
        approved.setReferenceBill(original);
        return approved;
    }

    private BilledBill original() {
        return bill(10L, BillTypeAtomic.PHARMACY_TRANSFER_REQUEST_PRE);
    }

    @Test
    void opensTheApprovedBillOfThePair() {
        BilledBill approved = approve(original());

        assertEquals(VIEW, search.navigateToViewApprovedTransferRequestByBillId(10L));
        assertSame(approved, search.getBill());
    }

    @Test
    void opensTheOriginalWhenThereIsNoApprovedBill() {
        BilledBill original = original();

        assertEquals(VIEW, search.navigateToViewApprovedTransferRequestByBillId(10L));
        assertSame(original, search.getBill());
    }

    @Test
    void opensTheOriginalWhenTheApprovedBillIsRetired() {
        BilledBill original = original();
        approve(original).setRetired(true);

        search.navigateToViewApprovedTransferRequestByBillId(10L);

        assertSame(original, search.getBill());
    }

    @Test
    void staysOnTheListWhenTheBillIsMissing() {
        assertNull(search.navigateToViewApprovedTransferRequestByBillId(99L));
        assertNull(search.navigateToViewApprovedTransferRequestByBillId(null));
    }

    @Test
    void requesterComesFromTheOriginalRequest() {
        TransferRequestController controller = new TransferRequestController();
        BilledBill original = original();
        BilledBill approved = approve(original);

        assertSame(original, controller.findRequestOriginBill(approved));
        assertSame(original, controller.findRequestOriginBill(original));
        assertNull(controller.findRequestOriginBill(null));
    }

    @Test
    void approvedBillWithoutAnOriginalIsItsOwnOrigin() {
        BilledBill approved = bill(20L, BillTypeAtomic.PHARMACY_TRANSFER_REQUEST);

        assertSame(approved, new TransferRequestController().findRequestOriginBill(approved));
    }

    @Test
    void approvedBillWithAnActiveIssueCannotBeCancelledLikeItsOriginal() {
        BilledBill original = original();
        BilledBill approved = approve(original);
        BilledBill issue = bill(30L, BillTypeAtomic.PHARMACY_ISSUE);
        approved.getForwardReferenceBills().add(issue);

        search.setBill(approved);
        assertFalse(search.isTransferRequestCancellable());
        search.setBill(original);
        assertFalse(search.isTransferRequestCancellable());

        issue.setCancelled(true);
        assertTrue(search.isTransferRequestCancellable());
        search.setBill(approved);
        assertTrue(search.isTransferRequestCancellable());
    }

    @Test
    void approvedBillOfACancelledOriginalCannotBeCancelled() {
        BilledBill original = original();
        BilledBill approved = approve(original);
        original.setCancelled(true);

        search.setBill(approved);

        assertFalse(search.isTransferRequestCancellable());
    }
}
