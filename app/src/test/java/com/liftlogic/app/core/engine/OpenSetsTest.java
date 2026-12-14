package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetDraft;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** The rows that wait for their tick on the workout screen. */
public class OpenSetsTest {
    private static final Gym GYM = TestData.fullGym();
    private static final Exercise BENCH = ExerciseCatalog.byId("bench_press");
    private static final Prescription TARGET =
            new Prescription("bench_press", 60, 8, 3, Prescription.Reason.AS_WRITTEN);

    private final List<SetDraft> open = new ArrayList<>();
    private final Workout workout = new Workout();

    private void log(String type, double weight, int reps) {
        SetEntry set = new SetEntry("bench_press", weight, reps, 2, 1000 + workout.getSets().size());
        set.setType(type);
        workout.getSets().add(set);
    }

    private double weight(SetDraft draft) {
        return OpenSets.weight(draft, workout, BENCH, TARGET, GYM);
    }

    private int reps(SetDraft draft) {
        return OpenSets.reps(draft, workout, BENCH, TARGET, GYM);
    }

    private static SetDraft added(String type) {
        SetDraft draft = new SetDraft();
        draft.setType(type);
        draft.setAdded(true);
        return draft;
    }

    @Test
    public void thereIsARowForEverySetThatIsLeft() {
        OpenSets.fit(open, 3);
        assertEquals(3, open.size());
        SetDraft first = open.get(0);
        OpenSets.done(open, first);
        OpenSets.fit(open, 2);
        assertEquals(2, open.size());
        assertTrue("the logged row is gone", !open.contains(first));
    }

    @Test
    public void aSmallerPlanTakesTheLastUntouchedRow() {
        OpenSets.fit(open, 3);
        SetDraft first = open.get(0);
        SetDraft changed = open.get(2);
        changed.setWeight(70.0);
        OpenSets.fit(open, 2);
        assertEquals(2, open.size());
        assertSame(first, open.get(0));
        assertSame("a number the user typed stays", changed, open.get(1));
        OpenSets.fit(open, 0);
        assertTrue(open.isEmpty());
    }

    @Test
    public void anAddedSetStaysAfterThePlanIsDone() {
        OpenSets.fit(open, 1);
        open.add(added(SetEntry.TYPE_WORK));
        OpenSets.done(open, open.get(0));
        OpenSets.fit(open, 0);
        assertEquals(1, open.size());
    }

    /** One set of the plan is left and one was added. Whichever is ticked first, one more waits. */
    @Test
    public void theOrderOfTheTicksDoesNotLoseTheAddedSet() {
        OpenSets.fit(open, 1);
        SetDraft extra = added(SetEntry.TYPE_WORK);
        open.add(extra);
        OpenSets.done(open, extra);
        OpenSets.fit(open, 0);
        assertEquals(1, open.size());
    }

    @Test
    public void aWarmUpRowDoesNotTakeThePlaceOfAPlannedSet() {
        OpenSets.fit(open, 3);
        open.get(0).setType(SetEntry.TYPE_WARMUP);
        OpenSets.fit(open, 3);
        assertEquals(4, open.size());
        OpenSets.done(open, open.get(0));
        OpenSets.fit(open, 3);
        assertEquals(3, open.size());
    }

    @Test
    public void theFirstRowHasTheTargetAndTheNextOnesTheLastSet() {
        SetDraft draft = new SetDraft();
        assertEquals(60, weight(draft), 0.001);
        assertEquals(8, reps(draft));
        log(SetEntry.TYPE_WARMUP, 30, 10);
        assertEquals("a warm-up is no measure", 60, weight(draft), 0.001);
        log(SetEntry.TYPE_WORK, 62.5, 7);
        log(SetEntry.TYPE_DROP, 50, 12);
        assertEquals(62.5, weight(draft), 0.001);
        assertEquals(7, reps(draft));
    }

    @Test
    public void aNumberTheUserTypedIsNeverReplaced() {
        SetDraft draft = new SetDraft();
        draft.setWeight(65.0);
        log(SetEntry.TYPE_WORK, 62.5, 7);
        assertEquals(65, weight(draft), 0.001);
        assertEquals("the other one still follows", 7, reps(draft));
        draft.setType(SetEntry.TYPE_WARMUP);
        assertEquals(65, weight(draft), 0.001);
    }

    @Test
    public void theKindOfTheSetChangesTheSuggestion() {
        List<WarmUpLadder.Step> steps = OpenSets.warmUps(workout, BENCH, TARGET, GYM);
        SetDraft warmUp = added(SetEntry.TYPE_WARMUP);
        assertEquals(steps.get(0).weight, weight(warmUp), 0.001);
        assertEquals(steps.get(0).reps, reps(warmUp));
        log(SetEntry.TYPE_WARMUP, steps.get(0).weight, steps.get(0).reps);
        assertEquals("the next step", steps.get(1).weight, weight(warmUp), 0.001);

        assertEquals("a drop set is about a fifth lighter", 47.5, weight(added(SetEntry.TYPE_DROP)), 0.001);
        assertEquals(60, weight(added(SetEntry.TYPE_FAILURE)), 0.001);
    }

    @Test
    public void anUnknownWeightStaysZero() {
        Prescription first = new Prescription("bench_press", 0, 8, 3, Prescription.Reason.FIRST_TIME);
        for (String type : new String[]{SetEntry.TYPE_WORK, SetEntry.TYPE_WARMUP, SetEntry.TYPE_DROP}) {
            SetDraft draft = added(type);
            assertEquals(type, 0, OpenSets.weight(draft, workout, BENCH, first, GYM), 0.001);
        }
    }

    @Test
    public void aRowIsTheSameAfterItWasSavedOnThePhone() {
        SetDraft draft = new SetDraft();
        draft.setReps(9);
        draft.setRir(1);
        SetDraft read = new Gson().fromJson(new Gson().toJson(draft), SetDraft.class);
        assertEquals(draft.getId(), read.getId());
        assertEquals(Integer.valueOf(9), read.getReps());
        assertEquals(1, read.getRir());
        assertEquals("no weight means the suggestion", null, read.getWeight());
    }
}
