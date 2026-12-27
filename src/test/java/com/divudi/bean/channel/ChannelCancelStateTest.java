package com.divudi.bean.channel;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.cashTransaction.DrawerController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.entity.AgentHistory;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.OnlineBooking;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.AgentHistoryFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.InstitutionFacade;
import com.divudi.core.facade.OnlineBookingFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.facade.StaffFacade;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.service.ChannelService;
import com.divudi.service.channel.ChannelCancelStateService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Cancel on the channel pages uses {@link ChannelCancelStateService} (#27163). The saved
 * records and the page objects are different objects here, as in the application.
 */
public class ChannelCancelStateTest {

    private static final String CANCELLED = "Already Cancelled";
    private static final String REFUNDED = "Already Refunded";
    private static final String DOCTOR = "Doctor Payment has paid";
    private static final String CHANGED = ChannelCancelStateService.CHANGED_MESSAGE;

    // ---- the saved records ----
    private final Map<Long, Bill> savedBills = new ConcurrentHashMap<>();
    private final Map<Long, BillSession> savedSessions = new ConcurrentHashMap<>();
    private final List<BillFee> savedFees = Collections.synchronizedList(new ArrayList<>());
    private final List<BillItem> savedItems = Collections.synchronizedList(new ArrayList<>());
    private final List<Payment> savedPayments = Collections.synchronizedList(new ArrayList<>());
    private final List<Long> existingBills = new ArrayList<>();
    private final AtomicLong nextId = new AtomicLong(1);
    private final AtomicInteger writes = new AtomicInteger();
    private final AtomicInteger cancelBills = new AtomicInteger();
    private final AtomicInteger drawerCalls = new AtomicInteger();
    private final AtomicInteger smsCalls = new AtomicInteger();
    private volatile boolean slowWrites;

    /** The number of saves that still succeed, or -1 for no stop. */
    private int savesLeft = -1;
    /** The number of bill numbers that are still given, or -1 for no limit. */
    private int numbersLeft = -1;
    private PaymentMethod cancelMethod = PaymentMethod.Cash;
    private int balanceCalls;

    private static class Stopped extends RuntimeException {
    }

    private void write() {
        if (savesLeft == 0) {
            throw new Stopped();
        }
        if (savesLeft > 0) {
            savesLeft--;
        }
        writes.incrementAndGet();
        if (slowWrites) {
            try {
                Thread.sleep(3);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private static Long id(Bill b) {
        return b == null ? null : b.getId();
    }

    private static Long id(BillSession bs) {
        return bs == null ? null : bs.getId();
    }

    private static <T> List<T> snapshot(List<T> rows) {
        synchronized (rows) {
            return new ArrayList<>(rows);
        }
    }

    private final BillFacade billFacade = new BillFacade() {
        @Override
        public void create(Bill b) {
            write();
            cancelBills.incrementAndGet();
            b.setId(nextId.getAndIncrement());
            savedBills.put(b.getId(), b);
        }

        /** The lists of a saved cancel bill hold all its children. */
        @Override
        public void edit(Bill b) {
            write();
            assertFalse(existingBills.contains(b.getId()), "saved by ChannelCancelStateService");
            assertEquals(snapshot(savedItems).stream().filter(i -> i.getBill() == b).count(), b.getBillItems().size(), "items");
            assertEquals(snapshot(savedFees).stream().filter(f -> f.getBill() == b).count(), b.getBillFees().size(), "fees");
            assertEquals(snapshot(savedPayments).stream().filter(p -> p.getBill() == b).count(), b.getPayments().size(), "payments");
        }

        @Override
        public Bill find(Object id) {
            return savedBills.get(id);
        }

        @Override
        public Bill findWithoutCache(Object id) {
            throw new AssertionError("not used by a cancel");
        }

        @Override
        public List<?> findLightsByJpqlStrict(String jpql, Map<String, Object> parameters) {
            Object id = parameters.get("id");
            Object[] row;
            if (jpql.contains("from BillSession s")) {
                BillSession s = savedSessions.get(id);
                if (s == null) {
                    return Collections.emptyList();
                }
                if (jpql.startsWith("select s.retired")) {
                    row = new Object[]{s.isRetired(), id(s.getBill()), id(s.getRescheduledToBillSession())};
                } else {
                    row = new Object[]{id(s.getBill()), s.getPaidBillSession() == null ? null : id(s.getPaidBillSession().getBill()),
                        id(s.getRescheduledToBillSession()), id(s.getRescheduledFromBillSession())};
                }
                return Collections.singletonList(row);
            }
            Bill b = savedBills.get(id);
            if (b == null) {
                return Collections.emptyList();
            }
            Bill paid = b.getPaidBill();
            if (jpql.startsWith("select b.cancelled, b.refunded, pb.id")) {
                row = new Object[]{b.isCancelled(), b.isRefunded(), id(paid),
                    paid == null ? null : paid.isCancelled(), paid == null ? null : paid.isRefunded()};
            } else if (jpql.startsWith("select b.cancelled, b.refunded from")) {
                row = new Object[]{b.isCancelled(), b.isRefunded()};
            } else {
                assertTrue(jpql.startsWith("select pb.id, rb.id from Bill b"), jpql);
                row = new Object[]{id(paid), id(b.getReferenceBill())};
            }
            return Collections.singletonList(row);
        }
    };
    private final BillItemFacade billItemFacade = new BillItemFacade() {
        @Override
        public void create(BillItem bi) {
            write();
            bi.setId(nextId.getAndIncrement());
            savedItems.add(bi);
        }
    };
    private final BillSessionFacade billSessionFacade = new BillSessionFacade() {
        @Override
        public void create(BillSession bs) {
            write();
            bs.setId(nextId.getAndIncrement());
            savedSessions.put(bs.getId(), bs);
        }

        @Override
        public void edit(BillSession bs) {
            write();
        }
    };
    private final BillFeeFacade billFeeFacade = new BillFeeFacade() {
        @Override
        public void create(BillFee bf) {
            write();
            bf.setId(nextId.getAndIncrement());
            savedFees.add(bf);
        }

        @Override
        public long findLongByJpqlStrict(String jpql, Map<String, Object> parameters) {
            Collection<?> ids = (Collection<?>) parameters.get("billIds");
            return snapshot(savedFees).stream().filter(f -> ids.contains(f.getBill().getId()) && f.getPaidValue() != 0).count();
        }

        @Override
        public List<BillFee> findByJpql(String jpql) {
            long itemId = Long.parseLong(jpql.substring(jpql.lastIndexOf('=') + 1).trim());
            List<BillFee> found = new ArrayList<>();
            for (BillFee f : snapshot(savedFees)) {
                if (f.getBillItem().getId() == itemId) {
                    found.add(f);
                }
            }
            return found;
        }
    };
    private final PaymentFacade paymentFacade = new PaymentFacade() {
        @Override
        public void create(Payment p) {
            write();
            p.setId(nextId.getAndIncrement());
            savedPayments.add(p);
        }

        @Override
        public void edit(Payment p) {
            assertNotNull(p.getId());
        }
    };
    private final OnlineBookingFacade onlineBookingFacade = new OnlineBookingFacade() {
        @Override
        public void edit(OnlineBooking b) {
            write();
        }
    };
    private String nextNumber() {
        if (numbersLeft == 0) {
            return "";
        }
        if (numbersLeft > 0) {
            numbersLeft--;
        }
        return "N" + nextId.getAndIncrement();
    }

    private final BillNumberGenerator numbers = new BillNumberGenerator() {
        @Override
        public synchronized String institutionBillNumberGenerator(Institution i, List<BillType> t, BillClassType c, String s) {
            return nextNumber();
        }

        @Override
        public synchronized String departmentBillNumberGenerator(Institution i, Department d, List<BillType> t, BillClassType c, String s) {
            return nextNumber();
        }
    };
    private final ChannelService channelService = new ChannelService() {
        @Override
        public List<Payment> createPaymentForChannelAppoinmentCancellation(Bill cancelBill, PaymentMethod method, PaymentMethodData data, SessionController session) {
            Payment p = new Payment();
            p.setBill(cancelBill);
            p.setPaidValue(0 - Math.abs(cancelBill.getNetTotal()));
            paymentFacade.create(p);
            return Collections.singletonList(p);
        }
    };
    private final ChannelCancelStateService cancelState = new ChannelCancelStateService() {
        @Override
        public void saveCancelled(Long billId, Bill cancelBill, boolean paysItself) {
            write();
            super.saveCancelled(billId, cancelBill, paysItself);
        }
    };
    private final InstitutionFacade institutionFacade = new InstitutionFacade() {
        @Override
        public double[] adjustBalance(Institution institution, double delta) {
            write();
            balanceCalls++;
            return new double[]{0, delta};
        }
    };
    private final AgentHistoryFacade agentHistoryFacade = new AgentHistoryFacade() {
        @Override
        public void create(AgentHistory h) {
            write();
        }
    };
    /** The saved staff record; a page holds another object. */
    private final Staff savedStaff = new Staff();
    private final StaffFacade staffFacade = new StaffFacade() {
        @Override
        public Staff findWithoutCache(Object id) {
            assertEquals(savedStaff.getId(), id);
            return savedStaff;
        }

        @Override
        public void edit(Staff s) {
            write();
            assertSame(savedStaff, s);
        }
    };
    private final DrawerController drawer = new DrawerController() {
        @Override
        public void updateDrawerForOuts(List<Payment> payments) {
            write();
            drawerCalls.incrementAndGet();
        }
    };
    private final SessionController login = new SessionController() {
        private final WebUser user = new WebUser();
        private final Institution institution = new Institution();
        private final Department department = new Department();

        @Override
        public WebUser getLoggedUser() {
            return user;
        }

        @Override
        public Institution getInstitution() {
            return institution;
        }

        @Override
        public Department getDepartment() {
            return department;
        }
    };

    private static void wire(Object target, Class<?> type, Object... fakes) {
        try {
            for (Field f : type.getDeclaredFields()) {
                for (Object fake : fakes) {
                    if (f.getType() != Object.class && f.getType() == fake.getClass().getSuperclass()) {
                        f.setAccessible(true);
                        f.set(target, fake);
                    }
                }
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private synchronized void wirePage(Object page, Class<?> type) {
        channelService.setBillFacade(billFacade);
        channelService.setBillFeeFacade(billFeeFacade);
        wire(cancelState, ChannelCancelStateService.class, billFacade, channelService);
        wire(page, type, billFacade, billItemFacade, billSessionFacade, billFeeFacade, paymentFacade,
                onlineBookingFacade, institutionFacade, agentHistoryFacade, staffFacade, numbers, channelService, cancelState, drawer, login);
    }

    // ---- the pages ----
    /** What the page shows after one click on Cancel. */
    private static class Outcome {

        final List<String> messages;
        final String comment;
        final boolean printPanel;

        Outcome(List<String> messages, String comment, boolean printPanel) {
            this.messages = messages;
            this.comment = comment;
            this.printPanel = printPanel;
        }
    }

    private interface Page {

        Outcome cancel(BillSession copy);
    }

    private static List<String> click(Runnable action) {
        RecordingFacesContext faces = new RecordingFacesContext();
        faces.install();
        try {
            action.run();
        } finally {
            faces.uninstall();
        }
        return faces.messages;
    }

    private ChannelBillController oldPage(BillSession copy) {
        ChannelBillController page = new ChannelBillController();
        wirePage(page, ChannelBillController.class);
        page.setBillSession(copy);
        page.setComment("test");
        page.setCancelPaymentMethod(cancelMethod);
        return page;
    }

    private Outcome manageBooking(BillSession copy) {
        ChannelBillController page = oldPage(copy);
        List<String> messages = click(page::channelBookingCancel);
        return new Outcome(messages, page.getComment(), page.isPrintPreviewC());
    }

    /** The Cancel buttons of Past Bookings call the four actions directly. */
    private Outcome pastBookings(BillSession copy) {
        ChannelBillController page = oldPage(copy);
        List<String> messages = click(actionFor(copy, page::cancelAgentPaidBill, page::cancelCashFlowBill,
                page::cancelBookingBill, page::cancelCreditPaidBill));
        return new Outcome(messages, page.getComment(), page.isPrintPreviewC());
    }

    private Outcome byDate(BillSession copy) {
        BookingControllerViewScope page = new BookingControllerViewScope() {
            @Override
            public void sendSmsOnChannelCancellationBookings() {
                smsCalls.incrementAndGet();
            }
        };
        wirePage(page, BookingControllerViewScope.class);
        page.setBillSession(copy);
        page.setComment("test");
        page.setCancelPaymentMethod(cancelMethod);
        List<String> messages = click(actionFor(copy, page::cancelAgentPaidBill, page::cancelCashFlowBill,
                page::cancelBookingBill, page::cancelCreditPaidBill));
        return new Outcome(messages, page.getComment(), page.isPrintPreviewC());
    }

    private Outcome byMonth(BillSession copy) {
        BookingControllerViewScopeMonth page = new BookingControllerViewScopeMonth() {
            @Override
            public void sendSmsOnChannelCancellationBookings() {
                smsCalls.incrementAndGet();
            }
        };
        wirePage(page, BookingControllerViewScopeMonth.class);
        page.setBillSession(copy);
        page.setComment("test");
        page.setCancelPaymentMethod(cancelMethod);
        List<String> messages = click(page::channelBookingCancel);
        return new Outcome(messages, page.getComment(), page.isPrintPreviewC());
    }

    private static Runnable actionFor(BillSession bs, Runnable agent, Runnable cash, Runnable unpaid, Runnable settled) {
        switch (bs.getBill().getBillType()) {
            case ChannelAgent:
                return agent;
            case ChannelCash:
                return cash;
            default:
                return bs.getBill().getPaidBill() == null ? unpaid : settled;
        }
    }

    private Map<String, Page> pages() {
        Map<String, Page> pages = new LinkedHashMap<>();
        pages.put("Manage Booking", this::manageBooking);
        pages.put("Past Bookings", this::pastBookings);
        pages.put("By Date", this::byDate);
        pages.put("By Month", this::byMonth);
        return pages;
    }

    // ---- bookings ----
    private BillSession saved(BillType type, PaymentMethod method) {
        Bill bill = new BilledBill();
        bill.setId(nextId.getAndIncrement());
        existingBills.add(bill.getId());
        bill.setBillType(type);
        bill.setPaymentMethod(method);
        bill.setNetTotal(1500);
        bill.setPaidAmount(type == BillType.ChannelOnCall ? 0 : 1500);
        BillItem item = new BillItem();
        item.setId(nextId.getAndIncrement());
        item.setBill(bill);
        savedItems.add(item);
        for (double value : new double[]{500, 1000}) {
            BillFee fee = new BillFee();
            fee.setId(nextId.getAndIncrement());
            fee.setBill(bill);
            fee.setBillItem(item);
            fee.setFeeValue(value);
            savedFees.add(fee);
        }
        bill.setSingleBillItem(item);
        BillSession bs = new BillSession();
        bs.setId(nextId.getAndIncrement());
        bs.setBill(bill);
        bs.setBillItem(item);
        bill.setSingleBillSession(bs);
        savedBills.put(bill.getId(), bill);
        savedSessions.put(bs.getId(), bs);
        return bs;
    }

    private BillSession cash() {
        BillSession bs = saved(BillType.ChannelCash, PaymentMethod.Cash);
        bs.setPaidBillSession(bs);
        return bs;
    }

    private BillSession agent() {
        BillSession bs = saved(BillType.ChannelAgent, PaymentMethod.Agent);
        bs.getBill().setPaidBill(bs.getBill());
        bs.setPaidBillSession(bs);
        return bs;
    }

    private BillSession unpaid() {
        return saved(BillType.ChannelOnCall, PaymentMethod.OnCall);
    }

    private void settle(BillSession bs) {
        BillSession paid = saved(BillType.ChannelPaid, PaymentMethod.Cash);
        paid.getBill().setReferenceBill(bs.getBill());
        bs.getBill().setPaidAmount(1500);
        bs.getBill().setPaidBill(paid.getBill());
        bs.setPaidBillSession(paid);
    }

    private BillSession settled() {
        BillSession bs = unpaid();
        settle(bs);
        return bs;
    }

    private BillSession settledThenMoved() {
        BillSession old = settled();
        BillSession moved = unpaid();
        moved.getBill().setPaidAmount(1500);
        moved.getBill().setPaidBill(old.getBill().getPaidBill());
        moved.setPaidBillSession(old.getPaidBillSession());
        link(old, moved);
        return moved;
    }

    /** A cash booking moved on By Month: a new bill that pays itself, and the old bill in the paid session. */
    private BillSession cashMovedOnByMonth() {
        BillSession old = cash();
        BillSession moved = saved(BillType.ChannelResheduleWithOutPayment, PaymentMethod.Cash);
        moved.getBill().setPaidBill(moved.getBill());
        moved.setPaidBillSession(old);
        link(old, moved);
        return moved;
    }

    private static void link(BillSession old, BillSession moved) {
        old.setRescheduledToBillSession(moved);
        moved.setRescheduledFromBillSession(old);
    }

    private List<Supplier<BillSession>> everyKind() {
        return Arrays.asList(this::cash, this::agent, this::unpaid, this::settled, this::settledThenMoved);
    }

    private static boolean hasSeparatePaidBill(BillSession bs) {
        return bs.getBill().getPaidBill() != null && bs.getBill().getPaidBill() != bs.getBill();
    }

    // ---- page copies ----
    /** A detached copy, with empty lists. */
    private static Bill copy(Bill b, Map<Object, Object> done) {
        if (b == null) {
            return null;
        }
        if (done.containsKey(b)) {
            return (Bill) done.get(b);
        }
        Bill c = new BilledBill();
        done.put(b, c);
        c.setId(b.getId());
        c.setBillType(b.getBillType());
        c.setBillTypeAtomic(b.getBillTypeAtomic());
        c.setPaymentMethod(b.getPaymentMethod());
        c.setNetTotal(b.getNetTotal());
        c.setPaidAmount(b.getPaidAmount());
        c.setCancelled(b.isCancelled());
        c.setRefunded(b.isRefunded());
        c.setSingleBillItem(b.getSingleBillItem());
        c.setPaidBill(copy(b.getPaidBill(), done));
        c.setReferenceBill(copy(b.getReferenceBill(), done));
        c.setOnlineBooking(b.getOnlineBooking());
        c.setCreditCompany(b.getCreditCompany());
        c.setToStaff(b.getToStaff());
        return c;
    }

    private static BillSession copy(BillSession s, Map<Object, Object> done) {
        if (s == null) {
            return null;
        }
        if (done.containsKey(s)) {
            return (BillSession) done.get(s);
        }
        BillSession c = new BillSession();
        done.put(s, c);
        c.setId(s.getId());
        c.setBill(copy(s.getBill(), done));
        c.setBillItem(s.getBillItem());
        c.setPaidBillSession(copy(s.getPaidBillSession(), done));
        c.setRescheduledToBillSession(copy(s.getRescheduledToBillSession(), done));
        c.setRescheduledFromBillSession(copy(s.getRescheduledFromBillSession(), done));
        return c;
    }

    private static BillSession open(BillSession saved) {
        return copy(saved, new IdentityHashMap<>());
    }

    // ---- checks ----
    private void assertDone(String at, BillSession saved, int expectedCancelBills, Outcome o) {
        assertTrue(saved.getBill().isCancelled(), at + o.messages);
        assertNotNull(saved.getBill().getCancelledBill(), at);
        assertEquals(expectedCancelBills, cancelBills.get(), at);
        assertNull(o.comment, at);
        assertTrue(o.printPanel, at);
    }

    private void assertRefused(String at, String message, Page page, BillSession copy) {
        int w = writes.get();
        int d = drawerCalls.get();
        int s = smsCalls.get();
        assertRefusal(at, message, page.cancel(copy), w, d, s);
    }

    private void assertRefusal(String at, String message, Outcome o, int writesBefore, int drawerBefore, int smsBefore) {
        assertEquals(Collections.singletonList(message), o.messages, at);
        assertEquals(writesBefore, writes.get(), at + ": writes");
        assertEquals(drawerBefore, drawerCalls.get(), at + ": drawer");
        assertEquals(smsBefore, smsCalls.get(), at + ": SMS");
        assertEquals("test", o.comment, at);
        assertFalse(o.printPanel, at);
    }

    /** Opens the page, changes the saved booking, clicks Cancel. */
    private void assertRefusedAfter(Supplier<BillSession> booking, Consumer<BillSession> change, String message) {
        pages().forEach((name, page) -> {
            BillSession saved = booking.get();
            BillSession copy = open(saved);
            change.accept(saved);
            assertRefused(name + ", " + copy.getBill().getBillType(), message, page, copy);
        });
    }

    private void payDoctor(Bill bill, double amount) {
        for (BillFee f : snapshot(savedFees)) {
            if (f.getBill() == bill && f.getFeeValue() == 1000) {
                f.setPaidValue(amount);
            }
        }
    }

    // ---- tests ----
    @Test
    public void cancelState_onEveryPageAndPath() {
        for (Supplier<BillSession> kind : everyKind()) {
            pages().forEach((firstName, first) -> pages().forEach((secondName, second) -> {
                BillSession saved = kind.get();
                BillSession copy1 = open(saved);
                BillSession copy2 = open(saved);
                String at = saved.getBill().getBillType() + ", " + firstName + ", then " + secondName;
                cancelBills.set(0);
                int expected = hasSeparatePaidBill(saved) ? 2 : 1;
                assertDone(at, saved, expected, first.cancel(copy1));
                assertRefused(at, CANCELLED, second, copy2);
            }));
        }
    }

    @Test
    public void cashBookingMovedOnByMonth_bothBillsAreCancelledOnce() {
        for (String name : new String[]{"Manage Booking", "By Month"}) {
            Page page = pages().get(name);
            BillSession saved = cashMovedOnByMonth();
            Bill old = saved.getPaidBillSession().getBill();
            BillSession copy1 = open(saved);
            BillSession copy2 = open(saved);
            cancelBills.set(0);
            int payments = savedPayments.size();
            assertDone(name, saved, 2, page.cancel(copy1));
            assertTrue(old.isCancelled());
            assertEquals(payments + 1, savedPayments.size());
            assertRefused(name, CANCELLED, page, copy2);
        }
    }

    @Test
    public void cancelState_withTwoThreads() throws Exception {
        slowWrites = true;
        for (Supplier<BillSession> kind : everyKind()) {
            for (Page other : pages().values()) {
                BillSession saved = kind.get();
                List<BillSession> copies = Arrays.asList(open(saved), open(saved));
                List<Page> clicked = Arrays.asList(this::byDate, other);
                int expectedBills = hasSeparatePaidBill(saved) ? 2 : 1;
                int expectedPayments = saved.getBill().getPaidAmount() == 0 ? 0 : 1;
                cancelBills.set(0);
                int payments = savedPayments.size();
                CountDownLatch start = new CountDownLatch(1);
                List<Outcome> outcomes = Collections.synchronizedList(new ArrayList<>());
                List<Throwable> failures = Collections.synchronizedList(new ArrayList<>());
                List<Thread> threads = new ArrayList<>();
                for (int i = 0; i < 2; i++) {
                    int n = i;
                    Thread t = new Thread(() -> {
                        try {
                            start.await();
                            outcomes.add(clicked.get(n).cancel(copies.get(n)));
                        } catch (Throwable e) {
                            failures.add(e);
                        }
                    });
                    threads.add(t);
                    t.start();
                }
                start.countDown();
                for (Thread t : threads) {
                    t.join(20000);
                }
                assertTrue(failures.isEmpty(), failures.toString());
                assertEquals(2, outcomes.size());
                assertEquals(1, outcomes.stream().filter(o -> o.messages.equals(Collections.singletonList(CANCELLED))).count());
                assertEquals(1, outcomes.stream().filter(o -> o.printPanel).count());
                assertEquals(expectedBills, cancelBills.get());
                assertEquals(payments + expectedPayments, savedPayments.size());
            }
        }
    }

    @Test
    public void cancelState_withSettle() throws Exception {
        for (Page page : pages().values()) {
            BillSession saved = unpaid();
            BillSession copy = open(saved);
            int w = writes.get();
            int d = drawerCalls.get();
            int s = smsCalls.get();
            List<Outcome> outcomes = Collections.synchronizedList(new ArrayList<>());
            Thread cancel = new Thread(() -> outcomes.add(page.cancel(copy)));
            // The lock that Settle holds on this booking.
            synchronized (BookingControllerViewScope.settleLock(saved.getBill().getId())) {
                cancel.start();
                long end = System.currentTimeMillis() + 10000;
                while (cancel.getState() != Thread.State.BLOCKED && System.currentTimeMillis() < end) {
                    Thread.sleep(5);
                }
                assertEquals(Thread.State.BLOCKED, cancel.getState());
                settle(saved);
            }
            cancel.join(20000);
            assertRefusal("settle first", CHANGED, outcomes.get(0), w, d, s);
            assertFalse(saved.getBill().isCancelled());
        }
    }

    @Test
    public void bookingChangedAfterThePageWasOpened_isRefused() {
        assertRefusedAfter(this::unpaid, this::settle, CHANGED);
        assertRefusedAfter(this::settled, bs -> bs.getBill().setPaidBill(null), CHANGED);
        assertRefusedAfter(this::settled, bs -> bs.getBill().getPaidBill().setCancelled(true), CANCELLED);
        assertRefusedAfter(this::settled, bs -> bs.getBill().getPaidBill().setRefunded(true), REFUNDED);
        assertRefusedAfter(this::cash, bs -> bs.setRetired(true), CHANGED);
        for (Supplier<BillSession> kind : everyKind()) {
            assertRefusedAfter(kind, bs -> bs.getBill().setRefunded(true), REFUNDED);
            assertRefusedAfter(kind, bs -> link(bs, unpaid()), ChannelRescheduleRules.RESCHEDULED_AWAY_MESSAGE);
            assertRefusedAfter(kind, bs -> savedBills.remove(bs.getBill().getId()), CHANGED);
        }
    }

    @Test
    public void doctorPaid_isRefusedOnEveryPageAndPath() {
        for (Supplier<BillSession> kind : everyKind()) {
            for (double amount : new double[]{1000, 250}) {
                assertRefusedAfter(kind, bs -> {
                    Bill paid = bs.getBill().getPaidBill();
                    payDoctor(paid == null ? bs.getBill() : paid, amount);
                }, DOCTOR);
            }
        }
    }

    @Test
    public void movedCashBooking_doctorPaidOnTheOldBill_isRefused() {
        for (String name : new String[]{"Manage Booking", "By Month"}) {
            BillSession saved = cashMovedOnByMonth();
            BillSession copy = open(saved);
            payDoctor(saved.getPaidBillSession().getBill(), 1000);
            assertRefused(name, DOCTOR, pages().get(name), copy);
        }
    }

    @Test
    public void doctorPaymentCancelled_theCancelGoesOn() {
        pages().forEach((name, page) -> {
            BillSession saved = settled();
            payDoctor(saved.getBill().getPaidBill(), 1000);
            assertRefused(name, DOCTOR, page, open(saved));
            payDoctor(saved.getBill().getPaidBill(), 0);
            cancelBills.set(0);
            assertDone(name, saved, 2, page.cancel(open(saved)));
        });
    }

    @Test
    public void onlineBooking_everyBillOfItIsCancelled() {
        for (String name : new String[]{"By Date", "By Month"}) {
            BillSession saved = agent();
            saved.getBill().setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT);
            Bill onlineBill = saved(BillType.ChannelAgent, PaymentMethod.Agent).getBill();
            OnlineBooking online = new OnlineBooking();
            onlineBill.setOnlineBooking(online);
            saved.getBill().setReferenceBill(onlineBill);
            cancelBills.set(0);
            assertDone(name, saved, 1, pages().get(name).cancel(open(saved)));
            assertTrue(onlineBill.isCancelled());
            assertNull(onlineBill.getCancelledBill());
            assertTrue(online.isCanceled());
            assertEquals(BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT_ONLINE_BOOKING,
                    saved.getBill().getCancelledBill().getBillTypeAtomic());
        }
    }

    @Test
    public void cashBookingWithNoPaidBill_isSavedAsItsOwnPaidBill() {
        pages().forEach((name, page) -> {
            BillSession saved = cash();
            cancelBills.set(0);
            assertDone(name, saved, 1, page.cancel(open(saved)));
            assertSame(saved.getBill(), saved.getBill().getPaidBill(), name);
        });
    }

    // ---- a stop after each save, then the same booking again ----
    /**
     * Stops the cancel after 0, 1, 2 ... saves, then clicks Cancel again: on the same page object, or on
     * a page opened again. Counts the payments, drawer updates and balance changes of both clicks.
     */
    private void assertStopAfterEachSave(String at, Page page, Supplier<BillSession> kind, int expectedPayments, boolean usesDrawer) {
        for (boolean samePage : new boolean[]{true, false}) {
            boolean completed = false;
            for (int saves = 0; !completed; saves++) {
                assertTrue(saves < 60, at);
                BillSession saved = kind.get();
                Bill booking = saved.getBill();
                Bill paid = booking.getPaidBill();
                Bill old = saved.getPaidBillSession() == null ? null : saved.getPaidBillSession().getBill();
                BillSession copy = open(saved);
                int payments = savedPayments.size();
                int drawers = drawerCalls.get();
                int sms = smsCalls.get();
                balanceCalls = 0;
                savedStaff.setCurrentCreditValue(5000);
                savesLeft = saves;
                try {
                    page.cancel(copy);
                    completed = true;
                } catch (Stopped e) {
                    assertEquals(sms, smsCalls.get(), at);
                }
                savesLeft = -1;
                String where = at + ", samePage " + samePage + ", stop after " + saves;
                boolean cancelSaved = booking.isCancelled() || (paid != null && paid.isCancelled()) || (old != null && old.isCancelled());
                int moneyRows = savedPayments.size() - payments + drawerCalls.get() - drawers + balanceCalls;
                assertTrue(moneyRows == 0 || cancelSaved, where);
                assertTrue(savedStaff.getCurrentCreditValue() == 5000 || cancelSaved, where);

                BillSession again = samePage ? copy : open(saved);
                if (cancelSaved) {
                    double credit = savedStaff.getCurrentCreditValue();
                    int balances = balanceCalls;
                    int paymentsBefore = savedPayments.size();
                    assertRefused(where, CANCELLED, page, again);
                    assertEquals(paymentsBefore, savedPayments.size(), where);
                    assertEquals(balances, balanceCalls, where);
                    assertEquals(credit, savedStaff.getCurrentCreditValue(), where);
                } else {
                    page.cancel(again);
                    assertTrue(booking.isCancelled(), where);
                    assertEquals(payments + expectedPayments, savedPayments.size(), where);
                }
                assertTrue(savedPayments.size() - payments <= expectedPayments, where);
                assertTrue(drawerCalls.get() - drawers <= (usesDrawer ? expectedPayments : 0), where);
                assertTrue(balanceCalls <= 1, where);
                if (completed) {
                    assertEquals(payments + expectedPayments, savedPayments.size(), where);
                    assertEquals(drawers + (usesDrawer ? expectedPayments : 0), drawerCalls.get(), where);
                }
            }
        }
    }

    private BillSession agentWithAgency() {
        BillSession bs = agent();
        bs.getBill().setCreditCompany(new Institution());
        return bs;
    }

    @Test
    public void stopAfterEachSave_thenAgain_onEveryPageAndPath() {
        pages().forEach((name, page) -> {
            boolean drawerPage = "By Date".equals(name);
            assertStopAfterEachSave(name + ", cash", page, this::cash, 1, drawerPage);
            assertStopAfterEachSave(name + ", agent", page, this::agent, 1, drawerPage);
            assertStopAfterEachSave(name + ", unpaid", page, this::unpaid, 0, drawerPage);
            assertStopAfterEachSave(name + ", settled", page, this::settled, 1, drawerPage);
            assertStopAfterEachSave(name + ", settled then moved", page, this::settledThenMoved, 1, drawerPage);
            if (!drawerPage) {
                assertStopAfterEachSave(name + ", cash moved on By Month", page, this::cashMovedOnByMonth, 1, false);
            }
        });
    }

    @Test
    public void stopAfterEachSave_agencyBalance() {
        cancelMethod = PaymentMethod.Agent;
        pages().forEach((name, page) -> {
            assertStopAfterEachSave(name + ", to the agency", page, this::agentWithAgency, 1, false);
            assertEquals(1, balanceCalls, name);
        });
    }

    private BillSession staffBooking(BillType type) {
        BillSession bs = saved(type, PaymentMethod.Staff);
        if (type != BillType.ChannelStaff) {
            bs.setPaidBillSession(bs);
        }
        savedStaff.setId(77L);
        Staff onPage = new Staff();
        onPage.setId(77L);
        onPage.setCurrentCreditValue(9000);
        bs.getBill().setToStaff(onPage);
        return bs;
    }

    @Test
    public void staffCredit_isGivenBackOnceOnTheSavedRecord_byDate() {
        cancelMethod = PaymentMethod.Staff;
        for (BillType type : new BillType[]{BillType.ChannelStaff, BillType.ChannelCash}) {
            assertStopAfterEachSave("By Date, " + type, this::byDate, () -> staffBooking(type), type == BillType.ChannelStaff ? 0 : 1, true);
            assertEquals(3500, savedStaff.getCurrentCreditValue(), type.toString());
        }
    }

    @Test
    public void aMissingBillNumber_isRefusedBeforeTheFirstSave() {
        pages().forEach((name, page) -> {
            for (Supplier<BillSession> kind : everyKind()) {
                BillSession first = kind.get();
                int needed = hasSeparatePaidBill(first) ? 4 : 2;
                for (int given = 0; given < needed; given++) {
                    BillSession saved = kind.get();
                    numbersLeft = given;
                    assertRefused(name + ", " + given + " numbers", "The cancel bill has no bill number. The booking was not cancelled.",
                            page, open(saved));
                    assertFalse(saved.getBill().isCancelled());
                }
                numbersLeft = -1;
            }
        });
    }
}
