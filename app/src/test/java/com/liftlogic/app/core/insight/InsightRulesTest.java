package com.liftlogic.app.core.insight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liftlogic.app.core.body.BodyLedger;
import com.liftlogic.app.core.body.BodyMetric;
import com.liftlogic.app.core.body.Measurement;
import com.liftlogic.app.core.nutrition.NutritionDay;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Personal baselines, food completeness, sleep nights, food reconciliation
 * and the ranking of insights, with the fixtures of the feature brief.
 */
public class InsightRulesTest {
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final long TODAY = LocalDate.of(2026, 11, 29).toEpochDay();

    private static List<PersonalBaseline.Day> nights(int count, String method) {
        List<PersonalBaseline.Day> days = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            days.add(new PersonalBaseline.Day(TODAY - i, 420 + i, method));
        }
        return days;
    }

    @Test
    public void sixDaysGiveNoBaselineSevenGiveAMedian() {
        assertNull(PersonalBaseline.of(nights(6, "w|asleep"), TODAY, "w|asleep").median);
        PersonalBaseline.Result seven = PersonalBaseline.of(nights(7, "w|asleep"), TODAY, "w|asleep");
        assertEquals(424.0, seven.median, 0);
        assertEquals(7, seven.comparableDays);
        assertEquals(TODAY - 28, seven.fromDay);
        assertEquals(TODAY - 1, seven.toDay);
    }

    @Test
    public void theAssessedDayAndOtherMethodsAreLeftOut() {
        List<PersonalBaseline.Day> days = nights(7, "old|session");
        days.add(new PersonalBaseline.Day(TODAY, 100, "new|asleep"));
        PersonalBaseline.Result result = PersonalBaseline.of(days, TODAY, "new|asleep");
        assertNull(result.median);
        assertEquals(7, result.otherMethodDays);
        assertEquals(0, result.comparableDays);
    }

    private static NutritionDay food(Double kcal, Double protein, boolean complete) {
        NutritionDay day = new NutritionDay();
        day.setKcal(kcal);
        day.setProteinG(protein);
        day.setComplete(complete);
        return day;
    }

    @Test
    public void threeCompleteAndFourPartialDaysAreNotRepresentative() {
        Map<Long, NutritionDay> days = new HashMap<>();
        for (int i = 0; i < 3; i++) {
            days.put(TODAY - 1 - i, food(2400.0, 150.0, true));
        }
        for (int i = 3; i < 7; i++) {
            days.put(TODAY - 1 - i, food(900.0, null, false));
        }
        FoodWeek.Average energy = FoodWeek.average(days::get, FoodWeek.Nutrient.ENERGY, TODAY - 1);
        assertNull(energy.average);
        assertEquals(3, energy.completeDays);
        assertEquals(4, energy.partialDays);

        // A fourth complete day with protein: eligible for protein only when energy is missing that day.
        days.put(TODAY - 4, food(null, 160.0, true));
        FoodWeek.Average protein = FoodWeek.average(days::get, FoodWeek.Nutrient.PROTEIN, TODAY - 1);
        assertNotNull(protein.average);
        assertEquals(152.5, protein.average, 1e-9);
        assertEquals(4, protein.completeDaysWithField);
        assertNull(FoodWeek.average(days::get, FoodWeek.Nutrient.ENERGY, TODAY - 1).average);
    }

    @Test
    public void zeroIsARealNumberButMissingIsNot() {
        Map<Long, NutritionDay> days = new HashMap<>();
        for (int i = 0; i < 4; i++) {
            days.put(TODAY - 1 - i, food(2000.0, i == 0 ? 0.0 : 100.0, true));
        }
        assertEquals(75.0, FoodWeek.average(days::get, FoodWeek.Nutrient.PROTEIN, TODAY - 1).average, 1e-9);
        assertNull(FoodWeek.average(days::get, FoodWeek.Nutrient.FAT, TODAY - 1).average);
    }

    private static FoodReconciler.Entry meal(String origin, String id, int hour, Double kcal, Double protein) {
        long at = LocalDate.ofEpochDay(TODAY).atTime(hour, 0).atZone(BERLIN).toInstant().toEpochMilli();
        return new FoodReconciler.Entry(origin, id, at, ZoneOffset.ofHours(1), kcal, protein, null, null, at);
    }

    @Test
    public void duplicateSourcesStayApartAndRetriesDoNotChangeTheTotal() {
        List<FoodReconciler.Entry> read = new ArrayList<>();
        read.add(meal("cronometer", "a", 8, 500.0, null));
        read.add(meal("cronometer", "b", 13, 700.0, null));
        read.add(meal("relay", "x", 8, 500.0, 30.0));
        read.add(meal("relay", "y", 13, 700.0, 40.0));
        // The same page read twice by a retry.
        read.add(meal("cronometer", "a", 8, 500.0, null));
        Map<String, Map<Long, NutritionDay>> totals = FoodReconciler.totals(read, BERLIN);
        NutritionDay chosen = totals.get("cronometer").get(TODAY);
        assertEquals(1200.0, chosen.getKcal(), 0);
        assertNull("missing protein stays unknown", chosen.getProteinG());
        assertEquals(70.0, totals.get("relay").get(TODAY).getProteinG(), 0);

        // The source corrects meal b later: a fresh read gives the corrected total.
        List<FoodReconciler.Entry> corrected = new ArrayList<>();
        corrected.add(meal("cronometer", "a", 8, 500.0, null));
        corrected.add(meal("cronometer", "b", 13, 650.0, null));
        assertEquals(1150.0, FoodReconciler.totals(corrected, BERLIN).get("cronometer").get(TODAY).getKcal(), 0);
    }

    private static long at(int year, int month, int day, int hour, int minute, ZoneId zone) {
        return LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli();
    }

    @Test
    public void overnightSleepBelongsToTheWakeUpDayAndNapsStayApart() {
        List<SleepNights.Session> sessions = new ArrayList<>();
        sessions.add(new SleepNights.Session("watch", "n1", at(2026, 11, 28, 23, 0, BERLIN),
                at(2026, 11, 29, 7, 0, BERLIN), ZoneOffset.ofHours(1), true, 30));
        sessions.add(new SleepNights.Session("watch", "nap", at(2026, 11, 29, 14, 0, BERLIN),
                at(2026, 11, 29, 14, 40, BERLIN), ZoneOffset.ofHours(1), false, 0));
        // The same night written again by a re-sync: one night.
        sessions.add(new SleepNights.Session("watch", "n1-copy", at(2026, 11, 28, 23, 5, BERLIN),
                at(2026, 11, 29, 6, 55, BERLIN), ZoneOffset.ofHours(1), true, 30));
        SleepNights.Result result = SleepNights.reconcile(sessions, null, BERLIN);
        assertEquals(1, result.nights.size());
        SleepNights.Night night = result.nights.get(0);
        assertEquals(TODAY, night.wakeDay);
        assertEquals(450.0, night.minutes, 1e-9);
        assertEquals(SleepNights.METHOD_ASLEEP, night.method);
        assertEquals(1, night.naps);
        assertEquals(40.0, night.napMinutes, 1e-9);
    }

    @Test
    public void daylightSavingNightHasItsRealLength() {
        // Clocks go back at 03:00 on 25 Oct 2026 in Berlin: 23:00 to 07:00 is 9 real hours.
        List<SleepNights.Session> sessions = new ArrayList<>();
        sessions.add(new SleepNights.Session("watch", "dst", at(2026, 10, 24, 23, 0, BERLIN),
                at(2026, 10, 25, 7, 0, BERLIN), null, false, 0));
        SleepNights.Night night = SleepNights.reconcile(sessions, null, BERLIN).nights.get(0);
        assertEquals(540.0, night.minutes, 1e-9);
        assertEquals(SleepNights.METHOD_SESSION, night.method);
        assertEquals(LocalDate.of(2026, 10, 25).toEpochDay(), night.wakeDay);
    }

    @Test
    public void travelUsesTheRecordedOffsetOfTheWakeUp() {
        // Woke at 06:30 in Tokyo (UTC+9); that is still the previous evening in Berlin.
        ZoneId tokyo = ZoneId.of("Asia/Tokyo");
        List<SleepNights.Session> sessions = new ArrayList<>();
        sessions.add(new SleepNights.Session("watch", "t", at(2026, 11, 28, 23, 0, tokyo),
                at(2026, 11, 29, 6, 30, tokyo), ZoneOffset.ofHours(9), false, 0));
        assertEquals(TODAY, SleepNights.reconcile(sessions, null, BERLIN).nights.get(0).wakeDay);
    }

    @Test
    public void oneSourcePerKindAndTheUsersChoiceWins() {
        List<SleepNights.Session> sessions = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            sessions.add(new SleepNights.Session("a", "a" + i, at(2026, 11, 20 + i, 23, 0, BERLIN),
                    at(2026, 11, 21 + i, 7, 0, BERLIN), null, false, 0));
        }
        sessions.add(new SleepNights.Session("b", "b0", at(2026, 11, 20, 23, 0, BERLIN),
                at(2026, 11, 21, 6, 0, BERLIN), null, false, 0));
        assertEquals("a", SleepNights.reconcile(sessions, null, BERLIN).origin);
        SleepNights.Result chosen = SleepNights.reconcile(sessions, "b", BERLIN);
        assertEquals("b", chosen.origin);
        assertEquals(1, chosen.nights.size());
        assertEquals(Integer.valueOf(3), chosen.nightsByOrigin.get("a"));
    }

    private static SleepNights.Night night(long day, double minutes) {
        return new SleepNights.Night(day, "watch", minutes, SleepNights.METHOD_ASLEEP, 0, 0, 0);
    }

    private static InsightEngine.Input sleepInput(int previousDays, double lastNight) {
        InsightEngine.Input in = new InsightEngine.Input();
        in.today = TODAY;
        for (int i = 1; i <= previousDays; i++) {
            in.nights.add(night(TODAY - i, 450));
        }
        in.nights.add(night(TODAY, lastNight));
        return in;
    }

    @Test
    public void sleepPromptNeedsSevenComparableDays() {
        assertTrue(InsightEngine.candidates(sleepInput(6, 300)).isEmpty());
        List<Insight> seven = InsightEngine.candidates(sleepInput(7, 300));
        assertEquals(1, seven.size());
        assertEquals(Insight.Kind.SLEEP_VS_USUAL, seven.get(0).kind);
        assertEquals(450.0, seven.get(0).reference, 0);
        assertEquals(7, seven.get(0).coverageDays);
    }

    @Test
    public void lowEnergyAfterAUsualNightPutsTheUserFirst() {
        InsightEngine.Input in = sleepInput(10, 455);
        in.energyToday = 2;
        Insight insight = InsightEngine.candidates(in).get(0);
        assertEquals(Insight.Kind.LOW_ENERGY_USUAL_SLEEP, insight.kind);
        assertEquals(Insight.Action.OPEN_CHECK_IN, insight.action);
    }

    @Test
    public void hiddenTopicStaysHiddenAcrossReloads() {
        InsightPrefs prefs = new InsightPrefs();
        prefs.hide(Insight.Topic.SLEEP);
        assertNull(InsightEngine.forToday(sleepInput(10, 300), prefs));
        assertNull(InsightEngine.forToday(sleepInput(10, 300), prefs));
        prefs.show(Insight.Topic.SLEEP);
        assertNotNull(InsightEngine.forToday(sleepInput(10, 300), prefs));
    }

    @Test
    public void ignoredInsightStaysForTheDayThenRestsThenReturns() {
        InsightPrefs prefs = new InsightPrefs();
        InsightEngine.Input in = sleepInput(10, 300);
        assertNotNull(InsightEngine.forToday(in, prefs));
        assertNotNull("same day, same prompt", InsightEngine.forToday(in, prefs));
        InsightEngine.Input tomorrow = sleepInput(10, 300);
        tomorrow.today = TODAY + 1;
        tomorrow.nights.add(night(TODAY + 1, 300));
        assertNull("ignored: rests for a day", InsightEngine.forToday(tomorrow, prefs));
        assertEquals(InsightPrefs.Reason.IGNORED, prefs.suppressedReason.get("SLEEP_VS_USUAL"));
        InsightEngine.Input later = sleepInput(10, 300);
        later.today = TODAY + 2;
        later.nights.add(night(TODAY + 2, 300));
        assertNotNull(InsightEngine.forToday(later, prefs));
    }

    @Test
    public void dismissedInsightRestsForAWeek() {
        InsightPrefs prefs = new InsightPrefs();
        prefs.dismiss("SLEEP_VS_USUAL", TODAY);
        assertTrue(prefs.suppressed("SLEEP_VS_USUAL", TODAY + 7));
        assertFalse(prefs.suppressed("SLEEP_VS_USUAL", TODAY + 8));
        prefs.lessLikeThis(Insight.Topic.FOOD, "FOOD_NEEDS_COMPLETE_DAYS", TODAY);
        assertEquals(0.5, prefs.weight(Insight.Topic.FOOD), 0);
        prefs.reset();
        assertEquals(1.0, prefs.weight(Insight.Topic.FOOD), 0);
        assertFalse(prefs.suppressed("SLEEP_VS_USUAL", TODAY));
    }

    @Test
    public void safetyBranchSuppressesPersonalTips() {
        InsightEngine.Input in = sleepInput(10, 300);
        in.safetyActive = true;
        assertTrue(InsightEngine.candidates(in).isEmpty());
    }

    @Test
    public void weightChangeAloneOnlyOpensTheBodyScreen() {
        InsightEngine.Input in = new InsightEngine.Input();
        in.today = TODAY;
        List<Measurement> all = new ArrayList<>();
        double[] kg = {80.0, 80.2, 80.4, 80.6, 80.8, 81.0};
        long[] ago = {12, 10, 8, 5, 3, 1};
        for (int i = 0; i < kg.length; i++) {
            long when = LocalDate.ofEpochDay(TODAY - ago[i]).atTime(7, 0).atZone(BERLIN).toInstant().toEpochMilli();
            all.add(Measurement.manual("w" + i, BodyMetric.WEIGHT, null, kg[i], when, BERLIN));
        }
        in.weightDays = BodyLedger.daily(all, "WEIGHT", null, null);
        in.nutritionGoal = "LOSE";
        List<Insight> found = InsightEngine.candidates(in);
        assertEquals(1, found.size());
        Insight weight = found.get(0);
        assertEquals(Insight.Kind.WEIGHT_WEEK_CHANGE, weight.kind);
        assertEquals(Insight.Action.OPEN_BODY, weight.action);
        assertEquals(0.6, weight.change(), 1e-9);
        assertEquals(3, weight.coverageDays);
        assertEquals(3, weight.secondaryCoverage);
    }

    @Test
    public void foodTargetComparisonNeedsAnExplicitTarget() {
        Map<Long, NutritionDay> days = new HashMap<>();
        for (int i = 1; i <= 4; i++) {
            days.put(TODAY - i, food(2600.0, 100.0, true));
        }
        InsightEngine.Input in = new InsightEngine.Input();
        in.today = TODAY;
        in.food = days::get;
        assertTrue("no saved target: no comparison", InsightEngine.candidates(in).isEmpty());
        in.proteinTarget = 150;
        Insight insight = InsightEngine.candidates(in).get(0);
        assertEquals(Insight.Kind.FOOD_AVERAGE_VS_TARGET, insight.kind);
        assertEquals("g", insight.unit);
        assertEquals(4, insight.coverageDays);
    }
}
