package com.divudi.bean.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Locale;
import javax.faces.application.FacesMessage;
import javax.faces.context.FacesContext;
import javax.faces.convert.ConverterException;
import org.junit.jupiter.api.Test;
import org.primefaces.component.datepicker.DatePicker;

class DateOfBirthConverterTest {

    private static final String PATTERN = "dd/MMM/yyyy - hh:mm:ss a";

    private static class StubPicker extends DatePicker {

        Object current;
        String message;

        @Override
        public String calculatePattern() {
            return PATTERN;
        }

        @Override
        public Locale calculateLocale(FacesContext context) {
            return Locale.ENGLISH;
        }

        @Override
        public Object getTimeZone() {
            return null;
        }

        @Override
        public Object getValue() {
            return current;
        }

        @Override
        public String getConverterMessage() {
            return message;
        }
    }

    private final DateOfBirthConverter converter = new DateOfBirthConverter();
    private final StubPicker component = new StubPicker();
    private final FacesContext context = null;

    private static Date date(int year, int month, int day, int hour, int minute, int second) {
        return new GregorianCalendar(year, month, day, hour, minute, second).getTime();
    }

    private Object parse(String text) {
        return converter.getAsObject(context, component, text);
    }

    private void assertRefused(String text) {
        ConverterException e = assertThrows(ConverterException.class, () -> parse(text), text);
        assertEquals(FacesMessage.SEVERITY_ERROR, e.getFacesMessage().getSeverity());
        assertEquals("Date of birth: please type it like 15/May/2000", e.getFacesMessage().getSummary());
    }

    @Test
    void acceptsFullText() {
        assertEquals(date(2000, Calendar.MAY, 15, 14, 5, 9), parse("15/May/2000 - 02:05:09 PM"));
        assertEquals(date(2000, Calendar.MAY, 15, 0, 0, 0), parse("15/May/2000 - 12:00:00 AM"));
    }

    @Test
    void acceptsDateAloneAndSmallLetters() {
        Date midnight = date(2000, Calendar.MAY, 15, 0, 0, 0);
        assertEquals(midnight, parse("15/May/2000"));
        assertEquals(midnight, parse("15/may/2000"));
        assertEquals(midnight, parse("15/May/2000 - 12:00:00 am"));
    }

    @Test
    void refusesHalfTrailingAndImpossibleText() {
        assertRefused("15/Ma");
        assertRefused("15/May/2000 xyz");
        assertRefused("15/May/2000 - 12:00:00 AM xyz");
        assertRefused("31/Feb/2000");
        assertRefused("31/Feb/2000 - 12:00:00 AM");
    }

    @Test
    void refusesYearNotFourDigits() {
        assertRefused("15/May/85");
        assertRefused("15/May/85 - 12:00:00 AM");
        assertRefused("15/May/0085");
        assertRefused("15/May/01985");
    }

    @Test
    void blankGivesNull() {
        assertNull(parse(null));
        assertNull(parse(""));
        assertNull(parse("   "));
    }

    @Test
    void usesConverterMessageOfComponent() {
        component.message = "Check the date";
        ConverterException e = assertThrows(ConverterException.class, () -> parse("15/Ma"));
        assertEquals("Check the date", e.getFacesMessage().getSummary());
    }

    @Test
    void dateAloneOnSameDayKeepsCurrentTime() {
        Date current = date(2000, Calendar.MAY, 15, 10, 30, 15);
        component.current = current;
        assertSame(current, parse("15/May/2000"));
    }

    @Test
    void dateAloneOnAnotherDayGivesMidnight() {
        component.current = date(2000, Calendar.MAY, 15, 10, 30, 15);
        assertEquals(date(2000, Calendar.MAY, 16, 0, 0, 0), parse("16/May/2000"));
    }

    @Test
    void dateAloneWithNoOrOtherCurrentValueGivesMidnight() {
        Date midnight = date(2000, Calendar.MAY, 15, 0, 0, 0);
        component.current = null;
        assertEquals(midnight, parse("15/May/2000"));
        component.current = "15/May/2000";
        assertEquals(midnight, parse("15/May/2000"));
    }

    @Test
    void futureDateIsAccepted() {
        assertEquals(date(2999, Calendar.MAY, 15, 0, 0, 0), parse("15/May/2999"));
    }

    @Test
    void getAsStringIsThePatternText() {
        Date[] values = {
            date(2000, Calendar.MAY, 15, 10, 30, 15),
            date(2000, Calendar.MAY, 15, 22, 30, 15),
            date(2000, Calendar.MAY, 15, 0, 0, 0)
        };
        for (Date value : values) {
            assertEquals(new SimpleDateFormat(PATTERN, Locale.ENGLISH).format(value),
                    converter.getAsString(context, component, value));
        }
        assertEquals("15/May/2000 - 10:30:15 AM", converter.getAsString(context, component, values[0]));
        assertEquals("15/May/2000 - 10:30:15 PM", converter.getAsString(context, component, values[1]));
        assertEquals("15/May/2000 - 12:00:00 AM", converter.getAsString(context, component, values[2]));
        assertEquals("", converter.getAsString(context, component, null));
    }

    @Test
    void roundTripKeepsDateAndTime() {
        Date value = date(1985, Calendar.DECEMBER, 31, 23, 59, 59);
        assertEquals(value, parse(converter.getAsString(context, component, value)));
    }

    @Test
    void unchangedTextReturnsCurrentValue() {
        Date current = date(85, Calendar.MAY, 15, 10, 30, 15);
        component.current = current;
        assertSame(current, parse(converter.getAsString(context, component, current)));
    }

    @Test
    void sameTextWithAnotherCurrentValueIsRefused() {
        String text = converter.getAsString(context, component, date(85, Calendar.MAY, 15, 10, 30, 15));
        component.current = date(2000, Calendar.MAY, 15, 10, 30, 15);
        assertRefused(text);
    }

    @Test
    void unchangedTextKeepsMilliseconds() {
        Date current = new Date(date(2000, Calendar.MAY, 15, 10, 30, 15).getTime() + 123);
        component.current = current;
        assertSame(current, parse(converter.getAsString(context, component, current)));
    }
}
