package com.liftlogic.app.core.engine;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collection;
import java.util.StringJoiner;
import java.util.TreeSet;

/** The training days as one repeating event of a calendar. */
public final class TrainingCalendar {
    private static final String[] DAYS = {"MO", "TU", "WE", "TH", "FR", "SA", "SU"};

    private TrainingCalendar() {
    }

    /** @param days 1 for Monday to 7 for Sunday, not empty */
    public static String weeklyRule(Collection<Integer> days) {
        StringJoiner names = new StringJoiner(",");
        for (int day : new TreeSet<>(days)) {
            names.add(DAYS[day - 1]);
        }
        return "FREQ=WEEKLY;BYDAY=" + names;
    }

    /** The next training day at the given time. A calendar repeats from here, so it must be a training day itself. */
    public static LocalDateTime firstStart(Collection<Integer> days, LocalTime time, LocalDateTime now) {
        LocalDate day = now.toLocalDate();
        while (!days.contains(DayOfWeek.from(day).getValue()) || !day.atTime(time).isAfter(now)) {
            day = day.plusDays(1);
        }
        return day.atTime(time);
    }
}
