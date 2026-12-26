package com.divudi.core.util;

import org.junit.jupiter.api.Test;

import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CommonFunctionsDateFormatTest {

    private static Date dateOf(int year, int monthZeroBased, int day, int hour, int minute, int second) {
        Calendar cal = Calendar.getInstance();
        cal.set(year, monthZeroBased, day, hour, minute, second);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTime();
    }

    @Test
    void yearEndDatesUseCalendarYearInsteadOfWeekYear() {
        Locale original = Locale.getDefault();
        try {
            Date dec27 = dateOf(2026, Calendar.DECEMBER, 27, 14, 30, 0);
            Date dec28 = dateOf(2026, Calendar.DECEMBER, 28, 14, 30, 0);
            Date dec31 = dateOf(2026, Calendar.DECEMBER, 31, 23, 59, 59);
            Date jan01 = dateOf(2027, Calendar.JANUARY, 1, 0, 0, 0);

            for (Locale locale : new Locale[]{
                    new Locale("en", "LK"),
                    Locale.US,
                    new Locale("en", "IN")
            }) {
                Locale.setDefault(locale);
                assertEquals("2026-12-27", CommonFunctions.formatDate(dec27, "yyyy-MM-dd"));
                assertEquals("2026-12-28", CommonFunctions.formatDate(dec28, "yyyy-MM-dd"));
                assertEquals("2026-12-31", CommonFunctions.formatDate(dec31, "yyyy-MM-dd"));
                assertEquals("2027-01-01", CommonFunctions.formatDate(jan01, "yyyy-MM-dd"));

                assertEquals("2026-12-28 14:30:00", CommonFunctions.getDateTimeFormat24(dec28));
                assertEquals("2026-12-31 23:59:59", CommonFunctions.getDateTimeFormat24(dec31));
                assertEquals("2026-12-28 02:30:00 pm", CommonFunctions.getDateTimeFormat(dec28).toLowerCase(Locale.ROOT));
            }
        } finally {
            Locale.setDefault(original);
        }
    }
}
