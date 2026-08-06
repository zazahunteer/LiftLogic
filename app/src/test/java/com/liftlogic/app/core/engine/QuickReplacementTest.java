package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class QuickReplacementTest {
    private final Workout workout = new Workout();
    private final List<Workout> history = new ArrayList<>();

    @Before
    public void benchDay() {
        slot("bench_press", 100);
        slot("squat", 120);
    }

    private void slot(String id, double weight) {
        PlannedExercise line = new PlannedExercise(id, 3);
        line.setWeight(weight);
        line.setRepsMin(6);
        line.setRepsMax(8);
        line.setRangeMin(5);
        line.setRangeMax(8);
        line.setRir(2);
        workout.getExerciseOrder().add(id);
        workout.getPrescriptions().put(id, line);
    }

    private QuickReplacement quick() {
        return new QuickReplacement(history, TestData.fullGym(), false, null);
    }

    private Prescription targetOf(String replacement) {
        for (QuickReplacement.Option option : quick().options(workout, ExerciseCatalog.byId("bench_press"),
                Collections.emptySet(), 50)) {
            if (option.exercise.getId().equals(replacement)) {
                return option.target;
            }
        }
        throw new AssertionError(replacement + " is not offered");
    }

    @Test
    public void theFirstOffersUseOtherEquipmentForTheSameMovement() {
        List<QuickReplacement.Option> options = quick().options(workout, ExerciseCatalog.byId("bench_press"),
                Arrays.asList("db_bench_press"), 3);
        assertEquals(3, options.size());
        for (QuickReplacement.Option option : options) {
            assertNotEquals(Equipment.BARBELL, option.exercise.getEquipment());
            assertNotEquals("db_bench_press", option.exercise.getId());
        }
    }

    @Test
    public void theOwnWeightComesBeforeAnyGuess() {
        history.add(TestData.workout(100, "db_bench_press", 34, 6, 2, 3));
        Prescription target = targetOf("db_bench_press");
        assertTrue(target.getWeight() >= 34);
        assertNotEquals(Prescription.Reason.SIMILAR_START, target.getReason());
    }

    @Test
    public void theFirstTimeIsCarefulOnPurpose() {
        Prescription target = targetOf("db_bench_press");
        assertEquals(Prescription.Reason.SIMILAR_START, target.getReason());
        // A 100 kg bench usually means dumbbells of about 36-40 kg each.
        assertTrue("got " + target.getWeight(), target.getWeight() >= 24 && target.getWeight() <= 32);
    }

    @Test
    public void aMachineGetsNoInventedNumber() {
        assertEquals(0, targetOf("machine_chest_press").getWeight(), 0);
    }

    @Test
    public void replacingWritesTheWeightAndUndoTakesItBack() {
        PlannedExercise original = workout.getPrescriptions().get("bench_press");
        assertTrue(quick().apply(workout, ExerciseCatalog.byId("bench_press"),
                ExerciseCatalog.byId("db_bench_press")).changed());
        PlannedExercise line = workout.getPrescriptions().get("db_bench_press");
        assertEquals(targetWeight(), line.getWeight(), 0);
        assertEquals("SIMILAR_START", workout.reasonOf("db_bench_press"));
        assertEquals(Arrays.asList("db_bench_press", "squat"), workout.getExerciseOrder());
        assertTrue(SlotReplacement.undoInWorkout(workout, "db_bench_press", original));
        assertEquals(100, workout.getPrescriptions().get("bench_press").getWeight(), 0);
    }

    private double targetWeight() {
        Workout fresh = new Workout();
        fresh.getExerciseOrder().add("bench_press");
        PlannedExercise line = new PlannedExercise("bench_press", 3);
        line.setWeight(100);
        line.setRepsMin(6);
        line.setRepsMax(8);
        line.setRangeMin(5);
        line.setRangeMax(8);
        line.setRir(2);
        fresh.getPrescriptions().put("bench_press", line);
        return quick().options(fresh, ExerciseCatalog.byId("bench_press"), Collections.emptySet(), 50).stream()
                .filter(option -> option.exercise.getId().equals("db_bench_press")).findFirst().get().target.getWeight();
    }

    @Test
    public void setsThatAreLoggedStayWithTheOldExercise() {
        workout.getSets().add(new SetEntry("bench_press", 100, 6, 2, 1));
        quick().apply(workout, ExerciseCatalog.byId("bench_press"), ExerciseCatalog.byId("db_bench_press"));
        assertEquals(1, workout.setsOf("bench_press").size());
        assertEquals(2, workout.getPrescriptions().get("db_bench_press").getSets());
    }

    @Test
    public void laterMovesItToTheEndAndOutOfItsSuperset() {
        slot("db_curl", 12);
        Supersets.link(workout, "bench_press");
        QuickReplacement.doLater(workout, "bench_press");
        assertEquals(Arrays.asList("squat", "db_curl", "bench_press"), workout.getExerciseOrder());
        assertEquals(0, workout.getPrescriptions().get("squat").getSupersetGroup());
        assertFalse(Supersets.goesOn(workout, "squat"));
    }
}
