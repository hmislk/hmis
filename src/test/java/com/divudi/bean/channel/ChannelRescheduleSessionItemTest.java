package com.divudi.bean.channel;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.cashTransaction.DrawerController;
import com.divudi.bean.common.BillBeanController;
import com.divudi.bean.common.PriceMatrixController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Category;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.ItemFee;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.ServiceSession;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.ItemFeeFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.ServiceSessionBean;
import com.divudi.service.ChannelService;
import com.divudi.service.channel.ChannelMoveService;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import javax.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Drives the real reschedule method of both channel pages with facade fakes
 * and checks the rows it saves (#27171).
 */
class ChannelRescheduleSessionItemTest {

    private final RecordingFacesContext facesContext = new RecordingFacesContext();
    private long nextId = 100;
    private final List<Object> created = new ArrayList<>();
    private final List<Object> edited = new ArrayList<>();

    private final WebUser user = new WebUser();
    private final Institution ins = new Institution();
    private final Department dept = new Department();

    private ServiceSession sessionDef;
    private SessionInstance fromSession;
    private SessionInstance toSession;
    private ItemFee hospitalFee;
    private ItemFee doctorFee;

    private final SessionController sessionController = new SessionController() {
        @Override
        public WebUser getLoggedUser() {
            return user;
        }

        @Override
        public Department getDepartment() {
            return dept;
        }

        @Override
        public Institution getInstitution() {
            return ins;
        }
    };

    private final BillNumberGenerator numbers = new BillNumberGenerator() {
        @Override
        public synchronized String departmentBillNumberGenerator(Institution institution, Department department,
                List<BillType> billTypes, BillClassType billClassType, String suffix) {
            lockOrder.add("number");
            return "N1";
        }

        @Override
        public synchronized String departmentBillNumberGenerator(Institution institution, Department department,
                BillType billType, BillClassType billClassType, String suffix) {
            lockOrder.add("number");
            return "N1";
        }
    };

    private final ServiceSessionBean serviceSessionBean = new ServiceSessionBean() {
        @Override
        public Integer getNextNonReservedSerialNumber(SessionInstance si, List<Integer> reservedNumbers) {
            return 5;
        }
    };

    private final PriceMatrixController priceMatrix = new PriceMatrixController() {
        @Override
        public PaymentSchemeDiscount fetchChannellingMemberShipDiscount(PaymentMethod pm, PaymentScheme ps, Category c) {
            return null;
        }
    };

    private final BillBeanController billBean = new BillBeanController() {
        @Override
        public double calFeeValue(FeeType feeType, BillItem billItem) {
            return 0;
        }

        @Override
        public double calFeeValue(FeeType feeType, Bill bill) {
            return 0;
        }
    };

    private final DrawerController drawer = new DrawerController() {
        @Override
        public void updateDrawerForIns(List<Payment> payments) {
        }
    };

    private final ChannelService channelService = new ChannelService() {
        @Override
        public SessionInstance recountSessionAfterMove(SessionInstance pageCopy) {
            return pageCopy;
        }
    };

    /** What the database holds for the booking under the lock. */
    private BillSession storedBooking;
    private int lockReads;
    /** The locked bill; when null the bill of the stored booking is used. */
    private Bill storedBill;
    /** The id the unlocked read gives for the bill of the booking; when null the stored booking's bill id. */
    private Long billIdRead;
    private final List<String> lockOrder = new ArrayList<>();

    /** True when, during the move, another thread could not take the session-booking lock. */
    private boolean sessionBookingLockHeldDuringMove;

    private void probeSessionBookingLock() {
        boolean[] got = {false};
        Thread t = new Thread(() -> {
            try (com.divudi.core.util.SessionBookingLock.Hold h = com.divudi.core.util.SessionBookingLock.acquire(toSession)) {
                got[0] = true;
            }
        });
        t.start();
        try {
            t.join(300);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        sessionBookingLockHeldDuringMove = t.isAlive() && !got[0];
    }

    private final BillSessionFacade lockFacade = new BillSessionFacade() {
        @Override
        protected EntityManager getEntityManager() {
            return null;
        }

        @Override
        public Long findBillIdOfSession(Long id) {
            if (billIdRead != null) {
                return billIdRead;
            }
            return storedBooking == null || storedBooking.getBill() == null ? null : storedBooking.getBill().getId();
        }

        @Override
        public BillSession findWithLock(Object id) {
            lockReads++;
            lockOrder.add("session");
            probeSessionBookingLock();
            return storedBooking;
        }
    };

    private final BillFacade lockBillFacade = new BillFacade() {
        @Override
        protected EntityManager getEntityManager() {
            return null;
        }

        @Override
        public Bill findWithLock(Object id) {
            lockOrder.add("bill");
            if (storedBill != null) {
                return storedBill;
            }
            return storedBooking == null ? null : storedBooking.getBill();
        }
    };

    private final ChannelMoveService moveService = new ChannelMoveService();

    private final BillFacade billFacade = new BillFacade() {
        @Override
        protected EntityManager getEntityManager() {
            return null;
        }

        @Override
        public void create(Bill b) {
            b.setId(nextId++);
            created.add(b);
        }

        @Override
        public void edit(Bill b) {
            edited.add(b);
        }
    };

    private final BillItemFacade billItemFacade = new BillItemFacade() {
        @Override
        protected EntityManager getEntityManager() {
            return null;
        }

        @Override
        public void create(BillItem b) {
            b.setId(nextId++);
            created.add(b);
        }

        @Override
        public void edit(BillItem b) {
            edited.add(b);
        }
    };

    private final BillFeeFacade billFeeFacade = new BillFeeFacade() {
        @Override
        protected EntityManager getEntityManager() {
            return null;
        }

        @Override
        public void create(BillFee b) {
            b.setId(nextId++);
            created.add(b);
        }

        @Override
        public void edit(BillFee b) {
            edited.add(b);
        }
    };

    private final BillSessionFacade billSessionFacade = new BillSessionFacade() {
        @Override
        protected EntityManager getEntityManager() {
            return null;
        }

        @Override
        public void create(BillSession b) {
            b.setId(nextId++);
            created.add(b);
        }

        @Override
        public void edit(BillSession b) {
            edited.add(b);
        }
    };

    private final PaymentFacade paymentFacade = new PaymentFacade() {
        @Override
        protected EntityManager getEntityManager() {
            return null;
        }

        @Override
        public void create(Payment p) {
            p.setId(nextId++);
            created.add(p);
        }

        @Override
        public void edit(Payment p) {
            edited.add(p);
        }
    };

    private final ItemFeeFacade itemFeeFacade = new ItemFeeFacade() {
        @Override
        protected EntityManager getEntityManager() {
            return null;
        }

        @Override
        public List<ItemFee> findByJpql(String jpql, Map<String, Object> parameters) {
            Object item = parameters.get("i");
            if (item == sessionDef) {
                return new ArrayList<>(java.util.Arrays.asList(hospitalFee, doctorFee));
            }
            return new ArrayList<>();
        }
    };

    @BeforeEach
    void setUp() throws Exception {
        set(moveService, "billSessionFacade", lockFacade);
        set(moveService, "billFacade", lockBillFacade);
        facesContext.install();
        ins.setId(1L);
        dept.setId(1L);
        dept.setDepartmentCode("D");
        sessionDef = new ServiceSession();
        sessionDef.setId(50L);
        sessionDef.setTotal(1000.0);
        fromSession = new SessionInstance();
        fromSession.setId(10L);
        fromSession.setOriginatingSession(sessionDef);
        fromSession.setSessionDate(new Date());
        fromSession.setSessionAt(new Date());
        toSession = new SessionInstance();
        toSession.setId(11L);
        toSession.setOriginatingSession(sessionDef);
        toSession.setSessionDate(new Date());
        toSession.setSessionAt(new Date());
        hospitalFee = new ItemFee();
        hospitalFee.setId(1L);
        hospitalFee.setName("Hospital Fee");
        hospitalFee.setFeeType(FeeType.OwnInstitution);
        hospitalFee.setFee(400.0);
        hospitalFee.setFfee(400.0);
        doctorFee = new ItemFee();
        doctorFee.setId(2L);
        doctorFee.setName("Doctor Fee");
        doctorFee.setFeeType(FeeType.Staff);
        doctorFee.setFee(600.0);
        doctorFee.setFfee(600.0);
    }

    @AfterEach
    void tearDown() {
        facesContext.uninstall();
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.set(target, value);
                return;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private void wire(Object page, PaymentMethod pm) throws Exception {
        set(page, "sessionController", sessionController);
        set(page, "billNumberBean", numbers);
        set(page, "serviceSessionBean", serviceSessionBean);
        set(page, "priceMatrixController", priceMatrix);
        set(page, "billBeanController", billBean);
        set(page, "drawerController", drawer);
        set(page, "channelService", channelService);
        set(page, "channelMoveService", moveService);
        set(page, "billFacade", billFacade);
        set(page, "billItemFacade", billItemFacade);
        set(page, "billFeeFacade", billFeeFacade);
        set(page, "billSessionFacade", billSessionFacade);
        set(page, "paymentFacade", paymentFacade);
        set(page, "itemFeeFacade", itemFeeFacade);
        set(page, "paymentMethod", pm);
        set(page, "selectedSessionInstance", fromSession);
        set(page, "selectedSessionInstanceForRechedule", toSession);
    }

    /** A saved booking: one session item with its two fees, and optionally an extra item with one fee. */
    private BillSession booking(PaymentMethod pm, boolean withExtraItem) {
        Bill bill = new BilledBill();
        bill.setId(nextId++);
        bill.setPaymentMethod(pm);
        bill.setBillType(BillType.ChannelCash);
        Patient patient = new Patient();
        patient.setId(3L);
        patient.setPerson(new Person());
        bill.setPatient(patient);
        BillItem sessionItem = new BillItem();
        sessionItem.setId(nextId++);
        sessionItem.setBill(bill);
        sessionItem.setItem(sessionDef);
        bill.getBillItems().add(sessionItem);
        for (ItemFee f : new ItemFee[]{hospitalFee, doctorFee}) {
            BillFee bf = new BillFee();
            bf.setId(nextId++);
            bf.setBill(bill);
            bf.setBillItem(sessionItem);
            bf.setFee(f);
            bf.setFeeValue(f.getFee());
            bf.setFeeGrossValue(f.getFee());
            bill.getBillFees().add(bf);
            sessionItem.getBillFees().add(bf);
        }
        if (withExtraItem) {
            Item extraDef = new Item();
            extraDef.setId(60L);
            BillItem extra = new BillItem();
            extra.setId(nextId++);
            extra.setBill(bill);
            extra.setItem(extraDef);
            bill.getBillItems().add(extra);
            BillFee bf = new BillFee();
            bf.setId(nextId++);
            bf.setBill(bill);
            bf.setBillItem(extra);
            bf.setFeeValue(50.0);
            bf.setFeeGrossValue(50.0);
            bill.getBillFees().add(bf);
            extra.getBillFees().add(bf);
        }
        BillSession bs = new BillSession();
        bs.setId(nextId++);
        bs.setBill(bill);
        bs.setBillItem(sessionItem);
        bs.setSessionInstance(fromSession);
        bs.setSerialNo(2);
        bill.setSingleBillSession(bs);
        bill.setSingleBillItem(sessionItem);
        return bs;
    }

    private BillSession move(Object page, BillSession bs) throws Exception {
        set(page, "selectedBillSession", bs);
        Method m = page.getClass().getDeclaredMethod("createBillSessionForReschedule", Bill.class, BillSession.class, SessionInstance.class, String.class);
        m.setAccessible(true);
        boolean ok = (Boolean) m.invoke(page, bs.getBill(), bs, toSession, "N1");
        assertTrue(ok, "the move must succeed: " + facesContext.messages);
        assertNotNull(bs.getRescheduledToBillSession());
        return bs.getRescheduledToBillSession();
    }

    private static List<BillItem> sessionItems(Bill bill) {
        List<BillItem> r = new ArrayList<>();
        for (BillItem bi : bill.getBillItems()) {
            if (bi.getItem() instanceof ServiceSession) {
                r.add(bi);
            }
        }
        return r;
    }

    private long createdBillItems() {
        return created.stream().filter(o -> o instanceof BillItem).count();
    }

    private void assertOneSessionItemWithFeesOnce(BillSession moved) {
        Bill bill = moved.getBill();
        List<BillItem> items = sessionItems(bill);
        assertEquals(1, items.size(), "exactly one session item");
        BillItem item = items.get(0);
        assertEquals(2, item.getBillFees().size(), "the session fees are on the session item, once");
        assertSame(item, bill.getSingleBillItem());
        assertSame(item, moved.getBillItem());
        assertSame(moved, item.getBillSession());
        assertSame(moved, bill.getSingleBillSession());
        assertEquals(1000.0, item.getNetValue(), 0.0001);
        for (BillFee f : item.getBillFees()) {
            assertSame(item, f.getBillItem());
            assertTrue(bill.getBillFees().contains(f));
        }
    }

    @Test
    void byDateMoveCreatesOneSessionItemWithItsFeesOnce() throws Exception {
        BookingControllerViewScope page = new BookingControllerViewScope();
        wire(page, PaymentMethod.Cash);
        BillSession moved = move(page, booking(PaymentMethod.Cash, false));
        assertOneSessionItemWithFeesOnce(moved);
        assertEquals(1, moved.getBill().getBillItems().size());
        assertEquals(2, moved.getBill().getBillFees().size());
        assertEquals(1, createdBillItems());
        assertEquals(2, created.stream().filter(o -> o instanceof BillFee).count());
    }

    @Test
    void byMonthMoveCreatesOneSessionItemWithItsFeesOnce() throws Exception {
        BookingControllerViewScopeMonth page = new BookingControllerViewScopeMonth();
        wire(page, PaymentMethod.Cash);
        BillSession moved = move(page, booking(PaymentMethod.Cash, false));
        assertOneSessionItemWithFeesOnce(moved);
        assertEquals(1, moved.getBill().getBillItems().size());
        assertEquals(2, moved.getBill().getBillFees().size());
        assertEquals(1, createdBillItems());
        assertEquals(2, created.stream().filter(o -> o instanceof BillFee).count());
    }

    /** The POS receipt prints the start time of the service session (#27095). */
    @Test
    void aMoveUsesTheServiceSessionOfTheNewSession() throws Exception {
        ServiceSession target = new ServiceSession();
        target.setId(51L);
        toSession.setOriginatingSession(target);
        for (Object page : new Object[]{new BookingControllerViewScope(), new BookingControllerViewScopeMonth()}) {
            wire(page, PaymentMethod.Cash);
            BillSession old = booking(PaymentMethod.Cash, false);
            old.setServiceSession(sessionDef);
            BillSession moved = move(page, old);
            assertSame(target, moved.getServiceSession());
            assertSame(sessionDef, old.getServiceSession());
        }
    }

    @Test
    void secondMoveOfAMovedBookingKeepsOneSessionItem() throws Exception {
        BookingControllerViewScope page = new BookingControllerViewScope();
        wire(page, PaymentMethod.Cash);
        BillSession first = move(page, booking(PaymentMethod.Cash, false));
        BillSession second = move(page, first);
        assertOneSessionItemWithFeesOnce(second);
        assertOneSessionItemWithFeesOnce(first);
        assertEquals(1, second.getBill().getBillItems().size());
        assertFalse(first.getBill() == second.getBill());
    }

    @Test
    void secondMoveOfAMovedBookingKeepsOneSessionItemOnMonthPage() throws Exception {
        BookingControllerViewScopeMonth page = new BookingControllerViewScopeMonth();
        wire(page, PaymentMethod.Cash);
        BillSession first = move(page, booking(PaymentMethod.Cash, false));
        BillSession second = move(page, first);
        assertOneSessionItemWithFeesOnce(first);
        assertOneSessionItemWithFeesOnce(second);
    }

    @Test
    void settleCopiesTheFeesOnceBecauseTheBillHoldsOneSessionItem() throws Exception {
        // Settle copies the fees of every item in bill.getBillItems(); one session item holding the fees once means once.
        BookingControllerViewScope page = new BookingControllerViewScope();
        wire(page, PaymentMethod.Cash);
        BillSession moved = move(page, booking(PaymentMethod.Cash, false));
        int feesSeenBySettle = 0;
        for (BillItem bi : moved.getBill().getBillItems()) {
            feesSeenBySettle += bi.getBillFees().size();
        }
        assertEquals(2, feesSeenBySettle);
        assertEquals(moved.getBill().getBillFees().size(), feesSeenBySettle);
    }

    @Test
    void byDateMoveKeepsAnExtraItemAsItsOwnItem() throws Exception {
        BookingControllerViewScope page = new BookingControllerViewScope();
        wire(page, PaymentMethod.Cash);
        BillSession moved = move(page, booking(PaymentMethod.Cash, true));
        Bill bill = moved.getBill();
        assertOneSessionItemWithFeesOnce(moved);
        assertEquals(2, bill.getBillItems().size());
        BillItem extra = null;
        for (BillItem bi : bill.getBillItems()) {
            if (!(bi.getItem() instanceof ServiceSession)) {
                extra = bi;
            }
        }
        assertNotNull(extra);
        assertEquals(1, extra.getBillFees().size());
        assertEquals(3, bill.getBillFees().size());
        assertEquals(2, createdBillItems());
        assertOnlyTheSessionItemHasTheSession(moved);
    }

    @Test
    void byMonthMoveGivesTheSessionToTheSessionItemOnly() throws Exception {
        BookingControllerViewScopeMonth page = new BookingControllerViewScopeMonth();
        wire(page, PaymentMethod.Cash);
        BillSession moved = move(page, booking(PaymentMethod.Cash, true));
        assertEquals(2, moved.getBill().getBillItems().size());
        assertOnlyTheSessionItemHasTheSession(moved);
    }

    /** The receipts repeat the number and the doctor for each item that has the session (#27548). */
    private static void assertOnlyTheSessionItemHasTheSession(BillSession moved) {
        for (BillItem bi : moved.getBill().getBillItems()) {
            assertSame(bi == moved.getBillItem() ? moved : null, bi.getBillSession());
        }
    }

    @Test
    void byMonthPanelsReadTheMoveOfTheBooking() throws Exception {
        String page = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
                "src/main/webapp/channel/manage_booking_by_month.xhtml")), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(page.contains("header=\"Rescheduled From\" class=\"w-100 mx-1\" rendered=\"#{bookingControllerViewScopeMonth.selectedBillSession.rescheduledFromBillSession ne null}\""));
        assertTrue(page.contains("header=\"Rescheduled To\" class=\"w-100 mx-1\" rendered=\"#{bookingControllerViewScopeMonth.selectedBillSession.rescheduledToBillSession ne null}\""));
        assertFalse(page.contains("selectedBillSession.referenceBillSession"));
    }

    @Test
    void monthMoveWithAPaymentPutsThePaymentInTheBillsPayments() throws Exception {
        BookingControllerViewScopeMonth page = new BookingControllerViewScopeMonth();
        wire(page, PaymentMethod.Card);
        set(page, "paymentMethodData", new com.divudi.core.data.dataStructure.PaymentMethodData());
        BillSession moved = move(page, booking(PaymentMethod.Card, false));
        Bill bill = moved.getBill();
        assertEquals(BillType.ChannelResheduleWithPayment, bill.getBillType());
        long savedPayments = created.stream().filter(o -> o instanceof Payment).count();
        assertEquals(1, savedPayments);
        assertEquals(1, bill.getPayments().size());
        assertSame(created.stream().filter(o -> o instanceof Payment).findFirst().get(), bill.getPayments().get(0));
        assertOneSessionItemWithFeesOnce(moved);
    }

    private boolean moveUnderLock(Object page, BillSession bs) throws Exception {
        set(page, "selectedBillSession", bs);
        Method m = page.getClass().getDeclaredMethod("moveUnderLock", BillSession.class, SessionInstance.class);
        m.setAccessible(true);
        return (Boolean) m.invoke(page, bs, toSession);
    }

    private void assertSecondMoveIsRefused(Object page) throws Exception {
        // The page copy looks movable; the saved booking was already moved by another login.
        BillSession pageCopy = booking(PaymentMethod.Cash, false);
        storedBooking = booking(PaymentMethod.Cash, false);
        storedBooking.setRecheduledSession(true);
        storedBooking.setRescheduledToBillSession(new BillSession());
        created.clear();
        edited.clear();
        assertFalse(moveUnderLock(page, pageCopy));
        assertEquals(1, lockReads);
        assertTrue(created.isEmpty(), "no new bill, item, fee, payment or session is made");
        assertTrue(edited.isEmpty());
        assertFalse(pageCopy.isRecheduledSession());
    }

    @Test
    void secondMoveOfSameBookingIsRefusedOnByDatePage() throws Exception {
        BookingControllerViewScope page = new BookingControllerViewScope();
        wire(page, PaymentMethod.Cash);
        assertSecondMoveIsRefused(page);
    }

    @Test
    void secondMoveOfSameBookingIsRefusedOnByMonthPage() throws Exception {
        BookingControllerViewScopeMonth page = new BookingControllerViewScopeMonth();
        wire(page, PaymentMethod.Cash);
        assertSecondMoveIsRefused(page);
    }

    private void assertMoveWritesOnTheLockedBooking(Object page) throws Exception {
        BillSession pageCopy = booking(PaymentMethod.Cash, false);
        storedBooking = booking(PaymentMethod.Cash, false);
        assertTrue(moveUnderLock(page, pageCopy));
        assertEquals(1, lockReads);
        assertTrue(storedBooking.isRecheduledSession());
        assertNotNull(storedBooking.getRescheduledToBillSession());
        assertSame(storedBooking, storedBooking.getRescheduledToBillSession().getRescheduledFromBillSession());
        assertEquals(1, created.stream().filter(o -> o instanceof BillSession).count());
        assertFalse(edited.contains(pageCopy), "the page copy is never saved");
        assertTrue(pageCopy.isRecheduledSession());
    }

    @Test
    void moveWritesOnTheLockedBookingOnByDatePage() throws Exception {
        BookingControllerViewScope page = new BookingControllerViewScope();
        wire(page, PaymentMethod.Cash);
        assertMoveWritesOnTheLockedBooking(page);
    }

    @Test
    void moveWritesOnTheLockedBookingOnByMonthPage() throws Exception {
        BookingControllerViewScopeMonth page = new BookingControllerViewScopeMonth();
        wire(page, PaymentMethod.Cash);
        assertMoveWritesOnTheLockedBooking(page);
    }

    @Test
    void billIsLockedBeforeTheSessionOnEveryPage() throws Exception {
        BookingControllerViewScope byDate = new BookingControllerViewScope();
        wire(byDate, PaymentMethod.Cash);
        storedBooking = booking(PaymentMethod.Cash, false);
        assertTrue(moveUnderLock(byDate, booking(PaymentMethod.Cash, false)));
        // the bill number is taken (own commit) before the service is called, then Bill, then BillSession
        assertEquals(java.util.Arrays.asList("number", "bill", "session"), lockOrder);
        assertTrue(sessionBookingLockHeldDuringMove, "the session-booking lock is held while the move runs");

        lockOrder.clear();
        BookingControllerViewScopeMonth byMonth = new BookingControllerViewScopeMonth();
        wire(byMonth, PaymentMethod.Cash);
        storedBooking = booking(PaymentMethod.Cash, false);
        assertTrue(moveUnderLock(byMonth, booking(PaymentMethod.Cash, false)));
        assertEquals(java.util.Arrays.asList("number", "bill", "session"), lockOrder);
        assertTrue(sessionBookingLockHeldDuringMove);

        lockOrder.clear();
        BookingController old = new BookingController();
        wireOldPage(old);
        storedBooking = booking(PaymentMethod.Cash, false);
        assertTrue(moveUnderLock(old, booking(PaymentMethod.Cash, false)));
        assertEquals(java.util.Arrays.asList("bill", "session"), lockOrder);
        assertTrue(sessionBookingLockHeldDuringMove);
    }

    @Test
    void refundedBookingIsRefused() throws Exception {
        BookingControllerViewScope page = new BookingControllerViewScope();
        wire(page, PaymentMethod.Cash);
        BillSession pageCopy = booking(PaymentMethod.Cash, false);
        storedBooking = booking(PaymentMethod.Cash, false);
        storedBooking.getBill().setRefunded(true);
        created.clear();
        assertFalse(moveUnderLock(page, pageCopy));
        assertTrue(created.isEmpty());
        assertFalse(storedBooking.isRecheduledSession());
    }

    @Test
    void numberIsLostButNothingElseIsWrittenWhenThePaymentMethodChangedToAnotherCounter() throws Exception {
        BookingControllerViewScope page = new BookingControllerViewScope();
        wire(page, PaymentMethod.Cash);
        BillSession pageCopy = booking(PaymentMethod.Cash, false);
        storedBooking = booking(PaymentMethod.Cash, false);
        storedBooking.getBill().setPaymentMethod(PaymentMethod.OnCall);
        created.clear();
        assertFalse(moveUnderLock(page, pageCopy));
        assertEquals(java.util.Arrays.asList("number", "bill", "session"), lockOrder);
        assertTrue(created.isEmpty());
    }

    private void assertMoveIsRefusedWhenTheBillOfTheSessionChanged(Object page) throws Exception {
        BillSession pageCopy = booking(PaymentMethod.Cash, false);
        storedBooking = booking(PaymentMethod.Cash, false);
        // the bill that was read without a lock is not the bill of the locked session any more
        Bill other = new BilledBill();
        other.setId(storedBooking.getBill().getId() + 5000);
        billIdRead = other.getId();
        storedBill = other;
        created.clear();
        edited.clear();
        assertFalse(moveUnderLock(page, pageCopy));
        assertTrue(created.isEmpty());
        assertTrue(edited.isEmpty());
        assertFalse(storedBooking.isRecheduledSession());
    }

    @Test
    void moveIsRefusedWhenTheBillOfTheSessionChangedOnByDatePage() throws Exception {
        BookingControllerViewScope page = new BookingControllerViewScope();
        wire(page, PaymentMethod.Cash);
        assertMoveIsRefusedWhenTheBillOfTheSessionChanged(page);
    }

    @Test
    void moveIsRefusedWhenTheBillOfTheSessionChangedOnByMonthPage() throws Exception {
        BookingControllerViewScopeMonth page = new BookingControllerViewScopeMonth();
        wire(page, PaymentMethod.Cash);
        assertMoveIsRefusedWhenTheBillOfTheSessionChanged(page);
    }

    @Test
    void moveIsRefusedWhenTheBillOfTheSessionChangedOnManageBookingPage() throws Exception {
        BookingController page = new BookingController();
        wireOldPage(page);
        assertMoveIsRefusedWhenTheBillOfTheSessionChanged(page);
    }

    private static final Date PAID_AT = new Date(1700000000000L);

    private void settle(Bill bill) {
        bill.setPaidBill(bill);
        bill.setPaidAmount(500.0);
        bill.setPaidAt(PAID_AT);
    }

    private void assertNewBookingIsPaidFromTheLockedBill(Object page, boolean amountIsCopied) throws Exception {
        // The page copy was read before the booking was settled; the locked bill is settled.
        BillSession pageCopy = booking(PaymentMethod.Cash, false);
        storedBooking = booking(PaymentMethod.Cash, false);
        assertTrue(pageCopy.getBill().getPaidAmount() == 0.0);
        settle(storedBooking.getBill());
        if (!amountIsCopied) {
            storedBooking.getBill().setPaymentMethod(PaymentMethod.Card);
        }
        assertTrue(moveUnderLock(page, pageCopy));
        Bill moved = storedBooking.getRescheduledToBillSession().getBill();
        if (amountIsCopied) {
            assertEquals(500.0, moved.getPaidAmount(), 0.0001);
        }
        if (amountIsCopied) {
            assertEquals(PAID_AT, moved.getPaidAt());
        } else {
            // This page sets its own paid values later; the copy still comes from the locked bill.
            assertEquals(PaymentMethod.Card, moved.getPaymentMethod());
        }
        assertNotNull(moved.getPaidBill());
    }

    @Test
    void newBookingIsPaidFromTheLockedBillOnByDatePage() throws Exception {
        BookingControllerViewScope page = new BookingControllerViewScope();
        wire(page, PaymentMethod.Cash);
        assertNewBookingIsPaidFromTheLockedBill(page, true);
    }

    @Test
    void newBookingIsPaidFromTheLockedBillOnByMonthPage() throws Exception {
        BookingControllerViewScopeMonth page = new BookingControllerViewScopeMonth();
        wire(page, PaymentMethod.Cash);
        assertNewBookingIsPaidFromTheLockedBill(page, false);
    }

    @Test
    void manageBookingMoveKeepsTheLockedBillNotThePageBill() throws Exception {
        BookingController page = new BookingController();
        wireOldPage(page);
        BillSession pageCopy = booking(PaymentMethod.Cash, false);
        storedBooking = booking(PaymentMethod.Cash, false);
        assertTrue(moveUnderLock(page, pageCopy));
        assertSame(storedBooking.getBill(), storedBooking.getRescheduledToBillSession().getBill());
        assertFalse(pageCopy.getBill() == storedBooking.getRescheduledToBillSession().getBill());
        // the new session is saved on the locked bill, and the page copy shows it at once (#27095)
        assertSame(storedBooking.getRescheduledToBillSession(), storedBooking.getBill().getSingleBillSession());
        assertTrue(edited.contains(storedBooking.getBill()));
        assertSame(storedBooking.getRescheduledToBillSession(), pageCopy.getBill().getSingleBillSession());
    }

    private void wireOldPage(BookingController page) throws Exception {
        set(page, "sessionController", sessionController);
        set(page, "serviceSessionBean", serviceSessionBean);
        set(page, "channelService", channelService);
        set(page, "channelMoveService", moveService);
        set(page, "billSessionFacade", billSessionFacade);
        set(page, "billFacade", billFacade);
        set(page, "selectedSessionInstance", fromSession);
        set(page, "selectedSessionInstanceForRechedule", toSession);
    }

    @Test
    void secondMoveOfSameBookingIsRefusedOnManageBookingPage() throws Exception {
        BookingController page = new BookingController();
        wireOldPage(page);
        assertSecondMoveIsRefused(page);
    }

    @Test
    void moveWritesOnTheLockedBookingOnManageBookingPage() throws Exception {
        BookingController page = new BookingController();
        wireOldPage(page);
        BillSession pageCopy = booking(PaymentMethod.Cash, false);
        set(page, "selectedBillSession", pageCopy);
        storedBooking = booking(PaymentMethod.Cash, false);
        assertTrue(moveUnderLock(page, pageCopy));
        assertEquals(1, lockReads);
        assertTrue(storedBooking.isRecheduledSession());
        assertNotNull(storedBooking.getRescheduledToBillSession());
        assertSame(storedBooking, storedBooking.getRescheduledToBillSession().getRescheduledFromBillSession());
        assertEquals(1, created.stream().filter(o -> o instanceof BillSession).count());
        assertFalse(edited.contains(pageCopy), "the page copy is never saved");
        assertTrue(pageCopy.isRecheduledSession());
    }
}
