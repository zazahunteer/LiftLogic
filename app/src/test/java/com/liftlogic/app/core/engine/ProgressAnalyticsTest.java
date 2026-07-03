package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.engine.ProgressAnalytics.Bucket;
import com.liftlogic.app.core.engine.ProgressAnalytics.ChartPoint;
import com.liftlogic.app.core.engine.ProgressAnalytics.Granularity;
import com.liftlogic.app.core.engine.ProgressAnalytics.Metric;
import com.liftlogic.app.core.engine.ProgressAnalytics.Period;
import com.liftlogic.app.core.engine.ProgressAnalytics.Range;
import com.liftlogic.app.core.engine.ProgressAnalytics.SessionResult;
import com.liftlogic.app.core.engine.ProgressAnalytics.Tonnage;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.Workout;

import org.junit.Test;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Checks the rules behind the Progress screens, with the scenarios of the
 * redesign brief.
 */
public class ProgressAnalyticsTest {

    private static final ZoneId UTC = ZoneOffset.UTC;
    private static final long MONDAY = LocalDate.of(2026, 11, 16).toEpochDay();
    private static final Exercise BENCH = ExerciseCatalog.byId("bench_press");
    private static final Exercise PULL_UP = ExerciseCatalog.byId("pull_up");

    private static int nextId;

    private static Workout workout(long day, boolean finished, SetEntry... sets) {
        Workout workout = new Workout();
        workout.setId("w" + nextId++);
        workout.setEpochDay(day);
        workout.setDateMillis(LocalDate.ofEpochDay(day).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli());
        workout.setFinished(finished);
        workout.setSets(new ArrayList<>(Arrays.asList(sets)));
        return workout;
    }

    private static SetEntry bench(double weight, int reps) {
        return new SetEntry("bench_press", weight, reps, 0, 1);
    }

    private static SetEntry warmUp(double weight, int reps) {
        SetEntry set = bench(weight, reps);
        set.setType(SetEntry.TYPE_WARMUP);
        return set;
    }

    @Test
    public void twoWorkingSetsGiveTheBriefTonnage() {
        Tonnage result = ProgressAnalytics.tonnage(Collections.singletonList(
                workout(MONDAY, true, bench(80, 8), bench(90, 6))));
        assertEquals(2, result.sets);
        assertEquals(1180, result.kilograms, 0.0001);
        assertFalse(result.isPartial());
    }

    @Test
    public void aSetWithoutLoadCountsAsSetAndMarksTonnagePartial() {
        Tonnage result = ProgressAnalytics.tonnage(Collections.singletonList(
                workout(MONDAY, true, bench(80, 8), bench(90, 6), bench(0, 10))));
        assertEquals(3, result.sets);
        assertEquals(1180, result.kilograms, 0.0001);
        assertTrue(result.isPartial());
        assertEquals(1, result.uncountedSets());
    }

    @Test
    public void warmUpsAreNotCountedAnywhere() {
        Tonnage result = ProgressAnalytics.tonnage(Collections.singletonList(
                workout(MONDAY, true, warmUp(40, 10), bench(80, 8))));
        assertEquals(1, result.sets);
        assertEquals(640, result.kilograms, 0.0001);
    }

    @Test
    public void aConflictedSetKeepsItsCountButNotItsLoad() {
        SetEntry conflict = bench(100, 5);
        conflict.setSyncConflict(true);
        Tonnage result = ProgressAnalytics.tonnage(Collections.singletonList(
                workout(MONDAY, true, bench(80, 8), conflict)));
        assertEquals(2, result.sets);
        assertEquals(640, result.kilograms, 0.0001);
        assertTrue(result.isPartial());
    }

    @Test
    public void oldSetsWithoutATypeCountAsWorkAndAreReported() {
        SetEntry old = bench(80, 8);
        old.setType(null);
        Tonnage result = ProgressAnalytics.tonnage(Collections.singletonList(workout(MONDAY, true, old)));
        assertEquals(1, result.sets);
        assertEquals(1, result.unknownTypeSets);
    }

    @Test
    public void unfinishedWorkoutsNeverEnterAChart() {
        List<Workout> log = Arrays.asList(workout(MONDAY, true, bench(80, 8)),
                workout(MONDAY + 1, false, bench(200, 8)));
        List<SessionResult> results = ProgressAnalytics.sessions(log, BENCH, Metric.TOP_WEIGHT, UTC);
        assertEquals(1, results.size());
        assertEquals(80, results.get(0).value, 0.0001);
    }

    @Test
    public void estimatedMaxUsesTheExistingFormulaAndNamesItsSet() {
        SetEntry top = bench(100, 5);
        List<SessionResult> results = ProgressAnalytics.sessions(Collections.singletonList(
                workout(MONDAY, true, bench(80, 8), top)), BENCH, Metric.ESTIMATED_MAX, UTC);
        assertEquals(top.estimatedMax(), results.get(0).value, 0.0001);
        assertEquals(top, results.get(0).set);
    }

    @Test
    public void aHeavierSetWithoutRepsLeftIsNotShownAsLosingStrength() {
        SetEntry answered = bench(100, 5);
        answered.setRir(3);
        SetEntry heavier = bench(105, 5);
        heavier.setEffortRecorded(false);
        List<SessionResult> results = ProgressAnalytics.sessions(Arrays.asList(
                workout(MONDAY, true, answered), workout(MONDAY + 2, true, heavier)), BENCH, Metric.ESTIMATED_MAX, UTC);
        assertTrue(ProgressAnalytics.changeFromPrevious(results) > 0);
        assertEquals(heavier, ProgressAnalytics.best(results).set);
        assertEquals(1, ProgressAnalytics.recordWorkoutIds(results).size());
    }

    @Test
    public void equalTopWeightStaysFlatAndKeepsTheBetterSet() {
        SetEntry five = bench(100, 5);
        List<Workout> log = Arrays.asList(workout(MONDAY, true, bench(100, 4)),
                workout(MONDAY + 7, true, bench(100, 3), five));
        List<SessionResult> results = ProgressAnalytics.sessions(log, BENCH, Metric.TOP_WEIGHT, UTC);
        assertEquals(0, ProgressAnalytics.changeFromPrevious(results), 0.0001);
        assertEquals(five, results.get(1).set);
    }

    @Test
    public void bodyweightComparesOnlySetsWithoutAddedWeight() {
        SetEntry plain = new SetEntry("pull_up", 0, 8, 0, 1);
        SetEntry loaded = new SetEntry("pull_up", 20, 12, 0, 2);
        List<SessionResult> results = ProgressAnalytics.sessions(Collections.singletonList(
                workout(MONDAY, true, plain, loaded)), PULL_UP, Metric.BEST_REPS, UTC);
        assertEquals(8, results.get(0).value, 0.0001);
    }

    @Test
    public void theFirstResultIsABaselineAndATieIsNotARecord() {
        Workout first = workout(MONDAY, true, bench(100, 5));
        Workout tie = workout(MONDAY + 2, true, bench(100, 5));
        Workout better = workout(MONDAY + 4, true, bench(102.5, 5));
        List<SessionResult> results = ProgressAnalytics.sessions(Arrays.asList(better, first, tie),
                BENCH, Metric.ESTIMATED_MAX, UTC);
        assertEquals(Collections.singleton(better.getId()), ProgressAnalytics.recordWorkoutIds(results));
    }

    @Test
    public void aSingleResultHasNoChange() {
        List<SessionResult> results = ProgressAnalytics.sessions(Collections.singletonList(
                workout(MONDAY, true, bench(100, 5))), BENCH, Metric.TOP_WEIGHT, UTC);
        assertNull(ProgressAnalytics.changeFromPrevious(results));
    }

    @Test
    public void fourWeeksAre28LocalDaysWithToday() {
        Range range = ProgressAnalytics.range(Period.W4, MONDAY, new ArrayList<Workout>(), UTC);
        assertEquals(28, range.to - range.from + 1);
        assertEquals(MONDAY, range.to);
    }

    @Test
    public void allTimeStartsAtTheFirstFinishedWorkout() {
        List<Workout> log = Arrays.asList(workout(MONDAY - 400, true, bench(60, 5)),
                workout(MONDAY - 900, false, bench(60, 5)));
        assertEquals(MONDAY - 400, ProgressAnalytics.range(Period.ALL, MONDAY, log, UTC).from);
    }

    @Test
    public void workoutsOfOneDayStayAccessibleInOnePoint() {
        List<Workout> log = Arrays.asList(workout(MONDAY, true, bench(80, 5)),
                workout(MONDAY, true, bench(90, 5)));
        Range range = new Range(MONDAY - 7, MONDAY);
        List<ChartPoint> points = ProgressAnalytics.points(
                ProgressAnalytics.sessions(log, BENCH, Metric.TOP_WEIGHT, UTC),
                Metric.TOP_WEIGHT, range, Granularity.DAY, DayOfWeek.MONDAY);
        assertEquals(1, points.size());
        assertEquals(2, points.get(0).sessions.size());
        assertEquals(90, points.get(0).value, 0.0001);
    }

    @Test
    public void aLongPauseBreaksTheLine() {
        List<Workout> log = Arrays.asList(workout(MONDAY - 60, true, bench(80, 5)),
                workout(MONDAY - 50, true, bench(82.5, 5)), workout(MONDAY, true, bench(85, 5)));
        Range range = new Range(MONDAY - 83, MONDAY);
        List<ChartPoint> points = ProgressAnalytics.points(
                ProgressAnalytics.sessions(log, BENCH, Metric.TOP_WEIGHT, UTC),
                Metric.TOP_WEIGHT, range, Granularity.DAY, DayOfWeek.MONDAY);
        assertFalse(points.get(0).connected);
        assertTrue(points.get(1).connected);
        assertFalse(points.get(2).connected);
    }

    @Test
    public void bucketsKeepEmptyWeeksAndMarkTheRunningOne() {
        long wednesday = MONDAY + 2;
        List<Workout> log = Collections.singletonList(workout(MONDAY - 14, true, bench(80, 8)));
        Range range = ProgressAnalytics.range(Period.W4, wednesday, log, UTC);
        List<Bucket> buckets = ProgressAnalytics.buckets(log, range, Granularity.WEEK,
                DayOfWeek.MONDAY, wednesday, UTC);
        Bucket current = buckets.get(buckets.size() - 1);
        assertTrue(current.toDate);
        assertEquals(wednesday, current.to);
        assertEquals(0, current.tonnage().sets);
        int total = 0;
        for (Bucket bucket : buckets) {
            total += bucket.tonnage().sets;
            assertEquals(bucket == current, bucket.toDate);
        }
        assertEquals(1, total);
    }

    @Test
    public void aRunningWeekIsComparedWithTheSameDaysOfLastWeek() {
        List<Workout> log = Arrays.asList(workout(MONDAY - 7, true, bench(80, 8)),
                workout(MONDAY - 2, true, bench(100, 8)));
        Tonnage earlier = ProgressAnalytics.sameDaysLastWeek(log, MONDAY, MONDAY + 1, UTC);
        assertEquals(1, earlier.sets);
        assertEquals(640, earlier.kilograms, 0.0001);
    }

    @Test
    public void muscleContributionsMatchTheExistingCounter() {
        List<Workout> log = Collections.singletonList(workout(MONDAY, true, bench(80, 8), bench(80, 8)));
        double fromCalculator = VolumeCalculator.setsPerMuscle(log, Long.MIN_VALUE, Long.MAX_VALUE)
                .get(MuscleGroup.TRICEPS);
        double fromBreakdown = 0;
        for (ProgressAnalytics.Contribution item : ProgressAnalytics.contributions(log, MuscleGroup.TRICEPS)) {
            fromBreakdown += item.countedSets();
        }
        assertEquals(1.0, fromCalculator, 0.0001);
        assertEquals(fromCalculator, fromBreakdown, 0.0001);
    }

    @Test
    public void recalculatingAfterADeletionLeavesNothingBehind() {
        Workout keep = workout(MONDAY, true, bench(80, 8));
        Workout remove = workout(MONDAY + 1, true, bench(90, 6));
        List<Workout> log = new ArrayList<>(Arrays.asList(keep, remove));
        assertEquals(1180, ProgressAnalytics.tonnage(log).kilograms, 0.0001);
        log.remove(remove);
        assertEquals(640, ProgressAnalytics.tonnage(log).kilograms, 0.0001);
    }

    @Test
    public void localDayFollowsTheTimestampAcrossAZoneBoundary() {
        Workout late = workout(MONDAY, true, bench(80, 8));
        late.setDateMillis(Instant.parse("2026-11-16T23:30:00Z").toEpochMilli());
        ZoneId jerusalem = ZoneId.of("Asia/Jerusalem");
        List<SessionResult> results = ProgressAnalytics.sessions(Collections.singletonList(late),
                BENCH, Metric.TOP_WEIGHT, jerusalem);
        assertEquals(MONDAY + 1, results.get(0).day);
    }

    @Test
    public void loggedExercisesAreMostRecentFirst() {
        Workout old = workout(MONDAY - 5, true, new SetEntry("pull_up", 0, 8, 0, 1));
        Workout recent = workout(MONDAY, true, bench(80, 8));
        List<ProgressAnalytics.LoggedExercise> list =
                ProgressAnalytics.loggedExercises(Arrays.asList(old, recent), UTC);
        assertNotNull(list);
        assertEquals("bench_press", list.get(0).exercise.getId());
        assertEquals("pull_up", list.get(1).exercise.getId());
    }
}
