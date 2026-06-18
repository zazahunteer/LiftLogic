package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Finish happens once per session, and the per-exercise summary on the Plan statistics
 * route compares only like with like. Fixed days and UTC, so no test depends on today.
 */
public class FinishAndSummaryTest {
    private static final ZoneId UTC = ZoneOffset.UTC;
    private static final long DAY = 20_000;

    private static Workout open(long day) {
        Workout workout = new Workout();
        workout.setId("open" + day);
        workout.setEpochDay(day);
        workout.setDateMillis(day * TestData.DAY_MILLIS + 3_600_000L);
        return workout;
    }

    private static SetEntry set(String exercise, double kg, int reps, long time) {
        SetEntry set = new SetEntry(exercise, kg, reps, 2, time);
        set.setId(exercise + kg + "x" + reps + "@" + time);
        return set;
    }

    @Test
    public void finishingTwiceKeepsTheFirstCompletion() {
        Workout workout = open(DAY);
        // A set in the middle: without one, a wait of 30 minutes is a pause and not training.
        workout.getSets().add(set("bench_press", 60, 8, workout.getDateMillis() + 900_000L));
        long first = workout.getDateMillis() + 1_800_000L;
        assertTrue(WorkoutCompletion.canFinish(workout));
        assertTrue(WorkoutCompletion.complete(workout, first));
        assertFalse(WorkoutCompletion.canFinish(workout));
        assertFalse("a second tap or retry changes nothing", WorkoutCompletion.complete(workout, first + 60_000));
        assertEquals(first, workout.getFinishedAtMillis());
        assertEquals(1800, workout.getDurationSeconds());
    }

    @Test
    public void emptySessionCannotBeFinished() {
        assertFalse(WorkoutCompletion.canFinish(open(DAY)));
        assertFalse(WorkoutCompletion.canFinish(null));
    }

    @Test
    public void failedSaveRevertsToAnOpenSessionWithItsSets() {
        Workout workout = open(DAY);
        workout.getSets().add(set("bench_press", 60, 8, 1));
        WorkoutCompletion.complete(workout, workout.getDateMillis() + 1000);
        WorkoutCompletion.revert(workout, 0);
        assertFalse(workout.isFinished());
        assertEquals(0, workout.getFinishedAtMillis());
        assertEquals(1, workout.getSets().size());
        assertTrue(WorkoutCompletion.canFinish(workout));
    }

    private static Workout done(long day, String id, SetEntry... sets) {
        Workout workout = open(day);
        workout.setId(id);
        workout.setFinished(true);
        workout.getSets().addAll(Arrays.asList(sets));
        return workout;
    }
}
