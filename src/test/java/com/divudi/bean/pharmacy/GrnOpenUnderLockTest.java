package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Request;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.service.pharmacy.GrnApprovalException;
import com.divudi.service.pharmacy.GrnReviewService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.faces.application.Application;
import javax.faces.application.ApplicationWrapper;
import javax.faces.application.NavigationHandler;
import javax.faces.context.ExternalContext;
import javax.faces.context.ExternalContextWrapper;
import javax.faces.context.FacesContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The GRN costing controllers are session scoped. A second tab must not change
 * the open GRN while an action runs, and an action of an old page must write
 * nothing (#27626). No container.
 */
class GrnOpenUnderLockTest {

    private static final long WAIT_MILLIS = 10_000;

    private static final class Faces extends RecordingFacesContext {

        private final List<String> navigations = new ArrayList<>();
        private final Map<String, Object> session = new HashMap<>();

        @Override
        public ExternalContext getExternalContext() {
            ExternalContext base = super.getExternalContext();
            return new ExternalContextWrapper() {
                @Override
                public ExternalContext getWrapped() {
                    return base;
                }

                @Override
                public Map<String, Object> getSessionMap() {
                    return session;
                }
            };
        }

        @Override
        public Application getApplication() {
            return new ApplicationWrapper() {
                @Override
                public Application getWrapped() {
                    return null;
                }

                @Override
                public NavigationHandler getNavigationHandler() {
                    return new NavigationHandler() {
                        @Override
                        public void handleNavigation(FacesContext context, String from, String outcome) {
                            navigations.add(outcome);
                        }
                    };
                }
            };
        }
    }

    /** Records each write, and runs none of them. */
    private static final class RecordingReviewService extends GrnReviewService {

        private final List<String> writes = new ArrayList<>();
        private Reads reads = new Reads();

        @Override
        public void writeNewGrn(Runnable w) {
            writes.add("writeNewGrn");
        }

        @Override
        public void writeOpenGrn(long billId, boolean completed, Date completedAt, long sendBackId,
                boolean mustBeUnapproved, Runnable w) {
            writes.add("writeOpenGrn");
        }

        @Override
        public void removeLines(long billId, List<Long> ids, long userId, long sendBackId) {
            writes.add("removeLines");
            throw new GrnApprovalException("stop");
        }

        @Override
        public void removeAndDetachLines(long billId, List<Long> ids, long userId, long sendBackId) {
            writes.add("removeLines");
            throw new GrnApprovalException("stop");
        }

        @Override
        public void reject(long billId, long userId, String reason, boolean finalized, Date completedAt,
                long sendBackId) {
            writes.add("reject");
            throw new GrnApprovalException("stop");
        }

        @Override
        public void sendBack(long billId, long userId, String reason, Long institutionId, Long departmentId,
                Date completedAt, long sendBackId) {
            writes.add("sendBack");
            throw new GrnApprovalException("stop");
        }

        @Override
        public long latestSendBackId(long billId) {
            return 0;
        }

        @Override
        public Request findLatestSendBack(long billId) {
            reads.add("sendBack");
            return null;
        }
    }

    /** The order of the reads, and whether the controller was locked. */
    private static final class Reads {

        private final List<String> log = new ArrayList<>();
        private Object lock;

        private void add(String read) {
            log.add(lock != null && Thread.holdsLock(lock) ? read + " locked" : read);
        }
    }

    private static final class OpenBillFacade extends BillFacade {

        private final Map<Object, Bill> rows = new HashMap<>();
        private Reads reads = new Reads();

        @Override
        public Bill findWithoutCache(Object id) {
            reads.add("bill");
            return rows.get(id);
        }
    }

    private static final class NoLinesFacade extends BillItemFacade {

        @Override
        public List<BillItem> findByJpql(String jpql, Map<String, Object> params) {
            return new ArrayList<>();
        }
    }

    private interface Action {

        void run();
    }

    /** One controller with the stubs that its actions reach. */
    private static final class Rig {

        private final RecordingReviewService review = new RecordingReviewService();
        private final OpenBillFacade billFacade = new OpenBillFacade();
        private Object controller;
        private String tokenParameter;
        private final Map<String, Action> actions = new java.util.LinkedHashMap<>();
        private java.util.function.Supplier<String> token;
        private java.util.function.Supplier<Bill> openBill;
        private java.util.function.Function<Long, String> open;

        private void row(Bill bill) {
            billFacade.rows.put(bill.getId(), bill);
        }

        private void recordReads(Reads reads) {
            reads.lock = controller;
            review.reads = reads;
            billFacade.reads = reads;
        }
    }

    private static void set(Object target, String name, Object value) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static SessionController session() {
        return new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                WebUser u = new WebUser();
                u.setId(1L);
                return u;
            }

            @Override
            public Department getDepartment() {
                Department d = new Department();
                d.setId(2L);
                return d;
            }

            @Override
            public Institution getInstitution() {
                Institution i = new Institution();
                i.setId(3L);
                return i;
            }
        };
    }

    private static WebUserController allPrivileges() {
        return new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return true;
            }
        };
    }

    private static ConfigOptionApplicationController defaultOptions() {
        return new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return defaultValue;
            }
        };
    }

    private static Bill savedGrn(long id, boolean completed) {
        Bill b = new BilledBill();
        b.setId(id);
        b.setBillTypeAtomic(BillTypeAtomic.PHARMACY_GRN_PRE);
        b.setBillItems(new ArrayList<>());
        b.setBillExpenses(new ArrayList<>());
        b.setCompleted(completed);
        return b;
    }

    private static BillItem line(long id) {
        BillItem bi = new BillItem();
        bi.setId(id);
        return bi;
    }

    private static Rig nativeRig() {
        Rig rig = new Rig();
        GrnCostingNativeSqlController c = new GrnCostingNativeSqlController();
        GrnCostingController legacy = (GrnCostingController) legacyRig().controller;
        set(legacy, "billFacade", rig.billFacade);
        set(c, "billFacade", rig.billFacade);
        set(c, "billItemFacade", new NoLinesFacade());
        set(c, "grnReviewService", rig.review);
        set(c, "sessionController", session());
        set(c, "webUserController", allPrivileges());
        set(c, "configOptionApplicationController", defaultOptions());
        set(c, "grnCostingController", legacy);
        rig.controller = c;
        rig.tokenParameter = "shownGrnTokenNative";
        rig.token = c::getPageToken;
        rig.openBill = c::getCurrentGrnBillPre;
        rig.open = c::openSavedGrn;
        rig.actions.put("save", c::requestWithSaveApprove);
        rig.actions.put("finalize", c::finalizeGrnWithSaveApprove);
        rig.actions.put("approve", c::approveGrnWithSaveApprove);
        rig.actions.put("reject", c::rejectGrn);
        rig.actions.put("sendBack", c::sendBackGrn);
        rig.actions.put("removeItem", () -> {
            BillItem bi = line(11L);
            c.getBillItems().add(bi);
            c.removeItem(bi);
        });
        rig.actions.put("removeSelected", () -> {
            c.setSelectedBillItems(new ArrayList<>(Collections.singletonList(line(11L))));
            c.removeSelected();
        });
        rig.actions.put("removeExpense", () -> c.removeExpense(line(12L)));
        rig.actions.put("legacyView", c::navigateToLegacyView);
        return rig;
    }

    private static Rig legacyRig() {
        Rig rig = new Rig();
        GrnCostingController c = new GrnCostingController();
        set(c, "billFacade", rig.billFacade);
        set(c, "billItemFacade", new NoLinesFacade());
        set(c, "grnReviewService", rig.review);
        set(c, "sessionController", session());
        set(c, "webUserController", allPrivileges());
        set(c, "configOptionApplicationController", defaultOptions());
        rig.controller = c;
        rig.tokenParameter = "shownGrnTokenLegacy";
        rig.token = c::getPageToken;
        rig.openBill = c::getCurrentGrnBillPre;
        rig.open = c::openSavedGrn;
        rig.actions.put("save", c::requestWithSaveApprove);
        rig.actions.put("finalize", c::finalizeGrnWithSaveApprove);
        rig.actions.put("approve", c::approveGrnWithSaveApprove);
        rig.actions.put("reject", c::rejectGrn);
        rig.actions.put("sendBack", c::sendBackGrn);
        rig.actions.put("removeItem", () -> {
            BillItem bi = line(11L);
            c.getBillItems().add(bi);
            c.removeItem(bi);
        });
        rig.actions.put("removeSelected", () -> {
            c.setSelectedBillItems(new ArrayList<>(Collections.singletonList(line(11L))));
            c.removeSelected();
        });
        rig.actions.put("removeExpense", () -> c.removeExpense(line(12L)));
        rig.actions.put("addExpense", c::addExpense);
        rig.actions.put("updateExpenseCosting", () -> c.updateExpenseCosting(line(12L)));
        return rig;
    }

    /** Opens a saved GRN and gives the review actions what they need. */
    private static void openForAction(Rig rig, String action) {
        Bill grn = savedGrn(7L, "sendBack".equals(action));
        rig.row(grn);
        rig.open.apply(7L);
        if (rig.controller instanceof GrnCostingController) {
            ((GrnCostingController) rig.controller).setReviewReason("wrong rate");
        } else {
            ((GrnCostingNativeSqlController) rig.controller).setReviewReason("wrong rate");
        }
    }

    @AfterEach
    void clearFaces() {
        new Faces().uninstall();
    }

    private static List<Rig> rigs() {
        return Arrays.asList(nativeRig(), legacyRig());
    }

    @TestFactory
    List<DynamicTest> oldTokenWritesNothing() {
        return forEachAction("old token", (rig, name) -> {
            Faces faces = new Faces();
            faces.install();
            openForAction(rig, name);
            faces.requestParameters.put(rig.tokenParameter, "token-of-another-grn");

            rig.actions.get(name).run();

            assertEquals(Collections.emptyList(), rig.review.writes);
            assertEquals(Collections.emptyList(), faces.messages);
            assertEquals(1, faces.navigations.size());
            assertTrue(faces.navigations.get(0).startsWith("/pharmacy/pharmacy_purchase_order_list_for_recieve_dto"));
        });
    }

    @TestFactory
    List<DynamicTest> currentTokenContinues() {
        return forEachAction("current token", (rig, name) -> {
            Faces faces = new Faces();
            faces.install();
            openForAction(rig, name);
            faces.requestParameters.put(rig.tokenParameter, rig.token.get());
            assertContinues(rig, name, faces);
        });
    }

    @TestFactory
    List<DynamicTest> absentTokenContinues() {
        return forEachAction("absent token", (rig, name) -> {
            Faces faces = new Faces();
            faces.install();
            openForAction(rig, name);
            assertContinues(rig, name, faces);
        });
    }

    private static void assertContinues(Rig rig, String name, Faces faces) {
        String before = rig.token.get();

        rig.actions.get(name).run();

        assertEquals(Collections.emptyList(), faces.navigations);
        if ("legacyView".equals(name)) {
            // The native page is left behind.
            assertFalse(before.equals(rig.token.get()));
        } else {
            assertFalse(rig.review.writes.isEmpty() && faces.messages.isEmpty(), "the action did nothing");
        }
    }

    private interface ActionCheck {

        void check(Rig rig, String action) throws Exception;
    }

    private List<DynamicTest> forEachAction(String label, ActionCheck check) {
        List<DynamicTest> tests = new ArrayList<>();
        for (Rig shape : rigs()) {
            boolean isNative = shape.controller instanceof GrnCostingNativeSqlController;
            for (String action : shape.actions.keySet()) {
                tests.add(DynamicTest.dynamicTest((isNative ? "native " : "legacy ") + action + ", " + label,
                        () -> check.check(isNative ? nativeRig() : legacyRig(), action)));
            }
        }
        return tests;
    }

    /** True when the thread waits for a monitor; false if it ends first. */
    private static boolean waitsForLock(Thread thread) {
        long end = System.currentTimeMillis() + WAIT_MILLIS;
        while (System.currentTimeMillis() < end) {
            Thread.State state = thread.getState();
            if (state == Thread.State.BLOCKED) {
                return true;
            }
            if (state == Thread.State.TERMINATED) {
                return false;
            }
            Thread.yield();
        }
        return false;
    }

    private static void assertOpenWaits(Rig rig) throws InterruptedException {
        Bill first = savedGrn(7L, false);
        Bill second = savedGrn(8L, false);
        rig.row(first);
        rig.row(second);
        rig.open.apply(7L);
        Thread opener = new Thread(() -> rig.open.apply(8L));
        synchronized (rig.controller) {
            opener.start();
            assertTrue(waitsForLock(opener), "the second GRN was opened during the action");
            assertSame(first, rig.openBill.get());
        }
        opener.join(WAIT_MILLIS);
        assertSame(second, rig.openBill.get());
    }

    @Test
    void nativeOpenWaitsForTheRunningAction() throws Exception {
        assertOpenWaits(nativeRig());
    }

    @Test
    void legacyOpenWaitsForTheRunningAction() throws Exception {
        assertOpenWaits(legacyRig());
    }

    /**
     * The token is current when the request starts, and another GRN is opened
     * while the action waits for the lock.
     */
    private static void assertQueuedActionWritesNothing(Rig rig) throws InterruptedException {
        openForAction(rig, "save");
        String shown = rig.token.get();
        Faces faces = new Faces();
        faces.requestParameters.put(rig.tokenParameter, shown);
        Thread save = new Thread(() -> {
            faces.install();
            rig.actions.get("save").run();
        });
        Bill other = savedGrn(8L, false);
        synchronized (rig.controller) {
            save.start();
            assertTrue(waitsForLock(save));
            rig.row(other);
            rig.open.apply(8L);
        }
        save.join(WAIT_MILLIS);

        assertEquals(Collections.emptyList(), rig.review.writes);
        assertEquals(1, faces.navigations.size());
        assertNotSame(shown, rig.token.get());
    }

    /** A GRN opened while the Save of the same GRN runs. */
    private static void assertReopenReadsTheSavedHeader(Rig rig) throws InterruptedException {
        Bill before = savedGrn(7L, false);
        before.setInvoiceNumber("before the save");
        rig.row(before);
        rig.open.apply(7L);
        Bill saved = savedGrn(7L, false);
        saved.setInvoiceNumber("saved");
        Thread reopen = new Thread(() -> rig.open.apply(7L));
        synchronized (rig.controller) {
            reopen.start();
            assertTrue(waitsForLock(reopen));
            rig.row(saved);
        }
        reopen.join(WAIT_MILLIS);

        assertEquals("saved", rig.openBill.get().getInvoiceNumber());
    }

    @Test
    void nativeReopenDuringSaveReadsTheSavedHeader() throws Exception {
        assertReopenReadsTheSavedHeader(nativeRig());
    }

    @Test
    void legacyReopenDuringSaveReadsTheSavedHeader() throws Exception {
        assertReopenReadsTheSavedHeader(legacyRig());
    }

    private static Bill rejected() {
        Bill b = savedGrn(8L, false);
        b.setRetired(true);
        return b;
    }

    private static Bill approved() {
        Bill b = savedGrn(8L, true);
        b.setBillTypeAtomic(BillTypeAtomic.PHARMACY_GRN);
        return b;
    }

    /** The second GRN changes while its open waits for the lock. */
    private static void assertRefusedAfterTheWait(Rig rig, Bill changed, String message)
            throws InterruptedException {
        Bill first = savedGrn(7L, false);
        rig.row(first);
        rig.row(savedGrn(8L, false));
        rig.open.apply(7L);
        String token = rig.token.get();
        Faces faces = new Faces();
        List<String> results = new ArrayList<>();
        Thread opener = new Thread(() -> {
            faces.install();
            results.add(rig.open.apply(8L));
        });
        synchronized (rig.controller) {
            opener.start();
            assertTrue(waitsForLock(opener));
            if (changed == null) {
                rig.billFacade.rows.remove(8L);
            } else {
                rig.row(changed);
            }
        }
        opener.join(WAIT_MILLIS);

        assertEquals(Collections.singletonList((String) null), results);
        assertEquals(Collections.singletonList(message), faces.messages);
        assertSame(first, rig.openBill.get());
        assertEquals(token, rig.token.get());
    }

    @TestFactory
    List<DynamicTest> changedGrnIsRefusedAfterTheWait() {
        List<DynamicTest> tests = new ArrayList<>();
        for (boolean isNative : new boolean[]{true, false}) {
            String label = isNative ? "native " : "legacy ";
            tests.add(DynamicTest.dynamicTest(label + "rejected", () -> assertRefusedAfterTheWait(
                    isNative ? nativeRig() : legacyRig(), rejected(), "This GRN was rejected")));
            tests.add(DynamicTest.dynamicTest(label + "approved", () -> assertRefusedAfterTheWait(
                    isNative ? nativeRig() : legacyRig(), approved(), "Selected bill is not a saved GRN (PRE).")));
            tests.add(DynamicTest.dynamicTest(label + "missing", () -> assertRefusedAfterTheWait(
                    isNative ? nativeRig() : legacyRig(), null, "Bill not found")));
        }
        return tests;
    }

    private static void assertReadOrder(Rig rig) {
        rig.row(savedGrn(7L, false));
        Reads reads = new Reads();
        rig.recordReads(reads);

        rig.open.apply(7L);

        assertEquals(Arrays.asList("sendBack locked", "bill locked"), reads.log);
    }

    @Test
    void nativeReadsTheSendBackBeforeTheBillUnderTheLock() {
        assertReadOrder(nativeRig());
    }

    @Test
    void legacyReadsTheSendBackBeforeTheBillUnderTheLock() {
        assertReadOrder(legacyRig());
    }

    @Test
    void legacyViewStillShowsAnApprovedGrn() throws Exception {
        Rig rig = nativeRig();
        openForAction(rig, "legacyView");
        Bill approved = approved();
        approved.setId(7L);
        rig.row(approved);
        Field field = GrnCostingNativeSqlController.class.getDeclaredField("grnCostingController");
        field.setAccessible(true);
        GrnCostingController legacy = (GrnCostingController) field.get(rig.controller);

        rig.actions.get("legacyView").run();

        assertSame(approved, legacy.getCurrentGrnBillPre());
    }

    /**
     * The submitted values of the old page can be in the open copy of the other
     * GRN before the action is refused.
     */
    private static void assertRefusedActionDropsTheOpenCopy(Rig rig, String action) {
        openForAction(rig, action);
        String shownByFirstPage = rig.token.get();
        Bill other = savedGrn(8L, false);
        rig.row(other);
        rig.open.apply(8L);
        String shownBySecondPage = rig.token.get();
        // What the model update of the first page's request does.
        rig.openBill.get().setInvoiceNumber("typed for the first GRN");
        Faces faces = new Faces();
        faces.install();
        faces.requestParameters.put(rig.tokenParameter, shownByFirstPage);

        rig.actions.get(action).run();

        assertNotSame(other, rig.openBill.get());
        assertEquals(null, rig.openBill.get().getInvoiceNumber());

        faces.requestParameters.put(rig.tokenParameter, shownBySecondPage);
        rig.actions.get("save").run();

        assertEquals(Collections.emptyList(), rig.review.writes);
    }

    @TestFactory
    List<DynamicTest> refusedActionDropsTheOpenCopy() {
        return forEachAction("drops the open copy",
                (rig, name) -> assertRefusedActionDropsTheOpenCopy(rig, name));
    }

    @Test
    void nativeQueuedSaveWritesNothingAfterAnotherGrnOpened() throws Exception {
        assertQueuedActionWritesNothing(nativeRig());
    }

    @Test
    void legacyQueuedSaveWritesNothingAfterAnotherGrnOpened() throws Exception {
        assertQueuedActionWritesNothing(legacyRig());
    }

    @Test
    void legacyViewDoesNotHoldTheNativeLockWhileItWaitsForTheLegacyLock() throws Exception {
        Rig rig = nativeRig();
        openForAction(rig, "legacyView");
        Field field = GrnCostingNativeSqlController.class.getDeclaredField("grnCostingController");
        field.setAccessible(true);
        Object legacy = field.get(rig.controller);
        Thread view = new Thread(() -> rig.actions.get("legacyView").run());
        Thread other = new Thread(() -> {
            synchronized (rig.controller) {
                // Only needs the native lock.
            }
        });
        synchronized (legacy) {
            view.start();
            assertTrue(waitsForLock(view));
            other.start();
            other.join(WAIT_MILLIS);
            assertFalse(other.isAlive(), "the native lock is held while the legacy lock is awaited");
        }
        view.join(WAIT_MILLIS);
    }
}
