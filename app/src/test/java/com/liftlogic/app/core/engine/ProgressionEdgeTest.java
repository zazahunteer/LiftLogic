package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.readiness.TrainingAdvice;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Broken, conflicting and light sessions must not break or lower the next target. */
public class ProgressionEdgeTest {

    private static final Gym GYM = TestData.fullGym();
    private static final Exercise BENCH = ExerciseCatalog.byId("bench_press");
    private final ProgressionEngine engine = new ProgressionEngine();

    private static Workout inConflict(Workout workout) {
        for (SetEntry set : workout.getSets()) {
            set.setSyncConflict(true);
        }
        return workout;
    }

    private static Workout light(Workout workout, String id) {
        workout.getReasons().put(id, Prescription.Reason.LIGHT_DAY.name());
        return workout;
    }

    private Prescription next(TrainingAdvice advice, Workout... history) {
        return engine.prescribe(BENCH, Arrays.asList(history), GYM, 3, advice);
    }

    @Test
    public void setsInConflictNeverGiveAnImpossibleTarget() {
        Workout broken = inConflict(TestData.workout(100, "bench_press", 80, 8, 2, 3));
        for (TrainingAdvice advice : new TrainingAdvice[]{null, easy(1), easy(0.9)}) {
            Prescription alone = next(advice, broken);
            assertTrue("reps " + alone.getReps(), alone.getReps() <= BENCH.getMaxReps());
            assertEquals("nothing is known yet", 0, alone.getWeight(), 0.001);
            Prescription after = next(advice, TestData.workout(98, "bench_press", 70, 8, 2, 3), broken);
            assertTrue("reps " + after.getReps(), after.getReps() <= BENCH.getMaxReps());
            assertTrue("weight " + after.getWeight(), after.getWeight() >= 60 && after.getWeight() <= 72.5);
        }
    }

    @Test
    public void theStrategiesThemselvesNeverAnswerWithoutSets() {
        List<SetEntry> none = Collections.emptyList();
        Prescription weighted = new DoubleProgression().next(BENCH, none, GYM, 3);
        assertEquals(Prescription.Reason.FIRST_TIME, weighted.getReason());
        assertEquals(0, weighted.getWeight(), 0.001);
        Exercise pullUp = ExerciseCatalog.byId("pull_up");
        assertEquals(pullUp.getMinReps(), new RepsProgression().next(pullUp, none, GYM, 3).getReps());
    }

    @Test
    public void aBarbellSetWithoutWeightIsNoResult() {
        Prescription first = next(null, TestData.workout(100, "bench_press", 0, 12, 2, 3));
        assertEquals(Prescription.Reason.FIRST_TIME, first.getReason());
        Prescription later = next(null, TestData.workout(98, "bench_press", 80, 10, 2, 3),
                TestData.workout(100, "bench_press", 0, 12, 2, 3));
        assertEquals(82.5, later.getWeight(), 0.001);
    }

    @Test
    public void aLightDayDoesNotLowerTheNextWorkout() {
        Workout normal = TestData.workout(96, "bench_press", 80, 8, 2, 3);
        Workout easy = light(TestData.workout(98, "bench_press", 70, 8, 3, 3), "bench_press");
        Prescription next = next(null, normal, easy);
        assertEquals(80, next.getWeight(), 0.001);
        assertEquals(9, next.getReps());
        // Two light days in a row are cut from the same base, not from each other.
        assertEquals(next(easy(0.9), normal).getWeight(), next(easy(0.9), normal, easy).getWeight(), 0.001);
    }

    @Test
    public void aLightDayWithTheFullWeightCounts() {
        Workout normal = TestData.workout(96, "bench_press", 80, 8, 2, 3);
        Workout strong = light(TestData.workout(98, "bench_press", 80, 10, 2, 2), "bench_press");
        assertEquals(82.5, next(null, normal, strong).getWeight(), 0.001);
        assertNotEquals("a light day is a start when there is nothing else", 0,
                next(null, light(TestData.workout(98, "bench_press", 60, 8, 2, 2), "bench_press")).getWeight(), 0.001);
    }

    @Test
    public void lightDaysAreNoLossOfStrength() {
        List<Workout> history = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            history.add(TestData.workout(100 + 4 * i, "bench_press", 60 + 2.5 * i, 8, 2, 3));
            history.add(light(TestData.workout(102 + 4 * i, "bench_press", 50, 8, 4, 2), "bench_press"));
        }
        assertEquals(Prescription.Reason.ADD_REPS, engine.prescribe(BENCH, history, GYM, 3, null).getReason());
        assertEquals(false, engine.isStuck(BENCH, history));
    }

    /** An advice that does not allow more and cuts the weight. */
    private static TrainingAdvice easy(double multiplier) {
        return ProgressionPropertiesTest.advice(multiplier, 0);
    }
}
