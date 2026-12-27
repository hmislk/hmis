package com.divudi.bean.pharmacy;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.service.pharmacy.PaymentProcessingService;
import java.lang.reflect.Field;
import java.util.List;
import javax.persistence.EntityManager;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A single method saves the bill net total. Multiple Payment Methods saves the
 * amount of each part.
 */
public class FastRetailSingleMethodAmountTest {

    @Test
    void setsFieldOfSelectedMethodOnly() {
        PaymentMethodData data = new PaymentMethodData();
        data.getCreditCard().setTotalValue(50.0);
        data.getCash().setTotalValue(20.0);

        PharmacyFastRetailSaleController.setSingleMethodAmount(PaymentMethod.Card, data, 140.0);

        assertEquals(140.0, data.getCreditCard().getTotalValue(), 0.001);
        assertEquals(20.0, data.getCash().getTotalValue(), 0.001);
    }

    @Test
    void leavesMultiplePartsUnchanged() {
        PaymentMethodData data = new PaymentMethodData();
        data.getCash().setTotalValue(20.0);
        data.getPatient_deposit().setTotalValue(30.0);

        PharmacyFastRetailSaleController.setSingleMethodAmount(PaymentMethod.MultiplePaymentMethods, data, 140.0);

        assertEquals(20.0, data.getCash().getTotalValue(), 0.001);
        assertEquals(30.0, data.getPatient_deposit().getTotalValue(), 0.001);
    }

    @Test
    void nullMethodOrDataDoesNothing() {
        assertDoesNotThrow(() -> PharmacyFastRetailSaleController.setSingleMethodAmount(null, new PaymentMethodData(), 140.0));
        assertDoesNotThrow(() -> PharmacyFastRetailSaleController.setSingleMethodAmount(PaymentMethod.Cash, null, 140.0));
    }

    private static class DummyPaymentFacade extends PaymentFacade {

        @Override
        protected EntityManager getEntityManager() {
            return null;
        }

        @Override
        public void create(Payment entity) {
        }
    }

    /** The steps of the controller: set the field, then create the payments. */
    private static List<Payment> pay(PaymentMethod method, PaymentMethodData data) throws Exception {
        PaymentProcessingService service = new PaymentProcessingService();
        Field f = PaymentProcessingService.class.getDeclaredField("paymentFacade");
        f.setAccessible(true);
        f.set(service, new DummyPaymentFacade());
        Bill bill = new Bill();
        bill.setNetTotal(140.0);
        PharmacyFastRetailSaleController.setSingleMethodAmount(method, data, bill.getNetTotal());
        return service.createPaymentsForBill(bill, method, data,
                new Institution(), new Department(), new WebUser());
    }

    private static PaymentMethodData dataWithFieldAmounts(double amount) {
        PaymentMethodData data = new PaymentMethodData();
        data.getCash().setTotalValue(amount);
        data.getCreditCard().setTotalValue(amount);
        data.getCheque().setTotalValue(amount);
        data.getSlip().setTotalValue(amount);
        data.getEwallet().setTotalValue(amount);
        data.getPatient_deposit().setTotalValue(amount);
        data.getCredit().setTotalValue(amount);
        data.getStaffCredit().setTotalValue(amount);
        data.getOnlineSettlement().setTotalValue(amount);
        data.getIou().setTotalValue(amount);
        return data;
    }

    private static void assertEveryMethodSavesNetTotal(double fieldAmount) throws Exception {
        for (PaymentMethod method : PaymentMethod.values()) {
            if (method == PaymentMethod.MultiplePaymentMethods) {
                continue;
            }
            List<Payment> payments = pay(method, dataWithFieldAmounts(fieldAmount));
            assertEquals(1, payments.size(), method.name());
            assertEquals(method, payments.get(0).getPaymentMethod());
            assertEquals(140.0, payments.get(0).getPaidValue(), 0.001, method.name());
        }
    }

    @Test
    void singleMethodSavesNetTotalWhenFieldIsZero() throws Exception {
        assertEveryMethodSavesNetTotal(0.0);
    }

    @Test
    void singleMethodSavesNetTotalWhenFieldIsLower() throws Exception {
        assertEveryMethodSavesNetTotal(50.0);
    }

    @Test
    void singleMethodSavesNetTotalWhenFieldIsHigher() throws Exception {
        assertEveryMethodSavesNetTotal(150.0);
    }

    @Test
    void singleCardKeepsItsReferenceDetails() throws Exception {
        PaymentMethodData data = new PaymentMethodData();
        Institution bank = new Institution();
        data.getCreditCard().setInstitution(bank);
        data.getCreditCard().setNo("1234");

        Payment payment = pay(PaymentMethod.Card, data).get(0);

        assertSame(bank, payment.getBank());
        assertEquals("1234", payment.getCreditCardRefNo());
        assertEquals(140.0, payment.getPaidValue(), 0.001);
    }

    @Test
    void multiplePartsKeepTheirOwnAmounts() throws Exception {
        PaymentMethodData data = new PaymentMethodData();
        ComponentDetail cash = new ComponentDetail();
        cash.setPaymentMethod(PaymentMethod.Cash);
        cash.getPaymentMethodData().getCash().setTotalValue(90.0);
        ComponentDetail card = new ComponentDetail();
        card.setPaymentMethod(PaymentMethod.Card);
        card.getPaymentMethodData().getCreditCard().setTotalValue(49.5);
        data.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().add(cash);
        data.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().add(card);

        List<Payment> payments = pay(PaymentMethod.MultiplePaymentMethods, data);

        assertEquals(2, payments.size());
        assertEquals(90.0, payments.get(0).getPaidValue(), 0.001);
        assertEquals(49.5, payments.get(1).getPaidValue(), 0.001);
    }
}
