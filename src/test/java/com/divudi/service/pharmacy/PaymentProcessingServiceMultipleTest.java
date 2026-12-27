package com.divudi.service.pharmacy;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.PaymentFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import javax.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Staff Welfare parts of a Multiple Payment Methods payment save the typed
 * amount only.
 */
public class PaymentProcessingServiceMultipleTest {

    private static class DummyPaymentFacade extends PaymentFacade {

        List<Payment> created = new ArrayList<>();

        @Override
        protected EntityManager getEntityManager() {
            return null;
        }

        @Override
        public void create(Payment entity) {
            created.add(entity);
        }
    }

    private PaymentProcessingService service;
    private Bill bill;

    @BeforeEach
    void setUp() throws Exception {
        service = new PaymentProcessingService();
        Field f = PaymentProcessingService.class.getDeclaredField("paymentFacade");
        f.setAccessible(true);
        f.set(service, new DummyPaymentFacade());
        bill = new Bill();
        bill.setNetTotal(1000.0);
    }

    @Test
    void staffWelfarePartSavesTypedAmount() {
        Staff staff = new Staff();
        PaymentMethodData data = new PaymentMethodData();
        ComponentDetail cash = new ComponentDetail();
        cash.setPaymentMethod(PaymentMethod.Cash);
        cash.getPaymentMethodData().getCash().setTotalValue(600.0);
        ComponentDetail welfare = new ComponentDetail();
        welfare.setPaymentMethod(PaymentMethod.Staff_Welfare);
        welfare.getPaymentMethodData().getStaffWelfare().setTotalValue(400.0);
        welfare.getPaymentMethodData().getStaffWelfare().setToStaff(staff);
        data.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().add(cash);
        data.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().add(welfare);

        List<Payment> ps = service.createPaymentsForBill(bill, PaymentMethod.MultiplePaymentMethods, data,
                new Institution(), new Department(), new WebUser());

        assertEquals(2, ps.size());
        assertEquals(600.0, ps.get(0).getPaidValue(), 0.001);
        assertEquals(PaymentMethod.Staff_Welfare, ps.get(1).getPaymentMethod());
        assertEquals(400.0, ps.get(1).getPaidValue(), 0.001);
        assertSame(staff, ps.get(1).getToStaff());
        assertEquals(1000.0, ps.get(0).getPaidValue() + ps.get(1).getPaidValue(), 0.001);
    }

    @Test
    void singleStaffWelfarePaysBillTotal() {
        PaymentMethodData data = new PaymentMethodData();
        List<Payment> ps = service.createPaymentsForBill(bill, PaymentMethod.Staff_Welfare, data,
                new Institution(), new Department(), new WebUser());
        assertEquals(1, ps.size());
        assertEquals(1000.0, ps.get(0).getPaidValue(), 0.001);
    }
}
