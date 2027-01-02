package com.divudi.bean.channel;

import com.divudi.bean.common.SessionController;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.facade.PaymentFacade;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * The channel booking pages keep the bank of a cheque payment (#27593).
 */
class BookingChequePaymentTest {

    private final List<Payment> created = new ArrayList<>();
    private final Institution bank = new Institution();
    private final Date chequeDate = new Date(0);

    private final PaymentFacade facade = new PaymentFacade() {
        @Override
        public void create(Payment p) {
            created.add(p);
        }
    };

    private BookingController addBooking() {
        BookingController c = new BookingController();
        c.setSessionController(new SessionController());
        c.paymentFacade = facade;
        return c;
    }

    private BookingControllerViewScope byDate() {
        BookingControllerViewScope c = new BookingControllerViewScope();
        c.setSessionController(new SessionController());
        c.paymentFacade = facade;
        return c;
    }

    private BookingControllerViewScopeMonth byMonth() {
        BookingControllerViewScopeMonth c = new BookingControllerViewScopeMonth();
        c.setSessionController(new SessionController());
        c.paymentFacade = facade;
        return c;
    }

    private static Bill bill() {
        Bill b = new BilledBill();
        b.setNetTotal(1500);
        return b;
    }

    private void fillCheque(PaymentMethodData data) {
        data.getCheque().setInstitution(bank);
        data.getCheque().setDate(chequeDate);
        data.getCheque().setNo("123456");
        data.getCheque().setTotalValue(1500);
    }

    private void assertSingleChequeKept(PaymentMethodData data, BiConsumer<Bill, PaymentMethod> createPayment) {
        fillCheque(data);
        createPayment.accept(bill(), PaymentMethod.Cheque);
        assertChequeKept();
    }

    private void assertMultipleChequeKept(PaymentMethodData data, BiConsumer<Bill, PaymentMethod> createPayment) {
        ComponentDetail cd = new ComponentDetail();
        cd.setPaymentMethod(PaymentMethod.Cheque);
        fillCheque(cd.getPaymentMethodData());
        data.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().add(cd);
        createPayment.accept(bill(), PaymentMethod.MultiplePaymentMethods);
        assertChequeKept();
    }

    private void assertChequeKept() {
        assertEquals(1, created.size());
        assertSame(bank, created.get(0).getBank());
        assertSame(chequeDate, created.get(0).getChequeDate());
        assertEquals("123456", created.get(0).getChequeRefNo());
        assertEquals(1500, created.get(0).getPaidValue(), 0.001);
    }

    private void assertOtherMethodsIgnoreChequeBank(Supplier<PaymentMethodData> data, BiConsumer<Bill, PaymentMethod> createPayment) {
        fillCheque(data.get());
        for (PaymentMethod pm : new PaymentMethod[]{PaymentMethod.Cash, PaymentMethod.ewallet,
            PaymentMethod.Agent, PaymentMethod.Credit, PaymentMethod.PatientDeposit,
            PaymentMethod.OnlineSettlement, PaymentMethod.Slip, PaymentMethod.Card}) {
            created.clear();
            createPayment.accept(bill(), pm);
            assertNull(created.get(0).getBank(), pm.name());
        }
    }

    @Test
    void addBookingSingleChequeKeepsBank() {
        BookingController c = addBooking();
        c.setPaymentMethod(PaymentMethod.Cheque);
        assertSingleChequeKept(c.getPaymentMethodData(), c::createPayment);
    }

    @Test
    void addBookingMultipleChequeKeepsBank() {
        BookingController c = addBooking();
        c.setPaymentMethod(PaymentMethod.MultiplePaymentMethods);
        assertMultipleChequeKept(c.getPaymentMethodData(), c::createPayment);
    }

    @Test
    void byDateSingleChequeKeepsBank() {
        BookingControllerViewScope c = byDate();
        assertSingleChequeKept(c.getPaymentMethodData(), c::createPayment);
    }

    @Test
    void byDateMultipleChequeKeepsBank() {
        BookingControllerViewScope c = byDate();
        assertMultipleChequeKept(c.getPaymentMethodData(), c::createPayment);
    }

    @Test
    void byMonthSingleChequeKeepsBank() {
        BookingControllerViewScopeMonth c = byMonth();
        assertSingleChequeKept(c.getPaymentMethodData(), c::createPayment);
    }

    @Test
    void byMonthMultipleChequeKeepsBank() {
        BookingControllerViewScopeMonth c = byMonth();
        c.setPaymentMethod(PaymentMethod.MultiplePaymentMethods);
        assertMultipleChequeKept(c.getPaymentMethodData(), c::createPayment);
    }

    @Test
    void otherMethodsDoNotTakeChequeBank() {
        BookingController a = addBooking();
        assertOtherMethodsIgnoreChequeBank(a::getPaymentMethodData, a::createPayment);
        BookingControllerViewScope d = byDate();
        assertOtherMethodsIgnoreChequeBank(d::getPaymentMethodData, d::createPayment);
        BookingControllerViewScopeMonth m = byMonth();
        assertOtherMethodsIgnoreChequeBank(m::getPaymentMethodData, m::createPayment);
    }
}
