package com.divudi.bean.channel;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.data.BillType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.service.ChannelService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Cancel on the three channel pages and the doctor payment (#27163). A refused
 * cancel shows the message once and saves nothing.
 */
public class ChannelCancelDoctorPaidTest {

    private static final String MESSAGE = "Doctor Payment has paid";

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final Map<Object, Bill> bills = new HashMap<>();
    private final Map<Object, BillSession> sessions = new HashMap<>();
    private final List<BillFee> fees = new ArrayList<>();
    private int saves;
    private long nextId = 1;

    @BeforeEach
    public void setUp() {
        faces.install();
    }

    @AfterEach
    public void tearDown() {
        faces.uninstall();
    }

    /** Stops the cancel at its first save, so the test sees that the checks let it through. */
    private static class SaveReached extends RuntimeException {
    }

    private RuntimeException save() {
        saves++;
        return new SaveReached();
    }

    private final BillFacade billFacade = new BillFacade() {
        @Override
        public void create(Bill b) {
            throw save();
        }

        @Override
        public void edit(Bill b) {
            throw save();
        }

        @Override
        public Bill findWithoutCache(Object id) {
            return bills.get(id);
        }
    };
    private final BillSessionFacade billSessionFacade = new BillSessionFacade() {
        @Override
        public void create(BillSession bs) {
            throw save();
        }

        @Override
        public void edit(BillSession bs) {
            throw save();
        }

        @Override
        public BillSession findWithoutCache(Object id) {
            return sessions.get(id);
        }
    };
    private final BillFeeFacade billFeeFacade = new BillFeeFacade() {
        @Override
        public long findLongByJpqlStrict(String jpql, Map<String, Object> parameters) {
            Collection<?> ids = (Collection<?>) parameters.get("billIds");
            return fees.stream().filter(f -> ids.contains(f.getBill().getId()) && f.getPaidValue() != 0).count();
        }

        @Override
        public List<BillFee> findByJpql(String jpql) {
            return Collections.emptyList();
        }
    };
    private final BillItemFacade billItemFacade = new BillItemFacade() {
        @Override
        public void create(BillItem bi) {
            throw save();
        }
    };
    private final PaymentFacade paymentFacade = new PaymentFacade() {
    };

    private <T> T withFakes(T page) throws Exception {
        ChannelService channelService = new ChannelService();
        channelService.setBillFacade(billFacade);
        channelService.setBillSessionFacade(billSessionFacade);
        channelService.setBillFeeFacade(billFeeFacade);
        Object[] fakes = {billFacade, billSessionFacade, billFeeFacade, billItemFacade, paymentFacade};
        for (Field f : page.getClass().getDeclaredFields()) {
            f.setAccessible(true);
            if (f.getType() == ChannelService.class) {
                f.set(page, channelService);
            }
            for (Object fake : fakes) {
                if (f.getType() == fake.getClass().getSuperclass()) {
                    f.set(page, fake);
                }
            }
        }
        return page;
    }

    private BillSession booking(BillType type, PaymentMethod method) {
        Bill bill = new BilledBill();
        bill.setId(nextId++);
        bill.setBillType(type);
        bill.setPaymentMethod(method);
        bill.setPaidAmount(1500);
        BillItem item = new BillItem();
        item.setId(nextId++);
        item.setBill(bill);
        BillFee doctorFee = new BillFee();
        doctorFee.setBill(bill);
        doctorFee.setFeeValue(1000);
        fees.add(doctorFee);
        BillSession bs = new BillSession();
        bs.setId(nextId++);
        bs.setBill(bill);
        bs.setBillItem(item);
        bill.setSingleBillItem(item);
        bill.setSingleBillSession(bs);
        bills.put(bill.getId(), bill);
        sessions.put(bs.getId(), bs);
        return bs;
    }

    private BillSession settled() {
        BillSession bs = booking(BillType.ChannelOnCall, PaymentMethod.OnCall);
        BillSession paid = booking(BillType.ChannelPaid, PaymentMethod.Cash);
        paid.getBill().setReferenceBill(bs.getBill());
        bs.getBill().setPaidBill(paid.getBill());
        bs.setPaidBillSession(paid);
        return bs;
    }

    private void payDoctor(Bill bill, double amount) {
        fees.stream().filter(f -> f.getBill() == bill).forEach(f -> f.setPaidValue(amount));
    }

    private interface Cancel {
        void click(BillSession bs) throws Exception;
    }

    private void cancelOldPage(BillSession bs) throws Exception {
        ChannelBillController page = withFakes(new ChannelBillController());
        page.setBillSession(bs);
        page.setCancelPaymentMethod(PaymentMethod.Cash);
        page.setComment("test");
        try {
            page.channelBookingCancel();
        } finally {
            assertFalse(page.isPrintPreviewC());
        }
        assertEquals("test", page.getComment(), "a refused cancel keeps the comment");
    }

    /** The page action of the settled booking button on Past Bookings. */
    private void cancelPastBookings(BillSession bs) throws Exception {
        ChannelBillController page = withFakes(new ChannelBillController());
        page.setBillSession(bs);
        page.setComment("test");
        page.cancelCreditPaidBill();
        assertFalse(page.isPrintPreviewC());
    }

    private void cancelByDate(BillSession bs) throws Exception {
        BookingControllerViewScope page = withFakes(new BookingControllerViewScope());
        page.setBillSession(bs);
        page.setCancelPaymentMethod(PaymentMethod.Cash);
        page.setComment("test");
        page.cancelCreditPaidBill();
        assertEquals("test", page.getComment(), "a refused cancel keeps the comment and sends no SMS");
    }

    private void cancelByMonth(BillSession bs) throws Exception {
        BookingControllerViewScopeMonth page = withFakes(new BookingControllerViewScopeMonth());
        page.setBillSession(bs);
        page.setCancelPaymentMethod(PaymentMethod.Cash);
        page.setComment("test");
        page.channelBookingCancel();
        assertEquals("test", page.getComment(), "a refused cancel keeps the comment and sends no SMS");
    }

    private Cancel[] allPages() {
        return new Cancel[]{this::cancelOldPage, this::cancelPastBookings, this::cancelByDate, this::cancelByMonth};
    }

    private void assertRefused(Cancel page, BillSession bs) throws Exception {
        faces.messages.clear();
        page.click(bs);
        assertEquals(Collections.singletonList(MESSAGE), faces.messages);
        assertEquals(0, saves);
        assertFalse(bs.getBill().isCancelled());
    }

    private void assertPassesTheChecks(Cancel page, BillSession bs) {
        faces.messages.clear();
        int before = saves;
        // The cancel goes on to make its cancel bill, which needs services this test does not have.
        assertThrows(RuntimeException.class, () -> page.click(bs));
        assertFalse(faces.messages.contains(MESSAGE));
        saves = before;
        bs.getBill().setCancelled(false);
    }

    @Test
    public void settledBooking_doctorPaid_isRefusedOnEveryPage() throws Exception {
        for (Cancel page : allPages()) {
            BillSession bs = settled();
            payDoctor(bs.getBill().getPaidBill(), 1000);
            assertRefused(page, bs);
        }
    }

    @Test
    public void settledBooking_doctorPartPaid_isRefusedOnEveryPage() throws Exception {
        for (Cancel page : allPages()) {
            BillSession bs = settled();
            payDoctor(bs.getBill().getPaidBill(), 250);
            assertRefused(page, bs);
        }
    }

    @Test
    public void settledBooking_doctorPaymentCancelled_goesOn() throws Exception {
        for (Cancel page : allPages()) {
            BillSession bs = settled();
            payDoctor(bs.getBill().getPaidBill(), 1000);
            assertRefused(page, bs);
            payDoctor(bs.getBill().getPaidBill(), 0);
            assertPassesTheChecks(page, bs);
        }
    }

    @Test
    public void settledBooking_doctorNotPaid_goesOn() {
        for (Cancel page : allPages()) {
            assertPassesTheChecks(page, settled());
        }
    }

    @Test
    public void cashAndAgentBooking_doctorPaid_isRefused() throws Exception {
        BillSession cash = booking(BillType.ChannelCash, PaymentMethod.Cash);
        payDoctor(cash.getBill(), 1000);
        assertRefused(this::cancelOldPage, cash);
        assertRefused(this::cancelByMonth, cash);

        BillSession agent = booking(BillType.ChannelAgent, PaymentMethod.Agent);
        agent.setPaidBillSession(agent);
        payDoctor(agent.getBill(), 1000);
        assertRefused(this::cancelOldPage, agent);
    }

    @Test
    public void anotherBookingWithAPaidDoctor_doesNotMatter() {
        payDoctor(settled().getBill().getPaidBill(), 1000);
        assertPassesTheChecks(this::cancelByMonth, settled());
    }
}
