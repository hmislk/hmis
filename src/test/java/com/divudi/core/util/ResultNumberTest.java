package com.divudi.core.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ResultNumberTest {

    @Test
    public void plainNumbersAreParsed() {
        assertEquals(136.0, ResultNumber.parseOrNull("136.0"));
        assertEquals(4.1, ResultNumber.parseOrNull("4.10"));
        assertEquals(0.0, ResultNumber.parseOrNull("0"));
        assertEquals(-2.5, ResultNumber.parseOrNull("-2.5"));
        assertEquals(5.0, ResultNumber.parseOrNull("+5"));
        assertEquals(0.5, ResultNumber.parseOrNull(".5"));
        assertEquals(5.0, ResultNumber.parseOrNull("5."));
        assertEquals(1.2e5, ResultNumber.parseOrNull("1.2E5"));
        assertEquals(1.2e-3, ResultNumber.parseOrNull("1.2e-3"));
    }

    @Test
    public void surroundingSpacesAreIgnored() {
        assertEquals(7.5, ResultNumber.parseOrNull("  7.5 "));
    }

    @Test
    public void textGivesNull() {
        assertNull(ResultNumber.parseOrNull("Positive"));
        assertNull(ResultNumber.parseOrNull("<5"));
        assertNull(ResultNumber.parseOrNull(">100"));
        assertNull(ResultNumber.parseOrNull("5,2"));
        assertNull(ResultNumber.parseOrNull("12 mg"));
        assertNull(ResultNumber.parseOrNull("---"));
    }

    @Test
    public void emptyAndNullGiveNull() {
        assertNull(ResultNumber.parseOrNull(null));
        assertNull(ResultNumber.parseOrNull(""));
        assertNull(ResultNumber.parseOrNull("   "));
    }

    @Test
    public void javaOnlyNumberFormsGiveNull() {
        assertNull(ResultNumber.parseOrNull("NaN"));
        assertNull(ResultNumber.parseOrNull("Infinity"));
        assertNull(ResultNumber.parseOrNull("-Infinity"));
        assertNull(ResultNumber.parseOrNull("1d"));
        assertNull(ResultNumber.parseOrNull("1.5f"));
        assertNull(ResultNumber.parseOrNull("0x1p3"));
    }

    @Test
    public void numberTooLargeForDoubleGivesNull() {
        assertNull(ResultNumber.parseOrNull("1e999"));
    }
}
