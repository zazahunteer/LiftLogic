package com.liftlogic.app.core.insight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Lift comparisons stay like with like: one exact variant, one rep basis,
 * completed working sets of finished workouts only.
 */
public class LiftComparisonTest {

    @Test
    public void exactVariantAndRepBasis() {
        List<Workout> workouts = new ArrayList<>();
        workouts.add(TestData.workout(100, "bench_press", 80, 5, 1, 3));
        workouts.add(TestData.workout(107, "bench_press", 81, 5, 1, 3));
        workouts.add(TestData.workout(114, "bench_press", 82.5, 5, 1, 3));
        // An incline press and a heavier triple never enter the flat-bench five-rep comparison.
        workouts.add(TestData.workout(115, "incline_bench_press", 90, 5, 1, 3));
        Workout triple = TestData.workout(116, "bench_press", 90, 3, 1, 1);
        workouts.add(triple);
        LiftComparison lift = LiftComparison.of(workouts, "bench_press");
        assertEquals(5, lift.repBasis);
        assertEquals(80, lift.earlier.kg, 0);
        assertEquals(82.5, lift.latest.kg, 0);
        assertEquals(2.5, lift.change(), 1e-9);
        assertEquals(3, lift.comparableSessions);
        assertEquals(4, lift.sessions);
    }

    @Test
    public void unfinishedWarmUpsAndConflictsDoNotCount() {
        List<Workout> workouts = new ArrayList<>();
        workouts.add(TestData.workout(100, "squat", 100, 5, 1, 2));
        Workout open = TestData.workout(110, "squat", 140, 5, 1, 2);
        open.setFinished(false);
        workouts.add(open);
        Workout odd = TestData.workout(111, "squat", 102.5, 5, 1, 1);
        SetEntry warmUp = new SetEntry("squat", 150, 5, 5, 0);
        warmUp.setType(SetEntry.TYPE_WARMUP);
        odd.getSets().add(warmUp);
        SetEntry conflict = new SetEntry("squat", 160, 5, 1, 0);
        conflict.setSyncConflict(true);
        odd.getSets().add(conflict);
        workouts.add(odd);
        LiftComparison lift = LiftComparison.of(workouts, "squat");
        assertEquals(102.5, lift.latest.kg, 0);
        assertEquals(2.5, lift.change(), 1e-9);
    }

    @Test
    public void oneSessionGivesNoChange() {
        List<Workout> workouts = new ArrayList<>();
        workouts.add(TestData.workout(100, "deadlift", 140, 5, 1, 1));
        LiftComparison lift = LiftComparison.of(workouts, "deadlift");
        assertNull(lift.change());
        assertEquals(1, lift.comparableSessions);
        assertNull(LiftComparison.of(workouts, "bench_press"));
        assertTrue(LiftComparison.of(new ArrayList<Workout>(), "x") == null);
    }
}
