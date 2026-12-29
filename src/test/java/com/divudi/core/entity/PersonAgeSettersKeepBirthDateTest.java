package com.divudi.core.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.joda.time.DateTime;
import org.joda.time.DateTimeUtils;
import org.joda.time.LocalDate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * An age sent back unchanged by a form must not move the date of birth.
 */
class PersonAgeSettersKeepBirthDateTest {

    private static final LocalDate[] TODAYS = {
        new LocalDate(2026, 12, 28),
        new LocalDate(2026, 12, 31),
        new LocalDate(2027, 3, 1),
        new LocalDate(2027, 5, 1)
    };

    @AfterEach
    void resetClock() {
        DateTimeUtils.setCurrentMillisSystem();
    }

    private static void fixToday(LocalDate today) {
        // Noon in the default zone, the zone Person uses to read dates
        DateTime noon = today.toDateTimeAtStartOfDay().plusHours(12);
        DateTimeUtils.setCurrentMillisFixed(noon.getMillis());
        assertEquals(today, LocalDate.now());
    }

    private static Person bornOn(LocalDate birthDate) {
        Person p = new Person();
        p.setDob(birthDate.toDate());
        return p;
    }

    @Test
    void unchangedAgeMovesNoBirthDate() {
        for (LocalDate today : TODAYS) {
            fixToday(today);
            List<String> moved = new ArrayList<>();
            for (LocalDate birth = today.minusYears(90); !birth.isAfter(today); birth = birth.plusDays(1)) {
                Person p = bornOn(birth);
                Date before = p.getDob();
                int years = p.getAgeYearsComponent();
                int months = p.getAgeMonthsComponent();
                int days = p.getAgeDaysComponent();

                p.setAgeYearsComponent(years);
                p.setAgeMonthsComponent(months);
                p.setAgeDaysComponent(days);
                // The pharmacy sale pages call this after each age field
                p.calDobFromAge();

                if (!before.equals(p.getDob())) {
                    moved.add(birth + " -> " + new LocalDate(p.getDob()));
                }
            }
            assertEquals(0, moved.size(), "today " + today + ", moved dates, first ones: "
                    + moved.subList(0, Math.min(5, moved.size())));
        }
    }

    @Test
    void changedYearsWithUnchangedMonthsAndDaysMovesTheBirthDate() {
        for (LocalDate today : TODAYS) {
            fixToday(today);
            for (LocalDate birth = today.minusYears(90); !birth.isAfter(today); birth = birth.plusDays(1)) {
                Person p = bornOn(birth);
                int years = p.getAgeYearsComponent() + 1;
                int months = p.getAgeMonthsComponent();
                int days = p.getAgeDaysComponent();

                p.setAgeYearsComponent(years);
                p.setAgeMonthsComponent(months);
                p.setAgeDaysComponent(days);

                LocalDate expected = today.minusYears(years).minusMonths(months).minusDays(days);
                assertEquals(expected, new LocalDate(p.getDob()), "today " + today + ", born " + birth);

                p.calDobFromAge();
                assertEquals(expected, new LocalDate(p.getDob()), "second calculation, today " + today + ", born " + birth);

                // The date field of the form is applied after the age fields
                p.setDob(expected.toDate());
                assertEquals(expected, new LocalDate(p.getDob()));
            }
        }
    }

    @Test
    void unchangedYearsThenDirectCalculationMovesNoBirthDate() {
        for (LocalDate today : TODAYS) {
            fixToday(today);
            for (LocalDate birth = today.minusYears(90); !birth.isAfter(today); birth = birth.plusDays(1)) {
                Person p = bornOn(birth);
                Date before = p.getDob();

                p.setAgeYearsComponent(p.getAgeYearsComponent());
                p.calDobFromAge();
                p.setAgeMonthsComponent(p.getAgeMonthsComponent());
                p.calDobFromAge();
                p.setAgeDaysComponent(p.getAgeDaysComponent());
                p.calDobFromAge();

                assertEquals(before, p.getDob(), "today " + today + ", born " + birth);
            }
        }
    }

    /**
     * A person just loaded from the database: the age components are not stored,
     * so they are 0 until a getter runs.
     */
    @Test
    void unchangedAgeOnAJustLoadedPersonMovesNoBirthDate() throws Exception {
        Field dobField = Person.class.getDeclaredField("dob");
        dobField.setAccessible(true);
        for (LocalDate today : TODAYS) {
            fixToday(today);
            for (LocalDate birth = today.minusYears(90); !birth.isAfter(today); birth = birth.plusDays(1)) {
                Person shown = bornOn(birth);
                Person loaded = new Person();
                dobField.set(loaded, birth.toDate());

                loaded.setAgeYearsComponent(shown.getAgeYearsComponent());
                loaded.setAgeMonthsComponent(shown.getAgeMonthsComponent());
                loaded.setAgeDaysComponent(shown.getAgeDaysComponent());
                loaded.calDobFromAge();

                assertEquals(birth.toDate(), loaded.getDob(), "today " + today + ", born " + birth);
            }
        }
    }

    @Test
    void changedMonthsOrDaysMovesTheBirthDate() {
        fixToday(TODAYS[0]);
        Person p = bornOn(new LocalDate(1990, 6, 15));
        int years = p.getAgeYearsComponent();
        int months = p.getAgeMonthsComponent();

        p.setAgeMonthsComponent(months - 1);
        assertEquals(new LocalDate(1990, 7, 15), new LocalDate(p.getDob()));

        p.setAgeDaysComponent(0);
        assertEquals(TODAYS[0].minusYears(years).minusMonths(months - 1), new LocalDate(p.getDob()));
    }

    @Test
    void newPersonWithYearsOnly() {
        for (LocalDate today : TODAYS) {
            fixToday(today);
            Person p = new Person();

            p.setAgeYearsComponent(30);
            p.setAgeMonthsComponent(0);
            p.setAgeDaysComponent(0);

            assertEquals(today.minusYears(30), new LocalDate(p.getDob()));
        }
    }

    @Test
    void newPersonWithMonthsOnly() {
        for (LocalDate today : TODAYS) {
            fixToday(today);
            for (int months = 1; months <= 36; months++) {
                Person p = new Person();

                p.setAgeYearsComponent(0);
                p.setAgeMonthsComponent(months);
                p.setAgeDaysComponent(0);

                assertEquals(today.minusMonths(months), new LocalDate(p.getDob()), "today " + today);
            }
        }
    }

    @Test
    void emptyDateOfBirthIsRestoredFromTheEnteredAge() {
        fixToday(TODAYS[0]);
        Person p = new Person();
        p.setAgeYearsComponent(30);
        p.setAgeMonthsComponent(2);
        p.setAgeDaysComponent(5);
        p.setDob(null);

        p.fillDobFromAgeComponentsIfMissing();

        assertNotNull(p.getDob());
        assertEquals(TODAYS[0].minusYears(30).minusMonths(2).minusDays(5), new LocalDate(p.getDob()));
    }

    @Test
    void emptyDateOfBirthIsRestoredAfterAnUnchangedAge() {
        fixToday(TODAYS[0]);
        Person p = bornOn(new LocalDate(1990, 6, 15));
        int years = p.getAgeYearsComponent();
        int months = p.getAgeMonthsComponent();
        int days = p.getAgeDaysComponent();
        p.setAgeYearsComponent(years);
        p.setAgeMonthsComponent(months);
        p.setAgeDaysComponent(days);
        p.setDob(null);

        p.fillDobFromAgeComponentsIfMissing();

        assertEquals(TODAYS[0].minusYears(years).minusMonths(months).minusDays(days), new LocalDate(p.getDob()));
    }

    @Test
    void noBirthDateAndNoAgeWritesNothing() {
        fixToday(TODAYS[0]);
        for (Integer empty : new Integer[]{null, 0}) {
            Person p = new Person();
            p.setAgeYearsComponent(empty);
            p.calDobFromAge();
            p.setAgeMonthsComponent(empty);
            p.calDobFromAge();
            p.setAgeDaysComponent(empty);
            p.calDobFromAge();
            assertNull(p.getDob());
        }
    }

    @Test
    void correctedMonthsReplaceTheTypedMonths() {
        for (LocalDate today : TODAYS) {
            fixToday(today);
            Person p = new Person();
            p.setAgeMonthsComponent(14);
            assertEquals(today.minusMonths(14), new LocalDate(p.getDob()));
            // The other boxes are not drawn again, so the box must still show 14
            assertEquals(14, (int) p.getAgeMonthsComponent());
            assertEquals(0, (int) p.getAgeYearsComponent());

            p.setAgeMonthsComponent(2);
            assertEquals(today.minusMonths(2), new LocalDate(p.getDob()));

            // Save sends the whole form
            p.setAgeYearsComponent(null);
            p.setAgeMonthsComponent(2);
            p.setAgeDaysComponent(null);
            assertEquals(today.minusMonths(2), new LocalDate(p.getDob()));
        }
    }

    @Test
    void emptiedBoxesKeepAStoredBirthDate() {
        fixToday(TODAYS[0]);
        LocalDate birth = new LocalDate(2000, 5, 15);
        Person p = bornOn(birth);
        p.setAgeMonthsComponent(null);
        p.setAgeDaysComponent(null);
        p.setAgeYearsComponent(26);
        p.setAgeMonthsComponent(null);
        p.setAgeDaysComponent(null);
        p.calDobFromAge();
        assertEquals(birth, new LocalDate(p.getDob()));
    }

    @Test
    void typedAgeThatIsDeletedAgainGivesBackTheEarlierBirthDate() {
        fixToday(TODAYS[0]);
        LocalDate birth = new LocalDate(1996, 2, 29);
        Person stored = bornOn(birth);
        stored.setAgeYearsComponent(2);
        stored.setAgeYearsComponent(null);
        assertEquals(birth, new LocalDate(stored.getDob()));

        Person noDate = new Person();
        noDate.setAgeYearsComponent(5);
        noDate.setAgeYearsComponent(null);
        assertNull(noDate.getDob());
    }

    @Test
    void zeroMonthsAndDaysStillGiveWholeYears() {
        fixToday(TODAYS[0]);
        Person p = bornOn(new LocalDate(2000, 5, 15));
        p.setAgeMonthsComponent(0);
        p.setAgeDaysComponent(0);
        assertEquals(TODAYS[0].minusYears(26), new LocalDate(p.getDob()));
    }

    @Test
    void aChosenBirthDateReplacesTheTypedAge() {
        fixToday(TODAYS[0]);
        Person p = new Person();
        p.setAgeMonthsComponent(14);
        p.setDob(new LocalDate(2000, 5, 15).toDate());
        assertEquals(26, (int) p.getAgeYearsComponent());
        assertEquals(7, (int) p.getAgeMonthsComponent());
        p.setAgeMonthsComponent(null);
        assertEquals(new LocalDate(2000, 5, 15), new LocalDate(p.getDob()));
    }

    @Test
    void anAgeDeletedAfterASaveGivesBackTheSavedBirthDate() {
        fixToday(TODAYS[0]);
        Person p = bornOn(new LocalDate(2000, 5, 15));
        p.setAgeYearsComponent(25);
        p.endTypedAge();
        p.setAgeYearsComponent(24);
        p.setAgeYearsComponent(null);
        assertEquals(new LocalDate(2001, 5, 15), new LocalDate(p.getDob()));
    }

    @Test
    void aPhoneNumberTypedInAnAgeBoxGivesBackTheBirthDate() {
        fixToday(TODAYS[0]);
        LocalDate born = new LocalDate(2000, 5, 15);
        for (int box = 0; box < 3; box++) {
            Person p = bornOn(born);
            Person noDate = new Person();
            // The box sends each digit
            for (int typed : new int[]{0, 7, 71, 711, 7110, 71100, 711000, 7110000, 71100000, 711000005}) {
                setBox(p, box, typed);
                setBox(noDate, box, typed);
            }
            assertEquals(born, new LocalDate(p.getDob()), "box " + box);
            assertEquals(26, p.getAgeYearsComponent());
            assertNull(noDate.getDob(), "box " + box);
        }
    }

    @Test
    void anAgeBoxTakesNoNumberBelowZeroOrAboveTheHighestAge() {
        fixToday(TODAYS[0]);
        LocalDate born = new LocalDate(2000, 5, 15);
        for (int box = 0; box < 3; box++) {
            for (int typed : new int[]{-1, 54901, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
                Person p = bornOn(born);
                setBox(p, box, typed);
                assertEquals(born, new LocalDate(p.getDob()), "box " + box + " number " + typed);
            }
        }
        Person oldest = new Person();
        oldest.setAgeYearsComponent(150);
        assertEquals(new LocalDate(1876, 12, 28).toDate(), oldest.getDob());
    }

    private static void setBox(Person p, int box, int typed) {
        if (box == 0) {
            p.setAgeYearsComponent(typed);
        } else if (box == 1) {
            p.setAgeMonthsComponent(typed);
        } else {
            p.setAgeDaysComponent(typed);
        }
    }
}
