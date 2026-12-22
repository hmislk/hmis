package com.divudi.bean.channel;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.cashTransaction.DrawerController;
import com.divudi.bean.common.BillBeanController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.PriceMatrixController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillType;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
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
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.ServiceSession;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.service.channel.ChannelSettleStateService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The records that Settle saves on the By Date and By Month pages (#27144). The saved records and
 * the page objects are different objects here, as in the application.
 */
public class ChannelSettlePagesTest {

    private static final String SETTLED = "On Call Channel Booking Settled";

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final Map<Long, Bill> savedBills = new HashMap<>();
    private final Map<Long, BillItem> savedItems = new HashMap<>();
    private final Map<Long, BillFee> savedFees = new HashMap<>();
    private final Map<Long, BillSession> savedSessions = new HashMap<>();
    private final List<BillItem> newItems = new ArrayList<>();
    private final List<BillFee> newFees = new ArrayList<>();
    private final List<BillSession> newSessions = new ArrayList<>();
    private final List<Payment> newPayments = new ArrayList<>();
    private final List<Bill> newBills = new ArrayList<>();
    private final List<String> steps = new ArrayList<>();
    private double discountPercent;
    private int drawerRows;
    private long nextId = 1;

    private final ServiceSession service = item(new ServiceSession());
    private final Item extraService = item(new Item());
    private final SessionInstance session = new SessionInstance();
    private final ItemFee doctorFee = itemFee(service, FeeType.Staff, 1000);
    private final ItemFee hospitalFee = itemFee(service, FeeType.OwnInstitution, 500);
    private final ItemFee extraFee = itemFee(extraService, FeeType.OwnInstitution, 200);

    @BeforeEach
    public void setUp() {
        session.setOriginatingSession(service);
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
            Bill saved = new BilledBill();
            saved.setId(b.getId());
            saved.copy(b);
            saved.copyValue(b);
            savedBills.put(b.getId(), saved);
            newBills.add(b);
            steps.add("paid bill");
        }

        @Override
        public void edit(Bill b) {
            fail("Settle saves bills with ChannelSettleStateService");
        }

        @Override
        public void editAndCommit(Bill b) {
            fail("Settle saves bills with ChannelSettleStateService");
        }

        @Override
        public Bill find(Object id) {
            return savedBills.get(id);
        }

        @Override
        public Bill findWithoutCache(Object id) {
            return savedBills.get(id);
        }

        @Override
        public void evictFromSharedCache(Object id) {
            assertTrue(newBills.stream().anyMatch(b -> b.getId().equals(id)));
        }
    };
    private final BillItemFacade billItemFacade = new BillItemFacade() {
        @Override
        public void create(BillItem bi) {
            bi.setId(nextId++);
            savedItems.put(bi.getId(), new BillItem());
            newItems.add(bi);
            steps.add("item");
        }

        @Override
        public void edit(BillItem bi) {
            fail("Settle saves items with ChannelSettleStateService");
        }

        @Override
        public BillItem find(Object id) {
            return savedItems.get(id);
        }

        @Override
        public void evictFromSharedCache(Object id) {
        }
    };
    private final BillFeeFacade billFeeFacade = new BillFeeFacade() {
        @Override
        public void create(BillFee bf) {
            bf.setId(nextId++);
            savedFees.put(bf.getId(), bf);
            newFees.add(bf);
            steps.add("fee");
        }

        @Override
        public void edit(BillFee bf) {
            fail("Settle saves fees with ChannelSettleStateService");
        }

        @Override
        public BillFee find(Object id) {
            return savedFees.get(id);
        }
    };
    private final BillSessionFacade billSessionFacade = new BillSessionFacade() {
        @Override
        public void create(BillSession bs) {
            bs.setId(nextId++);
            savedSessions.put(bs.getId(), bs);
            newSessions.add(bs);
            steps.add("session");
        }

        @Override
        public void edit(BillSession bs) {
            fail("Settle saves sessions with ChannelSettleStateService");
        }

        @Override
        public BillSession find(Object id) {
            return savedSessions.get(id);
        }
    };
    private final PaymentFacade paymentFacade = new PaymentFacade() {
        @Override
        public void create(Payment p) {
            p.setId(nextId++);
            newPayments.add(p);
            steps.add("payment");
        }
    };
    private final BillNumberGenerator numbers = new BillNumberGenerator() {
        @Override
        public synchronized String departmentBillNumberGenerator(Institution i, Department d, List<BillType> t, BillClassType c, String s) {
            return "N" + nextId++;
        }
    };
    private final BillBeanController billBean = new BillBeanController() {
        @Override
        public double calFeeValue(FeeType t, BillItem bi) {
            return savedFees.values().stream().filter(f -> f.getFee().getFeeType() == t && bi.getId().equals(f.getBillItem().getId()))
                    .mapToDouble(BillFee::getFeeValue).sum();
        }

        @Override
        public double calFeeValue(FeeType t, Bill b) {
            return savedFees.values().stream().filter(f -> f.getFee().getFeeType() == t && b.getId().equals(f.getBill().getId()))
                    .mapToDouble(BillFee::getFeeValue).sum();
        }

        @Override
        public List<BillFee> getBillFee(Bill b) {
            List<BillFee> fees = new ArrayList<>();
            savedFees.values().stream().filter(f -> b.getId().equals(f.getBill().getId())).forEach(fees::add);
            return fees;
        }
    };
    private final PriceMatrixController discounts = new PriceMatrixController() {
        @Override
        public PaymentSchemeDiscount fetchChannellingMemberShipDiscount(PaymentMethod m, PaymentScheme s, Category c) {
            if (discountPercent == 0) {
                return null;
            }
            PaymentSchemeDiscount d = new PaymentSchemeDiscount();
            d.setDiscountPercent(discountPercent);
            return d;
        }
    };
    private final ConfigOptionApplicationController options = new ConfigOptionApplicationController() {
        @Override
        public Boolean getBooleanValueByKey(String key) {
            return false;
        }

        @Override
        public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
            return false;
        }
    };
    private final DrawerController drawer = new DrawerController() {
        @Override
        public void updateDrawerForIns(List<Payment> payments) {
            drawerRows += payments.size();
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
    private final ChannelSettleStateService settleState = new ChannelSettleStateService() {
    };

    private void wire(Object target, Class<?> type) throws Exception {
        Object[] fakes = {billFacade, billItemFacade, billFeeFacade, billSessionFacade, paymentFacade, numbers, billBean,
            discounts, options, drawer, login, settleState};
        for (Field f : type.getDeclaredFields()) {
            for (Object fake : fakes) {
                if (f.getType() != Object.class && f.getType() == fake.getClass().getSuperclass()) {
                    f.setAccessible(true);
                    f.set(target, fake);
                }
            }
        }
    }

    private static void set(Object page, String name, Object value) throws Exception {
        Field f = page.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(page, value);
    }

    private void settle(boolean byMonth, BillSession booking, PaymentMethod method, PaymentMethodData data) throws Exception {
        faces.messages.clear();
        wire(settleState, ChannelSettleStateService.class);
        Object page = byMonth ? new BookingControllerViewScopeMonth() : new BookingControllerViewScope();
        wire(page, page.getClass());
        set(page, "selectedBillSession", booking);
        set(page, "selectedSessionInstance", session);
        if (byMonth) {
            BookingControllerViewScopeMonth month = (BookingControllerViewScopeMonth) page;
            month.setPaymentMethodData(data);
            month.setPaymentMethod(method);
            month.setSettlePaymentMethod(method);
            month.calculateSelectedBillSessionTotalForSettlingByBillFees();
            month.settleCredit();
        } else {
            BookingControllerViewScope date = (BookingControllerViewScope) page;
            date.setPaymentMethodData(data);
            date.setSettlePaymentMethod(method);
            date.calculateSelectedBillSessionTotalForSettlingByBillFees();
            date.settleCredit();
        }
    }

    // ---- data ----
    private <T extends Item> T item(T i) {
        i.setId(nextId++);
        return i;
    }

    private ItemFee itemFee(Item i, FeeType type, double value) {
        ItemFee f = new ItemFee();
        f.setId(nextId++);
        f.setItem(i);
        f.setFeeType(type);
        f.setFee(value);
        f.setDiscountAllowed(true);
        return f;
    }

    private BillItem bookingItem(Bill page, Item service) {
        BillItem bi = new BillItem();
        bi.setId(nextId++);
        bi.setBill(page);
        bi.setItem(service);
        BillItem saved = new BillItem();
        saved.setId(bi.getId());
        savedItems.put(bi.getId(), saved);
        return bi;
    }

    private void bookingFee(Bill page, BillItem bi, ItemFee fee) {
        long id = nextId++;
        for (BillFee bf : new BillFee[]{new BillFee(), new BillFee()}) {
            bf.setId(id);
            bf.setBill(page);
            bf.setBillItem(bi);
            bf.setFee(fee);
            bf.setFeeValue(fee.getFee());
            bf.setFeeGrossValue(fee.getFee());
            if (savedFees.putIfAbsent(id, bf) != null) {
                page.getBillFees().add(bf);
            }
        }
    }

    private BillSession booking() {
        Bill page = new BilledBill();
        page.setId(nextId++);
        page.setBillType(BillType.ChannelOnCall);
        page.setPaymentMethod(PaymentMethod.OnCall);
        Bill saved = new BilledBill();
        saved.setId(page.getId());
        savedBills.put(page.getId(), saved);
        BillItem bi = bookingItem(page, service);
        page.getBillItems().add(bi);
        bookingFee(page, bi, doctorFee);
        bookingFee(page, bi, hospitalFee);
        BillSession bs = new BillSession();
        bs.setId(nextId++);
        bs.setBill(page);
        bs.setBillItem(bi);
        bs.setSessionInstance(session);
        BillSession savedSession = new BillSession();
        savedSession.setId(bs.getId());
        savedSessions.put(bs.getId(), savedSession);
        return bs;
    }

    private void assertSettled(BillSession booking, double net, int fees, int payments) {
        assertEquals(Collections.singletonList(SETTLED), faces.messages);
        assertEquals(1, newBills.size());
        Bill paid = newBills.get(0);
        assertEquals(1, newItems.size());
        assertEquals(fees, newFees.size());
        assertEquals(1, newSessions.size());
        assertEquals(payments, newPayments.size());
        assertEquals(payments, drawerRows);
        assertEquals(newItems, paid.getBillItems());
        assertEquals(newFees, paid.getBillFees());
        assertEquals(newFees, newItems.get(0).getBillFees());
        assertEquals(newPayments, paid.getPayments());
        assertEquals(net, paid.getPaidAmount(), 0.001);
        assertEquals(net, newFees.stream().mapToDouble(BillFee::getFeeValue).sum(), 0.001);
        assertEquals(net, newPayments.stream().mapToDouble(Payment::getPaidValue).sum(), 0.001);

        Bill savedPaid = savedBills.get(paid.getId());
        assertSame(savedItems.get(newItems.get(0).getId()), savedPaid.getSingleBillItem());
        assertSame(newSessions.get(0), savedPaid.getSingleBillSession());
        assertEquals(net, savedPaid.getHospitalFee() + savedPaid.getStaffFee(), 0.001);

        Bill saved = savedBills.get(booking.getBill().getId());
        assertSame(savedPaid, saved.getPaidBill());
        assertEquals(net, saved.getPaidAmount(), 0.001);
        assertEquals(net, saved.getNetTotal(), 0.001);
        assertEquals(net, saved.getHospitalFee() + saved.getStaffFee(), 0.001);
        assertEquals(0, saved.getBalance(), 0.001);
        assertTrue(saved.isPrinted());
        assertSame(newSessions.get(0), savedSessions.get(booking.getId()).getPaidBillSession());

        assertSame(paid, booking.getBill().getPaidBill());
        assertSame(newSessions.get(0), booking.getPaidBillSession());
        assertEquals(net, booking.getBill().getPaidAmount(), 0.001);
        assertEquals(0, booking.getBill().getBalance(), 0.001);
        assertTrue(booking.getBill().isPrinted());
    }

    private void reset() {
        newBills.clear();
        newItems.clear();
        newFees.clear();
        newSessions.clear();
        newPayments.clear();
        steps.clear();
        drawerRows = 0;
        discountPercent = 0;
    }

    private interface Case {

        void run(boolean byMonth) throws Exception;
    }

    private void onBothPages(Case c) throws Exception {
        for (boolean byMonth : new boolean[]{false, true}) {
            reset();
            c.run(byMonth);
        }
    }

    // ---- tests ----
    @Test
    public void settle_savesThePaidBillAndItsRows() throws Exception {
        onBothPages(byMonth -> {
            BillSession bs = booking();
            settle(byMonth, bs, PaymentMethod.Cash, new PaymentMethodData());
            assertSettled(bs, 1500, 2, 1);
            assertEquals("[paid bill, item, fee, fee, session, payment]", steps.toString());
            assertEquals(1500, newItems.get(0).getNetValue(), 0.001);
            assertEquals(1000, savedItems.get(bs.getBillItem().getId()).getStaffFee(), 0.001);
        });
    }

    @Test
    public void settle_savesAllRows_whateverItemsThePageLists() throws Exception {
        onBothPages(byMonth -> {
            BillSession bs = booking();
            bs.getBill().getBillItems().clear();
            settle(byMonth, bs, PaymentMethod.Cash, new PaymentMethodData());
            assertSettled(bs, 1500, 2, 1);
        });
    }

    @Test
    public void settle_twoItemsOfOneService() throws Exception {
        onBothPages(byMonth -> {
            BillSession bs = booking();
            BillItem other = bookingItem(bs.getBill(), service);
            savedItems.get(other.getId()).setNetValue(7);
            bs.getBill().getBillItems().add(0, other);
            discountPercent = 10;
            settle(byMonth, bs, PaymentMethod.Cash, new PaymentMethodData());
            assertSettled(bs, 1350, 2, 1);
            assertEquals(1350, newItems.get(0).getNetValue(), 0.001);
            assertEquals(7, savedItems.get(other.getId()).getNetValue(), 0.001);
        });
    }

    @Test
    public void settle_withDiscount() throws Exception {
        onBothPages(byMonth -> {
            BillSession bs = booking();
            discountPercent = 10;
            settle(byMonth, bs, PaymentMethod.Cash, new PaymentMethodData());
            assertSettled(bs, 1350, 2, 1);
            BillItem savedItem = savedItems.get(bs.getBillItem().getId());
            assertEquals(1500, savedItem.getGrossValue(), 0.001);
            assertEquals(150, savedItem.getDiscount(), 0.001);
            assertEquals(1350, savedItem.getNetValue(), 0.001);
            assertEquals(150, savedBills.get(bs.getBill().getId()).getDiscount(), 0.001);
            assertEquals(1500, savedBills.get(bs.getBill().getId()).getTotal(), 0.001);
            for (BillFee shown : bs.getBill().getBillFees()) {
                assertEquals(shown.getFeeValue(), savedFees.get(shown.getId()).getFeeValue(), 0.001);
                assertEquals(shown.getFeeGrossValue() * 0.1, savedFees.get(shown.getId()).getFeeDiscount(), 0.001);
            }
        });
    }

    @Test
    public void settle_withAnExtraItem() throws Exception {
        onBothPages(byMonth -> {
            BillSession bs = booking();
            BillItem extra = bookingItem(bs.getBill(), extraService);
            bs.getBill().getBillItems().add(extra);
            bookingFee(bs.getBill(), extra, extraFee);
            settle(byMonth, bs, PaymentMethod.Cash, new PaymentMethodData());
            assertSettled(bs, 1700, 3, 1);
            assertEquals(1500, newItems.get(0).getNetValue(), 0.001);
            assertEquals(200, savedItems.get(extra.getId()).getNetValue(), 0.001);
            assertEquals(1500, savedItems.get(bs.getBillItem().getId()).getNetValue(), 0.001);
        });
    }

    @Test
    public void settle_withMultiplePaymentMethods() throws Exception {
        onBothPages(byMonth -> {
            BillSession bs = booking();
            PaymentMethodData data = new PaymentMethodData();
            List<ComponentDetail> parts = data.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails();
            parts.clear();
            for (PaymentMethod m : new PaymentMethod[]{PaymentMethod.Cash, PaymentMethod.Card}) {
                ComponentDetail part = new ComponentDetail();
                part.setPaymentMethod(m);
                part.setPaymentMethodData(new PaymentMethodData());
                part.getPaymentMethodData().getCash().setTotalValue(500);
                part.getPaymentMethodData().getCreditCard().setTotalValue(1000);
                parts.add(part);
            }
            settle(byMonth, bs, PaymentMethod.MultiplePaymentMethods, data);
            assertSettled(bs, 1500, 2, 2);
        });
    }

    @Test
    public void secondSettle_isRefused() throws Exception {
        onBothPages(byMonth -> {
            BillSession bs = booking();
            settle(byMonth, bs, PaymentMethod.Cash, new PaymentMethodData());
            assertSettled(bs, 1500, 2, 1);
            reset();
            settle(!byMonth, bs, PaymentMethod.Cash, new PaymentMethodData());
            assertEquals(Collections.singletonList("Payment Already Settled."), faces.messages);
            assertEquals(Collections.emptyList(), steps);
            assertEquals(0, drawerRows);
        });
    }
}
