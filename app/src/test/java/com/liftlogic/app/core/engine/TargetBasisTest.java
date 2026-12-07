package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The numbers behind "+2.5 kg: last time every set reached 10" must be the ones the engine used. */
public class TargetBasisTest {
    private static final long DAY = 86_400_000L;
    private final Exercise bench = ExerciseCatalog.byId("bench_press");
    private final Gym gym = Gym.conventional(null, false);
    private final ProgressionEngine engine = new ProgressionEngine();

    private Workout session(int day, double weight, int... reps) {
        Workout workout = new Workout();
        workout.setId("day" + day);
        workout.setDateMillis(day * DAY);
        for (int count : reps) {
            workout.getSets().add(new SetEntry(bench.getId(), weight, count, 2, day * DAY));
        }
        return workout;
    }

    private Prescription target(int min, int max, List<Workout> history) {
        PlannedExercise line = new PlannedExercise(bench.getId(), 3);
        line.setRepsMin(min);
        line.setRepsMax(max);
        return engine.prescribe(bench, line, false, history, gym, null);
    }

    @Test
    public void increaseTellsTheStepAndTheReps() {
        List<Workout> history = Arrays.asList(session(1, 77.5, 8, 8, 8), session(8, 80, 10, 10, 10));
        Prescription target = target(8, 10, history);
        TargetBasis basis = TargetBasis.of(bench, target, history);
        assertEquals(Prescription.Reason.INCREASE_WEIGHT, target.getReason());
        assertEquals(80, basis.weight, 0);
        assertEquals(target.getWeight() - 80, basis.change, 1e-9);
        assertTrue(basis.change > 0);
        assertEquals(Arrays.asList(10, 10, 10), basis.reps);
        assertTrue(basis.reachedTop());
    }

    @Test
    public void onlyTheHeaviestSetsAreShown() {
        Workout last = session(3, 80, 9, 8);
        last.getSets().add(new SetEntry(bench.getId(), 60, 15, 2, 3 * DAY));
        List<Workout> history = Arrays.asList(last);
        TargetBasis basis = TargetBasis.of(bench, target(8, 10, history), history);
        assertEquals(Arrays.asList(9, 8), basis.reps);
        assertEquals(0, basis.change, 0);
        assertFalse(basis.reachedTop());
    }

    /** The heavy day three days ago is not what a volume day is compared to. */
    @Test
    public void theComparedSessionHasTheSameRepRange() {
        List<Workout> history = Arrays.asList(session(1, 70, 12, 12, 12), session(4, 100, 4, 4, 4));
        TargetBasis basis = TargetBasis.of(bench, target(12, 15, history), history);
        assertEquals(70, basis.weight, 0);
        assertEquals(DAY, basis.dateMillis);
    }

    @Test
    public void nothingToCompareWith() {
        List<Workout> history = new ArrayList<>();
        assertNull(TargetBasis.of(bench, target(8, 10, history), history));
        history.add(session(1, 100, 3, 3, 3));
        Prescription estimate = target(12, 15, history);
        assertEquals(Prescription.Reason.ESTIMATED_START, estimate.getReason());
        assertNull(TargetBasis.of(bench, estimate, history));
    }

    @Test
    public void aTargetSavedByAnOldVersionHasNoRange() {
        List<Workout> history = Arrays.asList(session(1, 80, 9, 9, 9));
        Prescription old = new Prescription(bench.getId(), 80, 10, 3, Prescription.Reason.ADD_REPS);
        assertEquals(80, TargetBasis.of(bench, old, history).weight, 0);
    }
}
