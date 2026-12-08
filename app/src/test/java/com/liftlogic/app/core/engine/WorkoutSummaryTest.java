package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class WorkoutSummaryTest {
    private final UserProfile profile = new UserProfile();
    private final List<Workout> all = new ArrayList<>();

    @Before
    public void plan() {
        PlannedExercise squat = line("squat", 5, 8);
        PlannedExercise curl = line("db_curl", 8, 12);
        profile.setPlan(Arrays.asList(new DayPlan("Lower A", Arrays.asList(squat, curl)),
                new DayPlan("Upper A", Arrays.asList(line("bench_press", 5, 8)))));
    }

    private static PlannedExercise line(String id, int min, int max) {
        PlannedExercise line = new PlannedExercise(id, 3);
        line.setRepsMin(min);
        line.setRepsMax(max);
        return line;
    }

    private Workout session(long day, int planIndex, String exercise, double weight, int... reps) {
        Workout workout = TestData.workout(day, exercise, weight, 1, 2, 0);
        workout.setPlanIndex(planIndex);
        workout.setPlanTitle(planIndex < 0 ? null : profile.getPlan().get(planIndex).getTitle());
        add(workout, exercise, weight, reps);
        all.add(workout);
        return workout;
    }

    private static void add(Workout workout, String exercise, double weight, int... reps) {
        for (int count : reps) {
            SetEntry set = new SetEntry(exercise, weight, count, 2, workout.getDateMillis() + workout.getSets().size());
            set.setId(workout.getId() + "-" + workout.getSets().size());
            set.setType(SetEntry.TYPE_WORK);
            workout.getSets().add(set);
        }
    }

    private WorkoutSummary summary(Workout done) {
        return WorkoutSummary.of(done, all, profile, TestData.fullGym());
    }

    @Test
    public void itIsComparedWithTheLastWorkoutOfTheSameDay() {
        session(100, 0, "squat", 100, 5, 5, 5);
        Workout last = session(107, 0, "squat", 100, 6, 6, 5);
        session(109, 1, "bench_press", 60, 5, 5, 5);
        Workout done = session(114, 0, "squat", 100, 7, 6, 6);
        WorkoutSummary summary = summary(done);
        assertEquals(last, summary.previous);
        assertEquals(1, summary.changes.size());
        assertEquals(0, summary.changes.get(0).weight, 0);
        assertEquals(2, summary.changes.get(0).reps);
    }

    @Test
    public void aFreeWorkoutIsComparedWithOneOfTheSameExercises() {
        session(100, -1, "bench_press", 60, 5);
        session(102, -1, "squat", 90, 5);
        Workout done = session(104, -1, "bench_press", 62.5, 5);
        assertEquals("w100bench_press", summary(done).previous.getId());
        assertEquals(2.5, summary(done).changes.get(0).weight, 0);
        assertNull("nothing like it before", summary(all.get(1)).previous);
    }

    @Test
    public void oneRecordForEachExerciseAndTheFirstTimeIsNone() {
        Workout first = session(100, 0, "squat", 100, 5, 5);
        assertTrue(summary(first).records.isEmpty());
        Workout done = session(107, 0, "squat", 102.5, 5);
        add(done, "squat", 105, 5);
        add(done, "db_curl", 12, 10);
        List<SetEntry> records = summary(done).records;
        assertEquals(1, records.size());
        assertEquals(105, records.get(0).getWeight(), 0);
        session(114, 0, "squat", 140, 5);
        assertEquals("a later workout does not take the record away", 1, summary(done).records.size());
    }

    @Test
    public void nextTimeTellsWhatGrowsFirst() {
        session(100, 0, "squat", 100, 8, 8, 8);
        Workout done = all.get(0);
        add(done, "db_curl", 12, 9, 9, 9);
        WorkoutSummary summary = summary(done);
        assertEquals(2, summary.next.size());
        assertEquals("squat", summary.next.get(0).exercise.getId());
        assertEquals(Prescription.Reason.INCREASE_WEIGHT, summary.next.get(0).target.getReason());
        assertTrue(summary.next.get(0).target.getWeight() > 100);
        assertTrue(summary.next.get(1).grows());
    }

    @Test
    public void noNextTimeForAnOldWorkoutALockedPlanOrAnExerciseOutsideThePlan() {
        Workout old = session(100, 0, "squat", 100, 8, 8, 8);
        Workout done = session(107, 0, "squat", 102.5, 6, 6, 6);
        add(done, "leg_press", 100, 10);
        assertTrue(summary(old).next.isEmpty());
        assertEquals(1, summary(done).next.size());
        profile.setPlanMode("CUSTOM_LOCKED");
        assertTrue(summary(done).next.isEmpty());
    }

    @Test
    public void theNextTargetIsTheOneTheNextWorkoutGets() {
        Workout done = session(100, 0, "squat", 100, 8, 8, 8);
        Prescription shown = summary(done).next.get(0).target;
        Prescription real = new SessionBuilder().build(profile.getPlan().get(0), TestData.fullGym(), profile, all, null)
                .get(0).target;
        assertEquals(real.getWeight(), shown.getWeight(), 0);
        assertEquals(real.getReps(), shown.getReps());
    }
}
