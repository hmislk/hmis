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
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PriceMatrix;
import com.divudi.core.entity.ServiceSession;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.service.StaffService;
import com.divudi.service.channel.ChannelSettleStateService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The records that the By Date and By Month pages save (#27144, #27176). The saved records and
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
    private double staffCredit;
    private double staffWelfare;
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
            assertTrue(savedBills.containsKey(id));
        }
    };
    private final BillItemFacade billItemFacade = new BillItemFacade() {
        @Override
        public void create(BillItem bi) {
            bi.setId(nextId++);
            BillItem saved = new BillItem();
            saved.setId(bi.getId());
            saved.setBill(bi.getBill());
            savedItems.put(bi.getId(), saved);
            newItems.add(bi);
            steps.add("item");
        }

        @Override
        public void edit(BillItem bi) {
            fail("Settle saves items with ChannelSettleStateService");
        }

        @Override
        public void remove(BillItem bi) {
            assertTrue(savedFees.values().stream().noneMatch(f -> bi.getId().equals(f.getBillItem().getId())));
            savedItems.remove(bi.getId());
            steps.add("item removed");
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
        public void editAndCommit(BillFee bf) {
            fail("Settle saves fees with ChannelSettleStateService");
        }

        @Override
        public void remove(BillFee bf) {
            savedFees.remove(bf.getId());
            steps.add("fee removed");
        }

        @Override
        public List<BillFee> findByJpql(String jpql, Map<String, Object> parameters, Map<String, TemporalType> temporalTypes) {
            return feesOf((Long) parameters.get("id"));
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

        @Override
        public BillSession findWithoutCache(Object id) {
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
        public List<BillFee> fillBillItemFees(BillItem bi) {
            List<BillFee> fees = new ArrayList<>();
            savedFees.values().stream().filter(f -> bi.getId().equals(f.getBillItem().getId())).forEach(fees::add);
            return fees;
        }

        @Override
        public List<ItemFee> fillFees(Item i) {
            return Collections.singletonList(extraFee);
        }

        @Override
        public List<BillFee> createNewBillFeesAndReturnThem(BillItem bi, List<ItemFee> itemFees, WebUser user,
                PaymentSchemeDiscount scheme, PriceMatrix matrix, Boolean foreigner) {
            List<BillFee> fees = new ArrayList<>();
            fees.add(bookingFeeRow(bi.getBill(), bi, itemFees.get(0)));
            return fees;
        }
    };
    private final StaffService staffService = new StaffService() {
        @Override
        public void updateStaffCredit(Staff staff, double value) {
            staffCredit += value;
        }

        @Override
        public void updateStaffWelfare(Staff staff, double value) {
            staffWelfare += value;
        }
    };
    private final PatientFacade patientFacade = new PatientFacade() {
        @Override
        public void edit(Patient p) {
            steps.add("patient");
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
            discounts, options, drawer, login, settleState, staffService, patientFacade};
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

    private Object page(boolean byMonth, BillSession booking, PaymentMethod method, PaymentMethodData data) throws Exception {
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
        } else {
            BookingControllerViewScope date = (BookingControllerViewScope) page;
            date.setPaymentMethodData(data);
            date.setSettlePaymentMethod(method);
        }
        return page;
    }

    private Object cashPage(boolean byMonth, BillSession booking) throws Exception {
        return page(byMonth, booking, PaymentMethod.Cash, new PaymentMethodData());
    }

    private void settle(Object page) {
        if (page instanceof BookingControllerViewScopeMonth) {
            ((BookingControllerViewScopeMonth) page).calculateSelectedBillSessionTotalForSettlingByBillFees();
            ((BookingControllerViewScopeMonth) page).settleCredit();
        } else {
            ((BookingControllerViewScope) page).calculateSelectedBillSessionTotalForSettlingByBillFees();
            ((BookingControllerViewScope) page).settleCredit();
        }
    }

    private void settle(boolean byMonth, BillSession booking, PaymentMethod method, PaymentMethodData data) throws Exception {
        settle(page(byMonth, booking, method, data));
    }

    private void addItem(Object page) throws Exception {
        set(page, "itemToAddToBooking", extraService);
        if (page instanceof BookingControllerViewScopeMonth) {
            ((BookingControllerViewScopeMonth) page).addItemToBookingAtSettling();
        } else {
            ((BookingControllerViewScope) page).addItemToBookingAtSettling();
        }
    }

    private void removeItem(Object page, BillItem bi) throws Exception {
        set(page, "selectedBillItem", bi);
        if (page instanceof BookingControllerViewScopeMonth) {
            ((BookingControllerViewScopeMonth) page).removeAddedAditionalItem();
        } else {
            ((BookingControllerViewScope) page).removeAddedAditionalItem();
        }
    }

    private void reprint(Object page) {
        if (page instanceof BookingControllerViewScopeMonth) {
            ((BookingControllerViewScopeMonth) page).toReprintAsDuplicate();
        } else {
            ((BookingControllerViewScope) page).toReprintAsDuplicate();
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
        saved.setBill(page);
        savedItems.put(bi.getId(), saved);
        return bi;
    }

    private void bookingFee(Bill page, BillItem bi, ItemFee fee) {
        page.getBillFees().add(bookingFeeRow(page, bi, fee));
    }

    /** Saves a fee of the booking and returns the page copy of it. */
    private BillFee bookingFeeRow(Bill page, BillItem bi, ItemFee fee) {
        long id = nextId++;
        BillFee shown = null;
        for (int i = 0; i < 2; i++) {
            BillFee bf = new BillFee();
            bf.setId(id);
            bf.setBill(page);
            bf.setBillItem(bi);
            bf.setFee(fee);
            bf.setFeeValue(fee.getFee());
            bf.setFeeGrossValue(fee.getFee());
            if (savedFees.putIfAbsent(id, bf) != null) {
                shown = bf;
            }
        }
        return shown;
    }

    private List<BillFee> feesOf(Long billId) {
        List<BillFee> fees = new ArrayList<>();
        savedFees.values().stream().filter(f -> billId.equals(f.getBill().getId())).forEach(fees::add);
        fees.sort(Comparator.comparing(BillFee::getId));
        return fees;
    }

    /** Another page copy of the same booking, as it is before a Settle. */
    private BillSession copyOf(BillSession booking) {
        Bill page = new BilledBill();
        page.setId(booking.getBill().getId());
        page.setBillType(BillType.ChannelOnCall);
        page.setPaymentMethod(PaymentMethod.OnCall);
        page.getBillItems().addAll(booking.getBill().getBillItems());
        page.getBillFees().addAll(booking.getBill().getBillFees());
        BillItem bi = new BillItem();
        bi.setId(booking.getBillItem().getId());
        bi.setItem(service);
        bi.setBill(page);
        BillSession bs = new BillSession();
        bs.setId(booking.getId());
        bs.setBill(page);
        bs.setBillItem(bi);
        bs.setSessionInstance(session);
        return bs;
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
        staffCredit = 0;
        staffWelfare = 0;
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

    @Test
    public void afterSettle_amountChangesAreRefused() throws Exception {
        onBothPages(byMonth -> {
            BillSession bs = booking();
            BillItem extra = bookingItem(bs.getBill(), extraService);
            bs.getBill().getBillItems().add(extra);
            bookingFee(bs.getBill(), extra, extraFee);
            BillSession secondCopy = copyOf(bs);
            settle(!byMonth, bs, PaymentMethod.Cash, new PaymentMethodData());
            assertSettled(bs, 1700, 3, 1);
            Bill saved = savedBills.get(bs.getBill().getId());
            Bill paid = saved.getPaidBill();
            steps.clear();

            Object page = cashPage(byMonth, secondCopy);
            addItem(page);
            assertEquals("[Payment Already Settled.]", faces.messages.toString());
            faces.messages.clear();
            removeItem(page, extra);
            assertEquals("[Payment Already Settled.]", faces.messages.toString());
            if (!byMonth) {
                faces.messages.clear();
                BillFee fee = secondCopy.getBill().getBillFees().get(0);
                fee.setFeeValue(1);
                ((BookingControllerViewScope) page).calculateBillTotalsFromBillFeesForChangingFeeBeforeBillSettlings(fee);
                assertEquals("[Payment Already Settled.]", faces.messages.toString());
                assertEquals(1000, savedFees.get(fee.getId()).getFeeValue(), 0.001);
            }
            faces.messages.clear();
            reprint(page);
            assertEquals("[]", faces.messages.toString());
            assertTrue(saved.isDuplicatedPrinted());
            assertNotNull(saved.getDuplicatePrintedAt());
            settle(page);
            assertEquals("[Payment Already Settled.]", faces.messages.toString());

            assertEquals("[]", steps.toString());
            assertSame(paid, saved.getPaidBill());
            assertEquals(1700, saved.getPaidAmount(), 0.001);
            assertEquals(1700, saved.getNetTotal(), 0.001);
            assertEquals(3, feesOf(saved.getId()).size());
            assertEquals(1, newPayments.size());
        });
    }

    @Test
    public void reprintOfAPaidBooking_marksBothBills() throws Exception {
        onBothPages(byMonth -> {
            BillSession bs = booking();
            Object page = cashPage(byMonth, bs);
            settle(page);
            reprint(page);
            assertSettled(bs, 1500, 2, 1);
            assertTrue(savedBills.get(bs.getBill().getId()).isDuplicatedPrinted());
            assertTrue(savedBills.get(newBills.get(0).getId()).isDuplicatedPrinted());
        });
    }

    @Test
    public void amountChange_isRefusedForAClosedOrMovedBooking() throws Exception {
        onBothPages(byMonth -> {
            BillSession cancelled = booking();
            savedBills.get(cancelled.getBill().getId()).setCancelled(true);
            addItem(cashPage(byMonth, cancelled));
            assertEquals("[Booking was cancelled. Reload.]", faces.messages.toString());
            BillSession refunded = booking();
            savedBills.get(refunded.getBill().getId()).setRefunded(true);
            removeItem(cashPage(byMonth, refunded), refunded.getBillItem());
            assertEquals("[Booking was refunded. Reload.]", faces.messages.toString());
            BillSession moved = booking();
            savedSessions.get(moved.getId()).setRescheduledToBillSession(new BillSession());
            addItem(cashPage(byMonth, moved));
            assertEquals("[This session has already been rescheduled. Please pay to the active session.]", faces.messages.toString());
            assertEquals("[]", steps.toString());
        });
    }

    @Test
    public void addAndRemoveItem_thenSettle() throws Exception {
        onBothPages(byMonth -> {
            BillSession bs = booking();
            Bill saved = savedBills.get(bs.getBill().getId());
            Object page = cashPage(byMonth, bs);
            addItem(page);
            assertEquals("[]", faces.messages.toString());
            assertEquals(1700, saved.getNetTotal(), 0.001);
            assertEquals(0, saved.getPaidAmount(), 0.001);
            assertEquals(2, bs.getBill().getBillItems().size());
            assertEquals(3, bs.getBill().getBillFees().size());
            BillItem added = newItems.get(0);

            removeItem(page, added);
            assertEquals("[item, fee removed, item removed]", steps.toString());
            assertEquals(1500, saved.getNetTotal(), 0.001);
            assertEquals(1, bs.getBill().getBillItems().size());
            assertEquals(2, bs.getBill().getBillFees().size());
            assertEquals(2, feesOf(saved.getId()).size());

            addItem(page);
            newItems.clear();
            settle(page);
            assertSettled(bs, 1700, 3, 1);
        });
    }

    @Test
    public void feesOfTheBookingAreRead_whenThePageHasNone() throws Exception {
        onBothPages(byMonth -> {
            BillSession bs = booking();
            bs.getBill().getBillFees().clear();
            Object page = cashPage(byMonth, bs);
            addItem(page);
            assertEquals(1700, savedBills.get(bs.getBill().getId()).getNetTotal(), 0.001);
            assertEquals(3, bs.getBill().getBillFees().size());
            newItems.clear();
            settle(page);
            assertSettled(bs, 1700, 3, 1);

            reset();
            BillSession other = booking();
            other.getBill().getBillFees().clear();
            settle(cashPage(byMonth, other));
            assertSettled(other, 1500, 2, 1);
            assertEquals(2, other.getBill().getBillFees().size());
        });
    }

    @Test
    public void changedFee_isSavedWithTheTotals() throws Exception {
        BillSession bs = booking();
        Bill saved = savedBills.get(bs.getBill().getId());
        saved.getBillItems().add(savedItems.get(bs.getBillItem().getId()));
        BillSession savedSession = savedSessions.get(bs.getId());
        savedSession.setBill(saved);
        BookingControllerViewScope page = (BookingControllerViewScope) cashPage(false, bs);
        BillFee fee = bs.getBill().getBillFees().get(0);
        fee.setFeeValue(800);
        page.calculateBillTotalsFromBillFeesForChangingFeeBeforeBillSettlings(fee);
        assertEquals("[]", faces.messages.toString());
        assertEquals(800, savedFees.get(fee.getId()).getFeeValue(), 0.001);
        assertEquals(800, savedFees.get(fee.getId()).getFeeGrossValue(), 0.001);
        assertEquals(1300, saved.getNetTotal(), 0.001);
        assertEquals(1300, saved.getTotal(), 0.001);
        assertEquals(0, saved.getDiscount(), 0.001);
        assertEquals(1300, savedItems.get(bs.getBillItem().getId()).getNetValue(), 0.001);
        assertEquals(1300, page.getFeeNetTotalForSelectedBill(), 0.001);
    }

    @Test
    public void settle_withStaffAgentAndDeposit() throws Exception {
        onBothPages(byMonth -> {
            for (PaymentMethod method : new PaymentMethod[]{PaymentMethod.Staff, PaymentMethod.Staff_Welfare, PaymentMethod.Agent, PaymentMethod.PatientDeposit}) {
                reset();
                BillSession bs = booking();
                Patient patient = new Patient();
                patient.setId(nextId++);
                patient.setRunningBalance(5000.0);
                bs.getBill().setPatient(patient);
                savedBills.get(bs.getBill().getId()).setPatient(patient);
                Object page = page(byMonth, bs, method, new PaymentMethodData());
                set(page, "toStaff", new Staff());
                Institution agent = new Institution();
                set(page, "institution", agent);
                settle(page);
                assertEquals(SETTLED, faces.messages.get(faces.messages.size() - 1));
                faces.messages.retainAll(Collections.singletonList(SETTLED));
                assertSettled(bs, 1500, 2, 1);
                assertEquals(method, newPayments.get(0).getPaymentMethod());
                assertEquals(method == PaymentMethod.Staff ? 1500 : 0, staffCredit, 0.001);
                assertEquals(method == PaymentMethod.Staff_Welfare ? 1500 : 0, staffWelfare, 0.001);
                assertEquals(method == PaymentMethod.PatientDeposit ? 3500 : 5000, patient.getRunningBalance(), 0.001);
                if (method == PaymentMethod.Agent) {
                    assertSame(agent, newPayments.get(0).getInstitution());
                }
            }
        });
    }
}
