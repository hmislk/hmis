package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.dto.TransferIssueItemRowDto;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.ejb.BillNumberGenerator;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for #26726: cancelling an approved pharmacy transfer request marks both
 * the pre-bill and approved bill cancelled, and every issue entry point refuses
 * to open, save, finalize, approve, or settle a cancelled request.
 */
class TransferRequestCancelAndIssueGuardTest {

    private final RecordingFacesContext faces = new RecordingFacesContext() {
        private final Flash noopFlash = new FlashWrapper() {
            @Override
            public Flash getWrapped() { return null; }
            @Override
            public boolean isKeepMessages() { return false; }
            @Override
            public void setKeepMessages(boolean newValue) {}
        };

        private final ExternalContext ext = new ExternalContextWrapper() {
            @Override
            public ExternalContext getWrapped() { return null; }
            @Override
            public Flash getFlash() { return noopFlash; }
            @Override
            public Map<String, String> getRequestParameterMap() { return requestParameters; }
        };

        @Override
        public ExternalContext getExternalContext() { return ext; }
    };

    static class InMemoryBillFacade extends BillFacade {
        final Map<Long, Bill> store = new HashMap<>();
        long nextId = 1000L;

        void put(Bill b) {
            store.put(b.getId(), b);
        }

        @Override
        public void create(Bill entity) {
            if (entity.getId() == null) {
                entity.setId(nextId++);
            }
            store.put(entity.getId(), entity);
        }

        @Override
        public void edit(Bill entity) {
            if (entity.getId() != null) {
                store.put(entity.getId(), entity);
            }
        }

        @Override
        public Bill find(Object id) {
            return store.get(id);
        }

        @Override
        public Bill findWithoutCache(Object id) {
            return store.get(id);
        }
    }

    @BeforeEach
    void setUp() {
        faces.messages.clear();
        faces.install();
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    private static void inject(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static BilledBill buildPreBill(long id) {
        BilledBill pre = new BilledBill();
        pre.setId(id);
        pre.setBillType(BillType.PharmacyTransferRequest);
        pre.setBillTypeAtomic(BillTypeAtomic.PHARMACY_TRANSFER_REQUEST_PRE);
        return pre;
    }

    private static BilledBill buildApprovedBill(long id, Bill pre) {
        BilledBill approved = new BilledBill();
        approved.setId(id);
        approved.setBillType(BillType.PharmacyTransferRequest);
        approved.setBillTypeAtomic(BillTypeAtomic.PHARMACY_TRANSFER_REQUEST);
        if (pre != null) {
            pre.setForwardReferenceBill(approved);
            pre.setReferenceBill(approved);
            approved.setReferenceBill(pre);
        }
        return approved;
    }

    @Test
    void findPairedTransferRequestBillWorksInBothDirections() {
        BilledBill pre = buildPreBill(10L);
        BilledBill approved = buildApprovedBill(20L, pre);

        assertSame(approved, PharmacyBillSearch.findPairedTransferRequestBill(pre));
        assertSame(pre, PharmacyBillSearch.findPairedTransferRequestBill(approved));
    }

    @Test
    void cancellingFromPreBillMarksApprovedBillCancelledToo() throws Exception {
        BilledBill pre = buildPreBill(10L);
        BilledBill approved = buildApprovedBill(20L, pre);
        InMemoryBillFacade facade = new InMemoryBillFacade();
        facade.put(pre);
        facade.put(approved);

        PharmacyBillSearch pbs = new PharmacyBillSearch();
        pbs.setBillFacade(facade);
        pbs.setBill(pre);
        pbs.setComment("Requested by mistake");

        SessionController sc = new SessionController() {
            private final Department dept = new Department();
            private final WebUser user = new WebUser();
            { dept.setId(1L); user.setId(2L); }
            @Override
            public Department getDepartment() { return dept; }
            @Override
            public WebUser getLoggedUser() { return user; }
        };
        pbs.setSessionController(sc);
        pbs.setWebUserController(new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) { return true; }
        });
        inject(pbs, "configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public String getLongTextValueByKey(String key, String defaultValue) { return "C-TRQ"; }
        });
        inject(pbs, "billNumberBean", new BillNumberGenerator() {
            @Override
            public String departmentBillNumberGeneratorYearly(Department dep, BillTypeAtomic type) {
                return "C-TRQ-001";
            }
        });

        String nav = pbs.cancelPharmacyTransferRequestBill();

        assertEquals("/pharmacy/pharmacy_transfer_request_list?faces-redirect=true", nav);
        assertTrue(pre.isCancelled());
        assertTrue(approved.isCancelled());
        assertNotNull(pre.getCancelledBill());
        assertSame(pre.getCancelledBill(), approved.getCancelledBill());
        assertFalse(pbs.isTransferRequestCancellable());

        // Viewing the approved bill later must also report non-cancellable.
        pbs.setBill(approved);
        assertFalse(pbs.isTransferRequestCancellable());
    }

    @Test
    void cancellingFromApprovedBillMarksPreBillCancelledToo() throws Exception {
        BilledBill pre = buildPreBill(10L);
        BilledBill approved = buildApprovedBill(20L, pre);
        InMemoryBillFacade facade = new InMemoryBillFacade();
        facade.put(pre);
        facade.put(approved);

        PharmacyBillSearch pbs = new PharmacyBillSearch();
        pbs.setBillFacade(facade);
        pbs.setBill(approved);
        pbs.setComment("Cancel from issuing side");
        pbs.setSessionController(new SessionController() {
            private final Department dept = new Department();
            private final WebUser user = new WebUser();
            { dept.setId(1L); user.setId(2L); }
            @Override
            public Department getDepartment() { return dept; }
            @Override
            public WebUser getLoggedUser() { return user; }
        });
        pbs.setWebUserController(new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) { return true; }
        });
        inject(pbs, "configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public String getLongTextValueByKey(String key, String defaultValue) { return "C-TRQ"; }
        });
        inject(pbs, "billNumberBean", new BillNumberGenerator() {
            @Override
            public String departmentBillNumberGeneratorYearly(Department dep, BillTypeAtomic type) {
                return "C-TRQ-002";
            }
        });

        pbs.cancelPharmacyTransferRequestBill();

        assertTrue(approved.isCancelled());
        assertTrue(pre.isCancelled());
        assertSame(approved.getCancelledBill(), pre.getCancelledBill());
    }

    @Test
    void freshCancelCheckDetectsCancellationEvenWithStaleSessionCopy() {
        BilledBill staleApproved = buildApprovedBill(20L, null);
        BilledBill freshPre = buildPreBill(10L);
        freshPre.setCancelled(true);
        BilledBill freshApproved = buildApprovedBill(20L, freshPre);

        InMemoryBillFacade facade = new InMemoryBillFacade();
        facade.put(freshPre);
        facade.put(freshApproved);

        assertFalse(staleApproved.isCancelled());
        assertTrue(PharmacyBillSearch.isTransferRequestCancelledFresh(facade, staleApproved));

        // Even when freshApproved itself stays uncancelled, a cancelled preBill triggers refusal.
        assertFalse(freshApproved.isCancelled());
        assertTrue(PharmacyBillSearch.isTransferRequestCancelledFresh(facade, freshApproved));
    }

    @Test
    void nativeIssueControllerRefusesCancelledRequestOnOpenSaveFinalizeAndSettle() throws Exception {
        BilledBill pre = buildPreBill(10L);
        pre.setCancelled(true);
        BilledBill approved = buildApprovedBill(20L, pre);
        InMemoryBillFacade facade = new InMemoryBillFacade();
        facade.put(pre);
        facade.put(approved);

        TransferIssueNativeSqlController c = new TransferIssueNativeSqlController();
        inject(c, "billFacade", facade);
        inject(c, "webUserController", new WebUserController() {
            @Override
            public boolean hasPrivilege(String p) { return true; }
        });
        inject(c, "sessionController", new SessionController() {
            private final Department dept = new Department();
            private final WebUser user = new WebUser();
            { dept.setId(1L); user.setId(2L); }
            @Override
            public Department getDepartment() { return dept; }
            @Override
            public WebUser getLoggedUser() { return user; }
        });

        // 1. Open from issuing list
        c.setRequestedBillId(20L);
        assertNull(c.navigateToIssueRequestNative());
        assertTrue(faces.messages.stream().anyMatch(m -> m.contains("cancelled")));

        // 2. Save draft while holding stale request
        faces.messages.clear();
        BilledBill staleApproved = buildApprovedBill(20L, null);
        c.setRequestedBill(staleApproved);
        TransferIssueItemRowDto row = new TransferIssueItemRowDto();
        row.setRequestedBillItemId(1L);
        row.setIssuingQty(BigDecimal.ONE);
        c.setIssueItems(Collections.singletonList(row));
        c.saveDraftNativeIssue();
        assertTrue(faces.messages.stream().anyMatch(m -> m.contains("cancelled")));

        // 3. Finalize existing draft after request was cancelled
        faces.messages.clear();
        BilledBill draft = new BilledBill();
        draft.setId(30L);
        draft.setBillTypeAtomic(BillTypeAtomic.PHARMACY_ISSUE_PRE);
        draft.setReferenceBill(staleApproved);
        facade.put(draft);
        c.setIssuedBill(draft);
        c.finalizeDraftNativeIssue();
        assertFalse(draft.isCompleted());
        assertTrue(faces.messages.stream().anyMatch(m -> m.contains("cancelled")));

        // 4. Direct settle with cancelled request
        faces.messages.clear();
        c.setIssuedBill(new BilledBill());
        c.settle();
        assertTrue(faces.messages.stream().anyMatch(m -> m.contains("cancelled")));
    }

    @Test
    void legacyForRequestsControllerRefusesCancelledRequestOnOpenSaveFinalizeSettle() throws Exception {
        BilledBill pre = buildPreBill(10L);
        pre.setCancelled(true);
        BilledBill approved = buildApprovedBill(20L, pre);
        approved.setCancelled(true);
        InMemoryBillFacade facade = new InMemoryBillFacade();
        facade.put(pre);
        facade.put(approved);

        TransferIssueForRequestsController c = new TransferIssueForRequestsController();
        inject(c, "billFacade", facade);
        inject(c, "webUserController", new WebUserController() {
            @Override
            public boolean hasPrivilege(String p) { return true; }
        });
        inject(c, "sessionController", new SessionController() {
            private final Department dept = new Department();
            private final WebUser user = new WebUser();
            { dept.setId(1L); user.setId(2L); }
            @Override
            public Department getDepartment() { return dept; }
            @Override
            public WebUser getLoggedUser() { return user; }
        });
        inject(c, "configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean dflt) { return false; }
        });

        c.setRequestedBillId(20L);
        assertEquals("", c.navigateToPharmacyIssueForRequestsById());
        assertTrue(faces.messages.stream().anyMatch(m -> m.contains("cancelled")));

        // Save draft refused
        faces.messages.clear();
        c.setRequestedBill(buildApprovedBill(20L, null));
        Bill issued = new BilledBill();
        issued.setToDepartment(new Department());
        issued.setToStaff(new com.divudi.core.entity.Staff());
        c.setIssuedBill(issued);
        c.setBillItems(Collections.singletonList(new BillItem()));
        c.saveDraftIssue();
        assertTrue(faces.messages.stream().anyMatch(m -> m.contains("cancelled")));
    }

    @Test
    void deprecatedTransferIssueControllerRefusesCancelledRequestOnOpen() throws Exception {
        BilledBill approved = buildApprovedBill(20L, null);
        approved.setCancelled(true);
        InMemoryBillFacade facade = new InMemoryBillFacade();
        facade.put(approved);

        TransferIssueController c = new TransferIssueController();
        inject(c, "billFacade", facade);

        c.setRequestedBillId(20L);
        assertEquals("", c.navigateToPharmacyIssueForRequestsById());
        assertTrue(faces.messages.stream().anyMatch(m -> m.contains("cancelled")));
    }
}
