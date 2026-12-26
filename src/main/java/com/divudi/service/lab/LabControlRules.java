package com.divudi.service.lab;

import com.divudi.core.data.lab.LabControlExpiryStatus;
import com.divudi.core.data.lab.LabControlTargetStatus;
import com.divudi.core.entity.lab.LabControlTarget;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Rules of control lots and targets that need no database.
 *
 * @author Dr M H B Ariyaratne, buddhika.ari@gmail.com
 */
public final class LabControlRules {

    private static final Pattern DIGITS_ONLY = Pattern.compile("[0-9]+");
    private static final Pattern CUT_CHARACTER = Pattern.compile("[-_\\s]");

    private LabControlRules() {
    }

    // <editor-fold defaultstate="collapsed" desc="Sample number">
    /**
     * The text without spaces at the ends, or null when it is empty.
     */
    public static String clean(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        return t.isEmpty() ? null : t;
    }

    public static boolean isDigitsOnly(String sampleNumber) {
        return sampleNumber != null && DIGITS_ONLY.matcher(sampleNumber).matches();
    }

    /**
     * True for a number with "-", "_" or a space.
     */
    public static boolean hasCutCharacter(String sampleNumber) {
        return sampleNumber != null && CUT_CHARACTER.matcher(sampleNumber).find();
    }

    /**
     * The text as a number, or null when it is not a number. "0012" is 12.
     */
    public static Long toPatientSampleNumber(String sampleNumber) {
        if (sampleNumber == null) {
            return null;
        }
        try {
            return Long.valueOf(sampleNumber);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Numbers that are similar to a number with other characters than digits:
     * its digits, and the digits before the first "-", "_" or space. Empty for a
     * number with digits only.
     */
    public static Set<Long> similarNumbers(String sampleNumber) {
        Set<Long> out = new LinkedHashSet<>();
        if (sampleNumber == null || isDigitsOnly(sampleNumber)) {
            return out;
        }
        String firstPart = CUT_CHARACTER.split(sampleNumber, 2)[0];
        for (String text : new String[]{firstPart, sampleNumber}) {
            Long number = toPatientSampleNumber(text.replaceAll("[^0-9]", ""));
            if (number != null) {
                out.add(number);
            }
        }
        return out;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Expiry">
    /**
     * A lot is good on its expiry date and expired from the next day.
     */
    public static LabControlExpiryStatus expiryStatus(Date expiryDate, Date today, long warningDays) {
        if (expiryDate == null) {
            return LabControlExpiryStatus.VALID;
        }
        long days = daysToExpiry(expiryDate, today);
        if (days < 0) {
            return LabControlExpiryStatus.EXPIRED;
        }
        return days <= Math.max(0, warningDays) ? LabControlExpiryStatus.NEAR_EXPIRY : LabControlExpiryStatus.VALID;
    }

    /**
     * Days from today to the expiry date. Negative after the expiry date.
     */
    public static long daysToExpiry(Date expiryDate, Date today) {
        return ChronoUnit.DAYS.between(toLocalDate(today), toLocalDate(expiryDate));
    }

    private static LocalDate toLocalDate(Date date) {
        // java.sql.Date has no toInstant(), and the entity can hold one.
        return new java.sql.Date(date.getTime()).toLocalDate();
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Targets">
    /**
     * The target in force at the given time. All targets must be of one lot, one
     * department analyzer and one test code, retired ones included.
     *
     * The last target that started is in force until the next one starts or
     * until it is retired. A retired target stays the target of the time before
     * it was retired. An older target does not come back after that: with no
     * new target there is no target. So the answer for a past time does not
     * change later. Times are to the second: a start or a retire applies from the
     * start of its second.
     *
     * @return the target, or null when no target is in force
     */
    public static LabControlTarget findInForce(Collection<LabControlTarget> targets, Date at) {
        if (targets == null || at == null) {
            return null;
        }
        LabControlTarget last = null;
        for (LabControlTarget t : targets) {
            if (!hasStarted(t, at)) {
                continue;
            }
            if (last == null || isLater(t, last)) {
                last = t;
            }
        }
        if (last == null || (last.isRetired() && last.getRetiredAt().getTime() <= at.getTime())) {
            return null;
        }
        return last;
    }

    /**
     * True if the target was in force at some time up to the given time. A
     * target that was retired before its start was never in force. A target that
     * was retired in the second of its start was in force, so an older target
     * does not come back.
     */
    public static boolean hasStarted(LabControlTarget target, Date at) {
        if (target.getFromDate() == null || target.getFromDate().getTime() > at.getTime()) {
            return false;
        }
        return !target.isRetired()
                || (target.getRetiredAt() != null && target.getRetiredAt().getTime() >= target.getFromDate().getTime());
    }

    private static boolean isLater(LabControlTarget a, LabControlTarget b) {
        long ta = a.getFromDate().getTime();
        long tb = b.getFromDate().getTime();
        if (ta != tb) {
            return ta > tb;
        }
        return a.getId() != null && (b.getId() == null || a.getId() > b.getId());
    }

    public static LabControlTargetStatus targetStatus(LabControlTarget target, Collection<LabControlTarget> sameTestTargets, Date now) {
        if (target.isRetired()) {
            return LabControlTargetStatus.RETIRED;
        }
        if (target.getFromDate() != null && target.getFromDate().getTime() > now.getTime()) {
            return LabControlTargetStatus.PLANNED;
        }
        return target.equals(findInForce(sameTestTargets, now)) ? LabControlTargetStatus.IN_FORCE : LabControlTargetStatus.REPLACED;
    }

    /**
     * True if the two targets are for the same department analyzer and test code.
     */
    public static boolean isSameTest(LabControlTarget a, LabControlTarget b) {
        return a.getDepartmentAnalyzer() != null && a.getDepartmentAnalyzer().equals(b.getDepartmentAnalyzer())
                && a.getTestCode() != null && a.getTestCode().equalsIgnoreCase(b.getTestCode());
    }

    /**
     * The next target that starts after the given time, or null.
     */
    public static LabControlTarget findNextPlanned(Collection<LabControlTarget> targets, Date after) {
        LabControlTarget next = null;
        for (LabControlTarget t : targets) {
            if (!t.isRetired() && t.getFromDate() != null && t.getFromDate().getTime() > after.getTime()
                    && (next == null || isLater(next, t))) {
                next = t;
            }
        }
        return next;
    }

    public static boolean hasSameValues(LabControlTarget a, LabControlTarget b) {
        return Objects.equals(a.getTargetMean(), b.getTargetMean())
                && Objects.equals(a.getTargetSd(), b.getTargetSd())
                && Objects.equals(clean(a.getUnit()), clean(b.getUnit()))
                && a.getSource() == b.getSource();
    }
    // </editor-fold>
}
