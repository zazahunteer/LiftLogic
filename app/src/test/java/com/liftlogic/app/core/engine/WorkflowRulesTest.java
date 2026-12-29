package com.liftlogic.app.core.engine;

import static org.junit.Assert.*;

import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import org.junit.Test;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.SortedMap;

public class WorkflowRulesTest {
    @Test
    public void durationChangePreservesElapsedAndPause() {
        RestClock c = new RestClock();
        c.start("w", "s", "e", 120000, 1000, 10000, 1);
        assertEquals(90000, c.left(31000, 40000, 1));
        c.adjust(15000, 31000, 40000, 1);
        assertEquals(105000, c.left(31000, 40000, 1));
        c.duration(60000, 41000, 50000, 1);
        assertEquals(20000, c.left(41000, 50000, 1));
        c.toggle(41000, 50000, 1);
        assertEquals(20000, c.left(91000, 100000, 1));
        c.toggle(91000, 100000, 1);
        assertEquals(10000, c.left(101000, 110000, 1));
    }

    @Test
    public void rebootUsesWallTimeAndExpiredRestDoesNotRestart() {
        RestClock c = new RestClock();
        c.start("w", "a", "e", 60000, 500000, 1000000, 1);
        assertEquals(30000, c.left(5000, 1030000, 2));
        assertEquals(0, c.left(5000, 1080000, 2));
        c.start("w", "b", "e", 30000, 5000, 1080000, 2);
        assertEquals("b", c.setId);
        assertEquals(30000, c.left(5000, 1080000, 2));
    }

    @Test
    public void reducingBelowElapsedCompletesRest() {
        RestClock c = new RestClock();
        c.start("w", "s", "e", 60000, 1000, 1000, 1);
        c.duration(15000, 31000, 31000, 1);
        assertEquals(0, c.left(31000, 31000, 1));
    }

    @Test
    public void sameExerciseCanHaveDifferentRestOnDifferentDays() {
        UserProfile p = new UserProfile();
        p.setDefaultRestSeconds(120);
        DayPlan a = new DayPlan(), b = new DayPlan();
        PlannedExercise x = new PlannedExercise("barbell_squat", 3), y = new PlannedExercise("barbell_squat", 3);
        x.setRestOverrideSeconds(0);
        y.setRestOverrideSeconds(180);
        assertEquals(0, RestPolicy.seconds(x, a, p, 90));
        assertEquals(180, RestPolicy.seconds(y, b, p, 90));
        assertEquals(120, RestPolicy.seconds(null, a, p, 90));
        a.setDefaultRestSeconds(60);
        assertEquals(60, RestPolicy.seconds(null, a, p, 90));
        assertEquals(180, RestPolicy.seconds(y, b, p, 90));
    }

    @Test
    public void restoredDraftOperationCannotAppendTwice() {
        Workout w = new Workout();
        SetEntry a = new SetEntry("squat", 20, 5, 2, 100);
        a.setId("stable-operation");
        SetEntry retry = new SetEntry("squat", 20, 5, 2, 200);
        retry.setId("stable-operation");
        assertTrue(SetLedger.addOnce(w, a));
        assertFalse(SetLedger.addOnce(w, retry));
        assertEquals(1, w.getSets().size());
        assertEquals(100, w.getSets().get(0).getTimeMillis());
    }

    @Test
    public void localDatesRespectSessionTimestampWithoutChangingIt() {
        ZoneId zone = ZoneId.of("Asia/Jerusalem");
        Workout w = new Workout();
        long timestamp = Instant.parse("2026-11-15T23:30:00Z").toEpochMilli();
        w.setDateMillis(timestamp);
        w.setEpochDay(LocalDate.of(2026, 11, 15).toEpochDay());
        w.setFinished(true);
        long local = LocalDate.of(2026, 11, 16).toEpochDay();
        assertEquals(1, ProgressData.completed(Arrays.asList(w), local, local, zone).size());
        assertEquals(timestamp, w.getDateMillis());
    }

    @Test
    public void exactDurationIncludesElapsedTimePastTheOldDeadline() {
        RestClock c = new RestClock();
        c.start("w", "s", "e", 60000, 1000, 1000, 1);
        c.duration(120000, 101000, 101000, 1);
        assertEquals(20000, c.left(101000, 101000, 1));
    }

    @Test
    public void rebootWithAnAmbiguousBackwardsClockCompletesRest() {
        RestClock c = new RestClock();
        c.start("w", "s", "e", 60000, 500000, 1000000, 1);
        assertEquals(0, c.left(5000, 900000, 2));
    }

    private Workout workout(long day, boolean finished, double weight, int reps) {
        Workout w = new Workout();
        w.setEpochDay(day);
        w.setFinished(finished);
        w.getSets().add(new SetEntry("barbell_squat", weight, reps, 0, 1));
        return w;
    }

    @Test
    public void completedRangeExcludesActiveAndOtherDates() {
        List<Workout> all = Arrays.asList(workout(10, true, 20, 5), workout(10, false, 30, 5), workout(9, true, 40, 5));
        List<Workout> chosen = ProgressData.completed(all, 10, 10, ZoneId.of("UTC"));
        assertEquals(1, chosen.size());
        assertEquals(100, chosen.get(0).volume(), 0);
    }

    @Test
    public void weeklyStrengthUsesMaximumNeverSumOrMissingZero() {
        List<Workout> all = Arrays.asList(workout(4, true, 30, 6), workout(5, true, 60, 6), workout(6, true, 0, 12));
        SortedMap<Long, Double> series =
                ProgressData.strength(all, "barbell_squat", true, true, DayOfWeek.MONDAY, ZoneId.of("UTC"));
        assertEquals(1, series.size());
        assertEquals(72, series.get(series.firstKey()), .0001);
    }

    @Test
    public void weeklyAdditiveTotalsSumRecordedSetsAndVolume() {
        List<Workout> all = Arrays.asList(workout(4, true, 30, 6), workout(5, true, 60, 6));
        SortedMap<Long, ProgressData.Totals> totals =
                ProgressData.totals(all, true, DayOfWeek.MONDAY, ZoneId.of("UTC"));
        assertEquals(2, totals.get(totals.firstKey()).sets);
        assertEquals(540, totals.get(totals.firstKey()).volume, .0001);
    }
}
