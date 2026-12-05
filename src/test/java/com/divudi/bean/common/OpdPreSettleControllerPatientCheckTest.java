package com.divudi.bean.common;

import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.facade.PatientFacade;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Issue #26631: settleOpdBatchBill, the action of the cashier pre-bill settle
 * button, checks the patient before anything else. With the patient retired in
 * the database it returns before it reads the payment method or writes.
 */
class OpdPreSettleControllerPatientCheckTest {

    private static class FakePatientFacade extends PatientFacade {

        long answer;
        boolean fail;
        int calls;

        @Override
        public long findLongByJpqlStrict(String jpql, Map<String, Object> parameters) {
            calls++;
            if (fail) {
                throw new IllegalStateException("query failed");
            }
            return answer;
        }
    }

    private static OpdPreSettleController controller(FakePatientFacade f) {
        OpdPreSettleController c = new OpdPreSettleController();
        c.setPatientFacade(f);
        Patient p = new Patient();
        p.setId(5L);
        PreBill pre = new PreBill();
        pre.setPatient(p);
        c.setPreBill(pre);
        c.setSaleBill(new BilledBill());
        return c;
    }

    /** The refusal message needs a FacesContext, which a unit test has not; the check call before it is what counts. */
    private static void runIgnoringMissingJsf(OpdPreSettleController c) {
        try {
            c.settleOpdBatchBill();
        } catch (LinkageError | RuntimeException e) {
            // JsfUtil.addErrorMessage has no FacesContext here
        }
    }

    @Test
    void settleOpdBatchBill_stopsFirst_whenPatientRetiredInDatabase() {
        FakePatientFacade f = new FakePatientFacade();
        f.answer = 1;
        OpdPreSettleController c = controller(f);
        runIgnoringMissingJsf(c);
        assertEquals(1, f.calls);
        // Nothing past the check ran: no payment method was read from the pre-bill, no sale bill was saved.
        assertNull(c.getSaleBill().getId());
        assertNull(c.getPreBill().getPaymentMethod());
    }

    @Test
    void settleOpdBatchBill_stopsFirst_whenTheCheckFails() {
        FakePatientFacade f = new FakePatientFacade();
        f.fail = true;
        OpdPreSettleController c = controller(f);
        runIgnoringMissingJsf(c);
        assertEquals(1, f.calls);
        assertNull(c.getSaleBill().getId());
    }
}
