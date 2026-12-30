package com.divudi.bean.common;

import com.divudi.core.data.BillType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.PaymentFacade;
import java.lang.reflect.Field;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Regression test for #27519: petty cash payment records must store a negative
 * value for money out (payment) and a positive value for money in (cancellation
 * or return).
 */
public class PettyCashBillPaymentSignTest {

    private static PettyCashBillController createController() throws Exception {
        PettyCashBillController c = new PettyCashBillController();
        SessionController sc = new SessionController() {
            @Override
            public Institution getInstitution() {
                return new Institution();
            }

            @Override
            public Department getDepartment() {
                return new Department();
            }

            @Override
            public WebUser getLoggedUser() {
                return new WebUser();
            }
        };
        Field fSc = PettyCashBillController.class.getDeclaredField("sessionController");
        fSc.setAccessible(true);
        fSc.set(c, sc);

        PaymentFacade pf = new PaymentFacade() {
            @Override
            public void create(Payment entity) {
            }
        };
        Field fPf = PettyCashBillController.class.getDeclaredField("paymentFacade");
        fPf.setAccessible(true);
        fPf.set(c, pf);
        return c;
    }

    @Test
    public void pettyCashPaymentIsNegativeAndCancellationAndReturnArePositive() throws Exception {
        PettyCashBillController c = createController();

        Bill pettyCashBill = new BilledBill();
        pettyCashBill.setBillType(BillType.PettyCash);
        pettyCashBill.setNetTotal(500.0);
        List<Payment> payments = c.createPaymentForPettyCashBill(pettyCashBill, PaymentMethod.Cash);
        assertEquals(1, payments.size());
        assertEquals(-500.0, payments.get(0).getPaidValue(), 0.001);

        Bill cancelBill = new CancelledBill();
        cancelBill.setBillType(BillType.PettyCash);
        cancelBill.setNetTotal(-500.0);
        Payment cancelPayment = c.createPaymentForPettyCashBillCancellation(cancelBill, PaymentMethod.Cash);
        assertEquals(500.0, cancelPayment.getPaidValue(), 0.001);

        Bill returnBill = new RefundBill();
        returnBill.setBillType(BillType.PettyCash);
        returnBill.setNetTotal(-200.0);
        Payment returnPayment = c.createPaymentForPettyCashBillReturn(returnBill, PaymentMethod.Cash);
        assertEquals(200.0, returnPayment.getPaidValue(), 0.001);
    }
}
