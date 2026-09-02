package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.engine.ReportPlanner.Kind;
import com.liftlogic.app.core.engine.ReportPlanner.Report;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ReportPlannerTest {

    /** A Sunday. */
    private static final LocalDate SUNDAY = LocalDate.of(2026, 12, 20);
    private static final long NEVER = 0;

    private static Workout workout(LocalDate day, String exercise, boolean finished) {
        Workout workout = new Workout();
        workout.setId(day + exercise);
        workout.setEpochDay(day.toEpochDay());
        workout.setFinished(finished);
        workout.getSets().add(new SetEntry(exercise, 60, 8, 2, day.toEpochDay() * 86_400_000L));
        return workout;
    }

    private static UserProfile legsFirst() {
        UserProfile profile = new UserProfile();
        profile.setPriorityMuscles(new ArrayList<>(Arrays.asList(MuscleGroup.QUADS.name())));
        return profile;
    }

    @Test
    public void sundayBringsTheWeek() {
        Report report = ReportPlanner.plan(Arrays.asList(workout(SUNDAY.minusDays(2), "squat", true)),
                legsFirst(), SUNDAY.atTime(18, 0), NEVER);
        assertEquals(Kind.WEEK, report.kind);
        assertEquals(1, report.week.getWorkouts());
    }

    @Test
    public void neverAtNight() {
        List<Workout> week = Arrays.asList(workout(SUNDAY.minusDays(2), "squat", true));
        for (int hour = 0; hour < 24; hour++) {
            Report report = ReportPlanner.plan(week, legsFirst(), SUNDAY.atTime(hour, 30), NEVER);
            assertEquals("hour " + hour, hour >= 9 && hour < 21, report != null);
        }
    }

    @Test
    public void atMostOneInAnySevenDays() {
        // Trains only chest three times a week, so the priority legs are neglected on every weekday.
        List<Workout> history = new ArrayList<>();
        history.add(workout(SUNDAY.minusDays(40), "squat", true));
        for (int day = -20; day <= 60; day += 2) {
            history.add(workout(SUNDAY.plusDays(day), "bench_press", true));
        }
        long last = NEVER;
        int sent = 0;
        for (LocalDateTime now = SUNDAY.atTime(0, 0); now.isBefore(SUNDAY.plusDays(60).atTime(0, 0));
                now = now.plusHours(6)) {
            List<Workout> known = new ArrayList<>();
            for (Workout workout : history) {
                if (workout.getEpochDay() <= now.toLocalDate().toEpochDay()) {
                    known.add(workout);
                }
            }
            if (ReportPlanner.plan(known, legsFirst(), now, last) != null) {
                long today = now.toLocalDate().toEpochDay();
                assertTrue(last == NEVER || today - last >= 7);
                last = today;
                sent++;
            }
        }
        assertTrue("sent " + sent, sent >= 8 && sent <= 9);
    }

    @Test
    public void silentWhenThereIsNothingToSay() {
        UserProfile profile = legsFirst();
        LocalDateTime evening = SUNDAY.atTime(18, 0);
        assertNull(ReportPlanner.plan(new ArrayList<>(), profile, evening, NEVER));
        // Nothing this week.
        assertNull(ReportPlanner.plan(Arrays.asList(workout(SUNDAY.minusDays(9), "squat", true)), profile, evening, NEVER));
        // Legs were trained two days ago and it is not Sunday.
        assertNull(ReportPlanner.plan(Arrays.asList(workout(SUNDAY.minusDays(1), "squat", true)), profile,
                SUNDAY.plusDays(1).atTime(18, 0), NEVER));
        // A long break is not a debt.
        assertNull(ReportPlanner.plan(Arrays.asList(workout(SUNDAY.minusDays(30), "squat", true)), profile,
                SUNDAY.plusDays(1).atTime(18, 0), NEVER));
    }

    @Test
    public void anOpenWorkoutIsNotReported() {
        assertNull(ReportPlanner.plan(Arrays.asList(workout(SUNDAY.minusDays(1), "squat", false)),
                legsFirst(), SUNDAY.atTime(18, 0), NEVER));
    }

    @Test
    public void aNeglectedPriorityMuscleIsNamed() {
        Report report = ReportPlanner.plan(Arrays.asList(workout(SUNDAY.minusDays(9), "squat", true),
                workout(SUNDAY, "bench_press", true)), legsFirst(), SUNDAY.plusDays(1).atTime(12, 0), NEVER);
        assertNotNull(report);
        assertEquals(MuscleGroup.QUADS, report.muscle);
        assertEquals(10, report.days);
    }

    @Test
    public void aClockMovedBackDoesNotBlockReportsForever() {
        assertTrue(ReportPlanner.mayReport(SUNDAY.atTime(12, 0), SUNDAY.plusDays(300).toEpochDay()));
        assertFalse(ReportPlanner.mayReport(SUNDAY.atTime(12, 0), SUNDAY.minusDays(6).toEpochDay()));
    }
}
