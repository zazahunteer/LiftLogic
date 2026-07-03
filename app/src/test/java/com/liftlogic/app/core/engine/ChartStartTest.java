package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.liftlogic.app.core.engine.ProgressAnalytics.LoggedExercise;
import com.liftlogic.app.core.engine.ProgressAnalytics.Range;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;

public class ChartStartTest {
    private static final long TODAY = 20_000;
    private static final Range MONTH = new Range(TODAY - 27, TODAY);

    private static Workout workout(long day, String exercise, String type) {
        SetEntry set = new SetEntry(exercise, 60, 8, 2, day * 86_400_000L);
        set.setType(type);
        Workout workout = new Workout();
        workout.setId(exercise + day);
        workout.setDateMillis(day * 86_400_000L);
        workout.setFinished(true);
        workout.getSets().add(set);
        return workout;
    }

    private static List<LoggedExercise> logged(Workout... workouts) {
        return ProgressAnalytics.loggedExercises(Arrays.asList(workouts), ZoneOffset.UTC);
    }

    /** A finished workout with nothing but warm-up sets made the Progress screen crash on every visit. */
    @Test
    public void onlyWarmUpSetsHaveNoChart() {
        assertNull(ChartStart.of(logged(workout(TODAY, "squat", SetEntry.TYPE_WARMUP)), null, MONTH));
        assertNull(ChartStart.of(logged(workout(TODAY, "squat", SetEntry.TYPE_WARMUP)), "squat", MONTH));
    }

    @Test
    public void theSavedExerciseComesFirstThenTheOneOfThisPeriod() {
        List<LoggedExercise> logged = logged(workout(TODAY - 3, "bench_press", SetEntry.TYPE_WORK),
                workout(TODAY - 90, "squat", SetEntry.TYPE_WORK));
        assertEquals("squat", ChartStart.of(logged, "squat", MONTH).exercise.getId());
        assertEquals("bench_press", ChartStart.of(logged, null, MONTH).exercise.getId());
        assertEquals("squat", ChartStart.of(logged, "gone", new Range(TODAY - 100, TODAY - 50)).exercise.getId());
        assertEquals("bench_press", ChartStart.of(logged, null, new Range(TODAY - 50, TODAY - 40)).exercise.getId());
    }
}
