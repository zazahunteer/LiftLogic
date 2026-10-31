package com.liftlogic.app.core.nutrition;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.UserProfile;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Tests of the food numbers: the targets, the daily alignment number and the
 * weight trend. Every expected value is counted by hand in a comment.
 */
public class NutritionTest {
    private static final int YEAR = 2026;
    private static final long NOW = 1_800_000_000_000L;
    private static final long DAY_MILLIS = 24L * 3600_000;

    /** 80 kg, 180 cm, 30 years old, light activity, the +5 constant. */
    private static UserProfile adult() {
        UserProfile profile = new UserProfile();
        profile.setWeightKg(80);
        profile.setHeightCm(180);
        profile.setBirthYear(YEAR - 30);
        profile.setEnergyEquation("PLUS_5");
        profile.setActivityLevel("LIGHT");
        profile.setNutritionGoal("MAINTAIN");
        return profile;
    }

    @Test
    public void restingEnergyFollowsTheEquation() {
        // 10 * 80 + 6.25 * 180 - 5 * 30 + 5 = 800 + 1125 - 150 + 5 = 1780
        assertEquals(1780, NutritionTargets.restingEnergy(80, 180, 30, 5), 0.001);
    }

    @Test
    public void targetsOfAnAdultWhoKeepsTheWeight() {
        NutritionTargets.Result result = NutritionTargets.compute(adult(), YEAR, NOW);
        // 1780 * 1.375 = 2447.5, rounded to tens
        assertEquals(Integer.valueOf(1780), result.restingKcal);
        assertEquals(Integer.valueOf(2450), result.kcal);
        // The range is 5 percent each way: 2325.1 and 2569.9, rounded to tens
        assertEquals(Integer.valueOf(2330), result.kcalLow);
        assertEquals(Integer.valueOf(2570), result.kcalHigh);
        // 80 * 1.8 = 144 g
        assertEquals(Integer.valueOf(144), result.proteinG);
        // 2447.5 * 0.275 / 9 = 74.8 g
        assertEquals(Integer.valueOf(75), result.fatG);
        // (2447.5 - 144 * 4 - 673.1) / 4 = 299.6 g
        assertEquals(Integer.valueOf(300), result.carbsG);
        assertTrue(result.limits.isEmpty());
        assertTrue(result.canScore());
    }

    @Test
    public void losingWeightTakesAModerateShareOff() {
        UserProfile profile = adult();
        profile.setNutritionGoal("LOSE");
        // 2447.5 * 0.875 = 2141.6
        assertEquals(Integer.valueOf(2140), NutritionTargets.compute(profile, YEAR, NOW).kcal);
    }

    @Test
    public void gentleModeNeverSetsADeficit() {
        UserProfile profile = adult();
        profile.setNutritionGoal("LOSE");
        profile.setGentleNutrition(true);
        NutritionTargets.Result result = NutritionTargets.compute(profile, YEAR, NOW);
        assertEquals(Integer.valueOf(2450), result.kcal);
        assertTrue(result.has(NutritionTargets.Limit.GENTLE_MODE));
    }

    @Test
    public void withoutAChosenConstantTheMiddleIsUsed() {
        UserProfile profile = adult();
        profile.setEnergyEquation(null);
        NutritionTargets.Result result = NutritionTargets.compute(profile, YEAR, NOW);
        // (1780 + 1614) / 2 = 1697
        assertEquals(Integer.valueOf(1697), result.restingKcal);
        assertTrue(result.has(NutritionTargets.Limit.EQUATION_NOT_CHOSEN));
    }

    @Test
    public void under18GetsNoAutomaticNumbers() {
        UserProfile profile = adult();
        profile.setBirthYear(YEAR - 16);
        NutritionTargets.Result result = NutritionTargets.compute(profile, YEAR, NOW);
        assertNull(result.kcal);
        assertNull(result.proteinG);
        assertTrue(result.has(NutritionTargets.Limit.UNDER_18));
        assertFalse(result.canScore());
    }

    @Test
    public void missingBodyDataIsSaidNotGuessed() {
        NutritionTargets.Result result = NutritionTargets.compute(new UserProfile(), YEAR, NOW);
        assertNull(result.kcal);
        assertTrue(result.has(NutritionTargets.Limit.NEED_BODY_DATA));
    }

    @Test
    public void ownTargetsReplaceTheEstimate() {
        UserProfile profile = new UserProfile();
        profile.setManualKcal(2000);
        profile.setManualProteinG(120);
        NutritionTargets.Result result = NutritionTargets.compute(profile, YEAR, NOW);
        assertEquals(Integer.valueOf(2000), result.kcal);
        assertEquals(Integer.valueOf(120), result.proteinG);
        assertTrue(result.has(NutritionTargets.Limit.MANUAL_KCAL));
        assertTrue(result.has(NutritionTargets.Limit.MANUAL_PROTEIN));
    }

    @Test
    public void proteinThatDoesNotFitGivesNoMacroPlan() {
        UserProfile profile = new UserProfile();
        profile.setManualKcal(1000);
        profile.setManualProteinG(300);
        // 300 g of protein is 1200 kcal, more than the whole day.
        NutritionTargets.Result result = NutritionTargets.compute(profile, YEAR, NOW);
        assertTrue(result.has(NutritionTargets.Limit.PROTEIN_TOO_HIGH_FOR_ENERGY));
        assertNull(result.fatG);
        assertNull(result.carbsG);
    }

    @Test
    public void anOldBodyWeightIsFlagged() {
        UserProfile profile = adult();
        profile.setWeightUpdatedAt(NOW - 100 * DAY_MILLIS);
        assertTrue(NutritionTargets.compute(profile, YEAR, NOW).has(NutritionTargets.Limit.WEIGHT_IS_OLD));
        profile.setWeightUpdatedAt(NOW - 10 * DAY_MILLIS);
        assertFalse(NutritionTargets.compute(profile, YEAR, NOW).has(NutritionTargets.Limit.WEIGHT_IS_OLD));
    }

    private static NutritionDay day(Double kcal, Double protein, boolean complete) {
        NutritionDay day = new NutritionDay();
        day.setKcal(kcal);
        day.setProteinG(protein);
        day.setComplete(complete);
        return day;
    }

    private static NutritionTargets.Result targets(int kcal, int protein) {
        NutritionTargets.Result result = new NutritionTargets.Result();
        result.kcal = kcal;
        result.proteinG = protein;
        return result;
    }

    @Test
    public void energyInsideTenPercentIsFull() {
        assertEquals(100, NutritionScore.energyScore(2200, 2000), 0.001);
        assertEquals(100, NutritionScore.energyScore(1800, 2000), 0.001);
    }

    @Test
    public void energyFarFromTheTargetLosesPoints() {
        // delta = 0.30: 100 - 250 * (0.30 - 0.10) = 50
        assertEquals(50, NutritionScore.energyScore(2600, 2000), 0.001);
        // delta = 0.60: the formula goes below zero, the score stops at 0
        assertEquals(0, NutritionScore.energyScore(3200, 2000), 0.001);
    }

    @Test
    public void proteinAboveTheTargetGivesNoExtraPoints() {
        assertEquals(50, NutritionScore.proteinScore(75, 150), 0.001);
        assertEquals(100, NutritionScore.proteinScore(200, 150), 0.001);
    }

    @Test
    public void alignmentMixesEnergyAndProtein() {
        // 0.60 * 50 + 0.40 * 50 = 50
        assertEquals(Integer.valueOf(50), NutritionScore.alignment(day(2600.0, 75.0, true), targets(2000, 150)));
        // 0.60 * 100 + 0.40 * 100 = 100
        assertEquals(Integer.valueOf(100), NutritionScore.alignment(day(2000.0, 150.0, true), targets(2000, 150)));
    }

    @Test
    public void noNumberForAnOpenDayOrAnUnknownValue() {
        assertNull(NutritionScore.alignment(day(2000.0, 150.0, false), targets(2000, 150)));
        assertNull(NutritionScore.alignment(day(2000.0, null, true), targets(2000, 150)));
        assertNull(NutritionScore.alignment(day(null, 150.0, true), targets(2000, 150)));
        assertNull(NutritionScore.alignment(day(2000.0, 150.0, true), new NutritionTargets.Result()));
        assertNull(NutritionScore.alignment(null, targets(2000, 150)));
    }

    @Test
    public void macrosFarFromTheCaloriesAreNoticed() {
        NutritionDay day = day(2000.0, 150.0, false);
        day.setCarbsG(200.0);
        day.setFatG(70.0);
        // 150 * 4 + 200 * 4 + 70 * 9 = 2030 kcal, close to 2000
        assertFalse(NutritionScore.macrosDisagree(day));
        day.setKcal(1000.0);
        assertTrue(NutritionScore.macrosDisagree(day));
        day.setCarbsG(null);
        assertFalse(NutritionScore.macrosDisagree(day));
    }

    private static final long TODAY = 20_000;

    /** Ten weigh-ins, every third day of the last four weeks. */
    private static List<WeightTrend.Point> weighIns(double startKg, double kgPerDay) {
        List<WeightTrend.Point> points = new ArrayList<>();
        for (int daysAgo = 27; daysAgo >= 0; daysAgo -= 3) {
            points.add(new WeightTrend.Point(TODAY - daysAgo, startKg + kgPerDay * (27 - daysAgo)));
        }
        return points;
    }

    @Test
    public void aFallingWeightIsOnTrackForLosing() {
        WeightTrend.Result result = WeightTrend.analyze(weighIns(80, -0.05), TODAY, 21, "LOSE");
        assertEquals(10, result.weighIns);
        // -0.05 kg a day is -0.35 kg a week
        assertEquals(-0.35, result.kgPerWeek, 0.001);
        assertEquals(WeightTrend.Verdict.ON_TRACK, result.verdict);
        assertEquals(0, result.kcalChange);
    }

    @Test
    public void aFlatWeightSuggestsASmallStep() {
        WeightTrend.Result lose = WeightTrend.analyze(weighIns(80, 0), TODAY, 21, "LOSE");
        assertEquals(WeightTrend.Verdict.SUGGEST_LESS, lose.verdict);
        assertEquals(-WeightTrend.KCAL_STEP, lose.kcalChange);

        WeightTrend.Result gain = WeightTrend.analyze(weighIns(80, 0), TODAY, 21, "GAIN");
        assertEquals(WeightTrend.Verdict.SUGGEST_MORE, gain.verdict);
        assertEquals(WeightTrend.KCAL_STEP, gain.kcalChange);

        assertEquals(WeightTrend.Verdict.ON_TRACK, WeightTrend.analyze(weighIns(80, 0), TODAY, 21, "MAINTAIN").verdict);
    }

    @Test
    public void tooFewWeighInsGiveNoTrend() {
        List<WeightTrend.Point> points = weighIns(80, -0.05).subList(0, 5);
        WeightTrend.Result result = WeightTrend.analyze(points, TODAY, 28, "LOSE");
        assertNull(result.kgPerWeek);
        assertEquals(WeightTrend.Verdict.NOT_ENOUGH_DATA, result.verdict);
    }

    @Test
    public void weighInsOfOneWeekAreNotATrend() {
        List<WeightTrend.Point> points = new ArrayList<>();
        for (int daysAgo = 7; daysAgo >= 0; daysAgo--) {
            points.add(new WeightTrend.Point(TODAY - daysAgo, 80));
        }
        assertNull(WeightTrend.analyze(points, TODAY, 28, "LOSE").kgPerWeek);
    }

    @Test
    public void aThinFoodDiaryShowsTheTrendButBlamesNothing() {
        WeightTrend.Result result = WeightTrend.analyze(weighIns(80, 0), TODAY, 5, "LOSE");
        assertNotNull(result.kgPerWeek);
        assertEquals(WeightTrend.Verdict.NOT_ENOUGH_DATA, result.verdict);
        assertEquals(0, result.kcalChange);
    }

    @Test
    public void oldWeighInsAreLeftOut() {
        List<WeightTrend.Point> points = weighIns(80, 0);
        points.add(new WeightTrend.Point(TODAY - 60, 95));
        assertEquals(10, WeightTrend.analyze(points, TODAY, 21, "LOSE").weighIns);
    }
}
