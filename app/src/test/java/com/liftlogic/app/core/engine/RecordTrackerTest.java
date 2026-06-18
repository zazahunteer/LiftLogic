package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;

import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/** What counts as a new best. "Reps left" is optional, so most sets are saved without it. */
public class RecordTrackerTest {

    private static final String SQUAT = "squat";

    private static int nextId;
    private final List<String> events = new ArrayList<>();

    private RecordTracker tracker(Workout... history) {
        List<Workout> all = new ArrayList<>();
        Collections.addAll(all, history);
        RecordTracker tracker = new RecordTracker(all);
        tracker.setListener((exercise, oldBest, newBest) -> events.add(exercise));
        return tracker;
    }

    private static SetEntry set(double weight, int reps, Integer left) {
        SetEntry set = new SetEntry(SQUAT, weight, reps, left == null ? 0 : left, 0);
        set.setEffortRecorded(left != null);
        return set;
    }

    private static Workout workout(SetEntry... sets) {
        Workout workout = new Workout();
        workout.setId("workout-" + nextId++);
        workout.setEpochDay(100);
        workout.setFinished(true);
        Collections.addAll(workout.getSets(), sets);
        return workout;
    }

    @Test
    public void theHeaviestSetIsARecordWithoutRepsLeft() {
        tracker(workout(set(117.5, 5, 2))).onSetLogged(set(120, 5, null));
        assertEquals(1, events.size());
    }

    @Test
    public void oneMoreRepWithTheSameWeightIsARecordWithoutRepsLeft() {
        tracker(workout(set(100, 5, 3))).onSetLogged(set(100, 6, null));
        assertEquals(1, events.size());
    }

    @Test
    public void aLighterSetIsNoRecordOnlyBecauseItHasRepsLeft() {
        tracker(workout(set(82.5, 8, null))).onSetLogged(set(80, 8, 2));
        assertEquals(0, events.size());
    }

    @Test
    public void repsLeftStillCountWhenEverySetHasThem() {
        tracker(workout(set(80, 8, 1))).onSetLogged(set(80, 8, 3));
        assertEquals(1, events.size());
    }

    @Test
    public void aSetInConflictIsNotTheBest() {
        SetEntry unclear = set(200, 5, null);
        unclear.setSyncConflict(true);
        tracker(workout(set(100, 5, null), unclear)).onSetLogged(set(105, 5, null));
        assertEquals(1, events.size());
    }

    @Test
    public void aMistakeThatWasUndoneDoesNotHideTheNextRecord() {
        Workout past = workout(set(100, 5, null));
        SetEntry mistake = set(200, 5, null);
        Workout now = workout(mistake);
        assertEquals(Collections.singleton(mistake.getId()), RecordTracker.recordsOf(now, Arrays.asList(now, past)));

        SetEntry real = set(105, 5, null);
        now.getSets().clear();
        now.getSets().add(real);
        assertEquals(Collections.singleton(real.getId()), RecordTracker.recordsOf(now, Arrays.asList(now, past)));
    }

    @Test
    public void everySetThatBeatsAllBeforeItKeepsItsMark() {
        SetEntry first = set(105, 5, null);
        SetEntry same = set(105, 5, null);
        SetEntry second = set(110, 5, null);
        Workout now = workout(first, same, second);
        assertEquals(new HashSet<>(Arrays.asList(first.getId(), second.getId())),
                RecordTracker.recordsOf(now, Arrays.asList(now, workout(set(100, 5, null)))));
    }

    @Test
    public void aSetInConflictGetsNoMark() {
        SetEntry unclear = set(200, 5, null);
        unclear.setSyncConflict(true);
        Workout now = workout(unclear);
        assertEquals(Collections.emptySet(), RecordTracker.recordsOf(now, Arrays.asList(now, workout(set(100, 5, null)))));
    }

    @Test
    public void theFirstSetEverIsNoRecord() {
        tracker().onSetLogged(set(60, 5, null));
        assertEquals(0, events.size());
    }
}
