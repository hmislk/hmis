package com.divudi.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

public class PharmacyCalculationRemainingQtyTest {

    @Test
    public void remainingIsRequestedLessNetIssued() {
        assertEquals(4.0, PharmacyCalculation.computeRequestItemRemainingQty(10, 6), 0.0001);
    }

    @Test
    public void cancelledIssueGivesFullRequestedBack() {
        assertEquals(10.0, PharmacyCalculation.computeRequestItemRemainingQty(10, 0), 0.0001);
    }

    @Test
    public void overIssueNeverGoesNegative() {
        assertEquals(0.0, PharmacyCalculation.computeRequestItemRemainingQty(5, 8), 0.0001);
    }
}
