package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.StrengthRecord;
import com.liftlogic.app.core.model.Workout;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The replacement policy in a slot and the separation of manual strength records.
 */
public class SlotReplacementTest {
    private static Workout session(String... ids) {
        Workout workout = new Workout();
        workout.setId("w1");
        workout.getExerciseOrder().addAll(Arrays.asList(ids));
        for (String id : ids) {
            PlannedExercise slot = new PlannedExercise(id, 3);
            slot.setRepsMin(6);
            slot.setRepsMax(10);
            slot.setRir(2);
            slot.setRestOverrideSeconds(150);
            slot.setWeight(100);
            workout.getPrescriptions().put(id, slot);
        }
        return workout;
    }

    private static void log(Workout workout, String id, double kg, int reps) {
        SetEntry set = new SetEntry(id, kg, reps, 2, System.currentTimeMillis());
        set.setId(id + "-" + workout.getSets().size());
        workout.getSets().add(set);
    }

    @Test
    public void emptySlotIsReplacedInPlaceKeepingThePrescription() {
        Workout workout = session("squat", "leg_curl");
        PlannedExercise slot = workout.getPrescriptions().get("squat");
        SlotReplacement.Result result = SlotReplacement.inWorkout(workout, "squat",
                ExerciseCatalog.byId("leg_press"), slot);

        assertEquals(SlotReplacement.Outcome.REPLACED_IN_PLACE, result.outcome);
        assertEquals(Arrays.asList("leg_press", "leg_curl"), workout.getExerciseOrder());
        PlannedExercise moved = workout.getPrescriptions().get("leg_press");
        assertEquals(3, moved.getSets());
        assertEquals(6, moved.getRepsMin());
        assertEquals(10, moved.getRepsMax());
        assertEquals(Integer.valueOf(150), moved.getRestOverrideSeconds());
        // Loads don't transfer between variants.
        assertEquals(0, moved.getWeight(), 1e-9);
        assertTrue(result.loadCleared);
        assertEquals("squat", workout.getSubstitutions().get("leg_press"));
    }

    @Test
    public void loggedSetsStayOnTheOriginalAndOnlyTheRestMoves() {
        Workout workout = session("squat", "leg_curl");
        log(workout, "squat", 100, 8);
        SlotReplacement.Result result = SlotReplacement.inWorkout(workout, "squat",
                ExerciseCatalog.byId("leg_press"), workout.getPrescriptions().get("squat"));

        assertEquals(SlotReplacement.Outcome.ADDED_AFTER_LOGGED, result.outcome);
        assertEquals(Arrays.asList("squat", "leg_press", "leg_curl"), workout.getExerciseOrder());
        assertEquals(1, result.keptOnOriginal);
        assertEquals(2, workout.getPrescriptions().get("leg_press").getSets());
        assertEquals("squat", workout.getSets().get(0).getExerciseId());
        assertEquals(100, workout.getSets().get(0).getWeight(), 1e-9);
        assertTrue(SlotReplacement.isClosed(workout, "squat"));
    }

    @Test
    public void repeatedOrDuplicateReplacementsChangeNothing() {
        Workout workout = session("squat", "leg_press");
        SlotReplacement.Result duplicate = SlotReplacement.inWorkout(workout, "squat",
                ExerciseCatalog.byId("leg_press"), null);
        assertEquals(SlotReplacement.Outcome.ALREADY_PRESENT, duplicate.outcome);
        assertEquals(Arrays.asList("squat", "leg_press"), workout.getExerciseOrder());

        SlotReplacement.inWorkout(workout, "squat", ExerciseCatalog.byId("hack_squat"), null);
        // A second tap on the same choice finds the slot already changed.
        SlotReplacement.Result again = SlotReplacement.inWorkout(workout, "squat",
                ExerciseCatalog.byId("hack_squat"), null);
        assertEquals(SlotReplacement.Outcome.NOT_FOUND, again.outcome);
        assertEquals(Arrays.asList("hack_squat", "leg_press"), workout.getExerciseOrder());
    }

    @Test
    public void undoWorksOnlyBeforeTheNewExerciseHasSets() {
        Workout workout = session("squat");
        PlannedExercise original = workout.getPrescriptions().get("squat");
        SlotReplacement.inWorkout(workout, "squat", ExerciseCatalog.byId("leg_press"), original);
        assertTrue(SlotReplacement.undoInWorkout(workout, "leg_press", original));
        assertEquals(Collections.singletonList("squat"), workout.getExerciseOrder());
        assertTrue(workout.getSubstitutions().isEmpty());
        assertEquals(3, workout.getPrescriptions().get("squat").getSets());

        SlotReplacement.inWorkout(workout, "squat", ExerciseCatalog.byId("leg_press"), original);
        log(workout, "leg_press", 140, 10);
        assertFalse(SlotReplacement.undoInWorkout(workout, "leg_press", original));
        assertEquals(Collections.singletonList("leg_press"), workout.getExerciseOrder());
    }

    @Test
    public void substitutionsSurviveASyncMerge() {
        Workout local = session("squat");
        SlotReplacement.inWorkout(local, "squat", ExerciseCatalog.byId("leg_press"), null);
        Workout remote = session("squat");
        Workout merged = WorkoutMerge.merge(remote, local);
        assertEquals("squat", merged.getSubstitutions().get("leg_press"));
    }

    @Test
    public void anotherKindOfMovementGetsItsOwnReps() {
        PlannedExercise line = new PlannedExercise("bench_press", 4);
        line.setRepsMin(4);
        line.setRepsMax(6);
        DayPlan day = new DayPlan("Push", new ArrayList<>(Collections.singletonList(line)));
        SlotReplacement.inPlan(day, 0, ExerciseCatalog.byId("cable_fly"));
        assertEquals(10, line.getRepsMin());
        assertEquals(15, line.getRepsMax());

        Workout workout = new Workout();
        workout.getExerciseOrder().add("bench_press");
        PlannedExercise slot = new PlannedExercise("bench_press", 4);
        slot.setRepsMin(5);
        slot.setRepsMax(6);
        slot.setRangeMin(4);
        slot.setRangeMax(6);
        SlotReplacement.inWorkout(workout, "bench_press", ExerciseCatalog.byId("cable_fly"), slot);
        assertEquals(10, workout.getPrescriptions().get("cable_fly").getRepsMin());
        assertEquals(15, workout.getPrescriptions().get("cable_fly").getRepsMax());
    }

    @Test
    public void programReplacementKeepsTheLineAndClearsTheLoad() {
        DayPlan day = new DayPlan();
        List<PlannedExercise> lines = new ArrayList<>();
        PlannedExercise line = new PlannedExercise("bench_press", 4);
        line.setRepsMin(3);
        line.setRepsMax(5);
        line.setWeight(80);
        lines.add(line);
        lines.add(new PlannedExercise("barbell_row", 3));
        day.setExercises(lines);

        SlotReplacement.Result result = SlotReplacement.inPlan(day, 0, ExerciseCatalog.byId("db_bench_press"));
        assertEquals(SlotReplacement.Outcome.REPLACED_IN_PLACE, result.outcome);
        assertEquals("db_bench_press", line.getExerciseId());
        assertEquals(4, line.getSets());
        assertEquals(3, line.getRepsMin());
        assertEquals(0, line.getWeight(), 1e-9);
        assertTrue(result.loadCleared);
        assertEquals(SlotReplacement.Outcome.ALREADY_PRESENT,
                SlotReplacement.inPlan(day, 0, ExerciseCatalog.byId("barbell_row")).outcome);
    }

    /** The cloud still has the replacement when it is taken back here. It must not return with the next sync. */
    @Test
    public void aReplacementTakenBackStaysTakenBackAfterASync() {
        Workout workout = session("bench_press");
        log(workout, "bench_press", 30, 8);
        SlotReplacement.inWorkout(workout, "bench_press", ExerciseCatalog.byId("db_bench_press"), null);
        Workout cloud = WorkoutMerge.merge(null, workout);
        assertTrue(SlotReplacement.isClosed(cloud, "bench_press"));

        assertTrue(SlotReplacement.undoInWorkout(workout, "db_bench_press", null));
        Workout merged = WorkoutMerge.merge(cloud, workout);
        assertFalse(SlotReplacement.isClosed(merged, "bench_press"));
        assertTrue(merged.getSubstitutions().isEmpty());
    }

    /** Taking the new exercise out of the workout is not an undo: the old one stays closed after a sync too. */
    @Test
    public void takingOutTheNewExerciseKeepsTheOldOneClosed() {
        Workout workout = session("bench_press");
        log(workout, "bench_press", 30, 8);
        SlotReplacement.inWorkout(workout, "bench_press", ExerciseCatalog.byId("db_bench_press"), null);
        Workout cloud = WorkoutMerge.merge(null, workout);
        workout.getExerciseOrder().remove("db_bench_press");
        assertTrue(SlotReplacement.isClosed(WorkoutMerge.merge(cloud, workout), "bench_press"));
    }

    @Test
    public void strengthRecordValidationNamesTheField() {
        long today = 20_000;
        assertNull(StrengthRecord.check(ExerciseCatalog.byId("bench_press"), StrengthRecord.Type.BEST_SET,
                100.0, 5, today, today));
        assertEquals(StrengthRecord.Problem.WEIGHT, StrengthRecord.check(ExerciseCatalog.byId("bench_press"),
                StrengthRecord.Type.BEST_SET, null, 5, today, today));
        assertEquals(StrengthRecord.Problem.REPS, StrengthRecord.check(ExerciseCatalog.byId("bench_press"),
                StrengthRecord.Type.BEST_SET, 100.0, 0, today, today));
        assertEquals(StrengthRecord.Problem.DATE, StrengthRecord.check(ExerciseCatalog.byId("bench_press"),
                StrengthRecord.Type.ACTUAL_ONE_REP_MAX, 120.0, 1, today + 1, today));
        // A body-weight exercise has reps and optional added load, never a 1RM or starting load.
        assertNull(StrengthRecord.check(ExerciseCatalog.byId("pull_up"), StrengthRecord.Type.BEST_SET,
                null, 12, today, today));
        assertEquals(StrengthRecord.Problem.TYPE, StrengthRecord.check(ExerciseCatalog.byId("pull_up"),
                StrengthRecord.Type.ACTUAL_ONE_REP_MAX, 20.0, 1, today, today));
    }
}
