package com.divudi.core.util;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Writes one line to the server log for each analyzer result that could not
 * be saved. The line has the analyzer or address, the sample number, the test
 * code and the value, and nothing else (no patient name, no login data). The
 * texts come from outside, so control characters are removed and each text is
 * cut. The value of an image is not written; its length is.
 */
public final class UnsavedResultLog {

    public static final String LOGGER_NAME = "com.divudi.unsavedResult";
    static final int MAX_SOURCE = 60;
    static final int MAX_SAMPLE = 40;
    static final int MAX_TEST = 60;
    static final int MAX_VALUE = 100;

    private static final Logger LOGGER = Logger.getLogger(LOGGER_NAME);

    private UnsavedResultLog() {
    }

    /**
     * Replaces line breaks and other control characters with a space and cuts
     * the text to the maximum length (three dots at the end of a cut text).
     */
    public static String clean(String text, int max) {
        if (text == null) {
            return "";
        }
        StringBuilder b = new StringBuilder(Math.min(text.length(), max + 3));
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (b.length() >= max) {
                b.append("...");
                return b.toString();
            }
            boolean control = Character.isISOControl(c) || c == '\u2028' || c == '\u2029';
            b.append(control ? ' ' : c);
        }
        return b.toString();
    }

    static String valueText(String value) {
        if (value != null && value.startsWith("^Image^")) {
            return "image, length " + value.length();
        }
        return clean(value, MAX_VALUE);
    }

    public static String line(String source, String sample, String test, String value) {
        return "Result not saved: source=" + clean(source, MAX_SOURCE)
                + ", sample=" + clean(sample, MAX_SAMPLE)
                + ", test=" + clean(test, MAX_TEST)
                + ", value=" + valueText(value);
    }

    public static void log(String source, String sample, String test, String value) {
        LOGGER.log(Level.WARNING, line(source, sample, test, value));
    }
}
