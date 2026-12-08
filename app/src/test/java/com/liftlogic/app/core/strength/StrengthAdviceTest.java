package com.liftlogic.app.core.strength;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.MuscleGroup;
import com.liftlogic.app.core.strength.MuscleVerdict.Action;
import com.liftlogic.app.core.strength.MuscleVerdict.Recovery;
import com.liftlogic.app.core.strength.Standstill.Finding;

import org.junit.Test;

import java.util.EnumSet;

/** The rules for muscles and standstills, and the honest answer about the date of a goal. */
public class StrengthAdviceTest {
    private static MuscleVerdict verdict(StrengthTrend trend, double sets, Recovery recovery, Double weight) {
        return MuscleVerdict.of(MuscleGroup.CHEST, trend, sets, recovery, weight);
    }

    @Test
    public void whatGrowsIsNotTouched() {
        for (Recovery recovery : Recovery.values()) {
            assertEquals(Action.KEEP, verdict(StrengthTrend.GROWING, 8, recovery, null).action);
            assertEquals(Action.KEEP, verdict(StrengthTrend.GROWING, 25, recovery, -0.02).action);
        }
        assertEquals("almost no sets at all", Action.UNKNOWN,
                verdict(StrengthTrend.GROWING, 2, Recovery.GOOD, null).action);
        assertEquals(Action.UNKNOWN, verdict(StrengthTrend.UNCLEAR, 8, Recovery.GOOD, null).action);
        assertEquals(Action.UNKNOWN, verdict(StrengthTrend.NOT_ENOUGH_DATA, 8, Recovery.GOOD, null).action);
    }

    @Test
    public void whatStandsGetsMoreOnlyUpToEighteenSets() {
        assertEquals(2, verdict(StrengthTrend.STANDING, 12, Recovery.GOOD, null).change);
        assertEquals("no watch and no answers", 2, verdict(StrengthTrend.STANDING, 12, Recovery.UNKNOWN, null).change);
        assertEquals("never above 18", 1, verdict(StrengthTrend.STANDING, 17, Recovery.GOOD, null).change);
        assertEquals(Action.REST_WEEK, verdict(StrengthTrend.STANDING, 18, Recovery.GOOD, null).action);
        assertEquals(-6, verdict(StrengthTrend.STANDING, 18, Recovery.GOOD, null).change);
        assertEquals(-4, verdict(StrengthTrend.STANDING, 12, Recovery.POOR, null).change);
    }

    @Test
    public void fastWeightLossIsAboutFoodOnlyWhenTheStrengthFalls() {
        assertEquals(Action.EAT_MORE, verdict(StrengthTrend.FALLING, 12, Recovery.POOR, -0.008).action);
        assertEquals(Action.ADD_SETS, verdict(StrengthTrend.FALLING, 12, Recovery.GOOD, -0.006).action);
        assertEquals(Action.ADD_SETS, verdict(StrengthTrend.STANDING, 12, Recovery.GOOD, -0.008).action);
    }

    @Test
    public void aStandstillGetsOneChange() {
        Standstill missed = Standstill.of(0.6, 1.0, null, true, true);
        assertEquals(Standstill.Action.DO_THE_PLAN, missed.action);
        assertEquals(EnumSet.of(Finding.SHORT_SLEEP, Finding.MISSED_WORKOUTS), missed.findings);
        assertEquals(Standstill.Action.EASY_WEEK, Standstill.of(1, null, null, true, true).action);
        assertEquals(Standstill.Action.MORE_SETS, Standstill.of(1, null, null, false, true).action);
        assertEquals(Standstill.Action.OTHER_REPS, Standstill.of(1, 0.2, -0.002, false, false).action);
        assertTrue(Standstill.of(1, 0.2, -0.002, false, false).findings.isEmpty());
    }

    private static StrengthState state(double max) {
        StrengthState state = new StrengthState();
        state.level = Math.log(max);
        state.slope = 0.002;
        state.p00 = 0.03 * 0.03;
        state.p11 = 0.002 * 0.002;
        return state;
    }

    @Test
    public void aFarGoalGetsADateWithAnEvenChance() {
        StrengthState now = state(147);
        assertTrue(GoalForecast.of(now, 0.002, 170, 12).chance < 0.2);
        int weeks = GoalForecast.weeksToEvenChance(now, 0.002, 155);
        assertTrue("weeks " + weeks, weeks > 12 && weeks < 40);
        assertEquals(0.5, GoalForecast.of(now, 0.002, 155, weeks).chance, 0.05);
        assertEquals("already there", 0, GoalForecast.weeksToEvenChance(now, 0.002, 140));
        assertEquals("too far to name a date", -1, GoalForecast.weeksToEvenChance(now, 0.002, 250));
    }
}
