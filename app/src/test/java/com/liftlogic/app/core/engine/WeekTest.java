package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** One rule for what a week is and which workouts are in it. */
public class WeekTest {

    /** A Wednesday. */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

    private static Workout open(Workout workout) {
        workout.setFinished(false);
        return workout;
    }

    @Test
    public void aWorkoutCountsOnlyWhenItIsFinished() {
        long today = TODAY.toEpochDay();
        List<Workout> history = Arrays.asList(TestData.workout(today - 1, "bench_press", 60, 10, 2, 3),
                open(TestData.workout(today, "squat", 100, 5, 2, 4)));

        WeeklyStats coach = WeeklyStats.build(history, new UserProfile(), today);
        assertEquals(1, coach.getWorkouts());
        assertEquals(3, coach.getSets());
        assertEquals("squats of the running workout are not done yet",
                -1, WeeklyStats.daysSinceTrained(MuscleGroup.QUADS, history, today));

        Week.Totals group = Week.totals(history, Week.groupStart(TODAY));
        assertEquals(3, group.sets);
        assertEquals(1800, group.volume, 0.001);
    }

    @Test
    public void theWeekOfAGroupIsTheSameForEveryone() {
        assertEquals(LocalDate.of(2026, 12, 21).toEpochDay(), Week.groupStart(TODAY));
        assertEquals("Sunday is still the same week", LocalDate.of(2026, 12, 21).toEpochDay(),
                Week.groupStart(LocalDate.of(2026, 12, 27)));
        assertEquals("Monday starts the next one", LocalDate.of(2026, 12, 28).toEpochDay(),
                Week.groupStart(LocalDate.of(2026, 12, 28)));
    }

    @Test
    public void theOwnWeekFollowsTheCountry() {
        assertEquals(DayOfWeek.SUNDAY, Week.firstDay(Locale.US));
        assertEquals(DayOfWeek.SUNDAY, Week.firstDay(new Locale("he", "IL")));
        assertEquals(DayOfWeek.MONDAY, Week.firstDay(new Locale("ru", "RU")));
        assertEquals(LocalDate.of(2026, 12, 20), Week.start(TODAY, DayOfWeek.SUNDAY));
        assertEquals(LocalDate.of(2026, 12, 21), Week.start(TODAY, DayOfWeek.MONDAY));
    }
}
