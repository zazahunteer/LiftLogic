package com.liftlogic.app.background;

import static org.junit.Assert.assertEquals;

import com.liftlogic.app.core.engine.PauseCalendar;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** When the next training reminder comes. */
public class ReminderTest {
    private static final ZoneId HERE = ZoneId.of("Asia/Jerusalem");
    private static final List<Integer> DAYS = Arrays.asList(1, 3, 5);
    private static final PauseCalendar NONE = PauseCalendar.of(null);
    private static final int HOUR = 18;
    private static final int MINUTE = 30;

    private static ZonedDateTime at(String day, int hour, int minute) {
        return LocalDate.parse(day).atTime(hour, minute).atZone(HERE);
    }

    private static void next(String expected, ZonedDateTime now, List<Integer> days, PauseCalendar pauses) {
        assertEquals(at(expected, HOUR, MINUTE).toInstant().toEpochMilli(),
                ReminderScheduler.nextReminderTime(now, days, pauses, HOUR, MINUTE));
    }

    private static PauseCalendar pause(String from, String to) {
        return PauseCalendar.of(PauseCalendar.with(null, LocalDate.parse(from).toEpochDay(), LocalDate.parse(to).toEpochDay()));
    }

    /** The rule from before the pauses: the first training day of the next week whose time is still ahead. */
    @Test
    public void withoutPausesItIsTheOldRule() {
        for (List<Integer> days : Arrays.asList(DAYS, Collections.singletonList(7), Arrays.asList(1, 2, 3, 4, 5, 6, 7))) {
            for (int hours = 0; hours < 24 * 30; hours++) {
                ZonedDateTime now = at("2027-03-10", 0, 0).plusHours(hours);
                long old = -1;
                for (int ahead = 0; ahead <= 7 && old < 0; ahead++) {
                    ZonedDateTime time = now.plusDays(ahead).withHour(HOUR).withMinute(MINUTE).withSecond(0).withNano(0);
                    old = days.contains(time.getDayOfWeek().getValue()) && time.isAfter(now)
                            ? time.toInstant().toEpochMilli() : -1;
                }
                assertEquals(String.valueOf(now), old, ReminderScheduler.nextReminderTime(now, days, NONE, HOUR, MINUTE));
            }
        }
        assertEquals("no training days", -1, ReminderScheduler.nextReminderTime(at("2027-03-10", 9, 0),
                Collections.emptyList(), NONE, HOUR, MINUTE));
    }

    @Test
    public void afterAPauseOfFortyDaysTheReminderIsBack() {
        PauseCalendar long40 = pause("2027-04-19", "2027-05-28");
        next("2027-05-31", at("2027-04-19", 9, 0), DAYS, long40);
        next("2027-05-31", at("2027-05-28", 23, 0), DAYS, long40);
        next("2027-04-16", at("2027-04-16", 9, 0), DAYS, long40);
        next("2027-05-31", at("2027-04-16", 19, 0), DAYS, long40);
    }

    @Test
    public void aPauseOfOneDaySkipsOnlyThisDay() {
        PauseCalendar one = pause("2027-04-21", "2027-04-21");
        next("2027-04-23", at("2027-04-21", 9, 0), DAYS, one);
        next("2027-04-23", at("2027-04-19", 19, 0), DAYS, one);
        next("2027-04-19", at("2027-04-19", 9, 0), DAYS, one);
    }
}
