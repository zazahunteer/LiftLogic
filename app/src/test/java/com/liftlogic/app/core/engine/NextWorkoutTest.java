package com.liftlogic.app.core.engine;

import com.google.gson.Gson;
import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import org.junit.Before;
import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class NextWorkoutTest {
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 21);
    private final UserProfile profile = new UserProfile();
    private final List<Workout> workouts = new ArrayList<>();

    @Before
    public void mondayAndThursday() {
        profile.setTrainingDays(Arrays.asList(1, 4));
        profile.setPlan(Arrays.asList(new DayPlan("A", Arrays.asList(new PlannedExercise("squat", 3))),
                new DayPlan("B", Arrays.asList(new PlannedExercise("bench_press", 3), new PlannedExercise("row", 3)))));
        profile.setNextPlanIndex(1);
    }

    /** As the widget gets it: saved and read again. */
    private NextWorkout next() {
        Gson gson = new Gson();
        return gson.fromJson(gson.toJson(NextWorkout.of(profile, workouts, ZoneId.of("UTC"))), NextWorkout.class);
    }

    private Workout workout(LocalDate day, boolean finished) {
        Workout workout = TestData.workout(day.toEpochDay(), "squat", 100, 5, 2, 2);
        workout.setFinished(finished);
        workout.setPlanIndex(0);
        workout.setPlanTitle("A");
        workouts.add(workout);
        return workout;
    }

    @Test
    public void aTrainingDayShowsTheNextDayOfThePlan() {
        NextWorkout next = next();
        assertEquals(NextWorkout.Kind.READY, next.on(MONDAY));
        assertEquals(1, next.nextIndex);
        assertEquals("B", next.nextTitle);
        assertEquals(2, next.nextExercises);
    }

    /** The widget is drawn at midnight from the same saved numbers, without the app. */
    @Test
    public void theSameNumbersAreRightOnTheNextDays() {
        workout(MONDAY, true);
        NextWorkout next = next();
        assertEquals(NextWorkout.Kind.DONE, next.on(MONDAY));
        assertEquals(MONDAY.plusDays(3), next.dateAfter(MONDAY));
        assertEquals(NextWorkout.Kind.REST_DAY, next.on(MONDAY.plusDays(1)));
        assertEquals(MONDAY.plusDays(3), next.dateAfter(MONDAY.plusDays(1)));
        assertEquals(NextWorkout.Kind.READY, next.on(MONDAY.plusDays(3)));
        assertEquals("the next week too", MONDAY.plusDays(7), next.dateAfter(MONDAY.plusDays(3)));
    }

    @Test
    public void aRunningWorkoutComesFirstAlsoOnTheNextDay() {
        workout(MONDAY.plusDays(1), true);
        Workout running = workout(MONDAY, false);
        running.setExerciseOrder(new ArrayList<>(Arrays.asList("squat")));
        running.getPrescriptions().put("squat", new PlannedExercise("squat", 5));
        NextWorkout next = next();
        assertEquals(NextWorkout.Kind.ACTIVE, next.on(MONDAY.plusDays(1)));
        assertEquals(2, next.setsDone);
        assertEquals(5, next.setsPlanned);
    }

    @Test
    public void withoutAScheduleNoDayIsCalledARestDay() {
        profile.setTrainingDays(new ArrayList<>());
        assertEquals(NextWorkout.Kind.READY, next().on(MONDAY.plusDays(1)));
        assertNull(next().dateAfter(MONDAY));
    }

    @Test
    public void withoutAPlanThereIsNothingToOpen() {
        profile.setPlan(new ArrayList<>());
        assertEquals(NextWorkout.Kind.NO_PLAN, next().on(MONDAY));
        assertNull(next().dateAfter(MONDAY));
    }
}
