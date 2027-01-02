package com.divudi.bean.channel;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.cashTransaction.DrawerController;
import com.divudi.bean.cashTransaction.FinancialTransactionController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.cashTransaction.Drawer;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.DrawerFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.ejb.BillNumberGenerator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pay Agent records the payment and follows the drawer rules of Pay Doctor
 * (#27513).
 */
class ChannelAgentPaymentRecordTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();
    /** What was saved or changed, in order. */
    private final List<String> steps = new ArrayList<>();
    private final List<Payment> payments = new ArrayList<>();
    /** The copy of the drawer which the session keeps. */
    private final Drawer drawer = new Drawer();
    /** The drawer as the database has it. */
    private final Drawer storedDrawer = new Drawer();
    private Drawer sessionDrawer = drawer;
    private boolean drawerManagement = true;
    private ChannelStaffPaymentBillController controller;

    @BeforeEach
    void oneUnpaidAgencyFee() throws Exception {
        faces.install();
        drawer.setId(1L);
        storedDrawer.setId(1L);

        controller = new ChannelStaffPaymentBillController();
        selectUnpaidFee();
        controller.drawerFacade = new DrawerFacade() {
            @Override
            public Drawer findWithoutCache(Object id) {
                return storedDrawer;
            }
        };
        controller.configOptionApplicationController = new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return drawerManagement;
            }
        };
        controller.financialTransactionController = new FinancialTransactionController() {
            @Override
            public Drawer getLoggedUserDrawer() {
                return sessionDrawer;
            }
        };
        controller.drawerController = new DrawerController() {
            @Override
            public void updateDrawerForOuts(Payment payment) {
                steps.add("drawer");
                if (payment.getPaymentMethod() == PaymentMethod.Cash && storedDrawer.getCashInHandValue() != null) {
                    storedDrawer.setCashInHandValue(storedDrawer.getCashInHandValue() + payment.getPaidValue());
                }
            }
        };
        controller.setSessionController(new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                return new WebUser();
            }

            @Override
            public Department getDepartment() {
                return new Department();
            }

            @Override
            public Institution getInstitution() {
                return new Institution();
            }
        });
        controller.billNumberBean = new BillNumberGenerator() {
            @Override
            public String departmentBillNumberGenerator(Department dep, BillType billType,
                    BillClassType billClassType, BillNumberSuffix billNumberSuffix) {
                return "D1";
            }

            @Override
            public synchronized String institutionBillNumberGenerator(Institution ins, BillType billType,
                    BillClassType billClassType, BillNumberSuffix billNumberSuffix) {
                return "I1";
            }
        };
        controller.setBillFacade(new BillFacade() {
            @Override
            public void create(Bill bill) {
                steps.add("bill");
            }
        });
        controller.setBillItemFacade(new BillItemFacade() {
            @Override
            public void create(BillItem billItem) {
                steps.add("item");
            }
        });
        controller.billFeeFacade = new BillFeeFacade() {
            @Override
            public void create(BillFee billFee) {
            }

            @Override
            public void edit(BillFee billFee) {
            }
        };
        Field paymentFacade = ChannelStaffPaymentBillController.class.getDeclaredField("paymentFacade");
        paymentFacade.setAccessible(true);
        paymentFacade.set(controller, new PaymentFacade() {
            @Override
            public void create(Payment payment) {
                steps.add("payment");
                payments.add(payment);
            }

            @Override
            public void edit(Payment payment) {
            }
        });
    }

    @AfterEach
    void clearFacesContext() {
        faces.uninstall();
    }

    @Test
    void cashPaymentRecordsOnePaymentAndUpdatesTheDrawer() {
        cashInDrawer(500.0);

        pay(PaymentMethod.Cash);

        assertEquals(Arrays.asList("bill", "payment", "drawer", "item"), steps);
        assertPayment(PaymentMethod.Cash);
    }

    @Test
    void shortDrawerSavesNothing() {
        cashInDrawer(499.0);

        pay(PaymentMethod.Cash);

        assertRefused();
    }

    @Test
    void cardPaymentIsRecordedWithoutTheCashCheck() {
        cashInDrawer(0.0);

        pay(PaymentMethod.Card);

        assertEquals(Arrays.asList("bill", "payment", "drawer", "item"), steps);
        assertPayment(PaymentMethod.Card);
    }

    @Test
    void secondCashPaymentSeesTheFirst() {
        cashInDrawer(500.0);
        pay(PaymentMethod.Cash);
        steps.clear();

        selectUnpaidFee();
        pay(PaymentMethod.Cash);

        assertEquals(500.0, drawer.getCashInHandValue().doubleValue(), "The session copy is still the old one");
        assertRefused();
    }

    @Test
    void drawerWithNoCashValueHasNoCash() {
        pay(PaymentMethod.Cash);

        assertRefused();
    }

    @Test
    void noDrawerHasNoCash() {
        sessionDrawer = null;

        pay(PaymentMethod.Cash);

        assertRefused();
    }

    @Test
    void noDrawerIsNotReadWhenDrawerManagementIsOff() {
        sessionDrawer = null;
        drawerManagement = false;

        pay(PaymentMethod.Cash);

        assertEquals(Arrays.asList("bill", "payment", "drawer", "item"), steps);
        assertPayment(PaymentMethod.Cash);
    }

    private void selectUnpaidFee() {
        BillFee fee = new BillFee();
        fee.setFeeValue(500.0);
        controller.setPayingBillFees(new ArrayList<>(Collections.singletonList(fee)));
        controller.setDueBillFees(new ArrayList<>(Collections.singletonList(fee)));
    }

    private void cashInDrawer(double value) {
        drawer.setCashInHandValue(value);
        storedDrawer.setCashInHandValue(value);
    }

    private void assertRefused() {
        assertEquals(Collections.emptyList(), steps);
        assertTrue(faces.messages.contains("Not enough cash in your drawer to make this payment"));
    }

    private void pay(PaymentMethod method) {
        controller.setPaymentMethod(method);
        controller.settleBillAgent();
    }

    private void assertPayment(PaymentMethod method) {
        assertEquals(1, payments.size());
        assertEquals(method, payments.get(0).getPaymentMethod());
        assertEquals(-500.0, payments.get(0).getPaidValue());
    }
}
