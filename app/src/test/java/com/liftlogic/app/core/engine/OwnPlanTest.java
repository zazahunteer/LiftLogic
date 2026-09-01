package com.liftlogic.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.TestData;
import com.liftlogic.app.core.model.DayPlan;
import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.Prescription;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.core.model.Workout;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** A plan the user has edited: it belongs to the user, and it still progresses. */
public class OwnPlanTest {

    private static DayPlan day(PlannedExercise... lines) {
        return new DayPlan("Mine", new ArrayList<>(Arrays.asList(lines)));
    }

    @Test
    public void anEditedPlanKeepsProgressing() {
        UserProfile profile = new UserProfile();
        DayPlan day = day(new PlannedExercise("bench_press", 3));
        profile.setPlan(Collections.singletonList(day));

        day.getExercises().get(0).setSets(4);
        ProfileRules.planEdited(profile);

        assertEquals(UserProfile.PlanMode.CUSTOM_ADVISED, profile.planModeValue());
        List<Workout> history = Collections.singletonList(TestData.workout(100, "bench_press", 80, 10, 2, 4));
        Prescription next = new SessionBuilder().build(day, TestData.fullGym(), profile, history, null).get(0).target;
        assertEquals(Prescription.Reason.INCREASE_WEIGHT, next.getReason());
        assertTrue(next.getWeight() > 80);
        assertEquals(4, next.getSets());
    }

    @Test
    public void onlyTheUserLocksAndUnlocks() {
        UserProfile profile = new UserProfile();
        profile.setPlanMode(UserProfile.PlanMode.CUSTOM_LOCKED.name());
        ProfileRules.planEdited(profile);
        assertTrue(profile.planLocked());
        profile.setPlanMode(UserProfile.PlanMode.CUSTOM_ADVISED.name());
        ProfileRules.planEdited(profile);
        assertFalse(profile.planLocked());
    }

    @Test
    public void theCoachChangesOnlyTheSetsOfAnOwnPlan() {
        PlannedExercise bench = new PlannedExercise("bench_press", 3);
        PlannedExercise fly = new PlannedExercise("cable_fly", 2);
        PlannedExercise row = new PlannedExercise("barbell_row", 3);
        List<DayPlan> plan = Arrays.asList(day(bench, row), day(fly));

        assertEquals(2, PlanAdjuster.changeSets(plan, MuscleGroup.CHEST, 2));
        // The exercise with the fewest sets comes first, so both get one.
        assertEquals(3, fly.getSets());
        assertEquals(4, bench.getSets());
        assertEquals(3, row.getSets());

        assertEquals(-3, PlanAdjuster.changeSets(plan, MuscleGroup.CHEST, -3));
        assertEquals(4, bench.getSets() + fly.getSets());
        assertTrue(bench.getSets() >= 1 && fly.getSets() >= 1);
    }

    @Test
    public void theCoachDoesNotInventExercises() {
        List<DayPlan> plan = Collections.singletonList(day(new PlannedExercise("bench_press", 6)));
        assertEquals(0, PlanAdjuster.changeSets(plan, MuscleGroup.CALVES, 2));
        assertEquals(0, PlanAdjuster.changeSets(plan, MuscleGroup.CHEST, 2));
        assertEquals(1, plan.get(0).getExercises().size());
    }
}
