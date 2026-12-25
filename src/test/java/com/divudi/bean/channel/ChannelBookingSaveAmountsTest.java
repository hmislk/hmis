package com.divudi.bean.channel;

import com.divudi.bean.common.BillBeanController;
import com.divudi.bean.common.PriceMatrixController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Category;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.ItemFee;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.ServiceSession;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.core.facade.AgentHistoryFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.InstitutionFacade;
import com.divudi.core.facade.ItemFeeFacade;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.ServiceSessionBean;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Runs saveBilledBill of the By Date and By Month controllers with stub
 * services, so the order of the calculation is tested (#27200, #27168).
 * Session fees: 2200 local, 2900 foreigner. Added item: 500 local, 700 foreigner.
 */
class ChannelBookingSaveAmountsTest {

    private static final Class<?>[] PAGES = {BookingControllerViewScope.class, BookingControllerViewScopeMonth.class};

    /** Booking options. */
    private static class Booking {

        PaymentMethod method;
        boolean foreigner;
        boolean discount;
        boolean addedItem;
        double agentDebit;
        double discountPercent = 10;
        double sessionPrice = 2200;

        Booking(PaymentMethod method, boolean foreigner, boolean discount, boolean addedItem) {
            this.method = method;
            this.foreigner = foreigner;
            this.discount = discount;
            this.addedItem = addedItem;
        }
    }

    @Test
    void onCallBalanceIsTheNetTotal() throws Exception {
        for (Class<?> page : PAGES) {
            assertOnCall(page, new Booking(PaymentMethod.OnCall, false, false, false), 2200);
            assertOnCall(page, new Booking(PaymentMethod.OnCall, true, false, false), 2900);
            assertOnCall(page, new Booking(PaymentMethod.OnCall, false, true, false), 1980);
            assertOnCall(page, new Booking(PaymentMethod.OnCall, true, false, true), 3600);
        }
    }

    @Test
    void cashPaidAmountIsTheNetTotal() throws Exception {
        for (Class<?> page : PAGES) {
            assertPaidAtOnce(page, new Booking(PaymentMethod.Cash, false, false, false), 2200);
            assertPaidAtOnce(page, new Booking(PaymentMethod.Cash, true, false, false), 2900);
            assertPaidAtOnce(page, new Booking(PaymentMethod.Cash, false, true, false), 1980);
            assertPaidAtOnce(page, new Booking(PaymentMethod.Cash, false, false, true), 2700);
        }
    }

    /** #27205: the By Month booking has paid the net total, not the session total, for every paid method. */
    @Test
    void byMonthPaidAmountIsTheNetTotalForEveryPaidMethod() throws Exception {
        for (PaymentMethod m : new PaymentMethod[]{PaymentMethod.Cash, PaymentMethod.Card, PaymentMethod.Cheque,
            PaymentMethod.Slip, PaymentMethod.MultiplePaymentMethods, PaymentMethod.Staff,
            PaymentMethod.Credit, PaymentMethod.Agent}) {
            Class<?> page = BookingControllerViewScopeMonth.class;
            String where = m.name();
            assertEquals(1980, save(page, new Booking(m, false, true, false)).getPaidAmount(), 0.001, where + " discount");
            assertEquals(2700 * 0.9, save(page, new Booking(m, false, true, true)).getPaidAmount(), 0.001, where + " item and discount");
            assertEquals(2200, save(page, new Booking(m, false, false, false)).getPaidAmount(), 0.001, where + " no discount");
        }
    }

    /** Credit is not paid at booking but paidAmount is already non-zero; it stays non-zero. */
    @Test
    void byMonthCreditKeepsNonZeroPaidAmount() throws Exception {
        assertEquals(1980, save(BookingControllerViewScopeMonth.class, new Booking(PaymentMethod.Credit, false, true, false)).getPaidAmount(), 0.001);
        assertEquals(2200, save(BookingControllerViewScopeMonth.class, new Booking(PaymentMethod.Credit, false, false, false)).getPaidAmount(), 0.001);
    }

    /** A free booking (100% discount) has paid nothing: paidAmount 0, as applyFinalAmounts already does for Cash. */
    @Test
    void byMonthFreeBookingPaidAmountIsZero() throws Exception {
        for (PaymentMethod m : new PaymentMethod[]{PaymentMethod.Cash, PaymentMethod.Staff, PaymentMethod.Credit}) {
            Booking b = new Booking(m, false, true, false);
            b.discountPercent = 100;
            Bill bill = save(BookingControllerViewScopeMonth.class, b);
            assertEquals(0, bill.getNetTotal(), 0.001, m.name());
            assertEquals(0, bill.getPaidAmount(), 0.001, m.name());
        }
    }

    @Test
    void byMonthOnCallPaidAmountStaysZero() throws Exception {
        Class<?> page = BookingControllerViewScopeMonth.class;
        assertEquals(0, save(page, new Booking(PaymentMethod.OnCall, false, true, false)).getPaidAmount(), 0.001);
        assertEquals(0, save(page, new Booking(PaymentMethod.OnCall, false, true, true)).getPaidAmount(), 0.001);
    }

    @Test
    void agentIsDebitedAsBefore() throws Exception {
        for (Class<?> page : PAGES) {
            Booking b = new Booking(PaymentMethod.Agent, true, false, false);
            assertPaidAtOnce(page, b, 2900);
            // The debit is still the session total; this change does not move it.
            assertEquals(-2200, b.agentDebit, 0.001, page.getSimpleName());
        }
    }

    private void assertOnCall(Class<?> page, Booking booking, double netTotal) throws Exception {
        Bill bill = save(page, booking);
        String where = page.getSimpleName() + " " + netTotal;
        assertEquals(netTotal, bill.getNetTotal(), 0.001, where);
        assertEquals(netTotal, bill.getBalance(), 0.001, where);
        assertEquals(0, bill.getPaidAmount(), 0.001, where);
    }

    private void assertPaidAtOnce(Class<?> page, Booking booking, double netTotal) throws Exception {
        Bill bill = save(page, booking);
        String where = page.getSimpleName() + " " + netTotal;
        assertEquals(netTotal, bill.getNetTotal(), 0.001, where);
        assertEquals(netTotal, bill.getPaidAmount(), 0.001, where);
        assertEquals(0, bill.getBalance(), 0.001, where);
    }

    private Bill save(Class<?> page, Booking booking) throws Exception {
        Object controller = page.getDeclaredConstructor().newInstance();

        Institution institution = new Institution();
        Department department = new Department();
        department.setDepartmentCode("T");
        WebUser user = new WebUser();

        ServiceSession session = new ServiceSession();
        session.setTotal(booking.sessionPrice);
        SessionInstance instance = new SessionInstance();
        instance.setOriginatingSession(session);

        List<ItemFee> sessionFees = Arrays.asList(fee(FeeType.OwnInstitution, 1000, 1400), fee(FeeType.Staff, 1200, 1500));
        List<ItemFee> itemFees = Arrays.asList(fee(FeeType.OwnInstitution, 500, 700));

        Patient patient = new Patient();
        patient.setId(1L);
        patient.setPerson(new Person());

        set(controller, "selectedSessionInstance", instance);
        set(controller, "patient", patient);
        set(controller, "paymentMethod", booking.method);
        set(controller, "foriegn", booking.foreigner);
        if (booking.method == PaymentMethod.Agent) {
            set(controller, "institution", new Institution());
        }
        if (booking.addedItem) {
            Item added = new Item();
            added.setId(2L);
            itemFees.get(0).setItem(added);
            set(controller, "itemsAddedToBooking", new ArrayList<>(Arrays.asList(added)));
            set(controller, "addedItemFees", new ArrayList<>(itemFees));
        }
        // What the page shows before the save.
        double shown = (booking.foreigner ? 2900 : 2200) + (booking.addedItem ? (booking.foreigner ? 700 : 500) : 0);
        set(controller, "feeNetTotalForSelectedBill", booking.discount ? shown * (100 - booking.discountPercent) / 100 : shown);

        set(controller, "sessionController", new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                return user;
            }

            @Override
            public Department getDepartment() {
                return department;
            }

            @Override
            public Institution getInstitution() {
                return institution;
            }
        });
        set(controller, "billNumberBean", new BillNumberGenerator() {
            @Override
            public synchronized String departmentBillNumberGenerator(Institution i, Department d, com.divudi.core.data.BillType t, com.divudi.core.data.BillClassType c, String suffix) {
                return "1";
            }

            @Override
            public synchronized String departmentBillNumberGenerator(Institution i, Department d, List<com.divudi.core.data.BillType> t, com.divudi.core.data.BillClassType c, String suffix) {
                return "1";
            }
        });
        set(controller, "priceMatrixController", new PriceMatrixController() {
            @Override
            public PaymentSchemeDiscount fetchChannellingMemberShipDiscount(PaymentMethod m, PaymentScheme s, Category c) {
                if (!booking.discount) {
                    return null;
                }
                PaymentSchemeDiscount d = new PaymentSchemeDiscount();
                d.setDiscountPercent(booking.discountPercent);
                return d;
            }
        });
        set(controller, "billBeanController", new BillBeanController() {
            @Override
            public double calFeeValue(FeeType feeType, BillItem billItem) {
                return 0;
            }

            @Override
            public double calFeeValue(FeeType feeType, Bill bill) {
                return 0;
            }
        });
        set(controller, "serviceSessionBean", new ServiceSessionBean() {
            @Override
            public Integer getNextNonReservedSerialNumber(SessionInstance si, List<Integer> reservedNumbers) {
                return 1;
            }
        });
        set(controller, "itemFeeFacade", new ItemFeeFacade() {
            @Override
            public List<ItemFee> findByJpql(String jpql, Map parameters) {
                return parameters.containsKey("ses") ? sessionFees : itemFees;
            }
        });
        set(controller, "billFacade", new BillFacade() {
            @Override
            public void create(Bill b) {
            }

            @Override
            public void edit(Bill b) {
            }
        });
        set(controller, "billItemFacade", new BillItemFacade() {
            @Override
            public void create(BillItem b) {
            }

            @Override
            public void edit(BillItem b) {
            }
        });
        set(controller, "billFeeFacade", new BillFeeFacade() {
            @Override
            public void create(com.divudi.core.entity.BillFee f) {
            }
        });
        set(controller, "billSessionFacade", new BillSessionFacade() {
            @Override
            public void create(com.divudi.core.entity.BillSession s) {
            }

            @Override
            public void edit(com.divudi.core.entity.BillSession s) {
            }
        });
        set(controller, "institutionFacade", new InstitutionFacade() {
            @Override
            public double[] adjustBalance(Institution ins, double delta) {
                booking.agentDebit = delta;
                return new double[]{0, delta};
            }
        });
        set(controller, "agentHistoryFacade", new AgentHistoryFacade() {
            @Override
            public void create(com.divudi.core.entity.AgentHistory h) {
            }
        });

        Method method = page.getDeclaredMethod("saveBilledBill", boolean.class);
        method.setAccessible(true);
        try {
            return (Bill) method.invoke(controller, false);
        } catch (InvocationTargetException e) {
            throw new AssertionError(e.getCause());
        }
    }

    private static ItemFee fee(FeeType type, double local, double foreign) {
        ItemFee f = new ItemFee();
        f.setName(type.name());
        f.setFeeType(type);
        f.setFee(local);
        f.setFfee(foreign);
        f.setDiscountAllowed(true);
        return f;
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
