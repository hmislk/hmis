package com.divudi.core.util;

import java.util.regex.Pattern;

/**
 * Reads the numeric value of an analyzer result. A result that is not a plain
 * decimal number (text, a "&lt;5" limit, NaN, Infinity, "1d", a hex float, or a
 * number too large for a double) has no numeric value: the answer is null,
 * never 0.
 */
public final class ResultNumber {

    private static final Pattern PLAIN_DECIMAL
            = Pattern.compile("[+-]?(\\d+(\\.\\d*)?|\\.\\d+)([eE][+-]?\\d+)?");

    private ResultNumber() {
    }

    public static Double parseOrNull(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        if (!PLAIN_DECIMAL.matcher(t).matches()) {
            return null;
        }
        double d;
        try {
            d = Double.parseDouble(t);
        } catch (NumberFormatException e) {
            return null;
        }
        if (Double.isNaN(d) || Double.isInfinite(d)) {
            return null;
        }
        return d;
    }
}
