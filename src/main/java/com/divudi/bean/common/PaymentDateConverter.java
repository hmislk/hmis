package com.divudi.bean.common;

import java.text.ParseException;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;
import javax.faces.application.FacesMessage;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.faces.convert.Converter;
import javax.faces.convert.ConverterException;
import javax.faces.convert.FacesConverter;
import org.primefaces.component.api.UICalendar;
import org.primefaces.util.CalendarUtils;
import org.primefaces.util.ComponentUtils;
import org.primefaces.util.MessageFactory;

/**
 * Converter for cheque, slip and other payment date boxes
 * (p:calendar and p:datePicker bound to a java.util.Date).
 * <p>
 * It parses as PrimeFaces does (same pattern, locale, time zone, not lenient),
 * with these differences: a year outside 1900 to 2100 is refused, and so is a
 * year of two digits or below 100 with text after it. When the box's pattern has
 * a long year ("yyyy"), a year typed with exactly two digits always means 20yy.
 * A pattern with "yy" shows only two digits of a saved year, so there the century
 * is the one PrimeFaces picks, and a saved 1999 date stays 1999.
 */
@FacesConverter("paymentDateConverter")
public class PaymentDateConverter implements Converter {

    static final int MIN_YEAR = 1900;
    static final int MAX_YEAR = 2100;
    static final String YEAR_MESSAGE = "Date: type the year with four digits, for example 31 December 2026.";

    /**
     * Letters that are written as digits. A year next to one of them has no
     * separator, so the number of "y" letters decides how many digits it takes.
     */
    private static final String NUMERIC_LETTERS = "dHhKkmsSDFwWu";

    @Override
    public Object getAsObject(FacesContext context, UIComponent component, String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        UICalendar calendar = (UICalendar) component;
        String text = value.trim();
        String pattern = calendar.calculatePattern();
        Locale locale = calendar.calculateLocale(context);
        TimeZone timeZone = TimeZone.getTimeZone(CalendarUtils.calculateZoneId(calendar.getTimeZone()));

        Date date;
        try {
            date = parse(text, pattern, locale, timeZone);
        } catch (ParseException e) {
            throw notADate(context, calendar, text, format(new Date(), pattern, locale, timeZone));
        }

        if (!isYearAllowed(date, locale, timeZone) || isTextAfterShortYear(text, pattern, locale, timeZone)) {
            throw new ConverterException(new FacesMessage(FacesMessage.SEVERITY_ERROR, YEAR_MESSAGE, YEAR_MESSAGE));
        }
        return date;
    }

    @Override
    public String getAsString(FacesContext context, UIComponent component, Object value) {
        if (value == null) {
            return "";
        }
        // PrimeFaces' own formatting, without calling this converter again.
        return CalendarUtils.getValueAsString(context, (UICalendar) component, value, true);
    }

    static Date parse(String text, String pattern, Locale locale, TimeZone timeZone) throws ParseException {
        boolean longYear = hasLongYear(pattern);
        SimpleDateFormat format = new SimpleDateFormat(longYear ? withShortYear(pattern) : pattern, locale);
        format.setLenient(false);
        format.setTimeZone(timeZone);
        if (longYear) {
            // Two digits always mean 20yy, not the default window around today.
            format.set2DigitYearStart(startOfYear(2000, locale, timeZone));
        }
        return format.parse(text);
    }

    private static Date startOfYear(int year, Locale locale, TimeZone timeZone) {
        Calendar calendar = new GregorianCalendar(timeZone, locale);
        calendar.clear();
        calendar.set(year, Calendar.JANUARY, 1);
        return calendar.getTime();
    }

    /**
     * True when the pattern shows the whole year: three or more "y" letters
     * outside quoted text.
     */
    static boolean hasLongYear(String pattern) {
        boolean quoted = false;
        int run = 0;
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '\'') {
                quoted = !quoted;
            }
            run = !quoted && c == 'y' ? run + 1 : 0;
            if (run > 2) {
                return true;
            }
        }
        return false;
    }

    /**
     * True when the component's own pattern reads a short year and leaves text
     * unread, as in "31 Dec 20 26". That year is only a part of what was typed,
     * so it must not get a century.
     */
    static boolean isTextAfterShortYear(String text, String pattern, Locale locale, TimeZone timeZone) {
        // Lenient, so that a year "00" is read too; the strict check is in parse().
        SimpleDateFormat format = new SimpleDateFormat(pattern, locale);
        format.setTimeZone(timeZone);
        // For "yy" patterns: put two digits in the years 1 to 100, so that they
        // stay apart from a year typed in full.
        format.set2DigitYearStart(startOfYear(1, locale, timeZone));
        ParsePosition position = new ParsePosition(0);
        Date date = format.parse(text, position);
        if (date == null || position.getIndex() >= text.length()) {
            return false;
        }
        Calendar calendar = new GregorianCalendar(timeZone, locale);
        calendar.setTime(date);
        return calendar.get(Calendar.ERA) == GregorianCalendar.BC || calendar.get(Calendar.YEAR) <= 100;
    }

    static boolean isYearAllowed(Date date, Locale locale, TimeZone timeZone) {
        Calendar calendar = new GregorianCalendar(timeZone, locale);
        calendar.setTime(date);
        int year = calendar.get(Calendar.YEAR);
        return calendar.get(Calendar.ERA) == GregorianCalendar.AD && year >= MIN_YEAR && year <= MAX_YEAR;
    }

    /**
     * Replaces a long year field ("yyyy") with "yy" for parsing only. With
     * "yy", SimpleDateFormat adds a century to a year of exactly two digits
     * and reads every other year as typed.
     */
    static String withShortYear(String pattern) {
        StringBuilder result = new StringBuilder();
        boolean quoted = false;
        int i = 0;
        while (i < pattern.length()) {
            char c = pattern.charAt(i);
            if (c == '\'') {
                quoted = !quoted;
            }
            if (quoted || c != 'y') {
                result.append(c);
                i++;
                continue;
            }
            int end = i;
            while (end < pattern.length() && pattern.charAt(end) == 'y') {
                end++;
            }
            boolean abutting = isNumericField(pattern, i - 1) || isNumericField(pattern, end);
            result.append(abutting ? pattern.substring(i, end) : "yy");
            i = end;
        }
        return result.toString();
    }

    private static boolean isNumericField(String pattern, int index) {
        if (index < 0 || index >= pattern.length()) {
            return false;
        }
        char c = pattern.charAt(index);
        if (c == 'M') {
            // "M" and "MM" are numbers, "MMM" and "MMMM" are names.
            int start = index;
            while (start > 0 && pattern.charAt(start - 1) == 'M') {
                start--;
            }
            int end = index;
            while (end < pattern.length() && pattern.charAt(end) == 'M') {
                end++;
            }
            return end - start < 3;
        }
        return NUMERIC_LETTERS.indexOf(c) >= 0;
    }

    private static String format(Date date, String pattern, Locale locale, TimeZone timeZone) {
        SimpleDateFormat format = new SimpleDateFormat(pattern, locale);
        format.setTimeZone(timeZone);
        return format.format(date);
    }

    /**
     * The same message PrimeFaces shows when no converter is set.
     */
    private static ConverterException notADate(FacesContext context, UICalendar calendar, String text, String example) {
        String id;
        if (calendar.isTimeOnly()) {
            id = "javax.faces.converter.DateTimeConverter.TIME";
        } else if (calendar.hasTime()) {
            id = "javax.faces.converter.DateTimeConverter.DATETIME";
        } else {
            id = "javax.faces.converter.DateTimeConverter.DATE";
        }
        Object[] params = {text, example, ComponentUtils.getLabel(context, calendar)};
        return new ConverterException(MessageFactory.getFacesMessage(id, FacesMessage.SEVERITY_ERROR, params));
    }
}
