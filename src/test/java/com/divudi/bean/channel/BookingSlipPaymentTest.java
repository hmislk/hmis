package com.divudi.bean.channel;

import com.divudi.bean.common.SessionController;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.facade.PaymentFacade;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Add Booking page: a single Slip payment keeps its bank and slip date (#27586).
 */
class BookingSlipPaymentTest {

    private final List<Payment> created = new ArrayList<>();

    private BookingController controller() {
        BookingController c = new BookingController();
        c.setSessionController(new SessionController());
        c.paymentFacade = new PaymentFacade() {
            @Override
            public void create(Payment p) {
                created.add(p);
            }
        };
        return c;
    }

    private static Bill bill() {
        Bill b = new BilledBill();
        b.setNetTotal(1500);
        return b;
    }

    @Test
    void slipPaymentKeepsBankAndDate() {
        BookingController c = controller();
        Institution bank = new Institution();
        Date slipDate = new Date(0);
        c.getPaymentMethodData().getSlip().setInstitution(bank);
        c.getPaymentMethodData().getSlip().setDate(slipDate);

        c.createPayment(bill(), PaymentMethod.Slip);

        assertEquals(1, created.size());
        assertSame(bank, created.get(0).getBank());
        assertSame(slipDate, created.get(0).getRealizedAt());
        assertEquals(1500, created.get(0).getPaidValue(), 0.001);
    }

    @Test
    void otherMethodsDoNotTakeSlipDetails() {
        BookingController c = controller();
        c.getPaymentMethodData().getSlip().setInstitution(new Institution());
        c.getPaymentMethodData().getSlip().setDate(new Date(0));

        for (PaymentMethod pm : new PaymentMethod[]{PaymentMethod.Cash, PaymentMethod.ewallet,
            PaymentMethod.Agent, PaymentMethod.Credit, PaymentMethod.PatientDeposit,
            PaymentMethod.OnlineSettlement}) {
            created.clear();
            c.createPayment(bill(), pm);
            assertNull(created.get(0).getBank(), pm.name());
            assertNull(created.get(0).getRealizedAt(), pm.name());
        }
    }
}
