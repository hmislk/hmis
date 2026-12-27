package com.divudi.bean.inward;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import org.junit.jupiter.api.Test;

/**
 * The Incoming row sends the admission id as a request parameter (#26799).
 */
public class NursingWorkBenchControllerParseIdTest {

    @Test
    void readsAValidId() {
        assertEquals(Long.valueOf(42L), NursingWorkBenchController.parseId(" 42 "));
    }

    @Test
    void refusesAMissingOrBadId() {
        assertNull(NursingWorkBenchController.parseId(null));
        assertNull(NursingWorkBenchController.parseId(""));
        assertNull(NursingWorkBenchController.parseId("abc"));
    }
}
