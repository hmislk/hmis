package com.divudi.core.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class UnsavedResultLogTest {

    @Test
    public void lineBreaksAndControlCharactersBecomeSpaces() {
        assertEquals("a b c d e", UnsavedResultLog.clean("a\nb\rc\u0000d\u2028e", 50));
        assertFalse(UnsavedResultLog.line("x\r\ny", "1\n2", "T\tC", "v\u001b[31m").matches("(?s).*[\r\n\t\u001b].*"));
    }

    @Test
    public void longTextIsCut() {
        String cut = UnsavedResultLog.clean("abcdefghij", 4);
        assertEquals("abcd...", cut);
        assertEquals("abcd", UnsavedResultLog.clean("abcd", 4));
        assertEquals("", UnsavedResultLog.clean(null, 4));
    }

    @Test
    public void imageValueIsNotWrittenOnlyItsLength() {
        String image = "^Image^BMP^Base64^AAAA";
        String line = UnsavedResultLog.line("a", "1", "IMG", image);
        assertTrue(line.contains("value=image, length " + image.length()));
        assertFalse(line.contains("AAAA"));
    }

    @Test
    public void lineHasSourceSampleTestAndValue() {
        assertEquals("Result not saved: source=BA400, sample=12, test=GLU, value=98.4",
                UnsavedResultLog.line("BA400", "12", "GLU", "98.4"));
    }

    @Test
    public void veryLongValueIsCut() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 500; i++) {
            b.append('x');
        }
        assertTrue(UnsavedResultLog.line("a", "1", "T", b.toString()).length() < 250);
    }
}
