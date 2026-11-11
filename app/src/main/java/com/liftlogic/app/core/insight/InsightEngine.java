package com.liftlogic.app.core.insight;

import com.liftlogic.app.core.body.BodyLedger;
import com.liftlogic.app.core.nutrition.NutritionDay;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.LongFunction;

/**
 * The small, deterministic layer that Today, Progress and Coach share: it
 * reads normalized observations and returns a few dated insights with their
 * evidence, ranked for one screen.
 *
 * Ranking = relevance to the screen x the user's goal x quality of the
 * evidence x the user's topic preferences. Hidden topics and resting insights
 * are left out. When a safety answer of the check-in is active (pain, illness,
 * acute symptoms) nothing is suggested: the app's reviewed safety guidance
 * comes first and is not mixed with personal tips.
 *
 * Nothing here changes a target, a program or a setting. An insight can only
 * open a screen where the user decides. A change of body weight alone never
 * produces a diet or training suggestion. Pure Java, tested on the computer.
 */
public final class InsightEngine {
    public enum Screen { TODAY, PROGRESS_BODY, COACH }

    /** Everything the rules read. Missing parts are simply skipped. */
    public static final class Input {
        public long today;
        public Screen screen = Screen.TODAY;
        /** MAINTAIN, LOSE or GAIN, as the user saved it. */
        public String nutritionGoal;
        public boolean safetyActive;
        public List<BodyLedger.DayValue> weightDays = new ArrayList<>();
        public String weightSource;
        /** Nights of the chosen sleep source. */
        public List<SleepNights.Night> nights = new ArrayList<>();
        /** Today's self-reported energy 1..5, or null when not answered. */
        public Integer energyToday;
        public LongFunction<NutritionDay> food = day -> null;
        /** Targets the user saved explicitly; null when the app only estimated one. */
        public Integer kcalTarget;
        public Integer proteinTarget;
        public String foodSource;
    }

    /** A difference smaller than this share of the target is not worth a prompt. */
    static final double FOOD_DIFFERENCE_SHARE = 0.10;

    private InsightEngine() {
    }

    /** All candidates for the input, best first, without the user's suppressions. */
    public static List<Insight> candidates(Input in) {
        List<Insight> out = new ArrayList<>();
        if (in.safetyActive) {
            return out;
        }
        weight(in, out);
        sleep(in, out);
        food(in, out);
        return out;
    }

    /**
     * The insights for a screen, best first, after the user's preferences.
     * The caller marks the one it shows with {@link InsightPrefs#markShown}.
     */
    public static List<Insight> ranked(Input in, InsightPrefs prefs) {
        prefs.expireIgnored(in.today);
        List<Insight> result = new ArrayList<>();
        for (Insight insight : candidates(in)) {
            if (prefs.hidden.contains(insight.topic) || prefs.suppressed(insight.id(), in.today)) {
                continue;
            }
            double relevance = relevance(in.screen, insight.topic);
            if (relevance <= 0) {
                continue;
            }
            insight.score = relevance * goalWeight(in, insight.topic) * insight.quality * prefs.weight(insight.topic);
            result.add(insight);
        }
        Collections.sort(result, (a, b) -> Double.compare(b.score, a.score));
        return result;
    }

    /** At most one insight for Today; marks it as shown so it stays for the day and then rests. */
    public static Insight forToday(Input in, InsightPrefs prefs) {
        in.screen = Screen.TODAY;
        List<Insight> ranked = ranked(in, prefs);
        if (ranked.isEmpty()) {
            return null;
        }
        Insight top = ranked.get(0);
        prefs.markShown(top.id(), in.today);
        return top;
    }

    static double relevance(Screen screen, Insight.Topic topic) {
        switch (screen) {
            case PROGRESS_BODY:
                return topic == Insight.Topic.BODY_WEIGHT ? 1.0 : 0;
            case COACH:
                return 1.0;
            default:
                switch (topic) {
                    case RECOVERY:
                        return 1.1;
                    case SLEEP:
                        return 1.0;
                    case FOOD:
                        return 0.8;
                    case BODY_WEIGHT:
                        return 0.7;
                    default:
                        return 0.5;
                }
        }
    }

    static double goalWeight(Input in, Insight.Topic topic) {
        boolean weightGoal = "LOSE".equals(in.nutritionGoal) || "GAIN".equals(in.nutritionGoal);
        if (topic == Insight.Topic.BODY_WEIGHT) {
            return weightGoal ? 1.2 : 0.8;
        }
        if (topic == Insight.Topic.FOOD) {
            return weightGoal ? 1.1 : 1.0;
        }
        return 1.0;
    }

    private static void weight(Input in, List<Insight> out) {
        BodyLedger.Comparison weeks = BodyLedger.compareWeeks(in.weightDays, in.today);
        if (weeks.change == null) {
            return;
        }
        int covered = weeks.earlier.measuredDays + weeks.later.measuredDays;
        out.add(new Insight(Insight.Kind.WEIGHT_WEEK_CHANGE, Insight.Topic.BODY_WEIGHT,
                Insight.Rule.WEEKLY_MEANS_3_OF_7, Insight.Action.OPEN_BODY, weeks.earlier.fromDay, weeks.later.toDay,
                weeks.later.measuredDays, InsightRules.WEIGHT_WINDOW_DAYS, in.weightSource, weeks.later.mean,
                weeks.earlier.mean, "kg", weeks.earlier.measuredDays,
                covered / (2.0 * InsightRules.WEIGHT_WINDOW_DAYS)));
    }

    private static void sleep(Input in, List<Insight> out) {
        SleepNights.Night last = nightOn(in.nights, in.today);
        if (last == null) {
            return;
        }
        List<PersonalBaseline.Day> days = new ArrayList<>();
        for (SleepNights.Night night : in.nights) {
            days.add(new PersonalBaseline.Day(night.wakeDay, night.minutes, night.methodKey()));
        }
        PersonalBaseline.Result usual = PersonalBaseline.of(days, in.today, last.methodKey());
        if (usual.median == null) {
            return; // too little comparable history: the screens show the night itself, no comparison
        }
        double shortLimit = usual.median * InsightRules.SHORT_NIGHT_SHARE;
        double quality = Math.min(1.0, usual.comparableDays / (double) InsightRules.BASELINE_LOOKBACK_DAYS) * 0.5 + 0.5;
        int shortRun = 0;
        for (long day = in.today; day > in.today - 3; day--) {
            SleepNights.Night night = nightOn(in.nights, day);
            if (night == null || night.minutes >= shortLimit) {
                break;
            }
            shortRun++;
        }
        if (in.energyToday != null && in.energyToday <= 2 && last.minutes >= shortLimit) {
            // The person's own experience comes first; the usual night does not overrule it.
            out.add(new Insight(Insight.Kind.LOW_ENERGY_USUAL_SLEEP, Insight.Topic.RECOVERY,
                    Insight.Rule.SELF_REPORT_FIRST, Insight.Action.OPEN_CHECK_IN, usual.fromDay, in.today,
                    usual.comparableDays, InsightRules.BASELINE_LOOKBACK_DAYS, last.origin, last.minutes,
                    usual.median, "min", in.energyToday, quality));
        } else if (shortRun >= 3) {
            out.add(new Insight(Insight.Kind.SHORT_NIGHTS, Insight.Topic.SLEEP, Insight.Rule.SHORT_NIGHTS_3,
                    Insight.Action.OPEN_CHECK_IN, in.today - 2, in.today, usual.comparableDays,
                    InsightRules.BASELINE_LOOKBACK_DAYS, last.origin, last.minutes, usual.median, "min", shortRun,
                    quality));
        } else if (last.minutes < shortLimit) {
            out.add(new Insight(Insight.Kind.SLEEP_VS_USUAL, Insight.Topic.SLEEP, Insight.Rule.MEDIAN_7_OF_28,
                    Insight.Action.OPEN_CHECK_IN, usual.fromDay, in.today, usual.comparableDays,
                    InsightRules.BASELINE_LOOKBACK_DAYS, last.origin, last.minutes, usual.median, "min", 0,
                    quality * 0.9));
        }
    }

    static SleepNights.Night nightOn(List<SleepNights.Night> nights, long day) {
        for (SleepNights.Night night : nights) {
            if (night.wakeDay == day) {
                return night;
            }
        }
        return null;
    }

    private static void food(Input in, List<Insight> out) {
        // The week before today: today is usually still open.
        long toDay = in.today - 1;
        FoodWeek.Average protein = FoodWeek.average(in.food, FoodWeek.Nutrient.PROTEIN, toDay);
        FoodWeek.Average energy = FoodWeek.average(in.food, FoodWeek.Nutrient.ENERGY, toDay);
        FoodWeek.Average chosen = null;
        Integer target = null;
        if (in.proteinTarget != null && protein.average != null && differs(protein.average, in.proteinTarget)) {
            chosen = protein;
            target = in.proteinTarget;
        } else if (in.kcalTarget != null && energy.average != null && differs(energy.average, in.kcalTarget)) {
            chosen = energy;
            target = in.kcalTarget;
        }
        if (chosen != null) {
            out.add(new Insight(Insight.Kind.FOOD_AVERAGE_VS_TARGET, Insight.Topic.FOOD,
                    Insight.Rule.COMPLETE_DAYS_4_OF_7, Insight.Action.OPEN_FOOD, chosen.fromDay, chosen.toDay,
                    chosen.completeDaysWithField, InsightRules.FOOD_WINDOW_DAYS, in.foodSource, chosen.average,
                    (double) target, chosen.nutrient == FoodWeek.Nutrient.PROTEIN ? "g" : "kcal",
                    chosen.partialDays, chosen.completeDaysWithField / (double) InsightRules.FOOD_WINDOW_DAYS));
            return;
        }
        int logged = energy.completeDays + energy.partialDays;
        if (logged >= 3 && energy.completeDays < InsightRules.FOOD_MIN_COMPLETE_DAYS) {
            out.add(new Insight(Insight.Kind.FOOD_NEEDS_COMPLETE_DAYS, Insight.Topic.FOOD,
                    Insight.Rule.NEEDS_COMPLETE_DAYS, Insight.Action.OPEN_FOOD, energy.fromDay, energy.toDay,
                    energy.completeDays, InsightRules.FOOD_WINDOW_DAYS, in.foodSource, null, null, null,
                    energy.partialDays, 0.4));
        }
    }

    private static boolean differs(double average, int target) {
        return target > 0 && Math.abs(average - target) / target >= FOOD_DIFFERENCE_SHARE;
    }
}
