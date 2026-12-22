package com.divudi.bean.channel;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.cashTransaction.DrawerController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.service.ChannelService;
import com.divudi.service.channel.ChannelCancelStateService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The records that the cancel of a settled channel booking writes, on the
 * three pages (#27158). The facades keep the new records in lists.
 */
public class ChannelSettledBookingCancelTest {

    private static final double HOSPITAL_FEE = 500.0;
    private static final double DOCTOR_FEE = 1000.0;
    private static final double TOTAL = HOSPITAL_FEE + DOCTOR_FEE;

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final List<Bill> newBills = new ArrayList<>();
    private final List<BillItem> newItems = new ArrayList<>();
    private final List<BillSession> newSessions = new ArrayList<>();
    private final List<Payment> newPayments = new ArrayList<>();
    private final List<BillFee> savedFees = new ArrayList<>();
    private final List<BillFee> newFees = new ArrayList<>();
    private final List<Bill> cancelledStatesSaved = new ArrayList<>();
    private final List<String> saves = new ArrayList<>();
    private final List<String> writes = new ArrayList<>();
    private Bill failOnSaveOf;
    private final Map<Long, Bill> originals = new HashMap<>();
    private Bill followedBooking;
    private int stopAtWrite = -1;
    private boolean noBillNumber;
    private int smsCalls;
    private int drawerCalls;
    private long nextId = 1000;

    @BeforeEach
    public void setUp() {
        faces.install();
    }

    @AfterEach
    public void tearDown() {
        faces.uninstall();
    }

    /** Keeps the order of the writes of the followed booking, and stops the cancel at the given write. */
    private void write(Bill bill, String what) {
        if (followedBooking == null) {
            return;
        }
        if (writes.size() == stopAtWrite) {
            throw new IllegalStateException("write stopped by the test");
        }
        Bill original = bill instanceof CancelledBill ? bill.getBilledBill() : bill;
        writes.add((original == followedBooking ? "booking " : "paid ") + what);
    }

    // ---- fakes ----
    private final BillFacade billFacade = new BillFacade() {
        @Override
        public void create(Bill b) {
            write(b, "cancel bill");
            b.setId(nextId++);
            newBills.add(b);
        }

        @Override
        public void edit(Bill b) {
            assertNotNull(b.getId());
            assertFalse(originals.containsKey(b.getId()), "saved by ChannelCancelStateService");
        }
    };

    private final BillItemFacade billItemFacade = new BillItemFacade() {
        @Override
        public void create(BillItem bi) {
            write(bi.getBill(), "item");
            bi.setId(nextId++);
            newItems.add(bi);
        }

        @Override
        public void edit(BillItem bi) {
            assertNotNull(bi.getId());
        }
    };

    private final BillSessionFacade billSessionFacade = new BillSessionFacade() {
        @Override
        public void create(BillSession bs) {
            write(bs.getBill(), "session");
            bs.setId(nextId++);
            newSessions.add(bs);
        }

        @Override
        public void edit(BillSession bs) {
            write(bs.getBill(), "link");
            assertNotNull(bs.getId());
        }
    };

    private final BillFeeFacade billFeeFacade = new BillFeeFacade() {
        @Override
        public void create(BillFee bf) {
            write(bf.getBill(), "fee");
            bf.setId(nextId++);
            savedFees.add(bf);
            newFees.add(bf);
        }

        @Override
        public List<BillFee> findByJpql(String jpql) {
            long id = Long.parseLong(jpql.substring(jpql.lastIndexOf('=') + 1).trim());
            boolean byItem = jpql.contains("bf.billItem.id=");
            List<BillFee> found = new ArrayList<>();
            for (BillFee bf : savedFees) {
                Long owner = byItem ? bf.getBillItem().getId() : bf.getBill().getId();
                if (owner == id) {
                    found.add(bf);
                }
            }
            return found;
        }
    };

    private final PaymentFacade paymentFacade = new PaymentFacade() {
        @Override
        public void create(Payment p) {
            write(p.getBill(), "payment");
            p.setId(nextId++);
            newPayments.add(p);
            saves.add("payment");
        }

        @Override
        public void edit(Payment p) {
            assertNotNull(p.getId());
        }
    };

    private final BillNumberGenerator numbers = new BillNumberGenerator() {
        @Override
        public synchronized String institutionBillNumberGenerator(Institution i, List<BillType> t, BillClassType c, String s) {
            return noBillNumber ? "" : "N" + nextId++;
        }

        @Override
        public synchronized String departmentBillNumberGenerator(Institution i, Department d, List<BillType> t, BillClassType c, String s) {
            return noBillNumber ? "" : "N" + nextId++;
        }
    };

    private final ChannelService channelService = new ChannelService() {
        @Override
        public boolean isDoctorPaidForCancel(BillSession bs) {
            return false;
        }

        @Override
        public List<Payment> createPaymentForChannelAppoinmentCancellation(Bill cancelBill, PaymentMethod method, PaymentMethodData data, SessionController session) {
            Payment p = new Payment();
            p.setBill(cancelBill);
            p.setPaymentMethod(method);
            p.setPaidValue(0 - Math.abs(cancelBill.getNetTotal()));
            paymentFacade.create(p);
            return Collections.singletonList(p);
        }
    };

    private final ChannelCancelStateService cancelState = new ChannelCancelStateService() {
        @Override
        public String refusal(BillSession onPage, boolean withPaidSession) {
            Bill bill = onPage.getBill();
            boolean cancelled = bill.isCancelled() || (bill.getPaidBill() != null && bill.getPaidBill().isCancelled());
            return cancelled ? "Already Cancelled" : null;
        }

        @Override
        public void saveCancelled(Long billId, Bill cancelBill, boolean paysItself) {
            Bill b = originals.get(billId);
            if (b == failOnSaveOf) {
                throw new IllegalStateException("save stopped by the test");
            }
            write(b, "cancelled");
            assertNotNull(cancelBill.getId(), "the cancel bill is saved first");
            cancelledStatesSaved.add(b);
            saves.add("cancelled");
        }
    };

    private final DrawerController drawer = new DrawerController() {
        @Override
        public void updateDrawerForOuts(List<Payment> payments) {
            drawerCalls++;
        }
    };

    private final SessionController session = new SessionController() {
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

    private <T> T withFakes(T page) throws Exception {
        Object[] fakes = {billFacade, billItemFacade, billSessionFacade, billFeeFacade, paymentFacade, numbers, channelService, cancelState, drawer, session};
        Class<?> type = page.getClass().isAnonymousClass() ? page.getClass().getSuperclass() : page.getClass();
        for (Field f : type.getDeclaredFields()) {
            for (Object fake : fakes) {
                if (f.getType() != Object.class && f.getType() == fake.getClass().getSuperclass()) {
                    f.setAccessible(true);
                    f.set(page, fake);
                }
            }
        }
        return page;
    }

    // ---- data ----
    private BillSession savedBooking(BillType type, PaymentMethod method) {
        Bill bill = new BilledBill();
        bill.setId(nextId++);
        originals.put(bill.getId(), bill);
        bill.setBillType(type);
        bill.setPaymentMethod(method);
        bill.setNetTotal(TOTAL);
        bill.setTotal(TOTAL);
        bill.setPaidAmount(TOTAL);
        BillItem item = new BillItem();
        item.setId(nextId++);
        item.setBill(bill);
        item.setNetValue(TOTAL);
        bill.setSingleBillItem(item);
        for (double value : new double[]{HOSPITAL_FEE, DOCTOR_FEE}) {
            BillFee fee = new BillFee();
            fee.setId(nextId++);
            fee.setBill(bill);
            fee.setBillItem(item);
            fee.setFeeValue(value);
            savedFees.add(fee);
        }
        BillSession bs = new BillSession();
        bs.setId(nextId++);
        bs.setBill(bill);
        bs.setBillItem(item);
        bill.setSingleBillSession(bs);
        return bs;
    }

    private BillSession settledOnCall() {
        BillSession booking = savedBooking(BillType.ChannelOnCall, PaymentMethod.OnCall);
        BillSession paid = savedBooking(BillType.ChannelPaid, PaymentMethod.Cash);
        booking.getBill().setPaidBill(paid.getBill());
        booking.setPaidBillSession(paid);
        return booking;
    }

    private BillSession cashMovedOnByMonth() {
        BillSession old = savedBooking(BillType.ChannelCash, PaymentMethod.Cash);
        old.getBill().setPaidBill(old.getBill());
        old.setPaidBillSession(old);
        BillSession moved = savedBooking(BillType.ChannelResheduleWithOutPayment, PaymentMethod.Cash);
        moved.getBill().setPaidBill(moved.getBill());
        moved.setPaidBillSession(old);
        return moved;
    }

    private ChannelBillController oldPage(BillSession bs) throws Exception {
        ChannelBillController page = withFakes(new ChannelBillController());
        page.setBillSession(bs);
        page.setComment("test");
        page.setCancelPaymentMethod(PaymentMethod.Cash);
        return page;
    }

    private BookingControllerViewScope byDate(BillSession bs) throws Exception {
        BookingControllerViewScope page = withFakes(new BookingControllerViewScope() {
            @Override
            public void sendSmsOnChannelCancellationBookings() {
                smsCalls++;
            }
        });
        page.setBillSession(bs);
        page.setComment("test");
        page.setCancelPaymentMethod(PaymentMethod.Cash);
        return page;
    }

    private BookingControllerViewScopeMonth byMonth(BillSession bs) throws Exception {
        BookingControllerViewScopeMonth page = withFakes(new BookingControllerViewScopeMonth() {
            @Override
            public void sendSmsOnChannelCancellationBookings() {
                smsCalls++;
            }
        });
        page.setBillSession(bs);
        page.setComment("test");
        page.setCancelPaymentMethod(PaymentMethod.Cash);
        return page;
    }

    private void cancelOnOldPage(BillSession bs) throws Exception {
        oldPage(bs).channelBookingCancel();
    }

    private void cancelOnByDate(BillSession bs) throws Exception {
        byDate(bs).cancelCreditPaidBill();
    }

    private void cancelOnByMonth(BillSession bs) throws Exception {
        byMonth(bs).channelBookingCancel();
    }

    // ---- checks ----
    private void assertTwoCompleteCancelBills(Bill booking, Bill other) {
        assertEquals(2, newBills.size(), "cancel bills");
        assertEquals(2, newItems.size(), "items");
        assertEquals(4, newFees.size(), "fees");
        assertEquals(2, newSessions.size(), "sessions");
        for (Bill original : new Bill[]{booking, other}) {
            assertTrue(original.isCancelled());
            Bill cancel = original.getCancelledBill();
            assertTrue(cancel instanceof CancelledBill);
            assertTrue(newBills.contains(cancel));
            assertSame(original, cancel.getBilledBill());
            assertEquals(-TOTAL, cancel.getNetTotal(), 0.001);
            assertEquals(1, newItems.stream().filter(i -> i.getBill() == cancel).count(), "one item on each cancel bill");
            assertEquals(2, newFees.stream().filter(f -> f.getBill() == cancel).count(), "each fee once");
            assertEquals(-TOTAL, newFees.stream().filter(f -> f.getBill() == cancel).mapToDouble(BillFee::getFeeValue).sum(), 0.001);
            assertEquals(1, newSessions.stream().filter(s -> s.getBill() == cancel).count());
        }
        for (BillFee f : newFees) {
            assertSame(f.getBill(), f.getBillItem().getBill());
        }
        for (BillSession s : newSessions) {
            assertSame(s.getBill(), s.getBillItem().getBill());
        }
    }

    private void assertOnePaymentOn(Bill cancel) {
        assertEquals(1, newPayments.size(), "payments");
        assertEquals(-TOTAL, newPayments.get(0).getPaidValue(), 0.001);
        assertSame(cancel, newPayments.get(0).getBill());
    }

    /**
     * The paid bill is saved as cancelled before the booking and before the
     * payment, each one time. The last saved state of both is cancelled.
     */
    private void assertPaidBillCancelledFirst(Bill booking) {
        assertEquals(2, cancelledStatesSaved.size());
        assertSame(booking.getPaidBill(), cancelledStatesSaved.get(0));
        assertSame(booking, cancelledStatesSaved.get(1));
        assertEquals("cancelled", saves.get(0));
        assertEquals(1, Collections.frequency(saves, "payment"));
    }

    private interface Cancel {

        void on(BillSession bs) throws Exception;
    }

    private void assertStoppedCancelLeavesPaidBillCancelled(Cancel page) throws Exception {
        BillSession bs = settledOnCall();
        Bill booking = bs.getBill();
        // The page session can hold another copy of the paid bill.
        Bill otherCopy = new BilledBill();
        otherCopy.setId(booking.getPaidBill().getId());
        otherCopy.setBillType(BillType.ChannelPaid);
        bs.getPaidBillSession().setBill(otherCopy);
        failOnSaveOf = booking;
        assertThrows(IllegalStateException.class, () -> page.on(bs));
        assertEquals(Collections.singletonList(booking.getPaidBill()), cancelledStatesSaved);

        // A second try after the stop writes no second cancel and no second payment.
        failOnSaveOf = null;
        booking.setCancelled(false);
        int bills = newBills.size();
        int payments = newPayments.size();
        page.on(bs);
        assertEquals(bills, newBills.size());
        assertEquals(payments, newPayments.size());
        assertTrue(faces.messages.contains("Already Cancelled"));
    }

    @Test
    public void stoppedCancel_oldPage() throws Exception {
        assertStoppedCancelLeavesPaidBillCancelled(this::cancelOnOldPage);
    }

    @Test
    public void stoppedCancel_byDate() throws Exception {
        assertStoppedCancelLeavesPaidBillCancelled(this::cancelOnByDate);
    }

    @Test
    public void stoppedCancel_byMonth() throws Exception {
        assertStoppedCancelLeavesPaidBillCancelled(this::cancelOnByMonth);
    }

    @Test
    public void settledBooking_oldPage() throws Exception {
        BillSession bs = settledOnCall();
        cancelOnOldPage(bs);
        assertTwoCompleteCancelBills(bs.getBill(), bs.getBill().getPaidBill());
        assertPaidBillCancelledFirst(bs.getBill());
        assertOnePaymentOn(bs.getBill().getCancelledBill());
    }

    @Test
    public void settledBooking_byMonth() throws Exception {
        BillSession bs = settledOnCall();
        cancelOnByMonth(bs);
        assertTwoCompleteCancelBills(bs.getBill(), bs.getBill().getPaidBill());
        assertPaidBillCancelledFirst(bs.getBill());
        assertOnePaymentOn(bs.getBill().getCancelledBill());
    }

    @Test
    public void settledBooking_byDate() throws Exception {
        BillSession bs = settledOnCall();
        cancelOnByDate(bs);
        assertTwoCompleteCancelBills(bs.getBill(), bs.getBill().getPaidBill());
        assertPaidBillCancelledFirst(bs.getBill());
        assertOnePaymentOn(bs.getBill().getPaidBill().getCancelledBill());
        assertEquals(1, drawerCalls);
    }

    @Test
    public void cashBookingMovedOnByMonth_oldBillIsAlsoCancelled_byMonth() throws Exception {
        BillSession bs = cashMovedOnByMonth();
        cancelOnByMonth(bs);
        assertTwoCompleteCancelBills(bs.getBill(), bs.getPaidBillSession().getBill());
        // As before: the old bill, then the payment, then the booking.
        assertEquals(Arrays.asList(bs.getPaidBillSession().getBill(), bs.getBill()), cancelledStatesSaved);
        assertEquals(Arrays.asList("cancelled", "payment", "cancelled"), saves);
        assertOnePaymentOn(bs.getBill().getCancelledBill());
    }

    @Test
    public void cashBookingMovedOnByMonth_oldBillIsAlsoCancelled_oldPage() throws Exception {
        BillSession bs = cashMovedOnByMonth();
        cancelOnOldPage(bs);
        assertTwoCompleteCancelBills(bs.getBill(), bs.getPaidBillSession().getBill());
        // As before: the old bill, then the payment, then the booking.
        assertEquals(Arrays.asList(bs.getPaidBillSession().getBill(), bs.getBill()), cancelledStatesSaved);
        assertEquals(Arrays.asList("cancelled", "payment", "cancelled"), saves);
        assertOnePaymentOn(bs.getBill().getCancelledBill());
    }

    @Test
    public void secondCancelOfTheSameBooking_writesNothing() throws Exception {
        BillSession bs = settledOnCall();
        cancelOnByMonth(bs);
        cancelOnByMonth(bs);
        cancelOnOldPage(bs);
        assertEquals(2, newBills.size());
        assertEquals(1, newPayments.size());
        assertTrue(faces.messages.contains("Already Cancelled"));
    }

    @Test
    public void cashBooking_hasOneCancelBill() throws Exception {
        BillSession bs = savedBooking(BillType.ChannelCash, PaymentMethod.Cash);
        cancelOnByMonth(bs);
        assertEquals(1, newBills.size());
        assertEquals(1, newItems.size());
        assertEquals(2, newFees.size());
        assertOnePaymentOn(bs.getBill().getCancelledBill());
    }

    // ---- order of the writes, and a stop at each write ----
    private static final List<String> PAID_FIRST = Arrays.asList(
            "paid cancel bill", "paid item", "paid fee", "paid fee", "paid session", "paid link", "paid cancelled");

    private static List<String> order(String... bookingWrites) {
        List<String> all = new ArrayList<>(PAID_FIRST);
        all.addAll(Arrays.asList(bookingWrites));
        return all;
    }

    /** Old page and By Month: the payment is on the cancel bill of the booking. */
    private static final List<String> OLD_AND_MONTH = order("booking cancel bill", "booking payment",
            "booking item", "booking fee", "booking fee", "booking session", "booking cancelled", "booking link");

    /** By Date: the payment is on the cancel bill of the paid bill. */
    private static final List<String> BY_DATE = order("booking cancel bill",
            "booking item", "booking fee", "booking fee", "booking session", "booking cancelled", "booking link", "paid payment");

    private void assertWritesAndStops(List<String> expected, Cancel page) throws Exception {
        for (int stop = 0; stop <= expected.size(); stop++) {
            BillSession bs = settledOnCall();
            Bill booking = bs.getBill();
            Bill paid = booking.getPaidBill();
            followedBooking = booking;
            stopAtWrite = stop;
            writes.clear();
            newPayments.clear();
            newItems.clear();
            newFees.clear();
            cancelledStatesSaved.clear();
            smsCalls = 0;
            String at = "stop at write " + stop;
            if (stop < expected.size()) {
                assertThrows(IllegalStateException.class, () -> page.on(bs), at);
            } else {
                page.on(bs);
            }
            assertEquals(expected.subList(0, stop), writes, at);
            if (stop == expected.size()) {
                return;
            }
            assertEquals(0, smsCalls, at);
            boolean paidSaved = cancelledStatesSaved.contains(paid);
            boolean bookingSaved = cancelledStatesSaved.contains(booking);
            assertEquals(stop >= PAID_FIRST.size(), paidSaved, at);
            if (paidSaved) {
                // The cancel of the paid bill is complete.
                Bill cpb = paid.getCancelledBill();
                assertEquals(1, newItems.stream().filter(i -> i.getBill() == cpb).count(), at);
                assertEquals(2, newFees.stream().filter(f -> f.getBill() == cpb).count(), at);
                assertSame(cpb, bs.getPaidBillSession().getReferenceBillSession().getBill(), at);
            } else {
                assertTrue(newPayments.isEmpty(), at);
            }

            // The user opens the booking again: the page has the saved state.
            paid.setCancelled(paidSaved);
            booking.setCancelled(bookingSaved);
            stopAtWrite = -1;
            writes.clear();
            int payments = newPayments.size();
            faces.messages.clear();
            page.on(bs);
            if (paidSaved) {
                assertTrue(writes.isEmpty(), at);
                assertEquals(payments, newPayments.size(), at);
                assertEquals(Collections.singletonList("Already Cancelled"), faces.messages, at);
            } else {
                assertEquals(expected, writes, at);
                assertEquals(1, newPayments.size(), at);
                assertTrue(booking.isCancelled() && paid.isCancelled(), at);
            }
        }
    }

    @Test
    public void writesInOrder_andAStopAtEachWrite_oldPage() throws Exception {
        assertWritesAndStops(OLD_AND_MONTH, this::cancelOnOldPage);
    }

    @Test
    public void writesInOrder_andAStopAtEachWrite_byMonth() throws Exception {
        assertWritesAndStops(OLD_AND_MONTH, this::cancelOnByMonth);
    }

    @Test
    public void writesInOrder_andAStopAtEachWrite_byDate() throws Exception {
        assertWritesAndStops(BY_DATE, this::cancelOnByDate);
    }

    // ---- a refused cancel: no SMS, no print panel, the comment stays ----
    private static final String NO_NUMBER = "The cancel bill has no bill number. The booking was not cancelled.";

    /** The page session holds a copy of the paid bill, so only cancel() sees that it is cancelled. */
    private BillSession paidBillCancelledElsewhere(BillType type, PaymentMethod method) {
        BillSession bs = savedBooking(type, method);
        BillSession paid = savedBooking(BillType.ChannelPaid, PaymentMethod.Cash);
        paid.getBill().setCancelled(true);
        bs.getBill().setPaidBill(paid.getBill());
        BillSession onPage = savedBooking(BillType.ChannelPaid, PaymentMethod.Cash);
        onPage.getBill().setId(paid.getBill().getId());
        bs.setPaidBillSession(onPage);
        return bs;
    }

    private void assertRefusedOnEveryPage(java.util.function.Supplier<BillSession> booking, String message, boolean byDateToo) throws Exception {
        BillSession bs = booking.get();
        followedBooking = bs.getBill();
        writes.clear();

        ChannelBillController old = oldPage(bs);
        faces.messages.clear();
        old.channelBookingCancel();
        assertRefusal(bs, message, old.getComment(), old.isPrintPreviewC());

        BookingControllerViewScopeMonth month = byMonth(bs);
        faces.messages.clear();
        month.channelBookingCancel();
        assertRefusal(bs, message, month.getComment(), month.isPrintPreviewC());
        assertEquals(PaymentMethod.Cash, month.getCancelPaymentMethod());

        if (!byDateToo) {
            return;
        }
        BookingControllerViewScope date = byDate(bs);
        faces.messages.clear();
        if (bs.getBill().getBillType() == BillType.ChannelAgent) {
            date.cancelAgentPaidBill();
        } else if (bs.getBill().getBillType() == BillType.ChannelCash) {
            date.cancelCashFlowBill();
        } else {
            date.cancelCreditPaidBill();
        }
        assertRefusal(bs, message, date.getComment(), date.isPrintPreviewC());
    }

    private void assertRefusal(BillSession bs, String message, String comment, boolean printPanel) {
        assertEquals(Collections.singletonList(message), faces.messages);
        assertTrue(writes.isEmpty(), writes.toString());
        assertFalse(bs.getBill().isCancelled());
        assertNull(bs.getBill().getCancelledBill());
        assertEquals("test", comment);
        assertFalse(printPanel);
        assertEquals(0, smsCalls);
    }

    @Test
    public void refusedInsideCancel_settledCashAndAgent() throws Exception {
        assertRefusedOnEveryPage(() -> paidBillCancelledElsewhere(BillType.ChannelOnCall, PaymentMethod.OnCall), "Already Cancelled", true);
        assertRefusedOnEveryPage(() -> paidBillCancelledElsewhere(BillType.ChannelCash, PaymentMethod.Cash), "Already Cancelled", true);
        assertRefusedOnEveryPage(() -> paidBillCancelledElsewhere(BillType.ChannelAgent, PaymentMethod.Agent), "Already Cancelled", true);
    }

    @Test
    public void noNumberForTheCancelBill_isRefusedAndNoStateIsSaved() throws Exception {
        noBillNumber = true;
        BillSession bs = settledOnCall();
        assertRefusedOnEveryPage(() -> bs, NO_NUMBER, true);
        assertFalse(bs.getBill().getPaidBill().isCancelled());
        assertNull(bs.getBill().getPaidBill().getCancelledBill());
        assertTrue(cancelledStatesSaved.isEmpty());
    }

    @Test
    public void movedCashBooking_refusalOfTheOldBill_stopsTheCancel() throws Exception {
        // Each refusal adds one message: one message shows that the second step did not run.
        assertRefusedOnEveryPage(() -> {
            BillSession bs = cashMovedOnByMonth();
            bs.getBill().setRefunded(true);
            return bs;
        }, "Already Refunded", false);
    }

    @Test
    public void completedCancel_sendsOneSms_clearsTheCommentAndShowsThePrintPanel() throws Exception {
        for (java.util.function.Supplier<BillSession> booking : Arrays.<java.util.function.Supplier<BillSession>>asList(
                this::settledOnCall, this::cashMovedOnByMonth, () -> savedBooking(BillType.ChannelCash, PaymentMethod.Cash))) {
            smsCalls = 0;
            BookingControllerViewScopeMonth month = byMonth(booking.get());
            month.channelBookingCancel();
            assertEquals(1, smsCalls);
            assertNull(month.getComment());
            assertTrue(month.isPrintPreviewC());

            ChannelBillController old = oldPage(booking.get());
            old.channelBookingCancel();
            assertNull(old.getComment());
            assertTrue(old.isPrintPreviewC());
        }
        smsCalls = 0;
        BookingControllerViewScope date = byDate(settledOnCall());
        date.cancelCreditPaidBill();
        assertEquals(1, smsCalls);
        assertNull(date.getComment());
        assertTrue(date.isPrintPreviewC());
    }
}
