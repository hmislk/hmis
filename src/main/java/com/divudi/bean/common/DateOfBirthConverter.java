package com.divudi.bean.common;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.faces.application.FacesMessage;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.faces.convert.Converter;
import javax.faces.convert.ConverterException;
import javax.faces.convert.FacesConverter;
import org.primefaces.component.api.UICalendar;
import org.primefaces.util.CalendarUtils;

/**
 * Converter for date of birth pickers. Accepts the full pattern of the
 * component or the date part of that pattern alone, with a four digit year.
 */
@FacesConverter("dateOfBirthConverter")
public class DateOfBirthConverter implements Converter {

    private static final String MESSAGE = "Date of birth: please type it like 15/May/2000";
    private static final Pattern FIRST_TIME_LETTER = Pattern.compile("[HhKkmsa]");

    @Override
    public Object getAsObject(FacesContext context, UIComponent component, String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        String text = value.trim();
        UICalendar calendar = (UICalendar) component;
        // An unchanged text keeps the current value
        Object current = calendar.getValue();
        if (current instanceof Date && text.equals(getAsString(context, component, current))) {
            return current;
        }
        String pattern = calendar.calculatePattern();
        Locale locale = calendar.calculateLocale(context);
        TimeZone zone = TimeZone.getTimeZone(CalendarUtils.calculateZoneId(calendar.getTimeZone()));

        Date date = parse(text, pattern, locale, zone);
        if (date != null) {
            return date;
        }

        String datePattern = datePartOf(pattern);
        if (datePattern != null) {
            date = parse(text, datePattern, locale, zone);
            if (date != null) {
                if (current instanceof Date && isSameDay((Date) current, date, zone)) {
                    return current;
                }
                return date;
            }
        }

        throw new ConverterException(errorMessage(calendar));
    }

    @Override
    public String getAsString(FacesContext context, UIComponent component, Object value) {
        if (value == null) {
            return "";
        }
        UICalendar calendar = (UICalendar) component;
        SimpleDateFormat format = new SimpleDateFormat(calendar.calculatePattern(), calendar.calculateLocale(context));
        format.setTimeZone(CalendarUtils.calculateTimeZone(calendar.getTimeZone()));
        return format.format((Date) value);
    }

    /**
     * Returns null unless the whole text is a valid date in the pattern with a
     * four digit year.
     */
    private Date parse(String text, String pattern, Locale locale, TimeZone zone) {
        SimpleDateFormat format = new SimpleDateFormat(pattern, locale);
        format.setLenient(false);
        format.setTimeZone(zone);
        ParsePosition position = new ParsePosition(0);
        Date date = format.parse(text, position);
        if (date == null || position.getIndex() != text.length()) {
            return null;
        }
        Calendar parsed = new GregorianCalendar(zone);
        parsed.setTime(date);
        int year = parsed.get(Calendar.YEAR);
        if (year < 1000 || year > 9999) {
            return null;
        }
        Matcher typedYear = Pattern.compile("(?<!\\d)" + year + "(?!\\d)").matcher(text);
        return typedYear.find() ? date : null;
    }

    private String datePartOf(String pattern) {
        Matcher time = FIRST_TIME_LETTER.matcher(pattern);
        if (!time.find()) {
            return null;
        }
        String datePart = pattern.substring(0, time.start()).replaceAll("[^yMdE]+$", "");
        return datePart.isEmpty() ? null : datePart;
    }

    private boolean isSameDay(Date first, Date second, TimeZone zone) {
        Calendar a = new GregorianCalendar(zone);
        a.setTime(first);
        Calendar b = new GregorianCalendar(zone);
        b.setTime(second);
        return a.get(Calendar.ERA) == b.get(Calendar.ERA)
                && a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    private FacesMessage errorMessage(UICalendar calendar) {
        String message = calendar.getConverterMessage();
        if (message == null || message.isEmpty()) {
            message = MESSAGE;
        }
        return new FacesMessage(FacesMessage.SEVERITY_ERROR, message, message);
    }
}
