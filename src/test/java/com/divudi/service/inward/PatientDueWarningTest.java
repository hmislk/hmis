package com.divudi.service.inward;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class PatientDueWarningTest {

    @Test
    void paymentBelowDueWarns() {
        assertEquals("The payment is less than the patient's due amount of Rs 5,000.00. The patient will still owe Rs 3,500.00.",
                PatientDueWarning.message(1500, 5000));
    }

    @Test
    void paymentEqualToDueGivesNoWarning() {
        assertNull(PatientDueWarning.message(5000, 5000));
    }

    @Test
    void paymentAboveDueGivesNoWarning() {
        assertNull(PatientDueWarning.message(6000, 5000));
    }

    @Test
    void shortfallBelowOneRupeeIsRounding() {
        assertNull(PatientDueWarning.message(4999.10, 5000));
        assertNull(PatientDueWarning.message(0, 0.90));
    }

    @Test
    void shortfallOfExactlyOneWarns() {
        assertNotNull(PatientDueWarning.message(0, 1.00));
    }
}
