package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class PeriodReviewTest {
    private static final long TODAY = 20_000;

    private final UserProfile profile = new UserProfile();
    private final List<Workout> all = new ArrayList<>();

    @Before
    public void plan() {
        profile.setTrainingDays(Arrays.asList(1, 4));
        profile.setPlan(Arrays.asList(new DayPlan("A", Arrays.asList(new PlannedExercise("bench_press", 3))),
                new DayPlan("B", Arrays.asList(new PlannedExercise("squat", 3)))));
    }

    private void done(long daysAgo, String exercise, double weight, int sets) {
        all.add(TestData.workout(TODAY - daysAgo, exercise, weight, 8, 2, sets));
    }

    private PeriodReview week() {
        return PeriodReview.of(all, profile, TODAY - 6, TODAY);
    }

    private static PeriodReview.Volume volume(PeriodReview review, MuscleGroup muscle) {
        return review.volumes.stream().filter(item -> item.muscle == muscle).findFirst().get();
    }

    @Test
    public void missedWorkoutsAreTheReasonBeforeThePlanIs() {
        done(3, "bench_press", 60, 3);
        PeriodReview review = week();
        assertEquals(2, review.planned);
        assertEquals(PeriodReview.Kind.TRAIN_AS_PLANNED, review.suggestion.kind);
    }

    @Test
    public void theMuscleFurthestBelowItsGoalGetsAtMostTwoSets() {
        done(4, "bench_press", 60, 5);
        done(1, "squat", 90, 1);
        PeriodReview review = week();
        assertEquals(PeriodReview.Kind.ADD_SETS, review.suggestion.kind);
        assertEquals(MuscleGroup.QUADS, review.suggestion.volume.muscle);
        assertEquals(2, review.suggestion.change);
        profile.setPriorityMuscles(Arrays.asList(MuscleGroup.CHEST.name()));
        assertEquals("a priority muscle comes first", MuscleGroup.CHEST, week().suggestion.volume.muscle);
    }

    @Test
    public void tooManySetsAreTakenAwayWhenThePlanAsksForThem() {
        profile.getPlan().get(0).setExercises(Arrays.asList(new PlannedExercise("bench_press", 6),
                new PlannedExercise("db_bench_press", 6), new PlannedExercise("machine_chest_press", 5)));
        done(4, "bench_press", 60, 17);
        done(1, "squat", 90, 8);
        PeriodReview review = week();
        assertEquals(PeriodReview.Kind.REMOVE_SETS, review.suggestion.kind);
        assertEquals(MuscleGroup.CHEST, review.suggestion.volume.muscle);
        assertEquals(-2, review.suggestion.change);
    }

    @Test
    public void setsThatAreInThePlanAlreadyAreNotAddedAgain() {
        profile.getPlan().get(0).getExercises().get(0).setSets(6);
        profile.setPriorityMuscles(Arrays.asList(MuscleGroup.CHEST.name()));
        profile.setExtraSets(new HashMap<>(Collections.singletonMap(MuscleGroup.CHEST.name(), -4)));
        done(4, "bench_press", 60, 3);
        done(1, "squat", 90, 8);
        assertEquals(PeriodReview.Kind.DO_PLANNED_SETS, week().suggestion.kind);
    }

    @Test
    public void oneChangeAWeek() {
        done(4, "bench_press", 60, 5);
        done(1, "squat", 90, 1);
        profile.setPlanStartEpochDay(TODAY);
        assertEquals(PeriodReview.Kind.TRY_THE_NEW_PLAN, week().suggestion.kind);
        profile.setPlanStartEpochDay(TODAY - 7);
        assertEquals(PeriodReview.Kind.ADD_SETS, week().suggestion.kind);
    }

    @Test
    public void aBigMuscleWithoutItsOwnLineNeedsAnExercise() {
        done(4, "bench_press", 60, 8);
        done(1, "squat", 90, 8);
        PeriodReview review = week();
        assertEquals(PeriodReview.Kind.ADD_EXERCISE, review.suggestion.kind);
        assertEquals("nothing for the back at all", MuscleGroup.BACK, review.suggestion.volume.muscle);
        assertEquals(0, review.suggestion.change);
    }

    @Test
    public void aBlockShowsTheAverageOfItsWeeks() {
        for (int week = 0; week < 4; week++) {
            done(week * 7 + 4, "bench_press", 60, 8);
            done(week * 7 + 1, "squat", 90, 6);
        }
        PeriodReview block = PeriodReview.of(all, profile, TODAY - 27, TODAY);
        assertEquals(8, block.planned, 1);
        assertEquals(8, volume(block, MuscleGroup.CHEST).sets, 1);
    }

    @Test
    public void theWeeksBeforeTheFirstWorkoutAreNotMissed() {
        done(6, "bench_press", 60, 8);
        done(3, "squat", 90, 8);
        PeriodReview block = PeriodReview.of(all, profile, TODAY - 27, TODAY);
        assertEquals(2, block.planned);
        assertEquals(8, volume(block, MuscleGroup.CHEST).sets, 0.01);
    }

    @Test
    public void growingAndStandingExercisesAreFoundWithTheOlderWorkouts() {
        for (int i = 5; i >= 0; i--) {
            done(i * 7 + 4, "bench_press", 60 - 2.5 * i, 8);
            done(i * 7 + 1, "squat", 90, 8);
        }
        PeriodReview review = week();
        assertEquals("bench_press", review.growing.get(0).getId());
        assertEquals(1, review.growing.size());
        assertEquals("squat", review.standing.get(0).getId());
        assertTrue(review.workouts.size() == 2);
    }

    @Test
    public void whenTheVolumeIsRightTheStandingExerciseIsTheSuggestion() {
        for (int i = 5; i >= 0; i--) {
            done(i * 7 + 4, "bench_press", 60, 8);
            done(i * 7 + 1, "squat", 90 - 2.5 * i, 8);
        }
        addTheOtherMuscles();
        PeriodReview review = week();
        assertEquals(PeriodReview.Kind.STANDS_STILL, review.suggestion.kind);
        assertEquals("bench_press", review.suggestion.exercise.getId());
    }

    @Test
    public void withEverythingInOrderNothingIsChanged() {
        done(4, "bench_press", 60, 8);
        done(1, "squat", 90, 8);
        addTheOtherMuscles();
        assertEquals(PeriodReview.Kind.KEEP_GOING, week().suggestion.kind);
    }

    private void addTheOtherMuscles() {
        done(2, "hip_thrust", 100, 4);
        done(2, "leg_curl", 40, 6);
        done(2, "barbell_row", 60, 8);
        done(2, "lateral_raise", 8, 4);
        done(2, "db_curl", 12, 3);
        done(2, "triceps_pushdown", 20, 3);
    }
}
