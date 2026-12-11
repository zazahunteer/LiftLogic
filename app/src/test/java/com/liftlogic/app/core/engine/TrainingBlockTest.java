package com.liftlogic.app.core.engine;

import com.google.gson.Gson;
import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.BlockPlan;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.core.readiness.TrainingAdvice;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class TrainingBlockTest {
    private static final long START = 20_000;

    private final UserProfile profile = new UserProfile();
    private final DayPlan day = new DayPlan("Lower", Arrays.asList(new PlannedExercise("squat", 3)));

    @Before
    public void sixWeeks() {
        day.getExercises().get(0).setRepsMin(5);
        day.getExercises().get(0).setRepsMax(8);
        profile.setTrainingDays(Arrays.asList(1));
        profile.setPlan(Arrays.asList(day));
        profile.setBlock(new BlockPlan(6, START));
    }

    private Prescription target(List<Workout> history, long today) {
        TrainingBlock block = TrainingBlock.of(profile, today);
        TrainingAdvice advice = block == null ? null : block.advice();
        return new SessionBuilder().build(day, TestData.fullGym(), profile, history, advice).get(0).target;
    }

    @Test
    public void onlyTheLastWeekOfABlockIsEasyAndTheNextBlockFollows() {
        for (int week = 1; week <= 12; week++) {
            TrainingBlock block = TrainingBlock.of(profile, START + (week - 1) * 7 + 3);
            assertEquals((week - 1) % 6 + 1, block.week);
            assertEquals(week % 6 == 0, block.isEasyWeek());
            assertEquals(week <= 6 ? START : START + 42, block.from);
        }
        TrainingBlock first = TrainingBlock.of(profile, START);
        assertEquals(START + 35, first.firstDayOf(6));
        assertEquals(START + 41, first.lastDayOf(6));
    }

    @Test
    public void aProfileFromBeforeTheBlocksHasNone() {
        UserProfile old = new Gson().fromJson("{\"name\":\"A\",\"planMode\":\"GENERATED\",\"plan\":[]}", UserProfile.class);
        assertNull(old.getBlock());
        assertNull(TrainingBlock.of(old, START));
        assertNull("before the first day", TrainingBlock.of(profile, START - 1));
        profile.setBlock(new BlockPlan(0, START));
        assertNull("a broken number is no block", TrainingBlock.of(profile, START));
    }

    @Test
    public void aLockedProgramIsNeverMadeEasier() {
        profile.setPlanMode(UserProfile.PlanMode.CUSTOM_LOCKED.name());
        assertNull(TrainingBlock.of(profile, START + 36));
    }

    @Test
    public void theEasyWeekIsLighterAndTheNextBlockContinuesFromTheFullWeight() {
        List<Workout> history = new ArrayList<>();
        history.add(TestData.workout(START + 28, "squat", 100, 8, 2, 3));
        Prescription easy = target(history, START + 35);
        assertEquals(Prescription.Reason.PLANNED_EASY_WEEK, easy.getReason());
        assertEquals(90, easy.getWeight(), 0);
        assertEquals(2, easy.getSets());

        Workout light = TestData.workout(START + 35, "squat", 90, 8, 4, 2);
        light.getReasons().put("squat", easy.getReason().name());
        history.add(light);
        Prescription next = target(history, START + 42);
        assertEquals(Prescription.Reason.INCREASE_WEIGHT, next.getReason());
        assertTrue("the easy week is not a step back", next.getWeight() > 100);
        assertEquals(3, next.getSets());
    }

    @Test
    public void thisWeekCanBecomeTheEasyOne() {
        profile.setBlock(TrainingBlock.endingWith(START + 7, 5));
        assertTrue(TrainingBlock.of(profile, START + 7).isEasyWeek());
        assertTrue(TrainingBlock.of(profile, START + 13).isEasyWeek());
        assertFalse(TrainingBlock.of(profile, START + 14).isEasyWeek());
        assertEquals(1, TrainingBlock.of(profile, START + 14).week);
    }

    @Test
    public void theReviewDoesNotAskForMoreInAnEasyWeek() {
        Workout light = TestData.workout(START + 36, "squat", 90, 8, 4, 2);
        List<Workout> history = Arrays.asList(light);
        assertEquals(PeriodReview.Kind.EASY_WEEK,
                PeriodReview.of(history, profile, START + 32, START + 38).suggestion.kind);
    }

    @Test
    public void theSummaryShowsTheEasyTargetWhenTheNextWorkoutFallsIntoTheEasyWeek() {
        Workout done = TestData.workout(START + 30, "squat", 100, 8, 2, 3);
        done.setPlanIndex(0);
        done.setPlanTitle("Lower");
        WorkoutSummary summary = WorkoutSummary.of(done, Arrays.asList(done), profile, TestData.fullGym());
        assertEquals(Prescription.Reason.PLANNED_EASY_WEEK, summary.next.get(0).target.getReason());
    }
}
