package com.divudi.bean.common;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;
import javax.faces.context.FacesContext;
import javax.faces.convert.ConverterException;
import org.junit.jupiter.api.Test;
import org.primefaces.component.api.UICalendar;
import org.primefaces.component.calendar.CalendarRenderer;
import org.primefaces.component.datepicker.DatePicker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentDateConverterTest {

    private static final String LONG_DATE = "dd MMMM yyyy";
    private static final TimeZone ZONE = TimeZone.getDefault();

    private final PaymentDateConverter converter = new PaymentDateConverter();

    /** A p:calendar outside a JSF request: only the locale needs a context. */
    private static class TestCalendar extends org.primefaces.component.calendar.Calendar {

        @Override
        public Locale calculateLocale(FacesContext context) {
            return Locale.ENGLISH;
        }
    }

    private static class TestDatePicker extends DatePicker {

        @Override
        public Locale calculateLocale(FacesContext context) {
            return Locale.ENGLISH;
        }
    }

    /** The parsing that PrimeFaces does itself for a java.util.Date value. */
    private static class PrimeFacesParser extends CalendarRenderer {

        Date parse(UICalendar calendar, String text) {
            return convertToLegacyDateAPI(null, calendar, text);
        }
    }

    private static UICalendar calendar(String pattern) {
        UICalendar calendar = new TestCalendar();
        calendar.setPattern(pattern);
        return calendar;
    }

    private static UICalendar datePickerWithTime() {
        DatePicker datePicker = new TestDatePicker();
        datePicker.setPattern(LONG_DATE);
        datePicker.setShowTime(true);
        return datePicker;
    }

    private Object convert(UICalendar calendar, String text) {
        return converter.getAsObject(null, calendar, text);
    }

    private static Date date(int year, int month, int day) {
        return new GregorianCalendar(year, month - 1, day).getTime();
    }

    private void assertYearRefused(String pattern, String text) {
        ConverterException e = assertThrows(ConverterException.class, () -> convert(calendar(pattern), text));
        assertEquals(PaymentDateConverter.YEAR_MESSAGE, e.getFacesMessage().getSummary());
    }

    @Test
    void twoDigitYearGetsTheCentury() {
        assertEquals(date(2026, 12, 31), convert(calendar(LONG_DATE), "31 Dec 26"));
        assertEquals(date(2026, 12, 31), convert(calendar(LONG_DATE), "31 December 26"));
        assertEquals(date(2026, 12, 31), convert(calendar(LONG_DATE), "  31 December 26  "));
    }

    @Test
    void twoDigitsAlwaysMeanTwentyFirstCentury() {
        assertEquals(date(2050, 12, 31), convert(calendar(LONG_DATE), "31 Dec 50"));
        assertEquals(date(2000, 1, 1), convert(calendar(LONG_DATE), "1 Jan 00"));
        assertEquals(date(2099, 12, 31), convert(calendar(LONG_DATE), "31 Dec 99"));
        assertEquals(date(1950, 12, 31), convert(calendar(LONG_DATE), "31 Dec 1950"));
        assertEquals(date(1999, 12, 31), convert(calendar(LONG_DATE), "31 Dec 1999"));
    }

    @Test
    void twoDigitYearPatternKeepsTheCenturyThatPrimeFacesPicks() {
        PrimeFacesParser primeFaces = new PrimeFacesParser();
        UICalendar calendar = calendar("dd MMM yy");
        for (Date saved : new Date[]{date(1999, 12, 31), date(2026, 12, 31)}) {
            String shown = converter.getAsString(null, calendar, saved);
            assertEquals(saved, convert(calendar, shown), shown);
            assertEquals(primeFaces.parse(calendar, shown), convert(calendar, shown), shown);
        }
        assertEquals(date(2050, 12, 31), convert(calendar(LONG_DATE), "31 Dec 50"));
    }

    @Test
    void textAfterATwoDigitYearIsRefusedForTwoDigitYearPatterns() {
        for (String text : new String[]{"31/12/20 26", "31/12/20-26", "31/12/26.", "31/12/00 x", "31/12/01 x",
            "31/12/99 x"}) {
            assertYearRefused("dd/MM/yy", text);
        }
        assertEquals(date(2026, 12, 31), convert(calendar("dd/MM/yy"), "31/12/2026 abc"));
        assertEquals(new PrimeFacesParser().parse(calendar("dd/MM/yy"), "31/12/2026 abc"),
                convert(calendar("dd/MM/yy"), "31/12/2026 abc"));
    }

    @Test
    void fourDigitYearIsAsPrimeFacesReadsIt() {
        PrimeFacesParser primeFaces = new PrimeFacesParser();
        for (String text : new String[]{"31 Dec 2026", "31 December 2026", "1 jan 2027", "31 December 2026 abc",
            "05 May 1999", "29 February 2028"}) {
            assertEquals(primeFaces.parse(calendar(LONG_DATE), text), convert(calendar(LONG_DATE), text), text);
        }
        assertEquals(date(2026, 12, 31), convert(calendar(LONG_DATE), "31 Dec 2026"));
    }

    @Test
    void emptyBoxIsNull() {
        assertNull(convert(calendar(LONG_DATE), null));
        assertNull(convert(calendar(LONG_DATE), ""));
        assertNull(convert(calendar(LONG_DATE), "   "));
    }

    @Test
    void yearOutsideTheRangeIsRefused() {
        assertYearRefused(LONG_DATE, "31 Dec 202");
        assertYearRefused(LONG_DATE, "31 Dec 0026");
        assertYearRefused(LONG_DATE, "31 Dec 6");
        assertYearRefused(LONG_DATE, "31 Dec 20266");
        assertYearRefused(LONG_DATE, "31 Dec 1899");
        assertYearRefused(LONG_DATE, "1 Jan 2101");
        assertEquals(date(1900, 1, 1), convert(calendar(LONG_DATE), "1 Jan 1900"));
        assertEquals(date(2100, 12, 31), convert(calendar(LONG_DATE), "31 Dec 2100"));
    }

    @Test
    void textAfterATwoDigitYearIsRefused() {
        for (String text : new String[]{"31 Dec 20 26", "31 Dec 20-26", "31 Dec 20.26", "31 Dec 20o6",
            "31 Dec 26.", "1 Jan 00 x"}) {
            assertYearRefused(LONG_DATE, text);
        }
        assertEquals(date(2026, 12, 31), convert(calendar(LONG_DATE), "31 Dec 26"));
        assertEquals(date(2026, 12, 31), convert(calendar(LONG_DATE), "31 December 2026 abc"));
    }

    @Test
    void textAfterTheTime() {
        UICalendar datePicker = datePickerWithTime();
        ConverterException e = assertThrows(ConverterException.class,
                () -> convert(datePicker, "31 December 26 14:30 x"));
        assertEquals(PaymentDateConverter.YEAR_MESSAGE, e.getFacesMessage().getSummary());
        assertEquals(new PrimeFacesParser().parse(datePicker, "31 December 2026 14:30 x"),
                convert(datePicker, "31 December 2026 14:30 x"));
    }

    @Test
    void textThatIsNotADateDoesNotParse() {
        for (String text : new String[]{"abc", "31", "31 Dec", "32 Dec 26", "29 February 26"}) {
            assertThrows(ParseException.class,
                    () -> PaymentDateConverter.parse(text, LONG_DATE, Locale.ENGLISH, ZONE), text);
        }
    }

    @Test
    void leapDayWithTwoDigitYear() {
        assertEquals(date(2028, 2, 29), convert(calendar(LONG_DATE), "29 Feb 28"));
    }

    @Test
    void numericPattern() {
        assertEquals(date(2026, 12, 31), convert(calendar("dd/MM/yyyy"), "31/12/26"));
        assertEquals(date(2026, 12, 31), convert(calendar("dd/MM/yyyy"), "31/12/2026"));
        assertEquals(date(2026, 12, 31), convert(calendar("dd/MM/yy"), "31/12/26"));
        assertEquals(date(2026, 12, 31), convert(calendar("yyyyMMdd"), "20261231"));
    }

    @Test
    void datePickerPatternWithTime() {
        UICalendar datePicker = datePickerWithTime();
        assertEquals("dd MMMM yyyy HH:mm", datePicker.calculatePattern());
        Date expected = new GregorianCalendar(2026, 11, 31, 14, 30).getTime();
        assertEquals(expected, convert(datePicker, "31 December 26 14:30"));
        assertEquals(expected, convert(datePicker, "31 December 2026 14:30"));
        assertEquals(new PrimeFacesParser().parse(datePicker, "31 December 2026 14:30"), expected);
        assertEquals("31 December 2026 14:30", converter.getAsString(null, datePicker, expected));
    }

    @Test
    void onlyTheYearFieldChangesForParsing() {
        assertEquals("dd MMMM yy", PaymentDateConverter.withShortYear(LONG_DATE));
        assertEquals("yy-MM-dd HH:mm", PaymentDateConverter.withShortYear("yyyy-MM-dd HH:mm"));
        assertEquals("dd 'yyyy' yy", PaymentDateConverter.withShortYear("dd 'yyyy' yyyy"));
        assertEquals("yyyyMMdd", PaymentDateConverter.withShortYear("yyyyMMdd"));
        assertTrue(PaymentDateConverter.hasLongYear(LONG_DATE));
        assertFalse(PaymentDateConverter.hasLongYear("dd MMM yy"));
        assertFalse(PaymentDateConverter.hasLongYear("dd 'yyyy' yy"));
    }

    @Test
    void asStringRoundTrip() {
        UICalendar calendar = calendar(LONG_DATE);
        String shown = converter.getAsString(null, calendar, date(2026, 12, 31));
        assertEquals("31 December 2026", shown);
        assertEquals(date(2026, 12, 31), convert(calendar, shown));
        assertEquals("", converter.getAsString(null, calendar, null));
    }

    @Test
    void savedYearTwentySixStillShows() {
        SimpleDateFormat primeFaces = new SimpleDateFormat(LONG_DATE, Locale.ENGLISH);
        Date saved = date(26, 12, 31);
        assertEquals(primeFaces.format(saved), converter.getAsString(null, calendar(LONG_DATE), saved));
        assertEquals("31 December 0026", converter.getAsString(null, calendar(LONG_DATE), saved));
    }
}
