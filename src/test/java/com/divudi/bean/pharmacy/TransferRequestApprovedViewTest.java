package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.service.pharmacy.TransferIssueNativeSqlService;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.faces.context.ExternalContext;
import javax.faces.context.ExternalContextWrapper;
import javax.faces.context.Flash;
import javax.faces.context.FlashWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for #27356: View Request on the Approved Requests list opens the approved
 * bill, and the requester and request date still come from the original request.
 */
class TransferRequestApprovedViewTest {

    private static final String VIEW = "/pharmacy/pharmacy_reprint_transfer_request?faces-redirect=true";

    private final RecordingFacesContext faces = new RecordingFacesContext() {
        private final Flash flash = new FlashWrapper() {
            @Override
            public Flash getWrapped() {
                return null;
            }

            @Override
            public void setKeepMessages(boolean newValue) {
            }
        };

        private final ExternalContext external = new ExternalContextWrapper() {
            @Override
            public ExternalContext getWrapped() {
                return null;
            }

            @Override
            public Flash getFlash() {
                return flash;
            }

            @Override
            public Map<String, String> getRequestParameterMap() {
                return requestParameters;
            }
        };

        @Override
        public ExternalContext getExternalContext() {
            return external;
        }
    };
    private final Map<Long, Bill> store = new HashMap<>();
    private final List<Long> saved = new ArrayList<>();
    private PharmacyBillSearch search;
    private Runnable duringSave = () -> { };

    @BeforeEach
    void setUp() throws Exception {
        faces.install();
        search = new PharmacyBillSearch();
        search.setBillFacade(new BillFacade() {
            @Override
            public Bill findWithoutCache(Object id) {
                return store.get(id);
            }

            @Override
            public void create(Bill entity) {
                entity.setId(1000L);
                store.put(entity.getId(), entity);
            }

            @Override
            public void edit(Bill entity) {
                duringSave.run();
                saved.add(entity.getId());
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
    void theItemTableShowsTheBillItemQuantity() throws Exception {
        // The approval copies only the bill item, so the pharmaceutical quantity of an approved request is zero.
        String page = new String(Files.readAllBytes(Paths.get(
                "src/main/webapp/pharmacy/pharmacy_reprint_transfer_request.xhtml")), StandardCharsets.UTF_8)
                .replaceAll("(?s)<!--.*?-->", "");

        assertTrue(page.contains("#{bip.qty}"));
        assertFalse(page.contains("bip.pharmaceuticalBillItem.qty"));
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

    @Test
    void interruptedApprovalOpensTheOriginal() {
        BilledBill original = original();
        BilledBill approved = approve(original);

        approved.setReferenceBill(null);
        search.navigateToViewApprovedTransferRequestByBillId(10L);
        assertSame(original, search.getBill());

        approved.setReferenceBill(bill(50L, BillTypeAtomic.PHARMACY_TRANSFER_REQUEST_PRE));
        search.navigateToViewApprovedTransferRequestByBillId(10L);
        assertSame(original, search.getBill());
    }

    @Test
    void cancellingFromTheApprovedViewSavesTheOriginalFirst() throws Exception {
        BilledBill original = original();
        BilledBill approved = approve(original);

        cancel(approved);

        assertEquals(Arrays.asList(10L, 11L), saved);
        assertBothCancelledTogether(original, approved);
        assertSame(original, original.getCancelledBill().getBilledBill());
        assertSame(approved, original.getCancelledBill().getReferenceBill());
        assertSame(approved, search.getBill());
    }

    @Test
    void cancellingFromTheOriginalViewSavesTheOriginalFirst() throws Exception {
        BilledBill original = original();
        BilledBill approved = approve(original);

        cancel(original);

        assertEquals(Arrays.asList(10L, 11L), saved);
        assertBothCancelledTogether(original, approved);
        assertSame(original, original.getCancelledBill().getBilledBill());
        assertSame(original, search.getBill());
    }

    @Test
    void aFailedSaveKeepsTheApprovedBillOnThePage() {
        BilledBill approved = approve(original());
        duringSave = () -> {
            throw new IllegalStateException("The save failed");
        };

        assertThrows(IllegalStateException.class, () -> cancel(approved));

        assertSame(approved, search.getBill());
    }

    @Test
    void aBillThatIsOpenedDuringTheSaveStaysOpen() throws Exception {
        BilledBill approved = approve(original());
        BilledBill openedLater = bill(20L, BillTypeAtomic.PHARMACY_TRANSFER_REQUEST);
        duringSave = () -> search.setBill(openedLater);

        cancel(approved);

        assertSame(openedLater, search.getBill());
    }

    private void assertBothCancelledTogether(Bill original, Bill approved) {
        assertTrue(original.isCancelled());
        assertTrue(approved.isCancelled());
        assertSame(original.getCancelledBill(), approved.getCancelledBill());
    }

    private void cancel(Bill shown) throws Exception {
        Department department = new Department();
        department.setId(1L);
        WebUser user = new WebUser();
        user.setId(2L);
        search.setSessionController(new SessionController() {
            @Override
            public Department getDepartment() {
                return department;
            }

            @Override
            public WebUser getLoggedUser() {
                return user;
            }
        });
        search.setWebUserController(new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return true;
            }
        });
        inject("configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public String getLongTextValueByKey(String key, String defaultValue) {
                return "C-TRQ";
            }
        });
        inject("billNumberBean", new BillNumberGenerator() {
            @Override
            public String departmentBillNumberGeneratorYearly(Department dep, BillTypeAtomic type) {
                return "C-TRQ-001";
            }
        });
        search.setBill(shown);
        search.setComment("Requested by mistake");

        assertEquals("/pharmacy/pharmacy_transfer_request_list?faces-redirect=true",
                search.cancelPharmacyTransferRequestBill());
    }

    private void inject(String name, Object value) throws Exception {
        Field field = PharmacyBillSearch.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(search, value);
    }
}
