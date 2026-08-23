package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Before;
import org.junit.Test;

public class PlanFulfilmentTest {
    /** A Monday. */
    private static final long WEEK = 20808;
    private final UserProfile profile = new UserProfile();
    private final List<Workout> workouts = new ArrayList<>();

    @Before
    public void threeDaysAWeek() {
        profile.setTrainingDays(Arrays.asList(1, 3, 5));
        profile.setPlan(Arrays.asList(new DayPlan("A", new ArrayList<>(Arrays.asList(
                new PlannedExercise("squat", 4))))));
    }

    /** A finished workout of the plan with some of its asked sets. */
    private Workout train(long day, int done, int asked) {
        Workout workout = TestData.workout(day, "squat", 100, 5, 2, done);
        workout.setPlanIndex(0);
        workout.setExerciseOrder(new ArrayList<>(Arrays.asList("squat")));
        workout.getPrescriptions().put("squat", new PlannedExercise("squat", asked));
        workouts.add(workout);
        return workout;
    }

    private PlanFulfilment now() {
        return PlanFulfilment.of(workouts, profile, WEEK);
    }

    @Test
    public void everyWorkoutDoneIsTheWholePlan() {
        train(WEEK, 4, 4);
        train(WEEK + 2, 4, 4);
        assertEquals(66, now().percent);
        train(WEEK + 6, 4, 4);
        assertEquals(100, now().percent);
        assertEquals(3, now().done);
        assertEquals(3, now().planned);
    }

    @Test
    public void anEasyDayDoneToTheEndIsAFullOne() {
        train(WEEK, 2, 2);
        assertEquals(33, now().percent);
    }

    @Test
    public void halfAWorkoutIsHalf() {
        train(WEEK, 2, 4);
        assertEquals(16, now().percent);
    }

    @Test
    public void extraWorkAndExtraWorkoutsDoNotGoAboveThePlan() {
        for (int day = 0; day < 5; day++) {
            train(WEEK + day, 9, 4);
        }
        assertEquals(100, now().percent);
        assertEquals(3, now().done);
    }

    @Test
    public void aShortWorkoutIsMadeUpForByABetterOne() {
        train(WEEK, 1, 4);
        train(WEEK + 1, 4, 4);
        train(WEEK + 2, 4, 4);
        train(WEEK + 3, 4, 4);
        assertEquals(100, now().percent);
    }

    @Test
    public void onlyFinishedWorkoutsOfThePlanAndOfThisWeekCount() {
        train(WEEK - 1, 4, 4);
        train(WEEK + 7, 4, 4);
        train(WEEK, 4, 4).setFinished(false);
        train(WEEK, 4, 4).setPlanIndex(-1);
        assertEquals(0, now().percent);
        assertEquals(0, now().done);
    }

    @Test
    public void whatWasTakenOutOrReplacedIsNotMissed() {
        Workout workout = train(WEEK, 4, 4);
        workout.getPrescriptions().put("bench_press", new PlannedExercise("bench_press", 4));
        assertEquals("taken out of the workout", 33, now().percent);
        workout.getExerciseOrder().add("bench_press");
        assertEquals("asked and not done", 16, now().percent);
        workout.getSets().addAll(TestData.workout(WEEK, "bench_press", 60, 8, 2, 1).getSets());
        workout.getSubstitutions().put("db_bench_press", "bench_press");
        assertEquals("replaced after one set", 33, now().percent);
    }

    @Test
    public void aWorkoutOfAnOlderVersionHasNoTargetsAndCounts() {
        train(WEEK, 4, 4).getPrescriptions().clear();
        assertEquals(33, now().percent);
    }

    @Test
    public void withoutAPlanThereIsNothingToCompare() {
        profile.setPlan(new ArrayList<>());
        train(WEEK, 4, 4);
        assertEquals(0, now().planned);
        assertEquals(0, now().percent);
    }
}
