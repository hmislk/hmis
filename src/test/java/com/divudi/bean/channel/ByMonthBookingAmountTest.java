package com.divudi.bean.channel;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.cashTransaction.DrawerController;
import com.divudi.bean.common.BillBeanController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.EnumController;
import com.divudi.bean.common.ItemForItemController;
import com.divudi.bean.common.PriceMatrixController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.ViewScopeDataTransferController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillType;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Area;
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
import com.divudi.core.entity.UserPreference;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.ItemFeeFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.facade.PersonFacade;
import com.divudi.core.facade.SessionInstanceFacade;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.ServiceSessionBean;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The amount of a new By Month booking and of a By Month settle (#27143): the
 * amount that the page checks and shows is the amount that it saves.
 */
public class ByMonthBookingAmountTest {

    private static final String AMOUNT_CHANGED = "The booking amount was changed. Open the booking again.";
    private static final String AMOUNT_NOT_KNOWN = "The booking amount is not known. Please select the session again.";
    private static final String TENDER_OPTION = "Allow Tenderd amount for channel booking";

    private String viewId;
    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final Set<String> optionsOn = new HashSet<>();
    private final List<Bill> newBills = new ArrayList<>();
    private final List<Payment> newPayments = new ArrayList<>();
    private final List<SessionInstance> listedSessions = new ArrayList<>();
    private int savedPatients;
    private double schemeDiscountPercent;
    private long nextId = 1;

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
        }

        @Override
        public Bill findWithoutCache(Object id) {
            return null;
        }
    };
    private final BillItemFacade billItemFacade = new BillItemFacade() {
        @Override
        public void create(BillItem bi) {
            bi.setId(nextId++);
        }

        @Override
        public void edit(BillItem bi) {
        }
    };
    private final BillSessionFacade billSessionFacade = new BillSessionFacade() {
        @Override
        public void create(BillSession bs) {
            bs.setId(nextId++);
        }

        @Override
        public void edit(BillSession bs) {
        }

        @Override
        public List<BillSession> findByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
            return new ArrayList<>();
        }
    };
    private final BillFeeFacade billFeeFacade = new BillFeeFacade() {
        @Override
        public void create(BillFee bf) {
            bf.setId(nextId++);
        }

        @Override
        public List<BillFee> findByJpql(String jpql) {
            return new ArrayList<>();
        }
    };
    private final PatientFacade patientFacade = new PatientFacade() {
        @Override
        public void create(Patient p) {
            savedPatients++;
        }

        @Override
        public void edit(Patient p) {
            savedPatients++;
        }
    };
    private final PersonFacade personFacade = new PersonFacade() {
        @Override
        public void edit(Person p) {
        }
    };
    private final PaymentFacade paymentFacade = new PaymentFacade() {
        @Override
        public void create(Payment p) {
            newPayments.add(p);
        }
    };
    private final ItemFeeFacade itemFeeFacade = new ItemFeeFacade() {
        @Override
        public List<ItemFee> findByJpql(String jpql, Map<String, Object> parameters) {
            Object session = parameters.get("ses");
            return session == null ? new ArrayList<>() : new ArrayList<>(((ServiceSession) session).getItemFees());
        }
    };
    private final SessionInstanceFacade sessionInstanceFacade = new SessionInstanceFacade() {
        @Override
        public List<SessionInstance> findByJpql(String jpql, Map<String, Object> parameters, TemporalType tt, int max) {
            return listedSessions;
        }
    };
    private final BillNumberGenerator numbers = new BillNumberGenerator() {
        @Override
        public synchronized String departmentBillNumberGenerator(Institution i, Department d, List<BillType> t, BillClassType c, String s) {
            return "N" + nextId++;
        }
    };
    private final ServiceSessionBean serials = new ServiceSessionBean() {
        @Override
        public Integer getNextNonReservedSerialNumber(SessionInstance si, List<Integer> reserved) {
            return 1;
        }

        @Override
        public Integer getNextAvailableReservedNumber(SessionInstance si, List<Integer> reserved, Integer selected) {
            return 2;
        }
    };
    private final BillBeanController billBean = new BillBeanController() {
        @Override
        public double calFeeValue(FeeType t, BillItem bi) {
            return 0;
        }

        @Override
        public double calFeeValue(FeeType t, Bill b) {
            return 0;
        }
    };
    private final PriceMatrixController discounts = new PriceMatrixController() {
        @Override
        public PaymentSchemeDiscount fetchChannellingMemberShipDiscount(PaymentMethod m, PaymentScheme s, Category c) {
            if (s == null) {
                return null;
            }
            PaymentSchemeDiscount d = new PaymentSchemeDiscount();
            d.setDiscountPercent(schemeDiscountPercent);
            return d;
        }
    };
    private final ConfigOptionApplicationController options = new ConfigOptionApplicationController() {
        @Override
        public Boolean getBooleanValueByKey(String key) {
            return optionsOn.contains(key);
        }

        @Override
        public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
            return optionsOn.contains(key) || defaultValue;
        }

        @Override
        public Long getLongValueByKey(String key, Long defaultValue) {
            return defaultValue;
        }
    };
    private final ItemForItemController itemsOfSession = new ItemForItemController() {
        @Override
        public List<Item> getItemsForParentItem(Item i) {
            return new ArrayList<>();
        }
    };
    private final SessionInstanceController sessionInstances = new SessionInstanceController() {
        @Override
        public void save(SessionInstance s) {
        }
    };
    private final DrawerController drawer = new DrawerController() {
        @Override
        public void updateDrawerForIns(List<Payment> payments) {
        }
    };
    private final EnumController methods = new EnumController() {
        @Override
        public List<PaymentMethod> getPaymentMethodsForChannelSettling() {
            return Arrays.asList(PaymentMethod.Cash, PaymentMethod.Card);
        }
    };
    private final SessionController login = new SessionController() {
        private final WebUser user = new WebUser();
        private final Institution institution = new Institution();
        private final Department department = new Department();
        private final UserPreference preference = new UserPreference();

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

        @Override
        public UserPreference getDepartmentPreference() {
            preference.setChannellingPaymentMethod(PaymentMethod.Cash);
            return preference;
        }
    };
    private final ViewScopeDataTransferController transfer = new ViewScopeDataTransferController();

    private BookingControllerViewScopeMonth page() throws Exception {
        BookingControllerViewScopeMonth page = new BookingControllerViewScopeMonth() {
            @Override
            String currentViewId() {
                return viewId;
            }

            @Override
            public void sendSmsAfterBooking() {
            }
        };
        page.getPaymentMethodData();
        Object[] fakes = {billFacade, billItemFacade, billSessionFacade, billFeeFacade, patientFacade, personFacade, paymentFacade,
            itemFeeFacade, sessionInstanceFacade, numbers, serials, billBean, discounts, options,
            itemsOfSession, sessionInstances, drawer, methods, login, transfer};
        for (Field f : BookingControllerViewScopeMonth.class.getDeclaredFields()) {
            for (Object fake : fakes) {
                if (f.getType() != Object.class && (f.getType() == fake.getClass().getSuperclass() || f.getType() == fake.getClass())) {
                    f.setAccessible(true);
                    f.set(page, fake);
                }
            }
        }
        return page;
    }

    // ---- data ----
    private ItemFee fee(FeeType type, String name, double value) {
        ItemFee f = new ItemFee();
        f.setId(nextId++);
        f.setFeeType(type);
        f.setName(name);
        f.setFee(value);
        f.setFfee(value * 2);
        f.setDiscountAllowed(true);
        return f;
    }

    /** Doctor 1,000 and hospital the rest, plus an On-Call Fee that a cash booking does not pay. */
    private SessionInstance session(double cashTotal) {
        ServiceSession origin = new ServiceSession();
        origin.setId(nextId++);
        origin.setTotal(cashTotal);
        origin.setItemFees(new ArrayList<>(Arrays.asList(
                fee(FeeType.Staff, "Doctor", 1000),
                fee(FeeType.OwnInstitution, "Hospital", cashTotal - 1000),
                fee(FeeType.OwnInstitution, "On-Call Fee", 200))));
        SessionInstance s = new SessionInstance();
        s.setId(nextId++);
        s.setOriginatingSession(origin);
        s.setSessionDate(new Date());
        s.setSessionTime(new Date());
        return s;
    }

    private Patient patient() {
        Calendar dob = Calendar.getInstance();
        dob.add(Calendar.YEAR, -30);
        Patient p = new Patient();
        p.setId(nextId++);
        Person person = new Person();
        person.setId(nextId++);
        person.setName("Test");
        person.setDob(dob.getTime());
        person.setPhone("0");
        person.setMobile("0");
        person.setArea(new Area());
        p.setPerson(person);
        return p;
    }

    /** A new-booking page with the default method Cash and no known net total. */
    private BookingControllerViewScopeMonth restoredBookingPage(SessionInstance s) throws Exception {
        BookingControllerViewScopeMonth page = page();
        page.setSelectedSessionInstance(s);
        page.setPaymentMethod(PaymentMethod.Cash);
        page.setPatient(patient());
        assertNull(page.getFeeNetTotalForSelectedBill());
        return page;
    }

    private void assertNothingSaved() {
        assertTrue(newBills.isEmpty());
        assertTrue(newPayments.isEmpty());
        assertEquals(0, savedPatients);
    }

    private void assertOneBookingOf(double amount) {
        assertEquals(1, newBills.size(), faces.messages.toString());
        assertEquals(amount, newBills.get(0).getNetTotal(), 0.001);
        assertEquals(amount, newBills.get(0).getPaidAmount(), 0.001);
        assertEquals(1, newPayments.size());
        assertEquals(amount, newPayments.get(0).getPaidValue(), 0.001);
    }

    // ---- new booking ----
    @Test
    public void unknownTotal_lowTenderIsRefused_normalAdd() throws Exception {
        optionsOn.add(TENDER_OPTION);
        BookingControllerViewScopeMonth page = restoredBookingPage(session(1500));
        page.setStrTenderedValue("100");
        page.addNormalChannelBooking();
        assertTrue(faces.messages.toString().contains("The payable amount is 1500.00"), faces.messages.toString());
        assertNothingSaved();
    }

    @Test
    public void unknownTotal_lowTenderIsRefused_reservedAdd() throws Exception {
        optionsOn.add(TENDER_OPTION);
        BookingControllerViewScopeMonth page = restoredBookingPage(session(1500));
        page.setStrTenderedValue("100");
        page.addReservedChannelBooking();
        assertTrue(faces.messages.toString().contains("The payable amount is 1500.00"), faces.messages.toString());
        assertNothingSaved();
    }

    @Test
    public void unknownTotal_checkPaidAmountAndPaymentAreTheSame_normalAdd() throws Exception {
        optionsOn.add(TENDER_OPTION);
        BookingControllerViewScopeMonth page = restoredBookingPage(session(1500));
        page.setStrTenderedValue("1500");
        page.addNormalChannelBooking();
        assertEquals(1500.0, page.getFeeNetTotalForSelectedBill());
        assertOneBookingOf(1500);
    }

    @Test
    public void unknownTotal_checkPaidAmountAndPaymentAreTheSame_reservedAdd() throws Exception {
        optionsOn.add(TENDER_OPTION);
        BookingControllerViewScopeMonth page = restoredBookingPage(session(1500));
        page.setStrTenderedValue("1500");
        page.addReservedChannelBooking();
        assertOneBookingOf(1500);
    }

    @Test
    public void unknownTotal_isCalculatedForOtherMethods() throws Exception {
        SessionInstance s = session(1500);
        s.getOriginatingSession().setTotal(0.0);
        BookingControllerViewScopeMonth page = restoredBookingPage(s);
        page.setPaymentMethod(PaymentMethod.Card);
        page.addNormalChannelBooking();
        assertOneBookingOf(1500);
    }

    @Test
    public void unknownTotal_usesTheSchemeOfThePage() throws Exception {
        optionsOn.add(TENDER_OPTION);
        schemeDiscountPercent = 10;
        BookingControllerViewScopeMonth page = restoredBookingPage(session(1500));
        page.setPaymentScheme(new PaymentScheme());
        page.setStrTenderedValue("1349");
        page.addNormalChannelBooking();
        assertTrue(faces.messages.toString().contains("The payable amount is 1350.00"), faces.messages.toString());
        assertNothingSaved();
        page.setStrTenderedValue("1350");
        page.addNormalChannelBooking();
        assertEquals(1350.0, newPayments.get(0).getPaidValue(), 0.001);
    }

    @Test
    public void totalStillUnknown_isRefusedAndNothingIsSaved() throws Exception {
        for (PaymentMethod method : new PaymentMethod[]{PaymentMethod.Cash, PaymentMethod.Card, PaymentMethod.OnCall}) {
            for (boolean reserved : new boolean[]{false, true}) {
                for (SessionInstance s : new SessionInstance[]{null, new SessionInstance()}) {
                    faces.messages.clear();
                    BookingControllerViewScopeMonth page = restoredBookingPage(s);
                    page.setPaymentMethod(method);
                    page.addChannelBooking(reserved);
                    assertEquals(Collections.singletonList(AMOUNT_NOT_KNOWN), faces.messages);
                    assertNothingSaved();
                }
            }
        }
    }

    @Test
    public void openedPage_hasTheTotalOfTheRestoredSession_notOfTheFirstListedSession() throws Exception {
        viewId = "/channel/channel_booking_by_month.xhtml";
        listedSessions.add(session(2500));
        transfer.setSelectedSessionInstance(session(1500));
        transfer.setNeedToPrepareForNewBooking(true);
        BookingControllerViewScopeMonth page = page();
        page.init();
        assertEquals(1500.0, page.getFeeNetTotalForSelectedBill());

        optionsOn.add(TENDER_OPTION);
        page.setPatient(patient());
        page.setStrTenderedValue("1500");
        page.addNormalChannelBooking();
        assertOneBookingOf(1500);
    }

    // ---- settle ----
    private BillSession onCallBooking() {
        SessionInstance s = session(1500);
        Bill bill = new BilledBill();
        bill.setId(nextId++);
        bill.setBillType(BillType.ChannelOnCall);
        bill.setPaymentMethod(PaymentMethod.OnCall);
        for (ItemFee f : s.getOriginatingSession().getItemFees().subList(0, 2)) {
            BillFee bf = new BillFee();
            bf.setFee(f);
            bf.setFeeValue(f.getFee());
            bf.setFeeGrossValue(f.getFee());
            bill.getBillFees().add(bf);
        }
        BillSession bs = new BillSession();
        bs.setId(nextId++);
        bs.setBill(bill);
        bs.setSessionInstance(s);
        return bs;
    }

    private BookingControllerViewScopeMonth settlePage(BillSession bs, PaymentScheme scheme) throws Exception {
        BookingControllerViewScopeMonth page = page();
        Field selected = BookingControllerViewScopeMonth.class.getDeclaredField("selectedBillSession");
        selected.setAccessible(true);
        selected.set(page, bs);
        page.setSettlePaymentMethod(PaymentMethod.Cash);
        page.setPaymentScheme(scheme);
        page.calculateSelectedBillSessionTotalForSettlingByBillFees();
        // Settle passes the amount check and then stops at the tendered amount.
        optionsOn.add(TENDER_OPTION);
        return page;
    }

    @Test
    public void settle_isRefusedWhenAnotherTabChangedTheAmount() throws Exception {
        schemeDiscountPercent = 10;
        BillSession bs = onCallBooking();
        BookingControllerViewScopeMonth first = settlePage(bs, null);
        assertEquals(1500.0, first.getFeeNetTotalForSelectedBill());
        BookingControllerViewScopeMonth second = settlePage(bs, new PaymentScheme());
        assertEquals(1350.0, bs.getBill().getNetTotal(), 0.001);

        first.setStrTenderedValue("1500");
        first.settleCredit();
        assertEquals(Collections.singletonList(AMOUNT_CHANGED), faces.messages);
        assertNothingSaved();

        faces.messages.clear();
        second.settleCredit();
        assertEquals(Collections.singletonList("Please Enter Tenderd Amount"), faces.messages);
    }

    @Test
    public void settle_afterASchemeChangeOnThePage_isNotRefusedForTheAmount() throws Exception {
        schemeDiscountPercent = 33.333;
        BookingControllerViewScopeMonth page = settlePage(onCallBooking(), null);
        page.setPaymentScheme(new PaymentScheme());
        page.calculateSelectedBillSessionTotalForSettlingByBillFees();
        page.settleCredit();
        assertEquals(Collections.singletonList("Please Enter Tenderd Amount"), faces.messages);
    }

    @Test
    public void shownNetTotalRule() {
        assertNull(BookingControllerViewScopeMonth.shownNetTotalError(1500.0, 1500.0));
        assertNull(BookingControllerViewScopeMonth.shownNetTotalError(1500.0, 1500.004));
        assertNull(BookingControllerViewScopeMonth.shownNetTotalError(0.0, 0.0));
        assertEquals(AMOUNT_CHANGED, BookingControllerViewScopeMonth.shownNetTotalError(1500.0, 1500.02));
        assertEquals(AMOUNT_CHANGED, BookingControllerViewScopeMonth.shownNetTotalError(1500.0, 1350.0));
        assertEquals(AMOUNT_CHANGED, BookingControllerViewScopeMonth.shownNetTotalError(null, 1500.0));
        assertEquals(AMOUNT_CHANGED, BookingControllerViewScopeMonth.shownNetTotalError(1500.0, Double.NaN));
    }

    // ---- cancel ----
    @Test
    public void cancelledBooking_showsNoNetTotalAndNoBalance() throws Exception {
        BillSession bs = onCallBooking();
        BookingControllerViewScopeMonth page = settlePage(bs, null);
        assertEquals(1500.0, page.getCashBalance());
        page.channelBookingCancel();
        assertEquals(1500.0, page.getFeeNetTotalForSelectedBill(), "a refused cancel keeps the totals");

        bs.getBill().setCancelled(true);
        page.channelBookingCancel();
        assertNull(page.getFeeNetTotalForSelectedBill());
        assertNull(page.getFeeDiscountForSelectedBill());
        assertEquals(0.0, page.getCashBalance());
    }
}
