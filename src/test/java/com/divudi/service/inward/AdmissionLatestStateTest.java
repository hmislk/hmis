package com.divudi.service.inward;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.PatientEncounter;
import java.util.Date;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

public class AdmissionLatestStateTest {

    @Test
    void copyBillingStateTakesFreshValues() {
        PatientEncounter fresh = new PatientEncounter();
        Bill bill = new Bill();
        Date d = new Date(1000);
        fresh.setPaymentFinalized(true);
        fresh.setFinalBill(bill);
        fresh.setDischarged(true);
        fresh.setDateOfDischarge(d);
        fresh.setTimeOfDischarge(d);
        PatientEncounter stale = new PatientEncounter();
        stale.setDischarged(false);
        AdmissionLatestState.copyBillingState(fresh, stale);
        assertTrue(stale.isPaymentFinalized());
        assertSame(bill, stale.getFinalBill());
        assertTrue(stale.isDischarged());
        assertEquals(d, stale.getDateOfDischarge());
        assertEquals(d, stale.getTimeOfDischarge());
    }

    @Test
    void copyBillingStateClearsCancelledState() {
        PatientEncounter fresh = new PatientEncounter();
        PatientEncounter stale = new PatientEncounter();
        stale.setPaymentFinalized(true);
        stale.setFinalBill(new Bill());
        stale.setDischarged(true);
        AdmissionLatestState.copyBillingState(fresh, stale);
        assertFalse(stale.isPaymentFinalized());
        assertEquals(null, stale.getFinalBill());
        assertFalse(Boolean.TRUE.equals(stale.isDischarged()));
    }

    @Test
    void cancelMessages() {
        assertEquals("This admission cannot be cancelled. The final bill was saved.",
                AdmissionLatestState.cancelRefusedFinalBill(" ", null));
        assertTrue(AdmissionLatestState.cancelRefusedFinalBill("alice", new Date(0))
                .startsWith("This admission cannot be cancelled. The final bill was saved by alice at "));
        assertEquals("This admission cannot be cancelled. The patient was discharged.",
                AdmissionLatestState.cancelRefusedDischarged(null));
        assertTrue(AdmissionLatestState.cancelRefusedDischarged(new Date(0)).contains(" at "));
    }
}
