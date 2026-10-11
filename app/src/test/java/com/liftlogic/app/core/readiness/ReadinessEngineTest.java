package com.liftlogic.app.core.readiness;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.model.BodyArea;
import com.liftlogic.app.core.readiness.ReadinessSnapshot.Component;
import com.liftlogic.app.core.readiness.ReadinessSnapshot.Domain;
import com.liftlogic.app.core.readiness.ReadinessSnapshot.Gap;
import com.liftlogic.app.core.readiness.ReadinessSnapshot.Reason;
import com.liftlogic.app.core.readiness.ReadinessSnapshot.Status;

import org.junit.Test;

import java.util.Arrays;

/**
 * Tests of the readiness_v2 rules: the worked examples of the specification,
 * missing data, a norm with zero spread, a changed device, stale data and the
 * rule that decides whether the number is shown.
 */
public class ReadinessEngineTest {
    private static final long DAY = 24 * 3600_000L;
    private static final long HOUR = 3600_000L;
    private static final long TODAY = 20_000;
    private static final long TODAY_START = TODAY * DAY;
    /** "Now" is 9:00 in the morning of the test day. */
    private static final long NOW = TODAY_START + 9 * HOUR;

    private final ReadinessEngine engine = new ReadinessEngine();

    private static ReadinessEngine.Input input() {
        ReadinessEngine.Input in = new ReadinessEngine.Input();
        in.asOfMillis = NOW;
        in.todayEpochDay = TODAY;
        in.todayStartMillis = TODAY_START;
        in.sleepTargetMinutes = 480;
        return in;
    }

    private static DayMetrics day(long daysAgo, Double sleepHours, Double hrv, Double pulse) {
        DayMetrics day = new DayMetrics(TODAY - daysAgo);
        if (sleepHours != null) {
            day.sleepMinutes = sleepHours * 60;
            day.sleepEndMillis = (TODAY - daysAgo) * DAY + 7 * HOUR;
        }
        day.hrvMs = hrv;
        day.hrvKey = "band|RMSSD";
        day.restingHr = pulse;
        day.restingHrKey = "band";
        return day;
    }

    private static CheckIn checkIn(int energy, int fatigue, int stress, long time) {
        CheckIn checkIn = new CheckIn();
        checkIn.setEnergy(energy);
        checkIn.setFatigue(fatigue);
        checkIn.setStress(stress);
        checkIn.setTimeMillis(time);
        return checkIn;
    }

    private static ReadinessSnapshot aggregate(Component... parts) {
        ReadinessSnapshot snapshot = new ReadinessSnapshot();
        snapshot.components.addAll(Arrays.asList(parts));
        ReadinessEngine.aggregate(snapshot);
        return snapshot;
    }

    private static Component part(Domain domain, Double score, double quality) {
        double weight = domain == Domain.SLEEP ? ReadinessConfig.W_SLEEP
                : domain == Domain.AUTONOMIC ? ReadinessConfig.W_AUTONOMIC
                : domain == Domain.WELLBEING ? ReadinessConfig.W_WELLBEING : ReadinessConfig.W_LOAD;
        return new Component(domain, score, quality, weight, Status.OK);
    }

    @Test
    public void allFourDomainsGive74point5ShownAs75() {
        ReadinessSnapshot snapshot = aggregate(part(Domain.SLEEP, 85.0, 1), part(Domain.AUTONOMIC, 70.0, 1),
                part(Domain.WELLBEING, 75.0, 1), part(Domain.LOAD, 60.0, 1));
        assertEquals(1.0, snapshot.coverage, 1e-9);
        assertEquals(74.5, snapshot.rawScore, 1e-9);
        assertEquals(75, snapshot.displayScore());
        // The category follows the shown number, so "75" is never called borderline.
        assertEquals(ReadinessSnapshot.Category.NORMAL, snapshot.category());
        assertTrue(snapshot.showScore);
    }

    @Test
    public void onlySleepAndCheckInGive80WithLimitedCoverage() {
        ReadinessSnapshot snapshot = aggregate(part(Domain.SLEEP, 85.0, 1), part(Domain.AUTONOMIC, null, 0),
                part(Domain.WELLBEING, 75.0, 1), part(Domain.LOAD, null, 0));
        assertEquals(0.60, snapshot.coverage, 1e-9);
        assertEquals(80.0, snapshot.rawScore, 1e-9);
        assertEquals(ReadinessSnapshot.Coverage.LIMITED, snapshot.coverageLevel());
        assertTrue(snapshot.showScore);
    }

    @Test
    public void hrvAloneNeverMakesAScore() {
        ReadinessSnapshot snapshot = aggregate(part(Domain.SLEEP, null, 0), part(Domain.AUTONOMIC, 90.0, 1),
                part(Domain.WELLBEING, null, 0), part(Domain.LOAD, null, 0));
        assertEquals(0.25, snapshot.coverage, 1e-9);
        assertFalse(snapshot.showScore);
    }

    @Test
    public void autonomicAndLoadWithoutSleepOrCheckInAreNotShown() {
        // Coverage would be only 0.40, and neither sleep nor a check-in is present.
        ReadinessSnapshot snapshot = aggregate(part(Domain.AUTONOMIC, 80.0, 1), part(Domain.LOAD, 80.0, 1));
        assertFalse(snapshot.showScore);
    }

    @Test
    public void nothingKnownGivesNullAndNotZero() {
        ReadinessSnapshot snapshot = engine.compute(input());
        assertNull(snapshot.rawScore);
        assertEquals(0, snapshot.coverage, 1e-9);
        assertFalse(snapshot.showScore);
    }

    @Test
    public void nightScoreLosesThirtyPointsPerMissingHour() {
        assertEquals(100, ReadinessEngine.nightScore(8, 8), 1e-9);
        assertEquals(70, ReadinessEngine.nightScore(7, 8), 1e-9);
        assertEquals(0, ReadinessEngine.nightScore(3, 8), 1e-9);
        // Sleeping longer than the target is not punished.
        assertEquals(100, ReadinessEngine.nightScore(10, 8), 1e-9);
    }

    @Test
    public void sleepMixesLastNightWithThreePreviousNights() {
        ReadinessEngine.Input in = input();
        in.days.add(day(0, 7.0, null, null));   // 70
        in.days.add(day(1, 8.0, null, null));   // 100
        in.days.add(day(2, 8.0, null, null));   // 100
        in.days.add(day(3, 6.0, null, null));   // 40
        in.days.add(day(4, 2.0, null, null));   // too old, not used
        Component sleep = engine.compute(in).component(Domain.SLEEP);
        assertEquals(0.7 * 70 + 0.3 * 80, sleep.score, 1e-9);
        assertEquals(1.0, sleep.quality, 1e-9);
    }

    @Test
    public void sleepWithoutPreviousNightsUsesLastNightWithLowerQuality() {
        ReadinessEngine.Input in = input();
        in.days.add(day(0, 7.0, null, null));
        Component sleep = engine.compute(in).component(Domain.SLEEP);
        assertEquals(70, sleep.score, 1e-9);
        assertEquals(0.7, sleep.quality, 1e-9);
    }

    @Test
    public void manualSleepHasLowerQualityThanDeviceSleep() {
        ReadinessEngine.Input in = input();
        DayMetrics today = day(0, 8.0, null, null);
        today.sleepSourceQuality = ReadinessConfig.SOURCE_MANUAL;
        today.sleepEndMillis = 0;
        in.days.add(today);
        assertEquals(0.49, engine.compute(in).component(Domain.SLEEP).quality, 1e-9);
    }

    @Test
    public void sleepThatEndedMoreThanADayAgoIsStale() {
        ReadinessEngine.Input in = input();
        DayMetrics today = day(0, 8.0, null, null);
        today.sleepEndMillis = NOW - 25 * HOUR;
        in.days.add(today);
        Component sleep = engine.compute(in).component(Domain.SLEEP);
        assertNull(sleep.score);
        assertEquals(Status.STALE, sleep.status);
    }

    @Test
    public void sleepThatEndsAfterTheMomentOfTheScoreIsNotUsed() {
        ReadinessEngine.Input in = input();
        DayMetrics today = day(0, 8.0, null, null);
        today.sleepEndMillis = NOW + HOUR;
        in.days.add(today);
        assertNull(engine.compute(in).component(Domain.SLEEP).score);
    }

    @Test
    public void moreSleepNeverLowersTheSleepScore() {
        double previous = -1;
        for (double hours = 3; hours <= 10; hours += 0.5) {
            double score = ReadinessEngine.nightScore(hours, 8);
            assertTrue(score >= previous);
            previous = score;
        }
    }

    private static ReadinessEngine.Input withBaseline(int days, double hrv, double pulse) {
        ReadinessEngine.Input in = input();
        for (int i = 1; i <= days; i++) {
            in.days.add(day(i, null, hrv, pulse));
        }
        return in;
    }

    @Test
    public void valueAtTheNormScores75EvenWhenTheNormHasZeroSpread() {
        // Every baseline day is identical, so MAD is 0. The floors prevent a division by zero.
        ReadinessEngine.Input in = withBaseline(21, 50, 55);
        in.days.add(day(0, null, 50.0, 55.0));
        ReadinessSnapshot snapshot = engine.compute(in);
        assertEquals(75, snapshot.hrvScore, 1e-9);
        assertEquals(75, snapshot.restingHrScore, 1e-9);
        assertEquals(1.0, snapshot.component(Domain.AUTONOMIC).quality, 1e-9);
    }

    @Test
    public void lowHrvAndHighPulseLowerTheScore() {
        ReadinessEngine.Input in = withBaseline(21, 50, 55);
        in.days.add(day(0, null, 40.0, 61.0));
        ReadinessSnapshot snapshot = engine.compute(in);
        // ln(40/50) / 0.08 = -2.79 -> 75 - 15 * 2.79
        assertEquals(75 + 15 * (Math.log(40.0 / 50) / 0.08), snapshot.hrvScore, 1e-6);
        // (61 - 55) / 3 = 2 -> 75 - 30
        assertEquals(45, snapshot.restingHrScore, 1e-9);
        assertTrue(snapshot.has(Reason.HRV_BELOW_NORM));
        assertTrue(snapshot.has(Reason.RHR_ABOVE_NORM));
    }

    @Test
    public void hrvFarAboveTheNormGivesOnlyALimitedBonus() {
        ReadinessEngine.Input in = withBaseline(21, 50, 55);
        in.days.add(day(0, null, 90.0, 55.0));
        ReadinessSnapshot snapshot = engine.compute(in);
        assertEquals(90, snapshot.hrvScore, 1e-9);
        assertTrue(snapshot.has(Reason.HRV_UNUSUALLY_HIGH));
    }

    @Test
    public void fewerThanSevenBaselineDaysGiveNoAutonomicScore() {
        ReadinessEngine.Input in = withBaseline(6, 50, 55);
        in.days.add(day(0, null, 50.0, 55.0));
        Component autonomic = engine.compute(in).component(Domain.AUTONOMIC);
        assertNull(autonomic.score);
        assertEquals(Status.NO_BASELINE, autonomic.status);
    }

    @Test
    public void baselineMaturityGrowsInSteps() {
        assertEquals(0, ReadinessEngine.maturity(6), 0);
        assertEquals(0.6, ReadinessEngine.maturity(7), 0);
        assertEquals(0.6, ReadinessEngine.maturity(13), 0);
        assertEquals(0.85, ReadinessEngine.maturity(14), 0);
        assertEquals(1, ReadinessEngine.maturity(21), 0);
    }

    @Test
    public void aNewDeviceStartsItsOwnBaseline() {
        // 21 days from the old band, today from a new watch with another method.
        ReadinessEngine.Input in = withBaseline(21, 50, 55);
        DayMetrics today = day(0, null, 30.0, null);
        today.hrvKey = "watch|SDNN";
        in.days.add(today);
        ReadinessSnapshot snapshot = engine.compute(in);
        assertEquals(0, snapshot.hrvBaselineDays);
        assertNull(snapshot.hrvScore);
    }

    @Test
    public void zeroHrvIsNotData() {
        ReadinessEngine.Input in = withBaseline(21, 50, 55);
        in.days.add(day(0, null, 0.0, null));
        assertNull(engine.compute(in).hrvScore);
    }

    @Test
    public void illDaysAreNotPartOfTheNorm() {
        ReadinessEngine.Input in = withBaseline(7, 50, 55);
        in.days.get(0).excludedFromBaseline = true;
        in.days.add(day(0, null, 50.0, 55.0));
        assertEquals(6, engine.compute(in).hrvBaselineDays);
    }

    @Test
    public void todayIsNotPartOfItsOwnNorm() {
        ReadinessEngine.Input in = withBaseline(7, 50, 55);
        in.days.add(day(0, null, 20.0, 55.0));
        assertEquals(7, engine.compute(in).hrvBaselineDays);
    }

    @Test
    public void checkInScoreIsTheAverageOfTheThreeScales() {
        ReadinessEngine.Input in = input();
        in.checkIn = checkIn(4, 2, 3, NOW - HOUR);   // 75, 75, 50
        Component wellbeing = engine.compute(in).component(Domain.WELLBEING);
        assertEquals(200.0 / 3, wellbeing.score, 1e-9);
        assertEquals(1.0, wellbeing.quality, 1e-9);
    }

    @Test
    public void partlyAnsweredCheckInHasLowerQualityAndNoInventedAnswers() {
        ReadinessEngine.Input in = input();
        in.checkIn = checkIn(5, 0, 0, NOW - HOUR);
        Component wellbeing = engine.compute(in).component(Domain.WELLBEING);
        assertEquals(100, wellbeing.score, 1e-9);
        assertEquals(1.0 / 3, wellbeing.quality, 1e-9);
    }

    @Test
    public void checkInOlderThanTwelveHoursIsStale() {
        ReadinessEngine.Input in = input();
        in.checkIn = checkIn(5, 1, 1, NOW - 13 * HOUR);
        Component wellbeing = engine.compute(in).component(Domain.WELLBEING);
        assertNull(wellbeing.score);
        assertEquals(Status.STALE, wellbeing.status);
    }

    @Test
    public void symptomsAreKeptApartFromTheScore() {
        ReadinessEngine.Input in = input();
        in.days.add(day(0, 8.0, null, null));
        in.days.add(day(1, 8.0, null, null));
        in.days.add(day(2, 8.0, null, null));
        in.days.add(day(3, 8.0, null, null));
        in.checkIn = checkIn(5, 1, 1, NOW - HOUR);
        in.checkIn.setAcuteSymptoms(true);
        ReadinessSnapshot snapshot = engine.compute(in);
        // The number is high, and still the advice is to get help, not to train.
        assertEquals(100, snapshot.displayScore());
        assertTrue(snapshot.has(Reason.ACUTE_SYMPTOMS));
        assertEquals(TrainingAdvisor.Level.SEEK_HELP, new TrainingAdvisor().suggest(snapshot));
    }

    @Test
    public void painFromTheMorningStillCountsInTheEvening() {
        ReadinessEngine.Input in = input();
        in.asOfMillis = TODAY_START + 21 * HOUR;
        in.checkIn = checkIn(5, 1, 1, TODAY_START + 7 * HOUR);
        in.checkIn.setPain(true);
        in.checkIn.setPainAreas(Arrays.asList("KNEE"));
        ReadinessSnapshot snapshot = engine.compute(in);
        assertTrue(snapshot.has(Reason.PAIN));
        assertEquals(Arrays.asList(BodyArea.KNEE), snapshot.painAreas);
        // The energy and stress of the morning are still too old for the score.
        assertNull(snapshot.component(Domain.WELLBEING).score);
    }

    @Test
    public void painFromYesterdayMorningIsNotCarriedOver() {
        ReadinessEngine.Input in = input();
        in.checkIn = checkIn(5, 1, 1, NOW - DAY);
        in.checkIn.setPain(true);
        assertFalse(engine.compute(in).has(Reason.PAIN));
    }

    @Test
    public void residualLoadDecaysWithTime() {
        LoadSession session = new LoadSession(NOW - 36 * HOUR, 60, 7.0);
        assertEquals(420 * Math.exp(-1), ReadinessEngine.residualLoad(Arrays.asList(session), NOW), 1e-9);
    }

    @Test
    public void sessionWithoutRpeAddsNoInventedLoad() {
        LoadSession session = new LoadSession(NOW - HOUR, 60, null);
        assertEquals(0, ReadinessEngine.residualLoad(Arrays.asList(session), NOW), 1e-9);
    }

    @Test
    public void loadNeedsFourteenDaysOfLog() {
        ReadinessEngine.Input in = input();
        in.logStartEpochDay = TODAY - 10;
        in.sessions.add(new LoadSession(NOW - DAY, 60, 6.0));
        Component load = engine.compute(in).component(Domain.LOAD);
        assertNull(load.score);
        assertEquals(Status.NO_BASELINE, load.status);
    }

    @Test
    public void unusuallyHighLoadLowersTheLoadScore() {
        ReadinessEngine.Input in = input();
        in.logStartEpochDay = TODAY - 40;
        // A steady habit: one moderate session every second day ...
        for (int daysAgo = 4; daysAgo <= 34; daysAgo += 2) {
            in.sessions.add(new LoadSession(NOW - daysAgo * DAY, 60, 5.0));
        }
        ReadinessSnapshot calm = engine.compute(in);
        // ... and then three very hard days in a row.
        in.sessions.add(new LoadSession(NOW - 3 * HOUR, 120, 9.0));
        in.sessions.add(new LoadSession(NOW - DAY, 120, 9.0));
        in.sessions.add(new LoadSession(NOW - 2 * DAY, 120, 9.0));
        ReadinessSnapshot loaded = engine.compute(in);
        assertNotNull(calm.component(Domain.LOAD).score);
        assertTrue(loaded.component(Domain.LOAD).score < calm.component(Domain.LOAD).score);
        assertTrue(loaded.has(Reason.LOAD_ABOVE_BASELINE));
    }

    @Test
    public void missingRpeInTheLastWeekMakesTheLoadDomainPartialOrAbsent() {
        ReadinessEngine.Input in = input();
        in.logStartEpochDay = TODAY - 40;
        for (int daysAgo = 8; daysAgo <= 34; daysAgo += 2) {
            in.sessions.add(new LoadSession(NOW - daysAgo * DAY, 60, 5.0));
        }
        in.sessions.add(new LoadSession(NOW - 5 * DAY, 60, null));
        in.sessions.add(new LoadSession(NOW - DAY, 60, 6.0));
        assertEquals(0.7, engine.compute(in).component(Domain.LOAD).quality, 1e-9);

        // Before, a fresh unanswered workout next to an answered one was summed as zero load.
        in.sessions.add(new LoadSession(NOW - 2 * DAY, 60, null));
        ReadinessSnapshot skipped = engine.compute(in);
        assertNull(skipped.component(Domain.LOAD).score);
        assertTrue(skipped.unratedRecently);
    }

    /** What a user without a watch really has: a typed night, today's answers and rated workouts. */
    private static ReadinessEngine.Input withoutAWatch(int daysOfLog) {
        ReadinessEngine.Input in = input();
        DayMetrics today = day(0, 7.5, null, null);
        today.sleepSourceQuality = ReadinessConfig.SOURCE_MANUAL;
        today.sleepEndMillis = 0;
        in.days.add(today);
        in.checkIn = checkIn(4, 2, 2, NOW - HOUR);
        in.logStartEpochDay = TODAY - daysOfLog;
        for (int daysAgo = 1; daysAgo <= daysOfLog; daysAgo += 2) {
            in.sessions.add(new LoadSession(TODAY_START - (daysAgo - 1) * DAY - 5 * HOUR, 60, 7.0));
        }
        return in;
    }

    @Test
    public void aCheckInTypedSleepAndRatedWorkoutsGiveAScoreWithoutAWatch() {
        ReadinessSnapshot snapshot = engine.compute(withoutAWatch(14));
        assertTrue("coverage " + snapshot.coverage, snapshot.showScore);
        assertTrue(snapshot.gaps.isEmpty());
        assertFalse(snapshot.usesBodySignals);
    }

    @Test
    public void unratedWorkoutsGiveNoScoreAndSayWhy() {
        ReadinessEngine.Input in = withoutAWatch(20);
        for (int i = 0; i < in.sessions.size(); i++) {
            LoadSession rated = in.sessions.get(i);
            in.sessions.set(i, new LoadSession(rated.endMillis, rated.durationMinutes, null));
        }
        ReadinessSnapshot snapshot = engine.compute(in);
        assertFalse(snapshot.showScore);
        assertEquals(Arrays.asList(Gap.RATE_WORKOUT), snapshot.gaps);
    }

    @Test
    public void aSkippedAnswerIsNeverZeroLoad() {
        ReadinessEngine.Input in = withoutAWatch(20);
        in.sessions.set(0, new LoadSession(in.sessions.get(0).endMillis, 60, null));
        ReadinessSnapshot skipped = engine.compute(in);
        assertNull(skipped.component(Domain.LOAD).score);
        assertNull(skipped.loadNow);

        // A real zero is an answer.
        in.sessions.set(0, new LoadSession(in.sessions.get(0).endMillis, 60, 0.0));
        assertNotNull(engine.compute(in).component(Domain.LOAD).score);
    }

    @Test
    public void aShortLogSaysHowManyDaysAreLeft() {
        ReadinessSnapshot snapshot = engine.compute(withoutAWatch(9));
        assertFalse(snapshot.showScore);
        assertEquals(Arrays.asList(Gap.LOAD_DAYS), snapshot.gaps);
        assertEquals(5, snapshot.loadDaysLeft);
    }

    @Test
    public void theFirstAnswersAfterALongUnratedHistoryAreNotAFalseSpike() {
        ReadinessEngine.Input in = withoutAWatch(60);
        in.sessions.clear();
        for (int daysAgo = 1; daysAgo <= 60; daysAgo += 2) {
            in.sessions.add(new LoadSession(TODAY_START - (daysAgo - 1) * DAY - 5 * HOUR, 60, daysAgo < 5 ? 7.0 : null));
        }
        ReadinessSnapshot snapshot = engine.compute(in);
        assertFalse(snapshot.has(Reason.LOAD_ABOVE_BASELINE));
        assertFalse(snapshot.showScore);
        assertTrue(snapshot.loadDaysLeft > 0);
    }

    @Test
    public void aNormalWorkoutIsNotCalledUnusual() {
        ReadinessEngine.Input in = withoutAWatch(28);
        // One hour after the same workout as always.
        in.asOfMillis = TODAY_START + 20 * HOUR;
        in.sessions.add(new LoadSession(TODAY_START + 19 * HOUR, 60, 7.0));
        assertFalse(engine.compute(in).has(Reason.LOAD_ABOVE_BASELINE));
    }

    @Test
    public void deviceSleepAndCheckInWithoutHrvGiveALimitedScore() {
        ReadinessEngine.Input in = input();
        for (int i = 0; i <= 3; i++) {
            in.days.add(day(i, 7.5, null, null));
        }
        in.checkIn = checkIn(4, 2, 2, NOW - HOUR);
        ReadinessSnapshot snapshot = engine.compute(in);
        assertTrue(snapshot.showScore);
        assertEquals(0.60, snapshot.coverage, 1e-9);
        assertFalse(snapshot.usesBodySignals);
        // 85 from sleep and 75 from the check-in, equal weights.
        assertEquals(80, snapshot.displayScore());
    }

    @Test
    public void manualSleepAndCheckInAloneStayBelowTheCoverageToShow() {
        ReadinessEngine.Input in = input();
        DayMetrics today = day(0, 8.0, null, null);
        today.sleepSourceQuality = ReadinessConfig.SOURCE_MANUAL;
        today.sleepEndMillis = 0;
        in.days.add(today);
        in.checkIn = checkIn(5, 1, 1, NOW - HOUR);
        ReadinessSnapshot snapshot = engine.compute(in);
        assertFalse(snapshot.showScore);
        // The parts are still there for the screen to show.
        assertNotNull(snapshot.component(Domain.SLEEP).score);
        assertNotNull(snapshot.component(Domain.WELLBEING).score);
        assertEquals(TrainingAdvisor.Level.NEED_CHECK_IN, new TrainingAdvisor().suggest(snapshot));
    }

    @Test
    public void highHrvWithBadFeelingIsShownAsADisagreement() {
        ReadinessEngine.Input in = withBaseline(21, 50, 55);
        in.days.add(day(0, null, 90.0, 55.0));
        in.checkIn = checkIn(1, 5, 5, NOW - HOUR);
        assertTrue(engine.compute(in).has(Reason.SIGNALS_DISAGREE));
    }

    @Test
    public void borderlineScoreNeedsConfirmedFatigueBeforeVolumeIsCut() {
        TrainingAdvisor advisor = new TrainingAdvisor();
        ReadinessSnapshot snapshot = aggregate(part(Domain.SLEEP, 60.0, 1), part(Domain.WELLBEING, 70.0, 1));
        assertEquals(TrainingAdvisor.Level.WARM_UP_AND_SEE, advisor.suggest(snapshot));
        snapshot.reasons.add(Reason.HIGH_FATIGUE);
        assertEquals(TrainingAdvisor.Level.REDUCE_VOLUME, advisor.suggest(snapshot));
    }

    @Test
    public void lowScoreWithSeveralBadSignalsSuggestsALightSession() {
        ReadinessSnapshot snapshot = aggregate(part(Domain.SLEEP, 40.0, 1), part(Domain.WELLBEING, 40.0, 1));
        snapshot.reasons.add(Reason.SLEEP_BELOW_TARGET);
        snapshot.reasons.add(Reason.LOW_ENERGY);
        assertEquals(TrainingAdvisor.Level.LIGHT_OR_MOVE, new TrainingAdvisor().suggest(snapshot));
    }

    @Test
    public void normalScoreChangesNothing() {
        TrainingAdvisor advisor = new TrainingAdvisor();
        ReadinessSnapshot snapshot = aggregate(part(Domain.SLEEP, 90.0, 1), part(Domain.WELLBEING, 90.0, 1));
        assertEquals(TrainingAdvisor.Level.AS_PLANNED, advisor.suggest(snapshot));
        assertNull(advisor.adviceFor(TrainingAdvisor.Level.AS_PLANNED));
        assertNull(advisor.adviceFor(TrainingAdvisor.Level.NEED_CHECK_IN));
    }
}
