package com.liftlogic.app.core.engine;

import com.google.gson.Gson;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.UserProfile;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PlanChangeTest {
    private final UserProfile profile = new UserProfile();

    @Before
    public void ownPlan() {
        profile.setPlanMode("CUSTOM_ADVISED");
        profile.setTrainingDays(Arrays.asList(1, 4));
        profile.setPlan(plan());
    }

    private static List<DayPlan> plan() {
        return new ArrayList<>(Arrays.asList(
                new DayPlan("A", new ArrayList<>(Arrays.asList(
                        new PlannedExercise("bench_press", 3), new PlannedExercise("squat", 3)))),
                new DayPlan("B", new ArrayList<>(Arrays.asList(
                        new PlannedExercise("db_bench_press", 2), new PlannedExercise("leg_press", 3))))));
    }

    private PlanChange chest(int asked) {
        return new PlanChange(profile, plan(), plan(), MuscleGroup.CHEST, asked);
    }

    @Test
    public void lookingAtAChangeChangesNothing() {
        String before = new Gson().toJson(profile);
        PlanChange change = chest(2);
        assertEquals(before, new Gson().toJson(profile));
        assertEquals(new Gson().toJson(plan()), new Gson().toJson(change.before()));
    }

    @Test
    public void itShowsEveryChangedLine() {
        PlanChange change = chest(2);
        assertEquals(PlanChange.Refusal.NONE, change.refusal);
        assertEquals(5, change.weekBefore, 0);
        assertEquals(7, change.weekAfter, 0);
        int added = 0;
        for (PlanChange.Line line : change.lines) {
            assertTrue(line.exerciseId.contains("bench"));
            added += line.setsAfter - line.setsBefore;
        }
        assertEquals(2, added);
        assertEquals("the smaller line gets the first set", 1, change.lines.get(change.lines.size() - 1).day);
    }

    /** The model may ask for anything. The limits of one line stop it. */
    @Test
    public void moreThanThePlanCanTakeIsCut() {
        PlanChange change = chest(50);
        assertEquals("two lines of six sets", 12, change.weekAfter, 0);
        assertEquals(7, change.change);
        PlanChange less = chest(-50);
        assertEquals("one set of each stays", 2, less.weekAfter, 0);
    }

    @Test
    public void aLockedPlanIsNotTouched() {
        profile.setPlanMode("CUSTOM_LOCKED");
        PlanChange change = chest(2);
        assertEquals(PlanChange.Refusal.LOCKED, change.refusal);
        assertTrue(change.lines.isEmpty());
        assertEquals(new Gson().toJson(change.before()), new Gson().toJson(change.after()));
    }

    @Test
    public void aMuscleWithoutAnExerciseIsRefused() {
        PlanChange change = new PlanChange(profile, plan(), plan(), MuscleGroup.CALVES, 2);
        assertEquals(PlanChange.Refusal.NO_EXERCISE, change.refusal);
        assertTrue(change.asksForMore());
    }

    @Test
    public void itSaysWhenTheGoalIsLeft() {
        assertFalse("still under the goal, and going up", chest(1).leavesGoal());
        assertTrue("less although it is already little", chest(-1).leavesGoal());
        profile.setExperience("BEGINNER");
        profile.getExtraSets().put("CHEST", -4);
        assertTrue("goal " + chest(7).target.max, chest(7).leavesGoal());
    }

    @Test
    public void itSaysWhenADayGetsTooLong() {
        profile.setSessionMinutes(90);
        assertTrue(chest(2).tooLongDays(profile, 90).isEmpty());
        profile.setSessionMinutes(20);
        assertFalse(chest(2).tooLongDays(profile, 90).isEmpty());
        assertTrue("a shorter day is never the problem", chest(-2).tooLongDays(profile, 90).isEmpty());
    }
}
