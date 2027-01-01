package com.divudi.bean.cashTransaction;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.BillController;
import com.divudi.bean.common.IouBillController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.cashTransaction.DenominationTransaction;
import com.divudi.ejb.BillNumberGenerator;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Record Income and Record Expenses need a payment to settle (#27584). A cheque
 * row needs a cheque date (#27585). Remove takes the selected row (#27589).
 */
class CashierPaymentListChecksTest {

    private static final String NO_PAYMENT = "Add at least one payment";
    private static final String NO_CHEQUE_DATE = "Please enter the cheque date";

    private final RecordingFacesContext faces = new RecordingFacesContext();
    /** What was numbered, saved or changed in the drawer, in order. */
    private final List<String> steps = new ArrayList<>();
    private FinancialTransactionController controller;

    @BeforeEach
    void setUp() throws Exception {
        faces.install();
        controller = new FinancialTransactionController();
        controller.billNumberGenerator = new BillNumberGenerator() {
            @Override
            public String departmentBillNumberGeneratorYearly(Department dep, BillTypeAtomic billType) {
                steps.add("number");
                return "N1";
            }
        };
        inject("sessionController", new SessionController() {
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
        inject("billController", new BillController() {
            @Override
            public void save(Bill bill) {
                steps.add("bill");
            }
        });
        inject("paymentController", new PaymentController() {
            @Override
            public void save(Payment payment) {
                steps.add("payment");
            }
        });
        inject("drawerController", new DrawerController() {
            @Override
            public void updateDrawerForIns(List<Payment> payments) {
                steps.add("drawer in");
            }

            @Override
            public void updateDrawerForOuts(List<Payment> payments) {
                steps.add("drawer out");
            }
        });
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    private void inject(String name, Object value) throws Exception {
        Field field = FinancialTransactionController.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(controller, value);
    }

    private void newBill(BillType billType, BillTypeAtomic billTypeAtomic) {
        Bill bill = new Bill();
        bill.setBillType(billType);
        bill.setBillTypeAtomic(billTypeAtomic);
        controller.setCurrentBill(bill);
        controller.setCurrentBillPayments(new ArrayList<>());
    }

    private static Payment payment(PaymentMethod method, double value) {
        Payment payment = new Payment();
        payment.setPaymentMethod(method);
        payment.setPaidValue(value);
        return payment;
    }

    @Test
    void incomeWithoutAPaymentIsRefused() {
        newBill(BillType.SUPPLEMENTARY_INCOME, BillTypeAtomic.SUPPLEMENTARY_INCOME);

        assertEquals("", controller.settleIncomeBill());

        controller.setCurrentBillPayments(null);
        assertEquals("", controller.settleIncomeBill());

        assertEquals(Collections.emptyList(), steps);
        assertEquals(Arrays.asList(NO_PAYMENT, NO_PAYMENT), faces.messages);
    }

    @Test
    void expenseWithoutAPaymentIsRefused() {
        newBill(BillType.OPERATIONAL_EXPENSES, BillTypeAtomic.OPERATIONAL_EXPENSES);

        assertEquals("", controller.settleExpensesBill());

        controller.setCurrentBillPayments(null);
        assertEquals("", controller.settleExpensesBill());

        assertEquals(Collections.emptyList(), steps);
        assertEquals(Arrays.asList(NO_PAYMENT, NO_PAYMENT), faces.messages);
    }

    @Test
    void incomeWithOnePaymentSettles() {
        newBill(BillType.SUPPLEMENTARY_INCOME, BillTypeAtomic.SUPPLEMENTARY_INCOME);
        controller.getCurrentBillPayments().add(payment(PaymentMethod.Cash, 100));

        assertEquals("/cashier/income_bill_print?faces-redirect=true", controller.settleIncomeBill());

        assertEquals(Arrays.asList("number", "bill", "payment", "drawer in"), steps);
    }

    @Test
    void expenseWithOnePaymentSettles() {
        newBill(BillType.OPERATIONAL_EXPENSES, BillTypeAtomic.OPERATIONAL_EXPENSES);
        controller.getCurrentBillPayments().add(payment(PaymentMethod.Cash, -100));

        assertEquals("/cashier/expense_bill_print?faces-redirect=true", controller.settleExpensesBill());

        assertEquals(Arrays.asList("number", "bill", "payment", "drawer out"), steps);
    }

    @Test
    void excessChequeWithoutADateIsNotAdded() {
        newBill(BillType.ShiftExcess, null);
        Payment cheque = payment(PaymentMethod.Cheque, 100);
        controller.setCurrentPayment(cheque);

        controller.addExcessRecord();

        assertTrue(controller.getCurrentBillPayments().isEmpty());
        // The typed values stay on the page, so the cashier adds only the date.
        assertSame(cheque, controller.getCurrentPayment());
        assertEquals(Arrays.asList(NO_CHEQUE_DATE), faces.messages);
    }

    @Test
    void excessChequeWithADateIsAdded() {
        newBill(BillType.ShiftExcess, null);
        Payment cheque = payment(PaymentMethod.Cheque, 100);
        cheque.setChequeDate(new Date());
        controller.setCurrentPayment(cheque);

        controller.addExcessRecord();

        assertEquals(1, controller.getCurrentBillPayments().size());
        assertEquals(100.0, controller.getCurrentBill().getTotal());
    }

    @Test
    void excessCashWithoutADateIsAdded() {
        newBill(BillType.ShiftExcess, null);
        controller.setCurrentPayment(payment(PaymentMethod.Cash, 100));

        controller.addExcessRecord();

        assertEquals(1, controller.getCurrentBillPayments().size());
    }

    @Test
    void theOtherPagesDoNotAddAChequeWithoutADate() {
        assertChequeRefused(BillType.SUPPLEMENTARY_INCOME, BillTypeAtomic.SUPPLEMENTARY_INCOME,
                () -> controller.addPaymentToIncomeBill());
        assertChequeRefused(BillType.OPERATIONAL_EXPENSES, BillTypeAtomic.OPERATIONAL_EXPENSES,
                () -> controller.addPaymentToExpenseBill());
        assertChequeRefused(BillType.ShiftStartFundBill, null,
                () -> controller.addPaymentToInitialFundBill());
        assertChequeRefused(BillType.ShiftEndFundBill, null,
                () -> controller.addPaymentToShiftEndFundBill());
        assertChequeRefused(BillType.WithdrawalFundBill, null,
                () -> controller.addPaymentToWithdrawalFundBill());
    }

    @Test
    void removeTakesTheSelectedRowOfTwoNewRows() {
        for (int selected = 0; selected < 2; selected++) {
            newBill(BillType.SUPPLEMENTARY_INCOME, BillTypeAtomic.SUPPLEMENTARY_INCOME);
            List<Payment> rows = controller.getCurrentBillPayments();
            rows.add(payment(PaymentMethod.Cash, 100));
            rows.add(payment(PaymentMethod.Card, 200));
            Payment kept = rows.get(1 - selected);
            controller.setRemovingPayment(rows.get(selected));

            controller.removePayment();

            assertEquals(1, rows.size());
            assertSame(kept, rows.get(0));
            assertEquals(kept.getPaidValue(), controller.getCurrentBill().getTotal());
            assertEquals(kept.getPaidValue(), controller.getCurrentBill().getNetTotal());
        }
    }

    @Test
    void removeMovesTheShiftStartDenominationsToARowWhichStays() {
        newBill(BillType.ShiftStartFundBill, null);
        List<Payment> rows = controller.getCurrentBillPayments();
        Payment first = payment(PaymentMethod.Cash, 100);
        Payment last = payment(PaymentMethod.Cash, 200);
        rows.add(first);
        rows.add(last);
        DenominationTransaction denomination = new DenominationTransaction();
        denomination.setPayment(last);
        controller.setDenominationTransactions(new ArrayList<>(Arrays.asList(denomination)));

        controller.setRemovingPayment(last);
        controller.removePayment();
        assertSame(first, denomination.getPayment());

        controller.setRemovingPayment(first);
        controller.removePayment();
        assertNull(denomination.getPayment());
    }

    @Test
    void removeFromTheDepositTakesTheSelectedRowAndGivesBackItsOriginal() {
        for (int selected = 0; selected < 2; selected++) {
            newBill(BillType.DepositFundBill, BillTypeAtomic.FUND_DEPOSIT_BILL);
            List<Payment> available = new ArrayList<>();
            controller.setDepositableNonCashPayments(available);
            List<Payment> rows = controller.getCurrentBillPayments();
            for (double value : new double[]{100, 200}) {
                Payment row = payment(PaymentMethod.Cheque, value);
                row.setReferancePayment(payment(PaymentMethod.Cheque, value));
                rows.add(row);
            }
            Payment removed = rows.get(selected);
            Payment kept = rows.get(1 - selected);

            controller.removeNonCashPaymentFromDepositBill(removed);

            assertEquals(1, rows.size());
            assertSame(kept, rows.get(0));
            assertEquals(1, available.size());
            assertSame(removed.getReferancePayment(), available.get(0));
            assertEquals(kept.getPaidValue(), controller.getCurrentBill().getTotal());
        }
    }

    @Test
    void removeFromTheIouSettlementTakesTheSelectedRow() {
        for (int selected = 0; selected < 2; selected++) {
            IouBillController iou = new IouBillController();
            iou.setSettlingIuos(new ArrayList<>(Arrays.asList(payment(PaymentMethod.IOU, 300))));
            List<Payment> rows = iou.getPaymentsForsettlingIuos();
            rows.add(payment(PaymentMethod.Cash, 100));
            rows.add(payment(PaymentMethod.Cash, 200));
            Payment kept = rows.get(1 - selected);
            iou.setRemovingPayment(rows.get(selected));

            iou.removePayment();

            assertEquals(1, rows.size());
            assertSame(kept, rows.get(0));
            assertEquals(kept.getPaidValue(), iou.getCurrent().getTotal());
        }
    }

    private void assertChequeRefused(BillType billType, BillTypeAtomic billTypeAtomic, Runnable add) {
        newBill(billType, billTypeAtomic);
        controller.setCurrentPayment(payment(PaymentMethod.Cheque, 100));
        faces.messages.clear();

        add.run();

        assertTrue(controller.getCurrentBillPayments().isEmpty(), billType.name());
        assertEquals(Arrays.asList(NO_CHEQUE_DATE), faces.messages, billType.name());
    }
}
