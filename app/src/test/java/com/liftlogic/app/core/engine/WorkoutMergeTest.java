package com.liftlogic.app.core.engine;

import static org.junit.Assert.*;

import com.google.gson.Gson;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.SetRevision;
import com.liftlogic.app.core.model.Workout;
import org.junit.Test;

import java.util.Arrays;

public class WorkoutMergeTest {
    private static final Gson JSON = new Gson();

    private Workout base() {
        Workout w = new Workout();
        w.setId("session");
        SetEntry set = new SetEntry("squat", 20, 5, 2, 1);
        set.setId("first");
        w.getSets().add(set);
        WorkoutMerge.normalize(w);
        return w;
    }

    private Workout copy(Workout w) {
        return JSON.fromJson(JSON.toJson(w), Workout.class);
    }

    @Test
    public void independentOfflineAdditionsAreUnionedOnce() {
        Workout a = base(), b = copy(a);
        SetEntry x = new SetEntry("squat", 25, 5, 2, 2);
        x.setId("second");
        SetLedger.addOnce(a, x);
        SetEntry y = new SetEntry("squat", 30, 5, 2, 3);
        y.setId("third");
        SetLedger.addOnce(b, y);
        Workout result = WorkoutMerge.merge(a, b);
        assertEquals(3, result.getSets().size());
        assertEquals(3, WorkoutMerge.merge(result, b).getSets().size());
    }

    @Test
    public void staleSnapshotCannotRevertANewerEdit() {
        Workout original = base(), edited = copy(original);
        WorkoutMerge.edited(edited.getSets().get(0));
        edited.getSets().get(0).setReps(8);
        Workout result = WorkoutMerge.merge(edited, original);
        assertEquals(8, result.getSets().get(0).getReps());
        assertFalse(result.getSets().get(0).isSyncConflict());
    }

    @Test
    public void concurrentEditsRetainBothValuesForExplicitReview() {
        Workout a = base(), b = copy(a);
        WorkoutMerge.edited(a.getSets().get(0));
        a.getSets().get(0).setWeight(25);
        WorkoutMerge.edited(b.getSets().get(0));
        b.getSets().get(0).setWeight(30);
        Workout result = WorkoutMerge.merge(a, b);
        assertEquals(1, result.getSets().size());
        SetEntry set = result.getSets().get(0);
        assertTrue(set.isSyncConflict());
        boolean kept = false;
        for (SetRevision revision : set.getPreviousValues()) {
            kept |= revision.weight == 25;
        }
        assertTrue(kept);
        WorkoutMerge.edited(set);
        set.setWeight(25);
        set.setSyncConflict(false);
        Workout resolved = WorkoutMerge.merge(a, result);
        assertFalse(resolved.getSets().get(0).isSyncConflict());
        assertEquals(25, resolved.getSets().get(0).getWeight(), 0);
    }

    @Test
    public void deletionSurvivesOlderQueuedWrites() {
        Workout remote = base(), removed = copy(remote);
        WorkoutMerge.remove(removed, removed.getSets().get(0));
        Workout result = WorkoutMerge.merge(remote, removed);
        assertTrue(result.getSets().isEmpty());
        assertTrue(WorkoutMerge.merge(result, remote).getSets().isEmpty());
    }

    /** The deletion may already be in the cloud, so an undone one has to survive every later merge. */
    @Test
    public void anUndoneDeletionStaysUndone() {
        Workout phone = base();
        phone.getSets().add(new SetEntry("squat", 30, 5, 2, phone.getSets().get(0).getTimeMillis() + 1000));
        WorkoutMerge.normalize(phone);
        SetEntry first = phone.getSets().get(0);
        WorkoutMerge.remove(phone, first);
        Workout cloud = copy(phone);

        WorkoutMerge.restore(phone, first);
        WorkoutMerge.restore(phone, first);
        for (Workout result : Arrays.asList(phone, WorkoutMerge.merge(cloud, phone), WorkoutMerge.merge(phone, cloud))) {
            assertEquals(2, result.getSets().size());
            assertEquals("back in its place", 20, result.getSets().get(0).getWeight(), 0);
            assertEquals(30, result.getSets().get(1).getWeight(), 0);
        }
    }

    @Test
    public void legacyIdentifiersRemainStableWithoutChangingPerformance() {
        Workout a = base();
        a.getSets().get(0).setId(null);
        a.getSets().get(0).setVersionId(null);
        Workout b = copy(a);
        WorkoutMerge.normalize(a);
        WorkoutMerge.normalize(b);
        assertEquals(a.getSets().get(0).getId(), b.getSets().get(0).getId());
        assertEquals(20, a.getSets().get(0).getWeight(), 0);
        assertEquals(1, WorkoutMerge.merge(a, b).getSets().size());
    }

    @Test
    public void completedSessionCannotBeReopenedByAnOlderWrite() {
        Workout completed = base(), stale = copy(completed);
        completed.setFinished(true);
        assertTrue(WorkoutMerge.merge(completed, stale).isFinished());
    }
}
