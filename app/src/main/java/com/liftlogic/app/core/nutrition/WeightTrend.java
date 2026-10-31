package com.liftlogic.app.core.nutrition;

import java.util.ArrayList;
import java.util.List;

/**
 * The trend of body weight over the last weeks, and whether it agrees with
 * the food goal.
 *
 * One weigh-in means little: salt, carbs and water move the scale by a kilo
 * overnight. So the trend is a straight line through all weigh-ins of the
 * period (least squares), and it is trusted only with enough weigh-ins,
 * spread over enough days, and with a food diary that was really kept.
 * The suggested correction is small and is applied only when the user agrees.
 *
 * The thresholds are product settings of the first version, not physiology.
 */
public final class WeightTrend {

    public static final int PERIOD_DAYS = 28;
    public static final int MIN_WEIGH_INS = 8;
    public static final int MIN_SPAN_DAYS = 21;
    public static final int MIN_COMPLETE_FOOD_DAYS = 21;
    /** A change slower than this (kg per week) counts as "the weight is not moving". */
    public static final double FLAT_KG_PER_WEEK = 0.1;
    public static final int KCAL_STEP = 125;

    /** One weigh-in. */
    public static final class Point {
        public final long epochDay;
        public final double kg;

        public Point(long epochDay, double kg) {
            this.epochDay = epochDay;
            this.kg = kg;
        }
    }

    public enum Verdict {
        /** Too few weigh-ins or food days to say anything. */
        NOT_ENOUGH_DATA,
        /** The weight moves the way the goal asks. */
        ON_TRACK,
        /** The goal is to lose, the weight does not go down: a little less energy may help. */
        SUGGEST_LESS,
        /** The goal is to gain, the weight does not go up: a little more energy may help. */
        SUGGEST_MORE
    }

    /** The answer. */
    public static final class Result {
        public Verdict verdict = Verdict.NOT_ENOUGH_DATA;
        /** Kilograms per week, or null when the trend is not trusted. */
        public Double kgPerWeek;
        public int weighIns;
        /** The change of the daily calories to offer: -125, +125 or 0. */
        public int kcalChange;
    }

    private WeightTrend() {
    }

    /**
     * @param points           weigh-ins in any order
     * @param todayEpochDay    the last day of the period
     * @param completeFoodDays how many days of the period the user marked as complete
     * @param goal             MAINTAIN, GAIN or LOSE
     */
    public static Result analyze(List<Point> points, long todayEpochDay, int completeFoodDays, String goal) {
        Result result = new Result();
        List<Point> recent = new ArrayList<>();
        long first = Long.MAX_VALUE;
        long last = Long.MIN_VALUE;
        for (Point point : points) {
            long daysAgo = todayEpochDay - point.epochDay;
            if (daysAgo >= 0 && daysAgo < PERIOD_DAYS && point.kg > 0) {
                recent.add(point);
                first = Math.min(first, point.epochDay);
                last = Math.max(last, point.epochDay);
            }
        }
        result.weighIns = recent.size();
        if (recent.size() < MIN_WEIGH_INS || last - first < MIN_SPAN_DAYS) {
            return result;
        }
        result.kgPerWeek = slopePerDay(recent) * 7;
        if (completeFoodDays < MIN_COMPLETE_FOOD_DAYS) {
            // The trend is shown, but the food diary is too thin to blame the calories.
            return result;
        }
        result.verdict = Verdict.ON_TRACK;
        if ("LOSE".equals(goal) && result.kgPerWeek > -FLAT_KG_PER_WEEK) {
            result.verdict = Verdict.SUGGEST_LESS;
            result.kcalChange = -KCAL_STEP;
        } else if ("GAIN".equals(goal) && result.kgPerWeek < FLAT_KG_PER_WEEK) {
            result.verdict = Verdict.SUGGEST_MORE;
            result.kcalChange = KCAL_STEP;
        }
        return result;
    }

    /** The slope of the least-squares line: kilograms per day. */
    static double slopePerDay(List<Point> points) {
        double meanDay = 0;
        double meanKg = 0;
        for (Point point : points) {
            meanDay += point.epochDay;
            meanKg += point.kg;
        }
        meanDay /= points.size();
        meanKg /= points.size();
        double top = 0;
        double bottom = 0;
        for (Point point : points) {
            top += (point.epochDay - meanDay) * (point.kg - meanKg);
            bottom += (point.epochDay - meanDay) * (point.epochDay - meanDay);
        }
        return bottom == 0 ? 0 : top / bottom;
    }
}
