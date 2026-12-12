package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Warm-up, working, drop and failure sets, and the suggested warm-up. */
public class SetTypeTest {
    private static final Gym GYM = TestData.fullGym();

    private static SetEntry set(String type, String id, double weight, int reps) {
        SetEntry set = new SetEntry(id, weight, reps, 2, 1000);
        set.setType(type);
        return set;
    }

    private static Workout workout(SetEntry... sets) {
        Workout workout = new Workout();
        workout.setId("w");
        workout.setEpochDay(100);
        workout.setDateMillis(100 * TestData.DAY_MILLIS);
        workout.setFinished(true);
        workout.setSets(new ArrayList<>(Arrays.asList(sets)));
        return workout;
    }

    @Test
    public void aWarmUpIsNoVolumeNoRecordAndNoPlannedSet() {
        Workout workout = workout(set(SetEntry.TYPE_WARMUP, "bench_press", 100, 10),
                set(SetEntry.TYPE_WORK, "bench_press", 60, 8));
        assertEquals(1, workout.plannedSetsDone("bench_press"));
        assertEquals(480, workout.volume(), 0.001);
        assertEquals(60, workout.topWeight("bench_press"), 0.001);

        boolean[] record = {false};
        RecordTracker records = new RecordTracker(Collections.singletonList(
                workout(set(SetEntry.TYPE_WORK, "bench_press", 60, 8))));
        records.setListener((id, before, now) -> record[0] = true);
        records.onSetLogged(set(SetEntry.TYPE_WARMUP, "bench_press", 100, 10));
        assertFalse("a mistyped warm-up is not a record", record[0]);
        records.onSetLogged(set(SetEntry.TYPE_FAILURE, "bench_press", 62.5, 8));
        assertTrue("and it does not hide a real one", record[0]);
    }

    @Test
    public void aDropSetIsWorkButNotAPlannedSet() {
        Workout workout = workout(set(SetEntry.TYPE_WORK, "bench_press", 60, 8),
                set(SetEntry.TYPE_DROP, "bench_press", 45, 10));
        assertEquals(1, workout.plannedSetsDone("bench_press"));
        assertEquals(2, workout.setsOf("bench_press").size());
        assertEquals(2.0, VolumeCalculator.setsPerMuscle(Collections.singletonList(workout), 95, 101)
                .get(MuscleGroup.CHEST), 0.001);
    }

    @Test
    public void theNextWorkoutIgnoresWarmUpsAndDropSets() {
        Exercise bench = ExerciseCatalog.byId("bench_press");
        Workout last = workout(set(SetEntry.TYPE_WARMUP, "bench_press", 40, 3),
                set(SetEntry.TYPE_WORK, "bench_press", 80, 10), set(SetEntry.TYPE_WORK, "bench_press", 80, 10),
                set(SetEntry.TYPE_DROP, "bench_press", 80, 4));
        Prescription next = new ProgressionEngine().prescribe(bench, Collections.singletonList(last), GYM, 3, null);
        assertEquals(Prescription.Reason.INCREASE_WEIGHT, next.getReason());

        Exercise pullUp = ExerciseCatalog.byId("pull_up");
        Workout pulls = workout(set(SetEntry.TYPE_WORK, "pull_up", 0, 8), set(SetEntry.TYPE_DROP, "pull_up", 0, 3));
        assertEquals(9, new ProgressionEngine().prescribe(pullUp, Collections.singletonList(pulls), GYM, 3, null)
                .getReps());
    }

    @Test
    public void aSetOfAnOlderVersionStaysAWorkingSet() {
        SetEntry old = new Gson().fromJson("{\"exerciseId\":\"squat\",\"weight\":100,\"reps\":5,\"rir\":1}",
                SetEntry.class);
        assertTrue(old.countsAsWork());
        assertEquals(1, workout(old).plannedSetsDone("squat"));
    }

    private static String text(List<WarmUpLadder.Step> steps) {
        StringBuilder text = new StringBuilder();
        for (WarmUpLadder.Step step : steps) {
            text.append(text.length() == 0 ? "" : ", ").append(step.weight).append('x').append(step.reps);
        }
        return text.toString();
    }

    @Test
    public void theLadderGoesUpToTheWorkingWeight() {
        Exercise bench = ExerciseCatalog.byId("bench_press");
        assertEquals("40.0x8, 60.0x5, 80.0x3", text(WarmUpLadder.steps(bench, 100, 8, GYM, false)));
        assertEquals("a heavy low-rep day gets one more single",
                "40.0x8, 60.0x5, 80.0x3, 90.0x1", text(WarmUpLadder.steps(bench, 100, 4, GYM, false)));
        assertEquals("never lighter than the empty bar",
                "20.0x8, 30.0x3", text(WarmUpLadder.steps(bench, 37.5, 8, GYM, false)));
    }

    @Test
    public void lessWarmUpWhenItIsNotNeeded() {
        Exercise bench = ExerciseCatalog.byId("bench_press");
        assertEquals("the muscles are warm already", "60.0x5", text(WarmUpLadder.steps(bench, 100, 8, GYM, true)));
        assertEquals("one light set for a small movement",
                1, WarmUpLadder.steps(ExerciseCatalog.byId("cable_fly"), 20, 12, GYM, false).size());
        assertTrue(WarmUpLadder.steps(bench, 20, 8, GYM, false).isEmpty());
        assertTrue(WarmUpLadder.steps(bench, 0, 8, GYM, false).isEmpty());
        assertTrue(WarmUpLadder.steps(ExerciseCatalog.byId("pull_up"), 0, 8, GYM, false).isEmpty());
    }

    @Test
    public void everyStepIsLighterThanTheWorkAndTheNextStep() {
        for (Exercise exercise : ExerciseCatalog.all()) {
            for (double weight = 2.5; weight <= 250; weight += 2.5) {
                double before = 0;
                for (WarmUpLadder.Step step : WarmUpLadder.steps(exercise, weight, 5, GYM, false)) {
                    assertTrue(exercise.getId() + " " + weight, step.weight > before && step.weight < weight);
                    assertTrue(step.reps >= 1);
                    before = step.weight;
                }
            }
        }
    }

    @Test
    public void theNextStepIsFoundFromTheWarmUpsOfThisExercise() {
        Exercise bench = ExerciseCatalog.byId("bench_press");
        Workout workout = workout(set(SetEntry.TYPE_WARMUP, "squat", 40, 8), set(SetEntry.TYPE_WARMUP, "bench_press", 40, 8));
        assertEquals(1, WarmUpLadder.done(workout, bench));
        workout.getSets().add(set(SetEntry.TYPE_WORK, "bench_press", 100, 8));
        assertEquals("a working set is not a warm-up", 1, WarmUpLadder.done(workout, bench));
    }

    @Test
    public void warmMusclesAreSeenFromTheSetsOfToday() {
        Workout workout = workout(set(SetEntry.TYPE_WORK, "bench_press", 60, 8));
        Exercise incline = ExerciseCatalog.byId("db_bench_press");
        assertFalse(WarmUpLadder.alreadyWarm(workout, incline));
        workout.getSets().add(set(SetEntry.TYPE_WORK, "bench_press", 60, 8));
        assertTrue(WarmUpLadder.alreadyWarm(workout, incline));
        assertFalse(WarmUpLadder.alreadyWarm(workout, ExerciseCatalog.byId("squat")));
    }
}
