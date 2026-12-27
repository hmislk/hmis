package com.divudi.ejb;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Shared inward final bill number: format and seeding (Roseth item 7, tracker #25696).
 */
public class SharedInwardFinalBillNumberTest {

    @Test
    void seedIsHighestDepartmentCounter() {
        assertEquals(57L, BillNumberGenerator.seedForSharedInwardFinalCounter(Arrays.asList(12L, 57L, null, 40L)));
    }

    @Test
    void seedIsZeroWhenNoCounters() {
        assertEquals(0L, BillNumberGenerator.seedForSharedInwardFinalCounter(Collections.<Long>emptyList()));
        assertEquals(0L, BillNumberGenerator.seedForSharedInwardFinalCounter(null));
    }

    @Test
    void formatHasNoDepartmentCode() {
        assertEquals("INWFINAL/58", BillNumberGenerator.formatSharedInwardFinalBillNumber(58L, "/"));
        assertEquals("INWFINAL-58", BillNumberGenerator.formatSharedInwardFinalBillNumber(58L, "-"));
    }
}
