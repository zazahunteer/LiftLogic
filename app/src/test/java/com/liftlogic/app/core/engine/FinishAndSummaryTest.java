package com.liftlogic.app.core.engine;

import com.google.gson.Gson;
import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Finish happens once per session, and the per-exercise summary on the Plan statistics
 * route compares only like with like. Fixed days and UTC, so no test depends on today.
 */
public class FinishAndSummaryTest {
    private static final ZoneId UTC = ZoneOffset.UTC;
    private static final long DAY = 20_000;
    private static final Gson JSON = new Gson();

    private static Workout open(long day) {
        Workout workout = new Workout();
        workout.setId("open" + day);
        workout.setEpochDay(day);
        workout.setDateMillis(day * TestData.DAY_MILLIS + 3_600_000L);
        return workout;
    }

    private static SetEntry set(String exercise, double kg, int reps, long time) {
        SetEntry set = new SetEntry(exercise, kg, reps, 2, time);
        set.setId(exercise + kg + "x" + reps + "@" + time);
        return set;
    }

    @Test
    public void finishingTwiceKeepsTheFirstCompletion() {
        Workout workout = open(DAY);
        // A set in the middle: without one, a wait of 30 minutes is a pause and not training.
        workout.getSets().add(set("bench_press", 60, 8, workout.getDateMillis() + 900_000L));
        long first = workout.getDateMillis() + 1_800_000L;
        assertTrue(WorkoutCompletion.canFinish(workout));
        assertTrue(WorkoutCompletion.complete(workout, first));
        assertFalse(WorkoutCompletion.canFinish(workout));
        assertFalse("a second tap or retry changes nothing", WorkoutCompletion.complete(workout, first + 60_000));
        assertEquals(first, workout.getFinishedAtMillis());
        assertEquals(1800, workout.getDurationSeconds());
    }

    @Test
    public void emptySessionCannotBeFinished() {
        assertFalse(WorkoutCompletion.canFinish(open(DAY)));
        assertFalse(WorkoutCompletion.canFinish(null));
    }

    @Test
    public void failedSaveRevertsToAnOpenSessionWithItsSets() {
        Workout workout = open(DAY);
        workout.getSets().add(set("bench_press", 60, 8, 1));
        WorkoutCompletion.complete(workout, workout.getDateMillis() + 1000);
        WorkoutCompletion.revert(workout, 0);
        assertFalse(workout.isFinished());
        assertEquals(0, workout.getFinishedAtMillis());
        assertEquals(1, workout.getSets().size());
        assertTrue(WorkoutCompletion.canFinish(workout));
    }

    @Test
    public void replayedSyncKeepsOneCompletionTimeAndCountsSetsOnce() {
        Workout local = open(DAY);
        local.getSets().add(set("bench_press", 60, 8, 1));
        local.getSets().add(set("bench_press", 65, 8, 2));
        WorkoutMerge.normalize(local);
        Workout remoteOpen = JSON.fromJson(JSON.toJson(local), Workout.class);
        WorkoutCompletion.complete(local, 5_000);
        Workout merged = WorkoutMerge.merge(remoteOpen, local);
        Workout again = WorkoutMerge.merge(merged, local);
        assertTrue(again.isFinished());
        assertEquals(5_000, again.getFinishedAtMillis());
        assertEquals(2, again.getSets().size());
        // The brief's reconciliation: 60 x 8 + 65 x 8 = 1,000 kg and two working sets, once.
        ProgressAnalytics.Tonnage tonnage = ProgressAnalytics.tonnage(Collections.singletonList(again));
        assertEquals(1000, tonnage.kilograms, 0.001);
        assertEquals(2, tonnage.sets);
    }

    @Test
    public void earlierCompletionTimeWinsWhenTwoDevicesFinish() {
        Workout a = open(DAY);
        a.getSets().add(set("squat", 100, 5, 1));
        Workout b = JSON.fromJson(JSON.toJson(a), Workout.class);
        WorkoutCompletion.complete(a, 9_000);
        WorkoutCompletion.complete(b, 7_000);
        assertEquals(7_000, WorkoutMerge.merge(a, b).getFinishedAtMillis());
        assertEquals(7_000, WorkoutMerge.merge(b, a).getFinishedAtMillis());
    }

    private static Workout done(long day, String id, SetEntry... sets) {
        Workout workout = open(day);
        workout.setId(id);
        workout.setFinished(true);
        workout.getSets().addAll(Arrays.asList(sets));
        return workout;
    }

    @Test
    public void noSessionsGivesAnEmptySummary() {
        ExerciseSummary summary = ExerciseSummary.of(new ArrayList<>(), "bench_press", true, DAY - 30, DAY, UTC);
        assertEquals(ExerciseSummary.State.NONE, summary.state);
        assertEquals(0, summary.sessions);
        assertNull(summary.latestTop);
    }

    @Test
    public void oneSessionIsAFirstResultWithoutChange() {
        List<Workout> all = Collections.singletonList(done(DAY, "a", set("bench_press", 60, 8, 1)));
        ExerciseSummary summary = ExerciseSummary.of(all, "bench_press", true, DAY - 30, DAY, UTC);
        assertEquals(ExerciseSummary.State.FIRST, summary.state);
        assertEquals(1, summary.sessions);
        assertEquals(60, summary.latestTop.getWeight(), 0);
        assertNull(summary.previousTop);
    }

    @Test
    public void sameRepsOnTwoDaysGivesALoadChange() {
        List<Workout> all = Arrays.asList(
                done(DAY - 7, "a", set("bench_press", 60, 8, 1)),
                done(DAY, "b", set("bench_press", 65, 8, 2)));
        ExerciseSummary summary = ExerciseSummary.of(all, "bench_press", true, DAY - 30, DAY, UTC);
        assertEquals(ExerciseSummary.State.COMPARED, summary.state);
        assertEquals(2, summary.sessions);
        assertEquals(5, summary.change, 0.0001);
        assertEquals(8, summary.latestTop.getReps());
        assertEquals(DAY - 7, summary.previousDay);
        assertEquals("b", summary.latestWorkout.getId());
    }

    @Test
    public void differentRepsAreNotTurnedIntoAnImprovement() {
        List<Workout> all = Arrays.asList(
                done(DAY - 7, "a", set("bench_press", 60, 10, 1)),
                done(DAY, "b", set("bench_press", 70, 3, 2)));
        ExerciseSummary summary = ExerciseSummary.of(all, "bench_press", true, DAY - 30, DAY, UTC);
        assertEquals(ExerciseSummary.State.NOT_COMPARABLE, summary.state);
        assertEquals(2, summary.sessions);
        assertEquals(70, summary.best.getWeight(), 0);
    }

    @Test
    public void comparisonSkipsBackToTheLastSessionWithTheSameReps() {
        List<Workout> all = Arrays.asList(
                done(DAY - 14, "a", set("bench_press", 55, 8, 1)),
                done(DAY - 7, "b", set("bench_press", 70, 3, 2)),
                done(DAY, "c", set("bench_press", 62.5, 8, 3)));
        ExerciseSummary summary = ExerciseSummary.of(all, "bench_press", true, DAY - 30, DAY, UTC);
        assertEquals(ExerciseSummary.State.COMPARED, summary.state);
        assertEquals(7.5, summary.change, 0.0001);
        assertEquals("a", summary.previousWorkout.getId());
    }

    @Test
    public void otherVariantsWarmUpsOpenSessionsAndOtherPeriodsDoNotCount() {
        SetEntry warmUp = set("bench_press", 100, 8, 1);
        warmUp.setType(SetEntry.TYPE_WARMUP);
        Workout unfinished = done(DAY, "open", set("bench_press", 120, 8, 5));
        unfinished.setFinished(false);
        List<Workout> all = Arrays.asList(
                done(DAY - 90, "old", set("bench_press", 40, 8, 0)),
                done(DAY - 7, "a", warmUp, set("bench_press", 60, 8, 2)),
                done(DAY - 3, "dumbbell", set("db_bench_press", 30, 8, 3)),
                done(DAY - 1, "b", set("bench_press", 65, 8, 4)),
                unfinished);
        ExerciseSummary summary = ExerciseSummary.of(all, "bench_press", true, DAY - 30, DAY, UTC);
        assertEquals(2, summary.sessions);
        assertEquals(65, summary.latestTop.getWeight(), 0);
        assertEquals(5, summary.change, 0.0001);
        assertEquals(65, summary.best.getWeight(), 0);
    }

    @Test
    public void replacementKeepsOriginalAndPerformedSetsApart() {
        // The original exercise was logged first, then the slot was replaced and the new one performed.
        Workout swapped = done(DAY, "swap", set("bench_press", 60, 8, 1), set("db_bench_press", 26, 10, 2));
        List<Workout> all = Collections.singletonList(swapped);
        assertEquals(60, ExerciseSummary.of(all, "bench_press", true, DAY, DAY, UTC).latestTop.getWeight(), 0);
        assertEquals(26, ExerciseSummary.of(all, "db_bench_press", true, DAY, DAY, UTC).latestTop.getWeight(), 0);
    }

    @Test
    public void bodyweightComparesRepsAndIgnoresAddedLoad() {
        List<Workout> all = Arrays.asList(
                done(DAY - 7, "a", set("pull_up", 0, 6, 1)),
                done(DAY, "b", set("pull_up", 0, 8, 2), set("pull_up", 10, 5, 3)));
        ExerciseSummary summary = ExerciseSummary.of(all, "pull_up", false, DAY - 30, DAY, UTC);
        assertEquals(ExerciseSummary.State.COMPARED, summary.state);
        assertEquals(2, summary.change, 0);
        assertEquals(8, summary.latestTop.getReps());
    }

    @Test
    public void localDayBoundaryUsesTheGivenZone() {
        // 23:30 UTC on DAY is already the next day in UTC+2.
        Workout late = done(DAY, "late", set("bench_press", 60, 8, 1));
        late.setDateMillis(DAY * TestData.DAY_MILLIS + 23 * 3_600_000L + 30 * 60_000L);
        List<Workout> all = Collections.singletonList(late);
        assertEquals(1, ExerciseSummary.of(all, "bench_press", true, DAY, DAY, UTC).sessions);
        assertEquals(0, ExerciseSummary.of(all, "bench_press", true, DAY, DAY, ZoneOffset.ofHours(2)).sessions);
        assertEquals(1, ExerciseSummary.of(all, "bench_press", true, DAY + 1, DAY + 1, ZoneOffset.ofHours(2)).sessions);
    }
}
