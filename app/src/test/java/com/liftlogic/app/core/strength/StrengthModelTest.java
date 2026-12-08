package com.liftlogic.app.core.strength;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Random;

public class StrengthModelTest {

    private static final double K = RepCurve.K_BENCH;

    @Test
    public void aSingleIsWorthItsOwnWeight() {
        assertEquals(135, RepCurve.max(135, 1, K), 1e-9);
    }

    @Test
    public void theCurveFollowsTheMeasuredBenchTable() {
        double[][] table = {{0.90, 4}, {0.85, 6.23}, {0.80, 8.82}, {0.70, 14.08}};
        for (double[] row : table) {
            assertEquals(row[0], 1 / RepCurve.max(1, row[1], K), 0.012);
        }
    }

    @Test
    public void heavyAndVolumeDaysDoNotPullEachOtherDown() {
        StrengthState s = StrengthEstimator.start(RepCurve.max(130, 5, K), 0.05, 0.003, 0);
        s = StrengthEstimator.observe(s, 105, 8, 2, 2, false, 1, K, 4);
        double firstHeavy = 0;
        double lastHeavy = 0;
        for (int i = 2; i < 26; i++) {
            boolean heavy = i % 2 == 0;
            long day = i / 2 * 7 + (heavy ? 0 : 4);
            double max = LoadPicker.forSets(StrengthEstimator.predict(s, day).max(), heavy ? 3 : 4);
            LoadPicker.Target t = LoadPicker.pick(max, K, heavy ? 4 : 8, heavy ? 3 : 6, heavy ? 5 : 10, 2, 20, 2.5, 0);
            if (heavy) {
                firstHeavy = firstHeavy == 0 ? t.kg : firstHeavy;
                lastHeavy = t.kg;
            }
            s = StrengthEstimator.observe(s, t.kg, t.reps, 2, 2, false, 1, K, day);
        }
        assertTrue(lastHeavy >= firstHeavy);
        assertTrue(firstHeavy >= 120);
    }

    @Test
    public void aVeryStrongDayIsUsedNotThrownAway() {
        StrengthState s = StrengthEstimator.start(140, 0.04, 0.003, 0);
        StrengthState after = StrengthEstimator.observe(s, 100, 10, 5, 2, false, 1, K, 7);
        assertTrue(after.max() > StrengthEstimator.predict(s, 7).max());
        assertEquals(1, after.observations);
    }

    @Test
    public void withoutRecordedEffortTheEstimateMovesLess() {
        StrengthState s = StrengthEstimator.start(140, 0.04, 0.003, 0);
        double known = StrengthEstimator.observe(s, 125, 6, 2, 2, false, 1, K, 7).max();
        double unknown = StrengthEstimator.observe(s, 125, 6, null, 2, false, 1, K, 7).max();
        double expected = StrengthEstimator.predict(s, 7).max();
        assertTrue(Math.abs(unknown - expected) < Math.abs(known - expected));
    }

    @Test
    public void oneOddResultIsSoftenedTwoInARowAreBelieved() {
        StrengthState s = StrengthEstimator.start(140, 0.02, 0.003, 0);
        StrengthState one = StrengthEstimator.observe(s, 100, 3, null, 2, true, 1, K, 7);
        assertTrue(one.max() > 130);
        StrengthState two = StrengthEstimator.observe(one, 100, 3, null, 2, true, 1, K, 11);
        assertTrue(one.max() - two.max() > 140 - one.max());
    }

    @Test
    public void aFastBeginnerIsNeverEstimatedBelowWhatWasLifted() {
        StrengthState s = StrengthEstimator.start(RepCurve.max(40, 5, K), 0.06, 0.008, 0);
        for (int week = 1; week < 12; week++) {
            double kg = 40 + 2.5 * week;
            s = StrengthEstimator.observe(s, kg, 5, null, 2, false, 1, K, 7 * week);
            assertTrue(s.max() >= RepCurve.max(kg, 5, K * StrengthEstimator.PROOF_CURVE) - 1e-6);
        }
    }

    @Test
    public void oneEasyWorkoutDoesNotBreakTheChart() {
        StrengthState s = StrengthEstimator.start(110, 0.03, 0.003, 0);
        StrengthState after = StrengthEstimator.observe(s, 72.5, 5, null, 2, false, 1, K, 7);
        assertTrue(after.max() > 0.96 * 110);
    }

    @Test
    public void bigPlateStepsChangeRepsInsteadOfWaiting() {
        LoadPicker.Target before = LoadPicker.pick(139, K, 5, 4, 7, 2, 20, 5, 0);
        LoadPicker.Target after = LoadPicker.pick(143, K, 5, 4, 7, 2, 20, 5, 0);
        assertTrue(after.kg > before.kg || after.reps > before.reps);
        assertEquals(0, (after.kg - 20) % 5, 1e-9);
    }

    @Test
    public void theWatchNeverMakesTheDayHeavierAndNeverCutsMoreThanFivePercent() {
        assertEquals(1, DayForm.multiplier(null, null, null, null, DayForm.SLEEP_PER_HOUR), 0);
        assertEquals(1, DayForm.multiplier(-3.0, 3.0, -3.0, 1, DayForm.SLEEP_PER_HOUR), 0);
        assertTrue(DayForm.multiplier(9.0, -3.0, 3.0, 5, -0.02) >= 0.95 - 1e-9);
        assertEquals(0.979, DayForm.multiplier(3.0, null, null, null, DayForm.SLEEP_PER_HOUR), 1e-9);
    }

    @Test
    public void theSleepEffectStartsFromTheResearchAndMovesToThePerson() {
        assertEquals(DayForm.SLEEP_PER_HOUR, DayForm.learnSleepEffect(new double[0], new double[0]), 1e-12);
        double[] hours = new double[40];
        double[] weaker = new double[40];
        for (int i = 0; i < 40; i++) {
            hours[i] = i % 3 == 0 ? 2.5 : 0;
            weaker[i] = -0.015 * hours[i];
        }
        double learned = DayForm.learnSleepEffect(hours, weaker);
        assertTrue(learned < -0.0115 && learned > -0.015);
    }

    @Test
    public void theForecastIsARangeAndFartherGoalsAreLessLikely() {
        StrengthState s = StrengthEstimator.start(146, 0.02, 0.002, 0);
        GoalForecast near = GoalForecast.of(s, 0.002, 150, 5);
        GoalForecast far = GoalForecast.of(s, 0.002, 170, 22);
        assertTrue(near.low < near.expected && near.expected < near.high);
        assertTrue(near.chance > far.chance);
        assertTrue(far.chance >= 0 && near.chance <= 1);
    }

    @Test
    public void randomHistoriesNeverBreakTheRules() {
        Random random = new Random(1);
        for (int person = 0; person < 1000; person++) {
            StrengthState s = StrengthEstimator.start(40 + random.nextDouble() * 160, 0.06, 0.003, 0);
            double step = random.nextBoolean() ? 2.5 : 5;
            long day = 0;
            for (int i = 0; i < 60; i++) {
                day += 1 + random.nextInt(i % 20 == 19 ? 60 : 6);
                int aim = 1 + random.nextInt(10);
                double max = StrengthEstimator.predict(s, day).max();
                LoadPicker.Target t = LoadPicker.pick(max, K, aim, Math.max(1, aim - 2), aim + 2, 2, 20, step, 0);
                assertTrue(t.kg >= 20 && t.reps >= 1 && t.reps <= aim + 2);
                assertTrue(t.kg <= Math.max(20 + step, max * 1.0001));
                Integer rir = random.nextInt(3) == 0 ? null : random.nextInt(6);
                s = StrengthEstimator.observe(s, t.kg, Math.max(0, t.reps - random.nextInt(3)), rir, 2,
                        random.nextInt(10) == 0, 0.95 + random.nextDouble() * 0.05, K, day);
                assertTrue(s.max() > 10 && s.max() < 1000 && s.uncertainty() > 0);
            }
        }
    }
}
