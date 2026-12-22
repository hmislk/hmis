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
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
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
    private Bill failOnSaveOf;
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

    // ---- fakes ----
    private final BillFacade billFacade = new BillFacade() {
        @Override
        public void create(Bill b) {
            b.setId(nextId++);
            newBills.add(b);
        }

        @Override
        public void edit(Bill b) {
            assertNotNull(b.getId());
            if (b == failOnSaveOf) {
                throw new IllegalStateException("save stopped by the test");
            }
            if (b.isCancelled()) {
                assertNotNull(b.getCancelledBill().getId(), "the cancel bill is saved first");
                cancelledStatesSaved.add(b);
                saves.add("cancelled");
            }
        }
    };

    private final BillItemFacade billItemFacade = new BillItemFacade() {
        @Override
        public void create(BillItem bi) {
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
            bs.setId(nextId++);
            newSessions.add(bs);
        }

        @Override
        public void edit(BillSession bs) {
            assertNotNull(bs.getId());
        }
    };

    private final BillFeeFacade billFeeFacade = new BillFeeFacade() {
        @Override
        public void create(BillFee bf) {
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
            return "N" + nextId++;
        }

        @Override
        public synchronized String departmentBillNumberGenerator(Institution i, Department d, List<BillType> t, BillClassType c, String s) {
            return "N" + nextId++;
        }
    };

    private final ChannelService channelService = new ChannelService() {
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
        Object[] fakes = {billFacade, billItemFacade, billSessionFacade, billFeeFacade, paymentFacade, numbers, channelService, drawer, session};
        for (Field f : page.getClass().getDeclaredFields()) {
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

    private void cancelOnOldPage(BillSession bs) throws Exception {
        ChannelBillController page = withFakes(new ChannelBillController());
        page.setBillSession(bs);
        page.setComment("test");
        page.channelBookingCancel();
    }

    private void cancelOnByDate(BillSession bs) throws Exception {
        BookingControllerViewScope page = withFakes(new BookingControllerViewScope());
        page.setBillSession(bs);
        page.setComment("test");
        page.setCancelPaymentMethod(PaymentMethod.Cash);
        page.cancelCreditPaidBill();
    }

    private void cancelOnByMonth(BillSession bs) throws Exception {
        BookingControllerViewScopeMonth page = withFakes(new BookingControllerViewScopeMonth());
        page.setBillSession(bs);
        page.setComment("test");
        page.channelBookingCancel();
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
}
