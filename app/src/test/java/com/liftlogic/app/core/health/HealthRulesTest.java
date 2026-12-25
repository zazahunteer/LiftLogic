package com.liftlogic.app.core.health;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.health.OtherActivity.Kind;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What is written to Health Connect, what is taken from it, and what the app may say about a connection. */
public class HealthRulesTest {
    private static final String OWN = "com.liftlogic.app";
    private static final String WATCH = "com.sec.android.app.shealth";
    private static final long START = 1_790_000_000_000L;
    private static final long HOUR = 3_600_000;

    private static Workout workout(String id, long start, int minutes) {
        Workout workout = new Workout();
        workout.setId(id);
        workout.setDateMillis(start);
        workout.setDurationSeconds(minutes * 60);
        workout.setFinished(true);
        workout.setPlanTitle("Upper A");
        workout.getSets().add(new SetEntry("bench_press", 60, 8, 2, start));
        return workout;
    }

    private static OtherActivity activity(String id, String origin, Kind kind, long start, int minutes) {
        return new OtherActivity(id, origin, kind, null, start, start + minutes * 60_000L);
    }

    private static Map<String, String> written(Workout... workouts) {
        Map<String, String> written = new HashMap<>();
        for (Workout workout : workouts) {
            written.put(workout.getId(), SharedWorkout.signature(workout));
        }
        return written;
    }

    @Test
    public void aWorkoutIsWrittenOnce() {
        Workout workout = workout("a", START, 50);
        List<Workout> all = Collections.singletonList(workout);
        assertEquals(all, SharedWorkout.changes(all, new HashMap<>(), START, true).write);
        assertTrue(SharedWorkout.changes(all, written(workout), START, true).isEmpty());
    }

    @Test
    public void workoutsFromBeforeTheSwitchAndUnfinishedOnesStayHere() {
        Workout old = workout("old", START - 48 * HOUR, 50);
        Workout running = workout("running", START, 0);
        running.setFinished(false);
        assertTrue(SharedWorkout.changes(Arrays.asList(old, running), new HashMap<>(), START, true).isEmpty());
    }

    @Test
    public void aCorrectedWorkoutIsWrittenAgain() {
        Workout workout = workout("a", START, 50);
        Map<String, String> before = written(workout);
        workout.setDurationSeconds(40 * 60);
        // Turning the switch off and on again moves the start; a workout that is already there still follows.
        SharedWorkout.Changes changes = SharedWorkout.changes(Collections.singletonList(workout), before,
                START + 48 * HOUR, true);
        assertEquals(Collections.singletonList(workout), changes.write);
        assertTrue(changes.delete.isEmpty());
    }

    @Test
    public void aDeletedWorkoutIsTakenAwayOnlyWhenTheWholeHistoryIsHere() {
        Map<String, String> before = written(workout("a", START, 50));
        assertEquals(Collections.singletonList("a"),
                SharedWorkout.changes(Collections.emptyList(), before, START, true).delete);
        assertTrue(SharedWorkout.changes(Collections.emptyList(), before, START, false).isEmpty());
    }

    @Test
    public void theMemoryOfWhatWasWrittenSurvivesARestart() {
        Workout workout = workout("a", START, 50);
        workout.setPlanTitle("Push\nday");
        Map<String, String> before = written(workout, workout("b", START + HOUR, 30));
        assertEquals(before, SharedWorkout.fromText(SharedWorkout.toText(before)));
        assertTrue(SharedWorkout.fromText(null).isEmpty());
        assertTrue(SharedWorkout.fromText("").isEmpty());
    }

    @Test
    public void aRecordAlwaysHasALength() {
        Workout workout = workout("a", START, 0);
        workout.setFinishedAtMillis(START);
        assertEquals(START + 60_000, SharedWorkout.end(workout));
        workout.setFinishedAtMillis(START + HOUR);
        assertEquals(START + HOUR, SharedWorkout.end(workout));
    }

    @Test
    public void ownRecordsAndTheSameGymVisitAreNotListed() {
        Workout gym = workout("a", START, 60);
        OtherActivity own = activity("1", OWN, Kind.STRENGTH, START, 60);
        OtherActivity sameVisit = activity("2", WATCH, Kind.STRENGTH, START + 5 * 60_000, 50);
        OtherActivity run = activity("3", WATCH, Kind.RUN, START + 3 * HOUR, 30);
        List<OtherActivity> shown = OtherActivity.toShow(Arrays.asList(own, sameVisit, run),
                Collections.singletonList(gym), OWN);
        assertEquals(Collections.singletonList(run), shown);
    }

    @Test
    public void oneRunFromTwoAppsIsListedOnce() {
        OtherActivity watch = activity("1", WATCH, Kind.RUN, START, 30);
        OtherActivity copy = activity("2", "com.other", Kind.RUN, START + 60_000, 29);
        OtherActivity later = activity("3", WATCH, Kind.RUN, START + 5 * HOUR, 20);
        assertEquals(Arrays.asList(later, watch),
                OtherActivity.toShow(Arrays.asList(watch, copy, later), Collections.emptyList(), OWN));
    }

    @Test
    public void thePulseComesFromOneWatchAndOnlyFromTheWorkout() {
        WorkoutPulse pulse = WorkoutPulse.of(Arrays.asList(
                new WorkoutPulse.Sample(WATCH, START - 1, 190),
                new WorkoutPulse.Sample(WATCH, START, 100),
                new WorkoutPulse.Sample(WATCH, START + 1000, 140),
                new WorkoutPulse.Sample(WATCH, START + 2000, 0),
                new WorkoutPulse.Sample("com.other", START + 1000, 170)), START, START + HOUR);
        assertEquals(WATCH, pulse.origin);
        assertEquals(120, pulse.average);
        assertEquals(140, pulse.highest);
    }

    @Test
    public void withoutValuesThereIsNoPulse() {
        assertNull(WorkoutPulse.of(Collections.emptyList(), START, START + HOUR));
        assertNull(WorkoutPulse.of(Collections.singletonList(new WorkoutPulse.Sample(WATCH, START - 5, 90)),
                START, START + HOUR));
    }

    @Test
    public void aPermissionAloneIsNotWorking() {
        assertEquals(ConnectionState.NEEDS_ANDROID_14, ConnectionState.of(false, true, 5));
        assertEquals(ConnectionState.NOT_CONNECTED, ConnectionState.of(true, false, 5));
        assertEquals(ConnectionState.WAITING, ConnectionState.of(true, true, 0));
        assertEquals(ConnectionState.WORKING, ConnectionState.of(true, true, START));
    }
}
