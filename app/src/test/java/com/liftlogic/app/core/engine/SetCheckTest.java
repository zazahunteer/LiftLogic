package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The look at a set before it is saved: a slip of the finger must not become a result. */
public class SetCheckTest {

    private static final Exercise BENCH = ExerciseCatalog.byId("bench_press");
    private static final String WORK = SetEntry.TYPE_WORK;

    private static SetCheck.Result check(Exercise exercise, String type, double weight, List<Workout> history,
                                         Workout today, double target) {
        return SetCheck.of(exercise, type, weight, history, today, null, target);
    }

    private static List<Workout> usual(double weight) {
        return Collections.singletonList(TestData.workout(90, "bench_press", weight, 8, 2, 3));
    }

    @Test
    public void aWeightedSetNeedsAWeight() {
        assertEquals(SetCheck.Kind.NO_WEIGHT, check(BENCH, WORK, 0, usual(80), new Workout(), 80).kind);
        assertEquals(SetCheck.Kind.FINE,
                check(ExerciseCatalog.byId("pull_up"), WORK, 0, usual(80), new Workout(), 0).kind);
    }

    @Test
    public void aWeightFarFromTheUsualIsAskedAbout() {
        SetCheck.Result heavy = check(BENCH, WORK, 800, usual(80), new Workout(), 82.5);
        assertEquals(SetCheck.Kind.UNUSUAL, heavy.kind);
        assertEquals(80, heavy.usual, 0.001);
        assertEquals("8 reps at 80 kilos the wrong way round",
                SetCheck.Kind.UNUSUAL, check(BENCH, WORK, 8, usual(80), new Workout(), 82.5).kind);
        assertEquals(SetCheck.Kind.FINE, check(BENCH, WORK, 160, usual(80), new Workout(), 82.5).kind);
        assertEquals(SetCheck.Kind.FINE, check(BENCH, WORK, 40, usual(80), new Workout(), 80).kind);
    }

    @Test
    public void aWarmUpOrADropSetMayBeLight() {
        for (String type : new String[]{SetEntry.TYPE_WARMUP, SetEntry.TYPE_DROP}) {
            assertEquals(SetCheck.Kind.FINE, check(BENCH, type, 20, usual(80), new Workout(), 80).kind);
            assertEquals(SetCheck.Kind.UNUSUAL, check(BENCH, type, 200, usual(80), new Workout(), 80).kind);
        }
    }

    @Test
    public void anAnswerIsNotAskedForTwice() {
        // The first set of 30 kg was confirmed, so the second one is no surprise.
        Workout today = TestData.workout(100, "bench_press", 30, 12, 2, 1);
        assertEquals(SetCheck.Kind.FINE, check(BENCH, WORK, 30, usual(80), today, 80).kind);
        // The set that is being edited does not confirm itself.
        assertEquals(SetCheck.Kind.UNUSUAL, SetCheck.of(BENCH, WORK, 30, usual(80), today,
                today.getSets().get(0), 80).kind);
    }

    @Test
    public void withoutHistoryTheTargetIsTheMeasure() {
        List<Workout> none = new ArrayList<>();
        assertEquals(SetCheck.Kind.FINE, check(BENCH, WORK, 100, none, new Workout(), 0).kind);
        assertEquals(SetCheck.Kind.UNUSUAL, check(BENCH, WORK, 100, none, new Workout(), 40).kind);
        // Only a finished, usable result is a measure: the 0 kg of an older version is not.
        assertEquals(SetCheck.Kind.FINE, check(BENCH, WORK, 100, usual(0), new Workout(), 0).kind);
    }
}
