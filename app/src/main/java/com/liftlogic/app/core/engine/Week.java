package com.liftlogic.app.core.engine;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.time.temporal.WeekFields;
import java.util.Locale;

/**
 * When a week starts. The user's own screens follow the country of the phone. A group needs
 * one week for all its members, wherever they are: it starts on Monday.
 */
public final class Week {

    private static final DayOfWeek GROUP_FIRST_DAY = DayOfWeek.MONDAY;

    private Week() {
    }

    /** The first day of the user's own week. */
    public static DayOfWeek firstDay(Locale locale) {
        return WeekFields.of(locale).getFirstDayOfWeek();
    }

    public static LocalDate start(LocalDate day, DayOfWeek first) {
        return day.with(TemporalAdjusters.previousOrSame(first));
    }

    /** The first day of the week of every group, as days since 1970-01-01. */
    public static long groupStart(LocalDate day) {
        return start(day, GROUP_FIRST_DAY).toEpochDay();
    }
}
